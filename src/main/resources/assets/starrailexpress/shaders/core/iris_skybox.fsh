#version 150

#define SRE_PI 3.1415926535897932

uniform sampler2D DepthSampler;
uniform sampler2D OpaqueDepthSampler;
uniform mat4 InverseProjection;
uniform mat4 InverseModelView;
uniform int HasOpaqueDepth;

uniform float Time;
uniform float Intensity;
uniform vec4 ColorModulator;

uniform vec3 SreVoidA;
uniform vec3 SreVoidB;
uniform vec3 SreNebA;
uniform vec3 SreNebB;
uniform vec3 SreNebC;
uniform vec3 SreHaloColor;
uniform vec3 SreBandDir;
uniform vec4 SreParams0;
uniform vec4 SreParams1;
uniform vec4 SreParams2;
uniform float SreMeteorStr;
uniform vec4 SreTaiji;
uniform vec4 SreMode;

#moj_import <sre_qingxi_sky.glsl>

in vec2 texCoord;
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

vec3 diskSample(vec3 ray, vec3 center, vec3 diskN, vec3 basisX, vec3 basisY,
                float rIn, float rOut, float brightness, float texAmount, float time) {
    float dn = dot(ray, diskN);
    if (abs(dn) < 0.03) return vec3(0.0);
    float t = dot(center, diskN) / dn;
    if (t <= 0.0) return vec3(0.0);
    vec3 q = t * ray - center;
    float r = length(q);
    if (r < rIn || r > rOut) return vec3(0.0);
    float s = (r - rIn) / max(rOut - rIn, 1e-4);

    float ang = atan(dot(q, basisY), dot(q, basisX)) + s * 5.0 + time * 0.12;
    float tex = fbm(vec3(cos(ang) * 2.2, sin(ang) * 2.2, s * 3.5));
    vec3 c = mix(SreNebA, SreNebB, pow(s, 0.65));

    vec3 vel = cross(diskN, q / max(r, 1e-4));
    float dop = clamp(dot(vel, ray), -1.0, 1.0);
    float b = brightness * (1.0 + 0.6 * dop) * clamp(0.45 / abs(dn), 0.0, 2.2);
    b *= mix(1.0, 0.5 + 1.0 * tex, texAmount);
    return c * b;
}

