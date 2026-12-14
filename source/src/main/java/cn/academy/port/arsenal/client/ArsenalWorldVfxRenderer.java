package cn.academy.port.arsenal.client;

import cn.academy.port.arsenal.ArsenalPayloads;
import cn.academy.port.client.canon.AgEffectMaterials;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * 3D Procedural World VFX Engine for Arsenal-999 backed by faithful true-color POSITION_TEX_COLOR
 * translucent/additive layers plus planar ag_neuron_glyph rings.
 * - Zero new FBOs, automatic shader compatibility, hard cap of 64 active cues.
 * - Mandatory < 4.0m smooth near-camera alpha attenuation.
 */
public final class ArsenalWorldVfxRenderer {
    private static final int MAX_ACTIVE_CUES = 64;
    private static final ResourceLocation WHITE_TEX =
            ResourceLocation.fromNamespaceAndPath("academy", "textures/port/white.png");

    private static final class Layers {
        private static final RenderStateShard.TransparencyStateShard PURE_ADD =
                new RenderStateShard.TransparencyStateShard("arsenal_vfx_add",
                        () -> {
                            RenderSystem.enableBlend();
                            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                        },
                        () -> {
                            RenderSystem.disableBlend();
                            RenderSystem.defaultBlendFunc();
                        });

        static final RenderType PURE_TRANSLUCENT = RenderType.create(
                "academy_arsenal_pure_translucent",
                DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS,
                4096,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                        .setTextureState(new RenderStateShard.TextureStateShard(WHITE_TEX, false, false))
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setLightmapState(RenderStateShard.NO_LIGHTMAP)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false)
        );

