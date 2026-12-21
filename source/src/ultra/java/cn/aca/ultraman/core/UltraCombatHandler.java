package cn.aca.ultraman.core;

import cn.aca.ultraman.academy.UltraAcademyBridge;
import cn.aca.ultraman.academy.UltraBarrier;
import cn.aca.ultraman.attachment.UltraAttachments;
import cn.aca.ultraman.attachment.UltraAttachments.UltraPlayerState;
import cn.aca.ultraman.core.UltraHeroSpec.CombatStyle;
import cn.aca.ultraman.core.UltraHeroSpec.SpecialArchetype;
import cn.aca.ultraman.core.UltraHeroSpec.SpecialSkillSpec;
import cn.aca.ultraman.entity.UltraBeamEntity;
import cn.aca.ultraman.entity.UltraProjectileEntity;
import cn.aca.ultraman.entity.kaiju.KaijuEntity;
import cn.aca.ultraman.network.UltraNetwork;
import cn.aca.ultraman.registry.ModEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import cn.aca.ultraman.registry.ModSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * 19 奥特曼 46 形态全适配多技能 + 五大流派空手连续衔接 QTE 格斗核心（V20 M3）：
 * - 左键平 A（空手 / 持变身器）：4 段连续衔接 QTE 格斗（起手 -> 连段 -> 推进 -> 终结摔投/穿心闪/崩山震踏/暗雷扼喉），
 *   外加空中凌空飞踢派生（ACTION_QTE_AIR）与疾跑超音速破阵起手（ACTION_QTE_SPRINT）；
 * - 黄金 QTE 共鸣窗口（remain 8..16 ticks）：伤害 x1.35、无视 40% 护甲、回复 +45 光之能量并爆发金青共鸣音爆环；
 * - [Z] 键：在连段窗口内按下直接触发流派 QTE 派生终结技（常态按下起手重格斗并接入 QTE 连段）；
 * - 全程 100% 零玩家视角干预（绝不修改或锁定 yaw / pitch）。
 */
public final class UltraCombatHandler {
    private UltraCombatHandler() {}

    private static void unfoldSphereForCombatIfNeeded(ServerPlayer player, UltraPlayerState state, UltraHeroSpec.UltraFormSpec form) {
        if (state.travelSphere()) {
            state.setTravelSphere(false);
            UltraTransformManager.applyScaleAttribute(player, state.giantMode() ? form.giantScale() : UltraTransformManager.HUMAN_SCALE);
        }
    }

    /**
     * V19.0 左键平 A / [Z] 派生：四大流派空手连续衔接 QTE 格斗处理器。
     * @param branchInput    是否通过 [Z] 键触发流派 QTE 分支终结技
     * @param sprintingInput 客户端/服务端发起时是否处于疾跑态
     * @param airborneInput  客户端/服务端发起时是否处于非飞行腾空跳跃态
     * @return 本次实际执行的动作枚举（若因最小帧间隔未触发则返回 ACTION_NONE）
     */
    public static int triggerLeftClickQteCombo(
            ServerPlayer player,
            boolean branchInput,
            boolean sprintingInput,
            boolean airborneInput
    ) {
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        if (!state.isTransformed()) return UltraPlayerState.ACTION_NONE;

        UltraHeroSpec.UltraFormSpec form = state.activeForm();
        if (form == null) return UltraPlayerState.ACTION_NONE;

        CombatStyle style = form.special().combatStyle();
        long nowTick = player.level().getGameTime();
        int minInterval = (style == CombatStyle.AGILE_BLADE) ? 4 : 5;
        if (!branchInput && state.lastQteServerTick() >= 0
                && (nowTick - state.lastQteServerTick()) >= 0
                && (nowTick - state.lastQteServerTick()) < minInterval) {
            return UltraPlayerState.ACTION_NONE;
        }
        state.setLastQteServerTick(nowTick);

        unfoldSphereForCombatIfNeeded(player, state, form);

        boolean isSprint = sprintingInput || (player.isSprinting() && player.fallDistance < 0.65f && player.getDeltaMovement().y <= 0.22);
        boolean isAir = airborneInput || (!isSprint && !player.onGround() && !player.getAbilities().flying
                && (player.getDeltaMovement().y > 0.12 || player.fallDistance > 0.45f));
        boolean inChain = state.comboStage() >= 1 && state.comboStage() < 4 && state.comboWindowTicks() > 0;
        boolean goldenPerfect = inChain && state.isInGoldenQteWindow();

        int chosenAction;
        int nextStage;
        int nextWindow;
        boolean isBranch = false;

        if (branchInput && state.comboStage() >= 1 && state.comboWindowTicks() > 0) {
            // 连招窗口内按下 [Z]：直接爆发第 4 段流派派生 QTE 终结技！
            chosenAction = UltraPlayerState.ACTION_QTE_4;
            nextStage = 4;
            nextWindow = 0;
            isBranch = true;
            goldenPerfect = true;
        } else if (isAir && state.comboStage() == 0) {
            // 腾空起手：圆谷经典双脚凌空飞踢 / 流星俯冲手刀 / 陨石重锤 / 暗雷俯冲爪
            chosenAction = UltraPlayerState.ACTION_QTE_AIR;
            nextStage = 2;
            nextWindow = UltraPlayerState.QTE_CHAIN_WINDOW_TICKS;
        } else if (isSprint && state.comboStage() == 0) {
            // 疾跑起手：超音速冲刺飞膝 / 滑步拔刀斩 / 霸体铁山靠 / 掠地挑飞爪（直入第 2 段连段窗，下一击即可衔接第 3 段黄金 QTE！）
            chosenAction = UltraPlayerState.ACTION_QTE_SPRINT;
            nextStage = 2;
            nextWindow = UltraPlayerState.QTE_CHAIN_WINDOW_TICKS;
        } else if (inChain) {
            nextStage = state.comboStage() + 1;
            chosenAction = switch (nextStage) {
                case 2 -> UltraPlayerState.ACTION_QTE_2;
                case 3 -> UltraPlayerState.ACTION_QTE_3;
                default -> UltraPlayerState.ACTION_QTE_4;
            };
            nextWindow = (nextStage >= 4) ? 0 : UltraPlayerState.QTE_CHAIN_WINDOW_TICKS;
        } else {
            nextStage = 1;
            chosenAction = UltraPlayerState.ACTION_QTE_1;
            nextWindow = UltraPlayerState.QTE_CHAIN_WINDOW_TICKS;
            goldenPerfect = false;
        }

        int animTicks = UltraPlayerState.actionTotalDuration(chosenAction);
        state.setAction(chosenAction, animTicks);
        state.setQteState(nextStage, nextWindow, goldenPerfect, isBranch);

        Vec3 look = player.getLookAngle().normalize();
        // 顺视线特摄步法推进（零镜头干预！）
        applyStyleFootworkImpulse(player, style, chosenAction, look);

        // 巨人三维宽体胶囊+扇形扫掠判定（彻底解决 4.6x~5.2x 巨人眼高俯视打不到地面怪兽问题）
        boolean full360Slam = (chosenAction == UltraPlayerState.ACTION_QTE_4 && style == CombatStyle.POWERHOUSE);
        List<LivingEntity> targets = collectGiantMeleeTargets(player, state, style, chosenAction, full360Slam);

        float attrAtk = (float) UltraAcademyBridge.skillPower(player, player.getAttributeValue(Attributes.ATTACK_DAMAGE));
        float giantMul = state.giantMode() ? 1.45f : 1.0f;
        float stageMul = computeStageDamageMultiplier(style, chosenAction, isBranch);
        float perfectMul = goldenPerfect ? 1.35f : 1.0f;
        float rawDamage = attrAtk * giantMul * stageMul * perfectMul;

        if (player.level() instanceof ServerLevel sl) {
            spawnStyleComboVfx(sl, player, state, form, style, chosenAction, goldenPerfect, look);

            int hitCount = 0;
            float totalDealt = 0.0f;
            for (LivingEntity target : targets) {
                hitCount++;
                float beforeHp = target.getHealth();
                applyQteMeleeDamage(sl, player, target, rawDamage, goldenPerfect);
                totalDealt += Math.max(0.0f, beforeHp - target.getHealth());

                applyStyleKnockback(player, target, style, chosenAction, look, goldenPerfect);

                sl.sendParticles(ParticleTypes.CRIT,
                        target.getX(), target.getY() + target.getBbHeight() * 0.52, target.getZ(),
                        goldenPerfect ? 20 : 10, 0.45, 0.45, 0.45, 0.18);
                if (goldenPerfect || chosenAction == UltraPlayerState.ACTION_QTE_4) {
                    sl.sendParticles(ParticleTypes.END_ROD,
                            target.getX(), target.getY() + target.getBbHeight() * 0.55, target.getZ(),
                            14, 0.42, 0.48, 0.42, 0.16);
                }
            }

            // 能量正反馈闭环与贝利亚第 4 段暗雷扼喉汲血
            if (hitCount > 0) {
                int energyGain = goldenPerfect ? 45 : (chosenAction == UltraPlayerState.ACTION_QTE_4 ? 25 : 10);
                state.setEnergy(Math.min(UltraPlayerState.MAX_ENERGY, state.energy() + energyGain));
                if (style == CombatStyle.DARK_HALBERD && chosenAction == UltraPlayerState.ACTION_QTE_4) {
                    float healAmt = Math.max(6.0f, Math.min(24.0f, totalDealt * 0.15f));
                    player.heal(healAmt);
                }
            }
        }

        player.swing(InteractionHand.MAIN_HAND, true);
        playStyleComboSound(player, style, chosenAction, goldenPerfect);

        UltraNetwork.syncToTrackingAndSelf(player);
        return chosenAction;
    }

