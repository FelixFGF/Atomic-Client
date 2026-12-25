#version 330

#moj_import <atomic-client:safe.glsl>

#moj_import <atomic-client:fgf.glsl>

uniform sampler2D Behind;
uniform sampler2D Hand;
uniform sampler2D Depth;
in vec2 uv;
out vec4 fragColor;

// Clock: time, how solid, bend, brightness. Sun: material, effect amount, speed, rim width.
// Moon: glow, outline, outline width, flames. Show: sparks, colour cycle, scan lines, light sweep. Music: pattern size.
// ColorA, ColorB: the two colours. ColorC: outline.
bool held(vec2 p) { return texture(Depth, p).r < 1.0; }

vec3 cycle(vec3 c, float at) {
    vec3 r = 0.55 + 0.45 * cos(6.2831 * (at + vec3(0.0, 0.33, 0.66)));
    return mix(c, r, Show.y);
}

/** Cells for crystals: x = distance to the nearest point, y = to the edge, z = a number per cell. */
vec3 cells(vec2 p, float t) {
    vec2 i = floor(p), f = fract(p);
    float a = 8.0, b = 8.0, id = 0.0;
    for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
        vec2 g = vec2(x, y), o = 0.5 + 0.4 * sin(t + 6.2831 * hash22(i + g));
        float d = length(g + o - f);
        if (d < a) { b = a; a = d; id = hash2(i + g + 7.0); }
        else if (d < b) b = d;
    }
    return vec3(a, b - a, id);
}

