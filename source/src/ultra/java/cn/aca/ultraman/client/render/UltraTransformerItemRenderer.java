package cn.aca.ultraman.client.render;

import cn.aca.ultraman.client.geo.BedrockGeoLoader;
import cn.aca.ultraman.client.geo.BedrockGeoModel;
import cn.aca.ultraman.client.geo.BedrockGeoModel.BonePose;
import cn.aca.ultraman.core.UltraHeroRegistry;
import cn.aca.ultraman.core.UltraHeroSpec;
import cn.aca.ultraman.item.UltraTransformerItem;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.EntityModelSet;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Map;

/**
 * NeoForge 1.21.1 全 19 件圆谷变身器 3D 机械可动渲染器（BEWLR + `aca_ultraman:ultra_suit` PBR Core Shader）：
 * - 支持 GUI 3D 斜侧立体陈列、第一人称左右手（含零镜头接管的右键机械展开与星芒闪光）、第三人称握持、地面掉落物与展示框/传承祭坛；
 * - 贝利亚终极战斗仪（giga_battlenizer）在手持时以全尺寸 3D 长柄战戟比例渲染，在 GUI 槽位内自动等比缩放完整显示上下双叉爪头。
 */
public final class UltraTransformerItemRenderer extends BlockEntityWithoutLevelRenderer {
    private static final ResourceLocation STAR_SPRITE =
            ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/environment/star_sprite.png");

    public static final IClientItemExtensions ITEM_EXTENSIONS = new IClientItemExtensions() {
        private UltraTransformerItemRenderer instance;

        @Override
        public BlockEntityWithoutLevelRenderer getCustomRenderer() {
            if (instance == null) {
                Minecraft mc = Minecraft.getInstance();
                instance = new UltraTransformerItemRenderer(mc.getBlockEntityRenderDispatcher(), mc.getEntityModels());
            }
            return instance;
        }
    };

    public UltraTransformerItemRenderer(BlockEntityRenderDispatcher dispatcher, EntityModelSet entityModels) {
        super(dispatcher, entityModels);
    }

    @Override
    public void renderByItem(
            ItemStack stack,
            ItemDisplayContext displayContext,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            int packedOverlay
    ) {
        if (!(stack.getItem() instanceof UltraTransformerItem transformer)) {
            return;
        }
        UltraHeroSpec spec = UltraHeroRegistry.get(transformer.heroId());
        if (spec == null) return;

        String deviceId = spec.transformerId();
        renderDevice3D(deviceId, spec, displayContext, poseStack, bufferSource, packedLight, packedOverlay, false);
    }

    /**
     * 通用 3D 变身器渲染入口：既供原版物品管线 BEWLR 调用，也供变身瞬间与贝利亚变身态握持终极战斗仪直接调用。
     */
    public static void renderDevice3D(
            String deviceId,
            UltraHeroSpec spec,
            ItemDisplayContext ctx,
            PoseStack poseStack,
            MultiBufferSource bufferSource,
            int packedLight,
            int packedOverlay,
            boolean attachedToUltraHand
    ) {
        ResourceLocation geoLoc = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "geo/item/" + deviceId + ".geo.json");
        ResourceLocation texLoc = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/item/" + deviceId + ".png");
        ResourceLocation specLoc = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/item/" + deviceId + "_specular.png");

        BedrockGeoModel model = BedrockGeoLoader.load(geoLoc);
        if (model == null) return;

        Minecraft mc = Minecraft.getInstance();
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(false);
        float ageTicks = (mc.player != null ? mc.player.tickCount : (System.currentTimeMillis() % 100000L) * 0.02f) + partial;
        float actProg = ClientTransformerAnimManager.getProgress(deviceId);
        boolean isStaff = "giga_battlenizer".equals(deviceId);

        poseStack.pushPose();
        if (!attachedToUltraHand) {
            // 原版 builtin/entity 在进入 BEWLR 前偏移了 (-0.5, -0.5, -0.5)，先移回 (0.5, 0.5, 0.5) 物品块中心
            poseStack.translate(0.5f, 0.5f, 0.5f);
            applyDisplayTransform(deviceId, isStaff, ctx, actProg, ageTicks, poseStack);
        }

        Map<String, BonePose> poses = ClientTransformerAnimManager.buildDeviceBonePoses(deviceId, ageTicks, actProg);

