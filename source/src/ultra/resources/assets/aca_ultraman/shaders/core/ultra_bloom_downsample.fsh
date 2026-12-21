#version 150

uniform sampler2D Sampler0;
uniform vec2 TexelSize;

in vec2 vUv;
out vec4 fragColor;

void main() {
    vec2 tx = TexelSize;
    // 13-tap Call-of-Duty / Jorge Jimenez anti-flicker dual-box HDR downsample
    vec3 a = texture(Sampler0, vUv + vec2(-2.0,  2.0) * tx).rgb;
    vec3 b = texture(Sampler0, vUv + vec2( 0.0,  2.0) * tx).rgb;
    vec3 c = texture(Sampler0, vUv + vec2( 2.0,  2.0) * tx).rgb;

    vec3 d = texture(Sampler0, vUv + vec2(-2.0,  0.0) * tx).rgb;
    vec3 e = texture(Sampler0, vUv).rgb;
    vec3 f = texture(Sampler0, vUv + vec2( 2.0,  0.0) * tx).rgb;

    vec3 g = texture(Sampler0, vUv + vec2(-2.0, -2.0) * tx).rgb;
    vec3 h = texture(Sampler0, vUv + vec2( 0.0, -2.0) * tx).rgb;
    vec3 i = texture(Sampler0, vUv + vec2( 2.0, -2.0) * tx).rgb;

    vec3 j = texture(Sampler0, vUv + vec2(-1.0,  1.0) * tx).rgb;
    vec3 k = texture(Sampler0, vUv + vec2( 1.0,  1.0) * tx).rgb;
    vec3 l = texture(Sampler0, vUv + vec2(-1.0, -1.0) * tx).rgb;
    vec3 m = texture(Sampler0, vUv + vec2( 1.0, -1.0) * tx).rgb;

    vec3 ds = e * 0.125;
    ds += (a + c + g + i) * 0.03125;
    ds += (b + d + f + h) * 0.0625;
    ds += (j + k + l + m) * 0.125;
    fragColor = vec4(max(ds, vec3(0.0)), 1.0);
}
