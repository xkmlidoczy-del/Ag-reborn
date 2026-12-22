#version 150

uniform sampler2D Sampler0; // beam_energy.png (streaky modulation)
uniform sampler2D Sampler1; // Scene depth buffer (non-feedback copy)

uniform mat4 ProjMat;
uniform vec4 ColorModulator;
uniform vec2 ScreenSize;
uniform float uTime;
uniform vec4 uCoreColor;
uniform vec4 uOuterColor;
uniform vec4 uBeamParams; // x=hdrGain, y=softRange, z=useDepthSoft(0/1), w=machFreq

in vec2 texCoord0;
in vec4 vertexColor;
in vec3 viewNormal;
in vec3 viewPos;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise2d(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float warpedFbm(vec2 p) {
    vec2 w = vec2(
        noise2d(p * 0.85 + vec2(5.2, 1.3)) - 0.5,
        noise2d(p * 0.85 + vec2(9.7, 6.4)) - 0.5
    );
    p += w * 1.15;
    float v = 0.0;
    float a = 0.54;
    float norm = 0.0;
    for (int i = 0; i < 3; i++) {
        v += a * noise2d(p);
        norm += a;
        p = p * 2.11 + vec2(13.1, 7.7);
        a *= 0.5;
    }
    return v / max(norm, 1e-4);
}

float ridgedPlasma(vec2 p) {
    float n1 = 1.0 - abs(2.0 * noise2d(p) - 1.0);
    float n2 = 1.0 - abs(2.0 * noise2d(p * 2.15 + vec2(4.1, 8.3)) - 1.0);
    return n1 * n1 * 0.65 + n2 * n2 * 0.35;
}

float linearizeDepth(float d) {
    float A = ProjMat[2][2];
    float B = ProjMat[3][2];
    float ndc = d * 2.0 - 1.0;
    return -B / (ndc + A);
}

void main() {
    vec3 N = normalize(viewNormal);
    vec3 V = normalize(-viewPos);
    // Exact cylindrical chord-length attenuation: vanishes cleanly to 0 at grazing silhouette (zero PVC-pipe edge!)
    float ndotv = clamp(abs(dot(N, V)), 0.0, 1.0);

    vec2 flowUv = vec2(texCoord0.x * 2.4 - uTime * 3.1, texCoord0.y * 3.0);
    float turb = warpedFbm(flowUv);
    float filaments = ridgedPlasma(flowUv * 1.4 - vec2(uTime * 1.8, 0.0));
    float texStreak = texture(Sampler0, vec2(texCoord0.x - uTime * 1.5, texCoord0.y)).r;
    float plasma = clamp(mix(turb, texStreak, 0.25) * 0.75 + filaments * 0.45, 0.0, 1.35);

    // Erode outer silhouette with domain-warped FBM so plasma boils organically at the edge
    float warpedEdge = clamp(ndotv + (turb - 0.48) * 0.36 * smoothstep(0.0, 0.45, ndotv), 0.0, 1.0);
    float chordCore = pow(ndotv, 3.8);
    float radialSheath = pow(warpedEdge, 1.65) * smoothstep(0.02, 0.34, warpedEdge);

    // Supersonic Mach shock diamonds oscillating along beam length
    float mach = 0.82 + 0.26 * max(0.0, cos(texCoord0.x * uBeamParams.w - uTime * 6.0));

    // Jewel-saturated outer plasma corona + razor-sharp incandescent white-hot core
    vec3 chromaCol = mix(uOuterColor.rgb, uCoreColor.rgb, smoothstep(0.35, 0.85, chordCore + plasma * 0.25));
    vec3 beamCol = chromaCol * (radialSheath * (0.55 + 0.85 * plasma))
                 + vec3(1.0, 0.99, 0.98) * (chordCore * (1.25 + 0.45 * mach));

    float alpha = clamp((radialSheath * (0.42 + 0.68 * plasma) + chordCore * 0.96) * vertexColor.a * ColorModulator.a, 0.0, 1.0);

    // Soft depth intersection against terrain & blocks
    if (uBeamParams.z > 0.5 && ScreenSize.x > 1.0 && ScreenSize.y > 1.0) {
        vec2 screenUv = gl_FragCoord.xy / ScreenSize;
        float sceneRaw = texture(Sampler1, screenUv).r;
        if (sceneRaw < 0.9999) {
            float sceneViewZ = linearizeDepth(sceneRaw);
            float fragViewZ = -viewPos.z;
            float diff = sceneViewZ - fragViewZ;
            alpha *= smoothstep(-0.12, max(0.28, uBeamParams.y), diff);
        }
    }

    vec3 outRgb = beamCol * vertexColor.rgb * ColorModulator.rgb * uBeamParams.x * mach;
    fragColor = vec4(outRgb * alpha, alpha);
}
