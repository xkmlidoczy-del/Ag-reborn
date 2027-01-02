package cn.academy.port.client;

import com.mojang.blaze3d.systems.RenderSystem;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;

/**
 * HUD V2.0 Optical Slanted BossBar & Single-Target Rail (pure client, zero server imports).
 * Uses the 18 4x-supersampled translucent silver-white slanted textures produced by @skins-ysm
 * under `assets/academy/textures/gui/bossbar/` to harmonize seamlessly with Ag's native CP bar.
 *
 * Also deduplicates paired story encounter + boss bars so only ONE sleek optical bar shows at once
 * (keeping vanilla Ender Dragon / Wither / Raid untouched).
 */
@EventBusSubscriber(modid = "academy", value = Dist.CLIENT)
public final class AcademyBossBarOverlay {
    private static final int DRAW_W = 256;
    private static final int DRAW_H = 24;
    private static final int TEX_W = 512;
    private static final int TEX_H = 48;
    // Track coordinates inside 512x48 texture -> scaled 1/2 to 256x24 logical (inset inside slanted rail)
    private static final int TRACK_X = 31;
    private static final int TRACK_Y = 13;
    private static final int TRACK_W = 213;
    private static final int TRACK_H = 6;
    private static final int SHIELD_X = 32;
    private static final int SHIELD_Y = 20;
    private static final int SHIELD_W = 195;
    private static final int SHIELD_H = 2;

    private static final ResourceLocation TRAIL_FILL = tex("trail_fill.png");
    private static final ResourceLocation SHIELD_FILL = tex("shield_fill.png");
    private static final ResourceLocation SWEEP_SHEEN = tex("sweep_sheen.png");
    private static final ResourceLocation TARGET_FRAME = tex("target_frame.png");
    private static final ResourceLocation TARGET_FILL = tex("target_fill.png");

    private enum Faction {
        SCIENCE("science", 0x2CE6FF),
        DARKSIDE("darkside", 0xFF9E2C),
        MAGIC("magic", 0xFFD466),
        CALAMITY("calamity", 0xFF3844);

        final ResourceLocation frame;
        final ResourceLocation fill;
        final ResourceLocation badge;
        final int accent;

        Faction(String id, int accent) {
            this.frame = tex("frame_" + id + ".png");
            this.fill = tex("fill_" + id + ".png");
            this.badge = tex("badge_" + id + ".png");
            this.accent = accent;
        }
    }

    private static final Map<UUID, Float> GHOST_PROGRESS = new HashMap<>();
    private static final Map<UUID, Long> LAST_UPDATE_MS = new HashMap<>();
    private static long lastStoryWaveSeenMs;

    private static UUID lastTargetId;
    private static float targetGhostHp = 1.0f;
    private static long lastTargetMs;

    private AcademyBossBarOverlay() {}

    private static ResourceLocation tex(String name) {
        return ResourceLocation.fromNamespaceAndPath("academy", "textures/gui/bossbar/" + name);
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        GHOST_PROGRESS.clear();
        LAST_UPDATE_MS.clear();
        lastTargetId = null;
        targetGhostHp = 1.0f;
        lastStoryWaveSeenMs = 0L;
    }

    private static boolean isVanillaBoss(Component name) {
        if (name == null) return false;
        String s = name.getString();
        return s.equals("Ender Dragon") || s.equals("末影龙")
                || s.equals("Wither") || s.equals("凋灵")
                || s.equals("Raid") || s.equals("袭击");
    }

    private static boolean isStoryWaveBar(String raw) {
        return raw.contains("波次 ") || raw.contains("Wave ");
    }

    private static boolean isRedundantEntityBar(String raw) {
        if (isStoryWaveBar(raw)) return false;
        return raw.contains("校准者") || raw.contains("Calibrator") || raw.contains("urban_calibrator")
                || raw.contains("熔岩暴龙") || raw.contains("Lava Rex")
                || raw.contains("欧提努斯") || raw.contains("右方之火") || raw.contains("僧正")
                || raw.contains("亚雷斯塔") || raw.contains("一方通行") || raw.contains("御坂美琴")
                || raw.contains("麦野沈利") || raw.contains("垣根帝督") || raw.contains("木原数多")
                || raw.contains("食蜂操祈") || raw.contains("白井黑子") || raw.contains("史提尔");
    }

