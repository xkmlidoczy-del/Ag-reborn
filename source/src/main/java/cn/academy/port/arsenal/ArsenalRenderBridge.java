package cn.academy.port.arsenal;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.world.item.Item;
import software.bernie.geckolib.animatable.client.GeoRenderProvider;

/**
 * Cold-link safe indirection for GeckoLib item & armor renderers.
 * Contains zero references to net.minecraft.client.* or cn.academy.port.*.client.*.
 */
public final class ArsenalRenderBridge {
    public static BiConsumer<Item, Consumer<GeoRenderProvider>> ITEM_RENDERER = (item, consumer) -> {};
    public static BiConsumer<Item, Consumer<GeoRenderProvider>> ARMOR_RENDERER = (item, consumer) -> {};

    private ArsenalRenderBridge() {}
}
