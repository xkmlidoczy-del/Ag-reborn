package dev.lenovo.godzilla.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import dev.lenovo.godzilla.GodzillaMod;
import dev.lenovo.godzilla.entity.KaijuVfxProfile;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.lwjgl.opengl.GL11;

/**
 * v9.8 Canon Flesh-vs-Energy Real-Time OpenGL Renderer:
 *  1. 100% NON-GLOWING Physical Kinetic Debris, Tumbling 3D Lit Rock/Ice/Tar Chunks, Dust Billows & Air-Shear
 *     for ALL flesh-and-blood melee, roars, taunts, heavy world-turns, Rodan supersonic hellfire dive, and Anguirus boulder blitz!
 *  2. Crystal-Clear High-Contrast Multi-Forked Fractal Lightning (`drawCrispBranchingLightningBolt`) WITHOUT fat blurry
 *     `vfxBeam` glow cylinders for King Ghidorah, Megalon, Battra, and MUTO!
 *  3. Explicit 3D Finned Tactical Missiles (`drawKiryu3dMissileSalvo`) with pointed nosecones, metallic fuselages,
 *     4 cruciform tail fins, rocket exhaust cones, billowing gray-white smoke contrails, and staggered fiery explosions!
 *  4. Discrete 3D Ballistic Physical Projectiles (`draw3dBallisticProjectiles`) for Megalon napalm shells,
 *     Biollante emerald corrosive acid globules, and Hedorah crude-oil sludge boulders!
 */
final class KaijuVfxRenderer {
    private static final int BEAM_SIDES = 16;
    private static final ResourceLocation BEAM_ENERGY_TEX = ResourceLocation.fromNamespaceAndPath(
            GodzillaMod.MOD_ID, "textures/vfx/beam_energy.png");
    private static final ResourceLocation GLOW_SOFT_TEX = ResourceLocation.fromNamespaceAndPath(
            GodzillaMod.MOD_ID, "textures/vfx/vfx_glow_soft.png");

    static void drawSafe(BufferBuilder buf) {
        com.mojang.blaze3d.vertex.MeshData mesh = buf.build();
        if (mesh != null) {
            BufferUploader.drawWithShader(mesh);
        }
    }

    private static final float[] ICO_VERTS = buildIcosphere(2);

    static void renderEntityVfx(PoseStack poseStack, MultiBufferSource buffers, LivingEntity entity,
                                String entityId, String activeAction, int elapsedTicks, float partialTick,
                                Vector3f[] socketOrigins, Vector3f[] socketDirs, float aimPitchDeg) {
        KaijuVfxProfile.Spec spec = KaijuVfxProfile.resolve(entityId, activeAction);
        if (spec.style() == KaijuVfxProfile.Style.NONE || elapsedTicks <= 0 || elapsedTicks > spec.totalTicks()) {
            return;
        }
        if ("react".equals(activeAction)) {
            return;
        }
        float time = elapsedTicks + partialTick;
        float bodyYawRad = (float) Math.toRadians(Mth.lerp(partialTick, entity.yBodyRotO, entity.yBodyRot));
        float aimPitchRad = (float) Math.toRadians(aimPitchDeg);
        float pitchCos = Mth.cos(aimPitchRad);
        float fx = -Mth.sin(bodyYawRad) * pitchCos;
        float fy = -Mth.sin(aimPitchRad);
        float fz = Mth.cos(bodyYawRad) * pitchCos;
        float rx = Mth.cos(bodyYawRad);
        float rz = Mth.sin(bodyYawRad);

        float ox, originY, oz;
        if (socketOrigins != null && socketOrigins.length > 0 && socketOrigins[0] != null) {
            ox = socketOrigins[0].x;
            originY = socketOrigins[0].y;
            oz = socketOrigins[0].z;
        } else {
            originY = entity.getBbHeight() * spec.originHeightRatio();
            ox = fx * spec.forwardOffset();
            oz = fz * spec.forwardOffset();
        }

        double ex = Mth.lerp(partialTick, entity.xo, entity.getX());
        double ey = Mth.lerp(partialTick, entity.yo, entity.getY());
        double ez = Mth.lerp(partialTick, entity.zo, entity.getZ());
        Matrix4f entityPoseMat = new Matrix4f(poseStack.last().pose());

        // Heavy World-Yaw Pivot Turn Foot-Stomp Dust & Rock Chips (Grounded Titans ONLY, zero glow!)
        if ("turn".equals(activeAction)) {
            if ("rodan".equals(entityId) || "mothra".equals(entityId) || "battra".equals(entityId)) {
                return;
            }
            for (float stompTick : new float[]{19.0F, 33.0F}) {
                float dt = time - stompTick;
                if (dt >= 0.0F && dt <= 10.0F) {
                    float p = dt / 10.0F;
                    float env = Mth.sin(p * Mth.PI);
                    float side = (stompTick < 25.0F) ? -1.0F : 1.0F;
                    float footX = rx * side * Math.max(1.6F, entity.getBbWidth() * 0.36F) + fx * 1.2F;
                    float footZ = rz * side * Math.max(1.6F, entity.getBbWidth() * 0.36F) + fz * 1.2F;
                    drawKineticDebrisAndDust(entityPoseMat, footX, 0.22F, footZ, fx, fz, rx, rz,
                            3.6F, 8, 0.26F, 0x7A6D5E, 0x9C8D7B, p, env * 0.85F, (int) stompTick + entityId.hashCode(), false, false);
                    if (elapsedTicks == (int) stompTick) {
                        KaijuCameraEffects.addShake(new Vec3(ex + footX, ey, ez + footZ), 0.35F, 55.0F);
                    }
                }
            }
            return;
        }

        boolean isBeamStyle = spec.style() == KaijuVfxProfile.Style.BEAM
                || spec.style() == KaijuVfxProfile.Style.TRIPLE_BEAM
                || spec.style() == KaijuVfxProfile.Style.CONVERGING_BEAM
                || spec.style() == KaijuVfxProfile.Style.CROOKED_BEAM;
        boolean isLightningSpecial = ("king_ghidorah".equals(entityId) || "megalon".equals(entityId)
                || "battra".equals(entityId) || "muto".equals(entityId)) && "special_attack".equals(activeAction);

        if (elapsedTicks == 3 && isBeamStyle) {
            KaijuCameraEffects.pulseFov(-2.2F);
        } else if (elapsedTicks == spec.startTick()) {
            Vec3 wOrg = new Vec3(ex + ox, ey + originY, ez + oz);
            KaijuCameraEffects.addShake(wOrg,
                    (spec.style() == KaijuVfxProfile.Style.SHOCKWAVE_RING || spec.style() == KaijuVfxProfile.Style.PHYSICAL_SLAM)
                            ? 0.82F : 0.68F, 80.0F);
            if (spec.style() == KaijuVfxProfile.Style.EMP_DOME
                    || spec.style() == KaijuVfxProfile.Style.SONIC_WAKE
                    || (spec.style() == KaijuVfxProfile.Style.PHYSICAL_SLAM && ("heavy_attack".equals(activeAction)
                            || "leap_slam".equals(activeAction) || "stomp".equals(activeAction) || "special_attack".equals(activeAction)))) {
                KaijuCameraEffects.triggerShockwave(wOrg, 0.75F, 16.0F);
                KaijuCameraEffects.pulseFov(2.6F);
            } else if (isBeamStyle) {
                KaijuCameraEffects.pulseFov(2.4F);
            }
        }

        // Phase 1: Canon Pre-Fire Telegraph (STRICTLY gated to true plasma/lightning/atomic skills — ZERO orbs on missiles, acid, mud, melee, or roars!)
        if (time < spec.startTick()) {
            float chargeFrac = Mth.clamp(time / Math.max(1.0F, spec.startTick()), 0.0F, 1.0F);
            if (isLightningSpecial) {
                // Crisp pre-discharge crackling static arcs on horns/jaws instead of giant blurry orbs!
                if ("king_ghidorah".equals(entityId) && socketOrigins != null && socketOrigins.length >= 3) {
                    for (int h = 0; h < 3; h++) {
                        Vector3f s = socketOrigins[h];
                        if (s != null) {
                            drawPreLightningCrackles(entityPoseMat, s.x, s.y, s.z, 1.4F * chargeFrac + 0.3F, 0xFFFFFF, 0xFFB800, chargeFrac, time + h * 2.3F);
                        }
                    }
                } else {
                    drawPreLightningCrackles(entityPoseMat, ox, originY, oz, 1.5F * chargeFrac + 0.35F, spec.coreRgb(), spec.outerRgb(), chargeFrac, time);
                }
            } else if ("muto".equals(entityId) && "special_attack".equals(activeAction)
                    && socketOrigins != null && socketOrigins.length >= 5) {
                for (int idx : new int[]{3, 4}) {
                    Vector3f s = socketOrigins[idx];
                    if (s != null) {
                        drawPreLightningCrackles(entityPoseMat, s.x, s.y, s.z, 1.2F * chargeFrac + 0.3F, 0xFFF2CC, 0xFF2A0C, chargeFrac, time + idx);
                    }
                }
            } else if (spec.style() == KaijuVfxProfile.Style.CHARGE_AURA
                    && "godzilla".equals(entityId) && socketOrigins != null && socketOrigins.length >= 8) {
                drawGodzillaChargeWave(entityPoseMat, socketOrigins, spec.coreRgb(), spec.outerRgb(),
                        spec.radius(), chargeFrac, time);
                KaijuDecalManager.queueGroundLight(ex, ey + 1.0, ez, 11.0F, spec.outerRgb(), 0.36F * chargeFrac);
            } else if (isBeamStyle) {
                float pulse = 0.88F + 0.12F * Mth.sin(time * 0.95F);
                float orbR = Math.min(0.55F, Math.max(0.20F, spec.radius() * (0.16F + 0.32F * chargeFrac))) * pulse;
                drawChargeOrbStage(entityPoseMat, ox, originY, oz, orbR,
                        spec.coreRgb(), spec.outerRgb(), chargeFrac, time);
                KaijuDecalManager.queueGroundLight(ex + ox, ey + originY, ez + oz, 7.5F, spec.outerRgb(), 0.28F * chargeFrac);
            }
            return;
        }

        if (time > spec.endTick()) {
            return;
        }
        float span = Math.max(1.0F, spec.endTick() - spec.startTick());
        float progress = Mth.clamp((time - spec.startTick()) / span, 0.0F, 1.0F);
        float envelope = Math.min(1.0F, progress * 5.5F) * Math.min(1.0F, (1.0F - progress) * 4.2F);
        if (envelope <= 0.01F) {
            return;
        }

        // Universal v9.8 Zero-Glow Biological Roar & Taunt Handler across ALL 16 Titans:
        // Warm translucent breath vapor + crisp 3D screen-space acoustic air-refraction rings + vibrating ground pebbles!
        if ("roar".equals(activeAction) || "taunt".equals(activeAction)) {
            Vector3f mouthPos = new Vector3f(ox, originY, oz);
            if ("kong".equals(entityId) || "kiryu".equals(entityId) || "megalon".equals(entityId)) {
                mouthPos = slotPos(socketOrigins, 1, ox, originY, oz);
            } else if ("hedorah".equals(entityId)) {
                mouthPos = slotPos(socketOrigins, 2, ox, originY, oz);
            }
            Vector3f rDir = new Vector3f(fx, "taunt".equals(activeAction) ? 0.04F : 0.16F, fz).normalize();
            if ("king_ghidorah".equals(entityId) && socketOrigins != null && socketOrigins.length >= 3) {
                for (int h = 0; h < 3; h++) {
                    Vector3f hd = slotPos(socketOrigins, h, ox, originY, oz);
                    Vector3f hdDir = new Vector3f(fx + rx * (1 - h) * 0.16F, 0.14F, fz + rz * (1 - h) * 0.16F).normalize();
                    drawPureAcousticRoarMist(entityPoseMat, hd.x, hd.y, hd.z, hdDir, progress, envelope * 0.85F, time + h * 1.3F, 0xDCE2E8);
                }
            } else {
                int mistTint = "shimo".equals(entityId) ? 0xE2F2FA
                        : ("hedorah".equals(entityId) ? 0x6E6A52
                        : ("rodan".equals(entityId) ? 0x5E544E : 0xDCE2E8));
                drawPureAcousticRoarMist(entityPoseMat, mouthPos.x, mouthPos.y, mouthPos.z, rDir, progress, envelope, time, mistTint);
                if ("kiryu".equals(entityId) && "roar".equals(activeAction)) {
                    // Subtle 1954 red optic sensor glint + non-glowing cryo-steam vent puffs from back pods!
                    Vector3f thrL = slotPos(socketOrigins, 3, rx * 1.8F - fx * 1.5F, entity.getBbHeight() * 0.72F, rz * 1.8F - fz * 1.5F);
                    Vector3f thrR = slotPos(socketOrigins, 4, -rx * 1.8F - fx * 1.5F, entity.getBbHeight() * 0.72F, -rz * 1.8F - fz * 1.5F);
                    drawNonGlowingMistStream(entityPoseMat, thrL.x, thrL.y, thrL.z, rx * 0.65F, 0.55F, rz * 0.65F, 3.8F, 0.65F, 0xE2ECF4, envelope * 0.48F, time);
                    drawNonGlowingMistStream(entityPoseMat, thrR.x, thrR.y, thrR.z, -rx * 0.65F, 0.55F, -rz * 0.65F, 3.8F, 0.65F, 0xE2ECF4, envelope * 0.48F, time + 1.1F);
                }
            }
            // Subtle ground pebble vibration dust under grounded roaring Titans (zero glow!)
            if (!"rodan".equals(entityId) && !"mothra".equals(entityId) && !"battra".equals(entityId)) {
                drawKineticDebrisAndDust(entityPoseMat, fx * 2.0F, 0.16F, fz * 2.0F, fx, fz, rx, rz,
                        5.5F, 8, 0.18F, 0x7A6D5E, 0x9E8F7C, progress, envelope * 0.55F, entityId.hashCode() + 7, false, false);
            }
            return;
        }

        if (renderCanonFlagshipVfx(entityPoseMat, entity, entityId, activeAction, spec,
                socketOrigins, socketDirs, ox, originY, oz, fx, fy, fz, rx, rz,
                ex, ey, ez, partialTick, elapsedTicks, time, progress, envelope)) {
            return;
        }

        // Fallback physical slam / beam dispatch
        switch (spec.style()) {
            case PHYSICAL_SLAM -> {
                float sx = fx * Math.max(2.5F, spec.forwardOffset());
                float sz = fz * Math.max(2.5F, spec.forwardOffset());
                boolean icy = "freeze".equals(spec.statusEffect());
                drawKineticDebrisAndDust(entityPoseMat, sx, 0.22F, sz, fx, fz, rx, rz,
                        Math.max(4.5F, spec.radius() * 0.75F), 16, 0.34F,
                        icy ? 0xB8DCEB : 0x6E6050, icy ? 0xE2F4FC : 0x988874,
                        progress, envelope, entityId.hashCode() ^ activeAction.hashCode(), true, true);
            }
            case BEAM -> {
                Vector3f dir = computeAimDir(fx, fy, fz, socketDirs != null && socketDirs.length > 0 ? socketDirs[0] : null);
                float hitDist = raycastBeamLength(entity, partialTick, ox, originY, oz, dir.x, dir.y, dir.z, spec.range());
                boolean hitTerrain = hitDist < spec.range() - 0.5F;
                drawVolumetricBeamPass(entityPoseMat, ox, originY, oz, dir.x, dir.y, dir.z, hitDist,
                        spec.radius(), spec.coreRgb(), spec.outerRgb(), false, time, envelope, hitTerrain);
                queueBeamGroundLighting(ex, ey, ez, ox, originY, oz, dir, hitDist,
                        spec.radius(), spec.coreRgb(), spec.outerRgb(), envelope, hitTerrain, "freeze".equals(spec.statusEffect()), elapsedTicks);
            }
            default -> {}
        }
    }

    // =========================================================================
    // ENGINE 1: 100% NON-GLOWING KINETIC 3D ROCK/ICE/TAR DEBRIS, DUST & AIR-SHEAR
    // =========================================================================

    private static void drawPureAcousticRoarMist(Matrix4f poseMat, float ox, float oy, float oz, Vector3f dir,
                                                 float progress, float envelope, float time, int mistRgb) {
        // 1. Pure screen-space 3D refractive acoustic shock cones in distortFbo (ZERO glowFbo bloom!)
        Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(poseMat);
        for (int cone = 0; cone < 3; cone++) {
            final int coneIdx = cone;
            float phase = (progress * 1.85F + coneIdx * 0.33F) % 1.0F;
            float tipDist = 1.6F + 11.0F * phase;
            float skirtBack = 2.2F + 2.4F * phase;
            float tipR = 0.60F + 1.5F * phase;
            float skirtR = 2.0F + 4.4F * phase;
            float coneEnv = (1.0F - phase) * envelope;
            float tx = ox + dir.x * tipDist, ty = oy + dir.y * tipDist, tz = oz + dir.z * tipDist;
            // Subtle translucent air-condensation rim ONLY in main pass (low alpha, no glow pass!)
            drawShockwaveConePass(mv, tx, ty, tz, dir, tipR, skirtR, skirtBack,
                    mistRgb, mistRgb, coneEnv * 0.22F, time + coneIdx * 1.7F, -1, 0.65F, false);
            KaijuPostProcessor.queueDistortTask(depth ->
                    drawShockwaveConePass(mv, tx, ty, tz, dir, tipR, skirtR, skirtBack,
                            mistRgb, mistRgb, coneEnv * 0.95F, time + coneIdx, depth, 1.0F, true));
        }
        // 2. Non-glowing warm breath vapor puffs expanding out of the jaws
        drawNonGlowingMistStream(poseMat, ox, oy, oz, dir.x, dir.y, dir.z, 5.2F, 0.95F, mistRgb, envelope * 0.36F, time);
    }

    private static void drawNonGlowingMistStream(Matrix4f poseMat, float ox, float oy, float oz,
                                                 float dx, float dy, float dz, float len, float baseR,
                                                 int rgb, float alpha, float time) {
        if (alpha <= 0.01F) return;
        Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(poseMat);
        org.joml.Matrix4fStack mvStack = RenderSystem.getModelViewStack();
        mvStack.pushMatrix();
        mvStack.set(mv);
        RenderSystem.applyModelViewMatrix();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc(); // Standard alpha blend: ZERO additive glow!
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, GLOW_SOFT_TEX);

        Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        var right = cam.getLeftVector();
        var up = cam.getUpVector();
        float r = ((rgb >> 16) & 0xFF) / 255.0F, g = ((rgb >> 8) & 0xFF) / 255.0F, b = (rgb & 0xFF) / 255.0F;

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        int puffs = 9;
        for (int i = 0; i < puffs; i++) {
            float f = ((i / (float) puffs) + time * 0.06F) % 1.0F;
            float px = ox + dx * (len * f) + Mth.sin(i * 2.3F + time * 0.2F) * 0.35F * f;
            float py = oy + dy * (len * f) + 0.25F * f;
            float pz = oz + dz * (len * f) + Mth.cos(i * 1.9F + time * 0.2F) * 0.35F * f;
            float rad = baseR * (0.45F + 1.35F * f);
            float a = Mth.clamp(alpha * Mth.sin(f * Mth.PI), 0.0F, 0.55F);
            emitBillboardQuad(buf, px, py, pz, right.x, right.y, right.z, up.x, up.y, up.z, rad, rad, r, g, b, a);
        }
        drawSafe(buf);

