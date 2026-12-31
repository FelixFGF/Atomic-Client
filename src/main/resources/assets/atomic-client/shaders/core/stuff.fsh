#version 330

#moj_import <atomic-client:safe.glsl>

#moj_import <atomic-client:fgf.glsl>

out vec4 fragColor;
#define BEHIND(p) (vec3(0.05, 0.08, 0.11) + 0.10 * fbm2((p) * 7.0))
#moj_import <atomic-client:stuff.glsl>

// The material of the glass hand as a picture, the panels of the HUD are cut out of it.
void main() {
    vec2 size = vec2(512.0, 128.0), at = gl_FragCoord.xy / size, px = vec2(size.y / size.x, 1.0), q = at / px * 5.0 * Music.x;
    float time = Clock.x * Sun.z;
    vec3 tint = cycle(mix(ColorA.rgb, ColorB.rgb, clamp(0.5 + 0.5 * sin(at.x * 6.2831 + time * 0.6), 0.0, 1.0)), at.x - time * 0.08);
    vec3 glass = BEHIND(at) * (0.55 + tint) + tint * 0.05;
    int kind = int(Sun.x + 0.5);
    glass = stuff(kind, glass, q, at, px, time, tint, 1.0, 0.0, 0.0);
    fragColor = vec4(clamp(glass, 0.0, 1.0), 1.0);
}
