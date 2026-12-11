package cn.academy.biohum.client;

import cn.academy.biohum.EncounterDomainManager;
import cn.academy.biohum.Payloads;
import cn.academy.biohum.PresentationConfig;
import cn.academy.biohum.TectonicRidgeField;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterRenderBuffersEvent;

/**
 * Server-column-driven procedural geological strata & foothill renderer for High Priest's tectonic ridge.
 *
 * Key guarantees:
 * 1. Renders procedural strata, bevels, and basal toes EXCLUSIVELY on columns uplifted by the server
 *    (`columnCells` with `halfSteps >= 1`). Un-uplifted road/crosswalk columns emit ZERO triangles,
 *    completely eliminating any flat gray rectangular shell.
 * 2. Every uplifted column's top cap satisfies `meshY >= voxelTopY + 0.03` across its entire 1x1 footprint,
 *    and height drops bevel outward across neighbor steps/toes—making voxel corner poke-through impossible
 *    while preserving walkable dip-slope stairs/slabs, twin peaks, saddle, spurs, and tapered ends.
 * 3. Caches compiled vertex arrays per `(domainId, terrainRevision, quality)` so terrain meshes are only
 *    rebuilt when server terrain state actually changes.
 * 4. In `LOW` quality mode, skips the outer procedural rock skin so real stratified blocks/slabs show cleanly.
 */
