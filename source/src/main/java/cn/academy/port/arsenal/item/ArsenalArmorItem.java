package cn.academy.port.arsenal.item;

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
import net.minecraft.world.entity.ai.attributes.Attribute;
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
 * Grants real, distinct 1.21.1 vanilla attribute modifiers (safe from 1024/30/20 clamp)
 * paired with independent AIM energy shield & percentage DR in ArsenalCombatEvents.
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

    public static double damageReductionFraction(String id) {
        return switch (id) {
            case "aaa_exosuit" -> 0.40;
            case "saint_regalia" -> 0.38;
            case "dm_wings_rig", "hi_nu_shield_wing", "kamen_belt" -> 0.25;
            case "vector_pack", "cloak_of_levitation" -> 0.20;
            case "powered_suit" -> 0.15;
            case "optic_cloak" -> 0.12;
            case "invis_cloak" -> 0.10;
            case "puritan_coat", "sonic_shoes" -> 0.08;
            case "bamboo_copter", "stealth_box", "slippers" -> 0.05;
            case "tac_goggles" -> 0.04;
            default -> 0.0;
        };
    }

    public static boolean hasActiveUltimate(String id) {
        return "vector_pack".equals(id) || "powered_suit".equals(id) || "dm_wings_rig".equals(id)
                || "aaa_exosuit".equals(id) || "saint_regalia".equals(id)
                || "hi_nu_shield_wing".equals(id) || "kamen_belt".equals(id);
    }

    private record ArmorStats(
            double armor, double tough, double maxHp,
            double atkDmg, double atkSpdMult, double moveMult,
            double jumpMult, double stepHeight, double safeFall,
            double fallMultDelta, double sneakBonus, double reachAdd,
            double knockRes, double expKnockRes, double burnMultDelta,
            double subMineMult, double breakSpdMult
    ) {
        static ArmorStats of(double arm, double tgh, double hp) {
            return new ArmorStats(arm, tgh, hp, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
        }
    }

    private static ArmorStats statsFor(ArsenalSpec spec) {
        return switch (spec.id()) {
            case "tac_goggles" -> new ArmorStats(4, 1, 6, 0, 0, 0, 0, 0, 0, 0, 0, 1.0, 0, 0, 0, 0.40, 0);
            case "bamboo_copter" -> new ArmorStats(5, 2, 10, 0, 0, 0.15, 0, 0, 20.0, -1.0, 0, 0, 0, 0, 0, 0, 0);
            case "stealth_box" -> new ArmorStats(4, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0.55, 0, 0.20, 0, 0, 0, 0);
            case "puritan_coat" -> new ArmorStats(6, 2, 12, 0, 0, 0.10, 0, 0, 0, 0, 0, 0, 0.15, 0, -0.50, 0, 0);
            case "invis_cloak" -> new ArmorStats(8, 4, 20, 0, 0, 0.15, 0, 0, 6.0, -0.50, 0.65, 0, 0.15, 0, 0, 0, 0);
            case "optic_cloak" -> new ArmorStats(12, 6, 40, 2.0, 0.15, 0.18, 0, 0, 4.0, -0.30, 0.80, 0, 0.25, 0, 0, 0, 0);
            case "powered_suit" -> new ArmorStats(16, 10, 80, 8.0, 0.10, 0.08, 0.25, 0.6, 8.0, -0.45, 0, 0.5, 0.60, 0.80, 0, 0, 0.35);
            case "vector_pack" -> new ArmorStats(16, 10, 90, 4.0, 0.20, 0.28, 0.45, 0.6, 28.0, -1.0, 0, 0, 0.45, 0.30, 0, 0, 0);
            case "dm_wings_rig" -> new ArmorStats(18, 12, 120, 12.0, 0.25, 0.25, 0.35, 0.6, 40.0, -1.0, 0, 1.5, 0.65, 0.50, 0, 0, 0);
            case "cloak_of_levitation" -> new ArmorStats(16, 10, 100, 4.0, 0.15, 0.22, 0.30, 0.5, 50.0, -1.0, 0, 0.5, 0.50, 0.40, -0.35, 0, 0);
            case "hi_nu_shield_wing" -> new ArmorStats(18, 12, 110, 10.0, 0.20, 0.20, 0.30, 0.5, 40.0, -1.0, 0, 2.0, 0.75, 0.80, 0, 0, 0);
            case "aaa_exosuit" -> new ArmorStats(22, 16, 180, 20.0, 0.25, 0.22, 0.35, 1.0, 50.0, -1.0, 0, 2.0, 0.90, 0.90, 0, 0, 0.25);
            case "saint_regalia" -> new ArmorStats(20, 16, 160, 24.0, 0.45, 0.42, 0.60, 1.0, 50.0, -1.0, 0, 1.5, 0.80, 0.70, -0.60, 0, 0);
            case "kamen_belt" -> new ArmorStats(16, 12, 120, 16.0, 0.35, 0.35, 0.75, 1.0, 35.0, -1.0, 0, 1.0, 0.70, 0.50, 0, 0, 0);
            case "slippers" -> new ArmorStats(5, 2, 10, 0, 0.10, 0.18, 0.15, 0, 5.0, -0.60, 0.30, 0, 0, 0, 0, 0, 0);
            case "sonic_shoes" -> new ArmorStats(7, 3, 16, 0, 0.12, 0.45, 0.30, 1.0, 18.0, -1.0, 0, 0, 0.25, 0, 0, 0, 0);
            default -> ArmorStats.of(4 + spec.tier().level * 4, 2 + spec.tier().level * 3, 12 + spec.tier().level * 35);
        };
    }

    private static void addMod(ItemAttributeModifiers.Builder b, Holder<Attribute> attr, String tag,
                               double val, AttributeModifier.Operation op, EquipmentSlotGroup grp) {
        if (Math.abs(val) < 1e-6) return;
        b.add(attr, new AttributeModifier(ResourceLocation.fromNamespaceAndPath("academy", tag), val, op), grp);
    }

    private static Properties configureArmorProps(Properties props, ArsenalSpec spec) {
        EquipmentSlotGroup grp = switch (spec.armorType()) {
            case HELMET -> EquipmentSlotGroup.HEAD;
            case CHESTPLATE -> EquipmentSlotGroup.CHEST;
            case LEGGINGS -> EquipmentSlotGroup.LEGS;
            case BOOTS -> EquipmentSlotGroup.FEET;
            default -> EquipmentSlotGroup.ARMOR;
        };
        String id = spec.id();
        ArmorStats st = statsFor(spec);
        var b = ItemAttributeModifiers.builder();
        addMod(b, Attributes.ARMOR, "ars_arm_" + id, st.armor, AttributeModifier.Operation.ADD_VALUE, grp);
        addMod(b, Attributes.ARMOR_TOUGHNESS, "ars_tgh_" + id, st.tough, AttributeModifier.Operation.ADD_VALUE, grp);
        addMod(b, Attributes.MAX_HEALTH, "ars_hp_" + id, st.maxHp, AttributeModifier.Operation.ADD_VALUE, grp);
        addMod(b, Attributes.ATTACK_DAMAGE, "ars_atk_" + id, st.atkDmg, AttributeModifier.Operation.ADD_VALUE, grp);
        addMod(b, Attributes.ATTACK_SPEED, "ars_aspd_" + id, st.atkSpdMult, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, grp);
        addMod(b, Attributes.MOVEMENT_SPEED, "ars_mspd_" + id, st.moveMult, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, grp);
        addMod(b, Attributes.JUMP_STRENGTH, "ars_jmp_" + id, st.jumpMult, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL, grp);
        addMod(b, Attributes.STEP_HEIGHT, "ars_step_" + id, st.stepHeight, AttributeModifier.Operation.ADD_VALUE, grp);
        addMod(b, Attributes.SAFE_FALL_DISTANCE, "ars_sfall_" + id, st.safeFall, AttributeModifier.Operation.ADD_VALUE, grp);
        addMod(b, Attributes.FALL_DAMAGE_MULTIPLIER, "ars_fallm_" + id, st.fallMultDelta, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, grp);
        addMod(b, Attributes.SNEAKING_SPEED, "ars_sneak_" + id, st.sneakBonus, AttributeModifier.Operation.ADD_VALUE, grp);
        addMod(b, Attributes.ENTITY_INTERACTION_RANGE, "ars_reach_" + id, st.reachAdd, AttributeModifier.Operation.ADD_VALUE, grp);
        addMod(b, Attributes.KNOCKBACK_RESISTANCE, "ars_kb_" + id, st.knockRes, AttributeModifier.Operation.ADD_VALUE, grp);
        addMod(b, Attributes.EXPLOSION_KNOCKBACK_RESISTANCE, "ars_ekb_" + id, st.expKnockRes, AttributeModifier.Operation.ADD_VALUE, grp);
        addMod(b, Attributes.BURNING_TIME, "ars_burn_" + id, st.burnMultDelta, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, grp);
        addMod(b, Attributes.SUBMERGED_MINING_SPEED, "ars_subm_" + id, st.subMineMult, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, grp);
        addMod(b, Attributes.BLOCK_BREAK_SPEED, "ars_mine_" + id, st.breakSpdMult, AttributeModifier.Operation.ADD_MULTIPLIED_BASE, grp);
        return props.stacksTo(1).attributes(b.build());
    }

    public ArsenalSpec spec() {
        return spec;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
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
        InteractionResultHolder<ItemStack> equipped = super.use(level, player, hand);
        if (!level.isClientSide && level instanceof ServerLevel sl
                && "kamen_belt".equals(spec.id())
                && equipped.getResult().consumesAction()) {
            Phase999ItemLogic.triggerZeroOneHenshin(sl, player);
        }
        return equipped;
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
        double drPct = damageReductionFraction(spec.id()) * 100.0;
        if (drPct > 0 || spec.bonusShield() > 0) {
            tooltip.add(Component.translatable("tooltip.academy.arsenal.armor.stats",
                    String.format("%.0f", drPct),
                    String.format("%.0f", spec.bonusShield()),
                    String.format("%.0f", spec.tier().maxEhp)).withStyle(ChatFormatting.AQUA));
        }
        if (hasActiveUltimate(spec.id())) {
            tooltip.add(Component.translatable("tooltip.academy.arsenal.armor.ultimate").withStyle(ChatFormatting.YELLOW));
        }
        if ("kamen_belt".equals(spec.id())) {
            tooltip.add(Component.translatable("tooltip.academy.arsenal.armor.henshin").withStyle(ChatFormatting.GREEN));
        } else if ("slippers".equals(spec.id())) {
            tooltip.add(Component.translatable("tooltip.academy.arsenal.armor.slippers_throw").withStyle(ChatFormatting.YELLOW));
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
