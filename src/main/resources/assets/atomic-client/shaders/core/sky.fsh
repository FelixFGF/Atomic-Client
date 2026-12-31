#version 330

#moj_import <atomic-client:safe.glsl>

#moj_import <atomic-client:fgf.glsl>

#ifdef MAP // the whole sky on a small square, for the reflections
#moj_import <atomic-client:skymap.glsl>
#endif

in vec3 ray;

out vec4 fragColor;

// STYLE picks one sky at compile time, so the others cost nothing.

vec3 grade(vec3 low, vec3 high, float y) { return mix(low, high, smoothstep(-0.05, 0.75, y)); }

vec3 auroraBand(vec3 d, float t, vec3 a, vec3 b, float freq) {
    vec3 sum = vec3(0.0);
    if (d.y < 0.02) return sum;
    float dither = hash2(gl_FragCoord.xy) * 0.06;
    for (int i = 0; i < 16; i++) {
        float h = 0.55 + (float(i) / 16.0 + dither) * 0.75;
        vec2 p = d.xz * h / (d.y + 0.12);
        float w = fgfNoise2(p * 0.55 * freq + vec2(t * 0.05, t * 0.03)) * 3.0;
        float curtain = fgfNoise2(vec2(p.x * 1.1 * freq + w, p.y * 0.5 * freq - t * 0.10));
        float v = pow(1.0 - abs(curtain * 2.0 - 1.0), 9.0);
        v *= 0.65 + 0.35 * fgfNoise2(p * 9.0 + t * 0.4);
        float k = float(i) / 15.0;
        sum += mix(a, b, k) * v * (1.0 - k * 0.75);
    }
    return sum * 0.21 * smoothstep(0.02, 0.28, d.y);
}

vec3 cloudsLayer(vec3 d, float t, vec3 dark, vec3 light, float cover, float scale) {
    vec2 p = d.xz / (abs(d.y) + 0.22) * scale;
    vec2 warp = vec2(fbm2(p + t * 0.03), fbm2(p + 5.2 - t * 0.12));
    float n = fbm2(p + warp * 1.5 + t * 0.12);
    float n2 = fbm2(p + warp * 1.5 + t * 0.12 + 0.12);
    float m = smoothstep(cover, cover + 0.35, n);
    vec3 c = mix(dark, light, clamp(0.45 + (n - n2) * 4.0, 0.0, 1.0));
    return c * m;
}

