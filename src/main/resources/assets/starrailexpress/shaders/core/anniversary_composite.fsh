#version 150

uniform sampler2D Sampler0;
uniform vec2 TexelSize;
uniform float Time;
uniform float Flash;
uniform float Warp;
uniform float VignetteStrength;
uniform vec2 SunPos;
uniform vec2 WormholeScreenPos;
uniform vec4 ColorModulator;

in vec2 texCoord;
in vec4 vertexColor;

out vec4 fragColor;

const vec2 BLOOM_DIRS[4] = vec2[4](
    vec2(0.70710678, 0.70710678),
    vec2(-0.70710678, 0.70710678),
    vec2(-0.70710678, -0.70710678),
    vec2(0.70710678, -0.70710678)
);

float hash12(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

vec3 acesFilm(vec3 x) {
    float a = 2.51;
    float b = 0.03;
    float c = 2.43;
    float d = 0.59;
    float e = 0.14;
    return clamp((x * (a * x + b)) / (x * (c * x + d) + e), 0.0, 1.0);
}

vec3 sampleScene(vec2 uv) {
    return texture(Sampler0, clamp(uv, vec2(0.001), vec2(0.999))).rgb;
}

vec3 brightSample(vec2 uv) {
    vec3 c = sampleScene(uv);
    float lum = dot(c, vec3(0.2126, 0.7152, 0.0722));
    float w = smoothstep(0.56, 1.04, lum);
    return c * w;
}

void main() {
    vec2 centered = texCoord - 0.5;
    vec2 radialVec = texCoord - WormholeScreenPos;
    float radialDist = length(radialVec);

    vec3 base;
    if (Warp > 0.002) {
        vec2 radialDir = radialVec / max(radialDist, 0.0001);
        vec2 chroma = radialDir * (Warp * radialDist * 0.0045);
        float r = sampleScene(texCoord + chroma).r;
        float g = sampleScene(texCoord).g;
        float b = sampleScene(texCoord - chroma).b;
        base = vec3(r, g, b);
    } else {
        base = sampleScene(texCoord);
    }

    // 1. Tight dual-tone bloom (preserves both golden accretion & astral cyan)
    vec3 bloom = vec3(0.0);
    for (int i = 0; i < 4; ++i) {
        vec2 dir = BLOOM_DIRS[i] * TexelSize;
        bloom += brightSample(texCoord + dir * 2.0) * 0.65;
        bloom += brightSample(texCoord + dir * 4.2) * 0.35;
    }
    bloom *= 0.25;
    vec3 col = base + bloom * vec3(1.02, 0.96, 0.88) * 0.30;

    // 2. Clean filmic tone mapping & subtle warm/cool cohesion
    col = acesFilm(col * 1.06);
    col = mix(col, col * vec3(1.02, 0.99, 0.96), 0.22);

    // 3. Subtle peripheral deep-purple void surge glow & expanding dimensional ring during leap
    if (Warp > 0.002) {
        float periph = smoothstep(0.30, 0.88, radialDist);
        vec3 surgeTint = mix(vec3(0.54, 0.22, 0.96), vec3(0.84, 0.62, 1.0), 0.35 + periph * 0.30);
        surgeTint = mix(surgeTint, vec3(1.0, 0.86, 0.54), periph * 0.28);
        col += surgeTint * (Warp * periph * 0.11);

        float waveR = 0.08 + Warp * 0.55;
        float ring = exp(-pow((radialDist - waveR) * 16.0, 2.0)) * Warp * 0.14;
        col += vec3(0.74, 0.46, 1.0) * ring;
    }

    // 4. Subtle vignette (deepens slightly during leap for high contrast) + left menu legibility shade
    float edgeDist = dot(centered * vec2(1.12, 1.04), centered * vec2(1.12, 1.04));
    float vig = 1.0 - smoothstep(0.24, 0.85, edgeDist) * (0.38 * VignetteStrength + Warp * 0.10);
    float leftDockShade = mix(0.76, 1.0, smoothstep(0.0, 0.42, texCoord.x));
    col *= vig * mix(1.0, leftDockShade, VignetteStrength);

    // 5. Gentle warm golden transition veil on entry
    if (Flash > 0.001) {
        col += vec3(0.95, 0.80, 0.48) * Flash * 0.16;
    }

    // 6. Micro-dither
    float dither = (hash12(gl_FragCoord.xy + fract(Time) * 60.0) - 0.5) / 255.0;
    col = clamp(col + dither, 0.0, 1.0);

    fragColor = vec4(col, 1.0) * vertexColor * ColorModulator;
}
