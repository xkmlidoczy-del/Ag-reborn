package cn.academy.biohum.client;

import cn.academy.biohum.BioHum;
import cn.academy.biohum.Profiles;
import com.google.gson.Gson;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.Executors;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Loads the bundled Story YSM v36 boutique pack directly from inside the ACA JAR for all story NPCs
 * when yes_steve_model (and geckolib) are loaded, and auto-deploys individual YSM 2.6 archives into
 * config/yes_steve_model/custom. When yes_steve_model is absent, NpcRenderer renders the synced
 * 64x64 vanilla remake skins instead.
 */
final class StoryYsmAssets extends SimplePreparableReloadListener<StoryYsmAssets.Prepared> {
    static final StoryYsmAssets INSTANCE = new StoryYsmAssets();
    static final String VERSION_TAG = "v36";
    static final String INDEX_RESOURCE = "/assets/acabiohum/story_ysm_v36.json";
    static final String BUNDLE_RESOURCE = "/assets/acabiohum/story_ysm_v36.zip";
    static final String YSM_MOD_ID = "yes_steve_model";
    static final String MANAGED_PREFIX = "aca_story_v36_";
    static final String STAMP_FILE = ".aca_story_v36.stamp";
    private static final org.slf4j.Logger LOGGER = LogUtils.getLogger();
    private static final int MAX_MEMBER_BYTES = 16 * 1024 * 1024;
    private static final int MAX_BUNDLE_BYTES = 32 * 1024 * 1024;
    private static final long FIXED_ZIP_TIME = 315532800000L; // 1980-01-01T00:00:00Z
    private static final String[][] RELEASE_LAYOUTS = {
            {"models/main.json", "textures/default.png"},
            {"main.json", "default.png"}
    };
    private static final java.util.concurrent.Executor WORKER = Executors.newSingleThreadExecutor(job -> {
        var thread = new Thread(job, "ACA story appearance loader");
        thread.setDaemon(true);
        return thread;
    });
    private static final Object YSM_SYNC_LOCK = new Object();
    private static volatile Generation generation = new Generation(null, Map.of(), Map.of());

    record Appearance(ResourceLocation texture, StoryYsmMesh mesh) {}
    record Digests(String model, String texture) {}
    record Release(String version, String bundle, String bundleSha256, Map<String, Digests> models) {}
    record DevSource(Path path, String model, String texture, boolean archive) {}
    record Prepared(byte[] bundleBytes, Map<String, Digests> digests, Map<String, List<DevSource>> devSources) {}

    private static final class Generation {
        final byte[] bundleBytes;
        final Map<String, Digests> digests;
        final Map<String, List<DevSource>> devSources;
        final Map<String, Appearance> ready = new HashMap<>();
        final Set<String> requested = new HashSet<>();

        Generation(byte[] bundleBytes, Map<String, Digests> digests, Map<String, List<DevSource>> devSources) {
            this.bundleBytes = bundleBytes;
            this.digests = digests;
            this.devSources = devSources;
        }
    }

    private record DevWhitelist(boolean all, Set<String> roles) {
        boolean allows(String id) {
            return all || roles.contains(id);
        }

        boolean active() {
            return all || !roles.isEmpty();
        }
    }

    /** Development-only unhashed whitelist switch; strictly disabled by default in production. */
    private static DevWhitelist parseDevWhitelist() {
        String raw = System.getProperty("acabiohum.storyYsm.devWhitelist", "").trim();
        if (raw.isEmpty() && Boolean.getBoolean("acabiohum.storyYsmDevUnverified")) {
            raw = "all";
        }
        if (raw.isEmpty()) {
            String env = System.getenv("ACA_STORY_YSM_DEV_WHITELIST");
            if (env != null) raw = env.trim();
        }
        if (raw.isEmpty() || raw.equalsIgnoreCase("false") || raw.equalsIgnoreCase("off") || raw.equals("0")) {
            return new DevWhitelist(false, Set.of());
        }
        if (raw.equalsIgnoreCase("true") || raw.equalsIgnoreCase("all") || raw.equals("*")) {
            return new DevWhitelist(true, Set.of());
        }
        var allowed = new HashSet<String>();
        for (String token : raw.split("[,;\\s]+")) {
            String id = token.trim().toLowerCase(Locale.ROOT);
            if (Profiles.ALL.containsKey(id)) allowed.add(id);
        }
        return new DevWhitelist(false, Set.copyOf(allowed));
    }

    /** Story YSM models are active only when both yes_steve_model and geckolib are loaded. */
    static boolean isEnabled() {
        return ModList.get().isLoaded(YSM_MOD_ID) && ModList.get().isLoaded("geckolib");
    }

