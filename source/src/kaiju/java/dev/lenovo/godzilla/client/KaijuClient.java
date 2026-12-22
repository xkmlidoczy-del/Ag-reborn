package dev.lenovo.godzilla.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import dev.lenovo.godzilla.GodzillaMod;
import dev.lenovo.godzilla.KaijuResources;
import dev.lenovo.godzilla.entity.KaijuDefinition;
import dev.lenovo.godzilla.entity.KaijuEntity;
import dev.lenovo.godzilla.entity.KaijuVfxProfile;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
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
 * Registers one GeckoLib box-model renderer per complete creature package,
 * driving crisp pixel textures, heavy turn torso-lead, aerodynamic flight banking,
 * pulsing emissive organ layers, and full 3D VFX sockets.
 */
@EventBusSubscriber(modid = GodzillaMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class KaijuClient {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ResourceLocation WHITE_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            GodzillaMod.MOD_ID, "textures/entity/godzilla_mesh_white.png");

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        for (KaijuDefinition definition : KaijuDefinition.all()) {
            var entityType = GodzillaMod.KAIJU_TYPES.get(definition.id()).get();
            event.registerEntityRenderer(entityType, context -> createRenderer(context, definition));
        }
    }

    private static EntityRenderer<KaijuEntity> createRenderer(EntityRendererProvider.Context context,
                                                               KaijuDefinition definition) {
        Set<String> missing = new LinkedHashSet<>(KaijuResources.missingFromMod(definition));
        missing.addAll(KaijuResources.missingFrom(Minecraft.getInstance().getResourceManager(), definition));
        if (!missing.isEmpty()) {
            LOGGER.info("KAIJU_RENDERER_DISABLED id={} missing={}", definition.id(), missing);
            return new UnavailableRenderer(context);
        }
        try {
            return new BoxKaijuRenderer(context, definition);
        } catch (RuntimeException exception) {
            LOGGER.error("KAIJU_RENDERER_DISABLED id={} reason=asset-load-failed", definition.id(), exception);
            return new UnavailableRenderer(context);
        }
    }

    private static ResourceLocation resource(String path) {
        return ResourceLocation.fromNamespaceAndPath(GodzillaMod.MOD_ID, path);
    }

    private static final class KaijuModel extends GeoModel<KaijuEntity> {
        private final KaijuDefinition definition;
        private final Map<KaijuEntity, float[]> smoothLook = Collections.synchronizedMap(new WeakHashMap<>());

        private KaijuModel(KaijuDefinition definition) {
            this.definition = definition;
        }

        @Override
        public ResourceLocation getModelResource(KaijuEntity entity) {
            return resource("geo/kaiju/" + definition.id() + ".geo.json");
        }

        @Override
        public ResourceLocation getTextureResource(KaijuEntity entity) {
            return resource("textures/entity/kaiju/" + definition.id() + ".png");
        }

        @Override
        public ResourceLocation getAnimationResource(KaijuEntity entity) {
            return resource("animations/kaiju/" + definition.id() + ".animation.json");
        }

        @Override
        public void setCustomAnimations(KaijuEntity entity, long instanceId, AnimationState<KaijuEntity> animationState) {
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
                    targetYaw = Mth.clamp(rawYaw, -36.0F, 36.0F);
                    targetPitch = Mth.clamp(data.headPitch(), -22.0F, 22.0F);
                }
            }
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
                if ("king_ghidorah".equals(definition.id())) {
                    for (String side : new String[]{"left", "center", "right"}) {
                        for (String suffix : new String[]{"01", "02"}) {
                            var nb = proc.getBone("neck_" + side + "_" + suffix);
                            if (nb != null) {
                                nb.setRotY(nb.getRotY() + Mth.clamp(yawRad * 0.22F, -0.35F, 0.35F));
                                nb.setRotX(nb.getRotX() + Mth.clamp(-pitchRad * 0.20F, -0.35F, 0.35F));
                            }
                        }
                        var hb = proc.getBone("head_" + side);
                        if (hb != null) {
                            hb.setRotY(hb.getRotY() + Mth.clamp(yawRad * 0.36F, -0.45F, 0.45F));
                            hb.setRotX(hb.getRotX() + Mth.clamp(-pitchRad * 0.36F, -0.45F, 0.45F));
                        }
                    }
                } else {
                    for (String nbName : new String[]{"neck", "throat", "neck_01", "neck_02", "head"}) {
                        var b = proc.getBone(nbName);
                        if (b == null) continue;
                        float w = "head".equals(nbName) ? 0.42F : 0.20F;
                        b.setRotY(b.getRotY() + Mth.clamp(yawRad * w, -0.42F, 0.42F));
                        b.setRotX(b.getRotX() + Mth.clamp(-pitchRad * w, -0.36F, 0.36F));
                    }
                }
            }

            // Heavy ground torso lead & weight shift into the turn direction
            if (!definition.isFlyer() && Math.abs(state[2]) > 0.03F) {
                var torso = proc.getBone("chest");
                if (torso == null) torso = proc.getBone("thorax");
                if (torso != null) {
                    float leadY = (float) Math.toRadians(state[2] * 1.10F);
                    float leanZ = (float) Math.toRadians(-state[2] * 0.85F);
                    torso.setRotY(torso.getRotY() + Mth.clamp(leadY, -0.15F, 0.15F));
                    torso.setRotZ(torso.getRotZ() + Mth.clamp(leanZ, -0.11F, 0.11F));
                }
            }
            if (isTurnClip && entity.activeTurnSign() < 0.0F) {
                var torso = proc.getBone("chest");
                if (torso == null) torso = proc.getBone("thorax");
                if (torso != null) {
                    torso.setRotY(torso.getRotY() + 0.16F);
                }
            }

            float turnLagRad = (float) Math.toRadians(-state[2] * 1.65F);
            boolean verticalBindTail = "destoroyah".equals(definition.id())
                    || "gigan".equals(definition.id())
                    || "kiryu".equals(definition.id())
                    || "king_ghidorah".equals(definition.id())
                    || "shimo".equals(definition.id())
                    || "spacegodzilla".equals(definition.id())
                    || "biollante".equals(definition.id())
                    || "rodan".equals(definition.id())
                    || "mothra".equals(definition.id())
                    || "battra".equals(definition.id())
                    || "megalon".equals(definition.id())
                    || "muto".equals(definition.id())
                    || "hedorah".equals(definition.id())
                    || "anguirus".equals(definition.id());
            if (!verticalBindTail && Math.abs(turnLagRad) > 0.001F) {
                for (var bone : proc.getRegisteredBones()) {
                    String bn = bone.getName().toLowerCase();
                    if (bn.contains("tail") || bn.contains("ribbon")) {
                        bone.setRotY(bone.getRotY() + Mth.clamp(turnLagRad * 0.14F, -0.28F, 0.28F));
                    }
                }
            }

            if (!castingSkill && !isTurnClip) {
                float animTick = (float) animationState.getAnimationTick();
                if (!animationState.isMoving() && Math.abs(state[2]) <= 0.15F) {
                    var torso = proc.getBone("chest");
                    if (torso == null) torso = proc.getBone("thorax");
                    if (torso != null) {
                        float breath = Mth.sin(animTick * 0.095F) * 0.022F;
                        torso.setRotX(torso.getRotX() + breath);
                    }
                }
                // Subtle procedural micro-sway on antennae, tendrils, and vines
                int idx = 0;
                for (var bone : proc.getRegisteredBones()) {
                    String bn = bone.getName().toLowerCase();
                    if (bn.contains("antenna") || bn.contains("tendril") || bn.contains("vine")) {
                        float ph = idx * 0.85F;
                        float wave = Mth.sin(animTick * 0.14F + ph) * 0.045F;
                        bone.setRotX(bone.getRotX() + wave);
                        idx++;
                    }
                }
            }
        }
    }

    private static final class UnavailableRenderer extends EntityRenderer<KaijuEntity> {
        private UnavailableRenderer(EntityRendererProvider.Context context) {
            super(context);
            this.shadowRadius = 0.5F;
        }

        @Override
        public ResourceLocation getTextureLocation(KaijuEntity entity) {
            return WHITE_TEXTURE;
        }
    }

    private static final class BoxKaijuRenderer extends GeoEntityRenderer<KaijuEntity> {
        private final KaijuDefinition definition;
        private final ResourceLocation baseTexture;
        private final ResourceLocation emissiveTexture;
        private final Map<KaijuEntity, Float> smoothBankDeg = Collections.synchronizedMap(new WeakHashMap<>());
        private final Map<String, Vector3f> pivotRestMc = new HashMap<>();
        private final String[][] socketBoneNames;
        private final Matrix4f[] capturedHeadPoses;
        private final Matrix4f[] capturedJawPoses;
        private final Vector3f[] vfxSockets;
        private final Vector3f[] vfxSocketDirs;
        private final Matrix4f invPoseStack = new Matrix4f();
        private final Vector3f tmpHeadPos = new Vector3f();
        private final Vector3f tmpJawPos = new Vector3f();
        private BakedGeoModel indexedModel;
        private boolean mainPass;
        private float currentEmissiveAlpha = 0.52F;

        private BoxKaijuRenderer(EntityRendererProvider.Context context, KaijuDefinition definition) {
            super(context, new KaijuModel(definition));
            this.definition = definition;
            this.shadowRadius = Math.max(2.0F, definition.height() * 0.28F);
            this.baseTexture = resource("textures/entity/kaiju/" + definition.id() + ".png");
            this.emissiveTexture = resource("textures/entity/kaiju/" + definition.id() + "_emissive.png");
            this.socketBoneNames = resolveSocketBoneNames(definition.id());
            int sLen = socketBoneNames.length;
            this.capturedHeadPoses = new Matrix4f[sLen];
            this.capturedJawPoses = new Matrix4f[sLen];
            this.vfxSockets = new Vector3f[sLen];
            this.vfxSocketDirs = new Vector3f[sLen];
            for (int i = 0; i < sLen; i++) {
                this.capturedHeadPoses[i] = new Matrix4f();
                this.capturedJawPoses[i] = new Matrix4f();
                this.vfxSockets[i] = new Vector3f();
                this.vfxSocketDirs[i] = new Vector3f();
            }
            this.addRenderLayer(new BoxEmissiveLayer(this));
            LOGGER.info("KAIJU_RENDERER_ACTIVE mode=box id={} geo=geo/kaiju/{}.geo.json texture={} emissive={} animations=animations/kaiju/{}.animation.json",
                    definition.id(), definition.id(), baseTexture.getPath(), emissiveTexture.getPath(), definition.id());
        }

        @Override
        protected void applyRotations(KaijuEntity entity, PoseStack poseStack,
                                      float ageInTicks, float rotationYaw, float partialTick, float scale) {
            super.applyRotations(entity, poseStack, ageInTicks, rotationYaw, partialTick, scale);
            boolean airborneBanking = (definition.isFlyer() && !entity.onGround())
                    || (definition.isSemiAerial() && entity.airborneTicks() >= 6);
            float targetBank = 0.0F;
            if (airborneBanking && !entity.isNoAi()) {
                float yawVel = Mth.clamp(Mth.wrapDegrees(entity.yBodyRot - entity.yBodyRotO), -6.0F, 6.0F);
                targetBank = Mth.clamp(yawVel * 6.0F, -25.0F, 25.0F);
            }
            float prevBank = smoothBankDeg.getOrDefault(entity, 0.0F);
            float bank = Mth.lerp(0.14F, prevBank, targetBank);
            smoothBankDeg.put(entity, bank);
            if (Math.abs(bank) > 0.08F) {
                float cy = definition.height() * 0.45F;
                poseStack.translate(0.0F, cy, 0.0F);
                poseStack.mulPose(Axis.ZP.rotationDegrees(bank));
                poseStack.translate(0.0F, -cy, 0.0F);
            }
        }

        @Override
        public RenderType getRenderType(KaijuEntity animatable, ResourceLocation texture,
                                        MultiBufferSource bufferSource, float partialTick) {
            return KaijuBoxRenderType.of(definition.id(), texture);
        }

        @Override
        public boolean shouldRender(KaijuEntity entity, Frustum frustum, double x, double y, double z) {
            double horizontalPadding = Math.max(18.0D, definition.width() * 1.6D);
            double verticalPadding = Math.max(8.0D, definition.height() * 0.45D);
            return entity.shouldRender(x, y, z) && (entity.noCulling
                    || frustum.isVisible(entity.getBoundingBox().inflate(horizontalPadding, verticalPadding, horizontalPadding)));
        }

        @Override
        public void preRender(PoseStack poseStack, KaijuEntity entity, BakedGeoModel model,
                              MultiBufferSource buffers, VertexConsumer buffer, boolean isReRender,
                              float partialTick, int packedLight, int packedOverlay,
                              int packedColor) {
            super.preRender(poseStack, entity, model, buffers, buffer, isReRender, partialTick,
                    packedLight, packedOverlay, packedColor);
            this.mainPass = !isReRender;
            if (this.mainPass) {
                String act = entity.activeVfxAction();
                String spId = definition.id();
                if (entity.activeVfxTick() > 0 && isTrueEnergyLightAction(spId, act)) {
                    int eRgb = KaijuMaterialProfile.of(spId).energyRgb();
                    float h0 = definition.height() * 0.72F;
                    float z0 = -definition.width() * 0.25F;
                    float z1 = "special_attack".equals(act) ? (z0 - 18.0F) : (z0 - 8.5F);
                    KaijuBoxRenderType.updateLocalCapsuleLight(
                            spId,
                            poseStack,
                            0.0F, h0, z0,
                            0.0F, h0 * 0.82F, z1,
                            Math.max(16.0F, definition.width() * 1.65F),
                            eRgb,
                            "special_attack".equals(act) ? 2.15F : 1.75F,
                            true);
                } else {
                    KaijuBoxRenderType.clearLocalLight(spId);
                }
                for (GeoBone topLevel : model.topLevelBones()) {
                    enableMatrixTracking(topLevel);
                }
                if (model != indexedModel) {
                    indexedModel = model;
                    pivotRestMc.clear();
                    for (GeoBone topLevel : model.topLevelBones()) {
                        cacheBonePivots(topLevel);
                    }
                }
            }
        }

        private static boolean isTrueEnergyLightAction(String spId, String act) {
            if (act == null || act.isEmpty() || "anguirus".equals(spId)) {
                return false;
            }
            return switch (spId) {
                case "kong" -> "signature".equals(act) || "special_attack".equals(act);
                case "kiryu", "gigan", "megalon" -> "special_attack".equals(act);
                case "biollante" -> "signature".equals(act);
                case "hedorah", "mothra", "rodan", "king_ghidorah", "shimo", "spacegodzilla", "muto" ->
                        "special_attack".equals(act) || "signature".equals(act);
                case "destoroyah", "battra" ->
                        "special_attack".equals(act) || "signature".equals(act) || "heavy_attack".equals(act);
                default -> false;
            };
        }

        private static void enableMatrixTracking(GeoBone bone) {
            bone.setTrackingMatrices(true);
            for (GeoBone child : bone.getChildBones()) {
                enableMatrixTracking(child);
            }
        }

        private void cacheBonePivots(GeoBone bone) {
            pivotRestMc.put(bone.getName(),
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
                String bname = bone.getName();
                Matrix4f pose = poseStack.last().pose();
                for (int s = 0; s < socketBoneNames.length; s++) {
                    if (bname.equals(socketBoneNames[s][0])) {
                        capturedHeadPoses[s].set(pose);
                    }
                    if (socketBoneNames[s][1] != null && bname.equals(socketBoneNames[s][1])) {
                        capturedJawPoses[s].set(pose);
                    }
                }
            }
            super.renderCubesOfBone(poseStack, bone, buffer, packedLight, packedOverlay, packedColor);
        }

        @Override
        public void renderFinal(PoseStack poseStack, KaijuEntity entity, BakedGeoModel model,
                                MultiBufferSource buffers, VertexConsumer buffer, float partialTick,
                                int packedLight, int packedOverlay,
                                int packedColor) {
            super.renderFinal(poseStack, entity, model, buffers, buffer, partialTick, packedLight, packedOverlay,
                    packedColor);

            String activeVfx = entity.activeVfxAction();
            int vfxTick = entity.activeVfxTick();
            String spId = definition.id();
            float baseEmissive = 0.0F;
            if (vfxTick > 0 && isTrueEnergyLightAction(spId, activeVfx)) {
                KaijuVfxProfile.Spec spec = KaijuVfxProfile.resolve(spId, activeVfx);
                float t = vfxTick + partialTick;
                float ramp = Mth.clamp(t / Math.max(1.0F, spec.startTick()), 0.0F, 1.0F);
                float tailFade = Mth.clamp((spec.totalTicks() - t) / 10.0F, 0.0F, 1.0F);
                float stormFreq = "king_ghidorah".equals(spId) ? 0.85F : 0.45F;
                float pulse = "king_ghidorah".equals(spId)
                        ? (0.65F + 0.35F * Mth.sin(t * stormFreq))
                        : (0.85F + 0.15F * Mth.sin(t * stormFreq));
                this.currentEmissiveAlpha = Mth.clamp(baseEmissive + (0.95F - baseEmissive) * ramp * tailFade * pulse, 0.0F, 1.0F);
            } else if (vfxTick > 0 && "kiryu".equals(spId) && "roar".equals(activeVfx)) {
                this.currentEmissiveAlpha = 0.56F;
            } else {
                this.currentEmissiveAlpha = baseEmissive;
            }

            if (activeVfx.isEmpty() || vfxTick <= 0) {
                return;
            }

            invPoseStack.set(poseStack.last().pose()).invert();
            for (int s = 0; s < socketBoneNames.length; s++) {
                String hBone = socketBoneNames[s][0];
                String jBone = socketBoneNames[s][1];
                Vector3f hRest = resolveRestSocketMc(spId, s, hBone, false);
                capturedHeadPoses[s].transformPosition(tmpHeadPos.set(hRest));
                invPoseStack.transformPosition(tmpHeadPos);
                if (jBone != null) {
                    Vector3f jRest = resolveRestSocketMc(spId, s, jBone, true);
                    capturedJawPoses[s].transformPosition(tmpJawPos.set(jRest));
                    invPoseStack.transformPosition(tmpJawPos);
                    vfxSockets[s].set(tmpHeadPos).mul(0.65F).fma(0.35F, tmpJawPos);
                } else {
                    vfxSockets[s].set(tmpHeadPos);
                }
                capturedHeadPoses[s].transformDirection(vfxSocketDirs[s].set(0.0F, 0.0F, -1.0F));
                invPoseStack.transformDirection(vfxSocketDirs[s]).normalize();
            }

            KaijuVfxRenderer.renderEntityVfx(poseStack, buffers, entity, spId,
                    activeVfx, vfxTick, partialTick, vfxSockets, vfxSocketDirs, entity.activeAimPitch());
        }

        private Vector3f resolveRestSocketMc(String id, int slot, String boneName, boolean isJaw) {
            Vector3f base = new Vector3f(pivotRestMc.getOrDefault(
                    boneName, new Vector3f(0.0F, definition.height() * 0.75F, -2.0F)));
            if ("kong".equals(id)) {
                if (slot == 0) base.add(0.0F, 0.45F, -1.15F);
                else if (slot == 1) base.add(0.0F, -0.15F, -1.55F);
                else if (slot == 2) base.add(0.0F, -0.45F, -0.85F);
            } else if ("destoroyah".equals(id)) {
                if (slot == 0) base.add(0.0F, isJaw ? -0.18F : -0.35F, -1.75F);
                else if (slot == 1) base.add(0.0F, 1.25F, -3.18F);
                else if (slot == 2) base.add(0.0F, 0.0F, -0.65F);
                else if (slot == 3) base.add(0.0F, 0.0F, 0.85F);
            } else if ("gigan".equals(id)) {
                if (slot == 0) base.add(0.0F, 0.46F, -1.50F);
                else if (slot == 1) base.add(0.0F, 0.0F, -0.88F);
                else if (slot == 2) base.add(0.0F, 0.50F, -2.10F);
                else if (slot == 3 || slot == 4) base.add(0.0F, -0.25F, -1.50F);
            } else if ("kiryu".equals(id)) {
                if (slot == 0) base.add(0.0F, 1.00F, -1.75F);
                else if (slot == 1) base.add(0.0F, isJaw ? 0.15F : 0.25F, -1.50F);
                else if (slot == 2) base.add(0.12F, 0.12F, -1.12F);
                else if (slot == 3 || slot == 4) base.add(0.0F, -0.25F, 0.85F);
            } else if ("king_ghidorah".equals(id)) {
                if (slot == 0) base.add(0.12F, isJaw ? -0.25F : -0.62F, isJaw ? -2.00F : -2.75F);
                else if (slot == 1) base.add(0.00F, isJaw ? -0.25F : -0.62F, isJaw ? -2.00F : -2.75F);
                else if (slot == 2) base.add(-0.12F, isJaw ? -0.25F : -0.62F, isJaw ? -2.00F : -2.75F);
                else if (slot == 3) base.add(7.18F, 2.25F, 0.00F);
                else if (slot == 4) base.add(-7.18F, 2.25F, 0.00F);
            } else if ("shimo".equals(id)) {
                if (slot == 0) base.add(0.00F, isJaw ? -0.15F : -0.38F, isJaw ? -3.00F : -3.50F);
                else if (slot == 1) base.add(0.00F, -0.85F, -2.10F);
                else if (slot == 2) base.add(0.00F, 3.00F, 0.38F);
                else if (slot >= 3 && slot <= 7) base.add(0.00F, 1.50F, 0.00F);
            } else if ("spacegodzilla".equals(id)) {
                if (slot == 0) base.add(0.00F, isJaw ? -0.20F : -0.50F, isJaw ? -1.70F : -2.25F);
                else if (slot == 1) base.add(1.62F, 4.25F, 0.00F);
                else if (slot == 2) base.add(-1.62F, 4.25F, 0.00F);
                else if (slot == 3) base.add(0.00F, 1.50F, -1.38F);
                else if (slot == 4) base.add(0.00F, 0.25F, 3.25F);
            } else if ("biollante".equals(id)) {
                if (slot == 0) base.add(0.00F, isJaw ? -0.45F : -0.88F, isJaw ? -3.50F : -4.50F);
                else if (slot == 1) base.add(0.00F, 2.38F, -3.00F);
                else if (slot == 2 || slot == 3) base.add(0.00F, -0.50F, -1.62F);
            } else if ("rodan".equals(id)) {
                if (slot == 0) base.add(0.00F, isJaw ? -0.10F : -0.44F, isJaw ? -1.50F : -2.25F);
                else if (slot == 1) base.add(2.80F, 0.85F, 1.80F);
                else if (slot == 2) base.add(-2.80F, 0.85F, 1.80F);
                else if (slot == 3) base.add(0.00F, 0.35F, -1.60F);
            } else if ("mothra".equals(id)) {
                if (slot == 0) base.add(0.00F, -0.38F, -0.88F);
                else if (slot == 1) base.add(0.00F, 0.38F, -0.35F);
                else if (slot == 2) base.add(2.40F, 0.10F, 1.25F);
                else if (slot == 3) base.add(-2.40F, 0.10F, 1.25F);
                else if (slot == 4) base.add(0.00F, -1.50F, 2.94F);
            } else if ("battra".equals(id)) {
                if (slot == 0) base.add(0.00F, 3.30F, -2.05F);
                else if (slot == 1) base.add(0.72F, 0.16F, -1.62F);
                else if (slot == 2) base.add(-0.72F, 0.16F, -1.62F);
                else if (slot == 3) base.add(2.20F, 1.10F, -0.60F);
                else if (slot == 4) base.add(-2.20F, 1.10F, -0.60F);
                else if (slot == 5) base.add(0.00F, 0.95F, 1.40F);
            } else if ("megalon".equals(id)) {
                if (slot == 0) base.add(0.00F, 2.00F, -1.38F);
                else if (slot == 1) base.add(0.00F, isJaw ? -0.12F : -0.15F, isJaw ? -0.45F : -1.05F);
                else if (slot == 2) base.add(1.62F, -2.00F, -2.25F);
                else if (slot == 3) base.add(-1.62F, -2.00F, -2.25F);
            } else if ("muto".equals(id)) {
                if (slot == 0) base.add(0.00F, isJaw ? -0.05F : 0.22F, isJaw ? -1.75F : -2.25F);
                else if (slot == 1 || slot == 2) base.add(0.00F, -0.75F, -1.50F);
                else if (slot == 3 || slot == 4) base.add(0.00F, -3.00F, -0.45F);
                else if (slot == 5) base.add(0.00F, -0.85F, -1.10F);
            } else if ("hedorah".equals(id)) {
                if (slot == 0 || slot == 1) base.add(0.00F, 0.00F, -0.46F);
                else if (slot == 2) base.add(0.00F, 1.45F, -2.15F);
                else if (slot == 3 || slot == 4) base.add(0.00F, -4.20F, 0.45F);
                else if (slot == 5) base.add(0.00F, 0.65F, 1.15F);
            } else if ("anguirus".equals(id)) {
                if (slot == 0) base.add(0.00F, isJaw ? -0.10F : 0.15F, isJaw ? -2.20F : -3.20F);
                else if (slot == 1) base.add(0.00F, 1.55F, 0.00F);
                else if (slot == 2) base.add(0.00F, 3.10F, -0.10F);
                else if (slot == 3 || slot == 4) base.add(0.00F, -0.55F, -1.65F);
            } else {
                base.z -= 1.0F;
            }
            return base;
        }

        private static String[][] resolveSocketBoneNames(String id) {
            return switch (id) {
                case "king_ghidorah" -> new String[][]{
                        {"head_left", "jaw_left"},
                        {"head_center", "jaw_center"},
                        {"head_right", "jaw_right"},
                        {"wing_left_tip", null},
                        {"wing_right_tip", null}
                };
                case "shimo" -> new String[][]{
                        {"head", "jaw"},
                        {"front_foot_R", null},
                        {"tail_tip", null},
                        {"ice_spine_05", null},
                        {"ice_spine_04", null},
                        {"ice_spine_03", null},
                        {"ice_spine_02", null},
                        {"ice_spine_01", null}
                };
                case "spacegodzilla" -> new String[][]{
                        {"head", "jaw"},
                        {"crystal_tip_L", null},
                        {"crystal_tip_R", null},
                        {"head", null},
                        {"tail_tip", null}
                };
                case "biollante" -> new String[][]{
                        {"head", "jaw"},
                        {"trunk", null},
                        {"vine_front_left_maw", null},
                        {"vine_front_right_maw", null}
                };
                case "rodan" -> new String[][]{
                        {"head", "beak"},
                        {"wing_left_finger_a", null},
                        {"wing_right_finger_a", null},
                        {"chest", null}
                };
                case "mothra" -> new String[][]{
                        {"head", null},
                        {"thorax", null},
                        {"forewing_left_mid", null},
                        {"forewing_right_mid", null},
                        {"abdomen_02", null}
                };
                case "battra" -> new String[][]{
                        {"head", null},
                        {"head", null},
                        {"head", null},
                        {"wing_front_elbow_L", null},
                        {"wing_front_elbow_R", null},
                        {"abdomen_01", null}
                };
                case "megalon" -> new String[][]{
                        {"crown_horn", null},
                        {"head", "jaw"},
                        {"drill_L", null},
                        {"drill_R", null}
                };
                case "muto" -> new String[][]{
                        {"head", "jaw"},
                        {"forefoot_L", null},
                        {"forefoot_R", null},
                        {"foreleg_lower_L", null},
                        {"foreleg_lower_R", null},
                        {"abdomen", null}
                };
                case "hedorah" -> new String[][]{
                        {"eye_R", null},
                        {"eye_L", null},
                        {"stalk", null},
                        {"arm_tip_L", null},
                        {"arm_tip_R", null},
                        {"back_sludge", null}
                };
                case "anguirus" -> new String[][]{
                        {"head", "jaw"},
                        {"dorsal_shell", null},
                        {"tail_tip", null},
                        {"forepaw_left", null},
                        {"forepaw_right", null}
                };
                case "kong" -> new String[][]{
                        {"axe_head", null},
                        {"head", "jaw"},
                        {"hand_right", null}
                };
                case "destoroyah" -> new String[][]{
                        {"head", "jaw"},
                        {"crown_horn", null},
                        {"chest_core", null},
                        {"tail_tip", null}
                };
                case "gigan" -> new String[][]{
                        {"head", null},
                        {"abdominal_saw", null},
                        {"chest", null},
                        {"hook_left", null},
                        {"hook_right", null}
                };
                case "kiryu" -> new String[][]{
                        {"chest", null},
                        {"head", "jaw"},
                        {"hand_R", null},
                        {"thruster_L", null},
                        {"thruster_R", null}
                };
                default -> new String[][]{{"head", null}};
            };
        }
    }

    private static final class BoxEmissiveLayer extends GeoRenderLayer<KaijuEntity> {
        private final BoxKaijuRenderer kaijuRenderer;

        private BoxEmissiveLayer(BoxKaijuRenderer renderer) {
            super(renderer);
            this.kaijuRenderer = renderer;
        }

        @Override
        public void render(PoseStack poseStack, KaijuEntity entity, BakedGeoModel bakedModel,
                           RenderType renderType, MultiBufferSource bufferSource, VertexConsumer buffer,
                           float partialTick, int packedLight, int packedOverlay) {
            float glowAlpha = kaijuRenderer.currentEmissiveAlpha;
            if (glowAlpha <= 0.01F) {
                return;
            }
            ResourceLocation emTex = kaijuRenderer.emissiveTexture;
            RenderType emType = RenderType.entityTranslucentEmissive(emTex);
            getRenderer().reRender(bakedModel, poseStack, bufferSource, entity, emType,
                    bufferSource.getBuffer(emType), partialTick, LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY,
                    software.bernie.geckolib.util.Color.ofRGBA(1.0F, 1.0F, 1.0F, glowAlpha).argbInt());

            if (glowAlpha > 0.72F) {
                RenderType glintType = RenderType.eyes(emTex);
                getRenderer().reRender(bakedModel, poseStack, bufferSource, entity, glintType,
                        bufferSource.getBuffer(glintType), partialTick, LightTexture.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY,
                        software.bernie.geckolib.util.Color.ofRGBA(1.0F, 1.0F, 1.0F, glowAlpha * 0.55F).argbInt());
            }
        }
    }

    private KaijuClient() {}
}
