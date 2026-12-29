package cn.aca.ultraman.world;

import cn.aca.ultraman.registry.ModBlocks;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;

import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * 太阳系五大行星与六大远星/破碎星球高辨识度程序化地貌地形生成器（aca_ultraman:solar_planet）：
 * - moon             (EX-01 月球)：玄武岩静海灰白月壤、撞击环形山、永久阴影水冰坑与氦-3晶砂脉；
 * - venus            (EX-02 金星)：地表 Y=58..96 硫酸火山与熔岩破火山口 + 高空 Y=198..208 浮空云岛；
 * - mars             (EX-03 火星)：赤铁沙漠高原、水手号大裂谷、地下卤水古菌孢子洞窟与极地干冰白帽；
 * - europa           (EX-04 木卫二)：Y=90..102 裂冰壳 + 冰缝 + Y=18..89 全黑深海与黑烟囱发光热泉；
 * - titan            (EX-05 泰坦)：橙褐托林有机沙丘、克拉肯液态甲烷海(Y<=64)与氨水冰火山锥；
 * - namek            (碎裂那美克星)：翡翠海、平顶岩柱岛、金绿发光裂谷与漂浮裂陆块；
 * - krypton_doomsday (破碎末日氪星)：坎多白晶尖塔废墟、白炽熔岩深渊、绿氪石晶原与浮空裂板；
 * - prism_xmas       (棱镜水晶星)：镜湖冰谷与高耸紫晶/彩棱晶巨柱；
 * - empera_forge     (安培拉熔岩星)：黑曜石暗铁火山裂谷、熔岩海与金纹熔炉台地；
 * - l77              (狮子座 L77 星)：赤漠双日层状峡谷、裂纹余烬脉与王庭残垣；
 * - babel            (行星巴贝尔)：高重银白镜面盐沼、浅镜水池与古金阶梯台地。
 */
