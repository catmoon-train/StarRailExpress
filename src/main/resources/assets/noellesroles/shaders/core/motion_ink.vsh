#version 150
in vec3 Position;
in vec2 UV0;
in vec4 Color;
uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
out vec4 paint;
out vec2 local;
flat out int brush;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    paint = Color;
    brush = int(floor(UV0.x * 0.125 + 0.5));
    local = UV0 - vec2(8.0 * float(brush), 0.0);
}
