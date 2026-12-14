package cn.academy.port.arsenal.client;

import cn.academy.port.arsenal.ArsenalPayloads;
import cn.academy.port.client.ShaderPackState;
import cn.academy.port.client.canon.AgEffectMaterials;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL20;

/**
 * V4 Analytical Flow-Shader & Tokusatsu 3D World VFX Engine for Arsenal-999:
 * - Powered by dedicated GLSL 150 core shader {@code academy:arsenal_vfx_flow} sampling
 *   {@code common_flow_map.png} + {@code common_noise_tile.png} with view-space 3D Fresnel feathering.
 * - Replaces flat untextured rings and 4-sided square tubes with:
 *   (0) 16-sided Fresnel-feathered volumetric flow plasma cylinders + helical filaments
 *   (1) Variable-width 3D curved crescent sword-slash ribbon meshes with noise-dissolve wake
 *   (2) Supersonic ragged shockwave cones & blast waves
 *   (3) Analytic anti-aliased multi-ring sacred astral / chronometer / Uruk sigil arrays
 *   (4) Cellular hexagonal Voronoi forcefield domes with clear center & glancing Fresnel rim
 *   (5) Kamen Rider Zero-One Satellite Zea cyber-honeycomb & RISING IMPACT Tokusatsu finisher crests
 */
public final class ArsenalWorldVfxRenderer {
    private static final int MAX_ACTIVE_CUES = 64;

    public static final int MODE_PLASMA_BEAM = 0;
    public static final int MODE_SLASH_RIBBON = 1;
    public static final int MODE_SHOCK_DISSOLVE = 2;
    public static final int MODE_ASTRAL_GLYPH = 3;
    public static final int MODE_VORONOI_DOME = 4;
    public static final int MODE_TOKUSATSU_CREST = 5;

    private static final ResourceLocation FLOW_MAP_TEX =
            ResourceLocation.fromNamespaceAndPath("academy", "textures/fx4/common_flow_map.png");
    private static final ResourceLocation NOISE_TILE_TEX =
            ResourceLocation.fromNamespaceAndPath("academy", "textures/fx4/common_noise_tile.png");
    private static final ResourceLocation FALLBACK_STREAM_TEX =
            ResourceLocation.fromNamespaceAndPath("academy", "textures/fx4/ah_stream.png");

    private static volatile ShaderInstance flowShader;

    private static final class Layers {
        private static final RenderStateShard.TransparencyStateShard PURE_ADD =
                new RenderStateShard.TransparencyStateShard("arsenal_flow_vfx_add",
                        () -> {
                            RenderSystem.enableBlend();
                            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                        },
                        () -> {
                            RenderSystem.disableBlend();
                            RenderSystem.defaultBlendFunc();
                        });

        private static final RenderStateShard.ShaderStateShard FLOW_SHADER_STATE =
                new RenderStateShard.ShaderStateShard(() -> {
                    ShaderInstance s = flowShader;
                    return (s != null && !ShaderPackState.active()) ? s : GameRenderer.getPositionTexColorShader();
                });

        private static final RenderStateShard.EmptyTextureStateShard FLOW_TEXTURES =
                new RenderStateShard.EmptyTextureStateShard(() -> {
                    if (flowShader != null && !ShaderPackState.active()) {
                        RenderSystem.setShaderTexture(0, FLOW_MAP_TEX);
                        RenderSystem.setShaderTexture(1, NOISE_TILE_TEX);
                    } else {
                        RenderSystem.setShaderTexture(0, FALLBACK_STREAM_TEX);
                    }
                }, () -> {});

        static final RenderType FLOW_TRANSLUCENT = RenderType.create(
                "academy_arsenal_flow_translucent",
                DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS,
                8192,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(FLOW_SHADER_STATE)
                        .setTextureState(FLOW_TEXTURES)
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setLightmapState(RenderStateShard.NO_LIGHTMAP)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false)
        );

