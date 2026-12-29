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

    // V21.0 外环与破碎/特殊核心星球（6 颗，不含非星球 lly/露露耶）
    public static final ResourceKey<Level> PLANET_NAMEK = key("planet_namek");
    public static final ResourceKey<Level> PLANET_KRYPTON_DOOMSDAY = key("planet_krypton_doomsday");
    public static final ResourceKey<Level> PLANET_PRISM_XMAS = key("planet_prism_xmas");
    public static final ResourceKey<Level> PLANET_EMPERA_FORGE = key("planet_empera_forge");
    public static final ResourceKey<Level> PLANET_L77 = key("planet_l77");
    public static final ResourceKey<Level> PLANET_BABEL = key("planet_babel");

    public static final List<ResourceKey<Level>> SOLAR_SYSTEM_DIMENSIONS = List.of(
            SOLAR_MOON,
            SOLAR_VENUS,
            SOLAR_MARS,
            SOLAR_EUROPA,
            SOLAR_SATURN_TITAN
    );

    public static final List<ResourceKey<Level>> ALL_NEW_COSMIC_DIMENSIONS = List.of(
            PLANET_NAMEK,
            PLANET_KRYPTON_DOOMSDAY,
            PLANET_PRISM_XMAS,
            PLANET_EMPERA_FORGE,
            PLANET_L77,
            PLANET_BABEL
    );

    private UltraDimensions() {}

    public static boolean isSolarSystemDimension(ResourceKey<Level> dim) {
        return SOLAR_SYSTEM_DIMENSIONS.contains(dim);
    }

    public static boolean isNewCosmicDimension(ResourceKey<Level> dim) {
        return ALL_NEW_COSMIC_DIMENSIONS.contains(dim);
    }

    private static ResourceKey<Level> key(String name) {
        return ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath("aca_ultraman", name));
    }
}
