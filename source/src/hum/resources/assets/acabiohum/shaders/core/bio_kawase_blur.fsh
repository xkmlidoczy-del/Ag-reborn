#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform vec2 Texel;
uniform float BlurOffset;
uniform float Mode;
uniform float Threshold;
uniform float BloomIntensity;

in vec2 vUv;

out vec4 fragColor;

void main() {
    if (Mode < 0.5) {
        // Pass 0: Extract VFX emissive delta (Sampler0 = after-VFX scene, Sampler1 = pre-VFX scene)
        vec3 afterCol = texture(Sampler0, vUv).rgb;
        vec3 beforeCol = texture(Sampler1, vUv).rgb;
        vec3 delta = max(vec3(0.0), afterCol - beforeCol);
        float maxC = max(delta.r, max(delta.g, delta.b));
        float minC = min(delta.r, min(delta.g, delta.b));
        float chroma = maxC - minC;
        float energy = maxC + chroma * 0.35;
        float soft = smoothstep(Threshold, Threshold + 0.32, energy);
        vec3 hdr = delta * soft * (1.0 + chroma * 0.45);
        fragColor = vec4(min(hdr, vec3(2.5)), 1.0);
    } else if (Mode < 1.5) {
        // Pass 1: 4-tap symmetric Kawase blur
        vec2 o = Texel * BlurOffset;
        vec3 sum = texture(Sampler0, vUv + vec2(-o.x, -o.y)).rgb
                 + texture(Sampler0, vUv + vec2( o.x, -o.y)).rgb
                 + texture(Sampler0, vUv + vec2(-o.x,  o.y)).rgb
                 + texture(Sampler0, vUv + vec2( o.x,  o.y)).rgb;
        fragColor = vec4(sum * 0.25, 1.0);
    } else {
        // Pass 2: Final 5-tap upsample + additive bloom composite
        vec2 o = Texel * BlurOffset;
        vec3 sum = texture(Sampler0, vUv).rgb * 0.4
                 + texture(Sampler0, vUv + vec2(-o.x, -o.y)).rgb * 0.15
                 + texture(Sampler0, vUv + vec2( o.x, -o.y)).rgb * 0.15
                 + texture(Sampler0, vUv + vec2(-o.x,  o.y)).rgb * 0.15
                 + texture(Sampler0, vUv + vec2( o.x,  o.y)).rgb * 0.15;
        fragColor = vec4(sum * BloomIntensity, 1.0);
    }
}
