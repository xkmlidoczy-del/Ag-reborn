package cn.academy.biohum;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.minecraft.commands.*;
import net.minecraft.commands.arguments.EntityArgument;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.network.chat.Component;
public final class BioCommands {
 public static void register(RegisterCommandsEvent e){
  var root=Commands.literal("biohum");
  root.then(Commands.literal("spawn").requires(s->s.hasPermission(2)).then(Commands.argument("character",StringArgumentType.word())
   .suggests((c,b)->SharedSuggestionProvider.suggest(Profiles.ALL.keySet(),b))
   .executes(c->spawn(c.getSource(),StringArgumentType.getString(c,"character"),null))
   .then(Commands.argument("phase",StringArgumentType.word())
    .suggests((c,b)->SharedSuggestionProvider.suggest(Skills.phases(StringArgumentType.getString(c,"character")).stream().map(Skills.Phase::id),b))
    .executes(c->spawn(c.getSource(),StringArgumentType.getString(c,"character"),StringArgumentType.getString(c,"phase"))))));
  root.then(Commands.literal("gallery").requires(s->s.hasPermission(2)).executes(c->gallery(c.getSource(),0))
   .then(Commands.argument("batch",IntegerArgumentType.integer(1,(Profiles.ALL.size()+11)/12))
    .executes(c->gallery(c.getSource(),IntegerArgumentType.getInteger(c,"batch")))));
  root.then(Commands.literal("order").requires(s->s.hasPermission(2)).then(Commands.argument("npcs",EntityArgument.entities()).then(Commands.argument("action",StringArgumentType.word()).suggests((c,b)->SharedSuggestionProvider.suggest(java.util.List.of("talk","follow","stay","defend","release","character","skill0","skill1","skill2"),b)).executes(c->{var p=c.getSource().getPlayerOrException();int n=0;for(var en:EntityArgument.getEntities(c,"npcs"))if(en instanceof HumNpc a&&a.request(p,StringArgumentType.getString(c,"action")))n++;return n;}))));
  root.then(Commands.literal("cast").requires(s->s.hasPermission(2)).then(Commands.argument("npc",EntityArgument.entity())
   .then(Commands.argument("skill",StringArgumentType.word())
    .suggests((c,b)->SharedSuggestionProvider.suggest(Skills.all().stream().map(Skills.Skill::id),b))
    .executes(c->EntityArgument.getEntity(c,"npc") instanceof HumNpc npc
     &&npc.request(c.getSource().getPlayerOrException(),"cast/"+StringArgumentType.getString(c,"skill"))?1:0))));
  root.then(Commands.literal("windowless")
   .then(Commands.literal("build").requires(s->s.hasPermission(2)).executes(c->WindowlessBuilding.commandBuild(c.getSource(),c.getSource().getPlayerOrException(),false)))
   .then(Commands.literal("relocate").requires(s->s.hasPermission(2)).executes(c->WindowlessBuilding.commandBuild(c.getSource(),c.getSource().getPlayerOrException(),true)))
   .then(Commands.literal("release").requires(s->s.hasPermission(2)).executes(c->WindowlessBuilding.release(c.getSource(),c.getSource().getPlayerOrException())))
   .then(Commands.literal("enter").executes(c->WindowlessBuilding.transfer(c.getSource(),c.getSource().getPlayerOrException(),true)))
   .then(Commands.literal("console").executes(c->WindowlessBuilding.openConsole(c.getSource().getPlayerOrException())))
   .then(Commands.literal("exit").executes(c->WindowlessBuilding.transfer(c.getSource(),c.getSource().getPlayerOrException(),false))));
  root.then(Commands.literal("worldeffects").requires(s->s.hasPermission(2))
   .executes(c->{boolean temporary=WorldEffects.temporary(c.getSource().getLevel());
    c.getSource().sendSuccess(()->Component.literal(temporary?"环境效果 · 临时":"环境效果 · 永久"),false);return 1;})
   .then(Commands.literal("permanent").executes(c->setEnvironment(c.getSource(),false)))
   .then(Commands.literal("temporary").executes(c->setEnvironment(c.getSource(),true))));
  root.then(Commands.literal("othinus").requires(s->s.hasPermission(2))
   .then(Commands.literal("status").executes(c->{
    var state=OthinusRewrite.get(c.getSource().getServer().overworld());
    c.getSource().sendSuccess(()->Component.literal(state.phase()==null?"当前没有世界改写。":
     state.phase().title+" · "+(state.sceneReady()?"已成形":"正在改写")+" · "+
      state.settledChunks()+" 区块 · "+state.changedBlocks()+" 方块"),false);
    return 1;
   }))
   .then(Commands.literal("restore").executes(c->OthinusRewrite.release(c.getSource().getServer().overworld()))));
  root.then(Commands.literal("domain").requires(s->s.hasPermission(2))
   .then(Commands.literal("othinus").executes(c->startOthinusDomain(c.getSource())))
   .then(Commands.literal("priest").executes(c->startPriestDomain(c.getSource())))
   .then(Commands.literal("restore").executes(c->EncounterDomainManager.get(c.getSource().getLevel()).dispelAll(c.getSource().getLevel())))
   .then(Commands.literal("glow")
    .then(Commands.literal("on").executes(c->{EncounterDomainManager.get(c.getSource().getLevel()).setGlowEnabled(c.getSource().getLevel(),true);c.getSource().sendSuccess(()->Component.literal("领域辉光与辅助特效：开"),false);return 1;}))
    .then(Commands.literal("off").executes(c->{EncounterDomainManager.get(c.getSource().getLevel()).setGlowEnabled(c.getSource().getLevel(),false);c.getSource().sendSuccess(()->Component.literal("领域辉光与辅助特效：关（灰模地形模式）"),false);return 1;})))
   .then(Commands.literal("status").executes(c->{
    var m=EncounterDomainManager.get(c.getSource().getLevel());
    c.getSource().sendSuccess(()->Component.literal("活跃遭遇领域 "+m.activeCount()+" · 已租赁方块 "+m.leasedBlockCount()+" · 辉光 "+(m.isGlowEnabled()?"开":"关")),false);
    return 1;
   }))
   .then(Commands.literal("street").executes(c->buildTestStreet(c.getSource()))));
  root.then(Commands.literal("return").requires(s->s.hasPermission(2)).then(Commands.argument("target",EntityArgument.entity()).executes(c->
   EntityArgument.getEntity(c,"target") instanceof net.minecraft.world.entity.LivingEntity target
    &&CombatSkills.returnFromExile(target)?1:0)));
  root.then(Commands.literal("target").requires(s->s.hasPermission(2)).then(Commands.argument("npc",EntityArgument.entity()).then(Commands.argument("enemy",EntityArgument.entity()).executes(c->{var a=EntityArgument.getEntity(c,"npc");var t=EntityArgument.getEntity(c,"enemy");if(a instanceof HumNpc n&&t instanceof net.minecraft.world.entity.LivingEntity l&&n.validTarget(l)){n.setTarget(l);return 1;}return 0;}))));
  root.then(Commands.literal("status").requires(s->s.hasPermission(2)).then(Commands.argument("npc",EntityArgument.entity()).executes(c->{if(EntityArgument.getEntity(c,"npc") instanceof HumNpc a){c.getSource().sendSuccess(()->Component.literal(a.profile().name()+" / "+a.phaseId()+" / HP "+a.getHealth()+" / mode "+a.mode()+" / cast "+a.casting()),false);return 1;}return 0;})));
  e.getDispatcher().register(root);
 }
 private static int startOthinusDomain(CommandSourceStack source){
  var level=source.getLevel();
  var pos=net.minecraft.core.BlockPos.containing(source.getPosition());
  var look=net.minecraft.world.phys.Vec3.directionFromRotation(0,source.getRotation().y);
  var anchor=findLampAnchor(level,pos);
  var caster=source.getEntity()!=null?source.getEntity().getUUID():java.util.UUID.randomUUID();
  var issuer=source.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp?sp.getUUID():null;
  EncounterDomainManager.get(level).startOthinusDomain(level,caster,issuer,pos,anchor,look);
  source.sendSuccess(()->Component.literal("已启动欧提努斯局部位相遭遇领域（半径24格，锚点 "+anchor.toShortString()+"）"),false);
  return 1;
 }
 private static int startPriestDomain(CommandSourceStack source){
  var level=source.getLevel();
  var pos=net.minecraft.core.BlockPos.containing(source.getPosition());
  var look=net.minecraft.world.phys.Vec3.directionFromRotation(0,source.getRotation().y);
  var perp=new net.minecraft.world.phys.Vec3(-look.z,0,look.x);
  var caster=source.getEntity()!=null?source.getEntity().getUUID():java.util.UUID.randomUUID();
  var issuer=source.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp?sp.getUUID():null;
  EncounterDomainManager.get(level).startPriestRidge(level,caster,issuer,pos,perp);
  source.sendSuccess(()->Component.literal("已启动僧正共享高度场断层山体领域（主峰/分岔侧脊/鞍部/断崖）"),false);
  return 1;
 }
 private static net.minecraft.core.BlockPos findLampAnchor(net.minecraft.server.level.ServerLevel level,net.minecraft.core.BlockPos center){
  net.minecraft.core.BlockPos best=null;double bestDist=1e9;
  for(int dx=-10;dx<=10;dx++)for(int dz=-10;dz<=10;dz++){
   var base=center.offset(dx,0,dz);
   for(int dy=2;dy<=6;dy++){
    var st=level.getBlockState(base.above(dy));
    if(st.is(net.minecraft.world.level.block.Blocks.SEA_LANTERN)||st.is(net.minecraft.world.level.block.Blocks.LANTERN)||st.is(net.minecraft.world.level.block.Blocks.GLOWSTONE)){
     double d=dx*dx+dz*dz;if(d<bestDist){bestDist=d;best=base;}
    }
   }
  }
  return best!=null?best:center.offset(-3,0,-2);
 }
 private static int buildTestStreet(CommandSourceStack source){
  var level=source.getLevel();
  var o=net.minecraft.core.BlockPos.containing(source.getPosition());
  var asphalt=net.minecraft.world.level.block.Blocks.GRAY_CONCRETE.defaultBlockState();
  var stripe=net.minecraft.world.level.block.Blocks.WHITE_CONCRETE.defaultBlockState();
  var sidewalk=net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState();
  var curb=net.minecraft.world.level.block.Blocks.POLISHED_ANDESITE.defaultBlockState();
  var wall=net.minecraft.world.level.block.Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState();
  var trim=net.minecraft.world.level.block.Blocks.GRAY_TERRACOTTA.defaultBlockState();
  var glass=net.minecraft.world.level.block.Blocks.LIGHT_BLUE_STAINED_GLASS.defaultBlockState();
  var air=net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
  // Clear volume & lay asphalt street + sidewalks + crosswalk
  for(int x=-22;x<=22;x++)for(int z=-16;z<=24;z++){
   for(int y=0;y<=16;y++)level.setBlock(o.offset(x,y,z),air,3);
   for(int y=-3;y<=-1;y++)level.setBlock(o.offset(x,y,z),net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(),3);
   boolean side=(Math.abs(x)>=10)||(z>=10);
   boolean isCurb=(Math.abs(x)==10&&z<10)||(z==10&&Math.abs(x)<=10);
   boolean zebra=(z>=2&&z<=6&&Math.abs(x)<=8&&(Math.floorMod(x,3)==0||Math.floorMod(x,3)==1));
   var top=zebra?stripe:(isCurb?curb:(side?sidewalk:asphalt));
   level.setBlock(o.offset(x,-1,z),top,3);
  }
  // Corner Streetlamp (Anchor at o + (-10, 0, 1))
  var lamp=o.offset(-10,0,1);
  level.setBlock(lamp,curb,3);
  for(int y=1;y<=5;y++)level.setBlock(lamp.above(y),net.minecraft.world.level.block.Blocks.IRON_BARS.defaultBlockState(),3);
  level.setBlock(lamp.offset(1,5,0),net.minecraft.world.level.block.Blocks.IRON_BARS.defaultBlockState(),3);
  level.setBlock(lamp.offset(1,4,0),net.minecraft.world.level.block.Blocks.SEA_LANTERN.defaultBlockState(),3);
  // Opposite Streetlamp at o + (10, 0, 1)
  var lamp2=o.offset(10,0,1);
  level.setBlock(lamp2,curb,3);
  for(int y=1;y<=5;y++)level.setBlock(lamp2.above(y),net.minecraft.world.level.block.Blocks.IRON_BARS.defaultBlockState(),3);
  level.setBlock(lamp2.offset(-1,5,0),net.minecraft.world.level.block.Blocks.IRON_BARS.defaultBlockState(),3);
  level.setBlock(lamp2.offset(-1,4,0),net.minecraft.world.level.block.Blocks.SEA_LANTERN.defaultBlockState(),3);
  // Opposite 3-story Windowed Building (z = 12..19, x = -11..11, y = 0..11)
  for(int x=-11;x<=11;x++)for(int z=12;z<=19;z++)for(int y=0;y<=11;y++){
   boolean shell=(x==-11||x==11||z==12||z==19||y==11);
   if(!shell)continue;
   boolean floorBand=(y==0||y==4||y==8||y==11);
   boolean window=(z==12&&!floorBand&&Math.abs(x)<=9&&(Math.floorMod(x+11,4)==1||Math.floorMod(x+11,4)==2));
   level.setBlock(o.offset(x,y,z),window?glass:(floorBand?trim:wall),3);
  }
  // Left corner building (x = -19..-12, z = -10..8, y = 0..9)
  for(int x=-19;x<=-12;x++)for(int z=-10;z<=8;z++)for(int y=0;y<=9;y++){
   boolean shell=(x==-19||x==-12||z==-10||z==8||y==9);
   if(!shell)continue;
   boolean band=(y==0||y==4||y==9);
   boolean win=(x==-12&&!band&&Math.floorMod(z+10,4)==1);
   level.setBlock(o.offset(x,y,z),win?glass:(band?trim:wall),3);
  }
  source.sendSuccess(()->Component.literal("已生成学园都市验收街口样板（斑马线 + 拐角路灯锚点 + 对街窗格建筑）"),false);
  return 1;
 }
 private static int spawn(CommandSourceStack source,String id,String phase){
  var type=BioHum.NPCS.get(id);
  if(type==null||phase!=null&&Skills.phase(id,phase)==null){
   source.sendFailure(Component.literal("未知角色或阶段"));return 0;
  }
  var npc=type.get().create(source.getLevel());
  if(phase!=null)npc.selectPhase(phase);
  var position=source.getPosition();
  npc.moveTo(position.x,position.y,position.z,source.getRotation().y,0);
  return source.getLevel().addFreshEntity(npc)?1:0;
 }
 private static int setEnvironment(CommandSourceStack source,boolean temporary){
  WorldEffects.setTemporary(source.getLevel(),temporary);
  source.sendSuccess(()->Component.literal(temporary?"后续环境变化将自动恢复。":"后续环境变化将永久保留。"),true);
  return 1;
 }
 private static int gallery(CommandSourceStack source,int batch){
  var types=BioHum.NPCS.values().stream();
  if(batch>0)types=types.skip((batch-1)*12L).limit(12);
  var position=source.getPosition();
  int index=0;
  for(var holder:types.toList()){
   var npc=holder.get().create(source.getLevel());
   npc.moveTo(position.x+(index%6)*2.5,position.y,position.z+(index/6)*4,180,0);
   npc.setMode(2,null);
   npc.setNoAi(true);
   npc.setCustomName(Component.literal(npc.profile().name()));
   npc.setCustomNameVisible(true);
   source.getLevel().addFreshEntity(npc);
   index++;
  }
  return index;
 }
}
