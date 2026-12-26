package cn.academy.biohum;

import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class PresentationConfig {
    public enum Quality {
        LOW(12, 0), STANDARD(32, 1), SHOWCASE(64, 2);

        public final int detailDistance;
        public final int extraLayers;

        Quality(int detailDistance, int extraLayers) {
            this.detailDistance = detailDistance;
            this.extraLayers = extraLayers;
        }
    }

    public enum WorldPresenceMode {
        FULL, VISUAL_ONLY, OFF
    }

    private static final ModConfigSpec SPEC;
    private static final ModConfigSpec.EnumValue<Quality> QUALITY;
    private static final ModConfigSpec.DoubleValue CAMERA_SHAKE_SCALE;
    private static final ModConfigSpec.BooleanValue SKY_ATMOSPHERE_FX;
    private static final ModConfigSpec.BooleanValue POST_BLOOM;
    private static final ModConfigSpec.BooleanValue SCREEN_REFRACTION;
    private static final ModConfigSpec.BooleanValue STORY_YSM_GLOW;
    private static final ModConfigSpec.BooleanValue STORY_YSM_SECONDARY_SWAY;

    private static final ModConfigSpec COMMON_SPEC;
    private static final ModConfigSpec.EnumValue<WorldPresenceMode> WORLD_PRESENCE_MODE;
    private static volatile WorldPresenceMode worldPresenceOverride;

    static {
        var builder = new ModConfigSpec.Builder();
        QUALITY = builder.comment("Visual detail. Hit tests, world changes and sound cues are identical.")
                .defineEnum("effectQuality", Quality.STANDARD);
        CAMERA_SHAKE_SCALE = builder.comment("Camera trauma shake scale for high-tier skills (0.0 disables shake).")
                .defineInRange("cameraShakeScale", 0.75, 0.0, 1.0);
        SKY_ATMOSPHERE_FX = builder.comment("Enable temporary local sky dimming and tint pulses during T4-T7 ultimates.")
                .define("skyAtmosphereFx", true);
        POST_BLOOM = builder.comment("Enable HDR Kawase emissive bloom when Iris is inactive and quality != LOW.")
                .define("postBloom", true);
        SCREEN_REFRACTION = builder.comment("Enable true screen-space spatial refraction when Iris is inactive and quality != LOW.")
                .define("screenRefraction", true);
        STORY_YSM_GLOW = builder.comment("Enable controlled self-emissive ysmGlow channels on Story YSM v36 appearances.")
                .define("storyYsmGlow", true);
        STORY_YSM_SECONDARY_SWAY = builder.comment("Enable lightweight secondary inertia sway for hair, skirts, ribbons and capes on Story YSM appearances.")
                .define("storyYsmSecondarySway", true);
        SPEC = builder.build();

        var common = new ModConfigSpec.Builder();
        WORLD_PRESENCE_MODE = common.comment("World presence mode for T4-T7 characters: FULL (sky + passive laws), VISUAL_ONLY (sky/auras only), OFF.")
                .defineEnum("worldPresenceMode", WorldPresenceMode.FULL);
        COMMON_SPEC = common.build();
    }

    static void register(ModContainer container) {
        container.registerConfig(ModConfig.Type.CLIENT, SPEC);
        container.registerConfig(ModConfig.Type.COMMON, COMMON_SPEC);
    }

    public static Quality quality() {
        return SPEC.isLoaded() ? QUALITY.get() : Quality.STANDARD;
    }

    public static float cameraShakeScale() {
        return SPEC.isLoaded() ? CAMERA_SHAKE_SCALE.get().floatValue() : 0.75f;
    }

    public static boolean skyAtmosphereFx() {
        return !SPEC.isLoaded() || SKY_ATMOSPHERE_FX.get();
    }

    public static boolean postBloom() {
        return !SPEC.isLoaded() || POST_BLOOM.get();
    }

    public static boolean screenRefraction() {
        return !SPEC.isLoaded() || SCREEN_REFRACTION.get();
    }

    public static boolean storyYsmGlow() {
        return !SPEC.isLoaded() || STORY_YSM_GLOW.get();
    }

    public static boolean storyYsmSecondarySway() {
        return !SPEC.isLoaded() || STORY_YSM_SECONDARY_SWAY.get();
    }

    public static WorldPresenceMode worldPresenceMode() {
        if (worldPresenceOverride != null) return worldPresenceOverride;
        return COMMON_SPEC.isLoaded() ? WORLD_PRESENCE_MODE.get() : WorldPresenceMode.FULL;
    }

    public static void setWorldPresenceModeOverride(WorldPresenceMode mode) {
        worldPresenceOverride = mode;
    }

    private PresentationConfig() {}
}
