#version 150

in vec3 Position;
uniform mat4 InverseProjection;
uniform mat4 InverseModelView;

out vec2 texCoord;
out vec3 worldRay;

void main() {
    gl_Position = vec4(Position, 1.0);
    texCoord = Position.xy * 0.5 + 0.5;
    // 全屏四边形的 w 恒为 1，未归一化的射线可线性插值。
    // 原先逐像素除以正数 abs(view.w) 会被最后的 normalize 抵消。
    vec4 view = InverseProjection * vec4(Position.xy, 1.0, 1.0);
    worldRay = mat3(InverseModelView) * view.xyz;
}
