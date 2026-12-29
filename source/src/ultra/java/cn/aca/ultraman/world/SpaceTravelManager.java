package cn.aca.ultraman.world;

import cn.aca.ultraman.attachment.UltraAttachments.UltraPlayerState;
import cn.aca.ultraman.core.UltraHeroSpec;
import cn.aca.ultraman.core.UltraTransformManager;
import cn.aca.ultraman.entity.PlanetBeaconEntity;
import cn.aca.ultraman.entity.UltraProjectileEntity;
import cn.aca.ultraman.network.UltraNetwork;
import cn.aca.ultraman.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import cn.aca.ultraman.registry.ModSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 双通道无缝跨宇宙星际航行核心（V18.2 · 十大天体与太阳系近邻圈全闭环）：
 * 1. AUD-01 多人联机天体自转相位权威同步：服务端与多客户端统一以主世界 Overworld 权威 tick 派生行星自转相位，
 *    深空轨道切入点按 ultra_planet.vsh 精确逆旋转矩阵反解回行星固连球面经纬度，多玩家同角度切入误差 < 2 格；
 * 2. AUD-02 球面再入复杂山海地形自适应防窒息：对高山峭壁/峡谷裂缝执行 ±12 格螺旋净空寻优，对深海/液态甲烷海/熔岩海自动在液面铺设
 *    5x5「光之海面浮台」，对金星首都 (0,0) 自动对接 Y=212m 浮空科考站停机甲板，保证 4.6x 巨人展开 0 窒息、0 卡方块、0 溺水；
 * 3. AUD-03 跨维度切入前 RegionTicket 区块异步预热池：升空高度 Y >= 400m、深空距捕获壳 <= 90m 或 Shift+H 次元突破蓄力时，
 *    提前通过自定义 TicketType (aca_cosmic_prewarm, 半径 3 区块 = 7x7) 与非阻塞 getChunkFuture 异步预热目标区块；
 * 4. V18.2 太阳系五大行星近邻圈（月球、金星、火星、木卫二、土星环与泰坦星）全实装与全程 100% 零玩家视角篡改。
 */
public final class SpaceTravelManager {
    public static final int ORBITAL_REENTRY_MAX_SPAN = 1600;
    public static final float DEFAULT_GIANT_CLEARANCE_SCALE = 4.6f;
    public static final double DEEP_SPACE_MAX_RADIUS = 7200.0;

    /** V21.0 跨宇宙超级红球四档推进目标速度（单位：blocks/tick；乘 20 即 m/s） */
    public static final double PLANET_RED_SPHERE_GEAR_1 = 1.45;  // 29 m/s
    public static final double PLANET_RED_SPHERE_GEAR_2 = 3.20;  // 64 m/s
    public static final double PLANET_RED_SPHERE_GEAR_3 = 7.50;  // 150 m/s
    public static final double PLANET_RED_SPHERE_GEAR_4 = 12.00; // 240 m/s

    public static final double SPACE_RED_SPHERE_GEAR_1 = 2.40;   // 48 m/s
    public static final double SPACE_RED_SPHERE_GEAR_2 = 12.00;  // 240 m/s
    public static final double SPACE_RED_SPHERE_GEAR_3 = 40.00;  // 800 m/s
    public static final double SPACE_RED_SPHERE_GEAR_4 = 95.00;  // 1900 m/s

    public static double redSphereTargetSpeed(boolean inSpace, int gear) {
        if (inSpace) {
            return switch (gear) {
                case 2 -> SPACE_RED_SPHERE_GEAR_2;
                case 3 -> SPACE_RED_SPHERE_GEAR_3;
                case 4 -> SPACE_RED_SPHERE_GEAR_4;
                default -> SPACE_RED_SPHERE_GEAR_1;
            };
        }
        return switch (gear) {
            case 2 -> PLANET_RED_SPHERE_GEAR_2;
            case 3 -> PLANET_RED_SPHERE_GEAR_3;
            case 4 -> PLANET_RED_SPHERE_GEAR_4;
            default -> PLANET_RED_SPHERE_GEAR_1;
        };
    }

    /** AUD-03: 跨维度预热 RegionTicket 参数（半径 3 区块 = 7x7 网格，100 ticks / 5 秒自动过期回收） */
    public static final int PREWARM_TICKET_RADIUS = 3;
    public static final int PREWARM_TICKET_TIMEOUT_TICKS = 100;
    public static final long PREWARM_DEDUP_INTERVAL_TICKS = 30L;
    public static final TicketType<ChunkPos> COSMIC_PREWARM_TICKET =
            TicketType.create("aca_cosmic_prewarm", Comparator.comparingLong(ChunkPos::toLong), PREWARM_TICKET_TIMEOUT_TICKS);

    public record PrewarmRecord(
            ResourceKey<Level> targetDimension,
            ChunkPos centerChunk,
            int radius,
            long issuedServerTick
    ) {}

    public record PlanetTarget(
            String id,
            String zhName,
            ResourceKey<Level> dimension,
            Vec3 beaconPos,
            double planetRadius,
            double captureRadius,
            int primaryColor,
            int glowColor,
            float axialTiltDeg,
            boolean hasRing,
            float cloudStrength,
            float oceanSpecStrength,
            float nebulaTheme,
            float gravityRatio
    ) {
        public PlanetTarget(
                String id, String zhName, ResourceKey<Level> dimension, Vec3 beaconPos,
                double planetRadius, double captureRadius, int primaryColor, int glowColor,
                float axialTiltDeg, boolean hasRing, float cloudStrength, float oceanSpecStrength, float nebulaTheme
        ) {
            this(id, zhName, dimension, beaconPos, planetRadius, captureRadius, primaryColor, glowColor,
                    axialTiltDeg, hasRing, cloudStrength, oceanSpecStrength, nebulaTheme, 1.00f);
        }
    }

