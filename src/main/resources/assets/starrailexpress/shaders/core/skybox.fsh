#version 150

uniform sampler2D Sampler0;
uniform vec4 ColorModulator;
// 贴图一个像素在 UV 空间的步长
uniform vec2 SreTexel;
uniform float Time;
// 锐化强度：找回被放大约 6 倍的插值抹掉的边缘
uniform float SreSharpen;
// 程序化星点强度（与贴图分辨率无关的清晰细节）
uniform float SreStars;
// 亮处扩散的辉光强度
uniform float SreGlow;

in vec2 texCoord;
in vec3 vDir;

out vec4 fragColor;

float hash31(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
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
    vec3 col = texture(Sampler0, texCoord).rgb;

    // 1) 锐化：贴图被放大约 6 倍，插值把边缘抹平了，用 unsharp mask 找回一部分
    if (SreSharpen > 0.001) {
        vec3 blur = texture(Sampler0, texCoord + vec2(SreTexel.x, 0.0)).rgb
                  + texture(Sampler0, texCoord - vec2(SreTexel.x, 0.0)).rgb
                  + texture(Sampler0, texCoord + vec2(0.0, SreTexel.y)).rgb
                  + texture(Sampler0, texCoord - vec2(0.0, SreTexel.y)).rgb;
        col += (col - blur * 0.25) * SreSharpen;
    }
    col = max(col, vec3(0.0));

    // 2) 程序化星点：分辨率无关的清晰细节，压住贴图的糊
    if (SreStars > 0.001) {
        vec3 dir = normalize(vDir);
        vec3 stars = vec3(0.0);
        stars += starLayer(dir, 58.0, 0.93, 4.5) * 1.15;
        stars += starLayer(dir + vec3(0.17, 0.41, 0.29), 105.0, 0.90, 5.5) * 0.85;
        stars += starLayer(dir + vec3(0.63, 0.11, 0.77), 165.0, 0.88, 6.2) * 0.55;
        col += stars * SreStars;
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

    // 天空盒按不透明处理：即使贴图带透明通道也强制 alpha=1，避免露出清屏色。
    fragColor = vec4(col * ColorModulator.rgb, 1.0);
}
