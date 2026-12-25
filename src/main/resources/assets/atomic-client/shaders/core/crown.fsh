#version 330

#moj_import <atomic-client:safe.glsl>

#moj_import <atomic-client:fgf.glsl>

uniform sampler2D Depth;
in vec2 uv;
out vec4 fragColor;

// Multiplied with the picture. Clock: darkness, daylight, light in the hand, strength of the flash. ColorA: light of the fireworks, flash at midnight.
void main() {
    float z = texelFetch(Depth, ivec2(gl_FragCoord.xy), 0).r;
    if (z >= 1.0) discard; // the sky has its own night
    float far = 0.05 / max(1.0 - z, 1e-5);
    vec3 night = mix(vec3(0.80, 0.80, 0.96), vec3(0.13, 0.14, 0.27), Clock.y);
    vec3 light = night + ColorA.rgb * 0.55 + vec3(1.0, 0.74, 0.40) * Clock.z * exp(-far * 0.16) * 0.9 + vec3(1.0, 0.90, 0.72) * ColorA.w * Clock.w * 1.6;
    fragColor = vec4(mix(vec3(1.0), min(light, vec3(1.7)), Clock.x), 1.0);
}
