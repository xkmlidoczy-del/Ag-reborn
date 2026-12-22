package cn.academy.port.gametest;

import cn.academy.port.highpower.CombatAttributes;
import cn.academy.port.highpower.CompatMode;
import cn.academy.port.highpower.EsperDamageGuard;
import cn.academy.port.highpower.VanillaCombatContract;
import cn.academy.port.highpower.VanillaMiningContract;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.gametest.GameTestHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** ACA 本体嵌入 godzilla 6.0.0（原生 ContinuousHighPowerGrowth 动态等级分化 / 零限伤 / 统一 EsperDamageGuard 防抹杀 / 破无敌帧）运行时验证。 */
@GameTestHolder("academy_kaiju_integration")
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = "academy")
public final class KaijuIntegrationRuntimeTests {
    private static final String TEMPLATE = "kaiju_integration_empty", BATCH = "kaiju_integration";
    private static final List<String> ALL_KAIJU_IDS = List.of(
            "godzilla", "anguirus", "rodan", "king_ghidorah", "mothra", "kong",
            "gigan", "biollante", "destoroyah", "hedorah", "megalon",
            "spacegodzilla", "battra", "kiryu", "shimo", "muto"
    );

    private KaijuIntegrationRuntimeTests() {}

    @SubscribeEvent
    public static void installTemplate(LevelEvent.Load event) {
        if (!GameTestHooks.isGametestEnabled() || !(event.getLevel() instanceof ServerLevel level)) return;
        CompoundTag tag = new CompoundTag(), cell = new CompoundTag(), air = new CompoundTag();
        ListTag size = new ListTag(), position = new ListTag(), blocks = new ListTag(), palette = new ListTag();
        for (int dimension : new int[] {48, 12, 48}) size.add(IntTag.valueOf(dimension));
        for (int axis = 0; axis < 3; axis++) position.add(IntTag.valueOf(0));
        cell.put("pos", position); cell.putInt("state", 0); blocks.add(cell); air.putString("Name", "minecraft:air"); palette.add(air);
        tag.put("size", size); tag.put("blocks", blocks); tag.put("palette", palette); tag.put("entities", new ListTag());
        level.getStructureManager().getOrCreate(ResourceLocation.fromNamespaceAndPath("academy_kaiju_integration", TEMPLATE))
                .load(level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BLOCK), tag);
    }

    private static Object callStatic(String owner, String name, Class<?>[] types, Object... args) {
        try {
            Class<?> type = Class.forName(owner);
            Method method = type.getMethod(name, types);
            return method.invoke(null, args);
        } catch (ReflectiveOperationException | LinkageError failure) {
            throw new IllegalStateException(owner + "." + name + " failed", failure);
        }
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 100)
    public static void all_kaiju_follow_native_continuous_high_power_growth_tiers(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (String id : ALL_KAIJU_IDS) {
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("godzilla", id));
            h.assertTrue(type != null, "godzilla:" + id + " must be registered");
            LivingEntity living = (LivingEntity) type.create(level);
            h.assertTrue(living.getAttribute(CombatAttributes.ABILITY_POWER) != null,
                    "academy:ability_power must be attached to godzilla:" + id);
            double power = CombatAttributes.skillPower(living).doubleValue();
            double hp = living.getAttributeValue(Attributes.MAX_HEALTH);
            h.assertTrue(power > 10_000.0 && hp > 200_000.0,
                    "godzilla:" + id + " must scale dynamically on ACA curve, got hp=" + hp + " power=" + power);
        }

        // Tier 4 Apex Alphas (q=4.0, damageUnit=56,234)
        LivingEntity godzilla = (LivingEntity) BuiltInRegistries.ENTITY_TYPE
                .get(ResourceLocation.fromNamespaceAndPath("godzilla", "godzilla")).create(level);
        h.assertTrue(godzilla.getAttributeValue(Attributes.MAX_HEALTH) == 2_249_360.0,
                "godzilla HP must be 2,249,360 (800*56234/20), got " + godzilla.getAttributeValue(Attributes.MAX_HEALTH));
        h.assertTrue(CombatAttributes.skillPower(godzilla).doubleValue() == 56_234.0,
                "godzilla ability_power must equal Tier-4 damageUnit 56,234, got " + CombatAttributes.skillPower(godzilla));

        LivingEntity ghidorah = (LivingEntity) BuiltInRegistries.ENTITY_TYPE
                .get(ResourceLocation.fromNamespaceAndPath("godzilla", "king_ghidorah")).create(level);
        h.assertTrue(ghidorah.getAttributeValue(Attributes.MAX_HEALTH) == 2_811_700.0,
                "king_ghidorah HP must be 2,811,700 (1000*56234/20), got " + ghidorah.getAttributeValue(Attributes.MAX_HEALTH));
        h.assertTrue(CombatAttributes.skillPower(ghidorah).doubleValue() == 56_234.0,
                "king_ghidorah ability_power must be 56,234");

        // Dynamic tier differentiation: q=4.0 > q=3.85 (kong) > q=3.65 (mothra)
        LivingEntity kong = (LivingEntity) BuiltInRegistries.ENTITY_TYPE
                .get(ResourceLocation.fromNamespaceAndPath("godzilla", "kong")).create(level);
        LivingEntity mothra = (LivingEntity) BuiltInRegistries.ENTITY_TYPE
                .get(ResourceLocation.fromNamespaceAndPath("godzilla", "mothra")).create(level);
        double gzPower = CombatAttributes.skillPower(godzilla).doubleValue();
        double kongPower = CombatAttributes.skillPower(kong).doubleValue();
        double mothraPower = CombatAttributes.skillPower(mothra).doubleValue();
        h.assertTrue(gzPower > kongPower && kongPower > mothraPower,
                "ability_power must differentiate dynamically by tier: gz=" + gzPower + " kong=" + kongPower + " mothra=" + mothraPower);
        h.assertTrue(kong.getAttributeValue(Attributes.MAX_HEALTH) > mothra.getAttributeValue(Attributes.MAX_HEALTH),
                "HP must differentiate dynamically by tier: kong=" + kong.getAttributeValue(Attributes.MAX_HEALTH)
                        + " mothra=" + mothra.getAttributeValue(Attributes.MAX_HEALTH));
        h.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 100)
    public static void kaiju_zero_cap_esper_guard_and_iframe_break_work(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Object present = callStatic("dev.lenovo.godzilla.academy.KaijuAcademyBridge", "present", new Class<?>[0]);
        h.assertTrue(Boolean.TRUE.equals(present), "KaijuAcademyBridge must detect ACA");
        h.assertTrue(EsperDamageGuard.blockKillCommand(), "EsperDamageGuard default policy blocks /kill");

        // 1) Invulnerability-frame breaking on back-to-back skill hits
        LivingEntity zombie = (LivingEntity) EntityType.ZOMBIE.create(level);
        zombie.moveTo(h.absolutePos(new BlockPos(6, 2, 6)).getBottomCenter());
        level.addFreshEntity(zombie);
        zombie.invulnerableTime = 20;
        float z0 = zombie.getHealth();
        callStatic("dev.lenovo.godzilla.academy.KaijuAcademyBridge", "hurtSkill",
                new Class<?>[] {LivingEntity.class, DamageSource.class, float.class},
                zombie, level.damageSources().magic(), 4.0F);
        float z1 = zombie.getHealth();
        h.assertTrue(z1 < z0, "First hurtSkill must break invulnerableTime=20, z0=" + z0 + " z1=" + z1);
        callStatic("dev.lenovo.godzilla.academy.KaijuAcademyBridge", "hurtSkill",
                new Class<?>[] {LivingEntity.class, DamageSource.class, float.class},
                zombie, level.damageSources().magic(), 4.0F);
        float z2 = zombie.getHealth();
        h.assertTrue(z2 < z1, "Second back-to-back hurtSkill must break i-frame again, z1=" + z1 + " z2=" + z2);
        zombie.discard();

        // 2) Native EsperDamageGuard anti-erasure immunity on a full-HP ticked Godzilla
        LivingEntity guarded = (LivingEntity) BuiltInRegistries.ENTITY_TYPE
                .get(ResourceLocation.fromNamespaceAndPath("godzilla", "godzilla")).create(level);
        guarded.moveTo(h.absolutePos(new BlockPos(12, 2, 12)).getBottomCenter());
        level.addFreshEntity(guarded);
        guarded.tickCount = 1;
        guarded.hurt(level.damageSources().genericKill(), Float.MAX_VALUE);
        guarded.kill();
        guarded.setHealth(1.0F);
        guarded.setHealth(0.0F);
        guarded.die(level.damageSources().genericKill());
        h.assertTrue(guarded.isAlive() && guarded.getHealth() == 2_249_360.0F,
                "Godzilla must stay alive at full 2,249,360 HP against genericKill/kill()/setHealth/die(), got alive="
                        + guarded.isAlive() + " hp=" + guarded.getHealth());
        guarded.discard();

        // 3) ZERO damage cap: 1,000,000 magic damage removes 1,000,000; follow-up 1,300,000 kills cleanly
        LivingEntity godzilla = (LivingEntity) BuiltInRegistries.ENTITY_TYPE
                .get(ResourceLocation.fromNamespaceAndPath("godzilla", "godzilla")).create(level);
        godzilla.moveTo(h.absolutePos(new BlockPos(20, 2, 20)).getBottomCenter());
        level.addFreshEntity(godzilla);
        godzilla.tickCount = 1;
        float before = godzilla.getHealth();
        godzilla.hurt(level.damageSources().magic(), 1_000_000.0F);
        float taken = before - godzilla.getHealth();
        h.assertTrue(Math.abs(taken - 1_000_000.0F) < 1.0F,
                "Zero damage cap: 1,000,000 magic hit must deal 1,000,000 damage, actual taken=" + taken);
        godzilla.invulnerableTime = 0;
        godzilla.hurt(level.damageSources().magic(), 1_300_000.0F);
        h.assertTrue(!godzilla.isAlive() || godzilla.getHealth() <= 0.0F,
                "Second 1,300,000 real hit must defeat Godzilla cleanly, hp=" + godzilla.getHealth());
        h.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 100)
    public static void strict_contracts_and_compat_accept_embedded_godzilla(GameTestHelper h) {
        var reviewedMods = Map.ofEntries(
                Map.entry("minecraft", "1.21.1"),
                Map.entry("neoforge", "21.1.252"),
                Map.entry("academy", "0.1.0-m41-highpower.0.81.5-city-a3.87-rc4"),
                Map.entry("geckolib", "4.7"),
                Map.entry("acamech", "0.4.5"),
                Map.entry("aca_fauna", "0.1.18"),
                Map.entry("acabiohum", "0.9.1"),
                Map.entry("aca_omnitrix", "0.8.4"),
                Map.entry("aca_infinity", "0.5.6"),
                Map.entry("aca_domain67", "1.2.2"),
                Map.entry("titanecology", "0.1.0"),
                Map.entry("aca_ultraman", "1.7.0"),
                Map.entry("godzilla", "6.0.0"));
        var reviewedPacks = Set.of("vanilla", "mod_data", "mod/neoforge", "mod/academy", "bundle", "trade_rebalance",
                "mod/geckolib", "mod/acamech", "mod/aca_fauna", "mod/acabiohum", "mod/aca_omnitrix", "mod/aca_infinity",
                "mod/aca_domain67", "mod/titanecology", "mod/aca_ultraman", "mod/godzilla");
        h.assertTrue(VanillaCombatContract.runtimeReason(reviewedMods, reviewedPacks).isEmpty(),
                "VanillaCombatContract must accept godzilla 6.0.0");
        h.assertTrue(VanillaMiningContract.runtimeReason(reviewedMods, reviewedPacks).isEmpty(),
                "VanillaMiningContract must accept godzilla 6.0.0");
        h.assertTrue(!CompatMode.foreignMods().contains("godzilla"),
                "CompatMode.foreignMods() must not flag embedded godzilla 6.0.0");
        h.succeed();
    }
}
