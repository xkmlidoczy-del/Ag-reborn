package cn.academy.biohum;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Shared segment and 3D OBB volumetric sweep queries. Damage and visuals consume the same ordered intersections. */
final class SkillTrajectory {
    record Hit(Vec3 position, BlockPos block, LivingEntity entity, net.minecraft.core.Direction face) {
        Hit(Vec3 position,BlockPos block,LivingEntity entity){this(position,block,entity,null);}
    }
    record Result(Vec3 end, int hits, int changed) {}

    // 光之处刑 changes the collision priority of a single ordinary material on this ray.
    private static final class Priority {
        private Block material;

        boolean yields(ServerLevel world, BlockPos pos) {
            var state = world.getBlockState(pos);
            if (state.hasBlockEntity() || state.getDestroySpeed(world, pos) < 0) return false;
            if (material == null) material = state.getBlock();
            return state.is(material);
        }
    }

    static Vec3 loadedEnd(ServerLevel level, Vec3 from, Vec3 end) {
        var boundary = BlockGetter.traverseBlocks(from, end, level, (world, pos) ->
                WorldEffects.inWorld(world, pos) ? null : pos.immutable(), world -> null);
        if (boundary == null) return end;
        return new AABB(boundary).clip(from, end).orElse(from);
    }

    static Hit surface(ServerLevel level, Vec3 from, Vec3 end) {
        return surface(level, from, end, null);
    }

    static boolean priorityCanReach(ServerLevel level, Vec3 from, Vec3 to) {
        return surface(level, from, to, new Priority()).position().distanceToSqr(to) < 1e-6;
    }

    private static Hit surface(ServerLevel level, Vec3 from, Vec3 end, Priority priority) {
        return BlockGetter.traverseBlocks(from, end, level, (world, pos) -> {
            if (!WorldEffects.inWorld(world, pos)) {
                return new Hit(new AABB(pos).clip(from, end).orElse(from), null, null);
            }
            var collision = world.getBlockState(pos).getCollisionShape(world, pos).clip(from, end, pos);
            return collision == null || priority != null && priority.yields(world, pos) ? null
                    : new Hit(collision.getLocation(), pos.immutable(), null, collision.getDirection());
        }, world -> new Hit(end, null, null));
    }

    /** Volumetric 3D OBB half-width per skill so grand beams match their visual width. */
    static double obbHalfWidth(Skills.Skill skill) {
        if (skill == null) return 0.16;
        return switch (skill.id()) {
            case "railgun" -> 0.88;
            case "gungnir" -> 1.35;
            case "wind_plasma" -> 1.20;
            case "meltdowner", "meltdowner_sweep", "wounded_beam" -> 0.68;
            case "yuisen" -> 1.15;
            case "curtana_slice" -> 1.45;
            case "dragon_strike", "dragon_eight_jaw_cage" -> 2.45;
            case "holy_right", "holy_right_cleave_sky" -> 2.25;
            case "magick_flaming_sword" -> 1.95;
            case "horus_aeon_refraction", "white_wing_halo_lance" -> 1.65;
            case "dragon_breath_beam", "st_george_sanctuary", "rose_cross_flash" -> 1.50;
            case "taishang_treasure_barrage" -> 1.35;
            case "cyborg_vector_shift", "valkyrie_swan_charge", "flour_bastion_shift", "shadow_swallow_counter", "fading_crossbow_echo" -> 1.12;
            default -> Math.clamp(skill.radius() * 0.28, 0.14, 1.05);
        };
    }

    static Result beam(HumNpc caster, Skills.Skill skill, Vec3 from, Vec3 aim, UUID issuer,
                       boolean through, WorldEffects.Change terrain, boolean supernatural) {
        double scaledPower = RosterBalance.skillPower(caster, skill);
        return directed(caster, skill, from, aim, skill.range(), scaledPower, issuer, through, terrain, supernatural);
    }

    static Result directed(HumNpc caster, Skills.Skill skill, Vec3 from, Vec3 aim, double range, double power,
                           UUID issuer, boolean through, WorldEffects.Change terrain, boolean supernatural) {
        return beam(caster, caster, skill, from, aim, range, power, issuer, through, terrain, supernatural, new HashSet<>());
    }

