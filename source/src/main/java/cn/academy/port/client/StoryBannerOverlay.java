package cn.academy.port.client;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;

/**
 * Minimal cinematic chapter / relic acquisition banner using the optical light-rail
 * texture produced by @skins-ysm (`textures/gui/bossbar/story_banner.png`).
 * Smoothly fades in -> holds -> fades out without cluttering chat or combat view.
 */
@EventBusSubscriber(modid = "academy", value = Dist.CLIENT)
public final class StoryBannerOverlay {
    private static final ResourceLocation BANNER_TEX =
            ResourceLocation.fromNamespaceAndPath("academy", "textures/gui/bossbar/story_banner.png");
    private static final long FADE_IN_MS = 380L;
    private static final long HOLD_MS = 2800L;
    private static final long FADE_OUT_MS = 650L;
    private static final long TOTAL_MS = FADE_IN_MS + HOLD_MS + FADE_OUT_MS;

    private static String titleText = "";
    private static String subtitleText = "";
    private static int accentRgb = 0x2CE6FF;
    private static long shownAtMs;

    private StoryBannerOverlay() {}

    public static void show(String title, String subtitle, int rgb) {
        if (title == null || title.isBlank()) return;
        titleText = title;
        subtitleText = subtitle == null ? "" : subtitle;
        accentRgb = rgb & 0xFFFFFF;
        shownAtMs = System.currentTimeMillis();
    }

    public static void showFromTag(net.minecraft.nbt.CompoundTag tag) {
        if (tag == null) return;
        String title = tag.getString("title");
        String subtitle = tag.getString("subtitle");
        int rgb = tag.contains("rgb") ? tag.getInt("rgb") : 0x2CE6FF;
        show(title, subtitle, rgb);
    }

    public static boolean isActive() {
        return !titleText.isEmpty() && (System.currentTimeMillis() - shownAtMs) < TOTAL_MS;
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        titleText = "";
        subtitleText = "";
        shownAtMs = 0L;
    }

    @SubscribeEvent
    public static void onRender(RenderGuiLayerEvent.Post event) {
        if (!event.getName().equals(ResourceLocation.withDefaultNamespace("hotbar"))) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.options.hideGui || titleText.isEmpty()) return;

        long elapsed = System.currentTimeMillis() - shownAtMs;
        if (elapsed < 0 || elapsed >= TOTAL_MS) {
            titleText = "";
            return;
        }
        float alpha;
        if (elapsed < FADE_IN_MS) {
            alpha = (float) elapsed / FADE_IN_MS;
        } else if (elapsed < FADE_IN_MS + HOLD_MS) {
            alpha = 1.0f;
        } else {
            alpha = 1.0f - (float) (elapsed - FADE_IN_MS - HOLD_MS) / FADE_OUT_MS;
        }
        alpha = Mth.clamp(alpha, 0.0f, 1.0f);
        if (alpha <= 0.02f) return;

        GuiGraphics g = event.getGuiGraphics();
        Font font = mc.font;
        int sw = g.guiWidth();
        int sh = g.guiHeight();
        int bw = Math.min(sw <= 520 ? sw - 36 : sw - 24, sw <= 520 ? 260 : 300);
        int bh = 36;
        int bx = sw / 2 - bw / 2;
        // Position cleanly below BossBar zone (ends ~y=58 on narrow viewports) & above crosshair (sh/2)
        int by = Math.max(sw <= 520 ? 68 : 66, Math.min(sh / 2 - bh - 12, Math.round(sh * 0.30f)));

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.setColor(1.0f, 1.0f, 1.0f, alpha * 0.92f);
        g.blit(BANNER_TEX, bx, by, bw, bh, 0, 0, 512, 48, 512, 48);
        g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.disableBlend();

        int aByte = (Math.round(alpha * 255.0f) & 0xFF) << 24;
        int lineAlpha = (Math.round(alpha * 170.0f) & 0xFF) << 24;
        // Thin accent laser rules above/below text center
        int lineHalf = Math.round((bw * 0.34f) * (0.4f + 0.6f * alpha));
        g.fill(sw / 2 - lineHalf, by + 2, sw / 2 + lineHalf, by + 3, lineAlpha | accentRgb);
        g.fill(sw / 2 - lineHalf, by + bh - 3, sw / 2 + lineHalf, by + bh - 2, lineAlpha | accentRgb);

        int maxW = bw - 28;
        float titleScale = 1.05f;
        String shownTitle = font.plainSubstrByWidth(titleText, Math.max(60, Math.round(maxW / titleScale)));
        int tw = font.width(shownTitle);
        g.pose().pushPose();
        g.pose().translate(sw / 2.0f, by + (subtitleText.isEmpty() ? 13.0f : 5.0f), 0);
        g.pose().scale(titleScale, titleScale, 1.0f);
        g.drawString(font, shownTitle, -tw / 2, 0, aByte | 0xF4FAFC, true);
        g.pose().popPose();

        if (!subtitleText.isEmpty()) {
            float subScale = 0.80f;
            String shownSub = font.plainSubstrByWidth(subtitleText, Math.max(60, Math.round(maxW / subScale)));
            int stw = font.width(shownSub);
            g.pose().pushPose();
            g.pose().translate(sw / 2.0f, by + 19.0f, 0);
            g.pose().scale(subScale, subScale, 1.0f);
            g.drawString(font, shownSub, -stw / 2, 0, aByte | accentRgb, true);
            g.pose().popPose();
        }
    }
}