vec3 paint(vec3 d, float t, float beat, float loud, out float starMask) {
    float up = d.y, az = atan(d.x, d.z);
    float pat = Clock.z;
    starMask = 1.0;
    vec3 c = vec3(0.0);
#if STYLE == 0 // minimal
    c = grade(vec3(0.10, 0.12, 0.27), vec3(0.018, 0.022, 0.065), up);
    c += vec3(0.20, 0.16, 0.36) * exp(-abs(up) * 7.0) * 0.6;
#elif STYLE == 1 // christmas: warm stars, aurora of string lights, snow glow
    c = grade(vec3(0.16, 0.13, 0.24), vec3(0.015, 0.03, 0.085), up);
    for (int i = 0; i < 4; i++) {
        float fi = float(i), sag = 0.10 * abs(sin(az * 2.0 + fi * 1.9));
        float y = 0.26 + fi * 0.15 - sag + 0.02 * sin(az * 3.0 + t * 0.4 + fi);
        float q = up - y;
        c += vec3(0.05, 0.10, 0.07) * smoothstep(0.004, 0.001, abs(q)) * pat;
        float cell = az * (26.0 - fi * 3.0) / PI * 2.0, id = floor(cell), r = hash1(id + fi * 57.0);
        vec2 b = vec2((fract(cell) - 0.5) * 0.11, q + 0.013);
        float blink = 0.45 + 0.55 * smoothstep(-0.2, 0.6, sin(t * (1.2 + r * 2.0) + r * 40.0)) + 0.5 * beat;
        vec3 lamp = r < 0.25 ? vec3(1.0, 0.25, 0.22) : r < 0.5 ? vec3(0.25, 1.0, 0.45) : r < 0.75 ? vec3(1.0, 0.78, 0.30) : vec3(0.35, 0.62, 1.0);
        float l = length(b);
        c += lamp * blink * pat * (smoothstep(0.010, 0.005, l) + 0.35 * exp(-l * 46.0));
    }
    c += auroraBand(d, t, vec3(0.10, 0.75, 0.35), vec3(0.85, 0.18, 0.25), 0.8) * 0.7 * pat;
#elif STYLE == 2 // black hole, light bent around a dark disc
    vec3 h = normalize(vec3(0.55, 0.52, -0.65));
    float b = acos(clamp(dot(d, h), -1.0, 1.0));
    float rs = 0.085 * (1.0 + 0.03 * beat);
    vec3 bent = normalize(d + h * 0.0 - (h - d * dot(d, h)) * (rs * rs * 2.4 / max(b * b, 0.004)));
    c = starField(bent, 0.55, t) * smoothstep(rs * 1.2, rs * 2.4, b) * Show.x;
    starMask = 0.0;
    float dust = fbm3(bent * 2.4 + vec3(t * 0.01, 0.0, 0.0));
    c += mix(vec3(0.02, 0.01, 0.04), vec3(0.20, 0.07, 0.16), smoothstep(0.42, 0.8, dust)) * 0.8;
    vec3 rx = normalize(cross(vec3(0.25, 1.0, 0.1), h)), ry = cross(h, rx);
    vec2 p = vec2(dot(d, rx), dot(d, ry)) * step(0.0, dot(d, h));
    if (dot(d, h) > 0.0) {
        // disc seen at a low angle, plus its far side lifted over the hole by the lens
        vec2 q = vec2(p.x, p.y * 5.6 + p.x * 0.45);
        float r = length(q), a = atan(q.y, q.x);
        float swirl = fbm2(vec2(r * 34.0 - t * 0.5, a * 3.0 + t * 0.9 / (r * 6.0 + 0.4)));
        float disc = smoothstep(rs * 1.35, rs * 1.8, r) * smoothstep(rs * 7.0, rs * 2.2, r);
        float doppler = 1.0 + 0.75 * p.x / max(r, 0.02);
        vec3 hot = mix(vec3(1.0, 0.36, 0.08), vec3(1.0, 0.92, 0.78), smoothstep(rs * 4.0, rs * 1.5, r));
        float front = p.y * 5.6 + p.x * 0.45 < 0.0 ? 1.0 : smoothstep(rs * 0.98, rs * 1.04, b);
        float halo = smoothstep(rs * 1.02, rs * 1.16, b) * smoothstep(rs * 2.0, rs * 1.2, b);
        c *= smoothstep(rs * 0.99, rs * 1.03, b);
        c += hot * halo * (0.65 + 0.6 * swirl) * doppler * pat;
        c += hot * disc * front * (0.35 + 1.4 * swirl) * doppler * 1.25 * pat * (1.0 + 0.5 * beat);
        c += vec3(1.0, 0.45, 0.18) * 0.10 * exp(-r * 5.0);
        c += vec3(1.0, 0.95, 0.88) * smoothstep(0.004, 0.0, abs(b - rs * 1.05)) * 0.8;
    }
#elif STYLE == 3 // aurora
    c = grade(vec3(0.02, 0.085, 0.11), vec3(0.008, 0.012, 0.045), up);
    c += auroraBand(d, t, vec3(0.12, 1.0, 0.55), vec3(0.42, 0.22, 0.95), 1.0) * pat * (1.0 + 0.6 * beat);
#elif STYLE == 4 // nebula
    vec3 p = d * 1.9 + vec3(0.0, t * 0.008, t * 0.012);
    float w = fbm3(p);
    float n = fbm3(p * 1.4 + w * 2.6), m = fbm3(p * 2.3 - w * 1.9 + 9.0);
    c = vec3(0.012, 0.008, 0.045);
    c += vec3(0.34, 0.16, 0.98) * pow(smoothstep(0.30, 0.86, n), 1.7) * 1.15 * pat;
    c += vec3(1.0, 0.26, 0.72) * pow(smoothstep(0.42, 0.86, m), 2.0) * 1.15 * pat * (1.0 + 0.5 * beat);
    c += vec3(0.20, 0.60, 1.0) * pow(smoothstep(0.48, 0.92, n * m * 2.3), 2.0) * 0.8 * pat;
    starMask = 1.0 - 0.6 * smoothstep(0.5, 0.8, n);
#elif STYLE == 5 // matrix: falling columns that meet overhead
    float el = asin(clamp(up, -1.0, 1.0)), cols = 110.0;
    float x = (az / PI * 0.5 + 0.5) * cols, id = floor(x), r = hash1(id);
    float fall = el * 9.0 + t * (1.4 + 2.6 * r) + r * 60.0;
    float len = 7.0 + 9.0 * hash1(id + 7.0);
    float k = fract(fall / len);
    vec2 cell = vec2(id, floor(fall * 3.0));
    float on = step(0.32, hash2(cell + floor(t * 3.0 * r) * 0.37));
    vec2 q = vec2(fract(x), fract(fall * 3.0));
    float box = step(0.12, q.x) * step(q.x, 0.88) * step(0.14, q.y) * step(q.y, 0.86);
    float head = smoothstep(0.90, 0.99, 1.0 - k);
    c = vec3(0.0, 0.028, 0.014);
    c += box * on * pow(1.0 - k, 2.4) * vec3(0.06, 0.95, 0.36) * pat * (1.0 + 0.6 * beat);
    c += box * head * vec3(0.75, 1.0, 0.84) * pat;
    c *= smoothstep(-0.35, 0.05, up);
    starMask = 0.0;
#elif STYLE == 6 // synthwave sun over a grid
    c = mix(vec3(0.98, 0.22, 0.62), vec3(0.10, 0.02, 0.24), smoothstep(-0.02, 0.36, up));
    c = mix(c, vec3(0.025, 0.008, 0.09), smoothstep(0.3, 0.9, up));
    vec3 s = normalize(vec3(0.0, 0.17, -1.0));
    vec2 p = vec2(dot(d, vec3(1.0, 0.0, 0.0)), up - 0.17);
    if (d.z < 0.0) {
        float l = length(p), R = 0.235 * (1.0 + 0.04 * beat);
        float bars = step(0.0, sin(p.y * 118.0 + t * 1.5) + 0.35 + p.y * 9.0);
        vec3 sun = mix(vec3(1.0, 0.16, 0.52), vec3(1.0, 0.86, 0.32), smoothstep(-R, R, p.y));
        c = mix(c, sun, smoothstep(R, R - 0.004, l) * mix(1.0, bars, pat));
        c += vec3(1.0, 0.25, 0.65) * 0.30 * exp(-max(l - R, 0.0) * 9.0);
    }
    if (up < 0.0) {
        vec2 g = d.xz / -up;
        vec2 q = abs(fract(g * 0.9 + vec2(0.0, t * 0.9)) - 0.5);
        float w = 0.012 + 0.02 * length(g) * 0.12;
        float line = max(smoothstep(0.5 - w * 2.0, 0.5, q.x), smoothstep(0.5 - w * 2.0, 0.5, q.y));
        c = mix(vec3(0.05, 0.01, 0.12), vec3(0.35, 0.85, 1.0), line * exp(up * 0.5) * pat * 0.8);
    }
    starMask = smoothstep(0.25, 0.6, up);
#elif STYLE == 7 // pulsar
    c = grade(vec3(0.03, 0.05, 0.12), vec3(0.006, 0.01, 0.04), up);
    vec3 s = normalize(vec3(-0.4, 0.72, 0.55));
    float turn = t * 0.45;
    vec3 u = normalize(cross(s, vec3(0.1, 1.0, 0.3))), v = cross(s, u);
    vec2 p = vec2(dot(d, u), dot(d, v));
    float l = length(p), front = step(0.0, dot(d, s));
    vec2 ax = vec2(cos(turn), sin(turn));
    float side = abs(dot(p, vec2(-ax.y, ax.x)));
    float beam = exp(-side * (46.0 - 26.0 * smoothstep(0.0, 0.9, l))) * smoothstep(1.4, 0.0, l);
    c += vec3(0.25, 0.85, 1.0) * beam * 1.15 * pat * (0.8 + 0.6 * beat) * front;
    for (int i = 0; i < 3; i++) {
        float ring = fract(t * 0.16 + float(i) / 3.0);
        c += vec3(0.42, 0.30, 0.95) * smoothstep(0.02, 0.0, abs(l - ring * 1.2)) * (1.0 - ring) * 0.55 * pat * front;
    }
    c += vec3(0.85, 0.97, 1.0) * (smoothstep(0.022, 0.012, l) * 2.0 + 0.7 * exp(-l * 22.0)) * front * (0.85 + 0.35 * sin(t * 9.0) * Clock.w);
#elif STYLE == 8 // inferno
    vec2 p = d.xz / (abs(up) + 0.35) * 1.5;
    vec2 w = vec2(fbm2(p + t * 0.06), fbm2(p + 4.0 - t * 0.05));
    float n = fbm2(p * 1.2 + w * 2.2);
    float veins = pow(1.0 - abs(n * 2.0 - 0.98), 7.0);
    c = vec3(0.10, 0.012, 0.0) + vec3(0.52, 0.10, 0.01) * smoothstep(0.35, 0.8, w.x);
    c += vec3(1.0, 0.42, 0.05) * veins * 1.05 * pat * (1.0 + 0.7 * beat);
    c += vec3(1.0, 0.92, 0.55) * pow(veins, 5.0) * 1.1 * pat;
    c += vec3(0.75, 0.16, 0.0) * exp(-abs(up) * 5.0) * 0.55;
    starMask = 0.0;
#elif STYLE == 9 // thunderstorm
    float flashAt = floor(t * 0.42), f = fract(t * 0.42), r = hash1(flashAt);
    float flash = step(0.45, r) * (exp(-f * 16.0) + 0.6 * exp(-abs(f - 0.13) * 42.0));
    c = grade(vec3(0.11, 0.12, 0.17), vec3(0.035, 0.04, 0.065), up);
    vec3 cl = cloudsLayer(d, t * 2.2, vec3(0.05, 0.055, 0.08), vec3(0.27, 0.29, 0.38), 0.18, 1.1);
    c = c * 0.45 + cl * pat;
    float fa = r * 6.28;
    float near = max(0.0, dot(normalize(vec3(d.x, 0.0, d.z)), vec3(cos(fa), 0.0, sin(fa))));
    c += vec3(0.62, 0.66, 1.0) * flash * (0.10 + 0.55 * pow(near, 5.0)) * (0.4 + cl.b * 3.0);
    float bolt = az - atan(cos(fa), sin(fa));
    bolt = atan(sin(bolt), cos(bolt));
    float path = (fgfNoise2(vec2(up * 13.0, flashAt)) - 0.5) * 0.24 + (fgfNoise2(vec2(up * 47.0, flashAt)) - 0.5) * 0.05;
    float bd = abs(bolt - path);
    c += vec3(0.85, 0.88, 1.0) * flash * step(up, 0.5) * step(0.0, up) * (smoothstep(0.006, 0.0, bd) * 2.2 + 0.35 * exp(-bd * 26.0));
    starMask = 0.0;
#elif STYLE == 10 // frost night
    c = grade(vec3(0.20, 0.36, 0.52), vec3(0.03, 0.075, 0.17), up);
    vec2 p = d.xz / (abs(up) + 0.30);
    for (int i = 0; i < 4; i++) {
        float fi = float(i);
        float y = length(p + vec2(0.25 * sin(fi), 0.2)) * (1.0 + 0.1 * fi) + 0.36 * fgfNoise2(p * 1.3 + vec2(fi * 3.0, t * 0.10)) + 0.05 * sin(t * 0.3 + fi);
        c += vec3(0.62, 0.90, 1.0) * exp(-abs(y - 0.45 - fi * 0.42) * 13.0) * 0.38 * pat * (1.0 + 0.5 * beat);
    }
    float ice = pow(fgfNoise2(p * 42.0 + 3.0), 14.0);
    c += ice * 0.8 * (0.5 + 0.5 * sin(t * 2.0 + p.x * 30.0));
#elif STYLE == 11 // prism rays
    c = grade(vec3(0.06, 0.03, 0.14), vec3(0.018, 0.012, 0.06), up);
    float a = az + 0.12 * sin(t * 0.2);
    float el = 1.0 - up;
    for (int i = 0; i < 11; i++) {
        float fi = float(i), at = fi / 11.0 * 2.0 * PI + 0.35 * sin(t * 0.13 + fi * 2.1) + el * 0.55 * sin(t * 0.17 + fi);
        float dd = abs(atan(sin(a - at), cos(a - at)));
        float w = 0.05 + 0.05 * hash1(fi);
        c += mix(hue(fi / 11.0 + t * 0.01), vec3(1.0), 0.18) * exp(-dd * dd / (w * w)) * 0.55 * pat * (0.7 + 0.5 * sin(t * 0.6 + fi * 1.7) * Clock.w + 0.6 * beat) * smoothstep(-0.05, 0.25, up);
    }
    c += vec3(1.0) * exp(-el * 34.0) * 0.8;
#elif STYLE == 12 // galaxy: tilted band with dust lanes
    vec3 axis = normalize(vec3(0.45, 0.62, 0.35));
    float band = dot(d, axis);
    vec3 q = d * 3.1 + vec3(t * 0.006);
    float n = fbm3(q), dust = fbm3(q * 2.1 + n * 1.6);
    float core = exp(-band * band * 16.0), wide = exp(-band * band * 5.0);
    c = vec3(0.010, 0.010, 0.036) + vec3(0.10, 0.06, 0.25) * wide * n;
    c += mix(vec3(0.42, 0.38, 0.98), vec3(1.0, 0.72, 0.86), smoothstep(0.35, 0.7, n)) * core * pow(n, 1.4) * 1.35 * pat * (1.0 + 0.35 * beat);
    c *= 1.0 - 0.80 * smoothstep(0.42, 0.66, dust) * core * pat;
    c += starField(normalize(d + 0.02), 0.9, t) * core * 0.6 * Show.x;
#elif STYLE == 13 // comets
    c = grade(vec3(0.05, 0.07, 0.17), vec3(0.01, 0.014, 0.05), up);
    for (int i = 0; i < 6; i++) {
        float fi = float(i), r = hash1(fi + 3.0), sp = 0.028 + 0.03 * r;
        float a = fi * 1.31 + t * sp, el = 0.25 + 0.85 * hash1(fi + 11.0);
        vec3 h = vec3(cos(a) * cos(el), sin(el), sin(a) * cos(el));
        vec3 dir = normalize(vec3(-sin(a), 0.22 * (r - 0.3), cos(a)));
        vec3 rel = d - h;
        float along = -dot(rel, dir), side = length(rel + dir * along);
        float tail = smoothstep(0.75, 0.0, along) * step(0.0, along) * exp(-side * side / (0.0003 + 0.006 * along * along + 0.0011 * along));
        vec3 tint = mix(vec3(0.42, 0.72, 1.0), vec3(1.0, 0.62, 0.95), r);
        c += tint * tail * (0.55 + 0.5 * fgfNoise2(vec2(along * 36.0 - t * 3.0, side * 160.0))) * pat * (1.0 + 0.6 * beat);
        c += vec3(1.0) * (smoothstep(0.012, 0.004, length(rel)) + 0.5 * exp(-length(rel) * 52.0));
    }
#elif STYLE == 14 // star rain
    c = grade(vec3(0.13, 0.07, 0.24), vec3(0.018, 0.016, 0.075), up);
    float el = asin(clamp(up, -1.0, 1.0));
    for (int i = 0; i < 3; i++) {
        float fi = float(i), cols = 46.0 + fi * 34.0;
        float x = (az / PI * 0.5 + 0.5) * cols, id = floor(x), r = hash1(id + fi * 91.0);
        float k = fract(el * (0.55 + 0.12 * fi) + t * (0.09 + 0.11 * r) + r * 9.0);
        float w = abs(fract(x) - 0.5) * cos(el);
        float trail = pow(1.0 - k, 9.0) * smoothstep(0.10, 0.0, w);
        c += mix(vec3(0.66, 0.76, 1.0), vec3(1.0, 0.70, 0.96), r) * trail * (1.0 - 0.22 * fi) * step(0.35, hash1(id + 5.0 * fi)) * pat * (1.0 + 0.7 * beat);
    }
#elif STYLE == 15 // deep sea light
    vec2 p = d.xz / (abs(up) + 0.45) * 2.1;
    float l = 0.0;
    vec2 q = p;
    for (int i = 0; i < 4; i++) {
        q += vec2(sin(q.y * 1.7 + t * 0.35 + float(i)), cos(q.x * 1.6 - t * 0.30)) * 0.55;
        l += pow(1.0 - abs(fgfNoise2(q * 1.05 + float(i) * 3.0) * 2.0 - 1.0), 12.0) / (1.0 + float(i) * 0.5);
    }
    c = grade(vec3(0.02, 0.20, 0.23), vec3(0.0, 0.10, 0.14), up);
    c += vec3(0.32, 1.0, 0.86) * l * 0.55 * pat * (1.0 + 0.6 * beat);
    starMask = 0.25;
#elif STYLE == 16 // blood moon
    c = grade(vec3(0.42, 0.035, 0.04), vec3(0.065, 0.004, 0.018), up);
    c += cloudsLayer(d, t, vec3(0.10, 0.0, 0.01), vec3(0.62, 0.07, 0.07), 0.38, 0.9) * 0.7 * pat;
    starMask = 0.7;
#elif STYLE == 17 // golden hour
    c = mix(vec3(1.0, 0.66, 0.30), vec3(0.62, 0.28, 0.36), smoothstep(0.0, 0.32, up));
    c = mix(c, vec3(0.17, 0.13, 0.32), smoothstep(0.2, 0.95, up));
    c += cloudsLayer(d, t * 0.7, vec3(0.42, 0.17, 0.20), vec3(1.0, 0.66, 0.36), 0.38, 0.8) * 0.55 * pat;
    starMask = smoothstep(0.45, 0.9, up) * 0.6;
#elif STYLE == 18 // cotton pastel
    vec2 p = d.xz / (abs(up) + 0.40) * 0.9;
    float a = fbm2(p + t * 0.12), b2 = fbm2(p * 1.3 + a * 2.2 - t * 0.12 + 5.0);
    c = mix(vec3(0.56, 0.78, 0.98), vec3(0.98, 0.74, 0.90), smoothstep(0.28, 0.72, a));
    c = mix(c, vec3(1.0, 0.93, 0.76), smoothstep(0.46, 0.78, b2) * pat);
    c = mix(c, vec3(0.76, 0.70, 0.98), smoothstep(0.52, 0.2, b2) * 0.7 * pat);
    c *= 0.88 + 0.10 * beat;
    starMask = 0.12;
#elif STYLE == 19 // cherry night
    c = mix(vec3(0.98, 0.60, 0.80), vec3(0.34, 0.14, 0.42), smoothstep(-0.02, 0.5, up));
    c = mix(c, vec3(0.13, 0.06, 0.24), smoothstep(0.4, 1.0, up));
    for (int i = 0; i < 3; i++) { // petals
        float fi = float(i), sc = 9.0 + 6.0 * fi;
        float round_ = floor(2.0 * PI * sc / 1.6 + 0.5); // whole cells around the horizon, otherwise there is a seam in the north
        vec2 q = vec2(az / (2.0 * PI) * round_ + 0.8 * sin(t * 0.3 + up * 4.0 + fi), up * sc + t * (0.42 + 0.14 * fi));
        vec2 id = floor(q);
        vec2 r = hash22(vec2(mod(id.x, round_), id.y) + fi * 31.0);
        vec2 e = fract(q) - 0.25 - 0.5 * r;
        float an = t * (0.6 + r.x) + r.y * 6.3;
        e = mat2(cos(an), sin(an), -sin(an), cos(an)) * e;
        float petal = smoothstep(0.075, 0.06, length(e * vec2(1.0, 1.9 + sin(an * 1.3))));
        c = mix(c, vec3(1.0, 0.78, 0.88), petal * step(0.55, r.x) * 0.85 * pat);
    }
    c += cloudsLayer(d, t * 0.6, vec3(0.42, 0.18, 0.42), vec3(1.0, 0.66, 0.84), 0.46, 0.8) * 0.35;
    starMask = smoothstep(0.2, 0.7, up);
#elif STYLE == 20 // plasma waves
    vec2 p = d.xz / (abs(up) + 0.5) * 2.6;
    float v = sin(p.x * 1.6 + t * 0.7) + sin(p.y * 1.9 - t * 0.5) + sin((p.x + p.y) * 1.2 + t * 0.4) + sin(length(p) * 2.3 - t * 0.9 - beat * 2.0);
    c = 0.5 + 0.5 * cos(vec3(0.0, 2.1, 4.2) + v * 1.15 * pat + vec3(2.2, 3.4, 0.6));
    c = mix(vec3(0.05, 0.02, 0.16), c * vec3(0.66, 0.42, 1.0), 0.72);
    starMask = 0.15;
#elif STYLE == 21 // glass cells
    vec2 p = d.xz / (abs(up) + 0.55) * 3.1;
    vec2 g = floor(p), f = fract(p);
    float d1 = 8.0, d2 = 8.0, idn = 0.0;
    for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
        vec2 o = vec2(x, y), r = hash22(g + o);
        float l = length(o + 0.5 + 0.38 * sin(t * 0.4 + 6.28 * r) - f);
        if (l < d1) { d2 = d1; d1 = l; idn = r.x; } else d2 = min(d2, l);
    }
    float e = d2 - d1;
    c = mix(vec3(0.02, 0.022, 0.075), vec3(0.07, 0.06, 0.19), idn);
    c += mix(vec3(0.49, 0.56, 0.96), vec3(0.83, 0.39, 0.92), idn) * (smoothstep(0.075, 0.0, e) + 0.35 * exp(-e * 9.0)) * pat * (0.85 + 0.7 * beat);
    starMask = 0.5;
