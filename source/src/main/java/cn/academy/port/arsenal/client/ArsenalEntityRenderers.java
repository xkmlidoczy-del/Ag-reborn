package cn.academy.port.arsenal.client;

import cn.academy.port.arsenal.entity.ArsenalCompanionEntity;
import cn.academy.port.arsenal.entity.ArsenalFieldEntity;
import cn.academy.port.arsenal.entity.ArsenalGrappleEntity;
import cn.academy.port.arsenal.entity.ArsenalProjectileEntity;
import cn.academy.port.client.canon.AgEffectMaterials;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * 4 concrete EntityRenderer implementations for ArsenalEntities.
 * Strictly preserves direct generic superclass signatures required by EntityRendererRegistrationRegressionTest.
 */
public final class ArsenalEntityRenderers {
    private static final ResourceLocation WHITE_TEX =
            ResourceLocation.withDefaultNamespace("textures/misc/white.png");

    private ArsenalEntityRenderers() {}

    public static final class ProjectileRenderer extends GeoEntityRenderer<ArsenalProjectileEntity> {
        public ProjectileRenderer(EntityRendererProvider.Context ctx) {
            super(ctx, ArsenalGeoModels.dynamicByVisualId(ArsenalProjectileEntity::visualItemId, "coil_pistol"));
            this.shadowRadius = 0.2f;
            addRenderLayer(new ArsenalGlowingLayer<>(this));
        }

        @Override
        public RenderType getRenderType(ArsenalProjectileEntity animatable, ResourceLocation texture,
                                        MultiBufferSource bufferSource, float partialTick) {
            return RenderType.entityCutoutNoCull(texture);
        }

