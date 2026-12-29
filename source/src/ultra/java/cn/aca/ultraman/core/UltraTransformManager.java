package cn.aca.ultraman.core;

import cn.aca.ultraman.academy.UltraAcademyBridge;
import cn.aca.ultraman.academy.UltraBarrier;
import cn.aca.ultraman.attachment.UltraAttachments;
import cn.aca.ultraman.attachment.UltraAttachments.UltraPlayerState;
import cn.aca.ultraman.core.roster.UltraFormGraph;
import cn.aca.ultraman.core.roster.UltraFormNode;
import cn.aca.ultraman.core.roster.UltraFormNodeType;
import cn.aca.ultraman.core.roster.UltraFusionRules;
import cn.aca.ultraman.network.UltraNetwork;
import cn.aca.ultraman.world.SpaceTravelManager;
import cn.aca.ultraman.world.UltraDimensions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import cn.aca.ultraman.registry.ModSounds;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * 奥特曼变身、四梯队躯体觉醒属性、自适应巨大化、防卡死守护、巨人疾跑踏地气浪与超光速超级红球核心（V19.0）：
 * 1. 四梯队全属性挂载：MAX_HEALTH (116~260)、ATTACK_DAMAGE (+32~+66)、ARMOR (+20~+30)、ARMOR_TOUGHNESS (+12~+22)、
 *    ATTACK_SPEED (+0.42~+1.55)、随体型动态扩展的巨人格斗触达 (ENTITY_INTERACTION_RANGE +2.35*scale -> 13.8m~15.2m)；
 * 2. 巨人特摄疾跑踏地反馈：巨人态地面疾跑时随步频激起脚下尘土粒子与贴地气浪（零锁视角、无地形破坏）；
 * 3. 第三档跨宇宙超光速红球（行星大气 7.50 b/t = 150 m/s，深空 22.00 b/t = 440 m/s）。
 */
public final class UltraTransformManager {
    public enum FormSwitchBlock {
        NONE,
        COOLDOWN,
        ENERGY
    }

    public record FormSwitchDecision(
            boolean allowed,
            FormSwitchBlock block,
            int energyCost,
            int cooldownTicks
    ) {
        public boolean applyCosts() {
            return allowed && (energyCost > 0 || cooldownTicks > 0);
        }
    }

    private static final ResourceLocation SCALE_MOD = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_scale");
    private static final ResourceLocation HEALTH_MOD = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_health");
    private static final ResourceLocation ATTACK_MOD = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_attack");
    private static final ResourceLocation ARMOR_MOD = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_armor");
    private static final ResourceLocation TOUGHNESS_MOD = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_toughness");
    private static final ResourceLocation ATK_SPEED_MOD = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_attack_speed");
    private static final ResourceLocation SPEED_MOD = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_speed");
    private static final ResourceLocation GIANT_SPEED_MOD = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_giant_speed");
    private static final ResourceLocation GIANT_SPRINT_MOD = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_giant_sprint_boost");
    private static final ResourceLocation STEP_MOD = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_step_height");
    private static final ResourceLocation FALL_MOD = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_safe_fall");
    private static final ResourceLocation JUMP_MOD = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_jump_boost");
    private static final ResourceLocation KB_MOD = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_kb_resist");
    private static final ResourceLocation BLOCK_REACH_MOD = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_block_reach");
    private static final ResourceLocation ENTITY_REACH_MOD = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_entity_reach");
    private static final ResourceLocation ABILITY_POWER_MOD = ResourceLocation.fromNamespaceAndPath("aca_ultraman", "ultra_ability_power");

    public static final float HUMAN_SCALE = 1.0f;
    public static final float MID_GIANT_SCALE = 2.5f;

    private UltraTransformManager() {}

    public static boolean transformWithAutoGiant(ServerPlayer player, String heroId, String formId, boolean fromTransformer) {
        if (!transform(player, heroId, formId, fromTransformer)) {
            return false;
        }
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        UltraHeroSpec.UltraFormSpec form = state.activeForm();
        if (form == null) return true;

        if (player.level().dimension().equals(UltraDimensions.DEEP_SPACE)) {
            return true;
        }

        brushSoftLeavesOverhead(player, form.giantScale());
        Vec3 fullSafe = findSafeGiantPos(player, form.giantScale());
        if (fullSafe != null) {
            relocatePreservingView(player, fullSafe);
            state.setGiantMode(true);
            applyScaleAttribute(player, form.giantScale());
            spawnGiantShockwave(player, form.primaryColor());
            UltraNetwork.syncToTrackingAndSelf(player);
        } else {
            Vec3 midSafe = findSafeGiantPos(player, MID_GIANT_SCALE);
            if (midSafe != null) {
                relocatePreservingView(player, midSafe);
                state.setGiantMode(true);
                applyScaleAttribute(player, MID_GIANT_SCALE);
                player.displayClientMessage(Component.literal("§e穹顶空间受限，已自适应展开 2.5x 半巨人防卡死形态"), true);
                UltraNetwork.syncToTrackingAndSelf(player);
            } else {
                state.setGiantMode(false);
                applyScaleAttribute(player, HUMAN_SCALE);
                player.displayClientMessage(Component.literal("§b室内/窄顶环境已智能启用等身防卡死战斗态（露天按 [V] 随时巨大化）"), true);
                UltraNetwork.syncToTrackingAndSelf(player);
            }
        }
        return true;
    }

