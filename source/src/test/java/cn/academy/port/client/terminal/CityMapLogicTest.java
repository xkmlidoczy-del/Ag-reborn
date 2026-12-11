package cn.academy.port.client.terminal;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Pure JVM regression tests for CityMap elevation shading, binary chunk persistence, and waypoints. */
public final class CityMapLogicTest {
    private static int checks;

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError("FAIL: " + msg);
        checks++;
    }

    public static void main(String[] args) throws Exception {
        // 1. Elevation slope shading monotonicity
        int base = 0xff808080;
        int flat = CityMapStore.computeSlopeShade(base, 64, 64, 64);
        int ridge = CityMapStore.computeSlopeShade(base, 67, 64, 64);
        int valley = CityMapStore.computeSlopeShade(base, 61, 64, 64);
        check((ridge & 0xff) > (flat & 0xff), "Elevated ridge must shade brighter than flat");
        check((valley & 0xff) < (flat & 0xff), "Depressed valley must shade darker than flat");
        check(flat == base, "Zero slope preserves exact base luminance");

        // 2. Binary chunk roundtrip & cross-chunk border shading
        Map<Long, CityMapStore.ChunkTile> outMap = new LinkedHashMap<>();
        var northTile = new CityMapStore.ChunkTile(-3, 4);
        var southTile = new CityMapStore.ChunkTile(-3, 5);
        for (int i = 0; i < 256; i++) {
            northTile.base[i] = 0xff506070;
            northTile.height[i] = 64;
            southTile.base[i] = 0xff506070;
            southTile.height[i] = 64;
        }
        // Step up by +3 on southTile z=0 row (borders northTile z=15 row)
        southTile.height[0] = 67;
        outMap.put(CityMapStore.chunkKey(-3, 4), northTile);
        outMap.put(CityMapStore.chunkKey(-3, 5), southTile);

        var bytesOut = new ByteArrayOutputStream();
        try (var dos = new DataOutputStream(bytesOut)) {
            CityMapStore.writeBinary(dos, outMap);
        }
        Map<Long, CityMapStore.ChunkTile> inMap = new LinkedHashMap<>();
        try (var dis = new DataInputStream(new ByteArrayInputStream(bytesOut.toByteArray()))) {
            CityMapStore.readBinary(dis, inMap);
        }
        check(inMap.size() == 2, "Binary load must restore exact 2 chunks");
        var restoredSouth = inMap.get(CityMapStore.chunkKey(-3, 5));
        check(restoredSouth != null, "Negative chunk X (-3, 5) preserved");
        check(restoredSouth.height[0] == 67 && restoredSouth.base[0] == 0xff506070, "Cell height & base preserved");
        check((restoredSouth.shaded[0] & 0xff) > (restoredSouth.shaded[1] & 0xff), "Cross-chunk border height gradient shaded");

        // 3. Waypoints JSON roundtrip & death marker replacement
        Path tmp = Files.createTempDirectory("city-map-wp-test-");
        try {
            Path wpFile = tmp.resolve("waypoints.json");
            List<CityMapWaypoints.Waypoint> wps = new ArrayList<>();
            wps.add(new CityMapWaypoints.Waypoint("a1b2", "Academy Gate", "minecraft:overworld", 120, 65, -40, 0x4dd6f0, true, false));
            CityMapWaypoints.recordDeath(wps, "minecraft:overworld", 10, 64, 20, "Death");
            CityMapWaypoints.recordDeath(wps, "minecraft:overworld", 88, 70, -12, "Death");
            check(wps.size() == 2, "Second death must replace prior death point without duplicating");
            check(wps.stream().filter(CityMapWaypoints.Waypoint::deathPoint).count() == 1, "Single active death point");
            CityMapWaypoints.save(wpFile, wps);
            List<CityMapWaypoints.Waypoint> loaded = CityMapWaypoints.load(wpFile);
            check(loaded.size() == 2 && loaded.get(0).deathPoint() && loaded.get(0).x() == 88, "JSON roundtrip preserves latest death point");
            check(loaded.get(1).name().equals("Academy Gate") && loaded.get(1).rgb() == 0x4dd6f0, "JSON roundtrip preserves custom waypoint");
        } finally {
            Files.deleteIfExists(tmp.resolve("waypoints.json"));
            Files.deleteIfExists(tmp);
        }

        System.out.println("PASS CityMapLogicTest " + checks + " checks");
    }
}
