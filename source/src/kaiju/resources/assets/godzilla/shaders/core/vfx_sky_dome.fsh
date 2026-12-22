#version 150

uniform float uTime;
uniform vec4 uSkyParams;      // x=intensity(0..1), y=themeId(0..8), z=flashPulse(0..1), w=swirlSpeed
uniform vec4 uSkyTopColor;
uniform vec4 uSkyHorizonColor;
uniform vec4 uCloudGlowColor;
uniform vec4 uEntityDir;      // xyz=camera->kaiju dir (subtle distant underlight only), w=beamEnergy(0..1)

in vec3 skyDir;
in vec4 vertexColor;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.345);
    return fract(p.x * p.y);
}

float noise2d(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash21(i), hash21(i + vec2(1.0, 0.0)), f.x),
               mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), f.x), f.y);
}

float fbm(vec2 p) {
    float v = 0.55 * noise2d(p);
    p = mat2(0.8, -0.6, 0.6, 0.8) * p * 2.08 + vec2(11.3, 5.1);
    v += 0.32 * noise2d(p);
    return v;
}

float starField(vec2 uv) {
    vec2 cell = floor(uv);
    vec2 gv = fract(uv) - 0.5;
    float rnd = hash21(cell);
    if (rnd < 0.82) return 0.0;
    vec2 offset = vec2(hash21(cell + 19.3), hash21(cell + 47.1)) - 0.5;
    float d = length(gv - offset * 0.65);
    float twinkle = 0.65 + 0.35 * sin(uTime * (2.5 + rnd * 4.0) + rnd * 31.4);
    return smoothstep(0.14, 0.01, d) * twinkle;
}

