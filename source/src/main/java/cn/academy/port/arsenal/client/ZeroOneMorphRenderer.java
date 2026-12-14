package cn.academy.port.arsenal.client;

import cn.academy.port.arsenal.ArsenalPayloads;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoObjectRenderer;
import software.bernie.geckolib.util.GeckoLibUtil;
import software.bernie.geckolib.util.RenderUtil;

/**
 * Replaces the vanilla player mesh with the sleek 3D-skin Kamen Rider Zero-One (Rising Hopper)
 * morph model while Henshin is active via the Hiden Zero-One Driver launcher item.
 */
public final class ZeroOneMorphRenderer {
    private static final Map<Integer, Boolean> ACTIVE_FORMS = new ConcurrentHashMap<>();

    private static final ResourceLocation GEO_LOC =
            ResourceLocation.fromNamespaceAndPath("academy", "geo/arsenal/zeroone_rider_form.geo.json");
    private static final ResourceLocation TEX_LOC =
            ResourceLocation.fromNamespaceAndPath("academy", "textures/arsenal/phase999/zeroone_rider_form.png");
    private static final ResourceLocation ANIM_LOC =
            ResourceLocation.fromNamespaceAndPath("academy", "animations/arsenal/zeroone_rider_form.animation.json");

    private static final FormAnimatable ANIMATABLE = new FormAnimatable();
    private static ZeroOneObjectRenderer renderer;

    private ZeroOneMorphRenderer() {}

    public static void onSync(ArsenalPayloads.RiderFormSync sync) {
        onSync(sync.entityId(), sync.active());
    }

    public static void onSync(int entityId, boolean active) {
        if (active) {
            ACTIVE_FORMS.put(entityId, Boolean.TRUE);
        } else {
            ACTIVE_FORMS.remove(entityId);
        }
    }

    public static boolean isActive(int entityId) {
        return Boolean.TRUE.equals(ACTIVE_FORMS.get(entityId));
    }

    public static void clearAll() {
        ACTIVE_FORMS.clear();
    }

    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        if (!isActive(player.getId()) || player.isSpectator() || player.isInvisible()
                || !(player instanceof AbstractClientPlayer clientPlayer)) {
            return;
        }

        if (renderer == null) {
            renderer = new ZeroOneObjectRenderer();
        }

        float partialTick = event.getPartialTick();
        float bodyYaw = Mth.rotLerp(partialTick, player.yBodyRotO, player.yBodyRot);
        float headYaw = Mth.rotLerp(partialTick, player.yHeadRotO, player.yHeadRot);
        float netHeadYaw = Mth.wrapDegrees(headYaw - bodyYaw);
        float headPitch = Mth.lerp(partialTick, player.xRotO, player.getXRot());
        float ageInTicks = player.tickCount + partialTick;
        float walkPos = player.walkAnimation.position(partialTick);
        float walkSpeed = Math.min(1.0f, player.walkAnimation.speed(partialTick));

        PlayerModel<AbstractClientPlayer> playerModel = event.getRenderer().getModel();
        playerModel.attackTime = player.getAttackAnim(partialTick);
        playerModel.riding = player.isPassenger();
        playerModel.crouching = player.isCrouching();
        playerModel.young = false;

        HumanoidArm mainArm = clientPlayer.getMainArm();
        ItemStack rightStack = mainArm == HumanoidArm.RIGHT ? clientPlayer.getMainHandItem() : clientPlayer.getOffhandItem();
        ItemStack leftStack = mainArm == HumanoidArm.RIGHT ? clientPlayer.getOffhandItem() : clientPlayer.getMainHandItem();
        playerModel.rightArmPose = rightStack.isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
        playerModel.leftArmPose = leftStack.isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
        playerModel.setupAnim(clientPlayer, walkPos, walkSpeed, ageInTicks, netHeadYaw, headPitch);

