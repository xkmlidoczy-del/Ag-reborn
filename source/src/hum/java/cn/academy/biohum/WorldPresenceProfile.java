package cn.academy.biohum;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Character- and phase-specific passive World Presence registry covering all 46 high-tier phases (T4-T7).
 * Maps each (actor, phaseId) pair to a visual sky-dome archetype, color palette, influence radii, and
 * server-authoritative reversible law flags.
 */
public final class WorldPresenceProfile {
    public enum SkyTheme {
        OTHINUS_SPLIT_AURORA,
        PRIEST_DHARMA_WHEEL,
        NEPHTHYS_STYX_RIBBONS,
        NIANG_CONSTELLATION_COMPASS,
        AIWASS_PLATINUM_SLIT,
        CORONZON_QLIPHOTH_TREE,
        ADIKALIKA_RINGS,
        ALICE_WONDERLAND_DOORS,
        CRC_SEVEN_HALOS,
        KINGSFORD_THEOSOPHY_STARS,
        FIAMMA_BETHLEHEM_STAR,
        ALEISTER_KABBALAH_GRID,
        WHITE_WINGS_CYCLONE,
        TOUMA_DRAGON_STORM,
        OLLERUS_NORSE_THRONE,
        OTHINUS_FADING_SHARDS,
        ANNA_ROSE_MIST,
        KAZAKIRI_AIM_PRISM,
        ARADIA_MOON_HALO,
        BOLOGNA_VIOLET_MIST,
        MARY_ALCHEMY_CIRCUIT,
        TRISMEGISTUS_EMERALD_CLOCK,
        MUT_SHADOW_GOLD,
        T4_SAINT_SONIC,
        T4_BLACK_WINGS,
        T4_DARK_MATTER,
        T4_DRAGON_ARM,
        T4_GRIMOIRE_SANCTUARY,
        T4_DOPPEL_LIGHTNING,
        T4_ALCHEMIST_GOLD,
        T4_GODS_RIGHT_SEAT,
        T4_CURTANA_SEVER,
        T4_ALMIGHTY_THUNDER,
        T4_DWARF_FORGE,
        T4_HOST_SWARM
    }

    public static final int LAW_SUPPRESS_HOSTILE_SPAWN = 1 << 0;
    public static final int LAW_STRONG_GRAVITY = 1 << 1;
    public static final int LAW_FREEZE_UNDEAD = 1 << 2;
    public static final int LAW_WINDUP_SLOW = 1 << 3;
    public static final int LAW_FIFTY_FIFTY_DRIFT = 1 << 4;
    public static final int LAW_AIM_DISRUPT = 1 << 5;
    public static final int LAW_PROJECTILE_SLOW = 1 << 6;
    public static final int LAW_CALM_AGGRESSION = 1 << 7;
    public static final int LAW_ANIMAL_PLAYFUL_HOP = 1 << 8;
    public static final int LAW_ASH_INTIMIDATE = 1 << 9;
    public static final int LAW_DEBRIS_LEVITATE = 1 << 10;
    public static final int LAW_LOCAL_PRESSURE = 1 << 11;

    public record Entry(
            String key,
            String actor,
            String phaseId,
            int tierRank,
            SkyTheme theme,
            int primaryRgb,
            int accentRgb,
            float visualRadius,
            float lawRadius,
            int lawFlags,
            String arrivalTitle
    ) {}

    private static final Map<String, Entry> REGISTRY = new LinkedHashMap<>();

