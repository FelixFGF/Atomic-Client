#version 330

#moj_import <atomic-client:safe.glsl>
#moj_import <atomic-client:car.glsl>
#moj_import <atomic-client:car_block.glsl>

// Car surfaces: clear coat over paint, carbon weave, leather, glass, rubber, lamps, screens. They mirror the picture around the car, and a sky where the picture ends.

uniform sampler2D Picture;
uniform sampler2D Mirror; // the world behind the car

in vec3 at;
in vec3 normal_;
in vec3 local_;
in vec4 tint;
flat in int kind_;
flat in float roof_;

out vec4 fragColor;

int kind;    // what this place is made of
float roof; // 1 = in the cabin

float hash(vec2 p) {
    vec3 q = fract(vec3(p.xyx) * 0.1031);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}
float noise(vec2 p) {
    vec2 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}

vec3 sky(vec3 d, float rough) {
    float up = d.y;
    vec3 c = mix(Horizon.rgb, SkyColor.rgb, smoothstep(0.0, 0.55, up));
    c += Horizon.rgb * (0.40 * exp(-abs(up) * 9.0) + 0.75 * exp(-abs(up - 0.07) * 26.0)) * (1.0 - rough); // the bright rim above the ground draws every curve
    // broad bands of cloud, so that curves show their shape
    vec2 q = d.xz / (0.35 + abs(up));
    // they are much brighter than the sky between them: without this contrast black paint looks like grey plastic
    c *= 0.62 + 1.35 * (1.0 - rough * 0.6) * smoothstep(0.35, 0.75, noise(q * 1.3) * 0.65 + noise(q * 3.1) * 0.35) * smoothstep(0.02, 0.3, up);
    float sun = max(dot(d, normalize(Sun.xyz)), 0.0);
    c += vec3(1.0, 0.93, 0.80) * Sun.w * (0.9 * pow(sun, 60.0) * (1.0 - rough) + 0.14 * pow(sun, 7.0));
    vec3 low = Floor.rgb * (0.75 + 0.35 * noise(d.xz / max(-up, 0.08) * 2.0));
    c = mix(low, c, smoothstep(-0.05 - rough * 0.4, 0.03 + rough * 0.4, up));
    return c * Light.y * 0.8;
}

vec3 around(vec3 p, vec3 d, float rough) {
    vec3 c = sky(d, rough);
    if (Floor.w < 0.5) return c;
    // what the picture shows in that direction: far enough away, never the car itself
    float far = d.y < -0.05 ? clamp(0.5 / -d.y, 0.8, 9.0) : 14.0;
    vec4 s = ToScreen * vec4(p + d * far, 1.0);
    if (s.w < 0.2) return c;
    vec2 uv = s.xy / s.w * 0.5 + 0.5;
    vec2 e = smoothstep(vec2(0.0), vec2(0.12), uv) * smoothstep(vec2(0.0), vec2(0.12), 1.0 - uv);
    float k = e.x * e.y * mix(1.0, 0.45, smoothstep(0.05, 0.35, d.y)); // the sky of the game is flat, the one above has clouds
    if (k < 0.01) return c;
    float r = 0.004 + rough * 0.05;
    vec3 seen = textureLod(Picture, uv, 0.0).rgb * 0.4 + (textureLod(Picture, uv + vec2(r, r * 0.6), 0.0).rgb + textureLod(Picture, uv + vec2(-r, r), 0.0).rgb
            + textureLod(Picture, uv + vec2(r * 0.6, -r), 0.0).rgb + textureLod(Picture, uv - vec2(r, r * 0.4), 0.0).rgb) * 0.15;
    return mix(c, seen * seen, k * 0.92);
}

/** Side of the car this pixel lies on, for patterns: the two directions along it. */
vec2 flat_(vec3 n) {
    vec3 a = abs(n);
    return a.y > max(a.x, a.z) ? local_.xz : a.x > a.z ? local_.zy : local_.xy;
}

// ---- screens ----

float line_(float d, float w) {
    float e = max(fwidth(d), 1e-5);
    return 1.0 - smoothstep(w - e, w + e, d);
}

