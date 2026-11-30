#version 150

uniform vec4 ColorModulator;
uniform float GameTime;

in vec3 vCamRelPos;
in vec2 vUv;
in vec4 vColor;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float acaPlasmaNoise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

void main() {
    // 15fps anime cel-stepped plasma quantization for crisp impact feel
    float t = floor(GameTime * 1200.0 * 0.75) / 0.75;

    // Dual-frequency anisotropic scrolling plasma turbulence along beam axis (vUv.x = axial, vUv.y = radial 0..1)
    float nFast = acaPlasmaNoise2(vec2(vUv.x * 7.5 - t * 1.65, vUv.y * 4.2 + sin(t * 0.4)));
    float nFine = acaPlasmaNoise2(vec2(vUv.x * 16.0 - t * 2.90, vUv.y * 9.5 - cos(t * 0.6)));
    float plasma = nFast * 0.62 + nFine * 0.38;

    float radialCore = 1.0 - abs(fract(vUv.y) * 2.0 - 1.0);
    float hotFilament = smoothstep(0.42, 0.94, radialCore + (plasma - 0.5) * 0.48);
    float shockBand = 0.75 + 0.25 * sin(vUv.x * 24.0 - t * 4.2);

    vec3 whiteCore = vec3(1.0, 0.99, 0.96);
    vec3 col = mix(vColor.rgb, whiteCore, hotFilament * 0.78) * shockBand;
    float alpha = clamp(vColor.a * (0.35 + 0.65 * plasma) * (0.45 + 0.55 * radialCore), 0.0, 1.0);
    if (alpha < 0.015) discard;
    fragColor = vec4(col, alpha) * ColorModulator;
}
