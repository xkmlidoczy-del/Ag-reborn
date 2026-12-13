package cn.academy.port.arsenal.compat;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Reflection-only compatibility bridge to {@code acabiohum} (WorldPresenceManager, ApexArtsManager, HumNpc, RuneAnchor).
 * Zero compile-time dependency on sourceSets.hum; fails safe if acabiohum is absent.
 */
public final class BioHumArsenalBridge {
    public record RadarTarget(int entityId, String name, int tierRank, float healthFrac, float shieldFrac,
                              boolean windupActive, String castingId, double x, double y, double z) {}

    private static boolean initialized;
    private static Class<?> humNpcCls;
    private static Class<?> runeAnchorCls;
    private static Class<?> worldPresenceCls;
    private static Class<?> apexArtsCls;

    private static Field humCharacterIdField;
    private static Field humGuardUntilField;
    private static Field humLastHurtField;
    private static Method humBalanceStatsMethod;
    private static Method humCastingMethod;
    private static Method humTechniqueMethod;
    private static Method humCastWindupMethod;
    private static Method humInterruptMethod;
    private static Method humShieldMethod;
    private static Method humMaxShieldMethod;
    private static Method humSetShieldMethod;

    private static Method wpActiveEntriesMethod;
    private static Field apexByLevelField;
    private static Method apexNephthysPointMethod;
    private static Method apexNephthysProgressMethod;

    private BioHumArsenalBridge() {}

    private static synchronized void init() {
        if (initialized) return;
        initialized = true;
        try {
            humNpcCls = Class.forName("cn.academy.biohum.HumNpc");
            runeAnchorCls = Class.forName("cn.academy.biohum.RuneAnchor");
            worldPresenceCls = Class.forName("cn.academy.biohum.WorldPresenceManager");
            apexArtsCls = Class.forName("cn.academy.biohum.ApexArtsManager");

            humCharacterIdField = humNpcCls.getField("characterId");
            humGuardUntilField = humNpcCls.getField("guardUntil");
            humLastHurtField = humNpcCls.getField("lastHurtGameTime");
            humBalanceStatsMethod = humNpcCls.getMethod("balanceStats");
            humCastingMethod = humNpcCls.getMethod("casting");
            humTechniqueMethod = humNpcCls.getMethod("technique");
            humCastWindupMethod = humNpcCls.getMethod("castWindup");
            humInterruptMethod = humNpcCls.getMethod("interrupt");
            humShieldMethod = humNpcCls.getMethod("shield");
            humMaxShieldMethod = humNpcCls.getMethod("maxShield");
            humSetShieldMethod = humNpcCls.getMethod("setShield", float.class);

            wpActiveEntriesMethod = worldPresenceCls.getMethod("activeEntries", ServerLevel.class);
            apexByLevelField = apexArtsCls.getDeclaredField("BY_LEVEL");
            apexByLevelField.setAccessible(true);
            apexNephthysPointMethod = apexArtsCls.getMethod("nephthysTributaryPoint", Vec3.class, int.class, int.class, double.class);
            apexNephthysProgressMethod = apexArtsCls.getMethod("nephthysTributaryProgress", double.class);
        } catch (Throwable ignored) {
            // Optional cross-mod bridge: safe fallback when acabiohum is not loaded.
        }
    }

    public static boolean isHumNpc(Entity entity) {
        init();
        return entity != null && humNpcCls != null && humNpcCls.isInstance(entity);
    }

    public static boolean isRuneAnchor(Entity entity) {
        init();
        return entity != null && runeAnchorCls != null && runeAnchorCls.isInstance(entity);
    }

