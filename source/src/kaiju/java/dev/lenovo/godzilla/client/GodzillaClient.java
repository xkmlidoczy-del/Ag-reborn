package dev.lenovo.godzilla.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import dev.lenovo.godzilla.GodzillaMod;
import dev.lenovo.godzilla.entity.GodzillaEntity;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.slf4j.Logger;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;

/**
 * Voxel/Box-Model renderer for Godzilla preserving full procedural secondary motion,
 * bidirectional heavy turn torso-lead & tail whip inertia, dynamic emissive bloom layers,
 * and synced cinematic breath/shockwave VFX.
 */
@EventBusSubscriber(modid = GodzillaMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class GodzillaClient {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ResourceLocation BOX_GEO = ResourceLocation.fromNamespaceAndPath(
            GodzillaMod.MOD_ID, "geo/godzilla.box.geo.json");
    private static final ResourceLocation BOX_TEX = ResourceLocation.fromNamespaceAndPath(
            GodzillaMod.MOD_ID, "textures/entity/godzilla_box.png");
    private static final ResourceLocation BOX_EMISSIVE_TEX = ResourceLocation.fromNamespaceAndPath(
            GodzillaMod.MOD_ID, "textures/entity/godzilla_box_emissive.png");
    private static final ResourceLocation BOX_ANIM = ResourceLocation.fromNamespaceAndPath(
            GodzillaMod.MOD_ID, "animations/godzilla.tripo.animation.json");

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(GodzillaMod.GODZILLA.get(), BoxGodzillaRenderer::new);
        LOGGER.info("GODZILLA_RENDERER_ACTIVE mode=box model={} texture={} emissive={} animations={}",
                BOX_GEO.getPath(), BOX_TEX.getPath(), BOX_EMISSIVE_TEX.getPath(), BOX_ANIM.getPath());
    }

    private static final class BoxGodzillaModel extends GeoModel<GodzillaEntity> {
        private final Map<GodzillaEntity, float[]> smoothLook = Collections.synchronizedMap(new WeakHashMap<>());

        @Override
        public ResourceLocation getModelResource(GodzillaEntity entity) {
            return BOX_GEO;
        }

        @Override
        public ResourceLocation getTextureResource(GodzillaEntity entity) {
            return BOX_TEX;
        }

        @Override
        public ResourceLocation getAnimationResource(GodzillaEntity entity) {
            return BOX_ANIM;
        }

        @Override
        public void setCustomAnimations(GodzillaEntity entity, long instanceId, AnimationState<GodzillaEntity> animationState) {
            super.setCustomAnimations(entity, instanceId, animationState);
            EntityModelData data = animationState.getData(DataTickets.ENTITY_MODEL_DATA);
            if (data == null) return;

            String act = entity.activeVfxAction();
            boolean isTurnClip = "turn".equals(act) && entity.activeVfxTick() > 0;
            boolean castingSkill = !act.isEmpty() && entity.activeVfxTick() > 0 && !isTurnClip;
            boolean allowLook = !entity.isNoAi() && !castingSkill;

            float targetYaw = 0.0F;
            float targetPitch = 0.0F;
            if (allowLook) {
                float rawYaw = data.netHeadYaw();
                if (Math.abs(rawYaw) <= 85.0F) {
                    targetYaw = Mth.clamp(rawYaw, -34.0F, 34.0F);
                    targetPitch = Mth.clamp(data.headPitch(), -20.0F, 20.0F);
                }
            }
            // Preserve live yaw velocity across both continuous HeavyGroundMoveControl pivots and triggered turn clips
            float rawTurnVel = (!entity.isNoAi() && !castingSkill)
                    ? Mth.clamp(Mth.wrapDegrees(entity.yBodyRot - entity.yBodyRotO), -9.0F, 9.0F)
                    : 0.0F;

            float[] state = smoothLook.computeIfAbsent(entity, k -> new float[3]);
            state[0] = Mth.lerp(0.16F, state[0], targetYaw);
            state[1] = Mth.lerp(0.16F, state[1], targetPitch);
            state[2] = Mth.lerp(0.18F, state[2], rawTurnVel);

            float yawRad = (float) Math.toRadians(state[0]);
            float pitchRad = (float) Math.toRadians(state[1]);
            var proc = getAnimationProcessor();

            if (Math.abs(yawRad) > 0.001F || Math.abs(pitchRad) > 0.001F) {
                for (String nb : new String[]{"neck_01", "neck_02", "neck_03", "head"}) {
                    var b = proc.getBone(nb);
                    if (b == null) continue;
                    float w = "head".equals(nb) ? 0.38F : 0.20F;
                    b.setRotY(b.getRotY() + Mth.clamp(yawRad * w, -0.42F, 0.42F));
                    b.setRotX(b.getRotX() + Mth.clamp(-pitchRad * w, -0.36F, 0.36F));
                }
            }

            // Heavy upper-torso lean/lead into the turn + progressive 10-bone tail centrifugal drag
            if (Math.abs(state[2]) > 0.03F) {
                var chest = proc.getBone("chest");
                if (chest != null) {
                    float torsoLeadY = (float) Math.toRadians(state[2] * 1.15F);
                    float torsoBankZ = (float) Math.toRadians(-state[2] * 0.90F);
                    chest.setRotY(chest.getRotY() + Mth.clamp(torsoLeadY, -0.15F, 0.15F));
                    chest.setRotZ(chest.getRotZ() + Mth.clamp(torsoBankZ, -0.11F, 0.11F));
                }
            }
            if (isTurnClip && entity.activeTurnSign() < 0.0F) {
                // Mirror-bias upper torso & neck lead when executing a negative-signed pivot turn
                var chest = proc.getBone("chest");
                if (chest != null) {
                    chest.setRotY(chest.getRotY() + 0.18F);
                }
            }

            float turnLagRad = (float) Math.toRadians(-state[2] * 1.85F);
            if (Math.abs(turnLagRad) > 0.001F) {
                for (int t = 1; t <= 10; t++) {
                    var tb = proc.getBone("tail_" + (t < 10 ? "0" + t : t));
                    if (tb != null) {
                        tb.setRotY(tb.getRotY() + Mth.clamp(turnLagRad * (0.055F + t * 0.015F), -0.30F, 0.30F));
                    }
                }
            }

            if (!animationState.isMoving() && !castingSkill && !isTurnClip && Math.abs(state[2]) <= 0.15F) {
                var chest = proc.getBone("chest");
                if (chest != null) {
                    float breath = Mth.sin((float) animationState.getAnimationTick() * 0.09F) * 0.022F;
                    chest.setRotX(chest.getRotX() + breath);
                }
                for (int t = 4; t <= 10; t++) {
                    var tb = proc.getBone("tail_" + (t < 10 ? "0" + t : t));
                    if (tb != null) {
                        float sway = Mth.sin((float) animationState.getAnimationTick() * 0.065F - t * 0.38F) * 0.014F;
                        tb.setRotY(tb.getRotY() + sway);
                    }
                }
            }
        }
    }

    private static final class BoxGodzillaRenderer extends GeoEntityRenderer<GodzillaEntity> {
        private final Map<String, Vector3f> socketRestMc = new HashMap<>();
        private final Matrix4f headPose = new Matrix4f();
        private final Matrix4f jawPose = new Matrix4f();
        private final Matrix4f chestPose = new Matrix4f();
        private final Matrix4f tailPose = new Matrix4f();
        private final Matrix4f footLPose = new Matrix4f();
        private final Matrix4f footRPose = new Matrix4f();
        private final Matrix4f[] platePoses = new Matrix4f[7];
        private final Matrix4f invPoseStack = new Matrix4f();
        private final Vector3f[] vfxSingleSockets = new Vector3f[]{new Vector3f()};
        private final Vector3f[] vfxSingleDirs = new Vector3f[]{new Vector3f()};
        private final Vector3f[] vfxChargeSockets = new Vector3f[8];
        private final Vector3f tmpHeadMouth = new Vector3f();
        private final Vector3f tmpJawMouth = new Vector3f();
        private boolean mainPass;
        private BakedGeoModel indexedModel;

        private BoxGodzillaRenderer(EntityRendererProvider.Context context) {
            super(context, new BoxGodzillaModel());
            this.shadowRadius = 7.0F;
            for (int i = 0; i < 7; i++) {
                this.platePoses[i] = new Matrix4f();
            }
            for (int i = 0; i < 8; i++) {
                this.vfxChargeSockets[i] = new Vector3f();
            }
            this.addRenderLayer(new BoxEmissiveLayer(this));
        }

        @Override
        public RenderType getRenderType(GodzillaEntity animatable, ResourceLocation texture,
                                        MultiBufferSource bufferSource, float partialTick) {
            return KaijuBoxRenderType.of("godzilla", texture);
        }

        @Override
        public boolean shouldRender(GodzillaEntity entity, Frustum frustum, double x, double y, double z) {
            return entity.shouldRender(x, y, z) && (entity.noCulling
                    || frustum.isVisible(entity.getBoundingBox().inflate(18.0D, 8.0D, 18.0D)));
        }

        @Override
        public void preRender(PoseStack poseStack, GodzillaEntity entity, BakedGeoModel model,
                              MultiBufferSource buffers, VertexConsumer buffer, boolean isReRender,
                              float partialTick, int packedLight, int packedOverlay,
                              int packedColor) {
            super.preRender(poseStack, entity, model, buffers, buffer, isReRender, partialTick,
                    packedLight, packedOverlay, packedColor);
            this.mainPass = !isReRender;
            if (this.mainPass) {
                String act = entity.activeVfxAction();
                if (entity.activeVfxTick() > 0 && !act.isEmpty()) {
                    int eRgb = KaijuMaterialProfile.of("godzilla").energyRgb();
                    if ("atomic_breath".equals(act)) {
                        KaijuBoxRenderType.updateLocalCapsuleLight("godzilla", poseStack,
                                0.0F, 22.8F, -3.2F, 0.0F, 18.5F, -24.0F, 28.0F, eRgb, 2.25F, true);
                    } else if ("nuclear_pulse".equals(act)) {
                        KaijuBoxRenderType.updateLocalCapsuleLight("godzilla", poseStack,
                                0.0F, 5.0F, 1.5F, 0.0F, 23.5F, -1.5F, 32.0F, 0xFF540E, 2.65F, true);
                    } else if ("charge".equals(act)) {
                        KaijuBoxRenderType.updateLocalCapsuleLight("godzilla", poseStack,
                                0.0F, 5.0F, 1.5F, 0.0F, 23.5F, -1.5F, 30.0F, eRgb, 2.30F, true);
                    } else {
                        KaijuBoxRenderType.clearLocalLight("godzilla");
                    }
                } else {
                    KaijuBoxRenderType.clearLocalLight("godzilla");
                }
                for (GeoBone topLevel : model.topLevelBones()) {
                    enableMatrixTracking(topLevel);
                }
                if (model != indexedModel) {
                    indexedModel = model;
                    socketRestMc.clear();
                    for (GeoBone topLevel : model.topLevelBones()) {
                        cacheBonePivots(topLevel);
                    }
                    // Calibrated v9.0 inner mouth cavity coordinates
                    socketRestMc.put("head_mouth", new Vector3f(0.0F, 23.60F, -1.98F));
                    socketRestMc.put("jaw_mouth", new Vector3f(0.0F, 23.13F, -1.77F));
                }
            }
        }

        private static void enableMatrixTracking(GeoBone bone) {
            bone.setTrackingMatrices(true);
            for (GeoBone child : bone.getChildBones()) {
                enableMatrixTracking(child);
            }
        }

        private void cacheBonePivots(GeoBone bone) {
            socketRestMc.put(bone.getName(),
                    new Vector3f(bone.getPivotX() / 16.0F, bone.getPivotY() / 16.0F, bone.getPivotZ() / 16.0F));
            for (GeoBone child : bone.getChildBones()) {
                cacheBonePivots(child);
            }
        }

        @Override
        public void renderCubesOfBone(PoseStack poseStack, GeoBone bone, VertexConsumer buffer,
                                      int packedLight, int packedOverlay,
                                      int packedColor) {
            if (this.mainPass && bone.isTrackingMatrices()) {
                Matrix4f pose = poseStack.last().pose();
                String name = bone.getName();
                if ("head".equals(name)) headPose.set(pose);
                else if ("jaw".equals(name)) jawPose.set(pose);
                else if ("chest".equals(name)) chestPose.set(pose);
                else if ("tail_08".equals(name) || "tail_07".equals(name)) tailPose.set(pose);
                else if ("foot_left".equals(name)) footLPose.set(pose);
                else if ("foot_right".equals(name)) footRPose.set(pose);
                else if (name.startsWith("plate_0") && name.length() == 8) {
                    int idx = name.charAt(7) - '1';
                    if (idx >= 0 && idx < 7) {
                        platePoses[idx].set(pose);
                    }
                }
            }
            super.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, packedColor);
        }

        @Override
        public void renderFinal(PoseStack poseStack, GodzillaEntity entity, BakedGeoModel model,
                                MultiBufferSource buffers, VertexConsumer buffer, float partialTick,
                                int packedLight, int packedOverlay,
                                int packedColor) {
            super.renderFinal(poseStack, entity, model, buffers, buffer, partialTick, packedLight, packedOverlay,
                    packedColor);
            String activeVfx = entity.activeVfxAction();
            int vfxTick = entity.activeVfxTick();
            if (activeVfx.isEmpty() || vfxTick <= 0) {
                return;
            }
            invPoseStack.set(poseStack.last().pose()).invert();
            Vector3f hMouth = socketRestMc.getOrDefault("head_mouth", new Vector3f(0.0F, 23.60F, -1.98F));
            Vector3f jMouth = socketRestMc.getOrDefault("jaw_mouth", new Vector3f(0.0F, 23.13F, -1.77F));
            headPose.transformPosition(tmpHeadMouth.set(hMouth));
            invPoseStack.transformPosition(tmpHeadMouth);
            jawPose.transformPosition(tmpJawMouth.set(jMouth));
            invPoseStack.transformPosition(tmpJawMouth);
            vfxSingleSockets[0].set(tmpHeadMouth).add(tmpJawMouth).mul(0.5F);
            headPose.transformDirection(vfxSingleDirs[0].set(0.0F, 0.0F, -1.0F));
            invPoseStack.transformDirection(vfxSingleDirs[0]).normalize();

            float aimPitch = entity.activeAimPitch();
            if ("tail_sweep".equals(activeVfx)) {
                Vector3f tRest = socketRestMc.getOrDefault("tail_08",
                        socketRestMc.getOrDefault("tail_07", new Vector3f(0.0F, 4.5F, 22.0F)));
                tailPose.transformPosition(vfxSingleSockets[0].set(tRest));
                invPoseStack.transformPosition(vfxSingleSockets[0]);
                KaijuVfxRenderer.renderEntityVfx(poseStack, buffers, entity, "godzilla",
                        activeVfx, vfxTick, partialTick, vfxSingleSockets, null, aimPitch);
            } else if ("nuclear_pulse".equals(activeVfx) || "claw_combo".equals(activeVfx)) {
                Vector3f cRest = socketRestMc.getOrDefault("chest", new Vector3f(0.0F, 14.5F, -2.5F));
                chestPose.transformPosition(vfxSingleSockets[0].set(cRest));
                invPoseStack.transformPosition(vfxSingleSockets[0]);
                if ("claw_combo".equals(activeVfx)) {
                    vfxSingleSockets[0].add(vfxSingleDirs[0].x * 2.4F, 0.4F, vfxSingleDirs[0].z * 2.4F);
                }
                KaijuVfxRenderer.renderEntityVfx(poseStack, buffers, entity, "godzilla",
                        activeVfx, vfxTick, partialTick, vfxSingleSockets, vfxSingleDirs, aimPitch);
            } else if ("stomp".equals(activeVfx)) {
                Vector3f fL = socketRestMc.getOrDefault("foot_left", new Vector3f(-3.0F, 0.25F, -1.0F));
                Vector3f fR = socketRestMc.getOrDefault("foot_right", new Vector3f(3.0F, 0.25F, -1.0F));
                footLPose.transformPosition(tmpHeadMouth.set(fL));
                invPoseStack.transformPosition(tmpHeadMouth);
                footRPose.transformPosition(tmpJawMouth.set(fR));
                invPoseStack.transformPosition(tmpJawMouth);
                vfxSingleSockets[0].set(tmpHeadMouth).add(tmpJawMouth).mul(0.5F);
                vfxSingleSockets[0].y = 0.25F;
                KaijuVfxRenderer.renderEntityVfx(poseStack, buffers, entity, "godzilla",
                        activeVfx, vfxTick, partialTick, vfxSingleSockets, null, aimPitch);
            } else if ("charge".equals(activeVfx)) {
                vfxChargeSockets[0].set(vfxSingleSockets[0]);
                for (int p = 0; p < 7; p++) {
                    Vector3f pRest = socketRestMc.getOrDefault("plate_0" + (p + 1), new Vector3f(0.0F, 14.0F, 2.0F));
                    platePoses[p].transformPosition(vfxChargeSockets[p + 1].set(pRest));
                    invPoseStack.transformPosition(vfxChargeSockets[p + 1]);
                }
                KaijuVfxRenderer.renderEntityVfx(poseStack, buffers, entity, "godzilla",
                        activeVfx, vfxTick, partialTick, vfxChargeSockets, vfxSingleDirs, aimPitch);
            } else {
                KaijuVfxRenderer.renderEntityVfx(poseStack, buffers, entity, "godzilla",
                        activeVfx, vfxTick, partialTick, vfxSingleSockets, vfxSingleDirs, aimPitch);
            }
        }
    }

    private static final class BoxEmissiveLayer extends GeoRenderLayer<GodzillaEntity> {
        private BoxEmissiveLayer(BoxGodzillaRenderer renderer) {
            super(renderer);
        }

        @Override
        public void render(PoseStack poseStack, GodzillaEntity entity, BakedGeoModel bakedModel,
                           RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                           float partialTick, int packedLight, int packedOverlay) {
            String act = entity.activeVfxAction();
            int tick = entity.activeVfxTick();
            boolean breathBoost = tick > 0 && ("charge".equals(act) || "atomic_breath".equals(act) || "nuclear_pulse".equals(act));
            if (!breathBoost) {
                return;
            }
            float glowAlpha = 0.98F;

            boolean burningPulse = "nuclear_pulse".equals(act);
            float emR = burningPulse ? 1.0F : 1.0F;
            float emG = burningPulse ? 0.46F : 1.0F;
            float emB = burningPulse ? 0.12F : 1.0F;
            RenderType emType = RenderType.entityTranslucentEmissive(BOX_EMISSIVE_TEX);
            getRenderer().reRender(bakedModel, poseStack, bufferSource, entity, emType,
                    bufferSource.getBuffer(emType), partialTick, LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY,
                    software.bernie.geckolib.util.Color.ofRGBA(emR, emG, emB, glowAlpha).argbInt());

            if (breathBoost) {
                float auraPulse = 0.65F + 0.35F * Mth.sin((tick + partialTick) * 0.48F);
                poseStack.pushPose();
                poseStack.scale(1.012F, 1.012F, 1.012F);
                RenderType bloomType = RenderType.eyes(BOX_EMISSIVE_TEX);
                getRenderer().reRender(bakedModel, poseStack, bufferSource, entity, bloomType,
                        bufferSource.getBuffer(bloomType), partialTick, LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY,
                        software.bernie.geckolib.util.Color.ofRGBA(
                                burningPulse ? 1.0F : 0.88F,
                                burningPulse ? 0.54F : 0.96F,
                                burningPulse ? 0.16F : 1.0F,
                                0.76F * auraPulse).argbInt());
                poseStack.popPose();
            }
        }
    }

    private GodzillaClient() {}
}
