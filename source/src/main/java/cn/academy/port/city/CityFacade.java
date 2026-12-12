package cn.academy.port.city;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * Tripartite facade grammar for procedural buildings:
 * - Active ground-floor storefront with plinth, wide display glass, entrance canopy & lintel sign;
 * - Three distinct tower facade rhythms (vertical fins, horizontal sunshades, deep structural grid);
 * - District-zoned 60-30-10 palette from {@link CityPalette} and clustered lit windows;
 * - Tiered rooftop parapet, corner beacons, and 8 rooftop crowns from {@link CityRooftop}.
 */
final class CityFacade {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();

    private CityFacade() {}

    private static BlockState academy(String id) { return CityBlocks.block(id).defaultBlockState(); }

    private static BlockState slab(String id, SlabType type) {
        return CityBlocks.block(id).defaultBlockState().setValue(SlabBlock.TYPE, type);
    }

    private static BlockState glass(CityPalette.Zone zone, CityDistrictZoning.Use use, long hash) {
        if (use == CityDistrictZoning.Use.RESIDENTIAL) return academy("curtain_glass_clear");
        return hash % 3 == 0 ? zone.secondaryGlass() : zone.primaryGlass();
    }

    private static BlockState wallBlock(CityPalette.Zone zone, BlockState districtColour, boolean spandrel, long hash) {
        if (spandrel) return (hash & 4) == 0 ? districtColour : zone.spandrel();
        return (hash & 8) == 0 ? zone.secondaryWall() : zone.primaryWall();
    }

    private static long hash(long lot, int a, int b, int f) {
        long x = lot ^ (a * 0x9E3779B97F4A7C15L) ^ (b * 0xC2B2AE3D27D4EB4FL) ^ (f * 0x165667B19E3779F9L);
        x = (x ^ (x >>> 33)) * 0xFF51AFD7ED558CCDL;
        return (x ^ (x >>> 33)) & Long.MAX_VALUE;
    }

    private static Direction inwardFacing(int a, int b, int bw, int bd) {
        int dbNorth = b, dbSouth = bd - 1 - b, daWest = a, daEast = bw - 1 - a;
        int min = Math.min(Math.min(dbNorth, dbSouth), Math.min(daWest, daEast));
        if (min == dbNorth) return Direction.SOUTH;
        if (min == dbSouth) return Direction.NORTH;
        if (min == daWest) return Direction.EAST;
        return Direction.WEST;
    }

