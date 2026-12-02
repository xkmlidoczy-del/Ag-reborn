package cn.academy.biohum;

import static cn.academy.biohum.Payloads.Cue.*;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

import java.util.UUID;

/** Authoritative conditions and execution for character-specific arts (including P3 prototype expansions). */
final class CharacterArts {
    private static final String WING_SCREEN="BioHumWingScreenUntil";
    private static final String TRIP_TARGET="BioHumTripTarget";
    private static final String TRIP_UNTIL="BioHumTripUntil";
    private static final String CURSE_TARGET="BioHumKarmaTarget";
    private static final String CURSE_UNTIL="BioHumKarmaUntil";
    private static final String CURSE_SOURCE="BioHumKarmaSource";
    private static final String AIM_SHARED="BioHumAimShared";
    private static final String AIM_EXPIRES="BioHumAimExpires";

    static boolean threatenedBy(HumNpc npc, LivingEntity target) {
        if(target==null||!npc.validTarget(target))return false;
        return target instanceof Mob mob && mob.getTarget()==npc
                || target instanceof net.minecraft.server.level.ServerPlayer player
                    && (CombatTactics.visibleMeleeThreat(npc, player) || CombatTactics.visibleRangedThreat(npc, player))
                || npc.getLastHurtByMob()==target && npc.tickCount-npc.getLastHurtByMobTimestamp()<90;
    }

    static boolean marked(HumNpc npc, LivingEntity target) {
        var data=npc.getPersistentData();
        return target!=null&&npc.hasLineOfSight(target)&&data.hasUUID(TRIP_TARGET)&&data.getUUID(TRIP_TARGET).equals(target.getUUID())
                &&data.getLong(TRIP_UNTIL)>npc.level().getGameTime();
    }

    static boolean hasIncomingProjectile(HumNpc npc, double radius) {
        var level=(ServerLevel)npc.level();
        return !level.getEntitiesOfClass(Projectile.class,npc.getBoundingBox().inflate(radius),
                p->!p.onGround()&&p.getOwner()!=npc&&(p.getOwner()==null||!npc.ally(p.getOwner()))
                        &&p.getDeltaMovement().lengthSqr()>.02).isEmpty();
    }

    static boolean allows(HumNpc npc, Skills.Skill skill, LivingEntity target, Vec3 aim) {
        var level=(ServerLevel)npc.level();
        boolean open=target!=null&&npc.validTarget(target)&&npc.hasLineOfSight(target);
        return switch(skill.id()){
            case "bat_home_run_deflect" -> (open&&npc.distanceTo(target)<=skill.range()) || hasIncomingProjectile(npc, 9.5);
            case "iron_sand_whip_sweep" -> open&&npc.distanceTo(target)<=skill.range();
            case "nana_wire_dome" -> open || hasIncomingProjectile(npc, 18.0);
            case "vector_airlift" -> npc.onGround()&&WorldEffects.inWorld(level,npc.blockPosition().above(3))
                    &&level.noCollision(npc,npc.getBoundingBox().expandTowards(0,1.65,0));
            case "vector_headwind","saint_intercept","aleister_spiritual_trip","aleister_spiritual_rapier" -> open;
            case "electro_magnetic_dash" -> magneticContact(npc,aim)!=null || findNearbyMagneticBlock(level,npc)!=null || npc.getOffhandItem().is(Items.IRON_NUGGET);
            case "iron_sand_lash" -> open&&npc.getOffhandItem().is(Items.IRON_NUGGET)&&npc.getOffhandItem().getCount()>=2;
            case "meltdowner_scatter" -> npc.getOffhandItem().is(Items.AMETHYST_SHARD)
                    &&npc.position().distanceToSqr(aim)>5.4*5.4;
            case "dark_feather_fan" -> open&&!npc.wings().isEmpty();
            case "dark_matter_screen" -> !npc.wings().isEmpty();
            case "rune_relay" -> runeSite(npc,aim)!=null&&npc.getOffhandItem().is(BioHum.RUNE_CARD.get())
                    &&npc.runes.stream().map(level::getEntity).anyMatch(e->e instanceof RuneAnchor r&&r.isAlive());
            case "fire_sever" -> open&&npc.getMainHandItem().is(BioHum.FLAME_SWORD.get())
                    &&npc.flameUntil>level.getGameTime();
            case "saint_water_guard" -> water(npc)!=null
                    &&npc.getPersistentData().getLong("BioHumMercySuppressed")<=level.getGameTime();
            case "holy_right_intercept" -> open&&threatenedBy(npc,target);
            case "bethlehem_relic_survey" -> npc.getOffhandItem().is(BioHum.RELIC.get());
            case "aleister_vitals" -> npc.suspended();
            case "aleister_interlock" -> npc.suspended()&&npc.chamberInstalled()&&threatenedBy(npc,target)
                    &&WindowlessBuilding.clearPort(npc,target);
            case "aleister_staff" -> open&&npc.getMainHandItem().is(BioHum.BLASTING_ROD.get());
            case "aleister_karma" -> open&&!npc.getPersistentData().hasUUID(CURSE_TARGET);
            case "vector_air_intercept","iron_sand_intercept" -> open
                    &&(!target.onGround()&&target.getY()>npc.getY()+1||approaching(npc,target)!=null)
                    &&(!skill.id().equals("iron_sand_intercept")
                        ||npc.getOffhandItem().is(Items.IRON_NUGGET)&&npc.getOffhandItem().getCount()>=2);
            case "iron_sand_deconstruct" -> open&&target instanceof Construct&&ironColossus(npc)!=null;
            case "aim_share" -> target!=null&&npc.getPersistentData().hasUUID("AimSubject")
                    &&npc.getPersistentData().getUUID("AimSubject").equals(target.getUUID())
                    &&npc.getPersistentData().getLong("BioHumAimTrackedUntil")>level.getGameTime()&&mugino(npc)!=null;
            case "meltdowner_aim_relay" -> open&&npc.getPersistentData().hasUUID(AIM_SHARED)
                    &&npc.getPersistentData().getUUID(AIM_SHARED).equals(target.getUUID())
                    &&npc.getPersistentData().getLong(AIM_EXPIRES)>level.getGameTime();
            case "material_counterform" -> npc.getHealth()<npc.getMaxHealth()*.85f
                    &&npc.getLastHurtByMob()!=null&&npc.tickCount-npc.getLastHurtByMobTimestamp()<100;
            case "holy_right_close" -> open&&threatenedBy(npc,target);
            case "curtana_interpose" -> open&&threatenedBy(npc,target)
                    &&WorldEffects.inside(level,npc.position(),WorldEffects.RegionKind.TERRITORY);
            case "amakusa_lance_cover" -> target instanceof HumNpc other&&isAmakusa(other)&&other!=npc
                    &&(other.getTarget()!=null||other.getLastHurtByMob()!=null);
            case "rune_fire_screen" -> open&&npc.flameUntil>level.getGameTime()
                    &&npc.getMainHandItem().is(BioHum.FLAME_SWORD.get())
                    &&npc.runes.stream().map(level::getEntity).anyMatch(e->e instanceof RuneAnchor r&&r.isAlive()&&r.distanceTo(target)<5);
            case "thunder_arc_parry" -> open;
            case "wonderland_corridor" -> WorldEffects.inside(level,aim,WorldEffects.RegionKind.WONDERLAND);
            case "ars_magna_mute" -> open&&target instanceof HumNpc other&&!other.casting().isEmpty()
                    &&npc.getOffhandItem().is(Items.GOLD_NUGGET)&&!npc.windDisrupted();
            case "seven_walled_tomb" -> true;
            case "secret_chief_command","artificial_halo_suppression","alice_door_bridge","bain_marie_transmute" ->
                    WorldEffects.inWorld(level,BlockPos.containing(aim));
            case "zero_thorns_parry","succubus_tail_parry","shadow_swallow_counter","bandage_divide_storm",
                 "theosophy_earth_cradle","steward_spatial_tray" -> open || hasIncomingProjectile(npc,14.0);
            case "ib_feint_dash","dragon_eight_jaw_cage","black_wing_slam","white_wing_halo_lance",
                 "fading_crossbow_echo","dark_matter_rhino_wave","aurora_rising_leap","sample_shoggoth_wave",
                 "cyborg_vector_shift","horus_aeon_refraction","magick_flaming_sword","wind_hammer_tempest",
                 "flour_bastion_shift","hlidskjalf_step","maid_sonic_suplex","valkyrie_swan_charge",
                 "comet_mudra_crash","taishang_treasure_barrage" -> open;
            case "delusion_decoy_toss" -> WorldEffects.inWorld(level,BlockPos.containing(aim));
            case "cleaner_spin_trip","occult_souvenir_charm","gentle_scold_calm","defibrillator_shock",
                 "church_sanctuary_hymn","understander_dodge_cue","network_shield_link","iron_forehead_guard",
                 "miko_purify_barrier","coin_bag_cushion","mercy_teleport_escape","papal_sanctuary_repel" -> true;
            case "pattern_read_parry","sanctuary_feather_wall","fairytale_mirror_ward","dawn_symbolic_shield",
                 "dainsleif_sheath_shock","wheel_barricade_slam","antiskill_flashbang","camera_flash_blind" ->
                    open || hasIncomingProjectile(npc,12.0);
            case "board_tactical_veto","flaw_expose_shot","hallucination_clone_step","bomber_lance_vault",
                 "heart_scale_repel","lotus_vault_strike","krest_saw_cleave","steel_wing_dive",
                 "royal_decoy_dispatch","whistle_redirect","necessarius_hair_whip" -> open;
            default -> Rc9CosmicArts.allows(npc,skill,target,aim);
        };
    }

