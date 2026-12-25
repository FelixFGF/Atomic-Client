#version 330

#moj_import <atomic-client:weather.glsl>

in vec3 local;
in vec4 shade;

out vec4 fragColor;

void main() {
    vec3 g = mod(floor(local * 16.0 + 0.01), 512.0);
    float grain = hashw(g + 0.5);
    float cover = step(grain, shade.a * 1.05);
    if (cover < 0.5) discard;
    float sparkle = step(0.988, hashw(g + 7.0)) * (0.5 + 0.5 * sin(Cam.w * 3.0 + grain * 80.0));
    fragColor = vec4(shade.rgb * (0.93 + 0.07 * hashw(g + 3.0)) + sparkle * 0.25 * shade.rgb, 1.0);
}
