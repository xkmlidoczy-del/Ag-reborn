package cn.academy.biohum;

import net.minecraft.util.Mth;

/**
 * Shared analytical heightfield for High Priest's tectonic mountain ridge.
 * Drives both server-authoritative collision/stratified blocks and client procedural triangle meshes
 * from the exact same continuous spline + fault-dislocation math.
 */
public final class TectonicRidgeField {
    public static final double LENGTH_MIN = -4.0;
    public static final double LENGTH_MAX = 18.0;
    public static final double HALF_SPAN_X = 16.0;
    public static final double MAX_HEIGHT = 9.0;

    public record Sample(
            double height,
            double nx, double ny, double nz,
            double slope,
            boolean faultScarp,
            boolean dipSlope,
            int strataBand,
            double fractureIntensity
    ) {
        public static final Sample EMPTY = new Sample(0, 0, 1, 0, 0, false, false, 0, 0);
    }

    public record DebrisSlab(
            double localX, double localY, double localZ,
            double sizeX, double sizeY, double sizeZ,
            float rotX, float rotY, float rotZ,
            double detachProgress
    ) {}

    private final double originX, originY, originZ;
    private final double dirX, dirZ;
    private final double rightX, rightZ;

    public TectonicRidgeField(double originX, double originY, double originZ, double dirX, double dirZ) {
        this.originX = originX;
        this.originY = originY;
        this.originZ = originZ;
        double len = Math.hypot(dirX, dirZ);
        if (len < 1e-5) {
            this.dirX = 1.0;
            this.dirZ = 0.0;
        } else {
            this.dirX = dirX / len;
            this.dirZ = dirZ / len;
        }
        this.rightX = -this.dirZ;
        this.rightZ = this.dirX;
    }

    public double originX() { return originX; }
    public double originY() { return originY; }
    public double originZ() { return originZ; }
    public double dirX() { return dirX; }
    public double dirZ() { return dirZ; }
    public double rightX() { return rightX; }
    public double rightZ() { return rightZ; }

    public double toLocalS(double worldX, double worldZ) {
        return (worldX - originX) * dirX + (worldZ - originZ) * dirZ;
    }

    public double toLocalL(double worldX, double worldZ) {
        return (worldX - originX) * rightX + (worldZ - originZ) * rightZ;
    }

    public double toWorldX(double s, double l) {
        return originX + dirX * s + rightX * l;
    }

    public double toWorldZ(double s, double l) {
        return originZ + dirZ * s + rightZ * l;
    }

    public double peakLocalS() { return 3.6; }

    public double peakLocalL() { return 2.05 * Math.sin(0.24 * 3.6) + 0.72 * Math.cos(0.11 * 3.6); }

    public double peakWorldX() { return toWorldX(peakLocalS(), peakLocalL()); }

    public double peakWorldZ() { return toWorldZ(peakLocalS(), peakLocalL()); }

    public double peakWorldTopY(double progress) {
        return originY + heightLocal(peakLocalS(), peakLocalL(), progress);
    }

