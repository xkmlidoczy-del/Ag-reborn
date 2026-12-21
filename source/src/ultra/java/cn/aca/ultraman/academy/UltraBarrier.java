package cn.aca.ultraman.academy;

import cn.aca.ultraman.attachment.UltraAttachments;
import cn.aca.ultraman.network.UltraNetwork;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;

/**
 * 奥特曼数值屏障池（X 天神式可吸收护盾）：屏障触发时按形态建立数值池，经 ACA NativeShieldEvent 吸收剩余伤害；
 * 独立运行（无 ACA）时不参与吸收，保留原有百分比减伤。耗尽即破盾（shieldTicks 归零）。
 */
public final class UltraBarrier {
    private static final String ROOT = "aca_ultraman_barrier", CURRENT = "current", MAXIMUM = "maximum";
    private static final Set<String> APEX_FORMS = Set.of("tiga:glitter", "zero:ultimate", "nexus:noa", "cosmos:legend", "max:galaxy");

    private UltraBarrier() {}

    public static boolean isApexForm(String heroId, String formId) {
        return heroId != null && formId != null && APEX_FORMS.contains(heroId + ":" + formId);
    }

    /** Barrier pool by form: normal forms maxHealthBonus*1.5+60 (e.g. 210 at +100 HP), apex forms x2.5. */
    public static float poolFor(String heroId, String formId, float maxHealthBonus) {
        float pool = Math.max(120.0f, maxHealthBonus * 1.5f + 60.0f);
        return isApexForm(heroId, formId) ? pool * 2.5f : pool;
    }

    public static void raise(ServerPlayer player, float amount) {
        if (!(amount > 0.0f)) return;
        CompoundTag tag = new CompoundTag();
        tag.putFloat(CURRENT, amount);
        tag.putFloat(MAXIMUM, amount);
        player.getPersistentData().put(ROOT, tag);
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        if (state != null) state.setBarrier(amount, amount);
        UltraNetwork.syncToTrackingAndSelf(player);
    }

    public static float current(ServerPlayer player) {
        CompoundTag tag = player.getPersistentData().getCompound(ROOT);
        return tag.contains(CURRENT) ? Math.max(0.0f, tag.getFloat(CURRENT)) : 0.0f;
    }

    public static float maximum(ServerPlayer player) {
        CompoundTag tag = player.getPersistentData().getCompound(ROOT);
        return tag.contains(MAXIMUM) ? Math.max(0.0f, tag.getFloat(MAXIMUM)) : 0.0f;
    }

    public static void clear(ServerPlayer player) {
        player.getPersistentData().remove(ROOT);
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        if (state != null) state.clearBarrier();
        UltraNetwork.syncToTrackingAndSelf(player);
    }

    /** ACA NativeShieldEvent 回调：从数值池支付伤害；池空则破盾并结束屏障。返回实际吸收值。 */
    public static double absorb(ServerPlayer player, double remaining) {
        if (!(remaining > 0.0) || Double.isNaN(remaining)) return 0.0;
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        if (state == null || !state.isTransformed() || state.shieldTicks() <= 0) return 0.0;
        float pool = current(player);
        if (pool <= 0.0f) return 0.0;
        double paid = Math.min(pool, remaining);
        float left = (float) Math.max(0.0, pool - paid);
        CompoundTag tag = player.getPersistentData().getCompound(ROOT);
        tag.putFloat(CURRENT, left);
        player.getPersistentData().put(ROOT, tag);
        if (left <= 0.0f) {
            state.setShieldTicks(0);
            clear(player);
        } else {
            state.setBarrier(left, maximum(player));
            UltraNetwork.syncToTrackingAndSelf(player);
        }
        return paid;
    }
}
