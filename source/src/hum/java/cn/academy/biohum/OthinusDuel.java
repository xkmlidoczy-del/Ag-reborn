package cn.academy.biohum;

import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** NT9's final attacks share the scene's save, real collision and block rollback. */
final class OthinusDuel {
    private static final int MOON_IMPACT_AGE = 34;
    private static final int MOON_LOCK_AGE = 27; // 7 ticks before impact
    private static final int SPEAR_IMPACT_AGE = 12;
    private static final int SPEAR_LOCK_AGE = 6; // 6 ticks before impact
    private static final int ARROW_LOCK_LEAD = 6; // 6 ticks before each arrow impact

    private enum Kind { MOON, SPEAR, CROSSBOW }

    static Attack moon(HumNpc caster,OthinusRewrite state,Vec3 point,Skills.Skill skill) {
        var level=(ServerLevel)caster.level();
        Vec3 ground=CombatSkills.ground(level,point);
        double ceiling=Math.min(level.getMaxBuildHeight()-3,ground.y+57);
        var above=new Vec3(ground.x,ceiling,ground.z);
        Payloads.cue(caster,skill.id(),Payloads.Cue.MOVE,above,ground,(float)skill.radius());
        return new Attack(Kind.MOON,caster.getUUID(),above,ground,level.getGameTime(),0,false,-1,null,null);
    }

    static Attack spear(HumNpc caster,OthinusRewrite state,LivingEntity target,Skills.Skill skill) {
        var level=(ServerLevel)caster.level();
        var subject=state.subjectEntity(level);
        Vec3 start=CastMotion.release(caster,skill,caster.castYaw());
        LivingEntity victim=subject!=null?subject:target;
        Vec3 end=victim==null?Vec3.atCenterOf(state.center().north(12)):victim.getBoundingBox().getCenter();
        Payloads.cue(caster,skill.id(),Payloads.Cue.MOVE,start,end,5.8f);
        return new Attack(Kind.SPEAR,caster.getUUID(),start,end,level.getGameTime(),0,false,-1,null,null);
    }

    static Attack crossbow(HumNpc caster,OthinusRewrite state,LivingEntity target,Skills.Skill skill) {
        var level=(ServerLevel)caster.level();
        var subject=state.subjectEntity(level);
        LivingEntity victim=subject!=null?subject:target;
        Vec3 end=victim==null?Vec3.atCenterOf(state.center().north(12)):victim.getBoundingBox().getCenter();
        Vec3 sky=Vec3.atCenterOf(state.center()).add(0,74,0);
        sky=new Vec3(sky.x,Math.min(level.getMaxBuildHeight()-2,sky.y),sky.z);
        Payloads.cue(caster,skill.id(),Payloads.Cue.FIELD,sky,sky,68);
        return new Attack(Kind.CROSSBOW,caster.getUUID(),sky,end,level.getGameTime(),0,false,-1,null,null);
    }

    private static void warnRing(ServerLevel level,Vec3 center,double radius,ParticleOptions kind){
        int points=Math.clamp((int)Math.round(radius*2.2),8,24);
        for(int i=0;i<points;i++){
            double a=i*Math.PI*2.0/points;
            level.sendParticles(kind,center.x+Math.cos(a)*radius,center.y+0.25,center.z+Math.sin(a)*radius,
                    1,0.05,0.05,0.05,0.01);
        }
    }

    private static void warnLine(ServerLevel level,Vec3 from,Vec3 to,ParticleOptions kind){
        double dist=from.distanceTo(to);
        int steps=Math.clamp((int)Math.ceil(dist*1.1),6,28);
        for(int i=0;i<=steps;i++){
            Vec3 p=from.lerp(to,(double)i/steps);
            level.sendParticles(kind,p.x,p.y,p.z,1,0.03,0.03,0.03,0.005);
        }
    }

