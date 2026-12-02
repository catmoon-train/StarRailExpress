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

// 4x4 ordered Bayer matrix for crisp pixel-art sky dithering
float bayer4x4(vec2 fragPix) {
    int x = int(mod(fragPix.x, 4.0));
    int y = int(mod(fragPix.y, 4.0));
    int idx = x + y * 4;
    if (idx == 0) return 0.0 / 16.0;
    if (idx == 1) return 8.0 / 16.0;
    if (idx == 2) return 2.0 / 16.0;
    if (idx == 3) return 10.0 / 16.0;
    if (idx == 4) return 12.0 / 16.0;
    if (idx == 5) return 4.0 / 16.0;
    if (idx == 6) return 14.0 / 16.0;
    if (idx == 7) return 6.0 / 16.0;
    if (idx == 8) return 3.0 / 16.0;
    if (idx == 9) return 11.0 / 16.0;
    if (idx == 10) return 1.0 / 16.0;
    if (idx == 11) return 9.0 / 16.0;
    if (idx == 12) return 15.0 / 16.0;
    if (idx == 13) return 7.0 / 16.0;
    if (idx == 14) return 13.0 / 16.0;
    return 5.0 / 16.0;
}

vec3 pixelStar(vec2 pixCoord, float cellSize, float density, float timeSec) {
    vec2 cell = floor(pixCoord / cellSize);
    float seed = hash21(cell + cellSize * 7.3);
    if (seed < density) return vec3(0.0);

    vec2 centerPix = cell * cellSize + floor(vec2(hash21(cell + 1.1), hash21(cell + 2.7)) * max(1.0, cellSize - 1.0));
    if (abs(pixCoord.x - centerPix.x) > 0.6 || abs(pixCoord.y - centerPix.y) > 0.6) {
        return vec3(0.0);
    }
    float twinkle = 0.55 + 0.45 * sin(timeSec * (1.4 + seed * 3.2) + seed * 42.0);
    vec3 tint = mix(vec3(0.75, 0.88, 1.0), vec3(1.0, 0.86, 0.56), fract(seed * 17.3));
    return tint * twinkle * 0.90;
}

vec3 delicateShootingStar(vec2 pixCoord, vec2 resPix, float timeSec, float phaseOffset) {
    float period = 8.5;
    float t = fract(timeSec / period + phaseOffset);
    if (t > 0.14) return vec3(0.0);
    float life = t / 0.14;
    float id = floor(timeSec / period + phaseOffset);

    vec2 start = vec2(mix(0.25, 0.88, hash21(vec2(id, 1.3))), mix(0.58, 0.85, hash21(vec2(id, 4.7)))) * resPix;
    vec2 vel = normalize(vec2(-1.0, -0.38));
    vec2 head = start + vel * (life * resPix.y * 0.45);
    vec2 rel = pixCoord - head;

    float proj = clamp(dot(rel, -vel), 0.0, 22.0);
    float perp = length(rel - (-vel) * proj);
    if (perp > 1.1) return vec3(0.0);
    float trail = (1.0 - proj / 22.0) * sin(life * 3.1415926);
    return vec3(1.0, 0.90, 0.66) * trail * 0.72;
}

void main() {
    float aspect = Resolution.x / max(Resolution.y, 1.0);
    // Virtual crisp pixel-art grid (~270 vertical pixels)
    float vRes = 270.0;
    vec2 gridRes = vec2(floor(vRes * aspect), vRes);
    vec2 pixCoord = floor(texCoord * gridRes);
    vec2 uv = (pixCoord + 0.5) / gridRes;

    vec2 skyShift = floor(vec2(CameraAngles.x * 0.28, CameraAngles.y * 0.20) * gridRes) / gridRes;
    vec2 dirPix = pixCoord + skyShift * gridRes;

    // 1. Ordered-dithered twilight gradient (#070A16 -> #111629 -> #2B1D14)
    float h = clamp(uv.y + CameraAngles.y * 0.14, 0.0, 1.0);
    float dither = (bayer4x4(pixCoord) - 0.5) * 0.045;
    float hd = clamp(h + dither, 0.0, 1.0);

    vec3 colZenith = vec3(0.027, 0.039, 0.086); // #070A16
    vec3 colMid    = vec3(0.067, 0.086, 0.161); // #111629
    vec3 colHoriz  = vec3(0.180, 0.118, 0.078); // #2E1E14

    // Quantize sky gradient into crisp pixel bands via Bayer dither
    float bandT = floor(smoothstep(0.28, 0.92, hd) * 14.0) / 14.0;
    vec3 sky = mix(colMid, colZenith, bandT);
    float horizonBand = exp(-pow((h - 0.25) / 0.13, 2.0));
    float horizSteps = floor(horizonBand * 8.0 + bayer4x4(pixCoord) * 0.7) / 8.0;
    sky = mix(sky, colHoriz, clamp(horizSteps * (0.62 + 0.12 * IntroProgress), 0.0, 0.82));
    sky = mix(vec3(0.032, 0.042, 0.085), sky, smoothstep(0.06, 0.26, h));

    // 2. Whisper-thin dithered Milky Way diagonal band
    vec2 dUv = (dirPix + 0.5) / gridRes - 0.5;
    float milky = exp(-pow((dUv.y - dUv.x * 0.35 - 0.08) / 0.22, 2.0));
    float milkyDither = step(bayer4x4(dirPix), milky * 0.42) * smoothstep(0.28, 0.70, h);
    sky += vec3(0.032, 0.048, 0.088) * milkyDither;

    // 3. Crisp 1px pixel stars + delicate occasional shooting stars
    float starFade = smoothstep(0.22, 0.56, h);
    vec3 stars = vec3(0.0);
    stars += pixelStar(dirPix, 11.0, 0.89, Time) * 0.95;
    stars += pixelStar(dirPix + vec2(5.0, 3.0), 7.0, 0.93, Time * 1.3) * 0.62;
    stars += delicateShootingStar(dirPix, gridRes, Time, 0.20);
    sky += stars * starFade;

    // 4. Delicate pixel-art golden crescent moon + restrained warm halo
    vec2 sunCenter = vec2(0.76, 0.73) + vec2(CameraAngles.x * 0.10, CameraAngles.y * 0.08);
    vec2 sunDelta = (uv - sunCenter) * vec2(aspect, 1.0);
    float sunDist = length(sunDelta);

    float softHalo = exp(-sunDist * 7.5) * 0.22 + exp(-sunDist * 22.0) * 0.28;
    float disc = step(sunDist, 0.046);
    float cut = step(length(sunDelta - vec2(-0.015, 0.012)), 0.042);
    float crescent = clamp(disc - cut, 0.0, 1.0);

    sky += vec3(0.92, 0.66, 0.30) * softHalo;
    sky = mix(sky, vec3(1.0, 0.89, 0.58), crescent);

    fragColor = vec4(sky, 1.0) * vertexColor * ColorModulator;
}