    public static boolean transform(ServerPlayer player, String heroId, String formId, boolean fromTransformer) {
        UltraHeroSpec spec = UltraHeroRegistry.get(heroId);
        if (spec == null) return false;
        String normalizedFormId = normalizeLegacyFormId(heroId, formId);
        String resolvedFormId = (normalizedFormId == null || normalizedFormId.isBlank())
                ? UltraFormGraph.baseFormId(heroId)
                : normalizedFormId;
        UltraFormNode graphNode = UltraFormGraph.node(heroId, resolvedFormId);
        if (graphNode == null) {
            player.displayClientMessage(Component.literal("§c未知形态节点：" + resolvedFormId), true);
            return false;
        }

        var state = player.getData(UltraAttachments.PLAYER_STATE);
        if (state.cooldownTicks() > 0 && !player.isCreative()) {
            int sec = (state.cooldownTicks() + 19) / 20;
            player.displayClientMessage(Component.literal("§c光之能量冷却中（" + sec + "s）"), true);
            return false;
        }

        if (fromTransformer) {
            state.unlockHero(heroId);
        } else if (!state.isUnlocked(heroId) && !player.isCreative()) {
            player.displayClientMessage(Component.literal("§e尚未解锁 " + spec.zhName() + "，请前往对应星球祭坛传承！"), true);
            return false;
        }

        UltraHeroSpec.UltraFormSpec form = spec.getForm(resolvedFormId);
        if (!form.id().equals(resolvedFormId)) {
            player.displayClientMessage(Component.literal("§c形态数据未注册：" + resolvedFormId), true);
            return false;
        }

        boolean graphLocked = graphNode.type() == UltraFormNodeType.BOOST
                || graphNode.type() == UltraFormNodeType.FUSION
                || graphNode.type() == UltraFormNodeType.DARK;
        if (graphNode.type() == UltraFormNodeType.FUSION) {
            if (!player.isCreative() && !UltraFusionRules.canEnter(player, state, graphNode)) {
                player.displayClientMessage(Component.literal("§c合体条件尚未满足：" + UltraFusionRules.failureMessage(graphNode)), true);
                return false;
            }
            state.unlockForm(heroId, form.id());
        } else if ((form.advanced() || graphLocked) && !player.isCreative() && !state.isFormUnlocked(heroId, form)) {
            if ("tiga".equals(heroId) && "glitter".equals(form.id()) && player.getHealth() <= player.getMaxHealth() * 0.25f) {
                state.unlockForm(heroId, form.id());
                player.displayClientMessage(Component.literal("§6危急时刻唤醒希望之光！闪耀迪迦已觉醒！"), false);
            } else {
                player.displayClientMessage(Component.literal("§e进阶形态尚未解锁：" + form.unlockHint()), true);
                return false;
            }
        }

        boolean wasTransformed = state.isTransformed();
        state.setHeroAndForm(spec.id(), form.id());
        if (graphNode.timed()) {
            state.setFormContract(graphNode.durationTicks(), graphNode.durationTicks());
        } else {
            state.clearFormContract();
        }
        state.resetQteCombo();
        if (!wasTransformed) {
            state.setEnergy(UltraPlayerState.MAX_ENERGY);
            state.setRiseTicks(22);
            state.setGiantMode(false);
            state.setStuckTicks(0);
        } else if (state.giantMode()) {
            Vec3 safe = findSafeGiantPos(player, form.giantScale());
            if (safe != null) {
                relocatePreservingView(player, safe);
            } else {
                state.setGiantMode(false);
            }
        }

        applyFormAttributes(player, state, form);
        if (!wasTransformed) {
            if (!UltraAcademyBridge.isLedgered(player)) player.setHealth(player.getMaxHealth());
            if (fromTransformer) {
                spawnRiseParticles(player);
            }
            player.level().playSound(null, player.blockPosition(), ModSounds.transformFor(heroId, form.id()), SoundSource.PLAYERS, 1.35f, 1.0f);
            if ("orb".equals(heroId)) {
                player.level().playSound(null, player.blockPosition(), ModSounds.VOICE_ORB_KAI.get(), SoundSource.PLAYERS, 0.9f, 1.0f);
            }
        } else {
            if (!UltraAcademyBridge.isLedgered(player)) {
                player.setHealth(Math.min(player.getMaxHealth(), Math.max(player.getHealth(), player.getMaxHealth() * 0.85f)));
            }
            player.level().playSound(null, player.blockPosition(), ModSounds.transformFor(heroId, form.id()), SoundSource.PLAYERS, 1.0f, 1.0f);
        }

        boolean hasChannel = player.connection != null;
        if (!player.isCreative()) {
            player.getAbilities().mayfly = true;
            if (hasChannel) player.onUpdateAbilities();
        }
        player.displayClientMessage(Component.literal(
                "§b" + spec.zhName() + " · " + form.zhName() + " §8[" + graphNode.type().zhLabel() + "]"), true);
        UltraNetwork.syncToTrackingAndSelf(player);
        return true;
    }

    public static boolean switchHeroOrForm(ServerPlayer player, String heroId, String formId) {
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        if (heroId == null || heroId.isEmpty()) return false;
        UltraHeroSpec hero = UltraHeroRegistry.get(heroId);
        if (hero == null) return false;
        String normalizedFormId = normalizeLegacyFormId(heroId, formId);
        String resolvedFormId = (normalizedFormId == null || normalizedFormId.isBlank())
                ? UltraFormGraph.baseFormId(heroId)
                : normalizedFormId;
        UltraFormNode targetNode = UltraFormGraph.node(heroId, resolvedFormId);
        if (targetNode == null) {
            player.displayClientMessage(Component.literal("§c该形态不在角色图谱中：" + resolvedFormId), true);
            return false;
        }
        if (state.isTransformed() && state.heroId().equals(heroId) && state.formId().equals(resolvedFormId)) {
            return true;
        }

        boolean sameHeroSwitch = state.isTransformed() && state.heroId().equals(heroId);
        FormSwitchDecision decision = evaluateFormSwitch(state, targetNode, sameHeroSwitch, player.isCreative());
        if (!decision.allowed()) {
            if (decision.block() == FormSwitchBlock.COOLDOWN) {
                int tenths = (state.formSwitchCd() + 1) / 2;
                player.displayClientMessage(Component.literal(String.format("§e形态刚切换，收束中（%.1fs）", tenths / 10.0)), true);
            } else if (decision.block() == FormSwitchBlock.ENERGY) {
                player.displayClientMessage(Component.literal(
                        "§c光之能量不足：需要 " + targetNode.energyCost() + "，当前 " + state.energy()), true);
            }
            return false;
        }

        if (!transform(player, heroId, resolvedFormId, false)) {
            return false;
        }

        if (decision.applyCosts()) {
            if (decision.energyCost() > 0) state.setEnergy(state.energy() - decision.energyCost());
            state.setFormSwitchCd(decision.cooldownTicks());
        } else {
            state.setFormSwitchCd(0);
        }
        UltraNetwork.syncToTrackingAndSelf(player);
        return true;
    }

    /**
     * 纯函数切换判定，供服务端权威逻辑与专用服务端测试共同使用。
     * 创造模式只跳过能耗与冷却，不跳过图谱节点存在性或节点解锁校验。
     */
    public static FormSwitchDecision evaluateFormSwitch(UltraPlayerState state, UltraFormNode targetNode,
                                                        boolean sameHeroSwitch, boolean bypassCosts) {
        if (!sameHeroSwitch || bypassCosts) {
            return new FormSwitchDecision(true, FormSwitchBlock.NONE, 0, 0);
        }
        if (state.formSwitchCd() > 0) {
            return new FormSwitchDecision(false, FormSwitchBlock.COOLDOWN, targetNode.energyCost(), targetNode.cooldownTicks());
        }
        if (targetNode.energyCost() > 0 && state.energy() < targetNode.energyCost()) {
            return new FormSwitchDecision(false, FormSwitchBlock.ENERGY, targetNode.energyCost(), targetNode.cooldownTicks());
        }
        return new FormSwitchDecision(true, FormSwitchBlock.NONE, targetNode.energyCost(), targetNode.cooldownTicks());
    }

