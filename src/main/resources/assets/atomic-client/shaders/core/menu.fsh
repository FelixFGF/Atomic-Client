#version 330

#moj_import <atomic-client:safe.glsl>

#moj_import <atomic-client:fgf.glsl>

uniform sampler2D Frame; // the rendered picture of the painted scenes (tools/menu_scenes.py), unused by the others
in vec3 ray;
in vec2 uv;
vec2 puv; // uv after the flight of the camera: every scene reads this one

// Moon.x = kind of passage, Moon.y = how far it is, Moon.z = shock ring running 1..0, ColorB.xy = where it was pressed (-1..1)
vec2 warp(vec2 q) {
    vec2 a = q / vec2(View.x, 1.0);
    float k = Moon.x, p = Moon.y;
    if (p > 0.0) {
        if (k < 1.5) { a = vec2(0.0, -0.9) + (a - vec2(0.0, -0.9)) * (1.0 - 0.4 * p); a.y -= 0.28 * p; }       // singleplayer: down into the ground
        else if (k < 2.5) { a.y += 0.85 * p * p; a *= 1.0 - 0.18 * p; }                                       // multiplayer: up over the horizon
        else if (k < 3.5) a *= 1.0 - 0.38 * p;                                                                  // friends: into the middle
        else if (k < 4.5) { float c = cos(0.30 * p), s = sin(0.30 * p); a = mat2(c, -s, s, c) * a * (1.0 - 0.22 * p); } // wardrobe: the world turns
        else if (k < 5.5) { a.x += 0.55 * p; a *= 1.0 - 0.2 * p; }                                             // mods: a slide to the side
        else a *= 1.0 + 0.22 * p;                                                                                // options: pulls back
    }
    if (Moon.z > 0.0) {
        vec2 d = a - ColorB.xy;
        float r = length(d), ring = exp(-pow((r - (1.0 - Moon.z) * 2.2) * 5.0, 2.0));
        a += d / max(r, 0.001) * 0.05 * Moon.z * ring;
    }
    return a * vec2(View.x, 1.0);
}
out vec4 fragColor;

// SCENE picks one picture at compile time.

vec3 turn(vec3 d, float yaw, float pitch) {
    float c = cos(pitch), s = sin(pitch);
    d = vec3(d.x, c * d.y - s * d.z, s * d.y + c * d.z);
    c = cos(yaw); s = sin(yaw);
    return vec3(c * d.x + s * d.z, d.y, -s * d.x + c * d.z);
}
float ridge(float x, float seed, float rough) {
    float s = 0.0, a = 0.5;
    for (int i = 0; i < 5; i++) { s += a * abs(fgfNoise2(vec2(x, seed + float(i) * 7.0)) * 2.0 - 1.0); x *= 2.1; a *= rough; }
    return s;
}
// falling particles: flakes and petals in depth layers, w = coverage
vec4 falling(vec2 p, float t, float size, float speed, float sway) {
    vec4 sum = vec4(0.0);
    for (int i = 0; i < 5; i++) {
        float fi = float(i), z = 2.2 + fi * 1.5;
        vec2 q = p * z + vec2(sin(t * 0.3 + fi) * sway + fi * 3.7 + t * 0.12, t * speed * (0.6 + 0.12 * fi));
        vec2 id = floor(q), f = fract(q) - 0.5;
        float r = hash2(id + fi * 31.0);
        f -= (vec2(r, fract(r * 57.0)) - 0.5) * 0.7;
        float a = t * (0.8 + r) + r * 20.0;
        f = mat2(cos(a), -sin(a), sin(a), cos(a)) * f;
        f.y *= 1.0 + sway * (1.2 + sin(a * 1.7));
        float m = smoothstep(size, size * 0.35, length(f)) * step(0.35, fract(r * 91.0));
        sum += vec4(r, z, 0.0, 1.0) * m * (1.0 - sum.a);
    }
    return sum;
}

