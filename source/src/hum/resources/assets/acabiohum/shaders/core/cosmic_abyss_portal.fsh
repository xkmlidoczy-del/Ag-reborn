#version 150

uniform vec4 ColorModulator;
uniform float GameTime;

in vec3 vCamRelPos;
in vec2 vUv;
in vec4 vColor;

out vec4 fragColor;

float hash31(vec3 p) {
    p = fract(p * vec3(443.897, 441.423, 437.195));
    p += dot(p, p.yzx + 19.19);
    return fract((p.x + p.y) * p.z);
}

float acaPortalNoise3(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float n000 = hash31(i + vec3(0,0,0));
    float n100 = hash31(i + vec3(1,0,0));
    float n010 = hash31(i + vec3(0,1,0));
    float n110 = hash31(i + vec3(1,1,0));
    float n001 = hash31(i + vec3(0,0,1));
    float n101 = hash31(i + vec3(1,0,1));
    float n011 = hash31(i + vec3(0,1,1));
    float n111 = hash31(i + vec3(1,1,1));
    float nx00 = mix(n000, n100, f.x);
    float nx10 = mix(n010, n110, f.x);
    float nx01 = mix(n001, n101, f.x);
    float nx11 = mix(n011, n111, f.x);
    float nxy0 = mix(nx00, nx10, f.y);
    float nxy1 = mix(nx01, nx11, f.y);
    return mix(nxy0, nxy1, f.z);
}

float fbm(vec3 p) {
    float v = 0.0;
    float amp = 0.52;
    for (int i = 0; i < 4; i++) {
        v += amp * acaPortalNoise3(p);
        p = p * 2.07 + vec3(0.31, -0.47, 0.23);
        amp *= 0.5;
    }
    return v;
}

void main() {
    float t = GameTime * 1200.0;
    vec3 ray = normalize(vCamRelPos + vec3(0.0, 0.0001, 0.0));

    // 3-layer parallax deep-space nebula + starfields driven by true 3D view ray
    float neb1 = fbm(ray * 4.5 + vec3(t * 0.015, -t * 0.011, t * 0.008));
    float neb2 = fbm(ray * 9.2 - vec3(t * 0.022, t * 0.014, -t * 0.019));
    float nebMask = smoothstep(0.32, 0.86, neb1 * 0.65 + neb2 * 0.55);

    // Sharp parallax star layers
    float starsNear = pow(hash31(floor(ray * 115.0 + vec3(t * 0.04))), 26.0) * 1.65;
    float starsDeep = pow(hash31(floor(ray * 230.0 - vec3(t * 0.02))), 32.0) * 1.25;

    // Event-horizon accretion ring around UV center (0.5, 0.5)
    vec2 centered = vUv - vec2(0.5);
    float r = length(centered) * 2.0;
    float accretion = exp(-abs(r - 0.72) * 8.5) * (0.65 + 0.35 * sin(atan(centered.y, centered.x) * 6.0 - t * 0.45));
    float voidCore = smoothstep(0.18, 0.68, r);

    vec3 deepVoid = vec3(0.018, 0.012, 0.042);
    vec3 nebulaTint = mix(vColor.rgb * 0.45, vec3(0.42, 0.26, 0.88), 0.38);
    vec3 goldRedshift = vec3(1.0, 0.78, 0.38);

    vec3 col = mix(deepVoid, nebulaTint, nebMask * voidCore);
    col += goldRedshift * accretion * 0.92;
    col += vec3(0.92, 0.95, 1.0) * (starsNear + starsDeep) * (0.35 + 0.65 * voidCore);

    float edgeFade = smoothstep(1.05, 0.78, r);
    float outAlpha = clamp(vColor.a * (0.76 + 0.24 * edgeFade), 0.0, 1.0);
    if (outAlpha < 0.015) discard;
    fragColor = vec4(col, outAlpha) * ColorModulator;
}
