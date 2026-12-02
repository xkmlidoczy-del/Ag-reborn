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
    float t = floor(GameTime * 1200.0 * 15.0) / 15.0;

    // Dual-frequency anisotropic scrolling plasma turbulence along beam axis (vUv.x = axial, vUv.y = radial 0..1)
    float nFast = acaPlasmaNoise2(vec2(vUv.x * 7.5 - t * 1.65, vUv.y * 4.2 + sin(t * 0.4)));
    float nFine = acaPlasmaNoise2(vec2(vUv.x * 16.0 - t * 2.90, vUv.y * 9.5 - cos(t * 0.6)));
    float plasma = nFast * 0.62 + nFine * 0.38;

    float radialCore = 1.0 - abs(fract(vUv.y) * 2.0 - 1.0);
    float hotFilament = smoothstep(0.64, 0.97, radialCore + (plasma - 0.5) * 0.38);
    float shockBand = 0.80 + 0.20 * sin(vUv.x * 24.0 - t * 4.2);
    float chargedKnot = smoothstep(0.44, 0.83, plasma) * hotFilament;

    vec3 colorBody = vColor.rgb * (0.66 + 0.22 * plasma);
    vec3 colorFilament = mix(vColor.rgb, vec3(0.99, 0.98, 0.94), 0.36);
    vec3 col = mix(colorBody, colorFilament, chargedKnot) * shockBand;
    float peak = max(col.r, max(col.g, col.b));
    col *= min(1.0, 0.94 / max(peak, 0.01));
    float alpha = clamp(vColor.a * (0.45 + 0.27 * plasma + 0.23 * hotFilament), 0.0, 1.0);
    alpha *= 1.0 - 0.39 * alpha;
    if (alpha < 0.015) discard;
    fragColor = vec4(col, alpha) * ColorModulator;
}
