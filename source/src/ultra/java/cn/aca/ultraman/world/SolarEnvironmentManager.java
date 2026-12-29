package cn.aca.ultraman.world;

import cn.aca.ultraman.attachment.UltraAttachments;
import cn.aca.ultraman.attachment.UltraAttachments.UltraPlayerState;
import cn.aca.ultraman.network.UltraNetwork;
import cn.aca.ultraman.registry.ModBlocks;
import cn.aca.ultraman.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * V18.2 太阳系行星差异化重力与动态环境生态引擎（EX-01 ~ EX-05）：
 * 1. 行星差异化重力（基于 1.21.1 原生 Attributes.GRAVITY / FALL_DAMAGE_MULTIPLIER / SAFE_FALL_DISTANCE）：
 *    - 月球 (solar_moon): 0.16g（跳跃滞空 ~3.8x）
 *    - 金星 (solar_venus): 0.90g
 *    - 火星 (solar_mars): 0.38g（跳跃 ~2.4x）
 *    - 木卫二 (solar_europa): 0.13g
 *    - 泰坦土卫六 (solar_saturn_titan): 0.14g + 1.45 atm 浓密氮气终端速度气动缓降（vy >= -0.32）
 * 2. 五大行星生态交互与灾害防护（全程严守 100% 零玩家视角 yaw/pitch 篡改）：
 *    - 月球：零大气真空缺氧（卡罗穹顶 / TPC维生信标 / TPC维生模块 / 奥特变身免疫）+ 无大气衰减太阳光子充能增益；
 *    - 金星：垂直双层生态 —— 低层 Y < 155 为 460°C 浓硫酸高温腐蚀带；高层 Y >= 185 为温和宜居浮空科考带（零酸蚀）；
 *    - 火星：稀薄大气缺氧 + 周期性全球赤色沙尘暴（露天横向侧风推力，零锁视角）；
 *    - 木卫二：冰面极寒辐射 vs 冰下暗海（Y < 90）黑烟囱发光热泉暖流潮涌与夜视庇护；
 *    - 泰坦：浓密大气气动滑翔缓冲 + -179°C 液态甲烷海超低温冻伤。
 */
public final class SolarEnvironmentManager {
    public static final ResourceLocation PLANETARY_GRAVITY_MOD =
            ResourceLocation.fromNamespaceAndPath("aca_ultraman", "planetary_gravity");
    public static final ResourceLocation PLANETARY_FALL_MULT_MOD =
            ResourceLocation.fromNamespaceAndPath("aca_ultraman", "planetary_fall_mult");
    public static final ResourceLocation PLANETARY_SAFE_FALL_MOD =
            ResourceLocation.fromNamespaceAndPath("aca_ultraman", "planetary_safe_fall");

    /** 金星低层 460°C 硫酸腐蚀上限与高层温和浮空宜居带下限 */
    public static final double VENUS_ACID_HELL_CEILING_Y = 155.0;
    public static final double VENUS_HABITABLE_CLOUD_FLOOR_Y = 185.0;

    /** 维生信标保护半径（14 格）与首都穹顶基地保护半径（20 格） */
    public static final int LIFE_SUPPORT_BEACON_RADIUS = 14;
    public static final double CAPITAL_DOME_SAFE_RADIUS = 20.0;

    private static volatile Boolean forceMartianDustStormOverride = null;
    private static volatile Boolean forceKryptonFlareOverride = null;

    private SolarEnvironmentManager() {}

