package cn.aca.ultraman.world;

import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.List;

/**
 * 四段式行星至深空无缝过渡统一光学、天体本影、伴星天幕几何与多人权威天体相位同步公式（服务端与客户端共享，V18.2）：
 * - Stage 1~4 跨宇宙升空再入光学与 AUD-01 权威自转相位同步；
 * - V18.2 太阳系大气消光曲线（月球零大气纯黑星穹、金星/泰坦浓密云霾层、木卫二稀薄氧电离极光层）；
 * - V18.2 伴星天幕光学注册表（月球天顶巨型蓝地球 Earthrise、火星双卫火卫一/二、木卫二 20.6° 巨型条纹木星与木卫一、泰坦 48° 宽幅卡西尼环带土星）。
 */
public final class CosmicTransitionMath {
    public static final double ATMO_TAKEOVER_Y = 135.0;
    public static final double CLOUD_DECK_LOW_Y = 188.0;
    public static final double CLOUD_DECK_HIGH_Y = 208.0;
    public static final double PLANET_EMERGE_START_Y = 210.0;
    public static final double PLANET_FULL_OPAQUE_Y = 345.0;
    public static final double PREWARM_Y = 400.0;
    public static final double PREWARM_CAPTURE_SHELL_MARGIN = 90.0;
    public static final double HANDOFF_Y = 460.0;
    public static final double REENTRY_SPAWN_Y = 395.0;

    public static final float PLANET_SPIN_RAD_PER_SEC = 0.045f;
    public static final long COSMIC_CYCLE_TICKS = 1_728_000L;
    public static final double COSMIC_CYCLE_SECONDS = 86_400.0;
    public static final double HANDOFF_REL_HEIGHT_RATIO = 0.45;

    /** 深空木卫二旁伴生巨行星「木星」的世界坐标与半径（与新欧罗巴保持 ~429m 安全双星轨道间距） */
    public static final Vec3 DEEP_SPACE_JUPITER_POS = new Vec3(1520.0, -110.0, 1180.0);
    public static final double DEEP_SPACE_JUPITER_RADIUS = 205.0;

    /** 深空破碎末日氪星旁伴生红巨星「拉奥（Rao）」的世界坐标与半径（洛希极限压顶天幕） */
    public static final Vec3 DEEP_SPACE_RAO_POS = new Vec3(3920.0, -185.0, -2790.0);
    public static final double DEEP_SPACE_RAO_RADIUS = 310.0;

    /**
     * 破碎/裂壳星球共享渲染参数契约（供 SpecialPlanetRenderer 与 CosmicSkyRenderer 读取）。
     */
    public record ShatterSpec(
            float shatterFactor,
            float coreR,
            float coreG,
            float coreB,
            int shardCount,
            float ringGlowR,
            float ringGlowG,
            float ringGlowB
    ) {
        public static final ShatterSpec NONE = new ShatterSpec(0.0f, 0.0f, 0.0f, 0.0f, 0, 0.0f, 0.0f, 0.0f);
    }

    public static ShatterSpec shatterSpecForPlanetId(String planetId) {
        if (planetId == null) return ShatterSpec.NONE;
        return switch (planetId) {
            case "planet_krypton_doomsday" ->
                    new ShatterSpec(0.85f, 1.00f, 0.42f, 0.14f, 30, 0.35f, 1.00f, 0.48f);
            case "planet_namek" ->
                    new ShatterSpec(0.65f, 0.96f, 0.88f, 0.32f, 22, 0.36f, 1.00f, 0.62f);
            case "planet_empera_forge" ->
                    new ShatterSpec(0.38f, 1.00f, 0.28f, 0.08f, 12, 1.00f, 0.72f, 0.22f);
            case "monster_graveyard" ->
                    new ShatterSpec(0.32f, 0.92f, 0.18f, 0.22f, 10, 0.95f, 0.30f, 0.24f);
            case "planet_l77" ->
                    new ShatterSpec(0.28f, 1.00f, 0.56f, 0.20f, 8, 1.00f, 0.70f, 0.30f);
            default -> ShatterSpec.NONE;
        };
    }

