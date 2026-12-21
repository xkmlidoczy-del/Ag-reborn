#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

uniform vec4 ColorModulator;
uniform vec3 SuitLightDir;
uniform vec4 SuitEnvLight;
uniform vec4 SuitRimColor;
uniform vec4 SuitTimerAlert;
uniform vec4 SuitChestPos;
uniform vec4 SuitSkillLight;
uniform vec4 SuitSkillColor;

in vec2 vUv;
in vec4 vColor;
in vec3 vViewPos;
in vec3 vViewNormal;

out vec4 fragColor;

// 电影级 AgX 高动态高光去饱和色调映射（防止强烈复眼、计时器、金属高光与光线反弹受光出现廉价的 RGB 通道硬截断）
vec3 agxTonemap(vec3 hdr) {
    const mat3 agxIn = mat3(
        0.84247906, 0.04232824, 0.04237565,
        0.07843360, 0.87846864, 0.07843360,
        0.07922375, 0.07916613, 0.87914297
    );
    const mat3 agxOut = mat3(
        1.19687900, -0.05289685, -0.05297163,
       -0.09802088,  1.15190313, -0.09804345,
       -0.09902974, -0.09896118,  1.15107367
    );
    vec3 v = max(agxIn * max(hdr, vec3(0.0)), vec3(1.0e-6));
    v = clamp((log2(v) + 12.47393) / 16.5, 0.0, 1.0);
    vec3 x2 = v * v;
    vec3 x4 = x2 * x2;
    v = 15.5 * x4 * x2 - 40.14 * x4 * v + 31.96 * x4 - 6.868 * x2 * v + 0.4298 * x2 + 0.1191 * v - 0.00232;
    vec3 lin = max(agxOut * v, vec3(0.0));
    return clamp(pow(lin, vec3(1.0 / 2.2)), 0.0, 1.0);
}

