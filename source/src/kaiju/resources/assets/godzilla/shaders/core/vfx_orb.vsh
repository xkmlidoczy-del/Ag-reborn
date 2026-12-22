#version 150

in vec3 Position;
in vec4 Color;
in vec3 Normal;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform float uTime;
uniform vec4 uOrbParams; // x=hdrGain, y=useDepth(0/1), z=displacementAmp, w=unused

out vec3 localDir;
out vec4 vertexColor;
out vec3 viewNormal;
out vec3 viewPos;

void main() {
    vec3 n = normalize(Normal);
    // Subtle boiling displacement across sphere surface
    float wobble = sin(n.x * 9.0 + uTime * 3.1) * cos(n.y * 8.0 - uTime * 2.4) * sin(n.z * 7.0 + uTime * 2.7);
    vec3 displaced = Position + n * (wobble * uOrbParams.z);

    vec4 mvPos = ModelViewMat * vec4(displaced, 1.0);
    gl_Position = ProjMat * mvPos;
    localDir = n;
    vertexColor = Color;
    viewPos = mvPos.xyz;
    viewNormal = normalize(mat3(ModelViewMat) * n);
}
