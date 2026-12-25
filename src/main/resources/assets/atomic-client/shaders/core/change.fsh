#version 330

#moj_import <atomic-client:safe.glsl>

#moj_import <atomic-client:fgf.glsl>

uniform sampler2D Frame;
in vec2 uv;
out vec4 fragColor;

// Clock.x = progress.
void main() {
    vec2 p = uv * vec2(1.0 / View.x, 1.0) * 0.5 + 0.5;
    float t = Clock.x, zoom = 1.0; // the scene behind both pictures is the same and moves by itself, so the old picture only dissolves
    vec2 q = (p - 0.5) / zoom + 0.5;
    vec2 edge = smoothstep(vec2(0.0), vec2(0.004), q) * smoothstep(vec2(0.0), vec2(0.004), 1.0 - q);
    fragColor = vec4(textureLod(Frame, q, 0.0).rgb, (1.0 - smoothstep(0.0, 1.0, t)) * edge.x * edge.y);
}
