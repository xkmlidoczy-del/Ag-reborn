package cn.aca.ultraman.world;

import cn.aca.ultraman.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 在全宇宙各行星首都原点 (0, 0) 附近通过存档级 SavedData 一次性安全建造星球标志性地标（V18.2 升级）：
 * - 既有五大维度：地球传承台座、M78 等离子火花塔、U40 多立克神庙、O-50 战士之巅光之环、怪兽墓场骸骨祭坛；
 * - V18.2 太阳系五大行星：
 *   1. EX-01 月球：露天阿波罗/TPC巨型着陆坪 + 北侧加压玻璃穹顶「TPC 卡罗月面基地」（内置维生信标与月华晶核）；
 *   2. EX-02 金星：悬浮于 Y=212m 温和浮云带的「科特队金星云端浮空科考飞艇站」（露天巨人停机甲板 + 双浮筒气囊舱 + 维生信标）；
 *   3. EX-03 火星：赤岩停机坪 + 北侧「TPC 火星植物园生态玻璃穹顶」（内置绿植灌溉生态圈与维生信标）；
 *   4. EX-04 木卫二：冰壳表面科考停机坪 + 垂直贯穿 10m 冰壳直通冰下暗海的「破冰潜航发光竖井」 + 海底耐压科考舱；
 *   5. EX-05 泰坦土卫六：海岸岬角停机坪 + 北侧「泰坦重烃蒸馏采集站与超低温精炼塔」。
 * - 所有地标的 (0, deckY, 0) 正上方严格保持露天净空，确保 4.6x 巨人化奥特曼降落展开零顶棚碰撞！
 */
public final class PlanetLandmarkPlacer {
    public static final String DATA_ID = "aca_ultraman_planet_landmarks";
    public static final int VENUS_FLOATING_STATION_DECK_Y = 212;

    private PlanetLandmarkPlacer() {}

    public static final class PlanetLandmarkSavedData extends SavedData {
        public static final SavedData.Factory<PlanetLandmarkSavedData> FACTORY =
                new SavedData.Factory<>(PlanetLandmarkSavedData::new, PlanetLandmarkSavedData::load, null);

        private final Set<String> builtDimensions = new LinkedHashSet<>();

        public PlanetLandmarkSavedData() {}

        public static PlanetLandmarkSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
            PlanetLandmarkSavedData data = new PlanetLandmarkSavedData();
            ListTag list = tag.getList("BuiltDimensions", Tag.TAG_STRING);
            for (int i = 0; i < list.size(); i++) {
                String id = list.getString(i);
                if (!id.isEmpty()) {
                    data.builtDimensions.add(id);
                }
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            ListTag list = new ListTag();
            for (String dim : builtDimensions) {
                list.add(StringTag.valueOf(dim));
            }
            tag.put("BuiltDimensions", list);
            return tag;
        }

        public boolean isBuilt(String dimKey) {
            return builtDimensions.contains(dimKey);
        }

        public void markBuilt(String dimKey) {
            if (builtDimensions.add(dimKey)) {
                setDirty();
            }
        }

        public void resetBuilt(String dimKey) {
            if (builtDimensions.remove(dimKey)) {
                setDirty();
            }
        }
    }

    public static PlanetLandmarkSavedData getSavedData(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(PlanetLandmarkSavedData.FACTORY, DATA_ID);
    }

    public static boolean isLandmarkBuilt(ServerLevel level, ResourceKey<Level> dim) {
        return getSavedData(level).isBuilt(dim.location().toString());
    }

    /**
     * 对金星等首都地标位于高空浮云层（Y=212）的特殊行星，在采样首都 (0, 0) 着陆高度前先行构建浮空站甲板，
     * 使超级红球降临首都 (0, 0) 时稳稳落在 Y=213 浮空科考站停机甲板上，避开下方 460°C 硫酸火山地狱！
     */
    public static void ensureFloatingLandmarkBeforeHeightSample(ServerLevel level, ResourceKey<Level> dim) {
        if (dim.equals(UltraDimensions.SOLAR_VENUS)) {
            ensureLandmark(level, dim, new BlockPos(0, VENUS_FLOATING_STATION_DECK_Y, 0));
        }
    }

