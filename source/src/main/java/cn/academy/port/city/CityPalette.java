package cn.academy.port.city;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 60-30-10 architectural color and material zoning across the 23 districts.
 * Pure deterministic palette mapping: never alters geometry, collisions, or openings.
 */
public final class CityPalette {
    public enum Zone {
        IVORY_CAMPUS("white_panel_wall", "aluminum_panel", "dark_panel_wall", "blue_panel_wall",
                "curtain_glass_clear", "curtain_glass_blue", "pillar_white", "neon_cyan", "white_panel_slab"),
        NEON_COMMERCE("aluminum_panel", "white_panel_wall", "dark_panel_wall", "dark_panel_wall",
                "curtain_glass_teal", "curtain_glass_smoke", "pillar_dark", "neon_amber", "steel_slab"),
        COLD_SCIENCE("white_panel_wall", "brushed_steel", "brushed_steel", "blue_panel_wall",
                "curtain_glass_teal", "curtain_glass_blue", "pillar_white", "neon_cyan", "steel_slab"),
        HEAVY_DARK("dark_panel_wall", "reinforced_concrete", "reinforced_concrete", "brushed_steel",
                "curtain_glass_smoke", "curtain_glass_smoke", "pillar_dark", "neon_amber", "steel_slab"),
        ECO_WARM("white_panel_wall", "aluminum_panel", "aluminum_panel", "aluminum_panel",
                "curtain_glass_clear", "curtain_glass_teal", "pillar_white", "neon_cyan", "white_panel_slab");

        private final String primaryWall;
        private final String secondaryWall;
        private final String podiumWall;
        private final String spandrel;
        private final String primaryGlass;
        private final String secondaryGlass;
        private final String pier;
        private final String neon;
        private final String slab;

        Zone(String primaryWall, String secondaryWall, String podiumWall, String spandrel,
             String primaryGlass, String secondaryGlass, String pier, String neon, String slab) {
            this.primaryWall = primaryWall;
            this.secondaryWall = secondaryWall;
            this.podiumWall = podiumWall;
            this.spandrel = spandrel;
            this.primaryGlass = primaryGlass;
            this.secondaryGlass = secondaryGlass;
            this.pier = pier;
            this.neon = neon;
            this.slab = slab;
        }

        public String primaryWallId() { return primaryWall; }
        public String secondaryWallId() { return secondaryWall; }
        public String podiumWallId() { return podiumWall; }
        public String spandrelId() { return spandrel; }
        public String primaryGlassId() { return primaryGlass; }
        public String secondaryGlassId() { return secondaryGlass; }
        public String pierId() { return pier; }
        public String neonId() { return neon; }
        public String slabId() { return slab; }

        public BlockState primaryWall() { return CityBlocks.block(primaryWall).defaultBlockState(); }
        public BlockState secondaryWall() { return CityBlocks.block(secondaryWall).defaultBlockState(); }
        public BlockState podiumWall() { return CityBlocks.block(podiumWall).defaultBlockState(); }
        public BlockState spandrel() { return CityBlocks.block(spandrel).defaultBlockState(); }
        public BlockState primaryGlass() { return CityBlocks.block(primaryGlass).defaultBlockState(); }
        public BlockState secondaryGlass() { return CityBlocks.block(secondaryGlass).defaultBlockState(); }
        public BlockState pier() { return CityBlocks.block(pier).defaultBlockState(); }
        public BlockState neon() { return CityBlocks.block(neon).defaultBlockState(); }
    }

    private CityPalette() {}

    public static Zone forDistrict(int district) {
        return switch (district) {
            case 4, 6, 9, 14 -> Zone.NEON_COMMERCE;
            case 2, 3, 12, 17 -> Zone.COLD_SCIENCE;
            case 10, 11, 18, 22, 23 -> Zone.HEAVY_DARK;
            case 8, 13, 19, 20, 21 -> Zone.ECO_WARM;
            default -> Zone.IVORY_CAMPUS;
        };
    }

    /** Low-saturation architectural accent spandrel replacing harsh primary-colored concrete bands. */
    public static BlockState accentSpandrel(int district) {
        Zone zone = forDistrict(district);
        return switch (district) {
            case 4, 14 -> CityBlocks.block("brushed_steel").defaultBlockState();
            case 6 -> CityBlocks.block("dark_panel_wall").defaultBlockState();
            case 7 -> CityBlocks.block("blue_panel_wall").defaultBlockState();
            case 13, 20 -> Blocks.SMOOTH_QUARTZ.defaultBlockState();
            case 15 -> CityBlocks.block("aluminum_panel").defaultBlockState();
            default -> zone.spandrel();
        };
    }

