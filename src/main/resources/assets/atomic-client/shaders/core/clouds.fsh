#version 330

#moj_import <atomic-client:safe.glsl>

// Clouds with real depth: every pixel walks through a layer of the world and collects light. Drawn at half size, joined by clouds_join.

layout(std140) uniform FgfClouds {
    mat4 ToWorld;    // clip -> camera relative world
    vec4 Cam;        // position in the repeating cloud field, w = time
    vec4 Layer;      // bottom, top (relative to the camera), cover, size
    vec4 SunDir;     // w = steps
    vec4 SunColor;   // w = density
    vec4 High;       // light from above, w = far end
    vec4 Low;        // light from below, w = strength
};
uniform sampler2D Depth;
uniform sampler2D Noise;

out vec4 fragColor;

// the green channel holds the red one shifted by one layer, so one filtered read gives two layers
float field(vec3 p) {
    vec3 i = floor(p), f = p - i;
    f = f * f * (3.0 - 2.0 * f);
    vec2 v = textureLod(Noise, (i.xz + vec2(41.0, 89.0) * i.y + f.xz + 0.5) / 256.0, 0.0).rg;
    return mix(v.x, v.y, f.y);
}

// away: distance to the eye. Small shapes fade out before they get smaller than a step, otherwise a grid appears.
float density(vec3 p, float away) {
    float h = (p.y - Layer.x) / (Layer.y - Layer.x);
    if (h <= 0.0 || h >= 1.0) return 0.0;
    vec3 q = vec3(p.x + Cam.x, (p.y - Layer.x) * 1.5, p.z + Cam.z) / 128.0; // wraps every 256 cells
    float big = field(q), mid = field(q * 2.0 + vec3(0.0, 7.0, 0.0));
    // flat below, towers above: high places need more cloud
    float shape = big * 0.64 + mid * 0.36;
    float need = mix(0.78, 0.36, Layer.z) + 0.26 * h * h, d = (shape - need) * smoothstep(0.0, 0.10, h) * smoothstep(1.0, 0.72, h);
    if (d <= 0.0) return 0.0;
    float some = 1.0 - smoothstep(500.0, 1500.0, away), fine = 1.0 - smoothstep(120.0, 420.0, away);
    d -= some > 0.0 ? mix(0.042, (1.0 - field(q * 6.0 + vec3(Cam.w * 0.02, -Cam.w * 0.03, 0.0))) * 0.085, some) : 0.042;
    d -= fine > 0.0 ? mix(0.022, (1.0 - field(q * 17.0 + vec3(0.0, Cam.w * 0.06, 0.0))) * 0.045, fine) : 0.022;
    return clamp(d * 7.0, 0.0, 1.0);
}

void main() {
    ivec2 full = textureSize(Depth, 0), px = min(ivec2(gl_FragCoord.xy) * 2, full - 1);
    float depth = texelFetch(Depth, px, 0).r;
    vec4 w = ToWorld * vec4(vec3((vec2(px) + 0.5) / vec2(full), depth) * 2.0 - 1.0, 1.0);
    vec3 end = w.xyz / w.w;
    float stop = depth >= 0.99999 ? High.w : min(length(end), High.w);
    vec3 dir = normalize(end);

    // part of the ray inside the layer
    float a = 0.0, b = stop;
    if (abs(dir.y) < 1e-4) {
        if (Layer.x > 0.0 || Layer.y < 0.0) { fragColor = vec4(0.0); return; }
    } else {
        float t0 = Layer.x / dir.y, t1 = Layer.y / dir.y;
        a = max(0.0, min(t0, t1));
        b = min(stop, max(t0, t1));
    }
    if (b <= a) { fragColor = vec4(0.0); return; }

    float sun = max(dot(dir, SunDir.xyz), 0.0);
    // much light forward around the sun, a little back
    float phase = 0.62 + 0.9 * pow(sun, 6.0) + 2.6 * pow(sun, 48.0);
    float grain = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715))));
    int steps = int(SunDir.w);
    float tall = Layer.y - Layer.x, t = a, clear = 1.0;
    t += (tall * 0.045 + a * 0.007) * grain;
    vec3 sum = vec3(0.0);
    float seen = 0.0, weight = 0.0;
    for (int i = 0; i < steps && t < b && clear > 0.02; i++) {
        vec3 p = dir * t;
        float d = density(p, t), go = tall * 0.045 + t * 0.007;
        if (d > 0.0) {
            float shade = 0.0, reach = tall * 0.07;
            for (int k = 0; k < 4; k++) {
                shade += density(p + SunDir.xyz * reach, 9999.0) * reach;
                reach *= 1.9;
            }
            float h = (p.y - Layer.x) / tall, thick = d * SunColor.w;
            float through = exp(-shade * SunColor.w * 0.55) * 0.85 + exp(-shade * SunColor.w * 0.12) * 0.25; // light that bounced inside reaches deeper
            float powder = 1.0 - 0.55 * exp(-d * 5.0);
            vec3 light = SunColor.rgb * through * phase * powder + mix(Low.rgb, High.rgb, smoothstep(0.0, 0.85, h)) * (0.45 + 0.35 * h);
            float gone = 1.0 - exp(-thick * go);
            sum += light * gone * clear;
            seen += t * gone * clear;
            weight += gone * clear;
            clear *= 1.0 - gone;
        } else go *= 1.9;
        t += go;
    }
    float alpha = 1.0 - clear;
    if (weight > 0.0) alpha *= 1.0 - smoothstep(High.w * 0.55, High.w, seen / weight);
    alpha *= Low.w;
    vec3 c = weight > 0.0 ? sum / weight : vec3(0.0);
    c = 1.0 - exp(-c * 1.15); // bright rims keep their colour
    fragColor = vec4(c, alpha);
}
