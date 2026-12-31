#version 330

layout(std140) uniform FgfScene {
    vec4 Clock;    // time in seconds, strength, pattern, liveliness
    vec4 Music;    // beat 0..1, loudness 0..1, bass, treble
    vec4 Sun;      // direction, w = daylight 0..1
    vec4 Moon;     // direction, w = phase 0..1
    vec4 Show;     // stars, constellations, shooting stars, moon and sun
    vec4 ColorA;
    vec4 ColorB;
    vec4 ColorC;
    vec4 View;     // menu: aspect, zoom, mouse x, mouse y
};

#ifndef OCT
#define OCT 5
#endif

const float PI = 3.14159265;

float hash1(float n) { return fract(sin(n * 127.1) * 43758.5453); }
float hash2(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}
vec2 hash22(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * vec3(0.1031, 0.1030, 0.0973));
    q += dot(q, q.yzx + 33.33);
    return fract((q.xx + q.yz) * q.zy);
}
float hash3(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}
float fgfNoise2(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash2(i), hash2(i + vec2(1, 0)), f.x), mix(hash2(i + vec2(0, 1)), hash2(i + vec2(1, 1)), f.x), f.y);
}
float fgfNoise3(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(mix(hash3(i), hash3(i + vec3(1, 0, 0)), f.x), mix(hash3(i + vec3(0, 1, 0)), hash3(i + vec3(1, 1, 0)), f.x), f.y),
               mix(mix(hash3(i + vec3(0, 0, 1)), hash3(i + vec3(1, 0, 1)), f.x), mix(hash3(i + vec3(0, 1, 1)), hash3(i + vec3(1, 1, 1)), f.x), f.y), f.z);
}
float fbm3(vec3 p) {
    float s = 0.0, a = 0.5;
    for (int i = 0; i < OCT; i++) {
        s += a * fgfNoise3(p);
        p = p * 2.03 + vec3(17.1, 9.2, 5.7);
        a *= 0.5;
    }
    return s;
}
float fbm2(vec2 p) {
    float s = 0.0, a = 0.5;
    for (int i = 0; i < OCT; i++) {
        s += a * fgfNoise2(p);
        p = mat2(1.6, 1.2, -1.2, 1.6) * p + 7.3;
        a *= 0.5;
    }
    return s;
}
vec3 hue(float h) { return clamp(abs(fract(h + vec3(0.0, 0.6667, 0.3333)) * 6.0 - 3.0) - 1.0, 0.0, 1.0); }

// direction to a cube face, so star cells have nearly the same size everywhere
vec3 faceUv(vec3 d) {
    vec3 a = abs(d);
    if (a.y >= a.x && a.y >= a.z) return vec3(d.xz / a.y, d.y > 0.0 ? 0.0 : 1.0);
    if (a.x >= a.z) return vec3(d.zy / a.x, d.x > 0.0 ? 2.0 : 3.0);
    return vec3(d.xy / a.z, d.z > 0.0 ? 4.0 : 5.0);
}

vec3 starField(vec3 d, float density, float time) {
    vec3 f = faceUv(d);
    vec3 sum = vec3(0.0);
    for (int layer = 0; layer < 2; layer++) {
        float scale = layer == 0 ? 26.0 : 58.0;
        vec2 p = f.xy * scale + f.z * 91.0 + float(layer) * 13.0;
        vec2 cell = floor(p);
        vec2 r = hash22(cell);
        if (hash2(cell + 4.7) > density) continue;
        vec2 q = fract(p) - 0.2 - 0.6 * r;
        float m = hash2(cell + 9.1);
        float size = (layer == 0 ? 0.055 : 0.075) * (0.45 + m);
        float tw = 0.72 + 0.28 * sin(time * (1.0 + 3.0 * r.x) + r.y * 40.0);
        float dist = length(q);
        float core = smoothstep(size, size * 0.15, dist) + 0.28 * m * exp(-dist * dist / (size * size * 5.0));
        sum += core * tw * mix(vec3(0.72, 0.82, 1.0), vec3(1.0, 0.86, 0.74), r.x) * (0.45 + 0.75 * m);
    }
    return sum;
}

float seg(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a, ba = b - a;
    return length(pa - ba * clamp(dot(pa, ba) / dot(ba, ba), 0.0, 1.0));
}

// star figures: every few cells hold five points joined by thin lines
vec3 constellations(vec3 d, float time) {
    vec3 f = faceUv(d);
    vec2 p = f.xy * 3.0 + f.z * 7.0; // whole cells per cube face, no figure is cut at an edge
    vec2 cell = floor(p);
    if (hash2(cell + 3.3) < 0.45) return vec3(0.0);
    vec2 q = fract(p);
    vec2 prev = 0.18 + 0.64 * hash22(cell);
    float line = 1.0, dots = 1.0;
    dots = min(dots, length(q - prev));
    for (int i = 1; i < 6; i++) {
        vec2 next = clamp(prev + (hash22(cell + float(i) * 5.1) - 0.5) * 0.52, 0.1, 0.9);
        line = min(line, seg(q, prev, next));
        dots = min(dots, length(q - next));
        prev = next;
    }
    float pulse = 0.6 + 0.4 * sin(time * 0.5 + hash2(cell) * 30.0);
    return vec3(0.75, 0.82, 1.0) * (0.20 * smoothstep(0.004, 0.0008, line) * pulse + 0.9 * smoothstep(0.011, 0.002, dots) + 0.16 * exp(-dots * 70.0));
}

