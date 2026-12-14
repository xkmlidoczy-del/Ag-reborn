package cn.academy.port.arsenal.client;

import cn.academy.port.client.ShaderPackState;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.lwjgl.opengl.GL20;

/**
 * Native LabPBR 1.3 stylized PBR RenderType bridge for Arsenal-999 items, wearables, and facilities:
 * - {@link #entityCutout}: Opaque/cutout LabPBR 1.3 pass (base.a >= 0.90) with full depth write.
 * - {@link #entityTranslucentGlass}: Secondary translucent LabPBR 1.3 glass pass (0.08 <= base.a < 0.90)
 *   with VIEW_OFFSET_Z_LAYERING & depth-read-only so glass domes preserve metallic PBR interiors.
 * - {@link #emissiveGlow}: Depth-offset emissive _glowmask pass eliminating multi-pass Z-fighting.
 */
public final class ArsenalPbrMaterials {
    private static final ResourceLocation DEFAULT_NORMAL =
            ResourceLocation.fromNamespaceAndPath("academy", "textures/arsenal/pbr_default_n.png");
    private static final ResourceLocation DEFAULT_SPECULAR =
            ResourceLocation.fromNamespaceAndPath("academy", "textures/arsenal/pbr_default_s.png");

    private static volatile ShaderInstance pbrShader;
    private static final Map<ResourceLocation, RenderType> CUTOUT_CACHE = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, RenderType> GLASS_CACHE = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, RenderType> GLOW_CACHE = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, ResourceLocation> NORMAL_CACHE = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, ResourceLocation> SPECULAR_CACHE = new ConcurrentHashMap<>();

    private ArsenalPbrMaterials() {}

    public static void registerShaders(RegisterShadersEvent event) {
        pbrShader = null;
        clearCache();
        ShaderInstance candidate = null;
        try {
            candidate = new ShaderInstance(
                    event.getResourceProvider(),
                    ResourceLocation.fromNamespaceAndPath("academy", "arsenal_stylized_pbr"),
                    DefaultVertexFormat.NEW_ENTITY);
            if (GL20.glGetProgrami(candidate.getId(), GL20.GL_LINK_STATUS) == 0) {
                candidate.close();
                return;
            }
            event.registerShader(candidate, loaded -> pbrShader = loaded);
        } catch (Exception | LinkageError ex) {
            if (candidate != null) {
                try {
                    candidate.close();
                } catch (RuntimeException ignored) {}
            }
            LogUtils.getLogger().error("Arsenal stylized PBR shader failed to load; falling back to vanilla cutout", ex);
        }
    }

    public static void clearCache() {
        CUTOUT_CACHE.clear();
        GLASS_CACHE.clear();
        GLOW_CACHE.clear();
        NORMAL_CACHE.clear();
        SPECULAR_CACHE.clear();
    }

    public static boolean isPbrActive() {
        return pbrShader != null && !ShaderPackState.active();
    }

    public static RenderType entityCutout(ResourceLocation baseTexture) {
        if (baseTexture == null || !isPbrActive()) {
            return RenderType.entityCutoutNoCull(baseTexture);
        }
        return CUTOUT_CACHE.computeIfAbsent(baseTexture, Material::makeCutout);
    }

    public static RenderType entityTranslucentGlass(ResourceLocation baseTexture) {
        if (baseTexture == null || !isPbrActive()) {
            return RenderType.entityTranslucent(baseTexture);
        }
        return GLASS_CACHE.computeIfAbsent(baseTexture, Material::makeTranslucentGlass);
    }

    public static RenderType emissiveGlow(ResourceLocation glowTexture) {
        if (glowTexture == null) {
            return null;
        }
        if (ShaderPackState.active()) {
            return RenderType.eyes(glowTexture);
        }
        return GLOW_CACHE.computeIfAbsent(glowTexture, Material::makeOffsetGlow);
    }

