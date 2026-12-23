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

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.zip.ZipFile;

/** Locates local Story YSM releases (v20 preferred, v18.5.1 fallback) and prepares meshes asynchronously. */
final class StoryYsmAssets extends SimplePreparableReloadListener<Map<String, List<StoryYsmAssets.Source>>> {
    static final StoryYsmAssets INSTANCE = new StoryYsmAssets();
    private static final org.slf4j.Logger LOGGER = LogUtils.getLogger();
    private static final int MAX_MEMBER_BYTES = 16 * 1024 * 1024;
    private static final String[][] RELEASE_LAYOUTS = {
            {"models/main.json", "textures/default.png"},
            {"main.json", "default.png"}
    };
    private static final java.util.concurrent.Executor WORKER = Executors.newSingleThreadExecutor(job -> {
        var thread = new Thread(job, "ACA story appearance loader");
        thread.setDaemon(true);
        return thread;
    });
    private static volatile Generation generation = new Generation(Map.of(), Map.of());

    enum PackFormat {
        V20("v20", "/assets/acabiohum/story_ysm_v20.json", false),
        V1851("v1851", "/assets/acabiohum/story_ysm_v1851.json", true);

        final String tag;
        final String resourcePath;
        final boolean legacyFormat;

        PackFormat(String tag, String resourcePath, boolean legacyFormat) {
            this.tag = tag;
            this.resourcePath = resourcePath;
            this.legacyFormat = legacyFormat;
        }
    }

    record Appearance(ResourceLocation texture, StoryYsmMesh mesh, PackFormat format) {}
    private record Digests(String model, String texture) {}
    private record Release(String version, Map<String, Digests> models) {}
    record Source(Path path, String model, String texture, boolean archive, Digests digests, PackFormat format) {}

    private static final class Generation {
        final Map<String, List<Source>> sources;
        final Map<String, Digests> legacyDigests;
        final Map<String, Appearance> ready = new HashMap<>();
        final Set<String> requested = new HashSet<>();

        Generation(Map<String, List<Source>> sources, Map<String, Digests> legacyDigests) {
            this.sources = sources;
            this.legacyDigests = legacyDigests;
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

    /** Reads and uploads no data on the render call. The default model remains visible until ready. */
    static Appearance find(String id) {
        var current = generation;
        var loaded = current.ready.get(id);
        if (loaded != null) return loaded;
        var candidates = current.sources.get(id);
        if (candidates != null && current.requested.add(id)) {
            WORKER.execute(() -> prepareAppearance(current, id, candidates));
        }
        return null;
    }

    @Override
    protected Map<String, List<Source>> prepare(ResourceManager manager, ProfilerFiller profiler) {
        if (!ModList.get().isLoaded("geckolib")) return Map.of();
        Path custom = Minecraft.getInstance().gameDirectory.toPath().resolve("config/yes_steve_model/custom");
        if (!Files.isDirectory(custom)) return Map.of();
        try (var paths = Files.list(custom)) {
            List<Path> children = paths.sorted().toList();
            var gson = new Gson();
            var v20Release = loadRelease(gson, PackFormat.V20.resourcePath);
            var v1851Release = loadRelease(gson, PackFormat.V1851.resourcePath);
            var dev = parseDevWhitelist();
            var indexed = new HashMap<String, List<Source>>();

            // 0. Optional local dev unhashed whitelist (off by default)
            if (dev.active()) {
                LOGGER.warn("ACA Story YSM dev unhashed whitelist active (all={}, roles={})", dev.all(), dev.roles());
                indexDevSources(custom, children, dev, indexed);
            }
            // 1. Primary v20 sculpted release index
            if (v20Release != null && v20Release.models() != null && !v20Release.models().isEmpty()) {
                indexRelease(custom, children, v20Release, PackFormat.V20, indexed);
            }
            // 2. Backward-compatible v18.5.1 release fallback
            if (v1851Release != null && v1851Release.models() != null && !v1851Release.models().isEmpty()) {
                indexRelease(custom, children, v1851Release, PackFormat.V1851, indexed);
            }
            return indexed;
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Could not index the ACA story appearance pack", exception);
            return Map.of();
        }
    }

    private static Release loadRelease(Gson gson, String resourcePath) {
        try (var in = StoryYsmAssets.class.getResourceAsStream(resourcePath)) {
            if (in == null) return null;
            return gson.fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), Release.class);
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Could not read Story YSM index {}", resourcePath, exception);
            return null;
        }
    }

