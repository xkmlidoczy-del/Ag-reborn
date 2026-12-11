package cn.academy.biohum.client;

import cn.academy.biohum.Payloads;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Grand VFX 5.0 3D procedural choreography renderer for the remaining T3, T2, T1, and T0 characters
 * across the full 100-character / 121-phase roster.
 *
 * Every visual builds true 3D opaque-core + Dark-Sheath + optional HDR meshes via BioGrandMaterial,
 * SplineRibbonMesh, and GrandMeshKit—preserving clear geometric silhouettes even with glow OFF or Iris ON,
 * while strictly keeping T0/T1 everyday/support characters grounded in tools, medical/tactical equipment,
 * evacuation chevrons, and beneficiary aura feedback rather than combat-mage spellwork.
 */
public final class RosterGrandFx {

    public static boolean draw(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                               Vec3 from, Vec3 to, float t, float alpha) {
        // The family layer handles neutral cues. A release, interrupted cast or miss must not draw a finished field.
        switch (cue.cue()) {
            case WINDUP, RELEASE, CANCEL, WHIFF, RECOVER, ILLUSION -> { return false; }
            default -> {}
        }
        return switch (cue.skill()) {
            // 1. Mugino Meltdowner family (T3)
            case "meltdowner", "meltdowner_sweep", "meltdowner_scatter", "meltdowner_aim_relay", "wounded_beam" ->
                    drawMeltdowner(cue, buffers, pose, from, to, t, alpha);

            // 2. Shokuhou Misaki, Mitsuari Ayu & Measure Heart mental family (T3/T2)
            case "mental_stop", "mental_retreat", "mental_assist", "mental_memory",
                 "mental_stinger", "whistle_redirect", "heart_distance", "heart_scale_repel" ->
                    drawMental(cue, buffers, pose, from, to, t, alpha);

            // 3. Shirai Kuroko & Musujime Awaki spatial transfer (with Musujime trauma tremor on coordinate_self)
            case "teleport_self", "teleport_carry", "teleport_rescue", "coordinate_shift", "coordinate_self" ->
                    drawSpatial(cue, buffers, pose, from, to, t, alpha);

            // 4. Misaka Network, Sisters, Last Order, Worst, Takitsubo & Rensa AIM family
            case "sisters_arc", "sister_signal", "sister_plasma_interrupt", "network_alert",
                 "network_coordination", "network_shield_link", "worst_discharge", "worst_signal",
                 "aim_copy_discharge", "rensa_scan", "aim_track", "aim_reacquire", "aim_share",
                 "aim_shelter", "aim_reform" ->
                    drawNetworkAndAim(cue, buffers, pose, from, to, t, alpha);

            // 5. Sogiita Gunha, Kinuhata, Kuroyoru, Frenda & Kihara anti-esper science combat (T3/T2)
            case "amazing_punch", "guts_guard", "nitrogen_armor", "armor_counter",
                 "nitrogen_lance", "bomber_lance_vault", "toy_charge", "toy_recover",
                 "hound_feint", "hound_direct", "byouri_reach", "byouri_switch",
                 "enshuu_guidance", "pattern_read_parry", "ransuu_burst", "hallucination_clone_step",
                 "bercy_rune", "bercy_guard", "yuiitsu_protocol" ->
                    drawScienceCombat(cue, buffers, pose, from, to, t, alpha);

            // 6. T3/T2 Church, Dawn, Gremlin, Amakusa, New Light & British Royal magic arts
            case "johns_pen", "remote_pen_light", "sanctuary_feather_wall",
                 "archbishop_seal", "necessarius_hair_whip", "papal_blessing", "papal_sanctuary_repel",
                 "dawn_wand", "dawn_symbolic_shield", "dvergr_forge", "dainsleif_sheath_shock",
                 "flame_sword", "fire_sever", "rune_summon", "rune_relay", "rune_fire_screen",
                 "lotus_wand", "lotus_vault_strike", "wheel_relay", "wheel_barricade_slam",
                 "coin_ladder", "coin_bag_cushion", "exorcism_tether", "krest_saw_cleave",
                 "russian_ward", "fairytale_mirror_ward", "steel_glove", "new_light_screen",
                 "flight_gear_step", "steel_wing_dive", "rimea_intelligence", "royal_decoy_dispatch",
                 "royal_shelter", "mercy_teleport_escape", "royal_standard", "royal_knights",
                 "amakusa_guard", "amakusa_spear", "amakusa_formation", "amakusa_lance_cover", "itsuwa_guard" ->
                    drawChurchAndCabal(cue, buffers, pose, from, to, t, alpha);

            // 7. T1 & T0 Everyday, Medical, Anti-Skill, Judgment, Advisers, Dorm & Family support
            case "frog_doctor_care", "defibrillator_shock", "network_triage", "network_triage_care",
                 "anti_skill_cover", "security_escort", "antiskill_flashbang",
                 "gunshot", "cover", "protect_takitsubo",
                 "judgment_report", "judgment_route", "temperature_preserve",
                 "daihasei_organize", "festival_route", "iron_forehead_guard",
                 "tactics", "understander_observe", "understander_dodge_cue",
                 "seria_briefing", "board_tactical_veto", "tabigake_survey", "flaw_expose_shot",
                 "orsola_reading", "church_sanctuary_hymn",
                 "deep_blood_seal", "cross_charm", "miko_purify_barrier",
                 "fremea_help", "fremea_leave", "aogami_tip", "delusion_decoy_toss",
                 "dorm_care", "cleaner_spin_trip", "souvenir_care", "occult_souvenir_charm",
                 "shiina_reassure", "gentle_scold_calm", "misuzu_encourage", "misuzu_find", "camera_flash_blind",
                 "maria_counter", "maria_intercept" ->
                    drawEverydaySupport(cue, buffers, pose, from, to, t, alpha);

            default -> false;
        };
    }

