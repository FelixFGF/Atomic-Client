#version 330

#moj_import <atomic-client:fgf.glsl>

uniform sampler2D Picture;
uniform sampler2D Depth;
uniform sampler2D Near;
uniform sampler2D Wide;
in vec2 uv;
out vec4 fragColor;

// Clock: time, step, distance to the player, radius of the front of light (step 0) or progress of the black orbits (step 1). View: shape of the picture, then feet of the player (step 0) or size of the last point in z (step 1).
// Step 1 and, while the world is deleted (Sun.w = 99), step 0: Sun, Moon, ColorA = axes of the world, ColorB = feet and deleted radius, ColorC = place inside the block and blank white. Music: darkness, flash, lens, film bars. Show: colour drained, black moment, power.
float away(vec2 at) {
    return 0.05 / max(1.0 - texture(Depth, at).r, 1e-6);
}

// Position of a pixel in front of the camera.
vec3 place(vec2 at) {
    vec2 p = (at * 2.0 - 1.0) * vec2(View.x, 1.0) * Show.w;
    return vec3(p, -1.0) * away(at);
}

vec3 lamp(vec4 light, vec3 color, vec3 pos, vec3 n, vec3 r) {
    vec3 to = light.xyz - pos;
    float d2 = dot(to, to);
    to /= sqrt(d2);
    float hit = max(dot(r, to), 0.0);
    // sharp mirror image, soft sheen around it and light that simply falls on the plate
    return light.w * color * (1.9 * pow(hit, 140.0) + 0.22 * pow(hit, 18.0) + 0.05 * max(dot(n, to), 0.0)) / (0.6 + 0.6 * d2);
}

float veil(vec2 p) {
    float v = 0.0, a = 0.5;
    for (int i = 0; i < 5; i++) {
        vec2 c = floor(p), f = fract(p);
        f = f * f * (3.0 - 2.0 * f);
        vec4 h = fract(sin(vec4(dot(c, vec2(127.1, 311.7)), dot(c + vec2(1, 0), vec2(127.1, 311.7)), dot(c + vec2(0, 1), vec2(127.1, 311.7)), dot(c + 1.0, vec2(127.1, 311.7)))) * 43758.5453);
        v += a * mix(mix(h.x, h.y, f.x), mix(h.z, h.w, f.x), f.y);
        p = p * 2.03 + 17.0;
        a *= 0.5;
    }
    return v;
}

// A front of light rolls over the real land and tears the sky open above it.
vec3 front(vec2 at, float here, vec3 base) {
    vec3 up = Sun.w > 50.0 ? Moon.xyz : ColorC.rgb, ray = place(at) / here, feet = View.yzw;
    vec3 side = normalize(cross(up, vec3(0.0, 0.0, 1.0))), ahead = cross(side, up);
    float R = Clock.w, gone = 1.0 - smoothstep(150.0, 235.0, R);
    vec3 cyan = vec3(0.30, 0.85, 1.0), violet = vec3(0.46, 0.24, 1.0);
    if (here < 900.0) {
        vec3 p = place(at) - feet;
        vec2 g = vec2(dot(p, side), dot(p, ahead));
        float d = length(g), l = 0.25 + dot(base, vec3(0.4)), behind = R - d;
        float ragged = behind + (veil(g * 0.12) - 0.5) * (2.0 + R * 0.08);
        float edge = exp(-pow(ragged / (0.8 + R * 0.016), 2.0)), body = exp(-pow(ragged / (3.0 + R * 0.10), 2.0));
        float wake = step(0.0, behind) * exp(-max(behind, 0.0) / (10.0 + R * 0.35));
        float rings = pow(0.5 + 0.5 * cos(d * 0.55 - Clock.x * 9.0), 24.0) * wake;
        float cracks = pow(1.0 - abs(veil(g * 0.16 + 40.0) * 2.0 - 1.0), 22.0) * wake;
        float hot = 14.0 / (14.0 + d) ;
        return gone * l * (vec3(1.0, 0.96, 1.0) * edge * 1.8 + mix(violet, cyan, 0.35) * body * 0.9 + violet * wake * (0.35 + hot) + cyan * rings * 0.6 + mix(cyan, vec3(1.0), 0.4) * cracks * 1.6);
    }
    float rise = dot(ray, up);
    if (rise < 0.01) return vec3(0.0);
    vec3 p = ray * ((150.0 + dot(feet, up)) / rise) - feet;
    vec2 g = vec2(dot(p, side), dot(p, ahead));
    float d = length(g), a = atan(g.y, g.x) + 6.0 / (1.0 + d * 0.02) + Clock.x * 0.3;
    float cloud = veil(vec2(cos(a), sin(a)) * (2.0 + d * 0.022) + 9.0);
    float hole = smoothstep(R * 0.30, R * 0.55 + 12.0, d) * exp(-d / (90.0 + R * 1.6));
    float rim = exp(-pow((d - R * 0.45 - 8.0) / (7.0 + R * 0.07), 2.0));
    return gone * (mix(violet, cyan, cloud * 0.6) * hole * smoothstep(0.30, 0.80, cloud) * 1.3 + vec3(0.85, 0.80, 1.0) * rim * cloud * 1.1 + violet * 0.35 * exp(-d / 70.0));
}

