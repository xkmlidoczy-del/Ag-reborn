package cn.academy.biohum;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import static cn.academy.biohum.Payloads.Cue.*;

/** Resolve weapon contact and pose from the same motion curves used by the renderer. */
public final class CloseCombat {
    public static final double MIN_CAPSULE_RADIUS = 0.45;
    public static final double FALLBACK_REACH_MARGIN = 0.45;
    public static final double HAND_TOLERANCE_UP = 1.25;
    public static final double HAND_TOLERANCE_DOWN = 1.10;
    public static final double LOW_OBSTACLE_MAX_HEIGHT = 0.6;
    private static final String NBT_PUSHBACK_READY = "BioHumPushbackReadyAt";
    private static final int PUSHBACK_COOLDOWN_TICKS = 90;

    public record ObstacleHit(Vec3 position, BlockPos block, Direction face) {}

    enum Reach {
        FIST(0, .50, 1.18, .36), SHORT(-7, .48, 1.55, .34), SWORD(-12, .50, 1.9, .42),
        LONG_SWORD(-23, .54, 2.75, .55), SPEAR(-15, .45, 2.12, .50), MACE(-10, .60, 1.83, .32);

        final float depth;
        final double thickness, distance, lungeStep;
        Reach(float depth, double thickness, double distance, double lungeStep) {
            this.depth=depth;
            this.thickness=thickness;
            this.distance=distance;
            this.lungeStep=lungeStep;
        }
    }

    private record Weapon(Vec3 grip, Vec3 tip) {}
    private record Contact(LivingEntity victim, Vec3 at, Vec3 direction, boolean wall, double order) {}
    static final class Swing {
        final Skills.Skill skill;
        final UUID target;
        Weapon previous;
        boolean contacted;
        boolean waveEmitted;
        final Set<UUID> waveHits;
        Vec3 evadeStart;
        Vec3 evadeStep;
        Swing(Skills.Skill skill, LivingEntity target) {
            this.skill=skill;
            this.target=target==null?null:target.getUUID();
            this.waveHits=skill.id().equals("yuisen")?new HashSet<>():Set.of();
        }
    }

    public static boolean isAttack(Skills.Skill skill) {
        return skill.action()==Skills.Action.CLOSE&&skill.target()==Skills.Target.ENEMY
                ||skill.id().equals("imagine_breaker");
    }

    /** Stage 1: micro-step and live tracking before the lunge tick. */
    public static boolean isMicroStepPhase(long age, int windup) {
        return age >= 0 && age < Math.max(0, windup - 2);
    }

    /** Stage 2: single tick that injects the short forward lunge impulse and locks swing yaw/pitch. */
    public static boolean isLungeTick(long age, int windup) {
        return age == Math.max(0, windup - 2);
    }

    /** Stage 3: 5-tick active hit window (windup .. windup + 4). */
    public static boolean isActiveHitWindow(long age, int windup) {
        return age >= windup && age <= windup + 4;
    }

    /** Stage 4: recovery cancel window allowing early move or combo follow-up. */
    public static boolean isCancelWindow(long age, int windup, int recovery) {
        return age >= windup + recovery * 0.65;
    }

    /** Terrain ray query that ignores low debris/slabs/carpets/lower stair steps (&lt; 0.6 blocks tall). */
    public static boolean isLowObstacle(ServerLevel world, BlockPos pos, VoxelShape shape, Vec3 hitPos) {
        if (shape.isEmpty()) return true;
        if (shape.bounds().getYsize() < LOW_OBSTACLE_MAX_HEIGHT) return true;
        return world.getBlockState(pos).is(BlockTags.STAIRS)
                && (hitPos == null || hitPos.y - pos.getY() < LOW_OBSTACLE_MAX_HEIGHT);
    }

