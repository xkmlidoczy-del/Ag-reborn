#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec4 AuraParams;

out vec2 vUv;
out vec4 vColor;
out vec3 vViewPos;
out vec3 vViewNormal;
out vec3 vLocalPos;

void main() {
    vec3 nrm = Normal / max(length(Normal), 0.0001);
    vec4 viewPos4 = ModelViewMat * vec4(Position, 1.0);
    vec3 viewN = mat3(ModelViewMat) * nrm;
    viewN = viewN / max(length(viewN), 0.0001);

    // 沿平滑伪圆柱肌肉法线向外微量膨胀，形成严密闭合的周身特摄光子气场膜
    viewPos4.xyz += viewN * AuraParams.x;

    vUv = UV0;
    vColor = Color;
    vViewPos = viewPos4.xyz;
    vViewNormal = viewN;
    vLocalPos = Position;
    gl_Position = ProjMat * viewPos4;
}
