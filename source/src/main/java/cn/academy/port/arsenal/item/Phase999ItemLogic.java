package cn.academy.port.arsenal.item;

import cn.academy.port.arsenal.ArsenalBalanceCap;
import cn.academy.port.arsenal.ArsenalPayloads;
import cn.academy.port.arsenal.ArsenalSoundChoreographer;
import cn.academy.port.arsenal.ArsenalSounds;
import cn.academy.port.arsenal.ArsenalSpec;
import cn.academy.port.arsenal.PlayerArsenalData;
import cn.academy.port.arsenal.compat.BioHumArsenalBridge;
import cn.academy.port.arsenal.entity.ArsenalCompanionEntity;
import cn.academy.port.arsenal.entity.ArsenalEntities;
import cn.academy.port.arsenal.entity.ArsenalFieldEntity;
import cn.academy.port.arsenal.entity.ArsenalGrappleEntity;
import cn.academy.port.arsenal.menu.SpatialStorageMenu;
import java.util.Comparator;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.AbstractGolem;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FrostedIceBlock;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Complete server-authoritative gameplay mechanics for all 60 Track-C (Magic God 999) cross-world curios.
 */
public final class Phase999ItemLogic {
    private static final ResourceLocation SHRINK_MOD_ID = ResourceLocation.fromNamespaceAndPath("academy", "small_light_scale");

    private Phase999ItemLogic() {}

    public static void onBlockMined(ServerLevel sl, Player player, ItemStack stack, BlockState minedState, BlockPos pos, ArsenalSpec spec) {}

