#version 150

#define SRE_PI 3.1415926535897932

uniform sampler2D DepthSampler;
uniform sampler2D OpaqueDepthSampler;
uniform int HasOpaqueDepth;

uniform float Time;
uniform float Intensity;
uniform vec4 ColorModulator;

uniform vec3 SreVoidA;
uniform vec3 SreVoidB;
uniform vec3 SreNebA;
uniform vec3 SreNebB;
uniform vec3 SreNebC;
uniform vec3 SreHaloColor;
uniform vec3 SreBandDir;
uniform vec4 SreParams0;
uniform vec4 SreParams1;
uniform vec4 SreParams2;
uniform float SreMeteorStr;
uniform vec4 SreTaiji;
uniform vec4 SreMode;

#moj_import <sre_qingxi_sky.glsl>
#moj_import <sre_starfield.glsl>

in vec2 texCoord;
in vec3 worldRay;
out vec4 fragColor;

vec3 diskSample(vec3 ray, vec3 center, vec3 diskN, vec3 basisX, vec3 basisY,
                float rIn, float rOut, float brightness, float texAmount, float time) {
    float dn = dot(ray, diskN);
    if (abs(dn) < 0.03) return vec3(0.0);
    float t = dot(center, diskN) / dn;
    if (t <= 0.0) return vec3(0.0);
    vec3 q = t * ray - center;
    float r = length(q);
    if (r < rIn || r > rOut) return vec3(0.0);
    float s = (r - rIn) / max(rOut - rIn, 1e-4);

    float ang = atan(dot(q, basisY), dot(q, basisX)) + s * 5.0 + time * 0.12;
    float tex = fbm(vec3(cos(ang) * 2.2, sin(ang) * 2.2, s * 3.5));
    vec3 c = mix(SreNebA, SreNebB, pow(s, 0.65));

    vec3 vel = cross(diskN, q / max(r, 1e-4));
    float dop = clamp(dot(vel, ray), -1.0, 1.0);
    float b = brightness * (1.0 + 0.6 * dop) * clamp(0.45 / abs(dn), 0.0, 2.2);
    b *= mix(1.0, 0.5 + 1.0 * tex, texAmount);
    return c * b;
}

