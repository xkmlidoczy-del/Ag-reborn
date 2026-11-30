#version 150

in vec3 Position;
in vec4 Color;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
uniform mat4 ToWorldAxes;
uniform vec3 CameraOffset;

out vec3 rockPosition;
out vec3 rockColor;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    rockPosition = (ToWorldAxes * vec4(Position, 1.0)).xyz + CameraOffset;
    rockColor = Color.rgb;
}
