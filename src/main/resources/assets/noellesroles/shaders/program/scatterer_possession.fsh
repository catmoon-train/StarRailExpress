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

vec3 eye(vec2 p) {
    float a = length(vec2(p.x, p.y * 1.15));
    float opening = (1.0 - pow(clamp(abs(p.x), 0.0, 1.0), 1.55)) * Blink;
    float lid = max(abs(p.x) - 1.0, abs(p.y) - opening);
    float shape = 1.0 - smoothstep(-0.035, 0.012, lid);
    vec3 glow = vec3(0.52, 0.022, 0.065) * exp(-4.3 * a) * Blink;
    float iris = 1.0 - smoothstep(0.19, 0.26, length(vec2(p.x - 0.06, p.y * 0.40)));
    float pupil = 1.0 - smoothstep(0.085, 0.12, length(vec2(p.x - 0.075, (p.y + 0.015) * 0.18)));
    float glint = 1.0 - smoothstep(0.025, 0.065, length(vec2(p.x - 0.15, p.y - 0.36)));
    vec3 sclera = mix(vec3(0.91, 0.27, 0.21), vec3(0.38, 0.014, 0.06), a * 0.69);
    vec3 color = mix(sclera, vec3(0.50, 0.045, 0.085), iris);
    color = mix(color, vec3(0.025, 0.003, 0.013), pupil);
    return glow + shape * (color + vec3(0.6, 0.40, 0.34) * glint);
}

float luma(vec3 c) { return dot(c, vec3(0.2126, 0.7152, 0.0722)); }

void main() {
    vec4 scene = texture(DiffuseSampler, texCoord);
    if (Stage < 2.5) {
        vec2 center = texCoord * 2.0 - 1.0;
        float vignette = smoothstep(0.30, 1.26, length(center));
        float shadow = step(1.5, Stage);
        vec2 px = 1.4 / max(OutSize, vec2(1.0));
        float dx = luma(texture(DiffuseSampler, texCoord + vec2(px.x, 0.0)).rgb)
                 - luma(texture(DiffuseSampler, texCoord - vec2(px.x, 0.0)).rgb);
        float dy = luma(texture(DiffuseSampler, texCoord + vec2(0.0, px.y)).rgb)
                 - luma(texture(DiffuseSampler, texCoord - vec2(0.0, px.y)).rgb);
        float outline = smoothstep(0.09, 0.32, length(vec2(dx, dy)));
        vec2 cell = fract(texCoord * OutSize / 9.0);
        float grid = step(0.92, max(cell.x, cell.y)) * 0.035;
        vec3 hue = mix(vec3(0.06, 0.22, 0.22), vec3(0.42, 0.045, 0.085), shadow);
        vec3 result = mix(scene.rgb, vec3(luma(scene.rgb)), mix(0.12, 0.44, shadow) * vignette);
        result *= 1.0 - mix(0.19, 0.57, shadow) * vignette;
        result += hue * (0.13 * vignette + 0.50 * outline * vignette + grid * vignette * (1.0 - shadow));
        fragColor = vec4(mix(scene.rgb, result, Intensity), scene.a);
        return;
    }
    float aspect = OutSize.x / max(OutSize.y, 1.0);
    vec2 p = (texCoord - vec2(0.5, 0.54)) * 2.0 * vec2(aspect, 1.0);
    float separation = mix(0.15, 0.52, Approach);
    vec2 scale = mix(vec2(0.08, 0.035), vec2(0.33, 0.17), Approach);
    vec3 eyes = eye((p + vec2(separation, 0.0)) / scale) + eye((p - vec2(separation, 0.0)) / scale);
    fragColor = vec4(mix(scene.rgb, eyes, Darkness), scene.a);
}
