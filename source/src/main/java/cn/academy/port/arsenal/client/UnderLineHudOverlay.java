package cn.academy.port.arsenal.client;

import cn.academy.port.arsenal.ArsenalPayloads;
import cn.academy.port.arsenal.ArsenalRegistries;
import cn.academy.port.arsenal.compat.BioHumArsenalBridge;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.client.event.RenderGuiEvent;

/**
 * Academy City Tactical HUD Overlay:
 * 1. Independent Arsenal Energy Shield gauge (when maxShield > 0).
 * 2. Under_Line (滞空回线) 64m Nano-Recon Radar panel: displays enemy Tier (T0..T7), HP/Shield bars,
 *    distance, and flashing crimson high-energy cast windup warnings!
 */
public final class UnderLineHudOverlay {
    private static volatile List<BioHumArsenalBridge.RadarTarget> latestTargets = Collections.emptyList();
    private static volatile double clientShield = 0.0;
    private static volatile double clientMaxShield = 0.0;

    private UnderLineHudOverlay() {}

    public static void updateRadar(ArsenalPayloads.RadarSync sync) {
        latestTargets = sync.targets();
    }

    public static void updateShield(ArsenalPayloads.ShieldSync sync) {
        clientShield = sync.shield();
        clientMaxShield = sync.maxShield();
    }

    public static void clearAll() {
        latestTargets = Collections.emptyList();
        clientShield = 0.0;
        clientMaxShield = 0.0;
    }

    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null || mc.options.hideGui) return;

        GuiGraphics g = event.getGuiGraphics();
        var font = mc.font;
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();

        // 1. Arsenal Exosuit / Regalia Independent Shield Gauge
        if (clientMaxShield > 0.5) {
            int barW = 126;
            int bx = sw / 2 - barW / 2;
            int by = sh - 54;
            float frac = (float) Mth.clamp(clientShield / clientMaxShield, 0.0, 1.0);
            g.fill(bx - 1, by - 1, bx + barW + 1, by + 8, 0xB009131C);
            g.fill(bx, by, bx + Math.round(barW * frac), by + 7, 0xDC38E4FF);
            String txt = String.format("AIM SHIELD  %.0f / %.0f", clientShield, clientMaxShield);
            g.drawString(font, txt, sw / 2 - font.width(txt) / 2, by, 0xFFEAFBFF, true);
        }

        // 2. Under_Line 64m Nano-Recon HUD
        Item underLine = ArsenalRegistries.item("under_line");
        if (underLine == null || !hasItemAnywhere(player, underLine)) return;

        int px = 10;
        int py = 12;
        int pw = 178;
        List<BioHumArsenalBridge.RadarTarget> targets = latestTargets;
        int rows = Math.min(5, targets.size());
        int ph = 22 + Math.max(1, rows) * 18;

        g.fill(px, py, px + pw, py + ph, 0xA807131E);
        g.fill(px, py, px + pw, py + 1, 0xFF3CE8FF);
        g.fill(px, py + ph - 1, px + pw, py + ph, 0x883CE8FF);
        g.drawString(font, "UNDER_LINE // 64M RECON", px + 6, py + 5, 0xFF56ECFF, false);

        if (targets.isEmpty()) {
            g.drawString(font, "· 64m 纳米网内无敌对信号", px + 6, py + 21, 0xFF8FB4C8, false);
            return;
        }

        boolean anyWindup = false;
        for (int i = 0; i < rows; i++) {
            var t = targets.get(i);
            int ry = py + 19 + i * 18;
            double dist = Math.sqrt(player.distanceToSqr(t.x(), t.y(), t.z()));
            int tierCol = t.tierRank() >= 6 ? 0xFFFF4868 : (t.tierRank() >= 4 ? 0xFFFFC84A : 0xFF5CE8FF);
            String label = String.format("[T%d] %s  %.0fm", t.tierRank(), shorten(t.name(), 9), dist);
            g.drawString(font, label, px + 6, ry, tierCol, false);

            // Mini HP + Shield bar
            int bw = 164;
            g.fill(px + 6, ry + 10, px + 6 + bw, ry + 13, 0x881A2836);
            g.fill(px + 6, ry + 10, px + 6 + Math.round(bw * Mth.clamp(t.healthFrac(), 0f, 1f)), ry + 13, 0xDD44F09A);
            if (t.shieldFrac() > 0.01f) {
                g.fill(px + 6, ry + 13, px + 6 + Math.round(bw * Mth.clamp(t.shieldFrac(), 0f, 1f)), ry + 15, 0xDD44D8FF);
            }
            if (t.windupActive()) {
                anyWindup = true;
                g.drawString(font, "⚠蓄力!", px + pw - 42, ry, 0xFFFF3B56, true);
            }
        }

        if (anyWindup && (player.tickCount % 8 < 5)) {
            String warn = "⚠ UNDER_LINE ALERT: 高能术式/能力前摇侦测 — 立即闪避或打断! ⚠";
            g.drawString(font, warn, sw / 2 - font.width(warn) / 2, 22, 0xFFFF3C58, true);
        }
    }

    private static boolean hasItemAnywhere(Player p, Item item) {
        if (p.getOffhandItem().is(item)) return true;
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (p.getInventory().getItem(i).is(item)) return true;
        }
        return false;
    }

    private static String shorten(String s, int maxChars) {
        if (s == null) return "Unknown";
        return s.length() <= maxChars ? s : s.substring(0, maxChars) + "…";
    }
}