        ShaderInstance suitShader = UltraShaders.ultraSuit();
        if (suitShader != null) {
            if (bufferSource instanceof MultiBufferSource.BufferSource bs) {
                bs.endBatch();
            }
            configureDeviceShader(suitShader, texLoc, specLoc, spec, deviceId, ctx, packedLight, actProg);

            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
            model.renderSuitShader(poseStack, buf, poses);
            MeshData mesh = buf.build();
            if (mesh != null) {
                RenderSystem.enableDepthTest();
                RenderSystem.depthMask(true);
                RenderSystem.disableCull();
                RenderSystem.disableBlend();
                RenderSystem.setShader(UltraShaders::ultraSuit);
                BufferUploader.drawWithShader(mesh);
                RenderSystem.enableCull();
            }
        } else {
            VertexConsumer vc = bufferSource.getBuffer(RenderType.entityCutoutNoCull(texLoc));
            model.render(poseStack, vc, packedLight, packedOverlay, 0xFFFFFFFF, poses, null);
        }

        // 右键机械展开峰值期间叠加特摄核心十字闪光星芒（不遮挡屏幕、不锁镜头！）
        if (actProg > 0.08f && ctx != ItemDisplayContext.GUI) {
            renderHenshinCoreSparkle(deviceId, spec, actProg, ageTicks, poseStack, bufferSource);
        }

