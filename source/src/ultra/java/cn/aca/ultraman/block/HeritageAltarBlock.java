package cn.aca.ultraman.block;

import cn.aca.ultraman.attachment.UltraAttachments;
import cn.aca.ultraman.core.UltraHeroRegistry;
import cn.aca.ultraman.core.UltraHeroSpec;
import cn.aca.ultraman.network.UltraNetwork;
import cn.aca.ultraman.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import cn.aca.ultraman.registry.ModSounds;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

import java.util.List;

/**
 * 星球传承祭坛：右键解锁当前星球谱系未拥有的下一个奥特曼，并赠送对应变身器。
 * 生存模式消耗怪物掉落的「光之结晶」；创造模式免费一键传承。
 */
public class HeritageAltarBlock extends Block {
    private final String planetId;

    public HeritageAltarBlock(String planetId, Properties properties) {
        super(properties);
        this.planetId = planetId;
    }

    public String planetId() {
        return planetId;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            var pState = sp.getData(UltraAttachments.PLAYER_STATE);
            List<UltraHeroSpec> candidates = UltraHeroRegistry.all().stream()
                    .filter(h -> h.originPlanet().equals(planetId))
                    .toList();

            UltraHeroSpec nextHero = null;
            for (UltraHeroSpec spec : candidates) {
                if (!pState.isUnlocked(spec.id())) {
                    nextHero = spec;
                    break;
                }
            }

            if (nextHero == null) {
                sp.displayClientMessage(Component.literal("§a该星球谱系的奥特曼已全部传承完毕！"), true);
                return InteractionResult.SUCCESS;
            }

            if (!sp.isCreative()) {
                int crystalSlot = findLightCrystal(sp);
                if (crystalSlot < 0) {
                    sp.displayClientMessage(Component.literal("§e需要 1 枚「光之结晶」（击败怪兽掉落）才能激活祭坛传承 " + nextHero.zhName()), true);
                    return InteractionResult.SUCCESS;
                }
                sp.getInventory().getItem(crystalSlot).shrink(1);
            }

            pState.unlockHero(nextHero.id());
            ItemStack transformer = ModItems.getTransformerStack(nextHero.transformerId());
            if (!transformer.isEmpty() && !sp.getInventory().add(transformer)) {
                sp.drop(transformer, false);
            }
            level.playSound(null, pos, ModSounds.ALTAR_UNLOCK.get(), SoundSource.BLOCKS, 1.3f, 1.0f);
            sp.displayClientMessage(Component.literal("§6星之传承完成！已解锁【" + nextHero.zhName() + "】并获得变身器「" + nextHero.transformerZhName() + "」"), false);
            UltraNetwork.syncToTrackingAndSelf(sp);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static int findLightCrystal(ServerPlayer player) {
        var inv = player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            if (inv.getItem(i).is(ModItems.LIGHT_CRYSTAL.get())) {
                return i;
            }
        }
        return -1;
    }
}
