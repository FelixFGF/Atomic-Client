// The materials of the glass hand, also used on the hotbar and the panels. Needs fgf.glsl and BEHIND(p), the picture behind.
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

/** Folds of light as on the floor of a pool: 0 dark, 1 where the light gathers. */
float veins(vec2 at, float t) {
    vec2 p = at - 250.0, i = p; // far from the middle, so that the size stays even
    float c = 0.0;
    for (int n = 0; n < 5; n++) {
        float s = (t + 20.0) * (1.0 - 3.5 / float(n + 1));
        i = p + vec2(cos(s - i.x) + sin(s + i.y), sin(s - i.y) + cos(s + i.x));
        c += 1.0 / max(length(vec2(p.x / (sin(i.x + s) + 1e-5), p.y / (cos(i.y + s) + 1e-5))), 1e-3);
    }
    return 1.0 - clamp((c * 40.0 - 0.17) / 0.29, 0.0, 1.0);
}

vec3 stuff(int kind, vec3 glass, vec2 q, vec2 at, vec2 px, float time, vec3 tint, float k, float lx, float ly) {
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
        vec3 cut = BEHIND(at + face * px) * (0.7 + tint * 0.7) + tint * 0.15 * c.z;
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
    } else if (kind == 12) { // plasma crystal: folds of light that drift through dark glass
        float e = veins(q * 2.0, time * 0.8);
        glass = mix(glass, tint * (0.05 + 0.95 * pow(e, 1.6)) + vec3(0.94, 0.97, 1.0) * smoothstep(0.60, 0.96, e) * 0.92, k);
        for (int i = 0; i < 2; i++) { // specks that float in it
            vec2 g = q * (2.6 + 1.7 * float(i)) + vec2(sin(time * 0.3 + float(i)), -time * 0.22), cell = floor(g), r = hash22(cell + float(i) * 17.0);
            glass += step(0.72, r.x) * smoothstep(0.050, 0.018, length(fract(g) - 0.25 - 0.5 * r)) * (0.5 + 0.5 * sin(time * 2.0 + r.y * 30.0)) * k;
        }
    } else if (kind == 13) { // lava: a crust that breaks open
        vec3 c = cells(q * 1.25 + 0.22 * vec2(fgfNoise2(q * 2.3), fgfNoise2(q * 2.3 + 7.0)), time * 0.45);
        float heat = pow(1.0 - clamp(c.y * 1.6, 0.0, 1.0), 3.0), slow = fbm3(vec3(q * 1.7, time * 0.25));
        vec3 rock = vec3(0.075, 0.030, 0.024) * (0.5 + 1.2 * fbm2(q * 5.0)) + vec3(0.55, 0.07, 0.01) * smoothstep(0.45, 0.8, slow) * 0.55;
        glass = mix(glass, rock + vec3(1.0, 0.30, 0.03) * heat * (0.9 + slow) + vec3(1.0, 0.85, 0.35) * pow(heat, 5.0), k);
    } else if (kind == 14) { // circuit: paths with light running along them
        vec2 g = q * 2.6, cell = floor(g), f = fract(g) - 0.5;
        float way = hash2(cell), turn = step(0.5, way), run = 0.0, path = 0.0;
        float l = turn > 0.5 ? abs(f.x) : abs(f.y), along = turn > 0.5 ? g.y : g.x, lane = turn > 0.5 ? cell.x : cell.y;
        path = smoothstep(0.055, 0.025, l) * step(0.18, way);
        run = path * pow(fract(along * 0.16 - time * (0.35 + 0.4 * hash1(lane)) + hash1(lane + 3.0)), 9.0);
        float node = smoothstep(0.17, 0.13, length(f)) - 0.75 * smoothstep(0.10, 0.07, length(f)), chip = step(0.86, hash2(cell + 41.0)) * step(max(abs(f.x), abs(f.y)), 0.34);
        vec3 board = tint * 0.05 + tint * (path * 0.30 + node * step(0.55, hash2(cell + 9.0)) * 0.7 + chip * (0.22 + 0.5 * step(0.6, hash2(cell + floor(time * 3.0)))));
        glass = mix(glass, board + mix(tint, vec3(1.0), 0.6) * run * 1.8, k);
    } else if (kind == 15) { // black hole: light bent around a dark disc
        vec2 c = (q - vec2(floor(q.x / 5.0) * 5.0 + 2.5, 1.1)) * 0.75;
        c = vec2(c.x, c.y * 1.0 + c.x * 0.25);
        float r = length(c), angle = atan(c.y * 2.6, c.x);
        float disc = exp(-abs(length(c * vec2(1.0, 2.6)) - 1.15) * 3.4) * (0.45 + 0.75 * fbm2(vec2(angle * 2.0 + time * 1.3, length(c * vec2(1.0, 2.6)) * 5.0)));
        float hole = smoothstep(0.44, 0.40, r), ring = 0.020 / (abs(r - 0.47) + 0.020), front_ = step(c.y, 0.0);
        vec2 sq = q * 6.0 + c / (r * r + 0.15) * 1.6, sc = floor(sq), sr = hash22(sc);
        vec3 space = vec3(0.006, 0.010, 0.022) + step(0.84, sr.x) * smoothstep(0.13, 0.0, length(fract(sq) - 0.25 - 0.5 * sr)) * 0.8;
        vec3 hot = mix(tint, vec3(1.0, 0.95, 0.88), 0.45);
        space = mix(space, vec3(0.0), hole) + hot * ring * 0.55 + hot * disc * 1.5 * max(1.0 - hole, front_);
        glass = mix(glass, space, k);
    }
    return glass;
}
