#version 150

#moj_import <fog.glsl>

uniform sampler2D Sampler0;
uniform sampler2D Sampler3;
uniform sampler2D Sampler4;

uniform vec4 ColorModulator;
uniform mat3 IViewRotMat;
uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;
uniform float FogStart;
uniform float FogEnd;
uniform vec4 FogColor;

in float vertexDistance;
in vec4 vertexColor;
in vec4 lightMapColor;
in vec4 overlayColor;
in vec2 texCoord0;
in vec3 viewPos;
in vec3 viewNormal;

out vec4 fragColor;

vec3 perturbNormal(vec3 N, vec3 pos, vec2 uv, vec2 nXY) {
    vec3 dp1 = dFdx(pos);
    vec3 dp2 = dFdy(pos);
    vec2 duv1 = dFdx(uv);
    vec2 duv2 = dFdy(uv);

    vec3 dp2perp = cross(dp2, N);
    vec3 dp1perp = cross(N, dp1);
    vec3 T = dp2perp * duv1.x + dp1perp * duv2.x;
    vec3 B = dp2perp * duv1.y + dp1perp * duv2.y;

    float invmax = max(dot(T, T), dot(B, B));
    if (invmax < 1e-7) {
        return N;
    }
    invmax = inversesqrt(invmax);
    vec3 mapN = vec3(nXY, sqrt(max(0.0, 1.0 - dot(nXY, nXY))));
    return normalize(mat3(T * invmax, B * invmax, N) * mapN);
}

