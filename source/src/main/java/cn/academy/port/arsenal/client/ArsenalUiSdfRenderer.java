package cn.academy.port.arsenal.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;

/**
 * GPU Anti-Aliased Signed-Distance-Field (SDF) UI Renderer for Arsenal-999 HUD & Station/Vault GUIs.
 * Replaces jagged integer Bresenham lines/circles/scanline capsules with crisp subpixel GLSL 150 geometry.
 */
public final class ArsenalUiSdfRenderer {
    private static ShaderInstance uiSdfShader;

    private ArsenalUiSdfRenderer() {}

    public static void registerShaders(RegisterShadersEvent event) {
        uiSdfShader = null;
        try {
            event.registerShader(
                    new ShaderInstance(
                            event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath("academy", "arsenal_ui_sdf"),
                            DefaultVertexFormat.POSITION_TEX_COLOR),
                    s -> uiSdfShader = s
            );
        } catch (IOException e) {
            LogUtils.getLogger().warn("Failed to load arsenal_ui_sdf shader; fallback quads will be used", e);
        }
    }

    private static float timeSeconds() {
        return (System.currentTimeMillis() % 3_600_000L) / 1000.0f;
    }

    /** Mode 0: Anti-aliased Polar Nano-Sonar Disc with rotating sweep beam, FOV cone, and concentric SDF range rings. */
    public static void drawPolarSonar(GuiGraphics g, float cx, float cy, float radiusPx,
                                      float sweepAngleRad, float alertPulse, float fovHalfRad,
                                      int bgArgb, int accentArgb) {
        float pad = radiusPx + 2.0f;
        emitQuad(g, cx - pad, cy - pad, pad * 2.0f, pad * 2.0f, 0,
                sweepAngleRad, alertPulse, fovHalfRad, 0.0f, bgArgb, accentArgb);
    }

    /** Mode 1: Anti-aliased SDF Circle Outline or Solid Disc (pass innerRadiusPx = 0 for solid disc). */
    public static void drawRing(GuiGraphics g, float cx, float cy, float innerRadiusPx, float outerRadiusPx,
                                int fillArgb, int rimArgb) {
        float pad = outerRadiusPx + 2.0f;
        emitQuad(g, cx - pad, cy - pad, pad * 2.0f, pad * 2.0f, 1,
                innerRadiusPx, outerRadiusPx, 0.0f, (float) (Math.PI * 2.0), fillArgb, rimArgb);
    }

    /** Mode 1: Anti-aliased Radial Progress Arc (startAngleRad in radians, -PI/2 = 12 o'clock; sweepAngleRad in 0..2PI). */
    public static void drawArc(GuiGraphics g, float cx, float cy, float innerRadiusPx, float outerRadiusPx,
                               float startAngleRad, float sweepAngleRad, int fillArgb, int rimArgb) {
        if (sweepAngleRad <= 0.002f) return;
        float pad = outerRadiusPx + 2.0f;
        emitQuad(g, cx - pad, cy - pad, pad * 2.0f, pad * 2.0f, 1,
                innerRadiusPx, outerRadiusPx, startAngleRad, sweepAngleRad, fillArgb, rimArgb);
    }

    /** Mode 2: Skewed / Chamfered Holographic Tactical Card (skewPx = 0 for symmetric chamfer panel, < 0 for italic slant). */
    public static void drawHoloCard(GuiGraphics g, float x, float y, float w, float h,
                                    float chamferPx, float skewPx, float borderPx,
                                    int fillArgb, int borderArgb) {
        float pad = Math.abs(skewPx) + 1.5f;
        emitQuad(g, x - pad, y - 1.0f, w + pad * 2.0f, h + 2.0f, 2,
                chamferPx, skewPx, borderPx, -1.0f, fillArgb, borderArgb);
    }

    /** Mode 2: Skewed / Chamfered Segmented Holographic Gauge Bar (progress in 0..1). */
    public static void drawHoloGauge(GuiGraphics g, float x, float y, float w, float h,
                                     float chamferPx, float skewPx, float borderPx, float progress,
                                     int barStartArgb, int barEndAccentArgb) {
        float clamped = Math.clamp(progress, 0.0f, 1.0f);
        float pad = Math.abs(skewPx) + 1.5f;
        emitQuad(g, x - pad, y - 1.0f, w + pad * 2.0f, h + 2.0f, 2,
                chamferPx, skewPx, borderPx, clamped, barStartArgb, barEndAccentArgb);
    }

    /** Mode 3: 3D Specular Acrylic Gacha Capsule Sphere with tilted seam and glossy highlight. */
    public static void drawGachaCapsule3d(GuiGraphics g, float cx, float cy, float radiusPx, int topRgb) {
        float pad = radiusPx + 1.5f;
        int topArgb = 0xFF000000 | (topRgb & 0xFFFFFF);
        emitQuad(g, cx - pad, cy - pad, pad * 2.0f, pad * 2.0f, 3,
                0.0f, 0.0f, 0.0f, 0.0f, topArgb, 0xFFF2F4FA);
    }

    /** Mode 4: 3D World-to-Screen Reticle Target Lock Brackets + Optional Pulsing Threat Diamond. */
    public static void drawTargetReticle(GuiGraphics g, float cx, float cy, float halfW, float halfH,
                                         float cornerLenPx, float strokePx, float pulse, boolean windupAlert,
                                         int primaryArgb, int accentArgb) {
        float w = (halfW + 3.0f) * 2.0f;
        float h = (halfH + 3.0f) * 2.0f;
        emitQuad(g, cx - w * 0.5f, cy - h * 0.5f, w, h, 4,
                cornerLenPx, strokePx, pulse, windupAlert ? 1.0f : 0.0f, primaryArgb, accentArgb);
    }

