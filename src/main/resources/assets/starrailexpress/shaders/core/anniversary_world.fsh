#version 150

#define PI 3.14159265359

uniform float Time;
uniform vec3 CameraPos;
uniform vec3 HeadlampPos;
uniform float CosmicProgress;
uniform vec3 WormholePos;
uniform vec4 ColorModulator;

in vec3 vWorldPos;
in vec2 vMatProps; // x = emissive, y = matId + ao * 0.9
in vec4 vColor;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float hash31(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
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

float waveHeight(vec2 xz, float t) {
    float w1 = sin(xz.x * 0.72 + xz.y * 0.35 + t * 1.9);
    float w2 = cos(xz.x * 1.15 - xz.y * 0.85 + t * 1.4);
    float n = valueNoise2(xz * 0.45 + vec2(0.0, t * 0.55));
    return w1 * 0.38 + w2 * 0.30 + n * 0.65;
}

void main() {
    vec3 toCam = CameraPos - vWorldPos;
    float viewDist = length(toCam);
    vec3 viewDir = toCam / max(viewDist, 0.0001);

    // 必须在一致控制流内求解屏幕导数，防止分支内部 NaN
    vec3 dx = dFdx(vWorldPos);
    vec3 dy = dFdy(vWorldPos);
    vec3 n = cross(dx, dy);
    float nLen = length(n);
    vec3 normal = nLen > 1e-6 ? (n / nLen) : vec3(0.0, 1.0, 0.0);
    if (dot(normal, viewDir) < 0.0) {
        normal = -normal;
    }

    float emissive = max(vMatProps.x, 0.0);
    int matId = int(floor(vMatProps.y + 0.001));
    float ao = clamp(fract(vMatProps.y) / 0.9, 0.08, 0.95);

    float cosmic = clamp(CosmicProgress, 0.0, 1.0);
    vec3 albedo = vColor.rgb;
    vec3 lit = albedo;

    if (matId == 2) {
        // ── 镜面波光夜海：多层连续波浪法线 + 弯月银金光道 + 车窗摇曳倒影 ──
        vec2 p = vWorldPos.xz;
        float eps = 0.25;
        float hC = waveHeight(p, Time);
        float hX = waveHeight(p + vec2(eps, 0.0), Time);
        float hZ = waveHeight(p + vec2(0.0, eps), Time);
        vec3 waterN = normalize(vec3((hC - hX) * 0.28, 1.0, (hC - hZ) * 0.28));

        float fres = pow(max(1.0 - max(dot(waterN, viewDir), 0.0), 0.0001), 3.6);
        vec3 seaDeep = vec3(0.020, 0.036, 0.086);
        vec3 skyRefl = mix(vec3(0.075, 0.118, 0.235), vec3(0.035, 0.052, 0.128), cosmic);
        vec3 seaCol = mix(seaDeep, skyRefl, 0.24 + fres * 0.68);

        // 对齐弯月方向的破碎银金波光粼粼光道
        vec3 moonDir = normalize(vec3(0.45, 0.56, -0.68));
        vec3 reflDir = reflect(-viewDir, waterN);
        float moonSpec = pow(max(dot(reflDir, moonDir), 0.0), 34.0);
        float moonPath = exp(-abs(p.x - 16.0 + p.y * 0.36) * 0.055) * (1.0 - smoothstep(-45.0, 20.0, p.y));
        vec3 moonGlint = vec3(1.00, 0.88, 0.58) * (moonSpec * 1.10 + moonPath * max(waterN.x * 2.5 + 0.35, 0.0) * 0.24);

        // 桥下海面随波摇曳的列车暖琥珀车窗与大灯倒影
        float underTrack = exp(-abs(p.x) * 0.28);
        float trainSpan = (1.0 - smoothstep(22.0, 34.5, p.y)) * smoothstep(-22.0, -12.0, p.y);
        float windowBand = 0.55 + 0.45 * sin(p.y * 2.9 + Time * 0.8);
        float waveRipple = 0.45 + 0.55 * smoothstep(-0.2, 0.65, waterN.x * 3.0 + waterN.z * 2.0);
        vec3 trainRefl = vec3(1.00, 0.78, 0.40) * underTrack * trainSpan * windowBand * waveRipple * 0.52;

        float headPath = exp(-abs(p.x) * 0.36) * (1.0 - smoothstep(-28.0, -14.0, p.y)) * smoothstep(-48.0, -22.0, p.y);
        vec3 headRefl = vec3(1.00, 0.90, 0.64) * headPath * waveRipple * 0.45;

        lit = mix(seaCol + moonGlint + trainRefl + headRefl, vec3(0.015, 0.022, 0.055), cosmic * 0.65);
    } else if (emissive >= 0.45) {
        // ── 自发光材质（车窗、探照灯、路灯、星轨、天体仪符文）──
        float fresRim = pow(max(1.0 - max(dot(normal, viewDir), 0.0), 0.0001), 2.5);
        lit = albedo * (1.00 + emissive * 0.42) + albedo * fresRim * 0.16;
    } else {
        // ── 三渲二风格化受光材质（0=清漆车体, 1=石材, 3=雕花黄铜, 4=星晶）──
        bool isPaint = (matId == 0);
        bool isStone = (matId == 1);
        bool isBrass = (matId == 3);
        bool isAstral = (matId == 4);

        vec3 texAlbedo = albedo;
        if (isStone) {
            float grain = (hash31(floor(vWorldPos * 8.0)) - 0.5) * 0.09;
            vec3 brickCoord = fract(vWorldPos * 1.4);
            float seam = (brickCoord.y < 0.06 || brickCoord.x < 0.04) ? -0.055 : 0.0;
            texAlbedo = clamp(albedo * (1.0 + grain + seam), 0.0, 1.0);
        } else if (isBrass) {
            float brush = (hash21(vec2(floor(vWorldPos.z * 14.0), floor(vWorldPos.y * 14.0))) - 0.5) * 0.045;
            texAlbedo = clamp(albedo * (1.0 + brush), 0.0, 1.0);
        }

        // Half-Lambert 柔和包裹漫反射 + 双色半球环境光 * 顶点 AO
        vec3 moonDir = normalize(vec3(0.52, 0.72, -0.46));
        float halfLambert = dot(normal, moonDir) * 0.5 + 0.5;
        float celDiff = mix(halfLambert, smoothstep(0.24, 0.78, halfLambert), 0.48);

        float hemi = normal.y * 0.5 + 0.5;
        vec3 shadowCol = mix(vec3(0.06, 0.08, 0.16), vec3(0.04, 0.06, 0.14), cosmic);
        vec3 skyHemi = mix(vec3(0.18, 0.24, 0.38), vec3(0.12, 0.18, 0.34), cosmic);
        vec3 warmBounce = vec3(0.22, 0.15, 0.08) * (1.0 - hemi) * 0.32;
        vec3 ambient = mix(shadowCol, skyHemi, hemi) + warmBounce;
        vec3 keyLight = vec3(1.00, 0.88, 0.68) * celDiff * (isStone ? 0.72 : 0.86);

        // 探照灯与列车暖窗近场泛光
        vec3 toHead = HeadlampPos - vWorldPos;
        float dHead = length(toHead);
        float headAtten = exp(-dHead * 0.20) * max(0.0, dot(normal, toHead / max(dHead, 0.0001)) * 0.5 + 0.5);
        vec3 trainNearest = vec3(0.0, 1.8, clamp(vWorldPos.z, -14.5, 32.0));
        float trainGlow = exp(-length(trainNearest - vWorldPos) * 0.32) * 0.34;

        // 镜面高光与轮廓边缘光
        vec3 halfVec = normalize(moonDir + viewDir);
        float specDot = max(dot(normal, halfVec), 0.0);
        float fresnel = pow(max(1.0 - max(dot(normal, viewDir), 0.0), 0.0001), 3.2);

        vec3 specCol = vec3(0.0);
        if (isBrass) {
            float band1 = smoothstep(0.56, 0.68, specDot) * 0.48;
            float band2 = smoothstep(0.84, 0.92, specDot) * 0.40;
            specCol = vec3(1.00, 0.88, 0.58) * (band1 + band2);
        } else if (isPaint) {
            float clearcoat = smoothstep(0.76, 0.86, specDot) * 0.28;
            specCol = vec3(0.82, 0.92, 1.00) * clearcoat;
        } else if (isAstral) {
            specCol = vec3(0.65, 0.94, 1.00) * smoothstep(0.60, 0.80, specDot) * 0.45;
        } else {
            specCol = vec3(0.78, 0.84, 0.96) * pow(max(specDot, 0.0001), 16.0) * 0.08;
        }

        // 星门方向金青双色边缘光
        vec3 gateRim = vec3(0.0);
        if (cosmic > 0.01) {
            vec3 toGate = normalize(WormholePos - vWorldPos);
            float gDot = max(dot(normal, toGate), 0.0);
            vec3 astralCyan = vec3(0.42, 0.88, 1.00);
            vec3 astralGold = vec3(1.00, 0.85, 0.52);
            vec3 rimTint = mix(astralCyan, astralGold, gDot * 0.55);
            float rimWeight = isBrass ? 0.72 : (isPaint ? 0.52 : 0.34);
            gateRim = rimTint * ((gDot * 0.40 + fresnel * 0.70) * cosmic * rimWeight);
        }

        vec3 coolRim = vec3(0.48, 0.68, 0.92) * fresnel * (isPaint ? 0.24 : (isBrass ? 0.22 : 0.09));

        lit = texAlbedo * (ambient + keyLight) * ao
            + texAlbedo * vec3(1.00, 0.80, 0.44) * (headAtten * 0.62 + trainGlow)
            + specCol
            + coolRim
            + gateRim;
    }

    // 远景空气透视雾平滑衔接天际与深空
    float fogDist = max(0.0, viewDist - 24.0);
    float distFog = 1.0 - exp(-fogDist * mix(0.012, 0.0040, cosmic));
    float heightMist = exp(-max(0.0, vWorldPos.y + 8.5) * 0.24) * 0.26 * (1.0 - cosmic);
    float emissiveScale = (emissive >= 0.45) ? (1.0 - cosmic * 0.90) * 0.25 : 0.92;
    float fog = clamp(distFog * emissiveScale + heightMist * (emissive >= 0.45 ? 0.25 : 1.0), 0.0, 0.92);

    vec3 twilightFog = mix(vec3(0.072, 0.106, 0.214), vec3(0.165, 0.138, 0.150),
            clamp(0.40 - vWorldPos.y * 0.025, 0.0, 0.55));
    vec3 fogColor = mix(twilightFog, vec3(0.018, 0.028, 0.072), cosmic);
    lit = mix(lit, fogColor, fog);

    fragColor = vec4(lit, vColor.a) * ColorModulator;
}
