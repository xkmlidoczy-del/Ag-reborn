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
                default -> {}
            }
        }).join();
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