    static boolean apply(HumNpc npc, Skills.Skill skill, LivingEntity target, Vec3 at, Vec3 origin, UUID issuer) {
        var level=(ServerLevel)npc.level();
        long now=level.getGameTime();
        int time=skill.duration();
        Vec3 direction=at.subtract(origin).lengthSqr()<1e-5?Vec3.directionFromRotation(0,npc.castYaw()):at.subtract(origin).normalize();
        Vec3 side=direction.cross(new Vec3(0,1,0)).normalize();
        if(side.lengthSqr()<1e-5)side=new Vec3(1,0,0);
        var data=npc.getPersistentData();
        float scaledPower=RosterBalance.skillPower(npc,skill);

        switch(skill.id()){
            case "bat_home_run_deflect" -> {
                // Saten's aluminum baseball bat 3D OBB home-run projectile deflection & rusher knockback
                var batObb=ObbSweep.Box3D.frontArc(npc.position().add(0,0.95,0),npc.castYaw(),6.4,3.1,2.0);
                int deflected=0;
                for(var proj:ObbSweep.collect(level,Projectile.class,batObb,
                        p->!p.onGround()&&p.getOwner()!=npc&&(p.getOwner()==null||!npc.ally(p.getOwner())))){
                    Vec3 shooterPos=proj.getOwner() instanceof LivingEntity owner&&owner.isAlive()
                            ?owner.getEyePosition():origin.add(direction.scale(18.0));
                    Vec3 returnDir=shooterPos.subtract(proj.position()).normalize();
                    if(returnDir.lengthSqr()<1e-4)returnDir=direction;
                    double speed=Math.max(1.35,proj.getDeltaMovement().length()*1.65);
                    proj.setOwner(npc);
                    proj.setDeltaMovement(returnDir.scale(speed));
                    proj.hasImpulse=true;
                    cue(npc,skill,REFLECT,proj.position(),proj.position().add(returnDir.scale(5.0)),1.15f);
                    deflected++;
                }
                int struck=0;
                for(var foe:ObbSweep.collect(level,LivingEntity.class,batObb,e->e!=npc&&npc.validTarget(e))){
                    if(foe.hurt(npc.damageSources().mobAttack(npc),scaledPower)){
                        CombatSkills.shove(foe,npc.position(),1.48);
                        if(foe instanceof HumNpc otherNpc&&otherNpc.balanceStats().tier().rank<=2)otherNpc.interrupt();
                        cue(npc,skill,IMPACT,foe.getBoundingBox().getCenter(),foe.getBoundingBox().getCenter(),1.05f);
                        struck++;
                    }
                }
                npc.parryUntil=now+14;
                Vec3 arcEnd=origin.add(direction.scale(5.2));
                cue(npc,skill,deflected>0?PARRY:BEAM,origin,arcEnd,1.25f);
                return deflected>0||struck>0||target!=null;
            }
            case "iron_sand_whip_sweep" -> {
                ApexArtsManager.startWindDeflectZone(level,npc,npc.position(),8.5,55);
                // Mikoto's 22m 130-degree magnetized iron-sand whip fan sweep (mid-close crowd & projectile control)
                var whipObb=ObbSweep.Box3D.frontArc(npc.position().add(0,0.85,0),npc.castYaw(),
                        Math.min(18.5,skill.range()),7.6,2.6);
                for(var proj:ObbSweep.collect(level,Projectile.class,whipObb,
                        p->!p.onGround()&&p.getOwner()!=npc&&(p.getOwner()==null||!npc.ally(p.getOwner())))){
                    Vec3 pPos=proj.position();
                    proj.discard();
                    cue(npc,skill,PARRY,pPos,pPos,0.75f);
                }
                int hits=0;
                for(var foe:ObbSweep.collect(level,LivingEntity.class,whipObb,
                        e->e!=npc&&npc.validTarget(e)&&npc.hasLineOfSight(e))){
                    if(foe.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower)){
                        CombatSkills.shove(foe,npc.position(),1.22);
                        foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,45,1),npc);
                        cue(npc,skill,IMPACT,foe.getBoundingBox().getCenter(),foe.getBoundingBox().getCenter(),1.05f);
                        hits++;
                    }
                }
                Vec3 sweepEnd=origin.add(direction.scale(Math.min(16.0,skill.range())));
                cue(npc,skill,BEAM,origin,sweepEnd,(float)skill.radius());
                return hits>0||target!=null;
            }
            case "nana_wire_dome" -> {
                // Kanzaki's 18m 3D geodesic steel-wire anti-air & projectile interception dome
                double r=Math.max(12.0,skill.radius());
                Vec3 center=npc.position();
                int intercepted=0;
                for(var proj:level.getEntitiesOfClass(Projectile.class,npc.getBoundingBox().inflate(r),
                        p->!p.onGround()&&p.getOwner()!=npc&&(p.getOwner()==null||!npc.ally(p.getOwner())))){
                    Vec3 pPos=proj.position();
                    proj.discard();
                    cue(npc,skill,PARRY,pPos,pPos,0.85f);
                    intercepted++;
                }
                int pinned=0;
                for(var foe:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(r),
                        e->e!=npc&&npc.validTarget(e)&&e.distanceToSqr(npc)<=r*r&&npc.hasLineOfSight(e))){
                    if(!foe.onGround()){
                        Vec3 v=foe.getDeltaMovement();
                        foe.setDeltaMovement(v.x*0.28,Math.min(v.y,-0.92),v.z*0.28);
                        foe.hurtMarked=true;
                    }
                    foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,time,2),npc);
                    if(foe.hurt(npc.damageSources().mobAttack(npc),scaledPower)){
                        cue(npc,skill,IMPACT,foe.getBoundingBox().getCenter(),foe.getBoundingBox().getCenter(),0.95f);
                        pinned++;
                    }
                }
                npc.parryUntil=now+24;
                field(npc,skill,center,(float)r);
                return intercepted>0||pinned>0||target!=null;
            }
            case "vector_airlift" -> {
                npc.setDeltaMovement(npc.getLookAngle().multiply(.46,0,.46).add(0,1.27,0));
                npc.hasImpulse=true;
                npc.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,time,0,false,false),npc);
                for(int i=0;i<3;i++)cue(npc,skill,MOVE,npc.position(),npc.position().add(0,1.5+i*.8,0),1.15f);
                field(npc,skill,npc.position(),(float)skill.radius());
                return true;
            }
            case "vector_headwind" -> {
                var line=SkillTrajectory.beam(npc,skill,origin,at,issuer,false,null,true);
                for(var shot:level.getEntitiesOfClass(Projectile.class,new AABB(origin,line.end()).inflate(skill.radius()),
                        p->!p.onGround()&&(p.getOwner()==null||!npc.ally(p.getOwner()))
                                &&p.getDeltaMovement().lengthSqr()>.02)){
                    Vec3 projected=origin.add(direction.scale(Math.max(0,shot.position().subtract(origin).dot(direction))));
                    if(shot.distanceToSqr(projected)>skill.radius()*skill.radius()||
                            SkillTrajectory.surface(level,origin,shot.position()).block()!=null)continue;
                    Vec3 turn=shot.position().subtract(projected).add(direction.scale(.6)).normalize();
                    shot.setDeltaMovement(turn.scale(Math.max(.62,shot.getDeltaMovement().length())));
                    shot.hasImpulse=true;
                    cue(npc,skill,REFLECT,shot.position(),shot.position().add(turn.scale(2)),.32f);
                }
                if(target!=null&&line.hits()>0)CombatSkills.shove(target,npc.position(),1.23);
                return true;
            }
            case "electro_magnetic_dash" -> {
                var hit=magneticContact(npc,at);
                Vec3 anchorPos = hit != null ? hit.position() : findNearbyMagneticBlock(level,npc);
                Vec3 travel;
                if(anchorPos != null){
                    travel = anchorPos.subtract(npc.getEyePosition()).normalize();
                } else {
                    // Iron-sand electromagnetic repulsion lateral/backstep dash away from rusher
                    travel = (target != null && npc.distanceTo(target) < 6.5)
                            ? npc.position().subtract(target.position()).multiply(1,0,1).normalize().add(side.scale(0.55)).normalize()
                            : direction;
                    anchorPos = origin.add(travel.scale(7.5));
                }
                npc.setDeltaMovement(travel.scale(1.38).add(0,.32,0));
                npc.hasImpulse=true;
                npc.hurtMarked=true;
                npc.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,45,0,false,false),npc);
                cue(npc,skill,BEAM,origin,anchorPos,.35f);
                cue(npc,skill,MOVE,npc.position(),npc.position().add(travel.scale(5.5)),1.1f);
                return true;
            }
            case "iron_sand_lash" -> {
                npc.getOffhandItem().shrink(2);
                for(int i=-1;i<=1;i++){
                    var sweep=origin.add(side.scale(i*.28)).add(0,i*.12,0);
                    SkillTrajectory.directed(npc,skill,sweep,at.add(side.scale(i*1.08)),skill.range(),
                            scaledPower,issuer,false,WorldEffects.Change.BREAK,true);
                }
                return true;
            }
            case "meltdowner_scatter" -> {
                Vec3 lens=origin.add(direction.scale(5.2));
                if(SkillTrajectory.surface(level,origin,lens).block()!=null
                        ||SkillTrajectory.loadedEnd(level,origin,lens).distanceToSqr(lens)>.003)return false;
                var feed=SkillTrajectory.directed(npc,skill,origin,lens,5.2,scaledPower,issuer,false,null,true);
                if(feed.end().distanceToSqr(lens)>.04)return false;
                npc.getOffhandItem().shrink(1);
                cue(npc,skill,IMPACT,lens,lens,1.46f);
                for(int i=-3;i<=3;i++){
                    Vec3 ray=direction.yRot(i*.082f).add(0,i==0?0:Math.sin(i*2.05)*.034,0);
                    SkillTrajectory.directed(npc,skill,lens,lens.add(ray),skill.range()-5,scaledPower,
                            issuer,true,WorldEffects.Change.SCORCH,true);
                }
                return true;
            }
            case "dark_feather_fan" -> {
                for(int wing:new int[]{-1,1})for(int i=0;i<3;i++){
                    Vec3 start=origin.add(side.scale(wing*(.58+i*.26))).add(0,.22+i*.19,0);
                    if(SkillTrajectory.surface(level,npc.getEyePosition(),start).block()!=null)continue;
                    SkillTrajectory.directed(npc,skill,start,at.add(side.scale(wing*i*.72)).add(0,i*.14,0),
                            skill.range(),scaledPower,issuer,false,null,true);
                }
                return true;
            }
            case "dark_matter_screen" -> {
                data.putLong(WING_SCREEN,now+time);
                npc.foldWingsUntil(now+time);
                field(npc,skill,npc.position(),(float)skill.radius());
                return true;
            }
            case "rune_relay" -> {
                var pos=runeSite(npc,at);
                if(pos==null)return false;
                var source=WorldEffects.Source.of(npc,issuer);
                if(WorldEffects.interactor(level,source,pos)==null)return false;
                var rune=BioHum.RUNE.get().create(level);
                rune.bind(npc,skill.id());
                rune.expires=now+time;
                rune.setPos(Vec3.atBottomCenterOf(pos));
                if(!level.addFreshEntity(rune))return false;
                npc.runes.removeIf(id->!(level.getEntity(id) instanceof RuneAnchor r)||!r.isAlive());
                npc.runes.add(rune.getUUID());
                level.getEntitiesOfClass(FlameFamiliar.class,npc.getBoundingBox().inflate(56),
                        familiar->npc.getUUID().equals(familiar.creator)).forEach(familiar->{
                    familiar.anchors.removeIf(id->!(level.getEntity(id) instanceof RuneAnchor r)||!r.isAlive());
                    familiar.anchors.add(rune.getUUID());
                });
                npc.getOffhandItem().shrink(1);
                field(npc,skill,rune.position(),(float)skill.radius());
                return true;
            }
            case "fire_sever" -> {
                for(int i=-1;i<=1;i++){
                    var ray=SkillTrajectory.directed(npc,skill,origin,at.add(side.scale(i*.8)),skill.range(),
                            scaledPower,issuer,false,null,true);
                    if(i==0&&ray.hits()>0&&target.getBoundingBox().inflate(.18).contains(ray.end()))
                        target.igniteForSeconds(3);
                }
                return true;
            }
            case "saint_intercept" -> {
                Vec3 start=npc.position();
                Vec3 toward=at.subtract(start).multiply(1,0,1).normalize();
                double length=Math.min(22.0,npc.distanceTo(target)-1.4);
                Vec3 landing=null;
                for(double step=.5;step<=length;step+=.5){
                    Vec3 p=start.add(toward.scale(step));
                    if(!WorldEffects.inWorld(level,BlockPos.containing(p))||
                            !level.noCollision(npc,npc.getBoundingBox().move(p.subtract(start))))break;
                    if(Abilities.safeDestination(npc,p))landing=p;
                }
                if(landing==null||!Abilities.teleport(npc,landing,false))return false;
                cue(npc,skill,MOVE,start.add(0,.24,0),landing.add(0,.24,0),1.35f);
                if(npc.distanceTo(target)<3.2&&npc.hasLineOfSight(target)
                        &&target.hurt(npc.damageSources().mobAttack(npc),scaledPower)){
                    cue(npc,skill,IMPACT,at,at,1.15f);
                }
                return true;
            }
            case "saint_water_guard" -> {
                var source=water(npc);
                if(source==null)return false;
                npc.clearFire();
                npc.addShield(npc.maxShield()*0.45f,1.35f);
                cue(npc,skill,BEAM,Vec3.atCenterOf(source),npc.getEyePosition(),.31f);
                field(npc,skill,npc.position(),(float)skill.radius());
                return true;
            }
            case "holy_right_intercept" -> {
                double power=scaledPower+Math.max(0,1-npc.getHealth()/npc.getMaxHealth())*scaledPower*.75;
                var strike=SkillTrajectory.directed(npc,skill,origin,at,skill.range(),power,issuer,false,null,true);
                if(strike.hits()==0)return false;
                if(target.getBoundingBox().inflate(.18).contains(strike.end())){
                    if(target instanceof HumNpc other)other.interrupt();
                    CombatSkills.shove(target,npc.position(),.8);
                }
                return true;
            }
            case "bethlehem_relic_survey" -> {
                var player=CombatSkills.audience(npc,issuer);
                boolean sky=level.canSeeSky(npc.blockPosition().above());
                if(player!=null)npc.tell(player,"遗物已验明 · "+(sky?"天顶畅通":"上方有遮挡"));
                field(npc,skill,npc.position(),(float)skill.radius());
                return true;
            }
            case "aleister_vitals" -> {
                npc.chamberSignal(1,90);
                var player=CombatSkills.audience(npc,issuer);
                if(player!=null)npc.tell(player,"培养液循环正常；生命 "+Math.round(npc.getHealth())+" / "+
                        Math.round(npc.getMaxHealth())+(npc.chamberInstalled()?"；楼内联锁在线":"；离线展舱"));
                field(npc,skill,npc.position().add(0,.2,0),(float)skill.radius());
                return true;
            }
            case "aleister_interlock" -> {
                if(!WindowlessBuilding.clearPort(npc,target))return false;
                npc.chamberSignal(2,80);
                if(target instanceof HumNpc other)other.interrupt();
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,time,1),npc);
                npc.addShield(npc.maxShield()*0.45f,1.35f);
                cue(npc,skill,BEAM,origin,at,.34f);
                field(npc,skill,target.position(),(float)skill.radius());
                return true;
            }
            case "aleister_spiritual_trip","aleister_spiritual_rapier" -> {
                if(blockedByRightHand(npc,target,origin,at))return false;
                data.putUUID(TRIP_TARGET,target.getUUID());data.putLong(TRIP_UNTIL,now+time);
                target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,time,0,false,false),npc);
                if(target instanceof net.minecraft.server.level.ServerPlayer viewer)
                    Payloads.privateCue(npc,viewer,skill.id(),ILLUSION,target.getEyePosition());
                var point=target.getBoundingBox().getCenter();
                if(target.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower))
                    cue(npc,skill,IMPACT,point,point,.68f);
                return true;
            }
            case "aleister_staff" -> {
                if(SkillTrajectory.surface(level,origin,at).block()!=null||blockedByRightHand(npc,target,origin,at))return false;
                boolean amplification=marked(npc,target);
                if(amplification){
                    data.remove(TRIP_TARGET);data.remove(TRIP_UNTIL);
                }
                boolean hurt=target.hurt(npc.damageSources().indirectMagic(npc,npc),(float)(scaledPower*(amplification?2.7:1)));
                if(hurt){
                    cue(npc,skill,IMPACT,at,at,amplification?1.42f:.78f);
                    if(amplification)field(npc,skill,target.position(),1.2f);
                }
                return hurt;
            }
            case "aleister_karma" -> {
                if(blockedByRightHand(npc,target,origin,at))return false;
                data.putUUID(CURSE_TARGET,target.getUUID());data.putLong(CURSE_UNTIL,now+time);
                target.getPersistentData().putUUID(CURSE_SOURCE,npc.getUUID());
                cue(npc,skill,BEAM,origin,at,.23f);
                return true;
            }
            case "vector_air_intercept","iron_sand_intercept" -> {
                boolean iron=skill.id().startsWith("iron_");
                var shot=approaching(npc,target);
                if(iron)npc.getOffhandItem().shrink(2);
                if(shot!=null){
                    Vec3 contact=shot.position();
                    if(iron)shot.discard();
                    else {shot.setDeltaMovement(shot.getDeltaMovement().scale(-.62).add(0,-.22,0));shot.hasImpulse=true;}
                    cue(npc,skill,BEAM,origin,contact,.22f);
                    cue(npc,skill,REFLECT,contact,contact.add(0,-1,0),.6f);
                    return true;
                }
                var line=SkillTrajectory.beam(npc,skill,origin,at,issuer,false,null,true);
                if(line.hits()==0)return false;
                var v=target.getDeltaMovement();
                target.setDeltaMovement(v.x*.44,Math.min(v.y,-.42),v.z*.44);target.hurtMarked=true;
                return true;
            }
            case "iron_sand_deconstruct" -> {
                var source=ironColossus(npc);
                if(source==null||SkillTrajectory.surface(level,source.getEyePosition(),at).block()!=null)return false;
                double before=target.getHealth();
                var hit=SkillTrajectory.directed(npc,skill,source.getEyePosition(),at,skill.range(),
                        scaledPower,issuer,false,null,true);
                if(hit.hits()==0)return false;
                if(target.getHealth()<before&&target.getHealth()<=0)npc.spawnAtLocation(new ItemStack(Items.IRON_NUGGET,3));
                return true;
            }
            case "aim_share" -> {
                var next=mugino(npc);
                if(next==null)return false;
                next.getPersistentData().putUUID(AIM_SHARED,target.getUUID());
                next.getPersistentData().putLong(AIM_EXPIRES,now+time);
                if(next.getTarget()==null||!next.validTarget(next.getTarget()))next.setTarget(target);
                cue(npc,skill,MOVE,origin,next.getEyePosition(),.36f);
                return true;
            }
            case "meltdowner_aim_relay" -> {
                data.remove(AIM_SHARED);data.remove(AIM_EXPIRES);
                return SkillTrajectory.beam(npc,skill,origin,at,issuer,false,WorldEffects.Change.SCORCH,true).hits()>0;
            }
            case "material_counterform" -> {
                npc.heal(scaledPower);
                data.putLong("BioHumMaterialShell",now+time);
                var attacker=npc.getLastHurtByMob();
                if(attacker!=null&&npc.validTarget(attacker)&&npc.distanceTo(attacker)<skill.radius()
                        &&npc.hasLineOfSight(attacker))CombatSkills.shove(attacker,npc.position(),.67);
                field(npc,skill,npc.position(),(float)skill.radius());
                return true;
            }
            case "holy_right_close","thunder_arc_parry","rune_fire_screen","curtana_interpose" -> {
                Vec3 end=SkillTrajectory.surface(level,origin,at).position();
                if(end.distanceToSqr(at)>.1)return false;
                double radius=skill.radius();
                int stopped=0;
                for(var projectile:level.getEntitiesOfClass(Projectile.class,new AABB(origin,at).inflate(radius),
                        p->p.getOwner()!=npc&&(p.getOwner()==null||!npc.ally(p.getOwner()))&&!p.onGround())){
                    if(SkillTrajectory.surface(level,origin,projectile.position()).block()!=null)continue;
                    Vec3 p=projectile.position();
                    projectile.discard();
                    cue(npc,skill,PARRY,p,p,.7f);
                    stopped++;
                }
                boolean hurt=target.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower);
                if(hurt){
                    cue(npc,skill,IMPACT,at,at,.86f);
                    if(skill.id().equals("holy_right_close"))CombatSkills.shove(target,npc.position(),.91);
                    if(skill.id().equals("rune_fire_screen"))target.igniteForSeconds(3);
                }
                if(hurt||stopped>0)cue(npc,skill,BEAM,origin,at,.34f);
                return hurt||stopped>0;
            }
            case "amakusa_lance_cover" -> {
                LivingEntity threat=target instanceof Mob other&&other.getTarget()!=null?other.getTarget():target.getLastHurtByMob();
                if(!npc.validTarget(threat))return false;
                if(target instanceof HumNpc allyNpc)allyNpc.addShield(allyNpc.maxShield()*0.35f,1.25f);
                npc.setTarget(threat);
                cue(npc,skill,MOVE,origin,target.getEyePosition(),.41f);
                return true;
            }
            case "wonderland_corridor" -> {
                var move=at.subtract(npc.position()).multiply(1,0,1).normalize();
                int changed=0;
                for(int i=0;i<skill.radius();i++){
                    BlockPos pos=BlockPos.containing(at.add(move.scale(i)).add(0,-.6,0));
                    if(!WorldEffects.inWorld(level,pos)||!WorldEffects.inside(level,Vec3.atCenterOf(pos),WorldEffects.RegionKind.WONDERLAND))break;
                    if(level.getBlockState(pos).is(Blocks.AMETHYST_BLOCK))continue;
                    if(!level.getBlockState(pos).isAir())break;
                    if(WorldEffects.edit(level,WorldEffects.Source.of(npc,issuer),pos,WorldEffects.Change.FORM,3,time)){
                        Vec3 p=Vec3.atCenterOf(pos);
                        cue(npc,skill,TERRAIN,p,p,.86f);changed++;
                    }
                }
                return changed>0;
            }
            case "ars_magna_mute" -> {
                if(!(target instanceof HumNpc other)||!other.interrupt())return false;
                npc.getOffhandItem().shrink(1);
                cue(npc,skill,BEAM,origin,other.getEyePosition(),.26f);
                return true;
            }
            default -> {return applyApexP4(npc,skill,target,at,origin,direction,side,issuer,scaledPower);}
        }
    }

    private static boolean applyApexP4(HumNpc npc,Skills.Skill skill,LivingEntity target,Vec3 at,Vec3 origin,
                                       Vec3 direction,Vec3 side,UUID issuer,float scaledPower){
        var level=(ServerLevel)npc.level();
        long now=level.getGameTime();
        int time=Math.max(40,skill.duration());
        var data=npc.getPersistentData();
        return switch(skill.id()){
            case "ib_feint_dash" -> {
                if(target==null)yield false;
                EncounterDomainManager.get(level).dispelNear(level,npc.position(),9.0);
                Vec3 land=CombatSkills.ground(level,target.position().subtract(direction.scale(1.65)));
                if(Abilities.safeDestination(npc,land))Abilities.teleport(npc,land,false);
                for(var p:level.getEntitiesOfClass(Projectile.class,npc.getBoundingBox().inflate(4.5),
                        pr->!pr.onGround()&&pr.getOwner()!=npc))p.discard();
                var feintSrc=new net.minecraft.world.damagesource.DamageSource(
                        level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
                                .getHolderOrThrow(RosterMove.FEINT),npc);
                if(target instanceof HumNpc other){other.setShield(0f);other.interrupt();}
                boolean hurt=target.hurt(feintSrc,scaledPower);
                if(hurt)CombatSkills.shove(target,npc.position(),1.15);
                npc.guardUntil=now+36;
                cue(npc,skill,BEAM,origin,target.getBoundingBox().getCenter(),1.35f);
                yield true;
            }
            case "dragon_eight_jaw_cage" -> {
                var cage=ObbSweep.Box3D.frontArc(npc.position().add(0,1.1,0),npc.castYaw(),
                        Math.min(42.0,skill.range()),14.5,4.8);
                for(var pr:ObbSweep.collect(level,Projectile.class,cage,p->!p.onGround()&&p.getOwner()!=npc))pr.discard();
                for(var r:level.getEntitiesOfClass(RuneAnchor.class,npc.getBoundingBox().inflate(24.0),
                        rn->rn.isAlive()&&!npc.getUUID().equals(rn.creator)))r.discard();
                int hitCount=0;
                for(var foe:ObbSweep.collect(level,LivingEntity.class,cage,e->e!=npc&&npc.validTarget(e))){
                    if(foe instanceof HumNpc otherNpc)otherNpc.setShield(Math.max(0f,otherNpc.shield()*0.25f));
                    if(foe.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower)){
                        CombatSkills.shove(foe,npc.position(),1.65);
                        cue(npc,skill,IMPACT,foe.getBoundingBox().getCenter(),foe.getBoundingBox().getCenter(),1.45f);
                        hitCount++;
                    }
                }
                npc.addShield(npc.maxShield()*0.35f,1.2f);
                cue(npc,skill,BEAM,origin,at,2.4f);
                field(npc,skill,npc.position(),(float)skill.radius());
                yield hitCount>0||target!=null;
            }
            case "black_wing_slam" -> {
                npc.spreadWings("black_wings",time);
                var wingArc=ObbSweep.Box3D.frontArc(npc.position().add(0,1.1,0),npc.castYaw(),26.0,11.0,4.5);
                for(var foe:ObbSweep.collect(level,LivingEntity.class,wingArc,e->e!=npc&&npc.validTarget(e))){
                    if(foe.hurt(npc.damageSources().mobAttack(npc),scaledPower)){
                        foe.push(direction.x*1.45,0.78,direction.z*1.45);
                        foe.hurtMarked=true;
                        cue(npc,skill,IMPACT,foe.getBoundingBox().getCenter(),foe.getBoundingBox().getCenter(),1.35f);
                    }
                }
                WorldEffects.area(level,WorldEffects.Source.of(npc,issuer),CombatSkills.ground(level,at),
                        Math.min(8.0,skill.radius()*0.5),1.5,WorldEffects.Change.BREAK,scaledPower*0.2,time);
                cue(npc,skill,BEAM,origin,at,1.85f);
                field(npc,skill,npc.position(),(float)skill.radius());
                yield true;
            }
            case "white_wing_halo_lance" -> {
                npc.spreadWings("white_wings",time);
                npc.addShield(npc.maxShield()*0.45f,1.35f);
                npc.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,time,0),npc);
                SkillTrajectory.directed(npc,skill,origin.add(0,2.5,0),at,skill.range(),scaledPower,
                        issuer,true,WorldEffects.Change.BREAK,true);
                field(npc,skill,at,(float)skill.radius());
                yield true;
            }
            case "fading_crossbow_echo" -> {
                for(int i=-2;i<=2;i++){
                    Vec3 dir=direction.yRot(i*0.085f);
                    SkillTrajectory.directed(npc,skill,origin,origin.add(dir.scale(skill.range())),
                            skill.range(),scaledPower*0.52,issuer,true,null,true);
                }
                field(npc,skill,at,(float)skill.radius());
                yield true;
            }
            case "secret_chief_command" -> {
                double r=Math.max(12.0,skill.radius());
                for(var e:level.getEntitiesOfClass(LivingEntity.class,new AABB(at,at).inflate(r),LivingEntity::isAlive)){
                    if(e==npc||npc.ally(e)){
                        e.heal(Math.max(10f,scaledPower*0.5f));
                        if(e instanceof HumNpc ally)ally.addShield(ally.maxShield()*0.3f,1.2f);
                    }else if(npc.validTarget(e)){
                        e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,time,1),npc);
                        e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,80,1),npc);
                        e.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower);
                    }
                }
                field(npc,skill,CombatSkills.ground(level,at),(float)r);
                yield true;
            }
            case "dark_matter_rhino_wave" -> {
                Vec3 end=origin.add(direction.scale(Math.min(38.0,skill.range())));
                var corr=ObbSweep.Box3D.alongSegment(origin,end,3.6,2.8);
                for(var foe:ObbSweep.collect(level,LivingEntity.class,corr,e->e!=npc&&npc.validTarget(e))){
                    if(foe.hurt(npc.damageSources().mobAttack(npc),scaledPower)){
                        CombatSkills.shove(foe,npc.position(),1.6);
                        cue(npc,skill,IMPACT,foe.getBoundingBox().getCenter(),foe.getBoundingBox().getCenter(),1.25f);
                    }
                }
                WorldEffects.area(level,WorldEffects.Source.of(npc,issuer),CombatSkills.ground(level,at).add(0,0.8,0),
                        4.5,1.0,WorldEffects.Change.FORM,scaledPower*0.25,time);
                cue(npc,skill,BEAM,origin,at,1.6f);
                yield true;
            }
            case "aurora_rising_leap" -> {
                Vec3 dash=CombatSkills.ground(level,at.subtract(direction.scale(2.2)));
                if(Abilities.safeDestination(npc,dash))Abilities.teleport(npc,dash,false);
                else npc.push(direction.x*1.35,0.62,direction.z*1.35);
                double r=Math.max(8.0,skill.radius());
                for(var foe:level.getEntitiesOfClass(LivingEntity.class,new AABB(at,at).inflate(r),e->e!=npc&&npc.validTarget(e))){
                    if(foe.hurt(npc.damageSources().mobAttack(npc),scaledPower)){
                        CombatSkills.shove(foe,at,1.45);
                    }
                }
                cue(npc,skill,BEAM,origin,at,1.8f);
                cue(npc,skill,IMPACT,at,at,(float)r);
                yield true;
            }
            case "artificial_halo_suppression" -> {
                double r=Math.max(16.0,skill.radius());
                npc.spreadWings("fuse_wings",time);
                npc.addShield(npc.maxShield()*0.4f,1.3f);
                for(var e:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(r),LivingEntity::isAlive)){
                    if(npc.ally(e)&&e instanceof HumNpc ally){
                        ally.addShield(ally.maxShield()*0.3f,1.2f);
                    }else if(e!=npc&&npc.validTarget(e)){
                        if(e instanceof HumNpc foeNpc&&!foeNpc.casting().isEmpty())foeNpc.interrupt();
                        e.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower);
                    }
                }
                field(npc,skill,npc.position(),(float)r);
                yield true;
            }
            case "sample_shoggoth_wave" -> {
                var wave=ObbSweep.Box3D.frontArc(npc.position().add(0,1.0,0),npc.castYaw(),24.0,9.5,3.2);
                int drained=0;
                for(var foe:ObbSweep.collect(level,LivingEntity.class,wave,e->e!=npc&&npc.validTarget(e))){
                    if(foe.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower)){
                        foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,100,2),npc);
                        foe.addEffect(new MobEffectInstance(MobEffects.WITHER,80,1),npc);
                        CombatSkills.shove(foe,npc.position(),1.15);
                        drained++;
                    }
                }
                if(drained>0)npc.addShield(npc.maxShield()*0.18f*drained,1.25f);
                field(npc,skill,at,(float)skill.radius());
                yield true;
            }
            case "cyborg_vector_shift" -> {
                Vec3 flank=CombatSkills.ground(level,npc.position().add(side.scale((npc.tickCount&1)==0?4.5:-4.5)));
                if(Abilities.safeDestination(npc,flank))Abilities.teleport(npc,flank,false);
                SkillTrajectory.directed(npc,skill,npc.getEyePosition(),at,skill.range(),scaledPower,
                        issuer,true,WorldEffects.Change.SCORCH,true);
                yield true;
            }
            case "horus_aeon_refraction" -> {
                ApexArtsManager.startAiwassRefraction(level,npc,Math.max(24.0,skill.radius()),time);
                WorldEffects.region(level,npc.position(),skill.radius(),WorldEffects.RegionKind.MANIFEST,npc.getUUID(),time);
                if(target instanceof HumNpc foeNpc)foeNpc.setShield(0f);
                SkillTrajectory.directed(npc,skill,origin,at,skill.range(),scaledPower,issuer,true,WorldEffects.Change.SCORCH,true);
                field(npc,skill,npc.position(),(float)skill.radius());
                yield true;
            }
            case "magick_flaming_sword" -> {
                Vec3 floor=CombatSkills.ground(level,at);
                ApexArtsManager.startCoronzonRitual(level,npc,floor);
                double r=Math.max(12.0,skill.radius());
                for(var foe:level.getEntitiesOfClass(LivingEntity.class,new AABB(floor,floor).inflate(r),
                        e->e!=npc&&npc.validTarget(e))){
                    if(foe instanceof HumNpc foeNpc)foeNpc.setShield(Math.max(0f,foeNpc.shield()*0.2f));
                    if(foe.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower)){
                        foe.igniteForSeconds(5);
                        CombatSkills.shove(foe,floor,1.55);
                    }
                }
                WorldEffects.area(level,WorldEffects.Source.of(npc,issuer),floor,Math.min(10.0,r*0.6),2.0,
                        WorldEffects.Change.SCORCH,scaledPower*0.25,time);
                cue(npc,skill,BEAM,floor.add(0,32,0),floor,2.4f);
                field(npc,skill,floor,(float)r);
                yield true;
            }
            case "wind_hammer_tempest" -> {
                double r=Math.max(10.0,skill.radius());
                ApexArtsManager.startWindDeflectZone(level,npc,at,r,time);
                for(var foe:level.getEntitiesOfClass(LivingEntity.class,new AABB(at,at).inflate(r),e->e!=npc&&npc.validTarget(e))){
                    if(foe.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower)){
                        foe.push(0,0.68,0);
                        foe.hurtMarked=true;
                        foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,time,2),npc);
                    }
                }
                field(npc,skill,at,(float)r);
                yield true;
            }
            case "flour_bastion_shift" -> {
                npc.parryUntil=now+36;
                npc.addShield(npc.maxShield()*0.35f,1.25f);
                for(var pr:level.getEntitiesOfClass(Projectile.class,npc.getBoundingBox().inflate(6.5),
                        p->!p.onGround()&&p.getOwner()!=npc))pr.discard();
                SkillTrajectory.directed(npc,skill,origin,at,skill.range(),scaledPower,issuer,true,null,true);
                field(npc,skill,npc.position(),6.5f);
                yield true;
            }
            case "zero_thorns_parry" -> {
                npc.parryUntil=now+32;
                var swordArc=ObbSweep.Box3D.frontArc(npc.position().add(0,1.0,0),npc.castYaw(),12.0,5.5,2.5);
                for(var pr:ObbSweep.collect(level,Projectile.class,swordArc,p->!p.onGround()&&p.getOwner()!=npc))pr.discard();
                for(var foe:ObbSweep.collect(level,LivingEntity.class,swordArc,e->e!=npc&&npc.validTarget(e))){
                    if(foe instanceof HumNpc fn)fn.getPersistentData().putLong(ApexShieldPhenomenon.NBT_PATTERN_ZERO_UNTIL,now+60L);
                    if(foe instanceof HumNpc foeNpc)foeNpc.setShield(0f);
                    if(foe.hurt(npc.damageSources().mobAttack(npc),scaledPower)){
                        foe.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,time,2),npc);
                        CombatSkills.shove(foe,npc.position(),1.25);
                    }
                }
                cue(npc,skill,BEAM,origin,at,1.45f);
                yield true;
            }
            case "hlidskjalf_step" -> {
                double r=Math.max(9.0,skill.radius());
                for(var foe:level.getEntitiesOfClass(LivingEntity.class,new AABB(at,at).inflate(r),e->e!=npc&&npc.validTarget(e))){
                    if(foe.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower)){
                        Vec3 pull=at.subtract(foe.position()).multiply(0.35,0.1,0.35);
                        foe.push(pull.x,0.32,pull.z);
                        foe.hurtMarked=true;
                        foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,70,2),npc);
                    }
                }
                Payloads.cue(npc,skill.id(),FIELD,origin,at,(float)r);
                yield true;
            }
            case "maid_sonic_suplex" -> {
                Vec3 land=CombatSkills.ground(level,at.subtract(direction.scale(1.8)));
                if(Abilities.safeDestination(npc,land))Abilities.teleport(npc,land,false);
                double r=Math.max(8.0,skill.radius());
                for(var foe:level.getEntitiesOfClass(LivingEntity.class,new AABB(at,at).inflate(r),e->e!=npc&&npc.validTarget(e))){
                    if(foe.hurt(npc.damageSources().mobAttack(npc),scaledPower)){
                        foe.push(0,0.72,0);
                        foe.hurtMarked=true;
                    }
                }
                cue(npc,skill,BEAM,origin,at,1.5f);
                cue(npc,skill,IMPACT,at,at,(float)r);
                yield true;
            }
            case "valkyrie_swan_charge" -> {
                Vec3 dashEnd=CombatSkills.ground(level,origin.add(direction.scale(Math.min(18.0,npc.distanceTo(target!=null?target:npc)+2.0))));
                if(Abilities.safeDestination(npc,dashEnd))Abilities.teleport(npc,dashEnd,false);
                SkillTrajectory.directed(npc,skill,origin,at,skill.range(),scaledPower,issuer,true,null,false);
                yield true;
            }
            case "comet_mudra_crash" -> {
                Vec3 floor=CombatSkills.ground(level,at);
                double r=Math.max(14.0,skill.radius());
                for(var foe:level.getEntitiesOfClass(LivingEntity.class,new AABB(floor,floor).inflate(r),e->e!=npc&&npc.validTarget(e))){
                    if(foe.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower)){
                        CombatSkills.shove(foe,floor,1.75);
                    }
                }
                WorldEffects.area(level,WorldEffects.Source.of(npc,issuer),floor,Math.min(10.0,r*0.55),2.2,
                        WorldEffects.Change.UPLIFT,scaledPower*0.25,time);
                cue(npc,skill,BEAM,floor.add(-4,24,-4),floor,2.2f);
                cue(npc,skill,IMPACT,floor,floor,(float)r);
                yield true;
            }
            case "bandage_divide_storm" -> {
                double r=Math.max(16.0,skill.radius());
                npc.heal(Math.max(24f,npc.getMaxHealth()*0.06f));
                npc.addShield(npc.maxShield()*0.30f,1.25f);
                for(var pr:level.getEntitiesOfClass(Projectile.class,npc.getBoundingBox().inflate(r),
                        p->!p.onGround()&&p.getOwner()!=npc))pr.discard();
                for(var foe:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(r),e->e!=npc&&npc.validTarget(e))){
                    if(foe.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower)){
                        CombatSkills.shove(foe,npc.position(),1.35);
                    }
                }
                ApexArtsManager.startNephthysTears(level,npc,npc);
                field(npc,skill,npc.position(),(float)r);
                yield true;
            }
            case "taishang_treasure_barrage" -> {
                ApexArtsManager.startNiangTreasures(level,npc,target);
                SkillTrajectory.directed(npc,skill,origin.add(0,3.5,0),at,skill.range(),scaledPower,issuer,true,null,true);
                cue(npc,skill,IMPACT,at,at,2.2f);
                yield true;
            }
            case "alice_door_bridge" -> {
                Vec3 doorA=npc.position().add(direction.scale(2.4));
                Vec3 doorB=at.distanceToSqr(doorA)<36.0?npc.position().add(direction.scale(18.0)):at;
                ApexArtsManager.startAliceDoors(level,npc,doorA,doorB);
                double r=Math.max(10.0,skill.radius()*0.55);
                for(var foe:level.getEntitiesOfClass(LivingEntity.class,new AABB(doorB,doorB).inflate(r),e->e!=npc&&npc.validTarget(e))){
                    if(foe.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower)){
                        foe.addEffect(new MobEffectInstance(MobEffects.LEVITATION,35,1),npc);
                    }
                }
                yield true;
            }
            case "theosophy_earth_cradle" -> {
                double r=Math.max(14.0,skill.radius());
                for(var pr:level.getEntitiesOfClass(Projectile.class,new AABB(at,at).inflate(r),
                        p->!p.onGround()&&p.getOwner()!=npc))pr.discard();
                for(var e:level.getEntitiesOfClass(LivingEntity.class,new AABB(at,at).inflate(r),LivingEntity::isAlive)){
                    if(e==npc||npc.ally(e)){
                        e.heal(Math.max(12f,scaledPower*0.45f));
                        if(e instanceof HumNpc an)an.addShield(an.maxShield()*0.42f,1.35f);
                    }else if(npc.validTarget(e)){
                        if(e instanceof HumNpc foeNpc&&!foeNpc.casting().isEmpty())foeNpc.interrupt();
                        e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,time,1),npc);
                        e.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower);
                    }
                }
                field(npc,skill,CombatSkills.ground(level,at),(float)r);
                yield true;
            }
            case "steward_spatial_tray" -> {
                if(npc.windDisrupted()){
                    Payloads.cue(npc,skill.id(),CANCEL,npc.position(),npc.position(),2.0f,2,null);
                    yield false;
                }
                long trayUntil=data.getLong("BioHumTrayReadyUntil");
                if(trayUntil<=now){
                    data.putLong("BioHumTrayReadyUntil",now+240);
                    npc.parryUntil=now+30;
                    npc.addShield(npc.maxShield()*0.25f,1.15f);
                    for(var pr:level.getEntitiesOfClass(Projectile.class,npc.getBoundingBox().inflate(8.0),
                            p->!p.onGround()&&p.getOwner()!=npc))pr.discard();
                    Payloads.cue(npc,skill.id(),FIELD,npc.position(),at,3.6f,0,target==null?null:target.getUUID());
                    yield true;
                }
                data.remove("BioHumTrayReadyUntil");
                if(target!=null&&npc.validTarget(target)){
                    target.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower*2.4f);
                    CombatSkills.shove(target,npc.position(),1.4);
                }
                Payloads.cue(npc,skill.id(),IMPACT,origin,at,4.0f,1,target==null?null:target.getUUID());
                yield true;
            }
            case "succubus_tail_parry" -> {
                npc.parryUntil=now+30;
                double r=Math.max(9.0,skill.radius());
                for(var pr:level.getEntitiesOfClass(Projectile.class,npc.getBoundingBox().inflate(r),
                        p->!p.onGround()&&p.getOwner()!=npc))pr.discard();
                for(var foe:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(r),e->e!=npc&&npc.validTarget(e))){
                    if(foe.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower)){
                        foe.setTicksFrozen(Math.max(foe.getTicksFrozen(),time));
                        foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,time,2),npc);
                    }
                }
                field(npc,skill,npc.position(),(float)r);
                yield true;
            }
            case "bain_marie_transmute" -> {
                double r=Math.max(14.0,skill.radius());
                for(var pr:level.getEntitiesOfClass(Projectile.class,npc.getBoundingBox().inflate(r),
                        p->!p.onGround()&&p.getOwner()!=npc))pr.discard();
                for(var ally:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(r),
                        e->e.isAlive()&&(e==npc||npc.ally(e)))){
                    ally.heal(Math.max(18f,scaledPower*0.85f));
                    ally.addEffect(new MobEffectInstance(MobEffects.REGENERATION,time,1),npc);
                    if(ally instanceof HumNpc allyNpc)allyNpc.addShield(allyNpc.maxShield()*0.4f,1.3f);
                }
                field(npc,skill,npc.position(),(float)r);
                yield true;
            }
            case "shadow_swallow_counter" -> {
                int swallowed=0;
                for(var pr:level.getEntitiesOfClass(Projectile.class,npc.getBoundingBox().inflate(12.0),
                        p->!p.onGround()&&p.getOwner()!=npc)){pr.discard();swallowed++;}
                double boost=1.0+Math.min(1.2,swallowed*0.25);
                SkillTrajectory.directed(npc,skill,origin,at,skill.range(),scaledPower*boost,issuer,true,null,true);
                field(npc,skill,npc.position(),10.0f);
                yield true;
            }
            case "seven_walled_tomb" -> {
                ApexArtsManager.startCrcSevenWalls(level,npc);
                npc.addShield(npc.maxShield()*0.55f,1.4f);
                field(npc,skill,npc.position(),6.8f);
                yield true;
            }
            default -> applyP6Finale(npc,skill,target,at,origin,direction,side,issuer,scaledPower);
        };
    }

    private static boolean applyP6Finale(HumNpc npc,Skills.Skill skill,LivingEntity target,Vec3 at,Vec3 origin,
                                         Vec3 direction,Vec3 side,UUID issuer,float scaledPower){
        var level=(ServerLevel)npc.level();
        long now=level.getGameTime();
        int time=Math.max(40,skill.duration());
        double r=Math.max(5.0,skill.radius());
        var player=CombatSkills.audience(npc,issuer);

        return switch(skill.id()){
            case "delusion_decoy_toss" -> {
                Vec3 floor=CombatSkills.ground(level,at);
                ApexArtsManager.startSmokeOcclusionZone(level,npc,floor,r*0.75,70);
                for(var mob:level.getEntitiesOfClass(Mob.class,new AABB(floor,floor).inflate(r),
                        m->m!=npc&&npc.validTarget(m))){
                    mob.getNavigation().moveTo(floor.x,floor.y,floor.z,1.15);
                    mob.addEffect(new MobEffectInstance(MobEffects.BLINDNESS,50,0),npc);
                    mob.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,time,1),npc);
                }
                npc.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,80,1),npc);
                field(npc,skill,floor,(float)r);
                yield true;
            }
            case "cleaner_spin_trip" -> {
                for(var foe:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(5.2),
                        e->e!=npc&&npc.validTarget(e))){
                    foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,time,2),npc);
                    CombatSkills.shove(foe,npc.position(),0.92);
                }
                for(var ally:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(r),
                        a->a.isAlive()&&(a==npc||a==player||npc.ally(a)))){
                    ally.heal(Math.max(6.0f,scaledPower*1.6f));
                    ally.addEffect(new MobEffectInstance(MobEffects.REGENERATION,time,0),npc);
                    if(ally instanceof HumNpc allyNpc)allyNpc.addShield(allyNpc.maxShield()*0.32f,1.15f);
                }
                field(npc,skill,npc.position(),(float)r);
                yield true;
            }
            case "occult_souvenir_charm" -> {
                for(var pr:level.getEntitiesOfClass(Projectile.class,npc.getBoundingBox().inflate(r),
                        p->!p.onGround()&&p.getOwner()!=npc&&(p.getOwner()==null||!npc.ally(p.getOwner())))){
                    Vec3 deflect=pr.getDeltaMovement().yRot(1.15f).add(0,0.28,0);
                    pr.setDeltaMovement(deflect);
                    pr.hasImpulse=true;
                }
                for(var ally:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(r),
                        a->a.isAlive()&&(a==npc||a==player||npc.ally(a)))){
                    ally.getPersistentData().putLong("BioHumSouvenirWardUntil",now+time);
                    ally.addEffect(new MobEffectInstance(MobEffects.LUCK,time,0),npc);
                    if(ally instanceof HumNpc allyNpc)allyNpc.addShield(allyNpc.maxShield()*0.35f,1.2f);
                }
                field(npc,skill,npc.position(),(float)r);
                yield true;
            }
            case "gentle_scold_calm" -> {
                for(var ally:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(r),
                        a->a.isAlive()&&(a==npc||a==player||npc.ally(a)))){
                    ally.removeEffect(MobEffects.POISON);
                    ally.removeEffect(MobEffects.WITHER);
                    ally.removeEffect(MobEffects.CONFUSION);
                    ally.removeEffect(MobEffects.WEAKNESS);
                    ally.heal(Math.max(6.0f,scaledPower*1.5f));
                    if(ally instanceof HumNpc allyNpc)allyNpc.addShield(allyNpc.maxShield()*0.30f,1.15f);
                }
                for(var foe:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(7.5),
                        e->e!=npc&&npc.validTarget(e))){
                    foe.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,time,1),npc);
                    foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,time,1),npc);
                }
                field(npc,skill,npc.position(),(float)r);
                yield true;
            }
            case "defibrillator_shock" -> {
                LivingEntity patient=(target!=null&&(target==npc||npc.ally(target)))?target:(player!=null?player:npc);
                float healAmt=Math.max(18.0f,scaledPower*2.8f);
                for(var ally:level.getEntitiesOfClass(LivingEntity.class,patient.getBoundingBox().inflate(r),
                        a->a.isAlive()&&(a==patient||a==npc||a==player||npc.ally(a)))){
                    ally.heal(healAmt);
                    ally.clearFire();
                    ally.removeEffect(MobEffects.POISON);
                    ally.removeEffect(MobEffects.WITHER);
                    ally.addEffect(new MobEffectInstance(MobEffects.REGENERATION,time,1),npc);
                    if(ally instanceof HumNpc allyNpc)allyNpc.addShield(allyNpc.maxShield()*0.50f,1.25f);
                }
                for(var foe:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(4.8),
                        e->e!=npc&&npc.validTarget(e))){
                    CombatSkills.shove(foe,npc.position(),1.18);
                    foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,60,1),npc);
                }
                field(npc,skill,patient.position(),(float)r);
                yield true;
            }
            case "board_tactical_veto" -> {
                if(target!=null&&npc.validTarget(target)){
                    if(target instanceof HumNpc foeNpc){
                        foeNpc.interrupt();
                        for(String sid:foeNpc.skills()){
                            foeNpc.setReady(sid,Math.max(foeNpc.readyAt(sid),now+70));
                        }
                    }
                    target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,time,1),npc);
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,80,1),npc);
                }
                for(var ally:level.getEntitiesOfClass(HumNpc.class,npc.getBoundingBox().inflate(r),
                        a->a.isAlive()&&(a==npc||npc.ally(a)))){
                    ally.reduceCooldowns(30);
                    ally.addShield(ally.maxShield()*0.22f,1.1f);
                }
                field(npc,skill,target!=null?target.position():npc.position(),(float)r);
                yield true;
            }
            case "flaw_expose_shot" -> {
                if(target!=null&&npc.validTarget(target)){
                    if(target instanceof HumNpc foeNpc)foeNpc.setShield(Math.max(0f,foeNpc.shield()*0.55f));
                    target.addEffect(new MobEffectInstance(MobEffects.GLOWING,time,0),npc);
                    target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,time,1),npc);
                    target.hurt(npc.damageSources().mobAttack(npc),Math.max(2.0f,scaledPower*0.65f));
                }
                cue(npc,skill,BEAM,origin,at,1.2f);
                field(npc,skill,at,(float)r);
                yield true;
            }
            case "church_sanctuary_hymn" -> {
                for(var ally:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(r),
                        a->a.isAlive()&&(a==npc||a==player||npc.ally(a)))){
                                        if(ally instanceof HumNpc allyNpc)allyNpc.addShield(allyNpc.maxShield()*0.45f,1.3f);
                }
                for(var foe:level.getEntitiesOfClass(HumNpc.class,npc.getBoundingBox().inflate(r),
                        f->f!=npc&&npc.validTarget(f)&&!f.casting().isEmpty())){
                    foe.interrupt();
                }
                field(npc,skill,npc.position(),(float)r);
                yield true;
            }
            case "understander_dodge_cue" -> {
                for(var pr:level.getEntitiesOfClass(Projectile.class,npc.getBoundingBox().inflate(r),
                        p->!p.onGround()&&p.getOwner()!=npc&&(p.getOwner()==null||!npc.ally(p.getOwner())))){
                    pr.discard();
                }
                for(var ally:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(r),
                        a->a.isAlive()&&(a==npc||a==player||npc.ally(a)))){
                    ally.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,time,1),npc);
                    if(ally instanceof HumNpc allyNpc){
                        allyNpc.getPersistentData().putLong("BioHumUnderstanderDodgeUntil",now+time);
                        allyNpc.reduceCooldowns(28);
                        allyNpc.addShield(allyNpc.maxShield()*0.30f,1.2f);
                    }
                }
                field(npc,skill,npc.position(),(float)r);
                yield true;
            }
            case "network_shield_link" -> {
                for(var pr:level.getEntitiesOfClass(Projectile.class,npc.getBoundingBox().inflate(10.0),
                        p->!p.onGround()&&p.getOwner()!=npc&&(p.getOwner()==null||!npc.ally(p.getOwner())))){
                    pr.discard();
                }
                for(var ally:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(r),
                        a->a.isAlive()&&(a==npc||a==player||npc.ally(a)))){
                    ally.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,time,0),npc);
                                        if(ally instanceof HumNpc allyNpc)allyNpc.addShield(allyNpc.maxShield()*0.48f,1.35f);
                }
                field(npc,skill,npc.position(),(float)r);
                yield true;
            }
            case "iron_forehead_guard" -> {
                npc.parryUntil=now+24;
                for(var foe:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(5.2),
                        e->e!=npc&&npc.validTarget(e))){
                    CombatSkills.shove(foe,npc.position(),1.15);
                }
                for(var ally:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(r),
                        a->a.isAlive()&&(a==npc||a==player||npc.ally(a)))){
                    ally.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
                    ally.removeEffect(MobEffects.WEAKNESS);
                    ally.removeEffect(MobEffects.CONFUSION);
                    ally.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,time,0),npc);
                                        if(ally instanceof HumNpc allyNpc)allyNpc.addShield(allyNpc.maxShield()*0.32f,1.2f);
                }
                field(npc,skill,npc.position(),(float)r);
                yield true;
            }
            case "antiskill_flashbang" -> {
                ApexArtsManager.startSmokeOcclusionZone(level,npc,at,r,65);
                for(var pr:level.getEntitiesOfClass(Projectile.class,new AABB(origin,at).inflate(4.5),
                        p->!p.onGround()&&p.getOwner()!=npc&&(p.getOwner()==null||!npc.ally(p.getOwner())))){
                    pr.discard();
                }
                for(var foe:level.getEntitiesOfClass(LivingEntity.class,new AABB(at,at).inflate(r),
                        e->e!=npc&&npc.validTarget(e))){
                    if(foe instanceof HumNpc foeNpc&&!foeNpc.casting().isEmpty())foeNpc.interrupt();
                    foe.addEffect(new MobEffectInstance(MobEffects.BLINDNESS,50,0),npc);
                    foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,time,1),npc);
                    foe.hurt(npc.damageSources().mobAttack(npc),Math.max(3.0f,scaledPower*0.75f));
                }
                npc.addShield(npc.maxShield()*0.30f,1.15f);
                cue(npc,skill,IMPACT,origin,at,(float)r);
                yield true;
            }
            case "miko_purify_barrier" -> {
                for(var rune:level.getEntitiesOfClass(RuneAnchor.class,npc.getBoundingBox().inflate(r),
                        rn->rn.isAlive()&&!npc.getUUID().equals(rn.creator)))rune.discard();
                for(var ally:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(r),
                        a->a.isAlive()&&(a==npc||a==player||npc.ally(a)))){
                    ally.removeEffect(MobEffects.WITHER);
                    ally.removeEffect(MobEffects.POISON);
                    if(ally instanceof HumNpc allyNpc)allyNpc.addShield(allyNpc.maxShield()*0.35f,1.2f);
                }
                for(var foe:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(r*0.7),
                        e->e!=npc&&npc.validTarget(e))){
                    foe.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower);
                    CombatSkills.shove(foe,npc.position(),0.85);
                }
                field(npc,skill,npc.position(),(float)r);
                yield true;
            }
            case "camera_flash_blind" -> {
                ApexArtsManager.startSmokeOcclusionZone(level,npc,npc.position().add(direction.scale(4.0)),5.5,60);
                var flashCone=ObbSweep.Box3D.frontArc(npc.position().add(0,0.9,0),npc.castYaw(),9.5,4.2,2.2);
                for(var foe:ObbSweep.collect(level,LivingEntity.class,flashCone,e->e!=npc&&npc.validTarget(e))){
                    if(foe instanceof HumNpc foeNpc&&!foeNpc.casting().isEmpty())foeNpc.interrupt();
                    foe.addEffect(new MobEffectInstance(MobEffects.BLINDNESS,55,0),npc);
                    foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,time,1),npc);
                    CombatSkills.shove(foe,npc.position(),0.75);
                }
                for(var ally:level.getEntitiesOfClass(HumNpc.class,npc.getBoundingBox().inflate(14.0),
                        a->a.isAlive()&&(a==npc||npc.ally(a)))){
                    ally.addShield(ally.maxShield()*0.25f,1.15f);
                }
                cue(npc,skill,BEAM,origin,at,1.4f);
                yield true;
            }
            case "pattern_read_parry" -> {
                npc.parryUntil=now+26;
                for(var pr:level.getEntitiesOfClass(Projectile.class,npc.getBoundingBox().inflate(5.5),
                        p->!p.onGround()&&p.getOwner()!=npc))pr.discard();
                if(target!=null&&npc.validTarget(target)){
                    Vec3 flank=CombatSkills.ground(level,target.position().add(side.scale(1.8)));
                    if(Abilities.safeDestination(npc,flank))Abilities.teleport(npc,flank,false);
                    var feintSrc=new net.minecraft.world.damagesource.DamageSource(
                            level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE)
                                    .getHolderOrThrow(RosterMove.FEINT),npc);
                    if(target instanceof HumNpc foeNpc){
                        foeNpc.interrupt();
                        foeNpc.setShield(Math.max(0f,foeNpc.shield()*0.55f));
                    }
                    if(target.hurt(feintSrc,scaledPower))CombatSkills.shove(target,npc.position(),1.05);
                }
                cue(npc,skill,BEAM,origin,at,1.3f);
                yield true;
            }
            case "hallucination_clone_step" -> {
                if(target!=null&&npc.validTarget(target)){
                    target.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower);
                    target.addEffect(new MobEffectInstance(MobEffects.CONFUSION,time,0),npc);
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,time,1),npc);
                    target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,time,0),npc);
                    if(target instanceof Mob mob)mob.setTarget(null);
                }
                Vec3 back=CombatSkills.ground(level,npc.position().subtract(direction.scale(5.2)).add(side.scale(2.4)));
                if(Abilities.safeDestination(npc,back))Abilities.teleport(npc,back,false);
                field(npc,skill,at,(float)r);
                yield true;
            }
            case "bomber_lance_vault" -> {
                npc.guardUntil=now+50;
                npc.addShield(npc.maxShield()*0.28f,1.2f);
                var corr=ObbSweep.Box3D.alongSegment(origin,origin.add(direction.scale(Math.min(20.0,skill.range()))),2.4,2.2);
                for(var foe:ObbSweep.collect(level,LivingEntity.class,corr,e->e!=npc&&npc.validTarget(e))){
                    if(foe instanceof HumNpc foeNpc)foeNpc.setShield(Math.max(0f,foeNpc.shield()*0.5f));
                    if(foe.hurt(npc.damageSources().mobAttack(npc),scaledPower)){
                        CombatSkills.shove(foe,npc.position(),1.45);
                    }
                }
                npc.push(-direction.x*0.65,0.48,-direction.z*0.65);
                npc.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,50,0),npc);
                cue(npc,skill,BEAM,origin,at,1.6f);
                yield true;
            }
            case "heart_scale_repel" -> {
                for(var foe:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(r),
                        e->e!=npc&&npc.validTarget(e))){
                    if(foe instanceof Mob mob){mob.setTarget(null);mob.getNavigation().stop();}
                    if(foe instanceof HumNpc foeNpc&&foeNpc.balanceStats().tier().rank<=3)foeNpc.interrupt();
                    foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,time,2),npc);
                    foe.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,time,1),npc);
                    CombatSkills.shove(foe,npc.position(),1.15);
                    foe.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower*0.75f);
                }
                field(npc,skill,npc.position(),(float)r);
                yield true;
            }
            case "lotus_vault_strike" -> {
                Vec3 floor=CombatSkills.ground(level,at);
                npc.push(0,0.52,0);
                npc.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,45,0),npc);
                for(var foe:level.getEntitiesOfClass(LivingEntity.class,new AABB(floor,floor).inflate(r),
                        e->e!=npc&&npc.validTarget(e))){
                    if(foe instanceof HumNpc foeNpc)foeNpc.setShield(Math.max(0f,foeNpc.shield()*0.5f));
                    if(foe.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower)){
                        foe.push(0,0.58,0);
                        foe.hurtMarked=true;
                    }
                }
                cue(npc,skill,BEAM,origin,floor,1.6f);
                field(npc,skill,floor,(float)r);
                yield true;
            }
            case "wheel_barricade_slam" -> {
                npc.parryUntil=now+28;
                npc.addShield(npc.maxShield()*0.32f,1.2f);
                var fan=ObbSweep.Box3D.frontArc(npc.position().add(0,0.9,0),npc.castYaw(),16.0,6.2,2.6);
                for(var pr:ObbSweep.collect(level,Projectile.class,fan,p->!p.onGround()&&p.getOwner()!=npc))pr.discard();
                for(var foe:ObbSweep.collect(level,LivingEntity.class,fan,e->e!=npc&&npc.validTarget(e))){
                    if(foe.hurt(npc.damageSources().mobAttack(npc),scaledPower)){
                        CombatSkills.shove(foe,npc.position(),1.38);
                    }
                }
                field(npc,skill,origin.add(direction.scale(2.5)),(float)r);
                yield true;
            }
            case "coin_bag_cushion" -> {
                for(var ally:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(r),
                        a->a.isAlive()&&(a==npc||a==player||npc.ally(a)))){
                    ally.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,time,0),npc);
                    ally.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,time,0),npc);
                    if(ally instanceof HumNpc allyNpc)allyNpc.addShield(allyNpc.maxShield()*0.35f,1.2f);
                }
                for(var foe:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(r*0.85),
                        e->e!=npc&&npc.validTarget(e))){
                    foe.addEffect(new MobEffectInstance(MobEffects.LEVITATION,28,0),npc);
                    foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,time,1),npc);
                    foe.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower*0.8f);
                }
                field(npc,skill,npc.position(),(float)r);
                yield true;
            }
            case "krest_saw_cleave" -> {
                var sawArc=ObbSweep.Box3D.frontArc(npc.position().add(0,0.95,0),npc.castYaw(),10.5,4.8,2.4);
                for(var foe:ObbSweep.collect(level,LivingEntity.class,sawArc,e->e!=npc&&npc.validTarget(e))){
                    if(foe instanceof HumNpc foeNpc)foeNpc.setShield(Math.max(0f,foeNpc.shield()*0.40f));
                    if(foe.hurt(npc.damageSources().mobAttack(npc),scaledPower)){
                        foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,time,2),npc);
                        CombatSkills.shove(foe,npc.position(),1.2);
                    }
                }
                cue(npc,skill,BEAM,origin,at,1.5f);
                yield true;
            }
            case "steel_wing_dive" -> {
                npc.spreadWings("flight_gear_step",time);
                npc.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING,time,0),npc);
                var diveBox=ObbSweep.Box3D.alongSegment(origin,at,3.0,2.4);
                for(var pr:ObbSweep.collect(level,Projectile.class,diveBox,p->!p.onGround()&&p.getOwner()!=npc))pr.discard();
                for(var foe:ObbSweep.collect(level,LivingEntity.class,diveBox,e->e!=npc&&npc.validTarget(e))){
                    if(foe.hurt(npc.damageSources().mobAttack(npc),scaledPower)){
                        CombatSkills.shove(foe,npc.position(),1.25);
                    }
                }
                npc.push(direction.x*0.55,0.68,direction.z*0.55);
                cue(npc,skill,BEAM,origin,at,1.5f);
                yield true;
            }
            case "royal_decoy_dispatch" -> {
                Vec3 oldPos=npc.position();
                Vec3 safe=CombatSkills.ground(level,npc.position().subtract(direction.scale(6.0)).add(side.scale(2.5)));
                if(Abilities.safeDestination(npc,safe))Abilities.teleport(npc,safe,false);
                for(var foe:level.getEntitiesOfClass(LivingEntity.class,new AABB(oldPos,oldPos).inflate(r),
                        e->e!=npc&&npc.validTarget(e))){
                    foe.addEffect(new MobEffectInstance(MobEffects.GLOWING,time,0),npc);
                }
                for(var ally:level.getEntitiesOfClass(HumNpc.class,npc.getBoundingBox().inflate(r),
                        a->a.isAlive()&&(a==npc||npc.ally(a)))){
                    ally.addShield(ally.maxShield()*0.30f,1.2f);
                    ally.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,time,0),npc);
                }
                Payloads.cue(npc,skill.id(),MOVE,oldPos.add(0,0.8,0),npc.position().add(0,0.8,0),(float)r);
                yield true;
            }
            case "mercy_teleport_escape" -> {
                LivingEntity rescued=(target!=null&&target!=npc&&npc.ally(target))?target:null;
                if(rescued!=null){
                    Vec3 beside=CombatSkills.ground(level,npc.position().add(side.scale(1.6)));
                    if(Abilities.safeDestination(rescued,beside))Abilities.teleport(rescued,beside,false);
                }
                for(var ally:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(r),
                        a->a.isAlive()&&(a==npc||a==player||npc.ally(a)))){
                    ally.heal(Math.max(12.0f,scaledPower*1.6f));
                                        if(ally instanceof HumNpc allyNpc)allyNpc.addShield(allyNpc.maxShield()*0.48f,1.35f);
                }
                field(npc,skill,npc.position(),(float)r);
                yield true;
            }
            case "whistle_redirect" -> {
                for(var pr:level.getEntitiesOfClass(Projectile.class,npc.getBoundingBox().inflate(9.5),
                        p->!p.onGround()&&p.getOwner()!=npc)){
                    pr.setDeltaMovement(pr.getDeltaMovement().yRot(1.57f));
                    pr.hasImpulse=true;
                }
                if(target!=null&&npc.validTarget(target)){
                    if(target instanceof HumNpc foeNpc&&!foeNpc.casting().isEmpty())foeNpc.interrupt();
                    target.addEffect(new MobEffectInstance(MobEffects.CONFUSION,time,0),npc);
                    target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,time,1),npc);
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,time,1),npc);
                    target.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower);
                }
                cue(npc,skill,BEAM,origin,at,1.4f);
                yield true;
            }
            case "sanctuary_feather_wall" -> {
                npc.addShield(npc.maxShield()*0.42f,1.3f);
                for(var pr:level.getEntitiesOfClass(Projectile.class,npc.getBoundingBox().inflate(r),
                        p->!p.onGround()&&p.getOwner()!=npc))pr.discard();
                if(target!=null&&npc.validTarget(target)){
                    SkillTrajectory.directed(npc,skill,origin,at,skill.range(),scaledPower,issuer,true,null,true);
                }
                field(npc,skill,npc.position(),(float)r);
                yield true;
            }
            case "necessarius_hair_whip" -> {
                var hairFan=ObbSweep.Box3D.frontArc(npc.position().add(0,1.0,0),npc.castYaw(),18.0,7.5,2.8);
                for(var pr:ObbSweep.collect(level,Projectile.class,hairFan,p->!p.onGround()&&p.getOwner()!=npc))pr.discard();
                for(var foe:ObbSweep.collect(level,LivingEntity.class,hairFan,e->e!=npc&&npc.validTarget(e))){
                    if(foe instanceof HumNpc foeNpc){
                        foeNpc.interrupt();
                        foeNpc.setShield(Math.max(0f,foeNpc.shield()*0.4f));
                    }
                    if(foe.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower)){
                        foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,time,2),npc);
                        CombatSkills.shove(foe,npc.position(),1.45);
                    }
                }
                cue(npc,skill,BEAM,origin,at,(float)r);
                yield true;
            }
            case "fairytale_mirror_ward" -> {
                npc.parryUntil=now+30;
                npc.addShield(npc.maxShield()*0.45f,1.35f);
                Vec3 floor=CombatSkills.ground(level,npc.position());
                for(var foe:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(r),
                        e->e!=npc&&npc.validTarget(e))){
                    if(foe.hurt(npc.damageSources().mobAttack(npc),scaledPower)){
                        CombatSkills.shove(foe,floor,1.55);
                    }
                }
                field(npc,skill,floor,(float)r);
                yield true;
            }
            case "papal_sanctuary_repel" -> {
                for(var pr:level.getEntitiesOfClass(Projectile.class,npc.getBoundingBox().inflate(r),
                        p->!p.onGround()&&p.getOwner()!=npc))pr.discard();
                for(var e:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(r),LivingEntity::isAlive)){
                    if(e==npc||e==player||npc.ally(e)){
                        e.heal(Math.max(16.0f,scaledPower*0.95f));
                        if(e instanceof HumNpc an)an.addShield(an.maxShield()*0.42f,1.35f);
                        if(e instanceof HumNpc allyNpc)allyNpc.addShield(allyNpc.maxShield()*0.45f,1.35f);
                    }else if(npc.validTarget(e)){
                        CombatSkills.shove(e,npc.position(),1.4);
                        e.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower*0.85f);
                    }
                }
                field(npc,skill,npc.position(),(float)r);
                yield true;
            }
            case "dawn_symbolic_shield" -> {
                npc.parryUntil=now+26;
                npc.addShield(npc.maxShield()*0.35f,1.25f);
                for(var pr:level.getEntitiesOfClass(Projectile.class,npc.getBoundingBox().inflate(8.5),
                        p->!p.onGround()&&p.getOwner()!=npc))pr.discard();
                if(target!=null&&npc.validTarget(target)){
                    SkillTrajectory.directed(npc,skill,origin,at,skill.range(),scaledPower,issuer,true,WorldEffects.Change.SCORCH,true);
                    target.igniteForSeconds(3);
                }
                field(npc,skill,at,(float)r);
                yield true;
            }
            case "dainsleif_sheath_shock" -> {
                for(var pr:level.getEntitiesOfClass(Projectile.class,npc.getBoundingBox().inflate(r),
                        p->!p.onGround()&&p.getOwner()!=npc))pr.discard();
                for(var foe:level.getEntitiesOfClass(LivingEntity.class,npc.getBoundingBox().inflate(r),
                        e->e!=npc&&npc.validTarget(e))){
                    if(foe instanceof HumNpc foeNpc){
                        foeNpc.interrupt();
                        foeNpc.setShield(Math.max(0f,foeNpc.shield()*0.35f));
                    }
                    if(foe.hurt(npc.damageSources().indirectMagic(npc,npc),scaledPower)){
                        foe.setTicksFrozen(Math.max(foe.getTicksFrozen(),time));
                        foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,time,3),npc);
                        foe.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,time,1),npc);
                        CombatSkills.shove(foe,npc.position(),1.35);
                    }
                }
                field(npc,skill,npc.position(),(float)r);
                yield true;
            }
            default -> Rc9CosmicArts.apply(npc,skill,target,at,origin,direction,side,issuer,scaledPower);
        };
    }

    private static boolean blockedByRightHand(HumNpc npc,LivingEntity target,Vec3 from,Vec3 to) {
        if(!(target instanceof HumNpc touma)||!touma.characterId.equals("touma")
                ||touma.guardUntil<=npc.level().getGameTime())return false;
        Vec3 hand=touma.rightHand();
        if(new AABB(hand,hand).inflate(.46).clip(from,to).isEmpty())return false;
        Payloads.cue(touma,"imagine_breaker",CANCEL,hand,hand,.7f);
        return true;
    }

    static void tickAleister(HumNpc npc,ServerLevel level) {
        var data=npc.getPersistentData();
        if(data.hasUUID(TRIP_TARGET)&&level.getGameTime()%4==0
                &&(!(level.getEntity(data.getUUID(TRIP_TARGET)) instanceof LivingEntity target)||!marked(npc,target))){
            data.remove(TRIP_TARGET);data.remove(TRIP_UNTIL);
        }
        if(!data.hasUUID(CURSE_TARGET))return;
        var target=level.getEntity(data.getUUID(CURSE_TARGET));
        if(!(target instanceof LivingEntity living)||!npc.validTarget(living)
                ||!living.getPersistentData().hasUUID(CURSE_SOURCE)
                ||!living.getPersistentData().getUUID(CURSE_SOURCE).equals(npc.getUUID())
                ||level.getGameTime()>=data.getLong(CURSE_UNTIL)
                ||npc.distanceTo(living)>24||!npc.hasLineOfSight(living)){
            data.remove(CURSE_TARGET);data.remove(CURSE_UNTIL);
            if(target instanceof LivingEntity subject){
                var state=subject.getPersistentData();
                if(state.hasUUID(CURSE_SOURCE)&&state.getUUID(CURSE_SOURCE).equals(npc.getUUID()))clearCurse(subject);
            }
            return;
        }
        if((data.getLong(CURSE_UNTIL)-level.getGameTime())%20!=0)return;
        if(blockedByRightHand(npc,living,npc.getEyePosition(),living.getBoundingBox().getCenter())){
            clearCurse(living);
            return;
        }
        living.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,23,0),npc);
        if(living.hurt(npc.damageSources().indirectMagic(npc,npc),RosterBalance.skillPower(npc,3))){
            Vec3 at=living.getBoundingBox().getCenter();
            Payloads.cue(npc,"aleister_karma",IMPACT,at,at,.7f);
        }
    }

    static void clearCurse(LivingEntity victim){victim.getPersistentData().remove(CURSE_SOURCE);}

    private static boolean isAmakusa(HumNpc npc) {
        return npc.characterId.equals("kanzaki")||npc.characterId.equals("tatemiya")||npc.characterId.equals("itsuwa");
    }

    private static HumNpc mugino(HumNpc npc) {
        return npc.level().getEntitiesOfClass(HumNpc.class,npc.getBoundingBox().inflate(22),
                other->other.isAlive()&&other.characterId.equals("mugino")&&other.phaseId().equals(other.profile().phase())
                        &&(other.follower==null||other.ally(npc))&&other.getTarget()!=npc)
                .stream().min(java.util.Comparator.comparingDouble(npc::distanceToSqr)).orElse(null);
    }

    private static Construct ironColossus(HumNpc npc) {
        return npc.level().getEntitiesOfClass(Construct.class,npc.getBoundingBox().inflate(25),
                c->c.isAlive()&&c.iron()&&c.belongsTo(npc)).stream().findFirst().orElse(null);
    }

    private static Projectile approaching(HumNpc npc,LivingEntity enemy) {
        var level=(ServerLevel)npc.level();
        return level.getEntitiesOfClass(Projectile.class,npc.getBoundingBox().inflate(13),p->{
            if(p.onGround()||p.getOwner()!=enemy)return false;
            Vec3 v=p.getDeltaMovement();
            Vec3 path=p.position().add(v.scale(16));
            return v.lengthSqr()>.04&&npc.getBoundingBox().inflate(.7).clip(p.position(),path).isPresent()
                    &&SkillTrajectory.surface(level,npc.getEyePosition(),p.position()).block()==null;
        }).stream().min(java.util.Comparator.comparingDouble(npc::distanceToSqr)).orElse(null);
    }

    static boolean screenDamage(LivingIncomingDamageEvent event) {
        if(event.getEntity() instanceof HumNpc material&&!material.level().isClientSide
                &&material.phaseId().equals("nt06_material")
                &&material.getPersistentData().getLong("BioHumMaterialShell")>material.level().getGameTime()
                &&event.getSource().getEntity() instanceof LivingEntity attacker
                &&material.getLookAngle().dot(attacker.position().subtract(material.position()).normalize())>.32) {
            material.getPersistentData().remove("BioHumMaterialShell");
            material.addShield(material.maxShield()*0.28f,1.35f);
            var point=material.getBoundingBox().getCenter();
            Payloads.cue(material,"material_counterform",PARRY,point,point,1.45f);
            event.setCanceled(true);
            return true;
        }
        if(!(event.getEntity() instanceof HumNpc npc)||npc.level().isClientSide
                ||!npc.characterId.equals("kakine")||npc.wings().isEmpty()
                ||npc.getPersistentData().getLong(WING_SCREEN)<=npc.level().getGameTime()
                ||event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_ARMOR))return false;
        Entity source=event.getSource().getDirectEntity();
        Entity attacker=event.getSource().getEntity();
        Vec3 from=attacker==null?null:attacker.position();
        if(!(source instanceof Projectile)&&(from==null||from.distanceToSqr(npc.position())<3.2*3.2))return false;
        if(from==null&&source instanceof Projectile p)from=p.position().subtract(p.getDeltaMovement().scale(3));
        if(from==null||npc.getLookAngle().multiply(1,0,1).normalize().dot(from.subtract(npc.position()).multiply(1,0,1).normalize())<.31)return false;
        if(attacker instanceof LivingEntity living&&!npc.validTarget(living))return false;
        if(source instanceof Projectile proj){
            Vec3 refractDir=proj.getDeltaMovement().yRot(1.22f).add(0,0.32,0).normalize();
            proj.setOwner(npc);
            proj.setDeltaMovement(refractDir.scale(Math.max(0.95,proj.getDeltaMovement().length())));
            proj.hasImpulse=true;
            Vec3 at=npc.getEyePosition();
            cue(npc,Skills.get("dark_matter_screen"),REFLECT,at,at.add(refractDir.scale(3.0)),1.35f);
            event.setCanceled(true);
            return true;
        }
        return false;
    }

    private static Vec3 findNearbyMagneticBlock(ServerLevel level, HumNpc npc) {
        BlockPos base = npc.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(base.offset(-10, -1, -10), base.offset(10, 6, 10))) {
            var st = level.getBlockState(p);
            if (st.is(Blocks.IRON_BLOCK) || st.is(Blocks.RAW_IRON_BLOCK) || st.is(Blocks.IRON_BARS)
                    || st.is(Blocks.IRON_DOOR) || st.is(Blocks.IRON_TRAPDOOR) || st.is(Blocks.CHAIN)) {
                Vec3 c = Vec3.atCenterOf(p);
                if (c.distanceToSqr(npc.getEyePosition()) >= 9.0) return c;
            }
        }
        return null;
    }

    private static SkillTrajectory.Hit magneticContact(HumNpc npc,Vec3 aim) {
        var level=(ServerLevel)npc.level();
        var eye=npc.getEyePosition();
        if(eye.distanceToSqr(aim)<3.1*3.1)return null;
        var hit=SkillTrajectory.surface(level,eye,aim.add(aim.subtract(eye).normalize().scale(.15)));
        if(hit.block()==null)return null;
        var state=level.getBlockState(hit.block());
        return state.is(Blocks.IRON_BLOCK)||state.is(Blocks.RAW_IRON_BLOCK)||state.is(Blocks.IRON_BARS)
                ||state.is(Blocks.IRON_DOOR)||state.is(Blocks.IRON_TRAPDOOR)||state.is(Blocks.CHAIN)?hit:null;
    }

    private static BlockPos runeSite(HumNpc npc,Vec3 aim) {
        var world=(ServerLevel)npc.level();
        var floor=BlockPos.containing(CombatSkills.ground(world,aim));
        if(!WorldEffects.inWorld(world,floor)||!world.getBlockState(floor).isAir()
                ||!world.getBlockState(floor.below()).isSolid()
                ||!world.getEntitiesOfClass(RuneAnchor.class,new AABB(floor).inflate(.3)).isEmpty())return null;
        return SkillTrajectory.surface(world,npc.getEyePosition(),Vec3.atCenterOf(floor)).block()==null?floor:null;
    }

    private static BlockPos water(HumNpc npc) {
        var world=(ServerLevel)npc.level();
        for(BlockPos p:BlockPos.betweenClosed(npc.blockPosition().offset(-4,-2,-4),npc.blockPosition().offset(4,2,4))){
            if(WorldEffects.inWorld(world,p)&&world.getFluidState(p).is(FluidTags.WATER)
                    &&npc.getEyePosition().distanceToSqr(Vec3.atCenterOf(p))<=30
                    &&SkillTrajectory.surface(world,npc.getEyePosition(),Vec3.atCenterOf(p)).block()==null)return p.immutable();
        }
        return null;
    }

    private static void field(HumNpc npc,Skills.Skill skill,Vec3 at,float size){cue(npc,skill,FIELD,at,at,size);}
    private static void cue(HumNpc npc,Skills.Skill skill,Payloads.Cue type,Vec3 from,Vec3 to,float size){
        Payloads.cue(npc,skill.id(),type,from,to,size);
    }

    private CharacterArts(){}
}
