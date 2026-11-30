package cn.academy.biohum.client;

import cn.academy.biohum.EncounterDomainManager;
import cn.academy.biohum.Payloads;
import cn.academy.biohum.PresentationConfig;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Client renderer for Othinus's 5-beat local encounter phase domain and coordinator
 * for High Priest's TectonicRidgeRenderer.
 *
 * Key rc9 visual upgrades:
 * 1. `registerBuffers(RegisterRenderBuffersEvent)` registers ALL domain-dedicated opaque & translucent
 *    RenderTypes (both Othinus and High Priest), rendered strictly opaque-first then translucent-second.
 * 2. Beat 2 wavefront replaces the legacy flat 48m x 20m sky curtain with a thin (0.24m) contour-following
 *    architectural cross-section seam hugging actual road curbs, terraces, and real building wall corners,
 *    driven by server-synced `waveProgress`.
 * 3. Beat 3 & 4 skyline replaces flat 2D purple rectangles with grounded 3D volumetric buildings
 *    (front facades, side return walls, roofs, setbacks, cornices, window mullions) across near/mid/far tiers.
 * 4. Beat 4 Black Moon is a true layered 3D sphere (terminator shading, crater depth, tight double corona)
 *    positioned behind the street building corner & walkable facade archway for genuine parallax occlusion.
 */
