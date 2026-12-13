#version 150

uniform sampler2D DepthSampler;
uniform sampler2D FrontDepthSampler;
uniform mat4 InverseViewProjection;
uniform vec3 BeamDirection;
uniform vec2 BeamShape;
uniform vec2 DepthScale;

in vec2 texCoord;
out vec4 fragColor;

void main() {
    vec2 uv = texCoord * DepthScale;
    float depth = texture(DepthSampler, uv).r;
    vec4 projected = InverseViewProjection * vec4(texCoord * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec3 surface = projected.xyz / projected.w;
    vec3 normal = cross(dFdx(surface), dFdy(surface));
    // 天空没有接收面；Iris 中比世界深度更近的像素属于手模等前景。
    if (depth >= 1.0 || texture(FrontDepthSampler, uv).r + 0.00001 < depth) discard;

    float along = dot(surface, BeamDirection);
    if (along <= 0.2 || along >= BeamShape.y) discard;
    float radial = length(surface - along * BeamDirection) / (along * BeamShape.x);
    if (radial >= 1.0) discard;

    float spill = 1.0 - smoothstep(0.35, 1.0, radial);
    float hotspot = exp(-7.0 * radial * radial);
    float rim = smoothstep(0.64, 0.78, radial) * (1.0 - smoothstep(0.78, 0.99, radial));
    float incidence = abs(dot(normal, surface)) / max(length(normal) * length(surface), 0.000001);
    float range = (1.0 - smoothstep(BeamShape.y * 0.72, BeamShape.y, along)) / (1.0 + 0.012 * along * along);
    float amount = (0.30 * spill + 0.36 * hotspot + 0.14 * rim) * range * mix(0.55, 1.0, incidence);
    fragColor = vec4(1.0, 0.93, 0.77, amount);
}
