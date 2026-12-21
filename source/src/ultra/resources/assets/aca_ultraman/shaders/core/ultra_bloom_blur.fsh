#version 150

uniform sampler2D Sampler0;
uniform vec2 BlurStep;

in vec2 vUv;
out vec4 fragColor;

void main() {
    // 9-tap hardware-bilinear separable Gaussian kernel (effective 17-tap smoothness)
    vec3 sum = texture(Sampler0, vUv).rgb * 0.2270270270;
    vec2 off1 = BlurStep * 1.3846153846;
    vec2 off2 = BlurStep * 3.2307692308;
    sum += texture(Sampler0, vUv + off1).rgb * 0.3162162162;
    sum += texture(Sampler0, vUv - off1).rgb * 0.3162162162;
    sum += texture(Sampler0, vUv + off2).rgb * 0.0702702703;
    sum += texture(Sampler0, vUv - off2).rgb * 0.0702702703;
    fragColor = vec4(max(sum, vec3(0.0)), 1.0);
}
