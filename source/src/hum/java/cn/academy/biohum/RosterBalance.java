package cn.academy.biohum;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
        T3(3, 0.50f, true, 210.0),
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

    public enum Archetype {
        CIVILIAN(0.26f, 0.0f, 0.0f, 0.18f),
        CASTER_ESPER(0.28f, 2.0f, 0.0f, 0.16f),
        TACTICAL_BRAWLER(0.31f, 10.0f, 2.0f, 0.32f),
        ASSASSIN_AGILE(0.33f, 6.0f, 1.0f, 0.30f),
        ARMORED_VANGUARD(0.29f, 16.0f, 6.0f, 0.34f),
        SAINT_APEX(0.37f, 18.0f, 7.0f, 0.38f),
        COSMIC_ENTITY(0.34f, 14.0f, 6.0f, 0.26f);

        public final float movementSpeed;
        public final float armor;
        public final float armorToughness;
        public final float meleeRatio;

        Archetype(float movementSpeed, float armor, float armorToughness, float meleeRatio) {
            this.movementSpeed = movementSpeed;
            this.armor = armor;
            this.armorToughness = armorToughness;
            this.meleeRatio = meleeRatio;
        }
    }

    private static final Set<String> SAINTS = Set.of("kanzaki", "acqua", "brunhild", "silvia", "carissa", "knight_leader");
    private static final Set<String> VANGUARDS = Set.of("kinuhata", "vento", "terra", "st_germain", "kakine", "elizard", "marian", "sogiita");
    private static final Set<String> AGILE_ASSASSINS = Set.of("kuroko", "musujime", "lessar", "frenda", "oriana", "kuroyoru", "floris", "bayloupe", "lancs", "mut_thebes");
    private static final Set<String> TACTICAL_BRAWLERS = Set.of(
            "touma", "tsuchimikado", "yomikawa", "tatemiya", "itsuwa", "kamizato", "hamazura",
            "kihara_amata", "kihara_kagun", "kihara_yuiitsu", "kihara_byouri", "kihara_enshuu", "kihara_ransuu",
            "rensa", "kumokawa_maria", "misaka_tabigake", "ht_trismegistus", "lucia", "sasha");

    public static Archetype archetypeFor(String actor, String phase, Tier tier) {
        if (tier == Tier.T0) return Archetype.CIVILIAN;
        if (SAINTS.contains(actor) || ("thor".equals(actor) && "nt10_almighty".equals(phase))) {
            return tier.rank >= Tier.T4.rank ? Archetype.SAINT_APEX : Archetype.ARMORED_VANGUARD;
        }
        if (VANGUARDS.contains(actor) || ("thor".equals(actor) && "nt05_thunder".equals(phase))) {
            return Archetype.ARMORED_VANGUARD;
        }
        if (AGILE_ASSASSINS.contains(actor)) return Archetype.ASSASSIN_AGILE;
        if (tier.rank >= Tier.T5.rank && !"ht_trismegistus".equals(actor)) return Archetype.COSMIC_ENTITY;
        if (TACTICAL_BRAWLERS.contains(actor)) return Archetype.TACTICAL_BRAWLER;
        return Archetype.CASTER_ESPER;
    }

    public record Entry(String actor, String phase, Tier tier, double maxHealth, double maxShield,
                        double basePower, double grandRadius, Archetype archetype) {}

    public record EffectiveStats(Tier tier, float maxHealth, float maxShield, float basePower,
                                 float attackDamage, float knockbackResistance, float grandRadius,
                                 boolean shieldSuperArmor, float movementSpeed, float armor,
                                 float armorToughness, Archetype archetype) {}

    private record RawEntry(String actor, String phase, String tier, double maxHealth, double maxShield,
                            double basePower, double grandRadius, String archetype) {}
    private record Book(List<RawEntry> phases) {}

    private static final Map<String, Entry> BY_KEY = new LinkedHashMap<>();
    private static volatile ScaleMode activeMode = ScaleMode.STANDARD_A387;

    static {
        try (var in = RosterBalance.class.getResourceAsStream("/assets/acabiohum/roster_balance.json")) {
            if (in == null) throw new IOException("Missing roster_balance.json");
            var book = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), Book.class);
            for (var r : book.phases) {
                var tier = Tier.valueOf(r.tier);
                var archetype = r.archetype != null && !r.archetype.isEmpty()
                        ? Archetype.valueOf(r.archetype)
                        : archetypeFor(r.actor, r.phase, tier);
                var entry = new Entry(r.actor, r.phase, tier, r.maxHealth, r.maxShield, r.basePower, r.grandRadius, archetype);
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
        return new Entry(actor, phase, Tier.T1, 200.0, 100.0, 28.0, 20.0, archetypeFor(actor, phase, Tier.T1));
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
                double targetD = switch (e.tier) {
                    case T0 -> 12.0;
                    case T1 -> 180.0;
                    case T2 -> 950.0;
                    case T3 -> 6_500.0;
                    case T4 -> 36_000.0;
                    case T5 -> 140_000.0;
                    case T6 -> 420_000.0;
                    case T7 -> 1_000_000.0;
                };
                double ratio = Mth.clamp(d / Math.max(1.0, e.tier.referenceD), 0.75, 1.35);
                double nextD = targetD * ratio;
                double scale = nextD / Math.max(1.0, e.basePower);
                d = nextD;
                hp = e.maxHealth * scale;
                sh = e.maxShield * scale;
            }
        }

        double clampedHp = Math.min(500_000_000.0, Math.max(12.0, hp));
        double clampedSh = Math.min(300_000_000.0, Math.max(0.0, sh));
        double clampedD = Math.min(100_000_000.0, Math.max(2.0, d));
        float fHp = (float) clampedHp;
        float fSh = (float) clampedSh;
        float fD = (float) clampedD;
        float atk = (float) Math.max(2.0, clampedD * e.archetype.meleeRatio);
        return new EffectiveStats(e.tier, fHp, fSh, fD, atk, e.tier.knockbackResistance,
                (float) e.grandRadius, e.tier.shieldSuperArmor, e.archetype.movementSpeed,
                e.archetype.armor, e.archetype.armorToughness, e.archetype);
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