    public static void ensureLandmark(ServerLevel level, ResourceKey<Level> dim, BlockPos center) {
        String key = dim.location().toString();
        PlanetLandmarkSavedData savedData = getSavedData(level);
        if (savedData.isBuilt(key)) return;
        savedData.markBuilt(key);

        // 预先加载地标覆盖邻域区块，确保跨区块圆顶与竖井完整生成
        for (int cx = (center.getX() - 24) >> 4; cx <= (center.getX() + 24) >> 4; cx++) {
            for (int cz = (center.getZ() - 28) >> 4; cz <= (center.getZ() + 20) >> 4; cz++) {
                level.getChunk(cx, cz);
            }
        }

        if (dim.equals(UltraDimensions.LAND_OF_LIGHT)) {
            buildSparkTower(level, center);
        } else if (dim.equals(UltraDimensions.PLANET_U40)) {
            buildU40Temple(level, center);
        } else if (dim.equals(UltraDimensions.PLANET_O50)) {
            buildO50RingAltar(level, center);
        } else if (dim.equals(UltraDimensions.MONSTER_GRAVEYARD)) {
            buildGraveyardAltar(level, center);
        } else if (dim.equals(UltraDimensions.SOLAR_MOON)) {
            buildLunarKaroDomeBase(level, center);
        } else if (dim.equals(UltraDimensions.SOLAR_VENUS)) {
            BlockPos floatingCenter = new BlockPos(center.getX(), VENUS_FLOATING_STATION_DECK_Y, center.getZ());
            buildVenusFloatingCloudStation(level, floatingCenter);
        } else if (dim.equals(UltraDimensions.SOLAR_MARS)) {
            buildMarsBiodomeOutpost(level, center);
        } else if (dim.equals(UltraDimensions.SOLAR_EUROPA)) {
            buildEuropaIceStationAndDiveShaft(level, center);
        } else if (dim.equals(UltraDimensions.SOLAR_SATURN_TITAN)) {
            buildTitanHydrocarbonOutpost(level, center);
        } else if (dim.equals(Level.OVERWORLD)) {
            buildAltarPedestal(level, center.offset(4, 0, 4), Blocks.QUARTZ_PILLAR, ModBlocks.OVERWORLD_ALTAR.get());
        }
    }

    // ==================== 既有奥特星系五大首都地标 ====================

