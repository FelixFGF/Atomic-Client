#version 330

#moj_import <atomic-client:safe.glsl>

#moj_import <atomic-client:fgf.glsl>

uniform sampler2D Behind;
uniform sampler2D Hand;
uniform sampler2D Depth;
in vec2 uv;
out vec4 fragColor;

// Clock: time, how solid, bend, brightness. Sun: material, fog amount, speed, rim width. Moon: outer glow. ColorA, ColorB.
bool held(vec2 p) { return texture(Depth, p).r < 1.0; }

void main() {
    vec2 size = vec2(textureSize(Hand, 0)), at = gl_FragCoord.xy / size, px = vec2(size.y / size.x, 1.0);
    float width = Sun.w * 0.012, inside = 0.0;
    vec2 away = vec2(0.0);
    for (int i = 0; i < 12; i++) { // how much of the hand is around this point, and on which side it ends
        float a = float(i) * 0.5236, r = i % 2 == 0 ? 1.0 : 0.5;
        vec2 d = vec2(cos(a), sin(a));
        if (held(at + d * px * width * r)) inside += 1.0; else away += d;
    }
    inside /= 12.0;
    vec3 back = texture(Behind, at).rgb;
    if (!held(at)) {
        if (inside <= 0.0 || Moon.x <= 0.0) discard;
        fragColor = vec4(back + mix(ColorA.rgb, ColorB.rgb, at.y) * inside * inside * Moon.x * 1.6, 1.0);
        return;
    }
    vec3 hand = texture(Hand, at).rgb;
    vec2 t = 1.5 / size;
    float lx = dot(texture(Hand, at + vec2(t.x, 0)).rgb - texture(Hand, at - vec2(t.x, 0)).rgb, vec3(0.333));
    float ly = dot(texture(Hand, at + vec2(0, t.y)).rgb - texture(Hand, at - vec2(0, t.y)).rgb, vec3(0.333));
    float rim = 1.0 - inside, time = Clock.x * Sun.z;
    vec2 bend = (vec2(lx, ly) * 0.05 - away / 12.0 * 0.07) * Clock.z;
    vec2 q = at / px * 5.0;
    int kind = int(Sun.x + 0.5);
    vec3 glass;
    if (kind == 4) { // frosted: many small bends
        glass = vec3(0.0);
        for (int i = 0; i < 8; i++) glass += texture(Behind, at + bend + (hash22(gl_FragCoord.xy + float(i) * 7.3) - 0.5) * 0.035 * px).rgb;
        glass = glass / 8.0 * 0.9 + 0.08;
        float ice = smoothstep(0.55, 0.8, fbm2(q * 6.0));
        glass += ice * 0.22;
    } else glass = vec3(texture(Behind, at + bend * 1.08).r, texture(Behind, at + bend).g, texture(Behind, at + bend * 0.92).b);
    float light = dot(hand, vec3(0.299, 0.587, 0.114));
    vec3 tint = mix(ColorA.rgb, ColorB.rgb, clamp(at.y * 1.3 + 0.25 * sin(time * 0.6 + q.x), 0.0, 1.0));
    glass = mix(glass, glass * (0.55 + tint), 0.55) + tint * 0.05;
    if (kind == 1) { // drifting fog
        float f = fbm3(vec3(q * 1.3 + vec2(time * 0.12, -time * 0.2), time * 0.15));
        glass = mix(glass, tint * (0.35 + 1.1 * f), Sun.y * smoothstep(0.3, 0.75, f));
    } else if (kind == 2) { // star cloud
        vec3 p = vec3(q, time * 0.1);
        float w = fbm3(p + 1.6 * fbm3(p * 0.8 + 3.0)), v = fbm3(p * 2.1 - 5.0);
        vec3 cloud = ColorA.rgb * smoothstep(0.35, 0.8, w) * 1.3 + ColorB.rgb * smoothstep(0.5, 0.85, v) * 1.1;
        vec2 cell = floor(q * 9.0), r = hash22(cell);
        cloud += step(0.86, r.x) * smoothstep(0.12, 0.0, length(fract(q * 9.0) - 0.3 - 0.4 * r)) * (0.6 + 0.4 * sin(time * 4.0 + r.y * 40.0));
        glass = mix(glass, cloud + vec3(0.015, 0.012, 0.04), Sun.y);
    } else if (kind == 3) { // energy that runs through it
        float n = fbm3(vec3(q * 1.6, time * 0.35)), line = abs(fract(n * 5.0 - time * 0.25) - 0.5);
        glass = glass * (1.0 - 0.45 * Sun.y) + tint * Sun.y * (0.9 * smoothstep(0.10, 0.0, line) + 0.25 * smoothstep(0.35, 0.0, line));
    }
    vec3 c = mix(glass * (0.72 + 0.55 * light), hand, Clock.y);
    c += pow(rim, 1.5) * mix(vec3(1.0), tint, 0.45) * 0.75 * (1.0 - 0.5 * Clock.y);      // edge light
    c += smoothstep(0.05, 0.25, abs(lx) + abs(ly)) * 0.18 * (1.0 - Clock.y);              // pixels of the item stay readable
    float band = q.x * 0.7 + q.y - time * 0.5;
    c += 0.10 * smoothstep(0.93, 1.0, sin(band)) * (1.0 - Clock.y);                       // a slow reflection
    fragColor = vec4(clamp(c * Clock.w, 0.0, 1.0), 1.0);
}
