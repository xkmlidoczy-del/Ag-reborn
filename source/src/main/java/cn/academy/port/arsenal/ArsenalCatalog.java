package cn.academy.port.arsenal;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.item.ArmorItem;

/**
 * Authoritative runtime catalog of all 12 facilities, 17 intermediate materials, and 118 items (40 Science + 18 Magic + 60 Phase-999).
 */
public final class ArsenalCatalog {
    private static final Map<String, ArsenalSpec> ALL = new LinkedHashMap<>();

    private static void add(ArsenalSpec spec) {
        if (ALL.put(spec.id(), spec) != null) {
            throw new IllegalStateException("Duplicate Arsenal ID: " + spec.id());
        }
    }

    static {
        // ==================== 12 FACILITIES ====================
        add(ArsenalSpec.facility("holographic_display", ArsenalTrack.SCIENCE, 0));
        add(ArsenalSpec.facility("arcane_pedestal", ArsenalTrack.MAGIC, 0));
        add(ArsenalSpec.facility("rune_scribe_desk", ArsenalTrack.MAGIC, 1));
        add(ArsenalSpec.facility("aim_assembly_matrix", ArsenalTrack.SCIENCE, 2));
        add(ArsenalSpec.facility("alchemy_astrolabe", ArsenalTrack.MAGIC, 2));
        add(ArsenalSpec.facility("phase_replicator", ArsenalTrack.SCIENCE, 3));
        add(ArsenalSpec.facility("astral_ritual_altar", ArsenalTrack.MAGIC, 3));
        add(ArsenalSpec.facility("phase999_gacha", ArsenalTrack.PHASE999, 2));
        add(ArsenalSpec.facility("singularity_compressor", ArsenalTrack.SCIENCE, 4));
        add(ArsenalSpec.facility("tree_diagram_forge", ArsenalTrack.SCIENCE, 4));
        add(ArsenalSpec.facility("arcana_crucible", ArsenalTrack.MAGIC, 4));
        add(ArsenalSpec.facility("sephiroth_forge", ArsenalTrack.MAGIC, 4));

        // ==================== 17 INTERMEDIATE MATERIALS ====================
        add(ArsenalSpec.material("reinforced_alloy", ArsenalTrack.SCIENCE, 1));
        add(ArsenalSpec.material("aim_crystal", ArsenalTrack.SCIENCE, 1));
        add(ArsenalSpec.material("tactical_chip", ArsenalTrack.SCIENCE, 1));
        add(ArsenalSpec.material("blueprint_chip", ArsenalTrack.SCIENCE, 3));
        add(ArsenalSpec.material("grimoire_page", ArsenalTrack.MAGIC, 2));
        add(ArsenalSpec.material("phase999_shard", ArsenalTrack.PHASE999, 2));
        add(ArsenalSpec.material("aim_singularity_em", ArsenalTrack.SCIENCE, 4));
        add(ArsenalSpec.material("aim_singularity_vector", ArsenalTrack.SCIENCE, 4));
        add(ArsenalSpec.material("aim_singularity_dm", ArsenalTrack.SCIENCE, 4));
        add(ArsenalSpec.material("aim_singularity_thermo", ArsenalTrack.SCIENCE, 4));
        add(ArsenalSpec.material("aim_singularity_imag", ArsenalTrack.SCIENCE, 4));
        add(ArsenalSpec.material("aim_singularity_tree", ArsenalTrack.SCIENCE, 4));
        add(ArsenalSpec.material("arcana_crystal_fire", ArsenalTrack.MAGIC, 4));
        add(ArsenalSpec.material("arcana_crystal_water", ArsenalTrack.MAGIC, 4));
        add(ArsenalSpec.material("arcana_crystal_wind", ArsenalTrack.MAGIC, 4));
        add(ArsenalSpec.material("arcana_crystal_earth", ArsenalTrack.MAGIC, 4));
        add(ArsenalSpec.material("arcana_crystal_aether", ArsenalTrack.MAGIC, 4));

        // ==================== TRACK A: 40 SCIENCE ITEMS ====================
        // A1 Mining & Engineering (6)
        add(ArsenalSpec.item("sonic_pick", ArsenalTrack.SCIENCE, 0, 24.0, 30, false));
        add(ArsenalSpec.item("engineer_welder", ArsenalTrack.SCIENCE, 0, 22.0, 12, false));
        add(ArsenalSpec.item("plasma_drill", ArsenalTrack.SCIENCE, 1, 95.0, 10, false));
        add(ArsenalSpec.item("laser_multitool", ArsenalTrack.SCIENCE, 2, 480.0, 10, true));
        add(ArsenalSpec.item("terrain_leveler", ArsenalTrack.SCIENCE, 3, 900.0, 20, true));
        add(ArsenalSpec.item("phase_deconstructor", ArsenalTrack.SCIENCE, 4, 2400.0, 10, true));
        // A2 Agri, Eco & Salvage (5)
        add(ArsenalSpec.item("hf_saw", ArsenalTrack.SCIENCE, 0, 32.0, 20, true));
        add(ArsenalSpec.item("mag_picker", ArsenalTrack.SCIENCE, 0, 12.0, 10, false));
        add(ArsenalSpec.item("agr_beam", ArsenalTrack.SCIENCE, 1, 60.0, 12, true));
        add(ArsenalSpec.item("bio_capsule", ArsenalTrack.SCIENCE, 2, 40.0, 15, true));
        add(ArsenalSpec.item("cleaner_drone", ArsenalTrack.SCIENCE, 3, 650.0, 60, false));
        // A3 Survey, Build & Space (5)
        add(ArsenalSpec.item("geo_scanner", ArsenalTrack.SCIENCE, 0, 10.0, 45, true));
        add(ArsenalSpec.item("holo_builder", ArsenalTrack.SCIENCE, 1, 45.0, 12, true));
        add(ArsenalSpec.item("under_line", ArsenalTrack.SCIENCE, 2, 30.0, 20, true));
        add(ArsenalSpec.item("coord_beacon", ArsenalTrack.SCIENCE, 2, 50.0, 60, true));
        add(ArsenalSpec.item("spatial_case", ArsenalTrack.SCIENCE, 3, 60.0, 5, false));
        // A4 Mobility & Recon (5)
        add(ArsenalSpec.item("mag_grapple", ArsenalTrack.SCIENCE, 0, 28.0, 18, false));
        add(ArsenalSpec.armor("tac_goggles", ArsenalTrack.SCIENCE, 0, ArmorItem.Type.HELMET, 15.0, 60.0, 180.0, 10, true));
        add(ArsenalSpec.item("grav_board", ArsenalTrack.SCIENCE, 1, 75.0, 15, false));
        add(ArsenalSpec.armor("optic_cloak", ArsenalTrack.SCIENCE, 2, ArmorItem.Type.CHESTPLATE, 180.0, 2_800.0, 8_500.0, 20, true));
        add(ArsenalSpec.armor("vector_pack", ArsenalTrack.SCIENCE, 3, ArmorItem.Type.CHESTPLATE, 900.0, 12_000.0, 34_000.0, 16, false));
        // A5 Medical, Defense & Anti-Esper (6)
        add(ArsenalSpec.item("nano_medgun", ArsenalTrack.SCIENCE, 0, 14.0, 35, true));
        add(ArsenalSpec.item("riot_shield", ArsenalTrack.SCIENCE, 0, 36.0, 20, true));
        add(ArsenalSpec.item("shield_pylon", ArsenalTrack.SCIENCE, 1, 80.0, 100, true));
        add(ArsenalSpec.item("body_crystal", ArsenalTrack.SCIENCE, 1, 40.0, 200, true));
        add(ArsenalSpec.item("aim_jammer", ArsenalTrack.SCIENCE, 2, 220.0, 160, false));
        add(ArsenalSpec.item("phase_anchor", ArsenalTrack.SCIENCE, 3, 450.0, 200, true));
        // A6 Ranged Science Weapons (5)
        add(ArsenalSpec.item("wire_netgun", ArsenalTrack.SCIENCE, 0, 34.0, 35, false));
        add(ArsenalSpec.item("coil_pistol", ArsenalTrack.SCIENCE, 0, 52.0, 10, false));
        add(ArsenalSpec.item("nitrogen_bomb", ArsenalTrack.SCIENCE, 1, 185.0, 45, true));
        add(ArsenalSpec.item("five_over_rail", ArsenalTrack.SCIENCE, 2, 1_780.0, 32, false));
        add(ArsenalSpec.item("singularity_cannon", ArsenalTrack.SCIENCE, 4, 8_900.0, 45, true));
        // A7 Melee & Counter Weapons (4)
        add(ArsenalSpec.item("arc_baton", ArsenalTrack.SCIENCE, 0, 62.0, 12, false));
        add(ArsenalSpec.item("kihara_gauntlet", ArsenalTrack.SCIENCE, 1, 245.0, 16, false));
        add(ArsenalSpec.item("hf_katana", ArsenalTrack.SCIENCE, 2, 1_650.0, 14, false));
        add(ArsenalSpec.item("phase_cleaver", ArsenalTrack.SCIENCE, 4, 9_100.0, 22, true));
        // A8 Exosuits & Funnels (4)
        add(ArsenalSpec.item("funnel_bits", ArsenalTrack.SCIENCE, 1, 195.0, 25, true));
        add(ArsenalSpec.armor("powered_suit", ArsenalTrack.SCIENCE, 2, ArmorItem.Type.CHESTPLATE, 1_100.0, 9_500.0, 21_500.0, 20, false));
        add(ArsenalSpec.armor("dm_wings_rig", ArsenalTrack.SCIENCE, 3, ArmorItem.Type.CHESTPLATE, 3_800.0, 28_000.0, 58_000.0, 25, true));
        add(ArsenalSpec.armor("aaa_exosuit", ArsenalTrack.SCIENCE, 4, ArmorItem.Type.CHESTPLATE, 8_800.0, 52_000.0, 95_000.0, 20, false));

        // ==================== TRACK B: 18 MAGIC ITEMS ====================
        add(ArsenalSpec.item("rune_stylus", ArsenalTrack.MAGIC, 0, 25.0, 18, false));
        add(ArsenalSpec.item("leyline_compass", ArsenalTrack.MAGIC, 0, 12.0, 30, false));
        add(ArsenalSpec.item("midas_pick", ArsenalTrack.MAGIC, 0, 30.0, 15, false));
        add(ArsenalSpec.item("holy_chalice", ArsenalTrack.MAGIC, 0, 20.0, 40, true));
        add(ArsenalSpec.item("flame_rune_card", ArsenalTrack.MAGIC, 0, 56.0, 12, false));
        add(ArsenalSpec.armor("puritan_coat", ArsenalTrack.MAGIC, 0, ArmorItem.Type.CHESTPLATE, 24.0, 150.0, 380.0, 15, false));
        add(ArsenalSpec.item("gale_sickle", ArsenalTrack.MAGIC, 1, 175.0, 20, false));
        add(ArsenalSpec.item("opila_seal", ArsenalTrack.MAGIC, 1, 60.0, 140, true));
        add(ArsenalSpec.item("lotus_wand", ArsenalTrack.MAGIC, 1, 210.0, 14, false));
        add(ArsenalSpec.item("shichiten_blade", ArsenalTrack.MAGIC, 1, 250.0, 16, false));
        add(ArsenalSpec.item("blasting_rod", ArsenalTrack.MAGIC, 2, 1_820.0, 24, false));
        add(ArsenalSpec.item("ground_shrink_talisman", ArsenalTrack.MAGIC, 2, 540.0, 35, false));
        add(ArsenalSpec.item("rune_ward_cards", ArsenalTrack.MAGIC, 2, 620.0, 60, false));
        add(ArsenalSpec.item("alchemy_architect", ArsenalTrack.MAGIC, 3, 1_100.0, 18, false));
        add(ArsenalSpec.item("cathedral_choir", ArsenalTrack.MAGIC, 3, 950.0, 180, true));
        add(ArsenalSpec.item("ascalon_sword", ArsenalTrack.MAGIC, 3, 5_100.0, 24, false));
        add(ArsenalSpec.item("original_grimoire", ArsenalTrack.MAGIC, 4, 9_200.0, 35, true));
        add(ArsenalSpec.armor("saint_regalia", ArsenalTrack.MAGIC, 4, ArmorItem.Type.CHESTPLATE, 8_600.0, 54_000.0, 94_000.0, 18, true));

        // ==================== TRACK C: 60 PHASE-999 CURIOS ====================
        // C1 Tier 0 (9)
        add(ArsenalSpec.item("frying_pan", ArsenalTrack.PHASE999, 0, 58.0, 12, false));
        add(ArsenalSpec.item("plastic_chair", ArsenalTrack.PHASE999, 0, 25.0, 20, false));
        add(ArsenalSpec.item("rubber_chicken", ArsenalTrack.PHASE999, 0, 22.0, 35, false));
        add(ArsenalSpec.item("red_brick", ArsenalTrack.PHASE999, 0, 64.0, 16, false));
        add(ArsenalSpec.item("glow_basketball", ArsenalTrack.PHASE999, 0, 54.0, 14, false));
        add(ArsenalSpec.item("eng_wrench", ArsenalTrack.PHASE999, 0, 48.0, 14, false));
        add(ArsenalSpec.item("red_crowbar", ArsenalTrack.PHASE999, 0, 68.0, 12, false));
        add(ArsenalSpec.item("herb_spray", ArsenalTrack.PHASE999, 0, 15.0, 45, true));
        add(ArsenalSpec.armor("stealth_box", ArsenalTrack.PHASE999, 0, ArmorItem.Type.CHESTPLATE, 18.0, 110.0, 260.0, 15, false));
        // C2 Tier I (16)
        add(ArsenalSpec.item("ident_disc", ArsenalTrack.PHASE999, 1, 215.0, 22, false));
        add(ArsenalSpec.item("odm_gear", ArsenalTrack.PHASE999, 1, 235.0, 14, false));
        add(ArsenalSpec.item("alchemy_watch", ArsenalTrack.PHASE999, 1, 185.0, 20, false));
        add(ArsenalSpec.armor("bamboo_copter", ArsenalTrack.PHASE999, 1, ArmorItem.Type.HELMET, 40.0, 450.0, 1_400.0, 10, false));
        add(ArsenalSpec.item("dragon_radar", ArsenalTrack.PHASE999, 1, 25.0, 25, true));
        add(ArsenalSpec.item("shinobi_arm", ArsenalTrack.PHASE999, 1, 225.0, 18, false));
        add(ArsenalSpec.item("megaphone", ArsenalTrack.PHASE999, 1, 165.0, 30, false));
        add(ArsenalSpec.item("slacker_pillow", ArsenalTrack.PHASE999, 1, 60.0, 80, false));
        add(ArsenalSpec.item("funny_shield", ArsenalTrack.PHASE999, 1, 140.0, 25, false));
        add(ArsenalSpec.armor("slippers", ArsenalTrack.PHASE999, 1, ArmorItem.Type.BOOTS, 195.0, 350.0, 950.0, 14, false));
        add(ArsenalSpec.item("beat_speaker", ArsenalTrack.PHASE999, 1, 90.0, 100, false));
        add(ArsenalSpec.item("bat_grapple", ArsenalTrack.PHASE999, 1, 175.0, 18, false));
        add(ArsenalSpec.item("rocket_jumper", ArsenalTrack.PHASE999, 1, 150.0, 16, false));
        add(ArsenalSpec.armor("invis_cloak", ArsenalTrack.PHASE999, 1, ArmorItem.Type.CHESTPLATE, 80.0, 900.0, 2_400.0, 15, true));
        add(ArsenalSpec.item("capture_ball", ArsenalTrack.PHASE999, 1, 45.0, 18, false));
        add(ArsenalSpec.armor("sonic_shoes", ArsenalTrack.PHASE999, 1, ArmorItem.Type.BOOTS, 160.0, 650.0, 1_800.0, 12, false));
        // C3 Tier II (22)
        add(ArsenalSpec.item("lightsaber", ArsenalTrack.PHASE999, 2, 1_680.0, 12, true));
        add(ArsenalSpec.item("portal_gun", ArsenalTrack.PHASE999, 2, 120.0, 10, true));
        add(ArsenalSpec.item("gravity_gun", ArsenalTrack.PHASE999, 2, 1_350.0, 12, true));
        add(ArsenalSpec.item("zanpakuto", ArsenalTrack.PHASE999, 2, 1_720.0, 18, false));
        add(ArsenalSpec.item("elder_wand", ArsenalTrack.PHASE999, 2, 1_580.0, 18, false));
        add(ArsenalSpec.item("one_ring", ArsenalTrack.PHASE999, 2, 150.0, 25, false));
        add(ArsenalSpec.item("chaos_blades", ArsenalTrack.PHASE999, 2, 1_760.0, 16, false));
        add(ArsenalSpec.item("master_sword", ArsenalTrack.PHASE999, 2, 1_800.0, 16, false));
        add(ArsenalSpec.item("anywhere_door", ArsenalTrack.PHASE999, 2, 95.0, 40, true));
        add(ArsenalSpec.item("small_light", ArsenalTrack.PHASE999, 2, 420.0, 25, true));
        add(ArsenalSpec.item("neuralyzer", ArsenalTrack.PHASE999, 2, 110.0, 80, false));
        add(ArsenalSpec.item("vibranium_shield", ArsenalTrack.PHASE999, 2, 1_540.0, 22, false));
        add(ArsenalSpec.item("sage_mirror", ArsenalTrack.PHASE999, 2, 1_250.0, 20, true));
        add(ArsenalSpec.item("summon_flute", ArsenalTrack.PHASE999, 2, 950.0, 120, false));
        add(ArsenalSpec.item("gatling_buddha", ArsenalTrack.PHASE999, 2, 1_640.0, 6, false));
        add(ArsenalSpec.item("rebellion_sword", ArsenalTrack.PHASE999, 2, 1_790.0, 18, false));
        add(ArsenalSpec.item("psi_blades", ArsenalTrack.PHASE999, 2, 1_740.0, 20, true));
        add(ArsenalSpec.item("pulse_rifle", ArsenalTrack.PHASE999, 2, 1_480.0, 8, false));
        add(ArsenalSpec.item("ice_wand", ArsenalTrack.PHASE999, 2, 1_320.0, 18, true));
        add(ArsenalSpec.item("shadow_scroll", ArsenalTrack.PHASE999, 2, 1_100.0, 140, false));
        add(ArsenalSpec.item("mirage_mirror", ArsenalTrack.PHASE999, 2, 680.0, 100, true));
        add(ArsenalSpec.item("web_shooter", ArsenalTrack.PHASE999, 2, 820.0, 14, false));
        // C4 Tier III-IV (13)
        add(ArsenalSpec.item("gate_of_babylon", ArsenalTrack.PHASE999, 3, 5_350.0, 28, true));
        add(ArsenalSpec.item("time_stop_watch", ArsenalTrack.PHASE999, 3, 1_200.0, 800, false));
        add(ArsenalSpec.armor("cloak_of_levitation", ArsenalTrack.PHASE999, 3, ArmorItem.Type.CHESTPLATE, 1_800.0, 24_000.0, 52_000.0, 20, false));
        add(ArsenalSpec.armor("hi_nu_shield_wing", ArsenalTrack.PHASE999, 3, ArmorItem.Type.CHESTPLATE, 4_200.0, 28_000.0, 56_000.0, 22, true));
        add(ArsenalSpec.item("senzu_pouch", ArsenalTrack.PHASE999, 3, 100.0, 2400, false));
        add(ArsenalSpec.item("mjolnir", ArsenalTrack.PHASE999, 3, 5_150.0, 24, false));
        add(ArsenalSpec.armor("kamen_belt", ArsenalTrack.PHASE999, 3, ArmorItem.Type.LEGGINGS, 4_850.0, 20_000.0, 44_000.0, 20, false));
        add(ArsenalSpec.item("dark_moon_gs", ArsenalTrack.PHASE999, 3, 5_250.0, 20, true));
        add(ArsenalSpec.item("sand_of_time", ArsenalTrack.PHASE999, 3, 850.0, 1800, true));
        add(ArsenalSpec.item("hiraishin_kunai", ArsenalTrack.PHASE999, 3, 4_600.0, 16, false));
        add(ArsenalSpec.item("excalibur", ArsenalTrack.PHASE999, 3, 5_480.0, 45, true));
        add(ArsenalSpec.item("dimension_pocket", ArsenalTrack.PHASE999, 3, 120.0, 5, false));
        add(ArsenalSpec.item("cube_999", ArsenalTrack.PHASE999, 4, 8_950.0, 2400, true));
    }

    public static Map<String, ArsenalSpec> all() {
        return Collections.unmodifiableMap(ALL);
    }

    public static ArsenalSpec get(String id) {
        return ALL.get(id);
    }

    public static List<ArsenalSpec> byKind(ArsenalSpec.Kind kind) {
        return ALL.values().stream().filter(s -> s.kind() == kind).toList();
    }

    public static List<ArsenalSpec> byTrack(ArsenalTrack track) {
        return ALL.values().stream().filter(s -> s.track() == track).toList();
    }

    private ArsenalCatalog() {}
}