    public static ObstacleHit terrainSurface(ServerLevel level, Vec3 from, Vec3 end) {
        return BlockGetter.traverseBlocks(from, end, level, (world, pos) -> {
            if (!WorldEffects.inWorld(world, pos)) {
                return new ObstacleHit(new AABB(pos).clip(from, end).orElse(from), null, null);
            }
            var shape = world.getBlockState(pos).getCollisionShape(world, pos);
            if (shape.isEmpty()) return null;
            var collision = shape.clip(from, end, pos);
            if (collision == null || isLowObstacle(world, pos, shape, collision.getLocation())) return null;
            return new ObstacleHit(collision.getLocation(), pos.immutable(), collision.getDirection());
        }, world -> new ObstacleHit(end, null, null));
    }

    public static boolean hasClearMeleeSight(HumNpc npc, LivingEntity target) {
        if (npc == null || target == null) return false;
        if (npc.hasLineOfSight(target)) return true;
        return npc.level() instanceof ServerLevel sl
                && terrainSurface(sl, npc.getEyePosition(), target.getEyePosition()).block() == null;
    }

    /** Short physical forward lunge impulse (0.28-0.55 block equiv, clamped &lt;= 1.1) for close engagement. */
    public static boolean applyLungeImpulse(HumNpc npc, LivingEntity target, Skills.Skill move) {
        if (npc == null || target == null || move == null || !isAttack(move)
                || npc.suspended() || !npc.validTarget(target)
                || !(npc.level() instanceof ServerLevel level)) return false;
        Vec3 delta = target.position().subtract(npc.position()).multiply(1, 0, 1);
        double dist = delta.length();
        Reach weaponReach = reach(npc, move);
        double reachDist = weaponReach.distance * npc.phaseScale();
        double minSafeDist = Math.max(1.1, (npc.getBbWidth() + target.getBbWidth()) * 0.6 + 0.35);
        if (dist <= minSafeDist || dist > reachDist + 1.4) return false;
        Vec3 dir = delta.scale(1.0 / dist);
        Vec3 targetVel = target.getDeltaMovement().multiply(1, 0, 1);
        double closingSpeed = Math.max(0.0, -targetVel.dot(dir));
        double projectedDist = dist - closingSpeed * 2.0;
        if (projectedDist <= minSafeDist) return false;
        double step = Math.min(1.1, Math.min(weaponReach.lungeStep, Math.max(0.0, projectedDist - 1.05)));
        if (step <= 0.05) return false;
        AABB lungeBox = npc.getBoundingBox().move(dir.scale(Math.min(0.45, step)).add(0, 0.1, 0));
        if (!level.noCollision(npc, lungeBox)) {
            return false;
        }
        if (!level.getEntitiesOfClass(LivingEntity.class, lungeBox.inflate(0.05),
                e -> e != npc && e.isAlive() && !e.isSpectator()).isEmpty()) {
            return false;
        }
        double dragScale = npc.isInWater() ? 1.38 : 1.0;
        double impulse = Math.min(0.55, step * 0.65 * dragScale);
        Vec3 dm = npc.getDeltaMovement();
        npc.setDeltaMovement(dm.x * 0.25 + dir.x * impulse, dm.y, dm.z * 0.25 + dir.z * impulse);
        npc.hurtMarked = true;
        npc.faceCast(aim(npc, target));
        return true;
    }