    static {
        // T7 (4 phases)
        put("othinus", "nt09_magic_god", 7, SkyTheme.OTHINUS_SPLIT_AURORA,
                0x6355c7, 0xd94b3b, 384f, 160f,
                LAW_SUPPRESS_HOSTILE_SPAWN | LAW_FIFTY_FIFTY_DRIFT | LAW_LOCAL_PRESSURE,
                "主神之枪·可能性之海展开");
        put("high_priest", "nt13_magic_god", 7, SkyTheme.PRIEST_DHARMA_WHEEL,
                0xd49b27, 0x8c281c, 384f, 160f,
                LAW_SUPPRESS_HOSTILE_SPAWN | LAW_STRONG_GRAVITY | LAW_LOCAL_PRESSURE,
                "佛陀大日轮·重力沉降场展开");
        put("nephthys", "nt13_magic_god", 7, SkyTheme.NEPHTHYS_STYX_RIBBONS,
                0x4fd4e8, 0xc7e9ff, 384f, 160f,
                LAW_SUPPRESS_HOSTILE_SPAWN | LAW_FREEZE_UNDEAD | LAW_LOCAL_PRESSURE,
                "冥河倒悬·王陵砂幕笼罩天穹");
        put("niang_niang", "nt13_magic_god", 7, SkyTheme.NIANG_CONSTELLATION_COMPASS,
                0xe6b84c, 0x5be3b2, 384f, 160f,
                LAW_SUPPRESS_HOSTILE_SPAWN | LAW_WINDUP_SLOW | LAW_LOCAL_PRESSURE,
                "二十八宿星盘·太上道境现世");

        // T6 (6 phases)
        put("aiwass", "ot19_manifestation", 6, SkyTheme.AIWASS_PLATINUM_SLIT,
                0xe6edf5, 0x7ab8ff, 256f, 96f,
                LAW_SUPPRESS_HOSTILE_SPAWN | LAW_AIM_DISRUPT | LAW_LOCAL_PRESSURE,
                "龙之显现·荷鲁斯世代折射裂缝");
        put("laura_coronzon", "nt22_manifest", 6, SkyTheme.CORONZON_QLIPHOTH_TREE,
                0xc42538, 0x2a1026, 256f, 96f,
                LAW_SUPPRESS_HOSTILE_SPAWN | LAW_ASH_INTIMIDATE | LAW_LOCAL_PRESSURE,
                "大恶魔现身·倒生逆树掩蔽天光");
        put("laura_coronzon", "gt13_adikalika", 6, SkyTheme.ADIKALIKA_RINGS,
                0xd69629, 0x3b1847, 256f, 96f,
                LAW_SUPPRESS_HOSTILE_SPAWN | LAW_ASH_INTIMIDATE | LAW_LOCAL_PRESSURE,
                "原初时母·三重日蚀环降临");
        put("alice", "gt05_anotherbible", 6, SkyTheme.ALICE_WONDERLAND_DOORS,
                0xe88bc2, 0x80d4ff, 256f, 96f,
                LAW_SUPPRESS_HOSTILE_SPAWN | LAW_ANIMAL_PLAYFUL_HOP | LAW_LOCAL_PRESSURE,
                "不可思议国度·门扉幻景重塑苍穹");
        put("crc", "gt09_rosenkreutz", 6, SkyTheme.CRC_SEVEN_HALOS,
                0xfff0b3, 0x73b9ff, 256f, 96f,
                LAW_SUPPRESS_HOSTILE_SPAWN | LAW_PROJECTILE_SLOW | LAW_LOCAL_PRESSURE,
                "七重星穹柩壁·蔷薇十字辉光开启");
        put("anna_kingsford", "gt08_reanimated", 6, SkyTheme.KINGSFORD_THEOSOPHY_STARS,
                0xdcebff, 0x87b3e6, 256f, 96f,
                LAW_SUPPRESS_HOSTILE_SPAWN | LAW_CALM_AGGRESSION,
                "神智明月降临·静谧星幕息止躁动");

        // T5 (14 phases)
        put("fiamma", "ot22_holy_right", 5, SkyTheme.FIAMMA_BETHLEHEM_STAR,
                0xffcf40, 0xfff7cc, 160f, 64f,
                LAW_DEBRIS_LEVITATE | LAW_LOCAL_PRESSURE,
                "伯利恒之星浮现高空");
        put("aleister", "ot22_original_body", 5, SkyTheme.ALEISTER_KABBALAH_GRID,
                0x33d985, 0x8cf5be, 144f, 56f,
                LAW_LOCAL_PRESSURE,
                "无窗大楼·生命之树投影显现");
        put("aleister", "nt18_outside", 5, SkyTheme.ALEISTER_KABBALAH_GRID,
                0x4ae39e, 0xd1fff0, 144f, 56f,
                LAW_LOCAL_PRESSURE,
                "亚雷斯塔的魔道术式矩阵铺开");
        put("accelerator", "ot22_white_wings", 5, SkyTheme.WHITE_WINGS_CYCLONE,
                0xf2f7ff, 0xa8d4ff, 144f, 56f,
                LAW_DEBRIS_LEVITATE | LAW_LOCAL_PRESSURE,
                "纯白之翼展开·高空矢量气旋形成");
        put("touma", "daihasei_dragon", 5, SkyTheme.TOUMA_DRAGON_STORM,
                0x29a6cc, 0x8ce8ff, 144f, 56f,
                LAW_DEBRIS_LEVITATE | LAW_LOCAL_PRESSURE,
                "幻想杀手失控·八首龙王气涡苏醒");
        put("ollerus", "ot_ss2_throne", 5, SkyTheme.OLLERUS_NORSE_THRONE,
                0x739eff, 0xc7dcff, 144f, 56f,
                LAW_LOCAL_PRESSURE,
                "北欧至高王座·虚空卢恩回响");
        put("othinus", "nt10_fading", 5, SkyTheme.OTHINUS_FADING_SHARDS,
                0x9c8de0, 0x4b4273, 128f, 48f,
                LAW_LOCAL_PRESSURE,
                "褪色魔神·残缺相位碎片游离");
        put("anna", "gt02", 5, SkyTheme.ANNA_ROSE_MIST,
                0xd63c68, 0xff9ec2, 128f, 48f,
                LAW_LOCAL_PRESSURE,
                "蔷薇毒雾星环缭绕");
        put("kazakiri", "ot22_fuse", 5, SkyTheme.KAZAKIRI_AIM_PRISM,
                0xa8e0ff, 0xffffff, 136f, 52f,
                LAW_AIM_DISRUPT | LAW_LOCAL_PRESSURE,
                "人工天界AIM扩散棱镜共鸣");
        put("aradia", "gt07_witch", 5, SkyTheme.ARADIA_MOON_HALO,
                0xe35d73, 0xffd1d9, 136f, 52f,
                LAW_LOCAL_PRESSURE,
                "满月三女神·绯银月环悬空");
        put("bologna", "gt06_shibuya", 5, SkyTheme.BOLOGNA_VIOLET_MIST,
                0x8a4fe0, 0xd4b5ff, 128f, 48f,
                LAW_LOCAL_PRESSURE,
                "魅魔夜雾·紫罗兰幻影场");
        put("good_old_mary", "gt06_alchemist", 5, SkyTheme.MARY_ALCHEMY_CIRCUIT,
                0xd4a846, 0x99d9cc, 128f, 48f,
                LAW_LOCAL_PRESSURE,
                "水银炼金天象仪阵图展开");
        put("ht_trismegistus", "gt07_steward", 5, SkyTheme.TRISMEGISTUS_EMERALD_CLOCK,
                0x4ec986, 0xffc857, 136f, 52f,
                LAW_LOCAL_PRESSURE,
                "翠玉录三重钟表盘环旋转");
        put("mut_thebes", "gt08_shadow", 5, SkyTheme.MUT_SHADOW_GOLD,
                0x5c3680, 0xe8b948, 136f, 52f,
                LAW_LOCAL_PRESSURE,
                "底比斯幽影日冕交蚀");

        // T4 (22 phases)
        put("kanzaki", "ot16", 4, SkyTheme.T4_SAINT_SONIC, 0x9cd1ff, 0xffffff, 48f, 24f, LAW_LOCAL_PRESSURE, null);
        put("acqua", "ot16_saint", 4, SkyTheme.T4_SAINT_SONIC, 0x5ba3e0, 0xd9f0ff, 48f, 24f, LAW_LOCAL_PRESSURE, null);
        put("acqua", "ot18_ascalon", 4, SkyTheme.T4_SAINT_SONIC, 0x7cb8f0, 0xffe49e, 48f, 24f, LAW_LOCAL_PRESSURE, null);
        put("silvia", "nt10_maid", 4, SkyTheme.T4_SAINT_SONIC, 0xb8c7e0, 0xffffff, 44f, 22f, LAW_LOCAL_PRESSURE, null);
        put("brunhild", "nt10_valkyrie", 4, SkyTheme.T4_SAINT_SONIC, 0x82b8ff, 0xffe082, 46f, 24f, LAW_LOCAL_PRESSURE, null);
        put("knight_leader", "ot18_duel", 4, SkyTheme.T4_SAINT_SONIC, 0xb0bed4, 0xf2f7ff, 46f, 24f, LAW_LOCAL_PRESSURE, null);
        put("accelerator", "ot03_preinjury", 4, SkyTheme.T4_BLACK_WINGS, 0x8cd9ff, 0x2a3347, 46f, 22f, LAW_LOCAL_PRESSURE, null);
        put("accelerator", "ot13_black_wings", 4, SkyTheme.T4_BLACK_WINGS, 0x201936, 0x8a5eff, 48f, 26f, LAW_LOCAL_PRESSURE, null);
        put("accelerator", "ot13_windowless", 4, SkyTheme.T4_BLACK_WINGS, 0x3b225e, 0xa87aff, 46f, 24f, LAW_LOCAL_PRESSURE, null);
        put("kakine", "nt06_material", 4, SkyTheme.T4_DARK_MATTER, 0xf5f7fa, 0x8ee6d8, 48f, 24f, LAW_LOCAL_PRESSURE, null);
        put("touma", "ot02_arm_manifest", 4, SkyTheme.T4_DRAGON_ARM, 0x2d78c4, 0x7ae5ff, 44f, 22f, LAW_LOCAL_PRESSURE, null);
        put("index", "ot01_johns_pen", 4, SkyTheme.T4_GRIMOIRE_SANCTUARY, 0xffd166, 0xa6e3ff, 44f, 22f, LAW_LOCAL_PRESSURE, null);
        put("mikoto", "railgun_t_doppelganger", 4, SkyTheme.T4_DOPPEL_LIGHTNING, 0x52c7ff, 0xffe066, 48f, 24f, LAW_LOCAL_PRESSURE, null);
        put("aureolus", "ot02_alchemist", 4, SkyTheme.T4_ALCHEMIST_GOLD, 0xe8b838, 0xfff1ad, 42f, 20f, LAW_LOCAL_PRESSURE, null);
        put("anna", "gt09_recovery", 4, SkyTheme.ANNA_ROSE_MIST, 0xc7365f, 0xffb3c9, 44f, 22f, LAW_LOCAL_PRESSURE, null);
        put("vento", "ot13_intrusion", 4, SkyTheme.T4_GODS_RIGHT_SEAT, 0x80d473, 0xfff08a, 44f, 22f, LAW_LOCAL_PRESSURE, null);
        put("terra", "ot14_avignon", 4, SkyTheme.T4_GODS_RIGHT_SEAT, 0xba8d56, 0xffe0a3, 44f, 22f, LAW_LOCAL_PRESSURE, null);
        put("fiamma", "ot21_preparation", 4, SkyTheme.T4_GODS_RIGHT_SEAT, 0xe84d3c, 0xffd166, 48f, 24f, LAW_LOCAL_PRESSURE, null);
        put("carissa", "ot18_curtana", 4, SkyTheme.T4_CURTANA_SEVER, 0x54a8ff, 0xffffff, 48f, 24f, LAW_LOCAL_PRESSURE, null);
        put("thor", "nt10_almighty", 4, SkyTheme.T4_ALMIGHTY_THUNDER, 0x61b8ff, 0xfff59e, 48f, 24f, LAW_LOCAL_PRESSURE, null);
        put("marian", "nt04_blacksmith", 4, SkyTheme.T4_DWARF_FORGE, 0xff802b, 0xffd166, 42f, 20f, LAW_LOCAL_PRESSURE, null);
        put("st_germain", "nt12_gentleman_host", 4, SkyTheme.T4_HOST_SWARM, 0x4db88a, 0xc2ffdf, 42f, 20f, LAW_LOCAL_PRESSURE, null);
    }

    private static void put(String actor, String phaseId, int tierRank, SkyTheme theme,
                            int primaryRgb, int accentRgb, float visualRadius, float lawRadius,
                            int lawFlags, String arrivalTitle) {
        String key = actor + ":" + phaseId;
        REGISTRY.put(key, new Entry(key, actor, phaseId, tierRank, theme, primaryRgb, accentRgb,
                visualRadius, lawRadius, lawFlags, arrivalTitle));
    }

    public static Entry resolve(String actor, String phaseId) {
        if (actor == null || phaseId == null) return null;
        return REGISTRY.get(actor + ":" + phaseId);
    }

    public static Entry resolve(HumNpc npc) {
        return npc == null ? null : resolve(npc.characterId, npc.phaseId());
    }

    public static Map<String, Entry> all() {
        return Collections.unmodifiableMap(REGISTRY);
    }

    private WorldPresenceProfile() {}
}