    private static ResourceLocation resolveSuffix(ResourceLocation base, String suffix, ResourceLocation fallback) {
        String path = base.getPath();
        String derivedPath = path.endsWith(".png")
                ? path.substring(0, path.length() - 4) + suffix
                : path + suffix;
        ResourceLocation candidate = ResourceLocation.fromNamespaceAndPath(base.getNamespace(), derivedPath);
        Minecraft mc = Minecraft.getInstance();
        if (mc != null && mc.getResourceManager().getResource(candidate).isPresent()) {
            return candidate;
        }
        return fallback;
    }

    private static ResourceLocation resolveNormal(ResourceLocation base) {
        return NORMAL_CACHE.computeIfAbsent(base, tex -> resolveSuffix(tex, "_n.png", DEFAULT_NORMAL));
    }

    private static ResourceLocation resolveSpecular(ResourceLocation base) {
        return SPECULAR_CACHE.computeIfAbsent(base, tex -> resolveSuffix(tex, "_s.png", DEFAULT_SPECULAR));
    }

    private static final class Material extends RenderType {
        private Material() {
            super("unused", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, true, false, () -> {}, () -> {});
        }

        private static final ShaderStateShard SHADER_STATE = new ShaderStateShard(() -> {
            ShaderInstance s = pbrShader;
            return (s != null && !ShaderPackState.active()) ? s : GameRenderer.getRendertypeEntityCutoutNoCullShader();
        });

        private static EmptyTextureStateShard pbrTextures(ResourceLocation baseTex) {
            ResourceLocation normalTex = resolveNormal(baseTex);
            ResourceLocation specTex = resolveSpecular(baseTex);
            return new EmptyTextureStateShard(() -> {
                RenderSystem.setShaderTexture(0, baseTex);
                RenderSystem.setShaderTexture(3, normalTex);
                RenderSystem.setShaderTexture(4, specTex);
            }, () -> {
                RenderSystem.setShaderTexture(3, 0);
                RenderSystem.setShaderTexture(4, 0);
            });
        }

        static RenderType makeCutout(ResourceLocation baseTex) {
            CompositeState state = CompositeState.builder()
                    .setShaderState(SHADER_STATE)
                    .setTextureState(pbrTextures(baseTex))
                    .setTransparencyState(NO_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .createCompositeState(true);
            return RenderType.create(
                    "academy_arsenal_pbr_" + baseTex.getNamespace() + "_" + baseTex.getPath().replace('/', '_'),
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    1536,
                    true,
                    false,
                    state);
        }

        static RenderType makeTranslucentGlass(ResourceLocation baseTex) {
            CompositeState state = CompositeState.builder()
                    .setShaderState(SHADER_STATE)
                    .setTextureState(pbrTextures(baseTex))
                    .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setLightmapState(LIGHTMAP)
                    .setOverlayState(OVERLAY)
                    .setWriteMaskState(COLOR_WRITE)
                    .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                    .createCompositeState(false);
            return RenderType.create(
                    "academy_arsenal_pbr_glass_" + baseTex.getNamespace() + "_" + baseTex.getPath().replace('/', '_'),
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    1536,
                    true,
                    true,
                    state);
        }

        static RenderType makeOffsetGlow(ResourceLocation glowTex) {
            CompositeState state = CompositeState.builder()
                    .setShaderState(RENDERTYPE_EYES_SHADER)
                    .setTextureState(new TextureStateShard(glowTex, false, false))
                    .setTransparencyState(ADDITIVE_TRANSPARENCY)
                    .setCullState(NO_CULL)
                    .setWriteMaskState(COLOR_WRITE)
                    .setLayeringState(VIEW_OFFSET_Z_LAYERING)
                    .createCompositeState(false);
            return RenderType.create(
                    "academy_arsenal_glow_" + glowTex.getNamespace() + "_" + glowTex.getPath().replace('/', '_'),
                    DefaultVertexFormat.NEW_ENTITY,
                    VertexFormat.Mode.QUADS,
                    1536,
                    false,
                    true,
                    state);
        }
    }
}
