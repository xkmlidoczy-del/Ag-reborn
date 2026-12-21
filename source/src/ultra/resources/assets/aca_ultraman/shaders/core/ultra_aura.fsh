#version 150

uniform sampler2D Sampler0;

uniform vec4 ColorModulator;
uniform vec4 AuraParams;
uniform vec4 AuraPrimaryColor;
uniform vec4 AuraSecondaryColor;

in vec2 vUv;
in vec4 vColor;
in vec3 vViewPos;
in vec3 vViewNormal;
in vec3 vLocalPos;

out vec4 fragColor;

float aHash(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

float aNoise3(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    vec3 u = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(mix(aHash(i), aHash(i + vec3(1, 0, 0)), u.x),
            mix(aHash(i + vec3(0, 1, 0)), aHash(i + vec3(1, 1, 0)), u.x), u.y),
        mix(mix(aHash(i + vec3(0, 0, 1)), aHash(i + vec3(1, 0, 1)), u.x),
            mix(aHash(i + vec3(0, 1, 1)), aHash(i + vec3(1, 1, 1)), u.x), u.y),
        u.z
    );
}

float aFbm(vec3 p) {
    float v = 0.55 * aNoise3(p);
    v += 0.30 * aNoise3(p * 2.15 + vec3(4.1, -2.3, 1.7));
    v += 0.15 * aNoise3(p * 4.35 - vec3(1.9, 5.2, 3.1));
    return v;
}

void main() {
    float timeSec = AuraParams.y;
    float intensity = AuraParams.z;
    int style = int(AuraParams.w + 0.5);
    if (intensity <= 0.005) {
        discard;
    }

    // 配合 GL_CULL_FACE = GL_FRONT（背面反转 Inverted-Hull 纯外轮廓渲染）：
    // 1) 角色本体轮廓内部 100% 被硬件深度缓冲拦截，脸部、额头、复眼与胸甲正面零遮挡、零方盒内棱线！
    // 2) 外扩背面法线 -vViewNormal 在贴近皮套剪影根部处朝向镜头（ndotv 较大），向外侧边界平滑衰减至 0，
    //    再叠加上面内椭圆径向羽化 quadFeather，确保在触及任何多边形几何边界前 Alpha 已平滑衰减为 0.000，
    //    彻底根除“透明塑料方盒边框线”，并与屏幕空间 4 级 GL_RGBA16F 高斯 HDR Bloom 融合成真实光学柔光晕！
    vec3 N = -vViewNormal / max(length(vViewNormal), 0.0001);
    vec3 V = -vViewPos / max(length(vViewPos), 0.0001);
    float ndotv = clamp(dot(N, V), 0.0, 1.0);

    // 16x10 超椭球胶囊 C1 连续解析法线在外轮廓剪影处恒满足 ndotv == 0.000，
    // 叠加关节上下极点轻柔收敛 quadFeather，确保在抵达外边缘前 Alpha 连续平滑归零，100% 消除任何方盒棱线！
    float poleSin = sin(clamp(vUv.y, 0.0, 1.0) * 3.14159265);
    float quadFeather = smoothstep(0.0, 0.14, poleSin) * 0.35 + 0.65;

    float rimSoft = pow(smoothstep(0.06, 0.72, ndotv), 1.75) * quadFeather;
    float rimEdge = pow(smoothstep(0.18, 0.86, ndotv), 2.55) * quadFeather;

    vec3 flowCoord = vLocalPos * 3.2 + vec3(0.0, -timeSec * 1.85, 0.0);
    float nFlow = aFbm(flowCoord);
    float waveMod = 0.72 + 0.48 * nFlow;
    vec3 colA = AuraPrimaryColor.rgb;
    vec3 colB = AuraSecondaryColor.rgb;
    vec3 auraCol = mix(colA, colB, nFlow);

    if (style == 1) {
        // 闪耀迪迦（Glitter Tiga）：神圣黄金柔光晕 + 璀璨上升星芒脉动
        float sparkle = smoothstep(0.70, 0.94, aNoise3(vLocalPos * 10.5 + vec3(0.0, -timeSec * 3.0, timeSec * 0.8)));
        waveMod = 0.85 + 0.40 * nFlow + sparkle * 0.80;
        auraCol = mix(colA, vec3(1.0, 0.97, 0.82), 0.35 + sparkle * 0.55);
    } else if (style == 2) {
        // 究极赛罗 / 德尔塔天爪 / 伽马未来：次元流线波纹外晕
        float band = 0.5 + 0.5 * sin(vLocalPos.y * 10.0 - timeSec * 7.0 + nFlow * 3.0);
        waveMod = 0.68 + 0.68 * band;
        auraCol = mix(colA, colB, band);
    } else if (style == 3) {
        // 梦比优斯炽热勇气 / 泰罗 / 欧布爆炎：升腾日冕烈焰热浪外晕
        float flame = aFbm(vLocalPos * 4.5 + vec3(0.0, -timeSec * 4.0, 0.0));
        waveMod = 0.58 + 0.88 * pow(flame, 1.25);
        auraCol = mix(colA, vec3(1.0, 0.90, 0.48), smoothstep(0.45, 0.85, flame));
    } else if (style == 4) {
        // 贝利亚（Dark Reionics）：黑红暗雷等离子翻涌外晕
        float snap = floor(timeSec * 15.0);
        float arc = smoothstep(0.58, 0.88, aNoise3(vLocalPos * 6.8 + vec3(snap * 1.7, -timeSec * 3.2, snap * 0.9)));
        waveMod = 0.58 + 0.45 * nFlow + arc * 1.15;
        auraCol = mix(colA, colB, arc * 0.85);
    }

    float alpha = clamp((rimSoft * 0.72 + rimEdge * 0.65) * waveMod * intensity, 0.0, 0.88);
    if (alpha < 0.005) {
        discard;
    }

    vec3 finalRgb = auraCol * (0.85 + 0.75 * rimEdge) + vec3(0.28) * rimEdge * intensity;
    fragColor = vec4(finalRgb, alpha) * ColorModulator;
}
