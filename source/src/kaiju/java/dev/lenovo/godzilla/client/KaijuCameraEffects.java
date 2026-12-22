package dev.lenovo.godzilla.client;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.lenovo.godzilla.GodzillaMod;
import dev.lenovo.godzilla.effect.KaijuEffects;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * Distance-attenuated cinematic camera shake, charge FOV tension, blast recoil kick,
 * and screen-space shockwave projection onto KaijuPostProcessor.
 */
@EventBusSubscriber(modid = GodzillaMod.MOD_ID, bus = EventBusSubscriber.Bus.GAME, value = Dist.CLIENT)
public final class KaijuCameraEffects {
    private static float shakeTrauma;
    private static float fovDelta;
    private static float targetFovDelta;

    private static Vec3 shockWorldOrigin;
    private static float shockAge;
    private static float shockMaxAge;
    private static float shockMaxStrength;

    public static void addShake(Vec3 worldOrigin, float strength, float maxDistance) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        double dist = cam.distanceTo(worldOrigin);
        if (dist > maxDistance) return;
        float atten = 1.0F - (float) (dist / maxDistance);
        shakeTrauma = Math.min(1.0F, Math.max(shakeTrauma, strength * atten * atten));
    }

    public static void pulseFov(float delta) {
        targetFovDelta = Mth.clamp(delta, -4.0F, 5.0F);
    }

    public static void triggerShockwave(Vec3 worldOrigin, float strength, float durationTicks) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        double dist = cam.distanceTo(worldOrigin);
        if (dist > 95.0D) return;
        shockWorldOrigin = worldOrigin;
        shockAge = 0.0F;
        shockMaxAge = Math.max(6.0F, durationTicks);
        shockMaxStrength = strength * Mth.clamp(1.2F - (float) (dist / 95.0D), 0.15F, 1.0F);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        shakeTrauma = Math.max(0.0F, shakeTrauma - 0.045F);
        fovDelta = Mth.lerp(0.18F, fovDelta, targetFovDelta);
        targetFovDelta *= 0.84F;

        if (shockMaxStrength > 0.002F) {
            shockAge += 1.0F;
            if (shockAge >= shockMaxAge) {
                shockMaxStrength = 0.0F;
                KaijuPostProcessor.setShockwaveState(0.5F, 0.5F, 0.0F, 0.0F);
            }
        }
    }

    @SubscribeEvent
    public static void onComputeCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        float pt = (float) event.getPartialTick();
        if (shakeTrauma > 0.005F) {
            float t = (mc.level.getGameTime() + pt) * 1.35F;
            float amp = shakeTrauma * shakeTrauma * 1.15F; // Crisp, non-blurry max ~1.15 deg
            event.setYaw(event.getYaw() + Mth.sin(t * 2.1F) * amp);
            event.setPitch(event.getPitch() + Mth.cos(t * 2.7F + 1.1F) * amp * 0.85F);
            event.setRoll(event.getRoll() + Mth.sin(t * 1.7F + 2.3F) * amp * 0.55F);
        }
        if (mc.player != null && !mc.player.isSpectator() && mc.player.hasEffect(KaijuEffects.SPORE_INTERFERENCE)) {
            float st = (mc.level.getGameTime() + pt) * 0.09F;
            event.setYaw(event.getYaw() + Mth.sin(st * 1.1F) * 0.75F);
            event.setRoll(event.getRoll() + Mth.cos(st * 0.85F) * 1.05F);
        }

        // Update screen-space shockwave UV from current camera orientation before render
        if (shockMaxStrength > 0.002F && shockWorldOrigin != null) {
            float frac = Mth.clamp((shockAge + pt) / shockMaxAge, 0.0F, 1.0F);
            float radius = 0.04F + 0.85F * frac;
            float strength = shockMaxStrength * (1.0F - frac);
            float[] uv = projectWorldToUv(event.getCamera(), shockWorldOrigin);
            KaijuPostProcessor.setShockwaveState(uv[0], uv[1], radius, strength);
        }
    }

    @SubscribeEvent
    public static void onComputeFov(ViewportEvent.ComputeFov event) {
        if (Math.abs(fovDelta) > 0.02F) {
            event.setFOV(Math.max(30.0D, Math.min(120.0D, event.getFOV() + fovDelta)));
        }
    }

    private static float[] projectWorldToUv(Camera cam, Vec3 worldPos) {
        Vec3 rel = worldPos.subtract(cam.getPosition());
        Matrix4f proj = RenderSystem.getProjectionMatrix();
        var look = cam.getLookVector();
        var up = cam.getUpVector();
        var left = cam.getLeftVector();
        float x = (float) -(rel.x * left.x + rel.y * left.y + rel.z * left.z);
        float y = (float) (rel.x * up.x + rel.y * up.y + rel.z * up.z);
        float z = (float) -(rel.x * look.x + rel.y * look.y + rel.z * look.z);
        if (z > -0.2F) {
            return new float[]{0.5F, 0.5F};
        }
        Vector4f clip = new Vector4f(x, y, z, 1.0F);
        proj.transform(clip);
        if (Math.abs(clip.w) < 1e-4F) {
            return new float[]{0.5F, 0.5F};
        }
        float u = 0.5F + 0.5F * (clip.x / clip.w);
        float v = 0.5F + 0.5F * (clip.y / clip.w);
        return new float[]{Mth.clamp(u, -0.3F, 1.3F), Mth.clamp(v, -0.3F, 1.3F)};
    }

    private KaijuCameraEffects() {}
}
