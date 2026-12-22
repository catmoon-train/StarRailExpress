// 主城、地图和 Iris 共用的程序化星空。星点的种子和偏移保持原来的哈希。
const vec3 SRE_HASH_SCALE = vec3(0.1031, 0.1030, 0.0973);

float hash31(vec3 p) {
    p = fract(p * SRE_HASH_SCALE);
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

// 同一层四个格点共享 z 项，两层共享 xy 项。展开 hash31 的点积，
// 每个八角格只需对两组坐标做缩放、取小数，不再逐角重复计算。
vec4 sreNoisePlane(vec4 xySum, vec4 xyDot, float z) {
    vec4 d = xyDot + z * (z + 33.33);
    return fract((xySum + 2.0 * d) * (z + d));
}

float valueNoise3(vec3 p) {
    vec3 i = floor(p);
    vec3 lo = fract(i * SRE_HASH_SCALE);
    vec3 hi = fract((i + 1.0) * SRE_HASH_SCALE);
    vec4 x = vec4(lo.x, hi.x, lo.x, hi.x);
    vec4 y = vec4(lo.y, lo.y, hi.y, hi.y);
    vec4 xyDot = x * (y + 33.33) + y * (x + 33.33);
    vec3 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    vec4 n = mix(sreNoisePlane(x + y, xyDot, lo.z), sreNoisePlane(x + y, xyDot, hi.z), f.z);
    vec2 row = mix(n.xz, n.yw, f.x);
    return mix(row.x, row.y, f.y);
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
    float seed = hash31(cell);
    if (seed < density) return vec3(0.0);

    vec3 jitter = vec3(hash31(cell + 1.3), hash31(cell + 2.7), hash31(cell + 4.1)) - 0.5;
    vec3 delta = fract(grid) - 0.5 - jitter * 0.52;
    float dist2 = dot(delta, delta);
    // 星核以外原本亮度为零，无需再算幂、闪烁和色温。
    if (dist2 >= 1.0 / (2.8 * 2.8)) return vec3(0.0);
    float core = pow(max(1.0 - sqrt(dist2) * 2.8, 0.0), sizePow);
    float twinkle = 0.62 + 0.38 * sin(Time * (1.2 + seed * 3.8) + seed * 57.0);
    vec3 tint = mix(vec3(0.68, 0.88, 1.0), vec3(0.98, 0.94, 0.84), fract(seed * 19.7));
    return tint * core * twinkle;
}

vec3 sreStars(vec3 dir) {
    float scale = SreParams1.x;
    float density = SreParams1.y;
    float brightness = SreParams1.z;
    return starLayer(dir, scale, density, 4.5) * brightness
         + starLayer(dir + vec3(0.17, 0.41, 0.29), scale * 1.81, density, 5.5) * 0.76 * brightness
         + starLayer(dir + vec3(0.63, 0.11, 0.77), scale * 2.84, density, 6.2) * 0.48 * brightness;
}

vec3 sreMeteor(vec3 dir) {
    float cycle = Time / 7.5;
    float mt = fract(cycle);
    if (SreMeteorStr == 0.0 || mt >= 0.22 || dir.y <= 0.05) return vec3(0.0);

    float id = floor(cycle);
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
    float proj = clamp(dot(dir - tail, ht) / max(dot(ht, ht), 1e-5), 0.0, 1.0);
    vec3 closest = normalize(mix(tail, head, proj));
    float streak = exp(-length(dir - closest) * 260.0) * proj * sin(life * 3.14159265);
    return vec3(0.82, 0.95, 1.0) * streak * 1.4 * SreMeteorStr;
}

vec3 sreStarfield(vec3 dir) {
    float zenith = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 col = mix(SreVoidA, SreVoidB, zenith);

    // 按整次绘制不变的强度跳过关闭的层：像素夜空无星云，纯白仅保留底色渐变。
    if (SreParams0.w != 0.0) {
        float bandCoord = dot(dir, normalize(SreBandDir));
        float galaxyBand = exp(-bandCoord * bandCoord * SreParams0.x) * SreParams0.y;
        float nebScale = SreParams0.z;
        float neb1 = fbm(dir * nebScale + vec3(Time * 0.008, 0.0, -Time * 0.006));
        float neb2 = fbm(dir * (nebScale * 2.0 + SreParams2.x) + vec3(4.2, -Time * 0.005, 1.9));
        vec3 nebula = SreNebA * (galaxyBand * neb1 * 1.15)
                    + SreNebB * (galaxyBand * (neb2 * neb2) * 0.85)
                    + SreNebC * (pow(neb1, 2.2) * 0.42);
        col += nebula * SreParams0.w;
    }
    if (SreParams1.z != 0.0) col += sreStars(dir);
    if (SreParams1.w != 0.0) col += SreHaloColor * (exp(-abs(dir.y) * 9.5) * SreParams1.w);
    return col + sreMeteor(dir);
}

// 云隙光：低角度的光源照亮云层，星点仅在云缝中可见。
vec3 sreCloudGlow(vec3 dir) {
    float drift = Time * 0.008;
    float sun = max(dot(dir, normalize(SreBandDir)), 0.0);
    float halo = pow(sun, max(SreParams0.x, 0.5)) * SreParams0.y;
    float c1 = fbm(dir * SreParams0.z + vec3(drift, 0.0, drift * 0.7));
    float c2 = fbm(dir * (SreParams0.z * 2.3) - vec3(0.0, drift * 0.9, 0.0));
    float cloud = clamp((c1 * 0.78 + c2 * 0.32 - 0.30) * 2.8 * SreParams0.w, 0.0, 1.0);
    cloud *= 1.0 - clamp(halo * 1.5, 0.0, 0.88);
    float zen = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 col = mix(SreVoidA, SreVoidB, zen);
    if (cloud < 1.0) {
        vec3 stars = starLayer(dir, SreParams1.x, SreParams1.y, 4.5) * SreParams1.z
                   + starLayer(dir + vec3(0.17, 0.41, 0.29), SreParams1.x * 1.81, SreParams1.y, 5.5) * 0.76 * SreParams1.z;
        col += stars * (1.0 - cloud);
    }
    vec3 cloudCol = mix(SreNebA, SreNebB, clamp(halo * 1.7, 0.0, 1.0));
    col = mix(col, cloudCol, cloud);
    col += SreNebB * pow(sun, 90.0) * 1.8;
    return col + SreHaloColor * halo * 0.55;
}

// 东方快车夜雪：保留原版和 Iris 各自的地平线光晕、雪原亮度曲线。
vec3 sreWinterSky(vec3 dir, float horizonPow, float snowPow, float snowTint) {
    vec3 col = vec3(0.0);
    // 雪原完全遮住的方向，无需计算三层星点、两层极光和弯月。
    if (dir.y > -0.01) {
        float zen = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
        col = mix(SreVoidA, SreVoidB, zen);
        col += SreNebC * pow(1.0 - abs(dir.y), horizonPow) * SreParams0.w;
        col += sreStars(dir) * smoothstep(-0.02, 0.18, dir.y);

        // 极光帘幕用连续的方向做噪声输入，避免 atan 在 ±π 处的竖直接缝。
        float wave = fbm(dir * SreParams0.y + vec3(0.0, Time * 0.015, 0.0)) * 0.62 + 0.20;
        float dY = dir.y - wave;
        float curtain = exp(-dY * dY * 22.0);
        float strands = fbm(dir * 5.0 + vec3(0.0, -Time * 0.045, 0.0));
        float aur = curtain * (0.40 + 0.95 * strands);
        aur = aur * aur * SreParams0.x;
        col += mix(SreNebA, SreNebB, clamp(strands * 1.5, 0.0, 1.0)) * aur;

        if (SreParams2.y != 0.0) {
            vec3 moonDir = normalize(SreBandDir);
            float aa = 0.0025;
            float mAng = acos(clamp(dot(dir, moonDir), -1.0, 1.0));
            float mR = max(SreParams2.x, 0.001);
            float disc = 1.0 - smoothstep(mR - aa, mR + aa, mAng);
            vec3 side = normalize(cross(moonDir, vec3(0.0, 1.0, 0.0)) + vec3(1e-5));
            vec3 offDir = normalize(moonDir + side * 0.42);
            float offAng = acos(clamp(dot(dir, offDir), -1.0, 1.0));
            float cut = 1.0 - smoothstep(mR * 0.9 - aa, mR * 0.9 + aa, offAng);
            col += SreHaloColor * disc * (1.0 - cut) * SreParams2.y;
        }
    }
    if (dir.y < 0.03) {
        float t = clamp(-dir.y, 0.0, 1.0);
        float bump = fbm(dir * SreParams0.z);
        // 噪声在 [0,1] 内，只有山脊过渡带需要第二次采样。
        float inRidge = 1.0;
        if (t >= 0.030 + 0.028 + 0.005) {
            inRidge = 0.0;
        } else if (t > 0.030 - 0.005) {
            float ridgeN = fbm(vec3(dir.x * 3.0, 7.3, dir.z * 3.0));
            float ridgeH = 0.030 + ridgeN * 0.028;
            inRidge = 1.0 - smoothstep(ridgeH - 0.005, ridgeH + 0.005, t);
        }
        vec3 snow = mix(SreVoidA, SreNebC * snowTint, pow(1.0 - t, snowPow)) * (0.65 + 0.7 * bump);
        snow *= SreParams1.w;
        snow = mix(snow, vec3(0.030, 0.040, 0.060), inRidge * 0.85);
        col = mix(col, snow, 1.0 - smoothstep(-0.01, 0.03, dir.y));
    }
    return col;
}

// 黑洞及其镜像光线与中心夹角相同，若连包围吸积盘的球都碰不到，就不用求盘面交点。
bool sreDiskInReach(float cosT, float rOut) {
    return rOut >= 1.0 || (cosT > 0.0 && cosT * cosT + rOut * rOut >= 0.99999);
}
