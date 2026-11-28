package cn.academy.biohum.client;

import cn.academy.biohum.ApexArtsManager;
import cn.academy.biohum.Payloads;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * P4 Grand VFX 5.0 3D renderer for all 45+ T5/T4 Magic Gods, Transcendents, Angels, Right Seat, and Saints.
 * Renders both persistent interactive phenomena (Payloads.ApexState) and instantaneous grand skill cues:
 * - Nephthys: isolated fingertip teardrop + 3 depth-occluded multi-elevation reverse-flow water streams (severable) + bandage vortex
 * - Niang-Niang: 3 distinct spatial Daoist treasures (Jade Aegis Shield, Ground Binding Rope, High Whip/Fan) with hit flashes
 * - Aiwass: Platinum astrolabe refraction wings + explicit vector-reflection snap break lines
 * - Fiamma: 3-joint IK articulated Third Hand (shoulder -> elbow -> wrist -> 5 fingers pointing at settlement) + 112m greatsword
 * - Ollerus: Clean empty mid-space + simultaneous multi-shell spatial implosion around target
 * - CRC: 7 concentric mutually-occluding planetary walls breaking in hit order + 108m rose-cross prism beam
 * - Coronzon: 26m Inverted Qliphoth Tree tethered to 4 real destructible nodes + 96m Magick Flaming Sword
 * - Alice: Dual standing 3D Wonderland doors + arched ribbon bridge
 * - Touma 8-Dragon: 8 distinguishable 3D sculpted dragon heads & necks on separate headings
 * - Index John's Pen, Black/White Wings, Dark Matter, Saints, Right Seat & 3-state Conditional Transcendents
 */
public final class ApexGrandFx {
    private static ClientLevel seenLevel;
    private static final Map<UUID, Payloads.ApexState> ACTIVE_STATES = new LinkedHashMap<>();

    private static final int[] PLANET_SOLID = {
            0x7d8491, 0x4b77b8, 0xb83b3b, 0xe6b83c, 0x3ba872, 0x8b52cc, 0xdce6f5
    };
    private static final int[] PLANET_CORE = {
            0xd0d8e8, 0x9ec5ff, 0xff9494, 0xfff3b0, 0x9effcb, 0xd6b3ff, 0xffffff
    };
    private static final int[] DRAGON_SOLID = {
            0xe0b243, 0x8fa3b8, 0xc94228, 0x3ea4d9, 0x34a869, 0xdbe6f5, 0x45355e, 0x4b7be8
    };
    private static final int[] DRAGON_CORE = {
            0xfff4bd, 0xe8f4ff, 0xffb38a, 0xbef2ff, 0xa8ffd0, 0xffffff, 0xc89eff, 0xb5d4ff
    };

    public static void receive(Payloads.ApexState state) {
        var mc = Minecraft.getInstance();
        if (mc.level != seenLevel) {
            seenLevel = mc.level;
            ACTIVE_STATES.clear();
        }
        if (state.kind() == null || state.kind().isEmpty()) {
            ACTIVE_STATES.remove(state.id());
        } else {
            ACTIVE_STATES.put(state.id(), state);
        }
    }

    /** World-stage pass for persistent interactive phenomena (Nephthys streams, Niang treasures, CRC 7 walls, Coronzon ritual, Alice doors, Aiwass zone). */
    public static void renderPersistent(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (mc.level != seenLevel) {
            seenLevel = mc.level;
            ACTIVE_STATES.clear();
            return;
        }
        if (ACTIVE_STATES.isEmpty()) return;

        long now = mc.level.getGameTime();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = event.getCamera().getPosition();
        var buffers = mc.renderBuffers().bufferSource();
        var pose = event.getPoseStack().last();

        ACTIVE_STATES.values().removeIf(st -> now - st.started() > st.duration() + 10);
        for (var st : ACTIVE_STATES.values()) {
            float age = (now - st.started()) + partial;
            float t = Mth.clamp(age / Math.max(1f, st.duration()), 0f, 1f);
            switch (st.kind()) {
                case ApexArtsManager.KIND_NEPHTHYS -> renderNephthysState(st, buffers, pose, cam, age, t);
                case ApexArtsManager.KIND_NIANG -> renderNiangState(st, buffers, pose, cam, age, t);
                case ApexArtsManager.KIND_CRC_TOMB -> renderCrcWallsState(st, buffers, pose, cam, age, t);
                case ApexArtsManager.KIND_CORONZON -> renderCoronzonRitualState(st, buffers, pose, cam, age, t);
                case ApexArtsManager.KIND_ALICE_DOORS -> renderAliceDoorsState(st, buffers, pose, cam, age, t);
                case ApexArtsManager.KIND_AIWASS -> renderAiwassRefractState(st, buffers, pose, cam, age, t);
            }
        }
        buffers.endBatch(BioGrandMaterial.IRIS_SOLID_SCULPT);
        buffers.endBatch(BioGrandMaterial.DARK_SHEATH);
        if (BioGrandMaterial.glowEnabled()) {
            buffers.endBatch(BioGrandMaterial.HDR_BRIGHT_CORE);
        }
    }

