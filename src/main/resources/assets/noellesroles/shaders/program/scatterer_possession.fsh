#version 150

uniform sampler2D DiffuseSampler;
uniform vec2 OutSize;
uniform float Darkness;
uniform float Approach;
uniform float Blink;
uniform float Stage;
uniform float Intensity;
in vec2 texCoord;
out vec4 fragColor;

float hash1(float n) { return fract(sin(n * 127.1) * 43758.5453123); }

vec3 eye(vec2 p) {
    vec2 vp = floor(p * 26.0) / 26.0;
    float a = length(vec2(vp.x, vp.y * 1.15));
    float opening = (1.0 - pow(clamp(abs(vp.x), 0.0, 1.0), 1.55)) * Blink;
    float lid = max(abs(vp.x) - 1.0, abs(vp.y) - opening);
    float shape = 1.0 - step(0.01, lid);
    vec3 glow = vec3(0.56, 0.024, 0.075) * exp(-4.0 * a) * Blink;
    float iris = 1.0 - step(0.24, length(vec2(vp.x - 0.06, vp.y * 0.40)));
    float pupil = 1.0 - step(0.105, length(vec2(vp.x - 0.075, (vp.y + 0.015) * 0.18)));
    float glint = 1.0 - step(0.055, length(vec2(vp.x - 0.15, vp.y - 0.36)));
    vec3 sclera = mix(vec3(0.95, 0.28, 0.24), vec3(0.38, 0.014, 0.06), a * 0.69);
    vec3 color = mix(sclera, vec3(0.56, 0.045, 0.095), iris);
    color = mix(color, vec3(0.025, 0.003, 0.013), pupil);
    return glow + shape * (color + vec3(0.65, 0.42, 0.38) * glint);
}

float luma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

void main() {
    if (Stage < 2.5) {
        vec2 center = texCoord * 2.0 - 1.0;
        float vignette = smoothstep(0.36, 1.28, length(center));
        float shadow = step(1.5, Stage);

        // 边缘轻微体素阶梯色散，屏幕中央保持完全锐利清晰。
        vec2 px = 1.6 / max(OutSize, vec2(1.0));
        float ca = vignette * (0.65 + 0.65 * shadow) * Intensity;
        vec2 chromaShift = normalize(center + vec2(1e-4)) * px * 2.6 * ca;
        float rChan = texture(DiffuseSampler, texCoord + chromaShift).r;
        float gChan = texture(DiffuseSampler, texCoord).g;
        float bChan = texture(DiffuseSampler, texCoord - chromaShift).b;
        vec3 sceneRgb = vec3(rChan, gChan, bChan);

        float dx = luma(texture(DiffuseSampler, texCoord + vec2(px.x, 0.0)).rgb)
                 - luma(texture(DiffuseSampler, texCoord - vec2(px.x, 0.0)).rgb);
        float dy = luma(texture(DiffuseSampler, texCoord + vec2(0.0, px.y)).rgb)
                 - luma(texture(DiffuseSampler, texCoord - vec2(0.0, px.y)).rgb);
        float outline = smoothstep(0.09, 0.32, length(vec2(dx, dy)));

        vec2 gridPos = texCoord * OutSize / 10.0;
        vec2 cell = fract(gridPos);
        vec2 cid = floor(gridPos);
        float grid = step(0.90, max(cell.x, cell.y)) * 0.048;
        float tilePulse = step(0.92, hash1(cid.x * 19.3 + cid.y * 73.1)) * 0.08 * vignette;

        vec3 hue = mix(vec3(0.08, 0.32, 0.30), vec3(0.48, 0.05, 0.10), shadow);
        vec3 result = mix(sceneRgb, vec3(luma(sceneRgb)), mix(0.10, 0.42, shadow) * vignette);
        result *= 1.0 - mix(0.18, 0.56, shadow) * vignette;
        result += hue * (0.14 * vignette + 0.52 * outline * vignette + (grid + tilePulse) * vignette);
        fragColor = vec4(mix(texture(DiffuseSampler, texCoord).rgb, result, Intensity), 1.0);
        return;
    }

    float aspect = OutSize.x / max(OutSize.y, 1.0);
    float strip = floor(texCoord.y * 28.0);
    float glitch = (hash1(strip + floor(Approach * 40.0)) - 0.5) * 0.018 * Approach;
    vec4 scene = texture(DiffuseSampler, vec2(clamp(texCoord.x + glitch, 0.0, 1.0), texCoord.y));
    vec2 p = (texCoord - vec2(0.5, 0.54)) * 2.0 * vec2(aspect, 1.0);
    float separation = mix(0.15, 0.52, Approach);
    vec2 scale = mix(vec2(0.08, 0.035), vec2(0.33, 0.17), Approach);
    vec3 eyes = eye((p + vec2(separation, 0.0)) / scale) + eye((p - vec2(separation, 0.0)) / scale);
    fragColor = vec4(mix(scene.rgb, eyes, Darkness), scene.a);
}