    public static final List<PlanetTarget> PLANETS = List.of(
            // 0..4：既有地球与四大奥特星系主维度（中环 2543–2735m，保持原索引顺序兼容 [H] 星标切换）
            new PlanetTarget("overworld", "地球 · 主世界", Level.OVERWORLD,
                    new Vec3(0, 0, 0), 150.0, 195.0, 0xFF3E8CFF, 0xFF70B8FF,
                    23.4f, false, 1.00f, 0.95f, 0.0f, 1.00f),
            new PlanetTarget("land_of_light", "M78 星云 · 光之国", UltraDimensions.LAND_OF_LIGHT,
                    new Vec3(2480, 210, -520), 185.0, 238.0, 0xFF2EFF9D, 0xFF66FFD1,
                    14.0f, true, 0.36f, 0.45f, 1.0f, 0.95f),
            new PlanetTarget("planet_u40", "U40 · 贤者之星", UltraDimensions.PLANET_U40,
                    new Vec3(-580, 175, 2560), 155.0, 202.0, 0xFFFFC845, 0xFFFFDF85,
                    18.0f, false, 0.68f, 0.60f, 2.0f, 1.00f),
            new PlanetTarget("planet_o50", "O-50 · 战士之巅", UltraDimensions.PLANET_O50,
                    new Vec3(-2520, 310, -480), 165.0, 214.0, 0xFF66B8FF, 0xFFB8E4FF,
                    26.0f, true, 0.55f, 0.08f, 3.0f, 1.10f),
            new PlanetTarget("monster_graveyard", "怪兽墓场", UltraDimensions.MONSTER_GRAVEYARD,
                    new Vec3(480, -260, -2680), 172.0, 222.0, 0xFFD92B38, 0xFFFF5938,
                    -19.0f, false, 0.25f, 0.15f, 4.0f, 0.78f),

            // 5..9：第一环 · 太阳系近邻圈五大天体（地月 330m，太阳系内环 1015–1717m）
            new PlanetTarget("solar_moon", "月球 · 静海冰坑", UltraDimensions.SOLAR_MOON,
                    new Vec3(285, 62, -155), 52.0, 60.0, 0xFF9EA6B4, 0xFFD4DCE8,
                    6.7f, false, 0.00f, 0.00f, 5.0f, 0.16f),
            new PlanetTarget("solar_venus", "金星 · 硫酸浮空带", UltraDimensions.SOLAR_VENUS,
                    new Vec3(780, 195, -620), 138.0, 182.0, 0xFFE6B84C, 0xFFFFDF7A,
                    -2.6f, false, 1.35f, 0.05f, 6.0f, 0.90f),
            new PlanetTarget("solar_mars", "火星 · 水手号赤峡", UltraDimensions.SOLAR_MARS,
                    new Vec3(-840, 75, 560), 98.0, 126.0, 0xFFD85A34, 0xFF7CB4FF,
                    25.2f, false, 0.22f, 0.04f, 7.0f, 0.38f),
            new PlanetTarget("solar_europa", "木卫二 · 冰壳暗海", UltraDimensions.SOLAR_EUROPA,
                    new Vec3(1180, -145, 920), 82.0, 102.0, 0xFF9ED4F5, 0xFF5CE1FF,
                    3.1f, false, 0.06f, 0.10f, 8.0f, 0.13f),
            new PlanetTarget("solar_saturn_titan", "土星环与泰坦星", UltraDimensions.SOLAR_SATURN_TITAN,
                    new Vec3(-1360, -125, -1040), 215.0, 278.0, 0xFFE5A952, 0xFFF5C878,
                    26.7f, true, 1.15f, 0.32f, 9.0f, 0.14f),

            // 10..15：V21.0 第三环 · 远星与破碎特殊星球（3097–4267m，不含非星球 lly/露露耶）
            new PlanetTarget("planet_namek", "碎裂那美克星", UltraDimensions.PLANET_NAMEK,
                    new Vec3(-2950, 320, 2150), 182.0, 240.0, 0xFF2ED97A, 0xFFF5E65B,
                    12.5f, false, 0.42f, 0.65f, 10.0f, 1.00f),
            new PlanetTarget("planet_krypton_doomsday", "破碎末日氪星", UltraDimensions.PLANET_KRYPTON_DOOMSDAY,
                    new Vec3(3450, -240, -2500), 174.0, 235.0, 0xFFD93B1F, 0xFF56FF88,
                    -16.0f, false, 0.18f, 0.08f, 11.0f, 1.65f),
            new PlanetTarget("planet_prism_xmas", "棱镜水晶星", UltraDimensions.PLANET_PRISM_XMAS,
                    new Vec3(2450, 410, 1850), 152.0, 205.0, 0xFFB87AFF, 0xFF8CFFE8,
                    19.0f, true, 0.25f, 0.85f, 12.0f, 0.92f),
            new PlanetTarget("planet_empera_forge", "安培拉熔岩星", UltraDimensions.PLANET_EMPERA_FORGE,
                    new Vec3(-2150, -420, -3100), 186.0, 245.0, 0xFF3A1A1A, 0xFFFF9A2E,
                    -8.5f, true, 0.30f, 0.22f, 13.0f, 1.22f),
            new PlanetTarget("planet_l77", "狮子座 L77 星", UltraDimensions.PLANET_L77,
                    new Vec3(3150, 160, 450), 156.0, 206.0, 0xFFE66B2C, 0xFFFFB85C,
                    22.0f, false, 0.35f, 0.18f, 14.0f, 1.05f),
            new PlanetTarget("planet_babel", "行星巴贝尔", UltraDimensions.PLANET_BABEL,
                    new Vec3(0, 520, -4150), 194.0, 254.0, 0xFFD8E4F2, 0xFFFFDF8A,
                    5.0f, true, 0.20f, 0.92f, 15.0f, 1.80f)
    );

