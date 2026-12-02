package cn.academy.biohum.client;

import cn.academy.biohum.CastMotion;
import cn.academy.biohum.Payloads;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;

/** Default keyed roster renderer for cues without a dedicated set piece. */
public final class TieredGrandFx {
    public static boolean draw(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                               Vec3 from, Vec3 to, CastMotion.Style style, float t, float alpha, int layers) {
        if (cue.cue() == Payloads.Cue.WINDUP || cue.skill().startsWith("close_")) return false;
        return RosterVisualDesign.draw(cue, buffers, pose, from, to, style, t, alpha, layers);
    }

    private TieredGrandFx() {}
}
