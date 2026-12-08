#version 150

in vec3 Position;
in vec4 Color;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;
// 球心所在位置：主城用世界原点（0,0,0），天空盒用摄像机位置。
// 减掉它之后 vDir 才是真正的视线方向，与球心无关。
uniform vec3 CameraPos;

out vec3 vDir;
out vec4 vColor;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    vDir = normalize(Position - CameraPos);
    vColor = Color;
}
