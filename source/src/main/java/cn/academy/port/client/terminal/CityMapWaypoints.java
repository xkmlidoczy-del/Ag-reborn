package cn.academy.port.client.terminal;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.reflect.TypeToken;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;

/**
 * Per-world, per-dimension player waypoints and automatic last-death marker manager.
 */
final class CityMapWaypoints {
    static final int[] PALETTE = {
            0x4dd6f0, // Cyan
            0xf5b841, // Amber Gold
            0x4ce08a, // Emerald
            0xf05d7b, // Crimson
            0xb07cff, // Violet
            0xf2f4f8  // Crisp White
    };
    static final String DEATH_ID = "last_death";
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Type LIST_TYPE = new TypeToken<List<Waypoint>>() {}.getType();

    record Waypoint(String id, String name, String dimension, int x, int y, int z,
                    int rgb, boolean visible, boolean deathPoint) {}

    private final List<Waypoint> entries = new ArrayList<>();
    private String activeWorldKey = "";
    private Path storageFile;
    private boolean wasDead;

    void syncWorld(Minecraft mc, Level level) {
        if (mc == null || level == null) return;
        String wKey = CityMapStore.worldKey(mc);
        if (wKey.equals(activeWorldKey)) return;
        entries.clear();
        activeWorldKey = wKey;
        wasDead = false;
        storageFile = mc.gameDirectory.toPath().resolve("academy_city_map").resolve(wKey).resolve("waypoints.json");
        entries.addAll(load(storageFile));
    }

    void clear() {
        entries.clear();
        activeWorldKey = "";
        storageFile = null;
        wasDead = false;
    }

    void tickDeathCheck(Minecraft mc) {
        if (mc == null || mc.player == null || mc.level == null) return;
        boolean dead = mc.player.isDeadOrDying() || mc.player.getHealth() <= 0f;
        if (dead && !wasDead) {
            recordDeath(entries, mc.level.dimension().location().toString(),
                    mc.player.getBlockX(), mc.player.getBlockY(), mc.player.getBlockZ(),
                    net.minecraft.network.chat.Component.translatable("academy.city_map.death_point").getString());
            saveCurrent();
        }
        wasDead = dead;
    }

    Waypoint add(String name, String dimension, int x, int y, int z, int rgb) {
        String clean = (name == null || name.isBlank()) ? ("WP " + x + "," + z) : name.trim();
        var wp = new Waypoint(UUID.randomUUID().toString().substring(0, 8), clean, dimension, x, y, z, rgb & 0xFFFFFF, true, false);
        entries.add(wp);
        saveCurrent();
        return wp;
    }

    boolean remove(String id) {
        boolean removed = entries.removeIf(w -> w.id().equals(id));
        if (removed) saveCurrent();
        return removed;
    }

    void toggleVisible(String id) {
        for (int i = 0; i < entries.size(); i++) {
            var w = entries.get(i);
            if (w.id().equals(id)) {
                entries.set(i, new Waypoint(w.id(), w.name(), w.dimension(), w.x(), w.y(), w.z(), w.rgb(), !w.visible(), w.deathPoint()));
                saveCurrent();
                return;
            }
        }
    }

    List<Waypoint> listForDimension(String dimension) {
        var out = new ArrayList<Waypoint>();
        for (var w : entries) {
            if (dimension.equals(w.dimension())) out.add(w);
        }
        return out;
    }

    private void saveCurrent() {
        if (storageFile != null) save(storageFile, entries);
    }

    static void recordDeath(List<Waypoint> list, String dimension, int x, int y, int z, String label) {
        list.removeIf(w -> w.deathPoint() || DEATH_ID.equals(w.id()));
        list.add(0, new Waypoint(DEATH_ID, label, dimension, x, y, z, 0xff4d5a, true, true));
    }

    static List<Waypoint> load(Path file) {
        if (file == null || !Files.isRegularFile(file)) return List.of();
        try {
            List<Waypoint> parsed = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), LIST_TYPE);
            return parsed == null ? List.of() : parsed;
        } catch (Exception ignored) {
            return List.of();
        }
    }

    static void save(Path file, List<Waypoint> list) {
        if (file == null) return;
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, GSON.toJson(list, LIST_TYPE), StandardCharsets.UTF_8);
        } catch (IOException ignored) {
        }
    }
}
