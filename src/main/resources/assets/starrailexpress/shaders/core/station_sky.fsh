#version 150

uniform float Time;
uniform float Intensity;
uniform vec4 ColorModulator;

in vec3 vDir;
in vec4 vColor;

out vec4 fragColor;

float hash31(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

float valueNoise3(vec3 x) {
    vec3 i = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    float n000 = hash31(i + vec3(0,0,0));
    float n100 = hash31(i + vec3(1,0,0));
    float n010 = hash31(i + vec3(0,1,0));
    float n110 = hash31(i + vec3(1,1,0));
    float n001 = hash31(i + vec3(0,0,1));
    float n101 = hash31(i + vec3(1,0,1));
    float n011 = hash31(i + vec3(0,1,1));
    float n111 = hash31(i + vec3(1,1,1));
    return mix(
        mix(mix(n000, n100, f.x), mix(n010, n110, f.x), f.y),
        mix(mix(n001, n101, f.x), mix(n011, n111, f.x), f.y),
        f.z
    );
}

float fbm(vec3 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 4; i++) {
        v += a * valueNoise3(p);
        p = p * 2.06 + vec3(11.3, 7.1, 19.7);
        a *= 0.5;
    }
    return v;
}

vec3 starLayer(vec3 dir, float scale, float density, float sizePow) {
    vec3 grid = dir * scale;
    vec3 cell = floor(grid);
    vec3 f = fract(grid) - 0.5;
    float seed = hash31(cell);
    if (seed < density) return vec3(0.0);

    vec3 jitter = vec3(hash31(cell + 1.3), hash31(cell + 2.7), hash31(cell + 4.1)) - 0.5;
    float dist = length(f - jitter * 0.52);
    float core = pow(clamp(1.0 - dist * 2.8, 0.0, 1.0), sizePow);
    float twinkle = 0.62 + 0.38 * sin(Time * (1.2 + seed * 3.8) + seed * 57.0);
    vec3 tint = mix(vec3(0.68, 0.88, 1.0), vec3(0.98, 0.94, 0.84), fract(seed * 19.7));
    return tint * core * twinkle;
}

void main() {
    if (Intensity <= 0.001) {
        discard;
    }
    vec3 dir = normalize(vDir);

    // 深邃午夜宇宙底色（上天顶到下深空全包裹，彻底消除地平线断层）
    float zenith = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 deepVoid = mix(vec3(0.010, 0.014, 0.032), vec3(0.020, 0.036, 0.078), zenith);

    // 斜贯天幕的星穹银河带与银蓝星云尘埃
    float bandCoord = dot(dir, normalize(vec3(0.42, 0.58, -0.70)));
    float galaxyBand = exp(-bandCoord * bandCoord * 7.5);
    float neb1 = fbm(dir * 3.6 + vec3(Time * 0.008, 0.0, -Time * 0.006));
    float neb2 = fbm(dir * 7.2 + vec3(4.2, -Time * 0.005, 1.9));
    vec3 nebulaCol = vec3(0.11, 0.24, 0.44) * (galaxyBand * neb1 * 1.15)
                   + vec3(0.24, 0.48, 0.72) * (galaxyBand * pow(neb2, 2.0) * 0.85)
                   + vec3(0.22, 0.16, 0.46) * (pow(neb1, 2.2) * 0.42);

    // 三层不同尺度的闪耀恒星群
    vec3 stars = vec3(0.0);
    stars += starLayer(dir, 58.0, 0.91, 4.5) * 1.15;
    stars += starLayer(dir + vec3(0.17, 0.41, 0.29), 105.0, 0.88, 5.5) * 0.88;
    stars += starLayer(dir + vec3(0.63, 0.11, 0.77), 165.0, 0.85, 6.2) * 0.55;

    // 轨道赤道微光晕
    float orbitHalo = exp(-abs(dir.y) * 9.5) * 0.18;
    vec3 haloCol = vec3(0.32, 0.68, 0.96) * orbitHalo;

    // 周期性划过星空的流星轨迹
    vec3 meteor = vec3(0.0);
    if (dir.y > 0.05) {
        float period = 7.5;
        float mt = fract(Time / period);
        if (mt < 0.22) {
            float id = floor(Time / period);
            float life = mt / 0.22;
            vec3 startDir = normalize(vec3(
                sin(id * 2.3) * 0.8,
                0.35 + 0.4 * fract(id * 0.37),
                cos(id * 2.3) * 0.8
            ));
            vec3 tangent = normalize(cross(startDir, vec3(0.2, 1.0, -0.3)));
            vec3 head = normalize(startDir + tangent * (life * 0.55));
            vec3 tail = normalize(startDir + tangent * max(0.0, life * 0.55 - 0.14));
            vec3 ht = head - tail;
            float segLen2 = max(dot(ht, ht), 1e-5);
            float proj = clamp(dot(dir - tail, ht) / segLen2, 0.0, 1.0);
            vec3 closest = normalize(mix(tail, head, proj));
            float angDist = length(dir - closest);
            float streak = exp(-angDist * 260.0) * proj * sin(life * 3.14159265);
            meteor = vec3(0.82, 0.95, 1.0) * streak * 1.4;
        }
    }

    vec3 finalCol = deepVoid + nebulaCol + stars + haloCol + meteor;
    float alpha = clamp(Intensity, 0.0, 1.0) * vColor.a;
    fragColor = vec4(finalCol, alpha) * ColorModulator;
}
