package cn.academy.port.city;

import cn.academy.port.agri.AcademyCropBlock;
import cn.academy.port.agri.AgriContent;
import cn.academy.port.agri.HydroponicPlanterBlock;
import cn.academy.port.agri.InductionCookerBlock;
import cn.academy.port.machine.MachineDevelopers;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * Six bespoke architectural special buildings occupying ~28% of eligible procedural lots.
 * All structures are purely deterministic functions of (seed, x, z) with walkable stairwells,
 * clear ground-level street entrances, themed furniture clusters, and L1–L4 container loot.
 */
public final class CitySpecialBuildings {
    public enum Type {
        HYDROPONIC_TOWER("hydroponic_tower", "greenhouse", "温室 / GREENHOUSE", 25, 4),
        CULINARY_CORNER("culinary_corner", "culinary", "餐饮 / CULINARY", 21, 4),
        TWIN_LAB_TOWER("twin_lab_tower", "lab", "实验室 / LABORATORY", 33, 6),
        ATRIUM_ACADEMY("atrium_academy", "academic", "教室 / CLASSROOM", 18, 3),
        MECH_HANGAR("mech_hangar", "hangar", "整备库 / HANGAR", 20, 2),
        DARK_ABANDONED_LAB("dark_abandoned", "lab", "暗部遗址 / ARCHIVE", 17, 3);

        private final String id;
        private final String theme;
        private final String useName;
        private final int top;
        private final int floors;

        Type(String id, String theme, String useName, int top, int floors) {
            this.id = id;
            this.theme = theme;
            this.useName = useName;
            this.top = top;
            this.floors = floors;
        }

        public String id() { return id; }
        public String theme() { return theme; }
        public String useName() { return useName; }
        public int top() { return top; }
        public int floors() { return floors; }
    }

    private static final List<String> HYDROPONIC_CROPS = List.of(
            "tomato", "strawberry", "corn", "soybean", "tea_bush", "coffee_bush", "scallion", "rice"
    );

    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState PAVE = CityBlocks.block("plaza_tile").defaultBlockState();
    private static final BlockState FLOOR = CityBlocks.block("composite_floor").defaultBlockState();
    private static final BlockState CONCRETE = CityBlocks.block("reinforced_concrete").defaultBlockState();
    private static final BlockState STEEL = CityBlocks.block("brushed_steel").defaultBlockState();

    private CitySpecialBuildings() {}

    public static boolean ownsLot(long seed, int x, int z) {
        return at(seed, x, z) != null;
    }

    public static Column at(long seed, int x, int z) {
        int lx = Math.floorMod(x + CityPlan.HALF, CityPlan.CELL);
        int lz = Math.floorMod(z + CityPlan.HALF, CityPlan.CELL);
        if (lx < CityPlan.ARTERIAL_HALF || lx >= CityPlan.CELL - CityPlan.ARTERIAL_HALF
                || lz < CityPlan.ARTERIAL_HALF || lz >= CityPlan.CELL - CityPlan.ARTERIAL_HALF) {
            return null;
        }
        int u = lx - CityPlan.ARTERIAL_HALF, w = lz - CityPlan.ARTERIAL_HALF;
        int ru = u % CityPlan.BLOCK, rw = w % CityPlan.BLOCK;
        if (ru < 12 || ru >= 60 || rw < 12 || rw >= 60) return null;
        int ox = x - ru + 12, oz = z - rw + 12;
        if (CityTemplateSites.at(seed, ox + 24, oz + 24) != null
                || CityDistrictLandmarks.ownsLot(ox + 24, oz + 24)) {
            return null;
        }
        var center = CityPlan.sample(seed, ox + 24, oz + 24);
        if (center.kind() != CityPlan.Kind.BUILDING || center.bw() == 0
                || center.district() < 1 || center.district() > 20) {
            return null;
        }
        long hash = center.hash();
        if (Long.remainderUnsigned(hash >>> 4, 7L) >= 2L) return null;

        Type type = pickType(center.district(), hash);
        return new Column(type, center.district(), ox, oz, ru - 12, rw - 12, hash);
    }

    private static Type pickType(int district, long hash) {
        int roll = (int) Long.remainderUnsigned(hash >>> 10, 20L);
        return switch (district) {
            case 8, 13, 19 -> roll < 10 ? Type.HYDROPONIC_TOWER : roll < 15 ? Type.CULINARY_CORNER : Type.ATRIUM_ACADEMY;
            case 4, 6, 7, 15 -> roll < 7 ? Type.CULINARY_CORNER : roll < 14 ? Type.ATRIUM_ACADEMY : Type.HYDROPONIC_TOWER;
            case 2, 3, 12, 17 -> roll < 11 ? Type.TWIN_LAB_TOWER : roll < 16 ? Type.MECH_HANGAR : Type.HYDROPONIC_TOWER;
            case 10, 18 -> roll < 10 ? Type.DARK_ABANDONED_LAB : roll < 17 ? Type.MECH_HANGAR : Type.TWIN_LAB_TOWER;
            case 1, 5, 16, 20 -> roll < 9 ? Type.ATRIUM_ACADEMY : roll < 15 ? Type.CULINARY_CORNER : Type.TWIN_LAB_TOWER;
            default -> Type.values()[roll % Type.values().length];
        };
    }

