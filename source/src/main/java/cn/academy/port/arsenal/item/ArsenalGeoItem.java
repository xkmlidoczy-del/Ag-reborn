package cn.academy.port.arsenal.item;

import cn.academy.port.arsenal.ArsenalBalanceCap;
import cn.academy.port.arsenal.ArsenalRenderBridge;
import cn.academy.port.arsenal.ArsenalSpec;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.SingletonGeoAnimatable;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

public class ArsenalGeoItem extends Item implements GeoItem {
    private static final Set<String> SHIELD_GUARD_IDS = Set.of(
            "riot_shield", "funny_shield", "vibranium_shield", "sage_mirror", "lightsaber", "hf_katana"
    );
    private static final Set<String> MINING_TOOL_IDS = Set.of(
            "sonic_pick", "plasma_drill", "laser_multitool", "phase_deconstructor", "hf_saw", "midas_pick", "red_crowbar"
    );
    private static final Set<String> MELEE_WEAPON_IDS = Set.of(
            "sonic_pick", "plasma_drill", "laser_multitool", "phase_deconstructor", "hf_saw",
            "arc_baton", "kihara_gauntlet", "hf_katana", "phase_cleaver", "riot_shield",
            "midas_pick", "gale_sickle", "shichiten_blade", "blasting_rod", "ascalon_sword",
            "frying_pan", "rubber_chicken", "red_brick", "eng_wrench", "red_crowbar",
            "funny_shield", "lightsaber", "zanpakuto", "chaos_blades", "master_sword",
            "vibranium_shield", "rebellion_sword", "psi_blades", "mjolnir", "dark_moon_gs",
            "hiraishin_kunai", "excalibur"
    );
    private static final java.util.Map<String, Integer> MULTI_MODE_COUNTS = java.util.Map.ofEntries(
            java.util.Map.entry("plasma_drill", 2),
            java.util.Map.entry("laser_multitool", 3),
            java.util.Map.entry("agr_beam", 3),
            java.util.Map.entry("holo_builder", 3),
            java.util.Map.entry("spatial_case", 4),
            java.util.Map.entry("rune_stylus", 3),
            java.util.Map.entry("alchemy_architect", 2),
            java.util.Map.entry("original_grimoire", 3),
            java.util.Map.entry("alchemy_watch", 3),
            java.util.Map.entry("dragon_radar", 3),
            java.util.Map.entry("shinobi_arm", 3),
            java.util.Map.entry("lightsaber", 4),
            java.util.Map.entry("elder_wand", 4),
            java.util.Map.entry("gate_of_babylon", 2),
            java.util.Map.entry("dark_moon_gs", 2),
            java.util.Map.entry("excalibur", 2)
    );

    private final AnimatableInstanceCache geoCache = GeckoLibUtil.createInstanceCache(this);
    private final ArsenalSpec spec;

    public ArsenalGeoItem(Properties props, ArsenalSpec spec) {
        super(configureProperties(props, spec));
        this.spec = spec;
        SingletonGeoAnimatable.registerSyncedAnimatable(this);
    }

