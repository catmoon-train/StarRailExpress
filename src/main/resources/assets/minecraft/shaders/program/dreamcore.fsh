#version 150

uniform sampler2D DiffuseSampler;
uniform float Strength;
uniform float Time;
uniform float Memory;
uniform vec2 InSize;
uniform vec2 OutSize;

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec2 p = texCoord * 2.0 - 1.0;
    float edge = smoothstep(0.16, 1.55, dot(p, p));
    float breath = 0.5 + 0.5 * sin(Time * 1.48);
    vec2 pixel = 2.0 / max(InSize + OutSize, vec2(2.0));
    vec2 drift = vec2(sin(p.y * 5.0 + Time), cos(p.x * 4.0 - Time * 0.7));
    vec2 uv = clamp(texCoord + pixel * drift * edge * Strength * 2.4, pixel, 1.0 - pixel);
    vec2 spread = p * pixel * Strength * (1.0 + edge * 4.0 + breath);
    vec4 center = texture(DiffuseSampler, uv);
    vec3 a = texture(DiffuseSampler, clamp(uv + spread, pixel, 1.0 - pixel)).rgb;
    vec3 b = texture(DiffuseSampler, clamp(uv - spread, pixel, 1.0 - pixel)).rgb;
    vec3 soft = (a + b + 2.0 * center.rgb) * 0.25;
    vec3 color = mix(center.rgb, soft, edge * Strength);
    color.rb = mix(color.rb, vec2(a.r, b.b), edge * Strength * 0.38);
    float light = dot(soft, vec3(0.2126, 0.7152, 0.0722));
    vec3 tint = mix(vec3(0.045, 0.028, 0.095), vec3(0.15, 0.078, -0.03), Memory);
    color = mix(color, vec3(light), Strength * (0.12 + 0.36 * Memory));
    color += Strength * (tint * (1.0 - light) + soft * light * light * 0.13);
    color *= 1.0 - edge * Strength * (0.37 + 0.05 * breath);
    fragColor = vec4(color, center.a);
}