        static final RenderType PURE_ADDITIVE = RenderType.create(
                "academy_arsenal_pure_additive",
                DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS,
                4096,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                        .setTextureState(new RenderStateShard.TextureStateShard(WHITE_TEX, false, false))
                        .setTransparencyState(PURE_ADD)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setLightmapState(RenderStateShard.NO_LIGHTMAP)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false)
        );

        static final RenderType VFX_TRANSLUCENT = RenderType.create(
                "academy_arsenal_vfx_translucent",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                4096,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false)
        );

        static final RenderType VFX_XRAY = RenderType.create(
                "academy_arsenal_vfx_xray",
                DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS,
                2048,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(RenderStateShard.POSITION_COLOR_SHADER)
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setDepthTestState(RenderStateShard.NO_DEPTH_TEST)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false)
        );
    }

    private record ActiveCue(ArsenalPayloads.VfxCue cue, long startTick) {}

    private static final List<ActiveCue> ACTIVE = new CopyOnWriteArrayList<>();

    private ArsenalWorldVfxRenderer() {}

    public static RenderType pureTranslucentLayer() {
        return Layers.PURE_TRANSLUCENT;
    }

    public static RenderType pureAdditiveLayer() {
        return Layers.PURE_ADDITIVE;
    }

    public static RenderType vfxLayer() {
        return Layers.VFX_TRANSLUCENT;
    }

    public static RenderType xrayLayer() {
        return Layers.VFX_XRAY;
    }

    /**
     * Mandatory near-camera occlusion protection (< 4.0m smooth fade down to 0.14 alpha).
     */
    public static float nearCameraFade(Vec3 camPos, Vec3 effectCenter) {
        double dist = camPos.distanceTo(effectCenter);
        if (dist >= 4.0) return 1.0f;
        float t = Mth.clamp((float) ((dist - 0.65) / 3.35), 0.0f, 1.0f);
        return 0.14f + 0.86f * (t * t * (3.0f - 2.0f * t));
    }

    public static void enqueue(ArsenalPayloads.VfxCue cue) {
        var level = Minecraft.getInstance().level;
        long now = level != null ? level.getGameTime() : 0L;
        while (ACTIVE.size() >= MAX_ACTIVE_CUES) {
            ACTIVE.removeFirst();
        }
        ACTIVE.add(new ActiveCue(cue, now));
    }

    public static void clearAll() {
        ACTIVE.clear();
    }

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || ACTIVE.isEmpty()) return;

        long now = mc.level.getGameTime();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();

        Iterator<ActiveCue> it = ACTIVE.iterator();
        while (it.hasNext()) {
            ActiveCue ac = it.next();
            int maxDur = Math.max(4, ac.cue.durationTicks());
            float age = (now - ac.startTick) + partial;
            if (age > maxDur || age < -20) {
                ACTIVE.remove(ac);
                continue;
            }
            float life = Mth.clamp(age / (float) maxDur, 0.0f, 1.0f);
            float envFade = life < 0.15f ? (life / 0.15f) : (1.0f - Mth.clamp((life - 0.65f) / 0.35f, 0.0f, 1.0f));
            renderCue(ac.cue, age, life, Math.max(0.08f, envFade), cam, poseStack, buffers);
        }

        buffers.endBatch(AgEffectMaterials.tubeLayer());
        buffers.endBatch(AgEffectMaterials.tubeSoftLayer());
        buffers.endBatch(AgEffectMaterials.impactAdditiveLayer());
        buffers.endBatch(AgEffectMaterials.impactTranslucentLayer());
        buffers.endBatch(AgEffectMaterials.glyphLayer());
        buffers.endBatch(AgEffectMaterials.fx4HoloLayer());
        buffers.endBatch(AgEffectMaterials.fx4FlowLayer());
        buffers.endBatch(AgEffectMaterials.fx4DissolveLayer());
        buffers.endBatch(pureTranslucentLayer());
        buffers.endBatch(pureAdditiveLayer());
        buffers.endBatch(vfxLayer());
        buffers.endBatch(xrayLayer());
    }

    private static void renderCue(ArsenalPayloads.VfxCue cue, float age, float life, float envFade,
                                  Vec3 cam, PoseStack poseStack, MultiBufferSource buffers) {
        Vec3 from = cue.from();
        Vec3 to = cue.to();
        Vec3 mid = from.add(to).scale(0.5);
        float camFade = nearCameraFade(cam, mid);
        float alpha = envFade * camFade;

        int c1 = cue.primaryRgb();
        int c2 = cue.accentRgb();
        int r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
        int r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;

        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z);

        switch (cue.kind()) {
            case "ORE_HIGHLIGHT" -> {
                VertexConsumer vc = buffers.getBuffer(xrayLayer());
                float pulse = 0.50f + 0.04f * Mth.sin(age * 0.35f);
                emitBox(vc, poseStack.last().pose(), from, pulse, r1, g1, b1, Math.round(135 * envFade));
                emitBox(vc, poseStack.last().pose(), from, pulse * 0.55f, r2, g2, b2, Math.round(190 * envFade));
            }
            case "RAILGUN_CONES" -> {
                Matrix4f mat = poseStack.last().pose();
                emitShaderTube(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        0.15f * (1.1f - 0.5f * life), r2, g2, b2, Math.round(235 * alpha));
                emitShaderTube(buffers.getBuffer(pureTranslucentLayer()), mat, from, to,
                        0.34f * (1.1f - 0.4f * life), r1, g1, b1, Math.round(175 * alpha));

                Vec3 delta = to.subtract(from);
                double len = delta.length();
                if (len > 0.5) {
                    VertexConsumer coneVc = buffers.getBuffer(pureAdditiveLayer());
                    Vec3 dir = delta.scale(1.0 / len);
                    for (double d = 1.6; d < len; d += 2.6) {
                        Vec3 ringCenter = from.add(dir.scale(d));
                        float coneR = (0.55f + life * 1.25f) * (1.0f + (float) (d / Math.max(8.0, len)) * 0.35f);
                        emitShaderOrientedCone(coneVc, mat, ringCenter, dir, coneR, 0.48f, 18, r1, g1, b1, Math.round(185 * alpha));
                    }
                }
            }
            case "PHASE_SLASH_SCAR" -> {
                Matrix4f mat = poseStack.last().pose();
                int steps = 14;
                VertexConsumer outer = buffers.getBuffer(pureTranslucentLayer());
                for (int i = 0; i < steps; i++) {
                    float t0 = i / (float) steps;
                    float t1 = (i + 1) / (float) steps;
                    Vec3 p0 = from.lerp(to, t0).add(0, Math.sin(t0 * Math.PI) * 0.45 + ((i % 2 == 0) ? 0.12 : -0.12), 0);
                    Vec3 p1 = from.lerp(to, t1).add(0, Math.sin(t1 * Math.PI) * 0.45 + (((i + 1) % 2 == 0) ? 0.12 : -0.12), 0);
                    float w = (float) Math.sin(Math.PI * (t0 + 0.05)) * 0.30f;
                    emitShaderTube(outer, mat, p0, p1, Math.max(0.06f, w), r1, g1, b1, Math.round(215 * alpha));
                }
                VertexConsumer core = buffers.getBuffer(pureAdditiveLayer());
                for (int i = 0; i < steps; i++) {
                    float t0 = i / (float) steps;
                    float t1 = (i + 1) / (float) steps;
                    Vec3 p0 = from.lerp(to, t0).add(0, Math.sin(t0 * Math.PI) * 0.45 + ((i % 2 == 0) ? 0.12 : -0.12), 0);
                    Vec3 p1 = from.lerp(to, t1).add(0, Math.sin(t1 * Math.PI) * 0.45 + (((i + 1) % 2 == 0) ? 0.12 : -0.12), 0);
                    float w = (float) Math.sin(Math.PI * (t0 + 0.05)) * 0.30f;
                    emitShaderTube(core, mat, p0, p1, Math.max(0.025f, w * 0.44f), r2, g2, b2, Math.round(240 * alpha));
                }
            }
            case "SPLINE_SLASH", "SPLINE_RIBBON", "GALE_CRESCENT" -> {
                Matrix4f mat = poseStack.last().pose();
                Vec3 ctrl = mid.add(0.0, "SPLINE_SLASH".equals(cue.kind()) ? 0.85 : 0.45, 0.0);
                int segs = 16;
                VertexConsumer outer = buffers.getBuffer(pureTranslucentLayer());
                for (int i = 0; i < segs; i++) {
                    float t0 = i / (float) segs;
                    float t1 = (i + 1) / (float) segs;
                    Vec3 p0 = bezier(from, ctrl, to, t0);
                    Vec3 p1 = bezier(from, ctrl, to, t1);
                    float taper = Mth.sin((float) Math.PI * ((t0 + t1) * 0.5f));
                    emitShaderTube(outer, mat, p0, p1, 0.20f * taper + 0.03f, r1, g1, b1, Math.round(215 * alpha));
                }
                VertexConsumer core = buffers.getBuffer(pureAdditiveLayer());
                for (int i = 0; i < segs; i++) {
                    float t0 = i / (float) segs;
                    float t1 = (i + 1) / (float) segs;
                    Vec3 p0 = bezier(from, ctrl, to, t0);
                    Vec3 p1 = bezier(from, ctrl, to, t1);
                    float taper = Mth.sin((float) Math.PI * ((t0 + t1) * 0.5f));
                    emitShaderTube(core, mat, p0, p1, 0.075f * taper + 0.015f, r2, g2, b2, Math.round(240 * alpha));
                }
            }
            case "EXCALIBUR_TORRENT", "GRIMOIRE_PILLAR", "BLASTING_SHOCK", "LASER_BEAM", "GACHA_BEAM" -> {
                Matrix4f mat = poseStack.last().pose();
                float rad = Mth.clamp(cue.radius() * ("EXCALIBUR_TORRENT".equals(cue.kind()) ? 0.22f : 0.16f), 0.14f, 0.95f);
                emitShaderTube(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        rad * 0.45f, r2, g2, b2, Math.round(210 * alpha));
                emitShaderTube(buffers.getBuffer(pureTranslucentLayer()), mat, from, to,
                        rad, r1, g1, b1, Math.round(155 * alpha));
                poseStack.pushPose();
                poseStack.translate(from.x, from.y + 0.05, from.z);
                drawShaderFlatRing(poseStack, buffers, pureAdditiveLayer(), rad * 0.78f, rad * 1.65f, 28, c1, 0.62f * alpha, age * 6.0f);
                drawGlyphQuad(poseStack, buffers, rad * 1.55f, c1, 0.72f * alpha, age * 4.5f);
                poseStack.popPose();
            }
            case "LIGHTNING_ARC", "TETHER_FILAMENT" -> {
                Matrix4f mat = poseStack.last().pose();
                boolean isTether = "TETHER_FILAMENT".equals(cue.kind());
                int segs = 10;
                double amp = isTether ? 0.10 : 0.42;
                Vec3[] pts = new Vec3[segs + 1];
                pts[0] = from;
                for (int i = 1; i <= segs; i++) {
                    float t = i / (float) segs;
                    double jx = (i < segs) ? Math.sin(age * 1.7 + i * 3.1) * amp * Math.sin(t * Math.PI) : 0.0;
                    double jz = (i < segs) ? Math.cos(age * 1.9 + i * 2.7) * amp * Math.sin(t * Math.PI) : 0.0;
                    pts[i] = from.lerp(to, t).add(jx, 0, jz);
                }
                VertexConsumer outer = buffers.getBuffer(pureTranslucentLayer());
                for (int i = 0; i < segs; i++) {
                    emitShaderTube(outer, mat, pts[i], pts[i + 1], isTether ? 0.115f : 0.095f, r1, g1, b1, Math.round(230 * alpha));
                }
                VertexConsumer core = buffers.getBuffer(pureAdditiveLayer());
                for (int i = 0; i < segs; i++) {
                    emitShaderTube(core, mat, pts[i], pts[i + 1], isTether ? 0.052f : 0.042f, r2, g2, b2, Math.round(245 * alpha));
                }
                if (isTether) {
                    poseStack.pushPose();
                    poseStack.translate(from.x, from.y, from.z);
                    drawShaderFlatRing(poseStack, buffers, pureAdditiveLayer(), 0.08f, 0.26f, 16, c1, 0.85f * alpha, age * 8.0f);
                    poseStack.popPose();
                }
            }
            case "BABYLON_PORTALS" -> {
                Vec3 fwd = to.subtract(from).normalize();
                if (fwd.lengthSqr() < 1e-4) fwd = new Vec3(0, 0, 1);
                Vec3 side = new Vec3(-fwd.z, 0, fwd.x).normalize();
                // 14 staggered arc portals behind & above the King of Heroes
                double[][] offsets = {
                        {-3.1, 0.5, -0.4}, {-2.2, 1.5, -0.2}, {-1.2, 2.3, 0.0}, {0.0, 2.6, 0.1}, {1.2, 2.3, 0.0}, {2.2, 1.5, -0.2}, {3.1, 0.5, -0.4},
                        {-2.6, 2.4, -0.8}, {-1.6, 3.2, -0.6}, {-0.55, 3.6, -0.5}, {0.55, 3.6, -0.5}, {1.6, 3.2, -0.6}, {2.6, 2.4, -0.8}, {0.0, 1.35, -0.1}
                };
                float yaw = (float) Math.toDegrees(Math.atan2(fwd.x, fwd.z));
                for (int i = 0; i < offsets.length; i++) {
                    float openT = Mth.clamp((age - i * 0.45f) / 5.0f, 0.0f, 1.0f);
                    if (openT <= 0.02f) continue;
                    float spring = (float) (openT < 1.0f ? (1.0 - Math.pow(1.0 - openT, 3.0)) : (1.0 + 0.04 * Mth.sin(age * 0.3f + i)));
                    Vec3 p = from.add(side.scale(offsets[i][0])).add(0, offsets[i][1], 0).add(fwd.scale(offsets[i][2]));
                    poseStack.pushPose();
                    poseStack.translate(p.x, p.y, p.z);
                    poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
                    poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
                    poseStack.scale(spring, 1.0f, spring);
                    // Pure faithful Royal Gold & Obsidian Gate of Babylon: translucent gold disc + obsidian vortex + circular glyph sigil + warm gold rim
                    drawShaderFlatRing(poseStack, buffers, pureTranslucentLayer(), 0.0f, 0.74f, 24, 0xC87806, 0.80f * alpha, age * 1.2f);
                    drawShaderFlatRing(poseStack, buffers, pureTranslucentLayer(), 0.0f, 0.34f, 20, 0x220E00, 0.90f * alpha, -age * 1.5f);
                    drawGlyphQuad(poseStack, buffers, 0.80f, 0xFFD228, 0.95f * alpha, -age * 4.5f + i * 19.0f);
                    drawShaderFlatRing(poseStack, buffers, pureAdditiveLayer(), 0.56f, 0.82f, 26, 0xFFAE18, 0.58f * alpha, age * 5.2f + i * 27.0f);
                    poseStack.popPose();
                }
            }
            case "ENKIDU_CHAINS" -> {
                Matrix4f mat = poseStack.last().pose();
                Vec3 center = to;
                for (int i = 0; i < 6; i++) {
                    double ang = (Math.PI * 2.0 * i) / 6.0 + age * 0.06;
                    Vec3 anchor = center.add(Math.cos(ang) * 2.8, ((i % 2 == 0) ? 1.4 : -0.3) + 0.5, Math.sin(ang) * 2.8);
                    emitShaderTube(buffers.getBuffer(pureTranslucentLayer()), mat, anchor, center,
                            0.068f, 228, 152, 16, Math.round(235 * alpha));
                    emitShaderTube(buffers.getBuffer(pureAdditiveLayer()), mat, anchor, center,
                            0.036f, 255, 224, 72, Math.round(235 * alpha));
                    poseStack.pushPose();
                    poseStack.translate(anchor.x, anchor.y, anchor.z);
                    poseStack.mulPose(Axis.YP.rotationDegrees((float) -Math.toDegrees(ang) + 90.0f));
                    poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
                    drawShaderFlatRing(poseStack, buffers, pureTranslucentLayer(), 0.0f, 0.46f, 18, 0xB86A04, 0.78f * alpha, age * 2.0f);
                    drawGlyphQuad(poseStack, buffers, 0.52f, 0xFFD428, 0.92f * alpha, age * 4.0f);
                    poseStack.popPose();
                }
            }
            case "BABYLON_PILLAR_BURST" -> {
                Matrix4f mat = poseStack.last().pose();
                float rad = Mth.clamp(cue.radius() * 0.28f * (1.15f - 0.55f * life), 0.18f, 1.4f);
                emitShaderTube(buffers.getBuffer(pureTranslucentLayer()), mat, from, to,
                        rad, 235, 148, 14, Math.round(185 * alpha));
                emitShaderTube(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        rad * 0.42f, 255, 236, 130, Math.round(235 * alpha));
                poseStack.pushPose();
                poseStack.translate(from.x, from.y + 0.08, from.z);
                float ringR = 0.6f + cue.radius() * life;
                drawShaderFlatRing(poseStack, buffers, pureTranslucentLayer(), Math.max(0.05f, ringR - 0.45f), ringR, 28, 0xE08C0A, 0.78f * alpha, age * 3.0f);
                drawGlyphQuad(poseStack, buffers, ringR * 0.85f, 0xFFD024, 0.88f * alpha, -age * 4.0f);
                poseStack.popPose();
            }
            case "NANASEN_WIRES" -> {
                Matrix4f mat = poseStack.last().pose();
                VertexConsumer vc = buffers.getBuffer(pureAdditiveLayer());
                for (int i = 0; i < 7; i++) {
                    double ang = (Math.PI * 2.0 * i) / 7.0 + age * 0.09;
                    Vec3 a = from.add(Math.cos(ang) * cue.radius(), 0.2 + (i % 3) * 0.45, Math.sin(ang) * cue.radius());
                    Vec3 b = from.add(Math.cos(ang + 2.35) * cue.radius(), 1.1 - (i % 2) * 0.45, Math.sin(ang + 2.35) * cue.radius());
                    emitShaderTube(vc, mat, a, b, 0.028f, r1, g1, b1, Math.round(235 * alpha));
                }
            }
            case "HEX_DOME", "OPILA_DOME", "CRYO_DOME", "TIME_STOP_SPHERE", "CUBE999_BUBBLE", "SINGULARITY_COLLAPSE", "TIME_INVERT_SHELL" -> {
                float r = "SINGULARITY_COLLAPSE".equals(cue.kind())
                        ? cue.radius() * (1.0f - 0.65f * life)
                        : ("TIME_INVERT_SHELL".equals(cue.kind()) ? cue.radius() * (0.35f + 0.65f * life) : cue.radius());
                poseStack.pushPose();
                poseStack.translate(from.x, from.y + 0.04, from.z);
                drawShaderHemisphere(poseStack, buffers, pureTranslucentLayer(), r, 20, 9, c1, 0.24f * alpha);
                drawShaderFlatRing(poseStack, buffers, pureAdditiveLayer(), Math.max(0.1f, r - 0.26f), r, 32, c2, 0.70f * alpha, age * 2.4f);
                poseStack.popPose();
            }
            case "HOLO_PRINT_SLICE", "SPATIAL_DOOR_SHIMMER" -> {
                float r = Math.max(0.45f, cue.radius());
                poseStack.pushPose();
                poseStack.translate(from.x, from.y + 0.08, from.z);
                drawShaderFlatRing(poseStack, buffers, pureAdditiveLayer(), 0.06f, r, 28, c1, 0.62f * alpha, age * 5.0f);
                drawGlyphQuad(poseStack, buffers, r, c2, 0.68f * alpha, age * 3.5f);
                poseStack.popPose();
            }
            case "STORM_AURA_RING" -> {
                float r = Math.max(0.9f, cue.radius());
                poseStack.pushPose();
                poseStack.translate(from.x, from.y + 0.06, from.z);
                drawShaderFlatRing(poseStack, buffers, pureTranslucentLayer(), r * 0.55f, r, 28, c1, 0.52f * alpha, age * 3.8f);
                poseStack.popPose();
            }
            case "ZEROONE_HENSHIN" -> {
                Matrix4f mat = poseStack.last().pose();
                Vec3 pillarTop = from.add(0, 4.6, 0);
                float coreR = Mth.clamp(0.45f * (1.25f - 0.85f * life), 0.10f, 0.60f);
                emitShaderTube(buffers.getBuffer(pureAdditiveLayer()), mat, from, pillarTop, coreR, 214, 255, 42, Math.round(215 * alpha));
                emitShaderTube(buffers.getBuffer(pureTranslucentLayer()), mat, from, pillarTop, coreR * 1.9f, 128, 255, 64, Math.round(135 * alpha));
                for (int ringIdx = 0; ringIdx < 3; ringIdx++) {
                    float h = 0.25f + ((ringIdx * 0.9f + life * 2.4f) % 2.4f);
                    float rRing = Math.max(0.4f, cue.radius() * (0.45f + 0.55f * life) - ringIdx * 0.22f);
                    poseStack.pushPose();
                    poseStack.translate(from.x, from.y + h, from.z);
                    drawShaderFlatRing(poseStack, buffers, pureAdditiveLayer(), Math.max(0.05f, rRing - 0.16f), rRing, 6, c1, 0.82f * alpha, age * (ringIdx % 2 == 0 ? 7.5f : -6.5f));
                    poseStack.popPose();
                }
                poseStack.pushPose();
                poseStack.translate(from.x, from.y + 0.08, from.z);
                drawShaderFlatRing(poseStack, buffers, pureTranslucentLayer(), cue.radius() * 0.55f, cue.radius(), 24, c2, 0.48f * alpha, age * 4.5f);
                poseStack.popPose();
            }
            case "SEPHIROTH_SIGIL", "RUNE_CIRCLE", "ROSE_WINDOW_ARRAY", "RUNE_CIRCLE_GROUND" -> {
                float r = Math.max(0.9f, cue.radius());
                poseStack.pushPose();
                poseStack.translate(from.x, from.y + 0.06, from.z);
                drawGlyphQuad(poseStack, buffers, r, c1, 0.85f * alpha, age * 2.2f);
                drawShaderFlatRing(poseStack, buffers, pureAdditiveLayer(), Math.max(0.02f, r * 0.45f - 0.14f), r * 0.45f, 24, c2, 0.58f * alpha, -age * 3.2f);
                poseStack.popPose();
            }
            default -> {
                boolean expanding = "SONIC_RING".equals(cue.kind()) || "BEAT_RING".equals(cue.kind())
                        || "KIHARA_VECTOR_RIPPLE".equals(cue.kind()) || "HOLY_EARTH_WAVE".equals(cue.kind())
                        || "SHOCKWAVE_RING".equals(cue.kind());
                float r = expanding ? (0.35f + cue.radius() * life) : Math.max(0.8f, cue.radius());
                poseStack.pushPose();
                poseStack.translate(from.x, from.y + 0.06, from.z);
                drawShaderFlatRing(poseStack, buffers, pureTranslucentLayer(), Math.max(0.05f, r - 0.24f), r, 32, c1, 0.72f * alpha, age * 3.0f);
                drawShaderFlatRing(poseStack, buffers, pureAdditiveLayer(), Math.max(0.02f, r * 0.48f - 0.12f), r * 0.48f, 24, c2, 0.54f * alpha, -age * 4.2f);
                poseStack.popPose();
            }
        }

        poseStack.popPose();
    }

    private static Vec3 bezier(Vec3 p0, Vec3 p1, Vec3 p2, float t) {
        float u = 1.0f - t;
        return p0.scale(u * u).add(p1.scale(2.0f * u * t)).add(p2.scale(t * t));
    }

    public static void drawFlatRing(PoseStack poseStack, MultiBufferSource buffers,
                                    float innerR, float outerR, int segments, int rgb, float alpha, float rotDeg) {
        drawShaderFlatRing(poseStack, buffers, pureAdditiveLayer(), innerR, outerR, segments, rgb, alpha, rotDeg);
    }

    public static void drawGlyphQuad(PoseStack poseStack, MultiBufferSource buffers,
                                     float radius, int rgb, float alpha, float spinDeg) {
        if (alpha <= 0.01f || radius <= 0.01f) return;
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int a = Mth.clamp(Math.round(alpha * 255.0f), 0, 255);
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(spinDeg));
        Matrix4f mat = poseStack.last().pose();
        VertexConsumer vc = buffers.getBuffer(AgEffectMaterials.glyphLayer());
        vc.addVertex(mat, -radius, 0.0f, -radius).setUv(0.0f, 0.0f).setColor(r, g, b, a);
        vc.addVertex(mat, -radius, 0.0f, radius).setUv(0.0f, 1.0f).setColor(r, g, b, a);
        vc.addVertex(mat, radius, 0.0f, radius).setUv(1.0f, 1.0f).setColor(r, g, b, a);
        vc.addVertex(mat, radius, 0.0f, -radius).setUv(1.0f, 0.0f).setColor(r, g, b, a);
        poseStack.popPose();
    }

    public static void drawShaderFlatRing(PoseStack poseStack, MultiBufferSource buffers, RenderType layer,
                                          float innerR, float outerR, int segments, int rgb, float alpha, float rotDeg) {
        if (alpha <= 0.01f || outerR <= 0.005f) return;
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int a = Mth.clamp(Math.round(alpha * 255.0f), 0, 255);
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(rotDeg));
        Matrix4f mat = poseStack.last().pose();
        VertexConsumer vc = buffers.getBuffer(layer);
        for (int i = 0; i < segments; i++) {
            float u0 = i / (float) segments;
            float u1 = (i + 1) / (float) segments;
            float a0 = (float) (u0 * Math.PI * 2.0);
            float a1 = (float) (u1 * Math.PI * 2.0);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vc.addVertex(mat, c0 * innerR, 0.0f, s0 * innerR).setUv(u0, 0.0f).setColor(r, g, b, a);
            vc.addVertex(mat, c0 * outerR, 0.0f, s0 * outerR).setUv(u0, 1.0f).setColor(r, g, b, a);
            vc.addVertex(mat, c1 * outerR, 0.0f, s1 * outerR).setUv(u1, 1.0f).setColor(r, g, b, a);
            vc.addVertex(mat, c1 * innerR, 0.0f, s1 * innerR).setUv(u1, 0.0f).setColor(r, g, b, a);
        }
        poseStack.popPose();
    }

    public static void drawHemisphereShell(PoseStack poseStack, MultiBufferSource buffers,
                                           float radius, int lonSegs, int latSegs, int rgb, float alpha) {
        drawShaderHemisphere(poseStack, buffers, pureTranslucentLayer(), radius, lonSegs, latSegs, rgb, alpha);
    }

    public static void drawShaderHemisphere(PoseStack poseStack, MultiBufferSource buffers, RenderType layer,
                                            float radius, int lonSegs, int latSegs, int rgb, float alpha) {
        if (alpha <= 0.01f || radius <= 0.05f) return;
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int a = Mth.clamp(Math.round(alpha * 255.0f), 0, 255);
        Matrix4f mat = poseStack.last().pose();
        VertexConsumer vc = buffers.getBuffer(layer);
        for (int lat = 0; lat < latSegs; lat++) {
            float v0 = lat / (float) latSegs;
            float v1 = (lat + 1) / (float) latSegs;
            float p0 = (float) (v0 * (Math.PI * 0.5));
            float p1 = (float) (v1 * (Math.PI * 0.5));
            float y0 = Mth.sin(p0) * radius, r0 = Mth.cos(p0) * radius;
            float y1 = Mth.sin(p1) * radius, r1 = Mth.cos(p1) * radius;
            for (int lon = 0; lon < lonSegs; lon++) {
                float u0 = lon / (float) lonSegs;
                float u1 = (lon + 1) / (float) lonSegs;
                float t0 = (float) (u0 * Math.PI * 2.0);
                float t1 = (float) (u1 * Math.PI * 2.0);
                float x00 = Mth.cos(t0) * r0, z00 = Mth.sin(t0) * r0;
                float x10 = Mth.cos(t1) * r0, z10 = Mth.sin(t1) * r0;
                float x11 = Mth.cos(t1) * r1, z11 = Mth.sin(t1) * r1;
                float x01 = Mth.cos(t0) * r1, z01 = Mth.sin(t0) * r1;
                vc.addVertex(mat, x00, y0, z00).setUv(u0, v0).setColor(r, g, b, a);
                vc.addVertex(mat, x10, y0, z10).setUv(u1, v0).setColor(r, g, b, a);
                vc.addVertex(mat, x11, y1, z11).setUv(u1, v1).setColor(r, g, b, a);
                vc.addVertex(mat, x01, y1, z01).setUv(u0, v1).setColor(r, g, b, a);
            }
        }
    }

    private static void emitShaderOrientedCone(VertexConsumer vc, Matrix4f mat, Vec3 center, Vec3 forward,
                                               float radius, float depth, int segs, int r, int g, int b, int a) {
        Vec3 upRef = Math.abs(forward.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 u = forward.cross(upRef).normalize();
        Vec3 v = u.cross(forward).normalize();
        Vec3 front = center.add(forward.scale(depth * 0.4));
        Vec3 back = center.subtract(forward.scale(depth * 0.6));
        float rFront = radius * 0.62f;
        for (int i = 0; i < segs; i++) {
            float u0 = i / (float) segs;
            float u1 = (i + 1) / (float) segs;
            double a0 = u0 * Math.PI * 2.0;
            double a1 = u1 * Math.PI * 2.0;
            Vec3 d0 = u.scale(Math.cos(a0)).add(v.scale(Math.sin(a0)));
            Vec3 d1 = u.scale(Math.cos(a1)).add(v.scale(Math.sin(a1)));
            Vec3 p00 = front.add(d0.scale(rFront));
            Vec3 p10 = front.add(d1.scale(rFront));
            Vec3 p11 = back.add(d1.scale(radius));
            Vec3 p01 = back.add(d0.scale(radius));
            vc.addVertex(mat, (float) p00.x, (float) p00.y, (float) p00.z).setUv(u0, 0.0f).setColor(r, g, b, a);
            vc.addVertex(mat, (float) p10.x, (float) p10.y, (float) p10.z).setUv(u1, 0.0f).setColor(r, g, b, a);
            vc.addVertex(mat, (float) p11.x, (float) p11.y, (float) p11.z).setUv(u1, 1.0f).setColor(r, g, b, a / 3);
            vc.addVertex(mat, (float) p01.x, (float) p01.y, (float) p01.z).setUv(u0, 1.0f).setColor(r, g, b, a / 3);
        }
    }

    public static void emitShaderTube(VertexConsumer vc, Matrix4f mat, Vec3 p0, Vec3 p1, float radius,
                                      int r, int g, int b, int a) {
        Vec3 dir = p1.subtract(p0);
        if (dir.lengthSqr() < 1e-6) return;
        Vec3 fwd = dir.normalize();
        Vec3 upRef = Math.abs(fwd.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 u = fwd.cross(upRef).normalize().scale(radius);
        Vec3 v = u.cross(fwd).normalize().scale(radius);

        Vec3[] c0 = {p0.add(u), p0.add(v), p0.subtract(u), p0.subtract(v)};
        Vec3[] c1 = {p1.add(u), p1.add(v), p1.subtract(u), p1.subtract(v)};
        for (int i = 0; i < 4; i++) {
            int nxt = (i + 1) & 3;
            float u0 = i * 0.25f;
            float u1 = (i + 1) * 0.25f;
            vc.addVertex(mat, (float) c0[i].x, (float) c0[i].y, (float) c0[i].z).setUv(u0, 0.0f).setColor(r, g, b, a);
            vc.addVertex(mat, (float) c0[nxt].x, (float) c0[nxt].y, (float) c0[nxt].z).setUv(u1, 0.0f).setColor(r, g, b, a);
            vc.addVertex(mat, (float) c1[nxt].x, (float) c1[nxt].y, (float) c1[nxt].z).setUv(u1, 1.0f).setColor(r, g, b, a);
            vc.addVertex(mat, (float) c1[i].x, (float) c1[i].y, (float) c1[i].z).setUv(u0, 1.0f).setColor(r, g, b, a);
        }
    }

    public static void emitTubeSegment(VertexConsumer vc, Matrix4f mat, Vec3 p0, Vec3 p1, float radius,
                                       int r, int g, int b, int a) {
        Vec3 dir = p1.subtract(p0);
        if (dir.lengthSqr() < 1e-6) return;
        Vec3 fwd = dir.normalize();
        Vec3 upRef = Math.abs(fwd.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 u = fwd.cross(upRef).normalize().scale(radius);
        Vec3 v = u.cross(fwd).normalize().scale(radius);

        Vec3[] c0 = {p0.add(u), p0.add(v), p0.subtract(u), p0.subtract(v)};
        Vec3[] c1 = {p1.add(u), p1.add(v), p1.subtract(u), p1.subtract(v)};
        for (int i = 0; i < 4; i++) {
            int nxt = (i + 1) & 3;
            vc.addVertex(mat, (float) c0[i].x, (float) c0[i].y, (float) c0[i].z).setColor(r, g, b, a);
            vc.addVertex(mat, (float) c0[nxt].x, (float) c0[nxt].y, (float) c0[nxt].z).setColor(r, g, b, a);
            vc.addVertex(mat, (float) c1[nxt].x, (float) c1[nxt].y, (float) c1[nxt].z).setColor(r, g, b, a);
            vc.addVertex(mat, (float) c1[i].x, (float) c1[i].y, (float) c1[i].z).setColor(r, g, b, a);
        }
    }

    private static void emitBox(VertexConsumer vc, Matrix4f mat, Vec3 c, float hs, int r, int g, int b, int a) {
        float x0 = (float) c.x - hs, x1 = (float) c.x + hs;
        float y0 = (float) c.y - hs, y1 = (float) c.y + hs;
        float z0 = (float) c.z - hs, z1 = (float) c.z + hs;
        quad(vc, mat, x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, r, g, b, a);
        quad(vc, mat, x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, r, g, b, a);
        quad(vc, mat, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0, r, g, b, a);
        quad(vc, mat, x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, r, g, b, a);
        quad(vc, mat, x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, r, g, b, a);
        quad(vc, mat, x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, r, g, b, a);
    }

    private static void quad(VertexConsumer vc, Matrix4f m,
                             float x0, float y0, float z0, float x1, float y1, float z1,
                             float x2, float y2, float z2, float x3, float y3, float z3,
                             int r, int g, int b, int a) {
        vc.addVertex(m, x0, y0, z0).setColor(r, g, b, a);
        vc.addVertex(m, x1, y1, z1).setColor(r, g, b, a);
        vc.addVertex(m, x2, y2, z2).setColor(r, g, b, a);
        vc.addVertex(m, x3, y3, z3).setColor(r, g, b, a);
    }
}
