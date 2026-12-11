package cn.academy.biohum.client;

import cn.academy.biohum.CastMotion;
import cn.academy.biohum.HumNpc;
import cn.academy.biohum.Payloads;
import cn.academy.biohum.Skills;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

/**
 * Grand VFX 6.1 bespoke skill-shape & live bone-trajectory renderer for the P3 cross-tier prototypes:
 * 1. Komoe Tsukuyomi (T0): Opening 3D white-and-red First-Aid Medical Kit at hand + extending care ribbon
 *    to beneficiary + unobstructed beneficiary recovery badge & classroom chalkboard easel.
 * 2. Ruiko Saten (T0): Terrain-contour-following walkable route chevrons + pointing beacon, and live
 *    hand-tracked 3D brushed-aluminum baseball bat shaft & swing trajectory with crisp contact deflection.
 * 3. Mikoto Misaka (T3/T4): Live right-hand/coin muzzle-anchored Railgun & forearm Lorentz charge arcs,
 *    surface-normal-aligned impact discharges, live hand-rooted iron-sand whip cleave, and EM rail dash.
 * 4. Kaori Kanzaki (T4 Saint): Live left-hip scabbard & Seven-Sky-Seven-Slashes (`七天七刀`) blade-tracked
 *    iaido Yuisen arc, 7 discrete tangential steel wires keeping target visible, and traversable wire dome.
 */
public final class PrototypeGrandFx {

    public static boolean draw(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                               Vec3 from, Vec3 to, float t, float alpha) {
        return switch (cue.skill()) {
            case "komoe_first_aid", "komoe_lesson", "komoe_chalk_guard" ->
                    drawKomoe(cue, buffers, pose, from, to, t, alpha);
            case "saten_route", "bat_home_run_deflect" ->
                    drawSaten(cue, buffers, pose, from, to, t, alpha);
            case "railgun", "electric_shock", "iron_sand_whip_sweep", "electro_magnetic_dash" ->
                    drawMikoto(cue, buffers, pose, from, to, t, alpha);
            case "seven_flash", "nana_wire_dome", "yuisen", "saint_intercept" ->
                    drawKanzaki(cue, buffers, pose, from, to, t, alpha);
            default -> false;
        };
    }

    // ===================== LIVE ENTITY & TERRAIN RESOLVERS =====================

