#version 330

#moj_import <atomic-client:safe.glsl>

// One pass over the finished world: moving waves on water, soft shading of corners, a glow around bright things and the flare of the sun.

layout(std140) uniform FgfLook {
    mat4 ToScreen;   // camera relative world -> clip
    mat4 ToWorld;
    vec4 Cam;        // camera position wrapped to 256, w = time
    vec4 Sun;        // direction, w = how much it shines (0 at night and in rain)
    vec4 Opt;        // waves, soft light, lens flare, glow
    vec4 More;       // sun rays, brighter towards the sun, quality 0..2, wave speed
    vec4 Fine;       // of the flare: size, rainbow ring, coloured discs, star
    vec4 Last;       // ray length, glints on water, reach of the corner shade, colour of the sun
};
uniform sampler2D Picture;
uniform sampler2D Depth;
uniform sampler2D Ground; // r = material, g = height of the ground
uniform sampler2D Solid;  // depth before glass, ice and water: the sun shines through them

out vec4 fragColor;

vec3 world(vec2 uv, float d) {
    vec4 p = ToWorld * vec4(vec3(uv, d) * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}
vec3 worldAt(vec2 uv) { return world(uv, textureLod(Depth, uv, 0.0).r); }

// slope of a few crossing waves
vec2 slope(vec2 at, float t) {
    vec2 s = vec2(0.0);
    vec2 dir = vec2(1.0, 0.3);
    float len = 3.1, high = 0.05;
    for (int i = 0; i < 5; i++) {
        vec2 n = normalize(dir);
        float k = 6.2832 / len;
        s += n * cos(dot(at, n) * k + t * sqrt(9.8 * k)) * high * k;
        dir = vec2(dir.x * 0.36 - dir.y * 0.93, dir.x * 0.93 + dir.y * 0.36);
        len *= 0.66;
        high *= 0.62;
    }
    return s;
}

vec3 rainbow(float t) { return 0.5 + 0.5 * cos(6.2832 * (clamp(t, 0.0, 1.0) * 0.75 + vec3(0.0, 0.67, 0.33))); }

// The flare of a camera lens: core, star, ring in the colours of the rainbow and a chain of discs through the middle of the picture.
vec3 lens(vec2 uv, vec2 s, float aspect, vec3 sunColor, out vec4 paint) {
    paint = vec4(0.0); // ring and discs are painted over the picture: only added light would vanish on a bright sky
    vec2 to = (uv - s) * vec2(aspect, 1.0), mid = vec2(0.5) - s;
    float size = Fine.x, r = length(to) / size, a = atan(to.y, to.x);
    vec3 f = sunColor * (exp(-r * 11.0) * 0.55 + exp(-r * 3.5) * 0.14);
    if (Fine.w > 0.0) {
        float spikes = pow(abs(cos(a * 4.0 + 0.4)), 90.0) * exp(-r * 5.0) * 0.55;
        float hair = max(sin(a * 41.0) * sin(a * 23.0 + 1.3) * sin(a * 67.0 + 0.7), 0.0) * exp(-r * 3.2) * 0.9;
        float streak = exp(-abs(to.y) * 150.0 / size) * exp(-abs(to.x) * 2.4 / size) * 0.35;
        f += sunColor * (spikes + hair + streak) * Fine.w;
    }
    if (Fine.y > 0.0) {
        float d = (r - 0.235) / 0.022;
        float ringA = exp(-d * d) * 0.42 * Fine.y * (0.75 + 0.25 * sin(a * 3.0 + 1.0));
        paint += vec4(rainbow(0.5 + d * 0.35), 1.0) * ringA;
        float outer = (r - 0.36) / 0.05;
        paint += vec4(rainbow(0.5 + outer * 0.3), 1.0) * exp(-outer * outer) * 0.14 * Fine.y * smoothstep(0.2, 1.0, dot(to / max(length(to), 1e-5), mid / max(length(mid), 1e-5)));
    }
    if (Fine.z > 0.0) {
        // place along the line, radius, colour
        const vec4 disc[10] = vec4[](vec4(0.30, 0.030, 0.0, 0.0), vec4(0.46, 0.062, 1.0, 0.0), vec4(0.55, 0.045, 2.0, 0.0), vec4(0.66, 0.017, 0.0, 0.0), vec4(0.90, 0.072, 3.0, 0.0),
                vec4(1.00, 0.040, 4.0, 0.0), vec4(1.06, 0.022, 5.0, 0.0), vec4(1.30, 0.105, 6.0, 0.0), vec4(1.38, 0.012, 5.0, 0.0), vec4(1.72, 0.165, 7.0, 0.0));
        const vec3 tint[8] = vec3[](vec3(1.0, 0.9, 0.25), vec3(0.45, 1.0, 0.3), vec3(1.0, 0.95, 0.35), vec3(1.0, 0.45, 0.15), vec3(1.0, 0.25, 0.3), vec3(0.9, 0.97, 1.0), vec3(0.3, 0.85, 0.8), vec3(0.15, 0.7, 0.75));
        float apart = clamp(length(mid) * 2.6, 0.2, 1.0); // with the sun in the middle they would all lie on each other
        for (int i = 0; i < 10; i++) {
            vec2 at = s + mid * 2.0 * disc[i].x * 0.82;
            float d = length((uv - at) * vec2(aspect, 1.0)) / (disc[i].y * size);
            if (d < 1.25) {
                float body = smoothstep(1.0, 0.92, d) * (0.35 + 0.65 * d * d);
                paint += vec4(tint[int(disc[i].z)], 1.0) * body * (disc[i].y < 0.02 ? 0.55 : 0.22) * Fine.z * apart;
                if (i == 9) paint += vec4(rainbow((d - 0.86) * 4.0), 1.0) * smoothstep(0.86, 0.95, d) * smoothstep(1.2, 1.0, d) * 0.30 * Fine.z * apart;
            }
        }
    }
    return f;
}

void main() {
    int quality = int(More.z + 0.5);
    const vec3 suns[4] = vec3[](vec3(1.0, 0.84, 0.56), vec3(1.0, 0.97, 0.94), vec3(1.0, 0.72, 0.32), vec3(0.72, 0.84, 1.0));
    vec3 sunColor = suns[int(Last.w + 0.5)];
    ivec2 size = textureSize(Depth, 0), px = ivec2(gl_FragCoord.xy);
    vec2 texel = 1.0 / vec2(size), uv = gl_FragCoord.xy * texel;
    float d = texelFetch(Depth, px, 0).r, aspect = float(size.x) / float(size.y);
    vec3 color = texelFetch(Picture, px, 0).rgb;
    if (d < 0.99999) {
        vec3 p = world(uv, d);
        float dist = length(p);
        vec3 r = worldAt(uv + vec2(texel.x, 0)) - p, l = p - worldAt(uv - vec2(texel.x, 0));
        vec3 u = worldAt(uv + vec2(0, texel.y)) - p, b = p - worldAt(uv - vec2(0, texel.y));
        vec3 n = normalize(cross(dot(r, r) < dot(l, l) ? r : l, dot(u, u) < dot(b, b) ? u : b));
        if (dot(n, p) > 0.0) n = -n;

        bool water = false;
        if (Opt.x > 0.0 && n.y > 0.9 && p.y < 0.0) {
            float high = fract(p.y + Cam.y);
            if (high > 0.86 && high < 0.91) {
                water = true; // still water stands at 8/9 of its block
                if (max(abs(p.x), abs(p.z)) < 62.0) {
                    vec4 g = texelFetch(Ground, ivec2(mod(floor(p.xz + Cam.xz), 128.0)), 0);
                    float top = floor(p.y + Cam.y - 0.02), away = abs(mod(top - floor(g.g * 255.0 + 0.5) + 128.0, 256.0) - 128.0);
                    water = away < 1.5 && int(g.r * 255.0 / 40.0 + 0.5) == 5;
                }
            }
        }
        if (water) {
            vec2 s = slope(p.xz + Cam.xz, Cam.w * More.w) * Opt.x / (1.0 + dist * 0.03);
            vec2 bent = clamp(uv + s * 0.05 / (1.0 + dist * 0.12), texel, 1.0 - texel);
            if (textureLod(Depth, bent, 0.0).r < 0.99999) color = textureLod(Picture, bent, 0.0).rgb;
            vec3 m = normalize(vec3(-s.x, 1.0, -s.y)), dir = p / dist;
            float glint = pow(max(dot(reflect(dir, m), Sun.xyz), 0.0), 220.0) * Sun.w;
            color *= 1.0 + dot(s, vec2(0.7, 0.5)) * 0.45;
            color += sunColor * glint * 1.3 * Last.y;
        } else if (Opt.y > 0.0 && dist < 80.0) {
            // corners and feet of walls get darker the more of the near world stands above them
            float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))) * 6.283;
            float radius = clamp(0.7 / (dist + 0.5), 0.008, 0.12) * Last.z, hidden = 0.0, reach = 1.6 * Last.z;
            int count = quality == 0 ? 6 : quality == 1 ? 12 : 20;
            for (int i = 0; i < count; i++) {
                float a = jitter + float(i) * 2.399, far = radius * sqrt((float(i) + 0.5) / float(count));
                vec2 q = uv + vec2(cos(a) / aspect, sin(a)) * far;
                vec3 v = worldAt(q) - p;
                float len = length(v);
                if (len > 0.001 && len < reach) hidden += max(dot(n, v / len) - 0.1, 0.0) * (1.0 - len / reach);
            }
            color *= 1.0 - min(hidden / float(count) * 2.6, 0.55) * Opt.y * smoothstep(80.0, 50.0, dist);
            float face = dot(n, Sun.xyz);
            color *= mix(vec3(1.0), face > 0.0 ? vec3(1.09, 1.04, 0.96) : vec3(0.94, 0.96, 1.02), abs(face) * Opt.y * Sun.w);
        }
    }
    if (Opt.w > 0.0) {
        vec3 around = vec3(0.0);
        int count = quality == 0 ? 8 : quality == 1 ? 16 : 24;
        for (int i = 0; i < count; i++) {
            float a = float(i) * 2.399, far = 0.035 * sqrt((float(i) + 0.5) / float(count));
            around += max(textureLod(Picture, uv + vec2(cos(a) / aspect, sin(a)) * far, 0.0).rgb - 0.72, 0.0);
        }
        color += around / float(count) * 1.6 * Opt.w;
    }
    if (Sun.w > 0.0 && (More.x > 0.0 || More.y > 0.0)) {
        vec3 dir = normalize(world(uv, 0.5));
        float towards = max(dot(dir, Sun.xyz), 0.0);
        // looking into the sun everything gets brighter and warmer
        // only what is not bright already, so the sky around the sun does not turn into one white area
        vec3 lift = vec3(0.30, 0.23, 0.12) * pow(towards, 6.0) * More.y * Sun.w;
        color += color * lift * max(1.0 - dot(color, vec3(0.33)), 0.0) * 1.6;
        vec4 sc = ToScreen * vec4(Sun.xyz * 100.0, 1.0);
        if (More.x > 0.0 && sc.w > 0.0) {
            // shafts of light: walk from the pixel to the sun and count how much open sky lies on the way
            int steps = quality == 0 ? 16 : quality == 1 ? 32 : 56;
            vec2 sun = sc.xy / sc.w * 0.5 + 0.5, step_ = (sun - uv) * Last.x / float(steps);
            float keep = pow(0.16, 1.0 / float(steps));
            float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))), light = 0.0, weight = 1.0, all = 0.0;
            for (int i = 0; i < steps; i++) {
                vec2 q = uv + step_ * (float(i) + jitter);
                if (q.x > 0.0 && q.y > 0.0 && q.x < 1.0 && q.y < 1.0 && textureLod(Solid, q, 0.0).r >= 0.99999) light += weight * exp(-length((q - sun) * vec2(aspect, 1.0)) * 5.0);
                all += weight;
                weight *= keep;
            }
            color += max(1.0 - color, 0.0) * sunColor * min(light / all * 0.65 * pow(towards, 2.0) * More.x * Sun.w, 0.8);
        }
    }
    if (Opt.z > 0.0 && Sun.w > 0.0) {
        vec4 c = ToScreen * vec4(Sun.xyz * 100.0, 1.0);
        if (c.w > 0.0) {
            vec2 s = c.xy / c.w * 0.5 + 0.5;
            float seen = 0.0;
            // many points over the whole disc: a few gaps in leaves are enough to let the flare through
            int count = quality == 0 ? 20 : 48;
            for (int i = 0; i < count; i++) {
                float a = float(i) * 2.399, far = 0.035 * sqrt((float(i) + 0.5) / float(count));
                vec2 q = s + vec2(cos(a) / aspect, sin(a)) * far;
                if (q.x > 0.0 && q.y > 0.0 && q.x < 1.0 && q.y < 1.0 && textureLod(Solid, q, 0.0).r >= 0.99999) seen += 1.0 / float(count);
            }
            if (seen > 0.0) {
                vec4 paint;
                vec3 shine = lens(uv, s, aspect, sunColor, paint);
                float how = sqrt(seen) * Sun.w * Opt.z;
                if (paint.a > 0.0) color = mix(color, paint.rgb / paint.a, min(paint.a * how, 0.6));
                color += shine * how * max(1.0 - color * 0.7, 0.0);
            }
        }
    }
    fragColor = vec4(color, 1.0);
}
