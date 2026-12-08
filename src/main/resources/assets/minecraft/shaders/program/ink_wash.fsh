#version 150

uniform sampler2D DiffuseSampler;
uniform vec2 OutSize;
uniform float Strength;
uniform float Time;

in vec2 texCoord;
out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(127.1, 311.7));
    p += dot(p, p + 37.9);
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
        p = p * 2.05 + vec2(5.7, 11.3);
        a *= 0.5;
    }
    return v;
}

float luma(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

float sampleLum(vec2 uv) {
    return luma(texture(DiffuseSampler, clamp(uv, vec2(0.001), vec2(0.999))).rgb);
}

float sobelEdge(vec2 uv, vec2 px) {
    float tl = sampleLum(uv + vec2(-px.x, -px.y));
    float t  = sampleLum(uv + vec2( 0.0,  -px.y));
    float tr = sampleLum(uv + vec2( px.x, -px.y));
    float l  = sampleLum(uv + vec2(-px.x,  0.0 ));
    float r  = sampleLum(uv + vec2( px.x,  0.0 ));
    float bl = sampleLum(uv + vec2(-px.x,  px.y));
    float b  = sampleLum(uv + vec2( 0.0,   px.y));
    float br = sampleLum(uv + vec2( px.x,  px.y));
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

    // 1. 传统生宣纸底色与纤维纹路
    float fiber = noise2(fragPx * 0.28) * 0.7 + noise2(fragPx * 0.82) * 0.3;
    vec3 xuanPaper = vec3(0.955, 0.938, 0.896) * (0.95 + 0.05 * fiber);

    // 2. 湿墨晕染（多尺度均值模拟墨汁在宣纸上的自然化开）
    float centerL = sampleLum(texCoord);
    float blurL = (
        centerL * 2.0 +
        sampleLum(texCoord + vec2( 2.0,  0.0) * px) +
        sampleLum(texCoord + vec2(-2.0,  0.0) * px) +
        sampleLum(texCoord + vec2( 0.0,  2.0) * px) +
        sampleLum(texCoord + vec2( 0.0, -2.0) * px) +
        sampleLum(texCoord + vec2( 3.6,  3.6) * px) * 0.65 +
        sampleLum(texCoord + vec2(-3.6,  3.6) * px) * 0.65 +
        sampleLum(texCoord + vec2( 3.6, -3.6) * px) * 0.65 +
        sampleLum(texCoord + vec2(-3.6, -3.6) * px) * 0.65
    ) / 8.6;

    // 3. 「墨分五色」柔润分层（焦、浓、重、淡、清）
    float washSeed = fbm(fragPx * 0.025 + vec2(Time * 0.01));
    float organicL = mix(centerL, blurL, 0.45) + (washSeed - 0.5) * 0.07;
    float t1 = smoothstep(0.08, 0.16, organicL);
    float t2 = smoothstep(0.24, 0.34, organicL);
    float t3 = smoothstep(0.45, 0.56, organicL);
    float t4 = smoothstep(0.68, 0.80, organicL);
    float fiveTone = 0.08 + t1 * 0.16 + t2 * 0.22 + t3 * 0.24 + t4 * 0.26;
    // 兼顾原局部光影过渡，防止变成生硬二值图
    float inkShade = mix(organicL, fiveTone, 0.68);

    // 4. 主勾勒墨线 + 外扩湿墨晕染边
    float brushMask = 0.58 + 0.62 * fbm(fragPx * 0.075);
    float sharpEdge = sobelEdge(texCoord, px * 1.05) * brushMask;
    float softHalo = sobelEdge(texCoord, px * 2.65);

    float strokeInk = smoothstep(0.14, 0.33, sharpEdge);
    float bleedInk = smoothstep(0.18, 0.48, softHalo) * 0.42;

    float finalInk = clamp(inkShade - strokeInk * 0.72 - bleedInk * 0.30, 0.05, 1.0);
    // 极亮天光处引入流动淡淡水墨云气留白
    float mist = fbm(vec2(texCoord.x * 3.2 - Time * 0.025, texCoord.y * 4.5));
    float leaveBlank = smoothstep(0.74, 0.94, centerL) * (0.45 + 0.55 * mist);
    finalInk = mix(finalInk, 0.98, leaveBlank * 0.65);

    vec3 inkColor = mix(vec3(0.055, 0.058, 0.065), xuanPaper, finalInk);

    // 宣纸卷轴四周微淡素墨框边
    vec2 centered = (texCoord - 0.5) * 2.0;
    float rim = smoothstep(0.75, 1.35, length(centered));
    inkColor = mix(inkColor, inkColor * 0.88, rim * 0.32);

    fragColor = vec4(mix(orig.rgb, clamp(inkColor, 0.0, 1.0), Strength), orig.a);
}
