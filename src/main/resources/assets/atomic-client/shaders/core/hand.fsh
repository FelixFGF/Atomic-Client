#version 330

#moj_import <atomic-client:safe.glsl>

#moj_import <atomic-client:fgf.glsl>

uniform sampler2D Behind;
uniform sampler2D Hand;
uniform sampler2D Depth;
uniform sampler2D Near;
// DETAIL 2: everything. 1: fewer samples, for cards that are not from NVIDIA. 0: tinted glass with an edge, when the processor paints.
#ifndef DETAIL
#define DETAIL 2
#endif
#if DETAIL == 2
#define RING 16
#define INNER 12
#define FROST 8
#else
#define RING 8
#define INNER 6
#define FROST 4
#endif
in vec2 uv;
out vec4 fragColor;
#define BEHIND(p) texture(Behind, p).rgb
#moj_import <atomic-client:stuff.glsl>

// Clock: time, how solid, bend, brightness. Sun: material, effect amount, speed, rim width.
// Moon: glow, outline, outline width, flames. Show: sparks, colour cycle, scan lines, light sweep. Music: pattern size.
// ColorA, ColorB: the two colours. ColorC: outline.
bool held(vec2 p) { return texture(Depth, p).r < 1.0; }

/** Direction of the surface. The depth of a flat face is a straight ramp over the screen, so its slope tells how the face stands. */
vec3 face(ivec2 p, vec2 size) {
    ivec2 m = ivec2(size) - 1;
    float d = texelFetch(Depth, p, 0).r, r = texelFetch(Depth, min(p + ivec2(1, 0), m), 0).r, l = texelFetch(Depth, max(p - ivec2(1, 0), ivec2(0)), 0).r;
    float u = texelFetch(Depth, min(p + ivec2(0, 1), m), 0).r, b = texelFetch(Depth, max(p - ivec2(0, 1), ivec2(0)), 0).r;
    vec2 g = vec2(abs(r - d) < abs(d - l) ? r - d : d - l, abs(u - d) < abs(d - b) ? u - d : d - b) * size.y * 0.714; // 0.714 = 0.5 / tan(35 degrees)
    vec2 ray = (vec2(p) + 0.5 - size * 0.5) / (size.y * 0.714);
    return normalize(vec3(g, (1.0 - d) + dot(g, ray)));
}