/** Round instrument. p from its middle in units of its radius, v = value, red = start of the red part, both 0 to 1. */
vec3 dial(vec2 p, float v, float red, float marks, vec3 tone) {
    float l = length(p), a = atan(p.x, p.y), k = (a + 2.36) / 4.72;
    vec3 c = vec3(0.0);
    if (l > 1.05) return c;
    if (k >= -0.005 && k <= 1.005) {
        vec3 mark = k > red ? vec3(1.0, 0.05, 0.03) : vec3(0.80);
        float big = abs(fract(k * marks + 0.5) - 0.5) / marks * 4.72 * l, small = abs(fract(k * marks * 5.0 + 0.5) - 0.5) / (marks * 5.0) * 4.72 * l;
        c += mark * line_(big, 0.014) * step(0.84, l) * step(l, 0.98);
        c += mark * 0.55 * line_(small, 0.007) * step(0.91, l) * step(l, 0.98);
        c += tone * smoothstep(0.55, 0.99, l) * step(l, 0.99) * step(k, v) * 0.35;
        if (k > red) c += vec3(0.5, 0.01, 0.01) * step(0.955, l) * step(l, 0.99);
    }
    c += tone * 0.55 * line_(abs(l - 1.01), 0.012);
    float n = v * 4.72 - 2.36;
    vec2 way = vec2(sin(n), cos(n));
    float along = dot(p, way), off = abs(p.x * way.y - p.y * way.x);
    c = mix(c, vec3(1.0, 0.10, 0.03), line_(off, mix(0.022, 0.008, clamp(along, 0.0, 1.0))) * step(0.40, along) * step(along, 0.93));
    return c;
}

vec3 screen_(vec2 uv, int n) {
    float rpm = Gauge.x / max(Gauge.y, 1.0);
    vec3 cyan = vec3(0.0, 0.58, 1.0), c = vec3(0.004, 0.005, 0.007);
    if (n == 0) { // GT3: rev counter in the middle, two fields beside it
        vec2 p = (uv - 0.5) * vec2(3.35, 1.0);
        c += dial(p / 0.46, rpm * 0.9, 0.9, 10.0, vec3(0.10, 0.11, 0.13));
        for (int s = -1; s <= 1; s += 2) c += vec3(0.05) * line_(abs(length(p - vec2(float(s) * 1.03, 0.0)) - 0.40), 0.006);
    } else if (n == 1) { // touch screen: a map in the dark, a strip of signs below
        vec2 p = uv * vec2(9.0, 4.0);
        float road = min(abs(p.y - 2.2 - 0.6 * sin(p.x * 0.9)), min(abs(p.x - 5.6 - 0.4 * sin(p.y * 1.7)), abs(p.x - 2.4 + 0.5 * p.y - 0.8)));
        c += vec3(0.010, 0.014, 0.020) + vec3(0.09, 0.10, 0.12) * line_(road, 0.05) + cyan * line_(abs(p.y - 2.2 - 0.6 * sin(p.x * 0.9)), 0.035) * step(p.x, 5.4);
        c = mix(c, vec3(0.008), step(uv.y, 0.17));
        c += vec3(0.35) * line_(length(vec2(abs(fract(uv.x * 6.0) - 0.5) / 6.0 * 9.0, (uv.y - 0.085) * 4.0)), 0.075);
        c += cyan * line_(length(p - vec2(5.4, 2.2 + 0.6 * sin(4.86))), 0.10);
    } else if (n == 8) {
        c += vec3(0.06, 0.07, 0.08) * line_(abs(uv.y - 0.40), 0.004);
    } else if (n == 2) { // stop watch
        vec2 p = (uv - 0.5) * 2.0;
        float l = length(p), k = fract(atan(p.x, p.y) / 6.2832 * 60.0 + 0.5);
        c += vec3(0.75) * step(0.80, l) * step(l, 0.93) * line_(abs(k - 0.5), 0.12);
        float a = SkyColor.w * 0.10472;
        c += vec3(1.0, 0.08, 0.03) * line_(abs(p.x * cos(a) - p.y * sin(a)), 0.022) * step(0.0, p.x * sin(a) + p.y * cos(a)) * step(l, 0.88);
    } else if (n == 3) { // M5: speed left, revs right
        vec2 p = (uv - 0.5) * vec2(2.7, 1.0);
        c += dial((p + vec2(0.82, 0.0)) / 0.45, min(Gauge.z / 330.0, 1.02), 1.1, 11.0, vec3(0.45, 0.02, 0.02));
        c += dial((p - vec2(0.82, 0.0)) / 0.45, Gauge.x / 8000.0, 0.9, 8.0, vec3(0.45, 0.02, 0.02));
        c += vec3(0.05, 0.06, 0.07) * line_(abs(abs(p.x) - 0.32), 0.004) * step(abs(p.y), 0.3);
    } else if (n == 4) { // Agera: one round screen
        vec2 p = (uv - 0.5) * 2.0;
        c += dial(p / 0.96, Gauge.x / 9000.0, 0.917, 9.0, vec3(0.0, 0.16, 0.26));
    } else if (n == 5) { // SLS: white scale on a silver ring, speed
        c += dial((uv - 0.5) * 2.0 / 0.96, Gauge.z / 360.0, 1.1, 9.0, vec3(0.16, 0.17, 0.18));
    } else if (n == 6) { // SLS: revs
        c += dial((uv - 0.5) * 2.0 / 0.96, Gauge.x / 8000.0, 0.9, 8.0, vec3(0.16, 0.17, 0.18));
    } else if (n == 9) { // radio of the van: a dim orange glass
        c += vec3(0.030, 0.014, 0.003) * (0.7 + 0.3 * uv.y);
    } else { // lights that ask for the next gear
        float k = floor(uv.x * 9.0), on = step(k, (rpm - 0.72) / 0.26 * 9.0);
        c += (k < 3.0 ? vec3(0.05, 0.9, 0.15) : k < 6.0 ? vec3(1.0, 0.55, 0.02) : vec3(1.0, 0.04, 0.03)) * on * step(0.15, fract(uv.x * 9.0));
    }
    return c;
}

