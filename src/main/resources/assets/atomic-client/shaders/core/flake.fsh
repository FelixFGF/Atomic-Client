#version 330

#moj_import <atomic-client:safe.glsl>

in vec2 corner;
in vec4 tint;

out vec4 fragColor;

void main() {
    float l = length(corner), a;
#if KIND == 0
    float an = atan(corner.y, corner.x);
    float star = 0.62 + 0.38 * pow(abs(cos(an * 3.0)), 3.0);
    a = smoothstep(star, star * 0.35, l) + 0.35 * exp(-l * l * 5.0) * (1.0 - l);
#elif KIND == 1
    a = (1.0 - abs(corner.x)) * smoothstep(-1.0, 0.2, -corner.y) * smoothstep(1.0, 0.7, abs(corner.y));
#else
    a = smoothstep(0.16, 0.0, abs(l - 0.8));
#endif
    a *= tint.a;
    if (a < 0.004) discard;
    fragColor = vec4(tint.rgb, a);
}
