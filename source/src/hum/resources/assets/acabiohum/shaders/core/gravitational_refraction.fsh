#version 150

uniform sampler2D SceneColor;
uniform vec4 ColorModulator;
uniform float GameTime;
uniform vec2 ScreenSize;
uniform float UseSceneSnap;

in vec3 vCamRelPos;
in vec2 vUv;
in vec4 vColor;

out vec4 fragColor;

vec2 hash22(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
}

// Returns (cellInteriorDist, crackEdgeDist, cellOffsetX, cellOffsetY)
vec4 voronoiCrack(vec2 x, float t) {
    vec2 n = floor(x);
    vec2 f = fract(x);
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
    return vec4(sqrt(dot(mr, mr)), md, mr.x, mr.y);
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

    vec4 vor = voronoiCrack(uv * 6.5 + vCamRelPos.xz * 0.18, t);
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
    if (UseSceneSnap > 0.5 && ScreenSize.x > 1.0 && ScreenSize.y > 1.0) {
        vec2 screenUv = clamp(gl_FragCoord.xy / ScreenSize, vec2(0.002), vec2(0.998));
        vec2 refractDir = normalize(vor.zw + vec2(0.0001)) * (0.014 + 0.024 * fresnel)
                        + faceNormal.xy * (0.012 + 0.018 * crackLine);
        float disp = 0.0045 + 0.006 * fresnel;
        vec3 sceneCol = vec3(
            texture(SceneColor, clamp(screenUv + refractDir + vec2(disp, 0.0), vec2(0.002), vec2(0.998))).r,
            texture(SceneColor, clamp(screenUv + refractDir, vec2(0.002), vec2(0.998))).g,
            texture(SceneColor, clamp(screenUv + refractDir - vec2(disp, 0.0), vec2(0.002), vec2(0.998))).b
        );
        if (conceptInverse) {
            vec3 invScene = vec3(1.0) - sceneCol;
            sceneCol = mix(sceneCol, invScene, 0.58 + 0.30 * crackLine);
            vec3 rim = mix(vec3(0.05, 0.07, 0.11), vec3(0.95, 0.98, 1.0), crackLine);
            col = mix(sceneCol, rim, max(crackLine * 0.72, fresnel * 0.35));
            alpha = vColor.a * (0.76 + 0.22 * max(crackLine, fresnel));
        } else {
            vec3 tinted = mix(sceneCol, sceneCol * mix(vec3(1.0), vColor.rgb, 0.42) + spectrum * 0.16, 0.48 + 0.30 * fresnel);
            vec3 coloredRim = mix(vColor.rgb, vec3(0.96, 0.97, 1.0), 0.48);
            col = mix(tinted, coloredRim, max(crackLine * 0.68, fresnel * 0.42));
            alpha = vColor.a * (0.68 + 0.26 * max(crackLine, fresnel));
        }
        alpha = clamp(alpha, 0.0, 0.92);
    } else {
        if (conceptInverse) {
            float bw = step(0.45, fract(facetTilt * 2.3 + t * 0.4));
            col = mix(vec3(0.04, 0.06, 0.09), vec3(0.88, 0.92, 0.96), max(crackLine, bw * 0.63));
            col = mix(col, spectrum, fresnel * 0.24);
            alpha = vColor.a * (0.48 + crackLine * 0.35 + fresnel * 0.22);
        } else {
            vec3 glass = mix(vColor.rgb * 0.68, spectrum, 0.36 + fresnel * 0.27);
            vec3 coloredRim = mix(vColor.rgb, vec3(0.94, 0.95, 0.98), 0.40);
            col = mix(glass, coloredRim, max(crackLine * 0.76, fresnel * 0.39));
            alpha = vColor.a * (0.37 + fresnel * 0.31 + crackLine * 0.27);
        }
        alpha = clamp(alpha, 0.0, 0.79);
    }

    if (alpha < 0.015) discard;
    fragColor = vec4(col, alpha) * ColorModulator;
}
