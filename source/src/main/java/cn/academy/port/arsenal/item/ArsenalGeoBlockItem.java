package cn.academy.port.arsenal.item;

import cn.academy.port.arsenal.ArsenalRenderBridge;
import cn.academy.port.arsenal.ArsenalSpec;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

public class ArsenalGeoBlockItem extends BlockItem implements GeoItem {
    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private final ArsenalSpec spec;

    public ArsenalGeoBlockItem(Block block, Properties props, ArsenalSpec spec) {
        super(block, props);
        this.spec = spec;
    }

    public ArsenalSpec spec() {
        return spec;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        tooltip.add(Component.literal("[" + spec.tier().badge + " · " + spec.track().label + "]")
                .withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.academy.arsenal." + spec.id())
                .withStyle(ChatFormatting.GRAY));
        switch (spec.id()) {
            case "holographic_display", "arcane_pedestal" ->
                    tooltip.add(Component.translatable("tooltip.academy.arsenal.facility.display_op")
                            .withStyle(ChatFormatting.YELLOW));
            case "phase999_gacha" ->
                    tooltip.add(Component.translatable("tooltip.academy.arsenal.facility.gacha_op")
                            .withStyle(ChatFormatting.LIGHT_PURPLE));
            case "phase_replicator" -> {
                tooltip.add(Component.translatable("tooltip.academy.arsenal.facility.pad5x5")
                        .withStyle(ChatFormatting.GOLD));
                tooltip.add(Component.translatable("tooltip.academy.arsenal.facility.blueprint")
                        .withStyle(ChatFormatting.AQUA));
                tooltip.add(Component.translatable("tooltip.academy.arsenal.facility.if_power")
                        .withStyle(ChatFormatting.DARK_AQUA));
            }
            case "astral_ritual_altar" -> {
                tooltip.add(Component.translatable("tooltip.academy.arsenal.facility.pad5x5")
                        .withStyle(ChatFormatting.GOLD));
                tooltip.add(Component.translatable("tooltip.academy.arsenal.facility.diag_hint")
                        .withStyle(ChatFormatting.DARK_GRAY));
            }
            case "tree_diagram_forge" -> {
                tooltip.add(Component.translatable("tooltip.academy.arsenal.facility.pad9x9_tree")
                        .withStyle(ChatFormatting.GOLD));
                tooltip.add(Component.translatable("tooltip.academy.arsenal.facility.if_power")
                        .withStyle(ChatFormatting.DARK_AQUA));
                tooltip.add(Component.translatable("tooltip.academy.arsenal.facility.diag_hint")
                        .withStyle(ChatFormatting.DARK_GRAY));
            }
            case "sephiroth_forge" -> {
                tooltip.add(Component.translatable("tooltip.academy.arsenal.facility.pad9x9_seph")
                        .withStyle(ChatFormatting.GOLD));
                tooltip.add(Component.translatable("tooltip.academy.arsenal.facility.diag_hint")
                        .withStyle(ChatFormatting.DARK_GRAY));
            }
            case "aim_assembly_matrix", "singularity_compressor" -> {
                tooltip.add(Component.translatable("tooltip.academy.arsenal.facility.if_power")
                        .withStyle(ChatFormatting.DARK_AQUA));
                tooltip.add(Component.translatable("tooltip.academy.arsenal.facility.diag_hint")
                        .withStyle(ChatFormatting.DARK_GRAY));
            }
            default -> tooltip.add(Component.translatable("tooltip.academy.arsenal.facility.diag_hint")
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        ArsenalRenderBridge.ITEM_RENDERER.accept(this, consumer);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "block_item_idle", 0,
                state -> state.setAndContinue(RawAnimation.begin().thenLoop("idle"))));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }
}