    /** Non-martial Tier &gt;= T3 close-range pushback/burst counter when target closes under 3.25 blocks. */
    public static boolean tryPushbackCounter(HumNpc npc, LivingEntity target) {
        if (npc == null || target == null || npc.suspended() || CombatSkills.divineSuppressed(npc)
                || !(npc.level() instanceof ServerLevel level) || !npc.validTarget(target)) return false;
        if (allowsCloseStrike(npc)) return false;
        if (target.distanceTo(npc) >= 3.25 || !hasClearMeleeSight(npc, target)) return false;
        long now = level.getGameTime();
        if (npc.getPersistentData().getLong(NBT_PUSHBACK_READY) > now || !npc.technique().isEmpty()) return false;
        npc.getPersistentData().putLong(NBT_PUSHBACK_READY, now + PUSHBACK_COOLDOWN_TICKS);
        npc.getNavigation().stop();
        npc.expression(2);
        npc.faceCast(aim(npc, target));
        CombatSkills.shove(target, npc.position(), 0.80);
        target.hurtMarked = true;
        Vec3 away = npc.position().subtract(target.position()).multiply(1, 0, 1);
        if (away.lengthSqr() < 1e-4) away = Vec3.directionFromRotation(0, npc.castYaw()).scale(-1);
        else away = away.normalize();
        double hopScale = 0.52;
        if (level.noCollision(npc, npc.getBoundingBox().move(away.scale(hopScale).add(0, 0.25, 0)))) {
            Vec3 dm = npc.getDeltaMovement();
            npc.setDeltaMovement(away.x * hopScale, Math.max(dm.y, 0.28), away.z * hopScale);
            npc.hurtMarked = true;
        }
        String reactId = "close_" + npc.characterId + "_react";
        if (Skills.get(reactId) != null) {
            Vec3 at = npc.position().add(0, npc.getBbHeight() * 0.62, 0);
            Payloads.cue(npc, reactId, FIELD, at, at, 3.0f);
        }
        return true;
    }

    static Reach reach(HumNpc npc, Skills.Skill skill) {
        if(skill.id().equals("imagine_breaker")||skill.id().equals("punch"))return Reach.FIST;
        return switch(npc.characterId) {
            case "kanzaki" -> npc.getMainHandItem().is(net.minecraft.world.item.Items.IRON_SWORD)?Reach.LONG_SWORD:Reach.FIST;
            case "itsuwa","sasha","brunhild" -> Reach.SPEAR;
            case "acqua" -> npc.phaseId().equals("ot18_ascalon")?Reach.LONG_SWORD:Reach.MACE;
            case "carissa","elizard","knight_leader","tatemiya" -> Reach.SWORD;
            case "stiyl" -> npc.getMainHandItem().is(BioHum.FLAME_SWORD.get())?Reach.SHORT:Reach.FIST;
            case "ht_trismegistus" -> Reach.SPEAR;
            case "aleister","hamazura","agnese" -> Reach.SHORT;
            default -> Reach.FIST;
        };
    }

    static boolean hasAttack(HumNpc npc) {
        return Skills.get("close_"+npc.characterId+"_strike")!=null;
    }

    static double reach(HumNpc npc) {
        var move=Skills.get("close_"+npc.characterId+"_strike");
        return move==null?0:reach(npc,move).distance*npc.phaseScale();
    }

    static boolean canReach(HumNpc npc, LivingEntity target, Skills.Skill move) {
        if(target==null||!npc.validTarget(target)||!hasClearMeleeSight(npc,target))return false;
        // Kanzaki's Yuisen unleashes a 36m Saint Cross-Stigmata Canyon Sword-Pressure Wave!
        if(move.id().equals("yuisen")) {
            return npc.distanceToSqr(target) <= move.range() * move.range();
        }
        var goal=target.getBoundingBox();
        var scale=npc.phaseScale();
        var handHeight=npc.getY()+npc.getBbHeight()*.69;
        return goal.minY<=handHeight+HAND_TOLERANCE_UP*scale&&goal.maxY>=handHeight-HAND_TOLERANCE_DOWN*scale
                &&npc.distanceTo(target)<=reach(npc,move).distance*scale+target.getBbWidth()*.42;
    }

    private static final java.util.Set<String> MARTIAL_MELEE_ACTORS = java.util.Set.of(
            "touma", "kamizato", "kanzaki", "acqua", "carissa", "knight_leader", "elizard", "tatemiya",
            "itsuwa", "sasha", "brunhild", "silvia", "thor", "salome", "sogiita", "kinuhata", "kuroyoru",
            "kihara_amata", "tsuchimikado", "st_germain", "marian"
    );

    public static boolean allowsCloseStrike(HumNpc npc) {
        if (RosterBalance.raw(npc.characterId, npc.phaseId()).tier().rank < RosterBalance.Tier.T3.rank) {
            return true;
        }
        return MARTIAL_MELEE_ACTORS.contains(npc.characterId);
    }