    /**
     * 查询指定维度的表面重力加速度倍率（相对地球 1.00g）。
     */
    public static float gravityRatioForDimension(ResourceKey<Level> dim) {
        if (dim == null) return 1.00f;
        if (dim.equals(UltraDimensions.SOLAR_MOON)) return 0.16f;
        if (dim.equals(UltraDimensions.SOLAR_VENUS)) return 0.90f;
        if (dim.equals(UltraDimensions.SOLAR_MARS)) return 0.38f;
        if (dim.equals(UltraDimensions.SOLAR_EUROPA)) return 0.13f;
        if (dim.equals(UltraDimensions.SOLAR_SATURN_TITAN)) return 0.14f;
        if (dim.equals(UltraDimensions.LAND_OF_LIGHT)) return 0.95f;
        if (dim.equals(UltraDimensions.PLANET_U40)) return 1.00f;
        if (dim.equals(UltraDimensions.PLANET_O50)) return 1.10f;
        if (dim.equals(UltraDimensions.MONSTER_GRAVEYARD)) return 0.78f;
        if (dim.equals(UltraDimensions.PLANET_NAMEK)) return 1.00f;
        if (dim.equals(UltraDimensions.PLANET_KRYPTON_DOOMSDAY)) return 1.65f;
        if (dim.equals(UltraDimensions.PLANET_PRISM_XMAS)) return 0.92f;
        if (dim.equals(UltraDimensions.PLANET_EMPERA_FORGE)) return 1.22f;
        if (dim.equals(UltraDimensions.PLANET_L77)) return 1.05f;
        if (dim.equals(UltraDimensions.PLANET_BABEL)) return 1.80f;
        if (dim.equals(UltraDimensions.DEEP_SPACE)) return 0.05f;
        return 1.00f;
    }

