#version 330

#moj_import <atomic-client:safe.glsl>
#moj_import <atomic-client:skymap.glsl>
#moj_import <minecraft:fog.glsl>

// Every glossy ground pixel looks up the sky on a map of the whole sky, which does not depend on the camera. A ray through
// the last picture puts the things of the world softly on top of it.

layout(std140) uniform FgfWet {
    mat4 ToScreen;   // the picture that is searched: camera relative world -> clip
    mat4 ToWorld;
    mat4 Here;       // the picture that is drawn: clip -> camera relative world
    vec4 Cam;        // camera position wrapped to 256, w = time
    vec4 Look;       // strength, roughness, mode (0 everything, 1 puddles) + half of how much it rains + 2 if the drops bring their own rings, darkness
    vec4 Sky;        // colour used where a ray leaves the picture, w = range
    vec4 Shine;      // strength on ice, polished blocks, stone and wood, rough ground
    vec4 Quality;    // steps, refining steps, samples of soft reflections, picture pixels per pixel here
    vec4 More;       // camera height wrapped to 256, water strength, softness, cracks in ice
    vec4 Shift;      // from here to the camera of the searched picture, w = 0 solid ground, 1 water and clear ice, 2 the cutscene
    vec4 Turn;       // cosine and sine of the turned sky, rain rings, 1 if there is a picture to search
};
uniform sampler2D Picture;
uniform sampler2D Depth;
uniform sampler2D Now;    // depth of the picture that is drawn
uniform sampler2D Solid;  // the same without water and clear ice
uniform sampler2D Sky0;
uniform sampler2D Sky1;
uniform sampler2D Sky2;
uniform sampler2D Ground; // r = material, g = height of the ground