    /** h = blocks above the ground surface; the sample must be a facade building (bw > 0). */
    static BlockState blockAt(CityPlan.Sample s, int h, BlockState districtColour, CityDistrictZoning.Use use) {
        int bw = s.bw(), bd = s.bd(), a = s.a(), b = s.b(), top = s.height();
        CityPalette.Zone zone = CityPalette.forDistrict(s.district());
        int grammar = (int) Long.remainderUnsigned(s.hash() >>> 8, 3);
        if (h > top + 6) return AIR;

        boolean edge = a == 0 || a == bw - 1 || b == 0 || b == bd - 1;
        boolean corner = (a == 0 || a == bw - 1) && (b == 0 || b == bd - 1);

        if (h >= top - 1) {
            if (h == top + 1 && corner && top >= 24) return zone.neon();
            if (h == top && edge) return corner ? zone.pier() : zone.podiumWall();
            String detail = CityRooftop.block(s.hash(), a, b, bw, bd, h - top);
            if (detail != null) return CityGreyboxGenerator.parse(detail);
            return h == top - 1 ? academy("reinforced_concrete") : AIR;
        }

        int f = h / 4, k = h % 4;
        int d = Math.min(Math.min(a, bw - 1 - a), Math.min(b, bd - 1 - b));
        if (d >= 2) return k == 0 && f > 0 ? wallBlock(zone, districtColour, false, s.hash()) : AIR;

        boolean zWall = Math.min(b, bd - 1 - b) <= Math.min(a, bw - 1 - a);
        int idx = zWall ? a : b, len = zWall ? bw - 1 : bd - 1;
        boolean pier = corner || idx % 4 == 0 || idx == len;
        boolean industrial = use == CityDistrictZoning.Use.INDUSTRIAL;
        boolean midBelt = f > 0 && f % 4 == 0;

        if (d == 1) {
            if (k == 0) return f > 0 ? wallBlock(zone, districtColour, false, s.hash()) : AIR;
            if (f == 0 && b == 1 && Math.abs(a - bw / 2) <= 1 && k <= 2) return AIR;
            boolean window = !pier && !industrial && (f > 0 ? k <= 2 : k <= 3);
            if (window) {
                int bay = idx / 4;
                int wallFace = zWall ? (b <= 1 ? 0 : 1) : (a <= 1 ? 2 : 3);
                long clusterHash = hash(s.hash(), bay, wallFace, f);
                boolean litBay = clusterHash % 4 == 0;
                if (litBay && (k == 2 || (k == 1 && clusterHash % 8 == 0))) {
                    return academy("lit_window");
                }
                return glass(zone, use, clusterHash);
            }
            return AIR;
        }

        // Perimeter plane: Ground floor active storefront / lobby podium
        if (f == 0) {
            int doorDist = Math.abs(a - bw / 2);
            if (b == 0 && doorDist <= 1 && k <= 2) return AIR;
            if (b == 0 && doorDist == 2) return zone.pier();
            if (b == 0 && doorDist <= 2 && k == 3) {
                return doorDist == 0 ? zone.neon() : academy("led_screen");
            }
            if (k == 0) return zone.podiumWall();
            if (corner && k == 2) return zone.neon();
            if (pier || industrial) return zone.pier();
            if (k == 3) {
                if ((use == CityDistrictZoning.Use.COMMERCIAL || use == CityDistrictZoning.Use.RESIDENTIAL)
                        && (b == 0 || b == bd - 1)) {
                    return idx % 2 == 0
                            ? (use == CityDistrictZoning.Use.COMMERCIAL ? Blocks.ORANGE_TERRACOTTA : Blocks.LIGHT_BLUE_TERRACOTTA).defaultBlockState()
                            : slab(zone.slabId(), SlabType.TOP);
                }
                return slab(zone.slabId(), SlabType.TOP);
            }
            return glass(zone, use, s.hash());
        }

        if (pier) return zone.pier();
        if (industrial) {
            if (k == 0) return wallBlock(zone, districtColour, true, s.hash());
            if (k == 2 && idx % 4 == 2) return academy("facade_fin").setValue(HorizontalDirectionalBlock.FACING, inwardFacing(a, b, bw, bd));
            return wallBlock(zone, districtColour, false, s.hash());
        }

        if (midBelt && k == 0) {
            return academy("brushed_steel");
        }

        // Three distinct upper-tower architectural rhythms
        return switch (grammar) {
            case 0 -> switch (k) { // Vertical brise-soleil fins anchored to recessed glazing
                case 0 -> wallBlock(zone, districtColour, true, s.hash());
                case 1 -> slab(zone.slabId(), SlabType.BOTTOM);
                case 2 -> idx % 4 == 2
                        ? academy("facade_fin").setValue(HorizontalDirectionalBlock.FACING, inwardFacing(a, b, bw, bd))
                        : AIR;
                default -> wallBlock(zone, districtColour, false, s.hash());
            };
            case 1 -> switch (k) { // Horizontal sunshade eyebrow ribbon
                case 0 -> wallBlock(zone, districtColour, true, s.hash());
                case 1 -> slab(zone.slabId(), SlabType.BOTTOM);
                case 2 -> AIR;
                default -> slab(zone.slabId(), SlabType.TOP);
            };
            default -> switch (k) { // Deep double-height structural curtain frame
                case 0 -> wallBlock(zone, districtColour, true, s.hash());
                case 1, 2 -> AIR;
                default -> wallBlock(zone, districtColour, false, s.hash());
            };
        };
    }
}