    private static LivingEntity liveVictim(ServerLevel level,OthinusRewrite state,HumNpc npc){
        var subject=state.subjectEntity(level);
        if(subject!=null&&subject.isAlive())return subject;
        var target=npc.getTarget();
        return target!=null&&npc.validTarget(target)?target:null;
    }

    static final class Attack {
        private final Kind kind;
        private final UUID caster;
        private Vec3 start,end;
        private final long began;
        private int cursor;
        private boolean locked;
        private int arrowLockedCursor;
        private Vec3 lockedFrom,lockedEnd;

        private Attack(Kind kind,UUID caster,Vec3 start,Vec3 end,long began,int cursor,
                       boolean locked,int arrowLockedCursor,Vec3 lockedFrom,Vec3 lockedEnd){
            this.kind=kind;
            this.caster=caster;
            this.start=start;
            this.end=end;
            this.began=began;
            this.cursor=cursor;
            this.locked=locked;
            this.arrowLockedCursor=arrowLockedCursor;
            this.lockedFrom=lockedFrom;
            this.lockedEnd=lockedEnd;
        }

        boolean tick(ServerLevel level,OthinusRewrite state){
            if(!(level.getEntity(caster) instanceof HumNpc npc))return true;
            long age=level.getGameTime()-began;
            return switch(kind){
                case MOON -> moonTick(level,state,npc,age);
                case SPEAR -> spearTick(level,state,npc,age);
                case CROSSBOW -> arrowsTick(level,state,npc,age);
            };
        }

        private boolean moonTick(ServerLevel level,OthinusRewrite state,HumNpc npc,long age){
            int radius=(int)Skills.get("othinus_black_moon").radius();
            if(age<MOON_IMPACT_AGE){
                // Track live target smoothly until MOON_LOCK_AGE (7 ticks before impact)
                if(age<MOON_LOCK_AGE&&!locked){
                    LivingEntity victim=liveVictim(level,state,npc);
                    if(victim!=null){
                        Vec3 goal=CombatSkills.ground(level,victim.position());
                        Vec3 diff=goal.subtract(end).multiply(1,0,1);
                        double step=Math.min(diff.length(),0.65);
                        if(step>0.02){
                            Vec3 next=end.add(diff.normalize().scale(step));
                            end=CombatSkills.ground(level,next);
                            start=new Vec3(end.x,Math.min(level.getMaxBuildHeight()-3,end.y+57),end.z);
                        }
                    }
                }else if(!locked){
                    LivingEntity victim=liveVictim(level,state,npc);
                    if(victim!=null){
                        end=CombatSkills.ground(level,victim.position());
                        start=new Vec3(end.x,Math.min(level.getMaxBuildHeight()-3,end.y+57),end.z);
                    }
                    locked=true;
                    state.setDirty();
                    warnRing(level,end,Math.min(radius,12.0),ParticleTypes.FLAME);
                    warnRing(level,end,Math.max(2.0,radius*0.45),ParticleTypes.END_ROD);
                    level.playSound(null,end.x,end.y,end.z,SoundEvents.BEACON_ACTIVATE,SoundSource.HOSTILE,1.4f,0.75f);
                    Payloads.cue(npc,"othinus_black_moon",Payloads.Cue.FIELD,end,end,radius);
                }else if(age%2==0){
                    warnRing(level,end,Math.min(radius,10.0),ParticleTypes.CRIT);
                }
                // Substantive Celestial Black Moon Gravity: lifts & pulls foes and mid-air projectiles obliquely toward moon!
                Vec3 moonNow=start.lerp(end,age/(double)MOON_IMPACT_AGE);
                var pullBox=new net.minecraft.world.phys.AABB(end,end).inflate(radius*1.4,48.0,radius*1.4);
                for(var pr:level.getEntitiesOfClass(net.minecraft.world.entity.projectile.Projectile.class,pullBox,
                        p->!p.onGround()&&p.getOwner()!=npc)){
                    Vec3 toMoon=moonNow.subtract(pr.position()).normalize();
                    pr.setDeltaMovement(pr.getDeltaMovement().scale(0.82).add(toMoon.scale(0.32)));
                    pr.hasImpulse=true;
                }
                if(age%3==0){
                    for(var foe:level.getEntitiesOfClass(LivingEntity.class,pullBox,e->e!=npc&&npc.validTarget(e))){
                        Vec3 toMoon=moonNow.subtract(foe.position()).normalize();
                        foe.push(toMoon.x*0.18,0.14,toMoon.z*0.18);
                        foe.hurtMarked=true;
                    }
                }
                return true;
            }
            if(cursor==0){
                Payloads.cue(npc,"othinus_black_moon",Payloads.Cue.IMPACT,end,end,radius);
                var original=state.subjectEntity(level);
                if(original!=null&&original.distanceToSqr(end)<radius*radius)
                    original.hurt(npc.damageSources().indirectMagic(npc,npc),Math.max(10f,original.getMaxHealth()*0.14f));
            }
            int diameter=radius*2+1;
            var origin=BlockPos.containing(end);
            int first=cursor;
            BlockPos changed=null;
            int stop=Math.min(diameter*diameter,cursor+68);
            for(;cursor<stop;cursor++){
                int x=cursor%diameter-radius,z=cursor/diameter-radius;
                int square=radius*radius-x*x-z*z;
                if(square<0)continue;
                int depth=(int)(Math.sqrt(square)*.66);
                for(int y=-depth;y<2;y++){
                    var pos=origin.offset(x,y,z);
                    if(state.inside(Vec3.atCenterOf(pos))&&state.carve(level,pos)&&changed==null)changed=pos;
                }
            }
            if(changed!=null&&level.getGameTime()%3==0){
                var impact=Vec3.atCenterOf(changed);
                Payloads.cue(npc,"othinus_black_moon",Payloads.Cue.TERRAIN,impact,impact,3);
            }
            if(cursor!=first)state.setDirty();
            return cursor<diameter*diameter;
        }