public final class EncounterPhaseRenderer {
    static final RenderType SOLID_PHASE = RenderType.create(
            "biohum_phase_solid",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.TRIANGLES,
            131072,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader))
                    .setTransparencyState(RenderStateShard.NO_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_DEPTH_WRITE)
                    .createCompositeState(false)
    );

    static final RenderType PHASE_TRANSLUCENT = RenderType.create(
            "biohum_phase_translucent",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.TRIANGLES,
            65536,
            false,
            true,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(GameRenderer::getPositionColorShader))
                    .setTransparencyState(RenderStateShard.TRANSLUCENT_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_WRITE)
                    .createCompositeState(false)
    );

    /** Registers all domain-specific opaque and translucent buffers (wired into BioClient). */
    public static void registerBuffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(SOLID_PHASE);
        event.registerRenderBuffer(PHASE_TRANSLUCENT);
        TectonicRidgeRenderer.registerBuffers(event);
    }

    private static ClientLevel seenLevel;
    private static final Map<UUID, Payloads.DomainState> ACTIVE = new LinkedHashMap<>();

    public static void receive(Payloads.DomainState state) {
        var mc = Minecraft.getInstance();
        if (mc.level != seenLevel) {
            seenLevel = mc.level;
            ACTIVE.clear();
        }
        if (state.kind() == null || state.kind().isEmpty()) {
            ACTIVE.remove(state.id());
        } else {
            BioGrandMaterial.setGlowEnabled(state.glowEnabled());
            ACTIVE.put(state.id(), state);
        }
    }

    public static int activeCount() { return ACTIVE.size(); }

    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (mc.level != seenLevel) {
            seenLevel = mc.level;
            ACTIVE.clear();
            return;
        }
        if (ACTIVE.isEmpty()) return;

        Vec3 camera = event.getCamera().getPosition();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack stack = event.getPoseStack();
        long now = mc.level.getGameTime();
        var buffers = mc.renderBuffers().bufferSource();
        var pose = stack.last();

        // PASS 1: All Opaque Depth-Writing Domain Geometry (Priest Strata + Othinus 3D City, 3D Black Moon, Cut Core, Debris)
        TectonicRidgeRenderer.renderOpaque(ACTIVE.values(), stack, camera, partial);

        boolean drewSolidPhase = false;
        for (var d : ACTIVE.values()) {
            if (!EncounterDomainManager.KIND_OTHINUS.equals(d.kind())) continue;
            Vec3 origin = Vec3.atBottomCenterOf(d.origin());
            if (camera.distanceTo(origin) > 118.0) continue;

            float age = (now - d.started()) + partial;
            double fx = d.dirX(), fz = d.dirZ();
            double rx = -fz, rz = fx;
            var solid = buffers.getBuffer(SOLID_PHASE);

            if (!d.restoring()) {
                if (age >= EncounterDomainManager.OTHINUS_WINDUP && d.waveProgress() < 0.995f && age <= 108f) {
                    double waveDist = Mth.lerp(d.waveProgress(), -d.radius() - 0.5, d.radius() + 3.0);
                    renderContourCrossSectionOpaque(mc.level, solid, pose, d.origin(), camera, fx, fz, rx, rz, d.radius(), waveDist);
                    drewSolidPhase = true;
                }
                if (age >= 44f) {
                    float skyIn = Mth.clamp((age - 44f) / 30f, 0f, 1f);
                    renderVolumetricPhaseCity(solid, pose, origin, camera, fx, fz, rx, rz, skyIn, d.glowEnabled());
                    drewSolidPhase = true;
                }
                if (age >= EncounterDomainManager.OTHINUS_REWRITE_END - 10) {
                    float cT = Mth.clamp((age - (EncounterDomainManager.OTHINUS_REWRITE_END - 10)) / 32f, 0f, 1f);
                    float cAge = Math.max(0f, age - EncounterDomainManager.OTHINUS_REWRITE_END);
                    renderLayered3DBlackMoonOpaque(solid, pose, origin, camera, fx, fz, rx, rz, cT, d.glowEnabled());
                    renderLiftingDebrisOpaque(solid, pose, d, origin, camera, fx, fz, rx, rz, cT, cAge);
                    drewSolidPhase = true;
                }
            } else {
                float fadeOut = 1.0f - Mth.clamp(d.waveProgress(), 0f, 1f);
                if (fadeOut > 0.04f) {
                    renderVolumetricPhaseCity(solid, pose, origin, camera, fx, fz, rx, rz, fadeOut, d.glowEnabled());
                    drewSolidPhase = true;
                }
            }
        }
        if (drewSolidPhase) {
            buffers.endBatch(SOLID_PHASE);
        }

        // PASS 2: All Translucent Depth-Tested Domain Cues (Priest Basal Dust + Othinus Windup, Thin Cut Seam, Tight Corona, Restore Wave)
        TectonicRidgeRenderer.renderTranslucent(ACTIVE.values(), stack, camera, partial);

        boolean drewTransPhase = false;
        for (var d : ACTIVE.values()) {
            if (!EncounterDomainManager.KIND_OTHINUS.equals(d.kind())) continue;
            Vec3 origin = Vec3.atBottomCenterOf(d.origin());
            if (camera.distanceTo(origin) > 118.0) continue;

            float age = (now - d.started()) + partial;
            Vec3 anchor = Vec3.atBottomCenterOf(d.anchor());
            Vec3 crosswalk = Vec3.atBottomCenterOf(d.crosswalk());
            double fx = d.dirX(), fz = d.dirZ();
            double rx = -fz, rz = fx;
            boolean glow = d.glowEnabled();
            var trans = buffers.getBuffer(PHASE_TRANSLUCENT);

            if (d.restoring()) {
                renderRestoreWave(mc.level, trans, pose, d.anchor(), anchor, camera, d.radius(), d.waveProgress(), glow);
                drewTransPhase = true;
            } else {
                if (age < EncounterDomainManager.OTHINUS_WINDUP + 8f) {
                    float wT = Mth.clamp(age / (float) EncounterDomainManager.OTHINUS_WINDUP, 0f, 1f);
                    renderWindupCues(mc.level, trans, pose, d.origin(), origin, anchor, crosswalk, camera, fx, fz, rx, rz, wT);
                    drewTransPhase = true;
                }
                if (glow && age >= EncounterDomainManager.OTHINUS_WINDUP && d.waveProgress() < 0.995f && age <= 108f) {
                    double waveDist = Mth.lerp(d.waveProgress(), -d.radius() - 0.5, d.radius() + 3.0);
                    renderContourCrossSectionSeam(mc.level, trans, pose, d.origin(), camera, fx, fz, rx, rz, d.radius(), waveDist);
                    drewTransPhase = true;
                }
                if (age >= EncounterDomainManager.OTHINUS_REWRITE_END - 10) {
                    float cT = Mth.clamp((age - (EncounterDomainManager.OTHINUS_REWRITE_END - 10)) / 32f, 0f, 1f);
                    float cAge = Math.max(0f, age - EncounterDomainManager.OTHINUS_REWRITE_END);
                    renderLayered3DBlackMoonCorona(trans, pose, origin, camera, fx, fz, rx, rz, cT, glow);
                    renderLiftingDebrisShadows(trans, pose, d, origin, camera, fx, fz, rx, rz, cT, cAge);
                    drewTransPhase = true;
                }
            }
        }
        if (drewTransPhase) {
            buffers.endBatch(PHASE_TRANSLUCENT);
        }
    }

    /**
     * Beat 1 (Windup): 3 grounded environmental inconsistency cues tied to the exact streetlamp & crosswalk:
     * 1) Window pane shadows rising along opposite building wall;
     * 2) Streetlamp shadow at `anchor` rotating counter-sunward across pavement;
     * 3) Crosswalk stripe refraction lines at `crosswalk` shearing forward (+right) and backward (-left).
     */
    private static void renderWindupCues(ClientLevel level, VertexConsumer trans, PoseStack.Pose pose,
                                         BlockPos originBlock, Vec3 origin, Vec3 anchor, Vec3 crosswalk, Vec3 camera,
                                         double fx, double fz, double rx, double rz, float t) {
        float c1 = Mth.clamp(t / 0.68f, 0f, 1f);
        int winCol = ((int) (0x9E * (1f - 0.25f * c1)) << 24) | 0x141122;
        for (int i = -2; i <= 2; i++) {
            double wx = origin.x + fx * 11.85 + rx * (i * 2.3);
            double wz = origin.z + fz * 11.85 + rz * (i * 2.3);
            BlockPos wallProbe = BlockPos.containing(wx + fx * 0.4, origin.y + 3.0, wz + fz * 0.4);
            if (!level.getBlockState(wallProbe).isAir()) {
                double cx = wx - camera.x, cz = wz - camera.z;
                double cy = origin.y + 1.6 + c1 * 4.2 - camera.y;
                TectonicRidgeRenderer.quad(trans, pose,
                        cx - rx * 0.58, cy, cz - rz * 0.58,
                        cx + rx * 0.58, cy, cz + rz * 0.58,
                        cx + rx * 0.58, cy + 1.05, cz + rz * 0.58,
                        cx - rx * 0.58, cy + 1.05, cz - rz * 0.58, winCol);
            }
        }

        if (t > 0.18f) {
            float c2 = Mth.clamp((t - 0.18f) / 0.82f, 0f, 1f);
            double angle = -0.35 - c2 * 1.45; // rotates counter to sun direction
            double sx = fx * Math.cos(angle) - rx * Math.sin(angle);
            double sz = fz * Math.cos(angle) - rz * Math.sin(angle);
            double ax = anchor.x - camera.x;
            double ay = sampleSurfaceTopY(level, BlockPos.containing(anchor.x, originBlock.getY(), anchor.z)) + 0.03 - camera.y;
            double az = anchor.z - camera.z;
            double px = -sz * 0.20, pz = sx * 0.20;
            int shCol = ((int) (0xB0 * Math.min(1f, c2 * 1.3f)) << 24) | 0x090812;
            TectonicRidgeRenderer.quad(trans, pose,
                    ax - px, ay, az - pz,
                    ax + px, ay, az + pz,
                    ax + sx * 6.2 + px * 1.45, ay, az + sz * 6.2 + pz * 1.45,
                    ax + sx * 6.2 - px * 1.45, ay, az + sz * 6.2 - pz * 1.45, shCol);
        }

        if (t > 0.36f) {
            float c3 = Mth.clamp((t - 0.36f) / 0.64f, 0f, 1f);
            int lineCol = ((int) (0x82 * c3) << 24) | 0xd6c8f0;
            for (int lane = -2; lane <= 2; lane++) {
                if (lane == 0) continue; // untouched center reference lane stays still!
                double shearShift = (lane > 0 ? 1.0 : -1.0) * c3 * 1.85;
                double x0 = crosswalk.x + fx * shearShift + rx * (lane * 2.2) - camera.x;
                double z0 = crosswalk.z + fz * shearShift + rz * (lane * 2.2) - camera.z;
                double y0 = origin.y + 0.035 - camera.y;
                TectonicRidgeRenderer.quad(trans, pose,
                        x0 - rx * 0.32, y0, z0 - rz * 0.32,
                        x0 + rx * 0.32, y0, z0 + rz * 0.32,
                        x0 + fx * 2.4 + rx * 0.32, y0, z0 + fz * 2.4 + rz * 0.32,
                        x0 + fx * 2.4 - rx * 0.32, y0, z0 + fz * 2.4 - rz * 0.32, lineCol);
            }
        }
    }

    /**
     * Beat 2 (Takeover — Opaque Cut Core): Thin (0.24m) architectural cross-section ribbon
     * that hugs ONLY real ground, curbs, terraces, and solid building wall corners—ZERO sky curtain!
     */
    private static void renderContourCrossSectionOpaque(ClientLevel level, VertexConsumer solid, PoseStack.Pose pose,
                                                        BlockPos originPos, Vec3 camera,
                                                        double fx, double fz, double rx, double rz,
                                                        int radius, double waveDist) {
        double nx = fx * 0.88 + rx * 0.48;
        double nz = fz * 0.88 + rz * 0.48;
        double tx = -fx * 0.48 + rx * 0.88;
        double tz = -fz * 0.48 + rz * 0.88;

        double halfBand = 0.13;
        double step = 0.85;
        int steps = (int) Math.ceil((radius * 1.88) / step);
        int oy = originPos.getY();
        int cutDark = 0xFF171426;
        int cutBevel = 0xFF2E2845;

        double prevX = 0, prevZ = 0, prevY = Double.NaN;
        for (int i = -steps; i <= steps; i++) {
            double tau = i * step;
            if (waveDist * waveDist + tau * tau > (radius + 1.5) * (radius + 1.5)) {
                prevY = Double.NaN;
                continue;
            }
            double wx = originPos.getX() + 0.5 + nx * waveDist + tx * tau;
            double wz = originPos.getZ() + 0.5 + nz * waveDist + tz * tau;
            BlockPos colBase = BlockPos.containing(wx, oy, wz);
            double surfY = sampleSurfaceTopY(level, colBase);

            double rxCam = wx - camera.x;
            double rzCam = wz - camera.z;
            double ryCam = surfY - camera.y;

            if (!Double.isNaN(prevY) && Math.abs(ryCam - prevY) <= 4.5) {
                // Thin horizontal/stepped ground-hugging cut strip (0.26m wide, 0.22m lip)
                TectonicRidgeRenderer.quad(solid, pose,
                        prevX - nx * halfBand, prevY + 0.03, prevZ - nz * halfBand,
                        rxCam - nx * halfBand, ryCam + 0.03, rzCam - nz * halfBand,
                        rxCam + nx * halfBand, ryCam + 0.03, rzCam + nz * halfBand,
                        prevX + nx * halfBand, prevY + 0.03, prevZ + nz * halfBand, cutBevel);
                TectonicRidgeRenderer.quad(solid, pose,
                        prevX, prevY - 0.16, prevZ,
                        rxCam, ryCam - 0.16, rzCam,
                        rxCam, ryCam + 0.22, rzCam,
                        prevX, prevY + 0.22, prevZ, cutDark);
            }

            // Climb vertical building wall ONLY where actual solid wall blocks exist in ClientLevel!
            double wallTop = sampleWallTopY(level, colBase, surfY);
            if (wallTop > surfY + 0.8) {
                double wy0 = surfY - camera.y;
                double wy1 = wallTop + 0.04 - camera.y;
                TectonicRidgeRenderer.drawShadedBox(solid, pose,
                        rxCam, 0.5 * (wy0 + wy1), rzCam,
                        0.15, 0.5 * (wy1 - wy0), 0.15, cutBevel, cutDark, cutDark);
            }

            prevX = rxCam;
            prevZ = rzCam;
            prevY = ryCam;
        }
    }

    /** Beat 2 (Takeover — Thin Translucent Seam Accent, max 0.10m hairline along actual contour). */
    private static void renderContourCrossSectionSeam(ClientLevel level, VertexConsumer trans, PoseStack.Pose pose,
                                                      BlockPos originPos, Vec3 camera,
                                                      double fx, double fz, double rx, double rz,
                                                      int radius, double waveDist) {
        double nx = fx * 0.88 + rx * 0.48;
        double nz = fz * 0.88 + rz * 0.48;
        double tx = -fx * 0.48 + rx * 0.88;
        double tz = -fz * 0.48 + rz * 0.88;

        double step = 0.85;
        int steps = (int) Math.ceil((radius * 1.88) / step);
        int oy = originPos.getY();
        int seamCol = 0xB8E0B46A;

        double prevX = 0, prevZ = 0, prevY = Double.NaN;
        for (int i = -steps; i <= steps; i++) {
            double tau = i * step;
            if (waveDist * waveDist + tau * tau > (radius + 1.5) * (radius + 1.5)) {
                prevY = Double.NaN;
                continue;
            }
            double wx = originPos.getX() + 0.5 + nx * waveDist + tx * tau;
            double wz = originPos.getZ() + 0.5 + nz * waveDist + tz * tau;
            BlockPos colBase = BlockPos.containing(wx, oy, wz);
            double surfY = sampleSurfaceTopY(level, colBase);

            double rxCam = wx - camera.x;
            double rzCam = wz - camera.z;
            double ryCam = surfY - camera.y;

            if (!Double.isNaN(prevY) && Math.abs(ryCam - prevY) <= 4.5) {
                TectonicRidgeRenderer.quad(trans, pose,
                        prevX - nx * 0.05, prevY + 0.24, prevZ - nz * 0.05,
                        rxCam - nx * 0.05, ryCam + 0.24, rzCam - nz * 0.05,
                        rxCam + nx * 0.05, ryCam + 0.24, rzCam + nz * 0.05,
                        prevX + nx * 0.05, prevY + 0.24, prevZ + nz * 0.05, seamCol);
            }
            double wallTop = sampleWallTopY(level, colBase, surfY);
            if (wallTop > surfY + 0.8) {
                TectonicRidgeRenderer.quad(trans, pose,
                        rxCam - tx * 0.08, surfY - camera.y, rzCam - tz * 0.08,
                        rxCam + tx * 0.08, surfY - camera.y, rzCam + tz * 0.08,
                        rxCam + tx * 0.08, wallTop + 0.06 - camera.y, rzCam + tz * 0.08,
                        rxCam - tx * 0.08, wallTop + 0.06 - camera.y, rzCam - tz * 0.08, seamCol);
            }
            prevX = rxCam;
            prevZ = rzCam;
            prevY = ryCam;
        }
    }

    private static double sampleSurfaceTopY(ClientLevel level, BlockPos base) {
        for (int dy = 4; dy >= -4; dy--) {
            BlockPos p = base.offset(0, dy, 0);
            BlockState st = level.getBlockState(p);
            if (!st.isAir() && !st.getCollisionShape(level, p).isEmpty()) {
                double maxY = st.getCollisionShape(level, p).max(net.minecraft.core.Direction.Axis.Y);
                return p.getY() + (Double.isFinite(maxY) && maxY > 0 ? maxY : 1.0);
            }
        }
        return base.getY();
    }

    private static double sampleWallTopY(ClientLevel level, BlockPos base, double groundTop) {
        double top = groundTop;
        for (int dy = 1; dy <= 14; dy++) {
            BlockPos p = base.offset(0, dy, 0);
            BlockState st = level.getBlockState(p);
            if (!st.isAir() && !st.getCollisionShape(level, p).isEmpty()) {
                top = p.getY() + 1.0;
            }
        }
        return top;
    }

    /**
     * Beat 3 & 4: Grounded 3D Volumetric Phase City across Near (35-44m), Mid (52-64m), and Far (72-86m) tiers.
     * Each building is a true 3D multi-face architectural mass (front wall, left/right side return walls,
     * roof slab, stepped upper setback tier, cornice bands, and recessed window strips) written to `SOLID_PHASE`
     * so near buildings genuinely occlude far buildings and real street walls genuinely occlude the vista.
     */
    private static void renderVolumetricPhaseCity(VertexConsumer solid, PoseStack.Pose pose,
                                                  Vec3 origin, Vec3 camera,
                                                  double fx, double fz, double rx, double rz,
                                                  float fadeIn, boolean glow) {
        if (fadeIn <= 0.02f) return;
        // {dist, lateralOffset, width, depth, height, tier(0=near,1=mid,2=far)}
        double[][] towers = {
                // Near flank & aperture-framed towers (35..43m)
                {36.0, -18.5, 6.4, 5.8, 19.5, 0},
                {38.5,  -4.2, 5.2, 5.0, 16.0, 0},
                {37.0,  15.2, 6.8, 6.2, 22.0, 0},
                {42.0,  26.0, 7.6, 6.5, 25.5, 0},
                // Mid avenue monoliths (52..63m)
                {53.0, -28.0, 8.8, 7.6, 31.0, 1},
                {55.5, -10.8, 7.4, 7.0, 35.5, 1},
                {57.0,   1.8, 6.6, 6.4, 28.0, 1},
                {54.5,  21.5, 8.2, 7.4, 38.0, 1},
                // Far skyline citadels (73..86m)
                {74.0, -38.0, 11.0, 9.5, 44.0, 2},
                {78.0, -17.5,  9.8, 8.8, 51.0, 2},
                {81.0,   5.5, 10.4, 9.2, 47.0, 2},
                {76.5,  32.5, 11.5, 9.8, 54.0, 2}
        };

        int maxCount = PresentationConfig.quality() == PresentationConfig.Quality.LOW ? 7 : towers.length;
        for (int i = 0; i < maxCount; i++) {
            double[] t = towers[i];
            double dist = t[0], lat = t[1], w = t[2], d = t[3];
            double rise = Mth.clamp((fadeIn - (int) t[5] * 0.12f) / 0.88f, 0.0, 1.0);
            if (rise <= 0.02) continue;
            double h = t[4] * (0.28 + 0.72 * rise);
            int tier = (int) t[5];

            double cx = origin.x + fx * dist + rx * lat - camera.x;
            double cz = origin.z + fz * dist + rz * lat - camera.z;
            double yBase = origin.y - 6.0 - camera.y;
            double yRoof = origin.y + h - camera.y;

            // Atmospheric depth palette: crisp architectural slate-stone near, cooler twilight basalt far
            int frontCol = switch (tier) {
                case 0 -> 0xFF2A2D38;
                case 1 -> 0xFF202330;
                default -> 0xFF171926;
            };
            int leftSideCol = switch (tier) {
                case 0 -> 0xFF383C4A;
                case 1 -> 0xFF2B2F3F;
                default -> 0xFF1E2131;
            };
            int rightSideCol = switch (tier) {
                case 0 -> 0xFF1B1D26;
                case 1 -> 0xFF151721;
                default -> 0xFF10121B;
            };
            int roofCol = switch (tier) {
                case 0 -> 0xFF474C5C;
                case 1 -> 0xFF363A4A;
                default -> 0xFF262938;
            };
            int corniceCol = glow ? 0xFF564B63 : 0xFF3F4352;
            int winDark = 0xFF0E1017;
            int winLit = glow ? 0xFF8C7A5B : 0xFF323645;

            drawOrientedBuildingBox(solid, pose, cx, cz, yBase, yRoof, w * 0.5, d * 0.5,
                    fx, fz, rx, rz, frontCol, leftSideCol, rightSideCol, roofCol);

            // Architectural roof parapet / cornice band
            drawOrientedBuildingBox(solid, pose, cx, cz, yRoof - 0.55, yRoof + 0.28, w * 0.53, d * 0.53,
                    fx, fz, rx, rz, corniceCol, leftSideCol, rightSideCol, roofCol);

            // Stepped setback penthouse mass on top of main tower (eliminates flat-box monotony)
            if (h > 14.0) {
                double phH = h * (i % 2 == 0 ? 0.18 : 0.24);
                drawOrientedBuildingBox(solid, pose,
                        cx + fx * (d * 0.08), cz + fz * (d * 0.08),
                        yRoof + 0.28, yRoof + 0.28 + phH,
                        w * 0.31, d * 0.31,
                        fx, fz, rx, rz, frontCol, leftSideCol, rightSideCol, roofCol);
            }

            // Front-face recessed vertical window bays (near & mid tiers)
            if (tier <= 1 && PresentationConfig.quality() != PresentationConfig.Quality.LOW) {
                double frontX = cx - fx * (d * 0.5 + 0.05);
                double frontZ = cz - fz * (d * 0.5 + 0.05);
                int cols = 3;
                int floors = Math.min(7, Math.max(2, (int) (h / 4.6)));
                for (int c = -1; c <= 1; c++) {
                    double bayOffset = c * (w * 0.27);
                    double bayHalfW = w * 0.085;
                    for (int fl = 0; fl < floors; fl++) {
                        double wy0 = origin.y + 2.2 + fl * 4.2 - camera.y;
                        double wy1 = wy0 + 2.3;
                        if (wy1 > yRoof - 1.2) break;
                        boolean lit = ((i * 5 + fl * 3 + c + 2) % 7 == 0);
                        int wCol = lit ? winLit : winDark;
                        double xA = frontX + rx * (bayOffset - bayHalfW);
                        double zA = frontZ + rz * (bayOffset - bayHalfW);
                        double xB = frontX + rx * (bayOffset + bayHalfW);
                        double zB = frontZ + rz * (bayOffset + bayHalfW);
                        TectonicRidgeRenderer.quad(solid, pose,
                                xA, wy0, zA, xB, wy0, zB, xB, wy1, zB, xA, wy1, zA, wCol);
                    }
                }
            }
        }
    }

    private static void drawOrientedBuildingBox(VertexConsumer solid, PoseStack.Pose pose,
                                                double cx, double cz, double y0, double y1,
                                                double hw, double hd,
                                                double fx, double fz, double rx, double rz,
                                                int frontCol, int leftCol, int rightCol, int roofCol) {
        // 4 base corners in oriented (forward, right) frame; front faces toward -forward (back toward intersection)
        double flX = cx - fx * hd - rx * hw, flZ = cz - fz * hd - rz * hw;
        double frX = cx - fx * hd + rx * hw, frZ = cz - fz * hd + rz * hw;
        double brX = cx + fx * hd + rx * hw, brZ = cz + fz * hd + rz * hw;
        double blX = cx + fx * hd - rx * hw, blZ = cz + fz * hd - rz * hw;

        // Front facade (facing street)
        TectonicRidgeRenderer.quad(solid, pose, flX, y0, flZ, frX, y0, frZ, frX, y1, frZ, flX, y1, flZ, frontCol);
        // Left return wall (-right)
        TectonicRidgeRenderer.quad(solid, pose, blX, y0, blZ, flX, y0, flZ, flX, y1, flZ, blX, y1, blZ, leftCol);
        // Right return wall (+right)
        TectonicRidgeRenderer.quad(solid, pose, frX, y0, frZ, brX, y0, brZ, brX, y1, brZ, frX, y1, frZ, rightCol);
        // Back wall
        TectonicRidgeRenderer.quad(solid, pose, brX, y0, brZ, blX, y0, blZ, blX, y1, blZ, brX, y1, brZ, rightCol);
        // Roof slab
        TectonicRidgeRenderer.quad(solid, pose, flX, y1, flZ, frX, y1, frZ, brX, y1, brZ, blX, y1, blZ, roofCol);
    }

    /**
     * Beat 4 (Climax — Opaque 3D Sphere): True 3D multi-band spherical Black Moon positioned at
     * dist=52m, lateral=+8.8m, y=13.8m (radius=13.0m) so the real street building corner & roofline
     * genuinely occlude its lower-left quadrant while the carved facade archway reveals its inner limb!
     */
    private static void renderLayered3DBlackMoonOpaque(VertexConsumer solid, PoseStack.Pose pose,
                                                       Vec3 origin, Vec3 camera,
                                                       double fx, double fz, double rx, double rz,
                                                       float appear, boolean glow) {
        if (appear <= 0.01f) return;
        double dist = 52.0;
        double lateral = 8.8;
        double cx = origin.x + fx * dist + rx * lateral - camera.x;
        double cy = origin.y + Mth.lerp(appear, 22.0, 13.8) - camera.y;
        double cz = origin.z + fz * dist + rz * lateral - camera.z;
        double radius = 13.0 * (0.72 + 0.28 * appear);

        int latBands = PresentationConfig.quality() == PresentationConfig.Quality.LOW ? 10 : 16;
        int lonSegs = PresentationConfig.quality() == PresentationConfig.Quality.LOW ? 20 : 32;

        // Oblique eclipse rim-light direction (upper-right limb grazing terminator)
        Vec3 lightDir = new Vec3(rx * 0.72 - fx * 0.34, 0.58, rz * 0.72 - fz * 0.34).normalize();

        for (int i = 0; i < latBands; i++) {
            double phi0 = ((double) i / latBands - 0.5) * Math.PI;
            double phi1 = ((double) (i + 1) / latBands - 0.5) * Math.PI;
            double cp0 = Math.cos(phi0), sp0 = Math.sin(phi0);
            double cp1 = Math.cos(phi1), sp1 = Math.sin(phi1);

            for (int j = 0; j < lonSegs; j++) {
                double th0 = (j * 2.0 * Math.PI) / lonSegs;
                double th1 = ((j + 1) * 2.0 * Math.PI) / lonSegs;

                Vec3 n00 = new Vec3(cp0 * Math.cos(th0), sp0, cp0 * Math.sin(th0));
                Vec3 n10 = new Vec3(cp0 * Math.cos(th1), sp0, cp0 * Math.sin(th1));
                Vec3 n11 = new Vec3(cp1 * Math.cos(th1), sp1, cp1 * Math.sin(th1));
                Vec3 n01 = new Vec3(cp1 * Math.cos(th0), sp1, cp1 * Math.sin(th0));

                Vec3 p00 = new Vec3(cx + n00.x * radius, cy + n00.y * radius, cz + n00.z * radius);
                Vec3 p10 = new Vec3(cx + n10.x * radius, cy + n10.y * radius, cz + n10.z * radius);
                Vec3 p11 = new Vec3(cx + n11.x * radius, cy + n11.y * radius, cz + n11.z * radius);
                Vec3 p01 = new Vec3(cx + n01.x * radius, cy + n01.y * radius, cz + n01.z * radius);

                int c00 = shadeBlackMoonSurface(n00, p00, lightDir, glow);
                int c10 = shadeBlackMoonSurface(n10, p10, lightDir, glow);
                int c11 = shadeBlackMoonSurface(n11, p11, lightDir, glow);
                int c01 = shadeBlackMoonSurface(n01, p01, lightDir, glow);

                TectonicRidgeRenderer.tri(solid, pose, p00.x, p00.y, p00.z, c00, p10.x, p10.y, p10.z, c10, p11.x, p11.y, p11.z, c11);
                TectonicRidgeRenderer.tri(solid, pose, p00.x, p00.y, p00.z, c00, p11.x, p11.y, p11.z, c11, p01.x, p01.y, p01.z, c01);
            }
        }
    }

    private static int shadeBlackMoonSurface(Vec3 normal, Vec3 viewVecFromCam, Vec3 lightDir, boolean glow) {
        Vec3 toCam = viewVecFromCam.lengthSqr() > 1e-4 ? viewVecFromCam.scale(-1.0 / viewVecFromCam.length()) : new Vec3(0, 0, 1);
        double ndotv = Mth.clamp(normal.dot(toCam), 0.0, 1.0);
        double fresnel = Math.pow(1.0 - ndotv, 2.8);
        double terminator = Mth.clamp(normal.dot(lightDir) * 0.85 + 0.22, 0.0, 1.0);

        // Subtle lunar basalt maria / crater depth modulation so 3D spherical curvature reads clearly
        double maria = 0.5 + 0.5 * Math.sin(normal.x * 4.3 + normal.y * 3.7 - normal.z * 4.9)
                * Math.cos(normal.y * 6.1 + normal.z * 2.8);
        double baseTone = 0.035 + 0.045 * maria * (0.35 + 0.65 * terminator);

        double rimBoost = fresnel * (0.28 + 0.52 * terminator);
        double r = baseTone * 0.92 + rimBoost * (glow ? 0.52 : 0.20);
        double g = baseTone * 0.90 + rimBoost * (glow ? 0.35 : 0.19);
        double b = baseTone * 1.12 + rimBoost * (glow ? 0.24 : 0.24);

        int ir = Mth.clamp((int) (r * 255.0), 6, 165);
        int ig = Mth.clamp((int) (g * 255.0), 6, 132);
        int ib = Mth.clamp((int) (b * 255.0), 9, 140);
        return (0xFF << 24) | (ir << 16) | (ig << 8) | ib;
    }

    /** Beat 4 (Climax — Tight Layered Eclipse Corona, never washing out street or sphere). */
    private static void renderLayered3DBlackMoonCorona(VertexConsumer trans, PoseStack.Pose pose,
                                                       Vec3 origin, Vec3 camera,
                                                       double fx, double fz, double rx, double rz,
                                                       float appear, boolean glow) {
        if (appear <= 0.01f) return;
        double dist = 52.0;
        double lateral = 8.8;
        Vec3 center = new Vec3(
                origin.x + fx * dist + rx * lateral - camera.x,
                origin.y + Mth.lerp(appear, 22.0, 13.8) - camera.y,
                origin.z + fz * dist + rz * lateral - camera.z
        );
        double radius = 13.0 * (0.72 + 0.28 * appear);

        Vec3 viewAxis = center.lengthSqr() > 1e-4 ? center.normalize() : new Vec3(fx, 0, fz);
        Vec3 u = GrandMeshKit.orthoA(viewAxis);
        Vec3 w = viewAxis.cross(u).normalize();

        int segs = PresentationConfig.quality() == PresentationConfig.Quality.LOW ? 24 : 36;
        int innerCol = glow ? (((int) (145 * appear) << 24) | 0xCFA060) : (((int) (90 * appear) << 24) | 0x454759);
        int outerCol = ((int) (0) << 24) | (glow ? 0x3D2D52 : 0x1D1F2B);
        int midVeilCol = glow ? (((int) (68 * appear) << 24) | 0x4B3866) : (((int) (42 * appear) << 24) | 0x262836);

        double r0 = radius * 1.005;
        double r1 = radius * 1.038;
        double r2 = radius * 1.095;
        for (int i = 0; i < segs; i++) {
            double a0 = (i * Math.PI * 2.0) / segs;
            double a1 = ((i + 1) * Math.PI * 2.0) / segs;
            // Asymmetric solar-eclipse limb brightening on upper-right crescent
            double asym = 0.55 + 0.45 * Math.cos(a0 - 0.65);
            int cIn = scaleAlpha(innerCol, asym);
            int cMid = scaleAlpha(midVeilCol, asym);

            Vec3 d0 = u.scale(Math.cos(a0)).add(w.scale(Math.sin(a0)));
            Vec3 d1 = u.scale(Math.cos(a1)).add(w.scale(Math.sin(a1)));

            Vec3 p00 = center.add(d0.scale(r0)), p10 = center.add(d1.scale(r0));
            Vec3 p01 = center.add(d0.scale(r1)), p11 = center.add(d1.scale(r1));
            Vec3 p02 = center.add(d0.scale(r2)), p12 = center.add(d1.scale(r2));

            TectonicRidgeRenderer.tri(trans, pose, p00.x, p00.y, p00.z, cIn, p10.x, p10.y, p10.z, cIn, p11.x, p11.y, p11.z, cMid);
            TectonicRidgeRenderer.tri(trans, pose, p00.x, p00.y, p00.z, cIn, p11.x, p11.y, p11.z, cMid, p01.x, p01.y, p01.z, cMid);

            TectonicRidgeRenderer.tri(trans, pose, p01.x, p01.y, p01.z, cMid, p11.x, p11.y, p11.z, cMid, p12.x, p12.y, p12.z, outerCol);
            TectonicRidgeRenderer.tri(trans, pose, p01.x, p01.y, p01.z, cMid, p12.x, p12.y, p12.z, outerCol, p02.x, p02.y, p02.z, outerCol);
        }
    }

    private static int scaleAlpha(int argb, double factor) {
        int a = Mth.clamp((int) (((argb >>> 24) & 0xFF) * factor), 0, 255);
        return (a << 24) | (argb & 0x00FFFFFF);
    }

    /** Beat 4: 3D road/curb slabs lifting ONLY from server-rewritten street columns (`d.columnCells()`). */
    private static void renderLiftingDebrisOpaque(VertexConsumer solid, PoseStack.Pose pose,
                                                  Payloads.DomainState d, Vec3 origin, Vec3 camera,
                                                  double fx, double fz, double rx, double rz,
                                                  float appear, float climaxAge) {
        if (appear <= 0.02f) return;
        int[] cells = d.columnCells();
        if (cells == null || cells.length == 0) return;

        int maxCount = PresentationConfig.quality() == PresentationConfig.Quality.LOW ? 6 : 12;
        int stride = Math.max(1, cells.length / maxCount);
        double pullX = -fx * 0.28 + rx * 0.18;
        double pullZ = -fz * 0.28 + rz * 0.18;

        int idx = 0;
        for (int c = 0; c < cells.length && idx < maxCount; c += stride) {
            int packed = cells[c];
            int dx = Payloads.DomainState.cellDx(packed);
            int dz = Payloads.DomainState.cellDz(packed);
            int hs = Payloads.DomainState.cellHalfSteps(packed);
            double surfY = origin.y + hs * 0.5;

            double phase = (idx * 0.23) % 1.0;
            double lift = appear * (0.65 + 2.6 * ((climaxAge * 0.011 + phase) % 1.0));
            double wx = d.origin().getX() + dx + 0.5 + pullX * lift - camera.x;
            double wy = surfY + 0.35 + lift - camera.y;
            double wz = d.origin().getZ() + dz + 0.5 + pullZ * lift - camera.z;

            double sx = 0.24 + (idx % 3) * 0.10;
            double sy = 0.12 + (idx % 2) * 0.08;
            double sz = 0.22 + ((idx + 1) % 3) * 0.10;
            boolean whiteStripe = (Payloads.DomainState.cellFlags(packed) & EncounterDomainManager.CELL_FLAG_CROSSWALK) != 0;
            int topC = whiteStripe ? 0xFFDADDE3 : 0xFF686B75;
            int sideC = whiteStripe ? 0xFF9498A3 : 0xFF42454F;
            TectonicRidgeRenderer.drawShadedBox(solid, pose, wx, wy, wz, sx, sy, sz, topC, sideC, 0xFF191A22);
            idx++;
        }
    }

    private static void renderLiftingDebrisShadows(VertexConsumer trans, PoseStack.Pose pose,
                                                   Payloads.DomainState d, Vec3 origin, Vec3 camera,
                                                   double fx, double fz, double rx, double rz,
                                                   float appear, float climaxAge) {
        if (appear <= 0.02f) return;
        int[] cells = d.columnCells();
        if (cells == null || cells.length == 0) return;

        int maxCount = PresentationConfig.quality() == PresentationConfig.Quality.LOW ? 6 : 12;
        int stride = Math.max(1, cells.length / maxCount);
        double pullX = -fx * 0.28 + rx * 0.18;
        double pullZ = -fz * 0.28 + rz * 0.18;

        int idx = 0;
        for (int c = 0; c < cells.length && idx < maxCount; c += stride) {
            int packed = cells[c];
            int dx = Payloads.DomainState.cellDx(packed);
            int dz = Payloads.DomainState.cellDz(packed);
            int hs = Payloads.DomainState.cellHalfSteps(packed);
            double surfY = origin.y + hs * 0.5;

            double phase = (idx * 0.23) % 1.0;
            double lift = appear * (0.65 + 2.6 * ((climaxAge * 0.011 + phase) % 1.0));
            double wx = d.origin().getX() + dx + 0.5 + pullX * lift - camera.x;
            double wz = d.origin().getZ() + dz + 0.5 + pullZ * lift - camera.z;
            double sx = (0.24 + (idx % 3) * 0.10) * Math.max(0.45, 1.0 - lift * 0.14);
            double sz = (0.22 + ((idx + 1) % 3) * 0.10) * Math.max(0.45, 1.0 - lift * 0.14);
            double shY = surfY + 0.03 - camera.y;
            int shCol = ((int) (115 * appear) << 24) | 0x07070C;
            TectonicRidgeRenderer.quad(trans, pose,
                    wx - sx, shY, wz - sz, wx + sx, shY, wz - sz,
                    wx + sx, shY, wz + sz, wx - sx, shY, wz + sz, shCol);
            idx++;
        }
    }

    /**
     * Beat 5 (Restore): Driven directly by server-synced `d.waveProgress()` (actual block-restoration progress!),
     * sweeping a low 0.35m contour-hugging reconnection seam outward from the streetlamp anchor.
     */
    private static void renderRestoreWave(ClientLevel level, VertexConsumer trans, PoseStack.Pose pose,
                                          BlockPos anchorPos, Vec3 anchor, Vec3 camera,
                                          int radius, float serverRestoreProgress, boolean glow) {
        float t = Mth.clamp(serverRestoreProgress, 0.02f, 1.0f);
        double r = Mth.lerp(t, 1.2, radius + 1.5);
        int segs = 32;
        float alpha = (1.0f - t * 0.85f) * (glow ? 0.42f : 0.24f);
        int col = ((int) (alpha * 255) << 24) | (glow ? 0xDFD5BE : 0x8A8D96);

        for (int i = 0; i < segs; i++) {
            double a0 = i * Math.PI * 2.0 / segs;
            double a1 = (i + 1) * Math.PI * 2.0 / segs;
            double wx0 = anchor.x + Math.cos(a0) * r, wz0 = anchor.z + Math.sin(a0) * r;
            double wx1 = anchor.x + Math.cos(a1) * r, wz1 = anchor.z + Math.sin(a1) * r;
            double y0 = sampleSurfaceTopY(level, BlockPos.containing(wx0, anchorPos.getY(), wz0)) + 0.03 - camera.y;
            double y1 = sampleSurfaceTopY(level, BlockPos.containing(wx1, anchorPos.getY(), wz1)) + 0.03 - camera.y;
            if (Math.abs(y1 - y0) > 3.5) continue;
            double x0 = wx0 - camera.x, z0 = wz0 - camera.z;
            double x1 = wx1 - camera.x, z1 = wz1 - camera.z;
            TectonicRidgeRenderer.quad(trans, pose, x0, y0, z0, x1, y1, z1, x1, y1 + 0.34, z1, x0, y0 + 0.34, z0, col);
        }
    }

    private EncounterPhaseRenderer() {}
}