    private static final Vector3f UNIVERSAL_SUN_DIR = new Vector3f(0.62f, 0.46f, -0.635f).normalize();

    public enum RingStyle {
        NONE,
        STANDARD,
        SATURN_CASSINI
    }

    /**
     * 行星地表仰望天穹时悬停的伴星/母行星光学规格（由 CosmicSkyRenderer 与自动化光学单测共享）。
     */
    public record CompanionCelestialSpec(
            String textureId,
            String zhName,
            Vector3f skyDirection,
            float renderDistance,
            float renderRadius,
            float axialTiltDeg,
            RingStyle ringStyle,
            float cloudStrength,
            float oceanSpecStrength,
            int glowColor,
            float spinSpeedMultiplier
    ) {
        public float angularDiameterDegrees() {
            float ratio = Mth.clamp(renderRadius / Math.max(renderDistance, 1.0f), 0.0f, 0.9999f);
            return (float) Math.toDegrees(2.0 * Math.asin(ratio));
        }

        public float outerRingAngularSpanDegrees() {
            if (ringStyle == RingStyle.NONE) {
                return angularDiameterDegrees();
            }
            float ringMult = (ringStyle == RingStyle.SATURN_CASSINI) ? 2.28f : 1.98f;
            float ratio = Mth.clamp((renderRadius * ringMult) / Math.max(renderDistance, 1.0f), 0.0f, 0.9999f);
            return (float) Math.toDegrees(2.0 * Math.asin(ratio));
        }
    }

    private static final List<CompanionCelestialSpec> MOON_COMPANIONS = List.of(
            new CompanionCelestialSpec(
                    "overworld", "蓝色地球 · 地出",
                    new Vector3f(-0.34f, 0.76f, 0.55f).normalize(),
                    240.0f, 31.0f, 23.4f, RingStyle.NONE,
                    1.00f, 0.95f, 0xFF70B8FF, 1.0f)
    );

    private static final List<CompanionCelestialSpec> MARS_COMPANIONS = List.of(
            new CompanionCelestialSpec(
                    "companion_mars_moon", "火卫一 · 福波斯",
                    new Vector3f(-0.42f, 0.68f, 0.60f).normalize(),
                    220.0f, 6.4f, 12.0f, RingStyle.NONE,
                    0.0f, 0.0f, 0xFFC8B4A0, 2.4f),
            new CompanionCelestialSpec(
                    "companion_mars_moon", "火卫二 · 德摩斯",
                    new Vector3f(0.56f, 0.79f, 0.24f).normalize(),
                    240.0f, 3.3f, -8.0f, RingStyle.NONE,
                    0.0f, 0.0f, 0xFFD8CCB8, 1.5f)
    );

    private static final List<CompanionCelestialSpec> EUROPA_COMPANIONS = List.of(
            new CompanionCelestialSpec(
                    "companion_jupiter", "木星 · 大红斑巨行星",
                    new Vector3f(-0.48f, 0.56f, 0.67f).normalize(),
                    240.0f, 43.0f, 3.1f, RingStyle.NONE,
                    0.35f, 0.05f, 0xFFE8B278, 1.35f),
            new CompanionCelestialSpec(
                    "companion_io", "木卫一 · 硫磺火山卫星",
                    new Vector3f(-0.20f, 0.67f, 0.71f).normalize(),
                    235.0f, 7.6f, 2.0f, RingStyle.NONE,
                    0.05f, 0.0f, 0xFFFFD24C, 1.8f)
    );

    private static final List<CompanionCelestialSpec> TITAN_COMPANIONS = List.of(
            new CompanionCelestialSpec(
                    "companion_saturn", "土星 · 卡西尼宽环巨行星",
                    new Vector3f(0.52f, 0.58f, -0.63f).normalize(),
                    250.0f, 46.0f, 26.7f, RingStyle.SATURN_CASSINI,
                    0.28f, 0.04f, 0xFFF5C878, 1.25f)
    );

    private static final List<CompanionCelestialSpec> KRYPTON_COMPANIONS = List.of(
            new CompanionCelestialSpec(
                    "companion_rao", "红巨星 · 拉奥（洛希极限压顶）",
                    new Vector3f(0.32f, 0.906f, -0.28f).normalize(),
                    210.0f, 64.0f, 8.0f, RingStyle.NONE,
                    0.18f, 0.0f, 0xFFFF4A24, 0.85f)
    );