        private boolean spearTick(ServerLevel level,OthinusRewrite state,HumNpc npc,long age){
            if(age<SPEAR_IMPACT_AGE){
                if(age<SPEAR_LOCK_AGE&&!locked){
                    LivingEntity victim=liveVictim(level,state,npc);
                    start=CastMotion.release(npc,Skills.get("gungnir"),npc.castYaw());
                    if(victim!=null){
                        end=end.lerp(victim.getBoundingBox().getCenter(),0.55);
                        npc.faceCast(end);
                    }
                }else if(!locked){
                    LivingEntity victim=liveVictim(level,state,npc);
                    start=CastMotion.release(npc,Skills.get("gungnir"),npc.castYaw());
                    if(victim!=null)end=victim.getBoundingBox().getCenter();
                    locked=true;
                    state.setDirty();
                    Vec3 stop=SkillTrajectory.surface(level,start,end).position();
                    warnLine(level,start,stop,ParticleTypes.END_ROD);
                    level.playSound(null,npc.getX(),npc.getY(),npc.getZ(),SoundEvents.RESPAWN_ANCHOR_CHARGE,
                            SoundSource.HOSTILE,1.4f,1.5f);
                    int lockRemaining=Math.max(1,SPEAR_IMPACT_AGE-(int)age);
                    LivingEntity lockedVictim=state.subjectEntity(level);
                    Payloads.cue(npc,"gungnir",Payloads.Cue.WINDUP,start,stop,1.5f,
                            lockRemaining,lockedVictim==null?null:lockedVictim.getUUID());
                }else if(age%2==0){
                    Vec3 stop=SkillTrajectory.surface(level,start,end).position();
                    warnLine(level,start,stop,ParticleTypes.ELECTRIC_SPARK);
                }
                return true;
            }
            var original=state.subjectEntity(level);
            if(original!=null && OthinusRewrite.guardPrepared(original)
                    && original.getBoundingBox().inflate(.75).clip(start,end).isPresent()
                    && start.distanceToSqr(SkillTrajectory.surface(level,start,end).position())+.01>=start.distanceToSqr(end)){
                state.brokenSpear(level,npc,original.rightHand());
            }else{
                SkillTrajectory.beam(npc,Skills.get("gungnir"),start,end,state.issuer(),false,null,true);
                if(original!=null&&original.getHealth()<=1)original.setHealth(original.getMaxHealth());
            }
            return false;
        }