void main() {
    vec2 size = vec2(textureSize(Hand, 0)), at = gl_FragCoord.xy / size, px = vec2(size.y / size.x, 1.0);
    float time = Clock.x * Sun.z;
    vec2 q = at / px * 5.0 * Music.x;

#if DETAIL == 0
    float close = 0.0;
    for (int i = 0; i < 4; i++) close += held(at + vec2(i == 0 ? 1.0 : i == 1 ? -1.0 : 0.0, i == 2 ? 1.0 : i == 3 ? -1.0 : 0.0) * 2.0 / size) ? 1.0 : 0.0;
    bool on = held(at);
    if (!on && close < 0.5) discard;
    vec3 low = mix(texture(Behind, at).rgb * 0.7, mix(ColorA.rgb, ColorB.rgb, clamp(at.y * 1.6, 0.0, 1.0)), 0.35) + 0.22 * dot(texture(Hand, at).rgb, vec3(0.333));
    if (on) low = mix(low, texture(Hand, at).rgb, Clock.y);
    fragColor = vec4(on && close > 3.5 ? low * Clock.w : mix(low, ColorC.rgb, Moon.y), 1.0);
#else
    if (!held(at)) { // around the hand: outline, glow, flames, sparks
        float line = Moon.z * 0.0022 + 1.2 / size.y, near = 0.0, wide = 0.0, below = 0.0, any = 0.0;
        if (texelFetch(Near, ivec2(gl_FragCoord.xy) / 16, 0).r < 0.5) discard; // far from the hand
        for (int i = 0; i < RING; i++) {
            float a = float(i) * 6.28319 / float(RING);
            vec2 d = vec2(cos(a), sin(a)) * px;
            if (held(at + d * line)) near += 16.0 / float(RING);
            float m = held(at + d * 0.018) ? 1.0 : 0.0, f = held(at + d * 0.055) ? 1.0 : 0.0;
            wide += m * 0.65 + f * 0.35;
            any += m + f;
        }
        float lick = fgfNoise2(vec2(q.x * 3.0, q.y * 2.2 - time * 2.4)), tall = 0.0;
        if (Moon.w > 0.0)
            for (int i = 1; i <= 6; i++) // flames rise: is there hand somewhere below this point?
                if (held(at - vec2((lick - 0.5) * 0.05 * float(i) / 6.0, 0.018 * float(i)))) { tall = 1.0 - float(i - 1) / 6.0; break; }
        below = tall * smoothstep(0.25, 0.8, fgfNoise2(vec2(q.x * 5.0, q.y * 4.0 - time * 4.0)) + tall * 0.45) * Moon.w;
        any += tall;
        if (any <= 0.0 && near <= 0.0) discard;
        vec3 tint = cycle(mix(ColorA.rgb, ColorB.rgb, clamp(at.y * 1.6 + 0.3 * sin(time * 0.7 + q.x), 0.0, 1.0)), at.y - time * 0.15);
        vec3 back = texture(Behind, at).rgb, light = vec3(0.0);
        float halo = wide / float(RING);
        light += tint * (halo * halo * 2.2 + halo * 0.35) * Moon.x;
        light += mix(tint, vec3(1.0), 0.35 * smoothstep(0.3, 0.9, below)) * below * 1.3;
        if (Show.x > 0.0 && any > 0.0) {
            vec2 s = vec2(q.x * 9.0, q.y * 9.0 - time * 5.0), cell = floor(s), r = hash22(cell);
            float spark = step(1.0 - 0.22 * Show.x, r.x) * smoothstep(0.16, 0.0, length(fract(s) - 0.25 - 0.5 * r)) * (0.55 + 0.45 * sin(time * 9.0 + r.y * 40.0));
            light += mix(tint, vec3(1.0), 0.6) * spark * clamp(halo * 3.0 + tall, 0.0, 1.0) * 2.0;
        }
        vec3 c = back + light * (1.0 - back * 0.45);
        float edge = clamp(near / 3.0, 0.0, 1.0) * Moon.y;
        c = mix(c, mix(cycle(ColorC.rgb, at.x + at.y - time * 0.2), vec3(1.0), 0.15), edge);
        fragColor = vec4(c, 1.0);
        return;
    }

    float width = Sun.w * 0.012, inside = 0.0;
    vec2 away = vec2(0.0);
    for (int i = 0; i < INNER; i++) { // how much of the hand is around this point, and on which side it ends
        float a = float(i) * 6.28319 / float(INNER), r = i % 2 == 0 ? 1.0 : 0.5;
        vec2 d = vec2(cos(a), sin(a));
        if (held(at + d * px * width * r)) inside += 1.0; else away += d;
    }
    inside /= float(INNER);
    vec3 hand = texture(Hand, at).rgb;
    vec2 t = 1.5 / size;
    float lx = dot(texture(Hand, at + vec2(t.x, 0)).rgb - texture(Hand, at - vec2(t.x, 0)).rgb, vec3(0.333));
    float ly = dot(texture(Hand, at + vec2(0, t.y)).rgb - texture(Hand, at - vec2(0, t.y)).rgb, vec3(0.333));
    float rim = 1.0 - inside;
    ivec2 here = ivec2(gl_FragCoord.xy);
    vec3 turned = face(here, size);
    float fold = 0.0; // where two faces meet
    if (Music.y > 0.0) {
        int step_ = max(1, int(size.y / 700.0 * Moon.z * 0.5 + 0.5));
        for (int i = 0; i < 4; i += 3 - DETAIL) {
            ivec2 o = here + (i == 0 ? ivec2(step_, 0) : i == 1 ? ivec2(-step_, 0) : i == 2 ? ivec2(0, step_) : ivec2(0, -step_));
            if (texelFetch(Depth, clamp(o, ivec2(0), ivec2(size) - 1), 0).r < 1.0) fold = max(fold, 1.0 - dot(turned, face(clamp(o, ivec2(1), ivec2(size) - 2), size)));
        }
        fold = smoothstep(0.03, 0.12, fold) * Music.y;
    }
    vec2 bend = (vec2(lx, ly) * 0.05 - away / float(INNER) * 0.07) * Clock.z;
    int kind = int(Sun.x + 0.5);
    if (kind == 7 || kind == 11) // liquid: the picture behind swims
        bend += (vec2(fgfNoise2(q * 2.5 + time), fgfNoise2(q * 2.5 - time + 9.0)) - 0.5) * 0.06 * Sun.y * px;
    vec3 back = texture(Behind, at).rgb, glass;
    if (kind == 4) { // frosted: many small bends
        glass = vec3(0.0);
        for (int i = 0; i < FROST; i++) glass += texture(Behind, at + bend + (hash22(gl_FragCoord.xy + float(i) * 7.3) - 0.5) * 0.035 * px).rgb;
        glass = glass / float(FROST) * 0.9 + 0.08;
        float ice = smoothstep(0.55, 0.8, fbm2(q * 6.0));
        glass += ice * 0.22;
    } else glass = vec3(texture(Behind, at + bend * 1.12).r, texture(Behind, at + bend).g, texture(Behind, at + bend * 0.88).b);
    float light = dot(hand, vec3(0.299, 0.587, 0.114));
    vec3 tint = cycle(mix(ColorA.rgb, ColorB.rgb, clamp(at.y * 1.3 + 0.25 * sin(time * 0.6 + q.x), 0.0, 1.0)), at.y * 0.8 + at.x * 0.4 - time * 0.15);
    glass = mix(glass, glass * (0.55 + tint), 0.55) + tint * 0.05;
    float k = Sun.y;
    glass = stuff(kind, glass, kind >= 12 && kind < 15 ? q + turned.xy * 2.6 : q, at, px, time, tint, k, lx, ly);
    vec3 c = mix(kind >= 12 ? glass : glass * (0.72 + 0.55 * light), hand, Clock.y);
    float fresnel = pow(rim, 1.5);
    c += fresnel * mix(vec3(1.0), tint, 0.45) * 0.9 * (1.0 - 0.5 * Clock.y);              // edge light
    c += smoothstep(0.05, 0.25, abs(lx) + abs(ly)) * (kind >= 12 ? 0.07 : 0.18) * (1.0 - Clock.y);              // pixels of the item stay readable
    float sweep = fract((q.x * 0.6 + q.y) * 0.22 - time * 0.28);
    c += Show.w * (smoothstep(0.10, 0.0, abs(sweep - 0.5)) * 0.35 + smoothstep(0.015, 0.0, abs(sweep - 0.62)) * 0.45); // a light that sweeps over it
    c = mix(c, c * (0.72 + 0.28 * sin(gl_FragCoord.y * 2.2 - time * 14.0)) + tint * 0.06, Show.z);
    c = mix(c, cycle(ColorC.rgb, at.x + at.y - time * 0.2), clamp(rim * 3.0 - 0.6, 0.0, 1.0) * Moon.y * 0.85);      // the outline, inner half
    c = mix(c, mix(cycle(ColorC.rgb, at.x + at.y - time * 0.2), vec3(1.0), 0.3), fold * 0.9);
    fragColor = vec4(clamp(c * Clock.w, 0.0, 1.0), 1.0);
#endif
}