    private static float computeStageDamageMultiplier(CombatStyle style, int action, boolean branch) {
        float base = switch (action) {
            case UltraPlayerState.ACTION_QTE_1 -> (style == CombatStyle.POWERHOUSE) ? 1.15f : (style == CombatStyle.AGILE_BLADE ? 0.96f : 1.00f);
            case UltraPlayerState.ACTION_QTE_2 -> 1.22f;
            case UltraPlayerState.ACTION_QTE_3 -> 1.44f;
            case UltraPlayerState.ACTION_QTE_4 -> switch (style) {
                case POWERHOUSE -> 2.25f;
                case DARK_HALBERD -> 2.15f;
                case AGILE_BLADE -> 2.05f;
                default -> 1.92f;
            };
            case UltraPlayerState.ACTION_QTE_AIR -> 1.52f;
            case UltraPlayerState.ACTION_QTE_SPRINT -> 1.48f;
            default -> 1.0f;
        };
        return branch ? base * 1.12f : base;
    }

    private static void applyStyleFootworkImpulse(ServerPlayer player, CombatStyle style, int action, Vec3 look) {
        Vec3 horiz = new Vec3(look.x, 0.0, look.z);
        if (horiz.lengthSqr() > 1.0e-5) horiz = horiz.normalize();

        if (action == UltraPlayerState.ACTION_QTE_AIR) {
            player.setDeltaMovement(horiz.x * 1.05, Math.min(-0.38, look.y * 0.95 - 0.25), horiz.z * 1.05);
            player.hurtMarked = true;
            return;
        }
        if (action == UltraPlayerState.ACTION_QTE_SPRINT) {
            double burst = (style == CombatStyle.AGILE_BLADE) ? 1.25 : 0.98;
            player.setDeltaMovement(horiz.x * burst, Math.max(player.getDeltaMovement().y, 0.16), horiz.z * burst);
            player.hurtMarked = true;
            return;
        }
        if (style == CombatStyle.AGILE_BLADE) {
            double dash = (action == UltraPlayerState.ACTION_QTE_4) ? 1.35 : 0.62;
            Vec3 cur = player.getDeltaMovement();
            player.setDeltaMovement(cur.x * 0.4 + horiz.x * dash, cur.y, cur.z * 0.4 + horiz.z * dash);
            player.hurtMarked = true;
        } else if (action == UltraPlayerState.ACTION_QTE_3 || action == UltraPlayerState.ACTION_QTE_4) {
            Vec3 cur = player.getDeltaMovement();
            player.setDeltaMovement(cur.x * 0.5 + horiz.x * 0.45, cur.y, cur.z * 0.5 + horiz.z * 0.45);
            player.hurtMarked = true;
        }
    }

    /**
     * 巨人三维宽体胶囊 + 扇面扫掠体积搜索：
     * 同时覆盖玩家视线前方胶囊体与巨人脚前腰腹扇区，确保 4.6x~5.2x 巨人无需低头即可精准命中贴地怪兽或小型生物。
     */
    public static List<LivingEntity> collectGiantMeleeTargets(
            ServerPlayer player,
            UltraPlayerState state,
            CombatStyle style,
            int action,
            boolean full360Slam
    ) {
        double scale = Math.max(1.0, player.getScale());
        double reach = state.giantMode()
                ? Math.max(11.8, 2.75 * scale)
                : 4.8;
        if (style == CombatStyle.DARK_HALBERD) reach *= 1.12;
        if (action == UltraPlayerState.ACTION_QTE_4 || action == UltraPlayerState.ACTION_QTE_SPRINT) reach *= 1.10;

        if (full360Slam) {
            double slamR = state.giantMode() ? 12.2 : 5.8;
            AABB slamBox = player.getBoundingBox().inflate(slamR, 4.2, slamR);
            return player.level().getEntitiesOfClass(LivingEntity.class, slamBox, e -> e != player && e.isAlive() && UltraAcademyBridge.canHarm(player, e));
        }

        Vec3 look = player.getLookAngle().normalize();
        Vec3 horizLook = new Vec3(look.x, 0.0, look.z);
        if (horizLook.lengthSqr() > 1.0e-5) horizLook = horizLook.normalize();
        else horizLook = new Vec3(0.0, 0.0, 1.0);

        double lateralPad = state.giantMode() ? 3.4 : 1.5;
        AABB searchBox = player.getBoundingBox()
                .inflate(lateralPad, state.giantMode() ? 2.6 : 1.2, lateralPad)
                .expandTowards(look.scale(reach))
                .expandTowards(horizLook.scale(reach * 0.88));

        List<LivingEntity> candidates = player.level().getEntitiesOfClass(
                LivingEntity.class, searchBox, e -> e != player && e.isAlive() && UltraAcademyBridge.canHarm(player, e));

        Vec3 eye = player.getEyePosition();
        Vec3 waist = player.position().add(0.0, player.getBbHeight() * 0.45, 0.0);
        double closeGraceSq = Math.pow(state.giantMode() ? 4.8 : 2.1, 2);
        double maxDistSq = Math.pow(reach + 1.8, 2);

        List<LivingEntity> matched = new ArrayList<>();
        for (LivingEntity cand : candidates) {
            Vec3 tgtCenter = cand.getBoundingBox().getCenter();
            double dWaistSq = waist.distanceToSqr(tgtCenter);
            double dEyeSq = eye.distanceToSqr(tgtCenter);
            if (Math.min(dWaistSq, dEyeSq) > maxDistSq) continue;

            if (dWaistSq <= closeGraceSq) {
                matched.add(cand);
                continue;
            }
            Vec3 toTgt3D = tgtCenter.subtract(eye).normalize();
            Vec3 toTgtHoriz = new Vec3(tgtCenter.x - player.getX(), 0.0, tgtCenter.z - player.getZ());
            double hDot = toTgtHoriz.lengthSqr() > 1.0e-4 ? toTgtHoriz.normalize().dot(horizLook) : 1.0;
            if (toTgt3D.dot(look) >= 0.36 || hDot >= 0.42) {
                matched.add(cand);
            }
        }
        return matched;
    }