        private boolean arrowsTick(ServerLevel level,OthinusRewrite state,HumNpc npc,long age){
            int launch=22+cursor*5;
            int lockAt=launch-ARROW_LOCK_LEAD;
            var original=state.subjectEntity(level);
            String skill="othinus_sky_crossbow";
            long cast=began-Skills.get(skill).windup();
            UUID subject=original==null?null:original.getUUID();
            int rank=RosterBalance.raw("othinus","nt09_magic_god").tier().rank;

            if(age<lockAt&&arrowLockedCursor!=cursor){
                LivingEntity victim=liveVictim(level,state,npc);
                if(victim!=null)end=end.lerp(victim.getBoundingBox().getCenter(),0.35);
                return true;
            }
            if(arrowLockedCursor!=cursor){
                LivingEntity victim=liveVictim(level,state,npc);
                if(victim!=null)end=victim.getBoundingBox().getCenter();
                if(cursor<9){
                    double a=cursor*2.399963;
                    double spread=cursor%3==0?0:9+(cursor%3)*8;
                    lockedEnd=end.add(Math.cos(a)*spread,0,Math.sin(a)*spread);
                    lockedFrom=start.add(Math.cos(a)*25,0,Math.sin(a)*25);
                }else{
                    Vec3 line=end.subtract(npc.position()).normalize();
                    if(line.lengthSqr()<1e-5)line=Vec3.directionFromRotation(0,npc.castYaw());
                    lockedFrom=npc.getEyePosition().subtract(line.scale(19)).add(0,1.3,0);
                    lockedEnd=end;
                }
                arrowLockedCursor=cursor;
                locked=true;
                state.setDirty();
                Vec3 warnStop=SkillTrajectory.surface(level,lockedFrom,lockedEnd).position();
                warnRing(level,warnStop,cursor==9?3.2:2.2,ParticleTypes.FLAME);
                if(cursor==9){
                    warnLine(level,lockedFrom,warnStop,ParticleTypes.END_ROD);
                    level.playSound(null,warnStop.x,warnStop.y,warnStop.z,SoundEvents.TRIDENT_THUNDER.value(),
                            SoundSource.HOSTILE,1.3f,1.4f);
                }else if(cursor%2==0){
                    level.playSound(null,warnStop.x,warnStop.y,warnStop.z,SoundEvents.CROSSBOW_LOADING_END.value(),
                            SoundSource.HOSTILE,1.0f,1.35f);
                }
                int lockRemaining=Math.max(1,launch-(int)age);
                Payloads.cue(level,caster,skill,cast,Payloads.Cue.WINDUP,lockedFrom,warnStop,
                        cursor==9?1.5f:0.9f,lockRemaining,subject,rank);
            }
            if(age<launch)return true;

            Vec3 at=lockedEnd;
            Vec3 from=lockedFrom;
            if(at==null||from==null){
                if(cursor<9){
                    double a=cursor*2.399963;
                    double spread=cursor%3==0?0:9+(cursor%3)*8;
                    at=end.add(Math.cos(a)*spread,0,Math.sin(a)*spread);
                    from=start.add(Math.cos(a)*25,0,Math.sin(a)*25);
                }else{
                    Vec3 line=end.subtract(npc.position()).normalize();
                    from=npc.getEyePosition().subtract(line.scale(19)).add(0,1.3,0);
                    at=end;
                }
            }
            Vec3 stop=SkillTrajectory.surface(level,from,at).position();
            boolean guard=cursor<9&&original!=null&&OthinusRewrite.guardPrepared(original)
                    && original.distanceToSqr(at)<9;
            if(guard){
                var hand=original.rightHand();
                var blockedEnd=SkillTrajectory.surface(level,hand,hand.add(11,5,9)).position();
                Payloads.cue(level,caster,skill,cast,Payloads.Cue.BEAM,from,hand,.72f,cursor,subject,rank);
                Payloads.cue(level,caster,skill,cast,Payloads.Cue.REFLECT,hand,blockedEnd,1.1f,cursor,subject,rank);
            }else{
                Payloads.cue(level,caster,skill,cast,Payloads.Cue.BEAM,from,stop,cursor==9?1.58f:1.0f,cursor,subject,rank);
                Payloads.cue(level,caster,skill,cast,Payloads.Cue.IMPACT,stop,stop,2.6f,cursor,subject,rank);
                var floor=BlockPos.containing(stop).below();
                boolean cracked=false;
                for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++){
                    var p=floor.offset(x,0,z);
                    if(x*x+z*z<=5&&state.inside(Vec3.atCenterOf(p))&&WorldEffects.inWorld(level,p))
                        cracked|=state.crack(level,p);
                }
                if(cracked)Payloads.cue(level,caster,skill,cast,Payloads.Cue.TERRAIN,stop,stop,2,cursor,subject,rank);
                if(original!=null&&cursor<9&&original.distanceToSqr(stop)<9){
                    original.invulnerableTime=0;
                    original.hurt(npc.damageSources().indirectMagic(npc,npc),Math.max(8f,original.getMaxHealth()*0.08f));
                }
            }
            if(cursor==9){
                state.finishedArrows();
                if(original!=null){
                    original.invulnerableTime=0;
                    original.hurt(npc.damageSources().indirectMagic(npc,npc),Math.max(1,original.getHealth()));
                    original.getNavigation().stop();
                }
            }
            cursor++;
            locked=false;
            lockedFrom=null;
            lockedEnd=null;
            state.setDirty();
            return cursor<10;
        }

