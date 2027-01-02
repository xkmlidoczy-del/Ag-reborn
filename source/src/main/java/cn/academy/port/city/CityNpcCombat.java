package cn.academy.port.city;

import cn.academy.port.AbilityDamage;
import cn.academy.port.canon.EntityAbilityRuntime;
import cn.academy.port.core.AbilityProgress;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;

/** Bounded, non-griefing city defense; native skill controllers and resource ledgers own every actual action. */
@EventBusSubscriber(modid="academy")
public final class CityNpcCombat implements EntityAbilityRuntime.Host {
    public enum Mode { DAILY, ALERT, CASTING, RETREATING, RECOVERING, RETURNING, DOWNED }
    private final CityNpcEntity npc;
    private final CityNpcAbilityData data;
    private final EntityAbilityRuntime runtime;
    private BlockPos home;
    private Mode mode=Mode.DAILY;
    private LivingEntity enemy;
    private UUID duel;
    private UUID storyTarget;
    private int storyGunVariant=-1;
    private long duelUntil,lastThreat,nextDecision,nextMeleeStrike,nextStoryShot;
    private String identity="";
    private boolean fleeOnly;
    private CityNpcEntity.Activity previousActivity=CityNpcEntity.Activity.STAND;
    private CityNpcEntity.Expression previousExpression=CityNpcEntity.Expression.NEUTRAL;
    public CityNpcCombat(CityNpcEntity npc){this.npc=npc;home=npc.blockPosition();data=new CityNpcAbilityData(npc);runtime=new EntityAbilityRuntime(this);}
    @Override public LivingEntity entity(){return npc;}
    @Override public AbilityProgress ability(){return data.ability;}
    @Override public java.math.BigDecimal growthPosition(){return npc.esper()==CityEspers.Profile.NONE?null:data.position();}
    @Override public java.math.BigDecimal damageUnit(){return data.damageUnit();}
    @Override public double additionalBaseCost(){return data.baseSkillCost();}
    @Override public double additionalCp(){return data.skillCp;}
    public double additionalMaximum(){return data.skillMaximum();}
    @Override public boolean spendAdditional(String id,double cost,int cooldown){return data.spendSkill(id,cost,cooldown);}
    @Override public boolean material(String kind,int count,boolean consume){return data.material(kind,count,consume);}
    public EntityAbilityRuntime runtime(){return runtime;}
    public Mode mode(){return mode;}
    public boolean busy(){return mode!=Mode.DAILY||runtime.busy()||cn.academy.port.city.defense.CityDefense.escorted(npc);}
    public boolean dueling(){return duel!=null;}
    public boolean dueling(Player p){return duel!=null&&duel.equals(p.getUUID());}
    public boolean isStoryHostile(){return storyTarget!=null;}
    public void engageStoryTarget(ServerPlayer target,int gunVariant){
        if(target==null)return;
        this.storyTarget=target.getUUID();
        this.storyGunVariant=gunVariant;
        this.enemy=target;
        this.home=npc.blockPosition();
        this.fleeOnly=false;
        this.mode=Mode.ALERT;
        this.lastThreat=npc.level().getGameTime();
        this.nextDecision=this.lastThreat+10;
        publish();
    }
    private static boolean lowHealth(LivingEntity entity) {
        return cn.academy.port.highpower.CityNpcPower.health(entity).compareTo(
                cn.academy.port.highpower.CityNpcPower.maxHealth(entity).multiply(new java.math.BigDecimal("0.15")).max(java.math.BigDecimal.valueOf(2)))<=0;
    }
    void dailyHome(BlockPos point){if(!busy())home=point.immutable();}
    @Override public boolean mayAttack(LivingEntity target) {
        if(target==null||target==npc||target instanceof CityNpcEntity||!target.isAlive()||target.isRemoved()
                ||target.level()!=npc.level()||target.isAlliedTo(npc)||npc.isAlliedTo(target))return false;
        if(target instanceof Player p)return (duel!=null&&duel.equals(p.getUUID())
                || storyTarget!=null&&storyTarget.equals(p.getUUID()))&&!p.isCreative()&&!p.isSpectator();
        return !(target instanceof cn.academy.port.city.defense.GuardianEntity)
                && (target == enemy || cn.academy.port.canon.CanonTargetPolicy.hostile(target));
    }
    public void identity(String value) {
        identity=value;
        if(npc.level() instanceof ServerLevel level)data.load(CityNpcMemory.get(level).read(value));
        publish();
    }
    public void checkpoint() {
        if(npc.isAlive()&&!identity.isEmpty()&&npc.level() instanceof ServerLevel level)CityNpcMemory.get(level).write(identity,data.save());
    }
    public CompoundTag save(){return data.save();}
    public void load(CompoundTag tag){data.load(tag);publish();}
    void close(boolean died){
        runtime.clear();
        if (died && !identity.isEmpty() && npc.level() instanceof ServerLevel level) CityNpcMemory.get(level).forget(identity);
        else checkpoint();
    }
    private void rememberDaily() {
        CityDialogue.interrupt(npc);
        if(mode==Mode.DAILY){previousActivity=npc.activity();previousExpression=npc.expression();}
        npc.getNavigation().stop();
    }
    public boolean startDuel(ServerPlayer player) {
        if(busy()||npc.esper()==CityEspers.Profile.NONE||npc.getHealth()<npc.getMaxHealth()*.5f||player.isCreative()||player.isSpectator()||npc.distanceToSqr(player)>64)return false;
        rememberDaily();duel=player.getUUID();duelUntil=npc.level().getGameTime()+1200;enemy=player;lastThreat=npc.level().getGameTime();mode=Mode.ALERT;fleeOnly=false;nextDecision=lastThreat+20;
        player.sendSystemMessage(Component.translatable("academy.city.combat.duel_started"));publish();return true;
    }
    public void finishDuel(String reason) {
        if(duel!=null&&npc.level() instanceof ServerLevel level) {
            var player=level.getPlayerByUUID(duel);if(player!=null)player.sendSystemMessage(Component.translatable("academy.city.combat."+reason));
        }
        duel=null;enemy=null;runtime.abort();mode=Mode.RETURNING;nextDecision=0;publish();checkpoint();
    }
    public void attacked(DamageSource source) {
        if(source.getEntity() instanceof LivingEntity attacker&&attacker!=npc) {
            if(attacker instanceof Player) {
                if(dueling((Player)attacker)){enemy=attacker;lastThreat=npc.level().getGameTime();}
                else if(storyTarget!=null&&storyTarget.equals(attacker.getUUID())){enemy=attacker;fleeOnly=false;mode=Mode.ALERT;lastThreat=npc.level().getGameTime();}
                else if(!busy()){rememberDaily();mode=Mode.RETREATING;enemy=attacker;lastThreat=npc.level().getGameTime();}
            } else if (!(attacker instanceof CityNpcEntity) && !(attacker instanceof cn.academy.port.city.defense.GuardianEntity)
                    && !attacker.isAlliedTo(npc) && !npc.isAlliedTo(attacker)) {
                if(mode==Mode.DAILY)rememberDaily();enemy=attacker;fleeOnly=false;lastThreat=npc.level().getGameTime();mode=Mode.ALERT;
            }
        }
    }
    public float protect(DamageSource source,float amount) {
        boolean sparringHit = sparringHit(source);
        if (duel != null && !sparringHit) finishDuel("duel_finished");
        attacked(source);
        if (cn.academy.port.highpower.CityNpcPower.active(npc)) return amount;
        return source.getEntity() != null
                && !cn.academy.port.highpower.HighPowerCombat.isExactSkillSource(source)
                ? runtime.absorb(amount) : amount;
    }

