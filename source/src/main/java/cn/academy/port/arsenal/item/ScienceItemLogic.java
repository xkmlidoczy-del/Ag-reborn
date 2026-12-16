package cn.academy.port.arsenal.item;

import cn.academy.port.arsenal.ArsenalBalanceCap;
import cn.academy.port.arsenal.ArsenalPayloads;
import cn.academy.port.arsenal.ArsenalSoundChoreographer;
import cn.academy.port.arsenal.ArsenalSounds;
import cn.academy.port.arsenal.ArsenalSpec;
import cn.academy.port.arsenal.PlayerArsenalData;
import cn.academy.port.arsenal.compat.BioHumArsenalBridge;
import cn.academy.port.arsenal.entity.ArsenalEntities;
import cn.academy.port.arsenal.entity.ArsenalFieldEntity;
import cn.academy.port.arsenal.entity.ArsenalGrappleEntity;
import cn.academy.port.arsenal.menu.SpatialStorageMenu;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.crafting.SmeltingRecipe;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Complete server-authoritative gameplay mechanics for all 40 Track-A (Science) items.
 * Strictly respects world boundaries, indestructible blocks, BlockEntity safety, and T5 damage caps.
 */
public final class ScienceItemLogic {
    private static final Set<String> BLADE_ORIGIN_IDS = Set.of(
            "zanpakuto", "master_sword", "dark_moon_gs", "ascalon_sword", "rebellion_sword", "hf_katana", "shichiten_blade"
    );
    private static final Set<String> WAND_ORIGIN_IDS = Set.of(
            "lotus_wand", "flame_rune_card", "elder_wand", "ice_wand", "blasting_rod"
    );
    private static final Set<String> THROWN_ORIGIN_IDS = Set.of(
            "vibranium_shield", "ident_disc", "mjolnir", "slippers", "red_brick",
            "glow_basketball", "nitrogen_bomb", "holy_chalice", "capture_ball"
    );
    private static final Set<String> PISTOL_ORIGIN_IDS = Set.of(
            "coil_pistol", "wire_netgun", "nano_medgun", "small_light", "engineer_welder"
    );
    private static final Set<String> DORSAL_POD_IDS = Set.of(
            "funnel_bits", "aaa_exosuit", "hi_nu_shield_wing", "dm_wings_rig"
    );

    private ScienceItemLogic() {}

    public static void onBlockMined(ServerLevel sl, Player player, ItemStack stack, BlockState minedState, BlockPos pos, ArsenalSpec spec) {
        switch (spec.id()) {
            case "sonic_pick" -> emitSonicOreScan(sl, player, pos, 8);
            case "plasma_drill" -> {
                CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
                CompoundTag tag = cd == null ? new CompoundTag() : cd.copyTag();
                tag.putInt("DrillHeat", Math.min(20, tag.getInt("DrillHeat") + 2));
                stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
                ArsenalPayloads.broadcastVfx(sl, "LASER_BEAM", ArsenalMuzzleHelper.rifleMuzzle(player), Vec3.atCenterOf(pos), 0.65f, 7, 0xFF9428, 0xFFEE88);
                if (ArsenalGeoItem.getMode(stack, 2) == 1) {
                    mineAreaSafe(sl, player, stack, pos, 1, false, false);
                }
            }
            case "laser_multitool" -> {
                int mode = ArsenalGeoItem.getMode(stack, 3);
                ArsenalPayloads.broadcastVfx(sl, "LASER_BEAM", ArsenalMuzzleHelper.rifleMuzzle(player), Vec3.atCenterOf(pos), 0.78f, 8, 0x38E8FF, 0xFFFFFF);
                mineAreaSafe(sl, player, stack, pos, mode, true, false);
            }
            case "phase_deconstructor" -> {
                mineAreaSafe(sl, player, stack, pos, 3, true, true);
                Vec3 center = Vec3.atCenterOf(pos);
                ArsenalPayloads.broadcastVfx(sl, "LASER_BEAM", ArsenalMuzzleHelper.rifleMuzzle(player), center, 0.95f, 8, 0x5AE0FF, 0xFFD762);
                ArsenalPayloads.broadcastVfx(sl, "DECONSTRUCT_GRID", center, center, 2.8f, 12, 0x5AE0FF, 0xE6FAFF);
            }
            case "hf_saw" -> {
                if (minedState.is(BlockTags.LOGS)) {
                    int felled = fellConnectedTree(sl, player, pos, 48);
                    if (felled > 0) {
                        Vec3 blade = ArsenalMuzzleHelper.rifleMuzzle(player);
                        ArsenalPayloads.broadcastVfx(sl, "SPLINE_SLASH", blade, Vec3.atCenterOf(pos), 1.9f, 10, 0x7AD8F0, 0xFFFFFF);
                        ArsenalSounds.playAt(sl, Vec3.atCenterOf(pos), ArsenalSounds.CYBER_KATANA_SLASH, 0.72f, 1.36f);
                    }
                }
            }
            default -> {}
        }
    }

