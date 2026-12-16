// 青溪红日：原版和 Iris 共用 Time（秒）、SreMode.y（日照）与 SreMode.z（晚霞）。
const vec3 sunAxis = vec3(0.299844, 0.241922, -0.922806);

// 使用独立前缀，避免与 Iris 注入的函数重名。
float qxRsHash(vec2 p) {
    vec3 h = fract(p.xyx * vec3(0.1031, 0.1030, 0.0973));
    h += dot(h, h.yzx + 33.33);
    return fract((h.x + h.y) * h.z);
}

float qxRsNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(qxRsHash(i), qxRsHash(i + vec2(1, 0)), f.x),
               mix(qxRsHash(i + vec2(0, 1)), qxRsHash(i + 1.0), f.x), f.y);
}

const float qxRsTau = 6.28318530718;

// 腕部带动外侧飞羽，随后转为平缓滑翔。
float qxRsBird(vec2 p, float span, float seed, float aa) {
    if (abs(p.x) > 1.25 * span + aa || abs(p.y) > 1.2 * span + aa) return 0.0;
    float beat = qxRsTau * fract(Time * ((4150.0 + floor(seed * 89.0)) / 3600.0)) + seed;
    float glide = smoothstep(-0.45, 0.52, sin(qxRsTau * Time / 7.5 + seed * 0.74));
    float bank = 0.15 * sin(qxRsTau * Time / 10.0 + seed);
    p /= span;
    aa /= span;
    float side = sign(p.x);
    float wrist = mix(0.13 + 0.36 * sin(beat), 0.25, glide);
    float tip = mix(0.06 + 0.62 * sin(beat - 0.78), 0.18, glide);
    float reach = 1.0 - 0.32 * tip * tip + side * (0.08 + bank * 0.42);
    float u = min(abs(p.x) / reach, 1.0);
    float arch = u * (tip + (4.0 * wrist - 2.0 * tip) * (1.0 - u));
    float width = (0.106 + 0.036 * smoothstep(0.0, 0.35, u)) * (1.0 - u * u);
    float wing = max(abs(p.y - bank * p.x - arch) - width, abs(p.x) - reach);
    float body = length((p + vec2(0.0, 0.044)) * vec2(0.65, 1.0)) - 0.113;
    return 1.0 - smoothstep(-aa, aa, min(wing, body));
}

// 在每条环形航线上选取最近的鸟群，将分段边界放在鸟群之间。
// 所有飞行动画均能在一小时内完成整数个周期。
float qxRsFlight(vec2 angle, float farGroup, float aa) {
    float count = 4.0 - farGroup;
    float turns = mix(24.0, -16.0, farGroup);
    float cell = count * (angle.x / qxRsTau - turns * (Time / 3600.0)) + mix(0.08, -0.31, farGroup);
    float index = floor(cell + 0.5);
    float dx = (cell - index) * (qxRsTau / count);
    if (abs(dx) > 0.39) return 0.0;
    float seed = mod(index, count) + 4.0 * farGroup;
    float drift = qxRsTau * Time / 40.0 + seed * 2.31;
    float height = 0.292 + 0.070 * farGroup + 0.041 * sin(drift) + 0.019 * cos(2.0 * drift + seed);
    if (abs(angle.y - height) > 0.14) return 0.0;
    float flock = 0.0;
    for (int j = 0; j < 4; ++j) {
        if (j == 3 && mod(seed, 3.0) > 0.5) break;
        float id = float(j);
        float phase = 1.83 * id + 0.81 * seed;
        float span = (0.028 - 0.0044 * id) * (1.0 - 0.44 * farGroup);
        float along = 0.131 - 0.104 * id - 0.009 * id * id + 0.024 * sin(drift + phase);
        float rise = (j == 1 ? 0.053 : -0.013 * id) + 0.014 * sin(phase + drift * 3.0)
                   + 0.004 * sin(qxRsTau * Time / 3.6 + phase);
        vec2 p = vec2(dx * (1.0 - 2.0 * farGroup) - along, angle.y - height - rise);
        flock = max(flock, (0.93 - 0.08 * id - 0.23 * farGroup) * qxRsBird(p, span, phase, aa));
    }
    return flock;
}

// 朝北画卷的非对称山势，坐标以弧度表示。
float qxRsPeak(float az, float summit, float left, float right) {
    float d = az - summit;
    float t = max(0.0, 1.0 - abs(d) / (d < 0.0 ? left : right));
    return t * (0.68 + 0.32 * t);
}

