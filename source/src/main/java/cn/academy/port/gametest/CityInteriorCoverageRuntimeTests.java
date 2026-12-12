package cn.academy.port.gametest;

import cn.academy.port.city.*;
import java.util.*;
import java.nio.file.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.*;

/** Enumerates the actual city's generated lots, not just the authored tower library. */
@GameTestHolder("academy_city_interiors")
@PrefixGameTestTemplate(false)
public final class CityInteriorCoverageRuntimeTests {
    private static final String T="interior_empty";
    private static final long SEED=20261103L;
    @GameTest(template=T,batch="interior_coverage",timeoutTicks=200)public static void city_row_north(GameTestHelper h){row(h,0);}
    @GameTest(template=T,batch="interior_coverage",timeoutTicks=200)public static void city_row_north_centre(GameTestHelper h){row(h,1);}
    @GameTest(template=T,batch="interior_coverage",timeoutTicks=200)public static void city_row_centre(GameTestHelper h){row(h,2);}
    @GameTest(template=T,batch="interior_coverage",timeoutTicks=200)public static void city_row_south_centre(GameTestHelper h){row(h,3);}
    @GameTest(template=T,batch="interior_coverage",timeoutTicks=200)public static void city_row_south(GameTestHelper h){row(h,4);}
    private static void row(GameTestHelper h,int row){
        var planner=new CityInteriors.Planner(SEED);planner.policy(CityInteriorVersions.Policy.fresh());
        var seen=new HashSet<String>();var records=new ArrayList<Map<String,Object>>();
        for(int cell=0;cell<5;cell++)for(int bz=0;bz<12;bz++)for(int bx=0;bx<12;bx++){
            int x=-2000+cell*800+36+bx*64,z=-2000+row*800+36+bz*64;
            var group=planner.at(x,z);if(group==null||!seen.add(group.id()))continue;
            verify(h,group);records.add(record(group));
        }
        write("city-interior-coverage-row-"+row+".json",records);
        System.out.println("CITY_INTERIOR_ROW row="+row+" actualBuildings="+records.size()+" floors="+records.stream().mapToInt(r->(int)r.get("floors")).sum());h.succeed();
    }
    private static Map<String,Object> record(CityInteriors.Group g){
        var out=new LinkedHashMap<String,Object>();out.put("id",g.id());out.put("version",1);out.put("bounds",g.reservation());out.put("parts",g.parts().size());out.put("floors",g.surfaces().size());out.put("rooms",g.parts().stream().mapToInt(p->p.rooms.size()).sum());out.put("lifts",g.parts().stream().filter(p->p.lift!=null).count());out.put("themes",g.parts().stream().map(p->p.theme).distinct().toList());out.put("structuralOverlayValidated",true);return out;
    }
    @GameTest(template=T,batch="interior_coverage",timeoutTicks=200)public static void curved_exhibition_observatory_and_hangar_public_routes(GameTestHelper h){
        var biome=h.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME).getOrThrow(Biomes.PLAINS);var generator=new CityGreyboxGenerator(new FixedBiomeSource(biome),SEED);generator.interiorPolicy(CityInteriorVersions.Policy.fresh());var height=LevelHeightAccessor.create(-64,1024);var random=h.getLevel().getChunkSource().randomState();
        int[][] paths={{-225,-1024,1,-225,-1005,-224,-1013},{-1755,-825,93,-1753,-819,-1754,-825},{1410,-1750,0,1479,-1755,1395,-1768}};
        for(int[] a:paths){var group=generator.interiorAt(a[0],a[1]);h.assertTrue(group!=null&&group.parts().isEmpty()&&group.surfaces().size()==1,"explicit public surface preserves special landmark volume");var cache=new HashMap<Long,net.minecraft.world.level.NoiseColumn>();CityInteriorRuntimeTests.BlocksAt source=(x,y,z)->cache.computeIfAbsent(ChunkPos.asLong(x,z),key->generator.getBaseColumn(x,z,height,random)).getBlock(y);var start=new BlockPos(a[3],a[2],a[4]);var end=new BlockPos(a[5],a[2],a[6]);
            h.assertTrue(CityInteriorRuntimeTests.roomPath(h,source,start,end,new CityInteriorPlan.Rect(group.reservation().x0()-1,group.reservation().z0()-1,group.reservation().x1()+1,group.reservation().z1()+1)),group.id()+" public entrance reaches work/reading area with three-block clearance");
        }h.succeed();
    }
    private static void write(String file,Object data){try{Files.writeString(Path.of(file),new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(data)+"\n");}catch(java.io.IOException e){throw new IllegalStateException(e);}}
    private static void verify(GameTestHelper h,CityInteriors.Group g){
        CityInteriorRuntimeTests.BlocksAt source=(x,y,z)->{var s=g.block(x,y,z);return s==null?Blocks.AIR.defaultBlockState():s;};
        for(var p:g.parts()){
            h.assertTrue(!p.rooms.isEmpty(),p.id+" has rooms");if(p.floors.size()==1)continue;
            for(int f=0;f<p.floors.size();f++){
                int y=p.floors.get(f).y();var lobby=new BlockPos(p.corridorX,y,p.coreZ-1);
                h.assertTrue(CityInteriorRuntimeTests.stand(h,source,lobby.getX(),y,lobby.getZ()),p.id+" three-clear lobby F"+(f+1));
                for(var room:p.rooms)if(room.floor()==f){int rx=room.rect().x0()==p.corridorX+2?room.rect().x0()+1:room.rect().x1()-1;var goal=new BlockPos(rx,y,(room.rect().z0()+room.rect().z1())/2);
                    h.assertTrue(CityInteriorRuntimeTests.roomPath(h,source,lobby,goal,p.floors.get(f).rect()),p.id+" reachable "+room.use()+" F"+(f+1));CityInteriorRuntimeTests.roomPurpose(h,source,p,room);}
                if(f+1<p.floors.size())h.assertTrue(CityInteriorRuntimeTests.path(h,source,new BlockPos(p.coreX,y,p.coreZ-1),new BlockPos(p.coreX+3,p.floors.get(f+1).y(),p.coreZ-1),p),p.id+" staircase F"+(f+1));
            }
            var f=p.floors.getFirst();var r=f.rect();var entry=new BlockPos((r.x0()+r.x1())/2,f.y(),p.entrance==Direction.NORTH?r.z0()+2:r.z1()-2);
            h.assertTrue(CityInteriorRuntimeTests.roomPath(h,source,entry,new BlockPos(p.corridorX,f.y(),p.coreZ-1),r),p.id+" entrance");
            h.assertTrue(p.floors.size()<4||p.lift!=null,p.id+" lift coverage");
        }
    }
    @GameTest(template=T,batch="interior_coverage",timeoutTicks=200)public static void eight_public_families_and_service_devices(GameTestHelper h){
        var biome=h.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME).getOrThrow(Biomes.PLAINS);
        var generator=new CityGreyboxGenerator(new FixedBiomeSource(biome),SEED);generator.interiorPolicy(CityInteriorVersions.Policy.fresh());
        var groups=new LinkedHashMap<String,CityInteriors.Group>();
        for(int[] pos:new int[][]{{-160,-105},{-225,-105},{-225,-35},{-237,-53},{-76,433},{1620,-1835},{1564,-1840},{1670,-1840},{0,760},{-1755,-825},{1410,-1750},{-88,574},{-46,574}}){var g=generator.interiorAt(pos[0],pos[1]);h.assertTrue(g!=null,"public interior at "+Arrays.toString(pos));groups.put(g.id(),g);}
        for(var group:groups.values())verify(h,group);
        var bounds=LevelHeightAccessor.create(-64,1024);var random=h.getLevel().getChunkSource().randomState();
        for(var group:groups.values())for(var p:group.parts())if(p.lift!=null){
            var lift=p.lift;var columns=new HashMap<Long,net.minecraft.world.level.NoiseColumn>();
            for(int x=lift.x();x<=lift.x()+3;x++)for(int z=lift.z();z<=lift.z()+3;z++){
                var column=generator.getBaseColumn(x,z,bounds,random);boolean edge=x==lift.x()||x==lift.x()+3||z==lift.z()||z==lift.z()+3;
                for(int y=lift.floors()[0];y<=lift.floors()[lift.floors().length-1]+2;y++){
                    var state=column.getBlock(y);h.assertTrue(edge?!state.isAir():state.getCollisionShape(h.getLevel(),new BlockPos(x,y,z)).isEmpty(),p.id+" actual generator shaft "+x+","+y+","+z);
                }
            }
        }
        for(var site:CityInteriors.services()){var column=generator.getBaseColumn(site.home().getX(),site.home().getZ(),bounds,random);h.assertTrue(column.getBlock(site.home().getY()-1).is(Blocks.CYAN_GLAZED_TERRACOTTA),"existing service marker retained "+site.role()+site.home());for(int dy=0;dy<2;dy++)h.assertTrue(column.getBlock(site.home().getY()+dy).getCollisionShape(h.getLevel(),site.home()).isEmpty(),"existing clerk stand remains clear "+site.role()+site.home());}
        var node=generator.getBaseColumn(-225,-105,bounds,random);h.assertFalse(node.getBlock(7).getCollisionShape(h.getLevel(),BlockPos.ZERO).isEmpty(),"real wireless node has solid support");
        h.assertTrue(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(node.getBlock(8).getBlock()).getPath().contains("wireless"),"real wireless device retained");
        for(int[] book:new int[][]{{-216,0,-43},{-214,0,-44},{-222,0,-30},{-221,0,-95},{-80,0,430}}){var state=generator.getBaseColumn(book[0],book[2],bounds,random).getBlock(book[1]);h.assertTrue(state.is(Blocks.LECTERN)&&state.getValue(LecternBlock.HAS_BOOK),"existing reference reading service retained "+Arrays.toString(book));}
        var clinic=generator.interiorAt(-237,-53);int beds=0;
        for(int x=clinic.reservation().x0();x<=clinic.reservation().x1();x++)for(int z=clinic.reservation().z0();z<=clinic.reservation().z1();z++)if(generator.getBaseColumn(x,z,bounds,random).getBlock(0).getBlock()instanceof BedBlock)beds++;
        h.assertTrue(beds>=2,"public clinic has a real bed");
        write("city-interior-public-coverage.json",groups.values().stream().map(CityInteriorCoverageRuntimeTests::record).toList());h.succeed();
    }
    @GameTest(template=T,batch="interior_policy",timeoutTicks=100)public static void immutable_policy_generation_order_and_legacy_columns(GameTestHelper h){
        var biome=h.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME).getOrThrow(Biomes.PLAINS);
        var a=new CityGreyboxGenerator(new FixedBiomeSource(biome),SEED);var b=new CityGreyboxGenerator(new FixedBiomeSource(biome),SEED);
        a.interiorPolicy(CityInteriorVersions.Policy.fresh());b.interiorPolicy(CityInteriorVersions.Policy.fresh());
        var points=new ArrayList<int[]>();for(int x=-180;x<=-145;x+=5)for(int z=-116;z<=-96;z+=5)points.add(new int[]{x,z});var bounds=LevelHeightAccessor.create(-64,1024);var rand=h.getLevel().getChunkSource().randomState();var hashes=new HashMap<String,List<BlockState>>();
        for(var p:points){var c=a.getBaseColumn(p[0],p[1],bounds,rand);var column=new ArrayList<BlockState>();for(int y=-1;y<=24;y++)column.add(c.getBlock(y));hashes.put(Arrays.toString(p),column);}
        Collections.reverse(points);for(var p:points){var c=b.getBaseColumn(p[0],p[1],bounds,rand);for(int y=-1;y<=24;y++)h.assertTrue(c.getBlock(y).equals(hashes.get(Arrays.toString(p)).get(y+1)),"reverse generation order is stable");}
        a.interiorPolicy(new CityInteriorVersions.Policy(Set.of(ChunkPos.asLong(-12,-8)),true));var r5=new CityGreyboxGenerator(new FixedBiomeSource(biome),SEED);
        for(var p:points){var c=a.getBaseColumn(p[0],p[1],bounds,rand);var d=r5.getBaseColumn(p[0],p[1],bounds,rand);for(int y=-1;y<=32;y++)h.assertTrue(c.getBlock(y).equals(d.getBlock(y)),"whole school retains exact R5 generation after one old chunk");}
        h.succeed();
    }
    @GameTest(template=T,batch="interior_coverage",timeoutTicks=200)public static void special_buildings_loot_tables_and_lowrise_clearance(GameTestHelper h){
        var biome=h.getLevel().registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME).getOrThrow(Biomes.PLAINS);
        var generator=new CityGreyboxGenerator(new FixedBiomeSource(biome),SEED);
        generator.interiorPolicy(CityInteriorVersions.Policy.fresh());
        var bounds=LevelHeightAccessor.create(-64,1024);var rand=h.getLevel().getChunkSource().randomState();

        // 1. All 6 special building types spawn across D1-D20 with live blocks, walkable stairs/slabs, and furniture
        var seenTypes=EnumSet.noneOf(CitySpecialBuildings.Type.class);
        boolean foundHydroponic=false, foundCooker=false, foundSafe=false;
        var verifiedTypes=EnumSet.noneOf(CitySpecialBuildings.Type.class);
        for(int row=0;row<5;row++)for(int col=0;col<5;col++){
            int left=-CityPlan.HALF+col*CityPlan.CELL,north=-CityPlan.HALF+row*CityPlan.CELL;
            int d=CityPlan.district(left+400,north+400);
            if(d<1||d>20)continue;
            for(int bx=0;bx<12;bx++)for(int bz=0;bz<12;bz++){
                int x=left+24+bx*64+24,z=north+24+bz*64+24;
                var sp=CitySpecialBuildings.at(SEED,x,z);
                if(sp==null)continue;
                seenTypes.add(sp.type());
                if(!verifiedTypes.contains(sp.type())){
                    verifiedTypes.add(sp.type());
                    switch(sp.type()){
                        case HYDROPONIC_TOWER -> {
                            assertStairwell(h,generator,bounds,rand,sp.ox()+12,sp.oz()+14,15,"HYDROPONIC_TOWER");
                            h.assertTrue(generator.getBaseColumn(sp.ox()+2,sp.oz()+2,bounds,rand).getBlock(0).is(CityInteriorContent.block("bollard_light")),"HYDROPONIC_TOWER courtyard corner bollard_light");
                        }
                        case CULINARY_CORNER -> {
                            assertStairwell(h,generator,bounds,rand,sp.ox()+11,sp.oz()+16,15,"CULINARY_CORNER");
                            h.assertFalse(generator.getBaseColumn(sp.ox()+24,sp.oz()+8,bounds,rand).getBlock(9).isAir(),"CULINARY_CORNER F3 overhang has floor slab");
                            h.assertFalse(generator.getBaseColumn(sp.ox()+20,sp.oz()+12,bounds,rand).getBlock(6).isAir(),"CULINARY_CORNER F2 setback wall encloses interior");
                            h.assertTrue(generator.getBaseColumn(sp.ox()+20,sp.oz()+12,bounds,rand).getBlock(11).isAir(),"CULINARY_CORNER F3 opens above F2 setback");
                        }
                        case TWIN_LAB_TOWER -> {
                            assertStairwell(h,generator,bounds,rand,sp.ox()+11,sp.oz()+14,25,"TWIN_LAB_WEST");
                            assertStairwell(h,generator,bounds,rand,sp.ox()+33,sp.oz()+14,25,"TWIN_LAB_EAST");
                            for(int bridgeY:new int[]{9,19}){
                                var colBridge=generator.getBaseColumn(sp.ox()+23,sp.oz()+23,bounds,rand);
                                h.assertFalse(colBridge.getBlock(bridgeY).isAir(),"TWIN_LAB_TOWER skybridge floor flush at y="+bridgeY);
                                h.assertTrue(colBridge.getBlock(bridgeY+1).isAir()&&colBridge.getBlock(bridgeY+2).isAir(),"TWIN_LAB_TOWER skybridge headroom clear at y="+bridgeY);
                            }
                        }
                        case ATRIUM_ACADEMY -> {
                            assertStairwell(h,generator,bounds,rand,sp.ox()+11,sp.oz()+14,15,"ATRIUM_ACADEMY");
                            h.assertFalse(generator.getBaseColumn(sp.ox()+24,sp.oz()+9,bounds,rand).getBlock(4).isAir(),"ATRIUM_ACADEMY F2 north bridge has floor slab");
                            h.assertTrue(generator.getBaseColumn(sp.ox()+17,sp.oz()+9,bounds,rand).getBlock(6).isAir(),"ATRIUM_ACADEMY F2 west wing opens to north bridge");
                            h.assertTrue(generator.getBaseColumn(sp.ox()+5,sp.oz()+32,bounds,rand).getBlock(2).is(CityInteriorContent.block("wall_sconce")),"ATRIUM_ACADEMY lecture hall wall_sconce");
                            var lanternCol=generator.getBaseColumn(sp.ox()+12,sp.oz()+35,bounds,rand);
                            h.assertFalse(lanternCol.getBlock(14).isAir(),"ATRIUM_ACADEMY roof floor beneath lantern");
                            h.assertTrue(lanternCol.getBlock(15).is(Blocks.LANTERN)&&lanternCol.getBlock(16).isAir(),"ATRIUM_ACADEMY rooftop lantern grounded at y=15");
                        }
                        case MECH_HANGAR -> {
                            assertStairwell(h,generator,bounds,rand,sp.ox()+6,sp.oz()+14,5,"MECH_HANGAR");
                            h.assertTrue(generator.getBaseColumn(sp.ox()+20,sp.oz()+20,bounds,rand).getBlock(11).isAir(),"MECH_HANGAR no floating ceiling lamp at y=11");
                            h.assertTrue(generator.getBaseColumn(sp.ox()+8,sp.oz()+10,bounds,rand).getBlock(4).is(CityInteriorContent.block("interior_lamp")),"MECH_HANGAR recessed mezzanine lamp");
                            h.assertTrue(generator.getBaseColumn(sp.ox()+5,sp.oz()+14,bounds,rand).getBlock(2).is(CityInteriorContent.block("wall_sconce")),"MECH_HANGAR ground bay wall_sconce");
                        }
                        case DARK_ABANDONED_LAB -> assertStairwell(h,generator,bounds,rand,sp.ox()+11,sp.oz()+14,10,"DARK_ABANDONED_LAB");
                    }
                }
                if(sp.type()==CitySpecialBuildings.Type.HYDROPONIC_TOWER&&!foundHydroponic){
                    for(int dx=-6;dx<=6;dx++)for(int dz=0;dz<=14;dz++){
                        if(generator.getBaseColumn(sp.ox()+24+dx,sp.oz()+20+dz,bounds,rand).getBlock(0).is(cn.academy.port.agri.AgriContent.HYDROPONIC_PLANTER.get()))foundHydroponic=true;
                    }
                }
                if(sp.type()==CitySpecialBuildings.Type.CULINARY_CORNER&&!foundCooker){
                    for(int ax=14;ax<=35;ax++)if(generator.getBaseColumn(sp.ox()+ax,sp.oz()+37,bounds,rand).getBlock(0).is(cn.academy.port.agri.AgriContent.INDUCTION_COOKER.get()))foundCooker=true;
                }
                if(sp.type()==CitySpecialBuildings.Type.DARK_ABANDONED_LAB&&!foundSafe){
                    if(generator.getBaseColumn(sp.ox()+36,sp.oz()+36,bounds,rand).getBlock(10).is(CityInteriorContent.block("security_safe")))foundSafe=true;
                }
            }
        }
        h.assertTrue(seenTypes.size()==CitySpecialBuildings.Type.values().length,"all 6 special building types must spawn: "+seenTypes);
        h.assertTrue(foundHydroponic,"HYDROPONIC_TOWER contains live Hydroponic Planters");
        h.assertTrue(foundCooker,"CULINARY_CORNER contains live Induction Cooker");
        h.assertTrue(foundSafe,"DARK_ABANDONED_LAB contains F3 security_safe");

        // 1b. Facade doorway inner glazing clearance, template lotHash uniformity & VendingMachine multi-slot coin buy
        var bareGen=new CityGreyboxGenerator(new FixedBiomeSource(biome),SEED);
        var planner=new CityInteriors.Planner(SEED);planner.policy(CityInteriorVersions.Policy.fresh());
        boolean checkedFacadeDoor=false, checkedTemplateHash=false;
        var whitePanel=CityBlocks.block("white_panel_wall");
        var brushedSteel=CityBlocks.block("brushed_steel");
        for(int row=0;row<5&&(!checkedFacadeDoor||!checkedTemplateHash);row++)for(int col=0;col<5&&(!checkedFacadeDoor||!checkedTemplateHash);col++){
            int left=-CityPlan.HALF+col*CityPlan.CELL,north=-CityPlan.HALF+row*CityPlan.CELL;
            for(int bx=0;bx<12&&(!checkedFacadeDoor||!checkedTemplateHash);bx++)for(int bz=0;bz<12&&(!checkedFacadeDoor||!checkedTemplateHash);bz++){
                int cx=left+24+bx*64+24,cz=north+24+bz*64+24;
                var group=planner.at(cx,cz);
                if(group==null)continue;
                String gid=group.id();
                if(gid.startsWith("procedural:")&&!checkedFacadeDoor){
                    var s=CityPlan.sample(SEED,cx,cz);
                    if(s.kind()==CityPlan.Kind.BUILDING&&s.bw()>0){
                        int doorX=cx-s.a()+s.bw()/2, frontZ=cz-s.b();
                        h.assertTrue(bareGen.getBaseColumn(doorX,frontZ+1,bounds,rand).getBlock(1).isAir(),"facade doorway inner layer (d=1,b=1) must remain clear");
                        checkedFacadeDoor=true;
                    }
                }else if(!checkedTemplateHash&&!gid.startsWith("lowrise:")&&!gid.startsWith("landmark:")&&!gid.startsWith("market:")&&!gid.startsWith("public_")&&!gid.startsWith("grand_complex:")){
                    var s=CityPlan.sample(SEED,cx,cz);
                    if(s.kind()==CityPlan.Kind.BUILDING&&CityPalette.forDistrict(s.district())==CityPalette.Zone.COLD_SCIENCE&&(Long.remainderUnsigned(s.hash()>>>16,4L)%2L)==1L){
                        int ox=group.reservation().x0(), oz=group.reservation().z0();
                        boolean sawBrushed=false;
                        for(int ax=4;ax<=43;ax+=3)for(int az=6;az<=41;az+=3){
                            var colTmp=bareGen.getBaseColumn(ox+ax,oz+az,bounds,rand);
                            for(int y=2;y<=14;y+=4){
                                var st=colTmp.getBlock(y);
                                h.assertFalse(st.is(whitePanel),"COLD_SCIENCE odd-variant template must use uniform lotHash (no white_panel_wall seam) at "+gid+" ("+ax+","+az+","+y+")");
                                if(st.is(brushedSteel))sawBrushed=true;
                            }
                        }
                        if(sawBrushed)checkedTemplateHash=true;
                    }
                }
            }
        }
        h.assertTrue(checkedFacadeDoor,"verified procedural facade doorway clearance");
        h.assertTrue(checkedTemplateHash,"verified template lotHash palette uniformity across margin and center");
        BlockPos vendPos=h.absolutePos(new BlockPos(1,2,2));
        h.getLevel().setBlockAndUpdate(vendPos,CityInteriorContent.state("vending_machine"));
        var buyer=h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        buyer.getInventory().setItem(0,new net.minecraft.world.item.ItemStack(CityGoods.CITY_COIN.get(),1));
        buyer.getInventory().setItem(5,new net.minecraft.world.item.ItemStack(CityGoods.CITY_COIN.get(),1));
        var vendHit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(vendPos),Direction.NORTH,vendPos,false);
        h.getLevel().getBlockState(vendPos).useItemOn(buyer.getInventory().getItem(0),h.getLevel(),buyer,net.minecraft.world.InteractionHand.MAIN_HAND,vendHit);
        h.assertTrue(buyer.getInventory().countItem(CityGoods.CITY_COIN.get())==0,"vending machine consumes split-stack 2 coins cleanly");

        // 2. Low-rise clearance removes floating industrial chimneys & shop canopies
        int checkedLow=0, checkedIndustrial=0;
        for(int row=0;row<5&&checkedLow<40;row++)for(int col=0;col<5&&checkedLow<40;col++){
            int left=-2000+col*800,north=-2000+row*800;
            for(int bx=0;bx<12&&checkedLow<40;bx++)for(int bz=0;bz<12&&checkedLow<40;bz++){
                int ox=left+24+bx*64,oz=north+24+bz*64;
                var group=planner.at(ox+24,oz+24);
                if(group==null||!group.id().startsWith("lowrise:"))continue;
                h.assertTrue(group.clearTop()>=group.top(),"lowrise clearTop covers old exterior top");
                if(group.clearTop()>=23){
                    h.assertTrue(generator.getBaseColumn(ox+35,oz+14,bounds,rand).getBlock(22).isAir(),"old industrial chimney cleared above lowrise");
                    checkedIndustrial++;
                }
                checkedLow++;
            }
        }
        h.assertTrue(checkedLow>0&&checkedIndustrial>0,"verified low-rise and industrial chimney clearance");

        // 3. All 10 city loot tables & nested armor sets resolve and generate items in a live ServerLevel StorageEntity
        var registries=h.getLevel().getServer().reloadableRegistries();
        for(String id:CityLootTables.ALL_IDS){
            var key=net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("academy","chests/city/"+id));
            h.assertTrue(registries.getLootTable(key)!=net.minecraft.world.level.storage.loot.LootTable.EMPTY,"loaded live chest loot table "+id);
        }
        var lootParams=new net.minecraft.world.level.storage.loot.LootParams.Builder(h.getLevel())
                .withParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN,net.minecraft.world.phys.Vec3.ZERO)
                .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.CHEST);
        for(String setId:List.of("black_gold_armor_set","special_police_armor_set")){
            var key=net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("academy","chests/city/sets/"+setId));
            var setTable=registries.getLootTable(key);
            h.assertTrue(setTable!=net.minecraft.world.level.storage.loot.LootTable.EMPTY,"loaded nested armor set "+setId);
            var pieces=setTable.getRandomItems(lootParams,20261103L);
            h.assertTrue(pieces.size()==4&&pieces.stream().noneMatch(net.minecraft.world.item.ItemStack::isEmpty),"armor set "+setId+" yields 4 pieces");
        }
        for(String mythicId:List.of("aca_omnitrix:ascalon","aca_omnitrix:omnitrix","aca_omnitrix:alien_x_watch",
                "aca_infinity:sanctuary_beacon","acamech:atlas_crate","acamech:aether_crate","acamech:seraph_crate",
                "academy:black_gold_chestplate","academy:special_police_chestplate")){
            var item=net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.parse(mythicId));
            h.assertTrue(item!=net.minecraft.world.item.Items.AIR,"resolved mythic item "+mythicId);
        }
        var landmarkTable=registries.getLootTable(CityLootTables.LANDMARK_TREASURE);
        boolean sawOverLevelEnch=false,sawVanillaRare=false;
        for(long s=1L;s<=40L;s++){
            for(var stack:landmarkTable.getRandomItems(lootParams,s)){
                if(stack.is(net.minecraft.world.item.Items.GOLDEN_APPLE)
                        ||stack.is(net.minecraft.world.item.Items.ENCHANTED_GOLDEN_APPLE)
                        ||stack.is(net.minecraft.world.item.Items.TOTEM_OF_UNDYING))sawVanillaRare=true;
                var ench=stack.getOrDefault(net.minecraft.core.component.DataComponents.ENCHANTMENTS,
                        net.minecraft.world.item.enchantment.ItemEnchantments.EMPTY);
                for(var entry:ench.entrySet())if(entry.getIntValue()>=6)sawOverLevelEnch=true;
            }
        }
        h.assertTrue(sawOverLevelEnch,"LANDMARK_TREASURE generated at least one over-level enchantment across 40 rolls");
        h.assertTrue(sawVanillaRare,"LANDMARK_TREASURE generated golden apple or totem across 40 rolls");
        BlockPos safePos=h.absolutePos(new BlockPos(2,2,2));
        h.getLevel().setBlockAndUpdate(safePos,CityInteriorContent.state("security_safe"));
        var safeBe=(CityInteriorContent.StorageEntity)h.getLevel().getBlockEntity(safePos);
        safeBe.setLootTable(CityLootTables.LANDMARK_TREASURE,12345L);
        safeBe.unpackLootTable(null);
        h.assertTrue(!safeBe.isEmpty(),"security_safe generates real items from LANDMARK_TREASURE");
        for(String lightId:List.of("interior_lamp","wall_light","wall_sconce","bollard_light")){
            h.assertTrue(CityInteriorContent.state(lightId).getLightEmission()==15,"light emission==15 for "+lightId);
        }
        h.assertTrue(CityBlocks.block("ceiling_light").defaultBlockState().getLightEmission()==15,"ceiling_light emission==15");
        h.succeed();
    }
    private static void assertStairwell(GameTestHelper h,CityGreyboxGenerator g,LevelHeightAccessor bounds,net.minecraft.world.level.levelgen.RandomState rand,int sx,int sz,int topFloorY,String label){
        var exitCol=g.getBaseColumn(sx+3,sz,bounds,rand);
        for(int fy=5;fy<=topFloorY;fy+=5){
            h.assertFalse(exitCol.getBlock(fy-1).isAir(),label+" stairwell landing missing at y="+(fy-1));
            h.assertTrue(exitCol.getBlock(fy).isAir()&&exitCol.getBlock(fy+1).isAir()&&exitCol.getBlock(fy+2).isAir(),label+" stairwell headroom blocked at y="+fy);
        }
    }
}
