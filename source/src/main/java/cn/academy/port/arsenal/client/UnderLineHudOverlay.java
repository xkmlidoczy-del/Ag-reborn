package cn.academy.port.arsenal.client;

import cn.academy.port.arsenal.ArsenalPayloads;
import cn.academy.port.arsenal.ArsenalRegistries;
import cn.academy.port.arsenal.compat.BioHumArsenalBridge;
import cn.academy.port.arsenal.item.ArsenalArmorItem;
import cn.academy.port.arsenal.item.ArsenalGeoItem;
import cn.academy.port.arsenal.item.ArsenalGunSystem;
import cn.academy.port.client.ArsenalHudFontBridge;
import java.util.Collections;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.joml.Vector3f;

/**
 * Classic AcademyCraft 1.0.7 Minimalist TechUI Item Overlay + V6.4 Zero-One Cinema Letterbox & 3-Layer Zea Lock Reticle:
 * - Coexists cleanly with ClassicAbilityHud, vanilla Hotbar/Offhand/Hearts/Potions, HighPowerRecoveryHud, and Fleet LabHud.
 * - Renders Act 6 0.40s (8-tick) top & bottom 8% Tokusatsu Cinema Letterbox widescreen bars with 1px Cyber-Lime inner rule.
 * - Renders 1st-person 3-layer 1px Satellite Zea Tactical Lock Reticle (with >10m Z-Ricochet indicator).
 */
public final class UnderLineHudOverlay {
    private static final int ACA_BG_CHARCOAL = 0x540C1014;
    private static final int ACA_ICE_CYAN = 0xFF7AD8F0;
    private static final int ACA_DEEP_CYAN = 0xCC2498C4;
    private static final int ACA_WARN_CORAL = 0xFFFF6274;
    private static final int ACA_READY_MINT = 0xFF78F0B4;

    private static volatile List<BioHumArsenalBridge.RadarTarget> latestTargets = Collections.emptyList();
    private static volatile double clientShield = 0.0;
    private static volatile double clientMaxShield = 0.0;
    private static volatile int clientDrPercent = 0;
    private static volatile String clientSuitId = "";
    private static volatile int clientSkillCdTicks = 0;
    private static float smoothedShieldFrac = 0.0f;

    private UnderLineHudOverlay() {}

    public static void updateRadar(ArsenalPayloads.RadarSync sync) {
        latestTargets = sync.targets();
    }

    public static void updateShield(ArsenalPayloads.ShieldSync sync) {
        clientShield = sync.shield();
        clientMaxShield = sync.maxShield();
        clientDrPercent = sync.drPercent();
        clientSuitId = sync.suitId() == null ? "" : sync.suitId();
        clientSkillCdTicks = sync.skillCooldownTicks();
    }

    public static void clearAll() {
        latestTargets = Collections.emptyList();
        clientShield = 0.0;
        clientMaxShield = 0.0;
        clientDrPercent = 0;
        clientSuitId = "";
        clientSkillCdTicks = 0;
        smoothedShieldFrac = 0.0f;
    }

    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (player == null) return;

        GuiGraphics g = event.getGuiGraphics();
        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();

        // 0. V6.4 Climax 0.40s Tokusatsu Cinema Letterbox (top & bottom 8% matte-black bars + 1px Cyber-Lime inner rule!)
        float letterboxFrac = ZeroOneMorphRenderer.getLocalCinemaLetterboxFrac(partialTick);
        if (letterboxFrac > 0.005f) {
            renderZeroOneCinemaLetterbox(g, sw, sh, letterboxFrac);
        }

        if (mc.options.hideGui) return;

        // 1. Dynamic 1px Classic-ACA Firearm Crosshair Spread Ticks (only in active gameplay with no modal screen)
        if (mc.screen == null && letterboxFrac <= 0.01f) {
            renderFirearmCrosshairTicks(g, mc, player, sw, sh);
        }