    /** Mode 5: Gate of Babylon Imperial Golden Ripple Mandala Backdrop. */
    public static void drawBabylonMandala(GuiGraphics g, float cx, float cy, float widthPx, float heightPx,
                                          int goldArgb, int highlightArgb) {
        emitQuad(g, cx - widthPx * 0.5f, cy - heightPx * 0.5f, widthPx, heightPx, 5,
                0.0f, 0.0f, 0.0f, 0.0f, goldArgb, highlightArgb);
    }

    /** Mode 6: Smooth Anti-Aliased Constellation / Energy Conduit Beam with optional traveling pulse (pulseFrac < 0 to disable). */
    public static void drawSmoothBeam(GuiGraphics g, float x0, float y0, float x1, float y1,
                                      float halfWidthPx, float pulseFrac, int beamArgb, int coreAccentArgb) {
        float dx = x1 - x0;
        float dy = y1 - y0;
        float len = (float) Math.hypot(dx, dy);
        if (len < 0.5f) return;

        ShaderInstance shader = uiSdfShader;
        if (shader == null) {
            g.fill(Math.round(Math.min(x0, x1)), Math.round(Math.min(y0, y1)),
                    Math.round(Math.max(x0, x1)) + 1, Math.round(Math.max(y0, y1)) + 1, beamArgb);
            return;
        }

        float nx = -dy / len * halfWidthPx;
        float ny = dx / len * halfWidthPx;

        g.flush();
        prepareState(shader, len, halfWidthPx * 2.0f, 6, pulseFrac, 0.0f, 0.0f, 0.0f, coreAccentArgb);

        float a = ((beamArgb >>> 24) & 0xFF) / 255.0f;
        float r = ((beamArgb >>> 16) & 0xFF) / 255.0f;
        float gr = ((beamArgb >>> 8) & 0xFF) / 255.0f;
        float b = (beamArgb & 0xFF) / 255.0f;

        Matrix4f pose = g.pose().last().pose();
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        buf.addVertex(pose, x0 - nx, y0 - ny, 0.0f).setUv(0.0f, 0.0f).setColor(r, gr, b, a);
        buf.addVertex(pose, x0 + nx, y0 + ny, 0.0f).setUv(0.0f, 1.0f).setColor(r, gr, b, a);
        buf.addVertex(pose, x1 + nx, y1 + ny, 0.0f).setUv(1.0f, 1.0f).setColor(r, gr, b, a);
        buf.addVertex(pose, x1 - nx, y1 - ny, 0.0f).setUv(1.0f, 0.0f).setColor(r, gr, b, a);
        BufferUploader.drawWithShader(buf.buildOrThrow());
        restoreState();
    }

    private static void emitQuad(GuiGraphics g, float x, float y, float w, float h, int mode,
                                 float p0, float p1, float p2, float p3, int primaryArgb, int accentArgb) {
        if (w <= 0.1f || h <= 0.1f) return;
        ShaderInstance shader = uiSdfShader;
        if (shader == null) {
            g.fill(Math.round(x), Math.round(y), Math.round(x + w), Math.round(y + h), primaryArgb);
            return;
        }

        g.flush();
        prepareState(shader, w, h, mode, p0, p1, p2, p3, accentArgb);

        float a = ((primaryArgb >>> 24) & 0xFF) / 255.0f;
        float r = ((primaryArgb >>> 16) & 0xFF) / 255.0f;
        float gr = ((primaryArgb >>> 8) & 0xFF) / 255.0f;
        float b = (primaryArgb & 0xFF) / 255.0f;

        Matrix4f pose = g.pose().last().pose();
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        buf.addVertex(pose, x, y, 0.0f).setUv(0.0f, 0.0f).setColor(r, gr, b, a);
        buf.addVertex(pose, x, y + h, 0.0f).setUv(0.0f, 1.0f).setColor(r, gr, b, a);
        buf.addVertex(pose, x + w, y + h, 0.0f).setUv(1.0f, 1.0f).setColor(r, gr, b, a);
        buf.addVertex(pose, x + w, y, 0.0f).setUv(1.0f, 0.0f).setColor(r, gr, b, a);
        BufferUploader.drawWithShader(buf.buildOrThrow());
        restoreState();
    }

    private static void prepareState(ShaderInstance shader, float w, float h, int mode,
                                     float p0, float p1, float p2, float p3, int accentArgb) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        var uSize = shader.getUniform("UiSize");
        if (uSize != null) uSize.set(w, h, (float) mode, timeSeconds());
        var uParams = shader.getUniform("UiParams");
        if (uParams != null) uParams.set(p0, p1, p2, p3);
        var uAccent = shader.getUniform("UiAccent");
        if (uAccent != null) {
            uAccent.set(
                    ((accentArgb >>> 16) & 0xFF) / 255.0f,
                    ((accentArgb >>> 8) & 0xFF) / 255.0f,
                    (accentArgb & 0xFF) / 255.0f,
                    ((accentArgb >>> 24) & 0xFF) / 255.0f
            );
        }
        RenderSystem.setShader(() -> shader);
    }

    private static void restoreState() {
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.enableDepthTest();
    }
}
