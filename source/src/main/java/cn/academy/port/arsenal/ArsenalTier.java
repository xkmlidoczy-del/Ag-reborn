package cn.academy.port.arsenal;

public enum ArsenalTier {
    MK_0(0, 80.0, 600.0, "0阶·MK-0", 0xFF9FB4C8),
    MK_I(1, 260.0, 4_500.0, "I阶·MK-I", 0xFF56E39F),
    MK_II(2, 1_950.0, 32_000.0, "II阶·MK-II", 0xFF4AD2FF),
    MK_III(3, 5_500.0, 90_000.0, "III阶·MK-III", 0xFFC57BFF),
    MK_IV(4, 9_500.0, 150_000.0, "IV阶·MK-IV", 0xFFFFCA4B);

    public final int level;
    public final double maxD;
    public final double maxEhp;
    public final String badge;
    public final int argb;

    ArsenalTier(int level, double maxD, double maxEhp, String badge, int argb) {
        this.level = level;
        this.maxD = maxD;
        this.maxEhp = maxEhp;
        this.badge = badge;
        this.argb = argb;
    }

    public static ArsenalTier of(int level) {
        return switch (Math.max(0, Math.min(4, level))) {
            case 0 -> MK_0;
            case 1 -> MK_I;
            case 2 -> MK_II;
            case 3 -> MK_III;
            default -> MK_IV;
        };
    }
}
