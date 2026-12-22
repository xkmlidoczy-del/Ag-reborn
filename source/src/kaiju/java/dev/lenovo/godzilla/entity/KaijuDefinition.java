package dev.lenovo.godzilla.entity;

import dev.lenovo.godzilla.academy.KaijuAcademyBridge;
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
            new KaijuDefinition("anguirus",        8.0F,  5.5F,  280.0D, 20.0D, 17.0D, 0.24D, 48.0D),
            new KaijuDefinition("rodan",           10.0F, 7.5F,  320.0D, 22.0D, 13.0D, 0.28D, 56.0D),
            new KaijuDefinition("king_ghidorah",   16.0F, 15.0F, 1000.0D, 38.0D, 24.0D, 0.21D, 72.0D),
            new KaijuDefinition("mothra",           9.0F, 5.5F,  260.0D, 18.0D, 10.0D, 0.30D, 56.0D),
            new KaijuDefinition("kong",             7.0F, 8.5F,  420.0D, 27.0D, 15.0D, 0.27D, 52.0D),
            new KaijuDefinition("gigan",            8.0F, 9.0F,  480.0D, 30.0D, 19.0D, 0.24D, 52.0D),
            new KaijuDefinition("biollante",       14.0F, 15.0F, 1000.0D, 36.0D, 22.0D, 0.16D, 56.0D),
            new KaijuDefinition("destoroyah",      11.0F, 12.0F,  900.0D, 35.0D, 23.0D, 0.23D, 60.0D),
            new KaijuDefinition("hedorah",          9.0F, 7.5F,  420.0D, 24.0D, 16.0D, 0.17D, 52.0D),
            new KaijuDefinition("megalon",          7.0F, 7.5F,  360.0D, 25.0D, 16.0D, 0.24D, 48.0D),
            new KaijuDefinition("spacegodzilla",    9.0F, 11.0F,  720.0D, 32.0D, 22.0D, 0.22D, 64.0D),
            new KaijuDefinition("battra",          10.0F, 7.5F,  440.0D, 27.0D, 17.0D, 0.27D, 58.0D),
            new KaijuDefinition("kiryu",            8.0F, 10.0F,  760.0D, 34.0D, 27.0D, 0.25D, 64.0D),
            new KaijuDefinition("shimo",           12.0F, 13.0F,  950.0D, 36.0D, 25.0D, 0.19D, 64.0D),
            new KaijuDefinition("muto",            10.0F, 8.0F,  520.0D, 29.0D, 18.0D, 0.26D, 56.0D)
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

    /** Ecological tier mapped onto ACA's ContinuousHighPowerGrowth curve (same source as TitanProfiles). */
    public double acaLevel() {
        return switch (id) {
            case "king_ghidorah", "biollante", "shimo", "destoroyah", "kiryu", "spacegodzilla" -> 4.0D;
            case "muto", "gigan", "kong", "battra" -> 3.85D;
            default -> 3.65D;
        };
    }

    public double effectiveDamageUnit() {
        return KaijuAcademyBridge.damageUnitForLevel(acaLevel());
    }

    public double effectiveHealth() {
        return KaijuAcademyBridge.encounterHealth(health, acaLevel());
    }

    public double effectiveAttack() {
        return KaijuAcademyBridge.meleeAttack(attackDamage, acaLevel());
    }

    public double effectiveArmor() {
        if (!KaijuAcademyBridge.present()) {
            return armor;
        }
        double bonus = acaLevel() >= 4.0D ? 4.0D : (acaLevel() >= 3.85D ? 6.0D : 7.0D);
        return Math.min(30.0D, armor + bonus);
    }

    public double armorToughness() {
        return Math.min(22.0D, Math.max(12.0D, Math.round(effectiveArmor() * 0.72D)));
    }

    public double knockbackResistance() {
        return acaLevel() >= 4.0D ? 1.0D : 0.92D;
    }

    public static String animation(String id, String clip) {
        return "animation." + id + "." + clip;
    }
}