    static boolean begin(HumNpc npc, Skills.Skill skill, LivingEntity target) {
        if(skill==null||CombatSkills.divineSuppressed(npc))return false;
        if(skill.id().startsWith("close_")&&skill.id().endsWith("_strike")&&!allowsCloseStrike(npc))return false;
        long now=npc.level().getGameTime();
        if(!npc.technique().isEmpty()||npc.suspended()||npc.readyAt(skill.id())>now)return false;
        boolean contact=isAttack(skill);
        if(contact&&target!=null&&!canReach(npc,target,skill))return false;
        if(contact&&target!=null&&!skill.id().startsWith("close_")&&skill.range()>0
                &&npc.distanceToSqr(target)>skill.range()*skill.range())return false;
        if(contact&&target==null&&!skill.id().equals("imagine_breaker"))return false;
        if(skill.id().equals("yuisen")&&!npc.getMainHandItem().is(net.minecraft.world.item.Items.IRON_SWORD))return false;
        npc.getNavigation().stop();
        npc.beginTechnique(skill.id());
        npc.closeSwing=new Swing(skill,target);
        npc.setReady(skill.id(),now+skill.cooldown());
        npc.expression(contact?2:1);
        if(target!=null)npc.faceCast(aim(npc,target));
        return true;
    }

    public static boolean react(HumNpc npc, LivingEntity target) {
        String id="close_"+npc.characterId;
        var strike=Skills.get(id+"_strike");
        boolean danger=target.distanceTo(npc)<3.25&&hasClearMeleeSight(npc,target);
        if(!danger)return false;
        if(strike==null||!allowsCloseStrike(npc)){
            if(tryPushbackCounter(npc,target))return true;
            return begin(npc,Skills.get(id+"_react"),target);
        }
        boolean incoming=target instanceof HumNpc other&&incoming(npc,other);
        if(incoming&&npc.hurtTime>0)return false;
        if(npc.characterId.equals("kanzaki")&&npc.riposteUntil>npc.level().getGameTime()
                &&begin(npc,Skills.get("close_kanzaki_counter"),target)){
            npc.riposteUntil=0;
            return true;
        }
        if((incoming||!canReach(npc,target,strike))&&begin(npc,Skills.get(id+"_react"),target))return true;
        return begin(npc,strike,target);
    }

    static boolean incoming(HumNpc defender,HumNpc attacker){
        var swing=attacker.closeSwing;
        return swing!=null&&!swing.contacted&&isAttack(swing.skill)
                &&defender.getUUID().equals(swing.target)&&attacker.signatureAge()<swing.skill.windup();
    }

    static boolean guard(HumNpc defender,LivingEntity attacker){
        return begin(defender,Skills.get("close_"+defender.characterId+"_react"),attacker);
    }

    private static Vec3 aim(HumNpc npc,LivingEntity target) {
        AABB box=target.getBoundingBox();
        double mid=Mth.clamp(npc.getY()+npc.getBbHeight()*.74,
                box.minY+target.getBbHeight()*.25,box.maxY-target.getBbHeight()*.2);
        return new Vec3(target.getX(),mid,target.getZ());
    }

