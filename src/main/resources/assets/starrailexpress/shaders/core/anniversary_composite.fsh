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
    float w = smoothstep(0.42, 1.02, lum);
    return c * w;
}

void main() {
    vec2 centered = texCoord - 0.5;
    float radDist = length(centered);

    // 0. Base sample with optional Warp radial zoom-blur & edge chromatic aberration
    vec3 base;
    if (Warp > 0.002) {
        vec2 radialDir = centered / max(radDist, 0.0001);
        float ca = Warp * radDist * 0.012;
        vec3 acc = vec3(0.0);
        for (int i = 0; i < 4; ++i) {
            float k = float(i) * 0.009 * Warp * radDist;
            vec2 u = texCoord - radialDir * k;
            acc.r += sampleScene(u + radialDir * ca).r;
            acc.g += sampleScene(u).g;
            acc.b += sampleScene(u - radialDir * ca).b;
        }
        base = acc * 0.25;
    } else {
        base = sampleScene(texCoord);
    }

    // 1. 16-tap dual-ring soft golden bloom
    vec3 bloom = vec3(0.0);
    for (int i = 0; i < 8; ++i) {
        float ang = float(i) * 0.78539816 + Time * 0.04;
        vec2 dir = vec2(cos(ang), sin(ang)) * TexelSize;
        bloom += brightSample(texCoord + dir * 2.5) * 0.62;
        bloom += brightSample(texCoord + dir * 7.0) * 0.38;
    }
    bloom /= 8.0;
    vec3 bloomTint = mix(vec3(1.0), vec3(1.08, 0.88, 0.60), 0.68);

    // 2. Horizontal anamorphic lens flare streaks on bright highlights
    vec3 flare = vec3(0.0);
    for (int i = 1; i <= 4; ++i) {
        float fi = float(i);
        float off = fi * 9.0 * TexelSize.x;
        float w = 1.0 - fi * 0.18;
        flare += brightSample(texCoord + vec2(off, 0.0)) * w;
        flare += brightSample(texCoord - vec2(off, 0.0)) * w;
    }
    flare *= 0.048 * vec3(1.05, 0.85, 0.55);

    // 3. 10-sample volumetric radial god-rays toward SunPos
    vec3 shaft = vec3(0.0);
    vec2 toSun = (SunPos - texCoord) * 0.036;
    vec2 sampleUv = texCoord;
    float falloff = 1.0;
    for (int i = 0; i < 10; ++i) {
        sampleUv += toSun;
        shaft += brightSample(sampleUv) * falloff;
        falloff *= 0.85;
    }
    shaft *= 0.034;

    vec3 col = base + bloom * bloomTint * 0.78 + flare + shaft * vec3(1.06, 0.86, 0.52);

    // 4. Filmic ACES tone mapping + warm brass grade
    col = acesFilm(col * 1.15);
    col = mix(col, col * vec3(1.05, 0.99, 0.91), 0.36);

    // 5. Cinematic vignette + left menu dock legibility gradient
    float edgeDist = dot(centered * vec2(1.15, 1.05), centered * vec2(1.15, 1.05));
    float vig = 1.0 - smoothstep(0.18, 0.80, edgeDist) * (0.48 * VignetteStrength);
    float leftDockShade = mix(0.74, 1.0, smoothstep(0.0, 0.42, texCoord.x));
    col *= vig * mix(1.0, leftDockShade, VignetteStrength);

    // 6. Opening golden light sweep & expanding shockwave ring
    if (Flash > 0.001) {
        float sweepPos = 1.4 - (1.0 - Flash) * 2.4;
        float diag = texCoord.x + texCoord.y * 0.45;
        float band = exp(-pow((diag - sweepPos) / 0.15, 2.0));
        col += vec3(1.0, 0.86, 0.52) * band * Flash * 0.78;

        float ringRadius = (1.0 - Flash) * 0.95;
        float shockRing = exp(-pow((radDist - ringRadius) / 0.045, 2.0)) * Flash;
        col += vec3(1.0, 0.88, 0.56) * shockRing * 0.45;
    }

    // 7. Micro-dither
    float dither = (hash12(gl_FragCoord.xy + fract(Time) * 100.0) - 0.5) / 255.0;
    col = clamp(col + dither, 0.0, 1.0);

    fragColor = vec4(col, 1.0) * vertexColor * ColorModulator;
}