    /**
     * Evaluates the continuous tectonic elevation at local (s, l) for growth progress in [0, 1].
     * Combines 1 main S-curved spine (2 peaks + 1 saddle, varying head/mid/tail widths & skews),
     * 2 branching side spurs at two bends, and an explicit thrust-fault dislocation plane.
     */
    public double heightLocal(double s, double l, double progress) {
        if (progress <= 0.001) return 0.0;
        if (s < LENGTH_MIN - 2.0 || s > LENGTH_MAX + 3.0 || Math.abs(l) > HALF_SPAN_X + 2.0) return 0.0;

        // Wavefront propagation from s = -3 toward s = +18 so rupture starts at base & sweeps forward
        double waveFront = Mth.lerp(Mth.clamp(progress * 1.45, 0.0, 1.0), -2.5, 22.0);
        double localGrowth = smoothstep(0.0, 5.5, waveFront - s) * smoothstep(0.0, 0.72, progress);
        if (localGrowth <= 0.001) return 0.0;

        // 1. Main Spine: S-curved centerline with varying head/mid/tail cross-sections
        double mainCenterL = 2.05 * Math.sin(0.24 * s) + 0.72 * Math.cos(0.11 * s);
        double dMain = l - mainCenterL;

        // Longitudinal envelope: smooth ramp-in at s=-3.5, taper-out at s=17.5
        double mainEnv = smoothstep(-3.8, -0.5, s) * (1.0 - smoothstep(14.8, 18.2, s));
        // Base half-width: head ~3.2 (6.4m), mid ~4.9 (9.8m), tail ~3.5 (7.0m)
        double mainHalfW = 3.1 + 1.85 * Math.exp(-Math.pow((s - 7.5) / 5.4, 2))
                + 0.45 * Math.sin(0.35 * s);
        // Skew direction reverses along length: head left (-0.42), mid right (+0.46), tail left (-0.34)
        double mainSkew = -0.42 * Math.exp(-Math.pow((s - 0.5) / 3.8, 2))
                + 0.46 * Math.exp(-Math.pow((s - 7.8) / 4.2, 2))
                - 0.34 * Math.exp(-Math.pow((s - 15.0) / 4.0, 2));

        // Dual peaks (Peak 1 ~7.9m at s=3.6, Peak 2 ~6.5m at s=13.8) separated by a distinct saddle (~3.2m at s=9.2)
        double peak1 = 7.9 * Math.exp(-Math.pow((s - 3.6) / 3.45, 2));
        double peak2 = 6.5 * Math.exp(-Math.pow((s - 13.8) / 3.15, 2));
        double saddleBase = 3.05 * Math.exp(-Math.pow((s - 8.9) / 4.6, 2));
        double mainPeakH = Math.max(Math.max(peak1, peak2), saddleBase) * mainEnv;

        double hMain = asymmetricProfile(dMain, mainHalfW, mainSkew) * mainPeakH;

        // Explicit thrust-fault dislocation pair along main spine (hanging wall vs footwall step)
        double faultLineL = mainCenterL - 0.14 * mainHalfW * Math.signum(mainSkew == 0 ? 1.0 : mainSkew);
        double dFault = (l - faultLineL) * (mainSkew >= 0 ? 1.0 : -1.0);
        double faultStep = 0.0;
        if (mainEnv > 0.05 && Math.abs(dMain) < mainHalfW * 0.88) {
            // Crisp stepped hanging-wall lift (+1.25m) over footwall
            double stepFactor = smoothstep(-0.35, 0.25, dFault) - 0.35 * smoothstep(0.25, 2.2, dFault);
            faultStep = 1.25 * stepFactor * mainEnv * smoothstep(0.20, 0.65, progress);
        }
        hMain = Math.max(0.0, hMain + faultStep);

        // The first spur sweeps across the road at nearly a right angle; the
        // second projects backward from the opposite peak. The unequal taper
        // leaves a saddle and keeps the front, walkable apron clear.
        double hSpurA = spur(s, l, 5.0, .34, .94, 13.4, 5.8, .72);
        double hSpurB = spur(s, l, 13.7, -.30, -.954, 11.6, 4.5, -.62);

        // Smooth-max union so branching ridges interlock with realistic geological crease valleys
        double combined = smoothMax(hMain, smoothMax(hSpurA, hSpurB, 0.65), 0.75);
        // Two wide walkable front slope ramps approaching Peak 1 so melee players can charge the summit
        double peakL = peakLocalL();
        double rampProgress = smoothstep(-3.6, 3.6, s);
        double rampHeight = (peak1 * 0.90) * rampProgress;
        double frontEnv = smoothstep(-4.2, -3.2, s) * (1.0 - smoothstep(3.2, 5.2, s));
        double leftSlope = frontEnv * Math.exp(-Math.pow((l - (peakL - 3.6)) / 2.25, 2)) * rampHeight;
        double rightSlope = frontEnv * Math.exp(-Math.pow((l - (peakL + 3.6)) / 2.25, 2)) * rampHeight;
        combined = smoothMax(combined, Math.max(leftSlope, rightSlope), 0.85);
        if (combined <= 0.05) return 0.0;

        // Deterministic rock strata terracing & ridge micro-relief (breaks any smooth-blob look)
        double strataWave = 0.28 * Math.sin(s * 0.78 + l * 0.42) + 0.16 * Math.cos(s * 1.65 - l * 1.15);
        double terrace = combined + strataWave * smoothstep(0.6, 2.5, combined);
        // Subtle stepped sedimentary ledges every ~1.7 blocks of elevation
        double ledge = Math.sin(terrace * 3.65) * 0.14 * smoothstep(1.2, 3.0, terrace);
        double finalH = Math.max(0.0, (terrace + ledge) * localGrowth);

        // Basal compression heave during early phase (0.0..0.25)
        if (progress < 0.25 && combined > 0.3) {
            double baseCrack = smoothstep(0.0, 0.25, progress) * 0.65 * Math.min(1.0, combined / 3.0);
            finalH = Math.max(finalH, baseCrack);
        }
        return Math.min(MAX_HEIGHT, finalH);
    }