        CompoundTag save(){
            var tag=new CompoundTag();
            tag.putString("Kind",kind.name());
            tag.putUUID("Caster",caster);
            tag.put("Start",OthinusRewrite.vector(start));
            tag.put("End",OthinusRewrite.vector(end));
            tag.putLong("Began",began);
            tag.putInt("Cursor",cursor);
            tag.putBoolean("Locked",locked);
            tag.putInt("ArrowLockCursor",arrowLockedCursor);
            if(lockedFrom!=null)tag.put("LockedFrom",OthinusRewrite.vector(lockedFrom));
            if(lockedEnd!=null)tag.put("LockedEnd",OthinusRewrite.vector(lockedEnd));
            return tag;
        }

        static Attack read(CompoundTag tag){
            boolean locked=tag.contains("Locked")?tag.getBoolean("Locked"):true;
            int arrowLock=tag.contains("ArrowLockCursor")?tag.getInt("ArrowLockCursor"):-1;
            Vec3 lFrom=tag.contains("LockedFrom")?OthinusRewrite.vector(tag.getCompound("LockedFrom")):null;
            Vec3 lEnd=tag.contains("LockedEnd")?OthinusRewrite.vector(tag.getCompound("LockedEnd")):null;
            return new Attack(Kind.valueOf(tag.getString("Kind")),tag.getUUID("Caster"),
                    OthinusRewrite.vector(tag.getCompound("Start")),OthinusRewrite.vector(tag.getCompound("End")),
                    tag.getLong("Began"),tag.getInt("Cursor"),locked,arrowLock,lFrom,lEnd);
        }
    }

    private OthinusDuel(){}
}
