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
    p += dot(p, p + 41.3);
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

float gongbiOutline(vec2 uv, vec2 px, float centerDepth, float centerDist) {
    if (centerDepth >= 0.9992) {
        return 0.0;
    }
    vec2 uvR = clamp(uv + vec2(px.x * 1.1, 0.0), vec2(0.001), vec2(0.999));
    vec2 uvL = clamp(uv - vec2(px.x * 1.1, 0.0), vec2(0.001), vec2(0.999));
    vec2 uvU = clamp(uv + vec2(0.0, px.y * 1.1), vec2(0.001), vec2(0.999));
    vec2 uvD = clamp(uv - vec2(0.0, px.y * 1.1), vec2(0.001), vec2(0.999));

    float dR = viewDist(uvR, sampleDepth(uvR));
    float dL = viewDist(uvL, sampleDepth(uvL));
    float dU = viewDist(uvU, sampleDepth(uvU));
    float dD = viewDist(uvD, sampleDepth(uvD));

    float depthJump = max(max(abs(centerDist - dR), abs(centerDist - dL)),
                          max(abs(centerDist - dU), abs(centerDist - dD)));
    float relThreshold = max(0.34, centerDist * 0.07);
    float silEdge = smoothstep(relThreshold, relThreshold * 2.2, depthJump);

    vec3 pC = reconstructView(uv, centerDepth);
    vec3 pR = reconstructView(uvR, sampleDepth(uvR));
    vec3 pU = reconstructView(uvU, sampleDepth(uvU));
    vec3 pL = reconstructView(uvL, sampleDepth(uvL));
    vec3 pD = reconstructView(uvD, sampleDepth(uvD));
    vec3 nC = normalize(cross(pR - pC, pU - pC));
    vec3 nOpp = normalize(cross(pC - pL, pC - pD));
    float crease = 1.0 - clamp(dot(nC, nOpp), -1.0, 1.0);
    float normalEdge = smoothstep(0.40, 0.88, crease) * 0.58;

    float distFade = 1.0 - smoothstep(24.0, 54.0, centerDist);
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
    vec2 fragPx = texCoord * OutSize;
    float dist = viewDist(texCoord, centerDepth);
    bool isSky = centerDepth >= 0.9992;

    // 1. 细腻古绢熟宣纹理
    float silkGrain = sreNoise2D(fragPx * 0.30) * 0.6 + sreNoise2D(fragPx * 0.85) * 0.4;
    vec3 warmSilk = vec3(0.955, 0.922, 0.838) * (0.985 + 0.024 * silkGrain);

    // 2. 极轻保边柔化（告别重影模糊）
    vec3 cR = texture(DiffuseSampler, clamp(texCoord + vec2(px.x * 0.75, 0.0), vec2(0.001), vec2(0.999))).rgb;
    vec3 cL = texture(DiffuseSampler, clamp(texCoord - vec2(px.x * 0.75, 0.0), vec2(0.001), vec2(0.999))).rgb;
    vec3 cU = texture(DiffuseSampler, clamp(texCoord + vec2(0.0, px.y * 0.75), vec2(0.001), vec2(0.999))).rgb;
    vec3 cD = texture(DiffuseSampler, clamp(texCoord - vec2(0.0, px.y * 0.75), vec2(0.001), vec2(0.999))).rgb;
    vec3 baseCol = (orig.rgb * 4.0 + cR + cL + cU + cD) / 8.0;

    float lum = luma(baseCol);

    // 3. 连续平滑的《千里江山》青绿矿彩调色（无硬跳变分支）
    float blueW = smoothstep(-0.08, 0.24, baseCol.b - baseCol.r);
    float greenW = smoothstep(-0.04, 0.22, baseCol.g - baseCol.r * 0.82);
    float warmW = smoothstep(0.02, 0.30, baseCol.r - baseCol.b);
    float redW = smoothstep(0.08, 0.35, baseCol.r - max(baseCol.g, baseCol.b));

    vec3 shiQing = vec3(0.20, 0.48, 0.58); // 石青
    vec3 shiLv   = vec3(0.26, 0.56, 0.45); // 石绿
    vec3 zheShi  = vec3(0.72, 0.54, 0.32); // 赭石
    vec3 zhuSha  = vec3(0.78, 0.28, 0.22); // 朱砂

    vec3 mineral = mix(vec3(0.48, 0.52, 0.46), zheShi, warmW);
    mineral = mix(mineral, shiLv, greenW * 0.78);
    mineral = mix(mineral, shiQing, blueW * 0.78);
    mineral = mix(mineral, zhuSha, redW * 0.75);

    // 将矿彩按原画面明度柔和融入，保留人物与物品原本辨识度
    vec3 shadedMineral = mineral * (0.32 + 0.92 * lum);
    vec3 painted = mix(baseCol, shadedMineral, isSky ? 0.32 : 0.40);

    // 亮部点缀温润熟绢暖意，暗部维持清润松烟底色
    painted = mix(painted, painted * vec3(1.03, 1.00, 0.93) + warmSilk * 0.05, smoothstep(0.45, 0.95, lum) * 0.45);

    // 4. 纤细工笔游丝墨线
    float outline = gongbiOutline(texCoord, px, centerDepth, dist);
    vec3 pineInk = vec3(0.11, 0.12, 0.13);
    painted = mix(painted, pineInk, outline * 0.44);

    // 5. 基于真实景深的远山青黛云岚（不遮挡近景与室内）
    if (HandPass < 0.5) {
        float drift = sreNoise2D(vec2(texCoord.x * 3.5 - Time * 0.02, texCoord.y * 4.0 + 1.3));
        vec3 mountainMist = mix(vec3(0.68, 0.80, 0.78), warmSilk, 0.55);
        float mistDepth = isSky ? 0.22 : smoothstep(26.0, 64.0, dist) * 0.44;
        painted = mix(painted, mountainMist, mistDepth * (0.55 + 0.45 * drift));
    }

    // 6. 雅致画轴四边微暖收边
    vec2 centered = (texCoord - 0.5) * 2.0;
    float scrollVignette = smoothstep(0.78, 1.38, length(centered));
    painted = mix(painted, painted * vec3(0.86, 0.80, 0.68), scrollVignette * 0.24);

    fragColor = vec4(mix(orig.rgb, clamp(painted, 0.0, 1.0), Strength), orig.a);
}
