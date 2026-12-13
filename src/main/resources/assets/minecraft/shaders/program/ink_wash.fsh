#version 150

uniform sampler2D DiffuseSampler;
uniform sampler2D DepthSampler;
uniform mat4 ProjectionInv;
uniform vec2 OutSize;
uniform float Strength;
uniform float Time;
uniform float HandPass;

in vec2 texCoord;
out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 37.9);
    return fract(p.x * p.y);
}

float sreNoise2D(vec2 p) {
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

float sampleDepth(vec2 uv) {
    return texture(DepthSampler, clamp(uv, vec2(0.001), vec2(0.999))).r;
}

vec3 reconstructView(vec2 uv, float depth) {
    vec4 clipPos = vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 viewPos = ProjectionInv * clipPos;
    return viewPos.xyz / max(abs(viewPos.w), 0.0001);
}

float viewDist(vec2 uv, float depth) {
    if (depth >= 0.9992 || depth <= 0.0005) {
        return 120.0;
    }
    return length(reconstructView(uv, depth));
}

float brushSilhouette(vec2 uv, vec2 px, vec2 fragPx, float centerDepth, float centerDist) {
    if (centerDepth >= 0.9992) {
        return 0.0;
    }
    vec2 uvR = clamp(uv + vec2(px.x * 1.25, 0.0), vec2(0.001), vec2(0.999));
    vec2 uvL = clamp(uv - vec2(px.x * 1.25, 0.0), vec2(0.001), vec2(0.999));
    vec2 uvU = clamp(uv + vec2(0.0, px.y * 1.25), vec2(0.001), vec2(0.999));
    vec2 uvD = clamp(uv - vec2(0.0, px.y * 1.25), vec2(0.001), vec2(0.999));

    float dR = viewDist(uvR, sampleDepth(uvR));
    float dL = viewDist(uvL, sampleDepth(uvL));
    float dU = viewDist(uvU, sampleDepth(uvU));
    float dD = viewDist(uvD, sampleDepth(uvD));

    float depthJump = max(max(abs(centerDist - dR), abs(centerDist - dL)),
                          max(abs(centerDist - dU), abs(centerDist - dD)));
    float relThreshold = max(0.30, centerDist * 0.06);
    float silEdge = smoothstep(relThreshold, relThreshold * 2.2, depthJump);

    vec3 pC = reconstructView(uv, centerDepth);
    vec3 pR = reconstructView(uvR, sampleDepth(uvR));
    vec3 pU = reconstructView(uvU, sampleDepth(uvU));
    vec3 pL = reconstructView(uvL, sampleDepth(uvL));
    vec3 pD = reconstructView(uvD, sampleDepth(uvD));
    vec3 nC = normalize(cross(pR - pC, pU - pC));
    vec3 nOpp = normalize(cross(pC - pL, pC - pD));
    float crease = 1.0 - clamp(dot(nC, nOpp), -1.0, 1.0);
    float normalEdge = smoothstep(0.36, 0.85, crease) * 0.65;

    // 静态毛笔飞白韵律（不随时间蠕动闪烁）
    float brushVar = 0.78 + 0.22 * sreNoise2D(fragPx * 0.09);
    float distFade = 1.0 - smoothstep(26.0, 60.0, centerDist);
    return clamp(max(silEdge, normalEdge) * brushVar * distFade, 0.0, 1.0);
}

void main() {
    vec4 orig = texture(DiffuseSampler, texCoord);
    if (Strength <= 0.001) {
        fragColor = orig;
        return;
    }

    float centerDepth = sampleDepth(texCoord);
    if (HandPass > 0.5 && centerDepth >= 0.9992) {
        fragColor = orig;
        return;
    }

    vec2 px = 1.0 / max(OutSize, vec2(1.0));
    vec2 fragPx = texCoord * OutSize;
    float dist = viewDist(texCoord, centerDepth);
    bool isSky = centerDepth >= 0.9992;

    // 1. 细腻静态生宣纸肌理
    float fiber = sreNoise2D(fragPx * 0.35) * 0.65 + sreNoise2D(fragPx * 0.95) * 0.35;
    vec3 xuanPaper = vec3(0.945, 0.928, 0.885) * (0.985 + 0.025 * fiber);
    vec3 pineInk = vec3(0.085, 0.092, 0.105);

    // 2. 轻柔保边晕染（保留细节与建筑可读性）
    vec3 cR = texture(DiffuseSampler, clamp(texCoord + vec2(px.x, 0.0), vec2(0.001), vec2(0.999))).rgb;
    vec3 cL = texture(DiffuseSampler, clamp(texCoord - vec2(px.x, 0.0), vec2(0.001), vec2(0.999))).rgb;
    vec3 cU = texture(DiffuseSampler, clamp(texCoord + vec2(0.0, px.y), vec2(0.001), vec2(0.999))).rgb;
    vec3 cD = texture(DiffuseSampler, clamp(texCoord - vec2(0.0, px.y), vec2(0.001), vec2(0.999))).rgb;
    vec3 softRgb = (orig.rgb * 2.5 + cR + cL + cU + cD) / 6.5;

    float lum = luma(mix(orig.rgb, softRgb, 0.5));

    // 3. 「墨分五色」顺滑阶调过渡（焦、浓、重、淡、清）
    float t1 = smoothstep(0.08, 0.18, lum);
    float t2 = smoothstep(0.25, 0.38, lum);
    float t3 = smoothstep(0.46, 0.60, lum);
    float t4 = smoothstep(0.70, 0.86, lum);
    float fiveTone = 0.06 + t1 * 0.18 + t2 * 0.24 + t3 * 0.25 + t4 * 0.24;
    float inkShade = mix(lum, fiveTone, 0.56);

    // 4. 基于几何轮廓的灵动焦墨笔线
    float stroke = brushSilhouette(texCoord, px, fragPx, centerDepth, dist);
    inkShade = clamp(inkShade - stroke * 0.45, 0.03, 1.0);

    vec3 monoInk = mix(pineInk, xuanPaper, inkShade);
    // 保留 10% 极淡「墨中带彩」底韵，兼具可读性与高级宋元水墨美感
    vec3 inkCol = mix(monoInk, softRgb * (0.45 + 0.55 * inkShade), 0.10);

    // 5. 真实景深远山云烟留白（仅作用于远景与天际，近中景清晰锐利）
    if (HandPass < 0.5) {
        float mistPattern = sreNoise2D(vec2(texCoord.x * 4.0 - Time * 0.018, texCoord.y * 3.0)) * 0.6 + 0.4;
        float farMist = isSky ? 0.28 : smoothstep(28.0, 68.0, dist) * 0.46;
        inkCol = mix(inkCol, xuanPaper, farMist * mistPattern);
    }

    // 6. 极轻画卷边晕
    vec2 centered = (texCoord - 0.5) * 2.0;
    float rim = smoothstep(0.82, 1.42, length(centered));
    inkCol = mix(inkCol, inkCol * 0.88, rim * 0.20);

    fragColor = vec4(mix(orig.rgb, clamp(inkCol, 0.0, 1.0), Strength), orig.a);
}
