package cn.aca.ultraman.core.roster;

import java.util.List;
import java.util.Objects;

/**
 * 单个角色的形态图谱节点。
 *
 * @param durationTicks 0 表示持续到主动解除；正数表示限时形态
 * @param energyCost    切换消耗的光之能量
 * @param cooldownTicks 切换后的形态冷却
 * @param partyRequired 合体节点是否必须队友共鸣；false 时允许单人以羁绊凭证解锁
 * @param resonancePartnerKeys 联机共鸣可接受的伙伴形态键（heroId:formId）
 * @param soloBondAllowed 没有联机伙伴时，是否允许已解锁伙伴角色后以羁绊入口单人合体
 */
public record UltraFormNode(
        String heroId,
        String formId,
        UltraFormNodeType type,
        List<String> parentIds,
        int durationTicks,
        int energyCost,
        int cooldownTicks,
        boolean partyRequired,
        List<String> resonancePartnerKeys,
        boolean soloBondAllowed
) {
    public UltraFormNode(
            String heroId,
            String formId,
            UltraFormNodeType type,
            List<String> parentIds,
            int durationTicks,
            int energyCost,
            int cooldownTicks,
            boolean partyRequired
    ) {
        this(heroId, formId, type, parentIds, durationTicks, energyCost, cooldownTicks,
                partyRequired, List.of(), !partyRequired);
    }

    public UltraFormNode {
        heroId = Objects.requireNonNull(heroId, "heroId").trim();
        formId = Objects.requireNonNull(formId, "formId").trim();
        type = Objects.requireNonNull(type, "type");
        parentIds = parentIds == null ? List.of() : parentIds.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
        resonancePartnerKeys = resonancePartnerKeys == null ? List.of() : resonancePartnerKeys.stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .distinct()
                .toList();
        if (heroId.isEmpty() || formId.isEmpty()) {
            throw new IllegalArgumentException("heroId and formId must not be empty");
        }
        if (durationTicks < 0 || energyCost < 0 || cooldownTicks < 0) {
            throw new IllegalArgumentException("Form timings and costs must be non-negative");
        }
        if (partyRequired && type != UltraFormNodeType.FUSION) {
            throw new IllegalArgumentException("Only FUSION nodes may require party resonance");
        }
        if (type == UltraFormNodeType.BASE && !parentIds.isEmpty()) {
            throw new IllegalArgumentException("BASE nodes must not have parents");
        }
        if (!resonancePartnerKeys.isEmpty() && type != UltraFormNodeType.FUSION) {
            throw new IllegalArgumentException("Only FUSION nodes may declare resonance partner keys");
        }
    }

    public boolean timed() {
        return durationTicks > 0;
    }

    public String key() {
        return key(heroId, formId);
    }

    public static String key(String heroId, String formId) {
        return heroId + ":" + formId;
    }
}
