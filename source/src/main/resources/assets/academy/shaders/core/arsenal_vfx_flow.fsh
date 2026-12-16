#version 150

uniform sampler2D Sampler0; // common_flow_map.png
uniform sampler2D Sampler1; // common_noise_tile.png
uniform vec4 ColorModulator;
uniform float GameTime;

in vec2 texCoord0;
in vec4 vertexColor;
in vec3 viewPos;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm(vec2 p) {
    float s = 0.0;
    float a = 0.52;
    mat2 rot = mat2(0.80, -0.60, 0.60, 0.80);
    for (int i = 0; i < 3; i++) {
        s += a * vnoise(p);
        p = rot * p * 2.07 + vec2(1.7, 9.2);
        a *= 0.5;
    }
    return s;
}

// Hexagonal grid distance (returns x = hex center dist, y = edge border dist)
vec2 hexGrid(vec2 p) {
    const vec2 s = vec2(1.0, 1.7320508);
    vec4 hC = floor(vec4(p, p - vec2(0.5, 1.0)) / s.xyxy) + 0.5;
    vec4 h = vec4(p - hC.xy * s, p - (hC.zw + 0.5) * s);
    vec2 g = dot(h.xy, h.xy) < dot(h.zw, h.zw) ? h.xy : h.zw;
    vec2 ab = abs(g);
    float hexDist = max(dot(ab, s * 0.5), ab.x);
    return vec2(hexDist, 0.5 - hexDist);
}

// Sharp flat-ended / mechanical block bar SDF (signed distance; < 0 is inside)
// Replaces thin round-cap neon lines with heavy industrial TV cut-in block strokes!
float boxBarDist(vec2 p, vec2 a, vec2 b, float th) {
    vec2 ba = b - a;
    float len = length(ba);
    vec2 dir = len > 1e-5 ? (ba / len) : vec2(1.0, 0.0);
    vec2 nrm = vec2(-dir.y, dir.x);
    vec2 rel = p - (a + b) * 0.5;
    vec2 q = abs(vec2(dot(rel, dir), dot(rel, nrm))) - vec2(len * 0.5 + th * 0.32, th);
    // 45-degree mechanical corner chamfer on every bar end
    float boxD = max(q.x, q.y);
    float cham = (q.x + q.y - th * 0.35) * 0.70710678;
    return max(boxD, cham);
}

// Chamfered heavy industrial rectangle SDF (< 0 inside)
float chamBoxDist(vec2 p, vec2 center, vec2 halfExt, float cut) {
    vec2 d = abs(p - center) - halfExt;
    float rectD = max(d.x, d.y);
    float chamD = (d.x + d.y + cut) * 0.70710678;
    return max(rectD, chamD);
}

