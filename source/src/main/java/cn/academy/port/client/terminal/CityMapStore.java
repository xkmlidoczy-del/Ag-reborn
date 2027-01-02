package cn.academy.port.client.terminal;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;

/**
 * Chunk-tiled 1:1 terrain cache with north-west elevation slope shading and per-world disk persistence.
 */
final class CityMapStore {
    static final int UNKNOWN_COLOR = 0xff292d30;
    static final int CHUNK_SIZE = 16;
    static final int MAX_CACHED_CHUNKS = 1024;
    private static final int MAGIC = 0x41434D32; // "ACM2"
    private static final int VERSION = 1;
    private static final int SCAN_RADIUS_CHUNKS = 6;
    private static final int TICK_BUDGET = 256;

    static final class ChunkTile {
        final int cx, cz;
        final int[] base = new int[256];
        final short[] height = new short[256];
        final int[] shaded = new int[256];
        long lastTick;

        ChunkTile(int cx, int cz) {
            this.cx = cx;
            this.cz = cz;
            java.util.Arrays.fill(base, 0);
            java.util.Arrays.fill(height, Short.MIN_VALUE);
            java.util.Arrays.fill(shaded, UNKNOWN_COLOR);
        }
    }

    private final Map<Long, ChunkTile> chunks = new LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, ChunkTile> eldest) {
            return size() > MAX_CACHED_CHUNKS;
        }
    };
    private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
    private String activeWorldKey = "";
    private String activeDimKey = "";
    private Path storageDir;
    private boolean fileDirty;
    private int scanIndex;
    private int ticksSinceSave;

    static long chunkKey(int cx, int cz) {
        return ((long) cx << 32) | (cz & 0xffffffffL);
    }

    static String sanitizeKey(String raw) {
        if (raw == null || raw.isBlank()) return "default";
        return raw.replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    static String worldKey(Minecraft mc) {
        if (mc.getSingleplayerServer() != null) {
            return "sp_" + sanitizeKey(mc.getSingleplayerServer().getWorldData().getLevelName());
        }
        var serverData = mc.getCurrentServer();
        if (serverData != null) {
            return "mp_" + sanitizeKey(serverData.ip);
        }
        return "session";
    }

    void syncWorld(Minecraft mc, Level level) {
        if (mc == null || level == null) return;
        String wKey = worldKey(mc);
        String dKey = sanitizeKey(level.dimension().location().toString());
        if (wKey.equals(activeWorldKey) && dKey.equals(activeDimKey)) return;
        flush();
        chunks.clear();
        activeWorldKey = wKey;
        activeDimKey = dKey;
        storageDir = mc.gameDirectory.toPath().resolve("academy_city_map").resolve(wKey);
        fileDirty = false;
        scanIndex = 0;
        loadFromDisk();
    }

    void flush() {
        if (!fileDirty || storageDir == null || activeDimKey.isEmpty() || chunks.isEmpty()) return;
        Path file = storageDir.resolve("tiles_" + activeDimKey + ".bin");
        try {
            Files.createDirectories(storageDir);
            try (var out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(file)))) {
                writeBinary(out, chunks);
            }
            fileDirty = false;
        } catch (IOException ignored) {
        }
    }

    void clear() {
        flush();
        chunks.clear();
        activeWorldKey = "";
        activeDimKey = "";
        storageDir = null;
        fileDirty = false;
    }

    private void loadFromDisk() {
        if (storageDir == null || activeDimKey.isEmpty()) return;
        Path file = storageDir.resolve("tiles_" + activeDimKey + ".bin");
        if (!Files.isRegularFile(file)) return;
        try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
            readBinary(in, chunks);
        } catch (IOException ignored) {
            chunks.clear();
        }
    }

    static void writeBinary(DataOutputStream out, Map<Long, ChunkTile> map) throws IOException {
        out.writeInt(MAGIC);
        out.writeInt(VERSION);
        out.writeInt(map.size());
        for (ChunkTile tile : new java.util.ArrayList<>(map.values())) {
            out.writeInt(tile.cx);
            out.writeInt(tile.cz);
            for (int i = 0; i < 256; i++) {
                out.writeInt(tile.base[i]);
                out.writeShort(tile.height[i]);
            }
        }
    }

    static void readBinary(DataInputStream in, Map<Long, ChunkTile> map) throws IOException {
        if (in.readInt() != MAGIC || in.readInt() != VERSION) return;
        int count = Math.min(MAX_CACHED_CHUNKS, Math.max(0, in.readInt()));
        for (int n = 0; n < count; n++) {
            int cx = in.readInt();
            int cz = in.readInt();
            ChunkTile tile = new ChunkTile(cx, cz);
            for (int i = 0; i < 256; i++) {
                tile.base[i] = in.readInt();
                tile.height[i] = in.readShort();
            }
            map.put(chunkKey(cx, cz), tile);
        }
        for (ChunkTile tile : new java.util.ArrayList<>(map.values())) {
            recomputeChunkShading(tile, map);
        }
    }

    void tick(Level level, int playerX, int playerZ, long gameTick) {
        if (level == null) return;
        int span = SCAN_RADIUS_CHUNKS * 2 + 1;
        int totalCols = (span * CHUNK_SIZE) * (span * CHUNK_SIZE);
        int baseChunkX = Math.floorDiv(playerX, CHUNK_SIZE) - SCAN_RADIUS_CHUNKS;
        int baseChunkZ = Math.floorDiv(playerZ, CHUNK_SIZE) - SCAN_RADIUS_CHUNKS;
        int side = span * CHUNK_SIZE;
        boolean touchedAny = false;

        // First prioritize unseen cells around immediate 40-block radius so local HUD fills rapidly
        int instantUpdates = 0;
        for (int oz = -24; oz <= 24 && instantUpdates < 96; oz++) {
            for (int ox = -24; ox <= 24 && instantUpdates < 96; ox++) {
                int wx = playerX + ox;
                int wz = playerZ + oz;
                ChunkTile tile = chunks.get(chunkKey(Math.floorDiv(wx, CHUNK_SIZE), Math.floorDiv(wz, CHUNK_SIZE)));
                int lx = Math.floorMod(wx, CHUNK_SIZE);
                int lz = Math.floorMod(wz, CHUNK_SIZE);
                if (tile == null || tile.base[(lz << 4) | lx] == 0) {
                    if (updateColumn(level, wx, wz, gameTick)) touchedAny = true;
                    instantUpdates++;
                }
            }
        }

        int budget = Math.max(32, TICK_BUDGET - instantUpdates);
        for (int i = 0; i < budget; i++) {
            int idx = (scanIndex + i) % totalCols;
            int gx = idx % side;
            int gz = idx / side;
            int wx = baseChunkX * CHUNK_SIZE + gx;
            int wz = baseChunkZ * CHUNK_SIZE + gz;
            if (updateColumn(level, wx, wz, gameTick)) touchedAny = true;
        }
        scanIndex = (scanIndex + budget) % totalCols;
        if (touchedAny) fileDirty = true;

        ticksSinceSave++;
        if (ticksSinceSave >= 240) {
            ticksSinceSave = 0;
            flush();
        }
    }

    private boolean updateColumn(Level level, int wx, int wz, long gameTick) {
        int cx = Math.floorDiv(wx, CHUNK_SIZE);
        int cz = Math.floorDiv(wz, CHUNK_SIZE);
        if (!level.hasChunk(cx, cz)) return false;

        int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, wx, wz) - 1;
        if (y < level.getMinBuildHeight()) return false;

        probe.set(wx, y, wz);
        var state = level.getBlockState(probe);
        int baseCol = sampleColor(level, wx, y, wz, state);

        long key = chunkKey(cx, cz);
        ChunkTile tile = chunks.computeIfAbsent(key, k -> new ChunkTile(cx, cz));
        int lx = Math.floorMod(wx, CHUNK_SIZE);
        int lz = Math.floorMod(wz, CHUNK_SIZE);
        int idx = (lz << 4) | lx;
        tile.lastTick = gameTick;
        short hy = (short) Mth.clamp(y, Short.MIN_VALUE + 1, Short.MAX_VALUE);
        boolean changed = tile.base[idx] != baseCol || tile.height[idx] != hy;
        if (changed) {
            tile.base[idx] = baseCol;
            tile.height[idx] = hy;
            shadeCell(tile, lx, lz, chunks);
            if (lx == 15) {
                ChunkTile east = chunks.get(chunkKey(cx + 1, cz));
                if (east != null) shadeCell(east, 0, lz, chunks);
            }
            if (lz == 15) {
                ChunkTile south = chunks.get(chunkKey(cx, cz + 1));
                if (south != null) shadeCell(south, lx, 0, chunks);
            }
        }
        return changed;
    }

    int getPixel(int wx, int wz) {
        ChunkTile tile = chunks.get(chunkKey(Math.floorDiv(wx, CHUNK_SIZE), Math.floorDiv(wz, CHUNK_SIZE)));
        if (tile == null) return UNKNOWN_COLOR;
        int lx = Math.floorMod(wx, CHUNK_SIZE);
        int lz = Math.floorMod(wz, CHUNK_SIZE);
        int val = tile.shaded[(lz << 4) | lx];
        return val == 0 ? UNKNOWN_COLOR : val;
    }

    int getHeight(int wx, int wz) {
        ChunkTile tile = chunks.get(chunkKey(Math.floorDiv(wx, CHUNK_SIZE), Math.floorDiv(wz, CHUNK_SIZE)));
        if (tile == null) return 64;
        int lx = Math.floorMod(wx, CHUNK_SIZE);
        int lz = Math.floorMod(wz, CHUNK_SIZE);
        short h = tile.height[(lz << 4) | lx];
        return h == Short.MIN_VALUE ? 64 : h;
    }

    private int sampleColor(Level level, int x, int y, int z, net.minecraft.world.level.block.state.BlockState state) {
        var key = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        String path = key.getPath();
        FluidState fluid = state.getFluidState();
        if (!fluid.isEmpty()) {
            int depth = 1;
            while (depth < 8 && y - depth >= level.getMinBuildHeight()) {
                probe.set(x, y - depth, z);
                if (level.getFluidState(probe).isEmpty()) break;
                depth++;
            }
            int r = Math.max(38, 86 - depth * 6);
            int g = Math.max(78, 138 - depth * 7);
            int b = Math.max(108, 166 - depth * 5);
            return 0xff000000 | (r << 16) | (g << 8) | b;
        }
        if (path.contains("line") && key.getNamespace().equals("academy")) return 0xffdcd5b8;
        if (path.contains("road") || path.contains("asphalt")) return 0xff4b4f57;
        if (path.contains("grass") || path.contains("leaves") || path.contains("moss")) return 0xff7b946e;
        if (key.getNamespace().equals("academy")) {
            if (path.contains("floor") || path.contains("plaza") || path.contains("pavement")) return 0xffaba89e;
            if (path.contains("glass") || path.contains("window")) return 0xff85abb0;
            return 0xff94908b;
        }
        probe.set(x, y, z);
        int raw = state.getMapColor(level, probe).col;
        if (raw == 0) return state.isAir() ? UNKNOWN_COLOR : 0xff777c7d;
        int gray = ((raw >> 16 & 255) * 3 + (raw >> 8 & 255) * 6 + (raw & 255)) / 10;
        int r = ((raw >> 16 & 255) * 2 + gray + 48) / 4;
        int g = ((raw >> 8 & 255) * 2 + gray + 52) / 4;
        int b = ((raw & 255) * 2 + gray + 54) / 4;
        return 0xff000000 | (Mth.clamp(r, 0, 255) << 16) | (Mth.clamp(g, 0, 255) << 8) | Mth.clamp(b, 0, 255);
    }

    static void recomputeChunkShading(ChunkTile tile, Map<Long, ChunkTile> map) {
        for (int lz = 0; lz < CHUNK_SIZE; lz++) {
            for (int lx = 0; lx < CHUNK_SIZE; lx++) {
                shadeCell(tile, lx, lz, map);
            }
        }
    }

    private static void shadeCell(ChunkTile tile, int lx, int lz, Map<Long, ChunkTile> map) {
        int idx = (lz << 4) | lx;
        int baseCol = tile.base[idx];
        if (baseCol == 0 || baseCol == UNKNOWN_COLOR) {
            tile.shaded[idx] = UNKNOWN_COLOR;
            return;
        }
        short hc = tile.height[idx];
        short hn = heightAt(tile, lx, lz - 1, map, hc);
        short hw = heightAt(tile, lx - 1, lz, map, hc);
        tile.shaded[idx] = computeSlopeShade(baseCol, hc, hn, hw);
    }

    private static short heightAt(ChunkTile tile, int lx, int lz, Map<Long, ChunkTile> map, short fallback) {
        if (lx >= 0 && lx < CHUNK_SIZE && lz >= 0 && lz < CHUNK_SIZE) {
            short h = tile.height[(lz << 4) | lx];
            return h == Short.MIN_VALUE ? fallback : h;
        }
        int ncx = tile.cx + (lx < 0 ? -1 : 0);
        int ncz = tile.cz + (lz < 0 ? -1 : 0);
        ChunkTile neighbor = map.get(chunkKey(ncx, ncz));
        if (neighbor == null) return fallback;
        int nlx = Math.floorMod(lx, CHUNK_SIZE);
        int nlz = Math.floorMod(lz, CHUNK_SIZE);
        short h = neighbor.height[(nlz << 4) | nlx];
        return h == Short.MIN_VALUE ? fallback : h;
    }

    /** Applies north-west elevation slope relief (+highlight on elevated ridges, -shadow on lower ledges). */
    static int computeSlopeShade(int argb, int hCenter, int hNorth, int hWest) {
        int dh = Mth.clamp((hCenter - hNorth) + (hCenter - hWest), -4, 4);
        float factor = 1.0f + dh * 0.055f;
        int r = Mth.clamp(Math.round(((argb >> 16) & 0xFF) * factor), 0, 255);
        int g = Mth.clamp(Math.round(((argb >> 8) & 0xFF) * factor), 0, 255);
        int b = Mth.clamp(Math.round((argb & 0xFF) * factor), 0, 255);
        return 0xff000000 | (r << 16) | (g << 8) | b;
    }
}
