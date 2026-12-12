#version 150

uniform float Time;
uniform float EffectMode;
uniform vec3 PrimaryColor;
uniform vec3 SecondaryColor;
uniform float Channel;
uniform vec4 ColorModulator;

in vec2 vUv;
in vec4 vColor;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

void main() {
    vec2 uv = vUv;
    vec3 col = PrimaryColor;
    float alpha = vColor.a;

    if (EffectMode < 0.5) {
        // Mode 0: 悬浮电子屏（柔和微纹 + 磨砂深蓝灰底色 + 细腻四角脉冲框）
        float scanline = 0.95 + 0.05 * sin(uv.y * 130.0 - Time * 2.0);
        vec2 gridCell = abs(fract(uv * vec2(22.0, 12.0)) - 0.5);
        float gridLine = smoothstep(0.47, 0.5, max(gridCell.x, gridCell.y));

        float sweepPos = fract(-Time * 0.16);
        float sweep = exp(-abs(uv.y - sweepPos) * 28.0) * 0.22;

        float borderDist = min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y));
        float outerRim = smoothstep(0.032, 0.008, borderDist);
        float innerRim = smoothstep(0.055, 0.048, borderDist) * (1.0 - smoothstep(0.048, 0.040, borderDist));

        // Corner tech brackets
        vec2 cDist = min(uv, 1.0 - uv);
        float corner = step(max(cDist.x, cDist.y), 0.14) * smoothstep(0.018, 0.004, min(cDist.x, cDist.y));

        // Top header bar
        float header = smoothstep(0.76, 0.78, uv.y) * 0.18;

        vec3 baseBg = mix(vec3(0.04, 0.065, 0.105), PrimaryColor * 0.22, 0.34);
        col = baseBg * scanline
            + PrimaryColor * (gridLine * 0.12 + sweep + innerRim * 0.52)
            + SecondaryColor * (outerRim * 0.82 + corner * 0.72 + header);

        float vignette = smoothstep(0.0, 0.08, uv.x) * smoothstep(0.0, 0.08, 1.0 - uv.x)
                       * smoothstep(0.0, 0.08, uv.y) * smoothstep(0.0, 0.08, 1.0 - uv.y);
        alpha *= clamp(0.72 + outerRim * 0.26 + corner * 0.22 + sweep * 0.22 + vignette * 0.14, 0.0, 0.96);

    } else if (EffectMode < 1.5) {
        // Mode 1: 观影厅巨型星空投影屏幕（4 频道切换：星穹奇点 / 列车跃迁 / 量子脉冲 / 极光星云）
        vec2 p = (uv - 0.5) * vec2(1.85, 1.0);
        float r = length(p);
        float a = atan(p.y, p.x);

        vec3 c1 = PrimaryColor;
        vec3 c2 = SecondaryColor;
        if (Channel > 0.5 && Channel < 1.5) {
            c1 = vec3(0.28, 0.65, 1.0);
            c2 = vec3(1.0, 0.84, 0.46);
        } else if (Channel >= 1.5 && Channel < 2.5) {
            c1 = vec3(0.62, 0.42, 1.0);
            c2 = vec3(0.86, 0.92, 1.0);
        } else if (Channel >= 2.5) {
            c1 = vec3(0.16, 0.88, 0.78);
            c2 = vec3(0.75, 0.94, 1.0);
        }

        float swirl = a + 3.2 / (r + 0.28) - Time * 0.85;
        float nebula = noise(vec2(cos(swirl), sin(swirl)) * 2.4 + vec2(Time * 0.15, r * 3.5));
        float rings = sin(r * 22.0 - Time * 2.6) * 0.5 + 0.5;
        float core = exp(-r * 3.8);

        vec2 starCell = floor(uv * vec2(64.0, 32.0));
        float starSeed = hash21(starCell);
        float starMask = step(0.955, starSeed);
        float twinkle = 0.55 + 0.45 * sin(Time * 3.5 + starSeed * 40.0);

        float border = smoothstep(0.025, 0.004, min(min(uv.x, 1.0 - uv.x), min(uv.y, 1.0 - uv.y)));
        col = vec3(0.03, 0.05, 0.10)
            + c1 * (nebula * 0.65 + rings * exp(-r * 1.4) * 0.38)
            + c2 * (core * 0.95 + starMask * twinkle * 0.85 + border * 0.85);
        alpha *= 0.94;

    } else if (EffectMode < 2.5) {
        // Mode 2: 量子星穹法阵 / 旋转圆环（极坐标分段刻度 + 脉冲波）
        vec2 p = uv - 0.5;
        float r = length(p);
        if (r > 0.5) discard;
        float a = atan(p.y, p.x);

        float outerRing = exp(-pow((r - 0.46) * 65.0, 2.0));
        float midRing = exp(-pow((r - 0.34) * 55.0, 2.0));
        float innerRing = exp(-pow((r - 0.18) * 50.0, 2.0));

        float ticks = step(0.35, sin(a * 24.0 + Time * 1.2)) * smoothstep(0.05, 0.0, abs(r - 0.41));
        float arc = step(0.0, sin(a * 4.0 - Time * 1.8)) * smoothstep(0.035, 0.0, abs(r - 0.26));
        float pulse = exp(-pow((r - fract(Time * 0.45) * 0.46) * 32.0, 2.0)) * (1.0 - r * 1.8);
        float centerGlow = exp(-r * 9.0) * 0.65;

        float intensity = outerRing + midRing * 0.85 + innerRing * 0.9 + ticks * 0.8 + arc * 0.75 + max(0.0, pulse) * 0.8 + centerGlow;
        col = mix(PrimaryColor, SecondaryColor, clamp(outerRing + centerGlow, 0.0, 1.0));
        alpha *= clamp(intensity, 0.0, 1.0);

    } else {
        // Mode 3: 垂直全息光柱（渐变光流 + 上升能量纹）
        float fadeY = smoothstep(0.0, 0.14, uv.y) * (1.0 - smoothstep(0.25, 1.0, uv.y));
        float stream = 0.55 + 0.45 * sin(uv.x * 36.0 + Time * 2.2) * cos(uv.y * 14.0 - Time * 4.2);
        float edge = sin(uv.x * 3.14159265);
        col = mix(PrimaryColor, SecondaryColor, stream * 0.55);
        alpha *= fadeY * edge * (0.35 + stream * 0.45);
    }

    fragColor = vec4(col * vColor.rgb, alpha) * ColorModulator;
}
