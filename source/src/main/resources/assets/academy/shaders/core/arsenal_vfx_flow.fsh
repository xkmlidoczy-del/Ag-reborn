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
    vec3 hotWhite = vec3(1.0, 0.99, 0.95);
    vec3 outRgb = baseCol;
    float outA = 0.0;

    if (mode < 0.5) {
        // MODE 0: 16-Sided Cylindrical Volumetric Flow Beam (Fresnel-feathered, helical filaments, blackbody core)
        vec2 flowSample = texture(Sampler0, vec2(fract(u * 0.35 - t * 0.85), fract(v + t * 0.12))).rg * 2.0 - 1.0;
        float nTile = texture(Sampler1, vec2(fract(u * 0.55 - t * 1.35), fract(v * 2.0 - t * 0.22))).r;
        float turb = fbm(vec2(u * 4.5 - t * 5.2, v * 9.0 + flowSample.x * 1.4));
        float helix1 = pow(0.5 + 0.5 * sin(v * 18.8495 + u * 8.5 - t * 14.0 + turb * 2.4), 3.5);
        float helix2 = pow(0.5 + 0.5 * sin(v * 31.4159 - u * 11.0 - t * 19.0 + nTile * 2.2), 5.0);
        float centerFade = pow(ndv, 1.28); // Soft cylindrical rim fade -> zero polygon silhouette!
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

        // 60 degree ticks + 12 major cardinal/clock divisions
        float tick60 = smoothstep(0.84, 0.98, cos(ang * 60.0)) * step(0.83, r) * step(r, 0.91);
        float tick12 = smoothstep(0.92, 0.995, cos(ang * 12.0)) * step(0.73, r) * step(r, 0.91);

        // Inscribed counter-rotating hexagram / octagram sacred chords
        float starA = 1.0 - smoothstep(0.0, fw * 1.8, abs(r - (0.56 + 0.15 * cos(ang * 6.0 + t * 0.8))));
        float starB = 1.0 - smoothstep(0.0, fw * 1.8, abs(r - (0.56 + 0.15 * cos(ang * 6.0 - t * 0.8 + 0.5236))));
        // Orbiting rune glyph segments in [0.73..0.89]
        float runeNoise = step(0.42, vnoise(vec2(ang * 9.549 + t * 0.6, r * 22.0)));
        float runeBand = step(0.75, r) * step(r, 0.87) * runeNoise * 0.55;

        // Nebula swirl core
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
    } else {
        // MODE 5: Kamen Rider Zero-One Satellite Zea Matrix & RISING IMPACT Tokusatsu Cyber-Crest
        // strictly ascending smoothstep(edge0, edge1, x) with edge0 < edge1 for GLSL 150 compliance!
        vec2 p = vec2(u, v) * 2.0 - 1.0;
        float r = length(p);
        if (r > 1.0) discard;
        float ang = atan(p.y, p.x);
        vec2 hx = hexGrid(p * 7.5);
        float hexLine = 1.0 - smoothstep(0.0, 0.058, hx.y);
        float hexPulse = step(0.45, hash21(floor(p * 5.0) + floor(t * 4.0)));

        // Bold diagonal Tokusatsu speed-slash + stylized Rising Hopper V-antennae / compound-eye emblem
        float diagSlash = exp(-pow((p.y - p.x * 0.68) / 0.072, 2.0)) * step(abs(p.x), 0.90);
        float subSlash  = exp(-pow((p.y - p.x * 0.68 + 0.24) / 0.035, 2.0)) * step(abs(p.x), 0.74) * 0.75;
        float vCrestL = exp(-pow((p.y - (-p.x * 1.38 + 0.06)) / 0.052, 2.0)) * step(-0.56, p.x) * step(p.x, -0.02) * step(0.04, p.y);
        float vCrestR = exp(-pow((p.y - ( p.x * 1.38 + 0.06)) / 0.052, 2.0)) * step( 0.02, p.x) * step(p.x,  0.56) * step(0.04, p.y);
        float eyeL = 1.0 - smoothstep(0.04, 0.155, length((p - vec2(-0.22, -0.06)) * vec2(1.0, 1.55)));
        float eyeR = 1.0 - smoothstep(0.04, 0.155, length((p - vec2( 0.22, -0.06)) * vec2(1.0, 1.55)));
        float outerTechRing = (1.0 - smoothstep(0.0, 0.028, abs(r - 0.90)))
                            + (1.0 - smoothstep(0.0, 0.022, abs(r - 0.76))) * step(0.0, sin(ang * 8.0 + t * 5.0))
                            + smoothstep(0.88, 0.99, cos(ang * 24.0)) * step(0.80, r) * step(r, 0.89) * 0.65;

        vec3 lime = vec3(0.85, 1.0, 0.12);
        vec3 crimson = vec3(1.0, 0.16, 0.28);
        vec3 cyan = vec3(0.20, 0.96, 1.0);
        vec3 darkPlate = vec3(0.04, 0.07, 0.10);

        float crestMask = clamp(diagSlash + subSlash + vCrestL + vCrestR + outerTechRing, 0.0, 1.0);
        float eyes = clamp(eyeL + eyeR, 0.0, 1.0);
        // Translucent cyber-visor backing concentrated inside inner emblem zone so Zea aperture stays crisp & readable
        float emblemBack = (1.0 - smoothstep(0.46, 0.74, r)) * 0.34;
        float hexGlow = hexLine * (0.34 + 0.48 * hexPulse) * (1.0 - smoothstep(0.74, 0.92, r));

        outRgb = darkPlate;
        outRgb = mix(outRgb, mix(lime, cyan, 0.30), clamp(hexGlow * 1.25, 0.0, 1.0));
        outRgb = mix(outRgb, mix(baseCol, hotWhite, 0.48), crestMask);
        outRgb = mix(outRgb, mix(crimson, hotWhite, 0.28), eyes);
        outA = vertexColor.a * (1.0 - smoothstep(0.92, 1.0, r)) * clamp(emblemBack + hexGlow * 0.78 + crestMask * 0.96 + eyes * 0.98, 0.0, 1.0);
    }

    fragColor = vec4(outRgb, outA) * ColorModulator;
    if (fragColor.a < 0.004) discard;
}
