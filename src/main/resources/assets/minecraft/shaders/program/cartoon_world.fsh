#version 150

uniform sampler2D DiffuseSampler;
uniform sampler2D DepthSampler;
uniform mat4 ProjectionInv;
uniform vec2 OutSize;
uniform float Strength;
uniform float Time;
uniform float HandPass;

in vec2 texCoord;
in vec2 oneTexel;
out vec4 fragColor;

void main() {
    vec4 src = texture(DiffuseSampler, texCoord);
    float z = texture(DepthSampler, texCoord).r;
    if (Strength <= 0.001 || (HandPass > 0.5 && z >= 0.9992)) {
        fragColor = src;
        return;
    }

    // 大轮廓用深度折线，小轮廓只取色块暗侧，避免在纹理上重复勾边。
    float scale = max(1.0, OutSize.y / 800.0);
    const vec2 offsets[4] = vec2[4](vec2(1,0), vec2(-1,0), vec2(0,1), vec2(0,-1));
    const vec3 luma = vec3(0.299, 0.587, 0.114);
    vec4 dz;
    float contrast = 0.0;
    vec3 sum = src.rgb * 1.5;
    float total = 1.5;
    for (int i = 0; i < 4; ++i) {
        vec2 uv = clamp(texCoord + offsets[i] * oneTexel * floor(scale * 1.55),
                        0.5 * oneTexel, 1.0 - 0.5 * oneTexel);
        dz[i] = (texture(DepthSampler, uv).r - z) / max(1.0 - z, 0.00045);
        vec3 c = texture(DiffuseSampler, uv).rgb;
        vec3 delta = c - src.rgb;
        contrast = max(contrast, dot(delta, luma));
        float weight = 1.0 - smoothstep(0.01, 0.115, dot(delta, delta) + abs(dz[i]));
        sum += weight * c;
        total += weight;
    }
    vec3 flatColor = sum / total;
    vec2 bend = abs(dz.xz + dz.yw);
    float contour = smoothstep(0.012, 0.085, max(bend.x, bend.y));
    float accent = smoothstep(0.14, 0.37, contrast);
    float y = dot(flatColor, luma);

    // 赛璐璐平涂，冷紫暗面与奶油色高光分版。
    float mid = smoothstep(0.205, 0.236, y);
    float lit = smoothstep(0.405, 0.444, y);
    float high = smoothstep(0.69, 0.734, y);
    float band = 0.10 + 0.238 * mid + 0.285 * lit + 0.274 * high;
    vec3 paint = vec3(mix(band, y, 0.23)) + (flatColor - y) * 1.32;
    paint += vec3(0.0, 0.025, 0.092) * (1.0 - lit) + vec3(0.085, 0.04, -0.035) * high;

    // 旋转网版，阴影越深网点越大；点缘保留约一像素过渡。
    vec2 grid = mat2(0.866, 0.5, -0.5, 0.866) * (texCoord * OutSize) / (6.0 * scale);
    float radius = 0.37 * (1.0 - smoothstep(0.10, 0.55, y));
    float dots = 1.0 - smoothstep(radius - 0.09, radius + 0.09, length(fract(grid) - 0.5));
    paint = mix(paint, vec3(0.05, 0.035, 0.115), dots * 0.43 * (1.0 - lit));
    vec4 v = ProjectionInv * vec4(texCoord * 2.0 - 1.0, z * 2.0 - 1.0, 1.0);
    float dist = abs(v.z) / max(abs(v.w), 0.00001);
    float farFade = HandPass > 0.5 ? 0.0 : smoothstep(20.0, 76.0, dist);
    float edge = max(contour * 0.96, accent * 0.68) * (1.0 - 0.56 * farFade);
    vec3 result = mix(paint, vec3(0.038, 0.024, 0.08) + flatColor * 0.075, edge);
    result = mix(result, vec3(0.65, 0.82, 0.98), farFade * (0.16 + 0.009 * sin(Time * 0.45)));
    fragColor = vec4(mix(src.rgb, clamp(result, 0.0, 1.0), Strength), src.a);
}
