#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;

uniform mat4 ProjMat;
uniform vec4 ColorModulator;
uniform vec2 ScreenSize;
uniform float uTime;
uniform vec4 uCoreColor;
uniform vec4 uOuterColor;
uniform vec4 uSlashParams; // x=hdrGain, y=progress, z=useDepthSoft(0/1), w=unused

in vec2 texCoord0; // x = sweep progress [0=tail .. 1=leading head], y = radial [0=inner .. 1=outer cutting rim]
in vec4 vertexColor;
in vec3 viewPos;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float noise2d(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash21(i), hash21(i + vec2(1.0, 0.0)), f.x),
        mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), f.x),
        f.y
    );
}

float warpedFbm(vec2 p) {
    vec2 w = vec2(noise2d(p * 0.8 + vec2(3.1, 7.4)) - 0.5, noise2d(p * 0.8 + vec2(8.9, 2.3)) - 0.5);
    p += w * 0.9;
    return 0.55 * noise2d(p) + 0.30 * noise2d(p * 2.13 + vec2(5.7, 1.9)) + 0.15 * noise2d(p * 4.31);
}

float voronoiSparks(vec2 p) {
    float r1 = 1.0 - abs(2.0 * noise2d(p) - 1.0);
    float r2 = 1.0 - abs(2.0 * noise2d(p * 2.2 + vec2(4.2, 9.1)) - 1.0);
    return r1 * r1 * 0.65 + r2 * r2 * 0.35;
}

float linearizeDepth(float d) {
    float A = ProjMat[2][2];
    float B = ProjMat[3][2];
    return -B / ((d * 2.0 - 1.0) + A);
}

void main() {
    float uSweep = clamp(texCoord0.x, 0.0, 1.0);
    float vRad = clamp(texCoord0.y, 0.0, 1.0);
    float arcTaper = pow(sin(uSweep * 3.14159265), 0.62);

    vec2 flow = vec2(uSweep * 5.4 - uTime * 3.2, vRad * 4.2);
    float turb = warpedFbm(flow);
    float sparks = voronoiSparks(flow * 2.1 - vec2(uTime * 2.0, 0.0));

    // 1. Razor-sharp incandescent white-hot leading cutting edge near vRad ~ 0.90
    float leadBoost = 0.35 + 0.95 * pow(uSweep, 1.35);
    float cuttingEdge = exp(-pow((vRad - 0.90) / max(0.045, 0.072 * arcTaper), 2.0)) * smoothstep(1.0, 0.92, vRad) * arcTaper * leadBoost;

    // 2. Voronoi/FBM-eroded chromatic trailing wake (zero hard polygon borders!)
    float wakeBody = smoothstep(0.0, 0.38, vRad) * smoothstep(0.98, 0.72, vRad) * arcTaper;
    float erosionThresh = (1.0 - uSweep) * 0.58 + (1.0 - vRad) * 0.42;
    float wakeDissolve = smoothstep(erosionThresh * 0.72, erosionThresh * 0.72 + 0.36, turb * 0.78 + sparks * 0.36);
    float wake = wakeBody * wakeDissolve * (0.50 + 0.85 * turb);

    vec3 col = uOuterColor.rgb * (wake * 1.55 + cuttingEdge * 0.45)
             + uCoreColor.rgb * (cuttingEdge * 0.75 + pow(sparks, 2.4) * wake * 0.65)
             + vec3(1.0, 0.99, 0.98) * (cuttingEdge * 1.55);

    float alpha = clamp((wake * 0.92 + cuttingEdge * 1.15) * vertexColor.a * ColorModulator.a, 0.0, 1.0);
    if (alpha < 0.004) {
        discard;
    }

    if (uSlashParams.z > 0.5 && ScreenSize.x > 1.0 && ScreenSize.y > 1.0) {
        vec2 screenUv = gl_FragCoord.xy / ScreenSize;
        float sceneRaw = texture(Sampler1, screenUv).r;
        if (sceneRaw < 0.9999) {
            float diff = linearizeDepth(sceneRaw) - (-viewPos.z);
            alpha *= smoothstep(-0.08, 0.55, diff);
        }
    }

    fragColor = vec4(col * vertexColor.rgb * uSlashParams.x * alpha, alpha);
}
