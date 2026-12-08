#version 150

in vec3 Position;
in vec2 UV0;

uniform mat4 ModelViewMat;
uniform mat4 ProjMat;

out vec2 texCoord;
out vec3 vDir;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    texCoord = UV0;
    // 顶点是「以摄像机为中心的球面点」，归一化后就是该像素对应的世界方向，
    // 用来在 shader 里叠加与贴图无关的高分辨率细节。
    vDir = normalize(Position);
}