    static void tick(HumNpc npc,ServerLevel level) {
        var swing=npc.closeSwing;
        if(swing==null)return;
        var move=swing.skill;
        long age=npc.signatureAge();
        LivingEntity target=swing.target!=null&&level.getEntity(swing.target) instanceof LivingEntity l?l:null;
        boolean attackMove=isAttack(move);
        if((attackMove?age<=Math.max(0,move.windup()-2):age<move.windup())&&target!=null&&npc.validTarget(target))
            npc.faceCast(aim(npc,target));
        if(!attackMove){
            if(age==move.windup()){
                if(move.prop().contains("guard")){
                    var at=npc.position().add(0,npc.getBbHeight()*.65,0);
                    npc.parryUntil=level.getGameTime()+6;
                    var facing=Vec3.directionFromRotation(0,npc.castYaw());
                    Payloads.cue(npc,move.id(),RELEASE,at,at.add(facing.scale(.33)),.52f);
                } else if(move.prop().startsWith("close_evade") && target!=null) {
                    beginEvade(level,npc,swing,target);
                }
            }
            if(swing.evadeStep!=null)tickEvade(level,npc,swing,age-move.windup());
            return;
        }

        if(age<move.windup()-1||age>move.windup()+4)return;
        var current=weapon(npc,move,age);
        var before=swing.previous;
        swing.previous=current;
        if(age==move.windup()) {
            if(before==null)before=current;
            Payloads.cue(npc,move.id(),RELEASE,current.grip,current.tip,1);
            if(move.id().equals("imagine_breaker")){
                npc.guardUntil=level.getGameTime()+22;
                EncounterDomainManager.get(level).dispelNear(level,current.grip,7.5);
            }
            // Kanzaki's 36m Yuisen Cross-Stigmata Canyon Slash Wave!
            if(move.id().equals("yuisen")&&!swing.waveEmitted) {
                swing.waveEmitted=true;
                emitYuisenCanyonWave(npc,level,move,target,current.grip,swing.waveHits);
            }
        }
        if(!isActiveHitWindow(age,move.windup())||before==null)return;

        Reach reach=reach(npc,move);
        double capsuleRadius=Math.max(MIN_CAPSULE_RADIUS,reach.thickness);
        boolean armed=reach!=Reach.FIST;
        if(!swing.contacted&&armed&&!move.id().equals("yuisen"))
            Payloads.cue(npc,move.id(),BEAM,before.tip,current.tip,reach==Reach.LONG_SWORD?.24f:.17f);
        if(!swing.contacted&&(target!=null||armed)) {
            var from=current.grip;
            var path=new ArrayList<Vec3>(List.of(from,before.grip,before.tip,current.tip));
            AABB area=new AABB(path.getFirst(),path.getLast());
            for(var point:path)area=area.minmax(new AABB(point,point));
            double fallbackSpan=reach.distance*npc.phaseScale()+FALLBACK_REACH_MARGIN+1.0;
            area=area.inflate(capsuleRadius+.1).minmax(npc.getBoundingBox().inflate(fallbackSpan,HAND_TOLERANCE_UP*npc.phaseScale()+.5,fallbackSpan));
            var candidates=level.getEntitiesOfClass(LivingEntity.class,area,
                    other->other!=npc&&(other==target||(armed&&npc.validTarget(other))));
            Contact hit=null;
            for(int i=0;i<=4;i++) {
                Vec3 grip=before.grip.lerp(current.grip,i*.25),tip=before.tip.lerp(current.tip,i*.25);
                if(!armed)tip=tip.add(0,-.04,0);
                hit=earlier(hit,contact(level,npc,grip,tip,capsuleRadius,candidates,i));
            }
            hit=earlier(hit,contact(level,npc,before.tip,current.tip,capsuleRadius,candidates,4));
            if(hit==null||hit.wall) {
                Contact fallback=fallbackContact(level,npc,reach,capsuleRadius,candidates);
                if(fallback!=null)hit=fallback;
            }
            if(hit!=null)apply(npc,level,swing,hit);
        }
        if(age==move.windup()+4){
            if(!swing.contacted&&target!=null&&!move.id().equals("yuisen"))Payloads.cue(npc,move.id(),WHIFF,before.tip,current.tip,1);
            else if(target==null||move.id().equals("yuisen"))npc.resolved(move.id());
            Payloads.cue(npc,move.id(),RECOVER,current.grip,current.grip,1);
        }
    }

