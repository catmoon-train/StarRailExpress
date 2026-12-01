#version 150

uniform float Time;
uniform vec3 CameraPos;
uniform vec3 HeadlampPos;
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

float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(
        mix(hash21(i), hash21(i + vec2(1.0, 0.0)), f.x),
        mix(hash21(i + vec2(0.0, 1.0)), hash21(i + vec2(1.0, 1.0)), f.x),
        f.y
    );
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

    vec3 albedo = vColor.rgb;
    vec3 lit = albedo;

    if (isWater) {
        // Multi-wave animated water ripple perturbation
        vec2 wp = vWorldPos.xz * 0.42;
        float w1 = vnoise(wp + vec2(0.0, Time * 1.15));
        float w2 = vnoise(wp * 2.15 + vec2(Time * 0.38, -Time * 1.65));
        float w3 = vnoise(wp * 4.4 - vec2(Time * 0.55, Time * 2.1));
        vec3 rippleN = normalize(vec3((w1 - w2) * 0.36, 1.0, (w2 - w3) * 0.36));

        vec3 moonDir = normalize(vec3(0.45, 0.62, -0.65));
        vec3 refl = reflect(-viewDir, rippleN);
        float fresnel = pow(1.0 - max(dot(rippleN, viewDir), 0.0), 3.4);

        // Sky reflection tint
        vec3 skyRefl = mix(vec3(0.05, 0.07, 0.16), vec3(0.28, 0.21, 0.16), clamp(refl.y * 0.5 + 0.5, 0.0, 1.0));
        float moonSpec = pow(max(dot(refl, moonDir), 0.0), 72.0) * 1.25;

        // Shimmering warm golden reflection corridor beneath train & viaduct
        float underTrack = exp(-abs(vWorldPos.x) * 0.22);
        float zWindow = smoothstep(38.0, 22.0, vWorldPos.z) * smoothstep(-35.0, -14.0, vWorldPos.z);
        float shimmer = pow(0.5 + 0.5 * sin(vWorldPos.z * 1.4 + Time * 4.2 + w1 * 5.0), 4.0);
        vec3 trainRefl = vec3(1.0, 0.78, 0.38) * underTrack * zWindow * (0.28 + 0.65 * shimmer);

        // Distant starlight glints on waves
        float glint = pow(max(0.0, w2 * w3), 5.5) * 2.4;

        lit = mix(albedo * 0.72, skyRefl, 0.42 + 0.52 * fresnel)
            + vec3(1.0, 0.86, 0.56) * moonSpec
            + trainRefl
            + vec3(0.95, 0.88, 0.72) * glint;
    } else if (emissive > 0.5) {
        // Emissive surfaces get a warm subtle core boost
        lit = albedo * (1.18 + 0.18 * emissive);
    } else {
        // Warm celestial moonlight key + midnight indigo sky hemisphere
        vec3 moonDir = normalize(vec3(0.58, 0.68, -0.46));
        float diff = max(dot(normal, moonDir), 0.0);
        float hemi = normal.y * 0.5 + 0.5;
        vec3 ambient = mix(vec3(0.07, 0.08, 0.14), vec3(0.16, 0.20, 0.34), hemi);
        vec3 keyLight = vec3(1.0, 0.86, 0.64) * diff * 0.92;

        // Dynamic warm point-light bounce along train corridor & headlamp
        float dHead = length(HeadlampPos - vWorldPos);
        float headAtten = exp(-dHead * 0.16) * max(0.0, dot(normal, normalize(HeadlampPos - vWorldPos)) * 0.65 + 0.35);

        vec3 trainNearest = vec3(0.0, 1.9, clamp(vWorldPos.z, -14.0, 31.0));
        float dTrain = length(trainNearest - vWorldPos);
        float trainGlow = exp(-dTrain * 0.24) * 0.58;

        // Fresnel rim highlight (cool starlight + warm brass edge)
        float fresnel = pow(1.0 - max(dot(normal, viewDir), 0.0), 3.0);
        vec3 rimCol = mix(vec3(0.32, 0.52, 0.86), vec3(0.98, 0.78, 0.42), isMetal ? 0.75 : 0.35);

        // Specular highlight
        vec3 halfVec = normalize(moonDir + viewDir);
        float shininess = isMetal ? 48.0 : 14.0;
        float specStrength = isMetal ? 1.15 : 0.16;
        float spec = pow(max(dot(normal, halfVec), 0.0), shininess) * specStrength;

        lit = albedo * (ambient + keyLight)
            + albedo * vec3(1.0, 0.80, 0.42) * (headAtten * 1.1 + trainGlow)
            + rimCol * fresnel * (isMetal ? 0.55 : 0.22)
            + vec3(1.0, 0.88, 0.62) * spec;
    }

    // Smooth exponential distance + low-altitude mist fog
    float fogDist = max(0.0, viewDist - 20.0);
    float distFog = 1.0 - exp(-fogDist * 0.0135);
    float heightMist = exp(-max(0.0, vWorldPos.y + 8.5) * 0.22) * 0.35;
    float fog = clamp(distFog * (emissive > 0.5 ? 0.42 : 0.95) + heightMist * (1.0 - emissive * 0.7), 0.0, 0.94);

    vec3 fogColor = mix(vec3(0.078, 0.092, 0.168), vec3(0.22, 0.15, 0.095),
            clamp(0.45 - vWorldPos.y * 0.03, 0.0, 0.6));
    lit = mix(lit, fogColor, fog);

    fragColor = vec4(lit, vColor.a) * ColorModulator;
}
