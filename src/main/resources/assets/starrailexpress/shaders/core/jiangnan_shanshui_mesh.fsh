#version 150
// 江南水乡·山峦/水面网格着色器
//
// 辅助函数一律使用 sreJnMesh 前缀的独占名字，避免与 Iris 注入到 core 着色器里的
// 工具函数（noise2 / hash21 等）撞名，导致 Iris 下编译失败、资源重载失败。

uniform float Time;
uniform float BlackoutFactor;
uniform vec4 ColorModulator;

in vec3 vLocalPos;
in vec2 vProps; // x = 高度归一化/水面标记 (<0 为水面), y = 层深 (0近山, 1中山, 2远山, 3云/舟/雁)
in vec4 vColor;

out vec4 fragColor;

float sreJnMeshHash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 45.3);
    return fract(p.x * p.y);
}

float sreJnMeshNoise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(sreJnMeshHash21(i), sreJnMeshHash21(i + vec2(1.0, 0.0)), f.x),
        mix(sreJnMeshHash21(i + vec2(0.0, 1.0)), sreJnMeshHash21(i + vec2(1.0, 1.0)), f.x),
        f.y
    );
}

void main() {
    float blk = clamp(BlackoutFactor, 0.0, 1.0);
    vec3 mistPaper = mix(vec3(0.87, 0.89, 0.86), vec3(0.16, 0.19, 0.23), blk * 0.85);
    vec3 col = vColor.rgb;
    float alpha = vColor.a;

    if (vProps.x < -0.5) {
        // 外江镜面水波：随微风荡漾的水墨天光倒影
        float wave = sreJnMeshNoise2(vLocalPos.xz * 0.14 + vec2(Time * 0.15, -Time * 0.08));
        float distFade = smoothstep(78.0, 320.0, length(vLocalPos.xz));
        vec3 riverBase = mix(vec3(0.46, 0.56, 0.56), vec3(0.72, 0.78, 0.76), wave * 0.45);
        col = mix(riverBase, mistPaper, distFade * 0.88);
        col *= mix(1.0, 0.42, blk);
        fragColor = vec4(col, alpha) * ColorModulator;
        return;
    }

    if (vProps.y > 2.5) {
        // 云带 / 孤帆 / 归雁
        col = mix(col, mistPaper, blk * 0.55);
        fragColor = vec4(col, alpha) * ColorModulator;
        return;
    }

    // 江南群山：山顶焦墨披麻皴，山腰石青石绿晕染，山麓化入宣纸留白
    float h = clamp(vProps.x, 0.0, 1.0);
    float layer = clamp(vProps.y, 0.0, 2.0);
    float cun = sreJnMeshNoise2(vec2(vLocalPos.x * 0.08 + vLocalPos.z * 0.08, vLocalPos.y * 0.35));
    float stroke = smoothstep(0.48, 0.85, cun) * h;

    vec3 ridgeInk = mix(vec3(0.11, 0.15, 0.17), vec3(0.26, 0.34, 0.38), layer * 0.45);
    vec3 midMineral = mix(vec3(0.24, 0.43, 0.42), vec3(0.38, 0.52, 0.54), layer * 0.5);
    vec3 mountainCol = mix(midMineral, ridgeInk, clamp(h * 0.65 + stroke * 0.45, 0.0, 1.0));

    // 山麓 0.0 ~ 0.36 留白消隐于烟雨云海
    float footMist = 1.0 - smoothstep(0.05, 0.42, h);
    float layerMist = layer * 0.20;
    mountainCol = mix(mountainCol, mistPaper, clamp(footMist * 0.88 + layerMist, 0.0, 0.94));
    mountainCol *= mix(1.0, 0.45, blk * 0.75);

    fragColor = vec4(mountainCol, alpha) * ColorModulator;
}