        // 2. Unified Bottom-Left Classic-ACA Micro-Status Strip (AIM Shield + [V] Suit Dot + [1/N] Weapon Mode)
        if (letterboxFrac < 0.35f) {
            renderUnifiedBottomLeftStrip(g, player, sw, sh);
        }

        // 3. Zero-One Zea 3-Layer 1px Cyber-Lime Pre-Lock Reticle (active when morphed & RISING IMPACT is ready)
        boolean zeaReticleDrawn = false;
        if (mc.screen == null && ZeroOneMorphRenderer.isActive(player.getId())
                && !ZeroOneMorphRenderer.isKickInProgress(player.getId()) && clientSkillCdTicks <= 0) {
            zeaReticleDrawn = renderZeroOneZeaPreLockReticle(g, mc, player, sw, sh, partialTick);
        }

        // 4. Minimalist Top-Left Under_Line (滞空回线) 34x34 Hairline Micro-Compass + Single Aimed Reticle
        Item underLine = ArsenalRegistries.item("under_line");
        if (underLine == null || !hasItemAnywhere(player, underLine)) return;

        List<BioHumArsenalBridge.RadarTarget> targets = latestTargets;
        if (mc.screen == null && !targets.isEmpty() && !zeaReticleDrawn) {
            renderSinglePrimaryReticle(g, mc, player, targets, sw, sh);
        }
        if (letterboxFrac < 0.35f) {
            renderMinimalUnderLineRadar(g, player, targets, partialTick);
        }
    }

    private static void renderZeroOneCinemaLetterbox(GuiGraphics g, int sw, int sh, float frac) {
        int maxBarH = Math.max(12, Math.round(sh * 0.08f));
        int barH = Math.max(1, Math.round(maxBarH * frac));
        int bgAlpha = Mth.clamp(Math.round(240 * frac), 0, 245);
        int matteCol = (bgAlpha << 24) | 0x05070A;
        int limeRule = (Mth.clamp(Math.round(220 * frac), 0, 235) << 24) | 0xD8FF18;
        int crimTick = (Mth.clamp(Math.round(215 * frac), 0, 230) << 24) | 0xFF183C;

        // Top 8% Cinema Bar + 1px Cyber-Lime inner rule
        g.fill(0, 0, sw, barH, matteCol);
        g.fill(0, barH - 1, sw, barH, limeRule);
        g.fill(10, barH - 1, 28, barH, crimTick);

        // Bottom 8% Cinema Bar + 1px Cyber-Lime inner rule
        int botY = sh - barH;
        g.fill(0, botY, sw, sh, matteCol);
        g.fill(0, botY, sw, botY + 1, limeRule);
        g.fill(sw - 28, botY, sw - 10, botY + 1, crimTick);

        if (barH >= 14) {
            String tag = "ZEA // 01 RISING IMPACT";
            float tw = ArsenalHudFontBridge.width(tag, 6.8f, true);
            int txtCol = (Mth.clamp(Math.round(195 * frac), 0, 215) << 24) | 0xD8FF18;
            ArsenalHudFontBridge.draw(g, tag, sw - tw - 12.0f, botY + 3.5f, 6.8f, txtCol, true, false);
        }
    }

    private static void renderFirearmCrosshairTicks(GuiGraphics g, Minecraft mc, Player player, int sw, int sh) {
        if (!mc.options.getCameraType().isFirstPerson()) return;
        ItemStack held = player.getMainHandItem();
        if (!(held.getItem() instanceof ArsenalGeoItem)) return;
        String id = BuiltInRegistries.ITEM.getKey(held.getItem()).getPath();
        if (!ArsenalGunSystem.isFirearm(id)) return;

        float spread = ArsenalGunSystem.sampleCrosshairSpreadPx(id);
        boolean activelyFiring = player.isUsingItem() || spread > 0.12f;
        int gap = Math.round(5.0f + spread);
        int tickLen = activelyFiring ? 3 : 2;
        int col = activelyFiring ? 0xB8E8F8FF : 0x64DCECF4;
        int cx = sw / 2;
        int cy = sh / 2;

        g.fill(cx - gap - tickLen, cy, cx - gap, cy + 1, col);
        g.fill(cx + gap + 1, cy, cx + gap + 1 + tickLen, cy + 1, col);
        g.fill(cx, cy - gap - tickLen, cx + 1, cy - gap, col);
        g.fill(cx, cy + gap + 1, cx + 1, cy + gap + 1 + tickLen, col);
    }

    private static void renderUnifiedBottomLeftStrip(GuiGraphics g, Player player, int sw, int sh) {
        boolean wearingSuit = isWearingAnyArsenalSuit(player);
        boolean hasShield = wearingSuit && clientMaxShield > 0.5;
        String suitId = wearingSuit ? (clientSuitId.isEmpty() ? resolveWornSuitId(player) : clientSuitId) : "";
        boolean hasUlt = !suitId.isEmpty() && ArsenalArmorItem.hasActiveUltimate(suitId);

        ItemStack modeStack = player.getMainHandItem();
        String modeSummary = ArsenalGeoItem.getActiveModeSummary(modeStack);
        if (modeSummary.isEmpty()) {
            modeStack = player.getOffhandItem();
            modeSummary = ArsenalGeoItem.getActiveModeSummary(modeStack);
        }
        boolean hasMode = !modeSummary.isEmpty();

        if (!hasShield && !hasUlt && !hasMode) return;

        int rows = ((hasShield || hasUlt) ? 1 : 0) + (hasMode ? 1 : 0);
        int stripW = 108;
        int stripH = rows == 2 ? 21 : 12;
        int x = 8;
        int offhandLeft = sw / 2 - 122;
        int y = (x + stripW + 4 <= offhandLeft) ? (sh - stripH - 5) : (sh - stripH - 46);

        g.fill(x, y, x + stripW, y + stripH, ACA_BG_CHARCOAL);
        g.fill(x, y, x + stripW, y + 1, 0x58DCE8F0);
        g.fill(x, y + stripH - 1, x + stripW, y + stripH, 0x388CB4C8);
        g.fill(x, y, x + 2, y + stripH, ACA_ICE_CYAN);
        g.fill(x + stripW - 3, y, x + stripW, y + 1, ACA_ICE_CYAN);
        g.fill(x + stripW - 1, y, x + stripW, y + 3, ACA_ICE_CYAN);

        int curY = y + 2;
        if (hasShield || hasUlt) {
            if (hasShield) {
                float targetFrac = (float) Mth.clamp(clientShield / clientMaxShield, 0.0, 1.0);
                smoothedShieldFrac = Mth.lerp(0.20f, smoothedShieldFrac, targetFrac);
                boolean low = smoothedShieldFrac < 0.25f;
                String aimTxt = String.format("AIM %.0f", clientShield);
                ArsenalHudFontBridge.draw(g, aimTxt, x + 5.0f, curY - 0.3f, 7.6f,
                        low ? ACA_WARN_CORAL : 0xFFE8F4F8, true, true);

                int barX = x + 5;
                int barY = curY + 7;
                int barW = stripW - 9;
                g.fill(barX, barY, barX + barW, barY + 2, 0x6618222A);
                int fillW = Math.round(barW * smoothedShieldFrac);
                if (fillW > 0) {
                    g.fill(barX, barY, barX + fillW, barY + 2, low ? ACA_WARN_CORAL : ACA_ICE_CYAN);
                }
            } else {
                ArsenalHudFontBridge.draw(g, "ARMOR", x + 5.0f, curY - 0.3f, 7.6f, 0xFFD8E8F0, true, true);
            }

            if (hasUlt) {
                boolean ready = clientSkillCdTicks <= 0;
                String ultTag = ready ? "[V]●" : String.format("[V]%.0fs", Math.ceil(clientSkillCdTicks / 20.0));
                float tw = ArsenalHudFontBridge.width(ultTag, 7.6f, true);
                ArsenalHudFontBridge.draw(g, ultTag, x + stripW - tw - 4.0f, curY - 0.3f, 7.6f,
                        ready ? ACA_READY_MINT : 0xFFFFC46B, true, true);
            }
            curY += 10;
        }

        if (hasMode) {
            String compactMode = ArsenalHudFontBridge.ellipsize(modeSummary, 7.6f, stripW - 10.0f, false);
            ArsenalHudFontBridge.draw(g, compactMode, x + 5.0f, curY - 0.2f, 7.6f, ACA_ICE_CYAN, false, true);
        }
    }

    private static void renderMinimalUnderLineRadar(GuiGraphics g, Player player,
                                                    List<BioHumArsenalBridge.RadarTarget> targets,
                                                    float partialTick) {
        boolean anyWindup = false;
        for (var t : targets) {
            if (t.windupActive()) {
                anyWindup = true;
                break;
            }
        }

        float r = 17.0f;
        float cx = 8.0f + r;
        float cy = 8.0f + r;
        int ringCol = anyWindup ? ACA_WARN_CORAL : 0x98C8E6F2;

        ArsenalUiSdfRenderer.drawRing(g, cx, cy, 0.0f, r, 0x440A0E12, ringCol);
        ArsenalUiSdfRenderer.drawRing(g, cx, cy, r - 0.95f, r, ringCol, ringCol);
        ArsenalUiSdfRenderer.drawRing(g, cx, cy, r * 0.50f - 0.55f, r * 0.50f, 0x3488B8CC, 0x3488B8CC);

        int icx = Math.round(cx);
        int icy = Math.round(cy);
        g.fill(icx - 15, icy, icx + 16, icy + 1, 0x26A8D4E6);
        g.fill(icx, icy - 15, icx + 1, icy + 16, 0x26A8D4E6);

        float yawRad = (float) Math.toRadians(player.getViewYRot(partialTick));
        float cosY = Mth.cos(yawRad);
        float sinY = Mth.sin(yawRad);

        for (var t : targets) {
            double dx = t.x() - player.getX();
            double dz = t.z() - player.getZ();
            double dist = Math.hypot(dx, dz);
            double localFwd = dx * (-sinY) + dz * cosY;
            double localRight = dx * (-cosY) + dz * (-sinY);
            double normR = Mth.clamp(dist / 64.0, 0.0, 0.86);
            double inv = dist > 1e-4 ? (1.0 / dist) : 0.0;
            int bx = Math.round(cx + (float) (localRight * inv * normR * r));
            int by = Math.round(cy - (float) (localFwd * inv * normR * r));
            int bCol = t.windupActive() ? ACA_WARN_CORAL : (t.tierRank() >= 4 ? 0xFFFFD464 : ACA_ICE_CYAN);
            g.fill(bx - 1, by - 1, bx + 1, by + 1, bCol);
        }
        g.fill(icx, icy, icx + 1, icy + 1, 0xFFFFFFFF);

        if (targets.isEmpty()) {
            return;
        }

        float lx = cx + r + 6.0f;
        int maxRows = Math.min(2, targets.size());
        for (int i = 0; i < maxRows; i++) {
            var t = targets.get(i);
            float ry = 9.0f + i * 13.0f;
            double dist = Math.sqrt(player.distanceToSqr(t.x(), t.y(), t.z()));
            String shortName = ArsenalHudFontBridge.ellipsize(t.name(), 7.6f, 54.0f, false);
            String line = String.format("%s%s %.0fm", t.windupActive() ? "! " : "", shortName, dist);
            int txtCol = t.windupActive() ? ACA_WARN_CORAL : 0xDDE6F2F8;
            ArsenalHudFontBridge.draw(g, line, lx, ry, 7.6f, txtCol, t.windupActive(), true);

            int barX = Math.round(lx);
            int barY = Math.round(ry + 8.5f);
            int barW = 68;
            g.fill(barX, barY, barX + barW, barY + 1, 0x4818222A);
            int hpW = Math.round(barW * Mth.clamp(t.healthFrac(), 0.0f, 1.0f));
            if (hpW > 0) {
                g.fill(barX, barY, barX + hpW, barY + 1, t.windupActive() ? ACA_WARN_CORAL : ACA_DEEP_CYAN);
            }
        }
    }

    private static void renderSinglePrimaryReticle(GuiGraphics g, Minecraft mc, Player player,
                                                   List<BioHumArsenalBridge.RadarTarget> targets,
                                                   int sw, int sh) {
        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 camPos = cam.getPosition();
        Vector3f look = cam.getLookVector();
        Vector3f left = cam.getLeftVector();
        Vector3f up = cam.getUpVector();

        float baseFov = mc.options.fov().get();
        float fovMod = mc.player != null
                ? Mth.lerp(mc.options.fovEffectScale().get().floatValue(), 1.0f, mc.player.getFieldOfViewModifier())
                : 1.0f;
        float tanHalfFovY = (float) Math.tan(Math.toRadians(Mth.clamp(baseFov * fovMod, 30.0f, 130.0f) * 0.5));
        float aspect = (float) sw / Math.max(1.0f, (float) sh);

        BioHumArsenalBridge.RadarTarget best = null;
        float bestNdcR2 = 0.20f;
        float bestSx = 0f, bestSy = 0f, bestDist = 0f;

        for (var t : targets) {
            Vector3f rel = new Vector3f(
                    (float) (t.x() - camPos.x),
                    (float) (t.y() - camPos.y),
                    (float) (t.z() - camPos.z)
            );
            float vz = rel.dot(look);
            if (vz < 1.5f) continue;

            float vx = -rel.dot(left);
            float vy = rel.dot(up);
            float ndcX = (vx / vz) / (tanHalfFovY * aspect);
            float ndcY = (vy / vz) / tanHalfFovY;
            float r2 = ndcX * ndcX + ndcY * ndcY;
            float limit = t.windupActive() ? 0.42f : bestNdcR2;
            if (r2 > limit) continue;

            if (best == null || (t.windupActive() && !best.windupActive()) || r2 < bestNdcR2) {
                best = t;
                bestNdcR2 = r2;
                bestSx = (ndcX * 0.5f + 0.5f) * sw;
                bestSy = (0.5f - ndcY * 0.5f) * sh;
                bestDist = (float) Math.sqrt(player.distanceToSqr(t.x(), t.y(), t.z()));
            }
        }

        if (best == null) return;

        float centerDistPx = Mth.sqrt((bestSx - sw * 0.5f) * (bestSx - sw * 0.5f) + (bestSy - sh * 0.5f) * (bestSy - sh * 0.5f));
        float aimClearAlpha = Mth.clamp(0.45f + centerDistPx / 28.0f, 0.45f, 0.92f);
        int baseRgb = best.windupActive() ? (ACA_WARN_CORAL & 0xFFFFFF) : (ACA_ICE_CYAN & 0xFFFFFF);
        int col = (Math.round(210 * aimClearAlpha) << 24) | baseRgb;

        int half = Math.round(Mth.clamp(92.0f / Math.max(4.0f, bestDist), 8.0f, 16.0f));
        int arm = 4;
        int x0 = Math.round(bestSx) - half;
        int x1 = Math.round(bestSx) + half;
        int y0 = Math.round(bestSy) - half;
        int y1 = Math.round(bestSy) + half;

        g.fill(x0, y0, x0 + arm, y0 + 1, col);
        g.fill(x0, y0, x0 + 1, y0 + arm, col);
        g.fill(x1 - arm, y0, x1, y0 + 1, col);
        g.fill(x1 - 1, y0, x1, y0 + arm, col);
        g.fill(x0, y1 - 1, x0 + arm, y1, col);
        g.fill(x0, y1 - arm, x0 + 1, y1, col);
        g.fill(x1 - arm, y1 - 1, x1, y1, col);
        g.fill(x1 - 1, y1 - arm, x1, y1, col);
    }

    /**
     * V6.4 3-Layer 1px Satellite Zea Tactical Auto-Lock Reticle:
     * Layer 1: Outer Cyber-Lime (#D8FF18) 1px corner L-brackets.
     * Layer 2: Precision 1px Emerald-Cyan (#16E0B8) SDF circular analysis ring + rotating orbital dot.
     * Layer 3: Inner Crimson (#FF183C) Hopper axis ticks + >10m "[Z]" dual-ricochet range indicator!
     */
    private static boolean renderZeroOneZeaPreLockReticle(GuiGraphics g, Minecraft mc, Player player,
                                                          int sw, int sh, float partialTick) {
        if (mc.level == null) return false;
        Vec3 eye = player.getEyePosition();
        Vec3 lookVec = player.getLookAngle().normalize();
        var searchBox = player.getBoundingBox().inflate(26.0, 18.0, 26.0);

        net.minecraft.world.entity.LivingEntity best = null;
        double bestScore = -999.0;
        for (net.minecraft.world.entity.LivingEntity cand : mc.level.getEntitiesOfClass(
                net.minecraft.world.entity.LivingEntity.class, searchBox,
                e -> e != player && e.isAlive() && !e.isAlliedTo(player) && !e.isSpectator())) {
            Vec3 to = cand.getBoundingBox().getCenter().subtract(eye);
            double dist = to.length();
            if (dist < 0.35 || dist > 26.5) continue;
            double dot = to.scale(1.0 / dist).dot(lookVec);
            boolean inForwardCone = dot >= 0.54;
            boolean inCloseFallback = (dist <= 11.0 && dot >= -0.15
                    && (cand instanceof net.minecraft.world.entity.monster.Enemy || cand == player.getLastHurtMob()));
            if (!inForwardCone && !inCloseFallback) continue;
            if (!player.hasLineOfSight(cand) && dist > 6.5) continue;

            double hostilityBonus = (cand instanceof net.minecraft.world.entity.monster.Enemy || cand == player.getLastHurtMob()) ? 0.35 : 0.0;
            double score = dot * 2.4 - (dist / 26.0) * 0.72 + hostilityBonus;
            if (score > bestScore) {
                bestScore = score;
                best = cand;
            }
        }
        if (best == null) return false;

        Camera cam = mc.gameRenderer.getMainCamera();
        Vec3 camPos = cam.getPosition();
        Vector3f look = cam.getLookVector();
        Vector3f left = cam.getLeftVector();
        Vector3f up = cam.getUpVector();

        Vec3 targetCenter = best.getBoundingBox().getCenter();
        Vector3f rel = new Vector3f(
                (float) (targetCenter.x - camPos.x),
                (float) (targetCenter.y - camPos.y),
                (float) (targetCenter.z - camPos.z)
        );
        float vz = rel.dot(look);
        if (vz < 0.8f) return false;

        float baseFov = mc.options.fov().get();
        float fovMod = mc.player != null
                ? Mth.lerp(mc.options.fovEffectScale().get().floatValue(), 1.0f, mc.player.getFieldOfViewModifier())
                : 1.0f;
        float tanHalfFovY = (float) Math.tan(Math.toRadians(Mth.clamp(baseFov * fovMod, 30.0f, 130.0f) * 0.5));
        float aspect = (float) sw / Math.max(1.0f, (float) sh);

        float ndcX = (-rel.dot(left) / vz) / (tanHalfFovY * aspect);
        float ndcY = (rel.dot(up) / vz) / tanHalfFovY;
        if (Math.abs(ndcX) > 0.96f || Math.abs(ndcY) > 0.96f) return false;

        float sx = (ndcX * 0.5f + 0.5f) * sw;
        float sy = (0.5f - ndcY * 0.5f) * sh;
        float dist = (float) targetCenter.distanceTo(eye);
        double horizDist = Math.hypot(targetCenter.x - player.getX(), targetCenter.z - player.getZ());

        float centerDistPx = Mth.sqrt((sx - sw * 0.5f) * (sx - sw * 0.5f) + (sy - sh * 0.5f) * (sy - sh * 0.5f));
        float alpha = Mth.clamp(0.50f + centerDistPx / 26.0f, 0.50f, 0.92f);
        int limeCol = (Math.round(225 * alpha) << 24) | 0xD8FF18;
        int emeraldCol = (Math.round(170 * alpha) << 24) | 0x16E0B8;
        int crimCol = (Math.round(205 * alpha) << 24) | 0xFF183C;

        float ringR = Mth.clamp(98.0f / Math.max(3.5f, dist), 8.5f, 15.5f);
        int half = Math.round(ringR);
        int arm = 4;
        int cx = Math.round(sx);
        int cy = Math.round(sy);
        int x0 = cx - half, x1 = cx + half;
        int y0 = cy - half, y1 = cy + half;

        // Layer 1: 1px Emerald-Cyan SDF Analysis Ring + 2 counter-rotating orbital Zea nodes
        ArsenalUiSdfRenderer.drawRing(g, sx, sy, ringR - 2.4f, ringR - 1.5f, emeraldCol, emeraldCol);
        float spin = (player.tickCount + partialTick) * 0.16f;
        for (int k = 0; k < 2; k++) {
            float ang = spin + k * (float) Math.PI;
            int ox = Math.round(sx + Mth.cos(ang) * (ringR - 2.0f));
            int oy = Math.round(sy + Mth.sin(ang) * (ringR - 2.0f));
            g.fill(ox, oy, ox + 1, oy + 1, limeCol);
        }

        // Layer 2: Outer 1px Cyber-Lime Zea corner brackets
        g.fill(x0, y0, x0 + arm, y0 + 1, limeCol);
        g.fill(x0, y0, x0 + 1, y0 + arm, limeCol);
        g.fill(x1 - arm, y0, x1, y0 + 1, limeCol);
        g.fill(x1 - 1, y0, x1, y0 + arm, limeCol);
        g.fill(x0, y1 - 1, x0 + arm, y1, limeCol);
        g.fill(x0, y1 - arm, x0 + 1, y1, limeCol);
        g.fill(x1 - arm, y1 - 1, x1, y1, limeCol);
        g.fill(x1 - 1, y1 - arm, x1, y1, limeCol);

        // Layer 3: Crimson Hopper axis ticks + whisper-clean micro distance/Z-ricochet tag below bracket
        g.fill(cx - 1, y0 - 2, cx + 1, y0 - 1, crimCol);
        g.fill(cx - 1, y1 + 1, cx + 1, y1 + 2, crimCol);
        String lockTag = horizDist > 10.0 ? String.format("01·Z %.0fm", horizDist) : String.format("01 %.0fm", horizDist);
        float tw = ArsenalHudFontBridge.width(lockTag, 6.5f, false);
        ArsenalHudFontBridge.draw(g, lockTag, sx - tw * 0.5f, y1 + 3.0f, 6.5f, limeCol, false, true);
        return true;
    }

    private static String resolveWornSuitId(Player p) {
        if (ZeroOneMorphRenderer.isActive(p.getId())) return "kamen_belt";
        for (EquipmentSlot slot : new EquipmentSlot[]{
                EquipmentSlot.CHEST, EquipmentSlot.HEAD, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (p.getItemBySlot(slot).getItem() instanceof ArsenalArmorItem aa) {
                return aa.spec().id();
            }
        }
        return "";
    }

    private static boolean isWearingAnyArsenalSuit(Player p) {
        if (ZeroOneMorphRenderer.isActive(p.getId())) return true;
        for (EquipmentSlot slot : new EquipmentSlot[]{
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (p.getItemBySlot(slot).getItem() instanceof ArsenalArmorItem) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasItemAnywhere(Player p, Item item) {
        if (p.getOffhandItem().is(item)) return true;
        for (EquipmentSlot slot : new EquipmentSlot[]{
                EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            if (p.getItemBySlot(slot).is(item)) return true;
        }
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
            if (p.getInventory().getItem(i).is(item)) return true;
        }
        return false;
    }
}