void main() {
    vec2 size = vec2(textureSize(Hand, 0)), at = gl_FragCoord.xy / size, px = vec2(size.y / size.x, 1.0);
    float time = Clock.x * Sun.z;
    vec2 q = at / px * 5.0 * Music.x;

    if (!held(at)) { // around the hand: outline, glow, flames, sparks
        float line = Moon.z * 0.0022 + 1.2 / size.y, near = 0.0, wide = 0.0, below = 0.0, any = 0.0;
        for (int i = 0; i < 16; i++) {
            float a = float(i) * 0.3927;
            vec2 d = vec2(cos(a), sin(a)) * px;
            if (held(at + d * line)) near += 1.0;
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
        float halo = wide / 16.0;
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
    for (int i = 0; i < 12; i++) { // how much of the hand is around this point, and on which side it ends
        float a = float(i) * 0.5236, r = i % 2 == 0 ? 1.0 : 0.5;
        vec2 d = vec2(cos(a), sin(a));
        if (held(at + d * px * width * r)) inside += 1.0; else away += d;
    }
    inside /= 12.0;
    vec3 hand = texture(Hand, at).rgb;
    vec2 t = 1.5 / size;
    float lx = dot(texture(Hand, at + vec2(t.x, 0)).rgb - texture(Hand, at - vec2(t.x, 0)).rgb, vec3(0.333));
    float ly = dot(texture(Hand, at + vec2(0, t.y)).rgb - texture(Hand, at - vec2(0, t.y)).rgb, vec3(0.333));
    float rim = 1.0 - inside;
    vec2 bend = (vec2(lx, ly) * 0.05 - away / 12.0 * 0.07) * Clock.z;
    int kind = int(Sun.x + 0.5);
    if (kind == 7 || kind == 11) // liquid: the picture behind swims
        bend += (vec2(fgfNoise2(q * 2.5 + time), fgfNoise2(q * 2.5 - time + 9.0)) - 0.5) * 0.06 * Sun.y * px;
    vec3 back = texture(Behind, at).rgb, glass;
    if (kind == 4) { // frosted: many small bends
        glass = vec3(0.0);
        for (int i = 0; i < 8; i++) glass += texture(Behind, at + bend + (hash22(gl_FragCoord.xy + float(i) * 7.3) - 0.5) * 0.035 * px).rgb;
        glass = glass / 8.0 * 0.9 + 0.08;
        float ice = smoothstep(0.55, 0.8, fbm2(q * 6.0));
        glass += ice * 0.22;
    } else glass = vec3(texture(Behind, at + bend * 1.12).r, texture(Behind, at + bend).g, texture(Behind, at + bend * 0.88).b);
    float light = dot(hand, vec3(0.299, 0.587, 0.114));
    vec3 tint = cycle(mix(ColorA.rgb, ColorB.rgb, clamp(at.y * 1.3 + 0.25 * sin(time * 0.6 + q.x), 0.0, 1.0)), at.y * 0.8 + at.x * 0.4 - time * 0.15);
    glass = mix(glass, glass * (0.55 + tint), 0.55) + tint * 0.05;
    float k = Sun.y;
    if (kind == 1) { // drifting fog
        float f = fbm3(vec3(q * 1.3 + vec2(time * 0.12, -time * 0.2), time * 0.15));
        glass = mix(glass, tint * (0.35 + 1.1 * f), k * smoothstep(0.3, 0.75, f));
    } else if (kind == 2) { // star cloud
        vec3 p = vec3(q, time * 0.1);
        float w = fbm3(p + 1.6 * fbm3(p * 0.8 + 3.0)), v = fbm3(p * 2.1 - 5.0);
        vec3 cloud = cycle(ColorA.rgb, w) * smoothstep(0.35, 0.8, w) * 1.3 + cycle(ColorB.rgb, v + 0.4) * smoothstep(0.5, 0.85, v) * 1.1;
        vec2 cell = floor(q * 9.0), r = hash22(cell);
        cloud += step(0.86, r.x) * smoothstep(0.12, 0.0, length(fract(q * 9.0) - 0.3 - 0.4 * r)) * (0.6 + 0.4 * sin(time * 4.0 + r.y * 40.0));
        glass = mix(glass, cloud + vec3(0.015, 0.012, 0.04), k);
    } else if (kind == 3) { // energy that runs through it
        float n = fbm3(vec3(q * 1.6, time * 0.35)), line = abs(fract(n * 5.0 - time * 0.25) - 0.5);
        glass = glass * (1.0 - 0.45 * k) + tint * k * (0.9 * smoothstep(0.10, 0.0, line) + 0.25 * smoothstep(0.35, 0.0, line));
    } else if (kind == 5) { // galaxy: a turning spiral full of stars
        vec2 c = (at - vec2(0.78, 0.18)) / px;
        float r = length(c), arm = 0.5 + 0.5 * cos(atan(c.y, c.x) * 3.0 + r * 22.0 - time * 1.4), n = fbm3(vec3(q * 2.0, time * 0.12));
        vec3 g = vec3(0.01, 0.008, 0.03) + tint * arm * arm * smoothstep(0.75, 0.05, r) * (0.5 + n) + cycle(ColorB.rgb, n) * smoothstep(0.55, 0.85, n) * 0.6;
        for (int i = 0; i < 2; i++) {
            float s = 11.0 + 9.0 * float(i);
            vec2 cell = floor(q * s), rr = hash22(cell + float(i) * 31.0);
            g += step(0.82, rr.x) * smoothstep(0.14, 0.0, length(fract(q * s) - 0.25 - 0.5 * rr)) * (0.5 + 0.5 * sin(time * 5.0 + rr.y * 40.0));
        }
        glass = mix(glass, g, k);
    } else if (kind == 6) { // liquid chrome
        float n = fbm3(vec3(q * 1.1 + vec2(lx, ly) * 4.0, time * 0.3)), band = sin(n * 16.0 + q.y * 1.5 - time);
        vec3 metal = mix(vec3(0.06, 0.07, 0.1), vec3(0.95), 0.5 + 0.5 * band) * mix(vec3(1.0), tint, 0.45) + pow(max(band, 0.0), 12.0) * 0.6;
        glass = mix(glass, metal, k);
    } else if (kind == 7) { // water with moving light patterns
        vec3 c = cells(q * 3.2 + vec2(fgfNoise2(q * 2.0 + time * 0.5)), time * 1.6);
        glass = mix(glass, glass * (0.6 + tint * 0.8) + mix(tint, vec3(1.0), 0.6) * pow(1.0 - clamp(c.y, 0.0, 1.0), 6.0) * 0.9, k);
    } else if (kind == 8) { // cut crystal: flat faces that each bend and shine on their own
        vec3 c = cells(q * 3.5, time * 0.25);
        vec2 face = vec2(c.z - 0.5, fract(c.z * 7.0) - 0.5) * 0.07;
        vec3 cut = texture(Behind, at + face * px).rgb * (0.7 + tint * 0.7) + tint * 0.15 * c.z;
        cut += smoothstep(0.93, 1.0, sin(time * 2.0 + c.z * 30.0)) * 0.55 + smoothstep(0.07, 0.0, c.y) * mix(tint, vec3(1.0), 0.6);
        glass = mix(glass, cut, k);
    } else if (kind == 9) { // lightning over dark glass
        float bolts = 0.0;
        for (int i = 0; i < 3; i++) {
            float f = float(i), step_ = floor(time * 9.0 + f * 3.7);
            float n = fbm3(vec3(q * (1.4 + f * 0.6) + hash1(step_) * 20.0, time * 0.4));
            bolts += (0.006 / (abs(n - 0.5) + 0.006)) * step(0.3, hash1(step_ + 5.0 + f));
        }
        glass = mix(glass, glass * 0.25 + tint * bolts * 0.9 + vec3(1.0) * pow(min(bolts, 1.0), 4.0) * 0.6, k);
    } else if (kind == 10) { // hologram: hexagons and a running scan
        vec2 h = q * 6.0, r = vec2(1.0, 1.732), ha = mod(h, r) - r * 0.5, hb = mod(h - r * 0.5, r) - r * 0.5;
        vec2 g = dot(ha, ha) < dot(hb, hb) ? ha : hb;
        float edge = smoothstep(0.40, 0.49, max(abs(g.x), dot(abs(g), vec2(0.5, 0.866))));
        float pulse = 0.5 + 0.5 * sin(length(h - g) * 1.3 - time * 3.0);
        glass = mix(glass, glass * 0.45 + tint * (edge * (0.5 + pulse) + 0.12 * pulse) + tint * smoothstep(0.97, 1.0, sin(q.y * 2.0 - time * 2.5)), k);
    } else if (kind == 11) { // aurora inside
        float w = fbm2(vec2(q.x * 1.8 - time * 0.2, time * 0.1)), ribbon = 0.0;
        for (int i = 0; i < 3; i++) ribbon += 0.05 / (abs(fract(q.y * 0.45 + w * 1.6 + float(i) * 0.33 - time * 0.12) - 0.5) + 0.05);
        float rays = 0.6 + 0.4 * fgfNoise2(vec2(q.x * 14.0, time));
        glass = mix(glass, vec3(0.01, 0.02, 0.05) + cycle(mix(ColorA.rgb, ColorB.rgb, fract(q.y * 0.3 + w)), q.y * 0.2) * ribbon * 0.45 * rays, k);
    }
    vec3 c = mix(glass * (0.72 + 0.55 * light), hand, Clock.y);
    float fresnel = pow(rim, 1.5);
    c += fresnel * mix(vec3(1.0), tint, 0.45) * 0.9 * (1.0 - 0.5 * Clock.y);              // edge light
    c += smoothstep(0.05, 0.25, abs(lx) + abs(ly)) * 0.18 * (1.0 - Clock.y);              // pixels of the item stay readable
    float sweep = fract((q.x * 0.6 + q.y) * 0.22 - time * 0.28);
    c += Show.w * (smoothstep(0.10, 0.0, abs(sweep - 0.5)) * 0.35 + smoothstep(0.015, 0.0, abs(sweep - 0.62)) * 0.45); // a light that sweeps over it
    c = mix(c, c * (0.72 + 0.28 * sin(gl_FragCoord.y * 2.2 - time * 14.0)) + tint * 0.06, Show.z);
    c = mix(c, cycle(ColorC.rgb, at.x + at.y - time * 0.2), clamp(rim * 3.0 - 0.6, 0.0, 1.0) * Moon.y * 0.85);      // the outline, inner half
    fragColor = vec4(clamp(c * Clock.w, 0.0, 1.0), 1.0);
}