        @Override
        public void render(ArsenalProjectileEntity entity, float entityYaw, float partialTick,
                           PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
            poseStack.pushPose();
            String beh = entity.behavior();
            float spin = (entity.tickCount + partialTick) * 28.0f;
            if ("ident_disc".equals(beh) || "vibranium_shield".equals(beh) || "rebellion_spin".equals(beh) || "slippers".equals(beh)) {
                poseStack.mulPose(Axis.YP.rotationDegrees(spin));
            } else {
                poseStack.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTick, entity.yRotO, entity.getYRot()) - 90.0f));
                poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partialTick, entity.xRotO, entity.getXRot())));
            }
            super.render(entity, entityYaw, partialTick, poseStack, bufferSource, LightTexture.FULL_BRIGHT);
            poseStack.popPose();
        }
    }

    public static final class FieldRenderer extends GeoEntityRenderer<ArsenalFieldEntity> {
        public FieldRenderer(EntityRendererProvider.Context ctx) {
            super(ctx, ArsenalGeoModels.dynamicByVisualId(ArsenalFieldEntity::visualItemId, "plastic_chair"));
            this.shadowRadius = 0.35f;
            addRenderLayer(new ArsenalGlowingLayer<>(this));
        }

        @Override
        public boolean shouldRender(ArsenalFieldEntity entity, Frustum frustum, double camX, double camY, double camZ) {
            if (super.shouldRender(entity, frustum, camX, camY, camZ)) return true;
            double r = Math.max(4.0, entity.radius());
            return frustum.isVisible(entity.getBoundingBoxForCulling().inflate(r, r, r));
        }

        @Override
        public RenderType getRenderType(ArsenalFieldEntity animatable, ResourceLocation texture,
                                        MultiBufferSource bufferSource, float partialTick) {
            String kind = animatable.fieldKind();
            if ("portal_blue".equals(kind) || "portal_orange".equals(kind) || "cube999_bubble".equals(kind)) {
                return RenderType.entityTranslucent(texture);
            }
            return RenderType.entityCutoutNoCull(texture);
        }

        @Override
        public void render(ArsenalFieldEntity entity, float entityYaw, float partialTick,
                           PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
            String kind = entity.fieldKind();
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            float camFade = ArsenalWorldVfxRenderer.nearCameraFade(cam, entity.position());
            float time = entity.tickCount + partialTick;

            // True animated 3D dimensional swirling vortex portal (never draw a floating gun model!)
            if ("portal_blue".equals(kind) || "portal_orange".equals(kind)) {
                boolean orange = "portal_orange".equals(kind);
                boolean horizontal = entity.subMode() >= 2;
                int outerRgb = orange ? 0xFF6A10 : 0x18B4FF;
                int midRgb = orange ? 0xFFAD28 : 0x72E4FF;
                int coreRgb = orange ? 0x2A0B02 : 0x041226;

                // Elastic opening spring over first 10 ticks + organic breathing
                float openT = Mth.clamp(time / 10.0f, 0.0f, 1.0f);
                float spring = openT < 1.0f
                        ? (float) (1.0 - Math.pow(1.0 - openT, 3.0) * Math.cos(openT * Math.PI * 1.4))
                        : (1.0f + 0.025f * Mth.sin(time * 0.24f));

                poseStack.pushPose();
                if (horizontal) {
                    poseStack.translate(0.0, 0.08, 0.0);
                    poseStack.scale(1.05f * spring, 1.0f, 1.05f * spring);
                } else {
                    poseStack.translate(0.0, 1.18, 0.0);
                    poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getYRot()));
                    poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
                    // Classic animated elliptical portal aspect ratio (tall oval)
                    poseStack.scale(0.84f * spring, 1.0f, 1.32f * spring);
                }

                // Layer 1: Dark dimensional abyss interior disc
                ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource,
                        AgEffectMaterials.impactTranslucentLayer(), 0.0f, 0.72f, 32, coreRgb, 0.86f * camFade, time * 1.5f);
                // Layer 2: Counter-rotating organic plasma swirl vortex (pure blue/orange without green shift)
                ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource,
                        AgEffectMaterials.impactAdditiveLayer(), 0.16f, 0.80f, 32, midRgb, 0.56f * camFade, -time * 5.2f);
                // Layer 3: Inner dimensional spiral glyph rings
                ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource,
                        AgEffectMaterials.glyphLayer(), 0.36f, 0.78f, 28, outerRgb, 0.74f * camFade, time * 4.0f);
                // Layer 4: High-energy crisp plasma rim
                ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource,
                        AgEffectMaterials.tubeLayer(), 0.74f, 0.94f, 36, outerRgb, 0.84f * camFade, time * 6.5f);
                ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource,
                        AgEffectMaterials.tubeSoftLayer(), 0.88f, 1.06f, 32, midRgb, 0.44f * camFade, -time * 3.8f);
                poseStack.popPose();
                return;
            }

            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - entity.getYRot()));
            super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
            poseStack.popPose();

            if ("anywhere_door".equals(kind)) {
                poseStack.pushPose();
                poseStack.translate(0.0, 1.12, 0.0);
                poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getYRot()));
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
                poseStack.scale(0.62f, 1.0f, 1.05f);
                ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, AgEffectMaterials.fx4HoloLayer(), 0.05f, 0.78f, 24, 0x98DCFF, 0.45f * camFade, time * 2.2f);
                poseStack.popPose();
            } else if ("plastic_chair".equals(kind) && !entity.getPassengers().isEmpty()) {
                poseStack.pushPose();
                poseStack.translate(0.0, 0.06, 0.0);
                ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, AgEffectMaterials.fx4FlowLayer(), 0.95f, 1.45f, 28, 0x9CEBFF, 0.42f * camFade, time * 3.6f);
                poseStack.popPose();
            } else if ("shield_pylon".equals(kind) || "aim_jammer".equals(kind) || "phase_anchor".equals(kind)
                    || "opila_seal".equals(kind) || "cathedral_choir".equals(kind) || "cube999_bubble".equals(kind)
                    || "rune_stylus".equals(kind)) {
                float r = Math.max(1.8f, entity.radius());
                boolean isMagic = "opila_seal".equals(kind) || "cathedral_choir".equals(kind) || "rune_stylus".equals(kind);
                int rgb = switch (kind) {
                    case "aim_jammer" -> 0xBA5CFF;
                    case "opila_seal", "cathedral_choir", "rune_stylus" -> 0xFFD85C;
                    case "cube999_bubble" -> 0x9C66FF;
                    default -> 0x42E4FF;
                };
                poseStack.pushPose();
                poseStack.translate(0.0, 0.06, 0.0);
                RenderType ringType = isMagic ? AgEffectMaterials.glyphLayer() : AgEffectMaterials.fx4HoloLayer();
                ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, ringType, r - 0.22f, r, 36, rgb, 0.62f * camFade, time * 1.5f);
                if (r >= 4.0f) {
                    ArsenalWorldVfxRenderer.drawShaderHemisphere(poseStack, bufferSource, AgEffectMaterials.impactTranslucentLayer(), r, 18, 8, rgb, 0.16f * camFade);
                }
                poseStack.popPose();
            }
        }
    }

    public static final class CompanionRenderer extends GeoEntityRenderer<ArsenalCompanionEntity> {
        public CompanionRenderer(EntityRendererProvider.Context ctx) {
            super(ctx, ArsenalGeoModels.dynamicByVisualId(ArsenalCompanionEntity::visualItemId, "cleaner_drone"));
            this.shadowRadius = 0.45f;
            addRenderLayer(new ArsenalGlowingLayer<>(this));
        }

        @Override
        public RenderType getRenderType(ArsenalCompanionEntity animatable, ResourceLocation texture,
                                        MultiBufferSource bufferSource, float partialTick) {
            return RenderType.entityCutoutNoCull(texture);
        }
    }

    public static final class GrappleRenderer extends EntityRenderer<ArsenalGrappleEntity> {
        public GrappleRenderer(EntityRendererProvider.Context ctx) {
            super(ctx);
        }

        @Override
        public boolean shouldRender(ArsenalGrappleEntity entity, Frustum frustum, double camX, double camY, double camZ) {
            return true;
        }

        @Override
        public ResourceLocation getTextureLocation(ArsenalGrappleEntity entity) {
            return WHITE_TEX;
        }

        @Override
        public void render(ArsenalGrappleEntity entity, float entityYaw, float partialTick,
                           PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
            Entity owner = entity.getOwner();
            if (owner == null) return;

            Vec3 hookPos = entity.getPosition(partialTick);
            Vec3 ownerPos = owner.getPosition(partialTick).add(0.0, owner.getBbHeight() * 0.62, 0.0);
            Vec3 delta = ownerPos.subtract(hookPos);

            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            float fade = ArsenalWorldVfxRenderer.nearCameraFade(cam, hookPos.add(delta.scale(0.5)));

            int rgb = entity.cableRgb();
            int r = (rgb >> 16) & 0xFF;
            int g = (rgb >> 8) & 0xFF;
            int b = rgb & 0xFF;
            int a = Math.max(24, Math.round(215 * fade));

            VertexConsumer vc = bufferSource.getBuffer(AgEffectMaterials.tubeSoftLayer());
            poseStack.pushPose();
            Matrix4f mat = poseStack.last().pose();
            int segments = 12;
            float thickness = 0.035f;
            for (int i = 0; i < segments; i++) {
                float t0 = i / (float) segments;
                float t1 = (i + 1) / (float) segments;
                Vec3 p0 = delta.scale(t0);
                Vec3 p1 = delta.scale(t1);
                ArsenalWorldVfxRenderer.emitShaderTube(vc, mat, p0, p1, thickness, r, g, b, a);
            }
            ArsenalWorldVfxRenderer.emitShaderTube(vc, mat, new Vec3(0, -0.12, 0), new Vec3(0, 0.12, 0), 0.08f, 255, 245, 200, a);
            poseStack.popPose();
        }
    }
}
