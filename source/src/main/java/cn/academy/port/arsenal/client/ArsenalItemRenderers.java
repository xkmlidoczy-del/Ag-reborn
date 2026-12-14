package cn.academy.port.arsenal.client;

import cn.academy.port.arsenal.ArsenalCatalog;
import cn.academy.port.arsenal.ArsenalRegistries;
import cn.academy.port.arsenal.ArsenalSpec;
import cn.academy.port.arsenal.item.ArsenalArmorItem;
import cn.academy.port.arsenal.item.ArsenalGeoBlockItem;
import cn.academy.port.arsenal.item.ArsenalGeoItem;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.renderer.GeoArmorRenderer;
import software.bernie.geckolib.renderer.GeoItemRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * 3D GeckoLib Item & Wearable Exosuit/Armor renderers:
 * - Preserves LabPBR 1.3 metallic/normal shading on translucent items via dual-pass {@link ArsenalGlassLayer}.
 * - Suppresses duplicate in-hand Stealth Box rendering while already wearing Stealth Box on CHEST.
 * - Enables full-body multi-bone visibility for full rigs including Dark-Matter Six-Wing Rig.
 */
public final class ArsenalItemRenderers {
    private ArsenalItemRenderers() {}

    public static ArsenalSpec resolveSpec(Item item) {
        if (item instanceof ArsenalGeoItem gi) return gi.spec();
        if (item instanceof ArsenalGeoBlockItem bi) return bi.spec();
        if (item instanceof ArsenalArmorItem ai) return ai.spec();
        String path = BuiltInRegistries.ITEM.getKey(item).getPath();
        ArsenalSpec s = ArsenalCatalog.get(path);
        return s != null ? s : ArsenalCatalog.all().values().iterator().next();
    }

    public static final class Generic3dItemRenderer<T extends Item & GeoAnimatable> extends GeoItemRenderer<T> {
        private final String itemId;
        private final boolean translucent;

        public Generic3dItemRenderer(ArsenalSpec spec) {
            super(ArsenalGeoModels.forSpec(spec));
            this.itemId = spec.id();
            this.translucent = spec.translucentModel();
            if (this.translucent) {
                addRenderLayer(new ArsenalGlassLayer<>(this));
            }
            addRenderLayer(new ArsenalGlowingLayer<>(this));
            if (ArsenalEnergyRenderHelper.isEnergyItem(this.itemId)) {
                addRenderLayer(new EnergyBladeLayer<>(this));
            }
        }

        @Override
        public void renderByItem(ItemStack stack, ItemDisplayContext transformType, PoseStack poseStack,
                                 MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
            if ("stealth_box".equals(this.itemId) && isHandPerspective(transformType)) {
                Player localPlayer = Minecraft.getInstance().player;
                if (localPlayer != null && localPlayer.getItemBySlot(EquipmentSlot.CHEST)
                        .is(ArsenalRegistries.item("stealth_box"))) {
                    return;
                }
            }
            super.renderByItem(stack, transformType, poseStack, bufferSource, packedLight, packedOverlay);
        }

        private static boolean isHandPerspective(ItemDisplayContext ctx) {
            return ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                    || ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                    || ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND
                    || ctx == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        }

        @Override
        public void renderCubesOfBone(PoseStack poseStack, GeoBone bone,
                                      com.mojang.blaze3d.vertex.VertexConsumer buffer,
                                      int packedLight, int packedOverlay, int colour) {
            if (ArsenalEnergyRenderHelper.shouldSkipOpaqueBone(itemId, bone.getName())) {
                return;
            }
            super.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, colour);
        }

        public ItemDisplayContext currentPerspective() {
            return this.renderPerspective;
        }