        mvStack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
    }

    private static void drawKineticDebrisAndDust(Matrix4f poseMat,
                                                 float cx, float cy, float cz,
                                                 float fx, float fz, float rx, float rz,
                                                 float spreadRadius, int chunkCount, float chunkScale,
                                                 int rockDarkRgb, int dustLightRgb,
                                                 float progress, float envelope, int seed,
                                                 boolean directionalForward, boolean addAirRefraction) {
        if (envelope <= 0.01F) return;
        Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(poseMat);
        org.joml.Matrix4fStack mvStack = RenderSystem.getModelViewStack();
        mvStack.pushMatrix();
        mvStack.set(mv);
        RenderSystem.applyModelViewMatrix();

        // Pass A: Solid 3D Lit Tumbling Rock / Dirt / Ice / Tar Cuboids (100% NON-GLOWING!)
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        float rr = ((rockDarkRgb >> 16) & 0xFF) / 255.0F;
        float rg = ((rockDarkRgb >> 8) & 0xFF) / 255.0F;
        float rb = (rockDarkRgb & 0xFF) / 255.0F;
        float dr = ((dustLightRgb >> 16) & 0xFF) / 255.0F;
        float dg = ((dustLightRgb >> 8) & 0xFF) / 255.0F;
        float db = (dustLightRgb & 0xFF) / 255.0F;

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        float tBallistic = Mth.clamp(progress * 1.25F, 0.02F, 1.0F);
        for (int i = 0; i < chunkCount; i++) {
            float h1 = Mth.sin((seed + i * 37) * 12.9898F);
            float h2 = Mth.cos((seed + i * 53) * 78.233F);
            float az = (float) (i * 2.3999632 + h1 * 0.45F);
            float dirX = directionalForward ? (fx * (0.55F + 0.55F * Math.abs(h1)) + rx * Mth.sin(az) * 0.75F) : Mth.cos(az);
            float dirZ = directionalForward ? (fz * (0.55F + 0.55F * Math.abs(h1)) + rz * Mth.sin(az) * 0.75F) : Mth.sin(az);
            float horizSpd = spreadRadius * (0.45F + 0.65F * ((i * 7) % 5) / 4.0F);
            float vy0 = 3.2F + 3.4F * ((i * 3) % 5) / 4.0F;
            float grav = 9.2F;

            float bx = cx + dirX * horizSpd * tBallistic;
            float by = Math.max(0.12F, cy + vy0 * tBallistic - 0.5F * grav * tBallistic * tBallistic);
            float bz = cz + dirZ * horizSpd * tBallistic;

            float sx = chunkScale * (0.70F + 0.55F * Math.abs(h1));
            float sy = chunkScale * (0.55F + 0.50F * Math.abs(h2));
            float sz = chunkScale * (0.65F + 0.55F * ((i % 3) * 0.35F));
            float spinA = tBallistic * (5.5F + (i % 4) * 2.1F) + i;
            float spinB = tBallistic * (4.2F + (i % 3) * 1.9F) + h2 * 3.0F;
            float mix = (i % 3) * 0.25F;
            float cr = Mth.lerp(mix, rr, dr), cg = Mth.lerp(mix, rg, dg), cb = Mth.lerp(mix, rb, db);
            float cAlpha = Mth.clamp(envelope * 1.25F, 0.0F, 0.98F);
            emitTumbledLitBox(buf, bx, by, bz, sx, sy, sz, spinA, spinB, cr, cg, cb, cAlpha);
        }
        drawSafe(buf);

        // Pass B: Billowing Earthy Dust Clouds (Standard alpha blend, ZERO glowFbo!)
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, GLOW_SOFT_TEX);
        Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        var cRight = cam.getLeftVector();
        var cUp = cam.getUpVector();

        buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        int dustPuffs = Math.max(6, chunkCount / 2 + 4);
        for (int p = 0; p < dustPuffs; p++) {
            float az = (float) (p * 2.3999632 + seed * 0.1F);
            float dx = directionalForward ? (fx * (0.4F + 0.6F * (p / (float) dustPuffs)) + rx * Mth.sin(az) * 0.65F) : Mth.cos(az);
            float dz = directionalForward ? (fz * (0.4F + 0.6F * (p / (float) dustPuffs)) + rz * Mth.sin(az) * 0.65F) : Mth.sin(az);
            float dist = spreadRadius * (0.20F + 0.72F * progress) * (0.55F + 0.45F * (p % 3) / 2.0F);
            float px = cx + dx * dist;
            float py = Math.max(0.45F, cy + 0.55F + progress * (1.2F + 0.45F * (p % 3)));
            float pz = cz + dz * dist;
            float pRad = (0.95F + 0.45F * (p % 3)) * (0.65F + 0.85F * progress);
            float a = Mth.clamp(envelope * 0.36F * (1.0F - 0.35F * progress), 0.0F, 0.44F);
            emitBillboardQuad(buf, px, py, pz, cRight.x, cRight.y, cRight.z, cUp.x, cUp.y, cUp.z, pRad, pRad * 0.78F, dr, dg, db, a);
        }
        drawSafe(buf);

        mvStack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);

        if (addAirRefraction) {
            float rShock = Math.max(2.2F, spreadRadius * (0.30F + 0.85F * progress));
            Vector3f upDir = new Vector3f(0.0F, 1.0F, 0.0F);
            KaijuPostProcessor.queueDistortTask(depth ->
                    drawShockwaveConePass(mv, cx, cy + 0.30F, cz, upDir, rShock * 0.80F, rShock * 1.05F, 1.3F,
                            dustLightRgb, dustLightRgb, envelope * 0.85F, progress * 20.0F, depth, 1.0F, true));
        }
    }

    /** Non-glowing physical claw/tail/wing/axe air-condensation shear streaks (standard alpha blend, zero bloom!). */
    private static void drawPhysicalAirShearArc(Matrix4f poseMat,
                                                float ox, float oy, float oz,
                                                float fx, float fz, float rx, float rz,
                                                float arcRadius, float arcSpanRad, float rollDeg,
                                                int tintRgb, float progress, float envelope) {
        if (envelope <= 0.01F) return;
        Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(poseMat);
        org.joml.Matrix4fStack mvStack = RenderSystem.getModelViewStack();
        mvStack.pushMatrix();
        mvStack.set(mv);
        RenderSystem.applyModelViewMatrix();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        float cr = ((tintRgb >> 16) & 0xFF) / 255.0F;
        float cg = ((tintRgb >> 8) & 0xFF) / 255.0F;
        float cb = (tintRgb & 0xFF) / 255.0F;
        float rollRad = (float) Math.toRadians(rollDeg);
        float cosR = Mth.cos(rollRad), sinR = Mth.sin(rollRad);
        float halfSpan = arcSpanRad * 0.5F;
        float sweepShift = (progress - 0.40F) * 0.70F;

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int segs = 20;
        for (int ribbon = -1; ribbon <= 1; ribbon++) {
            float rad = arcRadius + ribbon * 0.36F;
            float w = ribbon == 0 ? 0.14F : 0.08F;
            for (int i = 0; i < segs; i++) {
                float f0 = i / (float) segs, f1 = (i + 1) / (float) segs;
                float a0 = Mth.lerp(f0, -halfSpan + sweepShift, halfSpan + sweepShift);
                float a1 = Mth.lerp(f1, -halfSpan + sweepShift, halfSpan + sweepShift);
                float env0 = Mth.sin(f0 * Mth.PI), env1 = Mth.sin(f1 * Mth.PI);
                float d0x = fx * Mth.cos(a0) + rx * (Mth.sin(a0) * cosR);
                float d0y = Mth.sin(a0) * sinR + ribbon * 0.18F;
                float d0z = fz * Mth.cos(a0) + rz * (Mth.sin(a0) * cosR);
                float d1x = fx * Mth.cos(a1) + rx * (Mth.sin(a1) * cosR);
                float d1y = Mth.sin(a1) * sinR + ribbon * 0.18F;
                float d1z = fz * Mth.cos(a1) + rz * (Mth.sin(a1) * cosR);
                float al0 = Mth.clamp(envelope * 0.34F * env0, 0.0F, 0.42F);
                float al1 = Mth.clamp(envelope * 0.34F * env1, 0.0F, 0.42F);
                buf.addVertex(ox + d0x * (rad - w), oy + d0y * rad, oz + d0z * (rad - w)).setColor(cr, cg, cb, al0);
                buf.addVertex(ox + d0x * (rad + w), oy + d0y * rad, oz + d0z * (rad + w)).setColor(cr, cg, cb, al0);
                buf.addVertex(ox + d1x * (rad + w), oy + d1y * rad, oz + d1z * (rad + w)).setColor(cr, cg, cb, al1);
                buf.addVertex(ox + d1x * (rad - w), oy + d1y * rad, oz + d1z * (rad - w)).setColor(cr, cg, cb, al1);
            }
        }
        drawSafe(buf);

        mvStack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
    }

    private static void emitTumbledLitBox(BufferBuilder buf,
                                          float cx, float cy, float cz,
                                          float hx, float hy, float hz,
                                          float angY, float angX,
                                          float r, float g, float b, float a) {
        float cyA = Mth.cos(angY), syA = Mth.sin(angY);
        float cxA = Mth.cos(angX), sxA = Mth.sin(angX);
        // Basis vectors U (right), V (up), W (forward) for rotated cuboid
        float ux = cyA, uy = 0.0F, uz = -syA;
        float vx = syA * sxA, vy = cxA, vz = cyA * sxA;
        float wx = syA * cxA, wy = -sxA, wz = cyA * cxA;
        emitOrientedLitBox(buf, cx, cy, cz, ux, uy, uz, vx, vy, vz, wx, wy, wz, hx, hy, hz, r, g, b, a);
    }

    private static void emitOrientedLitBox(BufferBuilder buf,
                                           float cx, float cy, float cz,
                                           float ux, float uy, float uz,
                                           float vx, float vy, float vz,
                                           float wx, float wy, float wz,
                                           float hu, float hv, float hw,
                                           float r, float g, float b, float a) {
        float[][][] corners = new float[2][2][2]; // flattened below
        float[] px = new float[8], py = new float[8], pz = new float[8];
        for (int iu = 0; iu < 2; iu++) {
            float su = (iu == 0 ? -hu : hu);
            for (int iv = 0; iv < 2; iv++) {
                float sv = (iv == 0 ? -hv : hv);
                for (int iw = 0; iw < 2; iw++) {
                    float sw = (iw == 0 ? -hw : hw);
                    int idx = (iu << 2) | (iv << 1) | iw;
                    px[idx] = cx + ux * su + vx * sv + wx * sw;
                    py[idx] = cy + uy * su + vy * sv + wy * sw;
                    pz[idx] = cz + uz * su + vz * sv + wz * sw;
                }
            }
        }
        // 6 faces with directional sun/sky shading multipliers
        int[][] faces = {
                {2, 6, 7, 3}, // +V (top) -> 1.00
                {0, 1, 5, 4}, // -V (bottom) -> 0.48
                {1, 3, 7, 5}, // +W (front) -> 0.84
                {0, 4, 6, 2}, // -W (back) -> 0.72
                {4, 5, 7, 6}, // +U (right) -> 0.68
                {0, 2, 3, 1}  // -U (left) -> 0.64
        };
        float[] shades = {1.00F, 0.48F, 0.84F, 0.72F, 0.68F, 0.64F};
        for (int f = 0; f < 6; f++) {
            float sh = shades[f];
            float fr = Math.min(1.0F, r * sh), fg = Math.min(1.0F, g * sh), fb = Math.min(1.0F, b * sh);
            for (int k = 0; k < 4; k++) {
                int vi = faces[f][k];
                buf.addVertex(px[vi], py[vi], pz[vi]).setColor(fr, fg, fb, a);
            }
        }
    }

    // =========================================================================
    // ENGINE 2: CRYSTAL-CLEAR MULTI-FORKED FRACTAL LIGHTNING (ZERO FAT BEAM TUBE!)
    // =========================================================================

    private static void drawPreLightningCrackles(Matrix4f poseMat, float cx, float cy, float cz, float reach,
                                                 int coreRgb, int outerRgb, float alpha, float time) {
        List<float[]> segs = new ArrayList<>();
        int step = (int) (time * 0.65F);
        for (int b = 0; b < 5; b++) {
            float az = b * 1.2566F + step * 0.83F;
            float el = -0.35F + 0.35F * (b % 3);
            float tx = cx + Mth.cos(el) * Mth.cos(az) * reach;
            float ty = cy + Mth.sin(el) * reach;
            float tz = cz + Mth.cos(el) * Mth.sin(az) * reach;
            appendFractalLightningSegments(segs, cx, cy, cz, tx, ty, tz, 1.0F, 0.45F, 1.0F, 0.25F, step * 31 + b * 17, 3, reach * 0.26F);
        }
        drawLightningSegmentsCrisp(poseMat, segs, coreRgb, outerRgb, 0.055F, alpha * 0.92F);
    }

    private static void drawCrispBranchingLightningBolt(Matrix4f poseMat,
                                                        float ox, float oy, float oz,
                                                        float tx, float ty, float tz,
                                                        int coreRgb, int outerRgb,
                                                        float trunkHalfW, int forkCount,
                                                        boolean groundImpactArcs,
                                                        float time, float envelope, int boltSalt) {
        if (envelope <= 0.01F) return;
        float dx = tx - ox, dy = ty - oy, dz = tz - oz;
        float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 0.35F) return;
        Vector3f dir = new Vector3f(dx / len, dy / len, dz / len);
        Vector3f upRef = Math.abs(dir.y) > 0.92F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        Vector3f right = new Vector3f(dir).cross(upRef).normalize();
        Vector3f ortho = new Vector3f(right).cross(dir).normalize();

        // Re-snap jagged path every ~2 server ticks so each lightning bolt flickers with high-voltage crispness!
        int snapSeed = ((int) (time * 0.55F)) * 97 + boltSalt * 37;
        List<float[]> segs = new ArrayList<>(180);

        // Build 10 primary jagged anchor nodes along main trunk, then subdivide each with 3-level midpoint displacement!
        int anchors = 10;
        float[] ax = new float[anchors + 1], ay = new float[anchors + 1], az = new float[anchors + 1];
        ax[0] = ox; ay[0] = oy; az[0] = oz;
        ax[anchors] = tx; ay[anchors] = ty; az[anchors] = tz;
        float maxJink = Math.min(2.15F, Math.max(0.55F, len * 0.055F));
        for (int i = 1; i < anchors; i++) {
            float f = i / (float) anchors;
            float env = Mth.sin(f * Mth.PI);
            float jr = Mth.sin(snapSeed * 0.73F + i * 4.19F) * maxJink * env;
            float jo = Mth.cos(snapSeed * 1.13F - i * 3.71F) * maxJink * 0.85F * env;
            ax[i] = Mth.lerp(f, ox, tx) + right.x * jr + ortho.x * jo;
            ay[i] = Mth.lerp(f, oy, ty) + right.y * jr + ortho.y * jo;
            az[i] = Mth.lerp(f, oz, tz) + right.z * jr + ortho.z * jo;
        }
        for (int i = 0; i < anchors; i++) {
            appendFractalLightningSegments(segs, ax[i], ay[i], az[i], ax[i + 1], ay[i + 1], az[i + 1],
                    1.0F - 0.12F * (i / (float) anchors), 1.0F - 0.12F * ((i + 1) / (float) anchors),
                    1.0F, 0.96F, snapSeed + i * 19, 2, maxJink * 0.34F);
        }

        // 2nd- and 3rd-generation forked offshoot branches splitting sharply off the main trunk!
        for (int fIdx = 0; fIdx < forkCount; fIdx++) {
            int nodeIdx = 1 + ((fIdx * 3 + Math.abs(snapSeed)) % (anchors - 2));
            float sx = ax[nodeIdx], sy = ay[nodeIdx], sz = az[nodeIdx];
            float ang = fIdx * 2.3999632F + snapSeed * 0.41F;
            float spreadOut = (0.42F + 0.35F * (fIdx % 3)) * Math.min(6.5F, len * 0.18F);
            float fwdAdvance = Math.min(8.0F, len * (0.14F + 0.08F * (fIdx % 3)));
            float bx = sx + dir.x * fwdAdvance + (right.x * Mth.cos(ang) + ortho.x * Mth.sin(ang)) * spreadOut;
            float by = Math.max(0.18F, sy + dir.y * fwdAdvance + (right.y * Mth.cos(ang) + ortho.y * Mth.sin(ang)) * spreadOut);
            float bz = sz + dir.z * fwdAdvance + (right.z * Mth.cos(ang) + ortho.z * Mth.sin(ang)) * spreadOut;
            appendFractalLightningSegments(segs, sx, sy, sz, bx, by, bz,
                    0.58F, 0.12F, 0.92F, 0.18F, snapSeed * 13 + fIdx * 29, 3, spreadOut * 0.28F);

            // 3rd-gen sub-twig off every other branch!
            if (fIdx % 2 == 0) {
                float mx = 0.5F * (sx + bx), my = 0.5F * (sy + by), mz = 0.5F * (sz + bz);
                float subAng = ang + ((fIdx % 4 == 0) ? 0.85F : -0.85F);
                float gx = mx + dir.x * (fwdAdvance * 0.48F) + (right.x * Mth.cos(subAng) + ortho.x * Mth.sin(subAng)) * (spreadOut * 0.55F);
                float gy = Math.max(0.16F, my + dir.y * (fwdAdvance * 0.48F) + (right.y * Mth.cos(subAng) + ortho.y * Mth.sin(subAng)) * (spreadOut * 0.55F));
                float gz = mz + dir.z * (fwdAdvance * 0.48F) + (right.z * Mth.cos(subAng) + ortho.z * Mth.sin(subAng)) * (spreadOut * 0.55F);
                appendFractalLightningSegments(segs, mx, my, mz, gx, gy, gz,
                        0.36F, 0.08F, 0.78F, 0.10F, snapSeed * 17 + fIdx * 43, 2, spreadOut * 0.18F);
            }
        }

        // Ground-crawling spider-arcs radiating from impact point!
        if (groundImpactArcs) {
            for (int g = 0; g < 7; g++) {
                float gaz = g * 0.8976F + snapSeed * 0.29F;
                float gReach = 2.4F + 1.8F * (g % 3);
                float gx = tx + Mth.cos(gaz) * gReach;
                float gy = ty + 0.12F + 0.55F * (g % 2);
                float gz = tz + Mth.sin(gaz) * gReach;
                appendFractalLightningSegments(segs, tx, ty + 0.10F, tz, gx, gy, gz,
                        0.55F, 0.10F, 0.95F, 0.15F, snapSeed * 23 + g * 31, 2, 0.55F);
            }
            drawAnamorphicFlareDual(poseMat, tx, ty + 0.25F, tz, trunkHalfW * 22.0F, coreRgb, outerRgb, envelope * 0.72F);
        }
        // Compact crisp emitter spark at muzzle (NOT a huge 2m orb!)
        drawAnamorphicFlareDual(poseMat, ox, oy, oz, trunkHalfW * 15.0F, coreRgb, outerRgb, envelope * 0.65F);
        drawLightningSegmentsCrisp(poseMat, segs, coreRgb, outerRgb, trunkHalfW, envelope);
    }

    private static void appendFractalLightningSegments(List<float[]> out,
                                                       float x0, float y0, float z0,
                                                       float x1, float y1, float z1,
                                                       float w0, float w1, float a0, float a1,
                                                       int seed, int depth, float amp) {
        if (depth <= 0) {
            out.add(new float[]{x0, y0, z0, x1, y1, z1, 0.5F * (w0 + w1), a0, a1});
            return;
        }
        float h1 = Mth.sin(seed * 12.9898F + depth * 78.233F);
        float h2 = Mth.cos(seed * 39.3467F - depth * 43.121F);
        float h3 = Mth.sin(seed * 73.156F + depth * 19.87F);
        float mx = 0.5F * (x0 + x1) + h1 * amp;
        float my = 0.5F * (y0 + y1) + h2 * amp;
        float mz = 0.5F * (z0 + z1) + h3 * amp * 0.75F;
        float wm = 0.5F * (w0 + w1);
        float am = 0.5F * (a0 + a1);
        appendFractalLightningSegments(out, x0, y0, z0, mx, my, mz, w0, wm, a0, am, seed * 3 + 1, depth - 1, amp * 0.52F);
        appendFractalLightningSegments(out, mx, my, mz, x1, y1, z1, wm, w1, am, a1, seed * 3 + 2, depth - 1, amp * 0.52F);
    }

    /** Camera-aligned + 3D cross-fin razor-sharp high-contrast lightning renderer (white-hot core + tight electric sheath). */
    private static void drawLightningSegmentsCrisp(Matrix4f poseMat, List<float[]> segs, int coreRgb, int outerRgb, float halfW, float alpha) {
        if (segs.isEmpty() || alpha <= 0.01F) return;
        Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(poseMat);
        // Main pass: outer electric color sheath + razor-sharp white-hot core on top!
        drawLightningPassInternal(mv, segs, outerRgb, halfW * 1.75F, alpha * 0.62F);
        drawLightningPassInternal(mv, segs, coreRgb, halfW * 0.85F, Math.min(1.0F, alpha * 1.05F));
        // Tight HDR Glow pass so forks stay crystal-sharp instead of washing out into a blob!
        KaijuPostProcessor.queueGlowTask(depth ->
                drawLightningPassInternal(mv, segs, outerRgb, halfW * 2.15F, Mth.clamp(alpha * 0.88F, 0.0F, 1.0F)));
    }

    private static void drawLightningPassInternal(Matrix4f mv, List<float[]> segs, int rgb, float halfW, float alpha) {
        org.joml.Matrix4fStack mvStack = RenderSystem.getModelViewStack();
        mvStack.pushMatrix();
        mvStack.set(mv);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        float r = ((rgb >> 16) & 0xFF) / 255.0F, g = ((rgb >> 8) & 0xFF) / 255.0F, b = (rgb & 0xFF) / 255.0F;
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (float[] s : segs) {
            float x0 = s[0], y0 = s[1], z0 = s[2], x1 = s[3], y1 = s[4], z1 = s[5];
            float dx = x1 - x0, dy = y1 - y0, dz = z1 - z0;
            float len = Mth.sqrt(dx * dx + dy * dy + dz * dz);
            if (len < 1.0E-4F) continue;
            float tx = dx / len, ty = dy / len, tz = dz / len;
            // Construct two true perpendicular 3D axes n1, n2 orthogonal to segment tangent T!
            float ux = Math.abs(ty) > 0.9F ? 1.0F : 0.0F;
            float uy = Math.abs(ty) > 0.9F ? 0.0F : 1.0F;
            float n1x = ty * 0.0F - tz * uy, n1y = tz * ux - tx * 0.0F, n1z = tx * uy - ty * ux;
            float n1L = Math.max(1.0E-4F, Mth.sqrt(n1x * n1x + n1y * n1y + n1z * n1z));
            n1x /= n1L; n1y /= n1L; n1z /= n1L;
            float n2x = ty * n1z - tz * n1y, n2y = tz * n1x - tx * n1z, n2z = tx * n1y - ty * n1x;

            float w = halfW * s[6];
            float a0 = Mth.clamp(alpha * s[7], 0.0F, 1.0F);
            float a1 = Mth.clamp(alpha * s[8], 0.0F, 1.0F);

            buf.addVertex(x0 - n1x * w, y0 - n1y * w, z0 - n1z * w).setColor(r, g, b, a0);
            buf.addVertex(x0 + n1x * w, y0 + n1y * w, z0 + n1z * w).setColor(r, g, b, a0);
            buf.addVertex(x1 + n1x * w, y1 + n1y * w, z1 + n1z * w).setColor(r, g, b, a1);
            buf.addVertex(x1 - n1x * w, y1 - n1y * w, z1 - n1z * w).setColor(r, g, b, a1);

            buf.addVertex(x0 - n2x * w, y0 - n2y * w, z0 - n2z * w).setColor(r, g, b, a0);
            buf.addVertex(x0 + n2x * w, y0 + n2y * w, z0 + n2z * w).setColor(r, g, b, a0);
            buf.addVertex(x1 + n2x * w, y1 + n2y * w, z1 + n2z * w).setColor(r, g, b, a1);
            buf.addVertex(x1 - n2x * w, y1 - n2y * w, z1 - n2z * w).setColor(r, g, b, a1);
        }
        drawSafe(buf);
        mvStack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
    }

    // =========================================================================
    // ENGINE 3: EXPLICIT 3D FINNED TACTICAL MISSILES (`kiryu:signature`)
    // =========================================================================

    private static void drawKiryu3dMissileSalvo(Matrix4f poseMat, LivingEntity entity,
                                                Vector3f thrL, Vector3f thrR,
                                                float fx, float fz, float rx, float rz,
                                                double ex, double ey, double ez,
                                                float progress, float envelope, float time) {
        Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(poseMat);
        // 8 missiles launched in 4 staggered pairs from Left & Right dorsal/shoulder pods!
        float[][] mCfg = {
                // {fromRight(0/1), launchDelay, lateralSpread, apexBoost, targetRange}
                {0.0F, 0.00F,  2.2F, 6.8F, 17.5F},
                {1.0F, 0.04F, -2.2F, 7.1F, 18.2F},
                {0.0F, 0.14F,  3.8F, 8.2F, 21.5F},
                {1.0F, 0.18F, -3.8F, 8.5F, 22.2F},
                {0.0F, 0.28F,  1.5F, 7.4F, 24.8F},
                {1.0F, 0.32F, -1.5F, 7.6F, 25.4F},
                {0.0F, 0.40F,  3.0F, 8.8F, 19.8F},
                {1.0F, 0.44F, -3.0F, 9.0F, 20.5F}
        };

        List<float[]> exhaustFlames = new ArrayList<>();
        List<float[]> explosionOrbs = new ArrayList<>();
        List<float[]> smokePuffs = new ArrayList<>();

        org.joml.Matrix4fStack mvStack = RenderSystem.getModelViewStack();
        mvStack.pushMatrix();
        mvStack.set(mv);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        BufferBuilder solidBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        for (int m = 0; m < mCfg.length; m++) {
            Vector3f pod = (mCfg[m][0] < 0.5F) ? thrL : thrR;
            float delay = mCfg[m][1];
            if (progress < delay) continue;
            float flightSpan = 0.50F;
            float u = (progress - delay) / flightSpan;

            float lat = mCfg[m][2];
            float apexH = mCfg[m][3];
            float dist = mCfg[m][4];

            float sx = pod.x, sy = pod.y + 0.45F, sz = pod.z;
            float tx = fx * dist + rx * lat * 1.35F;
            float ty = 0.25F;
            float tz = fz * dist + rz * lat * 1.35F;
            float cxM = 0.42F * sx + 0.58F * tx + rx * lat * 0.75F;
            float cyM = Math.max(sy, ty) + apexH;
            float czM = 0.42F * sz + 0.58F * tz + rz * lat * 0.75F;

            // Sample dense non-glowing gray-white propellant smoke contrail along trajectory up to min(u, 1.0)
            float uTrailMax = Math.min(1.0F, u);
            float uTrailMin = Math.max(0.0F, u - 0.58F);
            int smokeSteps = 14;
            for (int s = 0; s < smokeSteps; s++) {
                float fu = Mth.lerp(s / (float) smokeSteps, uTrailMin, uTrailMax);
                float om = 1.0F - fu;
                float px = om * om * sx + 2 * om * fu * cxM + fu * fu * tx;
                float py = om * om * sy + 2 * om * fu * cyM + fu * fu * ty;
                float pz = om * om * sz + 2 * om * fu * czM + fu * fu * tz;
                float age = Math.max(0.0F, u - fu);
                float rad = 0.34F + 1.15F * age;
                float sAlpha = Mth.clamp((1.0F - age / 0.62F) * 0.46F * envelope, 0.0F, 0.48F);
                if (sAlpha > 0.02F) {
                    smokePuffs.add(new float[]{px, py, pz, rad, sAlpha});
                }
            }

            if (u <= 1.0F) {
                // Missile is in-flight: compute exact position & 3D velocity tangent T for 3D finned warhead mesh!
                float om = 1.0F - u;
                float mx = om * om * sx + 2 * om * u * cxM + u * u * tx;
                float my = om * om * sy + 2 * om * u * cyM + u * u * ty;
                float mz = om * om * sz + 2 * om * u * czM + u * u * tz;

                float vx = 2 * om * (cxM - sx) + 2 * u * (tx - cxM);
                float vy = 2 * om * (cyM - sy) + 2 * u * (ty - cyM);
                float vz = 2 * om * (czM - sz) + 2 * u * (tz - czM);
                float vLen = Math.max(1.0E-4F, Mth.sqrt(vx * vx + vy * vy + vz * vz));
                float wx = vx / vLen, wy = vy / vLen, wz = vz / vLen; // Forward axis W

                // Build orthogonal missile roll frame U, V perpendicular to W
                float upX = Math.abs(wy) > 0.92F ? 1.0F : 0.0F;
                float upY = Math.abs(wy) > 0.92F ? 0.0F : 1.0F;
                float ux = upY * wz, uy = -upX * wz, uz = upX * wy - upY * wx;
                float uLen = Math.max(1.0E-4F, Mth.sqrt(ux * ux + uy * uy + uz * uz));
                ux /= uLen; uy /= uLen; uz /= uLen;
                float vxB = wy * uz - wz * uy, vyB = wz * ux - wx * uz, vzB = wx * uy - wy * ux;

                // 1. Metallic light-gray missile cylindrical/box fuselage (1.40m long, 0.23m half-width)
                emitOrientedLitBox(solidBuf, mx, my, mz, ux, uy, uz, vxB, vyB, vzB, wx, wy, wz,
                        0.22F, 0.22F, 0.72F, 0.86F, 0.89F, 0.93F, 1.0F);
                // 2. Crimson tactical warhead collar band near front
                emitOrientedLitBox(solidBuf, mx + wx * 0.46F, my + wy * 0.46F, mz + wz * 0.46F,
                        ux, uy, uz, vxB, vyB, vzB, wx, wy, wz,
                        0.235F, 0.235F, 0.16F, 0.86F, 0.16F, 0.14F, 1.0F);
                // 3. Pointed 3D conical/pyramidal dark-steel nosecone tip (0.58m ahead of fuselage)
                emit3dPyramidNosecone(solidBuf,
                        mx + wx * 0.72F, my + wy * 0.72F, mz + wz * 0.72F,
                        ux, uy, uz, vxB, vyB, vzB, wx, wy, wz,
                        0.22F, 0.58F, 0.26F, 0.28F, 0.32F);
                // 4. Four cruciform 3D swept tail fins + canard control fins!
                emitOrientedLitBox(solidBuf, mx - wx * 0.50F, my - wy * 0.50F, mz - wz * 0.50F,
                        ux, uy, uz, vxB, vyB, vzB, wx, wy, wz,
                        0.66F, 0.045F, 0.24F, 0.34F, 0.38F, 0.44F, 1.0F);
                emitOrientedLitBox(solidBuf, mx - wx * 0.50F, my - wy * 0.50F, mz - wz * 0.50F,
                        ux, uy, uz, vxB, vyB, vzB, wx, wy, wz,
                        0.045F, 0.66F, 0.24F, 0.34F, 0.38F, 0.44F, 1.0F);

                exhaustFlames.add(new float[]{
                        mx - wx * 0.76F, my - wy * 0.76F, mz - wz * 0.76F,
                        -wx, -wy, -wz
                });
            } else {
                // Missile has detonated on ground target! Render staggered fiery ground explosion + flying rock debris!
                float expAge = (u - 1.0F) / 0.36F;
                if (expAge <= 1.0F) {
                    explosionOrbs.add(new float[]{tx, ty, tz, expAge, m});
                }
            }
        }
        drawSafe(solidBuf);

        // Render billowing non-glowing gray-white propellant smoke contrail puffs
        if (!smokePuffs.isEmpty()) {
            RenderSystem.depthMask(false);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, GLOW_SOFT_TEX);
            Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
            var cR = cam.getLeftVector();
            var cU = cam.getUpVector();
            BufferBuilder sBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (float[] sp : smokePuffs) {
                emitBillboardQuad(sBuf, sp[0], sp[1], sp[2], cR.x, cR.y, cR.z, cU.x, cU.y, cU.z,
                        sp[3], sp[3], 0.84F, 0.86F, 0.89F, sp[4]);
            }
            drawSafe(sBuf);
        }

        mvStack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);

        // Render bright orange-white rocket motor exhaust cones at the tail of each flying 3D missile
        for (float[] ef : exhaustFlames) {
            drawVolumetricBeamPass(poseMat, ef[0], ef[1], ef[2], ef[3], ef[4], ef[5],
                    1.55F, 0.22F, 0xFFFFE0, 0xFF5A10, false, time * 2.0F, 0.96F, false);
        }

        // Render staggered fiery ground explosions + 3D rock shrapnel
        for (float[] exOrb : explosionOrbs) {
            float ix = exOrb[0], iy = exOrb[1], iz = exOrb[2], age = exOrb[3];
            float eEnv = Mth.sin(age * Mth.PI);
            float rad = 1.15F + 2.35F * age;
            drawIcosphereOrbDual(poseMat, ix, iy + 0.65F, iz, rad, 0xFFF6C4, 0xFF480C, 0.92F * eEnv, time + exOrb[4], 0.16F * rad, false);
            drawKineticDebrisAndDust(poseMat, ix, 0.22F, iz, fx, fz, rx, rz,
                    4.8F, 10, 0.28F, 0x4A423A, 0x6E645A, age, eEnv, 700 + (int) exOrb[4] * 19, false, false);
            KaijuDecalManager.queueGroundLight(ex + ix, ey + 0.5D, ez + iz, 8.5F, 0xFF5812, 0.65F * eEnv);
        }
    }

    private static void emit3dPyramidNosecone(BufferBuilder buf,
                                              float bx, float by, float bz,
                                              float ux, float uy, float uz,
                                              float vx, float vy, float vz,
                                              float wx, float wy, float wz,
                                              float halfBase, float tipLen,
                                              float r, float g, float b) {
        float tx = bx + wx * tipLen, ty = by + wy * tipLen, tz = bz + wz * tipLen;
        float[] cx = new float[4], cy = new float[4], cz = new float[4];
        float[][] signs = {{-1, -1}, {1, -1}, {1, 1}, {-1, 1}};
        for (int i = 0; i < 4; i++) {
            float su = signs[i][0] * halfBase, sv = signs[i][1] * halfBase;
            cx[i] = bx + ux * su + vx * sv;
            cy[i] = by + uy * su + vy * sv;
            cz[i] = bz + uz * su + vz * sv;
        }
        float[] sh = {0.72F, 0.86F, 1.00F, 0.68F};
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            float fr = Math.min(1.0F, r * sh[i]), fg = Math.min(1.0F, g * sh[i]), fb = Math.min(1.0F, b * sh[i]);
            buf.addVertex(cx[i], cy[i], cz[i]).setColor(fr, fg, fb, 1.0F);
            buf.addVertex(cx[j], cy[j], cz[j]).setColor(fr, fg, fb, 1.0F);
            buf.addVertex(tx, ty, tz).setColor(fr, fg, fb, 1.0F);
            buf.addVertex(tx, ty, tz).setColor(fr, fg, fb, 1.0F);
        }
    }

    // =========================================================================
    // ENGINE 4: DISCRETE 3D BALLISTIC PHYSICAL PROJECTILES (NAPALM / ACID / TAR)
    // =========================================================================

    private static void draw3dBallisticProjectiles(Matrix4f poseMat,
                                                   Vector3f originA, Vector3f originB,
                                                   float fx, float fy, float fz, float rx, float rz,
                                                   double ex, double ey, double ez,
                                                   int count, float maxRange, float projRadius,
                                                   int bodyRgb, int accentRgb, boolean fieryCore,
                                                   float progress, float envelope, float time, int seed) {
        Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(poseMat);
        org.joml.Matrix4fStack mvStack = RenderSystem.getModelViewStack();
        mvStack.pushMatrix();
        mvStack.set(mv);
        RenderSystem.applyModelViewMatrix();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        float br = ((bodyRgb >> 16) & 0xFF) / 255.0F, bg = ((bodyRgb >> 8) & 0xFF) / 255.0F, bb = (bodyRgb & 0xFF) / 255.0F;
        float ar = ((accentRgb >> 16) & 0xFF) / 255.0F, ag = ((accentRgb >> 8) & 0xFF) / 255.0F, ab = (accentRgb & 0xFF) / 255.0F;

        List<float[]> fireCores = new ArrayList<>();
        List<float[]> impacts = new ArrayList<>();
        List<float[]> trailPuffs = new ArrayList<>();

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < count; i++) {
            Vector3f src = (originB != null && (i % 2 == 1)) ? originB : originA;
            float delay = (i / (float) Math.max(1, count)) * 0.52F;
            if (progress < delay) continue;
            float u = (progress - delay) / 0.46F;
            float lat = ((i % 5) - 2.0F) * 0.95F;
            float dist = maxRange * (0.62F + 0.36F * ((i * 3) % 4) / 3.0F);
            float tx = src.x + fx * dist + rx * lat;
            float ty = 0.24F;
            float tz = src.z + fz * dist + rz * lat;
            float cxM = 0.5F * (src.x + tx);
            float cyM = Math.max(src.y, ty) + 3.2F + 1.2F * (i % 3);
            float czM = 0.5F * (src.z + tz);

            float uCap = Math.min(1.0F, u);
            for (int tr = 1; tr <= 5; tr++) {
                float fu = Math.max(0.0F, uCap - tr * 0.065F);
                float omT = 1.0F - fu;
                trailPuffs.add(new float[]{
                        omT * omT * src.x + 2 * omT * fu * cxM + fu * fu * tx,
                        omT * omT * src.y + 2 * omT * fu * cyM + fu * fu * ty,
                        omT * omT * src.z + 2 * omT * fu * czM + fu * fu * tz,
                        projRadius * (0.55F + 0.18F * tr),
                        Mth.clamp(envelope * (0.42F - 0.06F * tr), 0.0F, 0.42F)
                });
            }

            if (u <= 1.0F) {
                float om = 1.0F - u;
                float px = om * om * src.x + 2 * om * u * cxM + u * u * tx;
                float py = om * om * src.y + 2 * om * u * cyM + u * u * ty;
                float pz = om * om * src.z + 2 * om * u * czM + u * u * tz;
                float spinA = u * 7.5F + i * 1.7F;
                float spinB = u * 5.8F + i * 2.3F;
                // Compound irregular 3D boulder/globule cluster (2 intersecting rotated cuboids!)
                emitTumbledLitBox(buf, px, py, pz, projRadius, projRadius * 0.82F, projRadius * 0.90F, spinA, spinB, br, bg, bb, 0.96F);
                emitTumbledLitBox(buf, px, py, pz, projRadius * 0.76F, projRadius * 1.04F, projRadius * 0.78F, spinB + 0.8F, spinA + 0.6F, ar, ag, ab, 0.92F);
                if (fieryCore) {
                    fireCores.add(new float[]{px, py, pz, projRadius * 1.15F});
                }
            } else {
                float impAge = (u - 1.0F) / 0.34F;
                if (impAge <= 1.0F) {
                    impacts.add(new float[]{tx, ty, tz, impAge, i});
                }
            }
        }
        drawSafe(buf);

        if (!trailPuffs.isEmpty()) {
            RenderSystem.depthMask(false);
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, GLOW_SOFT_TEX);
            Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
            var cR = cam.getLeftVector();
            var cU = cam.getUpVector();
            BufferBuilder tBuf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            for (float[] tp : trailPuffs) {
                emitBillboardQuad(tBuf, tp[0], tp[1], tp[2], cR.x, cR.y, cR.z, cU.x, cU.y, cU.z,
                        tp[3], tp[3], ar, ag, ab, tp[4]);
            }
            drawSafe(tBuf);
        }

        mvStack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);

        for (float[] fc : fireCores) {
            drawIcosphereOrbDual(poseMat, fc[0], fc[1], fc[2], fc[3], 0xFFF6B8, 0xFF480C, 0.85F * envelope, time, 0.08F, false);
        }
        for (float[] imp : impacts) {
            float ix = imp[0], iy = imp[1], iz = imp[2], age = imp[3];
            float iEnv = Mth.sin(age * Mth.PI);
            if (fieryCore) {
                drawIcosphereOrbDual(poseMat, ix, iy + 0.45F, iz, projRadius * (1.2F + 2.2F * age),
                        0xFFF4B2, 0xFF480C, 0.88F * iEnv, time + imp[4], 0.14F, false);
                KaijuDecalManager.queueGroundLight(ex + ix, ey + 0.4D, ez + iz, 6.5F, 0xFF480C, 0.55F * iEnv);
            }
            drawKineticDebrisAndDust(poseMat, ix, 0.20F, iz, fx, fz, rx, rz,
                    3.8F, 8, projRadius * 0.45F, bodyRgb, accentRgb, age, iEnv, seed + (int) imp[4] * 17, false, false);
        }
    }

    // =========================================================================
    // v9.8 CANON PER-TITAN DISPATCH (`16 / 16` TITANS)
    // =========================================================================

    private static boolean renderCanonFlagshipVfx(Matrix4f poseMat, LivingEntity entity,
                                                  String entityId, String action, KaijuVfxProfile.Spec spec,
                                                  Vector3f[] sockets, Vector3f[] dirs,
                                                  float ox, float oy, float oz,
                                                  float fx, float fy, float fz, float rx, float rz,
                                                  double ex, double ey, double ez,
                                                  float partialTick, int elapsedTicks,
                                                  float time, float progress, float envelope) {
        // 1. GODZILLA — Pure Physical Melee (bite/claw/stomp/tail) + True Cherenkov Atomic Breath & Nuclear Pulse!
        if ("godzilla".equals(entityId)) {
            if ("atomic_breath".equals(action)) {
                Vector3f dir = slotDir(dirs, 0, fx, fy, fz);
                float hitDist = raycastBeamLength(entity, partialTick, ox, oy, oz, dir.x, dir.y, dir.z, spec.range());
                boolean hit = hitDist < spec.range() - 0.5F;
                drawVolumetricBeamPass(poseMat, ox, oy, oz, dir.x, dir.y, dir.z, hitDist,
                        spec.radius(), spec.coreRgb(), spec.outerRgb(), false, time, envelope, hit);
                for (float side : new float[]{-1.0F, 1.0F}) {
                    float jx = ox + rx * side * 0.65F - dir.x * 0.25F;
                    float jy = oy - 0.15F;
                    float jz = oz + rz * side * 0.65F - dir.z * 0.25F;
                    Vector3f bDir = new Vector3f(rx * side * 1.25F - dir.x * 0.85F, 0.24F, rz * side * 1.25F - dir.z * 0.85F).normalize();
                    drawVolumetricBeamPass(poseMat, jx, jy, jz, bDir.x, bDir.y, bDir.z, 2.2F,
                            spec.radius() * 0.34F, spec.coreRgb(), spec.outerRgb(), false, time + side, envelope * 0.78F, false);
                }
                queueBeamGroundLighting(ex, ey, ez, ox, oy, oz, dir, hitDist, spec.radius(), spec.coreRgb(), spec.outerRgb(), envelope, hit, false, elapsedTicks);
                return true;
            }
            if ("nuclear_pulse".equals(action)) {
                float r = Math.max(2.8F, spec.range() * (0.20F + 0.80F * progress));
                float bodyH = entity.getBbHeight();
                List<float[]> cinders = new ArrayList<>();
                for (int k = 0; k < 14; k++) {
                    float az = k * 2.39996F + Mth.sin(k * 1.7F) * 0.35F;
                    float el = -0.15F + 0.22F * (k % 4);
                    Vector3f pDir = new Vector3f(Mth.cos(el) * Mth.cos(az), Mth.sin(el) + 0.20F, Mth.cos(el) * Mth.sin(az)).normalize();
                    float srcY = bodyH * (0.32F + 0.44F * ((k * 3) % 5) / 4.0F);
                    float pLen = r * (0.48F + 0.34F * ((k * 5) % 4) / 3.0F);
                    drawVolumetricBeamPass(poseMat, pDir.x * 0.9F, srcY, pDir.z * 0.9F,
                            pDir.x, pDir.y, pDir.z, pLen, 0.92F + 0.22F * (k % 3),
                            spec.coreRgb(), spec.outerRgb(), false, time + k * 1.4F, envelope * 0.84F, false);
                    float cf = ((time * 0.08F + k * 0.19F) % 0.85F) + 0.15F;
                    float cx0 = pDir.x * (pLen * cf), cy0 = Math.max(0.2F, srcY + pDir.y * (pLen * cf)), cz0 = pDir.z * (pLen * cf);
                    cinders.add(new float[]{cx0, cy0, cz0, cx0 + pDir.x * 0.95F, cy0 + pDir.y * 0.95F + 0.3F, cz0 + pDir.z * 0.95F, 1.0F, 0.95F, 0.25F});
                }
                drawLineSegmentsDual(poseMat, cinders, spec.coreRgb(), spec.outerRgb(), 0.055F, envelope);
                KaijuDecalManager.queueGroundLight(ex, ey + 0.6D, ez, r * 1.15F, spec.outerRgb(), 0.80F * envelope);
                return true;
            }
            if ("claw_combo".equals(action)) {
                drawPhysicalAirShearArc(poseMat, ox, oy, oz, fx, fz, rx, rz, 5.2F, 2.0F, -28.0F, 0xE2E8EE, progress, envelope);
                drawKineticDebrisAndDust(poseMat, fx * 4.6F, 0.22F, fz * 4.6F, fx, fz, rx, rz, 4.5F, 10, 0.24F, 0x6E6254, 0x9A8B78, progress, envelope * 0.75F, 101, true, false);
                return true;
            }
            if ("bite_lunge".equals(action)) {
                drawNonGlowingMistStream(poseMat, ox, oy, oz, fx, -0.10F, fz, 3.6F, 0.65F, 0xDCE4EC, envelope * 0.32F, time);
                drawKineticDebrisAndDust(poseMat, fx * 5.2F, 0.22F, fz * 5.2F, fx, fz, rx, rz, 4.8F, 10, 0.26F, 0x6E6254, 0x9A8B78, progress, envelope * 0.80F, 102, true, false);
                return true;
            }
            if ("stomp".equals(action)) {
                drawKineticDebrisAndDust(poseMat, ox, 0.20F, oz, fx, fz, rx, rz, 8.2F, 22, 0.38F, 0x64584A, 0x968672, progress, envelope, 103, false, true);
                return true;
            }
            if ("tail_sweep".equals(action)) {
                drawPhysicalAirShearArc(poseMat, 0.0F, 2.4F, 0.0F, fx, fz, rx, rz, 10.5F, 2.65F, 6.0F, 0xDCD6CC, progress, envelope);
                drawKineticDebrisAndDust(poseMat, fx * 4.0F, 0.20F, fz * 4.0F, fx, fz, rx, rz, 8.8F, 18, 0.34F, 0x6A5E50, 0x988874, progress, envelope, 104, true, true);
                return true;
            }
        }

        // 2. KONG — Pure Physical Brawler on attack/heavy_attack/sweep_attack/leap_slam; Dorsal-Axe Cyan Energy ONLY on signature & special_attack!
        if ("kong".equals(entityId)) {
            Vector3f axe = slotPos(sockets, 0, fx * 3.5F, 4.2F, fz * 3.5F);
            if ("attack".equals(action) || "heavy_attack".equals(action) || "leap_slam".equals(action)) {
                boolean heavy = !"attack".equals(action);
                drawPhysicalAirShearArc(poseMat, fx * 2.2F, 4.8F, fz * 2.2F, fx, fz, rx, rz, heavy ? 6.8F : 5.2F, 1.9F, 68.0F, 0xE0DCD4, progress, envelope * 0.85F);
                drawKineticDebrisAndDust(poseMat, axe.x, 0.22F, axe.z, fx, fz, rx, rz,
                        heavy ? 9.5F : 6.0F, heavy ? 24 : 14, heavy ? 0.42F : 0.30F,
                        0x5E5042, 0x94826C, progress, envelope, heavy ? 202 : 201, true, heavy);
                return true;
            }
            if ("sweep_attack".equals(action)) {
                drawPhysicalAirShearArc(poseMat, fx * 1.8F, 3.8F, fz * 1.8F, fx, fz, rx, rz, 6.8F, 2.35F, 18.0F, 0xE2DDD4, progress, envelope);
                drawKineticDebrisAndDust(poseMat, fx * 4.2F, 0.22F, fz * 4.2F, fx, fz, rx, rz, 7.0F, 16, 0.32F, 0x5E5042, 0x94826C, progress, envelope * 0.90F, 203, true, false);
                return true;
            }
            if ("signature".equals(action)) {
                drawIcosphereOrbDual(poseMat, axe.x, axe.y, axe.z, 0.72F, spec.coreRgb(), spec.outerRgb(), 0.92F * envelope, time, 0.10F, false);
                float[][] jets = {{-0.86F, 0.34F, 4.4F}, {0.84F, 0.44F, 4.6F}, {-0.44F, 0.82F, 3.8F}, {0.52F, 0.74F, 4.0F}};
                for (int j = 0; j < jets.length; j++) {
                    Vector3f jd = new Vector3f(rx * jets[j][0] - fx * 0.22F, jets[j][1], rz * jets[j][0] - fz * 0.22F).normalize();
                    drawVolumetricBeamPass(poseMat, axe.x, axe.y, axe.z, jd.x, jd.y, jd.z, jets[j][2], 0.32F, spec.coreRgb(), spec.outerRgb(), false, time + j * 1.9F, envelope * 0.85F, false);
                }
                KaijuDecalManager.queueGroundLight(ex + axe.x, ey + 0.6D, ez + axe.z, 11.0F, spec.outerRgb(), 0.58F * envelope);
                return true;
            }
            if ("special_attack".equals(action)) {
                drawIcosphereOrbDual(poseMat, axe.x, axe.y, axe.z, 0.82F, spec.coreRgb(), spec.outerRgb(), 0.95F * envelope, time, 0.12F, false);
                drawTexturedSlashDual(poseMat, fx * 2.4F, 5.2F, fz * 2.4F, fx, fz, rx, rz,
                        7.2F, 2.2F, 2.25F, 76.0F, spec.coreRgb(), spec.outerRgb(), progress, envelope, time);
                drawKineticDebrisAndDust(poseMat, fx * 5.2F, 0.22F, fz * 5.2F, fx, fz, rx, rz,
                        8.8F, 20, 0.38F, 0x5A4E42, 0x8E7E6A, progress, envelope, 206, true, true);
                KaijuDecalManager.queueGroundLight(ex + axe.x, ey + 0.6D, ez + axe.z, 14.0F, spec.outerRgb(), 0.68F * envelope);
                return true;
            }
        }

        // 3. DESTOROYAH — Physical claw/leap + Horn Laser Katana (`heavy_attack`) + Micro-Oxygen Beams (`signature`/`special_attack`)
        if ("destoroyah".equals(entityId)) {
            if ("attack".equals(action) || "leap_slam".equals(action)) {
                boolean leap = "leap_slam".equals(action);
                if (!leap) {
                    drawPhysicalAirShearArc(poseMat, ox, oy, oz, fx, fz, rx, rz, 5.6F, 2.0F, 34.0F, 0xE2DCE6, progress, envelope);
                }
                drawKineticDebrisAndDust(poseMat, fx * 4.8F, 0.22F, fz * 4.8F, fx, fz, rx, rz,
                        leap ? 9.0F : 5.2F, leap ? 20 : 12, leap ? 0.38F : 0.26F, 0x62565E, 0x8E8088, progress, envelope, 301, !leap, leap);
                return true;
            }
            if ("sweep_attack".equals(action)) {
                Vector3f tip = slotPos(sockets, 3, fx * 5.0F, 3.5F, fz * 5.0F);
                drawPhysicalAirShearArc(poseMat, 0.0F, 2.6F, 0.0F, fx, fz, rx, rz, 8.8F, 2.45F, 8.0F, 0xE0D8E4, progress, envelope);
                drawKineticDebrisAndDust(poseMat, tip.x, 0.22F, tip.z, fx, fz, rx, rz, 6.8F, 14, 0.30F, 0x62565E, 0x8E8088, progress, envelope, 303, true, false);
                return true;
            }
            if ("heavy_attack".equals(action)) {
                Vector3f horn = slotPos(sockets, 1, fx * 5.0F, entity.getBbHeight() * 0.85F, fz * 5.0F);
                Vector3f kDir = new Vector3f(fx + rx * 0.06F, -0.28F, fz + rz * 0.06F).normalize();
                drawVolumetricBeamPass(poseMat, horn.x, horn.y, horn.z, kDir.x, kDir.y, kDir.z, 9.5F,
                        0.28F, spec.coreRgb(), spec.outerRgb(), false, time, envelope, false);
                drawTexturedSlashDual(poseMat, fx * 3.2F, entity.getBbHeight() * 0.58F, fz * 3.2F, fx, fz, rx, rz,
                        7.6F, 1.9F, 2.15F, 76.0F, spec.coreRgb(), spec.outerRgb(), progress, envelope * 0.90F, time);
                KaijuDecalManager.queueGroundLight(ex + horn.x + kDir.x * 6.0D, ey + 0.6D, ez + horn.z + kDir.z * 6.0D, 12.0F, spec.outerRgb(), 0.60F * envelope);
                return true;
            }
            if ("signature".equals(action)) {
                Vector3f core = slotPos(sockets, 2, fx * 4.5F, entity.getBbHeight() * 0.64F, fz * 4.5F);
                Vector3f dir = new Vector3f(fx, -0.06F, fz).normalize();
                drawIcosphereOrbDual(poseMat, core.x, core.y, core.z, 0.85F, spec.coreRgb(), spec.outerRgb(), 0.94F * envelope, time * 1.4F, 0.16F, false);
                float hitDist = raycastBeamLength(entity, partialTick, core.x, core.y, core.z, dir.x, dir.y, dir.z, spec.range());
                boolean hit = hitDist < spec.range() - 0.5F;
                drawVolumetricBeamPass(poseMat, core.x, core.y, core.z, dir.x, dir.y, dir.z, hitDist,
                        spec.radius(), spec.coreRgb(), spec.outerRgb(), false, time, envelope, hit);
                queueBeamGroundLighting(ex, ey, ez, core.x, core.y, core.z, dir, hitDist, spec.radius(), spec.coreRgb(), spec.outerRgb(), envelope, hit, false, elapsedTicks);
                return true;
            }
            if ("special_attack".equals(action)) {
                Vector3f mouth = slotPos(sockets, 0, ox, oy, oz);
                Vector3f dir = slotDir(dirs, 0, fx, fy, fz);
                float hitDist = raycastBeamLength(entity, partialTick, mouth.x, mouth.y, mouth.z, dir.x, dir.y, dir.z, spec.range());
                boolean hit = hitDist < spec.range() - 0.5F;
                drawVolumetricBeamPass(poseMat, mouth.x, mouth.y, mouth.z, dir.x, dir.y, dir.z, hitDist,
                        spec.radius(), 0xEBA0EB, spec.outerRgb(), false, time, envelope * 0.78F, hit);
                queueBeamGroundLighting(ex, ey, ez, mouth.x, mouth.y, mouth.z, dir, hitDist, spec.radius(), spec.coreRgb(), spec.outerRgb(), envelope, hit, false, elapsedTicks);
                return true;
            }
        }

        // 4. GIGAN — Metallic Steel Scythe Hooks & Buzzsaw Friction Sparks (ZERO neon sword beams!) + Visor Scatter Laser (`special_attack`)
        if ("gigan".equals(entityId)) {
            Vector3f visor = slotPos(sockets, 0, ox, oy, oz);
            Vector3f saw = slotPos(sockets, 1, fx * 2.8F, entity.getBbHeight() * 0.48F, fz * 2.8F);
            Vector3f hookL = slotPos(sockets, 3, fx * 3.8F + rx * 2.2F, entity.getBbHeight() * 0.48F, fz * 3.8F + rz * 2.2F);
            Vector3f hookR = slotPos(sockets, 4, fx * 3.8F - rx * 2.2F, entity.getBbHeight() * 0.48F, fz * 3.8F - rz * 2.2F);

            if ("attack".equals(action) || "sweep_attack".equals(action) || "signature".equals(action) || "leap_slam".equals(action)) {
                drawPhysicalAirShearArc(poseMat, fx * 2.6F, hookR.y, fz * 2.6F, fx, fz, rx, rz,
                        "sweep_attack".equals(action) ? 6.4F : 5.2F, 2.15F, 28.0F, 0xE6EEF6, progress, envelope);
                if ("signature".equals(action)) {
                    drawPhysicalAirShearArc(poseMat, fx * 2.6F, hookL.y, fz * 2.6F, fx, fz, rx, rz,
                            5.4F, 2.15F, -28.0F, 0xE6EEF6, progress, envelope);
                }
                // Crisp metallic friction sparks (compact white-amber sparks, zero red glow light!)
                List<float[]> sparks = new ArrayList<>();
                for (int sp = 0; sp < 16; sp++) {
                    Vector3f hk = (sp % 2 == 0) ? hookR : hookL;
                    float fd = ((sp * 0.17F + time * 0.18F) % 0.85F) + 0.08F;
                    float ang = sp * 2.39996F;
                    float x0 = hk.x + fx * (1.2F * fd) + Mth.cos(ang) * 0.85F * fd;
                    float y0 = Math.max(0.2F, hk.y + Mth.sin(ang) * 0.65F * fd);
                    float z0 = hk.z + fz * (1.2F * fd) + Mth.sin(ang) * 0.85F * fd;
                    sparks.add(new float[]{x0, y0, z0, x0 + fx * 0.45F, y0 - 0.18F, z0 + fz * 0.45F, 1.0F, 0.92F, 0.15F});
                }
                drawLineSegmentsDual(poseMat, sparks, 0xFFFBE0, 0xFF7A18, 0.032F, envelope * 0.85F);
                drawKineticDebrisAndDust(poseMat, fx * 4.2F, 0.22F, fz * 4.2F, fx, fz, rx, rz,
                        "leap_slam".equals(action) ? 8.2F : 4.8F, 12, 0.26F, 0x685C50, 0x968876, progress, envelope * 0.85F, 401, true, "leap_slam".equals(action));
                return true;
            }
            if ("heavy_attack".equals(action)) {
                List<float[]> segs = new ArrayList<>();
                for (int sp = 0; sp < 52; sp++) {
                    boolean upJet = (sp % 2 == 0);
                    float fd = ((sp * 0.19F + time * 0.16F) % 0.95F) + 0.05F;
                    float spread = ((sp % 7) - 3) * 0.34F;
                    float vx = fx * (1.6F + (sp % 4) * 0.45F) + rx * spread;
                    float vy = upJet ? (1.8F + (sp % 5) * 0.48F) : -(1.4F + (sp % 4) * 0.42F);
                    float vz = fz * (1.6F + (sp % 4) * 0.45F) + rz * spread;
                    float bx = saw.x + fx * 0.35F, by = saw.y + (upJet ? 1.0F : -1.1F), bz = saw.z + fz * 0.35F;
                    float x0 = bx + vx * fd * 0.72F, y0 = Math.max(0.12F, by + vy * fd * 0.72F - 0.5F * fd * fd), z0 = bz + vz * fd * 0.72F;
                    float x1 = bx + vx * fd * 0.96F, y1 = Math.max(0.12F, by + vy * fd * 0.96F - 0.8F * fd * fd), z1 = bz + vz * fd * 0.96F;
                    segs.add(new float[]{x0, y0, z0, x1, y1, z1, 0.9F, 1.0F - 0.5F * fd, 0.18F});
                }
                drawLineSegmentsDual(poseMat, segs, 0xFFFCE0, 0xFF7814, 0.038F, envelope);
                drawKineticDebrisAndDust(poseMat, saw.x + fx * 1.5F, 0.22F, saw.z + fz * 1.5F, fx, fz, rx, rz, 4.5F, 10, 0.24F, 0x665A4E, 0x928472, progress, envelope * 0.75F, 402, true, false);
                return true;
            }
            if ("special_attack".equals(action)) {
                Vector3f dir = slotDir(dirs, 0, fx, fy, fz);
                drawIcosphereOrbDual(poseMat, visor.x, visor.y, visor.z, 0.36F, 0xFFF2AA, spec.outerRgb(), 0.95F * envelope, time * 1.4F, 0.05F, false);
                Vector3f upRef = Math.abs(dir.y) > 0.9F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
                Vector3f n1 = new Vector3f(dir).cross(upRef).normalize();
                Vector3f n2 = new Vector3f(n1).cross(dir).normalize();
                float[][] offs = {{0.0F, 0.0F}, {-0.15F, 0.06F}, {0.16F, 0.05F}, {-0.13F, -0.09F}, {0.14F, -0.10F}};
                for (int r = 0; r < offs.length; r++) {
                    Vector3f sd = new Vector3f(dir).fma(offs[r][0], n1).fma(offs[r][1], n2).normalize();
                    float dSub = raycastBeamLength(entity, partialTick, visor.x, visor.y, visor.z, sd.x, sd.y, sd.z, spec.range() * 0.88F);
                    boolean hit = dSub < spec.range() * 0.86F;
                    drawVolumetricBeamPass(poseMat, visor.x, visor.y, visor.z, sd.x, sd.y, sd.z, dSub,
                            r == 0 ? 0.24F : 0.17F, spec.coreRgb(), spec.outerRgb(), false, time + r * 1.7F, envelope * 0.92F, hit);
                }
                queueBeamGroundLighting(ex, ey, ez, visor.x, visor.y, visor.z, dir, spec.range() * 0.75F, spec.radius(), spec.coreRgb(), spec.outerRgb(), envelope, true, false, elapsedTicks);
                return true;
            }
        }

        // 5. TYPE-3 KIRYU — Compact 1.45m Forearm Plasma-Tonfa + Explicit 8-Missile 3D Salvo (`signature`) + Absolute Zero (`special_attack`)!
        if ("kiryu".equals(entityId)) {
            Vector3f chest = slotPos(sockets, 0, ox, oy, oz);
            Vector3f wristR = slotPos(sockets, 2, fx * 3.8F - rx * 2.2F, entity.getBbHeight() * 0.52F, fz * 3.8F - rz * 2.2F);
            Vector3f thrL = slotPos(sockets, 3, rx * 1.8F - fx * 1.5F, entity.getBbHeight() * 0.72F, rz * 1.8F - fz * 1.5F);
            Vector3f thrR = slotPos(sockets, 4, -rx * 1.8F - fx * 1.5F, entity.getBbHeight() * 0.72F, -rz * 1.8F - fz * 1.5F);

            if ("attack".equals(action) || "heavy_attack".equals(action)) {
                // Compact 1.45m / 1.75m Forearm High-Frequency Twin Plasma Blade (NOT an 8.5m wrist laser!)
                float bladeLen = "heavy_attack".equals(action) ? 1.75F : 1.45F;
                Vector3f bDir = slotDir(dirs, 2, fx, -0.05F, fz);
                for (float prong : new float[]{-0.14F, 0.14F}) {
                    drawVolumetricBeamPass(poseMat, wristR.x + rx * prong, wristR.y, wristR.z + rz * prong,
                            bDir.x, bDir.y, bDir.z, bladeLen, 0.11F, 0xF4FFFF, 0x28D4FF, false, time, envelope, false);
                }
                // Metallic plasma-contact sparks & physical air shear!
                List<float[]> sparks = new ArrayList<>();
                float tipX = wristR.x + bDir.x * bladeLen, tipY = wristR.y + bDir.y * bladeLen, tipZ = wristR.z + bDir.z * bladeLen;
                for (int sp = 0; sp < 14; sp++) {
                    float fd = ((sp * 0.19F + time * 0.22F) % 0.85F) + 0.08F;
                    float ang = sp * 2.39996F;
                    float sx = tipX + Mth.cos(ang) * 0.95F * fd;
                    float sy = Math.max(0.2F, tipY + Mth.sin(ang) * 0.75F * fd);
                    float sz = tipZ + Mth.sin(ang) * 0.95F * fd;
                    sparks.add(new float[]{tipX, tipY, tipZ, sx, sy, sz, 1.0F, 0.95F, 0.15F});
                }
                drawLineSegmentsDual(poseMat, sparks, 0xFFFFFF, 0x38D8FF, 0.030F, envelope * 0.90F);
                if ("heavy_attack".equals(action)) {
                    Vector3f jL = new Vector3f(-fx * 0.85F + rx * 0.18F, -0.25F, -fz * 0.85F + rz * 0.18F).normalize();
                    Vector3f jR = new Vector3f(-fx * 0.85F - rx * 0.18F, -0.25F, -fz * 0.85F - rz * 0.18F).normalize();
                    drawVolumetricBeamPass(poseMat, thrL.x, thrL.y, thrL.z, jL.x, jL.y, jL.z, 2.2F, 0.22F, 0xEEFCFF, 0x2A84FF, false, time, envelope * 0.82F, false);
                    drawVolumetricBeamPass(poseMat, thrR.x, thrR.y, thrR.z, jR.x, jR.y, jR.z, 2.2F, 0.22F, 0xEEFCFF, 0x2A84FF, false, time + 1.3F, envelope * 0.82F, false);
                    drawKineticDebrisAndDust(poseMat, fx * 3.6F, 0.22F, fz * 3.6F, fx, fz, rx, rz, 5.2F, 12, 0.26F, 0x685E54, 0x988C7E, progress, envelope * 0.80F, 502, true, false);
                }
                return true;
            }
            if ("sweep_attack".equals(action)) {
                drawPhysicalAirShearArc(poseMat, 0.0F, 2.4F, 0.0F, fx, fz, rx, rz, 9.2F, 2.55F, 6.0F, 0xE2E8F0, progress, envelope);
                drawKineticDebrisAndDust(poseMat, fx * 3.8F, 0.20F, fz * 3.8F, fx, fz, rx, rz, 7.6F, 16, 0.30F, 0x685E54, 0x988C7E, progress, envelope, 503, true, false);
                return true;
            }
            if ("leap_slam".equals(action)) {
                if (progress < 0.65F) {
                    Vector3f jL = new Vector3f(-fx * 0.45F + rx * 0.16F, -0.86F, -fz * 0.45F + rz * 0.16F).normalize();
                    Vector3f jR = new Vector3f(-fx * 0.45F - rx * 0.16F, -0.86F, -fz * 0.45F - rz * 0.16F).normalize();
                    drawVolumetricBeamPass(poseMat, thrL.x, thrL.y, thrL.z, jL.x, jL.y, jL.z, 3.2F, 0.28F, 0xEEFCFF, 0x2C8AFF, false, time, envelope * 0.88F, false);
                    drawVolumetricBeamPass(poseMat, thrR.x, thrR.y, thrR.z, jR.x, jR.y, jR.z, 3.2F, 0.28F, 0xEEFCFF, 0x2C8AFF, false, time + 1.5F, envelope * 0.88F, false);
                }
                if (progress > 0.42F) {
                    float landP = (progress - 0.42F) / 0.58F;
                    drawKineticDebrisAndDust(poseMat, fx * 3.5F, 0.20F, fz * 3.5F, fx, fz, rx, rz, 8.4F, 20, 0.34F, 0x685E54, 0x988C7E, landP, envelope, 504, false, true);
                }
                return true;
            }
            if ("signature".equals(action)) {
                // Dedicated MFS-3 Back-Pod 8-Missile 3D Ripple Salvo (ZERO mouth laser!)
                drawKiryu3dMissileSalvo(poseMat, entity, thrL, thrR, fx, fz, rx, rz, ex, ey, ez, progress, envelope, time);
                return true;
            }
            if ("special_attack".equals(action)) {
                Vector3f dir = computeAimDir(fx, fy - 0.04F, fz, dirs != null && dirs.length > 0 ? dirs[0] : null);
                float mainDist = raycastBeamLength(entity, partialTick, chest.x, chest.y, chest.z, dir.x, dir.y, dir.z, spec.range());
                boolean hit = mainDist < spec.range() - 0.5F;
                drawVolumetricBeamPass(poseMat, chest.x, chest.y, chest.z, dir.x, dir.y, dir.z, mainDist,
                        spec.radius() * 0.92F, spec.coreRgb(), spec.outerRgb(), false, time, envelope, hit);
                drawNonGlowingMistStream(poseMat, chest.x, chest.y, chest.z, dir.x, dir.y, dir.z, Math.min(20.0F, mainDist), 1.45F, 0xE6F6FF, envelope * 0.42F, time);
                queueBeamGroundLighting(ex, ey, ez, chest.x, chest.y, chest.z, dir, mainDist, spec.radius() * 1.25F, spec.coreRgb(), spec.outerRgb(), envelope, hit, true, elapsedTicks);
                return true;
            }
        }

        // 6. KING GHIDORAH — Crystal-Clear Multi-Forked Golden Gravity Lightning (`special_attack` & `signature`), Physical Hurricane Dust Melee!
        if ("king_ghidorah".equals(entityId)) {
            Vector3f hL = slotPos(sockets, 0, fx * 15.0F + rx * 6.5F, entity.getBbHeight() * 0.78F, fz * 15.0F + rz * 6.5F);
            Vector3f hC = slotPos(sockets, 1, fx * 16.0F, entity.getBbHeight() * 0.88F, fz * 16.0F);
            Vector3f hR = slotPos(sockets, 2, fx * 15.0F - rx * 6.5F, entity.getBbHeight() * 0.78F, fz * 15.0F - rz * 6.5F);
            Vector3f wL = slotPos(sockets, 3, rx * 18.0F, entity.getBbHeight() * 0.85F, rz * 18.0F);
            Vector3f wR = slotPos(sockets, 4, -rx * 18.0F, entity.getBbHeight() * 0.85F, -rz * 18.0F);
            Vector3f[] heads = {hL, hC, hR};

            if ("attack".equals(action)) {
                for (int h = 0; h < 3; h++) {
                    Vector3f hd = heads[h];
                    drawNonGlowingMistStream(poseMat, hd.x, hd.y, hd.z, fx, -0.10F, fz, 2.8F, 0.45F, 0xE2DCD0, envelope * 0.30F, time + h);
                }
                drawKineticDebrisAndDust(poseMat, fx * 10.0F, 0.22F, fz * 10.0F, fx, fz, rx, rz, 6.5F, 14, 0.30F, 0x6A5C4C, 0x9C8A72, progress, envelope, 601, true, false);
                return true;
            }
            if ("heavy_attack".equals(action) || "sweep_attack".equals(action) || "leap_slam".equals(action)) {
                drawPhysicalAirShearArc(poseMat, fx * 3.0F, 4.2F, fz * 3.0F, fx, fz, rx, rz, 11.5F, 2.4F, 12.0F, 0xE6DEC8, progress, envelope);
                drawKineticDebrisAndDust(poseMat, fx * 6.5F, 0.22F, fz * 6.5F, fx, fz, rx, rz, 11.5F, 24, 0.40F, 0x6A5C4C, 0x9E8C72, progress, envelope, 602, !"leap_slam".equals(action), true);
                return true;
            }
            if ("signature".equals(action)) {
                float stormY = Math.max(wL.y, wR.y) + 4.5F;
                drawNonGlowingMistStream(poseMat, -rx * 8.0F, stormY, -rz * 8.0F, rx, 0.05F, rz, 16.0F, 2.6F, 0x383430, envelope * 0.45F, time);
                drawCrispBranchingLightningBolt(poseMat, wL.x, wL.y, wL.z, rx * 3.0F, stormY + 3.2F, rz * 3.0F, 0xFFFFFF, 0xFFB800, 0.095F, 8, false, time, envelope, 61);
                drawCrispBranchingLightningBolt(poseMat, wR.x, wR.y, wR.z, -rx * 3.0F, stormY + 3.2F, -rz * 3.0F, 0xFFFFFF, 0xFFB800, 0.095F, 8, false, time + 1.1F, envelope, 62);
                drawCrispBranchingLightningBolt(poseMat, wL.x, wL.y, wL.z, rx * 8.5F + fx * 4.0F, 0.22F, rz * 8.5F + fz * 4.0F, 0xFFFFFF, 0xFFB800, 0.090F, 10, true, time + 2.3F, envelope, 63);
                drawCrispBranchingLightningBolt(poseMat, wR.x, wR.y, wR.z, -rx * 8.5F + fx * 4.0F, 0.22F, -rz * 8.5F + fz * 4.0F, 0xFFFFFF, 0xFFB800, 0.090F, 10, true, time + 3.7F, envelope, 64);
                KaijuDecalManager.queueGroundLight(ex, ey + 1.0D, ez, 20.0F, 0xFFB800, 0.65F * envelope);
                return true;
            }
            if ("special_attack".equals(action)) {
                // Triple-Head Asynchronous Forked Gravity Lightning Bolts (ZERO fat vfxBeam cylinder!)
                float[] spread = {0.11F, 0.0F, -0.11F};
                for (int h = 0; h < 3; h++) {
                    Vector3f hd = heads[h];
                    Vector3f dir = computeAimDir(fx + rx * spread[h], fy - 0.06F, fz + rz * spread[h],
                            (dirs != null && h < dirs.length) ? dirs[h] : null);
                    float hitDist = raycastBeamLength(entity, partialTick, hd.x, hd.y, hd.z, dir.x, dir.y, dir.z, spec.range());
                    boolean hit = hitDist < spec.range() - 0.5F;
                    float tx = hd.x + dir.x * hitDist, ty = hd.y + dir.y * hitDist, tz = hd.z + dir.z * hitDist;
                    drawCrispBranchingLightningBolt(poseMat, hd.x, hd.y, hd.z, tx, ty, tz,
                            0xFFFFFF, 0xFFB800, 0.110F, 12, hit, time + h * 2.7F, envelope, 600 + h * 11);
                    // Secondary braided sister-arc along each head's lightning channel
                    drawCrispBranchingLightningBolt(poseMat, hd.x, hd.y, hd.z, tx, ty, tz,
                            0xFFF6C0, 0xFF9E00, 0.068F, 6, false, time + h * 2.7F + 1.3F, envelope * 0.85F, 650 + h * 13);
                    queueBeamGroundLighting(ex, ey, ez, hd.x, hd.y, hd.z, dir, hitDist, 0.95F, 0xFFFAD0, 0xFFB800, envelope * 0.70F, hit, false, elapsedTicks + h);
                }
                return true;
            }
        }

        // 7. SHIMO — Physical 3D Ice-Block Shatter Melee + Frost-Bite Blizzard Beam (`special_attack`)
        if ("shimo".equals(entityId)) {
            Vector3f maw = slotPos(sockets, 0, ox, oy, oz);
            Vector3f pawR = slotPos(sockets, 1, fx * 5.0F - rx * 2.2F, 0.4F, fz * 5.0F - rz * 2.2F);
            if ("attack".equals(action) || "heavy_attack".equals(action) || "sweep_attack".equals(action) || "leap_slam".equals(action)) {
                if ("sweep_attack".equals(action)) {
                    drawPhysicalAirShearArc(poseMat, 0.0F, 3.0F, 0.0F, fx, fz, rx, rz, 10.2F, 2.5F, 8.0F, 0xE6F6FC, progress, envelope);
                }
                float ix = "heavy_attack".equals(action) ? pawR.x : fx * 4.5F;
                float iz = "heavy_attack".equals(action) ? pawR.z : fz * 4.5F;
                boolean big = "heavy_attack".equals(action) || "leap_slam".equals(action);
                drawKineticDebrisAndDust(poseMat, ix, 0.22F, iz, fx, fz, rx, rz,
                        big ? 9.2F : 6.2F, big ? 22 : 14, big ? 0.40F : 0.28F,
                        0x8CC4DC, 0xE4F6FC, progress, envelope, 701, !"leap_slam".equals(action), big);
                return true;
            }
            if ("signature".equals(action)) {
                for (int sp = 3; sp <= 7; sp++) {
                    if (sockets == null || sp >= sockets.length || sockets[sp] == null) continue;
                    Vector3f cs = sockets[sp];
                    drawIcosphereOrbDual(poseMat, cs.x, cs.y, cs.z, 0.38F, spec.coreRgb(), spec.outerRgb(), 0.85F * envelope, time + sp, 0.04F, false);
                    drawNonGlowingMistStream(poseMat, cs.x, cs.y, cs.z, 0.0F, -0.75F, 0.0F, 4.2F, 0.85F, 0xE4F6FC, envelope * 0.35F, time + sp);
                }
                KaijuDecalManager.queueGroundLight(ex, ey + 0.6D, ez, 14.0F, spec.outerRgb(), 0.55F * envelope);
                return true;
            }
            if ("special_attack".equals(action)) {
                Vector3f dir = slotDir(dirs, 0, fx, fy - 0.04F, fz);
                float hitDist = raycastBeamLength(entity, partialTick, maw.x, maw.y, maw.z, dir.x, dir.y, dir.z, spec.range());
                boolean hit = hitDist < spec.range() - 0.5F;
                drawVolumetricBeamPass(poseMat, maw.x, maw.y, maw.z, dir.x, dir.y, dir.z, hitDist,
                        spec.radius() * 0.92F, spec.coreRgb(), spec.outerRgb(), false, time, envelope, hit);
                drawNonGlowingMistStream(poseMat, maw.x, maw.y, maw.z, dir.x, dir.y, dir.z, Math.min(22.0F, hitDist), 1.55F, 0xE8F8FF, envelope * 0.44F, time);
                queueBeamGroundLighting(ex, ey, ez, maw.x, maw.y, maw.z, dir, hitDist, spec.radius() * 1.25F, spec.coreRgb(), spec.outerRgb(), envelope, hit, true, elapsedTicks);
                return true;
            }
        }

        // 8. SPACEGODZILLA — Physical Crystal-Rock Melee + Corona Beam (`special_attack`) & Shoulder Conduction (`signature`)
        if ("spacegodzilla".equals(entityId)) {
            Vector3f maw = slotPos(sockets, 0, ox, oy, oz);
            Vector3f cryL = slotPos(sockets, 1, rx * 5.2F, entity.getBbHeight() * 0.92F, rz * 5.2F);
            Vector3f cryR = slotPos(sockets, 2, -rx * 5.2F, entity.getBbHeight() * 0.92F, -rz * 5.2F);
            Vector3f horn = slotPos(sockets, 3, maw.x, maw.y + 1.8F, maw.z + 0.4F);
            Vector3f tailPrism = slotPos(sockets, 4, fx * 6.0F, 3.5F, fz * 6.0F);

            if ("attack".equals(action) || "heavy_attack".equals(action) || "sweep_attack".equals(action) || "leap_slam".equals(action)) {
                if ("attack".equals(action) || "sweep_attack".equals(action)) {
                    drawPhysicalAirShearArc(poseMat, "sweep_attack".equals(action) ? tailPrism.x * 0.5F : ox,
                            "sweep_attack".equals(action) ? 2.8F : oy, "sweep_attack".equals(action) ? tailPrism.z * 0.5F : oz,
                            fx, fz, rx, rz, "sweep_attack".equals(action) ? 7.8F : 5.2F, 2.1F, 24.0F, 0xEADFF0, progress, envelope);
                }
                boolean big = "heavy_attack".equals(action) || "leap_slam".equals(action);
                drawKineticDebrisAndDust(poseMat, fx * 4.2F, 0.22F, fz * 4.2F, fx, fz, rx, rz,
                        big ? 9.0F : 5.4F, big ? 22 : 12, big ? 0.38F : 0.26F,
                        0x785C84, 0xB89CC4, progress, envelope, 801, !"leap_slam".equals(action), big);
                return true;
            }
            if ("signature".equals(action) || "special_attack".equals(action)) {
                drawCrispBranchingLightningBolt(poseMat, cryL.x, cryL.y, cryL.z, horn.x, horn.y, horn.z, 0xFFF6D0, 0xFF3818, 0.082F, 5, false, time, envelope, 81);
                drawCrispBranchingLightningBolt(poseMat, cryR.x, cryR.y, cryR.z, horn.x, horn.y, horn.z, 0xFFF6D0, 0xFF3818, 0.082F, 5, false, time + 1.2F, envelope, 82);
                if ("special_attack".equals(action)) {
                    Vector3f dir = slotDir(dirs, 0, fx, fy - 0.03F, fz);
                    float hitDist = raycastBeamLength(entity, partialTick, maw.x, maw.y, maw.z, dir.x, dir.y, dir.z, spec.range());
                    boolean hit = hitDist < spec.range() - 0.5F;
                    drawCrookedCoronaPass(poseMat, maw.x, maw.y, maw.z, dir, hitDist,
                            spec.radius(), 0xFFF6B6, 0xFF3612, time, envelope, hit);
                    queueBeamGroundLighting(ex, ey, ez, maw.x, maw.y, maw.z, dir, hitDist, spec.radius(), 0xFFF6B6, 0xFF3612, envelope, hit, false, elapsedTicks);
                } else {
                    KaijuDecalManager.queueGroundLight(ex, ey + 0.8D, ez, 14.0F, 0xFF3612, 0.58F * envelope);
                }
                return true;
            }
        }

        // 9. BIOLLANTE — Physical Root/Vine Soil Shatter + Discrete 3D Emerald Corrosive Acid Globules (`special_attack`, ZERO laser ribbon!)
        if ("biollante".equals(entityId)) {
            Vector3f maw = slotPos(sockets, 0, ox, oy, oz);
            Vector3f sapCore = slotPos(sockets, 1, fx * 2.5F, entity.getBbHeight() * 0.42F, fz * 2.5F);
            Vector3f vineL = slotPos(sockets, 2, fx * 9.0F + rx * 7.5F, entity.getBbHeight() * 0.45F, fz * 9.0F + rz * 7.5F);
            Vector3f vineR = slotPos(sockets, 3, fx * 9.0F - rx * 7.5F, entity.getBbHeight() * 0.45F, fz * 9.0F - rz * 7.5F);

            if ("attack".equals(action) || "heavy_attack".equals(action) || "sweep_attack".equals(action) || "leap_slam".equals(action)) {
                if ("sweep_attack".equals(action)) {
                    drawPhysicalAirShearArc(poseMat, fx * 3.0F, 3.4F, fz * 3.0F, fx, fz, rx, rz, 10.5F, 2.5F, 8.0F, 0xDCE6D2, progress, envelope);
                }
                Vector3f imp = "attack".equals(action) ? new Vector3f(vineL).add(vineR).mul(0.5F) : new Vector3f(fx * 6.0F, 0.25F, fz * 6.0F);
                drawKineticDebrisAndDust(poseMat, imp.x, 0.22F, imp.z, fx, fz, rx, rz,
                        8.2F, 18, 0.34F, 0x4A4030, 0x6E8244, progress, envelope, 901, !"leap_slam".equals(action), "leap_slam".equals(action));
                return true;
            }
            if ("signature".equals(action)) {
                drawIcosphereOrbDual(poseMat, sapCore.x, sapCore.y, sapCore.z, 1.25F, 0xFFF2A6, 0xFF8C14, 0.90F * envelope, time * 1.2F, 0.16F, false);
                float bodyH = entity.getBbHeight();
                for (int sp = 0; sp < 28; sp++) {
                    float ph = ((sp / 28.0F) + time * 0.025F) % 1.0F;
                    float az = sp * 2.39996F + Mth.sin(time * 0.08F + sp) * 0.35F;
                    float rad = 2.2F + 6.2F * ((sp * 7) % 11) / 10.0F;
                    float sx = Mth.cos(az) * rad, sy = 0.8F + ph * (bodyH * 1.20F), sz = Mth.sin(az) * rad;
                    drawIcosphereOrbDual(poseMat, sx, sy, sz, 0.15F + 0.07F * (sp % 3), 0xFFFAC2, 0xFFD028, 0.84F * Mth.sin(ph * Mth.PI) * envelope, time + sp, 0.02F, false);
                }
                KaijuDecalManager.queueGroundLight(ex, ey + 0.8D, ez, 15.0F, 0xFFB820, 0.58F * envelope);
                return true;
            }
            if ("special_attack".equals(action)) {
                // Discrete 3D Pressurized Corrosive Emerald Acid Globules (ZERO laser ribbon!)
                draw3dBallisticProjectiles(poseMat, maw, null, fx, fy, fz, rx, rz, ex, ey, ez,
                        9, Math.min(spec.range(), 25.0F), 0.44F, 0x3E9E24, 0xB8F25A, false, progress, envelope, time, 905);
                drawNonGlowingMistStream(poseMat, maw.x, maw.y, maw.z, fx, -0.06F, fz, 5.5F, 0.85F, 0x9AD86A, envelope * 0.35F, time);
                return true;
            }
        }

        // 10. RODAN — 100% ZERO MOUTH LASERS! Supersonic Mach-Cone Hellfire Dive & Pyroclastic Vortex (`special_attack`)!
        if ("rodan".equals(entityId)) {
            Vector3f beak = slotPos(sockets, 0, ox, oy, oz);
            Vector3f wingL = slotPos(sockets, 1, rx * 11.5F, entity.getBbHeight() * 0.85F, rz * 11.5F);
            Vector3f wingR = slotPos(sockets, 2, -rx * 11.5F, entity.getBbHeight() * 0.85F, -rz * 11.5F);
            Vector3f sternum = slotPos(sockets, 3, fx * 2.5F, entity.getBbHeight() * 0.55F, fz * 2.5F);

            if ("attack".equals(action)) {
                drawPhysicalAirShearArc(poseMat, beak.x, beak.y, beak.z, fx, fz, rx, rz, 4.4F, 1.8F, 36.0F, 0xDCD4CC, progress, envelope);
                drawKineticDebrisAndDust(poseMat, beak.x + fx * 1.5F, Math.max(0.4F, beak.y - 1.0F), beak.z + fz * 1.5F, fx, fz, rx, rz,
                        4.2F, 10, 0.22F, 0x3A322E, 0x6E5E54, progress, envelope * 0.85F, 1001, true, false);
                return true;
            }
            if ("heavy_attack".equals(action)) {
                // Volcanic Thunderclap Wing-Slam Hurricane (Non-glowing ash wind-tunnel + refractive gust + flying basalt chunks!)
                Vector3f clapOrg = new Vector3f(sternum).mul(0.5F).fma(0.25F, wingL).fma(0.25F, wingR);
                Vector3f wDir = new Vector3f(fx, -0.14F, fz).normalize();
                drawPureAcousticRoarMist(poseMat, clapOrg.x, clapOrg.y, clapOrg.z, wDir, progress, envelope, time, 0x6E6058);
                drawKineticDebrisAndDust(poseMat, fx * 6.5F, 0.25F, fz * 6.5F, fx, fz, rx, rz,
                        10.5F, 20, 0.34F, 0x3A322E, 0x6E5E54, progress, envelope, 1002, true, true);
                return true;
            }
            if ("sweep_attack".equals(action)) {
                // Supersonic Wingtip Condensation Vapors & Volcanic Cinder Streaks (zero mouth beam!)
                drawNonGlowingMistStream(poseMat, wingL.x, wingL.y, wingL.z, -fx, -0.05F, -fz, 7.5F, 0.72F, 0xDCD6D0, envelope * 0.38F, time);
                drawNonGlowingMistStream(poseMat, wingR.x, wingR.y, wingR.z, -fx, -0.05F, -fz, 7.5F, 0.72F, 0xDCD6D0, envelope * 0.38F, time + 1.1F);
                List<float[]> cinders = new ArrayList<>();
                for (int k = 0; k < 22; k++) {
                    Vector3f wt = (k % 2 == 0) ? wingL : wingR;
                    float fk = ((k * 0.17F + time * 0.18F) % 0.90F) + 0.06F;
                    float x0 = wt.x - fx * (6.5F * fk) + Mth.cos(k) * 0.9F;
                    float y0 = Math.max(0.3F, wt.y + Mth.sin(k * 1.7F) * 0.9F);
                    float z0 = wt.z - fz * (6.5F * fk) + Mth.sin(k) * 0.9F;
                    cinders.add(new float[]{x0, y0, z0, x0 - fx * 0.85F, y0 - 0.15F, z0 - fz * 0.85F, 1.0F, 0.85F, 0.15F});
                }
                drawLineSegmentsDual(poseMat, cinders, 0xFFE6A8, 0xFF4E0C, 0.036F, envelope * 0.80F);
                return true;
            }
            if ("leap_slam".equals(action)) {
                drawKineticDebrisAndDust(poseMat, fx * 4.0F, 0.22F, fz * 4.0F, fx, fz, rx, rz,
                        9.2F, 22, 0.38F, 0x38302C, 0x6A5A50, progress, envelope, 1004, true, true);
                return true;
            }
            if ("signature".equals(action)) {
                // Isla de Mara Caldera Basalt-Crust Shedding + Rising Volcanic Ash & Dripping Molten Cracks
                drawNonGlowingMistStream(poseMat, sternum.x, 0.6F, sternum.z, 0.0F, 1.0F, 0.0F, 9.5F, 2.2F, 0x3E3834, envelope * 0.44F, time);
                drawKineticDebrisAndDust(poseMat, sternum.x, sternum.y * 0.5F, sternum.z, fx, fz, rx, rz,
                        7.5F, 18, 0.28F, 0x2E2622, 0x5E4E46, progress, envelope, 1005, false, false);
                List<float[]> embers = new ArrayList<>();
                Vector3f[] srcs = {sternum, wingL, wingR};
                for (int s = 0; s < 3; s++) {
                    for (int k = 0; k < 10; k++) {
                        float fk = ((k * 0.19F + time * 0.14F) % 0.90F) + 0.06F;
                        float ang = k * 2.39996F + s;
                        float x0 = srcs[s].x + Mth.cos(ang) * 2.2F * fk;
                        float y0 = Math.max(0.2F, srcs[s].y - 2.2F * fk);
                        float z0 = srcs[s].z + Mth.sin(ang) * 2.2F * fk;
                        embers.add(new float[]{x0, y0, z0, x0, Math.max(0.15F, y0 - 0.65F), z0, 1.0F, 0.90F, 0.20F});
                    }
                }
                drawLineSegmentsDual(poseMat, embers, 0xFFF2B0, 0xFF4C0C, 0.040F, envelope * 0.85F);
                KaijuDecalManager.queueGroundLight(ex, ey + 0.5D, ez, 13.0F, 0xFF4C0C, 0.50F * envelope);
                return true;
            }
            if ("special_attack".equals(action)) {
                // 2019 KOTM Supersonic Mach-Cone Hellfire Dive & Pyroclastic Vortex (100% ZERO mouth laser!)
                Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(poseMat);
                Vector3f diveDir = new Vector3f(fx, -0.16F, fz).normalize();
                // 1. Twin Supersonic Prandtl-Glauert Vapor & 3D Air-Refraction Mach Cones around Beak & Sternum!
                for (int mc = 0; mc < 2; mc++) {
                    Vector3f apex = (mc == 0) ? beak : sternum;
                    float tipR = (mc == 0) ? 0.55F : 1.45F;
                    float skirtR = (mc == 0) ? 4.2F : 7.6F;
                    float skirtBack = (mc == 0) ? 4.8F : 7.2F;
                    drawShockwaveConePass(mv, apex.x, apex.y, apex.z, diveDir, tipR, skirtR, skirtBack,
                            0xEDE6DE, 0x9C8A7E, envelope * 0.28F, time + mc, -1, 0.75F, false);
                    final Vector3f fApex = apex;
                    final float fTipR = tipR, fSkirtR = skirtR, fBack = skirtBack;
                    KaijuPostProcessor.queueDistortTask(depth ->
                            drawShockwaveConePass(mv, fApex.x, fApex.y, fApex.z, diveDir, fTipR, fSkirtR, fBack,
                                    0xFFFFFF, 0xFFFFFF, envelope, time, depth, 1.0F, true));
                }
                // 2. Ground-scouring Pyroclastic Volcanic Ash Vortex & 26 Flying 3D Scorched Basalt Boulders!
                float vortexZ = fz * (3.0F + 12.0F * progress);
                float vortexX = fx * (3.0F + 12.0F * progress);
                drawKineticDebrisAndDust(poseMat, vortexX, 0.25F, vortexZ, fx, fz, rx, rz,
                        12.0F, 26, 0.42F, 0x322A26, 0x5E4E46, progress, envelope, 1010, true, true);
                drawNonGlowingMistStream(poseMat, sternum.x, 1.2F, sternum.z, fx, 0.08F, fz, 16.0F, 2.4F, 0x463C36, envelope * 0.48F, time);
                // 3. Swirling Helical Firestorm Embers swept up in Rodan's supersonic wake!
                List<float[]> fireVortex = new ArrayList<>();
                for (int f = 0; f < 36; f++) {
                    float uf = ((f / 36.0F) + time * 0.06F) % 1.0F;
                    float th = f * 1.15F + time * 0.45F;
                    float rad = 2.2F + 5.8F * uf;
                    float y0 = 0.35F + 6.5F * uf;
                    float x0 = vortexX * 0.6F + Mth.cos(th) * rad;
                    float z0 = vortexZ * 0.6F + Mth.sin(th) * rad;
                    float tx = -Mth.sin(th) * 1.35F + fx * 0.85F;
                    float tz = Mth.cos(th) * 1.35F + fz * 0.85F;
                    fireVortex.add(new float[]{x0, y0, z0, x0 + tx, y0 + 0.45F, z0 + tz, 1.0F, 0.92F * (1.0F - 0.5F * uf), 0.18F});
                }
                drawLineSegmentsDual(poseMat, fireVortex, 0xFFF2B2, 0xFF4C0E, 0.048F, envelope * 0.92F);
                KaijuDecalManager.queueGroundLight(ex + vortexX, ey + 0.6D, ez + vortexZ, 15.0F, 0xFF4C0E, 0.56F * envelope);
                return true;
            }
        }

        // 11. MOTHRA — Physical Foreleg Air-Shear (`attack`), Physical Sticky Silk Web (`heavy_attack`), Physical Wasp Stinger (`leap_slam`, ZERO blue laser!), God-Rays (`special_attack`)
        if ("mothra".equals(entityId)) {
            Vector3f spinneret = slotPos(sockets, 0, ox, oy, oz);
            Vector3f thx = slotPos(sockets, 1, 0.0F, entity.getBbHeight() * 0.62F, 0.0F);
            Vector3f fwL = slotPos(sockets, 2, rx * 8.5F, entity.getBbHeight() * 0.80F, rz * 8.5F);
            Vector3f fwR = slotPos(sockets, 3, -rx * 8.5F, entity.getBbHeight() * 0.80F, -rz * 8.5F);
            Vector3f stinger = slotPos(sockets, 4, -fx * 5.0F, entity.getBbHeight() * 0.35F, -fz * 5.0F);

            if ("attack".equals(action)) {
                drawPhysicalAirShearArc(poseMat, spinneret.x + fx * 1.2F, spinneret.y - 0.5F, spinneret.z + fz * 1.2F,
                        fx, fz, rx, rz, 4.6F, 2.1F, 36.0F, 0xF2EEE2, progress, envelope);
                drawPhysicalAirShearArc(poseMat, spinneret.x + fx * 1.2F, spinneret.y - 0.5F, spinneret.z + fz * 1.2F,
                        fx, fz, rx, rz, 4.6F, 2.1F, -36.0F, 0xF2EEE2, progress, envelope);
                return true;
            }
            if ("heavy_attack".equals(action)) {
                // Physical Non-Glowing White Sticky Silk Strands & 3D Silk Globules (ZERO glowing cyan ground light!)
                Vector3f sDir = slotDir(dirs, 0, fx, fy - 0.08F, fz);
                float hitDist = Math.min(20.0F, raycastBeamLength(entity, partialTick, spinneret.x, spinneret.y, spinneret.z, sDir.x, sDir.y, sDir.z, spec.range()));
                Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(poseMat);
                org.joml.Matrix4fStack mvStack = RenderSystem.getModelViewStack();
                mvStack.pushMatrix(); mvStack.set(mv); RenderSystem.applyModelViewMatrix();
                RenderSystem.enableBlend(); RenderSystem.defaultBlendFunc();
                RenderSystem.enableDepthTest(); RenderSystem.depthMask(false); RenderSystem.disableCull();
                RenderSystem.setShader(GameRenderer::getPositionColorShader);
                BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
                float reachNow = hitDist * Mth.clamp(progress * 1.55F, 0.15F, 1.0F);
                for (int st = 0; st < 10; st++) {
                    float ang = (st / 10.0F) * Mth.TWO_PI;
                    float cr = 0.30F + 1.25F * ((st % 3) / 2.0F);
                    float tx = spinneret.x + sDir.x * reachNow + rx * Mth.cos(ang) * cr;
                    float ty = Math.max(0.20F, spinneret.y + sDir.y * reachNow + Mth.sin(ang) * cr * 0.65F - 0.55F);
                    float tz = spinneret.z + sDir.z * reachNow + rz * Mth.cos(ang) * cr;
                    float px = spinneret.x, py = spinneret.y, pz = spinneret.z;
                    for (int sg = 1; sg <= 6; sg++) {
                        float fs = sg / 6.0F;
                        float sag = -0.50F * fs * (1.0F - fs);
                        float cx = Mth.lerp(fs, spinneret.x, tx);
                        float cy = Math.max(0.18F, Mth.lerp(fs, spinneret.y, ty) + sag);
                        float cz = Mth.lerp(fs, spinneret.z, tz);
                        float w = 0.045F;
                        float a = Mth.clamp(envelope * 0.85F, 0.0F, 0.90F);
                        buf.addVertex(px - w, py, pz).setColor(0.95F, 0.96F, 0.98F, a);
                        buf.addVertex(px + w, py, pz).setColor(0.95F, 0.96F, 0.98F, a);
                        buf.addVertex(cx + w, cy, cz).setColor(0.88F, 0.91F, 0.94F, a);
                        buf.addVertex(cx - w, cy, cz).setColor(0.88F, 0.91F, 0.94F, a);
                        px = cx; py = cy; pz = cz;
                    }
                }
                drawSafe(buf);
                mvStack.popMatrix(); RenderSystem.applyModelViewMatrix();
                RenderSystem.enableCull(); RenderSystem.depthMask(true);
                draw3dBallisticProjectiles(poseMat, spinneret, null, fx, fy - 0.06F, fz, rx, rz, ex, ey, ez,
                        6, 18.0F, 0.28F, 0xECEFF4, 0xCFD8E2, false, progress, envelope, time, 1102);
                return true;
            }
            if ("leap_slam".equals(action)) {
                // Physical Wasp-Stinger Thrust: Crisp Air-Shear Cone + Amber Venom Droplets (ZERO 4.8m blue laser!)
                Vector3f stDir = new Vector3f(fx, -0.14F, fz).normalize();
                drawPureAcousticRoarMist(poseMat, stinger.x, stinger.y, stinger.z, stDir, progress, envelope * 0.90F, time, 0xEDE8DC);
                drawKineticDebrisAndDust(poseMat, stinger.x + fx * 2.5F, Math.max(0.25F, stinger.y - 0.8F), stinger.z + fz * 2.5F,
                        fx, fz, rx, rz, 4.2F, 10, 0.20F, 0x8E7848, 0xD8C27A, progress, envelope, 1104, true, false);
                return true;
            }
            if ("sweep_attack".equals(action) || "signature".equals(action)) {
                if ("signature".equals(action)) {
                    drawIcosphereOrbDual(poseMat, thx.x, thx.y, thx.z, 0.68F, 0xEAFFFF, 0x38D4FF, 0.72F * envelope, time, 0.05F, false);
                    KaijuDecalManager.queueGroundLight(ex, ey + 0.8D, ez, 14.0F, 0xFFC248, 0.48F * envelope);
                }
                List<float[]> scales = new ArrayList<>();
                Vector3f[] srcs = new Vector3f[]{thx, fwL, fwR};
                for (int s = 0; s < srcs.length; s++) {
                    Vector3f sp = srcs[s];
                    for (int k = 0; k < 14; k++) {
                        float fk = ((k * 0.14F + time * 0.06F) % 0.94F) + 0.04F;
                        float ang = k * 2.39996F + time * 0.15F + s;
                        float x0 = sp.x + fx * (4.5F * fk) + Mth.cos(ang) * (1.2F + 2.4F * fk);
                        float y0 = Math.max(0.25F, sp.y + ("signature".equals(action) ? 3.2F * fk : Mth.sin(ang) * 1.4F));
                        float z0 = sp.z + fz * (4.5F * fk) + Mth.sin(ang) * (1.2F + 2.4F * fk);
                        scales.add(new float[]{x0, y0, z0, x0 + fx * 0.30F, y0 + 0.22F, z0 + fz * 0.30F, 1.0F, 0.85F * (1.0F - 0.3F * fk), 0.22F});
                    }
                }
                drawLineSegmentsDual(poseMat, scales, 0xF4FEFF, 0xFFB838, 0.036F, envelope * 0.82F);
                return true;
            }
            if ("special_attack".equals(action)) {
                drawDivinePollenShaftsDual(poseMat, thx.y, spec.range() * 0.45F, 0xF6FEFF, 0xFFC656, progress, envelope, time);
                drawAnamorphicFlareDual(poseMat, thx.x, thx.y + 0.8F, thx.z, 4.8F, 0xF4FEFF, 0x4EE0FF, 0.55F * envelope);
                KaijuDecalManager.queueGroundLight(ex, ey + 0.8D, ez, 18.0F, 0xFFC656, 0.58F * envelope);
                return true;
            }
        }

        // 12. BATTRA — Crisp Forked Purple Prism Lightning (`special_attack`, `heavy_attack`, `signature`), Physical Wing Melee (`sweep_attack`, `leap_slam`)
        if ("battra".equals(entityId)) {
            Vector3f hornC = slotPos(sockets, 0, ox, oy + 2.5F, oz);
            Vector3f eyeL = slotPos(sockets, 1, ox + rx * 0.72F, oy, oz + rz * 0.72F);
            Vector3f eyeR = slotPos(sockets, 2, ox - rx * 0.72F, oy, oz - rz * 0.72F);
            Vector3f fwL = slotPos(sockets, 3, rx * 7.5F, entity.getBbHeight() * 0.78F, rz * 7.5F);
            Vector3f fwR = slotPos(sockets, 4, -rx * 7.5F, entity.getBbHeight() * 0.78F, -rz * 7.5F);
            Vector3f ruby = slotPos(sockets, 5, -fx * 2.5F, entity.getBbHeight() * 0.55F, -fz * 2.5F);

            if ("attack".equals(action)) {
                drawPhysicalAirShearArc(poseMat, hornC.x, hornC.y - 0.8F, hornC.z, fx, fz, rx, rz, 4.4F, 1.9F, 18.0F, 0xE6DCE8, progress, envelope);
                drawPreLightningCrackles(poseMat, hornC.x, hornC.y, hornC.z, 2.2F, 0xFFFFFF, 0xBC18FF, envelope * 0.85F, time);
                return true;
            }
            if ("sweep_attack".equals(action) || "leap_slam".equals(action)) {
                drawNonGlowingMistStream(poseMat, fwL.x, fwL.y, fwL.z, fx, -0.18F, fz, 7.0F, 1.05F, 0x52464E, envelope * 0.40F, time);
                drawNonGlowingMistStream(poseMat, fwR.x, fwR.y, fwR.z, fx, -0.18F, fz, 7.0F, 1.05F, 0x52464E, envelope * 0.40F, time + 1.2F);
                if ("leap_slam".equals(action)) {
                    drawKineticDebrisAndDust(poseMat, fx * 4.5F, 0.22F, fz * 4.5F, fx, fz, rx, rz, 8.2F, 18, 0.34F, 0x4C4048, 0x7E6E78, progress, envelope, 1204, true, true);
                }
                return true;
            }
            if ("heavy_attack".equals(action)) {
                Vector3f focal = new Vector3f(ox + fx * 4.5F, Math.max(0.35F, oy - 2.4F), oz + fz * 4.5F);
                for (int leg = 0; leg < 6; leg++) {
                    float side = (leg % 2 == 0) ? 1.0F : -1.0F;
                    float row = (leg / 2) - 1.0F;
                    float lx = side * rx * 2.2F - fx * row * 1.8F;
                    float ly = Math.max(0.45F, oy - 2.2F);
                    float lz = side * rz * 2.2F - fz * row * 1.8F;
                    drawCrispBranchingLightningBolt(poseMat, lx, ly, lz, focal.x, focal.y, focal.z,
                            0xFFFFFF, 0xBC18FF, 0.080F, 5, leg == 0, time + leg * 1.3F, envelope, 1210 + leg);
                }
                KaijuDecalManager.queueGroundLight(ex + focal.x, ey + 0.5D, ez + focal.z, 12.0F, 0xBC18FF, 0.55F * envelope);
                return true;
            }
            if ("signature".equals(action)) {
                drawCrispBranchingLightningBolt(poseMat, ruby.x, ruby.y, ruby.z, hornC.x, hornC.y, hornC.z,
                        0xFFFFFF, 0xF2183A, 0.095F, 10, false, time, envelope, 1220);
                drawCrispBranchingLightningBolt(poseMat, hornC.x, hornC.y, hornC.z, hornC.x + fx * 6.5F, hornC.y + 3.5F, hornC.z + fz * 6.5F,
                        0xFFFFFF, 0xBC18FF, 0.085F, 8, false, time + 1.7F, envelope, 1221);
                KaijuDecalManager.queueGroundLight(ex, ey + 0.8D, ez, 13.0F, 0xBC18FF, 0.55F * envelope);
                return true;
            }
            if ("special_attack".equals(action)) {
                // Triple-Organ Crisp Jagged Purple Prism Lightning Bolts (ZERO fat blurry vfxBeam tube!)
                Vector3f dir = slotDir(dirs, 0, fx, fy - 0.05F, fz);
                Vector3f headMid = new Vector3f(hornC).mul(0.34F).fma(0.33F, eyeL).fma(0.33F, eyeR);
                float hitDist = raycastBeamLength(entity, partialTick, headMid.x, headMid.y, headMid.z, dir.x, dir.y, dir.z, spec.range());
                boolean hit = hitDist < spec.range() - 0.5F;
                Vector3f focal = new Vector3f(headMid).fma(hitDist, dir);
                Vector3f[] organs = new Vector3f[]{hornC, eyeL, eyeR};
                for (int o = 0; o < 3; o++) {
                    Vector3f s = organs[o];
                    drawCrispBranchingLightningBolt(poseMat, s.x, s.y, s.z, focal.x, focal.y, focal.z,
                            0xFFFFFF, 0xBC18FF, o == 0 ? 0.105F : 0.078F, o == 0 ? 12 : 7, hit && o == 0,
                            time + o * 2.1F, envelope, 1230 + o * 7);
                }
                queueBeamGroundLighting(ex, ey, ez, headMid.x, headMid.y, headMid.z, dir, hitDist, 0.85F, 0xFCE8FF, 0xBC18FF, envelope * 0.72F, hit, false, elapsedTicks);
                return true;
            }
        }

        // 13. MEGALON — Physical Steel Drill Rock-Excavation Melee + 3D Burning Napalm Shells (`signature`) + Crisp Forked Horn Lightning (`special_attack`)!
        if ("megalon".equals(entityId)) {
            Vector3f starHorn = slotPos(sockets, 0, ox, entity.getBbHeight() * 0.98F, oz);
            Vector3f grille = slotPos(sockets, 1, ox, entity.getBbHeight() * 0.80F, oz);
            Vector3f drillL = slotPos(sockets, 2, ox + rx * 2.5F, entity.getBbHeight() * 0.45F, oz + rz * 2.5F);
            Vector3f drillR = slotPos(sockets, 3, ox - rx * 2.5F, entity.getBbHeight() * 0.45F, oz - rz * 2.5F);

            if ("attack".equals(action) || "heavy_attack".equals(action) || "sweep_attack".equals(action) || "leap_slam".equals(action)) {
                Vector3f[] drills = "attack".equals(action) ? new Vector3f[]{drillR} : new Vector3f[]{drillL, drillR};
                List<float[]> sparks = new ArrayList<>();
                for (int d = 0; d < drills.length; d++) {
                    Vector3f dp = drills[d];
                    float sgn = (d == 0) ? 1.0F : -1.0F;
                    for (int k = 0; k < 16; k++) {
                        float fk = (k + 0.2F) / 16.0F;
                        float th = sgn * (fk * 12.0F + time * 0.55F);
                        float rc = 0.85F * (1.0F - 0.5F * fk);
                        float x0 = dp.x - fx * (1.5F * (1.0F - fk)) + rx * Mth.cos(th) * rc;
                        float y0 = Math.max(0.18F, ("leap_slam".equals(action) ? 0.24F : dp.y) + Mth.sin(th) * rc);
                        float z0 = dp.z - fz * (1.5F * (1.0F - fk)) + rz * Mth.cos(th) * rc;
                        sparks.add(new float[]{x0, y0, z0, x0 - sgn * rx * Mth.sin(th) * 0.75F, Math.max(0.15F, y0 + 0.35F), z0 - sgn * rz * Mth.sin(th) * 0.75F, 1.0F, 0.90F, 0.18F});
                    }
                }
                drawLineSegmentsDual(poseMat, sparks, 0xFFFCE0, 0xFF8E14, 0.032F, envelope * 0.82F);
                Vector3f imp = drills.length == 1 ? drills[0] : new Vector3f(drillL).add(drillR).mul(0.5F);
                drawKineticDebrisAndDust(poseMat, imp.x, 0.22F, imp.z, fx, fz, rx, rz,
                        "attack".equals(action) ? 5.5F : 8.6F, "attack".equals(action) ? 14 : 22, 0.34F,
                        0x5E5042, 0x96846E, progress, envelope, 1301, !"leap_slam".equals(action), !"attack".equals(action));
                return true;
            }
            if ("signature".equals(action)) {
                // 1973 Showa Spit 3D Tumbling Burning Geothermal Napalm Bombs (ZERO laser ribbon!)
                draw3dBallisticProjectiles(poseMat, grille, null, fx, fy + 0.05F, fz, rx, rz, ex, ey, ez,
                        4, Math.min(spec.range(), 23.0F), 0.52F, 0x3A2E28, 0xFF5A10, true, progress, envelope, time, 1305);
                return true;
            }
            if ("special_attack".equals(action)) {
                // 1973 Star-Horn Beast-Killer Crisp Multi-Forked Golden-Amber Lightning Ray (ZERO fat vfxBeam cylinder!)
                Vector3f dir = slotDir(dirs, 0, fx, fy - 0.08F, fz);
                float hitDist = raycastBeamLength(entity, partialTick, starHorn.x, starHorn.y, starHorn.z, dir.x, dir.y, dir.z, spec.range());
                boolean hit = hitDist < spec.range() - 0.5F;
                float tx = starHorn.x + dir.x * hitDist, ty = starHorn.y + dir.y * hitDist, tz = starHorn.z + dir.z * hitDist;
                drawCrispBranchingLightningBolt(poseMat, starHorn.x, starHorn.y, starHorn.z, tx, ty, tz,
                        0xFFFFFF, 0xFFA80E, 0.115F, 15, hit, time, envelope, 1310);
                drawCrispBranchingLightningBolt(poseMat, starHorn.x, starHorn.y, starHorn.z, tx, ty, tz,
                        0xFFF8C4, 0xFF7E08, 0.070F, 7, false, time + 1.5F, envelope * 0.85F, 1311);
                queueBeamGroundLighting(ex, ey, ez, starHorn.x, starHorn.y, starHorn.z, dir, hitDist, 0.85F, 0xFFFCBA, 0xFFA80E, envelope * 0.72F, hit, false, elapsedTicks);
                return true;
            }
        }

        // 14. MUTO — Physical Scythe-Hook & Bedrock-Shatter Melee + Crisp Forked Crimson Bio-EMP Lightning (`special_attack` & `signature`)!
        if ("muto".equals(entityId)) {
            Vector3f knuckleL = slotPos(sockets, 1, fx * 3.8F + rx * 2.5F, 0.55F, fz * 3.8F + rz * 2.5F);
            Vector3f knuckleR = slotPos(sockets, 2, fx * 3.8F - rx * 2.5F, 0.55F, fz * 3.8F - rz * 2.5F);
            Vector3f empRibL = slotPos(sockets, 3, fx * 2.4F + rx * 2.5F, entity.getBbHeight() * 0.36F, fz * 2.4F + rz * 2.5F);
            Vector3f empRibR = slotPos(sockets, 4, fx * 2.4F - rx * 2.5F, entity.getBbHeight() * 0.36F, fz * 2.4F - rz * 2.5F);
            Vector3f sporeSac = slotPos(sockets, 5, -fx * 1.4F, entity.getBbHeight() * 0.52F, -fz * 1.4F);

            if ("attack".equals(action) || "sweep_attack".equals(action)) {
                boolean cross = "sweep_attack".equals(action);
                Vector3f piv = cross ? new Vector3f(knuckleL).add(knuckleR).mul(0.5F) : knuckleR;
                drawPhysicalAirShearArc(poseMat, piv.x, Math.max(1.4F, piv.y + 1.2F), piv.z, fx, fz, rx, rz,
                        cross ? 6.2F : 5.2F, 2.2F, cross ? 30.0F : 44.0F, 0xE4DDD6, progress, envelope);
                if (cross) {
                    drawPhysicalAirShearArc(poseMat, piv.x, Math.max(1.4F, piv.y + 1.2F), piv.z, fx, fz, rx, rz,
                            6.2F, 2.2F, -30.0F, 0xE4DDD6, progress, envelope);
                }
                drawKineticDebrisAndDust(poseMat, piv.x + fx * 2.0F, 0.22F, piv.z + fz * 2.0F, fx, fz, rx, rz,
                        5.4F, 12, 0.26F, 0x58524C, 0x8A827A, progress, envelope * 0.85F, 1401, true, false);
                return true;
            }
            if ("heavy_attack".equals(action) || "leap_slam".equals(action)) {
                Vector3f mid = new Vector3f(knuckleL).add(knuckleR).mul(0.5F);
                drawKineticDebrisAndDust(poseMat, mid.x, 0.20F, mid.z, fx, fz, rx, rz,
                        9.6F, 24, 0.40F, 0x4E4A46, 0x867E76, progress, envelope, 1402, !"leap_slam".equals(action), true);
                return true;
            }
            if ("signature".equals(action)) {
                drawIcosphereOrbDual(poseMat, sporeSac.x, sporeSac.y, sporeSac.z, 0.72F, 0xFFEAA8, 0xFF2A0C, 0.86F * envelope, time * 1.25F, 0.10F, false);
                drawCrispBranchingLightningBolt(poseMat, sporeSac.x, sporeSac.y, sporeSac.z, empRibL.x, empRibL.y, empRibL.z, 0xFFF2CC, 0xFF2A0C, 0.075F, 6, false, time, envelope, 1410);
                drawCrispBranchingLightningBolt(poseMat, sporeSac.x, sporeSac.y, sporeSac.z, empRibR.x, empRibR.y, empRibR.z, 0xFFF2CC, 0xFF2A0C, 0.075F, 6, false, time + 1.1F, envelope, 1411);
                drawCrispBranchingLightningBolt(poseMat, empRibL.x, empRibL.y, empRibL.z, knuckleL.x, 0.25F, knuckleL.z, 0xFFF2CC, 0xFF2A0C, 0.082F, 7, true, time + 2.2F, envelope, 1412);
                drawCrispBranchingLightningBolt(poseMat, empRibR.x, empRibR.y, empRibR.z, knuckleR.x, 0.25F, knuckleR.z, 0xFFF2CC, 0xFF2A0C, 0.082F, 7, true, time + 3.3F, envelope, 1413);
                KaijuDecalManager.queueGroundLight(ex, ey + 0.8D, ez, 13.0F, 0xFF2A0C, 0.54F * envelope);
                return true;
            }
            if ("special_attack".equals(action)) {
                // 2014 San Francisco Knuckle-Slam Bio-EMP Multi-Forked Crimson Lightning Surge!
                float reach = Math.max(4.0F, spec.range() * (0.25F + 0.75F * progress));
                Vector3f slamMid = new Vector3f(knuckleL).add(knuckleR).mul(0.5F);
                drawCrispBranchingLightningBolt(poseMat, empRibL.x, empRibL.y, empRibL.z, knuckleL.x, 0.25F, knuckleL.z, 0xFFFFFF, 0xFF2A0C, 0.095F, 6, false, time, envelope, 1420);
                drawCrispBranchingLightningBolt(poseMat, empRibR.x, empRibR.y, empRibR.z, knuckleR.x, 0.25F, knuckleR.z, 0xFFFFFF, 0xFF2A0C, 0.095F, 6, false, time + 0.9F, envelope, 1421);
                for (int v = 0; v < 8; v++) {
                    Vector3f src = (v % 2 == 0) ? knuckleL : knuckleR;
                    float az = v * 0.7854F + ((int) (time * 0.5F)) * 0.23F;
                    float vReach = reach * (0.68F + 0.32F * (v % 3) / 2.0F);
                    float tx = src.x + Mth.cos(az) * vReach;
                    float ty = 0.22F + ((v % 3 == 0) ? 2.6F : 0.35F);
                    float tz = src.z + Mth.sin(az) * vReach;
                    drawCrispBranchingLightningBolt(poseMat, src.x, 0.26F, src.z, tx, ty, tz,
                            0xFFF2CC, 0xFF2A0C, 0.088F, 7, v % 2 == 0, time + v * 1.4F, envelope, 1430 + v);
                }
                Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(poseMat);
                KaijuPostProcessor.queueDistortTask(depth ->
                        drawDomeDistortionInternal(mv, slamMid.x, 1.8F, slamMid.z, reach * 0.70F, envelope * 0.95F, time, depth));
                drawKineticDebrisAndDust(poseMat, slamMid.x, 0.20F, slamMid.z, fx, fz, rx, rz,
                        7.5F, 16, 0.32F, 0x4E4A46, 0x827A72, progress, envelope * 0.85F, 1440, false, false);
                KaijuDecalManager.queueGroundLight(ex + slamMid.x, ey + 0.5D, ez + slamMid.z, reach * 0.95F, 0xFF2A0C, 0.68F * envelope);
                return true;
            }
        }

        // 15. HEDORAH — Physical Crude-Oil Tar Splatter Melee + 3D Thrown Sludge Boulders (`heavy_attack`, ZERO ribbon!) + Crimson Eye Ray (`special_attack`)
        if ("hedorah".equals(entityId)) {
            Vector3f eyeR = slotPos(sockets, 0, ox - rx * 1.15F, entity.getBbHeight() * 0.84F, oz);
            Vector3f eyeL = slotPos(sockets, 1, ox + rx * 1.15F, entity.getBbHeight() * 0.84F, oz);
            Vector3f smogVent = slotPos(sockets, 2, fx * 2.4F, entity.getBbHeight() * 0.66F, fz * 2.4F);
            Vector3f handL = slotPos(sockets, 3, fx * 2.2F + rx * 2.8F, entity.getBbHeight() * 0.34F, fz * 2.2F + rz * 2.8F);
            Vector3f handR = slotPos(sockets, 4, fx * 2.2F - rx * 2.8F, entity.getBbHeight() * 0.34F, fz * 2.2F - rz * 2.8F);
            Vector3f dorsalSludge = slotPos(sockets, 5, -fx * 2.0F, entity.getBbHeight() * 0.58F, -fz * 2.0F);

            if ("attack".equals(action) || "sweep_attack".equals(action) || "leap_slam".equals(action)) {
                Vector3f src = "attack".equals(action) ? handR : new Vector3f(handL).add(handR).mul(0.5F);
                drawKineticDebrisAndDust(poseMat, src.x + fx * 1.8F, 0.22F, src.z + fz * 1.8F, fx, fz, rx, rz,
                        "leap_slam".equals(action) ? 9.0F : 6.8F, 20, 0.36F,
                        0x221E1A, 0x4E483A, progress, envelope, 1501, !"leap_slam".equals(action), "leap_slam".equals(action));
                return true;
            }
            if ("heavy_attack".equals(action)) {
                // 1971 Thrown 3D Black-Tar Sludge Boulders from Both Hands (ZERO glowing parabolic ribbon!)
                draw3dBallisticProjectiles(poseMat,
                        new Vector3f(handR.x, Math.max(1.5F, handR.y), handR.z),
                        new Vector3f(handL.x, Math.max(1.5F, handL.y), handL.z),
                        fx, fy + 0.04F, fz, rx, rz, ex, ey, ez,
                        5, Math.min(spec.range(), 22.0F), 0.56F, 0x24201C, 0x6E6636, false, progress, envelope, time, 1503);
                return true;
            }
            if ("signature".equals(action)) {
                Vector3f[] pustules = new Vector3f[]{dorsalSludge, smogVent, handL, handR};
                for (int p = 0; p < pustules.length; p++) {
                    Vector3f ps = pustules[p];
                    drawIcosphereOrbDual(poseMat, ps.x, Math.max(0.4F, ps.y), ps.z, p < 2 ? 0.62F : 0.42F, 0xFFF27C, 0xEE201A, 0.85F * envelope, time + p, 0.08F, false);
                }
                drawNonGlowingMistStream(poseMat, dorsalSludge.x, dorsalSludge.y, dorsalSludge.z, 0.0F, 1.0F, 0.0F, 6.5F, 1.65F, 0x4E4A36, envelope * 0.48F, time);
                KaijuDecalManager.queueGroundLight(ex, ey + 0.8D, ez, 13.0F, 0xEE201A, 0.54F * envelope);
                return true;
            }
            if ("special_attack".equals(action)) {
                Vector3f dir = slotDir(dirs, 0, fx, fy - 0.04F, fz);
                float hitDist = raycastBeamLength(entity, partialTick, eyeR.x, eyeR.y, eyeR.z, dir.x, dir.y, dir.z, spec.range());
                boolean hit = hitDist < spec.range() - 0.5F;
                drawIcosphereOrbDual(poseMat, eyeR.x, eyeR.y, eyeR.z, 0.36F, 0xFFE8D6, 0xF21622, 0.96F * envelope, time * 1.4F, 0.04F, false);
                drawVolumetricBeamPass(poseMat, eyeR.x, eyeR.y, eyeR.z, dir.x, dir.y, dir.z, hitDist,
                        spec.radius(), 0xFFE8D6, 0xF21622, false, time, envelope, hit);
                queueBeamGroundLighting(ex, ey, ez, eyeR.x, eyeR.y, eyeR.z, dir, hitDist, spec.radius() * 1.2F, 0xFFE8D6, 0xF21622, envelope, hit, false, elapsedTicks);
                return true;
            }
        }

        // 16. ANGUIRUS — 100% ZERO LASERS & 100% ZERO GLOW ACROSS ALL 12 ACTIONS! Pure Physical 3D Rock Shatter, Dust & Sonic Refraction!
        if ("anguirus".equals(entityId)) {
            Vector3f maw = slotPos(sockets, 0, ox, oy, oz);
            Vector3f carapace = slotPos(sockets, 1, 0.0F, entity.getBbHeight() * 0.64F, 0.0F);
            Vector3f tailClub = slotPos(sockets, 2, -fx * 8.5F, entity.getBbHeight() * 0.45F, -fz * 8.5F);

            if ("attack".equals(action)) {
                drawPhysicalAirShearArc(poseMat, maw.x, maw.y, maw.z, fx, fz, rx, rz, 3.8F, 1.7F, 22.0F, 0xE4DED4, progress, envelope);
                drawKineticDebrisAndDust(poseMat, maw.x + fx * 1.4F, 0.22F, maw.z + fz * 1.4F, fx, fz, rx, rz,
                        4.8F, 12, 0.26F, 0x6A5A48, 0x9C8A74, progress, envelope, 1601, true, false);
                return true;
            }
            if ("heavy_attack".equals(action)) {
                // 1968/1974 Backward-Vaulting Spiked Carapace Slam: Pure 3D Rock Burst & Dust Shockwave (ZERO glow!)
                drawKineticDebrisAndDust(poseMat, carapace.x, 0.24F, carapace.z, -fx, -fz, rx, rz,
                        9.2F, 22, 0.38F, 0x645442, 0x9A8870, progress, envelope, 1602, false, true);
                return true;
            }
            if ("sweep_attack".equals(action)) {
                // 175-Deg Spiked U-Tail Club Whip: Non-Glowing Air Shear + Torn Earth Boulders!
                drawPhysicalAirShearArc(poseMat, 0.0F, Math.max(1.6F, tailClub.y * 0.6F), 0.0F,
                        fx, fz, rx, rz, 8.8F, 2.65F, 6.0F, 0xDFD8CE, progress, envelope);
                drawKineticDebrisAndDust(poseMat, fx * 3.8F, 0.20F, fz * 3.8F, fx, fz, rx, rz,
                        8.0F, 18, 0.32F, 0x645442, 0x9A8870, progress, envelope, 1603, true, false);
                return true;
            }
            if ("leap_slam".equals(action) || "signature".equals(action)) {
                // 2004 Final Wars Spiked-Carapace Boulder Crash / Spin-Grind: High-Speed Gravel Rooster-Tail & 3D Boulders!
                drawKineticDebrisAndDust(poseMat, carapace.x + fx * 1.5F, 0.20F, carapace.z + fz * 1.5F, -fx, -fz, rx, rz,
                        9.4F, 24, 0.36F, 0x625240, 0x98866E, progress, envelope, 1604, "signature".equals(action), true);
                return true;
            }
            if ("special_attack".equals(action)) {
                // 2004 Final Wars Spiked-Boulder High-Speed Double Ricochet Blitz (100% ZERO mouth beam & ZERO ground light!)
                // Two distinct ground-shattering boulder ricochet impacts synchronized to b1 landing (progress~0.34) & b2 landing (progress~0.76)!
                drawKineticDebrisAndDust(poseMat, carapace.x + fx * 2.5F, 0.22F, carapace.z + fz * 2.5F, fx, fz, rx, rz,
                        10.8F, 28, 0.42F, 0x5E4E3C, 0x96846C, progress, envelope, 1608, true, true);
                if (progress > 0.44F) {
                    float p2 = (progress - 0.44F) / 0.56F;
                    drawKineticDebrisAndDust(poseMat, carapace.x + fx * 5.2F, 0.22F, carapace.z + fz * 5.2F, fx, fz, rx, rz,
                            12.2F, 28, 0.45F, 0x584838, 0x9A8870, p2, Mth.sin(p2 * Mth.PI), 1609, false, true);
                }
                return true;
            }
        }
        return false;
    }

    // =========================================================================
    // SHARED VOLUMETRIC ENERGY & SHADER PRIMITIVES (FOR TRUE ENERGY SKILLS ONLY)
    // =========================================================================

    private static void queueBeamGroundLighting(double ex, double ey, double ez,
                                                float ox, float oy, float oz,
                                                Vector3f dir, float hitDist, float radius,
                                                int coreRgb, int outerRgb, float env, boolean hitTerrain, boolean frost, int tick) {
        KaijuDecalManager.queueGroundLight(ex + ox, ey + oy, ez + oz, radius * 5.5F, outerRgb, 0.28F * env);
        if (hitTerrain) {
            double ix = ex + ox + dir.x * hitDist;
            double iy = ey + oy + dir.y * hitDist;
            double iz = ez + oz + dir.z * hitDist;
            KaijuDecalManager.queueGroundLight(ix, iy + 0.5D, iz, radius * 6.0F, coreRgb, 0.58F * env);
            if (tick % 4 == 0) {
                KaijuDecalManager.notifyBeamOrStompImpact(ix, iy, iz, radius * 3.0F, coreRgb, outerRgb, frost);
                KaijuCameraEffects.addShake(new Vec3(ix, iy, iz), 0.34F, 65.0F);
            }
        }
    }

    private static void drawChargeOrbStage(Matrix4f poseMat, float cx, float cy, float cz, float radius,
                                           int coreRgb, int outerRgb, float chargeFrac, float time) {
        drawIcosphereOrbDual(poseMat, cx, cy, cz, radius, coreRgb, outerRgb, 0.72F * chargeFrac + 0.16F, time, 0.08F * radius, false);
        drawAccretionFilamentsDual(poseMat, cx, cy, cz, radius * 3.0F, coreRgb, outerRgb, 0.78F * chargeFrac, time);
        drawAnamorphicFlareDual(poseMat, cx, cy, cz, radius * 3.6F, coreRgb, outerRgb, 0.62F * chargeFrac);
    }

    private static void drawGodzillaChargeWave(Matrix4f poseMat, Vector3f[] sockets,
                                               int coreRgb, int outerRgb, float ringRadius, float progress, float time) {
        float wavePos = progress * 7.2F;
        for (int p = 7; p >= 1; p--) {
            if (p >= sockets.length || sockets[p] == null) continue;
            int tailIdx = 7 - p;
            float activated = Mth.clamp((wavePos - tailIdx * 0.82F) * 1.15F, 0.0F, 1.0F);
            if (activated <= 0.05F) continue;
            Vector3f sp = sockets[p];
            float plumeLen = (1.15F + 0.16F * (8 - p)) * (0.45F + 0.55F * activated);
            float plumeRad = (0.26F + 0.03F * (8 - p)) * (0.65F + 0.35F * activated);
            drawVolumetricBeamPass(poseMat, sp.x, sp.y, sp.z, 0.0F, 0.94F, 0.34F,
                    plumeLen, plumeRad, coreRgb, outerRgb, false, time + p * 1.3F, 0.85F * activated, false);
        }
        if (sockets.length > 0 && sockets[0] != null && progress > 0.38F) {
            float throatEnv = Mth.clamp((progress - 0.38F) / 0.62F, 0.0F, 1.0F);
            Vector3f m = sockets[0];
            drawIcosphereOrbDual(poseMat, m.x, m.y, m.z, 0.38F * throatEnv, coreRgb, outerRgb, 0.86F * throatEnv, time * 1.3F, 0.05F, false);
            drawAnamorphicFlareDual(poseMat, m.x, m.y, m.z, 2.2F * throatEnv, coreRgb, outerRgb, 0.72F * throatEnv);
        }
    }

    private static void drawVolumetricBeamPass(Matrix4f poseMat,
                                               float ox, float oy, float oz,
                                               float dx, float dy, float dz,
                                               float length, float baseRadius,
                                               int coreRgb, int outerRgb, boolean jagged,
                                               float time, float alphaScale, boolean hasImpact) {
        Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(poseMat);
        Vector3f dir = new Vector3f(dx, dy, dz).normalize();
        Vector3f upRef = Math.abs(dir.y) > 0.92F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        Vector3f right = new Vector3f(dir).cross(upRef).normalize();
        Vector3f ortho = new Vector3f(right).cross(dir).normalize();

        renderBeamGeometry(mv, ox, oy, oz, dir, right, ortho, length, baseRadius, coreRgb, outerRgb, jagged, time, alphaScale, hasImpact, -1, 1.35F);
        KaijuPostProcessor.queueGlowTask(depthTex ->
                renderBeamGeometry(mv, ox, oy, oz, dir, right, ortho, length, baseRadius * 1.16F, coreRgb, outerRgb, jagged, time, alphaScale, hasImpact, depthTex, 4.10F));
        KaijuPostProcessor.queueDistortTask(depthTex ->
                renderBeamHeatHazeDistortion(mv, ox, oy, oz, dir, length, baseRadius * 1.60F, time, alphaScale, depthTex));

        float pulse = 0.92F + 0.08F * Mth.sin(time * 1.5F);
        float nozzleR = Math.min(0.55F, baseRadius * 0.44F) * pulse;
        drawIcosphereOrbDual(poseMat, ox, oy, oz, nozzleR, coreRgb, outerRgb, 0.88F * alphaScale, time, 0.06F * baseRadius, false);
        drawAnamorphicFlareDual(poseMat, ox, oy, oz, baseRadius * 3.4F * pulse, coreRgb, outerRgb, 0.78F * alphaScale);
        if (hasImpact) {
            float ix = ox + dir.x * length;
            float iy = oy + dir.y * length;
            float iz = oz + dir.z * length;
            drawIcosphereOrbDual(poseMat, ix, iy, iz, baseRadius * 1.65F * pulse, coreRgb, outerRgb, 0.92F * alphaScale, time * 1.3F, 0.14F * baseRadius, false);
            drawAnamorphicFlareDual(poseMat, ix, iy, iz, baseRadius * 5.2F * pulse, coreRgb, outerRgb, 0.85F * alphaScale);
        }
    }

    private static void renderBeamHeatHazeDistortion(Matrix4f mv, float ox, float oy, float oz,
                                                     Vector3f dir, float length, float hazeRadius,
                                                     float time, float alphaScale, int depthTexId) {
        ShaderInstance shockShader = KaijuShaders.vfxShockwave();
        if (shockShader == null) return;
        org.joml.Matrix4fStack mvStack = RenderSystem.getModelViewStack();
        mvStack.pushMatrix();
        mvStack.set(mv);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setShader(KaijuShaders::vfxShockwave);
        if (depthTexId > 0) {
            shockShader.setSampler("Sampler1", Integer.valueOf(depthTexId));
            RenderSystem.setShaderTexture(1, depthTexId);
        }
        shockShader.safeGetUniform("uTime").set(time * 0.10F);
        shockShader.safeGetUniform("uShockParams").set(1.0F, 0.012F * alphaScale, depthTexId > 0 ? 1.0F : 0.0F, 1.0F);
        int segs = 10;
        float[] cx = new float[segs + 1], cy = new float[segs + 1], cz = new float[segs + 1];
        for (int s = 0; s <= segs; s++) {
            float d = length * (s / (float) segs);
            cx[s] = ox + dir.x * d; cy[s] = oy + dir.y * d; cz[s] = oz + dir.z * d;
        }
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, KaijuShaders.VFX_SHOCKWAVE_FORMAT);
        emitVolumetricTubeTriangles(buf, cx, cy, cz, dir, length, hazeRadius, 1.0F, 1.0F, 1.0F, alphaScale, false);
        drawSafe(buf);
        mvStack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void renderBeamGeometry(Matrix4f mv,
                                           float ox, float oy, float oz,
                                           Vector3f dir, Vector3f right, Vector3f ortho,
                                           float length, float baseRadius,
                                           int coreRgb, int outerRgb, boolean jagged,
                                           float time, float alphaScale, boolean hasImpact,
                                           int depthTexId, float hdrGain) {
        org.joml.Matrix4fStack mvStack = RenderSystem.getModelViewStack();
        mvStack.pushMatrix();
        mvStack.set(mv);
        RenderSystem.applyModelViewMatrix();

        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();

        float cr = ((coreRgb >> 16) & 0xFF) / 255.0F, cg = ((coreRgb >> 8) & 0xFF) / 255.0F, cb = (coreRgb & 0xFF) / 255.0F;
        float or = ((outerRgb >> 16) & 0xFF) / 255.0F, og = ((outerRgb >> 8) & 0xFF) / 255.0F, ob = (outerRgb & 0xFF) / 255.0F;

        int segs = jagged ? 24 : 16;
        float[] cx = new float[segs + 1], cy = new float[segs + 1], cz = new float[segs + 1];
        int boltStep = (int) (time * 0.85F);
        for (int s = 0; s <= segs; s++) {
            float frac = s / (float) segs;
            float dist = length * frac;
            float jx, jy;
            if (jagged) {
                float env = Mth.sin(frac * Mth.PI);
                float sway = baseRadius * 0.65F * env;
                jx = Mth.sin(s * 2.65F + boltStep * 3.17F) * sway;
                jy = Mth.cos(s * 3.41F + boltStep * 2.53F) * sway;
            } else {
                float sway = baseRadius * 0.04F * Mth.sin(frac * Mth.PI);
                jx = Mth.sin(time * 0.95F + frac * 7.5F) * sway;
                jy = Mth.cos(time * 1.15F + frac * 6.5F) * sway;
            }
            cx[s] = ox + dir.x * dist + right.x * jx + ortho.x * jy;
            cy[s] = oy + dir.y * dist + right.y * jx + ortho.y * jy;
            cz[s] = oz + dir.z * dist + right.z * jx + ortho.z * jy;
        }

        ShaderInstance beamShader = KaijuShaders.vfxBeam();
        if (beamShader != null) {
            RenderSystem.setShader(KaijuShaders::vfxBeam);
            RenderSystem.setShaderTexture(0, BEAM_ENERGY_TEX);
            if (depthTexId > 0) {
                beamShader.setSampler("Sampler1", Integer.valueOf(depthTexId));
                RenderSystem.setShaderTexture(1, depthTexId);
            }
            beamShader.safeGetUniform("uTime").set(time * 0.08F);
            beamShader.safeGetUniform("uCoreColor").set(cr, cg, cb, 1.0F);
            beamShader.safeGetUniform("uOuterColor").set(or, og, ob, 1.0F);
            beamShader.safeGetUniform("uBeamParams").set(hdrGain, 1.45F, depthTexId > 0 ? 1.0F : 0.0F, 22.0F);

            BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, KaijuShaders.VFX_BEAM_FORMAT);
            emitVolumetricTubeTriangles(buf, cx, cy, cz, dir, length, baseRadius * 0.50F, 1.0F, 1.0F, 1.0F, 0.98F * alphaScale, hasImpact);
            emitVolumetricTubeTriangles(buf, cx, cy, cz, dir, length, baseRadius * 1.45F, or, og, ob, 0.76F * alphaScale, hasImpact);
            drawSafe(buf);
        }

        mvStack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
    }

    private static void drawCrookedCoronaPass(Matrix4f poseMat, float ox, float oy, float oz,
                                              Vector3f dir, float length, float baseRadius,
                                              int coreRgb, int outerRgb, float time, float alphaScale, boolean hasImpact) {
        Vector3f upRef = Math.abs(dir.y) > 0.92F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        Vector3f right = new Vector3f(dir).cross(upRef).normalize();
        Vector3f ortho = new Vector3f(right).cross(dir).normalize();
        int kinks = 4;
        float[] kx = new float[kinks + 1], ky = new float[kinks + 1], kz = new float[kinks + 1];
        int step = (int) (time * 0.45F);
        kx[0] = ox; ky[0] = oy; kz[0] = oz;
        for (int i = 1; i < kinks; i++) {
            float frac = i / (float) kinks;
            float env = Mth.sin(frac * Mth.PI);
            float offR = Mth.sin(i * 3.9F + step * 2.3F) * 2.6F * env;
            float offO = Mth.cos(i * 4.7F - step * 1.9F) * 2.0F * env;
            kx[i] = ox + dir.x * (length * frac) + right.x * offR + ortho.x * offO;
            ky[i] = oy + dir.y * (length * frac) + right.y * offR + ortho.y * offO;
            kz[i] = oz + dir.z * (length * frac) + right.z * offR + ortho.z * offO;
        }
        kx[kinks] = ox + dir.x * length;
        ky[kinks] = oy + dir.y * length;
        kz[kinks] = oz + dir.z * length;

        for (int i = 0; i < kinks; i++) {
            Vector3f segDir = new Vector3f(kx[i + 1] - kx[i], ky[i + 1] - ky[i], kz[i + 1] - kz[i]);
            float segLen = Math.max(0.4F, segDir.length());
            segDir.normalize();
            boolean isEnd = hasImpact && (i == kinks - 1);
            drawVolumetricBeamPass(poseMat, kx[i], ky[i], kz[i], segDir.x, segDir.y, segDir.z, segLen,
                    baseRadius * 0.85F, coreRgb, outerRgb, false, time + i * 2.4F, alphaScale, isEnd);
            drawCrispBranchingLightningBolt(poseMat, kx[i], ky[i], kz[i], kx[i + 1], ky[i + 1], kz[i + 1],
                    0xFFFFFF, outerRgb, 0.075F, 3, isEnd, time + i, alphaScale * 0.90F, 880 + i);
        }
    }

    private static void drawIcosphereOrbDual(Matrix4f poseMat, float cx, float cy, float cz, float radius,
                                             int coreRgb, int outerRgb, float alpha, float time, float dispAmp,
                                             boolean isShellDome) {
        Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(poseMat);
        drawIcosphereOrbInternal(mv, cx, cy, cz, radius, coreRgb, outerRgb, alpha, time, dispAmp, -1, 1.35F, isShellDome);
        KaijuPostProcessor.queueGlowTask(depth ->
                drawIcosphereOrbInternal(mv, cx, cy, cz, radius * (isShellDome ? 1.04F : 1.22F), coreRgb, outerRgb,
                        alpha, time, dispAmp, depth, isShellDome ? 3.20F : 3.70F, isShellDome));
    }

    private static void drawIcosphereOrbInternal(Matrix4f mv, float cx, float cy, float cz, float radius,
                                                 int coreRgb, int outerRgb, float alpha, float time, float dispAmp,
                                                 int depthTexId, float hdrGain, boolean isShellDome) {
        ShaderInstance orbShader = KaijuShaders.vfxOrb();
        if (orbShader == null) return;
        org.joml.Matrix4fStack mvStack = RenderSystem.getModelViewStack();
        mvStack.pushMatrix();
        mvStack.set(mv);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();

        RenderSystem.setShader(KaijuShaders::vfxOrb);
        if (depthTexId > 0) {
            orbShader.setSampler("Sampler1", Integer.valueOf(depthTexId));
            RenderSystem.setShaderTexture(1, depthTexId);
        }
        float cr = ((coreRgb >> 16) & 0xFF) / 255.0F, cg = ((coreRgb >> 8) & 0xFF) / 255.0F, cb = (coreRgb & 0xFF) / 255.0F;
        float or = ((outerRgb >> 16) & 0xFF) / 255.0F, og = ((outerRgb >> 8) & 0xFF) / 255.0F, ob = (outerRgb & 0xFF) / 255.0F;
        orbShader.safeGetUniform("uTime").set(time * 0.14F);
        orbShader.safeGetUniform("uCoreColor").set(cr, cg, cb, 1.0F);
        orbShader.safeGetUniform("uOuterColor").set(or, og, ob, 1.0F);
        orbShader.safeGetUniform("uOrbParams").set(hdrGain, depthTexId > 0 ? 1.0F : 0.0F, dispAmp, isShellDome ? 1.0F : 0.0F);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, KaijuShaders.VFX_ORB_FORMAT);
        for (int i = 0; i < ICO_VERTS.length; i += 3) {
            float nx = ICO_VERTS[i], ny = ICO_VERTS[i + 1], nz = ICO_VERTS[i + 2];
            buf.addVertex(cx + nx * radius, cy + ny * radius, cz + nz * radius)
                    .setColor(1.0F, 1.0F, 1.0F, Mth.clamp(alpha, 0.0F, 1.0F))
                    .setNormal(nx, ny, nz);
        }
        drawSafe(buf);

        mvStack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
    }

    private static void drawAnamorphicFlareDual(Matrix4f poseMat, float cx, float cy, float cz, float radius,
                                                int coreRgb, int outerRgb, float alpha) {
        Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(poseMat);
        drawAnamorphicFlareInternal(mv, cx, cy, cz, radius, coreRgb, outerRgb, alpha, false);
        KaijuPostProcessor.queueGlowTask(depth ->
                drawAnamorphicFlareInternal(mv, cx, cy, cz, radius * 1.22F, coreRgb, outerRgb, alpha, true));
    }

    private static void drawAnamorphicFlareInternal(Matrix4f mv, float cx, float cy, float cz, float radius,
                                                     int coreRgb, int outerRgb, float alpha, boolean isGlowPass) {
        org.joml.Matrix4fStack mvStack = RenderSystem.getModelViewStack();
        mvStack.pushMatrix();
        mvStack.set(mv);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, GLOW_SOFT_TEX);

        Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        var right = cam.getLeftVector();
        var up = cam.getUpVector();
        float cr = ((coreRgb >> 16) & 0xFF) / 255.0F, cg = ((coreRgb >> 8) & 0xFF) / 255.0F, cb = (coreRgb & 0xFF) / 255.0F;
        float or = ((outerRgb >> 16) & 0xFF) / 255.0F, og = ((outerRgb >> 8) & 0xFF) / 255.0F, ob = (outerRgb & 0xFF) / 255.0F;

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        emitBillboardQuad(buf, cx, cy, cz, right.x, right.y, right.z, up.x, up.y, up.z,
                radius * 0.48F, radius * 0.48F, or, og, ob, Mth.clamp(alpha * 0.72F, 0.0F, 1.0F));
        emitBillboardQuad(buf, cx, cy, cz, right.x, right.y, right.z, up.x, up.y, up.z,
                radius * 1.40F, radius * 0.11F, isGlowPass ? or : cr, isGlowPass ? og : cg, isGlowPass ? ob : cb,
                Mth.clamp(alpha * 0.88F, 0.0F, 1.0F));
        drawSafe(buf);

        mvStack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
    }

    private static void drawAccretionFilamentsDual(Matrix4f poseMat, float cx, float cy, float cz, float reach,
                                                   int coreRgb, int outerRgb, float alpha, float time) {
        Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(poseMat);
        drawAccretionInternal(mv, cx, cy, cz, reach, coreRgb, outerRgb, alpha, time, false);
        KaijuPostProcessor.queueGlowTask(depth ->
                drawAccretionInternal(mv, cx, cy, cz, reach, coreRgb, outerRgb, alpha, time, true));
    }

    private static void drawAccretionInternal(Matrix4f mv, float cx, float cy, float cz, float reach,
                                              int coreRgb, int outerRgb, float alpha, float time, boolean isGlow) {
        org.joml.Matrix4fStack mvStack = RenderSystem.getModelViewStack();
        mvStack.pushMatrix();
        mvStack.set(mv);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        int rgb = isGlow ? outerRgb : coreRgb;
        float cr = ((rgb >> 16) & 0xFF) / 255.0F, cg = ((rgb >> 8) & 0xFF) / 255.0F, cb = (rgb & 0xFF) / 255.0F;
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int streams = 16;
        for (int i = 0; i < streams; i++) {
            float seed = i * 2.39996F;
            float phase = (time * 0.14F + i * 0.21F) % 1.0F;
            float rOuter = reach * (1.0F - phase * 0.85F);
            float rInner = Math.max(0.15F, rOuter - reach * 0.30F);
            float theta = seed + phase * 1.4F;
            float phi = (float) (Math.acos(1.0 - 2.0 * ((i + 0.5) / streams)) - Math.PI * 0.5);
            float cosP = Mth.cos(phi), sinP = Mth.sin(phi);
            float dx = Mth.cos(theta) * cosP, dy = sinP, dz = Mth.sin(theta) * cosP;
            float a = Mth.clamp(Mth.sin(phase * Mth.PI) * alpha * 0.85F, 0.0F, 1.0F);
            float w = 0.075F;
            buf.addVertex(cx + dx * rInner - w, cy + dy * rInner, cz + dz * rInner).setColor(cr, cg, cb, a);
            buf.addVertex(cx + dx * rInner + w, cy + dy * rInner, cz + dz * rInner).setColor(cr, cg, cb, a);
            buf.addVertex(cx + dx * rOuter + w, cy + dy * rOuter, cz + dz * rOuter).setColor(cr, cg, cb, 0.0F);
            buf.addVertex(cx + dx * rOuter - w, cy + dy * rOuter, cz + dz * rOuter).setColor(cr, cg, cb, 0.0F);
        }
        drawSafe(buf);

        mvStack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
    }

    private static void drawDivinePollenShaftsDual(Matrix4f poseMat, float oy, float radius,
                                                   int coreRgb, int outerRgb, float progress, float alpha, float time) {
        Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(poseMat);
        drawDivineShaftsInternal(mv, oy, radius, coreRgb, outerRgb, progress, alpha, time, false);
        KaijuPostProcessor.queueGlowTask(depth ->
                drawDivineShaftsInternal(mv, oy, radius * 1.15F, coreRgb, outerRgb, progress, alpha, time, true));
    }

    private static void drawDivineShaftsInternal(Matrix4f mv, float oy, float radius,
                                                 int coreRgb, int outerRgb, float progress, float alpha, float time, boolean isGlow) {
        org.joml.Matrix4fStack mvStack = RenderSystem.getModelViewStack();
        mvStack.pushMatrix();
        mvStack.set(mv);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, GLOW_SOFT_TEX);

        Camera cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        var right = cam.getLeftVector();
        int rgb = isGlow ? outerRgb : coreRgb;
        float cr = ((rgb >> 16) & 0xFF) / 255.0F, cg = ((rgb >> 8) & 0xFF) / 255.0F, cb = (rgb & 0xFF) / 255.0F;
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        int rays = 7;
        for (int i = 0; i < rays; i++) {
            float ang = (float) (Math.PI * 2.0 * i / rays) + time * 0.03F;
            float rx0 = Mth.cos(ang) * radius * 0.55F, rz0 = Mth.sin(ang) * radius * 0.55F;
            float topY = oy + 8.5F + (i % 3) * 2.0F;
            float w = 1.15F;
            float a = Mth.clamp(alpha * 0.42F, 0.0F, 1.0F);
            buf.addVertex(rx0 - right.x * w, 0.2F, rz0 - right.z * w).setUv(0, 0).setColor(cr, cg, cb, a * 0.25F);
            buf.addVertex(rx0 + right.x * w, 0.2F, rz0 + right.z * w).setUv(1, 0).setColor(cr, cg, cb, a * 0.25F);
            buf.addVertex(rx0 * 0.35F + right.x * w * 0.4F, topY, rz0 * 0.35F + right.z * w * 0.4F).setUv(1, 1).setColor(cr, cg, cb, a);
            buf.addVertex(rx0 * 0.35F - right.x * w * 0.4F, topY, rz0 * 0.35F - right.z * w * 0.4F).setUv(0, 1).setColor(cr, cg, cb, a);
        }
        drawSafe(buf);
        mvStack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
    }

    private static void drawDomeDistortionInternal(Matrix4f mv, float cx, float cy, float cz,
                                                   float radius, float alpha, float time, int depthTexId) {
        ShaderInstance shockShader = KaijuShaders.vfxShockwave();
        if (shockShader == null) return;
        org.joml.Matrix4fStack mvStack = RenderSystem.getModelViewStack();
        mvStack.pushMatrix();
        mvStack.set(mv);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.setShader(KaijuShaders::vfxShockwave);
        if (depthTexId > 0) {
            shockShader.setSampler("Sampler1", Integer.valueOf(depthTexId));
            RenderSystem.setShaderTexture(1, depthTexId);
        }
        shockShader.safeGetUniform("uTime").set(time * 0.12F);
        shockShader.safeGetUniform("uShockParams").set(1.0F, 0.026F * alpha, depthTexId > 0 ? 1.0F : 0.0F, 1.0F);
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, KaijuShaders.VFX_SHOCKWAVE_FORMAT);
        for (int i = 0; i < ICO_VERTS.length; i += 3) {
            float nx = ICO_VERTS[i], ny = ICO_VERTS[i + 1], nz = ICO_VERTS[i + 2];
            float u = 0.5F, v = (float) (Math.atan2(nz, nx) / (Math.PI * 2.0) + 0.5);
            buf.addVertex(cx + nx * radius, cy + ny * radius, cz + nz * radius)
                    .setUv(u, v).setColor(1.0F, 1.0F, 1.0F, alpha).setNormal(nx, ny, nz);
        }
        drawSafe(buf);
        mvStack.popMatrix();
        RenderSystem.applyModelViewMatrix();
    }

    private static void drawShockwaveConePass(Matrix4f mv, float tx, float ty, float tz, Vector3f dir,
                                              float tipR, float skirtR, float skirtBack,
                                              int coreRgb, int outerRgb, float alpha, float time,
                                              int depthTexId, float hdrGain, boolean isDistortPass) {
        ShaderInstance shockShader = KaijuShaders.vfxShockwave();
        if (shockShader == null || alpha <= 0.01F) return;
        org.joml.Matrix4fStack mvStack = RenderSystem.getModelViewStack();
        mvStack.pushMatrix();
        mvStack.set(mv);
        RenderSystem.applyModelViewMatrix();

        if (!isDistortPass) {
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableDepthTest();
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
        }

        RenderSystem.setShader(KaijuShaders::vfxShockwave);
        if (depthTexId > 0) {
            shockShader.setSampler("Sampler1", Integer.valueOf(depthTexId));
            RenderSystem.setShaderTexture(1, depthTexId);
        }
        float cr = ((coreRgb >> 16) & 0xFF) / 255.0F, cg = ((coreRgb >> 8) & 0xFF) / 255.0F, cb = (coreRgb & 0xFF) / 255.0F;
        float or = ((outerRgb >> 16) & 0xFF) / 255.0F, og = ((outerRgb >> 8) & 0xFF) / 255.0F, ob = (outerRgb & 0xFF) / 255.0F;
        shockShader.safeGetUniform("uTime").set(time * 0.12F);
        shockShader.safeGetUniform("uCoreColor").set(cr, cg, cb, 1.0F);
        shockShader.safeGetUniform("uOuterColor").set(or, og, ob, 1.0F);
        shockShader.safeGetUniform("uShockParams").set(
                hdrGain, 0.032F * alpha, depthTexId > 0 ? 1.0F : 0.0F, isDistortPass ? 1.0F : 0.0F);

        Vector3f up = Math.abs(dir.y) > 0.92F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        Vector3f right = new Vector3f(dir).cross(up).normalize();
        Vector3f ortho = new Vector3f(right).cross(dir).normalize();

        float sx = tx - dir.x * skirtBack, sy = ty - dir.y * skirtBack, sz = tz - dir.z * skirtBack;
        int segs = 24;
        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, KaijuShaders.VFX_SHOCKWAVE_FORMAT);
        for (int i = 0; i < segs; i++) {
            float v0 = i / (float) segs, v1 = (i + 1) / (float) segs;
            float a0 = (float) (Math.PI * 2.0 * v0), a1 = (float) (Math.PI * 2.0 * v1);
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            float nx0 = right.x * c0 + ortho.x * s0, ny0 = right.y * c0 + ortho.y * s0, nz0 = right.z * c0 + ortho.z * s0;
            float nx1 = right.x * c1 + ortho.x * s1, ny1 = right.y * c1 + ortho.y * s1, nz1 = right.z * c1 + ortho.z * s1;

            float p00x = tx + nx0 * tipR, p00y = ty + ny0 * tipR, p00z = tz + nz0 * tipR;
            float p01x = tx + nx1 * tipR, p01y = ty + ny1 * tipR, p01z = tz + nz1 * tipR;
            float p11x = sx + nx1 * skirtR, p11y = sy + ny1 * skirtR, p11z = sz + nz1 * skirtR;
            float p10x = sx + nx0 * skirtR, p10y = sy + ny0 * skirtR, p10z = sz + nz0 * skirtR;

            buf.addVertex(p00x, p00y, p00z).setUv(0.0F, v0).setColor(1.0F, 1.0F, 1.0F, alpha).setNormal(nx0, ny0, nz0);
            buf.addVertex(p01x, p01y, p01z).setUv(0.0F, v1).setColor(1.0F, 1.0F, 1.0F, alpha).setNormal(nx1, ny1, nz1);
            buf.addVertex(p11x, p11y, p11z).setUv(1.0F, v1).setColor(1.0F, 1.0F, 1.0F, alpha).setNormal(nx1, ny1, nz1);
            buf.addVertex(p00x, p00y, p00z).setUv(0.0F, v0).setColor(1.0F, 1.0F, 1.0F, alpha).setNormal(nx0, ny0, nz0);
            buf.addVertex(p11x, p11y, p11z).setUv(1.0F, v1).setColor(1.0F, 1.0F, 1.0F, alpha).setNormal(nx1, ny1, nz1);
            buf.addVertex(p10x, p10y, p10z).setUv(1.0F, v0).setColor(1.0F, 1.0F, 1.0F, alpha).setNormal(nx0, ny0, nz0);
        }
        drawSafe(buf);
        mvStack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        if (!isDistortPass) {
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
        }
    }

    private static void drawTexturedSlashDual(Matrix4f poseMat,
                                              float ox, float oy, float oz,
                                              float fx, float fz, float rx, float rz,
                                              float arcRadius, float width, float arcSpanRad, float rollDeg,
                                              int coreRgb, int outerRgb, float progress, float alpha, float time) {
        Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(poseMat);
        drawSlashInternal(mv, ox, oy, oz, fx, fz, rx, rz, arcRadius, width, arcSpanRad, rollDeg, coreRgb, outerRgb, progress, alpha, time, -1, 1.35F);
        KaijuPostProcessor.queueGlowTask(depth ->
                drawSlashInternal(mv, ox, oy, oz, fx, fz, rx, rz, arcRadius, width * 1.08F, arcSpanRad, rollDeg, coreRgb, outerRgb, progress, alpha, time, depth, 3.60F));
    }

    private static void drawSlashInternal(Matrix4f mv,
                                          float ox, float oy, float oz,
                                          float fx, float fz, float rx, float rz,
                                          float arcRadius, float width, float arcSpanRad, float rollDeg,
                                          int coreRgb, int outerRgb, float progress, float alpha, float time,
                                          int depthTexId, float hdrGain) {
        if (!Float.isFinite(alpha) || alpha <= 0.01F || width <= 1e-3F || arcRadius <= 0.1F) {
            return;
        }
        org.joml.Matrix4fStack mvStack = RenderSystem.getModelViewStack();
        mvStack.pushMatrix();
        mvStack.set(mv);
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();

        float cr = ((coreRgb >> 16) & 0xFF) / 255.0F, cg = ((coreRgb >> 8) & 0xFF) / 255.0F, cb = (coreRgb & 0xFF) / 255.0F;
        float or = ((outerRgb >> 16) & 0xFF) / 255.0F, og = ((outerRgb >> 8) & 0xFF) / 255.0F, ob = (outerRgb & 0xFF) / 255.0F;

        ShaderInstance slashShader = KaijuShaders.vfxSlash();
        if (slashShader != null) {
            RenderSystem.setShader(KaijuShaders::vfxSlash);
            RenderSystem.setShaderTexture(0, BEAM_ENERGY_TEX);
            if (depthTexId > 0) {
                slashShader.setSampler("Sampler1", Integer.valueOf(depthTexId));
                RenderSystem.setShaderTexture(1, depthTexId);
            }
            slashShader.safeGetUniform("uTime").set(time * 0.08F);
            slashShader.safeGetUniform("uCoreColor").set(cr, cg, cb, 1.0F);
            slashShader.safeGetUniform("uOuterColor").set(or, og, ob, 1.0F);
            slashShader.safeGetUniform("uSlashParams").set(hdrGain, progress, depthTexId > 0 ? 1.0F : 0.0F, 0.0F);
        } else {
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, BEAM_ENERGY_TEX);
        }

        float halfSpan = arcSpanRad * 0.5F;
        float sweepShift = (progress - 0.35F) * 0.65F;
        int segs = 24;
        float rollRad = (float) Math.toRadians(rollDeg);
        float cosR = Mth.cos(rollRad), sinR = Mth.sin(rollRad);

        BufferBuilder buf = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int i = 0; i < segs; i++) {
            float f0 = i / (float) segs, f1 = (i + 1) / (float) segs;
            float a0 = Mth.lerp(f0, -halfSpan + sweepShift, halfSpan + sweepShift);
            float a1 = Mth.lerp(f1, -halfSpan + sweepShift, halfSpan + sweepShift);
            float taper0 = Mth.sin(f0 * Mth.PI), taper1 = Mth.sin(f1 * Mth.PI);
            float innerR0 = Math.max(0.8F, arcRadius - width * 0.85F * taper0), outerR0 = arcRadius + width * 0.35F * taper0;
            float innerR1 = Math.max(0.8F, arcRadius - width * 0.85F * taper1), outerR1 = arcRadius + width * 0.35F * taper1;

            float lR0 = Mth.sin(a0), lF0 = Mth.cos(a0);
            float d0x = fx * lF0 + rx * (lR0 * cosR), d0y = lR0 * sinR, d0z = fz * lF0 + rz * (lR0 * cosR);
            float lR1 = Mth.sin(a1), lF1 = Mth.cos(a1);
            float d1x = fx * lF1 + rx * (lR1 * cosR), d1y = lR1 * sinR, d1z = fz * lF1 + rz * (lR1 * cosR);

            float ae = Mth.clamp(alpha, 0.0F, 1.0F);
            buf.addVertex(ox + d0x * innerR0, oy + d0y * innerR0, oz + d0z * innerR0).setUv(f0, 0.0F).setColor(1.0F, 1.0F, 1.0F, ae);
            buf.addVertex(ox + d0x * outerR0, oy + d0y * outerR0, oz + d0z * outerR0).setUv(f0, 1.0F).setColor(1.0F, 1.0F, 1.0F, ae);
            buf.addVertex(ox + d1x * outerR1, oy + d1y * outerR1, oz + d1z * outerR1).setUv(f1, 1.0F).setColor(1.0F, 1.0F, 1.0F, ae);
            buf.addVertex(ox + d1x * innerR1, oy + d1y * innerR1, oz + d1z * innerR1).setUv(f1, 0.0F).setColor(1.0F, 1.0F, 1.0F, ae);
        }
        drawSafe(buf);

        mvStack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
    }

    private static void emitVolumetricTubeTriangles(BufferBuilder buf,
                                                    float[] cx, float[] cy, float[] cz,
                                                    Vector3f forward, float length, float radius,
                                                    float r, float g, float b, float alpha, boolean hasImpact) {
        int segs = cx.length - 1;
        Vector3f upRef = Math.abs(forward.y) > 0.92F ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0);
        Vector3f tang = new Vector3f(), n1 = new Vector3f(), n2 = new Vector3f();
        Vector3f prevN1 = new Vector3f(forward).cross(upRef).normalize();

        float[][] rx = new float[segs + 1][BEAM_SIDES];
        float[][] ry = new float[segs + 1][BEAM_SIDES];
        float[][] rz = new float[segs + 1][BEAM_SIDES];
        float[][] nx = new float[segs + 1][BEAM_SIDES];
        float[][] ny = new float[segs + 1][BEAM_SIDES];
        float[][] nz = new float[segs + 1][BEAM_SIDES];
        float[] segA = new float[segs + 1];
        float[] segU = new float[segs + 1];

        for (int s = 0; s <= segs; s++) {
            float frac = s / (float) segs;
            segU[s] = frac * length * 0.16F;
            if (s == 0) tang.set(cx[1] - cx[0], cy[1] - cy[0], cz[1] - cz[0]).normalize();
            else if (s == segs) tang.set(cx[s] - cx[s - 1], cy[s] - cy[s - 1], cz[s] - cz[s - 1]).normalize();
            else tang.set(cx[s + 1] - cx[s - 1], cy[s + 1] - cy[s - 1], cz[s + 1] - cz[s - 1]).normalize();

            float proj = prevN1.dot(tang);
            n1.set(prevN1).fma(-proj, tang);
            if (n1.lengthSquared() < 1.0E-5F) n1.set(tang).cross(upRef);
            n1.normalize();
            n2.set(tang).cross(n1).normalize();
            prevN1.set(n1);

            float nozzleTaper = 0.28F + 0.72F * Math.min(1.0F, frac * 12.5F);
            float tipTaper = hasImpact ? (1.0F + 0.22F * Math.max(0.0F, (frac - 0.85F) / 0.15F))
                    : (1.0F - 0.50F * Math.max(0.0F, (frac - 0.82F) / 0.18F));
            float rad = radius * nozzleTaper * tipTaper;
            segA[s] = hasImpact ? alpha : alpha * Math.min(1.0F, (1.0F - frac) * 5.0F + 0.08F);

            for (int k = 0; k < BEAM_SIDES; k++) {
                float ang = (float) (Math.PI * 2.0 * k / BEAM_SIDES);
                float ca = Mth.cos(ang), sa = Mth.sin(ang);
                float ux = n1.x * ca + n2.x * sa;
                float uy = n1.y * ca + n2.y * sa;
                float uz = n1.z * ca + n2.z * sa;
                nx[s][k] = ux; ny[s][k] = uy; nz[s][k] = uz;
                rx[s][k] = cx[s] + ux * rad;
                ry[s][k] = cy[s] + uy * rad;
                rz[s][k] = cz[s] + uz * rad;
            }
        }

        for (int s = 0; s < segs; s++) {
            float a0 = segA[s], a1 = segA[s + 1];
            float u0 = segU[s], u1 = segU[s + 1];
            for (int k = 0; k < BEAM_SIDES; k++) {
                int k1 = (k + 1) % BEAM_SIDES;
                float v0 = k / (float) BEAM_SIDES;
                float v1 = (k + 1) / (float) BEAM_SIDES;
                buf.addVertex(rx[s][k], ry[s][k], rz[s][k]).setUv(u0, v0).setColor(r, g, b, a0).setNormal(nx[s][k], ny[s][k], nz[s][k]);
                buf.addVertex(rx[s][k1], ry[s][k1], rz[s][k1]).setUv(u0, v1).setColor(r, g, b, a0).setNormal(nx[s][k1], ny[s][k1], nz[s][k1]);
                buf.addVertex(rx[s + 1][k1], ry[s + 1][k1], rz[s + 1][k1]).setUv(u1, v1).setColor(r, g, b, a1).setNormal(nx[s + 1][k1], ny[s + 1][k1], nz[s + 1][k1]);
                buf.addVertex(rx[s][k], ry[s][k], rz[s][k]).setUv(u0, v0).setColor(r, g, b, a0).setNormal(nx[s][k], ny[s][k], nz[s][k]);
                buf.addVertex(rx[s + 1][k1], ry[s + 1][k1], rz[s + 1][k1]).setUv(u1, v1).setColor(r, g, b, a1).setNormal(nx[s + 1][k1], ny[s + 1][k1], nz[s + 1][k1]);
                buf.addVertex(rx[s + 1][k], ry[s + 1][k], rz[s + 1][k]).setUv(u1, v0).setColor(r, g, b, a1).setNormal(nx[s + 1][k], ny[s + 1][k], nz[s + 1][k]);
            }
        }
    }

    private static void emitBillboardQuad(BufferBuilder buf,
                                          float cx, float cy, float cz,
                                          float rx, float ry, float rz,
                                          float ux, float uy, float uz,
                                          float hw, float hh, float r, float g, float b, float a) {
        buf.addVertex(cx - rx * hw - ux * hh, cy - ry * hw - uy * hh, cz - rz * hw - uz * hh).setUv(0, 0).setColor(r, g, b, a);
        buf.addVertex(cx + rx * hw - ux * hh, cy + ry * hw - uy * hh, cz + rz * hw - uz * hh).setUv(1, 0).setColor(r, g, b, a);
        buf.addVertex(cx + rx * hw + ux * hh, cy + ry * hw + uy * hh, cz + rz * hw + uz * hh).setUv(1, 1).setColor(r, g, b, a);
        buf.addVertex(cx - rx * hw + ux * hh, cy - ry * hw + uy * hh, cz - rz * hw + uz * hh).setUv(0, 1).setColor(r, g, b, a);
    }

    private static Vector3f computeAimDir(float bx, float by, float bz, Vector3f socketDir) {
        Vector3f body = new Vector3f(bx, by, bz).normalize();
        if (socketDir == null || socketDir.lengthSquared() < 1.0E-5F) {
            return body;
        }
        Vector3f sd = new Vector3f(socketDir).normalize();
        if (sd.dot(body) < 0.35F) {
            return body;
        }
        float dx = 0.94F * body.x + 0.06F * sd.x;
        float dy = Mth.clamp(0.94F * body.y + 0.06F * sd.y, -0.82F, 0.78F);
        float dz = 0.94F * body.z + 0.06F * sd.z;
        return new Vector3f(dx, dy, dz).normalize();
    }

    private static float raycastBeamLength(LivingEntity entity, float partialTick,
                                           float ox, float oy, float oz,
                                           float dx, float dy, float dz, float maxRange) {
        double ex = Mth.lerp(partialTick, entity.xo, entity.getX());
        double ey = Mth.lerp(partialTick, entity.yo, entity.getY());
        double ez = Mth.lerp(partialTick, entity.zo, entity.getZ());
        Vec3 start = new Vec3(ex + ox, ey + oy, ez + oz);
        Vec3 end = start.add(dx * maxRange, dy * maxRange, dz * maxRange);
        BlockHitResult hit = entity.level().clip(new ClipContext(
                start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
        if (hit.getType() != HitResult.Type.MISS) {
            return (float) Mth.clamp(hit.getLocation().distanceTo(start), 2.5D, maxRange);
        }
        return maxRange;
    }

    private static Vector3f slotPos(Vector3f[] sockets, int idx, float defX, float defY, float defZ) {
        if (sockets != null && idx >= 0 && idx < sockets.length && sockets[idx] != null) {
            return sockets[idx];
        }
        return new Vector3f(defX, defY, defZ);
    }

    private static Vector3f slotDir(Vector3f[] dirs, int idx, float fx, float fy, float fz) {
        return computeAimDir(fx, fy, fz, (dirs != null && idx >= 0 && idx < dirs.length) ? dirs[idx] : null);
    }

    private static void drawLineSegmentsDual(Matrix4f poseMat, List<float[]> segs, int coreRgb, int outerRgb, float halfW, float alpha) {
        if (segs.isEmpty() || alpha <= 0.01F) return;
        Matrix4f mv = new Matrix4f(RenderSystem.getModelViewMatrix()).mul(poseMat);
        drawLightningPassInternal(mv, segs, coreRgb, halfW, alpha);
        KaijuPostProcessor.queueGlowTask(depth ->
                drawLightningPassInternal(mv, segs, outerRgb, halfW * 1.55F, Mth.clamp(alpha * 0.90F, 0.0F, 1.0F)));
    }

    private static float[] buildIcosphere(int subdivisions) {
        float t = (float) ((1.0 + Math.sqrt(5.0)) / 2.0);
        List<Vector3f> verts = new ArrayList<>();
        float[][] raw = {
            {-1, t, 0}, {1, t, 0}, {-1, -t, 0}, {1, -t, 0},
            {0, -1, t}, {0, 1, t}, {0, -1, -t}, {0, 1, -t},
            {t, 0, -1}, {t, 0, 1}, {-t, 0, -1}, {-t, 0, 1}
        };
        for (float[] p : raw) verts.add(new Vector3f(p[0], p[1], p[2]).normalize());
        int[][] faces = {
            {0, 11, 5}, {0, 5, 1}, {0, 1, 7}, {0, 7, 10}, {0, 10, 11},
            {1, 5, 9}, {5, 11, 4}, {11, 10, 2}, {10, 7, 6}, {7, 1, 8},
            {3, 9, 4}, {3, 4, 2}, {3, 2, 6}, {3, 6, 8}, {3, 8, 9},
            {4, 9, 5}, {2, 4, 11}, {6, 2, 10}, {8, 6, 7}, {9, 8, 1}
        };
        List<int[]> tris = new ArrayList<>(List.of(faces));
        Map<Long, Integer> midCache = new LinkedHashMap<>();
        for (int sub = 0; sub < subdivisions; sub++) {
            List<int[]> next = new ArrayList<>(tris.size() * 4);
            for (int[] tri : tris) {
                int a = midPoint(tri[0], tri[1], verts, midCache);
                int b = midPoint(tri[1], tri[2], verts, midCache);
                int c = midPoint(tri[2], tri[0], verts, midCache);
                next.add(new int[]{tri[0], a, c});
                next.add(new int[]{tri[1], b, a});
                next.add(new int[]{tri[2], c, b});
                next.add(new int[]{a, b, c});
            }
            tris = next;
        }
        float[] out = new float[tris.size() * 9];
        int p = 0;
        for (int[] tri : tris) {
            for (int idx : tri) {
                Vector3f v = verts.get(idx);
                out[p++] = v.x; out[p++] = v.y; out[p++] = v.z;
            }
        }
        return out;
    }

    private static int midPoint(int i1, int i2, List<Vector3f> verts, Map<Long, Integer> cache) {
        long key = i1 < i2 ? (((long) i1 << 32) | i2) : (((long) i2 << 32) | i1);
        Integer cached = cache.get(key);
        if (cached != null) return cached;
        Vector3f mid = new Vector3f(verts.get(i1)).add(verts.get(i2)).normalize();
        int idx = verts.size();
        verts.add(mid);
        cache.put(key, idx);
        return idx;
    }

    private KaijuVfxRenderer() {}
}