public final class TectonicRidgeRenderer {
    static final RenderType SOLID_ROCK = RenderType.create(
            "biohum_tectonic_rock",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.TRIANGLES,
            131072,
            false,
            false,
            RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(BioCosmicShaders::ridgeMaterial))
                    .setTransparencyState(RenderStateShard.NO_TRANSPARENCY)
                    .setDepthTestState(RenderStateShard.LEQUAL_DEPTH_TEST)
                    .setCullState(RenderStateShard.NO_CULL)
                    .setWriteMaskState(RenderStateShard.COLOR_DEPTH_WRITE)
                    .createCompositeState(false)
    );

    static final RenderType DUST_PLUME = RenderType.create(
            "biohum_tectonic_dust",
            DefaultVertexFormat.POSITION_COLOR,
            VertexFormat.Mode.TRIANGLES,
            16384,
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

    private static final double SUN_X = 0.52, SUN_Y = 0.76, SUN_Z = 0.39;
    private static final int GRID_OFFSET = 32;
    private static final int GRID_SIZE = 66;

    private static final class MeshBuilder {
        float[] xyz = new float[8192 * 3];
        int[] col = new int[8192];
        int count = 0;

        void ensure(int addVerts) {
            if (count + addVerts > col.length) {
                int next = Math.max(col.length * 2, count + addVerts + 1024);
                float[] nxyz = new float[next * 3];
                int[] ncol = new int[next];
                System.arraycopy(xyz, 0, nxyz, 0, count * 3);
                System.arraycopy(col, 0, ncol, 0, count);
                xyz = nxyz;
                col = ncol;
            }
        }

        void addTri(double x0, double y0, double z0, int c0,
                    double x1, double y1, double z1, int c1,
                    double x2, double y2, double z2, int c2) {
            ensure(3);
            int p = count * 3;
            xyz[p] = (float) x0; xyz[p + 1] = (float) y0; xyz[p + 2] = (float) z0; col[count] = c0;
            xyz[p + 3] = (float) x1; xyz[p + 4] = (float) y1; xyz[p + 5] = (float) z1; col[count + 1] = c1;
            xyz[p + 6] = (float) x2; xyz[p + 7] = (float) y2; xyz[p + 8] = (float) z2; col[count + 2] = c2;
            count += 3;
        }

        void addQuad(double x0, double y0, double z0, int c0,
                     double x1, double y1, double z1, int c1,
                     double x2, double y2, double z2, int c2,
                     double x3, double y3, double z3, int c3) {
            addTri(x0, y0, z0, c0, x1, y1, z1, c1, x2, y2, z2, c2);
            addTri(x0, y0, z0, c0, x2, y2, z2, c2, x3, y3, z3, c3);
        }

        void emit(VertexConsumer v, PoseStack.Pose pose, double offX, double offY, double offZ) {
            for (int i = 0, p = 0; i < count; i++, p += 3) {
                v.addVertex(pose, (float) (xyz[p] + offX), (float) (xyz[p + 1] + offY), (float) (xyz[p + 2] + offZ))
                        .setColor(col[i]);
            }
        }
    }

    private record CachedRidge(int revision, PresentationConfig.Quality quality, MeshBuilder mesh, int upliftedCount) {}
    private record ScarpRun(int outX, int outZ, int plane, int lowHalf, int highHalf) {}
    private record Growth(int cell, long start) {}

    private static final Map<UUID, CachedRidge> CACHE = new HashMap<>();
    private static final Map<UUID, Map<Integer, Growth>> GROWTH = new HashMap<>();

    public static void registerBuffers(RegisterRenderBuffersEvent event) {
        event.registerRenderBuffer(SOLID_ROCK);
        event.registerRenderBuffer(DUST_PLUME);
    }

    public static void evictStale(Collection<Payloads.DomainState> activeDomains) {
        if (CACHE.isEmpty() && GROWTH.isEmpty()) return;
        Set<UUID> keep = new HashSet<>();
        for (var d : activeDomains) {
            if (EncounterDomainManager.KIND_PRIEST.equals(d.kind())) keep.add(d.id());
        }
        CACHE.keySet().retainAll(keep);
        GROWTH.keySet().retainAll(keep);
    }

    static void receiveGrowth(Payloads.DomainState old, Payloads.DomainState current, long now) {
        if (current.restoring() || old == null || current.waveProgress() >= 1f
                && now - current.started() > EncounterDomainManager.PRIEST_GROWTH_TICKS + 12) return;
        Map<Integer, Growth> born = GROWTH.computeIfAbsent(current.id(), k -> new LinkedHashMap<>());
        born.values().removeIf(sample -> now - sample.start() >= 16);
        var previous = new HashSet<Integer>();
        for (int cell : old.columnCells()) previous.add(cell & 0xFFF);
        for (int cell : current.columnCells()) {
            int column = cell & 0xFFF;
            if (!previous.contains(column) && Payloads.DomainState.cellHalfSteps(cell) > 0) {
                born.put(column, new Growth(cell, now));
            }
        }
    }

    public static void renderOpaque(Collection<Payloads.DomainState> domains, PoseStack stack, Vec3 camera, float partial) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        evictStale(domains);
        var quality = PresentationConfig.quality();
        var buffers = mc.renderBuffers().bufferSource();
        var pose = stack.last();
        boolean drewAny = false;

        for (var d : domains) {
            if (!EncounterDomainManager.KIND_PRIEST.equals(d.kind())) continue;
            int[] cells = d.columnCells();
            if (cells == null || cells.length == 0) continue;

            double ox = d.origin().getX(), oy = d.origin().getY(), oz = d.origin().getZ();
            if (camera.distanceToSqr(ox + 0.5, oy, oz + 0.5) > 120.0 * 120.0) continue;

            // LOW quality lets real stratified Minecraft blocks/slabs present the ridge directly
            if (quality == PresentationConfig.Quality.LOW) continue;

            CachedRidge cached = CACHE.get(d.id());
            if (cached == null || cached.revision != d.terrainRevision() || cached.quality != quality) {
                cached = buildUpliftedMesh(d, quality);
                CACHE.put(d.id(), cached);
            }
            if (cached.mesh.count == 0) continue;

            var rockBuf = buffers.getBuffer(SOLID_ROCK);
            double offX = ox - camera.x;
            double offY = oy - camera.y;
            double offZ = oz - camera.z;
            cached.mesh.emit(rockBuf, pose, offX, offY, offZ);

            drewAny = true;
        }
        if (drewAny) {
            BioCosmicShaders.prepareRidge(camera, pose);
            buffers.endBatch(SOLID_ROCK);
        }
    }

    public static void renderTranslucent(Collection<Payloads.DomainState> domains, PoseStack stack, Vec3 camera, float partial) {
        var mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var quality = PresentationConfig.quality();
        if (quality == PresentationConfig.Quality.LOW) return;

        long gameTime = mc.level.getGameTime();
        var buffers = mc.renderBuffers().bufferSource();
        var pose = stack.last();
        boolean drewAny = false;

        for (var d : domains) {
            if (!EncounterDomainManager.KIND_PRIEST.equals(d.kind())) continue;
            if (!d.glowEnabled() || d.restoring()) continue;
            Map<Integer, Growth> growth = GROWTH.get(d.id());
            if (growth == null || growth.isEmpty()) continue;

            double ox = d.origin().getX(), oy = d.origin().getY(), oz = d.origin().getZ();
            if (camera.distanceToSqr(ox + 0.5, oy, oz + 0.5) > 110.0 * 110.0) continue;

            var dustBuf = buffers.getBuffer(DUST_PLUME);
            renderUpliftedFaultDust(dustBuf, pose, growth.values(), ox - camera.x, oy - camera.y, oz - camera.z,
                    gameTime + (double) partial);
            // V6: Floating rock shards, tectonic dust mist & subtle fault-line glints along uplifted crest/growth cells
            int fxIdx = 0;
            double now = gameTime + (double) partial;
            for (var g : growth.values()) {
                if ((fxIdx++ & 3) != 0) continue;
                double age = now - g.start();
                if (age < 0 || age > 42.0) continue;
                float u = (float) Mth.clamp(age / 42.0, 0.0, 1.0);
                double gx = ox + Payloads.DomainState.cellDx(g.cell()) + 0.5 - camera.x;
                double gy = oy + Payloads.DomainState.cellHalfSteps(g.cell()) * 0.5 + 0.45 - camera.y;
                double gz = oz + Payloads.DomainState.cellDz(g.cell()) + 0.5 - camera.z;
                Vec3 at = new Vec3(gx, gy + u * 1.4, gz);
                BioFlipbookParticles.billboard(buffers, pose, at, camera, 1.2 + u * 0.9, u * 1.6f,
                        BioFlipbookParticles.Atlas.MIST_SPLASH, u, 0xc2a882, (1f - u) * 0.58f, false);
                if ((fxIdx & 7) == 1) {
                    BioFlipbookParticles.billboard(buffers, pose, at.add(0, 0.55 + u * 1.2, 0), camera,
                            0.72, (float) (fxIdx + now * 0.05), BioFlipbookParticles.Atlas.CRYSTAL_SHATTER, u,
                            0xa68963, (1f - u) * 0.72f, false);
                    BioFlipbookParticles.billboard(buffers, pose, at.add(0, 0.35, 0), camera,
                            0.55, (float) (now * 0.08), BioFlipbookParticles.Atlas.STARDUST_GLOW, u,
                            0xffe094, (1f - u) * 0.62f, true);
                }
            }
            drewAny = true;
        }
        if (drewAny) {
            buffers.endBatch(DUST_PLUME);
            BioCosmicShaders.endCosmicBatches(buffers);
        }
    }

    /** Backwards-compatible convenience entry point if invoked standalone. */
    public static void renderAll(Collection<Payloads.DomainState> domains, PoseStack stack, Vec3 camera, float partial) {
        renderOpaque(domains, stack, camera, partial);
        renderTranslucent(domains, stack, camera, partial);
    }

    /**
     * Builds the cached geological strata mesh strictly over `d.columnCells()` where `halfSteps >= 1`.
     * Package-private helper exposed for deterministic headless geometry verification.
     */
    static CachedRidge buildUpliftedMesh(Payloads.DomainState d, PresentationConfig.Quality quality) {
        MeshBuilder mb = new MeshBuilder();
        int[] cells = d.columnCells();
        if (cells == null || cells.length == 0) {
            return new CachedRidge(d.terrainRevision(), quality, mb, 0);
        }

        double[][] colTop = new double[GRID_SIZE][GRID_SIZE];
        int[][] colFlags = new int[GRID_SIZE][GRID_SIZE];
        boolean[][] active = new boolean[GRID_SIZE][GRID_SIZE];
        int upliftedCount = 0;

        for (int packed : cells) {
            int dx = Payloads.DomainState.cellDx(packed);
            int dz = Payloads.DomainState.cellDz(packed);
            int hs = Payloads.DomainState.cellHalfSteps(packed);
            int fl = Payloads.DomainState.cellFlags(packed);
            if (hs < 1) continue;
            int gx = dx + GRID_OFFSET;
            int gz = dz + GRID_OFFSET;
            if (gx < 1 || gx >= GRID_SIZE - 1 || gz < 1 || gz >= GRID_SIZE - 1) continue;
            colTop[gx][gz] = hs * 0.5;
            colFlags[gx][gz] = fl;
            active[gx][gz] = true;
            upliftedCount++;
        }

        if (upliftedCount == 0) {
            return new CachedRidge(d.terrainRevision(), quality, mb, 0);
        }

        var field = new TectonicRidgeField(d.origin().getX() + 0.5, d.origin().getY(), d.origin().getZ() + 0.5,
                d.dirX(), d.dirZ());
        int ox = d.origin().getX(), oy = d.origin().getY(), oz = d.origin().getZ();
        boolean highDetail = (quality == PresentationConfig.Quality.SHOWCASE);
        Map<ScarpRun, List<Integer>> cliffs = new LinkedHashMap<>();

        // Precompute continuous shared corner heights on gentle steps:
        // For every corner (vx, vz) of cell (gx, gz), if surrounding uplifted cells differ by <= 1.0m,
        // the caps share a narrow bevel while keeping
        // the visible surface close to the supporting voxel.
        for (int gx = 1; gx < GRID_SIZE - 1; gx++) {
            for (int gz = 1; gz < GRID_SIZE - 1; gz++) {
                if (!active[gx][gz]) continue;
                int dx = gx - GRID_OFFSET;
                int dz = gz - GRID_OFFSET;
                double h0 = colTop[gx][gz];
                boolean scarp = (colFlags[gx][gz] & EncounterDomainManager.CELL_FLAG_SCARP) != 0;

                double y00 = cornerCapHeight(colTop, active, gx, gz, -1, -1, ox + dx, oz + dz);
                double y10 = cornerCapHeight(colTop, active, gx, gz, +1, -1, ox + dx + 1, oz + dz);
                double y11 = cornerCapHeight(colTop, active, gx, gz, +1, +1, ox + dx + 1, oz + dz + 1);
                double y01 = cornerCapHeight(colTop, active, gx, gz, -1, +1, ox + dx, oz + dz + 1);

                double avgCorner = 0.25 * (y00 + y10 + y11 + y01);
                double microCrest = strataMicroRelief(ox + dx + 0.5, oz + dz + 0.5, h0);
                // Center apex strictly >= h0 + 0.035 so voxel interiors never poke through!
                double yCenter = Math.min(h0 + .19,
                        Math.max(h0 + .035, avgCorner + (scarp ? .02 : .01) + microCrest * .35));

                double x0 = dx, x1 = dx + 1.0, xm = dx + 0.5;
                double z0 = dz, z1 = dz + 1.0, zm = dz + 0.5;

                // Analytical cap normal from corner gradients for crisp directional rock shading
                Vec3 nCap = computeCapNormal(y00, y10, y11, y01, ox + xm, oz + zm, h0);
                int c00 = shadeWorldStrata(ox + x0, oy + y00, oz + z0, y00, nCap, scarp, field);
                int c10 = shadeWorldStrata(ox + x1, oy + y10, oz + z0, y10, nCap, scarp, field);
                int c11 = shadeWorldStrata(ox + x1, oy + y11, oz + z1, y11, nCap, scarp, field);
                int c01 = shadeWorldStrata(ox + x0, oy + y01, oz + z1, y01, nCap, scarp, field);
                int cMid = shadeWorldStrata(ox + xm, oy + yCenter, oz + zm, yCenter, nCap, scarp, field);

                // 4-triangle geological cap fan over this uplifted column
                mb.addTri(xm, yCenter, zm, cMid, x0, y00, z0, c00, x1, y10, z0, c10);
                mb.addTri(xm, yCenter, zm, cMid, x1, y10, z0, c10, x1, y11, z1, c11);
                mb.addTri(xm, yCenter, zm, cMid, x1, y11, z1, c11, x0, y01, z1, c01);
                mb.addTri(xm, yCenter, zm, cMid, x0, y01, z1, c01, x0, y00, z0, c00);

                // Dark folded tectonic crevice seam along active spine rupture
                if (highDetail && h0 >= 2.0 && scarp) {
                    int creviceCol = 0xFF1A191D;
                    mb.addQuad(
                            x0 + 0.12, y00 + 0.008, zm - 0.05, creviceCol,
                            x1 - 0.12, y10 + 0.008, zm - 0.03, creviceCol,
                            x1 - 0.12, y11 + 0.008, zm + 0.05, creviceCol,
                            x0 + 0.12, y01 + 0.008, zm + 0.03, creviceCol
                    );
                }

                // Stratified cliff scarps & tight basal foothill bevels on all 4 cardinal edges where height drops
                // -Z edge (neighbor gz - 1)
                emitEdgeScarpOrFoothill(mb, cliffs, ox, oy, oz, field,
                        x0, z0, y00, x1, z0, y10, 0.0, -1.0,
                        h0, active[gx][gz - 1] ? colTop[gx][gz - 1] : 0.0,
                        !active[gx][gz - 1], scarp, highDetail);
                // +Z edge (neighbor gz + 1)
                emitEdgeScarpOrFoothill(mb, cliffs, ox, oy, oz, field,
                        x1, z1, y11, x0, z1, y01, 0.0, +1.0,
                        h0, active[gx][gz + 1] ? colTop[gx][gz + 1] : 0.0,
                        !active[gx][gz + 1], scarp, highDetail);
                // -X edge (neighbor gx - 1)
                emitEdgeScarpOrFoothill(mb, cliffs, ox, oy, oz, field,
                        x0, z1, y01, x0, z0, y00, -1.0, 0.0,
                        h0, active[gx - 1][gz] ? colTop[gx - 1][gz] : 0.0,
                        !active[gx - 1][gz], scarp, highDetail);
                // +X edge (neighbor gx + 1)
                emitEdgeScarpOrFoothill(mb, cliffs, ox, oy, oz, field,
                        x1, z0, y10, x1, z1, y11, +1.0, 0.0,
                        h0, active[gx + 1][gz] ? colTop[gx + 1][gz] : 0.0,
                        !active[gx + 1][gz], scarp, highDetail);
            }
        }

        cliffs.forEach((face, segments) -> {
            segments.sort(Integer::compareTo);
            int start = segments.getFirst();
            int end = start + 1;
            for (int i = 1; i < segments.size(); i++) {
                int next = segments.get(i);
                if (next != end) {
                    emitContinuousCliff(mb, face, start, end, ox, oy, oz, field);
                    start = next;
                }
                end = next + 1;
            }
            emitContinuousCliff(mb, face, start, end, ox, oy, oz, field);
        });
        return new CachedRidge(d.terrainRevision(), quality, mb, upliftedCount);
    }

    /**
     * Computes poke-free corner cap height at a shared corner of cell (gx, gz):
     * - Strictly `>= colTop[gx][gz] + 0.032` so the voxel block of (gx, gz) can never poke through!
     * - Smoothly joins neighbor uplifted cells whose height is within +1.0m (forming continuous dip-slope ramps),
     *   while clamping steep jumps (> 1.0m) so fault scarps keep crisp sheared cliff steps.
     */
    private static double cornerCapHeight(double[][] colTop, boolean[][] active,
                                          int gx, int gz, int sx, int sz, double wx, double wz) {
        double self = colTop[gx][gz];
        double joinedMax = self;
        int[] nxs = {gx, gx + sx, gx, gx + sx};
        int[] nzs = {gz, gz, gz + sz, gz + sz};
        for (int k = 1; k < 4; k++) {
            int nx = nxs[k], nz = nzs[k];
            if (active[nx][nz]) {
                double nh = colTop[nx][nz];
                if (nh > joinedMax && nh - self <= 1.05) {
                    joinedMax = nh;
                }
            }
        }
        return self + .031 + Math.min(.24, (joinedMax - self) * .40) + .36 * strataMicroRelief(wx, wz, self);
    }

    private static double strataMicroRelief(double wx, double wz, double h) {
        double wave = 0.038 * Math.sin(wx * 0.83 + wz * 0.61) + 0.024 * Math.cos(wx * 1.71 - wz * 1.29);
        return Math.max(0.0, (0.042 + wave) * Math.min(1.0, h * 0.65));
    }

    private static Vec3 computeCapNormal(double y00, double y10, double y11, double y01,
                                         double wx, double wz, double h) {
        double dhdx = 0.5 * ((y10 - y00) + (y11 - y01));
        double dhdz = 0.5 * ((y01 - y00) + (y11 - y10));
        double fold = 0.16 * Math.sin(h * 4.2 + wx * 0.37 - wz * 0.29);
        Vec3 n = new Vec3(-dhdx + fold, 1.0, -dhdz - fold * 0.7);
        return n.normalize();
    }

    /**
     * Emits stratified rock side-scarps between differing uplifted columns and tight, natural jagged
     * basal edges along the uplifted columns.
     */
    private static void emitEdgeScarpOrFoothill(MeshBuilder mb, Map<ScarpRun, List<Integer>> cliffs,
                                                int ox, int oy, int oz, TectonicRidgeField field,
                                                double ax, double az, double ayTop,
                                                double bx, double bz, double byTop,
                                                double outX, double outZ,
                                                double selfVoxelTop, double neighborVoxelTop,
                                                boolean toGround, boolean faultScarp, boolean highDetail) {
        if (!toGround && selfVoxelTop <= neighborVoxelTop) return;
        // Merge coplanar cliff segments away from the walkable cap. Keeping the
        // exact height interval prevents cosmetic ramps across unsupported air.
        if (selfVoxelTop - neighborVoxelTop >= 1.5) {
            int plane = (int) (outX == 0 ? az : ax);
            int along = (int) (outX == 0 ? Math.min(ax, bx) : Math.min(az, bz));
            ScarpRun key = new ScarpRun((int) outX, (int) outZ, plane, (int) (neighborVoxelTop * 2),
                    (int) (selfVoxelTop * 2));
            cliffs.computeIfAbsent(key, ignored -> new ArrayList<>()).add(along);
            return;
        }
        double baseY = toGround ? .006 : neighborVoxelTop + .016;
        double maxTop = Math.max(ayTop, byTop);
        if (maxTop <= baseY + 0.025) return;

        // Keep the side just outside its own voxel. A visible overhang across a free street
        // cell would suggest support where the server has no collision.
        double toeA = .014 + .014 * (1 + Math.sin((ox + ax) * 2.13 + (oz + az) * 1.77));
        double toeB = .014 + .014 * (1 + Math.cos((ox + bx) * 1.91 - (oz + bz) * 2.31));

        int bands = Math.max(1, Math.min(highDetail ? 6 : 4, (int) Math.ceil((maxTop - baseY) / 0.85)));
        Vec3 faceNormal = new Vec3(outX * 0.88, 0.46, outZ * 0.88).normalize();
        boolean steepCliff = faultScarp || (selfVoxelTop - neighborVoxelTop) >= 1.5;

        for (int b = 0; b < bands; b++) {
            double t0 = (double) b / bands;
            double t1 = (double) (b + 1) / bands;

            // Slight sedimentary strata step-out bulge mid-cliff for realistic fractured bedding ledges
            double ledge0 = bands > 1 ? 0.035 * Math.sin(t0 * Math.PI * bands) : 0.0;
            double ledge1 = bands > 1 ? 0.035 * Math.sin(t1 * Math.PI * bands) : 0.0;
            double off0A = t0 * toeA + ledge0, off0B = t0 * toeB + ledge0;
            double off1A = t1 * toeA + ledge1, off1B = t1 * toeB + ledge1;

            double y0A = Mth.lerp(t0, ayTop, baseY);
            double y0B = Mth.lerp(t0, byTop, baseY);
            double y1A = Mth.lerp(t1, ayTop, baseY);
            double y1B = Mth.lerp(t1, byTop, baseY);

            double p0x = ax + outX * off0A, p0z = az + outZ * off0A;
            double p1x = bx + outX * off0B, p1z = bz + outZ * off0B;
            double p2x = bx + outX * off1B, p2z = bz + outZ * off1B;
            double p3x = ax + outX * off1A, p3z = az + outZ * off1A;

            int cTopA = shadeWorldStrata(ox + p0x, oy + y0A, oz + p0z, y0A, faceNormal, steepCliff, field);
            int cTopB = shadeWorldStrata(ox + p1x, oy + y0B, oz + p1z, y0B, faceNormal, steepCliff, field);
            int cBotB = shadeWorldStrata(ox + p2x, oy + y1B, oz + p2z, y1B, faceNormal, steepCliff, field);
            int cBotA = shadeWorldStrata(ox + p3x, oy + y1A, oz + p3z, y1A, faceNormal, steepCliff, field);

            mb.addQuad(
                    p0x, y0A, p0z, cTopA,
                    p1x, y0B, p1z, cTopB,
                    p2x, y1B, p2z, cBotB,
                    p3x, y1A, p3z, cBotA
            );
        }
    }

    private static void emitContinuousCliff(MeshBuilder mb, ScarpRun face, int start, int end,
                                            int ox, int oy, int oz, TectonicRidgeField field) {
        boolean acrossX = face.outZ() != 0;
        double bottom = face.lowHalf() * .5 + .008;
        double top = face.highHalf() * .5 + .044;
        double height = top - bottom;
        Vec3 normal = new Vec3(face.outX(), .20, face.outZ()).normalize();
        int panels = Math.max(1, (int) Math.ceil((end - start) / 1.35));
        int beds = Mth.clamp((int) Math.ceil(height / .57), 3, 12);
        for (int i = 0; i < panels; i++) {
            double a = Mth.lerp((double) i / panels, start, end);
            double b = Mth.lerp((double) (i + 1) / panels, start, end);
            for (int layer = 0; layer < beds; layer++) {
                Vec3 p = cliffPoint(face, acrossX, a, layer, beds, bottom, height);
                Vec3 q = cliffPoint(face, acrossX, b, layer, beds, bottom, height);
                Vec3 u = cliffPoint(face, acrossX, b, layer + 1, beds, bottom, height);
                Vec3 v = cliffPoint(face, acrossX, a, layer + 1, beds, bottom, height);
                Vec3 slope = q.subtract(p).cross(v.subtract(p)).normalize();
                if (slope.dot(normal) < 0) slope = slope.scale(-1);
                Vec3 lobe = normal.lerp(slope, .63).normalize();
                int c0 = shadeWorldStrata(ox + p.x, oy + p.y, oz + p.z, p.y, lobe, true, field);
                int c1 = shadeWorldStrata(ox + q.x, oy + q.y, oz + q.z, q.y, lobe, true, field);
                int c2 = shadeWorldStrata(ox + u.x, oy + u.y, oz + u.z, u.y, lobe, true, field);
                int c3 = shadeWorldStrata(ox + v.x, oy + v.y, oz + v.z, v.y, lobe, true, field);
                mb.addQuad(p.x, p.y, p.z, c0, q.x, q.y, q.z, c1, u.x, u.y, u.z, c2, v.x, v.y, v.z, c3);
            }
        }
    }

    private static Vec3 cliffPoint(ScarpRun face, boolean acrossX, double along, int layer, int beds,
                                    double bottom, double rise) {
        double t = (double) layer / beds;
        double envelope = Math.sin(t * Math.PI);
        double fold = Math.sin(along * 1.47 + face.plane() * .51) * Math.cos(layer * .92);
        double y = bottom + t * rise + envelope * (.14 * fold + .09 * Math.sin(along * 2.75 + layer));
        double bevel = .024 + envelope * (.062 + .045 * fold);
        double x = (acrossX ? along : face.plane()) + face.outX() * bevel;
        double z = (acrossX ? face.plane() : along) + face.outZ() * bevel;
        return new Vec3(x, y, z);
    }

    /**
     * World-space tilted sedimentary & metamorphic strata shading (100% non-emissive):
     * - Continuous tilted geological bedding bands across top caps, dip slopes, and sheared fault cliffs
     * - Dark basal contact AO & folded fault-crevice darkening so foothill grounding reads crisply
     */
    private static int shadeWorldStrata(double wx, double wy, double wz, double relHeight,
                                        Vec3 normal, boolean faultScarp, TectonicRidgeField field) {
        double localS = field.toLocalS(wx, wz);
        double localL = field.toLocalL(wx, wz);

        // World-anchored tilted strata coordinate so bedding bands slice continuously through 3D rock volume
        double strataCoord = relHeight * 1.65 + localS * 0.16 - localL * 0.22
                + 0.22 * Math.sin(localS * 0.48 + localL * 0.35);
        double bandWave = Math.sin(strataCoord * Math.PI);
        double fineGrain = Math.sin(strataCoord * 8.6 + Math.cos(wx * 0.9 - wz * 0.7));
        double foldDark = Math.max(0.0, Math.sin(localS * 1.35 - localL * 1.15) * Math.cos(relHeight * 2.4));

        float r, g, b;
        if (faultScarp) {
            // Slaty blue footwalls turn into a warm fractured bedding layer high up the same cliff.
            float weathering = (float) Mth.clamp((relHeight - 1.4) / 4.4, 0, 1);
            float band = (float) bandWave;
            r = .23f + .235f * weathering + .081f * band;
            g = .27f + .166f * weathering + .069f * band;
            b = .31f + .070f * weathering + .052f * band;
            if (bandWave > .74) {
                r += .096f;
                g += .059f;
                b += .024f;
            }
        } else if (relHeight < 1.35) {
            // Basal foothill talus / dark cobbled deepslate
            r = 0.33f; g = 0.33f; b = 0.35f;
        } else if (relHeight < 3.6) {
            // Lower-mid warm tuff / shale band
            r = 0.47f; g = 0.45f; b = 0.41f;
        } else if (relHeight < 5.8) {
            // Upper-mid compressed andesite
            r = 0.56f; g = 0.55f; b = 0.52f;
        } else {
            // Summit pale weathered stone crest
            r = 0.65f; g = 0.64f; b = 0.60f;
        }

        if (!faultScarp) {
            if (bandWave > 0.66) {
                r += 0.065f; g += 0.040f; b -= 0.015f;
            } else if (bandWave < -0.72) {
                r -= 0.055f; g -= 0.050f; b -= 0.040f; // dark sedimentary shale parting
            }
            float grain = (float) (fineGrain * 0.038);
            r += grain; g += grain; b += grain;
        }

        double ndotl = Mth.clamp(normal.x * SUN_X + normal.y * SUN_Y + normal.z * SUN_Z, 0.0, 1.0);
        double skyAmb = 0.30 + 0.24 * Mth.clamp(normal.y, 0.0, 1.0);
        // Strong basal foothill AO at ground contact (relHeight -> 0) so mountain roots anchor firmly into pavement
        double basalAo = Mth.clamp(0.58 + 0.42 * Math.min(1.0, relHeight / 1.85), 0.56, 1.0);
        double creaseAo = 1.0 - 0.18 * foldDark;
        double light = (skyAmb + 0.74 * ndotl) * basalAo * creaseAo;

        int ir = Mth.clamp((int) (r * light * 255.0), 18, 242);
        int ig = Mth.clamp((int) (g * light * 255.0), 18, 242);
        int ib = Mth.clamp((int) (b * light * 255.0), 20, 245);
        return (0xFF << 24) | (ir << 16) | (ig << 8) | ib;
    }

    private static void renderUpliftedFaultDust(VertexConsumer v, PoseStack.Pose pose, Collection<Growth> growth,
                                                double offX, double offY, double offZ, double now) {
        int skip = Math.max(1, growth.size() / 16);
        int index = 0;
        int emitted = 0;
        for (var sample : growth) {
            double age = (now - sample.start()) / 16.0;
            if (age <= 0 || age >= 1 || index++ % skip != 0) continue;
            int packed = sample.cell();
            double x = offX + Payloads.DomainState.cellDx(packed) + .5;
            double z = offZ + Payloads.DomainState.cellDz(packed) + .5;
            double floor = offY + Payloads.DomainState.cellHalfSteps(packed) * .5;
            double y = floor + .09 + age * .55;
            double r = .18 + age * .56;
            int alpha = (int) (Math.sin(age * Math.PI) * 95.0);
            int color = (alpha << 24) | 0xB4A58B;
            int upper = ((alpha / 4) << 24) | 0xB4A58B;
            tri(v, pose, x - r, y, z, color, x + r, y, z, color, x, y + r * .85, z, upper);
            tri(v, pose, x, y, z - r, color, x, y, z + r, color, x, y + r * .85, z, upper);
            if (++emitted >= 16) break;
        }
    }

    static void drawShadedBox(VertexConsumer v, PoseStack.Pose pose,
                              double cx, double cy, double cz,
                              double hx, double hy, double hz,
                              int topCol, int sideCol, int bottomCol) {
        double x0 = cx - hx, x1 = cx + hx;
        double y0 = cy - hy, y1 = cy + hy;
        double z0 = cz - hz, z1 = cz + hz;
        quad(v, pose, x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, topCol);
        quad(v, pose, x0, y0, z1, x1, y0, z1, x1, y0, z0, x0, y0, z0, bottomCol);
        quad(v, pose, x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, sideCol);
        quad(v, pose, x1, y0, z1, x0, y0, z1, x0, y1, z1, x1, y1, z1, sideCol);
        quad(v, pose, x0, y0, z1, x0, y0, z0, x0, y1, z0, x0, y1, z1, sideCol);
        quad(v, pose, x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, sideCol);
    }

    static void quad(VertexConsumer v, PoseStack.Pose pose,
                     double x0, double y0, double z0,
                     double x1, double y1, double z1,
                     double x2, double y2, double z2,
                     double x3, double y3, double z3, int color) {
        tri(v, pose, x0, y0, z0, color, x1, y1, z1, color, x2, y2, z2, color);
        tri(v, pose, x0, y0, z0, color, x2, y2, z2, color, x3, y3, z3, color);
    }

    static void tri(VertexConsumer v, PoseStack.Pose pose,
                    double x0, double y0, double z0, int c0,
                    double x1, double y1, double z1, int c1,
                    double x2, double y2, double z2, int c2) {
        v.addVertex(pose, (float) x0, (float) y0, (float) z0).setColor(c0);
        v.addVertex(pose, (float) x1, (float) y1, (float) z1).setColor(c1);
        v.addVertex(pose, (float) x2, (float) y2, (float) z2).setColor(c2);
    }

    private TectonicRidgeRenderer() {}
}
