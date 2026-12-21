package cn.aca.ultraman.item;

import cn.aca.ultraman.attachment.UltraAttachments;
import cn.aca.ultraman.attachment.UltraAttachments.UltraPlayerState;
import cn.aca.ultraman.entity.UltraProjectileEntity;
import cn.aca.ultraman.entity.kaiju.KaijuEntity;
import cn.aca.ultraman.network.UltraNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import cn.aca.ultraman.registry.ModSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * V18.2 太阳系五大行星环境特产与 TPC 维生模块（EX-01 ~ EX-05 / SP-10 ~ SP-14）：
 * 1. HELIUM3_SAND (月球氦-3月壤晶砂)：核聚变充能 +900 光之能量，或赋予人类态机动冲刺；
 * 2. VENUS_SULFUR (金星浓硫酸晶球)：释放 6.5m 高温硫酸破甲冲击，对怪兽与敌对生物施加腐蚀伤害与虚弱；
 * 3. MARS_HEMATITE (火星赤铁星核)：激发刚力重甲共振（力量 II + 抗性提升 I，持续 25 秒）；
 * 4. EUROPA_LUCIFERIN (欧罗巴生物冷光素)：赋予冰下深海夜视、水下呼吸与潮涌核心增益（持续 90 秒）；
 * 5. TITAN_HYDROCARBON (泰坦超低温重烃燃料电池)：25600 ticks 超级燃料 + 超级红球超光速聚能 (+1200 能量 & 直升 3 档)；
 * 6. TPC_REBREATHER (TPC 全域行星维生护目模块)：置入快捷栏/副手/背包即可被动抵御月球真空、金星酸雨高温、火星沙暴缺氧与木卫二/泰坦极寒。
 */
public class SolarSpecialtyItem extends Item {
    public enum Kind {
        HELIUM3_SAND,
        VENUS_SULFUR,
        MARS_HEMATITE,
        EUROPA_LUCIFERIN,
        TITAN_HYDROCARBON,
        TPC_REBREATHER
    }

    private final Kind kind;

    public SolarSpecialtyItem(Kind kind, Properties properties) {
        super(kind == Kind.TPC_REBREATHER ? properties.stacksTo(1) : properties);
        this.kind = kind;
    }

    public Kind kind() {
        return kind;
    }