    private static HumNpc findNpc(UUID id) {
        var mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || id == null) return null;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (e instanceof HumNpc npc && id.equals(npc.getUUID())) return npc;
        }
        return null;
    }

    private static Entity findEntity(UUID id) {
        var mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || id == null) return null;
        for (Entity e : mc.level.entitiesForRendering()) {
            if (id.equals(e.getUUID())) return e;
        }
        return null;
    }

    private static Vec3 cameraWorld(Payloads.SkillCue cue, Vec3 fromCamRel) {
        return cue.from().subtract(fromCamRel);
    }

    private static Vec3 liveHandCamRel(Payloads.SkillCue cue, Vec3 fallbackFromCamRel, boolean rightHand) {
        HumNpc npc = findNpc(cue.actor());
        if (npc == null) return fallbackFromCamRel;
        Skills.Skill skill = Skills.get(cue.skill());
        Vec3 cam = cameraWorld(cue, fallbackFromCamRel);
        float yaw = skill != null && skill.id().equals(npc.technique()) ? npc.castYaw() : npc.yBodyRot;
        float ticks = skill != null && skill.id().equals(npc.technique())
                ? npc.motionTick(npc.signatureAge()) : (skill != null ? skill.windup() : 6f);
        return CastMotion.handWorld(npc, skill, ticks, rightHand, yaw).subtract(cam);
    }

    private static Vec3 sampleSurfaceNormal(ClientLevel level, Vec3 worldFrom, Vec3 worldHit) {
        Vec3 ray = worldHit.subtract(worldFrom);
        Vec3 fallback = ray.lengthSqr() > 1e-4 ? ray.normalize().scale(-1.0) : new Vec3(0, 1, 0);
        if (level == null) return fallback;
        BlockPos hitPos = BlockPos.containing(worldHit.add(ray.lengthSqr() > 1e-4 ? ray.normalize().scale(0.15) : Vec3.ZERO));
        if (!level.getBlockState(hitPos).isAir()) {
            // Determine dominant face axis between hit block center and worldHit
            Vec3 diff = worldHit.subtract(Vec3.atCenterOf(hitPos));
            double ax = Math.abs(diff.x), ay = Math.abs(diff.y), az = Math.abs(diff.z);
            if (ay >= ax && ay >= az) return new Vec3(0, diff.y >= 0 ? 1 : -1, 0);
            if (ax >= az) return new Vec3(diff.x >= 0 ? 1 : -1, 0, 0);
            return new Vec3(0, 0, diff.z >= 0 ? 1 : -1);
        }
        return fallback;
    }

    // ===================== 1. KOMOE TSUKUYOMI (T0) =====================

    private static boolean drawKomoe(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                     Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.skill().equals("komoe_first_aid")) {
            if (cue.cue() == Payloads.Cue.IMPACT && cue.subject() != null) {
                Entity beneficiary = findEntity(cue.subject());
                Vec3 foot = beneficiary == null ? from : beneficiary.position().subtract(cameraWorld(cue, from));
                Vec3 badge = beneficiary == null ? to : foot.add(0, beneficiary.getBbHeight() + 0.13, 0);
                GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, foot, 0.45 + 0.41 * t, false, null,
                        t * 18f, 0x2ebf7e, 0x165b3f, 0xb5ffdd, alpha * 0.68f);
                GrandMeshKit.medicalCrossBadge3D(buffers, pose, badge.add(0, t * 0.23, 0),
                        .16+.05*Mth.sin(t*Mth.PI), .048, 0x2ed48f, 0xe8fff5);
            }
            return true;
        }
        if (cue.cue() != Payloads.Cue.FIELD && cue.cue() != Payloads.Cue.IMPACT && cue.cue() != Payloads.Cue.RELEASE) {
            return false;
        }
        float age = BioGrandMaterial.stepFrame(t * 28.0f, 15.0f);
        Vec3 cam = cameraWorld(cue, from);
        HumNpc caster = findNpc(cue.actor());
        Vec3 handPos = liveHandCamRel(cue, from, true);
        Vec3 casterFwd = caster != null
                ? Vec3.directionFromRotation(0, caster.yBodyRot)
                : (to.distanceToSqr(from) > 0.04 ? to.subtract(from).multiply(1, 0, 1).normalize() : new Vec3(0, 0, 1));
        Vec3 casterRight = new Vec3(-casterFwd.z, 0, casterFwd.x).normalize();

        if (cue.skill().equals("komoe_lesson")) {
            // Classroom 3D Chalkboard Easel beside Komoe + low golden heuristic classroom ring
            Vec3 boardPos = (caster != null ? caster.position().subtract(cam) : to)
                    .add(casterRight.scale(-0.95)).add(casterFwd.scale(0.45)).add(0, 0.92, 0);
            GrandMeshKit.chalkboardEasel3D(buffers, pose, boardPos, casterFwd, alpha);
            double rad = Math.max(3.8, cue.size() * (0.45 + 0.55 * Math.sqrt(Mth.clamp(t * 2.2, 0.0, 1.0))));
            GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, to, rad, false, null,
                    age, 0xd9a84e, 0x5c4318, 0xfff0b8, alpha * 0.78f);
            return true;
        }

        // komoe_chalk_guard: Chalk-dust protective arc swept from Komoe's hand + low chalk ward ring
        var chalkArc = SplineRibbonMesh.buildSwingArc(handPos, casterFwd, casterRight, new Vec3(0, 1, 0),
                1.85 + t * 0.9, -1.1, 1.1, 8);
        SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, chalkArc, 0.22 * (1.0 - t * 0.35), 0.08,
                0xfff2cc, 0x2b6e57, 0xd8fff0, alpha * 0.85f);
        double guardR = Math.max(3.5, cue.size() * 0.75);
        GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, to, guardR, false, null,
                age, 0x4cd6a0, 0x1d6b52, 0xd8fff0, alpha * 0.76f);
        return true;
    }

    // ===================== 2. RUIKO SATEN (T0) =====================

    private static boolean drawSaten(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                     Vec3 from, Vec3 to, float t, float alpha) {
        float age = BioGrandMaterial.stepFrame(t * 24.0f, 15.0f);
        Vec3 cam = cameraWorld(cue, from);

        if (cue.skill().equals("saten_route")) {
            if (cue.cue() != Payloads.Cue.MOVE) return false;
            if (cue.step() != 0) {
                GrandMeshKit.drawGroundRouteChevrons(buffers, pose, List.of(from, to), age,
                        0x3ec8e8, 0xc9f8ff, alpha);
                return true;
            }
            Vec3 hand = liveHandCamRel(cue, from, true);
            Vec3 routeVec = to.subtract(from);
            Vec3 routeDir = routeVec.multiply(1, 0, 1).normalize();
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose,
                    List.of(hand, hand.add(routeDir.scale(0.85)).add(0, -0.06, 0)),
                    0.09, 0.05, 0x62d8f5, 0x174d63, 0xeaffff, alpha * 0.90f);
            return true;
        }

        // bat_home_run_deflect: Live hand & 3D brushed-aluminum baseball bat swing trajectory!
        HumNpc saten = findNpc(cue.actor());
        Skills.Skill skill = Skills.get(cue.skill());
        Vec3 delta = to.subtract(from);
        Vec3 fwd = delta.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : delta.multiply(1, 0, 1).normalize();
        if (fwd.lengthSqr() < 1e-4) fwd = new Vec3(0, 0, 1);
        Vec3 side = new Vec3(-fwd.z, 0, fwd.x).normalize();
        Vec3 up = new Vec3(0, 1, 0);

        if (cue.cue() == Payloads.Cue.RELEASE || cue.cue() == Payloads.Cue.BEAM || cue.cue() == Payloads.Cue.PARRY) {
            if (saten != null && skill != null) {
                float yaw = skill.id().equals(saten.technique()) ? saten.castYaw() : saten.yBodyRot;
                float baseTick = skill.id().equals(saten.technique())
                        ? saten.signatureAge()
                        : Mth.lerp(t, Math.max(0f, skill.windup() - 2f), skill.windup() + 4f);
                // Sample live bat grip & bat barrel tip across the actual swing frames!
                Vec3 gripNow = CastMotion.handWorld(saten, skill, baseTick, true, yaw).subtract(cam);
                Vec3 tipNow = CastMotion.weaponTipWorld(saten, skill, baseTick, true, 16.5f, yaw).subtract(cam);

                // Render physical 3D brushed-aluminum bat shaft in Saten's hands
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose,
                        List.of(gripNow, gripNow.lerp(tipNow, 0.45), tipNow),
                        0.085, 0.085, 0xdce6f0, 0x3d5166, 0xffffff, Math.min(1.0f, alpha * 1.15f));

                // Sample 7 historical frames along Saten's real bat swing arc (no fake floating cone!)
                var batTrail = new ArrayList<Vec3>(7);
                for (int k = 0; k < 7; k++) {
                    float sampleTick = Math.max(0f, baseTick - 3.6f + k * 0.6f);
                    batTrail.add(CastMotion.weaponTipWorld(saten, skill, sampleTick, true, 16.5f, yaw).subtract(cam));
                }
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, batTrail,
                        0.32 * (1.0 - t * 0.45), 0.10, 0xcfdbe6, 0x2f5373, 0xeaffff, alpha * 0.88f);
            } else {
                var arcPts = SplineRibbonMesh.buildSwingArc(from.add(0, 0.12, 0), fwd, side, up, 2.15, -1.25, 1.25, 8);
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, arcPts,
                        0.34 * (1.0 - t * 0.45), 0.11, 0xcfdbe6, 0x2f5373, 0xeaffff, alpha * 0.88f);
            }
            return true;
        }

        if (cue.cue() == Payloads.Cue.IMPACT || cue.cue() == Payloads.Cue.REFLECT) {
            // Single crisp directional home-run contact shock ring + ricochet streak (no double-flash!)
            Vec3 hitDir = to.subtract(from).lengthSqr() < 1e-4 ? fwd : to.subtract(from).normalize();
            GrandMeshKit.machShockCone(buffers, pose, from, hitDir,
                    1.65 + t * 2.1, 0.16, 1.05 + t * 0.65, 14,
                    0xffe299, 0x5c3e14, 0xffffe6, alpha * 0.84f);
            if (cue.cue() == Payloads.Cue.REFLECT && from.distanceToSqr(to) > 0.25) {
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(from, from.lerp(to, Math.min(1.0, t * 3.5))),
                        0.12, 0.08, 0xffd166, 0x6e4715, 0xffffff, alpha * 0.90f);
            }
            return true;
        }
        return false;
    }

    // ===================== 3. MIKOTO MISAKA (T3 / T4) =====================

    private static boolean drawMikoto(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                      Vec3 from, Vec3 to, float t, float alpha) {
        float stepT = BioGrandMaterial.stepFrame(t * 20.0f, 15.0f) / 20.0f;
        var mc = Minecraft.getInstance();
        ClientLevel level = mc != null ? mc.level : null;

        if (cue.skill().equals("railgun")) {
            boolean highOutput = cue.tier() >= 4;
            double envelope = highOutput ? 1.0 : .62;
            switch (cue.cue()) {
                case WINDUP -> {
                    HumNpc npc = findNpc(cue.actor());
                    Skills.Skill skill = Skills.get(cue.skill());
                    if (npc == null || skill == null || !cue.skill().equals(npc.casting())
                            || npc.techniqueStarted() != cue.started() || npc.abortAge() >= 0) return true;
                    long castAge = npc.signatureAge();
                    if (castAge >= npc.castWindup()) return true;
                    float frame = npc.motionTick(castAge);
                    float charge = Mth.clamp(frame / skill.windup(), 0f, 1f);
                    Vec3 hand = CastMotion.handWorld(npc, skill, frame, true,
                            npc.castYaw()).subtract(cameraWorld(cue, from));
                    Vec3 forward = Vec3.directionFromRotation(npc.castPitch(), npc.castYaw());
                    Vec3 arm = hand.subtract(forward.scale((.30 + charge * .25) * npc.phaseScale())).add(0, -.06, 0);
                    GrandMeshKit.fractalLightningTree(buffers, pose, arm, hand.add(forward.scale(.22)),
                            .066 + charge * .075, 73, 0x7ec8ff, 0x18437a, 0xf2fbff, charge * 15f, .56f);
                    if (highOutput) {
                        GrandMeshKit.railgunFocusCoils(buffers, pose, hand, forward, npc.phaseScale(), charge, castAge);
                        BioFlipbookParticles.ring(buffers, pose, hand.add(forward.scale(0.35)), forward,
                                (0.7 + charge * 0.9) * npc.phaseScale(), BioFlipbookParticles.Atlas.CEL_ARC,
                                charge, castAge * 0.18f, 0x8ad4ff, 0.72f * charge, true);
                    }
                    return true;
                }
                case BEAM -> {
                    double dist = from.distanceTo(to);
                    if (dist < 0.15) return true;
                    Vec3 dir = to.subtract(from).scale(1.0 / dist);

                    double coreR = 0.165 * (1.0 - 0.36 * t) * envelope;
                    double jacketR = 0.54 * (1.0 - 0.32 * t) * envelope;
                    GrandMeshKit.prismaticBeamTube(buffers, pose, from, to,
                            coreR, jacketR, 12, 0xffb347, 0x8f3908, 0xfff8dc, stepT, alpha * 0.94f);
                    BioFlipbookParticles.billboard(buffers, pose, from.add(dir.scale(0.35)), from,
                            (1.1 + 0.6 * t) * envelope, t * 2.2f, BioFlipbookParticles.Atlas.PLASMA_FLAME, t,
                            0xffae42, alpha * 0.85f, true);
                    BioFlipbookParticles.billboard(buffers, pose, from.add(dir.scale(0.35)), from,
                            1.25 * envelope, -t * 1.6f, BioFlipbookParticles.Atlas.STARDUST_GLOW, t,
                            0xfff5d6, alpha * 0.88f, true);
                    BioFlipbookParticles.ring(buffers, pose, from.add(dir.scale(0.45)), dir,
                            (0.95 + t * 1.6) * envelope, BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f,
                            0xffc266, alpha * 0.82f, true);

                    if (highOutput) {
                        GrandMeshKit.railgunWakeFins(buffers, pose, from, dir, dist, t, alpha);
                        // V6: High-frequency cel-arc streaks & heat-haze true refraction sheath along beam
                        Vec3 perp = GrandMeshKit.orthoA(dir).scale(0.55);
                        BioCosmicShaders.quadRefraction(buffers, pose,
                                from.subtract(perp), from.add(perp),
                                to.add(perp), to.subtract(perp),
                                0f, 0f, 1f, 1f, 0x8cd3ff, alpha * 0.62f);
                        BioFlipbookParticles.axialQuad(buffers, pose, from, to, 0.62,
                                BioFlipbookParticles.Atlas.CEL_ARC, (t * 2.2f) % 1.0f, 0x7ec8ff, alpha * 0.85f, true);
                    }
                    int coneCount = highOutput ? Math.min(6, Math.max(2, (int) (dist / 12.0))) : 1;
                    for (int i = 0; i < coneCount; i++) {
                        double station = 2.2 + i * (Math.min(dist, 66.0) / coneCount) + t * 3.2;
                        if (station >= dist) break;
                        Vec3 apex = from.add(dir.scale(station));
                        GrandMeshKit.machShockCone(buffers, pose, apex, dir.scale(-1.0),
                                (1.85 + i * 0.22) * envelope, (0.22 + i * 0.03) * envelope, (1.12 + i * 0.15 + t * 0.72) * envelope, 16,
                                0xffc875, 0x265c9e, 0xfff4cc, alpha * (0.76f - i * 0.06f));
                    }
                    return true;
                }
                case IMPACT, WALL, TERRAIN -> {
                    // Surface-normal-aligned directional impact shock & tangent discharge arcs!
                    Vec3 supplied = cue.to().subtract(cue.from());
                    Vec3 surfNormal = (cue.cue() == Payloads.Cue.WALL || cue.cue() == Payloads.Cue.TERRAIN)
                            && supplied.lengthSqr() > .001 && supplied.lengthSqr() < .04
                            ? supplied.normalize() : sampleSurfaceNormal(level, cue.from(), cue.to());
                    Vec3 tA = GrandMeshKit.orthoA(surfNormal);
                    Vec3 tB = surfNormal.cross(tA).normalize();
                    GrandMeshKit.machShockCone(buffers, pose, to, surfNormal,
                            (1.45 + t * 2.1) * envelope, 0.20, (1.45 + t * 1.25) * envelope, 16,
                            0xff9a3c, 0x6b2206, 0xfff5d6, alpha * 0.85f);
                    int branches = highOutput ? 4 : 2;
                    for (int k = 0; k < branches; k++) {
                        double ang = k * Math.PI * 2.0 / branches + stepT * 2.2;
                        Vec3 tangent = tA.scale(Math.cos(ang)).add(tB.scale(Math.sin(ang)));
                        Vec3 sparkEnd = to.add(tangent.scale((1.6 + t * 1.9) * envelope)).add(surfNormal.scale(0.35 + (k % 2) * 0.35));
                        GrandMeshKit.fractalLightningTree(buffers, pose, to.add(surfNormal.scale(0.08)), sparkEnd,
                                0.22, k * 19, 0xffb85c, 0x6e2c08, 0xffffff, stepT * 12.0f, alpha * 0.80f);
                    }
                    BioFlipbookParticles.ring(buffers, pose, to.add(surfNormal.scale(0.10)), surfNormal,
                            (1.4 + t * 3.4) * envelope, BioFlipbookParticles.Atlas.SHOCK_RING, t, 0f,
                            0xffa94d, alpha * 0.88f, true);
                    BioFlipbookParticles.billboard(buffers, pose, to.add(surfNormal.scale(0.45)), to,
                            1.5 * envelope, t * 3.0f, BioFlipbookParticles.Atlas.CEL_ARC, (t * 1.8f) % 1.0f,
                            0x99d9ff, alpha * 0.82f, true);
                    return true;
                }
                case RELEASE -> {
                    Vec3 dir = ContactFx.direction(from, to);
                    GrandMeshKit.machShockCone(buffers, pose, from.add(dir.scale(.37)), dir.scale(-1.0),
                            highOutput ? 1.15 : .68, .10, (highOutput ? .94 : .51) + t * .36,
                            14, 0x8cd3ff, 0x1c4875, 0xffffff, alpha * .75f);
                    if (highOutput) {
                        double gate = .61 + t * .53;
                        GrandMeshKit.cosmicPlanetaryRing(buffers, pose, from, dir, gate - .16, gate,
                                .08, 20, t * 1.5f, 0x276dde, 0xd7f5ff, false, alpha * .82f);
                        BioFlipbookParticles.ring(buffers, pose, from.add(dir.scale(0.45)), dir,
                                1.1 + t * 1.4, BioFlipbookParticles.Atlas.SACRED_SIGIL, t, t * 3.2f,
                                0x66c2ff, alpha * 0.78f, true);
                    }
                    return true;
                }
                default -> { return false; }
            }
        }

        Vec3 handOrigin = liveHandCamRel(cue, from, true);
        if (cue.skill().equals("electric_shock")) {
            if (cue.cue() == Payloads.Cue.BEAM) {
                GrandMeshKit.fractalLightningTree(buffers, pose, from, to, 0.36, cue.step() + 11,
                        0x7ccbff, 0x163f73, 0xf5fcff, stepT * 18.0f, alpha * 0.92f);
                BioFlipbookParticles.axialQuad(buffers, pose, from, to, 0.34,
                        BioFlipbookParticles.Atlas.CEL_ARC, t, 0x99dcff, alpha * 0.78f, true);
                return true;
            }
            if (cue.cue() == Payloads.Cue.IMPACT || cue.cue() == Payloads.Cue.WALL) {
                Vec3 n = sampleSurfaceNormal(level, cue.from(), cue.to());
                GrandMeshKit.machShockCone(buffers, pose, to, n, 1.1 + t * 1.3, 0.15, 0.95 + t * 0.7,
                        12, 0x7ccbff, 0x163f73, 0xffffff, alpha * 0.80f);
                return true;
            }
            return false;
        }

        if (cue.skill().equals("electro_magnetic_dash") && (cue.cue() == Payloads.Cue.MOVE || cue.cue() == Payloads.Cue.BEAM)) {
            Vec3 dir = to.subtract(from);
            Vec3 side = dir.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : new Vec3(-dir.z, 0, dir.x).normalize();
            for (int s : new int[]{-1, 1}) {
                Vec3 a = from.add(side.scale(s * 0.32)).add(0, 0.45, 0);
                Vec3 b = to.add(side.scale(s * 0.32)).add(0, 0.45, 0);
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(a, a.lerp(b, 0.5).add(0, 0.15, 0), b),
                        0.12 * (1.0 - t * 0.4), 0.06, 0x7ccbff, 0x193f70, 0xf5fcff, alpha * 0.86f);
            }
            GrandMeshKit.fractalLightningTree(buffers, pose, handOrigin, to.add(0, 0.8, 0), 0.28, 43,
                    0x7ccbff, 0x163f73, 0xffffff, stepT * 15.0f, alpha * 0.82f);
            return true;
        }

        // iron_sand_whip_sweep: Rooted directly in Mikoto's live right hand & sweeping across her arm arc!
        if (cue.skill().equals("iron_sand_whip_sweep")) {
            Vec3 delta = to.subtract(handOrigin);
            Vec3 fwd = delta.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : delta.multiply(1, 0, 1).normalize();
            if (fwd.lengthSqr() < 1e-4) fwd = new Vec3(0, 0, 1);
            Vec3 side = new Vec3(-fwd.z, 0, fwd.x).normalize();
            Vec3 up = new Vec3(0, 1, 0);
            if (cue.cue() == Payloads.Cue.BEAM || cue.cue() == Payloads.Cue.RELEASE || cue.cue() == Payloads.Cue.FIELD) {
                double sweepR = Math.min(13.5, Math.max(5.0, delta.length())) * (0.55 + 0.45 * Math.min(1.0, t * 2.8));
                var whipArc = SplineRibbonMesh.buildSwingArc(handOrigin, fwd, side, up, sweepR, -1.12, 1.12, 10);
                var rootedWhip = new ArrayList<Vec3>(whipArc.size() + 1);
                rootedWhip.add(handOrigin); // Physically tethered to Mikoto's hand!
                rootedWhip.addAll(whipArc);
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, rootedWhip, 0.42 * (1.0 - t * 0.35), 0.18,
                        0x262930, 0x16181f, 0x88d4ff, alpha * 0.94f);
                GrandMeshKit.fractalLightningTree(buffers, pose, handOrigin, whipArc.get(whipArc.size() / 2),
                        0.32, 31, 0x70c4ff, 0x1c3d6e, 0xffffff, stepT * 16.0f, alpha * 0.72f);
                return true;
            }
        }
        return false;
    }

    // ===================== 4. KAORI KANZAKI (T4 SAINT) =====================

    private static boolean drawKanzaki(Payloads.SkillCue cue, MultiBufferSource buffers, PoseStack.Pose pose,
                                       Vec3 from, Vec3 to, float t, float alpha) {
        if (cue.skill().equals("seven_flash")) {
            if (cue.cue() == Payloads.Cue.BEAM) {
                // Taut silver wire anchored at Kanzaki's live hand/blade slicing along 7 distinct outer tangents
                // around the target so the target's body remains 100% unobstructed in the center!
                int idx = Math.max(0, cue.step());
                double ang = idx * (2.0 * Math.PI / 7.0) + 0.35;
                Vec3 tangentOffset = new Vec3(Math.cos(ang) * 0.78, ((idx % 3) - 1) * 0.42, Math.sin(ang) * 0.78);
                Vec3 passThrough = to.add(tangentOffset);
                Vec3 chordEnd = to.add(tangentOffset.scale(1.65)).subtract(from.subtract(to).normalize().scale(1.2));

                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(from, passThrough, chordEnd),
                        0.042, 0.036, 0xd8e4f0, 0x3b4d63, 0xffffff, alpha * 0.95f);
                // Crisp directional blade-cut spark tangent at the wire pass-through point
                Vec3 cutDir = chordEnd.subtract(passThrough).normalize();
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose,
                        List.of(passThrough.subtract(cutDir.scale(0.55)), passThrough.add(cutDir.scale(0.75))),
                        0.11 * (1.0 - t * 0.5), 0.05, 0xf0f6ff, 0x2c4a78, 0xffffff, alpha * 0.88f);
                BioFlipbookParticles.billboard(buffers, pose, passThrough, passThrough,
                        0.95, idx * 0.9f + t * 2.0f, BioFlipbookParticles.Atlas.STARDUST_GLOW, t,
                        0xeef6ff, alpha * 0.86f, true);
                return true;
            }
            return false;
        }

        if (cue.skill().equals("nana_wire_dome")) {
            if (cue.cue() == Payloads.Cue.FIELD || cue.cue() == Payloads.Cue.RELEASE || cue.cue() == Payloads.Cue.PARRY) {
                double domeR = Math.max(6.0, cue.size()) * (0.48 + 0.52 * Math.min(1.0, Math.sqrt(t * 2.4)));
                // Elevate wire dome crown slightly so eye-level combat view stays crystal clear, anchored by 7 taut guy-wires
                Vec3 crownCenter = to.add(0, 0.85, 0);
                GrandMeshKit.wireCageDome(buffers, pose, crownCenter, domeR, 6, t * 1.4f,
                        0xd4e2f2, 0xf5fbff, alpha * 0.85f);
                for (int w = 0; w < 7; w++) {
                    double a = w * (2.0 * Math.PI / 7.0);
                    Vec3 stake = to.add(Math.cos(a) * domeR, 0.05, Math.sin(a) * domeR);
                    Vec3 upper = crownCenter.add(Math.cos(a + 0.45) * domeR * 0.72, domeR * 0.68, Math.sin(a + 0.45) * domeR * 0.72);
                    SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(stake, upper),
                            0.035, 0.030, 0xcfdceb, 0x384b63, 0xffffff, alpha * 0.82f);
                }
                return true;
            }
            return false;
        }

        if (cue.skill().equals("yuisen")) {
            if (cue.cue() == Payloads.Cue.RELEASE) {
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(from, from.lerp(to, 0.55), to),
                        0.066, 0.030, 0xe8eff7, 0x2b4570, 0xffffff, alpha * 0.93f);
                Vec3 fwd = ContactFx.direction(from, to);
                BioFlipbookParticles.ring(buffers, pose, from.add(0, 0.9, 0), new Vec3(0.18, 1.0, 0.12),
                        2.1 + t * 1.2, BioFlipbookParticles.Atlas.SLASH_SWEEP, t, (float) Math.atan2(fwd.z, fwd.x),
                        0xe6f2ff, alpha * 0.88f, true);
                return true;
            }
            if (cue.cue() == Payloads.Cue.BEAM) {
                if (from.distanceToSqr(to) < 0.25) return true;
                Vec3 wave = from.lerp(to, Math.min(1f, (t + 0.21f) * 2.7f));
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(from, from.lerp(wave, 0.56), wave),
                        0.084, 0.032, 0xe6edf7, 0x31476d, 0xfffdf2, alpha * 0.85f);
                Vec3 forward = ContactFx.direction(from, to);
                Vec3 side = new Vec3(-forward.z, 0, forward.x).normalize();
                double width = 0.45 + 0.86 * t;
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose,
                        List.of(wave.add(side.scale(-width)).add(0, -0.23, 0),
                                wave.add(0, 0.12, 0), wave.add(side.scale(width)).add(0, 0.40, 0)),
                        0.14 * (1.0 - t * 0.5), 0.048, 0xe6edf7, 0x2c4a78, 0xfffdf2, alpha * 0.8f);
                BioFlipbookParticles.ring(buffers, pose, wave.add(0, 0.12, 0), new Vec3(-0.22, 1.0, 0.15),
                        1.6 + width * 1.4, BioFlipbookParticles.Atlas.SLASH_SWEEP, t, t * 4.5f,
                        0xf0f6ff, alpha * 0.90f, true);
                BioFlipbookParticles.axialQuad(buffers, pose, from, wave, 0.35,
                        BioFlipbookParticles.Atlas.SLASH_SWEEP, (t * 1.5f) % 1.0f, 0xdcebff, alpha * 0.72f, true);
                return true;
            }
            if (cue.cue() == Payloads.Cue.IMPACT || cue.cue() == Payloads.Cue.WALL) {
                Vec3 axis = ContactFx.direction(from, to);
                ContactFx.spray(buffers.getBuffer(BioGrandMaterial.DARK_SHEATH), pose, to, axis,
                        6, 0.54, cue.started(), t, alpha, 0x65748a, 0xf5fbff);
                BioFlipbookParticles.billboard(buffers, pose, to, to,
                        1.7 + t * 0.9, t * 2.2f, BioFlipbookParticles.Atlas.STARDUST_GLOW, t,
                        0xffffff, alpha * 0.92f, true);
            }
            return true;
        }

        if (cue.skill().equals("saint_intercept") && cue.cue() == Payloads.Cue.MOVE) {
            // Sleek dual-rail Saint supersonic slipstream + arrival iaido slash glint (no blocky ghost pillars!)
            Vec3 delta = to.subtract(from);
            Vec3 side = delta.lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : new Vec3(-delta.z, 0, delta.x).normalize();
            for (int s : new int[]{-1, 1}) {
                Vec3 a = from.add(side.scale(s * 0.28)).add(0, 0.65, 0);
                Vec3 b = to.add(side.scale(s * 0.18)).add(0, 0.65, 0);
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose,
                        List.of(a, a.lerp(b, 0.5).add(0, 0.12 * s, 0), b),
                        0.22 * (1.0 - t * 0.5), 0.08, 0xcbdcf2, 0x264066, 0xf2f8ff, alpha * 0.84f);
            }
            Vec3 fwd = delta.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : delta.normalize();
            var slash = SplineRibbonMesh.buildSwingArc(to.add(0, 0.95, 0), fwd, side, new Vec3(0, 1, 0),
                    1.95, -1.15, 1.15, 7);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, slash, 0.24 * (1.0 - t * 0.4), 0.08,
                    0xe8eff7, 0x284570, 0xffffff, alpha * 0.90f);
            return true;
        }
        return false;
    }

    private PrototypeGrandFx() {}
}
