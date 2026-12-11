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
 * Grand VFX 6.1 (rc9 Follow-up) High-Readability Cosmic & Apex 3D Renderer for T7/T6/T5/T4 characters:
 * - Nephthys (T7): Thick 3D banked Styx water channels (`volumetricRiverChannel`) converging into a clear
 *   confluence basin + parted two-half 3D Pharaonic Sarcophagus (`sculptedPharaonicCoffin`) & clear-eye bandage storm.
 * - Niang-Niang (T7): Recognizable 3D tripod Eight-Trigram Alchemy Cauldron Furnace (`sculptedBaguaFurnace`
 *   with 3 legs, 8 glowing tuyere vents, open viewing window, and floating lid) + flank-offset jade disc & whip.
 * - High Priest (T7): Sleek open-finger Buddha mudra palm pulled back/elevated so caster gestures & ground hits stay clear.
 * - Alice (T6): Deep 0.54m 3D architectural doorframe + threshold sill + ajar paneled door leaf (`sculptedArchitecturalDoor`).
 * - Coronzon (T6): Removes camera-blocking bright discs; uses 4 peripheral 3D Abyss Obelisk Pylons + taut/snapping
 *   segmented chains (`sculptedAbyssPylonAndChain`) so Coronzon & target remain 100% unobstructed.
 */
public final class ApexGrandFx {
    private static ClientLevel seenLevel;
    private static final int[] STYX_CURRENTS = {0x5ce2ee, 0x7d99f4, 0x8ce9b5};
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
            case "bandage_divide_storm", "linen_lash_cadence", "royal_coffin_seal", "inverted_styx_deluge" ->
                    drawNephthysCosmicCue(cue, buffers, pose, from, to, t, alpha);
            case "taishang_treasure_barrage", "immortal_talisman", "sleeve_talisman_dart",
                 "five_thunder_sky_pillar", "qiankun_furnace_dome" ->
                    drawNiangCosmicCue(cue, buffers, pose, from, to, t, alpha);
            case "comet_mudra_crash", "vajra_palm_shock", "sutra_pillar_cage", "tectonic_clap_convergence", "priest_earth_wave" ->
                    drawPriestCosmicCue(cue, buffers, pose, from, to, t, alpha);
            case "othinus_bone_bolt_volley", "twilight_rune_bolt", "broken_spear_shock", "fading_crossbow_echo" ->
                    drawOthinusVolleyCue(cue, buffers, pose, from, to, t, alpha);
            case "horus_aeon_refraction", "aiwass_manifest", "platinum_feather_pulse", "aeon_gravity_crush", "solar_halo_sever" ->
                    drawAiwassCue(cue, buffers, pose, from, to, t, alpha);
            case "holy_right", "holy_right_cleave_sky", "holy_right_intercept", "holy_right_close", "bethlehem_star" ->
                    drawFiammaThirdHand(cue, buffers, pose, from, to, t, alpha);
            case "norse_throne", "hlidskjalf_step", "throne_void_pulse", "unexplained_spear_arc", "asgard_twilight_field" ->
                    drawOllerusImplosion(cue, buffers, pose, from, to, t, alpha);
            case "rose_cross_flash", "seven_walled_tomb", "hyacinth_silver_ray", "planetary_orbit_crush", "rotary_diamond_prism" ->
                    drawCrcCue(cue, buffers, pose, from, to, t, alpha);
            case "magick_flaming_sword", "coronzon_manifest", "adikalika", "abyss_hair_lance",
                 "qliphoth_shell_rupture", "aethyr_portal_barrage" ->
                    drawCoronzonFlamingSword(cue, buffers, pose, from, to, t, alpha);
            case "alice_door_bridge", "wonderland_link", "wonderland_corridor", "card_soldier_march", "tea_party_gravity_flip" ->
                    drawAliceCue(cue, buffers, pose, from, to, t, alpha);
            case "dragon_strike", "dragon_eight_jaw_cage", "dragon_jaw_snap" ->
                    drawToumaEightDragons(cue, buffers, pose, from, to, t, alpha);
            case "arm_manifest", "ib_feint_dash", "ib_precog_weave", "imagine_breaker",
                 "world_rejecter", "world_reentry", "shadow_step_approach" ->
                    drawConceptBreakerCue(cue, buffers, pose, from, to, t, alpha);
            case "dragon_breath_beam", "st_george_sanctuary", "grimoire_feather_dart", "hymn_note_pulse" ->
                    drawIndexSanctuaryBeam(cue, buffers, pose, from, to, t, alpha);
            case "black_wings", "black_wing_slam", "black_feather_shear" ->
                    drawBlackWings(cue, buffers, pose, from, to, t, alpha);
            case "white_wings", "white_wing_halo_lance", "angelic_feather_barrage", "wind_plasma" ->
                    drawWhiteWingsAndPlasma(cue, buffers, pose, from, to, t, alpha);
            case "vector_guard", "choker_calculate" ->
                    drawVectorDeflectionField(cue, buffers, pose, from, to, t, alpha);
            case "dark_matter_rhino_wave", "primeval_feather_lance", "dark_matter_wings", "dark_feather_fan",
                 "dark_matter_screen", "dark_forge", "material_body", "material_counterform", "white_wing_flight" ->
                    drawKakineConstructWave(cue, buffers, pose, from, to, t, alpha);
            case "aurora_rising_leap", "amazing_punch", "guts_shock_jab" ->
                    drawSogiitaAurora(cue, buffers, pose, from, to, t, alpha);
            case "ascalon_cleave", "curtana_slice", "curtana_territory", "curtana_interpose",
                 "valkyrie_swan_charge", "zero_thorns_parry", "maid_sonic_suplex", "dainsleif_half_draw",
                 "dimensional_shard_slash", "pattern_zero_sever", "ascalon_shock_slash",
                 "saint_tidal_charge", "gabriel_water_lance" ->
                    drawSaintGrandSlash(cue, buffers, pose, from, to, t, alpha);
            case "ars_magna", "ars_magna_mute", "ars_magna_shape", "mjolnir_overload_cleave",
                 "thunder_blade", "divine_punishment", "flour_guillotine_wave", "charcoal_spear_forest",
                 "golden_thorn_lance", "rose_spell" ->
                    drawT4SignatureArts(cue, buffers, pose, from, to, t, alpha);
            case "triple_loading", "aradia_aid", "lunar_sickle_bolt", "witch_moonfall_judgment",
                 "steward_cane", "steward_spatial_tray", "hermes_cutlery_volley", "thrice_great_constellation" ->
                    drawConditionalTranscendent(cue, buffers, pose, from, to, t, alpha);
            case "elementary_unravel", "theosophy_earth_cradle", "elemental_triad_bolt", "astral_lotus_ward", "hermetic_pillar_bind" ->
                    drawAnnaKingsfordCue(cue, buffers, pose, from, to, t, alpha);
            case "secret_chief_command", "artificial_halo_suppression", "aim_prism_volley", "fuse_wings",
                 "sample_shoggoth_wave", "cyborg_vector_shift", "wind_hammer_tempest", "flour_bastion_shift",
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