    public static void initialize(Column col, BlockPos pos, BlockEntity tile) {
        if (col == null || tile == null) return;
        if (tile instanceof LecternBlockEntity lectern) {
            String guide = col.type() == Type.DARK_ABANDONED_LAB ? "if_wiring_card" : "ability_development_guide";
            lectern.setBook(CityGoods.referenceBook(guide));
            return;
        }
        if (tile instanceof CityInteriorContent.StorageEntity box && box.getLootTable() == null && box.isEmpty()) {
            String containerId = BuiltInRegistries.BLOCK.getKey(tile.getBlockState().getBlock()).getPath();
            if (containerId.startsWith("city_")) containerId = containerId.substring(5);
            int floorIdx = Math.max(0, Math.min(col.type().floors() - 1, pos.getY() / 5));
            String groupId = "special:" + col.type().id() + ":" + col.ox() + ":" + col.oz();
            long seed = 20261103L;
            CityLootTables.assign(groupId, col.type().theme(), col.type().useName(), containerId,
                            floorIdx, col.type().floors(), pos, seed)
                    .ifPresent(key -> box.setLootTable(key, CityLootTables.deterministicSeed(seed, pos)));
        }
    }

    public record Column(Type type, int district, int ox, int oz, int a, int b, long hash) {
        public int top() { return type.top(); }

        public BlockState block(int y) {
            if (y < -1) return null;
            if (y > top()) return AIR;
            return switch (type) {
                case HYDROPONIC_TOWER -> hydroponicTower(y);
                case CULINARY_CORNER -> culinaryCorner(y);
                case TWIN_LAB_TOWER -> twinLabTower(y);
                case ATRIUM_ACADEMY -> atriumAcademy(y);
                case MECH_HANGAR -> mechHangar(y);
                case DARK_ABANDONED_LAB -> darkAbandonedLab(y);
            };
        }

        // ------------------------------------------------------------ Shared helpers
        private static BlockState city(String id) { return CityBlocks.block(id).defaultBlockState(); }
        private static BlockState furn(String id) { return CityInteriorContent.state(id); }
        private static BlockState furn(String id, Direction facing) {
            return furn(id).setValue(HorizontalDirectionalBlock.FACING, facing);
        }
        private static BlockState conn(String id, Direction facing, int pos, int min, int max) {
            return CityInteriorContent.connectedState(id, facing, CityInteriorContent.runPart(facing, pos, min, max));
        }
        private static BlockState lantern() {
            return Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, false).setValue(LanternBlock.WATERLOGGED, false);
        }
        private static BlockState leaves(net.minecraft.world.level.block.Block block) {
            return block.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        }
        private static boolean between(int v, int lo, int hi) { return v >= lo && v <= hi; }
        private static boolean lampGrid(int a, int b, int x0, int x1, int z0, int z1) {
            boolean grid = (a - x0) % 4 == 2 && (b - z0) % 4 == 2;
            boolean corner = (a == x0 + 2 || a == x1 - 2) && (b == z0 + 2 || b == z1 - 2);
            return grid || corner;
        }

        /** Walkable 2-wide switchback stairwell inside a 5x4 box [sx..sx+4, sz..sz+3], 5-block storey rise. */
        private BlockState stairwell(int y, int sx, int sz, int topFloorY, boolean dark) {
            if (!between(a, sx, sx + 4) || !between(b, sz, sz + 3) || y < 0 || y >= topFloorY + 4) return null;
            if (y >= topFloorY) return AIR;
            int k = y % 5;
            BlockState stairBlock = (dark ? Blocks.STONE_BRICK_STAIRS : Blocks.SMOOTH_QUARTZ_STAIRS).defaultBlockState();
            BlockState slabFloor = dark ? Blocks.STONE_BRICKS.defaultBlockState() : FLOOR;
            int sa = a - sx, sb = b - sz;
            if (sa <= 1) {
                if (sb == 0 && k == 0) return stairBlock.setValue(StairBlock.FACING, Direction.SOUTH);
                if (sb == 1 && k == 1) return stairBlock.setValue(StairBlock.FACING, Direction.SOUTH);
                if (sb == 2 && k == 2) return stairBlock.setValue(StairBlock.FACING, Direction.SOUTH);
                if (sb == 3 && k == 2) return slabFloor;
                return AIR;
            }
            if (sa == 2) {
                if (sb == 3 && k == 2) return furn("interior_lamp");
                return AIR;
            }
            if (sb == 3 && k == 2) return slabFloor;
            if (sb == 2 && k == 3) return stairBlock.setValue(StairBlock.FACING, Direction.NORTH);
            if (sb == 1 && k == 4) return stairBlock.setValue(StairBlock.FACING, Direction.NORTH);
            if (sb == 0 && k == 4) return slabFloor;
            return AIR;
        }