    private static String normalizeLegacyFormId(String heroId, String formId) {
        // V19 test/demo callers used "belial:dark"; keep that alias while new graph IDs remain strict.
        if ("belial".equals(heroId) && "dark".equals(formId)) return "base";
        return formId;
    }

    private static void revertExpiredTimedForm(ServerPlayer player, UltraPlayerState state) {
        String heroId = state.heroId();
        String baseFormId = UltraFormGraph.baseFormId(heroId);
        if (baseFormId == null) return;
        state.setFormSwitchCd(0);
        state.clearFormContract();
        boolean reverted = transform(player, heroId, baseFormId, false);
        if (!reverted) {
            UltraHeroSpec hero = UltraHeroRegistry.get(heroId);
            if (hero == null) return;
            UltraHeroSpec.UltraFormSpec baseForm = hero.getForm(baseFormId);
            state.setHeroAndForm(heroId, baseFormId);
            state.clearFormContract();
            state.resetQteCombo();
            applyFormAttributes(player, state, baseForm);
        }
        player.displayClientMessage(Component.literal("§e限时形态已结束，已安全返回基础形态。"), true);
        UltraNetwork.syncToTrackingAndSelf(player);
    }

    public static void toggleGiantMode(ServerPlayer player) {
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        if (!state.isTransformed()) return;
        if (state.giantCd() > 0 && !player.isCreative()) return;

        UltraHeroSpec.UltraFormSpec form = state.activeForm();
        if (form == null) return;

        boolean next = !state.giantMode();
        if (next) {
            if (state.travelSphere()) {
                state.setTravelSphere(false);
            }
            brushSoftLeavesOverhead(player, form.giantScale());
            Vec3 safeFull = findSafeGiantPos(player, form.giantScale());
            if (safeFull != null) {
                relocatePreservingView(player, safeFull);
                state.setGiantMode(true);
                state.setGiantCd(UltraPlayerState.GIANT_MAX_CD);
                state.setRiseTicks(14);
                applyScaleAttribute(player, form.giantScale());
                spawnGiantShockwave(player, form.primaryColor());
            } else {
                Vec3 safeMid = findSafeGiantPos(player, MID_GIANT_SCALE);
                if (safeMid != null) {
                    relocatePreservingView(player, safeMid);
                    state.setGiantMode(true);
                    state.setGiantCd(UltraPlayerState.GIANT_MAX_CD);
                    state.setRiseTicks(10);
                    applyScaleAttribute(player, MID_GIANT_SCALE);
                    player.displayClientMessage(Component.literal("§e头顶受限，已自适应展开 2.5x 半巨人防卡死形态"), true);
                } else {
                    player.displayClientMessage(Component.literal("§e头顶或四周空间不足，防卡死保护已维持等身形态"), true);
                    return;
                }
            }
        } else {
            state.setGiantMode(false);
            state.setGiantCd(UltraPlayerState.GIANT_MAX_CD);
            state.setStuckTicks(0);
            applyScaleAttribute(player, HUMAN_SCALE);
        }

        player.level().playSound(null, player.blockPosition(),
                state.giantMode() ? ModSounds.kiaiFor(state.heroId()) : ModSounds.EMERGENCY_SHRINK.get(),
                SoundSource.PLAYERS, 1.0f, 1.0f);
        UltraNetwork.syncToTrackingAndSelf(player);
    }

