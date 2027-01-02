package cn.academy.biohum;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;

/**
 * Combat AI 2.0 (rc9):
 * 1. Unlocks all previously hardcoded 0-score ultimates (gungnir, bethlehem_star, iron_sand_colossus,
 *    vector_building_throw, electro_magnetic_dash, magnetism, wonderland_corridor, adikalika).
 * 2. Integrates substantive sight occlusion (Komoe chalk dust, medical smoke, flashbang, camera flash),
 *    Measure Heart distance distortion, and Ransuu hallucination phantom retargeting.
 * 3. Adds 3D airborne hover navigation in Movement.move() for winged/levitating phases (White/Black Wings, FUSE, Kakine).
 * 4. Routes Concept Breakers (Touma, Kamizato) toward active ritual anchors & reverse-flow tributaries.
 * 5. Scores all 94 new rc9 skills (including 18-22t LawCadence starters) so high-tier phases maintain 0 downtime.
 */
final class CombatTactics {
    private static final String RESUPPLY_AT = "BioHumResupplyAt";
    private record Token(long expireTick, boolean heavyHighTier) {}
    private static final Map<UUID, Map<UUID, Token>> ATTACK_TOKENS = new HashMap<>();

    @EventBusSubscriber(modid = BioHum.ID)
    public static final class TokenEvents {
        @SubscribeEvent
        public static void onServerStopping(ServerStoppingEvent event) {
            ATTACK_TOKENS.clear();
        }
        @SubscribeEvent
        public static void onLevelUnload(LevelEvent.Unload event) {
            if (event.getLevel() instanceof ServerLevel) {
                ATTACK_TOKENS.clear();
            }
        }
        @SubscribeEvent
        public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
            ATTACK_TOKENS.remove(event.getEntity().getUUID());
        }
    }

    private static void pruneTokens(UUID targetId, long now) {
        var map = ATTACK_TOKENS.get(targetId);
        if (map == null) return;
        map.values().removeIf(tok -> tok.expireTick <= now);
        if (map.isEmpty()) ATTACK_TOKENS.remove(targetId);
    }

    static void releaseAttackToken(HumNpc npc) {
        if (npc == null) return;
        UUID id = npc.getUUID();
        ATTACK_TOKENS.entrySet().removeIf(entry -> {
            entry.getValue().remove(id);
            return entry.getValue().isEmpty();
        });
    }

    static boolean hasActiveAttackToken(HumNpc npc, LivingEntity target, long now) {
        if (!(target instanceof ServerPlayer)) return true;
        pruneTokens(target.getUUID(), now);
        var map = ATTACK_TOKENS.get(target.getUUID());
        return map != null && map.containsKey(npc.getUUID());
    }

    private static boolean requiresAttackToken(LivingEntity target, Skills.Skill skill) {
        return target instanceof ServerPlayer && skill != null && skill.combat()
                && (skill.range() > 4.5 || skill.power() >= 18.0);
    }

    private static boolean tryAcquireAttackToken(HumNpc npc, LivingEntity target, Skills.Skill skill, long now) {
        if (!requiresAttackToken(target, skill)) return true;
        UUID targetId = target.getUUID();
        pruneTokens(targetId, now);
        var map = ATTACK_TOKENS.computeIfAbsent(targetId, k -> new HashMap<>());
        boolean isHeavyT5 = npc.balanceStats().tier().rank >= 5 && skill.power() >= 18.0;
        long expire = now + Math.max(24L, skill.windup() + skill.recovery() + 6L);
        if (map.containsKey(npc.getUUID())) {
            map.put(npc.getUUID(), new Token(expire, isHeavyT5));
            return true;
        }
        boolean hasHeavyT5 = map.values().stream().anyMatch(Token::heavyHighTier);
        int maxAllowed = (hasHeavyT5 || isHeavyT5) ? 1 : 2;
        if (map.size() >= maxAllowed) return false;
        map.put(npc.getUUID(), new Token(expire, isHeavyT5));
        return true;
    }

    private static final Set<String> UTILITY = Set.of(
            "material_body", "saint_mercy", "aim_track", "teleport_rescue", "white_wing_flight",
            "guts_guard", "protect_takitsubo", "frog_doctor_care", "komoe_first_aid", "komoe_lesson",
            "komoe_chalk_guard", "bat_home_run_deflect", "nana_wire_dome", "seven_walled_tomb",
            "alice_door_bridge", "artificial_halo_suppression", "bain_marie_transmute", "secret_chief_command",
            "theosophy_earth_cradle", "aiwass_manifest", "nephthys_tears", "immortal_talisman",
            "delusion_decoy_toss", "cleaner_spin_trip", "occult_souvenir_charm", "gentle_scold_calm",
            "defibrillator_shock", "board_tactical_veto", "flaw_expose_shot", "church_sanctuary_hymn",
            "understander_dodge_cue", "network_shield_link", "iron_forehead_guard", "miko_purify_barrier",
            "camera_flash_blind", "coin_bag_cushion", "royal_decoy_dispatch", "mercy_teleport_escape",
            "inverted_styx_deluge", "qiankun_furnace_dome", "astral_lotus_ward", "philosopher_elixir_surge",
            "archetype_suppress_pulse", "aradia_aid", "bethlehem_star", "wonderland_link", "adikalika"
    );
    private static final Set<String> SUPPORT_DEVICES = Set.of(
            "judgment_report", "network_triage", "enshuu_guidance", "ransuu_burst", "byouri_switch",
            "coin_ladder", "immortal_talisman", "komoe_lesson"
    );
    private static final Set<String> ALLOW_DEFENSIVE_RANGE = Set.of(
            "imagine_breaker", "cover", "vector_guard", "bat_home_run_deflect", "nana_wire_dome",
            "komoe_chalk_guard", "seven_walled_tomb", "zero_thorns_parry", "succubus_tail_parry",
            "shadow_swallow_counter", "bandage_divide_storm", "bain_marie_transmute",
            "artificial_halo_suppression", "steward_spatial_tray", "pattern_read_parry",
            "sanctuary_feather_wall", "fairytale_mirror_ward", "dawn_symbolic_shield",
            "dainsleif_sheath_shock", "wheel_barricade_slam", "papal_sanctuary_repel",
            "occult_souvenir_charm", "network_shield_link", "iron_forehead_guard", "cleaner_spin_trip",
            "ib_precog_weave", "shadow_step_approach", "broken_spear_shock", "suffocating_squall_ring",
            "dainsleif_half_draw", "inverted_styx_deluge", "astral_lotus_ward", "philosopher_elixir_surge",
            "rotary_diamond_prism", "archetype_suppress_pulse"
    );
    private static final Set<String> WIDE = Set.of(
            "wind_plasma", "meltdowner_scatter", "meltdowner_sweep", "curtana_slice", "railgun",
            "yuisen", "iron_sand_whip_sweep", "dragon_eight_jaw_cage", "holy_right_cleave_sky",
            "magick_flaming_sword", "horus_aeon_refraction", "white_wing_halo_lance",
            "solar_halo_sever", "rotary_diamond_prism", "blasting_rod_tenfold"
    );
    private static final Set<String> TERRAIN = Set.of(
            "railgun", "wind_plasma", "meltdowner", "meltdowner_sweep", "wounded_beam",
            "meltdowner_scatter", "vector_building_throw", "iron_sand_lash", "iron_sand_colossus",
            "yuisen", "curtana_slice", "black_wings", "white_wings"
    );

    private record Choice(Skills.Skill skill, LivingEntity target, Vec3 point, double score) {}
    private record Situation(HumNpc npc, LivingEntity enemy, ServerLevel world, double range,
                             boolean sight, Skills.Skill enemyCast, boolean projectile,
                             int enemies, LivingEntity support, Vec3 priorityBreakPoint) {
        boolean low() { return npc.getHealth() < npc.getMaxHealth() * 0.55f; }
        boolean attacking() { return CharacterArts.threatenedBy(npc, enemy); }
        boolean remote() { return projectile || enemy instanceof RangedAttackMob || enemyCast != null && enemyCast.range() > 6; }
        boolean air() { return !enemy.onGround() && enemy.getBoundingBox().minY > npc.getY() + 1.65 * npc.phaseScale(); }
    }

    static void replenish(HumNpc npc, long now) {
        if (npc.controlled() || !npc.getOffhandItem().isEmpty()) {
            npc.getPersistentData().remove(RESUPPLY_AT);
            return;
        }
        String character = npc.characterId;
        if (!character.equals("mikoto") && !character.equals("mugino") && !character.equals("aureolus")
                && !character.equals("fiamma") && !character.equals("lidvia")) return;
        long ready = npc.getPersistentData().getLong(RESUPPLY_AT);
        if (ready == 0L) {
            npc.getPersistentData().putLong(RESUPPLY_AT, now + 100L);
            return;
        }
        if (now < ready || !npc.technique().isEmpty() || !npc.casting().isEmpty()) return;
        ItemStack medium = switch (character) {
            case "mikoto" -> new ItemStack(Items.IRON_NUGGET, 12);
            case "mugino" -> new ItemStack(Items.AMETHYST_SHARD, 4);
            case "aureolus" -> new ItemStack(Items.GOLD_NUGGET, 6);
            default -> new ItemStack(BioHum.RELIC.get());
        };
        npc.setItemSlot(EquipmentSlot.OFFHAND, medium);
        npc.getPersistentData().remove(RESUPPLY_AT);
    }

    static boolean visibleMeleeThreat(HumNpc npc, LivingEntity enemy) {
        return enemy instanceof ServerPlayer player && player.swinging && player.swingTime >= 2
                && player.distanceToSqr(npc) <= 3.5 * 3.5 && directedAt(player, npc, .65)
                && npc.hasLineOfSight(player)
                && !ApexArtsManager.isSightOccluded(player.serverLevel(), npc, player);
    }

    static boolean visibleRangedThreat(HumNpc npc, ServerPlayer player) {
        if (!npc.hasLineOfSight(player) || !directedAt(player, npc, .80)
                || ApexArtsManager.isSightOccluded(player.serverLevel(), npc, player)) return false;
        var use = player.getUseItem().getUseAnimation();
        return (player.getTicksUsingItem() >= 4 && (use == UseAnim.BOW || use == UseAnim.CROSSBOW || use == UseAnim.SPEAR))
                || playerCast(player) != null;
    }

    private static Skills.Skill playerCast(ServerPlayer player) {
        return AcademyCombatBridge.observedCharge(player);
    }

    private static boolean directedAt(LivingEntity observer, LivingEntity target, double alignment) {
        Vec3 delta = target.getBoundingBox().getCenter().subtract(observer.getEyePosition());
        return delta.lengthSqr() <= 1.0e-5 || observer.getLookAngle().dot(delta.normalize()) >= alignment;
    }

    private static double aidPriority(HumNpc npc, LivingEntity threat, LivingEntity ally) {
        double missingHealth = 1.0 - ally.getHealth() / ally.getMaxHealth();
        double missingShield = ally instanceof HumNpc other && other.maxShield() > 0
                ? 1.0 - other.shield() / other.maxShield() : 0;
        double urgency = Math.max(missingHealth, missingShield * 0.65);
        if (ally.isOnFire() || ally.hasEffect(MobEffects.POISON) || ally.hasEffect(MobEffects.WITHER)) urgency += .25;
        if (urgency < .28 || !npc.hasLineOfSight(ally)) return Double.NEGATIVE_INFINITY;
        boolean underPressure = threat.distanceToSqr(ally) < 6 * 6 && threat.hasLineOfSight(ally);
        return urgency + (underPressure ? .18 : 0) - npc.distanceTo(ally) * .011;
    }

    static boolean choose(HumNpc npc, LivingEntity enemy) {
        var level = (ServerLevel) npc.level();
        if (npc.controlled()) return false;
        long now = level.getGameTime();

        if (visibleMeleeThreat(npc, enemy) && CloseCombat.guard(npc, enemy)) {
            return true;
        }

        if (npc.riposteUntil > now && npc.characterId.equals("kanzaki") && CloseCombat.react(npc, enemy)) return true;
        if (enemy instanceof HumNpc other && npc.distanceTo(enemy) < 3.5 && CloseCombat.incoming(npc, other)
                && CloseCombat.guard(npc, enemy)) return true;

        boolean shot = !level.getEntitiesOfClass(Projectile.class, npc.getBoundingBox().inflate(10), p -> {
            if (p.getOwner() == npc || p.getOwner() != null && npc.ally(p.getOwner()) || p.onGround()) return false;
            var v = p.getDeltaMovement();
            if (v.lengthSqr() < 0.024) return false;
            var toward = npc.getBoundingBox().getCenter().subtract(p.position());
            var closest = p.position().add(v.scale(Math.clamp(toward.dot(v) / v.lengthSqr(), 0, 10)));
            return npc.getBoundingBox().inflate(1.25).contains(closest)
                    && SkillTrajectory.surface(level, p.position(), closest).block() == null;
        }).isEmpty();

        if (!WorldEffects.inWorld(level, enemy.blockPosition())) return false;

        int enemies = level.getEntitiesOfClass(LivingEntity.class, enemy.getBoundingBox().inflate(6),
                other -> npc.validTarget(other) && (other == enemy
                        || other instanceof Mob mob && (mob.getTarget() == npc || npc.owner() != null && mob.getTarget() == npc.owner())
                        || other instanceof ServerPlayer && CharacterArts.threatenedBy(npc, other))).size();
        LivingEntity support = null;
        double aidScore = Double.NEGATIVE_INFINITY;
        for (var ally : level.getEntitiesOfClass(LivingEntity.class, npc.getBoundingBox().inflate(24),
                other -> other != npc && other.isAlive() && npc.ally(other)
                        && (other instanceof HumNpc || other instanceof ServerPlayer p && !p.isSpectator()))) {
            double priority = aidPriority(npc, enemy, ally);
            if (priority > aidScore) {
                support = ally;
                aidScore = priority;
            }
        }

        // Substantive AI Sight Occlusion (Komoe chalk, medical smoke, flashbang) & Measure Heart Range Distortion
        boolean rawSight = npc.hasLineOfSight(enemy) && !ApexArtsManager.isSightOccluded(level, npc, enemy);
        double perceivedRange = npc.distanceTo(enemy);
        if (npc.getPersistentData().getLong("BioHumAffinityUntil") > now) {
            perceivedRange = Math.max(0.5, perceivedRange - 3.2);
        }

        Vec3 breakPoint = (npc.characterId.equals("touma") || npc.characterId.equals("kamizato"))
                ? ApexArtsManager.findPriorityBreakPoint(level, npc) : null;

        boolean enemyRangedGesture = rawSight && enemy instanceof ServerPlayer player && visibleRangedThreat(npc, player);
        Skills.Skill enemyCast = !rawSight ? null : enemy instanceof HumNpc other ? Skills.get(other.casting())
                : enemyRangedGesture && enemy instanceof ServerPlayer player ? playerCast(player) : null;
        var s = new Situation(npc, enemy, level, perceivedRange, rawSight, enemyCast,
                shot || enemyRangedGesture, enemies, support, breakPoint);

        if (npc.characterId.equals("othinus") && npc.phaseId().equals("nt09_magic_god")
                && OthinusRewrite.get(level).phase() == null
                && s.sight && s.range >= 5.5 && s.range <= 26.0
                && EncounterDomainManager.get(level).canCastOthinus(level, npc, false)) {
            Vec3 forward = enemy.position().subtract(npc.position()).multiply(1, 0, 1);
            var landmarks = EncounterDomainManager.resolveLandmarks(level, npc.blockPosition(), forward);
            EncounterDomainManager.get(level).startOthinusDomain(level, npc.getUUID(), null, landmarks);
            npc.getPersistentData().putString("BioHumAiSkill", "othinus_phase_domain");
            npc.getPersistentData().putLong("BioHumAiSkillAt", now);
            return true;
        }

        int occludedTicks = CombatDomainContext.occludedTicks(npc);
        boolean antiWallCamp = !rawSight && occludedTicks >= CombatDomainContext.OCCLUDED_REPOSITION_THRESHOLD;
        if (antiWallCamp && CombatDomainContext.forceRepositionIfOccluded(npc)) {
            npc.getPersistentData().putString("BioHumAiSkill", "domain_reposition");
            npc.getPersistentData().putLong("BioHumAiSkillAt", now);
            return true;
        }

        // Ransuu Neuro-Hallucination Phantom Offset: confused NPCs aim at displaced phantom coordinates!
        boolean hallucinating = npc.hasEffect(net.minecraft.world.effect.MobEffects.CONFUSION);

        var choices = new ArrayList<Choice>();
        for (String id : npc.skills()) {
            var skill = Skills.get(id);
            if (skill == null || npc.readyAt(id) > now) continue;
            if (npc.suspended() && !id.equals("aleister_interlock") && !id.equals("archetype_suppress_pulse") && !id.equals("blasting_rod")) continue;
            if (!skill.combat() && !UTILITY.contains(id) && !supportAction(skill)) continue;
            if (antiWallCamp && !isRepositionSkill(skill)) continue;
            if (s.air() && requiresGround(skill)) continue;
            if (CloseCombat.isAttack(skill) && !id.equals("imagine_breaker") && !CloseCombat.canReach(npc, enemy, skill)) continue;

            double score = score(s, skill);
            if (score <= 0) continue;

            LivingEntity target = switch (skill.target()) {
                case SELF, POINT -> null;
                case ALLY -> support != null ? support : (skill.action() == Skills.Action.HEAL && s.low() ? npc : null);
                case OPTIONAL -> skill.action() == Skills.Action.HEAL ? (support != null ? support : npc) : enemy;
                default -> enemy;
            };

            Vec3 point = hallucinating ? enemy.position().add(3.8, 0, -3.4) : breakPoint;
            if (skill.target() == Skills.Target.POINT) {
                if (!s.sight && skill.action() != Skills.Action.ROUTE && (antiWallCamp || npc.balanceStats().tier().rank < 6)) continue;
                if (skill.action() != Skills.Action.ROUTE && s.range > skill.range()) continue;
                point = skill.action() == Skills.Action.ROUTE ? evacuation(npc, enemy) : enemy.position();
                if (point == null) continue;
                if (id.equals("rune_relay")) {
                    var side = enemy.position().subtract(npc.position()).cross(new Vec3(0, 1, 0)).normalize();
                    point = npc.position().add(side.scale(3));
                }
            }
            if (target != null && target != support && target != npc && s.range > skill.range()
                    && !ALLOW_DEFENSIVE_RANGE.contains(id)) continue;
            boolean beam = target == enemy && CombatSkills.acceptsBeamLead(skill);
            boolean ground = isLiveGroundSkill(skill);
            if (!hallucinating && (beam || ground)) {
                Vec3 center = enemy.getBoundingBox().getCenter();
                if (!s.sight || !clearRay(level, npc.getEyePosition(), center)) continue;
                // Do not freeze a static aim point at cast start; HumNpc tracks live until the final 4-6 tick lock window.
                if (beam) point = null;
            }
            if (TERRAIN.contains(id) && !clearFriendlies(s, skill, point)) continue;
            if (skill.action() != Skills.Action.LEGACY && skill.action() != Skills.Action.CLOSE
                    && !CombatSkills.available(npc, skill, target, point)) continue;
            score += tacticalAdjustment(s, skill, target, now);
            if (score > 0) choices.add(new Choice(skill, hallucinating && target == enemy && skill.target() == Skills.Target.OPTIONAL ? null : target, point, score));
        }

        choices.sort(Comparator.comparingDouble(Choice::score).reversed().thenComparing(choice -> choice.skill.id()));
        for (var c : choices) {
            if (!tryAcquireAttackToken(npc, enemy, c.skill, now)) continue;
            if (Abilities.cast(npc, c.skill.id(), c.target, c.point, null)) {
                boolean liveBeam = !hallucinating && c.target == enemy && CombatSkills.acceptsBeamLead(c.skill);
                boolean liveGround = !hallucinating && isLiveGroundSkill(c.skill);
                if ((liveBeam || liveGround) && !npc.casting().isEmpty()) {
                    npc.enableLiveAim(enemy.getUUID(), liveGround);
                }
                npc.getPersistentData().putString("BioHumAiSkill", c.skill.id());
                npc.getPersistentData().putLong("BioHumAiSkillAt", now);
                return true;
            }
            if (requiresAttackToken(enemy, c.skill)) releaseAttackToken(npc);
        }
        return false;
    }

    static boolean isLiveGroundSkill(Skills.Skill skill) {
        if (skill == null || !skill.combat() || skill.target() != Skills.Target.POINT || skill.windup() < 8) return false;
        return switch (skill.action()) {
            case COLD, SHADE, IRON_COLOSSUS, VECTOR_THROW, UPHEAVE, WONDERLAND -> true;
            default -> skill.id().equals("sutra_pillar_cage") || skill.id().equals("tectonic_clap_convergence");
        };
    }

    private static boolean isRepositionSkill(Skills.Skill skill) {
        if (skill == null) return false;
        return skill.action() == Skills.Action.BLINK || skill.action() == Skills.Action.FLY
                || skill.action() == Skills.Action.ROUTE
                || switch (skill.id()) {
                    case "teleport_self", "shadow_step_approach", "electro_magnetic_dash",
                         "alice_door_bridge", "hlidskjalf_step", "coordinate_shift",
                         "ib_precog_weave", "white_wing_flight", "flight_gear_step" -> true;
                    default -> false;
                };
    }

    private static boolean supportAction(Skills.Skill skill) {
        return switch (skill.action()) {
            case REPORT, ANALYZE, ROUTE, HEAL, SHIELD, FORMATION, NETWORK -> true;
            case DEVICE -> SUPPORT_DEVICES.contains(skill.id());
            default -> false;
        };
    }

    private static double tacticalAdjustment(Situation s, Skills.Skill skill, LivingEntity target, long now) {
        var memory = s.npc.getPersistentData();
        String last = memory.getString("BioHumAiSkill");
        boolean repeated = skill.id().equals(last) && now - memory.getLong("BioHumAiSkillAt") < 80;
        double score = repeated ? (Rc9CosmicArts.isZeroDowntimeStarter(skill.id()) ? -5.0 : -14.0) : 0;
        if ((skill.action() == Skills.Action.DISRUPT || skill.action() == Skills.Action.SEAL)
                && s.enemyCast != null && s.sight) score += 14;
        if (!skill.combat() || target != s.enemy && skill.target() != Skills.Target.POINT) return score;
        if ((s.projectile || s.attacking() && s.range <= 4.5) && skill.windup() >= 12) {
            score -= Math.min(22.0, skill.windup() * .85);
        }
        return score;
    }

    private static boolean clearRay(ServerLevel world, Vec3 from, Vec3 to) {
        var hit = SkillTrajectory.surface(world, from, to);
        return hit.block() == null && hit.position().distanceToSqr(to) < 1.0e-6;
    }

    private static Vec3 evacuation(HumNpc npc, LivingEntity enemy) {
        if (npc.distanceTo(enemy) > 12) return null;
        Vec3 back = npc.position().subtract(enemy.position()).multiply(1, 0, 1).normalize();
        if (back.lengthSqr() < 0.01) back = Vec3.directionFromRotation(0, npc.getYRot());
        for (double dist : new double[]{9.0, 6.5, 4.5}) {
            for (float angle : new float[]{0, 0.58f, -0.58f}) {
                var site = Movement.stand(npc, npc.position().add(back.yRot(angle).scale(dist)));
                if (site != null) {
                    var path = npc.getNavigation().createPath(site, 0);
                    if (path != null && path.canReach()) return Vec3.atBottomCenterOf(site);
                }
            }
        }
        return null;
    }

    private static boolean requiresGround(Skills.Skill skill) {
        return switch (skill.action()) {
            case UPHEAVE, VECTOR_THROW, IRON_COLOSSUS, CROSS, CROSS_ALIGN -> true;
            default -> skill.id().equals("leyline_trap") || skill.id().equals("saint_intercept");
        };
    }

    private static double score(Situation s, Skills.Skill k) {
        var n = s.npc;
        var now = s.world.getGameTime();
        double d = s.range;
        boolean occult = s.enemyCast != null && (s.enemyCast.prop().startsWith("rite")
                || s.enemyCast.action() == Skills.Action.RITUAL || s.enemyCast.action() == Skills.Action.VOICE);

        // 1. Score all 94 new rc9 skills (Cosmic laws, Abyss skills, Conditional bursts & 18-22t LawCadence starters)
        if (Rc9CosmicArts.ALL_RC9_NEW_SKILLS.contains(k.id())) {
            if (Rc9CosmicArts.isZeroDowntimeStarter(k.id())) {
                if (k.id().equals("throne_void_pulse")) return d <= k.range() ? 132 : 0;
                if (k.id().equals("archetype_suppress_pulse")) return d <= k.range() ? 136 : 0;
                return (s.sight || n.balanceStats().tier().rank >= 6) && d <= k.range() ? 126 : 0;
            }
            return switch (k.id()) {
                case "ib_precog_weave", "shadow_step_approach" ->
                        (s.projectile || d >= 3.5 && d <= k.range() || s.priorityBreakPoint != null) ? 168 : 0;
                case "sutra_pillar_cage", "tectonic_clap_convergence", "royal_coffin_seal", "five_thunder_sky_pillar" ->
                        d <= k.range() ? 174 : 0;
                case "inverted_styx_deluge", "qiankun_furnace_dome" ->
                        (d <= k.range() || s.support != null || s.low()) ? 178 : 0;
                case "aeon_gravity_crush", "solar_halo_sever", "qliphoth_shell_rupture", "aethyr_portal_barrage",
                     "tea_party_gravity_flip", "hermetic_pillar_bind", "planetary_orbit_crush", "rotary_diamond_prism" ->
                        d <= k.range() ? 168 : 0;
                case "astral_lotus_ward", "philosopher_elixir_surge" ->
                        (s.support != null || s.low() || d <= 20.0) ? 172 : 0;
                case "blasting_rod_tenfold" ->
                        s.sight && d <= k.range() ? (CharacterArts.marked(n, s.enemy) ? 192 : 164) : 0;
                case "unexplained_spear_arc", "asgard_twilight_field" -> d <= k.range() ? 162 : 0;
                case "witch_moonfall_judgment" ->
                        s.sight && d <= k.range() ? (n.getPersistentData().getInt("BioHumGoodDeeds") > 0 ? 182 : 148) : 0;
                case "carnival_chain_tempest", "thrice_great_constellation", "theban_eclipse_maelstrom" ->
                        s.sight && d <= k.range() ? 164 : 0;
                case "pattern_zero_sever" ->
                        s.sight && d <= k.range() && (s.enemy instanceof HumNpc fn && fn.shield() > 0f) ? 172 : (s.sight && d <= k.range() ? 148 : 0);
                default -> s.sight && d <= k.range() ? 152 : 0;
            };
        }

        // 2. Existing & Unlocked Ultimate Skill Scoring
        double authored = switch (k.id()) {
            // UNLOCKED ULTIMATES & TACTICAL SKILLS (Previously hardcoded to 0!)
            case "gungnir" -> OthinusRewrite.spearAvailable(n) && d >= 5.0 && d <= k.range() ? 188 : 0;
            case "othinus_black_moon", "othinus_sky_crossbow" -> d <= k.range() ? 180 : 0;
            case "bethlehem_star" -> !WorldEffects.inside(s.world, n.position(), WorldEffects.RegionKind.WONDERLAND) && d <= k.range() ? 182 : 0;
            case "adikalika" -> d <= k.range() ? 184 : 0;
            case "wonderland_link" -> !WorldEffects.inside(s.world, s.enemy.position(), WorldEffects.RegionKind.WONDERLAND) && d <= k.range() ? 176 : 0;
            case "wonderland_corridor" -> WorldEffects.inside(s.world, s.enemy.position(), WorldEffects.RegionKind.WONDERLAND) && d <= k.range() ? 158 : 0;
            case "iron_sand_colossus" -> s.sight && d >= 6.0 && d <= k.range()
                    && s.world.getEntitiesOfClass(Construct.class, n.getBoundingBox().inflate(24), c -> c.isAlive() && c.belongsTo(n)).isEmpty() ? 162 : 0;
            case "vector_building_throw" -> s.sight && d >= 7.0 && d <= k.range() ? 160 : 0;
            case "electro_magnetic_dash" -> (d < 5.5 && s.attacking() || s.projectile || d > 15.0) ? 150 : 0;
            case "magnetism" -> s.sight && d <= k.range() && (s.projectile || d >= 5.0) ? 128 : 0;

            case "komoe_first_aid" -> (s.support != null && n.distanceTo(s.support) <= k.range()) || s.low() ? 164 : 0;
            case "komoe_chalk_guard" -> (d <= 7.5 || s.projectile || s.low()) ? 152 : 0;
            case "komoe_lesson" -> n.getPersistentData().getLong("BioHumKomoeLessonUntil") <= now ? 128 : 0;
            case "bat_home_run_deflect" -> s.projectile ? 176 : (s.sight && d <= 6.8 ? 158 : 0);
            case "saten_route" -> (d <= 9.5 && (s.attacking() || s.low())) ? 132 : 0;
            case "iron_sand_whip_sweep" -> s.sight && (d <= 11.5 || s.enemies >= 2 && d <= 18.0 || s.projectile) ? 148 : 0;
            case "railgun" -> d >= 8.0 && d <= k.range() && s.sight ? 146 : 0;
            case "electric_shock" -> s.sight && d <= k.range() ? 112 : 0;
            case "nana_wire_dome" -> (s.air() || s.projectile || s.enemies >= 2 && d <= 16.0) ? 154 : 0;
            case "seven_flash" -> s.sight && d >= 4.5 && d <= k.range() ? 136 : 0;
            case "yuisen" -> s.sight && d <= k.range() && (d <= 7.5 || d >= 10.0) ? 148 : 0;
            case "saint_intercept" -> s.sight && d >= 7.5 && d <= k.range() && (s.remote() || d >= 11) ? 138 : 0;
            case "imagine_breaker" -> (s.projectile || s.enemyCast != null && d <= 3.5
                    || s.enemy instanceof HumNpc fn && fn.shield() > 0f && d <= 3.5 || s.priorityBreakPoint != null && d <= 4.0) ? 176 : 0;
            case "world_rejecter" -> s.sight && d <= k.range() ? 182 : 0;
            case "punch" -> s.sight && d <= 2.6 && n.balanceStats().tier().rank <= 4 ? 85 : 0;
            case "spell_intercept", "sheol_fear" -> s.sight && occult ? 152 : (s.sight && d <= k.range() ? 108 : 0);
            case "sister_plasma_interrupt", "plasma_interrupt" -> s.sight && s.enemyCast != null
                    && s.enemyCast.id().equals("wind_plasma") ? 188 : 0;
            case "vector_guard", "choker_calculate" -> !CombatSkills.reflects(n)
                    && (s.remote() || d < 8 || s.attacking()) ? 162 : 0;
            case "vector_impact" -> d <= 3.5 && s.sight ? 118 : 0;
            case "vector_airlift" -> !s.sight && d >= 7 && d <= 30 || s.projectile && d > 5 ? 118 : 0;
            case "vector_headwind" -> s.sight && d > 3 && d <= 25 ? (s.projectile ? 156 : 112) : 0;
            case "wind_plasma" -> s.sight && d >= 10 && !s.low() ? 144 : 0;
            case "meltdowner" -> s.sight && d > 5 ? 128 : 0;
            case "meltdowner_sweep" -> s.sight && (s.enemies >= 2 || d <= 8) ? 124 : 92;
            case "meltdowner_scatter" -> s.sight && d > 7 ? 140 : 0;
            case "dark_matter_wings", "white_wings", "black_wings", "fuse_wings" -> n.wings().isEmpty() ? 168 : 0;
            case "dark_feather_fan" -> s.sight && d >= 4 ? 124 : 0;
            case "dark_matter_screen" -> s.remote() && !n.wingsFolded() ? 163 : 0;
            case "white_wing_flight" -> !s.sight && d > 7 ? 112 : 0;
            case "material_body" -> s.low() ? 171 : 0;
            case "guts_guard" -> s.projectile && d < 18 ? 146 : 0;
            case "protect_takitsubo" -> s.support instanceof HumNpc ally && ally.characterId.equals("takitsubo") ? 142 : 0;
            case "gunshot" -> s.sight && d >= 2.5 ? 114 : 0;
            case "cover" -> s.sight && d > 4 && (s.remote() || s.low()) && now >= n.coverUntil ? 142 : 0;
            case "teleport_self" -> d >= 5 && !s.sight || s.projectile ? 122 : 0;
            case "teleport_rescue" -> s.support != null && s.attacking() && s.enemy.distanceTo(s.support) < 5 ? 145 : 0;
            case "aim_track" -> s.sight && s.enemy instanceof HumNpc op && op.profile().esper()
                    && !op.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING) ? 124 : 0;
            case "frog_doctor_care" -> (s.support != null && n.distanceTo(s.support) < k.range()) || s.low() ? 152 : 0;
            case "mental_stop" -> s.sight && s.enemyCast != null ? 154 : (s.sight ? 114 : 0);
            case "mental_retreat" -> s.sight && d < 6.5 ? 132 : 0;
            case "rune_summon" -> s.sight && d >= 5.0 && !s.projectile ? 148 : 0;
            case "rune_relay" -> n.hasFragileFamiliar(s.world) && s.sight && d >= 4.5 ? 155 : 0;
            case "flame_sword" -> d < 8 && n.flameUntil <= now ? 138 : 0;
            case "fire_sever" -> s.sight && d >= 1.5 ? 124 : 0;
            case "saint_mercy" -> n.getPersistentData().getLong("BioHumMercySuppressed") > now ? 159 : 0;
            case "saint_water_guard" -> s.projectile || s.low() ? 148 : 0;
            case "holy_right_intercept" -> s.sight && s.attacking() && s.remote() ? 154 : 0;
            case "holy_right" -> s.sight ? 142 : 0;
            case "aleister_interlock" -> s.attacking() ? 200 : 0;
            case "aleister_spiritual_rapier" -> s.sight && d <= 5.5 && !CharacterArts.marked(n, s.enemy) ? 158 : 0;
            case "aleister_spiritual_trip" -> s.sight && !CharacterArts.marked(n, s.enemy) ? 162 : 0;
            case "aleister_staff" -> s.sight ? (CharacterArts.marked(n, s.enemy) ? 178 : 118) : 0;
            case "aleister_karma" -> s.sight && !s.projectile && d >= 4.0 ? 132 : 0;
            case "vector_air_intercept", "iron_sand_intercept" -> s.sight && (s.air() || s.projectile) ? 157 : 0;
            case "iron_sand_deconstruct" -> s.sight && s.enemy instanceof Construct ? 170 : 0;
            case "aim_share", "meltdowner_aim_relay" -> s.sight ? 144 : 0;
            case "material_counterform" -> s.attacking() && s.low() ? 161 : 0;
            case "ascalon_guard" -> s.attacking() && d < 6 ? 134 : 0;
            case "holy_right_close", "curtana_interpose", "thunder_arc_parry", "rune_fire_screen" -> s.sight && d <= k.range()
                    && (s.attacking() || s.projectile) ? 156 : 0;
            case "ars_magna_mute" -> s.sight && s.enemyCast != null ? 165 : 0;
            case "aradia_aid" -> n.getPersistentData().getInt("BioHumGoodDeeds") < 2 ? 162 : 0;
            case "triple_loading" -> n.getPersistentData().getInt("BioHumGoodDeeds") > 0 && s.sight ? 176 : 0;
            case "priest_earth_wave" -> {
                if (!s.sight || d < 5.0 || d > 38.0 || s.air()) yield 0;
                if (EncounterDomainManager.get(s.world).hasActiveDomain(EncounterDomainManager.KIND_PRIEST)) yield 0;
                yield hasRetreatLane(s.world, n, s.enemy) ? 164 : 0;
            }
            case "seven_walled_tomb" -> (s.attacking() || s.projectile || n.shield() < n.maxShield() * 0.6f) ? 182 : 0;
            case "rose_cross_flash" -> s.sight && d <= k.range() ? 156 : 0;
            case "nephthys_tears" -> (s.support != null || s.low()) ? 168 : 0;
            case "bandage_divide_storm" -> (d <= 18.0 || s.projectile || s.low()) ? 158 : 0;
            case "immortal_talisman" -> (s.attacking() || s.projectile) ? 164 : 124;
            case "taishang_treasure_barrage" -> s.sight && d <= k.range() ? 160 : 0;
            case "aiwass_manifest" -> !ApexArtsManager.insideAiwassRefraction(s.world, n.position()) ? 174 : 0;
            case "horus_aeon_refraction" -> s.sight && d <= k.range() ? 164 : 0;
            case "holy_right_cleave_sky" -> s.sight && d >= 6.0 && d <= k.range() ? 168 : 0;
            case "norse_throne", "hlidskjalf_step" -> d <= k.range() ? 158 : 0;
            case "coronzon_manifest" -> s.sight && d <= k.range() ? 166 : 0;
            case "magick_flaming_sword" -> s.sight && d <= k.range() ? 170 : 0;
            case "alice_door_bridge" -> (d >= 10.0 || s.support != null) ? 158 : 0;
            case "dragon_eight_jaw_cage", "dragon_strike" -> s.sight && d <= k.range() ? 168 : 0;
            case "ib_feint_dash" -> s.sight && d >= 2.5 && d <= k.range() ? 162 : 0;
            case "dragon_breath_beam", "st_george_sanctuary" -> s.sight && d >= 5.0 && d <= k.range() ? 158 : 0;
            case "black_wing_slam", "white_wing_halo_lance", "dark_matter_rhino_wave", "comet_mudra_crash" ->
                    s.sight && d <= k.range() ? 164 : 0;
            case "aurora_rising_leap", "maid_sonic_suplex", "valkyrie_swan_charge", "cyborg_vector_shift" ->
                    s.sight && d >= 3.5 && d <= k.range() ? 154 : 0;
            case "zero_thorns_parry", "succubus_tail_parry", "shadow_swallow_counter", "flour_bastion_shift" ->
                    (s.projectile || s.attacking() && d <= 12.0) ? 162 : (s.sight && d <= k.range() ? 140 : 0);
            case "steward_spatial_tray" -> s.sight && d <= k.range() ? 156 : 0;
            case "bain_marie_transmute", "theosophy_earth_cradle", "secret_chief_command", "artificial_halo_suppression" ->
                    (s.support != null || s.low() || s.projectile || d <= 18.0) ? 158 : 0;
            case "fading_crossbow_echo", "sample_shoggoth_wave", "wind_hammer_tempest" ->
                    s.sight && d <= k.range() ? 150 : 0;
            case "coordinate_shift" -> s.sight && d <= k.range() ? 148 : 0;
            case "coordinate_self" -> (d < 4.5 || s.projectile && s.low()) ? 114 : 0;
            case "delusion_decoy_toss" -> (d <= 14.0 && (s.attacking() || s.support != null)) ? 146 : 0;
            case "cleaner_spin_trip", "gentle_scold_calm", "iron_forehead_guard" ->
                    (d <= 8.5 || s.support != null || s.low()) ? 152 : 0;
            case "occult_souvenir_charm", "church_sanctuary_hymn", "understander_dodge_cue", "network_shield_link",
                 "miko_purify_barrier", "coin_bag_cushion", "mercy_teleport_escape", "papal_sanctuary_repel" ->
                    (s.projectile || s.support != null || s.low() || d <= 14.0) ? 158 : 0;
            case "defibrillator_shock" -> (s.support != null || s.low() || d <= 5.5) ? 170 : 0;
            case "board_tactical_veto", "flaw_expose_shot", "whistle_redirect" ->
                    s.sight && d <= k.range() ? (s.enemyCast != null ? 168 : 144) : 0;
            case "antiskill_flashbang", "camera_flash_blind" ->
                    s.sight && d <= k.range() && (s.enemyCast != null || d <= 11.0 || s.projectile) ? 154 : 0;
            case "pattern_read_parry", "wheel_barricade_slam", "sanctuary_feather_wall", "fairytale_mirror_ward",
                 "dawn_symbolic_shield", "dainsleif_sheath_shock" ->
                    (s.projectile || s.attacking() && d <= 14.0) ? 162 : (s.sight && d <= k.range() ? 146 : 0);
            case "hallucination_clone_step", "royal_decoy_dispatch" ->
                    (d <= 10.0 || s.attacking() || s.projectile) ? 156 : (s.sight && d <= k.range() ? 138 : 0);
            case "bomber_lance_vault", "heart_scale_repel", "lotus_vault_strike", "krest_saw_cleave",
                 "steel_wing_dive", "necessarius_hair_whip" ->
                    s.sight && d <= k.range() ? 150 : 0;
            default -> -1;
        };
        if (authored >= 0) return authored;

        if (supportAction(k)) return switch (k.action()) {
            case HEAL -> (s.support != null && n.hasLineOfSight(s.support) && n.distanceTo(s.support) < k.range()) || s.low() ? 138 : 0;
            case SHIELD, FORMATION -> (s.support != null && n.distanceTo(s.support) < k.radius()) || s.low() ? 115 : 0;
            case ROUTE -> s.attacking() && s.sight && d <= 9.5 && !CloseCombat.hasAttack(n) ? 102 : 0;
            case NETWORK, ANALYZE, REPORT, DEVICE -> s.attacking() && s.sight && d > 2.4 ? 90 : 0;
            default -> 0;
        };
        if (k.target() == Skills.Target.ALLY && s.support == null) return 0;
        if (k.target() == Skills.Target.SELF) return switch (k.action()) {
            case ARMOR, SHIELD -> s.attacking() && (d < 6 || s.remote()) ? 95 : 0;
            case FLY, BLINK -> d > 6 && !s.sight ? 85 : 0;
            default -> 0;
        };
        if (!s.sight && n.balanceStats().tier().rank < 6) return 0;
        if (k.action() == Skills.Action.RETURN || k.action() == Skills.Action.CARRY) return 0;
        if (k.action() == Skills.Action.SEAL && s.enemyCast == null
                && !(s.enemy instanceof FlameFamiliar) && !(s.enemy instanceof RuneAnchor)) return 0;
        if (k.action() == Skills.Action.DISRUPT && s.enemyCast == null) return 0;
        double score = 52 + (k.signature() ? 12 : 0) + Math.min(28, k.power() * 0.8) + Math.min(5, s.enemies) * 2
                - k.windup() * (d < 4 ? 0.65 : 0.35);
        if (k.range() > 0 && d > k.range() * 0.88) score -= 8;
        return score;
    }

    private static boolean hasRetreatLane(ServerLevel world, HumNpc npc, LivingEntity enemy) {
        Vec3 away = enemy.position().subtract(npc.position()).multiply(1, 0, 1);
        if (away.lengthSqr() < 1e-4) return false;
        Vec3 dir = away.normalize();
        int openSteps = 0;
        for (int dist : new int[]{4, 6, 8}) {
            BlockPos check = BlockPos.containing(enemy.position().add(dir.scale(dist)));
            if (WorldEffects.inWorld(world, check)
                    && world.getBlockState(check).getCollisionShape(world, check).isEmpty()
                    && world.getBlockState(check.above()).getCollisionShape(world, check.above()).isEmpty()) {
                openSteps++;
            }
        }
        return openSteps >= 2;
    }

    private static boolean clearFriendlies(Situation s, Skills.Skill skill, Vec3 point) {
        Vec3 from = s.npc.getEyePosition();
        Vec3 aim = point == null ? s.enemy.getBoundingBox().getCenter() : point;
        Vec3 delta = aim.subtract(from);
        if (delta.lengthSqr() < 1e-5) return true;
        Vec3 end = from.add(delta.normalize().scale(skill.range()));
        if (skill.id().equals("wind_plasma")) end = SkillTrajectory.surface(s.world, from, end).position();
        double footprint = WIDE.contains(skill.id())
                ? Math.max(1.15, Math.min(skill.radius(), 3.2)) : 0.55;
        var obb = ObbSweep.Box3D.alongSegment(from, end, footprint, footprint);
        return ObbSweep.collect(s.world, LivingEntity.class, obb,
                other -> other != s.npc && s.npc.ally(other) && other.isAlive()).isEmpty();
    }

    static final class Movement {
        private UUID target;
        private Vec3 origin, checkpoint;
        private long lastProgress;
        private boolean pursuing;
        private int sample;

        void reset() { target = null; origin = null; checkpoint = null; pursuing = false; sample = 0; }

        void progress(HumNpc npc, LivingEntity enemy) {
            long now = npc.level().getGameTime();
            if (!enemy.getUUID().equals(target)) {
                target = enemy.getUUID();
                origin = checkpoint = npc.position();
                lastProgress = now;
                sample = 0;
            } else if (!pursuing || npc.position().distanceToSqr(checkpoint) > 0.36 * 0.36) {
                checkpoint = npc.position();
                lastProgress = now;
            }
        }

        void move(HumNpc npc, LivingEntity enemy) {
            var level = (ServerLevel) npc.level();
            long now = level.getGameTime();
            if (npc.suspended() || now < npc.coverUntil) return;

            double preferred = preferred(npc);
            double range = npc.distanceTo(enemy);

            // Combat AI 2.0: True 3D Airborne Hover Cruise for Winged / Levitating Phases!
            if (!npc.onGround() && !npc.isInWater()) {
                if (!npc.wings().isEmpty() && npc.getPersistentData().getLong(Rc9CosmicArts.NBT_NO_JUMP_UNTIL) <= now) {
                    Vec3 toFoe = enemy.position().subtract(npc.position());
                    Vec3 horiz = toFoe.multiply(1, 0, 1);
                    double hDist = Math.max(0.1, horiz.length());
                    Vec3 hDir = horiz.scale(1.0 / hDist);
                    Vec3 strafe = new Vec3(-hDir.z, 0, hDir.x).scale((npc.getId() & 1) == 0 ? 0.22 : -0.22);
                    double radial = hDist > preferred + 3.0 ? 0.34 : (hDist < preferred * 0.65 ? -0.32 : 0.0);
                    double targetY = enemy.getY() + 4.2;
                    double vy = Math.clamp((targetY - npc.getY()) * 0.14, -0.22, 0.28);
                    npc.setDeltaMovement(hDir.scale(radial).add(strafe).add(0, vy, 0));
                    npc.hurtMarked = true;
                }
                return;
            }

            boolean sight = npc.hasLineOfSight(enemy) && !ApexArtsManager.isSightOccluded(level, npc, enemy);
            Vec3 stageAnchor = CombatDomainContext.stageAnchor(npc);
            if (stageAnchor != null && !sight
                    && CombatDomainContext.occludedTicks(npc) >= CombatDomainContext.OCCLUDED_REPOSITION_THRESHOLD
                    && CombatDomainContext.forceRepositionIfOccluded(npc)) {
                pursuing = false;
                return;
            }
            boolean airborne = !enemy.onGround() && enemy.getBoundingBox().minY > npc.getY() + 1.65 * npc.phaseScale();
            boolean civilian = npc.balanceStats().tier() == RosterBalance.Tier.T0
                    || (!CloseCombat.hasAttack(npc) && npc.skills().stream().map(Skills::get)
                    .noneMatch(skill -> skill != null && skill.combat() && skill.target() != Skills.Target.SELF));
            if (civilian) preferred = Math.max(preferred, 9.5);

            boolean retreat = range < preferred * (civilian ? 0.93 : 0.56) && (preferred > 3 || airborne);
            boolean pursue = !civilian && (!sight || range > preferred + (preferred <= 3 ? 0.06 : 3.6));
            if (airborne && preferred <= 3) {
                retreat = range < 6 && sight;
                pursue = false;
            }
            boolean tokenHeld = hasActiveAttackToken(npc, enemy, now);
            Vec3 front = enemy.position().subtract(npc.position()).multiply(1, 0, 1).normalize();
            if (front.lengthSqr() < 0.01) front = Vec3.directionFromRotation(0, npc.getYRot());
            Vec3 side = new Vec3(-front.z, 0, front.x);
            Vec3 center;
            if (enemy instanceof ServerPlayer && !tokenHeld && !civilian && stageAnchor == null && sight) {
                // Waiting for an attack token: orbit/strafe menacingly instead of piling on with overlapping beams.
                double orbitSign = (((npc.getId() + (int)(now / 40L)) & 1) == 0) ? 1.0 : -1.0;
                double orbitDist = Math.clamp(preferred * 0.72, 4.5, 11.0);
                center = enemy.position().subtract(front.scale(orbitDist)).add(side.scale(orbitSign * 3.8));
                retreat = false;
                pursue = true;
            } else if (stageAnchor != null && !civilian) {
                // Anchor on stageAnchor and its open sightline ring rather than retreating behind own architecture.
                Vec3 toEnemy = enemy.position().subtract(stageAnchor).multiply(1, 0, 1);
                Vec3 ringDir = toEnemy.lengthSqr() > 1e-4 ? toEnemy.normalize() : front;
                double ringDist = retreat ? 1.5 : Math.clamp(preferred * 0.45, 2.0, 5.5);
                center = !sight ? stageAnchor : stageAnchor.add(ringDir.scale(ringDist));
                if (enemy instanceof ServerPlayer && !tokenHeld && sight) {
                    // Waiting for an attack token inside a domain: pace laterally within the open stage ring.
                    double orbitSign = (((npc.getId() + (int)(now / 40L)) & 1) == 0) ? 1.0 : -1.0;
                    Vec3 ringSide = new Vec3(-ringDir.z, 0, ringDir.x);
                    Vec3 paced = center.add(ringSide.scale(orbitSign * Math.min(2.6, Math.max(1.5, ringDist * 0.65))));
                    if (stand(npc, paced) != null) center = paced;
                }
                retreat = false;
                pursue = npc.position().distanceToSqr(center) > 2.25 * 2.25 || !sight;
                if (!pursue) {
                    pursuing = false;
                    npc.getNavigation().stop();
                    return;
                }
            } else {
                if (!retreat && !pursue) {
                    pursuing = false;
                    npc.getNavigation().stop();
                    return;
                }
                center = retreat
                        ? npc.position().subtract(front.scale(civilian ? 5.8 : 4.0))
                        : enemy.position().subtract(front.scale(preferred));
            }
            if (!pursuing) { pursuing = true; lastProgress = now; }
            long stalled = now - lastProgress;
            if (stalled >= 60) {
                if (stageAnchor != null && CombatDomainContext.forceRepositionIfOccluded(npc)) {
                    pursuing = false;
                    return;
                }
                var stay = stageAnchor != null ? stageAnchor
                        : (npc.owner() != null && npc.mode() != 2 ? npc.owner().position() : origin);
                var safe = stand(npc, stay);
                npc.getNavigation().stop();
                if (stageAnchor == null) {
                    npc.unreachableTarget = enemy.getUUID();
                    npc.unreachableUntil = now + 70;
                    npc.setTarget(null);
                }
                npc.retreatTo = safe;
                npc.getPersistentData().putLong("BioHumUnreachableAt", now);
                pursuing = false;
                return;
            }
            if (stalled < 20 && !npc.getNavigation().isDone()) return;
            if (airborne) center = new Vec3(center.x, npc.getY(), center.z);
            Vec3 doorShortcut = ApexArtsManager.findAliceShortcut(level, npc, center);
            if (doorShortcut != null) {
                Path throughDoor = path(npc, BlockPos.containing(doorShortcut));
                if (throughDoor != null && throughDoor.canReach()
                        && npc.getNavigation().moveTo(throughDoor, retreat ? 1.16 : 1.10)) {
                    npc.getPersistentData().putLong("BioHumRoutedAt", now);
                    return;
                }
            }
            int sign = (npc.getId() & 1) == 0 ? 1 : -1;
            for (int i = 0; i < 3; i++) {
                int candidate = (sample + i) % 9;
                int lateral = (candidate + 1) / 2 * (candidate % 2 == 1 ? sign : -sign);
                Vec3 at = center.add(side.scale(lateral * (sight ? 1.25 : 2.0)));
                var floor = stand(npc, at);
                if (floor == null) continue;
                var path = path(npc, floor);
                if (path == null || !path.canReach()) continue;
                if (npc.getNavigation().moveTo(path, retreat ? 1.16 : 1.10)) {
                    if (stalled >= 20 || !sight) npc.getPersistentData().putLong("BioHumRoutedAt", now);
                    break;
                }
            }
            sample = (sample + 3) % 9;
        }

        private static double preferred(HumNpc npc) {
            if (npc.controlled()) return 1.08;
            int rank = npc.balanceStats().tier().rank;
            return switch (npc.characterId) {
                case "mugino", "mikoto", "kakine", "fiamma", "crc" -> 16.0;
                case "othinus", "nephthys", "aiwass" -> rank >= 6 ? 19.0 : 12.0;
                case "high_priest", "niang_niang", "laura_coronzon" -> 11.5;
                case "alice" -> 8.5;
                case "leivinia", "matthai", "marian", "orsola", "kumokawa_seria", "misaka_tabigake",
                     "rimea", "villlian", "aureolus", "lidvia", "vasilisa", "elizard", "st_germain", "vento", "terra" -> 11.5;
                case "komoe", "saten", "aogami", "maika", "kamijou_touya", "kamijou_shiina", "misaka_misuzu",
                     "heaven_canceller", "uiharu", "fremea", "fukiyose", "last_order" -> 9.5;
                case "kanzaki", "yomikawa", "floris", "lucia", "angelene", "musujime", "mitsuari" -> 7.5;
                case "stiyl" -> npc.flameUntil > npc.level().getGameTime() ? 1.8 : 8.5;
                case "hamazura" -> npc.getOffhandItem().isEmpty() ? 1.4 : 8.5;
                case "takitsubo", "index", "aleister" -> 10.5;
                case "misaki", "accelerator", "misaka_10032", "misaka_worst" -> 9.5;
                default -> rank >= 6 ? 18.0 : rank == 5 && !npc.characterId.equals("touma")
                        ? 15.0 : Math.max(1.04, CloseCombat.reach(npc) * 0.84);
            };
        }

        private static Path path(HumNpc npc, BlockPos at) { return npc.getNavigation().createPath(at, 0); }

        private static BlockPos stand(HumNpc npc, Vec3 at) {
            var level = (ServerLevel) npc.level();
            var pos = BlockPos.containing(at);
            for (int y : new int[]{0, 1, -1, 2, -2}) {
                var floor = pos.above(y);
                if (WorldEffects.inWorld(level, floor) && Abilities.safeDestination(npc, Vec3.atBottomCenterOf(floor))) {
                    return floor;
                }
            }
            return null;
        }
    }

    private CombatTactics() {}
}
