#version 150

uniform sampler2D DiffuseSampler;
uniform sampler2D DepthSampler;
uniform sampler2D HandDepthSampler;
uniform mat4 InverseProjection;
uniform mat4 InverseView;
uniform vec3 CameraPosition;
uniform vec2 OutSize;
uniform float Daylight;
uniform float Time;
uniform float Sunset;
uniform sampler2D WaterSampler;
uniform vec2 WaterOrigin;
const vec3 sunAxis = vec3(0.299844, 0.241922, -0.922806);
uniform float IrisPass;

in vec2 texCoord;
out vec4 fragColor;

// Keep helper names distinct from functions injected by Iris.
float qxRsHash(vec2 p) {
    vec3 h = fract(p.xyx * vec3(0.1031, 0.1030, 0.0973));
    h += dot(h, h.yzx + 33.33);
    return fract((h.x + h.y) * h.z);
}

float qxRsNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(qxRsHash(i), qxRsHash(i + vec2(1, 0)), f.x),
               mix(qxRsHash(i + vec2(0, 1)), qxRsHash(i + 1.0), f.x), f.y);
}

float qxRsLuma(vec3 c) {
    return dot(c, vec3(0.299, 0.587, 0.114));
}

const float qxRsTau = 6.28318530718;

// The wrist leads the outer feathers, relaxing into a shallow glide.
float qxRsBird(vec2 p, float span, float seed, float aa) {
    if (abs(p.x) > 1.25 * span + aa || abs(p.y) > 1.2 * span + aa) return 0.0;
    float beat = qxRsTau * fract(Time * ((4150.0 + floor(seed * 89.0)) / 3600.0)) + seed;
    float glide = smoothstep(-0.45, 0.52, sin(qxRsTau * Time / 7.5 + seed * 0.74));
    float bank = 0.15 * sin(qxRsTau * Time / 10.0 + seed);
    p /= span;
    aa /= span;
    float side = sign(p.x);
    float wrist = mix(0.13 + 0.36 * sin(beat), 0.25, glide);
    float tip = mix(0.06 + 0.62 * sin(beat - 0.78), 0.18, glide);
    float reach = 1.0 - 0.32 * tip * tip + side * (0.08 + bank * 0.42);
    float u = min(abs(p.x) / reach, 1.0);
    float arch = u * (tip + (4.0 * wrist - 2.0 * tip) * (1.0 - u));
    float width = (0.106 + 0.036 * smoothstep(0.0, 0.35, u)) * (1.0 - u * u);
    float wing = max(abs(p.y - bank * p.x - arch) - width, abs(p.x) - reach);
    float body = length((p + vec2(0.0, 0.044)) * vec2(0.65, 1.0)) - 0.113;
    return 1.0 - smoothstep(-aa, aa, min(wing, body));
}

// Select the nearest group on each circular route. Cell boundaries lie in
// empty sky and every frequency completes an integer number of cycles/hour.
float qxRsFlight(vec2 angle, float farGroup, float aa) {
    float count = 4.0 - farGroup;
    float turns = mix(24.0, -16.0, farGroup);
    float cell = count * (angle.x / qxRsTau - turns * (Time / 3600.0)) + mix(0.08, -0.31, farGroup);
    float index = floor(cell + 0.5);
    float dx = (cell - index) * (qxRsTau / count);
    if (abs(dx) > 0.39) return 0.0;
    float seed = mod(index, count) + 4.0 * farGroup;
    float drift = qxRsTau * Time / 40.0 + seed * 2.31;
    float height = 0.292 + 0.070 * farGroup + 0.041 * sin(drift) + 0.019 * cos(2.0 * drift + seed);
    if (abs(angle.y - height) > 0.14) return 0.0;
    float flock = 0.0;
    for (int j = 0; j < 4; ++j) {
        if (j == 3 && mod(seed, 3.0) > 0.5) break;
        float id = float(j);
        float phase = 1.83 * id + 0.81 * seed;
        float span = (0.028 - 0.0044 * id) * (1.0 - 0.44 * farGroup);
        float along = 0.131 - 0.104 * id - 0.009 * id * id + 0.024 * sin(drift + phase);
        float rise = (j == 1 ? 0.053 : -0.013 * id) + 0.014 * sin(phase + drift * 3.0)
                   + 0.004 * sin(qxRsTau * Time / 3.6 + phase);
        vec2 p = vec2(dx * (1.0 - 2.0 * farGroup) - along, angle.y - height - rise);
        flock = max(flock, (0.93 - 0.08 * id - 0.23 * farGroup) * qxRsBird(p, span, phase, aa));
    }
    return flock;
}