// Three black orbits of an atom circle the screen, faster and closer. x = cover, y = thin light on their edges.
vec2 orbits(vec2 p, float k) {
    vec2 sum = vec2(0.0);
    for (int i = 0; i < 3; i++) {
        float turn = float(i) * 1.0471976 + 0.5 * k + 2.2 * k * k, c = cos(turn), s = sin(turn);
        vec2 q = vec2(c * p.x + s * p.y, c * p.y - s * p.x) / (mix(2.6, 1.0, k) * vec2(1.0, 0.42));
        float l = length(q), wide = 0.03 + 0.34 * k * k;
        float head = fract(atan(q.y, q.x) / 6.2831853 - 1.5 * k - 6.0 * k * k * k + float(i) * 0.37); // each one is a stroke that runs around
        float body = smoothstep(0.10, 0.30, head + k * 0.6), off = abs(l - 1.0) - wide * (0.35 + 0.65 * head);
        sum.x = max(sum.x, smoothstep(0.012, 0.0, off) * body);
        sum.y += exp(-abs(off) * 90.0) * body * (0.35 + 1.6 * pow(head, 14.0));
    }
    return sum;
}

void main() {
    vec2 size = vec2(textureSize(Picture, 0)), at = gl_FragCoord.xy / size;
    if (Clock.y < 0.5) {
        // under the glow: everything away from the player sinks into ink blue
        vec3 c = texture(Picture, at).rgb;
        float here = away(at), far = smoothstep(1.2, 7.0, abs(here - Clock.z));
        // light from behind: a bright seam where the figure ends and the dark begins
        vec2 px = 1.0 / size;
        float rim = 0.0;
        for (int i = 0; i < 12; i++) {
            float a = float(i) * 0.5235988, w = i % 2 == 0 ? 0.0022 : 0.0050;
            rim += smoothstep(0.7, 2.5, away(at + vec2(cos(a) / View.x, sin(a)) * w * 2.0) - here) / 12.0;
        }
        float body = 1.0 - smoothstep(0.9, 1.8, abs(here - Clock.z));
        vec3 keep = c * smoothstep(0.62, 0.92, max(c.r, max(c.g, c.b))) * body; // lamps of the suit stay lit
        float l = dot(c, vec3(0.299, 0.587, 0.114));
        vec3 night = mix(c, vec3(l), 0.65) * vec3(0.20, 0.22, 0.42);
        vec3 deep = night * 0.18 + vec3(0.006, 0.006, 0.020);
        c = mix(c, mix(mix(c, night, 0.45), deep, far), Music.x);
        c = max(c, keep * Music.x);
        c += mix(vec3(0.32, 0.55, 1.0), vec3(0.62, 0.30, 1.0), at.y) * rim * body * Music.x * (0.55 + 0.8 * Show.z);
        if (ColorC.a * body > 0.01 && Sun.w < 50.0) {
            vec3 base = texture(Picture, at).rgb;
            // dark blue plates, cloth and blade are glossy, skin and hair are not
            float metal = smoothstep(0.006, 0.030, base.b - base.r) * (1.0 - smoothstep(0.30, 0.46, max(base.r, max(base.g, base.b))));
            if (metal > 0.01) {
                vec3 pos = place(at), l0 = pos - place(at - vec2(px.x, 0.0)), l1 = place(at + vec2(px.x, 0.0)) - pos, m0 = pos - place(at - vec2(0.0, px.y)), m1 = place(at + vec2(0.0, px.y)) - pos;
                vec3 dx = abs(l0.z) < abs(l1.z) ? l0 : l1, dy = abs(m0.z) < abs(m1.z) ? m0 : m1; // the side without an edge
                vec3 n = normalize(cross(dx, dy)), eye = normalize(pos), r = reflect(eye, n), up = ColorC.rgb;
                float fresnel = 0.22 + 0.78 * pow(1.0 - max(dot(n, -eye), 0.0), 3.0), high = dot(r, up);
                vec3 shine = lamp(Sun, vec3(0.37, 0.89, 1.0), pos, n, r) + lamp(Moon, vec3(0.55, 0.36, 1.0), pos, n, r) + lamp(ColorA, vec3(0.62, 0.32, 1.0), pos, n, r) + lamp(ColorB, vec3(0.90, 0.88, 1.0), pos, n, r);
                // mirrored surroundings: dark ground, thin bright horizon, violet beam above
                vec3 around = vec3(0.30, 0.24, 0.72) * exp(-abs(high - 0.10) * 16.0) * 0.34 + vec3(0.42, 0.26, 1.0) * smoothstep(0.70, 1.0, high) * 0.22;
                c += (shine * (0.55 + 0.45 * fresnel) + around * fresnel * (0.7 + 0.8 * Show.z)) * metal * body * ColorC.a * min(1.0, Music.x * 1.2);
            }
        }
        if (Clock.w > 0.0) c += front(at, here, texture(Picture, at).rgb);
        if (Sun.w > 50.0) {
            if (here < 900.0) { // whole blocks go out, from the middle to the horizon
                vec3 to = place(at) * 0.9995 - ColorB.xyz, w = vec3(dot(to, Sun.xyz), dot(to, Moon.xyz), dot(to, ColorA.xyz)) + ColorC.rgb;
                vec3 cell = floor(w);
                float h = fract(sin(dot(cell, vec3(127.1, 269.5, 311.7))) * 43758.5453), d = length(cell.xz) + h * 26.0;
                float dead = step(d, ColorB.w), burn = step(d, ColorB.w + 5.0) * (1.0 - dead);
                c = mix(mix(c, vec3(0.0), burn), vec3(0.97, 0.96, 1.0), dead);
            } else c = mix(c, vec3(0.97, 0.96, 1.0), smoothstep(20.0, 90.0, ColorB.w));
        }
        fragColor = vec4(c, 1.0);
        return;
    }
    vec2 p = at * 2.0 - 1.0;
    float r = length(p * vec2(View.x, 1.0));
    // heat haze around the middle and a lens that pulls the picture in
    float lens = Music.z;
    vec2 q = at - p * lens * 0.045 * exp(-r * 1.4);
    q += lens * 0.0022 * vec2(sin(at.y * 60.0 + Clock.x * 7.0), sin(at.x * 48.0 + Clock.x * 6.0)) * exp(-r);
    float split = 0.0016 * lens + 0.007 * Music.y;
    vec3 c = vec3(texture(Picture, q + p * split).r, texture(Picture, q).g, texture(Picture, q - p * split).b);
    // soft light streaks out of the middle and a cheap bloom
    vec3 soft = vec3(0.0);
    for (int i = 1; i <= 12; i++) {
        vec3 s = texture(Picture, q - p * float(i) * (0.006 + 0.016 * lens + 0.02 * Music.y)).rgb;
        soft += max(s - 0.45, 0.0) * (1.0 - float(i) / 13.0);
    }
    c += soft * (0.10 + 0.14 * lens);
    vec3 near = texture(Near, q).rgb, wide = texture(Wide, q).rgb;
    vec3 glare = vec3(0.0); // horizontal streak of a film lens
    for (int i = -6; i <= 6; i++) glare += texture(Wide, q + vec2(float(i) * 0.030, 0.0)).rgb * (1.0 - abs(float(i)) / 7.0) / 7.0;
    float glow = smoothstep(0.0, 0.5, Music.x + Music.y);
    c += (near * (0.42 + 0.40 * Show.z) + wide * (0.45 + 0.65 * Show.z) + max(glare - 0.05, 0.0) * vec3(0.45, 0.35, 0.9) * (0.35 + 0.6 * Show.z)) * glow;
    c = mix(c, 1.0 - exp(-c * 1.35), glow * 0.8); // bright light rolls off instead of clipping
    float l = dot(c, vec3(0.299, 0.587, 0.114));
    c = mix(c, vec3(l) * vec3(0.90, 0.92, 1.06), Show.x * 0.75 * (1.0 - 0.9 * smoothstep(0.10, 0.35, max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b))))); // light keeps its colour
    float star = View.z < 0.001 ? 0.0 : exp(-pow(r / (0.045 * View.z), 2.0)) + 0.30 * exp(-r / (0.07 * View.z));
    c = mix(c, vec3(0.80, 0.74, 1.0) * star, Show.y); // everything goes out, one point of light is left
    if (Clock.w > 0.0) {
        vec2 o = orbits(p * vec2(View.x, 1.0), Clock.w) * smoothstep(0.0, 0.12, Clock.w);
        c *= 1.0 - o.x * smoothstep(0.03, 0.12, r);
        c += mix(vec3(0.46, 0.24, 1.0), vec3(0.85, 0.90, 1.0), Clock.w) * o.y * (0.25 + 0.75 * Clock.w);
    }
    c = mix(c, vec3(0.97, 0.96, 1.0), ColorC.a);
    c = mix(c, vec3(0.95, 0.92, 1.0), clamp(Music.y * (1.5 - 0.22 * r), 0.0, 1.0));
    c *= 1.0 - 0.35 * Music.w * smoothstep(0.7, 1.9, r) * (1.0 - ColorC.a);
    c *= step(abs(p.y), 1.0 - 0.21 * Music.w);
    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
