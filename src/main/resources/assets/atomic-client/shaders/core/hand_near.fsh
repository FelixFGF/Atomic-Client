#version 330

// One pixel for 16 x 16 of the screen: 1 where the hand is close enough for its outline, glow and flames.
uniform sampler2D Depth;

out vec4 fragColor;

void main() {
    vec2 size = vec2(textureSize(Depth, 0)), mid = gl_FragCoord.xy * 16.0;
    float reach = size.y * 0.115 + 8.0, any = 0.0;
    for (int y = 0; y < 16 && any < 0.5; y++)
        for (int x = 0; x < 16; x++) {
            ivec2 p = ivec2(mid + (vec2(x, y) / 7.5 - 1.0) * reach);
            if (p.x >= 0 && p.y >= 0 && p.x < int(size.x) && p.y < int(size.y) && texelFetch(Depth, p, 0).r < 1.0) any = 1.0;
        }
    fragColor = vec4(any);
}
