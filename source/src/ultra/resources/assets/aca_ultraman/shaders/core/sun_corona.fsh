#version 150

uniform vec4 ColorModulator;
uniform vec4 CoronaParams;

in vec2 vUv;
in vec4 vColor;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float valueNoise2D(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash21(i + vec2(0.0, 0.0)), hash21(i + vec2(1.0, 0.0)), u.x),
        mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), u.x),
        u.y
    );
}

void main() {
    vec2 p = (vUv - 0.5) * 2.0;
    float r = length(p);
    if (r > 1.0) {
        discard;
    }

    float t = CoronaParams.x;
    float flareBoost = CoronaParams.y;
    float edgeMask = pow(max(1.0 - r, 0.0001), 1.6);

    float disk = smoothstep(0.145, 0.105, r);
    float innerBloom = exp(-r * 7.2) * 0.95;

    float ang = atan(p.y, p.x);
    float ray1 = valueNoise2D(vec2(ang * 4.5 + t * 0.18, r * 4.0 - t * 0.45));
    float ray2 = valueNoise2D(vec2(ang * 9.0 - t * 0.24, r * 7.5 - t * 0.60));
    float corona = (0.45 + 0.55 * (ray1 * 0.65 + ray2 * 0.35)) * exp(-r * 4.1) * 0.85;

    float anamorphic = exp(-abs(p.y) * 36.0) * exp(-abs(p.x) * 2.1) * 0.78 * flareBoost;
    float crossSpike = (exp(-abs(p.x) * 26.0) * exp(-abs(p.y) * 4.2) + exp(-abs(p.y) * 26.0) * exp(-abs(p.x) * 4.2)) * 0.38;

    vec3 tint = vColor.rgb;
    vec3 coreWhite = vec3(1.0, 0.99, 0.96);
    vec3 flareCyan = mix(tint, vec3(0.68, 0.90, 1.0), 0.55);

    vec3 rgb = coreWhite * (disk * 1.35 + innerBloom * 0.75)
             + tint * (corona + crossSpike)
             + flareCyan * anamorphic;

    float intensity = clamp((disk + innerBloom + corona + anamorphic + crossSpike) * edgeMask * vColor.a, 0.0, 1.0);
    if (intensity < 0.004) {
        discard;
    }
    fragColor = vec4(rgb * edgeMask * vColor.a, intensity) * ColorModulator;
}