out vec4 fragColor;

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
// Rings of drops: a drop lands, one soft ring runs out fast, gets thinner and is gone after half a second. A weaker one follows
// inside. much = share of the cells that get a drop. xy = tilt, z = height
vec3 rings(vec2 p, float t, float much) {
    vec3 sum = vec3(0.0);
    for (int i = 0; i < 3; i++) {
        vec2 q = p * (0.42 + 0.23 * float(i)) + float(i) * 7.3, id = floor(q);
        float h = hash(id + float(i) * 13.0), every = 0.9 + 1.4 * h, life = t / every + h * 9.0, beat = floor(life), age = (life - beat) * every / (0.75 - 0.12 * float(i));
        if (age >= 1.0 || hash(id * 1.3 + beat * 0.71) > much) continue;
        vec2 mid = 0.36 + 0.28 * vec2(hash(id + beat * 1.7), hash(id + beat * 2.3 + 5.0)), d = fract(q) - mid;
        float r = length(d), out_ = 1.0 - (1.0 - age) * (1.0 - age), wide = mix(0.045, 0.016, age), fade = 1.0 - age;
        float a = (r - 0.29 * out_) / wide, b = (r - 0.15 * out_) / wide, ea = exp(-a * a), eb = 0.4 * exp(-b * b) * smoothstep(0.1, 0.4, age);
        sum += vec3(d / max(r, 0.01) * (a * ea + b * eb), ea + eb) * fade;
    }
    return sum;
}
vec3 skyAt(vec3 d, float rough) {
    d.xz = vec2(Turn.x * d.x - Turn.y * d.z, Turn.y * d.x + Turn.x * d.z);
    vec2 uv = clamp(skyToMap(d), 0.002, 0.998);
    vec3 mid = textureLod(Sky1, uv, 0.0).rgb;
    return rough < 0.15 ? mix(textureLod(Sky0, uv, 0.0).rgb, mid, rough / 0.15) : mix(mid, textureLod(Sky2, uv, 0.0).rgb, min((rough - 0.15) / 0.2, 1.0));
}
vec3 here(vec2 uv, float d) {
    vec4 p = Here * vec4(vec3(uv, d) * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}
vec3 world(vec2 uv, float d) {
    vec4 p = ToWorld * vec4(vec3(uv, d) * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

void main() {
    ivec2 size = textureSize(Now, 0), px = min(ivec2(gl_FragCoord.xy * Quality.w), size - 1);
    float d = texelFetch(Now, px, 0).r;
    if (d >= 0.99999) discard;
    bool clear = Shift.w > 0.5 && Shift.w < 1.5;
    if (clear && texelFetch(Solid, px, 0).r <= d) discard; // only what lies in front of the solid world
    vec2 texel = 1.0 / vec2(size), uv = (vec2(px) + 0.5) * texel;
    vec3 p = here(uv, d);
    float dist = length(p);
    bool film = Cam.y > 0.5; // the cutscene keeps its own look
    if (film && dist > Sky.w || p.y > 0.0) discard;
    int wide = film ? 1 : clamp(int(dist / 10.0), 1, 9); // far away single pixels are too close together for a clean normal
    // normal from the nearer neighbours, so edges stay clean
    vec3 r = here(uv + vec2(texel.x * wide, 0), texelFetch(Now, min(px + ivec2(wide, 0), size - 1), 0).r) - p;
    vec3 l = p - here(uv - vec2(texel.x * wide, 0), texelFetch(Now, max(px - ivec2(wide, 0), ivec2(0)), 0).r);
    vec3 u = here(uv + vec2(0, texel.y), texelFetch(Now, min(px + ivec2(0, 1), size - 1), 0).r) - p;
    vec3 b = p - here(uv - vec2(0, texel.y), texelFetch(Now, max(px - ivec2(0, 1), ivec2(0)), 0).r);
    vec3 n = normalize(cross(dot(r, r) < dot(l, l) ? r : l, dot(u, u) < dot(b, b) ? u : b));
    if (dot(n, p) > 0.0) n = -n;
    float flat_ = smoothstep(0.90, 0.985, n.y);
    if (flat_ <= 0.0) discard;

    vec2 at = p.xz + Cam.xz;
    if (Cam.y < -0.5) { // rain only: not where no rain falls (desert). Beyond the map the camera decides.
        bool rains = max(abs(p.x), abs(p.z)) < 62.0 ? texelFetch(Ground, ivec2(mod(floor(at), 128.0)), 0).b > 0.5 : Cam.y > -1.5;
        if (!rains) discard;
    }
    float puddle = 1.0, gloss = 1.0, rough = 0.0, base = 0.16, open = 1.0, topmost = 1.0;
    int kind = 0;
    if (!film) {
        float top = floor(p.y + More.x - 0.02);
        vec4 g = texelFetch(Ground, ivec2(mod(floor(at), 128.0)), 0);
        float away = abs(mod(top - floor(g.g * 255.0 + 0.5) + 128.0, 256.0) - 128.0);
        bool mapped = max(abs(p.x), abs(p.z)) < 62.0;
        topmost = mapped ? step(away, 1.5) : 1.0; // rings only on the topmost surface of a column, not under a roof or a tree
        int there = mapped ? int(g.r * 255.0 / 40.0 + 0.5) : 0;
        if (away < 1.5) kind = there;
        float high = fract(p.y + More.x);
        if (clear) kind = there == 5 || there == 0 && high > 0.878 && high < 0.899 ? 5 : 4; // still water stands at 8/9 of its block
        else if (there >= 4 && mod(floor(g.g * 255.0 + 0.5) - top, 256.0) < 40.0 && mod(floor(g.g * 255.0 + 0.5) - top, 256.0) > 0.5) discard; // the ground below water or ice
        if (mapped) { // no hard line where a roof begins
            vec2 k = at - 0.5, f = fract(k);
            ivec2 c = ivec2(floor(k));
            open = mix(mix(texelFetch(Ground, c & 127, 0).a, texelFetch(Ground, (c + ivec2(1, 0)) & 127, 0).a, f.x), mix(texelFetch(Ground, (c + ivec2(0, 1)) & 127, 0).a, texelFetch(Ground, (c + ivec2(1, 1)) & 127, 0).a, f.x), f.y);
            open *= open;
        }
        if (kind == 4) { gloss = Shine.x; base = 0.58; rough = 0.015; }
        else if (kind == 5) { gloss = More.y; base = 0.30; rough = 0.02; }
        else if (kind == 3) { gloss = Shine.y; base = 0.30; rough = 0.05; }
        else if (kind == 1) { gloss = Shine.w; rough = 0.35; }
        else { gloss = Shine.z; rough = 0.16; }
        if (gloss < 0.01) discard; // nothing to trace here
    }
    if (mod(Look.z, 2.0) >= 1.0 && kind != 4) puddle = smoothstep(0.46, 0.60, noise(at * 0.33) * 0.65 + noise(at * 1.1) * 0.35);
    float t = Cam.w;
    float swell = kind == 5 ? max(Look.y, 0.35) : Look.y; // water is never as still as a mirror
    vec2 wave = vec2(0.0);
    if (film) wave = vec2(noise(at * 5.0 + t * 0.55) - 0.5, noise(at * 5.0 + 17.0 - t * 0.5) - 0.5) + (vec2(hash(floor(at * 16.0)), hash(floor(at * 16.0) + 9.0)) - 0.5) * 0.7;
    else if (swell > 0.0) wave = vec2(noise(at * 2.2 + t * 0.4) - 0.5, noise(at * 2.2 + 17.0 - t * 0.35) - 0.5) / (1.0 + dist * 0.09); // calm far away, else it sparkles
    if (kind == 4 && swell > 0.0) { // ice: smooth plates with fine cracks that bend the mirrored picture
        float crack = abs(noise(at * 1.7) - 0.5) + 0.5 * abs(noise(at * 4.3 + 8.0) - 0.5);
        wave = wave * 0.25 + (vec2(noise(at * 0.9), noise(at * 0.9 + 31.0)) - 0.5) * 0.35 + More.w * smoothstep(0.05, 0.0, crack) * 1.4;
    }
    float rain = film ? 0.0 : fract(Look.z) * 2.0, wet_ = kind == 4 ? 0.5 * rain : 1.0; // on ice only real rain leaves rings
    vec3 drops = film || Turn.z * wet_ < 0.01 || dist > 40.0 ? vec3(0.0) : rings(at, t, 0.4 + 0.6 * rain) * mix(Turn.z, max(Turn.z, 0.8), rain) * wet_ * smoothstep(40.0, 14.0, dist) * open * topmost;
    vec3 m = normalize(vec3(wave.x * swell * 0.10 + drops.x * 0.22, 1.0, wave.y * swell * 0.10 + drops.y * 0.22));
    vec3 dir = p / dist, ray = reflect(dir, m);
    ray.y = max(ray.y, 0.02);

    vec3 back = film ? Sky.rgb : skyAt(ray, rough * More.z) * open + Sky.rgb * 0.10 * (1.0 - open), color = back;
    vec3 from = p + Shift.xyz;
    float found = 0.35, jitter = film ? hash(gl_FragCoord.xy + fract(t) * 61.0) : 0.25 + 0.5 * fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))), step_ = 0.10 + dist * 0.012, go = step_ * (0.4 + jitter);
    vec2 last = uv;
    float facing = 1.0 - max(dot(-dir, m), 0.0), power = min(mix(base, 1.0, facing * facing * facing) * Look.x * gloss, 0.97) * flat_ * puddle;
    // where the ground hardly mirrors, nobody sees whether a thing or the sky is mirrored
    int steps = Turn.w < 0.5 || !film && power < 0.04 ? 0 : !film && power < 0.12 ? int(Quality.x) / 2 : int(Quality.x), refine = int(Quality.y);
    if (!film && kind != 3 && kind < 4) steps = min(steps, max(int(Quality.x) / 2, 20)); // rough ground is blurred below, fine steps are not seen there
    float grow = film ? 1.13 : 1.0 + 5.2 / float(max(steps, 1));
    for (int i = 0; i < steps; i++) {
        if (dist > Sky.w) break; // beyond the traced range only the sky is mirrored, without a visible border
        vec3 q = from + ray * go;
        vec4 c = ToScreen * vec4(q, 1.0);
        if (c.w <= 0.02) break;
        vec2 s = c.xy / c.w * 0.5 + 0.5;
        if (s.x < 0.0 || s.y < 0.0 || s.x > 1.0 || s.y > 1.0) break;
        last = s;
        float sd = textureLod(Depth, s, 0.0).r;
        float gap = sd >= 0.99999 ? -1.0 : length(q) - length(world(s, sd));
        if (gap > 0.0 && gap < step_ * 1.6 + 0.15) {
            float lo = go - step_, hi = go;
            for (int k = 0; k < refine; k++) {
                float mid = (lo + hi) * 0.5;
                vec3 e = from + ray * mid;
                vec4 f = ToScreen * vec4(e, 1.0);
                s = f.xy / f.w * 0.5 + 0.5;
                if (length(e) - length(world(s, textureLod(Depth, s, 0.0).r)) > 0.0) hi = mid; else lo = mid;
            }
            last = s;
            found = 1.0;
            break;
        }
        step_ *= grow;
        go += step_;
    }
    vec2 rim = film ? smoothstep(vec2(0.0), vec2(0.09), last) * smoothstep(vec2(0.0), vec2(0.09), 1.0 - last) : smoothstep(vec2(0.0), vec2(0.12, 0.22), last) * smoothstep(vec2(0.0), vec2(0.12, 0.22), 1.0 - last);
    vec3 seen = found > 0.9 || film ? textureLod(Picture, last, 0.0).rgb : vec3(0.0);
    int soft = int(Quality.z);
    if (!film && soft > 1 && found > 0.9) { // rough ground mirrors softer the farther away the mirrored thing is
        float radius = clamp(rough * More.z * go / (dist + go), 0.0, 0.05), turn = jitter * 6.283, sum = 1.0;
        soft = clamp(int(radius / texel.y * 1.5) + 1, 1, soft); // a blur of a few pixels needs few samples
        for (int i = 1; i < soft; i++) {
            float a = turn + float(i) * 2.4, far = radius * sqrt(float(i) / float(soft));
            seen += textureLod(Picture, clamp(last + vec2(cos(a) * texel.x / texel.y, sin(a)) * far, 0.001, 0.999), 0.0).rgb;
            sum += 1.0;
        }
        seen /= sum;
    }
    if (found > 0.9) color = mix(back, seen, rim.x * rim.y);
    else if (film && textureLod(Depth, last, 0.0).r >= 0.99999) color = mix(Sky.rgb, seen, rim.x * rim.y);
    float reach = film ? smoothstep(Sky.w, Sky.w * 0.55, dist) : 1.0;
    if (!film) {
        color = mix(color, back, smoothstep(Sky.w * 0.55, Sky.w, dist)) + drops.z * (0.16 + 0.35 * back) * (Look.z >= 2.0 ? 1.0 - rain * smoothstep(17.0, 10.0, dist) : 1.0) /* near by the falling drops bring their own ring */;
        reach = 1.0 - total_fog_value(fog_spherical_distance(p), fog_cylindrical_distance(p), FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd) * FogColor.a;
    }
    if (kind == 4) color = mix(color, color * vec3(0.86, 0.95, 1.06), 0.7);
    float f = power * reach;
    float dark = Look.w * (film ? 1.0 : min(gloss, 1.0)) * flat_ * puddle * (1.0 - f) * reach;
    float a = f + dark; // reflection over a slightly darker, wet ground
    fragColor = vec4(color * f / max(a, 1e-3), min(a, 0.96));
}
