package cn.academy.biohum;

import static cn.academy.biohum.Payloads.Cue.*;

import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Authoritative server rules and substantive physical/spatial/causal mechanics for all 94 newly added rc9 skills
 * across T7..T1 (zero-downtime LawCadence starters, T7 cosmic domain skills, T6 abyss laws, and T5 conditional bursts).
 */
public final class Rc9CosmicArts {
    public static final String NBT_COFFIN_UNTIL = "BioHumCoffinUntil";
    public static final String NBT_COFFIN_HP = "BioHumCoffinHp";
    public static final String NBT_NO_JUMP_UNTIL = "BioHumNoJumpUntil";
    public static final String NBT_FUSE_SLOW_UNTIL = "BioHumFuseSlowUntil";
    public static final String NBT_MIMIR_VULN_UNTIL = "BioHumMimirVulnUntil";
    public static final String NBT_DAWN_ELEM_STACKS = "BioHumDawnElemStacks";
    public static final String NBT_MUT_SWALLOWED = "BioHumMutSwallowed";

    public static final Set<String> ALL_RC9_NEW_SKILLS = Set.of(
            "ib_precog_weave", "dragon_jaw_snap", "grimoire_feather_dart", "hymn_note_pulse",
            "vector_gravel_shot", "black_feather_shear", "angelic_feather_barrage", "queen_remote_pulse",
            "amaterasu_draw_slash", "othinus_bone_bolt_volley", "twilight_rune_bolt", "broken_spear_shock",
            "golden_thorn_lance", "rose_petal_needle", "iron_nail_salvo", "flashlight_nail_tele",
            "crystal_melt_burst", "nitrogen_heavy_blow", "primeval_feather_lance", "guts_shock_jab",
            "aim_prism_volley", "prosthetic_claw_shot", "hound_counter_protocol", "surgical_ice_blade",
            "cyborg_rail_snap", "archetype_suppress_pulse", "blasting_rod_tenfold", "platinum_feather_pulse",
            "aeon_gravity_crush", "solar_halo_sever", "necessarius_rune_bolt", "abyss_hair_lance",
            "qliphoth_shell_rupture", "aethyr_portal_barrage", "aurum_needle_volley", "constellation_ray",
            "folklore_charm_strike", "flamberge_arc_slash", "cross_gale_cutter", "suffocating_squall_ring",
            "flour_guillotine_wave", "priority_ground_sink", "gabriel_water_lance", "ascalon_shock_slash",
            "saint_tidal_charge", "crimson_cross_bolt", "papal_light_scepter", "symbolic_quad_bolt",
            "dimensional_shard_slash", "curtana_second_wave", "knight_gale_thrust", "pattern_zero_sever",
            "throne_void_pulse", "unexplained_spear_arc", "asgard_twilight_field", "sonic_maid_palm",
            "maid_cyclone_kick", "valkyrie_slash_arc", "gungnir_replica_toss", "lightning_jolt_slash",
            "mjolnir_overload_cleave", "dvergr_gold_hammer", "dainsleif_half_draw", "witch_mist_tendril",
            "shadow_step_approach", "vajra_palm_shock", "sutra_pillar_cage", "tectonic_clap_convergence",
            "linen_lash_cadence", "royal_coffin_seal", "inverted_styx_deluge", "sleeve_talisman_dart",
            "five_thunder_sky_pillar", "qiankun_furnace_dome", "card_soldier_march", "tea_party_gravity_flip",
            "elemental_triad_bolt", "astral_lotus_ward", "hermetic_pillar_bind", "lunar_sickle_bolt",
            "witch_moonfall_judgment", "succubus_lash_snap", "carnival_chain_tempest", "mercury_alembic_drop",
            "philosopher_elixir_surge", "hermes_cutlery_volley", "thrice_great_constellation",
            "vulture_shadow_thorn", "theban_eclipse_maelstrom", "hyacinth_silver_ray", "planetary_orbit_crush",
            "rotary_diamond_prism", "diamond_shard_volley", "charcoal_spear_forest"
    );

    public static boolean isZeroDowntimeStarter(String id) {
        return switch (id) {
            case "dragon_jaw_snap", "grimoire_feather_dart", "hymn_note_pulse", "vector_gravel_shot",
                 "black_feather_shear", "angelic_feather_barrage", "queen_remote_pulse", "amaterasu_draw_slash",
                 "othinus_bone_bolt_volley", "twilight_rune_bolt", "golden_thorn_lance", "rose_petal_needle",
                 "iron_nail_salvo", "flashlight_nail_tele", "crystal_melt_burst", "nitrogen_heavy_blow",
                 "primeval_feather_lance", "guts_shock_jab", "aim_prism_volley", "prosthetic_claw_shot",
                 "surgical_ice_blade", "cyborg_rail_snap", "archetype_suppress_pulse", "platinum_feather_pulse",
                 "necessarius_rune_bolt", "abyss_hair_lance", "aurum_needle_volley", "constellation_ray",
                 "folklore_charm_strike", "flamberge_arc_slash", "cross_gale_cutter", "flour_guillotine_wave",
                 "gabriel_water_lance", "ascalon_shock_slash", "crimson_cross_bolt", "papal_light_scepter",
                 "symbolic_quad_bolt", "dimensional_shard_slash", "curtana_second_wave", "knight_gale_thrust",
                 "throne_void_pulse", "sonic_maid_palm", "valkyrie_slash_arc", "lightning_jolt_slash",
                 "dvergr_gold_hammer", "witch_mist_tendril", "vajra_palm_shock", "linen_lash_cadence",
                 "sleeve_talisman_dart", "card_soldier_march", "elemental_triad_bolt", "lunar_sickle_bolt",
                 "succubus_lash_snap", "mercury_alembic_drop", "hermes_cutlery_volley", "vulture_shadow_thorn",
                 "hyacinth_silver_ray", "diamond_shard_volley" -> true;
            default -> false;
        };
    }

