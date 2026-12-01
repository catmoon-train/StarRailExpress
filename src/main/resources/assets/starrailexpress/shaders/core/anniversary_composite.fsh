#version 150

uniform sampler2D Sampler0;
uniform vec2 TexelSize;
uniform float Time;
uniform float Flash;
uniform float Warp;
uniform float VignetteStrength;
uniform vec2 SunPos;
uniform vec4 ColorModulator;

in vec2 texCoord;
in vec4 vertexColor;

out vec4 fragColor;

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
    float w = smoothstep(0.58, 1.05, lum);
    return c * w;
}

void main() {
    vec2 centered = texCoord - 0.5;
    vec3 base = sampleScene(texCoord);

    // 1. Tight, restrained warm bloom around windows, lanterns, and crescent
    vec3 bloom = vec3(0.0);
    for (int i = 0; i < 4; ++i) {
        float ang = float(i) * 1.5707963 + 0.78539816;
        vec2 dir = vec2(cos(ang), sin(ang)) * TexelSize;
        bloom += brightSample(texCoord + dir * 2.0) * 0.65;
        bloom += brightSample(texCoord + dir * 4.2) * 0.35;
    }
    bloom /= 4.0;
    vec3 col = base + bloom * vec3(1.04, 0.90, 0.66) * 0.28;

    // 2. Clean filmic tone mapping & warm/cool balance
    col = acesFilm(col * 1.06);
    col = mix(col, col * vec3(1.03, 0.99, 0.94), 0.25);

    // 3. Subtle vignette + left menu legibility shade
    float edgeDist = dot(centered * vec2(1.12, 1.04), centered * vec2(1.12, 1.04));
    float vig = 1.0 - smoothstep(0.24, 0.85, edgeDist) * (0.38 * VignetteStrength);
    float leftDockShade = mix(0.76, 1.0, smoothstep(0.0, 0.42, texCoord.x));
    col *= vig * mix(1.0, leftDockShade, VignetteStrength);

    // 4. Gentle warm golden transition veil on entry (no harsh flash/shockwave)
    if (Flash > 0.001) {
        col += vec3(0.95, 0.80, 0.48) * Flash * 0.16;
    }

    // 5. Micro-dither
    float dither = (hash12(gl_FragCoord.xy + fract(Time) * 60.0) - 0.5) / 255.0;
    col = clamp(col + dither, 0.0, 1.0);

    fragColor = vec4(col, 1.0) * vertexColor * ColorModulator;
}
