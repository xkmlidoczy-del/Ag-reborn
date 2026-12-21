package cn.aca.ultraman.core.roster;

/**
 * 变身器机构与玩家手势的统一分类，用于 UI、动作库与后续触发件系统。
 */
public enum UltraDeviceFamily {
    LIFT("举升型"),
    FACE_CHEST("面部/胸前展开型"),
    WEAR("佩戴型"),
    CARD("刷卡/插卡型"),
    SLIDE("滑轨/勋章型"),
    BADGE_KEY("徽章/钥匙型"),
    RITUAL_BLADE("刀/杖仪式型"),
    WILL("无固定器/意志型");

    private final String zhLabel;

    UltraDeviceFamily(String zhLabel) {
        this.zhLabel = zhLabel;
    }

    public String zhLabel() {
        return zhLabel;
    }
}