    private static double spur(double s, double l, double branchAt, double alongS, double alongL,
                               double length, double height, double skew) {
        double ds = s - branchAt;
        double dl = l - (2.05 * Math.sin(.24 * branchAt) + .72 * Math.cos(.11 * branchAt));
        double along = ds * alongS + dl * alongL;
        if (along <= -1.2 || along >= length) return 0.0;
        double u = Math.max(0, along / length);
        double across = -ds * alongL + dl * alongS - Math.sin(u * Math.PI) * 1.15;
        double envelope = smoothstep(-1.2, 1.3, along) * (1.0 - smoothstep(.68, 1.0, u));
        double profile = .30 + .70 * Math.exp(-Math.pow((u - .37) / .31, 2.0));
        return asymmetricProfile(across, Mth.lerp(u, 3.65, 1.8), skew) * height * envelope * profile;
    }

    /**
     * Asymmetric geological cross-section:
     * - Gentle dip slope / anticline on the positive-skew side (walkable ramp up to summit)
     * - Steep sheared scarp cliff on the opposite side
     */
    private static double asymmetricProfile(double d, double halfWidth, double skew) {
        double dipScale = halfWidth * (1.0 + Math.abs(skew) * 0.48);
        double scarpScale = halfWidth * (1.0 - Math.abs(skew) * 0.42);
        boolean onDipSide = (skew >= 0) ? (d >= 0) : (d <= 0);
        double u = Math.abs(d) / Math.max(0.5, onDipSide ? dipScale : scarpScale);
        if (u >= 1.0) return 0.0;
        if (onDipSide) {
            // Smooth convex anticline / dip slope with gentle foot apron
            double c = 1.0 - u;
            return c * c * (1.35 - 0.35 * c) * 0.96 + 0.04 * (1.0 - u);
        } else {
            // Steep fault scarp cliff: holds elevation near crest, then drops sharply
            double steep = 1.0 - Math.pow(u, 2.65);
            return Math.max(0.0, steep);
        }
    }