void main() {
    float intensity = clamp(uSkyParams.x, 0.0, 1.0);
    if (intensity <= 0.005) {
        discard;
    }

    vec3 d = normalize(skyDir);
    float elev = clamp(d.y, 0.0, 1.0);
    float horizonFade = smoothstep(-0.05, 0.16, d.y);
    float skyBand = smoothstep(0.08, 0.32, elev);

    // Pure world-space zenith dome projection (denominator >= 0.38 avoids horizon stretch & NaN)
    vec2 domeUv = d.xz / (elev + 0.38);
    float angle = atan(d.z, d.x);
    float rad = (1.0 - elev) * 2.1 + 0.12;
    float swirl = angle + (uSkyParams.w * (1.10 - elev) * 1.6) + uTime * 0.06 * uSkyParams.w;
    vec2 swirlUv = vec2(cos(swirl), sin(swirl)) * rad + vec2(uTime * 0.025, -uTime * 0.015);

    float clouds = fbm(domeUv * 1.45 + vec2(uTime * 0.03, -uTime * 0.02));
    float cloudsDetail = fbm(domeUv * 3.1 + vec2(clouds * 1.25) + vec2(-uTime * 0.02, uTime * 0.015));
    float density = smoothstep(0.24, 0.82, clouds * 0.68 + cloudsDetail * 0.36);

    vec3 baseSky = mix(uSkyHorizonColor.rgb, uSkyTopColor.rgb, pow(max(elev, 1e-4), 0.65));
    vec3 skyColor = mix(baseSky, baseSky * 0.60 + uCloudGlowColor.rgb * 0.16, density * 0.72);

    float theme = uSkyParams.y;
    float flash = uSkyParams.z;
    float skillEnergy = clamp(uEntityDir.w, 0.0, 1.0);
    float phenAlpha = 0.0;

    if (theme < 0.5) {
        // 0: ATOMIC_STORM (Godzilla) - brooding marine storm & high Cherenkov ionization ribbon
        float ionWave = sin(domeUv.x * 2.1 + domeUv.y * 1.6 + uTime * 0.45 + clouds * 2.4);
        float aurora = smoothstep(0.45, 0.96, ionWave) * skyBand * (1.0 - smoothstep(0.68, 0.96, elev));
        float cloudFlash = smoothstep(0.62, 0.88, cloudsDetail) * 0.30 * (0.4 + 0.6 * skillEnergy);
        skyColor += vec3(0.14, 0.82, 1.0) * (aurora * 0.42 + cloudFlash);
        phenAlpha = max(aurora * 0.38, cloudFlash);
    } else if (theme < 1.5) {
        // 1: GHIDORAH_STORM - colossal zenith-centered swirling golden supercell & cloud lightning
        float vortexClouds = fbm(swirlUv * 1.75);
        float vortexDetail = fbm(swirlUv * 3.6 + vec2(vortexClouds * 1.3));
        float arm = smoothstep(0.32, 0.86, vortexClouds * 0.65 + vortexDetail * 0.40);
        float lightningPocket = smoothstep(0.60, 0.86, noise2d(domeUv * 2.2 + vec2(floor(uTime * 3.0) * 4.7)));
        skyColor = mix(skyColor, baseSky * 0.55 + uCloudGlowColor.rgb * 0.32, arm * 0.72);
        skyColor += uCloudGlowColor.rgb * (flash * lightningPocket * 1.35 + arm * 0.16);
        phenAlpha = clamp(arm * 0.65 + flash * lightningPocket * 0.45, 0.0, 0.86);
    } else if (theme < 2.5) {
        // 2: BLIZZARD_AURORA (Shimo / Kiryu) - sweeping multi-layer polar aurora curtains (no rings!)
        float w1 = sin(domeUv.x * 2.4 + domeUv.y * 1.3 + uTime * 0.42 + clouds * 2.8);
        float w2 = cos(domeUv.x * 1.6 - domeUv.y * 2.7 - uTime * 0.34 + cloudsDetail * 2.2);
        float curtain = smoothstep(0.35, 0.92, w1 * 0.55 + w2 * 0.45 + 0.18);
        float verticalGrad = smoothstep(0.14, 0.36, elev) * (1.0 - smoothstep(0.62, 0.94, elev));
        float auroraMask = curtain * verticalGrad;
        vec3 auroraCol = mix(vec3(0.35, 0.94, 1.0), vec3(0.28, 0.88, 0.72), 0.5 + 0.5 * w2);
        skyColor += auroraCol * (auroraMask * 0.72);
        phenAlpha = auroraMask * 0.58;
    } else if (theme < 3.5) {
        // 3: VOLCANIC_ASH (Rodan) - rolling pyroclastic ash billows with molten fissures & ember horizon
        float ashDense = smoothstep(0.28, 0.84, clouds * 0.62 + cloudsDetail * 0.42);
        float fissure = smoothstep(0.58, 0.88, cloudsDetail) * (1.0 - elev * 0.55);
        float emberHorizon = pow(max(1.0 - elev, 1e-4), 2.8) * (0.45 + 0.55 * density);
        skyColor = mix(skyColor * 0.58, baseSky * 0.35, ashDense * 0.65);
        skyColor += vec3(1.0, 0.28, 0.06) * (fissure * 0.52 + emberHorizon * 0.72);
        phenAlpha = clamp(ashDense * 0.68 + emberHorizon * 0.35, 0.0, 0.86);
    } else if (theme < 4.5) {
        // 4: DIVINE_MIST (Mothra) - clearing golden-pearl cloud sea & warm dawn radiance
        float silverLining = smoothstep(0.52, 0.88, clouds * 0.6 + cloudsDetail * 0.45);
        float dawnGlow = exp(-elev * 2.8) * 0.45;
        skyColor += vec3(1.0, 0.92, 0.62) * (silverLining * 0.38 + dawnGlow * 0.55);
        phenAlpha = clamp(silverLining * 0.45 + dawnGlow * 0.35, 0.0, 0.82);
    } else if (theme < 5.5) {
        // 5: COSMIC_RIFT (SpaceGodzilla) - oblique Milky-Way violet nebula band & 3D starfield
        float bandCoord = d.x * 0.65 - d.z * 0.75 + 0.24 * (fbm(domeUv * 1.55) - 0.5);
        float milkyWay = exp(-pow(bandCoord / 0.28, 2.0)) * fbm(domeUv * 2.4 + vec2(uTime * 0.03));
        float stars = starField(domeUv * 18.0) * (0.45 + 0.55 * elev) * (1.0 - clouds * 0.45);
        skyColor = mix(skyColor * 0.72, vec3(0.03, 0.015, 0.07), skyBand * 0.55);
        skyColor += vec3(0.76, 0.34, 1.0) * (milkyWay * 0.85) + vec3(0.92, 0.88, 1.0) * (stars * 1.15);
        phenAlpha = clamp(milkyWay * 0.65 + skyBand * 0.42, 0.0, 0.86);
    } else if (theme < 6.5) {
        // 6: CRIMSON_ECLIPSE (Destoroyah / Battra) - apocalyptic dark crimson-violet thunderclouds & flashes
        float infernoClouds = smoothstep(0.28, 0.85, clouds * 0.65 + cloudsDetail * 0.42);
        float bloodHorizon = exp(-elev * 4.2) * (0.55 + 0.45 * density);
        float cloudArc = smoothstep(0.62, 0.88, noise2d(domeUv * 2.4 + vec2(floor(uTime * 2.6) * 3.9)));
        skyColor = mix(skyColor * 0.55, vec3(0.18, 0.02, 0.06), infernoClouds * 0.62);
        skyColor += uCloudGlowColor.rgb * (flash * cloudArc * 1.15) + vec3(0.88, 0.14, 0.24) * (bloodHorizon * 0.65);
        phenAlpha = clamp(infernoClouds * 0.66 + bloodHorizon * 0.42, 0.0, 0.86);
    } else if (theme < 7.5) {
        // 7: BIO_SPORE (Biollante / Hedorah) - thick isotropic canopy fog & drifting mist clouds
        float canopyFog = smoothstep(0.26, 0.84, clouds * 0.58 + cloudsDetail * 0.48);
        float mistWisps = smoothstep(0.55, 0.88, fbm(domeUv * 2.6 + vec2(uTime * 0.04, uTime * 0.02)));
        skyColor = mix(skyColor, uCloudGlowColor.rgb * 0.44 + baseSky * 0.35, canopyFog * 0.60);
        skyColor += uCloudGlowColor.rgb * (mistWisps * 0.22);
        phenAlpha = clamp(canopyFog * 0.62, 0.0, 0.84);
    } else {
        // 8: EMP_AURORA (MUTO / Gigan) - dark geomagnetic storm clouds & soft pulsing red veil
        float stormCover = smoothstep(0.26, 0.82, density);
        float geomagWave = smoothstep(0.32, 0.90, sin(domeUv.x * 1.8 - domeUv.y * 2.2 + uTime * 0.65 + clouds * 2.2));
        float veilMask = geomagWave * skyBand * (1.0 - smoothstep(0.65, 0.95, elev));
        skyColor = mix(skyColor, vec3(0.14, 0.04, 0.10), stormCover * 0.55);
        skyColor += uCloudGlowColor.rgb * (veilMask * (0.38 + 0.45 * flash));
        phenAlpha = clamp(stormCover * 0.56 + veilMask * 0.42, 0.0, 0.84);
    }

    // Gentle distant underlighting toward kaiju energy blasts only (no geometric rings)
    vec2 entHoriz = uEntityDir.xz;
    float entLen = length(entHoriz);
    vec2 hDir = entLen > 1e-4 ? (entHoriz / entLen) : vec2(0.0, -1.0);
    vec3 entDir = normalize(vec3(hDir.x, clamp(uEntityDir.y, -0.25, 0.75), hDir.y));
    float toward = pow(max(0.0, dot(d, entDir)), 3.5);
    skyColor += uCloudGlowColor.rgb * (toward * (0.14 + 0.52 * skillEnergy) * (1.0 - elev * 0.55));

    float baseAlpha = horizonFade * mix(0.46, 0.82, max(density * 0.72, elev * 0.78));
    float alpha = intensity * vertexColor.a * max(baseAlpha, phenAlpha * horizonFade);
    fragColor = vec4(skyColor, clamp(alpha, 0.0, 0.88));
}
