package dev.lenovo.godzilla.client;

import java.util.Map;

/**
 * Per-species PBR-Lite material properties, Rim lighting, and atmospheric sky themes
 * for Godzilla and all 15 kaiju.
 */
public final class KaijuMaterialProfile {
    public enum SkyTheme {
        NONE,
        ATOMIC_STORM,
        GHIDORAH_STORM,
        BLIZZARD_AURORA,
        VOLCANIC_ASH,
        DIVINE_MIST,
        COSMIC_RIFT,
        CRIMSON_ECLIPSE,
        BIO_SPORE,
        EMP_AURORA
    }

    public record Material(
            float roughness,
            float metallic,
            float subsurface,
            float rimStrength,
            int rimRgb,
            int energyRgb,
            SkyTheme skyTheme
    ) {
        public static final Material DEFAULT = new Material(
                0.55F, 0.06F, 0.05F, 0.65F, 0x90C8FF, 0x48D0FF, SkyTheme.NONE);
    }

    private static final Map<String, Material> MATERIALS = Map.ofEntries(
            Map.entry("godzilla",      new Material(0.46F, 0.10F, 0.14F, 0.85F, 0x3CC8FF, 0x22D8FF, SkyTheme.ATOMIC_STORM)),
            Map.entry("king_ghidorah", new Material(0.54F, 0.42F, 0.14F, 0.52F, 0xFFD858, 0xFFCC22, SkyTheme.GHIDORAH_STORM)),
            Map.entry("shimo",         new Material(0.18F, 0.14F, 0.72F, 0.90F, 0xA8F6FF, 0x62E6FF, SkyTheme.BLIZZARD_AURORA)),
            Map.entry("kiryu",         new Material(0.20F, 0.90F, 0.00F, 0.85F, 0x8CE6FF, 0x55E0FF, SkyTheme.BLIZZARD_AURORA)),
            Map.entry("kong",          new Material(0.68F, 0.05F, 0.12F, 0.62F, 0xFFB878, 0x22D4FF, SkyTheme.NONE)),
            Map.entry("rodan",         new Material(0.44F, 0.18F, 0.35F, 0.90F, 0xFF6A1A, 0xFF5511, SkyTheme.VOLCANIC_ASH)),
            Map.entry("destoroyah",    new Material(0.32F, 0.28F, 0.30F, 0.90F, 0xFF2888, 0xFF2896, SkyTheme.CRIMSON_ECLIPSE)),
            Map.entry("spacegodzilla", new Material(0.24F, 0.32F, 0.45F, 0.90F, 0xD85CFF, 0xD63CFF, SkyTheme.COSMIC_RIFT)),
            Map.entry("mothra",        new Material(0.42F, 0.12F, 0.55F, 0.85F, 0xFFF099, 0xFFE678, SkyTheme.DIVINE_MIST)),
            Map.entry("battra",        new Material(0.36F, 0.25F, 0.22F, 0.85F, 0xBC42FF, 0xBA28FF, SkyTheme.CRIMSON_ECLIPSE)),
            Map.entry("gigan",         new Material(0.24F, 0.82F, 0.04F, 0.82F, 0xFF4252, 0xFF2438, SkyTheme.EMP_AURORA)),
            Map.entry("megalon",       new Material(0.28F, 0.58F, 0.05F, 0.78F, 0xFFB845, 0xFF961C, SkyTheme.NONE)),
            Map.entry("muto",          new Material(0.34F, 0.24F, 0.20F, 0.85F, 0xFF3A1C, 0xFF2810, SkyTheme.EMP_AURORA)),
            Map.entry("biollante",     new Material(0.50F, 0.04F, 0.48F, 0.72F, 0x72FF58, 0x5CE832, SkyTheme.BIO_SPORE)),
            Map.entry("hedorah",       new Material(0.14F, 0.38F, 0.28F, 0.80F, 0xF22424, 0xE8C838, SkyTheme.BIO_SPORE)),
            Map.entry("anguirus",      new Material(0.56F, 0.14F, 0.08F, 0.72F, 0xE2CCB0, 0xC8A882, SkyTheme.NONE))
    );

    public static Material of(String entityId) {
        if (entityId == null) {
            return Material.DEFAULT;
        }
        return MATERIALS.getOrDefault(entityId, Material.DEFAULT);
    }

    private KaijuMaterialProfile() {}
}