    /** High Priest: Elevated 64m-high tilted Dharma wheel & low-profile ground lotus perimeter (never obscures caster). */
    private static void renderPriestDharmaState(Payloads.ApexState st, MultiBufferSource buffers, PoseStack.Pose pose,
                                                Vec3 cam, float age) {
        Vec3 ground = st.secondary().subtract(cam);
        Vec3 skyWheel = ground.add(0, 64.0, 0);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, skyWheel, new Vec3(0.20, 1.0, -0.14),
                56.0, 68.0, 2.4, 36, age * 0.011f, 0xe0a938, 0xfff8d6, true, 0.92f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, skyWheel.add(0, -3.2, 0), new Vec3(-0.16, 1.0, 0.18),
                32.0, 38.0, 1.8, 28, -age * 0.017f, 0xc97b28, 0xffefad, true, 0.92f);
        GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, ground, st.radius(), false, null,
                age * 0.5f, 0xd99b26, 0x4a2e10, 0xfff3b8, 0.68f);
        float spin = (age * 0.02f) % 1.0f;
        BioFlipbookParticles.ring(buffers, pose, skyWheel.add(0, -1.6, 0), new Vec3(0.20, 1.0, -0.14),
                44.0, BioFlipbookParticles.Atlas.SACRED_SIGIL, spin, -age * 0.014f, 0xffe082, 0.72f, true);
        BioFlipbookParticles.ring(buffers, pose, ground.add(0, 0.18, 0), new Vec3(0, 1, 0),
                Math.max(4.5, st.radius() * 0.88), BioFlipbookParticles.Atlas.SACRED_SIGIL, spin, age * 0.024f,
                0xffcf70, 0.68f, true);
    }

    /**
     * Nephthys (T7): Thick 3D Banked Volumetric Reverse-Flowing Styx River Channels converging into a
     * sculpted Styx Confluence Basin (replaces thin spiral ribbons, keeping Nephthys & target 100% readable).
     */
    private static void renderNephthysState(Payloads.ApexState st, MultiBufferSource buffers, PoseStack.Pose pose,
                                            Vec3 cam, float age, float t, boolean fullStyxCanopy) {
        Vec3 finger = st.primary().subtract(cam);
        Vec3 target = st.secondary().subtract(cam);

        if (fullStyxCanopy) {
            Vec3 skySea = target.add(0, 52.0, 0);
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, skySea, new Vec3(0.06, 1.0, 0.08),
                    24.0, 33.0, 0.40, 24, -age * 0.016f, 0x143348, 0x5a8ea1, false, 0.24f);
            BioFlipbookParticles.ring(buffers, pose, skySea.add(0, -1.2, 0), new Vec3(0.06, 1.0, 0.08),
                    28.0, BioFlipbookParticles.Atlas.SACRED_SIGIL, (age * 0.025f) % 1.0f, age * 0.018f,
                    0x7de2f0, 0.64f, true);
            for (int d = 0; d < 6; d++) {
                double ang = d * (Math.PI / 3.0) + age * 0.028;
                double r = 5.5 + (d % 3) * 6.5;
                double rise = (age * 0.35 + d * 6.0) % 44.0;
                Vec3 drop = target.add(Math.cos(ang) * r, 1.4 + rise, Math.sin(ang) * r);
                GrandMeshKit.sculptedSphere(buffers, pose, drop, 0.22, 4, 6, 0x5cafc3, 0xabdddf, false, false, 0.64f);
                if ((d & 1) == 0) {
                    BioFlipbookParticles.billboard(buffers, pose, drop, cam, 0.72, (float) (age * 0.06 + d),
                            BioFlipbookParticles.Atlas.STARDUST_GLOW, ((age * 0.04f) + d * 0.2f) % 1.0f, 0xb8f3ff, 0.68f, true);
                }
            }
            float mistF = (age * 0.035f) % 1.0f;
            BioFlipbookParticles.ring(buffers, pose, target.add(0, 0.32, 0), new Vec3(0, 1, 0),
                    4.2 + mistF * 3.0, BioFlipbookParticles.Atlas.MIST_SPLASH, mistF, age * 0.02f,
                    0x7fd8e8, 0.48f, false);
        } else if (age < 22f) {
            float dropFall = Mth.clamp(age / 14f, 0f, 1f);
            GrandMeshKit.sculptedSphere(buffers, pose, finger.add(0, -dropFall * 0.65, 0),
                    0.14, 4, 8, 0x5cd6ff, 0xfff2b2, false, false, 0.95f);
        }

        double basinOuter = fullStyxCanopy ? 3.1 : 2.65;
        float flow = ApexArtsManager.nephthysTributaryProgress(age);
        int liveBranches = Integer.bitCount(st.stateMask() & 0b111);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, target.add(0, .10, 0), new Vec3(0, 1, 0),
                basinOuter * .77, basinOuter, .10, 28, -age * .045f,
                0x184e6e, 0x81d4de, false, (.35f + .14f * flow) * (1f - t * .15f));
        if (fullStyxCanopy) {
            GrandMeshKit.styxBoundaryAndConfluence(buffers, pose, target, st.radius(), age, flow, liveBranches);
        }

        for (int i = 0; i < 3; i++) {
            boolean intact = (st.stateMask() & (1 << i)) != 0;
            int currentRgb = fullStyxCanopy ? STYX_CURRENTS[i] : 0x35b0d6;
            if (fullStyxCanopy && intact) {
                // Small arrows identify each incoming lane during the build-up, before the water arrives there.
                float guide = 1f - Mth.clamp((flow - .73f) / .20f, 0f, 1f);
                for (int j = 0; j < 2 && guide > .01f; j++) {
                    double q = .76 + j * .11;
                    Vec3 tail = ApexArtsManager.nephthysTributaryPoint(st.secondary(), st.auxData(), i, q - .055).subtract(cam);
                    Vec3 nose = ApexArtsManager.nephthysTributaryPoint(st.secondary(), st.auxData(), i, q).subtract(cam);
                    GrandMeshKit.styxCurrentCrest(buffers, pose, tail, nose, .47, currentRgb, guide * .59f);
                }
            }

            double limit = intact ? flow : Math.min(flow, .16);
            if (limit <= .01) continue;
            var path = new ArrayList<Vec3>(8);
            for (int k = 0; k < 8; k++) {
                Vec3 point = ApexArtsManager.nephthysTributaryPoint(st.secondary(), st.auxData(), i, (k / 7.0) * limit);
                path.add(point.subtract(cam).add(0, -.30, 0));
            }
            if (fullStyxCanopy) {
                ApexDomainMeshes.styxWater(buffers, pose, path, age + i * 7f, intact, currentRgb);
            } else {
                GrandMeshKit.volumetricRiverChannel(buffers, pose, path, intact ? .68 : .28,
                        intact ? .50 : .12, age + i * 7f, intact, intact ? .92f : .42f, currentRgb);
            }
            if (fullStyxCanopy && intact) {
                // Trains of bright foam actually travel from headwaters toward the shared basin.
                for (int j = 0; j < 4; j++) {
                    double travel = age * .022 + j * .25 + i * .077;
                    double q = travel - Math.floor(travel);
                    if (q < .075 || q > limit) continue;
                    Vec3 tail = ApexArtsManager.nephthysTributaryPoint(st.secondary(), st.auxData(), i, q - .065)
                            .subtract(cam).add(0, .42, 0);
                    Vec3 nose = ApexArtsManager.nephthysTributaryPoint(st.secondary(), st.auxData(), i, q)
                            .subtract(cam).add(0, .42, 0);
                    GrandMeshKit.styxCurrentCrest(buffers, pose, tail, nose, .68 - q * .24, currentRgb, .88f);
                }
            }
        }
    }

    /** Niang-Niang (T7): Flank-offset Openwork Jade Disc + Segmented Whip keeping caster & target crisp. */
    private static void renderNiangState(Payloads.ApexState st, MultiBufferSource buffers, PoseStack.Pose pose,
                                         Vec3 cam, float age, float t) {
        Vec3 caster = st.primary().subtract(cam);
        Vec3 enemy = st.secondary().subtract(cam);
        Vec3 fwd = enemy.subtract(caster).multiply(1, 0, 1);
        if (fwd.lengthSqr() < 1e-4) fwd = new Vec3(0, 0, 1);
        else fwd = fwd.normalize();
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x).normalize();

        // High-altitude 28-Constellation Star Compass Dome
        Vec3 skyCompass = caster.add(0, 60.0, 0);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, skyCompass, new Vec3(0, 1, 0),
                58.0, 74.0, 2.2, 28, age * 0.009f, 0x3a1c5e, 0xffd166, false, 0.80f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, skyCompass.add(0, -1.8, 0), new Vec3(0, 1, 0),
                34.0, 39.5, 1.4, 28, -age * 0.015f, 0xd4a238, 0xfff6cc, true, 0.92f);
        BioFlipbookParticles.ring(buffers, pose, skyCompass.add(0, -0.8, 0), new Vec3(0, 1, 0),
                48.0, BioFlipbookParticles.Atlas.SACRED_SIGIL, (age * 0.02f) % 1.0f, age * 0.012f,
                0xffe082, 0.66f, true);

        float enter = Mth.clamp(age / 14f, 0f, 1f);
        boolean shieldHit = (st.auxData() & 0xF) > 0;

        // 1. Openwork Dragon Jade Disc offset to Niang-Niang's right flank so her silhouette stays clear!
        Vec3 jadePos = caster.add(fwd.scale(Mth.lerp(enter, 0.8, 2.2))).add(side.scale(1.15))
                .add(0, 1.42 + 0.12 * Math.sin(age * 0.18), 0);
        GrandMeshKit.openworkJadeDisc(buffers, pose, jadePos, fwd, 1.05, age * 0.06f,
                shieldHit ? 0xa8ffdb : 0x38b87c, 0xffd166);
        if (shieldHit) {
            GrandMeshKit.machShockCone(buffers, pose, jadePos, fwd, 1.9, 0.75, 1.85, 16,
                    0xffe680, 0x246b47, 0xffffff, 0.82f);
        }

        // 2. Low-waist Golden Dragon-Binding Rope Helix (below target chest/head)
        double ropeR = Mth.lerp(enter, 4.2, 1.15) + 0.10 * Math.sin(age * 0.3);
        var ropePts = new ArrayList<Vec3>(14);
        for (int i = 0; i <= 13; i++) {
            double ang = (i / 13.0) * Math.PI * 3.0 + age * 0.22;
            ropePts.add(enemy.add(Math.cos(ang) * ropeR, 0.24 + (i % 3) * 0.10, Math.sin(ang) * ropeR));
        }
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, ropePts, 0.12, 0.08,
                0xe6b43c, 0x6e4811, 0xfff5ba, 0.90f);

        // 3. Tapered 7-Node Segmented God-Striking Whip descending diagonally from high side portal
        Vec3 highPortal = enemy.add(side.scale(2.8)).add(0, Mth.lerp(enter, 12.5, 8.2), 0);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, highPortal, new Vec3(0, 1, 0),
                0.95, 1.95, 0.28, 16, age * 0.08f, 0x9d4edd, 0xffe066, true, 0.90f);
        var whipNodes = new ArrayList<Vec3>(7);
        for (int seg = 0; seg < 7; seg++) {
            double q = seg / 6.0;
            whipNodes.add(highPortal.lerp(enemy.add(side.scale(0.35)).add(0, 1.65, 0), q * 0.86)
                    .add(Math.sin(age * 0.30 + seg) * 0.28 * q, 0, Math.cos(age * 0.26 + seg) * 0.28 * q));
        }
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, whipNodes, 0.18, 0.14,
                0xc77dff, 0x3c096c, 0xfff3b0, 0.92f);
    }

    /** Niang-Niang (T7): 3D Tripod Eight-Trigram Alchemy Cauldron Furnace (`sculptedBaguaFurnace`). */
    private static void renderNiangQiankunFurnace(Payloads.ApexState st, MultiBufferSource buffers, PoseStack.Pose pose,
                                                  Vec3 cam, float age) {
        Vec3 center = st.secondary().subtract(cam);
        double rad = st.radius();
        GrandMeshKit.sculptedBaguaFurnace(buffers, pose, center, rad, age, 0.92f);
        ApexDomainMeshes.furnaceHeat(buffers, pose, center, rad, age);
        // V6: Counter-rotating overhead Bagua sigil + subtle heat-shimmer refraction & rising golden-jade embers
        float pulse = (age * 0.03f) % 1.0f;
        BioFlipbookParticles.ring(buffers, pose, center.add(0, 0.16, 0), new Vec3(0, 1, 0),
                Math.max(4.5, rad * 0.95), BioFlipbookParticles.Atlas.SACRED_SIGIL, pulse, age * 0.018f,
                0x7fe8b8, 0.42f, true);
        BioFlipbookParticles.ring(buffers, pose, center.add(0, Math.min(18.0, rad * 0.85), 0), new Vec3(0, 1, 0),
                Math.max(5.5, rad * 0.72), BioFlipbookParticles.Atlas.SACRED_SIGIL, (pulse + 0.5f) % 1.0f, -age * 0.022f,
                0xffcf70, 0.44f, true);
        double wallR = Math.max(3.6, rad * 0.52);
        for (int k = 0; k < 4; k++) {
            double ang = k * (Math.PI * 0.5) + age * 0.012;
            Vec3 mid = center.add(Math.cos(ang) * wallR, 2.2, Math.sin(ang) * wallR);
            Vec3 tang = new Vec3(-Math.sin(ang) * 1.4, 0, Math.cos(ang) * 1.4);
            BioCosmicShaders.quadRefraction(buffers, pose,
                    mid.subtract(tang).add(0, -1.5, 0), mid.add(tang).add(0, -1.5, 0),
                    mid.add(tang).add(0, 2.2, 0), mid.subtract(tang).add(0, 2.2, 0),
                    0f, 0f, 1f, 1f, 0xffaa44, 0.28f);
            float ef = ((age * 0.055f) + k * 0.25f) % 1.0f;
            BioFlipbookParticles.billboard(buffers, pose, mid.add(0, ef * 3.8, 0), cam,
                    1.15, 0f, BioFlipbookParticles.Atlas.PLASMA_FLAME, ef,
                    k % 2 == 0 ? 0xffa838 : 0x62f5b4, 0.48f, true);
        }
    }

    /** CRC 7-Walled Planetary Tomb with wide viewing gaps & reduced glare so CRC remains clearly visible. */
    private static void renderCrcWallsState(Payloads.ApexState st, MultiBufferSource buffers, PoseStack.Pose pose,
                                            Vec3 cam, float age) {
        Vec3 center = st.primary().subtract(cam).add(0, 1.15, 0);
        int mask = st.stateMask();
        var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
        float fade = GrandMeshKit.nearCameraFade(center);

        for (int layer = 0; layer < 7; layer++) {
            if ((mask & (1 << layer)) == 0) continue;
            double r = 1.85 + layer * 0.58;
            double tilt = 0.26 + layer * 0.31;
            double spin = age * (0.042 + layer * 0.011) * (layer % 2 == 0 ? 1 : -1);
            Vec3 normal = new Vec3(Math.sin(tilt) * Math.cos(spin), Math.cos(tilt), Math.sin(tilt) * Math.sin(spin)).normalize();
            Vec3 e1 = GrandMeshKit.orthoA(normal);
            Vec3 e2 = normal.cross(e1).normalize();

            int panels = 8 + layer * 2;
            int sRgb = PLANET_SOLID[layer];
            int cRgb = PLANET_CORE[layer];
            for (int i = 0; i < panels; i++) {
                if (i % 2 == 1) continue; // 50% open orbital spacing preserves clean view of CRC inside!
                double a0 = (i * 2.0 * Math.PI) / panels + spin;
                double a1 = ((i + 0.65) * 2.0 * Math.PI) / panels + spin;
                Vec3 p0 = center.add(e1.scale(Math.cos(a0) * r)).add(e2.scale(Math.sin(a0) * r));
                Vec3 p1 = center.add(e1.scale(Math.cos(a1) * r)).add(e2.scale(Math.sin(a1) * r));
                Vec3 upOff = normal.scale(0.28 + layer * 0.03);

                int faceCol = BioGrandMaterial.shadeAnalytical(e1.x, e1.y, e1.z, p0, sRgb, cRgb, 2.4, 1.0f);
                GrandMeshKit.quad(solid, pose, p0.subtract(upOff), p1.subtract(upOff), p1.add(upOff), p0.add(upOff), faceCol);
                BioCosmicShaders.quadRefraction(buffers, pose,
                        p0.subtract(upOff.scale(1.15)), p1.subtract(upOff.scale(1.15)),
                        p1.add(upOff.scale(1.15)), p0.add(upOff.scale(1.15)),
                        0f, 0f, 1f, 1f, cRgb, 0.44f * fade);
            }
        }
        // V6: Large ground alchemical Rose-Cross array underneath the Seven-Walled Tomb
        BioFlipbookParticles.ring(buffers, pose, st.primary().subtract(cam).add(0, 0.16, 0), new Vec3(0, 1, 0),
                6.2, BioFlipbookParticles.Atlas.SACRED_SIGIL, (age * 0.025f) % 1.0f, age * 0.02f,
                0xffc8dd, 0.70f * fade, true);
    }

    /**
     * Coronzon (T6): 4 Peripheral 3D Abyss Anchor Obelisks + Taut / Snapping Segmented Chains
     * anchored to a high-altitude Qliphoth seal ring (zero camera-blocking center discs!).
     */
    private static void renderCoronzonRitualState(Payloads.ApexState st, MultiBufferSource buffers, PoseStack.Pose pose,
                                                  Vec3 cam, float age) {
        Vec3 center = st.secondary().subtract(cam);
        Vec3 crown = center.add(0, 21.0, 0);
        int mask = st.stateMask();
        if (mask == 0) return;

        // V6: Overhead inverted demonic abyss portal + sacred sigil halo at crown
        float crownPulse = (age * 0.03f) % 1.0f;
        Vec3 skyCrown = crown.add(0, 2.5, 0);
        double portalR = 11.5;
        BioCosmicShaders.quadCosmicPortal(buffers, pose,
                skyCrown.add(-portalR, 0, -portalR), skyCrown.add(portalR, 0, -portalR),
                skyCrown.add(portalR, 0, portalR), skyCrown.add(-portalR, 0, portalR),
                0f, 0f, 1f, 1f, 0x39103b, 0xff4d6d, 0.84f);
        BioFlipbookParticles.ring(buffers, pose, crown.add(0, 1.2, 0), new Vec3(0, 1, 0),
                12.8, BioFlipbookParticles.Atlas.SACRED_SIGIL, crownPulse, -age * 0.025f,
                0xe35773, 0.78f, true);

        for (int i = 0; i < 4; i++) {
            double ang = i * (Math.PI * 0.5) + 0.38;
            Vec3 nodePos = ApexArtsManager.coronzonAnchor(st.secondary(), st.auxData(), i).subtract(cam);
            Vec3 crownHook = crown.add(Math.cos(ang) * 8.2, -0.6, Math.sin(ang) * 8.2);
            boolean alive = (mask & (1 << i)) != 0;
            if (alive) {
                GrandMeshKit.sculptedAbyssPylonAndChain(buffers, pose, nodePos, crownHook, age, 0.84f);
                // Sky-piercing abyss energy pillar + plasma flame embers around live anchors
                GrandMeshKit.prismaticBeamTube(buffers, pose, nodePos.add(0, 0.4, 0), nodePos.add(0, 26.0, 0),
                        0.16, 0.48, 6, 0xb5179e, 0x240046, 0xffc6e8, age * 0.14f, 0.68f);
                float flameF = ((age * 0.06f) + i * 0.25f) % 1.0f;
                BioFlipbookParticles.billboard(buffers, pose, nodePos.add(0, 1.8 + flameF * 1.4, 0), cam,
                        1.35, 0f, BioFlipbookParticles.Atlas.PLASMA_FLAME, flameF, 0xd63384, 0.72f, true);
            }
            ApexDomainMeshes.anchorLock(buffers, pose, crownHook, nodePos, alive, age + i * 9f);
            ApexDomainMeshes.anchorSocket(buffers, pose, nodePos, center.subtract(nodePos), alive, age + i * 9f);
        }
    }

    /** Alice Anotherbible (T6): Deep 3D Architectural Doorframes + Thresholds + Ajar Door Leaves! */
    private static void renderAliceDoorsState(Payloads.ApexState st, MultiBufferSource buffers, PoseStack.Pose pose,
                                              Vec3 cam, float age) {
        Vec3 a = st.primary().subtract(cam);
        Vec3 b = st.secondary().subtract(cam);
        float open = Mth.clamp(age / ApexArtsManager.ALICE_DOOR_OPEN_TICKS, 0f, 1f);
        open = open * open * (3f - 2f * open);
        boolean aClear = (st.stateMask() & 1) != 0;
        boolean bClear = (st.stateMask() & 2) != 0;
        boolean transferWindow = age >= ApexArtsManager.ALICE_DOOR_OPEN_TICKS;
        GrandMeshKit.sculptedArchitecturalDoor(buffers, pose, a, b.subtract(a), aClear ? open : 0f,
                aClear && transferWindow, 0xe8ba54, 0xff4d6d, .95f);
        GrandMeshKit.sculptedArchitecturalDoor(buffers, pose, b, a.subtract(b), bClear ? open : 0f,
                bClear && transferWindow, 0x61b8ff, 0x7209b7, .95f);

        ApexDomainMeshes.doorFootprints(buffers, pose, a, b.subtract(a), aClear && transferWindow, !aClear, age, 0xffc878);
        ApexDomainMeshes.doorFootprints(buffers, pose, b, a.subtract(b), bClear && transferWindow, !bClear, age, 0x84cbff);

        double span = a.distanceTo(b);
        // V6: Deep cosmic wonderland portals inside open doorframes + mirror refraction corridor + floating shards
        if (aClear && transferWindow) {
            Vec3 dirAB = b.subtract(a).multiply(1, 0, 1);
            Vec3 sideA = dirAB.lengthSqr() > 1e-4 ? GrandMeshKit.orthoA(dirAB.normalize()).scale(0.65) : new Vec3(0.65, 0, 0);
            BioCosmicShaders.quadCosmicPortal(buffers, pose,
                    a.subtract(sideA).add(0, 0.25, 0), a.add(sideA).add(0, 0.25, 0),
                    a.add(sideA).add(0, 2.35, 0), a.subtract(sideA).add(0, 2.35, 0),
                    0f, 0f, 1f, 1f, 0xff4d6d, 0xffe699, 0.78f * open);
        }
        if (bClear && transferWindow) {
            Vec3 dirBA = a.subtract(b).multiply(1, 0, 1);
            Vec3 sideB = dirBA.lengthSqr() > 1e-4 ? GrandMeshKit.orthoA(dirBA.normalize()).scale(0.65) : new Vec3(0.65, 0, 0);
            BioCosmicShaders.quadCosmicPortal(buffers, pose,
                    b.subtract(sideB).add(0, 0.25, 0), b.add(sideB).add(0, 0.25, 0),
                    b.add(sideB).add(0, 2.35, 0), b.subtract(sideB).add(0, 2.35, 0),
                    0f, 0f, 1f, 1f, 0x61b8ff, 0x7209b7, 0.78f * open);
        }
        if (span > 1.5 && transferWindow && (aClear || bClear)) {
            var bridgePts = new ArrayList<Vec3>(13);
            for (int i = 0; i <= 12; i++) {
                double q = i / 12.0;
                double arch = Math.sin(q * Math.PI) * Math.min(8.5, 2.5 + span * 0.20);
                bridgePts.add(a.lerp(b, q).add(0, 2.85 + arch, 0));
            }
            // A narrow architectural seam identifies the link without suggesting a walkable bridge.
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, bridgePts, .16, .055,
                    0xf2d179, 0x3f2c66, 0xfff7d6, .36f * open);
            Vec3 mid = a.lerp(b, 0.5).add(0, 2.85 + Math.min(8.5, 2.5 + span * 0.20), 0);
            Vec3 linkDir = b.subtract(a).normalize();
            Vec3 linkSide = GrandMeshKit.orthoA(linkDir).scale(0.85);
            BioCosmicShaders.quadRefraction(buffers, pose,
                    a.add(0, 2.2, 0).subtract(linkSide), a.add(0, 2.2, 0).add(linkSide),
                    b.add(0, 2.2, 0).add(linkSide), b.add(0, 2.2, 0).subtract(linkSide),
                    0f, 0f, 1f, 1f, 0xef789c, 0.45f * open);
            float shardF = (age * 0.04f) % 1.0f;
            BioFlipbookParticles.billboard(buffers, pose, mid, cam, 2.2, age * 0.04f,
                    BioFlipbookParticles.Atlas.CRYSTAL_SHATTER, shardF, 0xffc6ca, 0.68f * open, true);
            BioFlipbookParticles.billboard(buffers, pose, mid.add(0, 0.4, 0), cam, 1.8, -age * 0.03f,
                    BioFlipbookParticles.Atlas.STARDUST_GLOW, shardF, 0xffe699, 0.65f * open, true);
        }
    }

    private static void renderAiwassRefractState(Payloads.ApexState st, MultiBufferSource buffers, PoseStack.Pose pose,
                                                 Vec3 cam, float age) {
        Vec3 center = st.primary().subtract(cam).add(0, 2.8, 0);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, center, new Vec3(0.15, 1.0, -0.1),
                3.98, 4.4, 0.24, 24, age * 0.04f, 0x93918d, 0xd6d4c8, true, 0.92f);
        GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, st.primary().subtract(cam), Math.min(22.0, st.radius() * 0.48),
                false, null, age * 0.6f, 0xe6dec8, 0x4f4a3d, 0xfffff0, 0.66f);
        // V6: Multi-layered platinum-gold angelic wings + Aeon spatial refraction shell + solar eclipse sigil
        float wingF = (age * 0.035f) % 1.0f;
        for (int s : new int[]{-1, 1}) {
            Vec3 root = center.add(s * 0.55, 0.1, 0);
            Vec3 tip = center.add(s * 5.2, 2.6 + Math.sin(age * 0.09) * 0.45, -1.2);
            Vec3 lowTip = center.add(s * 3.8, -0.8, -0.9);
            BioCosmicShaders.quadVolumetricPlasma(buffers, pose, root, tip, tip.add(0, -1.5, 0), root.add(0, -0.8, 0),
                    0f, 0f, 1f, 1f, 0xfff5d6, 0xcab892, 0.80f);
            BioCosmicShaders.quadVolumetricPlasma(buffers, pose, root, lowTip, lowTip.add(0, -1.0, 0), root.add(0, -0.6, 0),
                    0f, 0f, 1f, 1f, 0xf2ebd9, 0x9e9278, 0.68f);
        }
        BioFlipbookParticles.ring(buffers, pose, center.add(0, 3.8, 0), new Vec3(0.15, 1.0, -0.1),
                5.6, BioFlipbookParticles.Atlas.SACRED_SIGIL, wingF, age * 0.025f, 0xffefba, 0.78f, true);
        Vec3 shellSide = new Vec3(2.4, 0, 0);
        BioCosmicShaders.quadRefraction(buffers, pose,
                center.subtract(shellSide).add(0, -1.8, 0), center.add(shellSide).add(0, -1.8, 0),
                center.add(shellSide).add(0, 2.2, 0), center.subtract(shellSide).add(0, 2.2, 0),
                0f, 0f, 1f, 1f, 0xfff8dc, 0.46f);
    }

    // ===================== INSTANTANEOUS COSMIC & GRAND CUES =====================

    private static boolean drawPriestCosmicCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                               Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.skill().equals("vajra_palm_shock") && cue.cue() == Payloads.Cue.PARRY) {
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, from.add(0, 2.4, 0), new Vec3(0, 1, 0),
                    1.6, 2.6 + t * 0.5, 0.42, 18, t * 2.5f, 0xe0a938, 0xfff8dc, true, alpha * 0.88f);
            GrandMeshKit.machShockCone(buffers, pose, from, new Vec3(0, 1, 0), 3.6, 1.2, 2.8 + t * 1.8,
                    18, 0xffd166, 0x5c3811, 0xffffff, alpha * 0.78f);
            return true;
        }
        if (cue.skill().equals("comet_mudra_crash")) {
            if (cue.cue() == Payloads.Cue.BEAM) {
                Vec3 axis = ContactFx.direction(from, to);
                Vec3 palm = to.subtract(axis.scale(4.35 + 17.0 * t * t));
                double scale = 5.1 * (1.0 - 0.59 * t * t);
                GrandMeshKit.sculptedBuddhaPalm(buffers, pose, palm, axis, scale, 0xad7b27, 0xffd58a);
                BioFlipbookParticles.billboard(buffers, pose, palm.subtract(axis.scale(2.2)), palm,
                        4.2, t * 2.0f, BioFlipbookParticles.Atlas.PLASMA_FLAME, t, 0xffb347, alpha * 0.76f, true);
            } else if (cue.cue() == Payloads.Cue.IMPACT) {
                GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, to, Math.max(1.0, cue.size() * t),
                        false, null, t * 24f, 0xd8a24d, 0x5c2b12, 0xffe8ba, alpha * 0.62f);
                ContactFx.spray(buffers.getBuffer(BioGrandMaterial.DARK_SHEATH), pose, to,
                        new Vec3(0, 1, 0), 11, 2.4, cue.started(), t, alpha * .81f, 0x654628, 0xffcf7d);
                BioFlipbookParticles.ring(buffers, pose, to.add(0, 0.20, 0), new Vec3(0, 1, 0),
                        2.8 + t * 8.2, BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f, 0xffc66b, alpha * 0.88f, true);
                BioFlipbookParticles.billboard(buffers, pose, to.add(0, 1.4 + t * 2.2, 0), to,
                        3.6 + t * 2.4, t * 1.4f, BioFlipbookParticles.Atlas.MIST_SPLASH, t, 0xc7a77b, alpha * 0.72f, false);
                BioFlipbookParticles.billboard(buffers, pose, to.add(0, 1.2, 0), to,
                        2.8, t * 2.6f, BioFlipbookParticles.Atlas.STARDUST_GLOW, t, 0xfff0b3, alpha * 0.84f, true);
            }
            return true;
        }
        if (cue.skill().equals("tectonic_clap_convergence")) {
            if (cue.cue() != Payloads.Cue.IMPACT) return true;
            for (int s : new int[]{-1, 1}) {
                // Stop outside ±3.0m so target in the middle remains 100% visible!
                double distOut = Mth.lerp(Mth.clamp(t * 1.8f, 0f, 1f), 9.5, 3.0);
                Vec3 handPos = to.add(s * distOut, 3.6, 0);
                GrandMeshKit.sculptedBuddhaPalm(buffers, pose, handPos, new Vec3(-s, -0.12, 0), 3.6, 0xd99b26, 0xfff3b8);
            }
            GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, to, Math.max(6.5, cue.size() * t * 1.2),
                    false, null, t * 25f, 0xe8a838, 0x593411, 0xfff8dc, alpha * 0.84f);
            return true;
        }
        if (cue.cue() != Payloads.Cue.BEAM && cue.cue() != Payloads.Cue.FIELD) return true;
        // vajra_palm_shock / sutra_pillar_cage / priest_earth_wave: frame palm behind/above caster shoulder
        Vec3 dir = to.subtract(from).lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : to.subtract(from).normalize();
        Vec3 framedPalm = from.subtract(dir.scale(1.35)).add(0, 2.35, 0);
        GrandMeshKit.sculptedBuddhaPalm(buffers, pose, framedPalm, dir, 2.2, 0xe0a938, 0xfff8dc);
        GrandMeshKit.canyonSlashTrench(buffers, pose, from, to.distanceToSqr(from) < 1.0 ? from.add(dir.scale(16.0)) : to,
                1.05, 1.95 * (1 - 0.25 * t), 0x6e583f, 0x5c3811, 0xffe699, Math.min(1f, t * 2f), alpha * 0.86f);
        return true;
    }

    private static boolean drawNephthysCosmicCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                 Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.skill().equals("royal_coffin_seal")) {
            Vec3 facing = from.distanceToSqr(to) > 0.09 ? from.subtract(to) : new Vec3(0, 0, 1);
            GrandMeshKit.sculptedPharaonicCoffin(buffers, pose, to, facing, Mth.clamp(t * 2.4f, 0f, 1f), alpha);
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, to.add(0, 0.12, 0), new Vec3(0, 1, 0),
                    0.95, 2.15, 0.20, 16, t * 3f, 0xd4a238, 0x89c2d9, true, alpha * 0.86f);
            BioFlipbookParticles.ring(buffers, pose, to.add(0, 0.18, 0), new Vec3(0, 1, 0),
                    1.6 + t * 3.4, BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f, 0x8adce8, alpha * 0.84f, true);
            return true;
        }
        if (cue.skill().equals("inverted_styx_deluge")) {
            // Add water-lens refraction & deluge surge mist around the confluence basin
            Vec3 span = new Vec3(2.8, 0, 0);
            BioCosmicShaders.quadRefraction(buffers, pose,
                    to.subtract(span).add(0, 0.4, 0), to.add(span).add(0, 0.4, 0),
                    to.add(span).add(0, 3.2, 0), to.subtract(span).add(0, 3.2, 0),
                    0f, 0f, 1f, 1f, 0x7fd8e8, alpha * 0.52f);
            BioFlipbookParticles.ring(buffers, pose, to.add(0, 0.22, 0), new Vec3(0, 1, 0),
                    2.6 + t * 6.4, BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f, 0x5ce2ee, alpha * 0.78f, true);
            BioFlipbookParticles.billboard(buffers, pose, to.add(0, 1.4, 0), to,
                    3.2 + t * 1.8, t * 1.2f, BioFlipbookParticles.Atlas.MIST_SPLASH, t, 0x9cecf5, alpha * 0.62f, false);
            return true;
        }
        if (cue.skill().equals("linen_lash_cadence")) {
            Vec3 fwd = to.subtract(from).lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : to.subtract(from).normalize();
            Vec3 side = GrandMeshKit.orthoA(fwd);
            for (int k : new int[]{-1, 1}) {
                var pts = List.of(from, from.lerp(to, 0.5).add(side.scale(k * 1.45)).add(0, 0.65, 0), to.add(0, 0.75, 0));
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, pts, 0.30 * (1 - 0.3f * t), 0.07,
                        0xf2efe4, 0x3d5a6c, 0xffffff, alpha * 0.90f);
            }
            return true;
        }
        // bandage_divide_storm: Wide royal linen ribbons orbiting outside a 2.2m clear central eye!
        Vec3 center = cue.cue() == Payloads.Cue.FIELD ? to : from.lerp(to, 0.5);
        double maxR = Math.max(5.5, Math.min(18.0, cue.size() * 0.68)) * (0.48 + 0.52 * Math.min(1.0, t * 2.2));
        for (int strand = 0; strand < 6; strand++) {
            var pts = new ArrayList<Vec3>(12);
            double baseAng = strand * (Math.PI / 3.0) + t * 5.2;
            for (int i = 0; i < 12; i++) {
                double q = i / 11.0;
                double r = Math.max(2.2, maxR * (1.0 - 0.42 * q));
                double ang = baseAng + q * 5.4;
                pts.add(center.add(Math.cos(ang) * r, 0.25 + q * 15.5, Math.sin(ang) * r));
            }
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, pts, 0.44 * (1.0 - t * 0.3), 0.08,
                    0xf0ece1, 0x2c4d63, 0xfffdf5, alpha * 0.88f);
        }
        return true;
    }

    private static boolean drawNiangCosmicCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                              Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.skill().equals("qiankun_furnace_dome")) {
            if (cue.cue() == Payloads.Cue.PARRY || cue.cue() == Payloads.Cue.IMPACT) {
                Vec3 inward = ContactFx.direction(from, to);
                ContactFx.spray(buffers.getBuffer(BioGrandMaterial.DARK_SHEATH), pose, from,
                        inward.add(0, .34, 0).normalize(), 8, 1.38, cue.time(), t,
                        alpha * 0.84f, 0xbb5d25, 0xffdb98);
            }
            return true;
        }
        if (cue.skill().equals("five_thunder_sky_pillar")) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, to.add(0, 30.0, 0), to.add(0, 0.8, 0),
                    0.20 * (1 - 0.35 * t), 0.58 * (1 - 0.3 * t),
                    8, 0xc77dff, 0x3c096c, 0xfff3b0, t * 8f, alpha * 0.88f);
            GrandMeshKit.fractalLightningTree(buffers, pose, to.add(0, 30.0, 0), to, 1.05, 41,
                    0xe0aaff, 0x3c096c, 0xffffff, t * 16f, alpha * 0.88f);
            BioFlipbookParticles.axialQuad(buffers, pose, to.add(0, 28.0, 0), to, 1.4,
                    BioFlipbookParticles.Atlas.CEL_ARC, (t * 2.0f) % 1.0f, 0xe0aaff, alpha * 0.82f, true);
            BioFlipbookParticles.ring(buffers, pose, to.add(0, 0.22, 0), new Vec3(0, 1, 0),
                    2.0 + t * 5.2, BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f, 0xffe082, alpha * 0.85f, true);
            return true;
        }
        if (cue.cue() == Payloads.Cue.BEAM || cue.skill().equals("sleeve_talisman_dart")) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.11, 0.32, 6,
                    0xffd166, 0x5a189a, 0xffffff, t * 6f, alpha * 0.90f);
            BioFlipbookParticles.billboard(buffers, pose, to, to, 1.5, t * 2.2f,
                    BioFlipbookParticles.Atlas.STARDUST_GLOW, t, 0xffe699, alpha * 0.82f, true);
            return true;
        }
        // Offset openwork jade disc overhead (`y + 2.6m`) so character & hit stay clear
        GrandMeshKit.openworkJadeDisc(buffers, pose, to.add(0, 2.6, 0), new Vec3(0, 1, 0), 1.55 + t * 0.9, t * 4f,
                0x38b87c, 0xffd166);
        GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, to, 2.2 + t * 1.4, false, null,
                t * 22f, 0x4cd98c, 0x5a189a, 0xfff5c2, alpha * 0.78f);
        BioFlipbookParticles.billboard(buffers, pose, to.add(0, 1.2, 0), to, 2.1, t * 1.8f,
                BioFlipbookParticles.Atlas.PLASMA_FLAME, t, 0x62f5b4, alpha * 0.68f, true);
        return true;
    }

    private static boolean drawOthinusVolleyCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.cue() == Payloads.Cue.REFLECT) {
            GrandMeshKit.voronoiConceptShatter(buffers, pose, from, 2.2, 8, 0xffd166, t, alpha * 0.82f);
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.10, 0.30, 6,
                    0xffd166, 0x3c1e70, 0xffffff, t * 5f, alpha * 0.88f);
            return true;
        }
        if (cue.cue() == Payloads.Cue.BEAM && from.distanceToSqr(to) > 0.5) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.13, 0.38, 8,
                    0xf4c95d, 0x3c1e70, 0xffffff, t * 6f, alpha * 0.88f);
            return true;
        }
        GrandMeshKit.voronoiConceptShatter(buffers, pose, to.add(0, 0.8, 0), Math.max(2.8, cue.size() * 0.45), 10, 0xffe699, t, alpha * 0.80f);
        return true;
    }

    private static boolean drawAiwassCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                         Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.cue() == Payloads.Cue.CANCEL || cue.cue() == Payloads.Cue.REFLECT) {
            GrandMeshKit.voronoiConceptShatter(buffers, pose, from, 2.0, 8, 0xfff8dc, t, alpha * 0.80f);
            if (from.distanceToSqr(to) > 0.25) {
                GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.12, 0.34, 8,
                        0xf2ebd9, 0x575142, 0xffffff, t * 5f, alpha * 0.88f);
            }
            return true;
        }
        if (cue.cue() == Payloads.Cue.BEAM && from.distanceToSqr(to) > 0.5) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.16 * (1 - 0.35 * t), 0.50 * (1 - 0.3 * t), 10,
                    0xf2ebd9, 0x575142, 0xfffff8, t * 5f, alpha * 0.88f);
            Vec3 perp = GrandMeshKit.orthoA(to.subtract(from).normalize()).scale(0.85);
            BioCosmicShaders.quadVolumetricPlasma(buffers, pose, from.subtract(perp), from.add(perp),
                    to.add(perp), to.subtract(perp), 0f, 0f, 1f, 1f, 0xfff8dc, 0xcab892, alpha * 0.72f);
            BioFlipbookParticles.billboard(buffers, pose, to, to, 2.2 + t * 1.4, t * 2.5f,
                    BioFlipbookParticles.Atlas.STARDUST_GLOW, t, 0xfffff0, alpha * 0.88f, true);
            return true;
        }
        if (cue.cue() == Payloads.Cue.FIELD || cue.cue() == Payloads.Cue.RELEASE) {
            boolean manifest = cue.skill().equals("aiwass_manifest");
            if (!manifest && cue.cue() == Payloads.Cue.RELEASE && cue.size() <= 1.05f) return true;
            double radius = Math.max(4.4, cue.size() * 0.55);
            Vec3 center = to.add(0, 2.5, 0);
            Vec3 tilt = new Vec3(0.18, 1, -0.12);
            // 5-block-tall volumetric golden-platinum angelic wings + eclipse halo
            Vec3 base = from.add(0, 1.35, 0);
            for (int side : new int[]{-1, 1}) {
                for (int w = 0; w < 3; w++) {
                    double span = side * (3.6 + w * 1.9);
                    double lift = 3.2 + w * 1.65;
                    Vec3 wRoot = base.add(side * 0.35, 0.25, -0.2);
                    Vec3 wTip = base.add(span, lift, 0.35);
                    BioCosmicShaders.quadVolumetricPlasma(buffers, pose, wRoot, wTip,
                            wTip.add(0, -1.65, 0), wRoot.add(0, -0.95, 0),
                            0f, 0f, 1f, 1f, 0xfff8dc, 0xe8c468, alpha * (manifest ? 0.78f : 0.68f));
                }
            }
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, center, tilt,
                    Math.max(2.9, radius - 0.44), radius, 0.22, 24, t * 3f, 0xcab06a, 0xfff6d1, true, alpha * 0.86f);
            BioFlipbookParticles.ring(buffers, pose, center.add(0, 0.9, 0), tilt,
                    radius * 1.25, BioFlipbookParticles.Atlas.SACRED_SIGIL, t, -t * 2.2f, 0xffe082, alpha * 0.82f, true);
            BioFlipbookParticles.billboard(buffers, pose, center, center, 2.8, t * 1.8f,
                    BioFlipbookParticles.Atlas.STARDUST_GLOW, t, 0xfffff0, alpha * 0.86f, true);
        } else if (cue.cue() == Payloads.Cue.IMPACT) {
            ContactFx.spray(buffers.getBuffer(BioGrandMaterial.DARK_SHEATH), pose, to,
                    ContactFx.direction(from, to), 6, 0.64, cue.started(), t, alpha, 0x7f7b67, 0xfff3cd);
            BioFlipbookParticles.ring(buffers, pose, to.add(0, 0.16, 0), new Vec3(0, 1, 0),
                    2.0 + t * 4.5, BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f, 0xfff5d6, alpha * 0.86f, true);
        }
        return true;
    }

    private static boolean drawFiammaThirdHand(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                               Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.skill().equals("bethlehem_star")) {
            Vec3 skyFort = to.add(0, 30.0, 0);
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, skyFort, new Vec3(0, 1, 0),
                    14.0, 32.0, 2.4, 4, t * 0.4f, 0xe8b948, 0xfff8dc, true, alpha * 0.90f);
            GrandMeshKit.prismaticBeamTube(buffers, pose, skyFort, to.add(0, 1.2, 0), 0.32, 0.95, 8,
                    0xffb703, 0x6e1e10, 0xffffff, t * 4f, alpha * 0.78f);
            BioFlipbookParticles.ring(buffers, pose, skyFort.add(0, -1.5, 0), new Vec3(0, 1, 0),
                    18.5 + t * 5.0, BioFlipbookParticles.Atlas.SACRED_SIGIL, t, t * 1.4f, 0xffe082, alpha * 0.84f, true);
            BioFlipbookParticles.ring(buffers, pose, to.add(0, 0.15, 0), new Vec3(0, 1, 0),
                    3.2 + t * 7.8, BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f, 0xffae38, alpha * 0.88f, true);
            return true;
        }
        Vec3 target = (from.distanceToSqr(to) < 0.5 ? from.add(0, 0, 12) : to);
        Vec3 start = cue.cue() == Payloads.Cue.IMPACT ? to.add(-3.2, 5.5, -3.2) : from;
        Vec3 delta = target.subtract(start);
        double dist = Math.max(1.5, delta.length());
        Vec3 aimDir = delta.scale(1.0 / dist);
        Vec3 side = GrandMeshKit.orthoA(aimDir);
        Vec3 up = new Vec3(0, 1, 0);

        // Anchor Third Hand out & above Fiamma's right shoulder so Fiamma's body stays completely clear!
        double armSpan = Math.min(12.0, Math.max(4.4, dist * 0.44));
        Vec3 shoulder = start.add(side.scale(1.15)).add(up.scale(1.35));
        Vec3 elbow = shoulder.add(side.scale(armSpan * 0.34)).add(up.scale(armSpan * 0.42)).add(aimDir.scale(armSpan * 0.28));
        Vec3 wrist = elbow.add(aimDir.scale(armSpan * 0.46)).subtract(up.scale(armSpan * 0.14));
        Vec3 palm = wrist.add(aimDir.scale(armSpan * 0.20));

        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(shoulder, elbow, wrist, palm),
                0.52 * (1 - 0.25 * t), 0.32, 0xd96b27, 0x5c190d, 0xfff0b8, alpha * 0.90f);
        // V6: Volumetric plasma envelope & flipbook flame wisps along Third Arm + golden-crimson stardust trail
        Vec3 plasmaSide = side.scale(0.85);
        BioCosmicShaders.quadVolumetricPlasma(buffers, pose,
                shoulder.subtract(plasmaSide), shoulder.add(plasmaSide),
                palm.add(plasmaSide), palm.subtract(plasmaSide),
                0f, 0f, 1f, 1f, 0xffaa3b, 0xd94625, alpha * 0.78f);
        for (int w = 0; w < 3; w++) {
            float wf = (t + w * 0.31f) % 1.0f;
            Vec3 posW = shoulder.lerp(palm, (w + 0.4) / 3.2);
            BioFlipbookParticles.billboard(buffers, pose, posW, posW,
                    1.35 * (1.0 - 0.25 * t), wf * 2.1f, BioFlipbookParticles.Atlas.PLASMA_FLAME, wf,
                    0xff9f38, alpha * 0.80f, true);
        }

        for (int f = -2; f <= 2; f++) {
            Vec3 knuckle = palm.add(side.scale(f * 0.32)).add(up.scale((2 - Math.abs(f)) * 0.10));
            Vec3 midJoint = knuckle.add(aimDir.scale(0.88)).add(side.scale(f * 0.12));
            Vec3 fingerTip = midJoint.add(aimDir.scale(0.82));
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(palm, knuckle, midJoint, fingerTip),
                    0.15, 0.11, 0xeb8834, 0x661d0e, 0xfff6cf, alpha * 0.90f);
        }
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(palm, palm.lerp(target, 0.5), target),
                0.68 * (1 - 0.35 * t), 0.24, 0xf2a93b, 0x6e1e10, 0xffffe0, alpha * 0.88f);
        GrandMeshKit.canyonSlashTrench(buffers, pose, start.add(0, -0.6, 0), target.add(0, -0.4, 0),
                0.95, 2.2 * (1 - 0.3 * t), 0x593a2e, 0x7a2312, 0xfff2b2, Math.min(1f, t * 2.2f), alpha * 0.82f);
        BioFlipbookParticles.billboard(buffers, pose, palm.lerp(target, 0.55), target,
                1.6, t * 2.5f, BioFlipbookParticles.Atlas.STARDUST_GLOW, t, 0xffe49e, alpha * 0.78f, true);
        BioFlipbookParticles.ring(buffers, pose, target.add(0, 0.14, 0), new Vec3(0, 1, 0),
                1.8 + t * 4.4, BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f, 0xff9933, alpha * 0.86f, true);
        return true;
    }

    private static boolean drawOllerusImplosion(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 center = to.add(0, 1.0, 0);
        double outerR = Math.max(4.0, Math.min(15.0, cue.size())) * (1.0 - 0.68 * Mth.clamp(t * 1.45f, 0f, 1f));
        GrandMeshKit.voronoiConceptShatter(buffers, pose, center, Math.max(1.2, outerR * 0.58), 8, 0x64dfdf, t, alpha * 0.75f);
        for (int shell = 0; shell < 2; shell++) {
            GrandMeshKit.wireCageDome(buffers, pose, center, Math.max(1.15, outerR * (1.0 - shell * 0.28)),
                    4 + shell, -t * 3.2f + shell, 0x6bd9a8, 0xe8fff5, alpha * (0.82f - shell * 0.18f));
        }
        // V6: Imploding Norse throne rune ring + gravitational collapse lens + stardust flash
        BioFlipbookParticles.ring(buffers, pose, center.add(0, -0.78, 0), new Vec3(0, 1, 0),
                Math.max(2.0, outerR * 1.15), BioFlipbookParticles.Atlas.SACRED_SIGIL, t, -t * 3.0f, 0x72efdd, alpha * 0.84f, true);
        Vec3 rSide = new Vec3(Math.max(1.2, outerR * 0.36), 0, 0);
        BioCosmicShaders.quadRefraction(buffers, pose,
                center.subtract(rSide).add(0, -1.2, 0), center.add(rSide).add(0, -1.2, 0),
                center.add(rSide).add(0, 1.2, 0), center.subtract(rSide).add(0, 1.2, 0),
                0f, 0f, 1f, 1f, 0x64dfdf, alpha * 0.54f);
        BioFlipbookParticles.billboard(buffers, pose, center, center, 2.2, t * 2.4f,
                BioFlipbookParticles.Atlas.STARDUST_GLOW, t, 0xe8fff5, alpha * 0.82f, true);
        return true;
    }

    private static boolean drawCrcCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                      Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.skill().equals("rotary_diamond_prism")) {
            Vec3 prismAt = to.add(0, 3.1, 0);
            GrandMeshKit.sculptedSphere(buffers, pose, prismAt, 1.65, 4, 6,
                    0xe2eafc, 0xffffff, false, true, alpha * 0.90f);
            BioFlipbookParticles.billboard(buffers, pose, prismAt, prismAt, 2.8 + t * 1.2, t * 2.4f,
                    BioFlipbookParticles.Atlas.CRYSTAL_SHATTER, t, 0xe8f0ff, alpha * 0.84f, true);
            BioFlipbookParticles.billboard(buffers, pose, prismAt, prismAt, 2.4, -t * 1.8f,
                    BioFlipbookParticles.Atlas.STARDUST_GLOW, t, 0xffffff, alpha * 0.88f, true);
        }
        if (cue.skill().equals("seven_walled_tomb") && cue.cue() == Payloads.Cue.PARRY) {
            GrandMeshKit.voronoiConceptShatter(buffers, pose, to.add(0, 1.0, 0), cue.size() * (0.7 + t * 0.5), 10, 0xdbe8ff, t, alpha * 0.78f);
            BioFlipbookParticles.ring(buffers, pose, to.add(0, 0.2, 0), new Vec3(0, 1, 0),
                    2.5 + t * 4.2, BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f, 0xdbe8ff, alpha * 0.82f, true);
            return true;
        }
        if (cue.cue() == Payloads.Cue.BEAM && from.distanceToSqr(to) > 0.5) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.15 * (1 - 0.35 * t), 0.48 * (1 - 0.3 * t),
                    10, 0xf5c8dc, 0x5c1f4a, 0xffffff, t * 6f, alpha * 0.90f);
            Vec3 perp = GrandMeshKit.orthoA(to.subtract(from).normalize()).scale(0.65);
            BioCosmicShaders.quadVolumetricPlasma(buffers, pose, from.subtract(perp), from.add(perp),
                    to.add(perp), to.subtract(perp), 0f, 0f, 1f, 1f, 0xffd1e6, 0xf5b864, alpha * 0.72f);
            BioFlipbookParticles.billboard(buffers, pose, to, to, 2.0, t * 2.2f,
                    BioFlipbookParticles.Atlas.STARDUST_GLOW, t, 0xffd6eb, alpha * 0.84f, true);
            return true;
        }
        GrandMeshKit.voronoiConceptShatter(buffers, pose, to.add(0, 1.1, 0), Math.max(3.2, cue.size() * 0.42), 10, 0xffc8dd, t, alpha * 0.78f);
        BioFlipbookParticles.ring(buffers, pose, to.add(0, 0.18, 0), new Vec3(0, 1, 0),
                2.8 + t * 4.8, BioFlipbookParticles.Atlas.SACRED_SIGIL, t, t * 2.0f, 0xffc8dd, alpha * 0.78f, true);
        return true;
    }

    /**
     * Coronzon (T6): Eliminates multi-layer bright camera discs on `adikalika` / `coronzon_manifest`.
     * Renders 4 peripheral Abyss Obelisk Pylons + taut or fracturing segmented chains + overhead Flaming Sword bolt!
     */
    private static boolean drawCoronzonFlamingSword(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                    Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.cue() == Payloads.Cue.CANCEL) {
            if (cue.subject() != null) {
                GrandMeshKit.coronzonAnchorBreak(buffers, pose, from, cue.subject().hashCode(), t, alpha);
                BioFlipbookParticles.billboard(buffers, pose, from.add(0, 1.5, 0), from,
                        2.6 + t * 2.0, t * 2.5f, BioFlipbookParticles.Atlas.CRYSTAL_SHATTER, t, 0xe879f9, alpha * 0.90f, true);
                BioFlipbookParticles.billboard(buffers, pose, from.add(0, 1.0, 0), from,
                        2.2 + t * 1.4, 0f, BioFlipbookParticles.Atlas.PLASMA_FLAME, t, 0xff4d6d, alpha * 0.86f, true);
            }
            return true;
        }
        if (cue.skill().equals("adikalika") || cue.skill().equals("coronzon_manifest")) {
            if (cue.cue() == Payloads.Cue.IMPACT || cue.cue() == Payloads.Cue.TERRAIN) {
                ContactFx.spray(buffers.getBuffer(BioGrandMaterial.DARK_SHEATH), pose, to,
                        new Vec3(0, 1, 0), 8, 0.82, cue.time(), t, alpha * 0.64f, 0x6c2948, 0xf6a467);
            }
            return true;
        }
        if (cue.skill().equals("abyss_hair_lance") && from.distanceToSqr(to) > 0.5) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.12, 0.36, 6,
                    0xb5179e, 0x240046, 0xffd166, t * 7f, alpha * 0.90f);
            return true;
        }

        if (cue.skill().equals("qliphoth_shell_rupture")) {
            if (cue.cue() == Payloads.Cue.FIELD) {
                double radius = Math.max(1.5, cue.size() * (1.0 - 0.74 * t));
                GrandMeshKit.cosmicPlanetaryRing(buffers, pose, to.add(0, 0.18, 0), new Vec3(0, 1, 0),
                        radius * .91, radius, .12, 16, -t * 2.0f, 0x39103b, 0xe35773, false, alpha * .69f);
            }
            return true;
        }

        Vec3 skyTop = to.add(0, 30.0, 0);
        GrandMeshKit.fractalLightningTree(buffers, pose, skyTop, to.add(0, 0.6, 0), 1.35, 93,
                0xff4d3b, 0x4d0d19, 0xfff2b8, t * 12f, alpha * 0.90f);
        GrandMeshKit.prismaticBeamTube(buffers, pose, skyTop, to.add(0, 0.9, 0),
                0.22 * (1 - 0.35 * t), 0.68 * (1 - 0.3 * t),
                8, 0xd93829, 0x420b14, 0xfff0b8, t * 5f, alpha * 0.84f);
        BioFlipbookParticles.ring(buffers, pose, to.add(0, 0.16, 0), new Vec3(0, 1, 0),
                2.2 + t * 5.8, BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f, 0xff5a47, alpha * 0.90f, true);
        BioFlipbookParticles.billboard(buffers, pose, to.add(0, 1.8, 0), to,
                2.8, t * 1.2f, BioFlipbookParticles.Atlas.PLASMA_FLAME, t, 0xff7043, alpha * 0.84f, true);
        return true;
    }

    /** Alice Anotherbible (T6): Deep 3D Architectural Doors cutting through space! */
    private static boolean drawAliceCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                        Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.skill().equals("alice_door_bridge")) {
            if (cue.cue() == Payloads.Cue.MOVE) {
                Vec3 axis = ContactFx.direction(from, to);
                var ink = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
                ContactFx.spray(ink, pose, from, axis.scale(-1), 6, .63, cue.time(), t, alpha, 0x93633e, 0xffdca6);
                ContactFx.spray(ink, pose, to, axis, 7, .84, cue.time(), t, alpha, 0x4f6db6, 0xc8edff);
                ApexDomainMeshes.doorTransit(buffers, pose, from, axis, false, t, alpha);
                ApexDomainMeshes.doorTransit(buffers, pose, to, axis, true, t, alpha);
                BioFlipbookParticles.ring(buffers, pose, from.add(0, 0.25, 0), axis, 1.8 + t * 2.4,
                        BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f, 0xffdca6, alpha * 0.82f, true);
                BioFlipbookParticles.ring(buffers, pose, to.add(0, 0.25, 0), axis, 1.8 + t * 2.4,
                        BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f, 0x84cbff, alpha * 0.82f, true);
                BioFlipbookParticles.billboard(buffers, pose, to.add(0, 1.2, 0), to, 2.1, t * 2.0f,
                        BioFlipbookParticles.Atlas.CRYSTAL_SHATTER, t, 0xffc6ca, alpha * 0.80f, true);
            }
            return true;
        }
        if (cue.skill().equals("wonderland_link") || cue.skill().equals("wonderland_corridor")) {
            if (cue.cue() == Payloads.Cue.TERRAIN) {
                ContactFx.spray(buffers.getBuffer(BioGrandMaterial.DARK_SHEATH), pose, to.add(0, .29, 0),
                        new Vec3(0, 1, 0), 3, .38, cue.time(), t, alpha, 0x613b85, 0xe8cbff);
            } else if (cue.cue() == Payloads.Cue.FIELD) {
                double radius = Math.max(1.0, cue.size());
                GrandMeshKit.cosmicPlanetaryRing(buffers, pose, to.add(0, 0.08, 0), new Vec3(0, 1, 0),
                        radius - .13, radius, .08, 20, t, 0x7760a5, 0xb4a8e2, false, alpha * .62f);
            }
            return true;
        }
        if (cue.skill().equals("card_soldier_march")) {
            Vec3 fwd = to.subtract(from).lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : to.subtract(from).normalize();
            Vec3 side = GrandMeshKit.orthoA(fwd);
            var solid = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
            for (int k = -2; k <= 2; k++) {
                Vec3 cardPos = from.lerp(to, Math.min(1.0, 0.18 + t * 0.82)).add(side.scale(k * 1.05)).add(0, 0.95, 0);
                int suitCol = BioGrandMaterial.shadeAnalytical(fwd.x, 0.4, fwd.z, cardPos,
                        k % 2 == 0 ? 0xe63946 : 0x2b2d42, 0xffffff, 2.0, 1.0f);
                int ivory = BioGrandMaterial.shadeAnalytical(0, 1, 0, cardPos, 0xf8f5eb, 0xffffff, 1.8, 1.0f);
                GrandMeshKit.drawOrientedSlab(solid, pose, cardPos, fwd, side, new Vec3(0, 1, 0),
                        0.36, 0.58, 0.035, ivory, suitCol, suitCol);
            }
            return true;
        }
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, to.add(0, 6.2, 0), new Vec3(0.18, 1.0, -0.14),
                4.2, Math.max(7.5, cue.size() * 0.60), 0.72, 20, t * 3f, 0xff758f, 0xffe699, false, alpha * 0.82f);
        return true;
    }

    private static boolean drawToumaEightDragons(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                 Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 delta = to.subtract(from);
        Vec3 fwd = delta.lengthSqr() < 0.25 ? new Vec3(0, 0, 1) : delta.normalize();
        Vec3 right = GrandMeshKit.orthoA(fwd);
        Vec3 up = right.cross(fwd).normalize();
        double baseReach = Math.min(26.0, Math.max(9.5, delta.length())) * Math.min(1.0, 0.30 + t * 2.4);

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
                double coil = Math.sin(q * Math.PI * 2.2 - t * 5.0 + h * 0.9) * (0.60 * q);
                neckPts.add(from.add(headDir.scale(reach * q))
                        .add(right.scale(coil))
                        .add(up.scale(Math.sin(q * Math.PI) * 1.15)));
            }
            int sCol = DRAGON_SOLID[h % 8];
            int cCol = DRAGON_CORE[h % 8];
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, neckPts, 0.38, 0.28,
                    sCol, 0x1c2030, cCol, alpha * 0.90f);
            Vec3 tip = neckPts.getLast();
            Vec3 prev = neckPts.get(neckPts.size() - 2);
            GrandMeshKit.sculptedDragonHead(buffers, pose, tip, tip.subtract(prev), up, 1.25, sCol, cCol);
            if ((h & 1) == 0) {
                BioFlipbookParticles.billboard(buffers, pose, tip, tip, 1.8, t * 2.2f + h,
                        BioFlipbookParticles.Atlas.CEL_ARC, t, cCol, alpha * 0.78f, true);
            }
        }
        // V6: Spatial tear refraction fissure at dragon emergence + dark-gold mist & impact shockwave
        Vec3 tearSide = right.scale(1.65);
        BioCosmicShaders.quadRefraction(buffers, pose,
                from.subtract(tearSide).add(0, 0.2, 0), from.add(tearSide).add(0, 0.2, 0),
                from.add(tearSide).add(0, 2.8, 0), from.subtract(tearSide).add(0, 2.8, 0),
                0f, 0f, 1f, 1f, 0xe0b243, alpha * 0.58f);
        BioFlipbookParticles.billboard(buffers, pose, from.add(fwd.scale(1.4)).add(0, 1.2, 0), from,
                2.8 + t * 1.4, t * 1.5f, BioFlipbookParticles.Atlas.MIST_SPLASH, t, 0xd4a238, alpha * 0.62f, false);
        BioFlipbookParticles.ring(buffers, pose, to.add(0, 0.18, 0), new Vec3(0, 1, 0),
                2.0 + t * 5.2, BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f, 0xffd166, alpha * 0.86f, true);
        return true;
    }

    private static boolean drawConceptBreakerCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                 Vec3 from, Vec3 to, float t, float alpha) {
        boolean kamizato = cue.skill().startsWith("world_") || cue.skill().equals("shadow_step_approach");
        if (kamizato) {
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, to.add(0, 0.15, 0), new Vec3(0, 1, 0),
                    0.75, 3.2 * (1.0 - t * 0.42), 0.26, 16, -t * 4f, 0x1a1423, 0xffb703, false, alpha * 0.85f);
            GrandMeshKit.voronoiConceptShatter(buffers, pose, to.add(0, 1.0, 0), 2.6, 10, 0xffb703, t, alpha * 0.78f, true);
            BioFlipbookParticles.billboard(buffers, pose, to.add(0, 1.0, 0), to, 2.4, t * 2.0f,
                    BioFlipbookParticles.Atlas.CRYSTAL_SHATTER, t, 0xffd166, alpha * 0.80f, true);
            return true;
        }
        Vec3 at = cue.cue() == Payloads.Cue.CANCEL ? from : to;
        GrandMeshKit.voronoiConceptShatter(buffers, pose, at,
                Math.max(2.0, cue.size() * 0.85), 12, 0x90e0ef, t, alpha * 0.78f, true);
        BioFlipbookParticles.ring(buffers, pose, at.add(0, 0.2, 0), new Vec3(0, 1, 0),
                1.4 + t * 2.8, BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f, 0xa8e6ff, alpha * 0.82f, true);
        BioFlipbookParticles.billboard(buffers, pose, at.add(0, 1.0, 0), at, 1.8, t * 2.5f,
                BioFlipbookParticles.Atlas.STARDUST_GLOW, t, 0xffffff, alpha * 0.88f, true);
        return true;
    }

    private static boolean drawIndexSanctuaryBeam(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                  Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 end = from.distanceToSqr(to) < 1.0 ? from.add(0, 0, 28) : to;
        Vec3 axis = end.subtract(from).normalize();
        for (int r = 0; r < 3; r++) {
            Vec3 ringCenter = from.add(axis.scale(1.4 + r * 0.95));
            GrandMeshKit.machShockCone(buffers, pose, ringCenter, axis, 0.38,
                    0.55 + r * 0.36, 0.62 + r * 0.36, 16, 0xf2e4b8, 0x4d3f1b, 0xffffff, alpha * 0.82f);
        }
        GrandMeshKit.prismaticBeamTube(buffers, pose, from.add(axis.scale(1.2)), end,
                0.16 * (1 - 0.35 * t), 0.50 * (1 - 0.3 * t), 10,
                0xf5e6b8, 0x38598a, 0xfffff8, t * 5f, alpha * 0.90f);
        // V6: Grimoire sanctuary halo + volumetric plasma core + impact shockwave
        Vec3 perp = GrandMeshKit.orthoA(axis).scale(0.68);
        BioCosmicShaders.quadVolumetricPlasma(buffers, pose, from.add(axis.scale(1.2)).subtract(perp),
                from.add(axis.scale(1.2)).add(perp), end.add(perp), end.subtract(perp),
                0f, 0f, 1f, 1f, 0xfff5d6, 0x62a8ff, alpha * 0.72f);
        BioFlipbookParticles.ring(buffers, pose, from.add(0, 3.6, 0), new Vec3(0, 1, 0),
                4.2, BioFlipbookParticles.Atlas.SACRED_SIGIL, t, t * 2.0f, 0xf5e6b8, alpha * 0.78f, true);
        BioFlipbookParticles.ring(buffers, pose, end.add(0, 0.2, 0), new Vec3(0, 1, 0),
                1.8 + t * 4.5, BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f, 0x99ccff, alpha * 0.86f, true);
        return true;
    }

    private static boolean drawBlackWings(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                          Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 base = from.add(0, 1.15, 0);
        for (int side : new int[]{-1, 1}) {
            for (int p = 0; p < 5; p++) {
                double spread = side * (0.55 + p * 0.32);
                double height = 2.8 + p * 1.35 * (1.0 - t * 0.25);
                var pts = List.of(base.add(side * 0.35, 0, -0.25),
                        base.add(spread * 2.6, height * 0.55, -0.85),
                        base.add(spread * 5.2, height, 0.8 + t * 1.8));
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, pts, 0.38, 0.18,
                        0x181621, 0x0a0810, 0x8a38b8, alpha * 0.90f);
            }
            BioFlipbookParticles.billboard(buffers, pose, base.add(side * 2.2, 1.8, -0.4), base,
                    2.1, t * 1.8f * side, BioFlipbookParticles.Atlas.PLASMA_FLAME, t, 0x9d4edd, alpha * 0.78f, true);
        }
        if (cue.cue() == Payloads.Cue.BEAM && from.distanceToSqr(to) > 0.5) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.14, 0.40, 6, 0x241938, 0x0d0814, 0xb5179e, t * 6f, alpha * 0.88f);
            BioFlipbookParticles.ring(buffers, pose, to.add(0, 0.8, 0), new Vec3(0.2, 1.0, 0.15),
                    1.6 + t * 2.8, BioFlipbookParticles.Atlas.SLASH_SWEEP, t, t * 3.0f, 0xc77dff, alpha * 0.82f, true);
        }
        return true;
    }

    private static boolean drawWhiteWingsAndPlasma(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                   Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.skill().equals("wind_plasma")) {
            Vec3 sun = to.add(0, 13.5, 0);
            GrandMeshKit.sculptedSphere(buffers, pose, sun, Math.max(4.5, cue.size() * 0.40) * (0.5 + 0.5 * t),
                    10, 20, 0xffb703, 0xfffff0, false, true, alpha * 0.90f);
            GrandMeshKit.prismaticBeamTube(buffers, pose, sun, to.add(0, 1.0, 0), 0.24, 0.78, 10,
                    0xffe066, 0x219ebc, 0xffffff, t * 7f, alpha * 0.82f);
            BioFlipbookParticles.axialQuad(buffers, pose, sun, to.add(0, 1.0, 0), 1.6,
                    BioFlipbookParticles.Atlas.CEL_ARC, t, 0xffe066, alpha * 0.84f, true);
            BioFlipbookParticles.ring(buffers, pose, to.add(0, 0.18, 0), new Vec3(0, 1, 0),
                    3.2 + t * 7.8, BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f, 0xffd166, alpha * 0.88f, true);
            return true;
        }
        Vec3 base = from.add(0, 1.25, 0);
        for (int side : new int[]{-1, 1}) {
            for (int w = 0; w < 3; w++) {
                double span = side * (4.2 + w * 2.6);
                double lift = 3.8 + w * 1.9;
                var pts = List.of(base.add(side * 0.35, 0, -0.25),
                        base.add(span * 0.48, lift * 0.72, -0.65),
                        base.add(span, lift, 0.6));
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, pts, 0.48, 0.18,
                        0xf2f7ff, 0x6b92c4, 0xffffff, alpha * 0.90f);
            }
            // V6: Luminous volumetric plasma wing sheets
            Vec3 wRoot = base.add(side * 0.4, 0.1, -0.2);
            Vec3 wTip = base.add(side * 5.8, 3.6, 0.2);
            BioCosmicShaders.quadVolumetricPlasma(buffers, pose, wRoot, wTip, wTip.add(0, -1.6, 0), wRoot.add(0, -0.9, 0),
                    0f, 0f, 1f, 1f, 0xe8f4ff, 0x8cc8ff, alpha * 0.72f);
        }
        // V6: High-frequency vector-deflection true refraction sphere + ground wave
        Vec3 rSide = new Vec3(1.8, 0, 0);
        BioCosmicShaders.quadRefraction(buffers, pose,
                base.subtract(rSide).add(0, -1.2, 0), base.add(rSide).add(0, -1.2, 0),
                base.add(rSide).add(0, 1.8, 0), base.subtract(rSide).add(0, 1.8, 0),
                0f, 0f, 1f, 1f, 0xd8ecff, alpha * 0.48f);
        BioFlipbookParticles.ring(buffers, pose, from.add(0, 0.16, 0), new Vec3(0, 1, 0),
                2.0 + t * 4.4, BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f, 0xb8dcff, alpha * 0.80f, true);
        if (cue.cue() == Payloads.Cue.BEAM && from.distanceToSqr(to) > 1.0) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from.add(0, 3.2, 0), to,
                    0.15, 0.44, 10, 0xe8f4ff, 0x4b78b0, 0xffffff, t * 5f, alpha * 0.88f);
            BioFlipbookParticles.billboard(buffers, pose, to, to, 2.0, t * 2.2f,
                    BioFlipbookParticles.Atlas.STARDUST_GLOW, t, 0xffffff, alpha * 0.86f, true);
        }
        return true;
    }

    private static boolean drawKakineConstructWave(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                   Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.cue() == Payloads.Cue.BEAM && from.distanceToSqr(to) > 1.0) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.14, 0.40, 8,
                    0xf2eaff, 0x5c7399, 0xffffff, t * 6f, alpha * 0.88f);
            Vec3 perp = GrandMeshKit.orthoA(to.subtract(from).normalize()).scale(0.55);
            BioCosmicShaders.quadRefraction(buffers, pose, from.subtract(perp), from.add(perp),
                    to.add(perp), to.subtract(perp), 0f, 0f, 1f, 1f, 0xf2eaff, alpha * 0.56f);
            BioFlipbookParticles.billboard(buffers, pose, to, to, 2.0, t * 2.2f,
                    BioFlipbookParticles.Atlas.CRYSTAL_SHATTER, t, 0xffffff, alpha * 0.86f, true);
            return true;
        }
        Vec3 center = to.add(0, 1.1, 0);
        // Replace cold wireframe dominance with 6 luminous pearl-white Dark Matter wing feathers
        Vec3 wingBase = from.add(0, 1.35, 0);
        for (int side : new int[]{-1, 1}) {
            for (int w = 0; w < 3; w++) {
                double span = side * (3.2 + w * 1.8);
                double lift = 2.6 + w * 1.45;
                Vec3 wRoot = wingBase.add(side * 0.3, 0.1, -0.2);
                Vec3 wTip = wingBase.add(span, lift, 0.4);
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose,
                        List.of(wRoot, wingBase.add(span * 0.55, lift * 0.65, -0.3), wTip),
                        0.42, 0.14, 0xf2eaff, 0x5c7399, 0xffffff, alpha * 0.84f);
                BioCosmicShaders.quadVolumetricPlasma(buffers, pose, wRoot, wTip,
                        wTip.add(0, -1.45, 0), wRoot.add(0, -0.75, 0),
                        0f, 0f, 1f, 1f, 0xf6f0ff, 0xa8c8ff, alpha * 0.70f);
            }
        }
        GrandMeshKit.wireCageDome(buffers, pose, center, Math.max(2.6, cue.size() * 0.50), 3, t * 2.4f,
                0xf2eaff, 0xffffff, alpha * 0.46f);
        BioFlipbookParticles.billboard(buffers, pose, center.add(0, 0.8, 0), center, 2.6, t * 1.8f,
                BioFlipbookParticles.Atlas.CRYSTAL_SHATTER, t, 0xf8f0ff, alpha * 0.82f, true);
        BioFlipbookParticles.billboard(buffers, pose, center, center, 2.2, -t * 2.0f,
                BioFlipbookParticles.Atlas.STARDUST_GLOW, t, 0xffffff, alpha * 0.84f, true);
        return true;
    }

    private static boolean drawSogiitaAurora(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                             Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 dir = to.subtract(from).lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : to.subtract(from).normalize();
        int[] aurora = {0xff5978, 0xffb84d, 0x52eb94, 0x54b8ff, 0xb266ff};
        for (int i = 0; i < aurora.length; i++) {
            GrandMeshKit.machShockCone(buffers, pose, from.add(dir.scale(1.4 + i * 1.8 + t * 3.6)), dir.scale(-1),
                    2.0, 0.30 + i * 0.10, 1.55 + i * 0.34 + t * 1.1, 16,
                    aurora[i], 0x262042, 0xffffff, alpha * (0.80f - i * 0.08f));
        }
        return true;
    }

    private static boolean drawSaintGrandSlash(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                               Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 end = from.distanceToSqr(to) < 1.5 ? from.add(0, 0, 20) : to;
        boolean curtana = cue.skill().startsWith("curtana") || cue.skill().startsWith("dimensional");
        boolean acqua = cue.skill().equals("gabriel_water_lance") || cue.skill().equals("saint_tidal_charge");
        int sheath = curtana ? 0x2b1242 : acqua ? 0x164a75 : 0x284775;
        int core = curtana ? 0xf5d6ff : acqua ? 0xbef0ff : 0xfff8db;
        Vec3 mid = from.lerp(end, 0.55).add(0, 0.9, 0);
        if (curtana) {
            GrandMeshKit.voronoiConceptShatter(buffers, pose, mid, 2.8, 8, 0x9d4edd, t, alpha * 0.72f);
            Vec3 axis = end.subtract(from).normalize();
            Vec3 perp = GrandMeshKit.orthoA(axis).scale(1.3);
            BioCosmicShaders.quadRefraction(buffers, pose,
                    from.subtract(perp).add(0, 0.4, 0), from.add(perp).add(0, 0.4, 0),
                    end.add(perp).add(0, 1.8, 0), end.subtract(perp).add(0, 1.8, 0),
                    0f, 0f, 1f, 1f, 0xd8a8ff, alpha * 0.62f);
        }
        if (acqua) {
            BioFlipbookParticles.billboard(buffers, pose, end.add(0, 1.2, 0), end, 3.2 + t * 1.4,
                    t * 1.6f, BioFlipbookParticles.Atlas.MIST_SPLASH, t, 0x62c6ff, alpha * 0.78f, false);
        }
        GrandMeshKit.canyonSlashTrench(buffers, pose, from.add(0, -0.3, 0), end.add(0, -0.3, 0),
                0.85, 2.1 * (1 - 0.3 * t), 0x4d4f57, sheath, core, Math.min(1f, t * 2.2f), alpha * 0.86f);
        BioFlipbookParticles.ring(buffers, pose, from.add(0, 1.0, 0), new Vec3(0.22, 1.0, 0.14),
                2.8 + t * 2.4, BioFlipbookParticles.Atlas.SLASH_SWEEP, t, t * 3.8f, core, alpha * 0.88f, true);
        BioFlipbookParticles.ring(buffers, pose, end.add(0, 0.18, 0), new Vec3(0, 1, 0),
                1.8 + t * 4.4, BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f, core, alpha * 0.84f, true);
        BioFlipbookParticles.billboard(buffers, pose, end.add(0, 0.9, 0), end, 1.9, t * 2.4f,
                BioFlipbookParticles.Atlas.STARDUST_GLOW, t, 0xffffff, alpha * 0.86f, true);
        return true;
    }

    private static boolean drawConditionalTranscendent(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                       Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.cue() == Payloads.Cue.CANCEL) {
            GrandMeshKit.voronoiConceptShatter(buffers, pose, from.add(0, 1.0, 0), 2.2, 8, 0xb8b0c4, t, alpha * 0.78f);
            return true;
        }
        if (cue.skill().equals("witch_moonfall_judgment")) {
            GrandMeshKit.sculptedSphere(buffers, pose, to.add(0, 19.0, 0), 6.2, 8, 16,
                    0xd8e2dc, 0xffffff, false, true, alpha * 0.90f);
            BioFlipbookParticles.ring(buffers, pose, to.add(0, 19.0, 0), new Vec3(0.18, 1.0, 0.1),
                    8.5 + t * 2.0, BioFlipbookParticles.Atlas.SACRED_SIGIL, t, t * 1.8f, 0xffe082, alpha * 0.82f, true);
        }
        if (cue.cue() == Payloads.Cue.BEAM && from.distanceToSqr(to) > 0.5) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.13, 0.38, 8,
                    0xd8e2dc, 0x214478, 0xffffff, t * 6f, alpha * 0.88f);
            BioFlipbookParticles.billboard(buffers, pose, to, to, 1.8, t * 2.2f,
                    BioFlipbookParticles.Atlas.STARDUST_GLOW, t, 0xffffff, alpha * 0.84f, true);
            return true;
        }
        for (int k = 0; k < 3; k++) {
            double ang = k * (2.0 * Math.PI / 3.0) + t * 2.5;
            Vec3 offset = new Vec3(Math.cos(ang) * 1.85, 0, Math.sin(ang) * 1.85);
            GrandMeshKit.prismaticBeamTube(buffers, pose, to.add(offset).add(0, 19.0, 0), to.add(offset),
                    0.14 * (1 - 0.35 * t), 0.42 * (1 - 0.3 * t), 8,
                    0x88ccff, 0x214478, 0xffffff, t * 6f + k, alpha * 0.85f);
        }
        BioFlipbookParticles.ring(buffers, pose, to.add(0, 0.18, 0), new Vec3(0, 1, 0),
                2.6 + t * 3.8, BioFlipbookParticles.Atlas.SACRED_SIGIL, t, -t * 2.2f, 0xa8dadc, alpha * 0.80f, true);
        BioFlipbookParticles.ring(buffers, pose, to.add(0, 0.16, 0), new Vec3(0, 1, 0),
                2.0 + t * 5.0, BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f, 0xd8e2dc, alpha * 0.84f, true);
        return true;
    }

    private static boolean drawT4SignatureArts(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                               Vec3 from, Vec3 to, float t, float alpha) {
        String id = cue.skill();
        Vec3 center = cue.cue() == Payloads.Cue.FIELD ? to : (from.distanceToSqr(to) > 1.0 ? to : from);
        if (id.equals("mjolnir_overload_cleave") || id.equals("thunder_blade")) {
            Vec3 end = from.distanceToSqr(to) < 1.0 ? from.add(0, 0, 14) : to;
            GrandMeshKit.fractalLightningTree(buffers, pose, from.add(0, 1.2, 0), end.add(0, 0.8, 0), 0.65, 53,
                    0x56aaff, 0x163f73, 0xffffff, t * 18f, alpha * 0.90f);
            BioFlipbookParticles.axialQuad(buffers, pose, from.add(0, 1.0, 0), end.add(0, 0.8, 0), 0.95,
                    BioFlipbookParticles.Atlas.CEL_ARC, t, 0x8cd3ff, alpha * 0.88f, true);
            BioFlipbookParticles.ring(buffers, pose, end.add(0, 0.18, 0), new Vec3(0, 1, 0),
                    1.8 + t * 4.5, BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f, 0x66c2ff, alpha * 0.86f, true);
            return true;
        }
        if (id.startsWith("ars_magna")) {
            BioFlipbookParticles.ring(buffers, pose, center.add(0, 0.18, 0), new Vec3(0, 1, 0),
                    3.2 + t * 3.8, BioFlipbookParticles.Atlas.SACRED_SIGIL, t, t * 2.5f, 0xffd166, alpha * 0.88f, true);
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, center.add(0, 2.8, 0), new Vec3(0, 1, 0),
                    2.0, 3.8, 0.25, 24, -t * 2.2f, 0xe0a938, 0xfff8dc, true, alpha * 0.84f);
            BioFlipbookParticles.billboard(buffers, pose, center.add(0, 1.4, 0), center, 2.4, t * 2.0f,
                    BioFlipbookParticles.Atlas.STARDUST_GLOW, t, 0xfff3b0, alpha * 0.88f, true);
            return true;
        }
        if (id.equals("divine_punishment") || id.equals("flour_guillotine_wave")) {
            int col = id.equals("divine_punishment") ? 0x72efdd : 0xe1a76d;
            BioFlipbookParticles.billboard(buffers, pose, center.add(0, 1.4, 0), center, 3.0 + t * 1.6,
                    t * 1.5f, BioFlipbookParticles.Atlas.MIST_SPLASH, t, col, alpha * 0.72f, false);
            BioFlipbookParticles.ring(buffers, pose, center.add(0, 0.18, 0), new Vec3(0, 1, 0),
                    2.2 + t * 5.2, BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f, col, alpha * 0.86f, true);
            return true;
        }
        if (id.equals("charcoal_spear_forest")) {
            BioFlipbookParticles.billboard(buffers, pose, center.add(0, 1.2, 0), center, 2.8 + t * 1.4,
                    t * 2.2f, BioFlipbookParticles.Atlas.CRYSTAL_SHATTER, t, 0x69c0cf, alpha * 0.84f, true);
            BioFlipbookParticles.billboard(buffers, pose, center.add(0, 0.8, 0), center, 2.2,
                    0f, BioFlipbookParticles.Atlas.PLASMA_FLAME, t, 0x4895ef, alpha * 0.76f, true);
            return true;
        }
        // golden_thorn_lance / rose_spell
        BioFlipbookParticles.ring(buffers, pose, center.add(0, 0.18, 0), new Vec3(0, 1, 0),
                3.2 + t * 3.8, BioFlipbookParticles.Atlas.SACRED_SIGIL, t, t * 2.4f, 0xff477e, alpha * 0.88f, true);
        BioFlipbookParticles.ring(buffers, pose, center.add(0, 2.8, 0), new Vec3(0.15, 1.0, -0.15),
                2.4 + t * 2.2, BioFlipbookParticles.Atlas.SACRED_SIGIL, (t + 0.4f) % 1.0f, -t * 2.8f, 0xffd166, alpha * 0.80f, true);
        BioFlipbookParticles.billboard(buffers, pose, center.add(0, 1.1, 0), center, 2.2 + t * 0.9,
                t * 1.6f, BioFlipbookParticles.Atlas.PLASMA_FLAME, t, 0xff477e, alpha * 0.78f, true);
        BioFlipbookParticles.billboard(buffers, pose, center.add(0, 1.2, 0), center, 2.0,
                -t * 2.0f, BioFlipbookParticles.Atlas.STARDUST_GLOW, t, 0xffe5ec, alpha * 0.84f, true);
        if (from.distanceToSqr(to) > 0.5) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from.add(0, 1.1, 0), to.add(0, 1.0, 0),
                    0.14, 0.44, 8, 0xff477e, 0x5c102d, 0xfff0f5, t * 6f, alpha * 0.88f);
        }
        return true;
    }

    private static boolean drawAnnaKingsfordCue(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 center = cue.cue() == Payloads.Cue.FIELD ? to : (from.distanceToSqr(to) > 1.0 ? to : from);
        double r = Math.max(4.4, Math.min(20.0, cue.size())) * (0.45 + 0.55 * Math.min(1.0, Math.sqrt(t * 2.2)));

        // Stereo Rose-Cross orbital sigils & ground seal
        BioFlipbookParticles.ring(buffers, pose, center.add(0, 0.16, 0), new Vec3(0, 1, 0),
                r * 0.72, BioFlipbookParticles.Atlas.SACRED_SIGIL, t, t * 2.2f, 0x80ed99, alpha * 0.82f, true);
        BioFlipbookParticles.ring(buffers, pose, center.add(0, 4.6, 0), new Vec3(0.18, 1.0, -0.15),
                r * 0.52, BioFlipbookParticles.Atlas.SACRED_SIGIL, (t + 0.35f) % 1.0f, -t * 2.8f, 0xffe082, alpha * 0.78f, true);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, center.add(0, 0.22, 0), new Vec3(0, 1, 0),
                Math.max(1.8, r * 0.48), r * 0.64, 0.24, 24, t * 2.5f, 0x57cc99, 0xfff5c2, true, alpha * 0.86f);

        if (cue.skill().equals("hermetic_pillar_bind") || cue.skill().equals("theosophy_earth_cradle")) {
            for (int k = 0; k < 4; k++) {
                double a = k * (Math.PI * 0.5) + t * 0.8;
                Vec3 base = center.add(Math.cos(a) * Math.max(2.6, r * 0.42), 0.1, Math.sin(a) * Math.max(2.6, r * 0.42));
                Vec3 top = base.add(0, 14.0, 0);
                Vec3 side = new Vec3(-Math.sin(a), 0, Math.cos(a)).scale(0.45);
                BioCosmicShaders.quadVolumetricPlasma(buffers, pose,
                        base.subtract(side), base.add(side), top.add(side), top.subtract(side),
                        0f, 0f, 1f, 1f, 0x80ed99, 0xffd166, alpha * 0.74f);
            }
        }

        if (cue.cue() == Payloads.Cue.BEAM && from.distanceToSqr(to) > 0.5) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.15, 0.46, 8,
                    0x80ed99, 0x1e4d3a, 0xfff8d6, t * 5f, alpha * 0.90f);
            BioFlipbookParticles.billboard(buffers, pose, to.add(0, 0.9, 0), to, 2.2, t * 2.0f,
                    BioFlipbookParticles.Atlas.STARDUST_GLOW, t, 0xfff5c2, alpha * 0.86f, true);
        }

        BioFlipbookParticles.billboard(buffers, pose, center.add(0, 1.4, 0), center,
                2.4 + t * 1.4, t * 1.4f, BioFlipbookParticles.Atlas.MIST_SPLASH, t, 0x9ef0b8, alpha * 0.56f, false);
        BioFlipbookParticles.ring(buffers, pose, center.add(0, 0.18, 0), new Vec3(0, 1, 0),
                2.2 + t * 4.8, BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f, 0xffe082, alpha * 0.80f, true);
        return true;
    }

    private static boolean drawHighTierDomainBurst(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                   Vec3 from, Vec3 to, float t, float alpha) {
        Vec3 center = cue.cue() == Payloads.Cue.FIELD ? to : (from.distanceToSqr(to) > 1.0 ? to : from);
        double r = Math.max(4.2, Math.min(22.0, cue.size())) * (0.45 + 0.55 * Math.min(1.0, Math.sqrt(t * 2.2)));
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
            GrandMeshKit.voronoiConceptShatter(buffers, pose, to.add(0, 0.9, 0), 3.6, 12, 0xff477e, t, alpha * 0.80f, true);
        }
        // Keep planetary ring near ankle level (y + 0.18m) with wide inner clear eye so character stays readable!
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, center.add(0, 0.18, 0), new Vec3(0, 1, 0),
                Math.max(1.6, r * 0.48), r * 0.64, 0.24, 20, t * 2.5f, solid, 0xffffff, true, alpha * 0.82f);
        BioFlipbookParticles.ring(buffers, pose, center.add(0, 0.15, 0), new Vec3(0, 1, 0),
                Math.max(2.4, r * 0.72), BioFlipbookParticles.Atlas.SACRED_SIGIL, t, -t * 2.2f, solid, alpha * 0.76f, true);
        BioFlipbookParticles.ring(buffers, pose, center.add(0, 0.22, 0), new Vec3(0, 1, 0),
                2.0 + t * Math.max(3.6, r * 0.55), BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f, solid, alpha * 0.80f, true);
        if (cue.skill().equals("fuse_wings") || cue.skill().equals("aim_prism_volley")) {
            Vec3 base = from.add(0, 1.3, 0);
            for (int s : new int[]{-1, 1}) {
                Vec3 tip = base.add(s * 4.4, 2.4, -0.3);
                BioCosmicShaders.quadVolumetricPlasma(buffers, pose, base, tip, tip.add(0, -1.3, 0), base.add(0, -0.7, 0),
                        0f, 0f, 1f, 1f, 0x80e2ed, 0xffffff, alpha * 0.74f);
            }
        } else if (cue.skill().startsWith("bain_marie") || cue.skill().startsWith("philosopher")) {
            BioFlipbookParticles.billboard(buffers, pose, center.add(0, 1.4, 0), center, 2.2, t * 1.6f,
                    BioFlipbookParticles.Atlas.PLASMA_FLAME, t, 0xffd166, alpha * 0.78f, true);
        } else if (cue.skill().startsWith("theban") || cue.skill().startsWith("shadow_") || cue.skill().startsWith("succubus")) {
            BioFlipbookParticles.billboard(buffers, pose, center.add(0, 1.2, 0), center, 2.3, t * 2.0f,
                    BioFlipbookParticles.Atlas.CRYSTAL_SHATTER, t, 0xc77dff, alpha * 0.78f, true);
        }
        if (cue.cue() == Payloads.Cue.BEAM && from.distanceToSqr(to) > 0.5) {
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.14, 0.42, 8, solid, 0x241d38, 0xffffff, t * 5f, alpha * 0.88f);
            BioFlipbookParticles.billboard(buffers, pose, to, to, 1.8, t * 2.2f,
                    BioFlipbookParticles.Atlas.STARDUST_GLOW, t, 0xffffff, alpha * 0.84f, true);
        }
        return true;
    }

    private static boolean drawVectorDeflectionField(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                                     Vec3 from, Vec3 to, float t, float alpha) {
        boolean choker = cue.skill().equals("choker_calculate");
        int solid = choker ? 0xff7b54 : 0x7ec8ff;
        int core = choker ? 0xffeedd : 0xeaf6ff;
        Vec3 center = from.add(0, 1.05, 0);
        // Diagonal vector calculation orbital rings + light refraction film around Accelerator
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, center, new Vec3(0.32, 1.0, 0.24),
                1.35, 1.72, 0.14, 24, t * 4.2f, solid, core, true, alpha * 0.86f);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, center, new Vec3(-0.34, 1.0, 0.18),
                1.15, 1.48, 0.11, 24, -t * 3.6f, solid, 0xffffff, false, alpha * 0.76f);
        BioFlipbookParticles.ring(buffers, pose, from.add(0, 0.15, 0), new Vec3(0, 1, 0),
                1.85 + t * 0.65, BioFlipbookParticles.Atlas.SACRED_SIGIL, t, t * 2.8f, solid, alpha * 0.72f, true);
        Vec3 side = new Vec3(1.25, 0, 0);
        BioCosmicShaders.quadRefraction(buffers, pose,
                center.subtract(side).add(0, -0.95, 0), center.add(side).add(0, -0.95, 0),
                center.add(side).add(0, 0.95, 0), center.subtract(side).add(0, 0.95, 0),
                0f, 0f, 1f, 1f, solid, alpha * 0.52f);
        BioFlipbookParticles.billboard(buffers, pose, center, center, 1.35, t * 2.0f,
                BioFlipbookParticles.Atlas.STARDUST_GLOW, t, core, alpha * 0.78f, true);
        return true;
    }

    private ApexGrandFx() {}
}
