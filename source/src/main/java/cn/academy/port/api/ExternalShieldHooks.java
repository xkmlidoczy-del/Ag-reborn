package cn.academy.port.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BiFunction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/**
 * 外部模组数值护盾扩展点：在 ACA 原生伤害结算的护盾阶段（NativeShieldEvent）吸收剩余伤害。
 * 绝对伤害（bypasses_invulnerability）不经过该通道。
 */
@EventBusSubscriber(modid = "academy")
public final class ExternalShieldHooks {
    private static final List<BiFunction<ServerPlayer, Double, Double>> SHIELDS = new CopyOnWriteArrayList<>();

    private ExternalShieldHooks() {}

    /** @param shield (player, remainingDamage) -&gt; amount actually absorbed (0..remaining); the provider debits its own pool. */
    public static void register(BiFunction<ServerPlayer, Double, Double> shield) {
        if (shield != null) SHIELDS.add(shield);
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void absorb(NativeShieldEvent event) {
        if (event.player().level().isClientSide() || event.source().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        for (BiFunction<ServerPlayer, Double, Double> shield : SHIELDS) {
            double remaining = event.remaining().doubleValue();
            if (remaining <= 0.0) break;
            double paid;
            try {
                Double result = shield.apply(event.player(), remaining);
                paid = result == null ? 0.0 : result;
            } catch (RuntimeException ignored) {
                continue;
            }
            if (!(paid > 0.0) || Double.isNaN(paid)) continue;
            event.absorb(BigDecimal.valueOf(Math.min(paid, remaining)));
        }
    }
}
