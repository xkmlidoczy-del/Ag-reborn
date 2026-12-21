#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 vUv;
out vec4 vColor;
out vec3 vViewPos;
out vec3 vViewNormal;

void main() {
    vec4 viewPos4 = ModelViewMat * vec4(Position, 1.0);
    vUv = UV0;
    vColor = Color;
    vViewPos = viewPos4.xyz;
    vec3 rawN = mat3(ModelViewMat) * Normal;
    vViewNormal = rawN / max(length(rawN), 0.0001);
    gl_Position = ProjMat * viewPos4;
}
