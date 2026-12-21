#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

uniform vec4 ColorModulator;
uniform vec3 SunDir;
uniform vec4 AtmoColor;
uniform vec4 PlanetCenterRadius;
uniform vec4 PlanetParams;
uniform vec4 PlanetSpin;

in vec2 vUv;
in vec4 vColor;
in vec3 vWorldNormal;
in vec3 vWorldPos;

out vec4 fragColor;

void main() {
    vec3 N = vWorldNormal / max(length(vWorldNormal), 0.0001);
    vec3 V = -vWorldPos / max(length(vWorldPos), 0.0001);
    vec3 L = SunDir / max(length(SunDir), 0.0001);
    float alphaFade = clamp(PlanetSpin.z, 0.0, 1.0);

    // Pass 1: 外扩大气瑞利散射羽化层（仅渲染背面环带，深度测试自动剔除实心球盘，彻底杜绝贴图泛白过曝）
    if (PlanetParams.w > 0.5) {
        vec3 C = PlanetCenterRadius.xyz;
        float rShell = PlanetCenterRadius.w;
        float rSurf = rShell / 1.075;
        vec3 rayDir = vWorldPos / max(length(vWorldPos), 0.001);
        float tClosest = max(dot(C, rayDir), 0.0);
        float b = length(C - rayDir * tClosest);
        float hNorm = clamp((rShell - b) / max(rShell - rSurf, 0.001), 0.0, 1.0);
        float density = hNorm * hNorm * sqrt(hNorm);

        vec3 radialN = (vWorldPos - C) / max(length(vWorldPos - C), 0.001);
        float sunDot = dot(radialN, L);
        float sunWrap = smoothstep(-0.32, 0.38, sunDot);
        vec3 sunsetTint = mix(AtmoColor.rgb, vec3(1.0, 0.45, 0.18), exp(-(sunDot * sunDot) / 0.04) * 0.45);
        float haloAlpha = clamp(density * sunWrap * AtmoColor.a * alphaFade * 0.88, 0.0, 1.0);
        fragColor = vec4(sunsetTint * (1.15 * haloAlpha), haloAlpha) * ColorModulator;
        return;
    }

    // Pass 0: 4层实体行星光学合成（昼夜高反差地表 + 液态海洋/极地冰川分离高光 + 动态视差云影 + 晨昏线红霞 + 夜半球灯火 + 菲涅尔散射）
    float timeSec = PlanetParams.x;
    float cloudStrength = PlanetParams.y;
    float oceanSpecStrength = PlanetParams.z;

    float ndotl = dot(N, L);
    float ndotv = clamp(dot(N, V), 0.0, 1.0);
    float dayMask = smoothstep(-0.07, 0.15, ndotl);

    vec2 cloudUv = vec2(fract(vUv.x - timeSec * 0.0032), vUv.y);
    vec2 shadowUv = vec2(fract(cloudUv.x + 0.0038), clamp(cloudUv.y + 0.0028, 0.001, 0.999));
    vec4 cloudTex = texture(Sampler2, cloudUv);
    float cloud = cloudTex.a * cloudStrength;
    float cloudShadow = texture(Sampler2, shadowUv).a * cloudStrength * 0.46;

    vec3 rawAlbedo = texture(Sampler0, vUv).rgb;
    vec3 shadedAlbedo = rawAlbedo * (1.0 - cloudShadow);

    // 严格区分深蓝液态海洋与高明度极地冰川（如行星 O-50 蓝白冰盖）：避免冰封星球泛出液态水面镜面反光
    float iceMask = smoothstep(0.40, 0.60, min(rawAlbedo.r, rawAlbedo.g))
                  * smoothstep(0.48, 0.72, rawAlbedo.b)
                  * (1.0 - cloud * 0.85);
    float waterMask = clamp((rawAlbedo.b - max(rawAlbedo.r, rawAlbedo.g) * 0.90) * 3.5, 0.0, 1.0)
                    * (1.0 - iceMask * 0.94)
                    * (1.0 - cloud * 0.92);

    vec3 H = (L + V) / max(length(L + V), 0.0001);
    float ndoth = max(dot(N, H), 0.0);
    float h2 = ndoth * ndoth;
    float h4 = h2 * h2;
    float h8 = h4 * h4;
    float h16 = h8 * h8;
    float h32 = h16 * h16;
    float sunVis = smoothstep(0.0, 0.24, ndotl);
    float oceanSpec = (h32 * h16 * h4 * h2) * waterMask * oceanSpecStrength * sunVis;
    float iceSheen = (h8 * h2 * ndoth) * iceMask * 0.11 * sunVis;

    vec3 cloudColor = mix(vec3(1.0, 0.56, 0.32), cloudTex.rgb, smoothstep(-0.05, 0.26, ndotl));
    vec3 dayComposite = mix(shadedAlbedo, cloudColor, cloud * 0.90);
    vec3 litSurface = dayComposite * (0.012 + 0.988 * dayMask)
                    + vec3(1.0, 0.93, 0.80) * oceanSpec * 0.82
                    + vec3(0.80, 0.93, 1.00) * iceSheen;

    vec3 terminator = exp(-(ndotl * ndotl) / 0.009) * mix(AtmoColor.rgb, vec3(1.0, 0.36, 0.11), 0.68) * (0.36 * AtmoColor.a);

    float nightMask = smoothstep(0.03, -0.20, ndotl) * (1.0 - cloud * 0.72);
    vec3 nightLights = texture(Sampler1, vUv).rgb * nightMask * 1.28;

    float oneMinusV = max(1.0 - ndotv, 0.0);
    float omv2 = oneMinusV * oneMinusV;
    float fresnel = (omv2 * oneMinusV * sqrt(oneMinusV)) * smoothstep(-0.26, 0.36, ndotl) * AtmoColor.a;
    vec3 atmoRim = AtmoColor.rgb * fresnel * 0.96;
    vec3 aerialTint = AtmoColor.rgb * (0.052 * dayMask * AtmoColor.a);

    vec3 finalRgb = litSurface + terminator + nightLights + atmoRim + aerialTint;
    fragColor = vec4(finalRgb, alphaFade) * vColor * ColorModulator;
}
