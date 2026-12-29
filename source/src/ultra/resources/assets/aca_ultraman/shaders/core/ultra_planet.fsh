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
uniform vec4 ShatterParams;
uniform vec3 CoreColor;

in vec2 vUv;
in vec4 vColor;
in vec3 vWorldNormal;
in vec3 vWorldPos;
in vec3 vLocalDir;

out vec4 fragColor;

vec3 hash33(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.xxy + p.yxx) * p.zyx);
}

// Seamless 3D Voronoi F2-F1 cellular distance for tectonic crust shattering (no UV seam or pole pinch).
vec2 voronoiEdgeAndCell(vec3 p) {
    vec3 n = floor(p);
    vec3 f = fract(p);

    float md1 = 8.0;
    float md2 = 8.0;
    float cellId = 0.0;

    for (int z = -1; z <= 1; z++) {
        for (int y = -1; y <= 1; y++) {
            for (int x = -1; x <= 1; x++) {
                vec3 g = vec3(float(x), float(y), float(z));
                vec3 rnd = hash33(n + g);
                vec3 diff = g + rnd - f;
                float d = dot(diff, diff);
                if (d < md1) {
                    md2 = md1;
                    md1 = d;
                    cellId = rnd.x;
                } else if (d < md2) {
                    md2 = d;
                }
            }
        }
    }
    return vec2(sqrt(max(md2, 0.0)) - sqrt(max(md1, 0.0)), cellId);
}

float ridgeFracture(vec3 p) {
    float n1 = abs(sin(p.x * 3.1 + sin(p.y * 2.7 + p.z * 2.1)));
    float n2 = abs(sin(p.y * 4.3 - sin(p.z * 3.5 - p.x * 2.9)));
    return min(n1, n2);
}

