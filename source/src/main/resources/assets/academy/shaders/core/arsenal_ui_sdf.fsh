#version 150

in vec2 vUv;
in vec4 vColor;

uniform vec4 ColorModulator;
uniform vec4 UiSize;   // x: widthPx, y: heightPx, z: mode, w: timeSec
uniform vec4 UiParams; // mode-dependent parameters
uniform vec4 UiAccent; // secondary/accent RGBA

out vec4 fragColor;

const float PI = 3.14159265;
const float TAU = 6.28318530;

float sdChamferSkewBox(vec2 p, vec2 halfSize, float chamfer, float skew) {
    // Skew X linearly with Y for Academy City parallelogram HUD aesthetic
    float sy = clamp(p.y / max(1.0, halfSize.y), -1.0, 1.0);
    vec2 q = vec2(p.x - sy * skew, p.y);
    vec2 d = abs(q) - halfSize;
    float boxD = length(max(d, 0.0)) + min(max(d.x, d.y), 0.0);
    if (chamfer <= 0.01) return boxD;
    // 45-degree corner chamfer plane
    float chD = (abs(q.x) + abs(q.y) - (halfSize.x + halfSize.y - chamfer)) * 0.70710678;
    return max(boxD, chD);
}

void main() {
    float w = max(1.0, UiSize.x);
    float h = max(1.0, UiSize.y);
    int mode = int(UiSize.z + 0.5);
    float t = UiSize.w;
    vec2 px = (vUv - 0.5) * vec2(w, h);
    float aa = max(0.75, fwidth(px.x) * 0.85);
    vec4 outCol = vec4(0.0);

    if (mode == 0) {
        // MODE 0: Holographic Polar Nano-Sonar Disc
        // UiParams.x = sweepAngleRad, UiParams.y = alertPulse(0..1), UiParams.z = fovHalfRad
        float R = min(w, h) * 0.5 - 1.5;
        float r = length(px);
        float discMask = 1.0 - smoothstep(R - aa, R + aa, r);
        if (discMask <= 0.001) discard;

        float nr = r / max(1.0, R);
        // Deep sapphire glass base with soft center-to-rim gradient
        vec3 baseRgb = mix(vColor.rgb * 0.75, vColor.rgb * 1.25, nr * nr);
        float alpha = vColor.a * mix(0.82, 0.94, nr);

        // Forward camera view cone (-Y is forward / UP on compass)
        float ang = (r > 1e-4) ? atan(px.y, px.x) : -PI * 0.5;
        float fwdDiff = abs(mod(ang + PI * 0.5 + PI, TAU) - PI);
        float fovHalf = max(0.35, UiParams.z);
        float coneMask = (1.0 - smoothstep(fovHalf - 0.04, fovHalf + 0.04, fwdDiff)) * smoothstep(0.06, 0.25, nr);
        baseRgb += UiAccent.rgb * (coneMask * 0.14);

        // Rotating sweep sector phosphor trail
        float sweepAng = UiParams.x;
        float trail = mod(sweepAng - ang + TAU, TAU);
        float sweepGlow = exp(-trail * 3.2) * step(trail, 1.35) * smoothstep(0.03, 0.16, nr);
        float leadLine = (1.0 - smoothstep(0.0, 0.045, trail)) * smoothstep(0.05, 0.15, nr);
        baseRgb += UiAccent.rgb * (sweepGlow * 0.42 + leadLine * 0.75);
        alpha = clamp(alpha + sweepGlow * 0.18, 0.0, 1.0);

        // Concentric SDF range rings (33%, 66%, 100%)
        float d1 = abs(r - R * 0.34);
        float d2 = abs(r - R * 0.67);
        float d3 = abs(r - (R - 0.8));
        float rings = (1.0 - smoothstep(0.35, 0.35 + aa, d1)) * 0.32
                    + (1.0 - smoothstep(0.35, 0.35 + aa, d2)) * 0.40
                    + (1.0 - smoothstep(0.65, 0.65 + aa, d3)) * 0.92;

        // Subtle cardinal crosshair lines
        float crossLine = (1.0 - smoothstep(0.25, 0.25 + aa, min(abs(px.x), abs(px.y)))) * 0.22 * step(nr, 0.94);

        // Outer 24-tick degree ring
        float tickWave = abs(sin(ang * 12.0));
        float tickMask = smoothstep(0.92, 0.98, tickWave) * smoothstep(R - 4.2, R - 2.4, r) * (1.0 - smoothstep(R - 1.2, R, r)) * 0.55;

        vec3 ringRgb = mix(UiAccent.rgb, vec3(1.0, 0.28, 0.38), UiParams.y * 0.65);
        baseRgb = mix(baseRgb, ringRgb, clamp(rings + crossLine + tickMask, 0.0, 1.0));
        alpha = clamp(max(alpha, (rings * 0.95 + tickMask * 0.7)), 0.0, 1.0);
        outCol = vec4(baseRgb, alpha * discMask);
    } else if (mode == 1) {
        // MODE 1: Anti-Aliased SDF Ring / Disc / Radial Progress Arc
        // UiParams: x = innerRadiusPx, y = outerRadiusPx, z = startAngRad, w = sweepAngRad
        float r = length(px);
        float rIn = UiParams.x;
        float rOut = UiParams.y;
        float outerMask = 1.0 - smoothstep(rOut - aa, rOut + aa, r);
        float innerMask = (rIn <= 0.01) ? 1.0 : smoothstep(rIn - aa, rIn + aa, r);
        float radialMask = outerMask * innerMask;
        if (radialMask <= 0.001) discard;

        float sweep = UiParams.w;
        float arcMask = 1.0;
        if (sweep < TAU - 0.005) {
            if (sweep <= 0.001) discard;
            float ang = (r > 1e-4) ? atan(px.y, px.x) : 0.0;
            float rel = mod(ang - UiParams.z + TAU * 2.0, TAU);
            float angAa = aa / max(2.0, r);
            arcMask = smoothstep(-angAa, angAa, rel) * (1.0 - smoothstep(sweep - angAa, sweep + angAa, rel));
        }
        float mask = radialMask * arcMask;
        if (mask <= 0.001) discard;

        // Subtle rim highlight using UiAccent
        float rimDist = abs(r - (rOut - 0.6));
        float rimT = (1.0 - smoothstep(0.4, 0.4 + aa, rimDist)) * UiAccent.a;
        vec3 rgb = mix(vColor.rgb, UiAccent.rgb, clamp(rimT, 0.0, 1.0));
        float a = mix(vColor.a, max(vColor.a, UiAccent.a), clamp(rimT, 0.0, 1.0));
        outCol = vec4(rgb, a * mask);
    } else if (mode == 2) {
        // MODE 2: Skewed / Chamfered Holographic Tactical Card or Progress Bar
        // UiParams: x = chamferPx, y = skewPx, z = borderPx, w = fillProgress (<0 for card, 0..1 for gauge)
        float skew = UiParams.y;
        vec2 halfSz = vec2(w * 0.5 - abs(skew) - 1.0, h * 0.5 - 1.0);
        float d = sdChamferSkewBox(px, halfSz, UiParams.x, skew);
        float shapeMask = 1.0 - smoothstep(-aa * 0.5, aa * 0.5, d);
        if (shapeMask <= 0.001) discard;

        float prog = UiParams.w;
        if (prog < -0.01) {
            // Glass panel with subtle scanline texture + crisp SDF border + glowing corner accent
            float scan = 0.96 + 0.04 * sin((px.y + px.x * 0.22) * 1.65);
            vec3 fillRgb = vColor.rgb * scan;
            float fillA = vColor.a;

            float bw = max(0.8, UiParams.z);
            float borderMask = 1.0 - smoothstep(bw - aa, bw + aa, abs(d + bw * 0.5));
            // Corner accent boost near top-left and bottom-right corners
            float cornerGlow = smoothstep(0.45, 0.98, abs(px.x) / max(1.0, halfSz.x))
                             * smoothstep(0.35, 0.98, abs(px.y) / max(1.0, halfSz.y));
            vec3 borderRgb = mix(UiAccent.rgb * 0.85, min(vec3(1.0), UiAccent.rgb * 1.35 + 0.18), cornerGlow);
            vec3 rgb = mix(fillRgb, borderRgb, borderMask);
            float a = mix(fillA, max(fillA, UiAccent.a), borderMask);
            outCol = vec4(rgb, a * shapeMask);
        } else {
            // Smooth skewed gauge fill (0..1) with segmented micro-ticks and bright plasma leading edge
            float sy = clamp(px.y / max(1.0, halfSz.y), -1.0, 1.0);
            float localU = ((px.x - sy * skew) + halfSz.x) / max(1.0, halfSz.x * 2.0);
            float fillMask = 1.0 - smoothstep(prog - 0.012, prog + 0.012, localU);
            // Track background + filled plasma bar
            vec3 trackRgb = vColor.rgb * 0.22;
            float trackA = vColor.a * 0.45;
            float segTick = smoothstep(0.84, 0.96, abs(sin(localU * PI * 12.0))) * 0.16;
            float edgeGlow = exp(-abs(localU - prog) * 38.0) * step(0.01, prog);
            vec3 barRgb = mix(vColor.rgb, UiAccent.rgb, clamp(localU * 0.75 + edgeGlow * 0.65, 0.0, 1.0));
            barRgb *= (1.0 - segTick);
            barRgb += vec3(0.35, 0.45, 0.5) * edgeGlow;

            vec3 rgb = mix(trackRgb, barRgb, fillMask);
            float a = mix(trackA, vColor.a, fillMask);
            float bw = max(0.75, UiParams.z);
            float borderMask = (bw > 0.05) ? (1.0 - smoothstep(bw - aa, bw + aa, abs(d + bw * 0.5))) : 0.0;
            rgb = mix(rgb, UiAccent.rgb, borderMask * 0.85);
            a = max(a, borderMask * UiAccent.a * 0.9);
            outCol = vec4(rgb, a * shapeMask);
        }
    } else if (mode == 3) {
        // MODE 3: 3D Specular Gacha Capsule Sphere
        float R = min(w, h) * 0.5 - 1.0;
        float r = length(px);
        float mask = 1.0 - smoothstep(R - aa, R + aa, r);
        if (mask <= 0.001) discard;

        vec2 sn = px / max(1.0, R);
        float nz = sqrt(max(0.0, 1.0 - dot(sn, sn)));
        vec3 N = normalize(vec3(sn.x, sn.y, nz));
        vec3 L = normalize(vec3(-0.48, -0.56, 0.68));
        vec3 V = vec3(0.0, 0.0, 1.0);
        vec3 H = normalize(L + V);

        // Tilted capsule equator seam
        float eq = sn.y + sn.x * 0.16;
        float seamMask = 1.0 - smoothstep(0.055, 0.105, abs(eq));
        float topMask = 1.0 - smoothstep(-0.02, 0.04, eq);
        vec3 albedo = mix(UiAccent.rgb, vColor.rgb, topMask);
        albedo = mix(albedo, vec3(0.14, 0.12, 0.20), seamMask);

        float diff = max(0.0, dot(N, L));
        float spec = pow(max(0.0, dot(N, H)), 36.0) * (1.0 - seamMask * 0.7);
        float fres = pow(1.0 - nz, 2.6);
        vec3 lit = albedo * (0.42 + 0.68 * diff) + vec3(1.0) * (spec * 0.82) + vColor.rgb * (fres * 0.35);
        outCol = vec4(lit, vColor.a * mask);
    } else if (mode == 4) {
        // MODE 4: 3D World-to-Screen Reticle Target Lock Brackets
        // UiParams: x = cornerLenPx, y = strokePx, z = pulse(0..1), w = windupAlert(0..1)
        vec2 halfSz = vec2(w * 0.5 - 2.0, h * 0.5 - 2.0);
        vec2 ap = abs(px);
        float stroke = max(1.0, UiParams.y);
        float cLen = max(4.0, UiParams.x);

        float inBox = (1.0 - smoothstep(halfSz.x + stroke * 0.5 - aa, halfSz.x + stroke * 0.5 + aa, ap.x))
                    * (1.0 - smoothstep(halfSz.y + stroke * 0.5 - aa, halfSz.y + stroke * 0.5 + aa, ap.y));
        float onEdgeX = 1.0 - smoothstep(stroke * 0.5 - aa, stroke * 0.5 + aa, abs(ap.x - halfSz.x));
        float onEdgeY = 1.0 - smoothstep(stroke * 0.5 - aa, stroke * 0.5 + aa, abs(ap.y - halfSz.y));
        float nearCornerX = smoothstep(halfSz.x - cLen - aa, halfSz.x - cLen + aa, ap.x);
        float nearCornerY = smoothstep(halfSz.y - cLen - aa, halfSz.y - cLen + aa, ap.y);

        float bracket = clamp((onEdgeX * nearCornerY + onEdgeY * nearCornerX) * inBox, 0.0, 1.0);

        // Optional inner diamond lock ring on high-threat / windup targets
        float diamondR = min(halfSz.x, halfSz.y) * (0.58 + 0.08 * UiParams.z);
        float diamondD = abs((ap.x + ap.y) - diamondR) * 0.7071;
        float diamond = (1.0 - smoothstep(0.75, 0.75 + aa, diamondD)) * (0.35 + 0.65 * UiParams.w);

        float alpha = clamp(bracket + diamond, 0.0, 1.0);
        if (alpha <= 0.001) discard;
        vec3 rgb = mix(vColor.rgb, UiAccent.rgb, diamond * 0.75);
        outCol = vec4(rgb, alpha * vColor.a);
    } else if (mode == 5) {
        // MODE 5: Gate of Babylon Imperial Golden Ripple Mandala
        float R = min(w, h) * 0.52;
        float r = length(px);
        float nr = r / max(1.0, R);
        float fade = 1.0 - smoothstep(0.35, 1.0, nr);
        if (fade <= 0.001) discard;

        float wave = 0.5 + 0.5 * sin(nr * 26.0 - t * 2.6);
        float rings = smoothstep(0.78, 0.98, wave) * 0.55;
        float ang = (r > 1e-4) ? atan(px.y, px.x) : 0.0;
        float rays = smoothstep(0.90, 0.995, abs(cos(ang * 4.0 + t * 0.25))) * 0.30;
        float inten = (rings + rays) * fade;
        outCol = vec4(mix(vColor.rgb, UiAccent.rgb, rings), inten * vColor.a);
    } else {
        // MODE 6: Smooth Anti-Aliased Energy Conduit / Constellation Beam
        // vUv.x = 0..1 along segment, vUv.y = 0..1 across width
        float cy = abs(vUv.y - 0.5) * 2.0; // 0 at center, 1 at outer halo edge
        float core = 1.0 - smoothstep(0.0, 0.42, cy);
        float halo = exp(-cy * cy * 3.8);
        // Animated traveling pulse when UiParams.x >= 0
        float pulse = 0.0;
        if (UiParams.x >= 0.0) {
            float dU = abs(vUv.x - UiParams.x);
            pulse = exp(-dU * dU * 90.0) * (1.0 - smoothstep(0.0, 0.85, cy));
        }
        vec3 rgb = mix(vColor.rgb, UiAccent.rgb, clamp(core * 0.65 + pulse, 0.0, 1.0));
        float a = clamp((halo * 0.55 + core * 0.55) * vColor.a + pulse * 0.85, 0.0, 1.0);
        if (a <= 0.002) discard;
        outCol = vec4(rgb, a);
    }

    fragColor = outCol * ColorModulator;
}
