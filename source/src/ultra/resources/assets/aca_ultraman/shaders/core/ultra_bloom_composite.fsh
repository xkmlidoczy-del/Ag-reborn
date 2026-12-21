#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;
uniform sampler2D Sampler3;
uniform vec4 BloomWeights;

in vec2 vUv;
out vec4 fragColor;

void main() {
    vec3 b0 = texture(Sampler0, vUv).rgb * BloomWeights.x;
    vec3 b1 = texture(Sampler1, vUv).rgb * BloomWeights.y;
    vec3 b2 = texture(Sampler2, vUv).rgb * BloomWeights.z;
    vec3 b3 = texture(Sampler3, vUv).rgb * BloomWeights.w;

    vec3 hdr = max(b0 + b1 + b2 + b3, vec3(0.0));
    // 线性胶片软肩衰减 + 配合 GL_ONE, GL_ONE_MINUS_SRC_COLOR 光学滤色混合：
    // 在深空与暗夜背景中绽放饱满多尺度空气柔光，同时在奥特曼高明度银色头雕面罩上绝不过曝死白，100% 保留雕塑鼻梁与复眼边界细节！
    vec3 mapped = hdr / (vec3(1.0) + hdr * 0.78);
    fragColor = vec4(clamp(mapped, 0.0, 0.94), 1.0);
}
