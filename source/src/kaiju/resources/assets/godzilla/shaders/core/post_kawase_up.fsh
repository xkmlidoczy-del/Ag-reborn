#version 150

uniform sampler2D Sampler0;
uniform vec2 uTexelSize;

in vec2 texCoord0;

out vec4 fragColor;

void main() {
    vec2 h = uTexelSize * 0.5;
    vec4 sum = texture(Sampler0, texCoord0 + vec2(-h.x * 2.0, 0.0));
    sum += texture(Sampler0, texCoord0 + vec2(-h.x, h.y)) * 2.0;
    sum += texture(Sampler0, texCoord0 + vec2(0.0, h.y * 2.0));
    sum += texture(Sampler0, texCoord0 + vec2(h.x, h.y)) * 2.0;
    sum += texture(Sampler0, texCoord0 + vec2(h.x * 2.0, 0.0));
    sum += texture(Sampler0, texCoord0 + vec2(h.x, -h.y)) * 2.0;
    sum += texture(Sampler0, texCoord0 + vec2(0.0, -h.y * 2.0));
    sum += texture(Sampler0, texCoord0 + vec2(-h.x, -h.y)) * 2.0;
    fragColor = sum / 12.0;
}
