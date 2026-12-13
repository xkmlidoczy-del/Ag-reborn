package cn.academy.port.arsenal.client;

import cn.academy.port.arsenal.ArsenalPayloads;
import cn.academy.port.arsenal.ArsenalRegistries;
import cn.academy.port.arsenal.ArsenalRenderBridge;
import cn.academy.port.arsenal.entity.ArsenalEntities;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Client-only MOD bus subscriber for Arsenal-999.
 * Note: Entity renderer registrations and BlockEntity renderer registrations are kept in separate
 * {@code @SubscribeEvent} methods so {@code EntityRendererRegistrationRegressionTest} ASM scanning succeeds cleanly.
 */
@EventBusSubscriber(modid = "academy", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ArsenalClientInit {
    static {
        installBridges();
    }

    private ArsenalClientInit() {}

    private static void installBridges() {
        ArsenalRenderBridge.ITEM_RENDERER = (item, consumer) ->
                consumer.accept(ArsenalItemRenderers.createItemProvider(item));
        ArsenalRenderBridge.ARMOR_RENDERER = (item, consumer) ->
                consumer.accept(ArsenalItemRenderers.createArmorProvider(item));
        ArsenalPayloads.CLIENT_VFX_HANDLER = ArsenalWorldVfxRenderer::enqueue;
        ArsenalPayloads.CLIENT_RADAR_HANDLER = UnderLineHudOverlay::updateRadar;
        ArsenalPayloads.CLIENT_SHIELD_HANDLER = UnderLineHudOverlay::updateShield;
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        installBridges();
        NeoForge.EVENT_BUS.addListener(ArsenalWorldVfxRenderer::onRenderLevelStage);
        NeoForge.EVENT_BUS.addListener(UnderLineHudOverlay::onRenderGui);
    }

    @SubscribeEvent
    public static void registerEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(ArsenalEntities.PROJECTILE.get(), ArsenalEntityRenderers.ProjectileRenderer::new);
        event.registerEntityRenderer(ArsenalEntities.FIELD.get(), ArsenalEntityRenderers.FieldRenderer::new);
        event.registerEntityRenderer(ArsenalEntities.COMPANION.get(), ArsenalEntityRenderers.CompanionRenderer::new);
        event.registerEntityRenderer(ArsenalEntities.GRAPPLE.get(), ArsenalEntityRenderers.GrappleRenderer::new);
    }

    @SubscribeEvent
    public static void registerBlockEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ArsenalRegistries.FACILITY_BE.get(), ArsenalFacilityBlockRenderer::new);
    }

    @SubscribeEvent
    public static void registerMenuScreens(RegisterMenuScreensEvent event) {
        event.register(ArsenalRegistries.STATION_MENU.get(), ArsenalScreens.StationScreen::new);
        event.register(ArsenalRegistries.SPATIAL_MENU.get(), ArsenalScreens.SpatialScreen::new);
    }
}