    private static Faction classifyFaction(String raw, BossEvent.BossBarColor color) {
        // Check CALAMITY first so "禁书外典：熔岩灾兽" picks magma-red tooth badge instead of MAGIC!
        if (raw.contains("熔岩") || raw.contains("灾兽") || raw.contains("外典")
                || raw.contains("泰坦") || raw.contains("巨兽") || raw.contains("哥斯拉")
                || raw.contains("lava_rex") || raw.contains("Lava Rex") || raw.contains("Titan")
                || color == BossEvent.BossBarColor.RED) {
            return Faction.CALAMITY;
        }
        if (raw.contains("魔神") || raw.contains("右方之火") || raw.contains("神圣之右")
                || raw.contains("欧提努斯") || raw.contains("僧正") || raw.contains("史提尔")
                || raw.contains("神裂") || raw.contains("神之右席") || raw.contains("亚雷斯塔")
                || raw.contains("滞空回线") || raw.contains("Fiamma") || raw.contains("Othinus")
                || raw.contains("High Priest") || raw.contains("Aleister")) {
            return Faction.MAGIC;
        }
        if (raw.contains("暗部") || raw.contains("猎犬") || raw.contains("木原")
                || raw.contains("麦野") || raw.contains("道具") || raw.contains("垣根")
                || raw.contains("未元") || raw.contains("Hound") || raw.contains("Mugino")
                || raw.contains("Kakine")) {
            return Faction.DARKSIDE;
        }
        return Faction.SCIENCE;
    }

    private static String formatCompact(double v) {
        if (!Double.isFinite(v) || v <= 0.0) return "0";
        if (v >= 1.0e9) return String.format(java.util.Locale.ROOT, "%.2e", v).replace("e+0", "e").replace("e+", "e");
        if (v >= 1.0e6) return String.format(java.util.Locale.ROOT, "%.1fM", v / 1.0e6);
        return String.valueOf(Math.round(v));
    }

    private static String compactDisplayTitle(String raw) {
        String s = raw.replaceAll("\\s*\\[推荐[^\\]]*\\]", "")
                .replaceAll("\\s*\\[Rec[^\\]]*\\]", "")
                .replace(" · 波次 ", " ")
                .replace(" (剩余敌军 ", " · 剩")
                .replace(" · Wave ", " ")
                .replace(" (", " · ")
                .replace(" left)", "")
                .replace(")", "");
        return s.trim();
    }

    private static boolean hasActiveEsperHud(Minecraft mc) {
        return AcademyClient.state != null && AcademyClient.state.hasCategory() && AcademyClient.state.isActivated();
    }

