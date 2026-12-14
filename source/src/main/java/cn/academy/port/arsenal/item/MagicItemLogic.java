package cn.academy.port.arsenal.item;

import cn.academy.port.arsenal.ArsenalBalanceCap;
import cn.academy.port.arsenal.ArsenalPayloads;
import cn.academy.port.arsenal.ArsenalSoundChoreographer;
import cn.academy.port.arsenal.ArsenalSounds;
import cn.academy.port.arsenal.ArsenalSpec;
import cn.academy.port.arsenal.compat.BioHumArsenalBridge;
import cn.academy.port.arsenal.entity.ArsenalFieldEntity;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Complete server-authoritative gameplay mechanics for all 18 Track-B (Magic) items.
 */
public final class MagicItemLogic {
    private MagicItemLogic() {}

    public static void onBlockMined(ServerLevel sl, Player player, ItemStack stack, BlockState minedState, BlockPos pos, ArsenalSpec spec) {
        if ("midas_pick".equals(spec.id())) {
            // Alchemical Midas purification & transmutation!
            if (minedState.is(Blocks.IRON_ORE) || minedState.is(Blocks.DEEPSLATE_IRON_ORE)) {
                Block.popResource(sl, pos, new ItemStack(Items.IRON_INGOT, 1));
                if (sl.random.nextFloat() < 0.35f) Block.popResource(sl, pos, new ItemStack(Items.GOLD_INGOT, 1));
            } else if (minedState.is(Blocks.COPPER_ORE) || minedState.is(Blocks.DEEPSLATE_COPPER_ORE) || minedState.is(Blocks.COAL_ORE)) {
                if (sl.random.nextFloat() < 0.40f) {
                    ItemStack bonus = sl.random.nextBoolean() ? new ItemStack(Items.GOLD_INGOT) : new ItemStack(Items.LAPIS_LAZULI, 2);
                    Block.popResource(sl, pos, bonus);
                }
            } else if (minedState.is(Blocks.GOLD_ORE) || minedState.is(Blocks.DEEPSLATE_GOLD_ORE)) {
                Block.popResource(sl, pos, new ItemStack(Items.GOLD_INGOT, 1));
                if (sl.random.nextFloat() < 0.20f) Block.popResource(sl, pos, new ItemStack(Items.EMERALD, 1));
            }
            sl.sendParticles(ParticleTypes.WAX_ON, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 6, 0.25, 0.25, 0.25, 0.02);
        }
    }