float qxRsRange(float a, int layer) {
    if (layer == 0) return 0.183 + max(max(0.31 * qxRsPeak(a, -0.34, 0.49, 0.37),
                                         0.236 * qxRsPeak(a, -0.22, 0.22, 0.38)),
                                     max(0.318 * qxRsPeak(a, 0.75, 0.29, 0.51),
                                         0.252 * qxRsPeak(a, 0.91, 0.28, 0.39)));
    if (layer == 1) return 0.139 + max(max(0.25 * qxRsPeak(a, -0.79, 0.44, 0.53),
                                         0.292 * qxRsPeak(a, -0.43, 0.32, 0.28)),
                                     max(0.217 * qxRsPeak(a, 0.64, 0.26, 0.32),
                                         0.113 * qxRsPeak(a, 0.10, 0.25, 0.29)));
    if (layer == 2) return 0.091 + max(max(0.286 * qxRsPeak(a, -0.93, 0.42, 0.55),
                                         0.193 * qxRsPeak(a, -0.63, 0.18, 0.48)),
                                     max(0.134 * qxRsPeak(a, 0.29, 0.47, 0.23),
                                         0.196 * qxRsPeak(a, 0.87, 0.32, 0.46)));
    if (layer == 3) return 0.048 + max(max(0.224 * qxRsPeak(a, -0.76, 0.59, 0.38),
                                         0.145 * qxRsPeak(a, 0.13, 0.41, 0.46)),
                                     max(0.164 * qxRsPeak(a, 0.48, 0.22, 0.20),
                                         0.281 * qxRsPeak(a, 1.03, 0.55, 0.36)));
    return 0.006 + max(max(0.248 * qxRsPeak(a, -1.02, 0.34, 0.53),
                           0.143 * qxRsPeak(a, -0.13, 0.24, 0.42)),
                       max(0.118 * qxRsPeak(a, 0.39, 0.29, 0.24),
                           0.213 * qxRsPeak(a, 0.89, 0.31, 0.56)));
}

// 横向断笔，每个网格中的笔触间距独立。
float qxRsDash(vec2 p, float width) {
    p.x += qxRsHash(vec2(floor(p.y), 17.0));
    vec2 cell = floor(p);
    float seed = qxRsHash(cell);
    vec2 v = abs(fract(p) - vec2(0.5, 0.22 + 0.56 * seed));
    float end = 0.09 + 0.38 * qxRsHash(cell + 71.0);
    return (1.0 - smoothstep(end - 0.045, end, v.x)) *
           (1.0 - smoothstep(0.02, width, v.y)) * smoothstep(0.28, 0.55, seed);
}