    @SubscribeEvent
    public static void onBossBar(CustomizeGuiOverlayEvent.BossEventProgress event) {
        LerpingBossEvent boss = event.getBossEvent();
        if (boss == null || isVanillaBoss(boss.getName())) return;

        long now = System.currentTimeMillis();
        String rawTitle = boss.getName().getString().replace("§r", "");
        boolean waveBar = isStoryWaveBar(rawTitle);

        // Order-independent deduplication: suppress redundant entity bar regardless of BossEvent map order.
        if (waveBar) {
            lastStoryWaveSeenMs = now;
        } else if (lastStoryWaveSeenMs > 0L && (now - lastStoryWaveSeenMs) < 150L && isRedundantEntityBar(rawTitle)) {
            event.setCanceled(true);
            event.setIncrement(0);
            return;
        }

        event.setCanceled(true);
        event.setIncrement(DRAW_H + 5);

        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        GuiGraphics g = event.getGuiGraphics();

        int sw = g.guiWidth();
        int drawW = Math.min(DRAW_W, sw - 24);
        float scaleX = (float) drawW / DRAW_W;
        int x = sw / 2 - drawW / 2;

        // Place cleanly below Ag's native top-right CP slanted bar when active or on narrow viewports
        int baseTop = sw <= 520 ? 30 : (hasActiveEsperHud(mc) ? 26 : 0);
        int y = event.getY() + baseTop;

        float progress = Mth.clamp(boss.getProgress(), 0.0f, 1.0f);
        UUID id = boss.getId();
        float ghost = GHOST_PROGRESS.getOrDefault(id, progress);
        long prevMs = LAST_UPDATE_MS.getOrDefault(id, now);
        float dt = Math.min(0.1f, Math.max(0.0f, (now - prevMs) / 1000.0f));
        if (progress < ghost) {
            ghost = Math.max(progress, ghost - dt * 0.36f);
        } else {
            ghost = progress;
        }
        GHOST_PROGRESS.put(id, ghost);
        LAST_UPDATE_MS.put(id, now);

        Faction faction = classifyFaction(rawTitle, boss.getColor());

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        // 1. Optical slanted silver-white translucent frame
        g.blit(faction.frame, x, y, drawW, DRAW_H, 0, 0, TEX_W, TEX_H, TEX_W, TEX_H);

        // 2. Crisp faction geometric badge centered exactly at tex (31, 24) with diameter 28/48 * DRAW_H = 14px
        int badgeSize = Math.round(14 * scaleX);
        int badgeX = x + Math.round((31.0f * 0.5f - 7.0f) * scaleX);
        int badgeY = y + Math.round((DRAW_H - badgeSize) * 0.5f);
        g.blit(faction.badge, badgeX, badgeY, badgeSize, badgeSize, 0, 0, 32, 32, 32, 32);

        // 3. Inner HP rail: trailing champagne-gold damage ghost + faction fill + gentle sweep sheen
        int tx = x + Math.round(TRACK_X * scaleX);
        int ty = y + TRACK_Y;
        int tw = Math.round(TRACK_W * scaleX);

        int ghostU = Math.round(512 * ghost);
        int ghostW = Math.round(tw * ghost);
        if (ghostW > 0 && ghost > progress + 0.004f) {
            g.blit(TRAIL_FILL, tx, ty, ghostW, TRACK_H, 0, 0, ghostU, 16, 512, 16);
        }

        int fillU = Math.round(512 * progress);
        int fillW = Math.round(tw * progress);
        if (fillW > 0) {
            g.blit(faction.fill, tx, ty, fillW, TRACK_H, 0, 0, fillU, 16, 512, 16);
            // Subtle animated optical sheen passing along the active fill
            float sweepFrac = ((now % 3400L) / 3400.0f);
            int sheenW = Math.round(44 * scaleX);
            int sx = tx + Math.round((tw - sheenW) * sweepFrac);
            if (sx < tx + fillW) {
                int clippedW = Math.min(sheenW, tx + fillW - sx);
                g.setColor(1.0f, 1.0f, 1.0f, 0.35f);
                g.blit(SWEEP_SHEEN, sx, ty, clippedW, TRACK_H, 0, 0,
                        Math.max(1, Math.round(128.0f * clippedW / Math.max(1, sheenW))), 16, 128, 16);
                g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
            }
        }

        // 4. Optional thin cyan shield micro-rail (shown as faint reserve track when boss bar is blue/notched)
        if (boss.getOverlay() == BossEvent.BossBarOverlay.NOTCHED_10 || faction == Faction.SCIENCE || faction == Faction.MAGIC) {
            int shx = x + Math.round(SHIELD_X * scaleX);
            int shw = Math.round(SHIELD_W * scaleX * Math.max(0.2f, progress));
            g.setColor(1.0f, 1.0f, 1.0f, 0.65f);
            g.blit(SHIELD_FILL, shx, y + SHIELD_Y, shw, SHIELD_H, 0, 0, Math.round(512 * Math.max(0.2f, progress)), 8, 512, 8);
            g.setColor(1.0f, 1.0f, 1.0f, 1.0f);
        }

        RenderSystem.disableBlend();

        // 5. Floating optical typography in clean upper title band (inset clear of top 1px border)
        String displayTitle = compactDisplayTitle(rawTitle);
        int pct = Math.round(progress * 100.0f);
        String pctText = pct + "%";
        int pctW = font.width(pctText);
        int textLeft = x + Math.round(32 * scaleX);
        int textRight = x + Math.round(244 * scaleX);
        int maxTitleW = Math.max(40, (textRight - textLeft) - Math.round(pctW * 0.80f) - 8);

        int rawW = font.width(displayTitle);
        float tScale = rawW * 0.80f > maxTitleW ? Math.max(0.62f, (float) maxTitleW / rawW) : 0.80f;
        String shown = rawW * tScale > maxTitleW
                ? font.plainSubstrByWidth(displayTitle, Math.max(36, Math.round(maxTitleW / tScale) - 6)) + ".."
                : displayTitle;

        g.pose().pushPose();
        g.pose().translate(textLeft, y + 4.5f, 0);
        g.pose().scale(tScale, tScale, 1.0f);
        g.drawString(font, shown, 0, 0, 0xFFF2F8FC, true);
        g.pose().popPose();

        g.pose().pushPose();
        g.pose().translate(textRight - pctW * 0.80f, y + 4.5f, 0);
        g.pose().scale(0.80f, 0.80f, 1.0f);
        g.drawString(font, pctText, 0, 0, 0xFF000000 | faction.accent, true);
        g.pose().popPose();
    }