    private static final List<CompanionCelestialSpec> NAMEK_COMPANIONS = List.of(
            new CompanionCelestialSpec(
                    "companion_io", "那美克恒星 · 曜一",
                    new Vector3f(0.45f, 0.82f, -0.35f).normalize(),
                    235.0f, 12.0f, 0.0f, RingStyle.NONE,
                    0.05f, 0.0f, 0xFFFFF0A0, 1.1f),
            new CompanionCelestialSpec(
                    "companion_io", "那美克恒星 · 曜二",
                    new Vector3f(-0.62f, 0.61f, 0.49f).normalize(),
                    245.0f, 9.5f, 0.0f, RingStyle.NONE,
                    0.05f, 0.0f, 0xFFDFFFA8, 1.4f),
            new CompanionCelestialSpec(
                    "companion_io", "那美克恒星 · 曜三",
                    new Vector3f(0.24f, 0.74f, 0.63f).normalize(),
                    240.0f, 8.0f, 0.0f, RingStyle.NONE,
                    0.05f, 0.0f, 0xFFA8FFD8, 1.7f)
    );

    private static final List<CompanionCelestialSpec> L77_COMPANIONS = List.of(
            new CompanionCelestialSpec(
                    "companion_rao", "狮子座主星 · 赤日",
                    new Vector3f(0.58f, 0.48f, -0.66f).normalize(),
                    230.0f, 21.0f, 4.0f, RingStyle.NONE,
                    0.12f, 0.0f, 0xFFFF6830, 1.0f),
            new CompanionCelestialSpec(
                    "companion_io", "狮子座伴星 · 琥日",
                    new Vector3f(0.42f, 0.56f, -0.71f).normalize(),
                    240.0f, 12.0f, 0.0f, RingStyle.NONE,
                    0.05f, 0.0f, 0xFFFFC966, 1.6f)
    );

    private static final List<CompanionCelestialSpec> EMPERA_COMPANIONS = List.of(
            new CompanionCelestialSpec(
                    "companion_rao", "安培拉黑日 · 金环日冕",
                    new Vector3f(-0.35f, 0.78f, -0.52f).normalize(),
                    225.0f, 24.0f, 15.0f, RingStyle.STANDARD,
                    0.0f, 0.0f, 0xFFFFA828, 0.65f)
    );

    // ==================== AUD-01: 多人联机客户端权威宇宙时钟锚点状态 ====================
    private static volatile boolean hasClientClockAnchor = false;
    private static volatile long clientAnchorOverworldTicks = 0L;
    private static volatile long clientAnchorLocalLevelTicks = 0L;
    private static volatile ResourceKey<Level> clientAnchorDimension = null;
    private static volatile double lastContinuousClientCosmicSec = 0.0;
    private static volatile long lastContinuousClientNanos = 0L;

    private CosmicTransitionMath() {}

    public static List<CompanionCelestialSpec> companionsForDimension(ResourceKey<Level> dim) {
        if (dim == null) return List.of();
        if (dim.equals(UltraDimensions.SOLAR_MOON)) return MOON_COMPANIONS;
        if (dim.equals(UltraDimensions.SOLAR_MARS)) return MARS_COMPANIONS;
        if (dim.equals(UltraDimensions.SOLAR_EUROPA)) return EUROPA_COMPANIONS;
        if (dim.equals(UltraDimensions.SOLAR_SATURN_TITAN)) return TITAN_COMPANIONS;
        if (dim.equals(UltraDimensions.PLANET_KRYPTON_DOOMSDAY)) return KRYPTON_COMPANIONS;
        if (dim.equals(UltraDimensions.PLANET_NAMEK)) return NAMEK_COMPANIONS;
        if (dim.equals(UltraDimensions.PLANET_L77)) return L77_COMPANIONS;
        if (dim.equals(UltraDimensions.PLANET_EMPERA_FORGE)) return EMPERA_COMPANIONS;
        return List.of();
    }