    private static void applyQteMeleeDamage(ServerLevel sl, ServerPlayer player, LivingEntity victim, float totalDmg, boolean armorPierce40) {
        victim.invulnerableTime = 0;
        if (victim instanceof KaijuEntity kaiju) {
            var st = player.getData(UltraAttachments.PLAYER_STATE);
            int col = st.activeForm() != null ? st.activeForm().special().outerColor() : 0xFFFF8838;
            kaiju.markBeamHit(col);
        }
        if (armorPierce40) {
            // 60% 物理重击 + 40% 穿透护甲的奥特光子内劲冲击（经 ACA NativeCombatDamage.hurtSkill 入账）
            UltraAcademyBridge.hurtSkill(victim, player.damageSources().playerAttack(player), totalDmg * 0.60f);
            if (victim.isAlive()) {
                victim.invulnerableTime = 0;
                UltraAcademyBridge.hurtSkill(victim, sl.damageSources().indirectMagic(player, player), totalDmg * 0.40f);
            }
        } else {
            UltraAcademyBridge.hurtSkill(victim, player.damageSources().playerAttack(player), totalDmg);
        }
    }

    private static void applyStyleKnockback(
            ServerPlayer player,
            LivingEntity target,
            CombatStyle style,
            int action,
            Vec3 look,
            boolean perfect
    ) {
        double mul = perfect ? 1.28 : 1.0;
        if (action == UltraPlayerState.ACTION_QTE_4) {
            switch (style) {
                case POWERHOUSE -> {
                    Vec3 away = target.position().subtract(player.position());
                    Vec3 dir = away.lengthSqr() > 1.0e-4 ? away.normalize() : look;
                    target.push(dir.x * 1.65 * mul, 0.84 * mul, dir.z * 1.65 * mul);
                }
                case BALANCED -> {
                    // 过肩摔震地投：先抛起砸向地面并附加短暂眩晕迟缓
                    target.push(look.x * 1.45 * mul, 0.68 * mul, look.z * 1.45 * mul);
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 45, 2));
                }
                case AGILE_BLADE -> target.push(look.x * 1.15 * mul, 0.46 * mul, look.z * 1.15 * mul);
                case DARK_HALBERD -> {
                    target.push(look.x * 1.50 * mul, 0.60 * mul, look.z * 1.50 * mul);
                    target.addEffect(new MobEffectInstance(MobEffects.WITHER, 50, 1));
                }
                case MYSTIC_TRICKSTER -> {
                    Vec3 away = target.position().subtract(player.position());
                    Vec3 dir = away.lengthSqr() > 1.0e-4 ? away.normalize() : look;
                    target.push(dir.x * 0.95f * mul, 0.44f * mul, dir.z * 0.95f * mul);
                    target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 2));
                    target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 90, 0));
                }
            }
        } else if (action == UltraPlayerState.ACTION_QTE_3 || action == UltraPlayerState.ACTION_QTE_SPRINT) {
            target.push(look.x * 0.92 * mul, 0.36, look.z * 0.92 * mul);
        } else {
            // 第 1~2 段适度微退，避免把怪兽打飞出后续 QTE 连段范围
            target.push(look.x * 0.38, 0.14, look.z * 0.38);
        }
    }

    private static void spawnStyleComboVfx(
            ServerLevel sl,
            ServerPlayer player,
            UltraPlayerState state,
            UltraHeroSpec.UltraFormSpec form,
            CombatStyle style,
            int action,
            boolean perfect,
            Vec3 look
    ) {
        double sc = player.getScale();
        Vec3 front = player.position().add(0.0, 1.05 * sc, 0.0).add(look.scale(1.6 * sc));
        if (style == CombatStyle.AGILE_BLADE) {
            sl.sendParticles(ParticleTypes.SWEEP_ATTACK, front.x, front.y, front.z,
                    action == UltraPlayerState.ACTION_QTE_4 ? 5 : 2, 0.45 * sc, 0.25 * sc, 0.45 * sc, 0.0);
        } else if (style == CombatStyle.POWERHOUSE && action == UltraPlayerState.ACTION_QTE_4) {
            sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, player.getX() + look.x * 2.2, player.getY() + 0.4, player.getZ() + look.z * 2.2,
                    1, 0.3, 0.1, 0.3, 0.0);
            sl.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 0.35, player.getZ(),
                    36, 2.8, 0.3, 2.8, 0.14);
        } else if (style == CombatStyle.DARK_HALBERD) {
            sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, front.x, front.y, front.z,
                    action == UltraPlayerState.ACTION_QTE_4 ? 28 : 12, 0.55 * sc, 0.45 * sc, 0.55 * sc, 0.10);
        } else if (style == CombatStyle.MYSTIC_TRICKSTER) {
            sl.sendParticles(ParticleTypes.END_ROD, front.x, front.y, front.z,
                    action == UltraPlayerState.ACTION_QTE_4 ? 26 : 10, 0.55 * sc, 0.42 * sc, 0.55 * sc, 0.12);
            sl.sendParticles(ParticleTypes.ENCHANT, front.x, front.y, front.z,
                    action == UltraPlayerState.ACTION_QTE_4 ? 18 : 7, 0.48 * sc, 0.38 * sc, 0.48 * sc, 0.08);
        } else if (action == UltraPlayerState.ACTION_QTE_4) {
            sl.sendParticles(ParticleTypes.EXPLOSION, front.x, player.getY() + 0.4, front.z, 3, 1.1, 0.2, 1.1, 0.02);
        }
        if (perfect) {
            sl.sendParticles(ParticleTypes.FLASH, front.x, front.y, front.z, 1, 0.0, 0.0, 0.0, 0.0);
            sl.sendParticles(ParticleTypes.END_ROD, front.x, front.y, front.z, 18, 0.5 * sc, 0.5 * sc, 0.5 * sc, 0.16);
        }
    }

    private static void playStyleComboSound(ServerPlayer player, CombatStyle style, int action, boolean perfect) {
        if (perfect) {
            player.level().playSound(null, player.blockPosition(), ModSounds.QTE_RESONANCE.get(), SoundSource.PLAYERS, 1.15f, 1.0f);
        }
        if (action == UltraPlayerState.ACTION_QTE_4) {
            var snd = switch (style) {
                case POWERHOUSE -> ModSounds.QTE_FINISHER_POWER.get();
                case AGILE_BLADE -> ModSounds.QTE_FINISHER_BLADE.get();
                case DARK_HALBERD -> ModSounds.QTE_FINISHER_DARK.get();
                case MYSTIC_TRICKSTER -> ModSounds.QTE_FINISHER_BALANCED.get();
                default -> ModSounds.QTE_FINISHER_BALANCED.get();
            };
            player.level().playSound(null, player.blockPosition(), snd, SoundSource.PLAYERS, 1.25f, 1.0f);
            return;
        }
        var snd = (style == CombatStyle.AGILE_BLADE) ? ModSounds.MELEE_SLASH.get() : ModSounds.MELEE_PUNCH.get();
        float pitch = switch (action) {
            case UltraPlayerState.ACTION_QTE_1 -> 0.98f;
            case UltraPlayerState.ACTION_QTE_2 -> 1.04f;
            case UltraPlayerState.ACTION_QTE_3 -> 1.10f;
            default -> 1.05f;
        };
        if (style == CombatStyle.POWERHOUSE) pitch -= 0.06f;
        player.level().playSound(null, player.blockPosition(), snd, SoundSource.PLAYERS, 1.1f, pitch);
    }

    public static String describeQteMoveName(CombatStyle style, int action, boolean branch) {
        return switch (style) {
            case BALANCED -> switch (action) {
                case UltraPlayerState.ACTION_QTE_1 -> "警备队破防直冲拳 (1/4)";
                case UltraPlayerState.ACTION_QTE_2 -> "圆谷正统奥特手刀劈斩 (2/4)";
                case UltraPlayerState.ACTION_QTE_3 -> "腾空回旋高侧踢 (3/4)";
                case UltraPlayerState.ACTION_QTE_4 -> branch ? "奥特双掌零距冲击破 (QTE终结)" : "圆谷过肩震地摔投 (4/4终结)";
                case UltraPlayerState.ACTION_QTE_AIR -> "奥特双脚凌空飞踢";
                case UltraPlayerState.ACTION_QTE_SPRINT -> "超音速冲刺飞膝破阵";
                default -> "奥特格斗";
            };
            case AGILE_BLADE -> switch (action) {
                case UltraPlayerState.ACTION_QTE_1 -> "瞬步反手刀快斩 (1/4)";
                case UltraPlayerState.ACTION_QTE_2 -> "旋身十字双掌光刃切 (2/4)";
                case UltraPlayerState.ACTION_QTE_3 -> "二段剪刀脚旋风连踢 (3/4)";
                case UltraPlayerState.ACTION_QTE_4 -> branch ? "头镖近身拔刀乱舞闪 (QTE终结)" : "零距离穿心十字光刃闪 (4/4终结)";
                case UltraPlayerState.ACTION_QTE_AIR -> "流星手刀斜向俯冲斩";
                case UltraPlayerState.ACTION_QTE_SPRINT -> "超音速滑步拔刀冲刺";
                default -> "光刃快斩";
            };
            case POWERHOUSE -> switch (action) {
                case UltraPlayerState.ACTION_QTE_1 -> "刚力霸体摆拳 (1/4)";
                case UltraPlayerState.ACTION_QTE_2 -> "双拳泰山压顶重锤 (2/4)";
                case UltraPlayerState.ACTION_QTE_3 -> "蛮牛顶肩铁山靠 (3/4)";
                case UltraPlayerState.ACTION_QTE_4 -> "大地崩裂升龙勾拳 · 360°震踏 (4/4终结)";
                case UltraPlayerState.ACTION_QTE_AIR -> "刚力陨石坠地重砸";
                case UltraPlayerState.ACTION_QTE_SPRINT -> "霸体铁山靠破阵冲锋";
                default -> "刚力重击";
            };
            case DARK_HALBERD -> switch (action) {
                case UltraPlayerState.ACTION_QTE_1 -> "雷布朗多撕裂魔爪 (1/4)";
                case UltraPlayerState.ACTION_QTE_2 -> "暗雷反手裂空抽击 (2/4)";
                case UltraPlayerState.ACTION_QTE_3 -> "霸主踏步碎胸正踹 (3/4)";
                case UltraPlayerState.ACTION_QTE_4 -> "帝斯修姆零距扼喉暗雷爆 (4/4汲血终结)";
                case UltraPlayerState.ACTION_QTE_AIR -> "暗黑雷霆俯冲裂爪";
                case UltraPlayerState.ACTION_QTE_SPRINT -> "掠地暗雷挑飞冲刺";
                default -> "暗雷狂爪";
            };
            case MYSTIC_TRICKSTER -> switch (action) {
                case UltraPlayerState.ACTION_QTE_1 -> "月华云手推掌 (1/4)";
                case UltraPlayerState.ACTION_QTE_2 -> "日冕旋身贯手 (2/4)";
                case UltraPlayerState.ACTION_QTE_3 -> "星轨回旋踢 (3/4)";
                case UltraPlayerState.ACTION_QTE_4 -> branch ? "日蚀黄金光轮·净化终结 (QTE终结)" : "满月落掌·柔光震退 (4/4终结)";
                case UltraPlayerState.ACTION_QTE_AIR -> "流星月步下击";
                case UltraPlayerState.ACTION_QTE_SPRINT -> "星辉流线滑步";
                default -> "刚柔调律掌";
            };
        };
    }

    public static void triggerBeam(ServerPlayer player) {
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        if (!state.isTransformed()) return;
        if (state.beamCd() > 0 && !player.isCreative()) return;

        UltraHeroSpec.UltraFormSpec form = state.activeForm();
        if (form == null) return;

        if (!player.isCreative() && state.energy() < 60) {
            player.displayClientMessage(Component.literal("§c光之能量不足，无法释放必杀光线！"), true);
            return;
        }

        unfoldSphereForCombatIfNeeded(player, state, form);
        state.resetQteCombo();

        UltraHeroSpec.BeamSpec beamSpec = form.beam();
        int beamStyle = UltraBeamEntity.styleFromPose(beamSpec.pose());
        UltraBeamEntity beam = new UltraBeamEntity(ModEntities.ULTRA_BEAM.get(), player.level());
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        double scale = player.getScale();

        Vec3 start;
        if (beamStyle == UltraBeamEntity.STYLE_EMERIUM_PULSE) {
            start = eye.add(look.scale(0.68 * scale)).add(0, 0.14 * scale, 0);
        } else {
            Vec3 right = look.cross(new Vec3(0, 1, 0));
            if (right.lengthSqr() > 1e-4) right = right.normalize();
            start = eye.add(look.scale(0.88 * scale)).add(right.scale(0.22 * scale)).subtract(0, 0.24 * scale, 0);
        }

        beam.configure(
                player,
                true,
                beamSpec.coreColor(),
                beamSpec.outerColor(),
                beamSpec.damagePerTick() * (state.giantMode() ? 1.45f : 1.0f),
                beamSpec.radius() * (state.giantMode() ? 1.85f : 1.0f),
                beamSpec.range(),
                32,
                beamSpec.energyCostPerTick(),
                beamStyle
        );
        beam.setPos(start);
        beam.setDirection(look);
        player.level().addFreshEntity(beam);

        state.setAction(UltraPlayerState.ACTION_BEAM, 32);
        state.setBeamCd(UltraPlayerState.BEAM_MAX_CD);
        if (!player.isCreative()) {
            state.setEnergy(state.energy() - 40);
        }
        player.level().playSound(null, player.blockPosition(), ModSounds.beamFor(state.heroId()), SoundSource.PLAYERS, 1.35f, 1.0f);
        UltraNetwork.syncToTrackingAndSelf(player);
    }

    public static void triggerSpecialSkill(ServerPlayer player) {
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        if (!state.isTransformed()) return;
        if (state.specialCd() > 0 && !player.isCreative()) return;

        UltraHeroSpec.UltraFormSpec form = state.activeForm();
        if (form == null) return;
        SpecialSkillSpec sp = form.special();

        if (!player.isCreative() && state.energy() < sp.energyCost()) {
            player.displayClientMessage(Component.literal("§c光之能量不足，无法释放「" + sp.zhName() + "」！"), true);
            return;
        }

        unfoldSphereForCombatIfNeeded(player, state, form);
        state.resetQteCombo();

        float giantDmgMul = state.giantMode() ? 1.45f : 1.0f;
        float giantRadMul = state.giantMode() ? 1.65f : 1.0f;
        float dmg = sp.damage() * giantDmgMul;
        float rad = sp.radius() * giantRadMul;
        double scale = player.getScale();

        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        Vec3 right = look.cross(new Vec3(0, 1, 0));
        if (right.lengthSqr() > 1e-4) right = right.normalize();
        else right = new Vec3(1, 0, 0);

        SpecialArchetype arch = sp.archetype();
        switch (arch) {
            case RAZOR_BOOMERANG -> {
                spawnProjectile(player, arch, sp.coreColor(), sp.outerColor(), dmg, rad,
                        eye.add(look.scale(1.1 * scale)).add(right.scale(0.28 * scale)).subtract(0, 0.18 * scale, 0),
                        look.scale(1.95), 14.0f, 46);
                state.setAction(UltraPlayerState.ACTION_SPECIAL, 16);
                player.level().playSound(null, player.blockPosition(), ModSounds.specialFor(form), SoundSource.PLAYERS, 1.25f, 1.0f);
            }
            case SLUGGER_CRESCENT -> {
                spawnProjectile(player, arch, sp.coreColor(), sp.outerColor(), dmg, rad,
                        eye.add(look.scale(0.95 * scale)).add(0, 0.15 * scale, 0),
                        look.scale(2.15), 26.0f, 46);
                state.setAction(UltraPlayerState.ACTION_SPECIAL, 16);
                player.level().playSound(null, player.blockPosition(), ModSounds.specialFor(form), SoundSource.PLAYERS, 1.3f, 1.0f);
            }
            case TWIN_SLUGGERS -> {
                boolean triple = "triple_slugger".equals(sp.id());
                spawnProjectile(player, arch, sp.coreColor(), sp.outerColor(), dmg * 0.72f, rad * 0.9f,
                        eye.add(look.scale(1.0 * scale)).subtract(right.scale(0.45 * scale)),
                        rotateHorizontal(look, -6.5).scale(2.15), -32.0f, 46);
                spawnProjectile(player, arch, sp.coreColor(), sp.outerColor(), dmg * 0.72f, rad * 0.9f,
                        eye.add(look.scale(1.0 * scale)).add(right.scale(0.45 * scale)),
                        rotateHorizontal(look, 6.5).scale(2.15), 32.0f, 46);
                if (triple) {
                    spawnProjectile(player, SpecialArchetype.SLUGGER_CRESCENT, sp.coreColor(), sp.outerColor(), dmg * 0.65f, rad * 0.85f,
                            eye.add(look.scale(1.15 * scale)).add(0, 0.12 * scale, 0),
                            look.scale(2.30), 0.0f, 46);
                }
                state.setAction(UltraPlayerState.ACTION_SPECIAL, 18);
                player.level().playSound(null, player.blockPosition(), ModSounds.specialFor(form), SoundSource.PLAYERS, 1.25f, 1.0f);
            }
            case HOMING_STAR_VOLLEY -> {
                if ("gamma_illusion".equals(sp.id()) || "tdg_gamma_illusion".equals(sp.id())) {
                    int[] tdgOuters = {0xFFC86BFF, 0xFF38D4FF, 0xFFFF3848};
                    double[] offsets = {-0.65, 0.0, 0.65};
                    double[] angles = {-9.0, 0.0, 9.0};
                    for (int i = 0; i < 3; i++) {
                        spawnProjectile(player, arch, 0xFFFFFFFF, tdgOuters[i], dmg * 0.55f, rad * 0.85f,
                                eye.add(look.scale(1.05 * scale)).add(right.scale(offsets[i] * scale)),
                                rotateHorizontal(look, angles[i]).scale(1.85), i * 25.0f, 52);
                    }
                } else {
                    double[] angles = {-8.0, 0.0, 8.0};
                    for (int i = 0; i < 3; i++) {
                        spawnProjectile(player, arch, sp.coreColor(), sp.outerColor(), dmg * 0.52f, rad * 0.82f,
                                eye.add(look.scale(1.0 * scale)).add(right.scale((i - 1) * 0.42 * scale)),
                                rotateHorizontal(look, angles[i]).scale(1.90), i * 18.0f, 50);
                    }
                }
                state.setAction(UltraPlayerState.ACTION_SPECIAL, 16);
                player.level().playSound(null, player.blockPosition(), ModSounds.specialFor(form), SoundSource.PLAYERS, 1.35f, 1.0f);
            }
            case HEAVY_FIREBALL -> {
                if ("supreme_dual_orb".equals(sp.id())) {
                    spawnProjectile(player, arch, 0xFFFFF4D8, 0xFFFF3028, dmg * 0.68f, rad * 0.85f,
                            eye.add(look.scale(1.2 * scale)).subtract(right.scale(0.42 * scale)),
                            rotateHorizontal(look, -2.5).scale(1.72), 0f, 52);
                    spawnProjectile(player, arch, 0xFFE8FAFF, 0xFF2E9CFF, dmg * 0.68f, rad * 0.85f,
                            eye.add(look.scale(1.2 * scale)).add(right.scale(0.42 * scale)),
                            rotateHorizontal(look, 2.5).scale(1.72), 0f, 52);
                } else {
                    spawnProjectile(player, arch, sp.coreColor(), sp.outerColor(), dmg, rad,
                            eye.add(look.scale(1.25 * scale)).subtract(0, 0.15 * scale, 0),
                            look.scale(1.68), 0f, 54);
                }
                state.setAction(UltraPlayerState.ACTION_SPECIAL, 18);
                player.level().playSound(null, player.blockPosition(), ModSounds.specialFor(form), SoundSource.PLAYERS, 1.35f, 1.0f);
            }
            case CRESCENT_WAVE_SLASH -> {
                float bank = "forehead_whip".equals(sp.id()) ? 78.0f
                        : ("beliarok_slash".equals(sp.id()) ? -28.0f : 18.0f);
                Vec3 origin = "forehead_whip".equals(sp.id())
                        ? eye.add(look.scale(0.95 * scale)).add(0, 0.18 * scale, 0)
                        : eye.add(look.scale(1.15 * scale)).subtract(0, 0.18 * scale, 0);
                spawnProjectile(player, arch, sp.coreColor(), sp.outerColor(), dmg, rad,
                        origin, look.scale(2.28), bank, 38);

                if (player.level() instanceof ServerLevel sl) {
                    double closeReach = state.giantMode() ? 10.5 : 4.6;
                    AABB cleave = player.getBoundingBox().expandTowards(look.scale(closeReach)).inflate(2.2);
                    for (LivingEntity tgt : sl.getEntitiesOfClass(LivingEntity.class, cleave, e -> e != player && e.isAlive() && UltraAcademyBridge.canHarm(player, e))) {
                        UltraProjectileEntity.applyUltraSkillDamage(sl, player, tgt, dmg * 0.55f);
                    }
                    sl.sendParticles(ParticleTypes.SWEEP_ATTACK, origin.x, origin.y, origin.z, 3, 0.3, 0.2, 0.3, 0.0);
                }
                state.setAction(UltraPlayerState.ACTION_SPECIAL, 16);
                player.level().playSound(null, player.blockPosition(), ModSounds.specialFor(form), SoundSource.PLAYERS, 1.35f, 1.0f);
            }
            case FREEZE_BOLT_VOLLEY -> {
                double[] angles = {-6.0, 0.0, 6.0};
                for (int i = 0; i < 3; i++) {
                    spawnProjectile(player, arch, sp.coreColor(), sp.outerColor(), dmg * 0.54f, rad * 0.8f,
                            eye.add(look.scale(1.0 * scale)).add(right.scale((i - 1) * 0.36 * scale)),
                            rotateHorizontal(look, angles[i]).scale(2.35), i * 30f, 44);
                }
                state.setAction(UltraPlayerState.ACTION_SPECIAL, 14);
                player.level().playSound(null, player.blockPosition(), ModSounds.specialFor(form), SoundSource.PLAYERS, 1.2f, 1.0f);
            }
            case DARK_SOUL_VOLLEY -> {
                double[] angles = {-10.5, 0.0, 10.5};
                for (int i = 0; i < 3; i++) {
                    spawnProjectile(player, arch, sp.coreColor(), sp.outerColor(), dmg * 0.56f, rad * 0.85f,
                            eye.add(look.scale(1.15 * scale)).add(right.scale((i - 1) * 0.48 * scale)),
                            rotateHorizontal(look, angles[i]).scale(1.88), 0f, 54);
                }
                state.setAction(UltraPlayerState.ACTION_SPECIAL, 18);
                player.level().playSound(null, player.blockPosition(), ModSounds.specialFor(form), SoundSource.PLAYERS, 1.25f, 1.0f);
            }
            case METEOR_DIVE_SLASH -> {
                Vec3 dashVel = new Vec3(look.x * 2.45, Math.max(-1.65, Math.min(1.45, look.y * 2.10 + 0.18)), look.z * 2.45);
                player.setDeltaMovement(dashVel);
                player.hurtMarked = true;
                state.setShieldTicks(Math.max(state.shieldTicks(), 18));
                state.setAction(UltraPlayerState.ACTION_DASH_KICK, 18);

                if (player.level() instanceof ServerLevel sl) {
                    double dashReach = state.giantMode() ? 15.5 : 8.5;
                    AABB dashBox = player.getBoundingBox().expandTowards(look.scale(dashReach)).inflate(state.giantMode() ? 3.5 : 2.0);
                    for (LivingEntity tgt : sl.getEntitiesOfClass(LivingEntity.class, dashBox, e -> e != player && e.isAlive() && UltraAcademyBridge.canHarm(player, e))) {
                        UltraProjectileEntity.applyUltraSkillDamage(sl, player, tgt, dmg);
                        tgt.push(look.x * 1.55, 0.55, look.z * 1.55);
                    }
                    sl.sendParticles(ParticleTypes.FLAME, eye.x, eye.y - 0.3, eye.z, 36, 0.6, 0.6, 0.6, 0.18);
                    sl.sendParticles(ParticleTypes.END_ROD, eye.x, eye.y - 0.3, eye.z, 22, 0.5, 0.5, 0.5, 0.15);
                }
                player.level().playSound(null, player.blockPosition(), ModSounds.specialFor(form), SoundSource.PLAYERS, 1.35f, 1.0f);
            }
            case NOVA_SHOCKWAVE -> {
                state.setShieldTicks(Math.max(state.shieldTicks(), 30));
                state.setAction(UltraPlayerState.ACTION_SHIELD, 20);
                if (player.level() instanceof ServerLevel sl) {
                    double novaR = state.giantMode() ? 16.0 : 9.0;
                    AABB novaBox = player.getBoundingBox().inflate(novaR);
                    for (Projectile proj : sl.getEntitiesOfClass(Projectile.class, novaBox, p -> p.getOwner() != player)) {
                        proj.discard();
                    }
                    for (LivingEntity tgt : sl.getEntitiesOfClass(LivingEntity.class, novaBox, e -> e != player && e.isAlive() && UltraAcademyBridge.canHarm(player, e))) {
                        UltraProjectileEntity.applyUltraSkillDamage(sl, player, tgt, dmg);
                        Vec3 away = tgt.position().subtract(player.position()).normalize();
                        tgt.push(away.x * 1.85, 0.68, away.z * 1.85);
                    }
                    sl.sendParticles(ParticleTypes.FLASH, player.getX(), player.getY() + 1.5 * scale, player.getZ(), 2, 0.2, 0.2, 0.2, 0);
                    sl.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.2 * scale, player.getZ(),
                            64, novaR * 0.35, 1.6, novaR * 0.35, 0.22);
                }
                player.level().playSound(null, player.blockPosition(), ModSounds.specialFor(form), SoundSource.PLAYERS, 1.5f, 1.0f);
            }
            case LIGHT_WING_FIELD -> {
                boolean noaAegis = "noa_aegis_field".equals(sp.id());
                double[] angles = {-8.5, 8.5};
                for (int i = 0; i < 2; i++) {
                    double sideOffset = (i == 0 ? -0.38 : 0.38) * scale;
                    spawnProjectile(player, arch, sp.coreColor(), sp.outerColor(), dmg * 0.62f, rad * 0.94f,
                            eye.add(look.scale(1.04 * scale)).add(right.scale(sideOffset)).add(0, 0.16 * scale, 0),
                            rotateHorizontal(look, angles[i]).scale(2.08), i == 0 ? -12f : 12f, 58);
                }
                state.setShieldTicks(Math.max(state.shieldTicks(), noaAegis ? 88 : 72));
                state.setAction(UltraPlayerState.ACTION_SPECIAL, 18);
                if (player.level() instanceof ServerLevel sl) {
                    double domainR = state.giantMode() ? 14.0 : 7.8;
                    AABB domainBox = player.getBoundingBox().inflate(domainR, 3.0, domainR);
                    for (Projectile proj : sl.getEntitiesOfClass(Projectile.class, domainBox, p -> p.getOwner() != player)) {
                        proj.setDeltaMovement(proj.getDeltaMovement().scale(-1.35));
                        proj.setOwner(player);
                        proj.hurtMarked = true;
                    }
                    for (LivingEntity tgt : sl.getEntitiesOfClass(LivingEntity.class, domainBox, e -> e != player && e.isAlive() && UltraAcademyBridge.canHarm(player, e))) {
                        UltraProjectileEntity.applyUltraSkillDamage(sl, player, tgt, dmg * 0.42f);
                        tgt.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, noaAegis ? 130 : 105, noaAegis ? 2 : 1));
                        tgt.addEffect(new MobEffectInstance(MobEffects.GLOWING, 140, 0));
                        Vec3 away = tgt.position().subtract(player.position());
                        if (away.lengthSqr() > 1e-4) {
                            away = away.normalize();
                            tgt.push(away.x * 1.05, 0.42, away.z * 1.05);
                        }
                    }
                    player.heal(player.getMaxHealth() * (noaAegis ? 0.16f : 0.11f));
                    sl.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.25 * scale, player.getZ(),
                            noaAegis ? 52 : 38, domainR * 0.32, 1.15, domainR * 0.32, 0.14);
                    sl.sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.05 * scale, player.getZ(),
                            noaAegis ? 30 : 20, domainR * 0.28, 0.95, domainR * 0.28, 0.08);
                }
                player.level().playSound(null, player.blockPosition(),
                        ModSounds.specialFor(form), SoundSource.PLAYERS, 1.35f, 1.0f);
            }
            case GALAXY_SHIELD_LANCE -> {
                Vec3 origin = eye.add(look.scale(1.16 * scale)).subtract(0, 0.10 * scale, 0);
                spawnProjectile(player, arch, sp.coreColor(), sp.outerColor(), dmg, rad,
                        origin, look.scale(2.48), 0f, 52);
                state.setShieldTicks(Math.max(state.shieldTicks(), 72));
                state.setAction(UltraPlayerState.ACTION_SPECIAL, 18);
                if (player.level() instanceof ServerLevel sl) {
                    double reflectR = state.giantMode() ? 11.0 : 5.4;
                    AABB reflectBox = player.getBoundingBox().inflate(reflectR, 3.0, reflectR);
                    for (Projectile proj : sl.getEntitiesOfClass(Projectile.class, reflectBox, p -> p.getOwner() != player)) {
                        proj.setDeltaMovement(proj.getDeltaMovement().scale(-1.50));
                        proj.setOwner(player);
                        proj.hurtMarked = true;
                    }
                    double thrustReach = state.giantMode() ? 13.5 : 6.8;
                    AABB thrustBox = player.getBoundingBox().expandTowards(look.scale(thrustReach)).inflate(2.0);
                    for (LivingEntity tgt : sl.getEntitiesOfClass(LivingEntity.class, thrustBox, e -> e != player && e.isAlive() && UltraAcademyBridge.canHarm(player, e))) {
                        UltraProjectileEntity.applyUltraSkillDamage(sl, player, tgt, dmg * 0.42f);
                        tgt.push(look.x * 1.30, 0.42, look.z * 1.30);
                        tgt.addEffect(new MobEffectInstance(MobEffects.GLOWING, 90, 0));
                    }
                    sl.sendParticles(ParticleTypes.END_ROD, origin.x, origin.y, origin.z,
                            28, 0.36, 0.36, 0.36, 0.18);
                    sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, origin.x, origin.y, origin.z,
                            14, 0.32, 0.32, 0.32, 0.08);
                }
                player.level().playSound(null, player.blockPosition(),
                        ModSounds.specialFor(form), SoundSource.PLAYERS, 1.35f, 1.0f);
            }
            case KNIGHT_SWORD_STORM -> {
                Vec3 dashVel = new Vec3(look.x * 2.05,
                        Math.max(-0.72, Math.min(0.58, look.y * 1.25 + 0.08)),
                        look.z * 2.05);
                player.setDeltaMovement(dashVel);
                player.hurtMarked = true;
                state.setShieldTicks(Math.max(state.shieldTicks(), 26));
                state.setAction(UltraPlayerState.ACTION_SPECIAL, 16);
                Vec3 origin = eye.add(look.scale(0.96 * scale)).subtract(0, 0.14 * scale, 0);
                spawnProjectile(player, arch, sp.coreColor(), sp.outerColor(), dmg * 0.58f, rad * 0.90f,
                        origin, look.scale(2.32), 0f, 38);
                if (player.level() instanceof ServerLevel sl) {
                    double cleaveReach = state.giantMode() ? 12.0 : 6.0;
                    AABB cleave = player.getBoundingBox().expandTowards(look.scale(cleaveReach)).inflate(2.1);
                    for (LivingEntity tgt : sl.getEntitiesOfClass(LivingEntity.class, cleave, e -> e != player && e.isAlive() && UltraAcademyBridge.canHarm(player, e))) {
                        for (int slash = 0; slash < 2; slash++) {
                            UltraProjectileEntity.applyUltraSkillDamage(sl, player, tgt, dmg * 0.30f);
                        }
                        tgt.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 1));
                        tgt.push(look.x * 0.85, 0.28, look.z * 0.85);
                    }
                    for (int arc = 0; arc < 3; arc++) {
                        Vec3 p = origin.add(look.scale(0.65 + arc * 0.70));
                        sl.sendParticles(ParticleTypes.SWEEP_ATTACK, p.x, p.y, p.z, 2, 0.42, 0.26, 0.42, 0.0);
                    }
                    sl.sendParticles(ParticleTypes.END_ROD, origin.x, origin.y, origin.z,
                            20, 0.34, 0.34, 0.34, 0.16);
                }
                player.level().playSound(null, player.blockPosition(),
                        ModSounds.specialFor(form), SoundSource.PLAYERS, 1.25f, 1.0f);
                player.level().playSound(null, player.blockPosition(),
                        ModSounds.MELEE_SLASH.get(), SoundSource.PLAYERS, 1.20f, 1.08f);
            }
        }

        state.setSpecialCd(UltraPlayerState.SPECIAL_MAX_CD);
        if (!player.isCreative()) {
            state.setEnergy(Math.max(10, state.energy() - sp.energyCost()));
        }
        UltraNetwork.syncToTrackingAndSelf(player);
    }

    private static void spawnProjectile(
            ServerPlayer owner,
            SpecialArchetype arch,
            int coreColor,
            int outerColor,
            float damage,
            float radius,
            Vec3 pos,
            Vec3 vel,
            float bankDeg,
            int maxLife
    ) {
        UltraProjectileEntity proj = new UltraProjectileEntity(ModEntities.ULTRA_PROJECTILE.get(), owner.level());
        proj.setPos(pos);
        proj.configure(owner, arch, coreColor, outerColor, damage, radius, vel, bankDeg, maxLife);
        owner.level().addFreshEntity(proj);
    }

    private static Vec3 rotateHorizontal(Vec3 v, double deg) {
        double rad = Math.toRadians(deg);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);
        return new Vec3(v.x * cos - v.z * sin, v.y, v.x * sin + v.z * cos).normalize();
    }

    /**
     * [Z] 键：若当前处于左键 QTE 连段衔接窗内，直接触发流派 QTE 派生终结技！
     * 若从常态直接按 [Z]，则发动流派重格斗并同步接入 QTE 连招生态。
     */
    public static void triggerMelee(ServerPlayer player) {
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        if (!state.isTransformed()) return;

        if (state.comboStage() >= 1 && state.comboWindowTicks() > 0) {
            triggerLeftClickQteCombo(player, true, player.isSprinting(), false);
            return;
        }
        if (state.meleeCd() > 0 && !player.isCreative()) return;

        UltraHeroSpec.UltraFormSpec form = state.activeForm();
        if (form == null) return;
        CombatStyle style = form.special().combatStyle();
        int cd = (style == CombatStyle.AGILE_BLADE) ? Math.max(7, UltraPlayerState.MELEE_MAX_CD - 5) : UltraPlayerState.MELEE_MAX_CD - 2;
        state.setMeleeCd(cd);

        // 从常态按 [Z] 直接打出重击起手并开启 QTE 第 2 段衔接窗！
        state.setQteState(2, UltraPlayerState.QTE_CHAIN_WINDOW_TICKS, false, false);
        triggerLeftClickQteCombo(player, false, player.isSprinting(), false);
    }

    public static void triggerShieldOrSpecial(ServerPlayer player) {
        var state = player.getData(UltraAttachments.PLAYER_STATE);
        if (!state.isTransformed()) return;
        if (state.shieldCd() > 0 && !player.isCreative()) return;

        UltraHeroSpec.UltraFormSpec form = state.activeForm();
        if (form == null) return;

        unfoldSphereForCombatIfNeeded(player, state, form);
        state.resetQteCombo();

        String heroId = state.heroId();
        String formId = form.id();
        boolean isSupremeReflect = ("tiga".equals(heroId) && "glitter".equals(formId))
                || ("zero".equals(heroId) && "ultimate".equals(formId));
        boolean isFlameHeal = "taro".equals(heroId) || ("orb".equals(heroId) && "burnmite".equals(formId));
        boolean isDarkDrain = "belial".equals(heroId);
        boolean isEarthQuake = "gaia".equals(heroId) || "titus".equals(heroId) || ("z".equals(heroId) && "beta_smash".equals(formId));
        boolean isDynaMiracle = "dyna".equals(heroId) && "miracle".equals(formId);
        boolean isDynaStrong = "dyna".equals(heroId) && "strong".equals(formId);
        boolean isAgulTide = "agul".equals(heroId);
        boolean isCosmosPurify = "cosmos".equals(heroId);
        boolean isCosmosAscended = isCosmosPurify && ("eclipse".equals(formId) || "future".equals(formId) || "legend".equals(formId));
        boolean isJusticeCrusher = "justice".equals(heroId) && "crusher".equals(formId);
        boolean isNexus = "nexus".equals(heroId);
        boolean isNoa = isNexus && "noa".equals(formId);
        boolean isNexusLightWing = isNexus && ("junis_blue".equals(formId) || "noa".equals(formId));
        boolean isMax = "max".equals(heroId);
        boolean isMaxGalaxy = isMax && "galaxy".equals(formId);
        boolean isHikari = "hikari".equals(heroId);
        boolean isHikariKnight = isHikari && "hikari".equals(formId);
        boolean isHunterKnight = isHikari && "hunter_knight".equals(formId);

        int shieldTicks = (isSupremeReflect || isDynaMiracle || isCosmosAscended) ? 75 : 55;
        if (isNoa) shieldTicks = 90;
        else if (isNexusLightWing) shieldTicks = 78;
        else if (isMaxGalaxy) shieldTicks = 75;
        else if (isHikariKnight) shieldTicks = 70;
        else if (isHunterKnight) shieldTicks = 60;
        state.setShieldTicks(shieldTicks);
        UltraBarrier.raise(player, UltraBarrier.poolFor(heroId, formId, form.maxHealthBonus()));
        state.setShieldCd(UltraPlayerState.SHIELD_MAX_CD);
        state.setAction(UltraPlayerState.ACTION_SHIELD, 20);
        if (!player.isCreative()) {
            state.setEnergy(Math.max(10, state.energy() - 35));
        }

        double radius = state.giantMode() ? 9.5 : 4.6;
        AABB domainBox = player.getBoundingBox().inflate(radius);

        for (Projectile proj : player.level().getEntitiesOfClass(Projectile.class, domainBox, p -> p.getOwner() != player)) {
            Vec3 back = proj.getDeltaMovement().scale(-1.65);
            proj.setDeltaMovement(back);
            proj.setOwner(player);
            proj.hurtMarked = true;
        }
        if (isSupremeReflect) {
            state.setEnergy(Math.min(UltraPlayerState.MAX_ENERGY, state.energy() + 140));
        } else if (isDynaMiracle) {
            state.setEnergy(Math.min(UltraPlayerState.MAX_ENERGY, state.energy() + 90));
        } else if (isNoa) {
            state.setEnergy(Math.min(UltraPlayerState.MAX_ENERGY, state.energy() + 120));
        } else if (isNexusLightWing) {
            state.setEnergy(Math.min(UltraPlayerState.MAX_ENERGY, state.energy() + 80));
        } else if (isNexus) {
            state.setEnergy(Math.min(UltraPlayerState.MAX_ENERGY, state.energy() + 55));
        } else if (isMaxGalaxy) {
            state.setEnergy(Math.min(UltraPlayerState.MAX_ENERGY, state.energy() + 75));
        } else if (isMax) {
            state.setEnergy(Math.min(UltraPlayerState.MAX_ENERGY, state.energy() + 50));
        } else if (isHikariKnight) {
            state.setEnergy(Math.min(UltraPlayerState.MAX_ENERGY, state.energy() + 55));
        } else if (isHunterKnight) {
            state.setEnergy(Math.min(UltraPlayerState.MAX_ENERGY, state.energy() + 35));
        } else if (isCosmosPurify) {
            state.setEnergy(Math.min(UltraPlayerState.MAX_ENERGY, state.energy() + 45));
        }
        if (isFlameHeal) {
            player.heal(player.getMaxHealth() * 0.25f);
        } else if (isHikariKnight) {
            player.heal(player.getMaxHealth() * 0.12f);
        } else if (isNoa) {
            player.heal(player.getMaxHealth() * 0.10f);
        }
        if (isMaxGalaxy) {
            player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 160, 1));
        } else if (isMax) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 100, 0));
        }

        List<LivingEntity> nearby = player.level().getEntitiesOfClass(LivingEntity.class, domainBox, e -> e != player && e.isAlive() && UltraAcademyBridge.canHarm(player, e));
        if (player.level() instanceof ServerLevel sl) {
            for (LivingEntity e : nearby) {
                Vec3 away = e.position().subtract(player.position()).normalize();
                double push = (isNoa || isHunterKnight) ? 1.65 : ((isHikariKnight || isMaxGalaxy) ? 1.50 : 1.35);
                e.push(away.x * push, 0.48, away.z * push);
                if (isFlameHeal) {
                    e.igniteForSeconds(5.0f);
                    UltraProjectileEntity.applyUltraSkillDamage(sl, player, e, state.giantMode() ? 32.0f : 20.0f);
                } else if (isDarkDrain) {
                    UltraProjectileEntity.applyUltraSkillDamage(sl, player, e, state.giantMode() ? 26.0f : 16.0f);
                    player.heal(8.0f);
                } else if (isEarthQuake) {
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 70, 2));
                    UltraProjectileEntity.applyUltraSkillDamage(sl, player, e, state.giantMode() ? 24.0f : 14.0f);
                } else if (isDynaStrong) {
                    e.push(away.x * 1.55, 0.58, away.z * 1.55);
                } else if (isAgulTide) {
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 85, 1));
                    UltraProjectileEntity.applyUltraSkillDamage(sl, player, e, state.giantMode() ? 22.0f : 12.0f);
                } else if (isCosmosPurify) {
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 95, 2));
                    e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 110, 0));
                    if (isCosmosAscended) {
                        UltraProjectileEntity.applyUltraSkillDamage(sl, player, e, state.giantMode() ? 34.0f : 22.0f);
                    }
                } else if (isJusticeCrusher) {
                    e.push(away.x * 1.75, 0.62, away.z * 1.75);
                    UltraProjectileEntity.applyUltraSkillDamage(sl, player, e, state.giantMode() ? 32.0f : 20.0f);
                } else if (isNoa) {
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 135, 3));
                    e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 160, 0));
                    e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 110, 1));
                    UltraProjectileEntity.applyUltraSkillDamage(sl, player, e, state.giantMode() ? 44.0f : 30.0f);
                } else if (isNexusLightWing) {
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 110, 2));
                    e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 135, 0));
                    UltraProjectileEntity.applyUltraSkillDamage(sl, player, e, state.giantMode() ? 34.0f : 24.0f);
                } else if (isNexus) {
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 85, 1));
                    e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 100, 0));
                } else if (isMaxGalaxy) {
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 95, 1));
                    e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 105, 0));
                    UltraProjectileEntity.applyUltraSkillDamage(sl, player, e, state.giantMode() ? 32.0f : 22.0f);
                } else if (isMax) {
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 75, 1));
                } else if (isHikariKnight) {
                    e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 90, 1));
                    e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 115, 0));
                    UltraProjectileEntity.applyUltraSkillDamage(sl, player, e, state.giantMode() ? 30.0f : 20.0f);
                } else if (isHunterKnight) {
                    e.addEffect(new MobEffectInstance(MobEffects.WITHER, 65, 1));
                    UltraProjectileEntity.applyUltraSkillDamage(sl, player, e, state.giantMode() ? 24.0f : 16.0f);
                }
            }
            if (isFlameHeal || isDarkDrain) {
                var pt = isFlameHeal ? ParticleTypes.FLAME : ParticleTypes.SOUL_FIRE_FLAME;
                sl.sendParticles(pt, player.getX(), player.getY() + 1.0 * player.getScale(), player.getZ(),
                        14, 1.1, 0.9, 1.1, 0.05);
            } else if (isAgulTide || isCosmosPurify) {
                sl.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.0 * player.getScale(), player.getZ(),
                        22, 1.2, 0.9, 1.2, 0.10);
                sl.sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.0 * player.getScale(), player.getZ(),
                        12, 0.9, 0.8, 0.9, 0.06);
            } else if (isNexus || isNoa) {
                sl.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.15 * player.getScale(), player.getZ(),
                        isNoa ? 40 : 26, 1.35, 1.05, 1.35, 0.11);
                sl.sendParticles(ParticleTypes.ENCHANT, player.getX(), player.getY() + 1.0 * player.getScale(), player.getZ(),
                        isNoa ? 24 : 15, 1.05, 0.85, 1.05, 0.07);
            } else if (isMax) {
                sl.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.05 * player.getScale(), player.getZ(),
                        isMaxGalaxy ? 30 : 18, 1.15, 0.85, 1.15, 0.10);
                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 1.0 * player.getScale(), player.getZ(),
                        isMaxGalaxy ? 20 : 10, 0.95, 0.75, 0.95, 0.06);
            } else if (isHikari) {
                sl.sendParticles(ParticleTypes.END_ROD, player.getX(), player.getY() + 1.05 * player.getScale(), player.getZ(),
                        isHikariKnight ? 28 : 18, 1.05, 0.85, 1.05, 0.10);
                sl.sendParticles(ParticleTypes.SWEEP_ATTACK, player.getX(), player.getY() + 1.05 * player.getScale(), player.getZ(),
                        isHikariKnight ? 4 : 2, 1.15, 0.55, 1.15, 0.0);
            }
        }

        player.level().playSound(null, player.blockPosition(), ModSounds.ULTRA_BARRIER.get(), SoundSource.PLAYERS, 1.25f, 1.0f);
        UltraNetwork.syncToTrackingAndSelf(player);
    }
}