/** How wet the glass is here: a blade that has just passed leaves it dry. 1 = as many drops as the rain gives. */
float unwiped() {
    float much = 1.0;
    for (int i = 0; i < 2; i++) {
        vec4 piv = Wiper[i * 3], way = Wiper[i * 3 + 1], ax = Wiper[i * 3 + 2];
        if (ax.w < 0.5) continue;
        vec3 d = local_ - piv.xyz;
        float l = length(d), reach = length(way.xyz);
        if (abs(dot(d, ax.xyz)) > 0.30 || l > reach * 0.93 || l < reach * 0.045) continue;
        vec3 e = way.xyz / reach;
        float a = atan(dot(d, cross(ax.xyz, e)), dot(d, e)) / way.w; // 0 at rest, 1 at the far end
        float first, second, now = piv.w; // when the blade comes by, there and back
        if (ax.w > 1.5) { // one arm that rests in the middle
            if (abs(a) > 1.0) continue;
            first = asin(a) / 6.28318;
            second = 0.5 - first;
        } else {
            if (a < 0.0 || a > 1.0) continue;
            first = acos(1.0 - 2.0 * a) / 6.28318;
            second = 1.0 - first;
        }
        much = min(much, 0.45 * smoothstep(0.04, 1.0, min(fract(now - first), fract(now - second)))); // new drops come slowly, the next stroke is there before the glass is full
    }
    return much;
}

