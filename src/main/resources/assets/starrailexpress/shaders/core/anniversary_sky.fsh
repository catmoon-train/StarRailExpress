#version 150

uniform float Time;
uniform vec2 Resolution;
uniform vec2 CameraAngles;
uniform float IntroProgress;
uniform float CosmicProgress;
uniform vec2 WormholeScreenPos;
uniform float WarpTension;
uniform vec2 RiftState;
uniform vec4 ColorModulator;

in vec2 texCoord;
in vec4 vertexColor;

out vec4 fragColor;

const float BAYER[16] = float[16](
    0.0, 8.0, 2.0, 10.0,
    12.0, 4.0, 14.0, 6.0,
    3.0, 11.0, 1.0, 9.0,
    15.0, 7.0, 13.0, 5.0
);

float hash21(vec2 p) {
    p = fract(p * vec2(234.34, 435.345));
    p += dot(p, p + 34.23);
    return fract(p.x * p.y);
}

// O(1) 4x4 ordered Bayer matrix for crisp pixel-art sky dithering
float bayer4x4(vec2 fragPix) {
    int x = int(mod(fragPix.x, 4.0));
    int y = int(mod(fragPix.y, 4.0));
    int idx = clamp(x + y * 4, 0, 15);
    return BAYER[idx] * 0.0625;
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
    return tint * twinkle * 0.92;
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

float hairlineCrack(vec2 p, vec2 a, vec2 b, float freq, float phase) {
    vec2 ab = b - a;
    float len2 = max(dot(ab, ab), 0.0001);
    float projT = clamp(dot(p - a, ab) / len2, 0.0, 1.0);
    vec2 perpDir = normalize(vec2(-ab.y, ab.x));
    vec2 pt = a + ab * projT + perpDir * (sin(projT * freq + phase) * 0.004 * sin(projT * 3.14159));
    float d = length(p - pt);
    return exp(-d * 260.0) * smoothstep(0.0, 0.06, projT) * (1.0 - smoothstep(0.70, 1.0, projT));
}

void main() {
    float aspect = Resolution.x / max(Resolution.y, 1.0);
    float vRes = 300.0;
    vec2 gridRes = vec2(floor(vRes * aspect), vRes);
    vec2 pixCoord = floor(texCoord * gridRes);
    vec2 uv = (pixCoord + 0.5) / gridRes;

    vec2 skyShift = floor(vec2(CameraAngles.x * 0.28, CameraAngles.y * 0.20) * gridRes) / gridRes;
    vec2 dirPix = pixCoord + skyShift * gridRes;

    float cosmic = clamp(CosmicProgress, 0.0, 1.0);
    float crack = clamp(RiftState.x, 0.0, 1.0);
    float open = clamp(RiftState.y, 0.0, 1.0);

    // Subtle void-rift starfield lensing & pull around WormholeScreenPos
    vec2 whDelta = (uv - WormholeScreenPos) * vec2(aspect, 1.0);
    float whDist = length(whDelta);
    float omen = smoothstep(0.0, 0.22, IntroProgress);
    float lensDrive = max(cosmic, max(crack * 0.70, omen * 0.35));
    if (lensDrive > 0.01 && whDist > 0.002 && whDist < 0.48) {
        float ripple = 1.0 + 0.12 * sin(whDist * 28.0 - Time * 2.8);
        float lensStrength = (1.0 - smoothstep(0.02, 0.48, whDist)) * lensDrive * (0.22 + 0.44 * WarpTension) * ripple;
        vec2 whDir = whDelta / whDist;
        vec2 whTan = vec2(-whDir.y, whDir.x);
        vec2 offsetUv = (whTan * 0.38 - whDir * 0.62) * (lensStrength * 0.068);
        dirPix += floor(offsetUv * gridRes);
    }

    // 1. Ordered-dithered twilight gradient transitioning into full 360 deep space
    float h = clamp(uv.y + CameraAngles.y * 0.14, 0.0, 1.0);
    float bayer = bayer4x4(pixCoord);
    float dither = (bayer - 0.5) * 0.045;
    float hd = clamp(h + dither, 0.0, 1.0);

    vec3 colZenith = mix(vec3(0.027, 0.039, 0.086), vec3(0.014, 0.018, 0.048), cosmic);
    vec3 colMid    = mix(vec3(0.067, 0.086, 0.161), vec3(0.030, 0.032, 0.082), cosmic);
    vec3 colHoriz  = vec3(0.180, 0.118, 0.078);

    float bandT = floor(smoothstep(0.28, 0.92, hd) * 14.0) / 14.0;
    vec3 sky = mix(colMid, colZenith, bandT);
    float horizonBand = exp(-pow((h - 0.25) / 0.13, 2.0)) * (1.0 - cosmic * 0.90);
    float horizSteps = floor(horizonBand * 8.0 + bayer * 0.7) / 8.0;
    sky = mix(sky, colHoriz, clamp(horizSteps * (0.62 + 0.12 * IntroProgress), 0.0, 0.82));
    sky = mix(mix(vec3(0.032, 0.042, 0.085), colZenith, cosmic), sky, smoothstep(0.06, 0.26, h));

    // 2. Cosmic Milky Way + violet-gold nebula deepening in interstellar mode
    vec2 dUv = (dirPix + 0.5) / gridRes - 0.5;
    float milky = exp(-pow((dUv.y - dUv.x * 0.35 - 0.08) / (0.22 + 0.14 * cosmic), 2.0));
    float milkyMask = mix(smoothstep(0.28, 0.70, h), 1.0, cosmic);
    float milkyDither = step(bayer4x4(dirPix), milky * (0.42 + 0.30 * cosmic)) * milkyMask;
    vec3 nebTint = mix(vec3(0.032, 0.048, 0.088), vec3(0.065, 0.045, 0.115), cosmic);
    sky += nebTint * milkyDither;

    // 3. Full-sky 360 pixel stars (expands below horizon as CosmicProgress rises)
    float starFade = mix(smoothstep(0.22, 0.56, h), 1.0, cosmic);
    vec3 stars = vec3(0.0);
    stars += pixelStar(dirPix, 11.0, 0.89 - cosmic * 0.03, Time) * 0.95;
    stars += pixelStar(dirPix + vec2(5.0, 3.0), 7.0, 0.93 - cosmic * 0.03, Time * 1.3) * 0.65;
    stars += pixelStar(dirPix + vec2(2.0, 6.0), 5.0, 0.96, Time * 1.6) * (0.50 * cosmic);
    stars += delicateShootingStar(dirPix, gridRes, Time, 0.20);
    sky += stars * starFade;

    // 4. Gradual Spatial Omen -> Pixel-art Deep-Purple Void Rift Gash
    if (omen > 0.005 && crack <= 0.65) {
        float omenEnv = omen * (1.0 - smoothstep(0.15, 0.65, crack));
        float omenGlow = exp(-whDist * 9.0) * 0.45 + exp(-whDist * 22.0) * 0.45;
        float omenDither = floor(clamp(omenGlow, 0.0, 1.0) * 8.0 + bayer * 0.6) * 0.125;
        sky += vec3(0.36, 0.10, 0.68) * omenDither * omenEnv * 0.72;
    }

    if (crack > 0.005 || open > 0.005) {
        float cs = 0.9713;  // cos(-0.24)
        float sn = -0.2377; // sin(-0.24)
        vec2 riftLocal = vec2(whDelta.x * cs - whDelta.y * sn, whDelta.x * sn + whDelta.y * cs);

        float hMax = mix(0.004, 0.36, pow(crack, 0.80)) * (0.85 + 0.15 * open);
        float ny = riftLocal.y / max(hMax, 0.001);
        float spine = sin(ny * 4.2 + 0.4) * 0.018 + sin(ny * 13.0 - 1.2) * 0.0065 + sin(ny * 29.0 + 0.8) * 0.0025;
        float dx = riftLocal.x - spine;

        float env = pow(clamp(1.0 - ny * ny, 0.0, 1.0), 1.15);
        float jagL = 0.78 + 0.22 * sin(ny * 17.0 + 1.3 - Time * 0.6) + 0.12 * cos(ny * 37.0 + 0.5);
        float jagR = 0.78 + 0.22 * sin(ny * 19.0 - 0.8 + Time * 0.5) + 0.12 * sin(ny * 41.0 - 1.1);
        float baseW = mix(0.0012, 0.098, pow(open, 1.15));
        float wL = baseW * env * jagL;
        float wR = baseW * env * jagR;

        float horizDist = (dx < 0.0) ? ((-dx) - wL) : (dx - wR);
        float vertCap = (abs(ny) - 1.0) * hMax;
        float dist = (abs(ny) < 1.0) ? max(horizDist, vertCap) : length(vec2(dx, vertCap));

        // 4a. Abyssal Deep-Purple Void Interior smoothly revealed as lips peel apart
        float interiorAlpha = smoothstep(0.04, 0.36, open);
        if (dist < 0.0 && interiorAlpha > 0.01) {
            float innerDepth = clamp(-dist / max(baseW * 0.72, 0.004), 0.0, 1.0);
            vec3 voidCore = vec3(0.020, 0.004, 0.052);
            vec3 voidMid  = vec3(0.065, 0.016, 0.145);
            vec3 voidLip  = vec3(0.240, 0.070, 0.440);
            vec3 interior = mix(voidLip, voidMid, smoothstep(0.0, 0.38, innerDepth));
            interior = mix(interior, voidCore, smoothstep(0.35, 1.0, innerDepth));

            float mistWave = sin(riftLocal.x * 24.0 + riftLocal.y * 12.0 - Time * 0.95) * cos(riftLocal.y * 18.0 + Time * 0.65);
            float mistVal = clamp(mistWave * 0.5 + 0.35, 0.0, 1.0) * (1.0 - innerDepth * 0.55);
            interior += vec3(0.14, 0.035, 0.28) * step(bayer, mistVal * 0.62);

            vec3 voidStars = pixelStar(pixCoord * 1.15 + vec2(31.0, 17.0), 8.0, 0.92, Time * 1.4) * vec3(0.86, 0.64, 1.0);
            interior += voidStars * (0.45 + 0.55 * open);

            sky = mix(sky, interior, interiorAlpha);
        }

        // 4b. Bayer-dithered deep-purple outer aura + subtle radial hyperspace rays during WarpTension
        float outDist = max(dist, 0.0);
        float rawAura = exp(-outDist * 14.0) * 0.65 + exp(-outDist * 38.0) * 0.55;
        if (WarpTension > 0.02) {
            float ang = atan(whDelta.y, whDelta.x);
            float warpRays = pow(0.5 + 0.5 * sin(ang * 14.0 - Time * 3.5), 5.0) * smoothstep(0.12, 0.55, whDist);
            rawAura += warpRays * WarpTension * 0.42;
        }
        float auraDither = floor(clamp(rawAura, 0.0, 1.35) * 10.0 + bayer * 0.65) * 0.10;
        vec3 auraCol = mix(vec3(0.24, 0.06, 0.46), vec3(0.58, 0.22, 0.94), exp(-outDist * 20.0));
        float auraStrength = smoothstep(0.0, 0.40, crack) * (0.65 + 0.35 * open) * (1.0 + 0.65 * clamp(WarpTension, 0.0, 1.0));
        sky += auraCol * auraDither * auraStrength;

        // 4c. Razor-bright lilac tear lips, crisp edge filament & 3 short hairline fracture cracks
        float lipGlow = exp(-abs(dist) * 85.0);
        float edgeCore = exp(-abs(dist) * 210.0);
        float lipVis = smoothstep(0.0, 0.28, crack);
        sky += vec3(0.76, 0.42, 1.0) * lipGlow * 0.85 * lipVis;
        sky += vec3(0.96, 0.84, 1.0) * edgeCore * 0.95 * lipVis;

        float branchGlow = 0.0;
        branchGlow += hairlineCrack(riftLocal, vec2(0.015, hMax * 0.42), vec2(0.090, hMax * 0.42 + 0.065), 26.0, 1.1 - Time * 1.2);
        branchGlow += hairlineCrack(riftLocal, vec2(-0.018, -hMax * 0.36), vec2(-0.100, -hMax * 0.36 - 0.052), 24.0, 2.5 + Time * 1.0);
        branchGlow += hairlineCrack(riftLocal, vec2(-0.010, hMax * 0.68), vec2(-0.065, hMax * 0.68 + 0.048), 30.0, 0.4 - Time * 0.9);
        sky += vec3(0.84, 0.58, 1.0) * branchGlow * 0.90 * smoothstep(0.18, 0.68, crack);
    }

    // 5. Pixel-art golden crescent moon (dims gently as cosmic deep space takes over)
    vec2 sunCenter = vec2(0.78, 0.76) + vec2(CameraAngles.x * 0.10, CameraAngles.y * 0.08);
    vec2 sunDelta = (uv - sunCenter) * vec2(aspect, 1.0);
    float sunDist = length(sunDelta);

    float softHalo = exp(-sunDist * 7.5) * 0.20 + exp(-sunDist * 22.0) * 0.26;
    float disc = step(sunDist, 0.044);
    float cut = step(length(sunDelta - vec2(-0.015, 0.012)), 0.040);
    float crescent = clamp(disc - cut, 0.0, 1.0);
    float moonVis = 1.0 - cosmic * 0.45;

    sky += vec3(0.92, 0.66, 0.30) * softHalo * moonVis;
    sky = mix(sky, vec3(1.0, 0.89, 0.58), crescent * moonVis);

    fragColor = vec4(sky, 1.0) * vertexColor * ColorModulator;
}