    public static void onMeleeHit(ServerLevel sl, LivingEntity attacker, LivingEntity target, ItemStack stack, ArsenalSpec spec) {
        switch (spec.id()) {
            case "frying_pan" -> {
                sl.playSound(null, target.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.75f, 1.75f);
                Vec3 push = target.position().subtract(attacker.position()).multiply(1, 0, 1).normalize().scale(1.1);
                target.push(push.x, 0.42, push.z);
                target.hurtMarked = true;
                Vec3 hitCenter = target.getBoundingBox().getCenter();
                ArsenalPayloads.broadcastVfx(sl, "CONFETTI_STAR_BURST", hitCenter, hitCenter.add(0, 0.4, 0),
                        1.25f, 9, 0xFFD438, 0xFF5442);
            }
            case "red_brick" -> {
                int dur = ArsenalBalanceCap.clampControlTicksAgainstTarget(target, 40);
                target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, dur, 4));
                target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, dur, 0));
                sl.playSound(null, target.blockPosition(), SoundEvents.DEEPSLATE_BRICKS_BREAK, SoundSource.PLAYERS, 1.0f, 0.85f);
            }
            case "eng_wrench" -> {
                if (target instanceof AbstractGolem || target instanceof ArsenalCompanionEntity) {
                    target.heal(60.0f);
                    Vec3 c = target.getBoundingBox().getCenter();
                    ArsenalPayloads.broadcastVfx(sl, "ELECTRIC_SPARK_BURST", c, c.add(0, 0.4, 0), 1.1f, 9, 0xFFD048, 0x7AD8F0);
                }
            }
            case "red_crowbar" -> {
                if (attacker.isShiftKeyDown() || target.isBlocking()) {
                    if (target instanceof Player tp) tp.disableShield();
                    BioHumArsenalBridge.setHumShield(target, Math.max(0.0f, BioHumArsenalBridge.getHumShield(target) - 85.0f));
                    Vec3 c = target.getBoundingBox().getCenter();
                    ArsenalPayloads.broadcastVfx(sl, "PRISM_REFLECT_FLASH", c, c.add(attacker.getLookAngle()), 1.25f, 9, 0xFF4838, 0xFFFFFF);
                    sl.playSound(null, target.blockPosition(), SoundEvents.SHIELD_BREAK, SoundSource.PLAYERS, 0.9f, 1.1f);
                }
            }
            case "chaos_blades" -> {
                ArsenalSounds.playOn(sl, target, ArsenalSounds.CYBER_KATANA_SLASH, 0.82f, 0.94f);
                sl.playSound(null, target.blockPosition(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.65f, 1.28f);
                if (attacker instanceof Player p) {
                    ArsenalSoundChoreographer.schedulePlayerCue(sl, p, 3, "chaos_melee", ArsenalSounds.CYBER_KATANA_SLASH, 0.68f, 1.14f);
                }
                target.igniteForSeconds(5);
                ArsenalPayloads.broadcastVfx(sl, "SPLINE_SLASH", ArsenalMuzzleHelper.bladeTip(attacker),
                        target.getBoundingBox().getCenter(), 2.3f, 10, 0xFF6620, 0xFFD044);
                for (LivingEntity near : sl.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(2.8),
                        e -> e != attacker && e != target && e.isAlive() && !e.isAlliedTo(attacker))) {
                    near.igniteForSeconds(4);
                    float splash = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage() * 0.5, attacker, near);
                    if (attacker instanceof Player p) near.hurt(sl.damageSources().playerAttack(p), splash);
                }
            }
            case "master_sword" -> {
                ArsenalPayloads.broadcastVfx(sl, "SPLINE_SLASH", ArsenalMuzzleHelper.bladeTip(attacker), target.getBoundingBox().getCenter(), 2.4f, 11, 0x5CE8FF, 0xFFFFFF);
                ArsenalSounds.playOn(sl, target, ArsenalSounds.HOLY_BLADE_SLASH, 0.85f, 1.14f);
                if (attacker instanceof Player p && p.getHealth() >= p.getMaxHealth() * 0.9f) {
                    ScienceItemLogic.fireProjectile(sl, p, "master_sword", "master_beam", spec, 2.05f, 35, 2);
                    ArsenalSoundChoreographer.schedulePlayerCue(sl, p, 3, "master_beam", ArsenalSounds.BABYLON_GATE_CHIME, 0.58f, 1.36f);
                }
            }
            case "lightsaber" -> {
                int mode = ArsenalGeoItem.getMode(stack, 4);
                int c1 = switch (mode) { case 1 -> 0x34FF78; case 2 -> 0xB84CFF; case 3 -> 0xFFD448; default -> 0x3CE8FF; };
                ArsenalPayloads.broadcastVfx(sl, "SPLINE_SLASH", ArsenalMuzzleHelper.bladeTip(attacker), target.getBoundingBox().getCenter(), 2.5f, 11, c1, 0xFFFFFF);
                ArsenalSounds.playOn(sl, target, ArsenalSounds.LIGHTSABER_SWING, 0.92f, 1.28f);
                if (attacker instanceof Player p) {
                    ArsenalSoundChoreographer.schedulePlayerCue(sl, p, 3, "saber_hit", ArsenalSounds.LIGHTSABER_SWING, 0.52f, 0.92f);
                }
                if (mode == 1) {
                    Vec3 kb = target.position().subtract(attacker.position()).multiply(1, 0, 1).normalize().scale(1.1);
                    target.push(kb.x, 0.36, kb.z);
                    target.hurtMarked = true;
                } else if (mode == 2) {
                    float sh = BioHumArsenalBridge.getHumShield(target);
                    if (sh > 0) BioHumArsenalBridge.setHumShield(target, Math.max(0f, sh - 60f));
                    target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 80, 0));
                } else if (mode == 3) {
                    target.igniteForSeconds(4);
                    Vec3 c = target.getBoundingBox().getCenter();
                    ArsenalPayloads.broadcastVfx(sl, "BLADE_IGNITE_FLARE", c.subtract(0, 0.5, 0), c.add(0, 0.8, 0), 1.4f, 10, 0xFFD448, 0xFFFFFF);
                } else {
                    Vec3 c = target.getBoundingBox().getCenter();
                    ArsenalPayloads.broadcastVfx(sl, "ELECTRIC_SPARK_BURST", c, c.add(0, 0.4, 0), 1.2f, 8, 0x3CE8FF, 0xFFFFFF);
                }
            }
            case "rebellion_sword" -> {
                target.push(0.0, 0.58, 0.0);
                target.hurtMarked = true;
                ArsenalPayloads.broadcastVfx(sl, "SPLINE_SLASH", ArsenalMuzzleHelper.bladeTip(attacker), target.getBoundingBox().getCenter(), 2.6f, 11, 0xFF3850, 0xFFB078);
                ArsenalSounds.playOn(sl, target, ArsenalSounds.CYBER_KATANA_SLASH, 0.88f, 0.82f);
                if (attacker instanceof Player p) {
                    ArsenalSoundChoreographer.schedulePlayerCue(sl, p, 3, "rebellion_hit", ArsenalSounds.CYBER_KATANA_SLASH, 0.62f, 1.12f);
                }
            }
            case "dark_moon_gs" -> {
                ArsenalPayloads.broadcastVfx(sl, "SPLINE_SLASH", ArsenalMuzzleHelper.bladeTip(attacker), target.getBoundingBox().getCenter(), 2.8f, 12, 0x62E6FF, 0xD8F8FF);
                ArsenalSounds.playOn(sl, target, ArsenalSounds.HOLY_BLADE_SLASH, 0.90f, 0.82f);
                if (attacker.getPersistentData().getLong("ArsenalDarkMoonUntil") > sl.getGameTime() && attacker instanceof Player p) {
                    ScienceItemLogic.fireProjectile(sl, p, "dark_moon_gs", "moon_wave", spec, 1.95f, 38, 3);
                    ArsenalSoundChoreographer.schedulePlayerCue(sl, p, 3, "dark_moon_wave", ArsenalSounds.ZEROONE_ZEA_MATRIX, 0.65f, 1.34f);
                }
            }
            default -> {}
        }
    }

    public static boolean onInteractEntity(ServerLevel sl, Player player, LivingEntity target, ItemStack stack, InteractionHand hand, ArsenalSpec spec) {
        if ("eng_wrench".equals(spec.id()) && (target instanceof AbstractGolem || target instanceof ArsenalCompanionEntity)) {
            target.heal(80.0f);
            target.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 1));
            sl.playSound(null, target.blockPosition(), SoundEvents.ANVIL_USE, SoundSource.PLAYERS, 0.65f, 1.45f);
            Vec3 c = target.getBoundingBox().getCenter();
            ArsenalPayloads.broadcastVfx(sl, "ELECTRIC_SPARK_BURST", ArsenalMuzzleHelper.bladeTip(player, hand), c, 1.25f, 10, 0xFFD048, 0x7AD8F0);
            return true;
        }
        return false;
    }

    public static boolean onUseBlock(ServerLevel sl, Player player, UseOnContext ctx, ArsenalSpec spec) {
        BlockPos pos = ctx.getClickedPos();
        ItemStack stack = ctx.getItemInHand();
        switch (spec.id()) {
            case "plastic_chair" -> {
                BlockPos placeAt = pos.relative(ctx.getClickedFace());
                var chair = ArsenalEntities.FIELD.get().create(sl);
                if (chair != null) {
                    float yaw = player.getYRot();
                    chair.moveTo(placeAt.getX() + 0.5, placeAt.getY(), placeAt.getZ() + 0.5, yaw, 0.0f);
                    chair.yRotO = yaw;
                    chair.configure(player.getUUID(), "plastic_chair", "plastic_chair", 1.2f, 12_000, 0);
                    sl.addFreshEntity(chair);
                    player.startRiding(chair, true);
                    if (!player.isCreative()) stack.shrink(1);
                    sl.playSound(null, placeAt, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.9f, 0.95f);
                    ArsenalPayloads.broadcastVfx(sl, "STORM_AURA_RING", Vec3.atBottomCenterOf(placeAt).add(0, 0.1, 0),
                            Vec3.atBottomCenterOf(placeAt).add(0, 1.5, 0), 1.8f, 16, 0x68C8FF, 0xE8F6FF);
                    return true;
                }
                return false;
            }
            case "red_crowbar" -> {
                BlockState st = sl.getBlockState(pos);
                if (st.getBlock() instanceof DoorBlock door) {
                    door.setOpen(player, sl, st, pos, !st.getValue(DoorBlock.OPEN));
                    return true;
                }
                return false;
            }
            case "alchemy_watch" -> {
                if (player.isShiftKeyDown()) {
                    int m = ArsenalGeoItem.cycleMode(stack, 3);
                    String label = switch (m) { case 0 -> "掩体石墙"; case 1 -> "前伸石桥"; default -> "破阵地刺冲击"; };
                    player.displayClientMessage(Component.literal("§b[炼金怀表] 无阵炼成术式: " + label), true);
                    return true;
                }
                return performPocketWatchTransmute(sl, player, ctx.getHand(), pos.relative(ctx.getClickedFace()), ArsenalGeoItem.getMode(stack, 3), spec);
            }
            case "beat_speaker" -> {
                BlockPos placeAt = pos.relative(ctx.getClickedFace());
                var spk = ArsenalEntities.FIELD.get().create(sl);
                if (spk != null) {
                    float spkYaw = player.getYRot() + 180.0f;
                    spk.moveTo(placeAt.getX() + 0.5, placeAt.getY(), placeAt.getZ() + 0.5, spkYaw, 0.0f);
                    spk.yRotO = spkYaw;
                    spk.configure(player.getUUID(), "beat_speaker", "beat_speaker", 12.0f, 600, 0);
                    sl.addFreshEntity(spk);
                    // Short 14-tick placement pop (live rhythmic equalizer & bass waves render directly on FieldRenderer!)
                    Vec3 center = Vec3.atBottomCenterOf(placeAt).add(0, 0.65, 0);
                    ArsenalPayloads.broadcastVfx(sl, "CONFETTI_STAR_BURST", center, center.add(0, 0.6, 0),
                            1.5f, 14, 0x38F2FF, 0xFF48D4);
                    return true;
                }
                return false;
            }
            case "anywhere_door" -> {
                var data = PlayerArsenalData.get(player);
                if (player.isShiftKeyDown() || data.anywhereTarget == null) {
                    String dim = sl.dimension().location().toString();
                    data.anywhereTarget = new PlayerArsenalData.SavedAnchor(dim, pos.above(), "任意门终点");
                    PlayerArsenalData.saveToPlayer(player);
                    player.displayClientMessage(Component.literal("§d[任意门] 已绑定推门目的地: " + pos.above().toShortString()), true);
                    return true;
                }
                BlockPos placeAt = pos.relative(ctx.getClickedFace());
                var door = ArsenalEntities.FIELD.get().create(sl);
                if (door != null) {
                    door.moveTo(placeAt.getX() + 0.5, placeAt.getY(), placeAt.getZ() + 0.5, player.getYRot() + 180.0f, 0.0f);
                    door.configure(player.getUUID(), "anywhere_door", "anywhere_door", 1.5f, 600, 0);
                    door.setTeleportDestination(data.anywhereTarget.dimension(), data.anywhereTarget.pos());
                    sl.addFreshEntity(door);
                    Vec3 doorCenter = Vec3.atBottomCenterOf(placeAt).add(0, 1.1, 0);
                    ArsenalPayloads.broadcastVfx(sl, "SPATIAL_DOOR_SHIMMER", doorCenter,
                            doorCenter.subtract(player.getLookAngle().multiply(1, 0, 1)), 1.35f, 16, 0xFF7AD4, 0x98DCFF);
                    sl.playSound(null, placeAt, SoundEvents.WOODEN_DOOR_OPEN, SoundSource.PLAYERS, 1.0f, 1.15f);
                    return true;
                }
                return false;
            }
            default -> {
                return false;
            }
        }
    }

    public static boolean onRightClick(ServerLevel sl, Player player, ItemStack stack, InteractionHand hand, ArsenalSpec spec) {
        String id = spec.id();
        switch (id) {
            case "plastic_chair" -> {
                var chair = ArsenalEntities.FIELD.get().create(sl);
                if (chair != null) {
                    float yaw = player.getYRot();
                    chair.moveTo(player.getX(), player.getY(), player.getZ(), yaw, 0.0f);
                    chair.yRotO = yaw;
                    chair.configure(player.getUUID(), "plastic_chair", "plastic_chair", 1.2f, 12_000, 0);
                    sl.addFreshEntity(chair);
                    player.startRiding(chair, true);
                    if (!player.isCreative()) stack.shrink(1);
                    sl.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.9f, 0.95f);
                    ArsenalPayloads.broadcastVfx(sl, "STORM_AURA_RING", player.position().add(0, 0.1, 0),
                            player.position().add(0, 1.5, 0), 1.8f, 16, 0x68C8FF, 0xE8F6FF);
                    return true;
                }
                return false;
            }
            case "rubber_chicken" -> {
                for (Monster m : sl.getEntitiesOfClass(Monster.class, player.getBoundingBox().inflate(10.0), Entity::isAlive)) {
                    if (BioHumArsenalBridge.getTierRank(m) > 2) continue;
                    m.setTarget(null);
                    Vec3 away = m.position().subtract(player.position()).multiply(1, 0, 1).normalize();
                    m.getNavigation().moveTo(m.getX() + away.x * 10.0, m.getY(), m.getZ() + away.z * 10.0, 1.45);
                    m.push(away.x * 0.5, 0.25, away.z * 0.5);
                    m.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 60, 0));
                }
                sl.playSound(null, player.blockPosition(), SoundEvents.CHICKEN_HURT, SoundSource.PLAYERS, 1.2f, 0.65f);
                Vec3 beak = ArsenalMuzzleHelper.handEmitter(player, hand);
                ArsenalPayloads.broadcastVfx(sl, "DIRECTIONAL_SONIC_CONE", beak, player.getEyePosition().add(player.getLookAngle().scale(8.5)),
                        6.2f, 18, 0xFFEC6C, 0xFF6094);
                return true;
            }
            case "red_brick" -> {
                ScienceItemLogic.fireProjectile(sl, player, hand, "red_brick", "red_brick", spec, 1.35f, 80, 0);
                if (!player.isCreative()) stack.shrink(1);
                return true;
            }
            case "glow_basketball" -> {
                if (player.isShiftKeyDown()) {
                    ScienceItemLogic.fireProjectile(sl, player, hand, "glow_basketball", "glow_basketball", spec, 1.55f, 80, 0);
                } else {
                    Vec3 handPos = ArsenalMuzzleHelper.thrownOrigin(player, hand);
                    ArsenalPayloads.broadcastVfx(sl, "SPLINE_RIBBON", handPos, player.position().add(0, 0.1, 0),
                            0.45f, 8, 0xFF9E32, 0x58E4FF);
                    sl.playSound(null, player.blockPosition(), SoundEvents.SLIME_JUMP, SoundSource.PLAYERS, 0.8f, 1.4f);
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 0));
                }
                return true;
            }
            case "herb_spray" -> {
                player.heal(16.0f);
                player.removeEffect(MobEffects.POISON);
                player.removeEffect(MobEffects.WITHER);
                player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 200, 1));
                Vec3 nozzle = ArsenalMuzzleHelper.handEmitter(player, hand);
                ArsenalPayloads.broadcastVfx(sl, "NANO_MIST_SPRAY", nozzle, player.getEyePosition().add(player.getLookAngle().scale(2.4)),
                        1.2f, 16, 0x4CFF88, 0xB6FFCC);
                if (!player.isCreative()) stack.shrink(1);
                return true;
            }
            case "ident_disc" -> {
                ScienceItemLogic.fireProjectile(sl, player, hand, "ident_disc", "ident_disc", spec, 1.95f, 90, 4);
                return true;
            }
            case "odm_gear" -> {
                if (player.isShiftKeyDown()) {
                    Vec3 fwd = player.getLookAngle().normalize();
                    player.push(fwd.x * 1.1, 0.35, fwd.z * 1.1);
                    player.hurtMarked = true;
                    player.fallDistance = 0.0f;
                    for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(3.5),
                            e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
                        float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage(), player, foe);
                        foe.hurt(sl.damageSources().playerAttack(player), dmg);
                    }
                    ArsenalPayloads.broadcastVfx(sl, "GALE_CRESCENT", ArsenalMuzzleHelper.bladeTip(player, hand),
                            player.position().add(fwd.scale(2.5)).add(0, 1.0, 0), 2.8f, 12, 0xE8F6FF, 0x7AD8F0);
                } else {
                    ScienceItemLogic.spawnGrapple(sl, player, hand, 0xD2E4F4, 1.55, false, false,
                            ArsenalGrappleEntity.STYLE_ODM_WAIST);
                }
                return true;
            }
            case "alchemy_watch" -> {
                return performPocketWatchTransmute(sl, player, hand, player.blockPosition().relative(player.getDirection(), 2),
                        ArsenalGeoItem.getMode(stack, 3), spec);
            }
            case "dragon_radar" -> {
                int zoom = player.isShiftKeyDown() ? ArsenalGeoItem.cycleMode(stack, 3) : ArsenalGeoItem.getMode(stack, 3);
                double r = zoom == 0 ? 32.0 : (zoom == 1 ? 64.0 : 120.0);
                int targets = sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(r),
                        e -> e != player && e.isAlive() && (BioHumArsenalBridge.getTierRank(e) >= 3 || e.getMaxHealth() >= 100)).size();
                sl.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_PLING.value(), SoundSource.PLAYERS, 0.8f, 1.75f);
                Vec3 screen = ArsenalMuzzleHelper.handEmitter(player, hand);
                Vec3 fwd = player.getLookAngle().multiply(1, 0, 1).normalize();
                ArsenalPayloads.broadcastVfx(sl, "RADAR_SWEEP_WAVE", screen, screen.add(fwd.scale(2.4)),
                        (float) Math.min(2.8, 1.3 + zoom * 0.65), 18, 0x38FF8C, 0xE8FF78);
                player.displayClientMessage(Component.literal(String.format("§a[龙珠雷达 · %.0fm档] 嘀嘀！侦测到 %d 处高能反应", r, targets)), true);
                return true;
            }
            case "shinobi_arm" -> {
                if (player.isShiftKeyDown()) {
                    int m = ArsenalGeoItem.cycleMode(stack, 3);
                    String s = switch (m) { case 0 -> "忍义手飞索"; case 1 -> "机关铁伞弹反"; default -> "吹火筒烈焰爆喷"; };
                    player.displayClientMessage(Component.literal("§6[机关义手] 忍具切换: " + s), true);
                    return true;
                }
                int mode = ArsenalGeoItem.getMode(stack, 3);
                if (mode == 0) {
                    int style = ArsenalMuzzleHelper.isRightHand(player, hand)
                            ? ArsenalGrappleEntity.STYLE_RIGHT_WRIST : ArsenalGrappleEntity.STYLE_LEFT_WRIST;
                    ScienceItemLogic.spawnGrapple(sl, player, hand, 0xB89B72, 1.5, false, false, style);
                } else if (mode == 1) {
                    player.getPersistentData().putLong("ArsenalParryWindowUntil", sl.getGameTime() + 18L);
                    for (Projectile p : sl.getEntitiesOfClass(Projectile.class, player.getBoundingBox().inflate(3.5), pr -> pr.getOwner() != player)) {
                        p.setDeltaMovement(p.getDeltaMovement().scale(-1.2));
                        p.setOwner(player);
                    }
                    Vec3 wrist = ArsenalMuzzleHelper.wristEmitter(player, hand);
                    ArsenalPayloads.broadcastVfx(sl, "PRISM_REFLECT_FLASH", wrist,
                            wrist.add(player.getLookAngle().scale(1.2)), 1.35f, 10, 0xFFD078, 0xFFFFFF);
                    sl.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.0f, 1.25f);
                } else {
                    Vec3 wrist = ArsenalMuzzleHelper.wristEmitter(player, hand);
                    Vec3 cone = wrist.add(player.getLookAngle().scale(3.4));
                    for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, new AABB(cone, cone).inflate(2.8),
                            e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
                        foe.igniteForSeconds(5);
                        float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage(), player, foe);
                        foe.hurt(sl.damageSources().playerAttack(player), dmg);
                    }
                    ArsenalPayloads.broadcastVfx(sl, "ROCKET_BLAST_CONE", wrist, cone, 1.85f, 12, 0xFF5A24, 0xFFE27A);
                }
                return true;
            }
            case "megaphone" -> {
                Vec3 fwd = player.getLookAngle().normalize();
                for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(8.0),
                        e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
                    float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage(), player, foe);
                    foe.hurt(sl.damageSources().sonicBoom(player), dmg);
                    Vec3 kb = foe.position().subtract(player.position()).normalize().scale(1.45);
                    foe.push(kb.x, 0.4, kb.z);
                    foe.hurtMarked = true;
                }
                for (Projectile p : sl.getEntitiesOfClass(Projectile.class, player.getBoundingBox().inflate(8.0), pr -> pr.getOwner() != player)) {
                    p.discard();
                }
                BlockPos c = player.blockPosition();
                for (BlockPos bp : BlockPos.betweenClosed(c.offset(-5, -2, -5), c.offset(5, 3, 5))) {
                    if (sl.getBlockState(bp).getBlock() instanceof WebBlock) sl.destroyBlock(bp, true);
                }
                Vec3 horn = ArsenalMuzzleHelper.pistolMuzzle(player, hand);
                ArsenalPayloads.broadcastVfx(sl, "DIRECTIONAL_SONIC_CONE", horn, player.getEyePosition().add(fwd.scale(8.0)),
                        6.5f, 18, 0xFF5C5C, 0x5CE8FF);
                return true;
            }
            case "slacker_pillow" -> {
                player.heal(18.0f);
                player.getFoodData().eat(6, 0.6f);
                player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 80, 2));
                ArsenalPayloads.broadcastVfx(sl, "DREAM_CLOUD_AURA", player.position(), player.position().add(0, 2.0, 0), 1.8f, 22, 0x9CEBFF, 0xFFE6FA);
                player.displayClientMessage(Component.literal("§b[摸鱼抱枕] Zzz... 原地小憩焕发精神！(未更改重生点)"), true);
                return true;
            }
            case "bat_grapple" -> {
                int style = ArsenalMuzzleHelper.isRightHand(player, hand)
                        ? ArsenalGrappleEntity.STYLE_RIGHT_PISTOL : ArsenalGrappleEntity.STYLE_LEFT_PISTOL;
                ScienceItemLogic.spawnGrapple(sl, player, hand, 0xFFD040, 1.65, true, false, style);
                return true;
            }
            case "rocket_jumper" -> {
                Vec3 look = player.getLookAngle().normalize();
                Vec3 recoil = look.scale(-1.55);
                player.setDeltaMovement(player.getDeltaMovement().x + recoil.x, Math.max(0.85, recoil.y * 1.15), player.getDeltaMovement().z + recoil.z);
                player.hurtMarked = true;
                player.fallDistance = 0.0f;
                player.getPersistentData().putLong("ArsenalNoFallUntil", sl.getGameTime() + 140L);
                Vec3 muz = ArsenalMuzzleHelper.rifleMuzzle(player, hand);
                ArsenalPayloads.broadcastVfx(sl, "ROCKET_BLAST_CONE", muz, muz.add(look.scale(3.6)),
                        2.1f, 12, 0xFF7E24, 0xFFF0A8);
                sl.playSound(null, player.blockPosition(), SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, 1.0f, 0.85f);
                return true;
            }
            case "capture_ball" -> {
                var proj = ArsenalEntities.PROJECTILE.get().create(sl);
                if (proj != null) {
                    Vec3 orig = ArsenalMuzzleHelper.thrownOrigin(player, hand);
                    Vec3 aim = player.getEyePosition().add(player.getLookAngle().normalize().scale(22.0));
                    Vec3 dir = aim.subtract(orig).normalize();
                    proj.moveTo(orig.x, orig.y, orig.z, player.getYRot(), player.getXRot());
                    proj.configure(player, "capture_ball", "capture_ball", spec.tier(), 0.0f, 80, 0);
                    CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
                    if (cd != null && cd.copyTag().contains("CapturedType")) {
                        proj.setCapturedPayload(cd.copyTag());
                    }
                    proj.setDeltaMovement(dir.scale(1.45));
                    sl.addFreshEntity(proj);
                    if (!player.isCreative()) stack.shrink(1);
                    return true;
                }
                return false;
            }
            case "lightsaber" -> {
                if (player.isShiftKeyDown()) {
                    int c = ArsenalGeoItem.cycleMode(stack, 4);
                    int rgb = switch (c) { case 1 -> 0x34FF78; case 2 -> 0xB84CFF; case 3 -> 0xFFD448; default -> 0x3CE8FF; };
                    String col = switch (c) { case 0 -> "§b天行者湛蓝"; case 1 -> "§a绝地翠绿"; case 2 -> "§d温杜紫晶"; default -> "§6圣殿耀金"; };
                    player.displayClientMessage(Component.literal("[等离子光剑] 凯伯水晶调谐: " + col), true);
                    sl.playSound(null, player.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 0.8f, 1.6f);
                    Vec3 hilt = ArsenalMuzzleHelper.bladeTip(player, hand);
                    ArsenalPayloads.broadcastVfx(sl, "BLADE_IGNITE_FLARE", hilt, hilt.add(player.getLookAngle().scale(0.85)), 0.75f, 8, rgb, 0xFFFFFF);
                    return true;
                }
                CustomData cd = stack.get(DataComponents.CUSTOM_DATA);
                CompoundTag tag = cd == null ? new CompoundTag() : cd.copyTag();
                boolean current = !tag.contains("ArsenalIgnited") || tag.getBoolean("ArsenalIgnited");
                boolean next = !current;
                tag.putBoolean("ArsenalIgnited", next);
                stack.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
                int mode = ArsenalGeoItem.getMode(stack, 4);
                int rgb = switch (mode) { case 1 -> 0x34FF78; case 2 -> 0xB84CFF; case 3 -> 0xFFD448; default -> 0x3CE8FF; };
                ArsenalSounds.playOn(sl, player, ArsenalSounds.LIGHTSABER_SWING, 0.88f, next ? 1.18f : 0.76f);
                ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 3, "saber_toggle",
                        ArsenalSounds.ZEROONE_ZEA_MATRIX, 0.45f, next ? 1.48f : 0.82f);
                Vec3 hilt = ArsenalMuzzleHelper.bladeTip(player, hand);
                ArsenalPayloads.broadcastVfx(sl, "BLADE_IGNITE_FLARE", hilt,
                        hilt.add(player.getLookAngle().scale(next ? 1.05 : 0.45)), next ? 0.9f : 0.5f, 8, rgb, 0xFFFFFF);
                player.displayClientMessage(Component.literal(next ? "§b[等离子光剑] 光刃已展开" : "§7[等离子光剑] 光刃已收束"), true);
                return true;
            }
            case "portal_gun" -> {
                return firePortalGun(sl, player, hand, player.isShiftKeyDown());
            }
            case "gravity_gun" -> {
                return useGravityGun(sl, player, hand, spec);
            }
            case "zanpakuto" -> {
                ScienceItemLogic.fireProjectile(sl, player, hand, "zanpakuto", "zanpakuto_wave", spec, 2.05f, 36, 3);
                ArsenalPayloads.broadcastVfx(sl, "SPLINE_SLASH", ArsenalMuzzleHelper.bladeTip(player, hand),
                        player.getEyePosition().add(player.getLookAngle().scale(8.0)), 2.8f, 14, 0xFF2244, 0xFF9AB0);
                ArsenalSounds.playOn(sl, player, ArsenalSounds.CYBER_KATANA_SLASH, 0.96f, 0.92f);
                ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 2, "zanpakuto", ArsenalSounds.HOLY_BLADE_SLASH, 0.90f, 1.16f);
                ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 9, "zanpakuto", ArsenalSounds.RAILGUN_COIN_FLICK, 0.50f, 0.74f);
                return true;
            }
            case "elder_wand" -> {
                if (player.isShiftKeyDown()) {
                    int m = ArsenalGeoItem.cycleMode(stack, 4);
                    String sp = switch (m) { case 0 -> "荧光闪烁 (Lumos)"; case 1 -> "除你武器 (Expelliarmus)"; case 2 -> "幻影移形 (Apparition)"; default -> "呼神护卫 (Expecto Patronum)"; };
                    player.displayClientMessage(Component.literal("§b[老魔杖] 当前咒语: " + sp), true);
                    return true;
                }
                return castElderWandSpell(sl, player, hand, ArsenalGeoItem.getMode(stack, 4), spec);
            }
            case "one_ring" -> {
                boolean active = !player.getPersistentData().getBoolean("ArsenalOneRingActive");
                player.getPersistentData().putBoolean("ArsenalOneRingActive", active);
                if (active) {
                    player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 60, 0, true, false));
                    player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 120, 0, true, false));
                    ArsenalPayloads.broadcastVfx(sl, "ONE_RING_WRAITH_AURA",
                            player.position(), player.position().add(0, 1.85, 0), 1.45f, 36, 0xFFB028, 0xFF5418);
                    ArsenalSounds.playOn(sl, player, ArsenalSounds.SPATIAL_CHRONOS_PULSE, 0.82f, 0.76f);
                } else {
                    player.removeEffect(MobEffects.INVISIBILITY);
                }
                player.displayClientMessage(Component.literal(active ? "§e[隐匿魔戒] 已踏入幽影视界..." : "§7[隐匿魔戒] 已摘下魔戒"), true);
                return true;
            }
            case "chaos_blades" -> {
                LivingEntity target = sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().expandTowards(player.getLookAngle().scale(12.0)).inflate(2.0),
                        e -> e != player && e.isAlive() && !e.isAlliedTo(player)).stream().min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
                if (target != null) {
                    Vec3 pull = player.position().subtract(target.position()).normalize().scale(1.4);
                    target.push(pull.x, 0.35, pull.z);
                    target.hurtMarked = true;
                    target.igniteForSeconds(5);
                    float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage(), player, target);
                    target.hurt(sl.damageSources().playerAttack(player), dmg);
                    ArsenalPayloads.broadcastVfx(sl, "SPLINE_RIBBON", ArsenalMuzzleHelper.bladeTip(player, hand), target.getBoundingBox().getCenter(), 1.2f, 14, 0xFF6620, 0xFFD044);
                    ArsenalSounds.playOn(sl, player, ArsenalSounds.CYBER_KATANA_SLASH, 0.90f, 1.15f);
                    ArsenalSoundChoreographer.scheduleWorldCue(sl, player, 3, "chaos_pull", target.position(), ArsenalSounds.ZEROONE_ARMOR_SNAP, 0.85f, 1.20f);
                    ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 6, "chaos_pull", ArsenalSounds.EXCALIBUR_TORRENT, 0.62f, 1.36f);
                    return true;
                }
                return false;
            }
            case "master_sword" -> {
                for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(4.2),
                        e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
                    double raw = foe.getType().is(EntityTypeTags.UNDEAD) ? spec.baseDamage() * 1.35 : spec.baseDamage();
                    float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), raw, player, foe);
                    foe.hurt(sl.damageSources().playerAttack(player), dmg);
                }
                Vec3 fwd = player.getLookAngle().multiply(1, 0, 1).normalize();
                ArsenalPayloads.broadcastVfx(sl, "GALE_CRESCENT", ArsenalMuzzleHelper.bladeTip(player, hand),
                        player.position().add(fwd.scale(3.2)).add(0, 1.0, 0), 3.6f, 13, 0x5CE8FF, 0xFFFFFF);
                ScienceItemLogic.fireProjectile(sl, player, hand, "master_sword", "master_beam", spec, 2.10f, 40, 3);
                ArsenalSounds.playOn(sl, player, ArsenalSounds.HOLY_BLADE_SLASH, 0.94f, 1.04f);
                ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 2, "master_spin", ArsenalSounds.HOLY_BLADE_SLASH, 0.88f, 1.24f);
                ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 4, "master_spin", ArsenalSounds.BABYLON_GATE_CHIME, 0.74f, 1.35f);
                return true;
            }
            case "small_light" -> {
                Vec3 lampMuzzle = ArsenalMuzzleHelper.pistolMuzzle(player, hand);
                if (player.isShiftKeyDown()) {
                    boolean shrunk = toggleEntityShrink(player);
                    if (shrunk) {
                        player.getPersistentData().putLong("ArsenalShrinkUntil", sl.getGameTime() + 400L);
                        player.displayClientMessage(Component.literal("§b[缩小灯] 已切换自身微缩体型 (20秒)！"), true);
                    } else {
                        player.getPersistentData().remove("ArsenalShrinkUntil");
                    }
                    ArsenalPayloads.broadcastVfx(sl, "SHRINK_SPOTLIGHT_CONE", lampMuzzle, player.position().add(0, 0.9, 0), 0.95f, 16, 0xFFD84A, 0xFFF8C8);
                    return true;
                }
                LivingEntity hit = findAimedLiving(sl, player, 16.0);
                Vec3 beamEnd = hit != null ? hit.getBoundingBox().getCenter() : player.getEyePosition().add(player.getLookAngle().scale(9.5));
                ArsenalPayloads.broadcastVfx(sl, "SHRINK_SPOTLIGHT_CONE", lampMuzzle, beamEnd, 1.25f, 16, 0xFFD84A, 0xFFF8C8);
                if (hit != null && BioHumArsenalBridge.getTierRank(hit) <= 3) {
                    toggleEntityShrink(hit);
                    hit.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 300, 1));
                }
                return true;
            }
            case "neuralyzer" -> {
                for (Mob mob : sl.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(14.0), Entity::isAlive)) {
                    if (BioHumArsenalBridge.getTierRank(mob) <= 3) {
                        mob.setTarget(null);
                        mob.setLastHurtByMob(null);
                    }
                }
                Vec3 tip = ArsenalMuzzleHelper.handEmitter(player, hand);
                ArsenalPayloads.broadcastVfx(sl, "NEURALYZER_FLASH", tip, player.getEyePosition().add(player.getLookAngle().scale(3.2)), 1.6f, 10, 0xFF2B4A, 0xD8F6FF);
                sl.playSound(null, player.blockPosition(), SoundEvents.FIREWORK_ROCKET_TWINKLE, SoundSource.PLAYERS, 1.0f, 1.6f);
                return true;
            }
            case "vibranium_shield" -> {
                ScienceItemLogic.fireProjectile(sl, player, hand, "vibranium_shield", "vibranium_shield", spec, 1.95f, 90, 4);
                return true;
            }
            case "summon_flute" -> {
                var wolf = ArsenalEntities.COMPANION.get().create(sl);
                if (wolf != null) {
                    Vec3 fwd = player.getLookAngle().multiply(1, 0, 1);
                    fwd = fwd.lengthSqr() > 1e-4 ? fwd.normalize() : new Vec3(0, 0, 1);
                    Vec3 spawnAt = player.position().add(fwd.scale(2.35));
                    wolf.moveTo(spawnAt.x, player.getY(), spawnAt.z, player.getYRot(), 0.0f);
                    wolf.configure(player, "astral_wolf", "summon_flute", 1200, 1200.0f, 450.0f);
                    sl.addFreshEntity(wolf);
                    if (player.isShiftKeyDown()) {
                        player.startRiding(wolf);
                    }
                    ArsenalPayloads.broadcastVfx(sl, "DREAM_CLOUD_AURA",
                            spawnAt, spawnAt.add(0, 1.65, 0), 1.65f, 22, 0x58ECFF, 0xFFE680);
                    sl.playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_FLUTE.value(), SoundSource.PLAYERS, 1.0f, 1.25f);
                    return true;
                }
                return false;
            }
            case "gatling_buddha" -> {
                Vec3 muz = ArsenalMuzzleHelper.rifleMuzzle(player, hand);
                float spd = ArsenalGunSystem.muzzleSpeedOrDefault("gatling_buddha", 4.6f);
                for (int i = 0; i < 2; i++) {
                    var proj = ArsenalEntities.PROJECTILE.get().create(sl);
                    if (proj == null) continue;
                    Vec3 dir = Vec3.directionFromRotation(
                            player.getXRot() + (sl.random.nextFloat() - 0.5f) * 1.5f,
                            player.getYRot() + (sl.random.nextFloat() - 0.5f) * 1.5f);
                    proj.moveTo(muz.x, muz.y, muz.z, player.getYRot(), player.getXRot());
                    proj.configure(player, "gatling_buddha", "coil_bolt", spec.tier(), (float) (spec.baseDamage() * 0.48), 32, 0);
                    proj.setDeltaMovement(dir.scale(spd));
                    sl.addFreshEntity(proj);
                }
                ArsenalSounds.playOn(sl, player, ArsenalSounds.PULSE_HELIX_FIRE, 0.70f, 1.24f + sl.random.nextFloat() * 0.08f);
                return true;
            }
            case "rebellion_sword" -> {
                ArsenalPayloads.broadcastVfx(sl, "SPLINE_SLASH", ArsenalMuzzleHelper.bladeTip(player, hand), player.getEyePosition().add(player.getLookAngle().scale(4.5)), 2.8f, 11, 0xFF3850, 0xFFD27A);
                ScienceItemLogic.fireProjectile(sl, player, hand, "rebellion_sword", "rebellion_spin", spec, 1.65f, 95, 0);
                ArsenalSounds.playOn(sl, player, ArsenalSounds.CYBER_KATANA_SLASH, 0.95f, 0.84f);
                ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 3, "rebellion_throw", ArsenalSounds.HOLY_BLADE_SLASH, 0.78f, 1.16f);
                return true;
            }
            case "psi_blades" -> {
                LivingEntity target = findAimedLiving(sl, player, 11.0);
                if (target != null) {
                    Vec3 behind = target.position().subtract(target.getLookAngle().multiply(1, 0, 1).normalize().scale(1.4));
                    ArsenalPayloads.broadcastVfx(sl, "SPLINE_RIBBON", player.position().add(0, 1, 0), behind.add(0, 1, 0), 1.0f, 14, 0x30E8FF, 0xFFFFFF);
                    ArsenalSounds.playOn(sl, player, ArsenalSounds.SPATIAL_CHRONOS_PULSE, 0.78f, 1.45f);
                    player.teleportTo(behind.x, target.getY(), behind.z);
                    float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage() * 1.15, player, target);
                    target.hurt(sl.damageSources().playerAttack(player), dmg);
                    ArsenalPayloads.broadcastVfx(sl, "SPLINE_SLASH", ArsenalMuzzleHelper.wristEmitter(player, hand),
                            target.getBoundingBox().getCenter(), 2.1f, 10, 0x30E8FF, 0xFFFFFF);
                    ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 2, "psi_backstab", ArsenalSounds.CYBER_KATANA_SLASH, 0.92f, 1.38f);
                    return true;
                }
                return false;
            }
            case "pulse_rifle" -> {
                Vec3 muz = ArsenalMuzzleHelper.rifleMuzzle(player, hand);
                if (player.isShiftKeyDown()) {
                    for (int i = -1; i <= 1; i++) {
                        var proj = ArsenalEntities.PROJECTILE.get().create(sl);
                        if (proj == null) continue;
                        Vec3 dir = Vec3.directionFromRotation(player.getXRot(), player.getYRot() + i * 4.5f);
                        proj.moveTo(muz.x, muz.y, muz.z, player.getYRot(), player.getXRot());
                        proj.configure(player, "pulse_rifle", "pulse_missile", spec.tier(), (float) (spec.baseDamage() * 0.45), 50, 0);
                        proj.setDeltaMovement(dir.scale(3.4));
                        sl.addFreshEntity(proj);
                    }
                    ArsenalSounds.playOn(sl, player, ArsenalSounds.PULSE_HELIX_FIRE, 0.90f, 0.92f);
                    ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 2, "pulse_helix", ArsenalSounds.PULSE_HELIX_FIRE, 0.84f, 1.04f);
                    player.getCooldowns().addCooldown(stack.getItem(), 22);
                } else {
                    float spd = ArsenalGunSystem.muzzleSpeedOrDefault("pulse_rifle", 4.5f);
                    var proj = ArsenalEntities.PROJECTILE.get().create(sl);
                    if (proj != null) {
                        Vec3 dir = Vec3.directionFromRotation(
                                player.getXRot() + (sl.random.nextFloat() - 0.5f) * 0.85f,
                                player.getYRot() + (sl.random.nextFloat() - 0.5f) * 0.85f);
                        proj.moveTo(muz.x, muz.y, muz.z, player.getYRot(), player.getXRot());
                        proj.configure(player, "pulse_rifle", "coil_bolt", spec.tier(), (float) spec.baseDamage(), 32, 0);
                        proj.setDeltaMovement(dir.scale(spd));
                        sl.addFreshEntity(proj);
                    }
                    ArsenalSounds.playOn(sl, player, ArsenalSounds.PULSE_HELIX_FIRE, 0.78f, 1.22f + sl.random.nextFloat() * 0.06f);
                }
                return true;
            }
            case "ice_wand" -> {
                BlockPos feet = player.blockPosition();
                Vec3 fwd = player.getLookAngle().multiply(1, 0, 1).normalize();
                for (int step = 1; step <= 8; step++) {
                    BlockPos c = BlockPos.containing(player.getX() + fwd.x * step, feet.getY() - 1, player.getZ() + fwd.z * step);
                    for (BlockPos bp : BlockPos.betweenClosed(c.offset(-1, 0, -1), c.offset(1, 0, 1))) {
                        if (sl.getBlockState(bp).is(Blocks.WATER)) {
                            sl.setBlock(bp, Blocks.FROSTED_ICE.defaultBlockState().setValue(FrostedIceBlock.AGE, 0), 3);
                        }
                    }
                }
                Vec3 wandTip = ArsenalMuzzleHelper.wandTip(player, hand);
                LivingEntity hit = findAimedLiving(sl, player, 18.0);
                if (hit != null) {
                    float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage(), player, hit);
                    hit.hurt(sl.damageSources().freeze(), dmg);
                    int dur = ArsenalBalanceCap.clampControlTicksAgainstTarget(hit, 60);
                    hit.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, dur, 6));
                    ArsenalPayloads.broadcastVfx(sl, "LASER_BEAM", wandTip, hit.getBoundingBox().getCenter(), 0.75f, 10, 0x7AEFFF, 0xFFFFFF);
                    ArsenalPayloads.broadcastVfx(sl, "CRYO_DOME", hit.position(), hit.position().add(0, 1.8, 0), 1.6f, 36, 0x7AEFFF, 0xE0FCFF);
                } else {
                    ArsenalPayloads.broadcastVfx(sl, "NANO_MIST_SPRAY", wandTip, wandTip.add(player.getLookAngle().scale(4.5)), 1.3f, 14, 0x7AEFFF, 0xFFFFFF);
                }
                return true;
            }
            case "shadow_scroll" -> {
                // Player-facing local forward & tangent vectors (never hardcoded south +Z!)
                Vec3 fwd = player.getLookAngle().multiply(1, 0, 1);
                fwd = fwd.lengthSqr() > 1e-4 ? fwd.normalize() : new Vec3(0, 0, 1);
                Vec3 right = new Vec3(-fwd.z, 0, fwd.x);
                for (int i = -1; i <= 1; i += 2) {
                    var clone = ArsenalEntities.COMPANION.get().create(sl);
                    if (clone != null) {
                        Vec3 cPos = player.position().add(fwd.scale(1.75)).add(right.scale(i * 1.35));
                        clone.moveTo(cPos.x, cPos.y, cPos.z, player.getYRot(), 0.0f);
                        clone.configure(player, "shadow_clone", "shadow_scroll", 300, 600.0f, 380.0f);
                        sl.addFreshEntity(clone);
                        ArsenalPayloads.broadcastVfx(sl, "BAGUA_FLASH",
                                cPos, cPos.add(0, 1.2, 0), 1.45f, 18, 0xFF3854, 0xFFD264);
                    }
                }
                ArsenalSounds.playOn(sl, player, ArsenalSounds.SPATIAL_CHRONOS_PULSE, 0.80f, 1.32f);
                sl.sendParticles(ParticleTypes.CLOUD, player.getX() + fwd.x * 1.5, player.getY() + 1.0, player.getZ() + fwd.z * 1.5, 18, 1.1, 0.5, 1.1, 0.04);
                return true;
            }
            case "mirage_mirror" -> {
                triggerMirageBackstep(sl, player);
                return true;
            }
            case "web_shooter" -> {
                LivingEntity hit = findAimedLiving(sl, player, 18.0);
                if (hit != null) {
                    ScienceItemLogic.fireProjectile(sl, player, hand, "web_shooter", "wire_net", spec, 2.65f, 55, 0);
                } else {
                    int style = ArsenalMuzzleHelper.isRightHand(player, hand)
                            ? ArsenalGrappleEntity.STYLE_RIGHT_WRIST : ArsenalGrappleEntity.STYLE_LEFT_WRIST;
                    ScienceItemLogic.spawnGrapple(sl, player, hand, 0xF5F8FF, 1.60, false, true, style);
                }
                return true;
            }
            case "gate_of_babylon" -> {
                if (player.isShiftKeyDown()) {
                    int m = ArsenalGeoItem.cycleMode(stack, 2);
                    String label = (m == 0) ? "宝具齐发 · 王律齐射" : "黄金空间门 · 宝库存取";
                    player.displayClientMessage(Component.literal("§6[王之财宝] 模式切换: §e" + label), true);
                    sl.playSound(null, player.blockPosition(), SoundEvents.END_PORTAL_FRAME_FILL, SoundSource.PLAYERS, 0.8f, 1.35f);
                    return true;
                }
                return castGateOfBabylon(sl, player, ArsenalGeoItem.getMode(stack, 2), spec);
            }
            case "time_stop_watch" -> {
                AABB sphere = player.getBoundingBox().inflate(16.0);
                for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, sphere, e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
                    int freezeTicks = ArsenalBalanceCap.clampControlTicksAgainstTarget(foe, 70);
                    int amp = BioHumArsenalBridge.getTierRank(foe) >= 6 ? 1 : 9;
                    foe.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, freezeTicks, amp));
                    if (amp >= 9) foe.setDeltaMovement(Vec3.ZERO);
                }
                for (Projectile pr : sl.getEntitiesOfClass(Projectile.class, sphere, p -> p.getOwner() != player)) {
                    pr.setDeltaMovement(pr.getDeltaMovement().scale(0.02));
                    pr.hasImpulse = true;
                }
                ArsenalPayloads.broadcastVfx(sl, "TIME_STOP_SPHERE", player.position(), player.position().add(0, 1.5, 0), 16.0f, 70, 0xFFE074, 0x8F78FF);
                ArsenalSoundChoreographer.scheduleTimeStopWatch(sl, player);
                return true;
            }
            case "senzu_pouch" -> {
                var data = PlayerArsenalData.get(player);
                player.setHealth(player.getMaxHealth());
                data.shield = data.maxShield;
                player.getFoodData().eat(20, 1.0f);
                player.getActiveEffects().stream()
                        .map(MobEffectInstance::getEffect)
                        .filter(h -> h.value().getCategory() == MobEffectCategory.HARMFUL)
                        .toList()
                        .forEach(player::removeEffect);
                ArsenalPayloads.broadcastVfx(sl, "DREAM_CLOUD_AURA", player.position(), player.position().add(0, 2.0, 0), 2.2f, 20, 0xFFE866, 0x74FF9C);
                return true;
            }
            case "mjolnir" -> {
                if (player.isShiftKeyDown()) {
                    ScienceItemLogic.fireProjectile(sl, player, hand, "mjolnir", "mjolnir_throw", spec, 2.05f, 80, 3);
                    ArsenalSounds.playOn(sl, player, ArsenalSounds.HOLY_BLADE_SLASH, 0.90f, 0.72f);
                    ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 2, "mjolnir", ArsenalSounds.ZEROONE_KICK_VORTEX, 0.72f, 0.92f);
                } else {
                    Vec3 look = player.getLookAngle().normalize();
                    player.setDeltaMovement(look.scale(1.6));
                    player.hurtMarked = true;
                    player.fallDistance = 0.0f;
                    for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(6.0),
                            e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
                        float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage(), player, foe);
                        foe.hurt(sl.damageSources().lightningBolt(), dmg);
                        ArsenalPayloads.broadcastVfx(sl, "LIGHTNING_ARC", foe.position().add(0, 8, 0), foe.position(), 2.0f, 14, 0x70E0FF, 0xFFFFFF);
                    }
                    ArsenalSounds.playOn(sl, player, ArsenalSounds.RAILGUN_LORENTZ_FIRE, 0.92f, 0.88f);
                    ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 4, "mjolnir", ArsenalSounds.ZEROONE_KICK_VORTEX, 0.74f, 1.24f);
                }
                return true;
            }
            case "dark_moon_gs" -> {
                if (player.isShiftKeyDown() || player.getPersistentData().getLong("ArsenalDarkMoonUntil") <= sl.getGameTime()) {
                    player.getPersistentData().putLong("ArsenalDarkMoonUntil", sl.getGameTime() + 600L);
                    player.displayClientMessage(Component.literal("§b[暗月大剑] 寒月霜辉附魔已凝结 (30秒剑光波解放)"), true);
                    Vec3 tip = ArsenalMuzzleHelper.bladeTip(player, hand);
                    ArsenalPayloads.broadcastVfx(sl, "BLADE_IGNITE_FLARE", tip, tip.add(0, 1.25, 0), 1.2f, 14, 0x70D8FF, 0xD8F8FF);
                    ArsenalPayloads.broadcastVfx(sl, "CRYO_DOME", player.position(), player.position().add(0, 2, 0), 1.9f, 18, 0x70D8FF, 0xD8F8FF);
                    ArsenalSounds.playOn(sl, player, ArsenalSounds.BABYLON_GATE_CHIME, 0.90f, 0.82f);
                    ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 4, "dark_moon", ArsenalSounds.HOLY_BLADE_SLASH, 0.85f, 0.78f);
                } else {
                    ScienceItemLogic.fireProjectile(sl, player, hand, "dark_moon_gs", "moon_wave", spec, 2.05f, 40, 3);
                    ArsenalSounds.playOn(sl, player, ArsenalSounds.HOLY_BLADE_SLASH, 0.92f, 0.84f);
                    ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 3, "dark_moon", ArsenalSounds.ZEROONE_ZEA_MATRIX, 0.72f, 1.32f);
                }
                return true;
            }
            case "sand_of_time" -> {
                return rewindFiveSeconds(sl, player);
            }
            case "hiraishin_kunai" -> {
                var data = PlayerArsenalData.get(player);
                if (!player.isShiftKeyDown() && data.activeKunaiId != null) {
                    Entity raw = sl.getEntity(data.activeKunaiId);
                    if (raw instanceof ArsenalFieldEntity kunai && kunai.isAlive() && kunai.distanceToSqr(player) <= 128.0 * 128.0) {
                        Vec3 from = player.position();
                        Vec3 dest = kunai.position();
                        player.teleportTo(dest.x, dest.y + 0.1, dest.z);
                        player.fallDistance = 0.0f;
                        for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(3.8),
                                e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
                            float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage(), player, foe);
                            foe.hurt(sl.damageSources().playerAttack(player), dmg);
                        }
                        ArsenalPayloads.broadcastVfx(sl, "SPLINE_RIBBON", from.add(0, 1, 0), dest.add(0, 1, 0), 1.4f, 16, 0xFFE256, 0xFFFFFF);
                        ArsenalPayloads.broadcastVfx(sl, "LIGHTNING_ARC", from.add(0, 1, 0), dest.add(0, 1, 0), 1.6f, 12, 0xFFE256, 0x5CE8FF);
                        ArsenalPayloads.broadcastVfx(sl, "ELECTRIC_SPARK_BURST", dest.add(0, 0.85, 0), dest.add(0, 1.35, 0), 2.1f, 12, 0xFFE256, 0xFFFFFF);
                        ArsenalSounds.playOn(sl, player, ArsenalSounds.SPATIAL_CHRONOS_PULSE, 0.88f, 1.48f);
                        ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 2, "hiraishin", ArsenalSounds.CYBER_KATANA_SLASH, 0.92f, 1.28f);
                        return true;
                    }
                }
                LivingEntity hitFoe = findAimedLiving(sl, player, 28.0);
                BlockHitResult blockHit = ScienceItemLogic.raytraceBlocks(sl, player, 28.0);
                Vec3 land = hitFoe != null ? hitFoe.position()
                        : (blockHit.getType() == HitResult.Type.BLOCK ? blockHit.getLocation() : player.position().add(player.getLookAngle().scale(12.0)));
                var kunai = ArsenalEntities.FIELD.get().create(sl);
                if (kunai != null) {
                    kunai.moveTo(land.x, land.y, land.z, player.getYRot(), 0.0f);
                    kunai.configure(player.getUUID(), "hiraishin_kunai", "hiraishin_kunai", 1.0f, 1200, 0);
                    if (hitFoe != null) kunai.setLinkedEntity(hitFoe.getUUID());
                    sl.addFreshEntity(kunai);
                    data.activeKunaiId = kunai.getUUID();
                    ArsenalPayloads.broadcastVfx(sl, "SPLINE_RIBBON", ArsenalMuzzleHelper.thrownOrigin(player, hand), land.add(0, 0.4, 0), 0.75f, 10, 0xFFE256, 0xFFFFFF);
                    ArsenalSounds.playOn(sl, player, ArsenalSounds.CYBER_KATANA_SLASH, 0.80f, 1.42f);
                    ArsenalSoundChoreographer.scheduleWorldCue(sl, player, 2, "hiraishin_mark", land, ArsenalSounds.BABYLON_GATE_CHIME, 0.65f, 1.45f);
                    return true;
                }
                return false;
            }
            case "excalibur" -> {
                Vec3 start = ArsenalMuzzleHelper.bladeTip(player, hand);
                Vec3 look = player.getLookAngle().normalize();
                Vec3 end = player.getEyePosition().add(look.scale(40.0));
                AABB torrent = new AABB(start, end).inflate(2.4);
                for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, torrent, e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
                    if (foe.getBoundingBox().inflate(2.2).clip(start, end).isEmpty()) continue;
                    float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage(), player, foe);
                    float sh = BioHumArsenalBridge.getHumShield(foe);
                    if (sh > 0) BioHumArsenalBridge.setHumShield(foe, Math.max(0, sh - dmg * 0.65f));
                    foe.invulnerableTime = 0;
                    foe.hurt(sl.damageSources().playerAttack(player), dmg);
                }
                // Tightened 24-tick (1.2s) solar torrent so beam never lingers detached after player moves!
                ArsenalPayloads.broadcastVfx(sl, "EXCALIBUR_TORRENT", start, end, 4.0f, 24, 0xFFE870, 0x84ECFF);
                ArsenalSoundChoreographer.scheduleExcaliburTorrent(sl, player, start, look);
                return true;
            }
            case "dimension_pocket" -> {
                var data = PlayerArsenalData.get(player);
                Vec3 emit = ArsenalMuzzleHelper.handEmitter(player, hand);
                Vec3 proj = player.getEyePosition().add(player.getLookAngle().scale(1.45));
                ArsenalPayloads.broadcastVfx(sl, "DIMENSION_POCKET_RIFT", emit, proj, 1.25f, 22, 0xD864FF, 0x5CEEFF);
                ArsenalSounds.playOn(sl, player, ArsenalSounds.SPATIAL_CHRONOS_PULSE, 0.78f, 1.26f);
                if (player.isShiftKeyDown()) {
                    data.pocketAutoFeed = !data.pocketAutoFeed;
                    PlayerArsenalData.saveToPlayer(player);
                    ScienceItemLogic.vacuumDropsAndXp(sl, player, 6.5);
                    player.displayClientMessage(Component.literal("§d[维度口袋] 四维星云吸纳脉冲已触发 · 自动喂食补给: "
                            + (data.pocketAutoFeed ? "§a已开启" : "§7已关闭")), true);
                    return true;
                }
                if (player instanceof ServerPlayer sp) {
                    sp.openMenu(new SimpleMenuProvider(
                            (cid, inv, p) -> new SpatialStorageMenu(cid, inv, false, 0),
                            Component.literal("四维星云维度口袋 [防爆存储 · 自动补给]")
                    ), buf -> {
                        buf.writeBoolean(false);
                        buf.writeVarInt(0);
                    });
                }
                return true;
            }
            case "kamen_belt" -> {
                if (player.isShiftKeyDown() && player.getPersistentData().getBoolean("ArsenalZeroOneActive")) {
                    boolean fast = player.zza > 0.12f || player.isSprinting();
                    return triggerRiderKick(sl, player, spec, fast);
                }
                boolean next = !player.getPersistentData().getBoolean("ArsenalZeroOneActive");
                if (next) {
                    triggerZeroOneHenshin(sl, player);
                } else {
                    deactivateZeroOne(sl, player);
                }
                return true;
            }
            case "cube_999" -> {
                var bubble = ScienceItemLogic.deployField(sl, player, "cube_999", "cube999_bubble", 7.5f, 100, 0);
                Vec3 at = bubble != null ? bubble.position() : player.position();
                player.getCooldowns().removeCooldown(thisItemOrNull("phase_anchor"));
                // Crisp 18-tick tesseract ignition centered on the deployed bubble (persistent tesseract renders on FieldRenderer!)
                ArsenalPayloads.broadcastVfx(sl, "CUBE999_BUBBLE", at, at.add(0, 2.0, 0), 7.5f, 18, 0x9C66FF, 0x48ECFF);
                ArsenalSounds.playOn(sl, player, ArsenalSounds.SPATIAL_CHRONOS_PULSE, 0.96f, 1.12f);
                ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 4, "cube999", ArsenalSounds.ZEROONE_ZEA_MATRIX, 0.82f, 1.24f);
                ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 10, "cube999", ArsenalSounds.BABYLON_GATE_CHIME, 0.72f, 1.38f);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    private static net.minecraft.world.item.Item thisItemOrNull(String id) {
        return cn.academy.port.arsenal.ArsenalRegistries.item(id);
    }

    public static void throwBoomerangSlipper(ServerLevel sl, Player player, ArsenalSpec spec) {
        ScienceItemLogic.fireProjectile(sl, player, InteractionHand.MAIN_HAND, "slippers", "slippers", spec, 1.85f, 80, 1);
    }

    public static boolean triggerHiNuFunnelSkill(ServerLevel sl, Player player, ItemStack stack, ArsenalSpec spec) {
        int mode = ArsenalGeoItem.cycleMode(stack, 2);
        if (mode == 0) {
            // Staggered 6-Funnel dorsal wing salvo (t = 0..5) synchronized 1:1 with audio cues!
            ArsenalSoundChoreographer.scheduleHiNuFunnelSalvo(sl, player, spec);
            player.displayClientMessage(Component.literal("§b[浮游盾翼] 6枚飞翅浮游炮连携光束齐射！"), true);
        } else {
            player.getPersistentData().putLong("ArsenalHiNuPyramidUntil", sl.getGameTime() + 160L);
            ArsenalPayloads.broadcastVfx(sl, "CUBE999_BUBBLE", player.position(), player.position().add(0, 2, 0), 2.8f, 24, 0x4EEBFF, 0xFF5C80);
            ArsenalSounds.playOn(sl, player, ArsenalSounds.ZEROONE_ZEA_MATRIX, 0.90f, 1.18f);
            ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 4, "hinu_pyramid", ArsenalSounds.BABYLON_GATE_CHIME, 0.75f, 1.32f);
            player.displayClientMessage(Component.literal("§b[浮游盾翼] 360°正四面体金字塔I力场护盾展开！"), true);
        }
        return true;
    }

    public static void triggerZeroOneHenshin(ServerLevel sl, Player player) {
        player.getPersistentData().putBoolean("ArsenalZeroOneActive", true);
        player.addEffect(new MobEffectInstance(MobEffects.JUMP, 80, 2, true, false));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 80, 1, true, false));
        player.displayClientMessage(Component.literal("§a[飞电零一驱动器] §eProgrise! 跃升蝗虫 — 假面骑士零一变身！"), true);
        ArsenalPayloads.broadcastVfx(sl, "ZEROONE_HENSHIN", player.position(), player.position().add(0, 2.4, 0), 2.4f, 32, 0xCCFF00, 0xFF2848);
        ArsenalSoundChoreographer.scheduleZeroOneHenshin(sl, player);
        syncRiderForm(sl, player, true);
    }

    public static void deactivateZeroOne(ServerLevel sl, Player player) {
        player.getPersistentData().putBoolean("ArsenalZeroOneActive", false);
        player.displayClientMessage(Component.literal("§7[飞电零一驱动器] 已解除零一变身形态"), true);
        ArsenalSoundChoreographer.scheduleZeroOneDeactivate(sl, player);
        syncRiderForm(sl, player, false);
    }

    public static void syncRiderForm(ServerLevel sl, Player player, boolean active) {
        var pkt = new ArsenalPayloads.RiderFormSync(player.getId(), active);
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, pkt);
    }

    public static boolean triggerRiderKick(ServerLevel sl, Player player, ArsenalSpec spec) {
        boolean fast = player.zza > 0.12f || player.isSprinting();
        return triggerRiderKick(sl, player, spec, fast);
    }

    public static boolean triggerRiderKick(ServerLevel sl, Player player, ArsenalSpec spec, boolean fastMode) {
        if (ArsenalSoundChoreographer.isRiderKickActive(player.getUUID())) {
            return false;
        }
        long now = sl.getGameTime();
        player.getPersistentData().putLong("ArsenalKamenRiderUntil", now + 600L);
        player.getPersistentData().putLong("ArsenalNoFallUntil", now + 180L);

        LivingEntity locked = findRiderKickAutoLockTarget(sl, player);
        Vec3 look = player.getLookAngle().normalize();
        Vec3 aimPos;
        Vec3 kickHoriz;

        if (locked != null) {
            aimPos = locked.getBoundingBox().getCenter();
            Vec3 toFoe = aimPos.subtract(player.position().add(0, 0.75, 0));
            Vec3 flat = new Vec3(toFoe.x, 0, toFoe.z);
            kickHoriz = flat.lengthSqr() > 1e-4 ? flat.normalize()
                    : (new Vec3(look.x, 0, look.z).lengthSqr() > 1e-4 ? new Vec3(look.x, 0, look.z).normalize() : new Vec3(0, 0, 1));
        } else {
            Vec3 flat = new Vec3(look.x, 0, look.z);
            kickHoriz = flat.lengthSqr() > 1e-4 ? flat.normalize() : new Vec3(0, 0, 1);
            Vec3 freeRayDir = new Vec3(kickHoriz.x * 0.78, Math.min(-0.52, look.y), kickHoriz.z * 0.78).normalize();
            Vec3 rayStart = player.getEyePosition().add(0, 4.0, 0);
            BlockHitResult bhr = sl.clip(new ClipContext(rayStart, rayStart.add(freeRayDir.scale(24.0)),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            aimPos = bhr.getType() == HitResult.Type.BLOCK
                    ? bhr.getLocation().add(0, 0.35, 0)
                    : player.position().add(kickHoriz.scale(8.5)).add(0, Math.max(-3.0, look.y * 4.0), 0);
        }

        float lockYaw = (float) Math.toDegrees(Math.atan2(-kickHoriz.x, kickHoriz.z));
        player.setYRot(lockYaw);
        player.setYHeadRot(lockYaw);

        boolean needsVault = player.onGround() || (player.getY() - aimPos.y < 3.5);
        if (needsVault) {
            // Act 1: Smooth gravity-decelerated Hopper leap up to +4.6m..5.0m apex (readable arc, zero blink teleport!)
            double launchVy = fastMode ? 1.04 : 0.96;
            double launchHoriz = fastMode ? 0.32 : 0.24;
            player.setDeltaMovement(kickHoriz.x * launchHoriz, launchVy, kickHoriz.z * launchHoriz);
            Vec3 padAt = player.position().add(0, 0.10, 0);
            ArsenalPayloads.broadcastVfx(sl, "ZEROONE_HOPPER_PAD", padAt,
                    padAt.add(-kickHoriz.x * 0.24, 0.97, -kickHoriz.z * 0.24), 1.48f, 14, 0xD8FF18, 0x16E0B8);
        } else {
            // Already airborne above target -> enter Act 2 Zea Time-Dilation Hover immediately!
            Vec3 cur = player.getDeltaMovement();
            player.setDeltaMovement(cur.x * 0.14, Math.max(0.025, cur.y * 0.12), cur.z * 0.14);
        }

        player.hurtMarked = true;
        player.fallDistance = 0.0f;
        player.invulnerableTime = Math.max(player.invulnerableTime, 24);

        net.minecraft.world.item.Item kbItem = thisItemOrNull("kamen_belt");
        if (kbItem != null) {
            player.getCooldowns().addCooldown(kbItem, Math.max(spec.cooldownTicks(), fastMode ? 28 : 42));
        }

        double horizDist = new Vec3(aimPos.x - player.getX(), 0, aimPos.z - player.getZ()).length();
        String modeTag = fastMode ? "§b[疾速追击]" : (horizDist > 10.0 ? "§b[Z字二段折跃]" : "§a[泽亚演算]");
        if (locked != null) {
            player.displayClientMessage(Component.literal("§e[飞电零一 · 跃升冲击] " + modeTag + " §a锁定 §f"
                    + locked.getName().getString() + " §a— 01 // RISING IMPACT！"), true);
        } else {
            player.displayClientMessage(Component.literal("§e[飞电零一 · 跃升蝗虫] " + modeTag + " §a01 // RISING IMPACT！"), true);
        }

        ArsenalSoundChoreographer.scheduleSixActRiderKick(sl, player, spec, locked, aimPos, kickHoriz, needsVault, fastMode);
        return true;
    }

    public static LivingEntity findRiderKickAutoLockTarget(ServerLevel sl, Player player) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        AABB searchBox = player.getBoundingBox().inflate(26.0, 18.0, 26.0);
        LivingEntity best = null;
        double bestScore = -999.0;

        for (LivingEntity cand : sl.getEntitiesOfClass(LivingEntity.class, searchBox,
                e -> e != player && e.isAlive() && !e.isAlliedTo(player) && !e.isSpectator())) {
            if (cand instanceof ArsenalCompanionEntity comp && comp.isAlliedTo(player)) {
                continue;
            }
            Vec3 to = cand.getBoundingBox().getCenter().subtract(eye);
            double dist = to.length();
            if (dist < 0.35 || dist > 26.5) continue;
            double dot = to.scale(1.0 / dist).dot(look);
            boolean inForwardCone = dot >= 0.54;
            boolean inCloseFallback = (dist <= 11.0 && dot >= -0.15 && (cand instanceof Enemy || cand == player.getLastHurtMob()));
            if (!inForwardCone && !inCloseFallback) continue;
            if (!player.hasLineOfSight(cand) && dist > 6.5) continue;

            double hostilityBonus = (cand instanceof Enemy || cand == player.getLastHurtMob()) ? 0.35 : 0.0;
            double score = dot * 2.4 - (dist / 26.0) * 0.72 + hostilityBonus;
            if (score > bestScore) {
                bestScore = score;
                best = cand;
            }
        }
        return best;
    }

    public static boolean rewindFiveSeconds(ServerLevel sl, Player player) {
        var data = PlayerArsenalData.get(player);
        long now = sl.getGameTime();
        var snap = data.snapshotFiveSecondsAgo(now, sl.dimension().location().toString());
        if (snap == null) return false;
        Vec3 from = player.position();
        player.teleportTo(snap.pos().x, snap.pos().y, snap.pos().z);
        player.setHealth(Math.max(player.getHealth(), snap.health()));
        data.shield = Math.max(data.shield, snap.shield());
        player.fallDistance = 0.0f;
        player.clearFire();
        ArsenalPayloads.broadcastVfx(sl, "SPLINE_RIBBON", from.add(0, 1, 0), snap.pos().add(0, 1, 0), 1.4f, 20, 0xFFE266, 0xFFF8D0);
        ArsenalPayloads.broadcastVfx(sl, "CHRONOS_REWIND_SPIRAL", snap.pos(), snap.pos().add(0, 2.0, 0), 1.6f, 22, 0xFFE266, 0x7AD8F0);
        ArsenalSounds.playOn(sl, player, ArsenalSounds.SPATIAL_CHRONOS_PULSE, 0.88f, 1.32f);
        return true;
    }

    public static void triggerMirageBackstep(ServerLevel sl, Player player) {
        Vec3 oldPos = player.position();
        Vec3 lookFlat = player.getLookAngle().multiply(1, 0, 1);
        lookFlat = lookFlat.lengthSqr() > 1e-4 ? lookFlat.normalize() : new Vec3(0, 0, 1);
        Vec3 back = lookFlat.scale(-3.5);
        Vec3 dest = oldPos.add(back);
        var decoy = ArsenalEntities.FIELD.get().create(sl);
        if (decoy != null) {
            decoy.moveTo(oldPos.x, oldPos.y, oldPos.z, player.getYRot(), 0.0f);
            decoy.configure(player.getUUID(), "mirage_mirror", "mirage_decoy", 1.25f, 120, 0);
            sl.addFreshEntity(decoy);
        }
        player.teleportTo(dest.x, oldPos.y + 0.1, dest.z);
        player.fallDistance = 0.0f;
        ArsenalPayloads.broadcastVfx(sl, "MIRAGE_PRISM_SHATTER", oldPos, dest, 1.85f, 22, 0x62E8FF, 0xE48CFF);
        ArsenalSounds.playAt(sl, oldPos, ArsenalSounds.SPATIAL_CHRONOS_PULSE, 0.85f, 1.36f);
        for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, new AABB(oldPos, oldPos).inflate(5.0),
                e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
            foe.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0));
            if (foe instanceof Mob m) m.setTarget(null);
        }
    }

    private static boolean firePortalGun(ServerLevel sl, Player player, InteractionHand hand, boolean orange) {
        BlockHitResult hit = sl.clip(new ClipContext(player.getEyePosition(),
                player.getEyePosition().add(player.getLookAngle().scale(42.0)),
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        boolean horizontal = hit.getType() == HitResult.Type.BLOCK && hit.getDirection().getAxis().isVertical();
        Vec3 spawnPos = hit.getType() == HitResult.Type.BLOCK
                ? Vec3.atBottomCenterOf(hit.getBlockPos().relative(hit.getDirection()))
                : player.position().add(player.getLookAngle().multiply(1, 0, 1).normalize().scale(4.0));
        float exitYaw = hit.getType() == HitResult.Type.BLOCK && hit.getDirection().getAxis().isHorizontal()
                ? hit.getDirection().toYRot()
                : player.getYRot();
        Vec3 normalVec = hit.getType() == HitResult.Type.BLOCK
                ? Vec3.atLowerCornerOf(hit.getDirection().getNormal())
                : player.getLookAngle().multiply(-1, 0, -1).normalize();

        var data = PlayerArsenalData.get(player);
        java.util.UUID oldId = orange ? data.orangePortalId : data.bluePortalId;
        if (oldId != null && sl.getEntity(oldId) instanceof ArsenalFieldEntity old) {
            old.discard();
        }

        var portal = ArsenalEntities.FIELD.get().create(sl);
        if (portal == null) return false;
        portal.moveTo(spawnPos.x, spawnPos.y, spawnPos.z, exitYaw, 0.0f);
        int subMode = (orange ? 1 : 0) + (horizontal ? 2 : 0);
        portal.configure(player.getUUID(), "portal_gun", orange ? "portal_orange" : "portal_blue", 1.25f, 2400, subMode);
        sl.addFreshEntity(portal);

        if (orange) data.orangePortalId = portal.getUUID();
        else data.bluePortalId = portal.getUUID();

        if (data.bluePortalId != null && data.orangePortalId != null) {
            Entity b = sl.getEntity(data.bluePortalId);
            Entity o = sl.getEntity(data.orangePortalId);
            if (b instanceof ArsenalFieldEntity bf && o instanceof ArsenalFieldEntity of) {
                bf.setLinkedEntity(of.getUUID());
                of.setLinkedEntity(bf.getUUID());
            }
        }
        int col = orange ? 0xFF8E24 : 0x26D0FF;
        Vec3 muzzle = ArsenalMuzzleHelper.rifleMuzzle(player, hand);
        Vec3 targetCenter = spawnPos.add(0, horizontal ? 0.12 : 1.18, 0);
        ArsenalPayloads.broadcastVfx(sl, "LASER_BEAM", muzzle, targetCenter, 0.45f, 8, col, 0xFFFFFF);
        // Pass `targetCenter.add(normalVec)` so SPATIAL_DOOR_SHIMMER stands vertically parallel to the hit wall!
        ArsenalPayloads.broadcastVfx(sl, "SPATIAL_DOOR_SHIMMER", targetCenter, targetCenter.add(normalVec),
                1.25f, 16, col, 0xFFFFFF);
        sl.playSound(null, BlockPos.containing(spawnPos), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.85f, orange ? 1.05f : 1.45f);
        player.displayClientMessage(Component.literal(orange ? "§6[传送门枪] 橙色相位漩涡门已展开" : "§b[传送门枪] 蓝色相位漩涡门已展开"), true);
        return true;
    }

    private static boolean castGateOfBabylon(ServerLevel sl, Player player, int mode, ArsenalSpec spec) {
        Vec3 look = player.getLookAngle().normalize();
        Vec3 right = new Vec3(-look.z, 0, look.x);
        right = right.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : right.normalize();
        Vec3 back = player.position().add(0, 1.85, 0).subtract(look.scale(1.1));

        if (mode == 1) {
            Vec3 gatePos = player.getEyePosition().add(look.scale(2.2)).subtract(0, 0.25, 0);
            // Vertical golden vault door facing directly back toward the player!
            ArsenalPayloads.broadcastVfx(sl, "SPATIAL_DOOR_SHIMMER", gatePos, gatePos.subtract(look.multiply(1, 0, 1)),
                    1.55f, 24, 0xFFD84A, 0xFFF4B8);
            sl.playSound(null, player.blockPosition(), SoundEvents.ENDER_CHEST_OPEN, SoundSource.PLAYERS, 0.95f, 1.15f);
            if (player instanceof ServerPlayer sp) {
                sp.openMenu(new SimpleMenuProvider(
                        (cid, inv, p) -> new SpatialStorageMenu(cid, inv, false, 1),
                        Component.literal("王之财宝 · 黄金空间宝库")
                ), buf -> {
                    buf.writeBoolean(false);
                    buf.writeVarInt(1);
                });
            }
            return true;
        }

        String[] visuals = {"excalibur", "ascalon_sword", "shichiten_blade", "rebellion_sword", "master_sword", "dark_moon_gs", "hf_katana", "phase_cleaver"};
        LivingEntity locked = findAimedLiving(sl, player, 32.0);
        Vec3 focusTarget = locked != null ? locked.getBoundingBox().getCenter() : player.getEyePosition().add(look.scale(26.0));
        for (int i = 0; i < 14; i++) {
            double col = (i % 7 - 3) * 0.72;
            double row = (i / 7) * 0.85 + ((i % 2 == 0) ? 0.35 : -0.05);
            Vec3 portalPos = back.add(right.scale(col)).add(0, row, 0);
            Vec3 aimVel = focusTarget.subtract(portalPos).normalize().scale(2.45);
            var blade = ArsenalEntities.PROJECTILE.get().create(sl);
            if (blade != null) {
                blade.moveTo(portalPos.x, portalPos.y, portalPos.z, player.getYRot(), player.getXRot());
                blade.configure(player, visuals[i % visuals.length], "babylon_blade", spec.tier(), (float) (spec.baseDamage() * 0.24), 90, 0);
                blade.configureBabylonBlade(3 + i, i % 4, aimVel);
                sl.addFreshEntity(blade);
            }
        }
        ArsenalPayloads.broadcastVfx(sl, "BABYLON_PORTALS", back, focusTarget, 5.2f, 36, 0xFFE056, 0xFFAC28);
        ArsenalSoundChoreographer.scheduleBabylonPortalArray(sl, player, back);
        return true;
    }

    private static boolean useGravityGun(ServerLevel sl, Player player, InteractionHand hand, ArsenalSpec spec) {
        var data = PlayerArsenalData.get(player);
        Vec3 muzzle = ArsenalMuzzleHelper.rifleMuzzle(player, hand);
        if (data.heldGravityEntity != null) {
            Entity held = sl.getEntity(data.heldGravityEntity);
            data.heldGravityEntity = null;
            if (held != null && held.isAlive()) {
                Vec3 launch = player.getLookAngle().normalize().scale(2.25);
                held.setDeltaMovement(launch);
                held.hasImpulse = true;
                held.hurtMarked = true;
                if (held instanceof LivingEntity l && BioHumArsenalBridge.getTierRank(l) <= 3) {
                    float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage(), player, l);
                    l.hurt(sl.damageSources().playerAttack(player), dmg);
                }
                ArsenalPayloads.broadcastVfx(sl, "LASER_BEAM", muzzle, held.getBoundingBox().getCenter(), 1.0f, 8, 0xFF9E2C, 0xFFF2AA);
                sl.playSound(null, player.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.7f, 1.5f);
                return true;
            }
        }
        Entity grab = sl.getEntities(player, player.getBoundingBox().expandTowards(player.getLookAngle().scale(8.0)).inflate(1.5),
                        e -> e.isAlive() && !(e instanceof Player) && BioHumArsenalBridge.getTierRank(e) <= 2)
                .stream().min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
        if (grab != null) {
            data.heldGravityEntity = grab.getUUID();
            Vec3 holdAt = player.getEyePosition().add(player.getLookAngle().scale(2.4));
            grab.moveTo(holdAt.x, holdAt.y - 0.4, holdAt.z);
            grab.setDeltaMovement(Vec3.ZERO);
            ArsenalPayloads.broadcastVfx(sl, "MAG_TRACTOR_SPIRAL", muzzle, grab.getBoundingBox().getCenter(), 1.2f, 12, 0xFF7B18, 0xFFE882);
            sl.playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.65f, 1.75f);
            return true;
        }
        return false;
    }

    private static boolean castElderWandSpell(ServerLevel sl, Player player, InteractionHand hand, int mode, ArsenalSpec spec) {
        Vec3 wandTip = ArsenalMuzzleHelper.wandTip(player, hand);
        Vec3 look = player.getLookAngle().normalize();
        if (mode == 0) {
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 600, 0));
            ScienceItemLogic.deployField(sl, player, "elder_wand", "elder_lumos", 1.5f, 600, 0);
            ArsenalPayloads.broadcastVfx(sl, "BLADE_IGNITE_FLARE", wandTip, wandTip.add(look.scale(0.65)), 0.75f, 12, 0xFFF4B2, 0x8CE8FF);
            ArsenalSounds.playOn(sl, player, ArsenalSounds.BABYLON_GATE_CHIME, 0.78f, 1.48f);
            return true;
        }
        if (mode == 1) {
            LivingEntity hit = findAimedLiving(sl, player, 18.0);
            if (hit != null) {
                float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage(), player, hit);
                hit.hurt(sl.damageSources().indirectMagic(player, player), dmg);
                hit.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 1));
                Vec3 kb = hit.position().subtract(player.position()).normalize().scale(1.35);
                hit.push(kb.x, 0.42, kb.z);
                hit.hurtMarked = true;
                Vec3 hitCenter = hit.getBoundingBox().getCenter();
                ArsenalPayloads.broadcastVfx(sl, "LASER_BEAM", wandTip, hitCenter, 0.95f, 11, 0xFF4848, 0xFFD27A);
                ArsenalPayloads.broadcastVfx(sl, "PRISM_REFLECT_FLASH", hitCenter, hitCenter.add(look), 1.4f, 10, 0xFF4848, 0xFFD27A);
                ArsenalSounds.playOn(sl, player, ArsenalSounds.PULSE_HELIX_FIRE, 0.85f, 1.24f);
                ArsenalSoundChoreographer.scheduleWorldCue(sl, player, 2, "elder_disarm", hit.position(), ArsenalSounds.HOLY_BLADE_SLASH, 0.80f, 1.32f);
                return true;
            }
            return false;
        }
        if (mode == 2) {
            Vec3 from = player.position().add(0, 1.0, 0);
            Vec3 dest = player.position().add(look.scale(12.0));
            sl.sendParticles(ParticleTypes.LARGE_SMOKE, player.getX(), player.getY() + 1.0, player.getZ(), 14, 0.4, 0.6, 0.4, 0.04);
            ArsenalSounds.playAt(sl, from, ArsenalSounds.SPATIAL_CHRONOS_PULSE, 0.82f, 1.28f);
            player.teleportTo(dest.x, dest.y + 0.1, dest.z);
            player.fallDistance = 0.0f;
            ArsenalPayloads.broadcastVfx(sl, "SPLINE_RIBBON", from, dest.add(0, 1.0, 0), 1.3f, 16, 0x261838, 0x8E72B8);
            ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 2, "elder_apparition", ArsenalSounds.ZEROONE_KICK_VORTEX, 0.65f, 0.85f);
            return true;
        }
        // Mode 3: Expecto Patronum — forward charging silver-azure Patronus wave + ascending guardian mist (zero flat 10m ground ring!)
        for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(10.0),
                e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
            double raw = foe.getType().is(EntityTypeTags.UNDEAD) ? spec.baseDamage() * 1.35 : spec.baseDamage() * 0.85;
            float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), raw, player, foe);
            foe.hurt(sl.damageSources().indirectMagic(player, player), dmg);
            Vec3 push = foe.position().subtract(player.position()).normalize().scale(1.1);
            foe.push(push.x, 0.3, push.z);
        }
        ArsenalPayloads.broadcastVfx(sl, "DIRECTIONAL_SONIC_CONE", wandTip, wandTip.add(look.scale(8.5)), 6.2f, 20, 0x92F2FF, 0xFFFFFF);
        ArsenalPayloads.broadcastVfx(sl, "DREAM_CLOUD_AURA", player.position(), player.position().add(0, 2.1, 0), 2.0f, 20, 0x92F2FF, 0xFFFFFF);
        ArsenalSounds.playOn(sl, player, ArsenalSounds.BABYLON_GATE_CHIME, 0.95f, 1.15f);
        ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 3, "elder_patronus", ArsenalSounds.EXCALIBUR_TORRENT, 0.82f, 1.28f);
        return true;
    }

    private static boolean performPocketWatchTransmute(ServerLevel sl, Player player, InteractionHand hand, BlockPos origin, int mode, ArsenalSpec spec) {
        Direction dir = player.getDirection();
        Direction right = dir.getClockWise();
        int placed = 0;
        if (mode == 0) {
            for (int w = -1; w <= 1; w++) {
                for (int h = 0; h < 2; h++) {
                    BlockPos p = origin.relative(right, w).above(h);
                    if (sl.isInWorldBounds(p) && sl.getBlockState(p).isAir()) {
                        sl.setBlock(p, Blocks.STONE_BRICKS.defaultBlockState(), 3);
                        placed++;
                    }
                }
            }
        } else if (mode == 1) {
            for (int s = 0; s < 5; s++) {
                BlockPos p = origin.relative(dir, s);
                if (sl.isInWorldBounds(p) && (sl.getBlockState(p).isAir() || !sl.getFluidState(p).isEmpty())) {
                    sl.setBlock(p, Blocks.SMOOTH_STONE_SLAB.defaultBlockState(), 3);
                    placed++;
                }
            }
        } else {
            Vec3 spikeCenter = Vec3.atCenterOf(origin.relative(dir, 2));
            for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, new AABB(spikeCenter, spikeCenter).inflate(3.0),
                    e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
                float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage(), player, foe);
                foe.hurt(sl.damageSources().playerAttack(player), dmg);
                foe.push(0.0, 0.52, 0.0);
                foe.hurtMarked = true;
            }
            ArsenalPayloads.broadcastVfx(sl, "HOLY_EARTH_WAVE", player.position(),
                    Vec3.atBottomCenterOf(origin.relative(dir, 4)), 2.0f, 14, 0x48D8FF, 0xFFFFFF);
            return true;
        }
        if (placed > 0) {
            Vec3 watchPos = ArsenalMuzzleHelper.handEmitter(player, hand);
            Vec3 dest = Vec3.atCenterOf(origin);
            ArsenalPayloads.broadcastVfx(sl, "LIGHTNING_ARC", watchPos, dest, 1.4f, 10, 0x48D8FF, 0xFFFFFF);
            ArsenalPayloads.broadcastVfx(sl, "ELECTRIC_SPARK_BURST", dest, dest.add(0, 0.6, 0), 1.8f, 10, 0x48D8FF, 0xFFFFFF);
            return true;
        }
        return false;
    }

    public static void tryTickShrinkExpiry(ServerLevel sl, Player player) {
        long until = player.getPersistentData().getLong("ArsenalShrinkUntil");
        if (until <= 0L || sl.getGameTime() < until) return;
        var scaleAttr = player.getAttribute(Attributes.SCALE);
        if (scaleAttr == null || !scaleAttr.hasModifier(SHRINK_MOD_ID)) {
            player.getPersistentData().remove("ArsenalShrinkUntil");
            return;
        }
        if (hasNormalHeadroom(player)) {
            scaleAttr.removeModifier(SHRINK_MOD_ID);
            player.getPersistentData().remove("ArsenalShrinkUntil");
            player.displayClientMessage(Component.literal("§7[缩小灯] 时效结束，已恢复正常体型"), true);
        }
    }

    private static boolean hasNormalHeadroom(LivingEntity entity) {
        double sc = Math.max(0.1, entity.getScale());
        double r = (entity.getBbWidth() / sc) * 0.5;
        double h = (entity.getBbHeight() / sc);
        AABB normalBox = new AABB(entity.getX() - r, entity.getY(), entity.getZ() - r,
                entity.getX() + r, entity.getY() + h, entity.getZ() + r);
        return entity.level().noCollision(entity, normalBox.deflate(0.02));
    }

    private static boolean toggleEntityShrink(LivingEntity entity) {
        var scaleAttr = entity.getAttribute(Attributes.SCALE);
        if (scaleAttr == null) return false;
        if (scaleAttr.hasModifier(SHRINK_MOD_ID)) {
            if (!hasNormalHeadroom(entity)) {
                if (entity instanceof Player p) {
                    p.displayClientMessage(Component.literal("§e[缩小灯] 头顶空间不足，暂维持微缩体型防卡墙！"), true);
                }
                return true;
            }
            scaleAttr.removeModifier(SHRINK_MOD_ID);
            return false;
        } else {
            scaleAttr.addTransientModifier(new AttributeModifier(SHRINK_MOD_ID, -0.60, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            return true;
        }
    }

    private static LivingEntity findAimedLiving(ServerLevel sl, Player player, double range) {
        Vec3 start = player.getEyePosition();
        Vec3 end = start.add(player.getLookAngle().scale(range));
        AABB box = new AABB(start, end).inflate(1.5);
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity cand : sl.getEntitiesOfClass(LivingEntity.class, box, e -> e != player && e.isAlive())) {
            if (cand.getBoundingBox().inflate(0.85).clip(start, end).isPresent()) {
                double d = cand.distanceToSqr(player);
                if (d < bestDist) {
                    bestDist = d;
                    best = cand;
                }
            }
        }
        return best;
    }
}
