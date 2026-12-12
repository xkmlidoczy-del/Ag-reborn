package cn.academy.biohum.client;

import cn.academy.biohum.Payloads;
import cn.academy.biohum.PresentationConfig;
import cn.academy.biohum.WorldPresenceProfile;
import cn.academy.biohum.WorldPresenceProfile.SkyTheme;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * Monumental 3-layer World Presence renderer (Horizon Curtains + Mid-Sky Levitating Monoliths & Pillars +
 * 360-degree Celestial Sky-Dome Megastructures + Dual T6/T7 Tectonic Phase Clash) for all 46 T4-T7 phases.
 * Renders at AFTER_WEATHER so blocky vanilla clouds do not slice cosmic geometry while preserving terrain
 * depth-occlusion and AFTER_LEVEL Kawase HDR Bloom. Enforces < 4m near-camera fade and yields to OthinusSky.
 */
public final class WorldPresenceSky {
    private static ClientLevel seenLevel;
    private static Payloads.WorldPresenceState state = Payloads.WorldPresenceState.empty();

    private static final int[] PLANET_SOLID = {
            0x7d8491, 0x4b77b8, 0xb83b3b, 0xe6b83c, 0x3ba872, 0x8b52cc, 0xdce6f5
    };
    private static final int[] PLANET_CORE = {
            0xd0d8e8, 0x9ec5ff, 0xff9494, 0xfff3b0, 0x9effcb, 0xd6b3ff, 0xffffff
    };

    public static void receive(Payloads.WorldPresenceState next) {
        var mc = Minecraft.getInstance();
        if (mc.level != seenLevel) {
            seenLevel = mc.level;
        }
        state = next == null ? Payloads.WorldPresenceState.empty() : next;
    }

