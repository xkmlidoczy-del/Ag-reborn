#version 150

uniform sampler2D Sampler0; // Main world color copy
uniform sampler2D Sampler1; // Upsampled 5-mip RGBA16F HDR bloom pyramid
uniform sampler2D Sampler2; // 3D Screen-Space Air-Refraction & Heat-Haze RGBA16F buffer

uniform float uBloomStrength;
uniform vec4 uShockCenterRadius; // xy=centerUv, z=radius, w=strength
uniform vec2 uScreenAspect;      // x=aspectRatio, y=hasDistortBuffer(0/1)
uniform vec4 uVignetteColor;     // rgb=tint, a=intensity(0..0.35)

in vec2 texCoord0;

out vec4 fragColor;

vec3 agxHighlightToneMap(vec3 hdr) {
    // AgX Hue-Preserving Inset Matrix + High-Threshold White-Hot Core Desaturation:
    // Preserves 100% jewel-saturated outer plasma coronas while burning >2.2 HDR laser/blade cores white-hot!
    vec3 inset = vec3(
        0.93 * hdr.r + 0.04 * hdr.g + 0.03 * hdr.b,
        0.03 * hdr.r + 0.94 * hdr.g + 0.03 * hdr.b,
        0.03 * hdr.r + 0.04 * hdr.g + 0.93 * hdr.b
    );
    float luma = dot(hdr, vec3(0.2126, 0.7152, 0.0722));
    float maxC = max(hdr.r, max(hdr.g, hdr.b));
    float desatT = smoothstep(2.25, 8.80, maxC) * 0.84;
    vec3 coupled = mix(inset, vec3(max(luma, maxC * 0.72)), desatT);
    vec3 a = 2.51 * coupled;
    return clamp((coupled * (a + 0.03)) / (coupled * (2.43 * coupled + 0.59) + 0.14), 0.0, 1.0);
}

void main() {
    vec2 uv = texCoord0;
    vec2 totalOffset = vec2(0.0);

    // 1. 3D Geometry-Driven Air Refraction (Mach roar cones, shockwaves, heat haze)
    if (uScreenAspect.y > 0.5) {
        vec2 refract3d = texture(Sampler2, uv).xy;
        totalOffset += clamp(refract3d, vec2(-0.045), vec2(0.045));
    }

    // 2. Global Radial Impact Shockwave Ring
    if (uShockCenterRadius.w > 0.002 && uShockCenterRadius.z > 0.01) {
        vec2 delta = uv - uShockCenterRadius.xy;
        vec2 aspectDelta = vec2(delta.x * uScreenAspect.x, delta.y);
        float d = length(aspectDelta);
        float ring = exp(-pow((d - uShockCenterRadius.z) / 0.070, 2.0));
        float warp = ring * uShockCenterRadius.w * 0.024;
        vec2 dir = d > 1e-4 ? (aspectDelta / d) : vec2(0.0);
        totalOffset += vec2(dir.x / max(0.5, uScreenAspect.x), dir.y) * warp;
    }

    vec3 sceneRgb;
    if (dot(totalOffset, totalOffset) > 1e-8) {
        // 3-Channel Chromatic Dispersion across supersonic air-refraction fronts!
        sceneRgb.r = texture(Sampler0, clamp(uv - totalOffset * 1.26, 0.001, 0.999)).r;
        sceneRgb.g = texture(Sampler0, clamp(uv - totalOffset * 1.00, 0.001, 0.999)).g;
        sceneRgb.b = texture(Sampler0, clamp(uv - totalOffset * 0.76, 0.001, 0.999)).b;
    } else {
        sceneRgb = texture(Sampler0, uv).rgb;
    }

    vec3 bloom = texture(Sampler1, uv).rgb * uBloomStrength;
    vec3 hdr = sceneRgb + bloom;
    float peak = max(hdr.r, max(hdr.g, hdr.b));
    // Keep vanilla Minecraft world exposure untouched in LDR (< 0.90), engage AgX HDR curve smoothly on VFX excess!
    vec3 mapped = mix(hdr, agxHighlightToneMap(hdr * 0.98), smoothstep(0.88, 2.15, peak));

    if (uVignetteColor.a > 0.002) {
        float distEdge = smoothstep(0.38, 0.96, length(uv - vec2(0.5)) * 1.42);
        mapped = mix(mapped, uVignetteColor.rgb, distEdge * uVignetteColor.a);
    }

    fragColor = vec4(clamp(mapped, 0.0, 1.0), 1.0);
}
