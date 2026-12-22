#version 150

#moj_import <fog.glsl>

uniform sampler2D Sampler0;

uniform vec4 ColorModulator;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;
uniform vec4 uMaterial;         // x=roughness, y=metallic, z=subsurface, w=rimStrength
uniform vec4 uRimColor;         // rgb=rim tint, a=1
uniform vec4 uLocalLightPosRad; // xyz=view-space light start, w=radius
uniform vec4 uLocalLightEnd;    // xyz=view-space light end, w=isCapsule(0/1)
uniform vec4 uLocalLightCol;    // rgb=light color, a=intensity

in float vertexDistance;
in vec4 vertexColor;
in vec4 lightMapColor;
in vec4 overlayColor;
in vec2 texCoord0;
in vec3 viewNormal;
in vec3 viewPos;
in vec3 light0View;
in vec3 light1View;
in float worldNormalY;

out vec4 fragColor;

float ggxDist(float NdotH, float alpha) {
    float a2 = alpha * alpha;
    float d = NdotH * NdotH * (a2 - 1.0) + 1.0;
    return a2 / (3.14159265 * d * d + 1e-5);
}

void main() {
    vec4 tex = texture(Sampler0, texCoord0);
    if (tex.a < 0.5) {
        discard;
    }

    vec3 N = normalize(viewNormal);
    float upY = worldNormalY;
    if (!gl_FrontFacing) {
        N = -N;
        upY = -upY;
    }
    vec3 V = normalize(-viewPos);

    // Derive crisp pixel-art scale/armor micro-relief normal from albedo luminance derivatives
    float luma = dot(tex.rgb, vec3(0.299, 0.587, 0.114));
    vec3 dPdx = dFdx(viewPos);
    vec3 dPdy = dFdy(viewPos);
    float dLdx = dFdx(luma);
    float dLdy = dFdy(luma);
    vec3 r1 = cross(dPdy, N);
    vec3 r2 = cross(N, dPdx);
    float det = dot(dPdx, r1);
    if (abs(det) > 1e-7) {
        vec3 surfGrad = sign(det) * (dLdx * r1 + dLdy * r2) / max(abs(det), 1e-5);
        N = normalize(N - clamp(surfGrad * 0.035, vec3(-0.18), vec3(0.18)));
    }

    float roughness = clamp(uMaterial.x, 0.08, 0.95);
    float metallic = clamp(uMaterial.y, 0.0, 0.98);
    float subsurface = clamp(uMaterial.z, 0.0, 1.0);
    float rimStrength = uMaterial.w;

    vec3 albedo = tex.rgb * vertexColor.rgb * ColorModulator.rgb;
    vec3 L0 = normalize(light0View);
    vec3 L1 = normalize(light1View);

    float wrap0 = max(0.0, (dot(N, L0) + subsurface * 0.45) / (1.0 + subsurface * 0.45));
    float wrap1 = max(0.0, (dot(N, L1) + subsurface * 0.35) / (1.0 + subsurface * 0.35));
    vec3 ambient = albedo * (0.46 + 0.14 * upY) * mix(1.0, 0.38, metallic * 0.6);
    vec3 diff = albedo * (wrap0 * 0.58 + wrap1 * 0.25) * (1.0 - metallic * 0.62);

    float alpha = roughness * roughness;
    vec3 H0 = normalize(L0 + V);
    vec3 H1 = normalize(L1 + V);
    float spec0 = ggxDist(max(dot(N, H0), 0.0), alpha) * 0.18;
    float spec1 = ggxDist(max(dot(N, H1), 0.0), alpha) * 0.08;
    vec3 F0 = mix(vec3(0.04), albedo, metallic);
    vec3 specRgb = F0 * (spec0 + spec1) * (1.20 - 0.55 * roughness);

    float lmLuma = dot(lightMapColor.rgb, vec3(0.3333));
    float rim = pow(1.0 - max(dot(N, V), 0.0), 4.8) * rimStrength * 0.28;
    vec3 rimTint = mix(albedo, uRimColor.rgb, 0.45);
    vec3 rimRgb = rimTint * rim * (0.42 + 0.58 * lmLuma);

    // Analytic 3D Capsule / Line-Segment Bounce Illumination from Active Beams, Slashes & Charges!
    vec3 localBounce = vec3(0.0);
    if (uLocalLightCol.a > 0.005) {
        vec3 closestPt = uLocalLightPosRad.xyz;
        if (uLocalLightEnd.w > 0.5) {
            vec3 ab = uLocalLightEnd.xyz - uLocalLightPosRad.xyz;
            float ab2 = dot(ab, ab);
            if (ab2 > 1e-5) {
                float tSeg = clamp(dot(viewPos - uLocalLightPosRad.xyz, ab) / ab2, 0.0, 1.0);
                closestPt = uLocalLightPosRad.xyz + ab * tSeg;
            }
        }
        vec3 toLight = closestPt - viewPos;
        float dist = length(toLight);
        float rad = max(1.0, uLocalLightPosRad.w);
        if (dist < rad) {
            vec3 Ld = toLight / max(dist, 1e-4);
            float uCut = clamp(1.0 - dist / rad, 0.0, 1.0);
            float window = uCut * uCut * (3.0 - 2.0 * uCut);
            float atten = window / (1.0 + pow(dist / max(1.2, rad * 0.28), 1.8));
            float ndl = max(0.0, (dot(N, Ld) + 0.18) / 1.18);
            vec3 Hl = normalize(Ld + V);
            float specL = ggxDist(max(dot(N, Hl), 0.0), max(0.16, alpha)) * 0.14;
            localBounce = (albedo * ndl * 1.25 + specL * vec3(1.0)) * uLocalLightCol.rgb * (atten * uLocalLightCol.a);
        }
    }

    vec3 lit = (ambient + diff + specRgb) * lightMapColor.rgb + rimRgb + localBounce;
    lit = mix(overlayColor.rgb, lit, overlayColor.a);
    float outAlpha = tex.a * vertexColor.a * ColorModulator.a;
    fragColor = linear_fog(vec4(lit, outAlpha), vertexDistance, FogStart, FogEnd, FogColor);
}
