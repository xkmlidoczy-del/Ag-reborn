package cn.aca.ultraman.client.render;

import cn.aca.ultraman.attachment.UltraAttachments;
import cn.aca.ultraman.attachment.UltraAttachments.UltraPlayerState;
import cn.aca.ultraman.client.geo.BedrockGeoLoader;
import cn.aca.ultraman.client.geo.BedrockGeoModel;
import cn.aca.ultraman.client.geo.BedrockGeoModel.BonePose;
import cn.aca.ultraman.client.geo.TokusatsuChoreography;
import cn.aca.ultraman.core.UltraHeroRegistry;
import cn.aca.ultraman.core.UltraHeroSpec;
import cn.aca.ultraman.core.UltraHeroSpec.CombatStyle;
import cn.aca.ultraman.item.UltraTransformerItem;
import cn.aca.ultraman.world.CosmicTransitionMath;
import cn.aca.ultraman.world.SpaceTravelManager;
import cn.aca.ultraman.world.UltraDimensions;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.client.event.RenderArmEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLivingEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL11;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * V19.0 电影级奥特曼双 Pass 周身气场渲染 + 四大流派空手连续 QTE 动作、特摄爆发疾跑与 3 档超光速红球激波渲染引擎：
 * 1. 双 Pass 本体与周身渲染（`ultra_suit` 线性 HDR AgX + `ultra_aura` GL_FRONT 纯外轮廓软光晕 + 4 级 GL_RGBA16F HDR Bloom）；
 * 2. 四大流派 × 6 式空手连续衔接 QTE 动作（第一人称双臂 + 第三人称 15 骨骼全身特摄律动 + 黄金 QTE 金青双音爆环 + 360° 刚力震踏环 + 原版挥手无缝兜底）；
 * 3. 四大流派特摄爆发疾跑动作（55ms 阻尼平滑前倾压重心、急转倾侧 Roll、第一人称交替破风摆拳、疾风流超音速气动拉丝流光）；
 * 4. 3 档超光速超级红球（12.5x 白金流火等离子长彗尾 + 双层黄金马赫激波锥）。
 */
public final class UltraPlayerMorphRenderer {
    private static final ResourceLocation WHITE_TEX = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/entity/fx/beam_core.png");
    private static final ResourceLocation STAR_SPRITE = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/environment/star_sprite.png");

    private static final Map<Integer, ClientRigSmoother> RIG_SMOOTHERS = new ConcurrentHashMap<>();

    private UltraPlayerMorphRenderer() {}

    private static final class ClientRigSmoother {
        long lastNanos = 0L;
        int lastAction = UltraPlayerState.ACTION_NONE;
        float beamFlashBoost = 0.0f;
        float bankRollDeg = 0.0f;
        float sprintWeight = 0.0f;
        double lastRenderX = Double.NaN;
        double lastRenderZ = Double.NaN;
        float gaitPhaseRad = 0.0f;
        float gaitAmp = 0.0f;
        float smoothSpeedBps = 0.0f;
        final Map<String, BonePose> current = new HashMap<>();

        void updateTimersAndSprint(
                boolean sprintingOnGround,
                boolean grounded,
                double renderX,
                double renderZ,
                float entityScale,
                float fallbackSpeed,
                float targetRoll,
                int actionState
        ) {
            long now = net.minecraft.Util.getNanos();
            float dt = (lastNanos == 0L) ? 0.016f : (now - lastNanos) * 1.0e-9f;
            lastNanos = now;

            if (dt > 0.25f) {
                current.clear();
                lastAction = actionState;
                bankRollDeg = targetRoll;
                sprintWeight = sprintingOnGround ? 1.0f : 0.0f;
                lastRenderX = renderX;
                lastRenderZ = renderZ;
                gaitAmp = fallbackSpeed;
                smoothSpeedBps = 0.0f;
                return;
            }
            dt = Mth.clamp(dt, 0.001f, 0.10f);
            bankRollDeg = Mth.lerp(1.0f - (float) Math.exp(-dt / 0.085f), bankRollDeg, targetRoll);

            double ds = 0.0;
            if (!Double.isNaN(lastRenderX)) {
                double dx = renderX - lastRenderX;
                double dz = renderZ - lastRenderZ;
                double step = Math.hypot(dx, dz);
                if (step < 8.0) {
                    ds = step;
                }
            }
            lastRenderX = renderX;
            lastRenderZ = renderZ;

            float instSpeedBps = (float) (ds / dt);
            smoothSpeedBps = Mth.lerp(1.0f - (float) Math.exp(-dt / 0.075f), smoothSpeedBps, instSpeedBps);
            boolean movingSprint = sprintingOnGround && (smoothSpeedBps > 0.70f || fallbackSpeed > 0.12f);
            float sprintAlpha = 1.0f - (float) Math.exp(-dt / 0.050f);
            sprintWeight = Mth.lerp(sprintAlpha, sprintWeight, movingSprint ? 1.0f : 0.0f);

            if (grounded && ds > 1.0e-5) {
                float walkCycle = TokusatsuChoreography.computePhysicalStrideCycleDistance(entityScale, false);
                float sprintCycle = TokusatsuChoreography.computePhysicalStrideCycleDistance(entityScale, true);
                float cycleDist = Mth.lerp(sprintWeight, walkCycle, sprintCycle);
                float dPhase = (float) ((ds / cycleDist) * (Math.PI * 2.0));
                gaitPhaseRad = (gaitPhaseRad + dPhase) % (float) (Math.PI * 2.0);
            }

            float normAmp = grounded ? Mth.clamp(smoothSpeedBps / Math.max(2.6f, 1.15f * entityScale), 0.0f, 1.08f) : 0.0f;
            float targetAmp = grounded ? Math.max(normAmp, Math.min(1.0f, fallbackSpeed) * 0.45f) : 0.0f;
            float ampAlpha = 1.0f - (float) Math.exp(-dt / 0.070f);
            gaitAmp = Mth.lerp(ampAlpha, gaitAmp, targetAmp);

            if (actionState == UltraPlayerState.ACTION_BEAM && lastAction != UltraPlayerState.ACTION_BEAM) {
                beamFlashBoost = 1.0f;
            } else {
                beamFlashBoost = Math.max(0.0f, beamFlashBoost - dt * 2.2f);
            }
            lastAction = actionState;
            this.lastDt = dt;
        }

        float lastDt = 0.016f;

        Map<String, BonePose> stepPoses(Map<String, BonePose> targets, int actionState) {
            if (current.isEmpty()) {
                current.putAll(targets);
                return new HashMap<>(current);
            }
            // QTE 空手连招采用极高响应 18ms 阻尼常数；疾跑态使用 22ms 紧跟真实跨步频次消除滞后；光线导引 24ms；待机/漫步 72ms
            float tau = UltraPlayerState.isQteComboAction(actionState) ? 0.018f
                    : ((actionState != UltraPlayerState.ACTION_NONE) ? 0.024f
                    : (sprintWeight > 0.45f ? 0.022f : (sprintWeight > 0.10f ? 0.045f : 0.074f)));
            float alpha = 1.0f - (float) Math.exp(-lastDt / tau);

            Map<String, BonePose> merged = new HashMap<>();
            java.util.Set<String> keys = new java.util.HashSet<>(current.keySet());
            keys.addAll(targets.keySet());

            BonePose zero = BonePose.rot(0f, 0f, 0f);
            for (String bone : keys) {
                BonePose prev = current.getOrDefault(bone, zero);
                BonePose tgt = targets.getOrDefault(bone, zero);
                if ("head_crest".equals(bone) && (tgt.scale() <= 0.01f || prev.scale() <= 0.01f)) {
                    merged.put(bone, tgt);
                    continue;
                }
                float rx = Mth.rotLerp(alpha, prev.rxDeg(), tgt.rxDeg());
                float ry = Mth.rotLerp(alpha, prev.ryDeg(), tgt.ryDeg());
                float rz = Mth.rotLerp(alpha, prev.rzDeg(), tgt.rzDeg());
                float tx = Mth.lerp(alpha, prev.tx(), tgt.tx());
                float ty = Mth.lerp(alpha, prev.ty(), tgt.ty());
                float tz = Mth.lerp(alpha, prev.tz(), tgt.tz());
                float sc = Mth.lerp(alpha, prev.scale(), tgt.scale());
                if (Math.abs(rx) < 0.02f && Math.abs(ry) < 0.02f && Math.abs(rz) < 0.02f
                        && Math.abs(tx) < 0.01f && Math.abs(ty) < 0.01f && Math.abs(tz) < 0.01f
                        && Math.abs(sc - 1.0f) < 0.002f) {
                    if (targets.containsKey(bone)) {
                        merged.put(bone, tgt);
                    }
                } else {
                    merged.put(bone, new BonePose(rx, ry, rz, tx, ty, tz, sc));
                }
            }
            current.clear();
            current.putAll(merged);
            return merged;
        }
    }

