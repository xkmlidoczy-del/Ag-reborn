#version 150

in vec3 Position;
in vec2 UV0;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform vec4 PlanetCenterRadius;
uniform vec4 PlanetParams;
uniform vec4 PlanetSpin;
uniform vec4 ShatterParams;

out vec2 vUv;
out vec4 vColor;
out vec3 vWorldNormal;
out vec3 vWorldPos;
out vec3 vLocalDir;

void main() {
    vec3 localDir = Normal / max(length(Normal), 0.0001);

    float cs = cos(PlanetSpin.x);
    float sn = sin(PlanetSpin.x);
    vec3 nSpin = vec3(
        localDir.x * cs - localDir.z * sn,
        localDir.y,
        localDir.x * sn + localDir.z * cs
    );

    float ct = cos(PlanetSpin.y);
    float st = sin(PlanetSpin.y);
    vec3 worldN = normalize(vec3(
        nSpin.x * ct - nSpin.y * st,
        nSpin.x * st + nSpin.y * ct,
        nSpin.z
    ));

    float radius = PlanetCenterRadius.w;
    // Pass 0 only: subtle tectonic plate heave so shattered planets have a jagged silhouettes while Pass 1 halo stays smooth.
    if (ShatterParams.x > 0.001 && PlanetParams.w < 0.5) {
        float seed = ShatterParams.z;
        float freq = max(ShatterParams.w, 2.0) * 1.15;
        float heave = sin(localDir.x * freq + seed * 1.7)
                    * cos(localDir.y * freq * 1.1 - seed * 0.9)
                    + 0.45 * sin((localDir.z + localDir.x) * freq * 1.9 + seed * 2.3);
        float pulse = 0.92 + 0.08 * sin(ShatterParams.y * 0.9 + localDir.y * 5.0 + seed);
        radius *= 1.0 + clamp(ShatterParams.x, 0.0, 1.0) * 0.024 * heave * pulse;
    }

    vec3 worldPos = PlanetCenterRadius.xyz + worldN * radius;
    vUv = UV0;
    vColor = Color;
    vWorldNormal = worldN;
    vWorldPos = worldPos;
    vLocalDir = localDir;
    gl_Position = ProjMat * ModelViewMat * vec4(worldPos, 1.0);
}