vec3 computeSkyboxColor(vec3 dir) {
    if (SreMode.x > 5.5 && SreMode.x < 6.5) {
        return qxRsSky(dir);
    }
    if (SreTaiji.x > 0.5) {
        float ang = atan(dir.z, dir.x) + SreTaiji.z;
        float u = ang / SRE_PI;
        float v = asin(clamp(dir.y, -1.0, 1.0)) / (SRE_PI * 0.5);
        vec2 p = vec2(u, v) / max(SreTaiji.y, 0.05);
        float r = length(p);
        float aa = max(fwidth(r), 0.002) * (1.0 + SreTaiji.w * 40.0);
        float white = ((p.y > 0.0) != (p.x > 0.0)) ? 1.0 : 0.0;
        float d1 = length(p - vec2(0.5, 0.0));
        float d2 = length(p - vec2(-0.5, 0.0));
        white = mix(white, 0.0, 1.0 - smoothstep(0.5 - aa, 0.5 + aa, d1));
        white = mix(white, 1.0, 1.0 - smoothstep(0.5 - aa, 0.5 + aa, d2));
        float inCircle = 1.0 - smoothstep(1.0 - aa, 1.0 + aa, r);
        vec3 c = mix(SreVoidA, SreVoidB, white);
        return mix(SreVoidA, c, inCircle);
    }

    if (SreMode.x > 0.5 && SreMode.x < 1.5) {
        return sreCloudGlow(dir);
    }

    if (SreMode.x > 1.5 && SreMode.x < 2.5) {
        vec3 D = normalize(SreBandDir);
        float cosT = dot(dir, D);
        float theta = acos(clamp(cosT, -1.0, 1.0));
        float rh = max(SreParams0.x, 0.004);
        float tilt = SreParams0.y;
        float rIn = SreParams0.z;
        float rOut = SreParams0.w;
        float starScale = SreParams1.x;
        float diskStr = SreParams1.y;
        float diskTex = SreParams1.z;
        float lensStr = SreParams2.z;
        float ringStr = SreParams2.w;

        vec3 disk = vec3(0.0);
        vec3 diskL = vec3(0.0);
        if (sreDiskInReach(cosT, rOut)) {
            vec3 upv = abs(D.y) < 0.92 ? vec3(0.0, 1.0, 0.0) : vec3(1.0, 0.0, 0.0);
            vec3 bx = normalize(cross(upv, D));
            vec3 by = cross(D, bx);
            vec3 N = normalize(D * cos(tilt) + by * sin(tilt));
            vec3 dirP = 2.0 * cosT * D - dir;
            diskL = diskSample(dirP, D, N, bx, by, rIn, rOut, diskStr, diskTex, Time);
            if (theta >= rh) {
                disk = diskSample(dir, D, N, bx, by, rIn, rOut, diskStr, diskTex, Time);
            }
        }
        // Iris 的视界内保留镜像盘弧，不再生成被覆盖的背景星点。
        if (theta < rh) return diskL;

        float zen = clamp(dir.y * 0.5 + 0.5, 0.0, 1.0);
        vec3 col = mix(SreVoidA, SreVoidB, zen);
        float bend = clamp(1.0 - theta / (rh * 7.0), 0.0, 1.0);
        vec3 lensed = normalize(mix(dir, D, bend * bend * 0.6));
        vec3 stars = starLayer(lensed, starScale, 0.93, 4.5)
                   + starLayer(lensed + vec3(0.17, 0.41, 0.29), starScale * 1.81, 0.93, 5.5) * 0.76;
        col += stars * (1.0 + bend * 1.8);

        col += disk + diskL * 0.85;
        float erX = (theta - rh * 1.25) / (rh * 0.55);
        col += SreNebC * exp(-erX * erX) * lensStr * 0.8;
        float prX = (theta - rh * 1.03) / (rh * 0.11);
        col += SreHaloColor * exp(-prX * prX) * ringStr * 2.4;
        return col;
    }

    if (SreMode.x > 2.5 && SreMode.x < 3.5) {
        return sreWinterSky(dir, 7.0, 4.0, 1.0);
    }

    // 江南山水宣纸画卷天空（Iris 兼容路径）
    if (SreMode.x > 4.5 && SreMode.x < 5.5) {
        vec3 moonDir = normalize(SreBandDir);
        float zen = clamp(dir.y * 0.65 + 0.35, 0.0, 1.0);
        vec3 col = mix(SreVoidA, SreVoidB, smoothstep(0.0, 0.85, zen));
        float paperGrain = fbm(dir * 26.0) * 0.022 - 0.011;
        col += paperGrain;

        float drift = Time * 0.006;
        vec3 cloudCoordA = vec3(dir.x * 2.1 + drift, dir.y * 5.2, dir.z * 2.1 - drift * 0.6);
        vec3 cloudCoordB = vec3(dir.x * 4.4 - drift * 0.7, dir.y * 9.5 + 1.4, dir.z * 4.4 + drift * 0.4);
        float cA = fbm(cloudCoordA);
        float cB = fbm(cloudCoordB);
        float skyBand = smoothstep(0.02, 0.38, dir.y) * (1.0 - smoothstep(0.55, 0.94, dir.y));
        float cloudMask = clamp((cA * 0.68 + cB * 0.32 - 0.42) * 2.4 * SreParams0.w, 0.0, 1.0) * skyBand;
        vec3 inkCloud = mix(SreNebA, SreNebB, smoothstep(0.45, 0.76, cB));
        col = mix(col, inkCloud, cloudMask * 0.48);

        float mAng = acos(clamp(dot(dir, moonDir), -1.0, 1.0));
        float mR = max(SreParams2.x, 0.012);
        float moonCore = 1.0 - smoothstep(mR * 0.86, mR * 1.15, mAng);
        float moonHalo = exp(-mAng * 8.5) * SreParams2.y;
        col = mix(col, SreHaloColor, moonCore * 0.72 * (1.0 - cloudMask * 0.45));
        col += SreNebC * moonHalo * 0.22;

        float mistBand = 1.0 - smoothstep(-0.08, 0.24, dir.y);
        return clamp(mix(col, SreVoidA, mistBand * 0.88), 0.0, 1.0);
    }

    return sreStarfield(dir);
}

void main() {
    if (Intensity <= 0.001) {
        discard;
    }

    float frontDepth = texture(DepthSampler, texCoord).r;
    float opaqueDepth = (HasOpaqueDepth != 0) ? texture(OpaqueDepthSampler, texCoord).r : frontDepth;

    // 不透明地形/实体/手持物品位于前景时完全保留原画面，只在天空或透明玻璃后绘制
    if (opaqueDepth < 0.99995) {
        discard;
    }

    vec3 col = computeSkyboxColor(normalize(worldRay)) * ColorModulator.rgb;
    // 纯天空像素 100% 覆盖；透过玻璃穹顶/玻璃窗观察时保留约 24% 玻璃反光/着色层
    float glassFactor = (frontDepth >= 0.99995) ? 1.0 : 0.76;
    float alpha = clamp(Intensity, 0.0, 1.0) * glassFactor;
    fragColor = vec4(col, alpha);
}
