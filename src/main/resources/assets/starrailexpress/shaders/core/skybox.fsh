#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
// 贴图一个像素在 UV 空间的步长
uniform vec2 SreTexel;
uniform float Time;
// 锐化强度：找回被放大约 6 倍的插值抹掉的边缘
uniform float SreSharpen;
// 去块低通强度：抹平 texel 边界在屏幕上留下的方块
uniform float SreBlur;
// 大气雾强度：越靠近地平线越浓，天顶最通透
uniform float SreHaze;
// 噪声细节强度：给星云补上贴图分辨率给不了的絮状结构
uniform float SreNebula;
// 亮处扩散的辉光强度
uniform float SreGlow;

in vec2 texCoord;
in vec3 vDir;

out vec4 fragColor;

// 9 采样双三次插值（Catmull-Rom）。
// 贴图被放大约 6 倍后，双线性插值会留下明显的方块状（每个 texel 一个块），
// 换成三次插值后这些台阶被抹平，看起来是平滑的渐变而不是马赛克。
vec3 sampleBicubic(sampler2D tex, vec2 uv, vec2 texSize) {
    vec2 samplePos = uv * texSize;
    vec2 texPos1 = floor(samplePos - 0.5) + 0.5;
    vec2 f = samplePos - texPos1;
    vec2 f2 = f * f;
    vec2 f3 = f2 * f;

    // Catmull-Rom 权重：四个权重之和恒为 1（可手算验证），因此不会改变整体亮度。
    // 之前用的那组 f2-3f+2 / 1-2f2+f3 权重和并不为 1，会把颜色整体放大并产生过冲。
    vec2 w0 = -0.5 * f3 + f2 - 0.5 * f;
    vec2 w1 = 1.5 * f3 - 2.5 * f2 + 1.0;
    vec2 w2 = -1.5 * f3 + 2.0 * f2 + 0.5 * f;
    vec2 w3 = 0.5 * f3 - 0.5 * f2;

    vec2 w12 = w1 + w2;
    vec2 offset12 = w2 / (w1 + w2);

    vec2 p0 = (texPos1 - 1.0) / texSize;
    vec2 p12 = (texPos1 + offset12) / texSize;
    vec2 p3 = (texPos1 + 2.0) / texSize;

    vec3 result = vec3(0.0);
    result += texture(tex, vec2(p0.x, p0.y)).rgb * w0.x * w0.y;
    result += texture(tex, vec2(p12.x, p0.y)).rgb * w12.x * w0.y;
    result += texture(tex, vec2(p3.x, p0.y)).rgb * w3.x * w0.y;
    result += texture(tex, vec2(p0.x, p12.y)).rgb * w0.x * w12.y;
    result += texture(tex, vec2(p12.x, p12.y)).rgb * w12.x * w12.y;
    result += texture(tex, vec2(p3.x, p12.y)).rgb * w3.x * w12.y;
    result += texture(tex, vec2(p0.x, p3.y)).rgb * w0.x * w3.y;
    result += texture(tex, vec2(p12.x, p3.y)).rgb * w12.x * w3.y;
    result += texture(tex, vec2(p3.x, p3.y)).rgb * w3.x * w3.y;
    return result;
}

// 9 采样高斯模糊（权重：中心 4 / 正交 2 / 对角 1）。
// 有效半径约 1.4 个 texel，也就是屏幕上近 10 像素 —— 足以把 texel 边界彻底化开。
vec3 sampleSoftBlur(sampler2D tex, vec2 uv, vec2 texel) {
    vec3 c = texture(tex, uv).rgb * 4.0;
    c += (texture(tex, uv + vec2(texel.x, 0.0)).rgb
        + texture(tex, uv - vec2(texel.x, 0.0)).rgb
        + texture(tex, uv + vec2(0.0, texel.y)).rgb
        + texture(tex, uv - vec2(0.0, texel.y)).rgb) * 2.0;
    c += texture(tex, uv + vec2(texel.x, texel.y)).rgb
        + texture(tex, uv - vec2(texel.x, texel.y)).rgb
        + texture(tex, uv + vec2(texel.x, -texel.y)).rgb
        + texture(tex, uv - vec2(texel.x, -texel.y)).rgb;
    return c / 16.0;
}

