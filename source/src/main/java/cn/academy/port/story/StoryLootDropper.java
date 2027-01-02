package cn.academy.port.story;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Dual-insurance story loot drop:
 * 1) Spawns a glowing, invulnerable, owner-locked ItemEntity with particle pillar & chime;
 * 2) Automatically recovers the item into the owner's inventory (or persistent mailbox if full)
 *    if the entity falls into the void, is removed, or the player leaves the area.
 */
@EventBusSubscriber(modid = "academy")
public final class StoryLootDropper {
    public static final String MAILBOX_KEY = "academy:story_mailbox";
    public static final String LOOT_OWNER_TAG = "academy:story_loot_owner";
    private static final double AUTO_RECOVER_DIST_SQR = 48.0 * 48.0;
    private static final long AUTO_RECOVER_TICKS = 400L;

    private record TrackedLoot(UUID entityId, UUID ownerId, ItemStack stack, ResourceKey<Level> dimension,
                               Vec3 origin, long spawnTick) {}

    private static final Map<UUID, TrackedLoot> TRACKED = new ConcurrentHashMap<>();

    private StoryLootDropper() {}

    public static List<ItemEntity> dropGuaranteed(ServerLevel level, Vec3 pos, ServerPlayer owner, List<ItemStack> stacks) {
        List<ItemEntity> spawned = new ArrayList<>();
        if (level == null || pos == null || owner == null || stacks == null || stacks.isEmpty()) return spawned;
        level.sendParticles(ParticleTypes.END_ROD, pos.x, pos.y + 0.6, pos.z, 28, 0.45, 0.85, 0.45, 0.04);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.x, pos.y + 0.5, pos.z, 24, 0.55, 0.65, 0.55, 0.06);
        level.playSound(null, pos.x, pos.y, pos.z, SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.85f, 1.35f);