    public static void onMeleeHit(ServerLevel sl, LivingEntity attacker, LivingEntity target, ItemStack stack, ArsenalSpec spec) {
        switch (spec.id()) {
            case "shichiten_blade" -> {
                // Wide Kanzaki Yuisen sweeping arc
                for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, target.getBoundingBox().inflate(2.8, 1.2, 2.8),
                        e -> e != attacker && e != target && e.isAlive() && !e.isAlliedTo(attacker))) {
                    float splash = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage() * 0.55, attacker, foe);
                    if (attacker instanceof Player p) foe.hurt(sl.damageSources().playerAttack(p), splash);
                }
                ArsenalPayloads.broadcastVfx(sl, "SPLINE_SLASH", attacker.getEyePosition(), target.getBoundingBox().getCenter(),
                        2.6f, 12, 0xE8F4FF, 0xFFD27A);
                ArsenalSounds.playOn(sl, target, ArsenalSounds.CYBER_KATANA_SLASH, 0.86f, 1.18f);
                if (attacker instanceof Player p) {
                    ArsenalSoundChoreographer.schedulePlayerCue(sl, p, 3, "yuisen_echo", ArsenalSounds.CYBER_KATANA_SLASH, 0.52f, 1.54f);
                }
            }
            case "ascalon_sword" -> {
                // Acqua's Dragon-Slayer extra armor/shield break vs large/high-tier foes!
                ArsenalSounds.playOn(sl, target, ArsenalSounds.HOLY_BLADE_SLASH, 0.90f, 0.76f);
                boolean largeOrBoss = target.getBbHeight() >= 2.2f || target.getMaxHealth() >= 200.0f || BioHumArsenalBridge.getTierRank(target) >= 3;
                if (largeOrBoss) {
                    float bonus = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage() * 0.35, attacker, target);
                    target.invulnerableTime = 0;
                    if (attacker instanceof Player p) target.hurt(sl.damageSources().playerAttack(p), bonus);
                    ArsenalPayloads.broadcastVfx(sl, "SPLINE_SLASH", attacker.getEyePosition(), target.getBoundingBox().getCenter(), 2.8f, 14, 0xFFD04A, 0xFFF7D6);
                    ArsenalPayloads.broadcastVfx(sl, "SHOCKWAVE_RING", target.getBoundingBox().getCenter(), target.getBoundingBox().getCenter(), 3.0f, 14, 0xFFD04A, 0xFF8C2A);
                    if (attacker instanceof Player p) {
                        ArsenalSoundChoreographer.scheduleWorldCue(sl, p, 3, "ascalon_crush", target.position(),
                                ArsenalSounds.EXCALIBUR_TORRENT, 0.65f, 1.32f);
                    }
                }
            }
            default -> {}
        }
    }

    public static boolean onInteractEntity(ServerLevel sl, Player player, LivingEntity target, ItemStack stack, InteractionHand hand, ArsenalSpec spec) {
        return false;
    }

    public static boolean onUseBlock(ServerLevel sl, Player player, UseOnContext ctx, ArsenalSpec spec) {
        BlockPos pos = ctx.getClickedPos();
        ItemStack stack = ctx.getItemInHand();
        if ("rune_stylus".equals(spec.id())) {
            if (player.isShiftKeyDown()) {
                int m = ArsenalGeoItem.cycleMode(stack, 3);
                String name = switch (m) { case 0 -> "圣辉微光照明阵"; case 1 -> "疾风弹跳升空阵"; default -> "束足迟缓泥沼阵"; };
                player.displayClientMessage(Component.literal("§6[符文刻笔] 铭刻术式切换: " + name), true);
                return true;
            }
            scribeGroundRune(sl, player, pos.relative(ctx.getClickedFace()), ArsenalGeoItem.getMode(stack, 3));
            return true;
        }
        if ("alchemy_architect".equals(spec.id())) {
            if (player.isShiftKeyDown()) {
                int m = ArsenalGeoItem.cycleMode(stack, 2);
                player.displayClientMessage(Component.literal("§6[炼金构筑杖] 形态: " + (m == 0 ? "哥特圣银石柱" : "批量石材炼成置换")), true);
                return true;
            }
            return performAlchemyArchitect(sl, player, pos, ArsenalGeoItem.getMode(stack, 2));
        }
        return false;
    }

    public static boolean onRightClick(ServerLevel sl, Player player, ItemStack stack, InteractionHand hand, ArsenalSpec spec) {
        switch (spec.id()) {
            case "rune_stylus" -> {
                if (player.isShiftKeyDown()) {
                    int m = ArsenalGeoItem.cycleMode(stack, 3);
                    String name = switch (m) { case 0 -> "圣辉微光照明阵"; case 1 -> "疾风弹跳升空阵"; default -> "束足迟缓泥沼阵"; };
                    player.displayClientMessage(Component.literal("§6[符文刻笔] 铭刻术式切换: " + name), true);
                    return true;
                }
                scribeGroundRune(sl, player, player.blockPosition(), ArsenalGeoItem.getMode(stack, 3));
                return true;
            }
            case "leyline_compass" -> {
                LivingEntity nearestHigh = sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(96.0),
                                e -> e != player && e.isAlive() && (BioHumArsenalBridge.getTierRank(e) >= 2 || e instanceof Enemy))
                        .stream().min(Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
                if (nearestHigh != null) {
                    Vec3 to = nearestHigh.position();
                    ArsenalPayloads.broadcastVfx(sl, "SPLINE_RIBBON", player.position().add(0, 1.1, 0),
                            player.position().add(to.subtract(player.position()).normalize().scale(5.0)).add(0, 1.1, 0),
                            0.8f, 40, 0xFFD858, 0x8AE0FF);
                    player.displayClientMessage(Component.literal(String.format("§e[灵脉罗盘] 侦测灵体: %s (距离 %.0f 格)",
                            nearestHigh.getName().getString(), Math.sqrt(player.distanceToSqr(nearestHigh)))), true);
                } else {
                    player.displayClientMessage(Component.literal("§e[灵脉罗盘] 周边96格灵脉平稳，无高阶敌对灵体"), true);
                }
                return true;
            }
            case "holy_chalice" -> {
                if (player.isShiftKeyDown()) {
                    ScienceItemLogic.fireProjectile(sl, player, "holy_chalice", "holy_chalice", spec, 1.15f, 70, 0);
                } else {
                    player.heal(10.0f);
                    player.clearFire();
                    player.removeEffect(MobEffects.POISON);
                    player.removeEffect(MobEffects.WITHER);
                    player.removeEffect(MobEffects.WEAKNESS);
                    player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 140, 1));
                    ArsenalPayloads.broadcastVfx(sl, "RUNE_CIRCLE", player.position().add(0, 0.9, 0), player.position().add(0, 0.9, 0), 2.2f, 20, 0xFFD858, 0x7AE8FF);
                    sl.playSound(null, player.blockPosition(), SoundEvents.GENERIC_DRINK, SoundSource.PLAYERS, 0.9f, 1.1f);
                }
                return true;
            }
            case "flame_rune_card" -> {
                ScienceItemLogic.fireProjectile(sl, player, "flame_rune_card", "flame_rune", spec, 1.65f, 70, 0);
                sl.playSound(null, player.blockPosition(), SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.7f, 1.3f);
                return true;
            }
            case "gale_sickle" -> {
                Vec3 fwd = player.getLookAngle().normalize();
                BlockPos center = BlockPos.containing(player.position().add(fwd.scale(3.5)));
                for (BlockPos bp : BlockPos.betweenClosed(center.offset(-3, -1, -3), center.offset(3, 3, 3))) {
                    BlockState st = sl.getBlockState(bp);
                    if ((st.is(BlockTags.LEAVES) || st.is(BlockTags.LOGS)) && ScienceItemLogic.canSafelyModifyBlock(sl, player, bp)) {
                        sl.destroyBlock(bp, true, player);
                    } else if (st.getBlock() instanceof CropBlock crop && crop.isMaxAge(st)) {
                        List<ItemStack> drops = Block.getDrops(st, sl, bp, null);
                        sl.setBlock(bp, crop.getStateForAge(0), 3);
                        for (ItemStack d : drops) Block.popResource(sl, player.blockPosition(), d);
                    }
                }
                for (ItemEntity item : sl.getEntitiesOfClass(ItemEntity.class, new AABB(center).inflate(6.0), Entity::isAlive)) {
                    item.teleportTo(player.getX(), player.getY() + 0.2, player.getZ());
                }
                for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, new AABB(center).inflate(4.0), e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
                    float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage(), player, foe);
                    foe.hurt(sl.damageSources().playerAttack(player), dmg);
                }
                ArsenalPayloads.broadcastVfx(sl, "GALE_CRESCENT", player.getEyePosition(), Vec3.atCenterOf(center), 3.5f, 18, 0x70FFD6, 0xFFE480);
                ArsenalSounds.playOn(sl, player, ArsenalSounds.CYBER_KATANA_SLASH, 0.82f, 1.24f);
                ArsenalSoundChoreographer.scheduleWorldCue(sl, player, 3, "gale_sickle", Vec3.atCenterOf(center),
                        ArsenalSounds.ZEROONE_KICK_VORTEX, 0.72f, 1.32f);
                return true;
            }
            case "opila_seal" -> {
                ScienceItemLogic.deployField(sl, player, "opila_seal", "opila_seal", 14.0f, 900, 0);
                ArsenalPayloads.broadcastVfx(sl, "OPILA_DOME", player.position(), player.position().add(0, 5.0, 0), 14.0f, 900, 0xFFDA5C, 0xFF8A38);
                return true;
            }
            case "lotus_wand" -> {
                if (player.isShiftKeyDown()) {
                    player.clearFire();
                    for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(5.5),
                            e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
                        float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage() * 1.15, player, foe);
                        foe.hurt(sl.damageSources().indirectMagic(player, player), dmg);
                        Vec3 push = foe.position().subtract(player.position()).multiply(1, 0, 1).normalize().scale(1.2);
                        foe.push(push.x, 0.35, push.z);
                        foe.hurtMarked = true;
                    }
                    ArsenalPayloads.broadcastVfx(sl, "LOTUS_RING", player.position(), player.position().add(0, 1.5, 0), 5.5f, 24, 0xFFF6C4, 0x8AE0FF);
                    ArsenalSounds.playOn(sl, player, ArsenalSounds.BABYLON_GATE_CHIME, 0.88f, 1.25f);
                    ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 3, "lotus_ring", ArsenalSounds.EXCALIBUR_TORRENT, 0.72f, 1.38f);
                } else {
                    ScienceItemLogic.fireProjectile(sl, player, "lotus_wand", "lotus_bolt", spec, 1.95f, 60, 2);
                    ArsenalSounds.playOn(sl, player, ArsenalSounds.BABYLON_GATE_CHIME, 0.72f, 1.42f);
                }
                return true;
            }
            case "shichiten_blade" -> {
                // Nanasen 6-wire instantaneous area cut!
                for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(5.2, 2.5, 5.2),
                        e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
                    float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage(), player, foe);
                    foe.invulnerableTime = 0;
                    foe.hurt(sl.damageSources().playerAttack(player), dmg);
                }
                ArsenalPayloads.broadcastVfx(sl, "NANASEN_WIRES", player.position().add(0, 1.1, 0),
                        player.position().add(player.getLookAngle().scale(4.5)).add(0, 1.1, 0), 5.0f, 16, 0xFFFFFF, 0x9AD8FF);
                ArsenalSoundChoreographer.scheduleNanasenSlash(sl, player);
                return true;
            }
            case "blasting_rod" -> {
                // Aleister's Blasting Rod: scales proportionally against stronger targets, strictly capped at T5!
                Vec3 start = player.getEyePosition();
                Vec3 end = start.add(player.getLookAngle().normalize().scale(22.0));
                AABB beam = new AABB(start, end).inflate(1.6);
                for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, beam, e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
                    if (foe.getBoundingBox().inflate(1.3).clip(start, end).isEmpty()) continue;
                    int foeTier = BioHumArsenalBridge.getTierRank(foe);
                    int stacks = foe.getPersistentData().getInt("ArsenalBlastingStacks");
                    int nextStacks = Math.min(3, stacks + 1);
                    foe.getPersistentData().putInt("ArsenalBlastingStacks", nextStacks);
                    double scale = 1.0 + Math.min(3.5, foeTier * 0.55) + nextStacks * 0.25; // scales with threat & cognitive stacks, strictly capped by ArsenalBalanceCap!
                    float dmg = ArsenalBalanceCap.clampDamage(cn.academy.port.arsenal.ArsenalTier.MK_III, spec.baseDamage() * scale, player, foe);
                    float sh = BioHumArsenalBridge.getHumShield(foe);
                    if (sh > 0) {
                        BioHumArsenalBridge.setHumShield(foe, Math.max(0, sh - dmg * 0.75f));
                    }
                    foe.invulnerableTime = 0;
                    foe.hurt(sl.damageSources().indirectMagic(player, player), dmg);
                    ArsenalPayloads.broadcastVfx(sl, "RUNE_BURST", foe.getBoundingBox().getCenter(), foe.getBoundingBox().getCenter().add(0, 1.2, 0), 1.6f + nextStacks * 0.4f, 18, 0xFF4238, 0xFFD858);
                }
                ArsenalPayloads.broadcastVfx(sl, "BLASTING_SHOCK", start, end, 2.2f, 20, 0xF5F2E8, 0xFFD858);
                ArsenalSounds.playOn(sl, player, ArsenalSounds.BABYLON_GATE_CHIME, 0.86f, 1.35f);
                ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 2, "blasting_rod", ArsenalSounds.RAILGUN_LORENTZ_FIRE, 0.94f, 1.16f);
                ArsenalSoundChoreographer.scheduleWorldCue(sl, player, 6, "blasting_rod", start.lerp(end, 0.5),
                        ArsenalSounds.SPATIAL_CHRONOS_PULSE, 0.72f, 1.08f);
                return true;
            }
            case "ground_shrink_talisman" -> {
                BlockHitResult hit = ScienceItemLogic.raytraceBlocks(sl, player, 32.0);
                Vec3 dest = hit.getType() == HitResult.Type.BLOCK
                        ? Vec3.atBottomCenterOf(hit.getBlockPos().relative(hit.getDirection()))
                        : player.position().add(player.getLookAngle().scale(24.0));
                ArsenalPayloads.broadcastVfx(sl, "BAGUA_FLASH", player.position(), dest, 2.6f, 24, 0xFFDA5C, 0xFF5638);
                player.teleportTo(dest.x, dest.y, dest.z);
                player.fallDistance = 0.0f;
                for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(3.5),
                        e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
                    float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage(), player, foe);
                    foe.hurt(sl.damageSources().indirectMagic(player, player), dmg);
                }
                sl.playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.9f, 1.2f);
                return true;
            }
            case "rune_ward_cards" -> {
                player.getPersistentData().putInt("ArsenalRuneWardsLeft", 3);
                player.getPersistentData().putLong("ArsenalRuneWardsUntil", sl.getGameTime() + 600L);
                ArsenalPayloads.broadcastVfx(sl, "RUNE_BURST", player.position(), player.position().add(0, 1.4, 0), 2.2f, 35, 0xFFA83E, 0xFF5C40);
                player.displayClientMessage(Component.literal("§6[符文护壁卡] 已唤出 3 枚环身燃烧护壁符卡"), true);
                return true;
            }
            case "cathedral_choir" -> {
                ScienceItemLogic.deployField(sl, player, "cathedral_choir", "cathedral_choir", 16.0f, 500, 0);
                ArsenalPayloads.broadcastVfx(sl, "ROSE_WINDOW_ARRAY", player.position(), player.position().add(0, 0.2, 0), 16.0f, 500, 0xFFF2B8, 0x88D8FF);
                return true;
            }
            case "ascalon_sword" -> {
                ScienceItemLogic.fireProjectile(sl, player, "ascalon_sword", "ascalon_wave", spec, 1.75f, 32, 4);
                Vec3 waveEnd = player.position().add(player.getLookAngle().multiply(1, 0, 1).normalize().scale(12.0));
                ArsenalPayloads.broadcastVfx(sl, "HOLY_EARTH_WAVE", player.position(), waveEnd, 2.2f, 24, 0xFFF6D6, 0x8AE0FF);
                ArsenalSounds.playOn(sl, player, ArsenalSounds.HOLY_BLADE_SLASH, 0.98f, 0.76f);
                ArsenalSoundChoreographer.scheduleWorldCue(sl, player, 3, "ascalon_wave", player.position().lerp(waveEnd, 0.4),
                        ArsenalSounds.EXCALIBUR_TORRENT, 0.92f, 1.18f);
                return true;
            }
            case "original_grimoire" -> {
                if (player.isShiftKeyDown()) {
                    int m = ArsenalGeoItem.cycleMode(stack, 3);
                    String spell = switch (m) { case 0 -> "圣乔治圣域光柱"; case 1 -> "红莲猎魔火巨人"; default -> "大圣堂星辰坠落"; };
                    player.displayClientMessage(Component.literal("§6[原典魔导书] 翻至术式章节: " + spell), true);
                    return true;
                }
                castOriginalGrimoireGrandSpell(sl, player, stack, spec);
                return true;
            }
            default -> {
                return false;
            }
        }
    }

    public static boolean triggerSaintSupersonicBurst(ServerLevel sl, Player player, ArsenalSpec spec) {
        Vec3 start = player.position();
        Vec3 fwd = player.getLookAngle().normalize();
        Vec3 dest = start.add(fwd.scale(9.0));
        AABB sweep = new AABB(start, dest).inflate(2.2);
        for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, sweep, e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
            float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage() * 0.75, player, foe);
            foe.invulnerableTime = 0;
            foe.hurt(sl.damageSources().playerAttack(player), dmg);
        }
        player.setDeltaMovement(fwd.x * 1.85, Math.max(0.28, fwd.y * 0.9), fwd.z * 1.85);
        player.hurtMarked = true;
        player.fallDistance = 0.0f;
        ArsenalPayloads.broadcastVfx(sl, "SPLINE_RIBBON", start.add(0, 1.0, 0), dest.add(0, 1.0, 0), 1.8f, 22, 0xFFEC98, 0xFF5A8A);
        ArsenalSounds.playOn(sl, player, ArsenalSounds.RAILGUN_LORENTZ_FIRE, 0.88f, 1.28f);
        ArsenalSoundChoreographer.schedulePlayerCue(sl, player, 3, "saint_burst", ArsenalSounds.HOLY_BLADE_SLASH, 0.92f, 1.12f);
        return true;
    }

    private static void castOriginalGrimoireGrandSpell(ServerLevel sl, Player player, ItemStack stack, ArsenalSpec spec) {
        int mode = ArsenalGeoItem.getMode(stack, 3);
        BlockHitResult hit = ScienceItemLogic.raytraceBlocks(sl, player, 28.0);
        Vec3 target = hit.getType() == HitResult.Type.BLOCK
                ? hit.getLocation()
                : player.position().add(player.getLookAngle().scale(14.0));
        double radius = mode == 2 ? 7.5 : 5.5;
        for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, new AABB(target, target).inflate(radius),
                e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
            float dmg = ArsenalBalanceCap.clampDamage(spec.tier(), spec.baseDamage(), player, foe);
            if (mode == 1) foe.igniteForSeconds(6);
            float sh = BioHumArsenalBridge.getHumShield(foe);
            if (sh > 0) BioHumArsenalBridge.setHumShield(foe, Math.max(0, sh - dmg * 0.6f));
            foe.invulnerableTime = 0;
            foe.hurt(sl.damageSources().indirectMagic(player, player), dmg);
        }
        int c1 = mode == 0 ? 0xFFF09E : (mode == 1 ? 0xFF5832 : 0x8AC8FF);
        int c2 = mode == 0 ? 0x8AE0FF : (mode == 1 ? 0xFFD25A : 0xE6A8FF);
        ArsenalPayloads.broadcastVfx(sl, "GRIMOIRE_PILLAR", target.add(0, 14.0, 0), target, (float) radius, 40, c1, c2);
        ArsenalSoundChoreographer.scheduleOriginalGrimoireSpell(sl, player, target, mode);
    }

    private static void scribeGroundRune(ServerLevel sl, Player player, BlockPos pos, int mode) {
        List<ArsenalFieldEntity> existing = sl.getEntitiesOfClass(ArsenalFieldEntity.class, player.getBoundingBox().inflate(64.0),
                f -> "rune_stylus".equals(f.fieldKind()) && player.getUUID().equals(f.ownerUuid()));
        if (existing.size() >= 4) {
            existing.sort(Comparator.comparingInt(e -> e.tickCount));
            existing.getLast().discard();
        }
        var rune = cn.academy.port.arsenal.entity.ArsenalEntities.FIELD.get().create(sl);
        if (rune != null) {
            rune.moveTo(pos.getX() + 0.5, pos.getY() + 0.05, pos.getZ() + 0.5, player.getYRot(), 0.0f);
            rune.configure(player.getUUID(), "rune_stylus", "rune_stylus", 2.2f, 600, mode);
            sl.addFreshEntity(rune);
            ArsenalPayloads.broadcastVfx(sl, "RUNE_CIRCLE_GROUND", Vec3.atBottomCenterOf(pos), Vec3.atBottomCenterOf(pos).add(0, 0.5, 0),
                    2.2f, 600, 0xFFD858, mode == 1 ? 0x70FFD6 : (mode == 2 ? 0x88C8FF : 0xFFF8C8));
        }
    }

    private static boolean performAlchemyArchitect(ServerLevel sl, Player player, BlockPos pos, int mode) {
        int changed = 0;
        if (mode == 0) {
            // Raise 5-block Gothic quartz/stone-brick pillar above clicked spot!
            for (int dy = 1; dy <= 5; dy++) {
                BlockPos p = pos.above(dy);
                if (sl.isInWorldBounds(p) && sl.getWorldBorder().isWithinBounds(p) && sl.getBlockState(p).isAir()) {
                    sl.setBlock(p, (dy == 5 ? Blocks.CHISELED_QUARTZ_BLOCK : Blocks.QUARTZ_PILLAR).defaultBlockState(), 3);
                    changed++;
                }
            }
        } else {
            // Safely transmute natural dirt/cobble/stone surface into polished stone bricks (never touches BlockEntities!)
            for (BlockPos bp : BlockPos.betweenClosed(pos.offset(-2, 0, -2), pos.offset(2, 0, 2))) {
                if (!ScienceItemLogic.canSafelyModifyBlock(sl, player, bp)) continue;
                BlockState st = sl.getBlockState(bp);
                if (st.is(Blocks.STONE) || st.is(Blocks.COBBLESTONE) || st.is(Blocks.DIRT)) {
                    sl.setBlock(bp, Blocks.STONE_BRICKS.defaultBlockState(), 3);
                    changed++;
                }
            }
        }
        if (changed > 0) {
            ArsenalPayloads.broadcastVfx(sl, "RUNE_CIRCLE_GROUND", Vec3.atCenterOf(pos), Vec3.atCenterOf(pos).add(0, 1, 0),
                    3.2f, 25, 0xFFD858, 0xFFF2A6);
            return true;
        }
        return false;
    }
}
