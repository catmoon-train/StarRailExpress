#version 150

// GLSL ES 3.00（#version 150）没有内置的 PI 常量，必须自己定义
#define SRE_PI 3.1415926535897932

uniform float Time;
uniform float Intensity;
uniform vec4 ColorModulator;

// ── 可调参数 ──
// 主城与地图天空盒共用同一套算法，只是这些参数不同：
// 主城用下面的默认值，地图天空盒由 Java 侧按类型写入。
uniform vec3 SreVoidA;      // 深空底色（地平线方向）
uniform vec3 SreVoidB;      // 深空底色（天顶方向）
uniform vec3 SreNebA;       // 星云主色
uniform vec3 SreNebB;       // 星云辅色
uniform vec3 SreNebC;       // 星云第三色
uniform vec3 SreHaloColor;  // 赤道光晕色
uniform vec3 SreBandDir;    // 银河带方向
uniform vec4 SreParams0;    // x=银河带宽度 y=银河带强度 z=星云噪声频率 w=星云强度
uniform vec4 SreParams1;    // x=星点频率 y=星点密度 z=星点亮度 w=光晕强度
// 常规模式：x=第二层星云噪声的额外频率偏移（主城取 0，即保持原样）
// 黑洞模式：x=盘内半径 y=盘外半径 z=引力透镜强度 w=光子环强度
uniform vec4 SreParams2;
uniform float SreMeteorStr; // 流星强度
// 太极图案：x=启用(0/1) y=缩放 z=旋转(弧度) w=边缘柔化
uniform vec4 SreTaiji;
// x=模式，青溪红日（6）使用 y=日照、z=晚霞。
uniform vec4 SreMode;

#moj_import <sre_qingxi_sky.glsl>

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

// 吸积盘采样：判断某条视线是否穿过「以黑洞为中心、法线为 diskN」的吸积盘，
// 穿过则返回该处的辐射颜色（温度渐变 + 多普勒增亮 + 螺旋纹理 + 厚度衰减）。
// 全部解析计算，不做任何光线步进。
vec3 diskSample(vec3 ray, vec3 center, vec3 diskN, vec3 basisX, vec3 basisY,
                float rIn, float rOut, float brightness, float texAmount, float time) {
    float dn = dot(ray, diskN);
    if (abs(dn) < 0.03) {
        return vec3(0.0);
    }
    float t = dot(center, diskN) / dn;
    if (t <= 0.0) {
        return vec3(0.0);
    }
    vec3 q = t * ray - center;
    float r = length(q);
    if (r < rIn || r > rOut) {
        return vec3(0.0);
    }
    float s = (r - rIn) / max(rOut - rIn, 1e-4);

    // 螺旋 + 径向内落（物质不断坠向视界），形成流动的涡流
    float ang = atan(dot(q, basisY), dot(q, basisX)) + s * 5.0 + time * 0.30;
    float tex = fbm(vec3(cos(ang) * 2.2, sin(ang) * 2.2, s * 3.5 - time * 0.05));
    // 更细的一层丝缕
    float tex2 = fbm(vec3(cos(ang * 1.7) * 5.0, sin(ang * 1.7) * 5.0, s * 8.0 - time * 0.09));
    tex = tex * 0.62 + tex2 * 0.38;

    // 温度：内侧蓝白（温度高），外侧橙红
    vec3 c = mix(SreNebA, SreNebB, pow(s, 0.65));

    // 多普勒：朝着观察者一侧的吸积物质被 blueshift，显著更亮
    vec3 vel = cross(diskN, q / max(r, 1e-4));
    float dop = clamp(dot(vel, ray), -1.0, 1.0);
    float b = brightness * (1.0 + 0.6 * dop);

    // 视线越平行于盘，穿过吸积盘的路径越长 → 越亮
    b *= clamp(0.45 / abs(dn), 0.0, 2.2);

    // 螺旋纹理
    b *= mix(1.0, 0.45 + 0.95 * tex, texAmount);
    // 软压缩高光：别把丝状细节烧成一片纯白
    b = b / (1.0 + 0.28 * b);
    return c * b;
}

