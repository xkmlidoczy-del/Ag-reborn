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
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import org.joml.Matrix4f;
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
 * Kamen Rider Zero-One (Rising Hopper) Tokusatsu Henshin, 1st-Person Armored Arm & RISING IMPACT Renderer:
 * 1. Henshin Sequence (0..26 ticks): 3D articulated Mechanical Rising Hopper leaps in a 3-bounce spiral orbit,
 *    vaults onto the chest, and splits into armor plates that snap onto each limb with staggered spring timing
 *    while cross-fading from the player's base skin (zero frame-1 static pop!).
 * 2. First-Person Armored Hand (RenderHandEvent): Renders Zero-One's actual LabPBR 3D carbon-and-lime gauntlet arm.
 * 3. RISING IMPACT Rider Kick (0..22 ticks): Overrides body into an airborne 46-deg diagonal flying Rider Kick pose
 *    with a spinning lime-crimson hopper plasma drill cone around the kicking right leg!
 */
public final class ZeroOneMorphRenderer {
    private static final int HENSHIN_DURATION_TICKS = 26;
    private static final int KICK_POSE_DURATION_TICKS = 22;

    private static final Map<Integer, Boolean> ACTIVE_FORMS = new ConcurrentHashMap<>();
    private static final Map<Integer, Long> HENSHIN_START_TICK = new ConcurrentHashMap<>();
    private static final Map<Integer, Long> KICK_START_TICK = new ConcurrentHashMap<>();
    private static final Map<Integer, Vec3> KICK_DIRECTION = new ConcurrentHashMap<>();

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
        var level = Minecraft.getInstance().level;
        long now = level != null ? level.getGameTime() : 0L;
        if (active) {
            boolean wasActive = Boolean.TRUE.equals(ACTIVE_FORMS.put(entityId, Boolean.TRUE));
            if (!wasActive) {
                HENSHIN_START_TICK.put(entityId, now);
            }
        } else {
            ACTIVE_FORMS.remove(entityId);
            HENSHIN_START_TICK.remove(entityId);
            KICK_START_TICK.remove(entityId);
            KICK_DIRECTION.remove(entityId);
        }
    }

    public static void notifyHenshinCue(Vec3 pos, long gameTime) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        for (Player p : level.players()) {
            if (p.position().distanceToSqr(pos) < 4.5) {
                HENSHIN_START_TICK.put(p.getId(), gameTime);
            }
        }
    }

    public static void notifyRiderKickCue(Vec3 from, Vec3 to, long gameTime) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        Vec3 dir = to.subtract(from);
        Vec3 norm = dir.lengthSqr() > 1e-4 ? dir.normalize() : new Vec3(0, -0.5, 1).normalize();
        for (Player p : level.players()) {
            if (isActive(p.getId()) && p.position().add(0, 1.0, 0).distanceToSqr(from) < 9.0) {
                KICK_START_TICK.put(p.getId(), gameTime);
                KICK_DIRECTION.put(p.getId(), norm);
            }
        }
    }

    public static boolean isActive(int entityId) {
        return Boolean.TRUE.equals(ACTIVE_FORMS.get(entityId));
    }

    public static void clearAll() {
        ACTIVE_FORMS.clear();
        HENSHIN_START_TICK.clear();
        KICK_START_TICK.clear();
        KICK_DIRECTION.clear();
    }

    private static ZeroOneObjectRenderer ensureRenderer() {
        if (renderer == null) {
            renderer = new ZeroOneObjectRenderer();
        }
        return renderer;
    }

    // ==================== FIRST-PERSON ZERO-ONE ARMORED HAND ====================
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        AbstractClientPlayer player = mc.player;
        if (player == null || !isActive(player.getId()) || player.isSpectator() || player.isInvisible()) {
            return;
        }
        if (event.getHand() != InteractionHand.MAIN_HAND || !event.getItemStack().isEmpty()) {
            return;
        }

        ZeroOneObjectRenderer r = ensureRenderer();
        boolean rightMain = player.getMainArm() == HumanoidArm.RIGHT;
        float partial = event.getPartialTick();
        float swing = event.getSwingProgress();
        float equip = event.getEquipProgress();
        float side = rightMain ? 1.0f : -1.0f;

        PoseStack ps = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        int light = event.getPackedLight();

        float sqrtSwing = Mth.sqrt(swing);
        float swingSin = Mth.sin(swing * (float) Math.PI);
        float swingSqrtSin = Mth.sin(sqrtSwing * (float) Math.PI);

        ps.pushPose();
        ps.translate(side * (0.56f - 0.18f * swingSqrtSin), -0.54f - 0.45f * equip + 0.16f * swingSin, -0.74f - 0.18f * swingSqrtSin);
        ps.mulPose(Axis.YP.rotationDegrees(side * (42.0f - 24.0f * swingSqrtSin)));
        ps.mulPose(Axis.ZP.rotationDegrees(side * (-18.0f + 15.0f * swingSin)));
        ps.mulPose(Axis.XP.rotationDegrees(-62.0f - 36.0f * swingSqrtSin));
        ps.scale(0.92f, 0.92f, 0.92f);
        // Align arm shoulder pivot (+-5/16, 22/16, 0) cleanly to wrist camera origin
        ps.translate(side * (5.0f / 16.0f), -1.18f, 0.0f);

        ANIMATABLE.currentTick = player.tickCount + partial;
        r.firstPersonBoneFilter = rightMain ? "rightArm" : "leftArm";
        r.henshinAge = 999.0f;
        r.kickAge = -1.0f;
        r.currentPlayerModel = null;
        r.currentOverlay = OverlayTexture.NO_OVERLAY;

        RenderType rt = r.getRenderType(ANIMATABLE, TEX_LOC, buffers, partial);
        r.render(ps, ANIMATABLE, buffers, rt, buffers.getBuffer(rt), light, partial);
        r.firstPersonBoneFilter = null;
        ps.popPose();

        event.setCanceled(true);
    }

    // ==================== THIRD-PERSON MORPH, MECHANICAL HOPPER & RIDER KICK ====================
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        if (!isActive(player.getId()) || player.isSpectator() || player.isInvisible()
                || !(player instanceof AbstractClientPlayer clientPlayer)) {
            return;
        }

        ZeroOneObjectRenderer r = ensureRenderer();
        float partialTick = event.getPartialTick();
        long now = player.level().getGameTime();

        Long hStart = HENSHIN_START_TICK.get(player.getId());
        float henshinAge = hStart != null ? ((now - hStart) + partialTick) : 999.0f;
        if (henshinAge < 0.0f) henshinAge = 999.0f;

        Long kStart = KICK_START_TICK.get(player.getId());
        float kickAge = kStart != null ? ((now - kStart) + partialTick) : -1.0f;
        if (kickAge > KICK_POSE_DURATION_TICKS) kickAge = -1.0f;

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

        // RISING IMPACT Flying Rider Kick Full-Body Pose Override!
        if (kickAge >= 0.0f) {
            float kEnv = kickAge < 3.0f ? (kickAge / 3.0f) : (kickAge > 17.0f ? (22.0f - kickAge) / 5.0f : 1.0f);
            kEnv = Mth.clamp(kEnv, 0.0f, 1.0f);
            playerModel.head.xRot = Mth.lerp(kEnv, playerModel.head.xRot, -0.38f);
            playerModel.head.yRot = Mth.lerp(kEnv, playerModel.head.yRot, 0.12f);
            playerModel.body.xRot = Mth.lerp(kEnv, playerModel.body.xRot, 0.22f);
            // Right leg extended straight forward along kick axis; Left leg tucked sharply at hip!
            playerModel.rightLeg.xRot = Mth.lerp(kEnv, playerModel.rightLeg.xRot, -0.78f);
            playerModel.rightLeg.yRot = Mth.lerp(kEnv, playerModel.rightLeg.yRot, -0.08f);
            playerModel.rightLeg.zRot = Mth.lerp(kEnv, playerModel.rightLeg.zRot, 0.06f);
            playerModel.leftLeg.xRot = Mth.lerp(kEnv, playerModel.leftLeg.xRot, 0.95f);
            playerModel.leftLeg.zRot = Mth.lerp(kEnv, playerModel.leftLeg.zRot, -0.22f);
            // Dynamic Kamen Rider swept counterbalance arms!
            playerModel.rightArm.xRot = Mth.lerp(kEnv, playerModel.rightArm.xRot, 0.85f);
            playerModel.rightArm.zRot = Mth.lerp(kEnv, playerModel.rightArm.zRot, 0.55f);
            playerModel.leftArm.xRot = Mth.lerp(kEnv, playerModel.leftArm.xRot, -1.15f);
            playerModel.leftArm.zRot = Mth.lerp(kEnv, playerModel.leftArm.zRot, -0.45f);
        }

        ANIMATABLE.currentTick = ageInTicks;
        r.currentPlayerModel = playerModel;
        r.currentOverlay = LivingEntityRenderer.getOverlayCoords(player, 0.0f);
        r.henshinAge = henshinAge;
        r.kickAge = kickAge;
        r.firstPersonBoneFilter = null;

        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        int packedLight = event.getPackedLight();

        poseStack.pushPose();
        if (kickAge >= 0.0f) {
            Vec3 kd = KICK_DIRECTION.get(player.getId());
            float kickYaw = kd != null ? (float) Math.toDegrees(Math.atan2(-kd.x, kd.z)) : bodyYaw;
            float kEnv = Mth.clamp(kickAge < 3.0f ? kickAge / 3.0f : (kickAge > 18.0f ? (22.0f - kickAge) / 4.0f : 1.0f), 0.0f, 1.0f);
            poseStack.translate(0.0f, 0.85f * kEnv, 0.0f);
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - Mth.rotLerp(kEnv, bodyYaw, kickYaw)));
            poseStack.mulPose(Axis.XP.rotationDegrees(-44.0f * kEnv));
            poseStack.mulPose(Axis.ZP.rotationDegrees(12.0f * kEnv));
            poseStack.translate(0.0f, -0.85f * kEnv, 0.0f);
        } else {
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - bodyYaw));
        }
        poseStack.scale(0.9375f, 0.9375f, 0.9375f);

        RenderType renderType = r.getRenderType(ANIMATABLE, TEX_LOC, buffers, partialTick);
        r.render(poseStack, ANIMATABLE, buffers, renderType, buffers.getBuffer(renderType), packedLight, partialTick);

        // Stage 1: 3D Articulated Mechanical Rising Hopper leaping around player & snapping onto chest!
        if (henshinAge < 22.0f) {
            renderMechanicalRisingHopper(poseStack, buffers, henshinAge);
        }

        // Stage 3: Spinning Hopper Bio-Electric Plasma Drill Vortex wrapped around kicking right leg!
        if (kickAge >= 0.0f) {
            renderRiderKickLegVortex(poseStack, buffers, ageInTicks);
        }

        boolean cancelBasePlayer = henshinAge >= 19.0f;
        if (cancelBasePlayer && (!rightStack.isEmpty() || !leftStack.isEmpty())) {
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
        r.currentPlayerModel = null;
        if (cancelBasePlayer) {
            event.setCanceled(true);
        }
    }

    /**
     * Renders a multi-part 3D articulated Cyber-Lime Mechanical Grasshopper (Rising Hopper)
     * executing 3 energetic parabolic leaps in a tightening spiral around the player before snapping onto the chest!
     */
    private static void renderMechanicalRisingHopper(PoseStack ps, MultiBufferSource buffers, float age) {
        float t = Mth.clamp(age / 21.0f, 0.0f, 1.0f);
        double orbitAng;
        double rad;
        double y;
        float legSpring;
        if (age < 16.5f) {
            // 3 energetic parabolic hopper leaps orbiting inward around the player
            float hopPhase = (age / 5.5f);
            float sub = hopPhase - Mth.floor(hopPhase);
            legSpring = Mth.sin(sub * (float) Math.PI);
            orbitAng = age * 0.42;
            rad = Mth.lerp(age / 16.5f, 1.85f, 0.95f);
            y = 0.25 + legSpring * 1.35 + (age / 16.5f) * 0.55;
        } else {
            // Final vault directly onto player's chest & helmet (16.5 -> 21.5 ticks) where it splits into armor plates!
            float p = (age - 16.5f) / 5.0f;
            legSpring = 1.0f - p;
            orbitAng = 16.5 * 0.42 * (1.0 - p);
            rad = Mth.lerp(p, 0.95f, 0.22f);
            y = Mth.lerp(p, 1.45f, 1.25f);
        }

        double hx = Math.sin(orbitAng) * rad;
        double hz = -Math.cos(orbitAng) * rad;
        float facingYaw = (float) Math.toDegrees(orbitAng) + (age < 16.5f ? 75.0f : 180.0f);
        float alpha = age > 18.5f ? Mth.clamp((21.5f - age) / 3.0f, 0.05f, 1.0f) : 0.95f;
        float sc = age > 18.0f ? (1.0f + (age - 18.0f) * 0.12f) : 1.0f;

        ps.pushPose();
        ps.translate(hx, y, hz);
        ps.mulPose(Axis.YP.rotationDegrees(facingYaw));
        ps.mulPose(Axis.XP.rotationDegrees(legSpring * -22.0f));
        ps.scale(sc, sc, sc);

        Matrix4f mat = ps.last().pose();
        VertexConsumer addVc = buffers.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer());
        VertexConsumer trVc = buffers.getBuffer(ArsenalWorldVfxRenderer.pureTranslucentLayer());

        int lime = 0xD8FF18;
        int cyan = 0x28F0FF;
        int crimson = 0xFF1E42;
        int dark = 0x162218;

        // Thorax & segmented cyber-abdomen
        ArsenalWorldVfxRenderer.emitFlowCylinder(trVc, mat, new Vec3(0, 0, -0.22), new Vec3(0, 0.04, 0.18), 0.17f, 0.14f, 8, dark, alpha);
        ArsenalWorldVfxRenderer.emitFlowCylinder(addVc, mat, new Vec3(0, 0.02, -0.20), new Vec3(0, 0.06, 0.16), 0.15f, 0.12f, 8, lime, alpha);
        ArsenalWorldVfxRenderer.emitFlowCylinder(addVc, mat, new Vec3(0, 0.04, 0.16), new Vec3(0, -0.02, 0.56), 0.13f, 0.04f, 8, lime, alpha * 0.9f);
        // Faceted Hopper Head + Crimson Compound Eyes + V-Antennae
        ArsenalWorldVfxRenderer.emitFlowCylinder(addVc, mat, new Vec3(0, 0.08, -0.38), new Vec3(0, 0.02, -0.18), 0.09f, 0.14f, 8, lime, alpha);
        ArsenalWorldVfxRenderer.emitFlowCylinder(addVc, mat, new Vec3(-0.09, 0.10, -0.32), new Vec3(-0.09, 0.10, -0.23), 0.045f, 0.045f, 6, crimson, alpha);
        ArsenalWorldVfxRenderer.emitFlowCylinder(addVc, mat, new Vec3( 0.09, 0.10, -0.32), new Vec3( 0.09, 0.10, -0.23), 0.045f, 0.045f, 6, crimson, alpha);
        ArsenalWorldVfxRenderer.emitFlowCylinder(addVc, mat, new Vec3(-0.05, 0.14, -0.34), new Vec3(-0.19, 0.42, -0.52), 0.022f, 0.008f, 6, lime, alpha);
        ArsenalWorldVfxRenderer.emitFlowCylinder(addVc, mat, new Vec3( 0.05, 0.14, -0.34), new Vec3( 0.19, 0.42, -0.52), 0.022f, 0.008f, 6, lime, alpha);

        // Powerful spring-loaded Hind Jumping Femurs & Tibiae (extend dynamically during leap!)
        double kneeY = 0.28 - 0.14 * legSpring;
        double footY = -0.18 - 0.24 * legSpring;
        double footZ = 0.22 + 0.34 * legSpring;
        for (int sgn : new int[]{-1, 1}) {
            Vec3 hip = new Vec3(sgn * 0.15, 0.02, 0.04);
            Vec3 knee = new Vec3(sgn * 0.25, kneeY, 0.26);
            Vec3 ankle = new Vec3(sgn * 0.22, footY, footZ);
            ArsenalWorldVfxRenderer.emitFlowCylinder(addVc, mat, hip, knee, 0.065f, 0.045f, 8, lime, alpha);
            ArsenalWorldVfxRenderer.emitFlowCylinder(addVc, mat, knee, ankle, 0.040f, 0.018f, 8, cyan, alpha);
            // Forelegs
            ArsenalWorldVfxRenderer.emitFlowCylinder(addVc, mat, new Vec3(sgn * 0.12, -0.02, -0.16), new Vec3(sgn * 0.22, -0.20, -0.28), 0.028f, 0.014f, 6, lime, alpha * 0.85f);
            // Flared cyber-wings when airborne
            if (legSpring > 0.15f) {
                Vec3 wingBase = new Vec3(sgn * 0.10, 0.12, -0.08);
                Vec3 wingTip = new Vec3(sgn * (0.48 + 0.22 * legSpring), 0.32 + 0.18 * legSpring, 0.38);
                ArsenalWorldVfxRenderer.emitFlowCylinder(addVc, mat, wingBase, wingTip, 0.085f, 0.022f, 6, cyan, alpha * 0.72f);
            }
        }
        ps.popPose();
    }

    /** Spinning bio-electric Hopper plasma drill & shock rings around the extended right kicking leg. */
    private static void renderRiderKickLegVortex(PoseStack ps, MultiBufferSource buffers, float time) {
        ps.pushPose();
        Matrix4f mat = ps.last().pose();
        Vec3 hip = new Vec3(-0.14, 0.78, -0.05);
        Vec3 bootTip = new Vec3(-0.16, 0.42, -1.18);
        VertexConsumer addVc = buffers.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer());
        ArsenalWorldVfxRenderer.emitHelicalRibbon(addVc, mat, hip, bootTip, 0.32f, 0.09f, 2.8f, 24, time * 0.75f, 0xD8FF18, 0.92f);
        ArsenalWorldVfxRenderer.emitHelicalRibbon(addVc, mat, hip, bootTip, 0.24f, 0.06f, -2.5f, 22, -time * 0.85f, 0xFF1E42, 0.86f);
        ArsenalWorldVfxRenderer.emitFlowCylinder(addVc, mat, hip.lerp(bootTip, 0.35), bootTip.add(0, -0.1, -0.25), 0.26f, 0.04f, 14, 0xE8FF38, 0.78f);
        ps.popPose();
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
        private float henshinAge = 999.0f;
        private float kickAge = -1.0f;
        private String firstPersonBoneFilter = null;

        private ZeroOneObjectRenderer() {
            super(new ZeroOneGeoModel());
            addRenderLayer(new ArsenalGlassLayer<>(this));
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
            this.animatable = animatable;
            this.objectRenderTranslations = new Matrix4f(poseStack.last().pose());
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
            String bname = bone.getName();

            // 1st-person arm isolation: render only root -> chosen arm bone (& its children)
            if (firstPersonBoneFilter != null) {
                boolean isRoot = "root".equals(bname);
                if (!isRoot && !firstPersonBoneFilter.equals(bname) && !isDescendantOf(bone, firstPersonBoneFilter)) {
                    return;
                }
                bone.setRotX(0f);
                bone.setRotY(0f);
                bone.setRotZ(0f);
                bone.updatePosition(0f, 0f, 0f);
                bone.updateScale(1f, 1f, 1f);
            } else if (currentPlayerModel != null) {
                applyBoneFromPlayerModel(currentPlayerModel, bone);
            }

            // Staggered Armor Snap-On Kinematics during Henshin (0..25 ticks)
            int renderLight = packedLight;
            int renderColour = colour;
            if (firstPersonBoneFilter == null && henshinAge < HENSHIN_DURATION_TICKS) {
                float[] snap = computeBoneSnapProgress(bname, henshinAge);
                if (snap != null) {
                    float prog = snap[0];
                    if (prog <= 0.01f) {
                        return; // Armor plate hasn't materialized from Zea yet!
                    }
                    float inv = (1.0f - prog) * (1.0f - prog);
                    bone.updatePosition(
                            bone.getPosX() + snap[1] * inv,
                            bone.getPosY() + snap[2] * inv,
                            bone.getPosZ() + snap[3] * inv
                    );
                    float sc = prog < 0.85f ? (0.72f + 0.34f * (prog / 0.85f)) : (1.06f - 0.06f * ((prog - 0.85f) / 0.15f));
                    bone.updateScale(sc, sc, sc);
                    if (prog < 0.92f) {
                        renderLight = LightTexture.FULL_BRIGHT;
                        // Subtle cyber-lime tint flash as the armor locks into place
                        renderColour = 0xFFE8FF98;
                    }
                }
            } else {
                bone.updateScale(1f, 1f, 1f);
            }

            super.renderRecursively(poseStack, animatable, bone, renderType, bufferSource, buffer,
                    isReRender, partialTick, renderLight, packedOverlay, renderColour);
        }

        private static boolean isDescendantOf(GeoBone bone, String targetParent) {
            GeoBone p = bone.getParent();
            while (p != null) {
                if (targetParent.equals(p.getName())) return true;
                p = p.getParent();
            }
            return false;
        }

        /** Returns [progress(0..1), startOffsetX_px, startOffsetY_px, startOffsetZ_px] for staggered armor snap-on. */
        private static float[] computeBoneSnapProgress(String boneName, float age) {
            return switch (boneName) {
                case "body" -> new float[]{Mth.clamp((age - 3.0f) / 6.5f, 0f, 1f), 0f, 0f, -6.5f};
                case "rightLeg" -> new float[]{Mth.clamp((age - 7.5f) / 6.5f, 0f, 1f), -5.5f, -3.0f, -4.0f};
                case "leftLeg" -> new float[]{Mth.clamp((age - 8.5f) / 6.5f, 0f, 1f), 5.5f, -3.0f, -4.0f};
                case "rightArm" -> new float[]{Mth.clamp((age - 12.0f) / 6.5f, 0f, 1f), -7.5f, 3.5f, -3.5f};
                case "leftArm" -> new float[]{Mth.clamp((age - 13.0f) / 6.5f, 0f, 1f), 7.5f, 3.5f, -3.5f};
                case "head" -> new float[]{Mth.clamp((age - 16.5f) / 7.0f, 0f, 1f), 0f, 9.5f, -5.0f};
                default -> null;
            };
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
                default -> {}
            }
        }
    }
}
