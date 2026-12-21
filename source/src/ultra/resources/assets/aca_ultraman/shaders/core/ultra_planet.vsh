#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec4 PlanetCenterRadius;
uniform vec4 PlanetSpin;

out vec2 vUv;
out vec4 vColor;
out vec3 vWorldNormal;
out vec3 vWorldPos;

void main() {
    float cs = cos(PlanetSpin.x);
    float sn = sin(PlanetSpin.x);
    vec3 nSpin = vec3(
        Normal.x * cs - Normal.z * sn,
        Normal.y,
        Normal.x * sn + Normal.z * cs
    );

    float ct = cos(PlanetSpin.y);
    float st = sin(PlanetSpin.y);
    vec3 worldN = normalize(vec3(
        nSpin.x * ct - nSpin.y * st,
        nSpin.x * st + nSpin.y * ct,
        nSpin.z
    ));

    vec3 worldPos = PlanetCenterRadius.xyz + worldN * PlanetCenterRadius.w;
    vUv = UV0;
    vColor = Color;
    vWorldNormal = worldN;
    vWorldPos = worldPos;
    gl_Position = ProjMat * ModelViewMat * vec4(worldPos, 1.0);
}