    /** 记录刚跨宇宙俯冲再入、尚未触地展开英雄姿态的赤红流星红球玩家 */
    private static final Set<UUID> RED_METEOR_REENTRY = ConcurrentHashMap.newKeySet();
    /** V19.0: 深空 22.0 b/t 超光速红球连续线段-球体扫掠防穿星上一帧坐标缓存 */
    private static final Map<UUID, Vec3> PREV_DEEP_SPACE_POS = new ConcurrentHashMap<>();
    /** AUD-03: 每个玩家最近一次跨维度预热票据记录（防每 tick 重复刷票 + 供自动化测试断言） */
    private static final Map<UUID, PrewarmRecord> LAST_PREWARM_BY_PLAYER = new ConcurrentHashMap<>();
    private static final AtomicLong TOTAL_PREWARM_TICKETS_ISSUED = new AtomicLong(0L);

    private SpaceTravelManager() {}

    /**
     * V19.0 连续线段 [a -> b] 到天体球心 p 的最短欧氏距离：
     * 确保 3 档超光速红球（22.0 格/tick = 440 m/s）高速掠过月球 (captureRadius=60m) 等小天体时 100% 被捕获，零穿球漏判！
     */
    public static double segmentToPointDistance(Vec3 a, Vec3 b, Vec3 p) {
        if (a == null) return b.distanceTo(p);
        Vec3 ab = b.subtract(a);
        double lenSq = ab.lengthSqr();
        if (lenSq < 1.0e-8 || lenSq > 260.0 * 260.0) {
            return b.distanceTo(p);
        }
        double t = Mth.clamp(p.subtract(a).dot(ab) / lenSq, 0.0, 1.0);
        Vec3 closest = a.add(ab.scale(t));
        return closest.distanceTo(p);
    }

    public static PlanetTarget findById(String id) {
        for (PlanetTarget p : PLANETS) {
            if (p.id().equals(id)) return p;
        }
        return null;
    }

    public static PlanetTarget findByDimension(ResourceKey<Level> dim) {
        for (PlanetTarget p : PLANETS) {
            if (p.dimension().equals(dim)) return p;
        }
        return PLANETS.get(0);
    }

    public static PlanetTarget nearestPlanet(Vec3 pos) {
        PlanetTarget best = null;
        double bestDist = Double.MAX_VALUE;
        for (PlanetTarget p : PLANETS) {
            double d = p.beaconPos().distanceToSqr(pos);
            if (d < bestDist) {
                bestDist = d;
                best = p;
            }
        }
        return best;
    }

    public static BlockPos mapOrbitalApproachToPlanarXZ(Vec3 approachPos, Vec3 planetBeaconPos) {
        Vec3 radial = approachPos.subtract(planetBeaconPos);
        if (radial.lengthSqr() < 1.0e-8) {
            return BlockPos.ZERO;
        }
        return mapBodyNormalToPlanarXZ(radial.normalize());
    }

    public static BlockPos mapOrbitalApproachToPlanarXZ(Vec3 approachPos, PlanetTarget target, double authoritativeCosmicSec) {
        Vec3 radial = approachPos.subtract(target.beaconPos());
        if (radial.lengthSqr() < 1.0e-8) {
            return BlockPos.ZERO;
        }
        float spinRad = CosmicTransitionMath.planetSpinRadians(authoritativeCosmicSec);
        Vec3 bodyNormal = CosmicTransitionMath.orbitalWorldDirToBodyNormal(radial, spinRad, target.axialTiltDeg());
        return mapBodyNormalToPlanarXZ(bodyNormal);
    }

    public static Vec3 bodyLatLonToOrbitalWorldPos(
            PlanetTarget target,
            double latRad,
            double lonRad,
            double orbitalRadius,
            double authoritativeCosmicSec
    ) {
        double clat = Math.cos(latRad);
        Vec3 bodyNormal = new Vec3(
                clat * Math.cos(lonRad),
                Math.sin(latRad),
                clat * Math.sin(lonRad)
        );
        float spinRad = CosmicTransitionMath.planetSpinRadians(authoritativeCosmicSec);
        Vec3 worldDir = CosmicTransitionMath.bodyNormalToOrbitalWorldDir(bodyNormal, spinRad, target.axialTiltDeg());
        return target.beaconPos().add(worldDir.scale(orbitalRadius));
    }

    private static BlockPos mapBodyNormalToPlanarXZ(Vec3 bodyUnitNormal) {
        double nx = bodyUnitNormal.x;
        double ny = Mth.clamp(bodyUnitNormal.y, -1.0, 1.0);
        double nz = bodyUnitNormal.z;

        double lon = (Math.abs(ny) > 0.985) ? 0.0 : Math.atan2(nz, nx);
        double lat = Math.asin(ny);

        int mappedX = (int) Math.round((lon / Math.PI) * ORBITAL_REENTRY_MAX_SPAN);
        int mappedZ = (int) Math.round((-lat / (Math.PI * 0.5)) * ORBITAL_REENTRY_MAX_SPAN);
        return new BlockPos(mappedX, 0, mappedZ);
    }

    // ==================== AUD-03: 跨维度 RegionTicket 区块异步预热池 ====================