    /** Reads and uploads no data on the render call. Async bake finishes within a few milliseconds. */
    static Appearance find(String id) {
        if (!isEnabled()) return null;
        var current = generation;
        var loaded = current.ready.get(id);
        if (loaded != null) return loaded;
        boolean hasBundled = current.bundleBytes != null && current.digests.containsKey(id);
        boolean hasDev = current.devSources.containsKey(id);
        if ((hasBundled || hasDev) && current.requested.add(id)) {
            WORKER.execute(() -> prepareAppearance(current, id));
        }
        return null;
    }

    /** Auto-deploys bundled v36 YSM 2.6 archives into config/yes_steve_model/custom when YSM is loaded. */
    static void syncYsmIfLoaded() {
        if (!ModList.get().isLoaded(YSM_MOD_ID)) return;
        Path customDir = FMLPaths.CONFIGDIR.get().resolve("yes_steve_model/custom");
        try {
            int written = syncYsmCustomModels(customDir);
            if (written > 0) {
                LOGGER.info("Auto-deployed {} ACA Story YSM {} models into {}", written, VERSION_TAG, customDir);
            }
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Could not auto-deploy ACA Story YSM {} models into {}", VERSION_TAG, customDir, exception);
        }
    }

    /**
     * Extracts individual YSM 2.6 zip packs (aca_story_v36_<id>.zip) into the target YSM custom directory.
     * Idempotent via stamp + missing-file check; removes only stale managed aca_story_v36_*.zip entries.
     */
    static int syncYsmCustomModels(Path customDir) throws IOException {
        synchronized (YSM_SYNC_LOCK) {
            Release release = loadRelease(INDEX_RESOURCE);
            if (release == null || release.models() == null || release.models().isEmpty()) {
                throw new IOException("Missing bundled Story YSM index " + INDEX_RESOURCE);
            }
            byte[] bundleBytes = loadBundleBytes();
            if (bundleBytes == null) {
                throw new IOException("Missing bundled Story YSM archive " + BUNDLE_RESOURCE);
            }
            String actualBundleSha = sha256(bundleBytes);
            if (release.bundleSha256() != null && !release.bundleSha256().equalsIgnoreCase(actualBundleSha)) {
                throw new IOException("Bundled Story YSM archive checksum mismatch");
            }
            Files.createDirectories(customDir);
            String expectedStamp = VERSION_TAG + ":" + actualBundleSha + ":" + release.models().size() + "\n";
            Path stampPath = customDir.resolve(STAMP_FILE);
            if (isSyncUpToDate(customDir, stampPath, expectedStamp, release.models().keySet())) {
                return 0;
            }

            Map<String, TreeMap<String, byte[]>> byRole = unpackBundleByRole(bundleBytes, release.models().keySet());
            Set<String> expectedZipNames = new HashSet<>();
            int written = 0;
            for (var entry : byRole.entrySet()) {
                String id = entry.getKey();
                Digests expected = release.models().get(id);
                TreeMap<String, byte[]> files = entry.getValue();
                byte[] modelBytes = files.get("models/main.json");
                byte[] textureBytes = files.get("textures/default.png");
                if (modelBytes == null || textureBytes == null || !files.containsKey("ysm.json")) {
                    throw new IOException("Incomplete bundled YSM package for role " + id);
                }
                if (expected != null && !expected.equals(new Digests(sha256(modelBytes), sha256(textureBytes)))) {
                    throw new IOException("Checksum mismatch in bundled YSM package for role " + id);
                }
                String zipName = MANAGED_PREFIX + id + ".zip";
                expectedZipNames.add(zipName);
                writeRoleZipAtomic(customDir.resolve(zipName), id, files);
                written++;
            }

            // Remove only stale files carrying our managed prefix; never touch non-ACA user models.
            try (var listing = Files.list(customDir)) {
                for (Path child : listing.toList()) {
                    String name = child.getFileName().toString();
                    if (Files.isRegularFile(child)
                            && ((name.startsWith(MANAGED_PREFIX) && name.endsWith(".zip") && !expectedZipNames.contains(name))
                            || (name.startsWith("." + MANAGED_PREFIX) && name.endsWith(".tmp")))) {
                        Files.deleteIfExists(child);
                    }
                }
            }
            writeFileAtomic(stampPath, expectedStamp.getBytes(StandardCharsets.UTF_8));
            return written;
        }
    }