#elif STYLE == 22 // Atomic: glacier blue galaxy with the atom as a star sign
    vec3 q = d * 2.2 + vec3(t * 0.008, 0.0, 0.0);
    float w = fbm3(q), n = fbm3(q * 1.6 + w * 2.1);
    float diag = exp(-pow(dot(d, normalize(vec3(0.5, -0.6, 0.6))), 2.0) * 5.0);
    c = vec3(0.008, 0.030, 0.075) + vec3(0.03, 0.26, 0.60) * smoothstep(0.25, 0.8, n) * pat;
    c += vec3(0.42, 0.92, 1.0) * pow(smoothstep(0.42, 0.88, n), 2.0) * diag * 1.2 * pat;
    c += vec3(0.20, 0.24, 1.0) * smoothstep(0.35, 0.8, w) * (1.0 - diag) * 0.55 * pat;
    vec3 h = normalize(vec3(0.0, 0.62, -0.78));
    vec3 u = vec3(1.0, 0.0, 0.0), v = cross(u, h);
    vec2 p = vec2(dot(d, u), -dot(d, v)) / 0.27;
    if (dot(d, h) > 0.0) {
        float f = atom(p, t * 0.12);
        c += vec3(0.62, 0.70, 1.0) * (smoothstep(0.018, 0.0, abs(f)) * 0.9 + 0.30 * exp(-abs(f) * 11.0)) * (0.75 + 0.35 * sin(t * 0.8) + 0.8 * beat);
        c += vec3(0.42, 0.50, 0.95) * smoothstep(0.01, -0.02, f) * 0.22;
    }
