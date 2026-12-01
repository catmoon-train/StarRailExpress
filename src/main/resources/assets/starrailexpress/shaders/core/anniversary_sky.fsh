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

    vec2 offset = (rnd - 0.5) * 0.68;
    float d = length(gv - offset);
    float twinkle = 0.58 + 0.42 * sin(timeSec * (1.8 + seed * 4.8) + seed * 62.83);
    float core = smoothstep(0.10, 0.0, d) * twinkle;
    float halo = exp(-d * 17.0) * 0.50 * twinkle;

    vec3 starTint = mix(vec3(0.72, 0.88, 1.0), vec3(1.0, 0.86, 0.54), fract(seed * 19.7));
    return starTint * (core + halo);
}

vec3 shootingStar(vec2 dirUv, float timeSec, float phaseOffset) {
    float period = 5.4;
    float t = fract(timeSec / period + phaseOffset);
    if (t > 0.24) return vec3(0.0);
    float life = t / 0.24;
    float id = floor(timeSec / period + phaseOffset);

    vec2 start = vec2(mix(-0.4, 0.9, hash21(vec2(id, 1.3))), mix(0.18, 0.42, hash21(vec2(id, 4.7))));
    vec2 vel = normalize(vec2(-1.0, -0.42));
    vec2 head = start + vel * (life * 0.72);
    vec2 rel = dirUv - head;

    float proj = clamp(dot(rel, -vel), 0.0, 0.20);
    float perp = length(rel - (-vel) * proj);
    float trail = exp(-perp * 260.0) * (1.0 - proj / 0.20);
    float headGlow = exp(-length(rel) * 85.0);
    float fade = sin(life * 3.1415926);

    return vec3(1.0, 0.90, 0.65) * (trail * 0.85 + headGlow * 1.1) * fade;
}

void main() {
    float aspect = Resolution.x / max(Resolution.y, 1.0);
    vec2 uv = texCoord;
    vec2 p = (uv - 0.5) * vec2(aspect, 1.0);

    vec2 skyShift = vec2(CameraAngles.x * 0.34, CameraAngles.y * 0.26);
    vec2 dirUv = p + skyShift;

    // 1. Deep space -> twilight slate -> warm brass horizon gradient
    float h = clamp(uv.y + CameraAngles.y * 0.18, 0.0, 1.0);
    vec3 colZenith = vec3(0.020, 0.028, 0.068);
    vec3 colMid    = vec3(0.068, 0.085, 0.155);
    vec3 colHoriz  = vec3(0.255, 0.160, 0.082);

    vec3 sky = mix(colMid, colZenith, smoothstep(0.30, 0.94, h));
    float horizonBand = exp(-pow((h - 0.25) / 0.15, 2.0));
    sky = mix(sky, colHoriz, horizonBand * (0.72 + 0.16 * IntroProgress));
    sky = mix(vec3(0.032, 0.040, 0.082), sky, smoothstep(0.06, 0.28, h));

    // 2. Diagonal Milky Way band & dual-tone cosmic nebula clouds
    float milkyAxis = exp(-pow((dirUv.y - dirUv.x * 0.38 - 0.06) / 0.32, 2.0));
    float neb = fbm(dirUv * 2.4 + vec2(Time * 0.014, -Time * 0.008));
    float neb2 = fbm(dirUv * 4.5 - vec2(Time * 0.018, 2.5));
    float nebMask = smoothstep(0.20, 0.88, h);
    vec3 nebColor = mix(vec3(0.11, 0.20, 0.38), vec3(0.48, 0.30, 0.13), neb2);
    sky += nebColor * pow(neb, 1.85) * (0.26 + 0.38 * milkyAxis) * nebMask;

    // 3. 4-octave twinkling starfield + periodic shooting stars
    float starFade = smoothstep(0.20, 0.60, h);
    vec3 stars = vec3(0.0);
    stars += starLayer(dirUv + vec2(Time * 0.0008, 0.0), 16.0, 0.84, Time) * 1.05;
    stars += starLayer(dirUv * 1.18 + vec2(4.2, 1.7), 32.0, 0.86, Time * 1.2) * 0.72;
    stars += starLayer(dirUv * 1.38 + vec2(9.1, 6.4), 58.0, 0.89, Time * 1.5) * 0.45;
    stars += starLayer(dirUv * 1.62 + vec2(2.8, 7.9), 86.0, 0.92, Time * 1.8) * 0.28;
    stars += shootingStar(dirUv, Time, 0.12) + shootingStar(dirUv, Time, 0.63);
    sky += stars * starFade;

    // 4. Multi-layered volumetric aurora curtains with vertical ray striations
    float auroraBand = smoothstep(0.33, 0.66, h) * (1.0 - smoothstep(0.76, 0.98, h));
    float wave1 = sin(dirUv.x * 2.4 + Time * 0.32 + fbm(dirUv * 1.7 + Time * 0.05) * 2.8);
    float wave2 = cos(dirUv.x * 3.6 - Time * 0.26 + fbm(dirUv * 2.2 - Time * 0.04) * 2.2);
    float curtainRays = 0.45 + 0.55 * vnoise(vec2(dirUv.x * 16.0 + Time * 0.35, dirUv.y * 1.4));
    float ribbonGold = exp(-abs(dirUv.y - 0.11 - wave1 * 0.065) * 12.0);
    float ribbonCyan = exp(-abs(dirUv.y - 0.18 - wave2 * 0.055) * 14.0);
    sky += vec3(0.98, 0.76, 0.36) * ribbonGold * curtainRays * auroraBand * 0.32;
    sky += vec3(0.28, 0.74, 0.88) * ribbonCyan * curtainRays * auroraBand * 0.22;

    // 5. Radiant 1st Anniversary crescent + double halo rings + 4-point star flare
    vec2 sunCenter = vec2(0.76, 0.72) + vec2(CameraAngles.x * 0.12, CameraAngles.y * 0.10);
    vec2 sunDelta = (uv - sunCenter) * vec2(aspect, 1.0);
    float sunDist = length(sunDelta);

    float outerGlow = exp(-sunDist * 3.8) * 0.36;
    float innerHalo = exp(-sunDist * 15.0) * 0.72;
    float ring1 = exp(-pow((sunDist - 0.112) / 0.008, 2.0)) * 0.36;
    float ring2 = exp(-pow((sunDist - 0.165) / 0.006, 2.0)) * 0.18;

    float spikeX = exp(-abs(sunDelta.y) * 180.0) * exp(-abs(sunDelta.x) * 8.0);
    float spikeY = exp(-abs(sunDelta.x) * 180.0) * exp(-abs(sunDelta.y) * 8.0);
    float spikes = (spikeX + spikeY) * 0.38;

    float disc = smoothstep(0.054, 0.045, sunDist);
    float crescentCut = smoothstep(0.050, 0.040, length(sunDelta - vec2(-0.018, 0.014)));
    float crescent = clamp(disc - crescentCut * 0.90, 0.0, 1.0);

    vec3 haloGold = vec3(1.0, 0.86, 0.50);
    vec3 warmAmb = vec3(0.94, 0.58, 0.24);
    sky += warmAmb * outerGlow;
    sky += haloGold * (innerHalo + ring1 + ring2 + spikes + crescent * 1.05);

    fragColor = vec4(sky, 1.0) * vertexColor * ColorModulator;
}