// one falling streak per time slot and lane
vec3 shootingStars(vec3 d, float time, float rate, float len) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 4; i++) {
        float slot = time * rate + float(i) * 0.37;
        float n = floor(slot), t = fract(slot);
        float r = hash1(n * 3.1 + float(i) * 17.0);
        if (r > 0.75) continue;
        float az = r * 8.4 + float(i) * 1.7, el = 0.45 + 0.75 * hash1(n + 5.0);
        vec3 from = vec3(cos(az) * cos(el), sin(el), sin(az) * cos(el));
        vec3 dir = normalize(vec3(-sin(az), -0.55, cos(az)) + 0.3 * (vec3(hash1(n + 1.0), 0.0, hash1(n + 2.0)) - 0.5));
        float head = t * 1.5;
        vec3 n1 = normalize(cross(from, dir));
        float side = abs(dot(d, n1));
        float along = dot(d - from, dir);
        float tail = smoothstep(head - len, head, along) * step(along, head) * step(0.0, dot(d, from));
        float fade = smoothstep(0.0, 0.12, t) * smoothstep(0.75, 0.4, t);
        sum += vec3(0.85, 0.92, 1.0) * tail * tail * fade * (smoothstep(0.006, 0.0, side) + 0.25 * exp(-side * 160.0));
    }
    return sum;
}

float craters(vec2 p) { return 0.72 + 0.28 * smoothstep(0.3, 0.7, fgfNoise2(p * 3.0 + 4.0)) - 0.10 * smoothstep(0.55, 0.75, fgfNoise2(p * 8.0)); }

vec4 moonDisc(vec3 d, vec3 m, float size, float phase, vec3 tint) {
    vec3 r = normalize(cross(vec3(0.0, 1.0, 0.001), m)), u = cross(m, r);
    vec2 p = vec2(dot(d, r), dot(d, u)) / size;
    if (dot(d, m) < 0.0) return vec4(0.0);
    float l = length(p);
    vec4 o = vec4(tint * 0.28 * exp(-max(l - 1.0, 0.0) * 1.4) * smoothstep(9.0, 1.0, l), 0.0);
    if (l < 1.0) {
        vec3 n = vec3(p, sqrt(1.0 - l * l));
        float a = phase * 2.0 * PI;
        float lit = smoothstep(-0.08, 0.16, dot(n, vec3(sin(a), 0.0, cos(a))));
        o = vec4(tint * craters(p) * (0.05 + 0.95 * lit), smoothstep(1.0, 0.94, l));
    }
    return o;
}

// signed distance of the emblem: three orbits that get thinner towards their electron, and the core. spin moves the electrons.
float atom(vec2 p, float spin) {
    float best = length(p) - 0.185;
    for (int i = 0; i < 3; i++) {
        float r = radians(90.0 + 120.0 * float(i));
        vec2 q = vec2(cos(r) * p.x + sin(r) * p.y, -sin(r) * p.x + cos(r) * p.y), ab = vec2(1.0, 0.40);
        float k = length(q / ab), ring = abs(k * (k - 1.0) / max(length(q / (ab * ab)), 1e-3)), a = atan(q.y / ab.y, q.x) - spin, e = radians(-30.0) + spin;
        best = min(best, ring - 0.034 - 0.052 * pow(0.5 + 0.5 * cos(a - radians(150.0)), 1.3));
        best = min(best, length(q - ab * vec2(cos(e), sin(e))) - 0.10);
    }
    return best;
}

// distant fireworks on a flat picture, width = how far to both sides they open
vec3 distantFireworks(vec2 p, float t, float width) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 7; i++) {
        float slot = t * 0.27 + float(i) * 0.391, n = floor(slot), f = fract(slot), r = hash1(n * 1.7 + float(i) * 9.1), r2 = hash1(n + float(i) * 3.3 + 40.0);
        vec2 c = vec2((r - 0.5) * 2.0 * width, 0.24 + 0.30 * r2);
        vec3 tone = mix(hue(hash1(n * 2.3 + float(i))), vec3(1.0, 0.82, 0.5), 0.35);
        if (f < 0.22) { // climbs
            float k = f / 0.22, y = c.y * (1.0 - (1.0 - k) * (1.0 - k)), x = c.x + 0.003 * sin(y * 90.0);
            sum += vec3(1.0, 0.75, 0.45) * exp(-abs(p.x - x) * 520.0) * smoothstep(y - 0.09, y, p.y) * step(p.y, y) * 0.9;
            continue;
        }
        float g = (f - 0.22) / 0.78, size = 0.10 + 0.10 * r2, fade = pow(1.0 - g, 1.5), grown = size * (1.0 - exp(-4.5 * g));
        vec2 q = p - c;
        q.y += g * g * 0.05;
        float l = length(q);
        if (l < size * 1.25) for (int k = 0; k < 34; k++) { // every star has its own direction in space, so the ball looks round and not like a dial
            float z = 1.0 - 2.0 * (float(k) + 0.5) / 34.0, a = float(k) * 2.39996 + r * 6.0, reach = sqrt(1.0 - z * z) * (0.86 + 0.14 * hash1(float(k) + r * 60.0));
            vec2 dir = vec2(cos(a), sin(a)) * reach, head = dir * grown, tail = head * (0.70 + 0.28 * g), along = head - tail;
            tail.y += 0.006 * g;
            float h = clamp(dot(q - tail, along) / max(dot(along, along), 1e-7), 0.0, 1.0), off = length(q - tail - along * h);
            float glint = g > 0.55 ? 0.35 + 0.65 * step(0.45, hash1(floor(t * 14.0) + float(k) * 7.0)) : 1.0;
            sum += mix(tone, vec3(1.0), 0.6 * exp(-g * 9.0)) * fade * glint * h * h * (0.0000040 / (off * off + 0.0000042)) * 0.9;
        }
        sum += tone * exp(-l * 22.0) * exp(-g * 14.0) * 1.6 + tone * exp(-l * 6.0) * 0.12 * fade;
    }
    return sum;
}
