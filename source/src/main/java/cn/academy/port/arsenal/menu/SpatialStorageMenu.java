package cn.academy.port.arsenal.menu;

import cn.academy.port.arsenal.ArsenalRegistries;
import cn.academy.port.arsenal.PlayerArsenalData;
import net.minecraft.core.NonNullList;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * 54-slot paged quantum/dimensional storage menu for Spatial Case (4 pages x 54 = 216 slots),
 * Dimension Pocket (54 slots, rawPage=0), and Gate of Babylon Golden Treasury (54 slots, rawPage=1).
 */
public class SpatialStorageMenu extends AbstractContainerMenu {
    public final boolean isSpatialCase;
    public final boolean isBabylonVault;
    public final int page;
    private final SimpleContainer pageContainer = new SimpleContainer(54);
    private final Player owner;

    public SpatialStorageMenu(int containerId, Inventory playerInv, FriendlyByteBuf extra) {
        this(containerId, playerInv, extra.readBoolean(), extra.readVarInt());
    }

    public SpatialStorageMenu(int containerId, Inventory playerInv, boolean isSpatialCase, int rawPage) {
        super(ArsenalRegistries.SPATIAL_MENU.get(), containerId);
        this.isSpatialCase = isSpatialCase;
        this.isBabylonVault = !isSpatialCase && rawPage == 1;
        this.page = isSpatialCase ? Math.max(0, Math.min(3, rawPage)) : 0;
        this.owner = playerInv.player;

        if (!owner.level().isClientSide) {
            var data = PlayerArsenalData.get(owner);
            NonNullList<ItemStack> backing = resolveBacking(data);
            int offset = this.page * 54;
            for (int i = 0; i < 54; i++) {
                pageContainer.setItem(i, backing.get(offset + i).copy());
            }
            pageContainer.addListener(container -> {
                for (int i = 0; i < 54; i++) {
                    backing.set(offset + i, container.getItem(i).copy());
                }
                PlayerArsenalData.saveToPlayer(owner);
            });
        }

        for (int row = 0; row < 6; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(pageContainer, col + row * 9, 8 + col * 18, 18 + row * 18));
            }
        }

        int invY = 140;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(playerInv, col + row * 9 + 9, 8 + col * 18, invY + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(playerInv, col, 8 + col * 18, invY + 58));
        }
    }

    private NonNullList<ItemStack> resolveBacking(PlayerArsenalData data) {
        if (isSpatialCase) return data.spatialCase;
        if (isBabylonVault) return data.babylonVault;
        return data.dimensionPocket;
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        if (!player.level().isClientSide) {
            var data = PlayerArsenalData.get(player);
            NonNullList<ItemStack> backing = resolveBacking(data);
            int offset = this.page * 54;
            for (int i = 0; i < 54; i++) {
                backing.set(offset + i, pageContainer.getItem(i).copy());
            }
            PlayerArsenalData.saveToPlayer(player);
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack raw = slot.getItem();
            result = raw.copy();
            if (index < 54) {
                if (!moveItemStackTo(raw, 54, slots.size(), true)) return ItemStack.EMPTY;
            } else if (!moveItemStackTo(raw, 0, 54, false)) {
                return ItemStack.EMPTY;
            }
            if (raw.isEmpty()) slot.set(ItemStack.EMPTY);
            else slot.setChanged();
        }
        return result;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.isAlive();
    }
}
