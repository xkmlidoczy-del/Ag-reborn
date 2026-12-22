package dev.lenovo.godzilla.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.lenovo.godzilla.GodzillaMod;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

/**
 * Renders dynamic additive ground area lighting beneath beams/orbs/mouths and persistent
 * fading glowing scorch / frost impact decals plus client-side hit-block debris plumes.
 */
public final class KaijuDecalManager {
    private static final ResourceLocation GLOW_SOFT_TEX = ResourceLocation.fromNamespaceAndPath(
            GodzillaMod.MOD_ID, "textures/vfx/vfx_glow_soft.png");
    private static final ResourceLocation BEAM_ENERGY_TEX = ResourceLocation.fromNamespaceAndPath(
            GodzillaMod.MOD_ID, "textures/vfx/beam_energy.png");

    private record GroundLight(double wx, double wy, double wz, float radius, int rgb, float alpha) {}

    private static final class ImpactScar {
        final double wx, wy, wz;
        final float radius;
        final int coreRgb, outerRgb;
        final boolean frost;
        final long createdTick;
        final int lifeTicks;

        ImpactScar(double wx, double wy, double wz, float radius, int coreRgb, int outerRgb,
                   boolean frost, long createdTick, int lifeTicks) {
            this.wx = wx; this.wy = wy; this.wz = wz;
            this.radius = radius; this.coreRgb = coreRgb; this.outerRgb = outerRgb;
            this.frost = frost; this.createdTick = createdTick; this.lifeTicks = lifeTicks;
        }
    }

    private static final List<GroundLight> frameLights = new ArrayList<>();
    private static final List<ImpactScar> impactScars = new ArrayList<>();
    private static long lastDebrisSpawnMs;

    public static void queueGroundLight(double wx, double wy, double wz, float radius, int rgb, float alpha) {
        if (alpha > 0.01F && radius > 0.2F && frameLights.size() < 64) {
            frameLights.add(new GroundLight(wx, wy, wz, radius, rgb, alpha));
        }
    }

    public static void notifyBeamOrStompImpact(double wx, double wy, double wz, float radius,
                                               int coreRgb, int outerRgb, boolean frost) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        long nowTick = level.getGameTime();
        // Record soft center-fading energy/thermal bloom scar only for energetic impacts (never flat rings)
        boolean duplicate = false;
        for (ImpactScar scar : impactScars) {
            double dx = scar.wx - wx, dz = scar.wz - wz;
            if (dx * dx + dz * dz < 9.0D && (nowTick - scar.createdTick) < 12) {
                duplicate = true;
                break;
            }
        }
        if (!duplicate) {
            if (impactScars.size() >= 24) {
                impactScars.remove(0);
            }
            impactScars.add(new ImpactScar(wx, wy, wz, radius, coreRgb, outerRgb, frost, nowTick, 120));
        }

