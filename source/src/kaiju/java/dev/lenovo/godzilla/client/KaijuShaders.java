package dev.lenovo.godzilla.client;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import dev.lenovo.godzilla.GodzillaMod;
import java.io.IOException;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.slf4j.Logger;

/**
 * Registers all custom #version 150 GLSL shaders for GPU DQS PBR-Lite kaiju rendering,
 * v9.5 domain-warped volumetric beams, Voronoi-eroded slashes, air-refraction Mach shockwaves,
 * Fresnel supernova orbs, procedural storm/aurora sky domes, and 5-mip RGBA16F AgX HDR bloom.
 */
@EventBusSubscriber(modid = GodzillaMod.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class KaijuShaders {
    private static final Logger LOGGER = LogUtils.getLogger();

    public static final VertexFormat VFX_BEAM_FORMAT = DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL;
    public static final VertexFormat VFX_ORB_FORMAT = DefaultVertexFormat.POSITION_COLOR_NORMAL;
    public static final VertexFormat VFX_SLASH_FORMAT = DefaultVertexFormat.POSITION_TEX_COLOR;
    public static final VertexFormat VFX_SHOCKWAVE_FORMAT = DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL;

    private static ShaderInstance kaijuBoxPbr;
    private static ShaderInstance vfxBeam;
    private static ShaderInstance vfxOrb;
    private static ShaderInstance vfxSlash;
    private static ShaderInstance vfxShockwave;
    private static ShaderInstance vfxSkyDome;
    private static ShaderInstance postKawaseDown;
    private static ShaderInstance postKawaseUp;
    private static ShaderInstance postComposite;

    @SubscribeEvent
    public static void registerShaders(RegisterShadersEvent event) {
        var provider = event.getResourceProvider();
        register(event, provider, "kaiju_box_pbr", DefaultVertexFormat.NEW_ENTITY, s -> kaijuBoxPbr = s);
        register(event, provider, "vfx_beam", VFX_BEAM_FORMAT, s -> vfxBeam = s);
        register(event, provider, "vfx_orb", VFX_ORB_FORMAT, s -> vfxOrb = s);
        register(event, provider, "vfx_slash", VFX_SLASH_FORMAT, s -> vfxSlash = s);
        register(event, provider, "vfx_shockwave", VFX_SHOCKWAVE_FORMAT, s -> vfxShockwave = s);
        register(event, provider, "vfx_sky_dome", DefaultVertexFormat.POSITION_COLOR, s -> vfxSkyDome = s);
        register(event, provider, "post_kawase_down", DefaultVertexFormat.POSITION_TEX, s -> postKawaseDown = s);
        register(event, provider, "post_kawase_up", DefaultVertexFormat.POSITION_TEX, s -> postKawaseUp = s);
        register(event, provider, "post_composite", DefaultVertexFormat.POSITION_TEX, s -> postComposite = s);
    }

    private static void register(RegisterShadersEvent event,
                                 net.minecraft.server.packs.resources.ResourceProvider provider,
                                 String name, VertexFormat format,
                                 java.util.function.Consumer<ShaderInstance> setter) {
        try {
            ShaderInstance shader = new ShaderInstance(
                    provider, ResourceLocation.fromNamespaceAndPath(GodzillaMod.MOD_ID, name), format);
            event.registerShader(shader, loaded -> {
                setter.accept(loaded);
                LOGGER.info("KAIJU_SHADER_LOADED name=godzilla:{}", name);
            });
        } catch (IOException | RuntimeException ex) {
            LOGGER.error("KAIJU_SHADER_LOAD_FAILED name=godzilla:{}", name, ex);
            setter.accept(null);
        }
    }

    public static ShaderInstance kaijuBoxPbr() { return kaijuBoxPbr; }
    public static ShaderInstance vfxBeam() { return vfxBeam; }
    public static ShaderInstance vfxOrb() { return vfxOrb; }
    public static ShaderInstance vfxSlash() { return vfxSlash; }
    public static ShaderInstance vfxShockwave() { return vfxShockwave; }
    public static ShaderInstance vfxSkyDome() { return vfxSkyDome; }
    public static ShaderInstance postKawaseDown() { return postKawaseDown; }
    public static ShaderInstance postKawaseUp() { return postKawaseUp; }
    public static ShaderInstance postComposite() { return postComposite; }

    private KaijuShaders() {}
}