        long now = level.getGameTime();
        for (int i = 0; i < stacks.size(); i++) {
            ItemStack raw = stacks.get(i);
            if (raw == null || raw.isEmpty()) continue;
            ItemStack stack = raw.copy();
            double angle = (Math.PI * 2.0 * i) / Math.max(1, stacks.size());
            double ox = Math.cos(angle) * 0.45;
            double oz = Math.sin(angle) * 0.45;
            ItemEntity entity = new ItemEntity(level, pos.x + ox, pos.y + 0.45, pos.z + oz, stack);
            entity.setDeltaMovement(ox * 0.12, 0.28, oz * 0.12);
            entity.setGlowingTag(true);
            entity.setInvulnerable(true);
            entity.setUnlimitedLifetime();
            entity.setTarget(owner.getUUID());
            entity.setPickUpDelay(10);
            entity.getPersistentData().putUUID(LOOT_OWNER_TAG, owner.getUUID());
            if (level.addFreshEntity(entity)) {
                TRACKED.put(entity.getUUID(), new TrackedLoot(entity.getUUID(), owner.getUUID(), stack.copy(),
                        level.dimension(), pos, now));
                spawned.add(entity);
            } else {
                deliverDirect(owner, stack);
            }
        }
        return spawned;
    }

    public static void deliverDirect(ServerPlayer player, ItemStack stack) {
        if (player == null || stack == null || stack.isEmpty()) return;
        ItemStack copy = stack.copy();
        if (!player.isAlive()) {
            storeInMailbox(player, copy);
            return;
        }
        if (player.getInventory().add(copy) && copy.isEmpty()) {
            player.getInventory().setChanged();
            player.sendSystemMessage(Component.translatable("academy.story.loot.recovered", stack.getHoverName())
                    .withStyle(ChatFormatting.AQUA));
            return;
        }
        if (!copy.isEmpty()) {
            storeInMailbox(player, copy);
            player.sendSystemMessage(Component.translatable("academy.story.loot.mailbox", copy.getHoverName())
                    .withStyle(ChatFormatting.GOLD));
        }
    }

    public static void storeInMailbox(ServerPlayer player, ItemStack stack) {
        if (player == null || stack == null || stack.isEmpty()) return;
        ListTag list = player.getPersistentData().getList(MAILBOX_KEY, Tag.TAG_COMPOUND);
        Tag encoded = stack.saveOptional(player.registryAccess());
        if (encoded instanceof CompoundTag itemTag && !itemTag.isEmpty()) {
            list.add(itemTag);
            player.getPersistentData().put(MAILBOX_KEY, list);
        }
    }

    public static int mailboxCount(ServerPlayer player) {
        if (player == null) return 0;
        return player.getPersistentData().getList(MAILBOX_KEY, Tag.TAG_COMPOUND).size();
    }

    public static int claimMailbox(ServerPlayer player) {
        if (player == null) return 0;
        ListTag list = player.getPersistentData().getList(MAILBOX_KEY, Tag.TAG_COMPOUND);
        if (list.isEmpty()) return 0;
        ListTag remaining = new ListTag();
        int claimed = 0;
        for (int i = 0; i < list.size(); i++) {
            ItemStack stack = ItemStack.parseOptional(player.registryAccess(), list.getCompound(i));
            if (stack.isEmpty()) continue;
            if (player.getInventory().add(stack) && stack.isEmpty()) {
                claimed++;
            } else if (!stack.isEmpty()) {
                Tag re = stack.saveOptional(player.registryAccess());
                if (re instanceof CompoundTag ct) remaining.add(ct);
            }
        }
        if (remaining.isEmpty()) player.getPersistentData().remove(MAILBOX_KEY);
        else player.getPersistentData().put(MAILBOX_KEY, remaining);
        if (claimed > 0) {
            player.getInventory().setChanged();
            player.sendSystemMessage(Component.translatable("academy.story.loot.mailbox_claimed", claimed)
                    .withStyle(ChatFormatting.GREEN));
        }
        return claimed;
    }

    /** Immediate check used both by periodic server ticks and deterministic GameTests. */
    public static void checkFailsafe(MinecraftServer server) {
        if (server == null || TRACKED.isEmpty()) return;
        Iterator<Map.Entry<UUID, TrackedLoot>> it = TRACKED.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, TrackedLoot> entry = it.next();
            TrackedLoot loot = entry.getValue();
            ServerLevel level = server.getLevel(loot.dimension());
            ServerPlayer owner = server.getPlayerList().getPlayer(loot.ownerId());
            if (level == null) {
                if (owner != null) {
                    deliverDirect(owner, loot.stack());
                    it.remove();
                }
                continue;
            }
            Entity raw = level.getEntity(loot.entityId());
            boolean missingOrVoid = !(raw instanceof ItemEntity item) || !item.isAlive() || item.isRemoved()
                    || item.getItem().isEmpty() || item.getY() < level.getMinBuildHeight() + 2;
            boolean ownerLeft = owner != null && (owner.serverLevel() != level
                    || owner.position().distanceToSqr(raw != null ? raw.position() : loot.origin()) > AUTO_RECOVER_DIST_SQR);
            boolean timedOut = level.getGameTime() - loot.spawnTick() >= AUTO_RECOVER_TICKS;
            if (missingOrVoid || ownerLeft || timedOut) {
                if (owner != null) {
                    if (raw instanceof ItemEntity item && !item.isRemoved()) item.discard();
                    deliverDirect(owner, loot.stack());
                    it.remove();
                }
            }
        }
    }

    public static int trackedCount() {
        return TRACKED.size();
    }

    @SubscribeEvent
    public static void onPickup(ItemEntityPickupEvent.Post event) {
        TRACKED.remove(event.getItemEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server.getTickCount() % 20 == 0) checkFailsafe(server);
    }

    @SubscribeEvent
    public static void onClone(PlayerEvent.Clone event) {
        if (event.getOriginal() instanceof ServerPlayer old && event.getEntity() instanceof ServerPlayer replacement
                && old.getPersistentData().contains(MAILBOX_KEY)) {
            replacement.getPersistentData().put(MAILBOX_KEY, old.getPersistentData().get(MAILBOX_KEY).copy());
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        TRACKED.clear();
    }
}