void main() {
    float left = 9.0; // how far this place is below the edge where the car comes into the world or leaves it
    if (Work.x > 0.5 && Work.x < 1.5) {
        vec2 cell = floor(vec2(local_.x + local_.z, local_.y) * 34.0);
        left = Work.y - local_.y + 0.16 * (noise(vec2(local_.x + local_.z * 0.7, local_.z - local_.x * 0.6) * 6.0) - 0.5) + 0.07 * (hash(cell) - 0.5);
        if (left < 0.0) discard;
    }
    kind = kind_;
    roof = roof_;
    vec3 n = normalize(normal_), v = normalize(-at);
    bool back = kind == 0 && (roof > 0.5 || dot(n, v) < -0.08); // paint has no back, and none in the cabin: there the lining shows
    if (back) {
        kind = 29;
        roof = 1.0;
    }
    vec3 face_ = normalize(cross(dFdx(local_), dFdy(local_))); // the side of the part this pixel lies on
    bool within = (kind == 2 || kind == 22) && (More.z > 0.5 || dot(n, v) < 0.0); // glass seen from the seat
    if (dot(n, v) < 0.0) n = -n;
    vec3 base = back ? vec3(0.012) : tint.rgb * tint.rgb;
    vec2 q = flat_(face_);
    float near = 1.0 - smoothstep(1.5, 5.0, length(at)); // fine patterns only close by, or they flicker
    float ao = tint.a, rough = 0.5, coat = 0.0, metal = 0.0, shine = 0.0, alpha = 1.0, soft = 0.0;
    vec3 glow = vec3(0.0);
    float wet = Light.w, blink = step(0.5, fract(SkyColor.w * 1.45));
    if (kind == 0) { rough = 0.03; coat = 1.0; }                                    // paint
    else if (kind == 1) {                                                             // carbon: threads two over, two under
        vec2 g = q * 330.0, w = floor(g), f = fract(g) - 0.5;
        float over = step(2.0, mod(w.x + w.y, 4.0));
        float thread = 0.75 + 0.25 * cos((over > 0.5 ? f.x : f.y) * 3.1);
        base = mix(vec3(0.016), vec3(mix(0.006, 0.040, over) * thread), 1.0 - smoothstep(2.5, 7.0, length(at)));
        rough = 0.07; coat = 0.85;
    }
    else if (kind == 2 || kind == 22) { rough = 0.0; coat = 1.0; alpha = within ? 0.05 : kind == 2 ? 0.30 : 0.08; } // glass, clear covers
    else if (kind == 21) { rough = 0.10; coat = 0.22; alpha = 0.84; base = vec3(0.12, 0.002, 0.003); }
    else if (kind == 3) { rough = 0.55; coat = 0.22; base *= 1.0 + 0.25 * (noise(q * 900.0) - 0.5) * near; } // grained plastic
    else if (kind == 4) { rough = 0.10; coat = 0.75; }                               // piano black
    else if (kind == 5 || kind == 18) {
        rough = 0.30; metal = 0.85;
        if (kind == 18) base *= 0.85 + 0.3 * hash(vec2(floor(length(local_.yz) * 900.0), 3.0)) * near;
    }
    else if (kind == 6) { rough = 0.04; metal = 1.0; }
    else if (kind == 20) { rough = 0.0; metal = 1.0; base = vec3(0.92); }            // mirror
    else if (kind == 7) { rough = 0.75; coat = 0.10; }                               // rubber
    else if (kind == 8 || kind == 27) {                                               // leather and the soft skin of the dashboard: fine creases
        rough = 0.42; coat = 0.20;
        vec2 g = q * (kind == 8 ? 520.0 : 700.0);
        float a = noise(g), b = noise(g + vec2(0.7, 0.0)), c = noise(g + vec2(0.0, 0.7));
        n = normalize(n + (vec3(a - b, a - c, b - c)) * 0.22 * near);
        base *= 0.80 + 0.35 * a * near;
    }
    else if (kind == 9) { rough = 0.95; base *= 0.75 + 0.5 * mix(0.5, step(0.5, fract(q.x * 300.0)) * 0.5 + step(0.5, fract(q.y * 300.0)) * 0.5, near); } // woven cloth
    else if (kind == 17) { rough = 0.20; coat = 0.6; }
    else if (kind == 23) { rough = 0.14; coat = 0.7; metal = 0.10; }                 // black rims
    else if (kind == 24 || kind == 28) { rough = 0.7; coat = 0.08; ao = max(ao, 0.30); if (kind == 28) base = max(base, vec3(0.024)); }
    else if (kind == 25) { rough = 0.35; coat = 0.2; }
    else if (kind == 29) {                                                            // alcantara: short fur that catches light at its edge
        rough = 0.98; soft = 1.0;
        base *= 0.70 + 0.60 * mix(0.5, noise(q * 1500.0) * 0.6 + noise(q * 260.0) * 0.4, near);
    }
    else if (kind == 30) {                                                            // thread of a seam
        float t = fract((local_.x + local_.y * 1.31 + local_.z * 1.17) * 120.0);
        rough = 0.7; base *= mix(0.55, smoothstep(0.10, 0.28, t) * (1.0 - smoothstep(0.78, 0.95, t)), near);
    }
    else if (kind == 31) {                                                            // honeycomb
        vec2 g = q * 62.0;
        g.x *= 1.1547;
        g.y += mod(floor(g.x), 2.0) * 0.5;
        vec2 f = abs(fract(g) - 0.5);
        float hex = abs(max(f.x * 1.5 + f.y, f.y * 2.0) - 1.0);
        float web = 1.0 - smoothstep(0.16, 0.30, hex);
        web = mix(web, 0.35, smoothstep(3.0, 9.0, length(at)));
        base = mix(vec3(0.0008), vec3(0.010), web); rough = 0.35; coat = 0.55 * web; ao *= mix(0.25, 1.0, web);
    }
    else if (kind == 32) { rough = 0.06; metal = 0.9; base = vec3(0.55, 0.58, 0.62); } // reflector of a lamp
    else if (kind == 33) { rough = 0.38; coat = 0.35; metal = 0.15; }                // black metal, silk matt
    if (kind == 10) { rough = 0.05; metal = 0.5; glow = vec3(0.93, 0.97, 1.0) * Lamps.x * 3.2; }
    else if (kind == 26) { rough = 0.2; coat = 0.5; base *= 0.35; glow = vec3(0.86, 0.94, 1.0) * More.y * 1.9; }
    else if (kind == 11) { rough = 0.1; coat = 0.7; base *= 0.35; glow = vec3(1.0, 0.030, 0.025) * (0.05 + Lamps.x * 1.15 + Lamps.y * 0.9); }
    else if (kind == 12) { rough = 0.1; coat = 0.7; base *= 0.30; glow = vec3(1.0, 0.045, 0.035) * (0.02 + Lamps.y * 2.2); }
    else if (kind == 13) { rough = 0.15; coat = 0.6; base *= 0.30; glow = vec3(1.0, 0.40, 0.02) * Lamps.z * blink * 2.2; }
    else if (kind == 14) { rough = 0.15; coat = 0.6; base *= 0.30; glow = vec3(1.0, 0.40, 0.02) * Lamps.w * blink * 2.2; }
    else if (kind == 15) { rough = 0.15; coat = 0.6; base *= 0.40; glow = vec3(0.95, 0.97, 1.0) * More.x * 1.8; }
    else if (kind == 16) { rough = 0.06; coat = 0.55; base = vec3(0.002); glow = screen_(tint.rg, int(tint.b * 255.0 + 0.5)) * More.y * 0.9; ao = 1.0; }

    // a crash: the paint is torn open and dull where the metal is pushed in
    float torn = 0.0;
    if (kind == 0 || kind == 1 || kind == 3) {
        vec3 much = dent(local_);
        float deep = length(much);
        if (deep > 0.002) {
            float e = 0.03;
            n = normalize(n - vec3(length(dent(local_ + vec3(e, 0, 0))), length(dent(local_ + vec3(0, e, 0))), length(dent(local_ + vec3(0, 0, e)))) * 3.0 + deep * 3.0);
            torn = 0.8 * smoothstep(0.05, 0.16, deep) * smoothstep(0.66, 0.86, noise(vec2(q.x * 6.0, q.y * 330.0))) * smoothstep(0.50, 0.72, noise(q * 3.5)); // fine scratches, only in places
            base = mix(base, vec3(0.16), torn);
            coat *= 1.0 - 0.8 * torn;
            rough = mix(rough, 0.5, torn);
        }
    }

    // rain: a film that makes rough things glossy, and drops that bend the light
    vec3 through = vec3(-1.0);
    if (wet > 0.01) {
        bool glossy = coat > 0.6;
        float film = wet * smoothstep(-0.35, 0.4, n.y);
        bool inner = roof > 0.5 || kind == 20;
        float keep = kind == 2 ? unwiped() : 1.0;
        if (inner) film = 0.0;
        film *= keep;
        rough = mix(rough, min(rough, 0.16), film * 0.8);
        coat = max(coat, film * 0.55);
        base *= 1.0 - 0.45 * film * (1.0 - metal) * (glossy ? 0.0 : 1.0);
        if (!inner && kind != 7 && kind != 18 && kind != 23) {
            vec3 an = abs(face_);
            bool lying = an.y > max(an.x, an.z);
            float drive = clamp(Gauge.z / 90.0, 0.0, 1.0);
            float run = lying ? 0.0 : SkyColor.w * 0.05 * Horizon.w * (1.0 - drive * 1.6);
            for (int i = 0; i < 3; i++) {
                float size = i == 0 ? 42.0 : i == 1 ? 88.0 : 150.0;
                vec2 g = q * size + vec2(0.0, run * size * (i == 0 ? 1.0 : i == 1 ? 0.3 : 0.0));
                vec2 cell = floor(g), f = fract(g) - 0.5;
                float h = hash(cell + float(i) * 37.0);
                f -= (vec2(hash(cell + 3.1), hash(cell + 7.7)) - 0.5) * 0.55;
                f.y *= lying ? 1.0 : 0.80;
                float r = (0.08 + 0.26 * hash(cell + 11.0) * hash(cell + 19.0)) * step(1.0 - (kind == 2 ? 0.26 : 0.40) * wet * keep, h), l = length(f);
                if (l < r) {
                    vec2 b = f / r;
                    vec3 bend = lying ? vec3(b.x, 0.0, b.y) : an.x > an.z ? vec3(0.0, b.y, b.x) : vec3(b.x, b.y, 0.0);
                    n = normalize(n + bend * 0.65 * dot(b, b));
                    rough = 0.0;
                    coat = 1.0;
                    if (kind == 2) { // a drop on glass shows what is behind it, upside down
                        vec4 s = ToScreen * vec4(at, 1.0);
                        vec2 uv = s.xy / s.w * 0.5 + 0.5;
                        through = textureLod(Picture, clamp(uv - b * vec2(0.022, 0.045), 0.002, 0.998), 0.0).rgb;
                        through *= through * (1.06 - 0.35 * pow(dot(b, b), 3.0));
                    } else if (alpha < 1.0) alpha = min(1.0, alpha + 0.16);
                }
            }
        }
    }

    float facing = max(dot(n, v), 0.0);
    vec3 r = reflect(-v, n);
    float day = Light.z, open_ = Light.y;
    vec3 above = mix(SkyColor.rgb, Horizon.rgb, 0.45);
    vec3 fill = mix(Floor.rgb * 0.6, above, n.y * 0.5 + 0.5) * open_ + vec3(1.0, 0.72, 0.45) * Light.x * Light.x * 0.75 + 0.012;
    if (roof > 0.5) fill += vec3(0.075, 0.095, 0.115) * More.y * (1.0 - day); // the screens light the cabin at night
    float direct = max(dot(n, Sun.xyz), 0.0) * Sun.w * open_;
    vec3 lamps = vec3(0.0);
    for (int i = 0; i < 4; i++) if (BeamAt[i].w > 0.0) lamps += headlight(at, n, BeamAt[i].xyz, BeamTo[i].xyz, BeamTo[i].w, BeamAt[i].w, 46.0, 0.25);
    if (roof > 0.5) lamps *= 0.3; // most of it stays outside, only the windows let light in
    vec3 color = base * (1.0 - metal) * (fill * ao * 1.25 + vec3(1.0, 0.94, 0.84) * direct * mix(0.5, 1.0, ao) * 1.6 + lamps * 2.0 * mix(0.35, 1.0, ao));
    color += lamps * (coat * 0.030 + metal * 0.35) * mix(0.35, 1.0, ao);
    color += base * soft * 1.4 * pow(1.0 - facing, 2.5) * (fill + lamps) * ao;

    // light that bounces off the surface itself
    vec3 env = (within ? sky(r, 0.3) * 0.30 : around(at, r, rough)) + vec3(1.0, 0.72, 0.45) * Light.x * Light.x * 0.22;
    if (kind == 20 && More.w > 0.0) {
        vec4 s = ToMirror * vec4(at + r * 30.0, 1.0);
        vec2 uv = s.xy / max(s.w, 0.01) * 0.5 + 0.5;
        vec3 seen = textureLod(Mirror, clamp(uv, 0.002, 0.998), 0.0).rgb;
        env = mix(env, seen * seen * 1.05, More.w * step(0.01, s.w));
        ao = 1.0;
    }
    float hide = mix(1.0, ao, 0.85);
    if (metal < 0.5) { // a black car takes the light of the sky, hardly its blue; dull ground stays black, bright sky stands out
        const vec3 grey = vec3(0.25, 0.60, 0.15);
        float l = dot(env, grey), bright = max(dot(Horizon.rgb, grey) * Light.y * 0.8, 0.08);
        env = mix(vec3(l), env, 0.40) * (0.28 + 1.60 * smoothstep(0.25, 1.35, l / bright));
    }
    if (roof > 0.5 && kind != 20) env *= 0.45; // the roof hides most of the sky
    float busy = clamp(length(fwidth(n)) * 1.3, 0.0, 1.0); // edges thinner than a pixel must not sparkle
    float f = 0.04 + 0.96 * pow(1.0 - facing, 5.0) * (1.0 - 0.85 * busy);
    color += env * mix(f, 1.0, 0.03) * coat * hide * (1.0 - rough * 0.75);
    color += env * mix(base * (kind == 20 ? 1.0 : 1.6), vec3(1.0), f * 0.5) * metal * hide;
    vec3 half_ = normalize(Sun.xyz + v);
    float power = exp2(11.0 * (1.0 - max(rough, busy * 0.5)) + 1.0);
    shine = pow(max(dot(n, half_), 0.0), power) * (power + 8.0) * 0.02 * Sun.w * open_;
    color += vec3(1.0, 0.95, 0.86) * min(shine, 6.0) * (coat * (0.12 + f) + metal * 0.5) * ao;
    if (kind == 0) color += vec3(0.30, 0.55, 0.75) * step(0.985, hash(floor(local_.xz * 2600.0 + local_.y * 2100.0))) * (direct + 0.15 * open_ * day) * 0.05 * near; // metal flakes
    color += glow;
    if (alpha < 1.0) alpha = clamp(alpha + f * 0.8, 0.0, 1.0);
    if (through.x >= 0.0) {
        color = through + color * 0.35;
        alpha = 0.92;
    }
    if (left < 2.0) {
        float line = smoothstep(0.80, 1.0, sin(local_.y * 95.0) * 0.5 + 0.5) + smoothstep(0.90, 1.0, sin((local_.x + local_.z) * 60.0) * 0.5 + 0.5);
        color = mix(color, vec3(0.0, 0.10, 0.16), 0.75 * exp(-left * 5.0)) + vec3(0.01, 0.55, 1.0) * (0.55 * exp(-left * 5.0) * line + 0.16 * exp(-left * 4.0)) + vec3(0.35, 0.90, 1.0) * 2.0 * exp(-left * 38.0);
        alpha = max(alpha, exp(-left * 5.0));
    } else if (Work.x > 1.5) {
        float d = local_.z - Work.y + 0.30 * local_.y;
        float gleam = (exp(-d * d * 160.0) + 0.35 * exp(-(d - 0.24) * (d - 0.24) * 700.0) + 0.16 * exp(-d * d * 9.0)) * Work.z * (roof > 0.5 ? 0.10 : 1.0);
        color += vec3(0.62, 0.88, 1.0) * gleam * (0.18 + 0.9 * coat + 0.5 * metal);
        alpha = max(alpha, 0.6 * gleam);
    }
    color = color / (1.0 + max(color - 0.8, 0.0) * 0.6); // bright things stay below plain white
    fragColor = vec4(sqrt(max(color, 0.0)), alpha);
}