void main() {
    vec4 baseSample = texture(Sampler0, vUv);
    if (baseSample.a < 0.12) {
        discard;
    }

    // Sampler1 四通道特摄材质: R=Metallic, G=Smoothness, B=RimWeight, A=Emissive
    vec4 pbrSample = texture(Sampler1, vUv);
    float metallic = pbrSample.r;
    float smoothness = pbrSample.g;
    float rimWeight = pbrSample.b;
    float emissive = pbrSample.a;

    vec3 N = vViewNormal / max(length(vViewNormal), 0.0001);
    vec3 V = -vViewPos / max(length(vViewPos), 0.0001);
    if (dot(N, V) < 0.0) {
        N = -N;
    }

    // 尺度不变屏幕空间微浮雕凹凸 + 复眼/水晶蜂窝钻石内切面折射微法线
    float lum = dot(baseSample.rgb, vec3(0.30, 0.59, 0.11));
    float prismFacet = (emissive > 0.25)
            ? (0.052 * cos((vUv.x + vUv.y) * 410.0) * cos((vUv.x - vUv.y) * 410.0))
            : 0.0;
    float microHeight = lum * 0.36 + smoothness * 0.34 + metallic * 0.26 + prismFacet;

    vec3 dPdx = dFdx(vViewPos);
    vec3 dPdy = dFdy(vViewPos);
    float lenX = length(dPdx);
    float lenY = length(dPdy);
    if (lenX > 1.0e-6 && lenY > 1.0e-6) {
        vec3 Tx = dPdx / lenX;
        vec3 Ty = dPdy / lenY;
        vec3 r1 = cross(Ty, N);
        vec3 r2 = cross(N, Tx);
        float det = dot(Tx, r1);
        if (abs(det) > 1.0e-3) {
            float gx = clamp(dFdx(microHeight), -0.26, 0.26);
            float gy = clamp(dFdy(microHeight), -0.26, 0.26);
            vec3 surfGrad = (gx * r1 + gy * r2) / det;
            float bumpStrength = mix(0.22, 0.42, metallic) * (1.0 - emissive * 0.40);
            vec3 bumpedN = N - bumpStrength * surfGrad;
            N = bumpedN / max(length(bumpedN), 0.0001);
        }
    }

    vec3 L = SuitLightDir / max(length(SuitLightDir), 0.0001);

    float skyBright = SuitEnvLight.x;
    float blockBright = SuitEnvLight.y;
    float spaceFactor = SuitEnvLight.z;
    float itemStudioBoost = SuitEnvLight.w * 0.96;
    // 光之巨人自带微弱内源神圣保底亮度（暗夜与怪兽墓场中银色面罩与花纹依然立体不发黑）
    float innerSheen = SuitSkillColor.a;
    float envLevel = clamp(max(max(max(skyBright, blockBright), spaceFactor * 0.90), max(itemStudioBoost, 0.22 + innerSheen * 0.35)), 0.20, 1.15);

    // 转换至线性 HDR 光照空间（消除 sRGB 直接乘算造成的灰暗脏阴影）
    vec3 srgbAlbedo = baseSample.rgb * vColor.rgb;
    vec3 linAlbedo = pow(max(srgbAlbedo, vec3(0.0001)), vec3(2.2));
    vec3 linRimCol = pow(max(SuitRimColor.rgb, vec3(0.0001)), vec3(2.2));
    vec3 linSkillCol = pow(max(SuitSkillColor.rgb, vec3(0.0001)), vec3(2.2));

    // 1. 圆谷摄影棚高反差柔化皮套漫反射 + 半球天光冷暖对冲补光（结合伪曲面顶点法线自然消隐方块棱角）
    float ndotl = dot(N, L);
    float wrapDiff = pow(clamp(ndotl * 0.74 + 0.26, 0.0, 1.0), 1.28);
    vec3 skyTint = mix(vec3(0.16, 0.19, 0.26), vec3(0.26, 0.28, 0.34), N.y * 0.5 + 0.5);
    vec3 diffuseTerm = linAlbedo * (1.0 - metallic * 0.34) * (skyTint + 1.32 * wrapDiff) * envLevel;

    // 2. 双瓣丝缎银粉乳胶 + 玻璃钢头雕/黄金胸甲各向同性高光
    vec3 H = (L + V) / max(length(L + V), 0.0001);
    float ndoth = max(dot(N, H), 0.0001);
    float ndotv = clamp(dot(N, V), 0.0, 1.0);
    float tightExp = 18.0 + 128.0 * (smoothness * smoothness);
    float satinExp = 7.0 + 18.0 * smoothness;
    float specGate = smoothstep(-0.18, 0.22, ndotl);
    float specTight = pow(ndoth, tightExp) * specGate;
    float specSatin = pow(ndoth, satinExp) * (0.18 + 0.36 * metallic) * specGate;
    vec3 metalTint = mix(vec3(0.96, 0.98, 1.0), linAlbedo * 1.45, 0.78);
    vec3 f0 = mix(vec3(0.055), metalTint * 0.85, metallic);
    vec3 specTerm = f0 * (specTight * (0.45 + 1.45 * smoothness) + specSatin) * envLevel;

    // 3. 双层特摄逆光菲涅尔光子包边 + 皮下光子微透射（Subsurface Photonic Body Sheen，大幅柔化模型方块感！）
    float fresnelBroad = pow(max(1.0 - ndotv, 0.0001), 2.15) * rimWeight;
    float fresnelRazor = pow(max(1.0 - ndotv, 0.0001), 5.20) * rimWeight;
    float rimWrap = 0.52 + 0.48 * smoothstep(-0.50, 0.50, ndotl);
    vec3 rimTerm = linRimCol * (fresnelBroad * 0.85 + fresnelRazor * 1.65) * rimWrap * SuitRimColor.a * (0.45 + 0.65 * envLevel);
    vec3 innerBodyGlow = mix(linAlbedo, linSkillCol, 0.45) * (innerSheen * (0.14 + 0.42 * fresnelBroad));

    vec3 litHdr = diffuseTerm + specTerm + rimTerm + innerBodyGlow;

    // 4. 3D 实时必杀光线 / 导引光轨 / 光剑 / 护盾胶囊反弹受光（照亮银色面罩、胸甲与双臂！）
    float skillIntensity = SuitSkillLight.w;
    if (skillIntensity > 0.01) {
        vec3 toSkill = SuitSkillLight.xyz - vViewPos;
        float dist = max(length(toSkill), 0.08);
        vec3 Ls = toSkill / dist;
        float atten = 1.0 / (1.0 + 0.65 * dist + 0.38 * dist * dist);
        float sDiff = clamp(dot(N, Ls) * 0.65 + 0.35, 0.0, 1.0);
        vec3 Hs = (Ls + V) / max(length(Ls + V), 0.0001);
        float sSpec = pow(max(dot(N, Hs), 0.0001), 16.0 + 48.0 * smoothness) * (0.25 + 0.85 * metallic);
        litHdr += linSkillCol * ((linAlbedo * 0.85 + vec3(0.35)) * sDiff + sSpec * 1.45) * (skillIntensity * atten * 2.4);
    }

    // 5. 彩色计时器常驻天青微光 + 红灯危机急促闪烁映红银色胸甲
    bool isTimerBone = (vColor.a < 0.75);
    float redAlert = SuitTimerAlert.a;
    vec3 linTimerCol = (redAlert > 0.01)
            ? pow(max(SuitTimerAlert.rgb, vec3(0.001)), vec3(2.2))
            : vec3(0.08, 0.72, 1.00);
    float distToTimer = length(vViewPos - SuitChestPos.xyz);
    float timerSpillR = max(SuitChestPos.w, 0.06);
    if (!isTimerBone && distToTimer < timerSpillR) {
        float spill = pow(max(1.0 - distToTimer / timerSpillR, 0.0001), 2.2);
        float spillPower = (redAlert > 0.01) ? (0.45 + 0.85 * redAlert) : 0.22;
        litHdr += linTimerCol * (spill * spillPower * (0.35 + 0.55 * metallic));
    }

    vec3 emLin = linAlbedo;
    if (isTimerBone && redAlert > 0.01 && emissive > 0.15) {
        emLin = mix(emLin, linTimerCol, 0.94);
        emissive = emissive * (0.50 + 0.75 * redAlert);
    }

    if (ColorModulator.a < 0.5) {
        // V17.1 GL_RGBA16F 泛光提取分支：严格阈值化提取复眼/光束灯/彩色计时器核心发光器官（emissive > 0.58），防止金色/银色皮套本体过曝泛白！
        float pureOrganEm = smoothstep(0.58, 0.94, emissive);
        vec3 eyeTimerBloom = emLin * (pureOrganEm * 1.75) + vec3(0.24) * pow(pureOrganEm, 2.4);
        vec3 contourBloom = linRimCol * (fresnelRazor * 0.34 + fresnelBroad * innerSheen * 0.24) * SuitRimColor.a;
        fragColor = vec4((eyeTimerBloom + contourBloom) * ColorModulator.rgb, 1.0);
        return;
    }

    // 6. HDR 钻石复眼与水晶计时器过曝内核 -> AgX 电影级胶片色调映射输出
    vec3 emHdr = emLin * (2.15 + 1.85 * emissive) + vec3(0.45) * pow(max(emissive, 0.0001), 2.6);
    vec3 combinedHdr = mix(litHdr, litHdr * 0.30 + emHdr, emissive);

    vec3 displaySrgb = agxTonemap(combinedHdr);
    fragColor = vec4(displaySrgb, 1.0) * ColorModulator;
}
