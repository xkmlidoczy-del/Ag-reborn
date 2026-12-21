package cn.aca.ultraman.core.roster;

import cn.aca.ultraman.attachment.UltraAttachments.UltraPlayerState;
import cn.aca.ultraman.core.UltraHeroRegistry;
import cn.aca.ultraman.core.UltraHeroSpec;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;

/**
 * V20 合体节点规则：支持附近已变身伙伴共鸣，也支持双角色已解锁后的单人羁绊入口。
 * 合体前仍须至少解锁一个父形态，避免跳过角色成长直接进入终极节点。
 */
public final class UltraFusionRules {
    public static final double RESONANCE_RADIUS = 24.0;

    private UltraFusionRules() {}

    public static boolean canEnter(ServerPlayer player, UltraPlayerState state, UltraFormNode node) {
        if (node == null || node.type() != UltraFormNodeType.FUSION) return true;
        if (player != null && player.isCreative()) return true;
        return evaluate(state, node, player != null && hasNearbyPartner(player, node), false);
    }

    /**
     * 纯规则入口，供服务端判定与无渲染 GameTest 使用。
     */
    public static boolean evaluate(
            UltraPlayerState state,
            UltraFormNode node,
            boolean nearbyPartner,
            boolean bypassUnlock
    ) {
        if (node == null || node.type() != UltraFormNodeType.FUSION) return true;
        if (bypassUnlock) return true;
        if (state == null || !hasParentAccess(state, node)) return false;
        if (nearbyPartner) return true;
        return node.soloBondAllowed() && hasUnlockedResonancePartner(state, node);
    }

    public static boolean hasParentAccess(UltraPlayerState state, UltraFormNode node) {
        UltraHeroSpec hero = UltraHeroRegistry.get(node.heroId());
        if (hero == null) return false;
        for (String parentId : node.parentIds()) {
            UltraHeroSpec.UltraFormSpec parentForm = hero.getForm(parentId);
            if (parentForm.id().equals(parentId) && state.isFormUnlocked(node.heroId(), parentForm)) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasUnlockedResonancePartner(UltraPlayerState state, UltraFormNode node) {
        for (String partnerKey : node.resonancePartnerKeys()) {
            ParsedPartner partner = splitKey(partnerKey);
            if (partner == null || !state.isUnlocked(partner.heroId())) continue;
            UltraHeroSpec partnerHero = UltraHeroRegistry.get(partner.heroId());
            if (partnerHero == null) continue;
            UltraHeroSpec.UltraFormSpec partnerForm = partnerHero.getForm(partner.formId());
            if (partnerForm.id().equals(partner.formId())
                    && state.isFormUnlocked(partner.heroId(), partnerForm)) {
                return true;
            }
        }
        return false;
    }

    public static boolean hasNearbyPartner(ServerPlayer player, UltraFormNode node) {
        if (player == null || player.level() == null || node.resonancePartnerKeys().isEmpty()) return false;
        double radiusSqr = RESONANCE_RADIUS * RESONANCE_RADIUS;
        for (ServerPlayer other : player.level().getEntitiesOfClass(
                ServerPlayer.class, player.getBoundingBox().inflate(RESONANCE_RADIUS), candidate -> candidate != player)) {
            if (other.distanceToSqr(player) > radiusSqr) continue;
            UltraPlayerState otherState = other.getData(cn.aca.ultraman.attachment.UltraAttachments.PLAYER_STATE);
            if (!otherState.isTransformed()) continue;
            for (String key : node.resonancePartnerKeys()) {
                ParsedPartner partner = splitKey(key);
                if (partner != null
                        && partner.heroId().equals(otherState.heroId())
                        && partner.formId().equals(otherState.formId())) {
                    return true;
                }
            }
        }
        return false;
    }

    public static String describeResonance(UltraFormNode node) {
        if (node == null || node.resonancePartnerKeys().isEmpty()) return "";
        StringBuilder out = new StringBuilder();
        for (String key : node.resonancePartnerKeys()) {
            ParsedPartner partner = splitKey(key);
            String label = key;
            if (partner != null) {
                UltraHeroSpec hero = UltraHeroRegistry.get(partner.heroId());
                if (hero != null) {
                    UltraHeroSpec.UltraFormSpec form = hero.getForm(partner.formId());
                    label = hero.zhName() + "·" + form.zhName();
                }
            }
            if (!out.isEmpty()) out.append(" / ");
            out.append(label);
        }
        return out.toString();
    }

    public static String failureMessage(UltraFormNode node) {
        if (node == null) return "合体节点不存在";
        String partners = describeResonance(node);
        if (partners.isEmpty()) return "缺少合体共鸣条件";
        return "需要附近已变身的 " + partners + "，或先解锁该伙伴并完成任一前置进阶形态";
    }

    private static ParsedPartner splitKey(String key) {
        if (key == null) return null;
        int split = key.indexOf(':');
        if (split <= 0 || split >= key.length() - 1) return null;
        return new ParsedPartner(key.substring(0, split), key.substring(split + 1));
    }

    private record ParsedPartner(String heroId, String formId) {}
}