        static final RenderType FLOW_ADDITIVE = RenderType.create(
                "academy_arsenal_flow_additive",
                DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS,
                8192,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(FLOW_SHADER_STATE)
                        .setTextureState(FLOW_TEXTURES)
                        .setTransparencyState(PURE_ADD)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setLightmapState(RenderStateShard.NO_LIGHTMAP)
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

    public static void registerShaders(RegisterShadersEvent event) {
        flowShader = null;
        ShaderInstance candidate = null;
        try {
            candidate = new ShaderInstance(
                    event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath("academy", "arsenal_vfx_flow"),
                    DefaultVertexFormat.POSITION_TEX_COLOR);
            if (GL20.glGetProgrami(candidate.getId(), GL20.GL_LINK_STATUS) == 0) {
                candidate.close();
                return;
            }
            event.registerShader(candidate, loaded -> flowShader = loaded);
        } catch (Exception | LinkageError ex) {
            if (candidate != null) {
                try {
                    candidate.close();
                } catch (RuntimeException ignored) {}
            }
            LogUtils.getLogger().error("Arsenal flow VFX shader failed to load; falling back to fx4 stream texture", ex);
        }
    }

    public static float modeV(int mode, float v) {
        if (flowShader == null || ShaderPackState.active()) {
            return Mth.clamp(v, 0.0f, 1.0f);
        }
        return mode + Mth.clamp(v, 0.002f, 0.998f) * 0.96f;
    }

    public static RenderType pureTranslucentLayer() {
        return Layers.FLOW_TRANSLUCENT;
    }

    public static RenderType pureAdditiveLayer() {
        return Layers.FLOW_ADDITIVE;
    }

    public static RenderType xrayLayer() {
        return Layers.VFX_XRAY;
    }

    /** Mandatory near-camera occlusion protection (< 4.0m smooth fade down to 0.14 alpha). */
    public static float nearCameraFade(Vec3 camPos, Vec3 effectCenter) {
        double dist = camPos.distanceTo(effectCenter);
        if (dist >= 4.0) return 1.0f;
        float t = Mth.clamp((float) ((dist - 0.65) / 3.35), 0.0f, 1.0f);
        return 0.14f + 0.86f * (t * t * (3.0f - 2.0f * t));
    }

    public static void enqueue(ArsenalPayloads.VfxCue cue) {
        var level = Minecraft.getInstance().level;
        long now = level != null ? level.getGameTime() : 0L;
        if ("ZEROONE_HENSHIN".equals(cue.kind())) {
            ZeroOneMorphRenderer.notifyHenshinCue(cue.from(), now);
        } else if ("ZEROONE_RISING_IMPACT".equals(cue.kind())) {
            ZeroOneMorphRenderer.notifyRiderKickCue(cue.from(), cue.to(), now);
        }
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
            float envFade = life < 0.12f ? (life / 0.12f) : (1.0f - Mth.clamp((life - 0.62f) / 0.38f, 0.0f, 1.0f));
            renderCue(ac.cue, age, life, Math.max(0.06f, envFade), cam, poseStack, buffers);
        }

        buffers.endBatch(AgEffectMaterials.tubeLayer());
        buffers.endBatch(AgEffectMaterials.tubeSoftLayer());
        buffers.endBatch(AgEffectMaterials.glyphLayer());
        buffers.endBatch(AgEffectMaterials.fx4HoloLayer());
        buffers.endBatch(AgEffectMaterials.fx4FlowLayer());
        buffers.endBatch(AgEffectMaterials.fx4DissolveLayer());
        buffers.endBatch(pureTranslucentLayer());
        buffers.endBatch(pureAdditiveLayer());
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

        poseStack.pushPose();
        poseStack.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f mat = poseStack.last().pose();

        switch (cue.kind()) {
            case "ORE_HIGHLIGHT" -> {
                VertexConsumer vc = buffers.getBuffer(xrayLayer());
                int r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
                int r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;
                float pulse = 0.50f + 0.04f * Mth.sin(age * 0.35f);
                emitBox(vc, mat, from, pulse, r1, g1, b1, Math.round(135 * envFade));
                emitBox(vc, mat, from, pulse * 0.55f, r2, g2, b2, Math.round(190 * envFade));
            }
            case "RAILGUN_CONES" -> {
                // Hyper-velocity orange-gold coin core + electric cyan flow plasma sheath + double helix + ragged Mach cones!
                float taper = 1.15f - 0.55f * life;
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        0.11f * taper, 0.07f * taper, 16, c2, 0.96f * alpha);
                emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, from, to,
                        0.28f * taper, 0.22f * taper, 16, c1, 0.78f * alpha);
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        0.36f * taper, 0.075f, 3.5f, 36, age * 0.45f, c1, 0.88f * alpha);
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        0.32f * taper, 0.055f, -3.0f, 32, -age * 0.55f, c2, 0.82f * alpha);

                Vec3 delta = to.subtract(from);
                double len = delta.length();
                if (len > 0.5) {
                    VertexConsumer coneVc = buffers.getBuffer(pureAdditiveLayer());
                    Vec3 dir = delta.scale(1.0 / len);
                    for (double d = 1.4; d < len; d += 2.4) {
                        Vec3 ringCenter = from.add(dir.scale(d));
                        float coneR = (0.58f + life * 1.35f) * (1.0f + (float) (d / Math.max(8.0, len)) * 0.32f);
                        emitDissolveCone(coneVc, mat, ringCenter, dir, coneR, 0.65f, 24, c1, 0.84f * alpha);
                    }
                }
            }
            case "EXCALIBUR_TORRENT" -> {
                // Sword of Promised Victory: Massive incandescent holy sword torrent + 3 ascending golden-cyan starlight helices + sacred astrolabe crown!
                float rad = Mth.clamp(cue.radius() * 0.28f, 0.35f, 1.35f) * (1.12f - 0.38f * life);
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        rad * 0.48f, rad * 0.36f, 18, 0xFFFCE6, 0.98f * alpha);
                emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, from, to,
                        rad, rad * 0.86f, 18, c1, 0.82f * alpha);
                for (int h = 0; h < 3; h++) {
                    int hCol = (h == 2) ? c2 : c1;
                    emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                            rad * (1.15f + 0.15f * h), 0.14f, 2.6f, 36, age * 0.35f + h * 2.094f, hCol, 0.88f * alpha);
                }
                Vec3 dir = to.subtract(from);
                if (dir.lengthSqr() > 1e-3) {
                    Vec3 fwd = dir.normalize();
                    emitDissolveCone(buffers.getBuffer(pureAdditiveLayer()), mat, from.add(fwd.scale(0.8)), fwd,
                            rad * 2.4f, 1.3f, 28, c1, 0.90f * alpha);
                }
                poseStack.pushPose();
                poseStack.translate(from.x, from.y + 0.08, from.z);
                drawAstralSigilQuad(poseStack, buffers, rad * 2.35f, c1, 0.94f * alpha, age * 3.8f);
                poseStack.popPose();
            }
            case "GRIMOIRE_PILLAR" -> {
                // 3-Tier Astral Grimoire Celestial Judgment Column (top -> ground) + 4 spiral runic ribbons!
                float rad = Mth.clamp(cue.radius() * 0.20f, 0.24f, 0.95f);
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        rad * 0.44f, rad * 0.44f, 16, c2, 0.94f * alpha);
                emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, from, to,
                        rad, rad * 1.12f, 16, c1, 0.72f * alpha);
                for (int s = 0; s < 4; s++) {
                    emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                            rad * 1.55f, 0.11f, (s % 2 == 0 ? 2.2f : -2.2f), 32, age * 0.28f + s * 1.57f,
                            (s % 2 == 0) ? c1 : c2, 0.85f * alpha);
                }
                double[] tiers = {0.02, 0.45, 0.92};
                float[] scales = {1.85f, 1.25f, 2.15f};
                for (int ti = 0; ti < 3; ti++) {
                    Vec3 p = to.lerp(from, tiers[ti]);
                    poseStack.pushPose();
                    poseStack.translate(p.x, p.y + 0.08, p.z);
                    drawAstralSigilQuad(poseStack, buffers, rad * scales[ti], (ti == 1) ? c2 : c1,
                            0.92f * alpha, age * (ti % 2 == 0 ? 3.5f : -4.2f));
                    poseStack.popPose();
                }
            }
            case "BLASTING_SHOCK", "LASER_BEAM", "GACHA_BEAM" -> {
                float rad = Mth.clamp(cue.radius() * 0.16f, 0.12f, 0.72f) * (1.08f - 0.35f * life);
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        rad * 0.46f, rad * 0.38f, 16, c2, 0.95f * alpha);
                emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, from, to,
                        rad, rad * 0.90f, 16, c1, 0.76f * alpha);
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        rad * 1.32f, rad * 0.34f, 2.8f, 26, age * 0.5f, c2, 0.78f * alpha);
                Vec3 dir = to.subtract(from);
                if (dir.lengthSqr() > 1e-3) {
                    emitDissolveCone(buffers.getBuffer(pureAdditiveLayer()), mat, to, dir.normalize(),
                            rad * 2.1f * (0.5f + 0.7f * life), 0.55f, 20, c1, 0.82f * alpha);
                }
            }
            case "SPLINE_SLASH", "PHASE_SLASH_SCAR", "GALE_CRESCENT" -> {
                // True 3D Variable-Width Curved Crescent Blade Slash Ribbon (never a 4-sided bent tube!)
                Vec3 chord = to.subtract(from);
                Vec3 fwd = chord.lengthSqr() > 1e-4 ? chord.normalize() : new Vec3(0, 0, 1);
                Vec3 sideRef = Math.abs(fwd.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
                Vec3 right = fwd.cross(sideRef).normalize();
                Vec3 up = right.cross(fwd).normalize();

                boolean isScar = "PHASE_SLASH_SCAR".equals(cue.kind());
                boolean isGale = "GALE_CRESCENT".equals(cue.kind());
                float tiltDeg = isGale ? 14.0f : (isScar ? -34.0f : (((c1 & 1) == 0) ? -28.0f : 32.0f));
                float tr = (float) Math.toRadians(tiltDeg);
                Vec3 planeNormal = up.scale(Math.cos(tr)).add(right.scale(Math.sin(tr))).normalize();

                float arcR = Mth.clamp(cue.radius() * 0.72f, 1.15f, 2.95f) * (0.86f + 0.26f * life);
                float bladeW = arcR * (isScar ? 0.52f : 0.44f);
                float span = isScar ? 2.55f : (isGale ? 2.65f : 2.15f);
                Vec3 arcCenter = mid.subtract(fwd.scale(arcR * 0.52));

                emitSlashRibbonArc(buffers.getBuffer(pureTranslucentLayer()), mat, arcCenter, fwd, planeNormal,
                        arcR, span, bladeW, 24, c1, 0.90f * alpha);
                emitSlashRibbonArc(buffers.getBuffer(pureAdditiveLayer()), mat, arcCenter, fwd, planeNormal,
                        arcR * 1.015f, span * 0.94f, bladeW * 0.52f, 24, c2, 0.96f * alpha);

                if (isScar) {
                    // Intersecting X-dimensional rift secondary slash!
                    Vec3 crossNormal = up.scale(Math.cos(-tr * 1.15)).add(right.scale(Math.sin(-tr * 1.15))).normalize();
                    emitSlashRibbonArc(buffers.getBuffer(pureAdditiveLayer()), mat, arcCenter, fwd, crossNormal,
                            arcR * 0.94f, span * 0.88f, bladeW * 0.42f, 22, c2, 0.82f * alpha);
                }
            }
            case "SPLINE_RIBBON" -> {
                // Smooth flowing multi-strand motion trail ribbon (blinks, dashes, rewind trajectories)
                Vec3 ctrl = mid.add(0.0, 0.42, 0.0);
                emitBezierFlowRibbon(buffers.getBuffer(pureTranslucentLayer()), mat, from, ctrl, to, 0.26f, 20, c1, 0.84f * alpha);
                emitBezierFlowRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, from, ctrl, to, 0.12f, 20, c2, 0.94f * alpha);
            }
            case "LIGHTNING_ARC", "TETHER_FILAMENT" -> {
                boolean isTether = "TETHER_FILAMENT".equals(cue.kind());
                int branches = isTether ? 1 : 2;
                for (int br = 0; br < branches; br++) {
                    int segs = 12;
                    double amp = isTether ? 0.11 : (0.38 + br * 0.16);
                    Vec3[] pts = new Vec3[segs + 1];
                    pts[0] = from;
                    for (int i = 1; i <= segs; i++) {
                        float t = i / (float) segs;
                        double env = Math.sin(t * Math.PI);
                        double jx = (i < segs) ? Math.sin(age * 2.1 + i * 3.7 + br * 2.3) * amp * env : 0.0;
                        double jy = (i < segs && !isTether) ? Math.cos(age * 2.4 + i * 4.1 + br) * (amp * 0.45) * env : 0.0;
                        double jz = (i < segs) ? Math.cos(age * 1.9 + i * 2.9 + br * 1.7) * amp * env : 0.0;
                        pts[i] = from.lerp(to, t).add(jx, jy, jz);
                    }
                    float rOut = isTether ? 0.095f : (br == 0 ? 0.088f : 0.052f);
                    for (int i = 0; i < segs; i++) {
                        emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, pts[i], pts[i + 1],
                                rOut, rOut, 8, c1, (br == 0 ? 0.88f : 0.62f) * alpha);
                        emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, pts[i], pts[i + 1],
                                rOut * 0.45f, rOut * 0.45f, 8, c2, 0.96f * alpha);
                    }
                }
            }
            case "BABYLON_PORTALS" -> {
                Vec3 fwd = to.subtract(from).normalize();
                if (fwd.lengthSqr() < 1e-4) fwd = new Vec3(0, 0, 1);
                Vec3 side = new Vec3(-fwd.z, 0, fwd.x).normalize();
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
                    drawAstralSigilQuad(poseStack, buffers, 0.86f, 0xFFD228, 0.96f * alpha, -age * 4.2f + i * 19.0f);
                    drawDissolveShockRing(poseStack, buffers, pureAdditiveLayer(), 0.42f, 0.94f, 0.04f, 26, 0xFFAE18, 0.76f * alpha, age * 5.0f + i * 27.0f);
                    poseStack.popPose();
                }
            }
            case "ENKIDU_CHAINS" -> {
                Vec3 center = to;
                for (int i = 0; i < 6; i++) {
                    double ang = (Math.PI * 2.0 * i) / 6.0 + age * 0.06;
                    Vec3 anchor = center.add(Math.cos(ang) * 2.8, ((i % 2 == 0) ? 1.4 : -0.3) + 0.5, Math.sin(ang) * 2.8);
                    emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, anchor, center, 0.072f, 0.055f, 10, 0xE49810, 0.92f * alpha);
                    emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, anchor, center, 0.095f, 0.035f, 4.0f, 20, age * 0.3f + i, 0xFFE048, 0.90f * alpha);
                    poseStack.pushPose();
                    poseStack.translate(anchor.x, anchor.y, anchor.z);
                    poseStack.mulPose(Axis.YP.rotationDegrees((float) -Math.toDegrees(ang) + 90.0f));
                    poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
                    drawAstralSigilQuad(poseStack, buffers, 0.56f, 0xFFD428, 0.94f * alpha, age * 4.0f);
                    poseStack.popPose();
                }
            }
            case "BABYLON_PILLAR_BURST" -> {
                float rad = Mth.clamp(cue.radius() * 0.28f * (1.15f - 0.55f * life), 0.18f, 1.4f);
                emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, from, to, rad, rad * 0.75f, 16, 0xEB940E, 0.80f * alpha);
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, from, to, rad * 0.45f, rad * 0.32f, 16, 0xFFEC82, 0.95f * alpha);
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, from, to, rad * 1.25f, 0.12f, 2.5f, 28, age * 0.4f, 0xFFD024, 0.88f * alpha);
                poseStack.pushPose();
                poseStack.translate(from.x, from.y + 0.08, from.z);
                float ringR = 0.6f + cue.radius() * life;
                drawDissolveShockRing(poseStack, buffers, pureAdditiveLayer(), ringR * 0.45f, ringR, 0.18f, 30, 0xE08C0A, 0.86f * alpha, age * 3.0f);
                drawAstralSigilQuad(poseStack, buffers, ringR * 0.85f, 0xFFD024, 0.92f * alpha, -age * 4.0f);
                poseStack.popPose();
            }
            case "NANASEN_WIRES" -> {
                for (int i = 0; i < 7; i++) {
                    double ang = (Math.PI * 2.0 * i) / 7.0 + age * 0.09;
                    Vec3 a = from.add(Math.cos(ang) * cue.radius(), 0.2 + (i % 3) * 0.55, Math.sin(ang) * cue.radius());
                    Vec3 b = from.add(Math.cos(ang + 2.45) * cue.radius(), 1.35 - (i % 2) * 0.55, Math.sin(ang + 2.45) * cue.radius());
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, a, b, 0.032f, 0.032f, 8, c1, 0.94f * alpha);
                }
            }
            case "TIME_STOP_SPHERE" -> {
                // Chronometer Time-Stop World Dome: Voronoi cellular shell + sweeping 12-hour Roman gear clock hands freezing in time!
                float r = cue.radius();
                poseStack.pushPose();
                poseStack.translate(from.x, from.y + 0.05, from.z);
                drawVoronoiDome(poseStack, buffers, r, 24, 11, c1, 0.42f * alpha);
                drawAstralSigilQuad(poseStack, buffers, Math.min(r * 0.72f, 6.5f), c1, 0.92f * alpha, age * 0.4f);
                poseStack.popPose();
                // 3D physical golden clock hands sweeping & decelerating to a halt!
                float decel = 1.0f - (float) Math.pow(1.0f - life, 3.0);
                double minAng = decel * Math.PI * 2.5;
                double hrAng = decel * Math.PI * 0.45 + 0.8;
                double handR = Math.min(r * 0.62, 5.6);
                Vec3 hub = from.add(0, 0.14, 0);
                Vec3 minTip = hub.add(Math.cos(minAng) * handR, 0, Math.sin(minAng) * handR);
                Vec3 hrTip = hub.add(Math.cos(hrAng) * (handR * 0.64), 0, Math.sin(hrAng) * (handR * 0.64));
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, hub, minTip, 0.11f, 0.03f, 10, 0xFFF2A6, 0.95f * alpha);
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, hub, hrTip, 0.14f, 0.05f, 10, c2, 0.95f * alpha);
            }
            case "SINGULARITY_COLLAPSE" -> {
                // Gravitational Black-Hole Implosion: dark event horizon + tilted relativistic spiral accretion disk + inward rifts!
                float r = cue.radius() * (1.05f - 0.65f * life);
                poseStack.pushPose();
                poseStack.translate(from.x, from.y + 0.45, from.z);
                drawVoronoiDome(poseStack, buffers, Math.max(0.45f, r * 0.34f), 18, 9, 0x160528, 0.95f * alpha);
                poseStack.mulPose(Axis.XP.rotationDegrees(18.0f));
                poseStack.mulPose(Axis.ZP.rotationDegrees(-14.0f));
                drawDissolveShockRing(poseStack, buffers, pureTranslucentLayer(), Math.max(0.35f, r * 0.36f), r * 1.15f, 0.08f, 32, c2, 0.86f * alpha, age * 11.0f);
                drawDissolveShockRing(poseStack, buffers, pureAdditiveLayer(), Math.max(0.32f, r * 0.32f), r * 0.72f, -0.05f, 28, c1, 0.92f * alpha, -age * 15.0f);
                poseStack.popPose();
            }
            case "HEX_DOME", "OPILA_DOME", "CRYO_DOME", "CUBE999_BUBBLE", "TIME_INVERT_SHELL" -> {
                float r = "TIME_INVERT_SHELL".equals(cue.kind()) ? cue.radius() * (0.35f + 0.65f * life) : cue.radius();
                poseStack.pushPose();
                poseStack.translate(from.x, from.y + 0.04, from.z);
                drawVoronoiDome(poseStack, buffers, r, 24, 10, c1, 0.48f * alpha);
                drawDissolveShockRing(poseStack, buffers, pureAdditiveLayer(), Math.max(0.15f, r - 0.45f), r * 1.03f, 0.14f, 32, c2, 0.78f * alpha, age * 2.6f);
                if ("OPILA_DOME".equals(cue.kind()) || "CUBE999_BUBBLE".equals(cue.kind())) {
                    drawAstralSigilQuad(poseStack, buffers, Math.min(r * 0.82f, 5.5f), c2, 0.78f * alpha, -age * 1.8f);
                }
                poseStack.popPose();
            }
            case "ZEROONE_HENSHIN" -> {
                // Satellite Zea Overhead Cyber-Aperture + Dual Bio-Electric DNA Helices + Tokusatsu Rising Hopper Ground Crest + Armor-Lock Shockwave!
                Vec3 zeaTop = from.add(0, 3.85, 0);
                float gateScale = life < 0.22f ? (life / 0.22f) : 1.0f;
                // Overhead Satellite Zea projection crest
                poseStack.pushPose();
                poseStack.translate(zeaTop.x, zeaTop.y, zeaTop.z);
                poseStack.scale(gateScale, 1.0f, gateScale);
                drawTokusatsuCrestQuad(poseStack, buffers, 1.85f, 0xD8FF18, 0.94f * alpha, -age * 3.2f);
                poseStack.popPose();

                // Ground Rising Hopper Cyber-Matrix Crest
                poseStack.pushPose();
                poseStack.translate(from.x, from.y + 0.06, from.z);
                poseStack.scale(gateScale, 1.0f, gateScale);
                drawTokusatsuCrestQuad(poseStack, buffers, 2.15f, 0xD8FF18, 0.92f * alpha, age * 2.8f);
                poseStack.popPose();

                // 4 angled Satellite Zea laser framing rails & dual ascending cyber-lime/cyan helices (NO central fat square pillar!)
                for (int k = 0; k < 4; k++) {
                    double ang = k * (Math.PI * 0.5) + 0.7854 + age * 0.04;
                    Vec3 topCorner = zeaTop.add(Math.cos(ang) * 1.45 * gateScale, 0, Math.sin(ang) * 1.45 * gateScale);
                    Vec3 botCorner = from.add(Math.cos(ang) * 1.72 * gateScale, 0.06, Math.sin(ang) * 1.72 * gateScale);
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, topCorner, botCorner,
                            0.045f, 0.045f, 10, (k % 2 == 0) ? 0xD8FF18 : 0x28F0FF, 0.88f * alpha);
                }
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, from.add(0, 0.1, 0), zeaTop,
                        1.15f * (1.05f - 0.35f * life), 0.13f, 2.4f, 34, age * 0.45f, 0xD8FF18, 0.92f * alpha);
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, from.add(0, 0.1, 0), zeaTop,
                        0.95f * (1.05f - 0.35f * life), 0.09f, -2.2f, 30, -age * 0.52f, 0xFF1E42, 0.84f * alpha);

                // Final Armor Snap-On Lock Shockwave Burst (when hopper armor finishes clamping at life >= 0.62)
                if (life >= 0.58f) {
                    float burstT = (life - 0.58f) / 0.42f;
                    float br = 0.65f + cue.radius() * 1.45f * burstT;
                    poseStack.pushPose();
                    poseStack.translate(from.x, from.y + 0.95, from.z);
                    drawDissolveShockRing(poseStack, buffers, pureAdditiveLayer(), br * 0.48f, br, 0.26f, 28, 0xD8FF18, (1.0f - burstT * 0.7f) * alpha, age * 6.0f);
                    poseStack.popPose();
                }
            }
            case "ZEROONE_RISING_IMPACT" -> {
                // Kamen Rider Zero-One RISING IMPACT Finisher:
                // Helical Hopper Dive Drill + Cross-Shear Slash Arcs + Angled Tokusatsu Rising Impact Cyber-Crest Blast Screen + Bio-Electric Lightning!
                Vec3 delta = to.subtract(from);
                Vec3 dir = delta.lengthSqr() > 1e-4 ? delta.normalize() : new Vec3(0, -0.5, 1).normalize();
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        0.16f * (1.1f - 0.4f * life), 0.32f * (1.1f - 0.4f * life), 16, 0xE6FF28, 0.95f * alpha);
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        0.58f, 0.15f, 3.6f, 34, age * 0.65f, 0xD8FF18, 0.94f * alpha);
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        0.46f, 0.10f, -3.2f, 30, -age * 0.72f, 0xFF1E42, 0.88f * alpha);

                // Angled Tokusatsu RISING IMPACT Emblem Screen perpendicular to kick vector at impact point!
                float yaw = (float) Math.toDegrees(Math.atan2(dir.x, dir.z));
                float pitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(dir.y, -0.98f, 0.98f)));
                float crestR = Mth.clamp(cue.radius() * (0.65f + 0.55f * life), 1.6f, 3.8f);
                poseStack.pushPose();
                poseStack.translate(to.x, to.y + 0.35, to.z);
                poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0f + pitch));
                drawTokusatsuCrestQuad(poseStack, buffers, crestR, 0xD8FF18, 0.96f * alpha, age * 2.5f);
                drawDissolveShockRing(poseStack, buffers, pureAdditiveLayer(), crestR * 0.55f, crestR * 1.28f, 0.22f, 30, 0xFF1E42, 0.86f * alpha, -age * 7.0f);
                poseStack.popPose();

                // Supersonic impact Mach cone & radial bio-electric lightning arcs!
                emitDissolveCone(buffers.getBuffer(pureAdditiveLayer()), mat, to, dir, crestR * 1.15f, 1.35f, 26, 0xD8FF18, 0.90f * alpha);
                for (int b = 0; b < 5; b++) {
                    double ang = b * 1.2566 + age * 0.15;
                    Vec3 sparkEnd = to.add(Math.cos(ang) * crestR * 0.95, 0.25 + (b % 2) * 0.9, Math.sin(ang) * crestR * 0.95);
                    Vec3 sparkMid = to.lerp(sparkEnd, 0.5).add(0, 0.45 * Math.sin(age + b * 2.1), 0);
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, to, sparkMid, 0.055f, 0.045f, 8, (b % 2 == 0) ? 0xD8FF18 : 0xFF1E42, 0.92f * alpha);
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, sparkMid, sparkEnd, 0.045f, 0.015f, 8, 0x28F0FF, 0.92f * alpha);
                }
            }
            case "SEPHIROTH_SIGIL", "RUNE_CIRCLE", "ROSE_WINDOW_ARRAY", "RUNE_CIRCLE_GROUND", "HOLO_PRINT_SLICE", "SPATIAL_DOOR_SHIMMER", "BAGUA_FLASH", "HOLY_CROSS" -> {
                float r = Math.max(0.85f, cue.radius());
                poseStack.pushPose();
                poseStack.translate(from.x, from.y + 0.06, from.z);
                drawAstralSigilQuad(poseStack, buffers, r, c1, 0.92f * alpha, age * 2.4f);
                drawDissolveShockRing(poseStack, buffers, pureAdditiveLayer(), r * 0.42f, r * 0.96f, 0.12f, 28, c2, 0.68f * alpha, -age * 3.4f);
                poseStack.popPose();
            }
            default -> {
                // Supersonic ragged noise-dissolving 3D blast wave + flared shear skirt (ZERO flat solid concentric rings!)
                boolean expanding = "SONIC_RING".equals(cue.kind()) || "BEAT_RING".equals(cue.kind())
                        || "KIHARA_VECTOR_RIPPLE".equals(cue.kind()) || "HOLY_EARTH_WAVE".equals(cue.kind())
                        || "SHOCKWAVE_RING".equals(cue.kind()) || "RUNE_BURST".equals(cue.kind())
                        || "CRIMSON_BURST".equals(cue.kind()) || "BBALL_SLAM".equals(cue.kind());
                float r = expanding ? (0.40f + cue.radius() * (float) Math.pow(life, 0.72)) : Math.max(0.85f, cue.radius());
                float lift = expanding ? (0.18f + 0.28f * (1.0f - life)) : 0.12f;
                poseStack.pushPose();
                poseStack.translate(from.x, from.y + 0.06, from.z);
                drawDissolveShockRing(poseStack, buffers, pureTranslucentLayer(), Math.max(0.08f, r * 0.38f), r, lift, 32, c1, 0.86f * alpha, age * 3.2f);
                drawDissolveShockRing(poseStack, buffers, pureAdditiveLayer(), Math.max(0.05f, r * 0.58f), r * 1.04f, lift * 0.6f, 28, c2, 0.82f * alpha, -age * 4.5f);
                poseStack.popPose();
            }
        }

        poseStack.popPose();
    }

    private static Vec3 bezier(Vec3 p0, Vec3 p1, Vec3 p2, float t) {
        float u = 1.0f - t;
        return p0.scale(u * u).add(p1.scale(2.0f * u * t)).add(p2.scale(t * t));
    }

    // ==================== V4 HIGH-END 3D PROCEDURAL MESH EMITTERS ====================

    /** 16-sided Fresnel-feathered 3D tapered plasma cylinder (MODE_PLASMA_BEAM = 0). */
    public static void emitFlowCylinder(VertexConsumer vc, Matrix4f mat, Vec3 p0, Vec3 p1,
                                        float r0, float r1, int sides, int rgb, float alpha) {
        Vec3 axis = p1.subtract(p0);
        double len = axis.length();
        if (len < 1e-5 || alpha <= 0.005f) return;
        Vec3 fwd = axis.scale(1.0 / len);
        Vec3 upRef = Math.abs(fwd.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = fwd.cross(upRef).normalize();
        Vec3 up = right.cross(fwd).normalize();

        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int a = Mth.clamp(Math.round(alpha * 255.0f), 0, 255);
        int segs = Math.max(1, Math.min(8, (int) Math.ceil(len / 2.2)));

        for (int j = 0; j < segs; j++) {
            float u0 = j / (float) segs;
            float u1 = (j + 1) / (float) segs;
            Vec3 c0 = p0.lerp(p1, u0);
            Vec3 c1 = p0.lerp(p1, u1);
            float rad0 = Mth.lerp(u0, r0, r1);
            float rad1 = Mth.lerp(u1, r0, r1);

            for (int i = 0; i < sides; i++) {
                float f0 = i / (float) sides;
                float f1 = (i + 1) / (float) sides;
                double a0 = f0 * Math.PI * 2.0;
                double a1 = f1 * Math.PI * 2.0;
                Vec3 d0 = right.scale(Math.cos(a0)).add(up.scale(Math.sin(a0)));
                Vec3 d1 = right.scale(Math.cos(a1)).add(up.scale(Math.sin(a1)));

                Vec3 v00 = c0.add(d0.scale(rad0));
                Vec3 v10 = c1.add(d0.scale(rad1));
                Vec3 v11 = c1.add(d1.scale(rad1));
                Vec3 v01 = c0.add(d1.scale(rad0));

                float mv0 = modeV(MODE_PLASMA_BEAM, f0);
                float mv1 = modeV(MODE_PLASMA_BEAM, f1);
                vc.addVertex(mat, (float) v00.x, (float) v00.y, (float) v00.z).setUv(u0, mv0).setColor(r, g, b, a);
                vc.addVertex(mat, (float) v10.x, (float) v10.y, (float) v10.z).setUv(u1, mv0).setColor(r, g, b, a);
                vc.addVertex(mat, (float) v11.x, (float) v11.y, (float) v11.z).setUv(u1, mv1).setColor(r, g, b, a);
                vc.addVertex(mat, (float) v01.x, (float) v01.y, (float) v01.z).setUv(u0, mv1).setColor(r, g, b, a);
            }
        }
    }

    /** 3D Helical Plasma Ribbon spiraling around axis p0 -> p1 (MODE_SLASH_RIBBON = 1). */
    public static void emitHelicalRibbon(VertexConsumer vc, Matrix4f mat, Vec3 p0, Vec3 p1,
                                         float helixR, float halfWidth, float turns, int segs,
                                         float phase, int rgb, float alpha) {
        Vec3 axis = p1.subtract(p0);
        double len = axis.length();
        if (len < 1e-4 || alpha <= 0.005f) return;
        Vec3 fwd = axis.scale(1.0 / len);
        Vec3 upRef = Math.abs(fwd.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 right = fwd.cross(upRef).normalize();
        Vec3 up = right.cross(fwd).normalize();

        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int a = Mth.clamp(Math.round(alpha * 255.0f), 0, 255);
        float mvIn = modeV(MODE_SLASH_RIBBON, 0.15f);
        float mvOut = modeV(MODE_SLASH_RIBBON, 0.90f);

        for (int i = 0; i < segs; i++) {
            float t0 = i / (float) segs;
            float t1 = (i + 1) / (float) segs;
            double ang0 = phase + t0 * turns * Math.PI * 2.0;
            double ang1 = phase + t1 * turns * Math.PI * 2.0;
            float env0 = Mth.sin((float) Math.PI * t0);
            float env1 = Mth.sin((float) Math.PI * t1);

            Vec3 rDir0 = right.scale(Math.cos(ang0)).add(up.scale(Math.sin(ang0)));
            Vec3 rDir1 = right.scale(Math.cos(ang1)).add(up.scale(Math.sin(ang1)));
            Vec3 c0 = p0.lerp(p1, t0).add(rDir0.scale(helixR * (0.55f + 0.45f * env0)));
            Vec3 c1 = p0.lerp(p1, t1).add(rDir1.scale(helixR * (0.55f + 0.45f * env1)));

            Vec3 w0 = rDir0.scale(halfWidth * (0.35f + 0.65f * env0)).add(fwd.scale(halfWidth * 0.35));
            Vec3 w1 = rDir1.scale(halfWidth * (0.35f + 0.65f * env1)).add(fwd.scale(halfWidth * 0.35));

            Vec3 p00 = c0.subtract(w0), p01 = c0.add(w0);
            Vec3 p10 = c1.subtract(w1), p11 = c1.add(w1);

            vc.addVertex(mat, (float) p00.x, (float) p00.y, (float) p00.z).setUv(t0, mvIn).setColor(r, g, b, a);
            vc.addVertex(mat, (float) p10.x, (float) p10.y, (float) p10.z).setUv(t1, mvIn).setColor(r, g, b, a);
            vc.addVertex(mat, (float) p11.x, (float) p11.y, (float) p11.z).setUv(t1, mvOut).setColor(r, g, b, a);
            vc.addVertex(mat, (float) p01.x, (float) p01.y, (float) p01.z).setUv(t0, mvOut).setColor(r, g, b, a);
        }
    }

    /** True Variable-Width 3D Curved Crescent Sword-Slash Ribbon Mesh (MODE_SLASH_RIBBON = 1). */
    public static void emitSlashRibbonArc(VertexConsumer vc, Matrix4f mat, Vec3 center, Vec3 forward,
                                          Vec3 planeNormal, float radius, float arcSpanRad,
                                          float maxBladeWidth, int segs, int rgb, float alpha) {
        if (alpha <= 0.005f || radius <= 0.02f) return;
        Vec3 n = planeNormal.normalize();
        Vec3 f = forward.subtract(n.scale(forward.dot(n)));
        if (f.lengthSqr() < 1e-5) {
            f = Math.abs(n.y) > 0.9 ? new Vec3(0, 0, 1) : new Vec3(0, 1, 0);
            f = f.subtract(n.scale(f.dot(n)));
        }
        f = f.normalize();
        Vec3 s = n.cross(f).normalize();

        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int a = Mth.clamp(Math.round(alpha * 255.0f), 0, 255);
        float mvIn = modeV(MODE_SLASH_RIBBON, 0.04f);
        float mvMid = modeV(MODE_SLASH_RIBBON, 0.62f);
        float mvEdge = modeV(MODE_SLASH_RIBBON, 0.93f);

        for (int i = 0; i < segs; i++) {
            float u0 = i / (float) segs;
            float u1 = (i + 1) / (float) segs;
            double a0 = (-0.5 + u0) * arcSpanRad;
            double a1 = (-0.5 + u1) * arcSpanRad;

            float w0 = maxBladeWidth * (float) Math.pow(Math.max(0.0, Math.sin(Math.PI * u0)), 0.62);
            float w1 = maxBladeWidth * (float) Math.pow(Math.max(0.0, Math.sin(Math.PI * u1)), 0.62);

            Vec3 dir0 = f.scale(Math.cos(a0)).add(s.scale(Math.sin(a0)));
            Vec3 dir1 = f.scale(Math.cos(a1)).add(s.scale(Math.sin(a1)));
            // Slight 3D dish camber along planeNormal so slash reads thick even edge-on!
            Vec3 cam0 = n.scale(0.08f * Mth.sin((float) Math.PI * u0));
            Vec3 cam1 = n.scale(0.08f * Mth.sin((float) Math.PI * u1));

            Vec3 in0 = center.add(dir0.scale(Math.max(0.05, radius - w0)));
            Vec3 mid0 = center.add(dir0.scale(Math.max(0.08, radius - w0 * 0.28f))).add(cam0);
            Vec3 out0 = center.add(dir0.scale(radius + w0 * 0.08f));

            Vec3 in1 = center.add(dir1.scale(Math.max(0.05, radius - w1)));
            Vec3 mid1 = center.add(dir1.scale(Math.max(0.08, radius - w1 * 0.28f))).add(cam1);
            Vec3 out1 = center.add(dir1.scale(radius + w1 * 0.08f));

            // Inner wake strip
            vc.addVertex(mat, (float) in0.x, (float) in0.y, (float) in0.z).setUv(u0, mvIn).setColor(r, g, b, a);
            vc.addVertex(mat, (float) in1.x, (float) in1.y, (float) in1.z).setUv(u1, mvIn).setColor(r, g, b, a);
            vc.addVertex(mat, (float) mid1.x, (float) mid1.y, (float) mid1.z).setUv(u1, mvMid).setColor(r, g, b, a);
            vc.addVertex(mat, (float) mid0.x, (float) mid0.y, (float) mid0.z).setUv(u0, mvMid).setColor(r, g, b, a);

            // Outer incandescent cutting edge strip
            vc.addVertex(mat, (float) mid0.x, (float) mid0.y, (float) mid0.z).setUv(u0, mvMid).setColor(r, g, b, a);
            vc.addVertex(mat, (float) mid1.x, (float) mid1.y, (float) mid1.z).setUv(u1, mvMid).setColor(r, g, b, a);
            vc.addVertex(mat, (float) out1.x, (float) out1.y, (float) out1.z).setUv(u1, mvEdge).setColor(r, g, b, a);
            vc.addVertex(mat, (float) out0.x, (float) out0.y, (float) out0.z).setUv(u0, mvEdge).setColor(r, g, b, a);
        }
    }

    private static void emitBezierFlowRibbon(VertexConsumer vc, Matrix4f mat, Vec3 p0, Vec3 ctrl, Vec3 p2,
                                             float halfWidth, int segs, int rgb, float alpha) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int a = Mth.clamp(Math.round(alpha * 255.0f), 0, 255);
        float mv0 = modeV(MODE_SLASH_RIBBON, 0.12f);
        float mv1 = modeV(MODE_SLASH_RIBBON, 0.90f);
        for (int i = 0; i < segs; i++) {
            float t0 = i / (float) segs;
            float t1 = (i + 1) / (float) segs;
            Vec3 c0 = bezier(p0, ctrl, p2, t0);
            Vec3 c1 = bezier(p0, ctrl, p2, t1);
            Vec3 dir = c1.subtract(c0);
            if (dir.lengthSqr() < 1e-6) continue;
            Vec3 side = dir.normalize().cross(new Vec3(0, 1, 0));
            if (side.lengthSqr() < 1e-4) side = new Vec3(1, 0, 0);
            side = side.normalize();
            float w0 = halfWidth * Mth.sin((float) Math.PI * t0) + 0.02f;
            float w1 = halfWidth * Mth.sin((float) Math.PI * t1) + 0.02f;
            // Crossed dual ribbon planes (horizontal + vertical) so motion trail reads from every angle
            for (int pl = 0; pl < 2; pl++) {
                Vec3 off0 = (pl == 0 ? side : new Vec3(0, 1, 0)).scale(w0);
                Vec3 off1 = (pl == 0 ? side : new Vec3(0, 1, 0)).scale(w1);
                vc.addVertex(mat, (float) (c0.x - off0.x), (float) (c0.y - off0.y), (float) (c0.z - off0.z)).setUv(t0, mv0).setColor(r, g, b, a);
                vc.addVertex(mat, (float) (c1.x - off1.x), (float) (c1.y - off1.y), (float) (c1.z - off1.z)).setUv(t1, mv0).setColor(r, g, b, a);
                vc.addVertex(mat, (float) (c1.x + off1.x), (float) (c1.y + off1.y), (float) (c1.z + off1.z)).setUv(t1, mv1).setColor(r, g, b, a);
                vc.addVertex(mat, (float) (c0.x + off0.x), (float) (c0.y + off0.y), (float) (c0.z + off0.z)).setUv(t0, mv1).setColor(r, g, b, a);
            }
        }
    }

    /** Flared 3D Supersonic Noise-Dissolving Shockwave Ring (MODE_SHOCK_DISSOLVE = 2). */
    public static void drawDissolveShockRing(PoseStack poseStack, MultiBufferSource buffers, RenderType layer,
                                             float innerR, float outerR, float liftY, int segments,
                                             int rgb, float alpha, float rotDeg) {
        if (alpha <= 0.01f || outerR <= 0.01f) return;
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int a = Mth.clamp(Math.round(alpha * 255.0f), 0, 255);
        float mv0 = modeV(MODE_SHOCK_DISSOLVE, 0.04f);
        float mv1 = modeV(MODE_SHOCK_DISSOLVE, 0.96f);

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
            vc.addVertex(mat, c0 * innerR, 0.0f, s0 * innerR).setUv(u0, mv0).setColor(r, g, b, a);
            vc.addVertex(mat, c0 * outerR, liftY, s0 * outerR).setUv(u0, mv1).setColor(r, g, b, a);
            vc.addVertex(mat, c1 * outerR, liftY, s1 * outerR).setUv(u1, mv1).setColor(r, g, b, a);
            vc.addVertex(mat, c1 * innerR, 0.0f, s1 * innerR).setUv(u1, mv0).setColor(r, g, b, a);
        }
        poseStack.popPose();
    }

    private static void emitDissolveCone(VertexConsumer vc, Matrix4f mat, Vec3 center, Vec3 forward,
                                         float radius, float depth, int segs, int rgb, float alpha) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int a = Mth.clamp(Math.round(alpha * 255.0f), 0, 255);
        Vec3 upRef = Math.abs(forward.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 u = forward.cross(upRef).normalize();
        Vec3 v = u.cross(forward).normalize();
        Vec3 front = center.add(forward.scale(depth * 0.45));
        Vec3 back = center.subtract(forward.scale(depth * 0.55));
        float rFront = radius * 0.42f;
        float mv0 = modeV(MODE_SHOCK_DISSOLVE, 0.12f);
        float mv1 = modeV(MODE_SHOCK_DISSOLVE, 0.92f);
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
            vc.addVertex(mat, (float) p00.x, (float) p00.y, (float) p00.z).setUv(u0, mv0).setColor(r, g, b, a);
            vc.addVertex(mat, (float) p10.x, (float) p10.y, (float) p10.z).setUv(u1, mv0).setColor(r, g, b, a);
            vc.addVertex(mat, (float) p11.x, (float) p11.y, (float) p11.z).setUv(u1, mv1).setColor(r, g, b, a);
            vc.addVertex(mat, (float) p01.x, (float) p01.y, (float) p01.z).setUv(u0, mv1).setColor(r, g, b, a);
        }
    }

    /** Analytic Anti-Aliased Sacred Astral / Chronometer / Uruk Astrolabe Array (MODE_ASTRAL_GLYPH = 3). */
    public static void drawAstralSigilQuad(PoseStack poseStack, MultiBufferSource buffers,
                                           float radius, int rgb, float alpha, float spinDeg) {
        drawModeQuad(poseStack, buffers, pureAdditiveLayer(), MODE_ASTRAL_GLYPH, radius, rgb, alpha, spinDeg);
    }

    /** Kamen Rider Zero-One Satellite Zea & RISING IMPACT Tokusatsu Cyber-Crest (MODE_TOKUSATSU_CREST = 5). */
    public static void drawTokusatsuCrestQuad(PoseStack poseStack, MultiBufferSource buffers,
                                              float radius, int rgb, float alpha, float spinDeg) {
        drawModeQuad(poseStack, buffers, pureTranslucentLayer(), MODE_TOKUSATSU_CREST, radius, rgb, alpha, spinDeg);
    }

    private static void drawModeQuad(PoseStack poseStack, MultiBufferSource buffers, RenderType layer,
                                     int mode, float radius, int rgb, float alpha, float spinDeg) {
        if (alpha <= 0.01f || radius <= 0.01f) return;
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int a = Mth.clamp(Math.round(alpha * 255.0f), 0, 255);
        float mv0 = modeV(mode, 0.0f);
        float mv1 = modeV(mode, 1.0f);
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(spinDeg));
        Matrix4f mat = poseStack.last().pose();
        VertexConsumer vc = buffers.getBuffer(layer);
        vc.addVertex(mat, -radius, 0.0f, -radius).setUv(0.0f, mv0).setColor(r, g, b, a);
        vc.addVertex(mat, -radius, 0.0f, radius).setUv(0.0f, mv1).setColor(r, g, b, a);
        vc.addVertex(mat, radius, 0.0f, radius).setUv(1.0f, mv1).setColor(r, g, b, a);
        vc.addVertex(mat, radius, 0.0f, -radius).setUv(1.0f, mv0).setColor(r, g, b, a);
        poseStack.popPose();
    }

    /** Cellular Hexagonal Voronoi Forcefield Dome with glancing Fresnel rim (MODE_VORONOI_DOME = 4). */
    public static void drawVoronoiDome(PoseStack poseStack, MultiBufferSource buffers,
                                       float radius, int lonSegs, int latSegs, int rgb, float alpha) {
        if (alpha <= 0.01f || radius <= 0.05f) return;
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int a = Mth.clamp(Math.round(alpha * 255.0f), 0, 255);
        Matrix4f mat = poseStack.last().pose();
        VertexConsumer vc = buffers.getBuffer(pureTranslucentLayer());
        for (int lat = 0; lat < latSegs; lat++) {
            float v0 = lat / (float) latSegs;
            float v1 = (lat + 1) / (float) latSegs;
            float p0 = (float) (v0 * (Math.PI * 0.5));
            float p1 = (float) (v1 * (Math.PI * 0.5));
            float y0 = Mth.sin(p0) * radius, r0 = Mth.cos(p0) * radius;
            float y1 = Mth.sin(p1) * radius, r1 = Mth.cos(p1) * radius;
            float mv0 = modeV(MODE_VORONOI_DOME, v0);
            float mv1 = modeV(MODE_VORONOI_DOME, v1);
            for (int lon = 0; lon < lonSegs; lon++) {
                float u0 = lon / (float) lonSegs;
                float u1 = (lon + 1) / (float) lonSegs;
                float t0 = (float) (u0 * Math.PI * 2.0);
                float t1 = (float) (u1 * Math.PI * 2.0);
                vc.addVertex(mat, Mth.cos(t0) * r0, y0, Mth.sin(t0) * r0).setUv(u0, mv0).setColor(r, g, b, a);
                vc.addVertex(mat, Mth.cos(t1) * r0, y0, Mth.sin(t1) * r0).setUv(u1, mv0).setColor(r, g, b, a);
                vc.addVertex(mat, Mth.cos(t1) * r1, y1, Mth.sin(t1) * r1).setUv(u1, mv1).setColor(r, g, b, a);
                vc.addVertex(mat, Mth.cos(t0) * r1, y1, Mth.sin(t0) * r1).setUv(u0, mv1).setColor(r, g, b, a);
            }
        }
    }

    // ==================== BACKWARD-COMPATIBLE HELPERS FOR FACILITY / ENTITY CALLERS ====================

    public static void drawGlyphQuad(PoseStack poseStack, MultiBufferSource buffers,
                                     float radius, int rgb, float alpha, float spinDeg) {
        drawAstralSigilQuad(poseStack, buffers, radius, rgb, alpha, spinDeg);
    }

    public static void drawShaderFlatRing(PoseStack poseStack, MultiBufferSource buffers, RenderType layer,
                                          float innerR, float outerR, int segments, int rgb, float alpha, float rotDeg) {
        drawDissolveShockRing(poseStack, buffers, layer, innerR, outerR, 0.02f, segments, rgb, alpha, rotDeg);
    }

    public static void drawShaderHemisphere(PoseStack poseStack, MultiBufferSource buffers, RenderType layer,
                                            float radius, int lonSegs, int latSegs, int rgb, float alpha) {
        drawVoronoiDome(poseStack, buffers, radius, lonSegs, latSegs, rgb, alpha);
    }

    public static void emitShaderTube(VertexConsumer vc, Matrix4f mat, Vec3 p0, Vec3 p1, float radius,
                                      int r, int g, int b, int a) {
        int rgb = ((r & 0xFF) << 16) | ((g & 0xFF) << 8) | (b & 0xFF);
        emitFlowCylinder(vc, mat, p0, p1, radius, radius, 12, rgb, Mth.clamp(a / 255.0f, 0.0f, 1.0f));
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