// Asymmetric masses of the north-facing scroll, in angular coordinates.
float qxRsPeak(float az, float summit, float left, float right) {
    float d = az - summit;
    float t = max(0.0, 1.0 - abs(d) / (d < 0.0 ? left : right));
    return t * (0.68 + 0.32 * t);
}

float qxRsRange(float a, int layer) {
    if (layer == 0) return 0.183 + max(max(0.31 * qxRsPeak(a, -0.34, 0.49, 0.37),
                                         0.236 * qxRsPeak(a, -0.22, 0.22, 0.38)),
                                     max(0.318 * qxRsPeak(a, 0.75, 0.29, 0.51),
                                         0.252 * qxRsPeak(a, 0.91, 0.28, 0.39)));
    if (layer == 1) return 0.139 + max(max(0.25 * qxRsPeak(a, -0.79, 0.44, 0.53),
                                         0.292 * qxRsPeak(a, -0.43, 0.32, 0.28)),
                                     max(0.217 * qxRsPeak(a, 0.64, 0.26, 0.32),
                                         0.113 * qxRsPeak(a, 0.10, 0.25, 0.29)));
    if (layer == 2) return 0.091 + max(max(0.286 * qxRsPeak(a, -0.93, 0.42, 0.55),
                                         0.193 * qxRsPeak(a, -0.63, 0.18, 0.48)),
                                     max(0.134 * qxRsPeak(a, 0.29, 0.47, 0.23),
                                         0.196 * qxRsPeak(a, 0.87, 0.32, 0.46)));
    if (layer == 3) return 0.048 + max(max(0.224 * qxRsPeak(a, -0.76, 0.59, 0.38),
                                         0.145 * qxRsPeak(a, 0.13, 0.41, 0.46)),
                                     max(0.164 * qxRsPeak(a, 0.48, 0.22, 0.20),
                                         0.281 * qxRsPeak(a, 1.03, 0.55, 0.36)));
    return 0.006 + max(max(0.248 * qxRsPeak(a, -1.02, 0.34, 0.53),
                           0.143 * qxRsPeak(a, -0.13, 0.24, 0.42)),
                       max(0.118 * qxRsPeak(a, 0.39, 0.29, 0.24),
                           0.213 * qxRsPeak(a, 0.89, 0.31, 0.56)));
}

// Broken horizontal brush marks: one independently spaced dash per cell.
float qxRsDash(vec2 p, float width) {
    p.x += qxRsHash(vec2(floor(p.y), 17.0));
    vec2 cell = floor(p);
    float seed = qxRsHash(cell);
    vec2 v = abs(fract(p) - vec2(0.5, 0.22 + 0.56 * seed));
    float end = 0.09 + 0.38 * qxRsHash(cell + 71.0);
    return (1.0 - smoothstep(end - 0.045, end, v.x)) *
           (1.0 - smoothstep(0.02, width, v.y)) * smoothstep(0.28, 0.55, seed);
}