#elif STYLE == 23 // silent night: huge moon, two rows of snowy pines, falling snow
    c = grade(vec3(0.20, 0.33, 0.52), vec3(0.015, 0.035, 0.11), up);
    vec4 mo = moonDisc(d, normalize(vec3(0.45, 0.34, -0.8)), 0.17, 0.0, vec3(0.98, 0.95, 0.86));
    c = mix(c, mo.rgb, mo.a) + vec3(0.42, 0.50, 0.62) * exp(-acos(clamp(dot(d, normalize(vec3(0.45, 0.34, -0.8))), -1.0, 1.0)) * 4.5) * 0.7;
    for (int i = 0; i < 2; i++) {
        float fi = float(i), n = 30.0 + 18.0 * (1.0 - fi), cell = az / (2.0 * PI) * n, id = floor(cell), r = hash1(id + fi * 91.0);
        float hill = 0.05 + 0.035 * sin(az * 3.0 + fi * 2.0) - fi * 0.035, tall = (0.07 + 0.09 * r) * (0.8 + 0.4 * fi), x = abs(fract(cell) - 0.5) / n * 2.0 * PI;
        float q = clamp((up - hill) / tall, 0.0, 1.0), wide = (1.0 - q) * tall * 0.27 * (0.72 + 0.28 * fract(q * 4.0) * -1.0 + 0.28);
        float tree = smoothstep(0.003, -0.001, x - wide) * step(up, hill + tall), ground = smoothstep(0.003, -0.002, up - hill);
        vec3 pine = mix(vec3(0.06, 0.13, 0.17), vec3(0.62, 0.74, 0.88), smoothstep(0.55, 0.95, 1.0 - fract(q * 4.0)) * 0.75) * (0.55 + 0.35 * fi);
        c = mix(c, pine, tree);
        c = mix(c, mix(vec3(0.42, 0.55, 0.74), vec3(0.72, 0.82, 0.94), smoothstep(-0.05, 0.08, up)) * (0.7 + 0.3 * fi), ground);
        starMask *= (1.0 - tree) * (1.0 - ground);
    }
    starMask *= 1.0 - mo.a;
    for (int i = 0; i < 4; i++) {
        float fi = float(i), s = 16.0 + fi * 9.0;
        float round_ = floor(2.0 * PI * s + 0.5);
        vec2 g = vec2(az / (2.0 * PI) * round_, up * s * 1.2 + t * (0.9 + fi * 0.25)) + vec2(sin(t * 0.4 + fi) * 0.4, 0.0), id = floor(g);
        id.x = mod(id.x, round_);
        vec2 o = vec2(hash2(id + fi * 13.0), hash2(id + 7.0 + fi * 13.0)) * 0.6 + 0.2;
        c += vec3(0.85, 0.92, 1.0) * smoothstep(0.10, 0.02, length(fract(g) - o)) * step(0.45, hash2(id + 3.0)) * 0.7 * pat;
    }
