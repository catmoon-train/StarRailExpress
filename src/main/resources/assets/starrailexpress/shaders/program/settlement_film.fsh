#version 150

uniform sampler2D DiffuseSampler;
uniform vec2 InSize;
uniform float SettlementTime;
uniform float SettlementBlur;
in vec2 texCoord;
out vec4 fragColor;

vec3 sampleColor(vec2 uv) {
    return texture(DiffuseSampler, clamp(uv, 0.001, 0.999)).rgb;
}

void main() {
    vec2 pixel = vec2(max(1.0, SettlementBlur)) / InSize;
    vec3 original = sampleColor(texCoord);
    vec3 left = sampleColor(texCoord - vec2(pixel.x, 0.0));
    vec3 right = sampleColor(texCoord + vec2(pixel.x, 0.0));
    vec3 up = sampleColor(texCoord + vec2(0.0, pixel.y));
    vec3 down = sampleColor(texCoord - vec2(0.0, pixel.y));
    vec3 soft = original * 0.4 + (left + right + up + down) * 0.15;
    vec3 color = mix(original, soft, clamp(SettlementBlur / 2.0, 0.0, 1.0));

    // 电影胶片平滑 S 曲线对比度与暗冷/高光暖金分离调色
    float luma = dot(color, vec3(0.2126, 0.7152, 0.0722));
    vec3 contrasted = mix(color, smoothstep(0.0, 1.0, color), 0.28);
    color = mix(vec3(luma), contrasted, 0.94);

    float shadowMask = 1.0 - smoothstep(0.05, 0.42, luma);
    float highlightMask = smoothstep(0.45, 0.95, luma);
    color += vec3(-0.008, 0.002, 0.022) * shadowMask;
    color += vec3(0.028, 0.015, -0.008) * highlightMask;

    // 柔和轮廓描边增强，避免过暗死黑
    float edge = max(length(right - left), length(up - down));
    float ink = smoothstep(0.26, 0.76, edge) * 0.24 * smoothstep(0.4, 2.0, SettlementTime);
    color *= 1.0 - ink;

    vec2 centered = texCoord * 2.0 - 1.0;
    color *= 1.0 - smoothstep(0.55, 1.78, dot(centered, centered)) * 0.22;
    fragColor = vec4(clamp(color, 0.0, 1.0), 1.0);
}
