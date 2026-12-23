package cn.academy.biohum.client;

import cn.academy.biohum.CastMotion;
import cn.academy.biohum.HumNpc;
import cn.academy.biohum.PresentationConfig;
import cn.academy.biohum.Skills;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.Vec3;

/** Six vanilla joints plus lightweight secondary YSM inertia signals, sampled from authored skill clips. */
final class NpcModel extends PlayerModel<HumNpc> {
    private final ModelPart[] joints;
    private final boolean slim;
    private float[] activeAngles;
    StoryYsmMesh storyMesh;
    private boolean storyEyesClosed, storyUsesAcaSword, storyGlowEnabled, storyActiveGlow, storySwayEnabled, storySuspended;
    private CastMotion.Anchor storyCastAnchor;
    private float storyCastWeight;
    private int storyExpression;
    private float storyAge, storyWalkSpeed, storyVerticalSpeed, storyTurnSpeed, storyPhaseOffset;

    NpcModel(ModelPart root, boolean slim) {
        super(root, slim);
        this.slim = slim;
        joints = new ModelPart[]{rightArm, leftArm, body, head, rightLeg, leftLeg};
    }

    @Override
    public void setupAnim(HumNpc npc, float walk, float amount, float age, float yaw, float pitch) {
        for (var joint : joints) joint.resetPose();
        hat.visible = !npc.suspended();
        activeAngles = null;
        storyCastAnchor = null;
        storyCastWeight = 0;
        super.setupAnim(npc, walk, amount, age, yaw, pitch);
        if (storyMesh != null) {
            storyEyesClosed = NpcRenderer.isBlinking(npc) || npc.isSleeping() || npc.hurtTime > 0;
            storyExpression = Mth.clamp(npc.expression(), 0, 2);
            storyUsesAcaSword = NpcRenderer.rendersLongSword(npc, npc.getMainHandItem());
            storyGlowEnabled = PresentationConfig.storyYsmGlow()
                    && PresentationConfig.quality() != PresentationConfig.Quality.LOW
                    && !npc.isInvisible();
            storyActiveGlow = !npc.technique().isEmpty()
                    || npc.getTarget() != null
                    || !npc.wings().isEmpty()
                    || npc.hurtTime > 0;
            storySwayEnabled = PresentationConfig.storyYsmSecondarySway();
            storySuspended = npc.suspended();
            storyAge = age;
            storyWalkSpeed = Mth.clamp(amount, 0f, 1.5f);
            storyVerticalSpeed = Mth.clamp((float) npc.getDeltaMovement().y, -1.2f, 1.2f);
            storyTurnSpeed = Mth.clamp(
                    Mth.wrapDegrees(npc.yBodyRot - npc.yBodyRotO)
                            + Mth.wrapDegrees(npc.yHeadRot - npc.yHeadRotO) * 0.45f,
                    -36f, 36f);
            storyPhaseOffset = (Math.floorMod(npc.getUUID().hashCode(), 360)) * Mth.DEG_TO_RAD;
        }
        if (npc.suspended()) {
            body.xRot = Mth.sin(age * .06f) * .022f;
            head.xRot = .04f + Mth.sin(age * .064f) * .038f;
            head.yRot = Mth.sin(age * .043f) * .072f;
            head.zRot = Mth.cos(age * .052f) * .032f;
            rightArm.xRot = -.04f + Mth.cos(age * .071f) * .07f;
            leftArm.xRot = -.05f + Mth.cos(age * .068f + 1) * .07f;
            rightArm.zRot = .095f + Mth.sin(age * .084f) * .038f;
            leftArm.zRot = -.095f + Mth.sin(age * .081f) * .031f;
            rightLeg.xRot = Mth.sin(age * .061f + 1.6f) * .045f;
            leftLeg.xRot = Mth.sin(age * .062f) * -.041f;
            rightSleeve.copyFrom(rightArm);
            leftSleeve.copyFrom(leftArm);
            rightPants.copyFrom(rightLeg);
            leftPants.copyFrom(leftLeg);
            jacket.copyFrom(body);
            hat.copyFrom(head);
            return;
        }
        var skill = Skills.get(npc.technique());
        if (skill == null) return;
        float partial = Mth.clamp(age - npc.tickCount, 0, 1);
        float hitstop = BioCinemaDirector.hitstopFactor(npc.getUUID(), partial);
        float tick = npc.signatureAge() + partial * hitstop;
        boolean aborted = npc.abortAge() >= 0;
        float poseAt = npc.motionTick(aborted ? Math.max(0, npc.abortFrame()) : tick);
        float blend = CastMotion.blend(skill, poseAt);
        if (aborted) blend *= 1 - Mth.smoothstep(Mth.clamp((npc.abortAge() + partial) / 8f, 0, 1));
        float[] angles = CastMotion.aimed(npc, skill, poseAt);
        float facing = Mth.wrapDegrees(npc.castYaw() - npc.yBodyRot);
        float lookYaw = Mth.clamp(yaw - facing, -18, 18) * Mth.DEG_TO_RAD;
        float lookPitch = Mth.clamp(pitch, -12, 12) * Mth.DEG_TO_RAD;
        var anchor = CastMotion.style(skill).anchor();
        boolean stance = CastMotion.usesStance(skill);
        storyCastAnchor = anchor;
        storyCastWeight = blend;
        boolean facialAnchor = anchor == CastMotion.Anchor.MOUTH || anchor == CastMotion.Anchor.EYES;
        for (int i = 0; i < joints.length; i++) {
            var joint = joints[i];
            // Stepping clips control their own feet; other casts blend with travel.
            float weight = i < 4 || stance ? blend : blend * (1 - .88f * Mth.clamp(amount * 2.3f, 0, 1));
            joint.xRot = Mth.lerp(weight, joint.xRot, angles[i * 3] + (i == 3 && !facialAnchor ? lookPitch * .25f : 0));
            joint.yRot = Mth.lerp(weight, joint.yRot, angles[i * 3 + 1] + (i == 3 && !facialAnchor ? lookYaw * .3f : 0));
            joint.zRot = Mth.lerp(weight, joint.zRot, angles[i * 3 + 2]);
            angles[i * 3] = joint.xRot;
            angles[i * 3 + 1] = joint.yRot;
            angles[i * 3 + 2] = joint.zRot;
        }
        CastMotion.fitStance(angles, blend, npc.onGround());
        float surge = BioCinemaDirector.highCastWeight(npc.getUUID()) * blend;
        if (surge > 0.01f) {
            float pulse = Mth.sin(age * .35f) * .035f * surge;
            body.xRot -= 0.07f * surge + pulse;
            head.xRot += 0.03f * surge;
            rightArm.xRot -= 0.06f * surge;
            leftArm.xRot -= 0.05f * surge;
        }
        activeAngles = angles;
        SkillFx.recordPose(npc, body.zRot);
        move(rightArm, CastMotion.shoulder(angles, slim, true));
        move(leftArm, CastMotion.shoulder(angles, slim, false));
        move(head, CastMotion.upperBody(angles, Vec3.ZERO));
        move(body, CastMotion.upperBody(angles, Vec3.ZERO));
        if (stance) {
            var offset = CastMotion.stanceOffset(angles);
            shift(rightLeg, offset);
            shift(leftLeg, offset);
        }
        rightSleeve.copyFrom(rightArm);
        leftSleeve.copyFrom(leftArm);
        rightPants.copyFrom(rightLeg);
        leftPants.copyFrom(leftLeg);
        jacket.copyFrom(body);
        hat.copyFrom(head);
    }

