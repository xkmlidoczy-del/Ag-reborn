package cn.academy.port.client;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.slf4j.Logger;

/** Closes stale DeathScreen if client player health becomes positive without a respawn packet. */
@EventBusSubscriber(modid = "academy", value = Dist.CLIENT)
public final class RespawnSoftlockClientGuard {
    private static final Logger LOGGER = LogUtils.getLogger();

    private RespawnSoftlockClientGuard() {}

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof DeathScreen && mc.player != null
                && mc.player.getHealth() > 0.0F && !mc.player.isDeadOrDying()) {
            LOGGER.warn("Closing stale DeathScreen because local player health recovered to {}",
                    mc.player.getHealth());
            mc.setScreen(null);
        }
    }
}
