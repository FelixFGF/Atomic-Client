#version 330

#moj_import <atomic-client:safe.glsl>
#moj_import <atomic-client:car.glsl>

// On the finished ground and everything that stands on it: the shadows under the cars and the light of their lamps.

layout(std140) uniform FgfCarLight {
    mat4 ToWorld;    // clip -> camera relative world
    vec4 Many;       // how many cars, wetness, darkness of the world
    vec4 Middle[8];  // of a car, w = how strong the shadow is
    vec4 Ahead[8];   // direction, w = half length
    vec4 Side[8];    // direction, w = half width
    vec4 Head[8];    // head light, brake light, reverse light, indicators (-1 left, 1 right, 2 both)
    vec4 Edge[8];    // nose, tail, height of the lamps, range
};
uniform sampler2D Picture;
uniform sampler2D Depth;

out vec4 fragColor;

vec3 world(vec2 uv, float d) {
    vec4 p = ToWorld * vec4(vec3(uv, d) * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

void main() {
    ivec2 px = ivec2(gl_FragCoord.xy), size = textureSize(Depth, 0);
    float d = texelFetch(Depth, px, 0).r;
    if (d >= 0.99999) discard;
    vec2 texel = 1.0 / vec2(size), uv = (vec2(px) + 0.5) * texel;
    vec3 p = world(uv, d), n = normalize(cross(dFdx(p), dFdy(p)));
    if (dot(n, p) > 0.0) n = -n;
    vec3 light = vec3(0.0);
    float dark = 0.0;
    for (int k = 0; k < int(Many.x); k++) {
        vec3 c = p - Middle[k].xyz;
        float far = Edge[k].w;
        if (dot(c, c) > far * far) continue;
        float x = dot(c, Side[k].xyz), z = dot(c, Ahead[k].xyz), y = c.y;
        // soft shadow: a rounded box, dense in the middle
        vec2 q = abs(vec2(x, z)) - vec2(Side[k].w, Ahead[k].w) * 0.80;
        float out_ = length(max(q, vec2(0.0))) + min(max(q.x, q.y), 0.0);
        float shade = smoothstep(0.55, -0.35, out_) * smoothstep(0.7, 0.0, abs(y)) * Middle[k].w * smoothstep(0.2, 0.8, n.y);
        dark = max(dark, shade);
        bool inside = out_ < 0.12 && y > 0.12 && y < 1.4; // the driver and the seats are not in front of the own lamps
        vec3 lamp = Middle[k].xyz + vec3(0.0, Edge[k].z, 0.0);
        if (Head[k].x > 0.01 && z > Edge[k].x - 0.15) light += headlight(p, n, lamp + Ahead[k].xyz * Edge[k].x, Ahead[k].xyz, Side[k].w * 0.70, Head[k].x, far, 0.0) * 2.9;
        if (inside || z > 0.0 && Head[k].w == 0.0) continue;
        for (int i = -1; i <= 1; i += 2) {
            vec3 s = Side[k].xyz * Side[k].w * 0.72 * float(i);
            vec3 back = p - (lamp - Ahead[k].xyz * (Edge[k].y + 0.02) + s + vec3(0.0, 0.12, 0.0));
            float l = dot(back, back), face = 0.35 + 0.65 * max(dot(n, -back) / max(sqrt(l), 0.01), 0.0);
            light += (vec3(1.0, 0.05, 0.04) * (Head[k].x * 0.35 + Head[k].y) + vec3(0.9, 0.95, 1.0) * Head[k].z) * 0.42 / (0.5 + l * 1.3) * face * smoothstep(-Edge[k].y + 0.25, -Edge[k].y - 0.55, z);
            if (Head[k].w == 2.0 || Head[k].w == float(i)) {
                vec3 front = p - (lamp + Ahead[k].xyz * (Edge[k].x - 0.25) + s * 1.3);
                light += vec3(1.0, 0.45, 0.04) * (0.20 / (0.4 + l * 1.6) * step(z, -Edge[k].y + 0.4) + 0.20 / (0.4 + dot(front, front) * 1.6) * step(0.8, z)) * face;
            }
        }
    }
    if (dark < 0.004 && dot(light, light) < 1e-5) discard;
    vec3 pic = texelFetch(Picture, px, 0).rgb;
    // the picture already holds the light of the world: what the lamps add is the colour of the thing itself, as far as it can be told in the dark
    float bright = max(pic.r, max(pic.g, pic.b));
    vec3 plain = pic / mix(vec3(1.0), vec3(0.60, 0.56, 1.0), Many.z); // without the blue of the night
    vec3 own = plain / max(max(plain.r, max(plain.g, plain.b)), 0.02) * mix(0.42, 0.75, smoothstep(0.02, 0.5, bright));
    vec3 lit = pic * pic * (1.0 - 0.82 * dark) + own * own * light * mix(1.0, 0.55, Many.y * smoothstep(0.6, 1.0, n.y)) + pic * pic * light * 2.2;
    lit = lit / (1.0 + max(lit - 0.75, vec3(0.0)) * 0.8);
    fragColor = vec4(sqrt(lit), 1.0);
}
