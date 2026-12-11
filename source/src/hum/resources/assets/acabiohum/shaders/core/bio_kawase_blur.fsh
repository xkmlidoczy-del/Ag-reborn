#version 150

uniform sampler2D SourceTex;
uniform sampler2D PreSceneTex;
uniform vec2 Texel;
uniform float BlurOffset;
uniform float Mode;
uniform float Threshold;
uniform float BloomIntensity;
uniform float CinemaDim;
uniform vec3 CinemaTint;

in vec2 vUv;

out vec4 fragColor;

void main() {
    if (Mode < 0.5) {
        // Pass 0: True-color VFX emissive delta mask (preserves original energy hue under daylight sky)
        vec3 afterCol = texture(SourceTex, vUv).rgb;
        vec3 beforeCol = texture(PreSceneTex, vUv).rgb;
        float diffLen = length(afterCol - beforeCol);
        float vfxMask = smoothstep(0.022, 0.13, diffLen);
        float maxC = max(afterCol.r, max(afterCol.g, afterCol.b));
        float minC = min(afterCol.r, min(afterCol.g, afterCol.b));
        float chroma = maxC - minC;
        float energy = smoothstep(Threshold, Threshold + 0.42, maxC + chroma * 0.48);
        vec3 hdr = afterCol * vfxMask * energy * (1.20 + chroma * 0.85);
        fragColor = vec4(min(hdr, vec3(3.0)), 1.0);
    } else if (Mode < 1.5) {
        // Pass 1: 5-tap Dual-Kawase downsample (prevents temporal flicker)
        vec2 o = Texel * BlurOffset;
        vec3 sum = texture(SourceTex, vUv).rgb * 0.5
                 + texture(SourceTex, vUv + vec2(-o.x, -o.y)).rgb * 0.125
                 + texture(SourceTex, vUv + vec2( o.x, -o.y)).rgb * 0.125
                 + texture(SourceTex, vUv + vec2(-o.x,  o.y)).rgb * 0.125
                 + texture(SourceTex, vUv + vec2( o.x,  o.y)).rgb * 0.125;
        fragColor = vec4(sum, 1.0);
    } else if (Mode < 2.5) {
        // Pass 2: 8-tap Dual-Kawase tent upsample for pyramid accumulation
        vec2 o = Texel * BlurOffset;
        vec3 sum = (texture(SourceTex, vUv + vec2(-o.x * 2.0, 0.0)).rgb
                  + texture(SourceTex, vUv + vec2( o.x * 2.0, 0.0)).rgb
                  + texture(SourceTex, vUv + vec2(0.0, -o.y * 2.0)).rgb
                  + texture(SourceTex, vUv + vec2(0.0,  o.y * 2.0)).rgb) * (1.0 / 12.0)
                 + (texture(SourceTex, vUv + vec2(-o.x, -o.y)).rgb
                  + texture(SourceTex, vUv + vec2( o.x, -o.y)).rgb
                  + texture(SourceTex, vUv + vec2(-o.x,  o.y)).rgb
                  + texture(SourceTex, vUv + vec2( o.x,  o.y)).rgb) * (2.0 / 12.0);
        fragColor = vec4(sum * BloomIntensity, 1.0);
    } else if (Mode < 3.5) {
        // Pass 3: Final 8-tap tent upsample + cinematic soft-knee compression composite
        vec2 o = Texel * BlurOffset;
        vec3 sum = (texture(SourceTex, vUv + vec2(-o.x * 2.0, 0.0)).rgb
                  + texture(SourceTex, vUv + vec2( o.x * 2.0, 0.0)).rgb
                  + texture(SourceTex, vUv + vec2(0.0, -o.y * 2.0)).rgb
                  + texture(SourceTex, vUv + vec2(0.0,  o.y * 2.0)).rgb) * (1.0 / 12.0)
                 + (texture(SourceTex, vUv + vec2(-o.x, -o.y)).rgb
                  + texture(SourceTex, vUv + vec2( o.x, -o.y)).rgb
                  + texture(SourceTex, vUv + vec2(-o.x,  o.y)).rgb
                  + texture(SourceTex, vUv + vec2( o.x,  o.y)).rgb) * (2.0 / 12.0);
        vec3 bloom = sum * BloomIntensity;
        bloom = bloom / (vec3(1.0) + bloom * 0.42);
        fragColor = vec4(bloom, 1.0);
    } else {
        // Pass 4: Daylight cinematic dimming & atmospheric vignette (multiplicative blend)
        vec2 p = vUv * 2.0 - 1.0;
        float vig = smoothstep(0.25, 1.45, length(p));
        float dimFactor = clamp(CinemaDim * (0.38 + 0.62 * vig), 0.0, 0.62);
        vec3 grade = mix(vec3(1.0), mix(vec3(0.42), CinemaTint, 0.45), dimFactor);
        fragColor = vec4(grade, 1.0);
    }
}