#elif STYLE == 24 // candy swirl around the zenith
    float ra = acos(clamp(up, -1.0, 1.0)), sw = az * 3.0 + ra * 5.0 - t * 0.12 + 0.5 * fgfNoise2(d.xz * 3.0);
    float stripe = smoothstep(-0.25, 0.25, sin(sw));
    c = mix(vec3(0.42, 0.03, 0.07), vec3(0.80, 0.66, 0.66), stripe * 0.75) * mix(0.55, 1.0, fgfNoise3(vec3(cos(sw) * 1.2 + 4.0, sin(sw) * 1.2 + 4.0, ra * 6.0)));
    c *= smoothstep(1.75, 0.5, ra) * (0.75 + 0.35 * beat);
    c = mix(grade(vec3(0.30, 0.08, 0.13), vec3(0.10, 0.015, 0.04), up), c, clamp(pat * 0.8, 0.0, 1.0) * smoothstep(0.0, 0.35, up));
    vec3 gd = floor(d * 60.0);
    c += vec3(1.0, 0.76, 0.32) * step(0.994, hash1(dot(gd, vec3(1.0, 57.0, 113.0)))) * (0.5 + 0.5 * sin(t * 2.0 + gd.x)) * smoothstep(0.02, 0.2, up);
    starMask = 0.5;