void main() {
    if (Intensity <= 0.001) {
        discard;
    }
    vec3 dir = normalize(vDir);
    if (SreMode.x > 5.5 && SreMode.x < 6.5) {
        fragColor = vec4(qxRsSky(dir) * ColorModulator.rgb, clamp(Intensity, 0.0, 1.0) * vColor.a);
        return;
    }

    // 太极图案：把经典的太极图按等距柱状投影卷到球面上。
    // 纯解析式计算，不采样任何贴图，所以放大后也不会有像素感。
    // 注意：必须用独立的 mode 判定（4 = 太极），不能用 SreTaiji.x 当开关 ——
    // 黑洞 / 东方快车模式会复用 taiji 这个数值做别的用途。
    if (SreMode.x > 3.5 && SreMode.x < 4.5) {
        float ang = atan(dir.z, dir.x) + SreTaiji.z;
        // u 覆盖水平 360°、v 覆盖垂直 180°，两者每单位都是 180°，比例正好 1:1
        float u = ang / SRE_PI;
        float v = asin(clamp(dir.y, -1.0, 1.0)) / (SRE_PI * 0.5);
        vec2 p = vec2(u, v) / max(SreTaiji.y, 0.05);
        float r = length(p);
        float aa = max(fwidth(r), 0.002) * (1.0 + SreTaiji.w * 40.0);

        // 大圆内按 S 曲线分黑白：上半偏左、下半偏右为白
        float white = ((p.y > 0.0) != (p.x > 0.0)) ? 1.0 : 0.0;
        // 右上小圆挖黑、左下小圆补白
        float d1 = length(p - vec2(0.5, 0.0));
        float d2 = length(p - vec2(-0.5, 0.0));
        white = mix(white, 0.0, 1.0 - smoothstep(0.5 - aa, 0.5 + aa, d1));
        white = mix(white, 1.0, 1.0 - smoothstep(0.5 - aa, 0.5 + aa, d2));
        // 大圆边缘柔化
        float inCircle = 1.0 - smoothstep(1.0 - aa, 1.0 + aa, r);

        vec3 c = mix(SreVoidA, SreVoidB, white);
        c = mix(SreVoidA, c, inCircle);
        fragColor = vec4(c * ColorModulator.rgb, 1.0);
        return;
    }

    // 云隙光：低角度的光源照亮云层，云缝里露出星空。
    // 参数复用：SreBandDir = 光源方向，SreParams0 = (光晕锐度, 光晕强度, 云频率, 云量)，
    // SreNebA = 云的暗色，SreNebB = 云被照亮的颜色，SreHaloColor = 暖光晕色。
    if (SreMode.x > 0.5 && SreMode.x < 1.5) {
        float drift = Time * 0.008;
        vec3 sunDir = normalize(SreBandDir);
        float sun = max(dot(dir, sunDir), 0.0);
        float halo = pow(sun, max(SreParams0.x, 0.5)) * SreParams0.y;

        // 两层 fbm 叠出云层
        float c1 = fbm(dir * SreParams0.z + vec3(drift, 0.0, drift * 0.7));
        float c2 = fbm(dir * (SreParams0.z * 2.3) - vec3(0.0, drift * 0.9, 0.0));
        float cloud = clamp((c1 * 0.78 + c2 * 0.32 - 0.30) * 2.8 * SreParams0.w, 0.0, 1.0);
        // 靠近光源的地方云被照薄
        cloud *= 1.0 - clamp(halo * 1.5, 0.0, 0.88);

        // 星空只在云缝里露出来
        float clear = 1.0 - cloud;
        vec3 stars = vec3(0.0);
        stars += starLayer(dir, SreParams1.x, SreParams1.y, 4.5) * 1.0 * SreParams1.z;
        stars += starLayer(dir + vec3(0.17, 0.41, 0.29), SreParams1.x * 1.81, SreParams1.y, 5.5) * 0.76 * SreParams1.z;

        float zen = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
        vec3 col = mix(SreVoidA, SreVoidB, zen) + stars * clear;

        // 云：被光源照到的那部分染成暖色
        vec3 cloudCol = mix(SreNebA, SreNebB, clamp(halo * 1.7, 0.0, 1.0));
        col = mix(col, cloudCol, cloud);

        // 光源本体与外圈光晕
        col += SreNebB * pow(sun, 90.0) * 1.8;
        col += SreHaloColor * halo * 0.55;
        fragColor = vec4(col * ColorModulator.rgb, 1.0);
        return;
    }

    // 黑洞：吸积盘 + 光子环 + 引力透镜。
    // 参数按模式重新解释：
    //   SreParams0 = (视界角半径, 吸积盘倾角, 盘内半径, 盘外半径)
    //   SreParams1 = (背景星点频率, 盘亮度, 盘纹理强度, -)
    //   SreParams2 = (-, -, 引力透镜强度, 光子环强度)
    //   SreNebA = 盘内侧色（高温蓝白）  SreNebB = 盘外侧色（橙红）
    //   SreNebC = 爱因斯坦环色          SreHaloColor = 光子环色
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

        // 吸积盘法线：相对 D 倾斜 tilt 角（tilt 越大越接近侧视，盘变成横带）
        vec3 upv = abs(D.y) < 0.92 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0);
        vec3 bx = normalize(cross(upv, D));
        vec3 by = cross(D, bx);
        vec3 N = normalize(D * cos(tilt) + by * sin(tilt));

        // 背景深空 + 星云 + 星点；靠近黑洞时背景被透镜压缩并增亮
        float zen = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
        vec3 col = mix(SreVoidA, SreVoidB, zen);
        // 背景星云：黑洞周围不该是一片死黑
        float neb1 = fbm(dir * 2.6 + vec3(Time * 0.008, 0.0, -Time * 0.006));
        float neb2 = fbm(dir * 6.2 + vec3(4.2, -Time * 0.005, 1.9));
        col += SreNebC * (neb1 * neb1 * 0.85 + pow(neb2, 3.0) * 0.45);
        float bend = clamp(1.0 - theta / (rh * 7.0), 0.0, 1.0);
        vec3 lensed = normalize(mix(dir, D, bend * bend * 0.6));
        vec3 stars = starLayer(lensed, starScale, 0.93, 4.5)
                   + starLayer(lensed + vec3(0.17, 0.41, 0.29), starScale * 1.81, 0.93, 5.5) * 0.76;
        col += stars * (1.0 + bend * 1.8);

        // 吸积盘：一条直接视线，另一条是被引力弯折到视界另一侧的视线
        vec3 dirP = 2.0 * cosT * D - dir;
        vec3 disk = diskSample(dir, D, N, bx, by, rIn, rOut, diskStr, diskTex, Time);
        vec3 diskL = diskSample(dirP, D, N, bx, by, rIn, rOut, diskStr, diskTex, Time);

        if (theta < rh) {
            // 视界内部：纯粹的黑，一点光都不漏
            col = vec3(0.0);
        } else {
            col += disk;
            // 被引力弯折到视界另一侧的盘弧：远处被压缩到视界附近的一圈，
            // 不加限制的话它会变成「第二片独立的盘」
            float arcX = (theta - rh * 1.35) / (rh * 0.85);
            float arcMask = exp(-arcX * arcX);
            col += diskL * 1.35 * arcMask;
            // 爱因斯坦环：视界外一圈被压缩增亮的天空
            // 注意：这里必须用 x*x 而不是 pow(x, 2.0) —— pow 的底数为负时是 GLSL 未定义行为
            float erX = (theta - rh * 1.25) / (rh * 0.55);
            float er = exp(-erX * erX);
            col += SreHaloColor * er * lensStr * 0.6;
            // 光子环：紧贴视界边缘的极亮细环
            float prX = (theta - rh * 1.03) / (rh * 0.075);
            float pr = exp(-prX * prX);
            col += SreHaloColor * pr * ringStr * 3.0;
        }
        fragColor = vec4(col * ColorModulator.rgb, 1.0);
        return;
    }

    // 东方快车夜雪：雪原 + 极光 + 弯月 + 地平线上远处列车/车站的暖光。
    // 参数按模式解释：
    //   SreParams0 = (极光强度, 极光帘幕频率, 雪原起伏频率, 地平线暖光强度)
    //   SreParams1 = (星点频率, 星点密度, 星点亮度, 雪原亮度)
    //   SreParams2 = (月亮角半径, 月亮亮度, -, -)
    //   SreVoidA/B = 地平线色 / 天顶色   SreNebA/B = 极光两色
    //   SreNebC = 列车暖光色              SreHaloColor = 月亮色
    if (SreMode.x > 2.5 && SreMode.x < 3.5) {
        vec3 moonDir = normalize(SreBandDir);
        float zen = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
        float horizon = 1.0 - abs(dir.y);

        // 夜空底色：地平线方向偏冷，天顶是深蓝
        vec3 col = mix(SreVoidA, SreVoidB, zen);
        // 远处列车 / 车站的暖光：宽而柔的过渡（指数太高会在地平线留下一条硬边横带）
        col += SreNebC * pow(horizon, 3.0) * SreParams0.w;

        // 星空（地平线以下看不见）
        float ns = SreParams1.x;
        float nd = SreParams1.y;
        float nb = SreParams1.z;
        vec3 stars = starLayer(dir, ns, nd, 4.5) * 1.0 * nb
                   + starLayer(dir + vec3(0.17, 0.41, 0.29), ns * 1.81, nd, 5.5) * 0.76 * nb
                   + starLayer(dir + vec3(0.63, 0.11, 0.77), ns * 2.84, nd, 6.2) * 0.48 * nb;
        col += stars * smoothstep(-0.02, 0.18, dir.y);

        // 极光：沿水平方向蜿蜒的垂直帘幕（飘带状），而不是固定高度的横条
        // 注意：噪声输入必须用连续的 dir，不能用 atan(dir.z, dir.x) ——
        // atan 在 ±π（正后方）处跳变，噪声函数对这个跳变不连续，
        // 会在天球上拼出一条竖直接缝。
        float wave = fbm(dir * SreParams0.y + vec3(0.0, Time * 0.015, 0.0)) * 0.62 + 0.20;
        float dY = dir.y - wave;
        float curtain = exp(-dY * dY * 22.0);
        // 帘幕内部的竖直丝纹
        float strands = fbm(dir * 5.0 + vec3(0.0, -Time * 0.045, 0.0));
        float aur = curtain * (0.40 + 0.95 * strands);
        aur = aur * aur * SreParams0.x;
        col += mix(SreNebA, SreNebB, clamp(strands * 1.5, 0.0, 1.0)) * aur;

        // 弯月：一个圆减去一个偏移的圆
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
            vec3 snow = mix(SreVoidA, SreNebC * 0.55, pow(1.0 - t, 2.4)) * (0.65 + 0.7 * bump);
            snow *= SreParams1.w;
            snow = mix(snow, vec3(0.030, 0.040, 0.060), inRidge * 0.85);
            // 注意：smoothstep 的 edge0 必须小于 edge1，否则是 GLSL 未定义行为
            col = mix(col, snow, 1.0 - smoothstep(-0.01, 0.03, dir.y));
        }
        fragColor = vec4(col * ColorModulator.rgb, 1.0);
        return;
    }

    // 江南山水宣纸画卷天空：熟宣渐变、双层水墨皴染流云、朦胧孤月与地平线烟雨留白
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
        col = mix(col, SreVoidA, mistBand * 0.88);
        fragColor = vec4(clamp(col, 0.0, 1.0) * ColorModulator.rgb, clamp(Intensity, 0.0, 1.0) * vColor.a);
        return;
    }

    // 深邃午夜宇宙底色（上天顶到下深空全包裹，彻底消除地平线断层）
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

    // 斜贯天幕的星穹银河带与银蓝星云尘埃
    float bandCoord = dot(dir, normalize(SreBandDir));
    float galaxyBand = exp(-bandCoord * bandCoord * bandWidth) * bandStr;
    float neb1 = fbm(dir * nebScale + vec3(Time * 0.008, 0.0, -Time * 0.006));
    float neb2 = fbm(dir * (nebScale * 2.0 + SreParams2.x) + vec3(4.2, -Time * 0.005, 1.9));
    vec3 nebulaCol = SreNebA * (galaxyBand * neb1 * 1.15)
                   + SreNebB * (galaxyBand * pow(neb2, 2.0) * 0.85)
                   + SreNebC * (pow(neb1, 2.2) * 0.42);
    nebulaCol *= nebStr;

    // 三层不同尺度的闪耀恒星群
    vec3 stars = vec3(0.0);
    stars += starLayer(dir, starScale, starDens, 4.5) * 1.00 * starBright;
    stars += starLayer(dir + vec3(0.17, 0.41, 0.29), starScale * 1.81, starDens, 5.5) * 0.76 * starBright;
    stars += starLayer(dir + vec3(0.63, 0.11, 0.77), starScale * 2.84, starDens, 6.2) * 0.48 * starBright;

    // 轨道赤道微光晕
    float orbitHalo = exp(-abs(dir.y) * 9.5) * haloStr;
    vec3 haloCol = SreHaloColor * orbitHalo;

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
            meteor = vec3(0.82, 0.95, 1.0) * streak * 1.4 * SreMeteorStr;
        }
    }

    vec3 finalCol = deepVoid + nebulaCol + stars + haloCol + meteor;
    float alpha = clamp(Intensity, 0.0, 1.0) * vColor.a;
    fragColor = vec4(finalCol, alpha) * ColorModulator;
}
