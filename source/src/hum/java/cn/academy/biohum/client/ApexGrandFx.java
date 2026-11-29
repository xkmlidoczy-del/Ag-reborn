package cn.academy.biohum.client;

import cn.academy.biohum.ApexArtsManager;
import cn.academy.biohum.Payloads;
import com.mojang.blaze3d.vertex.PoseStack;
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
 * Grand VFX 6.0 (rc9) Cosmic & Apex 3D Renderer for T7 Magic Gods, T6 Abyss / Secret Chiefs, and T5/T4 Overlords.
 *
 * Eliminates all `drawShadedBox` placeholder cubes for cosmic treasures & dragon heads in favor of:
 * - High Priest (T7): 160m tilted gilded Sanskrit Dharma planetary ring + 28m sculpted 5-finger Buddha mudra palm + 6m Sumeru bell
 * - Nephthys (T7): 65m overhead Inverted Styx celestial wave sea + 3 multi-elevation causal streams + 24m double-helix bandage tower + 3D golden royal coffin
 * - Niang-Niang (T7): 150m 28-Constellation celestial compass dome + openwork carved Dragon Jade Disc + segmented lightning whip + 18m 3D purple-gold Qiankun furnace dome
 * - CRC / Coronzon / Alice / Aiwass / Kingsford (T6): GLSL-backed refractive planetary tomb, 26m Qliphoth abyss tree, cosmic Wonderland doors, platinum refraction astrolabe
 * - Touma 8-Dragon (T5): 8 distinct multi-facet sculpted dragon skulls with horns & open jaws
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
                case ApexArtsManager.KIND_PRIEST_DHARMA -> renderPriestDharmaState(st, buffers, pose, cam, age);
                case ApexArtsManager.KIND_NEPHTHYS -> renderNephthysState(st, buffers, pose, cam, age, t, false);
                case ApexArtsManager.KIND_NEPHTHYS_STYX -> renderNephthysState(st, buffers, pose, cam, age, t, true);
                case ApexArtsManager.KIND_NIANG -> renderNiangState(st, buffers, pose, cam, age, t);
                case ApexArtsManager.KIND_NIANG_QIANKUN -> renderNiangQiankunFurnace(st, buffers, pose, cam, age);
                case ApexArtsManager.KIND_CRC_TOMB -> renderCrcWallsState(st, buffers, pose, cam, age);
                case ApexArtsManager.KIND_CORONZON -> renderCoronzonRitualState(st, buffers, pose, cam, age);
                case ApexArtsManager.KIND_ALICE_DOORS -> renderAliceDoorsState(st, buffers, pose, cam, age);
                case ApexArtsManager.KIND_AIWASS -> renderAiwassRefractState(st, buffers, pose, cam, age);
            }
        }
        buffers.endBatch(BioGrandMaterial.IRIS_SOLID_SCULPT);
        buffers.endBatch(BioGrandMaterial.DARK_SHEATH);
        if (BioGrandMaterial.glowEnabled()) {
            buffers.endBatch(BioGrandMaterial.HDR_BRIGHT_CORE);
        }
        BioCosmicShaders.endCosmicBatches(buffers);
    }

    public static boolean drawCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                  Vec3 from, Vec3 to, float t, float alpha) {
        return switch (cue.skill()) {
            // 1. Nephthys & Niang-Niang T7 Cosmic Arts
            case "bandage_divide_storm", "linen_lash_cadence", "royal_coffin_seal", "inverted_styx_deluge" ->
                    drawNephthysCosmicCue(cue, buffers, pose, from, to, t, alpha);
            case "taishang_treasure_barrage", "immortal_talisman", "sleeve_talisman_dart",
                 "five_thunder_sky_pillar", "qiankun_furnace_dome" ->
                    drawNiangCosmicCue(cue, buffers, pose, from, to, t, alpha);
            // 2. High Priest T7 Cosmic Arts
            case "comet_mudra_crash", "vajra_palm_shock", "sutra_pillar_cage", "tectonic_clap_convergence", "priest_earth_wave" ->
                    drawPriestCosmicCue(cue, buffers, pose, from, to, t, alpha);
            // 3. Othinus New Volley & Fading Echo
            case "othinus_bone_bolt_volley", "twilight_rune_bolt", "broken_spear_shock", "fading_crossbow_echo" ->
                    drawOthinusVolleyCue(cue, buffers, pose, from, to, t, alpha);
            // 4. Aiwass T6
            case "horus_aeon_refraction", "aiwass_manifest", "platinum_feather_pulse", "aeon_gravity_crush", "solar_halo_sever" ->
                    drawAiwassCue(cue, buffers, pose, from, to, t, alpha);
            // 5. Fiamma T5/T4 Articulated Third Hand & Bethlehem Star
            case "holy_right", "holy_right_cleave_sky", "holy_right_intercept", "holy_right_close", "bethlehem_star" ->
                    drawFiammaThirdHand(cue, buffers, pose, from, to, t, alpha);
            // 6. Ollerus T5 Zero-Projectile Void Implosion
            case "norse_throne", "hlidskjalf_step", "throne_void_pulse", "unexplained_spear_arc", "asgard_twilight_field" ->
                    drawOllerusImplosion(cue, buffers, pose, from, to, t, alpha);
            // 7. CRC T6 Rose Cross & 24-Facet Rotary Hyacinth Diamond
            case "rose_cross_flash", "seven_walled_tomb", "hyacinth_silver_ray", "planetary_orbit_crush", "rotary_diamond_prism" ->
                    drawCrcCue(cue, buffers, pose, from, to, t, alpha);
            // 8. Coronzon T6 Qliphoth & Adikalika
            case "magick_flaming_sword", "coronzon_manifest", "adikalika", "abyss_hair_lance",
                 "qliphoth_shell_rupture", "aethyr_portal_barrage" ->
                    drawCoronzonFlamingSword(cue, buffers, pose, from, to, t, alpha);
            // 9. Alice T6 Wonderland Doors, Card March & Tea Party
            case "alice_door_bridge", "wonderland_link", "wonderland_corridor", "card_soldier_march", "tea_party_gravity_flip" ->
                    drawAliceCue(cue, buffers, pose, from, to, t, alpha);
            // 10. Touma 8-Dragon Sculpted Skulls & Concept Shatter
            case "dragon_strike", "dragon_eight_jaw_cage", "dragon_jaw_snap" ->
                    drawToumaEightDragons(cue, buffers, pose, from, to, t, alpha);
            case "arm_manifest", "ib_feint_dash", "ib_precog_weave", "imagine_breaker",
                 "world_rejecter", "world_reentry", "shadow_step_approach" ->
                    drawConceptBreakerCue(cue, buffers, pose, from, to, t, alpha);
            // 11. Index, Accelerator, Kakine, Sogiita, Aleister, Kingsford & Conditional Transcendents
            case "dragon_breath_beam", "st_george_sanctuary", "grimoire_feather_dart", "hymn_note_pulse" ->
                    drawIndexSanctuaryBeam(cue, buffers, pose, from, to, t, alpha);
            case "black_wings", "black_wing_slam", "black_feather_shear" ->
                    drawBlackWings(cue, buffers, pose, from, to, t, alpha);
            case "white_wings", "white_wing_halo_lance", "angelic_feather_barrage", "wind_plasma" ->
                    drawWhiteWingsAndPlasma(cue, buffers, pose, from, to, t, alpha);
            case "dark_matter_rhino_wave", "primeval_feather_lance", "dark_matter_wings", "dark_feather_fan",
                 "dark_matter_screen", "dark_forge", "material_body", "material_counterform", "white_wing_flight" ->
                    drawKakineConstructWave(cue, buffers, pose, from, to, t, alpha);
            case "aurora_rising_leap", "amazing_punch", "guts_shock_jab" ->
                    drawSogiitaAurora(cue, buffers, pose, from, to, t, alpha);
            case "ascalon_cleave", "curtana_slice", "valkyrie_swan_charge", "zero_thorns_parry", "maid_sonic_suplex",
                 "dimensional_shard_slash", "pattern_zero_sever", "ascalon_shock_slash", "saint_tidal_charge" ->
                    drawSaintGrandSlash(cue, buffers, pose, from, to, t, alpha);
            case "triple_loading", "aradia_aid", "lunar_sickle_bolt", "witch_moonfall_judgment",
                 "steward_cane", "steward_spatial_tray", "hermes_cutlery_volley", "thrice_great_constellation" ->
                    drawConditionalTranscendent(cue, buffers, pose, from, to, t, alpha);
            case "secret_chief_command", "artificial_halo_suppression", "aim_prism_volley", "fuse_wings",
                 "sample_shoggoth_wave", "cyborg_vector_shift", "wind_hammer_tempest", "flour_bastion_shift",
                 "theosophy_earth_cradle", "elementary_unravel", "elemental_triad_bolt", "astral_lotus_ward", "hermetic_pillar_bind",
                 "succubus_tail_parry", "cold_mistress", "succubus_lash_snap", "carnival_chain_tempest",
                 "bain_marie_transmute", "alchemist_rescue", "mercury_alembic_drop", "philosopher_elixir_surge",
                 "shadow_swallow_counter", "shadow_intake", "vulture_shadow_thorn", "theban_eclipse_maelstrom",
                 "blasting_rod_tenfold", "archetype_suppress_pulse", "aleister_staff", "aleister_spiritual_trip",
                 "aleister_spiritual_rapier", "aleister_karma", "blasting_rod", "aleister_vitals", "aleister_interlock" ->
                    drawHighTierDomainBurst(cue, buffers, pose, from, to, t, alpha);
            default -> false;
        };
    }

    // ===================== T7 COSMIC PERSISTENT DOMAINS =====================

    /** High Priest 160m-Span Tilted Gilded Sanskrit Dharma Planetary Ring. */
    private static void renderPriestDharmaState(Payloads.ApexState st, MultiBufferSource buffers, PoseStack.Pose pose,
                                                Vec3 cam, float age) {
        Vec3 ground = st.secondary().subtract(cam);
        Vec3 skyWheel = ground.add(0, 56.0, 0);
        // Outer 80m-radius (160m diameter!) tilted gilded Dharma wheel
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, skyWheel, new Vec3(0.22, 1.0, -0.15),
                66.0, 80.0, 3.2, 36, age * 0.012f, 0xe0a938, 0xfff8d6, true, 1.0f);
        // Inner counter-rotating Vajra lotus ring
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, skyWheel.add(0, -3.5, 0), new Vec3(-0.18, 1.0, 0.20),
                36.0, 44.0, 2.2, 28, -age * 0.019f, 0xc97b28, 0xffefad, true, 1.0f);
        // Ground gravity-suppression lotus perimeter
        GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, ground, st.radius(), false, null,
                age * 0.5f, 0xd99b26, 0x4a2e10, 0xfff3b8, 0.78f);
    }

    /** Nephthys 65m Overhead Inverted Styx Celestial Wave Sea + 3 Severable Causal Streams. */
    private static void renderNephthysState(Payloads.ApexState st, MultiBufferSource buffers, PoseStack.Pose pose,
                                            Vec3 cam, float age, float t, boolean fullStyxCanopy) {
        Vec3 finger = st.primary().subtract(cam);
        Vec3 target = st.secondary().subtract(cam);

        if (fullStyxCanopy) {
            Vec3 skySea = target.add(0, 48.0, 0);
            // 65m-diameter Inverted Styx Celestial Wave Sea with cosmic starlight + rising golden teardrops
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, skySea, new Vec3(0.06, 1.0, 0.08),
                    6.0, 34.0, 2.6, 28, -age * 0.016f, 0x1b4965, 0x89c2d9, false, 0.88f);
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, skySea.add(0, -2.0, 0), new Vec3(0, 1, 0),
                    30.0, 35.5, 1.4, 28, age * 0.012f, 0xd9b24c, 0xfff8d6, true, 1.0f);
            for (int d = 0; d < 8; d++) {
                double ang = d * (Math.PI * 0.25) + age * 0.03;
                double r = 8.0 + (d % 3) * 7.5;
                double rise = ((age * 0.35 + d * 6.0) % 44.0);
                Vec3 drop = target.add(Math.cos(ang) * r, 2.0 + rise, Math.sin(ang) * r);
                GrandMeshKit.sculptedSphere(buffers, pose, drop, 0.34, 4, 6, 0x62d4ff, 0xfff6cc, false, true, 0.9f);
            }
        } else if (age < 22f) {
            float dropFall = Mth.clamp(age / 14f, 0f, 1f);
            Vec3 dropPos = finger.add(0, -dropFall * 0.65, 0);
            GrandMeshKit.sculptedSphere(buffers, pose, dropPos, 0.14, 4, 8, 0x5cd6ff, 0xfff2b2, false, false, 1f);
        }

        double crownR = (fullStyxCanopy ? st.radius() * 0.65 : 1.55) + 0.25 * Math.sin(age * 0.22);
        GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, target, crownR, false, null,
                age, 0x4bc4e8, 0x194d66, 0xfff3b8, 0.88f * (1f - t * 0.20f));

        if (age >= 8f) {
            float flow = Mth.clamp((age - 8f) / 38f, 0.08f, 1.0f);
            for (int i = 0; i < 3; i++) {
                boolean intact = (st.stateMask() & (1 << i)) != 0;
                Vec3 start = ApexArtsManager.nephthysTributaryStart(st.secondary(), st.auxData(), i).subtract(cam);
                Vec3 dest = target.add(0, 0.25 + i * 0.35, 0);
                double limit = intact ? flow : Math.min(flow, 0.42f);
                var pts = new ArrayList<Vec3>(9);
                for (int k = 0; k < 9; k++) {
                    double q = (k / 8.0) * limit;
                    Vec3 base = start.lerp(dest, q);
                    double wave = Math.sin(q * Math.PI * 3.0 - age * 0.35 + i) * 0.34 * (1.0 - q);
                    double lift = (i == 2 ? Math.sin(q * Math.PI) * 1.4 : Math.sin(q * Math.PI) * 0.35);
                    pts.add(base.add(wave, lift, -wave * 0.6));
                }
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, pts, intact ? 0.26 : 0.12, 0.10,
                        intact ? 0x3bb8e0 : 0x596570, intact ? 0x144761 : 0x262b30,
                        intact ? 0xd9fbff : 0x8fa3b0, intact ? 0.94f : 0.42f);
            }
        }
    }

    /** Niang-Niang 150m 28-Constellation Celestial Compass + Sculpted Openwork Dragon Jade Disc & Segmented Whip. */
    private static void renderNiangState(Payloads.ApexState st, MultiBufferSource buffers, PoseStack.Pose pose,
                                         Vec3 cam, float age, float t) {
        Vec3 caster = st.primary().subtract(cam);
        Vec3 enemy = st.secondary().subtract(cam);
        Vec3 fwd = enemy.subtract(caster).multiply(1, 0, 1);
        if (fwd.lengthSqr() < 1e-4) fwd = new Vec3(0, 0, 1);
        else fwd = fwd.normalize();
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x).normalize();

        // 1. Overhead 150m-Diameter (75m radius) 28-Constellation Daoist Star Compass Dome!
        Vec3 skyCompass = caster.add(0, 58.0, 0);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, skyCompass, new Vec3(0, 1, 0),
                58.0, 75.0, 2.4, 28, age * 0.009f, 0x3a1c5e, 0xffd166, false, 0.85f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, skyCompass.add(0, -1.8, 0), new Vec3(0, 1, 0),
                34.0, 40.0, 1.6, 28, -age * 0.015f, 0xd4a238, 0xfff6cc, true, 1.0f);

        float enter = Mth.clamp(age / 14f, 0f, 1f);
        boolean shieldHit = (st.auxData() & 0xF) > 0;

        // 2. Treasure 1: Sculpted Openwork Dragon Jade Disc (NO drawShadedBox cube!)
        Vec3 jadePos = caster.add(fwd.scale(Mth.lerp(enter, 0.6, 2.8))).add(0, 1.35 + 0.14 * Math.sin(age * 0.18), 0);
        GrandMeshKit.openworkJadeDisc(buffers, pose, jadePos, fwd, 1.15, age * 0.06f,
                shieldHit ? 0xa8ffdb : 0x38b87c, 0xffd166);
        if (shieldHit) {
            GrandMeshKit.machShockCone(buffers, pose, jadePos, fwd, 2.2, 0.85, 2.15, 16,
                    0xffe680, 0x246b47, 0xffffff, 0.92f);
        }

        // 3. Treasure 2: Golden Dragon-Binding Rope Helix
        double ropeR = Mth.lerp(enter, 4.8, 1.30) + 0.12 * Math.sin(age * 0.3);
        var ropePts = new ArrayList<Vec3>(16);
        for (int i = 0; i <= 15; i++) {
            double ang = (i / 15.0) * Math.PI * 3.5 + age * 0.22;
            ropePts.add(enemy.add(Math.cos(ang) * ropeR, 0.22 + (i % 3) * 0.12, Math.sin(ang) * ropeR));
        }
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, ropePts, 0.15, 0.10,
                0xe6b43c, 0x6e4811, 0xfff5ba, 0.95f);

        // 4. Treasure 3: Tapered 7-Node Purple-Lightning God-Striking Whip
        Vec3 highPortal = enemy.add(side.scale(2.4)).add(0, Mth.lerp(enter, 13.0, 8.6), 0);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, highPortal, new Vec3(0, 1, 0),
                1.1, 2.2, 0.35, 16, age * 0.08f, 0x9d4edd, 0xffe066, true, 0.95f);
        var whipNodes = new ArrayList<Vec3>(7);
        for (int seg = 0; seg < 7; seg++) {
            double q = seg / 6.0;
            whipNodes.add(highPortal.lerp(enemy.add(0, 1.5, 0), q * 0.78)
                    .add(Math.sin(age * 0.32 + seg) * 0.35 * q, 0, Math.cos(age * 0.28 + seg) * 0.35 * q));
        }
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, whipNodes, 0.22, 0.16,
                0xc77dff, 0x3c096c, 0xfff3b0, 0.96f);
    }

    /** Niang-Niang 18m 3D Purple-Gold Eight-Trigram Qiankun Alchemy Furnace Dome. */
    private static void renderNiangQiankunFurnace(Payloads.ApexState st, MultiBufferSource buffers, PoseStack.Pose pose,
                                                  Vec3 cam, float age) {
        Vec3 center = st.secondary().subtract(cam);
        double r = st.radius();
        // Lower & upper gilded Eight-Trigram furnace rings + geodesic purple-flame cage
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, center.add(0, 0.35, 0), new Vec3(0, 1, 0),
                r - 0.8, r + 0.4, 0.75, 24, age * 0.02f, 0xb5832c, 0xffe699, true, 1.0f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, center.add(0, 7.5, 0), new Vec3(0, 1, 0),
                r * 0.45, r * 0.62, 0.95, 20, -age * 0.03f, 0x9d4edd, 0xffd166, true, 1.0f);
        GrandMeshKit.wireCageDome(buffers, pose, center, r, 8, age * 0.04f, 0xc77dff, 0xffe699, 0.88f);
    }

    /** CRC 7-Walled Planetary Tomb rendered with gravitational_refraction dispersion glass! */
    private static void renderCrcWallsState(Payloads.ApexState st, MultiBufferSource buffers, PoseStack.Pose pose,
                                            Vec3 cam, float age) {
        Vec3 center = st.primary().subtract(cam).add(0, 1.05, 0);
        int mask = st.stateMask();
        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);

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
                if (i % 3 == 2) continue;
                double a0 = (i * 2.0 * Math.PI) / panels + spin;
                double a1 = ((i + 0.78) * 2.0 * Math.PI) / panels + spin;
                Vec3 p0 = center.add(e1.scale(Math.cos(a0) * r)).add(e2.scale(Math.sin(a0) * r));
                Vec3 p1 = center.add(e1.scale(Math.cos(a1) * r)).add(e2.scale(Math.sin(a1) * r));
                Vec3 upOff = normal.scale(0.38 + layer * 0.04);

                int faceCol = BioGrandMaterial.shadeAnalytical(e1.x, e1.y, e1.z, p0, sRgb, cRgb, 2.4, 1.0f);
                GrandMeshKit.quad(solid, pose, p0.subtract(upOff), p1.subtract(upOff), p1.add(upOff), p0.add(upOff), faceCol);
                BioCosmicShaders.quadRefraction(buffers, pose,
                        p0.subtract(upOff.scale(1.25)), p1.subtract(upOff.scale(1.25)),
                        p1.add(upOff.scale(1.25)), p0.add(upOff.scale(1.25)),
                        0f, 0f, 1f, 1f, cRgb, 0.52f);
            }
        }
    }

    /** Coronzon 26m Overhead 10-Sephiroth Qliphoth Abyss Tree + 4 Destructible Node Tethers. */
    private static void renderCoronzonRitualState(Payloads.ApexState st, MultiBufferSource buffers, PoseStack.Pose pose,
                                                  Vec3 cam, float age) {
        Vec3 center = st.secondary().subtract(cam);
        Vec3 crown = center.add(0, 22.0, 0);
        int mask = st.stateMask();

        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, crown, new Vec3(0, 1, 0),
                4.5, 16.5, 1.8, 24, -age * 0.02f, 0x480ca8, 0xf72585, false, 0.88f);
        GrandMeshKit.wireCageDome(buffers, pose, crown, 11.5, 6, age * 0.05f, 0xb5179e, 0xffd166, 0.90f);
        // 10 Qliphoth Sephiroth Abyss Spheres
        for (int s = 0; s < 10; s++) {
            double ang = s * (Math.PI * 0.2) + age * 0.025;
            double r = (s == 0 || s == 9) ? 0.0 : (5.5 + (s % 2) * 3.8);
            double yOff = (s - 4.5) * 1.15;
            GrandMeshKit.sculptedSphere(buffers, pose, crown.add(Math.cos(ang) * r, yOff, Math.sin(ang) * r),
                    0.95, 5, 8, 0x240046, 0xff4d6d, true, false, 0.94f);
        }

        for (int i = 0; i < 4; i++) {
            double ang = i * (Math.PI * 0.5) + 0.38;
            Vec3 nodePos = center.add(Math.cos(ang) * 11.5, 0.4, Math.sin(ang) * 11.5);
            boolean alive = (mask & (1 << i)) != 0;
            if (alive) {
                GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, nodePos, 1.9, false, null,
                        age, 0xb8283e, 0x420d17, 0xffd280, 0.9f);
                GrandMeshKit.prismaticBeamTube(buffers, pose, nodePos, crown, 0.14, 0.38, 6,
                        0xb82e43, 0x450d18, 0xffd98c, age * 0.08f, 0.85f);
            } else {
                GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, nodePos, 1.2, false, null,
                        0f, 0x4a4648, 0x242122, 0x7a7275, 0.35f);
            }
        }
    }

    /** Alice Wonderland Doors with cosmic_abyss_portal parallax interior panes! */
    private static void renderAliceDoorsState(Payloads.ApexState st, MultiBufferSource buffers, PoseStack.Pose pose,
                                              Vec3 cam, float age) {
        Vec3 a = st.primary().subtract(cam);
        Vec3 b = st.secondary().subtract(cam);
        drawWonderlandDoor(buffers, pose, a, b.subtract(a), age, 0xe8ba54, 0xff4d6d);
        drawWonderlandDoor(buffers, pose, b, a.subtract(b), age + 11f, 0x61b8ff, 0x7209b7);

        double span = a.distanceTo(b);
        if (span > 1.5) {
            var bridgePts = new ArrayList<Vec3>(13);
            for (int i = 0; i <= 12; i++) {
                double q = i / 12.0;
                double arch = Math.sin(q * Math.PI) * Math.min(9.5, 2.8 + span * 0.22);
                bridgePts.add(a.lerp(b, q).add(0, 2.4 + arch, 0));
            }
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, bridgePts, 0.52, 0.14,
                    0xf2d179, 0x3f2c66, 0xfff7d6, 0.82f);
        }
    }

    private static void drawWonderlandDoor(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 base, Vec3 towardOther,
                                           float age, int frameRgb, int portalRgb) {
        Vec3 fwd = towardOther.multiply(1, 0, 1);
        if (fwd.lengthSqr() < 1e-4) fwd = new Vec3(0, 0, 1);
        else fwd = fwd.normalize();
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x).normalize();

        Vec3 lBot = base.subtract(side.scale(0.82));
        Vec3 lTop = lBot.add(0, 2.55, 0);
        Vec3 rBot = base.add(side.scale(0.82));
        Vec3 rTop = rBot.add(0, 2.55, 0);
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(lBot, lTop, rTop, rBot),
                0.16, 0.14, frameRgb, 0x3d2b14, 0xffffff, 1.0f);

        Vec3 p0 = base.subtract(side.scale(0.68)).add(0, 0.08, 0);
        Vec3 p1 = base.add(side.scale(0.68)).add(0, 0.08, 0);
        BioCosmicShaders.quadCosmicPortal(buffers, pose,
                p0, p1, p1.add(0, 2.38, 0), p0.add(0, 2.38, 0),
                0f, 0f, 1f, 1f, portalRgb, frameRgb, 0.90f);
    }

    private static void renderAiwassRefractState(Payloads.ApexState st, MultiBufferSource buffers, PoseStack.Pose pose,
                                                 Vec3 cam, float age) {
        Vec3 center = st.primary().subtract(cam).add(0, 1.35, 0);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, center.add(0, 2.2, 0), new Vec3(0.15, 1.0, -0.1),
                2.4, 4.6, 0.45, 24, age * 0.04f, 0xf2ebd9, 0xffffff, true, 1.0f);
        GrandMeshKit.voronoiConceptShatter(buffers, pose, center, 3.8, 8, 0xfff8dc, (age % 40f) / 40f, 0.42f);
        GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, st.primary().subtract(cam), Math.min(24.0, st.radius() * 0.5),
                false, null, age * 0.6f, 0xe6dec8, 0x4f4a3d, 0xfffff0, 0.72f);
    }

    // ===================== INSTANTANEOUS COSMIC & GRAND CUES =====================

    private static boolean drawPriestCosmicCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                               Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.skill().equals("vajra_palm_shock") && cue.cue() == Payloads.Cue.PARRY) {
            // 6m Sculpted Golden Sumeru Bell on defense!
            GrandMeshKit.sculptedSphere(buffers, pose, from.add(0, 2.2, 0), 2.8 + t * 0.6, 8, 16,
                    0xe0a938, 0xfff8dc, false, true, alpha);
            GrandMeshKit.machShockCone(buffers, pose, from, new Vec3(0, 1, 0), 5.2, 1.8, 3.8 + t * 2.4,
                    20, 0xffd166, 0x5c3811, 0xffffff, alpha);
            return true;
        }
        if (cue.skill().equals("comet_mudra_crash")) {
            // 28m Sculpted 5-Finger Buddha Mudra Palm descending from parted fireclouds!
            Vec3 skyStart = to.add(-6.0, 32.0, -6.0);
            Vec3 palmPos = skyStart.lerp(to.add(0, 3.5, 0), Mth.clamp(t * 2.2f, 0.15f, 1.0f));
            GrandMeshKit.sculptedBuddhaPalm(buffers, pose, palmPos, to.subtract(skyStart).normalize(),
                    9.5, 0xe0a938, 0xfff8dc);
            GrandMeshKit.machShockCone(buffers, pose, to, new Vec3(0, 1, 0), 5.5 + t * 4.5, 1.2, 9.5 + t * 5.0,
                    24, 0xffb703, 0x5c2b12, 0xffffe0, alpha);
            return true;
        }
        if (cue.skill().equals("tectonic_clap_convergence")) {
            for (int s : new int[]{-1, 1}) {
                Vec3 handStart = to.add(s * (11.0 * (1.0 - Mth.clamp(t * 1.8f, 0f, 0.75f))), 4.5, 0);
                GrandMeshKit.sculptedBuddhaPalm(buffers, pose, handStart, new Vec3(-s, -0.15, 0), 5.5, 0xd99b26, 0xfff3b8);
            }
            GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, to, Math.max(8.0, cue.size() * t * 1.4),
                    false, null, t * 25f, 0xe8a838, 0x593411, 0xfff8dc, alpha);
            return true;
        }
        // vajra_palm_shock / sutra_pillar_cage / priest_earth_wave
        GrandMeshKit.sculptedBuddhaPalm(buffers, pose, from.lerp(to, Math.min(1f, 0.3f + t * 0.7f)).add(0, 1.6, 0),
                to.subtract(from).lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : to.subtract(from).normalize(),
                3.4, 0xe0a938, 0xfff8dc);
        GrandMeshKit.canyonSlashTrench(buffers, pose, from, to.distanceToSqr(from) < 1.0 ? from.add(0, 0, 18) : to,
                1.35, 2.8 * (1 - 0.25 * t), 0x6e583f, 0x5c3811, 0xffe699, Math.min(1f, t * 2f), alpha);
        return true;
    }

    private static boolean drawNephthysCosmicCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                 Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.skill().equals("royal_coffin_seal")) {
            // 3D Sculpted Golden Pharaonic Royal Coffin enclosing target!
            Vec3 c = to.add(0, 1.25, 0);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose,
                    List.of(c.add(0, -1.25, 0), c.add(0, 0.35, 0), c.add(0, 1.45, 0)),
                    0.95, 0.78, 0xe6b83c, 0x1d4e6e, 0xfff8d6, alpha);
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, to.add(0, 0.2, 0), new Vec3(0, 1, 0),
                    1.2, 2.6, 0.3, 16, t * 3f, 0xd4a238, 0x89c2d9, true, alpha);
            return true;
        }
        if (cue.skill().equals("linen_lash_cadence")) {
            Vec3 fwd = to.subtract(from).lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : to.subtract(from).normalize();
            Vec3 side = GrandMeshKit.orthoA(fwd);
            for (int k = -1; k <= 1; k++) {
                var pts = List.of(from, from.lerp(to, 0.5).add(side.scale(k * 1.8)).add(0, 0.9, 0), to);
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, pts, 0.34 * (1 - 0.3f * t), 0.08,
                        0xf2efe4, 0x3d5a6c, 0xffffff, alpha);
            }
            return true;
        }
        // 24m-high Double-Helix Bandage Tower & 32-strand dispersal!
        Vec3 center = cue.cue() == Payloads.Cue.FIELD ? to : from.lerp(to, 0.5);
        double maxR = Math.max(6.5, Math.min(20.0, cue.size() * 0.7)) * (0.45 + 0.55 * Math.min(1.0, t * 2.2));
        for (int strand = 0; strand < 8; strand++) {
            var pts = new ArrayList<Vec3>(14);
            double baseAng = strand * (Math.PI * 0.25) + t * 5.8;
            for (int i = 0; i < 14; i++) {
                double q = i / 13.0;
                double r = maxR * (1.0 - 0.55 * q);
                double ang = baseAng + q * 6.2;
                pts.add(center.add(Math.cos(ang) * r, 0.2 + q * 18.5, Math.sin(ang) * r));
            }
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, pts, 0.42 * (1.0 - t * 0.3), 0.09,
                    0xf0ece1, 0x2c4d63, 0xfffdf5, alpha * 0.92f);
        }
        return true;
    }

    private static boolean drawNiangCosmicCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                              Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.skill().equals("five_thunder_sky_pillar")) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, to.add(0, 32.0, 0), to, 0.28 * (1 - 0.35 * t), 0.85 * (1 - 0.3 * t),
                    8, 0xc77dff, 0x3c096c, 0xfff3b0, t * 8f, alpha);
            GrandMeshKit.fractalLightningTree(buffers, pose, to.add(0, 32.0, 0), to, 1.25, 41,
                    0xe0aaff, 0x3c096c, 0xffffff, t * 16f, alpha);
            return true;
        }
        if (cue.cue() == Payloads.Cue.BEAM || cue.skill().equals("sleeve_talisman_dart")) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.14, 0.42, 6,
                    0xffd166, 0x5a189a, 0xffffff, t * 6f, alpha);
            return true;
        }
        GrandMeshKit.openworkJadeDisc(buffers, pose, to.add(0, 1.4, 0), new Vec3(0, 1, 0), 1.8 + t * 1.4, t * 4f,
                0x38b87c, 0xffd166);
        GrandMeshKit.machShockCone(buffers, pose, to, new Vec3(0, 1, 0), 2.8 + t * 2.4, 0.4, 2.4 + t * 1.6,
                16, 0x4cd98c, 0x5a189a, 0xfff5c2, alpha);
        return true;
    }

    private static boolean drawOthinusVolleyCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.cue() == Payloads.Cue.REFLECT) {
            GrandMeshKit.voronoiConceptShatter(buffers, pose, from, 2.8, 12, 0xffd166, t, alpha);
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.12, 0.36, 6,
                    0xffd166, 0x3c1e70, 0xffffff, t * 5f, alpha);
            return true;
        }
        if (cue.cue() == Payloads.Cue.BEAM && from.distanceToSqr(to) > 0.5) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.16, 0.48, 8,
                    0xf4c95d, 0x3c1e70, 0xffffff, t * 6f, alpha);
            return true;
        }
        GrandMeshKit.voronoiConceptShatter(buffers, pose, to, Math.max(3.5, cue.size() * 0.55), 12, 0xffe699, t, alpha);
        return true;
    }

    private static boolean drawAiwassCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                         Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.cue() == Payloads.Cue.CANCEL || cue.cue() == Payloads.Cue.REFLECT) {
            GrandMeshKit.voronoiConceptShatter(buffers, pose, from, 2.4, 10, 0xfff8dc, t, alpha);
            if (from.distanceToSqr(to) > 0.25) {
                GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.14, 0.42, 8,
                        0xf2ebd9, 0x575142, 0xffffff, t * 5f, alpha);
            }
            return true;
        }
        if (cue.cue() == Payloads.Cue.BEAM && from.distanceToSqr(to) > 0.5) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.22 * (1 - 0.35 * t), 0.68 * (1 - 0.3 * t), 10,
                    0xf2ebd9, 0x575142, 0xfffff8, t * 5f, alpha);
            return true;
        }
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, to.add(0, 1.2, 0), new Vec3(0, 1, 0),
                2.5, Math.max(4.5, cue.size() * 0.55), 0.45, 24, t * 3f, 0xf2ebd9, 0xffffff, true, alpha);
        return true;
    }

    private static boolean drawFiammaThirdHand(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                               Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.skill().equals("bethlehem_star")) {
            // 64m Overhead Inverted Cathedral Star Fortress Canopy + Golden Zenith Pillar!
            Vec3 skyFort = to.add(0, 28.0, 0);
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, skyFort, new Vec3(0, 1, 0),
                    14.0, 32.0, 2.6, 4, t * 0.4f, 0xe8b948, 0xfff8dc, true, alpha);
            GrandMeshKit.prismaticBeamTube(buffers, pose, skyFort, to, 0.45, 1.45, 8,
                    0xffb703, 0x6e1e10, 0xffffff, t * 4f, alpha * 0.88f);
            return true;
        }
        Vec3 target = (from.distanceToSqr(to) < 0.5 ? from.add(0, 0, 12) : to);
        Vec3 start = cue.cue() == Payloads.Cue.IMPACT ? to.add(-3.0, 5.5, -3.0) : from;
        Vec3 delta = target.subtract(start);
        double dist = Math.max(1.5, delta.length());
        Vec3 aimDir = delta.scale(1.0 / dist);
        Vec3 side = GrandMeshKit.orthoA(aimDir);
        Vec3 up = new Vec3(0, 1, 0);

        double armSpan = Math.min(14.0, Math.max(4.8, dist * 0.48));
        Vec3 shoulder = start.add(side.scale(0.85)).add(up.scale(0.95));
        Vec3 elbow = shoulder.add(side.scale(armSpan * 0.34)).add(up.scale(armSpan * 0.42)).add(aimDir.scale(armSpan * 0.28));
        Vec3 wrist = elbow.add(aimDir.scale(armSpan * 0.48)).subtract(up.scale(armSpan * 0.16));
        Vec3 palm = wrist.add(aimDir.scale(armSpan * 0.22));

        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(shoulder, elbow, wrist, palm),
                0.68 * (1 - 0.25 * t), 0.42, 0xd96b27, 0x5c190d, 0xfff0b8, alpha);
        for (int f = -2; f <= 2; f++) {
            Vec3 knuckle = palm.add(side.scale(f * 0.34)).add(up.scale((2 - Math.abs(f)) * 0.10));
            Vec3 midJoint = knuckle.add(aimDir.scale(0.95)).add(side.scale(f * 0.12));
            Vec3 fingerTip = midJoint.add(aimDir.scale(0.88));
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(palm, knuckle, midJoint, fingerTip),
                    0.18, 0.13, 0xeb8834, 0x661d0e, 0xfff6cf, alpha * 0.95f);
        }
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(palm, palm.lerp(target, 0.5), target),
                0.95 * (1 - 0.35 * t), 0.32, 0xf2a93b, 0x6e1e10, 0xffffe0, alpha);
        GrandMeshKit.canyonSlashTrench(buffers, pose, start.add(0, -0.6, 0), target.add(0, -0.4, 0),
                1.25, 3.4 * (1 - 0.3 * t), 0x593a2e, 0x7a2312, 0xfff2b2, Math.min(1f, t * 2.2f), alpha * 0.88f);
        return true;
    }

    /** Ollerus Hliðskjálf: strictly blank mid-segment, simultaneous multi-shell refractive implosion at target! */
    private static boolean drawOllerusImplosion(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 center = to.add(0, 0.9, 0);
        double outerR = Math.max(4.5, Math.min(18.0, cue.size())) * (1.0 - 0.75 * Mth.clamp(t * 1.45f, 0f, 1f));
        GrandMeshKit.voronoiConceptShatter(buffers, pose, center, Math.max(0.8, outerR * 0.65), 10, 0x64dfdf, t, alpha);
        for (int shell = 0; shell < 3; shell++) {
            GrandMeshKit.wireCageDome(buffers, pose, center, Math.max(0.45, outerR * (1.0 - shell * 0.24)),
                    4 + shell, -t * 3.5f + shell, 0x6bd9a8, 0xe8fff5, alpha * (0.92f - shell * 0.15f));
        }
        return true;
    }

    private static boolean drawCrcCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                      Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.skill().equals("rotary_diamond_prism")) {
            // 24-Facet Sculpted Hyacinth Diamond spinning overhead + refraction beams
            GrandMeshKit.sculptedSphere(buffers, pose, to.add(0, 2.4, 0), 2.2, 4, 6,
                    0xe2eafc, 0xffffff, false, true, alpha);
        }
        if (cue.skill().equals("seven_walled_tomb") && cue.cue() == Payloads.Cue.PARRY) {
            GrandMeshKit.voronoiConceptShatter(buffers, pose, to, cue.size() * (0.8 + t * 0.6), 14, 0xdbe8ff, t, alpha);
            return true;
        }
        if (cue.cue() == Payloads.Cue.BEAM && from.distanceToSqr(to) > 0.5) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.22 * (1 - 0.35 * t), 0.72 * (1 - 0.3 * t),
                    12, 0xf5c8dc, 0x5c1f4a, 0xffffff, t * 6f, alpha);
            return true;
        }
        GrandMeshKit.voronoiConceptShatter(buffers, pose, to.add(0, 1.0, 0), Math.max(4.0, cue.size() * 0.5), 12, 0xffc8dd, t, alpha);
        return true;
    }

    private static boolean drawCoronzonFlamingSword(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                    Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.skill().equals("abyss_hair_lance") && from.distanceToSqr(to) > 0.5) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.15, 0.44, 6,
                    0xb5179e, 0x240046, 0xffd166, t * 7f, alpha);
            return true;
        }
        if (cue.skill().equals("adikalika")) {
            GrandMeshKit.sculptedSphere(buffers, pose, to.add(0, 14.0, 0), 16.0 * (0.4 + 0.6 * t), 10, 20,
                    0x240046, 0xf72585, true, false, alpha * 0.85f);
        }
        Vec3 skyTop = to.add(0, 32.0, 0);
        GrandMeshKit.fractalLightningTree(buffers, pose, skyTop, to, 1.85, 93,
                0xff4d3b, 0x4d0d19, 0xfff2b8, t * 12f, alpha);
        GrandMeshKit.prismaticBeamTube(buffers, pose, skyTop, to, 0.36 * (1 - 0.35 * t), 1.12 * (1 - 0.3 * t),
                8, 0xd93829, 0x420b14, 0xfff0b8, t * 5f, alpha * 0.92f);
        return true;
    }

    private static boolean drawAliceCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                        Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.cue() == Payloads.Cue.MOVE || cue.cue() == Payloads.Cue.REFLECT) {
            drawWonderlandDoor(buffers, pose, from, to.subtract(from), t * 20f, 0xff4d6d, 0x7209b7);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose,
                    List.of(from, from.lerp(to, 0.5).add(0, 2.2, 0), to),
                    0.42 * (1 - 0.4 * t), 0.14, 0xf5cf6b, 0x3b2861, 0xfff9db, alpha);
            return true;
        }
        if (cue.skill().equals("card_soldier_march")) {
            Vec3 fwd = to.subtract(from).lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : to.subtract(from).normalize();
            Vec3 side = GrandMeshKit.orthoA(fwd);
            for (int k = -2; k <= 2; k++) {
                Vec3 cardPos = from.lerp(to, Math.min(1.0, 0.2 + t * 0.8)).add(side.scale(k * 0.95));
                drawWonderlandDoor(buffers, pose, cardPos, fwd, t * 15f + k, k % 2 == 0 ? 0xe63946 : 0x2b2d42, 0xfff8dc);
            }
            return true;
        }
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, to.add(0, 6.5, 0), new Vec3(0.2, 1.0, -0.15),
                4.0, Math.max(8.0, cue.size() * 0.65), 0.9, 20, t * 3f, 0xff758f, 0xffe699, false, alpha * 0.85f);
        return true;
    }

    /** Touma 8-Dragon with Sculpted Multi-Facet 3D Dragon Skulls (NO rectangular box jaws!). */
    private static boolean drawToumaEightDragons(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                 Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 delta = to.subtract(from);
        Vec3 fwd = delta.lengthSqr() < 0.25 ? new Vec3(0, 0, 1) : delta.normalize();
        Vec3 right = GrandMeshKit.orthoA(fwd);
        Vec3 up = right.cross(fwd).normalize();
        double baseReach = Math.min(28.0, Math.max(10.0, delta.length())) * Math.min(1.0, 0.30 + t * 2.4);

        int count = cue.skill().equals("dragon_jaw_snap") ? 1 : 8;
        for (int h = 0; h < count; h++) {
            double az = count == 1 ? 0.0 : ((h - 3.5) / 3.5) * 1.08;
            double el = count == 1 ? 0.08 : ((h % 2 == 0 ? 0.12 : 0.42) + (h == 0 || h == 7 ? 0.16 : 0.0));
            Vec3 headDir = fwd.scale(Math.cos(az) * Math.cos(el))
                    .add(right.scale(Math.sin(az) * Math.cos(el)))
                    .add(up.scale(Math.sin(el))).normalize();
            double reach = baseReach * (count == 1 ? 1.0 : (0.82 + (h % 3) * 0.11));

            var neckPts = new ArrayList<Vec3>(8);
            for (int s = 0; s < 8; s++) {
                double q = s / 7.0;
                double coil = Math.sin(q * Math.PI * 2.2 - t * 5.0 + h * 0.9) * (0.65 * q);
                neckPts.add(from.add(headDir.scale(reach * q))
                        .add(right.scale(coil))
                        .add(up.scale(Math.sin(q * Math.PI) * 1.25)));
            }
            int sCol = DRAGON_SOLID[h % 8];
            int cCol = DRAGON_CORE[h % 8];
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, neckPts, 0.44, 0.34,
                    sCol, 0x1c2030, cCol, alpha * 0.94f);
            Vec3 tip = neckPts.getLast();
            Vec3 prev = neckPts.get(neckPts.size() - 2);
            GrandMeshKit.sculptedDragonHead(buffers, pose, tip, tip.subtract(prev), up, 1.35, sCol, cCol);
        }
        return true;
    }

    /** Touma Imagine Breaker & Kamizato World Rejecter 3D Voronoi Concept Shatter + Abyss Hand Rift! */
    private static boolean drawConceptBreakerCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                 Vec3 from, Vec3 to, float t, float alpha) {
        boolean kamizato = cue.skill().startsWith("world_") || cue.skill().equals("shadow_step_approach");
        if (kamizato) {
            // World Rejecter: cosmic_abyss_portal black-gold hand shadow rift collapsing inward!
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, to.add(0, 0.25, 0), new Vec3(0, 1, 0),
                    0.4, 3.8 * (1.0 - t * 0.45), 0.35, 16, -t * 4f, 0x1a1423, 0xffb703, false, alpha);
            GrandMeshKit.voronoiConceptShatter(buffers, pose, to.add(0, 1.0, 0), 3.4, 14, 0xffb703, t, alpha, true);
            return true;
        }
        GrandMeshKit.voronoiConceptShatter(buffers, pose, cue.cue() == Payloads.Cue.CANCEL ? from : to,
                Math.max(2.6, cue.size()), 16, 0x90e0ef, t, alpha, true);
        return true;
    }

    private static boolean drawIndexSanctuaryBeam(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                  Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 end = from.distanceToSqr(to) < 1.0 ? from.add(0, 0, 28) : to;
        Vec3 axis = end.subtract(from).normalize();
        for (int r = 0; r < 3; r++) {
            Vec3 ringCenter = from.add(axis.scale(0.9 + r * 0.85));
            GrandMeshKit.machShockCone(buffers, pose, ringCenter, axis, 0.45,
                    0.65 + r * 0.42, 0.72 + r * 0.42, 18, 0xf2e4b8, 0x4d3f1b, 0xffffff, alpha * 0.92f);
        }
        GrandMeshKit.prismaticBeamTube(buffers, pose, from.add(axis.scale(1.0)), end,
                0.22 * (1 - 0.35 * t), 0.72 * (1 - 0.3 * t), 12,
                0xf5e6b8, 0x38598a, 0xfffff8, t * 5f, alpha);
        return true;
    }

    private static boolean drawBlackWings(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                          Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 base = from.add(0, 1.1, 0);
        for (int side : new int[]{-1, 1}) {
            for (int p = 0; p < 6; p++) {
                double spread = side * (0.45 + p * 0.28);
                double height = 3.2 + p * 1.45 * (1.0 - t * 0.25);
                var pts = List.of(base, base.add(spread * 2.8, height * 0.55, -0.8), base.add(spread * 5.6, height, 1.2 + t * 2.4));
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, pts, 0.48, 0.24,
                        0x181621, 0x0a0810, 0x8a38b8, alpha * 0.94f);
            }
        }
        if (cue.cue() == Payloads.Cue.BEAM && from.distanceToSqr(to) > 0.5) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.16, 0.48, 6, 0x241938, 0x0d0814, 0xb5179e, t * 6f, alpha);
        }
        return true;
    }

    private static boolean drawWhiteWingsAndPlasma(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                   Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.skill().equals("wind_plasma")) {
            // Accelerator 24m Overhead Compressed Golden Plasma Sun + 4 Vortex Wind Funnels!
            Vec3 sun = to.add(0, 12.0, 0);
            GrandMeshKit.sculptedSphere(buffers, pose, sun, Math.max(5.5, cue.size() * 0.48) * (0.5 + 0.5 * t),
                    10, 20, 0xffb703, 0xfffff0, false, true, alpha);
            GrandMeshKit.prismaticBeamTube(buffers, pose, sun, to, 0.35, 1.15, 10,
                    0xffe066, 0x219ebc, 0xffffff, t * 7f, alpha);
            return true;
        }
        Vec3 base = from.add(0, 1.25, 0);
        for (int side : new int[]{-1, 1}) {
            for (int w = 0; w < 3; w++) {
                double span = side * (4.5 + w * 2.8);
                double lift = 4.2 + w * 2.1;
                var pts = List.of(base, base.add(span * 0.48, lift * 0.72, -0.6), base.add(span, lift, 0.8));
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, pts, 0.62, 0.22,
                        0xf2f7ff, 0x6b92c4, 0xffffff, alpha * 0.95f);
            }
        }
        if (cue.cue() == Payloads.Cue.BEAM && from.distanceToSqr(to) > 1.0) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from.add(0, 3.5, 0), to,
                    0.18, 0.54, 10, 0xe8f4ff, 0x4b78b0, 0xffffff, t * 5f, alpha);
        }
        return true;
    }

    private static boolean drawKakineConstructWave(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                   Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.cue() == Payloads.Cue.BEAM && from.distanceToSqr(to) > 1.0) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.16, 0.48, 8,
                    0xf2eaff, 0x5c7399, 0xffffff, t * 6f, alpha);
            return true;
        }
        GrandMeshKit.wireCageDome(buffers, pose, to.add(0, 1.1, 0), Math.max(3.5, cue.size() * 0.65), 6, t * 2.5f,
                0xf2eaff, 0xffffff, alpha);
        return true;
    }

    private static boolean drawSogiitaAurora(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                             Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 dir = to.subtract(from).lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : to.subtract(from).normalize();
        int[] aurora = {0xff5978, 0xffb84d, 0x52eb94, 0x54b8ff, 0xb266ff};
        for (int i = 0; i < aurora.length; i++) {
            GrandMeshKit.machShockCone(buffers, pose, from.add(dir.scale(i * 1.8 + t * 4.0)), dir.scale(-1),
                    2.4, 0.35 + i * 0.12, 1.9 + i * 0.42 + t * 1.3, 16,
                    aurora[i], 0x262042, 0xffffff, alpha * (0.88f - i * 0.08f));
        }
        return true;
    }

    private static boolean drawSaintGrandSlash(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                               Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 end = from.distanceToSqr(to) < 1.5 ? from.add(0, 0, 20) : to;
        boolean curtana = cue.skill().startsWith("curtana") || cue.skill().startsWith("dimensional");
        int sheath = curtana ? 0x2b1242 : 0x284775;
        int core = curtana ? 0xf5d6ff : 0xfff8db;
        if (curtana) {
            GrandMeshKit.voronoiConceptShatter(buffers, pose, from.lerp(end, 0.5), 3.6, 10, 0x9d4edd, t, alpha * 0.78f);
        }
        GrandMeshKit.canyonSlashTrench(buffers, pose, from.add(0, -0.3, 0), end.add(0, -0.3, 0),
                1.05, 2.9 * (1 - 0.3 * t), 0x4d4f57, sheath, core, Math.min(1f, t * 2.2f), alpha);
        return true;
    }

    private static boolean drawConditionalTranscendent(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                       Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.cue() == Payloads.Cue.CANCEL) {
            GrandMeshKit.voronoiConceptShatter(buffers, pose, from.add(0, 1.0, 0), 2.8, 10, 0xb8b0c4, t, alpha);
            return true;
        }
        if (cue.skill().equals("witch_moonfall_judgment")) {
            GrandMeshKit.sculptedSphere(buffers, pose, to.add(0, 18.0, 0), 7.0, 8, 16,
                    0xd8e2dc, 0xffffff, false, true, alpha);
        }
        if (cue.cue() == Payloads.Cue.BEAM && from.distanceToSqr(to) > 0.5) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.16, 0.48, 8,
                    0xd8e2dc, 0x214478, 0xffffff, t * 6f, alpha);
            return true;
        }
        for (int k = 0; k < 3; k++) {
            double ang = k * (2.0 * Math.PI / 3.0) + t * 2.5;
            Vec3 offset = new Vec3(Math.cos(ang) * 1.65, 0, Math.sin(ang) * 1.65);
            GrandMeshKit.prismaticBeamTube(buffers, pose, to.add(offset).add(0, 20.0, 0), to.add(offset),
                    0.18 * (1 - 0.35 * t), 0.54 * (1 - 0.3 * t), 8,
                    0x88ccff, 0x214478, 0xffffff, t * 6f + k, alpha);
        }
        return true;
    }

    private static boolean drawHighTierDomainBurst(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                   Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 center = cue.cue() == Payloads.Cue.FIELD ? to : (from.distanceToSqr(to) > 1.0 ? to : from);
        double r = Math.max(4.5, Math.min(26.0, cue.size())) * (0.45 + 0.55 * Math.min(1.0, Math.sqrt(t * 2.2)));
        int solid = switch (cue.skill()) {
            case "blasting_rod_tenfold", "aleister_staff" -> 0xff477e;
            case "secret_chief_command" -> 0xd9486b;
            case "wind_hammer_tempest" -> 0x42b872;
            case "theosophy_earth_cradle", "astral_lotus_ward" -> 0x80ed99;
            case "bain_marie_transmute", "philosopher_elixir_surge" -> 0xffd166;
            case "succubus_tail_parry", "carnival_chain_tempest", "theban_eclipse_maelstrom" -> 0x9d4edd;
            default -> 0x6bb8ff;
        };
        if (cue.skill().equals("blasting_rod_tenfold")) {
            GrandMeshKit.voronoiConceptShatter(buffers, pose, to, 4.8, 16, 0xff477e, t, alpha, true);
        }
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, center.add(0, 0.6, 0), new Vec3(0, 1, 0),
                r * 0.42, r * 0.58, 0.35, 20, t * 2.5f, solid, 0xffffff, true, alpha * 0.88f);
        if (cue.cue() == Payloads.Cue.BEAM && from.distanceToSqr(to) > 0.5) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.18, 0.54, 8, solid, 0x241d38, 0xffffff, t * 5f, alpha);
        }
        return true;
    }

    private ApexGrandFx() {}
}
