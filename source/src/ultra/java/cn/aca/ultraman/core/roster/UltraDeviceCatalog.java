package cn.aca.ultraman.core.roster;

import cn.aca.ultraman.core.UltraHeroRegistry;
import cn.aca.ultraman.core.UltraHeroSpec;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 现有 19 件主变身器的机构分类与触发件绑定。后续新增角色只需补登记一行，缺失或不一致会在启动时暴露。
 */
public final class UltraDeviceCatalog {
    private static final Map<String, UltraTransformationDeviceSpec> DEVICES = build();

    static {
        List<String> errors = validateAgainstRegistry(UltraHeroRegistry.all());
        if (!errors.isEmpty()) {
            throw new IllegalStateException("Device catalog mismatch:\n - " + String.join("\n - ", errors));
        }
    }

    private UltraDeviceCatalog() {}

    public static UltraTransformationDeviceSpec get(String deviceId) {
        return deviceId == null ? null : DEVICES.get(deviceId);
    }

    public static UltraTransformationDeviceSpec forHero(String heroId) {
        for (UltraTransformationDeviceSpec spec : DEVICES.values()) {
            if (spec.heroId().equals(heroId)) return spec;
        }
        return null;
    }

    public static Collection<UltraTransformationDeviceSpec> all() {
        return DEVICES.values();
    }

    public static List<String> validateAgainstRegistry(Collection<UltraHeroSpec> heroes) {
        List<String> errors = new ArrayList<>();
        for (UltraHeroSpec hero : heroes) {
            UltraTransformationDeviceSpec device = DEVICES.get(hero.transformerId());
            if (device == null) {
                errors.add("Missing device catalog entry: " + hero.transformerId());
                continue;
            }
            if (!device.heroId().equals(hero.id())) {
                errors.add("Device " + device.id() + " is bound to " + device.heroId() + ", expected " + hero.id());
            }
            if (!device.zhName().equals(hero.transformerZhName())) {
                errors.add("Device name mismatch for " + device.id() + ": catalog=" + device.zhName()
                        + ", registry=" + hero.transformerZhName());
            }
            Set<String> formIds = hero.forms().stream().map(UltraHeroSpec.UltraFormSpec::id).collect(java.util.stream.Collectors.toSet());
            Set<String> triggerIds = new java.util.HashSet<>();
            for (UltraDeviceTriggerSpec trigger : device.triggers()) {
                if (!triggerIds.add(trigger.id())) {
                    errors.add("Duplicate trigger " + trigger.id() + " on device " + device.id());
                }
                if (trigger.targetFormIds().isEmpty()) {
                    errors.add("Trigger " + trigger.id() + " on device " + device.id() + " has no target form");
                }
                for (String formId : trigger.targetFormIds()) {
                    if (!formIds.contains(formId)) {
                        errors.add("Trigger " + trigger.id() + " on device " + device.id()
                                + " targets unknown form " + hero.id() + ":" + formId);
                    }
                }
            }
            for (String alias : device.compatibilityAliases()) {
                if (alias.equals(hero.transformerId())) {
                    errors.add("Device " + device.id() + " lists itself as a compatibility alias");
                }
            }
        }
        return List.copyOf(errors);
    }

    private static Map<String, UltraTransformationDeviceSpec> build() {
        Map<String, UltraTransformationDeviceSpec> out = new LinkedHashMap<>();
        for (UltraHeroSpec hero : UltraHeroRegistry.all()) {
            String id = hero.transformerId();
            out.put(id, new UltraTransformationDeviceSpec(
                    id,
                    hero.transformerZhName(),
                    hero.id(),
                    familyFor(id),
                    true,
                    gestureFor(id),
                    triggersFor(id),
                    aliasesFor(id)
            ));
        }
        return Collections.unmodifiableMap(out);
    }

    private static UltraDeviceFamily familyFor(String id) {
        return switch (id) {
            case "beta_capsule", "sparklence", "reflasher", "cosmo_pluck", "evoltruster", "max_spark" -> UltraDeviceFamily.LIFT;
            case "ultra_eye", "ultra_zero_eye", "orb_ring", "agulater", "just_lancer" -> UltraDeviceFamily.FACE_CHEST;
            case "mebius_brace", "titus_badge", "esplender", "knight_brace" -> UltraDeviceFamily.WEAR;
            case "ultra_badge", "beam_flasher" -> UltraDeviceFamily.BADGE_KEY;
            case "z_riser" -> UltraDeviceFamily.SLIDE;
            case "giga_battlenizer" -> UltraDeviceFamily.RITUAL_BLADE;
            default -> UltraDeviceFamily.WILL;
        };
    }

    private static String gestureFor(String id) {
        return switch (id) {
            case "beta_capsule", "sparklence" -> "单手上举并展开核心";
            case "ultra_eye", "ultra_zero_eye" -> "持至面部，展开镜翼";
            case "orb_ring" -> "胸前举环并转动中枢";
            case "reflasher" -> "甩腕按下侧扳机，紫晶上盖 180° 翻开后高举迎光";
            case "agulater" -> "右臂下探展开双刃，再举臂旋转放出苍蓝光流";
            case "cosmo_pluck" -> "双手聚光于胸前，随后高举并展开顶端月冠";
            case "just_lancer" -> "掌心展开翼刃，按于心口生成光之涡旋";
            case "evoltruster" -> "握住银翼手柄展开双翼，扣下扳机高举迎光";
            case "max_spark" -> "佩戴麦克斯火花并高举，红银双翼展开锁定银河晶核";
            case "knight_brace" -> "扣合骑士手镯，旋开蓝银剑翼并贴于心口";
            case "mebius_brace", "titus_badge", "esplender" -> "佩戴/贴合胸前并激活晶核";
            case "ultra_badge", "beam_flasher" -> "举高徽章并展开星翼";
            case "z_riser" -> "装入勋章并拉动滑轨";
            case "giga_battlenizer" -> "紧握战戟并释放黑暗雷光";
            default -> "以光之意志完成起手";
        };
    }

    private static List<UltraDeviceTriggerSpec> triggersFor(String id) {
        return switch (id) {
            case "titus_badge" -> List.of(
                    new UltraDeviceTriggerSpec("titas_key", "泰塔斯钥匙扣", List.of("base"))
            );
            case "orb_ring" -> List.of(
                    new UltraDeviceTriggerSpec("orb_ultra_cards", "奥特融合卡片",
                            List.of("spacium_zeperion", "burnmite", "hurricane_slash")),
                    new UltraDeviceTriggerSpec("orb_origin_calibur", "欧布圣剑", List.of("origin"))
            );
            case "z_riser" -> List.of(
                    new UltraDeviceTriggerSpec("alpha_edge_medals", "阿尔法装甲勋章组", List.of("alpha_edge")),
                    new UltraDeviceTriggerSpec("beta_smash_medals", "贝塔冲击勋章组", List.of("beta_smash")),
                    new UltraDeviceTriggerSpec("gamma_future_medals", "伽马未来勋章组", List.of("gamma_future")),
                    new UltraDeviceTriggerSpec("delta_rise_claw_medals", "德尔塔天爪勋章组", List.of("delta_rise_claw"))
            );
            default -> List.of();
        };
    }

    private static List<String> aliasesFor(String id) {
        return switch (id) {
            case "titus_badge" -> List.of("taiga_spark");
            case "reflasher" -> List.of("lieflasher");
            default -> List.of();
        };
    }
}
