#version 150

uniform sampler2D Sampler1;

uniform mat4 ProjMat;
uniform vec4 ColorModulator;
uniform vec2 ScreenSize;
uniform float uTime;
uniform vec4 uCoreColor;
uniform vec4 uOuterColor;
uniform vec4 uOrbParams; // x=hdrGain, y=useDepth, z=displacementAmp, w=isShellDome(0=fusionCore, 1=fresnelDome)

in vec3 localDir;
in vec4 vertexColor;
in vec3 viewNormal;
in vec3 viewPos;

out vec4 fragColor;

float hash31(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.yzx + 33.33);
    return fract((p.x + p.y) * p.z);
}

float noise3d(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float n000 = hash31(i);
    float n100 = hash31(i + vec3(1,0,0));
    float n010 = hash31(i + vec3(0,1,0));
    float n110 = hash31(i + vec3(1,1,0));
    float n001 = hash31(i + vec3(0,0,1));
    float n101 = hash31(i + vec3(1,0,1));
    float n011 = hash31(i + vec3(0,1,1));
    float n111 = hash31(i + vec3(1,1,1));
    return mix(mix(mix(n000, n100, f.x), mix(n010, n110, f.x), f.y),
               mix(mix(n001, n101, f.x), mix(n011, n111, f.x), f.y), f.z);
}

float ridged3d(vec3 p) {
    float r1 = 1.0 - abs(2.0 * noise3d(p) - 1.0);
    float r2 = 1.0 - abs(2.0 * noise3d(p * 2.13 + vec3(5.1, 3.7, 9.2)) - 1.0);
    return r1 * r1 * 0.65 + r2 * r2 * 0.35;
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

    vec3 dirN = normalize(localDir);
    vec3 warp = vec3(
        noise3d(dirN * 2.4 + vec3(uTime * 0.9, 0.0, 0.0)) - 0.5,
        noise3d(dirN * 2.4 + vec3(0.0, -uTime * 0.8, 4.2)) - 0.5,
        noise3d(dirN * 2.4 + vec3(3.1, 0.0, uTime * 0.7)) - 0.5
    );
    vec3 p1 = (dirN + warp * 0.35) * 3.6 + vec3(uTime * 1.1, -uTime * 0.8, uTime * 0.6);
    float swirl = 0.65 * noise3d(p1) + 0.35 * noise3d(p1 * 2.05);
    float cells = ridged3d(p1 * 1.35);

    vec3 col;
    float alpha;
    if (uOrbParams.w > 0.5) {
        // Transparent-Interior Grazing-Fresnel Boiling Supernova Shell (monster inside stays 100% visible!)
        float fresnelRim = pow(1.0 - ndotv, 3.0) * smoothstep(0.0, 0.22, ndotv);
        float web = pow(cells, 4.2) * (0.18 + 0.82 * pow(1.0 - ndotv, 1.6));
        float shell = fresnelRim * (0.55 + 0.95 * swirl) + web * 0.85;
        col = mix(uOuterColor.rgb, uCoreColor.rgb, clamp(web * 0.85 + fresnelRim * 0.45, 0.0, 1.0));
        col += vec3(1.0, 0.99, 0.98) * (fresnelRim * swirl * 0.65 + web * 0.55);
        alpha = clamp(shell * vertexColor.a * ColorModulator.a, 0.0, 1.0);
    } else {
        // Compact Blazing Fusion Core Orb
        float core = pow(ndotv, 3.2);
        float rim = pow(1.0 - ndotv, 1.9) * smoothstep(0.0, 0.28, ndotv);
        col = mix(uOuterColor.rgb, uCoreColor.rgb, smoothstep(0.28, 0.80, core + 0.25 * swirl));
        col = mix(col, vec3(1.0, 0.99, 0.98), smoothstep(0.68, 0.98, core));
        alpha = clamp((core * 0.96 + rim * (0.55 + 0.65 * swirl)) * vertexColor.a * ColorModulator.a, 0.0, 1.0);
    }

    if (uOrbParams.y > 0.5 && ScreenSize.x > 1.0 && ScreenSize.y > 1.0) {
        vec2 uv = gl_FragCoord.xy / ScreenSize;
        float sceneRaw = texture(Sampler1, uv).r;
        if (sceneRaw < 0.9999) {
            float diff = linearizeDepth(sceneRaw) - (-viewPos.z);
            alpha *= smoothstep(-0.1, 0.85, diff);
        }
    }

    fragColor = vec4(col * vertexColor.rgb * uOrbParams.x * alpha, alpha);
}
