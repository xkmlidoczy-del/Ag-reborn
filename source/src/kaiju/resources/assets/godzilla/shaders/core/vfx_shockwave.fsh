#version 150

uniform sampler2D Sampler1;

uniform mat4 ProjMat;
uniform vec4 ColorModulator;
uniform vec2 ScreenSize;
uniform float uTime;
uniform vec4 uCoreColor;
uniform vec4 uOuterColor;
uniform vec4 uShockParams; // x=hdrGain, y=distortStrength, z=useDepthSoft(0/1), w=isDistortPass(0=emit, 1=refractNormal)

in vec2 texCoord0; // x = axial [0=leading .. 1=trailing], y = azimuth [0..1]
in vec4 vertexColor;
in vec3 viewNormal;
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

float fbm(vec2 p) {
    return 0.55 * noise2d(p) + 0.30 * noise2d(p * 2.13 + vec2(4.3, 7.9)) + 0.15 * noise2d(p * 4.27);
}

float linearizeDepth(float d) {
    float A = ProjMat[2][2];
    float B = ProjMat[3][2];
    return -B / ((d * 2.0 - 1.0) + A);
}

void main() {
    vec3 N = normalize(viewNormal);
    vec3 V = normalize(-viewPos);
    float ndotv = clamp(abs(dot(N, V)), 0.0, 1.0);

    // Grazing-Fresnel supersonic condensation profile: transparent straight-on, crisp vapor at Mach rim!
    float grazing = pow(1.0 - ndotv, 2.2) * smoothstep(0.0, 0.24, ndotv);
    float axialBell = sin(clamp(texCoord0.x, 0.0, 1.0) * 3.14159265);
    float turb = fbm(vec2(texCoord0.x * 3.5 - uTime * 2.8, texCoord0.y * 6.0));
    float wispBreak = clamp(0.25 + 0.95 * sin(texCoord0.y * 18.84955 + turb * 4.5 - uTime * 2.0), 0.05, 1.15);

    float softDepth = 1.0;
    if (uShockParams.z > 0.5 && ScreenSize.x > 1.0 && ScreenSize.y > 1.0) {
        vec2 screenUv = gl_FragCoord.xy / ScreenSize;
        float sceneRaw = texture(Sampler1, screenUv).r;
        if (sceneRaw < 0.9999) {
            float diff = linearizeDepth(sceneRaw) - (-viewPos.z);
            softDepth = smoothstep(-0.08, 0.65, diff);
        }
    }

    float mask = grazing * axialBell * wispBreak * vertexColor.a * ColorModulator.a * softDepth;
    if (mask < 0.003) {
        discard;
    }

    if (uShockParams.w > 0.5) {
        // Output signed screen-space XY refraction displacement into RGBA16F distortFbo!
        vec2 refractOffset = N.xy * (mask * uShockParams.y * (0.65 + 0.70 * turb));
        fragColor = vec4(refractOffset.x, refractOffset.y, mask, 1.0);
    } else {
        vec3 col = mix(uOuterColor.rgb, uCoreColor.rgb, clamp(grazing * 0.65 + turb * 0.35, 0.0, 1.0));
        col += vec3(1.0, 0.99, 0.98) * (pow(grazing, 2.0) * 0.35);
        float outAlpha = clamp(mask * 0.85, 0.0, 1.0);
        fragColor = vec4(col * vertexColor.rgb * uShockParams.x * outAlpha, outAlpha);
    }
}