vec3 computeSkyboxColor(vec3 dir) {
    if (SreMode.x > 5.5 && SreMode.x < 6.5) {
        return qxRsSky(dir);
    }
    if (SreTaiji.x > 0.5) {
        float ang = atan(dir.z, dir.x) + SreTaiji.z;
        float u = ang / SRE_PI;
        float v = asin(clamp(dir.y, -1.0, 1.0)) / (SRE_PI * 0.5);
        vec2 p = vec2(u, v) / max(SreTaiji.y, 0.05);
        float r = length(p);
        float aa = max(fwidth(r), 0.002) * (1.0 + SreTaiji.w * 40.0);
        float white = ((p.y > 0.0) != (p.x > 0.0)) ? 1.0 : 0.0;
        float d1 = length(p - vec2(0.5, 0.0));
        float d2 = length(p - vec2(-0.5, 0.0));
        white = mix(white, 0.0, 1.0 - smoothstep(0.5 - aa, 0.5 + aa, d1));
        white = mix(white, 1.0, 1.0 - smoothstep(0.5 - aa, 0.5 + aa, d2));
        float inCircle = 1.0 - smoothstep(1.0 - aa, 1.0 + aa, r);
        vec3 c = mix(SreVoidA, SreVoidB, white);
        return mix(SreVoidA, c, inCircle);
    }

    if (SreMode.x > 0.5 && SreMode.x < 1.5) {
        float drift = Time * 0.008;
        vec3 sunDir = normalize(SreBandDir);
        float sun = max(dot(dir, sunDir), 0.0);
        float halo = pow(sun, max(SreParams0.x, 0.5)) * SreParams0.y;
        float c1 = fbm(dir * SreParams0.z + vec3(drift, 0.0, drift * 0.7));
        float c2 = fbm(dir * (SreParams0.z * 2.3) - vec3(0.0, drift * 0.9, 0.0));
        float cloud = clamp((c1 * 0.78 + c2 * 0.32 - 0.30) * 2.8 * SreParams0.w, 0.0, 1.0);
        cloud *= 1.0 - clamp(halo * 1.5, 0.0, 0.88);
        float clear = 1.0 - cloud;
        vec3 stars = starLayer(dir, SreParams1.x, SreParams1.y, 4.5) * SreParams1.z
                   + starLayer(dir + vec3(0.17, 0.41, 0.29), SreParams1.x * 1.81, SreParams1.y, 5.5) * 0.76 * SreParams1.z;
        float zen = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
        vec3 col = mix(SreVoidA, SreVoidB, zen) + stars * clear;
        vec3 cloudCol = mix(SreNebA, SreNebB, clamp(halo * 1.7, 0.0, 1.0));
        col = mix(col, cloudCol, cloud);
        col += SreNebB * pow(sun, 90.0) * 1.8;
        col += SreHaloColor * halo * 0.55;
        return col;
    }

    if (SreMode.x > 1.5 && SreMode.x < 2.5) {
        vec3 D = normalize(SreBandDir);
        float cosT = dot(dir, D);
        float theta = acos(clamp(cosT, -1.0, 1.0));
        float rh = max(SreParams0.x, 0.004);
        float tilt = SreParams0.y;
        float rIn = SreParams0.z;
        float rOut = SreParams0.w;
        float starScale = SreParams1.x;
        float diskStr = SreParams1.y;
        float diskTex = SreParams1.z;
        float lensStr = SreParams2.z;
        float ringStr = SreParams2.w;

        vec3 upv = abs(D.y) < 0.92 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0);
        vec3 bx = normalize(cross(upv, D));
        vec3 by = cross(D, bx);
        vec3 N = normalize(D * cos(tilt) + by * sin(tilt));

        float zen = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
        vec3 col = mix(SreVoidA, SreVoidB, zen);
        float bend = clamp(1.0 - theta / (rh * 7.0), 0.0, 1.0);
        vec3 lensed = normalize(mix(dir, D, bend * bend * 0.6));
        vec3 stars = starLayer(lensed, starScale, 0.93, 4.5)
                   + starLayer(lensed + vec3(0.17, 0.41, 0.29), starScale * 1.81, 0.93, 5.5) * 0.76;
        col += stars * (1.0 + bend * 1.8);

        vec3 dirP = 2.0 * cosT * D - dir;
        vec3 disk = diskSample(dir, D, N, bx, by, rIn, rOut, diskStr, diskTex, Time);
        vec3 diskL = diskSample(dirP, D, N, bx, by, rIn, rOut, diskStr, diskTex, Time);

        if (theta < rh) {
            col = diskL;
        } else {
            col += disk + diskL * 0.85;
            float erX = (theta - rh * 1.25) / (rh * 0.55);
            col += SreNebC * exp(-erX * erX) * lensStr * 0.8;
            float prX = (theta - rh * 1.03) / (rh * 0.11);
            col += SreHaloColor * exp(-prX * prX) * ringStr * 2.4;
        }
        return col;
    }

    if (SreMode.x > 2.5 && SreMode.x < 3.5) {
        vec3 moonDir = normalize(SreBandDir);
        float zen = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
        float horizon = 1.0 - abs(dir.y);

        // 夜空底色：地平线方向偏冷，天顶是深蓝
        vec3 col = mix(SreVoidA, SreVoidB, zen);
        col += SreNebC * pow(horizon, 7.0) * SreParams0.w;

        // 星空（地平线以下看不见）
        float ns = SreParams1.x;
        float nd = SreParams1.y;
        float nb = SreParams1.z;
        vec3 stars = starLayer(dir, ns, nd, 4.5) * 1.0 * nb
                   + starLayer(dir + vec3(0.17, 0.41, 0.29), ns * 1.81, nd, 5.5) * 0.76 * nb
                   + starLayer(dir + vec3(0.63, 0.11, 0.77), ns * 2.84, nd, 6.2) * 0.48 * nb;
        col += stars * smoothstep(-0.02, 0.18, dir.y);

        // 极光：沿水平方向蜿蜒的垂直帘幕（飘带状），而不是固定高度的横条
        float wave = fbm(dir * SreParams0.y + vec3(0.0, Time * 0.015, 0.0)) * 0.62 + 0.20;
        float dY = dir.y - wave;
        float curtain = exp(-dY * dY * 22.0);
        // 帘幕内部的竖直丝纹
        float strands = fbm(dir * 5.0 + vec3(0.0, -Time * 0.045, 0.0));
        float aur = curtain * (0.40 + 0.95 * strands);
        aur = aur * aur * SreParams0.x;
        col += mix(SreNebA, SreNebB, clamp(strands * 1.5, 0.0, 1.0)) * aur;

        float aa = 0.0025;
        float mAng = acos(clamp(dot(dir, moonDir), -1.0, 1.0));
        float mR = max(SreParams2.x, 0.001);
        float disc = 1.0 - smoothstep(mR - aa, mR + aa, mAng);
        vec3 side = normalize(cross(moonDir, vec3(0.0, 1.0, 0.0)) + vec3(1e-5));
        vec3 offDir = normalize(moonDir + side * 0.42);
        float offAng = acos(clamp(dot(dir, offDir), -1.0, 1.0));
        float cut = 1.0 - smoothstep(mR * 0.9 - aa, mR * 0.9 + aa, offAng);
        col += SreHaloColor * disc * (1.0 - cut) * SreParams2.y;

        // 下半球：雪原（起伏的雪丘 + 远处山脊剪影 + 被列车灯光染暖）
        if (dir.y < 0.03) {
            float t = clamp(-dir.y, 0.0, 1.0);
            float bump = fbm(dir * SreParams0.z);
            float ridgeN = fbm(vec3(dir.x * 3.0, 7.3, dir.z * 3.0));
            float ridgeH = 0.030 + ridgeN * 0.028;
            float inRidge = 1.0 - smoothstep(ridgeH - 0.005, ridgeH + 0.005, t);
            vec3 snow = mix(SreVoidA, SreNebC, pow(1.0 - t, 4.0)) * (0.65 + 0.7 * bump) * SreParams1.w;
            snow = mix(snow, vec3(0.030, 0.040, 0.060), inRidge * 0.85);
            col = mix(col, snow, 1.0 - smoothstep(-0.01, 0.03, dir.y));
        }
        return col;
    }

    // 江南山水宣纸画卷天空（Iris 兼容路径）
    if (SreMode.x > 4.5 && SreMode.x < 5.5) {
        vec3 moonDir = normalize(SreBandDir);
        float zen = clamp(dir.y * 0.65 + 0.35, 0.0, 1.0);
        vec3 col = mix(SreVoidA, SreVoidB, smoothstep(0.0, 0.85, zen));
        float paperGrain = fbm(dir * 26.0) * 0.022 - 0.011;
        col += paperGrain;

        float drift = Time * 0.006;
        vec3 cloudCoordA = vec3(dir.x * 2.1 + drift, dir.y * 5.2, dir.z * 2.1 - drift * 0.6);
        vec3 cloudCoordB = vec3(dir.x * 4.4 - drift * 0.7, dir.y * 9.5 + 1.4, dir.z * 4.4 + drift * 0.4);
        float cA = fbm(cloudCoordA);
        float cB = fbm(cloudCoordB);
        float skyBand = smoothstep(0.02, 0.38, dir.y) * (1.0 - smoothstep(0.55, 0.94, dir.y));
        float cloudMask = clamp((cA * 0.68 + cB * 0.32 - 0.42) * 2.4 * SreParams0.w, 0.0, 1.0) * skyBand;
        vec3 inkCloud = mix(SreNebA, SreNebB, smoothstep(0.45, 0.76, cB));
        col = mix(col, inkCloud, cloudMask * 0.48);

        float mAng = acos(clamp(dot(dir, moonDir), -1.0, 1.0));
        float mR = max(SreParams2.x, 0.012);
        float moonCore = 1.0 - smoothstep(mR * 0.86, mR * 1.15, mAng);
        float moonHalo = exp(-mAng * 8.5) * SreParams2.y;
        col = mix(col, SreHaloColor, moonCore * 0.72 * (1.0 - cloudMask * 0.45));
        col += SreNebC * moonHalo * 0.22;

        float mistBand = 1.0 - smoothstep(-0.08, 0.24, dir.y);
        return clamp(mix(col, SreVoidA, mistBand * 0.88), 0.0, 1.0);
    }

    // 通用深空银河星场模式
    float bandWidth = SreParams0.x;
    float bandStr = SreParams0.y;
    float nebScale = SreParams0.z;
    float nebStr = SreParams0.w;
    float starScale = SreParams1.x;
    float starDens = SreParams1.y;
    float starBright = SreParams1.z;
    float haloStr = SreParams1.w;

    float zenith = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
    vec3 deepVoid = mix(SreVoidA, SreVoidB, zenith);

    float bandCoord = dot(dir, normalize(SreBandDir));
    float galaxyBand = exp(-bandCoord * bandCoord * bandWidth) * bandStr;
    float neb1 = fbm(dir * nebScale + vec3(Time * 0.008, 0.0, -Time * 0.006));
    float neb2 = fbm(dir * (nebScale * 2.0 + SreParams2.x) + vec3(4.2, -Time * 0.005, 1.9));
    vec3 nebulaCol = SreNebA * (galaxyBand * neb1 * 1.15)
                   + SreNebB * (galaxyBand * pow(neb2, 2.0) * 0.85)
                   + SreNebC * (pow(neb1, 2.2) * 0.42);
    nebulaCol *= nebStr;

    vec3 stars = starLayer(dir, starScale, starDens, 4.5) * 1.00 * starBright
               + starLayer(dir + vec3(0.17, 0.41, 0.29), starScale * 1.81, starDens, 5.5) * 0.76 * starBright
               + starLayer(dir + vec3(0.63, 0.11, 0.77), starScale * 2.84, starDens, 6.2) * 0.48 * starBright;

    float orbitHalo = exp(-abs(dir.y) * 9.5) * haloStr;
    vec3 haloCol = SreHaloColor * orbitHalo;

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
            meteor = vec3(0.82, 0.95, 1.0) * streak * 1.4 * SreMeteorStr;
        }
    }

    return deepVoid + nebulaCol + stars + haloCol + meteor;
}

void main() {
    if (Intensity <= 0.001) {
        discard;
    }

    float frontDepth = texture(DepthSampler, texCoord).r;
    float opaqueDepth = (HasOpaqueDepth != 0) ? texture(OpaqueDepthSampler, texCoord).r : frontDepth;

    // 不透明地形/实体/手持物品位于前景时完全保留原画面，只在天空或透明玻璃后绘制
    if (opaqueDepth < 0.99995) {
        discard;
    }

    vec4 view = InverseProjection * vec4(texCoord * 2.0 - 1.0, 1.0, 1.0);
    vec3 viewDir = view.xyz / max(abs(view.w), 1e-5);
    vec3 worldDir = normalize(mat3(InverseModelView) * viewDir);

    vec3 col = computeSkyboxColor(worldDir) * ColorModulator.rgb;
    // 纯天空像素 100% 覆盖；透过玻璃穹顶/玻璃窗观察时保留约 24% 玻璃反光/着色层
    float glassFactor = (frontDepth >= 0.99995) ? 1.0 : 0.76;
    float alpha = clamp(Intensity, 0.0, 1.0) * glassFactor;
    fragColor = vec4(col, alpha);
}
