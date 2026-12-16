package cn.academy.port.client;

import com.mojang.blaze3d.systems.RenderSystem;
import java.awt.Font;
import java.awt.GraphicsEnvironment;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;

/**
 * Smooth AWT TrueType / glyph-atlas UI typography bridge for Arsenal-999 HUD & Station/Vault GUIs.
 * Lives in {@code cn.academy.port.client} to access {@link ClassicHudFont} and {@link ClassicHudCanvas} directly
 * without reflection, while parsing standard {@code §} formatting codes cleanly.
 */
public final class ArsenalHudFontBridge {
    private static final int[] MC_COLOR_TABLE = {
            0x000000, 0x0000AA, 0x00AA00, 0x00AAAA,
            0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
            0x555555, 0x5555FF, 0x55FF55, 0x55FFFF,
            0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF
    };

    private static ClassicHudFont sharedFont;

    private ArsenalHudFontBridge() {}

    private static ClassicHudFont ensureFont() {
        if (sharedFont == null) {
            sharedFont = new ClassicHudFont(true);
            sharedFont.use(selectBestInstalledCjkFont());
        }
        return sharedFont;
    }

    private static String selectBestInstalledCjkFont() {
        try {
            Font[] all = GraphicsEnvironment.getLocalGraphicsEnvironment().getAllFonts();
            String[] preferred = {
                    "PingFang SC", "PingFangSC-Regular", "Hiragino Sans GB", "Heiti SC",
                    "Microsoft YaHei UI", "Microsoft YaHei", "微软雅黑",
                    "Noto Sans CJK SC", "Source Han Sans SC", "WenQuanYi Micro Hei", "SimHei"
            };
            for (String cand : preferred) {
                for (Font f : all) {
                    if (f.getName().equalsIgnoreCase(cand) || f.getFamily().equalsIgnoreCase(cand)) {
                        return f.getName();
                    }
                }
            }
        } catch (Throwable ignored) {}
        return "Microsoft YaHei";
    }

    public static String stripFormatting(String s) {
        if (s == null || s.isEmpty()) return "";
        if (s.indexOf('§') < 0) return s;
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '§' && i + 1 < s.length()) {
                i++;
                continue;
            }
            sb.append(c);
        }
        return sb.toString();
    }

    public static float width(String text, float sizePx, boolean bold) {
        if (text == null || text.isEmpty()) return 0.0f;
        String clean = stripFormatting(text);
        if (clean.isEmpty()) return 0.0f;
        return (float) ensureFont().width(clean, sizePx, bold);
    }

    public static void draw(GuiGraphics g, String text, float x, float y, float sizePx, int argb, boolean bold, boolean shadow) {
        if (text == null || text.isEmpty()) return;
        float baseA = ((argb >>> 24) & 0xFF) / 255.0f;
        if (baseA <= 0.004f) return;

        ClassicHudFont font = ensureFont();
        ClassicHudCanvas canvas = new ClassicHudCanvas(g);
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);

        if (shadow) {
            String plain = stripFormatting(text);
            ClassicHudTimeline.Rgba shCol = new ClassicHudTimeline.Rgba(0.02, 0.04, 0.08, baseA * 0.72);
            font.draw(canvas, plain, x + 0.75, y + 0.85, sizePx, shCol, bold, false);
        }

        drawFormattedSegments(font, canvas, text, x, y, sizePx, argb, bold);

        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderColor(1.0f, 1.0f, 1.0f, 1.0f);
        RenderSystem.enableDepthTest();
    }

    public static void drawCentered(GuiGraphics g, String text, float centerX, float y, float sizePx, int argb, boolean bold, boolean shadow) {
        float w = width(text, sizePx, bold);
        draw(g, text, centerX - w * 0.5f, y, sizePx, argb, bold, shadow);
    }

    public static String ellipsize(String text, float sizePx, float maxWidthPx, boolean bold) {
        if (text == null || text.isEmpty()) return "";
        if (width(text, sizePx, bold) <= maxWidthPx) return text;
        String plain = stripFormatting(text);
        String dots = "…";
        float dotsW = width(dots, sizePx, bold);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < plain.length(); i++) {
            String next = sb.toString() + plain.charAt(i);
            if (width(next, sizePx, bold) + dotsW > maxWidthPx) break;
            sb.append(plain.charAt(i));
        }
        return sb.append(dots).toString();
    }

    private static void drawFormattedSegments(ClassicHudFont font, ClassicHudCanvas canvas,
                                              String text, float x, float y, float sizePx, int defaultArgb, boolean defaultBold) {
        float alpha = ((defaultArgb >>> 24) & 0xFF) / 255.0f;
        int curRgb = defaultArgb & 0xFFFFFF;
        boolean curBold = defaultBold;

        if (text.indexOf('§') < 0) {
            font.draw(canvas, text, x, y, sizePx, toRgba(curRgb, alpha), curBold, false);
            return;
        }

        StringBuilder seg = new StringBuilder();
        double cursorX = x;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '§' && i + 1 < text.length()) {
                if (!seg.isEmpty()) {
                    String s = seg.toString();
                    font.draw(canvas, s, cursorX, y, sizePx, toRgba(curRgb, alpha), curBold, false);
                    cursorX += font.width(s, sizePx, curBold);
                    seg.setLength(0);
                }
                char code = Character.toLowerCase(text.charAt(++i));
                int hex = "0123456789abcdef".indexOf(code);
                if (hex >= 0) {
                    curRgb = MC_COLOR_TABLE[hex];
                    curBold = defaultBold;
                } else if (code == 'l') {
                    curBold = true;
                } else if (code == 'r') {
                    curRgb = defaultArgb & 0xFFFFFF;
                    curBold = defaultBold;
                }
                continue;
            }
            seg.append(c);
        }
        if (!seg.isEmpty()) {
            font.draw(canvas, seg.toString(), cursorX, y, sizePx, toRgba(curRgb, alpha), curBold, false);
        }
    }

    private static ClassicHudTimeline.Rgba toRgba(int rgb, float alpha) {
        return new ClassicHudTimeline.Rgba(
                ((rgb >>> 16) & 0xFF) / 255.0,
                ((rgb >>> 8) & 0xFF) / 255.0,
                (rgb & 0xFF) / 255.0,
                Math.clamp(alpha, 0.0f, 1.0f)
        );
    }
}