vec3 qxRsScroll(vec3 ray, float aa, vec3 paper, vec3 ink, float day) {
    float el = asin(clamp(ray.y, -1.0, 1.0));
    if (el > 0.91 || el < -0.15) return paper;
    float az = atan(ray.x, -ray.z);
    vec2 angle = vec2(az, el);
    vec2 compass = normalize(ray.xz);
    // North is -Z. Chord length gives a circular 6 degree cap on the sphere.
    vec3 axis = sunAxis;
    float disc = 1.0 - smoothstep(0.104672 - aa, 0.104672 + aa, length(ray - axis));
    vec3 pigment = mix(vec3(0.95, 0.925, 0.817), vec3(0.665, 0.249, 0.238), day);
    // Warm washes stay behind the ridges; preserve cool ink on the near hills.
    float glow = exp(-2.8 * length(ray - axis));
    float band = exp(-5.4 * abs(el - 0.18));
    float silk = qxRsNoise(vec2(compass.x * 4.0 + compass.y, el * 36.0));
    float warmth = day * (0.62 + 0.35 * Sunset);
    vec3 dusk = mix(vec3(0.77, 0.62, 0.65), vec3(1.0, 0.62, 0.39), band);
    dusk = mix(dusk, vec3(1.0, 0.865, 0.56), smoothstep(0.28, 0.84, glow));
    vec3 sky = mix(paper, dusk, warmth * (0.30 + 0.46 * band + 0.24 * glow + 0.15 * (silk - 0.5)));
    sky += vec3(0.09, 0.038, 0.01) * glow * day;
    pigment = mix(pigment, vec3(0.98, 0.255, 0.108), day * (0.56 + 0.38 * Sunset));
    vec3 scroll = mix(sky, pigment, disc);

    if (el < 0.53) {
        float grain = qxRsHash(floor(angle * 980.0)) - 0.5;
        float strokes = qxRsDash(angle * vec2(5.5, 128.0), 0.19);
        float edge = smoothstep(0.94, 1.37, abs(az));
        float cloud = qxRsNoise(vec2(compass.x * 5.0 + compass.y * 3.0, el * 43.0));
        // Warp a circular coordinate for continuous slanting dry brush marks.
        // Share the bristles across washes, with stronger relief up close.
        float fold = qxRsNoise(compass * 17.0 + el * 8.0);
        // Vary stroke direction between outcrops and break up the ends of the ink.
        float slant = (fold - 0.5) * 0.064 + 0.009 * (cloud - 0.5);
        vec2 brush = compass + vec2(-compass.y, compass.x) * slant;
        float rockFace = qxRsNoise(brush * 42.0 + compass * (el * 13.0));
        float bristle = qxRsNoise(brush * 186.0 + compass * (el * 29.0));
        float dry = smoothstep(0.48, 0.80, bristle + 0.24 * grain) * smoothstep(0.27, 0.76, rockFace);
        for (int i = 0; i < 5; ++i) {
            float k = float(i);
            float foot = 0.126 - 0.047 * k + 0.019 * (cloud - 0.5) + 0.010 * sin(az * 8.0 + k * 4.2);
            if (el < foot - 0.044 || el > 0.53 - k * 0.048) continue;
            vec2 offset = vec2(27.1, 13.7) * k;
            float ridge = qxRsRange(az, i);
            if (edge > 0.0) {
                float mass = qxRsNoise(compass * (3.4 + 0.76 * k) + offset);
                ridge = mix(ridge, 0.19 - 0.047 * k + (0.33 - k * 0.017) * mass * mass, edge);
            }
            // Fractured shoulders at three scales, independent of elevation.
            float spur = qxRsNoise(compass * (18.2 + k * 1.31) + offset);
            ridge += 0.081 * (spur - 0.5) + 0.043 * (qxRsNoise(compass * 56.0 - offset) - 0.5)
                   + 0.020 * (qxRsNoise(compass * 177.0 + offset) - 0.5) + 0.005 * grain;
            ridge -= 0.8 * max(0.0, ridge - (0.497 - k * 0.048));
            float cover = 1.0 - smoothstep(ridge - aa, ridge + aa, el);
            float down = clamp((ridge - el) / max(0.035, ridge - foot), 0.0, 1.0);
            float wash = down + 0.15 * (fold - 0.5) + 0.09 * grain;
            float density = (0.122 + k * 0.129) * (1.0 - 0.65 * smoothstep(0.27, 1.02, wash));
            density *= 0.95 + (0.12 + 0.052 * k) * (rockFace - 0.5) + 0.093 * grain;
            density *= 1.0 - (0.045 + 0.060 * k) * dry * smoothstep(0.02, 0.29, down);
            float mist = 1.0 - smoothstep(0.0, 0.044, abs(el - foot));
            vec3 haze = mix(paper, sky, 0.89 - 0.13 * k);
            scroll = mix(scroll, mix(haze, ink, density), cover * smoothstep(foot - 0.012, foot + 0.016, el));
            scroll = mix(scroll, haze, mist * (0.21 + 0.26 * cloud + 0.55 * strokes) * (1.0 - disc));
        }
    }
    if (el > 0.09) {
        float birds = max(qxRsFlight(angle, 0.0, aa), qxRsFlight(angle, 1.0, aa));
        scroll = mix(scroll, ink, birds);
    }
    return mix(scroll, paper, max(smoothstep(0.39, 0.91, el), 1.0 - smoothstep(-0.15, -0.06, el)));
}

