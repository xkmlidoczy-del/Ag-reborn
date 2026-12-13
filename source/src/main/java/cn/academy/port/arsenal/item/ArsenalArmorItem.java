package cn.academy.port.arsenal.item;

import cn.academy.port.arsenal.ArsenalBalanceCap;
import cn.academy.port.arsenal.ArsenalRenderBridge;
import cn.academy.port.arsenal.ArsenalSpec;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/**
 * 3D Wearable GeckoLib Armor/Exosuit/Wing/Curio item.
 * Renders BOTH in 3D on the player's body AND in 3D in hand, GUI, and display stands.
 */
public class ArsenalArmorItem extends ArmorItem implements GeoItem {
    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private final ArsenalSpec spec;

    public ArsenalArmorItem(Properties props, ArsenalSpec spec) {
        super(selectMaterial(spec), spec.armorType(), configureArmorProps(props, spec));
        this.spec = spec;
    }

    private static Holder<ArmorMaterial> selectMaterial(ArsenalSpec spec) {
        return switch (spec.tier()) {
            case MK_0 -> ArmorMaterials.IRON;
            case MK_I, MK_II -> ArmorMaterials.DIAMOND;
            default -> ArmorMaterials.NETHERITE;
        };
    }

    private static Properties configureArmorProps(Properties props, ArsenalSpec spec) {
        EquipmentSlotGroup grp = switch (spec.armorType()) {
            case HELMET -> EquipmentSlotGroup.HEAD;
            case CHESTPLATE -> EquipmentSlotGroup.CHEST;
            case LEGGINGS -> EquipmentSlotGroup.LEGS;
            case BOOTS -> EquipmentSlotGroup.FEET;
            default -> EquipmentSlotGroup.ARMOR;
        };
        double clampedBonusHp = ArsenalBalanceCap.clampBonusMaxHealth(spec.tier(), 20.0, spec.bonusHealth());
        double armorVal = 4.0 + spec.tier().level * 5.0;
        double toughVal = 2.0 + spec.tier().level * 4.0;
        var builder = ItemAttributeModifiers.builder()
                .add(Attributes.ARMOR, new AttributeModifier(
                        ResourceLocation.fromNamespaceAndPath("academy", "ars_arm_" + spec.id()),
                        armorVal, AttributeModifier.Operation.ADD_VALUE), grp)
                .add(Attributes.ARMOR_TOUGHNESS, new AttributeModifier(
                        ResourceLocation.fromNamespaceAndPath("academy", "ars_tgh_" + spec.id()),
                        toughVal, AttributeModifier.Operation.ADD_VALUE), grp);
        if (clampedBonusHp > 0) {
            builder.add(Attributes.MAX_HEALTH, new AttributeModifier(
                    ResourceLocation.fromNamespaceAndPath("academy", "ars_hp_" + spec.id()),
                    clampedBonusHp, AttributeModifier.Operation.ADD_VALUE), grp);
        }
        if (spec.tier().level >= 2) {
            builder.add(Attributes.KNOCKBACK_RESISTANCE, new AttributeModifier(
                    ResourceLocation.fromNamespaceAndPath("academy", "ars_kb_" + spec.id()),
                    Math.min(0.85, 0.20 * spec.tier().level), AttributeModifier.Operation.ADD_VALUE), grp);
        }
        if ("puritan_coat".equals(spec.id()) || "sonic_shoes".equals(spec.id()) || "slippers".equals(spec.id())) {
            double spd = "sonic_shoes".equals(spec.id()) ? 0.38 : 0.10;
            builder.add(Attributes.MOVEMENT_SPEED, new AttributeModifier(
                    ResourceLocation.fromNamespaceAndPath("academy", "ars_mspd_" + spec.id()),
                    spd, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL), grp);
        }
        return props.stacksTo(1).attributes(builder.build());
    }

    public ArsenalSpec spec() {
        return spec;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // Active hand abilities on wearable items (e.g., slippers boomerang throw, active dash/salvo when held with shift)
        if ("slippers".equals(spec.id()) && !player.isShiftKeyDown()) {
            if (!level.isClientSide && level instanceof ServerLevel sl) {
                Phase999ItemLogic.throwBoomerangSlipper(sl, player, spec);
                player.getCooldowns().addCooldown(this, spec.cooldownTicks());
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }
        if (player.isShiftKeyDown() && !level.isClientSide && level instanceof ServerLevel sl) {
            boolean fired = triggerActiveExosuitSkill(sl, player, stack);
            if (fired) {
                player.getCooldowns().addCooldown(this, spec.cooldownTicks());
                return InteractionResultHolder.consume(stack);
            }
        }
        return super.use(level, player, hand);
    }

    public boolean triggerActiveExosuitSkill(ServerLevel sl, Player player, ItemStack stack) {
        return switch (spec.id()) {
            case "vector_pack", "powered_suit" -> ScienceItemLogic.triggerVectorDash(sl, player, spec);
            case "dm_wings_rig" -> ScienceItemLogic.fireDarkMatterFeathers(sl, player, spec);
            case "aaa_exosuit" -> ScienceItemLogic.fireAaaHeavySalvo(sl, player, spec);
            case "saint_regalia" -> MagicItemLogic.triggerSaintSupersonicBurst(sl, player, spec);
            case "hi_nu_shield_wing" -> Phase999ItemLogic.triggerHiNuFunnelSkill(sl, player, stack, spec);
            case "kamen_belt" -> Phase999ItemLogic.triggerRiderKick(sl, player, spec);
            default -> false;
        };
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.literal("[" + spec.tier().badge + " · " + spec.track().label + "]").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.translatable("tooltip.academy.arsenal." + spec.id()).withStyle(ChatFormatting.GRAY));
        if (spec.bonusShield() > 0) {
            tooltip.add(Component.literal(String.format("· 穿戴赋予独立护盾: +%.0f (总 EHP 硬上限 ≤ %.0f)",
                    spec.bonusShield(), spec.tier().maxEhp)).withStyle(ChatFormatting.AQUA));
        }
        String id = spec.id();
        if ("vector_pack".equals(id) || "powered_suit".equals(id) || "dm_wings_rig".equals(id)
                || "aaa_exosuit".equals(id) || "saint_regalia".equals(id) || "hi_nu_shield_wing".equals(id)
                || "kamen_belt".equals(id)) {
            tooltip.add(Component.literal("· 穿戴后按 [V] 键释放装甲主动大招").withStyle(ChatFormatting.YELLOW));
        }
    }

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        ArsenalRenderBridge.ARMOR_RENDERER.accept(this, consumer);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "armor_idle", 0,
                state -> state.setAndContinue(RawAnimation.begin().thenLoop("idle"))));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }
}
