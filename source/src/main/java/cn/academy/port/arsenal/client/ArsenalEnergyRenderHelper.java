package cn.academy.port.arsenal.client;

import cn.academy.port.arsenal.item.ArsenalGeoItem;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.cache.object.GeoCube;
import software.bernie.geckolib.cache.object.GeoQuad;
import software.bernie.geckolib.cache.object.GeoVertex;
import software.bernie.geckolib.util.RenderUtil;

/**
 * Multi-pass pure plasma & energy shader renderer for glowing weapon cores/blades.
 * Keeps metal hilts & frames in crisp PBR while rendering plasma blades via unlit white cores + additive energy auras.
 * Includes bespoke procedural tapered twin -Z diamond plasma blades for {@code psi_blades}
 * and a tapered +Y spatial plasma broadsword core for {@code phase_cleaver} (zero overlapping boxy cubes).
 */
public final class ArsenalEnergyRenderHelper {
    private static final ResourceLocation WHITE_TEX =
            ResourceLocation.fromNamespaceAndPath("academy", "textures/port/white.png");

    /** Items whose "mover" bone is pure plasma/energy and must skip shaded opaque cutout rendering. */
    public static final Set<String> PURE_PLASMA_ITEMS = Set.of(
            "lightsaber", "psi_blades", "phase_cleaver", "cube_999"
    );

    /** Items whose "mover" bone adds an unlit translucent energy aura overlay while keeping blade metal detail. */
    public static final Set<String> AURA_OVERLAY_ITEMS = Set.of(
            "dark_moon_gs", "excalibur", "ascalon_sword", "hf_katana"
    );

    private static final class GuiLayers {
        private static final RenderStateShard.TransparencyStateShard ADD =
                new RenderStateShard.TransparencyStateShard("arsenal_gui_add",
                        () -> {
                            RenderSystem.enableBlend();
                            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
                        },
                        () -> {
                            RenderSystem.disableBlend();
                            RenderSystem.defaultBlendFunc();
                        });

        static final RenderType GUI_CORE = RenderType.create(
                "arsenal_gui_energy_core",
                DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS,
                2048,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                        .setTextureState(new RenderStateShard.TextureStateShard(WHITE_TEX, false, false))
                        .setTransparencyState(ADD)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setLightmapState(RenderStateShard.NO_LIGHTMAP)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false)
        );