    private static boolean isSyncUpToDate(Path customDir, Path stampPath, String expectedStamp,
                                          Set<String> roleIds) throws IOException {
        if (!Files.isRegularFile(stampPath)) return false;
        String current = Files.readString(stampPath, StandardCharsets.UTF_8);
        if (!expectedStamp.equals(current)) return false;
        for (String id : roleIds) {
            Path zipPath = customDir.resolve(MANAGED_PREFIX + id + ".zip");
            if (!Files.isRegularFile(zipPath) || Files.size(zipPath) == 0L) return false;
        }
        return true;
    }

    private static Map<String, TreeMap<String, byte[]>> unpackBundleByRole(byte[] bundleBytes,
                                                                           Set<String> allowedIds) throws IOException {
        var result = new TreeMap<String, TreeMap<String, byte[]>>();
        try (var zis = new ZipInputStream(new ByteArrayInputStream(bundleBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) continue;
                String name = entry.getName().replace('\\', '/');
                int slash = name.indexOf('/');
                if (slash <= 0 || slash >= name.length() - 1) continue;
                String id = name.substring(0, slash);
                String rel = name.substring(slash + 1);
                if (!allowedIds.contains(id) || rel.contains("..")) continue;
                result.computeIfAbsent(id, ignored -> new TreeMap<>()).put(rel, readMember(zis));
            }
        }
        return result;
    }

    private static void writeRoleZipAtomic(Path target, String id, TreeMap<String, byte[]> files) throws IOException {
        Path tmp = target.resolveSibling("." + target.getFileName() + ".tmp");
        try {
            try (var zos = new ZipOutputStream(Files.newOutputStream(tmp))) {
                zos.setLevel(Deflater.BEST_COMPRESSION);
                for (var entry : files.entrySet()) {
                    var ze = new ZipEntry(id + "/" + entry.getKey());
                    ze.setTime(FIXED_ZIP_TIME);
                    zos.putNextEntry(ze);
                    zos.write(entry.getValue());
                    zos.closeEntry();
                }
            }
            moveReplacing(tmp, target);
        } catch (IOException | RuntimeException ex) {
            Files.deleteIfExists(tmp);
            throw ex;
        }
    }

    private static void writeFileAtomic(Path target, byte[] bytes) throws IOException {
        Path tmp = target.resolveSibling("." + target.getFileName() + ".tmp");
        try {
            Files.write(tmp, bytes);
            moveReplacing(tmp, target);
        } catch (IOException | RuntimeException ex) {
            Files.deleteIfExists(tmp);
            throw ex;
        }
    }

    private static void moveReplacing(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ignored) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    @Override
    protected Prepared prepare(ResourceManager manager, ProfilerFiller profiler) {
        if (!isEnabled()) return new Prepared(null, Map.of(), Map.of());
        syncYsmIfLoaded();
        try {
            var release = loadRelease(INDEX_RESOURCE);
            byte[] bundleBytes = loadBundleBytes();
            Map<String, Digests> digests = Map.of();
            if (release != null && release.models() != null && bundleBytes != null) {
                String actualBundleSha = sha256(bundleBytes);
                if (release.bundleSha256() == null || release.bundleSha256().equalsIgnoreCase(actualBundleSha)) {
                    var filtered = new LinkedHashMap<String, Digests>();
                    release.models().forEach((id, d) -> {
                        if (Profiles.ALL.containsKey(id) && d != null) filtered.put(id, d);
                    });
                    digests = Map.copyOf(filtered);
                } else {
                    LOGGER.error("Bundled Story YSM {} checksum mismatch (expected {}, got {})",
                            VERSION_TAG, release.bundleSha256(), actualBundleSha);
                    bundleBytes = null;
                }
            } else {
                LOGGER.error("Missing bundled Story YSM {} resources ({} / {})",
                        VERSION_TAG, INDEX_RESOURCE, BUNDLE_RESOURCE);
            }

            var devSources = new HashMap<String, List<DevSource>>();
            var dev = parseDevWhitelist();
            if (dev.active()) {
                Path custom = Minecraft.getInstance().gameDirectory.toPath().resolve("config/yes_steve_model/custom");
                if (Files.isDirectory(custom)) {
                    LOGGER.warn("ACA Story YSM dev unhashed whitelist active (all={}, roles={})", dev.all(), dev.roles());
                    indexDevSources(custom, dev, devSources);
                }
            }
            return new Prepared(bundleBytes, digests, Map.copyOf(devSources));
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Could not prepare the ACA story appearance pack", exception);
            return new Prepared(null, Map.of(), Map.of());
        }
    }

