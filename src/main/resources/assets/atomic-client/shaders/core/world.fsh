#version 330

#moj_import <atomic-client:safe.glsl>

uniform sampler2D Sampler0; // glyph distance fields

in vec2 uv;
in vec4 tint;
flat in int kind;
flat in float param;

out vec4 fragColor;

float grain(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    vec4 h = fract(sin(vec4(0.0, 57.0, 21.0, 78.0) + dot(i, vec3(1.0, 57.0, 113.0))) * 43758.5453);
    vec4 k = fract(sin(vec4(1.0, 58.0, 22.0, 79.0) + dot(i, vec3(1.0, 57.0, 113.0))) * 43758.5453);
    vec4 u = fract(sin(vec4(113.0, 170.0, 134.0, 191.0) + dot(i, vec3(1.0, 57.0, 113.0))) * 43758.5453);
    vec4 v = fract(sin(vec4(114.0, 171.0, 135.0, 192.0) + dot(i, vec3(1.0, 57.0, 113.0))) * 43758.5453);
    float a = mix(mix(h.x, k.x, f.x), mix(h.y, k.y, f.x), f.y), b = mix(mix(u.x, v.x, f.x), mix(u.y, v.y, f.x), f.y);
    return mix(a, b, f.z);
}

void main() {
    float a = 1.0;
    vec3 c = tint.rgb;
    if (kind == 1) { // letter
        float d = texture(Sampler0, uv).r;
        float w = max(fwidth(d) * 0.75, 0.004);
        a = smoothstep(0.706 - w, 0.706 + w, d);
        a = max(a, param * smoothstep(0.02, 0.7, d) * 0.75);
    } else if (kind == 2) { // soft dot
        float l = length(uv);
        a = clamp(1.0 - l, 0.0, 1.0);
        a = a * a;
        c = mix(c, vec3(1.0), param * smoothstep(0.45, 0.0, l));
    } else if (kind == 3) { // ring, param = thickness
        float l = length(uv);
        a = smoothstep(1.0 - param, 1.0 - param * 0.55, l) * smoothstep(1.0, 1.0 - param * 0.45, l);
    } else if (kind == 4) { // ribbon, bright in the middle
        float l = abs(uv.y);
        a = (1.0 - l) * (1.0 - l);
        c = mix(c, vec3(1.0), param * smoothstep(0.35, 0.0, l));
    } else if (kind == 5) { // six-armed snow crystal
        float l = length(uv), t = abs(mod(atan(uv.y, uv.x), 1.0471976) - 0.5235988);
        vec2 q = l * vec2(cos(t - 0.5235988), sin(0.5235988 - t));
        float arm = min(abs(q.y), min(abs(q.y - (q.x - 0.35)) + step(q.x, 0.35), abs(q.y - (q.x - 0.62)) + step(q.x, 0.62)) * 0.75);
        a = smoothstep(0.10, 0.02, arm) * smoothstep(1.0, 0.92, l);
    }
    else if (kind == 6) { // ball of plasma, param = place in its endless loop
        float l = length(uv), turn = param * 6.2831853;
        vec3 q = vec3(uv * 3.2, 0.0) + vec3(cos(turn), sin(turn), 0.6 * sin(turn * 2.0)) * 1.6;
        float n = grain(q + 2.0 * grain(q * 1.7)) * 0.65 + grain(q * 3.1) * 0.35;
        float vein = pow(1.0 - abs(2.0 * n - 1.0), 7.0);
        a = clamp((vein * 1.3 + 0.35 * n) * smoothstep(1.0, 0.45, l) + smoothstep(0.42, 0.0, l), 0.0, 1.0);
        c = mix(c, vec3(1.0), clamp(vein * 0.8 + smoothstep(0.40, 0.05, l), 0.0, 1.0));
    }
    fragColor = vec4(c, tint.a * a);
    if (fragColor.a < 0.004) discard;
}
