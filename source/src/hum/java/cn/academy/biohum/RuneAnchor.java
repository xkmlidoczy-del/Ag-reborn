package cn.academy.biohum;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.level.Level;
import net.minecraft.nbt.CompoundTag;
import java.util.UUID;
public final class RuneAnchor extends PathfinderMob {
 public UUID creator;public long expires;
 private String sourceSkill="rune_summon";
 private long cast=-1;
 private int tier=-1;
 void bind(HumNpc npc,String skill){
  creator=npc.getUUID();sourceSkill=skill;cast=npc.techniqueStarted();tier=npc.visualTier(skill);
  var hpAttr=getAttribute(Attributes.MAX_HEALTH);
  double hp=Math.max(8.0,Math.min(240.0,npc.getMaxHealth()*0.04));
  if(hpAttr!=null)hpAttr.setBaseValue(hp);
  setHealth((float)hp);
 }
 public RuneAnchor(EntityType<? extends PathfinderMob> t,Level l){super(t,l);setNoAi(true);setPersistenceRequired();}
 public static AttributeSupplier.Builder attributes(){return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,2).add(Attributes.MOVEMENT_SPEED,0);}
 @Override public void tick(){super.tick();if(!level().isClientSide&&expires>0&&level().getGameTime()>=expires){extinguish();discard();}}
 @Override public void die(net.minecraft.world.damagesource.DamageSource source){
  if(isDeadOrDying()&&!isRemoved())extinguish();
  super.die(source);
 }
 private void extinguish(){
  if(level() instanceof net.minecraft.server.level.ServerLevel server&&creator!=null){
   var at=position().add(0,.09,0);
   Payloads.cue(server,creator,sourceSkill,cast>=0?cast:expires-600,Payloads.Cue.CANCEL,at,at,.61f,0,getUUID(),tier);
  }
 }
 @Override public void addAdditionalSaveData(CompoundTag t){super.addAdditionalSaveData(t);if(creator!=null)t.putUUID("Creator",creator);t.putLong("Expires",expires);t.putString("SourceSkill",sourceSkill);t.putLong("SourceCast",cast);t.putInt("SourceTier",tier);}
 @Override public void readAdditionalSaveData(CompoundTag t){super.readAdditionalSaveData(t);creator=t.hasUUID("Creator")?t.getUUID("Creator"):null;expires=t.getLong("Expires");sourceSkill=t.contains("SourceSkill")?t.getString("SourceSkill"):"rune_summon";cast=t.contains("SourceCast")?t.getLong("SourceCast"):-1;tier=t.contains("SourceTier")?t.getInt("SourceTier"):-1;}
}
