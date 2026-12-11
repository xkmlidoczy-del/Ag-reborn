#version 150

uniform sampler2D Sampler0;
uniform sampler2D SceneDepth;
uniform mat4 ProjMat;
uniform vec4 ColorModulator;
uniform vec2 ScreenSize;
uniform float UseSceneDepth;
uniform float Softness;

in vec2 vUv;
in vec4 vColor;
in float vViewDist;

out vec4 fragColor;

float linearizeDepth(float d) {
    float zNdc = d * 2.0 - 1.0;
    return ProjMat[3][2] / min(-0.00001, zNdc + ProjMat[2][2]);
}

void main() {
    vec4 tex = texture(Sampler0, vUv);
    if (tex.a < 0.01) discard;

    float depthFade = 1.0;
    if (UseSceneDepth > 0.5 && ScreenSize.x > 1.0 && ScreenSize.y > 1.0) {
        vec2 screenUv = clamp(gl_FragCoord.xy / ScreenSize, vec2(0.001), vec2(0.999));
        float sceneZ = linearizeDepth(texture(SceneDepth, screenUv).r);
        float partZ = linearizeDepth(gl_FragCoord.z);
        float diff = sceneZ - partZ;
        depthFade = smoothstep(0.0, max(0.1, Softness), diff);
    }

    float nearFade = smoothstep(0.18, 0.85, vViewDist);
    vec4 col = tex * vColor * ColorModulator;
    col.a *= depthFade * nearFade;
    if (col.a < 0.01) discard;
    fragColor = col;
}
