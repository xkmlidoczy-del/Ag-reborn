#version 150

uniform vec4 ColorModulator;
uniform vec4 SkyAtmoParams;
uniform vec3 BaseSkyColor;
uniform vec3 HorizonColor;
uniform vec3 SunDir;

in vec3 vWorldDir;
in vec4 vColor;

out vec4 fragColor;

// 连续 C^infinity 三维旋轮体星云场（Gyroid Nebula FBM）：无网格方块伪影，高速平滑
float gyroidNebula(vec3 p) {
    float g1 = dot(sin(p), cos(p.yzx));
    p = p * 2.07 + vec3(1.7, 3.1, 2.3);
    float g2 = dot(sin(p), cos(p.yzx));
    p = p * 2.03 + vec3(2.9, 1.3, 4.1);
    float g3 = dot(sin(p), cos(p.yzx));
    return clamp(0.5 + 0.21 * g1 + 0.11 * g2 + 0.055 * g3, 0.0, 1.0);
}

void main() {
    vec3 d = normalize(vWorldDir);
    float spaceFactor = clamp(SkyAtmoParams.x, 0.0, 1.0);
    float timeSec = SkyAtmoParams.y;
    float theme = SkyAtmoParams.z;
    vec3 L = normalize(SunDir);

    // 1. 深邃宇宙黑曜背景 + 62 度倾角银道面连续星云尘埃带与 M78 翡翠星云
    vec3 deepBg = vec3(0.003, 0.005, 0.013);
    const vec3 galNormal = vec3(0.460179, 0.850331, -0.250097);
    const vec3 m78Dir = vec3(0.880343, 0.220086, -0.420164);

    float galPlane = max(1.0 - abs(dot(d, galNormal)), 0.0);
    float gp2 = galPlane * galPlane;
    float galBand = gp2 * gp2 * galPlane * sqrt(galPlane);

    float m78Dot = max(dot(d, m78Dir), 0.0);
    float m78Pow4 = (m78Dot * m78Dot) * (m78Dot * m78Dot);

    vec3 spaceCol = deepBg;
    if (galBand > 0.004 || m78Pow4 > 0.008) {
        float n1 = gyroidNebula(d * 3.4 + vec3(timeSec * 0.0012, 0.0, 0.0));
        float n2 = gyroidNebula(d * 7.6 - vec3(0.0, timeSec * 0.0009, 0.0));
        float dustLane = smoothstep(0.36, 0.68, n2);

        vec3 milkyCore = mix(vec3(0.05, 0.09, 0.20), vec3(0.16, 0.14, 0.24), n1);
        if (theme > 0.5 && theme < 1.5) {
            milkyCore = mix(vec3(0.02, 0.16, 0.13), vec3(0.08, 0.30, 0.22), n1);
        } else if (theme > 3.5 && theme < 4.5) {
            milkyCore = mix(vec3(0.16, 0.03, 0.06), vec3(0.24, 0.05, 0.14), n1);
        }
        vec3 m78Wisp = vec3(0.02, 0.18, 0.15) * (m78Pow4 * n1);
        spaceCol += milkyCore * (galBand * (0.28 + 0.72 * (1.0 - dustLane * 0.65)) * 0.65) + m78Wisp * 0.48;
    }

    // V18.2 木卫二欧罗巴 (theme == 8.0)：稀薄氧电离冰蓝-翡翠极光帷幕在半透星海间流动
    if (theme > 7.5 && theme < 8.5 && d.y > -0.08) {
        float curtainWave = gyroidNebula(vec3(d.x * 5.2 + timeSec * 0.028, d.y * 1.6, d.z * 5.2 - timeSec * 0.021));
        float ribbon = exp(-pow((curtainWave - 0.56) * 7.5, 2.0)) * smoothstep(-0.05, 0.45, d.y) * (1.0 - smoothstep(0.65, 0.98, d.y));
        vec3 auroraRgb = mix(vec3(0.06, 0.58, 0.88), vec3(0.18, 0.95, 0.72), clamp(d.y * 1.6, 0.0, 1.0));
        spaceCol += auroraRgb * (ribbon * 0.42);
    }

    // 2. 指数衰减瑞利 + 行星差异化米氏散射大气穹顶
    float atmoDensity = clamp(1.0 - spaceFactor, 0.0, 1.0);
    if (atmoDensity > 0.001) {
        float zenithFactor = atmoDensity * sqrt(sqrt(atmoDensity * atmoDensity * atmoDensity));
        float elev = d.y;
        float horizonBand = exp(-abs(elev + 0.06 * spaceFactor) * mix(2.6, 11.5, spaceFactor));
        float upperDome = smoothstep(-0.18, 0.52, elev) * zenithFactor;

        float sunMu = max(dot(d, L), 0.0);
        float sm2 = sunMu * sunMu;
        float sm4 = sm2 * sm2;
        float sm8 = sm4 * sm4;
        float sm16 = sm8 * sm8;

        vec3 mieTint = vec3(1.0, 0.80, 0.55);
        float mieStrength = 0.26;
        if (theme > 6.5 && theme < 7.5) {
            // V18.2 火星 (theme == 7.0) 真实物理奇观：粉橙铁锈天空 + 太阳四周反常冷蓝色前向米氏散射光晕！
            mieTint = vec3(0.42, 0.74, 1.05);
            mieStrength = 0.46;
        } else if (theme > 5.5 && theme < 6.5) {
            // 金星 (theme == 6.0)：浓硫酸气溶胶宽幅金黄漫射日晕
            mieTint = vec3(1.05, 0.86, 0.38);
            mieStrength = 0.44;
        } else if (theme > 8.5 && theme < 9.5) {
            // 泰坦 (theme == 9.0)：托林有机霾琥珀金前向散射
            mieTint = vec3(1.00, 0.62, 0.22);
            mieStrength = 0.34;
        }

        vec3 mieGlow = mieTint * ((0.55 * sm8 + 0.45 * sm16) * mieStrength * atmoDensity);

        // 金星与泰坦的高压浓密云霾层增强高空旋转流云纹理感
        vec3 domeBase = BaseSkyColor;
        if ((theme > 5.5 && theme < 6.5) || (theme > 8.5 && theme < 9.5)) {
            float hazeBand = gyroidNebula(vec3(d.x * 2.8 + timeSec * 0.014, d.y * 4.5, d.z * 2.8));
            domeBase *= (0.84 + 0.30 * hazeBand);
        }

        vec3 skyRgb = domeBase * upperDome
                    + HorizonColor * (horizonBand * sqrt(atmoDensity) * sqrt(sqrt(atmoDensity)))
                    + mieGlow;

        float skyTransmittance = clamp(1.0 - max(upperDome * 0.96, horizonBand * atmoDensity * 0.92), 0.0, 1.0);
        spaceCol = spaceCol * skyTransmittance + skyRgb;
    }

    fragColor = vec4(spaceCol, 1.0) * vColor * ColorModulator;
}