#elif STYLE == 25 // santa in front of the moon
    c = grade(vec3(0.13, 0.22, 0.42), vec3(0.01, 0.02, 0.08), up);
    vec3 mh = normalize(vec3(-0.35, 0.55, -0.75)), mu = normalize(cross(vec3(0.0, 1.0, 0.0), mh)), mv = cross(mh, mu);
    vec4 mo = moonDisc(d, mh, 0.22, 0.0, vec3(1.0, 0.93, 0.74));
    c += vec3(0.55, 0.48, 0.34) * exp(-acos(clamp(dot(d, mh), -1.0, 1.0)) * 4.0) * 0.8;
    c = mix(c, mo.rgb, mo.a);
    starMask = 1.0 - mo.a;
    if (dot(d, mh) > 0.0) {
        float run = fract(t / 26.0) * 2.0 - 1.0;
        vec2 p = vec2(-dot(d, mu), dot(d, mv)) - vec2(run * 0.75, 0.05 - run * run * 0.10 + 0.012 * sin(t * 1.3));
        float ink = 1e3;
        for (int i = 0; i < 4; i++) { // reindeer
            vec2 q = p - vec2(0.035 + float(i) * 0.042, 0.006 * sin(t * 6.0 + float(i) * 1.7));
            ink = min(ink, length(q * vec2(0.55, 1.0)) - 0.0062);
            ink = min(ink, length(q - vec2(0.012, 0.010)) - 0.0042);
            float leg = 0.006 * sin(t * 9.0 + float(i));
            ink = min(ink, max(abs(q.x - 0.007 - leg * (-q.y) * 60.0) - 0.0011, abs(q.y + 0.009) - 0.008));
            ink = min(ink, max(abs(q.x + 0.007 + leg * (-q.y) * 60.0) - 0.0011, abs(q.y + 0.009) - 0.008));
            ink = min(ink, max(abs(abs(q.x - 0.014) - 0.003 - (q.y - 0.014) * 0.3) - 0.0008, abs(q.y - 0.018) - 0.005));
        }
        ink = min(ink, max(abs(p.y - 0.001) - 0.0006, abs(p.x - 0.09) - 0.085));
        vec2 s = p + vec2(0.012, 0.0);
        ink = min(ink, max(abs(s.x) - 0.020, abs(s.y + 0.001 - s.x * 0.12) - 0.0075)); // sleigh
        ink = min(ink, max(abs(s.x) - 0.026, abs(s.y + 0.0135) - 0.0011));
        ink = min(ink, length(s - vec2(-0.004, 0.013)) - 0.0085);
        ink = min(ink, length(s - vec2(-0.003, 0.025)) - 0.0048);
        ink = min(ink, length(s - vec2(-0.017, 0.012)) - 0.0095);
        float m = smoothstep(0.0012, -0.0006, ink);
        c = mix(c, vec3(0.02, 0.025, 0.05), m);
        starMask *= 1.0 - m;
        if (s.x < 0.0) { // glitter behind it
            vec2 g = vec2(s.x + run * 0.75, s.y) * 160.0, id = floor(g);
            float tail = smoothstep(-0.55, 0.0, s.x) * smoothstep(0.030 - s.x * 0.05, 0.0, abs(s.y + s.x * 0.05));
            c += vec3(1.0, 0.84, 0.46) * step(0.72, hash2(id)) * (0.4 + 0.6 * sin(t * 7.0 + hash2(id + 3.0) * 30.0)) * tail * smoothstep(0.5, 0.1, length(fract(g) - 0.5)) * 1.6 * pat;
        }
    }
#elif STYLE == 26 // golden star
    c = grade(vec3(0.42, 0.27, 0.30), vec3(0.03, 0.03, 0.11), up);
    vec3 h = normalize(vec3(0.0, 0.62, -0.78)), u = vec3(1.0, 0.0, 0.0), v = cross(u, h);
    vec2 p = vec2(dot(d, u), -dot(d, v));
    if (dot(d, h) > 0.0) {
        float r = length(p), pulse = 1.0 + 0.10 * sin(t * 0.9) + 0.45 * beat;
        float cross4 = 0.0016 / (abs(p.x) + 0.0016) * exp(-abs(p.y) * 3.4) + 0.0016 / (abs(p.y) + 0.0016) * exp(-abs(p.x) * 6.0);
        vec2 e = vec2(p.x + p.y, p.x - p.y) * 0.7071;
        float diag = 0.0010 / (abs(e.x) + 0.0010) * exp(-abs(e.y) * 11.0) + 0.0010 / (abs(e.y) + 0.0010) * exp(-abs(e.x) * 11.0);
        vec2 way = p / max(r, 1e-4);
        float rays = pow(fgfNoise3(vec3(way * 5.0 + 20.0, t * 0.15)) * 0.6 + fgfNoise3(vec3(way * 12.0 + 40.0, t * 0.1)) * 0.4, 3.0) * exp(-r * 2.4);
        c += vec3(1.0, 0.86, 0.58) * (cross4 * 0.9 + diag * 0.7 + exp(-r * 34.0) * 1.7 + exp(-r * 6.0) * 0.34 + rays * 1.2 * pat) * pulse;
    }
    c += cloudsLayer(d, t * 0.5, vec3(0.13, 0.08, 0.16), vec3(0.62, 0.40, 0.34), 0.58, 0.8) * 0.45 * smoothstep(0.5, 0.05, up) * pat;
#elif STYLE == 27 // sea of clouds: low sun, the clouds themselves come from clouds.fsh
    vec3 h = normalize(vec3(-0.86, 0.20, -0.42));
    float s = max(dot(d, h), 0.0), low = exp(-abs(up) * 4.2);
    c = mix(vec3(0.60, 0.52, 0.62), vec3(0.13, 0.25, 0.47), smoothstep(-0.02, 0.62, up));
    c = mix(c, vec3(0.98, 0.62, 0.34), low * (0.34 + 0.66 * pow(s, 2.2)));
    c += vec3(1.0, 0.64, 0.30) * (0.30 * pow(s, 9.0) + 0.42 * pow(s, 70.0));
    c += vec3(1.0, 0.92, 0.74) * (smoothstep(0.99885, 0.99935, s) + 0.7 * pow(s, 900.0));
    // thin ice clouds far above the thick ones
    vec2 q = d.xz / (up + 0.16) * vec2(0.9, 2.3) + t * 0.004;
    float veil = up > 0.0 ? smoothstep(0.46, 0.86, fbm2(q + fbm2(q * 0.7) * 1.4)) * smoothstep(0.02, 0.22, up) : 0.0;
    c = mix(c, mix(vec3(0.94, 0.72, 0.66), vec3(1.0, 0.82, 0.58), s), veil * 0.42 * pat);
    starMask = smoothstep(0.55, 0.95, up) * 0.35;
#elif STYLE == 28 // christmas eve: heavy flakes in layers, moon halo, glow of a village at the horizon
    c = grade(vec3(0.22, 0.31, 0.50), vec3(0.018, 0.035, 0.095), up);
    c += vec3(1.0, 0.60, 0.26) * exp(-abs(up - 0.01) * 11.0) * (0.24 + 0.14 * fgfNoise2(vec2(az * 5.0, 1.0))) * pat;
    c += cloudsLayer(d, t * 0.4, vec3(0.10, 0.15, 0.27), vec3(0.42, 0.50, 0.68), 0.50, 0.9) * 0.55 * smoothstep(0.62, 0.10, up);
    float halo = acos(clamp(dot(d, Moon.xyz), -1.0, 1.0));
    c += vec3(0.62, 0.74, 1.0) * (0.22 * exp(-halo * 5.0) + 0.10 * smoothstep(0.03, 0.0, abs(halo - 0.38)));
    // flakes fall down the inside of a dome; every layer is larger, faster and softer than the one before
    for (int i = 0; i < 6; i++) {
        float fi = float(i), cells = 70.0 - fi * 10.0, high = asin(clamp(up, -1.0, 1.0));
        vec2 q = vec2(az / PI * floor(cells), high / PI * cells * 1.15 + t * (0.45 + fi * 0.16));
        q.x += sin(t * 0.35 + fi * 2.0 + high * 5.0) * 0.45;
        vec2 id = floor(q), f = fract(q) - 0.5;
        id.x = mod(id.x, 2.0 * floor(cells)); // closes the seam behind the viewer
        float r = hash2(id + fi * 31.0);
        if (r > 0.58) continue;
        f -= (vec2(hash2(id + 3.7 + fi), hash2(id + 9.1 + fi)) - 0.5) * 0.62;
        float wide = cos(high), l = length(f * vec2(max(wide, 0.15), 1.0)), big = 0.05 + 0.09 * r;
        c += vec3(0.90, 0.95, 1.0) * smoothstep(big, big * 0.25, l) * (0.30 + 0.11 * fi) * smoothstep(0.02, 0.35, wide) * pat;
    }
    starMask = 0.45;
