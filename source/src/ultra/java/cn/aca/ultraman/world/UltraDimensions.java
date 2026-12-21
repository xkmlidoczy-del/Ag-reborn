package cn.aca.ultraman.world;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;

import java.util.List;

public final class UltraDimensions {
    public static final ResourceKey<Level> DEEP_SPACE = key("deep_space");
    public static final ResourceKey<Level> LAND_OF_LIGHT = key("land_of_light");
    public static final ResourceKey<Level> PLANET_U40 = key("planet_u40");
    public static final ResourceKey<Level> PLANET_O50 = key("planet_o50");
    public static final ResourceKey<Level> MONSTER_GRAVEYARD = key("monster_graveyard");

    // V18.2 太阳系近邻圈五大行星/卫星维度（EX-01 ~ EX-05）
    public static final ResourceKey<Level> SOLAR_MOON = key("solar_moon");
    public static final ResourceKey<Level> SOLAR_VENUS = key("solar_venus");
    public static final ResourceKey<Level> SOLAR_MARS = key("solar_mars");
    public static final ResourceKey<Level> SOLAR_EUROPA = key("solar_europa");
    public static final ResourceKey<Level> SOLAR_SATURN_TITAN = key("solar_saturn_titan");

    public static final List<ResourceKey<Level>> SOLAR_SYSTEM_DIMENSIONS = List.of(
            SOLAR_MOON,
            SOLAR_VENUS,
            SOLAR_MARS,
            SOLAR_EUROPA,
            SOLAR_SATURN_TITAN
    );

    private UltraDimensions() {}

    public static boolean isSolarSystemDimension(ResourceKey<Level> dim) {
        return SOLAR_SYSTEM_DIMENSIONS.contains(dim);
    }

    private static ResourceKey<Level> key(String name) {
        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("aca_ultraman", name));
    }
}
