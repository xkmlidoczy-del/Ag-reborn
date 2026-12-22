package cn.academy.port.gametest;

import cn.academy.port.highpower.CombatAttributes;
import cn.academy.port.highpower.CompatMode;
import cn.academy.port.highpower.VanillaCombatContract;
import cn.academy.port.highpower.VanillaMiningContract;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.Set;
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

/** ACA 本体嵌入 godzilla 6.0.0（kaiju-box）并对标 Ultra 梯队数值后的运行时集成验证。 */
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
    public static void all_kaiju_registered_with_ultra_tier_attributes_and_ability_power(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (String id : ALL_KAIJU_IDS) {
            EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.fromNamespaceAndPath("godzilla", id));
            h.assertTrue(type != null, "godzilla:" + id + " must be registered");
            Entity entity = type.create(level);
            h.assertTrue(entity instanceof LivingEntity, "godzilla:" + id + " must be LivingEntity");
            LivingEntity living = (LivingEntity) entity;
            h.assertTrue(living.getAttribute(CombatAttributes.ABILITY_POWER) != null,
                    "academy:ability_power must be attached to godzilla:" + id);
            double power = CombatAttributes.skillPower(living).doubleValue();
            double atk = living.getAttributeValue(Attributes.ATTACK_DAMAGE);
            h.assertTrue(power == atk && power >= 36.0,
                    "godzilla:" + id + " ability_power should match Ultra-tier attack, got power=" + power + " atk=" + atk);
        }

        LivingEntity godzilla = (LivingEntity) BuiltInRegistries.ENTITY_TYPE
                .get(ResourceLocation.fromNamespaceAndPath("godzilla", "godzilla")).create(level);
        h.assertTrue(godzilla.getAttributeValue(Attributes.MAX_HEALTH) == 2000.0,
                "godzilla HP must be 2000, got " + godzilla.getAttributeValue(Attributes.MAX_HEALTH));
        h.assertTrue(godzilla.getAttributeValue(Attributes.ARMOR) == 28.0,
                "godzilla Armor must be 28, got " + godzilla.getAttributeValue(Attributes.ARMOR));
        h.assertTrue(godzilla.getAttributeValue(Attributes.ARMOR_TOUGHNESS) == 20.0,
                "godzilla Toughness must be 20, got " + godzilla.getAttributeValue(Attributes.ARMOR_TOUGHNESS));
        h.assertTrue(CombatAttributes.skillPower(godzilla).doubleValue() == 56.0,
                "godzilla ability_power must be 56");

        LivingEntity ghidorah = (LivingEntity) BuiltInRegistries.ENTITY_TYPE
                .get(ResourceLocation.fromNamespaceAndPath("godzilla", "king_ghidorah")).create(level);
        h.assertTrue(ghidorah.getAttributeValue(Attributes.MAX_HEALTH) == 2400.0,
                "king_ghidorah HP must be 2400, got " + ghidorah.getAttributeValue(Attributes.MAX_HEALTH));
        h.assertTrue(ghidorah.getAttributeValue(Attributes.ARMOR) == 28.0,
                "king_ghidorah Armor must be 28, got " + ghidorah.getAttributeValue(Attributes.ARMOR));
        h.assertTrue(CombatAttributes.skillPower(ghidorah).doubleValue() == 66.0,
                "king_ghidorah ability_power must be 66");
        h.succeed();
    }

    @GameTest(template = TEMPLATE, batch = BATCH, timeoutTicks = 100)
    public static void kaiju_bridge_damage_cap_and_absolute_kill_work(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Object present = callStatic("dev.lenovo.godzilla.academy.KaijuAcademyBridge", "present", new Class<?>[0]);
        h.assertTrue(Boolean.TRUE.equals(present), "KaijuAcademyBridge must detect ACA");

        LivingEntity zombie = (LivingEntity) EntityType.ZOMBIE.create(level);
        zombie.moveTo(h.absolutePos(new net.minecraft.core.BlockPos(6, 2, 6)).getBottomCenter());
        level.addFreshEntity(zombie);
        float zombieBefore = zombie.getHealth();
        callStatic("dev.lenovo.godzilla.academy.KaijuAcademyBridge", "hurtSkill",
                new Class<?>[] {LivingEntity.class, DamageSource.class, float.class},
                zombie, level.damageSources().magic(), 6.0F);
        h.assertTrue(zombie.getHealth() < zombieBefore, "KaijuAcademyBridge.hurtSkill must damage target via ACA");
        zombie.discard();

        LivingEntity godzilla = (LivingEntity) BuiltInRegistries.ENTITY_TYPE
                .get(ResourceLocation.fromNamespaceAndPath("godzilla", "godzilla")).create(level);
        godzilla.moveTo(h.absolutePos(new net.minecraft.core.BlockPos(16, 2, 16)).getBottomCenter());
        level.addFreshEntity(godzilla);
        float before = godzilla.getHealth();
        godzilla.hurt(level.damageSources().magic(), 5000.0F);
        float taken = before - godzilla.getHealth();
        h.assertTrue(taken > 0.0F && taken <= 160.01F,
                "Godzilla 8% single-hit cap must limit 5000 dmg to <= 160, actual taken=" + taken);
        boolean killed = godzilla.hurt(level.damageSources().genericKill(), Float.MAX_VALUE);
        h.assertTrue(killed && !godzilla.isAlive(), "generic_kill must bypass cap and kill godzilla");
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
