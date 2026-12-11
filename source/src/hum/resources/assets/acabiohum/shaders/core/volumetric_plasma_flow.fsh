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
    float t = floor(GameTime * 1200.0 * 15.0) / 15.0;

    float nFast = acaPlasmaNoise2(vec2(vUv.x * 7.5 - t * 1.65, vUv.y * 4.2 + sin(t * 0.4)));
    float nFine = acaPlasmaNoise2(vec2(vUv.x * 16.0 - t * 2.90, vUv.y * 9.5 - cos(t * 0.6)));
    float plasma = nFast * 0.62 + nFine * 0.38;

    float radialCore = 1.0 - abs(fract(vUv.y) * 2.0 - 1.0);
    float radialMask = pow(smoothstep(0.0, 0.92, radialCore), 1.45);
    float hotCore = pow(smoothstep(0.50, 0.98, radialCore + (plasma - 0.5) * 0.28), 1.7);
    float shockBand = 0.84 + 0.16 * sin(vUv.x * 24.0 - t * 4.2);

    vec3 colorBody = vColor.rgb * (0.72 + 0.35 * plasma);
    vec3 col = mix(colorBody, vec3(1.0, 0.99, 0.96), hotCore * 0.78) * shockBand;
    float peak = max(col.r, max(col.g, col.b));
    col *= min(1.0, 0.98 / max(peak, 0.01));

    float alpha = clamp(vColor.a * radialMask * (0.68 + 0.32 * plasma + 0.35 * hotCore), 0.0, 1.0);
    if (alpha < 0.01) discard;
    fragColor = vec4(col, alpha) * ColorModulator;
}
