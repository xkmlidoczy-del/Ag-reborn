package cn.academy.port.arsenal.client;

import cn.academy.port.arsenal.ArsenalCatalog;
import cn.academy.port.arsenal.ArsenalRegistries;
import cn.academy.port.arsenal.ArsenalSpec;
import cn.academy.port.arsenal.ArsenalTrack;
import cn.academy.port.arsenal.block.ArsenalFacilityBlockEntity;
import cn.academy.port.arsenal.block.FacilityKind;
import cn.academy.port.arsenal.crafting.ArsenalRecipeRegistry;
import cn.academy.port.client.canon.AgEffectMaterials;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import software.bernie.geckolib.renderer.GeoBlockRenderer;

/**
 * 3D BlockEntityRenderer for all 12 Arsenal facilities:
 * - Uses entityCutoutNoCull + AutoGlowingGeoLayer on solid facility bodies (Iris-safe, low fillrate).
 * - Routes holographic rings, laser beams, cathedral sigils, and apex linkage beams through ACA GLSL Core Shaders.
 * - Distance LOD: >48m hides fine rings & 4-arm detail; >96m skips overlay beams.
 */
public final class ArsenalFacilityBlockRenderer extends GeoBlockRenderer<ArsenalFacilityBlockEntity> {
    private static final double LOD_FINE_SQ = 48.0 * 48.0;
    private static final double LOD_MAX_SQ = 96.0 * 96.0;

    public ArsenalFacilityBlockRenderer(BlockEntityRendererProvider.Context ctx) {
        super(ArsenalGeoModels.facilityModel());
        addRenderLayer(new ArsenalGlassLayer<>(this));
        addRenderLayer(new ArsenalGlowingLayer<>(this));
    }

    @Override
    public RenderType getRenderType(ArsenalFacilityBlockEntity animatable, ResourceLocation texture,
                                    MultiBufferSource bufferSource, float partialTick) {
        ArsenalSpec spec = ArsenalCatalog.get(animatable.kind().id);
        if (spec != null && spec.translucentModel() && !ArsenalPbrMaterials.isPbrActive()) {
            return RenderType.entityTranslucent(texture);
        }
        return ArsenalPbrMaterials.entityCutout(texture);
    }

    @Override
    public boolean shouldRenderOffScreen(ArsenalFacilityBlockEntity blockEntity) {
        return true;
    }

    @Override
    public net.minecraft.world.phys.AABB getRenderBoundingBox(ArsenalFacilityBlockEntity blockEntity) {
        return new net.minecraft.world.phys.AABB(blockEntity.getBlockPos()).inflate(6.0, 9.0, 6.0);
    }

    @Override
    public int getViewDistance() {
        return 96;
    }

