#version 150

uniform sampler2D Sampler0;
uniform vec2 TexelSize;
uniform float Time;
uniform float Flash;
uniform float Warp;
uniform float VignetteStrength;
uniform vec2 SunPos;
uniform vec2 WormholeScreenPos;
uniform float CosmicProgress;
uniform vec4 ColorModulator;

in vec2 texCoord;
in vec4 vertexColor;

out vec4 fragColor;

const vec2 INNER_DIRS[4] = vec2[4](
    vec2(1.0, 0.0),
    vec2(0.0, 1.0),
    vec2(-1.0, 0.0),
    vec2(0.0, -1.0)
);

const vec2 OUTER_DIRS[8] = vec2[8](
    vec2(0.70710678, 0.70710678),
    vec2(-0.70710678, 0.70710678),
    vec2(-0.70710678, -0.70710678),
    vec2(0.70710678, -0.70710678),
    vec2(0.92387953, 0.38268343),
    vec2(-0.92387953, 0.38268343),
    vec2(-0.38268343, -0.92387953),
    vec2(0.38268343, -0.92387953)
);

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

vec3 acesFilm(vec3 x) {
    float a = 2.51;
    float b = 0.03;
    float c = 2.43;
    float d = 0.59;
    float e = 0.14;
    return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
}

vec3 sampleScene(vec2 uv) {
    return texture(Sampler0, clamp(uv, vec2(0.001), vec2(0.999))).rgb;
}

vec3 brightSample(vec2 uv, float threshold) {
    vec3 c = sampleScene(uv);
    float lum = dot(c, vec3(0.2126, 0.7152, 0.0722));
    float w = smoothstep(threshold, threshold + 0.45, lum);
    return c * w;
}

void main() {
    vec2 centered = texCoord - 0.5;
    vec2 radialVec = texCoord - WormholeScreenPos;
    float radialDist = length(radialVec);

    vec3 base;
    if (Warp > 0.002) {
        vec2 radialDir = radialVec / max(radialDist, 0.0001);
        vec2 chroma = radialDir * (Warp * radialDist * 0.0040);
        float r = sampleScene(texCoord + chroma).r;
        float g = sampleScene(texCoord).g;
        float b = sampleScene(texCoord - chroma).b;
        base = vec3(r, g, b);
    } else {
        base = sampleScene(texCoord);
    }

    // 1. 13-tap 双尺度柔和辉光（1 中心 + 4 内圈 + 8 外圈）
    vec3 bloomInner = brightSample(texCoord, 0.62) * 0.28;
    for (int i = 0; i < 4; ++i) {
        vec2 ofs = INNER_DIRS[i] * TexelSize * 2.4;
        bloomInner += brightSample(texCoord + ofs, 0.62) * 0.18;
    }
    vec3 bloomOuter = vec3(0.0);
    for (int i = 0; i < 8; ++i) {
        vec2 ofs = OUTER_DIRS[i] * TexelSize * 5.2;
        bloomOuter += brightSample(texCoord + ofs, 0.66) * 0.125;
    }
    vec3 bloom = bloomInner * 0.62 + bloomOuter * 0.38;

    // 2. 横向宽银幕变形镜头眩光 (Anamorphic Horizontal Streak)
    vec3 streak = vec3(0.0);
    streak += brightSample(texCoord + vec2(TexelSize.x * 4.0, 0.0), 0.74) * 0.30;
    streak += brightSample(texCoord - vec2(TexelSize.x * 4.0, 0.0), 0.74) * 0.30;
    streak += brightSample(texCoord + vec2(TexelSize.x * 9.0, 0.0), 0.76) * 0.18;
    streak += brightSample(texCoord - vec2(TexelSize.x * 9.0, 0.0), 0.76) * 0.18;
    streak += brightSample(texCoord + vec2(TexelSize.x * 16.0, 0.0), 0.78) * 0.08;
    streak += brightSample(texCoord - vec2(TexelSize.x * 16.0, 0.0), 0.78) * 0.08;
    vec3 streakTint = mix(vec3(1.00, 0.86, 0.56), vec3(0.62, 0.88, 1.00), clamp(CosmicProgress, 0.0, 1.0) * 0.65);

    vec3 col = base + bloom * vec3(1.02, 0.96, 0.88) * 0.32 + streak * streakTint * 0.16;

    // 3. ACES 胶片色调映射与冷暖分色调色（暗部丝绒蓝黑、亮部香槟暖金）
    col = acesFilm(col * 1.06);
    float luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
    vec3 shadowTone = col * vec3(0.94, 0.98, 1.08);
    vec3 highTone   = col * vec3(1.04, 1.00, 0.93);
    col = mix(shadowTone, highTone, smoothstep(0.18, 0.75, luma));

    // 4. 跃迁外围星穹流光脉动
    if (Warp > 0.002) {
        float periph = smoothstep(0.30, 0.88, radialDist);
        vec3 surgeTint = mix(vec3(0.42, 0.84, 1.00), vec3(1.00, 0.86, 0.52), periph * 0.45);
        col += surgeTint * (Warp * periph * 0.10);

        float waveR = 0.08 + Warp * 0.54;
        float ring = exp(-pow((radialDist - waveR) * 16.0, 2.0)) * Warp * 0.12;
        col += vec3(0.58, 0.88, 1.00) * ring;
    }

    // 5. 电影暗角 + 左侧菜单可读性温柔压暗
    float edgeDist = dot(centered * vec2(1.10, 1.04), centered * vec2(1.10, 1.04));
    float vig = 1.0 - smoothstep(0.25, 0.88, edgeDist) * (0.36 * VignetteStrength + Warp * 0.08);
    float leftDockShade = mix(0.75, 1.0, smoothstep(0.0, 0.42, texCoord.x));
    col *= vig * mix(1.0, leftDockShade, VignetteStrength);

    // 6. 入场暖金瞬闪
    if (Flash > 0.001) {
        col += vec3(0.98, 0.82, 0.50) * Flash * 0.14;
    }

    // 7. 微弱去色带抖动
    float dither = (hash12(gl_FragCoord.xy + fract(Time) * 60.0) - 0.5) / 255.0;
    col = clamp(col + dither, 0.0, 1.0);

    fragColor = vec4(col, 1.0) * vertexColor * ColorModulator;
}