    private static Map<String, Digests> loadLegacyDigests() {
        var rel = loadRelease(new Gson(), PackFormat.V1851.resourcePath);
        return rel != null && rel.models() != null ? Map.copyOf(rel.models()) : Map.of();
    }

    @Override
    protected void apply(Map<String, List<Source>> sources, ResourceManager manager, ProfilerFiller profiler) {
        var previous = generation;
        generation = new Generation(sources, loadLegacyDigests());
        var textures = Minecraft.getInstance().getTextureManager();
        previous.ready.values().forEach(appearance -> textures.release(appearance.texture()));
    }

    private static void indexRelease(Path custom, List<Path> children, Release release, PackFormat format,
                                     Map<String, List<Source>> sources) {
        indexDirectory(custom, release.models(), format, sources);
        for (Path candidate : children) {
            String fileName = candidate.getFileName().toString();
            if (Files.isDirectory(candidate)) {
                if (Profiles.ALL.containsKey(fileName)) {
                    var digests = release.models().get(fileName);
                    if (digests != null) indexSingleRoleDirectory(candidate, fileName, digests, format, sources);
                } else {
                    indexDirectory(candidate, release.models(), format, sources);
                }
            } else if (fileName.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                indexArchive(candidate, release.models(), format, sources);
            }
        }
    }

    private static void indexDevSources(Path custom, List<Path> children, DevWhitelist dev,
                                        Map<String, List<Source>> sources) {
        Map<String, Digests> devTargets = new HashMap<>();
        for (String id : Profiles.ALL.keySet()) {
            if (dev.allows(id)) devTargets.put(id, null);
        }
        if (devTargets.isEmpty()) return;
        indexDirectory(custom, devTargets, PackFormat.V20, sources);
        for (Path candidate : children) {
            String fileName = candidate.getFileName().toString();
            if (Files.isDirectory(candidate)) {
                if (devTargets.containsKey(fileName)) {
                    indexSingleRoleDirectory(candidate, fileName, null, PackFormat.V20, sources);
                } else if (!Profiles.ALL.containsKey(fileName)) {
                    indexDirectory(candidate, devTargets, PackFormat.V20, sources);
                }
            } else if (fileName.toLowerCase(Locale.ROOT).endsWith(".zip")) {
                indexArchive(candidate, devTargets, PackFormat.V20, sources);
            }
        }
    }

    private static void indexSingleRoleDirectory(Path roleDir, String id, Digests digests, PackFormat format,
                                                 Map<String, List<Source>> sources) {
        for (String[] layout : RELEASE_LAYOUTS) {
            if (Files.isRegularFile(roleDir.resolve(layout[0])) && Files.isRegularFile(roleDir.resolve(layout[1]))) {
                add(sources, id, new Source(roleDir, layout[0], layout[1], false, digests, format));
            }
        }
    }

    private static void indexDirectory(Path path, Map<String, Digests> targets, PackFormat format,
                                       Map<String, List<Source>> sources) {
        targets.forEach((id, digests) -> {
            if (!Profiles.ALL.containsKey(id)) return;
            for (String[] layout : RELEASE_LAYOUTS) {
                String model = id + "/" + layout[0];
                String texture = id + "/" + layout[1];
                if (Files.isRegularFile(path.resolve(model)) && Files.isRegularFile(path.resolve(texture))) {
                    add(sources, id, new Source(path, model, texture, false, digests, format));
                }
            }
        });
    }

