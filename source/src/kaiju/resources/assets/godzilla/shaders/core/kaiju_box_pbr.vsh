#version 150

#moj_import <fog.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in ivec2 UV1;
in ivec2 UV2;
in vec3 Normal;

uniform sampler2D Sampler1;
uniform sampler2D Sampler2;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform int FogShape;
uniform vec3 Light0_Direction;
uniform vec3 Light1_Direction;

out float vertexDistance;
out vec4 vertexColor;
out vec4 lightMapColor;
out vec4 overlayColor;
out vec2 texCoord0;
out vec3 viewNormal;
out vec3 viewPos;
out vec3 light0View;
out vec3 light1View;
out float worldNormalY;

void main() {
    vec4 mvPos = ModelViewMat * vec4(Position, 1.0);
    gl_Position = ProjMat * mvPos;

    mat3 mv3 = mat3(ModelViewMat);
    vec3 safeNorm = dot(Normal, Normal) > 1e-6 ? normalize(Normal) : vec3(0.0, 1.0, 0.0);
    vec3 safeL0 = dot(Light0_Direction, Light0_Direction) > 1e-6 ? normalize(Light0_Direction) : vec3(0.2, 0.9, -0.4);
    vec3 safeL1 = dot(Light1_Direction, Light1_Direction) > 1e-6 ? normalize(Light1_Direction) : vec3(-0.2, 0.8, 0.5);

    viewPos = mvPos.xyz;
    viewNormal = normalize(mv3 * safeNorm);
    worldNormalY = safeNorm.y;
    light0View = normalize(mv3 * safeL0);
    light1View = normalize(mv3 * safeL1);

    vertexDistance = fog_distance(mvPos.xyz, FogShape);
    vertexColor = Color;
    lightMapColor = texelFetch(Sampler2, UV2 / 16, 0);
    overlayColor = texelFetch(Sampler1, UV1, 0);
    texCoord0 = UV0;
}
