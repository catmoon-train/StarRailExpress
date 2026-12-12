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

// 轻量保边平滑：只抚平微小像素噪点，完整保留文字与五官细节
vec3 gentleSmooth(vec2 uv, vec2 px, vec3 center) {
    vec3 sum = center * 2.5;
    float wSum = 2.5;
    const vec2 offs[4] = vec2[4](
        vec2( 0.9,  0.0), vec2(-0.9,  0.0),
        vec2( 0.0,  0.9), vec2( 0.0, -0.9)
    );
    for (int i = 0; i < 4; i++) {
        vec3 s = texture(DiffuseSampler, clamp(uv + offs[i] * px, vec2(0.001), vec2(0.999))).rgb;
        float d = length(center - s);
        float w = exp(-d * d * 36.0);
        sum += s * w;
        wSum += w;
    }
    return sum / wSum;
}

// 基于真实几何深度与法线的干净动画轮廓线
float geometricEdge(vec2 uv, vec2 px, float centerDepth, float centerDist) {
    if (centerDepth >= 0.9992) {
        return 0.0;
    }
    vec2 uvR = clamp(uv + vec2(px.x * 1.15, 0.0), vec2(0.001), vec2(0.999));
    vec2 uvL = clamp(uv - vec2(px.x * 1.15, 0.0), vec2(0.001), vec2(0.999));
    vec2 uvU = clamp(uv + vec2(0.0, px.y * 1.15), vec2(0.001), vec2(0.999));
    vec2 uvD = clamp(uv - vec2(0.0, px.y * 1.15), vec2(0.001), vec2(0.999));

    float dR = viewDist(uvR, sampleDepth(uvR));
    float dL = viewDist(uvL, sampleDepth(uvL));
    float dU = viewDist(uvU, sampleDepth(uvU));
    float dD = viewDist(uvD, sampleDepth(uvD));

    float depthJump = max(max(abs(centerDist - dR), abs(centerDist - dL)),
                          max(abs(centerDist - dU), abs(centerDist - dD)));
    float relThreshold = max(0.32, centerDist * 0.065);
    float silEdge = smoothstep(relThreshold, relThreshold * 2.1, depthJump);

    // 法线折角检测：只在真实 3D 棱角处勾线，不描平坦墙面的纹理砖缝
    vec3 pC = reconstructView(uv, centerDepth);
    vec3 pR = reconstructView(uvR, sampleDepth(uvR));
    vec3 pU = reconstructView(uvU, sampleDepth(uvU));
    vec3 pL = reconstructView(uvL, sampleDepth(uvL));
    vec3 pD = reconstructView(uvD, sampleDepth(uvD));

    vec3 nC = normalize(cross(pR - pC, pU - pC));
    vec3 nOpp = normalize(cross(pC - pL, pC - pD));
    float crease = 1.0 - clamp(dot(nC, nOpp), -1.0, 1.0);
    float normalEdge = smoothstep(0.38, 0.85, crease) * 0.72;

    float distFade = 1.0 - smoothstep(22.0, 52.0, centerDist);
    return clamp(max(silEdge, normalEdge) * distFade, 0.0, 1.0);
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
    float dist = viewDist(texCoord, centerDepth);
    bool isSky = centerDepth >= 0.9992;

    // 1. 轻度保边柔化
    vec3 smoothCol = gentleSmooth(texCoord, px, orig.rgb);
    float lum = luma(smoothCol);

    // 2. 清新赛璐珞明暗阶调（不抬死灰、保留深浅立体感）
    float band1 = smoothstep(0.10, 0.17, lum);
    float band2 = smoothstep(0.34, 0.43, lum);
    float band3 = smoothstep(0.66, 0.76, lum);
    float celLum = 0.06 + band1 * 0.24 + band2 * 0.34 + band3 * 0.32;
    float targetLum = mix(lum, celLum, isSky ? 0.14 : 0.34);
    float lumRatio = clamp(targetLum / max(lum, 0.025), 0.72, 1.38);

    vec3 celCol = smoothCol * lumRatio;
    // 阴影微带清透青蓝调，日光亮部微暖奶油高光
    float shadowMask = (1.0 - band1) * smoothstep(0.01, 0.08, lum);
    celCol = mix(celCol, celCol * vec3(0.92, 0.96, 1.06), shadowMask * 0.45);
    celCol += vec3(0.032, 0.024, 0.010) * band3 * (isSky ? 0.35 : 0.75);

    // 3. 明快动画饱和度与柔和色调映射（防止过曝刺眼）
    float celL = luma(celCol);
    vec3 vibrant = mix(vec3(celL), celCol, isSky ? 1.12 : 1.18);
    vibrant = vibrant / (1.0 + 0.08 * max(vibrant, vec3(0.0))) * 1.06;

    // 4. 远景轻盈晴空薄雾
    if (HandPass < 0.5 && !isSky) {
        float fog = smoothstep(42.0, 96.0, dist) * 0.14;
        vibrant = mix(vibrant, vec3(0.76, 0.87, 0.98), fog);
    }

    // 5. 干净的几何轮廓描边（无抖动、无满屏乱线）
    float edge = geometricEdge(texCoord, px, centerDepth, dist);
    vec3 inkCol = mix(vec3(0.07, 0.06, 0.10), smoothCol * 0.28, 0.42);
    vec3 cartoon = mix(vibrant, inkCol, edge * 0.76);

    fragColor = vec4(mix(orig.rgb, clamp(cartoon, 0.0, 1.0), Strength), orig.a);
}
