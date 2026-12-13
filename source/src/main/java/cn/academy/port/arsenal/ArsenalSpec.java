package cn.academy.port.arsenal;

import net.minecraft.world.item.ArmorItem;

public record ArsenalSpec(
        String id,
        ArsenalTrack track,
        ArsenalTier tier,
        Kind kind,
        ArmorItem.Type armorType,
        double baseDamage,
        double bonusHealth,
        double bonusShield,
        int cooldownTicks,
        boolean translucentModel
) {
    public enum Kind {
        FACILITY,
        MATERIAL,
        ITEM,
        ARMOR
    }

    public static ArsenalSpec facility(String id, ArsenalTrack track, int tier) {
        return new ArsenalSpec(id, track, ArsenalTier.of(tier), Kind.FACILITY, null, 0, 0, 0, 0,
                id.equals("phase_replicator") || id.equals("aim_assembly_matrix") || id.equals("phase999_gacha"));
    }

    public static ArsenalSpec material(String id, ArsenalTrack track, int tier) {
        return new ArsenalSpec(id, track, ArsenalTier.of(tier), Kind.MATERIAL, null, 0, 0, 0, 0,
                id.startsWith("aim_singularity_") || id.startsWith("arcana_crystal_") || id.equals("phase999_shard"));
    }

    public static ArsenalSpec item(String id, ArsenalTrack track, int tier, double baseDamage, int cdTicks, boolean translucent) {
        return new ArsenalSpec(id, track, ArsenalTier.of(tier), Kind.ITEM, null, baseDamage, 0, 0, cdTicks, translucent);
    }

    public static ArsenalSpec armor(String id, ArsenalTrack track, int tier, ArmorItem.Type slot,
                                    double baseDamage, double bonusHp, double bonusShield, int cdTicks, boolean translucent) {
        return new ArsenalSpec(id, track, ArsenalTier.of(tier), Kind.ARMOR, slot, baseDamage, bonusHp, bonusShield, cdTicks, translucent);
    }
}