        // ------------------------------------------------------------ 1. Vertical Hydroponic Tower
        private BlockState hydroponicTower(int y) {
            if (y == -1) {
                if (between(a, 21, 26) && b <= 6) return PAVE;
                if (between(a, 5, 42) && between(b, 7, 40)) return FLOOR;
                return between(a, 2, 45) && between(b, 2, 45) ? Blocks.GRASS_BLOCK.defaultBlockState() : PAVE;
            }
            int f = y / 5, k = y % 5;
            // Stepped setbacks shrink each storey by 2 blocks per side
            if (f <= 3) {
                int inset = f * 2;
                int x0 = 4 + inset, x1 = 43 - inset, z0 = 6 + inset, z1 = 41 - inset;
                if (between(a, x0, x1) && between(b, z0, z1)) {
                    BlockState stair = stairwell(y, 12, 14, 15, false);
                    if (stair != null) return stair;
                    boolean edge = a == x0 || a == x1 || b == z0 || b == z1;
                    boolean corner = (a == x0 || a == x1) && (b == z0 || b == z1);
                    if (k == 4 && f == 3) {
                        if (edge) return city("brushed_steel");
                        return (a + b) % 4 == 0 ? furn("interior_lamp") : city("curtain_glass_clear");
                    }
                    if (edge) {
                        if (f == 0 && b == z0 && between(a, 22, 25) && k <= 2) return AIR;
                        if (f == 0 && b == z0 && between(a, 21, 26) && k == 3) return city("neon_cyan");
                        if (corner || (a % 6 == 0 || b % 6 == 0)) return city("pillar_white");
                        if (k == 0) return city("white_panel_wall");
                        return city("curtain_glass_clear");
                    }
                    if (k == 4) return lampGrid(a, b, x0, x1, z0, z1) ? furn("interior_lamp") : FLOOR;
                    if (k == 0 && f > 0 && ((b == 18 && between(a, 12, 16)) || ((a == 11 || a == 17) && between(b, 14, 18)))) {
                        return Blocks.IRON_BARS.defaultBlockState();
                    }
                    // Central water circulation column
                    if (between(a, 22, 25) && between(b, 22, 25)) {
                        if (between(a, 23, 24) && between(b, 23, 24)) return Blocks.WATER.defaultBlockState();
                        return city("curtain_glass_teal");
                    }
                    // Hydroponic planter rows + planted crops
                    if (between(a, 19, 31) && (b == 19 || b == 28 || b == 31) && a % 2 == 1 && Math.abs(a - 23.5) > 2.5) {
                        if (k == 0) return AgriContent.HYDROPONIC_PLANTER.get().defaultBlockState().setValue(HydroponicPlanterBlock.LIT, true);
                        if (k == 1) {
                            String cropId = HYDROPONIC_CROPS.get(Math.floorMod((int) hash + f + a / 2 + b, HYDROPONIC_CROPS.size()));
                            var cropBlock = AgriContent.CROP_BLOCKS.get(cropId).get();
                            BlockState crop = cropBlock.defaultBlockState();
                            if (cropBlock instanceof AcademyCropBlock ac) crop = ac.getStateForAge(2 + ((f + a) & 1));
                            return crop;
                        }
                    }
                    if (f <= 2 && k == 0 && a == 19 && b == 16) return furn("lab_bench", Direction.NORTH);
                    if (f <= 2 && k == 0 && a == 20 && b == 16) return furn("study_desk");
                    if (f <= 2 && k == 0 && a == 20 && b == 17) return furn("chair", Direction.NORTH);
                    if (k == 0 && b == z1 - 1 && a == x1 - 2) {
                        return f == 3 ? furn("security_safe", Direction.NORTH) : furn("cabinet", Direction.NORTH);
                    }
                    if (k == 0 && b == z1 - 1 && (a == x0 + 2 || a == x0 + 5)) {
                        return furn("cabinet", Direction.NORTH);
                    }
                    if (k == 0 && f <= 1 && a == x0 + 2 && (b == 23 || b == 24)) return conn("bench", Direction.EAST, b, 23, 24);
                    if (f == 0 && k == 0 && a == 38 && b == 9) return furn("vending_machine", Direction.SOUTH);
                    if (f == 0 && k == 0 && a == 8 && b == 9) return furn("tall_potted_plant");
                    if (f <= 2 && k == 0 && (((a == 21 || a == 26) && between(b, 22, 25)) || ((b == 21 || b == 26) && between(a, 22, 25)))) {
                        return Blocks.GREEN_CARPET.defaultBlockState();
                    }
                    return AIR;
                }
                // Exterior 2-block setback green terrace ring for f = 1..3: white planter curb on outer rim, grass + trees on inner rim
                if (f >= 1) {
                    int px0 = 4 + (f - 1) * 2, px1 = 43 - (f - 1) * 2, pz0 = 6 + (f - 1) * 2, pz1 = 41 - (f - 1) * 2;
                    if (between(a, px0, px1) && between(b, pz0, pz1)) {
                        boolean curb = a == px0 || a == px1 || b == pz0 || b == pz1;
                        if (curb) {
                            if (k == 0) return city("white_panel_wall");
                            if (k == 1 && (a == px0 || a == px1) && (b == pz0 || b == pz1)) return lantern();
                        } else {
                            if (k == 0) return Blocks.GRASS_BLOCK.defaultBlockState();
                            if (k == 1 && (a + b) % 3 == 0) return leaves(AgriContent.FRUIT_LEAVES.get(f == 1 ? "citrus" : f == 2 ? "osmanthus" : "plum").get());
                        }
                    }
                }
                if (y == 0 && (((a == 2 || a == 45) && (b == 2 || b == 45)) || ((a == 20 || a == 27) && b == 4))) {
                    return furn("bollard_light");
                }
                return AIR;
            }
            // Glass dome crown (y = 20..25)
            int dy = y - 20;
            int dx0 = 12 + dy, dx1 = 35 - dy, dz0 = 14 + dy, dz1 = 33 - dy;
            if (dx0 <= dx1 && dz0 <= dz1 && between(a, dx0, dx1) && between(b, dz0, dz1)) {
                boolean rim = a == dx0 || a == dx1 || b == dz0 || b == dz1;
                if (rim) return (a == 23 || b == 23) ? STEEL : city("curtain_glass_teal");
                return y == 25 ? city("neon_cyan") : AIR;
            }
            return AIR;
        }

