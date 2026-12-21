package cn.aca.ultraman.client.render;

import cn.aca.ultraman.client.geo.BedrockGeoLoader;
import cn.aca.ultraman.client.geo.BedrockGeoModel;
import cn.aca.ultraman.client.geo.BedrockGeoModel.BonePose;
import cn.aca.ultraman.entity.kaiju.KaijuEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import java.util.HashMap;
import java.util.Map;

/**
 * 15 只怪兽通用高精度渲染器（V6.0 集成圆谷特摄中招硬直定格与火花大爆炸演出，零玩家相机干扰）。
 */
public class KaijuRenderer extends EntityRenderer<KaijuEntity> {
    public KaijuRenderer(EntityRendererProvider.Context ctx) {
        super(ctx);
        this.shadowRadius = 1.2f;
    }

    @Override
    public void render(KaijuEntity entity, float yaw, float partialTick, PoseStack pose,
                       MultiBufferSource buffers, int packedLight) {
        String id = entity.modelId();
        ResourceLocation geoLoc = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "geo/kaiju/" + id + ".geo.json");
        ResourceLocation texLoc = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/entity/kaiju/" + id + ".png");
        ResourceLocation glowLoc = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/entity/kaiju/" + id + "_glowmask.png");

        boolean tokusatsuDying = entity.isInTokusatsuDeath();
        float deathAge = tokusatsuDying ? entity.smoothTokusatsuDeathAge(partialTick) : 0.0f;
        this.shadowRadius = (tokusatsuDying && deathAge > KaijuEntity.TOKUSATSU_FREEZE_TICKS) ? 0.0f : 1.2f;

        BedrockGeoModel model = BedrockGeoLoader.load(geoLoc);
        // 在定格期 (0..18.5 ticks) 渲染硬直仰头定格怪兽与体内过载高光；起爆后怪兽本体化作火球与漫天金火花！
        if (model != null && (!tokusatsuDying || deathAge <= KaijuEntity.TOKUSATSU_FREEZE_TICKS + 0.5f)) {
            pose.pushPose();
            float s = entity.renderScale();
            if (tokusatsuDying) {
                // 仅怪兽模型自身发生高频临界过载微颤，绝不晃动玩家镜头！
                float jitterAmp = 0.03f + 0.06f * (deathAge / KaijuEntity.TOKUSATSU_FREEZE_TICKS);
                pose.translate(Mth.sin(deathAge * 7.8f) * jitterAmp, 0.0f, Mth.cos(deathAge * 8.6f) * jitterAmp);
            }
            pose.scale(s, s, s);
            float bodyYaw = Mth.rotLerp(partialTick, entity.yBodyRotO, entity.yBodyRot);
            pose.mulPose(Axis.YP.rotationDegrees(180f - bodyYaw));

            Map<String, BonePose> poses = new HashMap<>();
            if (tokusatsuDying) {
                // 圆谷特摄经典中招硬直定格：整体微后仰 + 双臂受创张开锁死，彻底冻结迈步与摆尾动画！
                pose.mulPose(Axis.XP.rotationDegrees(-9.5f));
                poses.put("head", BonePose.rot(-16f, 0f, 0f));
                poses.put("arm_l", BonePose.rot(-36f, -16f, -24f));
                poses.put("arm_r", BonePose.rot(-36f, 16f, 24f));
                poses.put("leg_l", BonePose.rot(8f, 0f, -4f));
                poses.put("leg_r", BonePose.rot(-6f, 0f, 4f));
                poses.put("tail1", BonePose.rot(-10f, 6f, 0f));
                poses.put("tail2", BonePose.rot(-12f, -8f, 0f));
                poses.put("wing_l", BonePose.rot(0f, -22f, -10f));
                poses.put("wing_r", BonePose.rot(0f, 22f, 10f));
            } else {
                float t = entity.tickCount + partialTick;
                float limb = entity.walkAnimation.position(partialTick);
                float amp = entity.walkAnimation.speed(partialTick);
                float legSwing = Mth.cos(limb * 0.6662f) * 35f * amp;
                poses.put("leg_l", BonePose.rot(legSwing, 0f, 0f));
                poses.put("leg_r", BonePose.rot(-legSwing, 0f, 0f));
                poses.put("arm_l", BonePose.rot(-legSwing * 0.6f, 0f, 8f));
                poses.put("arm_r", BonePose.rot(legSwing * 0.6f, 0f, -8f));
                poses.put("tail1", BonePose.rot(0f, Mth.sin(t * 0.14f) * 14f, 0f));
                poses.put("tail2", BonePose.rot(0f, Mth.sin(t * 0.14f - 0.8f) * 18f, 0f));
                poses.put("wing_l", BonePose.rot(0f, Mth.sin(t * 0.25f) * 18f, 0f));
                poses.put("wing_r", BonePose.rot(0f, -Mth.sin(t * 0.25f) * 18f, 0f));
            }

            int tint = (!tokusatsuDying && entity.hurtTime > 0) ? 0xFFFF8888 : 0xFFFFFFFF;
            if (tokusatsuDying && deathAge > 13.0f) {
                // 临爆前最后 5 ticks 全身逐渐被内部能量烧至炽白高亮
                int flash = (int) Mth.clamp(255, 0, 255);
                tint = (0xFF << 24) | (flash << 16) | (235 << 8) | 220;
            }
            VertexConsumer vc = buffers.getBuffer(RenderType.entityCutoutNoCull(texLoc));
            model.render(pose, vc, tokusatsuDying ? LightTexture.FULL_BRIGHT : packedLight, OverlayTexture.NO_OVERLAY, tint, poses, null);

            VertexConsumer gvc = buffers.getBuffer(RenderType.eyes(glowLoc));
            int glowTint = tokusatsuDying ? (entity.deathBeamColor() | 0xFF000000) : 0xFFFFFFFF;
            model.render(pose, gvc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, glowTint, poses, null);

            // 临爆前叠加一层体内光线色脉冲过载壳
            if (tokusatsuDying && deathAge > 6.0f) {
                float overProg = Mth.clamp((deathAge - 6.0f) / 12.0f, 0.0f, 1.0f);
                int overAlpha = (int) (overProg * 185.0f * (0.65f + 0.35f * Mth.sin(deathAge * 3.2f)));
                int overArgb = (overAlpha << 24) | (entity.deathBeamColor() & 0xFFFFFF);
                VertexConsumer overVc = buffers.getBuffer(RenderType.eyes(texLoc));
                model.render(pose, overVc, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, overArgb, poses, null);
            }

            pose.popPose();
        }

        if (tokusatsuDying) {
            TokusatsuExplosionRenderer.render(entity, deathAge, pose, buffers);
        }

        if (!tokusatsuDying) {
            super.render(entity, yaw, partialTick, pose, buffers, packedLight);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(KaijuEntity entity) {
        return ResourceLocation.fromNamespaceAndPath("aca_ultraman", "textures/entity/kaiju/" + entity.modelId() + ".png");
    }
}