    public static void toggleRedTravelSphere(ServerPlayer player) {
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        if (!state.isTransformed()) return;

        boolean next = !state.travelSphere();
        state.setTravelSphere(next);
        state.resetQteCombo();
        if (next) {
            if (state.giantMode()) {
                applyScaleAttribute(player, 1.35f);
            }
            if (state.spaceSpeedGear() < 2) {
                state.setSpaceSpeedGear(2);
            }
            player.getAbilities().mayfly = true;
            player.getAbilities().flying = true;
            if (player.connection != null) player.onUpdateAbilities();

            if (player.onGround()) {
                Vec3 look = player.getLookAngle().normalize();
                player.setDeltaMovement(look.x * 1.35, Math.max(0.85, look.y * 1.35 + 0.55), look.z * 1.35);
                player.hurtMarked = true;
            }
            if (player.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 1.0, player.getZ(),
                        32, 0.55, 0.55, 0.55, 0.14);
                sl.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0, player.getZ(),
                        18, 0.45, 0.45, 0.45, 0.08);
            }
            player.level().playSound(null, player.blockPosition(), ModSounds.RED_SPHERE_ENTER.get(), SoundSource.PLAYERS, 1.25f, 1.0f);
            var target = SpaceTravelManager.PLANETS.get(state.cosmicTargetIndex());
            player.displayClientMessage(Component.literal("§c★ 已化身跨宇宙超级红球！§7[Ctrl] 切1/2/3档推进 | [H] 切星标(当前:" + target.zhName() + ") | [Shift+H] 跨宇宙折跃"), true);
        } else {
            UltraHeroSpec.UltraFormSpec form = state.activeForm();
            if (state.giantMode() && form != null) {
                Vec3 safe = findSafeGiantPos(player, form.giantScale());
                if (safe != null) {
                    relocatePreservingView(player, safe);
                    applyScaleAttribute(player, form.giantScale());
                } else {
                    state.setGiantMode(false);
                    applyScaleAttribute(player, HUMAN_SCALE);
                }
            } else {
                applyScaleAttribute(player, HUMAN_SCALE);
            }
            if (player.level() instanceof ServerLevel sl) {
                sl.sendParticles(ParticleTypes.FLASH, player.getX(), player.getY() + 1.2, player.getZ(), 1, 0, 0, 0, 0);
                sl.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.2, player.getZ(), 24, 0.7, 0.9, 0.7, 0.12);
            }
            player.level().playSound(null, player.blockPosition(), ModSounds.RED_SPHERE_EXIT.get(), SoundSource.PLAYERS, 1.15f, 1.0f);
            player.displayClientMessage(Component.literal("§b已解除超级红球，展开奥特战斗姿态！"), true);
        }
        UltraNetwork.syncToTrackingAndSelf(player);
    }

    public static void cycleOrTriggerCosmicWarp(ServerPlayer player, boolean triggerBreach) {
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        if (!state.isTransformed()) return;

        if (!triggerBreach) {
            int nextIdx = (state.cosmicTargetIndex() + 1) % SpaceTravelManager.PLANETS.size();
            state.setCosmicTargetIndex(nextIdx);
            var target = SpaceTravelManager.PLANETS.get(nextIdx);
            boolean sameDim = player.level().dimension().equals(target.dimension());
            String tag = sameDim ? " §8(当前所在宇宙)" : " §7(按 Shift+H 化身超级红球跨宇宙突破)";
            player.level().playSound(null, player.blockPosition(), ModSounds.COSMIC_LOCK.get(), SoundSource.PLAYERS, 1.0f, 1.0f);
            player.displayClientMessage(Component.literal("§6[宇宙星标锁定] §e" + target.zhName() + tag), true);
            UltraNetwork.syncToTrackingAndSelf(player);
            return;
        }

        int targetIdx = state.cosmicTargetIndex();
        var target = SpaceTravelManager.PLANETS.get(targetIdx);
        if (player.level().dimension().equals(target.dimension())) {
            targetIdx = (targetIdx + 1) % SpaceTravelManager.PLANETS.size();
            state.setCosmicTargetIndex(targetIdx);
            target = SpaceTravelManager.PLANETS.get(targetIdx);
        }

        if (!player.isCreative() && state.energy() < 120) {
            player.displayClientMessage(Component.literal("§c光之能量不足，无法撕开跨宇宙次元壁！"), true);
            return;
        }

        if (!state.travelSphere()) {
            state.setTravelSphere(true);
            if (state.giantMode()) {
                applyScaleAttribute(player, 1.35f);
            }
        }
        state.setSpaceSpeedGear(3);
        state.setWarpChargeTicks(1);
        player.getAbilities().mayfly = true;
        player.getAbilities().flying = true;
        if (player.connection != null) player.onUpdateAbilities();

        player.level().playSound(null, player.blockPosition(), ModSounds.COSMIC_WARP_WHOOSH.get(), SoundSource.PLAYERS, 1.0f, 1.0f);
        player.displayClientMessage(Component.literal("§c★ 超级红球超光速蓄力中 -> 正在撕开前往「" + target.zhName() + "」的次元壁！"), true);
        UltraNetwork.syncToTrackingAndSelf(player);
    }

    public static boolean hasHeadroomForGiant(ServerPlayer player, float targetScale) {
        return isSpaceFreeOfBlocks(player, player.position(), targetScale);
    }

    public static Vec3 findSafeGiantPos(ServerPlayer player, float targetScale) {
        Vec3 origin = player.position();
        if (isSpaceFreeOfBlocks(player, origin, targetScale)) {
            return origin;
        }
        double[] radii = {0.75, 1.45, 2.25};
        double[] dyOffsets = {0.0, 0.55, 1.15};
        for (double dy : dyOffsets) {
            if (dy > 0.0) {
                Vec3 up = origin.add(0, dy, 0);
                if (isSpaceFreeOfBlocks(player, up, targetScale)) return up;
            }
            for (double r : radii) {
                for (int i = 0; i < 8; i++) {
                    double ang = i * (Math.PI / 4.0);
                    Vec3 cand = origin.add(Math.cos(ang) * r, dy, Math.sin(ang) * r);
                    if (isSpaceFreeOfBlocks(player, cand, targetScale)) {
                        return cand;
                    }
                }
            }
        }
        return null;
    }

    public static boolean isSpaceFreeOfBlocks(ServerPlayer player, Vec3 feetPos, float targetScale) {
        AABB checkBox = buildScaleBox(feetPos, targetScale);
        return !player.level().getBlockCollisions(player, checkBox).iterator().hasNext();
    }

    public static AABB buildScaleBox(Vec3 feetPos, float targetScale) {
        double neededHeight = 1.80 * targetScale;
        double halfWidth = 0.30 * targetScale;
        return new AABB(
                feetPos.x - halfWidth, feetPos.y + 0.06, feetPos.z - halfWidth,
                feetPos.x + halfWidth, feetPos.y + neededHeight, feetPos.z + halfWidth
        );
    }

    private static void brushSoftLeavesOverhead(ServerPlayer player, float targetScale) {
        if (!(player.level() instanceof ServerLevel sl)) return;
        int rx = (int) Math.ceil(0.32 * targetScale);
        int maxH = (int) Math.ceil(1.82 * targetScale);
        BlockPos base = player.blockPosition();
        for (int dy = 2; dy <= maxH; dy++) {
            for (int dx = -rx; dx <= rx; dx++) {
                for (int dz = -rx; dz <= rx; dz++) {
                    BlockPos bp = base.offset(dx, dy, dz);
                    BlockState bs = sl.getBlockState(bp);
                    if (bs.is(BlockTags.LEAVES)) {
                        sl.destroyBlock(bp, true, player);
                    }
                }
            }
        }
    }

    private static void relocatePreservingView(ServerPlayer player, Vec3 targetPos) {
        if (player.position().distanceToSqr(targetPos) > 1.0e-4) {
            player.setPos(targetPos.x, targetPos.y, targetPos.z);
        }
    }

    private static void spawnGiantShockwave(ServerPlayer player, int color) {
        if (!(player.level() instanceof ServerLevel sl)) return;
        sl.sendParticles(ParticleTypes.EXPLOSION, player.getX(), player.getY() + 0.4, player.getZ(), 4, 1.2, 0.2, 1.2, 0.04);
        sl.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 2.2, player.getZ(), 28, 1.1, 1.8, 1.1, 0.12);
        List<LivingEntity> nearby = sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(4.5),
                e -> e != player && e.isAlive());
        for (LivingEntity e : nearby) {
            Vec3 away = e.position().subtract(player.position()).normalize();
            e.push(away.x * 0.85, 0.32, away.z * 0.85);
        }
    }

    public static void onKaijuKilledByPlayer(ServerPlayer player, String kaijuModelId) {
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        if (!state.isTransformed()) return;

        // V19.0 击败怪兽能量正反馈：回复 +180 彩色计时器能量！
        state.setEnergy(Math.min(UltraPlayerState.MAX_ENERGY, state.energy() + 180));
        state.recordKaijuKill(state.heroId(), isEliteKaiju(kaijuModelId));

        if ("mebius".equals(state.heroId()) && !state.isFormUnlocked("mebius", UltraHeroRegistry.get("mebius").getForm("brave"))) {
            state.addMebiusKill();
            if (state.mebiusKills() >= 3) {
                state.unlockForm("mebius", "brave");
                player.displayClientMessage(Component.literal("§6羁绊之炎燃起！已觉醒「梦比优斯 · 炽热勇气形态」！"), false);
            }
        }
        if (("zetton".equals(kaijuModelId) || "belial_boss".equals(kaijuModelId))
                && !state.isFormUnlocked("zero", UltraHeroRegistry.get("zero").getForm("ultimate"))) {
            state.unlockForm("zero", "ultimate");
            player.displayClientMessage(Component.literal("§b帕拉吉之盾响应共鸣！已觉醒「究极赛罗」！"), false);
        }
        if ("belial_boss".equals(kaijuModelId) || "maga_orochi".equals(kaijuModelId)) {
            state.unlockForm("z", "delta_rise_claw");
        }
        if ("golza".equals(kaijuModelId) || "gomora".equals(kaijuModelId)) {
            state.unlockForm("gaia", "supreme");
        }

        if ("agul".equals(state.heroId())) {
            UltraHeroSpec agul = UltraHeroRegistry.get("agul");
            boolean hadV2 = state.isFormUnlocked("agul", agul.getForm("v2"));
            boolean hadSupreme = state.isFormUnlocked("agul", agul.getForm("supreme"));
            if (!hadV2 && ("golza".equals(kaijuModelId) || "kyrieloid".equals(kaijuModelId)
                    || "zetton".equals(kaijuModelId) || "gomora".equals(kaijuModelId))) {
                state.unlockForm("agul", "v2");
                player.displayClientMessage(Component.literal("§b海之光回应呼唤！已觉醒「阿古茹 · V2」！"), false);
            }
            if (hadV2 && !hadSupreme && ("ex_red_king".equals(kaijuModelId) || "zeppandon".equals(kaijuModelId)
                    || "maga_orochi".equals(kaijuModelId) || "belial_boss".equals(kaijuModelId))) {
                state.unlockForm("agul", "supreme");
                player.displayClientMessage(Component.literal("§b大地与海洋之光共鸣！已觉醒「阿古茹 · 至高型」！"), false);
            }
        }

        if ("cosmos".equals(state.heroId())) {
            UltraHeroSpec cosmos = UltraHeroRegistry.get("cosmos");
            if ("kyrieloid".equals(kaijuModelId) || "zeppandon".equals(kaijuModelId)) {
                if (!state.isFormUnlocked("cosmos", cosmos.getForm("eclipse"))) {
                    state.unlockForm("cosmos", "eclipse");
                    player.displayClientMessage(Component.literal("§6月蚀之下温柔与刚强合一！已觉醒「高斯 · 日蚀模式」！"), false);
                }
            }
            if ("maga_orochi".equals(kaijuModelId) || "belial_boss".equals(kaijuModelId)) {
                if (!state.isFormUnlocked("cosmos", cosmos.getForm("space_corona"))) {
                    state.unlockForm("cosmos", "space_corona");
                    player.displayClientMessage(Component.literal("§b宇宙星海回应呼唤！已觉醒「高斯 · 空间日冕」！"), false);
                }
            }
            boolean eclipseReady = state.isFormUnlocked("cosmos", cosmos.getForm("eclipse"));
            boolean spaceReady = state.isFormUnlocked("cosmos", cosmos.getForm("space_corona"));
            if (!state.isFormUnlocked("cosmos", cosmos.getForm("future"))
                    && (("belial_boss".equals(kaijuModelId)) || (eclipseReady && spaceReady))) {
                state.unlockForm("cosmos", "future");
                player.displayClientMessage(Component.literal("§6慈爱、刚强、勇气与希望汇聚！已觉醒「高斯 · 未来模式」！"), false);
            }
        }
        updateM3FormUnlocks(player, state);
        UltraNetwork.syncToTrackingAndSelf(player);
    }

    private static void updateM3FormUnlocks(ServerPlayer player, UltraPlayerState state) {
        if ("nexus".equals(state.heroId())) {
            UltraHeroSpec nexus = UltraHeroRegistry.get("nexus");
            int kills = state.kaijuKillsFor("nexus");
            int eliteKills = state.eliteKillsFor("nexus");
            if (kills >= 3 && !state.isFormUnlocked("nexus", nexus.getForm("junis"))) {
                state.unlockForm("nexus", "junis");
                player.displayClientMessage(Component.literal("§b光之羁绊成长！已觉醒「奈克瑟斯 · 青年形态」！"), false);
            }
            if (kills >= 6 && eliteKills >= 1 && !state.isFormUnlocked("nexus", nexus.getForm("junis_blue"))) {
                state.unlockForm("nexus", "junis_blue");
                player.displayClientMessage(Component.literal("§9羁绊突破精英强敌！已觉醒「奈克瑟斯 · 蓝色青年形态」！"), false);
            }
            boolean hasJunis = state.isFormUnlocked("nexus", nexus.getForm("junis"));
            boolean hasBlue = state.isFormUnlocked("nexus", nexus.getForm("junis_blue"));
            if (kills >= 9 && eliteKills >= 2 && hasJunis && hasBlue
                    && !state.isFormUnlocked("nexus", nexus.getForm("noa"))) {
                state.unlockForm("nexus", "noa");
                player.displayClientMessage(Component.literal("§6光之羁绊抵达彼岸！诺亚神盾展开，已觉醒「奈克瑟斯 · 诺亚」！"), false);
            }
        }
        if ("max".equals(state.heroId())) {
            UltraHeroSpec max = UltraHeroRegistry.get("max");
            int kills = state.kaijuKillsFor("max");
            int eliteKills = state.eliteKillsFor("max");
            if ((kills >= 3 || eliteKills >= 1)
                    && !state.isFormUnlocked("max", max.getForm("galaxy"))) {
                state.unlockForm("max", "galaxy");
                player.displayClientMessage(Component.literal("§b星辉武装响应！已解锁「麦克斯银河武装」！"), false);
            }
        }
        if ("hikari".equals(state.heroId())) {
            UltraHeroSpec hikari = UltraHeroRegistry.get("hikari");
            int kills = state.kaijuKillsFor("hikari");
            int eliteKills = state.eliteKillsFor("hikari");
            if ((kills >= 3 || eliteKills >= 1)
                    && !state.isFormUnlocked("hikari", hikari.getForm("hikari"))) {
                state.unlockForm("hikari", "hikari");
                player.displayClientMessage(Component.literal("§b光之骑士之名重燃！已解锁「希卡利光之骑士」！"), false);
            }
        }
    }

    private static boolean isEliteKaiju(String kaijuModelId) {
        if (kaijuModelId == null) return false;
        return switch (kaijuModelId) {
            case "king_joe", "ex_red_king", "maga_orochi", "zeppandon", "belial_boss" -> true;
            default -> false;
        };
    }

    public static void cycleSpaceSpeedGear(ServerPlayer player) {
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        if (!state.isTransformed()) return;
        int next = (state.spaceSpeedGear() % 4) + 1;
        state.setSpaceSpeedGear(next);
        if (player.level().dimension().equals(UltraDimensions.DEEP_SPACE)) {
            state.setTravelSphere(true);
        }
        boolean inSpace = player.level().dimension().equals(UltraDimensions.DEEP_SPACE);
        String gearLabel = switch (next) {
            case 2 -> inSpace
                    ? "§e2档 高速巡航红球 (12.00 b/t · 240m/s)"
                    : "§e2档 超音速红球推进 (3.20 b/t · 64m/s)";
            case 3 -> inSpace
                    ? "§63档 星际跃进红球 (40.00 b/t · 800m/s)"
                    : "§c★ 3档 大气破障极速红球 (7.50 b/t · 150m/s)";
            case 4 -> inSpace
                    ? "§c★ 4档 跨星环折跃极速 (95.00 b/t · 1900m/s)"
                    : "§c★ 4档 大气极限冲刺红球 (12.00 b/t · 240m/s)";
            default -> "§f1档 灵巧机动巡航 (2.40 b/t · 48m/s)";
        };
        player.level().playSound(null, player.blockPosition(), ModSounds.RED_SPHERE_GEAR.get(), SoundSource.PLAYERS, 1.0f, 0.92f + next * 0.08f);
        player.displayClientMessage(Component.literal(gearLabel), true);
        UltraNetwork.syncToTrackingAndSelf(player);
    }

    public static void consumeEnergy(ServerPlayer player, int amount) {
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        if (!state.isTransformed()) return;
        int nextEnergy = state.energy() - amount;
        state.setEnergy(nextEnergy);
        if (nextEnergy <= 0) {
            detransform(player, true);
        }
    }

    public static void detransform(ServerPlayer player, boolean depleted) {
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        if (!state.isTransformed()) return;
        state.clearTransform();
        if (depleted && !player.isCreative()) {
            state.setCooldownTicks(400);
        }
        clearAttributes(player);
        player.refreshDimensions();
        if (!player.isCreative() && !player.isSpectator()) {
            player.getAbilities().mayfly = false;
            player.getAbilities().flying = false;
            if (player.connection != null) player.onUpdateAbilities();
        }
        player.level().playSound(null, player.blockPosition(), ModSounds.DEHENSHIN.get(), SoundSource.PLAYERS, 1.1f, 1.0f);
        UltraNetwork.syncToTrackingAndSelf(player);
    }

    public static void tickPlayer(ServerPlayer player) {
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        if (state.cooldownTicks() > 0) {
            state.setCooldownTicks(state.cooldownTicks() - 1);
        }
        if (!state.isTransformed()) return;

        int contractBeforeTick = state.formTicksRemaining();
        boolean syncNeeded = state.tickCooldowns();
        if (contractBeforeTick > 0 && state.formTicksRemaining() == 0) {
            revertExpiredTimedForm(player, state);
            syncNeeded = true;
        }
        if (state.actionTicks() > 0) {
            state.setAction(state.actionState(), state.actionTicks() - 1);
            if (state.actionTicks() == 0) {
                state.setAction(UltraPlayerState.ACTION_NONE, 0);
                syncNeeded = true;
            }
        }
        if (state.shieldTicks() > 0) {
            state.setShieldTicks(state.shieldTicks() - 1);
            if (state.shieldTicks() == 0) syncNeeded = true;
        }
        if (state.riseTicks() > 0) {
            state.setRiseTicks(state.riseTicks() - 1);
        }

        if (tickAntiStuckGuard(player, state)) {
            syncNeeded = true;
        }

        // V19.0 巨人疾跑速度与步频 1:1 对齐：仅在地面爆发疾跑时注入巨型跨步加速，常速行走保持可控，踏地气浪每 7 tick 同步落地
        boolean activeGiantSprint = state.giantMode() && !state.travelSphere()
                && player.isSprinting() && !player.getAbilities().flying && !player.isCrouching();
        if (activeGiantSprint) {
            double sprintBurst = Math.min(1.05, Math.max(0.50, (player.getScale() - 1.0) * 0.24));
            addModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), GIANT_SPRINT_MOD, sprintBurst, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        } else {
            removeModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), GIANT_SPRINT_MOD);
        }

        if (activeGiantSprint && player.onGround()
                && player.level() instanceof ServerLevel sl && player.tickCount % 7 == 0) {
            BlockPos below = player.blockPosition().below();
            BlockState floor = sl.getBlockState(below);
            if (!floor.isAir()) {
                sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, floor),
                        player.getX(), player.getY() + 0.15, player.getZ(),
                        14, 0.85, 0.12, 0.85, 0.18);
            }
            sl.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.12, player.getZ(),
                    6, 0.95, 0.06, 0.95, 0.05);
            UltraHeroSpec.UltraFormSpec activeForm = state.activeForm();
            boolean heavyStep = activeForm != null && activeForm.special().combatStyle() == UltraHeroSpec.CombatStyle.POWERHOUSE;
            sl.playSound(null, player.blockPosition(), ModSounds.GIANT_STOMP.get(), SoundSource.PLAYERS,
                    heavyStep ? 0.95f : 0.65f, heavyStep ? 0.92f : 1.04f);
        }

        // 超级红球高速飞行气浪冲击（3 档极速下气浪范围与等离子音爆伤害显著增强）
        if (state.travelSphere() && player.getDeltaMovement().lengthSqr() > 0.45 && player.level() instanceof ServerLevel sl) {
            int gear = state.spaceSpeedGear();
            if (player.tickCount % 2 == 0) {
                sl.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 0.9, player.getZ(),
                        gear >= 3 ? 10 : 4, 0.45, 0.45, 0.45, 0.06);
                if (gear >= 3) {
                    sl.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 0.9, player.getZ(),
                            6, 0.35, 0.35, 0.35, 0.10);
                }
            }
            double wakeInflate = gear >= 3 ? 3.8 : 2.4;
            List<LivingEntity> wakeTargets = sl.getEntitiesOfClass(LivingEntity.class,
                    player.getBoundingBox().inflate(wakeInflate), e -> e != player && e.isAlive());
            for (LivingEntity tgt : wakeTargets) {
                Vec3 pushDir = tgt.position().subtract(player.position()).normalize();
                double pushPow = gear >= 3 ? 1.85 : 1.25;
                tgt.push(pushDir.x * pushPow, 0.48, pushDir.z * pushPow);
                if (tgt instanceof cn.aca.ultraman.entity.kaiju.KaijuEntity || tgt instanceof net.minecraft.world.entity.monster.Enemy) {
                    cn.aca.ultraman.entity.UltraProjectileEntity.applyUltraSkillDamage(sl, player, tgt, 12.0f * gear);
                }
            }
        }

        boolean inLandOfLight = player.level().dimension().equals(UltraDimensions.LAND_OF_LIGHT);
        if (inLandOfLight) {
            if (state.energy() < UltraPlayerState.MAX_ENERGY) {
                state.setEnergy(state.energy() + 12);
                if (player.tickCount % 20 == 0) syncNeeded = true;
            }
        } else if (!player.isCreative()) {
            // V19.0 提高变身常态续航（巨人态仅每 2 tick 消耗 2 点，配合空手 QTE 连击回能实现持久肉搏续航）
            int drain = (player.tickCount % 2 == 0) ? (state.giantMode() ? 2 : 1) : 1;
            consumeEnergy(player, drain);
            if (!state.isTransformed()) return;
            if (state.isRedTimer() && player.tickCount % 15 == 0) {
                player.level().playSound(null, player.blockPosition(), ModSounds.COLOR_TIMER_BEEP.get(),
                        SoundSource.PLAYERS, 0.75f, 1.0f);
            }
            if (player.tickCount % 20 == 0) syncNeeded = true;
        }

        player.fallDistance = 0f;
        if (!player.getAbilities().mayfly) {
            player.getAbilities().mayfly = true;
            if (player.connection != null) player.onUpdateAbilities();
        }

        SpaceTravelManager.tickPlayerTravel(player, state);

        if (syncNeeded) {
            UltraNetwork.syncToTrackingAndSelf(player);
        }
    }

    public static boolean tickAntiStuckGuard(ServerPlayer player, UltraPlayerState state) {
        if (player.noPhysics || player.isSpectator()) {
            state.setStuckTicks(0);
            return false;
        }
        float curScale = (float) player.getAttributeValue(Attributes.SCALE);
        AABB shrunk = buildScaleBox(player.position(), curScale).deflate(0.045, 0.045, 0.045);
        boolean collidingBlock = player.level().getBlockCollisions(player, shrunk).iterator().hasNext();
        if (!collidingBlock) {
            if (state.stuckTicks() > 0) state.setStuckTicks(0);
            return false;
        }

        int stuck = state.stuckTicks() + 1;
        state.setStuckTicks(stuck);

        Vec3 nudge = findNearestFreeOffset(player, curScale, 1.85);
        if (nudge != null) {
            relocatePreservingView(player, nudge);
            state.setStuckTicks(0);
            return false;
        }

        if (state.giantMode() && stuck >= 5) {
            state.setGiantMode(false);
            applyScaleAttribute(player, HUMAN_SCALE);
            Vec3 humanEscape = findNearestFreeOffset(player, HUMAN_SCALE, 3.2);
            if (humanEscape != null) {
                relocatePreservingView(player, humanEscape);
            }
            state.setStuckTicks(0);
            player.level().playSound(null, player.blockPosition(), ModSounds.EMERGENCY_SHRINK.get(), SoundSource.PLAYERS, 0.95f, 1.0f);
            player.displayClientMessage(Component.literal("§b[防卡死保护] 检测到狭窄地形挤压，已自动微缩为等身战斗态脱困！"), true);
            return true;
        }

        if (!state.giantMode() && stuck >= 4) {
            Vec3 humanEscape = findNearestFreeOffset(player, HUMAN_SCALE, 3.5);
            if (humanEscape != null) {
                relocatePreservingView(player, humanEscape);
                state.setStuckTicks(0);
            }
        }
        return false;
    }

    private static Vec3 findNearestFreeOffset(ServerPlayer player, float scale, double maxRadius) {
        Vec3 origin = player.position();
        if (isSpaceFreeOfBlocks(player, origin, scale)) return origin;
        double[] dyList = {0.0, 0.5, -0.5, 1.0, -1.0, 1.5};
        for (double r = 0.45; r <= maxRadius + 0.01; r += 0.55) {
            for (double dy : dyList) {
                if (r < 0.5 && dy != 0.0) {
                    Vec3 v = origin.add(0, dy, 0);
                    if (isSpaceFreeOfBlocks(player, v, scale)) return v;
                }
                for (int i = 0; i < 8; i++) {
                    double ang = i * (Math.PI / 4.0);
                    Vec3 cand = origin.add(Math.cos(ang) * r, dy, Math.sin(ang) * r);
                    if (isSpaceFreeOfBlocks(player, cand, scale)) {
                        return cand;
                    }
                }
            }
        }
        return null;
    }

    public static void applyFormAttributes(ServerPlayer player, UltraPlayerState state, UltraHeroSpec.UltraFormSpec form) {
        float oldHealth = player.getHealth();
        float oldMaximum = player.getMaxHealth();
        clearAttributes(player);
        addModifier(player.getAttribute(Attributes.MAX_HEALTH), HEALTH_MOD, form.maxHealthBonus(), AttributeModifier.Operation.ADD_VALUE);
        addModifier(player.getAttribute(Attributes.ATTACK_DAMAGE), ATTACK_MOD, form.attackDamageBonus(), AttributeModifier.Operation.ADD_VALUE);
        addModifier(player.getAttribute(Attributes.ARMOR), ARMOR_MOD, form.armorBonus(), AttributeModifier.Operation.ADD_VALUE);
        addModifier(player.getAttribute(Attributes.ARMOR_TOUGHNESS), TOUGHNESS_MOD, form.armorToughnessBonus(), AttributeModifier.Operation.ADD_VALUE);
        addModifier(player.getAttribute(Attributes.ATTACK_SPEED), ATK_SPEED_MOD, form.attackSpeedBonus(), AttributeModifier.Operation.ADD_VALUE);
        addModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), SPEED_MOD, form.speedMultiplier() - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        addModifier(player.getAttribute(Attributes.SAFE_FALL_DISTANCE), FALL_MOD, 256.0, AttributeModifier.Operation.ADD_VALUE);
        float targetScale = state.travelSphere() ? (state.giantMode() ? 1.35f : HUMAN_SCALE)
                : (state.giantMode() ? form.giantScale() : HUMAN_SCALE);
        applyScaleAttribute(player, targetScale);
        // ACA 特色属性：把当前形态的战斗力写入 academy:ability_power（与已入账能力者的成长基础值以修饰符叠加，不覆盖）。
        UltraAcademyBridge.setFormPower(player, ABILITY_POWER_MOD, player.getAttributeValue(Attributes.ATTACK_DAMAGE));
        UltraAcademyBridge.changedVitals(player, oldHealth, oldMaximum);
    }

    public static void applyScaleAttribute(ServerPlayer player, float scale) {
        AttributeInstance inst = player.getAttribute(Attributes.SCALE);
        if (inst != null) {
            inst.removeModifier(SCALE_MOD);
            inst.addPermanentModifier(new AttributeModifier(SCALE_MOD, scale - 1.0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        }
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        UltraHeroSpec.UltraFormSpec form = state != null ? state.activeForm() : null;
        float giantKb = (form != null) ? form.giantKnockbackResistance() : 0.92f;

        if (scale > 1.5f) {
            // V19.0 巨人物理跨步：常速微幅增幅保持可操控，疾跑爆发加速由 tickPlayer 动态注入
            double giantStrideBoost = Math.min(0.26, Math.max(0.12, (scale - 1.0) * 0.055));
            addModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), GIANT_SPEED_MOD, giantStrideBoost, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            addModifier(player.getAttribute(Attributes.STEP_HEIGHT), STEP_MOD, 1.75, AttributeModifier.Operation.ADD_VALUE);
            addModifier(player.getAttribute(Attributes.JUMP_STRENGTH), JUMP_MOD, 0.42, AttributeModifier.Operation.ADD_VALUE);
            addModifier(player.getAttribute(Attributes.KNOCKBACK_RESISTANCE), KB_MOD, giantKb, AttributeModifier.Operation.ADD_VALUE);
            addModifier(player.getAttribute(Attributes.BLOCK_INTERACTION_RANGE), BLOCK_REACH_MOD, scale * 1.65, AttributeModifier.Operation.ADD_VALUE);
            addModifier(player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE), ENTITY_REACH_MOD, scale * 2.35, AttributeModifier.Operation.ADD_VALUE);
        } else if (state != null && state.isTransformed()) {
            removeModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), GIANT_SPEED_MOD);
            removeModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), GIANT_SPRINT_MOD);
            removeModifier(player.getAttribute(Attributes.STEP_HEIGHT), STEP_MOD);
            removeModifier(player.getAttribute(Attributes.JUMP_STRENGTH), JUMP_MOD);
            addModifier(player.getAttribute(Attributes.KNOCKBACK_RESISTANCE), KB_MOD, 0.55, AttributeModifier.Operation.ADD_VALUE);
            addModifier(player.getAttribute(Attributes.BLOCK_INTERACTION_RANGE), BLOCK_REACH_MOD, 0.8, AttributeModifier.Operation.ADD_VALUE);
            addModifier(player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE), ENTITY_REACH_MOD, 1.6, AttributeModifier.Operation.ADD_VALUE);
        } else {
            removeModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), GIANT_SPEED_MOD);
            removeModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), GIANT_SPRINT_MOD);
            removeModifier(player.getAttribute(Attributes.STEP_HEIGHT), STEP_MOD);
            removeModifier(player.getAttribute(Attributes.JUMP_STRENGTH), JUMP_MOD);
            removeModifier(player.getAttribute(Attributes.KNOCKBACK_RESISTANCE), KB_MOD);
            removeModifier(player.getAttribute(Attributes.BLOCK_INTERACTION_RANGE), BLOCK_REACH_MOD);
            removeModifier(player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE), ENTITY_REACH_MOD);
        }
        player.refreshDimensions();
    }

    public static void clearAttributes(ServerPlayer player) {
        float oldHealth = player.getHealth();
        float oldMaximum = player.getMaxHealth();
        UltraAcademyBridge.clearFormPower(player, ABILITY_POWER_MOD);
        UltraBarrier.clear(player);
        removeModifier(player.getAttribute(Attributes.SCALE), SCALE_MOD);
        removeModifier(player.getAttribute(Attributes.MAX_HEALTH), HEALTH_MOD);
        removeModifier(player.getAttribute(Attributes.ATTACK_DAMAGE), ATTACK_MOD);
        removeModifier(player.getAttribute(Attributes.ARMOR), ARMOR_MOD);
        removeModifier(player.getAttribute(Attributes.ARMOR_TOUGHNESS), TOUGHNESS_MOD);
        removeModifier(player.getAttribute(Attributes.ATTACK_SPEED), ATK_SPEED_MOD);
        removeModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), SPEED_MOD);
        removeModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), GIANT_SPEED_MOD);
        removeModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), GIANT_SPRINT_MOD);
        removeModifier(player.getAttribute(Attributes.STEP_HEIGHT), STEP_MOD);
        removeModifier(player.getAttribute(Attributes.SAFE_FALL_DISTANCE), FALL_MOD);
        removeModifier(player.getAttribute(Attributes.JUMP_STRENGTH), JUMP_MOD);
        removeModifier(player.getAttribute(Attributes.KNOCKBACK_RESISTANCE), KB_MOD);
        removeModifier(player.getAttribute(Attributes.BLOCK_INTERACTION_RANGE), BLOCK_REACH_MOD);
        removeModifier(player.getAttribute(Attributes.ENTITY_INTERACTION_RANGE), ENTITY_REACH_MOD);
        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
        UltraAcademyBridge.changedVitals(player, oldHealth, oldMaximum);
    }

    private static void addModifier(AttributeInstance inst, ResourceLocation id, double amount, AttributeModifier.Operation op) {
        if (inst == null) return;
        inst.removeModifier(id);
        inst.addPermanentModifier(new AttributeModifier(id, amount, op));
    }

    private static void removeModifier(AttributeInstance inst, ResourceLocation id) {
        if (inst != null) inst.removeModifier(id);
    }

    private static void spawnRiseParticles(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel sl)) return;
        for (int i = 0; i < 40; i++) {
            double angle = i * (Math.PI * 2.0 / 20.0);
            double y = (i / 40.0) * 3.0;
            sl.sendParticles(ParticleTypes.END_ROD,
                    player.getX() + Math.cos(angle) * 0.9,
                    player.getY() + y,
                    player.getZ() + Math.sin(angle) * 0.9,
                    1, 0, 0.08, 0, 0.02);
        }
    }
}