vec3 qxRsScroll(vec3 ray, float aa, vec3 paper, vec3 ink, float day) {
    float el = asin(clamp(ray.y, -1.0, 1.0));
    if (el > 0.91 || el < -0.15) return paper;
    float az = atan(ray.x, -ray.z);
    vec2 angle = vec2(az, el);
    vec2 compass = normalize(ray.xz);
    // 北方为负 Z 轴，以球面弦长绘制角半径约六度的日轮。
    vec3 axis = sunAxis;
    float disc = 1.0 - smoothstep(0.104672 - aa, 0.104672 + aa, length(ray - axis));
    vec3 pigment = mix(vec3(0.95, 0.925, 0.817), vec3(0.665, 0.249, 0.238), day);
    // 暖色留在山脊之后，近山保留冷墨。
    float glow = exp(-2.8 * length(ray - axis));
    float band = exp(-5.4 * abs(el - 0.18));
    float silk = qxRsNoise(vec2(compass.x * 4.0 + compass.y, el * 36.0));
    float warmth = day * (0.62 + 0.35 * SreMode.z);
    vec3 dusk = mix(vec3(0.77, 0.62, 0.65), vec3(1.0, 0.62, 0.39), band);
    dusk = mix(dusk, vec3(1.0, 0.865, 0.56), smoothstep(0.28, 0.84, glow));
    vec3 sky = mix(paper, dusk, warmth * (0.30 + 0.46 * band + 0.24 * glow + 0.15 * (silk - 0.5)));
    sky += vec3(0.09, 0.038, 0.01) * glow * day;
    pigment = mix(pigment, vec3(0.98, 0.255, 0.108), day * (0.56 + 0.38 * SreMode.z));
    vec3 scroll = mix(sky, pigment, disc);

    if (el < 0.53) {
        float grain = qxRsHash(floor(angle * 980.0)) - 0.5;
        float strokes = qxRsDash(angle * vec2(5.5, 128.0), 0.19);
        float edge = smoothstep(0.94, 1.37, abs(az));
        float cloud = qxRsNoise(vec2(compass.x * 5.0 + compass.y * 3.0, el * 43.0));
        // 扭曲环形坐标，使斜向干笔在接缝处保持连续。
        // 多层山色共用笔锋纹理，近景加重起伏。
        float fold = qxRsNoise(compass * 17.0 + el * 8.0);
        // 改变各处山石的笔触方向，打散墨迹末端。
        float slant = (fold - 0.5) * 0.064 + 0.009 * (cloud - 0.5);
        vec2 brush = compass + vec2(-compass.y, compass.x) * slant;
        float rockFace = qxRsNoise(brush * 42.0 + compass * (el * 13.0));
        float bristle = qxRsNoise(brush * 186.0 + compass * (el * 29.0));
        float dry = smoothstep(0.48, 0.80, bristle + 0.24 * grain) * smoothstep(0.27, 0.76, rockFace);
        for (int i = 0; i < 5; ++i) {
            float k = float(i);
            float foot = 0.126 - 0.047 * k + 0.019 * (cloud - 0.5) + 0.010 * sin(az * 8.0 + k * 4.2);
            if (el < foot - 0.044 || el > 0.53 - k * 0.048) continue;
            vec2 offset = vec2(27.1, 13.7) * k;
            float ridge = qxRsRange(az, i);
            if (edge > 0.0) {
                float mass = qxRsNoise(compass * (3.4 + 0.76 * k) + offset);
                ridge = mix(ridge, 0.19 - 0.047 * k + (0.33 - k * 0.017) * mass * mass, edge);
            }
            // 用三种尺度打散山肩，不随海拔变化。
            float spur = qxRsNoise(compass * (18.2 + k * 1.31) + offset);
            ridge += 0.081 * (spur - 0.5) + 0.043 * (qxRsNoise(compass * 56.0 - offset) - 0.5)
                   + 0.020 * (qxRsNoise(compass * 177.0 + offset) - 0.5) + 0.005 * grain;
            ridge -= 0.8 * max(0.0, ridge - (0.497 - k * 0.048));
            float cover = 1.0 - smoothstep(ridge - aa, ridge + aa, el);
            float down = clamp((ridge - el) / max(0.035, ridge - foot), 0.0, 1.0);
            float wash = down + 0.15 * (fold - 0.5) + 0.09 * grain;
            float density = (0.122 + k * 0.129) * (1.0 - 0.65 * smoothstep(0.27, 1.02, wash));
            density *= 0.95 + (0.12 + 0.052 * k) * (rockFace - 0.5) + 0.093 * grain;
            density *= 1.0 - (0.045 + 0.060 * k) * dry * smoothstep(0.02, 0.29, down);
            float mist = 1.0 - smoothstep(0.0, 0.044, abs(el - foot));
            vec3 haze = mix(paper, sky, 0.89 - 0.13 * k);
            scroll = mix(scroll, mix(haze, ink, density), cover * smoothstep(foot - 0.012, foot + 0.016, el));
            scroll = mix(scroll, haze, mist * (0.21 + 0.26 * cloud + 0.55 * strokes) * (1.0 - disc));
        }
    }
    if (el > 0.09) {
        float birds = max(qxRsFlight(angle, 0.0, aa), qxRsFlight(angle, 1.0, aa));
        scroll = mix(scroll, ink, birds);
    }
    return mix(scroll, paper, max(smoothstep(0.39, 0.91, el), 1.0 - smoothstep(-0.15, -0.06, el)));
}

vec3 qxRsSky(vec3 ray) {
    float aa = max(0.00015, 0.72 * max(length(dFdx(ray)), length(dFdy(ray))));
    float day = max(smoothstep(0.0, 0.42, SreMode.y), SreMode.z);
    vec3 paper = mix(vec3(0.392, 0.409, 0.445), vec3(0.940, 0.925, 0.890), day);
    vec3 ink = mix(vec3(0.035, 0.038, 0.051), vec3(0.085, 0.084, 0.090), day);
    vec3 color = qxRsScroll(ray, aa, paper, ink, day);
    vec2 pixel = gl_FragCoord.xy;
    float fiber = 0.020 * (qxRsHash(pixel) - 0.5) + 0.012 * (qxRsNoise(pixel * vec2(0.17, 0.43)) - 0.5);
    return clamp(color + fiber * (0.5 + day * 0.5), 0.0, 1.0);
}
