package dev.lenovo.godzilla.client;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.logging.LogUtils;
import dev.lenovo.godzilla.GodzillaMod;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;

/**
 * v9.5 True 16-bit Floating-Point (GL_RGBA16F) 5-Mip Dual-Kawase HDR Bloom,
 * 3D Screen-Space Air-Refraction & Chromatic Dispersion, and AgX Highlight-Desaturation Post-Processor.
 */
@EventBusSubscriber(modid = GodzillaMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class KaijuPostProcessor {
    private static final Logger LOGGER = LogUtils.getLogger();

    @FunctionalInterface
    public interface GlowTask {
        /** Render true HDR (>1.0) glowing geometry into GL_RGBA16F glowFbo. */
        void draw(int sceneDepthTexId);
    }

    @FunctionalInterface
    public interface DistortTask {
        /** Render signed 2D screen-space air-refraction normal offsets into GL_RGBA16F distortFbo. */
        void draw(int sceneDepthTexId);
    }

    private static final List<GlowTask> glowTasks = new ArrayList<>();
    private static final List<DistortTask> distortTasks = new ArrayList<>();
    private static TextureTarget glowFbo;
    private static TextureTarget distortFbo;
    private static TextureTarget sceneCopyFbo;
    private static final TextureTarget[] kawaseTargets = new TextureTarget[5];
    private static int quadVao = -1;
    private static int quadVbo = -1;
    private static boolean disabledOnError;
    private static Boolean softwareGl;

    public static boolean isSoftwareGl() {
        if (softwareGl == null) {
            String r = GL11.glGetString(GL11.GL_RENDERER);
            softwareGl = (r != null && r.toLowerCase().contains("software"));
        }
        return softwareGl;
    }

    // Screen-space radial shockwave state
    private static float shockU = 0.5F;
    private static float shockV = 0.5F;
    private static float shockRadius = 0.0F;
    private static float shockStrength = 0.0F;
    private static float vigR, vigG, vigB, vigAlpha;

    public static void queueGlowTask(GlowTask task) {
        if (!disabledOnError && task != null) {
            glowTasks.add(task);
        }
    }

    public static void queueDistortTask(DistortTask task) {
        if (!disabledOnError && task != null) {
            distortTasks.add(task);
        }
    }

    public static int sceneDepthCopyId() {
        return glowFbo != null ? glowFbo.getDepthTextureId() : -1;
    }

    public static void setShockwaveState(float u, float v, float radius, float strength) {
        shockU = u;
        shockV = v;
        shockRadius = radius;
        shockStrength = strength;
    }

    public static void setVignette(float r, float g, float b, float a) {
        vigR = r; vigG = g; vigB = b; vigAlpha = a;
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (disabledOnError) {
            glowTasks.clear();
            distortTasks.clear();
            return;
        }
        try {
            RenderLevelStageEvent.Stage stage = event.getStage();
            if (stage == RenderLevelStageEvent.Stage.AFTER_SKY) {
                if (!isSoftwareGl()) {
                    KaijuAtmosphereRenderer.renderSkyDome(event.getPoseStack(), event.getProjectionMatrix(), event.getPartialTick().getGameTimeDeltaPartialTick(false));
                }
                return;
            }
            if (stage == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
                KaijuDecalManager.renderAndTick(event.getPoseStack(), event.getPartialTick().getGameTimeDeltaPartialTick(false));
                if (isSoftwareGl()) {
                    // Direct single-pass additive glow onto main RGBA8 FBO (pass -1 to avoid depth-texture feedback loop!)
                    if (!glowTasks.isEmpty()) {
                        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
                        main.bindWrite(true);
                        RenderSystem.enableDepthTest();
                        RenderSystem.depthMask(false);
                        RenderSystem.disableCull();
                        RenderSystem.enableBlend();
                        RenderSystem.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
                        for (GlowTask task : glowTasks) {
                            task.draw(-1);
                        }
                        restoreMainTargetState();
                    }
                    glowTasks.clear();
                    distortTasks.clear();
                    return;
                }
                if (!glowTasks.isEmpty()) {
                    renderGlowPass();
                }
                if (!distortTasks.isEmpty()) {
                    renderDistortPass();
                }
                return;
            }
            if (stage == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
                if (isSoftwareGl()) {
                    glowTasks.clear();
                    distortTasks.clear();
                    return;
                }
                boolean hasBloom = !glowTasks.isEmpty();
                boolean hasDistort = !distortTasks.isEmpty();
                boolean hasScreenFx = hasDistort || shockStrength > 0.002F || vigAlpha > 0.002F;
                if (hasBloom || hasScreenFx) {
                    applyCompositePass(hasBloom, hasDistort);
                }
                glowTasks.clear();
                distortTasks.clear();
            }
        } catch (RuntimeException ex) {
            LOGGER.error("KAIJU_POST_PROCESSOR_FAILED - disabling HDR bloom safely", ex);
            disabledOnError = true;
            glowTasks.clear();
            distortTasks.clear();
            restoreMainTargetState();
        }
    }

    private static void promoteColorToRgba16f(TextureTarget target) {
        // Upgrades Mojang's 8-bit LDR GL_RGBA8 color attachment to true 16-bit half-float HDR/signed-offset storage!
        RenderSystem.bindTexture(target.getColorTextureId());
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F,
                target.width, target.height, 0, GL11.GL_RGBA, GL30.GL_HALF_FLOAT, 0L);
    }

    private static void ensureTargets(int w, int h) {
        if (glowFbo == null || glowFbo.width != w || glowFbo.height != h) {
            destroyTargets();
            glowFbo = new TextureTarget(w, h, true, Minecraft.ON_OSX);
            glowFbo.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
            glowFbo.setFilterMode(GL11.GL_LINEAR);
            promoteColorToRgba16f(glowFbo);

            distortFbo = new TextureTarget(w, h, true, Minecraft.ON_OSX);
            distortFbo.setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
            distortFbo.setFilterMode(GL11.GL_LINEAR);
            promoteColorToRgba16f(distortFbo);

            sceneCopyFbo = new TextureTarget(w, h, false, Minecraft.ON_OSX);
            sceneCopyFbo.setClearColor(0.0F, 0.0F, 0.0F, 1.0F);
            sceneCopyFbo.setFilterMode(GL11.GL_LINEAR);

            int kw = Math.max(1, w);
            int kh = Math.max(1, h);
            for (int i = 0; i < kawaseTargets.length; i++) {
                kw = Math.max(2, kw / 2);
                kh = Math.max(2, kh / 2);
                kawaseTargets[i] = new TextureTarget(kw, kh, false, Minecraft.ON_OSX);
                kawaseTargets[i].setClearColor(0.0F, 0.0F, 0.0F, 0.0F);
                kawaseTargets[i].setFilterMode(GL11.GL_LINEAR);
                promoteColorToRgba16f(kawaseTargets[i]);
            }
        }
        if (quadVao < 0) {
            float[] quad = {
                -1f, -1f, 0f, 0f, 0f,
                 1f, -1f, 0f, 1f, 0f,
                 1f,  1f, 0f, 1f, 1f,
                -1f, -1f, 0f, 0f, 0f,
                 1f,  1f, 0f, 1f, 1f,
                -1f,  1f, 0f, 0f, 1f
            };
            var buf = MemoryUtil.memAllocFloat(quad.length);
            buf.put(quad).flip();
            quadVao = GL30.glGenVertexArrays();
            quadVbo = GL15.glGenBuffers();
            GL30.glBindVertexArray(quadVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, quadVbo);
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, buf, GL15.GL_STATIC_DRAW);
            GL20.glEnableVertexAttribArray(0);
            GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, 20, 0L);
            GL20.glEnableVertexAttribArray(1);
            GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, 20, 12L);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, 0);
            GL30.glBindVertexArray(0);
            MemoryUtil.memFree(buf);
        }
    }

    private static void renderGlowPass() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        ensureTargets(main.width, main.height);

        glowFbo.clear(Minecraft.ON_OSX);
        glowFbo.copyDepthFrom(main);
        glowFbo.bindWrite(true);

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);

        int depthTexId = main.getDepthTextureId();
        for (GlowTask task : glowTasks) {
            task.draw(depthTexId);
        }

        restoreMainTargetState();
    }

    private static void renderDistortPass() {
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        ensureTargets(main.width, main.height);

        distortFbo.clear(Minecraft.ON_OSX);
        distortFbo.copyDepthFrom(main);
        distortFbo.bindWrite(true);

        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        // Signed additive accumulation in RGBA16F so overlapping Mach waves sum cleanly!
        RenderSystem.blendFunc(GL11.GL_ONE, GL11.GL_ONE);

        int depthTexId = main.getDepthTextureId();
        for (DistortTask task : distortTasks) {
            task.draw(depthTexId);
        }

        restoreMainTargetState();
    }

    private static void applyCompositePass(boolean hasBloom, boolean hasDistort) {
        ShaderInstance downShader = KaijuShaders.postKawaseDown();
        ShaderInstance upShader = KaijuShaders.postKawaseUp();
        ShaderInstance compShader = KaijuShaders.postComposite();
        if (downShader == null || upShader == null || compShader == null) {
            return;
        }
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        ensureTargets(main.width, main.height);

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.disableBlend();

        int bloomTexId = glowFbo.getColorTextureId();
        if (hasBloom) {
            // 5-mip Dual Kawase HDR downsample pyramid: glowFbo -> [0] -> [1] -> [2] -> [3] -> [4]
            int srcTex = glowFbo.getColorTextureId();
            int srcW = glowFbo.width;
            int srcH = glowFbo.height;
            for (TextureTarget dst : kawaseTargets) {
                dst.bindWrite(true);
                downShader.safeGetUniform("uTexelSize").set(1.0F / srcW, 1.0F / srcH);
                downShader.setSampler("Sampler0", Integer.valueOf(srcTex));
                drawFullscreen(downShader);
                srcTex = dst.getColorTextureId();
                srcW = dst.width;
                srcH = dst.height;
            }
            // 4-step Dual Kawase HDR upsample: [4] -> [3] -> [2] -> [1] -> [0]
            for (int i = kawaseTargets.length - 2; i >= 0; i--) {
                TextureTarget dst = kawaseTargets[i];
                dst.bindWrite(true);
                upShader.safeGetUniform("uTexelSize").set(1.0F / srcW, 1.0F / srcH);
                upShader.setSampler("Sampler0", Integer.valueOf(srcTex));
                drawFullscreen(upShader);
                srcTex = dst.getColorTextureId();
                srcW = dst.width;
                srcH = dst.height;
            }
            bloomTexId = kawaseTargets[0].getColorTextureId();
        } else {
            glowFbo.clear(Minecraft.ON_OSX);
        }

        if (!hasDistort) {
            distortFbo.clear(Minecraft.ON_OSX);
        }

        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, sceneCopyFbo.frameBufferId);
        GL30.glBlitFramebuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height,
                GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);

        main.bindWrite(true);
        compShader.safeGetUniform("uBloomStrength").set(hasBloom ? 0.76F : 0.0F);
        compShader.safeGetUniform("uShockCenterRadius").set(shockU, shockV, shockRadius, shockStrength);
        compShader.safeGetUniform("uScreenAspect").set(
                (float) main.width / Math.max(1.0F, main.height),
                hasDistort ? 1.0F : 0.0F);
        compShader.safeGetUniform("uVignetteColor").set(vigR, vigG, vigB, vigAlpha);
        compShader.setSampler("Sampler0", Integer.valueOf(sceneCopyFbo.getColorTextureId()));
        compShader.setSampler("Sampler1", Integer.valueOf(bloomTexId));
        compShader.setSampler("Sampler2", Integer.valueOf(distortFbo.getColorTextureId()));
        drawFullscreen(compShader);

        restoreMainTargetState();
    }

    private static void drawFullscreen(ShaderInstance shader) {
        shader.apply();
        GL30.glBindVertexArray(quadVao);
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 6);
        GL30.glBindVertexArray(0);
        shader.clear();
    }

    private static void restoreMainTargetState() {
        Minecraft.getInstance().getMainRenderTarget().bindWrite(true);
        RenderSystem.activeTexture(GL13.GL_TEXTURE0);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private static void destroyTargets() {
        if (glowFbo != null) { glowFbo.destroyBuffers(); glowFbo = null; }
        if (distortFbo != null) { distortFbo.destroyBuffers(); distortFbo = null; }
        if (sceneCopyFbo != null) { sceneCopyFbo.destroyBuffers(); sceneCopyFbo = null; }
        for (int i = 0; i < kawaseTargets.length; i++) {
            if (kawaseTargets[i] != null) { kawaseTargets[i].destroyBuffers(); kawaseTargets[i] = null; }
        }
    }

    private KaijuPostProcessor() {}
}
