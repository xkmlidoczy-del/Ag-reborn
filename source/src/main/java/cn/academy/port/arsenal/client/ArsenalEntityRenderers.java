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
            String beh = entity.behavior();
            float time = entity.tickCount + partialTick;
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            float fade = ArsenalWorldVfxRenderer.nearCameraFade(cam, entity.position());

            // Energy bolts, sword crescent waves, singularity black holes & capture nets:
            // render as pure ACA GLSL shader VFX instead of flying gun/sword/wand models!
            if (renderShaderProjectileIfEnergy(entity, beh, time, fade, partialTick, poseStack, bufferSource)) {
                return;
            }

            poseStack.pushPose();
            float spin = time * 28.0f;
            if ("babylon_blade".equals(beh)) {
                int elem = entity.elementTag();
                int glowRgb = switch (elem) {
                    case 1 -> 0x62E8FF;
                    case 2 -> 0xFFE656;
                    case 3 -> 0xFF6A28;
                    default -> 0xFFD856;
                };
                int delay = entity.launchDelay();
                int stuck = entity.stuckTicks();
                if (delay > 0) {
                    // Emerging from golden Babylon portal gate!
                    poseStack.pushPose();
                    poseStack.translate(0.0, 0.25, 0.0);
                    poseStack.mulPose(Axis.YP.rotationDegrees(-Mth.lerp(partialTick, entity.yRotO, entity.getYRot())));
                    poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
                    ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, ArsenalWorldVfxRenderer.pureTranslucentLayer(), 0.0f, 0.56f, 20, 0xC87806, 0.78f * fade, time * 1.5f);
                    ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, ArsenalWorldVfxRenderer.pureTranslucentLayer(), 0.0f, 0.28f, 18, 0x220E00, 0.88f * fade, -time * 2.0f);
                    ArsenalWorldVfxRenderer.drawGlyphQuad(poseStack, bufferSource, 0.64f, 0xFFD228, 0.94f * fade, -time * 5.0f);
                    ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, ArsenalWorldVfxRenderer.pureAdditiveLayer(), 0.44f, 0.66f, 22, glowRgb, 0.65f * fade, time * 6.0f);
                    poseStack.popPose();
                } else if (stuck > 0) {
                    // Planted glowing sword forest in ground
                    poseStack.pushPose();
                    poseStack.translate(0.0, 0.04, 0.0);
                    ArsenalWorldVfxRenderer.drawGlyphQuad(poseStack, bufferSource, 0.52f, glowRgb, 0.85f * fade, time * 3.0f);
                    poseStack.popPose();
                    poseStack.mulPose(Axis.YP.rotationDegrees((entity.getId() * 53) % 360));
                    poseStack.mulPose(Axis.XP.rotationDegrees(165.0f)); // Hilt up, blade buried angled into soil!
                    poseStack.scale(0.82f, 0.82f, 0.82f);
                    super.render(entity, entityYaw, partialTick, poseStack, bufferSource, LightTexture.FULL_BRIGHT);
                    poseStack.popPose();
                    return;
                } else {
                    // High-speed golden trail ribbon along velocity vector!
                    Vec3 vel = entity.getDeltaMovement();
                    if (vel.lengthSqr() > 1e-4) {
                        Vec3 dir = vel.normalize();
                        Matrix4f mat = poseStack.last().pose();
                        int tr = (glowRgb >> 16) & 0xFF, tg = (glowRgb >> 8) & 0xFF, tb = glowRgb & 0xFF;
                        ArsenalWorldVfxRenderer.emitShaderTube(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureTranslucentLayer()),
                                mat, dir.scale(-2.1), dir.scale(0.4), 0.11f, tr, tg, tb, Math.round(195 * fade));
                        ArsenalWorldVfxRenderer.emitShaderTube(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                                mat, dir.scale(-1.5), dir.scale(0.5), 0.05f, 255, 245, 195, Math.round(235 * fade));
                    }
                }
                // Orient +Y sword nose-forward along flight yaw & pitch
                poseStack.mulPose(Axis.YP.rotationDegrees(-Mth.lerp(partialTick, entity.yRotO, entity.getYRot())));
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0f + Mth.lerp(partialTick, entity.xRotO, entity.getXRot())));
                poseStack.scale(0.82f, 0.82f, 0.82f);
            } else if ("ident_disc".equals(beh) || "vibranium_shield".equals(beh) || "rebellion_spin".equals(beh) || "slippers".equals(beh)) {
                poseStack.mulPose(Axis.YP.rotationDegrees(spin));
            } else {
                poseStack.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTick, entity.yRotO, entity.getYRot()) - 90.0f));
                poseStack.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partialTick, entity.xRotO, entity.getXRot())));
            }
            super.render(entity, entityYaw, partialTick, poseStack, bufferSource, LightTexture.FULL_BRIGHT);
            poseStack.popPose();
        }

        private static boolean renderShaderProjectileIfEnergy(ArsenalProjectileEntity entity, String beh, float time,
                                                              float fade, float partialTick,
                                                              PoseStack poseStack, MultiBufferSource bufferSource) {
            return switch (beh) {
                case "coil_bolt", "coil_stun" -> {
                    boolean stun = "coil_stun".equals(beh);
                    int r1 = stun ? 185 : 56, g1 = stun ? 92 : 228, b1 = 255;
                    poseStack.pushPose();
                    poseStack.translate(0.0, 0.12, 0.0);
                    Vec3 vel = entity.getDeltaMovement();
                    Vec3 dir = vel.lengthSqr() > 1e-5 ? vel.normalize() : new Vec3(0, 0, 1);
                    Vec3 p0 = dir.scale(-0.65);
                    Vec3 p1 = dir.scale(0.45);
                    Matrix4f mat = poseStack.last().pose();
                    ArsenalWorldVfxRenderer.emitShaderTube(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                            mat, p0, p1, 0.055f, 240, 252, 255, Math.round(235 * fade));
                    ArsenalWorldVfxRenderer.emitShaderTube(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureTranslucentLayer()),
                            mat, p0.scale(1.25), p1.scale(1.1), 0.135f, r1, g1, b1, Math.round(165 * fade));
                    poseStack.popPose();
                    yield true;
                }
                case "singularity_orb" -> {
                    poseStack.pushPose();
                    poseStack.translate(0.0, 0.25, 0.0);
                    // Dark abyss sphere core + tilted swirling accretion disk
                    ArsenalWorldVfxRenderer.drawShaderHemisphere(poseStack, bufferSource,
                            ArsenalWorldVfxRenderer.pureTranslucentLayer(), 0.42f, 16, 8, 0x160524, 0.92f * fade);
                    poseStack.mulPose(Axis.XP.rotationDegrees(180.0f));
                    ArsenalWorldVfxRenderer.drawShaderHemisphere(poseStack, bufferSource,
                            ArsenalWorldVfxRenderer.pureTranslucentLayer(), 0.42f, 16, 8, 0x160524, 0.92f * fade);
                    poseStack.mulPose(Axis.XP.rotationDegrees(-162.0f));
                    ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource,
                            ArsenalWorldVfxRenderer.pureTranslucentLayer(), 0.44f, 1.05f, 28, 0xA848FF, 0.78f * fade, time * 14.0f);
                    ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource,
                            ArsenalWorldVfxRenderer.pureAdditiveLayer(), 0.38f, 0.56f, 24, 0x5CE8FF, 0.85f * fade, -time * 10.0f);
                    poseStack.popPose();
                    yield true;
                }
                case "wire_net" -> {
                    poseStack.pushPose();
                    poseStack.translate(0.0, 0.15, 0.0);
                    poseStack.mulPose(Axis.YP.rotationDegrees(time * 22.0f));
                    ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource,
                            ArsenalWorldVfxRenderer.pureTranslucentLayer(), 0.10f, 0.62f, 20, 0x7CEBFF, 0.80f * fade, time * 8.0f);
                    poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
                    ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource,
                            ArsenalWorldVfxRenderer.pureAdditiveLayer(), 0.36f, 0.54f, 18, 0xE6FAFF, 0.72f * fade, -time * 12.0f);
                    poseStack.popPose();
                    yield true;
                }
                case "lotus_bolt" -> {
                    poseStack.pushPose();
                    poseStack.translate(0.0, 0.18, 0.0);
                    ArsenalWorldVfxRenderer.drawGlyphQuad(poseStack, bufferSource, 0.56f, 0xFF7838, 0.88f * fade, time * 12.0f);
                    poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
                    ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource,
                            ArsenalWorldVfxRenderer.pureAdditiveLayer(), 0.12f, 0.42f, 20, 0xFFE27A, 0.84f * fade, -time * 15.0f);
                    poseStack.popPose();
                    yield true;
                }
                case "ascalon_wave", "zanpakuto_wave", "master_beam", "moon_wave" -> {
                    int outerRgb = switch (beh) {
                        case "zanpakuto_wave" -> 0xFF2848;
                        case "master_beam" -> 0x48D8FF;
                        case "moon_wave" -> 0x62E6FF;
                        default -> 0xFFD868;
                    };
                    int coreRgb = "zanpakuto_wave".equals(beh) ? 0x1A0610 : 0xF0FCFF;
                    int r1 = (outerRgb >> 16) & 0xFF, g1 = (outerRgb >> 8) & 0xFF, b1 = outerRgb & 0xFF;
                    int r2 = (coreRgb >> 16) & 0xFF, g2 = (coreRgb >> 8) & 0xFF, b2 = coreRgb & 0xFF;

                    poseStack.pushPose();
                    poseStack.translate(0.0, 0.25, 0.0);
                    float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
                    poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
                    if ("zanpakuto_wave".equals(beh)) {
                        poseStack.mulPose(Axis.ZP.rotationDegrees(72.0f)); // vertical/diagonal Getsuga crescent!
                    }
                    Matrix4f mat = poseStack.last().pose();
                    int segs = 10;
                    float span = "moon_wave".equals(beh) ? 1.55f : 1.25f;
                    Vec3[] arc = new Vec3[segs + 1];
                    for (int i = 0; i <= segs; i++) {
                        double ang = -Math.PI * 0.42 + (Math.PI * 0.84 * i) / segs;
                        arc[i] = new Vec3(Math.sin(ang) * span, 0.0, Math.cos(ang) * 0.65 - 0.25);
                    }
                    VertexConsumer outerVc = bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureTranslucentLayer());
                    for (int i = 0; i < segs; i++) {
                        float taper = Mth.sin((float) Math.PI * ((i + 0.5f) / segs));
                        ArsenalWorldVfxRenderer.emitShaderTube(outerVc, mat, arc[i], arc[i + 1],
                                0.05f + 0.16f * taper, r1, g1, b1, Math.round(210 * fade));
                    }
                    VertexConsumer coreVc = bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer());
                    for (int i = 0; i < segs; i++) {
                        float taper = Mth.sin((float) Math.PI * ((i + 0.5f) / segs));
                        ArsenalWorldVfxRenderer.emitShaderTube(coreVc, mat, arc[i], arc[i + 1],
                                0.025f + 0.075f * taper, r2, g2, b2, Math.round(235 * fade));
                    }
                    poseStack.popPose();
                    yield true;
                }
                default -> false;
            };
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
                        ArsenalWorldVfxRenderer.pureTranslucentLayer(), 0.0f, 0.72f, 32, coreRgb, 0.88f * camFade, time * 1.5f);
                // Layer 2: Counter-rotating organic plasma swirl vortex (pure blue/orange without green shift)
                ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource,
                        ArsenalWorldVfxRenderer.pureTranslucentLayer(), 0.16f, 0.80f, 32, midRgb, 0.62f * camFade, -time * 5.2f);
                // Layer 3: Inner dimensional spiral glyph rings
                ArsenalWorldVfxRenderer.drawGlyphQuad(poseStack, bufferSource, 0.82f, outerRgb, 0.84f * camFade, time * 4.0f);
                // Layer 4: High-energy crisp plasma rim
                ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource,
                        ArsenalWorldVfxRenderer.pureAdditiveLayer(), 0.74f, 0.96f, 36, outerRgb, 0.84f * camFade, time * 6.5f);
                ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource,
                        ArsenalWorldVfxRenderer.pureTranslucentLayer(), 0.88f, 1.06f, 32, midRgb, 0.48f * camFade, -time * 3.8f);
                poseStack.popPose();
                return;
            }

            if ("enkidu_chains".equals(kind)) {
                Matrix4f mat = poseStack.last().pose();
                Vec3 center = new Vec3(0, 0.85, 0);
                for (int i = 0; i < 6; i++) {
                    double ang = (Math.PI * 2.0 * i) / 6.0 + time * 0.06;
                    Vec3 anchor = new Vec3(Math.cos(ang) * 2.6, 1.15 + ((i % 2 == 0) ? 0.8 : -0.4), Math.sin(ang) * 2.6);
                    ArsenalWorldVfxRenderer.emitShaderTube(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureTranslucentLayer()), mat, anchor, center,
                            0.068f, 228, 152, 16, Math.round(235 * camFade));
                    ArsenalWorldVfxRenderer.emitShaderTube(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()), mat, anchor, center,
                            0.036f, 255, 224, 72, Math.round(235 * camFade));
                    poseStack.pushPose();
                    poseStack.translate(anchor.x, anchor.y, anchor.z);
                    poseStack.mulPose(Axis.YP.rotationDegrees((float) -Math.toDegrees(ang) + 90.0f));
                    poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
                    ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, ArsenalWorldVfxRenderer.pureTranslucentLayer(), 0.0f, 0.44f, 18, 0xB86A04, 0.76f * camFade, time * 2.0f);
                    ArsenalWorldVfxRenderer.drawGlyphQuad(poseStack, bufferSource, 0.50f, 0xFFD428, 0.92f * camFade, time * 4.0f);
                    poseStack.popPose();
                }
                return;
            }
            if ("babylon_defense".equals(kind)) {
                for (int i = 0; i < 6; i++) {
                    double ang = (Math.PI * 2.0 * i) / 6.0 + time * 0.08;
                    double gx = Math.cos(ang) * 1.85;
                    double gz = Math.sin(ang) * 1.85;
                    poseStack.pushPose();
                    poseStack.translate(gx, 0.25 + 0.18 * Mth.sin(time * 0.2f + i), gz);
                    poseStack.mulPose(Axis.YP.rotationDegrees((float) -Math.toDegrees(ang) + 90.0f));
                    poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
                    ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, ArsenalWorldVfxRenderer.pureTranslucentLayer(), 0.0f, 0.42f, 18, 0xC87806, 0.76f * camFade, time * 1.5f);
                    ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, ArsenalWorldVfxRenderer.pureTranslucentLayer(), 0.0f, 0.22f, 16, 0x220E00, 0.88f * camFade, -time * 2.0f);
                    ArsenalWorldVfxRenderer.drawGlyphQuad(poseStack, bufferSource, 0.48f, 0xFFD228, 0.92f * camFade, -time * 5.0f + i * 22f);
                    poseStack.popPose();
                }
                return;
            }
            if ("elder_lumos".equals(kind)) {
                ArsenalWorldVfxRenderer.drawShaderHemisphere(poseStack, bufferSource, ArsenalWorldVfxRenderer.pureAdditiveLayer(), 0.24f, 12, 6, 0xFFF6C4, 0.92f * camFade);
                poseStack.mulPose(Axis.XP.rotationDegrees(180.0f));
                ArsenalWorldVfxRenderer.drawShaderHemisphere(poseStack, bufferSource, ArsenalWorldVfxRenderer.pureAdditiveLayer(), 0.24f, 12, 6, 0xFFF6C4, 0.92f * camFade);
                return;
            }

            poseStack.pushPose();
            poseStack.mulPose(Axis.YP.rotationDegrees(180.0f - entity.getYRot()));
            super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
            poseStack.popPose();

            if ("hiraishin_kunai".equals(kind)) {
                poseStack.pushPose();
                poseStack.translate(0.0, 0.08, 0.0);
                ArsenalWorldVfxRenderer.drawGlyphQuad(poseStack, bufferSource, 0.68f, 0xFFE256, 0.88f * camFade, time * 3.8f);
                poseStack.popPose();
            } else if ("anywhere_door".equals(kind)) {
                poseStack.pushPose();
                poseStack.translate(0.0, 1.12, 0.0);
                poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getYRot()));
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
                poseStack.scale(0.62f, 1.0f, 1.05f);
                ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, ArsenalWorldVfxRenderer.pureTranslucentLayer(), 0.05f, 0.78f, 24, 0x98DCFF, 0.45f * camFade, time * 2.2f);
                poseStack.popPose();
            } else if ("plastic_chair".equals(kind) && !entity.getPassengers().isEmpty()) {
                poseStack.pushPose();
                poseStack.translate(0.0, 0.06, 0.0);
                ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, ArsenalWorldVfxRenderer.pureTranslucentLayer(), 0.95f, 1.45f, 28, 0x9CEBFF, 0.42f * camFade, time * 3.6f);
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
                if (isMagic) {
                    ArsenalWorldVfxRenderer.drawGlyphQuad(poseStack, bufferSource, r, rgb, 0.72f * camFade, time * 1.5f);
                } else {
                    ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, ArsenalWorldVfxRenderer.pureAdditiveLayer(), r - 0.22f, r, 36, rgb, 0.62f * camFade, time * 1.5f);
                }
                if (r >= 4.0f) {
                    ArsenalWorldVfxRenderer.drawShaderHemisphere(poseStack, bufferSource, ArsenalWorldVfxRenderer.pureTranslucentLayer(), r, 18, 8, rgb, 0.16f * camFade);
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
