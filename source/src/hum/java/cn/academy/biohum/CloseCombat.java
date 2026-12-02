package cn.academy.biohum;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static cn.academy.biohum.Payloads.Cue.*;

/** Resolve weapon contact and pose from the same motion curves used by the renderer. */
public final class CloseCombat {
    enum Reach {
        FIST(0, .19, 1.18), SHORT(-7, .16, 1.55), SWORD(-12, .13, 1.9),
        LONG_SWORD(-23, .12, 2.75), SPEAR(-15, .11, 2.12), MACE(-10, .22, 1.83);

        final float depth;
        final double thickness, distance;
        Reach(float depth, double thickness, double distance) {
            this.depth=depth;
            this.thickness=thickness;
            this.distance=distance;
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
        if(target==null||!npc.validTarget(target)||!npc.hasLineOfSight(target))return false;
        // Kanzaki's Yuisen unleashes a 36m Saint Cross-Stigmata Canyon Sword-Pressure Wave!
        if(move.id().equals("yuisen")) {
            return npc.distanceToSqr(target) <= move.range() * move.range();
        }
        var goal=target.getBoundingBox();
        var handHeight=npc.getY()+npc.getBbHeight()*.69;
        return goal.minY<=handHeight+.85*npc.phaseScale()&&goal.maxY>=handHeight-.75*npc.phaseScale()
                &&npc.distanceTo(target)<=reach(npc,move).distance*npc.phaseScale()+target.getBbWidth()*.42;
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
        boolean danger=target.distanceTo(npc)<3.25&&npc.hasLineOfSight(target);
        if(!danger)return false;
        if(strike==null||!allowsCloseStrike(npc))return begin(npc,Skills.get(id+"_react"),target);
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
        if(age<move.windup()&&target!=null&&npc.validTarget(target))npc.faceCast(aim(npc,target));
        if(!isAttack(move)){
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

        if(age<move.windup()-1||age>move.windup()+3)return;
        var current=weapon(npc,move,age);
        var before=swing.previous;
        swing.previous=current;
        if(age==move.windup()) {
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
        if(age<move.windup()||before==null)return;

        Reach reach=reach(npc,move);
        boolean armed=reach!=Reach.FIST;
        if(!swing.contacted&&armed&&!move.id().equals("yuisen"))
            Payloads.cue(npc,move.id(),BEAM,before.tip,current.tip,reach==Reach.LONG_SWORD?.24f:.17f);
        if(!swing.contacted&&(target!=null||armed)) {
            var from=current.grip;
            var path=new ArrayList<Vec3>(List.of(from,before.grip,before.tip,current.tip));
            AABB area=new AABB(path.getFirst(),path.getLast());
            for(var point:path)area=area.minmax(new AABB(point,point));
            var candidates=level.getEntitiesOfClass(LivingEntity.class,area.inflate(reach.thickness+.1),
                    other->other!=npc&&(other==target||(armed&&npc.validTarget(other))));
            Contact hit=null;
            for(int i=0;i<=4;i++) {
                Vec3 grip=before.grip.lerp(current.grip,i*.25),tip=before.tip.lerp(current.tip,i*.25);
                if(!armed)tip=tip.add(0,-.04,0);
                hit=earlier(hit,contact(level,npc,grip,tip,reach.thickness,candidates,i));
            }
            hit=earlier(hit,contact(level,npc,before.tip,current.tip,reach.thickness,candidates,4));
            if(hit!=null)apply(npc,level,swing,hit);
        }
        if(age==move.windup()+3){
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
            if (foe.hurt(npc.damageSources().mobAttack(npc), pwr+shieldBreak)) {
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
        var wall=SkillTrajectory.surface(level,from,to);
        double order=from.distanceTo(wall.position());
        Contact first=wall.block()!=null?new Contact(null,wall.position(),Vec3.atLowerCornerOf(wall.face().getNormal()),true,step*4+order):null;
        for(var victim:candidates) {
            if(!npc.validTarget(victim))continue;
            var box=victim.getBoundingBox().inflate(radius);
            Vec3 hit=box.contains(from)?from:box.clip(from,to).orElse(null);
            if(hit!=null&&from.distanceTo(hit)<order+.000001
                    &&SkillTrajectory.surface(level,npc.position().add(0,npc.getBbHeight()*.68,0),hit).block()==null) {
                order=from.distanceTo(hit);
                first=new Contact(victim,hit,to.subtract(from).normalize(),false,step*4+order);
            }
        }
        return first;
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
        if(victim.hurt(npc.damageSources().mobAttack(npc), dmg)) {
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