    private static Result beam(HumNpc original, HumNpc caster, Skills.Skill skill, Vec3 from, Vec3 aim,
                               double distance, double power, UUID issuer, boolean through,
                               WorldEffects.Change terrain, boolean supernatural, Set<UUID> reflectors) {
        var level = (ServerLevel) caster.level();
        Vec3 dir = aim.subtract(from).normalize();
        if (dir.lengthSqr() == 0) dir = caster.getLookAngle();
        Vec3 end = loadedEnd(level, from, from.add(dir.scale(distance)));
        var hits = new ArrayList<Hit>();
        var priority = skill != null && skill.action() == Skills.Action.PRECEDENCE ? new Priority() : null;
        BlockGetter.traverseBlocks(from, end, level, (world, pos) -> {
            if (!WorldEffects.inWorld(world, pos)) return true;
            var block = world.getBlockState(pos).getCollisionShape(world, pos).clip(from, end, pos);
            if (block != null && (priority == null || !priority.yields(world, pos))) {
                hits.add(new Hit(block.getLocation(), pos.immutable(), null, block.getDirection()));
                if (priority != null) return true;
            }
            return null;
        }, world -> false);

        // 3D OBB volumetric entity sweep along the beam corridor
        double hw = obbHalfWidth(skill);
        var obb = ObbSweep.Box3D.alongSegment(from, end, hw, hw * 0.92);
        for (var entity : ObbSweep.collect(level, LivingEntity.class, obb,
                other -> other != caster && caster.validTarget(other))) {
            Vec3 hitPos = entity.getBoundingBox().inflate(hw).clip(from, end)
                    .orElseGet(() -> obb.closestPointOnSpine(entity.getBoundingBox().getCenter()));
            hits.add(new Hit(hitPos, null, entity));
        }

        hits.sort(Comparator.comparingDouble(hit -> hit.position.distanceToSqr(from)));
        Vec3 stop = end;
        Vec3 wallNormal = null;
        int changed = 0, dealt = 0;
        double remaining = power;
        boolean isRailgun = skill != null && skill.id().equals("railgun");
        int maxBlockPierce = isRailgun ? 32 : 18;

        for (var hit : hits) {
            if (hit.block != null) {
                // GPT proposals.tsv alignment: Railgun pierces up to 32 blocks of hardness <= 3.5, leaving scorched/molten tunnel
                double breakStrength = isRailgun ? 3.6 : Math.max(1.5, remaining / 14.0);
                WorldEffects.Change editKind = isRailgun && changed % 3 == 0 ? WorldEffects.Change.SCORCH : terrain;
                if (terrain != null && changed < maxBlockPierce
                        && WorldEffects.edit(level, WorldEffects.Source.of(caster, issuer), hit.block, editKind, breakStrength)) {
                    if (changed == 0 || changed % 4 == 0) {
                        Vec3 surfaceNormal = Vec3.atLowerCornerOf(hit.face.getNormal());
                        Payloads.cue(caster, skill.id(), Payloads.Cue.TERRAIN,
                                hit.position.subtract(surfaceNormal.scale(.15)), hit.position, 1.35f);
                    }
                    // Bore a slightly wider 3D perforation hole for Railgun so players can see light through the wall
                    if (isRailgun) {
                        for (BlockPos adj : new BlockPos[]{hit.block.above(), hit.block.east(), hit.block.north()}) {
                            if (WorldEffects.inWorld(level, adj)
                                    && level.getBlockState(adj).getDestroySpeed(level, adj) >= 0
                                    && level.getBlockState(adj).getDestroySpeed(level, adj) <= 3.2f) {
                                WorldEffects.edit(level, WorldEffects.Source.of(caster, issuer), adj,
                                        WorldEffects.Change.BREAK, 3.2);
                            }
                        }
                    }
                    changed++;
                    remaining -= Math.max(0.25, power / (isRailgun ? 42.0 : 32.0));
                    if (remaining > 0) continue;
                }
                stop = hit.position;
                wallNormal = Vec3.atLowerCornerOf(hit.face.getNormal());
                break;
            }
            var entity = hit.entity;
            if (entity instanceof HumNpc npc && supernatural && npc.characterId.equals("touma")
                    && npc.guardUntil > level.getGameTime()
                    && new AABB(npc.rightHand(), npc.rightHand()).inflate(Math.max(0.55, hw)).clip(from, end).isPresent()) {
                stop = npc.rightHand();
                Payloads.cue(npc, "imagine_breaker", Payloads.Cue.CANCEL, stop, stop, 1.25f);
                break;
            }
            if (entity instanceof HumNpc npc && npc.characterId.equals("accelerator")
                    && !CombatSkills.reflects(npc)
                    && (WorldEffects.inside(level, npc.position(), WorldEffects.RegionKind.MANIFEST)
                        || ApexArtsManager.insideAiwassRefraction(level, npc.position()))) {
                Payloads.cue(npc, "aiwass_manifest", Payloads.Cue.CANCEL, hit.position, hit.position, 1.35f);
            }
            if (entity instanceof HumNpc npc && npc.characterId.equals("accelerator")
                    && CombatSkills.reflects(npc) && (skill == null || skill.action() != Skills.Action.PRESSURE)) {
                stop = hit.position;
                Vec3 bouncedEnd = stop;
                if (reflectors.add(npc.getUUID()) && !npc.getUUID().equals(original.getUUID())) {
                    Vec3 reflectedFrom = stop.add(caster.getEyePosition().subtract(stop).normalize().scale(.08));
                    var reflected = beam(original, npc, skill, reflectedFrom, caster.getEyePosition(),
                            distance - from.distanceTo(stop), remaining, null, through, terrain, supernatural, reflectors);
                    bouncedEnd = reflected.end;
                    changed += reflected.changed;
                    dealt += reflected.hits;
                }
                Payloads.cue(npc, "vector_guard", Payloads.Cue.REFLECT, stop, bouncedEnd, 1.15f, 1, caster.getUUID());
                break;
            }
            DamageSource damage = supernatural ? caster.damageSources().indirectMagic(caster, caster)
                    : caster.damageSources().mobAttack(caster);
            if (AcademyCombatBridge.hurtApex(entity, damage, (float) remaining)) {
                dealt++;
                if (isRailgun) CombatSkills.shove(entity, from, 1.35);
                Payloads.cue(caster, skill.id(), Payloads.Cue.IMPACT, hit.position.subtract(dir.scale(.15)), hit.position,
                        isRailgun ? 1.45f : .85f, -1, entity.getUUID());
            }
            if (!through) {
                stop = hit.position;
                break;
            }
            remaining *= .88;
        }

        // Supersonic Mach shockwave corridor push on loose items and projectiles along grand beams (e.g., Railgun)
        if (isRailgun && from.distanceToSqr(stop) > 4.0) {
            var wakeObb = ObbSweep.Box3D.alongSegment(from, stop, 2.4, 2.0);
            for (var proj : ObbSweep.collect(level, Projectile.class, wakeObb, p -> p.getOwner() != caster && !p.onGround())) {
                Vec3 spine = wakeObb.closestPointOnSpine(proj.position());
                Vec3 radial = proj.position().subtract(spine);
                if (radial.lengthSqr() > 1e-4) {
                    proj.setDeltaMovement(proj.getDeltaMovement().add(radial.normalize().scale(0.85)));
                    proj.hasImpulse = true;
                }
            }
            for (var item : ObbSweep.collect(level, ItemEntity.class, wakeObb, ItemEntity::isAlive)) {
                Vec3 spine = wakeObb.closestPointOnSpine(item.position());
                Vec3 radial = item.position().subtract(spine).add(0, 0.25, 0).normalize();
                item.setDeltaMovement(item.getDeltaMovement().add(radial.scale(0.55)));
                item.hasImpulse = true;
            }
        }

        float visualSize = skill == null ? 0.42f : (isRailgun ? 1.35f : (skill.shape() == Skills.Shape.ARC ? .32f : .52f));
        if (skill != null) {
            Payloads.cue(caster, skill.id(), Payloads.Cue.BEAM, from, stop, visualSize);
            if (wallNormal!=null) Payloads.cue(caster, skill.id(), Payloads.Cue.WALL, stop.subtract(wallNormal.scale(.14)), stop, isRailgun ? 1.65f : 1.1f);
        }
        return new Result(stop, dealt, changed);
    }

    private SkillTrajectory() {}
}
