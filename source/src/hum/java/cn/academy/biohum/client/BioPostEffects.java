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
 * V6 offscreen FBO pipeline for Apple M6 GL 4.1 Metal & MC 1.21.1:
 * 1. Captures pre-VFX scene color & depth snapshots for true screen-space refraction (`gravitational_refraction`)
 *    and soft depth-feathered particles (`bio_soft_particle`).
 * 2. Runs a 4-pass half/quarter-res Kawase Bloom over VFX emissive deltas (`after - before`) so bright energy cores
 *    bloom without washing out bright daylight skies, cleanly skipping when Iris or LOW quality is active.
 */
public final class BioPostEffects {
    private static TextureTarget sceneSnap;
    private static TextureTarget afterSnap;
    private static TextureTarget bloomA;
    private static TextureTarget bloomB;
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
        if (!sceneCapturedThisFrame || !emissiveActiveThisFrame) return;
        emissiveActiveThisFrame = false;
        if (!PresentationConfig.postBloom() || PresentationConfig.quality() == PresentationConfig.Quality.LOW
                || BioCosmicShaders.isIrisShaderPackActive()) {
            return;
        }
        var blur = BioCosmicShaders.kawaseBlurShader();
        var comp = BioCosmicShaders.bloomCompositeShader();
        if (blur == null || comp == null) return;

        var mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        if (main == null || main.width < 16 || main.height < 16 || sceneSnap == null) return;

        var saved = SavedState.capture();
        try {
            int halfW = Math.max(8, main.width / 2);
            int halfH = Math.max(8, main.height / 2);
            ensureBloomTargets(main.width, main.height, halfW, halfH);

            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, afterSnap.frameBufferId);
            GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height,
                    0, 0, main.width, main.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);

            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.disableBlend();

            // Pass 0: Extract VFX emissive delta (afterSnap - sceneSnap) into bloomA
            bloomA.bindWrite(true);
            blur.setSampler("SourceTex", afterSnap.getColorTextureId());
            blur.setSampler("PreSceneTex", sceneSnap.getColorTextureId());
            setUniform2(blur, "Texel", 1f / halfW, 1f / halfH);
            setUniform(blur, "Mode", 0f);
            setUniform(blur, "Threshold", 0.14f);
            drawFullscreen(blur);

            // Passes 1..N: Symmetric Kawase blur ping-pong
            int passes = PresentationConfig.quality() == PresentationConfig.Quality.SHOWCASE ? 4 : 2;
            TextureTarget src = bloomA;
            TextureTarget dst = bloomB;
            for (int i = 0; i < passes; i++) {
                dst.bindWrite(true);
                blur.setSampler("SourceTex", src.getColorTextureId());
                setUniform2(blur, "Texel", 1f / halfW, 1f / halfH);
                setUniform(blur, "Mode", 1f);
                setUniform(blur, "BlurOffset", 0.75f + i * 1.15f);
                drawFullscreen(blur);
                var tmp = src;
                src = dst;
                dst = tmp;
            }

            // Final pass: Additive composite back onto target framebuffer with explicit blend state
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, saved.drawFbo);
            RenderSystem.viewport(saved.viewport[0], saved.viewport[1], saved.viewport[2], saved.viewport[3]);
            RenderSystem.enableBlend();
            GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE, GL11.GL_ZERO, GL11.GL_ONE);
            comp.setSampler("SourceTex", src.getColorTextureId());
            setUniform2(comp, "Texel", 1f / halfW, 1f / halfH);
            setUniform(comp, "Mode", 2f);
            setUniform(comp, "BlurOffset", 1.1f);
            setUniform(comp, "BloomIntensity", PresentationConfig.quality() == PresentationConfig.Quality.SHOWCASE ? 0.58f : 0.42f);
            drawFullscreen(comp);
        } catch (RuntimeException ex) {
            LogUtils.getLogger().warn("BioPostEffects Kawase bloom skipped on transient GL state", ex);
        } finally {
            saved.restore();
        }
    }

    public static void destroyBuffers() {
        sceneCapturedThisFrame = false;
        emissiveActiveThisFrame = false;
        if (sceneSnap != null) { sceneSnap.destroyBuffers(); sceneSnap = null; }
        if (afterSnap != null) { afterSnap.destroyBuffers(); afterSnap = null; }
        if (bloomA != null) { bloomA.destroyBuffers(); bloomA = null; }
        if (bloomB != null) { bloomB.destroyBuffers(); bloomB = null; }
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

    private static void ensureBloomTargets(int fullW, int fullH, int halfW, int halfH) {
        if (afterSnap == null || afterSnap.width != fullW || afterSnap.height != fullH) {
            if (afterSnap != null) afterSnap.destroyBuffers();
            afterSnap = new TextureTarget(fullW, fullH, false, Minecraft.ON_OSX);
            afterSnap.setFilterMode(GL11.GL_LINEAR);
        }
        if (bloomA == null || bloomA.width != halfW || bloomA.height != halfH) {
            if (bloomA != null) bloomA.destroyBuffers();
            bloomA = new TextureTarget(halfW, halfH, false, Minecraft.ON_OSX);
            bloomA.setFilterMode(GL11.GL_LINEAR);
        }
        if (bloomB == null || bloomB.width != halfW || bloomB.height != halfH) {
            if (bloomB != null) bloomB.destroyBuffers();
            bloomB = new TextureTarget(halfW, halfH, false, Minecraft.ON_OSX);
            bloomB.setFilterMode(GL11.GL_LINEAR);
        }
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

    private BioPostEffects() {}
}
