#version 150

uniform sampler2D Sampler0;
uniform sampler2D Sampler1;
uniform vec3 Eye;
// 阵营、是否穹顶、场内秒数、动态亮度系数
uniform vec4 Surface;
in vec3 localPos;
in vec2 uv;
in vec4 tint;
out vec4 fragColor;

vec2 projectSky(vec3 p) {
    return .5 + .488 * p.xz / (1.0 + p.y);
}

// 反射光线与同一单位半球求交，摄像机平移时水中日轮和天际线也有相应视差。
vec3 mirror(vec3 dir, vec2 wave) {
    vec3 ray = reflect(dir, normalize(vec3(wave.x, 1.0, wave.y)));
    ray.y = abs(ray.y);
    float b = dot(localPos, ray);
    vec3 hit = localPos + ray * (sqrt(max(0.0, b*b + 1.0 - dot(localPos, localPos))) - b);
    return texture(Sampler1, projectSky(hit)).rgb;
}

vec3 water(vec3 dir, float time) {
    vec2 p = localPos.xz;
    float radial = length(p + vec2(.78, 0.0));
    vec3 wave = sin(vec3(109.0*p.x + 25.0*p.y - time*1.7,
                          203.0*p.x - 71.0*p.y + time*2.9,
                          170.0*radial - time*4.3));
    float ripple = dot(wave, vec3(.52, .31, .17)) + .24*sin(407.0*p.x + 53.0*p.y + wave.y*3.0);
    vec2 slope = vec2(ripple, wave.y*.42 + wave.z*.36) * (.009 + .027*Surface.w);
    vec3 base = texture(Sampler0, uv + slope*.043).rgb;
    vec3 wet = mirror(dir, slope);
    float fresnel = pow(1.0 - abs(dir.y), 3.0);
    float light = smoothstep(.66, 1.11, ripple) * Surface.w;
    vec3 glint = vec3(.38, .09, .055) * (light + .28*wave.z*wave.z*exp(-5.0*radial));
    return mix(base*.84, wet, .16 + .53*fresnel) + glint * (.27 + wet.r);
}

vec3 voidSky(float time) {
    vec3 hole = vec3(.8772685, .48, 0.0);
    vec3 p = normalize(localPos);
    float r = distance(p, hole);
    float theta = atan(p.y*.8772685 - p.x*.48, p.z);
    float twist = .016 * sin(1.3*time + r*6.0) * smoothstep(.14, .52, r);
    vec2 warped = uv + vec2(uv.y-.5, .5-uv.x) * twist;
    vec3 field = texture(Sampler0, warped).rgb;
    float spiral = sin(6.0*theta + r*8.0 + time*1.8);
    float filament = pow(.5 + .5*sin(29.0*theta + r*38.0 + time*5.0), 5.0);
    float ring = exp(-abs(r-.143)*134.0);
    float streams = filament*exp(-r*3.3)*smoothstep(.15,.26,r);
    return field*(1.0 + .073*Surface.w*spiral) + vec3(.27,.75,1.0)*Surface.w*(.51*ring + .24*streams);
}

void main() {
    vec3 dir = normalize(localPos - Eye);
    float time = Surface.z;
    bool shrine = Surface.x < 0.0;
    vec3 color;
    if (Surface.y > .5) {
        if (shrine) {
            float wind = sin(13.0*localPos.z + 27.0*localPos.y - time*.82);
            color = texture(Sampler0, uv + vec2(.00067*wind*Surface.w, 0.0)).rgb;
            color *= 1.0 + .035*Surface.w*wind;
        } else {
            color = voidSky(time);
        }
    } else if (shrine) {
        color = water(dir, time);
    } else {
        color = texture(Sampler0, uv).rgb;
        float veins = smoothstep(.27,.72,color.b);
        float flow = sin(38.0*length(localPos.xz-vec2(.88,0.0)) + time*3.6);
        color += (.08 + .18*veins) * mirror(dir, vec2(0.0));
        color += vec3(.04,.22,.33)*veins*(.5 + .5*flow*Surface.w);
    }
    fragColor = vec4(color*tint.rgb, tint.a);
}
