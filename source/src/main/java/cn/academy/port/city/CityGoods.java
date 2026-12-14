package cn.academy.port.city;

import cn.academy.port.AcademyNetwork;
import cn.academy.port.AbilityStorage;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundOpenBookPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registered food, currency and souvenir items backed by CityCatalog. */
public final class CityGoods {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("academy");
    public static final DeferredItem<Item> CITY_COIN = ITEMS.registerSimpleItem("city_coin", new Item.Properties());
    private static final Map<String, DeferredItem<Item>> REGISTERED = registerGoods();
    private CityGoods() {}

    private static Map<String, DeferredItem<Item>> registerGoods() {
        var items = new LinkedHashMap<String, DeferredItem<Item>>();
        for (var good : CityCatalog.GOODS) {
            if (good.kind().equals("supply")) continue;
            items.put(good.id(), ITEMS.register(good.id(), () -> {
                var properties = new Item.Properties();
                if (good.tier() != null) {
                    var food = new FoodProperties.Builder().nutrition(good.tier().nutrition)
                            .saturationModifier(good.tier().saturation).build();
                    return new CityFoodItem(properties.food(food), good.id(), good.tier() == CityCatalog.Tier.DRINK);
                }
                if (good.kind().equals("guide")) return new CityGuideItem(properties.component(DataComponents.WRITTEN_BOOK_CONTENT, guide(good.id())));
                return new Item(properties);
            }));
        }
        return Map.copyOf(items);
    }

    public static void register(IEventBus bus) { ITEMS.register(bus); bus.addListener(CityGoods::creative); }
    private static void creative(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.FOOD_AND_DRINKS) {
            for (var good : CityCatalog.GOODS) if (good.tier() != null) event.accept(REGISTERED.get(good.id()));
        } else if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(CITY_COIN);
            for (var good : CityCatalog.GOODS) if (good.kind().equals("guide") || good.kind().equals("souvenir")) event.accept(REGISTERED.get(good.id()));
        }
    }

    private static WrittenBookContent guide(String id) {
        return new WrittenBookContent(Filterable.passThrough("Academy City"), "Academy City", 0,
                List.of(Filterable.passThrough(Component.translatable("academy.city.guide." + id + ".1")),
                        Filterable.passThrough(Component.translatable("academy.city.guide." + id + ".2"))), true);
    }
    static ItemStack referenceBook(String id) {
        var stack = new ItemStack(Items.WRITTEN_BOOK);
        stack.set(DataComponents.WRITTEN_BOOK_CONTENT, guide(id));
        return stack;
    }

    private static Holder<MobEffect> resolveEffect(String key) {
        return switch (key) {
            case "haste" -> MobEffects.DIG_SPEED;
            case "strength" -> MobEffects.DAMAGE_BOOST;
            case "regeneration" -> MobEffects.REGENERATION;
            case "resistance" -> MobEffects.DAMAGE_RESISTANCE;
            case "absorption" -> MobEffects.ABSORPTION;
            case "jump" -> MobEffects.JUMP;
            case "luck" -> MobEffects.LUCK;
            default -> MobEffects.MOVEMENT_SPEED;
        };
    }

    private static final class CityFoodItem extends Item {
        private final String foodId;
        private final boolean drink;

        CityFoodItem(Properties properties, String foodId, boolean drink) {
            super(properties);
            this.foodId = foodId;
            this.drink = drink;
        }

        @Override
        public UseAnim getUseAnimation(ItemStack stack) {
            return drink ? UseAnim.DRINK : UseAnim.EAT;
        }

        @Override
        public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
            ItemStack result = super.finishUsingItem(stack, level, entity);
            if (!level.isClientSide && entity instanceof ServerPlayer sp) {
                CityFoodBuffs.BuffSpec buff = CityFoodBuffs.forFood(foodId);
                sp.addEffect(new MobEffectInstance(resolveEffect(buff.effectKey()), buff.durationTicks(), buff.amplifier(), false, true));
                var state = AbilityStorage.get(sp);
                if (state.category != null && !state.category.isEmpty()) {
                    double maxCp = state.maxCp();
                    if (maxCp > 0) {
                        state.cp = Math.min(maxCp, state.cp + buff.cpRestore());
                    }
                    if (buff.overloadRelief() > 0 && state.overload > 0) {
                        state.overload = Math.max(0.0, state.overload - buff.overloadRelief());
                    }
                    AcademyNetwork.sync(sp);
                    AbilityStorage.save(sp);
                }
            }
            return result;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
            CityFoodBuffs.BuffSpec buff = CityFoodBuffs.forFood(foodId);
            if (buff.cpRestore() > 0) {
                tooltip.add(Component.translatable("academy.city_food.tip.cp", buff.cpRestore())
                        .withStyle(ChatFormatting.AQUA));
            }
            if (buff.overloadRelief() > 0) {
                tooltip.add(Component.translatable("academy.city_food.tip.overload", buff.overloadRelief())
                        .withStyle(ChatFormatting.GREEN));
            }
            var effectHolder = resolveEffect(buff.effectKey());
            int secs = Math.max(1, buff.durationTicks() / 20);
            tooltip.add(Component.translatable("academy.city_food.tip.buff",
                    effectHolder.value().getDisplayName(), secs).withStyle(ChatFormatting.GOLD));
        }
    }
    private static final class CityGuideItem extends Item {
        CityGuideItem(Properties properties) { super(properties.stacksTo(1)); }
        @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            if (player instanceof ServerPlayer server) server.connection.send(new ClientboundOpenBookPacket(hand));
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
        }
    }
}
