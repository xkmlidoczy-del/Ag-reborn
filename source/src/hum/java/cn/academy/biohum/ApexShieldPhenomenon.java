package cn.academy.biohum;

import java.util.Collections;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.network.chat.Component;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * Explicit, zero-hidden-mitigation 8-tier diegetic defense & Concept-Breaker shatter system.
 *
 * Design rules:
 * 1. NEVER multiply event damage by hidden % scalars (no *0.05f, *0.30f, *0.40f).
 * 2. Concept Breakers (Touma Imagine Breaker, Kamizato World Rejecter, Aleister 10x Blasting Rod, Aiwass direct)
 *    shatter 100% of supernatural shields & active cosmic barriers, opening a 4.0s (80t) defense-break window
 *    with monochrome Voronoi glass-shatter visual cues.
 * 3. T7..T4 characters manifest explicit, lore-accurate 3D defense spectacles (Voronoi phase refraction, Sumeru golden
 *    bell shockwave, 32-strand bandage dispersal, openwork dragon jade disc, 7-walled planetary crystal shatter,
 *    platinum 90-deg refraction snap, Alice mirror-door return-to-sender, Fiamma autonomous 3rd-hand slap, etc.),
 *    while any non-deflected damage deducts strictly 1:1 from real Shield -> HP pools.
 */
public final class ApexShieldPhenomenon {
    public static final String NBT_CONCEPT_BROKEN_UNTIL = "BioHumConceptBrokenUntil";
    public static final String NBT_PATTERN_ZERO_UNTIL = "BioHumPatternZeroUntil";
    private static final String NBT_SPECTACLE_CD = "BioHumSpectacleDefReadyAt";
    private static final String NBT_DODGE_CHARGE = "BioHumUnderstanderDodgeUntil";
    private static final String NBT_COUNTER_HINT_AT = "BioHumCounterHintAt";
    private static final Map<Projectile, ProjectileIntercept> PROJECTILE_INTERCEPTS =
            Collections.synchronizedMap(new WeakHashMap<>());

    static void sendPlayerHint(Entity entity, long now, String text) {
        if (!(entity instanceof ServerPlayer player)) return;
        long last = player.getPersistentData().getLong(NBT_COUNTER_HINT_AT);
        if (now - last < 40L) return;
        player.getPersistentData().putLong(NBT_COUNTER_HINT_AT, now);
        player.displayClientMessage(Component.literal(text), true);
    }

    private record ProjectileIntercept(UUID target, long tick, Vec3 motion) {}

    public static boolean isConceptBroken(HumNpc defender, long now) {
        return defender.getPersistentData().getLong(NBT_CONCEPT_BROKEN_UNTIL) > now;
    }

    public static boolean isShieldZeroedByKnightLeader(HumNpc defender, long now) {
        return defender.getPersistentData().getLong(NBT_PATTERN_ZERO_UNTIL) > now;
    }

    static int sourceRank(DamageSource source) {
        Entity attacker = source.getEntity();
        if (attacker instanceof HumNpc npc) return npc.balanceStats().tier().rank;
        if (source.getDirectEntity() instanceof HumNpc direct) return direct.balanceStats().tier().rank;
        if (attacker instanceof ServerPlayer player && AcademyCombatBridge.exactSource(source)) {
            if (RosterBalance.mode() == RosterBalance.ScaleMode.HIGHPOWER_LEDGER) {
                double power = AcademyCombatBridge.ledgerDamage(player);
                // Midpoints in log space between RosterBalance's eight published ledger anchors.
                if (Double.isFinite(power) && power > 0) {
                    if (power >= Math.sqrt(420_000.0 * 1_000_000)) return 7;
                    if (power >= Math.sqrt(140_000.0 * 420_000)) return 6;
                    if (power >= Math.sqrt(36_000.0 * 140_000)) return 5;
                    if (power >= Math.sqrt(6_500.0 * 36_000)) return 4;
                    if (power >= Math.sqrt(950.0 * 6_500)) return 3;
                    if (power >= Math.sqrt(180.0 * 950)) return 2;
                    if (power >= Math.sqrt(12.0 * 180)) return 1;
                    return 0;
                }
            }
            int level = AcademyCombatBridge.abilityLevel(player);
            return level >= 5 ? 3 : level >= 3 ? 2 : level > 0 ? 1 : 0;
        }
        if (attacker instanceof LivingEntity living && !(attacker instanceof ServerPlayer)) {
            int level = AcademyCombatBridge.combatLevel(living);
            if (level > 0) return level >= 5 ? 3 : level >= 3 ? 2 : 1;
        }
        return 2;
    }