void main() {
    vec3 N = vWorldNormal / max(length(vWorldNormal), 0.0001);
    vec3 V = -vWorldPos / max(length(vWorldPos), 0.0001);
    vec3 L = SunDir / max(length(SunDir), 0.0001);
    float alphaFade = clamp(PlanetSpin.z, 0.0, 1.0);
    float shatter = clamp(ShatterParams.x, 0.0, 1.0);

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
        bool isStarBody = (AtmoColor.a > 1.15);
        bool isNamekPass1 = (!isStarBody && shatter > 0.001 && abs(ShatterParams.z - 1.0) < 0.35);
        float sunWrap = isStarBody ? 1.0 : smoothstep(-0.32, 0.38, sunDot);
        vec3 sunsetTint = isStarBody
                ? mix(vec3(1.0, 0.24, 0.06), vec3(1.0, 0.62, 0.22), hNorm * 0.72)
                : mix(AtmoColor.rgb, vec3(1.0, 0.45, 0.18), exp(-(sunDot * sunDot) / 0.04) * 0.45);
        float effectiveAtmoA = isStarBody ? 0.85 : AtmoColor.a;
        float haloBoost = 1.0;
        if (isNamekPass1) {
            // DBZ Namek: crisp teal-emerald sky rim around intact sides + crimson-orange fire glow only near the blowout wounds
            vec3 bDirA = normalize(vec3(0.66, 0.16, -0.73));
            vec3 bDirB = normalize(vec3(-0.64, -0.18, 0.74));
            float fireMask = smoothstep(0.62, 0.96, max(dot(radialN, bDirA), dot(radialN, bDirB)));
            float firePulse = 0.88 + 0.12 * sin(ShatterParams.y * 2.6 + radialN.y * 5.0);
            sunsetTint = mix(vec3(0.14, 0.84, 0.72), vec3(1.0, 0.34, 0.06), fireMask * 0.92);
            sunWrap = max(sunWrap * 0.78, fireMask * 0.85);
            haloBoost = 0.82 + fireMask * 0.42 * firePulse;
        } else if (shatter > 0.001) {
            float heatPulse = 0.88 + 0.12 * sin(ShatterParams.y * 2.1 + radialN.y * 4.0 + ShatterParams.z);
            if (abs(ShatterParams.z - 2.0) < 0.35) {
                // Krypton: cool emerald/dark atmosphere on far side, blazing scorched crimson-orange corona toward Rao
                vec3 raoDirP1 = normalize(vec3(0.8468, 0.0991, -0.5225));
                float raoSide = smoothstep(-0.15, 0.78, dot(radialN, raoDirP1));
                sunsetTint = mix(vec3(0.18, 0.78, 0.44), vec3(1.0, 0.30, 0.05), raoSide);
                sunWrap = max(sunWrap * 0.68, raoSide * 0.92);
                haloBoost = 0.88 + raoSide * 0.48 * heatPulse;
            } else {
                sunsetTint = mix(sunsetTint, CoreColor, shatter * 0.38);
                sunWrap = max(sunWrap, shatter * 0.48);
                haloBoost = 1.0 + shatter * 0.25 * heatPulse;
            }
        }
        float haloAlpha = clamp(density * sunWrap * effectiveAtmoA * alphaFade * 0.72 * haloBoost, 0.0, 1.0);
        fragColor = vec4(sunsetTint * (0.92 * haloAlpha * haloBoost), haloAlpha) * ColorModulator;
        return;
    }

    // Pass 0: 4层实体行星光学合成（昼夜高反差地表 + 液态海洋/极地冰川分离高光 + 动态视差云影 + 晨昏线红霞 + 夜半球灯火 + 菲涅尔散射）
    float timeSec = PlanetParams.x;
    float cloudStrength = PlanetParams.y;
    float oceanSpecStrength = PlanetParams.z;

    float ndotl = dot(N, L);
    float ndotv = clamp(dot(N, V), 0.0, 1.0);
    float dayMask = smoothstep(-0.08, 0.22, ndotl);
    // 真实球面兰伯特余弦立体明暗，防止高明度贴图整个昼面拍平过曝成纯白
    float lambert = pow(clamp(ndotl * 0.86 + 0.14, 0.0, 1.0), 0.78);
    float dayLight = dayMask * (0.34 + 0.66 * lambert);

    vec3 rawAlbedo = texture(Sampler0, vUv).rgb;
    vec3 finalRgb;

    // 恒星光球（如红巨星拉奥 AtmoColor.a > 1.15）：360° 自发光沸腾对流米粒 + 柔和临边昏暗，无黑夜阴影半球
    if (AtmoColor.a > 1.15) {
        vec3 starNight = texture(Sampler1, vUv).rgb;
        float boil = 0.90 + 0.10 * sin(timeSec * 2.2 + vLocalDir.x * 9.0 + vLocalDir.y * 7.0);
        vec3 starRgb = mix(rawAlbedo, max(rawAlbedo, starNight), 0.35) * boil;
        float limb = 0.56 + 0.44 * pow(ndotv, 0.58);
        float flareRim = pow(max(1.0 - ndotv, 0.0), 2.4);
        finalRgb = starRgb * limb * 0.92 + vec3(1.0, 0.36, 0.08) * (flareRim * 0.55);
        finalRgb = finalRgb / (vec3(1.0) + max(finalRgb - vec3(0.48), vec3(0.0)) * 0.72);
        fragColor = vec4(clamp(finalRgb, 0.0, 0.96), alphaFade) * vColor * ColorModulator;
        return;
    }

    vec2 cloudUv = vec2(fract(vUv.x - timeSec * 0.0032), vUv.y);
    vec2 shadowUv = vec2(fract(cloudUv.x + 0.0038), clamp(cloudUv.y + 0.0028, 0.001, 0.999));
    vec4 cloudTex = texture(Sampler2, cloudUv);
    float cloud = cloudTex.a * cloudStrength;
    float cloudShadow = texture(Sampler2, shadowUv).a * cloudStrength * 0.46;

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
    float iceSheen = (h8 * h2 * ndoth) * iceMask * 0.07 * sunVis;

    // 对高明度浅色贴图适度收敛昼面漫反射峰值，保护大陆纹理/海岸线/晶面色相不洗白
    // planet_namek 专属 seed = 1.0（见 SpecialPlanetRenderer.shaderSeedForPlanet）
    bool isNamek = (shatter > 0.001 && abs(ShatterParams.z - 1.0) < 0.35);
    float peakLum = max(rawAlbedo.r, max(rawAlbedo.g, rawAlbedo.b));
    float dayAlbedoScale = mix(0.86, 0.62, smoothstep(0.60, 0.92, peakLum));
    if (isNamek) {
        // 龙珠 Z 经典那美克星：滤除贴图预烘焙的亮黄绿裂网，重塑深碧蓝翡翠海洋 + 翠绿大陆强烈冷暖底色
        float oceanHint = smoothstep(0.08, 0.38, rawAlbedo.b - rawAlbedo.r * 0.55);
        float bakedYellow = smoothstep(0.46, 0.78, rawAlbedo.r);
        vec3 deepOcean = vec3(0.05, 0.42, 0.46);
        vec3 lushLand = vec3(0.11, 0.52, 0.26);
        vec3 cleanNamek = mix(lushLand, deepOcean, clamp(oceanHint * 0.85 + 0.35 * (1.0 - bakedYellow), 0.0, 1.0));
        float texDetail = 0.78 + 0.34 * clamp(rawAlbedo.g * 0.85 - rawAlbedo.r * 0.25, 0.0, 1.0);
        shadedAlbedo = cleanNamek * texDetail * (1.0 - cloudShadow * 0.75);
        dayAlbedoScale = 0.96;
    }

    vec3 cloudColor = mix(vec3(1.0, 0.56, 0.32), cloudTex.rgb * 0.82, smoothstep(-0.05, 0.26, ndotl));
    vec3 dayComposite = mix(shadedAlbedo * dayAlbedoScale, cloudColor, cloud * (isNamek ? 0.38 : 0.78));
    vec3 litSurface = dayComposite * (0.015 + 0.985 * dayLight)
                    + vec3(1.0, 0.93, 0.80) * oceanSpec * (isNamek ? 0.14 : 0.42)
                    + vec3(0.80, 0.93, 1.00) * iceSheen;

    vec3 terminator = exp(-(ndotl * ndotl) / 0.009) * mix(AtmoColor.rgb, vec3(1.0, 0.36, 0.11), 0.68) * (0.28 * AtmoColor.a);

    float nightMask = smoothstep(0.03, -0.20, ndotl) * (1.0 - cloud * 0.72);
    vec3 nightLights = isNamek ? vec3(0.0) : (texture(Sampler1, vUv).rgb * nightMask * 1.15);

    float oneMinusV = max(1.0 - ndotv, 0.0);
    float omv2 = oneMinusV * oneMinusV;
    float fresnel = (omv2 * oneMinusV * sqrt(oneMinusV)) * smoothstep(-0.26, 0.36, ndotl) * AtmoColor.a;
    vec3 atmoRim = (isNamek ? vec3(0.16, 0.88, 0.74) : AtmoColor.rgb) * fresnel * 0.58;
    vec3 aerialTint = (isNamek ? vec3(0.12, 0.62, 0.54) : AtmoColor.rgb) * (0.025 * dayMask * AtmoColor.a);

    finalRgb = litSurface + terminator + nightLights + atmoRim + aerialTint;

    // 破碎星球程序化多频构造裂纹与内核心自发光
    if (isNamek) {
        // === 龙珠 Z 濒临爆裂那美克星专属：大片完好深翠海陆 + 1-3 道狰狞宽大撕裂主断层 & 熔火创口 ===
        float sTime = ShatterParams.y;
        // 以世界法线锚定一对对称撕裂创口，保证任意航向接近都正对经典大裂谷奇观
        vec3 pDir = N;
        vec3 warpN = vec3(
            sin(pDir.y * 6.5 + pDir.z * 4.2) + 0.45 * sin(pDir.z * 13.0 - pDir.x * 11.0),
            sin(pDir.z * 5.8 - pDir.x * 5.1) + 0.45 * sin(pDir.x * 14.0 + pDir.y * 12.0),
            sin(pDir.x * 6.2 + pDir.y * 4.7) + 0.45 * sin(pDir.y * 12.5 - pDir.z * 10.5)
        );
        vec3 wp = pDir + warpN * 0.14;

        // 3 道大尺度锯齿撕裂主断层（仅低频平面交线，告别细密蜂窝网格！）
        float fMain = abs(dot(wp, normalize(vec3(0.18, 0.94, 0.28))));
        float fCross = abs(dot(wp, normalize(vec3(-0.78, 0.22, -0.58))));
        float fDiag = abs(dot(wp, normalize(vec3(0.56, -0.52, -0.64))));

        // 主熔火创口（双侧对称，确保远近视角均有极具压迫感的爆裂口）
        vec3 woundA = normalize(vec3(0.66, 0.16, -0.73));
        vec3 woundB = normalize(vec3(-0.64, -0.18, 0.74));
        float wDistA = length(wp - woundA * dot(wp, woundA)) + (dot(wp, woundA) < 0.0 ? 2.0 : 0.0);
        float wDistB = length(wp - woundB * dot(wp, woundB)) + (dot(wp, woundB) < 0.0 ? 2.0 : 0.0);
        float woundDist = min(wDistA, wDistB);

        // 只在靠近主创口半球的区段把主断层拉宽成巨大狰狞峡谷
        float activeSpan = smoothstep(0.05, 0.85, max(dot(pDir, woundA), dot(pDir, woundB)));
        float riftMainWidth = mix(0.025, 0.115, activeSpan);
        float riftMain = 1.0 - smoothstep(0.0, riftMainWidth, fMain);
        float riftCross = (1.0 - smoothstep(0.0, 0.068 * activeSpan + 0.014, fCross)) * smoothstep(0.10, 0.72, activeSpan);
        float riftDiag = (1.0 - smoothstep(0.0, 0.044 * activeSpan + 0.010, fDiag)) * smoothstep(0.20, 0.80, activeSpan);
        float woundOpen = 1.0 - smoothstep(0.04, 0.24, woundDist);

        float canyonField = clamp(max(max(riftMain, riftCross * 0.92), max(riftDiag * 0.82, woundOpen)), 0.0, 1.0);
        // 焦黑烧灼断崖边缘（与翠绿海陆形成震撼冷暖撕裂对比！）
        float scorchRim = 1.0 - smoothstep(riftMainWidth * 0.75, riftMainWidth * 2.55, fMain);
        scorchRim = max(scorchRim, (1.0 - smoothstep(0.06, 0.17, fCross)) * smoothstep(0.12, 0.72, activeSpan));
        scorchRim = max(scorchRim, 1.0 - smoothstep(0.18, 0.42, woundDist));

        // 暗面保留饱满海陆轮廓 + 焦黑裂缘
        finalRgb = mix(finalRgb, finalRgb * vec3(0.24, 0.14, 0.12) + vec3(0.05, 0.015, 0.01), scorchRim * 0.92);

        // 经典龙珠垂死那美克星熔火色阶：焦黑 -> 暗红岩浆 -> 炽烈橙火 -> 细线金白核心
        float lavaBoil = 0.76 + 0.24 * sin(sTime * 3.4 + pDir.x * 16.0 - pDir.y * 12.0 + pDir.z * 14.0);
        vec3 deepCrimson = vec3(0.56, 0.05, 0.02);
        vec3 blazingOrange = vec3(1.00, 0.34, 0.04);
        vec3 hotGoldCore = vec3(1.00, 0.86, 0.40);

        vec3 magmaCol = mix(deepCrimson, blazingOrange, smoothstep(0.18, 0.62, canyonField));
        magmaCol = mix(magmaCol, hotGoldCore, smoothstep(0.76, 0.97, canyonField) * (0.72 + 0.28 * lavaBoil));
        float fissureIntensity = mix(1.08, 0.92, smoothstep(-0.15, 0.45, ndotl)) * (0.85 + 0.18 * lavaBoil);

        // 仅在创口周边轻微溢散炽橙火光
        float haloSpill = (1.0 - smoothstep(0.16, 0.56, woundDist)) * 0.32 + scorchRim * 0.14;
        finalRgb += vec3(0.95, 0.26, 0.04) * haloSpill * (0.75 + 0.25 * lavaBoil);
        finalRgb = mix(finalRgb, magmaCol * fissureIntensity, smoothstep(0.08, 0.55, canyonField));
    } else if (shatter > 0.001) {
        float sTime = ShatterParams.y;
        float seed = ShatterParams.z;
        float scale = max(ShatterParams.w, 1.8);

        vec3 lDir = vLocalDir / max(length(vLocalDir), 0.0001);
        vec3 warp = vec3(
            sin(lDir.y * 5.3 + lDir.z * 3.1 + seed * 1.9),
            sin(lDir.z * 4.7 - lDir.x * 3.8 + seed * 2.7),
            sin(lDir.x * 5.1 + lDir.y * 2.9 - seed * 1.3)
        ) * (0.16 + 0.14 * shatter);

        vec2 vor = voronoiEdgeAndCell(lDir * scale + warp + vec3(seed * 3.1));
        float majorEdge = vor.x;
        float cellId = vor.y;
        float microEdge = ridgeFracture(lDir * (scale * 2.4) + warp * 2.1 + vec3(seed * 5.3));

        float riftWidth = mix(0.042, 0.175, shatter);
        float microWidth = mix(0.036, 0.095, shatter);

        float coreExpose = 1.0 - smoothstep(0.0, riftWidth * 0.52, majorEdge);
        float majorRim = 1.0 - smoothstep(riftWidth * 0.20, riftWidth * 1.35, majorEdge);
        float microVein = (1.0 - smoothstep(0.0, microWidth, microEdge)) * smoothstep(0.0, 0.55, shatter);

        float magPulse = 0.74 + 0.26 * sin(sTime * 2.35 + cellId * 12.56 + lDir.x * 4.0);
        float coreBoil = 0.78 + 0.22 * sin(sTime * 4.1 + lDir.y * 14.0 + lDir.z * 11.0 + seed);

        // 裂纹边缘微焦暗化（立体峡谷台阶 AO）
        float crustAo = mix(1.0, 0.30, smoothstep(riftWidth * 1.85, riftWidth * 0.45, majorEdge));
        // 板块微倾错落明暗差，强化碎片拼接感
        float plateShade = mix(0.76, 1.08, cellId);
        finalRgb = finalRgb * mix(1.0, plateShade, shatter * 0.80) * crustAo;

        // 特定破碎星球二次矿脉色彩（氪星：背阳焦黑玄武岩+翠绿氪石晶脉，过渡带余烬暗红灼烧，向阳面炽烈熔融剥蚀）
        bool isKrypton = (abs(seed - 2.0) < 0.35);
        vec3 baseCoreTint = CoreColor;
        vec3 secondaryVeinColor = CoreColor;
        float raoPull = 0.0;
        if (isKrypton) {
            vec3 raoDir = normalize(vec3(0.8468, 0.0991, -0.5225));
            float sunward = dot(N, raoDir);
            raoPull = smoothstep(-0.15, 0.78, sunward);

            // 高频焦炭灰烬与龟裂余烬噪声，让氪星向阳面呈现真实分层烧灼质感（告别平滑色块）
            float charA = abs(sin(lDir.x * 17.3 + lDir.y * 13.7 + sin(lDir.z * 19.1 + sTime * 0.15)));
            float charB = abs(cos(lDir.y * 23.1 - lDir.z * 15.9 + sin(lDir.x * 21.3)));
            float emberNoise = clamp((charA * 0.58 + charB * 0.42), 0.0, 1.0);
            float blisterCrack = 1.0 - smoothstep(0.08, 0.36, emberNoise);

            // 三层潮汐灼烧分区：
            // 1) 远端背阳侧 (sunward < -0.15)：深焦黑玄武岩壳 + 鲜明翠绿氪石晶脉
            // 2) 过渡灼烧带 (-0.15 .. 0.35)：烧焦裂炭 -> 暗红余烬烤炽（陆壳自身渗出暗红煤火）
            // 3) 近拉奥剥蚀面 (sunward > 0.35)：炽烈橙红熔融地表 + 白热撕裂边缘（柔和压缩不爆白）
            float emberBand = smoothstep(-0.18, 0.28, sunward);
            float ablateZone = smoothstep(0.30, 0.85, sunward);

            vec3 coldBasalt = finalRgb * vec3(0.42, 0.40, 0.46);
            vec3 charredCoal = mix(vec3(0.09, 0.04, 0.03), vec3(0.62, 0.11, 0.03), blisterCrack * (0.65 + 0.35 * coreBoil));
            vec3 moltenAblated = mix(vec3(0.76, 0.16, 0.03), vec3(1.00, 0.56, 0.14), clamp(emberNoise * 0.85 + 0.15 * coreBoil, 0.0, 1.0));

            finalRgb = mix(coldBasalt, charredCoal, emberBand * 0.88);
            finalRgb = mix(finalRgb, moltenAblated, ablateZone * (0.58 + 0.26 * blisterCrack));

            secondaryVeinColor = mix(vec3(0.14, 0.98, 0.44), vec3(1.00, 0.34, 0.05), smoothstep(-0.02, 0.52, sunward));
            baseCoreTint = mix(CoreColor, vec3(1.00, 0.28, 0.04), raoPull * 0.62);
        }

        // 夜面保持 1.0x 震撼炽热发光；昼面压低至 0.38x 杜绝与太阳漫反射叠加过曝发白
        float shatterDayAtten = mix(1.00, 0.38, smoothstep(-0.10, 0.40, ndotl));
        if (isKrypton) {
            shatterDayAtten = max(shatterDayAtten, raoPull * 0.76);
        }
        vec3 hotCore = mix(baseCoreTint, vec3(1.0, 0.90, 0.64), 0.32);
        vec3 coreEmission = mix(baseCoreTint, hotCore, clamp(coreBoil * 0.66, 0.0, 1.0)) * ((0.84 + 0.30 * shatter + 0.22 * raoPull) * shatterDayAtten);
        vec3 rimEmission = mix(baseCoreTint * 0.86, hotCore, 0.18) * (majorRim * (0.44 + 0.42 * shatter + 0.28 * raoPull) * magPulse * shatterDayAtten);
        vec3 microEmission = secondaryVeinColor * (microVein * (0.36 + 0.44 * shatter) * magPulse * (isKrypton ? mix(0.95, 0.72, raoPull) : shatterDayAtten));

        float tidalExpose = coreExpose * (0.76 + 0.20 * shatter + 0.20 * raoPull);
        finalRgb = mix(finalRgb + rimEmission + microEmission, max(finalRgb * 0.24, coreEmission), clamp(tidalExpose, 0.0, 1.0));
        if (isKrypton) {
            // 向阳被拉奥撕噬的边缘叠加浓烈橙红烟火裹边（柔和压缩不爆白）
            float scorchRim = pow(max(1.0 - ndotv, 0.0), 1.65) * smoothstep(-0.02, 0.72, raoPull);
            finalRgb += vec3(1.00, 0.32, 0.05) * (scorchRim * 0.64 * (0.85 + 0.15 * coreBoil));
        }
    }

    // 柔和肩部色调压缩：暗面/海面/裂纹 1:1 保留，高亮区平滑滚降防爆白（保护 HDR Bloom 后色彩饱满度）
    finalRgb = finalRgb / (vec3(1.0) + max(finalRgb - vec3(0.42), vec3(0.0)) * 0.78);
    fragColor = vec4(clamp(finalRgb, 0.0, 0.95), alphaFade) * vColor * ColorModulator;
}
