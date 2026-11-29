#version 150

uniform sampler2D DiffuseSampler;
uniform vec2 OutSize;
uniform float Mode;
uniform float Strength;
uniform float Shatter;
uniform float Glitch;
uniform float Impact;
uniform float Rays;
uniform float ZoomBlur;
uniform float Shock;
uniform float Blackout;
uniform float Time;

in vec2 texCoord;
out vec4 fragColor;

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

vec2 hash22(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
}

// 大尺度干净玻璃裂痕 Voronoi（主体视野始终清晰通透，边缘折射锐利有冲击感）
vec3 voronoiCrack(vec2 p) {
    vec2 n = floor(p);
    vec2 f = fract(p);

    float f1 = 8.0;
    float f2 = 8.0;
    vec2 bestCell = vec2(0.0);

    for (int j = -1; j <= 1; j++) {
        for (int i = -1; i <= 1; i++) {
            vec2 g = vec2(float(i), float(j));
            vec2 o = hash22(n + g);
            vec2 r = g + o - f;
            float d = dot(r, r);
            if (d < f1) {
                f2 = f1;
                f1 = d;
                bestCell = n + g;
            } else if (d < f2) {
                f2 = d;
            }
        }
    }
    float edge = sqrt(f2) - sqrt(f1);
    vec2 ch = hash22(bestCell + vec2(17.3, 9.1));
    return vec3(edge, ch.x, ch.y);
}

vec3 sampleChromatic(vec2 uv, vec2 abVec) {
    float r = texture(DiffuseSampler, clamp(uv + abVec, vec2(0.001), vec2(0.999))).r;
    float g = texture(DiffuseSampler, clamp(uv, vec2(0.001), vec2(0.999))).g;
    float b = texture(DiffuseSampler, clamp(uv - abVec, vec2(0.001), vec2(0.999))).b;
    return vec3(r, g, b);
}

