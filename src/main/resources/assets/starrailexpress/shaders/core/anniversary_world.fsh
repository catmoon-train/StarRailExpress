#version 150

uniform float Time;
uniform vec3 CameraPos;
uniform vec3 HeadlampPos;
uniform float CosmicProgress;
uniform vec3 WormholePos;
uniform vec4 ColorModulator;

in vec3 vWorldPos;
in vec2 vMatProps; // x = emissive [0..1], y = materialType (0=matte, 0.5=water, 1.0=brass/metal)
in vec4 vColor;

out vec4 fragColor;

float hash21(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float hash31(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

void main() {
    vec3 toCam = CameraPos - vWorldPos;
    float viewDist = length(toCam);
    vec3 viewDir = toCam / max(viewDist, 0.0001);

    // Exact per-fragment world normal oriented toward camera
    vec3 dx = dFdx(vWorldPos);
    vec3 dy = dFdy(vWorldPos);
    vec3 n = cross(dx, dy);
    float nLen = length(n);
    vec3 normal = nLen > 1e-6 ? (n / nLen) : vec3(0.0, 1.0, 0.0);
    if (dot(normal, viewDir) < 0.0) {
        normal = -normal;
    }

    float emissive = clamp(vMatProps.x, 0.0, 1.0);
    float matType = vMatProps.y;
    bool isWater = (matType > 0.35 && matType < 0.65);
    bool isMetal = (matType >= 0.75);

    // 16-texel-per-block Minecraft pixel grid
    vec3 texelPos = floor(vWorldPos * 16.0) / 16.0;
    float pixelNoise = hash31(texelPos) - 0.5;

    vec3 albedo = vColor.rgb;
    vec3 lit = albedo;

    float cosmic = clamp(CosmicProgress, 0.0, 1.0);

    if (isWater) {
        // Quantized 4x4 per-block pixel water tiles
        vec2 waterTile = floor(vWorldPos.xz * 4.0) / 4.0;
        float tPhase = floor(Time * 4.0) * 0.25;
        float w1 = hash21(waterTile + vec2(0.0, floor(tPhase * 2.0)));
        float w2 = hash21(waterTile * 0.5 + vec2(floor(tPhase), -floor(tPhase * 1.5)));
        float ripple = sin(waterTile.x * 1.3 + waterTile.y * 0.9 + Time * 1.8) * 0.5 + 0.5;

        // Calm night sea palette
        vec3 seaDeep = vec3(0.036, 0.048, 0.098);
        vec3 seaTile = mix(seaDeep, vec3(0.055, 0.072, 0.135), ripple * 0.55 + w1 * 0.25);

        // Subtle golden pixel reflection flecks beneath the train windows
        float underTrack = exp(-abs(waterTile.x) * 0.26);
        float zWindow = smoothstep(36.0, 22.0, waterTile.y) * smoothstep(-32.0, -14.0, waterTile.y);
        float shimmer = step(0.68, fract(w1 * 3.7 + ripple * 0.6)) * 0.55 + 0.25 * ripple;
        vec3 trainRefl = vec3(0.95, 0.74, 0.36) * underTrack * zWindow * shimmer * 0.42;

        // Subtle pixel star glints on water (dissolves gently with cosmic progress)
        float glint = step(0.965, w2 * ripple) * 0.45;
        lit = mix(seaTile + trainRefl + vec3(0.85, 0.82, 0.70) * glint,
                vec3(0.025, 0.018, 0.065), cosmic * 0.65);
    } else if (emissive > 0.5) {
        // Keep pitch-black void core pure black; give emissive rings/windows crisp pixel glow
        if (dot(albedo, vec3(1.0)) < 0.08) {
            lit = albedo;
        } else {
            lit = albedo * (1.06 + 0.08 * emissive + pixelNoise * 0.05);
        }
    } else {
        // Restrained pixel-texel surface variation & faint brick/panel seams
        float microVar = pixelNoise * (isMetal ? 0.05 : 0.09);
        vec3 blockCoord = fract(texelPos);
        float seam = 0.0;
        if (!isMetal && (blockCoord.y < 0.07 || blockCoord.x < 0.04 && abs(normal.x) < 0.5)) {
            seam = -0.04;
        }
        vec3 texAlbedo = clamp(albedo * (1.0 + microVar + seam), 0.0, 1.0);

        // Soft moonlight directional key + indigo sky hemisphere ambient
        vec3 moonDir = normalize(vec3(0.55, 0.70, -0.45));
        float diff = max(dot(normal, moonDir), 0.0);
        float hemi = normal.y * 0.5 + 0.5;
        vec3 ambient = mix(vec3(0.08, 0.09, 0.15), vec3(0.18, 0.22, 0.34), hemi);
        vec3 keyLight = vec3(0.98, 0.86, 0.66) * diff * 0.82;

        // Gentle warm spill near headlamp & train corridor
        float dHead = length(HeadlampPos - vWorldPos);
        float headAtten = exp(-dHead * 0.22) * max(0.0, dot(normal, normalize(HeadlampPos - vWorldPos)) * 0.5 + 0.5);

        vec3 trainNearest = vec3(0.0, 1.9, clamp(vWorldPos.z, -14.0, 31.0));
        float dTrain = length(trainNearest - vWorldPos);
        float trainGlow = exp(-dTrain * 0.30) * 0.38;

        // Stepped crisp pixel-style metallic highlight + gentle Fresnel
        vec3 halfVec = normalize(moonDir + viewDir);
        float specDot = max(dot(normal, halfVec), 0.0);
        float spec = isMetal
                ? (smoothstep(0.58, 0.74, specDot) * 0.38)
                : (pow(specDot, 16.0) * 0.08);
        float fresnel = pow(1.0 - max(dot(normal, viewDir), 0.0), 3.4);

        // Deep-purple Void Rift rim lighting (royal violet -> bright lilac edge -> subtle champagne-gold)
        vec3 whRim = vec3(0.0);
        if (cosmic > 0.01) {
            vec3 toWh = normalize(WormholePos - vWorldPos);
            float whDot = max(dot(normal, toWh), 0.0);
            vec3 riftViolet = vec3(0.56, 0.26, 0.98);
            vec3 riftLilac  = vec3(0.84, 0.62, 1.00);
            vec3 riftGold   = vec3(1.00, 0.86, 0.54);
            vec3 whTint = mix(mix(riftViolet, riftLilac, fresnel * 0.75 + 0.25), riftGold, whDot * 0.35);
            whRim = whTint * ((whDot * 0.44 + fresnel * 0.66) * cosmic * (isMetal ? 0.70 : 0.42));
        }

        lit = texAlbedo * (ambient + keyLight)
            + texAlbedo * vec3(1.0, 0.80, 0.44) * (headAtten * 0.65 + trainGlow)
            + vec3(0.50, 0.62, 0.82) * fresnel * (isMetal ? 0.22 : 0.10)
            + vec3(1.0, 0.88, 0.64) * spec
            + whRim;
    }

    // Horizon fog smoothly transitions into crisp deep cosmic void so distant wormhole retains high contrast
    float fogDist = max(0.0, viewDist - 22.0);
    float distFog = 1.0 - exp(-fogDist * mix(0.013, 0.0045, cosmic));
    float heightMist = exp(-max(0.0, vWorldPos.y + 8.5) * 0.26) * 0.28 * (1.0 - cosmic);
    float emissiveFogScale = (emissive > 0.5) ? (1.0 - cosmic * 0.92) * 0.28 : 0.94;
    float fog = clamp(distFog * emissiveFogScale + heightMist * (1.0 - emissive * 0.75), 0.0, 0.94);

    vec3 twilightFog = mix(vec3(0.072, 0.088, 0.160), vec3(0.185, 0.128, 0.085),
            clamp(0.42 - vWorldPos.y * 0.025, 0.0, 0.55));
    vec3 fogColor = mix(twilightFog, vec3(0.014, 0.018, 0.044), cosmic);
    lit = mix(lit, fogColor, fog);

    fragColor = vec4(lit, vColor.a) * ColorModulator;
}
