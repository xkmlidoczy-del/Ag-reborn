package cn.academy.port.qa;

import cn.academy.port.arsenal.ArsenalCatalog;
import cn.academy.port.arsenal.ArsenalRegistries;
import cn.academy.port.arsenal.block.ArsenalFacilityBlockEntity;
import cn.academy.port.arsenal.entity.ArsenalFieldEntity;
import cn.academy.port.arsenal.item.ArsenalArmorItem;
import cn.academy.port.arsenal.item.MagicItemLogic;
import cn.academy.port.arsenal.item.Phase999ItemLogic;
import cn.academy.port.arsenal.item.ScienceItemLogic;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * 1280x720 Live Headless Client Showcase Director for Arsenal-999:
 * Builds a clean illuminated outdoor exhibition plaza and triggers real 3D display stands,
 * 4-arm laser 3D printing, 4-pillar cathedral rituals, skyward apex linked forges, 999 gacha beams,
 * wearable 3D exosuits, Under_Line 64m radar HUD, Railgun Mach shockwave cones, Phase Cleaver rifts,
 * Gate of Babylon golden portals, and Excalibur light torrents for visual verification & MP4 recording.
 */
public final class ArsenalShowcaseQa {
    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();
    private ArsenalShowcaseQa() {}

    /** QA-only deterministic playback of one exact sound file, bypassing normal weighted selection. */
    public static void playExactSound(Minecraft mc, String spec) {
        int split = spec.lastIndexOf('@');
        if (split <= 0 || split == spec.length() - 1) {
            throw new IllegalArgumentException("Expected <event_id>@<sound_resource_id>: " + spec);
        }
        var eventId = net.minecraft.resources.ResourceLocation.tryParse(spec.substring(0, split));
        var soundId = net.minecraft.resources.ResourceLocation.tryParse(spec.substring(split + 1));
        if (eventId == null || soundId == null) throw new IllegalArgumentException("Invalid sound ids: " + spec);
        var manager = mc.getSoundManager();
        var weighed = manager.getSoundEvent(eventId);
        if (weighed == null) throw new IllegalStateException("Unknown sound event: " + eventId);
        net.minecraft.client.resources.sounds.Sound selected = null;
        try {
            Field listField = net.minecraft.client.sounds.WeighedSoundEvents.class.getDeclaredField("list");
            listField.setAccessible(true);
            for (Object entry : (java.util.List<?>) listField.get(weighed)) {
                if (entry instanceof net.minecraft.client.resources.sounds.Sound sound
                        && sound.getLocation().equals(soundId)) {
                    selected = sound;
                    break;
                }
            }
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot inspect sound event " + eventId, error);
        }
        if (selected == null) {
            throw new IllegalStateException("Sound resource " + soundId + " is not registered under " + eventId);
        }
        var instance = new ExactSoundInstance(eventId, selected);
        manager.play(instance);
        LOG.info("QA_EXACT_SOUND event={} resource={} resolved={}", eventId, soundId, instance.getSound() == selected);
    }

    private static final class ExactSoundInstance extends net.minecraft.client.resources.sounds.AbstractSoundInstance {
        private final net.minecraft.client.resources.sounds.Sound selected;

        private ExactSoundInstance(net.minecraft.resources.ResourceLocation eventId,
                                   net.minecraft.client.resources.sounds.Sound selected) {
            super(eventId, net.minecraft.sounds.SoundSource.MASTER,
                    net.minecraft.client.resources.sounds.SoundInstance.createUnseededRandom());
            this.selected = selected;
            this.volume = 1.0f;
            this.pitch = 1.0f;
            this.attenuation = net.minecraft.client.resources.sounds.SoundInstance.Attenuation.NONE;
            this.relative = true;
        }

        @Override
        public net.minecraft.client.sounds.WeighedSoundEvents resolve(
                net.minecraft.client.sounds.SoundManager manager) {
            this.sound = selected;
            return manager.getSoundEvent(getLocation());
        }
    }