    /**
     * 按行星真实大气压修正宇宙星海透射因子：
     * - 月球为零大气真空：地表 Y=66 即保持 1.0 纯黑璀璨星穹与银河；
     * - 木卫二为极稀薄氧电离层：地表保持 0.72 半透星海与极光交织；
     * - 金星 / 泰坦为超浓密云霾层：直至爬升越过 Y=230（高于金星 Y=212 浮空站）后才逐步剥离金色大气进入黑曜太空。
     */
    public static float effectivePlanetarySpaceFactor(ResourceKey<Level> dim, double cameraY) {
        if (dim != null) {
            if (dim.equals(UltraDimensions.DEEP_SPACE) || dim.equals(UltraDimensions.SOLAR_MOON)) {
                return 1.0f;
            }
            if (dim.equals(UltraDimensions.SOLAR_EUROPA)) {
                return Mth.lerp(spaceFactor(cameraY, false), 0.72f, 1.0f);
            }
            if (dim.equals(UltraDimensions.SOLAR_VENUS) || dim.equals(UltraDimensions.SOLAR_SATURN_TITAN)) {
                if (cameraY <= 228.0) return 0.0f;
                return smoothstep(228.0, 442.0, cameraY);
            }
            if (dim.equals(UltraDimensions.PLANET_KRYPTON_DOOMSDAY)) {
                // 破碎末日氪星大气已严重剥离，地表即可窥见拉奥红巨星与裂穹星海
                return Mth.lerp(spaceFactor(cameraY, false), 0.52f, 1.0f);
            }
            if (dim.equals(UltraDimensions.PLANET_NAMEK)) {
                // 三恒星永昼薄层翡翠大气
                return Mth.lerp(spaceFactor(cameraY, false), 0.18f, 1.0f);
            }
            if (dim.equals(UltraDimensions.PLANET_PRISM_XMAS) || dim.equals(UltraDimensions.PLANET_BABEL)) {
                // 晶澈高透光大气
                return Mth.lerp(spaceFactor(cameraY, false), 0.30f, 1.0f);
            }
            if (dim.equals(UltraDimensions.PLANET_EMPERA_FORGE)) {
                // 火山烟尘遮蔽，抬升后显露黑日金环与深空
                return Mth.lerp(spaceFactor(cameraY, false), 0.24f, 1.0f);
            }
            if (dim.equals(UltraDimensions.PLANET_L77)) {
                return Mth.lerp(spaceFactor(cameraY, false), 0.22f, 1.0f);
            }
        }
        return spaceFactor(cameraY, false);
    }

    public static float smoothstep(double edge0, double edge1, double x) {
        double span = edge1 - edge0;
        if (Math.abs(span) <= 1.0e-7) {
            return x >= edge1 ? 1.0f : 0.0f;
        }
        float t = (float) Mth.clamp((x - edge0) / span, 0.0, 1.0);
        return t * t * (3.0f - 2.0f * t);
    }

    public static float spaceFactor(double cameraY, boolean isDeepSpace) {
        if (isDeepSpace) return 1.0f;
        if (cameraY <= ATMO_TAKEOVER_Y) return 0.0f;
        double h = cameraY - ATMO_TAKEOVER_Y;
        float expDecay = 1.0f - (float) Math.exp(-h / 86.0);
        float env = smoothstep(ATMO_TAKEOVER_Y, 430.0, cameraY);
        return Mth.clamp(expDecay * 0.55f + env * 0.45f, 0.0f, 1.0f);
    }

    public static float overworldCosmicOverlayAlpha(double cameraY) {
        float sf = spaceFactor(cameraY, false);
        if (sf <= 0.005f) return 0.0f;
        return smoothstep(0.005, 0.36, sf);
    }

    public static float concentricPlanetAlpha(double cameraY) {
        return smoothstep(PLANET_EMERGE_START_Y, PLANET_FULL_OPAQUE_Y, cameraY);
    }

    public static double concentricPlanetCenterY(double cameraY, double planetRadius) {
        float u = smoothstep(PLANET_EMERGE_START_Y, HANDOFF_Y, cameraY);
        double relRatio = Mth.lerp(u, 0.055, HANDOFF_REL_HEIGHT_RATIO);
        return -planetRadius * (1.0 + relRatio);
    }