    /** Instantaneous SkillCue pass hooked into SignatureFx.draw. */
    public static boolean drawCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                  Vec3 from, Vec3 to, float t, float alpha) {
        return switch (cue.skill()) {
            // 1. Nephthys & Niang-Niang
            case "bandage_divide_storm" -> drawNephthysBandageStorm(cue, buffers, pose, from, to, t, alpha);
            case "taishang_treasure_barrage", "immortal_talisman" -> drawNiangCue(cue, buffers, pose, from, to, t, alpha);
            // 2. Aiwass
            case "horus_aeon_refraction", "aiwass_manifest" -> drawAiwassCue(cue, buffers, pose, from, to, t, alpha);
            // 3. Fiamma articulated Third Hand
            case "holy_right", "holy_right_cleave_sky", "holy_right_intercept", "holy_right_close" ->
                    drawFiammaThirdHand(cue, buffers, pose, from, to, t, alpha);
            // 4. Ollerus clean mid-space + target implosion
            case "norse_throne", "hlidskjalf_step" -> drawOllerusImplosion(cue, buffers, pose, from, to, t, alpha);
            // 5. CRC Rose Cross & Seven-Walled shatter
            case "rose_cross_flash", "seven_walled_tomb" -> drawCrcCue(cue, buffers, pose, from, to, t, alpha);
            // 6. Coronzon Flaming Sword
            case "magick_flaming_sword" -> drawCoronzonFlamingSword(cue, buffers, pose, from, to, t, alpha);
            // 7. Alice Door Bridge
            case "alice_door_bridge" -> drawAliceCue(cue, buffers, pose, from, to, t, alpha);
            // 8. Touma 8-Dragon & Arm Manifest
            case "dragon_strike", "dragon_eight_jaw_cage" -> drawToumaEightDragons(cue, buffers, pose, from, to, t, alpha);
            case "arm_manifest", "ib_feint_dash" -> drawToumaArmVortex(cue, buffers, pose, from, to, t, alpha);
            // 9. Index John's Pen Sanctuary & Dragon Breath
            case "dragon_breath_beam", "st_george_sanctuary" -> drawIndexSanctuaryBeam(cue, buffers, pose, from, to, t, alpha);
            // 10. Accelerator Black/White Wings, Kakine Rhino, High Priest Comet, Saints, Right Seat & Transcendents
            case "black_wings", "black_wing_slam" -> drawBlackWings(cue, buffers, pose, from, to, t, alpha);
            case "white_wings", "white_wing_halo_lance" -> drawWhiteWings(cue, buffers, pose, from, to, t, alpha);
            case "dark_matter_rhino_wave" -> drawKakineConstructWave(cue, buffers, pose, from, to, t, alpha);
            case "comet_mudra_crash" -> drawPriestCometCrash(cue, buffers, pose, from, to, t, alpha);
            case "aurora_rising_leap", "amazing_punch" -> drawSogiitaAurora(cue, buffers, pose, from, to, t, alpha);
            case "ascalon_cleave", "curtana_slice", "valkyrie_swan_charge", "zero_thorns_parry", "maid_sonic_suplex" ->
                    drawSaintGrandSlash(cue, buffers, pose, from, to, t, alpha);
            case "triple_loading", "aradia_aid", "steward_cane", "steward_spatial_tray" ->
                    drawConditionalTranscendent(cue, buffers, pose, from, to, t, alpha);
            case "fading_crossbow_echo", "secret_chief_command", "artificial_halo_suppression",
                 "sample_shoggoth_wave", "cyborg_vector_shift", "wind_hammer_tempest", "flour_bastion_shift",
                 "theosophy_earth_cradle", "succubus_tail_parry", "bain_marie_transmute", "shadow_swallow_counter" ->
                    drawHighTierDomainBurst(cue, buffers, pose, from, to, t, alpha);
            default -> false;
        };
    }

    // ===================== PERSISTENT INTERACTIVE PHENOMENA =====================

    private static void renderNephthysState(Payloads.ApexState st, MultiBufferSource buffers, PoseStack.Pose pose,
                                            Vec3 cam, float age, float t) {
        Vec3 finger = st.primary().subtract(cam);
        Vec3 target = st.secondary().subtract(cam);
        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);

        // 1. Isolated fingertip teardrop (0..18t)
        if (age < 22f) {
            float dropFall = Mth.clamp(age / 14f, 0f, 1f);
            Vec3 dropPos = finger.add(0, -dropFall * 0.65, 0);
            int cTop = BioGrandMaterial.shadeAnalytical(0, 1, 0, dropPos, 0x5cd6ff, 0xfff2b2, 2.2, 1f);
            int cBot = BioGrandMaterial.shadeAnalytical(0, -1, 0, dropPos, 0x1e6b9e, 0x8ce6ff, 2.2, 1f);
            TectonicRidgeRenderer.drawShadedBox(solid, pose, dropPos.x, dropPos.y, dropPos.z, 0.09, 0.16, 0.09, cTop, cTop, cBot);
        }

        // 2. Beneficiary marker ring & rising golden-azure crown
        double crownR = 1.45 + 0.25 * Math.sin(age * 0.22);
        GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, target, crownR, false, null,
                age, 0x4bc4e8, 0x194d66, 0xfff3b8, 0.88f * (1f - t * 0.25f));

        // 3. Three multi-elevation reverse-flowing water traces (depth-occluded by buildings & entities!)
        if (age >= 10f) {
            float flow = Mth.clamp((age - 10f) / 42f, 0.05f, 1.0f);
            for (int i = 0; i < 3; i++) {
                boolean intact = (st.stateMask() & (1 << i)) != 0;
                Vec3 worldStart = ApexArtsManager.nephthysTributaryStart(st.secondary(), st.auxData(), i);
                Vec3 start = worldStart.subtract(cam);
                Vec3 dest = target.add(0, 0.25 + i * 0.35, 0);
                double limit = intact ? flow : Math.min(flow, 0.42f);
                int ptsCount = 9;
                var pts = new ArrayList<Vec3>(ptsCount);
                for (int k = 0; k < ptsCount; k++) {
                    double q = (k / (double) (ptsCount - 1)) * limit;
                    Vec3 base = start.lerp(dest, q);
                    // Architectural step/wall hug undulation
                    double wave = Math.sin(q * Math.PI * 3.0 - age * 0.35 + i) * 0.32 * (1.0 - q);
                    double lift = (i == 2 ? Math.sin(q * Math.PI) * 1.4 : Math.sin(q * Math.PI) * 0.35);
                    pts.add(base.add(wave, lift, -wave * 0.6));
                }
                int sCol = intact ? 0x3bb8e0 : 0x596570;
                int shCol = intact ? 0x144761 : 0x262b30;
                int cCol = intact ? 0xd9fbff : 0x8fa3b0;
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, pts, intact ? 0.24 : 0.12, 0.09,
                        sCol, shCol, cCol, intact ? 0.92f : 0.45f);
            }
        }
    }

    private static void renderNiangState(Payloads.ApexState st, MultiBufferSource buffers, PoseStack.Pose pose,
                                         Vec3 cam, float age, float t) {
        Vec3 caster = st.primary().subtract(cam);
        Vec3 enemy = st.secondary().subtract(cam);
        Vec3 fwd = enemy.subtract(caster).multiply(1, 0, 1);
        if (fwd.lengthSqr() < 1e-4) fwd = new Vec3(0, 0, 1);
        else fwd = fwd.normalize();
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x).normalize();
        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);

        // Entry interpolation from different spatial depths
        float enter = Mth.clamp(age / 14f, 0f, 1f);

        // Treasure 1 (Near-Front): Jade Aegis Disc blocking incoming projectiles (flashes on hit!)
        boolean shieldHit = (st.auxData() & 0xF) > 0;
        Vec3 jadePos = caster.add(fwd.scale(Mth.lerp(enter, 0.6, 2.8))).add(0, 1.25 + 0.12 * Math.sin(age * 0.18), 0);
        int jadeSolid = shieldHit ? 0xffffff : 0x38b87c;
        int jadeRim = shieldHit ? 0xfff5b8 : 0xffd166;
        int cTop = BioGrandMaterial.shadeAnalytical(fwd.x, 0.4, fwd.z, jadePos, jadeSolid, jadeRim, 2.0, 1f);
        int cSide = BioGrandMaterial.shadeAnalytical(side.x, 0.2, side.z, jadePos, 0x237a52, jadeRim, 2.0, 1f);
        TectonicRidgeRenderer.drawShadedBox(solid, pose, jadePos.x, jadePos.y, jadePos.z, 0.95, 1.05, 0.14, cTop, cSide, cSide);
        if (shieldHit) {
            GrandMeshKit.machShockCone(buffers, pose, jadePos, fwd, 1.8, 0.85, 1.95, 14,
                    0xffe680, 0x246b47, 0xffffff, 0.9f);
        }

        // Treasure 2 (Low Ground): Golden Dragon-Binding Rope constricting around target ankles
        double ropeR = Mth.lerp(enter, 4.8, 1.25) + 0.12 * Math.sin(age * 0.3);
        var ropePts = new ArrayList<Vec3>(16);
        for (int i = 0; i <= 15; i++) {
            double ang = (i / 15.0) * Math.PI * 3.5 + age * 0.22;
            ropePts.add(enemy.add(Math.cos(ang) * ropeR, 0.22 + (i % 3) * 0.12, Math.sin(ang) * ropeR));
        }
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, ropePts, 0.14, 0.10,
                0xe6b43c, 0x6e4811, 0xfff5ba, 0.94f);

        // Treasure 3 (High Deep Space): God-Striking Segmented Whip & Crimson Talisman Portal
        Vec3 highPortal = enemy.add(side.scale(2.4)).add(0, Mth.lerp(enter, 12.5, 8.2), 0);
        GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, highPortal, 1.9, false, null,
                age * 1.6f, 0xd9483b, 0x591512, 0xffdf9e, 0.85f);
        // Segmented golden whip hanging/striking down from portal
        for (int seg = 0; seg < 5; seg++) {
            Vec3 segPos = highPortal.lerp(enemy.add(0, 1.6, 0), (seg * 0.14) + 0.08 * Math.sin(age * 0.28 + seg));
            int wCol = BioGrandMaterial.shadeAnalytical(0, 1, 0, segPos, 0xe8b948, 0xfff2b2, 2.2, 1f);
            TectonicRidgeRenderer.drawShadedBox(solid, pose, segPos.x, segPos.y, segPos.z, 0.16, 0.28, 0.16, wCol, wCol, wCol);
        }
    }

    private static void renderCrcWallsState(Payloads.ApexState st, MultiBufferSource buffers, PoseStack.Pose pose,
                                            Vec3 cam, float age, float t) {
        Vec3 center = st.primary().subtract(cam).add(0, 1.05, 0);
        int mask = st.stateMask();
        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);

        // 7 Concentric Mutually-Occluding Planetary Defense Walls
        for (int layer = 0; layer < 7; layer++) {
            if ((mask & (1 << layer)) == 0) continue;
            double r = 1.55 + layer * 0.56;
            double tilt = 0.22 + layer * 0.31;
            double spin = age * (0.045 + layer * 0.012) * (layer % 2 == 0 ? 1 : -1);
            Vec3 normal = new Vec3(Math.sin(tilt) * Math.cos(spin), Math.cos(tilt), Math.sin(tilt) * Math.sin(spin)).normalize();
            Vec3 e1 = GrandMeshKit.orthoA(normal);
            Vec3 e2 = normal.cross(e1).normalize();

            int panels = 10 + layer * 2;
            int sRgb = PLANET_SOLID[layer];
            int cRgb = PLANET_CORE[layer];
            for (int i = 0; i < panels; i++) {
                if (i % 3 == 2) continue; // staggered facets let inner shells peek through & occlude dynamically
                double a0 = (i * 2.0 * Math.PI) / panels + spin;
                double a1 = ((i + 0.78) * 2.0 * Math.PI) / panels + spin;
                Vec3 p0 = center.add(e1.scale(Math.cos(a0) * r)).add(e2.scale(Math.sin(a0) * r));
                Vec3 p1 = center.add(e1.scale(Math.cos(a1) * r)).add(e2.scale(Math.sin(a1) * r));
                Vec3 upOff = normal.scale(0.38 + layer * 0.04);

                int faceCol = BioGrandMaterial.shadeAnalytical(e1.x, e1.y, e1.z, p0, sRgb, cRgb, 2.4, 1.0f);
                TectonicRidgeRenderer.quad(solid, pose,
                        p0.x - upOff.x, p0.y - upOff.y, p0.z - upOff.z,
                        p1.x - upOff.x, p1.y - upOff.y, p1.z - upOff.z,
                        p1.x + upOff.x, p1.y + upOff.y, p1.z + upOff.z,
                        p0.x + upOff.x, p0.y + upOff.y, p0.z + upOff.z, faceCol);

                int glassCol = BioGrandMaterial.argb(cRgb, 0.34f, p0);
                TectonicRidgeRenderer.quad(sheath, pose,
                        p0.x - upOff.x * 1.3, p0.y - upOff.y * 1.3, p0.z - upOff.z * 1.3,
                        p1.x - upOff.x * 1.3, p1.y - upOff.y * 1.3, p1.z - upOff.z * 1.3,
                        p1.x + upOff.x * 1.3, p1.y + upOff.y * 1.3, p1.z + upOff.z * 1.3,
                        p0.x + upOff.x * 1.3, p0.y + upOff.y * 1.3, p0.z + upOff.z * 1.3, glassCol);
            }
        }
    }

    private static void renderCoronzonRitualState(Payloads.ApexState st, MultiBufferSource buffers, PoseStack.Pose pose,
                                                  Vec3 cam, float age, float t) {
        Vec3 center = st.secondary().subtract(cam);
        Vec3 crown = center.add(0, 19.5, 0);
        int mask = st.stateMask();

        // Overhead Inverted Qliphoth Tree Crown
        GrandMeshKit.wireCageDome(buffers, pose, crown, 9.5, 5, age * 0.05f, 0x8f2436, 0xffb86c, 0.85f);

        // 4 Real Ritual Node Tethers: destroyed nodes lose their tether & crimson pillar!
        for (int i = 0; i < 4; i++) {
            double ang = i * (Math.PI * 0.5) + 0.38;
            Vec3 nodePos = center.add(Math.cos(ang) * 11.5, 0.4, Math.sin(ang) * 11.5);
            boolean alive = (mask & (1 << i)) != 0;
            if (alive) {
                GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, nodePos, 1.8, false, null,
                        age, 0xb8283e, 0x420d17, 0xffd280, 0.9f);
                GrandMeshKit.prismaticBeamTube(buffers, pose, nodePos, crown, 0.12, 0.34, 6,
                        0xb82e43, 0x450d18, 0xffd98c, age * 0.08f, 0.82f);
            } else {
                // Broken stub showing disabled ritual sector
                GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, nodePos, 1.2, false, null,
                        0f, 0x4a4648, 0x242122, 0x7a7275, 0.35f);
            }
        }
    }

    private static void renderAliceDoorsState(Payloads.ApexState st, MultiBufferSource buffers, PoseStack.Pose pose,
                                              Vec3 cam, float age, float t) {
        Vec3 a = st.primary().subtract(cam);
        Vec3 b = st.secondary().subtract(cam);
        drawWonderlandDoor(buffers, pose, a, b.subtract(a), age, 0xe8ba54, 0x61b8ff);
        drawWonderlandDoor(buffers, pose, b, a.subtract(b), age + 11f, 0x61b8ff, 0xe8ba54);

        // Overhead Wonderland arched storybook bridge connecting Door A <-> Door B
        double span = a.distanceTo(b);
        if (span > 1.5) {
            var bridgePts = new ArrayList<Vec3>(13);
            for (int i = 0; i <= 12; i++) {
                double q = i / 12.0;
                double arch = Math.sin(q * Math.PI) * Math.min(9.5, 2.8 + span * 0.22);
                bridgePts.add(a.lerp(b, q).add(0, 2.4 + arch, 0));
            }
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, bridgePts, 0.52, 0.14,
                    0xf2d179, 0x3f2c66, 0xfff7d6, 0.78f);
        }
    }

    private static void drawWonderlandDoor(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 base, Vec3 towardOther,
                                           float age, int frameRgb, int portalRgb) {
        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        var sheath = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        Vec3 fwd = towardOther.multiply(1, 0, 1);
        if (fwd.lengthSqr() < 1e-4) fwd = new Vec3(0, 0, 1);
        else fwd = fwd.normalize();
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x).normalize();

        int cFrame = BioGrandMaterial.shadeAnalytical(fwd.x, 0.5, fwd.z, base, frameRgb, 0xffffff, 1.8, 1f);
        // Left jamb, Right jamb, Top lintel
        Vec3 lPost = base.subtract(side.scale(0.78)).add(0, 1.25, 0);
        Vec3 rPost = base.add(side.scale(0.78)).add(0, 1.25, 0);
        Vec3 lintel = base.add(0, 2.52, 0);
        TectonicRidgeRenderer.drawShadedBox(solid, pose, lPost.x, lPost.y, lPost.z, 0.14, 1.25, 0.14, cFrame, cFrame, cFrame);
        TectonicRidgeRenderer.drawShadedBox(solid, pose, rPost.x, rPost.y, rPost.z, 0.14, 1.25, 0.14, cFrame, cFrame, cFrame);
        TectonicRidgeRenderer.drawShadedBox(solid, pose, lintel.x, lintel.y, lintel.z, 0.94, 0.15, 0.18, cFrame, cFrame, cFrame);

        // Shimmering portal aperture pane
        int cPane = BioGrandMaterial.argb(portalRgb, 0.58f + 0.12f * Mth.sin(age * 0.2f), base.add(0, 1.2, 0));
        Vec3 p0 = base.subtract(side.scale(0.64)).add(0, 0.08, 0);
        Vec3 p1 = base.add(side.scale(0.64)).add(0, 0.08, 0);
        TectonicRidgeRenderer.quad(sheath, pose,
                p0.x, p0.y, p0.z, p1.x, p1.y, p1.z,
                p1.x, p1.y + 2.32, p1.z, p0.x, p0.y + 2.32, p0.z, cPane);
    }

    private static void renderAiwassRefractState(Payloads.ApexState st, MultiBufferSource buffers, PoseStack.Pose pose,
                                                 Vec3 cam, float age, float t) {
        Vec3 center = st.primary().subtract(cam).add(0, 1.35, 0);
        // Platinum Horus Aeon geometric astrolabe halo + refraction perimeter
        GrandMeshKit.wireCageDome(buffers, pose, center, 4.2, 4, age * 0.07f, 0xe8e4d8, 0xffffff, 0.92f);
        GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, st.primary().subtract(cam), Math.min(24.0, st.radius() * 0.5),
                false, null, age * 0.6f, 0xe6dec8, 0x4f4a3d, 0xfffff0, 0.72f);
    }

    // ===================== INSTANTANEOUS SKILL CUES =====================

    private static boolean drawNephthysBandageStorm(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                    Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 center = (cue.cue() == Payloads.Cue.FIELD ? to : from.lerp(to, 0.5));
        double maxR = Math.max(8.0, Math.min(24.0, cue.size())) * (0.45 + 0.55 * Math.min(1.0, t * 2.2));
        for (int strand = 0; strand < 6; strand++) {
            var pts = new ArrayList<Vec3>(12);
            double baseAng = strand * (Math.PI / 3.0) + t * 5.2;
            for (int i = 0; i < 12; i++) {
                double q = i / 11.0;
                double r = maxR * (0.25 + 0.75 * q);
                double ang = baseAng + q * 4.8;
                pts.add(center.add(Math.cos(ang) * r, 0.25 + q * 4.6 + Math.sin(q * 6 + strand) * 0.4, Math.sin(ang) * r));
            }
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, pts, 0.38 * (1.0 - t * 0.35), 0.07,
                    0xf0ece1, 0x5c5343, 0xfffdf5, alpha * 0.90f);
        }
        return true;
    }

    private static boolean drawNiangCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                        Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.cue() == Payloads.Cue.BEAM) {
            GrandMeshKit.fractalLightningTree(buffers, pose, from, to, 0.38, 19,
                    0xffc857, 0x6e2314, 0xfff7d6, t * 14f, alpha);
            return true;
        }
        if (cue.cue() == Payloads.Cue.IMPACT || cue.cue() == Payloads.Cue.PARRY) {
            GrandMeshKit.machShockCone(buffers, pose, to, new Vec3(0, 1, 0), 2.4 + t * 2.2, 0.3, 1.9 + t * 1.4,
                    14, 0x4cd98c, 0x6b2818, 0xfff5c2, alpha);
            return true;
        }
        return false;
    }

    private static boolean drawAiwassCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                         Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.cue() == Payloads.Cue.CANCEL) {
            // Explicit snapped vector reflection trajectory! Shows incoming vector abruptly breaking into platinum shards
            Vec3 mid = from;
            Vec3 snappedA = mid.add(0.95, 0.55 + t * 0.6, 0.35);
            Vec3 snappedB = mid.add(-0.85, -0.45 - t * 0.5, -0.55);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(mid.subtract(0.9, 0.2, 0), mid),
                    0.16, 0.09, 0xff5252, 0x591218, 0xffd6d6, alpha);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(mid, snappedA),
                    0.12 * (1f - t), 0.07, 0xe8e2d0, 0x4d493e, 0xffffff, alpha);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(mid, snappedB),
                    0.12 * (1f - t), 0.07, 0xe8e2d0, 0x4d493e, 0xffffff, alpha);
            return true;
        }
        if (cue.cue() == Payloads.Cue.BEAM || cue.cue() == Payloads.Cue.RELEASE || cue.cue() == Payloads.Cue.FIELD) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to.distanceToSqr(from) < 1.0 ? from.add(0, 0.2, 18) : to,
                    0.22 * (1 - 0.35 * t), 0.68 * (1 - 0.3 * t), 8,
                    0xeae4d3, 0x575142, 0xfffff5, t * 4f, alpha);
            GrandMeshKit.wireCageDome(buffers, pose, from, 3.6 + t * 2.2, 5, t * 2.0f, 0xede6d5, 0xffffff, alpha * 0.85f);
            return true;
        }
        return false;
    }

    /** Fiamma's 3-Joint IK Articulated Third Hand: shoulder pivot -> elbow -> wrist -> palm -> 5 fingers all aimed at `to`. */
    private static boolean drawFiammaThirdHand(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                               Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.cue() != Payloads.Cue.BEAM && cue.cue() != Payloads.Cue.RELEASE && cue.cue() != Payloads.Cue.IMPACT) return false;
        Vec3 target = cue.cue() == Payloads.Cue.IMPACT ? to : (from.distanceToSqr(to) < 0.5 ? from.add(0, 0, 12) : to);
        Vec3 start = cue.cue() == Payloads.Cue.IMPACT ? to.add(-3.0, 5.5, -3.0) : from;
        Vec3 delta = target.subtract(start);
        double dist = Math.max(1.5, delta.length());
        Vec3 aimDir = delta.scale(1.0 / dist);
        Vec3 side = GrandMeshKit.orthoA(aimDir);
        Vec3 up = new Vec3(0, 1, 0);

        // Shoulder-back pivot -> raised elbow -> aimed wrist -> palm pointing straight at settlement `target`
        double armSpan = Math.min(14.0, Math.max(4.8, dist * 0.48));
        Vec3 shoulder = start.add(side.scale(0.85)).add(up.scale(0.95));
        Vec3 elbow = shoulder.add(side.scale(armSpan * 0.34)).add(up.scale(armSpan * 0.42)).add(aimDir.scale(armSpan * 0.28));
        Vec3 wrist = elbow.add(aimDir.scale(armSpan * 0.48)).subtract(up.scale(armSpan * 0.16));
        Vec3 palm = wrist.add(aimDir.scale(armSpan * 0.22));

        // Render articulated arm segments
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(shoulder, elbow, wrist, palm),
                0.68 * (1 - 0.25 * t), 0.42, 0xd96b27, 0x5c190d, 0xfff0b8, alpha);

        // 5 Articulated Finger Phalanges pointing directly at `target`!
        for (int f = -2; f <= 2; f++) {
            Vec3 knuckle = palm.add(side.scale(f * 0.34)).add(up.scale((2 - Math.abs(f)) * 0.10));
            Vec3 midJoint = knuckle.add(aimDir.scale(0.95)).add(side.scale(f * 0.12));
            Vec3 fingerTip = midJoint.add(aimDir.scale(0.88));
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(palm, knuckle, midJoint, fingerTip),
                    0.18, 0.13, 0xeb8834, 0x661d0e, 0xfff6cf, alpha * 0.95f);
        }

        // Colossal 40m-feel Crimson-Gold Greatsword & Ground Canyon Trench extending from palm through `target`
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(palm, palm.lerp(target, 0.5), target),
                0.95 * (1 - 0.35 * t), 0.32, 0xf2a93b, 0x6e1e10, 0xffffe0, alpha);
        GrandMeshKit.canyonSlashTrench(buffers, pose, start.add(0, -0.6, 0), target.add(0, -0.4, 0),
                1.25, 3.4 * (1 - 0.3 * t), 0x593a2e, 0x7a2312, 0xfff2b2, Math.min(1f, t * 2.2f), alpha * 0.88f);
        return true;
    }

    /** Ollerus's Hliðskjálf / Unexplained Force: clean empty space between caster & target; simultaneous target implosion! */
    private static boolean drawOllerusImplosion(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                Vec3 from, Vec3 to, float t, float alpha) {
        // Deliberately keep `from -> to` completely blank per canon & task-book specification!
        Vec3 center = to.add(0, 0.9, 0);
        double outerR = Math.max(5.5, Math.min(18.0, cue.size())) * (1.0 - 0.78 * Mth.clamp(t * 1.45f, 0f, 1f));
        for (int shell = 0; shell < 3; shell++) {
            GrandMeshKit.wireCageDome(buffers, pose, center, Math.max(0.45, outerR * (1.0 - shell * 0.24)),
                    4 + shell, -t * 3.5f + shell, 0x6bd9a8, 0xe8fff5, alpha * (0.92f - shell * 0.15f));
        }
        if (t > 0.52f) {
            GrandMeshKit.machShockCone(buffers, pose, center, new Vec3(0, 1, 0),
                    2.6, 0.25, 2.8 * (t - 0.45f), 16, 0x7ef0be, 0x184d38, 0xffffff, alpha);
        }
        return true;
    }

    private static boolean drawCrcCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                      Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.skill().equals("seven_walled_tomb") && cue.cue() == Payloads.Cue.PARRY) {
            // Shattering planetary shell diamond shards
            GrandMeshKit.wireCageDome(buffers, pose, to, cue.size() * (1.0 + t * 0.65), 4, t * 4f,
                    0xdbe8ff, 0xffffff, alpha);
            return true;
        }
        if (cue.cue() == Payloads.Cue.BEAM || cue.cue() == Payloads.Cue.RELEASE || cue.cue() == Payloads.Cue.FIELD) {
            Vec3 end = from.distanceToSqr(to) < 1.0 ? from.add(0, 0, 42) : to;
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, end, 0.24 * (1 - 0.4 * t), 0.78 * (1 - 0.35 * t),
                    12, 0xf5c8dc, 0x5c1f4a, 0xffffff, t * 6f, alpha);
            GrandMeshKit.machShockCone(buffers, pose, from.lerp(end, Math.min(1.0, t * 4.5)),
                    end.subtract(from).normalize().scale(-1), 3.4, 0.35, 2.6 + t * 1.4, 18,
                    0xffb8e0, 0x4d1940, 0xffffff, alpha * 0.88f);
            return true;
        }
        return false;
    }

    private static boolean drawCoronzonFlamingSword(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                    Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 skyTop = to.add(0, 32.0, 0);
        // 10-Sephiroth zig-zagging lightning path + abyssal crimson-gold pillar
        GrandMeshKit.fractalLightningTree(buffers, pose, skyTop, to, 1.85, 93,
                0xff4d3b, 0x4d0d19, 0xfff2b8, t * 12f, alpha);
        GrandMeshKit.prismaticBeamTube(buffers, pose, skyTop, to, 0.38 * (1 - 0.35 * t), 1.15 * (1 - 0.3 * t),
                8, 0xd93829, 0x420b14, 0xfff0b8, t * 5f, alpha * 0.92f);
        GrandMeshKit.machShockCone(buffers, pose, to, new Vec3(0, 1, 0), 4.2 + t * 3.5, 0.6, 4.8 + t * 3.2,
                20, 0xff8c42, 0x4d1018, 0xfff5cc, alpha);
        return true;
    }

    private static boolean drawAliceCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                        Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.cue() == Payloads.Cue.MOVE) {
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose,
                    List.of(from, from.lerp(to, 0.5).add(0, 2.2, 0), to),
                    0.42 * (1 - 0.4 * t), 0.14, 0xf5cf6b, 0x3b2861, 0xfff9db, alpha);
            return true;
        }
        return false;
    }

    /** Touma's Daihasei 8-Dragon Manifestation: 8 distinguishable 3D sculpted dragon heads & necks on separate headings! */
    private static boolean drawToumaEightDragons(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                 Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.cue() != Payloads.Cue.BEAM && cue.cue() != Payloads.Cue.RELEASE && cue.cue() != Payloads.Cue.FIELD) return false;
        Vec3 delta = to.subtract(from);
        Vec3 fwd = delta.lengthSqr() < 0.25 ? new Vec3(0, 0, 1) : delta.normalize();
        Vec3 right = GrandMeshKit.orthoA(fwd);
        Vec3 up = right.cross(fwd).normalize();
        double baseReach = Math.min(28.0, Math.max(11.0, delta.length())) * Math.min(1.0, 0.28 + t * 2.6);

        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);

        for (int h = 0; h < 8; h++) {
            // 8 distinct headings fanning across azimuth (-62..+62 deg) and elevation (-10..+38 deg)
            double az = ((h - 3.5) / 3.5) * 1.08;
            double el = (h % 2 == 0 ? 0.12 : 0.42) + (h == 0 || h == 7 ? 0.16 : 0.0);
            Vec3 headDir = fwd.scale(Math.cos(az) * Math.cos(el))
                    .add(right.scale(Math.sin(az) * Math.cos(el)))
                    .add(up.scale(Math.sin(el))).normalize();
            double reach = baseReach * (0.82 + (h % 3) * 0.11);

            var neckPts = new ArrayList<Vec3>(8);
            for (int s = 0; s < 8; s++) {
                double q = s / 7.0;
                double coil = Math.sin(q * Math.PI * 2.2 - t * 5.0 + h * 0.9) * (0.65 * q);
                Vec3 pt = from.add(headDir.scale(reach * q))
                        .add(right.scale(coil))
                        .add(up.scale(Math.sin(q * Math.PI) * 1.35));
                neckPts.add(pt);
            }
            int sCol = DRAGON_SOLID[h];
            int cCol = DRAGON_CORE[h];
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, neckPts, 0.44, 0.34,
                    sCol, 0x1c2030, cCol, alpha * 0.94f);

            // 3D Sculpted Dragon Head (Upper Cranium/Snout + Open Lower Jaw + Crest Horns) at neck tip
            Vec3 tip = neckPts.getLast();
            Vec3 prev = neckPts.get(neckPts.size() - 2);
            Vec3 jawFwd = tip.subtract(prev).normalize();
            Vec3 upperJaw = tip.add(jawFwd.scale(0.85)).add(up.scale(0.24));
            Vec3 lowerJaw = tip.add(jawFwd.scale(0.72)).subtract(up.scale(0.28));
            int cHeadTop = BioGrandMaterial.shadeAnalytical(0, 1, 0, upperJaw, sCol, cCol, 2.0, 1f);
            int cHeadBot = BioGrandMaterial.shadeAnalytical(0, -1, 0, lowerJaw, sCol, 0x181c28, 2.0, 1f);
            TectonicRidgeRenderer.drawShadedBox(solid, pose, upperJaw.x, upperJaw.y, upperJaw.z,
                    0.46, 0.24, 0.58, cHeadTop, cHeadTop, cHeadBot);
            TectonicRidgeRenderer.drawShadedBox(solid, pose, lowerJaw.x, lowerJaw.y, lowerJaw.z,
                    0.38, 0.16, 0.48, cHeadBot, cHeadBot, cHeadBot);
        }
        return true;
    }

    private static boolean drawToumaArmVortex(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                              Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 dir = to.subtract(from).lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : to.subtract(from).normalize();
        GrandMeshKit.machShockCone(buffers, pose, from, dir, 4.8 + t * 3.2, 0.24, 2.2 + t * 1.4,
                16, 0xd8e6f5, 0x28364d, 0xffffff, alpha);
        return true;
    }

    /** Index John's Pen: Sight-axis interlocking 3D platinum St. George rings + 72m Dragon's Breath beam. */
    private static boolean drawIndexSanctuaryBeam(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                  Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.cue() != Payloads.Cue.BEAM && cue.cue() != Payloads.Cue.RELEASE) return false;
        Vec3 end = from.distanceToSqr(to) < 1.0 ? from.add(0, 0, 36) : to;
        Vec3 axis = end.subtract(from).normalize();
        // 3 interlocking St. George Sanctuary astrolabe cones/rings aligned on Index's sight axis
        for (int r = 0; r < 3; r++) {
            Vec3 ringCenter = from.add(axis.scale(0.9 + r * 0.85));
            GrandMeshKit.machShockCone(buffers, pose, ringCenter, axis, 0.45,
                    0.65 + r * 0.42, 0.72 + r * 0.42, 18, 0xf2e4b8, 0x4d3f1b, 0xffffff, alpha * 0.92f);
        }
        GrandMeshKit.prismaticBeamTube(buffers, pose, from.add(axis.scale(1.2)), end,
                0.26 * (1 - 0.35 * t), 0.84 * (1 - 0.3 * t), 12,
                0xf5e6b8, 0x38598a, 0xfffff8, t * 5f, alpha);
        return true;
    }

    private static boolean drawBlackWings(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                          Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 base = from.add(0, 1.1, 0);
        // 12-pronged colossal obsidian dark-matter jet wings fanning skyward & slamming forward
        for (int side : new int[]{-1, 1}) {
            for (int p = 0; p < 6; p++) {
                double spread = side * (0.45 + p * 0.28);
                double height = 3.2 + p * 1.45 * (1.0 - t * 0.25);
                var pts = List.of(
                        base,
                        base.add(spread * 2.8, height * 0.55, -0.8),
                        base.add(spread * 5.6, height, 1.2 + t * 2.4)
                );
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, pts, 0.48, 0.24,
                        0x181621, 0x0a0810, 0x8a38b8, alpha * 0.94f);
            }
        }
        return true;
    }

    private static boolean drawWhiteWings(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                          Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 base = from.add(0, 1.25, 0);
        for (int side : new int[]{-1, 1}) {
            for (int w = 0; w < 3; w++) {
                double span = side * (4.5 + w * 2.8);
                double lift = 4.2 + w * 2.1;
                var pts = List.of(
                        base,
                        base.add(span * 0.48, lift * 0.72, -0.6),
                        base.add(span, lift, 0.8)
                );
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, pts, 0.62, 0.22,
                        0xf2f7ff, 0x6b92c4, 0xffffff, alpha * 0.95f);
            }
        }
        if (cue.cue() == Payloads.Cue.BEAM && from.distanceToSqr(to) > 1.0) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from.add(0, 8.5, 0), to,
                    0.18, 0.54, 10, 0xe8f4ff, 0x4b78b0, 0xffffff, t * 5f, alpha);
        }
        return true;
    }

    private static boolean drawKakineConstructWave(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                   Vec3 from, Vec3 to, float t, float alpha) {
        GrandMeshKit.canyonSlashTrench(buffers, pose, from, to.distanceToSqr(from) < 1.0 ? from.add(0, 0, 18) : to,
                1.4, 2.8 * (1 - 0.3 * t), 0xf0f4fa, 0x5c7399, 0xffffff, Math.min(1f, t * 2.2f), alpha);
        return true;
    }

    private static boolean drawPriestCometCrash(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 sky = to.add(-4.0, 24.0, -4.0);
        GrandMeshKit.prismaticBeamTube(buffers, pose, sky, to, 0.45 * (1 - 0.4 * t), 1.25 * (1 - 0.3 * t),
                8, 0xd96b27, 0x4a2416, 0xffe6a3, t * 4f, alpha);
        GrandMeshKit.machShockCone(buffers, pose, to, new Vec3(0, 1, 0), 3.8 + t * 3.0, 0.8, 5.6 + t * 3.4,
                20, 0xc97b42, 0x4a3528, 0xffe8b3, alpha);
        return true;
    }

    private static boolean drawSogiitaAurora(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                             Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 dir = to.subtract(from).lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : to.subtract(from).normalize();
        int[] aurora = {0xff5978, 0xffb84d, 0x52eb94, 0x54b8ff, 0xb266ff};
        for (int i = 0; i < aurora.length; i++) {
            GrandMeshKit.machShockCone(buffers, pose, from.add(dir.scale(i * 2.1 + t * 4.5)), dir.scale(-1),
                    2.4, 0.35 + i * 0.12, 1.9 + i * 0.45 + t * 1.4, 16,
                    aurora[i], 0x262042, 0xffffff, alpha * (0.88f - i * 0.08f));
        }
        return true;
    }

    private static boolean drawSaintGrandSlash(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                               Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 end = from.distanceToSqr(to) < 1.5 ? from.add(0, 0, 22) : to;
        boolean curtana = cue.skill().equals("curtana_slice");
        int solid = curtana ? 0x9e54d9 : 0xdfe8f7;
        int sheath = curtana ? 0x2b1242 : 0x284775;
        int core = curtana ? 0xf5d6ff : 0xfff8db;
        GrandMeshKit.canyonSlashTrench(buffers, pose, from.add(0, -0.3, 0), end.add(0, -0.3, 0),
                1.05, 2.9 * (1 - 0.3 * t), 0x4d4f57, sheath, core, Math.min(1f, t * 2.2f), alpha);
        return true;
    }

    /** 3-State Conditional Transcendents (Aradia & H.T. Trismegistus): distinct visual geometry for PREPARE, 3x MET, and BROKEN! */
    private static boolean drawConditionalTranscendent(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                       Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.cue() == Payloads.Cue.CANCEL) {
            // State 3: Condition Broken -> shattered grey-violet lunar fragments
            GrandMeshKit.wireCageDome(buffers, pose, from.add(0, 1.0, 0), 2.2 + t * 1.8, 3, t * 3f,
                    0x6e6878, 0xb8b0c4, alpha * 0.65f);
            return true;
        }
        if (cue.skill().equals("aradia_aid") || cue.step() == 0) {
            // State 1: Condition Preparation -> crisp single silver-lunar charging ring
            GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, to, 3.6, false, null,
                    t * 20f, 0x7eb8ff, 0x1f3b66, 0xe8f4ff, alpha);
            return true;
        }
        // State 2: Condition Met (3x Triple Multiplication!) -> 3 nested sky-lightning pillars / dual-element spiral
        for (int k = 0; k < 3; k++) {
            double ang = k * (2.0 * Math.PI / 3.0) + t * 2.5;
            Vec3 offset = new Vec3(Math.cos(ang) * 1.65, 0, Math.sin(ang) * 1.65);
            GrandMeshKit.prismaticBeamTube(buffers, pose, to.add(offset).add(0, 22.0, 0), to.add(offset),
                    0.20 * (1 - 0.35 * t), 0.58 * (1 - 0.3 * t), 8,
                    0x88ccff, 0x214478, 0xffffff, t * 6f + k, alpha);
        }
        return true;
    }

    private static boolean drawHighTierDomainBurst(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                   Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 center = cue.cue() == Payloads.Cue.FIELD ? to : (from.distanceToSqr(to) > 1.0 ? to : from);
        double r = Math.max(4.5, Math.min(26.0, cue.size())) * (0.45 + 0.55 * Math.min(1.0, Math.sqrt(t * 2.2)));
        int solid = switch (cue.skill()) {
            case "secret_chief_command" -> 0xd9486b;
            case "wind_hammer_tempest" -> 0x42b872;
            case "theosophy_earth_cradle" -> 0xe6c35c;
            case "bain_marie_transmute" -> 0xebba4d;
            case "succubus_tail_parry", "shadow_swallow_counter" -> 0x7a42b8;
            default -> 0x6bb8ff;
        };
        GrandMeshKit.wireCageDome(buffers, pose, center.add(0, 0.8, 0), r * 0.55, 5, t * 2.2f, solid, 0xffffff, alpha * 0.85f);
        if (cue.cue() == Payloads.Cue.BEAM && from.distanceToSqr(to) > 1.0) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.18, 0.52, 8, solid, 0x241d38, 0xffffff, t * 5f, alpha);
        }
        return true;
    }

    private ApexGrandFx() {}
}