// where the rendered picture is read: it always covers the screen and moves a little with the mouse
vec2 framed(float depth) {
    vec2 p = puv / vec2(View.x, 1.0);
    vec2 cover = vec2(min(View.x / (16.0 / 9.0), 1.0), min((16.0 / 9.0) / View.x, 1.0));
    vec2 q = p * cover * 0.5 * 0.968 + clamp(Sun.xy, vec2(-2.0), vec2(2.0)) * vec2(0.007, -0.004);
    return vec2(0.5 + q.x, 0.5 - q.y);
}

#if SCENE == 0
float solid(vec3 p) {
    float d = atom(p.xy / 0.88, Clock.x * 0.35) * 0.70;
    vec2 w = vec2(d, abs(p.z) - 0.09);
    return min(max(w.x, w.y), 0.0) + length(max(w, 0.0)) - 0.035;
}
vec3 back(vec3 d, float t) {
    vec3 q = d * 2.0 + vec3(t * 0.006, 0.0, 0.0);
    float w = fbm3(q), n = fbm3(q * 1.7 + w * 2.0), arm = exp(-pow(dot(d, normalize(vec3(0.45, 0.8, 0.2))), 2.0) * 7.0);
    vec3 c = vec3(0.012, 0.012, 0.035) + vec3(0.13, 0.14, 0.42) * smoothstep(0.35, 0.85, n);
    c += vec3(0.36, 0.33, 0.78) * pow(smoothstep(0.40, 0.86, n), 2.0) * arm * 1.3;
    c += vec3(0.10, 0.34, 0.52) * smoothstep(0.42, 0.9, w) * arm * 0.7;
    return c + starField(d, 0.55, t) * 0.9;
}
vec3 paint(vec3 d, float t) {
    vec3 c = back(d, t) + shootingStars(d, t, 0.12, 0.3);
    vec3 o = vec3(0.0, 0.0, 4.9) - vec3(0.1, 0.16 + 0.06 * sin(t * 0.7), 0.0);
    float a = 0.45 * sin(t * 0.32) + Sun.x * 0.25, b = 0.12 * sin(t * 0.41) - Sun.y * 0.15;
    vec3 ro = turn(o, a, b), rd = turn(d, a, b);
    float s = 2.8, near = 9.0;
    for (int i = 0; i < 72; i++) {
        float h = solid(ro + rd * s);
        near = min(near, h);
        if (h < 0.0015 || s > 7.0) break;
        s += h;
    }
    vec3 body = Clock.y * ColorA.rgb;
    float halo = length(cross(rd, -ro)); // glow of the core around the emblem
    c += vec3(0.10, 0.50, 1.0) * (0.35 * exp(-halo * 2.6) + 0.55 * exp(-halo * halo * 14.0)) * (1.0 + 0.6 * Music.x);
    c += body * exp(-near * 7.0) * (0.16 + 0.25 * Music.x) * step(0.0015, near);
    if (s < 7.0) {
        vec3 p = ro + rd * s;
        vec2 e = vec2(0.002, 0.0);
        vec3 n = normalize(vec3(solid(p + e.xyy) - solid(p - e.xyy), solid(p + e.yxy) - solid(p - e.yxy), solid(p + e.yyx) - solid(p - e.yyx)));
        vec3 l = normalize(vec3(-0.5, 0.8, 0.7)), r = reflect(rd, n);
        float fres = pow(1.0 - max(dot(-rd, n), 0.0), 4.0), front = smoothstep(0.7, 1.0, abs(n.z));
        vec3 base = body * mix(0.22, 0.85, front);
        c = base * (0.30 + 0.75 * max(dot(n, l), 0.0)) + pow(max(dot(r, l), 0.0), 60.0) * 0.9 + back(r, t) * (0.35 + 1.4 * fres) + body * fres * 0.6;
        float spark = length(p.xy / 0.88) - 0.20; // core and electrons are light, not metal
        for (int i = 0; i < 3; i++) {
            float r = radians(90.0 + 120.0 * float(i)), e = radians(-30.0) + t * 0.35;
            vec2 q = vec2(cos(e), 0.40 * sin(e));
            spark = min(spark, length(p.xy / 0.88 - vec2(cos(r) * q.x - sin(r) * q.y, sin(r) * q.x + cos(r) * q.y)) - 0.115);
        }
        c = mix(c * 1.5, vec3(1.0, 0.95, 1.0), smoothstep(0.012, -0.012, spark));
        float sweep = exp(-pow(p.x * 0.7 + p.y - 2.6 * sin(t * 0.35), 2.0) * 9.0);
        c += sweep * 0.20 * front;
    }
    return c;
}
#elif SCENE == 1
vec3 paint(vec3 d, float t) {
    float up = d.y, az = d.x / -d.z;
    float slot = floor(t * 0.42), f = fract(t * 0.42), hit = step(0.45, hash1(slot)), flash = hit * (exp(-f * 16.0) + 0.6 * exp(-abs(f - 0.12) * 40.0));
    vec2 p = d.xz / (abs(up) + 0.16) * 0.8;
    float n = fbm2(p + vec2(t * 0.05, 0.0) + fbm2(p * 1.6 - t * 0.03) * 1.4);
    vec3 c = mix(vec3(0.30, 0.030, 0.035), vec3(0.030, 0.006, 0.014), smoothstep(-0.05, 0.6, up));
    c += vec3(0.62, 0.10, 0.07) * pow(smoothstep(0.35, 0.95, n), 2.0) * 0.8 * smoothstep(-0.02, 0.3, up);
    c += vec3(1.0, 0.42, 0.34) * flash * pow(n, 2.0) * 0.9;
    float bx = (hash1(slot + 3.0) - 0.5) * 1.7, path = bx + (fgfNoise2(vec2(up * 9.0, slot)) - 0.5) * 0.35 + (fgfNoise2(vec2(up * 34.0, slot + 4.0)) - 0.5) * 0.07;
    float bolt = 0.0022 / (abs(az - path) + 0.0022) * step(0.0, up) * smoothstep(0.75, 0.35, up);
    c += vec3(1.0, 0.72, 0.66) * bolt * flash * 1.6;
    for (int i = 0; i < 3; i++) {
        float fi = float(i), h = ridge(az * (1.1 + fi * 0.5) + fi * 9.0 + Sun.x * 0.06 * fi, fi * 3.0, 0.52) * (0.44 - fi * 0.10) - 0.06 - fi * 0.10;
        vec3 rock = mix(vec3(0.17, 0.028, 0.036), vec3(0.012, 0.006, 0.010), fi / 2.0) * (1.0 + flash * 1.2);
        c = mix(c, rock + vec3(0.40, 0.07, 0.05) * exp(-(h - up) * 26.0) * (0.35 - fi * 0.12), smoothstep(0.002, -0.002, up - h));
    }
    float rain = smoothstep(0.93, 1.0, fgfNoise2(vec2(puv.x * 90.0 + puv.y * 14.0, puv.y * 3.0 + t * 9.0)));
    return c + vec3(0.7, 0.35, 0.35) * rain * 0.10;
}
#elif SCENE == 2 // cherry grove: rendered in 3D, the water moves and petals fall
vec3 paint(vec3 d, float t) {
    vec2 at = framed(0.0);
    float deep = max(at.y - 0.575, 0.0); // the lake starts here, measured from the top of the picture
    at.x += sin(at.y * 420.0 - t * 2.1 + fgfNoise2(at * 24.0 + t * 0.2) * 5.0) * 0.0022 * min(deep * 6.0, 1.0);
    at.y += (fgfNoise2(vec2(at.x * 60.0, at.y * 190.0 - t * 0.9)) - 0.5) * 0.006 * min(deep * 6.0, 1.0);
    vec3 c = texture(Frame, at).rgb;
    c += vec3(1.0, 0.72, 0.56) * exp(-length((at - vec2(0.685, 0.37)) * vec2(1.78, 1.0)) * 9.0) * (0.14 + 0.05 * sin(t * 0.8) + 0.10 * Music.x);
    c += vec3(1.0, 0.82, 0.70) * pow(fgfNoise2(vec2(at.x * 500.0, at.y * 700.0 - t * 1.5)), 11.0) * min(deep * 8.0, 1.0) * exp(-abs(at.x - 0.70) * 9.0) * 1.6;
    vec4 far = falling(puv * 1.7 + 2.0, t, 0.045, 0.22, 1.0), p = falling(puv, t, 0.075, 0.28, 1.0);
    c = mix(c, vec3(0.98, 0.70, 0.82), far.a * 0.55);
    return mix(c, mix(vec3(0.96, 0.52, 0.70), vec3(1.0, 0.90, 0.93), p.x), p.a * 0.92);
}
#elif SCENE == 3
vec3 paint(vec3 d, float t) {
    vec3 h = normalize(vec3(0.20 - Sun.x * 0.05, 0.14 + Sun.y * 0.04, -1.0)), u = normalize(cross(vec3(0.16, 1.0, 0.0), h)), v = cross(h, u);
    vec2 p = vec2(dot(d, u), dot(d, v)) / 0.30;
    float r = length(p);
    vec3 bent = normalize(d - h * 0.0 + (u * p.x + v * p.y) * (-0.16 / (r * r + 0.10)));
    vec3 c = starField(bent, 0.60, t) + vec3(0.05, 0.03, 0.09) * smoothstep(0.35, 0.8, fbm3(bent * 2.4));
    c *= smoothstep(0.50, 0.56, r);
    c += vec3(1.0, 0.80, 0.55) * exp(-abs(r - 0.565) * 70.0) * 0.9;
    for (int i = 0; i < 2; i++) { // the disc in front, and its far side lifted over the hole
        vec2 q = i == 0 ? vec2(p.x, p.y / 0.17) : vec2(p.x, (abs(p.y) - 0.50 * exp(-p.x * p.x * 1.3)) / 0.24);
        float e = length(i == 0 ? q : vec2(q.x * 0.98, q.y * 0.9)), a = atan(q.y, q.x), band = smoothstep(0.72, 0.95, e) * smoothstep(2.5, 1.15, e);
        float n = fgfNoise2(vec2(e * 9.0, a * 2.0 + t * 1.5 / max(e, 0.5))) * 0.6 + fgfNoise2(vec2(e * 26.0, a * 5.0 + t * 2.2 / max(e, 0.5))) * 0.4;
        float doppler = 1.0 + 0.75 * -p.x / max(e, 0.4);
        vec3 hot = mix(vec3(1.0, 0.32, 0.10), vec3(1.0, 0.92, 0.78), smoothstep(2.0, 0.85, e));
        float front = i == 0 ? step(p.y, 0.0) + step(0.56, r) * step(0.0, p.y) : 0.55;
        c += hot * band * (0.25 + 1.2 * n * n) * doppler * front * (1.0 + 0.5 * Music.x);
    }
    return c;
}
#elif SCENE == 4
vec3 sky(vec3 d, float t) {
    float up = d.y;
    vec3 c = mix(vec3(0.045, 0.12, 0.18), vec3(0.008, 0.014, 0.045), smoothstep(0.0, 0.6, up)) + starField(d, 0.40, t) * smoothstep(0.02, 0.2, up);
    for (int i = 0; i < 18; i++) {
        float k = float(i) / 17.0, h = 0.5 + k * 0.8;
        vec2 p = d.xz * h / (up + 0.13);
        float w = fgfNoise2(p * 0.5 + vec2(t * 0.05, t * 0.02)) * 3.2, cur = fgfNoise2(vec2(p.x * 1.0 + w, p.y * 0.45 - t * 0.08));
        float v = pow(1.0 - abs(cur * 2.0 - 1.0), 10.0) * (0.6 + 0.4 * fgfNoise2(p * 8.0 + t * 0.5));
        c += mix(vec3(0.10, 1.0, 0.52), vec3(0.42, 0.24, 0.95), k) * v * (1.0 - k * 0.7) * 0.17 * smoothstep(0.02, 0.25, up);
    }
    return c;
}
vec3 paint(vec3 d, float t) {
    float az = d.x / max(0.2, -d.z), sea = -0.07;
    bool water = d.y < sea;
    vec3 q = d;
    if (water) {
        float z = 0.3 / (sea - d.y + 0.01);
        q.y = sea + (sea - d.y) + abs(fgfNoise2(vec2(d.x * z * 2.0, z * 2.0 + t * 0.2)) - 0.5) * 0.05;
    }
    float up = q.y - sea;
    vec3 c = sky(normalize(vec3(q.x, max(up, 0.0), q.z)), t);
    for (int i = 0; i < 2; i++) {
        float fi = float(i), s = az * (0.9 + fi * 0.5) + fi * 5.0 + Sun.x * 0.04 * fi, h = ridge(s, 4.0 + fi, 0.5) * (0.50 - fi * 0.18) - fi * 0.02;
        float slope = ridge(s + 0.012, 4.0 + fi, 0.5) - ridge(s - 0.012, 4.0 + fi, 0.5);
        vec3 snow = mix(vec3(0.05, 0.10, 0.17), vec3(0.42, 0.62, 0.72), clamp(0.5 + slope * 4.0, 0.0, 1.0)) * (0.55 - fi * 0.15);
        c = mix(c, snow, smoothstep(0.002, -0.002, up - h));
    }
    if (water) {
        c = c * vec3(0.62, 0.76, 0.86) + vec3(0.02, 0.05, 0.07);
        vec2 g = vec2(d.x, 1.0) * 0.3 / (sea - d.y + 0.01);
        float crack = abs(fgfNoise2(g * 1.7) - 0.5) + abs(fgfNoise2(g * 5.0) - 0.5) * 0.3;
        c += vec3(0.40, 0.65, 0.72) * smoothstep(0.035, 0.0, crack) * 0.22 * smoothstep(9.0, 2.0, g.y);
    }
    return c;
}
#elif SCENE == 5
vec3 paint(vec3 d, float t) {
    float az = d.x / max(0.2, -d.z), up = d.y + 0.05;
    vec3 c = mix(vec3(0.46, 0.10, 0.42), vec3(0.025, 0.015, 0.09), smoothstep(0.0, 0.5, up)) + starField(d, 0.4, t) * smoothstep(0.15, 0.4, up);
    vec2 s = vec2(az, up - 0.17);
    float r = length(s), cut = step(0.0, sin(s.y * 130.0 + t * 0.8) + 0.4 + s.y * 9.0);
    c = mix(c, mix(vec3(1.0, 0.22, 0.52), vec3(1.0, 0.82, 0.36), smoothstep(-0.16, 0.18, s.y)), smoothstep(0.216, 0.212, r) * cut);
    c += vec3(1.0, 0.30, 0.55) * exp(-max(r - 0.21, 0.0) * 7.0) * 0.32;
    if (up > 0.0) for (int i = 0; i < 3; i++) {
        float fi = float(i), n = 15.0 - fi * 4.0, x = az * n + fi * 3.3 + Sun.x * 0.15 * (fi + 1.0), id = floor(x), h = hash1(id + fi * 23.0);
        float gap = smoothstep(0.02, 0.30, abs(az) - 0.05 * fi - 0.06), tall = (0.04 + 0.20 * h * h + fi * 0.06) * gap;
        if (up < tall && fract(x) > 0.06) {
            c = mix(vec3(0.16, 0.05, 0.22), vec3(0.025, 0.015, 0.06), fi / 2.0);
            vec2 w = vec2(fract(x) * 6.0, up * n * 7.0);
            float lit = step(0.60, hash2(floor(w) + id * 13.0)) * step(0.25, fract(w.x)) * step(0.35, fract(w.y));
            c += mix(vec3(0.25, 0.85, 1.0), vec3(1.0, 0.40, 0.75), step(0.5, h)) * lit * (0.35 + 0.25 * fi);
            c += vec3(1.0, 0.25, 0.6) * smoothstep(0.006, 0.0, tall - up) * 0.9;
        }
    } else {
        float z = 0.16 / -up;
        vec2 g = vec2(az * z * 2.6, z * 1.5 + t * 1.3), a = abs(fract(g) - 0.5), wd = fwidth(g);
        float line = max(smoothstep(0.5 - 0.03 - wd.x, 0.5, a.x), smoothstep(0.5 - 0.03 - wd.y, 0.5, a.y));
        c = vec3(0.035, 0.012, 0.075) + vec3(1.0, 0.24, 0.72) * line * exp(-z * 0.16) * (0.8 + 0.6 * Music.x);
        c += vec3(1.0, 0.45, 0.45) * exp(-az * az * 26.0) * 0.30 * (0.5 + 0.5 * sin(z * 16.0 + t * 3.0)) * exp(-z * 0.09);
        float road = smoothstep(0.40, 0.38, abs(az * z));
        c = mix(c, vec3(0.022, 0.014, 0.045) + vec3(1.0, 0.82, 0.5) * step(abs(az * z), 0.018) * step(0.5, fract(z * 0.8 + t * 1.3)), road);
    }
    return c;
}
#elif SCENE == 7 // city by the water at midnight
vec3 night(vec3 d, float t) {
    float up = d.y, az = atan(d.x, -d.z);
    vec3 c = mix(vec3(0.20, 0.15, 0.30), vec3(0.012, 0.014, 0.050), smoothstep(-0.02, 0.55, up)) + starField(d, 0.35, t) * smoothstep(0.12, 0.4, up);
    c += distantFireworks(vec2(az, up), t, 0.85);
    for (int i = 0; i < 3; i++) { // three rows of houses, the nearest is darkest
        float fi = float(i), w = 24.0 - fi * 6.0, x = az * w + fi * 13.7, id = floor(x), f = fract(x);
        float high = (0.045 + 0.13 * pow(hash1(id + fi * 50.0), 2.2)) * (1.0 - fi * 0.18), roof = step(0.06, f) * step(f, 0.94) * high;
        if (up < roof) {
            vec2 g = vec2(f * 7.0, up * 95.0), cell = floor(g);
            float lit = step(0.62, hash2(cell + id * 7.0 + fi * 100.0)) * step(0.22, fract(g.x)) * step(fract(g.x), 0.72) * step(0.3, fract(g.y)) * step(fract(g.y), 0.75);
            vec3 wall = mix(vec3(0.075, 0.065, 0.13), vec3(0.018, 0.018, 0.040), fi / 2.0);
            c = wall + mix(vec3(1.0, 0.74, 0.40), vec3(0.62, 0.80, 1.0), step(0.86, hash1(id + cell.y))) * lit * (0.55 + 0.45 * hash2(cell)) * step(0.012, up);
        }
    }
    return c;
}
vec3 paint(vec3 d, float t) {
    d = turn(d, Sun.x * 0.05, Sun.y * 0.03 - 0.03);
    if (d.y > 0.0) return night(d, t);
    float far = 1.0 / max(-d.y, 0.004);
    vec2 w = vec2(d.x, -d.z) * far;
    float wave = (fgfNoise2(w * vec2(1.2, 5.0) + vec2(0.0, t * 0.8)) - 0.5) * 0.06 + (fgfNoise2(w * vec2(3.0, 13.0) - t * 0.6) - 0.5) * 0.03;
    vec3 r = normalize(vec3(d.x + wave * 0.35, -d.y + abs(wave) * 0.7, d.z));
    vec3 c = night(r, t) * mix(0.50, 0.85, exp(d.y * 6.0)) + vec3(0.010, 0.012, 0.030);
    return c;
}
#elif SCENE == 8 // ice cave: deep blue ice, the light comes from below
vec3 paint(vec3 d, float t) {
    vec2 q = d.xy / max(0.05, -d.z);
    float r = length(q), a = atan(q.y, q.x), z = 1.0 / max(r, 0.1), flow = z + t * 0.10;
    float below = clamp(0.5 - 0.5 * sin(a), 0.0, 1.0);
    float crack = abs(fgfNoise2(vec2(a * 2.4, flow * 1.3)) - 0.5) + 0.4 * abs(fgfNoise2(vec2(a * 7.0 + 3.0, flow * 4.0)) - 0.5);
    float ice = smoothstep(0.06, 0.0, crack), grain = fgfNoise2(vec2(a * 1.6, flow * 0.9));
    vec3 c = mix(vec3(0.004, 0.018, 0.055), vec3(0.0, 0.085, 0.20), grain);
    c += vec3(0.0, 0.60, 0.88) * pow(below, 3.0) * (0.2 + 0.8 * grain) * 0.8 * exp(-z * 0.09) * (1.0 + 0.4 * Music.x);
    c += vec3(0.45, 0.90, 1.0) * ice * (0.06 + 0.55 * pow(below, 2.0)) * exp(-z * 0.05);
    float icicle = smoothstep(0.30 + 0.5 * fgfNoise2(vec2(a * 5.0, 1.0)), 1.1, 0.8 * clamp(sin(a), 0.0, 1.0) + 0.2 * r);
    c = mix(c, vec3(0.01, 0.05, 0.11) + vec3(0.0, 0.2, 0.3) * ice, icicle * smoothstep(0.55, 0.2, r) * 0.0);
    c += vec3(0.0, 0.55, 0.85) * exp(-r * r * 7.0) * (0.30 + 0.06 * sin(t * 0.8));
    vec4 motes = falling(vec2(q.x, -q.y) * 0.6 + vec2(0.0, t * 0.02), t, 0.03, -0.12, 0.2);
    return c + vec3(0.6, 0.95, 1.0) * motes.a * 0.45;
}
#elif SCENE == 9 // night harbour: cyan lamps on wet ground
vec3 harbour(vec3 d, float t) {
    float az = d.x / max(0.2, -d.z), up = d.y;
    vec3 c = mix(vec3(0.020, 0.075, 0.105), vec3(0.003, 0.010, 0.030), smoothstep(-0.02, 0.5, up)) + starField(d, 0.3, t) * smoothstep(0.18, 0.5, up);
    for (int i = 0; i < 3; i++) { // containers, cranes and a far shore
        float fi = float(i), w = 9.0 - fi * 2.0, x = az * w + fi * 7.1, id = floor(x), f = fract(x);
        float h = (0.03 + 0.07 * hash1(id + fi * 31.0)) * (1.0 + fi * 0.5) + step(0.8, hash1(id * 3.7 + fi)) * 0.12 * fi * (1.0 - f);
        if (up < h && f > 0.04 && f < 0.96) {
            c = mix(vec3(0.010, 0.040, 0.060), vec3(0.003, 0.012, 0.022), fi / 2.0);
            vec2 g = vec2(f * 9.0, up * 90.0);
            c += vec3(0.5, 0.9, 1.0) * step(0.85, hash2(floor(g) + id * 5.0)) * step(0.3, fract(g.x)) * step(0.3, fract(g.y)) * 0.5;
        }
    }
    for (int i = 0; i < 4; i++) { // lamps along the quay, the near ones are large
        float fi = float(i), n = 3.2 + fi * 2.6, x = az * n + fi * 1.9 + Sun.x * 0.1 * (fi + 1.0), id = floor(x), f = fract(x) - 0.5;
        float head = 0.11 + 0.035 * fi, size = 0.030 / (1.0 + fi * 0.7), base = -0.02 - 0.012 * fi;
        vec2 p = vec2(f / n * 1.0, up - head);
        float post = step(abs(f / n), 0.0012 / (1.0 + fi * 0.5)) * step(base, up) * step(up, head);
        float glow = size * size / (dot(p, p) + size * size * 0.35);
        float flick = 0.88 + 0.12 * sin(t * (1.0 + hash1(id + fi)) * 3.0 + id);
        c = mix(c, vec3(0.004, 0.02, 0.03), post);
        c += vec3(0.05, 0.85, 1.0) * glow * 0.35 * flick * (1.0 - fi * 0.12) + vec3(0.8, 1.0, 1.0) * smoothstep(size * 0.5, 0.0, length(p)) * flick;
    }
    return c;
}
vec3 paint(vec3 d, float t) {
    if (d.y > -0.005) return harbour(d, t);
    float far = 1.0 / max(-d.y, 0.004);
    vec2 w = vec2(d.x, -d.z) * far;
    float wet = fgfNoise2(w * vec2(0.9, 0.6)), ripple = (fgfNoise2(w * vec2(2.5, 9.0) + vec2(0.0, t * 0.5)) - 0.5) * 0.035 * smoothstep(0.4, 1.0, 1.0 - wet);
    vec3 r = normalize(vec3(d.x + ripple, -d.y * (0.8 + 0.5 * wet), d.z));
    vec3 c = harbour(r, t) * mix(0.55, 1.0, wet) + vec3(0.004, 0.016, 0.024);
    c += vec3(0.0, 0.25, 0.4) * smoothstep(0.7, 1.0, fgfNoise2(w * vec2(1.6, 5.0))) * exp(-far * 0.06);
    return c;
}
#elif SCENE == 6
// christmas village: rendered in 3D, the lights breathe and it snows
vec3 paint(vec3 d, float t) {
    vec2 at = framed(0.0);
    vec3 c = texture(Frame, at).rgb;
    // every small warm or coloured light flickers on its own
    float lamp = smoothstep(0.72, 0.95, max(c.r, max(c.g, c.b))) * step(0.10, max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b)));
    float own = fgfNoise2(at * vec2(55.0, 31.0)); // smooth, so a window never flickers in squares
    c *= 1.0 + lamp * (0.22 * sin(t * (1.4 + own * 2.6) + own * 40.0) + 0.30 * Music.x);
    float sky = smoothstep(0.34, 0.12, at.y);
    c += vec3(0.8, 0.86, 1.0) * pow(fgfNoise2(at * vec2(900.0, 520.0)), 16.0) * sky * max(0.0, sin(t * 2.3 + own * 60.0)) * 3.0;
    c += vec3(1.0, 0.72, 0.30) * exp(-length((at - vec2(0.55, 0.15)) * vec2(1.78, 1.0)) * 14.0) * (0.16 + 0.07 * sin(t * 1.6) + 0.12 * Music.x);
    vec4 far = falling(puv * 2.4 + 4.0, t, 0.040, 0.16, 0.25), mid = falling(puv * 1.3 + 9.0, t, 0.040, 0.22, 0.25), near = falling(puv * 0.55, t, 0.035, 0.30, 0.35);
    c = mix(c, vec3(0.72, 0.80, 0.95), far.a * 0.45);
    c = mix(c, vec3(0.90, 0.94, 1.0), mid.a * 0.75);
    return mix(c, vec3(0.97, 0.99, 1.0), near.a * 0.35);
}
#endif

void main() {
    puv = warp(uv);
    vec3 d = normalize(vec3(puv * View.y, -1.0));
#if SCENE == 0 || SCENE == 3
    vec3 c = paint(d, Clock.x);
#else
    vec3 c = paint(turn(d, Sun.x * 0.05, Sun.y * 0.025 + 0.10), Clock.x);
#endif
    c *= 1.0 - 0.22 * dot(uv * vec2(0.55, 0.8), uv * vec2(0.55, 0.8));
#if SCENE == 2 || SCENE > 5 && SCENE != 7
    c *= 1.0 - 0.34 * smoothstep(-0.15, -0.95, uv.x / View.x); // the menu words stay readable
#endif
    c += (hash2(gl_FragCoord.xy) - 0.5) / 200.0;
    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
