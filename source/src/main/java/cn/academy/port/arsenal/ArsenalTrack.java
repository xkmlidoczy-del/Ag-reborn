package cn.academy.port.arsenal;

public enum ArsenalTrack {
    SCIENCE("science", "学园都市·超限武装"),
    MAGIC("magic", "魔导侧·灵装原典"),
    PHASE999("phase999", "魔神999·异相位奇物");

    public final String id;
    public final String label;

    ArsenalTrack(String id, String label) {
        this.id = id;
        this.label = label;
    }
}