    /** Only damage from the consenting partner carries the nonlethal floor. */
    public boolean sparringHit(DamageSource source) {
        return source.getEntity() instanceof Player player && dueling(player);
    }
    public boolean practice(ServerPlayer player) {
        if(busy()||npc.esper()==CityEspers.Profile.NONE)return false;
        var definitions=runtime.available();
        for(var d:definitions)if(runtime.canStart(d,null,true)) {
            rememberDaily();if(runtime.begin(d,null,true)){mode=Mode.CASTING;enemy=null;checkpoint();publish();return true;}
        }
        return false;
    }
    private boolean guardian(){return npc.look()==CityNpcEntity.Look.GUARD;}
    private boolean enemyValid(){return enemy!=null&&enemy.isAlive()&&!enemy.isRemoved()&&enemy.level()==npc.level()&&npc.distanceToSqr(enemy)<28*28;}
    public void tick() {
        long now=npc.level().getGameTime();data.tick();runtime.tick();
        if(cn.academy.port.city.defense.CityDefense.escorted(npc)&&duel==null){runtime.abort();return;}
        if(now%100==0)checkpoint();if(now%5==0)publish();
        if(storyTarget!=null&&npc.level() instanceof ServerLevel srv){
            var sp=srv.getPlayerByUUID(storyTarget);
            if(sp!=null&&sp.isAlive()&&!sp.isCreative()&&!sp.isSpectator()){
                enemy=sp;lastThreat=now;fleeOnly=false;if(mode==Mode.DAILY||mode==Mode.RETURNING)mode=Mode.ALERT;
                if(storyGunVariant>=0&&now>=nextStoryShot&&npc.distanceToSqr(sp)<36*36&&cn.academy.port.fleet.FleetBallistics.clearShot(npc,sp)){
                    var stack=npc.getMainHandItem();
                    if(stack.getItem() instanceof cn.academy.port.fleet.GunItem gun){
                        int ammo=cn.academy.port.fleet.GunItem.ammo(stack);
                        if(ammo<=0){cn.academy.port.fleet.GunItem.ammo(stack,gun.capacity());nextStoryShot=now+30;}
                        else{
                            cn.academy.port.fleet.GunItem.ammo(stack,ammo-1);
                            cn.academy.port.fleet.GunItem.lastFire(stack,now);
                            nextStoryShot=now+Math.max(12,cn.academy.port.fleet.InteractionLab.COOLDOWN[gun.variant]*2);
                            cn.academy.port.fleet.AudioDefs.emit(npc,gun.variant,"fire",now);
                            cn.academy.port.fleet.FleetBallistics.fire(npc,gun.variant,sp.getBoundingBox().getCenter().subtract(npc.getEyePosition().add(0,-.12,0)));
                        }
                    }
                }
            }
        }
        if(duel!=null) {
            if(!enemyValid()||now>=duelUntil||enemy instanceof Player p&&(p.isCreative()||p.isSpectator())) {finishDuel("duel_finished");return;}
            if(lowHealth(enemy)){finishDuel("duel_player_yield");return;}
            if(lowHealth(npc)){finishDuel("duel_npc_yield");return;}
        }
        if(runtime.busy()) {
            mode=Mode.CASTING;npc.getNavigation().stop();npc.perform(CityNpcEntity.Activity.CAST,CityNpcEntity.Expression.FOCUS);
            if(enemyValid())npc.getLookControl().setLookAt(enemy,30,30);return;
        }
        if(mode==Mode.CASTING&&enemy==null){mode=Mode.RETURNING;}
        if(mode==Mode.DAILY) {
            if(now%20==Math.floorMod(npc.getId(),20)) {
                var danger=((ServerLevel)npc.level()).getEntitiesOfClass(Monster.class,npc.getBoundingBox().inflate(guardian()?18:10,6,guardian()?18:10),m -> m.isAlive()&&npc.hasLineOfSight(m)
                        &&(m.getTarget()==npc||(guardian()||npc.distanceToSqr(m)<36)&&(m.getTarget() instanceof Player||m.getTarget() instanceof CityNpcEntity)))
                        .stream().min(Comparator.comparingDouble(npc::distanceToSqr)).orElse(null);
                if(danger!=null){rememberDaily();enemy=danger;lastThreat=now;fleeOnly=!guardian()&&danger.getTarget()!=npc;mode=fleeOnly?Mode.RETREATING:Mode.ALERT;}
            }
            if(now%20==0){if(npc.getHealth()<npc.getMaxHealth()) {
                if(cn.academy.port.highpower.CityNpcPower.active(npc))cn.academy.port.highpower.HighPowerCombat.healCityNpc(npc,
                        cn.academy.port.highpower.CityNpcPower.maxHealth(npc).multiply(java.math.BigDecimal.valueOf(.4/(20+10.0*npc.esperLevel()))));
                else npc.heal(.4f);
            }if(npc.distanceToSqr(Vec3.atBottomCenterOf(home))<16)data.supplyAtHome();}
            return;
        }
        if(now<nextDecision)return;nextDecision=now+(mode==Mode.ALERT?3:4);
        if(mode==Mode.RETURNING) {
            if(npc.distanceToSqr(Vec3.atBottomCenterOf(home))>6&&now-lastThreat<600) {
                npc.getNavigation().moveTo(home.getX()+.5,home.getY(),home.getZ()+.5,.9);return;
            }
            enemy=null;mode=Mode.DAILY;npc.perform(previousActivity,previousExpression);npc.endConversation();publish();return;
        }
        if(!enemyValid()||duel==null&&now-lastThreat>400||npc.distanceToSqr(Vec3.atBottomCenterOf(home))>28*28) {
            runtime.abort();enemy=null;mode=Mode.RETURNING;return;
        }
        npc.getLookControl().setLookAt(enemy,30,30);
        if(storyTarget!=null&&storyGunVariant>=0&&enemyValid()){
            mode=Mode.ALERT;
            double dist=npc.distanceTo(enemy);
            if(dist>14.0) npc.getNavigation().moveTo(enemy,1.02);
            else if(dist<6.0) retreat(enemy);
            else circleStrafe(enemy,now);
            return;
        }
        var state=data.ability;
        if(fleeOnly||npc.esper()==CityEspers.Profile.NONE||!mayAttack(enemy)||!state.overloadFine||state.cp<state.maxCp()*.12||state.overload>state.maxOverload()*.82
                ||data.skillCp<data.skillMaximum()*.12
                ||(mode==Mode.RECOVERING||mode==Mode.RETREATING)&&(state.cp<state.maxCp()*.35||state.overload>state.maxOverload()*.4||data.skillCp<data.skillMaximum()*.35)) {
            mode=!state.overloadFine?Mode.RECOVERING:Mode.RETREATING;retreat(enemy);return;
        }
        mode=Mode.ALERT;
        var options=runtime.available();double distance=npc.distanceTo(enemy);
        var defense=options.stream().filter(d -> d.kind()==EntityAbilityRuntime.Kind.DEFENSE&&runtime.canStart(d,enemy,false)).findFirst().orElse(null);
        if(defense!=null&&(runtime.shield()==0||npc.getHealth()<npc.getMaxHealth()*.6f)&&cast(defense))return;
        var attack=options.stream().filter(d -> (d.kind()==EntityAbilityRuntime.Kind.ATTACK||d.kind()==EntityAbilityRuntime.Kind.CONTROL)&&runtime.canStart(d,enemy,false))
                .max(Comparator.<EntityAbilityRuntime.Definition>comparingInt(EntityAbilityRuntime.Definition::level).thenComparingDouble(d -> runtime.cost(d).damage())).orElse(null);
        if(attack!=null&&cast(attack))return;
        if(distance<=3) {
            var movement=options.stream().filter(d -> d.kind()==EntityAbilityRuntime.Kind.MOBILITY&&runtime.canStart(d,enemy,false)).findFirst().orElse(null);
            if(movement!=null&&cast(movement))return;
            if(!runtime.busy()&&npc.hasLineOfSight(enemy)&&now>=nextMeleeStrike&&meleeStrike(enemy,now))return;
            if(npc.getHealth()<npc.getMaxHealth()*.35f||!npc.hasLineOfSight(enemy))retreat(enemy);
            else circleStrafe(enemy,now);
            return;
        }
        if(npc.hasLineOfSight(enemy))npc.getNavigation().moveTo(enemy,.95);
        else retreat(enemy);
    }
    private boolean meleeStrike(LivingEntity target, long now) {
        if(!mayAttack(target))return false;
        double dmg=Math.max(1.0,npc.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE));
        if(target instanceof Player player&&dueling(player)
                &&!cn.academy.port.highpower.HighPowerCombat.enabled(player)) {
            float floor=Math.max(2f,player.getMaxHealth()*.15f);
            dmg=Math.min(dmg,Math.max(0f,player.getHealth()-floor));
        }
        boolean hit=dmg>0&&target.hurt(npc.damageSources().mobAttack(npc),(float)dmg);
        if(hit) {
            npc.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            Vec3 push=target.position().subtract(npc.position()).multiply(1,0,1);
            if(push.lengthSqr()>1e-4) {
                push=push.normalize().scale(0.32);
                target.push(push.x,0.12,push.z);
                target.hurtMarked=true;
            }
            npc.perform(CityNpcEntity.Activity.STAND,CityNpcEntity.Expression.FOCUS);
            nextMeleeStrike=now+14;
            return true;
        }
        nextMeleeStrike=now+6;
        return false;
    }
    private boolean cast(EntityAbilityRuntime.Definition d) {
        if(!runtime.begin(d,enemy,false))return false;
        mode=Mode.CASTING;npc.getNavigation().stop();npc.perform(CityNpcEntity.Activity.CAST,CityNpcEntity.Expression.FOCUS);checkpoint();publish();return true;
    }
    private void circleStrafe(LivingEntity threat, long now) {
        Vec3 toEnemy=threat.position().subtract(npc.position()).multiply(1,0,1);
        if(toEnemy.lengthSqr()<1e-4)toEnemy=Vec3.directionFromRotation(0,npc.getYRot());
        else toEnemy=toEnemy.normalize();
        int sign=((npc.getId()+(int)(now/24))&1)==0?1:-1;
        for(int side:new int[]{sign,-sign}) {
            Vec3 lateral=new Vec3(-toEnemy.z*side,0,toEnemy.x*side).scale(2.4);
            Vec3 at=npc.position().add(lateral).subtract(toEnemy.scale(0.35));
            var path=npc.getNavigation().createPath(BlockPos.containing(at),1);
            if(path!=null&&path.canReach()){npc.getNavigation().moveTo(path,.92);npc.perform(CityNpcEntity.Activity.STAND,CityNpcEntity.Expression.FOCUS);return;}
        }
        npc.getNavigation().stop();npc.perform(CityNpcEntity.Activity.STAND,CityNpcEntity.Expression.FOCUS);
    }
    private void retreat(LivingEntity threat) {
        Vec3 away=npc.position().subtract(threat.position()).multiply(1,0,1).normalize();
        for(int angle:new int[]{0,45,-45,90,-90}) {
            Vec3 at=npc.position().add(away.yRot((float)Math.toRadians(angle)).scale(5));
            var path=npc.getNavigation().createPath(BlockPos.containing(at),1);
            if(path!=null&&path.canReach()){npc.getNavigation().moveTo(path,1.12);npc.perform(CityNpcEntity.Activity.STAND,CityNpcEntity.Expression.FOCUS);return;}
        }
        npc.getNavigation().stop();npc.perform(CityNpcEntity.Activity.CHECK,CityNpcEntity.Expression.FOCUS);
    }
    private void publish(){npc.combatSnapshot(data.ability,mode,runtime.activeSkill(),cn.academy.port.highpower.HighPowerCombat.enabled(npc)?cn.academy.port.highpower.HighPowerCombat.shield(npc).doubleValue():runtime.shield());}
    @SubscribeEvent(priority=EventPriority.LOWEST) public static void nonlethal(LivingDamageEvent.Pre event) {
        if(event.getSource() instanceof AbilityDamage.EntitySkillDamageSource&&event.getSource().getEntity() instanceof CityNpcEntity npc
                &&event.getEntity() instanceof Player player&&npc.combat().dueling(player)&&!cn.academy.port.highpower.HighPowerCombat.enabled(player))
            event.setNewDamage(Math.min(event.getNewDamage(),Math.max(0,player.getHealth()-Math.max(2,player.getMaxHealth()*.15f))));
        if (event.getEntity() instanceof CityNpcEntity npc && npc.combat().sparringHit(event.getSource())
                && !cn.academy.port.highpower.CityNpcPower.active(npc)) {
            float floor = Math.max(1, npc.getMaxHealth() * .15f);
            event.setNewDamage(Math.min(event.getNewDamage(), Math.max(0, npc.getHealth() - floor)));
        }
    }
}
