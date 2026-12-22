package dev.lenovo.godzilla.entity;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Stable runtime catalog for the fifteen reference-driven kaiju. */
public record KaijuDefinition(String id, float width, float height, double health,
                              double attackDamage, double armor, double movementSpeed,
                              double followRange) {
    public static final List<String> ACTIONS = List.of(
            "turn", "signature", "attack", "heavy_attack", "sweep_attack", "roar", "react", "special_attack", "taunt", "leap_slam");

    private static final List<KaijuDefinition> DEFINITIONS = List.of(
            new KaijuDefinition("anguirus",        8.0F,  5.5F,  900.0D, 38.0D, 24.0D, 0.24D, 48.0D),
            new KaijuDefinition("rodan",           10.0F, 7.5F,  950.0D, 42.0D, 20.0D, 0.28D, 56.0D),
            new KaijuDefinition("king_ghidorah",   16.0F, 15.0F, 2400.0D, 66.0D, 28.0D, 0.21D, 72.0D),
            new KaijuDefinition("mothra",           9.0F, 5.5F,  850.0D, 36.0D, 20.0D, 0.30D, 56.0D),
            new KaijuDefinition("kong",             7.0F, 8.5F, 1200.0D, 52.0D, 22.0D, 0.27D, 52.0D),
            new KaijuDefinition("gigan",            8.0F, 9.0F, 1250.0D, 50.0D, 24.0D, 0.24D, 52.0D),
            new KaijuDefinition("biollante",       14.0F, 15.0F, 2200.0D, 60.0D, 26.0D, 0.16D, 56.0D),
            new KaijuDefinition("destoroyah",      11.0F, 12.0F, 2200.0D, 62.0D, 28.0D, 0.23D, 60.0D),
            new KaijuDefinition("hedorah",          9.0F, 7.5F, 1100.0D, 42.0D, 22.0D, 0.17D, 52.0D),
            new KaijuDefinition("megalon",          7.0F, 7.5F, 1000.0D, 44.0D, 22.0D, 0.24D, 48.0D),
            new KaijuDefinition("spacegodzilla",    9.0F, 11.0F, 1850.0D, 58.0D, 26.0D, 0.22D, 64.0D),
            new KaijuDefinition("battra",          10.0F, 7.5F, 1150.0D, 46.0D, 22.0D, 0.27D, 58.0D),
            new KaijuDefinition("kiryu",            8.0F, 10.0F, 1800.0D, 58.0D, 30.0D, 0.25D, 64.0D),
            new KaijuDefinition("shimo",           12.0F, 13.0F, 2300.0D, 62.0D, 28.0D, 0.19D, 64.0D),
            new KaijuDefinition("muto",            10.0F, 8.0F, 1300.0D, 48.0D, 24.0D, 0.26D, 56.0D)
    );

    private static final Map<String, KaijuDefinition> BY_ID;

    static {
        Map<String, KaijuDefinition> definitions = new LinkedHashMap<>();
        for (KaijuDefinition definition : DEFINITIONS) {
            if (definitions.put(definition.id(), definition) != null) {
                throw new ExceptionInInitializerError("Duplicate kaiju id " + definition.id());
            }
        }
        BY_ID = Map.copyOf(definitions);
    }

    public static List<KaijuDefinition> all() {
        return DEFINITIONS;
    }

    public static KaijuDefinition byId(String id) {
        return id == null ? null : BY_ID.get(id);
    }

    public boolean isFlyer() {
        return "rodan".equals(id) || "mothra".equals(id) || "battra".equals(id);
    }

    public boolean isSemiAerial() {
        return "king_ghidorah".equals(id);
    }

    public double armorToughness() {
        return Math.min(22.0D, Math.max(12.0D, Math.round(armor * 0.72D)));
    }

    public double knockbackResistance() {
        return health >= 1800.0D ? 1.0D : 0.92D;
    }

    public static String animation(String id, String clip) {
        return "animation." + id + "." + clip;
    }
}