    public static void onMeleeHit(ServerLevel sl, LivingEntity attacker, LivingEntity target, ItemStack stack, ArsenalSpec spec) {
        switch (spec.id()) {
            case "arc_baton" -> {
                float shock = ArsenalBalanceCap.clampDamage(spec.tier(), 18.0, attacker, target);
                target.invulnerableTime = 0;
                target.hurt(sl.damageSources().lightningBolt(), shock);
                Vec3 push = target.position().subtract(attacker.position()).multiply(1, 0, 1).normalize().scale(0.85);
                target.push(push.x, 0.25, push.z);
                target.hurtMarked = true;
                ArsenalPayloads.broadcastVfx(sl, "LIGHTNING_ARC", ArsenalMuzzleHelper.bladeTip(attacker), target.getBoundingBox().getCenter(), 1.4f, 9, 0x42D8FF, 0xFFFFFF);
                ArsenalPayloads.broadcastVfx(sl, "ELECTRIC_SPARK_BURST", target.getBoundingBox().getCenter(), target.getBoundingBox().getCenter().add(0, 0.5, 0), 1.5f, 9, 0x58DCFF, 0xFFFFFF);
            }
            case "kihara_gauntlet" -> {
                boolean counterWindow = BioHumArsenalBridge.isCastingOrGuarding(target)
                        || (attacker.level().getGameTime() - attacker.getLastHurtByMobTimestamp() <= 16);
                double mult = counterWindow ? 1.45 : 1.0;
                float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage() * mult, attacker, target);
                BioHumArsenalBridge.applyKiharaPullbackPierce(attacker, target, dmg);
                Vec3 hitCenter = target.getBoundingBox().getCenter();
                Vec3 punchDir = attacker.getLookAngle().normalize();
                ArsenalPayloads.broadcastVfx(sl, "KIHARA_VECTOR_RIPPLE", hitCenter,
                        hitCenter.add(punchDir.scale(1.35)), 2.1f, 13, 0xBA5CFF, 0xE8AFFF);
                ArsenalSounds.playOn(sl, target, ArsenalSounds.ZEROONE_ARMOR_SNAP, 0.88f, 0.78f);
                if (attacker instanceof Player p) {
                    ArsenalSoundChoreographer.scheduleWorldCue(sl, p, 3, "kihara_rupture", target.position().add(0, 0.8, 0),
                            ArsenalSounds.SPATIAL_CHRONOS_PULSE, 0.85f, counterWindow ? 1.42f : 1.22f);
                }
            }
            case "hf_katana" -> {
                ArsenalPayloads.broadcastVfx(sl, "SPLINE_SLASH", ArsenalMuzzleHelper.bladeTip(attacker),
                        target.getBoundingBox().getCenter(), 2.4f, 11, 0xFF4460, 0x96E1FF);
                ArsenalSounds.playOn(sl, target, ArsenalSounds.CYBER_KATANA_SLASH, 0.88f, 1.28f);
                if (attacker instanceof Player p) {
                    ArsenalSoundChoreographer.schedulePlayerCue(sl, p, 4, "hf_echo", ArsenalSounds.CYBER_KATANA_SLASH, 0.46f, 1.72f);
                }
            }
            case "phase_cleaver" -> performPhaseCleaverSlash(sl, attacker, spec);
            default -> {}
        }
    }

    public static boolean onInteractEntity(ServerLevel sl, Player player, LivingEntity target, ItemStack stack, InteractionHand hand, ArsenalSpec spec) {
        if ("nano_medgun".equals(spec.id())) {
            ArsenalPayloads.broadcastVfx(sl, "NANO_MIST_SPRAY", ArsenalMuzzleHelper.pistolMuzzle(player, hand), target.getBoundingBox().getCenter(), 0.9f, 14, 0x44FF9C, 0xD8FFE8);
            healWithNanoMedgun(sl, target);
            player.getCooldowns().addCooldown(stack.getItem(), spec.cooldownTicks());
            return true;
        }
        if ("bio_capsule".equals(spec.id())) {
            CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
            if ((cd == null || !cd.copyTag().contains("StoredType"))
                    && target instanceof Mob mob && mob.isAlive()
                    && BioHumArsenalBridge.getTierRank(mob) <= 2
                    && !BioHumArsenalBridge.isHumNpc(mob)
                    && mob.getMaxHealth() <= 300.0f) {
                Vec3 capOrig = ArsenalMuzzleHelper.handEmitter(player, hand);
                Vec3 mobCenter = mob.getBoundingBox().getCenter();
                CompoundTag wrapper = new CompoundTag();
                wrapper.putString("StoredType", BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString());
                wrapper.putString("StoredName", mob.getName().getString());
                CompoundTag data = new CompoundTag();
                mob.saveWithoutId(data);
                wrapper.put("EntityData", data);
                stack.set(DataComponents.CUSTOM_DATA, CustomData.of(wrapper));
                stack.set(DataComponents.CUSTOM_NAME, Component.literal("生物收纳舱 [" + mob.getName().getString() + "]"));
                mob.discard();
                ArsenalPayloads.broadcastVfx(sl, "BIO_CAPTURE_MATRIX", capOrig, mobCenter, 1.6f, 14, 0x48F5A0, 0x7AD8F0);
                ArsenalSounds.playAt(sl, mobCenter, ArsenalSounds.ZEROONE_ZEA_MATRIX, 0.76f, 1.42f);
                return true;
            }
        }
        return false;
    }

    public static boolean onUseBlock(ServerLevel sl, Player player, UseOnContext ctx, ArsenalSpec spec) {
        BlockPos pos = ctx.getClickedPos();
        ItemStack stack = ctx.getItemInHand();
        InteractionHand hand = ctx.getHand();
        switch (spec.id()) {
            case "sonic_pick" -> {
                emitSonicOreScan(sl, player, pos, 8);
                return true;
            }
            case "engineer_welder" -> {
                return smeltBlockInPlaceOrRepair(sl, player, hand, pos);
            }
            case "hf_saw" -> {
                if (sl.getBlockState(pos).is(BlockTags.LOGS)) {
                    int felled = fellConnectedTree(sl, player, pos, 48);
                    if (felled > 0) {
                        ArsenalPayloads.broadcastVfx(sl, "SPLINE_SLASH", ArsenalMuzzleHelper.rifleMuzzle(player, hand),
                                Vec3.atCenterOf(pos), 1.9f, 10, 0x7AD8F0, 0xFFFFFF);
                        ArsenalSounds.playAt(sl, Vec3.atCenterOf(pos), ArsenalSounds.CYBER_KATANA_SLASH, 0.72f, 1.36f);
                    }
                    return true;
                }
                return false;
            }
            case "agr_beam" -> {
                performAgriBeam(sl, player, hand, stack, pos);
                return true;
            }
            case "bio_capsule" -> {
                CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
                if (cd != null && cd.copyTag().contains("StoredType")) {
                    CompoundTag tag = cd.copyTag();
                    EntityType<?> et = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(tag.getString("StoredType")));
                    Entity e = et.create(sl);
                    if (e != null) {
                        CompoundTag ed = tag.getCompound("EntityData").copy();
                        ed.remove("UUID");
                        e.load(ed);
                        BlockPos spawnAt = pos.relative(ctx.getClickedFace());
                        e.moveTo(spawnAt.getX() + 0.5, spawnAt.getY() + 0.1, spawnAt.getZ() + 0.5, player.getYRot(), 0.0f);
                        sl.addFreshEntity(e);
                        stack.remove(DataComponents.CUSTOM_DATA);
                        stack.remove(DataComponents.CUSTOM_NAME);
                        Vec3 center = e.getBoundingBox().getCenter();
                        ArsenalPayloads.broadcastVfx(sl, "BIO_CAPTURE_MATRIX", ArsenalMuzzleHelper.handEmitter(player, hand),
                                center, 1.6f, 14, 0x7AD8F0, 0x48F5A0);
                        ArsenalSounds.playAt(sl, center, ArsenalSounds.ZEROONE_ZEA_MATRIX, 0.76f, 1.24f);
                        return true;
                    }
                }
                return false;
            }
            case "holo_builder" -> {
                if (player.isShiftKeyDown()) {
                    int m = ArsenalGeoItem.cycleMode(stack, 3);
                    String label = switch (m) { case 0 -> "墙体 (5×3)"; case 1 -> "地板 (5×5)"; default -> "空心柱 (5格高)"; };
                    player.displayClientMessage(Component.literal("§b[全息建筑枪] 蓝图模式: " + label), true);
                    return true;
                }
                return laserBuildBlueprint(sl, player, hand, stack, pos.relative(ctx.getClickedFace()));
            }
            case "terrain_leveler" -> {
                CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
                CompoundTag tag = cd == null ? new CompoundTag() : cd.copyTag();
                if (player.isShiftKeyDown() || !tag.contains("LockedY")) {
                    tag.putInt("LockedY", pos.getY());
                    stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
                    player.displayClientMessage(Component.literal("§6[地形平整仪] 已锁定基准高度 Y = " + pos.getY()), true);
                    return true;
                }
                return levelTerrainAround(sl, player, hand, pos, tag.getInt("LockedY"));
            }
            default -> {
                return false;
            }
        }
    }

    public static boolean onRightClick(ServerLevel sl, Player player, ItemStack stack, InteractionHand hand, ArsenalSpec spec) {
        switch (spec.id()) {
            case "sonic_pick" -> {
                emitSonicOreScan(sl, player, player.blockPosition(), 8);
                return true;
            }
            case "engineer_welder" -> {
                ItemStack off = player.getOffhandItem();
                if (!off.isEmpty() && off.isDamaged()) {
                    off.setDamageValue(Math.max(0, off.getDamageValue() - 45));
                    Vec3 muz = ArsenalMuzzleHelper.pistolMuzzle(player, hand);
                    ArsenalPayloads.broadcastVfx(sl, "ELECTRIC_SPARK_BURST", muz,
                            muz.add(player.getLookAngle().scale(0.55)), 0.85f, 8, 0xFFA838, 0x7AD8F0);
                    sl.playSound(null, player.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.5f, 1.5f);
                    return true;
                }
                BlockHitResult hit = raytraceBlocks(sl, player, 5.5);
                if (hit.getType() == HitResult.Type.BLOCK) {
                    return smeltBlockInPlaceOrRepair(sl, player, hand, hit.getBlockPos());
                }
                return false;
            }
            case "plasma_drill" -> {
                if (player.isShiftKeyDown()) {
                    int m = ArsenalGeoItem.cycleMode(stack, 2);
                    player.displayClientMessage(Component.literal("§e[等离子钻] 旋钻矩阵: " + (m == 0 ? "1×1 精密" : "3×3 广域")), true);
                    return true;
                }
                return false;
            }
            case "laser_multitool" -> {
                if (player.isShiftKeyDown()) {
                    int m = ArsenalGeoItem.cycleMode(stack, 3);
                    String s = m == 0 ? "1×1" : (m == 1 ? "3×3" : "5×5");
                    player.displayClientMessage(Component.literal("§b[激光多用仪] 激光分解网格: " + s + " (自带熔炼)"), true);
                    return true;
                }
                return false;
            }
            case "phase_deconstructor" -> {
                BlockHitResult hit = raytraceBlocks(sl, player, 28.0);
                if (hit.getType() == HitResult.Type.BLOCK) {
                    mineAreaSafe(sl, player, stack, hit.getBlockPos(), 3, true, true);
                    Vec3 hitCenter = Vec3.atCenterOf(hit.getBlockPos());
                    ArsenalPayloads.broadcastVfx(sl, "LASER_BEAM", ArsenalMuzzleHelper.rifleMuzzle(player, hand),
                            hit.getLocation(), 1.1f, 9, 0x5AE0FF, 0xFFD762);
                    ArsenalPayloads.broadcastVfx(sl, "DECONSTRUCT_GRID", hitCenter, hitCenter,
                            2.8f, 12, 0x5AE0FF, 0xE6FAFF);
                    return true;
                }
                return false;
            }
            case "mag_picker" -> {
                vacuumDropsAndXp(sl, player, 10.0);
                Vec3 muz = ArsenalMuzzleHelper.rifleMuzzle(player, hand);
                ArsenalPayloads.broadcastVfx(sl, "MAG_TRACTOR_SPIRAL", muz, muz.add(player.getLookAngle().scale(6.5)), 2.2f, 14, 0x44D6FF, 0xFFFFFF);
                return true;
            }
            case "agr_beam" -> {
                if (player.isShiftKeyDown()) {
                    int m = ArsenalGeoItem.cycleMode(stack, 3);
                    String s = switch (m) { case 0 -> "一键收割&自动补种"; case 1 -> "5×5激光耕地"; default -> "生态催熟脉冲"; };
                    player.displayClientMessage(Component.literal("§a[农耕光束仪] 模式: " + s), true);
                    return true;
                }
                BlockHitResult hit = raytraceBlocks(sl, player, 12.0);
                BlockPos targetPos = hit.getType() == HitResult.Type.BLOCK
                        ? hit.getBlockPos()
                        : BlockPos.containing(player.position().add(player.getLookAngle().multiply(1, 0, 1).normalize().scale(3.5)));
                performAgriBeam(sl, player, hand, stack, targetPos);
                return true;
            }
            case "cleaner_drone" -> {
                var drone = ArsenalEntities.COMPANION.get().create(sl);
                if (drone != null) {
                    Vec3 at = player.position().add(player.getLookAngle().multiply(1, 0, 1).normalize().scale(1.8));
                    drone.moveTo(at.x, player.getY(), at.z, player.getYRot(), 0.0f);
                    drone.configure(player, "cleaner_drone", "cleaner_drone", 3600, 300.0f, 90.0f);
                    sl.addFreshEntity(drone);
                    ArsenalPayloads.broadcastVfx(sl, "SPATIAL_CASE_UNFOLD", ArsenalMuzzleHelper.handEmitter(player, hand),
                            at.add(0, 0.55, 0), 0.95f, 14, 0x7AD8F0, 0xFFFFFF);
                    ArsenalSounds.playAt(sl, at, ArsenalSounds.ZEROONE_ZEA_MATRIX, 0.72f, 1.36f);
                    if (!player.isCreative()) stack.shrink(1);
                    return true;
                }
                return false;
            }
            case "geo_scanner" -> {
                emitSonicOreScan(sl, player, player.blockPosition(), 24);
                for (LivingEntity e : sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(24.0),
                        l -> l != player && l.isAlive() && l instanceof Enemy)) {
                    e.addEffect(new MobEffectInstance(MobEffects.GLOWING, 80, 0));
                }
                return true;
            }
            case "under_line" -> {
                player.displayClientMessage(Component.literal("§b[滞空回线 Under_Line] 64格纳米侦测阵列运行中"), true);
                return true;
            }
            case "coord_beacon" -> {
                var data = PlayerArsenalData.get(player);
                if (player.isShiftKeyDown()) {
                    String dim = sl.dimension().location().toString();
                    if (data.anchors.size() >= 4) data.anchors.removeFirst();
                    data.anchors.add(new PlayerArsenalData.SavedAnchor(dim, player.blockPosition(), "锚点#" + (data.anchors.size() + 1)));
                    PlayerArsenalData.saveToPlayer(player);
                    Vec3 emit = ArsenalMuzzleHelper.handEmitter(player, hand);
                    ArsenalPayloads.broadcastVfx(sl, "SPATIAL_CASE_UNFOLD", emit, emit.add(player.getLookAngle().scale(0.8)),
                            0.75f, 12, 0x7AD8F0, 0xFFFFFF);
                    player.displayClientMessage(Component.literal("§b[坐标信标] 已记录安全坐标: " + player.blockPosition().toShortString()), true);
                    return true;
                }
                Vec3 from = player.position().add(0, 0.95, 0);
                if (!data.anchors.isEmpty() && PlayerArsenalData.matchesDimension(player, data.anchors.getLast().dimension())) {
                    BlockPos dest = data.anchors.getLast().pos();
                    if (player.blockPosition().distSqr(dest) <= 128.0 * 128.0) {
                        Vec3 to = new Vec3(dest.getX() + 0.5, dest.getY() + 0.1, dest.getZ() + 0.5);
                        player.teleportTo(to.x, to.y, to.z);
                        player.fallDistance = 0.0f;
                        ArsenalPayloads.broadcastVfx(sl, "SPLINE_RIBBON", from, to.add(0, 0.9, 0), 1.05f, 16, 0x7AD8F0, 0xFFFFFF);
                        ArsenalPayloads.broadcastVfx(sl, "ELECTRIC_SPARK_BURST", to.add(0, 0.9, 0), to.add(0, 1.3, 0), 1.35f, 10, 0x7AD8F0, 0xFFFFFF);
                        sl.playSound(null, dest, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8f, 1.35f);
                        return true;
                    }
                }
                BlockHitResult hit = raytraceBlocks(sl, player, 20.0);
                Vec3 dest = hit.getType() == HitResult.Type.BLOCK
                        ? Vec3.atBottomCenterOf(hit.getBlockPos().relative(hit.getDirection()))
                        : player.position().add(player.getLookAngle().scale(16.0));
                player.teleportTo(dest.x, dest.y, dest.z);
                player.fallDistance = 0.0f;
                ArsenalPayloads.broadcastVfx(sl, "SPLINE_RIBBON", from, dest.add(0, 0.9, 0), 1.05f, 16, 0x7AD8F0, 0xFFFFFF);
                ArsenalPayloads.broadcastVfx(sl, "ELECTRIC_SPARK_BURST", dest.add(0, 0.9, 0), dest.add(0, 1.3, 0), 1.35f, 10, 0x7AD8F0, 0xFFFFFF);
                sl.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8f, 1.35f);
                return true;
            }
            case "spatial_case" -> {
                Vec3 emit = ArsenalMuzzleHelper.handEmitter(player, hand);
                Vec3 proj = player.getEyePosition().add(player.getLookAngle().scale(1.45));
                ArsenalPayloads.broadcastVfx(sl, "SPATIAL_CASE_UNFOLD", emit, proj, 1.15f, 22, 0x7AD8F0, 0xFFD862);
                ArsenalSounds.playOn(sl, player, ArsenalSounds.ZEROONE_ZEA_MATRIX, 0.72f, 1.38f);
                if (player.isShiftKeyDown()) {
                    int page = ArsenalGeoItem.cycleMode(stack, 4);
                    player.displayClientMessage(Component.literal("§b[量子空间箱] 全息舱页已切换: 第 " + (page + 1) + "/4 页 (54格)"), true);
                    return true;
                }
                if (player instanceof ServerPlayer sp) {
                    int page = ArsenalGeoItem.getMode(stack, 4);
                    sp.openMenu(new SimpleMenuProvider(
                            (cid, inv, p) -> new SpatialStorageMenu(cid, inv, true, page),
                            Component.literal("量子空间箱 (" + (page + 1) + "/4)")
                    ), buf -> {
                        buf.writeBoolean(true);
                        buf.writeVarInt(page);
                    });
                }
                return true;
            }
            case "mag_grapple" -> {
                int style = ArsenalMuzzleHelper.isRightHand(player, hand)
                        ? ArsenalGrappleEntity.STYLE_RIGHT_PISTOL : ArsenalGrappleEntity.STYLE_LEFT_PISTOL;
                spawnGrapple(sl, player, hand, 0x44D6FF, 1.38, false, false, style);
                return true;
            }
            case "grav_board" -> {
                boolean on = !player.getPersistentData().getBoolean("ArsenalHoverboardActive");
                player.getPersistentData().putBoolean("ArsenalHoverboardActive", on);
                if (on) {
                    Vec3 fwd = player.getLookAngle().multiply(1, 0, 1).normalize();
                    ArsenalPayloads.broadcastVfx(sl, "HOVERBOARD_WAKE", player.position(),
                            player.position().subtract(fwd.scale(1.4)), 0.9f, 14, 0x7AD8F0, 0xFFFFFF);
                    ArsenalSounds.playOn(sl, player, ArsenalSounds.ZEROONE_ZEA_MATRIX, 0.68f, 1.42f);
                }
                player.displayClientMessage(Component.literal(on ? "§b[悬浮滑板] 反重力滑行已启动" : "§7[悬浮滑板] 已收起"), true);
                return true;
            }
            case "nano_medgun" -> {
                Vec3 muz = ArsenalMuzzleHelper.pistolMuzzle(player, hand);
                ArsenalPayloads.broadcastVfx(sl, "NANO_MIST_SPRAY", muz, muz.add(player.getLookAngle().scale(1.8)), 0.9f, 14, 0x44FF9C, 0xD8FFE8);
                healWithNanoMedgun(sl, player);
                return true;
            }
            case "shield_pylon" -> {
                var pylon = deployField(sl, player, "shield_pylon", "shield_pylon", 4.0f, 300, 0);
                Vec3 at = pylon != null ? pylon.position() : player.position();
                // Crisp 16-tick ignition pulse at the deployed pylon position (persistent dome renders on FieldRenderer!)
                ArsenalPayloads.broadcastVfx(sl, "HEX_DOME", at, at.add(0, 2.5, 0), 4.0f, 16, 0x3AD8FF, 0x56FFB2);
                return true;
            }
            case "body_crystal" -> {
                long now = sl.getGameTime();
                player.getPersistentData().putLong("ArsenalBodyCrystalUntil", now + 600L);
                player.getPersistentData().putLong("ArsenalBodyCrystalRecoilAt", now + 600L);
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 600, 1));
                ArsenalPayloads.broadcastVfx(sl, "CRIMSON_BURST", player.position(), player.position().add(0, 1.8, 0), 2.2f, 22, 0xFF3856, 0xFFB2C0);
                if (!player.isCreative()) stack.shrink(1);
                return true;
            }
            case "aim_jammer" -> {
                var jammer = deployField(sl, player, "aim_jammer", "aim_jammer", 16.0f, 400, 0);
                Vec3 at = jammer != null ? jammer.position() : player.position();
                ArsenalPayloads.broadcastVfx(sl, "ELECTRIC_SPARK_BURST", at.add(0, 0.9, 0), at.add(0, 1.6, 0), 2.4f, 14, 0xBA5CFF, 0x7AD8F0);
                return true;
            }
            case "phase_anchor" -> {
                var anchor = deployField(sl, player, "phase_anchor", "phase_anchor", 18.0f, 500, 0);
                Vec3 at = anchor != null ? anchor.position() : player.position();
                ArsenalPayloads.broadcastVfx(sl, "SPATIAL_CASE_UNFOLD", at.add(0, 0.9, 0), at.add(0, 2.2, 0), 1.8f, 18, 0x7AD8F0, 0xFFE07A);
                return true;
            }
            case "wire_netgun" -> {
                fireProjectile(sl, player, hand, "wire_netgun", "wire_net", spec,
                        ArsenalGunSystem.muzzleSpeedOrDefault("wire_netgun", 3.3f), 45, 0);
                return true;
            }
            case "coil_pistol" -> {
                boolean stun = player.isShiftKeyDown();
                float spd = stun ? 3.8f : ArsenalGunSystem.muzzleSpeedOrDefault("coil_pistol", 4.2f);
                fireProjectile(sl, player, hand, "coil_pistol", stun ? "coil_stun" : "coil_bolt", spec, spd, 36, 0);
                ArsenalSounds.playOn(sl, player, ArsenalSounds.PULSE_HELIX_FIRE, 0.76f, stun ? 0.96f : 1.32f);
                if (stun) {
                    ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 2, "coil_stun", ArsenalSounds.ZEROONE_ZEA_MATRIX, 0.52f, 1.55f);
                    player.getCooldowns().addCooldown(stack.getItem(), 24);
                }
                return true;
            }
            case "nitrogen_bomb" -> {
                fireProjectile(sl, player, hand, "nitrogen_bomb", "nitrogen_bomb", spec, 1.45f, 80, 0);
                if (!player.isCreative()) stack.shrink(1);
                return true;
            }
            case "five_over_rail" -> {
                fireFiveOverRailgun(sl, player, hand, spec);
                return true;
            }
            case "singularity_cannon" -> {
                fireProjectile(sl, player, hand, "singularity_cannon", "singularity_orb", spec,
                        ArsenalGunSystem.muzzleSpeedOrDefault("singularity_cannon", 2.65f), 80, 0);
                ArsenalSounds.playOn(sl, player, ArsenalSounds.SPATIAL_CHRONOS_PULSE, 0.96f, 0.86f);
                ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 3, "singularity_fire", ArsenalSounds.RAILGUN_LORENTZ_FIRE, 0.84f, 0.68f);
                return true;
            }
            case "kihara_gauntlet" -> {
                Vec3 look = player.getLookAngle().normalize();
                Vec3 fist = ArsenalMuzzleHelper.wristEmitter(player, hand);
                AABB box = player.getBoundingBox().expandTowards(look.scale(3.6)).inflate(1.2);
                boolean hitAny = false;
                for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, box, e -> e != player && e.isAlive())) {
                    onMeleeHit(sl, player, foe, stack, spec);
                    hitAny = true;
                }
                if (!hitAny) {
                    ArsenalPayloads.broadcastVfx(sl, "KIHARA_VECTOR_RIPPLE", fist.add(look.scale(0.85)),
                            fist.add(look.scale(2.1)), 1.5f, 10, 0xBA5CFF, 0xE8AFFF);
                    ArsenalSounds.playOn(sl, player, ArsenalSounds.ZEROONE_ARMOR_SNAP, 0.72f, 0.92f);
                }
                return true;
            }
            case "phase_cleaver" -> {
                performPhaseCleaverSlash(sl, player, spec);
                return true;
            }
            case "funnel_bits" -> {
                player.displayClientMessage(Component.literal("§b[浮游炮单元] 4枚棱锥浮游单元处于自动护卫与协同追射态"), true);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    public static void performRiotShieldBash(ServerLevel sl, Player player, ArsenalSpec spec) {
        Vec3 fwd = player.getLookAngle().multiply(1, 0, 1).normalize();
        player.push(fwd.x * 0.9, 0.15, fwd.z * 0.9);
        player.hurtMarked = true;
        for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().expandTowards(fwd.scale(2.8)).inflate(1.0),
                e -> e != player && e.isAlive())) {
            float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage(), player, foe);
            foe.hurt(sl.damageSources().playerAttack(player), dmg);
            foe.push(fwd.x * 1.25, 0.38, fwd.z * 1.25);
            foe.hurtMarked = true;
        }
        Vec3 shieldFront = player.position().add(0, 1.05, 0).add(fwd.scale(0.85));
        ArsenalPayloads.broadcastVfx(sl, "PRISM_REFLECT_FLASH", shieldFront, shieldFront.add(fwd.scale(1.6)),
                1.35f, 10, 0x7AD8F0, 0xFFFFFF);
        sl.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.0f, 0.9f);
    }

    public static boolean triggerVectorDash(ServerLevel sl, Player player, ArsenalSpec spec) {
        Vec3 dir = player.getLookAngle().normalize().scale(1.65);
        player.setDeltaMovement(dir.x, Math.max(0.35, dir.y * 0.85), dir.z);
        player.hurtMarked = true;
        player.fallDistance = 0.0f;
        ArsenalPayloads.broadcastVfx(sl, "SPLINE_RIBBON", player.position().add(0, 1, 0),
                player.position().add(dir.scale(3.0)).add(0, 1, 0), 1.4f, 16, 0x7AD8F0, 0xFFE27A);
        ArsenalSounds.playOn(sl, player, ArsenalSounds.SPATIAL_CHRONOS_PULSE, 0.80f, 1.35f);
        ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 3, "vector_dash", ArsenalSounds.ZEROONE_KICK_VORTEX, 0.72f, 1.18f);
        return true;
    }

    public static boolean fireDarkMatterFeathers(ServerLevel sl, Player player, ArsenalSpec spec) {
        for (int i = 0; i < 12; i++) {
            var proj = ArsenalEntities.PROJECTILE.get().create(sl);
            if (proj == null) continue;
            Vec3 wingOrig = ArsenalMuzzleHelper.shoulderPod(player, i % 6, 6);
            double spreadYaw = (i - 5.5) * 4.2;
            Vec3 dir = Vec3.directionFromRotation(player.getXRot(), (float) (player.getYRot() + spreadYaw));
            proj.moveTo(wingOrig.x, wingOrig.y, wingOrig.z, player.getYRot(), player.getXRot());
            proj.configure(player, "dm_wings_rig", "dm_feather", spec.tier(), (float) (spec.baseDamage() * 0.24), 70, 0);
            proj.setDeltaMovement(dir.scale(2.35));
            sl.addFreshEntity(proj);
        }
        Vec3 back = player.position().add(0, 1.35, 0).subtract(player.getLookAngle().scale(0.35));
        ArsenalPayloads.broadcastVfx(sl, "PRISM_REFLECT_FLASH", back, back.add(player.getLookAngle().scale(1.5)),
                1.65f, 12, 0x9E6BFF, 0xDFF8FF);
        sl.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 1.0f, 1.35f);
        return true;
    }

    public static boolean fireAaaHeavySalvo(ServerLevel sl, Player player, ArsenalSpec spec) {
        ArsenalSounds.playOn(sl, player, ArsenalSounds.ZEROONE_ARMOR_SNAP, 0.95f, 0.82f);
        fireFiveOverRailgun(sl, player, InteractionHand.MAIN_HAND, spec);
        // Staggered 4-pod shoulder missile salvo at t = 3, 5, 7, 9 matching audio 1:1!
        ArsenalSoundChoreographer.scheduleAaaMissileSalvo(sl, player, spec);
        return true;
    }

    private static void fireFiveOverRailgun(ServerLevel sl, Player player, InteractionHand hand, ArsenalSpec spec) {
        Vec3 eye = player.getEyePosition();
        Vec3 muzzle = ArsenalMuzzleHelper.rifleMuzzle(player, hand);
        Vec3 look = player.getLookAngle().normalize();
        Vec3 end = eye.add(look.scale(38.0));
        BlockHitResult blockHit = sl.clip(new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        if (blockHit.getType() != HitResult.Type.MISS) {
            end = blockHit.getLocation();
        }
        AABB corridor = new AABB(eye, end).inflate(1.5);
        for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, corridor, e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
            if (foe.getBoundingBox().inflate(1.15).clip(eye, end).isPresent()) {
                float sh = BioHumArsenalBridge.getHumShield(foe);
                double raw = sh > 0 || foe.getArmorValue() >= 12 ? spec.baseDamage() * 1.25 : spec.baseDamage();
                float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), raw, player, foe);
                if (sh > 0) {
                    BioHumArsenalBridge.setHumShield(foe, Math.max(0, sh - dmg * 0.65f));
                }
                foe.invulnerableTime = 0;
                foe.hurt(sl.damageSources().playerAttack(player), dmg);
            }
        }
        ArsenalSoundChoreographer.scheduleFiveOverRailgun(sl, player, muzzle, look);
        ArsenalPayloads.broadcastVfx(sl, "RAILGUN_CONES", muzzle, end, 1.8f, 20, 0x48D4FF, 0xFF9638);
    }

    public static void performPhaseCleaverSlash(ServerLevel sl, LivingEntity attacker, ArsenalSpec spec) {
        Vec3 start = ArsenalMuzzleHelper.bladeTip(attacker);
        Vec3 end = attacker.getEyePosition().add(attacker.getLookAngle().normalize().scale(4.2));
        int severed = BioHumArsenalBridge.severDomainNodesAlongSlash(sl, attacker, start, end, 2.2);
        AABB slashBox = new AABB(start, end).inflate(2.2, 1.6, 2.2);
        for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, slashBox, e -> e != attacker && e.isAlive() && !e.isAlliedTo(attacker))) {
            BioHumArsenalBridge.tryInterruptCast(foe, 5);
            float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage(), attacker, foe);
            foe.invulnerableTime = 0;
            if (attacker instanceof Player p) foe.hurt(sl.damageSources().playerAttack(p), dmg);
            else foe.hurt(sl.damageSources().mobAttack(attacker), dmg);
        }
        if (severed > 0 && attacker instanceof Player p) {
            p.displayClientMessage(Component.literal("§b[相位巨剑] 已斩断 " + severed + " 处高维领域锚点/支流！"), true);
        }
        ArsenalSoundChoreographer.schedulePhaseCleaverSlash(sl, attacker, start.lerp(end, 0.5));
        // Crisp 16-tick (0.8s) spatial slash scar instead of lingering 80-tick (4.0s) screen clutter!
        ArsenalPayloads.broadcastVfx(sl, "PHASE_SLASH_SCAR", start, end, 2.8f, 16, 0x7AE8FF, 0xFFD966);
    }

    public static void fireProjectile(ServerLevel sl, LivingEntity shooter, String visualId, String behavior,
                                      ArsenalSpec spec, float speed, int maxAge, int bounces) {
        fireProjectile(sl, shooter, InteractionHand.MAIN_HAND, visualId, behavior, spec, speed, maxAge, bounces);
    }

    public static void fireProjectile(ServerLevel sl, LivingEntity shooter, InteractionHand hand,
                                      String visualId, String behavior, ArsenalSpec spec,
                                      float speed, int maxAge, int bounces) {
        var proj = ArsenalEntities.PROJECTILE.get().create(sl);
        if (proj == null) return;
        Vec3 look = shooter.getLookAngle().normalize();
        Vec3 origin;
        if (DORSAL_POD_IDS.contains(visualId)) {
            int cycle = (int) (sl.getGameTime() % 4L);
            origin = ArsenalMuzzleHelper.shoulderPod(shooter, cycle, 4);
        } else if (BLADE_ORIGIN_IDS.contains(visualId)) {
            origin = ArsenalMuzzleHelper.bladeTip(shooter, hand);
        } else if (WAND_ORIGIN_IDS.contains(visualId)) {
            origin = ArsenalMuzzleHelper.wandTip(shooter, hand);
        } else if (THROWN_ORIGIN_IDS.contains(visualId)) {
            origin = ArsenalMuzzleHelper.thrownOrigin(shooter, hand);
        } else if ("web_shooter".equals(visualId) || "shinobi_arm".equals(visualId)) {
            origin = ArsenalMuzzleHelper.wristEmitter(shooter, hand);
        } else if (PISTOL_ORIGIN_IDS.contains(visualId)) {
            origin = ArsenalMuzzleHelper.pistolMuzzle(shooter, hand);
        } else {
            origin = ArsenalMuzzleHelper.rifleMuzzle(shooter, hand);
        }
        // Converge velocity precisely toward eye crosshair aim point 24m downrange!
        Vec3 aimPoint = shooter.getEyePosition().add(look.scale(24.0));
        Vec3 launchDir = aimPoint.subtract(origin);
        launchDir = launchDir.lengthSqr() > 1e-4 ? launchDir.normalize() : look;

        proj.moveTo(origin.x, origin.y, origin.z, shooter.getYRot(), shooter.getXRot());
        proj.configure(shooter, visualId, behavior, spec.tier(), (float) spec.baseDamage(), maxAge, bounces);
        proj.setDeltaMovement(launchDir.scale(speed));
        sl.addFreshEntity(proj);
    }

    public static ArsenalFieldEntity deployField(ServerLevel sl, Player owner, String visualId, String kind,
                                                 float radius, int durationTicks, int subMode) {
        var field = ArsenalEntities.FIELD.get().create(sl);
        if (field == null) return null;
        Vec3 pos = owner.position().add(owner.getLookAngle().multiply(1, 0, 1).normalize().scale(1.4));
        field.moveTo(pos.x, owner.getY(), pos.z, owner.getYRot(), 0.0f);
        field.configure(owner.getUUID(), visualId, kind, radius, durationTicks, subMode);
        sl.addFreshEntity(field);
        return field;
    }

    public static void spawnGrapple(ServerLevel sl, Player player, int cableRgb, double pullSpeed, boolean batGlide, boolean webSnare) {
        spawnGrapple(sl, player, InteractionHand.MAIN_HAND, cableRgb, pullSpeed, batGlide, webSnare,
                ArsenalGrappleEntity.STYLE_RIGHT_PISTOL);
    }

    public static void spawnGrapple(ServerLevel sl, Player player, InteractionHand hand,
                                    int cableRgb, double pullSpeed, boolean batGlide, boolean webSnare, int anchorStyle) {
        var g = ArsenalEntities.GRAPPLE.get().create(sl);
        if (g == null) return;
        Vec3 origin = switch (anchorStyle) {
            case ArsenalGrappleEntity.STYLE_ODM_WAIST -> ArsenalMuzzleHelper.waistAnchor(player, 0.0);
            case ArsenalGrappleEntity.STYLE_RIGHT_WRIST, ArsenalGrappleEntity.STYLE_LEFT_WRIST ->
                    ArsenalMuzzleHelper.wristEmitter(player, hand);
            default -> ArsenalMuzzleHelper.pistolMuzzle(player, hand);
        };
        Vec3 aimPoint = player.getEyePosition().add(player.getLookAngle().normalize().scale(26.0));
        Vec3 dir = aimPoint.subtract(origin).normalize();

        g.moveTo(origin.x, origin.y, origin.z, player.getYRot(), player.getXRot());
        g.configure(player, cableRgb, pullSpeed, batGlide, webSnare, anchorStyle);
        g.setDeltaMovement(dir.scale(2.85));
        sl.addFreshEntity(g);
    }

    public static void healWithNanoMedgun(ServerLevel sl, LivingEntity target) {
        target.heal(8.0f);
        target.removeEffect(MobEffects.POISON);
        target.removeEffect(MobEffects.WITHER);
        target.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 120, 1));
    }

    public static void vacuumDropsAndXp(ServerLevel sl, Player player, double radius) {
        AABB box = player.getBoundingBox().inflate(radius);
        for (ItemEntity item : sl.getEntitiesOfClass(ItemEntity.class, box, Entity::isAlive)) {
            item.setNoPickUpDelay();
            item.playerTouch(player);
        }
        for (ExperienceOrb xp : sl.getEntitiesOfClass(ExperienceOrb.class, box, Entity::isAlive)) {
            xp.teleportTo(player.getX(), player.getY() + 0.3, player.getZ());
        }
    }

    private static void emitSonicOreScan(ServerLevel sl, Player player, BlockPos center, int radius) {
        int found = 0;
        for (BlockPos bp : BlockPos.betweenClosed(center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius))) {
            BlockState st = sl.getBlockState(bp);
            if (isOreOrTreasure(st)) {
                found++;
                if (found <= 24 && player instanceof ServerPlayer sp) {
                    ArsenalPayloads.sendVfxToPlayer(sp, "ORE_HIGHLIGHT", Vec3.atCenterOf(bp), Vec3.atCenterOf(bp),
                            0.55f, 55, 0x3CE8FF, 0xFFE266);
                }
            }
        }
        player.getPersistentData().putInt("ArsenalLastSonicOreCount", found);
        Vec3 radarOrig = ArsenalMuzzleHelper.handEmitter(player);
        Vec3 radarTo = center.equals(player.blockPosition())
                ? radarOrig.add(player.getLookAngle().multiply(1, 0, 1).normalize().scale(2.6))
                : Vec3.atCenterOf(center);
        ArsenalPayloads.broadcastVfx(sl, "RADAR_SWEEP_WAVE", radarOrig, radarTo,
                Math.min(2.6f, 1.15f + radius * 0.06f), 18, 0x7AD8F0, 0xFFA834);
        sl.playSound(null, center, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9f, 1.35f);
    }

    private static boolean isOreOrTreasure(BlockState st) {
        String name = BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath();
        return name.contains("_ore") || st.is(Blocks.CHEST) || st.is(Blocks.TRAPPED_CHEST)
                || st.is(Blocks.ANCIENT_DEBRIS) || name.contains("security_safe");
    }

    private static boolean smeltBlockInPlaceOrRepair(ServerLevel sl, Player player, InteractionHand hand, BlockPos pos) {
        if (!canSafelyModifyBlock(sl, player, pos)) return false;
        BlockState state = sl.getBlockState(pos);
        if (state.is(Blocks.COBBLESTONE)) {
            sl.setBlock(pos, Blocks.STONE.defaultBlockState(), 3);
        } else if (state.is(Blocks.SAND)) {
            sl.setBlock(pos, Blocks.GLASS.defaultBlockState(), 3);
        } else {
            Optional<RecipeHolder<SmeltingRecipe>> rec = sl.getRecipeManager()
                    .getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(new ItemStack(state.getBlock())), sl);
            if (rec.isEmpty()) return false;
            ItemStack smelted = rec.get().value().getResultItem(sl.registryAccess()).copy();
            if (smelted.isEmpty()) return false;
            if (smelted.getItem() instanceof BlockItem bi) {
                sl.setBlock(pos, bi.getBlock().defaultBlockState(), 3);
            } else {
                sl.removeBlock(pos, false);
                Block.popResource(sl, pos, smelted);
            }
        }
        Vec3 targetCenter = Vec3.atCenterOf(pos);
        ArsenalPayloads.broadcastVfx(sl, "LASER_BEAM", ArsenalMuzzleHelper.pistolMuzzle(player, hand), targetCenter, 0.68f, 9, 0xFF9428, 0x56E8FF);
        ArsenalPayloads.broadcastVfx(sl, "ELECTRIC_SPARK_BURST", targetCenter, targetCenter.add(0, 0.4, 0), 0.95f, 8, 0xFFA838, 0x7AD8F0);
        return true;
    }

    private static void mineAreaSafe(ServerLevel sl, Player player, ItemStack tool, BlockPos origin,
                                     int halfRadius, boolean autoSmelt, boolean directToInvFilterJunk) {
        if (halfRadius <= 0 && !autoSmelt && !directToInvFilterJunk) return;
        for (BlockPos bp : BlockPos.betweenClosed(origin.offset(-halfRadius, -halfRadius, -halfRadius),
                origin.offset(halfRadius, halfRadius, halfRadius))) {
            if (bp.equals(origin) && !autoSmelt && !directToInvFilterJunk) continue;
            if (!canSafelyModifyBlock(sl, player, bp)) continue;
            BlockState st = sl.getBlockState(bp);
            if (st.isAir() || st.getBlock().defaultDestroyTime() > 45.0f) continue;
            List<ItemStack> drops = Block.getDrops(st, sl, bp, null, player, tool);
            sl.removeBlock(bp, false);
            for (ItemStack d : drops) {
                ItemStack out = d;
                if (autoSmelt) {
                    Optional<RecipeHolder<SmeltingRecipe>> rec = sl.getRecipeManager()
                            .getRecipeFor(RecipeType.SMELTING, new SingleRecipeInput(d), sl);
                    if (rec.isPresent()) {
                        ItemStack sm = rec.get().value().getResultItem(sl.registryAccess()).copy();
                        sm.setCount(d.getCount());
                        out = sm;
                    }
                }
                if (directToInvFilterJunk) {
                    if (out.is(Items.COBBLESTONE) || out.is(Items.DIRT) || out.is(Items.GRAVEL) || out.is(Items.COBBLED_DEEPSLATE)) {
                        continue;
                    }
                    if (!player.getInventory().add(out)) {
                        Block.popResource(sl, bp, out);
                    }
                } else {
                    Block.popResource(sl, bp, out);
                }
            }
        }
    }

    private static int fellConnectedTree(ServerLevel sl, Player player, BlockPos start, int maxLogs) {
        Queue<BlockPos> q = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        q.add(start);
        visited.add(start.immutable());
        int broken = 0;
        while (!q.isEmpty() && broken < maxLogs) {
            BlockPos cur = q.poll();
            for (BlockPos nb : BlockPos.betweenClosed(cur.offset(-1, -1, -1), cur.offset(1, 1, 1))) {
                BlockPos imm = nb.immutable();
                if (!visited.add(imm)) continue;
                BlockState st = sl.getBlockState(imm);
                if (st.is(BlockTags.LOGS) && canSafelyModifyBlock(sl, player, imm)) {
                    sl.destroyBlock(imm, true, player);
                    broken++;
                    q.add(imm);
                    if (broken >= maxLogs) break;
                }
            }
        }
        return broken;
    }

    private static void performAgriBeam(ServerLevel sl, Player player, InteractionHand hand, ItemStack stack, BlockPos center) {
        int mode = ArsenalGeoItem.getMode(stack, 3);
        for (BlockPos bp : BlockPos.betweenClosed(center.offset(-2, -1, -2), center.offset(2, 1, 2))) {
            BlockState st = sl.getBlockState(bp);
            if (mode == 0 && st.getBlock() instanceof CropBlock crop && crop.isMaxAge(st)) {
                List<ItemStack> drops = Block.getDrops(st, sl, bp, null);
                sl.setBlock(bp, crop.getStateForAge(0), 3);
                for (ItemStack d : drops) {
                    if (!player.getInventory().add(d)) Block.popResource(sl, bp, d);
                }
            } else if (mode == 1 && (st.is(Blocks.DIRT) || st.is(Blocks.GRASS_BLOCK)) && sl.getBlockState(bp.above()).isAir()) {
                sl.setBlock(bp, Blocks.FARMLAND.defaultBlockState(), 3);
            } else if (mode == 2 && st.getBlock() instanceof BonemealableBlock bm && bm.isValidBonemealTarget(sl, bp, st)) {
                bm.performBonemeal(sl, sl.random, bp, st);
            }
        }
        ArsenalPayloads.broadcastVfx(sl, "AGRI_SCAN", ArsenalMuzzleHelper.rifleMuzzle(player, hand),
                Vec3.atBottomCenterOf(center.above()), 2.5f, 16, 0x40F594, 0xA0FFC3);
    }

    private static boolean laserBuildBlueprint(ServerLevel sl, Player player, InteractionHand hand, ItemStack stack, BlockPos origin) {
        BlockItem mat = null;
        int matSlot = -1;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack s = player.getInventory().getItem(i);
            if (s.getItem() instanceof BlockItem bi && !(bi instanceof ArsenalGeoBlockItem)) {
                mat = bi;
                matSlot = i;
                break;
            }
        }
        if (mat == null && !player.isCreative()) {
            player.displayClientMessage(Component.literal("§c[全息建筑枪] 背包内未找到可用建筑方块！"), true);
            return false;
        }
        Block blockToPlace = mat != null ? mat.getBlock() : Blocks.SMOOTH_QUARTZ;
        int mode = ArsenalGeoItem.getMode(stack, 3);
        int placed = 0;
        Direction facing = player.getDirection();
        Direction right = facing.getClockWise();

        for (int a = -2; a <= 2; a++) {
            for (int b = 0; b < (mode == 1 ? 5 : (mode == 2 ? 5 : 3)); b++) {
                BlockPos target;
                if (mode == 0) {
                    target = origin.relative(right, a).above(b);
                } else if (mode == 1) {
                    target = origin.relative(right, a).relative(facing, b);
                } else {
                    if (Math.abs(a) != 1) continue;
                    target = origin.offset(a, b, 0);
                }
                if (!sl.isInWorldBounds(target) || !sl.getWorldBorder().isWithinBounds(target)) continue;
                if (!sl.getBlockState(target).isAir()) continue;
                if (!player.isCreative()) {
                    ItemStack invStack = player.getInventory().getItem(matSlot);
                    if (invStack.isEmpty()) break;
                    invStack.shrink(1);
                }
                sl.setBlock(target, blockToPlace.defaultBlockState(), 3);
                placed++;
            }
        }
        if (placed > 0) {
            Vec3 center = Vec3.atCenterOf(origin.above());
            ArsenalPayloads.broadcastVfx(sl, "LASER_BEAM", ArsenalMuzzleHelper.pistolMuzzle(player, hand), center, 0.85f, 12, 0x7AD8F0, 0xFFFFFF);
            ArsenalPayloads.broadcastVfx(sl, "DECONSTRUCT_GRID", center, center, 2.4f, 14, 0x7AD8F0, 0x90FFE8);
            sl.playSound(null, origin, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.5f, 1.6f);
            return true;
        }
        return false;
    }

    private static boolean levelTerrainAround(ServerLevel sl, Player player, InteractionHand hand, BlockPos center, int targetY) {
        int ops = 0;
        for (int dx = -3; dx <= 3 && ops < 64; dx++) {
            for (int dz = -3; dz <= 3 && ops < 64; dz++) {
                for (int y = targetY + 1; y <= targetY + 3 && ops < 64; y++) {
                    BlockPos p = new BlockPos(center.getX() + dx, y, center.getZ() + dz);
                    BlockState st = sl.getBlockState(p);
                    if (!st.isAir() && isNaturalTerrain(st) && canSafelyModifyBlock(sl, player, p)) {
                        sl.destroyBlock(p, true, player);
                        ops++;
                    }
                }
                BlockPos floor = new BlockPos(center.getX() + dx, targetY, center.getZ() + dz);
                if (sl.getBlockState(floor).isAir() && sl.isInWorldBounds(floor) && sl.getWorldBorder().isWithinBounds(floor)) {
                    if (player.isCreative() || consumeOneTerrainBlock(player)) {
                        sl.setBlock(floor, Blocks.DIRT.defaultBlockState(), 3);
                        ops++;
                    }
                }
            }
        }
        if (ops > 0) {
            ArsenalPayloads.broadcastVfx(sl, "AGRI_SCAN", ArsenalMuzzleHelper.rifleMuzzle(player, hand),
                    new Vec3(center.getX() + 0.5, targetY + 1.0, center.getZ() + 0.5), 3.2f, 14, 0x7AD8F0, 0xFFA838);
        }
        return ops > 0;
    }

    private static boolean consumeOneTerrainBlock(Player player) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack st = player.getInventory().getItem(i);
            if (st.is(Items.DIRT) || st.is(Items.COBBLESTONE) || st.is(Items.STONE)) {
                st.shrink(1);
                return true;
            }
        }
        return false;
    }

    private static boolean isNaturalTerrain(BlockState st) {
        return st.is(Blocks.DIRT) || st.is(Blocks.GRASS_BLOCK) || st.is(Blocks.STONE)
                || st.is(Blocks.SAND) || st.is(Blocks.GRAVEL) || st.is(Blocks.COBBLESTONE);
    }

    public static boolean canSafelyModifyBlock(ServerLevel sl, Player player, BlockPos pos) {
        if (!sl.isInWorldBounds(pos) || !sl.getWorldBorder().isWithinBounds(pos)) return false;
        if (!sl.mayInteract(player, pos)) return false;
        if (sl.getBlockEntity(pos) != null) return false;
        BlockState state = sl.getBlockState(pos);
        return state.getDestroySpeed(sl, pos) >= 0.0f;
    }

    public static BlockHitResult raytraceBlocks(ServerLevel sl, Player player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(range));
        return sl.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
    }
}
