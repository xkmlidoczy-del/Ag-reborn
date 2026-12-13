package cn.academy.port.arsenal.block;

import cn.academy.port.arsenal.ArsenalTier;
import cn.academy.port.arsenal.ArsenalTrack;

public enum FacilityKind {
    HOLOGRAPHIC_DISPLAY("holographic_display", ArsenalTrack.SCIENCE, ArsenalTier.MK_0, true, false, 0, 0, 0),
    ARCANE_PEDESTAL("arcane_pedestal", ArsenalTrack.MAGIC, ArsenalTier.MK_0, true, false, 0, 0, 0),
    RUNE_SCRIBE_DESK("rune_scribe_desk", ArsenalTrack.MAGIC, ArsenalTier.MK_I, false, false, 0, 0, 40),
    AIM_ASSEMBLY_MATRIX("aim_assembly_matrix", ArsenalTrack.SCIENCE, ArsenalTier.MK_II, false, true, 1_000_000.0, 8_000.0, 100),
    ALCHEMY_ASTROLABE("alchemy_astrolabe", ArsenalTrack.MAGIC, ArsenalTier.MK_II, false, false, 0, 0, 100),
    PHASE_REPLICATOR("phase_replicator", ArsenalTrack.SCIENCE, ArsenalTier.MK_III, false, true, 60_000_000.0, 1_000_000.0, 600),
    ASTRAL_RITUAL_ALTAR("astral_ritual_altar", ArsenalTrack.MAGIC, ArsenalTier.MK_III, false, false, 0, 0, 600),
    PHASE999_GACHA("phase999_gacha", ArsenalTrack.PHASE999, ArsenalTier.MK_II, false, false, 0, 0, 50),
    SINGULARITY_COMPRESSOR("singularity_compressor", ArsenalTrack.SCIENCE, ArsenalTier.MK_IV, false, true, 25_000_000.0, 500_000.0, 200),
    TREE_DIAGRAM_FORGE("tree_diagram_forge", ArsenalTrack.SCIENCE, ArsenalTier.MK_IV, false, true, 100_000_000.0, 2_000_000.0, 2400),
    ARCANA_CRUCIBLE("arcana_crucible", ArsenalTrack.MAGIC, ArsenalTier.MK_IV, false, false, 0, 0, 200),
    SEPHIROTH_FORGE("sephiroth_forge", ArsenalTrack.MAGIC, ArsenalTier.MK_IV, false, false, 0, 0, 2400);

    public final String id;
    public final ArsenalTrack track;
    public final ArsenalTier tier;
    public final boolean isDisplay;
    public final boolean usesIfEnergy;
    public final double maxIfEnergy;
    public final double bandwidth;
    public final int defaultCraftTicks;

    FacilityKind(String id, ArsenalTrack track, ArsenalTier tier, boolean isDisplay,
                 boolean usesIfEnergy, double maxIfEnergy, double bandwidth, int defaultCraftTicks) {
        this.id = id;
        this.track = track;
        this.tier = tier;
        this.isDisplay = isDisplay;
        this.usesIfEnergy = usesIfEnergy;
        this.maxIfEnergy = maxIfEnergy;
        this.bandwidth = bandwidth;
        this.defaultCraftTicks = defaultCraftTicks;
    }

    public static FacilityKind byId(String id) {
        for (FacilityKind k : values()) {
            if (k.id.equals(id)) return k;
        }
        return HOLOGRAPHIC_DISPLAY;
    }
}