    @Override
    public int getBurnTime(ItemStack itemStack, @Nullable RecipeType<?> recipeType) {
        if (kind == Kind.TITAN_HYDROCARBON) {
            return 25600;
        }
        if (kind == Kind.HELIUM3_SAND) {
            return 6400;
        }
        return super.getBurnTime(itemStack, recipeType);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (kind == Kind.TPC_REBREATHER) {
            if (!level.isClientSide) {
                player.displayClientMessage(Component.literal(
                        "§b[TPC 行星维生模块在线] §f已自动维持氧气循环、460°C 耐酸隔热与超低温防护"), true);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        if (!level.isClientSide && player instanceof ServerPlayer sp && level instanceof ServerLevel sl) {
            var state = sp.getData(UltraAttachments.PLAYER_STATE);
            switch (kind) {
                case HELIUM3_SAND -> {
                    if (state.isTransformed()) {
                        state.setEnergy(Math.min(UltraPlayerState.MAX_ENERGY, state.energy() + 900));
                        UltraNetwork.syncToTrackingAndSelf(sp);
                        sp.displayClientMessage(Component.literal("§b★ 氦-3聚变脉冲注入！彩色计时器能量回复 +900"), true);
                    } else {
                        sp.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 400, 1));
                        sp.addEffect(new MobEffectInstance(MobEffects.JUMP, 400, 1));
                        sp.displayClientMessage(Component.literal("§b★ 氦-3推进脉冲已激活机动强化"), true);
                    }
                    sl.sendParticles(ParticleTypes.END_ROD, sp.getX(), sp.getY() + 1.1, sp.getZ(), 24, 0.5, 0.7, 0.5, 0.12);
                    sl.playSound(null, sp.blockPosition(), ModSounds.SOLAR_CRYSTAL.get(), SoundSource.PLAYERS, 1.0f, 1.0f);
                }
                case VENUS_SULFUR -> {
                    List<LivingEntity> targets = sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(6.5),
                            e -> e != sp && e.isAlive() && (e instanceof KaijuEntity || e instanceof Enemy));
                    for (LivingEntity tgt : targets) {
                        UltraProjectileEntity.applyUltraSkillDamage(sl, sp, tgt, 18.0f);
                        tgt.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 240, 1));
                        tgt.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 160, 0));
                    }
                    sl.sendParticles(ParticleTypes.LAVA, sp.getX(), sp.getY() + 1.0, sp.getZ(), 22, 1.8, 0.5, 1.8, 0.08);
                    sl.playSound(null, sp.blockPosition(), ModSounds.SPECIAL_FIREBALL.get(), SoundSource.PLAYERS, 1.0f, 1.0f);
                    sp.displayClientMessage(Component.literal("§6★ 金星浓硫酸破甲雾释放！（命中敌对目标：" + targets.size() + "）"), true);
                }
                case MARS_HEMATITE -> {
                    sp.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 500, 1));
                    sp.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 500, 0));
                    sl.sendParticles(ParticleTypes.FLAME, sp.getX(), sp.getY() + 1.0, sp.getZ(), 24, 0.6, 0.8, 0.6, 0.06);
                    sl.playSound(null, sp.blockPosition(), ModSounds.MELEE_PUNCH.get(), SoundSource.PLAYERS, 0.9f, 1.0f);
                    sp.displayClientMessage(Component.literal("§c★ 火星赤铁星核共振！近战刚力与重甲减伤已强化（25s）"), true);
                }
                case EUROPA_LUCIFERIN -> {
                    sp.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 1800, 0));
                    sp.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 1800, 0));
                    sp.addEffect(new MobEffectInstance(MobEffects.CONDUIT_POWER, 1800, 0));
                    sp.setTicksFrozen(0);
                    sl.sendParticles(ParticleTypes.GLOW, sp.getX(), sp.getY() + 1.1, sp.getZ(), 28, 0.6, 0.8, 0.6, 0.08);
                    sl.playSound(null, sp.blockPosition(), ModSounds.ENERGY_RECHARGE.get(), SoundSource.PLAYERS, 1.0f, 1.0f);
                    sp.displayClientMessage(Component.literal("§3★ 欧罗巴生物冷光素激活！已获得冰下暗海夜视与水下潮涌视野（90s）"), true);
                }
                case TITAN_HYDROCARBON -> {
                    if (state.isTransformed()) {
                        state.setEnergy(Math.min(UltraPlayerState.MAX_ENERGY, state.energy() + 1200));
                        state.setSpaceSpeedGear(3);
                        UltraNetwork.syncToTrackingAndSelf(sp);
                        sp.displayClientMessage(Component.literal("§6★ 泰坦重烃超低温推进剂注入！能量 +1200 并直挂 3 档超光速推进"), true);
                    } else {
                        sp.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 1200, 0));
                        sp.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 600, 0));
                        sp.displayClientMessage(Component.literal("§6★ 泰坦重烃推进电池已激发气动缓降与恒温护盾"), true);
                    }
                    sl.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, sp.getX(), sp.getY() + 1.0, sp.getZ(), 26, 0.6, 0.7, 0.6, 0.09);
                    sl.playSound(null, sp.blockPosition(), ModSounds.SPECIAL_DARK_VOLLEY.get(), SoundSource.PLAYERS, 0.95f, 1.0f);
                }
                default -> {}
            }

            if (!sp.isCreative()) {
                stack.shrink(1);
            }
            sp.getCooldowns().addCooldown(this, 20);
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        switch (kind) {
            case HELIUM3_SAND -> {
                tooltip.add(Component.literal("月球静海与极地冰坑特产 · 清洁聚变同位素").withStyle(ChatFormatting.AQUA));
                tooltip.add(Component.literal("右键：立即为奥特彩色计时器注入 +900 聚变光能").withStyle(ChatFormatting.GRAY));
            }
            case VENUS_SULFUR -> {
                tooltip.add(Component.literal("金星 460°C 火山口凝华特产 · 高腐蚀破甲晶核").withStyle(ChatFormatting.GOLD));
                tooltip.add(Component.literal("右键：向四周释放 6.5m 浓硫酸等离子破甲冲击").withStyle(ChatFormatting.GRAY));
            }
            case MARS_HEMATITE -> {
                tooltip.add(Component.literal("火星水手号大裂谷深层特产 · 高密度赤铁星核").withStyle(ChatFormatting.RED));
                tooltip.add(Component.literal("右键：激发 25 秒刚力重甲增幅（力量 II + 抗性 I）").withStyle(ChatFormatting.GRAY));
            }
            case EUROPA_LUCIFERIN -> {
                tooltip.add(Component.literal("木卫二冰下暗海黑烟囱热泉特产 · 深海发光催化剂").withStyle(ChatFormatting.DARK_AQUA));
                tooltip.add(Component.literal("右键：获得 90 秒冰下深海夜视、水下呼吸与潮涌视野").withStyle(ChatFormatting.GRAY));
            }
            case TITAN_HYDROCARBON -> {
                tooltip.add(Component.literal("土卫六泰坦液态甲烷海特产 · 超高能重烃燃料电池").withStyle(ChatFormatting.GOLD));
                tooltip.add(Component.literal("右键：回复 +1200 航行能量并直挂超级红球 3 档推进（亦可熔炼 128 件物品）").withStyle(ChatFormatting.GRAY));
            }
            case TPC_REBREATHER -> {
                tooltip.add(Component.literal("TPC 宇宙开发局制式维生装备 · 携带即被动生效").withStyle(ChatFormatting.AQUA));
                tooltip.add(Component.literal("提供月球/火星供氧、金星 460°C 耐酸隔热及木卫二/泰坦超低温防护").withStyle(ChatFormatting.GRAY));
            }
        }
    }
}
