#version 330

#moj_import <atomic-client:safe.glsl>

#moj_import <atomic-client:fgf.glsl>

uniform sampler2D Frame;
in vec2 uv;
out vec4 fragColor;

vec3 pick(vec2 p) {
    if (p.x < 0.0 || p.y < 0.0 || p.x > 1.0 || p.y > 1.0) return vec3(0.0);
    return textureLod(Frame, p, 0.0).rgb;
}

void main() {
    vec2 p = uv * vec2(1.0 / View.x, 1.0) * 0.5 + 0.5;
    float t = Clock.x;
    if (t < 0.0) { // plain copy, Sun: visible share and flip
        vec2 q = (p - 0.5) * Sun.xy + 0.5;
        fragColor = vec4(pick(Sun.z > 0.5 ? vec2(q.x, 1.0 - q.y) : q), 1.0);
        return;
    }
    // the picture folds into a line and then into a point
    float fold = smoothstep(0.62, 0.86, t), dot_ = smoothstep(0.84, 0.99, t);
    vec2 c = p - 0.5;
    c.y /= max(0.004, 1.0 - fold * 0.996);
    c.x /= max(0.002, 1.0 - dot_);
    vec2 q = c + 0.5;
    float inside = step(abs(c.x), 0.5) * step(abs(c.y), 0.5);
    float g = smoothstep(0.0, 0.25, t), k = floor(t * 34.0);
    float row = floor(q.y * 26.0), jump = (hash2(vec2(row, k)) - 0.5) * step(0.72, hash2(vec2(row + 7.0, k))) * 0.22 * g;
    q.x += jump;
    // squares let go one after the other and fly away
    vec2 grid = vec2(80.0 * View.x, 80.0), cell = floor(q * grid);
    float r = hash2(cell), late = clamp((t - 0.22 - 0.30 * r) / 0.36, 0.0, 1.0);
    vec2 fly = (vec2(hash2(cell + 3.0), hash2(cell + 11.0)) - vec2(0.5, 0.35)) * late * late * 0.55;
    vec2 local = fract(q * grid) - 0.5;
    float shrink = 1.0 - late, keep = step(max(abs(local.x), abs(local.y)), 0.5 * shrink);
    vec2 s = late > 0.0 ? (cell + 0.5) / grid - fly : q;
    float split = 0.012 * g * (0.5 + hash1(k));
    vec3 col = vec3(pick(s + vec2(split, 0.0)).r, pick(s).g, pick(s - vec2(split, 0.0)).b) * keep;
    col *= 1.0 - 0.28 * g * step(0.5, fract(gl_FragCoord.y / 4.0));
    col += (hash2(gl_FragCoord.xy + k) - 0.5) * 0.12 * g * keep;
    float line = exp(-abs(p.y - 0.5) * 260.0) * step(abs(c.x), 0.5) * fold * (1.0 - dot_ * dot_);
    fragColor = vec4(col * inside * (1.0 - fold * 0.6) + vec3(0.80, 0.78, 1.0) * line, 1.0);
}