    public static double handoffSpawnOffsetFromCenter(double planetRadius) {
        return planetRadius * (1.0 + HANDOFF_REL_HEIGHT_RATIO);
    }

    public static double logarithmicRenderDistance(double trueDistance) {
        if (trueDistance <= 850.0) return trueDistance;
        return 850.0 + 420.0 * Math.log1p((trueDistance - 850.0) / 420.0);
    }

    public static float computeRingUmbraFactor(Vector3f ringWorldOffset, float planetRadius, Vector3f sunDir) {
        if (planetRadius <= 0.001f) return 1.0f;
        float alongSun = ringWorldOffset.dot(sunDir);
        if (alongSun >= 0.0f) {
            return 1.0f;
        }
        float perpSq = Math.max(0.0f, ringWorldOffset.lengthSquared() - alongSun * alongSun);
        float perpDist = Mth.sqrt(perpSq);
        float penumbra = smoothstep(planetRadius * 0.92, planetRadius * 1.08, perpDist);
        float nightDepth = smoothstep(0.0, -planetRadius * 0.18, alongSun);
        return 1.0f - nightDepth * (1.0f - penumbra) * 0.92f;
    }

    public static float computeSinglePlanetEclipseTransmittance(Vector3f relPlanetCenter, float planetRadius, Vector3f sunDir) {
        float dist = relPlanetCenter.length();
        if (dist <= 0.01f || planetRadius <= 0.01f) return 1.0f;
        if (dist <= planetRadius) return 0.08f;

        float cosSep = Mth.clamp(relPlanetCenter.dot(sunDir) / dist, -1.0f, 1.0f);
        if (cosSep <= 0.0f) return 1.0f;

        float sepAngle = (float) Math.acos(cosSep);
        float angRadius = (float) Math.asin(Mth.clamp(planetRadius / dist, 0.0f, 0.9999f));
        float sunHalfAngle = 0.055f;
        if (sepAngle >= angRadius + sunHalfAngle) {
            return 1.0f;
        }
        float t = smoothstep(Math.max(0.0, angRadius - 0.025), angRadius + sunHalfAngle, sepAngle);
        return 0.08f + 0.92f * t;
    }

    // ==================== AUD-01: 权威世界时钟与多客户端零漂移相位解算 ====================

    public static double ticksToCosmicSeconds(long authoritativeGameTime, float partialTick) {
        long wrappedTicks = Math.floorMod(authoritativeGameTime, COSMIC_CYCLE_TICKS);
        double exactTicks = wrappedTicks + Mth.clamp(partialTick, 0.0f, 1.0f);
        double sec = exactTicks * 0.05;
        return (sec >= COSMIC_CYCLE_SECONDS) ? (sec - COSMIC_CYCLE_SECONDS) : sec;
    }

    public static double authoritativeCosmicTimeSeconds(MinecraftServer server, float partialTick) {
        if (server == null) {
            return cosmicTimeSeconds();
        }
        ServerLevel overworld = server.overworld();
        long baseTicks = (overworld != null) ? overworld.getGameTime() : 0L;
        return ticksToCosmicSeconds(baseTicks, partialTick);
    }

    public static void updateClientClockAnchor(long serverOverworldTicks, long clientLevelGameTime, ResourceKey<Level> clientDimension) {
        clientAnchorOverworldTicks = serverOverworldTicks;
        clientAnchorLocalLevelTicks = clientLevelGameTime;
        clientAnchorDimension = clientDimension;
        lastContinuousClientCosmicSec = ticksToCosmicSeconds(serverOverworldTicks, 0.0f);
        lastContinuousClientNanos = net.minecraft.Util.getNanos();
        hasClientClockAnchor = true;
    }

    public static void resetClientClockAnchor() {
        hasClientClockAnchor = false;
        clientAnchorOverworldTicks = 0L;
        clientAnchorLocalLevelTicks = 0L;
        clientAnchorDimension = null;
    }

    public static double evaluateSyncedClientCosmicSeconds(
            long syncedOverworldBaseTicks,
            long syncedClientBaseTicks,
            long currentClientLevelTicks,
            float partialTick
    ) {
        long authoritativeTicks = syncedOverworldBaseTicks + (currentClientLevelTicks - syncedClientBaseTicks);
        return ticksToCosmicSeconds(authoritativeTicks, partialTick);
    }