float hash31(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

// 连续的三维值噪声：用来给星云加絮状结构。
// 注意不能用「方向 hash 网格」做星点——那在天顶方向会被极度压缩成规则纱窗。
float valueNoise3(vec3 x) {
    vec3 i = floor(x);
    vec3 f = fract(x);
    f = f * f * (3.0 - 2.0 * f);
    float n000 = hash31(i);
    float n100 = hash31(i + vec3(1.0, 0.0, 0.0));
    float n010 = hash31(i + vec3(0.0, 1.0, 0.0));
    float n110 = hash31(i + vec3(1.0, 1.0, 0.0));
    float n001 = hash31(i + vec3(0.0, 0.0, 1.0));
    float n101 = hash31(i + vec3(1.0, 0.0, 1.0));
    float n011 = hash31(i + vec3(0.0, 1.0, 1.0));
    float n111 = hash31(i + vec3(1.0, 1.0, 1.0));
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

void main() {
    vec2 texSize = 1.0 / SreTexel;

    // 屏幕上一个像素覆盖多少贴图 texel。equirect 在天顶与赤道方向是欠采样的
    // （一个屏幕像素盖住好几个 texel），那里做三次插值只会把闪烁放大。
    vec2 px = vec2(dFdx(texCoord.x), dFdy(texCoord.y));
    float footprint = max(abs(px.x) * texSize.x, abs(px.y) * texSize.y);
    // 细节层在欠采样区逐步淡出
    float detail = clamp(1.0 - (footprint - 0.35) / 0.5, 0.0, 1.0);

    vec3 col;
    if (footprint > 0.75) {
        // 欠采样区（天顶/赤道）：线性即可，三次插值只会把闪烁放大
        col = texture(Sampler0, texCoord).rgb;
    } else if (SreBlur >= 0.999) {
        // 纯低通模式：只求平滑，不要锐度
        col = sampleSoftBlur(Sampler0, texCoord, SreTexel);
    } else {
        // 1) 三次插值基础 + 高频增强。
        // 高频增强用「bicubic 与线性采样的差」；这里不能用邻域 unsharp mask ——
        // 它的采样半径是 1 个 texel，而贴图被放大了 6 倍，
        // 那样等于把每个 texel 的边界都勾出来，屏幕上就成了方格。
        vec3 sharp = sampleBicubic(Sampler0, texCoord, texSize);
        if (SreSharpen > 0.001 && detail > 0.001) {
            vec3 lin = texture(Sampler0, texCoord).rgb;
            sharp += (sharp - lin) * SreSharpen * detail;
        }
        sharp = max(sharp, vec3(0.0));
        // 2) 去块低通：把 texel 边界在屏幕上留下的硬边抹平
        vec3 soft = sampleSoftBlur(Sampler0, texCoord, SreTexel);
        col = mix(sharp, soft, SreBlur);
    }
    col = max(col, vec3(0.0));

    // 3) 噪声细节层：给星云补上贴图分辨率给不了的絮状结构。
    // 用连续 fbm 而不是星点网格，所以不会出现网格状条纹。
    if (SreNebula > 0.001) {
        vec3 dir = normalize(vDir);
        float n1 = fbm(dir * 5.5 + vec3(Time * 0.006, 0.0, Time * 0.004));
        float n2 = fbm(dir * 13.0 - vec3(0.0, Time * 0.005, 0.0));
        float grain = (n1 - 0.5) * 0.75 + (n2 - 0.5) * 0.25;
        // 只提亮暗部、压住高光，避免把星云糊成一片
        float lum = dot(col, vec3(0.299, 0.587, 0.114));
        float weight = 1.0 - smoothstep(0.25, 0.85, lum);
        col += grain * SreNebula * weight * vec3(0.86, 0.92, 1.0);
    }

    // 3) 辉光：亮处向四周扩散，让星点与星云有通透感和体积感
    if (SreGlow > 0.001) {
        vec3 halo = texture(Sampler0, texCoord + vec2(SreTexel.x * 4.0, 0.0)).rgb
                  + texture(Sampler0, texCoord - vec2(SreTexel.x * 4.0, 0.0)).rgb
                  + texture(Sampler0, texCoord + vec2(0.0, SreTexel.y * 4.0)).rgb
                  + texture(Sampler0, texCoord - vec2(0.0, SreTexel.y * 4.0)).rgb;
        halo *= 0.25;
        float lum = dot(halo, vec3(0.299, 0.587, 0.114));
        col += max(halo - lum * 0.75, vec3(0.0)) * SreGlow;
    }

    // 4) 大气雾：越靠近地平线越浓、天顶最通透。
    // 既给天空做出纵深，也顺手把地平线附近最糊的那一圈盖住。
    if (SreHaze > 0.001) {
        vec3 hazeDir = normalize(vDir);
        float h = 1.0 - abs(hazeDir.y);
        float amount = pow(h, 2.5) * SreHaze;
        col = mix(col, vec3(0.055, 0.075, 0.13), amount);
    }

    // 天空盒按不透明处理：即使贴图带透明通道也强制 alpha=1，避免露出清屏色。
    fragColor = vec4(col * ColorModulator.rgb, 1.0);
}