        ANIMATABLE.currentTick = ageInTicks;
        renderer.currentPlayerModel = playerModel;
        renderer.currentOverlay = LivingEntityRenderer.getOverlayCoords(player, 0.0f);

        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        int packedLight = event.getPackedLight();

        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - bodyYaw));
        poseStack.scale(0.9375f, 0.9375f, 0.9375f);

        RenderType renderType = renderer.getRenderType(ANIMATABLE, TEX_LOC, buffers, partialTick);
        VertexConsumer vc = buffers.getBuffer(renderType);
        renderer.render(poseStack, ANIMATABLE, buffers, renderType, vc, packedLight, partialTick);

        if (!rightStack.isEmpty() || !leftStack.isEmpty()) {
            poseStack.pushPose();
            poseStack.scale(-1.0f, -1.0f, 1.0f);
            poseStack.translate(0.0f, -1.501f, 0.0f);
            renderHeldArmItem(player, playerModel.rightArm, HumanoidArm.RIGHT, rightStack,
                    ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, poseStack, buffers, packedLight);
            renderHeldArmItem(player, playerModel.leftArm, HumanoidArm.LEFT, leftStack,
                    ItemDisplayContext.THIRD_PERSON_LEFT_HAND, poseStack, buffers, packedLight);
            poseStack.popPose();
        }

        poseStack.popPose();
        renderer.currentPlayerModel = null;
        event.setCanceled(true);
    }

    private static void renderHeldArmItem(Player player, ModelPart armPart, HumanoidArm arm, ItemStack stack,
                                          ItemDisplayContext ctx, PoseStack poseStack,
                                          MultiBufferSource buffers, int packedLight) {
        if (stack.isEmpty()) return;
        poseStack.pushPose();
        armPart.translateAndRotate(poseStack);
        poseStack.mulPose(Axis.XP.rotationDegrees(-90.0f));
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0f));
        boolean isLeft = arm == HumanoidArm.LEFT;
        poseStack.translate((isLeft ? -1.0f : 1.0f) / 16.0f, 0.125f, -0.625f);
        Minecraft.getInstance().getEntityRenderDispatcher().getItemInHandRenderer()
                .renderItem(player, stack, ctx, isLeft, poseStack, buffers, packedLight);
        poseStack.popPose();
    }

    private static final class FormAnimatable implements GeoAnimatable {
        private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
        private double currentTick;

        @Override
        public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
            controllers.add(new AnimationController<>(this, "idle", 0, state ->
                    state.setAndContinue(RawAnimation.begin().thenLoop("idle"))));
        }

        @Override
        public AnimatableInstanceCache getAnimatableInstanceCache() {
            return cache;
        }

        @Override
        public double getTick(Object object) {
            return currentTick;
        }
    }

    private static final class ZeroOneGeoModel extends GeoModel<FormAnimatable> {
        @Override
        public ResourceLocation getModelResource(FormAnimatable animatable) {
            return GEO_LOC;
        }

        @Override
        public ResourceLocation getTextureResource(FormAnimatable animatable) {
            return TEX_LOC;
        }

        @Override
        public ResourceLocation getAnimationResource(FormAnimatable animatable) {
            return ANIM_LOC;
        }
    }

    private static final class ZeroOneObjectRenderer extends GeoObjectRenderer<FormAnimatable> {
        private PlayerModel<AbstractClientPlayer> currentPlayerModel;
        private int currentOverlay = OverlayTexture.NO_OVERLAY;

        private ZeroOneObjectRenderer() {
            super(new ZeroOneGeoModel());
            addRenderLayer(new ArsenalGlowingLayer<>(this));
        }

        @Override
        public RenderType getRenderType(FormAnimatable animatable, ResourceLocation texture,
                                        MultiBufferSource bufferSource, float partialTick) {
            return ArsenalPbrMaterials.entityCutout(texture);
        }

        @Override
        public int getPackedOverlay(FormAnimatable animatable, float u, float partialTick) {
            return currentOverlay;
        }

        @Override
        public void preRender(PoseStack poseStack, FormAnimatable animatable, BakedGeoModel model,
                              MultiBufferSource bufferSource, VertexConsumer buffer, boolean isReRender,
                              float partialTick, int packedLight, int packedOverlay, int colour) {
            // Skip GeoObjectRenderer's default (0.5, 0.51, 0.5) block centering offset so feet sit at (0, 0, 0).
            this.animatable = animatable;
            this.objectRenderTranslations = new org.joml.Matrix4f(poseStack.last().pose());
            if (!isReRender) {
                scaleModelForRender(this.scaleWidth, this.scaleHeight, poseStack, animatable, model,
                        false, partialTick, packedLight, packedOverlay);
            }
        }

        @Override
        public void renderRecursively(PoseStack poseStack, FormAnimatable animatable, GeoBone bone,
                                      RenderType renderType, MultiBufferSource bufferSource,
                                      VertexConsumer buffer, boolean isReRender, float partialTick,
                                      int packedLight, int packedOverlay, int colour) {
            if (currentPlayerModel != null) {
                applyBoneFromPlayerModel(currentPlayerModel, bone);
            }
            super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
                    isReRender, partialTick, packedLight, packedOverlay, colour);
        }

        private static void applyBoneFromPlayerModel(PlayerModel<AbstractClientPlayer> pm, GeoBone bone) {
            switch (bone.getName()) {
                case "head" -> {
                    RenderUtil.matchModelPartRot(pm.head, bone);
                    bone.updatePosition(pm.head.x, -pm.head.y, pm.head.z);
                }
                case "body" -> {
                    RenderUtil.matchModelPartRot(pm.body, bone);
                    bone.updatePosition(pm.body.x, -pm.body.y, pm.body.z);
                }
                case "rightArm" -> {
                    RenderUtil.matchModelPartRot(pm.rightArm, bone);
                    bone.updatePosition(pm.rightArm.x + 5.0f, 2.0f - pm.rightArm.y, pm.rightArm.z);
                }
                case "leftArm" -> {
                    RenderUtil.matchModelPartRot(pm.leftArm, bone);
                    bone.updatePosition(pm.leftArm.x - 5.0f, 2.0f - pm.leftArm.y, pm.leftArm.z);
                }
                case "rightLeg" -> {
                    RenderUtil.matchModelPartRot(pm.rightLeg, bone);
                    bone.updatePosition(pm.rightLeg.x + 2.0f, 12.0f - pm.rightLeg.y, pm.rightLeg.z);
                }
                case "leftLeg" -> {
                    RenderUtil.matchModelPartRot(pm.leftLeg, bone);
                    bone.updatePosition(pm.leftLeg.x - 2.0f, 12.0f - pm.leftLeg.y, pm.leftLeg.z);
                }
                default -> {
                    // Child bones (e.g. driverKey) inherit parent transforms + GeckoLib idle keyframes.
                }
            }
        }
    }
}
