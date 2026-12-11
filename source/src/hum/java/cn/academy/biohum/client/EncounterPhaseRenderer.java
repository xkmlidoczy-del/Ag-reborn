package cn.academy.biohum.client;

import cn.academy.biohum.EncounterDomainManager;
import cn.academy.biohum.Payloads;
import cn.academy.biohum.PresentationConfig;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Client renderer for Othinus's 5-beat local encounter phase domain and coordinator
 * for High Priest's TectonicRidgeRenderer.
 *
 * The dashed survey line previews the scheduled sweep. The cut surface tracks
 * acknowledged leased columns. Restoration cues follow removed leases.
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
    private static final Map<UUID, PhaseSurface> SURFACES = new HashMap<>();
    private static final Map<UUID, List<Vec3>> REFERENCE_STRIPES = new HashMap<>();

    private record AppliedColumn(int x, int z, double height, int flags) {}
    private record FrontEdge(AppliedColumn column, int dx, int dz) {}
    private record ReturnedColumn(AppliedColumn column, long time) {}
    private record PhaseSurface(Map<Integer, AppliedColumn> columns, List<FrontEdge> front,
                                Map<Integer, ReturnedColumn> returned, long lastCut) {}

    public static void receive(Payloads.DomainState state) {
        var mc = Minecraft.getInstance();
        if (mc.level != seenLevel) {
            seenLevel = mc.level;
            ACTIVE.clear();
            SURFACES.clear();
            REFERENCE_STRIPES.clear();
            TectonicRidgeRenderer.evictStale(ACTIVE.values());
        }
        if (state.kind() == null || state.kind().isEmpty()) {
            ACTIVE.remove(state.id());
            SURFACES.remove(state.id());
            REFERENCE_STRIPES.remove(state.id());
            TectonicRidgeRenderer.evictStale(ACTIVE.values());
        } else {
            BioGrandMaterial.setGlowEnabled(state.glowEnabled());
            var old = ACTIVE.get(state.id());
            if (mc.level != null && EncounterDomainManager.KIND_OTHINUS.equals(state.kind())
                    && (old == null || old.terrainRevision() != state.terrainRevision())) {
                var surface = SURFACES.get(state.id());
                long now = mc.level.getGameTime();
                if (old == null && now - state.started() < EncounterDomainManager.OTHINUS_WINDUP) {
                    REFERENCE_STRIPES.put(state.id(), captureReferenceStripes(mc.level, state));
                }
                SURFACES.put(state.id(), updateSurface(state, surface, now));
            }
            if (mc.level != null && EncounterDomainManager.KIND_PRIEST.equals(state.kind())
                    && (old == null || old.terrainRevision() != state.terrainRevision())) {
                TectonicRidgeRenderer.receiveGrowth(old, state, mc.level.getGameTime());
            }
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
            SURFACES.clear();
            REFERENCE_STRIPES.clear();
            TectonicRidgeRenderer.evictStale(ACTIVE.values());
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
            var terrain = SURFACES.get(d.id());

            if (!d.restoring()) {
                if (terrain != null && !terrain.front().isEmpty()
                        && (d.waveProgress() < 1f || now - terrain.lastCut() < 8)) {
                    renderAppliedFront(mc.level, solid, pose, d, terrain, camera);
                    drewSolidPhase = true;
                }
                if (age >= 44f && d.waveProgress() > 0f && terrain != null && !terrain.columns().isEmpty()) {
                    float skyIn = Math.min(Mth.clamp((age - 44f) / 30f, 0f, 1f), d.waveProgress() * 1.5f);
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
            var terrain = SURFACES.get(d.id());

            if (d.restoring()) {
                if (terrain != null && !terrain.returned().isEmpty()) {
                    renderReturnedColumns(mc.level, trans, pose, d, terrain, camera, now + (double) partial);
                    drewTransPhase = true;
                }
            } else {
                if (age < EncounterDomainManager.OTHINUS_WINDUP + 8f) {
                    float wT = Mth.clamp(age / (float) EncounterDomainManager.OTHINUS_WINDUP, 0f, 1f);
                    renderWindupCues(mc.level, trans, pose, d.origin(), origin, anchor, crosswalk, camera, fx, fz, rx, rz, wT);
                    drewTransPhase = true;
                }
                if (age >= EncounterDomainManager.OTHINUS_WINDUP - 6
                        && age < EncounterDomainManager.OTHINUS_WINDUP + EncounterDomainManager.OTHINUS_SWEEP_TICKS
                        && d.waveProgress() < 1f) {
                    renderPreview(mc.level, trans, pose, d, terrain, camera, age, glow);
                    drewTransPhase = true;
                }
                if (terrain != null && !terrain.columns().isEmpty()) {
                    renderRouteAccents(mc.level, trans, pose, d, terrain, camera, glow);
                    renderRewriteFold(mc.level, buffers, trans, pose, d, terrain, camera, now + (double) partial);
                    renderReferenceStripes(trans, pose, d, terrain, camera, age);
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
            BioCosmicShaders.endCosmicBatches(buffers);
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

    private static final int[][] EDGES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private static int columnKey(int x, int z) {
        return ((x + 128) << 8) | (z + 128);
    }

    private static PhaseSurface updateSurface(Payloads.DomainState d, PhaseSurface previous, long now) {
        Map<Integer, AppliedColumn> cells = new LinkedHashMap<>();
        Map<Integer, ReturnedColumn> returned = new LinkedHashMap<>();
        for (int packed : d.columnCells()) {
            int x = Payloads.DomainState.cellDx(packed);
            int z = Payloads.DomainState.cellDz(packed);
            int flags = Payloads.DomainState.cellFlags(packed);
            double height = Payloads.DomainState.cellHalfSteps(packed) * .5;
            if ((flags & EncounterDomainManager.CELL_FLAG_APERTURE) != 0) height = 0;
            cells.put(columnKey(x, z), new AppliedColumn(x, z, height, flags));
        }
        if (d.restoring() && previous != null) {
            previous.returned().forEach((key, value) -> {
                if (now - value.time() < 18) returned.put(key, value);
            });
            previous.columns().forEach((key, value) -> {
                if (!cells.containsKey(key)) returned.put(key, new ReturnedColumn(value, now));
            });
        }

        double nx = .88 * d.dirX() - .48 * d.dirZ();
        double nz = .88 * d.dirZ() + .48 * d.dirX();
        Map<Integer, Double> leading = new HashMap<>();
        for (var cell : cells.values()) {
            int lane = sweepLane(cell, nx, nz);
            leading.merge(lane, cell.x() * nx + cell.z() * nz, Math::max);
        }
        var front = new ArrayList<FrontEdge>();
        for (var cell : cells.values()) {
            double depth = cell.x() * nx + cell.z() * nz;
            if (depth + .9 < leading.get(sweepLane(cell, nx, nz))) continue;
            for (var edge : EDGES) {
                if (edge[0] * nx + edge[1] * nz > .12
                        && !cells.containsKey(columnKey(cell.x() + edge[0], cell.z() + edge[1]))) {
                    front.add(new FrontEdge(cell, edge[0], edge[1]));
                }
            }
        }
        long lastCut = previous == null ? Long.MIN_VALUE / 2
                : cells.equals(previous.columns()) ? previous.lastCut() : now;
        return new PhaseSurface(cells, front, returned, lastCut);
    }

    private static int sweepLane(AppliedColumn cell, double nx, double nz) {
        return (int) Math.floor((-cell.x() * nz + cell.z() * nx) / 1.45);
    }

    private static void renderAppliedFront(ClientLevel level, VertexConsumer solid, PoseStack.Pose pose,
                                           Payloads.DomainState d, PhaseSurface surface, Vec3 camera) {
        for (var edge : surface.front()) {
            var cell = edge.column();
            BlockPos pos = d.origin().offset(cell.x(), 0, cell.z());
            if (!level.hasChunkAt(pos)) continue;
            double dx = edge.dx(), dz = edge.dz();
            double x = pos.getX() + .5 + dx * .49 - camera.x;
            double z = pos.getZ() + .5 + dz * .49 - camera.z;
            double y = d.origin().getY() + cell.height() + .045 - camera.y;
            int bevel = d.glowEnabled() ? 0xFFE6BD7C : 0xFF778FA0;
            TectonicRidgeRenderer.quad(solid, pose,
                    x - dz * .5, y, z + dx * .5,
                    x + dz * .5, y, z - dx * .5,
                    x + dz * .5 - dx * .14, y, z - dx * .5 - dz * .14,
                    x - dz * .5 - dx * .14, y, z + dx * .5 - dz * .14, bevel);
            TectonicRidgeRenderer.quad(solid, pose,
                    x - dz * .5, y - .16, z + dx * .5,
                    x + dz * .5, y - .16, z - dx * .5,
                    x + dz * .5, y, z - dx * .5,
                    x - dz * .5, y, z + dx * .5, 0xFF272138);
        }
    }

    private static void renderRewriteFold(ClientLevel level, MultiBufferSource buffers, VertexConsumer ink, PoseStack.Pose pose,
                                          Payloads.DomainState state, PhaseSurface terrain, Vec3 camera, double now) {
        double idle = now - terrain.lastCut();
        if (idle > 14 || terrain.front().isEmpty()) return;
        float strength = (float) Mth.clamp(1 - idle / 14, 0, 1);
        int shardIndex = 0;
        for (var edge : terrain.front()) {
            var cell = edge.column();
            BlockPos pos = state.origin().offset(cell.x(), 0, cell.z());
            if (!level.hasChunkAt(pos) || !level.hasChunkAt(pos.offset(edge.dx(), 0, edge.dz()))) continue;
            Vec3 across = new Vec3(-edge.dz(), 0, edge.dx());
            Vec3 normal = new Vec3(edge.dx(), 0, edge.dz());
            Vec3 seam = Vec3.atBottomCenterOf(pos).add(normal.scale(.49)).subtract(camera);
            if (seam.lengthSqr() > 58 * 58) continue;
            double newY = cell.height() + .10;
            double oldY = sampleSurfaceTopY(level, pos.offset(edge.dx(), 0, edge.dz())) - pos.getY() + .08;
            double oldWall = (cell.flags() >>> 3) & 31;
            double height = Mth.clamp(Math.max(Math.abs(oldY - newY) * .58, oldWall * .18) + .55, .58, 2.10);
            double tilt = .11 * Math.sin(now * .37 + cell.x() * .64 + cell.z() * .83);
            Vec3 lower = seam.add(0, newY, 0);
            Vec3 shoulder = seam.add(0, newY + height * .62, 0).add(normal.scale(.33 + tilt));
            Vec3 lip = seam.add(0, Mth.clamp(oldY, newY - .28, newY + .58) + height, 0)
                    .add(normal.scale(.67 + tilt));
            float fade = strength * BioGrandMaterial.nearCameraFade(shoulder);
            int newShade = BioGrandMaterial.argb(0xd49761, fade * .59f, lower);
            int split = BioGrandMaterial.argb(0x39324e, fade * .52f, shoulder);
            int oldShade = BioGrandMaterial.argb(0x9dd9ea, fade * .44f, lip);
            Vec3 spread = across.scale(.42);
            GrandMeshKit.quadGrad(ink, pose, lower.subtract(spread), lower.add(spread),
                    shoulder.add(spread.scale(.96)), shoulder.subtract(spread.scale(.96)), newShade, split);
            GrandMeshKit.quadGrad(ink, pose, shoulder.subtract(spread.scale(.96)), shoulder.add(spread.scale(.96)),
                    lip.add(spread.scale(.89)), lip.subtract(spread.scale(.89)), split, oldShade);
            Vec3 trace = across.scale(.37);
            GrandMeshKit.quadGrad(ink, pose, lip.subtract(trace), lip.add(trace),
                    lip.add(trace).add(normal.scale(.10)), lip.subtract(trace).add(normal.scale(.10)),
                    oldShade, BioGrandMaterial.argb(0x8495cd, 0f, lip));

            // V6: True screen-space spatial tear refraction ribbon + peeling crystal shards along rewritten frontier
            if (PresentationConfig.quality() != PresentationConfig.Quality.LOW) {
                Vec3 tearTop = lip.add(0, 0.85, 0);
                BioCosmicShaders.quadRefraction(buffers, pose,
                        lower.subtract(spread), lower.add(spread),
                        tearTop.add(spread), tearTop.subtract(spread),
                        0f, 0f, 1f, 1f, 0x999ae8, fade * 0.72f);
                if ((shardIndex++ & 1) == 0) {
                    float frame = (float) ((now * 0.08 + shardIndex * 0.17) % 1.0);
                    BioFlipbookParticles.billboard(buffers, pose,
                            shoulder.add(0, 0.35 + frame * 0.6, 0), camera,
                            0.55 + 0.25 * frame, (float) (shardIndex * 0.7 + now * 0.06),
                            BioFlipbookParticles.Atlas.CRYSTAL_SHATTER, frame,
                            0xdad5ff, fade * 0.78f, true);
                }
            }
        }
    }

    private static List<Vec3> captureReferenceStripes(ClientLevel level, Payloads.DomainState state) {
        var stripes = new ArrayList<Vec3>();
        for (int x = -6; x <= 6; x++) {
            for (int z = -6; z <= 6; z++) {
                BlockPos column = state.crosswalk().offset(x, 0, z);
                if (!level.hasChunkAt(column)) continue;
                for (int y = 0; y >= -2; y--) {
                    BlockPos pos = column.above(y);
                    BlockState block = level.getBlockState(pos);
                    if (block.isAir()) continue;
                    if (block.is(Blocks.WHITE_CONCRETE) || block.is(Blocks.QUARTZ_BLOCK)
                            || block.is(Blocks.SMOOTH_QUARTZ) || block.is(Blocks.CALCITE)) {
                        stripes.add(Vec3.atBottomCenterOf(pos).add(0, 1.055, 0));
                    }
                    break;
                }
            }
        }
        return stripes;
    }

    private static void renderReferenceStripes(VertexConsumer ink, PoseStack.Pose pose, Payloads.DomainState state,
                                               PhaseSurface terrain, Vec3 camera, float age) {
        List<Vec3> stripes = REFERENCE_STRIPES.get(state.id());
        if (stripes == null || state.waveProgress() <= .12f) return;
        int weight = (int) (135 * Mth.clamp((age - 29) / 18f, 0f, 1f));
        int unchanged = weight << 24 | 0x8dcbd1;
        int displaced = (weight / 2) << 24 | 0x699ea7;
        for (Vec3 world : stripes) {
            int x = (int) Math.floor(world.x) - state.origin().getX();
            int z = (int) Math.floor(world.z) - state.origin().getZ();
            var applied = terrain.columns().get(columnKey(x, z));
            if (applied != null && applied.height() >= .45) continue;
            Vec3 local = world.subtract(camera);
            ribbon(ink, pose, local.x, local.y, local.z, state.dirZ(), -state.dirX(),
                    .42, .045, applied == null ? unchanged : displaced);
        }
    }

    private static void renderPreview(ClientLevel level, VertexConsumer trans, PoseStack.Pose pose,
                                      Payloads.DomainState d, PhaseSurface surface, Vec3 camera,
                                      float age, boolean glow) {
        double nx = .88 * d.dirX() - .48 * d.dirZ();
        double nz = .88 * d.dirZ() + .48 * d.dirX();
        double distance = EncounterDomainManager.othinusPreviewDistance(d.radius(), age + 8f);
        int color = glow ? 0xB1A0DFFD : 0x826990AF;
        for (int i = -d.radius(); i <= d.radius(); i++) {
            double tangent = i * 1.3;
            if (distance * distance + tangent * tangent > d.radius() * d.radius()) continue;
            double x = d.origin().getX() + .5 + nx * distance - nz * tangent;
            double z = d.origin().getZ() + .5 + nz * distance + nx * tangent;
            BlockPos pos = BlockPos.containing(x, d.origin().getY(), z);
            if (!level.hasChunkAt(pos)
                    || surface != null && surface.columns().containsKey(columnKey(pos.getX() - d.origin().getX(), pos.getZ() - d.origin().getZ()))) {
                continue;
            }
            double y = sampleSurfaceTopY(level, pos) + .04;
            ribbon(trans, pose, x - camera.x, y - camera.y, z - camera.z, -nz, nx, .29, .045, color);
        }
    }

    private static void renderRouteAccents(ClientLevel level, VertexConsumer trans, PoseStack.Pose pose,
                                           Payloads.DomainState d, PhaseSurface surface, Vec3 camera, boolean glow) {
        for (var cell : surface.columns().values()) {
            if ((cell.flags() & (EncounterDomainManager.CELL_FLAG_APERTURE | EncounterDomainManager.CELL_FLAG_CROSSWALK)) == 0) continue;
            BlockPos pos = d.origin().offset(cell.x(), (int) Math.floor(cell.height()), cell.z());
            if (camera.distanceToSqr(Vec3.atCenterOf(pos)) > 46.0 * 46.0 || !level.hasChunkAt(pos)) continue;
            double x = pos.getX() + .5 - camera.x;
            double z = pos.getZ() + .5 - camera.z;
            double y = d.origin().getY() + cell.height() + .045 - camera.y;
            if ((cell.flags() & EncounterDomainManager.CELL_FLAG_CROSSWALK) != 0) {
                ribbon(trans, pose, x, y, z, d.dirZ(), -d.dirX(), .38, .031, glow ? 0x8BF4BB75 : 0x687F9CAC);
            }
            if ((cell.flags() & EncounterDomainManager.CELL_FLAG_APERTURE) == 0
                    || solidAt(level, pos) || solidAt(level, pos.above())) continue;
            for (var edge : EDGES) {
                int dx = edge[0], dz = edge[1];
                if (Math.abs(dx * d.dirX() + dz * d.dirZ()) > .76) continue;
                if (!solidAt(level, pos.offset(dx, 1, dz))) continue;
                double edgeX = x + dx * .48;
                double edgeZ = z + dz * .48;
                double height = 1;
                while (height < 5 && solidAt(level, pos.offset(dx, (int) height + 1, dz))) height++;
                double edgeTop = y + height + .5;
                int accent = glow ? 0xB4FFCB8D : 0x937E9BAF;
                TectonicRidgeRenderer.quad(trans, pose,
                        edgeX - dz * .05, y, edgeZ + dx * .05, edgeX + dz * .05, y, edgeZ - dx * .05,
                        edgeX + dz * .05, edgeTop, edgeZ - dx * .05, edgeX - dz * .05, edgeTop, edgeZ + dx * .05, accent);
            }
        }
    }

    private static boolean solidAt(ClientLevel level, BlockPos pos) {
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static void ribbon(VertexConsumer v, PoseStack.Pose pose, double x, double y, double z,
                               double tx, double tz, double length, double width, int color) {
        TectonicRidgeRenderer.quad(v, pose,
                x - tx * length - tz * width, y, z - tz * length + tx * width,
                x + tx * length - tz * width, y, z + tz * length + tx * width,
                x + tx * length + tz * width, y, z + tz * length - tx * width,
                x - tx * length + tz * width, y, z - tz * length - tx * width, color);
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

    private static void renderReturnedColumns(ClientLevel level, VertexConsumer trans, PoseStack.Pose pose,
                                              Payloads.DomainState d, PhaseSurface surface, Vec3 camera, double now) {
        for (var returned : surface.returned().values()) {
            double t = (now - returned.time()) / 18.0;
            if (t < 0 || t >= 1) continue;
            var cell = returned.column();
            BlockPos pos = d.origin().offset(cell.x(), 0, cell.z());
            if (!level.hasChunkAt(pos)) continue;
            double y = sampleSurfaceTopY(level, pos) + .055 - camera.y;
            double x = pos.getX() + .5 - camera.x;
            double z = pos.getZ() + .5 - camera.z;
            int alpha = (int) ((1.0 - t) * 150.0);
            int color = (alpha << 24) | (d.glowEnabled() ? 0xF1D8AF : 0x8FA6AA);
            ribbon(trans, pose, x, y, z, d.dirX(), d.dirZ(), .42 * (1.0 - t * .6), .055, color);
        }
    }

    private EncounterPhaseRenderer() {}
}
