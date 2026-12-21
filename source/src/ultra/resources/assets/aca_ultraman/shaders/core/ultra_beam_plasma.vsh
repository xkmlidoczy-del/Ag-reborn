#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 vUv;
out vec4 vColor;
out float vCenterNess;

void main() {
    vec4 viewPos4 = ModelViewMat * vec4(Position, 1.0);
    vec3 rawN = mat3(ModelViewMat) * Normal;
    vec3 viewN = rawN / max(length(rawN), 0.0001);
    vec3 viewDir = -viewPos4.xyz / max(length(viewPos4.xyz), 0.0001);

    vUv = UV0;
    vColor = Color;
    vCenterNess = clamp(abs(dot(viewN, viewDir)), 0.0, 1.0);
    gl_Position = ProjMat * viewPos4;
}
