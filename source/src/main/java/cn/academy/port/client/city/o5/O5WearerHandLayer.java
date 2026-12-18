package cn.academy.port.client.city.o5;

import cn.academy.port.city.defense.O5OperativeEntity;
import cn.academy.port.city.defense.armor.DefenseArmor;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Matrix4f;

/**
 * Renders live burning O5 FistFlames + BlackFlashBolts outside the armored gauntlets of any player,
 * guardian, armor stand, or humanoid entity wearing the full 4-piece black_gold O5 armor (3rd-person & 1st-person).
 */
public final class O5WearerHandLayer<T extends LivingEntity, M extends HumanoidModel<T>> extends RenderLayer<T, M> {
    public O5WearerHandLayer(LivingEntityRenderer<T, M> parent) {
        super(parent);
    }

    @Override
    public void render(PoseStack ps, MultiBufferSource buffers, int packedLight, T entity,
                       float limbSwing, float limbSwingAmount, float partialTick,
                       float ageInTicks, float netHeadYaw, float headPitch) {
        if (entity instanceof O5OperativeEntity || !DefenseArmor.full(entity, true)) {
            return;
        }
        double now = entity.level().getGameTime() + partialTick;
        float swing = entity.getAttackAnim(partialTick);
        float swingBurst = swing > 0f ? Mth.sin(Mth.sqrt(swing) * ((float) Math.PI)) : 0f;
        float sprintBoost = entity.isSprinting() ? 0.22f : 0f;
        float drive = Mth.clamp(0.56f + limbSwingAmount * 0.25f + sprintBoost + swingBurst * 0.44f, 0.52f, 1.0f);
        float rawHitAge = O5CombatVisuals.contactAge(entity.getId(), now);
        int move = swingBurst > 0.06f ? Math.floorMod(entity.tickCount / 4, 6) : 9;

        M model = getParentModel();
        for (HumanoidArm arm : HumanoidArm.values()) {
            boolean left = (arm == HumanoidArm.LEFT);
            boolean isMainSwingArm = (arm == entity.getMainArm());
            float armDrive = isMainSwingArm ? drive : Math.max(0.48f, drive * 0.82f);
            float effectiveHitAge = (isMainSwingArm && swingBurst > 0.08f)
                    ? Math.min(rawHitAge, (1.0f - swingBurst) * 2.2f)
                    : rawHitAge;
            float turn = left ? -0.35f : 0.35f;

            ps.pushPose();
            model.translateToHand(arm, ps);
            // Position outside SetArmorRenderer's wide GeckoLib gauntlet cuff so plasma shell & crimson bolts wrap visibly!
            ps.translate(left ? (1.0f / 16.0f) : (-1.0f / 16.0f), 10.3f / 16.0f, -0.35f / 16.0f);
            ps.scale(1.68f, 1.68f, 1.68f);
            ps.mulPose(Axis.XP.rotationDegrees(-90.0f));
            FistFlames.draw(ps, buffers, now, armDrive, turn, 0.90f, left, false, effectiveHitAge, move);
            ps.popPose();
        }
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    @EventBusSubscriber(modid = "academy", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class ModBusHook {
        @SubscribeEvent
        public static void onAddLayers(EntityRenderersEvent.AddLayers event) {
            for (PlayerSkin.Model skin : event.getSkins()) {
                EntityRenderer<? extends net.minecraft.world.entity.player.Player> pr = event.getSkin(skin);
                if (pr instanceof LivingEntityRenderer lr && lr.getModel() instanceof HumanoidModel) {
                    lr.addLayer(new O5WearerHandLayer(lr));
                }
            }
            for (EntityType<?> et : event.getEntityTypes()) {
                EntityRenderer<?> er = event.getRenderer(et);
                if (er instanceof LivingEntityRenderer lr && lr.getModel() instanceof HumanoidModel) {
                    lr.addLayer(new O5WearerHandLayer(lr));
                }
            }
        }
    }

    @EventBusSubscriber(modid = "academy", value = Dist.CLIENT)
    public static final class GameBusHook {
        @SubscribeEvent
        public static void onRenderFirstPersonHand(RenderHandEvent event) {
            if (event.getHand() != InteractionHand.MAIN_HAND) return;
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer player = mc.player;
            if (player == null || !DefenseArmor.full(player, true) || !event.getItemStack().isEmpty()) {
                return;
            }
            // Replace naked vanilla skin arm with articulated O5 black-gold armored gauntlet + burning FistFlames & BlackFlashBolts!
            event.setCanceled(true);

            double now = player.level().getGameTime() + event.getPartialTick();
            float swing = event.getSwingProgress();
            float swingBurst = swing > 0f ? Mth.sin(Mth.sqrt(swing) * ((float) Math.PI)) : 0f;
            float drive = Mth.clamp(0.62f + swingBurst * 0.38f, 0.58f, 1.0f);
            float rawHitAge = O5CombatVisuals.contactAge(player.getId(), now);
            float effectiveHitAge = swingBurst > 0.08f ? Math.min(rawHitAge, (1.0f - swingBurst) * 1.8f) : rawHitAge;
            boolean left = (player.getMainArm() == HumanoidArm.LEFT);

            PoseStack ps = event.getPoseStack();
            MultiBufferSource buffers = event.getMultiBufferSource();
            int light = event.getPackedLight();

            ps.pushPose();
            float side = left ? -1.0f : 1.0f;
            float sqrtSwing = Mth.sqrt(swing);
            float sx = -0.22f * Mth.sin(sqrtSwing * (float) Math.PI);
            float sy = 0.24f * Mth.sin(sqrtSwing * ((float) Math.PI * 2.0f));
            float sz = -0.28f * Mth.sin(swing * (float) Math.PI);
            ps.translate(side * (0.46f + sx), -0.38f + sy - event.getEquipProgress() * 0.45f, -0.68f + sz);
            ps.mulPose(Axis.YP.rotationDegrees(side * (26.0f + Mth.sin(sqrtSwing * (float) Math.PI) * 28.0f)));
            ps.mulPose(Axis.ZP.rotationDegrees(side * -14.0f));
            ps.mulPose(Axis.XP.rotationDegrees(62.0f));
            ps.scale(1.18f, 1.18f, 1.18f);

            // Armored O5 forearm cuff + articulated 5-finger clenched fist
            CombatHands.box(ps, buffers, light, 0.0, 0.16, -0.025, 0.185, 0.30, 0.165, 7);
            FullBodyRig.glove(ps, buffers, new Matrix4f(), light, left, 1.25f, 1.15f);

            // Roaring plasma shell + crimson-black lightning arcs right over the 1st-person fist!
            ps.pushPose();
            ps.translate(0.0f, -0.04f, -0.02f);
            ps.mulPose(Axis.XP.rotationDegrees(-90.0f));
            ps.scale(1.18f, 1.18f, 1.18f);
            FistFlames.draw(ps, buffers, now, drive, left ? -0.35f : 0.35f, 1.10f, left, true, effectiveHitAge, 9);
            ps.popPose();

            ps.popPose();
            if (buffers instanceof MultiBufferSource.BufferSource bs) {
                bs.endBatch();
            }
        }
    }
}
