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
 * V6.2 Bespoke Analytical Flow-Shader & Classic-ACA 3D World VFX Engine for Arsenal-999:
 * - Every named VFX cue has a dedicated 3D procedural geometry matching its lore, track aesthetic, and usage vector
 *   (zero fallback collapse into generic flat ground rings!).
 */
public final class ArsenalWorldVfxRenderer {
    private static final int MAX_ACTIVE_CUES = 72;

    public static final int MODE_PLASMA_BEAM = 0;
    public static final int MODE_SLASH_RIBBON = 1;
    public static final int MODE_SHOCK_DISSOLVE = 2;
    public static final int MODE_ASTRAL_GLYPH = 3;
    public static final int MODE_VORONOI_DOME = 4;
    public static final int MODE_TOKUSATSU_CREST = 5;
    public static final int MODE_ZEROONE_IMPACT_BANNER = 6;
    public static final int MODE_ZEA_HOLO_ORIGAMI = 7;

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
        // Deduplicate co-located sustained beams/auras/tethers so rapid ticks never stack multiple overlapping tubes!
        if ("EXCALIBUR_TORRENT".equals(cue.kind()) || "ONE_RING_WRAITH_AURA".equals(cue.kind())
                || "SPATIAL_CASE_UNFOLD".equals(cue.kind()) || "DIMENSION_POCKET_RIFT".equals(cue.kind())
                || "TETHER_FILAMENT".equals(cue.kind()) || "RUNE_WARD_ORBIT".equals(cue.kind())
                || "HOVERBOARD_WAKE".equals(cue.kind())) {
            ACTIVE.removeIf(ac -> cue.kind().equals(ac.cue.kind())
                    && ac.cue.from().distanceToSqr(cue.from()) < 25.0);
        }
        while (ACTIVE.size() >= MAX_ACTIVE_CUES) {
            ACTIVE.removeFirst();
        }
        ACTIVE.add(new ActiveCue(cue, now));
    }

    public static void enqueueLocal(String kind, Vec3 from, Vec3 to, float radius, int durationTicks,
                                    int primaryRgb, int accentRgb) {
        enqueue(new ArsenalPayloads.VfxCue(kind, from, to, radius, durationTicks, primaryRgb, accentRgb));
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
            float envFade = life < 0.12f ? (life / 0.12f) : (1.0f - Mth.clamp((life - 0.60f) / 0.40f, 0.0f, 1.0f));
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
                float pulse = 0.50f + 0.035f * Mth.sin(age * 0.35f);
                emitWireframeBox(vc, mat, from, pulse, 0.032f, r1, g1, b1, Math.round(170 * envFade));
                emitBox(vc, mat, from, 0.082f, r2, g2, b2, Math.round(215 * envFade));
            }
            case "MUZZLE_FLASH" -> {
                float flashEnv = (float) Math.pow(1.0f - life, 1.45);
                Vec3 delta = to.subtract(from);
                Vec3 fwd = delta.lengthSqr() > 1e-5 ? delta.normalize() : new Vec3(0, 0, 1);
                Vec3 upRef = Math.abs(fwd.y) > 0.92 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
                Vec3 right = fwd.cross(upRef).normalize();
                Vec3 up = right.cross(fwd).normalize();
                float r = Mth.clamp(cue.radius(), 0.22f, 0.65f);

                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        r * 0.24f, 0.010f, 10, c2, 0.96f * flashEnv * camFade);
                emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, from, from.lerp(to, 0.82),
                        r * 0.44f, 0.024f, 10, c1, 0.72f * flashEnv * camFade);
                double ventLen = r * (0.85 + 0.35 * life);
                for (int k = 0; k < 4; k++) {
                    double ang = k * (Math.PI * 0.5) + 0.35;
                    Vec3 radial = right.scale(Math.cos(ang)).add(up.scale(Math.sin(ang)));
                    Vec3 tip = from.add(fwd.scale(0.08)).add(radial.scale(ventLen));
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, from.add(fwd.scale(0.04)), tip,
                            r * 0.13f, 0.006f, 6, (k % 2 == 0) ? c2 : c1, 0.88f * flashEnv * camFade);
                }
            }
            case "ROCKET_BLAST_CONE" -> {
                // Directional back-blast thruster flame + orange-gold combustion Mach rings for rocket_jumper!
                Vec3 delta = to.subtract(from);
                Vec3 fwd = delta.lengthSqr() > 1e-4 ? delta.normalize() : new Vec3(0, -1, 0);
                float coneR = Mth.clamp(cue.radius() * 0.55f, 0.65f, 1.55f);
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, from, from.lerp(to, 0.85),
                        0.12f, coneR * 0.58f, 14, c2, 0.92f * alpha);
                emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, from, to,
                        0.18f, coneR, 14, c1, 0.68f * alpha);
                for (int k = 0; k < 3; k++) {
                    float t = Mth.clamp(0.20f + 0.28f * k + 0.22f * life, 0.1f, 1.0f);
                    emitDissolveCone(buffers.getBuffer(pureAdditiveLayer()), mat, from.lerp(to, t), fwd,
                            coneR * (0.45f + 0.65f * t), 0.38f, 20, (k % 2 == 0) ? c1 : c2, 0.84f * alpha);
                }
            }
            case "PRISM_REFLECT_FLASH" -> {
                // Directional hexagonal shield/mirror/katana parry flash perpendicular to incoming threat!
                Vec3 delta = to.subtract(from);
                Vec3 fwd = delta.lengthSqr() > 1e-4 ? delta.normalize() : new Vec3(0, 0, 1);
                Vec3 upRef = Math.abs(fwd.y) > 0.92 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
                Vec3 right = fwd.cross(upRef).normalize();
                Vec3 up = right.cross(fwd).normalize();
                float r = Mth.clamp(cue.radius() * (0.55f + 0.45f * life), 0.55f, 1.75f);
                float flash = 1.0f - life * 0.65f;

                // 6-sided vertical hexagonal prism rim in the guard plane
                Vec3[] hex = new Vec3[6];
                for (int i = 0; i < 6; i++) {
                    double a = i * (Math.PI / 3.0) + age * 0.12;
                    hex[i] = from.add(right.scale(Math.cos(a) * r)).add(up.scale(Math.sin(a) * r));
                }
                for (int i = 0; i < 6; i++) {
                    Vec3 p0 = hex[i];
                    Vec3 p1 = hex[(i + 1) % 6];
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, p0, p1,
                            0.036f, 0.036f, 6, (i % 2 == 0) ? c1 : c2, 0.92f * flash * camFade);
                    if (i % 2 == 0) {
                        emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, from, p0,
                                0.022f, 0.010f, 6, c2, 0.72f * flash * camFade);
                    }
                }
                emitDissolveCone(buffers.getBuffer(pureAdditiveLayer()), mat, from.add(fwd.scale(0.22 * life)), fwd,
                        r * 0.82f, 0.34f, 18, c1, 0.84f * flash * camFade);
            }
            case "WIRE_NET" -> {
                // 3D Cylindrical Electro-Capture Cage wrapping the snared target (never a flat ground ring!)
                float h = 1.65f;
                float cageR = Mth.clamp(cue.radius() * 0.46f, 0.56f, 1.05f) * (1.12f - 0.14f * Math.min(1.0f, life * 3.0f));
                int ribs = 6;
                for (int i = 0; i < ribs; i++) {
                    double a = i * (Math.PI * 2.0 / ribs) + age * 0.04;
                    double ox = Math.cos(a) * cageR;
                    double oz = Math.sin(a) * cageR;
                    Vec3 b0 = from.add(ox, 0.08, oz);
                    Vec3 b1 = from.add(ox * 0.88, h, oz * 0.88);
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, b0, b1,
                            0.024f, 0.020f, 6, c1, 0.86f * alpha);
                    double aNext = ((i + 1) % ribs) * (Math.PI * 2.0 / ribs) + age * 0.04;
                    Vec3 diagTop = from.add(Math.cos(aNext) * cageR * 0.92, h * 0.78, Math.sin(aNext) * cageR * 0.92);
                    emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, b0.add(0, 0.15, 0), diagTop,
                            0.016f, 0.016f, 6, c2, 0.68f * alpha);
                }
                for (float yf : new float[]{0.22f, 0.82f, 1.42f}) {
                    poseStack.pushPose();
                    poseStack.translate(from.x, from.y + yf, from.z);
                    drawDissolveShockRing(poseStack, buffers, pureAdditiveLayer(),
                            cageR * 0.90f, cageR * 1.02f, 0.03f, 20, (yf > 0.8f ? c2 : c1), 0.82f * alpha, age * 3.0f);
                    poseStack.popPose();
                }
            }
            case "KIHARA_VECTOR_RIPPLE" -> {
                // Kihara Amata Pull-Back Counter: directional inverted shock cone + 5 shattered vector spikes!
                Vec3 delta = to.subtract(from);
                Vec3 fwd = delta.lengthSqr() > 1e-4 ? delta.normalize() : new Vec3(0, 0.3, 1).normalize();
                Vec3 upRef = Math.abs(fwd.y) > 0.92 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
                Vec3 right = fwd.cross(upRef).normalize();
                Vec3 up = right.cross(fwd).normalize();
                float r = Mth.clamp(cue.radius() * 0.68f, 0.85f, 1.85f);

                // Inward-snapping reverse cone (t > 0.35 flips outward into rupture!)
                float snapR = life < 0.32f ? Mth.lerp(life / 0.32f, r * 1.15f, 0.18f) : Mth.lerp((life - 0.32f) / 0.68f, 0.18f, r * 1.35f);
                emitDissolveCone(buffers.getBuffer(pureAdditiveLayer()), mat, from, fwd.scale(-1.0),
                        snapR, 0.62f, 20, c1, 0.90f * alpha);
                for (int i = 0; i < 5; i++) {
                    double a = i * (Math.PI * 2.0 / 5.0) + 0.4;
                    Vec3 spikeDir = fwd.scale(0.55).add(right.scale(Math.cos(a) * 0.82)).add(up.scale(Math.sin(a) * 0.82)).normalize();
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat,
                            from.add(spikeDir.scale(0.15)), from.add(spikeDir.scale(0.45 + r * 0.85 * life)),
                            0.042f, 0.008f, 6, (i % 2 == 0) ? c2 : c1, 0.92f * alpha);
                }
            }
            case "HOLY_EARTH_WAVE" -> {
                // Ascalon Dragon-Slayer Ground Furrow Wave traveling from caster `from` -> 12m `to`!
                Vec3 delta = to.subtract(from);
                Vec3 flat = new Vec3(delta.x, 0, delta.z);
                double totalLen = Math.max(1.5, flat.length());
                Vec3 fwd = flat.lengthSqr() > 1e-4 ? flat.normalize() : new Vec3(0, 0, 1);
                Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
                Vec3 head = from.add(fwd.scale(totalLen * Mth.clamp(life * 1.18f, 0.08f, 1.0f)));
                Vec3 tail = from.add(fwd.scale(totalLen * Math.max(0.0f, life * 1.18f - 0.42f)));

                // Plowing vertical holy blade crest + V-chevron earth-splitter wings
                emitSlashRibbonArc(buffers.getBuffer(pureAdditiveLayer()), mat,
                        head.subtract(fwd.scale(0.9)).add(0, 0.95, 0), fwd, right,
                        1.45f, 1.95f, 0.58f, 18, c1, 0.94f * alpha);
                Vec3 wingL = head.subtract(fwd.scale(1.35)).subtract(right.scale(1.25)).add(0, 0.35, 0);
                Vec3 wingR = head.subtract(fwd.scale(1.35)).add(right.scale(1.25)).add(0, 0.35, 0);
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, head.add(0, 0.25, 0), wingL, 0.08f, 0.02f, 8, c2, 0.88f * alpha);
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, head.add(0, 0.25, 0), wingR, 0.08f, 0.02f, 8, c2, 0.88f * alpha);
                emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, tail.add(0, 0.12, 0), head.add(0, 0.18, 0),
                        0.12f, 0.26f, 10, c1, 0.72f * alpha);
            }
            case "AGRI_SCAN" -> {
                // Classic-ACA Orthographic Laser Scan Beam from Muzzle (`from`) -> Target Grid (`to`)!
                if (from.distanceToSqr(to) > 0.35) {
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, from, to.add(0, 0.15, 0),
                            0.036f, 0.085f, 10, c1, 0.88f * alpha);
                }
                float half = Mth.clamp(cue.radius() * 0.75f, 1.5f, 2.6f);
                double gy = Math.floor(to.y) + 0.06;
                double cx = to.x, cz = to.z;
                // Sweep scanbar moving across the 5x5 grid + crisp perimeter wireframe lines
                double scanZ = cz - half + (2.0 * half) * life;
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat,
                        new Vec3(cx - half, gy + 0.02, scanZ), new Vec3(cx + half, gy + 0.02, scanZ),
                        0.042f, 0.042f, 6, c2, 0.94f * alpha);
                for (int g = -2; g <= 2; g++) {
                    double off = (g / 2.0) * half;
                    float lineA = (Math.abs(g) == 2 ? 0.76f : 0.38f) * alpha;
                    emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat,
                            new Vec3(cx - half, gy, cz + off), new Vec3(cx + half, gy, cz + off),
                            0.018f, 0.018f, 6, c1, lineA);
                    emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat,
                            new Vec3(cx + off, gy, cz - half), new Vec3(cx + off, gy, cz + half),
                            0.018f, 0.018f, 6, c1, lineA);
                }
            }
            case "DECONSTRUCT_GRID", "BIO_CAPTURE_MATRIX" -> {
                // Classic-ACA 3D Holographic Wireframe Cube Lattice (phase_deconstructor & bio_capsule / capture_ball!)
                boolean capture = "BIO_CAPTURE_MATRIX".equals(cue.kind());
                float rawScale = Mth.clamp(cue.radius() * 0.42f, 0.48f, 1.65f);
                float hs = capture ? rawScale * (1.15f - 0.72f * life) : rawScale * (0.82f + 0.28f * life);
                if (capture && from.distanceToSqr(to) > 0.25) {
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                            0.032f, 0.065f, 8, c2, 0.88f * alpha);
                }
                Vec3 center = capture ? to : from;
                VertexConsumer xvc = buffers.getBuffer(xrayLayer());
                int r1 = (c1 >> 16) & 0xFF, g1 = (c1 >> 8) & 0xFF, b1 = c1 & 0xFF;
                int r2 = (c2 >> 16) & 0xFF, g2 = (c2 >> 8) & 0xFF, b2 = c2 & 0xFF;
                emitWireframeBox(xvc, mat, center, hs, 0.022f, r1, g1, b1, Math.round(195 * alpha));
                emitWireframeBox(xvc, mat, center, hs * 0.56f, 0.016f, r2, g2, b2, Math.round(215 * alpha));
            }
            case "RUNE_WARD_ORBIT" -> {
                // 3 Floating Burning Talisman Ward Plaques orbiting around caster's torso at 120-deg spacing!
                float orbitR = 1.08f;
                for (int i = 0; i < 3; i++) {
                    double ang = age * 0.16 + i * (Math.PI * 2.0 / 3.0);
                    double px = from.x + Math.cos(ang) * orbitR;
                    double pz = from.z + Math.sin(ang) * orbitR;
                    double py = from.y + 1.02 + 0.12 * Math.sin(age * 0.25 + i * 2.1);
                    Vec3 cardBot = new Vec3(px, py - 0.26, pz);
                    Vec3 cardTop = new Vec3(px, py + 0.26, pz);
                    Vec3 tang = new Vec3(-Math.sin(ang) * 0.15, 0, Math.cos(ang) * 0.15);
                    // Vertical rectangular glowing talisman plaque frame + fiery core
                    emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, cardBot, cardTop,
                            0.13f, 0.13f, 6, c1, 0.86f * alpha);
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, cardBot.add(0, 0.05, 0), cardTop.subtract(0, 0.05, 0),
                            0.055f, 0.055f, 6, c2, 0.95f * alpha);
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, cardBot.subtract(tang), cardBot.add(tang),
                            0.022f, 0.022f, 6, 0xFFF2B2, 0.90f * alpha);
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, cardTop.subtract(tang), cardTop.add(tang),
                            0.022f, 0.022f, 6, 0xFFF2B2, 0.90f * alpha);
                }
            }
            case "RUNE_BURST" -> {
                // 3D Octahedral Runic Cross-Flare + Ascending Flame-Script Spiral (zero flat ground ring!)
                float r = Mth.clamp(cue.radius() * 0.62f, 0.75f, 1.95f) * (0.45f + 0.65f * life);
                Vec3[][] axes = {
                        {from.subtract(r, 0, 0), from.add(r, 0, 0)},
                        {from.subtract(0, r * 0.85, 0), from.add(0, r * 1.05, 0)},
                        {from.subtract(0, 0, r), from.add(0, 0, r)}
                };
                for (Vec3[] ax : axes) {
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, ax[0], ax[1],
                            0.055f * (1.1f - 0.6f * life), 0.055f * (1.1f - 0.6f * life), 8, c2, 0.92f * alpha);
                }
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat,
                        from.subtract(0, r * 0.55, 0), from.add(0, r * 0.95, 0),
                        r * 0.62f, 0.075f, 1.8f, 20, age * 0.55f, c1, 0.88f * alpha);
            }
            case "CRIMSON_BURST" -> {
                // Body Crystal Overdrive: vertical ascending bio-crimson lightning & twin aura spirals enveloping body!
                Vec3 feet = from.add(0, 0.12, 0);
                Vec3 crown = from.add(0, 1.95, 0);
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, feet, crown,
                        0.68f + 0.25f * life, 0.085f, 2.2f, 24, age * 0.60f, c1, 0.90f * alpha);
                emitHelicalRibbon(buffers.getBuffer(pureTranslucentLayer()), mat, feet, crown,
                        0.56f + 0.20f * life, 0.065f, -1.9f, 22, -age * 0.52f, c2, 0.82f * alpha);
                for (int b = 0; b < 4; b++) {
                    double a = b * (Math.PI * 0.5) + age * 0.22;
                    Vec3 p0 = feet.add(Math.cos(a) * 0.45, 0.1, Math.sin(a) * 0.45);
                    Vec3 pMid = from.add(Math.cos(a + 0.4) * 0.72, 1.0, Math.sin(a + 0.4) * 0.72);
                    Vec3 p1 = crown.add(Math.cos(a + 0.8) * 0.35, 0.0, Math.sin(a + 0.8) * 0.35);
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, p0, pMid, 0.036f, 0.028f, 6, c1, 0.92f * alpha);
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, pMid, p1, 0.028f, 0.010f, 6, c2, 0.92f * alpha);
                }
            }
            case "LOTUS_RING" -> {
                // 8-Petal 3D Blooming Sacred Lotus Flower unfurling upward & outward around caster!
                float bloom = 0.45f + 0.55f * (float) Math.pow(life, 0.65);
                float petalR = Mth.clamp(cue.radius() * 0.48f, 1.4f, 2.8f) * bloom;
                for (int p = 0; p < 8; p++) {
                    double ang = p * (Math.PI * 0.25) + age * 0.03;
                    Vec3 dir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
                    Vec3 tang = new Vec3(-dir.z, 0, dir.x);
                    Vec3 root = from.add(dir.scale(0.28)).add(0, 0.14, 0);
                    Vec3 ctrl = from.add(dir.scale(petalR * 0.72)).add(0, 0.18 + 0.35 * bloom, 0);
                    Vec3 tip = from.add(dir.scale(petalR)).add(0, 0.75 + 0.45 * bloom, 0);
                    emitBezierFlowRibbon(buffers.getBuffer(pureTranslucentLayer()), mat, root, ctrl, tip,
                            0.24f, 12, (p % 2 == 0) ? c1 : c2, 0.86f * alpha);
                    emitBezierFlowRibbon(buffers.getBuffer(pureAdditiveLayer()), mat,
                            root.add(tang.scale(0.02)), ctrl, tip, 0.10f, 12, 0xFFFFFF, 0.90f * alpha);
                }
            }
            case "BBALL_SLAM" -> {
                // Glow Basketball Slam Dunk: angled neon hoop rim + vertical meteor dunk streak!
                Vec3 rimCenter = from.add(0, 1.45, 0);
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat,
                        from.add(0, 2.45, 0), from.add(0, 0.15, 0),
                        0.22f * (1.0f - 0.5f * life), 0.06f, 12, c1, 0.92f * alpha);
                poseStack.pushPose();
                poseStack.translate(rimCenter.x, rimCenter.y, rimCenter.z);
                poseStack.mulPose(Axis.XP.rotationDegrees(16.0f));
                drawDissolveShockRing(poseStack, buffers, pureAdditiveLayer(),
                        0.52f, 0.68f + 0.55f * life, 0.05f, 22, c1, 0.90f * alpha, age * 8.0f);
                poseStack.popPose();
                for (int k = 0; k < 6; k++) {
                    double a = k * (Math.PI / 3.0) + 0.25;
                    Vec3 netTop = rimCenter.add(Math.cos(a) * 0.52, 0.0, Math.sin(a) * 0.52);
                    Vec3 netBot = rimCenter.add(Math.cos(a) * 0.28, -0.58, Math.sin(a) * 0.28);
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, netTop, netBot,
                            0.018f, 0.014f, 6, c2, 0.84f * alpha);
                }
            }
            case "STORM_AURA_RING" -> {
                // Motivated Plastic Chair Storm Breeze: 3 rising helical wind-blade ribbons curling gently around the chair!
                Vec3 base = from;
                Vec3 top = from.add(0, 1.45, 0);
                for (int s = 0; s < 3; s++) {
                    emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, base, top,
                            0.95f + 0.12f * s, 0.055f, (s % 2 == 0 ? 1.4f : -1.3f), 20,
                            age * 0.36f + s * 2.094f, (s == 1) ? c2 : c1, 0.80f * alpha);
                }
            }
            case "CHRONOS_REWIND_SPIRAL" -> {
                // Sand of Time 5-Second Rewind: counter-clockwise reversing hourglass dual-cone helices + rewind clock hands!
                Vec3 bot = from.add(0, 0.08, 0);
                Vec3 waist = from.add(0, 1.02, 0);
                Vec3 top = from.add(0, 1.96, 0);
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, bot, waist,
                        0.85f, 0.065f, -1.8f, 18, -age * 0.75f, c1, 0.90f * alpha);
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, waist, top,
                        0.85f, 0.065f, -1.8f, 18, -age * 0.75f + 3.14f, c2, 0.90f * alpha);
                double revAng = -age * 0.55;
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, waist,
                        waist.add(Math.cos(revAng) * 0.78, 0, Math.sin(revAng) * 0.78),
                        0.045f, 0.015f, 8, 0xFFFFFF, 0.94f * alpha);
            }
            case "HOVERBOARD_WAKE" -> {
                // Anti-gravity hoverboard twin cyan thruster wake rails!
                Vec3 delta = to.subtract(from);
                Vec3 fwd = delta.lengthSqr() > 1e-4 ? delta.normalize() : new Vec3(0, 0, 1);
                Vec3 side = new Vec3(-fwd.z, 0, fwd.x).normalize();
                for (int s = -1; s <= 1; s += 2) {
                    Vec3 r0 = from.add(side.scale(0.24 * s)).add(0, 0.12, 0);
                    Vec3 r1 = to.add(side.scale(0.18 * s)).add(0, 0.12, 0);
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, r0, r1,
                            0.055f, 0.014f, 8, c1, 0.88f * alpha);
                }
            }
            case "ELECTRIC_SPARK_BURST" -> {
                float sparkEnv = 1.0f - life * 0.75f;
                float span = Mth.clamp(cue.radius() * 0.58f, 0.65f, 1.85f);
                for (int b = 0; b < 6; b++) {
                    double yawA = b * 1.0472 + (c1 & 7) * 0.31;
                    double elev = ((b % 3) - 1) * 0.46 + 0.18;
                    Vec3 dir = new Vec3(Math.cos(yawA), elev, Math.sin(yawA)).normalize();
                    Vec3 elbow = from.add(dir.scale(span * 0.52))
                            .add(Math.sin(age * 2.7 + b * 1.9) * 0.18, Math.cos(age * 3.1 + b) * 0.16, Math.cos(age * 2.3 + b * 2.4) * 0.18);
                    Vec3 tip = from.add(dir.scale(span * (0.72 + 0.34 * life)));
                    int col = (b % 2 == 0) ? c1 : c2;
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, from, elbow, 0.036f, 0.024f, 6, col, 0.94f * sparkEnv * camFade);
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, elbow, tip, 0.024f, 0.006f, 6, 0xFFFFFF, 0.90f * sparkEnv * camFade);
                }
            }
            case "BLADE_IGNITE_FLARE" -> {
                float flare = Mth.sin(life * (float) Math.PI);
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        0.055f + 0.045f * flare, 0.012f, 10, c2, 0.92f * alpha);
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        0.14f * (0.6f + 0.5f * flare), 0.032f, 1.6f, 16, age * 0.75f, c1, 0.84f * alpha);
            }
            case "CONFETTI_STAR_BURST" -> {
                float pop = (float) Math.pow(life, 0.55);
                float fadeOut = 1.0f - life * 0.82f;
                float r = Mth.clamp(cue.radius() * 0.75f, 0.9f, 1.9f);
                for (int i = 0; i < 8; i++) {
                    double ang = i * (Math.PI * 0.25) + 0.2;
                    double yLift = 0.15 + (i % 2) * 0.32;
                    Vec3 dir = new Vec3(Math.cos(ang), yLift, Math.sin(ang)).normalize();
                    Vec3 p0 = from.add(dir.scale(0.25 + r * 0.42 * pop));
                    Vec3 p1 = from.add(dir.scale(0.45 + r * 0.95 * pop));
                    int col = (i % 2 == 0) ? c1 : c2;
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, p0, p1, 0.052f, 0.010f, 6, col, 0.92f * fadeOut * camFade);
                }
            }
            case "SHRINK_SPOTLIGHT_CONE" -> {
                float targetR = Mth.clamp(cue.radius(), 0.65f, 1.45f);
                emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, from, to,
                        0.08f, targetR, 18, c1, 0.54f * alpha);
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        0.042f, targetR * 0.42f, 16, c2, 0.88f * alpha);
                Vec3 delta = to.subtract(from);
                double len = delta.length();
                if (len > 0.25) {
                    Vec3 dir = delta.scale(1.0 / len);
                    for (int s = 0; s < 4; s++) {
                        float f = Mth.frac(0.22f * s + age * 0.075f);
                        Vec3 rc = from.lerp(to, 0.22 + 0.74 * f);
                        float rr = Mth.lerp(f, 0.14f, targetR) * (1.06f - 0.36f * life);
                        emitDissolveCone(buffers.getBuffer(pureAdditiveLayer()), mat, rc, dir,
                                rr, 0.18f, 22, (s % 2 == 0) ? c2 : c1, 0.82f * alpha);
                    }
                }
            }
            case "NEURALYZER_FLASH" -> {
                float flashEnv = (float) Math.pow(1.0f - life, 1.75);
                Vec3 delta = to.subtract(from);
                Vec3 fwd = delta.lengthSqr() > 1e-4 ? delta.normalize() : new Vec3(0, 0, 1);
                float yaw = (float) Math.toDegrees(Math.atan2(fwd.x, fwd.z));
                float pitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(fwd.y, -0.98f, 0.98f)));
                poseStack.pushPose();
                poseStack.translate(from.x, from.y, from.z);
                poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0f + pitch));
                drawAstralSigilQuad(poseStack, buffers, 0.48f + 0.88f * (1.0f - flashEnv), 0xFFFFFF, 0.96f * flashEnv * camFade, age * 14.0f);
                drawAstralSigilQuad(poseStack, buffers, 0.22f, c1, 0.95f * flashEnv * camFade, -age * 9.0f);
                poseStack.popPose();
                emitDissolveCone(buffers.getBuffer(pureAdditiveLayer()), mat, from.add(fwd.scale(0.24 + 0.55 * life)), fwd,
                        0.34f + 1.20f * life, 0.68f, 24, c2, 0.90f * flashEnv * camFade);
            }
            case "NANO_MIST_SPRAY" -> {
                emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, from, to,
                        0.048f, 0.58f + 0.24f * life, 14, c1, 0.46f * alpha);
                Vec3 delta = to.subtract(from);
                Vec3 fwd = delta.lengthSqr() > 1e-4 ? delta.normalize() : new Vec3(0, 0, 1);
                for (int p = 0; p < 5; p++) {
                    float t = Mth.clamp((p + life * 1.6f) / 5.6f, 0.06f, 1.0f);
                    Vec3 pc = from.lerp(to, t);
                    float pr = (0.11f + 0.64f * t) * (0.85f + 0.30f * life);
                    emitDissolveCone(buffers.getBuffer(pureTranslucentLayer()), mat, pc, fwd,
                            pr, 0.30f, 18, (p % 2 == 0) ? c1 : c2, 0.66f * alpha);
                }
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        0.30f, 0.042f, 2.2f, 20, age * 0.35f, c2, 0.78f * alpha);
            }
            case "RADAR_SWEEP_WAVE" -> {
                // Forward-projected compact radar fan arc (never slices across player's 1st-person chest!)
                Vec3 delta = to.subtract(from);
                Vec3 fwd = new Vec3(delta.x, 0, delta.z);
                fwd = fwd.lengthSqr() > 1e-4 ? fwd.normalize() : new Vec3(0, 0, 1);
                Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
                float maxR = Mth.clamp(cue.radius(), 1.15f, 3.2f);
                for (int w = 0; w < 2; w++) {
                    float f = Mth.clamp(life * 1.15f - w * 0.28f, 0.0f, 1.0f);
                    if (f <= 0.04f) continue;
                    float arcR = 0.25f + maxR * f;
                    int segs = 12;
                    for (int s = 0; s < segs; s++) {
                        double a0 = (-0.5 + s / (double) segs) * 1.35;
                        double a1 = (-0.5 + (s + 1) / (double) segs) * 1.35;
                        Vec3 p0 = from.add(fwd.scale(Math.cos(a0) * arcR)).add(right.scale(Math.sin(a0) * arcR));
                        Vec3 p1 = from.add(fwd.scale(Math.cos(a1) * arcR)).add(right.scale(Math.sin(a1) * arcR));
                        emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, p0, p1,
                                0.026f, 0.026f, 6, (w == 0 ? c2 : c1), (0.90f - 0.32f * w) * (1.0f - f * 0.45f) * alpha);
                    }
                }
            }
            case "MAG_TRACTOR_SPIRAL" -> {
                emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, to, from,
                        0.46f, 0.06f, 14, c1, 0.42f * alpha);
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, to, from,
                        0.42f, 0.055f, 3.0f, 26, -age * 0.65f, c1, 0.86f * alpha);
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, to, from,
                        0.36f, 0.042f, -2.6f, 24, age * 0.58f, c2, 0.82f * alpha);
                Vec3 delta = from.subtract(to);
                if (delta.lengthSqr() > 0.15) {
                    Vec3 pullDir = delta.normalize();
                    for (int k = 0; k < 3; k++) {
                        float t = Mth.frac(0.33f * k + age * 0.09f);
                        Vec3 rc = to.lerp(from, t);
                        emitDissolveCone(buffers.getBuffer(pureAdditiveLayer()), mat, rc, pullDir,
                                Mth.lerp(t, 0.56f, 0.12f), 0.22f, 18, c2, 0.78f * alpha);
                    }
                }
            }
            case "DREAM_CLOUD_AURA" -> {
                Vec3 base = from.add(0, 0.18, 0);
                Vec3 crown = from.add(0, 2.05, 0);
                for (int s = 0; s < 3; s++) {
                    emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, base, crown,
                            0.88f + 0.10f * s, 0.085f, (s % 2 == 0 ? 1.35f : -1.25f), 24,
                            age * 0.22f + s * 2.094f, (s == 1) ? c2 : c1, 0.84f * alpha);
                }
            }
            case "DIRECTIONAL_SONIC_CONE" -> {
                Vec3 delta = to.subtract(from);
                Vec3 fwd = delta.lengthSqr() > 1e-4 ? delta.normalize() : new Vec3(0, 0, 1);
                float maxR = Mth.clamp(cue.radius() * 0.28f, 1.15f, 2.05f);
                for (int k = 0; k < 5; k++) {
                    float t = Mth.clamp((k + life * 1.8f) / 5.8f, 0.05f, 1.0f);
                    Vec3 rc = from.lerp(to, t);
                    float rr = Mth.lerp(t, 0.16f, maxR);
                    emitDissolveCone(buffers.getBuffer(pureAdditiveLayer()), mat, rc, fwd,
                            rr, 0.26f + 0.22f * t, 24, (k % 2 == 0) ? c1 : c2, 0.86f * alpha);
                }
                emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, from, from.lerp(to, 0.72),
                        0.08f, maxR * 0.48f, 14, c1, 0.34f * alpha);
            }
            case "RAILGUN_CONES" -> {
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
                float rad = Mth.clamp(cue.radius() * 0.25f, 0.32f, 1.15f) * (1.12f - 0.52f * life);
                emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, from, to,
                        rad * 0.92f, rad * 0.78f, 18, 0xE6A41E, 0.44f * alpha);
                emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, from, to,
                        rad * 0.48f, rad * 0.36f, 18, c1, 0.64f * alpha);
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        rad * 0.16f, rad * 0.11f, 14, 0xFFE28A, 0.38f * alpha);
                emitHelicalRibbon(buffers.getBuffer(pureTranslucentLayer()), mat, from, to,
                        rad * 1.12f, 0.11f, 2.5f, 34, age * 0.35f, 0xF5B828, 0.56f * alpha);
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        rad * 1.24f, 0.085f, -2.3f, 32, -age * 0.32f + 1.57f, c2, 0.42f * alpha);
                Vec3 dir = to.subtract(from);
                if (dir.lengthSqr() > 1e-3) {
                    Vec3 fwd = dir.normalize();
                    emitDissolveCone(buffers.getBuffer(pureTranslucentLayer()), mat, from.add(fwd.scale(0.75)), fwd,
                            rad * 1.55f, 0.95f, 26, 0xF2B224, 0.50f * alpha);
                }
            }
            case "SPATIAL_CASE_UNFOLD" -> {
                float open = life < 0.25f ? (life / 0.25f) : 1.0f;
                float hs = (0.20f + 0.16f * open) * (1.0f + 0.04f * Mth.sin(age * 0.4f));
                Vec3 delta = to.subtract(from);
                Vec3 fwd = delta.lengthSqr() > 1e-4 ? delta.normalize() : new Vec3(0, 0, 1);
                Vec3 center = from.lerp(to, 0.42);
                double[][] corners = {
                        {-1, -1, -1}, {1, -1, -1}, {1, 1, -1}, {-1, 1, -1},
                        {-1, -1,  1}, {1, -1,  1}, {1, 1,  1}, {-1, 1,  1}
                };
                int[][] edges = {
                        {0, 1}, {1, 2}, {2, 3}, {3, 0},
                        {4, 5}, {5, 6}, {6, 7}, {7, 4},
                        {0, 4}, {1, 5}, {2, 6}, {3, 7}
                };
                double spin = age * 0.09;
                double cs = Math.cos(spin), sn = Math.sin(spin);
                Vec3[] pts = new Vec3[8];
                for (int i = 0; i < 8; i++) {
                    double lx = corners[i][0] * hs;
                    double ly = corners[i][1] * hs;
                    double lz = corners[i][2] * hs;
                    pts[i] = center.add(lx * cs - lz * sn, ly, lx * sn + lz * cs);
                }
                for (int e = 0; e < edges.length; e++) {
                    int col = (e >= 8) ? c2 : c1;
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat,
                            pts[edges[e][0]], pts[edges[e][1]], 0.018f, 0.018f, 8, col, 0.84f * alpha);
                }
                float yaw = (float) Math.toDegrees(Math.atan2(fwd.x, fwd.z));
                poseStack.pushPose();
                poseStack.translate(center.x, center.y, center.z);
                poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
                drawModeQuad(poseStack, buffers, pureTranslucentLayer(), MODE_ASTRAL_GLYPH, 0.56f * open, c1, 0.72f * alpha, age * 3.6f);
                popPose(poseStack);
            }
            case "SPATIAL_DOOR_SHIMMER" -> {
                // Properly oriented vertical (or floor-aligned) Portal / Golden Vault Aperture (never clips horizontally into walls!)
                float open = life < 0.25f ? (life / 0.25f) : 1.0f;
                Vec3 delta = to.subtract(from);
                Vec3 normal = delta.lengthSqr() > 1e-4 ? delta.normalize() : new Vec3(0, 0, 1);
                boolean horizontalFloor = Math.abs(normal.y) > 0.88;
                float r = Mth.clamp(cue.radius() * 0.78f, 0.85f, 1.65f) * open;
                poseStack.pushPose();
                poseStack.translate(from.x, from.y, from.z);
                if (!horizontalFloor) {
                    float yaw = (float) Math.toDegrees(Math.atan2(normal.x, normal.z));
                    poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
                    poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
                    poseStack.scale(0.80f, 1.0f, 1.24f);
                }
                drawModeQuad(poseStack, buffers, pureTranslucentLayer(), MODE_ASTRAL_GLYPH, r, c1, 0.84f * alpha, age * 3.8f);
                drawDissolveShockRing(poseStack, buffers, pureAdditiveLayer(), r * 0.76f, r * 1.04f, 0.04f, 28, c2, 0.82f * alpha, -age * 5.0f);
                poseStack.popPose();
            }
            case "DIMENSION_POCKET_RIFT" -> {
                float open = life < 0.22f ? (life / 0.22f) : 1.0f;
                Vec3 delta = to.subtract(from);
                Vec3 fwd = delta.lengthSqr() > 1e-4 ? delta.normalize() : new Vec3(0, 0, 1);
                Vec3 portalAt = from.lerp(to, 0.48);
                float yaw = (float) Math.toDegrees(Math.atan2(fwd.x, fwd.z));
                poseStack.pushPose();
                poseStack.translate(portalAt.x, portalAt.y, portalAt.z);
                poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0f));
                poseStack.scale(open, 1.0f, open * 0.78f);
                drawDissolveShockRing(poseStack, buffers, pureTranslucentLayer(), 0.0f, 0.52f, 0.01f, 28, 0x160730, 0.88f * alpha, age * 1.8f);
                drawDissolveShockRing(poseStack, buffers, pureTranslucentLayer(), 0.14f, 0.62f, 0.03f, 28, c1, 0.68f * alpha, -age * 5.4f);
                drawModeQuad(poseStack, buffers, pureTranslucentLayer(), MODE_ASTRAL_GLYPH, 0.64f, c2, 0.76f * alpha, age * 4.2f);
                drawDissolveShockRing(poseStack, buffers, pureAdditiveLayer(), 0.48f, 0.68f, 0.02f, 28, 0xFFE27A, 0.72f * alpha, age * 6.2f);
                poseStack.popPose();
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, from, portalAt.add(fwd.scale(0.35)),
                        0.32f * open, 0.045f, 2.2f, 22, age * 0.45f, c2, 0.74f * alpha);
            }
            case "ONE_RING_WRAITH_AURA" -> {
                Vec3 feet = from.add(0, 0.06, 0);
                Vec3 chest = from.add(0, 1.18, 0);
                Vec3 head = from.add(0, 1.86, 0);
                poseStack.pushPose();
                poseStack.translate(feet.x, feet.y, feet.z);
                drawDissolveShockRing(poseStack, buffers, pureTranslucentLayer(), 0.18f, 1.32f, 0.04f, 32, 0x160A22, 0.72f * alpha, -age * 2.2f);
                drawModeQuad(poseStack, buffers, pureTranslucentLayer(), MODE_ASTRAL_GLYPH, 1.36f, c1, 0.86f * alpha, age * 2.8f);
                poseStack.popPose();
                emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, feet.add(0, 0.06, 0), chest,
                        0.48f, 0.34f, 16, 0x1F1430, 0.56f * alpha);
                emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, chest, head,
                        0.32f, 0.18f, 14, 0x2A1C3E, 0.52f * alpha);
                emitHelicalRibbon(buffers.getBuffer(pureTranslucentLayer()), mat, feet.add(0, 0.10, 0), head,
                        0.46f, 0.075f, 1.8f, 26, age * 0.25f, c1, 0.62f * alpha);
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, feet.add(0, 0.15, 0), head.subtract(0, 0.12, 0),
                        0.38f, 0.048f, -1.6f, 24, -age * 0.28f, 0x9CC4E8, 0.48f * alpha);
            }
            case "MIRAGE_PRISM_SHATTER" -> {
                Vec3 ctrl = mid.add(0.0, 0.55, 0.0);
                emitBezierFlowRibbon(buffers.getBuffer(pureTranslucentLayer()), mat, from.add(0, 0.95, 0), ctrl.add(0, 0.95, 0), to.add(0, 0.95, 0),
                        0.34f, 22, c1, 0.74f * alpha);
                emitBezierFlowRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, from.add(0, 1.0, 0), ctrl.add(0, 1.0, 0), to.add(0, 1.0, 0),
                        0.15f, 22, c2, 0.78f * alpha);
                for (int i = 0; i < 6; i++) {
                    double a = i * (Math.PI / 3.0) + age * 0.18;
                    Vec3 shard0 = from.add(Math.cos(a) * 0.35, 0.65 + (i % 2) * 0.45, Math.sin(a) * 0.35);
                    Vec3 shard1 = shard0.add(Math.cos(a) * 0.65 * life, 0.35 * life, Math.sin(a) * 0.65 * life);
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, shard0, shard1,
                            0.048f, 0.010f, 6, (i % 2 == 0) ? c1 : c2, 0.88f * alpha);
                }
            }
            case "GRIMOIRE_PILLAR" -> {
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
            case "GRIMOIRE_STARFALL" -> {
                // Chapter 3 Grand Cathedral Starfall: 5 angled celestial lances raining sequentially from sky!
                float zoneR = Mth.clamp(cue.radius() * 0.55f, 2.2f, 4.5f);
                for (int s = 0; s < 5; s++) {
                    float subLife = Mth.clamp((life - s * 0.10f) / 0.60f, 0.0f, 1.0f);
                    if (subLife <= 0.01f || subLife >= 1.0f) continue;
                    double ang = s * 1.2566 + 0.4;
                    double dist = (s == 0) ? 0.0 : zoneR * 0.72;
                    Vec3 impact = to.add(Math.cos(ang) * dist, 0.05, Math.sin(ang) * dist);
                    Vec3 skyOrig = impact.add(Math.cos(ang + 0.8) * 2.4, 11.5, Math.sin(ang + 0.8) * 2.4);
                    Vec3 spearHead = skyOrig.lerp(impact, Math.min(1.0f, subLife * 1.6f));
                    Vec3 spearTail = skyOrig.lerp(impact, Math.max(0.0f, subLife * 1.6f - 0.55f));
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, spearTail, spearHead,
                            0.08f, 0.18f, 12, (s % 2 == 0) ? c1 : c2, 0.95f * alpha);
                    if (subLife >= 0.58f) {
                        poseStack.pushPose();
                        poseStack.translate(impact.x, impact.y + 0.06, impact.z);
                        drawAstralSigilQuad(poseStack, buffers, 1.25f * subLife, c2, (1.15f - subLife) * alpha, age * 4.0f);
                        poseStack.popPose();
                    }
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

                float arcR = Mth.clamp(cue.radius() * 0.72f, 1.15f, 2.85f) * (0.86f + 0.24f * life);
                float bladeW = arcR * (isScar ? 0.36f : 0.42f);
                float span = isScar ? 2.35f : (isGale ? 2.65f : 2.15f);
                Vec3 arcCenter = mid.subtract(fwd.scale(arcR * 0.52));

                emitSlashRibbonArc(buffers.getBuffer(pureTranslucentLayer()), mat, arcCenter, fwd, planeNormal,
                        arcR, span, bladeW, 24, c1, 0.90f * alpha);
                emitSlashRibbonArc(buffers.getBuffer(pureAdditiveLayer()), mat, arcCenter, fwd, planeNormal,
                        arcR * 1.015f, span * 0.94f, bladeW * 0.48f, 24, c2, 0.96f * alpha);

                if (isScar) {
                    Vec3 crossNormal = up.scale(Math.cos(-tr * 1.15)).add(right.scale(Math.sin(-tr * 1.15))).normalize();
                    emitSlashRibbonArc(buffers.getBuffer(pureAdditiveLayer()), mat, arcCenter, fwd, crossNormal,
                            arcR * 0.92f, span * 0.84f, bladeW * 0.32f, 22, c2, 0.80f * alpha);
                }
            }
            case "SPLINE_RIBBON" -> {
                Vec3 ctrl = mid.add(0.0, 0.42, 0.0);
                emitBezierFlowRibbon(buffers.getBuffer(pureTranslucentLayer()), mat, from, ctrl, to, 0.26f, 20, c1, 0.84f * alpha);
                emitBezierFlowRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, from, ctrl, to, 0.12f, 20, c2, 0.94f * alpha);
            }
            case "LIGHTNING_ARC", "TETHER_FILAMENT" -> {
                boolean isTether = "TETHER_FILAMENT".equals(cue.kind());
                int branches = isTether ? 1 : 2;
                for (int br = 0; br < branches; br++) {
                    int segs = 12;
                    double amp = isTether ? 0.08 : (0.38 + br * 0.16);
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
                    float rOut = isTether ? 0.055f : (br == 0 ? 0.088f : 0.052f);
                    for (int i = 0; i < segs; i++) {
                        emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, pts[i], pts[i + 1],
                                rOut, rOut, 8, c1, (br == 0 ? 0.86f : 0.62f) * alpha);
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
            }
            case "NANASEN_WIRES" -> {
                // Kanzaki Kaori Nanasen (7-Flash Wire Cut): razor-thin silver wires snapping sequentially at t=0..6 + t=10 koiguchi glint!
                float r = cue.radius();
                for (int i = 0; i < 7; i++) {
                    float appearAt = i * 0.95f;
                    if (age < appearAt) continue;
                    float wireLife = Mth.clamp((age - appearAt) / 8.5f, 0.0f, 1.0f);
                    float wireFade = 1.0f - wireLife * 0.85f;
                    double ang = i * 2.199 + 0.35;
                    Vec3 a = from.add(Math.cos(ang) * r, -0.55 + (i % 4) * 0.48, Math.sin(ang) * r);
                    Vec3 b = from.add(Math.cos(ang + 2.72) * r, 0.95 - (i % 3) * 0.52, Math.sin(ang + 2.72) * r);
                    Vec3 curB = a.lerp(b, Math.min(1.0f, wireLife * 3.8f));
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, a, curB,
                            0.015f, 0.012f, 6, (i % 2 == 0) ? c1 : c2, 0.96f * wireFade * camFade);
                }
                if (age >= 9.5f && age <= 14.5f) {
                    float glint = Mth.sin(((age - 9.5f) / 5.0f) * (float) Math.PI);
                    Vec3 hilt = from.add(0, 0.15, 0);
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat,
                            hilt.subtract(0.45 * glint, 0, 0), hilt.add(0.45 * glint, 0, 0),
                            0.024f, 0.024f, 6, 0xFFFFFF, 0.95f * glint * camFade);
                }
            }
            case "TIME_STOP_SPHERE" -> {
                float r = cue.radius();
                poseStack.pushPose();
                poseStack.translate(from.x, from.y + 0.05, from.z);
                drawVoronoiDome(poseStack, buffers, r, 24, 11, c1, 0.38f * alpha);
                drawAstralSigilQuad(poseStack, buffers, Math.min(r * 0.72f, 6.5f), c1, 0.88f * alpha, age * 0.4f);
                poseStack.popPose();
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
            case "CRYO_DOME" -> {
                // Crystalline Ice Spires & Frost Crown (distinct from sci-fi Voronoi HEX_DOME!)
                float r = Mth.clamp(cue.radius(), 1.2f, 4.5f);
                float grow = Math.min(1.0f, life * 4.5f);
                for (int i = 0; i < 6; i++) {
                    double ang = i * (Math.PI / 3.0) + 0.25;
                    Vec3 base = from.add(Math.cos(ang) * r * 0.55, 0.05, Math.sin(ang) * r * 0.55);
                    Vec3 spireTip = from.add(Math.cos(ang) * r * 0.88, (1.35 + (i % 2) * 0.55) * grow, Math.sin(ang) * r * 0.88);
                    emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, base, spireTip,
                            0.18f, 0.02f, 6, c1, 0.82f * alpha);
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, base, spireTip,
                            0.07f, 0.008f, 6, c2, 0.92f * alpha);
                }
            }
            case "OPILA_DOME" -> {
                // Magic Sanctuary Ignition: 8 vertical golden runic boundary pillars ascending into crown!
                float r = Mth.clamp(cue.radius(), 2.0f, 14.5f);
                for (int i = 0; i < 8; i++) {
                    double ang = i * (Math.PI * 0.25);
                    Vec3 p0 = from.add(Math.cos(ang) * r, 0.05, Math.sin(ang) * r);
                    Vec3 p1 = p0.add(0, 2.8 * Math.min(1.0f, life * 2.5f), 0);
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, p0, p1,
                            0.09f, 0.03f, 8, (i % 2 == 0) ? c1 : c2, 0.88f * alpha);
                }
            }
            case "CUBE999_BUBBLE" -> {
                // 999 Safe Observation Tesseract Pulse: rotating 3D hypercube wireframe + translucent phase shell!
                float r = cue.radius();
                float hs = r * 0.52f;
                double spin = age * 0.06;
                double cs = Math.cos(spin), sn = Math.sin(spin);
                double[][] corners = {
                        {-1, 0, -1}, {1, 0, -1}, {1, 1.5, -1}, {-1, 1.5, -1},
                        {-1, 0,  1}, {1, 0,  1}, {1, 1.5,  1}, {-1, 1.5,  1}
                };
                int[][] edges = {
                        {0, 1}, {1, 2}, {2, 3}, {3, 0},
                        {4, 5}, {5, 6}, {6, 7}, {7, 4},
                        {0, 4}, {1, 5}, {2, 6}, {3, 7}
                };
                Vec3[] pts = new Vec3[8];
                for (int i = 0; i < 8; i++) {
                    double lx = corners[i][0] * hs, ly = corners[i][1] * hs, lz = corners[i][2] * hs;
                    pts[i] = from.add(lx * cs - lz * sn, ly + 0.08, lx * sn + lz * cs);
                }
                for (int[] e : edges) {
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, pts[e[0]], pts[e[1]],
                            0.045f, 0.045f, 6, c2, 0.82f * alpha);
                }
            }
            case "HEX_DOME", "TIME_INVERT_SHELL" -> {
                float r = "TIME_INVERT_SHELL".equals(cue.kind()) ? cue.radius() * (0.35f + 0.65f * life) : cue.radius();
                poseStack.pushPose();
                poseStack.translate(from.x, from.y + 0.04, from.z);
                drawVoronoiDome(poseStack, buffers, r, 24, 10, c1, 0.44f * alpha);
                poseStack.popPose();
            }
            case "HOLY_CROSS" -> {
                // True 3D Orthogonal Sacred Healing Cross + Vertical Cathedral Halo Shaft!
                float r = Mth.clamp(cue.radius() * 0.65f, 1.4f, 3.6f);
                Vec3 yOff = from.add(0, 0.12, 0);
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat,
                        yOff.subtract(r, 0, 0), yOff.add(r, 0, 0), 0.14f, 0.14f, 8, c1, 0.90f * alpha);
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat,
                        yOff.subtract(0, 0, r), yOff.add(0, 0, r), 0.14f, 0.14f, 8, c1, 0.90f * alpha);
                emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat,
                        yOff, yOff.add(0, 2.6, 0), 0.28f, 0.08f, 12, c2, 0.74f * alpha);
            }
            case "BAGUA_FLASH" -> {
                // 8-Trigram Octagonal Taoist Teleport Seal!
                float r = Mth.clamp(cue.radius() * 0.72f, 1.2f, 2.4f);
                Vec3[] oct = new Vec3[8];
                for (int i = 0; i < 8; i++) {
                    double a = i * (Math.PI * 0.25) + age * 0.06;
                    oct[i] = from.add(Math.cos(a) * r, 0.08, Math.sin(a) * r);
                }
                for (int i = 0; i < 8; i++) {
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, oct[i], oct[(i + 1) % 8],
                            0.045f, 0.045f, 6, c1, 0.92f * alpha);
                    if (i % 2 == 0) {
                        emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, oct[i], oct[(i + 4) % 8],
                                0.024f, 0.024f, 6, c2, 0.72f * alpha);
                    }
                }
            }
            case "ROSE_WINDOW_ARRAY" -> {
                // 12-Spoke Gothic Stained-Glass Rose Window Cathedral Ignition!
                float r = Mth.clamp(cue.radius() * 0.35f, 2.2f, 5.8f);
                for (int i = 0; i < 12; i++) {
                    double a = i * (Math.PI / 6.0) + age * 0.02;
                    Vec3 rim = from.add(Math.cos(a) * r, 0.10, Math.sin(a) * r);
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, from.add(0, 0.10, 0), rim,
                            0.032f, 0.024f, 6, (i % 2 == 0) ? c1 : c2, 0.84f * alpha);
                }
                poseStack.pushPose();
                poseStack.translate(from.x, from.y + 0.08, from.z);
                drawAstralSigilQuad(poseStack, buffers, r * 0.85f, c1, 0.86f * alpha, age * 1.8f);
                poseStack.popPose();
            }
            case "ZEROONE_HENSHIN" -> {
                Vec3 zeaTop = from.add(0, 3.85, 0);
                float gateScale = life < 0.22f ? (life / 0.22f) : 1.0f;
                poseStack.pushPose();
                poseStack.translate(zeaTop.x, zeaTop.y, zeaTop.z);
                poseStack.scale(gateScale, 1.0f, gateScale);
                drawTokusatsuCrestQuad(poseStack, buffers, 1.85f, 0xD8FF18, 0.94f * alpha, -age * 3.2f);
                poseStack.popPose();

                poseStack.pushPose();
                poseStack.translate(from.x, from.y + 0.06, from.z);
                poseStack.scale(gateScale, 1.0f, gateScale);
                drawTokusatsuCrestQuad(poseStack, buffers, 2.15f, 0xD8FF18, 0.92f * alpha, age * 2.8f);
                poseStack.popPose();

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
            }
            case "ZEROONE_HOPPER_PAD" -> {
                // V6.4 Precision Double-Ring Faceted Origami Hexagonal Hopper Jump & Mid-Air Ricochet Pad!
                Vec3 delta = to.subtract(from);
                Vec3 normal = delta.lengthSqr() > 1e-4 ? delta.normalize() : new Vec3(0, 1, 0);
                float padR = Mth.clamp(cue.radius() * (0.68f + 0.38f * life), 0.72f, 2.25f);
                Vec3 upRef = Math.abs(normal.y) > 0.92 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
                Vec3 right = normal.cross(upRef).normalize();
                Vec3 up = right.cross(normal).normalize();

                // Outer & inner razor-thin origami hexagonal bevel rings (MODE_ZEA_HOLO_ORIGAMI)
                float outerIn = padR * 0.88f;
                float innerOut = padR * 0.62f;
                float innerIn = padR * 0.53f;
                VertexConsumer trVc = buffers.getBuffer(pureTranslucentLayer());
                for (int i = 0; i < 6; i++) {
                    double a0 = i * (Math.PI / 3.0) + age * 0.06;
                    double a1 = (i + 1) * (Math.PI / 3.0) + age * 0.06;
                    Vec3 d0 = right.scale(Math.cos(a0)).add(up.scale(Math.sin(a0)));
                    Vec3 d1 = right.scale(Math.cos(a1)).add(up.scale(Math.sin(a1)));
                    emitOrigamiQuad(trVc, mat,
                            from.add(d0.scale(outerIn)), from.add(d1.scale(outerIn)),
                            from.add(d1.scale(padR)), from.add(d0.scale(padR)),
                            (i % 2 == 0) ? c1 : c2, 0.90f * alpha);

                    double b0 = i * (Math.PI / 3.0) - age * 0.09 + 0.5236;
                    double b1 = (i + 1) * (Math.PI / 3.0) - age * 0.09 + 0.5236;
                    Vec3 e0 = right.scale(Math.cos(b0)).add(up.scale(Math.sin(b0)));
                    Vec3 e1 = right.scale(Math.cos(b1)).add(up.scale(Math.sin(b1)));
                    emitOrigamiQuad(trVc, mat,
                            from.add(e0.scale(innerIn)), from.add(e1.scale(innerIn)),
                            from.add(e1.scale(innerOut)), from.add(e0.scale(innerOut)),
                            0x16E0B8, 0.82f * alpha);
                }
                // 6 razor-thin radial corner tick accents
                VertexConsumer addVc = buffers.getBuffer(pureAdditiveLayer());
                for (int i = 0; i < 6; i++) {
                    double a = i * (Math.PI / 3.0) + age * 0.06;
                    Vec3 d = right.scale(Math.cos(a)).add(up.scale(Math.sin(a)));
                    emitFlowCylinder(addVc, mat, from.add(d.scale(padR * 0.72)), from.add(d.scale(padR * 1.08)),
                            0.018f, 0.010f, 6, (i % 3 == 0) ? 0xFF183C : 0xF8FFF0, 0.94f * alpha);
                }
                float yaw = (float) Math.toDegrees(Math.atan2(normal.x, normal.z));
                float pitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(normal.y, -0.98f, 0.98f)));
                poseStack.pushPose();
                poseStack.translate(from.x, from.y, from.z);
                poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0f + pitch));
                drawTokusatsuCrestQuad(poseStack, buffers, padR * 0.80f, 0xD8FF18, 0.84f * alpha, age * 4.2f);
                poseStack.popPose();
                emitDissolveCone(buffers.getBuffer(pureAdditiveLayer()), mat, from.subtract(normal.scale(0.16 * life)),
                        normal.scale(-1.0), padR * 0.68f, 0.42f, 20, 0x16E0B8, 0.76f * alpha);
            }
            case "ZEROONE_ZEA_SEGMENT" -> {
                // V6.4 Satellite Zea 3D Tactical Trajectory Prediction Segment + Racing Chevron Pulses & Waypoint Node!
                Vec3 delta = to.subtract(from);
                double len = delta.length();
                if (len > 0.15) {
                    Vec3 dir = delta.scale(1.0 / len);
                    Vec3 upRef = Math.abs(dir.y) > 0.92 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
                    Vec3 right = dir.cross(upRef).normalize();
                    Vec3 up = right.cross(dir).normalize();

                    VertexConsumer addVc = buffers.getBuffer(pureAdditiveLayer());
                    // Crisp dual-rail holographic trajectory laser
                    emitFlowCylinder(addVc, mat, from, to, 0.022f, 0.022f, 6, c1, 0.82f * alpha);
                    emitFlowCylinder(addVc, mat, from, to, 0.010f, 0.010f, 6, 0xF8FFF0, 0.92f * alpha);

                    // 3 animated directional chevron pulses racing from `from` -> `to`
                    for (int p = 0; p < 3; p++) {
                        float prog = Mth.frac(p / 3.0f + age * 0.11f);
                        Vec3 tip = from.lerp(to, prog);
                        Vec3 wingBack = tip.subtract(dir.scale(0.26));
                        emitFlowCylinder(addVc, mat, tip, wingBack.add(right.scale(0.18)), 0.018f, 0.008f, 6, c2, 0.94f * alpha);
                        emitFlowCylinder(addVc, mat, tip, wingBack.subtract(right.scale(0.18)), 0.018f, 0.008f, 6, c2, 0.94f * alpha);
                        emitFlowCylinder(addVc, mat, tip, wingBack.add(up.scale(0.14)), 0.014f, 0.006f, 6, 0xF8FFF0, 0.85f * alpha);
                    }

                    // Mini floating hexagonal waypoint node at `to`
                    float nodeR = 0.42f;
                    VertexConsumer trVc = buffers.getBuffer(pureTranslucentLayer());
                    for (int i = 0; i < 6; i++) {
                        double a0 = i * (Math.PI / 3.0) + age * 0.14;
                        double a1 = (i + 1) * (Math.PI / 3.0) + age * 0.14;
                        Vec3 d0 = right.scale(Math.cos(a0)).add(up.scale(Math.sin(a0)));
                        Vec3 d1 = right.scale(Math.cos(a1)).add(up.scale(Math.sin(a1)));
                        emitOrigamiQuad(trVc, mat,
                                to.add(d0.scale(nodeR * 0.80f)), to.add(d1.scale(nodeR * 0.80f)),
                                to.add(d1.scale(nodeR)), to.add(d0.scale(nodeR)),
                                c2, 0.86f * alpha);
                    }
                }
            }
            case "ZEROONE_ZEA_LOCK_RINGS" -> {
                // V6.4 3 Counter-Rotating Tilted Hexagonal Target Analysis Rings on Locked Enemy!
                float baseR = Mth.clamp(cue.radius(), 0.95f, 1.85f);
                float[] radii = {baseR, baseR * 0.78f, baseR * 0.58f};
                int[] cols = {0x16E0B8, 0xD8FF18, 0xFF183C};
                float[] tilts = {18.0f, -24.0f, 8.0f};
                float[] speeds = {3.6f, -4.8f, 6.2f};

                VertexConsumer trVc = buffers.getBuffer(pureTranslucentLayer());
                for (int ring = 0; ring < 3; ring++) {
                    float rr = radii[ring];
                    double tilt = Math.toRadians(tilts[ring]);
                    double ct = Math.cos(tilt), st = Math.sin(tilt);
                    for (int i = 0; i < 6; i++) {
                        if (ring == 2 && i % 2 == 1) continue; // Segmented inner crimson caliper ring
                        double a0 = i * (Math.PI / 3.0) + age * 0.06 * speeds[ring];
                        double a1 = (i + 1) * (Math.PI / 3.0) + age * 0.06 * speeds[ring];
                        Vec3 p0 = new Vec3(Math.cos(a0), Math.sin(a0) * st, Math.sin(a0) * ct);
                        Vec3 p1 = new Vec3(Math.cos(a1), Math.sin(a1) * st, Math.sin(a1) * ct);
                        emitOrigamiQuad(trVc, mat,
                                from.add(p0.scale(rr * 0.88f)), from.add(p1.scale(rr * 0.88f)),
                                from.add(p1.scale(rr)), from.add(p0.scale(rr)),
                                cols[ring], 0.88f * alpha);
                    }
                }
            }
            case "ZEROONE_ARMOR_BREAK_RING" -> {
                // V6.4 Act 5 Chest-Contact Spiral Drill: Hexagonal Armor-Analysis Ring Cracking & Exploding into 6 Spinning Shards!
                Vec3 delta = to.subtract(from);
                Vec3 fwd = delta.lengthSqr() > 1e-4 ? delta.normalize() : new Vec3(0, -0.6, 0.8).normalize();
                Vec3 upRef = Math.abs(fwd.y) > 0.92 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
                Vec3 right = fwd.cross(upRef).normalize();
                Vec3 up = right.cross(fwd).normalize();

                float baseR = Mth.clamp(cue.radius(), 0.75f, 1.95f);
                boolean shattered = life >= 0.24f;
                float shatterT = shattered ? ((life - 0.24f) / 0.76f) : 0.0f;
                float shardAlpha = (1.0f - shatterT * 0.78f) * camFade;

                // Pass 1: Translucent origami hexagonal shards (preserve single batch without interleaving RenderTypes!)
                VertexConsumer trVc = buffers.getBuffer(pureTranslucentLayer());
                for (int i = 0; i < 6; i++) {
                    double a0 = i * (Math.PI / 3.0) + 0.18;
                    double a1 = (i + 1) * (Math.PI / 3.0) + 0.18;
                    double aMid = (a0 + a1) * 0.5;
                    Vec3 radialMid = right.scale(Math.cos(aMid)).add(up.scale(Math.sin(aMid)));
                    Vec3 d0 = right.scale(Math.cos(a0)).add(up.scale(Math.sin(a0)));
                    Vec3 d1 = right.scale(Math.cos(a1)).add(up.scale(Math.sin(a1)));

                    double burstDist = shatterT * (1.25 + (i % 2) * 0.45);
                    double axialKick = shatterT * ((i % 2 == 0 ? -0.35 : 0.28));
                    Vec3 offset = radialMid.scale(burstDist).add(fwd.scale(axialKick));
                    float shrink = 1.0f - shatterT * 0.22f;

                    Vec3 in0 = from.add(offset).add(d0.scale(baseR * 0.72f * shrink));
                    Vec3 in1 = from.add(offset).add(d1.scale(baseR * 0.72f * shrink));
                    Vec3 out1 = from.add(offset).add(d1.scale(baseR * shrink)).add(fwd.scale(shatterT * 0.14 * ((i % 3) - 1)));
                    Vec3 out0 = from.add(offset).add(d0.scale(baseR * shrink));

                    emitOrigamiQuad(trVc, mat, in0, in1, out1, out0, (i % 2 == 0) ? c1 : c2, 0.94f * shardAlpha);
                }

                // Pass 2: Additive white-hot shard fracture rims
                VertexConsumer addVc = buffers.getBuffer(pureAdditiveLayer());
                for (int i = 0; i < 6; i++) {
                    double a0 = i * (Math.PI / 3.0) + 0.18;
                    double a1 = (i + 1) * (Math.PI / 3.0) + 0.18;
                    double aMid = (a0 + a1) * 0.5;
                    Vec3 radialMid = right.scale(Math.cos(aMid)).add(up.scale(Math.sin(aMid)));
                    Vec3 d0 = right.scale(Math.cos(a0)).add(up.scale(Math.sin(a0)));
                    Vec3 d1 = right.scale(Math.cos(a1)).add(up.scale(Math.sin(a1)));

                    double burstDist = shatterT * (1.25 + (i % 2) * 0.45);
                    double axialKick = shatterT * ((i % 2 == 0 ? -0.35 : 0.28));
                    Vec3 offset = radialMid.scale(burstDist).add(fwd.scale(axialKick));
                    float shrink = 1.0f - shatterT * 0.22f;

                    Vec3 out1 = from.add(offset).add(d1.scale(baseR * shrink)).add(fwd.scale(shatterT * 0.14 * ((i % 3) - 1)));
                    Vec3 out0 = from.add(offset).add(d0.scale(baseR * shrink));

                    emitFlowCylinder(addVc, mat, out0, out1, 0.022f, 0.016f, 6, 0xF8FFF0, 0.95f * shardAlpha);
                }
            }
            case "ZEROONE_KICK_TRAIL" -> {
                // Act 4 Live Foot-Tracked Homing Wake Segment (3-Tier Blackbody Emerald-Cyan -> Cyber-Lime -> Crimson)!
                Vec3 delta = to.subtract(from);
                if (delta.lengthSqr() > 1e-4) {
                    Vec3 dir = delta.normalize();
                    float w = Mth.clamp(cue.radius() * (1.05f - 0.55f * life), 0.14f, 0.45f);
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                            w * 0.44f, w * 0.62f, 12, 0xF8FFF0, 0.90f * alpha);
                    emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                            w * 1.42f, 0.082f, 1.4f, 12, age * 0.85f, 0xD8FF18, 0.90f * alpha);
                    emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                            w * 1.18f, 0.058f, -1.2f, 12, -age * 0.95f, 0x16E0B8, 0.84f * alpha);
                    if (((int) (from.x * 10 + from.y * 10)) % 2 == 0) {
                        emitDissolveCone(buffers.getBuffer(pureAdditiveLayer()), mat, to, dir,
                                w * 2.4f * (0.65f + 0.55f * life), 0.44f, 18, 0xFF183C, 0.76f * alpha);
                    }
                }
            }
            case "ZEROONE_HITSTOP_SPARKS" -> {
                // Act 5 Chest-Contact Drill Sparks: High-Voltage Crimson & Cyber-Lime Bio-Electric Arcs!
                Vec3 delta = to.subtract(from);
                Vec3 fwd = delta.lengthSqr() > 1e-4 ? delta.normalize() : new Vec3(0, -0.5, 1).normalize();
                float span = Mth.clamp(cue.radius(), 1.1f, 2.6f);
                for (int b = 0; b < 10; b++) {
                    double yawA = b * (Math.PI * 0.2) + age * 0.65;
                    double elev = ((b % 3) - 1) * 0.52 + 0.12;
                    Vec3 dir = new Vec3(Math.cos(yawA), elev, Math.sin(yawA)).normalize();
                    Vec3 p1 = from.add(dir.scale(span * 0.48))
                            .add(Math.sin(age * 4.2 + b * 1.7) * 0.22, Math.cos(age * 3.8 + b) * 0.18, Math.cos(age * 4.5 + b * 2.1) * 0.22);
                    Vec3 p2 = from.add(dir.scale(span * (0.85 + 0.35 * life)));
                    int boltCol = (b % 2 == 0) ? 0xFF183C : 0xD8FF18;
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, from, p1, 0.048f, 0.030f, 6, boltCol, 0.98f * camFade);
                    emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, p1, p2, 0.030f, 0.008f, 6, 0xF8FFF0, 0.95f * camFade);
                }
                emitDissolveCone(buffers.getBuffer(pureAdditiveLayer()), mat, from, fwd,
                        span * (0.52f + 0.44f * life), 0.58f, 22, 0xFF183C, 0.88f * alpha);
            }
            case "ZEROONE_IMPACT_BANNER" -> {
                // Act 6 Climax Finisher: Clean 3-Tier Blackbody Plasma Eruption (Emerald-Cyan -> Cyber-Lime -> Hot-White + Crimson Arcs)
                // + Camera-Aligned 3D World-Space Heavy Industrial "01 // RISING IMPACT" Slash Cut-In Banner!
                Vec3 groundAt = from;
                Vec3 pillarTop = groundAt.add(0, 6.2 + 1.5 * life, 0);
                float colR = Mth.clamp(cue.radius() * 0.24f, 0.42f, 0.92f) * (1.14f - 0.56f * life);
                // Tier 1: Outer Emerald-Cyan (#16E0B8) Fresnel Halo Column (zero muddy grey smoke!)
                emitFlowCylinder(buffers.getBuffer(pureTranslucentLayer()), mat, groundAt, pillarTop,
                        colR * 1.24f, colR * 0.58f, 16, 0x16E0B8, 0.46f * alpha);
                // Tier 2: Mid Cyber-Lime (#D8FF18) Plasma Body + Helical Blade Vortex
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, groundAt, pillarTop,
                        colR * 0.72f, colR * 0.32f, 16, 0xD8FF18, 0.86f * alpha);
                // Tier 3: Inner Incandescent Hot-White (#F8FFF0) Core + Crimson (#FF183C) Bio-Electric Helix
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, groundAt, pillarTop,
                        colR * 0.32f, colR * 0.12f, 14, 0xF8FFF0, 0.96f * alpha);
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, groundAt, pillarTop,
                        colR * 1.62f, 0.14f, 2.6f, 30, age * 0.55f, 0xD8FF18, 0.92f * alpha);
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, groundAt, pillarTop,
                        colR * 1.36f, 0.10f, -2.4f, 28, -age * 0.62f, 0xFF183C, 0.90f * alpha);

                // Ground Zea Finisher Crater Seal + Expanding Emerald-Lime Shockwave Ring
                poseStack.pushPose();
                poseStack.translate(groundAt.x, groundAt.y + 0.08, groundAt.z);
                drawTokusatsuCrestQuad(poseStack, buffers, Mth.clamp(cue.radius() * (0.75f + 0.45f * life), 2.0f, 4.0f),
                        0xD8FF18, 0.92f * alpha, age * 2.6f);
                drawDissolveShockRing(poseStack, buffers, pureAdditiveLayer(),
                        0.68f + 2.7f * life, 1.40f + 3.5f * life, 0.20f, 28, 0x16E0B8, 0.86f * alpha, -age * 5.0f);
                poseStack.popPose();

                // 3D World-Space Heavy Industrial "01 // RISING IMPACT" Chamfered Slash Banner
                // Oriented toward active camera in XZ with 10.5-deg diagonal Tokusatsu slash tilt so glyphs ALWAYS read left-to-right!
                Vec3 bannerCenter = groundAt.add(0, 1.66, 0);
                float bannerCamFade = nearCameraFade(cam, bannerCenter);
                float wipeX = life < 0.12f ? Mth.lerp(life / 0.12f, 0.20f, 1.05f)
                        : (life < 0.20f ? Mth.lerp((life - 0.12f) / 0.08f, 1.05f, 1.0f) : 1.0f);
                float wipeY = life < 0.09f ? Mth.lerp(life / 0.09f, 0.36f, 1.0f) : 1.0f;
                float halfW = 3.15f * wipeX;
                float halfH = 0.90f * wipeY;

                Vec3 toCam = cam.subtract(bannerCenter);
                Vec3 flatToCam = new Vec3(toCam.x, 0, toCam.z);
                Vec3 n = flatToCam.lengthSqr() > 1e-4 ? flatToCam.normalize() : new Vec3(0, 0, 1);
                Vec3 rawRight = new Vec3(n.z, 0, -n.x);
                double tiltRad = Math.toRadians(10.5);
                double ct = Math.cos(tiltRad), st = Math.sin(tiltRad);
                Vec3 bRight = rawRight.scale(ct).add(0, st, 0);
                Vec3 bUp = new Vec3(0, ct, 0).subtract(rawRight.scale(st));

                emitImpactBannerQuad(buffers.getBuffer(pureTranslucentLayer()), mat, bannerCenter,
                        bRight, bUp, halfW, halfH, 0xD8FF18, 0.97f * envFade * bannerCamFade);
                Vec3 topL = bannerCenter.subtract(bRight.scale(halfW * 0.95)).add(bUp.scale(halfH * 0.88));
                Vec3 topR = bannerCenter.add(bRight.scale(halfW * 0.95)).add(bUp.scale(halfH * 0.88));
                Vec3 botL = bannerCenter.subtract(bRight.scale(halfW * 0.95)).subtract(bUp.scale(halfH * 0.88));
                Vec3 botR = bannerCenter.add(bRight.scale(halfW * 0.95)).subtract(bUp.scale(halfH * 0.88));
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, topL, topR,
                        0.036f, 0.036f, 6, 0xD8FF18, 0.94f * envFade * bannerCamFade);
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, botL, botR,
                        0.036f, 0.036f, 6, 0xFF183C, 0.92f * envFade * bannerCamFade);
            }
            case "ZEROONE_RISING_IMPACT" -> {
                Vec3 delta = to.subtract(from);
                Vec3 dir = delta.lengthSqr() > 1e-4 ? delta.normalize() : new Vec3(0, -0.5, 1).normalize();
                emitFlowCylinder(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        0.16f * (1.1f - 0.4f * life), 0.32f * (1.1f - 0.4f * life), 16, 0xE6FF28, 0.95f * alpha);
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        0.58f, 0.15f, 3.6f, 34, age * 0.65f, 0xD8FF18, 0.94f * alpha);
                emitHelicalRibbon(buffers.getBuffer(pureAdditiveLayer()), mat, from, to,
                        0.46f, 0.10f, -3.2f, 30, -age * 0.72f, 0xFF1E42, 0.88f * alpha);

                float yaw = (float) Math.toDegrees(Math.atan2(dir.x, dir.z));
                float pitch = (float) -Math.toDegrees(Math.asin(Mth.clamp(dir.y, -0.98f, 0.98f)));
                float crestR = Mth.clamp(cue.radius() * (0.65f + 0.55f * life), 1.6f, 3.8f);
                poseStack.pushPose();
                poseStack.translate(to.x, to.y + 0.35, to.z);
                poseStack.mulPose(Axis.YP.rotationDegrees(yaw));
                poseStack.mulPose(Axis.XP.rotationDegrees(90.0f + pitch));
                drawTokusatsuCrestQuad(poseStack, buffers, crestR, 0xD8FF18, 0.96f * alpha, age * 2.5f);
                poseStack.popPose();

                emitDissolveCone(buffers.getBuffer(pureAdditiveLayer()), mat, to, dir, crestR * 1.15f, 1.35f, 26, 0xD8FF18, 0.90f * alpha);
            }
            case "SEPHIROTH_SIGIL", "RUNE_CIRCLE", "RUNE_CIRCLE_GROUND", "HOLO_PRINT_SLICE" -> {
                float r = Math.max(0.85f, cue.radius());
                poseStack.pushPose();
                poseStack.translate(from.x, from.y + 0.06, from.z);
                drawAstralSigilQuad(poseStack, buffers, r, c1, 0.90f * alpha, age * 2.4f);
                poseStack.popPose();
            }
            default -> {
                // Intentional heavy impact shockwave (`SHOCKWAVE_RING` on Powered Suit ground slam)
                float r = 0.40f + cue.radius() * (float) Math.pow(life, 0.72);
                float lift = 0.18f + 0.28f * (1.0f - life);
                poseStack.pushPose();
                poseStack.translate(from.x, from.y + 0.06, from.z);
                drawDissolveShockRing(poseStack, buffers, pureTranslucentLayer(), Math.max(0.08f, r * 0.44f), r, lift, 28, c1, 0.84f * alpha, age * 3.2f);
                poseStack.popPose();
            }
        }

        poseStack.popPose();
    }

    private static void popPose(PoseStack ps) {
        ps.popPose();
    }

    private static Vec3 bezier(Vec3 p0, Vec3 p1, Vec3 p2, float t) {
        float u = 1.0f - t;
        return p0.scale(u * u).add(p1.scale(2.0f * u * t)).add(p2.scale(t * t));
    }

    // ==================== V4 HIGH-END 3D PROCEDURAL MESH EMITTERS ====================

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
            Vec3 cam0 = n.scale(0.08f * Mth.sin((float) Math.PI * u0));
            Vec3 cam1 = n.scale(0.08f * Mth.sin((float) Math.PI * u1));

            Vec3 in0 = center.add(dir0.scale(Math.max(0.05, radius - w0)));
            Vec3 mid0 = center.add(dir0.scale(Math.max(0.08, radius - w0 * 0.28f))).add(cam0);
            Vec3 out0 = center.add(dir0.scale(radius + w0 * 0.08f));

            Vec3 in1 = center.add(dir1.scale(Math.max(0.05, radius - w1)));
            Vec3 mid1 = center.add(dir1.scale(Math.max(0.08, radius - w1 * 0.28f))).add(cam1);
            Vec3 out1 = center.add(dir1.scale(radius + w1 * 0.08f));

            vc.addVertex(mat, (float) in0.x, (float) in0.y, (float) in0.z).setUv(u0, mvIn).setColor(r, g, b, a);
            vc.addVertex(mat, (float) in1.x, (float) in1.y, (float) in1.z).setUv(u1, mvIn).setColor(r, g, b, a);
            vc.addVertex(mat, (float) mid1.x, (float) mid1.y, (float) mid1.z).setUv(u1, mvMid).setColor(r, g, b, a);
            vc.addVertex(mat, (float) mid0.x, (float) mid0.y, (float) mid0.z).setUv(u0, mvMid).setColor(r, g, b, a);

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

    public static void drawAstralSigilQuad(PoseStack poseStack, MultiBufferSource buffers,
                                           float radius, int rgb, float alpha, float spinDeg) {
        drawModeQuad(poseStack, buffers, pureAdditiveLayer(), MODE_ASTRAL_GLYPH, radius, rgb, alpha, spinDeg);
    }

    public static void drawTokusatsuCrestQuad(PoseStack poseStack, MultiBufferSource buffers,
                                              float radius, int rgb, float alpha, float spinDeg) {
        drawModeQuad(poseStack, buffers, pureTranslucentLayer(), MODE_TOKUSATSU_CREST, radius, rgb, alpha, spinDeg);
    }

    /** Emits a sharp 3D faceted holographic origami quadrilateral armor plate using MODE_ZEA_HOLO_ORIGAMI (Mode 7). */
    public static void emitOrigamiQuad(VertexConsumer vc, Matrix4f mat,
                                       Vec3 p0, Vec3 p1, Vec3 p2, Vec3 p3,
                                       int rgb, float alpha) {
        if (alpha <= 0.005f) return;
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int a = Mth.clamp(Math.round(alpha * 255.0f), 0, 255);
        float mv0 = modeV(MODE_ZEA_HOLO_ORIGAMI, 0.0f);
        float mv1 = modeV(MODE_ZEA_HOLO_ORIGAMI, 1.0f);

        vc.addVertex(mat, (float) p0.x, (float) p0.y, (float) p0.z).setUv(0.0f, mv0).setColor(r, g, b, a);
        vc.addVertex(mat, (float) p1.x, (float) p1.y, (float) p1.z).setUv(1.0f, mv0).setColor(r, g, b, a);
        vc.addVertex(mat, (float) p2.x, (float) p2.y, (float) p2.z).setUv(1.0f, mv1).setColor(r, g, b, a);
        vc.addVertex(mat, (float) p3.x, (float) p3.y, (float) p3.z).setUv(0.0f, mv1).setColor(r, g, b, a);
    }

    /** Emits a sharp 3D faceted holographic origami triangular plate using MODE_ZEA_HOLO_ORIGAMI (Mode 7). */
    public static void emitOrigamiTri(VertexConsumer vc, Matrix4f mat,
                                      Vec3 p0, Vec3 p1, Vec3 p2,
                                      int rgb, float alpha) {
        emitOrigamiQuad(vc, mat, p0, p1, p2, p2, rgb, alpha);
    }

    private static void emitImpactBannerQuad(VertexConsumer vc, Matrix4f mat, Vec3 center,
                                             Vec3 rightAxis, Vec3 upAxis, float halfW, float halfH,
                                             int rgb, float alpha) {
        if (alpha <= 0.01f || halfW <= 0.02f || halfH <= 0.02f) return;
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int a = Mth.clamp(Math.round(alpha * 255.0f), 0, 255);
        float mv0 = modeV(MODE_ZEROONE_IMPACT_BANNER, 0.0f);
        float mv1 = modeV(MODE_ZEROONE_IMPACT_BANNER, 1.0f);

        Vec3 rx = rightAxis.scale(halfW);
        Vec3 uy = upAxis.scale(halfH);
        Vec3 bl = center.subtract(rx).subtract(uy);
        Vec3 br = center.add(rx).subtract(uy);
        Vec3 tr = center.add(rx).add(uy);
        Vec3 tl = center.subtract(rx).add(uy);

        vc.addVertex(mat, (float) bl.x, (float) bl.y, (float) bl.z).setUv(0.0f, mv0).setColor(r, g, b, a);
        vc.addVertex(mat, (float) br.x, (float) br.y, (float) br.z).setUv(1.0f, mv0).setColor(r, g, b, a);
        vc.addVertex(mat, (float) tr.x, (float) tr.y, (float) tr.z).setUv(1.0f, mv1).setColor(r, g, b, a);
        vc.addVertex(mat, (float) tl.x, (float) tl.y, (float) tl.z).setUv(0.0f, mv1).setColor(r, g, b, a);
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

    private static void emitWireframeBox(VertexConsumer vc, Matrix4f mat, Vec3 c, float hs, float t,
                                         int r, int g, int b, int a) {
        float cx = (float) c.x, cy = (float) c.y, cz = (float) c.z;
        float x0 = cx - hs, x1 = cx + hs;
        float y0 = cy - hs, y1 = cy + hs;
        float z0 = cz - hs, z1 = cz + hs;
        for (float y : new float[]{y0, y1}) {
            for (float z : new float[]{z0, z1}) {
                emitBoxRect(vc, mat, x0, y - t, z - t, x1, y + t, z + t, r, g, b, a);
            }
        }
        for (float x : new float[]{x0, x1}) {
            for (float z : new float[]{z0, z1}) {
                emitBoxRect(vc, mat, x - t, y0, z - t, x + t, y1, z + t, r, g, b, a);
            }
        }
        for (float x : new float[]{x0, x1}) {
            for (float y : new float[]{y0, y1}) {
                emitBoxRect(vc, mat, x - t, y - t, z0, x + t, y + t, z1, r, g, b, a);
            }
        }
    }

    private static void emitBox(VertexConsumer vc, Matrix4f mat, Vec3 c, float hs, int r, int g, int b, int a) {
        emitBoxRect(vc, mat, (float) c.x - hs, (float) c.y - hs, (float) c.z - hs,
                (float) c.x + hs, (float) c.y + hs, (float) c.z + hs, r, g, b, a);
    }

    private static void emitBoxRect(VertexConsumer vc, Matrix4f mat,
                                    float x0, float y0, float z0, float x1, float y1, float z1,
                                    int r, int g, int b, int a) {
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