    static boolean allows(HumNpc npc, Skills.Skill skill, LivingEntity target, Vec3 aim) {
        if (!ALL_RC9_NEW_SKILLS.contains(skill.id())) return false;
        boolean hasTarget = target != null && npc.validTarget(target) && npc.distanceToSqr(target) <= skill.range() * skill.range();
        // Ollerus hitscan void / cross-cover arts & overhead cosmic skills do not require unobstructed raycast
        if (skill.id().equals("throne_void_pulse") || skill.id().equals("unexplained_spear_arc")
                || skill.id().equals("aethyr_portal_barrage") || skill.id().equals("five_thunder_sky_pillar")) {
            return hasTarget;
        }
        if (skill.target() == Skills.Target.OPTIONAL || skill.target() == Skills.Target.SELF || skill.target() == Skills.Target.POINT) {
            return true;
        }
        return hasTarget && (npc.hasLineOfSight(target) || npc.balanceStats().tier().rank >= 6);
    }

    static boolean apply(HumNpc npc, Skills.Skill skill, LivingEntity target, Vec3 at, Vec3 origin,
                         Vec3 direction, Vec3 side, UUID issuer, float scaledPower) {
        if (!ALL_RC9_NEW_SKILLS.contains(skill.id())) return false;
        var level = (ServerLevel) npc.level();
        long now = level.getGameTime();
        int time = Math.max(40, skill.duration());
        double r = Math.max(3.0, skill.radius());
        var data = npc.getPersistentData();

        // Apply Mimir's Eye vulnerability (+35% damage) if target is marked by Fading Othinus
        if (target != null && target.getPersistentData().getLong(NBT_MIMIR_VULN_UNTIL) > now) {
            scaledPower *= 1.35f;
        }

        switch (skill.id()) {
            // ==================== T7 TRUE MAGIC GODS ====================
            case "othinus_bone_bolt_volley" -> {
                for (int i = -2; i <= 2; i++) {
                    Vec3 skyFrom = origin.add(side.scale(i * 1.65)).add(0, 3.2 + Math.abs(i) * 0.45, 0);
                    Vec3 aimPt = at.add(side.scale(i * 0.75));
                    SkillTrajectory.directed(npc, skill, skyFrom, aimPt, skill.range(),
                            scaledPower * 0.42, issuer, true, null, true);
                }
                cue(npc, skill, IMPACT, at, at, 2.2f);
                return true;
            }
            case "vajra_palm_shock" -> {
                ApexArtsManager.startPriestDharmaRing(level, npc, npc.position(), 220);
                Vec3 floor = CombatSkills.ground(level, at);
                var corr = ObbSweep.Box3D.alongSegment(origin, at, 4.2, 3.6);
                for (var foe : ObbSweep.collect(level, LivingEntity.class, corr, e -> e != npc && npc.validTarget(e))) {
                    if (foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower)) {
                        CombatSkills.shove(foe, npc.position(), 1.55);
                        if (!foe.onGround()) {
                            foe.setDeltaMovement(foe.getDeltaMovement().x * 0.4, -0.85, foe.getDeltaMovement().z * 0.4);
                            foe.hurtMarked = true;
                        }
                    }
                }
                cue(npc, skill, BEAM, origin.add(0, 3.5, 0), at, 2.6f);
                field(npc, skill, floor, (float) r);
                return true;
            }
            case "sutra_pillar_cage" -> {
                ApexArtsManager.startPriestDharmaRing(level, npc, npc.position(), 240);
                Vec3 center = CombatSkills.ground(level, at);
                var src = WorldEffects.Source.of(npc, issuer);
                for (int i = 0; i < 6; i++) {
                    double ang = i * (Math.PI / 3.0);
                    double cos = Math.cos(ang), sin = Math.sin(ang);
                    Vec3 pPos = null;
                    for (double pillarRadius : new double[]{4.6, 5.8, 6.8}) {
                        Vec3 candidate = CombatSkills.ground(level, center.add(cos * pillarRadius, 0, sin * pillarRadius));
                        AABB column = new AABB(
                                candidate.x - 1.75, candidate.y - 0.7, candidate.z - 1.75,
                                candidate.x + 1.75, candidate.y + 4.3, candidate.z + 1.75);
                        if (level.getEntitiesOfClass(LivingEntity.class, column, LivingEntity::isAlive).isEmpty()) {
                            pPos = candidate;
                            break;
                        }
                    }
                    if (pPos == null) continue;
                    WorldEffects.area(level, src, pPos.add(0, 1.8, 0), 1.4, 2.5,
                            WorldEffects.Change.UPLIFT, scaledPower * 0.25, time);
                }
                for (var foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(r),
                        e -> e != npc && npc.validTarget(e))) {
                    foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, time, 2), npc);
                    foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower);
                }
                field(npc, skill, center, (float) r);
                return true;
            }
            case "tectonic_clap_convergence" -> {
                ApexArtsManager.startPriestDharmaRing(level, npc, npc.position(), 260);
                Vec3 center = CombatSkills.ground(level, at);
                var src = WorldEffects.Source.of(npc, issuer);
                for (int sideSign : new int[]{-1, 1}) {
                    Vec3 wallCenter = center.add(side.scale(sideSign * 6.5)).add(0, 2.5, 0);
                    WorldEffects.area(level, src, wallCenter, 3.2, 3.5, WorldEffects.Change.UPLIFT, scaledPower * 0.3, time);
                }
                for (var foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(r),
                        e -> e != npc && npc.validTarget(e))) {
                    Vec3 pinch = center.subtract(foe.position()).multiply(0.42, 0, 0.42);
                    foe.push(pinch.x, 0.22, pinch.z);
                    foe.hurtMarked = true;
                    // Substantive jump-dodge seismic shockwave: ground targets take full quake, airborne targets take half!
                    float quakeMult = foe.onGround() ? 1.30f : 0.55f;
                    foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower * quakeMult);
                }
                cue(npc, skill, IMPACT, center.add(0, 14.0, 0), center, (float) r);
                field(npc, skill, center, (float) r);
                return true;
            }
            case "linen_lash_cadence" -> {
                var whipArc = ObbSweep.Box3D.frontArc(npc.position().add(0, 1.0, 0), npc.castYaw(),
                        Math.min(36.0, skill.range()), 9.0, 3.6);
                for (var pr : ObbSweep.collect(level, Projectile.class, whipArc, p -> !p.onGround() && p.getOwner() != npc)) {
                    pr.discard();
                }
                int hit = 0;
                for (var foe : ObbSweep.collect(level, LivingEntity.class, whipArc, e -> e != npc && npc.validTarget(e))) {
                    if (foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower)) {
                        CombatSkills.shove(foe, npc.position(), 1.18);
                        hit++;
                    }
                }
                if (hit > 0) npc.addShield(npc.maxShield() * 0.06f, 1.25f);
                cue(npc, skill, BEAM, origin, at, 2.1f);
                return true;
            }
            case "royal_coffin_seal" -> {
                if (target == null) return false;
                // Seals target inside a 3.5s (70t) Golden Royal Coffin that allies can break early!
                target.getPersistentData().putLong(NBT_COFFIN_UNTIL, now + 70L);
                target.getPersistentData().putFloat(NBT_COFFIN_HP, Math.max(80f, scaledPower * 1.4f));
                target.setDeltaMovement(Vec3.ZERO);
                target.hurtMarked = true;
                if (target instanceof HumNpc foeNpc) foeNpc.interrupt();
                target.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower);
                field(npc, skill, target.position(), 4.5f);
                return true;
            }
            case "inverted_styx_deluge" -> {
                Vec3 center = CombatSkills.ground(level, target != null ? target.position() : npc.position());
                ApexArtsManager.startNephthysInvertedStyx(level, npc, center, r, time);
                npc.heal(npc.getMaxHealth() * 0.12f);
                npc.addShield(npc.maxShield() * 0.40f, 1.35f);
                double height = ApexArtsManager.STYX_HEIGHT;
                AABB zone = new AABB(center.x - r, center.y - .25, center.z - r, center.x + r, center.y + height, center.z + r);
                for (var foe : level.getEntitiesOfClass(LivingEntity.class, zone,
                        e -> e != npc && npc.validTarget(e) && ApexArtsManager.insideCylinder(center, e.position(), r, height))) {
                    foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower);
                    foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 90, 2), npc);
                }
                field(npc, skill, center, (float) r);
                return true;
            }
            case "sleeve_talisman_dart" -> {
                // Shrink-Earth ("缩地成寸") flank blink to target blindspot + 3 homing golden talismans
                ApexArtsManager.startNiangTreasures(level, npc, target);
                if (target != null && npc.distanceTo(target) > 7.5) {
                    Vec3 blindspot = CombatSkills.ground(level, target.position()
                            .subtract(Vec3.directionFromRotation(0, target.getYRot()).scale(5.2))
                            .add(side.scale((npc.tickCount & 1) == 0 ? 2.8 : -2.8)));
                    if (Abilities.safeDestination(npc, blindspot)) {
                        Vec3 prev = npc.position();
                        Abilities.teleport(npc, blindspot, false);
                        Payloads.cue(npc, skill.id(), MOVE, prev.add(0, 1.0, 0), blindspot.add(0, 1.0, 0), 1.8f);
                    }
                }
                Vec3 castFrom = npc.getEyePosition();
                for (int i = -1; i <= 1; i++) {
                    SkillTrajectory.directed(npc, skill, castFrom.add(side.scale(i * 0.45)), at,
                            skill.range(), scaledPower * 0.46, issuer, true, null, true);
                }
                return true;
            }
            case "five_thunder_sky_pillar" -> {
                Vec3 center = CombatSkills.ground(level, at);
                for (int i = 0; i < 5; i++) {
                    double ang = i * (2.0 * Math.PI / 5.0);
                    Vec3 strikePt = i == 0 ? center : center.add(Math.cos(ang) * 4.8, 0, Math.sin(ang) * 4.8);
                    cue(npc, skill, BEAM, strikePt.add(0, 34.0, 0), strikePt, 1.85f);
                }
                for (var foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(r),
                        e -> e != npc && npc.validTarget(e))) {
                    if (foe instanceof HumNpc foeNpc) foeNpc.setShield(Math.max(0f, foeNpc.shield() * 0.45f));
                    foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower);
                }
                field(npc, skill, center, (float) r);
                return true;
            }
            case "qiankun_furnace_dome" -> {
                Vec3 center = CombatSkills.ground(level, target != null ? target.position() : at);
                ApexArtsManager.startNiangQiankunFurnace(level, npc, center, r, time);
                double height = ApexArtsManager.FURNACE_HEIGHT;
                AABB zone = new AABB(center.x - r, center.y - .25, center.z - r, center.x + r, center.y + height, center.z + r);
                for (var foe : level.getEntitiesOfClass(LivingEntity.class, zone,
                        e -> e != npc && npc.validTarget(e) && ApexArtsManager.insideCylinder(center, e.position(), r, height))) {
                    foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower);
                    foe.igniteForSeconds(4);
                }
                field(npc, skill, center, (float) r);
                return true;
            }

            // ==================== T6 ABYSS / SECRET CHIEFS / TRANSCENDENTS ====================
            case "platinum_feather_pulse" -> {
                ApexArtsManager.startAiwassRefraction(level, npc, 22.0, 140);
                for (int i = -1; i <= 1; i++) {
                    SkillTrajectory.directed(npc, skill, origin.add(side.scale(i * 0.55)).add(0, 0.45, 0),
                            at.add(side.scale(i * 0.4)), skill.range(), scaledPower * 0.48, issuer, true, null, true);
                }
                return true;
            }
            case "aeon_gravity_crush" -> {
                Vec3 center = CombatSkills.ground(level, at);
                ApexArtsManager.startAiwassRefraction(level, npc, 26.0, time);
                for (var foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(r),
                        e -> e != npc && npc.validTarget(e))) {
                    foe.getPersistentData().putLong(NBT_NO_JUMP_UNTIL, now + time);
                    foe.setDeltaMovement(0, -0.95, 0);
                    foe.hurtMarked = true;
                    foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, time, 3), npc);
                    foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower);
                }
                field(npc, skill, center, (float) r);
                return true;
            }
            case "solar_halo_sever" -> {
                var edit = WorldEffects.Source.of(npc, issuer);
                for (int i = -2; i <= 2; i++) {
                    Vec3 rayDir = direction.yRot(i * 0.14f);
                    Vec3 end = origin.add(rayDir.scale(skill.range()));
                    var res = SkillTrajectory.directed(npc, skill, origin.add(0, 1.4, 0), end,
                            skill.range(), scaledPower * 0.45, issuer, true, WorldEffects.Change.SCORCH, true);
                    WorldEffects.area(level, edit, CombatSkills.ground(level, res.end()), 2.2, 1.0,
                            WorldEffects.Change.SCORCH, scaledPower * 0.2, time);
                }
                field(npc, skill, at, (float) r);
                return true;
            }
            case "abyss_hair_lance" -> {
                for (int i = -1; i <= 1; i++) {
                    SkillTrajectory.directed(npc, skill, origin.add(side.scale(i * 0.45)).add(0, 0.35, 0),
                            at, skill.range(), scaledPower * 0.46, issuer, true, null, true);
                }
                return true;
            }
            case "qliphoth_shell_rupture" -> {
                Vec3 center = CombatSkills.ground(level, at);
                for (var foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(r),
                        e -> e != npc && npc.validTarget(e))) {
                    Vec3 pull = center.subtract(foe.position()).multiply(0.45, 0.15, 0.45);
                    foe.push(pull.x, 0.25, pull.z);
                    foe.hurtMarked = true;
                    foe.igniteForSeconds(4);
                    foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower);
                }
                field(npc, skill, center, (float) r);
                return true;
            }
            case "aethyr_portal_barrage" -> {
                Vec3 center = CombatSkills.ground(level, at);
                for (int i = 0; i < 6; i++) {
                    double ang = i * (Math.PI / 3.0);
                    Vec3 drop = i == 0 ? center : center.add(Math.cos(ang) * 5.2, 0, Math.sin(ang) * 5.2);
                    cue(npc, skill, BEAM, drop.add(0, 26.0, 0), drop, 1.95f);
                }
                for (var pr : level.getEntitiesOfClass(Projectile.class, new AABB(center, center).inflate(r),
                        p -> !p.onGround() && p.getOwner() != npc)) {
                    pr.discard();
                }
                for (var foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(r),
                        e -> e != npc && npc.validTarget(e))) {
                    foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower);
                }
                field(npc, skill, center, (float) r);
                return true;
            }
            case "card_soldier_march" -> {
                var phalanx = ObbSweep.Box3D.alongSegment(npc.position().add(0, 1.0, 0), at, 4.4, 2.8);
                for (var foe : ObbSweep.collect(level, LivingEntity.class, phalanx, e -> e != npc && npc.validTarget(e))) {
                    if (foe.hurt(npc.damageSources().mobAttack(npc), scaledPower)) {
                        CombatSkills.shove(foe, npc.position(), 1.35);
                    }
                }
                cue(npc, skill, BEAM, origin, at, 2.0f);
                return true;
            }
            case "tea_party_gravity_flip" -> {
                Vec3 center = CombatSkills.ground(level, at);
                WorldEffects.region(level, center, r, WorldEffects.RegionKind.WONDERLAND, npc.getUUID(), time);
                for (var pr : level.getEntitiesOfClass(Projectile.class, new AABB(center, center).inflate(r),
                        p -> !p.onGround() && p.getOwner() != npc)) {
                    pr.setDeltaMovement(pr.getDeltaMovement().yRot(1.35f).add(0, 0.45, 0));
                    pr.hasImpulse = true;
                }
                for (var foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(r),
                        e -> e != npc && npc.validTarget(e))) {
                    foe.push(side.x * 1.15, 0.62, side.z * 1.15);
                    foe.hurtMarked = true;
                    foe.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 70, 0), npc);
                    foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower);
                }
                field(npc, skill, center, (float) r);
                return true;
            }
            case "elemental_triad_bolt" -> {
                for (int i = -1; i <= 1; i++) {
                    SkillTrajectory.directed(npc, skill, origin.add(side.scale(i * 0.42)), at,
                            skill.range(), scaledPower * 0.45, issuer, true, null, true);
                }
                return true;
            }
            case "astral_lotus_ward" -> {
                Vec3 center = npc.position();
                for (var rune : level.getEntitiesOfClass(RuneAnchor.class, npc.getBoundingBox().inflate(r),
                        rn -> rn.isAlive() && !npc.getUUID().equals(rn.creator))) rune.discard();
                for (var e : level.getEntitiesOfClass(LivingEntity.class, npc.getBoundingBox().inflate(r), LivingEntity::isAlive)) {
                    if (e == npc || npc.ally(e)) {
                        e.heal(Math.max(40f, e.getMaxHealth() * 0.14f));
                        if (e.getHealth() < e.getMaxHealth() * 0.45f) {
                            e.addEffect(new MobEffectInstance(MobEffects.LEVITATION, 28, 0), npc);
                            e.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 80, 0), npc);
                        }
                        if (e instanceof HumNpc allyNpc) allyNpc.addShield(allyNpc.maxShield() * 0.45f, 1.35f);
                    } else if (npc.validTarget(e)) {
                        if (e instanceof HumNpc foeNpc) foeNpc.setShield(Math.max(0f, foeNpc.shield() * 0.45f));
                        e.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower);
                    }
                }
                field(npc, skill, center, (float) r);
                return true;
            }
            case "hermetic_pillar_bind" -> {
                Vec3 center = CombatSkills.ground(level, at);
                WorldEffects.area(level, WorldEffects.Source.of(npc, issuer), center.add(0, 1.2, 0),
                        3.5, 2.2, WorldEffects.Change.FORM, scaledPower * 0.3, time);
                for (var foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(r),
                        e -> e != npc && npc.validTarget(e))) {
                    foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, time, 3), npc);
                    foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower);
                }
                field(npc, skill, center, (float) r);
                return true;
            }
            case "hyacinth_silver_ray" -> {
                SkillTrajectory.directed(npc, skill, origin, at, skill.range(), scaledPower,
                        issuer, true, WorldEffects.Change.SCORCH, true);
                return true;
            }
            case "planetary_orbit_crush" -> {
                Vec3 center = CombatSkills.ground(level, at);
                for (var foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(r),
                        e -> e != npc && npc.validTarget(e))) {
                    Vec3 pull = center.subtract(foe.position()).multiply(0.48, 0.12, 0.48);
                    foe.push(pull.x, -0.35, pull.z);
                    foe.hurtMarked = true;
                    foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower);
                }
                field(npc, skill, center, (float) r);
                return true;
            }
            case "rotary_diamond_prism" -> {
                Vec3 center = npc.position().add(0, 1.8, 0);
                var edit = WorldEffects.Source.of(npc, issuer);
                for (int i = 0; i < 12; i++) {
                    double ang = i * (Math.PI / 6.0) + (now * 0.08);
                    Vec3 dir = new Vec3(Math.cos(ang), -0.06, Math.sin(ang));
                    SkillTrajectory.directed(npc, skill, center, center.add(dir.scale(r)),
                            r, scaledPower * 0.55, issuer, true, WorldEffects.Change.SCORCH, true);
                }
                WorldEffects.area(level, edit, CombatSkills.ground(level, npc.position()), Math.min(12.0, r * 0.5),
                        1.0, WorldEffects.Change.SCORCH, scaledPower * 0.25, time);
                field(npc, skill, npc.position(), (float) r);
                return true;
            }

            // ==================== T5 TRANSCENDENTS / QUASI-MAGIC GODS ====================
            case "dragon_jaw_snap" -> {
                var corr = ObbSweep.Box3D.alongSegment(origin, at, 3.2, 2.8);
                for (var pr : ObbSweep.collect(level, Projectile.class, corr, p -> !p.onGround() && p.getOwner() != npc)) {
                    pr.discard();
                }
                for (var foe : ObbSweep.collect(level, LivingEntity.class, corr, e -> e != npc && npc.validTarget(e))) {
                    if (foe instanceof HumNpc foeNpc) foeNpc.setShield(Math.max(0f, foeNpc.shield() * 0.65f));
                    if (foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower)) {
                        CombatSkills.shove(foe, npc.position(), 1.25);
                    }
                }
                cue(npc, skill, BEAM, origin, at, 2.0f);
                return true;
            }
            case "twilight_rune_bolt" -> {
                if (target != null) target.getPersistentData().putLong(NBT_MIMIR_VULN_UNTIL, now + 120L);
                SkillTrajectory.directed(npc, skill, origin, at, skill.range(), scaledPower, issuer, true, null, true);
                return true;
            }
            case "broken_spear_shock" -> {
                for (var pr : level.getEntitiesOfClass(Projectile.class, npc.getBoundingBox().inflate(r),
                        p -> !p.onGround() && p.getOwner() != npc)) pr.discard();
                for (var foe : level.getEntitiesOfClass(LivingEntity.class, npc.getBoundingBox().inflate(r),
                        e -> e != npc && npc.validTarget(e))) {
                    if (foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower)) {
                        CombatSkills.shove(foe, npc.position(), 1.65);
                    }
                }
                field(npc, skill, npc.position(), (float) r);
                return true;
            }
            case "archetype_suppress_pulse" -> {
                if (npc.suspended()) npc.chamberSignal(1, 70);
                for (var e : level.getEntitiesOfClass(LivingEntity.class, npc.getBoundingBox().inflate(r), LivingEntity::isAlive)) {
                    if (e == npc || npc.ally(e)) {
                        if (e instanceof HumNpc allyNpc && allyNpc.profile().esper()) {
                            allyNpc.reduceCooldowns(24);
                            allyNpc.addShield(allyNpc.maxShield() * 0.18f, 1.25f);
                        }
                    } else if (npc.validTarget(e)) {
                        e.addEffect(new MobEffectInstance(MobEffects.GLOWING, time, 0), npc);
                        e.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower);
                    }
                }
                field(npc, skill, npc.position(), (float) r);
                return true;
            }
            case "blasting_rod_tenfold" -> {
                // Aleister's 10x Conceptual Amplification Cannon!
                // If target was marked by Spiritual Tripping or holds high-tier supernatural shield, shatters barrier!
                boolean tripped = target != null && CharacterArts.marked(npc, target);
                float mult = tripped ? 3.2f : 1.6f;
                if (target instanceof HumNpc foeNpc && (tripped || foeNpc.balanceStats().tier().rank >= 5)) {
                    ApexShieldPhenomenon.shatterConceptualDefenses(level, npc, foeNpc, skill.id(),
                            scaledPower * (tripped ? 1.5f : 0.65f));
                }
                SkillTrajectory.directed(npc, skill, origin, at, skill.range(), scaledPower * mult,
                        issuer, true, WorldEffects.Change.BREAK, true);
                field(npc, skill, at, (float) r);
                return true;
            }
            case "throne_void_pulse" -> {
                // Ollerus Unexplained Power: ZERO mid-segment projectile, instant spatial implosion at target!
                if (target == null) return false;
                Vec3 center = target.getBoundingBox().getCenter();
                if (target instanceof HumNpc foeNpc && !foeNpc.casting().isEmpty()) foeNpc.interrupt();
                if (target.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower)) {
                    Vec3 pull = center.subtract(target.position());
                    target.push(pull.x, 0.25, pull.z);
                    target.hurtMarked = true;
                }
                field(npc, skill, target.position(), 4.8f);
                return true;
            }
            case "unexplained_spear_arc" -> {
                if (target == null) return false;
                Vec3 center = target.getBoundingBox().getCenter();
                target.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower * 1.25f);
                cue(npc, skill, IMPACT, center.add(0, 6.0, 0), center, 2.8f);
                return true;
            }
            case "asgard_twilight_field" -> {
                Vec3 center = CombatSkills.ground(level, at);
                for (var foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(r),
                        e -> e != npc && npc.validTarget(e))) {
                    if (foe instanceof HumNpc foeNpc && !foeNpc.casting().isEmpty()) foeNpc.interrupt();
                    foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, time, 2), npc);
                    foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower);
                }
                field(npc, skill, center, (float) r);
                return true;
            }
            case "angelic_feather_barrage" -> {
                npc.spreadWings("white_wings", 100);
                ApexArtsManager.startWindDeflectZone(level, npc, npc.position(), 7.5, 60);
                for (int i = -2; i <= 2; i++) {
                    SkillTrajectory.directed(npc, skill, origin.add(side.scale(i * 0.65)).add(0, 0.85, 0),
                            at.add(side.scale(i * 0.45)), skill.range(), scaledPower * 0.38, issuer, true, null, true);
                }
                return true;
            }
            case "aim_prism_volley" -> {
                npc.spreadWings("fuse_wings", 100);
                if (target instanceof HumNpc foeNpc && !foeNpc.profile().esper()) {
                    foeNpc.getPersistentData().putLong(NBT_FUSE_SLOW_UNTIL, now + 120L);
                }
                for (int i = -1; i <= 1; i++) {
                    SkillTrajectory.directed(npc, skill, origin.add(side.scale(i * 0.5)).add(0, 0.6, 0),
                            at, skill.range(), scaledPower * 0.45, issuer, true, null, true);
                }
                return true;
            }
            case "golden_thorn_lance", "rose_petal_needle" -> {
                if (skill.id().equals("rose_petal_needle")) {
                    npc.addShield(npc.maxShield() * 0.12f, 1.25f);
                }
                for (int i = -1; i <= 1; i++) {
                    SkillTrajectory.directed(npc, skill, origin.add(side.scale(i * 0.35)),
                            at.add(side.scale(i * 0.5)), skill.range(), scaledPower * 0.45, issuer, true, null, true);
                }
                return true;
            }
            case "lunar_sickle_bolt", "witch_moonfall_judgment" -> {
                int deeds = Math.max(1, data.getInt("BioHumGoodDeeds"));
                float pactMult = skill.id().equals("witch_moonfall_judgment") ? (1.0f + deeds * 0.65f) : (deeds > 0 ? 1.5f : 1.0f);
                if (skill.id().equals("witch_moonfall_judgment")) {
                    Vec3 center = CombatSkills.ground(level, at);
                    for (int i = 0; i < 3; i++) {
                        double ang = i * (2.0 * Math.PI / 3.0);
                        Vec3 col = center.add(Math.cos(ang) * 3.2, 0, Math.sin(ang) * 3.2);
                        cue(npc, skill, BEAM, col.add(0, 24.0, 0), col, 2.0f * pactMult);
                    }
                    for (var foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(r),
                            e -> e != npc && npc.validTarget(e))) {
                        foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower * pactMult);
                    }
                    field(npc, skill, center, (float) r);
                } else {
                    SkillTrajectory.directed(npc, skill, origin, at, skill.range(), scaledPower * pactMult,
                            issuer, true, null, true);
                }
                return true;
            }
            case "succubus_lash_snap", "carnival_chain_tempest" -> {
                if (skill.id().equals("carnival_chain_tempest")) {
                    Vec3 center = CombatSkills.ground(level, at);
                    for (var foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(r),
                            e -> e != npc && npc.validTarget(e))) {
                        if (foe instanceof HumNpc foeNpc) foeNpc.setShield(Math.max(0f, foeNpc.shield() * 0.55f));
                        foe.setTicksFrozen(Math.max(foe.getTicksFrozen(), time));
                        foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, time, 2), npc);
                        foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower);
                    }
                    field(npc, skill, center, (float) r);
                } else {
                    SkillTrajectory.directed(npc, skill, origin, at, skill.range(), scaledPower, issuer, true, null, true);
                }
                return true;
            }
            case "mercury_alembic_drop", "philosopher_elixir_surge" -> {
                if (skill.id().equals("philosopher_elixir_surge")) {
                    for (var e : level.getEntitiesOfClass(LivingEntity.class, npc.getBoundingBox().inflate(r), LivingEntity::isAlive)) {
                        if (e == npc || npc.ally(e)) {
                            e.heal(Math.max(50f, e.getMaxHealth() * 0.22f));
                            e.clearFire();
                            e.removeEffect(MobEffects.POISON);
                            e.removeEffect(MobEffects.WITHER);
                            if (e instanceof HumNpc allyNpc) allyNpc.addShield(allyNpc.maxShield() * 0.55f, 1.35f);
                        } else if (npc.validTarget(e)) {
                            e.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower);
                        }
                    }
                    field(npc, skill, npc.position(), (float) r);
                } else {
                    SkillTrajectory.directed(npc, skill, origin, at, skill.range(), scaledPower, issuer, true, null, true);
                    field(npc, skill, at, 3.8f);
                }
                return true;
            }
            case "hermes_cutlery_volley", "thrice_great_constellation" -> {
                if (skill.id().equals("thrice_great_constellation")) {
                    Vec3 center = CombatSkills.ground(level, at);
                    for (var foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(r),
                            e -> e != npc && npc.validTarget(e))) {
                        foe.igniteForSeconds(4);
                        foe.push(0, 0.58, 0);
                        foe.hurtMarked = true;
                        foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower);
                    }
                    field(npc, skill, center, (float) r);
                } else {
                    for (int i = -1; i <= 1; i++) {
                        SkillTrajectory.directed(npc, skill, origin.add(side.scale(i * 0.4)), at,
                                skill.range(), scaledPower * 0.44, issuer, true, null, true);
                    }
                }
                return true;
            }
            case "vulture_shadow_thorn", "theban_eclipse_maelstrom" -> {
                int stacks = data.getInt(NBT_MUT_SWALLOWED);
                if (skill.id().equals("theban_eclipse_maelstrom")) {
                    float boost = 1.0f + Math.min(1.5f, stacks * 0.25f);
                    data.remove(NBT_MUT_SWALLOWED);
                    Vec3 center = CombatSkills.ground(level, at);
                    for (var foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(r),
                            e -> e != npc && npc.validTarget(e))) {
                        Vec3 drag = center.subtract(foe.position()).multiply(0.38, 0, 0.38);
                        foe.push(drag.x, -0.15, drag.z);
                        foe.hurtMarked = true;
                        foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, time, 2), npc);
                        foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower * boost);
                    }
                    field(npc, skill, center, (float) r);
                } else {
                    for (var pr : level.getEntitiesOfClass(Projectile.class, npc.getBoundingBox().inflate(6.0),
                            p -> !p.onGround() && p.getOwner() != npc)) {
                        pr.discard();
                        data.putInt(NBT_MUT_SWALLOWED, Math.min(6, stacks + 1));
                    }
                    SkillTrajectory.directed(npc, skill, origin, at, skill.range(), scaledPower, issuer, true, null, true);
                }
                return true;
            }

            // ==================== T1 CONCEPT BREAKERS ====================
            case "ib_precog_weave", "shadow_step_approach" -> {
                for (var pr : level.getEntitiesOfClass(Projectile.class, npc.getBoundingBox().inflate(5.5),
                        p -> !p.onGround() && p.getOwner() != npc)) {
                    pr.discard();
                }
                EncounterDomainManager.get(level).dispelNear(level, npc.position(), 8.5);
                Vec3 start = npc.position();
                Vec3 goal = target != null
                        ? CombatSkills.ground(level, target.position().subtract(direction.scale(1.6)).add(side.scale(0.9)))
                        : CombatSkills.ground(level, start.add(direction.scale(7.5)));
                if (Abilities.safeDestination(npc, goal)) {
                    Abilities.teleport(npc, goal, false);
                }
                npc.guardUntil = now + 38L;
                npc.parryUntil = now + 26L;
                npc.addShield(npc.maxShield() * 0.40f, 1.35f);
                Payloads.cue(npc, skill.id(), MOVE, start.add(0, 0.9, 0), npc.position().add(0, 0.9, 0), 1.5f);
                if (target != null && npc.distanceTo(target) <= 3.6) {
                    if (target instanceof HumNpc foeNpc && npc.characterId.equals("touma")) {
                        ApexShieldPhenomenon.shatterConceptualDefenses(level, npc, foeNpc, "imagine_breaker", 0f);
                    }
                    target.hurt(npc.damageSources().mobAttack(npc), scaledPower);
                }
                return true;
            }

            // ==================== T4..T2 TACTICAL & SAINT SKILLS ====================
            case "hound_counter_protocol" -> {
                npc.parryUntil = now + 28L;
                if (target != null) {
                    Vec3 step = CombatSkills.ground(level, target.position().subtract(direction.scale(1.8)));
                    if (Abilities.safeDestination(npc, step)) Abilities.teleport(npc, step, false);
                    var feintSrc = new DamageSource(
                            level.registryAccess().registryOrThrow(Registries.DAMAGE_TYPE)
                                    .getHolderOrThrow(RosterMove.FEINT), npc);
                    if (target.hurt(feintSrc, scaledPower)) {
                        CombatSkills.shove(target, npc.position(), 1.2);
                    }
                }
                cue(npc, skill, BEAM, origin, at, 1.4f);
                return true;
            }
            case "pattern_zero_sever" -> {
                if (target == null) return false;
                if (target instanceof HumNpc foeNpc) {
                    // Knight Leader's Defensive Power Zero: disables enemy shield absorption for 3s (60t)!
                    foeNpc.getPersistentData().putLong(ApexShieldPhenomenon.NBT_PATTERN_ZERO_UNTIL, now + 60L);
                }
                if (target.hurt(npc.damageSources().mobAttack(npc), scaledPower)) {
                    CombatSkills.shove(target, npc.position(), 1.25);
                }
                cue(npc, skill, BEAM, origin, at, 1.8f);
                return true;
            }
            case "suffocating_squall_ring" -> {
                ApexArtsManager.startWindDeflectZone(level, npc, npc.position(), r, time);
                for (var foe : level.getEntitiesOfClass(LivingEntity.class, npc.getBoundingBox().inflate(r),
                        e -> e != npc && npc.validTarget(e))) {
                    foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, time, 2), npc);
                    foe.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0), npc);
                    CombatSkills.shove(foe, npc.position(), 1.55);
                    foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower);
                }
                field(npc, skill, npc.position(), (float) r);
                return true;
            }
            case "priority_ground_sink" -> {
                Vec3 center = CombatSkills.ground(level, at);
                WorldEffects.area(level, WorldEffects.Source.of(npc, issuer), center.add(0, -0.5, 0),
                        Math.min(5.0, r * 0.55), 1.5, WorldEffects.Change.BREAK, scaledPower * 0.25, time);
                for (var foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(r),
                        e -> e != npc && npc.validTarget(e))) {
                    foe.setDeltaMovement(0, -0.65, 0);
                    foe.hurtMarked = true;
                    foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, time, 3), npc);
                    foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower);
                }
                field(npc, skill, center, (float) r);
                return true;
            }
            case "saint_tidal_charge" -> {
                Vec3 land = CombatSkills.ground(level, at.subtract(direction.scale(1.8)));
                if (Abilities.safeDestination(npc, land)) Abilities.teleport(npc, land, false);
                var corr = ObbSweep.Box3D.alongSegment(origin, at, 3.4, 2.6);
                for (var foe : ObbSweep.collect(level, LivingEntity.class, corr, e -> e != npc && npc.validTarget(e))) {
                    float mult = (foe instanceof Construct || foe instanceof FlameFamiliar) ? 2.0f : 1.0f;
                    if (foe.hurt(npc.damageSources().mobAttack(npc), scaledPower * mult)) {
                        CombatSkills.shove(foe, npc.position(), 1.5);
                    }
                }
                cue(npc, skill, BEAM, origin, at, 1.9f);
                return true;
            }
            case "symbolic_quad_bolt" -> {
                SkillTrajectory.directed(npc, skill, origin, at, skill.range(), scaledPower, issuer, true, null, true);
                if (target != null) {
                    int st = target.getPersistentData().getInt(NBT_DAWN_ELEM_STACKS) + 1;
                    if (st >= 4) {
                        target.getPersistentData().remove(NBT_DAWN_ELEM_STACKS);
                        target.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower * 1.85f);
                        field(npc, skill, target.position(), 5.2f);
                    } else {
                        target.getPersistentData().putInt(NBT_DAWN_ELEM_STACKS, st);
                    }
                }
                return true;
            }
            case "maid_cyclone_kick" -> {
                for (var foe : level.getEntitiesOfClass(LivingEntity.class, npc.getBoundingBox().inflate(r),
                        e -> e != npc && npc.validTarget(e))) {
                    if (foe instanceof HumNpc foeNpc && !foeNpc.casting().isEmpty()) foeNpc.interrupt();
                    if (foe.hurt(npc.damageSources().mobAttack(npc), scaledPower)) {
                        foe.push(0, 0.65, 0);
                        foe.hurtMarked = true;
                    }
                }
                field(npc, skill, npc.position(), (float) r);
                return true;
            }
            case "gungnir_replica_toss", "mjolnir_overload_cleave" -> {
                SkillTrajectory.directed(npc, skill, origin.add(0, 1.2, 0), at, skill.range(),
                        scaledPower, issuer, true, WorldEffects.Change.BREAK, true);
                if (target instanceof HumNpc foeNpc) foeNpc.setShield(Math.max(0f, foeNpc.shield() * 0.55f));
                field(npc, skill, at, (float) r);
                return true;
            }
            case "dainsleif_half_draw" -> {
                for (var pr : level.getEntitiesOfClass(Projectile.class, npc.getBoundingBox().inflate(r),
                        p -> !p.onGround() && p.getOwner() != npc)) pr.discard();
                for (var foe : level.getEntitiesOfClass(LivingEntity.class, npc.getBoundingBox().inflate(r),
                        e -> e != npc && npc.validTarget(e))) {
                    if (foe instanceof HumNpc foeNpc) foeNpc.setShield(Math.max(0f, foeNpc.shield() * 0.45f));
                    foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, time, 3), npc);
                    foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower);
                }
                field(npc, skill, npc.position(), (float) r);
                return true;
            }
            case "charcoal_spear_forest" -> {
                Vec3 center = CombatSkills.ground(level, at);
                WorldEffects.area(level, WorldEffects.Source.of(npc, issuer), center.add(0, 0.8, 0),
                        Math.min(5.5, r * 0.55), 1.6, WorldEffects.Change.CARBON, scaledPower * 0.3, time);
                for (var foe : level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(r),
                        e -> e != npc && npc.validTarget(e))) {
                    foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, time, 2), npc);
                    foe.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower);
                }
                field(npc, skill, center, (float) r);
                return true;
            }
            case "flashlight_nail_tele" -> {
                // Musujime 11D coordinate pin: teleports steel nails directly past front shield orientation!
                if (target == null) return false;
                target.hurt(npc.damageSources().indirectMagic(npc, npc), scaledPower);
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 45, 1), npc);
                cue(npc, skill, IMPACT, origin, target.getBoundingBox().getCenter(), 1.25f);
                return true;
            }
            case "nitrogen_heavy_blow", "guts_shock_jab" -> {
                if (skill.id().equals("nitrogen_heavy_blow")) npc.addShield(npc.maxShield() * 0.18f, 1.2f);
                var box = ObbSweep.Box3D.alongSegment(origin, at, 2.6, 2.2);
                for (var foe : ObbSweep.collect(level, LivingEntity.class, box, e -> e != npc && npc.validTarget(e))) {
                    if (foe.hurt(npc.damageSources().mobAttack(npc), scaledPower)) {
                        CombatSkills.shove(foe, npc.position(), 1.3);
                    }
                }
                cue(npc, skill, BEAM, origin, at, 1.5f);
                return true;
            }
            default -> {
                // Standard zero-downtime LawCadence sculpted beam / arc / sigil starter
                if (skill.id().equals("crystal_melt_burst")) {
                    // Mugino wounded overload: trades 4% current shield for +35% piercing beam power
                    if (npc.shield() > npc.maxShield() * 0.1f) {
                        npc.setShield(npc.shield() - npc.maxShield() * 0.04f);
                        scaledPower *= 1.35f;
                    }
                }
                if (skill.id().equals("queen_remote_pulse") && target instanceof HumNpc foeNpc) {
                    foeNpc.setShield(Math.max(0f, foeNpc.shield() - scaledPower * 0.85f));
                }
                if (skill.id().equals("hymn_note_pulse") && target instanceof HumNpc foeNpc && !foeNpc.casting().isEmpty()) {
                    foeNpc.interrupt();
                }
                if (skill.id().equals("cross_gale_cutter")) {
                    ApexArtsManager.startWindDeflectZone(level, npc, origin.lerp(at, 0.5), 5.5, 45);
                }
                SkillTrajectory.directed(npc, skill, origin, at, skill.range(), scaledPower,
                        issuer, true, null, true);
                return true;
            }
        }
    }

    private static void field(HumNpc npc, Skills.Skill skill, Vec3 at, float size) {
        Payloads.cue(npc, skill.id(), FIELD, at, at, size);
    }

    private static void cue(HumNpc npc, Skills.Skill skill, Payloads.Cue type, Vec3 from, Vec3 to, float size) {
        Payloads.cue(npc, skill.id(), type, from, to, size);
    }

    private Rc9CosmicArts() {}
}
