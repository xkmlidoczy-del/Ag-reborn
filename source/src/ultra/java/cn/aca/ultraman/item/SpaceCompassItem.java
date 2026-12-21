package cn.aca.ultraman.item;

import cn.aca.ultraman.attachment.UltraAttachments;
import cn.aca.ultraman.client.SpaceMapScreen;
import cn.aca.ultraman.world.SpaceTravelManager;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

import java.util.List;

public class SpaceCompassItem extends Item {
    public SpaceCompassItem(Properties properties) {
        super(properties.stacksTo(1));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide) {
            openClientMap();
        } else {
            var state = player.getData(UltraAttachments.PLAYER_STATE);
            if (!state.isTransformed()) {
                player.displayClientMessage(Component.literal("§e提示：变身后仰角飞行穿云直上（Y≥460）即可无缝飞入深空轨道！"), true);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @OnlyIn(Dist.CLIENT)
    private static void openClientMap() {
        Minecraft.getInstance().setScreen(new SpaceMapScreen());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.literal("右键：打开深空星域航标图").withStyle(ChatFormatting.GOLD));
        tooltip.add(Component.literal("变身后飞升穿云至 Y≥460 无缝进入近地深空轨道").withStyle(ChatFormatting.GRAY));
        for (var p : SpaceTravelManager.PLANETS) {
            tooltip.add(Component.literal(" • " + p.zhName() + " (" + (int) p.beaconPos().x + ", " + (int) p.beaconPos().z + ")").withStyle(ChatFormatting.DARK_AQUA));
        }
    }
}
