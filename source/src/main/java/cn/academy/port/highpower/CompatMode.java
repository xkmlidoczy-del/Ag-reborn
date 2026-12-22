package cn.academy.port.highpower;

import cn.academy.port.AcademyConfig;
import java.util.Set;
import java.util.TreeSet;
import net.neoforged.fml.ModList;

/**
 * Open compatibility for the high-power ledger. The closed vanilla contracts stay available (config
 * {@code highPowerOpenCompat=false}, or JVM property {@code academy.compat.strict}); in open mode the pre-checks that only
 * ask "is every loaded mod, pack, class, item, effect and enchantment on the reviewed list" are skipped. Per-transaction
 * validation in {@link HighPowerCombat} is unchanged: a damage transaction that a foreign hook altered is refused and
 * falls back to ordinary combat.
 */
public final class CompatMode {
    private static final Set<String> KNOWN = Set.of("minecraft", "neoforge", "academy", "sable", "sablecompanion", "veil", "geckolib");
    private static volatile Boolean override;
    private static volatile boolean modRuntimeActive;

    private CompatMode() {}

    public static void markModRuntimeActive() { modRuntimeActive = true; }

    public static boolean open() {
        Boolean forced = override;
        if (forced != null) return forced;
        if (Boolean.getBoolean("academy.compat.strict")) return false;
        try { return AcademyConfig.HIGH_POWER_OPEN_COMPAT.get(); }
        catch (IllegalStateException configNotLoaded) { return true; }
    }

    /** True only inside a live NeoForge runtime with open compatibility active; standalone ASM/unit oracles stay closed. */
    public static boolean openGameplay() {
        Boolean forced = override;
        if (forced != null) return forced;
        if (!modRuntimeActive || Boolean.getBoolean("academy.compat.strict")) return false;
        try { return AcademyConfig.HIGH_POWER_OPEN_COMPAT.get(); }
        catch (IllegalStateException configNotLoaded) { return true; }
    }

    /** Test hook: null restores the configured value. */
    public static void override(Boolean value) { override = value; }

    /** Mod ids outside the reviewed base set, for the one-time server log and player notice. */
    public static Set<String> foreignMods() {
        Set<String> out = new TreeSet<>();
        for (var info : ModList.get().getMods()) {
            if ("acamech".equals(info.getModId()) && "0.4.5".equals(info.getVersion().toString())) continue;
            if ("acabiohum".equals(info.getModId()) && "0.9.1".equals(info.getVersion().toString())) continue;
            if ("aca_fauna".equals(info.getModId()) && "0.1.18".equals(info.getVersion().toString())) continue;
            if ("aca_omnitrix".equals(info.getModId()) && "0.8.4".equals(info.getVersion().toString())) continue;
            if ("aca_infinity".equals(info.getModId()) && "0.5.6".equals(info.getVersion().toString())) continue;
            if ("aca_domain67".equals(info.getModId()) && "1.2.2".equals(info.getVersion().toString())) continue;
            if ("titanecology".equals(info.getModId()) && "0.1.0".equals(info.getVersion().toString())) continue;
            if ("aca_ultraman".equals(info.getModId()) && "1.7.0".equals(info.getVersion().toString())) continue;
            if ("godzilla".equals(info.getModId()) && "6.0.0".equals(info.getVersion().toString())) continue;
            if (!KNOWN.contains(info.getModId())) out.add(info.getModId());
        }
        return out;
    }
}