        @Override
        public RenderType getRenderType(T animatable, ResourceLocation texture,
                                        MultiBufferSource bufferSource, float partialTick) {
            if (translucent && !ArsenalPbrMaterials.isPbrActive()) {
                return RenderType.entityTranslucent(texture);
            }
            return ArsenalPbrMaterials.entityCutout(texture);
        }
    }

    private static final class EnergyBladeLayer<T extends Item & GeoAnimatable> extends GeoRenderLayer<T> {
        private EnergyBladeLayer(Generic3dItemRenderer<T> renderer) {
            super(renderer);
        }

        @Override
        public void renderForBone(PoseStack poseStack, T animatable, GeoBone bone,
                                  RenderType renderType, MultiBufferSource bufferSource,
                                  com.mojang.blaze3d.vertex.VertexConsumer buffer, float partialTick,
                                  int packedLight, int packedOverlay) {
            if (getRenderer() instanceof Generic3dItemRenderer<T> gir) {
                ItemStack stack = gir.getCurrentItemStack();
                ItemDisplayContext ctx = gir.currentPerspective();
                ArsenalEnergyRenderHelper.renderBoneEnergy(poseStack, bufferSource, gir.itemId, bone,
                        stack == null ? ItemStack.EMPTY : stack,
                        ctx == null ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ctx);
            }
        }
    }

    public static final class Wearable3dArmorRenderer extends GeoArmorRenderer<ArsenalArmorItem> {
        private final boolean translucent;
        private final boolean fullBodySuit;

        public Wearable3dArmorRenderer(ArsenalSpec spec) {
            super(ArsenalGeoModels.forSpec(spec));
            this.translucent = spec.translucentModel();
            String id = spec.id();
            this.fullBodySuit = "aaa_exosuit".equals(id)
                    || "powered_suit".equals(id)
                    || "saint_regalia".equals(id)
                    || "dm_wings_rig".equals(id);
            if (this.translucent) {
                addRenderLayer(new ArsenalGlassLayer<>(this));
            }
            addRenderLayer(new ArsenalGlowingLayer<>(this));
        }

        @Override
        protected void applyBoneVisibilityBySlot(EquipmentSlot currentSlot) {
            if (fullBodySuit) {
                setAllVisible(true);
            } else {
                super.applyBoneVisibilityBySlot(currentSlot);
            }
        }

        @Override
        public RenderType getRenderType(ArsenalArmorItem animatable, ResourceLocation texture,
                                        MultiBufferSource bufferSource, float partialTick) {
            if (translucent && !ArsenalPbrMaterials.isPbrActive()) {
                return RenderType.entityTranslucent(texture);
            }
            return ArsenalPbrMaterials.entityCutout(texture);
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static GeoRenderProvider createItemProvider(Item item) {
        final ArsenalSpec spec = resolveSpec(item);
        return new GeoRenderProvider() {
            private BlockEntityWithoutLevelRenderer renderer;

            @Override
            public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
                if (renderer == null) {
                    renderer = new Generic3dItemRenderer(spec);
                }
                return renderer;
            }
        };
    }

    public static GeoRenderProvider createArmorProvider(Item item) {
        final ArsenalSpec spec = resolveSpec(item);
        return new GeoRenderProvider() {
            private BlockEntityWithoutLevelRenderer itemRenderer;
            private Wearable3dArmorRenderer armorRenderer;

            @Override
            public BlockEntityWithoutLevelRenderer getGeoItemRenderer() {
                if (itemRenderer == null) {
                    itemRenderer = new Generic3dItemRenderer<>(spec);
                }
                return itemRenderer;
            }

            @Override
            @SuppressWarnings("removal")
            public <T extends LivingEntity> HumanoidModel<?> getGeoArmorRenderer(
                    T livingEntity, ItemStack itemStack, EquipmentSlot equipmentSlot, HumanoidModel<T> original) {
                if (armorRenderer == null) {
                    armorRenderer = new Wearable3dArmorRenderer(spec);
                }
                armorRenderer.prepForRender(livingEntity, itemStack, equipmentSlot, original);
                return armorRenderer;
            }
        };
    }
}
