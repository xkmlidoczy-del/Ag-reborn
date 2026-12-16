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
import net.minecraft.world.entity.LivingEntity;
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
            addRenderLayer(new ArsenalGlassLayer<>(this));
            addRenderLayer(new ArsenalGlowingLayer<>(this));
        }

        @Override
        public RenderType getRenderType(ArsenalProjectileEntity animatable, ResourceLocation texture,
                                        MultiBufferSource bufferSource, float partialTick) {
            return ArsenalPbrMaterials.entityCutout(texture);
        }

        @Override
        public void render(ArsenalProjectileEntity entity, float entityYaw, float partialTick,
                           PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
            String beh = entity.behavior();
            float time = entity.tickCount + partialTick;
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            float fade = ArsenalWorldVfxRenderer.nearCameraFade(cam, entity.position());

            // Energy bolts, Dark Matter feathers, talismans, sword crescent waves, singularity black holes & capture nets:
            // render as pure ACA GLSL shader VFX instead of flying gun/armor/wand models!
            if (renderShaderProjectileIfEnergy(entity, beh, time, fade, partialTick, poseStack, bufferSource)) {
                return;
            }

            float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
            float pitch = Mth.lerp(partialTick, entity.xRotO, entity.getXRot());
            float spin = time * 30.0f;

            poseStack.pushPose();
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
                    poseStack.pushPose();
                    poseStack.translate(0.0, 0.25, 0.0);
                    poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
                    poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
                    ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, ArsenalWorldVfxRenderer.pureTranslucentLayer(), 0.0f, 0.56f, 20, 0xC87806, 0.78f * fade, time * 1.5f);
                    ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, ArsenalWorldVfxRenderer.pureTranslucentLayer(), 0.0f, 0.28f, 18, 0x220E00, 0.88f * fade, -time * 2.0f);
                    ArsenalWorldVfxRenderer.drawGlyphQuad(poseStack, bufferSource, 0.64f, 0xFFD228, 0.94f * fade, -time * 5.0f);
                    ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, ArsenalWorldVfxRenderer.pureAdditiveLayer(), 0.44f, 0.66f, 22, glowRgb, 0.65f * fade, time * 6.0f);
                    poseStack.popPose();
                } else if (stuck > 0) {
                    poseStack.pushPose();
                    poseStack.translate(0.0, 0.04, 0.0);
                    ArsenalWorldVfxRenderer.drawGlyphQuad(poseStack, bufferSource, 0.52f, glowRgb, 0.85f * fade, time * 3.0f);
                    poseStack.popPose();
                    poseStack.mulPose(Axis.YP.rotationDegrees((entity.getId() * 53) % 360));
                    poseStack.mulPose(Axis.XP.rotationDegrees(165.0f));
                    poseStack.scale(0.82f, 0.82f, 0.82f);
                    super.render(entity, entityYaw, partialTick, poseStack, bufferSource, LightTexture.FULL_BRIGHT);
                    poseStack.popPose();
                    return;
                } else {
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
                poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0f + pitch));
                poseStack.scale(0.82f, 0.82f, 0.82f);
            } else if ("vibranium_shield".equals(beh) || "ident_disc".equals(beh)) {
                // Model is upright in XY plane: lay flat horizontally (XP 90) with slight bank and spin around ZP like a true frisbee!
                int trailRgb = "ident_disc".equals(beh) ? 0x3CE8FF : 0x7A9CFF;
                poseStack.pushPose();
                poseStack.translate(0.0, 0.16, 0.0);
                ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource,
                        ArsenalWorldVfxRenderer.pureAdditiveLayer(), 0.34f, 0.56f, 22, trailRgb, 0.72f * fade, -spin * 1.3f);
                poseStack.popPose();

                poseStack.translate(0.0, 0.16, 0.0);
                poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
                poseStack.mulPose(Axis.ZP.rotationDegrees(10.0f));
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
                poseStack.mulPose(Axis.ZP.rotationDegrees(spin * 1.45f));
                poseStack.translate(0.0, -0.5, 0.0);
            } else if ("rebellion_spin".equals(beh)) {
                // Model blade points along +Y: lay flat horizontally (XP 90) and spin rapidly like Dante's Round-Trip buzzsaw!
                poseStack.pushPose();
                poseStack.translate(0.0, 0.25, 0.0);
                ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource,
                        ArsenalWorldVfxRenderer.pureAdditiveLayer(), 0.65f, 1.28f, 26, 0xFF3850, 0.78f * fade, spin * 1.5f);
                poseStack.popPose();

                poseStack.translate(0.0, 0.25, 0.0);
                poseStack.mulPose(Axis.YP.rotationDegrees(spin * 1.65f));
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
                poseStack.translate(0.0, -0.85, 0.0);
            } else if ("mjolnir_throw".equals(beh)) {
                // Orient +Y hammer head-first along flight trajectory + trailing thunder arc!
                Vec3 vel = entity.getDeltaMovement();
                if (vel.lengthSqr() > 1e-4) {
                    Vec3 dir = vel.normalize();
                    Matrix4f mat = poseStack.last().pose();
                    ArsenalWorldVfxRenderer.emitFlowCylinder(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                            mat, dir.scale(-1.65), dir.scale(0.25), 0.03f, 0.10f, 8, 0x7AE8FF, 0.88f * fade);
                }
                poseStack.translate(0.0, 0.20, 0.0);
                poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0f + pitch));
                poseStack.mulPose(Axis.YP.rotationDegrees(time * 18.0f));
            } else if ("slippers".equals(beh)) {
                // End-over-end boomerang slipper tumble along throw direction!
                poseStack.translate(0.0, 0.15, 0.0);
                poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
                poseStack.mulPose(Axis.XP.rotationDegrees(spin * 1.35f));
                poseStack.translate(0.0, -0.2, 0.0);
            } else {
                poseStack.mulPose(Axis.YP.rotationDegrees(-yaw));
                poseStack.mulPose(Axis.XP.rotationDegrees(pitch));
            }
            super.render(entity, entityYaw, partialTick, poseStack, bufferSource, LightTexture.FULL_BRIGHT);
            poseStack.popPose();
        }

        private static boolean renderShaderProjectileIfEnergy(ArsenalProjectileEntity entity, String beh, float time,
                                                              float fade, float partialTick,
                                                              PoseStack poseStack, MultiBufferSource bufferSource) {
            return switch (beh) {
                case "coil_bolt", "coil_stun", "pulse_missile" -> {
                    boolean stun = "coil_stun".equals(beh);
                    boolean missile = "pulse_missile".equals(beh);
                    int r1 = missile ? 255 : (stun ? 185 : 92);
                    int g1 = missile ? 168 : (stun ? 96 : 220);
                    int b1 = missile ? 64 : 248;
                    poseStack.pushPose();
                    poseStack.translate(0.0, 0.08, 0.0);
                    Vec3 vel = entity.getDeltaMovement();
                    Vec3 dir = vel.lengthSqr() > 1e-5 ? vel.normalize() : new Vec3(0, 0, 1);
                    double tailLen = missile ? 1.35 : 1.55;
                    Vec3 p0 = dir.scale(-tailLen);
                    Vec3 p1 = dir.scale(0.42);
                    Matrix4f mat = poseStack.last().pose();
                    ArsenalWorldVfxRenderer.emitFlowCylinder(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                            mat, p0.scale(0.75), p1, 0.012f, 0.034f, 8, 0xF4FCFF, 0.94f * fade);
                    int wakeRgb = ((r1 & 0xFF) << 16) | ((g1 & 0xFF) << 8) | (b1 & 0xFF);
                    ArsenalWorldVfxRenderer.emitFlowCylinder(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureTranslucentLayer()),
                            mat, p0, p1.scale(1.05), 0.018f, missile ? 0.095f : 0.072f, 10, wakeRgb, 0.72f * fade);
                    if (missile) {
                        ArsenalWorldVfxRenderer.emitHelicalRibbon(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                                mat, p0, p1, 0.11f, 0.028f, 1.8f, 14, time * 0.9f, 0x7AD8F0, 0.80f * fade);
                    }
                    poseStack.popPose();
                    yield true;
                }
                case "dm_feather" -> {
                    // Sleek Kakine Teitoku Dark Matter Feather-Lance (replaces 12 full-size 6-wing chestplates flying sideways!)
                    poseStack.pushPose();
                    poseStack.translate(0.0, 0.10, 0.0);
                    Vec3 vel = entity.getDeltaMovement();
                    Vec3 dir = vel.lengthSqr() > 1e-5 ? vel.normalize() : new Vec3(0, 0, 1);
                    Vec3 tail = dir.scale(-1.25);
                    Vec3 mid = dir.scale(-0.20);
                    Vec3 tip = dir.scale(0.55);
                    Matrix4f mat = poseStack.last().pose();
                    // Dark-obsidian / violet outer feather vane + crystalline ice-white core lance
                    ArsenalWorldVfxRenderer.emitFlowCylinder(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureTranslucentLayer()),
                            mat, tail, mid, 0.015f, 0.115f, 6, 0x26143E, 0.88f * fade);
                    ArsenalWorldVfxRenderer.emitFlowCylinder(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureTranslucentLayer()),
                            mat, mid, tip, 0.115f, 0.008f, 6, 0x9E6BFF, 0.86f * fade);
                    ArsenalWorldVfxRenderer.emitFlowCylinder(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                            mat, tail.scale(0.65), tip, 0.010f, 0.036f, 6, 0xDFF8FF, 0.96f * fade);
                    poseStack.popPose();
                    yield true;
                }
                case "flame_rune" -> {
                    // Stiyl Magnus Blazing Runic Talisman Dart + Ember Wake!
                    poseStack.pushPose();
                    poseStack.translate(0.0, 0.12, 0.0);
                    Vec3 vel = entity.getDeltaMovement();
                    Vec3 dir = vel.lengthSqr() > 1e-5 ? vel.normalize() : new Vec3(0, 0, 1);
                    Vec3 p0 = dir.scale(-1.15);
                    Vec3 p1 = dir.scale(0.38);
                    Matrix4f mat = poseStack.last().pose();
                    ArsenalWorldVfxRenderer.emitFlowCylinder(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureTranslucentLayer()),
                            mat, p0, p1, 0.025f, 0.095f, 6, 0xFF4E24, 0.84f * fade);
                    ArsenalWorldVfxRenderer.emitFlowCylinder(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                            mat, p0.scale(0.6), p1, 0.015f, 0.045f, 6, 0xFFE680, 0.95f * fade);
                    ArsenalWorldVfxRenderer.emitHelicalRibbon(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                            mat, p0, p1, 0.12f, 0.030f, 1.6f, 12, time * 0.85f, 0xFF8830, 0.82f * fade);
                    poseStack.popPose();
                    yield true;
                }
                case "singularity_orb" -> {
                    poseStack.pushPose();
                    poseStack.translate(0.0, 0.25, 0.0);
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
                    Vec3 vel = entity.getDeltaMovement();
                    Vec3 dir = vel.lengthSqr() > 1e-5 ? vel.normalize() : new Vec3(0, 0, 1);
                    Vec3 upRef = Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
                    Vec3 right = dir.cross(upRef).normalize();
                    Vec3 up = right.cross(dir).normalize();
                    Matrix4f mat = poseStack.last().pose();
                    // Flying 4-corner spread net mesh perpendicular to flight vector!
                    double spread = Mth.clamp(0.18 + time * 0.045, 0.18, 0.62);
                    Vec3[] corners = new Vec3[4];
                    for (int k = 0; k < 4; k++) {
                        double a = k * (Math.PI * 0.5) + time * 0.35;
                        corners[k] = right.scale(Math.cos(a) * spread).add(up.scale(Math.sin(a) * spread));
                    }
                    for (int k = 0; k < 4; k++) {
                        ArsenalWorldVfxRenderer.emitFlowCylinder(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                                mat, corners[k], corners[(k + 1) % 4], 0.022f, 0.022f, 6, 0x7CEBFF, 0.88f * fade);
                        ArsenalWorldVfxRenderer.emitFlowCylinder(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureTranslucentLayer()),
                                mat, dir.scale(-0.35), corners[k], 0.016f, 0.016f, 6, 0xE6FAFF, 0.76f * fade);
                    }
                    poseStack.popPose();
                    yield true;
                }
                case "lotus_bolt" -> {
                    poseStack.pushPose();
                    poseStack.translate(0.0, 0.18, 0.0);
                    Vec3 vel = entity.getDeltaMovement();
                    Vec3 dir = vel.lengthSqr() > 1e-5 ? vel.normalize() : new Vec3(0, 0, 1);
                    Matrix4f mat = poseStack.last().pose();
                    ArsenalWorldVfxRenderer.emitFlowCylinder(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                            mat, dir.scale(-0.95), dir.scale(0.35), 0.02f, 0.075f, 8, 0xFFF2B8, 0.94f * fade);
                    ArsenalWorldVfxRenderer.emitHelicalRibbon(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                            mat, dir.scale(-0.95), dir.scale(0.30), 0.18f, 0.045f, 1.5f, 14, time * 0.75f, 0x8AE0FF, 0.86f * fade);
                    poseStack.popPose();
                    yield true;
                }
                case "ascalon_wave", "zanpakuto_wave", "master_beam", "moon_wave" -> {
                    int outerRgb = switch (beh) {
                        case "zanpakuto_wave" -> 0xFF2244;
                        case "master_beam" -> 0x3CE8FF;
                        case "moon_wave" -> 0x5CE6FF;
                        default -> 0xFFD44A;
                    };
                    int coreRgb = "zanpakuto_wave".equals(beh) ? 0xFF7A96 : 0xF5FEFF;
                    poseStack.pushPose();
                    poseStack.translate(0.0, 0.28, 0.0);
                    float yaw = Mth.lerp(partialTick, entity.yRotO, entity.getYRot());
                    poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
                    if ("zanpakuto_wave".equals(beh)) {
                        poseStack.mulPose(Axis.ZP.rotationDegrees(72.0f));
                    } else if ("ascalon_wave".equals(beh)) {
                        poseStack.mulPose(Axis.ZP.rotationDegrees(-24.0f));
                    }
                    Matrix4f mat = poseStack.last().pose();
                    float radius = "moon_wave".equals(beh) ? 1.65f : 1.38f;
                    Vec3 center = new Vec3(0, 0, -radius * 0.55);
                    Vec3 fwd = new Vec3(0, 0, 1);
                    Vec3 up = new Vec3(0, 1, 0);
                    ArsenalWorldVfxRenderer.emitSlashRibbonArc(
                            bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureTranslucentLayer()),
                            mat, center, fwd, up, radius, 2.35f, radius * 0.48f, 24, outerRgb, 0.90f * fade);
                    ArsenalWorldVfxRenderer.emitSlashRibbonArc(
                            bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                            mat, center, fwd, up, radius * 1.02f, 2.20f, radius * 0.24f, 24, coreRgb, 0.96f * fade);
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
            addRenderLayer(new ArsenalGlassLayer<>(this));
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
            if (("portal_blue".equals(kind) || "portal_orange".equals(kind) || "cube999_bubble".equals(kind))
                    && !ArsenalPbrMaterials.isPbrActive()) {
                return RenderType.entityTranslucent(texture);
            }
            return ArsenalPbrMaterials.entityCutout(texture);
        }

        @Override
        public void render(ArsenalFieldEntity entity, float entityYaw, float partialTick,
                           PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
            String kind = entity.fieldKind();
            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            float camFade = ArsenalWorldVfxRenderer.nearCameraFade(cam, entity.position());
            float time = entity.tickCount + partialTick;

            if ("portal_blue".equals(kind) || "portal_orange".equals(kind)) {
                boolean orange = "portal_orange".equals(kind);
                boolean horizontal = entity.subMode() >= 2;
                int outerRgb = orange ? 0xFF6A10 : 0x18B4FF;
                int midRgb = orange ? 0xFFAD28 : 0x72E4FF;
                int coreRgb = orange ? 0x2A0B02 : 0x041226;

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
                    poseStack.scale(0.84f * spring, 1.0f, 1.32f * spring);
                }

                ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource,
                        ArsenalWorldVfxRenderer.pureTranslucentLayer(), 0.0f, 0.72f, 32, coreRgb, 0.88f * camFade, time * 1.5f);
                ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource,
                        ArsenalWorldVfxRenderer.pureTranslucentLayer(), 0.16f, 0.80f, 32, midRgb, 0.62f * camFade, -time * 5.2f);
                ArsenalWorldVfxRenderer.drawGlyphQuad(poseStack, bufferSource, 0.82f, outerRgb, 0.84f * camFade, time * 4.0f);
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
                ArsenalWorldVfxRenderer.drawShaderHemisphere(poseStack, bufferSource, ArsenalWorldVfxRenderer.pureAdditiveLayer(), 0.18f, 12, 6, 0xFFF6C4, 0.92f * camFade);
                poseStack.mulPose(Axis.XP.rotationDegrees(180.0f));
                ArsenalWorldVfxRenderer.drawShaderHemisphere(poseStack, bufferSource, ArsenalWorldVfxRenderer.pureAdditiveLayer(), 0.18f, 12, 6, 0xFFF6C4, 0.92f * camFade);
                return;
            }
            if ("mirage_decoy".equals(kind)) {
                float pulse = 1.0f + 0.04f * Mth.sin(time * 0.25f);
                Matrix4f mat = poseStack.last().pose();
                ArsenalWorldVfxRenderer.emitFlowCylinder(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureTranslucentLayer()),
                        mat, new Vec3(0, 0.08, 0), new Vec3(0, 1.32, 0), 0.36f, 0.28f, 16, 0x7AE8FF, 0.48f * camFade);
                ArsenalWorldVfxRenderer.emitFlowCylinder(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureTranslucentLayer()),
                        mat, new Vec3(0, 1.32, 0), new Vec3(0, 1.85, 0), 0.24f, 0.16f, 14, 0xD68CFF, 0.54f * camFade);
                ArsenalWorldVfxRenderer.emitHelicalRibbon(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                        mat, new Vec3(0, 0.10, 0), new Vec3(0, 1.88, 0), 0.42f, 0.055f, 2.0f, 24, time * 0.32f, 0x9CF4FF, 0.68f * camFade);
                poseStack.pushPose();
                poseStack.translate(0.0, 1.08, 0.0);
                poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getYRot()));
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
                poseStack.scale(0.76f * pulse, 1.0f, 1.18f * pulse);
                ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource,
                        ArsenalWorldVfxRenderer.pureTranslucentLayer(), 0.0f, 0.76f, 28, 0x3AC8FF, 0.36f * camFade, time * 1.8f);
                ArsenalWorldVfxRenderer.drawGlyphQuad(poseStack, bufferSource, 0.84f, 0xE29CFF, 0.78f * camFade, -time * 3.2f);
                poseStack.popPose();
                return;
            }

            poseStack.pushPose();
            float lerpedYaw = Mth.rotLerp(partialTick, entity.yRotO, entity.getYRot());
            poseStack.mulPose(Axis.YP.rotationDegrees(-lerpedYaw));
            super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
            poseStack.popPose();

            Matrix4f mat = poseStack.last().pose();
            if ("hiraishin_kunai".equals(kind)) {
                // Vertical golden Flying Thunder God seal ribbon rising gently from the planted kunai
                ArsenalWorldVfxRenderer.emitHelicalRibbon(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                        mat, new Vec3(0, 0.06, 0), new Vec3(0, 0.85, 0), 0.26f, 0.032f, 1.4f, 14, time * 0.32f, 0xFFE256, 0.82f * camFade);
            } else if ("anywhere_door".equals(kind)) {
                poseStack.pushPose();
                poseStack.translate(0.0, 1.12, 0.0);
                poseStack.mulPose(Axis.YP.rotationDegrees(-entity.getYRot()));
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
                poseStack.scale(0.62f, 1.0f, 1.05f);
                ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, ArsenalWorldVfxRenderer.pureTranslucentLayer(), 0.05f, 0.78f, 24, 0x98DCFF, 0.45f * camFade, time * 2.2f);
                poseStack.popPose();
            } else if ("plastic_chair".equals(kind) && !entity.getPassengers().isEmpty()) {
                // Gentle rising Vergil storm wind-threads around the seated player (no flat ground ring!)
                ArsenalWorldVfxRenderer.emitHelicalRibbon(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                        mat, new Vec3(0, 0.08, 0), new Vec3(0, 1.35, 0), 0.92f, 0.035f, 1.2f, 18, time * 0.24f, 0x9CEBFF, 0.45f * camFade);
            } else if ("beat_speaker".equals(kind)) {
                // Live rhythmic equalizer bars & forward directional bass pulse directly on the speaker entity!
                float beat = 0.55f + 0.45f * Mth.abs(Mth.sin(time * 0.314f));
                for (int b = -2; b <= 2; b++) {
                    float barH = 0.35f + 0.55f * Mth.abs(Mth.sin(time * 0.314f + b * 0.9f));
                    double bx = b * 0.18;
                    ArsenalWorldVfxRenderer.emitFlowCylinder(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                            mat, new Vec3(bx, 0.78, 0), new Vec3(bx, 0.78 + barH, 0),
                            0.038f, 0.024f, 6, ((b & 1) == 0 ? 0x38F2FF : 0xFF48D4), 0.84f * camFade);
                }
                float waveR = 0.8f + ((time * 0.22f) % 4.2f);
                float waveA = (1.0f - (waveR / 5.2f)) * 0.52f * beat * camFade;
                poseStack.pushPose();
                poseStack.translate(0.0, 0.42, 0.0);
                ArsenalWorldVfxRenderer.drawDissolveShockRing(poseStack, bufferSource,
                        ArsenalWorldVfxRenderer.pureAdditiveLayer(), Math.max(0.2f, waveR - 0.16f), waveR, 0.08f, 24, 0x38F2FF, waveA, time * 2.0f);
                poseStack.popPose();
            } else if ("aim_jammer".equals(kind)) {
                ArsenalWorldVfxRenderer.emitFlowCylinder(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                        mat, new Vec3(0, 0.42, 0), new Vec3(0, 2.35, 0), 0.068f, 0.020f, 10, 0xBA5CFF, 0.78f * camFade);
                ArsenalWorldVfxRenderer.emitHelicalRibbon(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                        mat, new Vec3(0, 0.35, 0), new Vec3(0, 2.25, 0), 0.34f, 0.042f, 2.4f, 20, time * 0.38f, 0x7AD8F0, 0.72f * camFade);
                float pulseR = 0.65f + ((time * 0.18f) % 3.8f);
                float pulseFade = (1.0f - ((pulseR - 0.65f) / 3.8f)) * 0.68f * camFade;
                poseStack.pushPose();
                poseStack.translate(0.0, 0.55, 0.0);
                ArsenalWorldVfxRenderer.drawDissolveShockRing(poseStack, bufferSource,
                        ArsenalWorldVfxRenderer.pureAdditiveLayer(), Math.max(0.15f, pulseR - 0.18f), pulseR, 0.12f, 28, 0xBA5CFF, pulseFade, time * 4.0f);
                poseStack.popPose();
            } else if ("cube999_bubble".equals(kind)) {
                // 999 Safe Observation Bubble: rotating 3D hypercube wireframe + subtle violet phase dome!
                float r = Math.max(4.0f, entity.radius());
                float hs = r * 0.52f;
                double spin = time * 0.03;
                double cs = Math.cos(spin), sn = Math.sin(spin);
                double[][] corners = {
                        {-1, 0, -1}, {1, 0, -1}, {1, 1.35, -1}, {-1, 1.35, -1},
                        {-1, 0,  1}, {1, 0,  1}, {1, 1.35,  1}, {-1, 1.35,  1}
                };
                int[][] edges = {
                        {0, 1}, {1, 2}, {2, 3}, {3, 0},
                        {4, 5}, {5, 6}, {6, 7}, {7, 4},
                        {0, 4}, {1, 5}, {2, 6}, {3, 7}
                };
                Vec3[] pts = new Vec3[8];
                for (int i = 0; i < 8; i++) {
                    double lx = corners[i][0] * hs, ly = corners[i][1] * hs, lz = corners[i][2] * hs;
                    pts[i] = new Vec3(lx * cs - lz * sn, ly + 0.08, lx * sn + lz * cs);
                }
                for (int[] e : edges) {
                    ArsenalWorldVfxRenderer.emitFlowCylinder(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                            mat, pts[e[0]], pts[e[1]], 0.042f, 0.042f, 6, 0x48ECFF, 0.65f * camFade);
                }
                poseStack.pushPose();
                poseStack.translate(0.0, 0.05, 0.0);
                ArsenalWorldVfxRenderer.drawShaderHemisphere(poseStack, bufferSource,
                        ArsenalWorldVfxRenderer.pureTranslucentLayer(), r, 20, 8, 0x9C66FF, 0.16f * camFade);
                poseStack.popPose();
            } else if ("opila_seal".equals(kind)) {
                // Opila Sanctuary: 8 vertical golden boundary light pillars (distinct from sci-fi Voronoi dome!)
                float r = Math.max(4.0f, entity.radius());
                for (int i = 0; i < 8; i++) {
                    double ang = i * (Math.PI * 0.25) + time * 0.008;
                    Vec3 p0 = new Vec3(Math.cos(ang) * r, 0.05, Math.sin(ang) * r);
                    Vec3 p1 = p0.add(0, 2.4 + 0.25 * Mth.sin(time * 0.12f + i), 0);
                    ArsenalWorldVfxRenderer.emitFlowCylinder(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                            mat, p0, p1, 0.075f, 0.025f, 8, 0xFFDA5C, 0.68f * camFade);
                }
            } else if ("cathedral_choir".equals(kind)) {
                // Cathedral Choir: 12-spoke stained-glass rose window radial beams + soft golden choir columns!
                float r = Math.max(4.0f, entity.radius());
                poseStack.pushPose();
                poseStack.translate(0.0, 0.06, 0.0);
                ArsenalWorldVfxRenderer.drawGlyphQuad(poseStack, bufferSource, Math.min(r * 0.55f, 6.5f), 0xFFF2B8, 0.64f * camFade, time * 1.1f);
                poseStack.popPose();
                for (int i = 0; i < 6; i++) {
                    double ang = i * (Math.PI / 3.0) - time * 0.01;
                    Vec3 p0 = new Vec3(Math.cos(ang) * r, 0.06, Math.sin(ang) * r);
                    ArsenalWorldVfxRenderer.emitFlowCylinder(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureTranslucentLayer()),
                            mat, p0, p0.add(0, 3.2, 0), 0.11f, 0.03f, 8, 0x88D8FF, 0.54f * camFade);
                }
            } else if ("rune_stylus".equals(kind)) {
                int mode = entity.subMode();
                int col = mode == 1 ? 0x70FFD6 : (mode == 2 ? 0x88C8FF : 0xFFD858);
                poseStack.pushPose();
                poseStack.translate(0.0, 0.05, 0.0);
                ArsenalWorldVfxRenderer.drawGlyphQuad(poseStack, bufferSource, Math.max(1.6f, entity.radius()), col, 0.78f * camFade, time * 1.8f);
                poseStack.popPose();
                if (mode == 1) {
                    ArsenalWorldVfxRenderer.emitHelicalRibbon(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                            mat, new Vec3(0, 0.08, 0), new Vec3(0, 1.35, 0), 0.85f, 0.045f, 1.4f, 16, time * 0.45f, col, 0.68f * camFade);
                }
            } else if ("shield_pylon".equals(kind) || "phase_anchor".equals(kind)) {
                float r = Math.max(2.5f, entity.radius());
                int rgb = "phase_anchor".equals(kind) ? 0x7AD8F0 : 0x42E4FF;
                poseStack.pushPose();
                poseStack.translate(0.0, 0.06, 0.0);
                ArsenalWorldVfxRenderer.drawShaderHemisphere(poseStack, bufferSource,
                        ArsenalWorldVfxRenderer.pureTranslucentLayer(), r, 20, 8, rgb, 0.18f * camFade);
                poseStack.popPose();
            }
        }
    }

    public static final class CompanionRenderer extends GeoEntityRenderer<ArsenalCompanionEntity> {
        public CompanionRenderer(EntityRendererProvider.Context ctx) {
            super(ctx, ArsenalGeoModels.dynamicByVisualId(ArsenalCompanionEntity::visualItemId, "cleaner_drone"));
            this.shadowRadius = 0.45f;
            addRenderLayer(new ArsenalGlassLayer<>(this));
            addRenderLayer(new ArsenalGlowingLayer<>(this));
        }

        @Override
        public RenderType getRenderType(ArsenalCompanionEntity animatable, ResourceLocation texture,
                                        MultiBufferSource bufferSource, float partialTick) {
            return ArsenalPbrMaterials.entityCutout(texture);
        }

        @Override
        public void render(ArsenalCompanionEntity entity, float entityYaw, float partialTick,
                           PoseStack poseStack, MultiBufferSource bufferSource, int packedLight) {
            super.render(entity, entityYaw, partialTick, poseStack, bufferSource, packedLight);
            String vid = entity.visualItemId();
            if ("astral_wolf".equals(vid)) {
                Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
                float fade = ArsenalWorldVfxRenderer.nearCameraFade(cam, entity.position());
                float time = entity.tickCount + partialTick;
                Matrix4f mat = poseStack.last().pose();
                ArsenalWorldVfxRenderer.emitHelicalRibbon(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                        mat, new Vec3(0, 0.25, -0.55), new Vec3(0, 0.95, 0.55), 0.42f, 0.038f, 1.2f, 14, time * 0.25f, 0x58ECFF, 0.62f * fade);
            }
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
            Entity rawOwner = entity.getOwner();
            if (!(rawOwner instanceof LivingEntity owner)) return;

            Vec3 hookPos = entity.getPosition(partialTick);
            int rgb = entity.cableRgb();
            int r = (rgb >> 16) & 0xFF;
            int g = (rgb >> 8) & 0xFF;
            int b = rgb & 0xFF;

            Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            VertexConsumer vc = bufferSource.getBuffer(AgEffectMaterials.tubeSoftLayer());
            int strandCount = (entity.anchorStyle() == ArsenalGrappleEntity.STYLE_ODM_WAIST) ? 2 : 1;

            poseStack.pushPose();
            Matrix4f mat = poseStack.last().pose();
            for (int st = 0; st < strandCount; st++) {
                Vec3 ownerAnchor = entity.resolveOwnerAnchor(owner, partialTick, st);
                Vec3 delta = ownerAnchor.subtract(hookPos);
                float fade = ArsenalWorldVfxRenderer.nearCameraFade(cam, hookPos.add(delta.scale(0.5)));
                int a = Math.max(28, Math.round(220 * fade));
                int segments = 10;
                float thickness = (strandCount == 2) ? 0.026f : 0.032f;
                for (int i = 0; i < segments; i++) {
                    float t0 = i / (float) segments;
                    float t1 = (i + 1) / (float) segments;
                    // Subtle dynamic cable slack during initial launch, snapping taut once anchored!
                    double sag0 = entity.anchored() ? 0.0 : -0.14 * Math.sin(t0 * Math.PI);
                    double sag1 = entity.anchored() ? 0.0 : -0.14 * Math.sin(t1 * Math.PI);
                    Vec3 p0 = delta.scale(t0).add(0, sag0, 0);
                    Vec3 p1 = delta.scale(t1).add(0, sag1, 0);
                    ArsenalWorldVfxRenderer.emitShaderTube(vc, mat, p0, p1, thickness, r, g, b, a);
                }
            }
            float hookFade = ArsenalWorldVfxRenderer.nearCameraFade(cam, hookPos);
            int ha = Math.max(32, Math.round(230 * hookFade));
            ArsenalWorldVfxRenderer.emitShaderTube(vc, mat, new Vec3(0, -0.10, 0), new Vec3(0, 0.10, 0), 0.065f, 255, 245, 200, ha);
            poseStack.popPose();
        }
    }
}