    private static void beginEvade(ServerLevel level,HumNpc npc,Swing swing,LivingEntity target) {
        Vec3 away=npc.position().subtract(target.position()).multiply(1,0,1).normalize();
        Vec3 at=npc.position().add(0,npc.getBbHeight()*.52,0);
        float bias=npc.getId()%2==0?.99f:-.99f;
        double distance=.69*Math.min(1.25,npc.phaseScale());
        for(float turn : new float[]{bias,-bias}){
            Vec3 step=away.yRot(turn).scale(distance/3);
            if(step.lengthSqr()<1e-4)break;
            boolean clear=true;
            for(int i=1;i<=3;i++){
                if(safeEvadeStep(level,npc,step.scale(i)))continue;
                clear=false;
                break;
            }
            if(!clear)continue;
            swing.evadeStart=at;
            swing.evadeStep=step;
            return;
        }
        Payloads.cue(npc,swing.skill.id(),WHIFF,at,at,.40f);
    }

    private static boolean safeEvadeStep(ServerLevel level,HumNpc npc,Vec3 step) {
        var end=npc.getBoundingBox().move(step);
        // Floor support must be a block. Nearby entities can obstruct the step but cannot serve as its floor.
        return level.getWorldBorder().isWithinBounds(end)
                &&level.hasChunkAt(BlockPos.containing(npc.position().add(step)))
                &&level.noCollision(npc,end)
                &&level.getBlockCollisions(npc,end.move(0,-.18,0)).iterator().hasNext();
    }

    private static void tickEvade(ServerLevel level,HumNpc npc,Swing swing,long age) {
        if(age<=2&&safeEvadeStep(level,npc,swing.evadeStep)){
            npc.move(MoverType.SELF,swing.evadeStep.add(0,-.03,0));
            if(age<2)return;
        }
        Vec3 at=npc.position().add(0,npc.getBbHeight()*.52,0);
        if(at.subtract(swing.evadeStart).horizontalDistanceSqr()>.0025){
            Payloads.cue(npc,swing.skill.id(),MOVE,swing.evadeStart,at,.55f);
            npc.resolved(swing.skill.id());
        }else Payloads.cue(npc,swing.skill.id(),WHIFF,swing.evadeStart,at,.40f);
        swing.evadeStart=null;
        swing.evadeStep=null;
    }

    private static void emitYuisenCanyonWave(HumNpc npc, ServerLevel level, Skills.Skill move,
                                             LivingEntity target, Vec3 origin, Set<UUID> hitByWave) {
        Vec3 dir = target != null
                ? target.getBoundingBox().getCenter().subtract(origin).multiply(1, 0, 1).normalize()
                : Vec3.directionFromRotation(0, npc.castYaw()).multiply(1, 0, 1).normalize();
        if (dir.lengthSqr() < 1e-4) dir = Vec3.directionFromRotation(0, npc.getYRot());
        var collision=SkillTrajectory.surface(level,origin,origin.add(dir.scale(move.range())));
        Vec3 end=collision.position();
        double length=origin.distanceTo(end);
        if(collision.block()!=null)Payloads.cue(npc,move.id(),WALL,
                end.add(Vec3.atLowerCornerOf(collision.face().getNormal())),end,1f);
        if(length<.05)return;
        float pwr = RosterBalance.skillPower(npc, move);
        var obb = ObbSweep.Box3D.alongSegment(origin, end, 1.55, 2.2);
        for (var foe : ObbSweep.collect(level, LivingEntity.class, obb, e -> e != npc && npc.validTarget(e))) {
            Vec3 hit=foe.getBoundingBox().getCenter();
            double along=hit.subtract(origin).dot(dir);
            if(along<0||along>length||SkillTrajectory.surface(level,origin,hit).block()!=null)continue;
            hitByWave.add(foe.getUUID());
            float shieldBreak=foe instanceof HumNpc otherNpc ? Math.min(otherNpc.shield(),pwr*.65f) : 0;
            if (AcademyCombatBridge.hurtApex(foe, npc.damageSources().mobAttack(npc), pwr+shieldBreak)) {
                CombatSkills.shove(foe, npc.position(), 1.45);
                Payloads.cue(npc, "yuisen", IMPACT, hit.subtract(dir.scale(.2)), hit, 1.35f);
            }
        }
        double grooveLength=Math.min(22,collision.block()==null?length:length-1.6);
        if(grooveLength>3){
            Vec3 grooveStart=CombatSkills.ground(level,origin.add(dir.scale(2)));
            Vec3 grooveEnd=CombatSkills.ground(level,origin.add(dir.scale(grooveLength)));
            WorldEffects.plane(level,WorldEffects.Source.of(npc,null),
                    grooveStart.add(0,-.6,0),grooveEnd.add(0,-.6,0),4.8,move.duration()>0?move.duration():320);
        }
        Payloads.cue(npc, "yuisen", BEAM, origin, end, (float) length);
    }

