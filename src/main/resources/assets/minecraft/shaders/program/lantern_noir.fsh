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

// 在像素块而不是屏幕子像素上做有序抖动，镜头静止时网格不闪动。
float dither(vec2 cell) {
    const float bayer[16] = float[16](0.0, 8.0, 2.0, 10.0, 12.0, 4.0, 14.0, 6.0,
                                     3.0, 11.0, 1.0, 9.0, 15.0, 7.0, 13.0, 5.0);
    ivec2 p = ivec2(mod(cell, 4.0));
    return (bayer[p.x + 4 * p.y] - 7.5) / 16.0;
}

void main() {
    vec4 src = texture(DiffuseSampler, texCoord);
    float z = texture(DepthSampler, texCoord).r;
    if (Strength <= 0.001 || (HandPass > 0.5 && z >= 0.9992)) {
        fragColor = src;
        return;
    }

    float block = max(2.0, floor(OutSize.y / 300.0 + 0.5));
    vec2 cell = floor(texCoord * OutSize / block);
    vec2 uv = min((cell * block + floor(block * 0.5) + 0.5) * oneTexel, 1.0 - oneTexel * 0.5);
    float depth = texture(DepthSampler, uv).r;
    // 手持物边缘不从已绘制的世界背景取色。
    if (HandPass > 0.5 && depth >= 0.9992) {
        uv = texCoord;
        depth = z;
    }
    vec3 c = texture(DiffuseSampler, uv).rgb;
    vec4 view = ProjectionInv * vec4(uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    float dist = abs(view.z) / max(abs(view.w), 0.00001);
    float reach = depth >= 0.99999 ? 0.0 : 1.0 - smoothstep(6.0, 23.0, dist);

    // 灯芯向下偏移，横向铺开第二层地面反光，远景不受暖光照射。
    vec2 p = (uv - vec2(0.5, 0.455)) * vec2(OutSize.x / OutSize.y, 1.0);
    vec2 ground = (p + vec2(0.0, 0.20)) * vec2(2.30, 5.75);
    float lamp = exp2(-dot(p, p) * 13.5) + 0.40 * exp2(-dot(ground, ground));
    lamp = min(1.0, lamp * reach) * (0.985 + 0.015 * sin(Time * 4.0));
    float rim = 1.0 - smoothstep(0.37, 1.32, length((uv - 0.5) * 2.0));
    float y = dot(c, vec3(0.30, 0.58, 0.12));
    float value = sqrt(y) * 0.78 + y * 0.22;
    float grain = dither(cell);

    // 冷色剪影保留背光边，防止深色角色与远景合并。
    vec2 stepUV = block * oneTexel;
    float back = texture(DepthSampler, min(uv + stepUV * vec2(1, 0), 1.0 - 0.5 * oneTexel)).r;
    back = max(back, texture(DepthSampler, min(uv + stepUV * vec2(0, 1), 1.0 - 0.5 * oneTexel)).r);
    float edge = smoothstep(0.065, 0.28, (back - depth) / max(1.0 - depth, 0.00035));
    float shade = floor(clamp(value * 6.0 + 0.5 + grain * 0.82, 0.0, 6.0)) / 6.0;
    vec3 night = vec3(0.009, 0.014, 0.030) + vec3(0.138, 0.212, 0.295) * shade * shade;
    night += edge * vec3(0.085, 0.128, 0.162);
    night *= 0.32 + 0.68 * rim;

    // 暗棕、赤陶、琥珀到浅金，色阶过渡用静态抖动打散。
    float exposure = lamp * (0.06 + value * 1.02 + edge * 0.14 + (c.r - c.b) * 0.09);
    float t = floor(clamp(exposure * 12.0 + 0.5 + grain * 0.64, 0.0, 12.0)) / 12.0;
    vec3 fire = mix(vec3(0.045, 0.021, 0.029), vec3(0.74, 0.40, 0.155), min(1.0, t * 1.42));
    fire = mix(fire, vec3(1.0, 0.85, 0.525), smoothstep(0.59, 1.0, t));
    // 在灯下保留衣料、木头和植被的固有色，压住高光，避免中央泛白。
    vec3 pigment = clamp((c + 0.06) / (y + 0.06), 0.32, 1.75);
    fire = mix(fire, vec3(1.04, 0.92, 0.76) * pigment * t, 0.46);
    vec3 result = mix(night, fire, smoothstep(0.0, 0.26, t));
    fragColor = vec4(mix(src.rgb, result, Strength), src.a);
}