    /**
     * V19.0 相机纯净坐标系第一人称奥特曼双臂渲染（RenderHandEvent 切入，规避原版 renderPlayerArm +3.6m/+3.5m 偏移并同时呈现左右双臂格斗架势）：
     * - 支持空手待机双臂护架、四大流派特摄爆发疾跑交替破风摆臂、四大流派 × 6 式空手连续 QTE 出招与第一人称破空光刃弧！
     */
    public static void onRenderHand(RenderHandEvent event) {
        Minecraft mc = Minecraft.getInstance();
        AbstractClientPlayer player = mc.player;
        if (player == null) return;
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        if (!state.isTransformed()) return;

        if (state.travelSphere() || player.level().dimension().equals(UltraDimensions.DEEP_SPACE)) {
            event.setCanceled(true);
            return;
        }

        int act = state.actionState();
        boolean activeMartialPose = UltraPlayerState.isQteComboAction(act)
                || act == UltraPlayerState.ACTION_BEAM
                || act == UltraPlayerState.ACTION_SHIELD
                || act == UltraPlayerState.ACTION_MELEE_1
                || act == UltraPlayerState.ACTION_MELEE_2
                || act == UltraPlayerState.ACTION_SPECIAL;
        boolean renderDualUltraArms = activeMartialPose || event.getItemStack().isEmpty();

        if (event.getHand() == InteractionHand.OFF_HAND) {
            if (renderDualUltraArms || player.getMainHandItem().isEmpty()) {
                event.setCanceled(true);
            }
            return;
        }
        if (!renderDualUltraArms) {
            return;
        }

        UltraHeroSpec.UltraFormSpec form = state.activeForm();
        if (form == null) return;
        BedrockGeoModel model = BedrockGeoLoader.load(form.modelLoc());
        if (model == null) return;

        event.setCanceled(true);
        MultiBufferSource buffers = event.getMultiBufferSource();
        float partial = event.getPartialTick();
        int packedLight = event.getPackedLight();

        if (buffers instanceof MultiBufferSource.BufferSource bs) {
            bs.endBatch();
        }

        // 在显式相机纯净坐标系（ModelView = Identity）下绘制左右 3D Bedrock 双臂与破空光刃弧，避免被 RenderItemInHand 相机逆矩阵误抵消
        var mvStack = RenderSystem.getModelViewStack();
        mvStack.pushMatrix();
        mvStack.identity();
        RenderSystem.applyModelViewMatrix();
        try {
            PoseStack camPose = new PoseStack();
            renderFirstPersonSingleArm(camPose, buffers, packedLight, player, state, form, model, partial, false);
            renderFirstPersonSingleArm(camPose, buffers, packedLight, player, state, form, model, partial, true);

            if (UltraPlayerState.isQteComboAction(act)) {
                int totalDur = UltraPlayerState.actionTotalDuration(act);
                float prog = Mth.clamp(1.0f - ((state.actionTicks() - partial) / (float) totalDur), 0.0f, 1.0f);
                float fade = Mth.sin(prog * (float) Math.PI);
                if (fade > 0.06f) {
                    CombatStyle style = form.special().combatStyle();
                    int outer = (style == CombatStyle.DARK_HALBERD) ? 0xFFE61E48 : form.special().outerColor();
                    int r = (outer >>> 16) & 0xFF;
                    int g = (outer >>> 8) & 0xFF;
                    int b = outer & 0xFF;
                    camPose.pushPose();
                    camPose.translate(0.0f, -0.02f, -1.12f);
                    float tilt = (act == UltraPlayerState.ACTION_QTE_1) ? -22f
                            : ((act == UltraPlayerState.ACTION_QTE_2 || act == UltraPlayerState.ACTION_QTE_SPRINT) ? 18f : 32f);
                    camPose.mulPose(Axis.ZP.rotationDegrees(tilt));
                    camPose.mulPose(Axis.XP.rotationDegrees(54f));
                    camPose.mulPose(Axis.YP.rotationDegrees(-26f + prog * 56f));
                    RenderSystem.enableDepthTest();
                    RenderSystem.depthMask(false);
                    RenderSystem.disableCull();
                    RenderSystem.enableBlend();
                    RenderSystem.blendFuncSeparate(
                            GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                            GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE
                    );
                    RenderSystem.setShaderTexture(0, WHITE_TEX);
                    RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
                    BufferBuilder slashBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX_LIGHTMAP);
                    drawSweptCrescentArc(camPose.last().pose(), slashBuf, 0.24f, 0.44f, 1.65f, r, g, b, (int) (185 * fade));
                    if (act == UltraPlayerState.ACTION_QTE_4 && style == CombatStyle.AGILE_BLADE) {
                        camPose.mulPose(Axis.ZP.rotationDegrees(-64f));
                        drawSweptCrescentArc(camPose.last().pose(), slashBuf, 0.24f, 0.44f, 1.65f, r, g, b, (int) (185 * fade));
                    }
                    MeshData slashMesh = slashBuf.build();
                    if (slashMesh != null) {
                        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorTexLightmapShader);
                        BufferUploader.drawWithShader(slashMesh);
                    }
                    RenderSystem.depthMask(true);
                    RenderSystem.enableCull();
                    RenderSystem.defaultBlendFunc();
                    RenderSystem.disableBlend();
                    camPose.popPose();
                }
            }
        } finally {
            mvStack.popMatrix();
            RenderSystem.applyModelViewMatrix();
        }
    }

    private static void renderFirstPersonSingleArm(
            PoseStack pose,
            MultiBufferSource buffers,
            int packedLight,
            AbstractClientPlayer player,
            UltraPlayerState state,
            UltraHeroSpec.UltraFormSpec form,
            BedrockGeoModel model,
            float partial,
            boolean isRight
    ) {
        String boneName = isRight ? "arm_r" : "arm_l";
        String foreBone = isRight ? "forearm_r" : "forearm_l";
        float side = isRight ? 1.0f : -1.0f;
        CombatStyle style = form.special().combatStyle();
        int act = state.actionState();
        float attackAnim = player.getAttackAnim(partial);

        pose.pushPose();
        Map<String, BonePose> fpPoses = new HashMap<>();

        if (act == UltraPlayerState.ACTION_BEAM) {
            pose.translate(side * 0.34f, -0.30f, -0.22f);
            pose.scale(1.32f, 1.32f, 1.32f);
            pose.mulPose(Axis.YP.rotationDegrees(side * 22f));
            pose.mulPose(Axis.XP.rotationDegrees(isRight ? 92f : 74f));
            pose.mulPose(Axis.ZP.rotationDegrees(isRight ? -6f : 68f));
            fpPoses.put(foreBone, BonePose.rot(18f, 0f, 0f));
            applySplayedPalm(fpPoses, !isRight);
        } else if (act == UltraPlayerState.ACTION_SHIELD) {
            pose.translate(side * 0.38f, -0.28f, -0.22f);
            pose.scale(1.32f, 1.32f, 1.32f);
            pose.mulPose(Axis.YP.rotationDegrees(side * 16f));
            pose.mulPose(Axis.XP.rotationDegrees(86f));
            fpPoses.put(foreBone, BonePose.rot(20f, 0f, 0f));
            applySplayedPalm(fpPoses, !isRight);
        } else if (UltraPlayerState.isQteComboAction(act)) {
            int totalDur = UltraPlayerState.actionTotalDuration(act);
            float prog = Mth.clamp(1.0f - ((state.actionTicks() - partial) / (float) totalDur), 0.0f, 1.0f);
            float punch = Mth.sin(Mth.clamp(prog / 0.78f, 0.0f, 1.0f) * (float) Math.PI);
            applyFirstPersonQteArmTransform(pose, fpPoses, foreBone, style, act, isRight, side, prog, punch);
        } else if (act == UltraPlayerState.ACTION_MELEE_1 || act == UltraPlayerState.ACTION_SPECIAL) {
            float thrust = isRight ? -0.26f : 0.04f;
            pose.translate(side * (0.44f - (isRight ? 0.14f : 0f)), -0.32f + (isRight ? 0.10f : -0.04f), -0.18f + thrust);
            pose.scale(1.34f, 1.34f, 1.34f);
            pose.mulPose(Axis.YP.rotationDegrees(side * (isRight ? 24f : 16f)));
            pose.mulPose(Axis.XP.rotationDegrees(isRight ? 92f : 74f));
            fpPoses.put(foreBone, BonePose.rot(isRight ? 12f : 28f, 0f, 0f));
            applyClenchedFist(fpPoses, !isRight, 1.0f);
        } else if (attackAnim > 0.01f) {
            float swing = Mth.sin(Mth.sqrt(attackAnim) * (float) Math.PI);
            float thrust = isRight ? (-0.28f * swing) : (0.05f * swing);
            pose.translate(side * (0.46f - (isRight ? 0.14f * swing : 0f)), -0.36f + (isRight ? 0.12f * swing : 0f), -0.18f + thrust);
            pose.scale(1.34f, 1.34f, 1.34f);
            pose.mulPose(Axis.YP.rotationDegrees(side * (18f + (isRight ? 10f * swing : 0f))));
            pose.mulPose(Axis.XP.rotationDegrees(78f + (isRight ? 16f * swing : -4f * swing)));
            fpPoses.put(foreBone, BonePose.rot(24f - (isRight ? 14f * swing : 0f), 0f, 0f));
            if (style == CombatStyle.AGILE_BLADE) applyKnifeHand(fpPoses, !isRight);
            else applyClenchedFist(fpPoses, !isRight, 0.96f);
        } else if (player.isSprinting() && !player.getAbilities().flying) {
            float phase = player.walkAnimation.position(partial) * 0.78f;
            float pump = Mth.cos(phase) * side;
            pose.translate(side * 0.46f, -0.36f + Math.max(0f, pump) * 0.12f, -0.18f - pump * 0.18f);
            pose.scale(1.34f, 1.34f, 1.34f);
            pose.mulPose(Axis.YP.rotationDegrees(side * (18f + pump * 6f)));
            pose.mulPose(Axis.XP.rotationDegrees(78f + pump * 16f));
            fpPoses.put(foreBone, BonePose.rot(28f + Math.max(0f, pump) * 10f, 0f, 0f));
            if (style == CombatStyle.AGILE_BLADE) applyKnifeHand(fpPoses, !isRight);
            else if (style == CombatStyle.DARK_HALBERD) applySplayedPalm(fpPoses, !isRight);
            else applyClenchedFist(fpPoses, !isRight, 0.98f);
        } else {
            // 第一人称空手特摄格斗待机双臂护架
            pose.translate(side * 0.70f, -0.58f, -0.34f);
            pose.scale(0.74f, 0.74f, 0.74f);
            pose.mulPose(Axis.YP.rotationDegrees(side * 8f));
            pose.mulPose(Axis.XP.rotationDegrees(72f));
            fpPoses.put(foreBone, BonePose.rot(26f, 0f, 0f));
            if (style == CombatStyle.AGILE_BLADE) applyKnifeHand(fpPoses, !isRight);
            else if (style == CombatStyle.DARK_HALBERD) applySplayedPalm(fpPoses, !isRight);
            else applyClenchedFist(fpPoses, !isRight, 0.92f);
        }

        ShaderInstance suitShader = UltraShaders.ultraSuit();
        if (suitShader != null && player.level() instanceof ClientLevel clientLevel) {
            configureSuitShaderUniforms(suitShader, clientLevel, player, state, form, packedLight, partial, pose, 1.0f, true);
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
            model.renderSingleBoneSuitShader(boneName, pose, buf, fpPoses);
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

            ShaderInstance auraShader = UltraShaders.ultraAura();
            if (auraShader != null) {
                configureAuraShaderUniforms(auraShader, player, state, form, partial, 0.72f);
                BufferBuilder auraBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
                model.renderSingleBoneAuraShell(boneName, pose, auraBuf, fpPoses);
                MeshData auraMesh = auraBuf.build();
                if (auraMesh != null) {
                    RenderSystem.enableDepthTest();
                    RenderSystem.depthMask(false);
                    RenderSystem.enableCull();
                    GL11.glCullFace(GL11.GL_FRONT);
                    RenderSystem.enableBlend();
                    RenderSystem.blendFuncSeparate(
                            GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                            GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE
                    );
                    try {
                        RenderSystem.setShader(UltraShaders::ultraAura);
                        BufferUploader.drawWithShader(auraMesh);
                    } finally {
                        GL11.glCullFace(GL11.GL_BACK);
                        RenderSystem.depthMask(true);
                        RenderSystem.defaultBlendFunc();
                        RenderSystem.disableBlend();
                    }
                }
            }
        } else {
            VertexConsumer baseVc = buffers.getBuffer(RenderType.entityCutoutNoCull(form.textureLoc()));
            model.renderSingleBone(boneName, pose, baseVc, packedLight, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            VertexConsumer glowVc = buffers.getBuffer(RenderType.eyes(form.glowLoc()));
            model.renderSingleBone(boneName, pose, glowVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF);
            if (buffers instanceof MultiBufferSource.BufferSource bs) {
                bs.endBatch();
            }
        }
        pose.popPose();
    }

    public static void onRenderArm(RenderArmEvent event) {
        AbstractClientPlayer player = event.getPlayer();
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        if (state.isTransformed()) {
            // 第一人称双臂已统一由 onRenderHand 在相机纯净空间绘制，取消原版单手皮肤渲染
            event.setCanceled(true);
        }
    }

    private static void applyFirstPersonQteArmTransform(
            PoseStack pose,
            Map<String, BonePose> fpPoses,
            String foreBone,
            CombatStyle style,
            int act,
            boolean isRight,
            float side,
            float prog,
            float punch
    ) {
        pose.scale(0.72f, 0.72f, 0.72f);
        switch (act) {
            case UltraPlayerState.ACTION_QTE_1 -> {
                boolean activeArm = (style == CombatStyle.DARK_HALBERD) ? isRight : !isRight;
                float thrust = activeArm ? (-0.26f * punch) : 0.02f;
                float inward = activeArm ? (-side * 0.14f * punch) : 0.0f;
                pose.translate(side * 0.72f + inward, -0.56f + (activeArm ? 0.10f * punch : -0.04f), -0.36f + thrust);
                pose.mulPose(Axis.YP.rotationDegrees(side * (activeArm ? (14f + 8f * punch) : 6f)));
                pose.mulPose(Axis.XP.rotationDegrees(activeArm ? (82f + 10f * punch) : 70f));
                pose.mulPose(Axis.ZP.rotationDegrees(side * (activeArm ? -12f * punch : -4f)));
                fpPoses.put(foreBone, BonePose.rot(activeArm ? (18f - 10f * punch) : 28f, 0f, 0f));
                if (style == CombatStyle.AGILE_BLADE) applyKnifeHand(fpPoses, !isRight);
                else if (style == CombatStyle.DARK_HALBERD) applySplayedPalm(fpPoses, !isRight);
                else applyClenchedFist(fpPoses, !isRight, 1.0f);
            }
            case UltraPlayerState.ACTION_QTE_2, UltraPlayerState.ACTION_QTE_SPRINT -> {
                boolean bothArms = (style == CombatStyle.POWERHOUSE || style == CombatStyle.AGILE_BLADE);
                boolean activeArm = isRight || bothArms;
                float sweep = Mth.lerp(Mth.clamp(prog / 0.75f, 0.0f, 1.0f), 0.75f, -0.75f) * punch;
                pose.translate(
                        side * (0.72f - (activeArm ? 0.12f * punch : 0f)) + (isRight ? sweep * 0.06f : -sweep * 0.04f),
                        -0.56f + (activeArm ? 0.10f * punch : -0.03f),
                        -0.36f - (activeArm ? 0.22f * punch : 0.0f)
                );
                pose.mulPose(Axis.YP.rotationDegrees(side * (activeArm ? (12f + 10f * punch) : 6f)));
                pose.mulPose(Axis.XP.rotationDegrees(activeArm ? (84f + 8f * punch) : 70f));
                pose.mulPose(Axis.ZP.rotationDegrees(side * (activeArm ? -18f * punch : -4f)));
                fpPoses.put(foreBone, BonePose.rot(activeArm ? 16f : 28f, 0f, 0f));
                if (style == CombatStyle.POWERHOUSE) applyClenchedFist(fpPoses, !isRight, 1.0f);
                else if (style == CombatStyle.DARK_HALBERD) applySplayedPalm(fpPoses, !isRight);
                else applyKnifeHand(fpPoses, !isRight);
            }
            case UltraPlayerState.ACTION_QTE_3 -> {
                float twist = (isRight ? 1f : -1f) * punch;
                pose.translate(side * 0.70f - twist * 0.06f, -0.58f + 0.07f * punch, -0.36f - 0.14f * punch);
                pose.mulPose(Axis.YP.rotationDegrees(side * (10f + 6f * punch)));
                pose.mulPose(Axis.XP.rotationDegrees(78f + 8f * punch));
                pose.mulPose(Axis.ZP.rotationDegrees(side * -14f * punch));
                fpPoses.put(foreBone, BonePose.rot(24f, 0f, 0f));
                if (style == CombatStyle.DARK_HALBERD) applySplayedPalm(fpPoses, !isRight);
                else applyClenchedFist(fpPoses, !isRight, 1.0f);
            }
            default -> {
                pose.translate(side * (0.70f - 0.12f * punch), -0.54f + 0.12f * punch, -0.36f - 0.24f * punch);
                pose.mulPose(Axis.YP.rotationDegrees(side * (12f + 10f * punch)));
                pose.mulPose(Axis.XP.rotationDegrees(86f + 8f * punch));
                pose.mulPose(Axis.ZP.rotationDegrees(side * (style == CombatStyle.AGILE_BLADE ? -18f * punch : -8f)));
                fpPoses.put(foreBone, BonePose.rot(12f, 0f, 0f));
                if (style == CombatStyle.AGILE_BLADE) applyKnifeHand(fpPoses, !isRight);
                else if (style == CombatStyle.POWERHOUSE) applyClenchedFist(fpPoses, !isRight, 1.0f);
                else applySplayedPalm(fpPoses, !isRight);
            }
        }
    }

    public static void onRenderLivingPre(RenderLivingEvent.Pre<?, ?> event) {
        if (!(event.getEntity() instanceof AbstractClientPlayer player)) return;
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        if (!state.isTransformed()) return;

        UltraHeroSpec.UltraFormSpec form = state.activeForm();
        if (form == null) return;

        event.setCanceled(true);
        PoseStack pose = event.getPoseStack();
        MultiBufferSource buffers = event.getMultiBufferSource();
        float partial = event.getPartialTick();

        pose.pushPose();
        float headYawWorld = Mth.rotLerp(partial, player.yHeadRotO, player.yHeadRot);
        float bodyYaw = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot);
        float pitch = Mth.lerp(partial, player.xRotO, player.getXRot());
        float age = player.tickCount + partial;

        // 跨宇宙超级红球渲染
        if (state.travelSphere()) {
            float sphereScale = Math.max(1.15f, Math.min(2.2f, player.getScale() * 1.05f));
            renderSuperRedTravelSphere(pose, buffers, age, headYawWorld, pitch, state, sphereScale);
            if (state.spaceSpeedGear() >= 2 || state.warpChargeTicks() > 0) {
                pose.popPose();
                return;
            }
        }

        float entityScale = player.getScale();
        if (state.riseTicks() > 0) {
            float prog = Mth.clamp(1.0f - ((state.riseTicks() - partial) / 22.0f), 0.05f, 1.0f);
            renderRiseColumn(pose, buffers, age, form.primaryColor(), prog);
            if (state.giantMode() && entityScale > 1.2f) {
                float easeOut = 1.0f - (1.0f - prog) * (1.0f - prog) * (1.0f - prog);
                entityScale = Mth.lerp(easeOut, 1.0f, entityScale);
            }
        }

        ClientRigSmoother smoother = RIG_SMOOTHERS.computeIfAbsent(player.getId(), id -> new ClientRigSmoother());
        float yawDelta = Mth.wrapDegrees(player.yHeadRot - player.yHeadRotO);
        boolean isAirFlying = player.getAbilities().flying && !player.onGround();
        boolean isGroundSprinting = !isAirFlying && player.isSprinting() && !player.isCrouching();
        float targetBankRoll = isAirFlying
                ? Mth.clamp(-yawDelta * 2.4f, -28.0f, 28.0f)
                : (isGroundSprinting ? Mth.clamp(-yawDelta * 1.6f, -16.0f, 16.0f) : 0.0f);
        double renderX = Mth.lerp(partial, player.xo, player.getX());
        double renderZ = Mth.lerp(partial, player.zo, player.getZ());
        smoother.updateTimersAndSprint(
                isGroundSprinting,
                !isAirFlying,
                renderX,
                renderZ,
                entityScale,
                player.walkAnimation.speed(partial),
                targetBankRoll,
                state.actionState()
        );

        pose.scale(entityScale, entityScale, entityScale);
        pose.mulPose(Axis.YP.rotationDegrees(180f - bodyYaw));
        if (Math.abs(smoother.bankRollDeg) > 0.15f) {
            pose.translate(0.0f, 0.95f, 0.0f);
            pose.mulPose(Axis.ZP.rotationDegrees(smoother.bankRollDeg));
            pose.translate(0.0f, -0.95f, 0.0f);
        }

        boolean belialHoldingBattlenizer = "belial".equals(state.heroId())
                && state.actionState() != UltraPlayerState.ACTION_BEAM
                && player.getMainHandItem().getItem() instanceof UltraTransformerItem uti
                && "belial".equals(uti.heroId());

        BedrockGeoModel model = BedrockGeoLoader.load(form.modelLoc());
        Map<String, BonePose> poses = Map.of();
        if (model != null) {
            Map<String, BonePose> rawTargets = buildTokusatsuPoses(
                    player, state, form, partial, belialHoldingBattlenizer,
                    smoother.sprintWeight, smoother.gaitPhaseRad, smoother.gaitAmp);
            poses = smoother.stepPoses(rawTargets, state.actionState());

            ShaderInstance suitShader = UltraShaders.ultraSuit();
            if (suitShader != null && player.level() instanceof ClientLevel clientLevel) {
                if (buffers instanceof MultiBufferSource.BufferSource bs) {
                    bs.endBatch();
                }

                // ==================== Pass 1: 线性 HDR + AgX 胶片皮套与伪曲面肌肉高光渲染 ====================
                configureSuitShaderUniforms(suitShader, clientLevel, player, state, form,
                        event.getPackedLight(), partial, pose, entityScale, false);

                BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
                model.renderSuitShader(pose, buf, poses);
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
                final Map<String, BonePose> finalPoses = poses;
                UltraHdrBloomPipeline.emitSuitEmissiveToBloom(1.05f,
                        emBuf -> model.renderSuitShader(pose, emBuf, finalPoses));

                // ==================== Pass 2: 纯外轮廓 16x10 超椭球软光晕（GL_FRONT 背面反转剔除） ====================
                ShaderInstance auraShader = UltraShaders.ultraAura();
                if (auraShader != null) {
                    configureAuraShaderUniforms(auraShader, player, state, form, partial, entityScale);
                    RenderSystem.enableDepthTest();
                    RenderSystem.depthMask(false);
                    RenderSystem.enableCull();
                    GL11.glCullFace(GL11.GL_FRONT);
                    RenderSystem.enableBlend();
                    RenderSystem.blendFuncSeparate(
                            GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE,
                            GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE
                    );
                    try {
                        UltraHdrBloomPipeline.drawDualWithShader(
                                UltraShaders::ultraAura,
                                VertexFormat.Mode.QUADS,
                                DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL,
                                1.25f,
                                auraBuf -> model.renderAuraShell(pose, auraBuf, finalPoses)
                        );
                    } finally {
                        GL11.glCullFace(GL11.GL_BACK);
                        RenderSystem.depthMask(true);
                        RenderSystem.defaultBlendFunc();
                        RenderSystem.disableBlend();
                    }
                }
            } else {
                Map<String, Integer> glowOverrides = new HashMap<>();
                boolean red = state.isRedTimer();
                float timerPulse = red ? (0.55f + 0.45f * Mth.sin(age * 0.75f)) : 1.0f;
                int timerRgb = red ? 0xFF263B : (form.timerColor() & 0xFFFFFF);
                glowOverrides.put("color_timer", ((int) (255 * timerPulse) << 24) | timerRgb);

                VertexConsumer baseVc = buffers.getBuffer(RenderType.entityCutoutNoCull(form.textureLoc()));
                model.render(pose, baseVc, event.getPackedLight(), OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, poses, null);
                VertexConsumer glowVc = buffers.getBuffer(RenderType.eyes(form.glowLoc()));
                model.render(pose, glowVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 0xFFFFFFFF, poses, glowOverrides);
            }
        }

        // ==================== Pass 3: 骨骼锚定复眼 & 彩色计时器 3D 体积辉光 + 形态专属环绕星尘/暗雷 ====================
        renderVolumetricEyeAndTimerHalos(pose, buffers, age, state, form, poses);
        renderFormSpecificAmbientAuraParticles(pose, buffers, age, state, form);

        // V19.0 特摄爆发疾跑超音速破风流光丝带
        if (smoother.sprintWeight > 0.28f && !isAirFlying) {
            renderTokusatsuSprintSlipstream(pose, age, smoother.sprintWeight, form);
        }

        if (belialHoldingBattlenizer) {
            renderBelialHeldBattlenizer(pose, buffers, event.getPackedLight(), poses);
        }

        // ==================== Pass 4: 原著必杀光线导引光轨与手刀星芒 ====================
        if (state.actionState() == UltraPlayerState.ACTION_BEAM) {
            float elapsed = Math.max(0.0f, (32 - state.actionTicks()) + partial);
            renderCanonicalBeamKataTrails(pose, buffers, age, elapsed, state, form, smoother.beamFlashBoost);
        }

        // ==================== Pass 5: 四大流派空手连续 QTE 刀光/震踏波/黄金共鸣环 & 燕式飞踢音爆锥 ====================
        if (UltraPlayerState.isQteComboAction(state.actionState())
                || state.actionState() == UltraPlayerState.ACTION_MELEE_1
                || state.actionState() == UltraPlayerState.ACTION_MELEE_2
                || state.actionState() == UltraPlayerState.ACTION_SPECIAL
                || state.actionState() == UltraPlayerState.ACTION_DASH_KICK) {
            renderCombatSlashAndKickVfx(pose, buffers, age, partial, state, form);
        }

        // ==================== Pass 6: 四大流派 3D 立体护盾 ====================
        if (state.shieldTicks() > 0) {
            renderUltraShield(pose, buffers, age, state, form);
        }

        pose.popPose();
    }

    public static boolean shouldDetachHeadCrest(Player player, UltraPlayerState state) {
        return TokusatsuChoreography.shouldDetachHeadCrest(player, state);
    }

    private static void configureAuraShaderUniforms(
            ShaderInstance auraShader,
            AbstractClientPlayer player,
            UltraPlayerState state,
            UltraHeroSpec.UltraFormSpec form,
            float partial,
            float entityScale
    ) {
        RenderSystem.setShaderTexture(0, form.textureLoc());
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);

        float timeSec = (player.tickCount + partial) * 0.05f;
        String hero = state.heroId();
        String fId = form.id();

        int style = 0;
        float baseInflate = 0.044f;
        float baseIntensity = 0.34f;
        int colPrimary;
        int colSecondary = 0xFFE8FAFF;

        if ("tiga".equals(hero) && "glitter".equals(fId)) {
            style = 1;
            baseInflate = 0.072f;
            baseIntensity = 0.86f;
            colPrimary = 0xFFFFD84A;
            colSecondary = 0xFFFFF8D0;
        } else if (("zero".equals(hero) && "ultimate".equals(fId))
                || ("z".equals(hero) && ("delta_rise_claw".equals(fId) || "gamma_future".equals(fId)))
                || ("orb".equals(hero) && "origin".equals(fId))) {
            style = 2;
            baseInflate = 0.056f;
            baseIntensity = 0.62f;
            colPrimary = form.special().outerColor();
            colSecondary = ("z".equals(hero) && "delta_rise_claw".equals(fId)) ? 0xFFFFE066 : 0xFFE0FAFF;
        } else if (("mebius".equals(hero) && "brave".equals(fId))
                || ("orb".equals(hero) && "burnmite".equals(fId))
                || ("taro".equals(hero) && (state.actionState() != UltraPlayerState.ACTION_NONE || state.shieldTicks() > 0))) {
            style = 3;
            baseInflate = 0.060f;
            baseIntensity = 0.70f;
            colPrimary = 0xFFFF481E;
            colSecondary = 0xFFFFDF70;
        } else if (("nexus".equals(hero) && ("junis_blue".equals(fId) || "noa".equals(fId)))
                || ("max".equals(hero) && "galaxy".equals(fId))
                || ("hikari".equals(hero) && ("hunter_knight".equals(fId) || "hikari".equals(fId)))) {
            style = 2;
            baseInflate = 0.058f;
            baseIntensity = "hunter_knight".equals(fId) ? 0.58f : 0.68f;
            colPrimary = form.special().outerColor();
            colSecondary = "hunter_knight".equals(fId) ? 0xFF9AA8FF : 0xFFE8FAFF;
        } else if ("belial".equals(hero)) {
            style = 4;
            baseInflate = 0.058f;
            baseIntensity = 0.68f;
            colPrimary = 0xFFD91432;
            colSecondary = 0xFF9C24FF;
        } else {
            colPrimary = form.timerColor();
            colSecondary = form.beam().outerColor();
        }

        if (state.actionState() == UltraPlayerState.ACTION_BEAM) {
            baseIntensity = Math.min(0.95f, baseIntensity + 0.36f);
            baseInflate += 0.018f;
            colPrimary = form.beam().outerColor();
        } else if (UltraPlayerState.isQteComboAction(state.actionState()) && state.lastQtePerfect()) {
            baseIntensity = Math.min(0.96f, baseIntensity + 0.38f);
            baseInflate += 0.018f;
            colPrimary = 0xFFFFDF58;
            colSecondary = 0xFF58F4FF;
        } else if (state.actionState() != UltraPlayerState.ACTION_NONE || state.shieldTicks() > 0 || state.riseTicks() > 0) {
            baseIntensity = Math.min(0.88f, baseIntensity + 0.24f);
            baseInflate += 0.012f;
        }

        auraShader.safeGetUniform("AuraParams").set(baseInflate * entityScale, timeSec, baseIntensity, (float) style);
        auraShader.safeGetUniform("AuraPrimaryColor").set(
                ((colPrimary >>> 16) & 0xFF) / 255f,
                ((colPrimary >>> 8) & 0xFF) / 255f,
                (colPrimary & 0xFF) / 255f,
                1.0f
        );
        auraShader.safeGetUniform("AuraSecondaryColor").set(
                ((colSecondary >>> 16) & 0xFF) / 255f,
                ((colSecondary >>> 8) & 0xFF) / 255f,
                (colSecondary & 0xFF) / 255f,
                1.0f
        );
    }

    private static void configureSuitShaderUniforms(
            ShaderInstance shader,
            ClientLevel level,
            AbstractClientPlayer player,
            UltraPlayerState state,
            UltraHeroSpec.UltraFormSpec form,
            int packedLight,
            float partial,
            PoseStack modelPose,
            float entityScale,
            boolean firstPersonArm
    ) {
        RenderSystem.setShaderTexture(0, form.textureLoc());
        RenderSystem.setShaderTexture(1, form.specularLoc());
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);

        boolean isDeepSpace = level.dimension().equals(UltraDimensions.DEEP_SPACE);
        float spaceFactor = CosmicTransitionMath.spaceFactor(player.getY(), isDeepSpace);

        float blockBright = LightTexture.block(packedLight) / 15.0f;
        float skyBright = LightTexture.sky(packedLight) / 15.0f;
        if (level.dimension().equals(Level.OVERWORLD)) {
            skyBright *= (1.0f - level.getSkyDarken(partial) * 0.76f);
        }
        shader.safeGetUniform("SuitEnvLight").set(skyBright, blockBright, spaceFactor, firstPersonArm ? 0.52f : 0.0f);

        Vector3f viewLightDir;
        if (firstPersonArm) {
            viewLightDir = new Vector3f(-0.32f, 0.58f, 0.74f).normalize();
        } else {
            Vector3f worldSun = CosmicSkyRenderer.computeContinuousSunDir(level, partial, spaceFactor);
            viewLightDir = new Vector3f(worldSun).mulDirection(RenderSystem.getModelViewMatrix());
            if (viewLightDir.lengthSquared() < 1.0e-5f) {
                viewLightDir.set(-0.32f, 0.58f, 0.74f);
            } else {
                viewLightDir.normalize();
            }
        }
        shader.safeGetUniform("SuitLightDir").set(viewLightDir.x, viewLightDir.y, viewLightDir.z);

        ResourceKey<Level> dim = level.dimension();
        float rr, rg, rb, ra;
        if ("tiga".equals(state.heroId()) && "glitter".equals(form.id())) {
            rr = 1.00f; rg = 0.88f; rb = 0.42f; ra = 0.96f;
        } else if ("belial".equals(state.heroId())) {
            rr = 1.00f; rg = 0.24f; rb = 0.36f; ra = 0.86f;
        } else if (dim.equals(UltraDimensions.LAND_OF_LIGHT)) {
            rr = 0.52f; rg = 1.00f; rb = 0.86f; ra = 0.84f;
        } else if (dim.equals(UltraDimensions.MONSTER_GRAVEYARD)) {
            rr = 1.00f; rg = 0.38f; rb = 0.30f; ra = 0.80f;
        } else if (dim.equals(UltraDimensions.PLANET_O50)) {
            rr = 0.65f; rg = 0.90f; rb = 1.00f; ra = 0.84f;
        } else if (dim.equals(UltraDimensions.PLANET_U40)) {
            rr = 1.00f; rg = 0.93f; rb = 0.70f; ra = 0.80f;
        } else {
            rr = Mth.lerp(spaceFactor, 0.68f, 0.92f);
            rg = Mth.lerp(spaceFactor, 0.86f, 0.96f);
            rb = 1.00f;
            ra = Mth.lerp(spaceFactor, 0.76f, 0.90f);
        }
        shader.safeGetUniform("SuitRimColor").set(rr, rg, rb, ra);

        boolean redAlert = state.isRedTimer();
        float alertPulse = redAlert
                ? (0.24f + 0.76f * (0.5f + 0.5f * Mth.sin((player.tickCount + partial) * 0.85f)))
                : 0.0f;
        shader.safeGetUniform("SuitTimerAlert").set(1.00f, 0.12f, 0.22f, alertPulse);

        Vector4f chestView = new Vector4f(0.0f, 1.30f, -0.16f, 1.0f)
                .mul(modelPose.last().pose())
                .mul(RenderSystem.getModelViewMatrix());
        shader.safeGetUniform("SuitChestPos").set(chestView.x, chestView.y, chestView.z, 0.50f * entityScale);

        String hero = state.heroId();
        String fId = form.id();
        float bodySheen = ("tiga".equals(hero) && "glitter".equals(fId)) ? 0.44f
                : (("zero".equals(hero) && "ultimate".equals(fId)) || ("z".equals(hero) && "delta_rise_claw".equals(fId)) ? 0.32f
                : (("mebius".equals(hero) && "brave".equals(fId)) || ("orb".equals(hero) && "burnmite".equals(fId)) ? 0.28f
                : ("belial".equals(hero) ? 0.22f : 0.14f)));

        float skillPower = 0.0f;
        int skillRgb = form.beam().outerColor();
        Vector4f skillLocal = new Vector4f(0.0f, 1.35f, -0.46f, 1.0f);

        if (state.actionState() == UltraPlayerState.ACTION_BEAM) {
            skillPower = 1.48f;
            skillRgb = form.beam().outerColor();
            if (form.beam().pose() == UltraHeroSpec.BeamPose.FOREHEAD) {
                skillLocal.set(0.0f, 1.84f, -0.36f, 1.0f);
            } else {
                skillLocal.set(0.06f, 1.36f, -0.48f, 1.0f);
            }
        } else if (UltraPlayerState.isQteComboAction(state.actionState())) {
            skillPower = state.lastQtePerfect() ? 1.28f : 0.88f;
            skillRgb = state.lastQtePerfect() ? 0xFFFFDF58 : form.special().outerColor();
            skillLocal.set(0.0f, 1.32f, -0.58f, 1.0f);
        } else if (state.actionState() == UltraPlayerState.ACTION_SPECIAL
                || state.actionState() == UltraPlayerState.ACTION_DASH_KICK) {
            skillPower = 1.15f;
            skillRgb = form.special().outerColor();
            skillLocal.set(0.24f, 1.42f, -0.52f, 1.0f);
        } else if (state.actionState() == UltraPlayerState.ACTION_MELEE_1
                || state.actionState() == UltraPlayerState.ACTION_MELEE_2) {
            skillPower = 0.78f;
            skillRgb = form.special().outerColor();
            skillLocal.set(0.18f, 1.28f, -0.55f, 1.0f);
        } else if (state.shieldTicks() > 0) {
            skillPower = 0.96f;
            skillRgb = form.special().outerColor();
            skillLocal.set(0.0f, 1.25f, -0.85f, 1.0f);
        } else if ("tiga".equals(hero) && "glitter".equals(fId)) {
            skillPower = 0.65f;
            skillRgb = 0xFFFFDF59;
            skillLocal.set(0.0f, 1.32f, -0.38f, 1.0f);
        }

        Vector4f skillView = firstPersonArm
                ? new Vector4f(0.0f, 0.0f, -0.45f, 1.0f)
                : skillLocal.mul(modelPose.last().pose()).mul(RenderSystem.getModelViewMatrix());
        shader.safeGetUniform("SuitSkillLight").set(skillView.x, skillView.y, skillView.z, skillPower);
        shader.safeGetUniform("SuitSkillColor").set(
                ((skillRgb >>> 16) & 0xFF) / 255f,
                ((skillRgb >>> 8) & 0xFF) / 255f,
                (skillRgb & 0xFF) / 255f,
                bodySheen
        );
    }

    /**
     * V19.0 特摄爆发疾跑超音速破风流光带（疾风剑豪流更鲜明，兼顾全流派高速冲刺气动感）。
     */
    private static void renderTokusatsuSprintSlipstream(
            PoseStack pose, float age, float sprintW, UltraHeroSpec.UltraFormSpec form
    ) {
        CombatStyle style = form.special().combatStyle();
        int outer = form.special().outerColor();
        int r = (outer >>> 16) & 0xFF;
        int g = (outer >>> 8) & 0xFF;
        int b = outer & 0xFF;
        int baseA = (int) ((style == CombatStyle.AGILE_BLADE ? 175 : 115) * sprintW);
        if (baseA <= 10) return;

        UltraHdrBloomPipeline.drawDualTexturedAdditive(WHITE_TEX, 1.20f, vc -> {
            Matrix4f mat = pose.last().pose();
            float len = (style == CombatStyle.AGILE_BLADE) ? 1.55f : 1.05f;
            for (int side = -1; side <= 1; side += 2) {
                float sx = side * 0.42f;
                float sy = 1.12f + 0.06f * Mth.sin(age * 0.7f + side);
                draw3DTaperedLightningSegment(mat, vc,
                        sx, sy, -0.10f, 0.026f * sprintW,
                        sx * 1.25f, sy - 0.14f, len, 0.004f,
                        r, g, b, 255, 255, 255, baseA);
                if (style == CombatStyle.AGILE_BLADE) {
                    draw3DTaperedLightningSegment(mat, vc,
                            sx * 0.75f, 0.48f, 0.05f, 0.020f * sprintW,
                            sx * 1.10f, 0.36f, len * 0.85f, 0.003f,
                            r, g, b, 235, 252, 255, baseA * 3 / 4);
                }
            }
        });
    }

    private static void renderVolumetricEyeAndTimerHalos(
            PoseStack pose, MultiBufferSource buffers, float age,
            UltraPlayerState state, UltraHeroSpec.UltraFormSpec form,
            Map<String, BonePose> poses
    ) {
        BonePose waistP = poses.getOrDefault("waist", BonePose.rot(0f, 0f, 0f));
        BonePose torsoP = poses.getOrDefault("torso", BonePose.rot(0f, 0f, 0f));
        BonePose chestP = poses.getOrDefault("chest", BonePose.rot(0f, 0f, 0f));
        BonePose headP = poses.getOrDefault("head", BonePose.rot(0f, 0f, 0f));

        UltraHdrBloomPipeline.drawDualTexturedAdditive(STAR_SPRITE, 0.95f, starVc -> {
            pose.pushPose();
            pose.translate(0f, 12.0f / 16f, 0f);
            applyBoneRot(pose, waistP);
            pose.translate(0f, 3.0f / 16f, 0f);
            applyBoneRot(pose, torsoP);
            pose.translate(0f, 3.2f / 16f, 0f);
            applyBoneRot(pose, chestP);

            if (!"seven".equals(state.heroId())) {
                boolean red = state.isRedTimer();
                float pulse = red ? (0.45f + 0.55f * (0.5f + 0.5f * Mth.sin(age * 0.85f))) : (0.88f + 0.12f * Mth.sin(age * 0.14f));
                int timerCol = red ? 0xFF2238 : (form.timerColor() & 0xFFFFFF);
                float haloR = (red ? 0.115f : 0.068f) * (0.85f + 0.25f * pulse);
                int alpha = (int) ((red ? 175 : 88) * pulse);
                pose.pushPose();
                pose.translate(0f, (20.85f - 18.2f) / 16f, -2.55f / 16f);
                pose.mulPose(Axis.ZP.rotationDegrees(red ? age * 6f : 0f));
                drawGlowSprite(pose.last().pose(), starVc, haloR, timerCol, alpha);
                pose.popPose();
            }

            pose.translate(0f, (24.0f - 18.2f) / 16f, 0f);
            applyBoneRot(pose, headP);

            int eyeCol = form.eyeColor() & 0xFFFFFF;
            for (float sgn : new float[]{-1f, 1f}) {
                pose.pushPose();
                pose.translate(sgn * (1.96f / 16f), (27.35f - 24.0f) / 16f, -4.16f / 16f);
                drawGlowSprite(pose.last().pose(), starVc, 0.038f, eyeCol, 62);
                pose.popPose();
            }

            String h = state.heroId();
            if ("seven".equals(h) || "taro".equals(h) || "zero".equals(h) || "tiga".equals(h) || "gaia".equals(h) || "orb".equals(h) || "z".equals(h)) {
                int lampCol = ("seven".equals(h) || "taro".equals(h) || "zero".equals(h)) ? 0x38FF9C : eyeCol;
                pose.pushPose();
                pose.translate(0f, (28.95f - 24.0f) / 16f, -4.22f / 16f);
                drawGlowSprite(pose.last().pose(), starVc, 0.032f, lampCol, 72);
                pose.popPose();
            }

            pose.popPose();
        });
    }

    private static void renderFormSpecificAmbientAuraParticles(
            PoseStack pose, MultiBufferSource buffers, float age,
            UltraPlayerState state, UltraHeroSpec.UltraFormSpec form
    ) {
        String hero = state.heroId();
        String fId = form.id();
        boolean glitter = "tiga".equals(hero) && "glitter".equals(fId);
        boolean ultimate = ("zero".equals(hero) && "ultimate".equals(fId)) || ("z".equals(hero) && "delta_rise_claw".equals(fId));
        boolean blazing = ("mebius".equals(hero) && "brave".equals(fId)) || ("orb".equals(hero) && "burnmite".equals(fId));
        boolean darkBelial = "belial".equals(hero);
        boolean lightWing = "nexus".equals(hero) && ("junis_blue".equals(fId) || "noa".equals(fId));
        boolean galaxyArm = "max".equals(hero) && "galaxy".equals(fId);
        boolean knightAura = "hikari".equals(hero) && ("hunter_knight".equals(fId) || "hikari".equals(fId));

        if (!glitter && !ultimate && !blazing && !darkBelial && !lightWing && !galaxyArm && !knightAura) return;

        int count = glitter ? 12 : (darkBelial ? 5 : 8);
        int col = glitter ? 0xFFE268
                : (ultimate ? 0x7BEBFF
                : (blazing ? 0xFF6828
                : (darkBelial ? 0xD81E48
                : (lightWing ? 0x7BD8FF : (galaxyArm ? 0x62D8FF : 0xA8C8FF)))));

        UltraHdrBloomPipeline.drawDualTexturedAdditive(WHITE_TEX, 1.15f, starVc -> {
            for (int i = 0; i < count; i++) {
                float seed = i * 1.371f;
                float cycle = ((age * (blazing ? 0.055f : 0.036f) + seed * 0.23f) % 1.0f);
                float y = 0.18f + cycle * 1.92f;
                float ang = age * (darkBelial ? -0.14f : 0.11f) + seed * 2.4f;
                float r = 0.42f + 0.14f * Mth.sin(seed * 3.1f + cycle * 4.0f);
                float x = Mth.cos(ang) * r;
                float z = Mth.sin(ang) * r;
                int alpha = (int) (Mth.sin(cycle * (float) Math.PI) * (glitter ? 165 : 125));
                if (alpha <= 8) continue;

                pose.pushPose();
                pose.translate(x, y, z);
                pose.mulPose(Axis.YP.rotationDegrees(-ang * Mth.RAD_TO_DEG));
                pose.mulPose(Axis.ZP.rotationDegrees(45f));
                drawGlowSprite(pose.last().pose(), starVc, glitter ? 0.026f : 0.020f, col, alpha);
                drawGlowSprite(pose.last().pose(), starVc, glitter ? 0.012f : 0.009f, 0xFFFFFF, alpha);
                pose.popPose();
            }
        });

        if (darkBelial) {
            UltraHdrBloomPipeline.drawDualTexturedAdditive(WHITE_TEX, 1.55f, arcVc -> {
                Matrix4f mat = pose.last().pose();
                int snap = (int) Math.floor(age * 0.65f);
                for (int bolt = 0; bolt < 5; bolt++) {
                    float boltSeed = bolt * 19.37f + snap * 7.13f;
                    float baseAng = bolt * ((float) Math.PI * 2.0f / 5.0f) + age * 0.07f;
                    float yStart = 0.28f + (bolt % 3) * 0.34f;
                    float ySpan = 0.72f + (bolt % 2) * 0.26f;
                    int segs = 7;

                    float prevX = 0f, prevY = 0f, prevZ = 0f;
                    float prevW = 0f;
                    for (int s = 0; s <= segs; s++) {
                        float t = (float) s / segs;
                        float taper = Mth.sin(t * (float) Math.PI);
                        float jitterA = Mth.sin(boltSeed + s * 4.73f) * 0.22f * taper;
                        float jitterR = Mth.cos(boltSeed * 1.3f + s * 6.19f) * 0.08f * taper;
                        float theta = baseAng + t * 1.45f + jitterA;
                        float rad = 0.36f + 0.10f * taper + jitterR;
                        float curX = Mth.cos(theta) * rad;
                        float curY = yStart + t * ySpan + Mth.sin(boltSeed + s * 3.1f) * 0.04f * taper;
                        float curZ = Mth.sin(theta) * rad;
                        float curW = 0.022f * taper;

                        if (s > 0) {
                            int segAlpha = (int) (225 * Math.max(0.15f, taper));
                            draw3DTaperedLightningSegment(mat, arcVc,
                                    prevX, prevY, prevZ, prevW,
                                    curX, curY, curZ, curW,
                                    230, 22, 68, 255, 215, 250, segAlpha);
                        }
                        prevX = curX;
                        prevY = curY;
                        prevZ = curZ;
                        prevW = curW;
                    }
                }
            });
        }
    }

    private static void draw3DTaperedLightningSegment(
            Matrix4f mat, VertexConsumer vc,
            float x0, float y0, float z0, float w0,
            float x1, float y1, float z1, float w1,
            int or, int og, int ob, int cr, int cg, int cb, int alpha
    ) {
        if (alpha <= 6) return;
        float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1.0e-4f) return;

        float tx = dx / len, ty = dy / len, tz = dz / len;
        float ux = -tz, uy = 0f, uz = tx;
        float uLen = Mth.sqrt(ux * ux + uz * uz);
        if (uLen < 1.0e-3f) {
            ux = 1f; uy = 0f; uz = 0f;
        } else {
            ux /= uLen; uz /= uLen;
        }
        float vx = ty * uz - tz * uy;
        float vy = tz * ux - tx * uz;
        float vz = tx * uy - ty * ux;

        emitRibbonQuad3D(mat, vc, x0, y0, z0, x1, y1, z1, ux, uy, uz, w0 * 2.1f, w1 * 2.1f, or, og, ob, alpha / 2);
        emitRibbonQuad3D(mat, vc, x0, y0, z0, x1, y1, z1, vx, vy, vz, w0 * 2.1f, w1 * 2.1f, or, og, ob, alpha / 2);
        emitRibbonQuad3D(mat, vc, x0, y0, z0, x1, y1, z1, ux, uy, uz, w0 * 0.72f, w1 * 0.72f, cr, cg, cb, alpha);
        emitRibbonQuad3D(mat, vc, x0, y0, z0, x1, y1, z1, vx, vy, vz, w0 * 0.72f, w1 * 0.72f, cr, cg, cb, alpha);
    }

    private static void emitRibbonQuad3D(
            Matrix4f mat, VertexConsumer vc,
            float x0, float y0, float z0, float x1, float y1, float z1,
            float nx, float ny, float nz, float w0, float w1,
            int r, int g, int b, int a
    ) {
        vc.addVertex(mat, x0 - nx * w0, y0 - ny * w0, z0 - nz * w0).setColor(r, g, b, a).setUv(0f, 0f).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat, x1 - nx * w1, y1 - ny * w1, z1 - nz * w1).setColor(r, g, b, a).setUv(1f, 0f).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat, x1 + nx * w1, y1 + ny * w1, z1 + nz * w1).setColor(r, g, b, a).setUv(1f, 1f).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat, x0 + nx * w0, y0 + ny * w0, z0 + nz * w0).setColor(r, g, b, a).setUv(0f, 1f).setLight(LightTexture.FULL_BRIGHT);
    }

    private static void applyBoneRot(PoseStack pose, BonePose bp) {
        if (bp.tx() != 0f || bp.ty() != 0f || bp.tz() != 0f) {
            pose.translate(bp.tx() / 16f, bp.ty() / 16f, bp.tz() / 16f);
        }
        if (bp.rzDeg() != 0f) pose.mulPose(Axis.ZP.rotationDegrees(bp.rzDeg()));
        if (bp.ryDeg() != 0f) pose.mulPose(Axis.YP.rotationDegrees(bp.ryDeg()));
        if (bp.rxDeg() != 0f) pose.mulPose(Axis.XP.rotationDegrees(bp.rxDeg()));
    }

    private static void drawGlowSprite(Matrix4f mat, VertexConsumer vc, float radius, int rgb, int alpha) {
        if (alpha <= 4) return;
        int r = (rgb >>> 16) & 0xFF;
        int g = (rgb >>> 8) & 0xFF;
        int b = rgb & 0xFF;
        vc.addVertex(mat, -radius, -radius, 0f).setColor(r, g, b, alpha).setUv(0f, 0f).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat,  radius, -radius, 0f).setColor(r, g, b, alpha).setUv(1f, 0f).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat,  radius,  radius, 0f).setColor(r, g, b, alpha).setUv(1f, 1f).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat, -radius,  radius, 0f).setColor(r, g, b, alpha).setUv(0f, 1f).setLight(LightTexture.FULL_BRIGHT);
    }

    private static void applyClenchedFist(Map<String, BonePose> map, boolean isLeft, float gripAmount) {
        TokusatsuChoreography.applyClenchedFist(map, isLeft, gripAmount);
    }

    private static void applyKnifeHand(Map<String, BonePose> map, boolean isLeft) {
        TokusatsuChoreography.applyKnifeHand(map, isLeft);
    }

    private static void applySplayedPalm(Map<String, BonePose> map, boolean isLeft) {
        TokusatsuChoreography.applySplayedPalm(map, isLeft);
    }

    private static BonePose lerpBonePose(float t, BonePose a, BonePose b) {
        return TokusatsuChoreography.lerpBonePose(t, a, b);
    }

    public static Map<String, BonePose> buildTokusatsuPoses(
            AbstractClientPlayer player,
            UltraPlayerState state,
            UltraHeroSpec.UltraFormSpec form,
            float partial,
            boolean belialHoldingBattlenizer
    ) {
        boolean sprint = !player.getAbilities().flying && player.isSprinting() && !player.isCrouching();
        return buildTokusatsuPoses(
                player, state, form, partial, belialHoldingBattlenizer,
                sprint ? 1.0f : 0.0f,
                player.walkAnimation.position(partial) * 0.6662f,
                Math.min(1.10f, player.walkAnimation.speed(partial))
        );
    }

    /**
     * 圆谷原著考据特摄全身骨骼姿态解算器（V19.0）：
     * - 包含 6 大英雄待机格斗架势、四大流派特摄爆发疾跑、四大流派 × 6 式空手连续衔接 QTE 连段、
     *   7 套必杀光线三段式导引动作、头镖取下投掷及原版挥手无缝兜底。
     */
    public static Map<String, BonePose> buildTokusatsuPoses(
            AbstractClientPlayer player,
            UltraPlayerState state,
            UltraHeroSpec.UltraFormSpec form,
            float partial,
            boolean belialHoldingBattlenizer,
            float sprintWeight,
            float phaseRad,
            float limbAmp
    ) {
        Map<String, BonePose> map = new HashMap<>();
        limbAmp = Math.min(1.10f, limbAmp);
        float age = player.tickCount + partial;

        float headYaw = Mth.clamp(
                Mth.wrapDegrees(Mth.rotLerp(partial, player.yHeadRotO, player.yHeadRot) - Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot)),
                -55f, 55f
        );
        float headPitch = Mth.clamp(Mth.lerp(partial, player.xRotO, player.getXRot()), -45f, 45f);
        map.put("head", BonePose.rot(-headPitch * 0.85f, -headYaw, 0f));

        if (shouldDetachHeadCrest(player, state)) {
            map.put("head_crest", new BonePose(0f, 0f, 0f, 0.0f));
        }

        if (player.getAbilities().flying && !player.onGround()) {
            applyCanonicalHumanoidFlightPose(map, headPitch, headYaw);
        } else {
            float legSwing = Mth.cos(phaseRad) * 44f * limbAmp;
            float breath = Mth.sin(age * 0.10f) * 1.8f;
            float idleW = (1.0f - CosmicTransitionMath.smoothstep(0.02, 0.28, limbAmp)) * (1.0f - Mth.clamp(sprintWeight, 0f, 1f));

            map.put("torso", BonePose.rot(-limbAmp * 3.5f, legSwing * 0.12f, 0f));
            map.put("chest", BonePose.rot(-limbAmp * 4.0f + breath * 0.6f, legSwing * 0.18f, 0f));

            float kneeL = -Math.max(3f * limbAmp, (-Mth.sin(phaseRad) * 0.5f + 0.5f) * 34f * limbAmp);
            float kneeR = -Math.max(3f * limbAmp, (Mth.sin(phaseRad) * 0.5f + 0.5f) * 34f * limbAmp);
            float walkDropL = 6.0f * Mth.cos(legSwing * Mth.DEG_TO_RAD) + 6.0f * Mth.cos((legSwing + kneeL) * Mth.DEG_TO_RAD);
            float walkDropR = 6.0f * Mth.cos(-legSwing * Mth.DEG_TO_RAD) + 6.0f * Mth.cos((-legSwing + kneeR) * Mth.DEG_TO_RAD);
            float walkRootY = -(12.0f - Math.max(walkDropL, walkDropR)) * Mth.clamp(limbAmp, 0.0f, 1.0f);
            map.put("root", BonePose.transRot(0f, walkRootY, 0f, 0f, 0f, 0f));
            map.put("leg_l", BonePose.rot(legSwing, 0f, 0f));
            map.put("shin_l", BonePose.rot(kneeL, 0f, 0f));
            map.put("leg_r", BonePose.rot(-legSwing, 0f, 0f));
            map.put("shin_r", BonePose.rot(kneeR, 0f, 0f));

            float armSwing = legSwing * 0.78f;
            map.put("arm_r", BonePose.rot(armSwing, 0f, breath * 0.35f));
            map.put("forearm_r", BonePose.rot(8f + Math.max(0f, armSwing * 0.42f), 0f, -2f));
            map.put("arm_l", BonePose.rot(-armSwing, 0f, -breath * 0.35f));
            map.put("forearm_l", BonePose.rot(8f + Math.max(0f, -armSwing * 0.42f), 0f, 2f));

            if (idleW > 0.02f && !player.isCrouching()) {
                applyHeroCanonicalIdleStance(map, state.heroId(), form, age, breath, idleW, headPitch, headYaw, belialHoldingBattlenizer);
            } else if (belialHoldingBattlenizer && sprintWeight <= 0.05f) {
                map.put("arm_r", BonePose.rot(32f + armSwing * 0.35f, 8f, 6f));
                map.put("forearm_r", BonePose.rot(34f, 0f, -8f));
                applyClenchedFist(map, false, 0.85f);
            }

            // ==================== V19.0 四大流派特摄爆发疾跑动作混合（真实位移/体型物理锁定步频） ====================
            if (sprintWeight > 0.01f && !player.isCrouching()) {
                TokusatsuChoreography.applyTokusatsuSprintChoreography(
                        map, state.heroId(), form, phaseRad, sprintWeight, headPitch, headYaw, belialHoldingBattlenizer);
            }

            if (player.isCrouching()) {
                map.put("waist", BonePose.rot(-16f, 10f, 0f));
                map.put("chest", BonePose.rot(-10f, 12f, 0f));
                map.put("leg_l", BonePose.rot(32f, -10f, -5f));
                map.put("shin_l", BonePose.rot(-44f, 0f, 0f));
                map.put("leg_r", BonePose.rot(-20f, 12f, 5f));
                map.put("shin_r", BonePose.rot(-32f, 0f, 0f));
                map.put("arm_r", BonePose.rot(38f, 14f, 10f));
                map.put("forearm_r", BonePose.rot(66f, 0f, -12f));
                applyClenchedFist(map, false, 0.9f);
                map.put("arm_l", BonePose.rot(54f, -16f, -10f));
                map.put("forearm_l", BonePose.rot(48f, 0f, 10f));
                applySplayedPalm(map, true);
            }
        }

        // ==================== 主动技能、四大流派空手连续 QTE 连招与原著三段式必杀导引演出 ====================
        int act = state.actionState();
        if (UltraPlayerState.isQteComboAction(act)) {
            int totalDur = UltraPlayerState.actionTotalDuration(act);
            float prog = Mth.clamp(1.0f - ((state.actionTicks() - partial) / (float) totalDur), 0.0f, 1.0f);
            TokusatsuChoreography.applyQteComboChoreography(
                    map, state.heroId(), form, act, prog, state.lastQteBranch());
            return map;
        }

        switch (act) {
            case UltraPlayerState.ACTION_BEAM -> {
                float elapsed = Math.max(0.0f, (32 - state.actionTicks()) + partial);
                applyCanonicalBeamChoreography(map, state.heroId(), form, elapsed, age);
            }
            case UltraPlayerState.ACTION_SPECIAL -> {
                float elapsed = Math.max(0.0f, (18 - state.actionTicks()) + partial);
                applyCanonicalSpecialSkillChoreography(map, state.heroId(), form, elapsed);
            }
            case UltraPlayerState.ACTION_DASH_KICK -> {
                map.put("waist", BonePose.rot(46f, -14f, 8f));
                map.put("torso", BonePose.rot(8f, 6f, 0f));
                map.put("chest", BonePose.rot(-12f, 16f, 0f));
                map.put("head", BonePose.rot(-24f, 0f, -6f));
                map.put("leg_r", BonePose.rot(78f, -4f, 4f));
                map.put("shin_r", BonePose.rot(2f, 0f, 0f));
                map.put("leg_l", BonePose.rot(-32f, 10f, -8f));
                map.put("shin_l", BonePose.rot(-74f, 0f, 0f));
                map.put("arm_r", BonePose.rot(-38f, 24f, 22f));
                map.put("forearm_r", BonePose.rot(28f, 0f, 0f));
                map.put("arm_l", BonePose.rot(78f, -18f, -16f));
                map.put("forearm_l", BonePose.rot(22f, 0f, 12f));
                applyClenchedFist(map, false, 1.0f);
                applyKnifeHand(map, true);
            }
            case UltraPlayerState.ACTION_MELEE_1 -> {
                float prog = Mth.clamp((12 - state.actionTicks() + partial) / 5.0f, 0.0f, 1.0f);
                BonePose windArm = BonePose.rot(-24f, -22f, 16f);
                BonePose strikeArm = (form.special().combatStyle() == CombatStyle.AGILE_BLADE)
                        ? BonePose.rot(86f, 34f, -22f)
                        : BonePose.rot(94f, 12f, 4f);
                map.put("waist", BonePose.rot(-8f, 12f * prog, 0f));
                map.put("torso", BonePose.rot(-6f, 18f * prog, 0f));
                map.put("chest", BonePose.rot(-8f, 28f * prog, 0f));
                map.put("arm_r", lerpBonePose(prog, windArm, strikeArm));
                map.put("forearm_r", BonePose.rot(10f, 0f, -6f));
                map.put("hand_r", BonePose.rot(0f, 0f, -12f));
                if (form.special().combatStyle() == CombatStyle.AGILE_BLADE) {
                    applyKnifeHand(map, false);
                } else {
                    applyClenchedFist(map, false, 1.0f);
                }
                map.put("arm_l", BonePose.rot(-26f, -16f, -18f));
                map.put("forearm_l", BonePose.rot(62f, 0f, 14f));
                applyClenchedFist(map, true, 1.0f);
            }
            case UltraPlayerState.ACTION_MELEE_2 -> {
                map.put("waist", BonePose.rot(-16f, -24f, 12f));
                map.put("torso", BonePose.rot(-8f, -14f, 4f));
                map.put("chest", BonePose.rot(-6f, -8f, 0f));
                map.put("arm_r", BonePose.rot(52f, 20f, 16f));
                map.put("forearm_r", BonePose.rot(56f, 0f, -16f));
                applyClenchedFist(map, false, 1.0f);
                map.put("arm_l", BonePose.rot(-28f, -16f, -22f));
                map.put("forearm_l", BonePose.rot(48f, 0f, 14f));
                applyClenchedFist(map, true, 1.0f);
                map.put("leg_r", BonePose.rot(96f, -18f, 16f));
                map.put("shin_r", BonePose.rot(-8f, 0f, 0f));
                map.put("leg_l", BonePose.rot(-14f, 12f, -4f));
                map.put("shin_l", BonePose.rot(-26f, 0f, 0f));
            }
            case UltraPlayerState.ACTION_SHIELD -> {
                if ("tiga".equals(state.heroId()) && "glitter".equals(form.id())) {
                    map.put("chest", BonePose.rot(8f, 0f, 0f));
                    map.put("arm_r", BonePose.rot(42f, -24f, 44f));
                    map.put("forearm_r", BonePose.rot(18f, 0f, 12f));
                    map.put("arm_l", BonePose.rot(42f, 24f, -44f));
                    map.put("forearm_l", BonePose.rot(18f, 0f, -12f));
                    applySplayedPalm(map, true);
                    applySplayedPalm(map, false);
                } else {
                    map.put("waist", BonePose.rot(-6f, 0f, 0f));
                    map.put("chest", BonePose.rot(-6f, 0f, 0f));
                    map.put("arm_r", BonePose.rot(76f, 16f, 10f));
                    map.put("forearm_r", BonePose.rot(24f, 0f, -14f));
                    map.put("hand_r", BonePose.rot(-28f, 0f, 0f));
                    map.put("arm_l", BonePose.rot(76f, -16f, -10f));
                    map.put("forearm_l", BonePose.rot(24f, 0f, 14f));
                    map.put("hand_l", BonePose.rot(-28f, 0f, 0f));
                    applySplayedPalm(map, true);
                    applySplayedPalm(map, false);
                }
            }
            default -> {
                float attackAnim = player.getAttackAnim(partial);
                if (attackAnim > 0.01f) {
                    TokusatsuChoreography.applyRawSwingChoreography(map, form, attackAnim);
                } else if (state.riseTicks() > 6) {
                    map.put("chest", BonePose.rot(6f, 0f, 0f));
                    map.put("arm_r", BonePose.rot(172f, 6f, 4f));
                    map.put("forearm_r", BonePose.rot(4f, 0f, 0f));
                    map.put("hand_r", BonePose.rot(0f, 0f, -10f));
                    applyClenchedFist(map, false, 1.0f);
                    map.put("arm_l", BonePose.rot(24f, -14f, -16f));
                    map.put("forearm_l", BonePose.rot(68f, 0f, 24f));
                    map.put("hand_l", BonePose.rot(0f, 0f, 10f));
                    applyClenchedFist(map, true, 1.0f);
                }
            }
        }
        return map;
    }

    public static void applyCanonicalHumanoidFlightPose(Map<String, BonePose> map, float headPitch, float headYaw) {
        TokusatsuChoreography.applyCanonicalHumanoidFlightPose(map, headPitch, headYaw);
    }

    private static void applyHeroCanonicalIdleStance(
            Map<String, BonePose> map,
            String heroId,
            UltraHeroSpec.UltraFormSpec form,
            float age,
            float breath,
            float w,
            float headPitch,
            float headYaw,
            boolean belialHoldingBattlenizer
    ) {
        TokusatsuChoreography.applyHeroCanonicalIdleStance(
                map, heroId, form, age, breath, w, headPitch, headYaw, belialHoldingBattlenizer);
    }

    public static void applyCanonicalBeamChoreography(
            Map<String, BonePose> map,
            String heroId,
            UltraHeroSpec.UltraFormSpec form,
            float elapsed,
            float age
    ) {
        TokusatsuChoreography.applyCanonicalBeamChoreography(
                map, heroId, form, elapsed, age);
    }

    private static void applyCanonicalSpecialSkillChoreography(
            Map<String, BonePose> map,
            String heroId,
            UltraHeroSpec.UltraFormSpec form,
            float elapsed
    ) {
        TokusatsuChoreography.applyCanonicalSpecialSkillChoreography(
                map, heroId, form, elapsed);
    }

    private static void renderCanonicalBeamKataTrails(
            PoseStack pose, MultiBufferSource buffers, float t, float elapsed,
            UltraPlayerState state, UltraHeroSpec.UltraFormSpec form, float onsetBoost
    ) {
        UltraHeroSpec.BeamSpec beam = form.beam();
        int outer = beam.outerColor();
        int r = (outer >>> 16) & 0xFF;
        int g = (outer >>> 8) & 0xFF;
        int b = outer & 0xFF;
        String hero = state.heroId();

        if (elapsed < 9.5f) {
            float fade = 1.0f - CosmicTransitionMath.smoothstep(5.0, 9.5, elapsed);
            int trailA = (int) (235 * fade);

            UltraHdrBloomPipeline.drawDualTexturedAdditive(WHITE_TEX, 1.50f, ribbonVc -> {
                if ("tiga".equals(hero) && beam.pose() == UltraHeroSpec.BeamPose.CROSS_L) {
                    float span = Mth.clamp(elapsed / 2.4f, 0.15f, 1.0f) * 1.42f;
                    pose.pushPose();
                    pose.translate(0.0f, 1.42f, -0.46f);
                    drawGlowingBar3D(pose.last().pose(), ribbonVc, -span, 0f, span, 0f, 0.14f * fade, r, g, b, trailA);
                    pose.popPose();
                } else if ("z".equals(hero)) {
                    float zProg = Mth.clamp(elapsed / 3.8f, 0.1f, 1.0f);
                    pose.pushPose();
                    pose.translate(0.0f, 1.38f, -0.58f);
                    Matrix4f mat = pose.last().pose();
                    drawGlowingBar3D(mat, ribbonVc, -0.52f, 0.48f, 0.52f, 0.48f, 0.085f, r, g, b, trailA);
                    if (zProg > 0.33f) {
                        drawGlowingBar3D(mat, ribbonVc, 0.52f, 0.48f, -0.52f, -0.48f, 0.095f, r, g, b, trailA);
                    }
                    if (zProg > 0.66f) {
                        drawGlowingBar3D(mat, ribbonVc, -0.52f, -0.48f, 0.54f, -0.48f, 0.085f, r, g, b, trailA);
                    }
                    pose.popPose();
                } else if ("mebius".equals(hero)) {
                    pose.pushPose();
                    pose.translate(0.0f, 1.38f, -0.52f);
                    Matrix4f mat = pose.last().pose();
                    int segs = 28;
                    for (int i = 0; i < segs; i++) {
                        float a0 = (float) (i * Math.PI * 2.0 / segs);
                        float a1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
                        float x0 = 0.62f * Mth.cos(a0), y0 = 0.26f * Mth.sin(2.0f * a0);
                        float x1 = 0.62f * Mth.cos(a1), y1 = 0.26f * Mth.sin(2.0f * a1);
                        drawGlowingBar3D(mat, ribbonVc, x0, y0, x1, y1, 0.065f, 255, 195, 65, trailA);
                    }
                    pose.popPose();
                } else if ("taro".equals(hero) || beam.pose() == UltraHeroSpec.BeamPose.BEAM_T) {
                    int[] rainbow = {0xFF4238, 0xFFD838, 0x38F2FF};
                    for (int k = 0; k < 3; k++) {
                        pose.pushPose();
                        float ry = 0.45f + ((elapsed * 0.22f + k * 0.52f) % 1.55f);
                        pose.translate(0f, ry, 0f);
                        pose.mulPose(Axis.XP.rotationDegrees(88f));
                        pose.mulPose(Axis.ZP.rotationDegrees(t * 28f * (k % 2 == 0 ? 1 : -1)));
                        drawAnnulusDisc(pose, ribbonVc, 0.52f, 0.86f, 20, (trailA << 24) | rainbow[k]);
                        pose.popPose();
                    }
                }
            });
        }

        UltraHdrBloomPipeline.drawDualTexturedAdditive(STAR_SPRITE, 1.45f, starVc -> {
            if (elapsed < 9.5f && "tiga".equals(hero) && beam.pose() == UltraHeroSpec.BeamPose.CROSS_L) {
                float fade = 1.0f - CosmicTransitionMath.smoothstep(5.0, 9.5, elapsed);
                pose.pushPose();
                pose.translate(0.0f, 1.42f, -0.46f);
                drawGlowSprite(pose.last().pose(), starVc, 0.45f * fade, 0xFFF4B8, (int) (235 * fade));
                pose.popPose();
            }
            pose.pushPose();
            if (beam.pose() == UltraHeroSpec.BeamPose.FOREHEAD) {
                pose.translate(0.0f, 1.83f, -0.34f);
            } else if (beam.pose() == UltraHeroSpec.BeamPose.CROSS_L || beam.pose() == UltraHeroSpec.BeamPose.BEAM_T) {
                pose.translate(0.08f, 1.33f, -0.44f);
            } else {
                pose.translate(0.0f, 1.33f, -0.46f);
            }

            float pulse = 0.82f + 0.18f * Mth.sin(t * 1.65f);
            float radius = (0.38f + 0.46f * onsetBoost) * pulse;
            int alpha = (int) Mth.clamp(185 + 70 * onsetBoost, 0, 255);

            pose.pushPose();
            pose.mulPose(Axis.ZP.rotationDegrees(t * 11f));
            drawGlowSprite(pose.last().pose(), starVc, radius * 1.25f, outer & 0xFFFFFF, alpha);
            pose.mulPose(Axis.ZP.rotationDegrees(-t * 18f + 45f));
            drawGlowSprite(pose.last().pose(), starVc, radius * 0.72f, 0xFFFFFF, alpha);
            pose.popPose();
            pose.popPose();
        });
    }

    private static void drawGlowingBar3D(
            Matrix4f mat, VertexConsumer vc,
            float x0, float y0, float x1, float y1, float halfThick,
            int r, int g, int b, int alpha
    ) {
        if (alpha <= 4) return;
        float dx = x1 - x0, dy = y1 - y0;
        float len = Mth.sqrt(dx * dx + dy * dy);
        if (len < 1.0e-4f) return;
        float nx = (-dy / len) * halfThick;
        float ny = (dx / len) * halfThick;

        vc.addVertex(mat, x0 - nx * 1.8f, y0 - ny * 1.8f, 0f).setColor(r, g, b, alpha / 2).setUv(0f, 0f).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat, x1 - nx * 1.8f, y1 - ny * 1.8f, 0f).setColor(r, g, b, alpha / 2).setUv(1f, 0f).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat, x1 + nx * 1.8f, y1 + ny * 1.8f, 0f).setColor(r, g, b, alpha / 2).setUv(1f, 1f).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat, x0 + nx * 1.8f, y0 + ny * 1.8f, 0f).setColor(r, g, b, alpha / 2).setUv(0f, 1f).setLight(LightTexture.FULL_BRIGHT);

        vc.addVertex(mat, x0 - nx * 0.65f, y0 - ny * 0.65f, -0.005f).setColor(255, 255, 255, alpha).setUv(0f, 0f).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat, x1 - nx * 0.65f, y1 - ny * 0.65f, -0.005f).setColor(255, 255, 255, alpha).setUv(1f, 0f).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat, x1 + nx * 0.65f, y1 + ny * 0.65f, -0.005f).setColor(255, 255, 255, alpha).setUv(1f, 1f).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat, x0 + nx * 0.65f, y0 + ny * 0.65f, -0.005f).setColor(255, 255, 255, alpha).setUv(0f, 1f).setLight(LightTexture.FULL_BRIGHT);
    }

    /**
     * V19.0 3D 四大流派空手连续 QTE 破空刀光、黄金 QTE 共鸣双音爆环、刚力 360° 震踏波与燕式飞踢马赫音爆锥！
     */
    private static void renderCombatSlashAndKickVfx(
            PoseStack pose, MultiBufferSource buffers, float age, float partial,
            UltraPlayerState state, UltraHeroSpec.UltraFormSpec form
    ) {
        int act = state.actionState();
        CombatStyle style = form.special().combatStyle();
        int outer = (style == CombatStyle.DARK_HALBERD) ? 0xFFE61E48 : form.special().outerColor();
        int r = (outer >>> 16) & 0xFF;
        int g = (outer >>> 8) & 0xFF;
        int b = outer & 0xFF;

        if (act == UltraPlayerState.ACTION_DASH_KICK || act == UltraPlayerState.ACTION_QTE_AIR) {
            UltraHdrBloomPipeline.drawDualTexturedAdditive(WHITE_TEX, 1.40f, vc -> {
                pose.pushPose();
                pose.translate(0.0f, 1.05f, -0.95f);
                pose.mulPose(Axis.XP.rotationDegrees(-90f));
                pose.mulPose(Axis.YP.rotationDegrees(age * 42f));
                drawCylinderColumn(pose, vc, 0.90f, 2.55f, (205 << 24) | (outer & 0xFFFFFF));
                drawCylinderColumn(pose, vc, 0.40f, 2.15f, 0xEEFFFFFF);
                pose.popPose();

                pose.pushPose();
                pose.translate(0.0f, 1.05f, -0.65f);
                pose.mulPose(Axis.ZP.rotationDegrees(age * 36f));
                drawAnnulusDisc(pose, vc, 0.55f, 1.38f, 20, (210 << 24) | (outer & 0xFFFFFF));
                pose.popPose();
            });
            return;
        }

        float maxT = UltraPlayerState.actionTotalDuration(act);
        float prog = Mth.clamp(1.0f - ((state.actionTicks() - partial) / maxT), 0.0f, 1.0f);
        float fade = Mth.sin(prog * (float) Math.PI);
        if (fade <= 0.04f) return;

        UltraHdrBloomPipeline.drawDualTexturedAdditive(WHITE_TEX, 1.42f, vc -> {
            // 1. 主体新月刀光 / 十字光刃 / 暗雷撕裂三爪痕
            if (act == UltraPlayerState.ACTION_QTE_4 && style == CombatStyle.AGILE_BLADE) {
                // 零距离穿心十字光刃闪：双正交交叉新月光刃！
                for (float tilt : new float[]{34f, -34f}) {
                    pose.pushPose();
                    pose.translate(0.0f, 1.28f, -0.35f);
                    pose.mulPose(Axis.ZP.rotationDegrees(tilt));
                    pose.mulPose(Axis.YP.rotationDegrees(-42f + prog * 96f));
                    drawSweptCrescentArc(pose.last().pose(), vc, 0.95f, 1.85f, 2.35f, r, g, b, (int) (240 * fade));
                    pose.popPose();
                }
            } else if (style == CombatStyle.DARK_HALBERD && UltraPlayerState.isQteComboAction(act)) {
                // 贝利亚三道平行撕裂魔爪绯红暗雷弧
                for (int claw = -1; claw <= 1; claw++) {
                    pose.pushPose();
                    pose.translate(0.0f, 1.26f + claw * 0.14f, -0.28f);
                    pose.mulPose(Axis.ZP.rotationDegrees(18f + claw * 6f));
                    pose.mulPose(Axis.YP.rotationDegrees(-36f + prog * 92f));
                    drawSweptCrescentArc(pose.last().pose(), vc, 0.92f, 1.62f, 2.05f, 235, 24, 68, (int) (225 * fade));
                    pose.popPose();
                }
            } else {
                pose.pushPose();
                pose.translate(0.0f, 1.26f, -0.25f);
                float zTilt = switch (act) {
                    case UltraPlayerState.ACTION_MELEE_2, UltraPlayerState.ACTION_QTE_3 -> -24f;
                    case UltraPlayerState.ACTION_QTE_1 -> -12f;
                    case UltraPlayerState.ACTION_QTE_4 -> 32f;
                    default -> 16f;
                };
                pose.mulPose(Axis.ZP.rotationDegrees(zTilt));
                pose.mulPose(Axis.YP.rotationDegrees(-35f + prog * 95f));
                float rOut = (act == UltraPlayerState.ACTION_QTE_4) ? 1.88f : 1.62f;
                drawSweptCrescentArc(pose.last().pose(), vc, 0.92f, rOut, 2.15f, r, g, b, (int) (232 * fade));
                pose.popPose();
            }

            // 2. 黄金 QTE 完美共鸣触发：身前出招平面扩散倾斜 66° 的纤细金青双层超音速音爆波纹环（不遮挡头部面罩雕塑）
            if (UltraPlayerState.isQteComboAction(act) && state.lastQtePerfect()) {
                pose.pushPose();
                pose.translate(0.0f, 1.02f, -0.92f);
                pose.mulPose(Axis.XP.rotationDegrees(66f));
                pose.mulPose(Axis.ZP.rotationDegrees(age * 38f));
                float ringR = 0.52f + prog * 1.48f;
                int ringA = (int) (165 * (1.0f - prog * 0.78f));
                drawAnnulusDisc(pose, vc, ringR * 0.88f, ringR, 36, (ringA << 24) | 0xFFDF58);
                drawAnnulusDisc(pose, vc, ringR * 0.64f, ringR * 0.74f, 36, (ringA << 24) | 0x58F4FF);
                pose.popPose();
            }

            // 3. 刚力重装流 / 第 4 段过肩震地摔投：脚下扩散 360° 震地冲击波环
            if ((style == CombatStyle.POWERHOUSE && (act == UltraPlayerState.ACTION_QTE_4
                    || act == UltraPlayerState.ACTION_QTE_2
                    || act == UltraPlayerState.ACTION_MELEE_1
                    || act == UltraPlayerState.ACTION_MELEE_2))
                    || (style == CombatStyle.BALANCED && act == UltraPlayerState.ACTION_QTE_4)) {
                pose.pushPose();
                pose.translate(0.0f, 0.08f, 0.0f);
                pose.mulPose(Axis.XP.rotationDegrees(90f));
                float maxSlam = (act == UltraPlayerState.ACTION_QTE_4) ? 3.25f : 2.25f;
                float slamR = 0.65f + prog * maxSlam;
                drawAnnulusDisc(pose, vc, slamR * 0.72f, slamR, 26, ((int) (225 * (1f - prog)) << 24) | (outer & 0xFFFFFF));
                pose.popPose();
            }
        });
    }

    private static void drawSweptCrescentArc(
            Matrix4f mat, VertexConsumer vc, float rIn, float rOut, float spanRad, int r, int g, int b, int alpha
    ) {
        int segs = 14;
        for (int i = 0; i < segs; i++) {
            float t0 = (float) i / segs;
            float t1 = (float) (i + 1) / segs;
            float a0 = -spanRad * 0.5f + spanRad * t0;
            float a1 = -spanRad * 0.5f + spanRad * t1;
            float w0 = Mth.sin(t0 * (float) Math.PI);
            float w1 = Mth.sin(t1 * (float) Math.PI);

            float xIn0 = -Mth.sin(a0) * rIn, zIn0 = -Mth.cos(a0) * rIn;
            float xIn1 = -Mth.sin(a1) * rIn, zIn1 = -Mth.cos(a1) * rIn;
            float rm0 = Mth.lerp(0.72f, rIn, rOut);
            float rm1 = Mth.lerp(0.72f, rIn, rOut);
            float xMid0 = -Mth.sin(a0) * rm0, zMid0 = -Mth.cos(a0) * rm0;
            float xMid1 = -Mth.sin(a1) * rm1, zMid1 = -Mth.cos(a1) * rm1;
            float xOut0 = -Mth.sin(a0) * (rIn + (rOut - rIn) * (0.45f + 0.55f * w0));
            float zOut0 = -Mth.cos(a0) * (rIn + (rOut - rIn) * (0.45f + 0.55f * w0));
            float xOut1 = -Mth.sin(a1) * (rIn + (rOut - rIn) * (0.45f + 0.55f * w1));
            float zOut1 = -Mth.cos(a1) * (rIn + (rOut - rIn) * (0.45f + 0.55f * w1));

            int a0i = (int) (alpha * w0);
            int a1i = (int) (alpha * w1);

            vc.addVertex(mat, xIn0, 0f, zIn0).setColor(r, g, b, 0).setUv(0f, 0f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, xMid0, 0f, zMid0).setColor(r, g, b, a0i).setUv(1f, 0f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, xMid1, 0f, zMid1).setColor(r, g, b, a1i).setUv(1f, 1f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, xIn1, 0f, zIn1).setColor(r, g, b, 0).setUv(0f, 1f).setLight(LightTexture.FULL_BRIGHT);

            vc.addVertex(mat, xMid0, 0f, zMid0).setColor(255, 255, 255, a0i).setUv(0f, 0f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, xOut0, 0f, zOut0).setColor(r, g, b, a0i / 2).setUv(1f, 0f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, xOut1, 0f, zOut1).setColor(r, g, b, a1i / 2).setUv(1f, 1f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, xMid1, 0f, zMid1).setColor(255, 255, 255, a1i).setUv(0f, 1f).setLight(LightTexture.FULL_BRIGHT);
        }
    }

    private static void renderUltraShield(
            PoseStack pose, MultiBufferSource buffers, float t,
            UltraPlayerState state, UltraHeroSpec.UltraFormSpec form
    ) {
        String hero = state.heroId();
        String fId = form.id();
        int color = form.special().outerColor();
        int cr = (color >>> 16) & 0xFF;
        int cg = (color >>> 8) & 0xFF;
        int cb = color & 0xFF;

        boolean supremeDome = ("tiga".equals(hero) && "glitter".equals(fId))
                || ("zero".equals(hero) && "ultimate".equals(fId))
                || ("z".equals(hero) && "delta_rise_claw".equals(fId));
        boolean flameVortex = "taro".equals(hero)
                || ("orb".equals(hero) && "burnmite".equals(fId))
                || ("mebius".equals(hero) && "brave".equals(fId));
        boolean darkVortex = "belial".equals(hero);
        boolean lightWingDomain = "nexus".equals(hero) && ("junis_blue".equals(fId) || "noa".equals(fId));
        boolean galaxyShield = "max".equals(hero) && "galaxy".equals(fId);
        boolean knightShield = "hikari".equals(hero);

        UltraHdrBloomPipeline.drawDualTexturedAdditive(WHITE_TEX, 1.38f, vc -> {
            if (lightWingDomain) {
                pose.pushPose();
                pose.translate(0.0f, 1.18f, 0.12f);
                Matrix4f mat = pose.last().pose();
                for (int side : new int[]{-1, 1}) {
                    for (int feather = 0; feather < 5; feather++) {
                        float f = feather / 4.0f;
                        float rootX = side * (0.08f + f * 0.08f);
                        float rootY = 0.03f - f * 0.055f;
                        float bendX = side * (0.58f + f * 0.18f);
                        float bendY = 0.20f + f * 0.04f;
                        float tipX = side * (1.52f - f * 0.16f);
                        float tipY = 0.58f - f * 0.19f;
                        float halfW = 0.11f - f * 0.012f;
                        emitShieldQuad(mat, vc,
                                rootX, rootY - halfW, 0.04f,
                                bendX, bendY - halfW * 0.72f, 0.02f,
                                tipX, tipY, 0.0f,
                                bendX, bendY + halfW * 0.72f, -0.02f,
                                cr, cg, cb, 155);
                        emitShieldQuad(mat, vc,
                                rootX, rootY - halfW * 0.40f, 0.07f,
                                bendX, bendY - halfW * 0.30f, 0.05f,
                                tipX * 0.88f, tipY, 0.02f,
                                bendX, bendY + halfW * 0.30f, 0.01f,
                                255, 255, 255, 205);
                    }
                }
                pose.popPose();

                pose.pushPose();
                pose.translate(0.0f, 0.06f, 0.0f);
                pose.mulPose(Axis.XP.rotationDegrees(90f));
                pose.mulPose(Axis.ZP.rotationDegrees(t * 18f));
                float ring = 1.38f + 0.10f * Mth.sin(t * 0.55f);
                drawAnnulusDisc(pose, vc, ring * 0.88f, ring, 30, (150 << 24) | (color & 0xFFFFFF));
                drawAnnulusDisc(pose, vc, ring * 0.68f, ring * 0.74f, 30, (115 << 24) | 0xFFFFFF);
                pose.popPose();
                return;
            }

            if (galaxyShield) {
                pose.pushPose();
                pose.translate(0.0f, 1.08f, 0.0f);
                float pulse = 0.96f + 0.05f * Mth.sin(t * 0.60f);
                drawEllipsoid(pose, vc, 1.22f * pulse, 1.42f * pulse, 1.22f * pulse, 16, 10, (42 << 24) | (color & 0xFFFFFF));
                pose.pushPose();
                pose.mulPose(Axis.XP.rotationDegrees(90f));
                pose.mulPose(Axis.ZP.rotationDegrees(t * 24f));
                drawAnnulusDisc(pose, vc, 1.14f, 1.42f, 24, (180 << 24) | (color & 0xFFFFFF));
                drawAnnulusDisc(pose, vc, 0.50f, 0.56f, 20, 0xB8FFFFFF);
                pose.popPose();
                pose.translate(0.0f, 0.0f, -0.66f);
                pose.mulPose(Axis.ZP.rotationDegrees(-t * 32f));
                drawAnnulusDisc(pose, vc, 0.78f, 0.94f, 24, (160 << 24) | 0xFFFFFFFF);
                pose.popPose();
                return;
            }

            if (knightShield) {
                pose.pushPose();
                pose.translate(0.0f, 1.12f, -0.82f);
                float pulse = 0.96f + 0.05f * Mth.sin(t * 0.72f);
                drawEllipsoid(pose, vc, 1.06f * pulse, 1.34f * pulse, 0.28f, 14, 8, (36 << 24) | (color & 0xFFFFFF));
                pose.mulPose(Axis.ZP.rotationDegrees(t * 46f));
                drawAnnulusDisc(pose, vc, 0.92f * pulse, 1.08f * pulse, 28, (188 << 24) | (color & 0xFFFFFF));
                pose.mulPose(Axis.ZP.rotationDegrees(-t * 84f));
                drawAnnulusDisc(pose, vc, 0.48f * pulse, 0.58f * pulse, 20, (155 << 24) | 0xFFFFFFFF);
                pose.popPose();
                return;
            }

            if (supremeDome) {
                pose.pushPose();
                pose.translate(0.0f, 1.08f, 0.0f);
                float pulse = 0.96f + 0.05f * Mth.sin(t * 0.55f);
                pose.pushPose();
                pose.mulPose(Axis.YP.rotationDegrees(t * 10f));
                drawEllipsoid(pose, vc, 1.25f * pulse, 1.42f * pulse, 1.25f * pulse, 16, 10, (92 << 24) | (color & 0xFFFFFF));
                pose.popPose();

                pose.pushPose();
                pose.mulPose(Axis.XP.rotationDegrees(72f));
                pose.mulPose(Axis.ZP.rotationDegrees(t * 22f));
                drawAnnulusDisc(pose, vc, 1.28f, 1.68f, 24, (195 << 24) | (color & 0xFFFFFF));
                pose.mulPose(Axis.YP.rotationDegrees(64f));
                drawAnnulusDisc(pose, vc, 1.26f, 1.56f, 24, 0xB8FFFFFF);
                pose.popPose();
                pose.popPose();
                return;
            }

            if (flameVortex || darkVortex) {
                int secRgb = darkVortex ? 0xFF2850 : 0xFFE066;
                for (int k = 0; k < 4; k++) {
                    pose.pushPose();
                    float h = 0.22f + k * 0.52f;
                    float rRing = 0.85f + k * 0.16f + 0.08f * Mth.sin(t * 0.8f + k);
                    pose.translate(0.0f, h, 0.0f);
                    pose.mulPose(Axis.XP.rotationDegrees(90f));
                    pose.mulPose(Axis.ZP.rotationDegrees((darkVortex ? -1f : 1f) * (t * 32f + k * 55f)));
                    int ringCol = (k % 2 == 0) ? (color & 0xFFFFFF) : secRgb;
                    drawAnnulusDisc(pose, vc, rRing * 0.72f, rRing * 1.18f, 20, (190 << 24) | ringCol);
                    pose.popPose();
                }
                return;
            }

            pose.pushPose();
            pose.translate(0.0f, 1.18f, -1.02f);
            Matrix4f mat = pose.last().pose();
            final int cols = 24;
            final int rows = 30;
            final float halfW = 0.90f;
            final float halfH = 1.14f;

            for (int ix = 0; ix < cols; ix++) {
                float u0 = (float) ix / cols;
                float u1 = (float) (ix + 1) / cols;
                for (int iy = 0; iy < rows; iy++) {
                    float v0 = (float) iy / rows;
                    float v1 = (float) (iy + 1) / rows;

                    emitWaterRippleBarrierVert(mat, vc, u0, v0, halfW, halfH, t, cr, cg, cb);
                    emitWaterRippleBarrierVert(mat, vc, u1, v0, halfW, halfH, t, cr, cg, cb);
                    emitWaterRippleBarrierVert(mat, vc, u1, v1, halfW, halfH, t, cr, cg, cb);
                    emitWaterRippleBarrierVert(mat, vc, u0, v1, halfW, halfH, t, cr, cg, cb);
                }
            }
            pose.popPose();
        });
    }

    private static void emitWaterRippleBarrierVert(
            Matrix4f mat, VertexConsumer vc,
            float u, float v, float halfW, float halfH, float t,
            int cr, int cg, int cb
    ) {
        float nx = u * 2.0f - 1.0f;
        float ny = v * 2.0f - 1.0f;
        float x = nx * halfW;
        float y = ny * halfH;

        float dL = Mth.sqrt((nx + 0.28f) * (nx + 0.28f) + (ny - 0.06f) * (ny - 0.06f));
        float dR = Mth.sqrt((nx - 0.28f) * (nx - 0.28f) + (ny - 0.06f) * (ny - 0.06f));
        float dC = Mth.sqrt(nx * nx + ny * ny * 1.15f);

        float waveL = Mth.sin(dL * 14.0f - t * 0.92f);
        float waveR = Mth.sin(dR * 14.0f - t * 0.92f + 0.6f);
        float waveC = Mth.cos(dC * 9.5f - t * 0.68f);
        float caustics = 0.5f + 0.5f * (waveL * 0.42f + waveR * 0.42f + waveC * 0.28f);
        caustics = Mth.clamp(caustics, 0.0f, 1.0f);
        float crest = caustics * caustics;

        float z = (x * x) * 0.24f + (y * y) * 0.055f + (caustics - 0.5f) * 0.022f;

        float superDist = (float) Math.pow(Math.pow(Math.abs(nx), 3.6) + Math.pow(Math.abs(ny), 3.6), 1.0 / 3.6);
        float outerFeather = 1.0f - CosmicTransitionMath.smoothstep(0.86, 1.00, superDist);
        float softRimBand = CosmicTransitionMath.smoothstep(0.66, 0.86, superDist) * outerFeather;
        float palmGlow = (float) (Math.exp(-dL * dL * 11.0) + Math.exp(-dR * dR * 11.0)) * 0.45f;

        float intensity = Mth.clamp((0.20f + 0.48f * crest + 0.62f * softRimBand + palmGlow) * outerFeather, 0.0f, 1.0f);
        int alpha = (int) (intensity * 215.0f);

        float whiteMix = Mth.clamp(crest * 0.55f + softRimBand * 0.65f + palmGlow * 0.70f, 0.0f, 1.0f);
        int rr = (int) Mth.lerp(whiteMix, cr, 255);
        int gg = (int) Mth.lerp(whiteMix, cg, 255);
        int bb = (int) Mth.lerp(whiteMix, cb, 255);

        vc.addVertex(mat, x, y, z).setColor(rr, gg, bb, alpha).setUv(u, v).setLight(LightTexture.FULL_BRIGHT);
    }

    /**
     * V19.0 跨宇宙超级红球（3 档 440 m/s 升级为 12.5x 白金流火等离子长彗尾 + 双层黄金超音速马赫激波环）！
     */
    private static void renderSuperRedTravelSphere(
            PoseStack pose,
            MultiBufferSource buffers,
            float t,
            float yaw,
            float pitch,
            UltraPlayerState state,
            float scale
    ) {
        if (buffers instanceof MultiBufferSource.BufferSource bs) {
            bs.endBatch();
        }
        pose.pushPose();
        pose.translate(0.0, 0.95 * scale, 0.0);
        pose.mulPose(Axis.YP.rotationDegrees(180f - yaw));
        pose.mulPose(Axis.XP.rotationDegrees(-pitch));

        float pulse = 0.94f + 0.06f * Mth.sin(t * 0.72f);
        int gear = state.spaceSpeedGear();
        float bloomGain = (gear >= 4) ? 1.56f : ((gear >= 3) ? 1.38f : 1.18f);

        UltraHdrBloomPipeline.drawDualTexturedAdditive(WHITE_TEX, bloomGain, vc -> {
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(t * 22f));
            drawEllipsoid(pose, vc, 0.52f * scale * pulse, 0.52f * scale * pulse, 0.58f * scale * pulse, 18, 12, 0xF5FFF8E2);
            pose.popPose();

            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-t * 28f));
            pose.mulPose(Axis.ZP.rotationDegrees(t * 14f));
            drawEllipsoid(pose, vc, 0.85f * scale, 0.85f * scale, 0.96f * scale, 22, 14, 0xECFF1A22);
            pose.popPose();

            pose.pushPose();
            pose.mulPose(Axis.XP.rotationDegrees(t * 19f));
            drawEllipsoid(pose, vc, 1.10f * scale * pulse, 1.10f * scale * pulse, 1.24f * scale * pulse, 20, 12, 0x94FF5218);
            pose.popPose();

            pose.pushPose();
            pose.translate(0f, 0f, -0.18f * scale);
            pose.mulPose(Axis.ZP.rotationDegrees(t * (gear >= 3 ? 48f : 32f)));
            drawAnnulusDisc(pose, vc, 0.96f * scale, (1.28f + gear * 0.20f) * scale, 22, 0xC8FF6A28);
            if (gear >= 2) {
                pose.mulPose(Axis.XP.rotationDegrees(72f));
                drawAnnulusDisc(pose, vc, 1.02f * scale, (1.38f + gear * 0.22f) * scale, 22, 0xA4FFD668);
            }
            pose.popPose();

            // V19.0 3 档超光速双层黄金马赫激波环
            if (gear >= 3) {
                for (int m = 0; m < 2; m++) {
                    pose.pushPose();
                    float zOff = (0.35f + m * 1.45f) * scale;
                    float rRing = (1.35f + m * 0.45f) * scale * pulse;
                    pose.translate(0f, 0f, zOff);
                    pose.mulPose(Axis.ZP.rotationDegrees((m == 0 ? 1f : -1f) * t * 44f));
                    drawAnnulusDisc(pose, vc, rRing * 0.76f, rRing * 1.16f, 24, m == 0 ? 0xD8FFE27A : 0xB8FF4424);
                    pose.popPose();
                }
            }

            float tailLen = switch (gear) {
                case 2 -> 5.2f * scale;
                case 3 -> 12.5f * scale;
                case 4 -> 18.5f * scale;
                default -> 2.6f * scale;
            };
            pose.pushPose();
            pose.translate(0f, 0f, 0.55f * scale);
            pose.mulPose(Axis.XP.rotationDegrees(90f));
            drawCylinderColumn(pose, vc, (gear >= 3 ? 0.84f : 0.72f) * scale, tailLen, 0xC6FF2228);
            drawCylinderColumn(pose, vc, (gear >= 3 ? 0.46f : 0.38f) * scale, tailLen * 0.82f, 0xDCFFE082);
            if (gear >= 3) {
                drawCylinderColumn(pose, vc, 0.22f * scale, tailLen * 0.62f, 0xEEFFFFFF);
            }
            pose.popPose();

            if (state.warpChargeTicks() > 0) {
                float prog = Mth.clamp(state.warpChargeTicks() / (float) UltraPlayerState.WARP_CHARGE_TICKS_REQUIRED, 0.05f, 1.0f);
                var targetPlanet = SpaceTravelManager.PLANETS.get(state.cosmicTargetIndex());
                int portalGlow = (targetPlanet.glowColor() & 0xFFFFFF) | 0xD8000000;

                pose.pushPose();
                pose.translate(0f, 0f, -2.85f * scale);
                float portalR = (0.65f + 2.15f * prog) * scale;

                pose.pushPose();
                pose.mulPose(Axis.ZP.rotationDegrees(t * 48f));
                drawAnnulusDisc(pose, vc, portalR * 0.72f, portalR * 1.15f, 24, 0xE2FF2630);
                pose.popPose();

                pose.pushPose();
                pose.mulPose(Axis.ZP.rotationDegrees(-t * 36f));
                drawAnnulusDisc(pose, vc, portalR * 0.45f, portalR * 0.82f, 24, portalGlow);
                drawAnnulusDisc(pose, vc, 0.0f, portalR * 0.46f, 20, 0xAAFFF8E6);
                pose.popPose();

                pose.popPose();
            }
        });

        pose.popPose();
    }

    private static void drawAnnulusDisc(PoseStack pose, VertexConsumer vc, float rIn, float rOut, int segs, int argb) {
        Matrix4f mat = pose.last().pose();
        int a = (argb >>> 24) & 0xFF, cr = (argb >>> 16) & 0xFF, cg = (argb >>> 8) & 0xFF, cb = argb & 0xFF;
        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * Math.PI * 2.0 / segs);
            float a1 = (float) ((i + 1) * Math.PI * 2.0 / segs);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0);
            float c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            vc.addVertex(mat, c0 * rIn, s0 * rIn, 0f).setColor(cr, cg, cb, a).setUv(0f, 0f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, c0 * rOut, s0 * rOut, 0f).setColor(cr, cg, cb, 18).setUv(1f, 0f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, c1 * rOut, s1 * rOut, 0f).setColor(cr, cg, cb, 18).setUv(1f, 1f).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, c1 * rIn, s1 * rIn, 0f).setColor(cr, cg, cb, a).setUv(0f, 1f).setLight(LightTexture.FULL_BRIGHT);
        }
    }

    private static void emitShieldQuad(Matrix4f mat, VertexConsumer vc,
                                       float x0, float y0, float z0,
                                       float x1, float y1, float z1,
                                       float x2, float y2, float z2,
                                       float x3, float y3, float z3,
                                       int cr, int cg, int cb, int a) {
        vc.addVertex(mat, x0, y0, z0).setColor(cr, cg, cb, a).setUv(0f, 0f).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat, x1, y1, z1).setColor(cr, cg, cb, a).setUv(1f, 0f).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat, x2, y2, z2).setColor(cr, cg, cb, a).setUv(1f, 1f).setLight(LightTexture.FULL_BRIGHT);
        vc.addVertex(mat, x3, y3, z3).setColor(cr, cg, cb, a).setUv(0f, 1f).setLight(LightTexture.FULL_BRIGHT);
    }

    private static void renderBelialHeldBattlenizer(
            PoseStack pose,
            MultiBufferSource buffers,
            int packedLight,
            Map<String, BonePose> poses
    ) {
        UltraHeroSpec belialSpec = UltraHeroRegistry.get("belial");
        if (belialSpec == null) return;

        BonePose chestP = poses.getOrDefault("chest", BonePose.rot(0f, 0f, 0f));
        BonePose armP = poses.getOrDefault("arm_r", BonePose.rot(0f, 0f, 0f));
        BonePose foreP = poses.getOrDefault("forearm_r", BonePose.rot(0f, 0f, 0f));

        pose.pushPose();
        pose.translate(0.0f, 18.2f / 16f, 0.0f);
        if (chestP.ryDeg() != 0f) pose.mulPose(Axis.YP.rotationDegrees(chestP.ryDeg()));
        if (chestP.rxDeg() != 0f) pose.mulPose(Axis.XP.rotationDegrees(chestP.rxDeg()));

        pose.translate(5.75f / 16f, (22.2f - 18.2f) / 16f, 0.0f);
        if (armP.rzDeg() != 0f) pose.mulPose(Axis.ZP.rotationDegrees(armP.rzDeg()));
        if (armP.ryDeg() != 0f) pose.mulPose(Axis.YP.rotationDegrees(armP.ryDeg()));
        if (armP.rxDeg() != 0f) pose.mulPose(Axis.XP.rotationDegrees(armP.rxDeg()));

        pose.translate(0.0f, (17.6f - 22.2f) / 16f, 0.0f);
        if (foreP.rzDeg() != 0f) pose.mulPose(Axis.ZP.rotationDegrees(foreP.rzDeg()));
        if (foreP.ryDeg() != 0f) pose.mulPose(Axis.YP.rotationDegrees(foreP.ryDeg()));
        if (foreP.rxDeg() != 0f) pose.mulPose(Axis.XP.rotationDegrees(foreP.rxDeg()));

        pose.translate(0.0f, (13.0f - 17.6f) / 16f, -0.02f);
        pose.mulPose(Axis.XP.rotationDegrees(78f));
        pose.scale(1.12f, 1.12f, 1.12f);
        pose.translate(0.0f, -8.0f / 16f, 0.0f);

        UltraTransformerItemRenderer.renderDevice3D(
                "giga_battlenizer", belialSpec, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND,
                pose, buffers, packedLight, OverlayTexture.NO_OVERLAY, true
        );
        pose.popPose();
    }

    private static void drawEllipsoid(PoseStack pose, VertexConsumer vc,
                                      float rx, float ry, float rz, int slices, int stacks, int argb) {
        var mat = pose.last().pose();
        int a = (argb >>> 24) & 0xFF, cr = (argb >>> 16) & 0xFF, cg = (argb >>> 8) & 0xFF, cb = argb & 0xFF;
        for (int i = 0; i < stacks; i++) {
            double p0 = Math.PI * (i / (double) stacks);
            double p1 = Math.PI * ((i + 1) / (double) stacks);
            for (int j = 0; j < slices; j++) {
                double t0 = Math.PI * 2.0 * (j / (double) slices);
                double t1 = Math.PI * 2.0 * ((j + 1) / (double) slices);
                addEllipsoidVert(mat, vc, rx, ry, rz, p0, t0, cr, cg, cb, a);
                addEllipsoidVert(mat, vc, rx, ry, rz, p1, t0, cr, cg, cb, a);
                addEllipsoidVert(mat, vc, rx, ry, rz, p1, t1, cr, cg, cb, a);
                addEllipsoidVert(mat, vc, rx, ry, rz, p0, t1, cr, cg, cb, a);
            }
        }
    }

    private static void addEllipsoidVert(Matrix4f mat, VertexConsumer vc,
                                         float rx, float ry, float rz, double phi, double theta,
                                         int cr, int cg, int cb, int a) {
        float x = (float) (Math.sin(phi) * Math.cos(theta)) * rx;
        float y = (float) Math.cos(phi) * ry;
        float z = (float) (Math.sin(phi) * Math.sin(theta)) * rz;
        vc.addVertex(mat, x, y, z).setColor(cr, cg, cb, a).setUv(0.5f, 0.5f).setLight(LightTexture.FULL_BRIGHT);
    }

    private static void renderRiseColumn(PoseStack pose, MultiBufferSource buffers, float t, int color, float prog) {
        if (buffers instanceof MultiBufferSource.BufferSource bs) {
            bs.endBatch();
        }
        pose.pushPose();
        pose.mulPose(Axis.YP.rotationDegrees(t * 22f));
        float r = 1.65f * (1.25f - prog * 0.5f);
        int alpha = (int) ((1.0f - prog) * 185);
        int c = (alpha << 24) | (color & 0xFFFFFF);
        int coreC = ((int) ((1.0f - prog) * 210) << 24) | 0xFFFFFF;
        UltraHdrBloomPipeline.drawDualTexturedAdditive(WHITE_TEX, 1.15f, vc -> {
            drawCylinderColumn(pose, vc, r, 11.5f, c);
            drawCylinderColumn(pose, vc, r * 0.48f, 10.5f, coreC);
        });
        pose.popPose();
    }

    private static void drawCylinderColumn(PoseStack pose, VertexConsumer vc, float r, float h, int argb) {
        var mat = pose.last().pose();
        int a = (argb >>> 24) & 0xFF, cr = (argb >>> 16) & 0xFF, cg = (argb >>> 8) & 0xFF, cb = argb & 0xFF;
        int segs = 18;
        for (int i = 0; i < segs; i++) {
            float a0 = (float) (i * Math.PI * 2 / segs);
            float a1 = (float) ((i + 1) * Math.PI * 2 / segs);
            float x0 = Mth.cos(a0) * r, z0 = Mth.sin(a0) * r;
            float x1 = Mth.cos(a1) * r, z1 = Mth.sin(a1) * r;
            vc.addVertex(mat, x0, 0, z0).setColor(cr, cg, cb, a).setUv(0, 0).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, x1, 0, z1).setColor(cr, cg, cb, a).setUv(1, 0).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, x1 * 0.12f, h, z1 * 0.12f).setColor(cr, cg, cb, 0).setUv(1, 1).setLight(LightTexture.FULL_BRIGHT);
            vc.addVertex(mat, x0 * 0.12f, h, z0 * 0.12f).setColor(cr, cg, cb, 0).setUv(0, 1).setLight(LightTexture.FULL_BRIGHT);
        }
    }
}
