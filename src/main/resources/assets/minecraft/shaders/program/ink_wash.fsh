#version 150

uniform sampler2D DiffuseSampler;
uniform sampler2D DepthSampler;
uniform mat4 ProjectionInv;
uniform vec2 OutSize;
uniform float Strength;
uniform float Time;
uniform float HandPass;

in vec2 texCoord;
in vec2 oneTexel;
out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(0.1031, 0.11369));
    p += dot(p, p.yx + 33.33);
    return fract((p.x + p.y) * p.x);
}

float noise2d(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash21(i), hash21(i + vec2(1, 0)), f.x),
               mix(hash21(i + vec2(0, 1)), hash21(i + 1.0), f.x), f.y);
}

float gray(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

vec2 at(vec2 offset) {
    return clamp(texCoord + offset * oneTexel, 0.5 * oneTexel, 1.0 - 0.5 * oneTexel);
}

void main() {
    vec4 src = texture(DiffuseSampler, texCoord);
    float z = texture(DepthSampler, texCoord).r;
    if (Strength <= 0.001 || (HandPass > 0.5 && z >= 0.9992)) {
        fragColor = src;
        return;
    }

    float scale = max(1.0, OutSize.y / 900.0);
    vec2 p = texCoord * OutSize / scale;
    // 纸纤维固定在纸面，但以抖动网格和分层细粒打散规则网点；整体保持淡透明度不遮画面。
    vec2 grainCell = floor(p * vec2(0.86, 0.92));
    float grain = (hash21(grainCell + vec2(17.3, 5.1)) - 0.5)
            * (0.45 + 0.55 * hash21(grainCell * 0.37 + vec2(3.7, 29.4)));
    float grainFine = hash21(floor(p * vec2(1.42, 1.31) + vec2(23.1, 11.7))) - 0.5;
    float pool = noise2d(p * vec2(0.036, 0.031) + vec2(4.7, 1.9));
    float fiber = noise2d(vec2(p.x * 0.08, p.y * 0.68 + pool * 3.0) + vec2(12.5, 7.3));
    vec3 paper = vec3(0.975, 0.951, 0.886) + 0.020 * grain + 0.008 * grainFine
            + 0.018 * (fiber - 0.5) * (0.55 + 0.45 * pool);
    vec3 ink = vec3(0.036, 0.048, 0.062);

    // 蘸墨量控制线宽。对透视深度取二阶差分，避免整块斜面被描黑。
    float width = scale * (1.0 + pool * 2.1 + grain * 0.6);
    vec2 dx = vec2(width, 0), dy = dx.yx;
    vec4 nearZ = vec4(texture(DepthSampler, at(dx)).r, texture(DepthSampler, at(-dx)).r,
                      texture(DepthSampler, at(dy)).r, texture(DepthSampler, at(-dy)).r);
    vec2 bend = abs((nearZ.xz - z) + (nearZ.yw - z));
    float outline = smoothstep(0.016, 0.105, max(bend.x, bend.y) / max(1.0 - z, 0.0004));
    vec4 values = vec4(gray(texture(DiffuseSampler, at(dx)).rgb), gray(texture(DiffuseSampler, at(-dx)).rgb),
                       gray(texture(DiffuseSampler, at(dy)).rgb), gray(texture(DiffuseSampler, at(-dy)).rgb));
    vec2 grad = values.xz - values.yw;
    float detail = smoothstep(0.085, 0.42, length(grad));
    vec2 tangent = normalize(vec2(-grad.y, grad.x) + vec2(0.013, -0.005) * (1.2 + pool) + vec2(0.00001));

    // 沿亮度等高线拖笔，跨过大色差时收笔；外沿渗墨，内沿留飞白。
    float base = gray(src.rgb);
    vec2 drag = tangent * scale * (3.0 + fiber * 4.0);
    vec2 ends = vec2(gray(texture(DiffuseSampler, at(drag)).rgb), gray(texture(DiffuseSampler, at(-drag)).rgb));
    vec2 weights = 1.0 - smoothstep(vec2(0.04), vec2(0.28), abs(ends - base));
    float wash = (base + dot(ends, weights)) / (1.0 + weights.x + weights.y);
    float bleed = max(0.0, base - min(min(values.x, values.y), min(values.z, values.w)));
    wash += (pool - 0.5) * 0.070 + (fiber - 0.5) * 0.032 - bleed * (0.12 + pool * 0.26);
    float tone = 0.08 + 0.23 * smoothstep(0.025, 0.135, wash) + 0.25 * smoothstep(0.17, 0.3, wash)
                      + 0.26 * smoothstep(0.335, 0.50, wash) + 0.18 * smoothstep(0.56, 0.75, wash);
    float dry = smoothstep(0.57, 0.92, fiber + grain * 0.28);
    float line = max(outline, detail * 0.56) * (0.81 + pool * 0.19 - dry * 0.55);
    tone = mix(tone, 1.0, dry * 0.15) * (1.0 - line);

    vec4 v = ProjectionInv * vec4(texCoord * 2.0 - 1.0, z * 2.0 - 1.0, 1.0);
    float dist = abs(v.z) / max(abs(v.w), 0.00001);
    float cloud = noise2d(p * vec2(0.004, 0.018) - vec2(Time * 0.032, 0));
    float mist = z >= 0.99999 ? 0.88 : smoothstep(13.0, 68.0, dist) * 0.78;
    if (HandPass < 0.5) tone = mix(tone, 1.0, mist * (0.67 + 0.33 * cloud));
    vec3 result = mix(ink, paper, tone) + 0.008 * grain + 0.004 * grainFine;
    fragColor = vec4(mix(src.rgb, clamp(result, 0.0, 1.0), Strength), src.a);
}
