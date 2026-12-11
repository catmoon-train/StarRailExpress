#version 150

uniform float Time;
uniform float BeamRadius;
uniform vec3 PrimaryColor;
uniform vec3 SecondaryColor;
uniform vec4 ColorModulator;

in vec2 vUv;
in vec4 vColor;

out vec4 fragColor;

void main() {
    vec2 centered = vUv * 2.0 - 1.0;
    float dist = length(centered);
    if (dist > 1.0) {
        discard;
    }
    float core = exp(-dist * dist * 7.5);
    float ring = smoothstep(0.72, 0.86, dist) * (1.0 - smoothstep(0.86, 1.0, dist));
    float spokes = pow(abs(sin(atan(centered.y, centered.x) * 6.0 + Time * 1.4)), 18.0);
    float pulse = 0.92 + 0.08 * sin(Time * 5.0 - dist * 8.0);
    vec3 color = mix(PrimaryColor, SecondaryColor, core);
    color += SecondaryColor * ring * 0.85;
    color += PrimaryColor * spokes * (1.0 - dist) * 0.35;
    float alpha = (core * 0.62 + ring * 0.55 + spokes * 0.12) * pulse * vColor.a;
    fragColor = vec4(color, alpha) * ColorModulator;
}