// Depth is affine on a projected plane. Second differences pick out creases
// and silhouettes without drawing a grid across oblique roofs or canal water.
vec2 qxRsTap(vec2 uv, vec2 halfPx) {
    uv = clamp(uv, halfPx, 1.0 - halfPx);
    return vec2(texture(DepthSampler, uv).r, qxRsLuma(texture(DiffuseSampler, uv).rgb));
}

float waterLevel(vec2 p) {
    vec2 uv = floor(p - WaterOrigin);
    if (any(lessThan(uv, vec2(0))) || any(greaterThanEqual(uv, vec2(textureSize(WaterSampler, 0))))) return -10000.0;
    return texelFetch(WaterSampler, ivec2(uv), 0).r;
}

// Interpolate occupancy, not heights: the missing-water sentinel is not a depth.
float bankWash(vec2 p, float h) {
    vec2 cell = floor(p - 0.5) + 0.5;
    vec2 f = smoothstep(vec2(0), vec2(1), p - cell);
    vec4 levels = vec4(waterLevel(cell), waterLevel(cell + vec2(1,0)),
                       waterLevel(cell + vec2(0,1)), waterLevel(cell + vec2(1)));
    vec4 dry = step(vec4(0.1), abs(levels - h));
    return mix(mix(dry.x, dry.y, f.x), mix(dry.z, dry.w, f.x), f.y);
}

// One call paints a loose family of tapered strokes. Offset rows instead of
// scrolling a texture, so the tips stay attached to the same patch of river.
float waterBrush(vec2 uv, float aa, float grain, float seed) {
    float row = floor(uv.y);
    uv.x += qxRsHash(vec2(row, seed)) * 6.0;
    vec2 id = floor(uv) + seed;
    float r = qxRsHash(id), k = qxRsHash(id + 7.3);
    vec2 v = fract(uv) - 0.5;
    float x = v.x / (0.18 + 0.30 * k);
    float belly = max(0.0, 1.0 - x * x);
    float bend = (r - 0.45) * 0.23 * belly + (k - 0.5) * 0.16 * x;
    float y = v.y - (k - 0.5) * 0.28 - bend - 0.028 * sin(x * 4.0 + r * 9.0);
    float width = (0.012 + 0.032 * r) * belly * (0.87 + 0.34 * grain);
    float gap = 0.084 + 0.09 * r;
    float d = abs(y);
    float split = smoothstep(0.13, 0.54, abs(x + 0.62 - k));
    if (k > 0.34) d = min(d, abs(y + gap + x * 0.053) * 1.6 + 0.006 + 0.085 * split);
    if (r > 0.70) d = min(d, abs(y - gap * 0.76 + 0.035 * x) * 2.0 + 0.01 + 0.09 * (1.0 - split));
    float tip = smoothstep(0.0, 0.24, belly);
    float dry = smoothstep(0.22, 0.49, grain + 0.11 * belly - 0.12 * k);
    return tip * dry * smoothstep(0.12, 0.39, r) * (1.0 - smoothstep(width - aa, width + aa, d))
           * min(1.0, width / aa) * (1.0 - smoothstep(0.06, 0.19, aa));
}