    private static Contact earlier(Contact a,Contact b) {
        return a==null||b!=null&&b.order<a.order?b:a;
    }

    private static Contact contact(ServerLevel level,HumNpc npc,Vec3 from,Vec3 to,double radius,
                                   List<LivingEntity> candidates,int step) {
        var wall=terrainSurface(level,from,to);
        double order=from.distanceTo(wall.position());
        Contact first=wall.block()!=null?new Contact(null,wall.position(),Vec3.atLowerCornerOf(wall.face().getNormal()),true,step*4+order):null;
        Vec3 chest=npc.position().add(0,npc.getBbHeight()*.68,0);
        for(var victim:candidates) {
            if(!npc.validTarget(victim))continue;
            var box=victim.getBoundingBox().inflate(radius);
            Vec3 hit=box.contains(from)?from:box.clip(from,to).orElse(null);
            if(hit!=null&&from.distanceTo(hit)<order+.000001
                    &&terrainSurface(level,chest,hit).block()==null) {
                order=from.distanceTo(hit);
                first=new Contact(victim,hit,to.subtract(from).normalize(),false,step*4+order);
            }
        }
        return first;
    }

    private static Contact fallbackContact(ServerLevel level, HumNpc npc, Reach reach, double capsuleRadius,
                                           List<LivingEntity> candidates) {
        double scale=npc.phaseScale();
        double baseReach=reach.distance*scale;
        Vec3 handOrigin=npc.position().add(0,npc.getBbHeight()*.69,0);
        Vec3 chest=npc.position().add(0,npc.getBbHeight()*.68,0);
        float pitch=Mth.clamp(npc.castPitch(),-50f,50f);
        Vec3 fwd3d=Vec3.directionFromRotation(pitch,npc.castYaw()).normalize();
        Vec3 segEnd=handOrigin.add(fwd3d.scale(baseReach+FALLBACK_REACH_MARGIN));
        Contact best=null;
        for(var victim:candidates) {
            if(!npc.validTarget(victim))continue;
            double maxDist=baseReach+victim.getBbWidth()*.42+FALLBACK_REACH_MARGIN;
            double dist=npc.distanceTo(victim);
            if(dist>maxDist)continue;
            AABB box=victim.getBoundingBox();
            boolean inCapsule=ObbSweep.intersectsCapsule(box,handOrigin,segEnd,capsuleRadius);
            boolean inSector=ObbSweep.intersectsForwardSector(handOrigin,npc.castYaw(),maxDist,capsuleRadius,
                    52.0,HAND_TOLERANCE_UP*scale,HAND_TOLERANCE_DOWN*scale,box);
            if(!inCapsule&&!inSector)continue;
            Vec3 hit=ObbSweep.closestPointOnAabb(box,handOrigin);
            if(terrainSurface(level,chest,hit).block()!=null)continue;
            Vec3 dir=hit.subtract(handOrigin);
            dir=dir.lengthSqr()<1e-6?fwd3d:dir.normalize();
            Contact candidate=new Contact(victim,hit,dir,false,dist);
            if(best==null||candidate.order<best.order)best=candidate;
        }
        return best;
    }