        // ------------------------------------------------------------ 2. Culinary Corner
        private BlockState culinaryCorner(int y) {
            boolean inFoot = between(a, 4, 43) && between(b, 6, 39) && (a + b >= 16);
            if (y == -1) {
                if (between(a, 20, 26) && b <= 6 || (a <= 12 && b <= 14)) return PAVE;
                if (inFoot) return b >= 28 ? FLOOR : Blocks.BIRCH_PLANKS.defaultBlockState();
                return between(a, 2, 45) && between(b, 2, 43) ? PAVE : PAVE;
            }
            // Projecting awning over north street & chamfered corner at y = 3
            if (y == 3 && !inFoot && between(a, 3, 43) && between(b, 4, 15) && (a + b >= 13 && (b == 4 || b == 5 || a + b <= 16))) {
                return (a % 2 == 0) ? Blocks.ORANGE_TERRACOTTA.defaultBlockState() : city("white_panel_slab").setValue(SlabBlock.TYPE, SlabType.TOP);
            }
            if (y > 19) return AIR;
            // F2 outdoor dining terrace cutout at front north [16..38, 6..11] for y >= 5
            int f = y / 5, k = y % 5;
            boolean f2Terrace = f == 1 && between(a, 16, 38) && between(b, 6, 11);
            boolean building = inFoot && (f == 0 || !between(a, 16, 38) || !between(b, 6, 11) || f >= 2);
            if (f2Terrace) {
                if (k == 4) return b == 6 ? city("white_panel_wall") : FLOOR;
                if (k == 0 && (b == 6 || a == 16 || a == 38)) return city("curtain_glass_clear");
                if (k == 0 && (b == 9) && (a == 20 || a == 26 || a == 32)) return furn("cafe_counter", Direction.SOUTH);
                if (k == 0 && (b == 8 || b == 10) && (a == 20 || a == 26 || a == 32)) return furn("bar_stool");
                if (k == 0 && b == 7 && (a == 18 || a == 36)) return lantern();
                if (k == 0 && b == 7 && a == 27) return furn("bollard_light");
                return AIR;
            }
            if (!building) {
                if (y == 0 && (((a == 19 || a == 26) && b == 4) || (a == 3 && b == 13))) return furn("bollard_light");
                return AIR;
            }
            BlockState stair = stairwell(y, 11, 16, 15, false);
            if (stair != null) return stair;

            boolean edge = a == 4 || a == 43 || b == 6 || b == 39 || (a + b == 16)
                    || (f == 1 && ((b == 12 && between(a, 15, 39)) || ((a == 15 || a == 39) && between(b, 6, 12))));
            if (y == 19) return edge ? city("dark_panel_wall") : CONCRETE;
            if (edge) {
                if (f == 0 && (between(a, 21, 24) && b == 6 || (a + b == 16 && between(a, 6, 9))) && k <= 2) return AIR;
                if (f == 1 && b == 12 && between(a, 24, 26) && k <= 2) return AIR; // terrace door
                if (f == 0 && k >= 1 && k <= 2) return city("curtain_glass_clear");
                if (f == 0 && k == 3) return (b == 6 && between(a, 18, 30)) ? city("led_screen") : city("white_panel_wall");
                if (k == 0) return f == 0 ? city("dark_panel_wall") : Blocks.SMOOTH_QUARTZ.defaultBlockState();
                return k <= 2 ? city("curtain_glass_clear") : city("white_panel_wall");
            }
            if (k == 4) return lampGrid(a, b, 4, 43, 6, 39) ? furn("interior_lamp") : (f == 0 ? FLOOR : Blocks.BIRCH_PLANKS.defaultBlockState());

            // F1: Open Cafe & Kitchen
            if (f == 0) {
                if (k == 2 && a == 42 && (b == 16 || b == 26 || b == 34)) return furn("wall_sconce", Direction.WEST);
                if (k == 2 && a == 5 && (b == 20 || b == 30)) return furn("wall_sconce", Direction.EAST);
                if (b == 37 && between(a, 15, 34)) {
                    int s = (a - 15) % 5;
                    if (k == 0) return switch (s) {
                        case 0 -> furn("sink", Direction.NORTH);
                        case 1 -> AgriContent.PREP_BOARD.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, Direction.NORTH);
                        case 2 -> AgriContent.INDUCTION_COOKER.get().defaultBlockState().setValue(InductionCookerBlock.FACING, Direction.NORTH);
                        case 3 -> furn("display_fridge", Direction.NORTH);
                        default -> furn("cabinet", Direction.NORTH);
                    };
                    if (k == 2) return s == 2 ? furn("kitchen_hood", Direction.NORTH) : (s == 1 || s == 4) ? furn("wall_shelf", Direction.NORTH) : AIR;
                }
                if (b == 33 && between(a, 15, 32) && k == 0) return conn("cafe_counter", Direction.NORTH, a, 15, 32);
                if (b == 31 && between(a, 15, 32) && a % 2 == 1 && k == 0) return furn("bar_stool", Direction.SOUTH);
                if (b == 22 && between(a, 24, 38) && k == 0) return conn("sofa", Direction.NORTH, a, 24, 38);
                if (b == 20 && between(a, 24, 38) && a % 4 == 0 && k == 0) return furn("study_desk");
                if (b == 21 && between(a, 25, 37) && k == 0) return Blocks.BROWN_CARPET.defaultBlockState();
                // Left window lounge & 4 dining table clusters in main hall
                if (k == 0 && a == 6 && between(b, 28, 30)) return conn("sofa", Direction.EAST, b, 28, 30);
                if (k == 0 && a == 8 && b == 29) return furn("counter", Direction.WEST);
                if (k == 0 && a == 6 && b == 35) return furn("tall_potted_plant");
                if (k == 0 && (a == 16 || a == 20) && (b == 23 || b == 27)) return furn("study_desk");
                if (k == 0 && (a == 15 || a == 19) && (b == 23 || b == 27)) return furn("chair", Direction.EAST);
                if (k == 0 && (a == 17 || a == 21) && (b == 23 || b == 27)) return furn("chair", Direction.WEST);
                if (k == 0 && a == 18 && between(b, 22, 28)) return Blocks.ORANGE_CARPET.defaultBlockState();
                if (a == 41 && b == 12 && k == 0) return furn("vending_machine", Direction.WEST);
                if (a == 41 && b == 8 && k == 0) return furn("tall_potted_plant");
                return AIR;
            }
            // F2–F4: Upper residential apartments & top floor safe
            if (k == 0) {
                if (a == 39 && (b == 28 || b == 29)) return Blocks.LIGHT_BLUE_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.NORTH).setValue(BedBlock.PART, b == 29 ? BedPart.FOOT : BedPart.HEAD);
                if (a == 38 && b == 28) return furn("bedside");
                if (a == 39 && b == 20) return furn("study_desk");
                if (a == 39 && b == 21) return furn("chair", Direction.NORTH);
                if (a == 41 && b == 37) return f == 3 ? furn("security_safe", Direction.WEST) : furn("cabinet", Direction.WEST);
                if (a == 6 && b == 37) return furn("tall_potted_plant");
            }
            return AIR;
        }

        // ------------------------------------------------------------ 3. Twin Lab Tower
        private BlockState twinLabTower(int y) {
            boolean west = between(a, 4, 19) && between(b, 8, 39);
            boolean east = between(a, 28, 43) && between(b, 8, 39);
            boolean bridgeSpan = between(a, 20, 27) && between(b, 20, 27);
            boolean skybridge = bridgeSpan && (between(y, 9, 13) || between(y, 19, 23));
            if (y == -1) {
                if (west || east) return FLOOR;
                if (between(a, 10, 37) && b <= 7) return PAVE;
                if (between(a, 20, 27) && between(b, 8, 39)) return (a >= 22 && a <= 25) ? PAVE : Blocks.GRASS_BLOCK.defaultBlockState();
                return PAVE;
            }
            if (y == 0 && (a == 21 || a == 26) && (b == 10 || b == 18 || b == 28 || b == 36)) return furn("bollard_light");
            if (y > 29) {
                // Rooftop glass domes on both towers (y = 30..33)
                int dy = y - 30;
                boolean wDome = between(a, 7 + dy, 16 - dy) && between(b, 14 + dy, 33 - dy);
                boolean eDome = between(a, 31 + dy, 40 - dy) && between(b, 14 + dy, 33 - dy);
                if (wDome || eDome) {
                    boolean rim = a == 7 + dy || a == 16 - dy || a == 31 + dy || a == 40 - dy || b == 14 + dy || b == 33 - dy;
                    return rim ? city("curtain_glass_teal") : (y == 33 ? city("neon_cyan") : AIR);
                }
                return AIR;
            }
            if (skybridge) {
                if (y == 9 || y == 19) return FLOOR;
                if (y == 13 || y == 23) return (a % 3 == 0) ? furn("interior_lamp") : STEEL;
                if (b == 20 || b == 27) return city("curtain_glass_teal");
                return AIR;
            }
            if (!west && !east) return AIR;

            int f = y / 5, k = y % 5;
            if (west) {
                BlockState stair = stairwell(y, 11, 14, 25, false);
                if (stair != null) return stair;
            }
            if (east) {
                BlockState stair = stairwell(y, 33, 14, 25, false);
                if (stair != null) return stair;
            }
            int x0 = west ? 4 : 28, x1 = west ? 19 : 43;
            boolean edge = a == x0 || a == x1 || b == 8 || b == 39;
            if (y == 29) return edge ? STEEL : lampGrid(a, b, x0, x1, 8, 39) ? furn("interior_lamp") : CONCRETE;
            if (edge) {
                // Skybridge portal cutouts at F3 (y=10..12) and F5 (y=20..22)
                if ((f == 2 || f == 4) && ((west && a == 19) || (east && a == 28)) && between(b, 21, 26) && k <= 2) return AIR;
                if (f == 0 && b == 8 && ((west && between(a, 10, 13)) || (east && between(a, 34, 37))) && k <= 2) return AIR;
                if (k == 0) return STEEL;
                if (a == x0 || a == x1 ? b % 5 == 0 : a % 5 == 0) return city("pillar_white");
                return k <= 2 ? city("curtain_glass_teal") : city("white_panel_wall");
            }
            if (k == 4) return lampGrid(a, b, x0, x1, 8, 39) ? furn("interior_lamp") : FLOOR;
            if (k == 0) {
                if (a == (west ? 6 : 41) && between(b, 18, 35) && b % 3 == 0) {
                    return furn((b % 6 == 0) ? "bio_pod" : "server_cabinet", west ? Direction.EAST : Direction.WEST);
                }
                if (a == (west ? 12 : 35) && b == 28 && (f % 2 == 0 || f == 5)) return furn("holo_table");
                if (east && f == 5 && a == 32 && (b == 31 || b == 32)) return conn("room_divider", Direction.EAST, b, 31, 32);
                if (east && f == 5 && b == 32 && (a == 35 || a == 38)) return furn(a == 35 ? "equipment_rack" : "lab_bench", Direction.NORTH);
                if (east && f == 5 && a == 35 && b == 35) return furn("security_safe", Direction.NORTH);
                if (east && f == 5 && a == 38 && b == 35) return MachineDevelopers.NORMAL.get().defaultBlockState();
                if (west && f == 0 && a == 17 && b == 12) return furn("vending_machine", Direction.WEST);
                if (f < 4 && a == (west ? 15 : 32) && b == 20) return furn("study_desk");
                if (f < 4 && a == (west ? 15 : 32) && b == 21) return furn("chair", Direction.NORTH);
                if ((west && between(a, 11, 14) || east && between(a, 34, 37)) && between(b, 20, 26)) return Blocks.CYAN_CARPET.defaultBlockState();
                if (a == (west ? 17 : 30) && b == 36) return furn("lab_bench");
                if (a == (west ? 15 : 32) && b == 36) return furn("cabinet", Direction.NORTH);
            }
            return AIR;
        }

        // ------------------------------------------------------------ 4. Atrium Academy
        private BlockState atriumAcademy(int y) {
            boolean west = between(a, 4, 17) && between(b, 6, 41);
            boolean east = between(a, 30, 43) && between(b, 6, 41);
            boolean south = between(a, 4, 43) && between(b, 29, 41);
            boolean northBridge = between(a, 18, 29) && between(b, 6, 12) && y >= 5;
            boolean inWing = west || east || south || northBridge;
            boolean court = between(a, 18, 29) && between(b, 13, 28);
            if (y == -1) {
                if (between(a, 21, 26) && b <= 12) return PAVE;
                if (court) return (between(a, 22, 25) || between(b, 19, 21)) ? PAVE : Blocks.GRASS_BLOCK.defaultBlockState();
                return inWing || (between(a, 4, 43) && between(b, 6, 12)) ? FLOOR : PAVE;
            }
            // Central courtyard cherry tree
            if (court) {
                int dx = Math.abs(a - 24), dz = Math.abs(b - 17);
                if (dx == 0 && dz == 0 && y <= 4) return Blocks.CHERRY_LOG.defaultBlockState();
                if ((y >= 3 && y <= 5 && dx <= 2 && dz <= 2 && dx + dz <= 3) || (y == 6 && dx + dz <= 1)) {
                    return leaves(Blocks.CHERRY_LEAVES);
                }
                if (y == 0 && (a == 20 || a == 27) && (b == 18 || b == 27)) return furn("bollard_light");
                if (y == 0 && (a == 20 || a == 27) && b == 24) return furn("bench", a == 20 ? Direction.EAST : Direction.WEST);
                if (y <= 3 && (a == 20 || a == 27) && b == 15) return y == 3 ? lantern() : city("pillar_white");
                return AIR;
            }
            // North entrance arch ground level (y=0..4, a=18..29, b=6..12)
            if (between(a, 18, 29) && between(b, 6, 12) && y < 5) {
                if (y == 4) return b == 6 ? city("white_panel_wall") : FLOOR;
                if (b == 6 && (a == 19 || a == 28) && y <= 3) return city("pillar_white");
                return AIR;
            }
            if (!inWing || y > 18) return AIR;
            // Accessible rooftop terrace (y = 15..18)
            if (y >= 15) {
                if (y == 15 && (a == 12 || a == 35) && b == 35) return lantern();
                if (y == 15 && (a == 12 || a == 35) && b == 9) return furn("bollard_light");
                boolean rim = a == 4 || a == 43 || b == 6 || b == 41 || (between(a, 17, 30) && (b == 12 || b == 29) && !(a > 17 && a < 30 && b > 12 && b < 29));
                if (y == 15) return rim ? city("curtain_glass_clear") : AIR;
                return AIR;
            }

            BlockState stair = stairwell(y, 11, 14, 15, false);
            if (stair != null) return stair;

            int f = y / 5, k = y % 5;
            boolean edge = a == 4 || a == 43 || b == 6 || b == 41
                    || (west && a == 17 && (f == 0 ? b <= 29 : between(b, 13, 29)))
                    || (east && a == 30 && (f == 0 ? b <= 29 : between(b, 13, 29)))
                    || (south && b == 29 && between(a, 17, 30))
                    || (northBridge && b == 12);
            if (y == 14) return edge ? city("white_panel_wall") : FLOOR;
            if (edge) {
                if (f == 0 && b == 29 && between(a, 22, 25) && k <= 2) return AIR;
                if (f == 0 && ((west && a == 17) || (east && a == 30)) && between(b, 19, 21) && k <= 2) return AIR;
                if (k == 0) return city("white_panel_wall");
                return k <= 2 ? city("curtain_glass_blue") : city("blue_panel_wall");
            }
            if (k == 4 && !(south && f == 0)) return lampGrid(a, b, 4, 43, 6, 41) ? furn("interior_lamp") : FLOOR;
            // South double-height Lecture Atrium (y = 0..9)
            if (south && y < 9) {
                if (y == 2 || y == 6) {
                    if (a == 5 && (b == 32 || b == 36 || b == 39)) return furn("wall_sconce", Direction.EAST);
                    if (a == 42 && (b == 32 || b == 36 || b == 39)) return furn("wall_sconce", Direction.WEST);
                    if (b == 40 && (a == 10 || a == 16 || a == 31 || a == 37)) return furn("wall_sconce", Direction.NORTH);
                }
                if (y == 1 && b == 40 && between(a, 20, 27)) return conn("blackboard", Direction.NORTH, a, 20, 27);
                if (y == 0 && b == 38 && a == 23) return Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.NORTH).setValue(LecternBlock.HAS_BOOK, true);
                if (y == 0 && between(a, 16, 31) && (b == 33 || b == 35) && a % 2 == 0) return furn("study_desk");
                if (y == 0 && between(a, 16, 31) && (b == 34 || b == 36) && a % 2 == 0) return furn("chair", Direction.SOUTH);
                if (y == 0 && a == 23 && between(b, 31, 37)) return Blocks.BLUE_CARPET.defaultBlockState();
                if (y == 0 && (a == 7 || a == 40) && between(b, 32, 38)) {
                    return b % 3 == 0 ? furn("locker", a == 7 ? Direction.EAST : Direction.WEST) : Blocks.BOOKSHELF.defaultBlockState();
                }
                if (y == 0 && (a == 6 || a == 41) && b == 39) return furn("tall_potted_plant");
                return AIR;
            }
            // Wings F1–F3: Library / Study rooms + F3 safe
            if (k == 0) {
                if (a == 6 && between(b, 20, 36) && b % 3 == 0) return furn("locker", Direction.EAST);
                if (east && a == 41 && between(b, 16, 34)) return Blocks.BOOKSHELF.defaultBlockState();
                if (east && a == 35 && (b == 18 || b == 24)) return furn("study_desk");
                if (east && a == 35 && (b == 19 || b == 25)) return furn("chair", Direction.NORTH);
                if (east && f == 2 && a == 41 && b == 38) return furn("security_safe", Direction.WEST);
                if (east && f < 2 && a == 41 && b == 38) return furn("cabinet", Direction.WEST);
            }
            return AIR;
        }

        // ------------------------------------------------------------ 5. Mech & Fleet Hangar
        private BlockState mechHangar(int y) {
            boolean inBay = between(a, 4, 43) && between(b, 6, 41);
            if (y == -1) {
                if (!inBay) return PAVE;
                if (b == 8 && Math.floorMod(a, 4) < 2) return Blocks.YELLOW_CONCRETE.defaultBlockState();
                boolean bayOutline = ((a == 14 || a == 33) && between(b, 12, 30)) || ((b == 12 || b == 30) && between(a, 14, 33));
                if (bayOutline) return ((a + b) % 2 == 0 ? Blocks.YELLOW_CONCRETE : Blocks.BLACK_CONCRETE).defaultBlockState();
                return CONCRETE;
            }
            if (y == 0 && !inBay && (a == 15 || a == 32) && b == 4) return furn("bollard_light");
            if (!inBay || y > 19) return AIR;
            // Sawtooth clerestory roof y = 13..18
            if (y >= 13) {
                int saw = (b - 6) % 10;
                int ridgeY = 13 + saw / 2;
                boolean edge = a == 4 || a == 43 || b == 6 || b == 41;
                if (y == ridgeY) return saw == 9 ? city("curtain_glass_clear") : STEEL;
                if (saw == 9 && y >= 13 && y <= 17) return city("curtain_glass_clear");
                if (edge && y < ridgeY) return city("dark_panel_wall");
                return AIR;
            }
            BlockState stair = stairwell(y, 6, 14, 5, false);
            if (stair != null) return stair;
            boolean edge = a == 4 || a == 43 || b == 6 || b == 41;
            if (edge) {
                if (b == 6 && between(a, 18, 29) && y <= 6) return AIR; // Hangar main gate
                if (b == 6 && (a == 17 || a == 30) && y <= 7) return STEEL;
                if (b == 6 && between(a, 18, 29) && y == 7) return city("neon_amber");
                if (a % 8 == 4 || b % 8 == 6) return city("pillar_dark");
                if (y == 0) return CONCRETE;
                return y >= 8 && y <= 10 ? city("curtain_glass_teal") : city("dark_panel_wall");
            }
            // Raised mezzanine steel catwalk at y = 5
            boolean mezz = (between(a, 5, 11) || between(a, 36, 42) || between(b, 33, 40));
            if (mezz) {
                if (y == 4) return ((a == 8 || a == 39) && b % 4 == 2 || b == 36 && a % 4 == 0) ? furn("interior_lamp") : STEEL;
                boolean rail = (a == 11 && b < 33) || (a == 36 && b < 33) || (b == 33 && between(a, 11, 36));
                if (y == 5 && rail && !(between(a, 22, 25))) return Blocks.IRON_BARS.defaultBlockState();
                if (y == 5 && b == 39 && between(a, 16, 30)) {
                    if (a == 23) return furn("holo_table");
                    return furn(a % 2 == 0 ? "server_cabinet" : "equipment_rack", Direction.NORTH);
                }
                if (y == 5 && a == 40 && b == 38) return furn("security_safe", Direction.WEST);
                if (y == 5 && a == 38 && b == 38) return furn("cabinet", Direction.NORTH);
            }
            if (y == 2 || y == 8) {
                if (a == 5 && b % 6 == 2 && b >= 8 && b <= 38) return furn("wall_sconce", Direction.EAST);
                if (a == 42 && b % 6 == 2 && b >= 8 && b <= 38) return furn("wall_sconce", Direction.WEST);
                if (b == 40 && a % 6 == 2 && a >= 8 && a <= 38) return furn("wall_sconce", Direction.NORTH);
            }
            // Mezzanine support columns + ground floor diagnostic bays & tool racks
            if (y < 4 && (a == 11 || a == 36) && (b == 12 || b == 22 || b == 32)) return STEEL;
            if (y == 0 && a == 7 && between(b, 16, 28) && b % 4 == 0) return furn(b == 20 ? "holo_table" : "lab_bench", Direction.EAST);
            if (y == 0 && a == 39 && between(b, 16, 28) && b % 4 == 0) return furn(b == 20 ? "holo_table" : "lab_bench", Direction.WEST);
            if (y == 0 && a == 6 && b == 22) return furn("server_cabinet", Direction.EAST);
            if (y == 0 && a == 41 && b == 22) return furn("cabinet", Direction.WEST);
            if (y == 0 && b == 38 && between(a, 15, 32) && a % 4 == 0) return furn("lab_bench", Direction.NORTH);
            return AIR;
        }

        // ------------------------------------------------------------ 6. Dark-Side Abandoned Lab
        private BlockState darkAbandonedLab(int y) {
            boolean inFoot = between(a, 5, 42) && between(b, 7, 40);
            if (y == -1) {
                if (inFoot) return ((a * 17 + b * 31) % 7 == 0) ? Blocks.CRACKED_STONE_BRICKS.defaultBlockState() : CONCRETE;
                return PAVE;
            }
            if (!inFoot || y > 16) return AIR;
            BlockState stair = stairwell(y, 11, 14, 10, true);
            if (stair != null) return stair;
            int f = y / 5, k = y % 5;
            boolean edge = a == 5 || a == 42 || b == 7 || b == 40;
            if (y == 15) return edge ? city("dark_panel_wall") : CONCRETE;
            if (y == 16) return (a == 8 && b == 10) ? city("neon_amber") : AIR;
            if (edge) {
                // Barred front entrance; open breach on West wall (a==5, b=23..25)
                if (f == 0 && b == 7 && between(a, 21, 26) && k <= 2) return k <= 1 ? Blocks.IRON_BARS.defaultBlockState() : AIR;
                if (f == 0 && a == 5 && between(b, 23, 25) && k <= 2) return AIR;
                if (k == 0) return CONCRETE;
                if (k <= 2 && (a % 4 != 0 && b % 4 != 0)) {
                    long crack = Math.floorMod(hash + a * 31L + b * 17L + y * 13L, 7L);
                    return crack == 0 ? AIR : city("curtain_glass_smoke");
                }
                return Math.floorMod(hash + a * 37L + b * 53L + y * 19L, 11L) == 0 ? Blocks.MOSSY_STONE_BRICKS.defaultBlockState() : city("dark_panel_wall");
            }
            if (k == 4) {
                if (a % 6 == 0 && b % 6 == 0) return furn("interior_lamp").setValue(CityInteriorContent.LIT, (a + b) % 12 != 6);
                return CONCRETE;
            }
            if (k == 2 && (a == 6 || a == 41) && (b == 11 || b == 24 || b == 37)) {
                return furn("wall_sconce", a == 6 ? Direction.EAST : Direction.WEST).setValue(CityInteriorContent.LIT, (a + b + f) % 2 == 0);
            }
            if (k == 0) {
                if (a == 39 && between(b, 14, 34) && b % 4 == 0) return furn("bio_pod", Direction.WEST);
                if (a == 36 && b == 36 && f < 2) return furn("cabinet", Direction.NORTH);
                // F3 inner dark-side archive vault & connected archive dividers
                if (f == 2 && b == 28 && between(a, 24, 34) && a % 3 == 0) return furn(a % 2 == 0 ? "server_cabinet" : "equipment_rack", Direction.SOUTH);
                if (f == 2 && a == 28 && b == 33) return furn("holo_table");
                if (f == 2 && a == 22 && between(b, 30, 32)) return conn("room_divider", Direction.EAST, b, 30, 32);
                if (f < 2 && a == 20 && between(b, 14, 18) && b % 2 == 0) return Blocks.BOOKSHELF.defaultBlockState();
                if (f < 2 && between(a, 18, 22) && b == 22) return Blocks.MOSS_CARPET.defaultBlockState();
                if (f == 2 && a == 30 && b == 36) return furn("lab_bench", Direction.NORTH);
                if (f == 2 && a == 36 && b == 36) return furn("security_safe", Direction.NORTH);
                if (f == 2 && a == 33 && b == 36) return Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, Direction.NORTH).setValue(LecternBlock.HAS_BOOK, true);
                if (f == 0 && a == 24 && b == 24) return furn("holo_table");
            }
            return AIR;
        }
    }
}