        poseStack.popPose();
    }

    private static void applyDisplayTransform(
            String deviceId,
            boolean isStaff,
            ItemDisplayContext ctx,
            float actProg,
            float ageTicks,
            PoseStack pose
    ) {
        switch (ctx) {
            case GUI -> {
                boolean isExtraWide = "z_riser".equals(deviceId);
                boolean isWide = "orb_ring".equals(deviceId) || "ultra_eye".equals(deviceId)
                        || "ultra_zero_eye".equals(deviceId) || "ultra_badge".equals(deviceId)
                        || "esplender".equals(deviceId) || "agulater".equals(deviceId)
                        || "just_lancer".equals(deviceId) || "evoltruster".equals(deviceId)
                        || "max_spark".equals(deviceId) || "knight_brace".equals(deviceId);
                float sc = isStaff ? 0.39f : (isExtraWide ? 0.60f : (isWide ? 0.66f : 0.84f));
                pose.scale(sc, sc, sc);
                pose.mulPose(Axis.XP.rotationDegrees(16f));
                pose.mulPose(Axis.YP.rotationDegrees(162f));
                pose.mulPose(Axis.ZP.rotationDegrees(isStaff ? -26f : -10f));
                pose.translate(0.0f, isStaff ? -0.50f : -0.52f, 0.0f);
            }
            case FIRST_PERSON_RIGHT_HAND, FIRST_PERSON_LEFT_HAND -> {
                boolean right = (ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND);
                float side = right ? 1.0f : -1.0f;
                float gripY = deviceGripY(deviceId);
                ClientTransformerAnimManager.applyFirstPersonRaise(deviceId, actProg, right, pose);
                if (isStaff) {
                    // 两头粗千兆格斗仪：第一人称适度拉远并居中细黑握杆，完整呈现上下两端粗壮长方黑曜重锤！
                    float sc = 0.46f;
                    pose.translate(-side * 0.05f, 0.44f, -0.18f);
                    pose.mulPose(Axis.ZP.rotationDegrees(side * 12f));
                    pose.mulPose(Axis.YP.rotationDegrees(180f + side * 16f));
                    pose.mulPose(Axis.XP.rotationDegrees(6f));
                    pose.scale(sc, sc, sc);
                    pose.translate(0.0f, -gripY, 0.0f);
                } else {
                    boolean isWide = "z_riser".equals(deviceId) || "orb_ring".equals(deviceId)
                            || "ultra_eye".equals(deviceId) || "ultra_zero_eye".equals(deviceId)
                            || "esplender".equals(deviceId) || "agulater".equals(deviceId)
                            || "just_lancer".equals(deviceId) || "evoltruster".equals(deviceId)
                            || "max_spark".equals(deviceId) || "knight_brace".equals(deviceId);
                    float sc = isWide ? 0.62f : 0.72f;
                    pose.translate(-side * 0.04f, 0.12f, -0.08f);
                    pose.mulPose(Axis.YP.rotationDegrees(180f + side * 14f));
                    pose.mulPose(Axis.XP.rotationDegrees(6f));
                    pose.scale(sc, sc, sc);
                    pose.translate(0.0f, -gripY, 0.0f);
                }
            }
            case THIRD_PERSON_RIGHT_HAND, THIRD_PERSON_LEFT_HAND -> {
                boolean right = (ctx == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND);
                float side = right ? 1.0f : -1.0f;
                float gripY = deviceGripY(deviceId);
                boolean isEmblem = "ultra_badge".equals(deviceId) || "beam_flasher".equals(deviceId)
                        || "esplender".equals(deviceId) || "mebius_brace".equals(deviceId)
                        || "titus_badge".equals(deviceId) || "agulater".equals(deviceId)
                        || "just_lancer".equals(deviceId) || "max_spark".equals(deviceId)
                        || "knight_brace".equals(deviceId);
                if (isStaff) {
                    // 第三人称单手紧握中段细黑圆棍中心（y=8.0u），上下两端重锤对称伸展！
                    float sc = 0.96f;
                    pose.translate(0.0f, 0.02f, -0.02f);
                    pose.mulPose(Axis.YP.rotationDegrees(180f + side * 6f));
                    pose.mulPose(Axis.XP.rotationDegrees(14f));
                    pose.scale(sc, sc, sc);
                    pose.translate(0.0f, -gripY, 0.0f);
                } else if (isEmblem) {
                    // 徽章 / 星章 / 蓝宝锥 / 护腕：掌心托持正面朝前展示立体造型
                    float sc = 0.68f;
                    pose.translate(0.0f, 0.04f, -0.06f);
                    pose.mulPose(Axis.YP.rotationDegrees(180f + side * 8f));
                    pose.mulPose(Axis.XP.rotationDegrees(58f));
                    pose.scale(sc, sc, sc);
                    pose.translate(0.0f, -gripY, 0.0f);
                } else {
                    float sc = 0.74f;
                    pose.translate(0.0f, 0.02f, -0.04f);
                    pose.mulPose(Axis.YP.rotationDegrees(180f + side * 6f));
                    pose.mulPose(Axis.XP.rotationDegrees(14f));
                    pose.scale(sc, sc, sc);
                    pose.translate(0.0f, -gripY, 0.0f);
                }
            }
            case GROUND -> {
                float sc = isStaff ? 0.44f : 0.62f;
                pose.translate(0.0f, -0.18f + 0.04f * Mth.sin(ageTicks * 0.09f), 0.0f);
                pose.scale(sc, sc, sc);
                pose.mulPose(Axis.YP.rotationDegrees((ageTicks * 1.8f) % 360f));
                pose.translate(0.0f, -0.50f, 0.0f);
            }
            case FIXED -> {
                float sc = isStaff ? 0.44f : 0.84f;
                pose.scale(sc, sc, sc);
                pose.translate(0.0f, -0.50f, 0.0f);
            }
            default -> {
                float sc = isStaff ? 0.56f : 0.80f;
                pose.scale(sc, sc, sc);
                pose.mulPose(Axis.YP.rotationDegrees(180f));
                pose.translate(0.0f, -0.50f, 0.0f);
            }
        }
    }

    private static float deviceGripY(String deviceId) {
        return switch (deviceId) {
            case "giga_battlenizer" -> 8.0f / 16f;
            case "ultra_badge" -> 5.0f / 16f;
            case "beam_flasher" -> 5.8f / 16f;
            case "esplender" -> 6.4f / 16f;
            case "reflasher" -> 5.2f / 16f;
            case "agulater" -> 6.2f / 16f;
            case "cosmo_pluck" -> 4.4f / 16f;
            case "just_lancer" -> 5.8f / 16f;
            case "evoltruster" -> 5.4f / 16f;
            case "max_spark" -> 6.2f / 16f;
            case "knight_brace" -> 6.4f / 16f;
            case "mebius_brace", "titus_badge" -> 6.8f / 16f;
            case "ultra_eye", "ultra_zero_eye" -> 7.8f / 16f;
            default -> 3.8f / 16f;
        };
    }

    private static void configureDeviceShader(
            ShaderInstance shader,
            ResourceLocation texLoc,
            ResourceLocation specLoc,
            UltraHeroSpec spec,
            String deviceId,
            ItemDisplayContext ctx,
            int packedLight,
            float actProg
    ) {
        RenderSystem.setShaderTexture(0, texLoc);
        RenderSystem.setShaderTexture(1, specLoc);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);

        boolean studioMode = (ctx == ItemDisplayContext.GUI
                || ctx == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND
                || ctx == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                || ctx == ItemDisplayContext.FIXED);
        float blockBright = LightTexture.block(packedLight) / 15.0f;
        float skyBright = LightTexture.sky(packedLight) / 15.0f;
        shader.safeGetUniform("SuitEnvLight").set(skyBright, blockBright, 0.0f, studioMode ? 1.0f : 0.35f);

        Vector3f lightDir = new Vector3f(-0.34f, 0.62f, 0.71f).normalize();
        shader.safeGetUniform("SuitLightDir").set(lightDir.x, lightDir.y, lightDir.z);

        int accent = spec.defaultForm().beam().outerColor();
        float ar = ((accent >>> 16) & 0xFF) / 255.0f;
        float ag = ((accent >>> 8) & 0xFF) / 255.0f;
        float ab = (accent & 0xFF) / 255.0f;

        float deploy = ClientTransformerAnimManager.mechanicalDeployCurve(actProg);
        boolean restrainedHighlight = usesRestrainedV20Highlight(deviceId);
        float rr = Mth.lerp(deploy, 0.72f, Mth.lerp(0.65f, 1.0f, ar));
        float rg = Mth.lerp(deploy, 0.88f, Mth.lerp(0.65f, 1.0f, ag));
        float rb = Mth.lerp(deploy, 1.00f, Mth.lerp(0.65f, 1.0f, ab));
        float rimAlpha = restrainedHighlight ? 0.62f + 0.18f * deploy : 0.74f + 0.24f * deploy;
        shader.safeGetUniform("SuitRimColor").set(rr, rg, rb, rimAlpha);

        // 利用 SuitChestPos 漫射场在右键机械展开时为金属机身镀上一层柔和核心神光！
        float spillStrength = restrainedHighlight ? 0.28f : 0.72f;
        float spillRadius = restrainedHighlight ? 0.58f : 0.85f;
        shader.safeGetUniform("SuitTimerAlert").set(ar, ag, ab, deploy * spillStrength);
        shader.safeGetUniform("SuitChestPos").set(0.0f, 0.0f, -0.6f, spillRadius);
    }

    private static boolean usesRestrainedV20Highlight(String deviceId) {
        return "reflasher".equals(deviceId)
                || "agulater".equals(deviceId)
                || "cosmo_pluck".equals(deviceId)
                || "just_lancer".equals(deviceId)
                || "evoltruster".equals(deviceId)
                || "max_spark".equals(deviceId)
                || "knight_brace".equals(deviceId);
    }

    private static void renderHenshinCoreSparkle(
            String deviceId,
            UltraHeroSpec spec,
            float actProg,
            float ageTicks,
            PoseStack pose,
            MultiBufferSource buffers
    ) {
        float deploy = ClientTransformerAnimManager.mechanicalDeployCurve(actProg);
        if (deploy <= 0.05f) return;

        float cy = switch (deviceId) {
            case "beta_capsule" -> 13.5f / 16f;
            case "sparklence" -> 12.6f / 16f;
            case "reflasher" -> 11.6f / 16f;
            case "cosmo_pluck" -> 12.4f / 16f;
            case "just_lancer" -> 8.2f / 16f;
            case "evoltruster" -> 8.9f / 16f;
            case "max_spark" -> 7.2f / 16f;
            case "knight_brace" -> 6.8f / 16f;
            case "orb_ring" -> 11.2f / 16f;
            case "giga_battlenizer" -> 21.0f / 16f;
            default -> 8.5f / 16f;
        };

        pose.pushPose();
        pose.translate(0.0f, cy, -0.10f);
        pose.mulPose(Axis.ZP.rotationDegrees(ageTicks * 14f));

        int col = spec.defaultForm().beam().outerColor();
        int r = (col >>> 16) & 0xFF;
        int g = (col >>> 8) & 0xFF;
        int b = col & 0xFF;
        int alpha = (int) Mth.clamp(145 * deploy, 0, 175);
        float rad = (0.065f + 0.075f * deploy) * (0.86f + 0.14f * Mth.sin(ageTicks * 1.6f));

        VertexConsumer vc = buffers.getBuffer(UltraBeamRenderer.additiveBeam(STAR_SPRITE));
        Matrix4f mat = pose.last().pose();
        vc.addVertex(mat, -rad, -rad, 0f).setColor(r, g, b, alpha).setUv(0f, 0f).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat,  rad, -rad, 0f).setColor(r, g, b, alpha).setUv(1f, 0f).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat,  rad,  rad, 0f).setColor(r, g, b, alpha).setUv(1f, 1f).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat, -rad,  rad, 0f).setColor(r, g, b, alpha).setUv(0f, 1f).setLight(LightTexture.FULL_BRIGHT);
        pose.popPose();
    }
}
