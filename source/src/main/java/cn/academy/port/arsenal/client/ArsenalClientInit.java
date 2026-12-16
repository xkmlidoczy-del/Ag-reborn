package cn.academy.port.arsenal.client;

import cn.academy.port.arsenal.ArsenalPayloads;
import cn.academy.port.arsenal.ArsenalRegistries;
import cn.academy.port.arsenal.ArsenalRenderBridge;
import cn.academy.port.arsenal.entity.ArsenalEntities;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Client-only MOD bus subscriber for Arsenal-999.
 * Note: Entity renderer registrations and BlockEntity renderer registrations are kept in separate
 * {@code @SubscribeEvent} methods so {@code EntityRendererRegistrationRegressionTest} ASM scanning succeeds cleanly.
 */
@SuppressWarnings("removal")
@EventBusSubscriber(modid = "academy", bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ArsenalClientInit {
    public static final KeyMapping KEY_EXOSUIT_SKILL = new KeyMapping(
            "key.academy.arsenal_exosuit",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_V,
            "key.categories.academy"
    );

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
        ArsenalPayloads.CLIENT_RIDER_FORM_HANDLER = ZeroOneMorphRenderer::onSync;
        ArsenalPayloads.CLIENT_RIDER_KICK_HANDLER = ZeroOneMorphRenderer::onKickSync;
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        installBridges();
        NeoForge.EVENT_BUS.addListener(ArsenalWorldVfxRenderer::onRenderLevelStage);
        NeoForge.EVENT_BUS.addListener(UnderLineHudOverlay::onRenderGui);
        NeoForge.EVENT_BUS.addListener(ZeroOneMorphRenderer::onRenderPlayerPre);
        NeoForge.EVENT_BUS.addListener(ZeroOneMorphRenderer::onRenderPlayerPost);
        NeoForge.EVENT_BUS.addListener(ZeroOneMorphRenderer::onRenderHand);
        NeoForge.EVENT_BUS.addListener(ZeroOneMorphRenderer::onComputeCameraAngles);
        NeoForge.EVENT_BUS.addListener(ZeroOneMorphRenderer::onCalculateCameraDistance);
        NeoForge.EVENT_BUS.addListener(ZeroOneMorphRenderer::onComputeFov);
        NeoForge.EVENT_BUS.addListener(ArsenalHandPoseHandler::onRenderPlayerPre);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> {
            ArsenalWorldVfxRenderer.clearAll();
            UnderLineHudOverlay.clearAll();
            ZeroOneMorphRenderer.clearAll();
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            ZeroOneMorphRenderer.tickClient();
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || mc.screen != null) return;
            boolean forwardHeld = (mc.player.input != null && mc.player.input.up)
                    || mc.options.keyUp.isDown()
                    || mc.player.isSprinting();
            while (KEY_EXOSUIT_SKILL.consumeClick()) {
                PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(
                        BlockPos.ZERO, "exosuit_skill", forwardHeld ? "fast" : "", 0));
            }
            if (ZeroOneMorphRenderer.shouldSendLocalRecoveryCancel(mc)) {
                PacketDistributor.sendToServer(new ArsenalPayloads.StationAction(
                        BlockPos.ZERO, "rider_kick_cancel", "", 0));
            }
        });
    }

    @SubscribeEvent
    public static void registerKeyMappings(RegisterKeyMappingsEvent event) {
        event.register(KEY_EXOSUIT_SKILL);
    }

    @SubscribeEvent
    public static void registerShaders(net.neoforged.neoforge.client.event.RegisterShadersEvent event) {
        ArsenalPbrMaterials.registerShaders(event);
        ArsenalWorldVfxRenderer.registerShaders(event);
        ArsenalUiSdfRenderer.registerShaders(event);
    }

    @SubscribeEvent
    public static void registerReloadListeners(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) rm -> {
            ArsenalGlowingLayer.clearCache();
            ArsenalPbrMaterials.clearCache();
        });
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