// Sparse broken rings. Keep each event inside its own world-space cell.
float rippleInk(vec2 q, float footprint) {
    vec2 grid = q / 4.6;
    vec2 cell = floor(grid);
    float seed = qxRsHash(cell + 17.4);
    float age = fract(Time / 10.0 + seed);
    float fade = smoothstep(0.0, 0.045, age) * (1.0 - smoothstep(0.09, 0.34, age));
    if (fade <= 0.0 || footprint > 0.075) return 0.0;
    vec2 delta = 4.6 * (fract(grid) - 0.5) - 1.65 * (vec2(qxRsHash(cell + 1.8), qxRsHash(cell - 2.4)) - 0.5);
    float radius = length(delta);
    float front = 0.04 + 1.22 * (1.0 - exp(-4.3 * age));
    float gap = radius - front + 0.055 * (qxRsNoise(delta * 4.0 + cell) - 0.5);
    float aa = max(0.018, footprint * 0.74);
    float edge = abs(gap);
    float arcs = smoothstep(0.36, 0.74, qxRsNoise(delta * 3.1 + cell));
    return fade * arcs * (1.0 - smoothstep(0.006, 0.016 + aa, edge)) * (1.0 - smoothstep(0.025, 0.075, footprint));
}

vec3 river(vec3 ray, float t, float h, vec3 ink, vec3 paper, float day, float luma) {
    vec2 p = CameraPosition.xz + ray.xz * t;
    vec2 north = normalize(sunAxis.xz);
    vec2 q = vec2(dot(p, vec2(-north.y, north.x)), dot(p, north));
    float footprint = t / max(0.025, -ray.y) / OutSize.y;
    float wash = qxRsNoise(q * vec2(0.34, 0.63));
    float bleed = qxRsNoise(q * vec2(1.3, 3.2));
    float grain = qxRsNoise(q * vec2(6.7, 21.0));
    float pulse = sin(Time * qxRsTau / 8.0 + wash * 6.0);
    vec2 bank = p + vec2(bleed - 0.5, wash - 0.5) * 0.65;
    float shore = 0.0;
    for (int i = 0; i < 4; i++) {
        vec2 axis = i == 0 ? vec2(1,0) : i == 1 ? vec2(-1,0) : i == 2 ? vec2(0,1) : vec2(0,-1);
        shore = max(shore, 0.60 * bankWash(bank + axis * 0.62, h)
                         + 0.40 * bankWash(bank + axis * (1.42 + wash), h));
    }
    float near = 1.0 - smoothstep(31.0, 58.0, t);
    shore *= near * (0.63 + 0.28 * bleed + 0.09 * grain);
    // Leave the paper exposed in the channel. Pool pale blue ink at the banks.
    vec3 blueInk = mix(ink, vec3(0.235, 0.34, 0.35), 0.80 * day);
    float pool = smoothstep(0.27, 0.76, 0.72 * wash + 0.28 * bleed);
    float eddy = qxRsNoise(q * vec2(0.64, 2.8) + 2.5 * wash);
    float stain = smoothstep(0.25, 0.69, eddy + 0.23 * bleed);
    float density = 0.095 + 0.145 * pool + shore * (0.44 + 0.29 * stain);
    density += 0.16 * smoothstep(0.48, 0.80, wash) * stain;
    density += 0.105 * (1.0 - smoothstep(0.035, 0.24, luma)) * (0.4 + shore);
    vec3 paint = mix(paper, blueInk, min(0.91, density + 0.17 * (1.0 - day)));
    float breeze = sin(1.7 * q.x + 3.3 * q.y + Time * qxRsTau / 5.0 + 1.4 * wash);
    // At arm's length replace enlarged calligraphic marks with feathered
    // pigment. Keep the fine wash fixed in the same world frame as the lines.
    float closeUp = 1.0 - smoothstep(2.4, 8.5, t);
    vec2 fibre = vec2(q.x + 0.12 * eddy, q.y + 0.21 * wash + 0.056 * bleed + 0.015 * breeze);
    float wet = qxRsNoise(fibre * vec2(2.8, 8.5) + 0.09 * pulse);
    float dryEdge = qxRsNoise(fibre * vec2(8.7, 26.0) + 1.3 * wet);
    float stainEdge = smoothstep(0.47, 0.81, wet * 0.71 + dryEdge * 0.29);
    paint = mix(paint, blueInk, closeUp * (0.035 + 0.13 * stainEdge) * (0.43 + 0.57 * eddy));
    vec2 stroke = q + vec2(0.022 * pulse, 0.13 * wash + 0.035 * bleed + 0.024 * pulse + 0.018 * breeze);
    stroke.y += closeUp * (0.044 * wet + 0.012 * dryEdge);
    float lines = waterBrush(stroke / vec2(2.85, 0.86), max(0.007 + 0.023 * closeUp, footprint), grain, 3.1);
    float wisps = waterBrush(stroke / vec2(1.32, 0.46) + 11.6, max(0.009, footprint * 1.9), grain, 43.7);
    float marks = max(lines, wisps * 0.63) * (0.36 + 0.45 * pool + 0.19 * shore);
    marks *= mix(1.0, 0.04 + 0.15 * stainEdge, closeUp);
    paint = mix(paint, ink, marks * (0.52 + 0.09 * pulse + 0.055 * breeze));
    paint = mix(paint, blueInk, (0.24 - 0.115 * closeUp) * rippleInk(q, footprint) * (1.0 - 0.65 * shore));
    float facing = dot(normalize(ray.xz + vec2(0.00001)), north);
    float light = day * exp(-4.2 * abs(-ray.y - sunAxis.y)) * (1.0 - 0.85 * shore);
    float path = light * smoothstep(0.963, 0.998, facing);
    float flecks = qxRsDash(stroke * vec2(1.18, 5.3), 0.17) * (1.0 - smoothstep(0.04, 0.14, footprint));
    vec3 vermilion = mix(vec3(0.82, 0.27, 0.15), vec3(1.0, 0.75, 0.39), bleed);
    paint = mix(paint, vec3(0.99, 0.71, 0.49), 0.23 * light * smoothstep(0.74, 1.0, facing));
    float glint = mix(max(flecks, lines), 0.34 * stainEdge, closeUp);
    return mix(paint, vermilion, path * glint * (0.67 + 0.18 * breeze));
}

