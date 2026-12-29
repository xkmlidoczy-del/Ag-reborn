package cn.aca.ultraman.client;

import cn.aca.ultraman.attachment.UltraAttachments;
import cn.aca.ultraman.core.UltraHeroSpec;
import cn.aca.ultraman.network.UltraNetwork;
import cn.aca.ultraman.world.CosmicTransitionMath;
import cn.aca.ultraman.world.SolarEnvironmentManager;
import cn.aca.ultraman.world.UltraDimensions;
import com.mojang.blaze3d.shaders.FogShape;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * 特摄六自由度矢量飞行、太阳系重力/大气阻尼适配与跨宇宙超级红球 V19.0 超光速 3 档推进控制器：
 * 1. 行星大气红球：1档 1.45 b/t (29 m/s) | 2档 3.20 b/t (64 m/s) | 3档 7.50 b/t (150 m/s，较旧版提升 +95%)；
 * 2. 宇宙深空红球：1档 2.40 b/t (48 m/s) | 2档 7.20 b/t (144 m/s) | 3档 22.00 b/t (440 m/s，较旧版提升 +110%)；
 * 3. 高响应矢量推力插值（3 档 lerp = 0.42）与 1.44x 动态速度感广角 FOV。
 */
public final class SpaceFlightController {
    public static final double PLANET_RED_SPHERE_GEAR_1 = cn.aca.ultraman.world.SpaceTravelManager.PLANET_RED_SPHERE_GEAR_1;
    public static final double PLANET_RED_SPHERE_GEAR_2 = cn.aca.ultraman.world.SpaceTravelManager.PLANET_RED_SPHERE_GEAR_2;
    public static final double PLANET_RED_SPHERE_GEAR_3 = cn.aca.ultraman.world.SpaceTravelManager.PLANET_RED_SPHERE_GEAR_3;
    public static final double PLANET_RED_SPHERE_GEAR_4 = cn.aca.ultraman.world.SpaceTravelManager.PLANET_RED_SPHERE_GEAR_4;

    public static final double SPACE_RED_SPHERE_GEAR_1 = cn.aca.ultraman.world.SpaceTravelManager.SPACE_RED_SPHERE_GEAR_1;
    public static final double SPACE_RED_SPHERE_GEAR_2 = cn.aca.ultraman.world.SpaceTravelManager.SPACE_RED_SPHERE_GEAR_2;
    public static final double SPACE_RED_SPHERE_GEAR_3 = cn.aca.ultraman.world.SpaceTravelManager.SPACE_RED_SPHERE_GEAR_3;
    public static final double SPACE_RED_SPHERE_GEAR_4 = cn.aca.ultraman.world.SpaceTravelManager.SPACE_RED_SPHERE_GEAR_4;

    public static final double APPROACH_DECEL_MARGIN = 350.0;

    private static boolean prevCtrlDown = false;
    private static volatile boolean autoDecelerating = false;

    private SpaceFlightController() {}

    public static boolean isAutoDecelerating() {
        return autoDecelerating;
    }

    public static double redSphereTargetSpeed(boolean inSpace, int gear) {
        return cn.aca.ultraman.world.SpaceTravelManager.redSphereTargetSpeed(inSpace, gear);
    }

    public static void tickClientFlight(Minecraft mc) {
        if (mc.player == null || mc.level == null) return;
        var state = mc.player.getData(UltraAttachments.PLAYER_STATE);
        if (!state.isTransformed()) return;

        ResourceKey<Level> dim = mc.level.dimension();
        boolean inSpace = dim.equals(UltraDimensions.DEEP_SPACE);
        boolean redSphere = state.travelSphere();
        long win = mc.getWindow().getWindow();
        boolean ctrlDown = GLFW.glfwGetKey(win, GLFW.GLFW_KEY_LEFT_CONTROL) == GLFW.GLFW_PRESS;
        if ((inSpace || redSphere) && ctrlDown && !prevCtrlDown && mc.screen == null) {
            PacketDistributor.sendToServer(new UltraNetwork.UltraActionPayload(UltraNetwork.ActionType.CYCLE_SPACE_GEAR));
        }
        prevCtrlDown = ctrlDown;

        if (inSpace || redSphere) {
            boolean brakingNearPlanet = false;
            if (mc.screen == null && mc.options.keyUp.isDown()) {
                mc.player.getAbilities().flying = true;
                int gear = state.spaceSpeedGear();
                double speed = redSphereTargetSpeed(inSpace, gear);
                if (inSpace && gear >= 3) {
                    var nearest = cn.aca.ultraman.world.SpaceTravelManager.nearestPlanet(mc.player.position());
                    if (nearest != null) {
                        double edgeDist = mc.player.position().distanceTo(nearest.beaconPos()) - nearest.captureRadius();
                        if (edgeDist <= APPROACH_DECEL_MARGIN) {
                            double frac = Mth.clamp((edgeDist - 40.0) / (APPROACH_DECEL_MARGIN - 40.0), 0.25, 1.0);
                            double softCap = Mth.lerp(frac, 12.0, speed);
                            if (softCap < speed - 0.5) {
                                speed = softCap;
                                brakingNearPlanet = true;
                            }
                        }
                    }
                }
                Vec3 look = mc.player.getLookAngle().normalize();
                Vec3 targetVel = look.scale(speed);
                double vertTrim = (gear >= 4) ? 0.90 : (gear >= 3) ? 0.65 : 0.38;
                if (mc.options.keyJump.isDown()) targetVel = targetVel.add(0, vertTrim, 0);
                if (mc.options.keyShift.isDown()) targetVel = targetVel.subtract(0, vertTrim, 0);
                double accelLerp = (gear >= 4) ? 0.46 : (gear >= 3) ? 0.42 : 0.36;
                mc.player.setDeltaMovement(mc.player.getDeltaMovement().lerp(targetVel, brakingNearPlanet ? 0.52 : accelLerp));
            } else if (mc.player.getAbilities().flying) {
                Vec3 damped = mc.player.getDeltaMovement().scale(0.86);
                if (mc.screen == null && mc.options.keyJump.isDown()) damped = damped.add(0, 0.18, 0);
                if (mc.screen == null && mc.options.keyShift.isDown()) damped = damped.subtract(0, 0.18, 0);
                mc.player.setDeltaMovement(damped);
            }
            autoDecelerating = brakingNearPlanet;
            return;
        }
        autoDecelerating = false;

        if (mc.player.getAbilities().flying && !mc.player.onGround() && mc.screen == null) {
            UltraHeroSpec.UltraFormSpec form = state.activeForm();
            float formSpd = form != null ? form.speedMultiplier() : 1.0f;
            float gRatio = SolarEnvironmentManager.gravityRatioForDimension(dim);
            double lowGravLift = gRatio < 0.5f ? 1.15 : 1.0;

            if (mc.options.keyUp.isDown()) {
                Vec3 look = mc.player.getLookAngle().normalize();
                double baseThrust = 1.05 * formSpd * lowGravLift;
                if (mc.player.getXRot() < -16.0f) {
                    double climbBoost = Mth.lerp(CosmicTransitionMath.smoothstep(105.0, 380.0, mc.player.getY()), 1.35, 2.95);
                    baseThrust = Math.max(baseThrust, climbBoost * (0.85 + 0.15 * formSpd));
                }
                Vec3 desired = look.scale(baseThrust);
                if (mc.options.keyJump.isDown()) desired = desired.add(0, 0.26 * lowGravLift, 0);
                if (mc.options.keyShift.isDown()) desired = desired.subtract(0, 0.26, 0);
                mc.player.setDeltaMovement(mc.player.getDeltaMovement().lerp(desired, 0.25));
            }
        }
    }