    /**
     * Remaps solid panel, glass, pillar, and neon materials on authored NBT templates
     * so 40 templates gain strong district identity and per-lot color variation without
     * altering doorways, interior shells, stairs, or collision boxes.
     */
    public static BlockState remapTemplateBlock(BlockState state, int district, long lotHash) {
        if (state == null || state.isAir()) return state;
        Zone zone = forDistrict(district);
        int variant = (int) Long.remainderUnsigned(lotHash >>> 16, 4);
        Block block = state.getBlock();

        if (block == CityBlocks.block("white_panel_wall")) {
            if (zone == Zone.IVORY_CAMPUS) {
                return variant == 3 ? CityBlocks.block("aluminum_panel").defaultBlockState() : state;
            }
            if (zone == Zone.ECO_WARM) {
                return variant % 2 == 0 ? Blocks.SMOOTH_QUARTZ.defaultBlockState() : state;
            }
            return variant % 2 == 0 ? zone.primaryWall() : zone.secondaryWall();
        }
        if (block == CityBlocks.block("aluminum_panel")) {
            return variant == 1 && zone == Zone.HEAVY_DARK
                    ? CityBlocks.block("dark_panel_wall").defaultBlockState()
                    : variant == 2 && zone == Zone.ECO_WARM
                    ? Blocks.SMOOTH_QUARTZ.defaultBlockState()
                    : state;
        }
        if (block == CityBlocks.block("blue_panel_wall")) {
            return switch (zone) {
                case NEON_COMMERCE -> variant == 0 ? CityBlocks.block("dark_panel_wall").defaultBlockState() : state;
                case HEAVY_DARK -> CityBlocks.block("brushed_steel").defaultBlockState();
                case ECO_WARM -> CityBlocks.block("aluminum_panel").defaultBlockState();
                default -> variant == 2 ? CityBlocks.block("brushed_steel").defaultBlockState() : state;
            };
        }
        if (block == CityBlocks.block("dark_panel_wall")) {
            if (zone == Zone.ECO_WARM && variant >= 2) return CityBlocks.block("aluminum_panel").defaultBlockState();
            if (zone == Zone.COLD_SCIENCE && variant == 1) return CityBlocks.block("brushed_steel").defaultBlockState();
            return state;
        }
        if (block == CityBlocks.block("curtain_glass_blue") || block == CityBlocks.block("curtain_glass_clear")) {
            return variant % 2 == 0 ? zone.primaryGlass() : zone.secondaryGlass();
        }
        if (block == CityBlocks.block("curtain_glass_teal")) {
            return zone == Zone.HEAVY_DARK ? CityBlocks.block("curtain_glass_smoke").defaultBlockState() : state;
        }
        if (block == CityBlocks.block("pillar_white") && (zone == Zone.NEON_COMMERCE || zone == Zone.HEAVY_DARK) && variant != 0) {
            BlockState replaced = CityBlocks.block("pillar_dark").defaultBlockState();
            if (state.hasProperty(RotatedPillarBlock.AXIS)) {
                replaced = replaced.setValue(RotatedPillarBlock.AXIS, state.getValue(RotatedPillarBlock.AXIS));
            }
            return replaced;
        }
        if (block == CityBlocks.block("pillar_dark") && (zone == Zone.IVORY_CAMPUS || zone == Zone.ECO_WARM) && variant == 0) {
            BlockState replaced = CityBlocks.block("pillar_white").defaultBlockState();
            if (state.hasProperty(RotatedPillarBlock.AXIS)) {
                replaced = replaced.setValue(RotatedPillarBlock.AXIS, state.getValue(RotatedPillarBlock.AXIS));
            }
            return replaced;
        }
        if (block == CityBlocks.block("neon_cyan") || block == CityBlocks.block("neon_magenta") || block == CityBlocks.block("neon_amber")) {
            if (zone == Zone.NEON_COMMERCE) {
                return CityBlocks.block(variant % 2 == 0 ? "neon_amber" : "neon_magenta").defaultBlockState();
            }
            return zone.neon();
        }
        return state;
    }
}