    Vec3 anchor(CastMotion.Anchor anchor) {
        if (activeAngles == null) return Vec3.ZERO;
        if (storyMesh != null) {
            if (anchor == CastMotion.Anchor.RIGHT) return new Vec3(storyMesh.gripPosition(this, true));
            if (anchor == CastMotion.Anchor.LEFT) return new Vec3(storyMesh.gripPosition(this, false));
            if (anchor == CastMotion.Anchor.BETWEEN) {
                return new Vec3(storyMesh.gripPosition(this, true))
                        .lerp(new Vec3(storyMesh.gripPosition(this, false)), .5);
            }
        }
        return CastMotion.anchor(anchor, activeAngles, slim);
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer out, int light, int overlay, int color) {
        if (storyMesh == null) super.renderToBuffer(pose, out, light, overlay, color);
        else storyMesh.render(this, pose, out, light, overlay, color);
    }

    @Override
    public void translateToHand(HumanoidArm arm, PoseStack poses) {
        if (storyMesh == null) {
            super.translateToHand(arm, poses);
            return;
        }
        boolean right = arm == HumanoidArm.RIGHT;
        storyMesh.translateToGrip(this, right, poses);
        // ItemInHandLayer adds its standard wrist offset after rotating the item.
        // Cancel that offset in arm space so the item starts at the authored grip.
        poses.translate(right ? 1f / 16f : -1f / 16f, -.625f, .125f);
    }

    float storyGripWeight(boolean right) {
        return storyCastAnchor == CastMotion.Anchor.BETWEEN
                || storyCastAnchor == (right ? CastMotion.Anchor.RIGHT : CastMotion.Anchor.LEFT)
                ? storyCastWeight : 0;
    }

    boolean storyEyesClosed() { return storyEyesClosed; }
    int storyExpression() { return storyExpression; }
    boolean storyUsesAcaSword() { return storyUsesAcaSword; }
    boolean storyGlowEnabled() { return storyGlowEnabled; }
    boolean storyActiveGlow() { return storyActiveGlow; }
    boolean storySwayEnabled() { return storySwayEnabled; }
    boolean storySuspended() { return storySuspended; }
    float storyAge() { return storyAge; }
    float storyWalkSpeed() { return storyWalkSpeed; }
    float storyVerticalSpeed() { return storyVerticalSpeed; }
    float storyTurnSpeed() { return storyTurnSpeed; }
    float storyCastPower() { return storyCastWeight; }
    float storyPhaseOffset() { return storyPhaseOffset; }

    private static void move(ModelPart part, Vec3 point) {
        part.setPos((float) point.x * 16, (float) point.y * 16, (float) point.z * 16);
    }

    private static void shift(ModelPart part, Vec3 offset) {
        part.setPos(part.x + (float) offset.x * 16, part.y + (float) offset.y * 16, part.z + (float) offset.z * 16);
    }
}