    /** Triggers a full-tier conceptual barrier shatter (Imagine Breaker / World Rejecter / 10x Blasting Rod). */
    public static void shatterConceptualDefenses(ServerLevel level, LivingEntity breaker, HumNpc defender,
                                                 String cueSkill, float bonusTrueDmg) {
        long now = level.getGameTime();
        defender.setShield(0f);
        defender.guardUntil = 0L;
        defender.parryUntil = 0L;
        defender.getPersistentData().putLong(NBT_CONCEPT_BROKEN_UNTIL, now + 80L);
        defender.getPersistentData().remove("BioHumMaterialShell");
        defender.getPersistentData().remove("BioHumWingScreenUntil");
        if (!defender.casting().isEmpty()) {
            defender.interrupt();
        }
        ApexArtsManager.dispelCasterPhenomena(level, defender.getUUID());
        EncounterDomainManager.get(level).dispelNear(level, defender.position(), 8.5);
        defender.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 45, 2), breaker);
        Vec3 center = defender.getBoundingBox().getCenter();
        if (breaker instanceof HumNpc breakerNpc) {
            Payloads.cue(breakerNpc, cueSkill, Payloads.Cue.CANCEL, center, center, 3.4f);
        } else {
            Payloads.cue(defender, cueSkill, Payloads.Cue.CANCEL, center, center, 3.4f);
        }
        if (bonusTrueDmg > 0f) {
            defender.invulnerableTime = 0;
            defender.hurt(defender.damageSources().generic(), bonusTrueDmg);
        }
    }

    /**
     * Evaluates explicit diegetic defenses and 1:1 shield pool absorption on HumNpc defenders.
     * Returns true if the incoming hit was completely deflected/parried/canceled by an explicit spectacle.
     */
    public static boolean interceptIncoming(LivingIncomingDamageEvent e) {
        if (!(e.getEntity() instanceof HumNpc defender) || !(defender.level() instanceof ServerLevel level)) {
            return false;
        }
        if (e.getAmount() <= 0f || e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return false;
        }
        long now = level.getGameTime();
        Entity direct = e.getSource().getDirectEntity();
        if (direct instanceof Projectile projectile && interceptedAt(projectile, defender, now)) {
            e.setCanceled(true);
            return true;
        }
        defender.lastHurtGameTime = now;

        Entity attacker = e.getSource().getEntity();
        int attackerRank = sourceRank(e.getSource());
        int defRank = defender.balanceStats().tier().rank;

        // 0a. Breakable Golden Royal Coffin Seal (Nephthys royal_coffin_seal): attacks chip coffin HP to free victim early!
        if (defender.getPersistentData().getLong(Rc9CosmicArts.NBT_COFFIN_UNTIL) > now) {
            float coffinHp = defender.getPersistentData().getFloat(Rc9CosmicArts.NBT_COFFIN_HP) - e.getAmount();
            if (coffinHp <= 0f) {
                defender.getPersistentData().remove(Rc9CosmicArts.NBT_COFFIN_UNTIL);
                defender.getPersistentData().remove(Rc9CosmicArts.NBT_COFFIN_HP);
                Vec3 at = defender.getBoundingBox().getCenter();
                Payloads.cue(defender, "royal_coffin_seal", Payloads.Cue.CANCEL, at, at, 2.2f);
            } else {
                defender.getPersistentData().putFloat(Rc9CosmicArts.NBT_COFFIN_HP, coffinHp);
            }
        }

        // 0b. Nephthys Inverted Styx Life-Sharing Causal Chain (lethal damage shared to intact reverse-flow streams!)
        if (e.getAmount() >= defender.getHealth() + defender.shield()
                && ApexArtsManager.tryShareLethalViaNephthysStyx(level, defender, e.getAmount())) {
            e.setCanceled(true);
            return true;
        }

        // 1. Understander 15cm Othinus pre-warned automatic sidestep dodge frame
        if (defender.getPersistentData().getLong(NBT_DODGE_CHARGE) > now) {
            Vec3 from = defender.position();
            if (sidestep(level, defender, attacker, 1.45, 1)) {
                defender.getPersistentData().remove(NBT_DODGE_CHARGE);
                Payloads.cue(defender, "understander_dodge_cue", Payloads.Cue.MOVE,
                        from.add(0, 0.9, 0), defender.position().add(0, 0.9, 0), 1.4f);
                e.setCanceled(true);
                return true;
            }
        }

        // 2. Touya Souvenir Charm 1-time fatal-blow lock protection
        if (defender.getPersistentData().getLong("BioHumSouvenirWardUntil") > now
                && e.getAmount() >= defender.getHealth() + defender.shield()) {
            defender.getPersistentData().remove("BioHumSouvenirWardUntil");
            defender.setHealth(Math.max(8.0f, defender.getMaxHealth() * 0.25f));
            Vec3 at = defender.getBoundingBox().getCenter();
            Payloads.cue(defender, "occult_souvenir_charm", Payloads.Cue.PARRY, at, at, 1.8f);
            e.setCanceled(true);
            return true;
        }

        // Touma's physical right-hand touch remains special. Banish and refraction use their own skill paths.
        boolean isToumaDirect = direct == attacker && direct instanceof HumNpc atk
                && atk.characterId.equals("touma") && atk.getMainHandItem().isEmpty()
                && e.getSource().is(DamageTypes.MOB_ATTACK);
        if (isToumaDirect) {
            HumNpc breaker = (HumNpc) direct;
            if (!isConceptBroken(defender, now) && (defender.shield() > 0f || defRank >= 5)) {
                shatterConceptualDefenses(level, breaker, defender, "imagine_breaker", 0f);
            }
            return false;
        }

        // Kihara FEINT bypasses automatic vector/spectacle deflection and hits 1:1 shield/HP
        if (e.getSource().is(RosterMove.FEINT) || isConceptBroken(defender, now)) {
            deductShieldOneToOne(defender, e, now);
            return false;
        }

        // 4. CRC 7-Walled Planetary Tomb: 100% explicit wall shatter (7 -> 1) with zero leak!
        if (ApexArtsManager.absorbWithCrcWall(level, defender, attacker, e.getAmount())) {
            e.setCanceled(true);
            return true;
        }

        // 5. Tier-Specific Explicit 3D Spectacle Defenses (when shield > 0 or innate cosmic law active)
        long cdReady = defender.getPersistentData().getLong(NBT_SPECTACLE_CD);
        Vec3 center = defender.getBoundingBox().getCenter();
        boolean isProj = direct instanceof Projectile;

        if (defRank == 7 && defender.shield() > 0f) {
            // T7 TRUE MAGIC GODS: Cosmic Diegetic Defenses
            switch (defender.characterId) {
                case "othinus" -> {
                    // 50/50 Infinite Possibility Voronoi Phase-Glass Refraction:
                    // Projectiles or attacks from T0..T5 refract harmlessly into a street-side explosion!
                    if ((isProj || attackerRank <= 5) && payForSpectacle(defender, e, now, cdReady, 14)) {
                        Vec3 sideBlast = defender.position().add(
                                (defender.getRandom().nextBoolean() ? 1 : -1) * 5.5, 0.6,
                                (defender.getRandom().nextDouble() - 0.5) * 6.0);
                        if (direct instanceof Projectile pr) {
                            redirectProjectile(pr, defender, sideBlast.subtract(center).normalize(), 1.65);
                        }
                        Payloads.cue(defender, "othinus_bone_bolt_volley", Payloads.Cue.REFLECT, center, sideBlast, 2.8f);
                        sendPlayerHint(attacker, now, "§c护盾/反射拦截 — 需对应位阶或概念破除");
                        e.setCanceled(true);
                        return true;
                    }
                }
                case "high_priest" -> {
                    // 6m Sculpted Golden Sumeru Bell & Strata Shockwave
                    if (now >= cdReady && attackerRank <= 6) {
                        defender.getPersistentData().putLong(NBT_SPECTACLE_CD, now + 24L);
                        if (attacker instanceof LivingEntity foe && foe.distanceTo(defender) <= 8.5 && defender.validTarget(foe)) {
                            CombatSkills.shove(foe, defender.position(), 1.75);
                        }
                        if (direct instanceof Projectile pr) {
                            redirectProjectile(pr, defender, new Vec3(0.3, 0.92, -0.25).normalize(), 1.4);
                        }
                        Payloads.cue(defender, "vajra_palm_shock", Payloads.Cue.PARRY, center, center.add(0, 3.0, 0), 3.6f);
                        if (isProj || attackerRank <= 4) {
                            sendPlayerHint(attacker, now, "§c护盾/反射拦截 — 需对应位阶或概念破除");
                            e.setCanceled(true);
                            return true;
                        }
                    }
                }
                case "nephthys" -> {
                    // The visible reweave is a dodge only when she can leave the impact point.
                    Vec3 oldPos = defender.position();
                    if (now >= cdReady
                            && sidestep(level, defender, attacker, 1.8, defender.getRandom().nextBoolean() ? 1 : -1)) {
                        defender.getPersistentData().putLong(NBT_SPECTACLE_CD, now + 38L);
                        Payloads.cue(defender, "bandage_divide_storm", Payloads.Cue.MOVE,
                                oldPos.add(0, 1.0, 0), defender.position().add(0, 1.0, 0), 2.6f);
                        e.setCanceled(true);
                        return true;
                    }
                }
                case "niang_niang" -> {
                    // Orbiting Openwork Dragon Jade Disc & Qiankun Gold Ring Trigram Bounce
                    if ((isProj || attackerRank <= 5) && payForSpectacle(defender, e, now, cdReady, 18)) {
                        if (direct instanceof Projectile pr) {
                            redirectProjectile(pr, defender, new Vec3(0, 1, 0), 1.8);
                        }
                        Payloads.cue(defender, "taishang_treasure_barrage", Payloads.Cue.PARRY,
                                center, center.add(0, 4.5, 0), 2.4f);
                        e.setCanceled(true);
                        return true;
                    }
                }
            }
        } else if (defRank == 6 && defender.shield() > 0f) {
            // T6 ABYSS / SECRET CHIEFS / TRANSCENDENTS
            switch (defender.characterId) {
                case "aiwass" -> {
                    // 90-135 deg Hard Geometric Platinum Coronet Refraction into ground crater
                    if ((isProj || attackerRank <= 4) && payForSpectacle(defender, e, now, cdReady, 22)) {
                        Vec3 groundSnap = CombatSkills.ground(level, defender.position().add(2.8, 0, 2.2));
                        if (direct instanceof Projectile pr) {
                            redirectProjectile(pr, defender, groundSnap.subtract(center).normalize(), 1.9);
                        }
                        Payloads.cue(defender, "horus_aeon_refraction", Payloads.Cue.REFLECT, center, groundSnap, 2.2f);
                        sendPlayerHint(attacker, now, "§c护盾/反射拦截 — 需对应位阶或概念破除");
                        e.setCanceled(true);
                        return true;
                    }
                }
                case "alice" -> {
                    // Wonderland Red-Hearts Mirror Door Swallows Projectile -> Black-Spades Door Behind Attacker Fires Back!
                    if (now >= cdReady && direct instanceof Projectile pr && attacker instanceof LivingEntity foe && foe.isAlive()) {
                        defender.getPersistentData().putLong(NBT_SPECTACLE_CD, now + 20L);
                        PROJECTILE_INTERCEPTS.put(pr, new ProjectileIntercept(defender.getUUID(), now, null));
                        Vec3 behindFoe = foe.getEyePosition().subtract(foe.getLookAngle().scale(1.8));
                        Vec3 backToFoe = foe.getBoundingBox().getCenter().subtract(behindFoe).normalize();
                        redirectProjectile(pr, defender, backToFoe, 1.35);
                        pr.setPos(behindFoe.x, behindFoe.y, behindFoe.z);
                        Payloads.cue(defender, "alice_door_bridge", Payloads.Cue.REFLECT, center, behindFoe, 2.0f);
                        e.setCanceled(true);
                        return true;
                    }
                }
                case "laura_coronzon" -> {
                    if (isProj && now >= cdReady) {
                        defender.getPersistentData().putLong(NBT_SPECTACLE_CD, now + 16L);
                        direct.discard();
                        Payloads.cue(defender, "coronzon_manifest", Payloads.Cue.PARRY, center, center, 2.0f);
                        e.setCanceled(true);
                        return true;
                    }
                }
                case "anna_kingsford" -> {
                    if (isProj && now >= cdReady) {
                        defender.getPersistentData().putLong(NBT_SPECTACLE_CD, now + 18L);
                        direct.discard();
                        Payloads.cue(defender, "theosophy_earth_cradle", Payloads.Cue.PARRY, center, center, 2.1f);
                        e.setCanceled(true);
                        return true;
                    }
                }
            }
        } else if (defRank == 5 && defender.shield() > 0f) {
            // T5 QUASI-MAGIC GODS / ALEISTER / FIAMMA / OLLERUS / 8-DRAGON
            switch (defender.characterId) {
                case "fiamma" -> {
                    if ((isProj || attackerRank <= 3) && payForSpectacle(defender, e, now, cdReady, 22)) {
                        if (direct instanceof Projectile pr) pr.discard();
                        Payloads.cue(defender, "holy_right_intercept", Payloads.Cue.PARRY, center,
                                attacker != null ? attacker.position() : center.add(0, 1.5, 2.0), 2.2f);
                        sendPlayerHint(attacker, now, "§c护盾/反射拦截 — 需对应位阶或概念破除");
                        e.setCanceled(true);
                        return true;
                    }
                }
                case "ollerus" -> {
                    if (isProj && now >= cdReady) {
                        defender.getPersistentData().putLong(NBT_SPECTACLE_CD, now + 20L);
                        direct.discard();
                        Payloads.cue(defender, "norse_throne", Payloads.Cue.PARRY, center, center, 1.9f);
                        e.setCanceled(true);
                        return true;
                    }
                }
                case "aleister" -> {
                    if (!defender.suspended() && now >= cdReady) {
                        defender.getPersistentData().putLong(NBT_SPECTACLE_CD, now + 42L);
                        Vec3 old = defender.position();
                        Vec3 shift = CombatSkills.ground(level, old.add(
                                defender.getLookAngle().cross(new Vec3(0, 1, 0)).normalize().scale(1.35)));
                        if (Abilities.safeDestination(defender, shift)) Abilities.teleport(defender, shift, false);
                        Payloads.cue(defender, "aleister_spiritual_trip", Payloads.Cue.PARRY,
                                old.add(0, 1.0, 0), defender.position().add(0, 1.0, 0), 1.7f);
                        e.setCanceled(true);
                        return true;
                    }
                }
                case "touma" -> {
                    // 8-Dragon sculpted jaws snap incoming projectiles out of the air
                    if (isProj && now >= cdReady) {
                        defender.getPersistentData().putLong(NBT_SPECTACLE_CD, now + 18L);
                        direct.discard();
                        Payloads.cue(defender, "dragon_eight_jaw_cage", Payloads.Cue.PARRY, center, center, 2.0f);
                        e.setCanceled(true);
                        return true;
                    }
                }
            }
        }

        // 6. Strictly 1:1 Transparent Shield Pool Absorption (Zero hidden % DR!)
        deductShieldOneToOne(defender, e, now);
        return false;
    }

    private static void deductShieldOneToOne(HumNpc defender, LivingIncomingDamageEvent e, long now) {
        if (defender.shield() <= 0f || e.getAmount() <= 0f) return;
        if (isShieldZeroedByKnightLeader(defender, now)) {
            // Knight Leader's "Defensive Power Zero" temporarily bypasses shield absorption for 3s!
            return;
        }
        float incoming = e.getAmount();
        float before = defender.shield();
        float absorbed = Math.min(before, incoming);
        float after = Math.max(0f, before - absorbed);
        defender.setShield(after);
        e.setAmount(Math.max(0f, incoming - absorbed));

        Vec3 at = defender.getBoundingBox().getCenter();
        String cueSkill = switch (defender.characterId) {
            case "kanzaki" -> "nana_wire_dome";
            case "acqua" -> "saint_water_guard";
            case "carissa" -> "curtana_interpose";
            case "knight_leader" -> "zero_thorns_parry";
            case "kinuhata" -> "nitrogen_armor";
            case "kakine" -> "dark_matter_screen";
            case "st_germain" -> "carbon_barrier";
            case "marian" -> "dainsleif_sheath_shock";
            default -> defender.skills().isEmpty() ? "vector_guard" : defender.skills().getFirst();
        };

        // Shield break: lock natural regeneration for 8s and open an overload window.
        if (before > 0f && after <= 0f) {
            defender.getPersistentData().putLong(HumNpc.NBT_SHIELD_BROKEN_UNTIL, now + 160L);
            if ("accelerator".equals(defender.characterId)
                    && defender.balanceStats().tier().rank <= RosterBalance.Tier.T3.rank) {
                defender.guardUntil = 0L;
            }
            defender.level().playSound(null, at.x, at.y, at.z, SoundEvents.GLASS_BREAK, SoundSource.HOSTILE, 0.9f, 1.15f);
            Payloads.cue(defender, cueSkill, Payloads.Cue.CANCEL, at, at, 1.5f);
            if (e.getSource().getEntity() instanceof ServerPlayer player) {
                sendPlayerHint(player, now, "§6破盾/失衡！攻击增伤");
            }
        } else if (absorbed >= Math.max(4.0f, defender.maxShield() * 0.02f)) {
            // Emit crisp tier-appropriate 3D shield/parry visual feedback when significant shield impact occurs
            Payloads.cue(defender, cueSkill, Payloads.Cue.PARRY, at, at,
                    Math.min(2.6f, 0.85f + defender.balanceStats().tier().rank * 0.22f));
        }
    }

    private static boolean sidestep(ServerLevel level, HumNpc defender, Entity attacker, double distance, int firstSide) {
        Vec3 from = defender.position();
        Vec3 forward = attacker == null ? defender.getLookAngle() : attacker.position().subtract(from);
        Vec3 side = forward.cross(new Vec3(0, 1, 0)).normalize().scale(distance);
        if (side.lengthSqr() < 1.0e-5) side = new Vec3(distance, 0, 0);

        for (int direction : new int[]{firstSide, -firstSide}) {
            Vec3 dest = CombatSkills.ground(level, from.add(side.scale(direction)));
            if (Math.abs(dest.y - from.y) > 1.05 || !Abilities.safeDestination(defender, dest)) continue;
            Vec3 travel = dest.subtract(from);
            var box = defender.getBoundingBox();
            if (!level.noCollision(defender, box.move(travel.scale(.25)))
                    || !level.noCollision(defender, box.move(travel.scale(.50)))
                    || !level.noCollision(defender, box.move(travel.scale(.75)))) continue;
            if (Abilities.teleport(defender, dest, false) && defender.position().distanceToSqr(from) >= .8) return true;
        }
        return false;
    }

    private static boolean payForSpectacle(HumNpc defender, LivingIncomingDamageEvent event, long now,
                                           long readyAt, int cooldown) {
        if (now < readyAt || isShieldZeroedByKnightLeader(defender, now)) return false;
        float cost = Math.max(1f, event.getAmount() * .25f);
        if (defender.shield() < cost) return false;
        defender.setShield(defender.shield() - cost);
        defender.getPersistentData().putLong(NBT_SPECTACLE_CD, now + cooldown);
        if (event.getSource().getDirectEntity() instanceof Projectile projectile) {
            PROJECTILE_INTERCEPTS.put(projectile, new ProjectileIntercept(defender.getUUID(), now, null));
        }
        return true;
    }

    static boolean interceptedAt(Projectile projectile, Entity target, long now) {
        var intercept = PROJECTILE_INTERCEPTS.get(projectile);
        return intercept != null && intercept.tick == now && intercept.target.equals(target.getUUID());
    }

    static boolean wasJustDeflectedBy(AbstractArrow arrow, HumNpc target, long now) {
        return arrow.getOwner() == target && (interceptedAt(arrow, target, now) || interceptedAt(arrow, target, now - 1));
    }

    static boolean arrowInterceptedThisTick(AbstractArrow arrow, long now) {
        var intercept = PROJECTILE_INTERCEPTS.get(arrow);
        return intercept != null && intercept.tick == now;
    }

    static void finishArrowDeflection(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof AbstractArrow arrow) || !(arrow.level() instanceof ServerLevel level)) return;
        var intercept = PROJECTILE_INTERCEPTS.get(arrow);
        if (intercept == null || intercept.motion == null) return;
        PROJECTILE_INTERCEPTS.put(arrow, new ProjectileIntercept(intercept.target, intercept.tick, null));
        // Vanilla reverses and slows an arrow after a canceled damage event. Restore the chosen outgoing motion.
        if (!arrow.isRemoved() && level.getGameTime() == intercept.tick && arrow.getOwner() instanceof HumNpc owner
                && intercept.target.equals(owner.getUUID())) {
            arrow.setDeltaMovement(intercept.motion);
            arrow.hasImpulse = true;
        }
    }

    private static void redirectProjectile(Projectile pr, HumNpc defender, Vec3 newDir, double speedMult) {
        double spd = Math.max(0.85, pr.getDeltaMovement().length() * speedMult);
        Vec3 motion = newDir.scale(spd);
        pr.setOwner(defender);
        pr.setDeltaMovement(motion);
        pr.hasImpulse = true;
        long now = defender.level().getGameTime();
        if (pr instanceof AbstractArrow && interceptedAt(pr, defender, now)) {
            PROJECTILE_INTERCEPTS.put(pr, new ProjectileIntercept(defender.getUUID(), now, motion));
        }
    }

    private ApexShieldPhenomenon() {}
}