    public static boolean issueCosmicRegionPrewarm(ServerPlayer player, ServerLevel targetLevel, BlockPos predictedTargetPos) {
        if (player == null || targetLevel == null || predictedTargetPos == null) return false;
        long nowTick = (player.server != null && player.server.overworld() != null)
                ? player.server.overworld().getGameTime()
                : targetLevel.getGameTime();
        ChunkPos centerChunk = new ChunkPos(predictedTargetPos);

        PrewarmRecord prev = LAST_PREWARM_BY_PLAYER.get(player.getUUID());
        if (prev != null
                && prev.targetDimension().equals(targetLevel.dimension())
                && prev.centerChunk().equals(centerChunk)
                && (nowTick - prev.issuedServerTick()) >= 0
                && (nowTick - prev.issuedServerTick()) < PREWARM_DEDUP_INTERVAL_TICKS) {
            return false;
        }

        ServerChunkCache chunkSource = targetLevel.getChunkSource();
        chunkSource.addRegionTicket(COSMIC_PREWARM_TICKET, centerChunk, PREWARM_TICKET_RADIUS, centerChunk, true);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                chunkSource.getChunkFuture(centerChunk.x + dx, centerChunk.z + dz, ChunkStatus.FULL, true);
            }
        }

        if (!targetLevel.dimension().equals(UltraDimensions.DEEP_SPACE)
                && !PlanetLandmarkPlacer.isLandmarkBuilt(targetLevel, targetLevel.dimension())) {
            ChunkPos capitalChunk = new ChunkPos(0, 0);
            if (!capitalChunk.equals(centerChunk)) {
                chunkSource.addRegionTicket(COSMIC_PREWARM_TICKET, capitalChunk, 2, capitalChunk, true);
                chunkSource.getChunkFuture(0, 0, ChunkStatus.FULL, true);
            }
        }

        LAST_PREWARM_BY_PLAYER.put(
                player.getUUID(),
                new PrewarmRecord(targetLevel.dimension(), centerChunk, PREWARM_TICKET_RADIUS, nowTick)
        );
        TOTAL_PREWARM_TICKETS_ISSUED.incrementAndGet();
        return true;
    }

    public static Optional<PrewarmRecord> getLastPrewarmRecord(UUID playerId) {
        return Optional.ofNullable(LAST_PREWARM_BY_PLAYER.get(playerId));
    }

    public static long getTotalPrewarmTicketsIssued() {
        return TOTAL_PREWARM_TICKETS_ISSUED.get();
    }

    public static void clearPrewarmRecordForTest(UUID playerId) {
        LAST_PREWARM_BY_PLAYER.remove(playerId);
    }

    public static BlockPos predictOrbitalReentryPlanarPos(ServerPlayer player, UltraPlayerState state, PlanetTarget target) {
        Optional<BlockPos> savedAnchor = state.getDepartureAnchor(target.dimension());
        boolean forceOrbitalAngle = player.isShiftKeyDown();
        if (savedAnchor.isPresent() && !forceOrbitalAngle) {
            BlockPos anchor = savedAnchor.get();
            return new BlockPos(anchor.getX(), 0, anchor.getZ());
        }
        double authSec = CosmicTransitionMath.authoritativeCosmicTimeSeconds(player.server, 0.0f);
        return mapOrbitalApproachToPlanarXZ(player.position(), target, authSec);
    }

    public static void tickPlayerTravel(ServerPlayer player, UltraPlayerState state) {
        ResourceKey<Level> currentDim = player.level().dimension();

        // 0. 跨宇宙超级红球次元突破蓄力推进（Shift+H 触发）+ AUD-03 提前预热目标星球区块
        if (state.travelSphere() && state.warpChargeTicks() > 0) {
            int nextCharge = state.warpChargeTicks() + 1;
            state.setWarpChargeTicks(nextCharge);

            if (nextCharge == 2 && player.server != null) {
                int idx = Math.floorMod(state.cosmicTargetIndex(), PLANETS.size());
                PlanetTarget warpTarget = PLANETS.get(idx);
                if (currentDim.equals(warpTarget.dimension())) {
                    warpTarget = PLANETS.get((idx + 1) % PLANETS.size());
                }
                ServerLevel warpDest = player.server.getLevel(warpTarget.dimension());
                if (warpDest != null) {
                    BlockPos anchor = state.getDepartureAnchor(warpTarget.dimension()).orElse(BlockPos.ZERO);
                    issueCosmicRegionPrewarm(player, warpDest, anchor);
                }
            }

            if (player.level() instanceof ServerLevel sl) {
                Vec3 riftCenter = player.getEyePosition().add(player.getLookAngle().normalize().scale(3.2));
                sl.sendParticles(ParticleTypes.PORTAL, riftCenter.x, riftCenter.y, riftCenter.z, 18, 0.9, 0.9, 0.9, 0.35);
                sl.sendParticles(ParticleTypes.FLAME, riftCenter.x, riftCenter.y, riftCenter.z, 10, 0.6, 0.6, 0.6, 0.08);
            }
            if (nextCharge % 4 == 0) {
                UltraNetwork.syncToTrackingAndSelf(player);
            }
            if (nextCharge >= UltraPlayerState.WARP_CHARGE_TICKS_REQUIRED) {
                executeRedSphereDimensionalBreach(player, state);
                return;
            }
        }

        // 0.5 赤红流星再入触地（含液面防溺水/熔岩兜底保护）：红球触地或触及海面瞬间炸裂展开巨人姿态！
        if (!currentDim.equals(UltraDimensions.DEEP_SPACE) && RED_METEOR_REENTRY.contains(player.getUUID())) {
            if (!state.travelSphere()) {
                RED_METEOR_REENTRY.remove(player.getUUID());
            } else {
                boolean hitFluid = player.isInWaterOrBubble() || player.isInLava();
                if (player.onGround() || player.verticalCollisionBelow || hitFluid) {
                    RED_METEOR_REENTRY.remove(player.getUUID());
                    if (hitFluid && player.level() instanceof ServerLevel fluidLevel) {
                        BlockPos fluidSafe = resolveAdaptivePlanetaryLanding(
                                fluidLevel, player.getBlockX(), player.getBlockZ(),
                                state.activeForm() != null ? state.activeForm().giantScale() : DEFAULT_GIANT_CLEARANCE_SCALE);
                        player.setPos(fluidSafe.getX() + 0.5, fluidSafe.getY(), fluidSafe.getZ() + 0.5);
                        player.setDeltaMovement(Vec3.ZERO);
                    }
                    state.setTravelSphere(false);
                    state.setSpaceSpeedGear(1);
                    state.setRiseTicks(18);
                    UltraHeroSpec.UltraFormSpec form = state.activeForm();
                    if (form != null) {
                        Vec3 safe = UltraTransformManager.findSafeGiantPos(player, form.giantScale());
                        if (safe != null) {
                            player.setPos(safe.x, safe.y, safe.z);
                            state.setGiantMode(true);
                            UltraTransformManager.applyScaleAttribute(player, form.giantScale());
                        } else {
                            UltraTransformManager.applyScaleAttribute(player, UltraTransformManager.HUMAN_SCALE);
                        }
                    }
                    if (player.level() instanceof ServerLevel sl) {
                        sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, player.getX(), player.getY() + 0.5, player.getZ(), 2, 0.4, 0.2, 0.4, 0.02);
                        sl.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 1.0, player.getZ(), 48, 2.2, 0.6, 2.2, 0.16);
                        sl.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.8, player.getZ(), 32, 1.5, 2.0, 1.5, 0.14);
                        for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(7.5),
                                ent -> ent != player && ent.isAlive())) {
                            Vec3 away = e.position().subtract(player.position()).normalize();
                            e.push(away.x * 1.5, 0.55, away.z * 1.5);
                            if (e instanceof cn.aca.ultraman.entity.kaiju.KaijuEntity || e instanceof net.minecraft.world.entity.monster.Enemy) {
                                UltraProjectileEntity.applyUltraSkillDamage(sl, player, e, 28.0f);
                            }
                        }
                    }
                    player.level().playSound(null, player.blockPosition(), ModSounds.RED_SPHERE_EXIT.get(), SoundSource.PLAYERS, 1.25f, 1.0f);
                    player.displayClientMessage(Component.literal("§c★ 超级红球着陆展开！大地屹立光之巨人！"), true);
                    UltraNetwork.syncToTrackingAndSelf(player);
                }
            }
        }

        // 1. 行星维度高空：AUD-03 在 Y >= 400m 提前下发深空 RegionTicket 异步预热；Y >= 460 无白闪切入深空轨道
        if (!currentDim.equals(UltraDimensions.DEEP_SPACE)) {
            PREV_DEEP_SPACE_POS.remove(player.getUUID());
            if (player.getY() >= CosmicTransitionMath.PREWARM_Y && player.server != null) {
                ServerLevel space = player.server.getLevel(UltraDimensions.DEEP_SPACE);
                if (space != null) {
                    PlanetTarget from = findByDimension(currentDim);
                    issueCosmicRegionPrewarm(player, space, BlockPos.containing(from.beaconPos()));
                }
            }
            if (player.getY() >= CosmicTransitionMath.HANDOFF_Y) {
                enterDeepSpace(player, state);
            }
            return;
        }

        // 2. 深空维度：自动包裹超级红球 & AUD-03 近轨 (dist <= captureRadius + 90m) 异步预热目标星球落点区块 & V19.0 连续线段扫掠大气捕获切入
        if (!state.travelSphere()) {
            state.setTravelSphere(true);
            UltraNetwork.syncToTrackingAndSelf(player);
        }
        if (player.level() instanceof ServerLevel spaceLevel && player.tickCount % 60 == 0) {
            ensurePlanetBeacons(spaceLevel);
        }

        if (player.position().length() > DEEP_SPACE_MAX_RADIUS) {
            player.setPos(player.position().normalize().scale(DEEP_SPACE_MAX_RADIUS - 150.0));
            PREV_DEEP_SPACE_POS.remove(player.getUUID());
        }

        Vec3 curPos = player.position();
        Vec3 prevPos = PREV_DEEP_SPACE_POS.put(player.getUUID(), curPos);

        double currentSpeed = Math.max(
                redSphereTargetSpeed(true, state.spaceSpeedGear()),
                prevPos != null ? curPos.distanceTo(prevPos) : 0.0
        );
        double prewarmMargin = Math.max(CosmicTransitionMath.PREWARM_CAPTURE_SHELL_MARGIN, currentSpeed * 20.0);

        for (PlanetTarget target : PLANETS) {
            double sweptDist = segmentToPointDistance(prevPos, curPos, target.beaconPos());
            if (sweptDist <= target.captureRadius()) {
                PREV_DEEP_SPACE_POS.remove(player.getUUID());
                landOnPlanetAsRedMeteor(player, state, target, false);
                return;
            }
            if (sweptDist <= target.captureRadius() + prewarmMargin && player.server != null) {
                ServerLevel destLevel = player.server.getLevel(target.dimension());
                if (destLevel != null) {
                    BlockPos predictedPlanar = predictOrbitalReentryPlanarPos(player, state, target);
                    issueCosmicRegionPrewarm(player, destLevel, predictedPlanar);
                }
            }
        }
    }

    public static void clearPrevDeepSpacePosForTest(UUID playerId) {
        PREV_DEEP_SPACE_POS.remove(playerId);
    }

    public static boolean executeRedSphereDimensionalBreach(ServerPlayer player, UltraPlayerState state) {
        int idx = Math.floorMod(state.cosmicTargetIndex(), PLANETS.size());
        PlanetTarget target = PLANETS.get(idx);
        if (player.level().dimension().equals(target.dimension())) {
            idx = (idx + 1) % PLANETS.size();
            state.setCosmicTargetIndex(idx);
            target = PLANETS.get(idx);
        }
        state.setWarpChargeTicks(0);
        if (!player.isCreative()) {
            state.setEnergy(Math.max(25, state.energy() - 80));
        }
        return landOnPlanetAsRedMeteor(player, state, target, true);
    }

    public static void enterDeepSpace(ServerPlayer player, UltraPlayerState state) {
        ServerLevel space = player.server.getLevel(UltraDimensions.DEEP_SPACE);
        if (space == null) return;

        ResourceKey<Level> fromDim = player.level().dimension();
        if (!fromDim.equals(UltraDimensions.DEEP_SPACE)) {
            state.recordDepartureAnchor(fromDim, player.blockPosition());
            state.setReturnDimension(fromDim);
        }

        PlanetTarget fromPlanet = findByDimension(fromDim);
        double spawnOffset = CosmicTransitionMath.handoffSpawnOffsetFromCenter(fromPlanet.planetRadius());
        Vec3 spawnPos = fromPlanet.beaconPos().add(0.0, spawnOffset, 0.0);
        Vec3 currentVel = player.getDeltaMovement();
        Vec3 carryVel = new Vec3(currentVel.x, Math.max(currentVel.y, 0.55), currentVel.z);

        state.setTravelSphere(true);
        if (state.giantMode()) {
            UltraTransformManager.applyScaleAttribute(player, 1.35f);
        }
        issueCosmicRegionPrewarm(player, space, BlockPos.containing(spawnPos));
        space.getChunk(BlockPos.containing(spawnPos));
        ensurePlanetBeacons(space);

        player.changeDimension(new DimensionTransition(
                space, spawnPos, carryVel, player.getYRot(), player.getXRot(), DimensionTransition.DO_NOTHING
        ));
        SolarEnvironmentManager.syncEntityPlanetaryGravity(player);
        player.getAbilities().mayfly = true;
        player.getAbilities().flying = true;
        if (player.connection != null) player.onUpdateAbilities();
        player.level().playSound(null, player.blockPosition(), ModSounds.COSMIC_WARP_WHOOSH.get(), SoundSource.PLAYERS, 0.95f, 1.0f);
        player.displayClientMessage(Component.literal("§c★ 超级红球已冲入宇宙深空！§7[Ctrl] 切1/2/3/4档 | [H] 锁星标 | [Shift+H] 跨宇宙折跃"), true);
        UltraNetwork.syncToTrackingAndSelf(player);
        UltraNetwork.syncCosmicClockToPlayer(player);
    }

    public static void landOnPlanet(ServerPlayer player, UltraPlayerState state, PlanetTarget target) {
        landOnPlanetAsRedMeteor(player, state, target, false);
    }

    public static boolean landOnPlanetAsRedMeteor(ServerPlayer player, UltraPlayerState state, PlanetTarget target, boolean fromBreach) {
        ServerLevel dest = player.server.getLevel(target.dimension());
        if (dest == null) return false;

        ResourceKey<Level> sourceDim = player.level().dimension();
        boolean fromDeepSpaceOrbit = sourceDim.equals(UltraDimensions.DEEP_SPACE) && !fromBreach;
        if (!sourceDim.equals(UltraDimensions.DEEP_SPACE) && !sourceDim.equals(target.dimension())) {
            state.recordDepartureAnchor(sourceDim, player.blockPosition());
            state.setReturnDimension(sourceDim);
        }

        float giantScale = (state.activeForm() != null) ? state.activeForm().giantScale() : DEFAULT_GIANT_CLEARANCE_SCALE;

        // 1. 对金星等高空浮云地标先行落成 Y=212 停机甲板，再解算首都原点安全着陆坐标与 SavedData 地标
        PlanetLandmarkPlacer.ensureFloatingLandmarkBeforeHeightSample(dest, target.dimension());
        BlockPos capitalOrigin = resolveAdaptivePlanetaryLanding(dest, 0, 0, giantScale);
        PlanetLandmarkPlacer.ensureLandmark(dest, target.dimension(), capitalOrigin);

        // 2. 计算本次再入落点坐标（AUD-01 权威自转同步球面经纬度映射 + 持久化离港锚点）
        Optional<BlockPos> savedAnchor = state.getDepartureAnchor(target.dimension());
        boolean forceOrbitalAngle = fromDeepSpaceOrbit && player.isShiftKeyDown();
        int landingX = 0;
        int landingZ = 0;
        if (savedAnchor.isPresent() && !forceOrbitalAngle) {
            landingX = savedAnchor.get().getX();
            landingZ = savedAnchor.get().getZ();
        } else if (fromDeepSpaceOrbit) {
            double authSec = CosmicTransitionMath.authoritativeCosmicTimeSeconds(player.server, 0.0f);
            BlockPos mapped = mapOrbitalApproachToPlanarXZ(player.position(), target, authSec);
            landingX = mapped.getX();
            landingZ = mapped.getZ();
        }

        BlockPos spawn = (landingX == 0 && landingZ == 0)
                ? capitalOrigin
                : resolveAdaptivePlanetaryLanding(dest, landingX, landingZ, giantScale);

        issueCosmicRegionPrewarm(player, dest, spawn);

        state.setTravelSphere(true);
        state.setSpaceSpeedGear(2);
        state.setWarpChargeTicks(0);
        if (state.giantMode()) {
            UltraTransformManager.applyScaleAttribute(player, 1.35f);
        }
        RED_METEOR_REENTRY.add(player.getUUID());

        double reentryY = fromBreach
                ? Math.max(spawn.getY() + 95.0, 205.0)
                : Math.max(spawn.getY() + 140.0, CosmicTransitionMath.REENTRY_SPAWN_Y);
        reentryY = Math.min(reentryY, dest.getMaxBuildHeight() - 16.0);
        Vec3 landVec = new Vec3(spawn.getX() + 0.5, reentryY, spawn.getZ() + 0.5);
        Vec3 diveVel = new Vec3(0.0, -1.65, 0.0);

        player.changeDimension(new DimensionTransition(
                dest, landVec, diveVel, player.getYRot(), player.getXRot(), DimensionTransition.DO_NOTHING
        ));
        SolarEnvironmentManager.syncEntityPlanetaryGravity(player);
        player.getAbilities().mayfly = true;
        player.getAbilities().flying = true;
        if (player.connection != null) player.onUpdateAbilities();

        dest.playSound(null, spawn, ModSounds.COSMIC_ARRIVAL.get(), SoundSource.PLAYERS, 1.2f, 1.0f);
        dest.sendParticles(ParticleTypes.FLASH, landVec.x, landVec.y, landVec.z, 2, 0.4, 0.4, 0.4, 0);
        dest.sendParticles(ParticleTypes.FLAME, landVec.x, landVec.y, landVec.z, 40, 1.4, 1.4, 1.4, 0.18);

        String gravBadge = String.format(" §b[%.2fg]", target.gravityRatio());
        String prefix = fromBreach ? "§c★ 超级红球突破次元壁降临：" : "§c★ 超级红球穿越大气层再入：";
        String coordNote = (spawn.getX() == 0 && spawn.getZ() == 0)
                ? " §7[首都基地 (0, " + spawn.getY() + ", 0)]"
                : " §7[落点 (" + spawn.getX() + ", " + spawn.getZ() + ")]";
        player.displayClientMessage(Component.literal(prefix + "§e" + target.zhName() + gravBadge + coordNote), true);
        UltraNetwork.syncToTrackingAndSelf(player);
        UltraNetwork.syncCosmicClockToPlayer(player);
        return true;
    }

    public static void warpToPlanetById(ServerPlayer player, String planetId) {
        if ("deep_space".equals(planetId)) {
            var state = player.getData(cn.aca.ultraman.attachment.UltraAttachments.PLAYER_STATE);
            enterDeepSpace(player, state);
            return;
        }
        PlanetTarget target = findById(planetId);
        if (target == null) return;
        var state = player.getData(cn.aca.ultraman.attachment.UltraAttachments.PLAYER_STATE);
        if (!player.isCreative() && !state.isTransformed()) {
            player.displayClientMessage(Component.literal("§e请先变身奥特曼再进行宇宙航行跃迁！"), true);
            return;
        }
        landOnPlanetAsRedMeteor(player, state, target, true);
    }

    public static void ensurePlanetBeacons(ServerLevel spaceLevel) {
        for (PlanetTarget target : PLANETS) {
            BlockPos bp = BlockPos.containing(target.beaconPos());
            if (!spaceLevel.hasChunk(bp.getX() >> 4, bp.getZ() >> 4)) continue;
            AABB box = new AABB(target.beaconPos(), target.beaconPos()).inflate(24.0);
            List<PlanetBeaconEntity> existing = spaceLevel.getEntitiesOfClass(PlanetBeaconEntity.class, box,
                    b -> target.id().equals(b.planetId()));
            if (existing.isEmpty()) {
                PlanetBeaconEntity beacon = new PlanetBeaconEntity(ModEntities.PLANET_BEACON.get(), spaceLevel);
                beacon.configure(target);
                beacon.setPos(target.beaconPos());
                spaceLevel.addFreshEntity(beacon);
            }
        }
    }

    // ==================== AUD-02: 复杂山海地形自适应防窒息与海面光之浮台解算器 ====================

    public static BlockPos findSafeLandingPos(ServerLevel level, int x, int z) {
        return resolveAdaptivePlanetaryLanding(level, x, z, DEFAULT_GIANT_CLEARANCE_SCALE);
    }

    public static BlockPos resolveAdaptivePlanetaryLanding(ServerLevel level, int targetX, int targetZ, float giantScale) {
        int clearHeight = Math.max(9, (int) Math.ceil(1.85 * Math.max(giantScale, 1.0f)));
        ensureNeighborhoodChunksLoaded(level, targetX, targetZ, 12);

        int centerMotionY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, targetX, targetZ);
        if (isDrySafeGiantColumn(level, targetX, centerMotionY, targetZ, clearHeight)) {
            clearSoftFoliageInEnvelope(level, targetX, centerMotionY, targetZ, 1, clearHeight);
            return new BlockPos(targetX, centerMotionY, targetZ);
        }

        int[] radii = {2, 4, 6, 9, 12};
        BlockPos bestNatural = null;
        double bestScore = -Double.MAX_VALUE;
        for (int r : radii) {
            for (int i = 0; i < 8; i++) {
                double ang = i * (Math.PI / 4.0);
                int cx = targetX + (int) Math.round(Math.cos(ang) * r);
                int cz = targetZ + (int) Math.round(Math.sin(ang) * r);
                int cy = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx, cz);
                if (isDrySafeGiantColumn(level, cx, cy, cz, clearHeight)) {
                    double score = -r * 4.0 + (cy - centerMotionY) * 0.25;
                    if (score > bestScore) {
                        bestScore = score;
                        bestNatural = new BlockPos(cx, cy, cz);
                    }
                }
            }
            if (bestNatural != null) {
                clearSoftFoliageInEnvelope(level, bestNatural.getX(), bestNatural.getY(), bestNatural.getZ(), 1, clearHeight);
                return bestNatural;
            }
        }

        if (centerMotionY > level.getMinBuildHeight() + 2) {
            BlockPos belowCenter = new BlockPos(targetX, centerMotionY - 1, targetZ);
            BlockState belowState = level.getBlockState(belowCenter);
            if (!belowState.getFluidState().isEmpty()) {
                int fluidDeckY = computeMaxFluidOrMotionHeight(level, targetX, targetZ, 2);
                buildPhotonicFloatingPad(level, targetX, fluidDeckY, targetZ, true, clearHeight);
                return new BlockPos(targetX, fluidDeckY + 1, targetZ);
            }
        }

        int summitY;
        if (centerMotionY <= level.getMinBuildHeight() + 2) {
            summitY = Math.max(72, level.getSeaLevel() + 1);
        } else {
            summitY = computeMaxFluidOrMotionHeight(level, targetX, targetZ, 2);
            summitY = Mth.clamp(summitY, level.getMinBuildHeight() + 4, level.getMaxBuildHeight() - clearHeight - 2);
        }
        buildPhotonicFloatingPad(level, targetX, summitY - 1, targetZ, false, clearHeight);
        return new BlockPos(targetX, summitY, targetZ);
    }

    private static void ensureNeighborhoodChunksLoaded(ServerLevel level, int x, int z, int marginBlocks) {
        int minCx = (x - marginBlocks) >> 4;
        int maxCx = (x + marginBlocks) >> 4;
        int minCz = (z - marginBlocks) >> 4;
        int maxCz = (z + marginBlocks) >> 4;
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                level.getChunk(cx, cz);
            }
        }
    }

    private static boolean isDrySafeGiantColumn(ServerLevel level, int cx, int footY, int cz, int clearHeight) {
        if (footY <= level.getMinBuildHeight() + 2 || footY + clearHeight >= level.getMaxBuildHeight() - 1) {
            return false;
        }
        BlockPos supportPos = new BlockPos(cx, footY - 1, cz);
        BlockState support = level.getBlockState(supportPos);
        if (!support.getFluidState().isEmpty()
                || support.getCollisionShape(level, supportPos).isEmpty()
                || isHazardousSurfaceBlock(support)) {
            return false;
        }

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int colTopY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx + dx, cz + dz);
                if (colTopY > footY + 1 || colTopY < footY - 2) {
                    return false;
                }
                BlockPos neighborSupportPos = new BlockPos(cx + dx, colTopY - 1, cz + dz);
                BlockState neighborSupport = level.getBlockState(neighborSupportPos);
                if (!neighborSupport.getFluidState().isEmpty() || isHazardousSurfaceBlock(neighborSupport)) {
                    return false;
                }
                for (int dy = 0; dy < clearHeight; dy++) {
                    BlockPos airCheck = new BlockPos(cx + dx, footY + dy, cz + dz);
                    BlockState bs = level.getBlockState(airCheck);
                    if (!bs.getFluidState().isEmpty()) {
                        return false;
                    }
                    if (!bs.getCollisionShape(level, airCheck).isEmpty() && !isSoftClearableFoliage(bs)) {
                        return false;
                    }
                }
            }
        }
        return true;
    }

    private static boolean isHazardousSurfaceBlock(BlockState state) {
        return state.is(Blocks.MAGMA_BLOCK)
                || state.is(Blocks.CACTUS)
                || state.is(Blocks.POWDER_SNOW)
                || state.is(Blocks.CAMPFIRE)
                || state.is(Blocks.SOUL_CAMPFIRE)
                || state.is(Blocks.FIRE)
                || state.is(Blocks.SOUL_FIRE)
                || state.is(Blocks.SWEET_BERRY_BUSH)
                || state.is(Blocks.WITHER_ROSE)
                || state.is(Blocks.POINTED_DRIPSTONE);
    }

    private static boolean isSoftClearableFoliage(BlockState state) {
        return state.is(BlockTags.LEAVES) || state.canBeReplaced();
    }

    private static void clearSoftFoliageInEnvelope(ServerLevel level, int cx, int footY, int cz, int halfRadius, int clearHeight) {
        for (int dx = -halfRadius; dx <= halfRadius; dx++) {
            for (int dz = -halfRadius; dz <= halfRadius; dz++) {
                for (int dy = 0; dy < clearHeight; dy++) {
                    BlockPos bp = new BlockPos(cx + dx, footY + dy, cz + dz);
                    BlockState bs = level.getBlockState(bp);
                    if (!bs.isAir() && bs.getFluidState().isEmpty() && isSoftClearableFoliage(bs)) {
                        level.setBlockAndUpdate(bp, Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }
    }

    private static int computeMaxFluidOrMotionHeight(ServerLevel level, int cx, int cz, int halfRadius) {
        int maxY = level.getMinBuildHeight() + 4;
        for (int dx = -halfRadius; dx <= halfRadius; dx++) {
            for (int dz = -halfRadius; dz <= halfRadius; dz++) {
                int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx + dx, cz + dz);
                if (y > maxY) {
                    maxY = y;
                }
            }
        }
        return maxY;
    }

    private static void buildPhotonicFloatingPad(
            ServerLevel level, int cx, int deckY, int cz, boolean marineTheme, int clearHeight
    ) {
        BlockState rimBlock = marineTheme ? Blocks.PRISMARINE_BRICKS.defaultBlockState() : Blocks.SMOOTH_QUARTZ.defaultBlockState();
        BlockState coreBlock = Blocks.SEA_LANTERN.defaultBlockState();
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                BlockPos floorPos = new BlockPos(cx + dx, deckY, cz + dz);
                BlockState existing = level.getBlockState(floorPos);
                if (existing.isAir()
                        || !existing.getFluidState().isEmpty()
                        || existing.canBeReplaced()
                        || existing.is(BlockTags.LEAVES)
                        || isHazardousSurfaceBlock(existing)) {
                    boolean cross = (dx == 0 && Math.abs(dz) <= 1) || (dz == 0 && Math.abs(dx) <= 1);
                    level.setBlockAndUpdate(floorPos, cross ? coreBlock : rimBlock);
                }
                for (int dy = 1; dy <= clearHeight; dy++) {
                    BlockPos abovePos = new BlockPos(cx + dx, deckY + dy, cz + dz);
                    BlockState aboveState = level.getBlockState(abovePos);
                    if (!aboveState.isAir() && (!aboveState.getFluidState().isEmpty() || isSoftClearableFoliage(aboveState))) {
                        level.setBlockAndUpdate(abovePos, Blocks.AIR.defaultBlockState());
                    }
                }
            }
        }
    }
}
