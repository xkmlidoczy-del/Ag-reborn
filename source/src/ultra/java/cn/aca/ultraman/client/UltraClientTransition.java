package cn.aca.ultraman.client;

/**
 * 客户端过渡辅助状态（无缝同位切换已彻底告别白屏遮挡，保留轻量接口以维持二进制兼容）。
 */
public final class UltraClientTransition {
    private static int bridgeTicks = 0;

    private UltraClientTransition() {}

    public static void triggerBridge(int ticks) {
        bridgeTicks = Math.max(bridgeTicks, ticks);
    }

    public static void tickClient() {
        if (bridgeTicks > 0) bridgeTicks--;
    }

    public static float bridgeAlpha() {
        return bridgeTicks <= 0 ? 0f : (bridgeTicks / 16.0f);
    }
}