    public static void onComputeFov(ComputeFovModifierEvent event) {
        var player = event.getPlayer();
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        if (!state.isTransformed()) return;
        if (player.level().dimension().equals(UltraDimensions.DEEP_SPACE) || state.travelSphere()) {
            float boost = switch (state.spaceSpeedGear()) {
                case 2 -> 1.20f;
                case 3 -> 1.36f;
                case 4 -> 1.48f;
                default -> 1.08f;
            };
            if (state.warpChargeTicks() > 0) {
                boost += 0.14f * (state.warpChargeTicks() / (float) UltraAttachments.UltraPlayerState.WARP_CHARGE_TICKS_REQUIRED);
            }
            boost = Math.min(1.52f, boost);
            event.setNewFovModifier(Math.min(1.52f, event.getFovModifier() * boost));
        } else if (player.isSprinting() && player.onGround()) {
            event.setNewFovModifier(event.getFovModifier() * 1.10f);
        } else if (player.getY() >= 180.0 && player.getAbilities().flying) {
            float climbT = CosmicTransitionMath.smoothstep(180.0, 440.0, player.getY());
            event.setNewFovModifier(event.getFovModifier() * (1.0f + 0.14f * climbT));
        }
    }

    public static void onComputeFogColor(ViewportEvent.ComputeFogColor event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        ResourceKey<Level> dim = mc.level.dimension();
        double camY = event.getCamera().getPosition().y;
        float sf = CosmicTransitionMath.effectivePlanetarySpaceFactor(dim, camY);
        if (sf <= 0.001f) return;

        float fade = 1.0f - sf;
        event.setRed(event.getRed() * fade + 0.004f * sf);
        event.setGreen(event.getGreen() * fade + 0.006f * sf);
        event.setBlue(event.getBlue() * fade + 0.015f * sf);
    }

    public static void onRenderFog(ViewportEvent.RenderFog event) {
        if (event.getMode() != FogRenderer.FogMode.FOG_TERRAIN) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        ResourceKey<Level> dim = mc.level.dimension();
        if (dim.equals(UltraDimensions.DEEP_SPACE)) return;

        double camY = event.getCamera().getPosition().y;

        if (dim.equals(UltraDimensions.SOLAR_VENUS) && camY < 185.0) {
            float acidFog = 1.0f - CosmicTransitionMath.smoothstep(145.0, 185.0, camY);
            float baseFar = event.getFarPlaneDistance();
            float targetFar = Mth.lerp(acidFog, baseFar, 56.0f);
            event.setNearPlaneDistance(targetFar * 0.12f);
            event.setFarPlaneDistance(targetFar);
            event.setFogShape(FogShape.SPHERE);
            event.setCanceled(true);
            return;
        }

        if (dim.equals(UltraDimensions.SOLAR_MARS)
                && SolarEnvironmentManager.isMartianDustStormActive(mc.level)
                && camY < 165.0) {
            event.setNearPlaneDistance(8.0f);
            event.setFarPlaneDistance(48.0f);
            event.setFogShape(FogShape.SPHERE);
            event.setCanceled(true);
            return;
        }

        if (camY <= CosmicTransitionMath.ATMO_TAKEOVER_Y) return;

        float mask = CosmicTransitionMath.smoothstep(155.0, 325.0, camY);
        if (mask > 0.01f) {
            float baseFar = event.getFarPlaneDistance();
            float targetFar = Mth.lerp(mask, baseFar, Math.max(96.0f, baseFar * 0.45f));
            event.setNearPlaneDistance(targetFar * (0.35f - 0.20f * mask));
            event.setFarPlaneDistance(targetFar);
            event.setFogShape(FogShape.SPHERE);
            event.setCanceled(true);
        }
    }
}