    private static boolean drawMeltdowner(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                          Vec3 from, Vec3 to, float t, float alpha) {
        float stepT = BioGrandMaterial.stepFrame(t * 20.0f, 15.0f) / 20.0f;
        boolean wounded = cue.skill().equals("wounded_beam");
        int solid = wounded ? 0x9ef542 : 0x4df57a;
        int sheath = wounded ? 0x2d5e10 : 0x11592b;
        int core = 0xf2ffe6;

        if (cue.cue() == Payloads.Cue.BEAM) {
            double dist = from.distanceTo(to);
            if (dist < 0.08) return true;
            Vec3 dir = to.subtract(from).scale(1.0 / dist);
            Vec3 u = GrandMeshKit.orthoA(dir);
            Vec3 w = dir.cross(u).normalize();
            Vec3 tip = from.lerp(to, Math.min(1.0f, t * 7.5f));

            // Razor-thin high-intensity electron-wave piercing core (keeps Mugino & target sharp!)
            GrandMeshKit.prismaticBeamTube(buffers, pose, from, tip,
                    0.062 * (1.0 - 0.42 * t), 0.19 * (1.0 - 0.36 * t), 8,
                    solid, sheath, core, stepT * 1.6f, alpha * 0.92f);
            // Grazing multi-tangent secondary electron filaments
            int tangents = cue.skill().equals("meltdowner_scatter") ? 3 : 2;
            for (int k = 0; k < tangents; k++) {
                double ang = k * (2.0 * Math.PI / tangents) + stepT * 5.0;
                Vec3 off = u.scale(Math.cos(ang) * 0.24).add(w.scale(Math.sin(ang) * 0.24));
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose,
                        List.of(from.add(off), from.lerp(tip, 0.5).subtract(off.scale(0.45)), tip),
                        0.032, 0.024, solid, sheath, core, alpha * 0.78f);
            }
            drawOrbitDiamonds(buffers, pose, from.add(dir.scale(0.35)), 0.38 + t * 0.22, 4, stepT * 9.0f, solid, core, alpha);
            BioFlipbookParticles.ring(buffers, pose, from.add(dir.scale(0.32)), dir,
                    0.55 + t * 0.55, BioFlipbookParticles.Atlas.SHOCK_RING, t, t * 2.5f, solid, alpha * 0.68f, true);
            BioFlipbookParticles.axialQuad(buffers, pose, from, tip, 0.22 * (1.0 - 0.35 * t),
                    BioFlipbookParticles.Atlas.CEL_ARC, t, core, alpha * 0.62f, true);
            return true;
        }
        if (cue.cue() == Payloads.Cue.IMPACT || cue.cue() == Payloads.Cue.WALL || cue.cue() == Payloads.Cue.TERRAIN) {
            Vec3 axis = from.distanceToSqr(to) > 1e-4 ? to.subtract(from).normalize() : new Vec3(0, 1, 0);
            GrandMeshKit.machShockCone(buffers, pose, to, axis.scale(-1.0),
                    1.25 + t * 1.75, 0.14, 1.05 + t * 0.95, 14, solid, sheath, core, alpha * 0.84f);
            drawOrbitDiamonds(buffers, pose, to, 0.48 + t * 0.85, 4, stepT * 7.0f, solid, core, alpha);
            BioFlipbookParticles.ring(buffers, pose, to, axis, 0.85 + t * 1.35,
                    BioFlipbookParticles.Atlas.SHOCK_RING, t, t * 2.0f, solid, alpha * 0.72f, true);
            BioFlipbookParticles.billboard(buffers, pose, to, Vec3.ZERO, 0.62 * (1.0 - 0.4 * t),
                    t * 2.2f, BioFlipbookParticles.Atlas.STARDUST_GLOW, t, core, alpha * 0.72f, true);
            return true;
        }
        return false;
    }

    private static boolean drawMental(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                      Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.cue() != Payloads.Cue.FIELD && cue.cue() != Payloads.Cue.IMPACT
                && cue.cue() != Payloads.Cue.BEAM && cue.cue() != Payloads.Cue.REFLECT) return false;
        float age = BioGrandMaterial.stepFrame(t * 24.0f, 15.0f);
        boolean mitsuari = cue.skill().equals("mental_stinger") || cue.skill().equals("whistle_redirect");
        boolean heart = cue.skill().startsWith("heart_");
        int solid = mitsuari ? 0x4b7bff : (heart ? 0xff8ab3 : 0xf5c542);
        int sheath = mitsuari ? 0x162d73 : (heart ? 0x6e2442 : 0x6b4f12);
        int core = mitsuari ? 0xebf2ff : (heart ? 0xfff2f6 : 0xffffe6);

        if (cue.cue() == Payloads.Cue.BEAM || cue.cue() == Payloads.Cue.REFLECT) {
            if (!mitsuari || from.distanceToSqr(to) <= .25) return false;
            // A thin acoustic wave rather than a lightning attack. Rims mark pressure fronts along the server line.
            Vec3 dir = to.subtract(from).normalize();
            for (int i = 0; i < 5; i++) {
                double u = (i + .36 + t * .78) / 6;
                double radius = .17 + .34 * u;
                GrandMeshKit.cosmicPlanetaryRing(buffers, pose, from.lerp(to, u), dir, radius * .80, radius, .035,
                        10, age * .05f, solid, core, false, alpha * .70f);
            }
            return true;
        }
        if (cue.cue() == Payloads.Cue.FIELD) {
            if (!mitsuari && !heart) {
                BioFlipbookParticles.ring(buffers, pose, to.add(0, 0.22, 0), new Vec3(0, 1, 0),
                        1.45 + t * 1.1, BioFlipbookParticles.Atlas.SACRED_SIGIL, t, t * 2.2f, solid, alpha * 0.68f, true);
                BioFlipbookParticles.billboard(buffers, pose, to.add(0, 1.3, 0), Vec3.ZERO, 1.15, t * 1.8f,
                        BioFlipbookParticles.Atlas.STARDUST_GLOW, t, core, alpha * 0.74f, true);
                return true;
            }
            return false;
        }
        double radius = (.36 + .52 * t) * (heart ? 1.2 : 1.0);
        Vec3 center = to.add(0, .85, 0);
        Vec3 normal = from.distanceToSqr(to) > .012 ? from.subtract(to).normalize() : new Vec3(0, 1, 0);
        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, center, normal, radius * .72, radius, .07,
                heart ? 8 : 14, age * .028f, solid, core, true, alpha * .84f);
        if (!mitsuari && !heart) {
            BioFlipbookParticles.ring(buffers, pose, center, new Vec3(0, 1, 0),
                    1.25 + t * 1.2, BioFlipbookParticles.Atlas.SACRED_SIGIL, t, t * 2.6f, solid, alpha * 0.72f, true);
        }
        drawOrbitDiamonds(buffers, pose, center, radius * .67, heart ? 2 : 4, age * .25, solid, core, alpha * .80f);
        BioFlipbookParticles.billboard(buffers, pose, center, Vec3.ZERO, Math.max(1.1, radius * 1.15), t * 1.4f,
                BioFlipbookParticles.Atlas.STARDUST_GLOW, t, core, alpha * 0.68f * (1.0f - t * 0.35f), true);
        return true;
    }

    private static boolean drawSpatial(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                       Vec3 from, Vec3 to, float t, float alpha) {
        boolean coordSelf = cue.skill().equals("coordinate_self") || cue.step() == 2;
        boolean coord = cue.skill().startsWith("coordinate");
        int solid = coordSelf ? 0xe84868 : (coord ? 0xe86cb8 : 0xf294d4);
        int sheath = coordSelf ? 0x5c1222 : 0x591e4b;
        int core = coordSelf ? 0xffe0e6 : 0xfff2fc;

        boolean distinctEndpoints = from.distanceToSqr(to) > 0.25;
        Vec3 travelDir = distinctEndpoints ? to.subtract(from).normalize() : new Vec3(0, 1, 0);
        if (cue.cue() != Payloads.Cue.MOVE) return false;
        if (!distinctEndpoints) return true;

        // MOVE endpoints already describe torso positions from the server.
        GrandMeshKit.machShockCone(buffers, pose, from, travelDir.scale(-1.0),
                0.65 * (1.0 - t * 0.55), 0.04, 0.58 * (1.0 - t * 0.55), 12,
                solid, sheath, core, alpha * 0.74f);
        double jitterX = coordSelf ? Math.sin(t * 47.0 + to.x * 5.0) * 0.19 : 0.0;
        double jitterZ = coordSelf ? Math.cos(t * 53.0 + to.z * 5.0) * 0.19 : 0.0;
        Vec3 arr = to.add(jitterX, 0, jitterZ);
        GrandMeshKit.machShockCone(buffers, pose, arr, travelDir,
                0.75 + t * 0.55, 0.68 * (0.45 + 0.55 * t), 0.06, 12,
                solid, sheath, core, alpha * 0.80f);

        var wire = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        double span = 0.78 + t * 0.42;
        for (int i = 0; i < 4; i++) {
            double ang = 0.785398 + i * Math.PI * 0.5 + (coordSelf ? (i % 2 == 0 ? 0.22 : -0.18) : t * 0.6);
            Vec3 p = arr.add(Math.cos(ang) * span, coordSelf && i == 1 ? 0.18 : 0.0, Math.sin(ang) * span);
            double h = 0.52 * (1.0 - t * 0.35);
            ContactFx.shard(wire, pose, p.add(0, -h, 0), p.add(0, h, 0), 0.028, solid, core, alpha);
        }
        if (!coord) {
            GrandMeshKit.cosmicPlanetaryRing(buffers, pose, arr.add(0, -0.62, 0), new Vec3(0, 1, 0),
                    0.58, 0.92 + t * 0.35, 0.09, 16, t * 3.0f, solid, core, false, alpha * 0.76f);
        }
        // Teleportation has two local gates. A continuous ribbon would falsely advertise a hittable corridor.
        Vec3 pull = travelDir.scale(.66 * (1 - t));
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(from.subtract(pull), from, from.add(0, .3, 0)),
                .075, .05, solid, sheath, core, alpha * .54f);
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(arr.subtract(pull), arr, arr.add(0, .3, 0)),
                .075, .05, solid, sheath, core, alpha * .54f);
        int shardRgb = coordSelf ? 0xff6b88 : solid;
        float shardAlpha = alpha * 0.58f * (1.0f - t * 0.45f);
        BioFlipbookParticles.billboard(buffers, pose, from, Vec3.ZERO, 0.52, t * 1.6f,
                BioFlipbookParticles.Atlas.CRYSTAL_SHATTER, t, shardRgb, shardAlpha, true);
        BioFlipbookParticles.billboard(buffers, pose, arr, Vec3.ZERO, 0.78, -t * 1.8f,
                BioFlipbookParticles.Atlas.CRYSTAL_SHATTER, t, shardRgb, shardAlpha, true);
        return true;
    }

    private static boolean drawNetworkAndAim(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                             Vec3 from, Vec3 to, float t, float alpha) {
        float age = BioGrandMaterial.stepFrame(t * 22.0f, 15.0f);
        boolean worst = cue.skill().startsWith("worst_");
        boolean aim = cue.skill().startsWith("aim_") || cue.skill().equals("rensa_scan");
        int solid = worst ? 0xa366ff : (aim ? 0x5ce6d8 : 0x5ccbff);
        int sheath = worst ? 0x341566 : (aim ? 0x145954 : 0x16466e);
        int core = 0xf2fcff;

        if (cue.skill().equals("network_shield_link") && cue.cue() == Payloads.Cue.FIELD) {
            double r = Math.max(4.0, cue.size() * (0.45 + 0.55 * Math.sqrt(Math.min(1.0, t * 2.2))));
            GrandMeshKit.wireCageDome(buffers, pose, to, r, 5, age * 0.12f, solid, core, alpha * 0.85f);
            GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, to, r, false, null, age, solid, sheath, core, alpha);
            return true;
        }
        if ((cue.cue() == Payloads.Cue.BEAM || cue.cue() == Payloads.Cue.REFLECT) && worst && from.distanceToSqr(to) > 0.09) {
            GrandMeshKit.fractalLightningTree(buffers, pose, from, to, worst ? 0.42 : 0.26,
                    cue.step() + 17, solid, sheath, core, age, alpha);
            drawOrbitDiamonds(buffers, pose, to, 0.55 + t * 0.35, 3, age * 0.3f, solid, core, alpha);
            return true;
        }
        return false;
    }

    private static boolean drawScienceCombat(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                             Vec3 from, Vec3 to, float t, float alpha) {
        float age = BioGrandMaterial.stepFrame(t * 22.0f, 15.0f);
        String id = cue.skill();
        Vec3 delta = to.subtract(from);
        Vec3 fwd = delta.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : delta.normalize();
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x).lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : new Vec3(-fwd.z, 0, fwd.x).normalize();

        // Sogiita Gunha: 7-color Guts shockwave cone & trench
        if (id.equals("amazing_punch") || id.equals("guts_guard")) {
            GrandMeshKit.machShockCone(buffers, pose, from, fwd,
                    Math.max(3.2, Math.min(14.0, delta.length())) * (0.5 + 0.5 * t),
                    0.35, 2.2 + t * 1.4, 16, 0xff9e42, 0x7a244b, 0xfff8dc, alpha);
            BioFlipbookParticles.ring(buffers, pose, from.add(fwd.scale(0.8 + t * 1.4)), fwd,
                    1.15 + t * 1.45, BioFlipbookParticles.Atlas.SHOCK_RING, t, t * 2.2f, 0xff9e42, alpha * 0.72f, true);
            BioFlipbookParticles.billboard(buffers, pose, from.add(0, -0.45, 0), Vec3.ZERO,
                    0.75 + t * 0.45, t * 0.8f, BioFlipbookParticles.Atlas.MIST_SPLASH, t, 0xd8dce0, alpha * 0.42f, false);
            return true;
        }

        // Kinuhata & Kuroyoru: compressed nitrogen armor / high-pressure cyan-black bomber lance
        if (id.startsWith("nitrogen_") || id.equals("armor_counter") || id.equals("bomber_lance_vault")) {
            int solid = id.equals("bomber_lance_vault") || id.equals("nitrogen_lance") ? 0x3ecae0 : 0xd4e8f7;
            int sheath = 0x16394a;
            int core = 0xf2fcff;
            if (from.distanceToSqr(to) > 0.36 && (id.contains("lance") || cue.cue() == Payloads.Cue.BEAM)) {
                GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.14, 0.42, 6, solid, sheath, core, age * 0.1f, alpha);
                GrandMeshKit.machShockCone(buffers, pose, from, fwd, 3.6 + t * 2.4, 0.28, 1.75 + t, 14, solid, sheath, core, alpha * 0.88f);
            } else {
                GrandMeshKit.wireCageDome(buffers, pose, to, Math.max(1.6, cue.size()), 4, age * 0.15f, solid, core, alpha * 0.85f);
            }
            BioFlipbookParticles.billboard(buffers, pose, to, Vec3.ZERO, 0.85 + t * 0.65, t * 1.1f,
                    BioFlipbookParticles.Atlas.MIST_SPLASH, t, 0xdff4ff, alpha * 0.44f * (1.0f - t * 0.45f), false);
            return true;
        }

        // Ransuu polychromatic neuro-hallucination prism mist
        if (id.equals("ransuu_burst") || id.equals("hallucination_clone_step")) {
            double r = Math.max(3.2, cue.size() * (0.5 + 0.5 * t));
            GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, to, r, false, null, age, 0xc978ff, 0x2e6b5e, 0xf9ebff, alpha);
            drawOrbitDiamonds(buffers, pose, to.add(0, 0.8, 0), r * 0.55, 6, age * 0.22f, 0x6bffd2, 0xffb3f5, alpha);
            return true;
        }

        // Kihara anti-esper timing / pattern-read trajectory arcs & Frenda ribbon blast
        int solid = id.startsWith("toy_") ? 0xffa64d : 0x64b5ff;
        int sheath = id.startsWith("toy_") ? 0x6e310c : 0x1b3f6b;
        int core = 0xf5fbff;
        var arc = SplineRibbonMesh.buildSwingArc(from.add(0, 0.2, 0), fwd, side, new Vec3(0, 1, 0),
                2.4 + t * 1.1, -1.25, 1.25, 9);
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, arc, 0.34 * (1.0 - t * 0.4), 0.12, solid, sheath, core, alpha);
        if (from.distanceToSqr(to) > 0.25) {
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(from, from.lerp(to, 0.5).add(0, 0.18, 0), to),
                    0.16, 0.08, solid, sheath, core, alpha * 0.85f);
        }
        return true;
    }

    private static boolean drawChurchAndCabal(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                              Vec3 from, Vec3 to, float t, float alpha) {
        float age = BioGrandMaterial.stepFrame(t * 22.0f, 15.0f);
        String id = cue.skill();
        Vec3 delta = to.subtract(from);
        Vec3 fwd = delta.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : delta.normalize();
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x).lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : new Vec3(-fwd.z, 0, fwd.x).normalize();

        // Index John's Pen / Remote Pen / Feather Sanctuary Wall
        if (id.equals("johns_pen") || id.equals("remote_pen_light") || id.equals("sanctuary_feather_wall")) {
            if (cue.cue() == Payloads.Cue.BEAM && from.distanceToSqr(to) > 0.25) {
                GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.16, 0.52, 8,
                        0xffd966, 0x6e4b12, 0xfffff0, age * 0.08f, alpha);
            }
            double r = Math.max(2.8, cue.size() * 0.85);
            drawOrbitDiamonds(buffers, pose, to.add(0, 0.9, 0), r * 0.55, 8, age * 0.18f, 0xffe07d, 0xffffff, alpha);
            GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, to, r, false, null, age, 0xffd966, 0x634814, 0xfffff2, alpha * 0.88f);
            return true;
        }

        // Laura Stuart golden rune-hair whip & Archbishop cross seal
        if (id.equals("necessarius_hair_whip") || id.equals("archbishop_seal")) {
            double sweepR = Math.max(4.2, Math.min(11.0, cue.size())) * (0.55 + 0.45 * t);
            var hairArc = SplineRibbonMesh.buildSwingArc(from.add(0, 0.35, 0), fwd, side, new Vec3(0, 1, 0),
                    sweepR, -1.35, 1.35, 11);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, hairArc, 0.48 * (1.0 - t * 0.35), 0.18,
                    0xf2bd54, 0x66440e, 0xfffbe8, alpha);
            GrandMeshKit.wireCageDome(buffers, pose, to, Math.max(2.5, sweepR * 0.55), 4, age * 0.12f, 0xf5ca69, 0xfffff0, alpha * 0.78f);
            return true;
        }

        // Matthai Reese Papal Grand Cross Dome & British Royal Shelters
        if (id.startsWith("papal_") || id.startsWith("royal_") || id.equals("mercy_teleport_escape") || id.equals("rimea_intelligence")) {
            int solid = id.startsWith("papal_") ? 0xffd56b : 0xd9e2ff;
            int sheath = id.startsWith("papal_") ? 0x6b4c12 : 0x283666;
            int core = 0xfffff5;
            double r = Math.max(4.5, cue.size() * (0.45 + 0.55 * Math.sqrt(Math.min(1.0, t * 2.2))));
            GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, to, r, true, null, age, solid, sheath, core, alpha);
            GrandMeshKit.wireCageDome(buffers, pose, to, r * 0.82, 4, age * 0.08f, solid, core, alpha * 0.72f);
            return true;
        }

        // Leivinia Birdway 4-Element Golden Dawn Prisms
        if (id.startsWith("dawn_")) {
            int[] elemColors = {0xff5c42, 0x5cd6ff, 0x4287ff, 0xf2c249};
            var solidBuf = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
            double r = Math.max(2.4, cue.size() * 0.45);
            for (int i = 0; i < 4; i++) {
                double ang = i * (Math.PI * 0.5) + age * 0.16;
                Vec3 p = to.add(Math.cos(ang) * r, 0.95 + 0.2 * Math.sin(age * 0.25 + i), Math.sin(ang) * r);
                int col = BioGrandMaterial.shadeAnalytical(Math.cos(ang), 0.7, Math.sin(ang), p, elemColors[i], 0xffffff, 2.0, 1.0f);
                TectonicRidgeRenderer.drawShadedBox(solidBuf, pose, p.x, p.y, p.z, 0.34, 0.52, 0.34, col, col, col);
            }
            if (from.distanceToSqr(to) > 0.36) {
                GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.12, 0.36, 6, 0xff9e54, 0x264b73, 0xfff8eb, age * 0.12f, alpha);
            }
            return true;
        }

        // Marian Slingeneyer Dvergr Forge & Dainsleif Spatial Freeze Shockwave
        if (id.equals("dvergr_forge") || id.equals("dainsleif_sheath_shock")) {
            double r = Math.max(4.5, cue.size() * (0.4 + 0.6 * t));
            GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, to, r, false, null, -age * 0.8f,
                    0xb87dff, 0x3b1866, 0xfff2c2, alpha);
            GrandMeshKit.wireCageDome(buffers, pose, to, r * 0.72, 5, -age * 0.14f, 0xffd278, 0xfaf2ff, alpha * 0.84f);
            BioFlipbookParticles.billboard(buffers, pose, to.add(0, 0.5, 0), Vec3.ZERO, 1.1 + t * 0.9,
                    -t * 1.3f, BioFlipbookParticles.Atlas.CRYSTAL_SHATTER, t, 0xd9b3ff, alpha * 0.52f, true);
            return true;
        }

        // Stiyl Magnus Innocentius Flame Sword & Rune Tether Pillars
        if (id.equals("flame_sword") || id.equals("fire_sever") || id.startsWith("rune_")) {
            if (from.distanceToSqr(to) > 0.25 && (id.equals("fire_sever") || cue.cue() == Payloads.Cue.BEAM)) {
                GrandMeshKit.prismaticBeamTube(buffers, pose, from, to, 0.13, 0.38, 6, 0xff6e2e, 0x6b1a08, 0xfff2cc, age * 0.15f, alpha);
            } else {
                GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, to, Math.max(2.2, cue.size()), false, null,
                        age, 0xff6e2e, 0x661a08, 0xfff0c2, alpha);
            }
            BioFlipbookParticles.billboard(buffers, pose, to.add(0, 0.4, 0), Vec3.ZERO, 0.72 + t * 0.45,
                    t * 1.1f, BioFlipbookParticles.Atlas.PLASMA_FLAME, t, 0xff6e2e, alpha * 0.58f, true);
            return true;
        }

        // Agnese / Lucia / Angelene / Sasha / Vasilisa / New Light / Amakusa weapon & ward arts
        int solid = id.startsWith("lotus_") || id.startsWith("krest_") || id.startsWith("exorcism_") ? 0xe8544d
                : (id.startsWith("russian_") || id.startsWith("fairytale_") || id.startsWith("coin_") ? 0x6ef0cf
                : (id.startsWith("steel_") || id.startsWith("flight_") || id.startsWith("new_light") ? 0x7ac7ff : 0xe6b35a));
        int sheath = 0x3d2418;
        int core = 0xfff8eb;

        if (id.startsWith("wheel_")) {
            // Lucia's 3D giant spoked Catherine wheel + nail burst
            GrandMeshKit.wireCageDome(buffers, pose, to.add(0, 0.9, 0), Math.max(2.2, cue.size() * 0.45), 6,
                    age * 0.28f, 0xd99b4e, 0xfff8eb, alpha);
        } else if (id.equals("lotus_vault_strike") || id.equals("fairytale_mirror_ward")) {
            Vec3 end = from.distanceToSqr(to) > 1.0 ? to : from.add(fwd.scale(8.5));
            GrandMeshKit.canyonSlashTrench(buffers, pose, from, end, 0.65, 1.75 * (1.0 - t * 0.3),
                    0x544a46, solid, core, t, alpha);
        } else {
            var swing = SplineRibbonMesh.buildSwingArc(from.add(0, 0.25, 0), fwd, side, new Vec3(0, 1, 0),
                    Math.max(2.8, Math.min(7.5, cue.size())), -1.25, 1.25, 9);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, swing, 0.38 * (1.0 - t * 0.35), 0.14, solid, sheath, core, alpha);
        }
        return true;
    }

    private static boolean drawEverydaySupport(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                               Vec3 from, Vec3 to, float t, float alpha) {
        float age = BioGrandMaterial.stepFrame(t * 22.0f, 15.0f);
        String id = cue.skill();

        // A patient highlight is local. Only the actual defibrillator field has a team perimeter.
        if (id.equals("frog_doctor_care") || id.equals("defibrillator_shock") || id.startsWith("network_triage")) {
            if (cue.cue() != Payloads.Cue.IMPACT && cue.cue() != Payloads.Cue.FIELD) return false;
            Vec3 across = GrandMeshKit.orthoA(from.distanceToSqr(to) > .013 ? to.subtract(from).normalize() : new Vec3(0, 0, 1));
            if (Math.abs(across.y) > .1) across = new Vec3(1, 0, 0);
            Vec3 readout = to.add(0, cue.cue() == Payloads.Cue.FIELD ? .32 : .14, 0);
            List<Vec3> pulse = List.of(readout.subtract(across.scale(.51)), readout.subtract(across.scale(.26)),
                    readout.subtract(across.scale(.13)).add(0, .16, 0), readout.add(0, -.12, 0),
                    readout.add(across.scale(.15)).add(0, .28, 0), readout.add(across.scale(.26)),
                    readout.add(across.scale(.51)));
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, pulse, .034, .025,
                    0x55d6a5, 0x194d3c, 0xd9fae9, alpha * .83f);
            if (id.equals("defibrillator_shock") && cue.cue() == Payloads.Cue.FIELD) {
                GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, to, cue.size(), false, null, age,
                        0x2ed48f, 0x125438, 0xd7f7e8, alpha * .60f);
            }
            BioFlipbookParticles.billboard(buffers, pose, readout, Vec3.ZERO, 0.38, t * 0.8f,
                    BioFlipbookParticles.Atlas.STARDUST_GLOW, t, 0xaef7d8, alpha * 0.40f * (1.0f - t * 0.4f), true);
            return true;
        }

        // 2. Yomikawa Anti-Skill & Hamazura Skill-Out tactical cover / flashbang / gunshot
        if (id.equals("anti_skill_cover") || id.equals("security_escort") || id.equals("antiskill_flashbang")
                || id.equals("gunshot") || id.equals("cover") || id.equals("protect_takitsubo")) {
            int solid = id.equals("gunshot") ? 0xffbd59 : 0x4da3ff;
            int sheath = id.equals("gunshot") ? 0x6b3d0e : 0x163b6e;
            int core = 0xf5faff;
            if (id.equals("gunshot") && cue.cue() == Payloads.Cue.BEAM && from.distanceToSqr(to) > 0.25) {
                Vec3 dir = to.subtract(from).normalize();
                GrandMeshKit.machShockCone(buffers, pose, from, dir, 1.4, 0.08, 0.48 + t * 0.35, 10, solid, sheath, core, alpha);
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(from, from.lerp(to, Math.min(1.0, t * 6.0))),
                        0.065, 0.045, solid, sheath, core, alpha);
                return true;
            }
            if (id.equals("antiskill_flashbang") && cue.cue() == Payloads.Cue.IMPACT) {
                GrandMeshKit.machShockCone(buffers, pose, to.add(0, 0.2, 0), new Vec3(0, 1, 0),
                        2.2 + t * 2.0, 0.35, Math.max(3.5, cue.size() * 0.75), 16, 0x8cc4ff, 0x1d477a, 0xffffff, alpha);
                return true;
            }
            if (cue.cue() != Payloads.Cue.FIELD || id.equals("gunshot")) return false;
            GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, to, cue.size(), false,
                    from.distanceToSqr(to) > 1.5 ? to : null, age, solid, sheath, core, alpha);
            return true;
        }

        // 3. Uiharu Judgment holographic survey & Fukiyose Daihasei command line
        if (id.startsWith("judgment_") || id.equals("temperature_preserve")
                || id.equals("daihasei_organize") || id.equals("festival_route") || id.equals("iron_forehead_guard")) {
            if (cue.cue() != Payloads.Cue.FIELD && cue.cue() != Payloads.Cue.MOVE) return false;
            boolean uiharu = id.startsWith("judgment_") || id.equals("temperature_preserve");
            int solid = uiharu ? 0x5ce085 : 0xf27d66;
            int sheath = uiharu ? 0x17572c : 0x63261b;
            int core = uiharu ? 0xeafff0 : 0xfff2ee;
            Vec3 routeTo = id.endsWith("_route") && from.distanceToSqr(to) > 1.0 ? to : null;
            GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, routeTo != null ? from : to,
                    Math.max(3.2, cue.size()), false, routeTo, age, solid, sheath, core, alpha);
            return true;
        }

        // 4. Maika spinning robotic vacuum cleaner disc + warm bento supply aura
        if (id.equals("cleaner_spin_trip") && cue.cue() == Payloads.Cue.FIELD) {
            var solidBuf = buffers.getBuffer(BioGrandMaterial.IRIS_SOLID_SCULPT);
            double orbitR = 1.65 + t * 1.4;
            for (int k = 0; k < 2; k++) {
                double ang = age * 0.42 + k * Math.PI;
                Vec3 bot = to.add(Math.cos(ang) * orbitR, 0.14, Math.sin(ang) * orbitR);
                int cTop = BioGrandMaterial.shadeAnalytical(0, 1, 0, bot, 0xd8e2eb, 0xffffff, 2.0, 1.0f);
                int cSide = BioGrandMaterial.shadeAnalytical(1, 0.2, 0, bot, 0xff9e54, 0xffe0b3, 1.8, 1.0f);
                TectonicRidgeRenderer.drawShadedBox(solidBuf, pose, bot.x, bot.y, bot.z, 0.36, 0.10, 0.36, cTop, cSide, cSide);
            }
            GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, to, Math.max(3.2, cue.size() * 0.8),
                    false, null, age * 1.4f, 0xffb66e, 0x5e3b16, 0xfff9eb, alpha);
            return true;
        }

        // 5. Misuzu camera flash frustum & Aogami neon smoke decoy
        if (id.equals("camera_flash_blind") && cue.cue() == Payloads.Cue.BEAM
                || id.equals("delusion_decoy_toss") && cue.cue() == Payloads.Cue.FIELD) {
            boolean flash = id.equals("camera_flash_blind");
            int solid = flash ? 0xffd97d : 0x58d4ff;
            int sheath = flash ? 0x6b5214 : 0x4d1d66;
            int core = 0xffffff;
            Vec3 axis = from.distanceToSqr(to) > 0.09 ? to.subtract(from).normalize() : new Vec3(0, 1, 0);
            GrandMeshKit.machShockCone(buffers, pose, flash ? from : to, axis,
                    flash ? 4.8 : (2.2 + t * 1.8), 0.22, flash ? 2.6 : 2.1, 14, solid, sheath, core, alpha);
            if (flash) {
                BioFlipbookParticles.billboard(buffers, pose, from.add(axis.scale(0.35)), Vec3.ZERO, 0.65, t * 1.2f,
                        BioFlipbookParticles.Atlas.STARDUST_GLOW, t, 0xfff6d6, alpha * 0.62f * (1.0f - t * 0.45f), true);
            }
            return true;
        }

        return false;
    }

    private static void drawOrbitDiamonds(MultiBufferSource buffers, PoseStack.Pose pose, Vec3 center,
                                          double radius, int count, double phase, int baseRgb, int coreRgb, float alpha) {
        VertexConsumer solid = buffers.getBuffer(BioGrandMaterial.DARK_SHEATH);
        for (int i = 0; i < count; i++) {
            double ang = (i * 2.0 * Math.PI) / count + phase;
            Vec3 p = center.add(Math.cos(ang) * radius, 0.16 * Math.sin(phase * 1.7 + i), Math.sin(ang) * radius);
            Vec3 a = new Vec3(Math.cos(ang), 0, Math.sin(ang)).scale(.105);
            Vec3 b = new Vec3(-a.z, 0, a.x).scale(.70);
            Vec3 top = p.add(0, .19, 0), bottom = p.add(0, -.19, 0);
            Vec3[] edges = {p.add(a), p.add(b), p.subtract(a), p.subtract(b)};
            for (int face = 0; face < 4; face++) {
                Vec3 left = edges[face], right = edges[(face + 1) % 4];
                Vec3 normal = right.subtract(top).cross(left.subtract(top)).normalize();
                int upper = BioGrandMaterial.shadeAnalytical(normal.x, normal.y, normal.z, p, baseRgb, coreRgb, 2.1, alpha);
                int lower = BioGrandMaterial.shadeAnalytical(normal.x, -normal.y, normal.z, p, baseRgb, coreRgb, 2.1, alpha * .78f);
                GrandMeshKit.quad(solid, pose, top, left, right, right, upper);
                GrandMeshKit.quad(solid, pose, bottom, right, left, left, lower);
            }
        }
    }

    private RosterGrandFx() {}
}