// Evaluates full "RISING IMPACT >>" heavy industrial block typography signed distance (< 0 inside)
float risingImpactTextDist(vec2 p) {
    float th = 0.0235;
    float dy = 0.178;
    float dx = 0.066;
    float d = 10.0;

    // R (-0.86)
    float cx = -0.86;
    d = min(d, boxBarDist(p, vec2(cx - dx, -dy), vec2(cx - dx, dy), th));
    d = min(d, boxBarDist(p, vec2(cx - dx, dy - th * 0.4), vec2(cx + dx * 0.85, dy - th * 0.4), th));
    d = min(d, boxBarDist(p, vec2(cx + dx * 0.88, dy - th * 0.5), vec2(cx + dx * 0.88, 0.015), th));
    d = min(d, boxBarDist(p, vec2(cx - dx, 0.015), vec2(cx + dx * 0.85, 0.015), th));
    d = min(d, boxBarDist(p, vec2(cx - 0.005, 0.015), vec2(cx + dx * 0.95, -dy), th));

    // I (-0.685)
    cx = -0.685;
    d = min(d, boxBarDist(p, vec2(cx, -dy), vec2(cx, dy), th * 1.08));

    // S (-0.525)
    cx = -0.525;
    d = min(d, boxBarDist(p, vec2(cx - dx, dy - th * 0.4), vec2(cx + dx, dy - th * 0.4), th));
    d = min(d, boxBarDist(p, vec2(cx - dx, 0.0), vec2(cx - dx, dy), th));
    d = min(d, boxBarDist(p, vec2(cx - dx, 0.0), vec2(cx + dx, 0.0), th));
    d = min(d, boxBarDist(p, vec2(cx + dx, -dy), vec2(cx + dx, 0.0), th));
    d = min(d, boxBarDist(p, vec2(cx - dx, -dy + th * 0.4), vec2(cx + dx, -dy + th * 0.4), th));

    // I (-0.365)
    cx = -0.365;
    d = min(d, boxBarDist(p, vec2(cx, -dy), vec2(cx, dy), th * 1.08));

    // N (-0.20)
    cx = -0.20;
    d = min(d, boxBarDist(p, vec2(cx - dx, -dy), vec2(cx - dx, dy), th));
    d = min(d, boxBarDist(p, vec2(cx - dx * 0.85, dy - th * 0.3), vec2(cx + dx * 0.85, -dy + th * 0.3), th * 0.96));
    d = min(d, boxBarDist(p, vec2(cx + dx, -dy), vec2(cx + dx, dy), th));

    // G (0.00)
    cx = 0.00;
    d = min(d, boxBarDist(p, vec2(cx - dx, dy - th * 0.4), vec2(cx + dx, dy - th * 0.4), th));
    d = min(d, boxBarDist(p, vec2(cx - dx, -dy), vec2(cx - dx, dy), th));
    d = min(d, boxBarDist(p, vec2(cx - dx, -dy + th * 0.4), vec2(cx + dx, -dy + th * 0.4), th));
    d = min(d, boxBarDist(p, vec2(cx + dx, -dy), vec2(cx + dx, 0.01), th));
    d = min(d, boxBarDist(p, vec2(cx - 0.005, 0.01), vec2(cx + dx, 0.01), th));

    // I (0.24)
    cx = 0.24;
    d = min(d, boxBarDist(p, vec2(cx, -dy), vec2(cx, dy), th * 1.08));

    // M (0.435)
    cx = 0.435;
    float mdx = 0.082;
    d = min(d, boxBarDist(p, vec2(cx - mdx, -dy), vec2(cx - mdx, dy), th));
    d = min(d, boxBarDist(p, vec2(cx - mdx * 0.85, dy - th * 0.3), vec2(cx, -0.02), th * 0.92));
    d = min(d, boxBarDist(p, vec2(cx + mdx * 0.85, dy - th * 0.3), vec2(cx, -0.02), th * 0.92));
    d = min(d, boxBarDist(p, vec2(cx + mdx, -dy), vec2(cx + mdx, dy), th));

    // P (0.65)
    cx = 0.65;
    d = min(d, boxBarDist(p, vec2(cx - dx, -dy), vec2(cx - dx, dy), th));
    d = min(d, boxBarDist(p, vec2(cx - dx, dy - th * 0.4), vec2(cx + dx * 0.88, dy - th * 0.4), th));
    d = min(d, boxBarDist(p, vec2(cx + dx * 0.88, dy - th * 0.4), vec2(cx + dx * 0.88, 0.015), th));
    d = min(d, boxBarDist(p, vec2(cx - dx, 0.015), vec2(cx + dx * 0.88, 0.015), th));

    // A (0.845)
    cx = 0.845;
    d = min(d, boxBarDist(p, vec2(cx - dx * 1.02, -dy), vec2(cx - 0.008, dy), th));
    d = min(d, boxBarDist(p, vec2(cx + dx * 1.02, -dy), vec2(cx + 0.008, dy), th));
    d = min(d, boxBarDist(p, vec2(cx - dx * 0.62, -0.035), vec2(cx + dx * 0.62, -0.035), th * 0.92));

    // C (1.04)
    cx = 1.04;
    d = min(d, boxBarDist(p, vec2(cx - dx, dy - th * 0.4), vec2(cx + dx, dy - th * 0.4), th));
    d = min(d, boxBarDist(p, vec2(cx - dx, -dy), vec2(cx - dx, dy), th));
    d = min(d, boxBarDist(p, vec2(cx - dx, -dy + th * 0.4), vec2(cx + dx, -dy + th * 0.4), th));

    // T (1.23)
    cx = 1.23;
    d = min(d, boxBarDist(p, vec2(cx - dx * 1.08, dy - th * 0.4), vec2(cx + dx * 1.08, dy - th * 0.4), th));
    d = min(d, boxBarDist(p, vec2(cx, -dy), vec2(cx, dy), th * 1.05));

    return d;
}

