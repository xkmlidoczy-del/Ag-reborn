package cn.aca.ultraman.client.render;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

import java.io.IOException;

/**
 * 注册 ACA-Ultraman V17.1 九套自定义 Blaze3D Core Shader（OpenGL 3.2/4.1 Core #version 150）：
 * 1. cosmic_sky：指数瑞利大气消散 + 62° 倾角 3D FBM 银河尘埃带与星云穹顶；
 * 2. ultra_planet：4 层行星着色器；
 * 3. sun_corona：主恒星白热光球 + 极坐标动态等离子日冕 + 日食钻石环衰减；
 * 4. ultra_suit：线性 HDR + AgX 电影级色调映射特摄皮套 PBR 着色器（伪圆柱肌肉高光 + 3D 技能动态反弹光）；
 * 5. ultra_aura：GL_FRONT 背面反转纯外轮廓胶囊软光晕着色器（零正面遮挡、零方盒内棱线，支持 5 大形态气场）；
 * 6. ultra_beam_plasma：AgX HDR 五大必杀等离子流体 & 炮口聚能球 Core Shader；
 * 7-9. ultra_bloom_downsample / ultra_bloom_blur / ultra_bloom_composite：GL_RGBA16F 屏幕空间 4 级多尺度高斯 HDR Bloom 泛光管线。
 */
public final class UltraShaders {
    private static ShaderInstance cosmicSkyShader;
    private static ShaderInstance ultraPlanetShader;
    private static ShaderInstance sunCoronaShader;
    private static ShaderInstance ultraSuitShader;
    private static ShaderInstance ultraAuraShader;
    private static ShaderInstance ultraBeamPlasmaShader;
    private static ShaderInstance ultraBloomDownsampleShader;
    private static ShaderInstance ultraBloomBlurShader;
    private static ShaderInstance ultraBloomCompositeShader;

    private UltraShaders() {}

    public static void registerShaders(RegisterShadersEvent event) {
        try {
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath("aca_ultraman", "cosmic_sky"),
                            DefaultVertexFormat.POSITION_COLOR),
                    shader -> cosmicSkyShader = shader
            );
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_planet"),
                            DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL),
                    shader -> ultraPlanetShader = shader
            );
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath("aca_ultraman", "sun_corona"),
                            DefaultVertexFormat.POSITION_TEX_COLOR),
                    shader -> sunCoronaShader = shader
            );
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_suit"),
                            DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL),
                    shader -> ultraSuitShader = shader
            );
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_aura"),
                            DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL),
                    shader -> ultraAuraShader = shader
            );
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_beam_plasma"),
                            DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL),
                    shader -> ultraBeamPlasmaShader = shader
            );
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_bloom_downsample"),
                            DefaultVertexFormat.POSITION_TEX),
                    shader -> ultraBloomDownsampleShader = shader
            );
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_bloom_blur"),
                            DefaultVertexFormat.POSITION_TEX),
                    shader -> ultraBloomBlurShader = shader
            );
            event.registerShader(
                    new ShaderInstance(event.getResourceProvider(),
                            ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_bloom_composite"),
                            DefaultVertexFormat.POSITION_TEX),
                    shader -> ultraBloomCompositeShader = shader
            );
        } catch (IOException e) {
            throw new RuntimeException("Failed to register ACA-Ultraman core shaders", e);
        }
    }

    public static ShaderInstance cosmicSky() {
        return cosmicSkyShader;
    }

    public static ShaderInstance ultraPlanet() {
        return ultraPlanetShader;
    }

    public static ShaderInstance sunCorona() {
        return sunCoronaShader;
    }

    public static ShaderInstance ultraSuit() {
        return ultraSuitShader;
    }

    public static ShaderInstance ultraAura() {
        return ultraAuraShader;
    }

    public static ShaderInstance ultraBeamPlasma() {
        return ultraBeamPlasmaShader;
    }

    public static ShaderInstance ultraBloomDownsample() {
        return ultraBloomDownsampleShader;
    }

    public static ShaderInstance ultraBloomBlur() {
        return ultraBloomBlurShader;
    }

    public static ShaderInstance ultraBloomComposite() {
        return ultraBloomCompositeShader;
    }
}