    public static int getTierRank(Entity entity) {
        init();
        if (entity != null && humNpcCls != null && humNpcCls.isInstance(entity)) {
            try {
                Object stats = humBalanceStatsMethod.invoke(entity);
                if (stats != null) {
                    Object tierEnum = stats.getClass().getMethod("tier").invoke(stats);
                    if (tierEnum != null) {
                        Field rankField = tierEnum.getClass().getField("rank");
                        return rankField.getInt(tierEnum);
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (entity instanceof LivingEntity living) {
            double ehp = living.getMaxHealth() + getHumMaxShield(living);
            if (ehp >= 1_000_000) return 7;
            if (ehp >= 400_000) return 6;
            if (ehp >= 85_000) return 5;
            if (ehp >= 18_000) return 4;
            if (ehp >= 2_800) return 3;
            if (ehp >= 700) return 2;
            if (ehp >= 140) return 1;
        }
        return 0;
    }

    public static float getHumShield(Entity entity) {
        init();
        if (entity != null && humNpcCls != null && humNpcCls.isInstance(entity)) {
            try {
                return (float) humShieldMethod.invoke(entity);
            } catch (Throwable ignored) {}
        }
        return 0.0f;
    }

    public static float getHumMaxShield(Entity entity) {
        init();
        if (entity != null && humNpcCls != null && humNpcCls.isInstance(entity)) {
            try {
                return (float) humMaxShieldMethod.invoke(entity);
            } catch (Throwable ignored) {}
        }
        return 0.0f;
    }

    public static void setHumShield(Entity entity, float val) {
        init();
        if (entity != null && humNpcCls != null && humNpcCls.isInstance(entity)) {
            try {
                humSetShieldMethod.invoke(entity, Math.max(0.0f, val));
            } catch (Throwable ignored) {}
        }
    }

    public static boolean isCastingOrGuarding(Entity entity) {
        init();
        if (entity != null && humNpcCls != null && humNpcCls.isInstance(entity)) {
            try {
                String cast = (String) humCastingMethod.invoke(entity);
                if (cast != null && !cast.isEmpty()) return true;
                long guard = humGuardUntilField.getLong(entity);
                return guard > entity.level().getGameTime();
            } catch (Throwable ignored) {}
        }
        return entity instanceof LivingEntity l && l.isUsingItem();
    }

    public static String getCastingSkill(Entity entity) {
        init();
        if (entity != null && humNpcCls != null && humNpcCls.isInstance(entity)) {
            try {
                String cast = (String) humCastingMethod.invoke(entity);
                if (cast != null && !cast.isEmpty()) return cast;
                String tech = (String) humTechniqueMethod.invoke(entity);
                int windup = (int) humCastWindupMethod.invoke(entity);
                if (tech != null && !tech.isEmpty() && windup > 0) return tech;
            } catch (Throwable ignored) {}
        }
        return "";
    }

    /** Interrupts enemy spell windup if enemy tier <= maxAllowedTier (used by AIM Jammer for T0-T4, Phase Cleaver for T0-T5). */
    public static boolean tryInterruptCast(Entity target, int maxAllowedTier) {
        init();
        int tier = getTierRank(target);
        if (tier > maxAllowedTier) return false;
        if (target != null && humNpcCls != null && humNpcCls.isInstance(target)) {
            try {
                return (boolean) humInterruptMethod.invoke(target);
            } catch (Throwable ignored) {}
        }
        if (target instanceof LivingEntity living && living.isUsingItem()) {
            living.stopUsingItem();
            return true;
        }
        return false;
    }

    /** Halves/delays shield regeneration inside AIM Jammer radius. */
    public static void suppressShieldRegen(Entity target, long gameTime) {
        init();
        if (target != null && humNpcCls != null && humNpcCls.isInstance(target)) {
            try {
                if ((gameTime % 20) == 0) {
                    humLastHurtField.setLong(target, gameTime - 40L);
                }
            } catch (Throwable ignored) {}
        }
    }

    /**
     * Kihara Counter Gauntlet ("引回概念"): bypasses Accelerator/vector guardUntil reflection window
     * and strips shield directly without triggering self-reflection!
     */
    public static boolean applyKiharaPullbackPierce(LivingEntity attacker, LivingEntity target, float damage) {
        init();
        if (target != null && humNpcCls != null && humNpcCls.isInstance(target)) {
            try {
                long savedGuard = humGuardUntilField.getLong(target);
                humGuardUntilField.setLong(target, 0L);
                float curShield = (float) humShieldMethod.invoke(target);
                if (curShield > 0.0f) {
                    float shBreak = Math.min(curShield, damage * 1.35f);
                    humSetShieldMethod.invoke(target, curShield - shBreak);
                    float rem = Math.max(0.0f, damage - shBreak);
                    if (rem > 0.0f) {
                        target.invulnerableTime = 0;
                        target.hurt(attacker.damageSources().playerAttack((Player) attacker), rem);
                    }
                    if (curShield - shBreak <= 0.01f) {
                        target.getPersistentData().putLong("BioHumShieldBrokenUntil", target.level().getGameTime() + 160L);
                    } else if (savedGuard > 0L) {
                        // Guard shattered briefly for 15 ticks on counter-punch
                        humGuardUntilField.setLong(target, Math.min(savedGuard, target.level().getGameTime() + 5L));
                    }
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        target.invulnerableTime = 0;
        return attacker instanceof Player p
                ? target.hurt(attacker.damageSources().playerAttack(p), damage)
                : target.hurt(attacker.damageSources().mobAttack(attacker), damage);
    }

    /**
     * Phase Anchor (18m) & Cathedral Choir (16m): counteracts T4-T7 WorldPresence gravity pull-down,
     * undead/ally slowness, and projectile drift/deceleration inside the protected dome.
     */
    public static int neutralizeWorldPresenceInDome(ServerLevel level, Vec3 center, double radius, double ratio) {
        init();
        int neutralized = 0;
        boolean hasHighPresence = false;
        if (wpActiveEntriesMethod != null) {
            try {
                List<?> entries = (List<?>) wpActiveEntriesMethod.invoke(null, level);
                hasHighPresence = entries != null && !entries.isEmpty();
            } catch (Throwable ignored) {}
        }
        AABB box = new AABB(center, center).inflate(radius);
        for (Player ally : level.getEntitiesOfClass(Player.class, box, Entity::isAlive)) {
            if (ally.position().distanceToSqr(center) > radius * radius) continue;
            ally.getPersistentData().putLong("ArsenalPresenceProtectedUntil", level.getGameTime() + 25L);
            if (hasHighPresence && !ally.onGround() && ally.getDeltaMovement().y < -0.18) {
                Vec3 v = ally.getDeltaMovement();
                ally.setDeltaMovement(v.x / 0.92, v.y + 0.11 * ratio, v.z / 0.92);
                ally.hurtMarked = true;
                neutralized++;
            }
            if (ally.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && ratio >= 0.75) {
                ally.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                neutralized++;
            }
        }
        for (Projectile proj : level.getEntitiesOfClass(Projectile.class, box, p -> p.isAlive() && !p.onGround())) {
            if (proj.getOwner() instanceof Player && proj.position().distanceToSqr(center) <= radius * radius) {
                proj.addTag("BioHumConceptual"); // Prevents CRC/WorldPresence projectile deceleration!
                neutralized++;
            }
        }
        return neutralized;
    }

    /**
     * Phase Spatial Cleaver (3.2m slash): severs destructible RuneAnchor ritual nodes (Coronzon Qliphoth / Stiyl runes)
     * AND cuts Nephthys's causal life-sharing tributaries inside ApexArtsManager!
     */
    @SuppressWarnings("unchecked")
    public static int severDomainNodesAlongSlash(ServerLevel level, LivingEntity attacker, Vec3 start, Vec3 end, double halfWidth) {
        init();
        int severed = 0;
        AABB sweep = new AABB(start, end).inflate(halfWidth + 1.5);
        // 1. Sever any RuneAnchor entities in the slash corridor
        for (Entity entity : level.getEntities(attacker, sweep, Entity::isAlive)) {
            if (isRuneAnchor(entity) || entity.getTags().stream().anyMatch(t -> t.startsWith("acabiohum.coronzon_node_"))) {
                if (distanceToSegmentSqr(entity.getBoundingBox().getCenter(), start, end) <= (halfWidth + 1.2) * (halfWidth + 1.2)) {
                    entity.discard();
                    severed++;
                }
            }
        }
        // 2. Sever Nephthys causal tributaries & outer CRC shells via reflection on ApexArtsManager.BY_LEVEL
        if (apexByLevelField != null) {
            try {
                Map<ServerLevel, Map<UUID, Object>> byLevel = (Map<ServerLevel, Map<UUID, Object>>) apexByLevelField.get(null);
                Map<UUID, Object> active = byLevel == null ? null : byLevel.get(level);
                if (active != null && !active.isEmpty()) {
                    long now = level.getGameTime();
                    for (Object phen : active.values()) {
                        Class<?> pCls = phen.getClass();
                        String kind = (String) pCls.getField("kind").get(phen);
                        int stateMask = pCls.getField("stateMask").getInt(phen);
                        if (stateMask == 0) continue;
                        if ("nephthys_tears".equals(kind) || "nephthys_styx".equals(kind)) {
                            Vec3 secondary = (Vec3) pCls.getField("secondary").get(phen);
                            int auxData = pCls.getField("auxData").getInt(phen);
                            long started = pCls.getField("started").getLong(phen);
                            float progress = (float) apexNephthysProgressMethod.invoke(null, (double) (now - started));
                            double checkProg = Math.max(0.35, progress);
                            for (int i = 0; i < 3; i++) {
                                if ((stateMask & (1 << i)) == 0) continue;
                                for (int s = 1; s <= 5; s++) {
                                    Vec3 pt = (Vec3) apexNephthysPointMethod.invoke(null, secondary, auxData, i, checkProg * s / 5.0);
                                    if (distanceToSegmentSqr(pt, start, end) <= (halfWidth + 1.8) * (halfWidth + 1.8)) {
                                        stateMask &= ~(1 << i);
                                        pCls.getField("stateMask").setInt(phen, stateMask);
                                        pCls.getField("dirty").setBoolean(phen, true);
                                        severed++;
                                        break;
                                    }
                                }
                            }
                        } else if ("crc_tomb".equals(kind)) {
                            Vec3 center = (Vec3) pCls.getField("primary").get(phen);
                            if (distanceToSegmentSqr(center, start, end) <= (halfWidth + 7.2) * (halfWidth + 7.2)) {
                                int highestBit = 31 - Integer.numberOfLeadingZeros(stateMask);
                                pCls.getField("stateMask").setInt(phen, stateMask & ~(1 << highestBit));
                                pCls.getField("dirty").setBoolean(phen, true);
                                severed++;
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        return severed;
    }

    public static List<RadarTarget> collectRadarTargets(Level level, Player viewer, double radius) {
        init();
        List<RadarTarget> out = new ArrayList<>();
        AABB area = viewer.getBoundingBox().inflate(radius);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, area, l -> l != viewer && l.isAlive())) {
            int tier = getTierRank(e);
            boolean hostile = e instanceof net.minecraft.world.entity.monster.Enemy || tier >= 2;
            if (!hostile) continue;
            float hpFrac = Math.clamp(e.getHealth() / Math.max(1.0f, e.getMaxHealth()), 0.0f, 1.0f);
            float maxSh = getHumMaxShield(e);
            float shFrac = maxSh > 0.0f ? Math.clamp(getHumShield(e) / maxSh, 0.0f, 1.0f) : 0.0f;
            String castId = getCastingSkill(e);
            out.add(new RadarTarget(
                    e.getId(),
                    e.getName().getString(),
                    tier,
                    hpFrac,
                    shFrac,
                    !castId.isEmpty(),
                    castId,
                    e.getX(),
                    e.getY() + e.getBbHeight() * 0.65,
                    e.getZ()
            ));
            if (out.size() >= 12) break;
        }
        out.sort((a, b) -> Integer.compare(b.tierRank(), a.tierRank()));
        return out;
    }

    private static double distanceToSegmentSqr(Vec3 p, Vec3 a, Vec3 b) {
        Vec3 ab = b.subtract(a);
        double len2 = ab.lengthSqr();
        if (len2 < 1.0e-6) return p.distanceToSqr(a);
        double t = Math.clamp(p.subtract(a).dot(ab) / len2, 0.0, 1.0);
        return p.distanceToSqr(a.add(ab.scale(t)));
    }
}