public final class SolarPlanetChunkGenerator extends ChunkGenerator {
    public static final MapCodec<SolarPlanetChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(inst -> inst.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(g -> g.biomeSource),
            Codec.STRING.fieldOf("planet_kind").forGetter(SolarPlanetChunkGenerator::planetKind),
            Codec.INT.optionalFieldOf("sea_level", 64).forGetter(SolarPlanetChunkGenerator::getSeaLevel)
    ).apply(inst, SolarPlanetChunkGenerator::new));

    private static final EnumSet<Heightmap.Types> ALL_HEIGHTMAPS = EnumSet.of(
            Heightmap.Types.WORLD_SURFACE_WG,
            Heightmap.Types.OCEAN_FLOOR_WG,
            Heightmap.Types.WORLD_SURFACE,
            Heightmap.Types.OCEAN_FLOOR,
            Heightmap.Types.MOTION_BLOCKING,
            Heightmap.Types.MOTION_BLOCKING_NO_LEAVES
    );

    private final String planetKind;
    private final int seaLevel;

    public SolarPlanetChunkGenerator(BiomeSource biomeSource, String planetKind, int seaLevel) {
        super(biomeSource);
        this.planetKind = planetKind == null ? "moon" : planetKind;
        this.seaLevel = seaLevel;
    }

    public String planetKind() {
        return planetKind;
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    public void applyCarvers(WorldGenRegion level, long seed, RandomState random, BiomeManager biomeManager,
                             StructureManager structureManager, ChunkAccess chunk, GenerationStep.Carving step) {
        // 地貌裂谷、冰下海洋与浮空裂壳已在 fillFromNoise 解析场中无接缝一体化塑造
    }

    @Override
    public void buildSurface(WorldGenRegion level, StructureManager structureManager, RandomState random, ChunkAccess chunk) {
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion level) {
    }

    @Override
    public int getGenDepth() {
        return 384;
    }

    @Override
    public int getMinY() {
        return 0;
    }

    @Override
    public int getSeaLevel() {
        return seaLevel;
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState randomState,
                                                        StructureManager structureManager, ChunkAccess chunk) {
        ChunkPos cp = chunk.getPos();
        int baseX = cp.getMinBlockX();
        int baseZ = cp.getMinBlockZ();
        BlockPos.MutableBlockPos mpos = new BlockPos.MutableBlockPos();

        for (int lx = 0; lx < 16; lx++) {
            int wx = baseX + lx;
            for (int lz = 0; lz < 16; lz++) {
                int wz = baseZ + lz;
                populateColumn(chunk, mpos, wx, wz);
            }
        }

        Heightmap.primeHeightmaps(chunk, ALL_HEIGHTMAPS);
        return CompletableFuture.completedFuture(chunk);
    }

    private int maxSampleHeight() {
        return switch (normalizedKind()) {
            case "venus" -> 212;
            case "namek", "krypton_doomsday" -> 142;
            case "europa", "mars", "titan", "prism_xmas", "empera_forge", "l77", "babel" -> 118;
            default -> 92;
        };
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        int maxY = maxSampleHeight();
        var predicate = type.isOpaque();
        for (int y = maxY; y >= getMinY(); y--) {
            BlockState state = sampleBlockAt(x, y, z);
            if (predicate.test(state)) {
                return y + 1;
            }
        }
        return getMinY();
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor height, RandomState random) {
        int minY = height.getMinBuildHeight();
        int len = height.getHeight();
        BlockState[] states = new BlockState[len];
        int maxSampleY = Math.min(minY + len - 1, Math.max(146, maxSampleHeight() + 4));
        for (int i = 0; i < len; i++) {
            int y = minY + i;
            states[i] = (y <= maxSampleY) ? sampleBlockAt(x, y, z) : Blocks.AIR.defaultBlockState();
        }
        return new NoiseColumn(minY, states);
    }

    @Override
    public void addDebugScreenInfo(List<String> info, RandomState random, BlockPos pos) {
        info.add("ACA SolarPlanetGenerator kind=" + planetKind + " seaLevel=" + seaLevel);
    }

    private void populateColumn(ChunkAccess chunk, BlockPos.MutableBlockPos mpos, int wx, int wz) {
        int maxPopY = maxSampleHeight();
        for (int y = 0; y <= maxPopY; y++) {
            BlockState st = sampleBlockAt(wx, y, wz);
            if (!st.isAir()) {
                chunk.setBlockState(mpos.set(wx, y, wz), st, false);
            }
        }
    }

    private String normalizedKind() {
        return switch (planetKind) {
            case "planet_namek" -> "namek";
            case "planet_krypton_doomsday" -> "krypton_doomsday";
            case "planet_prism_xmas" -> "prism_xmas";
            case "planet_empera_forge" -> "empera_forge";
            case "planet_l77" -> "l77";
            case "planet_babel" -> "babel";
            default -> planetKind;
        };
    }

    /**
     * 纯确定性、零外部状态的天体地质柱采样器（保证 fillFromNoise 与 getBaseHeight / getBaseColumn 100% 一致）。
     */
    public BlockState sampleBlockAt(int wx, int y, int wz) {
        if (y < 0) return Blocks.AIR.defaultBlockState();
        if (y == 0) return Blocks.BEDROCK.defaultBlockState();

        return switch (normalizedKind()) {
            case "moon" -> sampleMoon(wx, y, wz);
            case "venus" -> sampleVenus(wx, y, wz);
            case "mars" -> sampleMars(wx, y, wz);
            case "europa" -> sampleEuropa(wx, y, wz);
            case "titan" -> sampleTitan(wx, y, wz);
            case "namek" -> sampleNamek(wx, y, wz);
            case "krypton_doomsday" -> sampleKryptonDoomsday(wx, y, wz);
            case "prism_xmas" -> samplePrismXmas(wx, y, wz);
            case "empera_forge" -> sampleEmperaForge(wx, y, wz);
            case "l77" -> sampleL77(wx, y, wz);
            case "babel" -> sampleBabel(wx, y, wz);
            default -> sampleMoon(wx, y, wz);
        };
    }

    // ==================== EX-01 月球：玄武岩静海、撞击环形山、永久阴影水冰坑与氦-3月壤 ====================

    private BlockState sampleMoon(int wx, int y, int wz) {
        double distOrigin = Math.hypot(wx, wz + 7.0);
        double capitalFlatten = Mth.clamp((distOrigin - 18.0) / 14.0, 0.0, 1.0);

        double mareWave = fbm2d(wx * 0.011, wz * 0.011, 101) * 7.0 + fbm2d(wx * 0.042, wz * 0.042, 107) * 2.5;
        CraterSample crater = evalCrater(wx, wz, 48, 191);
        double deltaH = (mareWave - 3.2 + crater.heightDelta) * capitalFlatten;
        int surfY = 66 + (int) Math.round(deltaH);

        if (y > surfY + 1) return Blocks.AIR.defaultBlockState();

        if (y == surfY + 1) {
            if (capitalFlatten > 0.8 && crater.onRim && (hash2i(wx, wz, 131) & 31) == 0) {
                return ModBlocks.LUNAR_SILVER_CRYSTAL_BLOCK.get().defaultBlockState();
            }
            return Blocks.AIR.defaultBlockState();
        }

        boolean permanentIceBowl = capitalFlatten > 0.65 && crater.inDeepShadowBowl
                && (crater.depthFactor > 0.58 || Math.abs(wz) > 120);
        if (permanentIceBowl && y >= surfY - 2) {
            if ((hash2i(wx, wz + y, 149) & 7) == 0) {
                return ModBlocks.LUNAR_HELIUM3_ORE.get().defaultBlockState();
            }
            return (y == surfY) ? Blocks.BLUE_ICE.defaultBlockState() : Blocks.PACKED_ICE.defaultBlockState();
        }

        if (y == surfY) {
            if (capitalFlatten > 0.5 && (hash2i(wx, wz, 157) & 23) == 0) {
                return ModBlocks.LUNAR_HELIUM3_ORE.get().defaultBlockState();
            }
            return (mareWave < 3.6)
                    ? Blocks.SMOOTH_BASALT.defaultBlockState()
                    : Blocks.ANDESITE.defaultBlockState();
        }
        if (y >= surfY - 3) {
            if ((hash2i(wx * 3, wz + y * 5, 163) & 19) == 0) {
                return ModBlocks.LUNAR_HELIUM3_ORE.get().defaultBlockState();
            }
            return Blocks.TUFF.defaultBlockState();
        }
        return (y < 38) ? Blocks.DEEPSLATE.defaultBlockState() : Blocks.SMOOTH_BASALT.defaultBlockState();
    }

    // ==================== EX-02 金星：地表 460°C 硫酸火山熔岩海 + 高空 Y=202..206 气溶胶浮云岛 ====================

    private BlockState sampleVenus(int wx, int y, int wz) {
        if (y >= 198 && y <= 208) {
            if (Math.hypot(wx, wz + 7.0) < 34.0) {
                return Blocks.AIR.defaultBlockState();
            }
            int cell = 88;
            int gx = Math.floorDiv(wx, cell);
            int gz = Math.floorDiv(wz, cell);
            if (((hash2i(gx, gz, 211)) & 1) == 0) {
                double cx = (gx + 0.5) * cell + ((hash2i(gx, gz, 223) & 31) - 15);
                double cz = (gz + 0.5) * cell + ((hash2i(gx, gz, 227) & 31) - 15);
                double r = Math.hypot(wx - cx, wz - cz);
                double maxR = 11.0 + (hash2i(gx, gz, 229) & 5);
                if (r <= maxR) {
                    double norm = 1.0 - (r / maxR);
                    int halfThick = Math.max(1, (int) Math.round(norm * 3.2));
                    int midY = 203;
                    if (Math.abs(y - midY) <= halfThick) {
                        if (y == midY && r < 3.2) {
                            return ((hash2i(wx, wz, 233) & 3) == 0)
                                    ? ModBlocks.VENUS_DIAMOND_MICA_BLOCK.get().defaultBlockState()
                                    : Blocks.OCHRE_FROGLIGHT.defaultBlockState();
                        }
                        return (y == midY + halfThick)
                                ? Blocks.END_STONE_BRICKS.defaultBlockState()
                                : Blocks.YELLOW_STAINED_GLASS.defaultBlockState();
                    }
                }
            }
            return Blocks.AIR.defaultBlockState();
        }
        if (y > 106) return Blocks.AIR.defaultBlockState();

        double shield = fbm2d(wx * 0.013, wz * 0.013, 241) * 28.0 + fbm2d(wx * 0.038, wz * 0.038, 251) * 6.0;
        CraterSample caldera = evalCrater(wx, wz, 72, 263);
        int surfY = 52 + (int) Math.round(shield + caldera.heightDelta * 1.45);
        surfY = Mth.clamp(surfY, 54, 96);

        if (y > surfY) {
            return (y <= 64) ? Blocks.LAVA.defaultBlockState() : Blocks.AIR.defaultBlockState();
        }
        if (y == surfY) {
            if (surfY <= 65) {
                return Blocks.MAGMA_BLOCK.defaultBlockState();
            }
            int h = hash2i(wx, wz, 271) & 31;
            if (h == 0) return ModBlocks.VENUS_SULFURIC_CRYSTAL_ORE.get().defaultBlockState();
            if (h == 1 && surfY >= 80) return ModBlocks.VENUS_DIAMOND_MICA_BLOCK.get().defaultBlockState();
            if (shield > 16.5 && (h & 3) == 2) return Blocks.YELLOW_TERRACOTTA.defaultBlockState();
            return Blocks.BLACKSTONE.defaultBlockState();
        }
        if (y >= surfY - 4) {
            if ((hash2i(wx + y, wz * 3, 277) & 23) == 0) {
                return ModBlocks.VENUS_SULFURIC_CRYSTAL_ORE.get().defaultBlockState();
            }
            return Blocks.BASALT.defaultBlockState();
        }
        if (y >= 42 && (hash2i(wx * 5, wz + y * 7, 281) & 47) == 0) {
            return ModBlocks.VENUS_DIAMOND_MICA_BLOCK.get().defaultBlockState();
        }
        return Blocks.BLACKSTONE.defaultBlockState();
    }

    // ==================== EX-03 火星：水手号赤铁大裂谷、奥林匹斯台地、地下卤水古菌洞与极地干冰帽 ====================

    private BlockState sampleMars(int wx, int y, int wz) {
        double distOrigin = Math.hypot(wx, wz + 7.5);
        double capitalFlatten = Mth.clamp((distOrigin - 20.0) / 14.0, 0.0, 1.0);

        double plateau = fbm2d(wx * 0.010, wz * 0.010, 307) * 18.0 + fbm2d(wx * 0.036, wz * 0.036, 311) * 4.5;
        double canyonAxisZ = 52.0 + 34.0 * Math.sin(wx * 0.012);
        double canyonDist = Math.abs(wz - canyonAxisZ);
        double canyonCut = 0.0;
        if (canyonDist < 24.0) {
            double u = 1.0 - (canyonDist / 24.0);
            canyonCut = 26.0 * (u * u * (3.0 - 2.0 * u));
        }

        int surfY = 76 + (int) Math.round((plateau - 7.0 - canyonCut) * capitalFlatten);
        surfY = Mth.clamp(surfY, 48, 108);

        if (y > surfY) return Blocks.AIR.defaultBlockState();

        if (canyonDist < 14.0 && y >= 26 && y <= 35) {
            double caveField = fbm2d(wx * 0.085, wz * 0.085, 317);
            if (caveField > 0.42) {
                if (y == 26) {
                    return ((hash2i(wx, wz, 331) & 3) == 0)
                            ? ModBlocks.MARS_DORMANT_SPORE_NODULE.get().defaultBlockState()
                            : Blocks.PRISMARINE.defaultBlockState();
                }
                if (y <= 28) {
                    return Blocks.WATER.defaultBlockState();
                }
                if (y == 35 && (hash2i(wx, wz, 337) & 7) == 0) {
                    return ModBlocks.MARS_DORMANT_SPORE_NODULE.get().defaultBlockState();
                }
                return Blocks.AIR.defaultBlockState();
            }
        }

        boolean polarCap = Math.abs(wz) >= 210 + (int) (fbm2d(wx * 0.04, wz * 0.04, 347) * 18.0);
        if (y == surfY) {
            if (polarCap) {
                return ((hash2i(wx, wz, 349) & 3) == 0) ? Blocks.CALCITE.defaultBlockState() : Blocks.SNOW_BLOCK.defaultBlockState();
            }
            if ((hash2i(wx, wz, 353) & 27) == 0) {
                return ModBlocks.MARS_HEMATITE_CORE_ORE.get().defaultBlockState();
            }
            if (canyonCut > 8.0) {
                return ((y & 3) == 0) ? Blocks.ORANGE_TERRACOTTA.defaultBlockState() : Blocks.TERRACOTTA.defaultBlockState();
            }
            return (plateau > 12.5) ? Blocks.TERRACOTTA.defaultBlockState() : Blocks.RED_SAND.defaultBlockState();
        }
        if (y >= surfY - 5) {
            if ((hash2i(wx * 3 + y, wz, 359) & 19) == 0) {
                return ModBlocks.MARS_HEMATITE_CORE_ORE.get().defaultBlockState();
            }
            return ((y & 2) == 0) ? Blocks.RED_SANDSTONE.defaultBlockState() : Blocks.ORANGE_TERRACOTTA.defaultBlockState();
        }
        if ((hash2i(wx + y * 7, wz * 5, 367) & 31) == 0) {
            return ModBlocks.MARS_HEMATITE_CORE_ORE.get().defaultBlockState();
        }
        return (y < 36) ? Blocks.DEEPSLATE.defaultBlockState() : Blocks.TERRACOTTA.defaultBlockState();
    }

    // ==================== EX-04 木卫二欧罗巴：表层裂冰壳 (Y=90..101) + 冰下全黑热泉深海 (Y=18..89) ====================

    private BlockState sampleEuropa(int wx, int y, int wz) {
        double distOrigin = Math.hypot(wx, wz + 6.0);
        double capitalFlatten = Mth.clamp((distOrigin - 20.0) / 12.0, 0.0, 1.0);

        double iceRidge = fbm2d(wx * 0.024, wz * 0.024, 401) * 5.0;
        double lineaField = Math.abs(fbm2d(wx * 0.032, wz * 0.032, 409) - 0.5);
        boolean isSaltLinea = lineaField < 0.035;
        boolean naturalIceLead = capitalFlatten > 0.95 && lineaField < 0.011 && ((hash2i(wx >> 2, wz >> 2, 419) & 3) == 0);

        int iceTopY = 98 + (int) Math.round((iceRidge - 2.2) * capitalFlatten) + (isSaltLinea ? 1 : 0);
        int iceBottomY = 90;

        if (y > iceTopY) return Blocks.AIR.defaultBlockState();

        if (y >= iceBottomY) {
            if (naturalIceLead) {
                return (y <= 92) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
            }
            if (y == iceTopY && isSaltLinea && capitalFlatten > 0.4) {
                return Blocks.RED_SANDSTONE.defaultBlockState();
            }
            if (y == iceBottomY && (hash2i(wx, wz, 421) & 15) == 0) {
                return ModBlocks.EUROPA_ICE_VII_BLOCK.get().defaultBlockState();
            }
            return (y <= iceBottomY + 3) ? Blocks.BLUE_ICE.defaultBlockState() : Blocks.PACKED_ICE.defaultBlockState();
        }

        double floorNoise = fbm2d(wx * 0.020, wz * 0.020, 431) * 10.0;
        int seaFloorY = 18 + (int) Math.round(floorNoise);

        int cell = 32;
        int gx = Math.floorDiv(wx, cell);
        int gz = Math.floorDiv(wz, cell);
        int vx = gx * cell + 8 + (hash2i(gx, gz, 433) & 15);
        int vz = gz * cell + 8 + (hash2i(gx, gz, 439) & 15);
        double ventDist = Math.hypot(wx - vx, wz - vz);

        if (ventDist <= 2.6) {
            int ventTop = seaFloorY + (ventDist < 1.1 ? 6 : 3);
            if (y <= ventTop && y > seaFloorY) {
                if (ventDist < 1.1 && y == ventTop) {
                    return ModBlocks.EUROPA_BIOLUM_CORAL.get().defaultBlockState();
                }
                if (ventDist < 1.1 && y == ventTop - 1) {
                    return Blocks.MAGMA_BLOCK.defaultBlockState();
                }
                return Blocks.BASALT.defaultBlockState();
            }
        } else if (ventDist <= 5.2 && y == seaFloorY + 1 && (hash2i(wx, wz, 443) & 3) == 0) {
            return ModBlocks.EUROPA_BIOLUM_CORAL.get().defaultBlockState();
        }

        if (y > seaFloorY) {
            return Blocks.WATER.defaultBlockState();
        }
        if (y == seaFloorY) {
            if ((hash2i(wx, wz, 449) & 19) == 0) {
                return ModBlocks.EUROPA_ICE_VII_BLOCK.get().defaultBlockState();
            }
            return Blocks.TUFF.defaultBlockState();
        }
        return Blocks.DEEPSLATE.defaultBlockState();
    }

    // ==================== EX-05 泰坦土卫六：橙褐有机沙丘、克拉肯液态甲烷海与氨水冰火山 ====================

    private BlockState sampleTitan(int wx, int y, int wz) {
        double distOrigin = Math.hypot(wx, wz + 7.0);
        double capitalBlend = Mth.clamp((distOrigin - 18.0) / 14.0, 0.0, 1.0);

        double basin = fbm2d(wx * 0.010, wz * 0.010, 503) * 26.0 - 11.0;
        double longitudinalDunes = Math.sin(wz * 0.095 + fbm2d(wx * 0.02, wz * 0.02, 509) * 2.5) * 3.2;

        double cryoCone = 0.0;
        int cell = 112;
        int gx = Math.floorDiv(wx, cell);
        int gz = Math.floorDiv(wz, cell);
        if ((hash2i(gx, gz, 521) & 1) == 0) {
            int cx = gx * cell + 28 + (hash2i(gx, gz, 523) & 55);
            int cz = gz * cell + 28 + (hash2i(gx, gz, 541) & 55);
            double d = Math.hypot(wx - cx, wz - cz);
            if (d < 20.0 && Math.hypot(cx, cz) > 42.0) {
                double u = 1.0 - d / 20.0;
                cryoCone = 24.0 * u * u;
            }
        }

        double naturalH = 65.0 + basin + (basin > 1.0 ? longitudinalDunes : 0.0) + cryoCone;
        int surfY = (int) Math.round(Mth.lerp(capitalBlend, 68.0, naturalH));
        surfY = Mth.clamp(surfY, 48, 102);

        if (y > surfY) {
            return (y <= 64) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
        }

        if (cryoCone > 8.0 && y >= surfY - 4) {
            if (cryoCone > 19.5 && y >= surfY - 1) {
                return ModBlocks.TITAN_CRYOVOLCANIC_CORE.get().defaultBlockState();
            }
            return (y == surfY) ? Blocks.PACKED_ICE.defaultBlockState() : Blocks.BLUE_ICE.defaultBlockState();
        }

        if (y == surfY) {
            if (surfY <= 65) {
                return ((hash2i(wx, wz, 547) & 7) == 0)
                        ? ModBlocks.TITAN_THOLIN_SHALE.get().defaultBlockState()
                        : Blocks.CYAN_TERRACOTTA.defaultBlockState();
            }
            if ((hash2i(wx, wz, 557) & 23) == 0) {
                return ModBlocks.TITAN_THOLIN_SHALE.get().defaultBlockState();
            }
            return (longitudinalDunes > 0.8)
                    ? Blocks.ORANGE_TERRACOTTA.defaultBlockState()
                    : Blocks.BROWN_TERRACOTTA.defaultBlockState();
        }
        if (y >= surfY - 4) {
            if ((hash2i(wx + y * 3, wz, 563) & 19) == 0) {
                return ModBlocks.TITAN_THOLIN_SHALE.get().defaultBlockState();
            }
            return Blocks.BROWN_TERRACOTTA.defaultBlockState();
        }
        return (y < 42) ? Blocks.PACKED_ICE.defaultBlockState() : Blocks.DEEPSLATE.defaultBlockState();
    }

    // ==================== 碎裂那美克星：翡翠海、平顶岩柱、炽金绿裂谷与漂浮裂陆块 ====================

    private BlockState sampleNamek(int wx, int y, int wz) {
        double distOrigin = Math.hypot(wx, wz + 8.0);
        double capitalBlend = Mth.clamp((distOrigin - 20.0) / 14.0, 0.0, 1.0);

        // 浮空碎裂陆块（Y = 104..136，避开首都原点正上方露天巨人空域）
        if (y >= 102 && y <= 140) {
            if (distOrigin > 32.0) {
                BlockState island = sampleFloatingShard(wx, y, wz, 72, 114, 15.0, 601,
                        Blocks.WARPED_NYLIUM.defaultBlockState(),
                        Blocks.MOSS_BLOCK.defaultBlockState(),
                        Blocks.PRISMARINE.defaultBlockState(),
                        Blocks.VERDANT_FROGLIGHT.defaultBlockState(),
                        Blocks.EMERALD_BLOCK.defaultBlockState());
                if (!island.isAir()) return island;
            }
            return Blocks.AIR.defaultBlockState();
        }

        double islandField = fbm2d(wx * 0.011, wz * 0.011, 613);
        double mesaRaw = fbm2d(wx * 0.028, wz * 0.028, 617);
        double mesaLift = mesaRaw > 0.60 ? (10.0 + Math.min(18.0, (mesaRaw - 0.60) * 65.0)) : 0.0;
        // 标志性平顶岩柱台地
        if (mesaLift > 14.0) mesaLift = Math.round(mesaLift / 6.0) * 6.0;

        // 炽金绿碎裂地壳裂谷网
        double ridge = Math.abs(fbm2d(wx * 0.019, wz * 0.019, 631) - 0.50);
        boolean inRift = capitalBlend > 0.85 && ridge < 0.032;
        double riftCut = inRift ? (1.0 - ridge / 0.032) * 28.0 : 0.0;

        double naturalH = 54.0 + islandField * 22.0 + mesaLift - riftCut;
        int surfY = (int) Math.round(Mth.lerp(capitalBlend, 68.0, naturalH));
        surfY = Mth.clamp(surfY, 34, 98);

        if (y > surfY) {
            if (inRift && y <= 40) return Blocks.AIR.defaultBlockState();
            return (y <= 62 && !inRift) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
        }

        if (inRift && surfY <= 44) {
            if (y == surfY) {
                int h = hash2i(wx, wz, 641) & 7;
                if (h == 0) return Blocks.VERDANT_FROGLIGHT.defaultBlockState();
                if (h == 1) return Blocks.EMERALD_BLOCK.defaultBlockState();
                return (h < 4) ? Blocks.MAGMA_BLOCK.defaultBlockState() : Blocks.GOLD_BLOCK.defaultBlockState();
            }
            return Blocks.DEEPSLATE.defaultBlockState();
        }

        if (y == surfY) {
            if (surfY <= 61) {
                return ((hash2i(wx, wz, 647) & 11) == 0)
                        ? Blocks.SEA_LANTERN.defaultBlockState()
                        : Blocks.PRISMARINE.defaultBlockState();
            }
            if (mesaLift >= 14.0) {
                return ((hash2i(wx, wz, 653) & 3) == 0)
                        ? Blocks.WARPED_NYLIUM.defaultBlockState()
                        : Blocks.MOSS_BLOCK.defaultBlockState();
            }
            return ((hash2i(wx, wz, 659) & 15) == 0)
                    ? Blocks.VERDANT_FROGLIGHT.defaultBlockState()
                    : Blocks.MOSS_BLOCK.defaultBlockState();
        }
        if (y >= surfY - 4) {
            return (mesaLift >= 12.0) ? Blocks.PRISMARINE_BRICKS.defaultBlockState() : Blocks.CALCITE.defaultBlockState();
        }
        return (y < 36) ? Blocks.DEEPSLATE.defaultBlockState() : Blocks.ANDESITE.defaultBlockState();
    }

    // ==================== 破碎末日氪星：坎多白晶废墟、白炽熔岩深渊、绿氪石晶原与浮空裂板 ====================

    private BlockState sampleKryptonDoomsday(int wx, int y, int wz) {
        double distOrigin = Math.hypot(wx, wz + 9.0);
        double capitalBlend = Mth.clamp((distOrigin - 22.0) / 14.0, 0.0, 1.0);

        // 浮空裂板与绿氪石底部发光碎壳（Y = 104..140）
        if (y >= 104 && y <= 140) {
            if (distOrigin > 34.0) {
                BlockState shard = sampleFloatingShard(wx, y, wz, 68, 118, 14.0, 701,
                        Blocks.BLACKSTONE.defaultBlockState(),
                        Blocks.BASALT.defaultBlockState(),
                        Blocks.DEEPSLATE.defaultBlockState(),
                        Blocks.MAGMA_BLOCK.defaultBlockState(),
                        Blocks.EMERALD_BLOCK.defaultBlockState());
                if (!shard.isAir()) return shard;
            }
            return Blocks.AIR.defaultBlockState();
        }

        double plate = fbm2d(wx * 0.012, wz * 0.012, 709) * 26.0;
        double fault = Math.abs(fbm2d(wx * 0.021, wz * 0.021, 719) - 0.50);
        boolean inAbyss = capitalBlend > 0.80 && fault < 0.055;
        boolean kryptoniteBand = capitalBlend > 0.55 && fault >= 0.055 && fault < 0.095;
        double abyssCut = inAbyss ? (1.0 - fault / 0.055) * 34.0 : 0.0;

        // 坎多白晶尖塔废墟群
        int spireH = 0;
        if (capitalBlend > 0.90 && !inAbyss) {
            int cell = 38;
            int gx = Math.floorDiv(wx, cell);
            int gz = Math.floorDiv(wz, cell);
            if ((hash2i(gx, gz, 727) & 3) == 0) {
                int sx = gx * cell + 8 + (hash2i(gx, gz, 733) & 15);
                int sz = gz * cell + 8 + (hash2i(gx, gz, 739) & 15);
                double sd = Math.hypot(wx - sx, wz - sz);
                if (sd < 3.2) {
                    spireH = (int) Math.round((1.0 - sd / 3.2) * (14 + (hash2i(gx, gz, 743) & 15)));
                }
            }
        }

        double naturalH = 62.0 + plate - abyssCut;
        int surfY = (int) Math.round(Mth.lerp(capitalBlend, 72.0, naturalH));
        surfY = Mth.clamp(surfY, 34, 92);

        if (spireH > 0 && y > surfY && y <= surfY + spireH) {
            if (y == surfY + spireH) return Blocks.SEA_LANTERN.defaultBlockState();
            return ((y & 3) == 0) ? Blocks.CALCITE.defaultBlockState() : Blocks.QUARTZ_PILLAR.defaultBlockState();
        }

        if (y > surfY) {
            return (y <= 52) ? Blocks.LAVA.defaultBlockState() : Blocks.AIR.defaultBlockState();
        }

        if (y == surfY) {
            if (inAbyss && surfY <= 54) {
                int h = hash2i(wx, wz, 751) & 7;
                if (h == 0) return Blocks.OCHRE_FROGLIGHT.defaultBlockState();
                return (h < 3) ? Blocks.GLOWSTONE.defaultBlockState() : Blocks.MAGMA_BLOCK.defaultBlockState();
            }
            if (kryptoniteBand) {
                int h = hash2i(wx, wz, 757) & 7;
                if (h == 0) return Blocks.EMERALD_BLOCK.defaultBlockState();
                if (h <= 2) return Blocks.LIME_STAINED_GLASS.defaultBlockState();
                if (h == 3) return Blocks.VERDANT_FROGLIGHT.defaultBlockState();
                return Blocks.DEEPSLATE.defaultBlockState();
            }
            return ((hash2i(wx, wz, 761) & 15) == 0)
                    ? Blocks.MAGMA_BLOCK.defaultBlockState()
                    : Blocks.BLACKSTONE.defaultBlockState();
        }
        if (y >= surfY - 4) {
            if (kryptoniteBand && (hash2i(wx + y, wz, 769) & 7) == 0) {
                return Blocks.EMERALD_BLOCK.defaultBlockState();
            }
            return Blocks.BASALT.defaultBlockState();
        }
        return (y < 30) ? Blocks.MAGMA_BLOCK.defaultBlockState() : Blocks.DEEPSLATE.defaultBlockState();
    }

    // ==================== 棱镜水晶星：镜湖冰谷与彩虹紫晶巨柱 ====================

    private BlockState samplePrismXmas(int wx, int y, int wz) {
        double distOrigin = Math.hypot(wx, wz + 8.0);
        double capitalBlend = Mth.clamp((distOrigin - 20.0) / 14.0, 0.0, 1.0);

        double wave = fbm2d(wx * 0.013, wz * 0.013, 809) * 20.0 - 8.0;
        int surfY = (int) Math.round(Mth.lerp(capitalBlend, 66.0, 64.0 + wave));
        surfY = Mth.clamp(surfY, 52, 92);

        // 紫晶/彩棱晶巨柱群
        int crystalH = 0;
        int prismColor = 0;
        if (capitalBlend > 0.80) {
            int cell = 30;
            int gx = Math.floorDiv(wx, cell);
            int gz = Math.floorDiv(wz, cell);
            if ((hash2i(gx, gz, 811) & 1) == 0) {
                int cx = gx * cell + 6 + (hash2i(gx, gz, 821) & 15);
                int cz = gz * cell + 6 + (hash2i(gx, gz, 823) & 15);
                double cd = Math.hypot(wx - cx, wz - cz);
                if (cd < 3.4) {
                    crystalH = (int) Math.round((1.0 - cd / 3.4) * (10 + (hash2i(gx, gz, 827) & 15)));
                    prismColor = hash2i(gx, gz, 829) & 3;
                }
            }
        }

        if (crystalH > 0 && y > surfY && y <= surfY + crystalH) {
            if (y == surfY + crystalH) return Blocks.SEA_LANTERN.defaultBlockState();
            return switch (prismColor) {
                case 0 -> Blocks.AMETHYST_BLOCK.defaultBlockState();
                case 1 -> Blocks.MAGENTA_STAINED_GLASS.defaultBlockState();
                case 2 -> Blocks.CYAN_STAINED_GLASS.defaultBlockState();
                default -> Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState();
            };
        }

        if (y > surfY) {
            return (y <= 62) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
        }
        if (y == surfY) {
            if (surfY <= 61) {
                return ((hash2i(wx, wz, 839) & 7) == 0)
                        ? Blocks.SEA_LANTERN.defaultBlockState()
                        : Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState();
            }
            int h = hash2i(wx, wz, 853) & 7;
            if (h == 0) return Blocks.AMETHYST_BLOCK.defaultBlockState();
            return (h < 4) ? Blocks.CALCITE.defaultBlockState() : Blocks.SNOW_BLOCK.defaultBlockState();
        }
        return (y >= surfY - 4) ? Blocks.PACKED_ICE.defaultBlockState() : Blocks.DIORITE.defaultBlockState();
    }

    // ==================== 安培拉熔岩星：黑曜石火山裂谷、熔岩海与金纹熔炉台地 ====================

    private BlockState sampleEmperaForge(int wx, int y, int wz) {
        double distOrigin = Math.hypot(wx, wz + 8.0);
        double capitalBlend = Mth.clamp((distOrigin - 20.0) / 14.0, 0.0, 1.0);

        double ridge = fbm2d(wx * 0.014, wz * 0.014, 907) * 30.0 - 12.0;
        double rift = Math.abs(fbm2d(wx * 0.023, wz * 0.023, 911) - 0.5);
        double cut = (capitalBlend > 0.8 && rift < 0.045) ? (1.0 - rift / 0.045) * 22.0 : 0.0;
        int surfY = (int) Math.round(Mth.lerp(capitalBlend, 70.0, 68.0 + ridge - cut));
        surfY = Mth.clamp(surfY, 44, 102);

        if (y > surfY) {
            return (y <= 62) ? Blocks.LAVA.defaultBlockState() : Blocks.AIR.defaultBlockState();
        }
        if (y == surfY) {
            if (surfY <= 63) return Blocks.MAGMA_BLOCK.defaultBlockState();
            int h = hash2i(wx, wz, 919) & 31;
            if (h == 0) return Blocks.SHROOMLIGHT.defaultBlockState();
            if (h == 1) return Blocks.GOLD_BLOCK.defaultBlockState();
            return (h < 10) ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.POLISHED_BLACKSTONE.defaultBlockState();
        }
        if (y >= surfY - 4) return Blocks.DEEPSLATE_TILES.defaultBlockState();
        return Blocks.BLACKSTONE.defaultBlockState();
    }

    // ==================== 狮子座 L77 星：赤漠层状峡谷、余烬裂纹与残垣 ====================

    private BlockState sampleL77(int wx, int y, int wz) {
        double distOrigin = Math.hypot(wx, wz + 8.0);
        double capitalBlend = Mth.clamp((distOrigin - 20.0) / 14.0, 0.0, 1.0);

        double canyon = fbm2d(wx * 0.011, wz * 0.011, 1009) * 26.0;
        double mesa = Math.floor(canyon / 5.0) * 5.0;
        double rift = Math.abs(fbm2d(wx * 0.025, wz * 0.025, 1013) - 0.5);
        boolean emberCrack = capitalBlend > 0.7 && rift < 0.022;
        double cut = emberCrack ? 14.0 * (1.0 - rift / 0.022) : 0.0;

        int surfY = (int) Math.round(Mth.lerp(capitalBlend, 68.0, 58.0 + mesa - cut));
        surfY = Mth.clamp(surfY, 44, 104);

        if (y > surfY) return Blocks.AIR.defaultBlockState();
        if (y == surfY) {
            if (emberCrack && surfY <= 56) {
                return ((hash2i(wx, wz, 1019) & 3) == 0)
                        ? Blocks.SHROOMLIGHT.defaultBlockState()
                        : Blocks.MAGMA_BLOCK.defaultBlockState();
            }
            return ((hash2i(wx, wz, 1021) & 3) == 0)
                    ? Blocks.RED_SAND.defaultBlockState()
                    : Blocks.TERRACOTTA.defaultBlockState();
        }
        return ((y & 3) == 0) ? Blocks.ORANGE_TERRACOTTA.defaultBlockState() : Blocks.RED_SANDSTONE.defaultBlockState();
    }

    // ==================== 行星巴贝尔：高重银白镜面盐沼与古金阶梯台地 ====================

    private BlockState sampleBabel(int wx, int y, int wz) {
        double distOrigin = Math.hypot(wx, wz + 8.0);
        double capitalBlend = Mth.clamp((distOrigin - 20.0) / 14.0, 0.0, 1.0);

        double wave = fbm2d(wx * 0.009, wz * 0.009, 1103) * 18.0 - 6.0;
        double terrace = wave > 6.0 ? Math.floor((wave - 6.0) / 4.0) * 4.0 + 6.0 : wave;
        int surfY = (int) Math.round(Mth.lerp(capitalBlend, 66.0, 64.0 + terrace));
        surfY = Mth.clamp(surfY, 58, 96);

        if (y > surfY) {
            return (y <= 63) ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
        }
        if (y == surfY) {
            if (surfY <= 62) {
                return ((hash2i(wx, wz, 1109) & 15) == 0)
                        ? Blocks.SEA_LANTERN.defaultBlockState()
                        : Blocks.WHITE_STAINED_GLASS.defaultBlockState();
            }
            if (terrace >= 10.0 && (hash2i(wx, wz, 1117) & 7) == 0) {
                return Blocks.GOLD_BLOCK.defaultBlockState();
            }
            return ((hash2i(wx, wz, 1123) & 3) == 0)
                    ? Blocks.CALCITE.defaultBlockState()
                    : Blocks.WHITE_CONCRETE.defaultBlockState();
        }
        return (y >= surfY - 4) ? Blocks.DIORITE.defaultBlockState() : Blocks.QUARTZ_BLOCK.defaultBlockState();
    }

    private BlockState sampleFloatingShard(
            int wx, int y, int wz, int cell, int baseMidY, double maxRadiusBase, int seed,
            BlockState topState, BlockState midState, BlockState bottomState, BlockState glowCore, BlockState veinOre
    ) {
        int gx = Math.floorDiv(wx, cell);
        int gz = Math.floorDiv(wz, cell);
        int h = hash2i(gx, gz, seed);
        if ((h & 2) != 0) return Blocks.AIR.defaultBlockState();
        double cx = (gx + 0.5) * cell + ((hash2i(gx, gz, seed + 7) & 31) - 15);
        double cz = (gz + 0.5) * cell + ((hash2i(gx, gz, seed + 13) & 31) - 15);
        double r = Math.hypot(wx - cx, wz - cz);
        double maxR = maxRadiusBase + (h & 7);
        if (r > maxR) return Blocks.AIR.defaultBlockState();

        int midY = baseMidY + ((h >>> 4) & 15) - 7;
        double norm = 1.0 - (r / maxR);
        int halfUp = 1 + (int) Math.round(norm * 1.5);
        int halfDown = Math.max(1, (int) Math.round(norm * 5.0));
        if (y > midY + halfUp || y < midY - halfDown) return Blocks.AIR.defaultBlockState();

        if (y == midY + halfUp) return topState;
        if (y == midY - halfDown) return ((hash2i(wx, wz, seed + 29) & 3) == 0) ? glowCore : bottomState;
        if (y <= midY - 1 && (hash2i(wx, wz + y, seed + 41) & 11) == 0) return veinOre;
        return (y >= midY) ? midState : bottomState;
    }

    // ==================== 确定性解析噪声与陨坑原语 ====================

    private record CraterSample(double heightDelta, boolean onRim, boolean inDeepShadowBowl, double depthFactor) {}

    private static CraterSample evalCrater(int wx, int wz, int cellSize, int seed) {
        int gx = Math.floorDiv(wx, cellSize);
        int gz = Math.floorDiv(wz, cellSize);
        int h = hash2i(gx, gz, seed);
        if ((h & 3) == 3) {
            return new CraterSample(0.0, false, false, 0.0);
        }
        double cx = gx * cellSize + cellSize * 0.25 + ((h & 255) / 255.0) * (cellSize * 0.5);
        double cz = gz * cellSize + cellSize * 0.25 + (((h >>> 8) & 255) / 255.0) * (cellSize * 0.5);
        double radius = cellSize * (0.20 + (((h >>> 16) & 127) / 127.0) * 0.22);
        double d = Math.hypot(wx - cx, wz - cz);
        if (d > radius * 1.45) {
            return new CraterSample(0.0, false, false, 0.0);
        }
        double u = d / radius;
        if (u < 0.86) {
            double bowl = 1.0 - (u / 0.86) * (u / 0.86);
            return new CraterSample(-bowl * 7.5, false, u < 0.52, bowl);
        } else {
            double rimT = (u - 1.05) / 0.24;
            double rim = Math.exp(-rimT * rimT) * 3.6;
            return new CraterSample(rim, Math.abs(u - 1.05) < 0.12, false, 0.0);
        }
    }

    private static double fbm2d(double x, double z, int seed) {
        double sum = 0.0;
        double amp = 0.5;
        double norm = 0.0;
        double px = x;
        double pz = z;
        for (int i = 0; i < 3; i++) {
            sum += amp * valueNoise2d(px, pz, seed + i * 97);
            norm += amp;
            px = px * 2.07 + 13.1;
            pz = pz * 2.03 - 7.7;
            amp *= 0.5;
        }
        return sum / norm;
    }

    private static double valueNoise2d(double x, double z, int seed) {
        int ix = Mth.floor(x);
        int iz = Mth.floor(z);
        double fx = x - ix;
        double fz = z - iz;
        double ux = fx * fx * (3.0 - 2.0 * fx);
        double uz = fz * fz * (3.0 - 2.0 * fz);

        double n00 = (hash2i(ix, iz, seed) & 0xFFFF) / 65535.0;
        double n10 = (hash2i(ix + 1, iz, seed) & 0xFFFF) / 65535.0;
        double n01 = (hash2i(ix, iz + 1, seed) & 0xFFFF) / 65535.0;
        double n11 = (hash2i(ix + 1, iz + 1, seed) & 0xFFFF) / 65535.0;

        double nx0 = Mth.lerp(ux, n00, n10);
        double nx1 = Mth.lerp(ux, n01, n11);
        return Mth.lerp(uz, nx0, nx1);
    }

    private static int hash2i(int x, int z, int seed) {
        int h = seed ^ (x * 0x27d4eb2d) ^ (z * 0x165667b1);
        h ^= (h >>> 15);
        h *= 0x85ebca6b;
        h ^= (h >>> 13);
        h *= 0xc2b2ae35;
        h ^= (h >>> 16);
        return h;
    }
}