    @Override
    public void render(ArsenalFacilityBlockEntity be, float partialTick, PoseStack poseStack,
                       MultiBufferSource bufferSource, int packedLight, int packedOverlay) {
        super.render(be, partialTick, poseStack, bufferSource, packedLight, packedOverlay);

        if (be.getLevel() == null) return;
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        Vec3 center = Vec3.atCenterOf(be.getBlockPos());
        double distSq = cam.distanceToSqr(center);
        if (distSq > LOD_MAX_SQ) return;

        boolean farLod = distSq > LOD_FINE_SQ;
        float time = be.getLevel().getGameTime() + partialTick;
        FacilityKind kind = be.kind();
        float fade = ArsenalWorldVfxRenderer.nearCameraFade(cam, center);

        if (kind.isDisplay) {
            renderDisplayStandShowcase(be, kind, time, fade, farLod, poseStack, bufferSource);
            return;
        }

        float progress = be.normalizedProgress(partialTick);
        boolean active = !be.activeRecipeId().isEmpty();

        switch (kind) {
            case PHASE_REPLICATOR -> renderPhaseReplicatorLaserPrint(be, time, progress, active, fade, farLod, poseStack, bufferSource);
            case ASTRAL_RITUAL_ALTAR -> renderAstralAltarRitual(be, time, progress, active, fade, farLod, poseStack, bufferSource);
            case TREE_DIAGRAM_FORGE, SEPHIROTH_FORGE -> renderApexLinkedForge(be, kind, time, progress, active, fade, farLod, poseStack, bufferSource);
            case RUNE_SCRIBE_DESK -> renderRuneScribeDeskChoreo(be, time, progress, active, fade, farLod, poseStack, bufferSource);
            case AIM_ASSEMBLY_MATRIX -> renderAimAssemblyChoreo(be, time, progress, active, fade, farLod, poseStack, bufferSource);
            case SINGULARITY_COMPRESSOR -> renderSingularityCompressorChoreo(be, time, progress, active, fade, farLod, poseStack, bufferSource);
            case ARCANA_CRUCIBLE -> renderArcanaCrucibleChoreo(be, time, progress, active, fade, farLod, poseStack, bufferSource);
            case PHASE999_GACHA -> {
                if (active || be.gachaTierColor() > 0) {
                    int rgb = be.gachaTierColor() == 3 ? 0xFFD24A : (be.gachaTierColor() == 2 ? 0xC65BFF : 0x3CE8FF);
                    renderVerticalBeam(poseStack, bufferSource, 2.75f, 5.2f, 0.28f, rgb, 0.68f * fade, time, farLod, false);
                }
            }
            default -> {
                if (!farLod) {
                    int rgb = kind.track == ArsenalTrack.SCIENCE ? 0x3CE8FF : 0xFFD25A;
                    poseStack.pushPose();
                    poseStack.translate(0.5, 1.55, 0.5);
                    RenderType rt = kind.track == ArsenalTrack.SCIENCE ? AgEffectMaterials.fx4HoloLayer() : AgEffectMaterials.glyphLayer();
                    ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, rt, 0.42f, 0.78f, 24, rgb, (active ? 0.76f : 0.42f) * fade, time * (active ? 5.2f : 2.0f));
                    if (active) {
                        poseStack.mulPose(Axis.YP.rotationDegrees(time * 3.6f));
                        renderPreviewItem(be.activeRecipeId(), time, 0.58f, poseStack, bufferSource);
                    }
                    poseStack.popPose();
                }
            }
        }
    }

    private void renderRuneScribeDeskChoreo(ArsenalFacilityBlockEntity be, float time, float progress, boolean active,
                                            float fade, boolean farLod, PoseStack poseStack, MultiBufferSource bufferSource) {
        if (farLod) return;
        float rate = active ? 1.0f : 0.45f;
        float sigilY = 1.22f + 0.05f * Mth.sin(time * 0.12f);
        poseStack.pushPose();
        poseStack.translate(0.5, sigilY, 0.5);
        poseStack.mulPose(Axis.XP.rotationDegrees(14.0f * Mth.sin(time * 0.08f)));
        ArsenalWorldVfxRenderer.drawGlyphQuad(poseStack, bufferSource, active ? 0.96f : 0.68f, 0xFFD85C, (active ? 0.84f : 0.48f) * fade, time * 3.6f * rate);
        ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, AgEffectMaterials.glyphLayer(),
                0.56f, active ? 1.06f : 0.76f, 28, 0x7CE8FF, (active ? 0.72f : 0.36f) * fade, -time * 4.8f * rate);
        poseStack.popPose();

        if (active) {
            Matrix4f mat = poseStack.last().pose();
            Vec3 crown = new Vec3(0.5, 2.15 + 0.08 * Mth.sin(time * 0.18f), 0.5);
            for (int k = 0; k < 2; k++) {
                float ph = time * 0.28f + k * 3.14159f;
                Vec3 nib = new Vec3(0.5 + 0.34 * Mth.sin(ph), 1.06, 0.5 + 0.24 * Mth.sin(ph * 2.0f));
                ArsenalWorldVfxRenderer.emitShaderTube(bufferSource.getBuffer(AgEffectMaterials.tubeLayer()),
                        mat, crown, nib, 0.026f, 255, 232, 132, Math.round(220 * fade));
                ArsenalWorldVfxRenderer.emitShaderTube(bufferSource.getBuffer(AgEffectMaterials.tubeSoftLayer()),
                        mat, crown, nib, 0.058f, 112, 226, 255, Math.round(145 * fade));
            }
            poseStack.pushPose();
            poseStack.translate(0.5, 1.56 + 0.06f * Mth.sin(time * 0.15f), 0.5);
            poseStack.mulPose(Axis.YP.rotationDegrees(time * 4.2f));
            renderPreviewItem(be.activeRecipeId(), time, 0.62f + 0.22f * progress, poseStack, bufferSource);
            poseStack.popPose();
        }
    }

    private void renderAimAssemblyChoreo(ArsenalFacilityBlockEntity be, float time, float progress, boolean active,
                                         float fade, boolean farLod, PoseStack poseStack, MultiBufferSource bufferSource) {
        if (farLod) return;
        float scanY = 1.18f + 0.48f * (0.5f + 0.5f * Mth.sin(time * (active ? 0.22f : 0.09f)));
        poseStack.pushPose();
        poseStack.translate(0.5, scanY, 0.5);
        ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, AgEffectMaterials.fx4HoloLayer(),
                0.38f, active ? 1.04f : 0.78f, 28, 0x3CE8FF, (active ? 0.76f : 0.44f) * fade, time * (active ? 6.4f : 2.6f));
        ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, AgEffectMaterials.fx4HoloLayer(),
                0.64f, active ? 0.82f : 0.70f, 24, 0xFFA838, (active ? 0.70f : 0.34f) * fade, -time * (active ? 8.2f : 3.1f));
        poseStack.popPose();

        if (active) {
            Matrix4f mat = poseStack.last().pose();
            Vec3 weld = new Vec3(0.5 + 0.26 * Mth.cos(time * 0.36f), 1.42 + 0.14 * Mth.sin(time * 0.24f), 0.5 + 0.26 * Mth.sin(time * 0.36f));
            double[][] arms = {{-0.15, 2.10, -0.10}, {1.15, 2.10, -0.10}, {0.50, 2.18, 1.15}};
            for (double[] a : arms) {
                Vec3 src = new Vec3(a[0], a[1], a[2]);
                ArsenalWorldVfxRenderer.emitShaderTube(bufferSource.getBuffer(AgEffectMaterials.tubeLayer()),
                        mat, src, weld, 0.025f, 224, 252, 255, Math.round(225 * fade));
                ArsenalWorldVfxRenderer.emitShaderTube(bufferSource.getBuffer(AgEffectMaterials.tubeSoftLayer()),
                        mat, src, weld, 0.056f, 58, 228, 255, Math.round(145 * fade));
            }
            poseStack.pushPose();
            poseStack.translate(0.5, 1.48, 0.5);
            poseStack.mulPose(Axis.YP.rotationDegrees(time * 4.5f));
            renderPreviewItem(be.activeRecipeId(), time, 0.60f + 0.28f * progress, poseStack, bufferSource);
            poseStack.popPose();
        }
    }

    private void renderSingularityCompressorChoreo(ArsenalFacilityBlockEntity be, float time, float progress, boolean active,
                                                   float fade, boolean farLod, PoseStack poseStack, MultiBufferSource bufferSource) {
        if (farLod) return;
        float coreY = 1.64f + 0.07f * Mth.sin(time * 0.16f);
        float coreR = active ? (0.30f + 0.05f * Mth.sin(time * 0.32f)) : 0.22f;
        poseStack.pushPose();
        poseStack.translate(0.5, coreY, 0.5);
        ArsenalWorldVfxRenderer.drawShaderHemisphere(poseStack, bufferSource,
                ArsenalWorldVfxRenderer.pureTranslucentLayer(), coreR, 16, 8, 0x160528, 0.92f * fade);
        poseStack.mulPose(Axis.XP.rotationDegrees(180.0f));
        ArsenalWorldVfxRenderer.drawShaderHemisphere(poseStack, bufferSource,
                ArsenalWorldVfxRenderer.pureTranslucentLayer(), coreR, 16, 8, 0x160528, 0.92f * fade);
        poseStack.mulPose(Axis.XP.rotationDegrees(-158.0f + 12.0f * Mth.sin(time * 0.09f)));
        poseStack.mulPose(Axis.ZP.rotationDegrees(16.0f * Mth.cos(time * 0.07f)));
        ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource,
                ArsenalWorldVfxRenderer.pureTranslucentLayer(), coreR * 1.15f, active ? 1.32f : 0.88f, 32, 0xB44CFF, (active ? 0.82f : 0.50f) * fade, time * (active ? 11.5f : 4.5f));
        ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource,
                ArsenalWorldVfxRenderer.pureAdditiveLayer(), coreR * 1.05f, active ? 0.86f : 0.58f, 28, 0x4CE8FF, (active ? 0.78f : 0.44f) * fade, -time * (active ? 14.0f : 5.5f));
        poseStack.popPose();

        if (active) {
            Matrix4f mat = poseStack.last().pose();
            Vec3 core = new Vec3(0.5, coreY, 0.5);
            double[][] coils = {{-0.25, 2.55, -0.25}, {1.25, 2.55, -0.25}, {-0.25, 2.55, 1.25}, {1.25, 2.55, 1.25}};
            for (double[] c : coils) {
                ArsenalWorldVfxRenderer.emitShaderTube(bufferSource.getBuffer(AgEffectMaterials.tubeSoftLayer()),
                        mat, new Vec3(c[0], c[1], c[2]), core, 0.048f, 184, 92, 255, Math.round(185 * fade));
            }
            poseStack.pushPose();
            poseStack.translate(0.5, coreY + 0.62f, 0.5);
            poseStack.mulPose(Axis.YP.rotationDegrees(time * 4.8f));
            renderPreviewItem(be.activeRecipeId(), time, 0.56f + 0.26f * progress, poseStack, bufferSource);
            poseStack.popPose();
        }
    }

    private void renderArcanaCrucibleChoreo(ArsenalFacilityBlockEntity be, float time, float progress, boolean active,
                                            float fade, boolean farLod, PoseStack poseStack, MultiBufferSource bufferSource) {
        if (farLod) return;
        float rimY = 1.42f;
        poseStack.pushPose();
        poseStack.translate(0.5, rimY, 0.5);
        ArsenalWorldVfxRenderer.drawGlyphQuad(poseStack, bufferSource, active ? 1.22f : 0.82f, 0xFFD458, (active ? 0.84f : 0.48f) * fade, time * (active ? 4.4f : 1.8f));
        ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, AgEffectMaterials.glyphLayer(),
                0.45f, active ? 1.28f : 0.86f, 32, 0xD466FF, (active ? 0.74f : 0.40f) * fade, -time * (active ? 5.8f : 2.2f));
        poseStack.popPose();

        if (active) {
            Matrix4f mat = poseStack.last().pose();
            Vec3 base = new Vec3(0.5, rimY, 0.5);
            Vec3 crown = new Vec3(0.5, 2.75 + 0.15 * Mth.sin(time * 0.14f), 0.5);
            ArsenalWorldVfxRenderer.emitHelicalRibbon(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureAdditiveLayer()),
                    mat, base, crown, 0.62f, 0.085f, 2.2f, 26, time * 0.32f, 0xFFD458, 0.76f * fade);
            ArsenalWorldVfxRenderer.emitHelicalRibbon(bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureTranslucentLayer()),
                    mat, base, crown, 0.52f, 0.075f, -2.0f, 24, -time * 0.28f, 0x58F2C8, 0.72f * fade);
            poseStack.pushPose();
            poseStack.translate(0.5, 2.08 + 0.08f * Mth.sin(time * 0.16f), 0.5);
            poseStack.mulPose(Axis.YP.rotationDegrees(time * 4.0f));
            renderPreviewItem(be.activeRecipeId(), time, 0.62f + 0.28f * progress, poseStack, bufferSource);
            poseStack.popPose();
        }
    }

    private void renderDisplayStandShowcase(ArsenalFacilityBlockEntity be, FacilityKind kind, float time, float fade,
                                            boolean farLod, PoseStack poseStack, MultiBufferSource bufferSource) {
        ItemStack stack = be.displayedStack();
        if (stack.isEmpty()) return;

        String path = BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        ArsenalSpec spec = ArsenalCatalog.get(path);
        int ringCount = Math.max(2, spec != null ? (spec.tier().level + 1) : 2);
        boolean scienceStyle = (kind == FacilityKind.HOLOGRAPHIC_DISPLAY);
        int primaryRgb = scienceStyle ? 0x3AE4FF : 0xFFD65C;
        int accentRgb = (spec != null && spec.track() == ArsenalTrack.PHASE999) ? 0xC66BFF : (scienceStyle ? 0x80F4FF : 0xFFF2B2);

        float bob = be.displayMode() == 1 ? (Mth.sin(time * 0.10f) * 0.045f) : (Mth.sin(time * 0.12f) * 0.085f);
        float yaw = switch (be.displayMode()) {
            case 1 -> 35.0f + Mth.sin(time * 0.08f) * 18.0f;
            case 2 -> time * 5.4f;
            default -> time * 2.8f;
        };

        poseStack.pushPose();
        poseStack.translate(0.5, 1.26 + bob, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
        if (be.displayMode() == 2) {
            poseStack.mulPose(Axis.ZP.rotationDegrees(18.0f));
        }
        poseStack.scale(0.84f, 0.84f, 0.84f);
        Minecraft.getInstance().getItemRenderer().renderStatic(
                stack, ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT,
                net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                poseStack, bufferSource, be.getLevel(), 0);
        poseStack.popPose();

        if (farLod) return;

        ArsenalWorldVfxRenderer.emitFlowCylinder(
                bufferSource.getBuffer(ArsenalWorldVfxRenderer.pureTranslucentLayer()),
                poseStack.last().pose(),
                new Vec3(0.5, 0.76, 0.5),
                new Vec3(0.5, 1.32 + bob, 0.5),
                0.24f, 0.42f, 16, primaryRgb, 0.26f * fade);

        RenderType ringLayer = scienceStyle ? AgEffectMaterials.fx4HoloLayer() : AgEffectMaterials.glyphLayer();
        for (int i = 0; i < ringCount; i++) {
            float rOuter = 0.42f + i * 0.14f;
            float rInner = rOuter - 0.062f;
            float yOff = 0.86f + i * 0.11f + 0.025f * Mth.sin(time * 0.14f + i);
            int col = (i % 2 == 0) ? primaryRgb : accentRgb;
            float dir = (i % 2 == 0) ? 1.35f : -1.75f;
            poseStack.pushPose();
            poseStack.translate(0.5, yOff, 0.5);
            if (i >= 1) {
                poseStack.mulPose(Axis.XP.rotationDegrees(Mth.sin(time * 0.09f + i * 1.4f) * (10.0f + i * 4.0f)));
            }
            ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, ringLayer, rInner, rOuter, 28, col, 0.72f * fade, time * 2.8f * dir);
            poseStack.popPose();
        }
    }

    private void renderPhaseReplicatorLaserPrint(ArsenalFacilityBlockEntity be, float time, float progress,
                                                 boolean active, float fade, boolean farLod,
                                                 PoseStack poseStack, MultiBufferSource bufferSource) {
        if (!active) return;
        float sliceY = 1.05f + progress * 1.15f;
        float sweepX = Mth.sin(time * 0.45f) * 0.38f;
        float sweepZ = Mth.cos(time * 0.37f) * 0.38f;
        Vec3 target = new Vec3(0.5 + sweepX, sliceY, 0.5 + sweepZ);

        if (!farLod) {
            Matrix4f mat = poseStack.last().pose();
            // Align with the 4 inward articulated gantry laser nozzles of our rebuilt open-truss Phase Replicator!
            double nozzleY = 2.08 + Mth.sin(time * 0.08f) * 0.28;
            double[][] emitters = {{-0.36, nozzleY, -0.36}, {-0.36, nozzleY, 1.36}, {1.36, nozzleY, -0.36}, {1.36, nozzleY, 1.36}};
            int alphaCore = Math.max(24, Math.round(230 * fade));
            int alphaSheath = Math.max(16, Math.round(145 * fade));
            VertexConsumer vcCore = bufferSource.getBuffer(AgEffectMaterials.tubeLayer());
            for (double[] em : emitters) {
                ArsenalWorldVfxRenderer.emitShaderTube(vcCore, mat, new Vec3(em[0], em[1], em[2]), target, 0.030f, 215, 252, 255, alphaCore);
            }
            VertexConsumer vcSheath = bufferSource.getBuffer(AgEffectMaterials.tubeSoftLayer());
            for (double[] em : emitters) {
                ArsenalWorldVfxRenderer.emitShaderTube(vcSheath, mat, new Vec3(em[0], em[1], em[2]), target, 0.068f, 56, 232, 255, alphaSheath);
            }

            // Rising horizontal 3D-print holographic slice reticle ring!
            poseStack.pushPose();
            poseStack.translate(0.5, sliceY, 0.5);
            ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, AgEffectMaterials.fx4HoloLayer(), 0.14f, 1.25f, 32, 0x3CE8FF, 0.62f * fade, time * 6.0f);
            ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, AgEffectMaterials.fx4HoloLayer(), 0.72f, 0.84f, 24, 0xA8FAFF, 0.75f * fade, -time * 8.5f);
            poseStack.popPose();
        }

        poseStack.pushPose();
        poseStack.translate(0.5, 1.48, 0.5);
        float scale = 0.58f + 0.82f * progress;
        poseStack.mulPose(Axis.YP.rotationDegrees(time * 3.0f));
        renderPreviewItem(be.activeRecipeId(), time, scale, poseStack, bufferSource);
        poseStack.popPose();
    }

    private void renderAstralAltarRitual(ArsenalFacilityBlockEntity be, float time, float progress,
                                         boolean active, float fade, boolean farLod,
                                         PoseStack poseStack, MultiBufferSource bufferSource) {
        if (!active) return;
        Vec3 apex = new Vec3(0.5, 2.35 + progress * 0.55, 0.5);

        if (!farLod) {
            VertexConsumer vc = bufferSource.getBuffer(AgEffectMaterials.tubeSoftLayer());
            Matrix4f mat = poseStack.last().pose();
            int alpha = Math.max(24, Math.round(205 * fade));
            // Align with the 4 Gothic amethyst spire finials of our rebuilt cathedral Astral Ritual Altar!
            double[][] pillars = {{-1.22, 4.35, -1.22}, {-1.22, 4.35, 2.22}, {2.22, 4.35, -1.22}, {2.22, 4.35, 2.22}};
            for (double[] p : pillars) {
                ArsenalWorldVfxRenderer.emitShaderTube(vc, mat, new Vec3(p[0], p[1], p[2]), apex, 0.052f, 255, 214, 92, alpha);
            }

            poseStack.pushPose();
            poseStack.translate(0.5, 0.58, 0.5);
            ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, AgEffectMaterials.glyphLayer(), 1.45f, 1.85f, 36, 0xFFD858, 0.76f * fade, time * 2.5f);
            ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, AgEffectMaterials.glyphLayer(), 0.78f, 1.05f, 28, 0xC684FF, 0.64f * fade, -time * 3.5f);
            poseStack.popPose();

            // Diegetic World-Crafting: Render actual recipe ingredients orbiting in a converging golden ritual spiral!
            var rec = ArsenalRecipeRegistry.byOutput(be.activeRecipeId());
            if (rec != null && !rec.ingredients().isEmpty()) {
                int n = rec.ingredients().size();
                float orbitR = 1.65f * (1.0f - 0.68f * progress);
                float orbitY = 1.25f + progress * 1.15f;
                for (int i = 0; i < n; i++) {
                    Item ingItem = rec.ingredients().get(i).resolveItem();
                    double ang = time * 0.065 + (2.0 * Math.PI * i) / n + progress * 4.2;
                    double ix = 0.5 + Math.cos(ang) * orbitR;
                    double iz = 0.5 + Math.sin(ang) * orbitR;
                    double iy = orbitY + Math.sin(time * 0.12 + i * 1.7) * 0.14;
                    poseStack.pushPose();
                    poseStack.translate(ix, iy, iz);
                    poseStack.mulPose(Axis.YP.rotationDegrees(time * 4.0f + i * 90.0f));
                    poseStack.scale(0.56f, 0.56f, 0.56f);
                    Minecraft.getInstance().getItemRenderer().renderStatic(
                            new ItemStack(ingItem), ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT,
                            net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                            poseStack, bufferSource, be.getLevel(), 0);
                    poseStack.popPose();
                }
            }
        }

        poseStack.pushPose();
        poseStack.translate(0.5, apex.y, 0.5);
        poseStack.mulPose(Axis.YP.rotationDegrees(time * 2.4f));
        renderPreviewItem(be.activeRecipeId(), time, 0.65f + 0.70f * progress, poseStack, bufferSource);
        poseStack.popPose();
    }

    private void renderApexLinkedForge(ArsenalFacilityBlockEntity be, FacilityKind kind, float time, float progress,
                                       boolean active, float fade, boolean farLod,
                                       PoseStack poseStack, MultiBufferSource bufferSource) {
        boolean science = (kind == FacilityKind.TREE_DIAGRAM_FORGE);
        int rgb = science ? 0x48E4FF : 0xFFE066;

        BlockPos partner = be.getLinkedPartnerPos();
        if (partner != null) {
            Vec3 from = new Vec3(0.5, 1.35, 0.5);
            Vec3 to = Vec3.atCenterOf(partner).subtract(Vec3.atLowerCornerOf(be.getBlockPos())).add(0, 0.85, 0);
            VertexConsumer vc = bufferSource.getBuffer(AgEffectMaterials.tubeLayer());
            int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
            ArsenalWorldVfxRenderer.emitShaderTube(vc, poseStack.last().pose(), from, to, active ? 0.072f : 0.032f,
                    r, g, b, Math.max(20, Math.round((active ? 220 : 120) * fade)));
        }

        if (active) {
            float yApex = (kind == FacilityKind.SEPHIROTH_FORGE) ? 3.55f : 3.20f;
            renderVerticalBeam(poseStack, bufferSource, yApex, 12.0f, 0.48f, rgb, 0.60f * fade, time, farLod, !science);
            poseStack.pushPose();
            poseStack.translate(0.5, yApex, 0.5);
            if (!farLod) {
                RenderType rt = science ? AgEffectMaterials.fx4HoloLayer() : AgEffectMaterials.glyphLayer();
                ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, rt, 2.45f, 3.05f, 40, rgb, 0.72f * fade, time * 3.2f);
            }
            poseStack.mulPose(Axis.YP.rotationDegrees(time * 3.5f));
            renderPreviewItem(be.activeRecipeId(), time, 0.85f + 0.65f * progress, poseStack, bufferSource);
            poseStack.popPose();
        }
    }

    private void renderVerticalBeam(PoseStack poseStack, MultiBufferSource bufferSource,
                                    float yStart, float height, float radius, int rgb, float alpha, float time,
                                    boolean farLod, boolean runeBase) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int aCore = Math.max(18, Math.round(240 * alpha));
        int aOuter = Math.max(14, Math.round(160 * alpha));
        Matrix4f mat = poseStack.last().pose();
        Vec3 p0 = new Vec3(0.5, yStart, 0.5);
        Vec3 p1 = new Vec3(0.5, yStart + height, 0.5);
        ArsenalWorldVfxRenderer.emitShaderTube(bufferSource.getBuffer(AgEffectMaterials.tubeLayer()), mat, p0, p1, radius * 0.52f, 255, 255, 255, aCore);
        ArsenalWorldVfxRenderer.emitShaderTube(bufferSource.getBuffer(AgEffectMaterials.tubeSoftLayer()), mat, p0, p1, radius, r, g, b, aOuter);
        if (!farLod) {
            poseStack.pushPose();
            poseStack.translate(0.5, yStart + 0.05f, 0.5);
            RenderType rt = runeBase ? AgEffectMaterials.glyphLayer() : AgEffectMaterials.impactAdditiveLayer();
            ArsenalWorldVfxRenderer.drawShaderFlatRing(poseStack, bufferSource, rt, radius * 1.1f, radius * 2.1f, 24, rgb, alpha, time * 4.0f);
            poseStack.popPose();
        }
    }

    private void renderPreviewItem(String itemId, float time, float scale, PoseStack poseStack, MultiBufferSource bufferSource) {
        Item item = ArsenalRegistries.item(itemId);
        if (item == null) return;
        poseStack.pushPose();
        poseStack.scale(scale, scale, scale);
        Minecraft.getInstance().getItemRenderer().renderStatic(
                new ItemStack(item), ItemDisplayContext.FIXED, LightTexture.FULL_BRIGHT,
                net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY,
                poseStack, bufferSource, null, 0);
        poseStack.popPose();
    }
}