    private static void apply(HumNpc npc,ServerLevel level,Swing swing,Contact hit) {
        var move=swing.skill;
        swing.contacted=true;
        Vec3 source=hit.at.subtract(hit.direction.scale(.18));
        if(hit.wall) {
            var center=hit.at.add(hit.at.subtract(npc.position()).normalize().scale(.025));
            var block=net.minecraft.core.BlockPos.containing(center);
            if(move.id().equals("yuisen")&&WorldEffects.edit(level,WorldEffects.Source.of(npc,null),
                    block,WorldEffects.Change.BREAK,4.8)) {
                Payloads.cue(npc,move.id(),TERRAIN,source,hit.at,1);
            } else Payloads.cue(npc,move.id(),WALL,source,hit.at,1);
            return;
        }

        var victim=hit.victim;
        if(swing.waveHits.contains(victim.getUUID()))return;
        if(victim instanceof HumNpc defender&&parry(defender,npc,hit.at)){
            npc.interrupt();
            return;
        }
        if(move.id().equals("imagine_breaker")&&victim instanceof HumNpc other) {
            var pending=Skills.get(other.casting());
            if(pending!=null&&pending.action()!=Skills.Action.CLOSE
                    &&pending.action()!=Skills.Action.SHOT&&pending.action()!=Skills.Action.STRIKE)other.interrupt();
            other.controlledBy=null;
            other.controlUntil=0;
            other.setShield(0f);
            CharacterArts.clearCurse(other);
            if(other.characterId.equals("acqua"))other.getPersistentData().putLong("BioHumMercySuppressed",level.getGameTime()+100);
        }

        float dmg = RosterBalance.skillPower(npc, move);
        if(AcademyCombatBridge.hurtApex(victim, npc.damageSources().mobAttack(npc), dmg)) {
            Vec3 dm=npc.getDeltaMovement();
            npc.setDeltaMovement(dm.x*.2,dm.y,dm.z*.2);
            npc.hurtMarked=true;
            npc.resolved(move.id());
            npc.getPersistentData().putLong("BioHumCloseHitAt",level.getGameTime());
            Payloads.cue(npc,move.id(),IMPACT,source,hit.at,npc.characterId.equals("acqua")?1.4f:.74f);
            if(npc.characterId.equals("stiyl")&&npc.flameUntil>level.getGameTime())victim.igniteForSeconds(3);
        }
    }

    static boolean parry(HumNpc defender, LivingEntity attacker, Vec3 hit){
        long now=defender.level().getGameTime();
        if(defender.parryUntil<=now||defender.abortAge()>=0||!defender.validTarget(attacker))return false;
        Vec3 incoming=attacker.position().subtract(defender.position()).multiply(1,0,1).normalize();
        if(Vec3.directionFromRotation(0,defender.castYaw()).dot(incoming)<=.32||!defender.hasLineOfSight(attacker))
            return false;
        defender.parryUntil=0;
        defender.riposteUntil=now+28;
        defender.resolved(defender.technique());
        Payloads.cue(defender,defender.technique(),PARRY,hit.add(incoming.scale(.18)),hit,1);
        return true;
    }

    private static Weapon weapon(HumNpc npc,Skills.Skill move,float age) {
        var angles=CastMotion.aimed(npc,move,age);
        var r=reach(npc,move);
        var grip=CastMotion.modelToWorld(npc,CastMotion.armPoint(angles,npc.profile().slim(),true,9.4f,-.35f),npc.castYaw());
        if(r==Reach.LONG_SWORD&&npc.characterId.equals("kanzaki")){
            var tip=CastMotion.modelToWorld(npc,CastMotion.nodachiTip(angles,npc.profile().slim()),npc.castYaw());
            return new Weapon(grip,tip);
        }
        float tipAlong=r==Reach.FIST?11.6f:9.4f-r.depth*.985f;
        float tipDepth=r==Reach.FIST?-.35f:-.35f+r.depth*.174f;
        var tip=CastMotion.modelToWorld(npc,CastMotion.armPoint(angles,npc.profile().slim(),true,tipAlong,tipDepth),npc.castYaw());
        return new Weapon(grip,tip);
    }

    private CloseCombat() {}
}
