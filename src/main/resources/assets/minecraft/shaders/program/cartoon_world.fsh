#version 150

uniform sampler2D DiffuseSampler;
uniform vec2 OutSize;
uniform float Strength;
uniform float Time;

in vec2 texCoord;
out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 34.23);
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

float luma(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

// 感知色彩差异（同时捕捉亮度边与同亮度色块边，保证手持物品与方块纹理都有可爱轮廓）
float colorDiff(vec3 a, vec3 b) {
    vec3 d = a - b;
    return length(d * vec3(1.15, 1.25, 1.05));
}

float scharrEdge(vec2 uv, vec2 px) {
    vec3 c00 = texture(DiffuseSampler, uv + vec2(-px.x, -px.y)).rgb;
    vec3 c10 = texture(DiffuseSampler, uv + vec2( 0.0,  -px.y)).rgb;
    vec3 c20 = texture(DiffuseSampler, uv + vec2( px.x, -px.y)).rgb;
    vec3 c01 = texture(DiffuseSampler, uv + vec2(-px.x,  0.0 )).rgb;
    vec3 c21 = texture(DiffuseSampler, uv + vec2( px.x,  0.0 )).rgb;
    vec3 c02 = texture(DiffuseSampler, uv + vec2(-px.x,  px.y)).rgb;
    vec3 c12 = texture(DiffuseSampler, uv + vec2( 0.0,   px.y)).rgb;
    vec3 c22 = texture(DiffuseSampler, uv + vec2( px.x,  px.y)).rgb;

    vec3 gx = -3.0 * c00 - 10.0 * c01 - 3.0 * c02 + 3.0 * c20 + 10.0 * c21 + 3.0 * c22;
    vec3 gy = -3.0 * c00 - 10.0 * c10 - 3.0 * c20 + 3.0 * c02 + 10.0 * c12 + 3.0 * c22;
    return length(gx) * 0.065 + length(gy) * 0.065;
}

// 保边柔肤滤波：把像素方块/物品锐角噪点抚平成软萌插画质感
vec3 bilateralSmooth(vec2 uv, vec2 px, vec3 center) {
    vec3 sum = center * 2.2;
    float wSum = 2.2;
    const vec2 offs[8] = vec2[8](
        vec2( 1.2,  0.0), vec2(-1.2,  0.0), vec2(0.0,  1.2), vec2(0.0, -1.2),
        vec2( 1.8,  1.8), vec2(-1.8,  1.8), vec2(1.8, -1.8), vec2(-1.8, -1.8)
    );
    for (int i = 0; i < 8; i++) {
        vec3 s = texture(DiffuseSampler, clamp(uv + offs[i] * px, vec2(0.001), vec2(0.999))).rgb;
        float cd = colorDiff(center, s);
        float w = exp(-cd * cd * 22.0);
        sum += s * w;
        wSum += w;
    }
    return sum / wSum;
}

// 4-point 闪亮马卡龙星光点缀（出现在高光光源/玻璃/晶莹物品附近）
float cuteStarSparkle(vec2 fragCoord, float time) {
    float cellSize = 44.0;
    vec2 cell = floor(fragCoord / cellSize);
    float seed = hash21(cell + 17.3);
    if (seed < 0.86) return 0.0;
    vec2 local = fract(fragCoord / cellSize) - 0.5;
    vec2 jitter = vec2(hash21(cell + 1.9), hash21(cell + 4.7)) - 0.5;
    vec2 d = (local - jitter * 0.45) * cellSize;
    float crossArm = exp(-abs(d.x) * 0.75) * exp(-abs(d.y) * 0.18)
                   + exp(-abs(d.y) * 0.75) * exp(-abs(d.x) * 0.18);
    float twinkle = pow(0.5 + 0.5 * sin(time * (2.6 + seed * 3.0) + seed * 31.0), 3.0);
    return clamp(crossArm * 0.48 * twinkle, 0.0, 1.0);
}

void main() {
    vec4 orig = texture(DiffuseSampler, texCoord);
    if (Strength <= 0.001) {
        fragColor = orig;
        return;
    }

    vec2 px = 1.0 / max(OutSize, vec2(1.0));
    vec2 fragPx = texCoord * OutSize;

    // 1. 柔萌保边平滑
    vec3 smoothCol = bilateralSmooth(texCoord, px, orig.rgb);
    float lum = luma(smoothCol);

    // 2. 柔滑 4 阶赛璐珞萌系明暗分层（杜绝死黑阴影，使用薰衣草紫暖阴影 + 奶油粉高光）
    float band1 = smoothstep(0.16, 0.24, lum);
    float band2 = smoothstep(0.42, 0.50, lum);
    float band3 = smoothstep(0.72, 0.80, lum);
    float celLum = 0.20 + band1 * 0.24 + band2 * 0.28 + band3 * 0.26;
    float lumScale = celLum / max(lum, 0.04);

    vec3 huePreserved = smoothCol * mix(1.0, lumScale, 0.58);
    // 阴影染柔和薰衣草粉紫，亮部染暖奶油杏色
    vec3 shadowTint = mix(huePreserved, huePreserved * vec3(0.94, 0.88, 1.08) + vec3(0.05, 0.02, 0.08),
                          (1.0 - band1) * 0.65);
    vec3 highlightTint = shadowTint + vec3(0.05, 0.035, 0.015) * band3;

    // 3. 马卡龙糖果色饱和度提振
    float finalLum = luma(highlightTint);
    vec3 vibrant = mix(vec3(finalLum), highlightTint, 1.24);
    vibrant = clamp(vibrant + vec3(0.025, 0.015, 0.03), 0.0, 1.0);

    // 4. 柔和糖果漫反射高光光晕
    vec3 bloomTap = (
        texture(DiffuseSampler, clamp(texCoord + vec2(3.5, 0.0) * px, vec2(0.001), vec2(0.999))).rgb +
        texture(DiffuseSampler, clamp(texCoord - vec2(3.5, 0.0) * px, vec2(0.001), vec2(0.999))).rgb +
        texture(DiffuseSampler, clamp(texCoord + vec2(0.0, 3.5) * px, vec2(0.001), vec2(0.999))).rgb +
        texture(DiffuseSampler, clamp(texCoord - vec2(0.0, 3.5) * px, vec2(0.001), vec2(0.999))).rgb
    ) * 0.25;
    float bloomMask = smoothstep(0.68, 0.96, luma(bloomTap));
    vibrant += bloomTap * bloomMask * 0.22;

    // 亮部点缀灵动 4 角星光
    float sparkle = cuteStarSparkle(fragPx, Time) * smoothstep(0.66, 0.95, lum);
    vibrant = mix(vibrant, vec3(1.0, 0.96, 0.98), sparkle * 0.72);

    // 5. 灵动手绘彩色描边（6fps 动画手绘颤动 + 笔触粗细呼吸 + 双尺度轮廓检测）
    float boilTick = floor(Time * 6.0);
    vec2 wobble = vec2(
        noise2(fragPx * 0.085 + vec2(boilTick * 0.73, 1.9)) - 0.5,
        noise2(fragPx * 0.085 + vec2(3.1, boilTick * 0.91)) - 0.5
    ) * px * 0.85;
    vec2 lineUv = clamp(texCoord + wobble, vec2(0.002), vec2(0.998));

    float edgeFine = scharrEdge(lineUv, px * 0.85);
    float edgeBold = scharrEdge(lineUv, px * 1.65);
    float strokeWeight = 0.78 + 0.44 * noise2(fragPx * 0.045 + vec2(boilTick * 0.25));
    float rawEdge = max(edgeFine * 0.95, edgeBold * 0.78) * strokeWeight;
    float outline = smoothstep(0.24, 0.48, rawEdge);

    // 灵动彩色可可紫墨线（比死黑更软萌，且随物体固有色微调）
    vec3 warmInk = mix(vec3(0.24, 0.14, 0.28), smoothCol * 0.34, 0.42);
    vec3 cartoonCol = mix(vibrant, warmInk, outline * 0.84);

    // 极轻柔的奶油光晕暗角，增强插画感
    vec2 centered = texCoord - 0.5;
    float vignette = dot(centered, centered);
    cartoonCol = mix(cartoonCol, cartoonCol + vec3(0.06, 0.03, 0.07), smoothstep(0.25, 0.65, vignette) * 0.25);

    fragColor = vec4(mix(orig.rgb, clamp(cartoonCol, 0.0, 1.0), Strength), orig.a);
}