// Evaluates bold mechanical "01" emblem digits signed distance (< 0 inside)
float zeroOneBadgeDigitsDist(vec2 p) {
    float th = 0.026;
    float d = 10.0;
    // "0" (-1.455)
    float ox = -1.455;
    float dx = 0.064;
    float dy = 0.145;
    d = min(d, boxBarDist(p, vec2(ox - dx, -dy), vec2(ox - dx, dy), th));
    d = min(d, boxBarDist(p, vec2(ox + dx, -dy), vec2(ox + dx, dy), th));
    d = min(d, boxBarDist(p, vec2(ox - dx, dy), vec2(ox + dx, dy), th));
    d = min(d, boxBarDist(p, vec2(ox - dx, -dy), vec2(ox + dx, -dy), th));
    d = min(d, boxBarDist(p, vec2(ox - dx * 0.72, -dy * 0.68), vec2(ox + dx * 0.72, dy * 0.68), th * 0.62));
    // "1" (-1.28)
    d = min(d, boxBarDist(p, vec2(-1.275, -dy - 0.005), vec2(-1.275, dy + 0.005), th * 1.12));
    d = min(d, boxBarDist(p, vec2(-1.335, dy - 0.055), vec2(-1.275, dy + 0.005), th * 0.95));
    return d;
}