vec3 qxRsTown(vec3 src, float depth, vec3 ray, float dist, vec3 paper, vec3 ink, float day) {
    if (ray.y < -0.005) {
        vec3 hit = CameraPosition + dist * ray;
        float h = waterLevel(hit.xz);
        // Iris may retain the bed or displace the water mesh. Validate the
        // ray/plane intersection instead of using the bed's XZ as a mask.
        if (h < -9999.0) h = waterLevel(CameraPosition.xz);
        float tolerance = mix(0.025, 0.19, IrisPass);
        if (h > -9999.0 && CameraPosition.y > h && hit.y <= h + tolerance) {
            float t = (h - CameraPosition.y) / ray.y;
            if (abs(waterLevel(CameraPosition.xz + ray.xz * t) - h) < 0.02)
                return river(ray, t, h, ink, paper, day, qxRsLuma(src));
        }
    }
    vec2 px = 1.0 / max(OutSize, vec2(1.0));
    vec2 stride = px * max(1.0, floor(OutSize.y / 900.0 + 0.5));
    vec2 a = qxRsTap(texCoord - vec2(stride.x, 0), 0.5 * px);
    vec2 b = qxRsTap(texCoord + vec2(stride.x, 0), 0.5 * px);
    vec2 c = qxRsTap(texCoord - vec2(0, stride.y), 0.5 * px);
    vec2 d = qxRsTap(texCoord + vec2(0, stride.y), 0.5 * px);
    float lum = qxRsLuma(src);
    vec2 center = vec2(depth, lum);
    vec2 bend = max(abs((a - center) + (b - center)), abs((c - center) + (d - center)));
    float rel = bend.x / max(0.000035, 1.0 - depth);
    float line = smoothstep(0.035, 0.15, rel);
    float darkSide = max(max(a.y, b.y), max(c.y, d.y)) - lum;
    float detail = smoothstep(0.12, 0.36, darkSide) * smoothstep(0.08, 0.24, bend.y);
    float mean = (a.y + b.y + c.y + d.y) * 0.25;
    float value = mix(lum, mean, 0.36 * (1.0 - smoothstep(0.04, 0.17, abs(mean - lum))));
    value *= mix(1.40, 1.0, day) * mix(1.0, 1.045, IrisPass);
    // Reserve the low steps for tile and timber; sunlit plaster goes to bare paper.
    float tone = 0.053 + 0.113 * smoothstep(0.066, 0.154, value)
                       + 0.195 * smoothstep(0.207, 0.299, value)
                       + 0.284 * smoothstep(0.333, 0.433, value)
                       + 0.346 * smoothstep(0.461, 0.596, value);
    tone = mix(tone, min(1.0, value * 1.44), 0.17);
    // Vanilla distance fog brightens even the dark pagoda. Keep far silhouettes
    // in the middle ink steps instead of losing the roofs against bare paper.
    float farInk = smoothstep(25.0, 84.0, dist) * day;
    float roof = smoothstep(74.0, 86.0, CameraPosition.y + dist * ray.y);
    float compression = mix(0.52, 0.13, IrisPass) + 0.31 * roof;
    tone = mix(tone, 0.13 + 0.27 * value, farInk * compression);
    tone += (1.0 - day) * (1.0 - tone) * (0.11 + 0.15 * smoothstep(0.06, 0.37, value));
    vec3 paint = mix(ink, paper, tone);
    float red = smoothstep(0.10, 0.31, src.r - max(src.g, src.b)) * smoothstep(0.24, 0.60, src.r);
    paint = mix(paint, vec3(0.86, 0.225, 0.135) * (0.34 + 0.72 * src.r), 0.91 * red);

    float contour = max(line * 0.86, detail * 0.64);
    paint = mix(paint, ink, contour * (1.0 - 0.45 * smoothstep(36.0, 110.0, dist)));
    // Fog is pigment dilution, not transparency into the painted sky.
    float fog = 0.15 * smoothstep(14.0, 58.0, dist) + 0.48 * smoothstep(56.0, 170.0, dist);
    return mix(paint, paper, fog);
}

