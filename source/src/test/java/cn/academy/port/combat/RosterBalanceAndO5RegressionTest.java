package cn.academy.port.combat;

import cn.academy.port.city.defense.O5Moves;
import com.google.gson.JsonParser;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.EnumSet;
import java.util.Objects;

/**
 * Pure JVM regression checks for:
 * 1. T0 & T3 canon LV1-LV5 vs NPC parity in roster_balance.json (leaving T4-T7 intact)
 * 2. Smooth monotonic HIGHPOWER_LEDGER scaling
 * 3. Multi-dimensional Archetype derivation across the roster
 * 4. Shared O5 factorial damage helper
 */
public final class RosterBalanceAndO5RegressionTest {
    private static int checks;

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError("FAIL: " + msg);
        checks++;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void main(String[] args) throws Exception {
        Class<?> rb = Class.forName("cn.academy.biohum.RosterBalance");
        Class<? extends Enum> modeEnum = (Class<? extends Enum>) Class.forName("cn.academy.biohum.RosterBalance$ScaleMode");
        Class<? extends Enum> archEnum = (Class<? extends Enum>) Class.forName("cn.academy.biohum.RosterBalance$Archetype");
        var setMode = rb.getMethod("setMode", modeEnum);
        var sizeMethod = rb.getMethod("size");
        var resolveMethod = rb.getMethod("resolve", String.class, String.class);

        Enum<?> stdMode = Enum.valueOf(modeEnum, "STANDARD_A387");
        Enum<?> ledgerMode = Enum.valueOf(modeEnum, "HIGHPOWER_LEDGER");

        setMode.invoke(null, stdMode);
        int totalPhases = (int) sizeMethod.invoke(null);
        check(totalPhases == 121, "expected 121 roster phases, got " + totalPhases);

        try (var in = rb.getResourceAsStream("/assets/acabiohum/roster_balance.json")) {
            Objects.requireNonNull(in, "roster_balance.json missing");
            var root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            var phases = root.getAsJsonArray("phases");
            int t0Count = 0, t3Count = 0, t4PlusCount = 0;
            double minT4Ehp = Double.MAX_VALUE, minT4D = Double.MAX_VALUE;
            Class<?> wpCls = Class.forName("cn.academy.biohum.WorldPresenceProfile");
            var wpResolve = wpCls.getMethod("resolve", String.class, String.class);

            for (var el : phases) {
                var obj = el.getAsJsonObject();
                String actor = obj.get("actor").getAsString();
                String phase = obj.get("phase").getAsString();
                String tier = obj.get("tier").getAsString();
                double hp = obj.get("maxHealth").getAsDouble();
                double sh = obj.get("maxShield").getAsDouble();
                double d = obj.get("basePower").getAsDouble();
                double ehp = hp + sh;

                if ("T0".equals(tier)) {
                    t0Count++;
                    check(ehp / d >= 8.5, actor + ":" + phase + " T0 EHP/D must be >= 8.5, got " + (ehp / d));
                } else if ("T3".equals(tier)) {
                    t3Count++;
                    check(d >= 170.0 && d <= 245.0,
                            actor + ":" + phase + " T3 basePower must be in [170,245], got " + d);
                    check(ehp >= 3200.0 && ehp <= 4500.0,
                            actor + ":" + phase + " T3 EHP must be in [3200,4500], got " + ehp);
                    check(ehp / d <= 22.0, actor + ":" + phase + " T3 EHP/D outlier check: " + (ehp / d));
                } else if ("T4".equals(tier) || "T5".equals(tier) || "T6".equals(tier) || "T7".equals(tier)) {
                    t4PlusCount++;
                    minT4Ehp = Math.min(minT4Ehp, ehp);
                    minT4D = Math.min(minT4D, d);
                    Object wpEntry = wpResolve.invoke(null, actor, phase);
                    check(wpEntry != null, "Every T4-T7 phase must have a WorldPresenceProfile: " + actor + ":" + phase);
                }
            }
            check(t0Count == 10, "expected 10 T0 phases, got " + t0Count);
            check(t3Count == 23, "expected 23 T3 phases, got " + t3Count);
            check(t4PlusCount == 46 && minT4Ehp >= 15000.0 && minT4D >= 900.0,
                    "T4-T7 must remain unbeatable for LV5 players and cover all 46 phases: count=" + t4PlusCount
                            + ", minEHP=" + minT4Ehp + ", minD=" + minT4D);
        }

        // Check multi-dimensional archetypes & distinct physical/melee stats
        Class<?> statsCls = Class.forName("cn.academy.biohum.RosterBalance$EffectiveStats");
        var mSpeed = statsCls.getMethod("movementSpeed");
        var mArmor = statsCls.getMethod("armor");
        var mAtk = statsCls.getMethod("attackDamage");
        var mPow = statsCls.getMethod("basePower");
        var mHp = statsCls.getMethod("maxHealth");
        var mSh = statsCls.getMethod("maxShield");
        var mArch = statsCls.getMethod("archetype");

        var archetypesSeen = EnumSet.noneOf(archEnum);
        Object uiStats = resolveMethod.invoke(null, "uiharu", "ot08_judgment");
        Object mikotoStats = resolveMethod.invoke(null, "mikoto", "ot03");
        Object toumaStats = resolveMethod.invoke(null, "touma", "ot03");
        Object kurokoStats = resolveMethod.invoke(null, "kuroko", "ot08");
        Object kinuhataStats = resolveMethod.invoke(null, "kinuhata", "ot15_item");
        Object kanzakiStats = resolveMethod.invoke(null, "kanzaki", "ot16");
        Object othinusStats = resolveMethod.invoke(null, "othinus", "nt09_magic_god");

        for (Object st : new Object[]{uiStats, mikotoStats, toumaStats, kurokoStats, kinuhataStats, kanzakiStats, othinusStats}) {
            archetypesSeen.add((Enum) mArch.invoke(st));
        }

        check(archetypesSeen.size() == archEnum.getEnumConstants().length,
                "all 7 archetypes must be reachable: " + archetypesSeen);
        check((float) mSpeed.invoke(kanzakiStats) > (float) mSpeed.invoke(mikotoStats)
                        && (float) mSpeed.invoke(kurokoStats) > (float) mSpeed.invoke(uiStats),
                "movement speeds must differentiate agile/saint vs caster/civilian");
        check((float) mArmor.invoke(kinuhataStats) > (float) mArmor.invoke(mikotoStats)
                        && (float) mArmor.invoke(mikotoStats) > (float) mArmor.invoke(uiStats),
                "armor values must differentiate vanguard vs caster vs civilian");
        check((float) mAtk.invoke(toumaStats) / (float) mPow.invoke(toumaStats)
                        > (float) mAtk.invoke(mikotoStats) / (float) mPow.invoke(mikotoStats),
                "brawlers must retain higher meleeRatio than casters");

        // Verify HIGHPOWER_LEDGER monotonic progression across all 8 tiers
        try {
            setMode.invoke(null, ledgerMode);
            String[][] samples = {
                {"saten", "ot08_school"},
                {"touma", "ot03"},
                {"kuroko", "ot08"},
                {"mikoto", "ot03"},
                {"kanzaki", "ot16"},
                {"fiamma", "ot22_holy_right"},
                {"aiwass", "ot19_manifestation"},
                {"othinus", "nt09_magic_god"}
            };
            float prevD = 0f;
            for (var sample : samples) {
                Object s = resolveMethod.invoke(null, sample[0], sample[1]);
                float d = (float) mPow.invoke(s);
                float hp = (float) mHp.invoke(s);
                float sh = (float) mSh.invoke(s);
                check(Float.isFinite(d) && Float.isFinite(hp) && Float.isFinite(sh),
                        "finite HIGHPOWER_LEDGER stats for " + sample[0]);
                check(d > prevD,
                        "HIGHPOWER_LEDGER must increase strictly across tiers: " + sample[0] + " d=" + d + " prev=" + prevD);
                prevD = d;
            }
        } finally {
            setMode.invoke(null, stdMode);
        }

        // Verify O5 factorial helper matches 1!..50!
        check(O5Moves.factorialDamage(1) == 1.0f, "1! == 1");
        check(O5Moves.factorialDamage(2) == 2.0f, "2! == 2");
        check(O5Moves.factorialDamage(5) == 120.0f, "5! == 120");
        check(Float.isFinite(O5Moves.factorialDamage(34)), "34! finite");
        check(O5Moves.factorialDamage(50) == Float.MAX_VALUE, "50! == Float.MAX_VALUE");

        System.out.println("[RosterBalanceAndO5RegressionTest] Passed " + checks + " checks.");
    }
}
