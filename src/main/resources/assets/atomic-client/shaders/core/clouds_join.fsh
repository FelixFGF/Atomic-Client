#version 330

// Puts the half size clouds over the picture. Of the four nearest pixels those at the same depth count, so mountains keep clean edges.

uniform sampler2D Clouds;
uniform sampler2D Depth;

out vec4 fragColor;

float far(ivec2 p) { return 1.0 / max(1.00001 - texelFetch(Depth, min(p, textureSize(Depth, 0) - 1), 0).r, 1e-5); }

void main() {
    vec2 at = gl_FragCoord.xy * 0.5 - 0.5;
    ivec2 base = ivec2(floor(at)), size = textureSize(Clouds, 0);
    vec2 f = at - vec2(base);
    float mine = far(ivec2(gl_FragCoord.xy)), all = 0.0;
    vec4 sum = vec4(0.0);
    for (int y = -1; y <= 2; y++) for (int x = -1; x <= 2; x++) {
        ivec2 p = clamp(base + ivec2(x, y), ivec2(0), size - 1);
        vec2 away = abs(vec2(x, y) - f);
        float w = max(0.0, 2.0 - away.x) * max(0.0, 2.0 - away.y);
        w *= 1.0 / (0.002 + abs(far(p * 2) - mine) / mine);
        vec4 c = texelFetch(Clouds, p, 0);
        sum += vec4(c.rgb * c.a, c.a) * w;
        all += w;
    }
    sum /= max(all, 1e-5);
    if (sum.a < 0.003) discard;
    fragColor = vec4(sum.rgb / sum.a, sum.a);
}
