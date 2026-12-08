#version 150

uniform sampler2D DiffuseSampler;
uniform vec2 OutSize;
uniform float Strength;
uniform float Time;

in vec2 texCoord;
out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 41.3);
    return fract(p.x * p.y);
}

float noise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash21(i), hash21(i + vec2(1.0, 0.0)), f.x),
        mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), f.x),
        f.y
    );
}

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * noise2(p);
        p = p * 2.07 + vec2(7.3, 13.1);
        a *= 0.5;
    }
    return v;
}

float luma(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

float sobelEdge(vec2 uv, vec2 px) {
    float tl = luma(texture(DiffuseSampler, uv + vec2(-px.x, -px.y)).rgb);
    float t  = luma(texture(DiffuseSampler, uv + vec2( 0.0,  -px.y)).rgb);
    float tr = luma(texture(DiffuseSampler, uv + vec2( px.x, -px.y)).rgb);
    float l  = luma(texture(DiffuseSampler, uv + vec2(-px.x,  0.0 )).rgb);
    float r  = luma(texture(DiffuseSampler, uv + vec2( px.x,  0.0 )).rgb);
    float bl = luma(texture(DiffuseSampler, uv + vec2(-px.x,  px.y)).rgb);
    float b  = luma(texture(DiffuseSampler, uv + vec2( 0.0,   px.y)).rgb);
    float br = luma(texture(DiffuseSampler, uv + vec2( px.x,  px.y)).rgb);
    float gx = -tl - 2.0 * l - bl + tr + 2.0 * r + br;
    float gy = -tl - 2.0 * t - tr + bl + 2.0 * b + br;
    return sqrt(gx * gx + gy * gy);
}

void main() {
    vec4 orig = texture(DiffuseSampler, texCoord);
    if (Strength <= 0.001) {
        fragColor = orig;
        return;
    }

    vec2 px = 1.0 / max(OutSize, vec2(1.0));
    vec2 fragPx = texCoord * OutSize;

    // 1. 宣纸纤维肌理（古绢熟宣底色）
    float fiber1 = noise2(fragPx * 0.24);
    float fiber2 = noise2(fragPx * 0.72 + vec2(19.4, 7.1));
    vec3 xuanPaper = vec3(0.955, 0.912, 0.812) * (0.95 + 0.05 * fiber1 + 0.03 * (fiber2 - 0.5));

    // 2. 横向皴擦晕染滤波（传统国画水平皴笔与渲染）
    vec3 wash = (
        texture(DiffuseSampler, clamp(texCoord, vec2(0.001), vec2(0.999))).rgb * 2.0 +
        texture(DiffuseSampler, clamp(texCoord + vec2( 1.6, 0.3) * px, vec2(0.001), vec2(0.999))).rgb +
        texture(DiffuseSampler, clamp(texCoord + vec2(-1.6, -0.3) * px, vec2(0.001), vec2(0.999))).rgb +
        texture(DiffuseSampler, clamp(texCoord + vec2( 3.2, 0.0) * px, vec2(0.001), vec2(0.999))).rgb * 0.7 +
        texture(DiffuseSampler, clamp(texCoord + vec2(-3.2, 0.0) * px, vec2(0.001), vec2(0.999))).rgb * 0.7
    ) / 5.4;

    // 3. 青绿山水矿彩谐调：石青（蓝）、石绿（青绿）、赭石（暖褐）、朱砂（红调）
    float lum = luma(wash);
    float cyanBlueWeight = clamp((wash.b - wash.r) * 1.9 + 0.25, 0.0, 1.0);
    float greenWeight = clamp((wash.g - wash.r * 0.7) * 1.8, 0.0, 1.0);
    float warmWeight = clamp((wash.r - wash.b) * 1.6, 0.0, 1.0);

    vec3 shiQing = vec3(0.16, 0.44, 0.56);   // 石青
    vec3 shiLv   = vec3(0.24, 0.58, 0.48);   // 石绿
    vec3 zheShi  = vec3(0.68, 0.47, 0.28);   // 赭石
    vec3 zhuSha  = vec3(0.76, 0.24, 0.18);   // 朱砂点缀

    vec3 mineralTarget = mix(zheShi, shiLv, greenWeight);
    mineralTarget = mix(mineralTarget, shiQing, cyanBlueWeight * 0.75);
    if (warmWeight > 0.45 && wash.r > wash.g * 1.35) {
        mineralTarget = mix(mineralTarget, zhuSha, 0.65);
    }

    // 保留部分原色阶，与青绿矿彩融合后再转入熟宣纸水彩明度
    vec3 pigment = mix(wash, mineralTarget * (0.45 + 0.95 * lum), 0.56);
    float pigmentTone = smoothstep(0.04, 0.92, lum);
    // 高光向宣纸留白退让
    vec3 painted = mix(pigment, xuanPaper, smoothstep(0.64, 0.96, pigmentTone) * 0.78);
    // 暗部不过死黑，保留松烟墨韵
    painted = max(painted, vec3(0.08, 0.10, 0.11));

    // 4. 松烟墨线勾勒 + 飞白笔意
    float brushNoise = 0.62 + 0.55 * fbm(fragPx * 0.06);
    float edge = sobelEdge(texCoord, px * 1.15) * brushNoise;
    float inkLine = smoothstep(0.15, 0.36, edge);
    vec3 pineInk = vec3(0.10, 0.11, 0.12);
    painted = mix(painted, pineInk, inkLine * 0.80);

    // 5. 流动云岚（浅淡古风雾气横穿留白处）
    float mist = fbm(vec2(texCoord.x * 3.8 - Time * 0.035, texCoord.y * 5.2 + 1.7));
    float mistBand = smoothstep(0.45, 0.85, mist) * (1.0 - abs(texCoord.y - 0.56) * 1.4);
    painted = mix(painted, xuanPaper, clamp(mistBand, 0.0, 0.35));

    // 6. 古画画轴四边微晕旧黄边缘
    vec2 centered = (texCoord - 0.5) * 2.0;
    float scrollVignette = smoothstep(0.65, 1.32, length(centered));
    vec3 agedRim = vec3(0.76, 0.67, 0.49);
    painted = mix(painted, painted * agedRim, scrollVignette * 0.42);

    fragColor = vec4(mix(orig.rgb, clamp(painted, 0.0, 1.0), Strength), orig.a);
}