        long nowMs = System.currentTimeMillis();
        if (nowMs - lastDebrisSpawnMs > 75) {
            lastDebrisSpawnMs = nowMs;
            BlockPos bp = BlockPos.containing(wx, wy - 0.3D, wz);
            var blockState = level.getBlockState(bp);
            double spread = Math.max(1.8D, radius * 0.55D);
            for (int i = 0; i < 16; i++) {
                double ang = level.random.nextDouble() * Math.PI * 2.0D;
                double dist = level.random.nextDouble() * spread;
                double px = wx + Math.cos(ang) * dist;
                double pz = wz + Math.sin(ang) * dist;
                double vx = Math.cos(ang) * (0.20D + level.random.nextDouble() * 0.38D);
                double vy = 0.22D + level.random.nextDouble() * 0.52D;
                double vz = Math.sin(ang) * (0.20D + level.random.nextDouble() * 0.38D);
                if (!blockState.isAir()) {
                    level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, blockState),
                            px, wy + 0.18D, pz, vx, vy, vz);
                }
                level.addParticle(frost ? ParticleTypes.SNOWFLAKE : ParticleTypes.CAMPFIRE_COSY_SMOKE,
                        px, wy + 0.25D, pz, vx * 0.45D, 0.10D + level.random.nextDouble() * 0.12D, vz * 0.45D);
            }
        }
    }

    public static void renderAndTick(PoseStack poseStack, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || (frameLights.isEmpty() && impactScars.isEmpty())) {
            frameLights.clear();
            return;
        }
        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        long nowTick = level.getGameTime();

        List<GroundLight> lightsSnapshot = new ArrayList<>(frameLights);
        frameLights.clear();

        List<ImpactScar> scarsSnapshot = new ArrayList<>();
        Iterator<ImpactScar> it = impactScars.iterator();
        while (it.hasNext()) {
            ImpactScar s = it.next();
            if (nowTick - s.createdTick >= s.lifeTicks) {
                it.remove();
            } else {
                scarsSnapshot.add(s);
            }
        }

        drawAllGroundEffects(poseStack, level, cam, nowTick, partialTick, lightsSnapshot, scarsSnapshot, 1.0F);
        KaijuPostProcessor.queueGlowTask(depth ->
                drawAllGroundEffects(poseStack, level, cam, nowTick, partialTick, lightsSnapshot, scarsSnapshot, 1.35F));
    }

    private static void drawAllGroundEffects(PoseStack poseStack, ClientLevel level, Vec3 cam,
                                             long nowTick, float partialTick,
                                             List<GroundLight> lights, List<ImpactScar> scars, float hdrGain) {
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);

        Matrix4f mat = poseStack.last().pose();
        if (!lights.isEmpty()) {
            RenderSystem.setShaderTexture(0, GLOW_SOFT_TEX);
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (GroundLight l : lights) {
                int surfY = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        Mth.floor(l.wx), Mth.floor(l.wz));
                double gy = Math.min(l.wy, surfY + 0.08D);
                float gx = (float) (l.wx - cam.x);
                float gyy = (float) (gy - cam.y);
                float gz = (float) (l.wz - cam.z);
                float r = ((l.rgb >> 16) & 0xFF) / 255.0F;
                float g = ((l.rgb >> 8) & 0xFF) / 255.0F;
                float b = (l.rgb & 0xFF) / 255.0F;
                float a = Mth.clamp(l.alpha * hdrGain, 0.0F, 1.0F);
                float rad = l.radius;
                buf.addVertex(mat, gx - rad, gyy, gz - rad).setUv(0, 0).setColor(r, g, b, a);
                buf.addVertex(mat, gx - rad, gyy, gz + rad).setUv(0, 1).setColor(r, g, b, a);
                buf.addVertex(mat, gx + rad, gyy, gz + rad).setUv(1, 1).setColor(r, g, b, a);
                buf.addVertex(mat, gx + rad, gyy, gz - rad).setUv(1, 0).setColor(r, g, b, a);
            }
            KaijuVfxRenderer.drawSafe(buf);
        }

        if (!scars.isEmpty()) {
            // Soft Gaussian glow ember only — completely eliminates hard-edged floor donut rings!
            RenderSystem.setShaderTexture(0, GLOW_SOFT_TEX);
            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (ImpactScar s : scars) {
                float age = (nowTick - s.createdTick + partialTick) / s.lifeTicks;
                float fade = (1.0F - age);
                fade = fade * fade;
                float r = (((s.outerRgb >> 16) & 0xFF) * 0.65F + ((s.coreRgb >> 16) & 0xFF) * 0.35F) / 255.0F;
                float g = (((s.outerRgb >> 8) & 0xFF) * 0.65F + ((s.coreRgb >> 8) & 0xFF) * 0.35F) / 255.0F;
                float b = ((s.outerRgb & 0xFF) * 0.65F + (s.coreRgb & 0xFF) * 0.35F) / 255.0F;
                float a = Mth.clamp(0.32F * fade * hdrGain, 0.0F, 1.0F);
                float gx = (float) (s.wx - cam.x);
                float gy = (float) (s.wy - cam.y + 0.06D);
                float gz = (float) (s.wz - cam.z);
                float rad = s.radius * (0.95F + 0.12F * age);
                buf.addVertex(mat, gx - rad, gy, gz - rad).setUv(0, 0).setColor(r, g, b, a);
                buf.addVertex(mat, gx - rad, gy, gz + rad).setUv(0, 1).setColor(r, g, b, a);
                buf.addVertex(mat, gx + rad, gy, gz + rad).setUv(1, 1).setColor(r, g, b, a);
                buf.addVertex(mat, gx + rad, gy, gz - rad).setUv(1, 0).setColor(r, g, b, a);
            }
            KaijuVfxRenderer.drawSafe(buf);
        }

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
    }

    private KaijuDecalManager() {}
}
