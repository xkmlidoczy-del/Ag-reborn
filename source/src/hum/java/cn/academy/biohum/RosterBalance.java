package cn.academy.biohum;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.util.Mth;

/**
 * Eight-tier (T0..T7) canonical Toaru combat capacity & cosmic power ledger across all 100 characters and 121 phases.
 *
 * Strictly enforces ZERO hidden damage reduction multipliers: all incoming non-negated hits deduct 1:1 from real
 * exponential Shield and HP pools, paired with explicit diegetic 3D defense spectacles in ApexShieldPhenomenon.
 *
 * Supports three runtime scale modes:
 * - STANDARD_A387: Direct exponential 8-tier curve (T0=45..65 HP -> T3 LV5=2800..4800 HP -> T7 True Magic God=820,000..960,000 HP)
 * - BARE_A382: Compressed reference scale (T3 Mikoto: 380 HP / 180 Shield / D≈65.69)
 * - HIGHPOWER_LEDGER: Logarithmic ContinuousHighPowerGrowth ledger (D=12 -> 1,000,000) for Ascalon / Omnitrix / Titan parity.
 */
public final class RosterBalance {
    public enum Tier {
        T0(0, 0.02f, false, 10.0),
        T1(1, 0.12f, false, 28.0),
        T2(2, 0.28f, false, 105.0),
        T3(3, 0.50f, true, 330.0),
        T4(4, 0.68f, true, 1600.0),
        T5(5, 0.82f, true, 7200.0),
        T6(6, 0.92f, true, 42000.0),
        T7(7, 0.98f, true, 150000.0);

        public final int rank;
        public final float knockbackResistance;
        public final boolean shieldSuperArmor;
        public final double referenceD;

        Tier(int rank, float knockbackResistance, boolean shieldSuperArmor, double referenceD) {
            this.rank = rank;
            this.knockbackResistance = knockbackResistance;
            this.shieldSuperArmor = shieldSuperArmor;
            this.referenceD = referenceD;
        }
    }

    public enum ScaleMode {
        STANDARD_A387("standard", "八阶标准原著指数曲线 (T0=55HP -> T3 LV5=3600HP -> T7真魔神=960,000HP)"),
        BARE_A382("a382", "紧凑沙盒基准曲线（T3御坂示例 380HP/180盾/D≈65.69）"),
        HIGHPOWER_LEDGER("ledger", "高能护甲/巨兽百万对数账本 (D=12..1,000,000)");

        public final String key;
        public final String title;

        ScaleMode(String key, String title) {
            this.key = key;
            this.title = title;
        }

        public static ScaleMode byKey(String key) {
            for (var m : values()) if (m.key.equalsIgnoreCase(key)) return m;
            return STANDARD_A387;
        }
    }

    public record Entry(String actor, String phase, Tier tier, double maxHealth, double maxShield,
                        double basePower, double grandRadius) {}

    public record EffectiveStats(Tier tier, float maxHealth, float maxShield, float basePower,
                                 float attackDamage, float knockbackResistance, float grandRadius,
                                 boolean shieldSuperArmor) {}

    private record RawEntry(String actor, String phase, String tier, double maxHealth, double maxShield,
                            double basePower, double grandRadius) {}
    private record Book(List<RawEntry> phases) {}

    private static final Map<String, Entry> BY_KEY = new LinkedHashMap<>();
    private static volatile ScaleMode activeMode = ScaleMode.STANDARD_A387;

    static {
        try (var in = RosterBalance.class.getResourceAsStream("/assets/acabiohum/roster_balance.json")) {
            if (in == null) throw new IOException("Missing roster_balance.json");
            var book = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), Book.class);
            for (var r : book.phases) {
                var tier = Tier.valueOf(r.tier);
                var entry = new Entry(r.actor, r.phase, tier, r.maxHealth, r.maxShield, r.basePower, r.grandRadius);
                if (BY_KEY.putIfAbsent(key(r.actor, r.phase), entry) != null) {
                    throw new IOException("Duplicate roster_balance entry: " + r.actor + "/" + r.phase);
                }
            }
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    private static String key(String actor, String phase) {
        return actor + ":" + phase;
    }

    public static ScaleMode mode() {
        return activeMode;
    }

    public static void setMode(ScaleMode mode) {
        activeMode = mode == null ? ScaleMode.STANDARD_A387 : mode;
    }

    public static int size() {
        return BY_KEY.size();
    }

    public static Entry raw(String actor, String phase) {
        var found = BY_KEY.get(key(actor, phase));
        if (found != null) return found;
        var profile = Profiles.ALL.get(actor);
        if (profile != null) {
            found = BY_KEY.get(key(actor, profile.phase()));
            if (found != null) return found;
        }
        return new Entry(actor, phase, Tier.T1, 200.0, 100.0, 28.0, 20.0);
    }

    public static EffectiveStats resolve(String actor, String phase) {
        var e = raw(actor, phase);
        double hp = e.maxHealth;
        double sh = e.maxShield;
        double d = e.basePower;

        switch (activeMode) {
            case STANDARD_A387 -> {
                // Direct 8-tier exponential canon values from roster_balance.json
            }
            case BARE_A382 -> {
                hp = Math.max(16.0, Math.round(Math.pow(hp, 0.68) * 1.45));
                sh = Math.max(4.0, Math.round(Math.pow(Math.max(1.0, sh), 0.68) * 1.10));
                d = Math.max(4.0, Math.pow(d, 0.66) * 1.35);
            }
            case HIGHPOWER_LEDGER -> {
                double tierMultiplier = switch (e.tier) {
                    case T0 -> 12.0 / 10.0;
                    case T1 -> 180.0 / 28.0;
                    case T2 -> 950.0 / 105.0;
                    case T3 -> 6500.0 / 330.0;
                    case T4 -> 36000.0 / 1400.0;
                    case T5 -> 140000.0 / 7000.0;
                    case T6 -> 420000.0 / 42000.0;
                    case T7 -> 1000000.0 / 150000.0;
                };
                d = d * tierMultiplier;
                hp = e.maxHealth * tierMultiplier;
                sh = e.maxShield * tierMultiplier;
            }
        }

        float fHp = (float) Math.min(500_000_000.0, Math.max(12.0, hp));
        float fSh = (float) Math.min(300_000_000.0, Math.max(0.0, sh));
        float fD = (float) Math.min(100_000_000.0, Math.max(2.0, d));
        float atk = Math.max(2.0f, fD * 0.22f);
        return new EffectiveStats(e.tier, fHp, fSh, fD, atk, e.tier.knockbackResistance,
                (float) e.grandRadius, e.tier.shieldSuperArmor);
    }

    /**
     * Scales skill raw power (authored around D=24.0 reference) to the caster's active 8-tier basePower D
     * while preserving intra-kit skill ratios.
     */
    public static float skillPower(HumNpc caster, Skills.Skill skill) {
        return skillPower(caster, skill == null ? 0.0 : skill.power());
    }

    public static float skillPower(HumNpc caster, double rawSkillPower) {
        if (rawSkillPower <= 0.0) return 0.0f;
        var stats = resolve(caster.characterId, caster.phaseId());
        double scale = stats.basePower() / 24.0;
        return (float) Mth.clamp(rawSkillPower * Math.max(0.45, scale), 1.0, 200_000_000.0);
    }

    /** Strictly 1.0f (100% 1:1 absorption against real shield pool, zero hidden % mitigation or partial leak). */
    public static float shieldAbsorptionRatio(Tier tier) {
        return 1.0f;
    }

    private RosterBalance() {}
}