    public static void receiveArrival(Payloads.PresenceArrival arrival) {
        if (PresentationConfig.worldPresenceMode() == PresentationConfig.WorldPresenceMode.OFF) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null || arrival == null) return;
        seenLevel = mc.level;
        if (PresentationConfig.skyAtmosphereFx()) {
            BioCinemaDirector.triggerArrivalPulse(arrival.primaryRgb(), arrival.tierRank());
        }
        if (mc.player != null && arrival.subtitle() != null && !arrival.subtitle().isEmpty()) {
            mc.player.displayClientMessage(Component.literal("§d[" + arrival.actor().toUpperCase() + "] §f" + arrival.subtitle()), true);
        }
        if (arrival.tierRank() >= 5) {
            float vol = arrival.tierRank() >= 7 ? 0.58f : 0.42f;
            float pitch = arrival.tierRank() >= 7 ? 0.52f : 0.70f;
            mc.getSoundManager().play(new SimpleSoundInstance(
                    SoundEvents.BEACON_ACTIVATE, SoundSource.AMBIENT, vol, pitch,
                    mc.level.getRandom(), arrival.pos().x, arrival.pos().y, arrival.pos().z));
        }
    }

    public static void clear() {
        seenLevel = null;
        state = Payloads.WorldPresenceState.empty();
    }

    private static Payloads.WorldPresenceState current() {
        var mc = Minecraft.getInstance();
        if (mc.level == null || seenLevel != mc.level) return Payloads.WorldPresenceState.empty();
        if (PresentationConfig.worldPresenceMode() == PresentationConfig.WorldPresenceMode.OFF) {
            return Payloads.WorldPresenceState.empty();
        }
        return state;
    }

    private static boolean othinusOwnsSky() {
        var p = OthinusSky.current().phase();
        return p != null && !p.isEmpty();
    }

    private static float skyFade(Vec3 camRel) {
        double dist = camRel.length();
        if (dist >= 4.0) return 1.0f;
        if (dist <= 1.2) return 0.0f;
        float u = (float) ((dist - 1.2) / 2.8);
        return u * u * (3.0f - 2.0f * u);
    }

    private record BlendSample(float weight, int primaryRgb, int accentRgb, SkyTheme theme,
                               Payloads.PresenceEntry entry) {}

    private static BlendSample dominantSample(Vec3 camera, List<Payloads.PresenceEntry> entries) {
        BlendSample best = null;
        for (var e : entries) {
            double dist = Math.sqrt(Math.pow(camera.x - e.x(), 2) + Math.pow(camera.z - e.z(), 2));
            if (dist > e.visualRadius()) continue;
            var prof = WorldPresenceProfile.resolve(e.actor(), e.phase());
            if (prof == null) continue;
            float radial = Mth.clamp(1.0f - (float) (dist / Math.max(1f, e.visualRadius())), 0f, 1f);
            float w = (float) (e.tierRank() * e.tierRank()) * radial / (float) (dist + 32.0);
            if (best == null || w > best.weight) {
                best = new BlendSample(w, prof.primaryRgb(), prof.accentRgb(), prof.theme(), e);
            }
        }
        return best;
    }

    public static void tick(Minecraft mc) {
        var cur = current();
        if (mc.level == null || mc.player == null || cur.entries().isEmpty() || othinusOwnsSky()) return;
        if (PresentationConfig.quality() == PresentationConfig.Quality.LOW) return;
        long now = mc.level.getGameTime();
        int interval = PresentationConfig.quality() == PresentationConfig.Quality.SHOWCASE ? 2 : 4;
        if (now % interval != 0) return;

        Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        var dom = dominantSample(cam, cur.entries());
        if (dom == null || dom.entry.tierRank() < 5) return;

        ParticleOptions particle = switch (dom.theme) {
            case CORONZON_QLIPHOTH_TREE, ADIKALIKA_RINGS -> ParticleTypes.ASH;
            case NEPHTHYS_STYX_RIBBONS -> ParticleTypes.END_ROD;
            case PRIEST_DHARMA_WHEEL, FIAMMA_BETHLEHEM_STAR, MARY_ALCHEMY_CIRCUIT -> ParticleTypes.WAX_ON;
            case CRC_SEVEN_HALOS, ALICE_WONDERLAND_DOORS, KAZAKIRI_AIM_PRISM -> ParticleTypes.ENCHANT;
            case BOLOGNA_VIOLET_MIST, ANNA_ROSE_MIST, MUT_SHADOW_GOLD -> ParticleTypes.WITCH;
            default -> ParticleTypes.SNOWFLAKE;
        };
        var rng = mc.level.getRandom();
        int count = dom.entry.tierRank() >= 7 ? 3 : dom.entry.tierRank() == 6 ? 2 : 1;
        for (int i = 0; i < count; i++) {
            double px = mc.player.getX() + (rng.nextDouble() - 0.5) * 34.0;
            double py = mc.player.getY() + 1.0 + rng.nextDouble() * 18.0;
            double pz = mc.player.getZ() + (rng.nextDouble() - 0.5) * 34.0;
            double vy = dom.theme == SkyTheme.NEPHTHYS_STYX_RIBBONS ? 0.095 : -0.028;
            mc.level.addParticle(particle, px, py, pz, (rng.nextDouble() - 0.5) * 0.03, vy, (rng.nextDouble() - 0.5) * 0.03);
        }
    }

    public static void fogColor(ViewportEvent.ComputeFogColor event) {
        if (!PresentationConfig.skyAtmosphereFx() || othinusOwnsSky()) return;
        var cur = current();
        if (cur.entries().isEmpty()) return;
        Vec3 cam = event.getCamera().getPosition();

        float totalW = 0f, sumR = 0f, sumG = 0f, sumB = 0f;
        for (var e : cur.entries()) {
            double dx = cam.x - e.x(), dz = cam.z - e.z();
            double dist = Math.sqrt(dx * dx + dz * dz);
            if (dist > e.visualRadius() || e.tierRank() < 5) continue;
            var prof = WorldPresenceProfile.resolve(e.actor(), e.phase());
            if (prof == null) continue;
            float fade = Mth.clamp(1.0f - (float) (dist / e.visualRadius()), 0f, 1f);
            float w = (e.tierRank() >= 7 ? 0.72f : e.tierRank() == 6 ? 0.58f : 0.36f) * fade;
            int rgb = prof.primaryRgb();
            sumR += (((rgb >> 16) & 0xFF) / 255f) * 0.38f * w;
            sumG += (((rgb >> 8) & 0xFF) / 255f) * 0.35f * w;
            sumB += ((rgb & 0xFF) / 255f) * 0.40f * w;
            totalW += w;
        }
        if (totalW <= 0.02f) return;
        float blend = Mth.clamp(totalW * 0.75f, 0f, 0.75f);
        event.setRed(Mth.lerp(blend, event.getRed(), sumR / totalW));
        event.setGreen(Mth.lerp(blend, event.getGreen(), sumG / totalW));
        event.setBlue(Mth.lerp(blend, event.getBlue(), sumB / totalW));
    }

    public static void renderFog(ViewportEvent.RenderFog event) {
        if (!PresentationConfig.skyAtmosphereFx() || othinusOwnsSky()) return;
        var cur = current();
        if (cur.entries().isEmpty()) return;
        Vec3 cam = event.getCamera().getPosition();
        var dom = dominantSample(cam, cur.entries());
        if (dom == null || dom.entry.tierRank() < 6) return;
        if (event.getMode() != FogRenderer.FogMode.FOG_SKY) return;
        event.setNearPlaneDistance(Math.min(event.getNearPlaneDistance(), 24f));
        event.setFarPlaneDistance(Math.min(event.getFarPlaneDistance(), dom.entry.tierRank() >= 7 ? 185f : 220f));
        event.setCanceled(true);
    }

    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) return;
        if (othinusOwnsSky()) return;
        var cur = current();
        if (cur.entries().isEmpty() && cur.clashes().isEmpty()) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;

        Vec3 cam = event.getCamera().getPosition();
        float age = (mc.level.getGameTime() % 24000L) + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var buffers = mc.renderBuffers().bufferSource();
        var pose = event.getPoseStack().last();
        int qualityLayers = PresentationConfig.quality().extraLayers;

        for (var e : cur.entries()) {
            Vec3 entityRel = new Vec3(e.x(), e.y(), e.z()).subtract(cam);
            double dist = entityRel.horizontalDistance();
            if (dist > e.visualRadius()) continue;
            var prof = WorldPresenceProfile.resolve(e.actor(), e.phase());
            if (prof == null) continue;
            float radialAlpha = Mth.clamp(1.15f - (float) (dist / e.visualRadius()), 0f, 1f);
            if (radialAlpha <= 0.02f) continue;
            renderTheme(buffers, pose, entityRel, prof, age, radialAlpha, qualityLayers);
        }

        for (var clash : cur.clashes()) {
            Vec3 midRel = new Vec3(clash.midX(), clash.midY(), clash.midZ()).subtract(cam);
            if (midRel.horizontalDistance() > 280.0) continue;
            drawPhaseClash(buffers, pose, midRel, clash, age);
        }

        buffers.endBatch(BioGrandMaterial.IRIS_SOLID_SCULPT);
        buffers.endBatch(BioGrandMaterial.DARK_SHEATH);
        if (BioGrandMaterial.glowEnabled()) {
            buffers.endBatch(BioGrandMaterial.HDR_BRIGHT_CORE);
        }
        BioCosmicShaders.endCosmicBatches(buffers);
    }

    // ---- Shared Monumental 3-Layer Builders ----

    private static int lerpRgb(int rgbA, int rgbB, float t) {
        t = Mth.clamp(t, 0f, 1f);
        int rA = (rgbA >> 16) & 0xFF, gA = (rgbA >> 8) & 0xFF, bA = rgbA & 0xFF;
        int rB = (rgbB >> 16) & 0xFF, gB = (rgbB >> 8) & 0xFF, bB = rgbB & 0xFF;
        int r = Math.round(Mth.lerp(t, rA, rB));
        int g = Math.round(Mth.lerp(t, gA, gB));
        int b = Math.round(Mth.lerp(t, bA, bB));
        return (r << 16) | (g << 8) | b;
    }

    /** Layer 1: 360-degree towering horizon atmospheric curtain ring with silky smooth azimuth gradient. */
    private static void drawHorizonCurtain(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                           double radius, double yLow, double yHigh, int segs,
                                           int rgbA, int rgbB, float alpha, float age) {
        var mc = Minecraft.getInstance();
        float dayScale = mc.level != null ? Mth.clamp(1.0f - mc.level.getSkyDarken(1.0f) * 0.42f, 0.48f, 1.0f) : 0.85f;
        var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        for (int i = 0; i < segs; i++) {
            double a0 = (i * 2.0 * Math.PI) / segs;
            double a1 = ((i + 1) * 2.0 * Math.PI) / segs;
            double r0 = radius + Math.sin(a0 * 3.0 + age * 0.02) * 5.0;
            double r1 = radius + Math.sin(a1 * 3.0 + age * 0.02) * 5.0;
            Vec3 b0 = anchor.add(Math.cos(a0) * r0, yLow, Math.sin(a0) * r0);
            Vec3 b1 = anchor.add(Math.cos(a1) * r1, yLow, Math.sin(a1) * r1);
            double wave0 = yHigh + Math.cos(a0 * 2.0 + age * 0.035) * 7.5;
            double wave1 = yHigh + Math.cos(a1 * 2.0 + age * 0.035) * 7.5;
            Vec3 t0 = anchor.add(Math.cos(a0) * (r0 + 10.0), wave0, Math.sin(a0) * (r0 + 10.0));
            Vec3 t1 = anchor.add(Math.cos(a1) * (r1 + 10.0), wave1, Math.sin(a1) * (r1 + 10.0));
            float fade = alpha * dayScale * skyFade(b0.lerp(b1, 0.5));
            if (fade <= 0.01f) continue;

            float mix0 = 0.5f + 0.5f * Mth.sin((float) (a0 * 2.0 + age * 0.012f));
            float mix1 = 0.5f + 0.5f * Mth.sin((float) (a1 * 2.0 + age * 0.012f));
            int rgb0 = lerpRgb(rgbA, rgbB, mix0);
            int rgb1 = lerpRgb(rgbA, rgbB, mix1);
            int cb0 = BioGrandMaterial.argb(rgb0, fade * 0.34f, b0);
            int cb1 = BioGrandMaterial.argb(rgb1, fade * 0.34f, b1);
            int ct0 = BioGrandMaterial.argb(rgb0, 0.0f, t0);
            int ct1 = BioGrandMaterial.argb(rgb1, 0.0f, t1);

            sheath.addVertex(pose, (float) b0.x, (float) b0.y, (float) b0.z).setColor(cb0);
            sheath.addVertex(pose, (float) b1.x, (float) b1.y, (float) b1.z).setColor(cb1);
            sheath.addVertex(pose, (float) t1.x, (float) t1.y, (float) t1.z).setColor(ct1);

            sheath.addVertex(pose, (float) b0.x, (float) b0.y, (float) b0.z).setColor(cb0);
            sheath.addVertex(pose, (float) t1.x, (float) t1.y, (float) t1.z).setColor(ct1);
            sheath.addVertex(pose, (float) t0.x, (float) t0.y, (float) t0.z).setColor(ct0);
        }
    }

    /** Layer 2: Orbiting 3D sculpted stone/crystal monolith slabs adding tangible foreground/midground parallax. */
    private static void drawLevitatingMonoliths(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                                int count, double radius, double yBase, double ySpan,
                                                int solidRgb, int rimRgb, float spinSpeed, float age, float alpha) {
        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        for (int i = 0; i < count; i++) {
            double ang = i * (2.0 * Math.PI / count) + age * spinSpeed;
            double r = radius + (i % 3) * 10.5;
            double y = yBase + ((i * 7) % 11) * (ySpan / 11.0) + Math.sin(age * 0.05 + i * 1.4) * 2.2;
            Vec3 c = anchor.add(Math.cos(ang) * r, y, Math.sin(ang) * r);
            float f = skyFade(c) * alpha;
            if (f <= 0.05f) continue;
            Vec3 fwd = new Vec3(-Math.sin(ang), 0.15, Math.cos(ang)).normalize();
            Vec3 right = GrandMeshKit.orthoA(fwd);
            Vec3 up = fwd.cross(right).normalize();
            int cFront = BioGrandMaterial.shadeAnalytical(fwd.x, 0.6, fwd.z, c, solidRgb, rimRgb, 1.9, f);
            int cSide = BioGrandMaterial.shadeAnalytical(right.x, 0.3, right.z, c, solidRgb, 0x10131e, 1.5, f);
            int cTop = BioGrandMaterial.shadeAnalytical(0, 1, 0, c, rimRgb, 0xffffff, 2.0, f);
            double w = 0.75 + (i % 3) * 0.35;
            double h = 1.9 + (i % 4) * 0.85;
            GrandMeshKit.drawOrientedSlab(solid, pose, c, fwd, right, up, w, h, w * 0.65, cFront, cSide, cTop);
        }
    }

    /** Layer 2b: Soaring translucent light pillars anchoring zenith rings to the horizon below. */
    private static void drawVerticalLightPillars(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                                 int count, double radius, double yLow, double yHigh,
                                                 double halfWidth, int rgb, int coreRgb, float spinSpeed,
                                                 float age, float alpha) {
        var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        var hdr = BioGrandMaterial.glowEnabled() ? buffers.getBuffer(BioGrandMaterial.HDR_BRIGHT_CORE) : null;
        for (int i = 0; i < count; i++) {
            double ang = i * (2.0 * Math.PI / count) + age * spinSpeed;
            Vec3 dir = new Vec3(Math.cos(ang), 0, Math.sin(ang));
            Vec3 side = new Vec3(-dir.z, 0, dir.x).scale(halfWidth);
            Vec3 bot = anchor.add(dir.scale(radius)).add(0, yLow, 0);
            Vec3 top = anchor.add(dir.scale(radius * 0.92)).add(0, yHigh, 0);
            float f = alpha * skyFade(bot);
            if (f <= 0.02f) continue;
            GrandMeshKit.quadGrad(sheath, pose, bot.subtract(side), bot.add(side), top.add(side), top.subtract(side),
                    BioGrandMaterial.argb(rgb, f * 0.38f, bot), BioGrandMaterial.argb(rgb, 0.0f, top));
            if (hdr != null) {
                Vec3 coreS = side.scale(0.28);
                GrandMeshKit.quadGrad(hdr, pose, bot.subtract(coreS), bot.add(coreS), top.add(coreS), top.subtract(coreS),
                        BioGrandMaterial.emissiveArgb(coreRgb, f * 0.55f, bot),
                        BioGrandMaterial.emissiveArgb(rgb, 0.0f, top));
            }
        }
    }

    private static void renderTheme(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                    WorldPresenceProfile.Entry prof, float age, float alpha, int qualityLayers) {
        int primary = prof.primaryRgb();
        int accent = prof.accentRgb();
        switch (prof.theme()) {
            case OTHINUS_SPLIT_AURORA -> drawOthinusSplitAurora(buffers, pose, anchor, primary, accent, age, alpha);
            case PRIEST_DHARMA_WHEEL -> drawPriestDharmaWheel(buffers, pose, anchor, primary, accent, age, alpha);
            case NEPHTHYS_STYX_RIBBONS -> drawNephthysStyxRibbons(buffers, pose, anchor, primary, accent, age, alpha, qualityLayers);
            case NIANG_CONSTELLATION_COMPASS -> drawNiangCompass(buffers, pose, anchor, primary, accent, age, alpha);
            case AIWASS_PLATINUM_SLIT -> drawAiwassSkySlit(buffers, pose, anchor, primary, accent, age, alpha);
            case CORONZON_QLIPHOTH_TREE -> drawCoronzonTree(buffers, pose, anchor, primary, accent, age, alpha);
            case ADIKALIKA_RINGS -> drawAdikalikaRings(buffers, pose, anchor, primary, accent, age, alpha);
            case ALICE_WONDERLAND_DOORS -> drawAliceSkyMirage(buffers, pose, anchor, primary, accent, age, alpha);
            case CRC_SEVEN_HALOS -> drawCrcSevenHalos(buffers, pose, anchor, primary, accent, age, alpha);
            case KINGSFORD_THEOSOPHY_STARS -> drawTheosophyStarfield(buffers, pose, anchor, primary, accent, age, alpha);
            case FIAMMA_BETHLEHEM_STAR -> drawBethlehemStar(buffers, pose, anchor, primary, accent, age, alpha);
            case ALEISTER_KABBALAH_GRID -> drawKabbalahGrid(buffers, pose, anchor, primary, accent, age, alpha);
            case WHITE_WINGS_CYCLONE -> drawWhiteWingsCyclone(buffers, pose, anchor, primary, accent, age, alpha);
            case TOUMA_DRAGON_STORM -> drawDragonVortex(buffers, pose, anchor, primary, accent, age, alpha);
            case OLLERUS_NORSE_THRONE -> drawNorseThroneSky(buffers, pose, anchor, primary, accent, age, alpha);
            case OTHINUS_FADING_SHARDS -> drawFadingShards(buffers, pose, anchor, primary, accent, age, alpha);
            case ANNA_ROSE_MIST -> drawRoseMistHalo(buffers, pose, anchor, primary, accent, age, alpha);
            case KAZAKIRI_AIM_PRISM -> drawAimPrism(buffers, pose, anchor, primary, accent, age, alpha);
            case ARADIA_MOON_HALO -> drawCrimsonMoon(buffers, pose, anchor, primary, accent, age, alpha);
            case BOLOGNA_VIOLET_MIST -> drawVioletMist(buffers, pose, anchor, primary, accent, age, alpha);
            case MARY_ALCHEMY_CIRCUIT -> drawAlchemyArmillary(buffers, pose, anchor, primary, accent, age, alpha);
            case TRISMEGISTUS_EMERALD_CLOCK -> drawEmeraldClockwork(buffers, pose, anchor, primary, accent, age, alpha);
            case MUT_SHADOW_GOLD -> drawShadowEclipse(buffers, pose, anchor, primary, accent, age, alpha);
            default -> drawT4LocalizedAura(buffers, pose, anchor, prof, age, alpha);
        }
    }

    // ---- Flagship T7 Themes ----

    private static void drawOthinusSplitAurora(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                               int pRgb, int aRgb, float age, float alpha) {
        drawHorizonCurtain(buffers, pose, anchor, 138, 2, 74, 28, pRgb, aRgb, alpha * 0.85f, age);
        drawLevitatingMonoliths(buffers, pose, anchor, 14, 52, 12, 34, 0x261f47, 0xd8d2ff, 0.004f, age, alpha);

        Vec3 sky = anchor.add(0, 114, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, new Vec3(0.08, 1.0, 0.14),
                74, 116, 1.8, 36, age * 0.012f, pRgb, 0xd8d2ff, false, a * 0.85f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky.add(0, -16, 0), new Vec3(-0.14, 1.0, 0.12),
                52, 80, 1.2, 32, -age * 0.016f, aRgb, 0xffe09e, false, a * 0.80f);

        Vec3 rSide = new Vec3(18, 0, 0), rUp = new Vec3(0, 18, 0);
        BioCosmicShaders.quadRefraction(buffers, pose,
                sky.subtract(rSide).subtract(rUp), sky.add(rSide).subtract(rUp),
                sky.add(rSide).add(rUp), sky.subtract(rSide).add(rUp),
                0f, 0f, 1f, 1f, 0xb8adff, a * 0.65f);

        var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        for (int i = -7; i < 7; i++) {
            double x0 = i * 24.0, x1 = (i + 1) * 24.0;
            double zOff = Math.sin(i * 0.7 + age * 0.03) * 16.0;
            Vec3 b0 = sky.add(x0, -36, zOff);
            Vec3 b1 = sky.add(x1, -36, Math.sin((i + 1) * 0.7 + age * 0.03) * 16.0);
            int rgb = (i & 1) == 0 ? pRgb : aRgb;
            GrandMeshKit.quadGrad(sheath, pose, b0, b1, b1.add(0, 72, 6), b0.add(0, 72, 6),
                    BioGrandMaterial.argb(rgb, a * 0.48f, b0), BioGrandMaterial.argb(rgb, 0f, b0.add(0, 72, 0)));
        }
    }

    private static void drawPriestDharmaWheel(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                              int pRgb, int aRgb, float age, float alpha) {
        drawHorizonCurtain(buffers, pose, anchor, 134, 2, 68, 28, pRgb, aRgb, alpha * 0.82f, age);
        drawVerticalLightPillars(buffers, pose, anchor, 8, 84, 2, 86, 1.35, pRgb, 0xfff3b0, 0.005f, age, alpha * 0.85f);
        drawLevitatingMonoliths(buffers, pose, anchor, 12, 46, 10, 28, 0x5c3e12, 0xffd166, -0.005f, age, alpha);

        Vec3 sky = anchor.add(0, 106, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        Vec3 tilt = new Vec3(0.24, 0.94, -0.22).normalize();
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, tilt, 78, 108, 2.2, 36, age * 0.014f, pRgb, 0xfff3b0, true, a * 0.92f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, tilt, 38, 54, 1.3, 28, -age * 0.02f, aRgb, pRgb, true, a * 0.86f);
        BioFlipbookParticles.ring(buffers, pose, sky.add(tilt.scale(-2.0)), tilt,
                74.0, BioFlipbookParticles.Atlas.SACRED_SIGIL, (age * 0.02f) % 1f, age * 0.014f, 0xffe082, a * 0.80f, true);

        Vec3 u = GrandMeshKit.orthoA(tilt), v = tilt.cross(u).normalize();
        for (int s = 0; s < 12; s++) {
            double ang = s * (Math.PI / 6.0) + age * 0.014f;
            Vec3 dir = u.scale(Math.cos(ang)).add(v.scale(Math.sin(ang)));
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose,
                    List.of(sky.add(dir.scale(24)), sky.add(dir.scale(92))),
                    2.2, 1.5, pRgb, 0x3b2209, 0xfff3b0, a * 0.86f);
        }
    }

    private static void drawNephthysStyxRibbons(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                                int pRgb, int aRgb, float age, float alpha, int extraLayers) {
        drawHorizonCurtain(buffers, pose, anchor, 132, 2, 70, 28, pRgb, aRgb, alpha * 0.80f, age);
        drawVerticalLightPillars(buffers, pose, anchor, 10, 74, 2, 92, 0.95, pRgb, 0xffffff, -0.006f, age, alpha * 0.78f);

        Vec3 sky = anchor.add(0, 104, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky.add(0, 16, 0), new Vec3(0, 1, 0),
                66, 98, 1.6, 36, -age * 0.015f, pRgb, aRgb, false, a * 0.84f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky.add(0, -10, 0), new Vec3(0.12, 1, -0.10),
                40, 56, 1.0, 28, age * 0.022f, aRgb, 0xffffff, false, a * 0.78f);
        int ribbons = extraLayers > 1 ? 24 : 16;
        for (int i = 0; i < ribbons; i++) {
            double ang = i * (Math.PI * 2.0 / ribbons) + age * 0.008f;
            double r = 42.0 + (i % 4) * 16.0;
            Vec3 base = anchor.add(Math.cos(ang) * r, 10.0 + (i % 3) * 8.0, Math.sin(ang) * r);
            Vec3 mid = base.add(Math.sin(age * 0.05 + i) * 8.5, 52.0, Math.cos(age * 0.05 + i) * 8.5);
            Vec3 top = mid.add(0, 62.0, 0);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(base, mid, top),
                    1.45, 0.45, aRgb, 0x163847, pRgb, a * 0.74f);
        }
    }

    private static void drawNiangCompass(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                         int pRgb, int aRgb, float age, float alpha) {
        drawHorizonCurtain(buffers, pose, anchor, 136, 2, 66, 28, pRgb, aRgb, alpha * 0.78f, age);
        drawVerticalLightPillars(buffers, pose, anchor, 8, 88, 2, 96, 1.15, aRgb, 0xfff6cf, 0.004f, age, alpha * 0.80f);

        Vec3 sky = anchor.add(0, 110, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, new Vec3(0, 1, 0),
                86, 118, 1.6, 36, age * 0.01f, pRgb, 0xfff6cf, true, a * 0.90f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky.add(0, -10, 0), new Vec3(0, 1, 0),
                52, 70, 1.2, 32, -age * 0.022f, aRgb, 0xd4fff0, true, a * 0.84f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky.add(0, -20, 0), new Vec3(0, 1, 0),
                24, 34, 0.9, 24, age * 0.030f, pRgb, 0xffffff, true, a * 0.80f);
        BioFlipbookParticles.ring(buffers, pose, sky.add(0, -22, 0), new Vec3(0, 1, 0),
                78.0, BioFlipbookParticles.Atlas.SACRED_SIGIL, (age * 0.02f) % 1f, age * 0.012f, pRgb, a * 0.84f, true);
    }

    // ---- Flagship T6 Themes ----

    private static void drawAiwassSkySlit(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                          int pRgb, int aRgb, float age, float alpha) {
        drawHorizonCurtain(buffers, pose, anchor, 124, 2, 58, 24, aRgb, pRgb, alpha * 0.72f, age);
        Vec3 sky = anchor.add(0, 108, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        Vec3 p0 = sky.add(-110, -18, -14), p1 = sky.add(110, 26, 14);
        Vec3 w = new Vec3(0, 18, 0);
        BioCosmicShaders.quadRefraction(buffers, pose, p0.subtract(w), p1.subtract(w), p1.add(w), p0.add(w),
                0f, 0f, 1f, 1f, aRgb, a * 0.78f);
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(p0, sky, p1),
                2.8, 1.8, pRgb, 0x203554, 0xffffff, a * 0.92f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, new Vec3(0.4, 0.85, 0.3).normalize(),
                42, 56, 1.1, 28, age * 0.024f, pRgb, aRgb, false, a * 0.78f);
    }

    private static void drawCoronzonTree(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                         int pRgb, int aRgb, float age, float alpha) {
        drawHorizonCurtain(buffers, pose, anchor, 128, 2, 64, 26, pRgb, aRgb, alpha * 0.84f, age);
        drawVerticalLightPillars(buffers, pose, anchor, 6, 72, 2, 84, 1.1, pRgb, 0xff8095, 0.004f, age, alpha * 0.76f);

        Vec3 crown = anchor.add(0, 118, 0);
        float a = alpha * skyFade(crown);
        if (a <= 0.01f) return;

        // Colossal inverted Qliphoth trunk (root apex overhead down to Y+22)
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose,
                List.of(crown.add(0, 46, 0), crown, crown.add(0, -88, 0)),
                4.2, 2.2, pRgb, aRgb, 0xff94a8, a * 0.92f);

        // 10 glowing Qliphoth Sephiroth/Abyss spheres + connecting energy branches
        Vec3[] nodes = {
                crown.add(0, 32, 0),
                crown.add(-24, 18, -8), crown.add(24, 18, 8),
                crown.add(-18, -4, 14), crown.add(18, -4, -14),
                crown.add(0, -18, 0),
                crown.add(-26, -36, -6), crown.add(26, -36, 6),
                crown.add(0, -56, 0), crown.add(0, -82, 0)
        };
        for (int i = 0; i < nodes.length; i++) {
            Vec3 n = nodes[i];
            double sphR = (i == 0 || i == 5 || i == 9) ? 4.2 : 2.8;
            GrandMeshKit.sculptedSphere(buffers, pose, n, sphR, 8, 14, aRgb, 0xff8095, true, false, a * 0.88f);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(crown.add(0, -i * 6.0, 0), n),
                    1.3, 0.65, pRgb, aRgb, 0xffa6b8, a * 0.82f);
        }
        for (int i = 0; i < 12; i++) {
            double ang = i * (Math.PI * 2.0 / 12.0) + age * 0.006f;
            double len = 46.0 + (i % 3) * 18.0;
            Vec3 root = crown.add(0, 12 - (i % 3) * 14.0, 0);
            Vec3 tip = root.add(Math.cos(ang) * len, 32.0 + (i % 2) * 16.0, Math.sin(ang) * len);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose,
                    List.of(root, root.lerp(tip, 0.5).add(0, -6, 0), tip),
                    1.9, 0.65, pRgb, aRgb, 0xff99aa, a * 0.80f);
        }
    }

    private static void drawAdikalikaRings(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                           int pRgb, int aRgb, float age, float alpha) {
        drawHorizonCurtain(buffers, pose, anchor, 126, 2, 62, 24, pRgb, aRgb, alpha * 0.80f, age);
        Vec3 sky = anchor.add(0, 106, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, new Vec3(0.35, 1, 0),
                64, 84, 1.5, 32, age * 0.02f, pRgb, 0xffe49e, true, a * 0.88f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, new Vec3(-0.35, 1, 0.3),
                68, 88, 1.5, 32, -age * 0.024f, aRgb, pRgb, false, a * 0.84f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, new Vec3(0, 1, -0.35),
                48, 64, 1.2, 28, age * 0.03f, pRgb, 0xffffff, true, a * 0.82f);
    }

    private static void drawAliceSkyMirage(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                           int pRgb, int aRgb, float age, float alpha) {
        drawHorizonCurtain(buffers, pose, anchor, 124, 2, 60, 26, pRgb, aRgb, alpha * 0.78f, age);
        Vec3 sky = anchor.add(0, 72, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        for (int i = 0; i < 12; i++) {
            double ang = i * (Math.PI / 6.0) + age * 0.008f;
            double r = 44.0 + (i % 3) * 18.0;
            Vec3 pos = sky.add(Math.cos(ang) * r, -16.0 + (i % 4) * 11.0 + Math.sin(age * 0.04 + i) * 6.0, Math.sin(ang) * r);
            Vec3 right = new Vec3(-Math.sin(ang), 0, Math.cos(ang)).scale(4.6);
            Vec3 up = new Vec3(0, 9.6, 0);
            int rgb = (i & 1) == 0 ? pRgb : aRgb;
            BioCosmicShaders.quadCosmicPortal(buffers, pose,
                    pos.subtract(right), pos.add(right), pos.add(right).add(up), pos.subtract(right).add(up),
                    0f, 0f, 1f, 1f, rgb, 0xffffff, a * 0.72f);
        }
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky.add(0, 24, 0), new Vec3(0, 1, 0),
                56, 72, 1.1, 32, age * 0.012f, pRgb, aRgb, false, a * 0.75f);
    }

    private static void drawCrcSevenHalos(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                          int pRgb, int aRgb, float age, float alpha) {
        drawHorizonCurtain(buffers, pose, anchor, 130, 2, 62, 26, pRgb, aRgb, alpha * 0.76f, age);
        Vec3 sky = anchor.add(0, 112, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        for (int i = 0; i < 7; i++) {
            double inner = 26.0 + i * 12.5;
            Vec3 norm = new Vec3(Math.sin(i * 0.9) * 0.28, 1.0, Math.cos(i * 0.9) * 0.28).normalize();
            float spin = (i % 2 == 0 ? 1f : -1f) * age * (0.010f + i * 0.003f);
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky.add(0, -i * 3.5, 0), norm,
                    inner, inner + 5.6, 0.85, 32, spin, i % 2 == 0 ? pRgb : aRgb, 0xffffff, i % 2 == 0, a * 0.78f);

            // Orbiting sculpted planetary orb on each concentric halo
            Vec3 e1 = GrandMeshKit.orthoA(norm), e2 = norm.cross(e1).normalize();
            double orbAng = spin * 2.2 + i * 1.1;
            Vec3 orbCenter = sky.add(0, -i * 3.5, 0).add(e1.scale(Math.cos(orbAng) * (inner + 2.8)))
                    .add(e2.scale(Math.sin(orbAng) * (inner + 2.8)));
            GrandMeshKit.sculptedSphere(buffers, pose, orbCenter, 3.2 + (i % 3) * 0.8, 8, 14,
                    PLANET_SOLID[i], PLANET_CORE[i], false, i == 3, a * 0.90f);
        }
    }

    private static void drawTheosophyStarfield(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                               int pRgb, int aRgb, float age, float alpha) {
        drawHorizonCurtain(buffers, pose, anchor, 126, 2, 54, 24, pRgb, aRgb, alpha * 0.65f, age);
        Vec3 sky = anchor.add(0, 108, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, new Vec3(0, 1, 0),
                68, 86, 0.9, 32, age * 0.009f, pRgb, aRgb, false, a * 0.76f);
        var hdr = buffers.getBuffer(BioGrandMaterial.HDR_BRIGHT_CORE);
        for (int i = 0; i < 42; i++) {
            double ang = i * 2.39996 + age * 0.004f;
            double r = 24.0 + (i % 7) * 12.5;
            Vec3 star = sky.add(Math.cos(ang) * r, (i % 5 - 2) * 7.0, Math.sin(ang) * r);
            double d = (i % 4 == 0 ? 1.7 : 0.9);
            int col = BioGrandMaterial.argb(i % 3 == 0 ? pRgb : aRgb, a * 0.82f, star);
            GrandMeshKit.quad(hdr, pose, star.add(-d, 0, 0), star.add(0, d, 0), star.add(d, 0, 0), star.add(0, -d, 0), col);
        }
    }

    // ---- Flagship T5 & T4 Themes ----

    private static void drawBethlehemStar(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                          int pRgb, int aRgb, float age, float alpha) {
        drawHorizonCurtain(buffers, pose, anchor, 104, 2, 48, 22, pRgb, aRgb, alpha * 0.68f, age);
        Vec3 star = anchor.add(0, 88, 0);
        float a = alpha * skyFade(star);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, star, new Vec3(0, 1, 0),
                30, 44, 1.3, 28, age * 0.025f, pRgb, aRgb, true, a * 0.90f);
        BioFlipbookParticles.ring(buffers, pose, star, new Vec3(0, 1, 0),
                42.0, BioFlipbookParticles.Atlas.SACRED_SIGIL, (age * 0.03f) % 1f, -age * 0.02f, pRgb, a * 0.86f, true);
        BioFlipbookParticles.billboard(buffers, pose, star, star, 22.0, age * 0.02f,
                BioFlipbookParticles.Atlas.STARDUST_GLOW, (age * 0.02f) % 1f, aRgb, a * 0.86f, true);
        // 4 sweeping 90m Bethlehem cross beams
        Vec3[] dirs = {
                new Vec3(1, 0, 0), new Vec3(-1, 0, 0),
                new Vec3(0, 0, 1), new Vec3(0, 0, -1)
        };
        for (Vec3 d : dirs) {
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose,
                    List.of(star, star.add(d.scale(84.0)).add(0, -14.0, 0)),
                    2.6, 0.55, pRgb, 0x422a06, aRgb, a * 0.84f);
        }
    }

    private static void drawKabbalahGrid(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                         int pRgb, int aRgb, float age, float alpha) {
        drawHorizonCurtain(buffers, pose, anchor, 98, 2, 44, 20, pRgb, aRgb, alpha * 0.62f, age);
        Vec3 sky = anchor.add(0, 74, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        for (int i = 0; i < 6; i++) {
            double ang = i * Math.PI / 3.0 + age * 0.01f;
            Vec3 rim = sky.add(Math.cos(ang) * 48.0, 0, Math.sin(ang) * 48.0);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(sky, rim),
                    1.0, 0.6, pRgb, 0x0e3b25, aRgb, a * 0.78f);
        }
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, new Vec3(0, 1, 0),
                40, 50, 0.85, 28, -age * 0.018f, pRgb, aRgb, false, a * 0.78f);
    }

    private static void drawWhiteWingsCyclone(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                              int pRgb, int aRgb, float age, float alpha) {
        drawLevitatingMonoliths(buffers, pose, anchor, 10, 26, 6, 22, 0xb8c4d9, 0xffffff, 0.015f, age, alpha * 0.85f);
        Vec3 sky = anchor.add(0, 70, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, new Vec3(0.15, 1, 0),
                30, 44, 0.9, 28, age * 0.045f, pRgb, aRgb, false, a * 0.82f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky.add(0, -16, 0), new Vec3(-0.15, 1, 0.1),
                20, 30, 0.7, 24, -age * 0.055f, aRgb, pRgb, false, a * 0.76f);
    }

    private static void drawDragonVortex(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                         int pRgb, int aRgb, float age, float alpha) {
        drawLevitatingMonoliths(buffers, pose, anchor, 8, 24, 5, 18, 0x164a66, 0x8ce8ff, 0.012f, age, alpha * 0.80f);
        Vec3 sky = anchor.add(0, 68, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        for (int i = 0; i < 8; i++) {
            double ang = i * Math.PI * 0.25 + age * 0.032f;
            Vec3 p0 = sky.add(Math.cos(ang) * 16, -22, Math.sin(ang) * 16);
            Vec3 p1 = sky.add(Math.cos(ang + 0.7) * 38, 12, Math.sin(ang + 0.7) * 38);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(p0, p1),
                    1.35, 0.55, pRgb, 0x0b2a3b, aRgb, a * 0.80f);
        }
    }

    private static void drawNorseThroneSky(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                           int pRgb, int aRgb, float age, float alpha) {
        Vec3 sky = anchor.add(0, 74, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, new Vec3(0, 1, 0),
                32, 46, 1.0, 28, age * 0.018f, pRgb, aRgb, false, a * 0.82f);
        BioFlipbookParticles.ring(buffers, pose, sky, new Vec3(0, 1, 0),
                28.0, BioFlipbookParticles.Atlas.SACRED_SIGIL, (age * 0.02f) % 1f, age * 0.015f, aRgb, a * 0.76f, true);
    }

    private static void drawFadingShards(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                         int pRgb, int aRgb, float age, float alpha) {
        Vec3 sky = anchor.add(0, 62, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        for (int i = 0; i < 14; i++) {
            double ang = i * (Math.PI / 7.0) + age * 0.014f;
            Vec3 p = sky.add(Math.cos(ang) * 38, Math.sin(age * 0.06 + i) * 7, Math.sin(ang) * 38);
            GrandMeshKit.quadGrad(sheath, pose, p.add(-2.4, -3.5, 0), p.add(2.4, -1.2, 0), p.add(1.8, 4.5, 0), p.add(-2.8, 2.2, 0),
                    BioGrandMaterial.argb(pRgb, a * 0.62f, p), BioGrandMaterial.argb(aRgb, a * 0.34f, p));
        }
    }

    private static void drawRoseMistHalo(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                         int pRgb, int aRgb, float age, float alpha) {
        Vec3 halo = anchor.add(0, 48, 0);
        float a = alpha * skyFade(halo);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, halo, new Vec3(0.18, 1, -0.18),
                24, 35, 0.85, 24, -age * 0.022f, pRgb, aRgb, false, a * 0.76f);
    }

    private static void drawAimPrism(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                     int pRgb, int aRgb, float age, float alpha) {
        Vec3 halo = anchor.add(0, 56, 0);
        float a = alpha * skyFade(halo);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, halo, new Vec3(0, 1, 0),
                28, 39, 0.75, 24, age * 0.028f, pRgb, aRgb, false, a * 0.78f);
    }

    private static void drawCrimsonMoon(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                        int pRgb, int aRgb, float age, float alpha) {
        Vec3 moon = anchor.add(0, 78, 0);
        float a = alpha * skyFade(moon);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, moon, new Vec3(0, 1, 0),
                22, 36, 1.3, 28, age * 0.012f, pRgb, aRgb, false, a * 0.84f);
    }

    private static void drawVioletMist(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                       int pRgb, int aRgb, float age, float alpha) {
        Vec3 halo = anchor.add(0, 42, 0);
        float a = alpha * skyFade(halo);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, halo, new Vec3(-0.2, 1, 0.15),
                22, 32, 0.85, 22, age * 0.02f, pRgb, aRgb, false, a * 0.74f);
    }

    private static void drawAlchemyArmillary(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                             int pRgb, int aRgb, float age, float alpha) {
        Vec3 halo = anchor.add(0, 54, 0);
        float a = alpha * skyFade(halo);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, halo, new Vec3(0.4, 1, 0),
                24, 30, 0.75, 24, age * 0.03f, pRgb, aRgb, true, a * 0.82f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, halo, new Vec3(0, 1, 0.4),
                30, 36, 0.75, 24, -age * 0.025f, aRgb, pRgb, true, a * 0.80f);
    }

    private static void drawEmeraldClockwork(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                             int pRgb, int aRgb, float age, float alpha) {
        Vec3 halo = anchor.add(0, 58, 0);
        float a = alpha * skyFade(halo);
        if (a <= 0.01f) return;
        for (int i = 0; i < 3; i++) {
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, halo.add(0, i * 6.5, 0), new Vec3(0, 1, 0),
                    18 + i * 9, 22 + i * 9, 0.7, 24, (i % 2 == 0 ? 1 : -1) * age * 0.026f, pRgb, aRgb, true, a * 0.80f);
        }
    }

    private static void drawShadowEclipse(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                          int pRgb, int aRgb, float age, float alpha) {
        Vec3 halo = anchor.add(0, 60, 0);
        float a = alpha * skyFade(halo);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, halo, new Vec3(0.1, 1, -0.1),
                24, 38, 1.1, 26, age * 0.018f, pRgb, aRgb, true, a * 0.82f);
    }

    private static void drawT4LocalizedAura(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                            WorldPresenceProfile.Entry prof, float age, float alpha) {
        Vec3 base = anchor.add(0, 0.18, 0);
        float a = alpha * skyFade(base) * 0.78f;
        if (a <= 0.01f) return;
        GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, base, 5.2 + prof.tierRank() * 0.38,
                false, null, age, prof.primaryRgb(), 0x10131f, prof.accentRgb(), a);
        Vec3 crown = anchor.add(0, 14.0, 0);
        if (skyFade(crown) > 0.1f) {
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, crown, new Vec3(0, 1, 0),
                    7.5, 10.5, 0.4, 22, age * 0.03f, prof.primaryRgb(), prof.accentRgb(), false, a * 0.80f);
        }
    }

    private static void drawPhaseClash(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 midRel,
                                       Payloads.ClashPair clash, float age) {
        float fade = clash.intensity() * skyFade(midRel.add(0, 32, 0));
        if (fade <= 0.02f) return;
        Vec3 dir = new Vec3(clash.dirX(), 0, clash.dirZ()).normalize();
        Vec3 across = new Vec3(-dir.z, 0, dir.x);
        var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        var hdr = BioGrandMaterial.glowEnabled() ? buffers.getBuffer(BioGrandMaterial.HDR_BRIGHT_CORE) : null;
        int segments = 14;
        double halfSpan = 82.0;
        Vec3 prev = null;
        for (int i = 0; i <= segments; i++) {
            double u = (double) i / segments;
            double along = (u - 0.5) * halfSpan * 2.0;
            double zig = Math.sin(i * 2.4 + age * 0.14) * 5.2;
            Vec3 cur = midRel.add(dir.scale(along)).add(across.scale(zig)).add(0, 4.0 + u * 116.0 + Math.cos(i * 1.9) * 6.0, 0);
            if (prev != null) {
                Vec3 wallTop = new Vec3(0, 38.0, 0);
                int colA = BioGrandMaterial.argb(clash.rgbA(), fade * 0.72f, prev);
                int colB = BioGrandMaterial.argb(clash.rgbB(), fade * 0.72f, cur);
                GrandMeshKit.quadGrad(sheath, pose, prev, cur, cur.add(wallTop), prev.add(wallTop), colA, colB);
                BioCosmicShaders.quadRefraction(buffers, pose, prev.subtract(0, 4, 0), cur.subtract(0, 4, 0),
                        cur.add(0, 18, 0), prev.add(0, 18, 0), 0f, 0f, 1f, 1f, 0xffffff, fade * 0.55f);
                if (hdr != null) {
                    Vec3 coreW = new Vec3(0, 2.2, 0);
                    int hot = BioGrandMaterial.emissiveArgb(0xffffff, fade * 0.90f, prev);
                    GrandMeshKit.quad(hdr, pose, prev, cur, cur.add(coreW), prev.add(coreW), hot);
                }
                if ((i & 1) == 0) {
                    Vec3 wingL = cur.add(across.scale(-28.0)).add(0, -14.0, 0);
                    Vec3 wingR = cur.add(across.scale(28.0)).add(0, -14.0, 0);
                    SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(wingL, cur, wingR),
                            1.1, 0.45, clash.rgbA(), 0x160a24, clash.rgbB(), fade * 0.76f);
                }
            }
            prev = cur;
        }
    }

    private WorldPresenceSky() {}
}
