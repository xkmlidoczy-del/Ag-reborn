package cn.academy.biohum.client;

import cn.academy.biohum.PresentationConfig;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import java.nio.ByteBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL30;

/**
 * V6.5 offscreen FBO pipeline for Apple M6 GL 4.1 Metal & MC 1.21.1:
 * 1. Captures pre-VFX scene color & depth snapshots for true screen-space refraction (`gravitational_refraction`)
 *    and soft depth-feathered particles (`bio_soft_particle`).
 * 2. Runs a 4-level Dual-Kawase Bloom pyramid (`1/2 -> 1/4 -> 1/8 -> 1/16` with 8-tap tent upsampling and
 *    true-color VFX masking) plus daylight cinematic dimming/vignette grading for T4-T7 casts.
 */
public final class BioPostEffects {
    private static TextureTarget sceneSnap;
    private static TextureTarget afterSnap;
    private static TextureTarget mip1;
    private static TextureTarget mip2;
    private static TextureTarget mip3;
    private static TextureTarget mip4;
    private static int sceneDepthTex = -1;
    private static boolean sceneCapturedThisFrame;
    private static boolean emissiveActiveThisFrame;

    private record SavedState(int readFbo, int drawFbo, int[] viewport, boolean blend, boolean depth, boolean cull,
                              boolean depthMask, int depthFunc, int srcRgb, int dstRgb, int srcAlpha, int dstAlpha,
                              int activeTex, int tex0, int tex1, ShaderInstance shader) {
        static SavedState capture() {
            int[] vp = new int[4];
            GL11.glGetIntegerv(GL11.GL_VIEWPORT, vp);
            int active = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
            int t0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            RenderSystem.activeTexture(GL13.GL_TEXTURE1);
            int t1 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            RenderSystem.activeTexture(active);
            return new SavedState(
                    GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING),
                    GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING),
                    vp,
                    GL11.glIsEnabled(GL11.GL_BLEND),
                    GL11.glIsEnabled(GL11.GL_DEPTH_TEST),
                    GL11.glIsEnabled(GL11.GL_CULL_FACE),
                    GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK),
                    GL11.glGetInteger(GL11.GL_DEPTH_FUNC),
                    GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB),
                    GL11.glGetInteger(GL14.GL_BLEND_DST_RGB),
                    GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA),
                    GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA),
                    active, t0, t1,
                    RenderSystem.getShader()
            );
        }

        void restore() {
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, readFbo);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, drawFbo);
            RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
            if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
            RenderSystem.depthMask(depthMask);
            RenderSystem.depthFunc(depthFunc);
            GlStateManager._blendFuncSeparate(srcRgb, dstRgb, srcAlpha, dstAlpha);
            RenderSystem.activeTexture(GL13.GL_TEXTURE1);
            GlStateManager._bindTexture(tex1);
            RenderSystem.activeTexture(GL13.GL_TEXTURE0);
            GlStateManager._bindTexture(tex0);
            RenderSystem.activeTexture(activeTex);
            RenderSystem.setShader(() -> shader);
        }
    }

    public static void markEmissiveActivity() {
        emissiveActiveThisFrame = true;
    }

    public static void captureScene(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        sceneCapturedThisFrame = false;
        emissiveActiveThisFrame = false;
        var refract = BioCosmicShaders.refractionShader();
        var soft = BioCosmicShaders.softParticleShader();
        var quality = PresentationConfig.quality();
        boolean iris = BioCosmicShaders.isIrisShaderPackActive();

        if (quality == PresentationConfig.Quality.LOW || iris) {
            setUniform(refract, "UseSceneSnap", 0f);
            setUniform(soft, "UseSceneDepth", 0f);
            return;
        }

        var mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        if (mc.level == null || main == null || main.width < 8 || main.height < 8) return;

        var saved = SavedState.capture();
        try {
            ensureSceneTargets(main.width, main.height);
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, sceneSnap.frameBufferId);
            GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height,
                    0, 0, main.width, main.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);

            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            RenderSystem.activeTexture(GL13.GL_TEXTURE1);
            GlStateManager._bindTexture(sceneDepthTex);
            GL11.glCopyTexSubImage2D(GL11.GL_TEXTURE_2D, 0, 0, 0, 0, 0, main.width, main.height);
            sceneCapturedThisFrame = true;

            if (refract != null && PresentationConfig.screenRefraction()) {
                refract.setSampler("SceneColor", sceneSnap.getColorTextureId());
                setUniform2(refract, "ScreenSize", main.width, main.height);
                setUniform(refract, "UseSceneSnap", 1.0f);
            } else {
                setUniform(refract, "UseSceneSnap", 0.0f);
            }
            if (soft != null) {
                soft.setSampler("SceneDepth", sceneDepthTex);
                setUniform2(soft, "ScreenSize", main.width, main.height);
                setUniform(soft, "UseSceneDepth", 1.0f);
                setUniform(soft, "Softness", 0.72f);
            }
        } catch (RuntimeException ex) {
            sceneCapturedThisFrame = false;
            setUniform(refract, "UseSceneSnap", 0.0f);
            setUniform(soft, "UseSceneDepth", 0.0f);
            LogUtils.getLogger().warn("BioPostEffects scene snapshot skipped on transient resize/GL state", ex);
        } finally {
            saved.restore();
        }
    }

    public static void renderKawaseBloom(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        boolean emissive = emissiveActiveThisFrame && PresentationConfig.postBloom();
        emissiveActiveThisFrame = false;
        boolean skyDimActive = PresentationConfig.skyAtmosphereFx()
                && BioCinemaDirector.cinemaDim() > 0.01f
                && (OthinusSky.current().phase() == null || OthinusSky.current().phase().isEmpty());
        if (!sceneCapturedThisFrame || (!emissive && !skyDimActive)) return;
        if (PresentationConfig.quality() == PresentationConfig.Quality.LOW || BioCosmicShaders.isIrisShaderPackActive()) {
            return;
        }
        var blur = BioCosmicShaders.kawaseBlurShader();
        var comp = BioCosmicShaders.bloomCompositeShader();
        var cinema = BioCosmicShaders.cinemaGradeShader();
        if (blur == null || comp == null) return;

        var mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        if (main == null || main.width < 16 || main.height < 16 || sceneSnap == null) return;

        var saved = SavedState.capture();
        try {
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();

            if (emissive) {
                ensureBloomTargets(main.width, main.height);
                GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
                GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, afterSnap.frameBufferId);
                GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height,
                        0, 0, main.width, main.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);

                RenderSystem.disableBlend();

                // Pass 0: True-color VFX emissive mask extraction into mip1 (1/2)
                mip1.bindWrite(true);
                blur.setSampler("SourceTex", afterSnap.getColorTextureId());
                blur.setSampler("PreSceneTex", sceneSnap.getColorTextureId());
                setUniform2(blur, "Texel", 1f / mip1.width, 1f / mip1.height);
                setUniform(blur, "Mode", 0f);
                setUniform(blur, "Threshold", 0.24f);
                drawFullscreen(blur);

                // Downsample chain: mip1 -> mip2 (1/4) -> mip3 (1/8) [-> mip4 (1/16) in SHOWCASE]
                boolean fullPyramid = PresentationConfig.quality() == PresentationConfig.Quality.SHOWCASE;
                downsample(blur, mip1, mip2, 1.0f);
                downsample(blur, mip2, mip3, 1.0f);
                if (fullPyramid) {
                    downsample(blur, mip3, mip4, 1.0f);
                }

                // Upsample additive pyramid accumulation: mip4 -> mip3 -> mip2 -> mip1
                RenderSystem.enableBlend();
                GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
                if (fullPyramid) {
                    upsampleAdd(comp, mip4, mip3, 0.95f, 0.72f);
                }
                upsampleAdd(comp, mip3, mip2, 0.95f, 0.72f);
                upsampleAdd(comp, mip2, mip1, 0.95f, 0.72f);
            }

            // Pass 4: Daylight cinematic dimming & atmospheric vignette (multiplicative) before bloom
            if (skyDimActive && cinema != null) {
                GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, saved.drawFbo);
                RenderSystem.viewport(saved.viewport[0], saved.viewport[1], saved.viewport[2], saved.viewport[3]);
                RenderSystem.enableBlend();
                GlStateManager._blendFuncSeparate(GL11.GL_DST_COLOR, GL11.GL_ZERO, GL11.GL_ZERO, GL11.GL_ONE);
                cinema.setSampler("SourceTex", sceneSnap.getColorTextureId());
                setUniform(cinema, "Mode", 4f);
                setUniform(cinema, "CinemaDim", BioCinemaDirector.cinemaDim());
                setUniform3(cinema, "CinemaTint",
                        BioCinemaDirector.cinemaTintR(),
                        BioCinemaDirector.cinemaTintG(),
                        BioCinemaDirector.cinemaTintB());
                drawFullscreen(cinema);
            }

            // Pass 3: Final 8-tap soft-knee Bloom composite onto target framebuffer
            if (emissive) {
                GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, saved.drawFbo);
                RenderSystem.viewport(saved.viewport[0], saved.viewport[1], saved.viewport[2], saved.viewport[3]);
                RenderSystem.enableBlend();
                GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
                comp.setSampler("SourceTex", mip1.getColorTextureId());
                setUniform2(comp, "Texel", 1f / mip1.width, 1f / mip1.height);
                setUniform(comp, "Mode", 3f);
                setUniform(comp, "BlurOffset", 1.0f);
                setUniform(comp, "BloomIntensity",
                        PresentationConfig.quality() == PresentationConfig.Quality.SHOWCASE ? 0.78f : 0.58f);
                drawFullscreen(comp);
            }
        } catch (RuntimeException ex) {
            LogUtils.getLogger().warn("BioPostEffects Dual-Kawase bloom skipped on transient GL state", ex);
        } finally {
            saved.restore();
        }
    }

    private static void downsample(ShaderInstance blur, TextureTarget src, TextureTarget dst, float offset) {
        dst.bindWrite(true);
        blur.setSampler("SourceTex", src.getColorTextureId());
        setUniform2(blur, "Texel", 1f / src.width, 1f / src.height);
        setUniform(blur, "Mode", 1f);
        setUniform(blur, "BlurOffset", offset);
        drawFullscreen(blur);
    }

    private static void upsampleAdd(ShaderInstance comp, TextureTarget src, TextureTarget dst, float offset, float weight) {
        dst.bindWrite(true);
        comp.setSampler("SourceTex", src.getColorTextureId());
        setUniform2(comp, "Texel", 1f / src.width, 1f / src.height);
        setUniform(comp, "Mode", 2f);
        setUniform(comp, "BlurOffset", offset);
        setUniform(comp, "BloomIntensity", weight);
        drawFullscreen(comp);
    }

    public static void destroyBuffers() {
        sceneCapturedThisFrame = false;
        emissiveActiveThisFrame = false;
        if (sceneSnap != null) { sceneSnap.destroyBuffers(); sceneSnap = null; }
        if (afterSnap != null) { afterSnap.destroyBuffers(); afterSnap = null; }
        if (mip1 != null) { mip1.destroyBuffers(); mip1 = null; }
        if (mip2 != null) { mip2.destroyBuffers(); mip2 = null; }
        if (mip3 != null) { mip3.destroyBuffers(); mip3 = null; }
        if (mip4 != null) { mip4.destroyBuffers(); mip4 = null; }
        if (sceneDepthTex >= 0) {
            GlStateManager._deleteTexture(sceneDepthTex);
            sceneDepthTex = -1;
        }
    }

    private static void ensureSceneTargets(int w, int h) {
        if (sceneSnap == null || sceneSnap.width != w || sceneSnap.height != h) {
            if (sceneSnap != null) sceneSnap.destroyBuffers();
            sceneSnap = new TextureTarget(w, h, false, Minecraft.ON_OSX);
            sceneSnap.setFilterMode(GL11.GL_LINEAR);
            if (sceneDepthTex >= 0) GlStateManager._deleteTexture(sceneDepthTex);
            sceneDepthTex = GlStateManager._genTexture();
            GlStateManager._bindTexture(sceneDepthTex);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_DEPTH_COMPONENT32F, w, h, 0,
                    GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, (ByteBuffer) null);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        }
    }

    private static void ensureBloomTargets(int fullW, int fullH) {
        afterSnap = ensureTarget(afterSnap, fullW, fullH);
        mip1 = ensureTarget(mip1, Math.max(8, fullW / 2), Math.max(8, fullH / 2));
        mip2 = ensureTarget(mip2, Math.max(4, fullW / 4), Math.max(4, fullH / 4));
        mip3 = ensureTarget(mip3, Math.max(4, fullW / 8), Math.max(4, fullH / 8));
        mip4 = ensureTarget(mip4, Math.max(4, fullW / 16), Math.max(4, fullH / 16));
    }

    private static TextureTarget ensureTarget(TextureTarget target, int w, int h) {
        if (target == null || target.width != w || target.height != h) {
            if (target != null) target.destroyBuffers();
            target = new TextureTarget(w, h, false, Minecraft.ON_OSX);
            target.setFilterMode(GL11.GL_LINEAR);
        }
        return target;
    }

    private static void drawFullscreen(ShaderInstance shader) {
        RenderSystem.setShader(() -> shader);
        var b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        b.addVertex(-1, -1, 0).setUv(0, 0).setColor(255, 255, 255, 255);
        b.addVertex(1, -1, 0).setUv(1, 0).setColor(255, 255, 255, 255);
        b.addVertex(1, 1, 0).setUv(1, 1).setColor(255, 255, 255, 255);
        b.addVertex(-1, 1, 0).setUv(0, 1).setColor(255, 255, 255, 255);
        BufferUploader.drawWithShader(b.buildOrThrow());
    }

    private static void setUniform(ShaderInstance shader, String name, float val) {
        if (shader == null) return;
        var u = shader.getUniform(name);
        if (u != null) u.set(val);
    }

    private static void setUniform2(ShaderInstance shader, String name, float a, float b) {
        if (shader == null) return;
        var u = shader.getUniform(name);
        if (u != null) u.set(a, b);
    }

    private static void setUniform3(ShaderInstance shader, String name, float a, float b, float c) {
        if (shader == null) return;
        var u = shader.getUniform(name);
        if (u != null) u.set(a, b, c);
    }

    private BioPostEffects() {}
}
