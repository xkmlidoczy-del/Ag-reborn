package cn.academy.port.city.defense.armor;

import cn.academy.port.client.city.o5.SetArmorRenderer;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import software.bernie.geckolib.animatable.GeoItem;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.util.GeckoLibUtil;

/** 一套装甲的四个部位共用同一个 geo 模型（assets/mcarmor/geo/item/armor/<setName>.geo.json），
 *  GeckoLib 会按槽位只显示对应的骨骼（armorHead / armorBody / ...）。 */
public class DefenseArmorItem extends ArmorItem implements GeoItem {
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private final String setName;
    public boolean isO5() { return setName.equals("black_gold"); }

    public DefenseArmorItem(Holder<ArmorMaterial> material, Type type, Properties props, String setName) {
        super(material, type, props);
        this.setName = setName;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);
        if (isO5()) {
            tooltip.add(Component.literal("O5 特遣全套机制（单件仅作轻量装甲外壳）").withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.literal("· 穿齐四件：免疫非虚空//kill伤害、完全抗击退与受保护容量").withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.literal("· 空手近战：命中递增至 1!..49! 阶乘伤害，第50击抹除目标").withStyle(ChatFormatting.GRAY));
        } else {
            tooltip.add(Component.literal("P-01 警备队制式重甲：下界合金级基础防护，无 O5 力场").withStyle(ChatFormatting.AQUA));
        }
    }

    @Override
    public void createGeoRenderer(Consumer<GeoRenderProvider> consumer) {
        SetArmorRenderer.provide(setName, consumer);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) { /* 静态模型，无动画 */ }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() { return this.cache; }
}
