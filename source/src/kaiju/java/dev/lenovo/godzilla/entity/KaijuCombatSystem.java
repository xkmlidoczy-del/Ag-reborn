package dev.lenovo.godzilla.entity;

import dev.lenovo.godzilla.GodzillaMod;
import dev.lenovo.godzilla.academy.KaijuAcademyBridge;
import dev.lenovo.godzilla.effect.KaijuEffects;
import dev.lenovo.godzilla.effect.KaijuMobEffect;
import dev.lenovo.godzilla.sound.KaijuSounds;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Unified v9.9 Kaiju Combat Ecology, Faction AI, 16-Species Habitat Self-Buffs, Charge Overloads & Elemental Counter Engine:
 * 1. Four canon ecological factions (GUARDIAN, APEX_EARTH, INVADER, DESTROYER) with proactive Kaiju-vs-Kaiju warfare.
 * 2. Real server-side habitat self-buffs, transient AttributeModifiers, regen, and Phase-2 (<50% HP) Apex Awakening for all 16 Titans.
 * 3. Dynamic ATTACK_DAMAGE ratio scaling on all active skills + single-hit 12% max-HP damage cap.
 * 4. Authentic cross-kaiju status counters (EMP beam lock, micro-oxygen armor shred, thermal frost shock, crystal shield & drill counter, Mothra Burning Gift).
 */
public final class KaijuCombatSystem {

    public static final String TAG_EMP_LOCK_UNTIL = "godzilla_emp_lock_until";
    public static final String TAG_CRYSTAL_DR = "godzilla_crystal_dr";
    public static final String TAG_HABITAT_DESC = "godzilla_habitat_desc";

    private static final ResourceLocation UUID_HABITAT_ARMOR = ResourceLocation.fromNamespaceAndPath(GodzillaMod.MOD_ID, "kaiju_habitat_armor");
    private static final ResourceLocation UUID_HABITAT_ATTACK = ResourceLocation.fromNamespaceAndPath(GodzillaMod.MOD_ID, "kaiju_habitat_attack");
    private static final ResourceLocation UUID_HABITAT_SPEED = ResourceLocation.fromNamespaceAndPath(GodzillaMod.MOD_ID, "kaiju_habitat_speed");
    private static final ResourceLocation UUID_HABITAT_KB = ResourceLocation.fromNamespaceAndPath(GodzillaMod.MOD_ID, "kaiju_habitat_knockback_resistance");
    private static final ResourceLocation UUID_BERSERK_ATTACK = ResourceLocation.fromNamespaceAndPath(GodzillaMod.MOD_ID, "kiryu_bone_berserk_attack");
    private static final ResourceLocation UUID_BERSERK_SPEED = ResourceLocation.fromNamespaceAndPath(GodzillaMod.MOD_ID, "kiryu_bone_berserk_speed");
    private static final ResourceLocation UUID_MOTHRA_GIFT_ATK = ResourceLocation.fromNamespaceAndPath(GodzillaMod.MOD_ID, "mothra_burning_gift_attack");

    private static final ThreadLocal<Boolean> IN_RETALIATION = ThreadLocal.withInitial(() -> Boolean.FALSE);

    public enum Faction {
        GUARDIAN("地球守护派"),
        APEX_EARTH("地球平衡霸主派"),
        INVADER("外星与地底侵略派"),
        DESTROYER("生态末日毁灭派");

        private final String cnName;

        Faction(String cnName) {
            this.cnName = cnName;
        }

        public String cnName() {
            return this.cnName;
        }
    }

    public static boolean isKaiju(Entity entity) {
        return entity instanceof GodzillaEntity || entity instanceof KaijuEntity;
    }

    public static boolean isUltramanKaiju(Entity entity) {
        if (entity == null) return false;
        ResourceLocation key = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        return key != null && "aca_ultraman".equals(key.getNamespace());
    }

    public static String speciesOf(Entity entity) {
        if (entity instanceof GodzillaEntity) {
            return "godzilla";
        }
        if (entity instanceof KaijuEntity kj && kj.definition() != null) {
            return kj.definition().id();
        }
        return null;
    }

    public static String activeActionOf(Entity entity) {
        if (entity instanceof GodzillaEntity gz) {
            return gz.activeVfxAction();
        }
        if (entity instanceof KaijuEntity kj) {
            return kj.activeVfxAction();
        }
        return "";
    }

    public static boolean isThunderingNow(Level level) {
        return level.isThundering() || level.getLevelData().isThundering();
    }

    public static boolean isRainingNow(Level level) {
        return level.isRaining() || level.getLevelData().isRaining();
    }

    public static boolean isNightNow(Level level) {
        long tod = Math.floorMod(level.getDayTime(), 24000L);
        return (tod >= 12542L && tod <= 23458L) || (!level.isDay() && !isRainingNow(level));
    }

    public static Faction factionOf(String species) {
        if (species == null) {
            return Faction.APEX_EARTH;
        }
        return switch (species) {
            case "mothra", "kiryu", "kong", "anguirus" -> Faction.GUARDIAN;
            case "godzilla", "rodan", "biollante", "shimo" -> Faction.APEX_EARTH;
            case "king_ghidorah", "gigan", "spacegodzilla", "megalon" -> Faction.INVADER;
            case "destoroyah", "hedorah", "muto", "battra" -> Faction.DESTROYER;
            default -> Faction.APEX_EARTH;
        };
    }

    public static double baseSpeciesAttack(String species) {
        if ("godzilla".equals(species)) {
            return KaijuAcademyBridge.meleeAttack(GodzillaEntity.BASE_ATTACK, GodzillaEntity.ACA_LEVEL);
        }
        KaijuDefinition def = KaijuDefinition.byId(species);
        return def != null ? Math.max(1.0D, def.effectiveAttack()) : KaijuAcademyBridge.meleeAttack(25.0D, 3.85D);
    }

    /** True if two entities are ecological allies and should not proactively attack or cleave each other in AOE. */
    public static boolean areAllied(LivingEntity a, LivingEntity b) {
        if (a == null || b == null) return false;
        if (a == b) return true;
        // Explicit active target lock overrides alliance (supports /godzilla kaiju duel & retaliations)
        if ((a instanceof Mob ma && ma.getTarget() == b) || (b instanceof Mob mb && mb.getTarget() == a)) {
            return false;
        }
        String spA = speciesOf(a);
        String spB = speciesOf(b);

        if (spA != null && spB == null) {
            return isKaijuFriendlyToNonKaiju(a, spA, b);
        }
        if (spA == null && spB != null) {
            return isKaijuFriendlyToNonKaiju(b, spB, a);
        }
        if (spA == null) {
            return a.isAlliedTo(b);
        }

        if (spA.equals(spB)) {
            return true;
        }
        if (("mothra".equals(spA) && "battra".equals(spB)) || ("battra".equals(spA) && "mothra".equals(spB))) {
            return true;
        }
        Faction fA = factionOf(spA);
        Faction fB = factionOf(spB);
        if (fA == Faction.INVADER && fB == Faction.INVADER) {
            return true;
        }
        if (fA == Faction.GUARDIAN && fB == Faction.GUARDIAN) {
            return true;
        }
        if ((fA == Faction.GUARDIAN || fA == Faction.APEX_EARTH)
                && (fB == Faction.GUARDIAN || fB == Faction.APEX_EARTH)) {
            // Unite Earth Guardians & Apex Titans whenever a common Invader or Destroyer enemy is within 76m!
            if (hasCommonEnemyNearby(a, 76.0D) || hasCommonEnemyNearby(b, 76.0D)) {
                return true;
            }
            // Canon symbiotic & comrade bonds remain peaceful even without nearby Invaders:
            // Mothra <-> Godzilla, Anguirus <-> Godzilla, and Mothra <-> all Guardians
            if (("mothra".equals(spA) && "godzilla".equals(spB)) || ("godzilla".equals(spA) && "mothra".equals(spB))) {
                return true;
            }
            if (("anguirus".equals(spA) && "godzilla".equals(spB)) || ("godzilla".equals(spA) && "anguirus".equals(spB))) {
                return true;
            }
            if ("mothra".equals(spA) || "mothra".equals(spB)) {
                return true;
            }
            // All other cross-species Alpha/Guardian matchups (e.g. Godzilla vs Kong/Kiryu/Shimo/Biollante/Rodan,
            // Kong vs Shimo/Rodan/Biollante) engage in canon Alpha Territory Duels within 58m surface gap!
            if (KaijuHeavyLocomotion.horizontalSurfaceGap(a, b) <= 58.0D) {
                return false;
            }
            return true;
        }
        return false;
    }