    public Sample sampleLocal(double s, double l, double progress) {
        double h = heightLocal(s, l, progress);
        if (h <= 0.02) return Sample.EMPTY;

        double eps = 0.28;
        double hsP = heightLocal(s + eps, l, progress);
        double hsM = heightLocal(s - eps, l, progress);
        double hlP = heightLocal(s, l + eps, progress);
        double hlM = heightLocal(s, l - eps, progress);

        double dhds = (hsP - hsM) / (2.0 * eps);
        double dhdl = (hlP - hlM) / (2.0 * eps);
        double slope = Math.hypot(dhds, dhdl);

        // Analytical surface normal in local frame, then rotated to world frame
        double lnx = -dhds;
        double lny = 1.0;
        double lnz = -dhdl;

        // Procedural thin rock strata & fissure normal perturbation
        double bedding = Math.sin(h * 5.2 + s * 0.45 - l * 0.32);
        double fissure = Math.sin(s * 2.4 + l * 1.9) * Math.cos(h * 3.1);
        lnx += 0.14 * bedding + 0.09 * fissure;
        lnz += 0.12 * Math.cos(h * 4.8 - s * 0.35) - 0.08 * fissure;

        double invLen = 1.0 / Math.sqrt(lnx * lnx + lny * lny + lnz * lnz);
        lnx *= invLen;
        lny *= invLen;
        lnz *= invLen;

        // Rotate local (s, y, l) normal into world (x, y, z)
        double wx = dirX * lnx + rightX * lnz;
        double wy = lny;
        double wz = dirZ * lnx + rightZ * lnz;

        boolean faultScarp = slope > 1.18;
        boolean dipSlope = slope > 0.12 && slope <= 0.88;
        double fracture = Mth.clamp((slope - 0.75) * 0.85 + Math.abs(fissure) * 0.35, 0.0, 1.0);

        int band;
        if (faultScarp) band = 3; // dark sheared basalt/blackstone scarp
        else if (h < 1.6) band = 0; // basal deepslate / talus
        else if (h < 3.8) band = 1; // mid tuff / shale strata
        else if (h < 6.0) band = 2; // upper andesite / compressed rock
        else band = 4; // exposed crest stone

        return new Sample(h, wx, wy, wz, slope, faultScarp, dipSlope, band, fracture);
    }

    public Sample sampleWorld(double worldX, double worldZ, double progress) {
        return sampleLocal(toLocalS(worldX, worldZ), toLocalL(worldX, worldZ), progress);
    }

    public double heightWorld(double worldX, double worldZ, double progress) {
        return heightLocal(toLocalS(worldX, worldZ), toLocalL(worldX, worldZ), progress);
    }

    /**
     * Generates deterministic detached secondary rock slabs along the fault scarp foot
     * that only break loose after the main strata have lifted (progress > 0.58).
     */
    public DebrisSlab[] debrisSlabs(double progress) {
        if (progress < 0.58) return new DebrisSlab[0];
        DebrisSlab[] out = new DebrisSlab[14];
        for (int i = 0; i < out.length; i++) {
            double frac = (i + 0.5) / out.length;
            double s = Mth.lerp(frac, -1.0, 16.0);
            double mainL = 2.05 * Math.sin(0.24 * s) + 0.72 * Math.cos(0.11 * s);
            double side = (i % 2 == 0) ? -1.0 : 1.0;
            double detach = Mth.clamp((progress - (0.58 + (i % 4) * 0.06)) / 0.28, 0.0, 1.0);
            double slide = detach * detach;
            double l = mainL + side * (2.6 + (i % 3) * 0.9 + slide * 1.9);
            double baseH = heightLocal(s, mainL + side * 2.2, progress);
            double y = Math.max(0.25, baseH * (1.0 - 0.72 * slide));
            double sx = 0.55 + (i % 3) * 0.24;
            double sy = 0.32 + (i % 2) * 0.18;
            double sz = 0.48 + ((i + 1) % 3) * 0.22;
            out[i] = new DebrisSlab(
                    s, y, l, sx, sy, sz,
                    (float) (0.25 * side + slide * 0.9 * side),
                    (float) (i * 0.71),
                    (float) (0.18 * side + slide * 0.6),
                    detach
            );
        }
        return out;
    }

    private static double smoothstep(double edge0, double edge1, double x) {
        double t = Mth.clamp((x - edge0) / (edge1 - edge0), 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    private static double smoothMax(double a, double b, double k) {
        // Only join volumes actually present here. Two empty branches must leave the street flat.
        double overlap = Math.min(k, Math.min(a, b));
        if (overlap <= 0.0) return Math.max(a, b);
        double weight = Math.max(overlap - Math.abs(a - b), 0.0) / overlap;
        return Math.max(a, b) + weight * weight * overlap * 0.25;
    }
}
