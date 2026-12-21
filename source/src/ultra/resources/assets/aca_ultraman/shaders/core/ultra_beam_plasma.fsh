#version 150

uniform vec4 ColorModulator;
uniform vec4 BeamCoreColor;
uniform vec4 BeamOuterColor;
uniform vec4 BeamParams;

in vec2 vUv;
in vec4 vColor;
in float vCenterNess;

out vec4 fragColor;

// 电影级 AgX 高动态高光去饱和色调映射：确保光线中心炽白过曝、外缘保持浓郁高饱和等离子色相，绝无廉价 RGB 硬截断！
vec3 agxBeamTonemap(vec3 hdr) {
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

float uHash21(vec2 p) {
    vec2 q = fract(p * vec2(127.1, 311.7));
    q += dot(q, q + 34.23);
    return fract(q.x * q.y);
}

float uValNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = uHash21(i);
    float b = uHash21(i + vec2(1.0, 0.0));
    float c = uHash21(i + vec2(0.0, 1.0));
    float d = uHash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float uFbm(vec2 p) {
    float s = 0.55 * uValNoise(p);
    s += 0.30 * uValNoise(p * 2.13 + vec2(3.7, 1.9));
    s += 0.15 * uValNoise(p * 4.31 + vec2(7.1, 5.3));
    return s;
}

vec3 uSpectrum(float ph) {
    return 0.52 + 0.48 * cos(6.2831853 * (ph + vec3(0.0, 0.33, 0.67)));
}

void main() {
    float t = BeamParams.x;
    int style = int(BeamParams.y + 0.5);
    int mode = int(BeamParams.z + 0.5);
    float beamLen = max(BeamParams.w, 0.5);

    vec3 coreCol = pow(max(BeamCoreColor.rgb, vec3(0.001)), vec3(2.2));
    vec3 outerCol = pow(max(BeamOuterColor.rgb, vec3(0.001)), vec3(2.2));

    // ==================== Mode 4: 十字手刀交汇处 3D 球面高密聚能等离子炮口球 ====================
    if (mode == 4) {
        float cn = clamp(vCenterNess, 0.0, 1.0);
        float turb = uFbm(vec2(vUv.x * 6.0 - t * 9.0, vUv.y * 6.0 + t * 7.0));
        float coreSphere = pow(max(cn, 0.0001), 2.2) * (0.95 + 0.35 * turb);
        float coronaShell = pow(max(cn, 0.0001), 0.72) * (0.75 + 0.55 * turb);
        vec3 hue = (style == 2) ? mix(outerCol, pow(uSpectrum(vUv.y - t * 2.2), vec3(2.2)), 0.72) : outerCol;
        float alpha = clamp((coronaShell * 0.85 + coreSphere) * vColor.a, 0.0, 1.0);
        if (alpha < 0.01) {
            discard;
        }
        vec3 hdr = hue * (coronaShell * 2.4) + coreCol * (coreSphere * 4.6);
        fragColor = vec4(agxBeamTonemap(hdr), alpha) * ColorModulator;
        return;
    }

    // ==================== Mode 2: 手刀起手扩散能量冲击环 & 命中/对波激波环 ====================
    if (mode == 2) {
        vec2 p = vUv * 2.0 - 1.0;
        float r = length(p);
        if (r > 1.02) {
            discard;
        }
        float ang = atan(p.y, p.x);
        float wobble = (uValNoise(vec2(ang * 4.2, t * 15.0)) - 0.5) * 0.06;
        float mainRing = exp(-abs(r - (0.82 + wobble)) * 28.0);
        float subRing = exp(-abs(r - (0.50 - wobble * 0.7)) * 22.0) * 0.75;
        float innerHalo = exp(-abs(r - 0.24) * 18.0) * 0.55;
        float arcTicks = 0.65 + 0.65 * max(0.0, cos(ang * 8.0 + t * 18.0));
        float centerGlow = exp(-r * 4.8) * 0.45;

        vec3 ringTint = (style == 2)
                ? mix(outerCol, pow(uSpectrum(ang * 0.16 - t * 1.8), vec3(2.2)), 0.75)
                : outerCol;

        float energy = (mainRing * 1.45 + subRing * arcTicks + innerHalo + centerGlow) * vColor.a;
        if (energy < 0.01) {
            discard;
        }
        vec3 hdr = ringTint * (energy * 2.6) + coreCol * pow(max(mainRing, 0.0001), 1.6) * vColor.a * 4.2;
        fragColor = vec4(agxBeamTonemap(hdr), clamp(energy, 0.0, 1.0)) * ColorModulator;
        return;
    }

    // ==================== Mode 3: 圆谷微缩摄影棚翻滚汽油火球 + 黑灰浓烟外缘 ====================
    if (mode == 3) {
        vec2 p = vUv * 2.0 - 1.0;
        float r = length(p);
        float seed = vColor.r * 10.0;
        float cooling = vColor.g;

        float turb1 = uFbm(p * 3.3 + vec2(seed, -t * 2.7));
        float turb2 = uFbm(p * 6.8 - vec2(t * 1.5, seed * 1.7));
        float effR = r + (turb1 - 0.5) * 0.52 + (turb2 - 0.5) * 0.22;

        float alpha = smoothstep(0.98, 0.56, effR) * vColor.a;
        if (alpha < 0.015) {
            discard;
        }

        float heat = clamp(1.25 - effR * 1.10 - cooling * 0.66 + (turb1 - 0.5) * 0.46, 0.0, 1.0);
        vec3 smokeCol = vec3(0.085, 0.080, 0.100);
        vec3 crimsonCol = vec3(0.84, 0.13, 0.03);
        vec3 orangeCol = vec3(1.00, 0.48, 0.08);
        vec3 whiteHotCol = vec3(1.00, 0.97, 0.80);

        vec3 fCol = mix(smokeCol, crimsonCol, smoothstep(0.06, 0.36, heat));
        fCol = mix(fCol, orangeCol, smoothstep(0.34, 0.68, heat));
        fCol = mix(fCol, whiteHotCol, smoothstep(0.66, 0.94, heat));

        float beamVein = smoothstep(0.76, 0.95, turb2) * (1.0 - cooling) * 0.55;
        fCol += BeamOuterColor.rgb * beamVein;

        fragColor = vec4(clamp(fCol, 0.0, 1.0), clamp(alpha, 0.0, 1.0)) * ColorModulator;
        return;
    }

    float zAxial = vUv.x;
    float thetaNorm = vUv.y;
    float endTaper = smoothstep(0.0, 0.28, zAxial) * (0.68 + 0.32 * smoothstep(beamLen, max(0.4, beamLen - 0.85), zAxial));

    // ==================== Mode 1: 360° 无缝螺旋缠绕 24Hz 跃迁分形闪电电弧 ====================
    if (mode == 1) {
        float totalCore = 0.0;
        float totalGlow = 0.0;
        float snap24 = floor(t * 24.0);
        float snap32 = floor(t * 32.0);

        for (int k = 0; k < 4; k++) {
            float fk = float(k);
            float dirSign = ((k & 1) == 1) ? -1.30 : 1.05;
            float spiral = thetaNorm - (zAxial * 0.24 * dirSign - t * (2.8 + fk * 0.62) + fk * 0.25);

            float jag1 = uValNoise(vec2(zAxial * 5.2 + snap24 * 1.73, fk * 13.7)) - 0.5;
            float jag2 = uValNoise(vec2(zAxial * 15.8 - snap32 * 2.19, fk * 7.3)) - 0.5;
            float jagOffset = jag1 * 0.25 + jag2 * 0.12;

            float dTheta = abs(fract(spiral + jagOffset + 0.5) - 0.5);
            float gate = smoothstep(0.20, 0.55, uValNoise(vec2(zAxial * 1.45 - t * 9.2, fk * 19.1)));

            totalCore += exp(-dTheta * 68.0) * gate;
            totalGlow += exp(-dTheta * 15.0) * 0.52 * gate;
        }

        float rimBoost = 0.50 + 0.78 * vCenterNess;
        vec3 arcHue = (style == 2) ? mix(outerCol, pow(uSpectrum(zAxial * 0.24 - t * 2.4), vec3(2.2)), 0.78) : outerCol;
        float alpha = clamp((totalCore * 1.35 + totalGlow) * rimBoost * endTaper * vColor.a, 0.0, 1.0);
        if (alpha < 0.012) {
            discard;
        }
        vec3 hdr = (arcHue * (totalGlow * 2.8) + coreCol * (totalCore * 5.2)) * rimBoost;
        fragColor = vec4(agxBeamTonemap(hdr), alpha) * ColorModulator;
        return;
    }

    // ==================== Mode 0: 五大必杀专属 3D 域扭曲体积等离子流体主束（AgX HDR） ====================
    float circCoord = sin(thetaNorm * 6.2831853) * 2.3;
    float warp0 = uFbm(vec2(zAxial * 1.55 - t * 15.0, circCoord));
    float flow = uFbm(vec2(zAxial * 2.25 - t * 18.5 + warp0 * 0.85, circCoord + sin(zAxial * 0.9 - t * 8.0) * 0.7));

    vec3 sheathHue = outerCol;
    float machBase = pow(max(0.5 + 0.5 * cos(zAxial * 3.4 - t * 21.0), 0.0001), 2.4) * 0.35;
    float fluidMod = 0.85 + 0.48 * flow + machBase;
    float coreSharp = 2.35;

    if (style == 1) {
        // CROSS_PLUS (梦比姆/泽斯蒂姆/斯派利敖/欧布圣剑)：超音速马赫钻石激波结 + 双螺旋能量带
        float mach = pow(max(0.5 + 0.5 * cos(zAxial * 4.1 - t * 24.0), 0.0001), 2.2);
        float dHelix1 = abs(fract(thetaNorm - (zAxial * 0.30 - t * 3.5) + 0.5) - 0.5);
        float dHelix2 = abs(fract(thetaNorm + (zAxial * 0.30 - t * 3.5) + 0.5) - 0.5);
        float helix = exp(-dHelix1 * 20.0) + exp(-dHelix2 * 20.0);
        fluidMod = fluidMod * (0.76 + 0.88 * mach) + helix * 0.62;
    } else if (style == 2) {
        // BEAM_T (泰罗斯特利姆/爆炎)：流动七彩光谱虹霓折射等离子体
        sheathHue = mix(outerCol, pow(uSpectrum(zAxial * 0.25 - t * 2.6 + flow * 0.52 + circCoord * 0.12), vec3(2.2)), 0.82);
        fluidMod = 0.92 + 0.58 * flow;
    } else if (style == 3) {
        // FOREHEAD (赛文艾梅利姆/空中型兰帕尔特)：高相干翠绿/冰蓝激光束 + 高频行进脉冲环
        coreSharp = 4.2;
        float pulseRings = smoothstep(0.48, 0.98, cos(zAxial * 5.6 - t * 32.0));
        fluidMod = 0.72 + 0.35 * flow + pulseRings * 1.55;
    } else if (style == 4) {
        // DUAL_HAND (盖亚量子/光子流线/究极神盾/德尔塔天爪/迪拉休姆)：双域扭曲沸腾熔融光子洪流
        float warpFlow = uFbm(vec2(zAxial * 2.5 - t * 20.5 + flow * 1.55, circCoord * 1.35 - flow * 1.3));
        coreSharp = 1.75;
        fluidMod = 0.82 + 0.95 * warpFlow;
    }

    float cn = clamp(vCenterNess, 0.0, 1.0);
    float hotCore = pow(max(cn, 0.0001), coreSharp) * (0.92 + 0.28 * flow);
    float plasmaSheath = pow(max(cn, 0.0001), 0.78) * fluidMod;

    float alpha = clamp((plasmaSheath * 0.90 + hotCore * 0.98) * endTaper * vColor.a, 0.0, 1.0);
    if (alpha < 0.01) {
        discard;
    }
    vec3 hdr = sheathHue * (plasmaSheath * 2.45) + coreCol * (hotCore * 4.85);
    fragColor = vec4(agxBeamTonemap(hdr), alpha) * ColorModulator;
}