        static final RenderType GUI_AURA = RenderType.create(
                "arsenal_gui_energy_aura",
                DefaultVertexFormat.POSITION_TEX_COLOR,
                VertexFormat.Mode.QUADS,
                2048,
                false,
                true,
                RenderType.CompositeState.builder()
                        .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionTexColorShader))
                        .setTextureState(new RenderStateShard.TextureStateShard(WHITE_TEX, false, false))
                        .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                        .setCullState(RenderStateShard.NO_CULL)
                        .setLightmapState(RenderStateShard.NO_LIGHTMAP)
                        .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                        .createCompositeState(false)
        );
    }

    private ArsenalEnergyRenderHelper() {}

    public static boolean isEnergyItem(String itemId) {
        return PURE_PLASMA_ITEMS.contains(itemId) || AURA_OVERLAY_ITEMS.contains(itemId);
    }

    public static boolean shouldSkipOpaqueBone(String itemId, String boneName) {
        return "mover".equals(boneName) && PURE_PLASMA_ITEMS.contains(itemId);
    }

    public static void renderBoneEnergy(PoseStack poseStack, MultiBufferSource bufferSource, String itemId,
                                        GeoBone bone, ItemStack stack, ItemDisplayContext perspective) {
        if (!"mover".equals(bone.getName())) return;
        boolean inGui = perspective == ItemDisplayContext.GUI;
        var level = Minecraft.getInstance().level;
        float time = (level != null ? level.getGameTime() : 0L)
                + Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);

        if ("lightsaber".equals(itemId)) {
            renderLightsaberBlade(poseStack, bufferSource, bone, stack, inGui, time);
            return;
        }
        if ("psi_blades".equals(itemId)) {
            renderPsiTwinBlades(poseStack, bufferSource, inGui, time);
            return;
        }
        if ("phase_cleaver".equals(itemId)) {
            renderPhaseCleaverCore(poseStack, bufferSource, inGui, time);
            return;
        }
        if ("cube_999".equals(itemId)) {
            renderEnergyCubes(poseStack, bufferSource, bone, inGui, time, 0xFFE8FF, 0xBA4CFF, 0x3CE8FF, 0.92f, 0.020f, 0.045f);
            return;
        }
        if ("dark_moon_gs".equals(itemId)) {
            boolean moonlit = !stack.isEmpty() && (stack.isEnchanted() || ArsenalGeoItem.getMode(stack, 2) == 1);
            float str = moonlit ? 0.88f : 0.42f;
            float expand1 = moonlit ? 0.016f : 0.008f;
            float expand2 = moonlit ? 0.034f : 0.018f;
            renderEnergyCubes(poseStack, bufferSource, bone, inGui, time, 0xE8FCFF, 0x5CE0FF, 0x92B8FF, str, expand1, expand2);
            return;
        }
        if ("excalibur".equals(itemId)) {
            boolean unleashed = !stack.isEmpty() && (stack.isEnchanted() || ArsenalGeoItem.getMode(stack, 2) == 1);
            int aura = unleashed ? 0xFFE052 : 0x5CE8FF;
            int halo = unleashed ? 0xFF9C28 : 0x82FFC8;
            renderEnergyCubes(poseStack, bufferSource, bone, inGui, time, 0xFFFCE8, aura, halo, unleashed ? 0.84f : 0.46f, 0.014f, 0.032f);
            return;
        }
        if ("ascalon_sword".equals(itemId)) {
            renderEnergyCubes(poseStack, bufferSource, bone, inGui, time, 0xFFF7D6, 0xFFD04A, 0xFF8C2A, 0.44f, 0.008f, 0.018f);
        } else if ("hf_katana".equals(itemId)) {
            renderEnergyCubes(poseStack, bufferSource, bone, inGui, time, 0xE8FCFF, 0x34E2FF, 0x5CF6D2, 0.48f, 0.008f, 0.018f);
        }
    }

    /**
     * Renders sleek twin parallel -Z Khalai plasma blades emerging from the two front emitter prongs
     * (`x = ±1.25/16`, `y = 7.85/16`, `z = -1.85/16 .. -12.6/16`) with razor diamond cross-sections.
     */
    private static void renderPsiTwinBlades(PoseStack poseStack, MultiBufferSource bufferSource, boolean inGui, float time) {
        Matrix4f mat = poseStack.last().pose();
        float pulse = 1.0f + 0.05f * Mth.sin(time * 0.60f);
        float cy = 7.85f / 16.0f;
        float z0 = -1.85f / 16.0f;
        float lengthZ = 10.8f / 16.0f;
        int auraRgb = 0x2CE0FF;
        int haloRgb = 0x62A8FF;

        for (float sign : new float[]{-1.0f, 1.0f}) {
            float cx = sign * (1.25f / 16.0f);
            // 1. White-hot diamond plasma core
            emitTaperedBladeZ(bufferSource.getBuffer(GuiLayers.GUI_CORE), mat, cx, cy, z0, lengthZ,
                    0.010f * pulse, 0.024f * pulse, 0.004f * pulse, 0.010f * pulse, 8, 0xFFFFFF, 0.98f, time * 0.15f);
            // 2. Crisp Academy cyan plasma body
            emitTaperedBladeZ(bufferSource.getBuffer(GuiLayers.GUI_AURA), mat, cx, cy, z0 + 0.01f, lengthZ + 0.02f,
                    0.020f * pulse, 0.048f * pulse, 0.009f * pulse, 0.022f * pulse, 8, auraRgb, inGui ? 0.84f : 0.78f, -time * 0.25f);
            // 3. Soft outer psionic corona
            emitTaperedBladeZ(bufferSource.getBuffer(GuiLayers.GUI_CORE), mat, cx, cy, z0 + 0.02f, lengthZ + 0.045f,
                    0.032f * pulse, 0.070f * pulse, 0.015f * pulse, 0.032f * pulse, 8, haloRgb, inGui ? 0.36f : 0.42f, time * 0.30f);
        }
    }

    /**
     * Renders a monolithic tapered spatial-severing plasma broadsword core between the twin forged rails
     * of {@code phase_cleaver} (`y = 9.0/16 .. 30.2/16`), eliminating multi-cube wireframe overlap.
     */
    private static void renderPhaseCleaverCore(PoseStack poseStack, MultiBufferSource bufferSource, boolean inGui, float time) {
        Matrix4f mat = poseStack.last().pose();
        float pulse = 1.0f + 0.045f * Mth.sin(time * 0.55f);
        float y0 = 9.2f / 16.0f;
        float heightY = 20.6f / 16.0f;
        emitEllipticalBladeY(bufferSource.getBuffer(GuiLayers.GUI_CORE), mat, 0.0f, y0, 0.0f, heightY,
                0.024f * pulse, 0.016f * pulse, 0.008f * pulse, 0.006f * pulse, 8, 0xFFFFFF, 0.96f, time * 0.12f);
        emitEllipticalBladeY(bufferSource.getBuffer(GuiLayers.GUI_AURA), mat, 0.0f, y0 - 0.01f, 0.0f, heightY + 0.025f,
                0.044f * pulse, 0.032f * pulse, 0.018f * pulse, 0.013f * pulse, 10, 0x48DCFF, inGui ? 0.82f : 0.76f, -time * 0.22f);
        emitEllipticalBladeY(bufferSource.getBuffer(GuiLayers.GUI_CORE), mat, 0.0f, y0 - 0.02f, 0.0f, heightY + 0.05f,
                0.068f * pulse, 0.048f * pulse, 0.028f * pulse, 0.020f * pulse, 10, 0x8A64FF, inGui ? 0.38f : 0.42f, time * 0.28f);
    }

    private static void emitTaperedBladeZ(VertexConsumer vc, Matrix4f mat, float cx, float cy, float z0, float lengthZ,
                                          float rxBase, float ryBase, float rxTip, float ryTip,
                                          int segs, int rgb, float alpha, float vScroll) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int a = Mth.clamp(Math.round(alpha * 255.0f), 0, 255);
        int aTip = Mth.clamp(Math.round(alpha * 215.0f), 0, 255);
        float z1 = z0 - lengthZ;
        float apexZ = z1 - ryTip * 2.4f;
        for (int i = 0; i < segs; i++) {
            float u0 = i / (float) segs;
            float u1 = (i + 1) / (float) segs;
            float ang0 = (float) (u0 * Math.PI * 2.0);
            float ang1 = (float) (u1 * Math.PI * 2.0);
            float c0 = Mth.cos(ang0), s0 = Mth.sin(ang0);
            float c1 = Mth.cos(ang1), s1 = Mth.sin(ang1);

            vc.addVertex(mat, cx + c0 * rxBase, cy + s0 * ryBase, z0).setUv(u0, vScroll).setColor(r, g, b, a);
            vc.addVertex(mat, cx + c0 * rxTip, cy + s0 * ryTip, z1).setUv(u0, vScroll + 1.0f).setColor(r, g, b, aTip);
            vc.addVertex(mat, cx + c1 * rxTip, cy + s1 * ryTip, z1).setUv(u1, vScroll + 1.0f).setColor(r, g, b, aTip);
            vc.addVertex(mat, cx + c1 * rxBase, cy + s1 * ryBase, z0).setUv(u1, vScroll).setColor(r, g, b, a);

            vc.addVertex(mat, cx + c0 * rxTip, cy + s0 * ryTip, z1).setUv(u0, 0f).setColor(r, g, b, aTip);
            vc.addVertex(mat, cx, cy, apexZ).setUv(0.5f, 1f).setColor(r, g, b, aTip);
            vc.addVertex(mat, cx, cy, apexZ).setUv(0.5f, 1f).setColor(r, g, b, aTip);
            vc.addVertex(mat, cx + c1 * rxTip, cy + s1 * ryTip, z1).setUv(u1, 0f).setColor(r, g, b, aTip);
        }
    }

    private static void emitEllipticalBladeY(VertexConsumer vc, Matrix4f mat, float cx, float y0, float cz, float heightY,
                                             float rxBase, float rzBase, float rxTip, float rzTip,
                                             int segs, int rgb, float alpha, float vScroll) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int a = Mth.clamp(Math.round(alpha * 255.0f), 0, 255);
        int aTip = Mth.clamp(Math.round(alpha * 215.0f), 0, 255);
        float y1 = y0 + heightY;
        float tipY = y1 + rxTip * 2.2f;
        for (int i = 0; i < segs; i++) {
            float u0 = i / (float) segs;
            float u1 = (i + 1) / (float) segs;
            float ang0 = (float) (u0 * Math.PI * 2.0);
            float ang1 = (float) (u1 * Math.PI * 2.0);
            float c0 = Mth.cos(ang0), s0 = Mth.sin(ang0);
            float c1 = Mth.cos(ang1), s1 = Mth.sin(ang1);

            vc.addVertex(mat, cx + c0 * rxBase, y0, cz + s0 * rzBase).setUv(u0, vScroll).setColor(r, g, b, a);
            vc.addVertex(mat, cx + c0 * rxTip, y1, cz + s0 * rzTip).setUv(u0, vScroll + 1.0f).setColor(r, g, b, aTip);
            vc.addVertex(mat, cx + c1 * rxTip, y1, cz + s1 * rzTip).setUv(u1, vScroll + 1.0f).setColor(r, g, b, aTip);
            vc.addVertex(mat, cx + c1 * rxBase, y0, cz + s1 * rzBase).setUv(u1, vScroll).setColor(r, g, b, a);

            vc.addVertex(mat, cx + c0 * rxTip, y1, cz + s0 * rzTip).setUv(u0, 0f).setColor(r, g, b, aTip);
            vc.addVertex(mat, cx, tipY, cz).setUv(0.5f, 1f).setColor(r, g, b, aTip);
            vc.addVertex(mat, cx, tipY, cz).setUv(0.5f, 1f).setColor(r, g, b, aTip);
            vc.addVertex(mat, cx + c1 * rxTip, y1, cz + s1 * rzTip).setUv(u1, 0f).setColor(r, g, b, aTip);
        }
    }

    public static int lightsaberRgbForStack(ItemStack stack) {
        int mode = stack == null || stack.isEmpty() ? 0 : ArsenalGeoItem.getMode(stack, 4);
        return switch (mode) {
            case 1 -> 0x34FF78; // Jedi Emerald
            case 2 -> 0xB84CFF; // Windu Amethyst
            case 3 -> 0xFFD448; // Temple Gold
            default -> 0x3CE8FF; // Skywalker Cyan
        };
    }

    private static void renderLightsaberBlade(PoseStack poseStack, MultiBufferSource bufferSource, GeoBone bone,
                                              ItemStack stack, boolean inGui, float time) {
        CustomData cd = stack.isEmpty() ? null : stack.get(DataComponents.CUSTOM_DATA);
        boolean ignited = cd == null || !cd.copyTag().contains("ArsenalIgnited") || cd.copyTag().getBoolean("ArsenalIgnited");

        int auraRgb = lightsaberRgbForStack(stack);
        float minY = Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        float sumX = 0f, sumZ = 0f;
        int cnt = 0;
        for (GeoCube cube : bone.getCubes()) {
            for (GeoQuad q : cube.quads()) {
                for (GeoVertex v : q.vertices()) {
                    Vector3f p = v.position();
                    if (p.y < minY) minY = p.y;
                    if (p.y > maxY) maxY = p.y;
                    sumX += p.x;
                    sumZ += p.z;
                    cnt++;
                }
            }
        }
        if (cnt == 0) return;
        float cx = sumX / cnt;
        float cz = sumZ / cnt;
        float fullLen = Math.max(0.25f, maxY - minY);
        float len = ignited ? fullLen : 0.045f;
        float pulse = 1.0f + 0.06f * Mth.sin(time * 0.65f);

        RenderType coreLayer = GuiLayers.GUI_CORE;
        RenderType innerLayer = GuiLayers.GUI_AURA;
        RenderType outerLayer = GuiLayers.GUI_CORE;

        Matrix4f mat = poseStack.last().pose();
        emitTaperedCylinder(bufferSource.getBuffer(coreLayer), mat, cx, minY, cz, len,
                0.020f * pulse, 0.012f * pulse, 10, 0xFFFFFF, 1.0f, time * 0.15f);
        if (!ignited) {
            return;
        }
        emitTaperedCylinder(bufferSource.getBuffer(innerLayer), mat, cx, minY - 0.015f, cz, len + 0.03f,
                0.044f * pulse, 0.028f * pulse, 12, auraRgb, inGui ? 0.84f : 0.78f, -time * 0.25f);
        emitTaperedCylinder(bufferSource.getBuffer(outerLayer), mat, cx, minY - 0.03f, cz, len + 0.07f,
                0.070f * pulse, 0.042f * pulse, 12, auraRgb, inGui ? 0.42f : 0.48f, time * 0.35f);
    }

    private static void emitTaperedCylinder(VertexConsumer vc, Matrix4f mat, float cx, float y0, float cz, float height,
                                            float rBottom, float rTop, int segs, int rgb, float alpha, float vScroll) {
        emitEllipticalBladeY(vc, mat, cx, y0, cz, height, rBottom, rBottom, rTop, rTop, segs, rgb, alpha, vScroll);
    }

    private static void renderEnergyCubes(PoseStack poseStack, MultiBufferSource bufferSource, GeoBone bone,
                                          boolean inGui, float time, int coreRgb, int auraRgb, int haloRgb,
                                          float strength, float expand1, float expand2) {
        RenderType coreLayer = GuiLayers.GUI_CORE;
        RenderType auraLayer = GuiLayers.GUI_AURA;
        RenderType haloLayer = GuiLayers.GUI_CORE;
        float pulse = 1.0f + 0.05f * Mth.sin(time * 0.55f);

        for (GeoCube cube : bone.getCubes()) {
            poseStack.pushPose();
            RenderUtil.translateToPivotPoint(poseStack, cube);
            RenderUtil.rotateMatrixAroundCube(poseStack, cube);
            RenderUtil.translateAwayFromPivotPoint(poseStack, cube);

            float cx = 0f, cy = 0f, cz = 0f;
            int n = 0;
            for (GeoQuad q : cube.quads()) {
                for (GeoVertex v : q.vertices()) {
                    cx += v.position().x;
                    cy += v.position().y;
                    cz += v.position().z;
                    n++;
                }
            }
            if (n > 0) {
                cx /= n;
                cy /= n;
                cz /= n;
                Matrix4f mat = poseStack.last().pose();
                emitExpandedCubeQuads(bufferSource.getBuffer(coreLayer), mat, cube, cx, cy, cz, 0.0f, coreRgb, Math.min(1.0f, strength + 0.1f), time * 0.1f);
                emitExpandedCubeQuads(bufferSource.getBuffer(auraLayer), mat, cube, cx, cy, cz, expand1 * pulse, auraRgb, strength * 0.85f, -time * 0.2f);
                emitExpandedCubeQuads(bufferSource.getBuffer(haloLayer), mat, cube, cx, cy, cz, expand2 * pulse, haloRgb, strength * 0.45f, time * 0.3f);
            }
            poseStack.popPose();
        }
    }

    private static void emitExpandedCubeQuads(VertexConsumer vc, Matrix4f mat, GeoCube cube,
                                              float cx, float cy, float cz, float expand, int rgb, float alpha, float scroll) {
        int r = (rgb >> 16) & 0xFF, g = (rgb >> 8) & 0xFF, b = rgb & 0xFF;
        int a = Mth.clamp(Math.round(alpha * 255.0f), 0, 255);
        for (GeoQuad q : cube.quads()) {
            if (q == null || q.vertices() == null || q.vertices().length < 4) continue;
            for (int i = 0; i < 4; i++) {
                Vector3f p = q.vertices()[i].position();
                float dx = p.x - cx, dy = p.y - cy, dz = p.z - cz;
                float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
                float sx = p.x + (len > 1e-5f ? (dx / len) * expand : 0f);
                float sy = p.y + (len > 1e-5f ? (dy / len) * expand : 0f);
                float sz = p.z + (len > 1e-5f ? (dz / len) * expand : 0f);
                float u = (i == 0 || i == 3) ? 0.0f : 1.0f;
                float v = (i < 2) ? scroll : (scroll + 1.0f);
                vc.addVertex(mat, sx, sy, sz).setUv(u, v).setColor(r, g, b, a);
            }
        }
    }
}