    private static Properties configureProperties(Properties props, ArsenalSpec spec) {
        if (spec.kind() == ArsenalSpec.Kind.MATERIAL) {
            return props.stacksTo(64);
        }
        if (spec.id().equals("body_crystal") || spec.id().equals("nitrogen_bomb")
                || spec.id().equals("flame_rune_card") || spec.id().equals("holy_chalice")
                || spec.id().equals("herb_spray") || spec.id().equals("senzu_pouch")
                || spec.id().equals("capture_ball")) {
            return props.stacksTo(16);
        }
        Properties p = props.stacksTo(1);
        if (spec.baseDamage() > 20.0 && MELEE_WEAPON_IDS.contains(spec.id())) {
            double melee = Math.min(ArsenalBalanceCap.tierDamageCap(spec.tier()), Math.max(4.0, spec.baseDamage() * 0.65));
            p = p.attributes(ItemAttributeModifiers.builder()
                    .add(Attributes.ATTACK_DAMAGE, new AttributeModifier(
                            ResourceLocation.fromNamespaceAndPath("academy", "arsenal_atk_" + spec.id()),
                            melee, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                    .add(Attributes.ATTACK_SPEED, new AttributeModifier(
                            ResourceLocation.fromNamespaceAndPath("academy", "arsenal_spd_" + spec.id()),
                            -2.0, AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.MAINHAND)
                    .build());
        }
        return p;
    }

    public ArsenalSpec spec() {
        return spec;
    }

    public static int getMode(ItemStack stack, int modulo) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        if (cd == null) return 0;
        return Math.floorMod(cd.copyTag().getInt("ArsenalMode"), Math.max(1, modulo));
    }

    public static int cycleMode(ItemStack stack, int modulo) {
        CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
        CompoundTag tag = cd == null ? new CompoundTag() : cd.copyTag();
        int next = Math.floorMod(tag.getInt("ArsenalMode") + 1, Math.max(1, modulo));
        tag.putInt("ArsenalMode", next);
        stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return next;
    }

    /** Returns concise localized tactical mode telemetry for HUD Weapon-Mode Strip, 100% aligned with actual item logic. */
    public static String getActiveModeSummary(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !(stack.getItem() instanceof ArsenalGeoItem gi)) return "";
        String id = gi.spec.id();
        Integer count = MULTI_MODE_COUNTS.get(id);
        if (count == null || count <= 1) return "";
        int m = getMode(stack, count);
        String label = switch (id) {
            case "plasma_drill" -> m == 0 ? "1×1 精密" : "3×3 掘进";
            case "laser_multitool" -> switch (m) { case 0 -> "1×1 熔掘"; case 1 -> "3×3 熔掘"; default -> "5×5 熔掘"; };
            case "agr_beam" -> switch (m) { case 0 -> "收割补种"; case 1 -> "5×5 耕地"; default -> "生态催熟"; };
            case "holo_builder" -> switch (m) { case 0 -> "5×3 墙体"; case 1 -> "5×5 地板"; default -> "5格空心柱"; };
            case "spatial_case" -> "量子舱 P" + (m + 1) + "/4";
            case "rune_stylus" -> switch (m) { case 0 -> "照明符印"; case 1 -> "弹跳升空"; default -> "迟缓泥沼"; };
            case "alchemy_architect" -> m == 0 ? "哥特石柱" : "石砖置换";
            case "original_grimoire" -> switch (m) { case 0 -> "圣乔治光柱"; case 1 -> "红莲猎魔焰"; default -> "星辰大圣堂"; };
            case "alchemy_watch" -> switch (m) { case 0 -> "掩体石墙"; case 1 -> "前伸石桥"; default -> "破阵地刺"; };
            case "dragon_radar" -> switch (m) { case 0 -> "32m 近距"; case 1 -> "64m 中距"; default -> "120m 广域"; };
            case "shinobi_arm" -> switch (m) { case 0 -> "忍具飞索"; case 1 -> "机关铁伞"; default -> "吹火爆炎"; };
            case "lightsaber" -> {
                CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
                boolean lit = cd == null || !cd.copyTag().contains("ArsenalIgnited") || cd.copyTag().getBoolean("ArsenalIgnited");
                String col = switch (m) { case 0 -> "天行湛蓝"; case 1 -> "绝地翠绿"; case 2 -> "温杜紫晶"; default -> "圣殿耀金"; };
                yield col + (lit ? " · 展开" : " · 收束");
            }
            case "elder_wand" -> switch (m) { case 0 -> "荧光闪烁"; case 1 -> "除你武器"; case 2 -> "幻影移形"; default -> "呼神护卫"; };
            case "gate_of_babylon" -> m == 0 ? "王律齐射" : "黄金宝库";
            case "dark_moon_gs" -> m == 0 ? "寒月附魔" : "月光剑波";
            case "excalibur" -> m == 0 ? "黄金剑气" : "誓约光炮";
            default -> "模式 " + (m + 1) + "/" + count;
        };
        return "[" + (m + 1) + "/" + count + "] " + label;
    }

    @Override
    public float getDestroySpeed(ItemStack stack, BlockState state) {
        String id = spec.id();
        if (!MINING_TOOL_IDS.contains(id)) return super.getDestroySpeed(stack, state);
        return switch (id) {
            case "sonic_pick", "midas_pick" -> state.is(BlockTags.MINEABLE_WITH_PICKAXE) ? 9.5f : 1.5f;
            case "hf_saw" -> state.is(BlockTags.MINEABLE_WITH_AXE) || state.is(BlockTags.LOGS) ? 12.0f : 1.5f;
            case "red_crowbar" -> 11.0f;
            case "plasma_drill" -> {
                CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
                int heat = cd == null ? 0 : Math.min(20, cd.copyTag().getInt("DrillHeat"));
                float base = state.is(BlockTags.MINEABLE_WITH_PICKAXE) || state.is(BlockTags.MINEABLE_WITH_SHOVEL) ? 14.0f : 4.0f;
                yield base * (1.0f + 0.03f * heat);
            }
            case "laser_multitool" -> 24.0f;
            case "phase_deconstructor" -> 42.0f;
            default -> 1.0f;
        };
    }

    @Override
    public boolean isCorrectToolForDrops(ItemStack stack, BlockState state) {
        return MINING_TOOL_IDS.contains(spec.id()) || super.isCorrectToolForDrops(stack, state);
    }

    @Override
    public boolean mineBlock(ItemStack stack, Level level, BlockState state, BlockPos pos, LivingEntity entity) {
        if (!level.isClientSide && level instanceof ServerLevel sl && entity instanceof Player player) {
            switch (spec.track()) {
                case SCIENCE -> ScienceItemLogic.onBlockMined(sl, player, stack, state, pos, spec);
                case MAGIC -> MagicItemLogic.onBlockMined(sl, player, stack, state, pos, spec);
                case PHASE999 -> Phase999ItemLogic.onBlockMined(sl, player, stack, state, pos, spec);
            }
        }
        return super.mineBlock(stack, level, state, pos, entity);
    }

    @Override
    public boolean onEntitySwing(ItemStack stack, LivingEntity entity, InteractionHand hand) {
        if (!entity.level().isClientSide && entity.level() instanceof ServerLevel sl
                && MELEE_WEAPON_IDS.contains(spec.id()) && !MINING_TOOL_IDS.contains(spec.id())) {
            cn.academy.port.arsenal.ArsenalSoundChoreographer.onWeaponSwing(sl, entity, stack, spec);
        }
        return false;
    }

    @Override
    public boolean hurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        if (!attacker.level().isClientSide && attacker.level() instanceof ServerLevel sl) {
            triggerActiveAnim(sl, attacker, stack);
            switch (spec.track()) {
                case SCIENCE -> ScienceItemLogic.onMeleeHit(sl, attacker, target, stack, spec);
                case MAGIC -> MagicItemLogic.onMeleeHit(sl, attacker, target, stack, spec);
                case PHASE999 -> Phase999ItemLogic.onMeleeHit(sl, attacker, target, stack, spec);
            }
        }
        return super.hurtEnemy(stack, target, attacker);
    }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        if (spec.kind() == ArsenalSpec.Kind.MATERIAL) return InteractionResult.PASS;
        if (!player.level().isClientSide && player.level() instanceof ServerLevel sl) {
            boolean handled = switch (spec.track()) {
                case SCIENCE -> ScienceItemLogic.onInteractEntity(sl, player, target, stack, hand, spec);
                case MAGIC -> MagicItemLogic.onInteractEntity(sl, player, target, stack, hand, spec);
                case PHASE999 -> Phase999ItemLogic.onInteractEntity(sl, player, target, stack, hand, spec);
            };
            if (handled) {
                triggerActiveAnim(sl, player, stack);
                return InteractionResult.CONSUME;
            }
        }
        return super.interactLivingEntity(stack, player, target, hand);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (spec.kind() == ArsenalSpec.Kind.MATERIAL) return InteractionResult.PASS;
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        if (player.getCooldowns().isOnCooldown(this)) return InteractionResult.FAIL;