#elif STYLE == 29 // no sky
    c = ColorA.rgb;
    starMask = 0.0;
#elif STYLE == 31 // new year's eve
    c = grade(vec3(0.17, 0.15, 0.30), vec3(0.010, 0.014, 0.050), up);
    c += vec3(1.0, 0.62, 0.34) * exp(-abs(up) * 13.0) * 0.16;
    float part = floor(az / PI * 2.0 + 0.5), near = az - part * PI * 0.5, other = near > 0.0 ? 1.0 : -1.0; // four fields around the viewer
    vec3 far = distantFireworks(vec2(near, up * 1.15), t + mod(part, 4.0) * 31.7, 0.56);
    if (abs(near) > 0.42) far += distantFireworks(vec2(near - other * PI * 0.5, up * 1.15), t + mod(part + other, 4.0) * 31.7, 0.56); // shells that reach over from the next field
    c += far * (0.75 + 0.6 * beat) * pat;
    starMask = 0.7;
#elif STYLE == 32 // summer day
    c = grade(vec3(0.70, 0.83, 0.97), vec3(0.22, 0.46, 0.88), up);
    c += cloudsLayer(d, t * 0.4, vec3(0.16, 0.14, 0.10), vec3(0.34, 0.30, 0.20), 0.50, 1.6) * smoothstep(0.03, 0.25, up) * pat;
    starMask = 0.0;
#elif STYLE == 33 // rose dawn
    c = grade(vec3(0.99, 0.72, 0.55), vec3(0.36, 0.40, 0.72), up);
    c += vec3(1.0, 0.55, 0.62) * exp(-abs(up - 0.12) * 6.0) * 0.30;
    c += cloudsLayer(d, t * 0.3, vec3(0.55, 0.30, 0.45), vec3(1.0, 0.82, 0.70), 0.55, 2.2) * smoothstep(0.03, 0.25, up) * 0.45 * pat;
    starMask = 0.15;
#elif STYLE == 34 // ringed world: a planet with rings, moons, blue star clouds, a bright bank of haze on the horizon
    vec3 q = d * 2.0 + vec3(t * 0.006, 0.0, 0.0);
    float w = fbm3(q + 3.0), n = fbm3(q * 1.7 + w * 2.0);
    c = grade(vec3(0.030, 0.050, 0.090), vec3(0.004, 0.008, 0.024), up);
    c += vec3(0.05, 0.32, 0.72) * smoothstep(0.32, 0.76, n) * pat + vec3(0.55, 0.90, 1.0) * pow(smoothstep(0.47, 0.88, n), 2.0) * 0.8 * pat;
    c += vec3(0.12, 0.18, 0.60) * smoothstep(0.38, 0.80, w) * 0.6 * pat;
    c += starField(normalize(d + 0.03), 0.8, t) * 0.5 * Show.x;
    vec3 sun = normalize(vec3(-0.7, 0.35, 0.5));
    for (int i = 0; i < 4; i++) { // 0 = the planet, the others are moons
        vec3 h = i == 0 ? normalize(vec3(0.62, 0.52, -0.62)) : i == 1 ? normalize(vec3(-0.80, 0.34, -0.45)) : i == 2 ? normalize(vec3(-0.30, 0.22, 0.90)) : normalize(vec3(0.10, 0.30, -0.95));
        float r = i == 0 ? 0.24 : i == 1 ? 0.085 : i == 2 ? 0.055 : 0.030, facing = dot(d, h);
        if (facing < 0.55) continue;
        vec3 u = normalize(cross(vec3(0.0, 1.0, 0.0), h)), v = cross(h, u);
        vec2 p = vec2(dot(d, u), dot(d, v)) / facing / r;
        float l = length(p), veil = smoothstep(0.02, 0.30, up);
        if (i == 0) p = mat2(0.93, 0.36, -0.36, 0.93) * p;
        if (l < 1.0) {
            float z = sqrt(1.0 - l * l);
            vec3 no = normalize(u * p.x + v * p.y - h * z);
            float lit = smoothstep(-0.15, 0.9, dot(no, sun));
            float bands = i == 0 ? fbm2(vec2(p.x * 0.7 + t * 0.01, p.y * 5.0 + 0.6 * fbm2(p * 3.0))) : fbm2(p * 4.0 + float(i) * 9.0);
            vec3 skin = i == 0 ? mix(vec3(0.05, 0.22, 0.34), vec3(0.62, 0.88, 0.94), bands) : mix(vec3(0.20, 0.23, 0.28), vec3(0.72, 0.78, 0.84), bands);
            c = mix(c, skin * (0.06 + 1.1 * lit) + vec3(0.15, 0.55, 0.85) * pow(1.0 - z, 3.0) * 0.5, smoothstep(1.0, 0.985, l) * veil);
            starMask = 0.0;
        } else c += vec3(0.12, 0.45, 0.75) * exp(-(l - 1.0) * 9.0) * 0.22 * veil;
        if (i == 0) {
            vec2 e = vec2(p.x, p.y * 3.4);
            float ring = length(e), grain = fgfNoise2(vec2(ring * 26.0, 1.0)) * 0.6 + fgfNoise2(vec2(ring * 70.0, 5.0)) * 0.4;
            float a = smoothstep(1.32, 1.40, ring) * smoothstep(2.35, 2.25, ring) * (0.35 + 0.65 * grain) * (1.0 - 0.85 * smoothstep(0.04, 0.0, abs(ring - 1.92)));
            if (l < 1.0 && p.y > 0.0) a = 0.0; // the far half runs behind the planet
            c = mix(c, mix(vec3(0.35, 0.50, 0.60), vec3(0.88, 0.95, 1.0), grain), a * 0.85 * veil);
        }
    }
    c = mix(c, vec3(0.74, 0.82, 0.90), exp(-abs(up) * 11.0) * 0.85);
