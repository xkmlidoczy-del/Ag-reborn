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
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.state.BlockState;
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
        float ticks = skill != null && skill.id().equals(npc.technique()) ? npc.signatureAge() : (skill != null ? skill.windup() : 6f);
        return CastMotion.handWorld(npc, skill, ticks, rightHand, yaw).subtract(cam);
    }

    private static Vec3 sampleGroundCamRel(ClientLevel level, Vec3 worldPt, Vec3 camera) {
        if (level == null) return worldPt.subtract(camera);
        BlockPos base = BlockPos.containing(worldPt);
        for (int dy = 2; dy >= -3; dy--) {
            BlockPos p = base.offset(0, dy, 0);
            BlockState st = level.getBlockState(p);
            if (!st.isAir() && !st.getCollisionShape(level, p).isEmpty()) {
                double maxY = st.getCollisionShape(level, p).max(Direction.Axis.Y);
                double topY = p.getY() + (Double.isFinite(maxY) && maxY > 0 ? maxY : 1.0);
                return new Vec3(worldPt.x - camera.x, topY - camera.y, worldPt.z - camera.z);
            }
        }
        return worldPt.subtract(camera);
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
        if (cue.cue() != Payloads.Cue.FIELD && cue.cue() != Payloads.Cue.IMPACT && cue.cue() != Payloads.Cue.RELEASE) {
            return false;
        }
        float age = BioGrandMaterial.stepFrame(t * 28.0f, 15.0f);
        Vec3 cam = cameraWorld(cue, from);
        HumNpc caster = findNpc(cue.actor());
        Entity beneficiary = findEntity(cue.subject());

        Vec3 handPos = liveHandCamRel(cue, from, true);
        Vec3 casterFwd = caster != null
                ? Vec3.directionFromRotation(0, caster.yBodyRot)
                : (to.distanceToSqr(from) > 0.04 ? to.subtract(from).multiply(1, 0, 1).normalize() : new Vec3(0, 0, 1));
        Vec3 casterRight = new Vec3(-casterFwd.z, 0, casterFwd.x).normalize();

        if (cue.skill().equals("komoe_first_aid")) {
            // 1) 3D White-and-Red Hinged First-Aid Kit opening right beside Komoe's hand!
            float openFrac = Mth.clamp(t * 2.8f, 0.15f, 1.0f);
            Vec3 kitPos = handPos.add(casterFwd.scale(0.32)).add(casterRight.scale(0.18)).add(0, -0.08, 0);
            GrandMeshKit.firstAidKit3D(buffers, pose, kitPos, casterFwd, openFrac);

            // 2) Resolve beneficiary torso/foot position (either targeted ally or Komoe herself)
            Vec3 targetFoot = beneficiary != null ? beneficiary.position().subtract(cam) : to;
            Vec3 targetCarePt = targetFoot.add(0, beneficiary != null ? beneficiary.getBbHeight() * 0.58 : 0.85, 0);

            // 3) Gentle reaching medical care bandage/treatment arc from First-Aid Kit to beneficiary!
            if (kitPos.distanceToSqr(targetCarePt) > 0.12) {
                Vec3 mid = kitPos.lerp(targetCarePt, 0.5).add(0, 0.36 + 0.10 * Math.sin(age * 0.25), 0);
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(kitPos.add(0, 0.12, 0), mid, targetCarePt),
                        0.11 * (1.0 - t * 0.3), 0.045, 0xf2faf6, 0x1a6648, 0xb8ffe0, alpha * 0.88f);
            }

            // 4) Clear, non-obscuring beneficiary status recovery ring at feet + crisp 3D medical cross beside shoulder
            GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, targetFoot, 1.35 + 0.35 * t,
                    false, null, age, 0x2ebf7e, 0x165b3f, 0xb5ffdd, alpha * 0.82f);
            Vec3 badgePos = targetCarePt.add(casterRight.scale(0.62)).add(0, 0.38 + 0.12 * Math.sin(age * 0.22), 0);
            GrandMeshKit.medicalCrossBadge3D(buffers, pose, badgePos, 0.19, 0.058, 0x2ed48f, 0xe8fff5);
            return true;
        }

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
        var mc = Minecraft.getInstance();
        ClientLevel level = mc != null ? mc.level : null;
        Vec3 cam = cameraWorld(cue, from);

        if (cue.skill().equals("saten_route")) {
            if (cue.cue() != Payloads.Cue.MOVE && cue.cue() != Payloads.Cue.FIELD && cue.cue() != Payloads.Cue.RELEASE) {
                return false;
            }
            // 1) Pointing gesture cue right at Saten's extended hand aimed along the route!
            Vec3 hand = liveHandCamRel(cue, from, true);
            Vec3 routeVec = to.subtract(from);
            Vec3 routeDir = routeVec.lengthSqr() > 1e-4 ? routeVec.multiply(1, 0, 1).normalize() : new Vec3(0, 0, 1);
            SplineRibbonMesh.drawVolumetricRibbon(buffers, pose,
                    List.of(hand, hand.add(routeDir.scale(0.85)).add(0, -0.06, 0)),
                    0.09, 0.05, 0x62d8f5, 0x174d63, 0xeaffff, alpha * 0.90f);

            // 2) Multi-segment ground-contour-following walkable chevron path from `cue.from()` to `cue.to()`!
            double totalDist = cue.from().distanceTo(cue.to());
            int samples = Math.max(2, Math.min(9, (int) Math.ceil(totalDist / 1.8)));
            var waypoints = new ArrayList<Vec3>(samples + 1);
            for (int i = 0; i <= samples; i++) {
                double q = (double) i / samples;
                Vec3 wPt = cue.from().lerp(cue.to(), q);
                waypoints.add(sampleGroundCamRel(level, wPt, cam));
            }
            GrandMeshKit.drawGroundRouteChevrons(buffers, pose, waypoints, age, 0x3ec8e8, 0xc9f8ff, alpha);

            // 3) Compact low-profile destination waypoint beacon at the end of the walkable route
            Vec3 destGround = waypoints.getLast();
            GrandMeshKit.sanctuaryRingAndChevrons(buffers, pose, destGround, 1.35, false, null,
                    age, 0x3ec8e8, 0x174d63, 0xc9f8ff, alpha * 0.78f);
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
        Vec3 handOrigin = liveHandCamRel(cue, from, true);

        if (cue.skill().equals("railgun")) {
            boolean highOutput = cue.tier() >= 4;
            double envelope = highOutput ? 1.0 : .62;
            switch (cue.cue()) {
                case BEAM -> {
                    double dist = handOrigin.distanceTo(to);
                    if (dist < 0.15) return true;
                    Vec3 dir = to.subtract(handOrigin).scale(1.0 / dist);
                    float expand = Math.min(1.0f, t * 7.5f);
                    Vec3 tip = handOrigin.lerp(to, expand);

                    // 1) Compact hand-converging blue-white Lorentz charge arcs around Mikoto's forearm & thumb
                    Vec3 armBack = handOrigin.subtract(dir.scale(0.48)).add(0, -0.10, 0);
                    GrandMeshKit.fractalLightningTree(buffers, pose, armBack, handOrigin.add(dir.scale(0.65)),
                            0.16, 73, 0x7ec8ff, 0x18437a, 0xf2fbff, stepT * 16.0f, alpha * 0.82f);

                    // 2) Sleek directional orange-gold Railgun core starting at Mikoto's actual hand/coin
                    double coreR = 0.095 * (1.0 - 0.42 * t) * envelope;
                    double jacketR = 0.31 * (1.0 - 0.36 * t) * envelope;
                    GrandMeshKit.prismaticBeamTube(buffers, pose, handOrigin.add(dir.scale(0.25)), tip,
                            coreR, jacketR, 10, 0xffb347, 0x8f3908, 0xfff8dc, stepT, alpha * 0.92f);

                    // 3) Spaced supersonic Mach shockwave cones starting >= 2.2m ahead so Mikoto stays 100% clear!
                    int coneCount = highOutput ? Math.min(7, Math.max(2, (int)(dist / 10.5))) : 1;
                    for (int i = 0; i < coneCount; i++) {
                        double station = 2.2 + i * (Math.min(dist * expand, 66.0) / coneCount) + t * 3.2;
                        if (station >= dist * expand) break;
                        Vec3 apex = handOrigin.add(dir.scale(station));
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
                    return true;
                }
                case RELEASE -> {
                    Vec3 dir = to.subtract(handOrigin).lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : to.subtract(handOrigin).normalize();
                    GrandMeshKit.machShockCone(buffers, pose, handOrigin.add(dir.scale(0.45)), dir.scale(-1.0),
                            0.95, 0.12, 0.72 + t * 0.45, 14, 0x8cd3ff, 0x1c4875, 0xffffff, alpha * 0.75f);
                    return true;
                }
                default -> { return false; }
            }
        }

        if (cue.skill().equals("electric_shock")) {
            if (cue.cue() == Payloads.Cue.BEAM) {
                GrandMeshKit.fractalLightningTree(buffers, pose, handOrigin, to, 0.36, cue.step() + 11,
                        0x7ccbff, 0x163f73, 0xf5fcff, stepT * 18.0f, alpha * 0.92f);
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
        Vec3 cam = cameraWorld(cue, from);
        HumNpc kanzaki = findNpc(cue.actor());
        Skills.Skill skill = Skills.get(cue.skill());
        Vec3 liveHand = liveHandCamRel(cue, from, true);

        if (cue.skill().equals("seven_flash")) {
            if (cue.cue() == Payloads.Cue.BEAM) {
                // Taut silver wire anchored at Kanzaki's live hand/blade slicing along 7 distinct outer tangents
                // around the target so the target's body remains 100% unobstructed in the center!
                int idx = Math.max(0, cue.step());
                double ang = idx * (2.0 * Math.PI / 7.0) + 0.35;
                Vec3 tangentOffset = new Vec3(Math.cos(ang) * 0.78, ((idx % 3) - 1) * 0.42, Math.sin(ang) * 0.78);
                Vec3 passThrough = to.add(tangentOffset);
                Vec3 chordEnd = to.add(tangentOffset.scale(1.65)).subtract(liveHand.subtract(to).normalize().scale(1.2));

                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(liveHand, passThrough, chordEnd),
                        0.042, 0.036, 0xd8e4f0, 0x3b4d63, 0xffffff, alpha * 0.95f);
                // Crisp directional blade-cut spark tangent at the wire pass-through point
                Vec3 cutDir = chordEnd.subtract(passThrough).normalize();
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose,
                        List.of(passThrough.subtract(cutDir.scale(0.55)), passThrough.add(cutDir.scale(0.75))),
                        0.11 * (1.0 - t * 0.5), 0.05, 0xf0f6ff, 0x2c4a78, 0xffffff, alpha * 0.88f);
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
            Vec3 delta = to.subtract(liveHand);
            Vec3 fwd = delta.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : delta.multiply(1, 0, 1).normalize();
            if (fwd.lengthSqr() < 1e-4) fwd = new Vec3(0, 0, 1);
            Vec3 side = new Vec3(-fwd.z, 0, fwd.x).normalize();
            Vec3 up = new Vec3(0, 1, 0);

            // Sample Kanzaki's live left-hip scabbard & Seven-Sky-Seven-Slashes Nodachi draw arc!
            if (kanzaki != null && skill != null) {
                float yaw = skill.id().equals(kanzaki.technique()) ? kanzaki.castYaw() : kanzaki.yBodyRot;
                float tickNow = skill.id().equals(kanzaki.technique())
                        ? kanzaki.signatureAge()
                        : Mth.lerp(t, Math.max(0f, skill.windup() - 2f), skill.windup() + 4f);
                Vec3 sheathPos = CastMotion.hipSheathWorld(kanzaki, skill, tickNow, true, yaw).subtract(cam);
                Vec3 gripPos = CastMotion.handWorld(kanzaki, skill, tickNow, true, yaw).subtract(cam);
                Vec3 bladeTip = CastMotion.weaponTipWorld(kanzaki, skill, tickNow, true, 22.0f, yaw).subtract(cam);

                // Physical 3D Nodachi blade gleaming from grip to tip + scabbard mouth flash
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, List.of(gripPos, gripPos.lerp(bladeTip, 0.5), bladeTip),
                        0.075, 0.035, 0xe8eff7, 0x2b4570, 0xffffff, Math.min(1.0f, alpha * 1.1f));
                if (cue.cue() == Payloads.Cue.RELEASE || t < 0.45f) {
                    var iaidoDraw = new ArrayList<Vec3>(7);
                    iaidoDraw.add(sheathPos);
                    for (int k = 1; k <= 6; k++) {
                        float st = Math.max(0f, tickNow - 3.0f + k * 0.55f);
                        iaidoDraw.add(CastMotion.weaponTipWorld(kanzaki, skill, st, true, 22.0f, yaw).subtract(cam));
                    }
                    SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, iaidoDraw,
                            0.38 * (1.0 - t * 0.45), 0.11, 0xe3ecf7, 0x27436e, 0xffffff, alpha * 0.90f);
                }
            } else if (cue.cue() == Payloads.Cue.RELEASE) {
                var iaidoArc = SplineRibbonMesh.buildSwingArc(liveHand, fwd, side, up, 2.9, -1.45, 1.35, 9);
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, iaidoArc, 0.40 * (1.0 - t * 0.45), 0.12,
                        0xe3ecf7, 0x27436e, 0xffffff, alpha * 0.90f);
            }

            if (cue.cue() == Payloads.Cue.BEAM || cue.cue() == Payloads.Cue.FIELD) {
                Vec3 groundStart = (kanzaki != null ? kanzaki.position().subtract(cam) : from.add(0, -0.5, 0));
                Vec3 end = groundStart.distanceToSqr(to) > 9.0 ? to : groundStart.add(fwd.scale(30.0));
                GrandMeshKit.canyonSlashTrench(buffers, pose, groundStart, end.add(0, -0.25, 0),
                        0.68, 1.65 * (1.0 - t * 0.35), 0x5c5b57, 0x2b4570, 0xfff8e6, t, alpha * 0.86f);
                // Razor-thin Saint cross-bar slash wave (keeps target silhouette visible!)
                Vec3 crossMid = groundStart.lerp(end, Math.min(0.88, 0.25 + t * 0.65)).add(0, 0.95, 0);
                var crossPts = List.of(
                        crossMid.subtract(side.scale(3.4)).add(0, -0.28, 0),
                        crossMid,
                        crossMid.add(side.scale(3.4)).add(0, 0.28, 0)
                );
                SplineRibbonMesh.drawVolumetricRibbon(buffers, pose, crossPts, 0.28 * (1.0 - t * 0.4), 0.10,
                        0xe6edf7, 0x2c4a78, 0xfffdf2, alpha * 0.88f);
                return true;
            }
            return cue.cue() == Payloads.Cue.RELEASE;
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
