#version 330

#moj_import <atomic-client:safe.glsl>

in vec2 corner;
in vec4 tint;
flat in float ring;

out vec4 fragColor;

void main() {
    float l = length(corner), a;
    vec3 color = tint.rgb;
#if KIND == 0
    float an = atan(corner.y, corner.x);
    float star = 0.62 + 0.38 * pow(abs(cos(an * 3.0)), 3.0);
    a = smoothstep(star, star * 0.35, l) + 0.35 * exp(-l * l * 5.0) * (1.0 - l);
#elif KIND == 1
    float low = 0.5 - 0.5 * corner.y; // 1 at the tip
    a = (1.0 - corner.x * corner.x) * (0.12 + 0.88 * low * low);
    color *= 1.0 + 0.35 * low * (1.0 - abs(corner.x));
#else
    if (ring > 0.0) a = smoothstep(ring, 0.0, abs(l - 0.68));
    else { // a small ball of water: clear in the middle, bright edge and a light on it
        a = smoothstep(1.0, 0.75, l) * (0.8 + 0.2 * l);
        color = color * (0.75 + 0.3 * l) + 0.7 * smoothstep(0.45, 0.0, length(corner - vec2(-0.25, 0.35))) * color;
    }
#endif
    a *= tint.a;
    if (a < 0.004) discard;
    fragColor = vec4(color, a);
}
