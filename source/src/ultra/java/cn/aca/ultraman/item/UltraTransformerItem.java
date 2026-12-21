package cn.aca.ultraman.item;

import cn.aca.ultraman.attachment.UltraAttachments;
import cn.aca.ultraman.core.UltraHeroRegistry;
import cn.aca.ultraman.core.UltraHeroSpec;
import cn.aca.ultraman.core.UltraTransformManager;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.level.Level;

import java.util.List;

/**
 * 历代奥特曼 3D 变身器物品（V15.0）：
 * - 右键触发零镜头接管的 3D 机械展开演出并自动根据环境开阔度巨大化（室外 4.4x~5.2x / 室内智能等身防卡死）；
 * - 贝利亚终极战斗仪（giga_battlenizer）忠实还原圆谷设定，兼具变身媒介与高伤雷布朗多近战长戟属性。
 */
public class UltraTransformerItem extends Item {
    private final String heroId;

    public UltraTransformerItem(String heroId, Properties properties) {
        super(configureProperties(heroId, properties));
        this.heroId = heroId;
    }

    private static Properties configureProperties(String heroId, Properties base) {
        Properties props = base.stacksTo(1);
        if ("belial".equals(heroId)) {
            ItemAttributeModifiers battlenizerStats = ItemAttributeModifiers.builder()
                    .add(Attributes.ATTACK_DAMAGE,
                            new AttributeModifier(BASE_ATTACK_DAMAGE_ID, 10.0, AttributeModifier.Operation.ADD_VALUE),
                            EquipmentSlotGroup.MAINHAND)
                    .add(Attributes.ATTACK_SPEED,
                            new AttributeModifier(BASE_ATTACK_SPEED_ID, -2.4, AttributeModifier.Operation.ADD_VALUE),
                            EquipmentSlotGroup.MAINHAND)
                    .build();
            props = props.attributes(battlenizerStats);
        }
        return props;
    }

    public String heroId() {
        return heroId;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        UltraHeroSpec spec = UltraHeroRegistry.get(heroId);
        if (level.isClientSide && spec != null) {
            var state = player.getData(UltraAttachments.PLAYER_STATE);
            if (state.isTransformed() && state.heroId().equals(heroId) && !player.isShiftKeyDown()) {
                ClientBridge.openFormWheel();
            } else {
                ClientBridge.trigger(spec.transformerId());
            }
        }
        if (!level.isClientSide && player instanceof ServerPlayer sp) {
            var state = sp.getData(UltraAttachments.PLAYER_STATE);
            if (state.isTransformed() && state.heroId().equals(heroId)) {
                if (sp.isShiftKeyDown()) {
                    UltraTransformManager.detransform(sp, false);
                }
            } else {
                UltraTransformManager.transformWithAutoGiant(sp, heroId, "", true);
            }
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext ctx, List<Component> tooltip, TooltipFlag flag) {
        UltraHeroSpec spec = UltraHeroRegistry.get(heroId);
        if (spec != null) {
            tooltip.add(Component.literal("对应战士：" + spec.zhName() + " (" + spec.era() + ")").withStyle(ChatFormatting.AQUA));
            var defForm = spec.defaultForm();
            tooltip.add(Component.literal("必杀光线 [G]：" + defForm.beam().zhName() + " | 专属绝技 [C]：" + defForm.special().zhName())
                    .withStyle(ChatFormatting.GOLD));
            if ("belial".equals(heroId)) {
                tooltip.add(Component.literal("百体怪兽战戟：兼具变身媒介与近战暗雷长戟武器").withStyle(ChatFormatting.RED));
            }
            tooltip.add(Component.literal("右键：自适应巨大化变身 / 打开形态图谱 | 潜行右键：解除变身 | [R] 跨宇宙超级红球").withStyle(ChatFormatting.GRAY));
        }
    }

    private static final class ClientBridge {
        static void trigger(String deviceId) {
            cn.aca.ultraman.client.render.ClientTransformerAnimManager.trigger(deviceId);
        }

        static void openFormWheel() {
            net.minecraft.client.Minecraft.getInstance().setScreen(new cn.aca.ultraman.client.UltraFormWheelScreen());
        }
    }
}
