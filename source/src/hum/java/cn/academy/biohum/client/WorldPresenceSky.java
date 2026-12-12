package cn.academy.biohum.client;

import cn.academy.biohum.Payloads;
import cn.academy.biohum.PresentationConfig;
import cn.academy.biohum.WorldPresenceProfile;
import cn.academy.biohum.WorldPresenceProfile.SkyTheme;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
 * Character- and phase-specific 360-degree sky-dome megastructure, fog atmosphere, and Phase Clash renderer
 * for active T4-T7 WorldPresence entries. Yields to OthinusSky when NT9 OthinusRewrite owns the sky, and
 * enforces < 4m near-camera alpha fade plus elevated sky framing (Y+35..Y+220) so gameplay stays crisp.
 */
public final class WorldPresenceSky {
    private static ClientLevel seenLevel;
    private static Payloads.WorldPresenceState state = Payloads.WorldPresenceState.empty();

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
            float vol = arrival.tierRank() >= 7 ? 0.55f : 0.40f;
            float pitch = arrival.tierRank() >= 7 ? 0.55f : 0.72f;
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
        int interval = PresentationConfig.quality() == PresentationConfig.Quality.SHOWCASE ? 3 : 6;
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
        double px = mc.player.getX() + (rng.nextDouble() - 0.5) * 26.0;
        double py = mc.player.getY() + 1.5 + rng.nextDouble() * 14.0;
        double pz = mc.player.getZ() + (rng.nextDouble() - 0.5) * 26.0;
        double vy = dom.theme == SkyTheme.NEPHTHYS_STYX_RIBBONS ? 0.08 : -0.025;
        mc.level.addParticle(particle, px, py, pz, (rng.nextDouble() - 0.5) * 0.02, vy, (rng.nextDouble() - 0.5) * 0.02);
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
            float w = (e.tierRank() >= 7 ? 0.68f : e.tierRank() == 6 ? 0.54f : 0.34f) * fade;
            int rgb = prof.primaryRgb();
            sumR += (((rgb >> 16) & 0xFF) / 255f) * 0.34f * w;
            sumG += (((rgb >> 8) & 0xFF) / 255f) * 0.32f * w;
            sumB += ((rgb & 0xFF) / 255f) * 0.36f * w;
            totalW += w;
        }
        if (totalW <= 0.02f) return;
        float blend = Mth.clamp(totalW * 0.72f, 0f, 0.72f);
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
        event.setFarPlaneDistance(Math.min(event.getFarPlaneDistance(), dom.entry.tierRank() >= 7 ? 176f : 210f));
        event.setCanceled(true);
    }

    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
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

    private static void drawOthinusSplitAurora(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                               int pRgb, int aRgb, float age, float alpha) {
        Vec3 sky = anchor.add(0, 118, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, new Vec3(0.08, 1.0, 0.14),
                64, 96, 1.4, 32, age * 0.012f, pRgb, 0xd8d2ff, false, a * 0.78f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky.add(0, -14, 0), new Vec3(-0.12, 1.0, 0.10),
                48, 72, 1.1, 28, -age * 0.016f, aRgb, 0xffe09e, false, a * 0.72f);
        var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        for (int i = -6; i < 6; i++) {
            double x0 = i * 24.0, x1 = (i + 1) * 24.0;
            double zOff = Math.sin(i * 0.7 + age * 0.03) * 14.0;
            Vec3 b0 = sky.add(x0, -28, zOff);
            Vec3 b1 = sky.add(x1, -28, Math.sin((i + 1) * 0.7 + age * 0.03) * 14.0);
            int rgb = (i & 1) == 0 ? pRgb : aRgb;
            GrandMeshKit.quadGrad(sheath, pose, b0, b1, b1.add(0, 56, 4), b0.add(0, 56, 4),
                    BioGrandMaterial.argb(rgb, a * 0.42f, b0), BioGrandMaterial.argb(rgb, 0f, b0.add(0, 56, 0)));
        }
    }

    private static void drawPriestDharmaWheel(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                              int pRgb, int aRgb, float age, float alpha) {
        Vec3 sky = anchor.add(0, 108, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        Vec3 tilt = new Vec3(0.24, 0.94, -0.22).normalize();
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, tilt, 66, 88, 1.6, 32, age * 0.014f, pRgb, 0xfff3b0, true, a * 0.86f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, tilt, 34, 46, 1.0, 24, -age * 0.02f, aRgb, pRgb, true, a * 0.78f);
        Vec3 u = GrandMeshKit.orthoA(tilt), v = tilt.cross(u).normalize();
        for (int s = 0; s < 8; s++) {
            double ang = s * Math.PI * 0.25 + age * 0.014f;
            Vec3 dir = u.scale(Math.cos(ang)).add(v.scale(Math.sin(ang)));
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose,
                    List.of(sky.add(dir.scale(26)), sky.add(dir.scale(78))),
                    1.8, 1.2, pRgb, 0x3b2209, 0xfff3b0, a * 0.76f);
        }
    }

    private static void drawNephthysStyxRibbons(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                                int pRgb, int aRgb, float age, float alpha, int extraLayers) {
        Vec3 sky = anchor.add(0, 102, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky.add(0, 18, 0), new Vec3(0, 1, 0),
                56, 82, 1.2, 32, -age * 0.015f, pRgb, aRgb, false, a * 0.74f);
        int ribbons = extraLayers > 1 ? 16 : 10;
        for (int i = 0; i < ribbons; i++) {
            double ang = i * (Math.PI * 2.0 / ribbons) + age * 0.008f;
            double r = 46.0 + (i % 3) * 18.0;
            Vec3 base = anchor.add(Math.cos(ang) * r, 32.0 + (i % 4) * 8.0, Math.sin(ang) * r);
            Vec3 mid = base.add(Math.sin(age * 0.05 + i) * 7.0, 44.0, Math.cos(age * 0.05 + i) * 7.0);
            Vec3 top = mid.add(0, 48.0, 0);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(base, mid, top),
                    1.15, 0.35, aRgb, 0x1e3c4a, pRgb, a * 0.65f);
        }
    }

    private static void drawNiangCompass(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                         int pRgb, int aRgb, float age, float alpha) {
        Vec3 sky = anchor.add(0, 114, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, new Vec3(0, 1, 0),
                74, 96, 1.2, 36, age * 0.01f, pRgb, 0xfff6cf, true, a * 0.84f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky.add(0, -10, 0), new Vec3(0, 1, 0),
                44, 58, 0.9, 28, -age * 0.022f, aRgb, 0xd4fff0, true, a * 0.76f);
        BioFlipbookParticles.ring(buffers, pose, sky.add(0, -18, 0), new Vec3(0, 1, 0),
                64.0, BioFlipbookParticles.Atlas.SACRED_SIGIL, (age * 0.02f) % 1f, age * 0.012f, pRgb, a * 0.78f, true);
    }

    private static void drawAiwassSkySlit(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                          int pRgb, int aRgb, float age, float alpha) {
        Vec3 sky = anchor.add(0, 112, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        Vec3 p0 = sky.add(-85, -14, -12), p1 = sky.add(85, 22, 12);
        Vec3 w = new Vec3(0, 14, 0);
        BioCosmicShaders.quadRefraction(buffers, pose, p0.subtract(w), p1.subtract(w), p1.add(w), p0.add(w),
                0f, 0f, 1f, 1f, aRgb, a * 0.72f);
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(p0, sky, p1),
                2.2, 1.4, pRgb, 0x203554, 0xffffff, a * 0.88f);
    }

    private static void drawCoronzonTree(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                         int pRgb, int aRgb, float age, float alpha) {
        Vec3 crown = anchor.add(0, 134, 0);
        float a = alpha * skyFade(crown);
        if (a <= 0.01f) return;
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(crown.add(0, 32, 0), crown.add(0, -48, 0)),
                3.4, 1.6, pRgb, aRgb, 0xff8095, a * 0.86f);
        for (int i = 0; i < 10; i++) {
            double ang = i * (Math.PI * 2.0 / 10.0) + age * 0.006f;
            double len = 34.0 + (i % 3) * 16.0;
            Vec3 root = crown.add(0, -18 - (i % 3) * 12.0, 0);
            Vec3 tip = root.add(Math.cos(ang) * len, 28.0 + (i % 2) * 14.0, Math.sin(ang) * len);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(root, root.lerp(tip, 0.5).add(0, -4, 0), tip),
                    1.6, 0.55, pRgb, aRgb, 0xff99aa, a * 0.75f);
        }
    }

    private static void drawAdikalikaRings(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                           int pRgb, int aRgb, float age, float alpha) {
        Vec3 sky = anchor.add(0, 108, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, new Vec3(0.35, 1, 0),
                52, 68, 1.2, 28, age * 0.02f, pRgb, 0xffe49e, true, a * 0.84f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, new Vec3(-0.35, 1, 0.3),
                56, 72, 1.2, 28, -age * 0.024f, aRgb, pRgb, false, a * 0.80f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, new Vec3(0, 1, -0.35),
                40, 52, 1.0, 24, age * 0.03f, pRgb, 0xffffff, true, a * 0.78f);
    }

    private static void drawAliceSkyMirage(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                           int pRgb, int aRgb, float age, float alpha) {
        Vec3 sky = anchor.add(0, 86, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        for (int i = 0; i < 6; i++) {
            double ang = i * (Math.PI / 3.0) + age * 0.008f;
            Vec3 pos = sky.add(Math.cos(ang) * 58.0, Math.sin(age * 0.04 + i) * 8.0, Math.sin(ang) * 58.0);
            Vec3 right = new Vec3(-Math.sin(ang), 0, Math.cos(ang)).scale(5.5);
            Vec3 up = new Vec3(0, 11.0, 0);
            int rgb = (i & 1) == 0 ? pRgb : aRgb;
            BioCosmicShaders.quadCosmicPortal(buffers, pose,
                    pos.subtract(right), pos.add(right), pos.add(right).add(up), pos.subtract(right).add(up),
                    0f, 0f, 1f, 1f, rgb, 0xffffff, a * 0.62f);
        }
    }

    private static void drawCrcSevenHalos(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                          int pRgb, int aRgb, float age, float alpha) {
        Vec3 sky = anchor.add(0, 116, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        for (int i = 0; i < 7; i++) {
            double inner = 22.0 + i * 10.5;
            Vec3 norm = new Vec3(Math.sin(i * 0.9) * 0.25, 1.0, Math.cos(i * 0.9) * 0.25).normalize();
            float spin = (i % 2 == 0 ? 1f : -1f) * age * (0.010f + i * 0.003f);
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky.add(0, -i * 3.0, 0), norm,
                    inner, inner + 4.8, 0.65, 28, spin, i % 2 == 0 ? pRgb : aRgb, 0xffffff, i % 2 == 0, a * 0.72f);
        }
    }

    private static void drawTheosophyStarfield(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                               int pRgb, int aRgb, float age, float alpha) {
        Vec3 sky = anchor.add(0, 108, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, new Vec3(0, 1, 0),
                64, 78, 0.7, 32, age * 0.009f, pRgb, aRgb, false, a * 0.68f);
        var hdr = buffers.getBuffer(BioGrandMaterial.HDR_BRIGHT_CORE);
        for (int i = 0; i < 32; i++) {
            double ang = i * 2.39996 + age * 0.004f;
            double r = 24.0 + (i % 7) * 11.0;
            Vec3 star = sky.add(Math.cos(ang) * r, (i % 5 - 2) * 6.0, Math.sin(ang) * r);
            double d = (i % 4 == 0 ? 1.4 : 0.75);
            int col = BioGrandMaterial.argb(i % 3 == 0 ? pRgb : aRgb, a * 0.75f, star);
            GrandMeshKit.quad(hdr, pose, star.add(-d, 0, 0), star.add(0, d, 0), star.add(d, 0, 0), star.add(0, -d, 0), col);
        }
    }

    private static void drawBethlehemStar(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                          int pRgb, int aRgb, float age, float alpha) {
        Vec3 star = anchor.add(0, 88, 0);
        float a = alpha * skyFade(star);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, star, new Vec3(0, 1, 0),
                24, 34, 1.0, 24, age * 0.025f, pRgb, aRgb, true, a * 0.85f);
        BioFlipbookParticles.ring(buffers, pose, star, new Vec3(0, 1, 0),
                32.0, BioFlipbookParticles.Atlas.SACRED_SIGIL, (age * 0.03f) % 1f, -age * 0.02f, pRgb, a * 0.82f, true);
        BioFlipbookParticles.billboard(buffers, pose, star, star, 16.0, age * 0.02f,
                BioFlipbookParticles.Atlas.STARDUST_GLOW, (age * 0.02f) % 1f, aRgb, a * 0.80f, true);
    }

    private static void drawKabbalahGrid(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                         int pRgb, int aRgb, float age, float alpha) {
        Vec3 sky = anchor.add(0, 72, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        for (int i = 0; i < 6; i++) {
            double ang = i * Math.PI / 3.0 + age * 0.01f;
            Vec3 rim = sky.add(Math.cos(ang) * 42.0, 0, Math.sin(ang) * 42.0);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(sky, rim),
                    0.85, 0.55, pRgb, 0x0e3b25, aRgb, a * 0.72f);
        }
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, new Vec3(0, 1, 0),
                36, 44, 0.7, 24, -age * 0.018f, pRgb, aRgb, false, a * 0.72f);
    }

    private static void drawWhiteWingsCyclone(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                              int pRgb, int aRgb, float age, float alpha) {
        Vec3 sky = anchor.add(0, 68, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, new Vec3(0.15, 1, 0),
                26, 38, 0.8, 24, age * 0.045f, pRgb, aRgb, false, a * 0.76f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky.add(0, -14, 0), new Vec3(-0.15, 1, 0.1),
                18, 26, 0.6, 20, -age * 0.055f, aRgb, pRgb, false, a * 0.70f);
    }

    private static void drawDragonVortex(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                         int pRgb, int aRgb, float age, float alpha) {
        Vec3 sky = anchor.add(0, 66, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        for (int i = 0; i < 8; i++) {
            double ang = i * Math.PI * 0.25 + age * 0.032f;
            Vec3 p0 = sky.add(Math.cos(ang) * 14, -18, Math.sin(ang) * 14);
            Vec3 p1 = sky.add(Math.cos(ang + 0.6) * 32, 8, Math.sin(ang + 0.6) * 32);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(p0, p1),
                    1.1, 0.45, pRgb, 0x0b2a3b, aRgb, a * 0.74f);
        }
    }

    private static void drawNorseThroneSky(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                           int pRgb, int aRgb, float age, float alpha) {
        Vec3 sky = anchor.add(0, 74, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, sky, new Vec3(0, 1, 0),
                28, 40, 0.9, 24, age * 0.018f, pRgb, aRgb, false, a * 0.78f);
        BioFlipbookParticles.ring(buffers, pose, sky, new Vec3(0, 1, 0),
                24.0, BioFlipbookParticles.Atlas.SACRED_SIGIL, (age * 0.02f) % 1f, age * 0.015f, aRgb, a * 0.72f, true);
    }

    private static void drawFadingShards(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                         int pRgb, int aRgb, float age, float alpha) {
        Vec3 sky = anchor.add(0, 62, 0);
        float a = alpha * skyFade(sky);
        if (a <= 0.01f) return;
        var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        for (int i = 0; i < 12; i++) {
            double ang = i * (Math.PI / 6.0) + age * 0.014f;
            Vec3 p = sky.add(Math.cos(ang) * 34, Math.sin(age * 0.06 + i) * 6, Math.sin(ang) * 34);
            GrandMeshKit.quadGrad(sheath, pose, p.add(-2, -3, 0), p.add(2, -1, 0), p.add(1.5, 4, 0), p.add(-2.5, 2, 0),
                    BioGrandMaterial.argb(pRgb, a * 0.56f, p), BioGrandMaterial.argb(aRgb, a * 0.30f, p));
        }
    }

    private static void drawRoseMistHalo(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                         int pRgb, int aRgb, float age, float alpha) {
        Vec3 halo = anchor.add(0, 48, 0);
        float a = alpha * skyFade(halo);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, halo, new Vec3(0.18, 1, -0.18),
                22, 32, 0.8, 24, -age * 0.022f, pRgb, aRgb, false, a * 0.72f);
    }

    private static void drawAimPrism(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                     int pRgb, int aRgb, float age, float alpha) {
        Vec3 halo = anchor.add(0, 56, 0);
        float a = alpha * skyFade(halo);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, halo, new Vec3(0, 1, 0),
                26, 36, 0.7, 24, age * 0.028f, pRgb, aRgb, false, a * 0.74f);
    }

    private static void drawCrimsonMoon(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                        int pRgb, int aRgb, float age, float alpha) {
        Vec3 moon = anchor.add(0, 78, 0);
        float a = alpha * skyFade(moon);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, moon, new Vec3(0, 1, 0),
                20, 34, 1.2, 28, age * 0.012f, pRgb, aRgb, false, a * 0.82f);
    }

    private static void drawVioletMist(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                       int pRgb, int aRgb, float age, float alpha) {
        Vec3 halo = anchor.add(0, 42, 0);
        float a = alpha * skyFade(halo);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, halo, new Vec3(-0.2, 1, 0.15),
                20, 30, 0.8, 22, age * 0.02f, pRgb, aRgb, false, a * 0.70f);
    }

    private static void drawAlchemyArmillary(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                             int pRgb, int aRgb, float age, float alpha) {
        Vec3 halo = anchor.add(0, 54, 0);
        float a = alpha * skyFade(halo);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, halo, new Vec3(0.4, 1, 0),
                22, 27, 0.7, 24, age * 0.03f, pRgb, aRgb, true, a * 0.80f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, halo, new Vec3(0, 1, 0.4),
                27, 32, 0.7, 24, -age * 0.025f, aRgb, pRgb, true, a * 0.78f);
    }

    private static void drawEmeraldClockwork(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                             int pRgb, int aRgb, float age, float alpha) {
        Vec3 halo = anchor.add(0, 58, 0);
        float a = alpha * skyFade(halo);
        if (a <= 0.01f) return;
        for (int i = 0; i < 3; i++) {
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, halo.add(0, i * 6.0, 0), new Vec3(0, 1, 0),
                    16 + i * 8, 20 + i * 8, 0.65, 24, (i % 2 == 0 ? 1 : -1) * age * 0.026f, pRgb, aRgb, true, a * 0.76f);
        }
    }

    private static void drawShadowEclipse(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                          int pRgb, int aRgb, float age, float alpha) {
        Vec3 halo = anchor.add(0, 60, 0);
        float a = alpha * skyFade(halo);
        if (a <= 0.01f) return;
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, halo, new Vec3(0.1, 1, -0.1),
                22, 34, 1.0, 26, age * 0.018f, pRgb, aRgb, true, a * 0.80f);
    }

    private static void drawT4LocalizedAura(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 anchor,
                                            WorldPresenceProfile.Entry prof, float age, float alpha) {
        Vec3 base = anchor.add(0, 0.18, 0);
        float a = alpha * skyFade(base) * 0.74f;
        if (a <= 0.01f) return;
        GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, base, 4.8 + prof.tierRank() * 0.35,
                false, null, age, prof.primaryRgb(), 0x10131f, prof.accentRgb(), a);
        Vec3 crown = anchor.add(0, 14.0, 0);
        if (skyFade(crown) > 0.1f) {
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, crown, new Vec3(0, 1, 0),
                    7.0, 9.5, 0.35, 20, age * 0.03f, prof.primaryRgb(), prof.accentRgb(), false, a * 0.78f);
        }
    }

    private static void drawPhaseClash(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 midRel,
                                       Payloads.ClashPair clash, float age) {
        float fade = clash.intensity() * skyFade(midRel.add(0, 40, 0));
        if (fade <= 0.02f) return;
        Vec3 dir = new Vec3(clash.dirX(), 0, clash.dirZ()).normalize();
        var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        var hdr = BioGrandMaterial.glowEnabled() ? buffers.getBuffer(BioGrandMaterial.HDR_BRIGHT_CORE) : null;
        int segments = 10;
        double halfSpan = 72.0;
        Vec3 prev = null;
        for (int i = 0; i <= segments; i++) {
            double u = (double) i / segments;
            double along = (u - 0.5) * halfSpan * 2.0;
            double zig = Math.sin(i * 2.4 + age * 0.12) * 3.8;
            Vec3 cur = midRel.add(dir.scale(along)).add(-dir.z * zig, 18.0 + u * 96.0 + Math.cos(i * 1.9) * 5.0, dir.x * zig);
            if (prev != null) {
                Vec3 wallTop = new Vec3(0, 26.0, 0);
                int colA = BioGrandMaterial.argb(clash.rgbA(), fade * 0.68f, prev);
                int colB = BioGrandMaterial.argb(clash.rgbB(), fade * 0.68f, cur);
                GrandMeshKit.quadGrad(sheath, pose, prev, cur, cur.add(wallTop), prev.add(wallTop), colA, colB);
                if (hdr != null) {
                    Vec3 coreW = new Vec3(0, 1.4, 0);
                    int hot = BioGrandMaterial.emissiveArgb(0xffffff, fade * 0.85f, prev);
                    GrandMeshKit.quad(hdr, pose, prev, cur, cur.add(coreW), prev.add(coreW), hot);
                }
            }
            prev = cur;
        }
    }

    private WorldPresenceSky() {}
}