void main() {
    vec4 base = texture(Sampler0, texCoord0);
    // Dual-pass PBR cutout + glass routing encoded cleanly in per-vertex alpha:
    // - Primary opaque/cutout pass (vertexColor.a >= 0.995): renders solid pixels (base.a >= 0.90) with depth write.
    // - Secondary translucent glass pass (vertexColor.a < 0.995): renders only glass pixels (0.08 <= base.a < 0.90).
    bool isGlassPass = vertexColor.a < 0.995;
    if (isGlassPass) {
        if (base.a < 0.08 || base.a >= 0.90) {
            discard;
        }
    } else {
        if (base.a < 0.90) {
            discard;
        }
    }

    vec3 geomN = normalize(viewNormal);
    if (!gl_FrontFacing) {
        geomN = -geomN;
    }

    float vLen = dot(viewPos, viewPos);
    vec3 V = vLen > 1e-8 ? -viewPos * inversesqrt(vLen) : vec3(0.0, 0.0, 1.0);

    // Screen-space UV & normal derivative anti-aliasing (eliminates sub-pixel specular/normal shimmer!)
    vec2 duv = max(abs(dFdx(texCoord0)), abs(dFdy(texCoord0)));
    float texFootprint = clamp(max(duv.x, duv.y), 0.0, 0.25);
    float normalFade = 1.0 / (1.0 + texFootprint * 44.0);

    // LabPBR 1.3 decode:
    // Sampler3 (_n): R/G = tangent normal XY, B = baked AO, A = height
    // Sampler4 (_s): R = perceptual smoothness, G = F0 / metal (>=230/255), B = porosity
    vec4 nSamp = texture(Sampler3, texCoord0);
    vec2 nXY = (nSamp.rg * 2.0 - 1.0) * 0.44 * normalFade;
    float ao = mix(0.68, 1.0, clamp(nSamp.b, 0.0, 1.0));

    vec4 sSamp = texture(Sampler4, texCoord0);
    float smoothness = clamp(sSamp.r, 0.02, 0.96);
    float roughness = max(0.10, (1.0 - smoothness) * (1.0 - smoothness));
    vec3 dNdx = dFdx(geomN);
    vec3 dNdy = dFdy(geomN);
    float geoVar = clamp(max(dot(dNdx, dNdx), dot(dNdy, dNdy)), 0.0, 0.35);
    roughness = clamp(max(roughness, max(sqrt(geoVar * 0.72), texFootprint * 6.2)), 0.10, 1.0);
    float f0Raw = sSamp.g;
    float metalMask = smoothstep(0.86, 0.91, f0Raw);
    float porosity = clamp(sSamp.b, 0.0, 1.0);

    vec3 N = perturbNormal(geomN, viewPos, texCoord0, nXY);

    vec3 L0 = dot(Light0_Direction, Light0_Direction) > 1e-4
            ? normalize(Light0_Direction)
            : normalize(vec3(0.2, 0.85, 0.45));
    vec3 L1 = dot(Light1_Direction, Light1_Direction) > 1e-4
            ? normalize(Light1_Direction)
            : normalize(vec3(-0.3, -0.5, 0.7));

    // Valve Half-Lambert + Gooch cool-sky / warm-ground ambient
    float NdotL0 = dot(N, L0);
    float halfLambert = pow(NdotL0 * 0.5 + 0.5, 1.45);
    float fillLight = max(dot(N, L1), 0.0) * 0.28;

    vec3 worldN = normalize(IViewRotMat * N);
    float hemi = worldN.y * 0.5 + 0.5;
    vec3 goochTint = mix(vec3(0.93, 0.89, 0.87), vec3(0.96, 0.99, 1.05), hemi);

    vec3 diffuseAlbedo = base.rgb * (1.0 - metalMask * 0.54);
    vec3 diffuse = diffuseAlbedo * (0.48 + 0.56 * halfLambert + fillLight) * goochTint * ao;

    // Filtered GGX specular + Schlick Fresnel
    vec3 H = normalize(L0 + V);
    float NdotH = max(dot(N, H), 0.0);
    float NdotV = max(dot(N, V), 0.001);
    float NdotL = max(NdotL0, 0.0);

    float a = roughness * roughness;
    float a2 = a * a;
    float denom = NdotH * NdotH * (a2 - 1.0) + 1.0;
    float D = a2 / (3.1415926 * denom * denom + 1e-4);

    vec3 F0 = mix(vec3(max(0.03, f0Raw * 0.16)), base.rgb, metalMask);
    if (isGlassPass) {
        F0 = max(F0, vec3(0.10));
    }
    vec3 F = F0 + (1.0 - F0) * pow(1.0 - max(dot(H, V), 0.0), 5.0);

    // Zero Plastic Specular on matte rubber, plush fabric, and corrugated cardboard
    float nonMetalSpecMask = (1.0 - smoothstep(0.28, 0.60, porosity)) * smoothstep(0.22, 0.44, smoothness);
    float specWeight = isGlassPass ? 1.15 : mix(nonMetalSpecMask, 1.0, metalMask);
    vec3 specDirect = F * min(D * 0.19, 1.65) * (0.32 + 0.68 * NdotL) * specWeight;

    // Procedural Sky-Ground IBL reflection for metals and clearcoat glass domes
    vec3 R = reflect(-V, N);
    vec3 worldR = normalize(IViewRotMat * R);
    float rUp = worldR.y * 0.5 + 0.5;
    vec3 envSky = mix(vec3(0.42, 0.36, 0.32), vec3(0.76, 0.88, 1.04), smoothstep(0.25, 0.78, rUp));
    envSky += vec3(0.24, 0.26, 0.30) * exp(-pow((worldR.y - 0.08) * 5.0, 2.0)) * smoothness;

    float iblStrength = metalMask * (0.40 + 0.40 * smoothness)
            + (1.0 - metalMask) * smoothstep(0.35, 0.85, smoothness) * (1.0 - porosity) * 0.20
            + (isGlassPass ? 0.32 : 0.0);
    vec3 specEnv = envSky * F0 * iblStrength * ao;

    // Stylized view-dependent Rim Light + glass Fresnel sheen
    float rim = pow(1.0 - NdotV, 3.0);
    vec3 rimCol = mix(vec3(0.80, 0.90, 1.0), base.rgb * 0.75 + vec3(0.25), 0.55);
    float rimAmt = isGlassPass ? 0.34 : mix(0.13 * smoothness + 0.08 * porosity, 0.24, metalMask);
    vec3 rimTerm = rimCol * rim * rimAmt * (0.45 + 0.55 * hemi);

    vec3 lit = (diffuse + specDirect + specEnv + rimTerm) * lightMapColor.rgb * vertexColor.rgb;
    lit = mix(overlayColor.rgb, lit, overlayColor.a);

    float outAlpha = isGlassPass ? clamp(base.a + rim * 0.18, 0.15, 0.92) : 1.0;
    vec4 color = vec4(lit, outAlpha) * ColorModulator;
    fragColor = linear_fog(color, vertexDistance, FogStart, FogEnd, FogColor);
}