        if (!context.getLevel().isClientSide && context.getLevel() instanceof ServerLevel sl) {
            boolean handled = switch (spec.track()) {
                case SCIENCE -> ScienceItemLogic.onUseBlock(sl, player, context, spec);
                case MAGIC -> MagicItemLogic.onUseBlock(sl, player, context, spec);
                case PHASE999 -> Phase999ItemLogic.onUseBlock(sl, player, context, spec);
            };
            if (handled) {
                triggerActiveAnim(sl, player, context.getItemInHand());
                if (spec.cooldownTicks() > 0) player.getCooldowns().addCooldown(this, Math.min(20, spec.cooldownTicks()));
                return InteractionResult.CONSUME;
            }
        }
        return super.useOn(context);
    }

    @Override
    public boolean shouldCauseReequipAnimation(ItemStack oldStack, ItemStack newStack, boolean slotChanged) {
        return slotChanged || !ItemStack.isSameItem(oldStack, newStack);
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return SHIELD_GUARD_IDS.contains(spec.id()) ? UseAnim.BLOCK : UseAnim.NONE;
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
        if (SHIELD_GUARD_IDS.contains(spec.id()) || ArsenalGunSystem.isFirearm(spec.id())) {
            return 72_000;
        }
        return 0;
    }

    @Override
    public void onUseTick(Level level, LivingEntity livingEntity, ItemStack stack, int remainingUseDuration) {
        if (livingEntity instanceof Player player && ArsenalGunSystem.isFirearm(spec.id()) && !player.isShiftKeyDown()) {
            ArsenalGunSystem.GunProfile prof = ArsenalGunSystem.profile(spec.id());
            int elapsed = 72_000 - remainingUseDuration;
            if (prof != null && prof.automatic() && elapsed > 0 && (elapsed % prof.fireIntervalTicks() == 0)) {
                ArsenalGunSystem.tryFire(level, player, stack, player.getUsedItemHand(), spec, this, false);
            }
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (spec.kind() == ArsenalSpec.Kind.MATERIAL) {
            return InteractionResultHolder.pass(stack);
        }
        if (player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }

        if (SHIELD_GUARD_IDS.contains(spec.id()) && !player.isShiftKeyDown()) {
            player.startUsingItem(hand);
            if (!level.isClientSide && level instanceof ServerLevel sl) {
                player.getPersistentData().putLong("ArsenalParryWindowUntil", sl.getGameTime() + 10L);
                if ("riot_shield".equals(spec.id()) && player.isSprinting()) {
                    ScienceItemLogic.performRiotShieldBash(sl, player, spec);
                }
            }
            return InteractionResultHolder.consume(stack);
        }

        if (ArsenalGunSystem.isFirearm(spec.id()) && !player.isShiftKeyDown()) {
            if (!ArsenalGunSystem.canFireNow(player, spec)) {
                return InteractionResultHolder.fail(stack);
            }
            ArsenalGunSystem.GunProfile prof = ArsenalGunSystem.profile(spec.id());
            if (prof != null && prof.automatic()) {
                player.startUsingItem(hand);
            }
            boolean fired = ArsenalGunSystem.tryFire(level, player, stack, hand, spec, this, true);
            return fired ? InteractionResultHolder.consume(stack) : InteractionResultHolder.pass(stack);
        }

        if (!level.isClientSide && level instanceof ServerLevel sl) {
            boolean used = switch (spec.track()) {
                case SCIENCE -> ScienceItemLogic.onRightClick(sl, player, stack, hand, spec);
                case MAGIC -> MagicItemLogic.onRightClick(sl, player, stack, hand, spec);
                case PHASE999 -> Phase999ItemLogic.onRightClick(sl, player, stack, hand, spec);
            };
            if (used) {
                triggerActiveAnim(sl, player, stack);
                if (spec.cooldownTicks() > 0 && !player.getCooldowns().isOnCooldown(this)) {
                    player.getCooldowns().addCooldown(this, spec.cooldownTicks());
                }
                return InteractionResultHolder.consume(stack);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    public void triggerActiveAnim(ServerLevel sl, LivingEntity holder, ItemStack stack) {
        try {
            long id = GeoItem.getOrAssignId(stack, sl);
            triggerAnim(holder, id, "action_ctrl", "active");
        } catch (Throwable ignored) {}
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        ChatFormatting tierFmt = switch (spec.tier()) {
            case MK_0 -> ChatFormatting.WHITE;
            case MK_I -> ChatFormatting.GREEN;
            case MK_II -> ChatFormatting.AQUA;
            case MK_III -> ChatFormatting.LIGHT_PURPLE;
            case MK_IV -> ChatFormatting.GOLD;
        };
        tooltip.add(Component.literal("[" + spec.tier().badge + " · " + spec.track().label + "]").withStyle(tierFmt));
        tooltip.add(Component.translatable("tooltip.academy.arsenal." + spec.id()).withStyle(ChatFormatting.GRAY));
        Integer modes = MULTI_MODE_COUNTS.get(spec.id());
        if (modes != null && modes > 1) {
            tooltip.add(Component.translatable("tooltip.academy.arsenal.hint.mode_switch",
                    getMode(stack, modes) + 1, modes).withStyle(ChatFormatting.YELLOW));
        }
        if (SHIELD_GUARD_IDS.contains(spec.id())) {
            tooltip.add(Component.translatable("tooltip.academy.arsenal.hint.parry_guard")
                    .withStyle(ChatFormatting.BLUE));
        }
        if (spec.baseDamage() > 0 && spec.kind() != ArsenalSpec.Kind.MATERIAL) {
            tooltip.add(Component.translatable("tooltip.academy.arsenal.stat.power",
                    String.format("%.0f", Math.min(spec.baseDamage(), spec.tier().maxD)),
                    String.format("%.0f", spec.tier().maxD)).withStyle(ChatFormatting.DARK_AQUA));
        }
        if (spec.cooldownTicks() >= 20) {
            tooltip.add(Component.translatable("tooltip.academy.arsenal.stat.cooldown",
                    String.format("%.1f", spec.cooldownTicks() / 20.0)).withStyle(ChatFormatting.DARK_GRAY));
        }
    }

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        ArsenalRenderBridge.ITEM_RENDERER.accept(this, consumer);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new AnimationController<>(this, "idle_ctrl", 0,
                state -> state.setAndContinue(RawAnimation.begin().thenLoop("idle"))));
        controllers.add(new AnimationController<>(this, "action_ctrl", 0, state -> PlayState.STOP)
                .triggerableAnim("active", RawAnimation.begin().thenPlay("active")));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return geoCache;
    }
}