    private static void buildSparkTower(ServerLevel level, BlockPos c) {
        buildBasePad(level, c, 7, Blocks.EMERALD_BLOCK, Blocks.SEA_LANTERN);
        BlockPos tower = c.offset(0, 0, -10);
        for (int y = 0; y < 22; y++) {
            int r = y < 4 ? 3 : (y < 14 ? 2 : 1);
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (Math.abs(dx) == r || Math.abs(dz) == r || y == 21) {
                        Block b = (y >= 16) ? Blocks.SEA_LANTERN : Blocks.EMERALD_BLOCK;
                        setSafeLandmarkBlock(level, tower.offset(dx, y, dz), b);
                    }
                }
            }
        }
        setSafeLandmarkBlock(level, c.offset(0, 1, -4), ModBlocks.M78_ALTAR.get());
    }

    private static void buildU40Temple(ServerLevel level, BlockPos c) {
        buildBasePad(level, c, 7, Blocks.QUARTZ_BLOCK, Blocks.GOLD_BLOCK);
        int[][] cols = {{-5, -5}, {5, -5}, {-5, 5}, {5, 5}};
        for (int[] p : cols) {
            for (int y = 1; y <= 8; y++) {
                setSafeLandmarkBlock(level, c.offset(p[0], y, p[1]), Blocks.QUARTZ_PILLAR);
            }
            setSafeLandmarkBlock(level, c.offset(p[0], 9, p[1]), Blocks.GLOWSTONE);
        }
        setSafeLandmarkBlock(level, c.offset(0, 1, -4), ModBlocks.U40_ALTAR.get());
    }

    private static void buildO50RingAltar(ServerLevel level, BlockPos c) {
        buildBasePad(level, c, 6, Blocks.PACKED_ICE, Blocks.BLUE_ICE);
        for (int a = 0; a < 16; a++) {
            double ang = a * Math.PI * 2 / 16.0;
            int rx = (int) Math.round(Math.cos(ang) * 4);
            int ry = (int) Math.round(Math.sin(ang) * 4) + 6;
            if (ry >= 1) {
                setSafeLandmarkBlock(level, c.offset(rx, ry, -6), Blocks.SEA_LANTERN);
            }
        }
        setSafeLandmarkBlock(level, c.offset(0, 1, -4), ModBlocks.O50_ALTAR.get());
    }

    private static void buildGraveyardAltar(ServerLevel level, BlockPos c) {
        buildBasePad(level, c, 7, Blocks.BLACKSTONE, Blocks.MAGMA_BLOCK);
        for (int dx = -4; dx <= 4; dx += 8) {
            for (int y = 1; y <= 6; y++) {
                setSafeLandmarkBlock(level, c.offset(dx, y, -5), Blocks.BONE_BLOCK);
            }
            setSafeLandmarkBlock(level, c.offset(dx, 7, -5), Blocks.SHROOMLIGHT);
        }
        setSafeLandmarkBlock(level, c.offset(0, 1, -4), ModBlocks.GRAVEYARD_ALTAR.get());
    }

    // ==================== V18.2 太阳系五大行星专属地标 ====================

    /**
     * EX-01 月球：露天巨人起降坪 (c) + 北侧「TPC 卡罗月面加压穹顶基地」(c.offset(0, 0, -14))
     */
    private static void buildLunarKaroDomeBase(ServerLevel level, BlockPos c) {
        buildBasePad(level, c, 6, Blocks.SMOOTH_QUARTZ, Blocks.IRON_BLOCK);
        setSafeLandmarkBlock(level, c, Blocks.SEA_LANTERN);

        BlockPos domeCenter = c.offset(0, 0, -14);
        buildGeodesicGlassDome(level, domeCenter, 7, Blocks.SMOOTH_QUARTZ, Blocks.IRON_BLOCK, Blocks.LIGHT_BLUE_STAINED_GLASS);
        setSafeLandmarkBlock(level, domeCenter.above(), ModBlocks.SOLAR_LIFE_SUPPORT_BEACON.get());
        setSafeLandmarkBlock(level, domeCenter.offset(-2, 1, 0), ModBlocks.LUNAR_SILVER_CRYSTAL_BLOCK.get());
        setSafeLandmarkBlock(level, domeCenter.offset(2, 1, 0), ModBlocks.OVERWORLD_ALTAR.get());

        // 停机坪至卡罗穹顶南门的连接栈桥
        for (int dz = -6; dz >= -7; dz--) {
            for (int dx = -1; dx <= 1; dx++) {
                setSafeLandmarkBlock(level, c.offset(dx, 0, dz), Blocks.IRON_BLOCK);
            }
        }
    }

    /**
     * EX-02 金星：Y=212m 温和浮云带「科特队金星云端浮空科考飞艇站」
     */
    private static void buildVenusFloatingCloudStation(ServerLevel level, BlockPos c) {
        // 1. 露天巨人起降甲板 (13x13, Y=212) + 底部高压金刚石云母与金边浮空吊舱托架
        for (int dx = -6; dx <= 6; dx++) {
            for (int dz = -6; dz <= 6; dz++) {
                boolean rim = Math.abs(dx) == 6 || Math.abs(dz) == 6;
                boolean cross = (dx == 0 && Math.abs(dz) <= 2) || (dz == 0 && Math.abs(dx) <= 2);
                Block deckBlock = cross ? Blocks.SEA_LANTERN : (rim ? Blocks.GOLD_BLOCK : Blocks.SMOOTH_QUARTZ);
                setSafeLandmarkBlock(level, c.offset(dx, 0, dz), deckBlock);
                if (Math.abs(dx) <= 4 && Math.abs(dz) <= 4) {
                    setSafeLandmarkBlock(level, c.offset(dx, -1, dz), Blocks.IRON_BLOCK);
                }
                for (int dy = 1; dy <= 10; dy++) {
                    clearAirIfNoBlockEntity(level, c.offset(dx, dy, dz));
                }
            }
        }
        // 左右两侧硅基氦气浮空飞艇侧囊
        for (int side : new int[]{-8, 8}) {
            for (int dz = -16; dz <= 4; dz++) {
                for (int dy = -1; dy <= 2; dy++) {
                    Block pontoon = (dy == 2) ? Blocks.YELLOW_TERRACOTTA : Blocks.WHITE_CONCRETE;
                    setSafeLandmarkBlock(level, c.offset(side, dy, dz), pontoon);
                }
            }
            setSafeLandmarkBlock(level, c.offset(side, 0, -6), ModBlocks.VENUS_DIAMOND_MICA_BLOCK.get());
        }

        // 2. 北侧加压科考飞艇主舱 (Y=212, Z=-13)
        BlockPos cabin = c.offset(0, 0, -13);
        buildGeodesicGlassDome(level, cabin, 6, Blocks.SMOOTH_QUARTZ, Blocks.GOLD_BLOCK, Blocks.YELLOW_STAINED_GLASS);
        setSafeLandmarkBlock(level, cabin.above(), ModBlocks.SOLAR_LIFE_SUPPORT_BEACON.get());
        setSafeLandmarkBlock(level, cabin.offset(2, 1, 0), ModBlocks.VENUS_DIAMOND_MICA_BLOCK.get());
    }

    /**
     * EX-03 火星：赤岩停机坪 + 北侧「TPC 火星植物园生态玻璃穹顶」
     */
    private static void buildMarsBiodomeOutpost(ServerLevel level, BlockPos c) {
        buildBasePad(level, c, 6, Blocks.CUT_RED_SANDSTONE, Blocks.COPPER_BLOCK);
        setSafeLandmarkBlock(level, c, Blocks.SEA_LANTERN);

        BlockPos dome = c.offset(0, 0, -15);
        buildGeodesicGlassDome(level, dome, 8, Blocks.GRASS_BLOCK, Blocks.COPPER_BLOCK, Blocks.TINTED_GLASS);
        // 生态穹顶内部绿植与灌溉水源
        setSafeLandmarkBlock(level, dome.above(), ModBlocks.SOLAR_LIFE_SUPPORT_BEACON.get());
        setSafeLandmarkBlock(level, dome.offset(-3, 0, -2), Blocks.WATER);
        setSafeLandmarkBlock(level, dome.offset(3, 0, -2), Blocks.WATER);
        setSafeLandmarkBlock(level, dome.offset(-2, 1, 2), Blocks.AZALEA_LEAVES);
        setSafeLandmarkBlock(level, dome.offset(2, 1, 2), Blocks.OAK_LEAVES);
        setSafeLandmarkBlock(level, dome.offset(0, 1, -3), ModBlocks.MARS_DORMANT_SPORE_NODULE.get());
    }

    /**
     * EX-04 木卫二欧罗巴：冰面停机坪 + 贯穿冰壳的「破冰潜航发光竖井」+ 冰下深海耐压科考舱
     */
    private static void buildEuropaIceStationAndDiveShaft(ServerLevel level, BlockPos c) {
        buildBasePad(level, c, 6, Blocks.PACKED_ICE, Blocks.PRISMARINE_BRICKS);
        setSafeLandmarkBlock(level, c, Blocks.SEA_LANTERN);

        // 北侧冰面耐压前哨穹顶
        BlockPos surfacePod = c.offset(0, 0, -13);
        buildGeodesicGlassDome(level, surfacePod, 6, Blocks.PRISMARINE_BRICKS, Blocks.BLUE_ICE, Blocks.CYAN_STAINED_GLASS);
        setSafeLandmarkBlock(level, surfacePod.above(), ModBlocks.SOLAR_LIFE_SUPPORT_BEACON.get());
        setSafeLandmarkBlock(level, surfacePod.offset(2, 1, 0), ModBlocks.EUROPA_ICE_VII_BLOCK.get());

        // 东侧 (c.offset(8, 0, 0)) 垂直贯穿冰壳直达 Y=88 冰下海洋的 3x3 破冰潜航发光竖井
        BlockPos shaftTop = c.offset(8, 0, 0);
        for (int y = shaftTop.getY(); y >= 87; y--) {
            for (int dx = -2; dx <= 2; dx++) {
                for (int dz = -2; dz <= 2; dz++) {
                    BlockPos p = new BlockPos(shaftTop.getX() + dx, y, shaftTop.getZ() + dz);
                    boolean ringWall = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                    if (ringWall) {
                        Block wallBlock = (y % 3 == 0) ? Blocks.SEA_LANTERN : Blocks.PRISMARINE_BRICKS;
                        setSafeLandmarkBlock(level, p, wallBlock);
                    } else {
                        setSafeLandmarkBlock(level, p, (y <= 90) ? Blocks.WATER : Blocks.AIR);
                    }
                }
            }
        }

        // 竖井正下方海底（Y=26）建造一座深海耐压热泉观测站台与生物冷光簇
        BlockPos abyssPod = new BlockPos(shaftTop.getX(), 26, shaftTop.getZ());
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                setSafeLandmarkBlock(level, abyssPod.offset(dx, 0, dz), Blocks.PRISMARINE_BRICKS);
            }
        }
        setSafeLandmarkBlock(level, abyssPod.above(), ModBlocks.SOLAR_LIFE_SUPPORT_BEACON.get());
        setSafeLandmarkBlock(level, abyssPod.offset(2, 1, 0), ModBlocks.EUROPA_BIOLUM_CORAL.get());
        setSafeLandmarkBlock(level, abyssPod.offset(-2, 1, 0), ModBlocks.EUROPA_BIOLUM_CORAL.get());
    }

    /**
     * EX-05 土星环与泰坦星：海岸停机坪 + 北侧「泰坦重烃蒸馏采集站与超低温精炼塔」
     */
    private static void buildTitanHydrocarbonOutpost(ServerLevel level, BlockPos c) {
        buildBasePad(level, c, 6, Blocks.DEEPSLATE_TILES, Blocks.COPPER_BLOCK);
        setSafeLandmarkBlock(level, c, Blocks.SEA_LANTERN);

        BlockPos outpost = c.offset(0, 0, -14);
        buildGeodesicGlassDome(level, outpost, 6, Blocks.DEEPSLATE_TILES, Blocks.COPPER_BLOCK, Blocks.ORANGE_STAINED_GLASS);
        setSafeLandmarkBlock(level, outpost.above(), ModBlocks.SOLAR_LIFE_SUPPORT_BEACON.get());
        setSafeLandmarkBlock(level, outpost.offset(-2, 1, 0), ModBlocks.TITAN_CRYOVOLCANIC_CORE.get());
        setSafeLandmarkBlock(level, outpost.offset(2, 1, 0), ModBlocks.TITAN_THOLIN_SHALE.get());

        // 左右两座 10m 高重烃低温分馏塔
        for (int tx : new int[]{-8, 8}) {
            BlockPos towerBase = outpost.offset(tx, 0, 0);
            for (int y = 0; y <= 9; y++) {
                Block tb = (y % 3 == 2) ? Blocks.SEA_LANTERN : Blocks.COPPER_BLOCK;
                setSafeLandmarkBlock(level, towerBase.above(y), tb);
            }
            setSafeLandmarkBlock(level, towerBase.above(10), Blocks.LIGHTNING_ROD);
        }
    }

    // ==================== 通用穹顶与安全底座构建工具 ====================

    private static void buildGeodesicGlassDome(
            ServerLevel level, BlockPos center, int radius, Block floorBlock, Block rimBlock, Block glassBlock
    ) {
        int rSq = radius * radius;
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                int horizSq = dx * dx + dz * dz;
                if (horizSq > rSq) continue;
                boolean floorRim = horizSq >= (radius - 1) * (radius - 1);
                setSafeLandmarkBlock(level, center.offset(dx, 0, dz), floorRim ? rimBlock : floorBlock);

                for (int dy = 1; dy <= radius; dy++) {
                    int distSq = horizSq + dy * dy;
                    BlockPos bp = center.offset(dx, dy, dz);
                    if (distSq > rSq) continue;
                    // 南向正门留出 3x3 气闸门敞口供人类玩家自由进出加压穹顶
                    boolean southDoorway = (dz >= radius - 2 && Math.abs(dx) <= 1 && dy <= 3);
                    if (southDoorway) {
                        clearAirIfNoBlockEntity(level, bp);
                    } else if (distSq >= (radius - 1) * (radius - 1)) {
                        boolean rib = (dx == 0 || dz == 0);
                        setSafeLandmarkBlock(level, bp, rib ? rimBlock : glassBlock);
                    } else {
                        clearAirIfNoBlockEntity(level, bp);
                    }
                }
            }
        }
    }

    private static void buildAltarPedestal(ServerLevel level, BlockPos pos, Block base, Block altar) {
        setSafeLandmarkBlock(level, pos, base);
        setSafeLandmarkBlock(level, pos.above(), altar);
    }

    private static void buildBasePad(ServerLevel level, BlockPos c, int r, Block main, Block trim) {
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                boolean border = Math.abs(dx) == r || Math.abs(dz) == r;
                setSafeLandmarkBlock(level, c.offset(dx, 0, dz), border ? trim : main);
                for (int dy = 1; dy <= 10; dy++) {
                    clearAirIfNoBlockEntity(level, c.offset(dx, dy, dz));
                }
            }
        }
    }

    private static void clearAirIfNoBlockEntity(ServerLevel level, BlockPos pos) {
        if (level.getBlockEntity(pos) == null) {
            level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
    }

    private static void setSafeLandmarkBlock(ServerLevel level, BlockPos pos, Block block) {
        if (level.getBlockEntity(pos) == null) {
            level.setBlockAndUpdate(pos, block.defaultBlockState());
        }
    }
}
