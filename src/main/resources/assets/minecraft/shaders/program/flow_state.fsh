#version 150

uniform sampler2D DiffuseSampler;
uniform vec2 OutSize;
uniform float Strength;
uniform float Time;

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec4 color = texture(DiffuseSampler, texCoord);
    float s = clamp(Strength, 0.0, 1.0);
    if (s <= 0.001) {
        fragColor = color;
        return;
    }

    // Smoothly darken surroundings around the screen center with a gentle pulse
    vec2 centered = texCoord - vec2(0.5);
    float aspect = OutSize.x / max(OutSize.y, 1.0);
    vec2 scaled = vec2(centered.x * aspect, centered.y);
    float dist = length(scaled);

    float pulse = 1.0 + 0.03 * sin(Time * 2.2);
    float vignette = smoothstep(0.12, 0.85, dist * pulse);

    // At full Strength: center stays partially visible (~0.38), outer ring drops to ~0.07
    float targetBrightness = mix(0.38, 0.07, vignette);
    float brightness = mix(1.0, targetBrightness, s);

    // Subtle cool-toned desaturation for deep focus / flow mood
    float luma = dot(color.rgb, vec3(0.299, 0.587, 0.114));
    vec3 coolDesat = mix(color.rgb, vec3(luma) * vec3(0.88, 0.94, 1.08), s * (0.28 + 0.35 * vignette));

    fragColor = vec4(coolDesat * brightness, color.a);
}
