#version 150

uniform vec4 ColorModulator;
uniform float GameTime;

in vec3 vCamRelPos;
in vec2 vUv;
in vec4 vColor;

out vec4 fragColor;

vec2 hash22(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
}

// Returns (cellInteriorDist, crackEdgeDist) for procedural Voronoi glass fracture lattice
vec2 voronoiCrack(vec2 x, float t) {
    vec2 n = floor(x);
    vec2 f = fract(x);
    vec2 mg = vec2(0.0);
    vec2 mr = vec2(0.0);
    float md = 8.0;
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            vec2 g = vec2(float(i), float(j));
            vec2 o = hash22(n + g);
            o = 0.5 + 0.42 * sin(t * 0.35 + 6.2831 * o);
            vec2 r = g + o - f;
            float d = dot(r, r);
            if (d < md) {
                md = d;
                mr = r;
                mg = g;
            }
        }
    }
    md = 8.0;
    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            vec2 g = vec2(float(i), float(j));
            vec2 o = hash22(n + g);
            o = 0.5 + 0.42 * sin(t * 0.35 + 6.2831 * o);
            vec2 r = g + o - f;
            if (dot(mr - r, mr - r) > 0.0001) {
                md = min(md, dot(0.5 * (mr + r), normalize(r - mr)));
            }
        }
    }
    return vec2(sqrt(dot(mr, mr)), md);
}

void main() {
    float t = GameTime * 1200.0;
    bool conceptInverse = vUv.y > 1.5;
    vec2 uv = fract(vUv);

    vec3 dpdx = dFdx(vCamRelPos);
    vec3 dpdy = dFdy(vCamRelPos);
    vec3 faceNormal = normalize(cross(dpdx, dpdy) + vec3(0.0, 0.0001, 0.0));
    vec3 viewDir = normalize(-vCamRelPos + vec3(0.0, 0.0001, 0.0));
    float fresnel = pow(clamp(1.0 - abs(dot(faceNormal, viewDir)), 0.0, 1.0), 2.4);

    vec2 vor = voronoiCrack(uv * 6.5 + vCamRelPos.xz * 0.18, t);
    float crackLine = 1.0 - smoothstep(0.015, 0.068, vor.y);
    float facetTilt = fract(vor.x * 3.7);

    // Chromatic RGB birefringence dispersion across facets & Fresnel rim
    vec3 spectrum = vec3(
        0.58 + 0.42 * sin(fresnel * 5.0 + facetTilt * 6.28 + 0.0),
        0.58 + 0.42 * sin(fresnel * 5.0 + facetTilt * 6.28 + 2.09),
        0.58 + 0.42 * sin(fresnel * 5.0 + facetTilt * 6.28 + 4.18)
    );

    vec3 col;
    float alpha;
    if (conceptInverse) {
        // Touma Imagine Breaker / Kamizato World Rejecter monochrome inverse conceptual glass shatter!
        float bw = step(0.45, fract(facetTilt * 2.3 + t * 0.4));
        col = mix(vec3(0.05, 0.06, 0.09), vec3(0.96, 0.98, 1.0), max(crackLine, bw * 0.65));
        col = mix(col, spectrum, fresnel * 0.45);
        alpha = clamp(vColor.a * (0.48 + crackLine * 0.52 + fresnel * 0.35), 0.0, 1.0);
    } else {
        col = mix(vColor.rgb, spectrum, 0.48 + fresnel * 0.38);
        col += vec3(1.0, 0.98, 0.94) * crackLine * 0.85;
        alpha = clamp(vColor.a * (0.34 + fresnel * 0.52 + crackLine * 0.45), 0.0, 1.0);
    }

    if (alpha < 0.015) discard;
    fragColor = vec4(col, alpha) * ColorModulator;
}
