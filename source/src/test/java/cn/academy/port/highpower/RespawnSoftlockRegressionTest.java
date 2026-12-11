package cn.academy.port.highpower;

import cn.academy.port.highpower.core.EsperDamageRules;
import cn.academy.port.highpower.core.EsperDamageRules.Decision;
import cn.academy.port.highpower.core.EsperDamageRules.Policy;
import java.nio.file.Files;
import java.nio.file.Path;

/** Regression checks for respawn softlock fixes and preservation of esper damage/shield protections. */
public final class RespawnSoftlockRegressionTest {
    private static int checks;

    private static void check(boolean ok, String msg) {
        checks++;
        if (!ok) throw new AssertionError(msg);
    }

    private static final class SameIdStub {
        private final int id;
        SameIdStub(int id) { this.id = id; }
        @Override public int hashCode() { return id; }
        @Override public boolean equals(Object o) { return o instanceof SameIdStub s && s.id == id; }
    }

    public static void main(String[] args) throws Exception {
        // 1. Exact instance identity tracking (entity ID reuse across PlayerList.respawn must never match).
        SameIdStub oldPlayer = new SameIdStub(42);
        SameIdStub respawnedPlayer = new SameIdStub(42);
        RespawnSoftlockGuard.markIdentity(oldPlayer);
        check(!RespawnSoftlockGuard.consumeIdentity(respawnedPlayer),
                "new ServerPlayer instance with reused entity ID must not consume old pending death");
        check(RespawnSoftlockGuard.consumeIdentity(oldPlayer),
                "exact ServerPlayer instance with committed death must consume once");
        check(!RespawnSoftlockGuard.consumeIdentity(oldPlayer),
                "pending death mark must be consumed on first use");

        RespawnSoftlockGuard.markIdentity(oldPlayer);
        RespawnSoftlockGuard.clearIdentity(oldPlayer);
        check(!RespawnSoftlockGuard.consumeIdentity(oldPlayer),
                "clearIdentity must remove pending death mark");

        // 2. Existing EsperDamageRules guarantees stay intact (no /kill bypass, no NaN/negative, no % cap).
        check(EsperDamageRules.decide(Policy.DEFAULT, EsperDamageRules.KILL, Float.MAX_VALUE, false) == Decision.BLOCK_KILL,
                "default policy still blocks /kill");
        check(EsperDamageRules.decide(Policy.DEFAULT, "minecraft:player_attack", 1e30, false) == Decision.ALLOW,
                "large finite damage passes ledger accounting");
        check(EsperDamageRules.decide(Policy.DEFAULT, "minecraft:generic", Double.NaN, false) == Decision.BLOCK_INVALID,
                "NaN damage remains rejected");
        check(EsperDamageRules.forcedDeath(Policy.DEFAULT, true, false),
                "forced death behind living ledger remains blocked");

        // 3. Source-level wiring verification across main and submods.
        Path root = Path.of("src");
        String guardSrc = Files.readString(root.resolve("main/java/cn/academy/port/highpower/RespawnSoftlockGuard.java"));
        check(!guardSrc.contains("net.minecraft.client"), "RespawnSoftlockGuard must never import client classes");

        String mixinsJson = Files.readString(root.resolve("main/resources/academy.combat-attributes.mixins.json"));
        check(mixinsJson.contains("RespawnSoftlockMixin") && mixinsJson.contains("ControlledPlayerHitMixin"),
                "combat mixins config must register RespawnSoftlockMixin and ControlledPlayerHitMixin");

        String erasureSrc = Files.readString(root.resolve("main/java/cn/academy/port/api/CombatErasure.java"));
        check(erasureSrc.contains("if (player.getHealth() > 0F) return false;"),
                "CombatErasure must verify health <= 0 before calling die()");

        String esperGuardSrc = Files.readString(root.resolve("main/java/cn/academy/port/highpower/EsperDamageGuard.java"));
        check(esperGuardSrc.contains("positiveHealthForcedDie") && esperGuardSrc.contains("player.getHealth() > 0.0F"),
                "EsperDamageGuard must block positive-health die() even for un-enrolled players");

        String gauntletSrc = Files.readString(root.resolve("infinity/java/cn/aca/infinity/GauntletService.java"));
        check(gauntletSrc.contains("!player.isAlive() || player.isDeadOrDying()"),
                "GauntletService.handleAction must reject dead players");

        String abilitiesSrc = Files.readString(root.resolve("infinity/java/cn/aca/infinity/StoneAbilities.java"));
        check(abilitiesSrc.contains("castSkill") && abilitiesSrc.contains("castSnap")
                && abilitiesSrc.contains("!player.isAlive() || player.isDeadOrDying()"),
                "StoneAbilities must reject dead players");

        String d67Src = Files.readString(root.resolve("domain67/java/cn/aca/domain67/Domain67Manager.java"));
        check(d67Src.contains("!player.isAlive() || player.isDeadOrDying()"),
                "Domain67Manager.handlePlayerAction must reject dead players");

        String ascalonProtSrc = Files.readString(root.resolve("omnitrix/java/cn/aca/omnitrix/mixin/AscalonProtection.java"));
        check(ascalonProtSrc.contains("p.deathTime > 0"),
                "AscalonProtection.getHealth must not mask dead entities once deathTime > 0");

        String ascalonSvcSrc = Files.readString(root.resolve("omnitrix/java/cn/aca/omnitrix/AscalonService.java"));
        check(ascalonSvcSrc.contains("sp.deathTime <= 0 && isProtected(sp)"),
                "AscalonService.blockForcedRemoval must allow PlayerList.respawn cleanup when deathTime > 0");

        String clientGuardSrc = Files.readString(root.resolve("main/java/cn/academy/port/client/RespawnSoftlockClientGuard.java"));
        check(clientGuardSrc.contains("DeathScreen") && clientGuardSrc.contains("mc.setScreen(null)"),
                "RespawnSoftlockClientGuard must close stale DeathScreen on positive health");

        System.out.println("PASS RespawnSoftlockRegressionTest " + checks + " checks");
    }
}