void main() {
    vec4 src = texture(DiffuseSampler, texCoord);
    // A D24 clear is exactly 1.0. Even 0.9999 can be real distant geometry.
    ivec2 size = textureSize(DepthSampler, 0);
    float depth = texelFetch(DepthSampler, clamp(ivec2(texCoord * vec2(size)), ivec2(0), size - 1), 0).r;
    vec4 view = InverseProjection * vec4(texCoord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec3 ray = normalize(mat3(InverseView) * view.xyz);
    float aa = max(0.00015, 0.72 * max(length(dFdx(ray)), length(dFdy(ray))));
    float dist = length(view.xyz) / max(0.000001, abs(view.w));
    if (IrisPass > 0.5) {
        ivec2 handSize = textureSize(HandDepthSampler, 0);
        ivec2 handPixel = clamp(ivec2(texCoord * vec2(handSize)), ivec2(0), handSize - 1);
        float handDepth = texelFetch(HandDepthSampler, handPixel, 0).r;
        if (handDepth + 0.0001 < depth) {
            vec4 hand = InverseProjection * vec4(texCoord * 2.0 - 1.0, handDepth * 2.0 - 1.0, 1.0);
            float handDist = length(hand.xyz) / max(0.000001, abs(hand.w));
            if (handDist < 1.5 && handDist < 0.90 * dist) {
                fragColor = src;
                return;
            }
        }
    }
    if (depth < 1.0 && (depth < 0.56 || dist < 0.30)) {
        fragColor = src;
        return;
    }
    float day = max(smoothstep(0.0, 0.42, Daylight), Sunset);
    vec3 paper = mix(vec3(0.392, 0.409, 0.445), vec3(0.940, 0.925, 0.890), day);
    vec3 ink = mix(vec3(0.035, 0.038, 0.051), vec3(0.085, 0.084, 0.090), day);
    vec3 color;
    if (depth == 1.0) {
        color = qxRsScroll(ray, aa, paper, ink, day);
    } else {
        color = qxRsTown(src.rgb, depth, ray, dist, paper, ink, day);
    }
    vec2 pixel = gl_FragCoord.xy;
    float fiber = 0.020 * (qxRsHash(pixel) - 0.5) + 0.012 * (qxRsNoise(pixel * vec2(0.17, 0.43)) - 0.5);
    fragColor = vec4(clamp(color + fiber * (0.5 + day * 0.5), 0.0, 1.0), src.a);
}
