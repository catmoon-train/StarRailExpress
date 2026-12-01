#version 150

uniform sampler2D Sampler0;
uniform vec2 TexelSize;
uniform float Time;
uniform float Flash;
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

vec3 brightSample(vec2 uv) {
    vec3 c = texture(Sampler0, clamp(uv, vec2(0.001), vec2(0.999))).rgb;
    float lum = dot(c, vec3(0.2126, 0.7152, 0.0722));
    float w = smoothstep(0.45, 1.05, lum);
    return c * w;
}

void main() {
    vec3 base = texture(Sampler0, texCoord).rgb;

    // 1. Soft Golden Bloom (12-tap dual ring)
    vec3 bloom = vec3(0.0);
    for (int i = 0; i < 6; ++i) {
        float ang = float(i) * 1.04719755 + Time * 0.05;
        vec2 dir = vec2(cos(ang), sin(ang)) * TexelSize;
        bloom += brightSample(texCoord + dir * 2.5) * 0.65;
        bloom += brightSample(texCoord + dir * 6.5) * 0.35;
    }
    bloom /= 6.0;
    vec3 bloomTint = mix(vec3(1.0), vec3(1.06, 0.88, 0.62), 0.65);

    // 2. Subtle volumetric radial light shaft toward SunPos
    vec3 shaft = vec3(0.0);
    vec2 toSun = (SunPos - texCoord) * 0.042;
    vec2 sampleUv = texCoord;
    float falloff = 1.0;
    for (int i = 0; i < 8; ++i) {
        sampleUv += toSun;
        shaft += brightSample(sampleUv) * falloff;
        falloff *= 0.84;
    }
    shaft *= 0.038;

    vec3 col = base + bloom * bloomTint * 0.72 + shaft * vec3(1.05, 0.85, 0.52);

    // 3. Filmic tone mapping + warm brass shadow/highlight color grading
    col = acesFilm(col * 1.12);
    col = mix(col, col * vec3(1.04, 0.99, 0.92), 0.35);

    // 4. Cinematic vignette (slightly richer on the left behind the menu dock)
    vec2 centered = texCoord - 0.5;
    float edgeDist = dot(centered * vec2(1.15, 1.05), centered * vec2(1.15, 1.05));
    float vig = 1.0 - smoothstep(0.18, 0.78, edgeDist) * (0.48 * VignetteStrength);
    float leftDockShade = mix(0.76, 1.0, smoothstep(0.0, 0.42, texCoord.x));
    col *= vig * mix(1.0, leftDockShade, VignetteStrength);

    // 5. Opening diagonal golden light sweep on transition
    if (Flash > 0.001) {
        float sweepPos = 1.4 - (1.0 - Flash) * 2.4;
        float diag = texCoord.x + texCoord.y * 0.45;
        float band = exp(-pow((diag - sweepPos) / 0.16, 2.0));
        col += vec3(1.0, 0.86, 0.52) * band * Flash * 0.75;
        col += vec3(0.95, 0.82, 0.55) * Flash * 0.12;
    }

    // 6. Micro-dither to eliminate dark gradient banding
    float dither = (hash12(gl_FragCoord.xy + fract(Time) * 100.0) - 0.5) / 255.0;
    col = clamp(col + dither, 0.0, 1.0);

    fragColor = vec4(col, 1.0) * vertexColor * ColorModulator;
}