    public static void step(Minecraft mc, String arg) {
        var server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return;
        if (arg.startsWith("playsfx_exact:")) {
            playExactSound(mc, arg.substring("playsfx_exact:".length()));
            return;
        }
        var uid = mc.player.getUUID();

        server.submit(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(uid);
            if (sp == null) return;
            ServerLevel sl = sp.serverLevel();
            BlockPos base = new BlockPos(0, 64, 0);

            if (arg.startsWith("o5_")) {
                handleO5Showcase(sl, sp, base, arg);
                return;
            }
            if (arg.startsWith("rec_prep:")) {
                prepareItemUsageStage(sl, sp, base, arg.substring("rec_prep:".length()));
                return;
            }
            if (arg.startsWith("rec_use:")) {
                triggerItemUsagePrimary(sl, sp, base, arg.substring("rec_use:".length()));
                return;
            }
            if (arg.startsWith("rec_act2:")) {
                triggerItemUsageSecondary(sl, sp, base, arg.substring("rec_act2:".length()));
                return;
            }
            if (arg.startsWith("hand_hold:")) {
                String hid = arg.substring("hand_hold:".length());
                sp.closeContainer();
                sp.stopRiding();
                sl.setDayTime(2500L);
                sp.setDeltaMovement(Vec3.ZERO);
                sp.getInventory().clearContent();
                for (EquipmentSlot slot : EquipmentSlot.values()) sp.setItemSlot(slot, ItemStack.EMPTY);
                var arenaBox = new net.minecraft.world.phys.AABB(base).inflate(45.0);
                for (var ent : sl.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, arenaBox, e -> e != sp)) {
                    ent.discard();
                }
                sp.teleportTo(sl, 0.5, 64.0, 0.5, 0.0f, 0.0f);
                for (int dx = -8; dx <= 8; dx++) {
                    for (int dz = -6; dz <= 10; dz++) {
                        boolean accent = (Math.abs(dx) % 4 == 0) || (Math.abs(dz) % 4 == 0);
                        sl.setBlock(base.offset(dx, -1, dz),
                                (accent ? Blocks.POLISHED_DEEPSLATE : Blocks.SMOOTH_QUARTZ).defaultBlockState(), 3);
                        for (int dy = 0; dy <= 10; dy++) sl.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
                    }
                }
                Item hit = ArsenalRegistries.item(hid);
                if (hit != null) {
                    sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(hit));
                    if ("riot_shield".equals(hid)) sp.startUsingItem(InteractionHand.MAIN_HAND);
                    else sp.stopUsingItem();
                }
                return;
            }
            if (arg.startsWith("hand_cycle:")) {
                String[] parts = arg.substring("hand_cycle:".length()).split(":");
                String hid = parts[0];
                int times = parts.length > 1 ? Integer.parseInt(parts[1]) : 1;
                prepareItemUsageStage(sl, sp, base, hid);
                sp.getInventory().clearContent();
                Item hit = ArsenalRegistries.item(hid);
                if (hit != null) {
                    sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(hit));
                    sp.setShiftKeyDown(true);
                    for (int i = 0; i < times; i++) {
                        sp.getCooldowns().removeCooldown(hit);
                        hit.use(sl, sp, InteractionHand.MAIN_HAND);
                    }
                    sp.setShiftKeyDown(false);
                }
                return;
            }
            if (arg.startsWith("wear_hud:")) {
                String suitId = arg.substring("wear_hud:".length());
                prepareItemUsageStage(sl, sp, base, suitId);
                Item suitItem = ArsenalRegistries.item(suitId);
                if (suitItem instanceof ArsenalArmorItem armor) {
                    sp.setItemSlot(armor.getEquipmentSlot(), new ItemStack(armor));
                    var data = cn.academy.port.arsenal.PlayerArsenalData.get(sp);
                    data.shield = data.maxShield * 0.82f;
                }
                return;
            }
            if (arg.startsWith("gate_demo:")) {
                int mode = Integer.parseInt(arg.substring("gate_demo:".length()));
                prepareItemUsageStage(sl, sp, base, "gate_of_babylon");
                sp.setXRot(mode == 0 ? 14.0f : 4.0f);
                ItemStack stack = sp.getMainHandItem();
                if (!stack.isEmpty()) {
                    for (int i = 0; i < mode; i++) {
                        cn.academy.port.arsenal.item.ArsenalGeoItem.cycleMode(stack, 2);
                    }
                    sp.getCooldowns().removeCooldown(stack.getItem());
                    stack.getItem().use(sl, sp, InteractionHand.MAIN_HAND);
                }
                return;
            }
            if (arg.startsWith("gate_cast:")) {
                int mode = Integer.parseInt(arg.substring("gate_cast:".length()));
                ItemStack stack = sp.getMainHandItem();
                if (!stack.isEmpty()) {
                    if (mode == 1) {
                        var vault = cn.academy.port.arsenal.PlayerArsenalData.get(sp).babylonVault;
                        String[] relics = {
                                "excalibur", "ascalon_sword", "master_sword", "dark_moon_gs",
                                "vibranium_shield", "funny_shield", "gate_of_babylon", "lightsaber",
                                "phase_cleaver", "five_over_rail", "kamen_belt", "cube_999"
                        };
                        for (int i = 0; i < relics.length; i++) {
                            Item relic = ArsenalRegistries.item(relics[i]);
                            if (relic != null) vault.set(i, new ItemStack(relic));
                        }
                    }
                    var tag = new net.minecraft.nbt.CompoundTag();
                    tag.putInt("ArsenalMode", mode);
                    stack.set(net.minecraft.core.component.DataComponents.CUSTOM_DATA,
                            net.minecraft.world.item.component.CustomData.of(tag));
                    sp.getCooldowns().removeCooldown(stack.getItem());
                    stack.getItem().use(sl, sp, InteractionHand.MAIN_HAND);
                }
                return;
            }
            if ("shrink_demo".equals(arg)) {
                prepareItemUsageStage(sl, sp, base, "small_light");
                sp.setXRot(5.0f);
                sp.getCooldowns().removeCooldown(sp.getMainHandItem().getItem());
                sp.getMainHandItem().getItem().use(sl, sp, InteractionHand.MAIN_HAND);
                return;
            }
            if ("gravity_demo".equals(arg)) {
                prepareItemUsageStage(sl, sp, base, "gravity_gun");
                sp.setXRot(6.0f);
                sp.getCooldowns().removeCooldown(sp.getMainHandItem().getItem());
                sp.getMainHandItem().getItem().use(sl, sp, InteractionHand.MAIN_HAND);
                return;
            }
            if ("v5_hud_audit".equals(arg)) {
                prepareItemUsageStage(sl, sp, base, "lightsaber");
                sp.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ArsenalRegistries.item("under_line")));
                sp.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ArsenalRegistries.item("aaa_exosuit")));
                sp.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ArsenalRegistries.item("vibranium_shield")));
                var data = cn.academy.port.arsenal.PlayerArsenalData.get(sp);
                data.maxShield = 1800.0f;
                data.shield = 1480.0f;
                var h1 = EntityType.HUSK.create(sl);
                var h2 = EntityType.WITHER_SKELETON.create(sl);
                var h3 = EntityType.WARDEN.create(sl);
                if (h1 != null && h2 != null && h3 != null) {
                    h1.setNoAi(true); h1.moveTo(-3.2, 64.0, 6.8, 180f, 0f); sl.addFreshEntity(h1);
                    h2.setNoAi(true); h2.moveTo(3.4, 64.0, 8.6, 180f, 0f); sl.addFreshEntity(h2);
                    h3.setNoAi(true); h3.moveTo(0.5, 64.0, 11.5, 180f, 0f); sl.addFreshEntity(h3);
                    var targets = java.util.List.of(
                            new cn.academy.port.arsenal.compat.BioHumArsenalBridge.RadarTarget(
                                    h3.getId(), "远古守卫者", 6, 0.76f, 0.62f, true, "sonic_boom", 0.5, 65.5, 11.5),
                            new cn.academy.port.arsenal.compat.BioHumArsenalBridge.RadarTarget(
                                    h2.getId(), "凋灵骷髅精英", 4, 0.88f, 0.35f, false, "", 3.4, 65.2, 8.6),
                            new cn.academy.port.arsenal.compat.BioHumArsenalBridge.RadarTarget(
                                    h1.getId(), "重装尸壳", 2, 0.54f, 0.0f, false, "", -3.2, 65.1, 6.8),
                            new cn.academy.port.arsenal.compat.BioHumArsenalBridge.RadarTarget(
                                    99901, "后方潜伏体", 3, 0.92f, 0.20f, false, "", -6.0, 65.0, -8.5)
                    );
                    net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(sp,
                            new cn.academy.port.arsenal.ArsenalPayloads.RadarSync(targets));
                    net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(sp,
                            new cn.academy.port.arsenal.ArsenalPayloads.ShieldSync(1480.0, 1800.0, 42, "aaa_exosuit", 0));
                }
                sp.teleportTo(sl, 0.5, 64.0, 0.5, 0.0f, 4.0f);
                return;
            }
            if ("v5_open_babylon".equals(arg)) {
                sp.closeContainer();
                var data = cn.academy.port.arsenal.PlayerArsenalData.get(sp);
                data.babylonVault.set(0, new ItemStack(ArsenalRegistries.item("excalibur")));
                data.babylonVault.set(1, new ItemStack(ArsenalRegistries.item("ascalon_sword")));
                data.babylonVault.set(2, new ItemStack(ArsenalRegistries.item("master_sword")));
                data.babylonVault.set(3, new ItemStack(ArsenalRegistries.item("dark_moon_gs")));
                data.babylonVault.set(4, new ItemStack(ArsenalRegistries.item("vibranium_shield")));
                data.babylonVault.set(5, new ItemStack(ArsenalRegistries.item("funny_shield")));
                sp.openMenu(new net.minecraft.world.SimpleMenuProvider(
                        (cid, inv, p) -> new cn.academy.port.arsenal.menu.SpatialStorageMenu(cid, inv, false, 1),
                        net.minecraft.network.chat.Component.literal("王之财宝 · 黄金空间宝库")
                ), buf -> {
                    buf.writeBoolean(false);
                    buf.writeVarInt(1);
                });
                return;
            }
            if (arg.startsWith("v63_")) {
                handleV63Showcase(sl, sp, base, arg);
                return;
            }
            if (arg.startsWith("v64_")) {
                handleV64Showcase(sl, sp, base, arg);
                return;
            }

            switch (arg) {
                case "stage_plaza" -> {
                    sl.setDayTime(1000L); // Crisp morning light for clear 3D silhouette & emissive contrast
                    // Build clean 36x36 quartz/deepslate exhibition plaza
                    for (int dx = -18; dx <= 18; dx++) {
                        for (int dz = -18; dz <= 18; dz++) {
                            boolean trim = (Math.abs(dx) % 6 == 0) || (Math.abs(dz) % 6 == 0);
                            sl.setBlock(base.offset(dx, -1, dz),
                                    (trim ? Blocks.POLISHED_DEEPSLATE : Blocks.SMOOTH_QUARTZ).defaultBlockState(), 3);
                            for (int dy = 0; dy <= 8; dy++) {
                                sl.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
                            }
                        }
                    }

                    // Row 1 (Z = +6): Dual Display Gallery (8 Holographic Displays + 8 Arcane Pedestals mounting 16 iconic Tier 0-IV 3D items!)
                    String[] showcaseIds = {
                            "sonic_pick", "wire_netgun", "five_over_rail", "kihara_gauntlet",
                            "phase_cleaver", "singularity_cannon", "aaa_exosuit", "dm_wings_rig",
                            "rune_stylus", "shichiten_blade", "blasting_rod", "ascalon_sword",
                            "original_grimoire", "saint_regalia", "excalibur", "cube_999"
                    };
                    for (int i = 0; i < showcaseIds.length; i++) {
                        int x = -15 + i * 2;
                        BlockPos standPos = base.offset(x, 0, 6);
                        String standId = i < 8 ? "holographic_display" : "arcane_pedestal";
                        sl.setBlock(standPos, ArsenalRegistries.block(standId).defaultBlockState(), 3);
                        if (sl.getBlockEntity(standPos) instanceof ArsenalFacilityBlockEntity be) {
                            Item item = ArsenalRegistries.item(showcaseIds[i]);
                            if (item != null) be.setDisplayedStack(new ItemStack(item));
                        }
                    }

                    // Motivated Plastic Chair offset to left foreground so center view stays unobstructed
                    var chair = cn.academy.port.arsenal.entity.ArsenalEntities.FIELD.get().create(sl);
                    if (chair != null) {
                        chair.moveTo(base.getX() - 4.8, base.getY(), base.getZ() + 3.5, 160f, 0f);
                        chair.configure(sp.getUUID(), "plastic_chair", "plastic_chair", 1.0f, 2400, 0);
                        sl.addFreshEntity(chair);
                    }

                    // Row 2 (Z = -9): Live 3D Laser Printer + Cathedral Ritual Altar + Apex Linked Forges + 999 Gacha!
                    BlockPos repPos = base.offset(-10, 0, -9);
                    sl.setBlock(repPos, ArsenalRegistries.block("phase_replicator").defaultBlockState(), 3);
                    if (sl.getBlockEntity(repPos) instanceof ArsenalFacilityBlockEntity be) {
                        be.autoBuildMultiblockForTestOrCreative(sl);
                        be.injectEnergy(20_000_000.0);
                        be.setBlueprintsUnlocked(true);
                        be.startCrafting(sl, null, "five_over_rail", false);
                    }

                    BlockPos treePos = base.offset(-10, 0, -15);
                    sl.setBlock(treePos, ArsenalRegistries.block("tree_diagram_forge").defaultBlockState(), 3);
                    if (sl.getBlockEntity(treePos) instanceof ArsenalFacilityBlockEntity be) {
                        be.autoBuildMultiblockForTestOrCreative(sl);
                        be.injectEnergy(50_000_000.0);
                        be.setBlueprintsUnlocked(true);
                        be.startCrafting(sl, null, "phase_cleaver", false);
                    }

                    BlockPos altarPos = base.offset(10, 0, -9);
                    sl.setBlock(altarPos, ArsenalRegistries.block("astral_ritual_altar").defaultBlockState(), 3);
                    if (sl.getBlockEntity(altarPos) instanceof ArsenalFacilityBlockEntity be) {
                        be.autoBuildMultiblockForTestOrCreative(sl);
                        be.startCrafting(sl, null, "ascalon_sword", false);
                    }

                    BlockPos sephPos = base.offset(10, 0, -15);
                    sl.setBlock(sephPos, ArsenalRegistries.block("sephiroth_forge").defaultBlockState(), 3);
                    if (sl.getBlockEntity(sephPos) instanceof ArsenalFacilityBlockEntity be) {
                        be.autoBuildMultiblockForTestOrCreative(sl);
                        be.startCrafting(sl, null, "original_grimoire", false);
                    }

                    BlockPos gachaPos = base.offset(0, 0, -9);
                    sl.setBlock(gachaPos, ArsenalRegistries.block("phase999_gacha").defaultBlockState(), 3);
                    if (sl.getBlockEntity(gachaPos) instanceof ArsenalFacilityBlockEntity be) {
                        be.startGachaRoll(sl, sp, true);
                    }

                    // Equip player with 3D A.A.A. Exosuit, Under_Line HUD goggles, and Phase Cleaver!
                    sp.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ArsenalRegistries.item("under_line")));
                    sp.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ArsenalRegistries.item("aaa_exosuit")));
                    sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ArsenalRegistries.item("five_over_rail")));
                    sp.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ArsenalRegistries.item("vibranium_shield")));
                    sp.teleportTo(sl, 0.5, 64.0, 2.0, 0.0f, 8.0f);
                }
                case "sit_chair" -> {
                    for (ArsenalFieldEntity f : sl.getEntitiesOfClass(ArsenalFieldEntity.class, sp.getBoundingBox().inflate(12.0),
                            e -> "plastic_chair".equals(e.fieldKind()))) {
                        sp.startRiding(f, true);
                        break;
                    }
                }
                case "fire_railgun_and_vfx" -> {
                    sp.stopRiding();
                    sp.teleportTo(sl, 0.5, 64.0, 0.5, 0.0f, 0.0f);
                    spawnTargetNpc(sl, "fiamma", "ot22_holy_right", new Vec3(0.5, 64.0, 13.5));
                    sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ArsenalRegistries.item("five_over_rail")));
                    Item chest = sp.getItemBySlot(EquipmentSlot.CHEST).getItem();
                    if (chest instanceof ArsenalArmorItem aa) {
                        aa.triggerActiveExosuitSkill(sl, sp, sp.getItemBySlot(EquipmentSlot.CHEST));
                    }
                    ScienceItemLogic.performPhaseCleaverSlash(sl, sp, ArsenalCatalog.get("phase_cleaver"));
                }
                case "fire_magic_and_999" -> {
                    sp.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ArsenalRegistries.item("saint_regalia")));
                    sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ArsenalRegistries.item("excalibur")));
                    sp.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ArsenalRegistries.item("original_grimoire")));
                    Phase999ItemLogic.onRightClick(sl, sp, new ItemStack(ArsenalRegistries.item("gate_of_babylon")),
                            InteractionHand.MAIN_HAND, ArsenalCatalog.get("gate_of_babylon"));
                    Phase999ItemLogic.onRightClick(sl, sp, new ItemStack(ArsenalRegistries.item("excalibur")),
                            InteractionHand.MAIN_HAND, ArsenalCatalog.get("excalibur"));
                    MagicItemLogic.onRightClick(sl, sp, new ItemStack(ArsenalRegistries.item("original_grimoire")),
                            InteractionHand.OFF_HAND, ArsenalCatalog.get("original_grimoire"));
                }
                case "zero_one_and_portals" -> {
                    sp.stopRiding();
                    sp.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                    sp.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
                    sp.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
                    sp.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
                    sp.getInventory().setItem(8, new ItemStack(ArsenalRegistries.item("kamen_belt")));
                    Phase999ItemLogic.triggerZeroOneHenshin(sl, sp);
                    sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ArsenalRegistries.item("portal_gun")));
                    sp.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                    sp.teleportTo(sl, 0.5, 64.0, -1.0, 0.0f, 0.0f);
                    // Spawn linked Blue & Orange animated swirling vertical portals flanking the plaza
                    var blue = cn.academy.port.arsenal.entity.ArsenalEntities.FIELD.get().create(sl);
                    var orange = cn.academy.port.arsenal.entity.ArsenalEntities.FIELD.get().create(sl);
                    if (blue != null && orange != null) {
                        blue.moveTo(base.getX() - 2.6, base.getY(), base.getZ() + 2.5, 160.0f, 0.0f);
                        blue.configure(sp.getUUID(), "portal_gun", "portal_blue", 1.25f, 2400, 0);
                        orange.moveTo(base.getX() + 3.6, base.getY(), base.getZ() + 2.5, 200.0f, 0.0f);
                        orange.configure(sp.getUUID(), "portal_gun", "portal_orange", 1.25f, 2400, 1);
                        blue.setLinkedEntity(orange.getUUID());
                        orange.setLinkedEntity(blue.getUUID());
                        sl.addFreshEntity(blue);
                        sl.addFreshEntity(orange);
                    }
                }
                case "companions_and_projectiles" -> {
                    sp.stopRiding();
                    sp.teleportTo(sl, 0.5, 64.0, -2.0, 0.0f, 0.0f);
                    // Spawn dedicated 3D Astral Spirit Wolf & Shadow Clone side by side
                    var wolf = cn.academy.port.arsenal.entity.ArsenalEntities.COMPANION.get().create(sl);
                    if (wolf != null) {
                        wolf.moveTo(base.getX() - 2.2, base.getY(), base.getZ() + 1.5, 155.0f, 0.0f);
                        wolf.configure(sp, "astral_wolf", "summon_flute", 1200, 1200.0f, 450.0f);
                        wolf.setNoAi(true);
                        sl.addFreshEntity(wolf);
                    }
                    var clone = cn.academy.port.arsenal.entity.ArsenalEntities.COMPANION.get().create(sl);
                    if (clone != null) {
                        clone.moveTo(base.getX() + 3.2, base.getY(), base.getZ() + 1.5, 205.0f, 0.0f);
                        clone.configure(sp, "shadow_clone", "shadow_scroll", 1200, 600.0f, 380.0f);
                        clone.setNoAi(true);
                        sl.addFreshEntity(clone);
                    }
                    // Spawn live shader-rendered energy projectiles (Singularity Orb + Dark Moon Wave + Getsuga Crescent)
                    var orb = cn.academy.port.arsenal.entity.ArsenalEntities.PROJECTILE.get().create(sl);
                    if (orb != null) {
                        orb.moveTo(base.getX() + 0.5, base.getY() + 1.4, base.getZ() + 1.8, 0.0f, 0.0f);
                        orb.configure(sp, "singularity_cannon", "singularity_orb", cn.academy.port.arsenal.ArsenalTier.MK_IV, 100f, 200, 0);
                        orb.setDeltaMovement(Vec3.ZERO);
                        sl.addFreshEntity(orb);
                    }
                    var wave = cn.academy.port.arsenal.entity.ArsenalEntities.PROJECTILE.get().create(sl);
                    if (wave != null) {
                        wave.moveTo(base.getX() - 0.8, base.getY() + 1.6, base.getZ() + 0.2, 0.0f, 0.0f);
                        wave.configure(sp, "dark_moon_gs", "moon_wave", cn.academy.port.arsenal.ArsenalTier.MK_III, 100f, 200, 0);
                        wave.setDeltaMovement(Vec3.ZERO);
                        sl.addFreshEntity(wave);
                    }
                    var getsuga = cn.academy.port.arsenal.entity.ArsenalEntities.PROJECTILE.get().create(sl);
                    if (getsuga != null) {
                        getsuga.moveTo(base.getX() + 1.8, base.getY() + 1.6, base.getZ() + 0.2, 0.0f, 0.0f);
                        getsuga.configure(sp, "zanpakuto", "zanpakuto_wave", cn.academy.port.arsenal.ArsenalTier.MK_II, 100f, 200, 0);
                        getsuga.setDeltaMovement(Vec3.ZERO);
                        sl.addFreshEntity(getsuga);
                    }
                }
                case "live_craft_stage" -> {
                    // Build clean exhibition + survival manufacturing yard with ALL 17 materials & ALL 10 machines!
                    sl.setDayTime(1000L);
                    for (int dx = -20; dx <= 20; dx++) {
                        for (int dz = -20; dz <= 20; dz++) {
                            boolean trim = (Math.abs(dx) % 5 == 0) || (Math.abs(dz) % 5 == 0);
                            sl.setBlock(base.offset(dx, -1, dz),
                                    (trim ? Blocks.POLISHED_DEEPSLATE : Blocks.SMOOTH_QUARTZ).defaultBlockState(), 3);
                            for (int dy = 0; dy <= 10; dy++) {
                                sl.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
                            }
                        }
                    }

                    // Row A (Z = +7): ALL 17 Crafting Materials mounted on alternating Holographic/Arcane stands!
                    String[] materials = {
                            "aim_crystal", "reinforced_alloy", "tactical_chip", "blueprint_chip",
                            "aim_singularity_em", "aim_singularity_vector", "aim_singularity_dm",
                            "aim_singularity_thermo", "aim_singularity_imag", "aim_singularity_tree",
                            "grimoire_page", "phase999_shard",
                            "arcana_crystal_fire", "arcana_crystal_water", "arcana_crystal_wind",
                            "arcana_crystal_earth", "arcana_crystal_aether"
                    };
                    for (int i = 0; i < materials.length; i++) {
                        int x = -16 + i * 2;
                        BlockPos pos = base.offset(x, 0, 7);
                        String stand = i < 10 ? "holographic_display" : "arcane_pedestal";
                        sl.setBlock(pos, ArsenalRegistries.block(stand).defaultBlockState(), 3);
                        if (sl.getBlockEntity(pos) instanceof ArsenalFacilityBlockEntity be) {
                            Item mat = ArsenalRegistries.item(materials[i]);
                            if (mat != null) be.setDisplayedStack(new ItemStack(mat));
                        }
                    }

                    // Row B (Z = -1): Tier 1-2 Stations + 999 Gacha + Tier 3-4 Multiblock Machines!
                    String[] smallMachines = {
                            "aim_assembly_matrix", "singularity_compressor",
                            "phase999_gacha",
                            "rune_scribe_desk", "alchemy_astrolabe", "arcana_crucible"
                    };
                    int[] smallXs = {-11, -7, 0, 6, 10, 14};
                    for (int i = 0; i < smallMachines.length; i++) {
                        BlockPos pos = base.offset(smallXs[i], 0, -1);
                        sl.setBlock(pos, ArsenalRegistries.block(smallMachines[i]).defaultBlockState(), 3);
                    }

                    // Row C (Z = -10 & Z = -16): 5x5 Phase Replicator, 9x9 Tree Diagram Forge, 5x5 Astral Altar, 9x9 Sephiroth Forge
                    BlockPos repPos = base.offset(-9, 0, -10);
                    sl.setBlock(repPos, ArsenalRegistries.block("phase_replicator").defaultBlockState(), 3);
                    if (sl.getBlockEntity(repPos) instanceof ArsenalFacilityBlockEntity be) {
                        be.autoBuildMultiblockForTestOrCreative(sl);
                        be.injectEnergy(20_000_000.0);
                        be.setBlueprintsUnlocked(true);
                    }
                    BlockPos treePos = base.offset(-9, 0, -16);
                    sl.setBlock(treePos, ArsenalRegistries.block("tree_diagram_forge").defaultBlockState(), 3);
                    if (sl.getBlockEntity(treePos) instanceof ArsenalFacilityBlockEntity be) {
                        be.autoBuildMultiblockForTestOrCreative(sl);
                        be.injectEnergy(50_000_000.0);
                        be.setBlueprintsUnlocked(true);
                    }
                    BlockPos altarPos = base.offset(9, 0, -10);
                    sl.setBlock(altarPos, ArsenalRegistries.block("astral_ritual_altar").defaultBlockState(), 3);
                    if (sl.getBlockEntity(altarPos) instanceof ArsenalFacilityBlockEntity be) {
                        be.autoBuildMultiblockForTestOrCreative(sl);
                    }
                    BlockPos sephPos = base.offset(9, 0, -16);
                    sl.setBlock(sephPos, ArsenalRegistries.block("sephiroth_forge").defaultBlockState(), 3);
                    if (sl.getBlockEntity(sephPos) instanceof ArsenalFacilityBlockEntity be) {
                        be.autoBuildMultiblockForTestOrCreative(sl);
                    }

                    // Switch player to SURVIVAL & stock exact real survival crafting ingredients for five_over_rail & ascalon_sword!
                    sp.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    sp.getInventory().clearContent();
                    giveRecipeIngredients(sp, "five_over_rail");
                    giveRecipeIngredients(sp, "ascalon_sword");
                    sp.getInventory().add(new ItemStack(ArsenalRegistries.item("phase999_shard"), 4));
                    sp.getInventory().add(new ItemStack(ArsenalRegistries.item("spatial_case"), 1));
                    sp.teleportTo(sl, -9.0, 64.0, -7.2, 180.0f, 12.0f);
                }
                case "live_open_replicator_gui" -> {
                    BlockPos repPos = base.offset(-9, 0, -10);
                    if (sl.getBlockEntity(repPos) instanceof ArsenalFacilityBlockEntity be) {
                        sp.openMenu(new net.minecraft.world.SimpleMenuProvider(
                                (cid, inv, p) -> new cn.academy.port.arsenal.menu.ArsenalStationMenu(cid, inv, be),
                                net.minecraft.network.chat.Component.translatable("block.academy.phase_replicator")
                        ), buf -> {
                            buf.writeBlockPos(repPos);
                            buf.writeUtf("phase_replicator", 32);
                        });
                    }
                }
                case "live_start_survival_crafts" -> {
                    sp.closeContainer();
                    // 1. REAL Survival crafting of five_over_rail on Phase Replicator (consumes real survival ingredients!)
                    BlockPos repPos = base.offset(-9, 0, -10);
                    boolean repOk = false;
                    if (sl.getBlockEntity(repPos) instanceof ArsenalFacilityBlockEntity be) {
                        repOk = be.startCrafting(sl, sp, "five_over_rail", true);
                    }
                    // 2. REAL Survival crafting of ascalon_sword on Astral Ritual Altar (consumes real survival ingredients!)
                    BlockPos altarPos = base.offset(9, 0, -10);
                    boolean altarOk = false;
                    if (sl.getBlockEntity(altarPos) instanceof ArsenalFacilityBlockEntity be) {
                        altarOk = be.startCrafting(sl, sp, "ascalon_sword", true);
                    }
                    // 3. REAL 999 Gacha roll consuming phase999_shard!
                    BlockPos gachaPos = base.offset(0, 0, -1);
                    boolean gachaOk = false;
                    if (sl.getBlockEntity(gachaPos) instanceof ArsenalFacilityBlockEntity be) {
                        gachaOk = be.startGachaRoll(sl, sp, true);
                    }
                    // 4. Also fire Tree Diagram & Sephiroth Apex Forges for visual showcase
                    if (sl.getBlockEntity(base.offset(-9, 0, -16)) instanceof ArsenalFacilityBlockEntity be) {
                        be.startCrafting(sl, null, "phase_cleaver", false);
                    }
                    if (sl.getBlockEntity(base.offset(9, 0, -16)) instanceof ArsenalFacilityBlockEntity be) {
                        be.startCrafting(sl, null, "original_grimoire", false);
                    }
                    if (!repOk || !altarOk || !gachaOk) {
                        throw new IllegalStateException("LIVE_CRAFT_FAILED rep=" + repOk + " altar=" + altarOk + " gacha=" + gachaOk);
                    }
                    System.out.println("ARSENAL_LIVE_QA_ASSERT survival_craft_started rep=true altar=true gacha=true");
                }
                case "live_verify_drops_and_open_spatial" -> {
                    // Verify real crafted items dropped on ground near machines!
                    var repDrops = sl.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                            new net.minecraft.world.phys.AABB(base.offset(-9, 0, -10)).inflate(4.0),
                            ie -> ie.getItem().is(ArsenalRegistries.item("five_over_rail")));
                    var altarDrops = sl.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                            new net.minecraft.world.phys.AABB(base.offset(9, 0, -10)).inflate(4.0),
                            ie -> ie.getItem().is(ArsenalRegistries.item("ascalon_sword")));
                    boolean hasRail = !repDrops.isEmpty() || sp.getInventory().contains(new ItemStack(ArsenalRegistries.item("five_over_rail")));
                    boolean hasAscalon = !altarDrops.isEmpty() || sp.getInventory().contains(new ItemStack(ArsenalRegistries.item("ascalon_sword")));
                    System.out.println("ARSENAL_LIVE_QA_ASSERT drops five_over_rail=" + hasRail + " ascalon_sword=" + hasAscalon);
                    if (!hasRail || !hasAscalon) {
                        throw new IllegalStateException("Crafted items missing! hasRail=" + hasRail + " hasAscalon=" + hasAscalon);
                    }
                    // Open 216-slot Quantum Spatial Case GUI to verify & record!
                    var data = cn.academy.port.arsenal.PlayerArsenalData.get(sp);
                    data.spatialCase.set(0, new ItemStack(ArsenalRegistries.item("five_over_rail")));
                    data.spatialCase.set(1, new ItemStack(ArsenalRegistries.item("ascalon_sword")));
                    data.spatialCase.set(2, new ItemStack(ArsenalRegistries.item("kamen_belt")));
                    data.spatialCase.set(3, new ItemStack(ArsenalRegistries.item("portal_gun")));
                    data.spatialCase.set(4, new ItemStack(ArsenalRegistries.item("plastic_chair")));
                    sp.openMenu(new net.minecraft.world.SimpleMenuProvider(
                            (cid, inv, p) -> new cn.academy.port.arsenal.menu.SpatialStorageMenu(cid, inv, true, 0),
                            net.minecraft.network.chat.Component.literal("量子空间箱 (1/4)")
                    ), buf -> {
                        buf.writeBoolean(true);
                        buf.writeVarInt(0);
                    });
                }
                case "live_combat_and_usage" -> {
                    sp.closeContainer();
                    sp.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                    sp.teleportTo(sl, 0.5, 64.0, 2.0, 0.0f, 0.0f);

                    // 1. Activate Zero-One Driver morph -> trigger WORN HOTKEY (exosuit_skill) against live Husk target!
                    sp.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                    sp.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
                    sp.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
                    sp.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
                    sp.getInventory().setItem(8, new ItemStack(ArsenalRegistries.item("kamen_belt")));
                    Phase999ItemLogic.triggerZeroOneHenshin(sl, sp);
                    sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ArsenalRegistries.item("portal_gun")));

                    var dummy = EntityType.HUSK.create(sl);
                    if (dummy != null) {
                        dummy.moveTo(0.5, 64.0, 5.2, 180.0f, 0.0f);
                        dummy.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(400.0);
                        dummy.setHealth(400.0f);
                        dummy.setNoAi(true);
                        sl.addFreshEntity(dummy);
                        sp.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, dummy.getEyePosition());
                        float hpBefore = dummy.getHealth();
                        cn.academy.port.arsenal.ArsenalPayloads.SERVER_ACTION_HANDLER.handle(sp,
                                new cn.academy.port.arsenal.ArsenalPayloads.StationAction(BlockPos.ZERO, "exosuit_skill", "", 0));
                        System.out.println("ARSENAL_LIVE_QA_ASSERT zero_one_hotkey_kick hp=" + hpBefore + "->" + dummy.getHealth());
                    }

                    // 2. Spawn linked Blue & Orange animated portals + live Husk walking through!
                    var blue = cn.academy.port.arsenal.entity.ArsenalEntities.FIELD.get().create(sl);
                    var orange = cn.academy.port.arsenal.entity.ArsenalEntities.FIELD.get().create(sl);
                    if (blue != null && orange != null) {
                        blue.moveTo(-2.8, 64.0, 3.2, 160.0f, 0.0f);
                        blue.configure(sp.getUUID(), "portal_gun", "portal_blue", 1.25f, 2400, 0);
                        orange.moveTo(3.8, 64.0, 3.2, 200.0f, 0.0f);
                        orange.configure(sp.getUUID(), "portal_gun", "portal_orange", 1.25f, 2400, 1);
                        blue.setLinkedEntity(orange.getUUID());
                        orange.setLinkedEntity(blue.getUUID());
                        sl.addFreshEntity(blue);
                        sl.addFreshEntity(orange);
                    }

                    // 3. Summon dedicated 3D Astral Wolf & Shadow Clone + fire shader projectiles!
                    var wolf = cn.academy.port.arsenal.entity.ArsenalEntities.COMPANION.get().create(sl);
                    if (wolf != null) {
                        wolf.moveTo(-4.8, 64.0, 5.0, 150.0f, 0.0f);
                        wolf.configure(sp, "astral_wolf", "summon_flute", 1200, 1200.0f, 450.0f);
                        wolf.setNoAi(true);
                        sl.addFreshEntity(wolf);
                    }
                    var clone = cn.academy.port.arsenal.entity.ArsenalEntities.COMPANION.get().create(sl);
                    if (clone != null) {
                        clone.moveTo(5.8, 64.0, 5.0, 210.0f, 0.0f);
                        clone.configure(sp, "shadow_clone", "shadow_scroll", 1200, 600.0f, 380.0f);
                        clone.setNoAi(true);
                        sl.addFreshEntity(clone);
                    }
                    // Fire Singularity Orb & Getsuga & Dark Moon waves forward
                    var orb = cn.academy.port.arsenal.entity.ArsenalEntities.PROJECTILE.get().create(sl);
                    if (orb != null) {
                        orb.moveTo(-1.2, 65.4, 4.8, 0.0f, 0.0f);
                        orb.configure(sp, "singularity_cannon", "singularity_orb", cn.academy.port.arsenal.ArsenalTier.MK_IV, 100f, 200, 0);
                        orb.setDeltaMovement(Vec3.ZERO);
                        sl.addFreshEntity(orb);
                    }
                    var getsuga = cn.academy.port.arsenal.entity.ArsenalEntities.PROJECTILE.get().create(sl);
                    if (getsuga != null) {
                        getsuga.moveTo(2.2, 65.5, 4.8, 0.0f, 0.0f);
                        getsuga.configure(sp, "zanpakuto", "zanpakuto_wave", cn.academy.port.arsenal.ArsenalTier.MK_II, 100f, 200, 0);
                        getsuga.setDeltaMovement(Vec3.ZERO);
                        sl.addFreshEntity(getsuga);
                    }
                }
                case "museum_147_stage" -> {
                    // Grand 147-Entry Live Exhibition Hall: ALL 12 Megastructure Facilities + ALL 135 Independent 3D Items/Materials!
                    sl.setDayTime(1000L);
                    for (int dx = -30; dx <= 30; dx++) {
                        for (int dz = -30; dz <= 28; dz++) {
                            boolean trim = (Math.abs(dx) % 6 == 0) || (Math.abs(dz) % 6 == 0);
                            sl.setBlock(base.offset(dx, -1, dz),
                                    (trim ? Blocks.POLISHED_DEEPSLATE : Blocks.SMOOTH_QUARTZ).defaultBlockState(), 3);
                            for (int dy = 0; dy <= 12; dy++) {
                                sl.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
                            }
                        }
                    }

                    // ZONE 1: ALL 10 Manufacturing/Gacha Machines with generous spacing for 2.2m / 2.8m / 5.0m / 7.0m Megastructures!
                    String[] midMachines = {
                            "aim_assembly_matrix", "singularity_compressor", "phase999_gacha",
                            "rune_scribe_desk", "alchemy_astrolabe", "arcana_crucible"
                    };
                    int[] midXs = {-15, -9, 0, 7, 13, 19};
                    for (int i = 0; i < midMachines.length; i++) {
                        sl.setBlock(base.offset(midXs[i], 0, -5), ArsenalRegistries.block(midMachines[i]).defaultBlockState(), 3);
                    }
                    if (sl.getBlockEntity(base.offset(0, 0, -5)) instanceof ArsenalFacilityBlockEntity gbe) {
                        gbe.startGachaRoll(sl, sp, true);
                    }

                    // MK-III 5x4.5x5m Phase Replicator & Astral Ritual Altar
                    BlockPos repPos = base.offset(-9, 0, -14);
                    sl.setBlock(repPos, ArsenalRegistries.block("phase_replicator").defaultBlockState(), 3);
                    if (sl.getBlockEntity(repPos) instanceof ArsenalFacilityBlockEntity be) {
                        be.autoBuildMultiblockForTestOrCreative(sl);
                        be.injectEnergy(18_500_000.0);
                        be.setBlueprintsUnlocked(true);
                        be.startCrafting(sl, null, "five_over_rail", false);
                    }
                    BlockPos altarPos = base.offset(9, 0, -14);
                    sl.setBlock(altarPos, ArsenalRegistries.block("astral_ritual_altar").defaultBlockState(), 3);
                    if (sl.getBlockEntity(altarPos) instanceof ArsenalFacilityBlockEntity be) {
                        be.autoBuildMultiblockForTestOrCreative(sl);
                        be.startCrafting(sl, null, "ascalon_sword", false);
                    }

                    // MK-IV 7x6.5x7m Tree Diagram Forge & Sephiroth Forge
                    BlockPos treePos = base.offset(-10, 0, -24);
                    sl.setBlock(treePos, ArsenalRegistries.block("tree_diagram_forge").defaultBlockState(), 3);
                    if (sl.getBlockEntity(treePos) instanceof ArsenalFacilityBlockEntity be) {
                        be.autoBuildMultiblockForTestOrCreative(sl);
                        be.injectEnergy(45_000_000.0);
                        be.setBlueprintsUnlocked(true);
                        be.startCrafting(sl, null, "phase_cleaver", false);
                    }
                    BlockPos sephPos = base.offset(10, 0, -24);
                    sl.setBlock(sephPos, ArsenalRegistries.block("sephiroth_forge").defaultBlockState(), 3);
                    if (sl.getBlockEntity(sephPos) instanceof ArsenalFacilityBlockEntity be) {
                        be.autoBuildMultiblockForTestOrCreative(sl);
                        be.startCrafting(sl, null, "original_grimoire", false);
                    }

                    // ZONE 2: ALL 135 Non-Facility Entries (Science 49, Magic 24, Phase-999 62) on Individual Display Stands!
                    var sciList = ArsenalCatalog.byTrack(cn.academy.port.arsenal.ArsenalTrack.SCIENCE).stream()
                            .filter(s -> s.kind() != cn.academy.port.arsenal.ArsenalSpec.Kind.FACILITY).toList();
                    var magList = ArsenalCatalog.byTrack(cn.academy.port.arsenal.ArsenalTrack.MAGIC).stream()
                            .filter(s -> s.kind() != cn.academy.port.arsenal.ArsenalSpec.Kind.FACILITY).toList();
                    var p99List = ArsenalCatalog.byTrack(cn.academy.port.arsenal.ArsenalTrack.PHASE999).stream()
                            .filter(s -> s.kind() != cn.academy.port.arsenal.ArsenalSpec.Kind.FACILITY).toList();

                    placeGalleryGrid(sl, base, sciList, "holographic_display", -24, 4, 25);
                    placeGalleryGrid(sl, base, magList, "arcane_pedestal", -24, 12, 24);
                    placeGalleryGrid(sl, base, p99List, "arcane_pedestal", -24, 18, 25);

                    System.out.println("ARSENAL_MUSEUM_147_STAGED facilities=12 sci=" + sciList.size()
                            + " mag=" + magList.size() + " p999=" + p99List.size()
                            + " total=" + (12 + sciList.size() + magList.size() + p99List.size()));

                    // Stock survival ingredients so the new 2x2 WYSIWYG material cards show live green/red counts!
                    sp.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    sp.getInventory().clearContent();
                    giveRecipeIngredients(sp, "terrain_leveler");
                    giveRecipeIngredients(sp, "ascalon_sword");
                    sp.getInventory().add(new ItemStack(ArsenalRegistries.item("spatial_case"), 1));
                    sp.teleportTo(sl, 0.5, 64.0, 0.5, 180.0f, 0.0f);
                }
                case "museum_open_replicator_gui" -> {
                    BlockPos repPos = base.offset(-9, 0, -14);
                    sp.teleportTo(sl, -9.0, 64.0, -10.5, 180.0f, 10.0f);
                    if (sl.getBlockEntity(repPos) instanceof ArsenalFacilityBlockEntity be) {
                        sp.openMenu(new net.minecraft.world.SimpleMenuProvider(
                                (cid, inv, p) -> new cn.academy.port.arsenal.menu.ArsenalStationMenu(cid, inv, be),
                                net.minecraft.network.chat.Component.translatable("block.academy.phase_replicator")
                        ), buf -> {
                            buf.writeBlockPos(repPos);
                            buf.writeUtf("phase_replicator", 32);
                        });
                    }
                }
                case "museum_open_altar_gui" -> {
                    sp.closeContainer();
                    BlockPos altarPos = base.offset(9, 0, -14);
                    sp.teleportTo(sl, 9.0, 64.0, -10.5, 180.0f, 10.0f);
                    if (sl.getBlockEntity(altarPos) instanceof ArsenalFacilityBlockEntity be) {
                        sp.openMenu(new net.minecraft.world.SimpleMenuProvider(
                                (cid, inv, p) -> new cn.academy.port.arsenal.menu.ArsenalStationMenu(cid, inv, be),
                                net.minecraft.network.chat.Component.translatable("block.academy.astral_ritual_altar")
                        ), buf -> {
                            buf.writeBlockPos(altarPos);
                            buf.writeUtf("astral_ritual_altar", 32);
                        });
                    }
                }
                case "museum_open_spatial_gui" -> {
                    sp.closeContainer();
                    var data = cn.academy.port.arsenal.PlayerArsenalData.get(sp);
                    data.spatialCase.set(0, new ItemStack(ArsenalRegistries.item("five_over_rail")));
                    data.spatialCase.set(1, new ItemStack(ArsenalRegistries.item("ascalon_sword")));
                    data.spatialCase.set(2, new ItemStack(ArsenalRegistries.item("kamen_belt")));
                    data.spatialCase.set(3, new ItemStack(ArsenalRegistries.item("portal_gun")));
                    data.spatialCase.set(4, new ItemStack(ArsenalRegistries.item("plastic_chair")));
                    data.spatialCase.set(5, new ItemStack(ArsenalRegistries.item("tree_diagram_forge")));
                    data.spatialCase.set(6, new ItemStack(ArsenalRegistries.item("sephiroth_forge")));
                    sp.openMenu(new net.minecraft.world.SimpleMenuProvider(
                            (cid, inv, p) -> new cn.academy.port.arsenal.menu.SpatialStorageMenu(cid, inv, true, 0),
                            net.minecraft.network.chat.Component.literal("量子空间箱 (1/4)")
                    ), buf -> {
                        buf.writeBoolean(true);
                        buf.writeVarInt(0);
                    });
                }
                case "museum_close_gui" -> sp.closeContainer();
                case "golden_slice_stage" -> {
                    // Phase-1 Golden Slice close-up studio: clean bright daylight quartz/deepslate floor + 3 megastructures + 5 hero pedestals!
                    sl.setDayTime(2500L);
                    sp.closeContainer();
                    sp.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                    for (int dx = -24; dx <= 24; dx++) {
                        for (int dz = -32; dz <= 16; dz++) {
                            boolean accent = (Math.abs(dx) % 6 == 0) || (Math.abs(dz) % 6 == 0);
                            sl.setBlock(base.offset(dx, -1, dz),
                                    (accent ? Blocks.POLISHED_DEEPSLATE : Blocks.SMOOTH_QUARTZ).defaultBlockState(), 3);
                            for (int dy = 0; dy <= 14; dy++) {
                                sl.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
                            }
                        }
                    }
                    // 1. Phase Replicator (-10, 0, -10) actively printing five_over_rail!
                    BlockPos repPos = base.offset(-10, 0, -10);
                    sl.setBlock(repPos, ArsenalRegistries.block("phase_replicator").defaultBlockState(), 3);
                    if (sl.getBlockEntity(repPos) instanceof ArsenalFacilityBlockEntity be) {
                        be.autoBuildMultiblockForTestOrCreative(sl);
                        be.injectEnergy(40_000_000.0);
                        be.setBlueprintsUnlocked(true);
                        be.startCrafting(sl, sp, "five_over_rail", false);
                    }
                    // 2. Astral Ritual Altar (+10, 0, -10) actively chanting ascalon_sword with orbiting ingredients!
                    BlockPos altPos = base.offset(10, 0, -10);
                    sl.setBlock(altPos, ArsenalRegistries.block("astral_ritual_altar").defaultBlockState(), 3);
                    if (sl.getBlockEntity(altPos) instanceof ArsenalFacilityBlockEntity be) {
                        be.autoBuildMultiblockForTestOrCreative(sl);
                        be.startCrafting(sl, sp, "ascalon_sword", false);
                    }
                    // 3. Tree Diagram Forge (0, 0, -24) 7m Orbital Satellite Megastructure!
                    BlockPos tdPos = base.offset(0, 0, -24);
                    sl.setBlock(tdPos, ArsenalRegistries.block("tree_diagram_forge").defaultBlockState(), 3);
                    if (sl.getBlockEntity(tdPos) instanceof ArsenalFacilityBlockEntity be) {
                        be.autoBuildMultiblockForTestOrCreative(sl);
                        be.injectEnergy(80_000_000.0);
                        be.setBlueprintsUnlocked(true);
                    }
                    // 4. Close-up Hero Showcase Pedestals at Z = +4 (spaced 3 blocks apart for crisp closeups!)
                    String[][] heroes = {
                            {"-6", "aaa_exosuit", "holographic_display"},
                            {"-3", "portal_gun", "holographic_display"},
                            {"0", "shichiten_blade", "arcane_pedestal"},
                            {"3", "plastic_chair", "holographic_display"},
                            {"6", "kamen_belt", "holographic_display"},
                    };
                    for (String[] h : heroes) {
                        BlockPos hp = base.offset(Integer.parseInt(h[0]), 0, 4);
                        sl.setBlock(hp, ArsenalRegistries.block(h[2]).defaultBlockState(), 3);
                        if (sl.getBlockEntity(hp) instanceof ArsenalFacilityBlockEntity be) {
                            Item it = ArsenalRegistries.item(h[1]);
                            if (it != null) be.setDisplayedStack(new ItemStack(it));
                        }
                    }
                    // Stock survival-visible ingredients in inventory so UI shows live green owned/required counts!
                    sp.getInventory().clearContent();
                    giveRecipeIngredients(sp, "five_over_rail");
                    giveRecipeIngredients(sp, "ascalon_sword");
                    giveRecipeIngredients(sp, "aaa_exosuit");
                    giveRecipeIngredients(sp, "shichiten_blade");
                    sp.teleportTo(sl, 0.5, 65.0, 10.0, 180.0f, 12.0f);
                }
                case "gs_set_dusk" -> sl.setDayTime(13200L);
                case "gs_set_day" -> sl.setDayTime(2500L);
                case "gs_open_sci_ui" -> {
                    sp.closeContainer();
                    BlockPos repPos = base.offset(-10, 0, -10);
                    sp.teleportTo(sl, -10.0, 64.0, -6.5, 180.0f, 10.0f);
                    if (sl.getBlockEntity(repPos) instanceof ArsenalFacilityBlockEntity be) {
                        sp.openMenu(new net.minecraft.world.SimpleMenuProvider(
                                (cid, inv, p) -> new cn.academy.port.arsenal.menu.ArsenalStationMenu(cid, inv, be),
                                net.minecraft.network.chat.Component.translatable("block.academy.phase_replicator")
                        ), buf -> {
                            buf.writeBlockPos(repPos);
                            buf.writeUtf("phase_replicator", 32);
                        });
                    }
                }
                case "gs_open_mag_ui" -> {
                    sp.closeContainer();
                    BlockPos altPos = base.offset(10, 0, -10);
                    sp.teleportTo(sl, 10.0, 64.0, -6.5, 180.0f, 10.0f);
                    if (sl.getBlockEntity(altPos) instanceof ArsenalFacilityBlockEntity be) {
                        sp.openMenu(new net.minecraft.world.SimpleMenuProvider(
                                (cid, inv, p) -> new cn.academy.port.arsenal.menu.ArsenalStationMenu(cid, inv, be),
                                net.minecraft.network.chat.Component.translatable("block.academy.astral_ritual_altar")
                        ), buf -> {
                            buf.writeBlockPos(altPos);
                            buf.writeUtf("astral_ritual_altar", 32);
                        });
                    }
                }
                case "gs_wear_zero_one" -> {
                    sp.closeContainer();
                    sp.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                    sp.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
                    sp.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
                    sp.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
                    sp.getInventory().setItem(8, new ItemStack(ArsenalRegistries.item("kamen_belt")));
                    Phase999ItemLogic.triggerZeroOneHenshin(sl, sp);
                    sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ArsenalRegistries.item("portal_gun")));
                    sp.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                    sp.teleportTo(sl, 0.5, 64.0, 8.5, 0.0f, 0.0f);
                }
                case "gs_wear_aaa" -> {
                    sp.closeContainer();
                    sp.setItemSlot(EquipmentSlot.LEGS, ItemStack.EMPTY);
                    sp.setItemSlot(EquipmentSlot.CHEST, new ItemStack(ArsenalRegistries.item("aaa_exosuit")));
                    sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ArsenalRegistries.item("shichiten_blade")));
                    sp.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                    sp.teleportTo(sl, 0.5, 64.0, 8.5, 0.0f, 0.0f);
                }
                case "phase2_stage" -> {
                    sl.setDayTime(2500L);
                    sp.closeContainer();
                    for (int dx = -24; dx <= 24; dx++) {
                        for (int dz = -24; dz <= 20; dz++) {
                            boolean accent = (Math.abs(dx) % 6 == 0) || (Math.abs(dz) % 6 == 0);
                            sl.setBlock(base.offset(dx, -1, dz),
                                    (accent ? Blocks.POLISHED_DEEPSLATE : Blocks.SMOOTH_QUARTZ).defaultBlockState(), 3);
                            for (int dy = 0; dy <= 16; dy++) {
                                sl.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
                            }
                        }
                    }

                    // Mid/small facilities row at Z = +4
                    String[][] midFacs = {
                            {"-12", "4", "aim_assembly_matrix"},
                            {"-6",  "4", "rune_scribe_desk"},
                            {"0",   "4", "singularity_compressor"},
                            {"6",   "4", "alchemy_astrolabe"},
                            {"12",  "4", "arcana_crucible"},
                            {"0",  "12", "phase999_gacha"},
                    };
                    for (String[] f : midFacs) {
                        BlockPos fp = base.offset(Integer.parseInt(f[0]), 0, Integer.parseInt(f[1]));
                        sl.setBlock(fp, ArsenalRegistries.block(f[2]).defaultBlockState(), 3);
                        if (sl.getBlockEntity(fp) instanceof ArsenalFacilityBlockEntity be) {
                            be.injectEnergy(25_000_000.0);
                            be.setBlueprintsUnlocked(true);
                        }
                    }

                    // Partner Replicator (-10, 0, -2) + Apex Tree Diagram Forge (-10, 0, -14)
                    BlockPos repPos = base.offset(-10, 0, -2);
                    sl.setBlock(repPos, ArsenalRegistries.block("phase_replicator").defaultBlockState(), 3);
                    if (sl.getBlockEntity(repPos) instanceof ArsenalFacilityBlockEntity be) {
                        be.autoBuildMultiblockForTestOrCreative(sl);
                        be.injectEnergy(60_000_000.0);
                        be.setBlueprintsUnlocked(true);
                    }
                    BlockPos tdPos = base.offset(-10, 0, -14);
                    sl.setBlock(tdPos, ArsenalRegistries.block("tree_diagram_forge").defaultBlockState(), 3);
                    if (sl.getBlockEntity(tdPos) instanceof ArsenalFacilityBlockEntity be) {
                        be.autoBuildMultiblockForTestOrCreative(sl);
                        be.injectEnergy(100_000_000.0);
                        be.setBlueprintsUnlocked(true);
                    }

                    // Partner Astral Altar (+10, 0, -2) + Apex Sephiroth Forge (+10, 0, -14)
                    BlockPos altPos = base.offset(10, 0, -2);
                    sl.setBlock(altPos, ArsenalRegistries.block("astral_ritual_altar").defaultBlockState(), 3);
                    if (sl.getBlockEntity(altPos) instanceof ArsenalFacilityBlockEntity be) {
                        be.autoBuildMultiblockForTestOrCreative(sl);
                    }
                    BlockPos sepPos = base.offset(10, 0, -14);
                    sl.setBlock(sepPos, ArsenalRegistries.block("sephiroth_forge").defaultBlockState(), 3);
                    if (sl.getBlockEntity(sepPos) instanceof ArsenalFacilityBlockEntity be) {
                        be.autoBuildMultiblockForTestOrCreative(sl);
                    }

                    // Trigger live crafting animations on singularity_compressor, arcana_crucible, sephiroth_forge
                    for (var entry : new String[][]{
                            {"0", "4", "singularity_compressor"},
                            {"12", "4", "arcana_crucible"},
                            {"10", "-14", "sephiroth_forge"}
                    }) {
                        BlockPos fp = base.offset(Integer.parseInt(entry[0]), 0, Integer.parseInt(entry[1]));
                        if (sl.getBlockEntity(fp) instanceof ArsenalFacilityBlockEntity be) {
                            var recs = cn.academy.port.arsenal.crafting.ArsenalRecipeRegistry.forStationIncludingCompatible(be.kind());
                            if (!recs.isEmpty()) {
                                be.startCrafting(sl, sp, recs.get(0).outputId(), false);
                            }
                        }
                    }

                    // Survival inventory stocked with real recipe ingredients + singularities + arcana + gacha tokens
                    sp.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    sp.getInventory().clearContent();
                    var repRecs = cn.academy.port.arsenal.crafting.ArsenalRecipeRegistry.forStationIncludingCompatible(
                            cn.academy.port.arsenal.block.FacilityKind.PHASE_REPLICATOR);
                    if (!repRecs.isEmpty()) giveRecipeIngredients(sp, repRecs.get(0).outputId());
                    giveRecipeIngredients(sp, "five_over_rail");
                    giveRecipeIngredients(sp, "ascalon_sword");
                    var tdRecs = cn.academy.port.arsenal.crafting.ArsenalRecipeRegistry.forStationIncludingCompatible(
                            cn.academy.port.arsenal.block.FacilityKind.TREE_DIAGRAM_FORGE);
                    if (!tdRecs.isEmpty()) giveRecipeIngredients(sp, tdRecs.get(0).outputId());
                    var sfRecs = cn.academy.port.arsenal.crafting.ArsenalRecipeRegistry.forStationIncludingCompatible(
                            cn.academy.port.arsenal.block.FacilityKind.SEPHIROTH_FORGE);
                    if (!sfRecs.isEmpty()) giveRecipeIngredients(sp, sfRecs.get(0).outputId());
                    sp.getInventory().add(new ItemStack(net.minecraft.world.item.Items.IRON_INGOT, 20));
                    sp.getInventory().add(new ItemStack(ArsenalRegistries.item("phase999_shard"), 4));
                    sp.teleportTo(sl, 0.5, 66.0, 18.0, 180.0f, 12.0f);
                }
                case "p2_open_replicator_5ing" -> {
                    sp.closeContainer();
                    BlockPos repPos = base.offset(-10, 0, -2);
                    sp.teleportTo(sl, -10.0, 64.0, 1.5, 180.0f, 10.0f);
                    if (sl.getBlockEntity(repPos) instanceof ArsenalFacilityBlockEntity be) {
                        sp.openMenu(new net.minecraft.world.SimpleMenuProvider(
                                (cid, inv, p) -> new cn.academy.port.arsenal.menu.ArsenalStationMenu(cid, inv, be),
                                net.minecraft.network.chat.Component.translatable("block.academy.phase_replicator")
                        ), buf -> {
                            buf.writeBlockPos(repPos);
                            buf.writeUtf("phase_replicator", 32);
                        });
                    }
                }
                case "p2_open_apex_sci" -> {
                    sp.closeContainer();
                    BlockPos tdPos = base.offset(-10, 0, -14);
                    sp.teleportTo(sl, -10.0, 64.0, -10.5, 180.0f, 10.0f);
                    if (sl.getBlockEntity(tdPos) instanceof ArsenalFacilityBlockEntity be) {
                        sp.openMenu(new net.minecraft.world.SimpleMenuProvider(
                                (cid, inv, p) -> new cn.academy.port.arsenal.menu.ArsenalStationMenu(cid, inv, be),
                                net.minecraft.network.chat.Component.translatable("block.academy.tree_diagram_forge")
                        ), buf -> {
                            buf.writeBlockPos(tdPos);
                            buf.writeUtf("tree_diagram_forge", 32);
                        });
                    }
                }
                case "p2_open_apex_mag" -> {
                    sp.closeContainer();
                    BlockPos sepPos = base.offset(10, 0, -14);
                    sp.teleportTo(sl, 10.0, 64.0, -10.5, 180.0f, 10.0f);
                    if (sl.getBlockEntity(sepPos) instanceof ArsenalFacilityBlockEntity be) {
                        sp.openMenu(new net.minecraft.world.SimpleMenuProvider(
                                (cid, inv, p) -> new cn.academy.port.arsenal.menu.ArsenalStationMenu(cid, inv, be),
                                net.minecraft.network.chat.Component.translatable("block.academy.sephiroth_forge")
                        ), buf -> {
                            buf.writeBlockPos(sepPos);
                            buf.writeUtf("sephiroth_forge", 32);
                        });
                    }
                }
                case "p2_gacha_roll" -> {
                    BlockPos gPos = base.offset(0, 0, 12);
                    sp.teleportTo(sl, 0.5, 64.0, 15.5, 180.0f, 10.0f);
                    if (sl.getBlockEntity(gPos) instanceof ArsenalFacilityBlockEntity be) {
                        be.startGachaRoll(sl, sp, true, 10);
                    }
                }
                case "p2_open_gacha" -> {
                    sp.closeContainer();
                    BlockPos gPos = base.offset(0, 0, 12);
                    sp.teleportTo(sl, 0.5, 64.0, 15.5, 180.0f, 10.0f);
                    if (sl.getBlockEntity(gPos) instanceof ArsenalFacilityBlockEntity be) {
                        sp.openMenu(new net.minecraft.world.SimpleMenuProvider(
                                (cid, inv, p) -> new cn.academy.port.arsenal.menu.ArsenalStationMenu(cid, inv, be),
                                net.minecraft.network.chat.Component.translatable("block.academy.phase999_gacha")
                        ), buf -> {
                            buf.writeBlockPos(gPos);
                            buf.writeUtf("phase999_gacha", 32);
                        });
                    }
                }
                case "p2_open_spatial" -> {
                    sp.closeContainer();
                    var data = cn.academy.port.arsenal.PlayerArsenalData.get(sp);
                    data.spatialCase.set(0, new ItemStack(ArsenalRegistries.item("five_over_rail")));
                    data.spatialCase.set(1, new ItemStack(ArsenalRegistries.item("aaa_exosuit")));
                    data.spatialCase.set(2, new ItemStack(ArsenalRegistries.item("portal_gun")));
                    data.spatialCase.set(3, new ItemStack(ArsenalRegistries.item("tree_diagram_forge")));
                    data.spatialCase.set(4, new ItemStack(ArsenalRegistries.item("sephiroth_forge")));
                    sp.openMenu(new net.minecraft.world.SimpleMenuProvider(
                            (cid, inv, p) -> new cn.academy.port.arsenal.menu.SpatialStorageMenu(cid, inv, true, 0),
                            net.minecraft.network.chat.Component.literal("量子空间箱 (1/4)")
                    ), buf -> {
                        buf.writeBoolean(true);
                        buf.writeVarInt(0);
                    });
                }
                case "p2_open_pocket" -> {
                    sp.closeContainer();
                    var data = cn.academy.port.arsenal.PlayerArsenalData.get(sp);
                    data.dimensionPocket.set(0, new ItemStack(ArsenalRegistries.item("kamen_belt")));
                    data.dimensionPocket.set(1, new ItemStack(ArsenalRegistries.item("plastic_chair")));
                    data.dimensionPocket.set(2, new ItemStack(ArsenalRegistries.item("shichiten_blade")));
                    data.dimensionPocket.set(3, new ItemStack(ArsenalRegistries.item("phase999_gacha")));
                    sp.openMenu(new net.minecraft.world.SimpleMenuProvider(
                            (cid, inv, p) -> new cn.academy.port.arsenal.menu.SpatialStorageMenu(cid, inv, false, 0),
                            net.minecraft.network.chat.Component.literal("四次元口袋")
                    ), buf -> {
                        buf.writeBoolean(false);
                        buf.writeVarInt(0);
                    });
                }
                case "p3_stage_science" -> stageP3(sl, sp, base, cn.academy.port.arsenal.ArsenalTrack.SCIENCE, "holographic_display");
                case "p3_stage_magic" -> stageP3(sl, sp, base, cn.academy.port.arsenal.ArsenalTrack.MAGIC, "arcane_pedestal");
                case "p3_stage_phase999" -> stageP3(sl, sp, base, cn.academy.port.arsenal.ArsenalTrack.PHASE999, "holographic_display");
                case "v2_stage_r1" -> stageV2R1(sl, sp, base);
                case "v2_stage_r2" -> stageV2R2(sl, sp, base);
                case "v2_stage_r3" -> stageV2R3(sl, sp, base);
                default -> {}
            }
        }).join();
    }

    private static void stageP3(ServerLevel sl, ServerPlayer sp, BlockPos base,
                                cn.academy.port.arsenal.ArsenalTrack track, String standId) {
        sl.setDayTime(6000L);
        sp.closeContainer();
        sp.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        for (int dx = -15; dx <= 15; dx++) {
            for (int dz = -4; dz <= 46; dz++) {
                boolean trim = (Math.abs(dx) % 3 == 0) || (Math.abs(dz) % 4 == 0);
                sl.setBlock(base.offset(dx, -1, dz),
                        (trim ? Blocks.POLISHED_DEEPSLATE : Blocks.SMOOTH_QUARTZ).defaultBlockState(), 3);
                for (int dy = 0; dy <= 8; dy++) {
                    sl.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        var oldStands = sl.getEntitiesOfClass(LivingEntity.class,
                new net.minecraft.world.phys.AABB(-22, 60, -12, 22, 78, 56),
                e -> !(e instanceof ServerPlayer));
        for (var os : oldStands) {
            os.discard();
        }
        var list = ArsenalCatalog.byTrack(track).stream()
                .filter(s -> s.kind() != cn.academy.port.arsenal.ArsenalSpec.Kind.FACILITY)
                .toList();
        for (int i = 0; i < list.size(); i++) {
            var spec = list.get(i);
            int x = -9 + 3 * (i % 7);
            int z = 4 * (i / 7);
            BlockPos pos = base.offset(x, 0, z);
            sl.setBlock(pos, ArsenalRegistries.block(standId).defaultBlockState(), 3);
            if (sl.getBlockEntity(pos) instanceof ArsenalFacilityBlockEntity be) {
                Item it = ArsenalRegistries.item(spec.id());
                if (it != null) {
                    be.setDisplayedStack(new ItemStack(it));
                }
                be.cycleDisplayMode();
            }
            System.out.println("P3_SLOT " + i + " " + spec.id() + " " + x + " " + z);
        }
        int armorRowZ = 4 * (((list.size() - 1) / 7) + 1) + 2;
        int armorIdx = 0;
        for (var spec : list) {
            if (spec.kind() != cn.academy.port.arsenal.ArsenalSpec.Kind.ARMOR) continue;
            int x = -9 + 3 * armorIdx;
            var stand = new net.minecraft.world.entity.decoration.ArmorStand(sl, x + 0.5, 64.0, armorRowZ + 0.5);
            stand.setYRot(0.0f);
            stand.setYHeadRot(0.0f);
            stand.yBodyRot = 0.0f;
            stand.setNoGravity(true);
            stand.setShowArms(true);
            stand.setNoBasePlate(true);
            Item it = ArsenalRegistries.item(spec.id());
            if (it != null) {
                ItemStack stack = new ItemStack(it);
                stand.setItemSlot(stand.getEquipmentSlotForItem(stack), stack);
            }
            sl.addFreshEntity(stand);
            System.out.println("P3_ARMOR " + armorIdx + " " + spec.id() + " " + x + " " + armorRowZ);
            armorIdx++;
        }
        sp.teleportTo(sl, 0.5, 64.0, -24.0, 0.0f, 0.0f);
    }

    private static void stageV2R1(ServerLevel sl, ServerPlayer sp, BlockPos base) {
        sl.setDayTime(2500L);
        sp.closeContainer();
        sp.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        for (int dx = -24; dx <= 24; dx++) {
            for (int dz = -24; dz <= 24; dz++) {
                boolean accent = (Math.abs(dx) % 6 == 0) || (Math.abs(dz) % 6 == 0);
                sl.setBlock(base.offset(dx, -1, dz),
                        (accent ? Blocks.POLISHED_DEEPSLATE : Blocks.SMOOTH_QUARTZ).defaultBlockState(), 3);
                for (int dy = 0; dy <= 16; dy++) {
                    sl.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        // 1. Phase Replicator (-10, 0, -10)
        BlockPos repPos = base.offset(-10, 0, -10);
        sl.setBlock(repPos, ArsenalRegistries.block("phase_replicator").defaultBlockState(), 3);
        if (sl.getBlockEntity(repPos) instanceof ArsenalFacilityBlockEntity be) {
            be.autoBuildMultiblockForTestOrCreative(sl);
            be.injectEnergy(40_000_000.0);
            be.setBlueprintsUnlocked(true);
            be.startCrafting(sl, sp, "five_over_rail", false);
        }
        // 2. Astral Ritual Altar (+10, 0, -10)
        BlockPos altPos = base.offset(10, 0, -10);
        sl.setBlock(altPos, ArsenalRegistries.block("astral_ritual_altar").defaultBlockState(), 3);
        if (sl.getBlockEntity(altPos) instanceof ArsenalFacilityBlockEntity be) {
            be.autoBuildMultiblockForTestOrCreative(sl);
            be.startCrafting(sl, sp, "ascalon_sword", false);
        }
        // 3. AIM Assembly Matrix (-10, 0, 8)
        BlockPos aimPos = base.offset(-10, 0, 8);
        sl.setBlock(aimPos, ArsenalRegistries.block("aim_assembly_matrix").defaultBlockState(), 3);
        if (sl.getBlockEntity(aimPos) instanceof ArsenalFacilityBlockEntity be) {
            be.autoBuildMultiblockForTestOrCreative(sl);
            be.injectEnergy(10_000_000.0);
            be.setBlueprintsUnlocked(true);
        }
        // 4. Alchemy Astrolabe (+10, 0, 8)
        BlockPos astPos = base.offset(10, 0, 8);
        sl.setBlock(astPos, ArsenalRegistries.block("alchemy_astrolabe").defaultBlockState(), 3);
        if (sl.getBlockEntity(astPos) instanceof ArsenalFacilityBlockEntity be) {
            be.autoBuildMultiblockForTestOrCreative(sl);
        }
        // 5. Six V2-rebaked showcase items along z = 18
        String[][] heroes = {
                {"-10", "five_over_rail", "holographic_display"},
                {"-6",  "ascalon_sword", "arcane_pedestal"},
                {"-2",  "excalibur", "arcane_pedestal"},
                {"2",   "frying_pan", "holographic_display"},
                {"6",   "vibranium_shield", "holographic_display"},
                {"10",  "stealth_box", "holographic_display"},
        };
        for (String[] h : heroes) {
            BlockPos hp = base.offset(Integer.parseInt(h[0]), 0, 18);
            sl.setBlock(hp, ArsenalRegistries.block(h[2]).defaultBlockState(), 3);
            if (sl.getBlockEntity(hp) instanceof ArsenalFacilityBlockEntity be) {
                Item it = ArsenalRegistries.item(h[1]);
                if (it != null) be.setDisplayedStack(new ItemStack(it));
            }
        }
        sp.teleportTo(sl, 0.5, 65.0, -28.0, 0.0f, 0.0f);
    }

    private static void stageV2R2(ServerLevel sl, ServerPlayer sp, BlockPos base) {
        sl.setDayTime(2500L);
        sp.closeContainer();
        sp.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        for (int dx = -32; dx <= 32; dx++) {
            for (int dz = -32; dz <= 32; dz++) {
                boolean accent = (Math.abs(dx) % 6 == 0) || (Math.abs(dz) % 6 == 0);
                sl.setBlock(base.offset(dx, -1, dz),
                        (accent ? Blocks.POLISHED_DEEPSLATE : Blocks.SMOOTH_QUARTZ).defaultBlockState(), 3);
                for (int dy = 0; dy <= 24; dy++) {
                    sl.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        // Row A (z = 16): displays & benches
        BlockPos holoPos = base.offset(-12, 0, 16);
        sl.setBlock(holoPos, ArsenalRegistries.block("holographic_display").defaultBlockState(), 3);
        if (sl.getBlockEntity(holoPos) instanceof ArsenalFacilityBlockEntity be) {
            Item it = ArsenalRegistries.item("five_over_rail");
            if (it != null) be.setDisplayedStack(new ItemStack(it));
        }
        BlockPos pedPos = base.offset(-4, 0, 16);
        sl.setBlock(pedPos, ArsenalRegistries.block("arcane_pedestal").defaultBlockState(), 3);
        if (sl.getBlockEntity(pedPos) instanceof ArsenalFacilityBlockEntity be) {
            Item it = ArsenalRegistries.item("excalibur");
            if (it != null) be.setDisplayedStack(new ItemStack(it));
        }
        BlockPos deskPos = base.offset(4, 0, 16);
        sl.setBlock(deskPos, ArsenalRegistries.block("rune_scribe_desk").defaultBlockState(), 3);
        BlockPos gachaPos = base.offset(12, 0, 16);
        sl.setBlock(gachaPos, ArsenalRegistries.block("phase999_gacha").defaultBlockState(), 3);

        // Row B (z = 2): 3x3x3 reactors
        BlockPos compPos = base.offset(-10, 0, 2);
        sl.setBlock(compPos, ArsenalRegistries.block("singularity_compressor").defaultBlockState(), 3);
        if (sl.getBlockEntity(compPos) instanceof ArsenalFacilityBlockEntity be) {
            be.autoBuildMultiblockForTestOrCreative(sl);
            be.injectEnergy(40_000_000.0);
            be.setBlueprintsUnlocked(true);
            var recs = cn.academy.port.arsenal.crafting.ArsenalRecipeRegistry.forStationIncludingCompatible(be.kind());
            if (!recs.isEmpty()) be.startCrafting(sl, sp, recs.get(0).outputId(), false);
        }
        BlockPos crucPos = base.offset(10, 0, 2);
        sl.setBlock(crucPos, ArsenalRegistries.block("arcana_crucible").defaultBlockState(), 3);
        if (sl.getBlockEntity(crucPos) instanceof ArsenalFacilityBlockEntity be) {
            be.autoBuildMultiblockForTestOrCreative(sl);
            var recs = cn.academy.port.arsenal.crafting.ArsenalRecipeRegistry.forStationIncludingCompatible(be.kind());
            if (!recs.isEmpty()) be.startCrafting(sl, sp, recs.get(0).outputId(), false);
        }

        // Row C (z = -18): 9x9 apex megastructures
        BlockPos tdPos = base.offset(-14, 0, -18);
        sl.setBlock(tdPos, ArsenalRegistries.block("tree_diagram_forge").defaultBlockState(), 3);
        if (sl.getBlockEntity(tdPos) instanceof ArsenalFacilityBlockEntity be) {
            be.autoBuildMultiblockForTestOrCreative(sl);
            be.injectEnergy(100_000_000.0);
            be.setBlueprintsUnlocked(true);
        }
        BlockPos sepPos = base.offset(14, 0, -18);
        sl.setBlock(sepPos, ArsenalRegistries.block("sephiroth_forge").defaultBlockState(), 3);
        if (sl.getBlockEntity(sepPos) instanceof ArsenalFacilityBlockEntity be) {
            be.autoBuildMultiblockForTestOrCreative(sl);
        }

        sp.teleportTo(sl, 0.5, 65.0, 34.0, 180.0f, 0.0f);
    }

    private static void stageV2R3(ServerLevel sl, ServerPlayer sp, BlockPos base) {
        sl.setDayTime(2500L);
        sp.closeContainer();
        sp.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        for (int dx = -20; dx <= 20; dx++) {
            for (int dz = -18; dz <= 18; dz++) {
                boolean accent = (Math.abs(dx) % 4 == 0) || (Math.abs(dz) % 6 == 0);
                sl.setBlock(base.offset(dx, -1, dz),
                        (accent ? Blocks.POLISHED_DEEPSLATE : Blocks.SMOOTH_QUARTZ).defaultBlockState(), 3);
                for (int dy = 0; dy <= 10; dy++) {
                    sl.setBlock(base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        String[][] entries = {
                // Row 1 (z = -12): 8 Science flagships
                {"-14", "-12", "five_over_rail", "holographic_display"},
                {"-10", "-12", "aaa_exosuit", "holographic_display"},
                {"-6",  "-12", "phase_cleaver", "holographic_display"},
                {"-2",  "-12", "singularity_cannon", "holographic_display"},
                {"2",   "-12", "kihara_gauntlet", "holographic_display"},
                {"6",   "-12", "dm_wings_rig", "holographic_display"},
                {"10",  "-12", "hf_katana", "holographic_display"},
                {"14",  "-12", "sonic_pick", "holographic_display"},
                // Row 2 (z = 0): 6 Magic + 2 Phase-999
                {"-14", "0",   "ascalon_sword", "arcane_pedestal"},
                {"-10", "0",   "shichiten_blade", "arcane_pedestal"},
                {"-6",  "0",   "blasting_rod", "arcane_pedestal"},
                {"-2",  "0",   "saint_regalia", "arcane_pedestal"},
                {"2",   "0",   "original_grimoire", "arcane_pedestal"},
                {"6",   "0",   "rune_stylus", "arcane_pedestal"},
                {"10",  "0",   "excalibur", "holographic_display"},
                {"14",  "0",   "portal_gun", "holographic_display"},
                // Row 3 (z = +12): 8 Phase-999
                {"-14", "12",  "kamen_belt", "holographic_display"},
                {"-10", "12",  "plastic_chair", "holographic_display"},
                {"-6",  "12",  "gate_of_babylon", "holographic_display"},
                {"-2",  "12",  "mjolnir", "holographic_display"},
                {"2",   "12",  "master_sword", "holographic_display"},
                {"6",   "12",  "vibranium_shield", "holographic_display"},
                {"10",  "12",  "frying_pan", "holographic_display"},
                {"14",  "12",  "cube_999", "holographic_display"},
        };
        for (String[] row : entries) {
            BlockPos hp = base.offset(Integer.parseInt(row[0]), 0, Integer.parseInt(row[1]));
            sl.setBlock(hp, ArsenalRegistries.block(row[3]).defaultBlockState(), 3);
            if (sl.getBlockEntity(hp) instanceof ArsenalFacilityBlockEntity be) {
                Item it = ArsenalRegistries.item(row[2]);
                if (it != null) be.setDisplayedStack(new ItemStack(it));
            }
        }
        sp.teleportTo(sl, 0.5, 65.0, -28.0, 0.0f, 0.0f);
    }

    private static void placeGalleryGrid(ServerLevel sl, BlockPos base,
                                         java.util.List<cn.academy.port.arsenal.ArsenalSpec> specs,
                                         String standId, int startX, int startZ, int perRow) {
        for (int i = 0; i < specs.size(); i++) {
            int col = i % perRow;
            int row = i / perRow;
            BlockPos pos = base.offset(startX + col * 2, 0, startZ + row * 3);
            sl.setBlock(pos, ArsenalRegistries.block(standId).defaultBlockState(), 3);
            if (sl.getBlockEntity(pos) instanceof ArsenalFacilityBlockEntity be) {
                Item item = ArsenalRegistries.item(specs.get(i).id());
                if (item != null) be.setDisplayedStack(new ItemStack(item));
            }
        }
    }

    private static void giveRecipeIngredients(ServerPlayer sp, String outputId) {
        var rec = cn.academy.port.arsenal.crafting.ArsenalRecipeRegistry.byOutput(outputId);
        if (rec == null) return;
        for (var ing : rec.ingredients()) {
            Item it = ing.resolveItem();
            if (it != net.minecraft.world.item.Items.AIR && ing.count() > 0) {
                int rem = ing.count();
                while (rem > 0) {
                    int take = Math.min(rem, it.getDefaultMaxStackSize());
                    sp.getInventory().add(new ItemStack(it, take));
                    rem -= take;
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void spawnTargetNpc(ServerLevel sl, String id, String phase, Vec3 pos) {
        try {
            Class<?> bioHumCls = Class.forName("cn.academy.biohum.BioHum");
            Field npcsField = bioHumCls.getField("NPCS");
            Map<String, DeferredHolder<EntityType<?>, ? extends EntityType<?>>> map =
                    (Map<String, DeferredHolder<EntityType<?>, ? extends EntityType<?>>>) npcsField.get(null);
            LivingEntity npc = (LivingEntity) map.get(id).get().create(sl);
            npc.getClass().getMethod("setNoAi", boolean.class).invoke(npc, true);
            npc.moveTo(pos.x, pos.y, pos.z, 180f, 0f);
            npc.getClass().getMethod("selectPhase", String.class).invoke(npc, phase);
            sl.addFreshEntity(npc);
        } catch (Throwable ignored) {}
    }

    // =========================================================================
    // Complete 147-Item Live In-Game Usage Video Staging & Trigger Hooks
    // =========================================================================

    private static final java.util.Set<String> REC_MINING_TOOLS = java.util.Set.of(
            "sonic_pick", "engineer_welder", "plasma_drill", "laser_multitool",
            "phase_deconstructor", "midas_pick", "red_crowbar", "alchemy_watch"
    );
    private static final java.util.Set<String> REC_BUILD_TOOLS = java.util.Set.of(
            "holo_builder", "terrain_leveler", "alchemy_architect"
    );
    private static final java.util.Set<String> REC_MOBILITY_WALL = java.util.Set.of(
            "portal_gun", "mag_grapple", "odm_gear", "bat_grapple", "shinobi_arm",
            "web_shooter", "hiraishin_kunai", "coord_beacon", "grav_board",
            "rocket_jumper", "ground_shrink_talisman"
    );
    private static final java.util.Set<String> REC_SHIELD_IDS = java.util.Set.of(
            "riot_shield", "funny_shield", "vibranium_shield", "sage_mirror"
    );
    private static final java.util.Set<String> REC_ENTITY_INTERACT = java.util.Set.of(
            "bio_capsule", "capture_ball", "eng_wrench"
    );
    private static final java.util.Set<String> REC_REPEAT_ACT2 = java.util.Set.of(
            "coil_pistol", "gatling_buddha", "pulse_rifle", "five_over_rail",
            "wire_netgun", "red_brick", "rubber_chicken", "glow_basketball",
            "gate_of_babylon", "ascalon_sword", "shichiten_blade",
            "flame_rune_card", "rune_ward_cards", "hiraishin_kunai", "coord_beacon",
            "bio_capsule", "capture_ball"
    );

    private static void prepareItemUsageStage(ServerLevel sl, ServerPlayer sp, BlockPos base, String itemId) {
        try {
            sp.closeContainer();
            sp.stopRiding();
            sl.setDayTime(2500L);
            sl.setWeatherParameters(6000, 0, false, false);
            sl.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
            sp.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            sp.removeAllEffects();
            sp.setShiftKeyDown(false);
            sp.setSprinting(false);
            sp.getAbilities().flying = false;
            sp.onUpdateAbilities();
            sp.setDeltaMovement(Vec3.ZERO);
            sp.setHealth(sp.getMaxHealth());
            sp.getInventory().clearContent();
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                sp.setItemSlot(slot, ItemStack.EMPTY);
            }
            for (var specAll : ArsenalCatalog.all().values()) {
                Item reg = ArsenalRegistries.item(specAll.id());
                if (reg != null) sp.getCooldowns().removeCooldown(reg);
            }
            if (sp.getPersistentData().getBoolean("ArsenalZeroOneActive")) {
                Phase999ItemLogic.deactivateZeroOne(sl, sp);
            }

            // Rebuild clean 25x27 quartz/deepslate studio floor & clear air above only where blocks changed
            for (int dx = -12; dx <= 12; dx++) {
                for (int dz = -8; dz <= 18; dz++) {
                    boolean accent = (Math.abs(dx) % 4 == 0) || (Math.abs(dz) % 4 == 0);
                    setBlockIfChanged(sl, base.offset(dx, -1, dz),
                            (accent ? Blocks.POLISHED_DEEPSLATE : Blocks.SMOOTH_QUARTZ).defaultBlockState());
                    for (int dy = 0; dy <= 18; dy++) {
                        setBlockIfChanged(sl, base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                    }
                }
            }

            // Purge all non-player entities in arena
            var arenaBox = new net.minecraft.world.phys.AABB(base).inflate(45.0);
            for (var ent : sl.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, arenaBox, e -> e != sp)) {
                ent.discard();
            }

            sp.teleportTo(sl, 0.5, 64.0, 0.5, 0.0f, 4.0f);

            var spec = ArsenalCatalog.get(itemId);
            Item item = ArsenalRegistries.item(itemId);
            if (spec == null || item == null) return;

            if (spec.kind() == cn.academy.port.arsenal.ArsenalSpec.Kind.FACILITY) {
                BlockPos facPos = base.offset(0, 0, 5);
                sl.setBlock(facPos, ArsenalRegistries.block(itemId).defaultBlockState(), 3);
                if (sl.getBlockEntity(facPos) instanceof ArsenalFacilityBlockEntity be) {
                    be.autoBuildMultiblockForTestOrCreative(sl);
                    be.injectEnergy(80_000_000.0);
                    be.setBlueprintsUnlocked(true);
                    if ("holographic_display".equals(itemId)) {
                        Item disp = ArsenalRegistries.item("five_over_rail");
                        if (disp != null) be.setDisplayedStack(new ItemStack(disp));
                    } else if ("arcane_pedestal".equals(itemId)) {
                        Item disp = ArsenalRegistries.item("excalibur");
                        if (disp != null) be.setDisplayedStack(new ItemStack(disp));
                    }
                }
                sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
                sp.teleportTo(sl, -3.2, 64.0, 0.8, -32.0f, 0.0f);
                return;
            }

            // Close-up V2 rotating pedestal showcase on left foreground for every non-block item
            String pedId = spec.track() == cn.academy.port.arsenal.ArsenalTrack.MAGIC
                    ? "arcane_pedestal" : "holographic_display";
            BlockPos pedPos = base.offset(-2, 0, 1);
            sl.setBlock(pedPos, ArsenalRegistries.block(pedId).defaultBlockState(), 3);
            if (sl.getBlockEntity(pedPos) instanceof ArsenalFacilityBlockEntity be) {
                be.setDisplayedStack(new ItemStack(item));
            }

            if (spec.kind() == cn.academy.port.arsenal.ArsenalSpec.Kind.MATERIAL) {
                sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, 16));
                BlockPos centerPed = base.offset(0, 0, 3);
                sl.setBlock(centerPed, ArsenalRegistries.block(pedId).defaultBlockState(), 3);
                if (sl.getBlockEntity(centerPed) instanceof ArsenalFacilityBlockEntity be) {
                    be.setDisplayedStack(new ItemStack(item));
                }
                String machineId;
                if (itemId.startsWith("aim_singularity_")) machineId = "tree_diagram_forge";
                else if (itemId.startsWith("arcana_crystal_")) machineId = "sephiroth_forge";
                else if ("grimoire_page".equals(itemId)) machineId = "astral_ritual_altar";
                else if ("phase999_shard".equals(itemId)) machineId = "phase999_gacha";
                else machineId = "phase_replicator";

                BlockPos mPos = base.offset(0, 0, 7);
                sl.setBlock(mPos, ArsenalRegistries.block(machineId).defaultBlockState(), 3);
                if (sl.getBlockEntity(mPos) instanceof ArsenalFacilityBlockEntity be) {
                    be.autoBuildMultiblockForTestOrCreative(sl);
                    be.injectEnergy(80_000_000.0);
                    be.setBlueprintsUnlocked(true);
                }
                return;
            }

            if (spec.kind() == cn.academy.port.arsenal.ArsenalSpec.Kind.ARMOR) {
                if ("kamen_belt".equals(itemId)) {
                    sp.getInventory().setItem(8, new ItemStack(item));
                    sp.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    spawnTargetHusk(sl, new Vec3(-2.4, 64.0, 8.2), 180f);
                    spawnTargetHusk(sl, new Vec3(0.5, 64.0, 7.2), 180f);
                    spawnTargetHusk(sl, new Vec3(3.4, 64.0, 8.2), 180f);
                    Phase999ItemLogic.triggerZeroOneHenshin(sl, sp);
                    return;
                }
                if (item instanceof ArsenalArmorItem aa && aa.getEquipmentSlot() != null) {
                    sp.setItemSlot(aa.getEquipmentSlot(), new ItemStack(item));
                }
                if ("slippers".equals(itemId)) {
                    sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item));
                } else {
                    sp.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                }
                spawnTargetHusk(sl, new Vec3(-2.2, 64.0, 6.2), 180f);
                spawnTargetHusk(sl, new Vec3(0.5, 64.0, 5.2), 180f);
                spawnTargetHusk(sl, new Vec3(3.2, 64.0, 6.2), 180f);
                return;
            }

            // Standard usable ArsenalGeoItem
            int count = new ItemStack(item).getMaxStackSize() > 1 ? 16 : 1;
            sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, count));
            if ("engineer_welder".equals(itemId)) {
                ItemStack damaged = new ItemStack(ArsenalRegistries.item("five_over_rail") != null
                        ? net.minecraft.world.item.Items.DIAMOND_CHESTPLATE : net.minecraft.world.item.Items.IRON_CHESTPLATE);
                damaged.setDamageValue(Math.min(180, Math.max(10, damaged.getMaxDamage() / 2)));
                sp.setItemInHand(InteractionHand.OFF_HAND, damaged);
            } else if ("spatial_case".equals(itemId) || "dimension_pocket".equals(itemId)) {
                var data = cn.academy.port.arsenal.PlayerArsenalData.get(sp);
                data.spatialCase.set(0, new ItemStack(ArsenalRegistries.item("five_over_rail")));
                data.spatialCase.set(1, new ItemStack(ArsenalRegistries.item("aaa_exosuit")));
                data.spatialCase.set(2, new ItemStack(ArsenalRegistries.item("ascalon_sword")));
                data.spatialCase.set(3, new ItemStack(ArsenalRegistries.item("excalibur")));
                data.dimensionPocket.set(0, new ItemStack(ArsenalRegistries.item("kamen_belt")));
                data.dimensionPocket.set(1, new ItemStack(ArsenalRegistries.item("plastic_chair")));
                data.dimensionPocket.set(2, new ItemStack(ArsenalRegistries.item("portal_gun")));
                data.dimensionPocket.set(3, new ItemStack(ArsenalRegistries.item("cube_999")));
            }

            if (REC_MINING_TOOLS.contains(itemId)) {
                for (int ox = -2; ox <= 2; ox++) {
                    for (int oy = 0; oy <= 2; oy++) {
                        for (int oz = 4; oz <= 6; oz++) {
                            var blk = (ox + oy + oz) % 4 == 0 ? Blocks.DIAMOND_ORE
                                    : (ox + oy) % 3 == 0 ? Blocks.GOLD_ORE
                                    : (oz == 5 ? Blocks.IRON_ORE : Blocks.COBBLESTONE);
                            if ("red_crowbar".equals(itemId) && ox == 0 && oy == 0 && oz == 4) blk = Blocks.IRON_BLOCK;
                            sl.setBlock(base.offset(ox, oy, oz), blk.defaultBlockState(), 3);
                        }
                    }
                }
            } else if ("hf_saw".equals(itemId)) {
                for (int y = 0; y <= 5; y++) sl.setBlock(base.offset(0, y, 4), Blocks.OAK_LOG.defaultBlockState(), 3);
                for (int lx = -2; lx <= 2; lx++) {
                    for (int lz = 2; lz <= 6; lz++) {
                        for (int ly = 4; ly <= 6; ly++) {
                            if (lx == 0 && lz == 4 && ly <= 5) continue;
                            sl.setBlock(base.offset(lx, ly, lz), Blocks.OAK_LEAVES.defaultBlockState(), 3);
                        }
                    }
                }
            } else if ("agr_beam".equals(itemId)) {
                var cropState = Blocks.WHEAT.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.CropBlock.AGE, 7);
                for (int fx = -2; fx <= 2; fx++) {
                    for (int fz = 3; fz <= 7; fz++) {
                        if (fx == 0 && fz == 5) {
                            sl.setBlock(base.offset(fx, -1, fz), Blocks.WATER.defaultBlockState(), 3);
                            continue;
                        }
                        sl.setBlock(base.offset(fx, -1, fz), Blocks.FARMLAND.defaultBlockState(), 3);
                        sl.setBlock(base.offset(fx, 0, fz), cropState, 3);
                    }
                }
            } else if (REC_BUILD_TOOLS.contains(itemId)) {
                sp.getInventory().add(new ItemStack(net.minecraft.world.item.Items.SMOOTH_QUARTZ, 64));
                sp.getInventory().add(new ItemStack(net.minecraft.world.item.Items.STONE_BRICKS, 64));
                for (int bx = -2; bx <= 2; bx++) {
                    for (int bz = 4; bz <= 7; bz++) {
                        sl.setBlock(base.offset(bx, 0, bz), Blocks.COBBLESTONE.defaultBlockState(), 3);
                        if (Math.abs(bx) <= 1 && bz <= 6) {
                            sl.setBlock(base.offset(bx, 1, bz), Blocks.DIRT.defaultBlockState(), 3);
                        }
                    }
                }
                sl.setBlock(base.offset(0, 0, 4), Blocks.SMOOTH_QUARTZ.defaultBlockState(), 3);
            } else if ("mag_picker".equals(itemId) || "cleaner_drone".equals(itemId)) {
                net.minecraft.world.item.Item[] drops = {
                        net.minecraft.world.item.Items.DIAMOND,
                        net.minecraft.world.item.Items.GOLD_INGOT,
                        net.minecraft.world.item.Items.EMERALD
                };
                for (int i = 0; i < 12; i++) {
                    double dx = -2.4 + (i % 4) * 1.6;
                    double dz = 3.2 + (i / 4) * 1.6;
                    var ie = new net.minecraft.world.entity.item.ItemEntity(
                            sl, base.getX() + dx, base.getY() + 0.5, base.getZ() + dz,
                            new ItemStack(drops[i % drops.length], 2));
                    sl.addFreshEntity(ie);
                }
                sl.setBlock(base.offset(3, 0, 4), Blocks.CHEST.defaultBlockState(), 3);
                spawnTargetHusk(sl, new Vec3(2.8, 64.0, 7.2), 180f);
            } else if (REC_ENTITY_INTERACT.contains(itemId) || "nano_medgun".equals(itemId)) {
                if ("bio_capsule".equals(itemId) || "capture_ball".equals(itemId)) {
                    var cow = EntityType.COW.create(sl);
                    if (cow != null) {
                        cow.moveTo(0.5, 64.0, 4.0, 180f, 0f);
                        cow.setNoAi(true);
                        sl.addFreshEntity(cow);
                    }
                } else if ("eng_wrench".equals(itemId)) {
                    var golem = EntityType.IRON_GOLEM.create(sl);
                    if (golem != null) {
                        golem.moveTo(0.5, 64.0, 4.2, 180f, 0f);
                        golem.setNoAi(true);
                        golem.setHealth(50.0f);
                        sl.addFreshEntity(golem);
                    }
                } else {
                    sp.setHealth(Math.max(6.0f, sp.getMaxHealth() - 8.0f));
                    sp.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.POISON, 120, 0));
                    spawnTargetHusk(sl, new Vec3(0.5, 64.0, 4.2), 180f);
                }
            } else if ("anywhere_door".equals(itemId)) {
                var data = cn.academy.port.arsenal.PlayerArsenalData.get(sp);
                data.anywhereTarget = new cn.academy.port.arsenal.PlayerArsenalData.SavedAnchor(
                        sl.dimension().location().toString(), base.offset(0, 0, 9), "任意门终点");
                spawnTargetHusk(sl, new Vec3(-2.6, 64.0, 7.2), 180f);
                spawnTargetHusk(sl, new Vec3(3.2, 64.0, 7.2), 180f);
            } else if ("plastic_chair".equals(itemId)) {
                // Keep centerline clear so seated FP camera never clips into a Husk's back!
                spawnTargetHusk(sl, new Vec3(-2.4, 64.0, 6.8), 165f);
                spawnTargetHusk(sl, new Vec3(2.8, 64.0, 6.8), 195f);
            } else if (REC_MOBILITY_WALL.contains(itemId)) {
                for (int wx = -4; wx <= 4; wx++) {
                    for (int wy = 0; wy <= 5; wy++) {
                        boolean frame = (Math.abs(wx) == 4) || (wy == 5);
                        sl.setBlock(base.offset(wx, wy, 13),
                                (frame ? Blocks.POLISHED_DEEPSLATE : Blocks.SMOOTH_QUARTZ).defaultBlockState(), 3);
                    }
                }
                spawnTargetHusk(sl, new Vec3(-2.6, 64.0, 7.2), 180f);
                spawnTargetHusk(sl, new Vec3(3.0, 64.0, 7.2), 180f);
            } else {
                spawnTargetHusk(sl, new Vec3(-2.2, 64.0, 6.4), 180f);
                spawnTargetHusk(sl, new Vec3(0.5, 64.0, 5.2), 180f);
                spawnTargetHusk(sl, new Vec3(3.2, 64.0, 6.4), 180f);
            }
        } catch (Throwable t) {
            LOG.warn("QA rec_prep failed for {}: {}", itemId, t.toString());
        }
    }

    private static void triggerItemUsagePrimary(ServerLevel sl, ServerPlayer sp, BlockPos base, String itemId) {
        boolean ok = true;
        try {
            var spec = ArsenalCatalog.get(itemId);
            Item item = ArsenalRegistries.item(itemId);
            if (spec == null || item == null) return;
            sp.getCooldowns().removeCooldown(item);

            if (spec.kind() == cn.academy.port.arsenal.ArsenalSpec.Kind.FACILITY) {
                BlockPos facPos = base.offset(0, 0, 5);
                if (sl.getBlockEntity(facPos) instanceof ArsenalFacilityBlockEntity be) {
                    if ("phase999_gacha".equals(itemId)) {
                        be.startGachaRoll(sl, sp, true, 10);
                    } else if ("holographic_display".equals(itemId) || "arcane_pedestal".equals(itemId)) {
                        be.cycleDisplayMode();
                        if (be.displayMode() == 1) be.cycleDisplayMode();
                    } else {
                        var recs = cn.academy.port.arsenal.crafting.ArsenalRecipeRegistry
                                .forStationIncludingCompatible(be.kind());
                        if (!recs.isEmpty()) {
                            String outId = recs.get(0).outputId();
                            giveRecipeIngredients(sp, outId);
                            be.startCrafting(sl, sp, outId, false);
                        }
                    }
                }
                return;
            }

            if (spec.kind() == cn.academy.port.arsenal.ArsenalSpec.Kind.MATERIAL) {
                sp.swing(InteractionHand.MAIN_HAND, true);
                BlockPos mPos = base.offset(0, 0, 7);
                if (sl.getBlockEntity(mPos) instanceof ArsenalFacilityBlockEntity be) {
                    if (be.kind() == cn.academy.port.arsenal.block.FacilityKind.PHASE999_GACHA) {
                        be.startGachaRoll(sl, sp, true, 10);
                    } else {
                        var recs = cn.academy.port.arsenal.crafting.ArsenalRecipeRegistry
                                .forStationIncludingCompatible(be.kind());
                        if (!recs.isEmpty()) {
                            String outId = recs.get(0).outputId();
                            giveRecipeIngredients(sp, outId);
                            be.startCrafting(sl, sp, outId, false);
                        }
                    }
                }
                return;
            }

            if (spec.kind() == cn.academy.port.arsenal.ArsenalSpec.Kind.ARMOR) {
                if ("slippers".equals(itemId)) {
                    Phase999ItemLogic.throwBoomerangSlipper(sl, sp, spec);
                    return;
                }
                if ("kamen_belt".equals(itemId)) {
                    Phase999ItemLogic.triggerZeroOneHenshin(sl, sp);
                    return;
                }
                if (item instanceof ArsenalArmorItem aa && aa.getEquipmentSlot() != null) {
                    ItemStack worn = sp.getItemBySlot(aa.getEquipmentSlot());
                    if (aa.triggerActiveExosuitSkill(sl, sp, worn)) {
                        return;
                    }
                }
                if ("stealth_box".equals(itemId)) {
                    sp.setShiftKeyDown(true);
                    sl.sendParticles(net.minecraft.core.particles.ParticleTypes.SMOKE,
                            sp.getX(), sp.getY() + 0.8, sp.getZ(), 18, 0.4, 0.3, 0.4, 0.02);
                } else if ("bamboo_copter".equals(itemId) || "cloak_of_levitation".equals(itemId)) {
                    sp.setDeltaMovement(0.0, 0.62, 0.22);
                    sp.hurtMarked = true;
                    sl.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD,
                            sp.getX(), sp.getY() + 0.3, sp.getZ(), 22, 0.4, 0.2, 0.4, 0.04);
                } else if ("sonic_shoes".equals(itemId) || "puritan_coat".equals(itemId)) {
                    sp.setSprinting(true);
                    sp.setDeltaMovement(0.0, 0.12, 0.95);
                    sp.hurtMarked = true;
                    sl.sendParticles(net.minecraft.core.particles.ParticleTypes.ELECTRIC_SPARK,
                            sp.getX(), sp.getY() + 0.6, sp.getZ(), 28, 0.4, 0.4, 0.4, 0.08);
                } else if ("tac_goggles".equals(itemId)) {
                    cn.academy.port.arsenal.ArsenalPayloads.broadcastVfx(sl, "RADAR_SWEEP_WAVE",
                            sp.getEyePosition(), sp.getEyePosition(), 4.5f, 24, 0x38F2FF, 0x98FFFF);
                    for (var h : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(14.0), e -> e != sp)) {
                        h.setGlowingTag(true);
                    }
                } else {
                    sp.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                            net.minecraft.world.effect.MobEffects.INVISIBILITY, 60, 0, false, false));
                    sl.sendParticles(net.minecraft.core.particles.ParticleTypes.ENCHANT,
                            sp.getX(), sp.getY() + 1.0, sp.getZ(), 32, 0.5, 0.6, 0.5, 0.06);
                }
                return;
            }

            // Standard GeoItem execution
            ItemStack stack = sp.getMainHandItem();
            sp.swing(InteractionHand.MAIN_HAND, true);

            if ("portal_gun".equals(itemId)) {
                sp.setYRot(-22.0f);
                sp.setYHeadRot(-22.0f);
                sp.setShiftKeyDown(false);
                item.use(sl, sp, InteractionHand.MAIN_HAND);
                return;
            }
            if (REC_SHIELD_IDS.contains(itemId)) {
                sp.setShiftKeyDown(false);
                item.use(sl, sp, InteractionHand.MAIN_HAND);
                var arrow = new net.minecraft.world.entity.projectile.Arrow(
                        sl, 0.5, 65.4, 6.2, new ItemStack(net.minecraft.world.item.Items.ARROW), null);
                arrow.setDeltaMovement(0.0, 0.02, -1.35);
                sl.addFreshEntity(arrow);
                if ("riot_shield".equals(itemId)) {
                    ScienceItemLogic.performRiotShieldBash(sl, sp, spec);
                } else if ("vibranium_shield".equals(itemId) || "sage_mirror".equals(itemId) || "funny_shield".equals(itemId)) {
                    sp.setShiftKeyDown(true);
                    sp.getCooldowns().removeCooldown(item);
                    item.use(sl, sp, InteractionHand.MAIN_HAND);
                    sp.setShiftKeyDown(false);
                }
                return;
            }
            if (REC_ENTITY_INTERACT.contains(itemId)) {
                var target = sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(8.0), e -> e != sp)
                        .stream().findFirst().orElse(null);
                if (target != null) {
                    item.interactLivingEntity(stack, sp, target, InteractionHand.MAIN_HAND);
                }
                sp.getCooldowns().removeCooldown(item);
                item.use(sl, sp, InteractionHand.MAIN_HAND);
                return;
            }
            if ("spatial_case".equals(itemId) || "dimension_pocket".equals(itemId)) {
                sp.setShiftKeyDown(true);
                item.use(sl, sp, InteractionHand.MAIN_HAND);
                sp.setShiftKeyDown(false);
                return;
            }
            if ("anywhere_door".equals(itemId) || "plastic_chair".equals(itemId)) {
                BlockPos floorPos = "plastic_chair".equals(itemId) ? base.offset(0, -1, 1) : base.offset(0, -1, 3);
                var hit = new net.minecraft.world.phys.BlockHitResult(
                        Vec3.atCenterOf(floorPos), net.minecraft.core.Direction.UP, floorPos, false);
                var ctx = new net.minecraft.world.item.context.UseOnContext(sp, InteractionHand.MAIN_HAND, hit);
                item.useOn(ctx);
                return;
            }
            if (REC_MINING_TOOLS.contains(itemId) || "hf_saw".equals(itemId) || "agr_beam".equals(itemId)
                    || REC_BUILD_TOOLS.contains(itemId) || "beat_speaker".equals(itemId)) {
                BlockPos targetPos = base.offset(0, 0, 4);
                BlockPos floorCheck = sl.getBlockState(targetPos).isAir() ? base.offset(0, -1, 4) : targetPos;
                var face = sl.getBlockState(targetPos).isAir()
                        ? net.minecraft.core.Direction.UP : net.minecraft.core.Direction.NORTH;
                var hit = new net.minecraft.world.phys.BlockHitResult(
                        Vec3.atCenterOf(floorCheck), face, floorCheck, false);
                var ctx = new net.minecraft.world.item.context.UseOnContext(sp, InteractionHand.MAIN_HAND, hit);
                item.useOn(ctx);
                if ((REC_MINING_TOOLS.contains(itemId) || "hf_saw".equals(itemId)) && !sl.getBlockState(targetPos).isAir()) {
                    item.mineBlock(stack, sl, sl.getBlockState(targetPos), targetPos, sp);
                    sl.destroyBlock(targetPos, true, sp);
                }
                sp.getCooldowns().removeCooldown(item);
                item.use(sl, sp, InteractionHand.MAIN_HAND);
                return;
            }

            if ("lightsaber".equals(itemId)) {
                var nearest = sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(6.0), e -> e != sp)
                        .stream()
                        .min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(sp)))
                        .orElse(null);
                if (nearest != null) {
                    item.hurtEnemy(stack, nearest, sp);
                    nearest.hurt(sl.damageSources().playerAttack(sp), 18.0f);
                }
                sp.getCooldowns().removeCooldown(item);
                sp.setShiftKeyDown(true);
                item.use(sl, sp, InteractionHand.MAIN_HAND);
                sp.setShiftKeyDown(false);
                return;
            }
            if (spec.baseDamage() > 20.0 || "frying_pan".equals(itemId) || "red_brick".equals(itemId)
                    || "arc_baton".equals(itemId) || "kihara_gauntlet".equals(itemId)) {
                var nearest = sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(6.0), e -> e != sp)
                        .stream()
                        .min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(sp)))
                        .orElse(null);
                if (nearest != null) {
                    item.hurtEnemy(stack, nearest, sp);
                    nearest.hurt(sl.damageSources().playerAttack(sp), 18.0f);
                }
                sp.getCooldowns().removeCooldown(item);
            }
            item.use(sl, sp, InteractionHand.MAIN_HAND);
        } catch (Throwable t) {
            ok = false;
            LOG.warn("QA rec_use failed for {}: {}", itemId, t.toString());
        }
        LOG.info("QA_REC_USE {} ok={}", itemId, ok);
    }

    private static void triggerItemUsageSecondary(ServerLevel sl, ServerPlayer sp, BlockPos base, String itemId) {
        try {
            Item item = ArsenalRegistries.item(itemId);
            if (item == null) return;
            sp.getCooldowns().removeCooldown(item);
            if ("portal_gun".equals(itemId)) {
                sp.setYRot(22.0f);
                sp.setYHeadRot(22.0f);
                sp.setShiftKeyDown(true);
                item.use(sl, sp, InteractionHand.MAIN_HAND);
                sp.setShiftKeyDown(false);
                return;
            }
            if ("plastic_chair".equals(itemId)) {
                for (ArsenalFieldEntity f : sl.getEntitiesOfClass(ArsenalFieldEntity.class, sp.getBoundingBox().inflate(12.0),
                        e -> "plastic_chair".equals(e.fieldKind()))) {
                    sp.startRiding(f, true);
                    break;
                }
                return;
            }
            if ("anywhere_door".equals(itemId)) {
                sp.teleportTo(sl, 0.5, 64.0, 7.5, 0.0f, 0.0f);
                sl.sendParticles(net.minecraft.core.particles.ParticleTypes.PORTAL,
                        0.5, 65.0, 7.5, 28, 0.4, 0.8, 0.4, 0.08);
                return;
            }
            if ("lightsaber".equals(itemId)) {
                ItemStack st = sp.getMainHandItem();
                sp.swing(InteractionHand.MAIN_HAND, true);
                sp.setShiftKeyDown(true);
                item.use(sl, sp, InteractionHand.MAIN_HAND);
                sp.setShiftKeyDown(false);
                var nearest = sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(6.0), e -> e != sp)
                        .stream()
                        .min(java.util.Comparator.comparingDouble(e -> e.distanceToSqr(sp)))
                        .orElse(null);
                if (nearest != null && !st.isEmpty()) {
                    item.hurtEnemy(st, nearest, sp);
                }
                return;
            }
            if ("gate_of_babylon".equals(itemId)) {
                sp.swing(InteractionHand.MAIN_HAND, true);
                sp.setShiftKeyDown(false);
                sp.getCooldowns().removeCooldown(item);
                item.use(sl, sp, InteractionHand.MAIN_HAND);
                return;
            }
            if ("kamen_belt".equals(itemId)) {
                var spSpec = ArsenalCatalog.get("kamen_belt");
                if (spSpec != null) Phase999ItemLogic.triggerRiderKick(sl, sp, spSpec);
                return;
            }
            if (REC_REPEAT_ACT2.contains(itemId)) {
                sp.swing(InteractionHand.MAIN_HAND, true);
                item.use(sl, sp, InteractionHand.MAIN_HAND);
            }
        } catch (Throwable ignored) {}
    }

    private static void handleV63Showcase(ServerLevel sl, ServerPlayer sp, BlockPos base, String arg) {
        switch (arg) {
            case "v63_z1_stage_open", "v63_z1_stage_wall", "v63_z1_stage_henshin" -> {
                sp.closeContainer();
                sp.stopRiding();
                sl.setDayTime(2500L);
                sl.setWeatherParameters(6000, 0, false, false);
                sl.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
                sp.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                sp.removeAllEffects();
                sp.setShiftKeyDown(false);
                sp.setSprinting(false);
                sp.getAbilities().flying = false;
                sp.onUpdateAbilities();
                sp.setDeltaMovement(Vec3.ZERO);
                sp.getInventory().clearContent();
                for (EquipmentSlot slot : EquipmentSlot.values()) sp.setItemSlot(slot, ItemStack.EMPTY);
                Item kb = ArsenalRegistries.item("kamen_belt");
                if (kb != null) sp.getCooldowns().removeCooldown(kb);
                cn.academy.port.arsenal.ArsenalSoundChoreographer.clearPlayer(sp.getUUID());

                for (int dx = -16; dx <= 16; dx++) {
                    for (int dz = -8; dz <= 26; dz++) {
                        boolean accent = (Math.abs(dx) % 4 == 0) || (Math.abs(dz) % 4 == 0);
                        setBlockIfChanged(sl, base.offset(dx, -1, dz),
                                (accent ? Blocks.POLISHED_DEEPSLATE : Blocks.SMOOTH_QUARTZ).defaultBlockState());
                        for (int dy = 0; dy <= 20; dy++) {
                            setBlockIfChanged(sl, base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                        }
                    }
                }
                var arenaBox = new net.minecraft.world.phys.AABB(base).inflate(48.0);
                for (var ent : sl.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, arenaBox, e -> e != sp)) {
                    ent.discard();
                }

                if ("v63_z1_stage_wall".equals(arg)) {
                    for (int wx = -5; wx <= 5; wx++) {
                        for (int wy = 0; wy <= 6; wy++) {
                            boolean trim = (Math.abs(wx) == 5) || (wy == 6) || (wy == 0);
                            var blk = (trim ? Blocks.POLISHED_DEEPSLATE : Blocks.QUARTZ_BRICKS).defaultBlockState();
                            setBlockIfChanged(sl, base.offset(wx, wy, 9), blk);
                            setBlockIfChanged(sl, base.offset(wx, wy, 10), Blocks.POLISHED_DEEPSLATE.defaultBlockState());
                        }
                    }
                    spawnToughTargetHusk(sl, new Vec3(0.5, 64.0, 7.8), 180f, 8000.0f);
                    spawnToughTargetHusk(sl, new Vec3(-2.4, 64.0, 7.9), 180f, 8000.0f);
                    spawnToughTargetHusk(sl, new Vec3(3.4, 64.0, 7.9), 180f, 8000.0f);
                } else if ("v63_z1_stage_open".equals(arg)) {
                    spawnToughTargetHusk(sl, new Vec3(0.5, 64.0, 7.6), 180f, 8000.0f);
                    spawnToughTargetHusk(sl, new Vec3(-2.3, 64.0, 8.8), 180f, 8000.0f);
                    spawnToughTargetHusk(sl, new Vec3(3.3, 64.0, 8.8), 180f, 8000.0f);
                } else {
                    spawnToughTargetHusk(sl, new Vec3(-2.8, 64.0, 8.6), 165f, 8000.0f);
                    spawnToughTargetHusk(sl, new Vec3(3.8, 64.0, 8.6), 195f, 8000.0f);
                }

                if ("v63_z1_stage_henshin".equals(arg)) {
                    if (sp.getPersistentData().getBoolean("ArsenalZeroOneActive")) {
                        Phase999ItemLogic.deactivateZeroOne(sl, sp);
                    }
                    if (kb != null) sp.getInventory().setItem(8, new ItemStack(kb));
                    sp.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    sp.teleportTo(sl, 0.5, 64.0, 0.5, 0.0f, 2.0f);
                } else {
                    if (kb != null) sp.getInventory().setItem(8, new ItemStack(kb));
                    sp.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    sp.teleportTo(sl, 0.5, 64.0, 0.5, 0.0f, 3.5f);
                    Phase999ItemLogic.triggerZeroOneHenshin(sl, sp);
                }
            }
            case "v63_z1_henshin" -> {
                Phase999ItemLogic.triggerZeroOneHenshin(sl, sp);
                LOG.info("QA_V63_Z1_HENSHIN tick={}", sl.getGameTime());
            }
            case "v63_z1_high_jump" -> {
                sp.setDeltaMovement(0.0, 1.10, 0.24);
                sp.hurtMarked = true;
                sp.setXRot(28.0f);
                LOG.info("QA_V63_Z1_HIGH_JUMP tick={}", sl.getGameTime());
            }
            case "v63_z1_kick" -> {
                Item kb = ArsenalRegistries.item("kamen_belt");
                if (kb != null) sp.getCooldowns().removeCooldown(kb);
                var spec = ArsenalCatalog.get("kamen_belt");
                boolean ok = spec != null && Phase999ItemLogic.triggerRiderKick(sl, sp, spec);
                LOG.info("QA_V63_Z1_KICK tick={} ok={} y={}", sl.getGameTime(), ok, sp.getY());
            }
            case "v63_highlights_stage" -> {
                prepareItemUsageStage(sl, sp, base, "psi_blades");
                sp.setItemSlot(EquipmentSlot.HEAD, new ItemStack(ArsenalRegistries.item("under_line")));
                ItemStack wingStack = new ItemStack(ArsenalRegistries.item("hi_nu_shield_wing"));
                cn.academy.port.arsenal.item.ArsenalGeoItem.cycleMode(wingStack, 2);
                sp.setItemSlot(EquipmentSlot.CHEST, wingStack);
                sp.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ArsenalRegistries.item("psi_blades")));
                sp.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ArsenalRegistries.item("frying_pan")));
                var targets = java.util.List.of(
                        new cn.academy.port.arsenal.compat.BioHumArsenalBridge.RadarTarget(
                                99801, "铁甲尸壳·中枢", 4, 0.85f, 0.40f, true, "charge", 0.5, 65.2, 5.2),
                        new cn.academy.port.arsenal.compat.BioHumArsenalBridge.RadarTarget(
                                99802, "侧翼尸壳·左", 2, 0.72f, 0.0f, false, "", -2.2, 65.1, 6.4),
                        new cn.academy.port.arsenal.compat.BioHumArsenalBridge.RadarTarget(
                                99803, "侧翼尸壳·右", 2, 0.90f, 0.0f, false, "", 3.2, 65.1, 6.4)
                );
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(sp,
                        new cn.academy.port.arsenal.ArsenalPayloads.RadarSync(targets));
                net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(sp,
                        new cn.academy.port.arsenal.ArsenalPayloads.ShieldSync(1560.0, 1800.0, 28, "hi_nu_shield_wing", 0));
                sp.teleportTo(sl, 0.5, 64.0, 0.5, 0.0f, 3.0f);
            }
            case "v63_highlights_fire" -> {
                Item wing = ArsenalRegistries.item("hi_nu_shield_wing");
                if (wing instanceof ArsenalArmorItem aa) {
                    ItemStack worn = sp.getItemBySlot(EquipmentSlot.CHEST);
                    aa.triggerActiveExosuitSkill(sl, sp, worn);
                }
            }
            default -> {}
        }
    }

    private static void handleV64Showcase(ServerLevel sl, ServerPlayer sp, BlockPos base, String arg) {
        switch (arg) {
            case "v64_stage_standard", "v64_stage_long_z", "v64_stage_fast", "v64_stage_wall" -> {
                sp.closeContainer();
                sp.stopRiding();
                sl.setDayTime(2500L);
                sl.setWeatherParameters(6000, 0, false, false);
                sl.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
                sp.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                sp.removeAllEffects();
                sp.setShiftKeyDown(false);
                sp.setSprinting(false);
                sp.getAbilities().flying = false;
                sp.onUpdateAbilities();
                sp.setDeltaMovement(Vec3.ZERO);
                sp.getInventory().clearContent();
                for (EquipmentSlot slot : EquipmentSlot.values()) sp.setItemSlot(slot, ItemStack.EMPTY);
                Item kb = ArsenalRegistries.item("kamen_belt");
                if (kb != null) sp.getCooldowns().removeCooldown(kb);
                cn.academy.port.arsenal.ArsenalSoundChoreographer.clearPlayer(sp.getUUID());

                for (int dx = -18; dx <= 18; dx++) {
                    for (int dz = -8; dz <= 32; dz++) {
                        boolean accent = (Math.abs(dx) % 4 == 0) || (Math.abs(dz) % 4 == 0);
                        setBlockIfChanged(sl, base.offset(dx, -1, dz),
                                (accent ? Blocks.POLISHED_DEEPSLATE : Blocks.SMOOTH_QUARTZ).defaultBlockState());
                        for (int dy = 0; dy <= 22; dy++) {
                            setBlockIfChanged(sl, base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                        }
                    }
                }
                var arenaBox = new net.minecraft.world.phys.AABB(base).inflate(52.0);
                for (var ent : sl.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, arenaBox, e -> e != sp)) {
                    ent.discard();
                }

                if ("v64_stage_wall".equals(arg)) {
                    for (int wx = -5; wx <= 5; wx++) {
                        for (int wy = 0; wy <= 6; wy++) {
                            boolean trim = (Math.abs(wx) == 5) || (wy == 6) || (wy == 0);
                            var blk = (trim ? Blocks.POLISHED_DEEPSLATE : Blocks.QUARTZ_BRICKS).defaultBlockState();
                            setBlockIfChanged(sl, base.offset(wx, wy, 9), blk);
                            setBlockIfChanged(sl, base.offset(wx, wy, 10), Blocks.POLISHED_DEEPSLATE.defaultBlockState());
                        }
                    }
                    spawnToughTargetHusk(sl, new Vec3(0.5, 64.0, 7.8), 180f, 11500.0f);
                    spawnToughTargetHusk(sl, new Vec3(-2.5, 64.0, 8.0), 180f, 16000.0f);
                    spawnToughTargetHusk(sl, new Vec3(3.5, 64.0, 8.0), 180f, 16000.0f);
                } else if ("v64_stage_long_z".equals(arg)) {
                    spawnToughTargetHusk(sl, new Vec3(0.5, 64.0, 14.1), 180f, 11500.0f);
                    spawnToughTargetHusk(sl, new Vec3(-2.8, 64.0, 15.2), 180f, 16000.0f);
                    spawnToughTargetHusk(sl, new Vec3(3.8, 64.0, 15.2), 180f, 16000.0f);
                } else if ("v64_stage_fast".equals(arg)) {
                    spawnToughTargetHusk(sl, new Vec3(0.5, 64.0, 8.8), 180f, 11500.0f);
                    spawnToughTargetHusk(sl, new Vec3(-2.4, 64.0, 9.8), 180f, 16000.0f);
                    spawnToughTargetHusk(sl, new Vec3(3.4, 64.0, 9.8), 180f, 16000.0f);
                } else {
                    spawnToughTargetHusk(sl, new Vec3(0.5, 64.0, 8.2), 180f, 11500.0f);
                    spawnToughTargetHusk(sl, new Vec3(-2.4, 64.0, 9.4), 180f, 16000.0f);
                    spawnToughTargetHusk(sl, new Vec3(3.4, 64.0, 9.4), 180f, 16000.0f);
                }

                if (kb != null) sp.getInventory().setItem(8, new ItemStack(kb));
                sp.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                float initPitch = "v64_stage_long_z".equals(arg) ? 2.2f : 3.4f;
                sp.teleportTo(sl, 0.5, 64.0, 0.5, 0.0f, initPitch);
                Phase999ItemLogic.triggerZeroOneHenshin(sl, sp);
            }
            case "v64_spawn_barrage" -> {
                double tz = 8.2;
                var nearest = sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(22.0), e -> e != sp)
                        .stream()
                        .min(java.util.Comparator.comparingDouble(e -> Math.abs(e.getX() - 0.5)))
                        .orElse(null);
                if (nearest != null) tz = nearest.getZ();
                for (int i = -2; i <= 2; i++) {
                    var arrow = new net.minecraft.world.entity.projectile.SpectralArrow(
                            sl, 0.5 + i * 0.85, 66.2 + (Math.abs(i) % 2) * 0.45, tz + 3.2,
                            new ItemStack(net.minecraft.world.item.Items.SPECTRAL_ARROW), null);
                    arrow.setNoGravity(true);
                    arrow.setGlowingTag(true);
                    arrow.setDeltaMovement(-i * 0.04, -0.02, -0.48);
                    sl.addFreshEntity(arrow);
                }
            }
            case "v64_kick_std" -> {
                Item kb = ArsenalRegistries.item("kamen_belt");
                if (kb != null) sp.getCooldowns().removeCooldown(kb);
                var spec = ArsenalCatalog.get("kamen_belt");
                boolean ok = spec != null && Phase999ItemLogic.triggerRiderKick(sl, sp, spec, false);
                LOG.info("QA_V64_KICK_STD tick={} ok={} y={}", sl.getGameTime(), ok, sp.getY());
            }
            case "v64_kick_fast" -> {
                Item kb = ArsenalRegistries.item("kamen_belt");
                if (kb != null) sp.getCooldowns().removeCooldown(kb);
                var spec = ArsenalCatalog.get("kamen_belt");
                sp.setSprinting(true);
                boolean ok = spec != null && Phase999ItemLogic.triggerRiderKick(sl, sp, spec, true);
                LOG.info("QA_V64_KICK_FAST tick={} ok={} y={}", sl.getGameTime(), ok, sp.getY());
            }
            default -> {}
        }
    }

    private static void handleO5Showcase(ServerLevel sl, ServerPlayer sp, BlockPos base, String arg) {
        if ("o5_stage".equals(arg) || "o5_hit_prepare".equals(arg)) {
            sp.closeContainer();
            sp.stopRiding();
            sl.setDayTime(2500L);
            sl.setWeatherParameters(6000, 0, false, false);
            sl.getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
            sp.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            sp.removeAllEffects();
            sp.setShiftKeyDown(false);
            sp.setSprinting(false);
            sp.getAbilities().flying = false;
            sp.onUpdateAbilities();
            sp.setDeltaMovement(Vec3.ZERO);
            sp.getInventory().clearContent();
            for (EquipmentSlot slot : EquipmentSlot.values()) sp.setItemSlot(slot, ItemStack.EMPTY);
            for (int dx = -18; dx <= 18; dx++) {
                for (int dz = -12; dz <= 20; dz++) {
                    boolean accent = (Math.abs(dx) % 4 == 0) || (Math.abs(dz) % 4 == 0);
                    var floor = accent ? Blocks.POLISHED_BLACKSTONE : Blocks.SMOOTH_QUARTZ;
                    setBlockIfChanged(sl, base.offset(dx, -1, dz), floor.defaultBlockState());
                    for (int dy = 0; dy <= 18; dy++) {
                        setBlockIfChanged(sl, base.offset(dx, dy, dz), Blocks.AIR.defaultBlockState());
                    }
                }
            }
            for (var entity : sl.getEntitiesOfClass(net.minecraft.world.entity.Entity.class,
                    new net.minecraft.world.phys.AABB(base).inflate(50.0), e -> e != sp)) {
                entity.discard();
            }
            cn.academy.port.city.defense.armor.DefenseArmor.equip(sp, true);
            cn.academy.port.city.defense.armor.DefenseArmor.syncPlayerO5ArmorState(sp);
            sp.getPersistentData().remove(cn.academy.port.city.defense.armor.DefenseArmor.NBT_PLAYER_O5_HITS);
            sp.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            sp.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
            sp.teleportTo(sl, 0.5, 64.0, -1.5, 0.0f, 5.0f);
            LOG.info("QA_O5_STAGE scale={} full={}", sp.getScale(),
                    cn.academy.port.city.defense.armor.DefenseArmor.full(sp, true));
            return;
        }
        if (arg.startsWith("o5_hit:")) {
            int ordinal = Math.max(1, Math.min(50, Integer.parseInt(arg.substring("o5_hit:".length()))));
            if (!cn.academy.port.city.defense.armor.DefenseArmor.full(sp, true)) {
                cn.academy.port.city.defense.armor.DefenseArmor.equip(sp, true);
                cn.academy.port.city.defense.armor.DefenseArmor.syncPlayerO5ArmorState(sp);
            }
            sp.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            var oldTargets = sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(24.0),
                    e -> e.getTags().contains("o5_target") || e.getTags().contains("o5_drop"));
            for (var old : oldTargets) old.discard();
            var target = EntityType.HUSK.create(sl);
            if (target == null) throw new IllegalStateException("Cannot create Husk target");
            target.setNoAi(true);
            target.setPersistenceRequired();
            target.addTag("o5_target");
            var maxHealth = target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
            if (maxHealth != null) maxHealth.setBaseValue(10_000_000.0);
            target.setHealth(10_000_000.0f);
            target.moveTo(0.5, 64.0, 4.6, 180.0f, 0.0f);
            sl.addFreshEntity(target);
            sp.getPersistentData().putLong(
                    cn.academy.port.city.defense.armor.DefenseArmor.NBT_PLAYER_O5_HITS, ordinal - 1L);
            sp.resetAttackStrengthTicker();
            target.invulnerableTime = 0;
            sp.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
            float before = target.getHealth();
            sp.attack(target);
            sp.swing(InteractionHand.MAIN_HAND, true);
            LOG.info("QA_O5_HIT ordinal={} before={} after={} removed={} hits={}",
                    ordinal, before, target.getHealth(), target.isRemoved(),
                    cn.academy.port.city.defense.armor.DefenseArmor.playerConfirmedHits(sp));
            return;
        }
        if ("o5_drop".equals(arg)) {
            for (var old : sl.getEntitiesOfClass(LivingEntity.class, sp.getBoundingBox().inflate(40.0),
                    e -> e.getTags().contains("o5_target") || e.getTags().contains("o5_drop"))) {
                old.discard();
            }
            long expires = sl.getGameTime() + 6000L;
            double[] xs = {-7.0, 0.5, 8.0, -3.5, 4.5};
            double[] zs = {4.5, 5.8, 4.5, 1.2, 1.2};
            for (int i = 0; i < 5; i++) {
                var guard = cn.academy.port.city.defense.CityDefenseContent.O5.get().create(sl);
                if (guard == null) throw new IllegalStateException("Cannot create O5 operative");
                guard.addTag("o5_drop");
                guard.prepareDrop(null, i, expires, new Vec3(xs[i], 64.0, zs[i]), 12.0 + i * 1.8);
                sl.addFreshEntity(guard);
            }
            LOG.info("QA_O5_DROP count=5");
            return;
        }
        if ("o5_drop_check".equals(arg)) {
            var guards = sl.getEntitiesOfClass(
                    cn.academy.port.city.defense.O5OperativeEntity.class,
                    sp.getBoundingBox().inflate(40.0), e -> e.getTags().contains("o5_drop"));
            int landed = 0;
            for (var guard : guards) {
                if (!guard.descending()) landed++;
                LOG.info("QA_O5_DROP_STATE y={} descending={} height={} armored={}",
                        guard.getY(), guard.descending(), guard.getBbHeight(), guard.armored());
            }
            if (guards.size() != 5 || landed != 5) {
                throw new IllegalStateException("Expected five landed O5 operatives, got "
                        + landed + "/" + guards.size());
            }
            return;
        }
        throw new IllegalArgumentException("Unknown O5 showcase command: " + arg);
    }

    private static void setBlockIfChanged(ServerLevel sl, BlockPos pos, net.minecraft.world.level.block.state.BlockState desired) {
        if (!sl.getBlockState(pos).equals(desired)) {
            sl.setBlock(pos, desired, 3);
        }
    }

    private static void spawnToughTargetHusk(ServerLevel sl, Vec3 pos, float yaw, float hp) {
        var husk = EntityType.HUSK.create(sl);
        if (husk == null) return;
        husk.setNoAi(true);
        husk.setPersistenceRequired();
        var attr = husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
        if (attr != null) attr.setBaseValue(hp);
        husk.setHealth(hp);
        husk.setItemSlot(EquipmentSlot.CHEST, new ItemStack(net.minecraft.world.item.Items.IRON_CHESTPLATE));
        husk.moveTo(pos.x, pos.y, pos.z, yaw, 0.0f);
        sl.addFreshEntity(husk);
    }

    private static void spawnTargetHusk(ServerLevel sl, Vec3 pos, float yaw) {
        var husk = EntityType.HUSK.create(sl);
        if (husk == null) return;
        husk.setNoAi(true);
        husk.setPersistenceRequired();
        var attr = husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
        if (attr != null) attr.setBaseValue(400.0);
        husk.setHealth(400.0f);
        husk.setItemSlot(EquipmentSlot.CHEST, new ItemStack(net.minecraft.world.item.Items.IRON_CHESTPLATE));
        husk.moveTo(pos.x, pos.y, pos.z, yaw, 0.0f);
        sl.addFreshEntity(husk);
    }
}
