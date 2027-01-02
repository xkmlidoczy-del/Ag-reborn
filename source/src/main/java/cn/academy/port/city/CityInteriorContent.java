package cn.academy.port.city;

import com.mojang.serialization.MapCodec;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.*;

/** Static baked furniture, non-ticking storage, vending machine, occupied-only seats and active elevator controller. */
public final class CityInteriorContent {
    public enum ConnectPart implements StringRepresentable {
        SINGLE("single"), LEFT("left"), MIDDLE("middle"), RIGHT("right");
        private final String id;
        ConnectPart(String id){this.id=id;}
        @Override public String getSerializedName(){return id;}
    }
    public static final EnumProperty<ConnectPart> PART=EnumProperty.create("part",ConnectPart.class);
    public static final BooleanProperty LIT=BlockStateProperties.LIT,OPEN=BlockStateProperties.OPEN,RIGHT=BooleanProperty.create("right");
    public static final IntegerProperty SLIDE=IntegerProperty.create("slide",0,12);
    private static final DeferredRegister.Blocks BLOCKS=DeferredRegister.createBlocks("academy");
    private static final DeferredRegister.Items ITEMS=DeferredRegister.createItems("academy");
    private static final DeferredRegister<BlockEntityType<?>> TILES=DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE,"academy");
    private static final DeferredRegister<EntityType<?>> ENTITIES=DeferredRegister.create(Registries.ENTITY_TYPE,"academy");
    public static final Map<String,DeferredBlock<? extends Block>> FURNITURE=new LinkedHashMap<>();
    public static final List<String> IDS=List.of(
            "study_desk","office_desk","chair","bench","sofa","counter","lab_bench","equipment_rack",
            "wall_monitor","notice_board","sink","toilet","cabinet","locker","bedside",
            "interior_lamp","wall_light","elevator_shell","elevator_panel","elevator_gate","elevator_controller",
            "vending_machine","display_fridge","retail_shelf","security_safe","bio_pod","holo_table",
            "server_cabinet","blackboard","kitchen_hood","wall_shelf","cafe_counter","bar_stool",
            "tall_potted_plant","room_divider","wall_sconce","bollard_light");
    private static final Set<String> STORAGE_IDS=Set.of("cabinet","locker","bedside","display_fridge","retail_shelf","security_safe");
    private static final Set<String> CONNECTABLE_IDS=Set.of("cafe_counter","counter","sofa","blackboard","retail_shelf","room_divider");
    private static final String[] VENDING_DRINKS={
            "campus_milk","training_barley_tea","ginger_soda","probiotic_drink","yuzu_soda",
            "iced_latte","osmanthus_oolong","hojicha_milkshake","orange_electrolyte_water","cold_brew_green_tea"
    };
    static{
        for(String id:IDS){
            DeferredBlock<? extends Block> block;
            if(STORAGE_IDS.contains(id)){
                BlockBehaviour.Properties props=switch(id){
                    case "security_safe" -> BlockBehaviour.Properties.of().strength(4.5F,12.0F).sound(SoundType.METAL).noOcclusion().lightLevel(s->6);
                    case "display_fridge" -> BlockBehaviour.Properties.of().strength(2.0F).sound(SoundType.GLASS).noOcclusion().lightLevel(s->11);
                    default -> BlockBehaviour.Properties.of().strength(2.0F).sound(SoundType.WOOD).noOcclusion();
                };
                block=BLOCKS.register("city_"+id,()->CONNECTABLE_IDS.contains(id)?new ConnectedStorage(id,props):new Storage(id,props));
            }
            else if(id.equals("vending_machine"))block=BLOCKS.register("city_"+id,()->new VendingMachine(BlockBehaviour.Properties.of().strength(2.5F).sound(SoundType.METAL).noOcclusion().lightLevel(s->11)));
            else if(id.equals("elevator_controller"))block=BLOCKS.register("city_"+id,()->new Controller(BlockBehaviour.Properties.of().strength(5).sound(SoundType.METAL)));
            else if(id.equals("elevator_gate"))block=BLOCKS.register("city_"+id,()->new Gate(BlockBehaviour.Properties.of().strength(4).sound(SoundType.METAL).noOcclusion()));
            else{
                int fixedLight=switch(id){
                    case "bio_pod","holo_table" -> 12;
                    case "kitchen_hood" -> 10;
                    case "server_cabinet","wall_monitor" -> 8;
                    default -> 0;
                };
                SoundType sound=switch(id){
                    case "blackboard","cafe_counter","wall_shelf","room_divider" -> SoundType.WOOD;
                    case "tall_potted_plant" -> SoundType.GRASS;
                    default -> SoundType.METAL;
                };
                boolean switchLight=id.equals("interior_lamp")||id.equals("wall_light")||id.equals("wall_sconce")||id.equals("bollard_light");
                block=BLOCKS.register("city_"+id,()->CONNECTABLE_IDS.contains(id)
                        ?new ConnectedFurnishing(id,BlockBehaviour.Properties.of().strength(2).sound(sound).noOcclusion().lightLevel(s->switchLight?(s.getValue(LIT)?15:0):fixedLight))
                        :new Furnishing(id,BlockBehaviour.Properties.of().strength(2).sound(sound).noOcclusion().lightLevel(s->switchLight?(s.getValue(LIT)?15:0):fixedLight)));
            }
            FURNITURE.put(id,block);ITEMS.registerSimpleBlockItem("city_"+id,block);
        }
    }
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<StorageEntity>> STORAGE=TILES.register("city_furniture_storage",()->BlockEntityType.Builder.of(StorageEntity::new,
            block("cabinet"),block("locker"),block("bedside"),block("display_fridge"),block("retail_shelf"),block("security_safe")).build(null));
    public static final DeferredHolder<BlockEntityType<?>,BlockEntityType<CityElevatorController>> ELEVATOR=TILES.register("city_elevator_controller",()->BlockEntityType.Builder.of(CityElevatorController::new,block("elevator_controller")).build(null));
    public static final DeferredHolder<EntityType<?>,EntityType<CitySeatEntity>> SEAT=ENTITIES.register("city_interior_seat",()->EntityType.Builder.<CitySeatEntity>of(CitySeatEntity::new,MobCategory.MISC).sized(.2F,.2F).clientTrackingRange(6).build("academy:city_interior_seat"));
    public static final DeferredHolder<EntityType<?>,EntityType<CityElevatorEntity>> CABIN=ENTITIES.register("city_elevator",()->EntityType.Builder.<CityElevatorEntity>of(CityElevatorEntity::new,MobCategory.MISC).sized(1.9F,2.8F).clientTrackingRange(12).updateInterval(1).build("academy:city_elevator"));
    public static void register(IEventBus bus){BLOCKS.register(bus);ITEMS.register(bus);TILES.register(bus);ENTITIES.register(bus);bus.addListener(CityInteriorContent::creative);bus.addListener(CityElevatorNetwork::register);}
    private static void creative(BuildCreativeModeTabContentsEvent e){if(e.getTabKey()==CreativeModeTabs.FUNCTIONAL_BLOCKS)FURNITURE.values().forEach(b->e.accept(b.get()));}
    public static Block block(String id){return FURNITURE.get(id).get();}
    public static BlockState state(String id){return block(id).defaultBlockState();}
    public static BlockState connectedState(String id,Direction facing,ConnectPart part){
        BlockState s=state(id).setValue(HorizontalDirectionalBlock.FACING,facing);
        return s.hasProperty(PART)?s.setValue(PART,part):s;
    }
    public static ConnectPart runPart(Direction facing,int pos,int min,int max){
        if(min>=max)return ConnectPart.SINGLE;
        boolean reversed=facing==Direction.SOUTH||facing==Direction.WEST;
        if(pos==min)return reversed?ConnectPart.RIGHT:ConnectPart.LEFT;
        if(pos==max)return reversed?ConnectPart.LEFT:ConnectPart.RIGHT;
        return ConnectPart.MIDDLE;
    }
    private static boolean matchesNeighbor(LevelAccessor level,BlockPos pos,BlockState self,Direction dir,Direction facing){
        BlockState n=level.getBlockState(pos.relative(dir));
        return n.is(self.getBlock())&&n.hasProperty(HorizontalDirectionalBlock.FACING)&&n.getValue(HorizontalDirectionalBlock.FACING)==facing;
    }
    static ConnectPart resolvePart(LevelAccessor level,BlockPos pos,BlockState self,Direction facing){
        boolean hasNegX=matchesNeighbor(level,pos,self,facing.getCounterClockWise(),facing);
        boolean hasPosX=matchesNeighbor(level,pos,self,facing.getClockWise(),facing);
        if(hasNegX&&hasPosX)return ConnectPart.MIDDLE;
        if(!hasNegX&&hasPosX)return ConnectPart.LEFT;
        if(hasNegX)return ConnectPart.RIGHT;
        return ConnectPart.SINGLE;
    }
    public static VoxelShape shape(String id){return switch(id){
        case "chair" -> Shapes.or(Block.box(3,0,3,13,9,13),Block.box(3,9,11,13,20,14));
        case "bench","sofa" -> Shapes.or(Block.box(0,0,2,16,9,14),Block.box(0,9,12,16,18,16));
        case "office_desk" -> Shapes.or(Block.box(0,12,0,16,15,16),Block.box(1,0,1,3,12,15),Block.box(13,0,1,15,12,15),Block.box(3,18,10.5,13,24,12));
        case "study_desk","counter","lab_bench" -> Shapes.or(Block.box(0,12,0,16,15,16),Block.box(1,0,1,3,12,15),Block.box(13,0,1,15,12,15));
        case "toilet" -> Shapes.or(Block.box(4,0,5,12,4,13),Block.box(1,3,3,15,8,14),Block.box(2,8,12,14,18,16));
        case "wall_monitor","notice_board","elevator_panel" -> Block.box(1,2,13,15,15,16);
        case "interior_lamp","wall_light","elevator_shell","cafe_counter" -> Shapes.block();
        case "elevator_gate" -> Block.box(0,0,0,16,16,2);
        case "vending_machine","server_cabinet" -> Block.box(1,0,1.5,15,24,15);
        case "display_fridge" -> Block.box(1,0,1,15,24,15);
        case "retail_shelf" -> Block.box(1,0,2,15,24,14);
        case "security_safe" -> Block.box(.5,0,.5,15.5,15.5,15.5);
        case "bio_pod" -> Block.box(1.5,0,1.5,14.5,24,14.5);
        case "holo_table" -> Shapes.or(Block.box(3.5,0,3.5,12.5,8.5,12.5),Block.box(.5,8.5,.5,15.5,12,15.5));
        case "blackboard" -> Block.box(0,0,13,16,16,16);
        case "kitchen_hood" -> Shapes.or(Block.box(0,3,0,16,9,16),Block.box(4,9,4,12,16,12));
        case "wall_shelf" -> Block.box(0,6,8,16,15,16);
        case "bar_stool" -> Shapes.or(Block.box(4.5,0,4.5,11.5,11.5,11.5),Block.box(3.2,11.5,3.2,12.8,14.6,12.8));
        case "tall_potted_plant" -> Block.box(3,0,3,13,24,13);
        case "room_divider" -> Block.box(0,0,6.5,16,24,9.5);
        case "wall_sconce" -> Block.box(2,3,12.5,14,13,16);
        case "bollard_light" -> Block.box(4.5,0,4.5,11.5,15,11.5);
        default -> Block.box(0,0,0,16,id.equals("bedside")?12:16,16);
    };}
    private static VoxelShape rotate(VoxelShape shape,Direction d){
        VoxelShape[] out={Shapes.empty()};int turns=d==Direction.NORTH?0:d==Direction.EAST?1:d==Direction.SOUTH?2:3;
        shape.forAllBoxes((a,b,c,x,y,z)->{double l=a,n=c,r=x,s=z;for(int i=0;i<turns;i++){double v=l;l=1-s;s=r;r=1-n;n=v;}out[0]=Shapes.or(out[0],Shapes.box(l,b,n,r,y,s));});return out[0];
    }
    public static class Furnishing extends HorizontalDirectionalBlock {
        final String id;
        Furnishing(String id,Properties p){super(p);this.id=id;registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(LIT,true).setValue(OPEN,false));}
        @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec(){return simpleCodec(p->new Furnishing(id,p));}
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING,LIT,OPEN);}
        @Override public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());}
        @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c){return CityInteriorContent.rotate(shape(id),s.getValue(FACING));}
        @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c){return id.equals("elevator_gate")&&s.getValue(OPEN)?Shapes.empty():getShape(s,w,p,c);}
        @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos pos,Player p,BlockHitResult hit){
            if(w.isClientSide)return InteractionResult.SUCCESS;
            if(id.equals("interior_lamp")||id.equals("wall_light")||id.equals("wall_sconce")||id.equals("bollard_light")){boolean lit=!s.getValue(LIT);w.setBlock(pos,s.setValue(LIT,lit),3);if(id.equals("wall_light")&&w instanceof net.minecraft.server.level.ServerLevel server)CityInteriors.roomLighting(server,pos,lit);return InteractionResult.CONSUME;}
            if(id.equals("chair")||id.equals("bench")||id.equals("sofa")||id.equals("bar_stool")){CitySeatEntity.sit(p,pos);return InteractionResult.CONSUME;}
            if(id.equals("elevator_panel")||id.equals("elevator_gate")){CityElevators.open(p,pos);return InteractionResult.CONSUME;}
            return InteractionResult.PASS;
        }
    }
    public static final class VendingMachine extends HorizontalDirectionalBlock {
        private static final Map<BlockPos,Long> KICK_COOLDOWN=new ConcurrentHashMap<>();
        public VendingMachine(Properties p){super(p);registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH));}
        @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec(){return simpleCodec(VendingMachine::new);}
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING);}
        @Override public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(FACING,c.getHorizontalDirection().getOpposite());}
        @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c){return CityInteriorContent.rotate(shape("vending_machine"),s.getValue(FACING));}
        private static ItemStack randomDrink(Level w){
            String id=VENDING_DRINKS[w.random.nextInt(VENDING_DRINKS.length)];
            var item=BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath("academy",id));
            return new ItemStack(item);
        }
        private static void giveDrink(Level w,BlockPos pos,Player p,ItemStack drink,String msgKey){
            if(!p.getInventory().add(drink))p.drop(drink,false);
            w.playSound(null,pos,SoundEvents.EXPERIENCE_ORB_PICKUP,SoundSource.BLOCKS,0.65F,1.25F);
            p.displayClientMessage(Component.translatable(msgKey,drink.getHoverName()),true);
        }
        private static boolean tryBuy(Level w,BlockPos pos,Player p){
            int price=cn.academy.port.story.CityStoryItems.discountPrice(p,2);
            int coins=p.getInventory().countItem(CityGoods.CITY_COIN.get());
            if(!p.isCreative()&&coins<price)return false;
            if(!p.isCreative()){
                int need=price;
                for(int i=0;i<p.getInventory().getContainerSize()&&need>0;i++){
                    ItemStack slot=p.getInventory().getItem(i);
                    if(slot.is(CityGoods.CITY_COIN.get())){int take=Math.min(need,slot.getCount());slot.shrink(take);need-=take;}
                }
                p.getInventory().setChanged();
            }
            giveDrink(w,pos,p,randomDrink(w),"academy.vending.bought");
            return true;
        }
        @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState s,Level w,BlockPos pos,Player p,InteractionHand hand,BlockHitResult hit){
            if(!stack.is(CityGoods.CITY_COIN.get()))return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            if(!w.isClientSide&&!tryBuy(w,pos,p))p.displayClientMessage(Component.translatable("academy.vending.hint"),true);
            return ItemInteractionResult.sidedSuccess(w.isClientSide);
        }
        @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos pos,Player p,BlockHitResult hit){
            if(w.isClientSide)return InteractionResult.SUCCESS;
            if(p.isShiftKeyDown()){
                long now=w.getGameTime();
                Long until=KICK_COOLDOWN.get(pos);
                if(until!=null&&now<until){
                    p.displayClientMessage(Component.translatable("academy.vending.kick_cooldown"),true);
                    return InteractionResult.CONSUME;
                }
                if(KICK_COOLDOWN.size()>4096)KICK_COOLDOWN.clear();
                KICK_COOLDOWN.put(pos.immutable(),now+6000L);
                w.playSound(null,pos,SoundEvents.METAL_HIT,SoundSource.BLOCKS,0.8F,0.9F);
                if(w.random.nextFloat()<0.15F)giveDrink(w,pos,p,randomDrink(w),"academy.vending.kick_success");
                else p.displayClientMessage(Component.translatable("academy.vending.kick_fail"),true);
                return InteractionResult.CONSUME;
            }
            if(!tryBuy(w,pos,p))p.displayClientMessage(Component.translatable("academy.vending.hint"),true);
            return InteractionResult.CONSUME;
        }
    }
    public static final class Gate extends HorizontalDirectionalBlock {
        public Gate(Properties p){super(p);registerDefaultState(stateDefinition.any().setValue(FACING,Direction.NORTH).setValue(SLIDE,0).setValue(RIGHT,false));}
        @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec(){return simpleCodec(Gate::new);}
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING,SLIDE,RIGHT);}
        @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c){double dx=s.getValue(SLIDE)/12.0*(s.getValue(RIGHT)?1:-1);return CityInteriorContent.rotate(Shapes.box(dx,0,.90625,1+dx,1,1),s.getValue(FACING));}
        @Override protected VoxelShape getCollisionShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c){return s.getValue(SLIDE)==12?Shapes.empty():CityInteriorContent.rotate(Block.box(0,0,14.5,16,16,16),s.getValue(FACING));}
        @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos p,Player player,BlockHitResult hit){if(!w.isClientSide)CityElevators.open(player,p);return InteractionResult.sidedSuccess(w.isClientSide);}
    }
    public static class Storage extends BaseEntityBlock {
        final String id;
        public Storage(String id,Properties p){super(p);this.id=id;registerDefaultState(stateDefinition.any().setValue(HorizontalDirectionalBlock.FACING,Direction.NORTH));}
        @Override protected MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(p->new Storage(id,p));}
        @Override protected VoxelShape getShape(BlockState s,BlockGetter w,BlockPos p,CollisionContext c){return CityInteriorContent.rotate(shape(id),s.getValue(HorizontalDirectionalBlock.FACING));}
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(HorizontalDirectionalBlock.FACING);}
        @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
        @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new StorageEntity(p,s);}
        @Override public BlockState getStateForPlacement(BlockPlaceContext c){return defaultBlockState().setValue(HorizontalDirectionalBlock.FACING,c.getHorizontalDirection().getOpposite());}
        @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos pos,Player p,BlockHitResult hit){
            if(!w.isClientSide&&w.getBlockEntity(pos)instanceof StorageEntity box){
                if(id.equals("security_safe"))w.playSound(null,pos,SoundEvents.IRON_DOOR_OPEN,SoundSource.BLOCKS,0.7F,1.15F);
                p.openMenu(box);
            }
            return InteractionResult.sidedSuccess(w.isClientSide);
        }
        @Override protected void onRemove(BlockState s,Level w,BlockPos p,BlockState next,boolean moving){if(!s.is(next.getBlock())&&w.getBlockEntity(p)instanceof StorageEntity box)Containers.dropContents(w,p,box);super.onRemove(s,w,p,next,moving);}
    }
    public static class ConnectedFurnishing extends Furnishing {
        ConnectedFurnishing(String id,Properties p){super(id,p);registerDefaultState(defaultBlockState().setValue(PART,ConnectPart.SINGLE));}
        @Override protected MapCodec<? extends HorizontalDirectionalBlock> codec(){return simpleCodec(p->new ConnectedFurnishing(id,p));}
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){super.createBlockStateDefinition(b);b.add(PART);}
        @Override public BlockState getStateForPlacement(BlockPlaceContext c){
            Direction f=c.getHorizontalDirection().getOpposite();
            BlockState base=super.getStateForPlacement(c).setValue(FACING,f);
            return base.setValue(PART,resolvePart(c.getLevel(),c.getClickedPos(),base,f));
        }
        @Override protected BlockState updateShape(BlockState s,Direction dir,BlockState n,LevelAccessor level,BlockPos pos,BlockPos nPos){
            if(dir.getAxis().isHorizontal()){Direction f=s.getValue(FACING);return s.setValue(PART,resolvePart(level,pos,s,f));}
            return super.updateShape(s,dir,n,level,pos,nPos);
        }
    }
    public static class ConnectedStorage extends Storage {
        public ConnectedStorage(String id,Properties p){super(id,p);registerDefaultState(defaultBlockState().setValue(PART,ConnectPart.SINGLE));}
        @Override protected MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(p->new ConnectedStorage(id,p));}
        @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){super.createBlockStateDefinition(b);b.add(PART);}
        @Override public BlockState getStateForPlacement(BlockPlaceContext c){
            Direction f=c.getHorizontalDirection().getOpposite();
            BlockState base=super.getStateForPlacement(c).setValue(HorizontalDirectionalBlock.FACING,f);
            return base.setValue(PART,resolvePart(c.getLevel(),c.getClickedPos(),base,f));
        }
        @Override protected BlockState updateShape(BlockState s,Direction dir,BlockState n,LevelAccessor level,BlockPos pos,BlockPos nPos){
            if(dir.getAxis().isHorizontal()){Direction f=s.getValue(HorizontalDirectionalBlock.FACING);return s.setValue(PART,resolvePart(level,pos,s,f));}
            return super.updateShape(s,dir,n,level,pos,nPos);
        }
    }
    public static final class StorageEntity extends RandomizableContainerBlockEntity {
        private NonNullList<ItemStack> items=NonNullList.withSize(27,ItemStack.EMPTY);
        public StorageEntity(BlockPos p,BlockState s){super(STORAGE.get(),p,s);}
        @Override protected Component getDefaultName(){return Component.translatable("container.academy.city_storage");}
        @Override public int getContainerSize(){return 27;}
        @Override protected NonNullList<ItemStack> getItems(){return items;}
        @Override protected void setItems(NonNullList<ItemStack> values){items=values;}
        @Override protected AbstractContainerMenu createMenu(int id,net.minecraft.world.entity.player.Inventory inv){return ChestMenu.threeRows(id,inv,this);}
        @Override protected void loadAdditional(CompoundTag t,HolderLookup.Provider lookup){super.loadAdditional(t,lookup);items=NonNullList.withSize(27,ItemStack.EMPTY);if(!tryLoadLootTable(t))ContainerHelper.loadAllItems(t,items,lookup);}
        @Override protected void saveAdditional(CompoundTag t,HolderLookup.Provider lookup){super.saveAdditional(t,lookup);if(!trySaveLootTable(t))ContainerHelper.saveAllItems(t,items,lookup);}
    }
    public static final class Controller extends BaseEntityBlock {
        public Controller(Properties p){super(p);}
        @Override protected MapCodec<? extends BaseEntityBlock> codec(){return simpleCodec(Controller::new);}
        @Override protected RenderShape getRenderShape(BlockState s){return RenderShape.MODEL;}
        @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return new CityElevatorController(p,s);}
        @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level w,BlockState s,BlockEntityType<T> type){return w.isClientSide?null:createTickerHelper(type,ELEVATOR.get(),CityElevatorController::tick);}
        @Override protected InteractionResult useWithoutItem(BlockState s,Level w,BlockPos pos,Player p,BlockHitResult hit){if(!w.isClientSide)CityElevators.open(p,pos);return InteractionResult.sidedSuccess(w.isClientSide);}
    }
}
