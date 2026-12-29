package cn.aca.ultraman.client.render;

import cn.aca.ultraman.world.CosmicTransitionMath;
import cn.aca.ultraman.world.SolarEnvironmentManager;
import cn.aca.ultraman.world.UltraDimensions;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterDimensionSpecialEffectsEvent;
import org.joml.Matrix4f;

/**
 * 为深空星域、四大奥特外星维度及 V18.2 太阳系五大行星维度统一接入 CosmicSkyRenderer
 * （360° 银河星海 VBO + 主恒星日冕 + 伴星天幕渲染 + 指数大气雾过渡）。
 */
public final class UltraDimensionSkyEffects {
    private UltraDimensionSkyEffects() {}

    public static void register(RegisterDimensionSpecialEffectsEvent event) {
        event.register(UltraDimensions.DEEP_SPACE.location(), new SkyEffect(UltraDimensions.DEEP_SPACE, 0x010207, true));
        event.register(UltraDimensions.LAND_OF_LIGHT.location(), new SkyEffect(UltraDimensions.LAND_OF_LIGHT, 0x0B382A, false));
        event.register(UltraDimensions.PLANET_U40.location(), new SkyEffect(UltraDimensions.PLANET_U40, 0x362612, false));
        event.register(UltraDimensions.PLANET_O50.location(), new SkyEffect(UltraDimensions.PLANET_O50, 0x13263E, false));
        event.register(UltraDimensions.MONSTER_GRAVEYARD.location(), new SkyEffect(UltraDimensions.MONSTER_GRAVEYARD, 0x26070C, false));

        // V18.2 太阳系五大行星天幕与大气雾配置
        event.register(UltraDimensions.SOLAR_MOON.location(), new SkyEffect(UltraDimensions.SOLAR_MOON, 0x020308, true));
        event.register(UltraDimensions.SOLAR_VENUS.location(), new SkyEffect(UltraDimensions.SOLAR_VENUS, 0xD8A238, false));
        event.register(UltraDimensions.SOLAR_MARS.location(), new SkyEffect(UltraDimensions.SOLAR_MARS, 0xC65D36, false));
        event.register(UltraDimensions.SOLAR_EUROPA.location(), new SkyEffect(UltraDimensions.SOLAR_EUROPA, 0x0C223B, false));
        event.register(UltraDimensions.SOLAR_SATURN_TITAN.location(), new SkyEffect(UltraDimensions.SOLAR_SATURN_TITAN, 0xB86A20, false));

        // 16 星域新增 6 颗核心特殊/破碎星球天幕与大气雾
        event.register(UltraDimensions.PLANET_NAMEK.location(), new SkyEffect(UltraDimensions.PLANET_NAMEK, 0x268C68, false));
        event.register(UltraDimensions.PLANET_KRYPTON_DOOMSDAY.location(), new SkyEffect(UltraDimensions.PLANET_KRYPTON_DOOMSDAY, 0x6E2018, false));
        event.register(UltraDimensions.PLANET_PRISM_XMAS.location(), new SkyEffect(UltraDimensions.PLANET_PRISM_XMAS, 0x3D2E6E, false));
        event.register(UltraDimensions.PLANET_EMPERA_FORGE.location(), new SkyEffect(UltraDimensions.PLANET_EMPERA_FORGE, 0x1A0A0E, false));
        event.register(UltraDimensions.PLANET_L77.location(), new SkyEffect(UltraDimensions.PLANET_L77, 0x8C3A1E, false));
        event.register(UltraDimensions.PLANET_BABEL.location(), new SkyEffect(UltraDimensions.PLANET_BABEL, 0xC4CBD6, false));
    }

    private static class SkyEffect extends DimensionSpecialEffects {
        private final ResourceKey<Level> dimension;
        private final int fogRgb;
        private final boolean vacuumLike;

        SkyEffect(ResourceKey<Level> dimension, int fogRgb, boolean vacuumLike) {
            super(Float.NaN, !vacuumLike, SkyType.NONE, false, false);
            this.dimension = dimension;
            this.fogRgb = fogRgb;
            this.vacuumLike = vacuumLike;
        }

        @Override
        public Vec3 getBrightnessDependentFogColor(Vec3 biomeFogColor, float daylight) {
            Minecraft mc = Minecraft.getInstance();
            double camY = mc.gameRenderer != null ? mc.gameRenderer.getMainCamera().getPosition().y : 64.0;
            float sf = CosmicTransitionMath.effectivePlanetarySpaceFactor(dimension, camY);
            float r = (((fogRgb >>> 16) & 0xFF) / 255f) * (1f - sf) + 0.004f * sf;
            float g = (((fogRgb >>> 8) & 0xFF) / 255f) * (1f - sf) + 0.006f * sf;
            float b = ((fogRgb & 0xFF) / 255f) * (1f - sf) + 0.015f * sf;
            return new Vec3(r, g, b);
        }

        @Override
        public boolean isFoggyAt(int x, int z) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return false;
            // 金星低层 460°C 浓硫酸云层（Y < 165）与火星全球赤色沙尘暴爆发期间自动启用体积浓雾
            if (dimension.equals(UltraDimensions.SOLAR_VENUS)) {
                double camY = mc.gameRenderer != null ? mc.gameRenderer.getMainCamera().getPosition().y : 64.0;
                return camY < 165.0;
            }
            if (dimension.equals(UltraDimensions.SOLAR_MARS)) {
                return SolarEnvironmentManager.isMartianDustStormActive(mc.level);
            }
            return false;
        }

        @Override
        public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f modelViewMatrix,
                                 Camera camera, Matrix4f projectionMatrix, boolean isFoggy, Runnable setupFog) {
            CosmicSkyRenderer.renderCosmicSky(level, partialTick, modelViewMatrix, projectionMatrix, camera, setupFog);
            return true;
        }
    }
}
