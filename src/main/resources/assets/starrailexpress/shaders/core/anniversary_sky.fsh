#version 150

uniform float Time;
uniform vec2 Resolution;
uniform vec2 CameraAngles;
uniform float IntroProgress;
uniform vec4 ColorModulator;

in vec2 texCoord;
in vec4 vertexColor;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(234.34, 435.345));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

vec2 hash22(vec2 p) {
    vec3 p3 = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.xx + p3.yz) * p3.zy);
}

float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    mat2 rot = mat2(0.80, -0.60, 0.60, 0.80);
    for (int i = 0; i < 4; ++i) {
        v += a * vnoise(p);
        p = rot * p * 2.03 + vec2(17.1, 31.7);
        a *= 0.5;
    }
    return v;
}

vec3 starLayer(vec2 uv, float scale, float density, float timeSec) {
    vec2 gv = fract(uv * scale) - 0.5;
    vec2 id = floor(uv * scale);
    vec2 rnd = hash22(id);
    float seed = hash21(id + 13.37);
    if (seed < density) return vec3(0.0);

    vec2 offset = (rnd - 0.5) * 0.65;
    float d = length(gv - offset);
    float twinkle = 0.62 + 0.38 * sin(timeSec * (1.8 + seed * 4.5) + seed * 62.83);
    float core = smoothstep(0.11, 0.0, d) * twinkle;
    float halo = exp(-d * 18.0) * 0.45 * twinkle;

    vec3 starTint = mix(vec3(0.75, 0.88, 1.0), vec3(1.0, 0.86, 0.55), fract(seed * 19.7));
    return starTint * (core + halo);
}

void main() {
    float aspect = Resolution.x / max(Resolution.y, 1.0);
    vec2 uv = texCoord;
    vec2 p = (uv - 0.5) * vec2(aspect, 1.0);

    // Subtle sky parallax driven by camera yaw/pitch
    vec2 skyShift = vec2(CameraAngles.x * 0.32, CameraAngles.y * 0.25);
    vec2 dirUv = p + skyShift;

    // 1. Midnight indigo -> twilight slate -> warm brass horizon gradient
    float h = clamp(uv.y + CameraAngles.y * 0.18, 0.0, 1.0);
    vec3 colZenith = vec3(0.027, 0.035, 0.078);   // #070914
    vec3 colMid    = vec3(0.075, 0.090, 0.157);   // #131728
    vec3 colHoriz  = vec3(0.227, 0.149, 0.078);   // #3A2614

    vec3 sky = mix(colMid, colZenith, smoothstep(0.32, 0.92, h));
    float horizonBand = exp(-pow((h - 0.26) / 0.16, 2.0));
    sky = mix(sky, colHoriz, horizonBand * (0.68 + 0.16 * IntroProgress));

    // Lower sea/mist basin tint below horizon
    sky = mix(vec3(0.035, 0.043, 0.082), sky, smoothstep(0.08, 0.30, h));

    // 2. Soft celestial nebula glow along diagonal band
    float nebMask = smoothstep(0.20, 0.88, h);
    float neb = fbm(dirUv * 2.2 + vec2(Time * 0.015, -Time * 0.008));
    float neb2 = fbm(dirUv * 4.1 - vec2(Time * 0.02, 2.5));
    vec3 nebColor = mix(vec3(0.10, 0.16, 0.30), vec3(0.42, 0.27, 0.12), neb2);
    sky += nebColor * pow(neb, 2.0) * 0.38 * nebMask;

    // 3. Multi-layer twinkling starfield (3 octaves)
    float starFade = smoothstep(0.22, 0.62, h);
    vec3 stars = vec3(0.0);
    stars += starLayer(dirUv + vec2(0.02 * Time * 0.03, 0.0), 18.0, 0.86, Time) * 0.95;
    stars += starLayer(dirUv * 1.15 + vec2(4.2, 1.7), 34.0, 0.88, Time * 1.2) * 0.65;
    stars += starLayer(dirUv * 1.35 + vec2(9.1, 6.4), 62.0, 0.91, Time * 1.5) * 0.42;
    sky += stars * starFade;

    // 4. Undulating golden-champagne & soft cyan celestial aurora ribbons
    float auroraBand = smoothstep(0.34, 0.68, h) * (1.0 - smoothstep(0.75, 0.98, h));
    float wave1 = sin(dirUv.x * 2.6 + Time * 0.35 + fbm(dirUv * 1.8 + Time * 0.06) * 2.8);
    float wave2 = cos(dirUv.x * 3.8 - Time * 0.28 + fbm(dirUv * 2.3 - Time * 0.05) * 2.2);
    float ribbonGold = exp(-abs(dirUv.y - 0.12 - wave1 * 0.07) * 14.0);
    float ribbonCyan = exp(-abs(dirUv.y - 0.18 - wave2 * 0.06) * 16.0);
    float curtain = 0.55 + 0.45 * vnoise(vec2(dirUv.x * 6.5 + Time * 0.25, dirUv.y * 2.0));
    sky += vec3(0.95, 0.74, 0.35) * ribbonGold * curtain * auroraBand * 0.26;
    sky += vec3(0.30, 0.68, 0.82) * ribbonCyan * curtain * auroraBand * 0.18;

    // 5. Luminous 1st Anniversary golden celestial halo in upper-right sky
    vec2 sunCenter = vec2(0.76, 0.72) + vec2(CameraAngles.x * 0.12, CameraAngles.y * 0.10);
    vec2 sunDelta = (uv - sunCenter) * vec2(aspect, 1.0);
    float sunDist = length(sunDelta);

    // Soft atmospheric scatter + core + subtle crescent cutout
    float outerGlow = exp(-sunDist * 4.2) * 0.32;
    float innerHalo = exp(-sunDist * 16.0) * 0.65;
    float ringGlow = exp(-pow((sunDist - 0.115) / 0.010, 2.0)) * 0.35;
    float disc = smoothstep(0.052, 0.044, sunDist);
    float crescentCut = smoothstep(0.048, 0.038, length(sunDelta - vec2(-0.017, 0.013)));
    float crescent = clamp(disc - crescentCut * 0.88, 0.0, 1.0);

    vec3 haloGold = vec3(1.0, 0.85, 0.48);
    vec3 warmAmb = vec3(0.92, 0.58, 0.25);
    sky += warmAmb * outerGlow;
    sky += haloGold * (innerHalo + ringGlow + crescent * 0.95);

    fragColor = vec4(sky, 1.0) * vertexColor * ColorModulator;
}
