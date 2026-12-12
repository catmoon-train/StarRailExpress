#version 150

#define PI 3.14159265359

uniform float Time;
uniform vec2 Resolution;
uniform vec2 CameraAngles;
uniform float IntroProgress;
uniform float CosmicProgress;
uniform vec2 WormholeScreenPos;
uniform float WarpTension;
uniform vec2 RiftState;
uniform vec4 ColorModulator;

in vec2 texCoord;
in vec4 vertexColor;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(234.34, 435.345));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

float valueNoise2(vec2 x) {
    vec2 i = floor(x);
    vec2 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm2(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    mat2 rot = mat2(0.80, 0.60, -0.60, 0.80);
    for (int i = 0; i < 4; i++) {
        v += a * valueNoise2(p);
        p = rot * p * 2.05 + vec2(11.3, 7.9);
        a *= 0.5;
    }
    return v;
}

vec3 smoothStarLayer(vec2 uvCoord, float gridScale, float density, float timeSec, float spikeStrength) {
    vec2 g = uvCoord * gridScale;
    vec2 cell = floor(g);
    vec2 f = fract(g) - 0.5;
    float seed = hash21(cell + gridScale * 1.37);
    if (seed < density) {
        return vec3(0.0);
    }
    vec2 jitter = vec2(hash21(cell + 1.13), hash21(cell + 2.71)) - 0.5;
    vec2 d = f - jitter * 0.62;
    float dist = length(d);

    float core = exp(-dist * dist * 46.0);
    float spikes = 0.0;
    if (spikeStrength > 0.01 && seed > density + (1.0 - density) * 0.62) {
        float sx = exp(-abs(d.y) * 32.0) * exp(-abs(d.x) * 6.5);
        float sy = exp(-abs(d.x) * 32.0) * exp(-abs(d.y) * 6.5);
        spikes = (sx + sy) * 0.55 * spikeStrength;
    }

    float twinkle = 0.64 + 0.36 * sin(timeSec * (1.2 + seed * 3.0) + seed * 47.0);
    vec3 coolStar = vec3(0.72, 0.88, 1.00);
    vec3 warmStar = vec3(1.00, 0.88, 0.64);
    vec3 tint = mix(coolStar, warmStar, fract(seed * 19.7));
    return tint * (core + spikes) * twinkle;
}

vec3 smoothShootingStar(vec2 uv, float aspect, float timeSec, float phaseOffset) {
    float period = 7.8;
    float t = fract(timeSec / period + phaseOffset);
    if (t > 0.16) {
        return vec3(0.0);
    }
    float life = t / 0.16;
    float id = floor(timeSec / period + phaseOffset);
    vec2 start = vec2(mix(0.26, 0.88, hash21(vec2(id, 1.3))), mix(0.60, 0.88, hash21(vec2(id, 4.7))));
    vec2 vel = normalize(vec2(-1.0, -0.36));
    vec2 head = start + vel * (life * 0.42);
    vec2 rel = (uv - head) * vec2(aspect, 1.0);

    float proj = clamp(dot(rel, -vel), 0.0, 0.16);
    float perp = length(rel - (-vel) * proj);
    float core = exp(-perp * 480.0);
    float trail = (1.0 - proj / 0.16) * sin(life * PI);
    return mix(vec3(0.66, 0.90, 1.00), vec3(1.00, 0.90, 0.64), 1.0 - proj / 0.16) * core * trail * 0.95;
}

void main() {
    float aspect = Resolution.x / max(Resolution.y, 1.0);
    vec2 uv = texCoord;
    vec2 skyUv = uv + vec2(CameraAngles.x * 0.22, CameraAngles.y * 0.16);

    float cosmic = clamp(CosmicProgress, 0.0, 1.0);
    float crack = clamp(RiftState.x, 0.0, 1.0);
    float open = clamp(RiftState.y, 0.0, 1.0);

    // 引力透镜星渊方向偏移
    vec2 whDelta = (uv - WormholeScreenPos) * vec2(aspect, 1.0);
    float whDist = length(whDelta);
    float omen = smoothstep(0.0, 0.22, IntroProgress);
    float lensDrive = max(cosmic, max(crack * 0.70, omen * 0.35));
    vec2 lensedSkyUv = skyUv;
    if (lensDrive > 0.01 && whDist > 0.002 && whDist < 0.48) {
        float ripple = 1.0 + 0.10 * sin(whDist * 24.0 - Time * 2.6);
        float lensStrength = (1.0 - smoothstep(0.02, 0.48, whDist)) * lensDrive * (0.20 + 0.42 * WarpTension) * ripple;
        vec2 whDir = whDelta / max(whDist, 0.0001);
        vec2 whTan = vec2(-whDir.y, whDir.x);
        lensedSkyUv += (whTan * 0.42 - whDir * 0.58) * (lensStrength * 0.062);
    }

    // 1. 午夜丝绒靛蓝夜空梯度 -> 360 深空宇宙底色
    float h = clamp(uv.y + CameraAngles.y * 0.12, 0.0, 1.0);
    vec3 colZenith = mix(vec3(0.028, 0.044, 0.098), vec3(0.016, 0.024, 0.062), cosmic);
    vec3 colMid    = mix(vec3(0.070, 0.108, 0.218), vec3(0.032, 0.046, 0.118), cosmic);
    vec3 colHoriz  = mix(vec3(0.140, 0.145, 0.240), vec3(0.210, 0.148, 0.102), 0.55);

    vec3 sky = mix(colMid, colZenith, smoothstep(0.22, 0.92, h));
    float horizGlow = exp(-pow(max(abs(h - 0.23) / 0.16, 0.0001), 2.0)) * (1.0 - cosmic * 0.85);
    sky = mix(sky, colHoriz, clamp(horizGlow * 0.65, 0.0, 0.78));
    sky = mix(mix(vec3(0.025, 0.038, 0.088), colZenith, cosmic), sky, smoothstep(0.05, 0.24, h));

    // 2. 璀璨星穹银河尘埃带（深靛青 / 星尘银蓝 / 香槟暖金丝缕交织）
    vec2 nebUv = (lensedSkyUv - 0.5) * vec2(aspect, 1.0);
    float bandAxis = nebUv.y - nebUv.x * 0.34 - 0.06;
    float milkyEnv = exp(-bandAxis * bandAxis / (0.045 + 0.065 * cosmic));
    float milkyMask = mix(smoothstep(0.24, 0.66, h), 1.0, cosmic);
    float f1 = fbm2(nebUv * 2.4 + vec2(Time * 0.005, -Time * 0.003));
    float f2 = fbm2(nebUv * 5.2 + vec2(-Time * 0.007, 3.1));
    float filament = smoothstep(0.28, 0.82, f1 * 0.62 + f2 * 0.38);

    vec3 nebIndigo = vec3(0.047, 0.106, 0.227);
    vec3 nebSilver = vec3(0.227, 0.420, 0.612);
    vec3 nebGold   = vec3(0.784, 0.588, 0.282);
    vec3 nebula = nebIndigo * (0.45 + 0.65 * f1)
                + nebSilver * filament * (0.42 + 0.35 * cosmic)
                + nebGold * pow(max(f2 * filament, 0.0001), 2.2) * (0.35 + 0.40 * cosmic);
    sky += nebula * milkyEnv * milkyMask * (0.68 + 0.48 * cosmic);

    // 3. 受月光镀银金边的轻柔夜云带（随星际转场淡出）
    float cloudVis = (1.0 - cosmic * 0.92) * smoothstep(0.14, 0.32, h) * (1.0 - smoothstep(0.42, 0.68, h));
    if (cloudVis > 0.01) {
        float c1 = fbm2(vec2(skyUv.x * 2.8 + Time * 0.012, skyUv.y * 5.5));
        float c2 = fbm2(vec2(skyUv.x * 5.2 - Time * 0.008, skyUv.y * 9.0 + 2.4));
        float cloudDens = smoothstep(0.46, 0.78, c1 * 0.68 + c2 * 0.32);
        float silverRim = smoothstep(0.44, 0.56, c1 * 0.68 + c2 * 0.32) * (1.0 - cloudDens * 0.65);
        vec3 cloudBody = vec3(0.055, 0.078, 0.155);
        vec3 cloudEdge = vec3(0.68, 0.64, 0.56);
        sky = mix(sky, cloudBody, cloudDens * cloudVis * 0.55);
        sky += cloudEdge * silverRim * cloudVis * 0.32;
    }

    // 4. 三层闪烁星群 + 头等星十字星芒 + 渐变流星
    float starFade = mix(smoothstep(0.18, 0.52, h), 1.0, cosmic);
    vec2 starCoord = lensedSkyUv * vec2(aspect, 1.0);
    vec3 stars = vec3(0.0);
    stars += smoothStarLayer(starCoord, 14.0, 0.91 - cosmic * 0.03, Time, 1.0) * 0.95;
    stars += smoothStarLayer(starCoord + vec2(0.37, 0.19), 26.0, 0.93 - cosmic * 0.03, Time * 1.25, 0.45) * 0.65;
    stars += smoothStarLayer(starCoord + vec2(0.71, 0.53), 46.0, 0.955, Time * 1.5, 0.0) * (0.45 + 0.35 * cosmic);
    stars += smoothShootingStar(uv, aspect, Time, 0.18);
    sky += stars * starFade;

    // 5. 弯月（多层柔和暖金大气月晕 + 地球照暗面轮廓 + 锐利抗锯齿金色月牙）
    vec2 moonCenter = vec2(0.78, 0.76) + vec2(CameraAngles.x * 0.10, CameraAngles.y * 0.08);
    vec2 moonDelta = (uv - moonCenter) * vec2(aspect, 1.0);
    float moonDist = length(moonDelta);
    float moonVis = 1.0 - cosmic * 0.38;

    float moonHalo = exp(-moonDist * 6.5) * 0.22 + exp(-moonDist * 18.0) * 0.30;
    float disc = 1.0 - smoothstep(0.044, 0.0465, moonDist);
    float cut = 1.0 - smoothstep(0.040, 0.0425, length(moonDelta - vec2(-0.016, 0.013)));
    float crescent = clamp(disc - cut, 0.0, 1.0);
    float earthshine = disc * (1.0 - crescent) * 0.08;

    sky += vec3(0.94, 0.72, 0.36) * moonHalo * moonVis;
    sky += vec3(0.24, 0.30, 0.44) * earthshine * moonVis;
    sky = mix(sky, vec3(1.00, 0.91, 0.64), crescent * moonVis);

    // 6. 物理感金青引力透镜星渊（精准嵌入 3D 天体仪星门中央内环）
    if (omen > 0.005 || crack > 0.005 || open > 0.005) {
        float coreRadius = mix(0.006, 0.072, pow(max(open, 0.0001), 0.95));
        float ang = atan(whDelta.y, whDelta.x);

        // 预兆微光脉动
        if (omen > 0.005 && open < 0.55) {
            float omenEnv = omen * (1.0 - smoothstep(0.15, 0.55, open));
            float omenPulse = exp(-whDist * 14.0) * 0.45 + exp(-whDist * 38.0) * 0.55;
            sky += vec3(0.95, 0.80, 0.48) * omenPulse * omenEnv * 0.48;
        }

        // 成型后的深邃星渊事件视界
        float holeMask = (1.0 - smoothstep(coreRadius * 0.82, coreRadius * 1.02, whDist)) * smoothstep(0.04, 0.35, open);
        if (holeMask > 0.005) {
            float innerN = clamp(whDist / max(coreRadius, 0.001), 0.0, 1.0);
            vec3 abyss = mix(vec3(0.008, 0.010, 0.024), vec3(0.025, 0.045, 0.110), pow(max(innerN, 0.0001), 2.4));
            sky = mix(sky, abyss, holeMask);
        }

        // 香槟金—冰青多普勒光子环 + 螺旋流光吸积星云涡流
        float ringPhase = smoothstep(0.02, 0.38, max(crack * 0.6, open));
        if (ringPhase > 0.005) {
            float ringDist = abs(whDist - coreRadius * 1.06);
            float photonRing = exp(-pow(max(ringDist / max(coreRadius * 0.14, 0.006), 0.0001), 2.0));
            float doppler = 0.72 + 0.28 * cos(ang + 0.6);
            vec3 ringCol = mix(vec3(0.42, 0.88, 1.00), vec3(1.00, 0.86, 0.52), 0.55 + 0.45 * sin(ang * 2.0 - Time * 1.2));
            sky += ringCol * photonRing * doppler * ringPhase * (0.95 + 0.55 * WarpTension);

            // 螺旋吸积丝缕
            float spiralCoord = ang * 3.0 - whDist * 34.0 + Time * 1.4;
            float spiralArms = pow(max(0.5 + 0.5 * sin(spiralCoord), 0.0001), 3.0);
            float spiralEnv = smoothstep(coreRadius * 0.90, coreRadius * 1.35, whDist) * exp(-max(whDist - coreRadius, 0.0) * 14.0);
            vec3 accCol = mix(vec3(0.32, 0.72, 0.98), vec3(0.98, 0.80, 0.46), spiralArms);
            sky += accCol * spiralArms * spiralEnv * ringPhase * (0.72 + 0.65 * WarpTension);
        }
    }

    // 微弱 8-bit 去色带抖动
    float dither = (hash21(gl_FragCoord.xy + fract(Time) * 37.0) - 0.5) / 255.0;
    sky = clamp(sky + dither, 0.0, 1.0);

    fragColor = vec4(sky, 1.0) * vertexColor * ColorModulator;
}