    /**
     * 为玩家或任意生物实体同步挂载当前所在星球维度的真实物理重力属性修正器。
     */
    public static void syncEntityPlanetaryGravity(LivingEntity entity) {
        if (entity == null || entity.level() == null) return;
        float gRatio = gravityRatioForDimension(entity.level().dimension());
        AttributeInstance gravInst = entity.getAttribute(Attributes.GRAVITY);
        AttributeInstance fallMultInst = entity.getAttribute(Attributes.FALL_DAMAGE_MULTIPLIER);
        AttributeInstance safeFallInst = entity.getAttribute(Attributes.SAFE_FALL_DISTANCE);

        if (Math.abs(gRatio - 1.00f) <= 0.005f) {
            if (gravInst != null && gravInst.hasModifier(PLANETARY_GRAVITY_MOD)) {
                gravInst.removeModifier(PLANETARY_GRAVITY_MOD);
            }
            if (fallMultInst != null && fallMultInst.hasModifier(PLANETARY_FALL_MULT_MOD)) {
                fallMultInst.removeModifier(PLANETARY_FALL_MULT_MOD);
            }
            if (safeFallInst != null && safeFallInst.hasModifier(PLANETARY_SAFE_FALL_MOD)) {
                safeFallInst.removeModifier(PLANETARY_SAFE_FALL_MOD);
            }
            return;
        }

        double expectedGravDelta = gRatio - 1.0;
        if (gravInst != null) {
            AttributeModifier existing = gravInst.getModifier(PLANETARY_GRAVITY_MOD);
            if (existing == null || Math.abs(existing.amount() - expectedGravDelta) > 1.0e-4) {
                gravInst.removeModifier(PLANETARY_GRAVITY_MOD);
                gravInst.addTransientModifier(new AttributeModifier(
                        PLANETARY_GRAVITY_MOD, expectedGravDelta, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            }
        }

        if (fallMultInst != null) {
            double fallDelta = Math.max(-0.92, gRatio - 1.0);
            AttributeModifier existing = fallMultInst.getModifier(PLANETARY_FALL_MULT_MOD);
            if (existing == null || Math.abs(existing.amount() - fallDelta) > 1.0e-4) {
                fallMultInst.removeModifier(PLANETARY_FALL_MULT_MOD);
                fallMultInst.addTransientModifier(new AttributeModifier(
                        PLANETARY_FALL_MULT_MOD, fallDelta, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
            }
        }

        if (safeFallInst != null) {
            double bonusSafeFall = gRatio < 1.0f ? Math.min(48.0, (1.0 / Math.max(0.08, gRatio) - 1.0) * 3.5) : 0.0;
            AttributeModifier existing = safeFallInst.getModifier(PLANETARY_SAFE_FALL_MOD);
            if (existing == null || Math.abs(existing.amount() - bonusSafeFall) > 1.0e-3) {
                safeFallInst.removeModifier(PLANETARY_SAFE_FALL_MOD);
                if (bonusSafeFall > 0.01) {
                    safeFallInst.addTransientModifier(new AttributeModifier(
                            PLANETARY_SAFE_FALL_MOD, bonusSafeFall, AttributeModifier.Operation.ADD_VALUE));
                }
            }
        }
    }

    /**
     * 判断火星当前是否处于周期性全球赤色沙尘暴（每 2400 ticks 周期爆发 600 ticks，支持自动化测试显式开关）。
     */
    public static boolean isMartianDustStormActive(Level level) {
        Boolean forced = forceMartianDustStormOverride;
        if (forced != null) {
            return forced;
        }
        if (level == null || !level.dimension().equals(UltraDimensions.SOLAR_MARS)) {
            return false;
        }
        long phase = Math.floorMod(level.getGameTime(), 2400L);
        return phase >= 1600L && phase < 2200L;
    }

    public static void setForceMartianDustStormForTest(Boolean override) {
        forceMartianDustStormOverride = override;
    }

    /**
     * 判断末日氪星当前是否处于 90s（1800 ticks）周期红巨星拉奥日冕热浪风暴预警或爆发阶段。
     */
    public static boolean isKryptonFlareWarning(Level level) {
        if (forceKryptonFlareOverride != null || level == null || !level.dimension().equals(UltraDimensions.PLANET_KRYPTON_DOOMSDAY)) {
            return false;
        }
        long phase = Math.floorMod(level.getGameTime(), 1800L);
        return phase >= 1200L && phase < 1360L;
    }

    public static boolean isKryptonFlareActive(Level level) {
        Boolean forced = forceKryptonFlareOverride;
        if (forced != null) return forced;
        if (level == null || !level.dimension().equals(UltraDimensions.PLANET_KRYPTON_DOOMSDAY)) {
            return false;
        }
        long phase = Math.floorMod(level.getGameTime(), 1800L);
        return phase >= 1360L && phase < 1620L;
    }

    public static void setForceKryptonFlareForTest(Boolean override) {
        forceKryptonFlareOverride = override;
    }

    /**
     * 检查人类玩家是否携带 TPC 全域维生护目模块或佩戴潜水头盔。
     */
    public static boolean hasPersonalEnviroGear(Player player) {
        if (player.getItemBySlot(EquipmentSlot.HEAD).is(Items.TURTLE_HELMET)) {
            return true;
        }
        if (player.getOffhandItem().is(ModItems.TPC_ENVIRO_REBREATHER.get())) {
            return true;
        }
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(ModItems.TPC_ENVIRO_REBREATHER.get())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 判断指定位置是否处于首都加压穹顶基地或玩家放置的「TPC 行星维生力场信标」护盾半径内。
     */
    public static boolean isInsideLifeSupportField(ServerLevel level, BlockPos pos) {
        ResourceKey<Level> dim = level.dimension();
        // 1. 首都北侧加压穹顶基地快速几何判定（坐标约 (0, Y, -14)，水平半径 <= 20m）
        if (PlanetLandmarkPlacer.isLandmarkBuilt(level, dim)) {
            double horizCapitalDome = Math.hypot(pos.getX(), pos.getZ() + 13.0);
            if (horizCapitalDome <= CAPITAL_DOME_SAFE_RADIUS) {
                if (!dim.equals(UltraDimensions.SOLAR_VENUS)
                        || Math.abs(pos.getY() - PlanetLandmarkPlacer.VENUS_FLOATING_STATION_DECK_Y) <= 14) {
                    return true;
                }
            }
        }

        // 2. 邻域 14 格内是否存在激活的 SOLAR_LIFE_SUPPORT_BEACON 方块（每格快速扫描仅在需要伤害判定时调用）
        int r = LIFE_SUPPORT_BEACON_RADIUS;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx += 1) {
            for (int dz = -r; dz <= r; dz += 1) {
                if (dx * dx + dz * dz > r * r) continue;
                for (int dy = -6; dy <= 6; dy++) {
                    m.set(pos.getX() + dx, pos.getY() + dy, pos.getZ() + dz);
                    if (level.hasChunk(m.getX() >> 4, m.getZ() >> 4)
                            && level.getBlockState(m).is(ModBlocks.SOLAR_LIFE_SUPPORT_BEACON.get())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    public static boolean isFireResistantUltraForm(UltraPlayerState state) {
        if (!state.isTransformed()) return false;
        String h = state.heroId();
        String f = state.formId();
        return "mebius".equals(h)
                || "taro".equals(h)
                || ("orb".equals(h) && "burnmite".equals(f))
                || ("z".equals(h) && "beta_smash".equals(f))
                || ("tiga".equals(h) && ("power".equals(f) || "glitter".equals(f)));
    }

    /**
     * 服务端每 tick 驱动玩家的太阳系重力同步与五大行星生态交互（在人类态与奥特曼变身态均生效）。
     */
    public static void tickPlayerSolarEnvironment(ServerPlayer player) {
        syncEntityPlanetaryGravity(player);

        if (!(player.level() instanceof ServerLevel level)) return;
        ResourceKey<Level> dim = level.dimension();

        var state = player.getData(UltraAttachments.PLAYER_STATE);
        boolean transformed = state.isTransformed();
        boolean creativeLike = player.isCreative() || player.isSpectator();

        // 远星与既有奥特星生态处理（全程零玩家视角篡改）
        if (dim.equals(UltraDimensions.PLANET_KRYPTON_DOOMSDAY)) {
            if (isKryptonFlareWarning(level) && player.tickCount % 40 == 0) {
                player.displayClientMessage(Component.literal(
                        "§c[红巨星拉奥耀斑预警] 日冕热浪即将席卷氪星！请进入坎多蓝盾穹顶或掩体"), true);
            }
            if (isKryptonFlareActive(level)) {
                BlockPos eyePos = BlockPos.containing(player.getEyePosition());
                boolean exposed = level.canSeeSky(eyePos)
                        && !isInsideLifeSupportField(level, player.blockPosition())
                        && !state.travelSphere();
                if (exposed) {
                    if (player.tickCount % 6 == 0) {
                        level.sendParticles(ParticleTypes.FLAME,
                                player.getX(), player.getY() + 1.5, player.getZ(),
                                4, 2.0, 1.2, 2.0, 0.04);
                    }
                    if (!creativeLike && player.tickCount % 25 == 0) {
                        if (transformed) {
                            if (state.shieldTicks() <= 0 && !isFireResistantUltraForm(state) && state.energy() > 40) {
                                state.setEnergy(state.energy() - 6);
                                UltraNetwork.syncToTrackingAndSelf(player);
                            }
                        } else {
                            player.hurt(level.damageSources().hotFloor(), 1.5f);
                            player.displayClientMessage(Component.literal(
                                    "§6[拉奥日冕热浪风暴] 1.65g 地表高温灼烧中！坎多水晶穹顶可完全免疫"), true);
                        }
                    }
                }
            }
            return;
        }
        if (dim.equals(UltraDimensions.PLANET_NAMEK)) {
            if (transformed && player.tickCount % 20 == 0 && state.energy() < UltraPlayerState.MAX_ENERGY) {
                state.setEnergy(Math.min(UltraPlayerState.MAX_ENERGY, state.energy() + 3));
                UltraNetwork.syncToTrackingAndSelf(player);
            }
            return;
        }
        if (dim.equals(UltraDimensions.PLANET_PRISM_XMAS)) {
            if (player.tickCount % 16 == 0) {
                level.sendParticles(ParticleTypes.END_ROD,
                        player.getX(), player.getY() + 1.6, player.getZ(),
                        2, 3.0, 1.5, 3.0, 0.01);
            }
            if (transformed && player.tickCount % 30 == 0 && state.energy() < UltraPlayerState.MAX_ENERGY) {
                state.setEnergy(Math.min(UltraPlayerState.MAX_ENERGY, state.energy() + 2));
                UltraNetwork.syncToTrackingAndSelf(player);
            }
            return;
        }
        if (dim.equals(UltraDimensions.PLANET_EMPERA_FORGE)) {
            if (player.tickCount % 14 == 0) {
                level.sendParticles(ParticleTypes.ASH,
                        player.getX(), player.getY() + 1.8, player.getZ(),
                        3, 3.0, 1.5, 3.0, 0.02);
            }
            if (!transformed && !creativeLike && !state.travelSphere()
                    && !hasPersonalEnviroGear(player) && !isInsideLifeSupportField(level, player.blockPosition())) {
                if (player.tickCount % 40 == 0) {
                    player.hurt(level.damageSources().hotFloor(), 1.0f);
                    player.displayClientMessage(Component.literal("§c[安培拉熔岩星灼热] 请保持移动或进入信标护盾"), true);
                }
            }
            return;
        }
        if (dim.equals(UltraDimensions.PLANET_O50)) {
            if (!transformed && !creativeLike && !state.travelSphere()
                    && level.canSeeSky(BlockPos.containing(player.getEyePosition()))
                    && !isInsideLifeSupportField(level, player.blockPosition())) {
                player.setTicksFrozen(Math.min(player.getTicksRequiredToFreeze(), player.getTicksFrozen() + 1));
            }
            return;
        }
        if (dim.equals(UltraDimensions.MONSTER_GRAVEYARD)) {
            if (player.tickCount % 18 == 0) {
                level.sendParticles(ParticleTypes.ASH,
                        player.getX(), player.getY() + 1.5, player.getZ(),
                        3, 3.5, 1.5, 3.5, 0.01);
            }
            return;
        }

        if (!UltraDimensions.isSolarSystemDimension(dim)) return;

        // 1. EX-05 泰坦 1.45 atm 浓密氮气终端速度气动缓降（非超级红球俯冲时，任何下落自动受浓密大气托举缓冲）
        if (dim.equals(UltraDimensions.SOLAR_SATURN_TITAN) && !state.travelSphere() && !player.onGround()) {
            Vec3 vel = player.getDeltaMovement();
            if (vel.y < -0.32) {
                player.setDeltaMovement(vel.x * 0.98, Math.max(vel.y * 0.82, -0.32), vel.z * 0.98);
                player.hurtMarked = true;
                player.fallDistance = 0.0f;
            }
        }

        // 2. EX-01 月球：真空缺氧（未防护人类态）+ 无大气衰减太阳光子能量回复（奥特曼态）
        if (dim.equals(UltraDimensions.SOLAR_MOON)) {
            if (transformed) {
                if (player.tickCount % 20 == 0 && state.energy() < UltraPlayerState.MAX_ENERGY) {
                    state.setEnergy(Math.min(UltraPlayerState.MAX_ENERGY, state.energy() + 4));
                    UltraNetwork.syncToTrackingAndSelf(player);
                }
            } else if (!creativeLike) {
                applyVacuumHypoxiaIfUnprotected(player, level, "§b[月面真空警报] 零大气环境缺氧中！请进入卡罗穹顶基地或携带TPC维生模块");
            }
            return;
        }

        // 3. EX-02 金星：垂直双层生态（Y < 155 460°C 硫酸地狱 vs Y >= 185 温和宜居气溶胶浮空带）
        if (dim.equals(UltraDimensions.SOLAR_VENUS)) {
            double y = player.getY();
            if (y >= VENUS_HABITABLE_CLOUD_FLOOR_Y) {
                // 高空温和浮空带：1 atm 宜居温度，零酸蚀，缓慢清除残留火焰
                if (player.isOnFire()) player.clearFire();
                return;
            }
            if (y < VENUS_ACID_HELL_CEILING_Y) {
                if (transformed) {
                    if (!creativeLike && state.shieldTicks() <= 0 && !state.travelSphere() && !isFireResistantUltraForm(state)) {
                        if (player.tickCount % 20 == 0 && state.energy() > 60) {
                            state.setEnergy(state.energy() - 12);
                            UltraNetwork.syncToTrackingAndSelf(player);
                        }
                    }
                } else if (!creativeLike && !hasPersonalEnviroGear(player) && !isInsideLifeSupportField(level, player.blockPosition())) {
                    if (player.tickCount % 30 == 0) {
                        player.hurt(level.damageSources().hotFloor(), 2.0f);
                        corrodeEquippedArmor(player);
                        player.displayClientMessage(Component.literal(
                                "§6[金星地表 460°C 浓硫酸警报] 护甲与生命正受高温酸雨腐蚀！请升入 Y≥185 浮空科考带"), true);
                    }
                }
            }
            return;
        }

        // 4. EX-03 火星：周期性全球赤色沙尘暴（露天横向侧风推力，100% 零视角篡改）+ 未防护人类稀薄大气缺氧
        if (dim.equals(UltraDimensions.SOLAR_MARS)) {
            if (isMartianDustStormActive(level)) {
                BlockPos eyePos = BlockPos.containing(player.getEyePosition());
                if (level.canSeeSky(eyePos) && !state.travelSphere() && !isInsideLifeSupportField(level, player.blockPosition())) {
                    double windScale = state.giantMode() ? 0.010 : 0.024;
                    Vec3 v = player.getDeltaMovement();
                    player.setDeltaMovement(v.x + windScale, v.y, v.z + windScale * 0.35);
                    player.hurtMarked = true;
                    if (player.tickCount % 8 == 0) {
                        level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE,
                                player.getX() - 2.5, player.getY() + 1.2, player.getZ(),
                                3, 2.2, 1.0, 2.2, 0.03);
                    }
                }
            }
            if (!transformed && !creativeLike) {
                applyVacuumHypoxiaIfUnprotected(player, level, "§c[火星稀薄CO2警报] 氧气不足！请进入火星植物园穹顶或携带TPC维生模块");
            }
            return;
        }

        // 5. EX-04 木卫二欧罗巴：Y < 90 冰下暗海黑烟囱热泉潮涌/夜视庇护 vs Y >= 90 冰面极寒辐射
        if (dim.equals(UltraDimensions.SOLAR_EUROPA)) {
            if (player.getY() < 90.0 && player.isInWaterOrBubble()) {
                if (player.tickCount % 20 == 0 && isNearHydrothermalVent(level, player.blockPosition(), 9)) {
                    player.setTicksFrozen(0);
                    player.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, 220, 0, true, false));
                    player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, true, false));
                }
            } else if (!transformed && !creativeLike) {
                if (!hasPersonalEnviroGear(player) && !isInsideLifeSupportField(level, player.blockPosition())) {
                    player.setTicksFrozen(Math.min(player.getTicksRequiredToFreeze() + 40, player.getTicksFrozen() + 3));
                    applyVacuumHypoxiaIfUnprotected(player, level, "§b[木卫二极寒辐射警报] 冰壳表面极寒缺氧！请潜入热泉或进入科考穹顶");
                }
            }
            return;
        }

        // 6. EX-05 泰坦土卫六：浸入 Y <= 65 的 -179°C 液态甲烷海时对未防护人类施加超低温冻伤
        if (dim.equals(UltraDimensions.SOLAR_SATURN_TITAN)) {
            if (!transformed && !creativeLike && player.isInWaterOrBubble() && player.getY() <= 65.5) {
                if (!hasPersonalEnviroGear(player) && !isInsideLifeSupportField(level, player.blockPosition())) {
                    player.setTicksFrozen(Math.min(player.getTicksRequiredToFreeze() + 40, player.getTicksFrozen() + 5));
                    if (player.tickCount % 30 == 0) {
                        player.hurt(level.damageSources().freeze(), 1.5f);
                        player.displayClientMessage(Component.literal("§3[泰坦 -179°C 液态甲烷警报] 超低温烃海急速冻伤中！"), true);
                    }
                }
            }
        }
    }

    private static void applyVacuumHypoxiaIfUnprotected(ServerPlayer player, ServerLevel level, String warningMsg) {
        if (hasPersonalEnviroGear(player) || isInsideLifeSupportField(level, player.blockPosition())) {
            if (player.getAirSupply() < player.getMaxAirSupply()) {
                player.setAirSupply(Math.min(player.getMaxAirSupply(), player.getAirSupply() + 4));
            }
            return;
        }
        int nextAir = Math.max(-20, player.getAirSupply() - 2);
        player.setAirSupply(nextAir);
        if (nextAir <= -18) {
            player.setAirSupply(0);
            player.hurt(level.damageSources().drown(), 1.5f);
            player.displayClientMessage(Component.literal(warningMsg), true);
        } else if (player.tickCount % 40 == 0) {
            player.displayClientMessage(Component.literal(warningMsg), true);
        }
    }

    private static void corrodeEquippedArmor(ServerPlayer player) {
        for (EquipmentSlot slot : new EquipmentSlot[]{
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
        }) {
            ItemStack armor = player.getItemBySlot(slot);
            if (!armor.isEmpty() && armor.isDamageableItem()) {
                armor.hurtAndBreak(1, player, slot);
            }
        }
    }

    public static boolean isNearHydrothermalVent(ServerLevel level, BlockPos center, int radius) {
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int dx = -radius; dx <= radius; dx += 2) {
            for (int dz = -radius; dz <= radius; dz += 2) {
                for (int dy = -6; dy <= 6; dy += 2) {
                    m.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    if (!level.hasChunk(m.getX() >> 4, m.getZ() >> 4)) continue;
                    BlockState bs = level.getBlockState(m);
                    if (bs.is(Blocks.MAGMA_BLOCK) || bs.is(ModBlocks.EUROPA_BIOLUM_CORAL.get())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
