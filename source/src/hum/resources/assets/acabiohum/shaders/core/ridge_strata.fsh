#version 150

in vec3 rockPosition;
in vec3 rockColor;
out vec4 fragColor;

const float TAU = 6.28318530718;

// A periodic field keeps the bedding stationary even near the Minecraft world border.
float rockHash(vec3 cell) {
    cell = mod(cell, 256.0);
    vec3 p = fract(cell * vec3(.1031, .1030, .0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

float rockGrain(vec3 position) {
    vec3 cell = floor(position);
    vec3 f = fract(position);
    f = f * f * (3.0 - 2.0 * f);
    float low = mix(mix(rockHash(cell), rockHash(cell + vec3(1,0,0)), f.x),
                    mix(rockHash(cell + vec3(0,1,0)), rockHash(cell + vec3(1,1,0)), f.x), f.y);
    float high = mix(mix(rockHash(cell + vec3(0,0,1)), rockHash(cell + vec3(1,0,1)), f.x),
                     mix(rockHash(cell + vec3(0,1,1)), rockHash(cell + vec3(1,1,1)), f.x), f.y);
    return mix(low, high, f.z);
}

void main() {
    vec3 p = rockPosition;
    float fold = .77 * sin(TAU * dot(p.xz, vec2(2,1)) / 32.0)
               + .18 * sin(TAU * dot(p.xz, vec2(1,-2)) / 8.0);
    float bed = p.y * .78 + .25 * p.x - .125 * p.z + fold + .08 * rockGrain(p * 1.5);
    float edge = abs(fract(bed) - .5);
    float aa = clamp(fwidth(bed), .008, .16);
    float seam = 1.0 - smoothstep(.012, .035 + aa, edge);
    float lamina = .5 + .5 * sin(TAU * bed * .25);
    float grain = rockGrain(p * 3.7);
    float fissure = fract(dot(p, vec3(.32, .09, -.17)) + .08 * rockGrain(p * .63));
    float pocket = (1.0 - smoothstep(.0, .10, abs(fissure - .5)))
            * smoothstep(.36, .63, rockGrain(p * .72));
    float vein = 1.0 - smoothstep(.02, .045 + aa, abs(fract(bed * .5 + .17) - .5));
    vec3 normal = normalize(cross(dFdx(p), dFdy(p)));
    float light = .63 + .28 * abs(dot(normal, normalize(vec3(-.45,.86,-.42)))) + .09 * abs(normal.y);
    vec3 slate = mix(vec3(.24,.285,.325), vec3(.50,.43,.335), lamina * lamina);
    vec3 color = mix(slate, rockColor, .27) * light * (.92 + .13 * grain) * (1.0 - .37 * seam - .23 * pocket);
    color += vec3(.18,.14,.09) * vein * smoothstep(.36,.70,rockGrain(p * .5));
    fragColor = vec4(color, 1.0);
}