void main() {
    vec2 uv = texCoord;
    vec2 aspect = vec2(max(1.0, OutSize.x) / max(1.0, OutSize.y), 1.0);
    vec2 center = vec2(0.5, 0.5);
    vec2 toCenter = uv - center;
    float dist = length(toCenter * aspect);
    vec2 dir = normalize(toCenter + vec2(0.0001));
    bool victory = Mode > 1.5;

    float s = clamp(Strength, 0.0, 1.0);
    float sh = clamp(Shatter, 0.0, 1.0);
    float gl = clamp(Glitch, 0.0, 1.0);
    float imp = clamp(Impact, 0.0, 1.0);
    float ry = clamp(Rays, 0.0, 1.0);
    float zb = clamp(ZoomBlur, 0.0, 1.0);
    float shk = clamp(Shock, 0.0, 1.0);
    float blk = clamp(Blackout, 0.0, 1.0);

    // 保护中央 55% 主视野清晰可读，特效主要向四周张力扩散
    float edgeMask = smoothstep(0.32, 0.96, dist);
    vec2 duv = uv;

    // 1) 克制而有力量感的空间引力/失真（高潮节点才显著，平时几乎零糊屏）
    if (s > 0.01) {
        if (!victory) {
            float waveAmp = max(0.0, s - 0.18) * 0.0095 * mix(0.22, 1.0, edgeMask);
            float waveX = sin(uv.y * 18.0 + Time * 7.2) * waveAmp;
            float waveY = cos(uv.x * 16.0 - Time * 6.4) * waveAmp * 0.78;
            float swirl = (max(0.0, s - 0.25) * 0.055 + sh * 0.11) * edgeMask;
            float ca = cos(swirl);
            float sa = sin(swirl);
            vec2 rot = vec2(toCenter.x * ca - toCenter.y * sa, toCenter.x * sa + toCenter.y * ca);
            float barrel = dist * dist * (max(0.0, s - 0.20) * 0.075 + zb * 0.06);
            duv = center + rot * (1.0 + barrel) + vec2(waveX, waveY);
        } else {
            float waveX = sin(uv.y * 24.0 - Time * 9.5) * max(0.0, s - 0.25) * 0.0045 * edgeMask;
            float pull = (ry * 0.055 + zb * 0.11) * dist * dist;
            duv = uv - toCenter * pull + vec2(waveX, 0.0);
        }
    }

    // 2) 清晰物理引力冲击波环（巨神砸地 / 核心爆碎 / 深渊爆发瞬间一圈干净折射！）
    float shockRim = 0.0;
    if (shk > 0.005 && shk < 0.995) {
        float ringR = shk * 1.18;
        float diff = dist - ringR;
        float band = exp(-diff * diff * 150.0) * (1.0 - shk * 0.62);
        duv -= dir * diff * band * 0.22;
        shockRim = band;
    }

    // 3) 干净利落的水平数字切片（仅在 glitch 脉冲时短促闪裂，不常驻弄乱画面）
    float timeStep = floor(Time * 15.0);
    if (gl > 0.08) {
        float coarseBand = floor(duv.y * 12.0);
        float trigCoarse = step(1.0 - gl * 0.20, hash12(vec2(coarseBand, timeStep)));
        float shiftCoarse = (hash12(vec2(coarseBand + 3.1, timeStep)) - 0.5) * 0.052 * gl * trigCoarse;
        duv.x += shiftCoarse;
    }

    // 4) 锐利冷峻大块玻璃裂纹折射（仅在高潮与崩塌段出现，中央极薄不挡地图）
    float crackLine = 0.0;
    float crackDark = 0.0;
    if (sh > 0.05) {
        float cellScale = victory ? 2.6 : 2.9;
        vec3 vor = voronoiCrack((duv - center) * aspect * cellScale + vec2(3.7, 2.1));
        vec2 shardVec = (vor.yz - vec2(0.5)) * 2.0;
        float refrMask = mix(0.06, 1.0, edgeMask);
        float shardFly = pow(sh, 1.35) * (victory ? 0.014 : 0.028) * refrMask;
        duv += shardVec * shardFly;

        float thinSeam = 1.0 - smoothstep(0.0, mix(0.004, 0.012, sh), vor.x);
        float outerSeam = 1.0 - smoothstep(0.0, mix(0.010, 0.024, sh), vor.x);
        crackDark = outerSeam * sh * mix(0.10, 0.72, edgeMask);
        crackLine = thinSeam * sh * mix(0.10, 0.80, edgeMask);
    }

    vec2 safeUv = clamp(duv, vec2(0.001), vec2(0.999));

    // 5) 冲击节点 8-Tap 径向动态模糊 + 干净边缘色散（平时 zb = 0，原画 100% 锐利！）
    float ab = (0.0022 * s + 0.008 * gl + 0.005 * sh + 0.012 * shockRim + 0.008 * zb) * mix(0.15, 1.0, edgeMask);
    vec2 abVec = dir * ab;

    vec3 col;
    if (zb > 0.02) {
        vec3 acc = vec3(0.0);
        float totalW = 0.0;
        vec2 blurStep = -toCenter * (0.078 * zb);
        for (int i = 0; i < 8; i++) {
            float fi = float(i) / 7.0;
            float w = 1.0 - fi * 0.55;
            vec2 sampleUv = clamp(safeUv + blurStep * fi, vec2(0.001), vec2(0.999));
            acc += sampleChromatic(sampleUv, abVec * (1.0 + fi * 0.5)) * w;
            totalW += w;
        }
        col = acc / totalW;
    } else {
        col = sampleChromatic(safeUv, abVec);
    }

    // 6) 冲击波环发光边
    if (shockRim > 0.01) {
        vec3 ringCol = victory ? vec3(1.0, 0.28, 0.42) : vec3(0.84, 0.46, 1.0);
        col += ringCol * shockRim * 0.42;
    }

    // 7) 通透清晰电影提亮（轻微提亮暗部 + 微增鲜艳度，绝不压黑地图！）
    float luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
    vec3 lifted = col + vec3(0.035) * (1.0 - smoothstep(0.0, 0.45, luma));
    col = mix(vec3(dot(lifted, vec3(0.2126, 0.7152, 0.0722))), lifted, 1.0 + s * 0.16);

    // 8) 轻量高光集中线（仅爆发瞬间衬托动势，不洗白画面）
    if (ry > 0.02) {
        vec2 rayOrigin = victory ? vec2(0.5, 0.36) : vec2(0.5, 0.44);
        vec2 rv = (uv - rayOrigin) * aspect;
        float rDist = length(rv);
        float ang = atan(rv.y, rv.x);
        float beam = pow(0.5 + 0.5 * sin(ang * 14.0 + Time * 1.6), 6.0);
        float radialFalloff = smoothstep(1.30, 0.24, rDist) * smoothstep(0.10, 0.34, rDist);
        vec3 rayColor = victory ? vec3(0.96, 0.14, 0.24) : vec3(0.72, 0.30, 1.0);
        col += rayColor * beam * radialFalloff * ry * 0.20;

        float speedLine = pow(0.5 + 0.5 * sin(ang * 52.0 + Time * 6.5), 16.0) * smoothstep(0.48, 0.98, rDist);
        col += vec3(1.0, 0.95, 0.98) * speedLine * (ry * 0.16 + zb * 0.22);
    }

    // 9) 玻璃裂痕刻痕
    if (crackDark > 0.001) {
        col *= 1.0 - crackDark * 0.44;
    }
    if (crackLine > 0.001) {
        vec3 crackTint = victory ? vec3(1.0, 0.38, 0.50) : vec3(0.86, 0.62, 1.0);
        col += mix(crackTint, vec3(1.0), 0.48) * crackLine * 0.46;
    }

    // 10) 极轻氛围调色 + 柔和电影暗角（绝不闷黑）
    if (!victory) {
        col = mix(col, col * vec3(0.98, 0.92, 1.08), s * 0.24);
    } else {
        col = mix(col, col * vec3(1.08, 0.92, 0.94), s * 0.24);
    }
    float vig = smoothstep(1.48, 0.44, dist);
    col *= mix(1.0, vig, 0.14 + s * 0.14);

    // 11) 短促高反差黑白漫画冲击帧（卡点 2 tick，干净炸裂！）
    if (imp > 0.001) {
        vec2 px = 2.0 / max(vec2(1.0), OutSize);
        float lC = dot(col, vec3(0.299, 0.587, 0.114));
        float lR = dot(texture(DiffuseSampler, clamp(safeUv + vec2(px.x, 0.0), vec2(0.001), vec2(0.999))).rgb, vec3(0.299, 0.587, 0.114));
        float lU = dot(texture(DiffuseSampler, clamp(safeUv + vec2(0.0, px.y), vec2(0.001), vec2(0.999))).rgb, vec3(0.299, 0.587, 0.114));
        float edge = clamp((abs(lC - lR) + abs(lC - lU)) * 9.0, 0.0, 1.0);
        float bw = step(0.40, lC);
        vec3 impactCol = victory ? vec3(clamp(1.0 - bw * 0.85 + edge, 0.0, 1.0))
                                 : vec3(clamp(bw + edge * 0.88, 0.0, 1.0));
        if (edge > 0.48) {
            impactCol = victory ? vec3(0.0) : vec3(1.0);
        }
        col = mix(col, impactCol, imp * 0.92);
    }

    // 12) 终末收束过曝 -> 纯黑
    if (blk > 0.001) {
        float flash = smoothstep(0.0, 0.24, blk) * (1.0 - smoothstep(0.24, 0.52, blk));
        vec3 flashCol = victory ? vec3(1.0, 0.18, 0.26) : vec3(0.94, 0.86, 1.0);
        col = mix(col, flashCol, flash * 0.65);
        float toBlack = smoothstep(0.34, 0.90, blk);
        col = mix(col, vec3(0.0), toBlack);
    }

    fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