    /** Sleek single-target slanted optical rail under crosshair (uses target_frame/target_fill textures). */
    @SubscribeEvent
    public static void onRenderCrosshairTarget(RenderGuiLayerEvent.Post event) {
        if (!event.getName().equals(ResourceLocation.withDefaultNamespace("crosshair"))) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || mc.screen != null) return;
        if (!(mc.hitResult instanceof EntityHitResult ehr)) return;
        Entity raw = ehr.getEntity();
        if (!(raw instanceof LivingEntity target) || !target.isAlive() || target == mc.player) return;
        if (target instanceof Player p && p.isSpectator()) return;

        ResourceLocation key = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType());
        String ns = key.getNamespace();
        boolean interesting = target instanceof Enemy
                || ns.equals("titanecology") || ns.equals("godzilla") || ns.equals("acabiohum")
                || ns.equals("academy") || ns.equals("acamech") || ns.equals("aca_ultraman")
                || target.hasCustomName();
        if (!interesting) return;

        float maxHp = Math.max(1.0f, target.getMaxHealth());
        float hp = Mth.clamp(target.getHealth(), 0.0f, maxHp);
        float frac = hp / maxHp;

        long now = System.currentTimeMillis();
        if (!target.getUUID().equals(lastTargetId)) {
            lastTargetId = target.getUUID();
            targetGhostHp = frac;
            lastTargetMs = now;
        } else {
            float dt = Math.min(0.1f, Math.max(0.0f, (now - lastTargetMs) / 1000.0f));
            lastTargetMs = now;
            if (frac < targetGhostHp) targetGhostHp = Math.max(frac, targetGhostHp - dt * 0.45f);
            else targetGhostHp = frac;
        }

        GuiGraphics g = event.getGuiGraphics();
        Font font = mc.font;
        int w = 128;
        int h = 12;
        int x = g.guiWidth() / 2 - w / 2;
        // On compact 720p guiScale=3 (427x240), shift below Ultraman form bar (sh-104=136..141) to avoid collision.
        int y = g.guiHeight() / 2 + (g.guiWidth() <= 520 ? 28 : 16);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(TARGET_FRAME, x, y, w, h, 0, 0, 256, 24, 256, 24);

        // Inner slot inside 256x24 -> inset cleanly clear of bottom white border
        int tx = x + 11;
        int ty = y + 7;
        int tw = 111;
        int th = 3;
        int gw = Math.round(tw * targetGhostHp);
        int fw = Math.round(tw * frac);
        if (gw > fw) {
            g.blit(TRAIL_FILL, tx, ty, gw, th, 0, 0, Math.round(512 * targetGhostHp), 16, 512, 16);
        }
        if (fw > 0) {
            g.blit(TARGET_FILL, tx, ty, fw, th, 0, 0, Math.round(256 * frac), 12, 256, 12);
        }
        RenderSystem.disableBlend();

        String name = target.getDisplayName().getString();
        String hpText = formatCompact(hp) + "/" + formatCompact(maxHp);
        int hpW = font.width(hpText);
        float s = 0.68f;
        int maxNameW = Math.round((w - 16 - hpW * s) / s);
        String shown = font.plainSubstrByWidth(name, Math.max(24, maxNameW));

        g.pose().pushPose();
        g.pose().translate(tx, y + 1.5f, 0);
        g.pose().scale(s, s, 1.0f);
        g.drawString(font, shown, 0, 0, 0xFFF2F8FC, true);
        g.pose().popPose();

        g.pose().pushPose();
        g.pose().translate(x + w - 5 - hpW * s, y + 1.5f, 0);
        g.pose().scale(s, s, 1.0f);
        g.drawString(font, hpText, 0, 0, 0xFFB8EBF8, true);
        g.pose().popPose();
    }
}
