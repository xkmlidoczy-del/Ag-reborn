package cn.academy.port.arsenal;

import cn.academy.port.arsenal.compat.BioHumArsenalBridge;
import cn.academy.port.arsenal.entity.ArsenalFieldEntity;
import cn.academy.port.arsenal.item.ArsenalArmorItem;
import cn.academy.port.arsenal.item.ArsenalGeoItem;
import cn.academy.port.arsenal.item.Phase999ItemLogic;
import cn.academy.port.arsenal.item.ScienceItemLogic;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class ArsenalCombatEvents {
    private ArsenalCombatEvents() {}

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        PlayerArsenalData.copyOnClone(event.getOriginal(), event.getEntity());
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        ArsenalSoundChoreographer.clearPlayer(event.getEntity().getUUID());
        PlayerArsenalData.saveAndEvict(event.getEntity());
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        ArsenalSoundChoreographer.clearAll();
        for (ServerPlayer sp : event.getServer().getPlayerList().getPlayers()) {
            PlayerArsenalData.saveToPlayer(sp);
        }
        PlayerArsenalData.clearServerCache();
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide || !(player.level() instanceof ServerLevel sl)) return;
        ArsenalSoundChoreographer.tickPlayer(sl, player);
        long now = sl.getGameTime();
        var data = PlayerArsenalData.get(player);

        // 1. Evaluate equipped Arsenal Armor / Exosuits / Wings, DR% & Energy Shield ceiling
        ArsenalTier highestArmorTier = ArsenalTier.MK_0;
        double totalRequestedShield = 0.0;
        double totalDr = 0.0;
        String activeSuitId = "";
        int activeSkillCd = 0;
        boolean hasFlightGear = false;
        boolean hasGlideGear = false;
        boolean hasNvg = false;
        boolean hasSonicShoes = false;
        boolean hasAaa = false;
        boolean hasPuritanCoat = false;
        boolean hasPoweredSuit = false;
        boolean hasKamenBelt = false;
        boolean hasBambooCopter = false;

        for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack eq = player.getItemBySlot(slot);
            if (eq.getItem() instanceof ArsenalArmorItem armor) {
                ArsenalSpec sp = armor.spec();
                if (sp.tier().level > highestArmorTier.level) highestArmorTier = sp.tier();
                totalRequestedShield += sp.bonusShield();
                totalDr = Math.min(0.48, totalDr + ArsenalArmorItem.damageReductionFraction(sp.id()));
                String id = sp.id();
                if (ArsenalArmorItem.hasActiveUltimate(id)) {
                    activeSuitId = id;
                    activeSkillCd = Math.round(player.getCooldowns().getCooldownPercent(armor, 0.0f) * sp.cooldownTicks());
                } else if (activeSuitId.isEmpty()) {
                    activeSuitId = id;
                }
                if ("bamboo_copter".equals(id)) hasBambooCopter = true;
                if ("bamboo_copter".equals(id) || "dm_wings_rig".equals(id) || "aaa_exosuit".equals(id) || "saint_regalia".equals(id) || "hi_nu_shield_wing".equals(id)) {
                    hasFlightGear = true;
                }
                if ("vector_pack".equals(id) || "cloak_of_levitation".equals(id)) {
                    hasGlideGear = true;
                }
                if ("tac_goggles".equals(id)) hasNvg = true;
                if ("sonic_shoes".equals(id)) hasSonicShoes = true;
                if ("aaa_exosuit".equals(id)) hasAaa = true;
                if ("puritan_coat".equals(id)) hasPuritanCoat = true;
                if ("powered_suit".equals(id)) hasPoweredSuit = true;
            }
        }
        boolean wasZeroOne = player.getPersistentData().getBoolean("ArsenalZeroOneActive");
        boolean zeroOneForm = wasZeroOne && hasItemInInventory(player, "kamen_belt");
        if (zeroOneForm) {
            if (ArsenalTier.MK_III.level > highestArmorTier.level) highestArmorTier = ArsenalTier.MK_III;
            totalRequestedShield += 44_000.0;
            totalDr = Math.min(0.48, totalDr + 0.25);
            activeSuitId = "kamen_belt";
            Item kbItem = ArsenalRegistries.item("kamen_belt");
            ArsenalSpec kbSpec = ArsenalCatalog.get("kamen_belt");
            if (kbItem != null && kbSpec != null) {
                activeSkillCd = Math.round(player.getCooldowns().getCooldownPercent(kbItem, 0.0f) * kbSpec.cooldownTicks());
            }
            hasKamenBelt = true;
        }

        // Auto-sync gained MaxHealth when putting on health-boosting Arsenal armors
        float curMaxHp = player.getMaxHealth();
        float prevMaxHp = player.getPersistentData().getFloat("ArsenalLastMaxHp");
        if (prevMaxHp > 1.0f && curMaxHp > prevMaxHp + 2.0f) {
            player.heal(curMaxHp - prevMaxHp);
        }
        player.getPersistentData().putFloat("ArsenalLastMaxHp", curMaxHp);
        player.getPersistentData().putDouble("ArsenalWornDrFrac", totalDr);

        double newMaxShield = ArsenalBalanceCap.clampBonusShield(highestArmorTier, curMaxHp, totalRequestedShield);
        boolean shieldChanged = Math.abs(newMaxShield - data.maxShield) > 0.5;
        data.maxShield = newMaxShield;
        if (data.shield > data.maxShield) {
            data.shield = data.maxShield;
            shieldChanged = true;
        } else if (data.maxShield > 0 && data.shield < data.maxShield && now - data.lastHurtTick >= 60L && now % 10 == 0) {
            data.shield = Math.min(data.maxShield, data.shield + Math.max(15.0, data.maxShield * 0.035));
            shieldChanged = true;
        }
        if ((shieldChanged || now % 10 == 0) && player instanceof ServerPlayer sp) {
            PacketDistributor.sendToPlayer(sp, new ArsenalPayloads.ShieldSync(
                    data.shield, data.maxShield, (int) Math.round(totalDr * 100.0), activeSuitId, activeSkillCd));
        }

        // 2. Safe Flight Management
        if (!player.isCreative() && !player.isSpectator()) {
            boolean hadArsenalFlight = player.getPersistentData().getBoolean("ArsenalFlightGranted");
            if (hasFlightGear) {
                if (!player.getAbilities().mayfly) {
                    player.getAbilities().mayfly = true;
                    player.onUpdateAbilities();
                }
                player.getPersistentData().putBoolean("ArsenalFlightGranted", true);
                player.fallDistance = 0.0f;
            } else if (hadArsenalFlight) {
                player.getAbilities().mayfly = false;
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
                player.getPersistentData().putBoolean("ArsenalFlightGranted", false);
            }
        }

        // 3. Glide & Cloak of Levitation Void Rescue
        if (hasGlideGear) {
            player.fallDistance = 0.0f;
            if (!player.onGround() && player.getDeltaMovement().y < -0.25 && !player.isShiftKeyDown()) {
                Vec3 v = player.getDeltaMovement();
                player.setDeltaMovement(v.x * 1.03, -0.14, v.z * 1.03);
                player.hurtMarked = true;
            }
            if (player.getY() < sl.getMinBuildHeight() + 2 && data.isRescueReady("cloak_void", now)) {
                data.armRescueCooldown("cloak_void", now + 600L);
                player.teleportTo(player.getX(), Math.max(sl.getMinBuildHeight() + 24, 70), player.getZ());
                player.setDeltaMovement(0, 0.5, 0);
                player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 160, 0));
                player.hurtMarked = true;
            }
        }

        // 4. Tactical Goggles NVG + Hostile Outline
        if (hasNvg && now % 20 == 0) {
            player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 260, 0, true, false));
            for (Monster m : sl.getEntitiesOfClass(Monster.class, player.getBoundingBox().inflate(20.0), Entity::isAlive)) {
                m.addEffect(new MobEffectInstance(MobEffects.GLOWING, 40, 0, true, false));
            }
        }

        // 5. Puritan Coat Passive Recovery + Cleanse, Bamboo Copter Arrow Gust, & Kamen Rider Zero-One Henshin
        if (hasPuritanCoat && now % 60 == 0) {
            player.heal(2.0f);
            player.removeEffect(MobEffects.POISON);
            player.removeEffect(MobEffects.WITHER);
            player.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        }
        if (hasBambooCopter && now % 4 == 0) {
            for (Projectile arrow : sl.getEntitiesOfClass(Projectile.class, player.getBoundingBox().inflate(2.4),
                    p -> p.isAlive() && p.getOwner() != player)) {
                Vec3 away = arrow.position().subtract(player.position()).normalize();
                arrow.setDeltaMovement(away.scale(1.1).add(0, 0.25, 0));
                arrow.hasImpulse = true;
            }
        }

        if (hasKamenBelt) {
            player.fallDistance = 0.0f;
            if (now % 20 == 0) {
                player.addEffect(new MobEffectInstance(MobEffects.JUMP, 60, 2, true, false));
                player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 1, true, false));
                cn.academy.port.arsenal.item.Phase999ItemLogic.syncRiderForm(sl, player, true);
            }
        } else if (wasZeroOne) {
            cn.academy.port.arsenal.item.Phase999ItemLogic.deactivateZeroOne(sl, player);
        }

        // Powered Suit Heavy-Frame Landing Shockwave (>4 blocks fall -> ground slam!)
        if (hasPoweredSuit) {
            float prevFall = player.getPersistentData().getFloat("ArsenalPoweredSuitFall");
            if (!player.onGround()) {
                if (player.fallDistance > prevFall) {
                    player.getPersistentData().putFloat("ArsenalPoweredSuitFall", player.fallDistance);
                }
            } else if (prevFall >= 4.0f) {
                player.getPersistentData().putFloat("ArsenalPoweredSuitFall", 0.0f);
                long slamCd = player.getPersistentData().getLong("ArsenalPoweredSlamCd");
                if (now >= slamCd) {
                    player.getPersistentData().putLong("ArsenalPoweredSlamCd", now + 60L);
                    ArsenalSpec ps = ArsenalCatalog.get("powered_suit");
                    for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(4.5),
                            e -> e != player && e.isAlive() && !e.isAlliedTo(player))) {
                        Vec3 push = foe.position().subtract(player.position()).multiply(1, 0, 1);
                        Vec3 dir = push.lengthSqr() > 1e-4 ? push.normalize() : new Vec3(1, 0, 0);
                        foe.setDeltaMovement(dir.x * 0.85, 0.42, dir.z * 0.85);
                        foe.hurtMarked = true;
                        if (ps != null) {
                            float dmg = ArsenalBalanceCap.clampDamage(ps.tier(), 18.0 + prevFall * 2.0, player, foe);
                            foe.hurt(sl.damageSources().playerAttack(player), dmg);
                        }
                    }
                    ArsenalPayloads.broadcastVfx(sl, "SHOCKWAVE_RING", player.position(), player.position().add(0, 0.2, 0), 4.5f, 20, 0x3CE8FF, 0xFFD24A);
                    sl.playSound(null, player.blockPosition(), SoundEvents.IRON_GOLEM_REPAIR, SoundSource.PLAYERS, 1.0f, 0.65f);
                }
            }
        }

        // 6. Sonic Shoes Water/Lava-Running, Ramming Knockback & Sonic Boom Trail
        if (hasSonicShoes && player.isSprinting()) {
            player.fallDistance = 0.0f;
            BlockPos below = BlockPos.containing(player.getX(), player.getY() - 0.15, player.getZ());
            if ((!sl.getFluidState(below).isEmpty()) && player.getDeltaMovement().y <= 0.05) {
                Vec3 v = player.getDeltaMovement();
                player.setDeltaMovement(v.x * 1.08, 0.04, v.z * 1.08);
                player.hurtMarked = true;
            }
            if (now % 6 == 0) {
                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 0.1, player.getZ(), 4, 0.2, 0.05, 0.2, 0.04);
            }
            for (LivingEntity foe : sl.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(0.8),
                    e -> e != player && e.isAlive() && (e instanceof Enemy) && BioHumArsenalBridge.getTierRank(e) <= 2)) {
                Vec3 ram = foe.position().subtract(player.position()).multiply(1, 0, 1).normalize();
                foe.setDeltaMovement(ram.x * 1.0, 0.45, ram.z * 1.0);
                foe.hurtMarked = true;
            }
        }

        // 7. Hoverboard Low-Altitude Skimming
        boolean holdingBoard = isHolding(player, "grav_board") || player.getPersistentData().getBoolean("ArsenalHoverboardActive");
        if (holdingBoard && hasItemInInventory(player, "grav_board")) {
            player.fallDistance = 0.0f;
            BlockPos below = BlockPos.containing(player.getX(), player.getY() - 0.45, player.getZ());
            if (!sl.getBlockState(below).isAir() || !sl.getFluidState(below).isEmpty()) {
                Vec3 look = player.getLookAngle().multiply(1, 0, 1).normalize();
                if (player.zza > 0 || player.isSprinting()) {
                    player.setDeltaMovement(look.x * 0.62, Math.max(0.02, player.getDeltaMovement().y * 0.5), look.z * 0.62);
                    player.hurtMarked = true;
                }
            }
        }

        // 8. Passive Inventory Gadgets (mag_picker, under_line, sand_of_time, funnel_bits, dimension_pocket, one_ring, stealth_box)
        if ((isWearing(player, EquipmentSlot.CHEST, "stealth_box") || isHolding(player, "stealth_box"))
                && player.isShiftKeyDown() && player.getDeltaMovement().horizontalDistanceSqr() < 0.0025) {
            for (Mob mob : sl.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(20.0), Entity::isAlive)) {
                if (mob.getTarget() == player && BioHumArsenalBridge.getTierRank(mob) <= 2) {
                    mob.setTarget(null);
                }
            }
        }
        if (now % 5 == 0) {
            if (isHolding(player, "mag_picker")) {
                ScienceItemLogic.vacuumDropsAndXp(sl, player, 10.0);
            }
            if (hasItemInInventory(player, "sand_of_time")) {
                data.recordSnapshot(player, now);
            }
        }

        if (now % 10 == 0 && player instanceof ServerPlayer sp && hasItemInInventory(player, "under_line")) {
            var targets = BioHumArsenalBridge.collectRadarTargets(sl, player, 64.0);
            PacketDistributor.sendToPlayer(sp, new ArsenalPayloads.RadarSync(targets));
        }

        if (now % 18 == 0 && hasItemInInventory(player, "funnel_bits")) {
            LivingEntity target = player.getLastHurtMob();
            if (target != null && target.isAlive() && target.distanceToSqr(player) <= 18.0 * 18.0) {
                ArsenalSpec fb = ArsenalCatalog.get("funnel_bits");
                ScienceItemLogic.fireProjectile(sl, player, "funnel_bits", "coil_bolt", fb, 2.2f, 35, 0);
            }
        }

        if (hasAaa && now % 20 == 0) {
            LivingEntity threat = player.getLastHurtByMob();
            if (threat == null || !threat.isAlive() || threat.distanceToSqr(player) > 20.0 * 20.0) {
                threat = player.getLastHurtMob();
            }
            if (threat != null && threat.isAlive() && threat != player && threat.distanceToSqr(player) <= 20.0 * 20.0) {
                ArsenalSpec aaa = ArsenalCatalog.get("aaa_exosuit");
                var proj = cn.academy.port.arsenal.entity.ArsenalEntities.PROJECTILE.get().create(sl);
                if (proj != null) {
                    Vec3 aim = threat.getBoundingBox().getCenter().subtract(player.getEyePosition()).normalize();
                    proj.moveTo(player.getX(), player.getEyeY() + 0.25, player.getZ(), player.getYRot(), player.getXRot());
                    proj.configure(player, "aaa_exosuit", "coil_bolt", aaa.tier(), (float) (aaa.baseDamage() * 0.25), 40, 0);
                    proj.setDeltaMovement(aim.scale(2.4));
                    sl.addFreshEntity(proj);
                }
            }
        }

        // Body Crystal recoil check
        long recoilAt = player.getPersistentData().getLong("ArsenalBodyCrystalRecoilAt");
        if (recoilAt > 0 && now >= recoilAt) {
            player.getPersistentData().remove("ArsenalBodyCrystalRecoilAt");
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, 0));
        }

        // One Ring wraith stealth upkeep
        if (player.getPersistentData().getBoolean("ArsenalOneRingActive")) {
            if (hasItemInInventory(player, "one_ring")) {
                if (now % 20 == 0) {
                    player.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40, 0, true, false));
                    player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 240, 0, true, false));
                }
                if (now % 80 == 0) player.causeFoodExhaustion(0.5f);
            } else {
                player.getPersistentData().putBoolean("ArsenalOneRingActive", false);
            }
        }

        // Dimension Pocket auto-feeder
        if (now % 30 == 0 && data.pocketAutoFeed && player.getFoodData().needsFood() && hasItemInInventory(player, "dimension_pocket")) {
            for (int i = 0; i < data.dimensionPocket.size(); i++) {
                ItemStack food = data.dimensionPocket.get(i);
                FoodProperties fp = food.get(DataComponents.FOOD);
                if (!food.isEmpty() && fp != null) {
                    player.getFoodData().eat(fp.nutrition(), fp.saturation());
                    food.shrink(1);
                    PlayerArsenalData.saveToPlayer(player);
                    break;
                }
            }
        }

        // Gravity Gun telekinetic hold
        if (data.heldGravityEntity != null) {
            Entity held = sl.getEntity(data.heldGravityEntity);
            if (held != null && held.isAlive() && isHolding(player, "gravity_gun")) {
                Vec3 holdAt = player.getEyePosition().add(player.getLookAngle().scale(2.5));
                held.moveTo(holdAt.x, holdAt.y - 0.35, holdAt.z);
                held.setDeltaMovement(Vec3.ZERO);
                held.fallDistance = 0.0f;
                if (now % 2 == 0) {
                    Vec3 look = player.getLookAngle().normalize();
                    Vec3 right = new Vec3(-look.z, 0, look.x);
                    right = right.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : right.normalize();
                    Vec3 muzzle = player.getEyePosition().add(look.scale(0.65)).add(right.scale(0.30)).add(0, -0.16, 0);
                    ArsenalPayloads.broadcastVfx(sl, "TETHER_FILAMENT", muzzle, held.getBoundingBox().getCenter(),
                            1.0f, 8, 0xFF7B18, 0xFFE882);
                }
            } else {
                data.heldGravityEntity = null;
            }
        }

        // Timed Small-Light shrink auto-restore with headroom safety
        Phase999ItemLogic.tryTickShrinkExpiry(sl, player);

        if (now % 200 == 0) {
            PlayerArsenalData.saveToPlayer(player);
        }
    }

    @SubscribeEvent
    public static void onKnockBack(LivingKnockBackEvent event) {
        LivingEntity entity = event.getEntity();
        long now = entity.level().getGameTime();
        if (entity.getVehicle() instanceof ArsenalFieldEntity field && "plastic_chair".equals(field.fieldKind())) {
            event.setCanceled(true);
            return;
        }
        if (entity.getPersistentData().getLong("ArsenalPlasticChairSeatedUntil") > now
                || entity.getPersistentData().getLong("Arsenal999BubbleProtectedUntil") > now) {
            event.setCanceled(true);
            return;
        }
        if (entity instanceof Player p && p.getPersistentData().getBoolean("ArsenalZeroOneActive")) {
            event.setStrength(event.getStrength() * 0.35f);
        }
    }

    @SubscribeEvent
    public static void onTargetChange(LivingChangeTargetEvent event) {
        if (!(event.getNewAboutToBeSetTarget() instanceof Player player)) return;
        if (!(event.getEntity() instanceof Mob mob)) return;
        if (BioHumArsenalBridge.getTierRank(mob) > 2) return;

        // 1. Cardboard Stealth Box: sneak & stand still -> ordinary enemies completely ignore you!
        ItemStack chest = player.getItemBySlot(EquipmentSlot.CHEST);
        boolean hasBox = (chest.getItem() instanceof ArsenalArmorItem arm && "stealth_box".equals(arm.spec().id()))
                || isHolding(player, "stealth_box");
        if (hasBox) {
            if (player.isShiftKeyDown() && player.getDeltaMovement().horizontalDistanceSqr() < 0.0025) {
                event.setNewAboutToBeSetTarget(null);
                return;
            }
        }
        // 2. Optical Camo / Invisibility Cloak / One Ring stealth
        boolean cloaked = (chest.getItem() instanceof ArsenalArmorItem a && ("optic_cloak".equals(a.spec().id()) || "invis_cloak".equals(a.spec().id())))
                || player.getPersistentData().getBoolean("ArsenalOneRingActive");
        if (cloaked && mob.distanceToSqr(player) > 4.0 * 4.0
                && (player.tickCount - player.getLastHurtMobTimestamp() > 40)) {
            event.setNewAboutToBeSetTarget(null);
        }
    }

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || !(player.level() instanceof ServerLevel sl)) return;
        long now = sl.getGameTime();
        var src = event.getSource();

        // 1. Fall immunity from Rocket Jumper / Hoverboard
        if (src.is(DamageTypeTags.IS_FALL) && player.getPersistentData().getLong("ArsenalNoFallUntil") > now) {
            event.setCanceled(true);
            return;
        }

        // 2. Frying Pan rear projectile deflection + Cloak of Levitation rear block!
        if (src.is(DamageTypeTags.IS_PROJECTILE) && src.getDirectEntity() instanceof Projectile proj) {
            Vec3 fromProj = proj.position().subtract(player.position()).multiply(1, 0, 1);
            Vec3 look = player.getLookAngle().multiply(1, 0, 1);
            boolean fromBehind = fromProj.lengthSqr() > 1e-4 && fromProj.normalize().dot(look.normalize()) < -0.05;
            if (fromBehind && (isHolding(player, "frying_pan") || isWearing(player, EquipmentSlot.CHEST, "cloak_of_levitation"))) {
                sl.playSound(null, player.blockPosition(), SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.85f, 1.85f);
                sl.sendParticles(ParticleTypes.CRIT, player.getX(), player.getY() + 1.0, player.getZ(), 10, 0.25, 0.25, 0.25, 0.15);
                proj.discard();
                event.setCanceled(true);
                return;
            }
            // Funnel bits 30% arrow interception
            if (hasItemInInventory(player, "funnel_bits") && sl.random.nextFloat() < 0.30f) {
                proj.discard();
                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 1.2, player.getZ(), 8, 0.3, 0.3, 0.3, 0.05);
                event.setCanceled(true);
                return;
            }
        }

        // 3. Rune Ward Cards & Hi-Nu Pyramid Shield interception
        if (player.getPersistentData().getLong("ArsenalHiNuPyramidUntil") > now && src.is(DamageTypeTags.IS_PROJECTILE)) {
            event.setCanceled(true);
            return;
        }
        int wards = player.getPersistentData().getInt("ArsenalRuneWardsLeft");
        if (wards > 0 && player.getPersistentData().getLong("ArsenalRuneWardsUntil") > now && !src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            player.getPersistentData().putInt("ArsenalRuneWardsLeft", wards - 1);
            if (src.getEntity() instanceof LivingEntity atk) atk.igniteForSeconds(4);
            sl.sendParticles(ParticleTypes.FLAME, player.getX(), player.getY() + 1.0, player.getZ(), 16, 0.5, 0.5, 0.5, 0.06);
            event.setCanceled(true);
            return;
        }

        // 4. Active Shield / Lightsaber / Sage Mirror / HF Katana Guard & Parry!
        if (player.isUsingItem() && player.getUseItem().getItem() instanceof ArsenalGeoItem geo) {
            String gid = geo.spec().id();
            if ("funny_shield".equals(gid)) {
                for (Monster m : sl.getEntitiesOfClass(Monster.class, player.getBoundingBox().inflate(12.0), Entity::isAlive)) {
                    m.setTarget(player);
                }
                sl.sendParticles(ParticleTypes.FIREWORK, player.getX(), player.getY() + 1.2, player.getZ(), 20, 0.5, 0.5, 0.5, 0.12);
                sl.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.9f, 1.35f);
                ArsenalPayloads.broadcastVfx(sl, "SONIC_RING", player.position().add(0, 1.0, 0),
                        player.position().add(0, 1.0, 0), 4.5f, 14, 0xFFD438, 0xFF6B58);
                event.setCanceled(true);
                return;
            }
            if (("sage_mirror".equals(gid) || "lightsaber".equals(gid)) && src.getDirectEntity() instanceof Projectile proj) {
                Entity shooter = src.getEntity();
                Vec3 backDir = shooter != null
                        ? shooter.getBoundingBox().getCenter().subtract(player.getEyePosition()).normalize()
                        : player.getLookAngle().normalize();
                if (shooter instanceof LivingEntity foe) {
                    float refl = ArsenalBalanceCap.clampDamage(geo.spec().tier(), event.getAmount() * 1.2, player, foe);
                    foe.hurt(sl.damageSources().indirectMagic(player, player), refl);
                }
                proj.setDeltaMovement(backDir.scale(1.8));
                proj.setOwner(player);
                sl.playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0f, 1.5f);
                event.setCanceled(true);
                return;
            }
            if ("hf_katana".equals(gid) && player.getPersistentData().getLong("ArsenalParryWindowUntil") > now) {
                sl.playSound(null, player.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.7f, 1.85f);
                sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, player.getX(), player.getY() + 1.0, player.getZ(), 18, 0.3, 0.3, 0.3, 0.15);
                event.setCanceled(true);
                return;
            }
            if ("riot_shield".equals(gid) || "vibranium_shield".equals(gid)) {
                sl.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.9f, 1.1f);
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    public static void onDamagePre(LivingDamageEvent.Pre event) {
        if (event.getSource().getEntity() instanceof Player attacker && attacker.level() instanceof ServerLevel atkSl) {
            LivingEntity victim = event.getEntity();
            // 1. Tactical Goggles +12% vs marked glowing targets
            if (isWearing(attacker, EquipmentSlot.HEAD, "tac_goggles") && victim.hasEffect(MobEffects.GLOWING)) {
                event.setNewDamage(event.getNewDamage() * 1.12f);
            }
            // 2. Stealth Box / Optic Cloak ambush strike bonus
            if (isWearing(attacker, EquipmentSlot.CHEST, "stealth_box") && attacker.isShiftKeyDown()) {
                event.setNewDamage(event.getNewDamage() * 1.60f);
                atkSl.sendParticles(ParticleTypes.CRIT, victim.getX(), victim.getY() + 1.0, victim.getZ(), 14, 0.3, 0.3, 0.3, 0.15);
            } else if (isWearing(attacker, EquipmentSlot.CHEST, "optic_cloak") && attacker.hasEffect(MobEffects.INVISIBILITY)) {
                event.setNewDamage(event.getNewDamage() * 1.45f);
                atkSl.sendParticles(ParticleTypes.CRIT, victim.getX(), victim.getY() + 1.0, victim.getZ(), 18, 0.4, 0.4, 0.4, 0.18);
            }
            // 3. Saint Regalia holy break-through bonus
            if (isWearing(attacker, EquipmentSlot.CHEST, "saint_regalia")) {
                ArsenalSpec sr = ArsenalCatalog.get("saint_regalia");
                if (sr != null) {
                    float cap = ArsenalBalanceCap.clampDamage(sr.tier(), event.getNewDamage() + 45.0, attacker, victim);
                    event.setNewDamage(cap);
                }
            }
            // 4. Kamen Rider Zero-One Airborne Sprint-Attack -> Rising Impact bonus surge!
            if (attacker.getPersistentData().getBoolean("ArsenalZeroOneActive")
                    && !attacker.onGround() && attacker.getDeltaMovement().y < -0.05) {
                long nowAtk = atkSl.getGameTime();
                long kickCd = attacker.getPersistentData().getLong("ArsenalZeroOneKickCd");
                if (nowAtk >= kickCd) {
                    attacker.getPersistentData().putLong("ArsenalZeroOneKickCd", nowAtk + 80L);
                    ArsenalSpec kb = ArsenalCatalog.get("kamen_belt");
                    if (kb != null) {
                        float bonus = ArsenalBalanceCap.clampDamage(kb.tier(), event.getNewDamage() + kb.baseDamage() * 0.65, attacker, victim);
                        event.setNewDamage(bonus);
                        ArsenalPayloads.broadcastVfx(atkSl, "SHOCKWAVE_RING", victim.position(),
                                victim.position().add(0, 0.5, 0), 3.0f, 18, 0xD8F624, 0xFF2838);
                        ArsenalSounds.playAt(atkSl, victim.position().add(0, 0.6, 0), ArsenalSounds.ZEROONE_RISING_IMPACT, 0.88f, 1.12f);
                    }
                }
            }
        }

        if (!(event.getEntity() instanceof Player player) || !(player.level() instanceof ServerLevel sl)) return;
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        long now = sl.getGameTime();
        var data = PlayerArsenalData.get(player);
        float incoming = event.getNewDamage();
        if (incoming <= 0.0f) return;

        // Apply independent worn armor Damage Reduction % (15%-40% per suit, capped at 48% total)
        double wornDr = Math.min(0.48, Math.max(0.0, player.getPersistentData().getDouble("ArsenalWornDrFrac")));
        if (wornDr > 0.0) {
            incoming *= (float) (1.0 - wornDr);
        }

        // Puritan Coat extra 25% magic/fire mitigation
        if (isWearing(player, EquipmentSlot.CHEST, "puritan_coat")
                && (event.getSource().is(DamageTypeTags.IS_FIRE) || event.getSource().is(DamageTypeTags.WITCH_RESISTANT_TO))) {
            incoming *= 0.75f;
        }

        // Powered Suit shock-absorbing heavy frame mitigates fall & explosion impacts
        if (isWearing(player, EquipmentSlot.CHEST, "powered_suit")
                && (event.getSource().is(DamageTypeTags.IS_FALL) || event.getSource().is(DamageTypeTags.IS_EXPLOSION))) {
            incoming *= 0.70f;
        }

        // 999 Safe Observation Bubble cushions extreme T6/T7 impact spikes for survival escape!
        if (player.getPersistentData().getLong("Arsenal999BubbleProtectedUntil") > now) {
            incoming *= 0.20f;
        }

        data.lastHurtTick = now;
        if (data.shield > 0.0) {
            double absorbed = Math.min(data.shield, incoming);
            data.shield -= absorbed;
            incoming -= (float) absorbed;
            if (player instanceof ServerPlayer sp) {
                PacketDistributor.sendToPlayer(sp, new ArsenalPayloads.ShieldSync(data.shield, data.maxShield));
            }
        }

        // Near-death automatic rescues (Sand of Time, Mirage Mirror, DM Wings, AAA Exosuit, Saint Regalia)!
        if (incoming >= player.getHealth()) {
            if (hasItemInInventory(player, "sand_of_time") && data.isRescueReady("sand_of_time", now)) {
                data.armRescueCooldown("sand_of_time", now + 1800L);
                if (Phase999ItemLogic.rewindFiveSeconds(sl, player)) {
                    event.setNewDamage(0.0f);
                    return;
                }
            }
            if (hasItemInInventory(player, "mirage_mirror") && data.isRescueReady("mirage_mirror", now)) {
                data.armRescueCooldown("mirage_mirror", now + 600L);
                Phase999ItemLogic.triggerMirageBackstep(sl, player);
                player.setHealth(Math.max(4.0f, player.getMaxHealth() * 0.25f));
                event.setNewDamage(0.0f);
                return;
            }
            String rescueSuit = isWearing(player, EquipmentSlot.CHEST, "aaa_exosuit") ? "aaa_exosuit"
                    : (isWearing(player, EquipmentSlot.CHEST, "saint_regalia") ? "saint_regalia"
                    : (isWearing(player, EquipmentSlot.CHEST, "dm_wings_rig") ? "dm_wings_rig" : null));
            if (rescueSuit != null && data.isRescueReady(rescueSuit, now)) {
                int cd = "dm_wings_rig".equals(rescueSuit) ? 900 : 1200;
                data.armRescueCooldown(rescueSuit, now + cd);
                player.setHealth(player.getMaxHealth() * 0.45f);
                data.shield = Math.max(data.shield, data.maxShield * 0.50);
                player.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 80, 2));
                ArsenalPayloads.broadcastVfx(sl, "HEX_DOME", player.position(), player.position().add(0, 2.0, 0), 3.0f, 35, 0xFFE27A, 0x5CE8FF);
                sl.playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.9f, 1.2f);
                event.setNewDamage(0.0f);
                return;
            }
        }

        event.setNewDamage(Math.max(0.0f, incoming));
    }

    /**
     * Non-conflicting urban & elite loot drops (does not touch CityArchitectureLootRegressionTest JSON whitelist!).
     */
    @SubscribeEvent
    public static void onLivingDrops(LivingDropsEvent event) {
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel sl) || !(event.getSource().getEntity() instanceof Player)) return;
        int tier = BioHumArsenalBridge.getTierRank(victim);
        double maxHp = victim.getMaxHealth();

        if (tier >= 1 || maxHp >= 40.0) {
            if (sl.random.nextFloat() < 0.25f) {
                dropLoot(sl, event, "tactical_chip");
            }
            if (sl.random.nextFloat() < 0.22f) {
                dropLoot(sl, event, "grimoire_page");
            }
            if (sl.random.nextFloat() < 0.20f) {
                dropLoot(sl, event, "phase999_shard");
            }
        }
        if (tier >= 3 || maxHp >= 180.0) {
            if (sl.random.nextFloat() < 0.45f) {
                dropLoot(sl, event, "blueprint_chip");
            }
        }
    }

    private static void dropLoot(ServerLevel sl, LivingDropsEvent event, String id) {
        Item item = ArsenalRegistries.item(id);
        if (item != null) {
            LivingEntity v = event.getEntity();
            event.getDrops().add(new ItemEntity(sl, v.getX(), v.getY() + 0.3, v.getZ(), new ItemStack(item)));
        }
    }

    private static boolean isHolding(Player player, String itemId) {
        Item item = ArsenalRegistries.item(itemId);
        return item != null && (player.getMainHandItem().is(item) || player.getOffhandItem().is(item));
    }

    private static boolean isWearing(Player player, EquipmentSlot slot, String itemId) {
        Item item = ArsenalRegistries.item(itemId);
        return item != null && player.getItemBySlot(slot).is(item);
    }

    public static boolean hasItemInInventory(Player player, String itemId) {
        Item item = ArsenalRegistries.item(itemId);
        if (item == null) return false;
        if (player.getMainHandItem().is(item) || player.getOffhandItem().is(item)) return true;
        for (int i = 0; i < player.getInventory().items.size(); i++) {
            if (player.getInventory().items.get(i).is(item)) return true;
        }
        return false;
    }
}
