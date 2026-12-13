#version 150
// 江南水乡·水墨合成（Iris 管线用）
//
// 注意：所有辅助函数都必须使用 sreJn 前缀的独占名字。
// Iris 会用自带的 glsl-transformer 改写 core 着色器源码并注入自己的工具函数，
// 如果这里用了 noise2 / luma / sampleDepth 这类通用名，会和注入的声明撞名，
// GLSL 报 "overloaded functions must have the same return type"，
// 进而在 Iris 下编译失败、整个资源重载失败（客户端会进入 Recovery 状态）。

uniform sampler2D DiffuseSampler;
uniform sampler2D DepthSampler;
uniform mat4 InverseProjection;
uniform vec2 OutSize;
uniform float Strength;
uniform float BlackoutFactor;

in vec2 texCoord;
out vec4 fragColor;

float sreJnHash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 41.3);
    return fract(p.x * p.y);
}

float sreJnNoise2(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(sreJnHash21(i), sreJnHash21(i + vec2(1.0, 0.0)), f.x),
        mix(sreJnHash21(i + vec2(0.0, 1.0)), sreJnHash21(i + vec2(1.0, 1.0)), f.x),
        f.y
    );
}

float sreJnLuma(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

float sreJnSampleDepth(vec2 uv) {
    return texture(DepthSampler, clamp(uv, vec2(0.001), vec2(0.999))).r;
}

vec3 sreJnReconstructView(vec2 uv, float depth) {
    vec4 clipPos = vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 viewPos = InverseProjection * clipPos;
    return viewPos.xyz / max(abs(viewPos.w), 0.0001);
}

float sreJnViewDist(vec2 uv, float depth) {
    if (depth >= 0.9992 || depth <= 0.0005) {
        return 140.0;
    }
    return length(sreJnReconstructView(uv, depth));
}

float sreJnBrushContour(vec2 uv, vec2 px, vec2 fragPx, float centerDepth, float centerDist) {
    if (centerDepth >= 0.9992) {
        return 0.0;
    }
    vec2 uvR = clamp(uv + vec2(px.x * 1.15, 0.0), vec2(0.001), vec2(0.999));
    vec2 uvL = clamp(uv - vec2(px.x * 1.15, 0.0), vec2(0.001), vec2(0.999));
    vec2 uvU = clamp(uv + vec2(0.0, px.y * 1.15), vec2(0.001), vec2(0.999));
    vec2 uvD = clamp(uv - vec2(0.0, px.y * 1.15), vec2(0.001), vec2(0.999));

    float dR = sreJnViewDist(uvR, sreJnSampleDepth(uvR));
    float dL = sreJnViewDist(uvL, sreJnSampleDepth(uvL));
    float dU = sreJnViewDist(uvU, sreJnSampleDepth(uvU));
    float dD = sreJnViewDist(uvD, sreJnSampleDepth(uvD));

    float depthJump = max(max(abs(centerDist - dR), abs(centerDist - dL)),
                          max(abs(centerDist - dU), abs(centerDist - dD)));
    float relThreshold = max(0.32, centerDist * 0.065);
    float silEdge = smoothstep(relThreshold, relThreshold * 2.2, depthJump);

    vec3 pC = sreJnReconstructView(uv, centerDepth);
    vec3 pR = sreJnReconstructView(uvR, sreJnSampleDepth(uvR));
    vec3 pU = sreJnReconstructView(uvU, sreJnSampleDepth(uvU));
    vec3 pL = sreJnReconstructView(uvL, sreJnSampleDepth(uvL));
    vec3 pD = sreJnReconstructView(uvD, sreJnSampleDepth(uvD));
    vec3 nC = normalize(cross(pR - pC, pU - pC));
    vec3 nOpp = normalize(cross(pC - pL, pC - pD));
    float crease = 1.0 - clamp(dot(nC, nOpp), -1.0, 1.0);
    float normalEdge = smoothstep(0.38, 0.86, crease) * 0.60;

    float feibai = 0.78 + 0.22 * sreJnNoise2(fragPx * 0.085);
    float distFade = 1.0 - smoothstep(26.0, 60.0, centerDist);
    return clamp(max(silEdge, normalEdge) * feibai * distFade, 0.0, 1.0);
}

void main() {
    vec4 orig = texture(DiffuseSampler, texCoord);
    if (Strength <= 0.001) {
        fragColor = orig;
        return;
    }

    float centerDepth = sreJnSampleDepth(texCoord);
    vec2 px = 1.0 / max(OutSize, vec2(1.0));
    vec2 fragPx = texCoord * OutSize;
    float dist = sreJnViewDist(texCoord, centerDepth);
    bool isSky = centerDepth >= 0.9992;

    float paperFiber = sreJnNoise2(fragPx * 0.34) * 0.6 + sreJnNoise2(fragPx * 0.92) * 0.4;
    vec3 xuanPaper = vec3(0.945, 0.928, 0.876) * (0.985 + 0.024 * paperFiber);
    vec3 pineInk = vec3(0.09, 0.105, 0.115);

    vec3 cR = texture(DiffuseSampler, clamp(texCoord + vec2(px.x * 0.8, 0.0), vec2(0.001), vec2(0.999))).rgb;
    vec3 cL = texture(DiffuseSampler, clamp(texCoord - vec2(px.x * 0.8, 0.0), vec2(0.001), vec2(0.999))).rgb;
    vec3 cU = texture(DiffuseSampler, clamp(texCoord + vec2(0.0, px.y * 0.8), vec2(0.001), vec2(0.999))).rgb;
    vec3 cD = texture(DiffuseSampler, clamp(texCoord - vec2(0.0, px.y * 0.8), vec2(0.001), vec2(0.999))).rgb;
    vec3 softRgb = (orig.rgb * 3.2 + cR + cL + cU + cD) / 7.2;

    float lum = sreJnLuma(softRgb);
    float t1 = smoothstep(0.08, 0.19, lum);
    float t2 = smoothstep(0.26, 0.40, lum);
    float t3 = smoothstep(0.48, 0.64, lum);
    float t4 = smoothstep(0.72, 0.88, lum);
    float fiveTone = 0.07 + t1 * 0.18 + t2 * 0.24 + t3 * 0.25 + t4 * 0.24;
    float inkShade = mix(lum, fiveTone, 0.48);

    float blueW = smoothstep(-0.04, 0.22, softRgb.b - softRgb.r);
    float greenW = smoothstep(-0.03, 0.20, softRgb.g - softRgb.r * 0.84);
    float warmW = smoothstep(0.03, 0.28, softRgb.r - softRgb.b);

    vec3 shiQing = vec3(0.24, 0.48, 0.56);
    vec3 shiLv = vec3(0.30, 0.54, 0.44);
    vec3 zheShi = vec3(0.68, 0.52, 0.34);

    vec3 washTint = mix(vec3(0.48, 0.52, 0.50), zheShi, warmW * 0.65);
    washTint = mix(washTint, shiLv, greenW * 0.72);
    washTint = mix(washTint, shiQing, blueW * 0.72);

    vec3 monoInk = mix(pineInk, xuanPaper, inkShade);
    vec3 lightWash = mix(monoInk, washTint * (0.38 + 0.82 * inkShade), isSky ? 0.28 : 0.44);
    vec3 painted = mix(lightWash, softRgb * (0.45 + 0.55 * inkShade), 0.18);

    float crimsonDom = orig.r - max(orig.g, orig.b);
    float lanternWarm = smoothstep(0.13, 0.36, crimsonDom) * smoothstep(0.18, 0.54, orig.r);
    float maxC = max(orig.r, max(orig.g, orig.b));
    float minC = min(orig.r, min(orig.g, orig.b));
    float vividBeacon = smoothstep(0.34, 0.62, maxC - minC) * (isSky ? 0.0 : 1.0);
    vec3 cinnabar = mix(orig.rgb, vec3(0.88, 0.28, 0.20) * (0.38 + 0.82 * lum), 0.28);
    painted = mix(painted, cinnabar, clamp(lanternWarm * 0.88, 0.0, 0.88));
    painted = mix(painted, orig.rgb, vividBeacon * 0.55);

    float contour = sreJnBrushContour(texCoord, px, fragPx, centerDepth, dist);
    painted = mix(painted, pineInk, contour * 0.48);

    float blk = clamp(BlackoutFactor, 0.0, 1.0);
    // 距离雾不使用屏幕坐标噪声，避免随转头滑动。
    vec3 mistyCol = mix(mix(vec3(0.78, 0.84, 0.82), xuanPaper, 0.58), vec3(0.12, 0.15, 0.18), blk * 0.84);
    float mistStart = mix(26.0, 10.0, blk);
    float mistEnd = mix(68.0, 28.0, blk);
    float mistW = isSky ? mix(0.24, 0.55, blk) : smoothstep(mistStart, mistEnd, dist) * mix(0.46, 0.78, blk);
    painted = mix(painted, mistyCol, mistW * 0.79);
    painted *= mix(1.0, 0.68, blk * 0.55);

    vec2 centered = (texCoord - 0.5) * 2.0;
    float rim = smoothstep(0.80, 1.42, length(centered));
    painted = mix(painted, painted * vec3(0.86, 0.81, 0.71), rim * 0.22);

    fragColor = vec4(mix(orig.rgb, clamp(painted, 0.0, 1.0), Strength), orig.a);
}
