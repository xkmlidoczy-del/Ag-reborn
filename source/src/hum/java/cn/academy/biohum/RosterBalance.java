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
 * Six-tier (T0..T5) canonical combat capacity & power ledger across all 100 characters and 121 phases.
 * Aligns by default to ACA a3.87 HighPowerLevel (LV1 26 HP / 6 Shield / D=8 -> LV5 2000 HP / 600 Shield / D=110),
 * while supporting runtime switching to BARE_A382 (LV5 100 HP / 50 Shield / D=24) or HIGHPOWER_LEDGER
 * (ContinuousHighPowerGrowth.LEGACY D=10..1,000,000 for Ascalon / O5 / Omnitrix / Titan parity).
 */
public final class RosterBalance {
    public enum Tier {
        T0(0, 0.05f, false, 10.0),
        T1(1, 0.15f, false, 18.0),
        T2(2, 0.30f, false, 48.0),
        T3(3, 0.55f, true, 110.0),
        T4(4, 0.72f, true, 178.0),
        T5(5, 0.88f, true, 320.0);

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
        STANDARD_A387("standard", "标准 a3.87 本体曲线 (LV5=2000HP/600盾/D=110)"),
        BARE_A382("a382", "无装备基准参考曲线 (LV5=100HP/50盾/D=24)"),
        HIGHPOWER_LEDGER("ledger", "高能护甲/巨兽对数账本 (D=10..1,000,000)");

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
        return new Entry(actor, phase, Tier.T1, 160.0, 50.0, 20.0, 28.0);
    }

    public static EffectiveStats resolve(String actor, String phase) {
        var e = raw(actor, phase);
        double hp = e.maxHealth;
        double sh = e.maxShield;
        double d = e.basePower;

        switch (activeMode) {
            case STANDARD_A387 -> {
                // Direct planned values aligned to HighPowerLevel LV1..LV5 (2000 HP / 600 Shield / D=110)
            }
            case BARE_A382 -> {
                // Proportional mapping where LV5 (2000 HP / 600 Shield / D=110) -> 100 HP / 50 Shield / D=24
                hp = Math.max(16.0, Math.round(hp * 0.05 + 8.0));
                sh = Math.max(4.0, Math.round(sh * (50.0 / 600.0)));
                d = Math.max(4.0, d * (24.0 / 110.0));
            }
            case HIGHPOWER_LEDGER -> {
                // ContinuousHighPowerGrowth.LEGACY logarithmic anchors:
                // T0->LV1(D=10), T1->LV2(D=178), T2->LV3(D=3162), T3->LV4(D=56234), T4->LV4.65(D=380000), T5->LV5(D=1000000)
                double tierMultiplier = switch (e.tier) {
                    case T0 -> 10.0 / 12.0;
                    case T1 -> 178.0 / 28.0;
                    case T2 -> 3162.0 / 64.0;
                    case T3 -> 56234.0 / 110.0;
                    case T4 -> 380000.0 / 180.0;
                    case T5 -> 1000000.0 / 330.0;
                };
                d = d * tierMultiplier;
                hp = d * 20.0 * (e.maxHealth / Math.max(8.0, e.basePower * 16.0));
                sh = d * 10.0 * (e.maxShield / Math.max(4.0, e.basePower * 8.0));
            }
        }

        float fHp = (float) Math.min(200_000_000.0, Math.max(12.0, hp));
        float fSh = (float) Math.min(100_000_000.0, Math.max(0.0, sh));
        float fD = (float) Math.min(50_000_000.0, Math.max(2.0, d));
        float atk = Math.max(2.0f, fD * 0.24f);
        return new EffectiveStats(e.tier, fHp, fSh, fD, atk, e.tier.knockbackResistance,
                (float) e.grandRadius, e.tier.shieldSuperArmor);
    }

    /**
     * Scales legacy skill raw power (authored around old 24 HP / D=24 baseline) to the caster's
     * active phase basePower D while preserving inter-skill ratios within each character's kit.
     */
    public static float skillPower(HumNpc caster, Skills.Skill skill) {
        return skillPower(caster, skill == null ? 0.0 : skill.power());
    }

    public static float skillPower(HumNpc caster, double rawSkillPower) {
        if (rawSkillPower <= 0.0) return 0.0f;
        var stats = resolve(caster.characterId, caster.phaseId());
        // Old skills.json power was authored around LV5 D_old = 24.0 (e.g., railgun=34, yuisen=27, electric=5)
        double scale = stats.basePower() / 24.0;
        // Keep T0/T1 support heals & utility meaningful relative to ally HP pools
        return (float) Mth.clamp(rawSkillPower * Math.max(0.55, scale), 1.0, 100_000_000.0);
    }

    public static float shieldAbsorptionRatio(Tier tier) {
        return switch (tier) {
            case T0, T1 -> 0.70f;
            case T2 -> 0.78f;
            case T3 -> 0.84f;
            case T4 -> 0.88f;
            case T5 -> 0.92f;
        };
    }

    private RosterBalance() {}
}