#elif STYLE == 35 // ion storm: folds of electric light with a web of sparks
    c = grade(vec3(0.02, 0.09, 0.16), vec3(0.003, 0.010, 0.030), up);
    vec2 p = d.xz / (abs(up) + 0.30) * 1.3;
    float a = fbm2(p + vec2(t * 0.05, -t * 0.03)), b = fbm2(p * 1.7 + a * 2.2 - t * 0.06);
    float f = pow(1.0 - abs(b * 2.0 - 1.0), 7.0), g = pow(1.0 - abs(fbm2(p * 3.1 - a * 2.0 + t * 0.09) * 2.0 - 1.0), 14.0);
    float open = smoothstep(0.0, 0.25, up);
    c += (vec3(0.0, 0.45, 0.85) * f * 0.65 + vec3(0.65, 0.96, 1.0) * f * f * 0.55 + vec3(0.25, 0.80, 1.0) * g * 0.6) * open * pat * (1.0 + 0.8 * beat);
    c += vec3(0.10, 0.40, 0.62) * exp(-abs(up) * 9.0) * 0.6;
    starMask = 1.0 - 0.8 * f * open;
#elif STYLE == 36 // crystal aurora: curtains of light broken by huge facets
    c = grade(vec3(0.015, 0.06, 0.10), vec3(0.004, 0.012, 0.035), up);
    vec2 p = d.xz / (abs(up) + 0.45) * 3.0, cell = floor(p);
    float near = 9.0, second = 9.0, id = 0.0;
    for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
        vec2 o = vec2(x, y), at = o + hash22(cell + o) - fract(p);
        float l = dot(at, at);
        if (l < near) { second = near; near = l; id = hash2(cell + o + 3.0); } else second = min(second, l);
    }
    vec3 bent = normalize(d + (vec3(id, fract(id * 7.3), fract(id * 13.1)) - 0.5) * 0.16);
    c += auroraBand(bent, t, vec3(0.05, 0.95, 0.85), vec3(0.10, 0.42, 1.0), 0.6) * 1.15 * pat * (1.0 + 0.5 * beat);
    c += vec3(0.45, 0.90, 1.0) * smoothstep(0.05, 0.0, sqrt(second) - sqrt(near)) * 0.10 * smoothstep(0.05, 0.4, up) * pat;
#elif STYLE == 37 // glacier morning: clear blue with thin ice clouds, for bright days
    c = grade(vec3(0.80, 0.93, 0.98), vec3(0.10, 0.42, 0.72), up);
    c += cloudsLayer(d, t * 0.25, vec3(0.10, 0.12, 0.13), vec3(0.24, 0.25, 0.25), 0.52, 2.6) * smoothstep(0.03, 0.3, up) * pat;
    c += vec3(0.9, 1.0, 1.0) * exp(-abs(up) * 12.0) * 0.12;
    starMask = 0.0;
#else // custom colours
    c = mix(ColorB.rgb, ColorA.rgb, smoothstep(-0.02, 0.65, up));
    c += auroraBand(d, t, ColorC.rgb, mix(ColorC.rgb, ColorB.rgb, 0.6), 1.0) * pat * (1.0 + 0.6 * beat);
#endif
    return c;
}

void main() {
#ifdef MAP
    vec3 d = skyFromMap(ray.xy);
#else
    vec3 d = normalize(ray);
#endif
    float t = Clock.x, beat = Music.x;
    float mask;
    vec3 c = paint(d, t, beat, Music.y, mask);
#ifdef WORLD // the flat pictures carry the shape of the screen in View
    // bright by day: a blue day sky that keeps a little of the chosen one, the stars go
    if (View.x > 0.001) {
        vec3 day = grade(vec3(0.72, 0.84, 0.98), vec3(0.30, 0.54, 0.92), d.y);
        if (d.y > 0.03) day += cloudsLayer(d, t * 0.4, vec3(0.25), vec3(0.38), 0.55, 1.6) * smoothstep(0.03, 0.25, d.y) / 0.82;
        c = mix(c, mix(day, c, 0.18), View.x);
    }
    mask *= (1.0 - View.x) * (1.0 - View.y);
    float rain = View.y;
#else
    float rain = 0.0;
#endif
    float horizon = smoothstep(-0.02, 0.18, d.y);
    if (mask * Show.x * horizon > 0.001) c += starField(d, 0.42, t) * mask * Show.x * horizon;
    if (mask * Show.y * horizon > 0.001) c += constellations(d, t) * mask * Show.y * horizon;
    if (Show.z * horizon > 0.001) c += shootingStars(d, t, 0.22, 0.32) * Show.z * horizon * max(mask, 0.3) * (1.0 - rain);
#if STYLE != 27 && STYLE != 29
    if (Show.w > 0.5) {
#if STYLE == 16
        vec4 m = moonDisc(d, Moon.xyz, 0.075, 0.0, vec3(1.0, 0.24, 0.18));
#elif STYLE == 10
        vec4 m = moonDisc(d, Moon.xyz, 0.055, Moon.w, vec3(0.86, 0.95, 1.0));
#else
        vec4 m = moonDisc(d, Moon.xyz, 0.045, Moon.w, vec3(0.96, 0.95, 0.90));
#endif
        c = mix(c, mix(c, m.rgb, m.a) + m.rgb * (1.0 - m.a), 1.0 - rain);
        float s = max(dot(d, Sun.xyz), 0.0);
        c += vec3(1.0, 0.86, 0.62) * (smoothstep(0.99925, 0.9995, s) + 0.32 * pow(s, 180.0) + 0.10 * pow(s, 14.0)) * smoothstep(-0.12, 0.05, Sun.y) * (1.0 - rain);
    }
#endif
#ifdef WORLD // rain greys the sky, thunder darkens it, lightning lights it for a moment
#if STYLE != 29
    vec3 wet = vec3(dot(c, vec3(0.299, 0.587, 0.114))) * vec3(0.72, 0.78, 0.88) + 0.02;
    c = mix(c, wet, rain * 0.85) * (1.0 - 0.55 * View.z);
    c += vec3(0.55, 0.58, 0.70) * View.w;
#endif
#endif
#if STYLE == 29
    fragColor = vec4(c, Clock.y);
    return;
#endif
    c *= 0.94 + 0.06 * sin(t * 0.5) * Clock.w + 0.10 * Music.y;
    // below the horizon the sky calms down instead of showing patterns under the world edge
    c *= mix(1.0, 0.55, smoothstep(0.0, -0.4, d.y));
    c += (hash2(gl_FragCoord.xy) - 0.5) / 200.0;
    fragColor = vec4(clamp(c, 0.0, 1.0), Clock.y);
}
