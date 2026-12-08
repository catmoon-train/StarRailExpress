#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec4 texel = texture(Sampler0, texCoord);
    // 天空盒按不透明处理：即使贴图带透明通道也强制 alpha=1，避免露出清屏色。
    fragColor = vec4(texel.rgb * ColorModulator.rgb, 1.0);
}
