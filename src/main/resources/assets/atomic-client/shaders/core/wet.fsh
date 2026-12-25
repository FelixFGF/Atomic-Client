#version 330

#moj_import <atomic-client:safe.glsl>

// Screen space ray marching: every glossy ground pixel sends one ray into the picture that was just drawn.

layout(std140) uniform FgfWet {
    mat4 ToScreen;   // camera relative world -> clip
    mat4 ToWorld;
    vec4 Cam;        // camera position wrapped to 256, w = time
    vec4 Look;       // strength, roughness, mode (0 everything, 1 puddles), darkness
    vec4 Sky;        // colour used where a ray leaves the picture, w = range
    vec4 Shine;      // strength on ice, polished blocks, stone and wood, rough ground
    vec4 Quality;    // steps, refining steps, samples of soft reflections, picture pixels per pixel here
    vec4 More;       // camera height wrapped to 256, water strength, softness, cracks in ice
};
uniform sampler2D Picture;
uniform sampler2D Depth;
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
vec3 world(vec2 uv, float d) {
    vec4 p = ToWorld * vec4(vec3(uv, d) * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

void main() {
    ivec2 size = textureSize(Depth, 0), px = min(ivec2(gl_FragCoord.xy * Quality.w), size - 1);
    float d = texelFetch(Depth, px, 0).r;
    if (d >= 0.99999) discard;
    vec2 texel = 1.0 / vec2(size), uv = (vec2(px) + 0.5) * texel;
    vec3 p = world(uv, d);
    float dist = length(p);
    bool film = Cam.y > 0.5; // the cutscene keeps its own look
    if (film && dist > Sky.w || p.y > 0.0) discard;
    int wide = film ? 1 : clamp(int(dist / 10.0), 1, 9); // far away single pixels are too close together for a clean normal
    // normal from the nearer neighbours, so edges stay clean
    vec3 r = world(uv + vec2(texel.x * wide, 0), texelFetch(Depth, min(px + ivec2(wide, 0), size - 1), 0).r) - p;
    vec3 l = p - world(uv - vec2(texel.x * wide, 0), texelFetch(Depth, max(px - ivec2(wide, 0), ivec2(0)), 0).r);
    vec3 u = world(uv + vec2(0, texel.y), texelFetch(Depth, min(px + ivec2(0, 1), size - 1), 0).r) - p;
    vec3 b = p - world(uv - vec2(0, texel.y), texelFetch(Depth, max(px - ivec2(0, 1), ivec2(0)), 0).r);
    vec3 n = normalize(cross(dot(r, r) < dot(l, l) ? r : l, dot(u, u) < dot(b, b) ? u : b));
    if (dot(n, p) > 0.0) n = -n;
    float flat_ = smoothstep(0.90, 0.985, n.y);
    if (flat_ <= 0.0) discard;

    vec2 at = p.xz + Cam.xz;
    if (Cam.y < -0.5) { // rain only: not where no rain falls (desert). Beyond the map the camera decides.
        bool rains = max(abs(p.x), abs(p.z)) < 62.0 ? texelFetch(Ground, ivec2(mod(floor(at), 128.0)), 0).b > 0.5 : Cam.y > -1.5;
        if (!rains) discard;
    }
    float puddle = 1.0, gloss = 1.0, rough = 0.0, base = 0.16;
    int kind = 0;
    if (!film) {
        float top = floor(p.y + More.x - 0.02);
        vec4 g = texelFetch(Ground, ivec2(mod(floor(at), 128.0)), 0);
        float away = abs(mod(top - floor(g.g * 255.0 + 0.5) + 128.0, 256.0) - 128.0);
        if (away < 1.5 && max(abs(p.x), abs(p.z)) < 62.0) kind = int(g.r * 255.0 / 40.0 + 0.5);
        if (kind == 4) { gloss = Shine.x; base = 0.58; rough = 0.015; }
        else if (kind == 5) { gloss = More.y; base = 0.30; rough = 0.02; }
        else if (kind == 3) { gloss = Shine.y; base = 0.30; rough = 0.05; }
        else if (kind == 1) { gloss = Shine.w; rough = 0.35; }
        else { gloss = Shine.z; rough = 0.16; }
        // far water is not in the map: still water stands at 8/9 of its block, nothing else does
        float high = fract(p.y + More.x);
        if (More.y < 0.001 && kind != 4 && kind != 3 && high > 0.878 && high < 0.899) discard;
        if (gloss < 0.01) discard; // nothing to trace here
    }
    if (Look.z > 0.5 && kind != 4) puddle = smoothstep(0.46, 0.60, noise(at * 0.33) * 0.65 + noise(at * 1.1) * 0.35);
    float t = Cam.w;
    vec2 wave = vec2(noise(at * 5.0 + t * 0.55) - 0.5, noise(at * 5.0 + 17.0 - t * 0.5) - 0.5) + (vec2(hash(floor(at * 16.0)), hash(floor(at * 16.0) + 9.0)) - 0.5) * 0.7;
    if (!film) wave = vec2(noise(at * 2.2 + t * 0.4) - 0.5, noise(at * 2.2 + 17.0 - t * 0.35) - 0.5) / (1.0 + dist * 0.09); // calm far away, else it sparkles
    if (kind == 4) { // ice: smooth plates with fine cracks that bend the mirrored picture
        float crack = abs(noise(at * 1.7) - 0.5) + 0.5 * abs(noise(at * 4.3 + 8.0) - 0.5);
        wave = wave * 0.25 + (vec2(noise(at * 0.9), noise(at * 0.9 + 31.0)) - 0.5) * 0.35 + More.w * smoothstep(0.05, 0.0, crack) * 1.4;
    }
    vec3 m = normalize(vec3(wave.x * Look.y * 0.10, 1.0, wave.y * Look.y * 0.10));
    vec3 dir = p / dist, ray = reflect(dir, m);
    ray.y = max(ray.y, 0.02);

    vec3 color = Sky.rgb;
    float found = 0.35, jitter = film ? hash(gl_FragCoord.xy + fract(t) * 61.0) : 0.25 + 0.5 * fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))), step_ = 0.10 + dist * 0.012, go = step_ * (0.4 + jitter);
    vec2 last = uv;
    int steps = int(Quality.x), refine = int(Quality.y);
    float grow = film ? 1.13 : 1.0 + 5.2 / Quality.x;
    for (int i = 0; i < steps; i++) {
        if (dist > Sky.w) break; // beyond the traced range only the sky is mirrored, without a visible border
        vec3 q = p + ray * go;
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
                vec3 e = p + ray * mid;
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
    vec2 rim = smoothstep(vec2(0.0), vec2(0.09), last) * smoothstep(vec2(0.0), vec2(0.09), 1.0 - last);
    vec3 seen = textureLod(Picture, last, 0.0).rgb;
    int soft = int(Quality.z);
    if (!film && soft > 1) { // rough ground mirrors softer the farther away the mirrored thing is
        float radius = clamp(rough * More.z * go / (dist + go), 0.0, 0.05), turn = jitter * 6.283, sum = 1.0;
        for (int i = 1; i < soft; i++) {
            float a = turn + float(i) * 2.4, far = radius * sqrt(float(i) / float(soft));
            seen += textureLod(Picture, clamp(last + vec2(cos(a) * texel.x / texel.y, sin(a)) * far, 0.001, 0.999), 0.0).rgb;
            sum += 1.0;
        }
        seen /= sum;
    }
    if (found > 0.9) color = mix(Sky.rgb, seen, rim.x * rim.y);
    else if (textureLod(Depth, last, 0.0).r >= 0.99999) color = mix(Sky.rgb, seen, rim.x * rim.y);
    float facing = 1.0 - max(dot(-dir, m), 0.0);
    float reach = film ? smoothstep(Sky.w, Sky.w * 0.55, dist) : 1.0;
    if (!film) color = mix(color, Sky.rgb, smoothstep(Sky.w * 0.55, Sky.w, dist));
    if (kind == 4) color = mix(color, color * vec3(0.86, 0.95, 1.06), 0.7);
    float f = min(mix(base, 1.0, facing * facing * facing) * Look.x * gloss, 0.97) * flat_ * puddle * reach;
    float dark = Look.w * (film ? 1.0 : min(gloss, 1.0)) * flat_ * puddle * (1.0 - f) * reach;
    float a = f + dark; // reflection over a slightly darker, wet ground
    fragColor = vec4(color * f / max(a, 1e-3), min(a, 0.96));
}