    private static boolean isKaijuFriendlyToNonKaiju(LivingEntity kaiju, String species, LivingEntity other) {
        if (other instanceof Player p && !KaijuAcademyBridge.canHarmPlayer(kaiju, p)) {
            return true;
        }
        if ("mothra".equals(species)) {
            return other instanceof Player || other instanceof Animal
                    || other instanceof AbstractVillager
                    || (other instanceof IronGolem && !other.getTags().contains("acabiohum_domain_core"));
        }
        if (factionOf(species) == Faction.GUARDIAN && other instanceof Player) {
            return true;
        }
        return false;
    }

    public static boolean hasAnyOtherKaijuNearby(LivingEntity center, double radius) {
        AABB box = center.getBoundingBox().inflate(radius, 40.0D, radius);
        return !center.level().getEntitiesOfClass(Mob.class, box,
                m -> m != center && m.isAlive() && !m.isNoAi() && (isKaiju(m) || isUltramanKaiju(m))).isEmpty();
    }

    private static boolean hasCommonEnemyNearby(LivingEntity center, double radius) {
        AABB box = center.getBoundingBox().inflate(radius, 36.0D, radius);
        for (Mob m : center.level().getEntitiesOfClass(Mob.class, box, LivingEntity::isAlive)) {
            String sp = speciesOf(m);
            if (sp != null) {
                Faction f = factionOf(sp);
                if (f == Faction.INVADER || f == Faction.DESTROYER) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean shouldTargetKaiju(Mob self, String selfSpecies, LivingEntity candidate) {
        if (candidate == null || candidate == self || !candidate.isAlive()) {
            return false;
        }
        if (isUltramanKaiju(candidate)) {
            return true; // Cross-mod rivalry: Godzilla Titans vs ACA Ultraman Kaiju
        }
        if (!isKaiju(candidate)) {
            return false;
        }
        // Skip explicit preview mannequins unless self or candidate is explicitly dueling
        if (candidate.getTags().contains("godzilla_preview_mannequin") && self.getTarget() != candidate) {
            return false;
        }
        String candSp = speciesOf(candidate);
        if (candSp == null || candSp.equals(selfSpecies)) {
            return false;
        }
        if ("battra".equals(selfSpecies)) {
            // Battra hunts Invaders, Destroyers, and Godzilla, but never harms Mothra
            if ("mothra".equals(candSp)) return false;
            Faction cf = factionOf(candSp);
            return cf == Faction.INVADER || cf == Faction.DESTROYER || "godzilla".equals(candSp);
        }
        if ("destoroyah".equals(selfSpecies) || "hedorah".equals(selfSpecies)) {
            return true; // Indiscriminate apocalyptic destroyers
        }
        if ("muto".equals(selfSpecies)) {
            return true; // Priority goal locks Godzilla first, then any rival Titan
        }
        return !areAllied(self, candidate);
    }

    public static boolean shouldTargetPlayer(Mob self, String selfSpecies, Player player) {
        if (player == null || !player.isAlive() || player.isCreative() || player.isSpectator()) {
            return false;
        }
        if (!KaijuAcademyBridge.canHarmPlayer(self, player)) {
            return false;
        }
        Faction f = factionOf(selfSpecies);
        if (f == Faction.GUARDIAN) {
            return false; // Guardians never proactively hunt players
        }
        LivingEntity curTarget = self.getTarget();
        if (curTarget != null && curTarget.isAlive() && isKaiju(curTarget)) {
            return false; // Prioritize active Titan clash over players
        }
        if (f == Faction.APEX_EARTH) {
            // Apex Earth Titans aggro survival players intruding within 40m surface gap when no hostile Kaiju is nearby
            return !hasCommonEnemyNearby(self, 72.0D)
                    && KaijuHeavyLocomotion.horizontalSurfaceGap(self, player) <= 40.0D;
        }
        return true;
    }

    /** Registers faction-aware retaliation, decisive surface-gap Kaiju-vs-Kaiju duel targeting, and player territory rules. */
    public static void registerFactionTargets(PathfinderMob mob, String species) {
        mob.targetSelector.addGoal(1, new KaijuRetaliateGoal(mob, species));
        if ("muto".equals(species)) {
            mob.targetSelector.addGoal(2, new KaijuDecisiveTargetGoal<>(
                    mob, GodzillaEntity.class, 4, false,
                    t -> shouldTargetKaiju(mob, species, t)));
        }
        mob.targetSelector.addGoal(2, new KaijuDecisiveTargetGoal<>(
                mob, Mob.class, 5, false,
                t -> shouldTargetKaiju(mob, species, t)));
        if (factionOf(species) != Faction.GUARDIAN) {
            mob.targetSelector.addGoal(3, new KaijuDecisiveTargetGoal<>(
                    mob, Player.class, 8, true,
                    t -> t instanceof Player p && shouldTargetPlayer(mob, species, p)));
        }
    }

    /**
     * Decisive Giant-Scale Target Acquisition Goal:
     * - Measures true AABB surface-to-surface gap (never failing on 14-16m wide Titan center offsets).
     * - Ignores tree-leaf / hill raycast occlusion for Titan-vs-Titan seismic & visual lock, and grants 32m seismic sense vs players.
     * - Holds sticky lock for at least 160 ticks and up to 1.45x followRange so Titans never drop/flicker targets mid-pursuit.
     */
    private static final class KaijuDecisiveTargetGoal<T extends LivingEntity> extends net.minecraft.world.entity.ai.goal.Goal {
        private final Mob mob;
        private final Class<T> targetClass;
        private final int scanInterval;
        private final boolean checkPlayerSight;
        private final Predicate<LivingEntity> predicate;
        private LivingEntity pendingTarget;
        private int lockHoldTicks;
        private int cooldown;

        private KaijuDecisiveTargetGoal(Mob mob, Class<T> targetClass, int scanInterval,
                                        boolean checkPlayerSight, Predicate<LivingEntity> predicate) {
            this.mob = mob;
            this.targetClass = targetClass;
            this.scanInterval = Math.max(1, scanInterval);
            this.checkPlayerSight = checkPlayerSight;
            this.predicate = predicate;
            this.setFlags(java.util.EnumSet.of(Flag.TARGET));
        }

        private double followRange() {
            return Math.max(40.0D, this.mob.getAttributeValue(Attributes.FOLLOW_RANGE));
        }

        @Override
        public boolean canUse() {
            if (this.mob.isNoAi()) {
                return false;
            }
            if (this.cooldown > 0) {
                this.cooldown--;
                return false;
            }
            this.cooldown = this.scanInterval;
            double range = followRange();
            AABB searchBox = this.mob.getBoundingBox().inflate(range + 8.0D, 44.0D, range + 8.0D);
            List<T> list = this.mob.level().getEntitiesOfClass(this.targetClass, searchBox, e -> {
                if (e == null || e == this.mob || !e.isAlive() || !this.predicate.test(e)) {
                    return false;
                }
                double gap = KaijuHeavyLocomotion.horizontalSurfaceGap(this.mob, e);
                if (gap > range) {
                    return false;
                }
                if (this.checkPlayerSight && gap > 30.0D && !this.mob.getSensing().hasLineOfSight(e)) {
                    return false;
                }
                return true;
            });
            if (list.isEmpty()) {
                return false;
            }
            LivingEntity best = null;
            double bestGap = Double.MAX_VALUE;
            for (T cand : list) {
                double g = KaijuHeavyLocomotion.horizontalSurfaceGap(this.mob, cand);
                if (g < bestGap) {
                    bestGap = g;
                    best = cand;
                }
            }
            this.pendingTarget = best;
            return this.pendingTarget != null;
        }

        @Override
        public boolean canContinueToUse() {
            LivingEntity cur = this.mob.getTarget();
            if (cur == null) {
                cur = this.pendingTarget;
            }
            if (cur == null || !cur.isAlive() || this.mob.isNoAi()) {
                return false;
            }
            if (cur instanceof Player p && (p.isCreative() || p.isSpectator())) {
                return false;
            }
            if (this.lockHoldTicks > 0) {
                this.lockHoldTicks--;
            }
            double maxKeepGap = followRange() * 1.45D;
            double gap = KaijuHeavyLocomotion.horizontalSurfaceGap(this.mob, cur);
            if (gap > maxKeepGap && this.lockHoldTicks <= 0) {
                return false;
            }
            this.mob.setTarget(cur);
            return true;
        }

        @Override
        public void start() {
            this.mob.setTarget(this.pendingTarget);
            this.lockHoldTicks = 160;
            super.start();
        }

        @Override
        public void stop() {
            this.pendingTarget = null;
            this.mob.setTarget(null);
        }
    }

    private static final class KaijuRetaliateGoal extends HurtByTargetGoal {
        private final String species;

        private KaijuRetaliateGoal(PathfinderMob mob, String species) {
            super(mob);
            this.species = species;
        }

        @Override
        public boolean canUse() {
            LivingEntity attacker = this.mob.getLastHurtByMob();
            if (attacker == null) return false;
            if ("mothra".equals(species) && attacker instanceof Player) {
                return false; // Mothra never retaliates against players
            }
            if (isKaiju(attacker) && areAllied(this.mob, attacker)) {
                return false; // Ignore accidental splash from allied Titans
            }
            return super.canUse();
        }
    }

    /** Grants active charge state on completing Godzilla `charge` or Kong `signature`. */
    public static void triggerSelfChargeState(LivingEntity caster, String species, String action) {
        if (caster.level().isClientSide) return;
        if ("godzilla".equals(species) && "charge".equals(action)) {
            caster.addEffect(new MobEffectInstance(KaijuEffects.NUCLEAR_OVERLOAD, 240, 0, false, true));
        } else if ("kong".equals(species) && "signature".equals(action)) {
            caster.addEffect(new MobEffectInstance(KaijuEffects.NUCLEAR_OVERLOAD, 300, 0, false, true));
        }
    }

    public static boolean isRangedSkillLocked(LivingEntity mob) {
        long until = mob.getPersistentData().getLong(TAG_EMP_LOCK_UNTIL);
        return until > mob.level().getGameTime();
    }

    public static void applyEmpSkillLock(LivingEntity victim, int lockTicks) {
        String sp = speciesOf(victim);
        if ("godzilla".equals(sp) || "kiryu".equals(sp) || "gigan".equals(sp)) {
            long targetTime = victim.level().getGameTime() + lockTicks;
            long prev = victim.getPersistentData().getLong(TAG_EMP_LOCK_UNTIL);
            if (targetTime > prev) {
                victim.getPersistentData().putLong(TAG_EMP_LOCK_UNTIL, targetTime);
            }
        }
    }

    /** Computes dynamic per-tick skill cooldown decrement (Phase-2 awakening, Kiryu cryo-cooling, Battra prism frenzy). */
    public static int decrementSkillCooldown(Mob mob, String species, int currentCd) {
        if (currentCd <= 0) return 0;
        if (isRangedSkillLocked(mob)) {
            return Math.max(currentCd, (int) (mob.getPersistentData().getLong(TAG_EMP_LOCK_UNTIL) - mob.level().getGameTime()));
        }
        int step = 1;
        if ("battra".equals(species) && mob.getHealth() <= mob.getMaxHealth() * 0.40F) {
            step += 1; // Halved prism cooldown below 40% HP
        }
        if ("kiryu".equals(species) && mob.hasEffect(KaijuEffects.HABITAT_RESONANCE) && mob.tickCount % 4 == 0) {
            step += 1; // +25% faster cryo-heat dissipation on ice/cold
        }
        if (mob.hasEffect(KaijuEffects.APEX_AWAKENING) && mob.tickCount % 5 == 0) {
            step += 1; // +20% faster cooldowns during Phase-2 Apex Awakening
        }
        return Math.max(0, currentCd - step);
    }

    /** Runs every server tick on Godzilla and all 15 Kaiju: updates Phase-2 Awakening & 20-tick Habitat Self-Buffs. */
    public static void tickSpeciesPassivesAndHabitat(Mob mob, String species) {
        if (!(mob.level() instanceof ServerLevel level) || !mob.isAlive() || species == null) {
            return;
        }
        // SpaceGodzilla passive projectile deflection inside crystal field
        if ("spacegodzilla".equals(species) && mob.tickCount % 4 == 0
                && mob.getPersistentData().getFloat(TAG_CRYSTAL_DR) > 0.05F) {
            AABB shieldBox = mob.getBoundingBox().inflate(4.5D);
            for (Projectile proj : level.getEntitiesOfClass(Projectile.class, shieldBox, Entity::isAlive)) {
                if (proj.getOwner() != mob) {
                    Vec3 v = proj.getDeltaMovement();
                    proj.setDeltaMovement(-v.x * 0.85D, Math.abs(v.y) * 0.5D + 0.2D, -v.z * 0.85D);
                    proj.hurtMarked = true;
                }
            }
        }

        if (mob.tickCount % 20 != 0) {
            return;
        }

        // 1. Universal Phase-2 (<50% HP) Apex Awakening + Kiryu (<35% HP) Showa Bone Berserk
        float hpRatio = mob.getHealth() / Math.max(1.0F, mob.getMaxHealth());
        if ("kiryu".equals(species) && hpRatio <= 0.35F) {
            mob.addEffect(new MobEffectInstance(KaijuEffects.APEX_AWAKENING, 50, 1, true, true));
            setTransientModifier(mob, Attributes.ATTACK_DAMAGE, UUID_BERSERK_ATTACK, "kiryu_bone_berserk_atk",
                    0.30D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            setTransientModifier(mob, Attributes.MOVEMENT_SPEED, UUID_BERSERK_SPEED, "kiryu_bone_berserk_spd",
                    0.20D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        } else {
            removeModifier(mob, Attributes.ATTACK_DAMAGE, UUID_BERSERK_ATTACK);
            removeModifier(mob, Attributes.MOVEMENT_SPEED, UUID_BERSERK_SPEED);
            if (hpRatio <= 0.50F) {
                mob.addEffect(new MobEffectInstance(KaijuEffects.APEX_AWAKENING, 50, 0, true, true));
            }
        }

        // Kiryu mechanical immunities & Hedorah sludge immunities
        if ("kiryu".equals(species)) {
            mob.removeEffect(MobEffects.POISON);
            mob.removeEffect(KaijuEffects.SPORE_INTERFERENCE);
        } else if ("hedorah".equals(species)) {
            mob.removeEffect(MobEffects.POISON);
            mob.removeEffect(MobEffects.WITHER);
        }

        // 2. Per-Species Canon Environmental Habitat Self-Buff Evaluation
        BlockPos underPos = mob.blockPosition().below();
        BlockState under = level.isLoaded(underPos) ? level.getBlockState(underPos) : Blocks.AIR.defaultBlockState();
        BlockState feet = level.isLoaded(mob.blockPosition()) ? level.getBlockState(mob.blockPosition()) : Blocks.AIR.defaultBlockState();
        boolean thundering = isThunderingNow(level);
        boolean raining = isRainingNow(level);
        boolean night = isNightNow(level);

        double armorBonus = 0.0D;
        double atkPctBonus = 0.0D;
        double spdPctBonus = 0.0D;
        double kbBonus = 0.0D;
        float healPerSec = 0.0F;
        String activeHabitatDesc = "";

        switch (species) {
            case "godzilla" -> {
                boolean aquaticOrRad = mob.isInWaterRainOrBubble()
                        || (raining && level.canSeeSky(mob.blockPosition().above()))
                        || under.is(Blocks.PODZOL) || under.is(Blocks.MYCELIUM)
                        || under.is(Blocks.BASALT) || under.is(Blocks.SOUL_SOIL);
                if (aquaticOrRad) {
                    healPerSec = 3.0F;
                    armorBonus = 4.0D;
                    activeHabitatDesc = "水体/辐射场核再生 (+3.0HP/s, +4护甲)";
                }
            }
            case "kong" -> {
                boolean jungleOrHighland = under.is(Blocks.GRASS_BLOCK) || under.is(Blocks.MOSS_BLOCK)
                        || under.is(Blocks.PODZOL) || under.is(Blocks.DIRT) || under.is(BlockTags.LOGS)
                        || under.is(BlockTags.LEAVES) || mob.getY() >= 70.0D;
                if (jungleOrHighland) {
                    spdPctBonus = 0.15D;
                    atkPctBonus = 0.12D;
                    activeHabitatDesc = "丛林山地主场 (+15%移速, +12%近战攻击)";
                }
            }
            case "destoroyah" -> {
                boolean darkOrMicroOx = night || under.is(Blocks.BLACKSTONE)
                        || under.is(Blocks.CRYING_OBSIDIAN) || under.is(Blocks.OBSIDIAN);
                if (darkOrMicroOx) {
                    atkPctBonus = 0.20D;
                    activeHabitatDesc = "黑曜微氧/暗夜增幅 (+20%攻击)";
                }
            }
            case "gigan" -> {
                boolean hasInvaderAlly = !level.getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(40.0D),
                        m -> m != mob && m.isAlive() && factionOf(speciesOf(m)) == Faction.INVADER).isEmpty();
                if (thundering || hasInvaderAlly) {
                    atkPctBonus = 0.18D;
                    spdPctBonus = 0.18D;
                    activeHabitatDesc = "侵略协同/雷暴超频 (+18%攻击, +18%移速)";
                }
            }
            case "kiryu" -> {
                boolean cryoSurface = isIceOrSnow(under) || isIceOrSnow(feet)
                        || level.getBiome(mob.blockPosition()).value().coldEnoughToSnow(mob.blockPosition());
                if (cryoSurface) {
                    armorBonus = 3.0D;
                    activeHabitatDesc = "极寒超导散热 (+25%技能冷却加速, +3护甲)";
                }
            }
            case "king_ghidorah" -> {
                if (thundering) {
                    healPerSec = 4.0F;
                    atkPctBonus = 0.15D;
                    activeHabitatDesc = "引力雷暴领域 (+4.0HP/s引雷回血, +25%雷击伤害)";
                    // Suppress nearby hostile flyers' lift
                    for (Mob enemy : level.getEntitiesOfClass(Mob.class, mob.getBoundingBox().inflate(24.0D, 16.0D, 24.0D),
                            m -> m != mob && m.isAlive() && isKaiju(m) && !areAllied(mob, m))) {
                        if (!enemy.onGround()) {
                            Vec3 ev = enemy.getDeltaMovement();
                            enemy.setDeltaMovement(ev.x, ev.y - 0.12D, ev.z);
                        }
                    }
                }
            }
            case "shimo" -> {
                if (isIceOrSnow(under) || isIceOrSnow(feet)) {
                    armorBonus = 6.0D;
                    healPerSec = 3.0F;
                    activeHabitatDesc = "冰河霜域主场 (+6护甲, +3.0HP/s回血)";
                }
            }
            case "spacegodzilla" -> {
                int crystals = countNearbyAmethystPillars(level, mob.blockPosition(), 20);
                float dr = Mth.clamp(crystals * 0.06F, 0.0F, 0.30F);
                mob.getPersistentData().putFloat(TAG_CRYSTAL_DR, dr);
                if (crystals > 0) {
                    healPerSec = Math.min(4.5F, crystals * 0.9F);
                    atkPctBonus = Math.min(0.20D, crystals * 0.04D);
                    activeHabitatDesc = String.format("宇宙紫水晶要塞 (%d座晶塔, -%.0f%%减伤, +%.1fHP/s)",
                            crystals, dr * 100.0F, healPerSec);
                }
            }
            case "biollante" -> {
                boolean lushOrWet = mob.isInWaterRainOrBubble()
                        || (raining && level.canSeeSky(mob.blockPosition().above()))
                        || under.is(Blocks.MOSS_BLOCK) || under.is(Blocks.MUD) || under.is(Blocks.GRASS_BLOCK);
                if (lushOrWet) {
                    healPerSec = 4.5F;
                    activeHabitatDesc = "植兽水泽光合再生 (+4.5HP/s高额自愈)";
                }
            }
            case "rodan" -> {
                boolean chilled = mob.hasEffect(KaijuEffects.ABSOLUTE_FROSTBITE);
                boolean volcanic = !chilled && (mob.isInLava() || mob.isOnFire() || hasNearbyThermalBlocks(level, mob.blockPosition(), 14));
                if (volcanic) {
                    healPerSec = 3.5F;
                    spdPctBonus = 0.15D;
                    activeHabitatDesc = "火山熔岩热流 (+3.5HP/s回血, +15%移速, +25%音爆火伤)";
                }
            }
            case "mothra" -> {
                if (!raining && level.canSeeSky(mob.blockPosition().above())) {
                    healPerSec = 3.0F;
                    spdPctBonus = 0.12D;
                    activeHabitatDesc = "晴空圣鳞辉光 (+3.0HP/s自愈, 15%闪避减伤)";
                }
            }
            case "battra" -> {
                if (thundering || night) {
                    atkPctBonus = 0.22D;
                    activeHabitatDesc = "暗夜雷暴棱镜充盈 (+22%全技能伤害)";
                }
            }
            case "megalon" -> {
                boolean geothermal = under.is(Blocks.MAGMA_BLOCK) || under.is(Blocks.BASALT)
                        || under.is(Blocks.STONE) || under.is(Blocks.DEEPSLATE)
                        || under.is(Blocks.TUFF) || under.is(Blocks.ANDESITE);
                if (geothermal) {
                    armorBonus = 5.0D;
                    healPerSec = 2.5F;
                    activeHabitatDesc = "地底岩石地热共鸣 (+5护甲, +2.5HP/s)";
                }
            }
            case "muto" -> {
                boolean nearRadiation = night || !level.getEntitiesOfClass(LivingEntity.class,
                        mob.getBoundingBox().inflate(32.0D),
                        e -> e != mob && e.isAlive() && ("godzilla".equals(speciesOf(e))
                                || e.hasEffect(KaijuEffects.RADIATION_SICKNESS))).isEmpty();
                if (nearRadiation) {
                    healPerSec = 3.0F;
                    atkPctBonus = 0.15D;
                    activeHabitatDesc = "核辐射寄生汲取 (+3.0HP/s回血, +15%攻击)";
                }
            }
            case "hedorah" -> {
                boolean toxicSludge = under.is(Blocks.MUD) || under.is(Blocks.SOUL_SOIL)
                        || under.is(Blocks.COARSE_DIRT) || feet.is(Blocks.MUD);
                if (toxicSludge) {
                    healPerSec = 3.5F;
                    armorBonus = 3.0D;
                    activeHabitatDesc = "公害毒沼滋养 (+3.5HP/s回血, 35%物理钝击减免)";
                }
            }
            case "anguirus" -> {
                boolean rockyGround = under.is(Blocks.STONE) || under.is(Blocks.COBBLESTONE)
                        || under.is(Blocks.COARSE_DIRT) || under.is(Blocks.ANDESITE) || under.is(Blocks.TUFF);
                if (rockyGround) {
                    armorBonus = 5.0D;
                    kbBonus = 0.15D;
                    activeHabitatDesc = "坚岩重甲扎根 (+5护甲, 100%抗击退, 30%棘甲反伤)";
                }
            }
            default -> {}
        }

        if (!"spacegodzilla".equals(species)) {
            mob.getPersistentData().putFloat(TAG_CRYSTAL_DR, 0.0F);
        }
        mob.getPersistentData().putString(TAG_HABITAT_DESC, activeHabitatDesc);

        if (!activeHabitatDesc.isEmpty()) {
            mob.addEffect(new MobEffectInstance(KaijuEffects.HABITAT_RESONANCE, 45, 0, true, true));
            if (healPerSec > 0.0F && mob.getHealth() < mob.getMaxHealth()) {
                mob.heal(healPerSec);
            }
        }
        syncOptionalModifier(mob, Attributes.ARMOR, UUID_HABITAT_ARMOR, "kaiju_habitat_armor",
                armorBonus, AttributeModifier.Operation.ADD_VALUE);
        syncOptionalModifier(mob, Attributes.ATTACK_DAMAGE, UUID_HABITAT_ATTACK, "kaiju_habitat_atk",
                atkPctBonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        syncOptionalModifier(mob, Attributes.MOVEMENT_SPEED, UUID_HABITAT_SPEED, "kaiju_habitat_spd",
                spdPctBonus, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        syncOptionalModifier(mob, Attributes.KNOCKBACK_RESISTANCE, UUID_HABITAT_KB, "kaiju_habitat_kb",
                kbBonus, AttributeModifier.Operation.ADD_VALUE);
    }

    private static boolean isIceOrSnow(BlockState st) {
        return st.is(Blocks.ICE) || st.is(Blocks.PACKED_ICE) || st.is(Blocks.BLUE_ICE)
                || st.is(Blocks.FROSTED_ICE) || st.is(Blocks.SNOW) || st.is(Blocks.SNOW_BLOCK)
                || st.is(Blocks.POWDER_SNOW);
    }

    private static boolean hasNearbyThermalBlocks(ServerLevel level, BlockPos center, int r) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx += 2) {
            for (int dz = -r; dz <= r; dz += 2) {
                if (!level.isLoaded(cursor.set(center.getX() + dx, center.getY(), center.getZ() + dz))) continue;
                int topY = level.getHeight(Heightmap.Types.WORLD_SURFACE, center.getX() + dx, center.getZ() + dz) - 1;
                for (int dy = 0; dy <= 1; dy++) {
                    cursor.set(center.getX() + dx, topY + dy, center.getZ() + dz);
                    BlockState st = level.getBlockState(cursor);
                    if (st.is(Blocks.MAGMA_BLOCK) || st.is(Blocks.FIRE) || st.is(Blocks.SOUL_FIRE)
                            || st.getFluidState().is(FluidTags.LAVA)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    /** Full-resolution 1-block grid scan so 1x1 amethyst crystal monoliths at any odd/even coordinate are counted. */
    public static int countNearbyAmethystPillars(ServerLevel level, BlockPos center, int r) {
        int pillarColumns = 0;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > r * r) continue;
                int bx = center.getX() + dx;
                int bz = center.getZ() + dz;
                if (!level.isLoaded(cursor.set(bx, center.getY(), bz))) continue;
                for (int dy = -2; dy <= 7; dy++) {
                    cursor.set(bx, center.getY() + dy, bz);
                    BlockState st = level.getBlockState(cursor);
                    if (st.is(Blocks.AMETHYST_BLOCK) || st.is(Blocks.BUDDING_AMETHYST) || st.is(Blocks.AMETHYST_CLUSTER)) {
                        pillarColumns++;
                        break;
                    }
                }
                if (pillarColumns >= 5) {
                    return 5;
                }
            }
        }
        return pillarColumns;
    }

    /** Immediate recalculation when Megalon or another Titan shatters nearby crystal towers. */
    public static void refreshNearbySpaceGodzillaShields(ServerLevel level, Vec3 impactPos) {
        AABB box = new AABB(impactPos, impactPos).inflate(28.0D);
        for (KaijuEntity kj : level.getEntitiesOfClass(KaijuEntity.class, box, LivingEntity::isAlive)) {
            if ("spacegodzilla".equals(kj.definition().id())) {
                int crystals = countNearbyAmethystPillars(level, kj.blockPosition(), 20);
                kj.getPersistentData().putFloat(TAG_CRYSTAL_DR, Mth.clamp(crystals * 0.06F, 0.0F, 0.30F));
            }
        }
    }

    /**
     * Evaluates incoming damage mitigations, elemental weaknesses, Kong atomic-breath axe charging,
     * Anguirus 30% spiked-carapace thorns, Shimo/Rodan melee backlash, and anti-erasure immunity.
     * ZERO single-hit damage caps; real attacks and skills flow through uncapped.
     * Returns <= 0.0F if the hit is negated (e.g. /kill, void/erasure, invalid NaN, or allied splash).
     */
    public static float modifyIncomingDamage(Mob defender, String defSpecies, DamageSource source, float rawAmount) {
        if (defender.level().isClientSide) {
            return rawAmount;
        }
        if (Float.isNaN(rawAmount) || rawAmount <= 0.0F) {
            return 0.0F;
        }
        // When ACA is loaded, EsperDamageGuard owns /kill & void/env rules via EsperDamageRules + EsperProtectionConfig.
        if (!KaijuAcademyBridge.present()
                && (source.is(DamageTypes.GENERIC_KILL)
                        || source.is(DamageTypes.FELL_OUT_OF_WORLD)
                        || (KaijuAcademyBridge.absoluteDamage(source) && source.getEntity() == null))) {
            return 0.0F;
        }

        Entity attackerEnt = source.getEntity();
        LivingEntity attacker = attackerEnt instanceof LivingEntity le ? le : null;
        if (attacker != null && isKaiju(attacker) && areAllied(defender, attacker)) {
            return 0.0F; // Prevent allied Kaiju AOE friendly fire
        }

        String atkSpecies = attacker != null ? speciesOf(attacker) : null;
        String atkAction = attacker != null ? activeActionOf(attacker) : "";
        boolean isBeamAttack = false;
        boolean isLightningAttack = source.is(DamageTypes.LIGHTNING_BOLT);
        boolean isHighHeatAttack = source.is(DamageTypeTags.IS_FIRE);
        boolean isPhysicalMelee = false;

        if (atkSpecies != null && !atkAction.isEmpty()) {
            KaijuVfxProfile.Spec spec = KaijuVfxProfile.resolve(atkSpecies, atkAction);
            isBeamAttack = spec.style() == KaijuVfxProfile.Style.BEAM
                    || spec.style() == KaijuVfxProfile.Style.TRIPLE_BEAM
                    || spec.style() == KaijuVfxProfile.Style.CONVERGING_BEAM
                    || spec.style() == KaijuVfxProfile.Style.CROOKED_BEAM;
            isLightningAttack = isLightningAttack
                    || (("king_ghidorah".equals(atkSpecies) || "battra".equals(atkSpecies)
                            || "megalon".equals(atkSpecies) || "muto".equals(atkSpecies))
                            && ("special_attack".equals(atkAction) || "signature".equals(atkAction)));
            isHighHeatAttack = isHighHeatAttack
                    || ("godzilla".equals(atkSpecies) && ("atomic_breath".equals(atkAction) || "nuclear_pulse".equals(atkAction)))
                    || ("rodan".equals(atkSpecies) && ("special_attack".equals(atkAction) || "signature".equals(atkAction)))
                    || ("megalon".equals(atkSpecies) && "signature".equals(atkAction));
            isPhysicalMelee = !isBeamAttack && !isLightningAttack
                    && (spec.style() == KaijuVfxProfile.Style.PHYSICAL_SLAM
                            || spec.style() == KaijuVfxProfile.Style.SLASH_ARC);
        } else if (attacker != null && (source.is(DamageTypes.MOB_ATTACK) || source.is(DamageTypes.PLAYER_ATTACK))) {
            isPhysicalMelee = true;
        }

        float dmg = Float.isInfinite(rawAmount) && rawAmount > 0.0F ? Float.MAX_VALUE : rawAmount;

        // Kong absorbs Godzilla's atomic breath onto his dorsal-fin battle-axe!
        if ("kong".equals(defSpecies) && "godzilla".equals(atkSpecies) && "atomic_breath".equals(atkAction)) {
            defender.addEffect(new MobEffectInstance(KaijuEffects.NUCLEAR_OVERLOAD, 300, 0, false, true));
            dmg *= 0.50F;
        }

        // Kiryu: 25% Chogokin beam plating DR, 1.30x lightning/EMP vulnerability
        if ("kiryu".equals(defSpecies)) {
            if (isBeamAttack && !isLightningAttack) {
                dmg *= 0.75F;
            }
            if (isLightningAttack) {
                dmg *= 1.30F;
            }
        }
        // Gigan: 1.30x cybernetic lightning/EMP vulnerability
        if ("gigan".equals(defSpecies) && isLightningAttack) {
            dmg *= 1.30F;
        }

        // Hedorah: 35% amorphous sludge physical blunt DR, 1.30x lightning & high-heat drying vulnerability
        if ("hedorah".equals(defSpecies)) {
            if (isPhysicalMelee && !isHighHeatAttack && !isLightningAttack) {
                dmg *= 0.65F;
            }
            if (isLightningAttack || isHighHeatAttack) {
                dmg *= 1.30F;
            }
        }

        // SpaceGodzilla: up to 30% Crystal Citadel DR based on standing amethyst monoliths
        if ("spacegodzilla".equals(defSpecies)) {
            float crystalDr = Mth.clamp(defender.getPersistentData().getFloat(TAG_CRYSTAL_DR), 0.0F, 0.30F);
            dmg *= (1.0F - crystalDr);
        }

        // Mothra: 15% clear-sky aerial evasion DR
        if ("mothra".equals(defSpecies) && defender.hasEffect(KaijuEffects.HABITAT_RESONANCE)) {
            dmg *= 0.85F;
        }

        // Anguirus: 40% Boulder Roll Guard + 30% Spiked Carapace Melee Thorns Reflection!
        if ("anguirus".equals(defSpecies)) {
            String myAct = activeActionOf(defender);
            if ("signature".equals(myAct) || "special_attack".equals(myAct) || "leap_slam".equals(myAct)) {
                dmg *= 0.60F;
            }
            if (isPhysicalMelee && attacker != null && attacker != defender
                    && !source.is(DamageTypes.THORNS) && !IN_RETALIATION.get()
                    && defender.distanceToSqr(attacker) <= 22.0D * 22.0D) {
                float thorns = Math.max(2.0F, rawAmount * 0.30F);
                runRetaliation(() -> KaijuAcademyBridge.hurt(attacker, defender.damageSources().thorns(defender), thorns));
            }
        }

        // Shimo: Frostbite Reactive Carapace chills melee attackers
        if ("shimo".equals(defSpecies) && isPhysicalMelee && attacker != null && attacker != defender && !IN_RETALIATION.get()) {
            attacker.addEffect(new MobEffectInstance(KaijuEffects.ABSOLUTE_FROSTBITE, 100, 0, false, true));
        }

        // Rodan: Molten Wing Mantle burns melee attackers when not chilled by frostbite
        if ("rodan".equals(defSpecies) && isPhysicalMelee && attacker != null && attacker != defender
                && !defender.hasEffect(KaijuEffects.ABSOLUTE_FROSTBITE)
                && !source.is(DamageTypes.THORNS) && !IN_RETALIATION.get()) {
            attacker.igniteForSeconds(3);
            float burnBack = Math.max(4.0F, (float) (defender.getAttributeValue(Attributes.ATTACK_DAMAGE) * 0.15D));
            runRetaliation(() -> KaijuAcademyBridge.hurt(attacker, defender.damageSources().onFire(), burnBack));
        }

        // Universal Phase-2 Apex Awakening (<50% HP): 15% incoming damage reduction
        if (defender.hasEffect(KaijuEffects.APEX_AWAKENING)) {
            dmg *= 0.85F;
        }

        // ZERO single-hit damage cap: real high-power damage passes through uncapped.
        return dmg;
    }

    private static void runRetaliation(Runnable action) {
        IN_RETALIATION.set(Boolean.TRUE);
        try {
            action.run();
        } finally {
            IN_RETALIATION.set(Boolean.FALSE);
        }
    }

    /**
     * Scales active skill damage by dynamic ATTACK_DAMAGE attribute ratio + charge overloads + species counters.
     */
    public static float computeOutgoingSkillDamage(LivingEntity attacker, String atkSpecies, String action,
                                                   KaijuVfxProfile.Style style, float baseSpecDamage,
                                                   LivingEntity victim) {
        if (baseSpecDamage <= 0.0F) {
            return 0.0F;
        }
        double curAtk = attacker.getAttributeValue(Attributes.ATTACK_DAMAGE);
        double baseAtk = baseSpeciesAttack(atkSpecies);
        float attrScale = Mth.clamp((float) (curAtk / baseAtk), 0.35F, 3.50F);
        float mult = attrScale;

        MobEffectInstance overload = attacker.getEffect(KaijuEffects.NUCLEAR_OVERLOAD);
        if (overload != null) {
            if (overload.getAmplifier() >= 1) {
                mult *= 1.35F;
            } else if ("godzilla".equals(atkSpecies)
                    && ("atomic_breath".equals(action) || "nuclear_pulse".equals(action))) {
                mult *= 1.45F;
            } else if ("kong".equals(atkSpecies)
                    && ("attack".equals(action) || "heavy_attack".equals(action)
                            || "leap_slam".equals(action) || "special_attack".equals(action))) {
                mult *= 1.40F;
            }
        }

        Level lvl = attacker.level();
        if ("king_ghidorah".equals(atkSpecies) && isThunderingNow(lvl)
                && ("signature".equals(action) || "special_attack".equals(action))) {
            mult *= 1.25F;
        } else if ("rodan".equals(atkSpecies) && attacker.hasEffect(KaijuEffects.HABITAT_RESONANCE)
                && ("special_attack".equals(action) || "heavy_attack".equals(action) || "leap_slam".equals(action))) {
            mult *= 1.25F;
        } else if ("battra".equals(atkSpecies) && (isThunderingNow(lvl) || isNightNow(lvl))) {
            mult *= 1.22F;
        }

        // MUTO EMP nuclear beam suppression (-20% beam power while EMP_DISRUPTION is active on Godzilla/Kiryu)
        if (("godzilla".equals(atkSpecies) || "kiryu".equals(atkSpecies))
                && attacker.hasEffect(KaijuEffects.EMP_DISRUPTION)
                && (style == KaijuVfxProfile.Style.BEAM || style == KaijuVfxProfile.Style.CONVERGING_BEAM)) {
            mult *= 0.80F;
        }

        if (victim != null) {
            String vicSpecies = speciesOf(victim);
            // Shimo / Kiryu frost counter vs volcanic/thermal kaiju
            if (("shimo".equals(atkSpecies) || ("kiryu".equals(atkSpecies) && "special_attack".equals(action)))
                    && ("rodan".equals(vicSpecies) || "megalon".equals(vicSpecies) || "hedorah".equals(vicSpecies))) {
                mult *= 1.25F;
            }
            // Biollante corrosive acid bonus vs heavy armor (>=20 armor)
            if ("biollante".equals(atkSpecies)
                    && ("signature".equals(action) || "special_attack".equals(action))
                    && victim.getArmorValue() >= 20) {
                mult *= 1.25F;
            }
        }

        // Match ACA TitanCombat.java:75 natively: ability.damage * ABILITY_POWER / 4 * situational multipliers.
        if (KaijuAcademyBridge.present()) {
            double unit = KaijuAcademyBridge.skillPower(attacker, 20.0D);
            return baseSpecDamage * (float) Math.max(1.0D, unit / 4.0D) * (mult / attrScale);
        }
        return baseSpecDamage * mult;
    }

    /** Executes skill hit riders: Kong armor-piercing axe cleave, Destoroyah lifesteal, Gigan bleed, Battra dual debuff, MUTO EMP beam lock. */
    public static void onSkillHitVictim(ServerLevel level, LivingEntity attacker, String atkSpecies,
                                        String action, LivingEntity victim, float finalDamage) {
        if (!victim.isAlive()) return;

        // Kong Charged Battle-Axe armor-piercing bonus component (cleaves through heavy armor)
        if ("kong".equals(atkSpecies)
                && (attacker.hasEffect(KaijuEffects.NUCLEAR_OVERLOAD) || "special_attack".equals(action))
                && ("attack".equals(action) || "heavy_attack".equals(action)
                        || "leap_slam".equals(action) || "special_attack".equals(action))) {
            victim.invulnerableTime = 0;
            KaijuAcademyBridge.hurtSkill(victim, level.damageSources().magic(), Math.max(3.0F, finalDamage * 0.28F));
        }

        switch (atkSpecies) {
            case "destoroyah" -> {
                if ("heavy_attack".equals(action) || "signature".equals(action)
                        || "special_attack".equals(action) || "sweep_attack".equals(action)) {
                    if (attacker.getHealth() < attacker.getMaxHealth()) {
                        attacker.heal(Math.max(4.0F, attacker.getMaxHealth() * 0.015F));
                    }
                    applyKaijuEffectIfEligible(victim, KaijuEffects.MICRO_OXYGEN_DECAY, 140, 1);
                }
            }
            case "gigan" -> {
                if ("attack".equals(action) || "heavy_attack".equals(action)
                        || "sweep_attack".equals(action) || "signature".equals(action)) {
                    applyKaijuEffectIfEligible(victim, KaijuEffects.LACERATION_BLEED, 100, 0);
                }
            }
            case "battra" -> {
                if ("signature".equals(action) || "special_attack".equals(action) || "heavy_attack".equals(action)) {
                    applyKaijuEffectIfEligible(victim, KaijuEffects.EMP_DISRUPTION, 120, 0);
                    applyKaijuEffectIfEligible(victim, KaijuEffects.MICRO_OXYGEN_DECAY, 100, 0);
                }
            }
            case "muto" -> {
                if ("signature".equals(action) || "special_attack".equals(action)) {
                    applyKaijuEffectIfEligible(victim, KaijuEffects.EMP_DISRUPTION, 140, 1);
                    applyEmpSkillLock(victim, 60); // 3.0-second ranged beam lock on Godzilla / Kiryu!
                }
            }
            case "shimo" -> {
                applyKaijuEffectIfEligible(victim, KaijuEffects.ABSOLUTE_FROSTBITE, 120,
                        "special_attack".equals(action) ? 1 : 0);
            }
            case "kiryu" -> {
                if ("special_attack".equals(action)) {
                    applyKaijuEffectIfEligible(victim, KaijuEffects.ABSOLUTE_FROSTBITE, 140, 1);
                }
            }
            case "spacegodzilla" -> {
                if ("signature".equals(action) || "special_attack".equals(action)) {
                    applyKaijuEffectIfEligible(victim, KaijuEffects.GRAVITY_ANOMALY, 110, 0);
                }
            }
            case "biollante" -> {
                if ("signature".equals(action) || "special_attack".equals(action) || "attack".equals(action)) {
                    applyKaijuEffectIfEligible(victim, KaijuEffects.SPORE_INTERFERENCE, 130, 0);
                }
            }
            case "hedorah" -> {
                applyKaijuEffectIfEligible(victim, KaijuEffects.ACID_SMOG, 130, 0);
            }
            case "godzilla" -> {
                if ("atomic_breath".equals(action) || "nuclear_pulse".equals(action)) {
                    applyKaijuEffectIfEligible(victim, KaijuEffects.RADIATION_SICKNESS, 140, 0);
                }
            }
            case "king_ghidorah" -> {
                if ("signature".equals(action) || "special_attack".equals(action)) {
                    applyKaijuEffectIfEligible(victim, KaijuEffects.EMP_DISRUPTION, 110, 0);
                }
            }
            default -> {}
        }
    }

    /** Checks species elemental immunity before applying a custom KaijuEffect onto another Kaiju or creature. */
    public static boolean isImmuneToKaijuEffect(LivingEntity target, Holder<MobEffect> effect) {
        String sp = speciesOf(target);
        if (sp == null) return false;
        if (effect == KaijuEffects.RADIATION_SICKNESS) {
            return "godzilla".equals(sp) || "muto".equals(sp) || "spacegodzilla".equals(sp) || "kiryu".equals(sp);
        }
        if (effect == KaijuEffects.SPORE_INTERFERENCE) {
            return "biollante".equals(sp) || "kiryu".equals(sp);
        }
        if (effect == KaijuEffects.EMP_DISRUPTION) {
            return "muto".equals(sp) || "king_ghidorah".equals(sp) || "battra".equals(sp);
        }
        if (effect == KaijuEffects.ABSOLUTE_FROSTBITE) {
            return "shimo".equals(sp) || "kiryu".equals(sp);
        }
        if (effect == KaijuEffects.GRAVITY_ANOMALY) {
            return "spacegodzilla".equals(sp) || "king_ghidorah".equals(sp);
        }
        if (effect == KaijuEffects.MICRO_OXYGEN_DECAY) {
            return "destoroyah".equals(sp) || "battra".equals(sp);
        }
        if (effect == KaijuEffects.ACID_SMOG) {
            return "hedorah".equals(sp);
        }
        if (effect == KaijuEffects.LACERATION_BLEED) {
            return "kiryu".equals(sp) || "hedorah".equals(sp);
        }
        if (effect == KaijuEffects.TITAN_BLESSING) {
            Faction f = factionOf(sp);
            return f == Faction.INVADER || f == Faction.DESTROYER;
        }
        return false;
    }

    public static void applyKaijuEffectIfEligible(LivingEntity target, Holder<MobEffect> effect, int duration, int amplifier) {
        if (effect == null || !target.isAlive() || isImmuneToKaijuEffect(target, effect)) {
            return;
        }
        target.addEffect(new MobEffectInstance(effect, duration, amplifier, false, true));
    }

    /** Periodic tick of KaijuEffects when active on a Kaiju entity (real Kaiju-vs-Kaiju status counters!). */
    public static void applyCrossKaijuStatusTick(ServerLevel level, LivingEntity kaiju,
                                                 KaijuMobEffect.EffectKind kind, int amp) {
        String sp = speciesOf(kaiju);
        if (sp == null || !kaiju.isAlive()) return;
        float hpScale = Math.max(1.0F, kaiju.getMaxHealth() / 2000.0F);

        switch (kind) {
            case EMP_DISRUPTION -> {
                if ("kiryu".equals(sp) || "gigan".equals(sp)) {
                    KaijuAcademyBridge.hurt(kaiju, level.damageSources().lightningBolt(), (3.5F + amp * 1.5F) * hpScale);
                    kaiju.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 1, false, true));
                    applyEmpSkillLock(kaiju, 45);
                } else if ("godzilla".equals(sp)) {
                    applyEmpSkillLock(kaiju, 35);
                }
                KaijuMobEffect.emitParticles(level, kaiju, ParticleTypes.ELECTRIC_SPARK, 6);
            }
            case ABSOLUTE_FROSTBITE -> {
                if ("shimo".equals(sp) || "kiryu".equals(sp)) return;
                kaiju.setTicksFrozen(Math.min(kaiju.getTicksRequiredToFreeze() + 60, kaiju.getTicksFrozen() + 24 + amp * 10));
                if ("rodan".equals(sp)) {
                    kaiju.removeEffect(KaijuEffects.HABITAT_RESONANCE);
                    KaijuAcademyBridge.hurt(kaiju, level.damageSources().freeze(), (4.0F + amp * 1.5F) * hpScale);
                } else if ("megalon".equals(sp) || "hedorah".equals(sp)) {
                    KaijuAcademyBridge.hurt(kaiju, level.damageSources().freeze(), (3.0F + amp) * hpScale);
                }
                KaijuMobEffect.emitParticles(level, kaiju, ParticleTypes.SNOWFLAKE, 6);
            }
            case MICRO_OXYGEN_DECAY -> {
                if ("destoroyah".equals(sp) || "battra".equals(sp)) return;
                if (!"kiryu".equals(sp)) {
                    KaijuAcademyBridge.hurt(kaiju, level.damageSources().drown(), (3.0F + amp * 1.5F) * hpScale);
                }
                KaijuMobEffect.emitParticles(level, kaiju, ParticleTypes.LARGE_SMOKE, 5);
            }
            case ACID_SMOG -> {
                if ("hedorah".equals(sp)) return;
                float corr = (("kiryu".equals(sp) || "gigan".equals(sp)) ? (3.5F + amp * 1.2F) : (2.2F + amp)) * hpScale;
                KaijuAcademyBridge.hurt(kaiju, level.damageSources().magic(), corr);
                KaijuMobEffect.emitParticles(level, kaiju, ParticleTypes.CAMPFIRE_COSY_SMOKE, 5);
            }
            case SPORE_INTERFERENCE -> {
                if ("biollante".equals(sp) || "kiryu".equals(sp)) return;
                KaijuAcademyBridge.hurt(kaiju, level.damageSources().magic(), (2.0F + amp) * hpScale);
                KaijuMobEffect.emitParticles(level, kaiju, ParticleTypes.SPORE_BLOSSOM_AIR, 6);
            }
            case GRAVITY_ANOMALY -> {
                if ("spacegodzilla".equals(sp) || "king_ghidorah".equals(sp)) return;
                Vec3 v = kaiju.getDeltaMovement();
                kaiju.setDeltaMovement(v.x * 0.78D, v.y - 0.14D, v.z * 0.78D);
                KaijuMobEffect.emitParticles(level, kaiju, ParticleTypes.PORTAL, 6);
            }
            case RADIATION_SICKNESS -> {
                if ("godzilla".equals(sp) || "muto".equals(sp) || "spacegodzilla".equals(sp) || "kiryu".equals(sp)) return;
                KaijuAcademyBridge.hurt(kaiju, level.damageSources().magic(), (2.0F + amp) * hpScale);
                KaijuMobEffect.emitParticles(level, kaiju, ParticleTypes.SOUL_FIRE_FLAME, 4);
            }
            case LACERATION_BLEED -> {
                if ("kiryu".equals(sp) || "hedorah".equals(sp)) return;
                KaijuAcademyBridge.hurt(kaiju, level.damageSources().magic(), (2.6F + amp * 1.2F) * hpScale);
                KaijuMobEffect.emitParticles(level, kaiju, ParticleTypes.CRIT, 6);
            }
            case TITAN_BLESSING -> {
                Faction f = factionOf(sp);
                if (f == Faction.GUARDIAN || f == Faction.APEX_EARTH) {
                    if (kaiju.getHealth() < kaiju.getMaxHealth()) {
                        kaiju.heal((3.0F + amp * 1.5F) * hpScale);
                    }
                    List<Holder<MobEffect>> harmful = List.of(
                            KaijuEffects.RADIATION_SICKNESS,
                            KaijuEffects.SPORE_INTERFERENCE,
                            KaijuEffects.EMP_DISRUPTION,
                            KaijuEffects.ABSOLUTE_FROSTBITE,
                            KaijuEffects.GRAVITY_ANOMALY,
                            KaijuEffects.MICRO_OXYGEN_DECAY,
                            KaijuEffects.ACID_SMOG,
                            KaijuEffects.LACERATION_BLEED);
                    level.getServer().execute(() -> {
                        if (kaiju.isAlive()) {
                            for (Holder<MobEffect> bad : harmful) {
                                kaiju.removeEffect(bad);
                            }
                        }
                    });
                    KaijuMobEffect.emitParticles(level, kaiju, ParticleTypes.END_ROD, 6);
                }
            }
            case NUCLEAR_OVERLOAD -> KaijuMobEffect.emitParticles(level, kaiju, ParticleTypes.ELECTRIC_SPARK, 5);
            case APEX_AWAKENING -> KaijuMobEffect.emitParticles(level, kaiju, ParticleTypes.FLAME, 5);
            case HABITAT_RESONANCE -> {}
        }
    }

    /** Mothra's Canon Sacrifice: upon death, transfers golden divine scales to allied Godzilla / Guardian Titans (+150 HP & +35% Burning Attack)! */
    public static void onKaijuDeath(Mob deceased, String species, DamageSource source) {
        if (!(deceased.level() instanceof ServerLevel level) || !"mothra".equals(species)) {
            return;
        }
        Vec3 pos = deceased.position();
        level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y + 4.0D, pos.z, 90, 12.0D, 6.0D, 12.0D, 0.08D);
        level.sendParticles(ParticleTypes.FLAME, pos.x, pos.y + 3.0D, pos.z, 60, 10.0D, 5.0D, 10.0D, 0.06D);
        level.playSound(null, pos.x, pos.y, pos.z, KaijuSounds.DIVINE_POLLEN.get(), SoundSource.HOSTILE, 4.5F, 1.0F);

        AABB box = deceased.getBoundingBox().inflate(48.0D, 32.0D, 48.0D);
        for (LivingEntity ally : level.getEntitiesOfClass(LivingEntity.class, box, LivingEntity::isAlive)) {
            if (ally == deceased) continue;
            String allySp = speciesOf(ally);
            if (allySp != null) {
                Faction f = factionOf(allySp);
                if (f == Faction.GUARDIAN || f == Faction.APEX_EARTH) {
                    ally.heal(150.0F);
                    ally.addEffect(new MobEffectInstance(KaijuEffects.TITAN_BLESSING, 600, 1, false, true));
                    ally.addEffect(new MobEffectInstance(KaijuEffects.NUCLEAR_OVERLOAD, 1200, 1, false, true));
                    setTransientModifier(ally, Attributes.ATTACK_DAMAGE, UUID_MOTHRA_GIFT_ATK, "mothra_burning_gift",
                            0.15D, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
                    level.sendParticles(ParticleTypes.END_ROD, ally.getX(), ally.getY() + ally.getBbHeight() * 0.6D, ally.getZ(),
                            45, 3.0D, 4.0D, 3.0D, 0.06D);
                }
            } else if (ally instanceof Player p && !p.isSpectator()) {
                p.heal(16.0F);
                p.addEffect(new MobEffectInstance(KaijuEffects.TITAN_BLESSING, 600, 1, false, true));
            }
        }
    }

    private static void syncOptionalModifier(LivingEntity entity, Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr,
                                             ResourceLocation id, String name, double amount, AttributeModifier.Operation op) {
        if (Math.abs(amount) < 1.0E-5D) {
            removeModifier(entity, attr, id);
        } else {
            setTransientModifier(entity, attr, id, name, amount, op);
        }
    }

    private static void setTransientModifier(LivingEntity entity, Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr,
                                             ResourceLocation id, String name, double amount, AttributeModifier.Operation op) {
        AttributeInstance inst = entity.getAttribute(attr);
        if (inst == null) return;
        AttributeModifier existing = inst.getModifier(id);
        if (existing != null) {
            if (Math.abs(existing.amount() - amount) < 1.0E-4D && existing.operation() == op) {
                return;
            }
            inst.removeModifier(id);
        }
        inst.addTransientModifier(new AttributeModifier(id, amount, op));
    }

    private static void removeModifier(LivingEntity entity, Holder<net.minecraft.world.entity.ai.attributes.Attribute> attr, ResourceLocation id) {
        AttributeInstance inst = entity.getAttribute(attr);
        if (inst != null && inst.getModifier(id) != null) {
            inst.removeModifier(id);
        }
    }

    private KaijuCombatSystem() {}
}
