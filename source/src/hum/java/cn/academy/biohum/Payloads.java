package cn.academy.biohum;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import java.util.function.IntConsumer;
import java.util.function.Consumer;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

public final class Payloads {
 public static IntConsumer openClient=id->{};
 public static Consumer<SkillCue> cueClient=cue->{};
 public static Consumer<PhaseState> phaseClient=state->{};
 public static Consumer<DomainState> domainClient=state->{};
 public static Consumer<ApexState> apexClient=state->{};
 public static Consumer<WorldPresenceState> worldPresenceClient=state->{};
 public static Consumer<PresenceArrival> presenceArrivalClient=arrival->{};
 public static Consumer<AftermathScar> aftermathScarClient=scar->{};

 public record Open(int entity) implements CustomPacketPayload {
  public static final Type<Open> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BioHum.ID,"open"));
  public static final StreamCodec<RegistryFriendlyByteBuf,Open> CODEC=StreamCodec.of((b,p)->b.writeVarInt(p.entity),b->new Open(b.readVarInt()));
  @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }
 public record Action(int entity,String action) implements CustomPacketPayload {
  public static final Type<Action> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BioHum.ID,"action"));
  public static final StreamCodec<RegistryFriendlyByteBuf,Action> CODEC=StreamCodec.of((b,p)->{b.writeVarInt(p.entity);b.writeUtf(p.action,128);},b->new Action(b.readVarInt(),b.readUtf(128)));
  @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }
 public enum Cue { RELEASE, BEAM, IMPACT, MOVE, CANCEL, FIELD, REFLECT, TERRAIN,
                   WINDUP, WALL, PARRY, WHIFF, RECOVER, ILLUSION }
 public record PhaseState(String phase, BlockPos anchor, int radius, long began, boolean ready) implements CustomPacketPayload {
  public static final Type<PhaseState> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BioHum.ID,"othinus_phase"));
  public static final StreamCodec<RegistryFriendlyByteBuf,PhaseState> CODEC=StreamCodec.of((b,p)->{
   b.writeUtf(p.phase,32);b.writeBlockPos(p.anchor);b.writeVarInt(p.radius);b.writeVarLong(p.began);b.writeBoolean(p.ready);
  },b->new PhaseState(b.readUtf(32),b.readBlockPos(),b.readVarInt(),b.readVarLong(),b.readBoolean()));
  public static PhaseState clear(){return new PhaseState("",BlockPos.ZERO,0,0,true);}
  @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }
 public record DomainState(UUID id, String kind, BlockPos origin, BlockPos anchor, BlockPos crosswalk,
                           float dirX, float dirZ, int radius, long started, int duration,
                           boolean restoring, long restoreStarted, boolean glowEnabled,
                           float waveProgress, int terrainRevision, int[] columnCells) implements CustomPacketPayload {
  public static final Type<DomainState> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BioHum.ID,"encounter_domain"));
  public static final StreamCodec<RegistryFriendlyByteBuf,DomainState> CODEC=StreamCodec.of((b,p)->{
   b.writeUUID(p.id);b.writeUtf(p.kind,32);b.writeBlockPos(p.origin);b.writeBlockPos(p.anchor);b.writeBlockPos(p.crosswalk);
   b.writeFloat(p.dirX);b.writeFloat(p.dirZ);b.writeVarInt(p.radius);b.writeVarLong(p.started);
   b.writeVarInt(p.duration);b.writeBoolean(p.restoring);b.writeVarLong(p.restoreStarted);b.writeBoolean(p.glowEnabled);
   b.writeFloat(p.waveProgress);b.writeVarInt(p.terrainRevision);
   b.writeVarIntArray(p.columnCells==null?new int[0]:p.columnCells);
  },b->new DomainState(b.readUUID(),b.readUtf(32),b.readBlockPos(),b.readBlockPos(),b.readBlockPos(),
   b.readFloat(),b.readFloat(),b.readVarInt(),b.readVarLong(),
   b.readVarInt(),b.readBoolean(),b.readVarLong(),b.readBoolean(),
   b.readFloat(),b.readVarInt(),b.readVarIntArray(4096)));
  public static DomainState remove(UUID id){
   return new DomainState(id,"",BlockPos.ZERO,BlockPos.ZERO,BlockPos.ZERO,1f,0f,0,0,0,false,0,true,0f,0,new int[0]);
  }
  public static int packCell(int dx,int dz,int halfSteps,int flags){
   int x=Math.clamp(dx+32,0,63);
   int z=Math.clamp(dz+32,0,63);
   int h=Math.clamp(halfSteps+16,0,63);
   return x|(z<<6)|(h<<12)|((flags&0x3FFF)<<18);
  }
  public static int cellDx(int packed){return (packed&0x3F)-32;}
  public static int cellDz(int packed){return ((packed>>>6)&0x3F)-32;}
  public static int cellHalfSteps(int packed){return ((packed>>>12)&0x3F)-16;}
  public static int cellFlags(int packed){return (packed>>>18)&0x3FFF;}
  @Override public boolean equals(Object o){
   if(this==o)return true;
   if(!(o instanceof DomainState that))return false;
   return Float.compare(dirX,that.dirX)==0&&Float.compare(dirZ,that.dirZ)==0&&radius==that.radius
     &&started==that.started&&duration==that.duration&&restoring==that.restoring
     &&restoreStarted==that.restoreStarted&&glowEnabled==that.glowEnabled
     &&Float.compare(waveProgress,that.waveProgress)==0&&terrainRevision==that.terrainRevision
     &&java.util.Objects.equals(id,that.id)&&java.util.Objects.equals(kind,that.kind)
     &&java.util.Objects.equals(origin,that.origin)&&java.util.Objects.equals(anchor,that.anchor)
     &&java.util.Objects.equals(crosswalk,that.crosswalk)&&java.util.Arrays.equals(columnCells,that.columnCells);
  }
  @Override public int hashCode(){
   int h=java.util.Objects.hash(id,kind,origin,anchor,crosswalk,dirX,dirZ,radius,started,duration,
     restoring,restoreStarted,glowEnabled,waveProgress,terrainRevision);
   return 31*h+java.util.Arrays.hashCode(columnCells);
  }
  @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }

 /** Synchronizes persistent interactive T5/T4 phenomena (Nephthys tributaries, Niang-Niang treasures, CRC 7 walls, Coronzon nodes, Alice doors, Aiwass refraction). */
 public record ApexState(UUID id, String kind, UUID caster, UUID subject, Vec3 primary, Vec3 secondary,
                         float radius, long started, int duration, int stateMask, int auxData) implements CustomPacketPayload {
  public static final Type<ApexState> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BioHum.ID,"apex_state"));
  public static final StreamCodec<RegistryFriendlyByteBuf,ApexState> CODEC=StreamCodec.of((b,p)->{
   b.writeUUID(p.id);b.writeUtf(p.kind,32);b.writeUUID(p.caster);
   b.writeNullable(p.subject,(buf,u)->buf.writeUUID(u));
   b.writeDouble(p.primary.x);b.writeDouble(p.primary.y);b.writeDouble(p.primary.z);
   b.writeDouble(p.secondary.x);b.writeDouble(p.secondary.y);b.writeDouble(p.secondary.z);
   b.writeFloat(p.radius);b.writeVarLong(p.started);b.writeVarInt(p.duration);
   b.writeVarInt(p.stateMask);b.writeVarInt(p.auxData);
  },b->new ApexState(b.readUUID(),b.readUtf(32),b.readUUID(),
   b.readNullable(buf->buf.readUUID()),
   new Vec3(b.readDouble(),b.readDouble(),b.readDouble()),
   new Vec3(b.readDouble(),b.readDouble(),b.readDouble()),
   b.readFloat(),b.readVarLong(),b.readVarInt(),b.readVarInt(),b.readVarInt()));
  public static ApexState remove(UUID id,UUID caster){
   return new ApexState(id,"",caster,null,Vec3.ZERO,Vec3.ZERO,0f,0L,0,0,0);
  }
  @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }

 public record PresenceEntry(UUID entityId, String actor, String phase, int tierRank,
                             double x, double y, double z, float visualRadius, float lawRadius,
                             int lawFlags, long seenTick) {}

 public record ClashPair(UUID a, UUID b, double midX, double midY, double midZ,
                         float dirX, float dirZ, int rgbA, int rgbB, float intensity) {}

 public record WorldPresenceState(List<PresenceEntry> entries, List<ClashPair> clashes) implements CustomPacketPayload {
  public static final Type<WorldPresenceState> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BioHum.ID,"world_presence"));
  public static final StreamCodec<RegistryFriendlyByteBuf,WorldPresenceState> CODEC=StreamCodec.of((b,p)->{
   b.writeVarInt(p.entries.size());
   for(var e:p.entries){
    b.writeUUID(e.entityId);b.writeUtf(e.actor,32);b.writeUtf(e.phase,48);b.writeVarInt(e.tierRank);
    b.writeDouble(e.x);b.writeDouble(e.y);b.writeDouble(e.z);
    b.writeFloat(e.visualRadius);b.writeFloat(e.lawRadius);b.writeVarInt(e.lawFlags);b.writeVarLong(e.seenTick);
   }
   b.writeVarInt(p.clashes.size());
   for(var c:p.clashes){
    b.writeUUID(c.a);b.writeUUID(c.b);
    b.writeDouble(c.midX);b.writeDouble(c.midY);b.writeDouble(c.midZ);
    b.writeFloat(c.dirX);b.writeFloat(c.dirZ);b.writeInt(c.rgbA);b.writeInt(c.rgbB);b.writeFloat(c.intensity);
   }
  },b->{
   int n=Math.min(64,b.readVarInt());
   List<PresenceEntry> entries=new ArrayList<>(n);
   for(int i=0;i<n;i++){
    entries.add(new PresenceEntry(b.readUUID(),b.readUtf(32),b.readUtf(48),b.readVarInt(),
      b.readDouble(),b.readDouble(),b.readDouble(),b.readFloat(),b.readFloat(),b.readVarInt(),b.readVarLong()));
   }
   int m=Math.min(32,b.readVarInt());
   List<ClashPair> clashes=new ArrayList<>(m);
   for(int i=0;i<m;i++){
    clashes.add(new ClashPair(b.readUUID(),b.readUUID(),b.readDouble(),b.readDouble(),b.readDouble(),
      b.readFloat(),b.readFloat(),b.readInt(),b.readInt(),b.readFloat()));
   }
   return new WorldPresenceState(entries,clashes);
  });
  public static WorldPresenceState empty(){return new WorldPresenceState(List.of(),List.of());}
  @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }

 public record PresenceArrival(UUID entityId, String actor, String phase, int tierRank, Vec3 pos,
                               int primaryRgb, int accentRgb, String subtitle) implements CustomPacketPayload {
  public static final Type<PresenceArrival> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BioHum.ID,"presence_arrival"));
  public static final StreamCodec<RegistryFriendlyByteBuf,PresenceArrival> CODEC=StreamCodec.of((b,p)->{
   b.writeUUID(p.entityId);b.writeUtf(p.actor,32);b.writeUtf(p.phase,48);b.writeVarInt(p.tierRank);
   writeVec(b,p.pos);b.writeInt(p.primaryRgb);b.writeInt(p.accentRgb);b.writeUtf(p.subtitle==null?"":p.subtitle,96);
  },b->new PresenceArrival(b.readUUID(),b.readUtf(32),b.readUtf(48),b.readVarInt(),
    readVec(b),b.readInt(),b.readInt(),b.readUtf(96)));
  @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }

 public record AftermathScar(UUID id, String kind, Vec3 center, Vec3 axis, float radius,
                             long started, int duration, int primaryRgb, int accentRgb) implements CustomPacketPayload {
  public static final Type<AftermathScar> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BioHum.ID,"aftermath_scar"));
  public static final StreamCodec<RegistryFriendlyByteBuf,AftermathScar> CODEC=StreamCodec.of((b,p)->{
   b.writeUUID(p.id);b.writeUtf(p.kind,32);writeVec(b,p.center);writeVec(b,p.axis);
   b.writeFloat(p.radius);b.writeVarLong(p.started);b.writeVarInt(p.duration);
   b.writeInt(p.primaryRgb);b.writeInt(p.accentRgb);
  },b->new AftermathScar(b.readUUID(),b.readUtf(32),readVec(b),readVec(b),
    b.readFloat(),b.readVarLong(),b.readVarInt(),b.readInt(),b.readInt()));
  @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }

 private static void writeVec(RegistryFriendlyByteBuf b, Vec3 p){b.writeDouble(p.x);b.writeDouble(p.y);b.writeDouble(p.z);}
 private static Vec3 readVec(RegistryFriendlyByteBuf b){return new Vec3(b.readDouble(),b.readDouble(),b.readDouble());}

 public record Cast(UUID actor, String skill, long started) {}
 public record SkillCue(UUID actor, String skill, long started, long time, Cue cue, Vec3 from, Vec3 to,
                        float size, int step, UUID subject, int tier) implements CustomPacketPayload {
  public static final Type<SkillCue> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BioHum.ID,"skill_cue"));
  public static final StreamCodec<RegistryFriendlyByteBuf,SkillCue> CODEC=StreamCodec.of((b,p)->{
   b.writeUUID(p.actor);b.writeUtf(p.skill,96);b.writeVarLong(p.started);b.writeVarLong(p.time);
   b.writeEnum(p.cue);vector(b,p.from);vector(b,p.to);b.writeFloat(p.size);
   b.writeVarInt(p.step+1);b.writeNullable(p.subject,(buf,id)->buf.writeUUID(id));b.writeByte(p.tier);
  },b->new SkillCue(b.readUUID(),b.readUtf(96),b.readVarLong(),b.readVarLong(),b.readEnum(Cue.class),
    vector(b),vector(b),b.readFloat(),b.readVarInt()-1,b.readNullable(buf->buf.readUUID()),b.readUnsignedByte()));
  public Cast cast(){return new Cast(actor,skill,started);}
  private static void vector(RegistryFriendlyByteBuf b,Vec3 p){b.writeDouble(p.x);b.writeDouble(p.y);b.writeDouble(p.z);}
  private static Vec3 vector(RegistryFriendlyByteBuf b){return new Vec3(b.readDouble(),b.readDouble(),b.readDouble());}
  @Override public Type<? extends CustomPacketPayload> type(){return TYPE;}
 }
 public static void cue(HumNpc a,String skill,Cue cue,Vec3 from,Vec3 to,float size){
  cue(a,skill,cue,from,to,size,-1,null);
 }
 static void cue(HumNpc a,String skill,Cue cue,Vec3 from,Vec3 to,float size,int step,UUID subject){
  if(!(a.level() instanceof ServerLevel level))return;
  long started=skill.equals(a.technique())?a.techniqueStarted():level.getGameTime();
  cue(level,a.getUUID(),skill,started,cue,from,to,size,step,subject,a.visualTier(skill));
 }
 static void cue(ServerLevel level,UUID actor,String skill,long started,Cue cue,Vec3 from,Vec3 to,float size,
                 int step,UUID subject,int tier){
  if(tier<0){
   var spec=Skills.get(skill);
   tier=level.getEntity(actor) instanceof HumNpc npc?npc.visualTier(skill):
           spec==null?0:RosterBalance.raw(spec.actor(),"").tier().rank;
  }
  var payload=new SkillCue(actor,skill,started,level.getGameTime(),cue,from,to,size,step,subject,tier);
  double view=Math.max(level.getServer().getPlayerList().getViewDistance()*16.0, 144.0 + Math.min(128.0, size * 2.0));
  Vec3 delta=to.subtract(from);
  for(var p:level.players()){
   double t=delta.lengthSqr()==0?0:Math.clamp(p.position().subtract(from).dot(delta)/delta.lengthSqr(),0,1);
   if(p.position().distanceToSqr(from.add(delta.scale(t)))<=view*view)PacketDistributor.sendToPlayer(p,payload);
  }
  WorldPresenceManager.onSkillCue(level, actor, skill, started, cue, from, to, size, tier);
 }
 public static void broadcastApex(ServerLevel level, ApexState state) {
  for(var p:level.players()){
   if(state.kind().isEmpty()||p.position().distanceToSqr(state.primary)<=220*220
           ||p.position().distanceToSqr(state.secondary)<=220*220){
    PacketDistributor.sendToPlayer(p,state);
   }
  }
 }
 public static void broadcastWorldPresence(ServerLevel level, WorldPresenceState state){
  for(var p:level.players()){
   PacketDistributor.sendToPlayer(p,state);
  }
 }
 public static void broadcastArrival(ServerLevel level, PresenceArrival arrival, float visualRadius){
  double maxSq=Math.max(96.0,visualRadius)*Math.max(96.0,visualRadius);
  for(var p:level.players()){
   if(p.position().distanceToSqr(arrival.pos)<=maxSq)PacketDistributor.sendToPlayer(p,arrival);
  }
 }
 public static void broadcastScar(ServerLevel level, AftermathScar scar){
  double maxSq=160.0*160.0;
  for(var p:level.players()){
   if(p.position().distanceToSqr(scar.center)<=maxSq)PacketDistributor.sendToPlayer(p,scar);
  }
 }
 static void privateCue(HumNpc actor,ServerPlayer player,String skill,Cue cue,Vec3 at){
  if(player.level()!=actor.level())return;
  PacketDistributor.sendToPlayer(player,new SkillCue(actor.getUUID(),skill,actor.techniqueStarted(),
          actor.level().getGameTime(),cue,at,at,1,-1,player.getUUID(),actor.visualTier(skill)));
 }
 public static void register(RegisterPayloadHandlersEvent e){
  var r=e.registrar("13");
  r.playToClient(Open.TYPE,Open.CODEC,(p,c)->c.enqueueWork(()->openClient.accept(p.entity)));
  r.playToClient(SkillCue.TYPE,SkillCue.CODEC,(p,c)->c.enqueueWork(()->cueClient.accept(p)));
  r.playToClient(PhaseState.TYPE,PhaseState.CODEC,(p,c)->c.enqueueWork(()->phaseClient.accept(p)));
  r.playToClient(DomainState.TYPE,DomainState.CODEC,(p,c)->c.enqueueWork(()->domainClient.accept(p)));
  r.playToClient(ApexState.TYPE,ApexState.CODEC,(p,c)->c.enqueueWork(()->apexClient.accept(p)));
  r.playToClient(WorldPresenceState.TYPE,WorldPresenceState.CODEC,(p,c)->c.enqueueWork(()->worldPresenceClient.accept(p)));
  r.playToClient(PresenceArrival.TYPE,PresenceArrival.CODEC,(p,c)->c.enqueueWork(()->presenceArrivalClient.accept(p)));
  r.playToClient(AftermathScar.TYPE,AftermathScar.CODEC,(p,c)->c.enqueueWork(()->aftermathScarClient.accept(p)));
  r.playToServer(Action.TYPE,Action.CODEC,(p,c)->c.enqueueWork(()->{
   if(c.player() instanceof net.minecraft.server.level.ServerPlayer sp&&sp.level().getEntity(p.entity) instanceof HumNpc a)
    a.request(sp,p.action);
  }));
 }
}
