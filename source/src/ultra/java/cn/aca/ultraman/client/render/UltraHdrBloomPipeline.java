package cn.aca.ultraman.client.render;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * V17.1 电影级真机 OpenGL GL_RGBA16F 屏幕空间 4 级多尺度高斯 HDR Bloom 泛光管线：
 * 1. 独立 16-bit 浮点发光缓冲（emissiveFbo，GL_RGBA16F）：直接共享或同步主渲染目标深度缓冲（100% 硬件深度遮挡），
 *    仅接收奥特曼复眼/光束灯/彩色计时器、纯外轮廓光子气场、必杀光线、导引光轨、水波纹奥特屏障与光轮头镖，
 *    对原版白石英、云层与白天晴空 0.000% 误泛光；
 * 2. 4 级 Mip 金字塔（1/2、1/4、1/8、1/16 分辨率 GL_RGBA16F）13-tap 抗闪烁降采样 + 9-tap 分离式双线性高斯模糊；
 * 3. 在 AFTER_WEATHER 阶段（HUD 绘制之前）以胶片软肩曲线叠加回主帧缓冲，使发光部位与轮廓气场自然晕染空气柔光，且保持 HUD 文字 100% 锐利！
 */
public final class UltraHdrBloomPipeline {
    private static final int MIP_COUNT = 4;

    private static int cachedW = -1;
    private static int cachedH = -1;
    private static int cachedMainDepthTex = -1;
    private static boolean sharesDepthDirectly = false;

    private static int emissiveFbo = 0;
    private static int emissiveColorTex = 0;
    private static int fallbackDepthRbo = 0;

    private static final int[] mipW = new int[MIP_COUNT];
    private static final int[] mipH = new int[MIP_COUNT];
    private static final int[] mipFboA = new int[MIP_COUNT];
    private static final int[] mipTexA = new int[MIP_COUNT];
    private static final int[] mipFboB = new int[MIP_COUNT];
    private static final int[] mipTexB = new int[MIP_COUNT];

    private static boolean frameHasEmissive = false;
    private static boolean depthSyncedThisFrame = false;
    private static boolean insideEmissiveRedirect = false;
    private static Boolean softwareGlRenderer = null;