    private static boolean matchesSingleRoleZipName(String lowerZipName, String id) {
        return lowerZipName.equals(id + ".zip")
                || lowerZipName.startsWith(id + "_")
                || lowerZipName.startsWith(id + "-")
                || lowerZipName.contains("_" + id + "_")
                || lowerZipName.contains("_" + id + ".");
    }

    private static void indexArchive(Path path, Map<String, Digests> targets, PackFormat format,
                                     Map<String, List<Source>> sources) {
        String lowerName = path.getFileName().toString().toLowerCase(Locale.ROOT);
        try (var archive = new ZipFile(path.toFile())) {
            for (var entry : targets.entrySet()) {
                var id = entry.getKey();
                if (!Profiles.ALL.containsKey(id)) continue;
                for (String[] layout : RELEASE_LAYOUTS) {
                    String model = id + "/" + layout[0];
                    String texture = id + "/" + layout[1];
                    if (archive.getEntry(model) != null && archive.getEntry(texture) != null) {
                        add(sources, id, new Source(path, model, texture, true, entry.getValue(), format));
                    }
                }
                if (matchesSingleRoleZipName(lowerName, id)) {
                    for (String[] layout : RELEASE_LAYOUTS) {
                        if (archive.getEntry(layout[0]) != null && archive.getEntry(layout[1]) != null) {
                            add(sources, id, new Source(path, layout[0], layout[1], true, entry.getValue(), format));
                        }
                    }
                }
            }
        } catch (IOException exception) {
            LOGGER.debug("Could not list YSM model archive {}", path, exception);
        }
    }

    private static void add(Map<String, List<Source>> sources, String id, Source source) {
        var list = sources.computeIfAbsent(id, ignored -> new ArrayList<>());
        if (!list.contains(source)) list.add(source);
    }

    private static void prepareAppearance(Generation current, String id, List<Source> sources) {
        for (var source : sources) {
            if (current != generation) return;
            try {
                byte[][] files = read(source);
                var actual = new Digests(sha256(files[0]), sha256(files[1]));
                PackFormat resolvedFormat = source.format();
                if (source.digests() != null) {
                    if (!source.digests().equals(actual)) continue;
                } else {
                    var legacy = current.legacyDigests.get(id);
                    if (legacy != null && legacy.equals(actual)) {
                        resolvedFormat = PackFormat.V1851;
                    }
                    LOGGER.info("Loaded dev-whitelisted Story YSM appearance {} ({}) from {}",
                            id, resolvedFormat.tag, source.path());
                }
                var mesh = StoryYsmMesh.bake(id, new String(files[0], StandardCharsets.UTF_8),
                        resolvedFormat.legacyFormat);
                var pixels = NativeImage.read(new java.io.ByteArrayInputStream(files[1]));
                final PackFormat publishFormat = resolvedFormat;
                Minecraft.getInstance().execute(() -> publish(current, id, mesh, pixels, publishFormat));
                return;
            } catch (IOException | RuntimeException exception) {
                LOGGER.warn("Could not load ACA story appearance {} from {}", id, source.path(), exception);
            }
        }
    }

    private static void publish(Generation current, String id, StoryYsmMesh mesh, NativeImage pixels,
                                PackFormat format) {
        if (current != generation) {
            pixels.close();
            return;
        }
        var texture = ResourceLocation.fromNamespaceAndPath(BioHum.ID, "story_ysm/" + format.tag + "/" + id);
        DynamicTexture dynamic = null;
        try {
            dynamic = new DynamicTexture(pixels);
            Minecraft.getInstance().getTextureManager().register(texture, dynamic);
            current.ready.put(id, new Appearance(texture, mesh, format));
        } catch (RuntimeException exception) {
            if (dynamic == null) pixels.close();
            else dynamic.close();
            LOGGER.warn("Could not register ACA story appearance {}", id, exception);
        }
    }

    private static byte[][] read(Source source) throws IOException {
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

    private static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
