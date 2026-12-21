package cn.aca.ultraman.core.roster;

/**
 * 形态图谱的六类节点。类型决定切换语义、UI 标识与后续限时/合体规则。
 */
public enum UltraFormNodeType {
    BASE("基础", 0xFF63DFFF),
    MODE("切换", 0xFF66E08A),
    ARMOR("装甲", 0xFFF0C75E),
    BOOST("强化", 0xFFFF9A4D),
    FUSION("合体", 0xFFFF78C8),
    DARK("暗黑", 0xFFFF5364);

    private final String zhLabel;
    private final int color;

    UltraFormNodeType(String zhLabel, int color) {
        this.zhLabel = zhLabel;
        this.color = color;
    }

    public String zhLabel() {
        return zhLabel;
    }

    public int color() {
        return color;
    }
}
