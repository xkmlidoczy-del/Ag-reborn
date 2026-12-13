package cn.academy.port.arsenal.menu;

import cn.academy.port.arsenal.ArsenalRegistries;
import cn.academy.port.arsenal.block.ArsenalFacilityBlockEntity;
import cn.academy.port.arsenal.block.FacilityKind;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;

public class ArsenalStationMenu extends AbstractContainerMenu {
    public final BlockPos pos;
    public final FacilityKind stationKind;
    public final ContainerData data;

    public ArsenalStationMenu(int containerId, Inventory playerInv, FriendlyByteBuf extraData) {
        this(containerId, playerInv, extraData.readBlockPos(), FacilityKind.byId(extraData.readUtf(32)), new SimpleContainerData(5));
    }

    public ArsenalStationMenu(int containerId, Inventory playerInv, ArsenalFacilityBlockEntity be) {
        this(containerId, playerInv, be.getBlockPos(), be.kind(), be.dataAccess);
    }

    private ArsenalStationMenu(int containerId, Inventory playerInv, BlockPos pos, FacilityKind kind, ContainerData data) {
        super(ArsenalRegistries.STATION_MENU.get(), containerId);
        this.pos = pos;
        this.stationKind = kind;
        this.data = data;
        addDataSlots(data);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player player) {
        return player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64.0;
    }
}
