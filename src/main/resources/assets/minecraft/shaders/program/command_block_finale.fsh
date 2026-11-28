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

// 大尺度玻璃裂痕 Voronoi（物理折射感，不刺眼）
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

    float edgeMask = smoothstep(0.24, 0.92, dist);
    vec2 duv = uv;

    // 1) 强烈的全屏时空失真（热浪正弦扭曲 + 空间引力弯曲 + 边缘漩涡拉扯）
    if (s > 0.001) {
        if (!victory) {
            // 破碎模式：整片空间都在抖动、弯曲、塌陷失真
            float waveX = sin(uv.y * 26.0 + Time * 9.5) * cos(uv.x * 14.0 - Time * 6.0) * 0.011 * s;
            float waveY = cos(uv.x * 24.0 - Time * 8.2) * sin(uv.y * 12.0 + Time * 5.0) * 0.009 * s;
            float swirl = (s * 0.08 + sh * 0.16) * edgeMask;
            float ca = cos(swirl);
            float sa = sin(swirl);
            vec2 rot = vec2(toCenter.x * ca - toCenter.y * sa, toCenter.x * sa + toCenter.y * ca);
            float barrel = dist * dist * (0.11 * s + 0.08 * zb);
            duv = center + rot * (1.0 + barrel) + vec2(waveX, waveY);
        } else {
            // 获胜模式：空间压迫引力拉伸 + 高频数字震波
            float waveX = sin(uv.y * 34.0 - Time * 12.0) * 0.006 * s * (0.4 + 0.6 * edgeMask);
            float pull = (ry * 0.09 + zb * 0.14 + s * 0.04) * dist * dist;
            duv = uv - toCenter * pull + vec2(waveX, 0.0);
        }
    }

    // 2) 物理引力冲击波环（每次爆碎 / 巨碑砸落 / 大招爆发，全屏真实折射扭曲一圈！）
    float shockRim = 0.0;
    if (shk > 0.005 && shk < 0.995) {
        float ringR = shk * 1.18;
        float diff = dist - ringR;
        float band = exp(-diff * diff * 120.0) * (1.0 - shk * 0.65);
        duv -= dir * diff * band * 0.28;
        shockRim = band;
    }

    // 3) 锐利数字故障水平撕裂（清晰有冲击力，不糊成噪点）
    float timeStep = floor(Time * 18.0);
    if (gl > 0.05) {
        float coarseBand = floor(duv.y * 14.0);
        float fineBand = floor(duv.y * 46.0);
        float trigCoarse = step(1.0 - gl * 0.24, hash12(vec2(coarseBand, timeStep)));
        float trigFine = step(1.0 - gl * 0.26, hash12(vec2(fineBand, timeStep + 29.1)));
        float shiftCoarse = (hash12(vec2(coarseBand + 3.1, timeStep)) - 0.5) * 0.075 * gl * trigCoarse;
        float shiftFine = (hash12(vec2(fineBand + 7.7, timeStep)) - 0.5) * 0.026 * gl * trigFine;
        duv.x += shiftCoarse + shiftFine;
    }

    // 4) 镜头冷峻玻璃裂纹折射（清晰大碎块，边缘明显、中央仅微弱折射，绝不瞎眼）
    float crackLine = 0.0;
    float crackDark = 0.0;
    if (sh > 0.04) {
        float cellScale = victory ? 3.0 : 3.4;
        vec3 vor = voronoiCrack((duv - center) * aspect * cellScale + vec2(3.7, 2.1));
        vec2 shardVec = (vor.yz - vec2(0.5)) * 2.0;
        float refrMask = mix(0.12, 1.0, edgeMask);
        float shardFly = pow(sh, 1.25) * (victory ? 0.018 : 0.036) * refrMask;
        duv += shardVec * shardFly;

        float thinSeam = 1.0 - smoothstep(0.0, mix(0.005, 0.016, sh), vor.x);
        float outerSeam = 1.0 - smoothstep(0.0, mix(0.014, 0.032, sh), vor.x);
        // 暗边衬托亮裂纹，既有极强玻璃破碎立体感又完全不泛白瞎眼！
        crackDark = outerSeam * sh * mix(0.20, 0.85, edgeMask);
        crackLine = thinSeam * sh * mix(0.15, 0.90, edgeMask);
    }

    vec2 safeUv = clamp(duv, vec2(0.001), vec2(0.999));

    // 5) 8-Tap 放射状径向动态模糊（Zoom Blur）+ 强力 RGB 边缘色散（极具大制作震撼冲击感！）
    float ab = (0.004 * s + 0.012 * gl + 0.008 * sh + 0.014 * shockRim + 0.010 * zb) * mix(0.35, 1.0, edgeMask);
    vec2 abVec = dir * ab + vec2(0.006 * gl * sin(Time * 29.0), 0.0);

    vec3 col;
    if (zb > 0.02) {
        vec3 acc = vec3(0.0);
        float totalW = 0.0;
        vec2 blurStep = -toCenter * (0.095 * zb);
        for (int i = 0; i < 8; i++) {
            float fi = float(i) / 7.0;
            float w = 1.0 - fi * 0.55;
            vec2 sampleUv = clamp(safeUv + blurStep * fi, vec2(0.001), vec2(0.999));
            acc += sampleChromatic(sampleUv, abVec * (1.0 + fi * 0.6)) * w;
            totalW += w;
        }
        col = acc / totalW;
    } else {
        col = sampleChromatic(safeUv, abVec);
    }

    // 6) 冲击波环冷艳色散发光边
    if (shockRim > 0.01) {
        vec3 ringCol = victory ? vec3(1.0, 0.22, 0.36) : vec3(0.82, 0.36, 1.0);
        col += ringCol * shockRim * 0.45;
    }

    // 7) 电影级暗部压缩 + 高光对比度增强（让发光特效更炸裂，暗处更深邃！）
    float luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
    vec3 contrasted = mix(vec3(luma), col, 1.0 + s * 0.28);
    contrasted = pow(max(vec3(0.0), contrasted), vec3(1.0 + s * 0.16));
    col = mix(col, contrasted, 0.75);

    // 8) 体积放射射线与高速集中线（不洗白画面，衬托 3D 天空光柱）
    if (ry > 0.001) {
        vec2 rayOrigin = victory ? vec2(0.5, 0.36) : vec2(0.5, 0.44);
        vec2 rv = (uv - rayOrigin) * aspect;
        float rDist = length(rv);
        float ang = atan(rv.y, rv.x);
        float beam = pow(0.5 + 0.5 * sin(ang * 16.0 + Time * 2.0), 5.0) * 0.65
                   + pow(0.5 + 0.5 * sin(ang * 29.0 - Time * 3.1), 7.0) * 0.35;
        float radialFalloff = smoothstep(1.30, 0.16, rDist) * smoothstep(0.06, 0.26, rDist);
        vec3 rayColor = victory ? vec3(0.95, 0.08, 0.18) : vec3(0.68, 0.22, 0.98);
        col += rayColor * beam * radialFalloff * ry * 0.32;

        float speedLine = pow(0.5 + 0.5 * sin(ang * 58.0 + Time * 7.5), 14.0) * smoothstep(0.42, 0.96, rDist);
        col += vec3(1.0, 0.94, 0.98) * speedLine * (ry * 0.22 + zb * 0.25);
    }

    // 9) 玻璃碎裂刻痕（先压暗裂痕底槽，再叠极细冷白/霓虹反光边 -> 立体锐利！）
    if (crackDark > 0.001) {
        col *= 1.0 - crackDark * 0.52;
    }
    if (crackLine > 0.001) {
        vec3 crackTint = victory ? vec3(1.0, 0.34, 0.46) : vec3(0.86, 0.58, 1.0);
        col += mix(crackTint, vec3(1.0), 0.45) * crackLine * 0.52;
    }

    // 10) 扫描线 + 主题调色 + 影院暗角
    float scanline = 1.0 - 0.05 * gl * (0.5 + 0.5 * sin(gl_FragCoord.y * 1.5 + Time * 26.0));
    col *= scanline;
    if (!victory) {
        col = mix(col, col * vec3(0.96, 0.86, 1.15), s * 0.46);
    } else {
        col = mix(col, col * vec3(1.12, 0.84, 0.88), s * 0.46);
    }
    float vig = smoothstep(1.36, 0.30, dist);
    col *= mix(1.0, vig, 0.35 + s * 0.32);

    // 11) 炸裂黑白漫画冲击帧（卡点 2-3 tick，极具视觉冲击！）
    if (imp > 0.001) {
        vec2 px = 2.0 / max(vec2(1.0), OutSize);
        float lC = dot(col, vec3(0.299, 0.587, 0.114));
        float lR = dot(texture(DiffuseSampler, clamp(safeUv + vec2(px.x, 0.0), vec2(0.001), vec2(0.999))).rgb, vec3(0.299, 0.587, 0.114));
        float lU = dot(texture(DiffuseSampler, clamp(safeUv + vec2(0.0, px.y), vec2(0.001), vec2(0.999))).rgb, vec3(0.299, 0.587, 0.114));
        float edge = clamp((abs(lC - lR) + abs(lC - lU)) * 9.5, 0.0, 1.0);
        float bw = step(0.38, lC);
        vec3 impactCol = victory ? vec3(clamp(1.0 - bw * 0.85 + edge, 0.0, 1.0))
                                 : vec3(clamp(bw + edge * 0.90, 0.0, 1.0));
        if (edge > 0.45) {
            impactCol = victory ? vec3(0.0) : vec3(1.0);
        }
        col = mix(col, impactCol, imp * 0.95);
    }

    // 12) 终末收束过曝 -> 纯黑
    if (blk > 0.001) {
        float flash = smoothstep(0.0, 0.25, blk) * (1.0 - smoothstep(0.25, 0.52, blk));
        vec3 flashCol = victory ? vec3(1.0, 0.14, 0.20) : vec3(0.94, 0.84, 1.0);
        col = mix(col, flashCol, flash * 0.72);
        float toBlack = smoothstep(0.32, 0.90, blk);
        col = mix(col, vec3(0.0), toBlack);
    }

    fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}