    private UltraHdrBloomPipeline() {}

    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        if (main == null || main.width <= 0 || main.height <= 0) return;

        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            ensureResources(main);
            frameHasEmissive = false;
            depthSyncedThisFrame = false;
            if (emissiveFbo != 0) {
                GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, emissiveFbo);
                GlStateManager._viewport(0, 0, cachedW, cachedH);
                GL11.glClearColor(0.0f, 0.0f, 0.0f, 0.0f);
                GL11.glClear(GL11.GL_COLOR_BUFFER_BIT);
                main.bindWrite(true);
            }
        } else if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            if (frameHasEmissive && emissiveFbo != 0) {
                executeMultiMipBloomComposite(main);
            }
        }
    }

    public static boolean isRenderingEmissiveTarget() {
        return insideEmissiveRedirect;
    }

    /**
     * 双目标绘制：先向主帧缓冲绘制锐利发光核心，再以浮点增益向 GL_RGBA16F 泛光缓冲注入高动态能量（带完整深度遮挡）。
     */
    public static void drawDualWithShader(
            Supplier<ShaderInstance> shaderSup,
            VertexFormat.Mode mode,
            VertexFormat format,
            float hdrBloomGain,
            Consumer<BufferBuilder> geometryBuilder
    ) {
        // 1. 主帧缓冲锐利核心
        BufferBuilder mainBuf = Tesselator.getInstance().begin(mode, format);
        geometryBuilder.accept(mainBuf);
        MeshData mainMesh = mainBuf.build();
        if (mainMesh != null) {
            RenderSystem.setShader(shaderSup);
            BufferUploader.drawWithShader(mainMesh);
        }

        // 2. GL_RGBA16F 泛光缓冲高动态注入
        if (hdrBloomGain > 0.01f) {
            emitEmissiveOnly(shaderSup, mode, format, hdrBloomGain, geometryBuilder);
        }
    }

    /**
     * 仅向 GL_RGBA16F 泛光缓冲注入发光能量（例如皮套复眼与彩色计时器 glowmask，本体已在 Pass 1 写入主缓冲）。
     */
    public static void emitEmissiveOnly(
            Supplier<ShaderInstance> shaderSup,
            VertexFormat.Mode mode,
            VertexFormat format,
            float hdrBloomGain,
            Consumer<BufferBuilder> geometryBuilder
    ) {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        if (main == null || insideEmissiveRedirect) return;
        ensureResources(main);
        if (emissiveFbo == 0) return;

        BufferBuilder emBuf = Tesselator.getInstance().begin(mode, format);
        geometryBuilder.accept(emBuf);
        MeshData emMesh = emBuf.build();
        if (emMesh == null) return;

        syncDepthIfNeeded(main);

        insideEmissiveRedirect = true;
        try {
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, emissiveFbo);
            GlStateManager._viewport(0, 0, cachedW, cachedH);
            RenderSystem.setShaderColor(hdrBloomGain, hdrBloomGain, hdrBloomGain, 1.0f);
            RenderSystem.setShader(shaderSup);
            BufferUploader.drawWithShader(emMesh);
            frameHasEmissive = true;
        } finally {
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            insideEmissiveRedirect = false;
            main.bindWrite(true);
        }
    }

    /**
     * 将皮套自身的钻石复眼、额头光束灯、彩色计时器与雕塑轮廓边缘高光注入 GL_RGBA16F 泛光缓冲（皮套漫反射严格为 0）。
     */
    public static void emitSuitEmissiveToBloom(
            float hdrBloomGain,
            Consumer<BufferBuilder> suitGeometryBuilder
    ) {
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        if (main == null || insideEmissiveRedirect || hdrBloomGain <= 0.01f) return;
        ensureResources(main);
        if (emissiveFbo == 0) return;

        BufferBuilder emBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
        suitGeometryBuilder.accept(emBuf);
        MeshData emMesh = emBuf.build();
        if (emMesh == null) return;

        syncDepthIfNeeded(main);

        insideEmissiveRedirect = true;
        try {
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, emissiveFbo);
            GlStateManager._viewport(0, 0, cachedW, cachedH);
            RenderSystem.enableDepthTest();
            GL11.glDepthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE);
            // alpha = 0.25 (< 0.5) activates ultra_suit.fsh pure emissive + rim extraction branch
            RenderSystem.setShaderColor(hdrBloomGain, hdrBloomGain, hdrBloomGain, 0.25f);
            RenderSystem.setShader(UltraShaders::ultraSuit);
            BufferUploader.drawWithShader(emMesh);
            frameHasEmissive = true;
        } finally {
            RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
            RenderSystem.depthMask(true);
            RenderSystem.enableCull();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            insideEmissiveRedirect = false;
            main.bindWrite(true);
        }
    }

    /**
     * 纹理加法发光几何体双路绘制（用于导引光轨、连续曲面水波纹屏障、3D 锥形闪电带、八分光轮与体积星芒）。
     */
    public static void drawDualTexturedAdditive(
            ResourceLocation texture,
            float hdrBloomGain,
            Consumer<BufferBuilder> geometryBuilder
    ) {
        Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE
        );
        RenderSystem.setShaderTexture(0, texture);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        drawDualWithShader(
                GameRenderer::getPositionColorTexLightmapShader,
                VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP,
                hdrBloomGain,
                geometryBuilder
        );

        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void syncDepthIfNeeded(RenderTarget main) {
        if (sharesDepthDirectly || fallbackDepthRbo == 0 || depthSyncedThisFrame) return;
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, emissiveFbo);
        GL30.glBlitFramebuffer(0, 0, cachedW, cachedH, 0, 0, cachedW, cachedH, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
        depthSyncedThisFrame = true;
    }

    private static void executeMultiMipBloomComposite(RenderTarget main) {
        ShaderInstance dsShader = UltraShaders.ultraBloomDownsample();
        ShaderInstance blurShader = UltraShaders.ultraBloomBlur();
        ShaderInstance compShader = UltraShaders.ultraBloomComposite();
        if (dsShader == null || blurShader == null || compShader == null) return;

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        // 1. 4 级 13-tap 抗闪烁降采样 + 分离式横纵双线性高斯模糊（高阶 Mip 执行双遍迭代确保 Retina 高分屏下大范围空气柔光丝滑无环带）
        int srcTex = emissiveColorTex;
        int srcW = cachedW;
        int srcH = cachedH;

        for (int i = 0; i < MIP_COUNT; i++) {
            // Downsample srcTex -> mipFboA[i]
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, mipFboA[i]);
            GlStateManager._viewport(0, 0, mipW[i], mipH[i]);
            dsShader.setSampler("Sampler0", srcTex);
            RenderSystem.setShaderTexture(0, srcTex);
            dsShader.safeGetUniform("TexelSize").set(1.0f / Math.max(1, srcW), 1.0f / Math.max(1, srcH));
            drawFullscreenQuad(UltraShaders::ultraBloomDownsample);

            if (softwareGlRenderer == null) {
                String ren = GL11.glGetString(GL11.GL_RENDERER);
                softwareGlRenderer = (ren != null && ren.contains("Software"));
            }
            int passes = (!softwareGlRenderer && i >= 1) ? 2 : 1;
            for (int p = 0; p < passes; p++) {
                // Horizontal Gaussian Blur: mipTexA[i] -> mipFboB[i]
                GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, mipFboB[i]);
                GlStateManager._viewport(0, 0, mipW[i], mipH[i]);
                blurShader.setSampler("Sampler0", mipTexA[i]);
                RenderSystem.setShaderTexture(0, mipTexA[i]);
                blurShader.safeGetUniform("BlurStep").set(1.0f / Math.max(1, mipW[i]), 0.0f);
                drawFullscreenQuad(UltraShaders::ultraBloomBlur);

                // Vertical Gaussian Blur: mipTexB[i] -> mipFboA[i]
                GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, mipFboA[i]);
                GlStateManager._viewport(0, 0, mipW[i], mipH[i]);
                blurShader.setSampler("Sampler0", mipTexB[i]);
                RenderSystem.setShaderTexture(0, mipTexB[i]);
                blurShader.safeGetUniform("BlurStep").set(0.0f, 1.0f / Math.max(1, mipH[i]));
                drawFullscreenQuad(UltraShaders::ultraBloomBlur);
            }

            srcTex = mipTexA[i];
            srcW = mipW[i];
            srcH = mipH[i];
        }

        // 2. 将 4 级光学柔光泛光以光学滤色曲线（ONE, ONE_MINUS_SRC_COLOR）叠加回主渲染目标：暗部空气柔光饱满，亮银面罩永不过曝死白！
        main.bindWrite(true);
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR,
                GlStateManager.SourceFactor.ZERO, GlStateManager.DestFactor.ONE
        );

        for (int i = 0; i < MIP_COUNT; i++) {
            compShader.setSampler("Sampler" + i, mipTexA[i]);
            RenderSystem.setShaderTexture(i, mipTexA[i]);
        }
        compShader.safeGetUniform("BloomWeights").set(0.36f, 0.30f, 0.24f, 0.18f);
        drawFullscreenQuad(UltraShaders::ultraBloomComposite);

        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        Minecraft.getInstance().gameRenderer.lightTexture().turnOnLightLayer();
    }

    private static void drawFullscreenQuad(Supplier<ShaderInstance> shaderSup) {
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buf.addVertex(-1.0f, -1.0f, 0.0f).setUv(0.0f, 0.0f);
        buf.addVertex( 1.0f, -1.0f, 0.0f).setUv(1.0f, 0.0f);
        buf.addVertex( 1.0f,  1.0f, 0.0f).setUv(1.0f, 1.0f);
        buf.addVertex(-1.0f,  1.0f, 0.0f).setUv(0.0f, 1.0f);
        MeshData mesh = buf.build();
        if (mesh != null) {
            RenderSystem.setShader(shaderSup);
            BufferUploader.drawWithShader(mesh);
        }
    }

    private static void ensureResources(RenderTarget main) {
        int w = main.width;
        int h = main.height;
        int depthTex = main.getDepthTextureId();
        if (w == cachedW && h == cachedH && depthTex == cachedMainDepthTex && emissiveFbo != 0) {
            return;
        }
        destroyResources();
        cachedW = w;
        cachedH = h;
        cachedMainDepthTex = depthTex;

        emissiveColorTex = createRgba16fTexture(w, h);
        emissiveFbo = GL30.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, emissiveFbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, emissiveColorTex, 0);

        int attachPoint = main.isStencilEnabled() ? GL30.GL_DEPTH_STENCIL_ATTACHMENT : GL30.GL_DEPTH_ATTACHMENT;
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, attachPoint, GL11.GL_TEXTURE_2D, depthTex, 0);
        if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) == GL30.GL_FRAMEBUFFER_COMPLETE) {
            sharesDepthDirectly = true;
        } else {
            sharesDepthDirectly = false;
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, attachPoint, GL11.GL_TEXTURE_2D, 0, 0);
            fallbackDepthRbo = GL30.glGenRenderbuffers();
            GL30.glBindRenderbuffer(GL30.GL_RENDERBUFFER, fallbackDepthRbo);
            GL30.glRenderbufferStorage(GL30.GL_RENDERBUFFER, GL30.GL_DEPTH_COMPONENT24, w, h);
            GL30.glFramebufferRenderbuffer(GL30.GL_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL30.GL_RENDERBUFFER, fallbackDepthRbo);
        }

        int mw = Math.max(2, w / 2);
        int mh = Math.max(2, h / 2);
        for (int i = 0; i < MIP_COUNT; i++) {
            mipW[i] = mw;
            mipH[i] = mh;
            mipTexA[i] = createRgba16fTexture(mw, mh);
            mipFboA[i] = createColorOnlyFbo(mipTexA[i]);
            mipTexB[i] = createRgba16fTexture(mw, mh);
            mipFboB[i] = createColorOnlyFbo(mipTexB[i]);
            mw = Math.max(2, mw / 2);
            mh = Math.max(2, mh / 2);
        }

        main.bindWrite(true);
    }

    private static int createRgba16fTexture(int w, int h) {
        int tex = GL11.glGenTextures();
        GlStateManager._bindTexture(tex);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, w, h, 0, GL11.GL_RGBA, GL11.GL_FLOAT, (ByteBuffer) null);
        return tex;
    }

    private static int createColorOnlyFbo(int colorTex) {
        int fbo = GL30.glGenFramebuffers();
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, colorTex, 0);
        return fbo;
    }

    private static void destroyResources() {
        if (emissiveFbo != 0) GL30.glDeleteFramebuffers(emissiveFbo);
        if (emissiveColorTex != 0) GL11.glDeleteTextures(emissiveColorTex);
        if (fallbackDepthRbo != 0) GL30.glDeleteRenderbuffers(fallbackDepthRbo);
        emissiveFbo = 0;
        emissiveColorTex = 0;
        fallbackDepthRbo = 0;

        for (int i = 0; i < MIP_COUNT; i++) {
            if (mipFboA[i] != 0) GL30.glDeleteFramebuffers(mipFboA[i]);
            if (mipTexA[i] != 0) GL11.glDeleteTextures(mipTexA[i]);
            if (mipFboB[i] != 0) GL30.glDeleteFramebuffers(mipFboB[i]);
            if (mipTexB[i] != 0) GL11.glDeleteTextures(mipTexB[i]);
            mipFboA[i] = mipTexA[i] = mipFboB[i] = mipTexB[i] = 0;
        }
    }
}