void main() {
    float t = GameTime * 1200.0;
    float mode = floor(texCoord0.y + 0.0005);
    float u = texCoord0.x;
    float v = clamp((texCoord0.y - mode) / 0.96, 0.0, 1.0);

    // View-space surface normal & 3D Fresnel facing factor
    vec3 dx = dFdx(viewPos);
    vec3 dy = dFdy(viewPos);
    vec3 rawN = cross(dx, dy);
    float nLen2 = dot(rawN, rawN);
    vec3 n = nLen2 > 1e-12 ? rawN * inversesqrt(nLen2) : vec3(0.0, 0.0, 1.0);
    float vLen2 = dot(viewPos, viewPos);
    vec3 eye = vLen2 > 1e-12 ? -viewPos * inversesqrt(vLen2) : vec3(0.0, 0.0, 1.0);
    float ndv = clamp(abs(dot(n, eye)), 0.0, 1.0);

    vec3 baseCol = vertexColor.rgb;
    vec3 hotWhite = vec3(0.975, 1.00, 0.945);
    vec3 outRgb = baseCol;
    float outA = 0.0;

    if (mode < 0.5) {
        // MODE 0: 16-Sided Cylindrical Volumetric Flow Beam (Fresnel-feathered, helical filaments, blackbody core)
        vec2 flowSample = texture(Sampler0, vec2(fract(u * 0.35 - t * 0.85), fract(v + t * 0.12))).rg * 2.0 - 1.0;
        float nTile = texture(Sampler1, vec2(fract(u * 0.55 - t * 1.35), fract(v * 2.0 - t * 0.22))).r;
        float turb = fbm(vec2(u * 4.5 - t * 5.2, v * 9.0 + flowSample.x * 1.4));
        float helix1 = pow(0.5 + 0.5 * sin(v * 18.8495 + u * 8.5 - t * 14.0 + turb * 2.4), 3.5);
        float helix2 = pow(0.5 + 0.5 * sin(v * 31.4159 - u * 11.0 - t * 19.0 + nTile * 2.2), 5.0);
        float centerFade = pow(ndv, 1.28);
        float endFade = smoothstep(0.0, 0.055, u) * (1.0 - smoothstep(0.91, 1.0, u));
        float coreHeat = clamp(pow(ndv, 2.8) * (0.62 + 0.38 * turb) + helix1 * 0.35, 0.0, 1.0);
        outRgb = mix(baseCol * (0.78 + 0.45 * turb), hotWhite, coreHeat * 0.82) + baseCol * helix2 * 0.42;
        outA = vertexColor.a * centerFade * endFade * clamp(0.46 + 0.42 * turb + 0.36 * helix1 + 0.24 * helix2, 0.0, 1.0);
    } else if (mode < 1.5) {
        // MODE 1: Curved 3D Variable-Width Sword Slash Ribbon (incandescent cutting edge + FBM noise-dissolve wake)
        float n1 = texture(Sampler1, vec2(fract(u * 1.6 - t * 0.9), fract(v * 1.4 + t * 0.2))).r;
        float streak = fbm(vec2(u * 10.0 - t * 7.5, v * 5.5));
        float arcEnv = sin(clamp(u, 0.0, 1.0) * 3.14159265);
        float bladeEdge = smoothstep(0.62, 0.93, v) * (1.0 - smoothstep(0.95, 1.0, v));
        float bodyMask = smoothstep(0.06, 0.52, v) * (1.0 - smoothstep(0.95, 1.0, v));
        float dissolveThresh = (1.0 - u) * 0.58 + (1.0 - v) * 0.44;
        float noiseField = 0.55 * streak + 0.45 * n1;
        float alive = smoothstep(dissolveThresh - 0.08, dissolveThresh + 0.14, noiseField + bladeEdge * 0.48);
        float sparkFringe = (1.0 - smoothstep(dissolveThresh, dissolveThresh + 0.11, noiseField)) * step(dissolveThresh - 0.06, noiseField);
        float speedLines = pow(0.5 + 0.5 * sin(v * 42.0 + streak * 4.0 - u * 9.0), 4.0);
        float heat = clamp(bladeEdge * 0.92 + speedLines * 0.28 + sparkFringe * 0.55, 0.0, 1.0);
        outRgb = mix(baseCol * (0.82 + 0.36 * streak), hotWhite, heat * 0.86);
        outA = vertexColor.a * pow(max(0.0, arcEnv), 0.55) * clamp(bodyMask * alive * (0.68 + 0.38 * speedLines) + bladeEdge * 0.95, 0.0, 1.0);
    } else if (mode < 2.5) {
        // MODE 2: Supersonic Noise-Dissolving Shockwave & Shear Cone (ragged Mach wavefront, turbulent wake)
        float n1 = texture(Sampler1, vec2(fract(u * 3.0 + t * 0.18), fract(v * 1.8 - t * 1.1))).r;
        float turb = fbm(vec2(u * 18.0, v * 6.0 - t * 4.5));
        float teeth = 0.06 * sin(u * 6.2831853 * 12.0 + t * 4.0) + 0.04 * cos(u * 6.2831853 * 21.0 - t * 6.0);
        float wavePos = 0.78 + teeth;
        float shockFront = exp(-pow((v - wavePos) / 0.11, 2.0));
        float wake = smoothstep(0.08, wavePos, v) * step(v, wavePos + 0.12) * smoothstep(0.28, 0.76, 0.55 * turb + 0.45 * n1);
        float outerCut = 1.0 - smoothstep(wavePos + 0.05, 0.99, v);
        float heat = clamp(shockFront * 0.85 + wake * 0.25, 0.0, 1.0);
        outRgb = mix(baseCol, hotWhite, heat * 0.78);
        outA = vertexColor.a * outerCut * clamp(shockFront * 0.95 + wake * 0.65, 0.0, 1.0);
    } else if (mode < 3.5) {
        // MODE 3: Analytic Anti-Aliased Sacred Astral / Chronometer / Uruk Astrolabe Array
        vec2 p = vec2(u, v) * 2.0 - 1.0;
        float r = length(p);
        if (r > 1.0) discard;
        float ang = atan(p.y, p.x);
        float fw = max(0.006, fwidth(r) * 1.35);

        float outerRing = 1.0 - smoothstep(0.0, fw * 1.5, abs(r - 0.91));
        float midRing   = 1.0 - smoothstep(0.0, fw * 1.4, abs(r - 0.72));
        float innerRing = 1.0 - smoothstep(0.0, fw * 1.3, abs(r - 0.42));

        float tick60 = smoothstep(0.84, 0.98, cos(ang * 60.0)) * step(0.83, r) * step(r, 0.91);
        float tick12 = smoothstep(0.92, 0.995, cos(ang * 12.0)) * step(0.73, r) * step(r, 0.91);

        float starA = 1.0 - smoothstep(0.0, fw * 1.8, abs(r - (0.56 + 0.15 * cos(ang * 6.0 + t * 0.8))));
        float starB = 1.0 - smoothstep(0.0, fw * 1.8, abs(r - (0.56 + 0.15 * cos(ang * 6.0 - t * 0.8 + 0.5236))));
        float runeNoise = step(0.42, vnoise(vec2(ang * 9.549 + t * 0.6, r * 22.0)));
        float runeBand = step(0.75, r) * step(r, 0.87) * runeNoise * 0.55;

        float swirl = fbm(vec2(r * 5.0 - t * 0.9, ang * 1.91 + r * 3.5));
        float coreGlow = exp(-r * r * 7.5) * (0.45 + 0.55 * swirl);

        float lineMask = clamp(outerRing + midRing + innerRing + tick60 * 0.6 + tick12 * 0.95 + (starA + starB) * 0.78 + runeBand, 0.0, 1.0);
        outRgb = mix(baseCol * (0.85 + 0.35 * swirl), hotWhite, clamp(lineMask * 0.68 + coreGlow * 0.45, 0.0, 1.0));
        outA = vertexColor.a * (1.0 - smoothstep(0.93, 1.0, r)) * clamp(lineMask * 0.94 + coreGlow * 0.62, 0.0, 1.0);
    } else if (mode < 4.5) {
        // MODE 4: Voronoi / Hexagonal Forcefield Dome (Fresnel glancing rim + pulsing hex seams + clear interior)
        vec2 hx = hexGrid(vec2(u * 14.0, v * 7.0));
        float seam = 1.0 - smoothstep(0.0, 0.055, hx.y);
        float fresnel = pow(1.0 - ndv, 2.15);
        float scanWave = exp(-pow(fract(v - t * 0.55) - 0.5, 2.0) / 0.018);
        float shimmer = fbm(vec2(u * 8.0 + t * 0.4, v * 8.0 - t * 0.7));
        float energy = clamp(fresnel * 0.82 + seam * (0.22 + 0.55 * fresnel + 0.45 * scanWave) + scanWave * 0.24 * shimmer, 0.0, 1.0);
        outRgb = mix(baseCol, hotWhite, clamp(seam * scanWave * 0.75 + fresnel * 0.38, 0.0, 1.0));
        outA = vertexColor.a * clamp(0.05 + energy * 0.88, 0.0, 1.0);
    } else if (mode < 5.5) {
        // MODE 5: Kamen Rider Zero-One Satellite Zea Matrix & RISING IMPACT Tokusatsu Cyber-Crest
        vec2 p = vec2(u, v) * 2.0 - 1.0;
        float r = length(p);
        if (r > 1.0) discard;
        float ang = atan(p.y, p.x);
        vec2 hx = hexGrid(p * 7.5);
        float hexLine = 1.0 - smoothstep(0.0, 0.058, hx.y);
        float hexPulse = step(0.45, hash21(floor(p * 5.0) + floor(t * 4.0)));

        float diagSlash = exp(-pow((p.y - p.x * 0.68) / 0.072, 2.0)) * step(abs(p.x), 0.90);
        float subSlash  = exp(-pow((p.y - p.x * 0.68 + 0.24) / 0.035, 2.0)) * step(abs(p.x), 0.74) * 0.75;
        float vCrestL = exp(-pow((p.y - (-p.x * 1.38 + 0.06)) / 0.052, 2.0)) * step(-0.56, p.x) * step(p.x, -0.02) * step(0.04, p.y);
        float vCrestR = exp(-pow((p.y - ( p.x * 1.38 + 0.06)) / 0.052, 2.0)) * step( 0.02, p.x) * step(p.x,  0.56) * step(0.04, p.y);
        float eyeL = 1.0 - smoothstep(0.04, 0.155, length((p - vec2(-0.22, -0.06)) * vec2(1.0, 1.55)));
        float eyeR = 1.0 - smoothstep(0.04, 0.155, length((p - vec2( 0.22, -0.06)) * vec2(1.0, 1.55)));
        float outerTechRing = (1.0 - smoothstep(0.0, 0.028, abs(r - 0.90)))
                            + (1.0 - smoothstep(0.0, 0.022, abs(r - 0.76))) * step(0.0, sin(ang * 8.0 + t * 5.0))
                            + smoothstep(0.88, 0.99, cos(ang * 24.0)) * step(0.80, r) * step(r, 0.89) * 0.65;

        vec3 lime = vec3(0.847, 1.000, 0.094);
        vec3 crimson = vec3(1.000, 0.094, 0.235);
        vec3 emeraldCyan = vec3(0.086, 0.878, 0.722);
        vec3 darkPlate = vec3(0.035, 0.065, 0.085);

        float crestMask = clamp(diagSlash + subSlash + vCrestL + vCrestR + outerTechRing, 0.0, 1.0);
        float eyes = clamp(eyeL + eyeR, 0.0, 1.0);
        float emblemBack = (1.0 - smoothstep(0.46, 0.74, r)) * 0.30;
        float hexGlow = hexLine * (0.34 + 0.48 * hexPulse) * (1.0 - smoothstep(0.74, 0.92, r));

        outRgb = darkPlate;
        outRgb = mix(outRgb, mix(lime, emeraldCyan, 0.36), clamp(hexGlow * 1.25, 0.0, 1.0));
        outRgb = mix(outRgb, mix(baseCol, hotWhite, 0.52), crestMask);
        outRgb = mix(outRgb, mix(crimson, hotWhite, 0.28), eyes);
        outA = vertexColor.a * (1.0 - smoothstep(0.92, 1.0, r)) * clamp(emblemBack + hexGlow * 0.78 + crestMask * 0.96 + eyes * 0.98, 0.0, 1.0);
    } else if (mode < 6.5) {
        // MODE 6: Canon Reiwa Zero-One TV Heavy Industrial Black-and-Lime Chamfered Slash Cut-In ("01 // RISING IMPACT")
        vec2 q = vec2((u * 2.0 - 1.0) * 1.78, (v * 2.0 - 1.0) * 0.52);
        // Mechanical 13-deg italic shear
        vec2 qs = vec2(q.x - q.y * 0.23, q.y);

        // Chamfered outer dark carbon-steel plate
        float plateDist = chamBoxDist(qs, vec2(0.0, 0.0), vec2(1.68, 0.455), 0.14);
        float plateMask = 1.0 - smoothstep(-0.006, 0.012, plateDist);
        if (plateMask < 0.005) discard;
        float outerRim = (1.0 - smoothstep(0.0, 0.016, abs(plateDist + 0.014)));

        // Top & bottom counter-scrolling 45-deg industrial black/lime hazard caution rails
        float railBand = smoothstep(0.300, 0.312, abs(q.y)) * (1.0 - smoothstep(0.422, 0.436, abs(q.y)))
                       * (1.0 - smoothstep(1.58, 1.64, abs(qs.x)));
        float stripeWave = sin((q.x * 16.5 + q.y * 16.5 - sign(q.y) * t * 3.8) * 3.14159265);
        float hazardLime = railBand * smoothstep(-0.06, 0.06, stripeWave);
        float dividerRule = (1.0 - smoothstep(0.003, 0.011, abs(abs(q.y) - 0.278)))
                          * (1.0 - smoothstep(1.58, 1.64, abs(qs.x)));

        // Subtle Zea honeycomb dark carbon weave + fine horizontal industrial scanlines
        vec2 hx = hexGrid(q * 12.0);
        float hexBg = (1.0 - smoothstep(0.0, 0.048, hx.y)) * 0.16;
        float scanLine = 0.90 + 0.10 * sin(q.y * 210.0 - t * 6.0);

        // 1. Left High-Contrast Inverted "[01]" Cyber-Lime Chamfered Emblem Plate!
        float badgePlateD = chamBoxDist(qs, vec2(-1.39, 0.0), vec2(0.225, 0.225), 0.065);
        float badgePlate = 1.0 - smoothstep(-0.005, 0.009, badgePlateD);
        float badgeDigitsD = zeroOneBadgeDigitsDist(qs);
        float badgeDigits = 1.0 - smoothstep(-0.005, 0.008, badgeDigitsD);
        float badgeCornerTick = (1.0 - smoothstep(-0.004, 0.008, chamBoxDist(qs, vec2(-1.205, 0.185), vec2(0.028, 0.028), 0.01)));

        // 2. Dual Angled Heavy Industrial Slash Bars "//" (-1.09 & -1.00)
        float slash1D = boxBarDist(qs, vec2(-1.115, -0.215), vec2(-1.055, 0.215), 0.020);
        float slash2D = boxBarDist(qs, vec2(-1.030, -0.215), vec2(-0.970, 0.215), 0.020);
        float slash1 = 1.0 - smoothstep(-0.005, 0.008, slash1D);
        float slash2 = 1.0 - smoothstep(-0.005, 0.008, slash2D);

        // 3. Ultra-Bold Chamfered Block Typography: "RISING IMPACT" + Dual Offset Drop-Shadow + Right Chevrons ">>"
        float aa = 0.0085;
        float txtD = risingImpactTextDist(qs);
        float txtShadowD = risingImpactTextDist(qs - vec2(0.024, -0.026));
        float txtRimMask = (1.0 - smoothstep(0.0, 0.015, abs(txtD - 0.009)));
        float txtFill = 1.0 - smoothstep(-aa * 0.5, aa, txtD);
        float txtShadow = (1.0 - smoothstep(-aa * 0.5, aa * 1.2, txtShadowD)) * (1.0 - txtFill);

        // Right Double Speed-Chevrons ">>" (1.40 .. 1.60)
        float chev1D = min(boxBarDist(qs, vec2(1.38, 0.145), vec2(1.48, 0.0), 0.022),
                           boxBarDist(qs, vec2(1.38, -0.145), vec2(1.48, 0.0), 0.022));
        float chev2D = min(boxBarDist(qs, vec2(1.49, 0.145), vec2(1.59, 0.0), 0.022),
                           boxBarDist(qs, vec2(1.49, -0.145), vec2(1.59, 0.0), 0.022));
        float chev1 = 1.0 - smoothstep(-0.005, 0.008, chev1D);
        float chev2 = 1.0 - smoothstep(-0.005, 0.008, chev2D);

        vec3 matteBlack = vec3(0.024, 0.030, 0.038);
        vec3 cyberLime = vec3(0.847, 1.000, 0.094);
        vec3 crimson = vec3(1.000, 0.094, 0.235);
        vec3 emeraldCyan = vec3(0.086, 0.878, 0.722);

        // Diagonal white-hot Tokusatsu flash wipe sweeping across the heavy block typography
        float sweepPos = -1.85 + fract(t * 0.72) * 3.70;
        float diagSweep = exp(-pow(((qs.x + qs.y * 0.45) - sweepPos) / 0.24, 2.0));
        float topGrad = clamp(0.5 + qs.y * 2.4, 0.0, 1.0);
        vec3 mainGlyphCol = mix(cyberLime * scanLine, hotWhite, clamp(0.18 + 0.28 * topGrad + 0.74 * diagSweep, 0.0, 1.0));

        outRgb = mix(matteBlack, mix(cyberLime, emeraldCyan, 0.42), hexBg);
        outRgb = mix(outRgb, cyberLime * 0.96, hazardLime);
        outRgb = mix(outRgb, mix(emeraldCyan, hotWhite, 0.45), clamp(dividerRule * 0.88 + outerRim * 0.55, 0.0, 1.0));

        // Left [01] inverted lime plate with punched matte-black digits & crimson telemetry corner
        vec3 badgeCol = mix(cyberLime, hotWhite, 0.24 * topGrad + 0.45 * diagSweep);
        badgeCol = mix(badgeCol, matteBlack, badgeDigits * 0.97);
        badgeCol = mix(badgeCol, crimson, badgeCornerTick * (1.0 - badgeDigits));
        outRgb = mix(outRgb, badgeCol, badgePlate);

        // "//" dual slash separator
        outRgb = mix(outRgb, mix(crimson, hotWhite, 0.30), slash1);
        outRgb = mix(outRgb, mix(cyberLime, hotWhite, 0.35), slash2);

        // Drop-shadow (crimson-edged deep shadow) + crisp rim + ultra-bold "RISING IMPACT" block letters
        outRgb = mix(outRgb, crimson * 0.55, txtShadow * 0.88);
        outRgb = mix(outRgb, emeraldCyan * 0.75, txtRimMask * (1.0 - txtFill) * 0.55);
        outRgb = mix(outRgb, mainGlyphCol, clamp(txtFill + chev1, 0.0, 1.0));
        outRgb = mix(outRgb, mix(crimson, hotWhite, 0.34), chev2);

        // Soft diagonal slash flare across plate background
        outRgb += mix(cyberLime, hotWhite, 0.6) * diagSweep * 0.09;

        float fgMask = clamp(hazardLime + dividerRule + badgePlate + slash1 + slash2 + txtFill + txtShadow + chev1 + chev2, 0.0, 1.0);
        outA = vertexColor.a * plateMask * clamp(0.90 + 0.10 * fgMask, 0.0, 1.0);
    } else {
        // MODE 7: Satellite Zea Faceted Holographic Origami Plate + Scanline Fresnel + 3-Tier Blackbody Shader
        // 3-Tier Reiwa Zero-One Blackbody Palette: Emerald-Cyan (#16E0B8) -> Cyber-Lime (#D8FF18) -> Hot White (#F8FFF0)
        vec3 emeraldCyan = vec3(0.086, 0.878, 0.722);
        vec3 cyberLime   = vec3(0.847, 1.000, 0.094);
        vec3 coreWhite   = vec3(0.975, 1.000, 0.945);

        // Sharp Origami facet perimeter crease glow along UV edges
        float edgeU = min(u, 1.0 - u);
        float edgeV = min(v, 1.0 - v);
        float facetEdge = 1.0 - smoothstep(0.015, 0.115, min(edgeU, edgeV));
        float diagCrease = exp(-pow((u - v) / 0.045, 2.0)) * 0.42;

        // Holographic Zea micro-honeycomb + fine scanline raster
        vec2 hx = hexGrid(vec2(u * 12.0, v * 12.0));
        float hexWire = (1.0 - smoothstep(0.0, 0.065, hx.y));
        float scanRaster = 0.72 + 0.28 * sin(v * 88.0 - t * 10.5);
        float dataSweep = exp(-pow(fract(u * 0.65 + v * 0.35 - t * 0.85) - 0.5, 2.0) / 0.022);

        float fresnel = pow(1.0 - ndv, 1.75);
        float heat = clamp(facetEdge * 0.78 + fresnel * 0.56 + dataSweep * 0.48 + diagCrease * 0.45, 0.0, 1.0);

        // Blend base vertex tint into the 3-tier Zea blackbody curve (supports crimson shards when vertexColor is crimson!)
        float crimsonBias = clamp(baseCol.r - baseCol.g * 0.85, 0.0, 1.0);
        vec3 coolTier = mix(emeraldCyan, baseCol * 0.85, crimsonBias);
        vec3 midTier  = mix(cyberLime, baseCol, 0.35 + 0.65 * crimsonBias);
        vec3 tierCol  = heat < 0.52
                ? mix(coolTier, midTier, heat / 0.52)
                : mix(midTier, coreWhite, (heat - 0.52) / 0.48);

        outRgb = tierCol * scanRaster + coreWhite * (facetEdge * 0.32 + hexWire * dataSweep * 0.28);
        float interiorAlpha = 0.28 + 0.30 * hexWire + 0.34 * fresnel + 0.26 * dataSweep;
        outA = vertexColor.a * clamp(max(interiorAlpha, facetEdge * 0.96 + diagCrease * 0.55), 0.0, 1.0);
    }

    fragColor = vec4(outRgb, outA) * ColorModulator;
    if (fragColor.a < 0.004) discard;
}
