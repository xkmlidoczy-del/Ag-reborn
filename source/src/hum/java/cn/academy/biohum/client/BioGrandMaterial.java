package cn.academy.biohum.client;

import cn.academy.biohum.PresentationConfig;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Grand VFX 5.0 unified multi-pass procedural material system (inspired by LowDragMC Photon 2 Kila Material,
 * Iron's Spells near-camera fade, Zoltraak shader warmup, and Iris Core-Shader 3D geometry fallbacks).
 *
 * Provides three coordinated passes:
 * 1. IRIS_SOLID_SCULPT: Opaque analytical normal-lit 3D geometry (always visible in glow-off & under Iris shaders).
 * 2. DARK_SHEATH: High-contrast translucent dark/saturated outer sheath so bright energy reads against white sky/concrete.
 * 3. HDR_BRIGHT_CORE: Additive overbright plasma/arcana core (skipped cleanly when glowEnabled is false).
 */
public final class BioGrandMaterial {
    public static final RenderType IRIS_SOLID_SCULPT = RenderType.create(
            "biohum_grand_solid_sculpt",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.TRIANGLES,
            131072,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader))
                    .setTransparencyState(RenderStateShard.NO_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_DEPTH_WRITE)
                    .createCompositeState(false)
    );

    public static final RenderType DARK_SHEATH = RenderType.create(
            "biohum_grand_dark_sheath",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.TRIANGLES,
            131072,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setOutputState(RenderStateShard.PARTICLES_TARGET)
                    .createCompositeState(false)
    );

    public static final RenderType HDR_BRIGHT_CORE = RenderType.create(
            "biohum_grand_hdr_core",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.TRIANGLES,
            131072,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader))
                    .setTransparencyState(RenderStateShard.LIGHTNING_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .setOutputState(RenderStateShard.PARTICLES_TARGET)
                    .createCompositeState(false)
    );

    private static final double SUN_X = 0.48, SUN_Y = 0.79, SUN_Z = 0.37;
    private static volatile boolean glowOverride = true;

    /** Pre-touch static RenderTypes at client startup so first-cast never incurs lazy state allocation stutter. */
    public static void warmup() {
        var ignoredA = IRIS_SOLID_SCULPT;
        var ignoredB = DARK_SHEATH;
        var ignoredC = HDR_BRIGHT_CORE;
        if (ignoredA == null || ignoredB == null || ignoredC == null) {
            throw new IllegalStateException("Failed to initialize BioGrandMaterial RenderTypes");
        }
    }

    public static void setGlowEnabled(boolean enabled) {
        glowOverride = enabled;
    }

    public static boolean glowEnabled() {
        return glowOverride && PresentationConfig.quality() != PresentationConfig.Quality.LOW;
    }

    /** Cel-stepped anime frame quantizer (e.g. 12fps / 15fps stepped motion from Photon 2 Kila Material). */
    public static float stepFrame(float ticks, float fps) {
        if (fps <= 0f) return ticks;
        float ticksPerStep = 20.0f / fps;
        return (float) (Math.floor(ticks / ticksPerStep) * ticksPerStep);
    }

    /** Smooth near-camera alpha fade (< 0.70m) so massive beams/slashes never blind the camera (from Iron's Spells). */
    public static float nearCameraFade(Vec3 camRelativePoint) {
        double dist = camRelativePoint.length();
        if (dist >= 0.78) return 1.0f;
        if (dist <= 0.18) return 0.04f;
        float x = (float) ((dist - 0.18) / 0.60);
        return 0.04f + 0.96f * (x * x * (3.0f - 2.0f * x));
    }

    /** Packs analytical directional sun + hemisphere sky + Fresnel rim highlight into 32-bit ARGB. */
    public static int shadeAnalytical(double nx, double ny, double nz, Vec3 camRelPos,
                                      int baseRgb, int rimRgb, double fresnelPower, float alpha) {
        double nLen = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (nLen > 1e-6) {
            nx /= nLen;
            ny /= nLen;
            nz /= nLen;
        } else {
            ny = 1.0;
        }
        double ndotl = Mth.clamp(nx * SUN_X + ny * SUN_Y + nz * SUN_Z, 0.0, 1.0);
        double sky = 0.36 + 0.24 * Mth.clamp(ny, -0.4, 1.0);
        double diffuse = Mth.clamp(sky + 0.68 * ndotl, 0.24, 1.15);

        double fresnel = 0.0;
        double vLen = camRelPos.length();
        if (vLen > 1e-4 && fresnelPower > 0.0) {
            double vx = -camRelPos.x / vLen, vy = -camRelPos.y / vLen, vz = -camRelPos.z / vLen;
            double ndotv = Math.abs(nx * vx + ny * vy + nz * vz);
            fresnel = Math.pow(Mth.clamp(1.0 - ndotv, 0.0, 1.0), fresnelPower);
        }

        int br = (baseRgb >> 16) & 0xFF, bg = (baseRgb >> 8) & 0xFF, bb = baseRgb & 0xFF;
        int rr = (rimRgb >> 16) & 0xFF, rg = (rimRgb >> 8) & 0xFF, rb = rimRgb & 0xFF;

        int r = Mth.clamp((int) (br * diffuse * (1.0 - fresnel * 0.55) + rr * fresnel * 0.85), 0, 255);
        int g = Mth.clamp((int) (bg * diffuse * (1.0 - fresnel * 0.55) + rg * fresnel * 0.85), 0, 255);
        int b = Mth.clamp((int) (bb * diffuse * (1.0 - fresnel * 0.55) + rb * fresnel * 0.85), 0, 255);
        int a = Mth.clamp((int) (alpha * nearCameraFade(camRelPos) * 255.0f), 0, 255);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int argb(int rgb, float alpha, Vec3 camRelPos) {
        int a = Mth.clamp((int) (alpha * nearCameraFade(camRelPos) * 255.0f), 0, 255);
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    /** Limits an additive surface's contribution while preserving its intended hue. */
    public static int emissiveArgb(int rgb,float alpha,Vec3 camRelPos) {
        int r=(rgb>>16)&255, g=(rgb>>8)&255, b=rgb&255;
        int peak=Math.max(r,Math.max(g,b));
        float scale=peak>238?238f/peak:1;
        float opacity=Mth.clamp(alpha,0,1);
        opacity*=1-.40f*opacity;
        int a=(int)(opacity*nearCameraFade(camRelPos)*255);
        if (a > 0) BioPostEffects.markEmissiveActivity();
        return (a<<24)|((int)(r*scale)<<16)|((int)(g*scale)<<8)|(int)(b*scale);
    }

    private BioGrandMaterial() {}
}