    public static float cosmicTimeSeconds(Level level, float partialTick) {
        if (level instanceof ServerLevel sl) {
            return (float) authoritativeCosmicTimeSeconds(sl.getServer(), partialTick);
        }
        if (level != null) {
            long nowNanos = net.minecraft.Util.getNanos();
            if (hasClientClockAnchor) {
                if (level.dimension().equals(clientAnchorDimension)) {
                    double sec = evaluateSyncedClientCosmicSeconds(
                            clientAnchorOverworldTicks, clientAnchorLocalLevelTicks, level.getGameTime(), partialTick);
                    lastContinuousClientCosmicSec = sec;
                    lastContinuousClientNanos = nowNanos;
                    return (float) sec;
                } else {
                    double dt = Mth.clamp((nowNanos - lastContinuousClientNanos) * 1.0e-9, 0.0, 0.25);
                    double bridged = (lastContinuousClientCosmicSec + dt) % COSMIC_CYCLE_SECONDS;
                    lastContinuousClientCosmicSec = bridged;
                    lastContinuousClientNanos = nowNanos;
                    return (float) bridged;
                }
            }
            return (float) ticksToCosmicSeconds(level.getGameTime(), partialTick);
        }
        return cosmicTimeSeconds();
    }

    public static float cosmicTimeSeconds() {
        if (hasClientClockAnchor) {
            long nowNanos = net.minecraft.Util.getNanos();
            double dt = Mth.clamp((nowNanos - lastContinuousClientNanos) * 1.0e-9, 0.0, 0.25);
            return (float) ((lastContinuousClientCosmicSec + dt) % COSMIC_CYCLE_SECONDS);
        }
        return (float) (((net.minecraft.Util.getNanos() / 1_000_000L) % 86_400_000L) / 1000.0);
    }

    public static float planetSpinRadians(double cosmicTimeSeconds) {
        double twoPi = Math.PI * 2.0;
        double rad = (cosmicTimeSeconds * PLANET_SPIN_RAD_PER_SEC) % twoPi;
        return (float) (rad < 0.0 ? rad + twoPi : rad);
    }

    public static Vec3 bodyNormalToOrbitalWorldDir(Vec3 bodyNormal, float spinRad, float axialTiltDeg) {
        Vec3 n = bodyNormal.normalize();
        double cs = Math.cos(spinRad);
        double sn = Math.sin(spinRad);
        double spinX = n.x * cs - n.z * sn;
        double spinY = n.y;
        double spinZ = n.x * sn + n.z * cs;

        double tiltRad = Math.toRadians(axialTiltDeg);
        double ct = Math.cos(tiltRad);
        double st = Math.sin(tiltRad);
        double worldX = spinX * ct - spinY * st;
        double worldY = spinX * st + spinY * ct;
        double worldZ = spinZ;
        return new Vec3(worldX, worldY, worldZ).normalize();
    }

    public static Vec3 orbitalWorldDirToBodyNormal(Vec3 worldDir, float spinRad, float axialTiltDeg) {
        double len = worldDir.length();
        if (len < 1.0e-6) {
            return new Vec3(1.0, 0.0, 0.0);
        }
        double wx = worldDir.x / len;
        double wy = worldDir.y / len;
        double wz = worldDir.z / len;

        double tiltRad = Math.toRadians(axialTiltDeg);
        double ct = Math.cos(tiltRad);
        double st = Math.sin(tiltRad);
        double spinX = wx * ct + wy * st;
        double spinY = -wx * st + wy * ct;
        double spinZ = wz;

        double cs = Math.cos(spinRad);
        double sn = Math.sin(spinRad);
        double bodyX = spinX * cs + spinZ * sn;
        double bodyY = spinY;
        double bodyZ = -spinX * sn + spinZ * cs;
        return new Vec3(bodyX, bodyY, bodyZ).normalize();
    }

    public static Vector3f universalSunDirection() {
        return new Vector3f(UNIVERSAL_SUN_DIR);
    }
}
