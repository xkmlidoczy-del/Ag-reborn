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
    private ArsenalShowcaseQa() {}

    public static void step(Minecraft mc, String arg) {
        var server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return;
        var uid = mc.player.getUUID();

        server.submit(() -> {
            ServerPlayer sp = server.getPlayerList().getPlayer(uid);
            if (sp == null) return;
            ServerLevel sl = sp.serverLevel();
            BlockPos base = new BlockPos(0, 64, 0);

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
                    sp.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
                    sp.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ArsenalRegistries.item("kamen_belt")));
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

                    // 1. Equip Zero-One Driver -> trigger WORN HOTKEY (exosuit_skill) against live Husk target!
                    sp.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
                    sp.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
                    sp.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
                    sp.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ArsenalRegistries.item("kamen_belt")));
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
                    sp.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
                    sp.setItemSlot(EquipmentSlot.LEGS, new ItemStack(ArsenalRegistries.item("kamen_belt")));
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
}
