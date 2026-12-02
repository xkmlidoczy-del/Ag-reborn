#version 150

uniform vec4 ColorModulator;
uniform float GameTime;

in vec3 vCamRelPos;
in vec2 vUv;
in vec4 vColor;

out vec4 fragColor;

void main() {
    float t = GameTime * 1200.0;
    vec3 dpdx = dFdx(vCamRelPos);
    vec3 dpdy = dFdy(vCamRelPos);
    vec3 N = normalize(cross(dpdx, dpdy) + vec3(0.0, 0.0001, 0.0));
    vec3 V = normalize(-vCamRelPos + vec3(0.0, 0.0001, 0.0));
    vec3 L = normalize(vec3(0.48, 0.79, 0.37));
    vec3 H = normalize(L + V);

    // GGX microfacet metallic gold/jade specular lobe
    float ndoth = max(dot(N, H), 0.0);
    float ndotl = max(dot(N, L), 0.0);
    float roughness = 0.34;
    float a2 = roughness * roughness * roughness * roughness;
    float denom = (ndoth * ndoth * (a2 - 1.0) + 1.0);
    float ggx = a2 / max(0.001, 3.14159 * denom * denom);
    float fresnel = pow(clamp(1.0 - abs(dot(N, V)), 0.0, 1.0), 3.0);

    // Procedural carved sacred Sanskrit / Daoist / Norse rune relief grooves along UV
    float glyphBand = sin(vUv.x * 18.8495) * cos(vUv.y * 12.5663 + sin(vUv.x * 6.2831));
    float groove = smoothstep(0.58, 0.84, abs(glyphBand));
    float pulse = 0.65 + 0.35 * sin(t * 0.25 + vUv.x * 9.0);

    vec3 baseMetal = vColor.rgb * (0.38 + 0.48 * ndotl) * (1.0 - groove * 0.18);
    vec3 specTint = mix(vColor.rgb, vec3(0.96, 0.90, 0.74), 0.31);
    float specWeight = 0.23 * ggx / (1.0 + ggx) + 0.13 * fresnel;
    vec3 relief = mix(vColor.rgb, vec3(0.91, 0.72, 0.47), 0.12) * groove * pulse * 0.16;

    vec3 shade = baseMetal + specTint * specWeight + relief;
    fragColor = vec4(shade / (1.0 + shade * 0.24), vColor.a) * ColorModulator;
}