    static Release loadRelease(String resourcePath) {
        try (var in = StoryYsmAssets.class.getResourceAsStream(resourcePath)) {
            if (in == null) return null;
            return new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), Release.class);
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Could not read Story YSM index {}", resourcePath, exception);
            return null;
        }
    }

    static byte[] loadBundleBytes() throws IOException {
        try (var in = StoryYsmAssets.class.getResourceAsStream(BUNDLE_RESOURCE)) {
            if (in == null) return null;
            byte[] data = in.readNBytes(MAX_BUNDLE_BYTES + 1);
            if (data.length > MAX_BUNDLE_BYTES) {
                throw new IOException("Story YSM bundle exceeds 32 MB limit");
            }
            return data;
        }
    }

    @Override
    protected void apply(Prepared prepared, ResourceManager manager, ProfilerFiller profiler) {
        var previous = generation;
        generation = new Generation(prepared.bundleBytes(), prepared.digests(), prepared.devSources());
        var textures = Minecraft.getInstance().getTextureManager();
        previous.ready.values().forEach(appearance -> textures.release(appearance.texture()));
        if (!isEnabled()) {
            LOGGER.info("Story YSM {} disabled ({} not loaded or geckolib missing); using vanilla remake skins",
                    VERSION_TAG, YSM_MOD_ID);
            return;
        }
        LOGGER.info("Ready Story YSM {} pack: {} bundled models ({} dev overrides)",
                VERSION_TAG, prepared.digests().size(), prepared.devSources().size());
    }

    private static void indexDevSources(Path custom, DevWhitelist dev,
                                        Map<String, List<DevSource>> sources) throws IOException {
        Set<String> targets = new HashSet<>();
        for (String id : Profiles.ALL.keySet()) {
            if (dev.allows(id)) targets.add(id);
        }
        if (targets.isEmpty()) return;
        try (var listing = Files.list(custom)) {
            List<Path> children = listing.sorted().toList();
            indexDevDirectory(custom, targets, sources);
            for (Path candidate : children) {
                String fileName = candidate.getFileName().toString();
                if (Files.isDirectory(candidate)) {
                    if (targets.contains(fileName)) {
                        indexDevSingleRoleDirectory(candidate, fileName, sources);
                    } else if (!Profiles.ALL.containsKey(fileName)) {
                        indexDevDirectory(candidate, targets, sources);
                    }
                } else if (fileName.toLowerCase(Locale.ROOT).endsWith(".zip") && !fileName.startsWith(MANAGED_PREFIX)) {
                    indexDevArchive(candidate, targets, sources);
                }
            }
        }
    }

    private static void indexDevSingleRoleDirectory(Path roleDir, String id, Map<String, List<DevSource>> sources) {
        for (String[] layout : RELEASE_LAYOUTS) {
            if (Files.isRegularFile(roleDir.resolve(layout[0])) && Files.isRegularFile(roleDir.resolve(layout[1]))) {
                addDev(sources, id, new DevSource(roleDir, layout[0], layout[1], false));
            }
        }
    }

    private static void indexDevDirectory(Path path, Set<String> targets, Map<String, List<DevSource>> sources) {
        for (String id : targets) {
            for (String[] layout : RELEASE_LAYOUTS) {
                String model = id + "/" + layout[0];
                String texture = id + "/" + layout[1];
                if (Files.isRegularFile(path.resolve(model)) && Files.isRegularFile(path.resolve(texture))) {
                    addDev(sources, id, new DevSource(path, model, texture, false));
                }
            }
        }
    }

    private static boolean matchesSingleRoleZipName(String lowerZipName, String id) {
        return lowerZipName.equals(id + ".zip")
                || lowerZipName.startsWith(id + "_")
                || lowerZipName.startsWith(id + "-")
                || lowerZipName.contains("_" + id + "_")
                || lowerZipName.contains("_" + id + ".");
    }

    private static void indexDevArchive(Path path, Set<String> targets, Map<String, List<DevSource>> sources) {
        String lowerName = path.getFileName().toString().toLowerCase(Locale.ROOT);
        try (var archive = new ZipFile(path.toFile())) {
            for (String id : targets) {
                for (String[] layout : RELEASE_LAYOUTS) {
                    String model = id + "/" + layout[0];
                    String texture = id + "/" + layout[1];
                    if (archive.getEntry(model) != null && archive.getEntry(texture) != null) {
                        addDev(sources, id, new DevSource(path, model, texture, true));
                    }
                }
                if (matchesSingleRoleZipName(lowerName, id)) {
                    for (String[] layout : RELEASE_LAYOUTS) {
                        if (archive.getEntry(layout[0]) != null && archive.getEntry(layout[1]) != null) {
                            addDev(sources, id, new DevSource(path, layout[0], layout[1], true));
                        }
                    }
                }
            }
        } catch (IOException exception) {
            LOGGER.debug("Could not list YSM model archive {}", path, exception);
        }
    }

    private static void addDev(Map<String, List<DevSource>> sources, String id, DevSource source) {
        var list = sources.computeIfAbsent(id, ignored -> new ArrayList<>());
        if (!list.contains(source)) list.add(source);
    }

    private static void prepareAppearance(Generation current, String id) {
        // 1. Optional dev-only override (strictly disabled by default)
        var overrides = current.devSources.get(id);
        if (overrides != null) {
            for (var source : overrides) {
                if (current != generation) return;
                try {
                    byte[][] files = readDev(source);
                    var mesh = StoryYsmMesh.bake(id, new String(files[0], StandardCharsets.UTF_8));
                    var pixels = NativeImage.read(new ByteArrayInputStream(files[1]));
                    LOGGER.info("Loaded dev-whitelisted Story YSM appearance {} from {}", id, source.path());
                    Minecraft.getInstance().execute(() -> publish(current, id, mesh, pixels));
                    return;
                } catch (IOException | RuntimeException exception) {
                    LOGGER.warn("Could not load dev Story YSM appearance {} from {}", id, source.path(), exception);
                }
            }
        }
        // 2. Canonical bundled v36 model straight from inside the ACA JAR
        Digests expected = current.digests.get(id);
        if (current.bundleBytes == null || expected == null || current != generation) return;
        try {
            byte[][] files = readBundledPair(current.bundleBytes, id);
            var actual = new Digests(sha256(files[0]), sha256(files[1]));
            if (!expected.equals(actual)) {
                LOGGER.error("Bundled Story YSM {} checksum mismatch for {}", VERSION_TAG, id);
                return;
            }
            var mesh = StoryYsmMesh.bake(id, new String(files[0], StandardCharsets.UTF_8));
            var pixels = NativeImage.read(new ByteArrayInputStream(files[1]));
            Minecraft.getInstance().execute(() -> publish(current, id, mesh, pixels));
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Could not load bundled Story YSM {} appearance {}", VERSION_TAG, id, exception);
        }
    }

    static byte[][] readBundledPair(byte[] bundleBytes, String id) throws IOException {
        String modelKey = id + "/models/main.json";
        String texKey = id + "/textures/default.png";
        byte[] model = null;
        byte[] texture = null;
        try (var zis = new ZipInputStream(new ByteArrayInputStream(bundleBytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                if (entry.isDirectory()) continue;
                String name = entry.getName().replace('\\', '/');
                if (name.equals(modelKey)) {
                    model = readMember(zis);
                } else if (name.equals(texKey)) {
                    texture = readMember(zis);
                }
                if (model != null && texture != null) break;
            }
        }
        if (model == null || texture == null) {
            throw new IOException("Missing bundled Story YSM entry for " + id);
        }
        return new byte[][]{model, texture};
    }

    private static void publish(Generation current, String id, StoryYsmMesh mesh, NativeImage pixels) {
        if (current != generation) {
            pixels.close();
            return;
        }
        var texture = ResourceLocation.fromNamespaceAndPath(BioHum.ID, "story_ysm/" + VERSION_TAG + "/" + id);
        DynamicTexture dynamic = null;
        try {
            dynamic = new DynamicTexture(pixels);
            Minecraft.getInstance().getTextureManager().register(texture, dynamic);
            current.ready.put(id, new Appearance(texture, mesh));
        } catch (RuntimeException exception) {
            if (dynamic == null) pixels.close();
            else dynamic.close();
            LOGGER.warn("Could not register ACA story appearance {}", id, exception);
        }
    }

    private static byte[][] readDev(DevSource source) throws IOException {
        if (source.archive()) {
            try (var archive = new ZipFile(source.path().toFile())) {
                var model = archive.getEntry(source.model());
                var texture = archive.getEntry(source.texture());
                if (model == null || texture == null) throw new IOException("Model archive changed after indexing");
                try (var geometry = archive.getInputStream(model); var image = archive.getInputStream(texture)) {
                    return new byte[][]{readMember(geometry), readMember(image)};
                }
            }
        }
        try (var geometry = Files.newInputStream(source.path().resolve(source.model()));
             var image = Files.newInputStream(source.path().resolve(source.texture()))) {
            return new byte[][]{readMember(geometry), readMember(image)};
        }
    }

    private static byte[] readMember(InputStream in) throws IOException {
        byte[] data = in.readNBytes(MAX_MEMBER_BYTES + 1);
        if (data.length > MAX_MEMBER_BYTES) throw new IOException("Story appearance file exceeds 16 MB limit");
        return data;
    }

    static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
