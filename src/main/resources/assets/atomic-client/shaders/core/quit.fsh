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

// The picture breaks into the cells of the menu, they light up from below and fall into an atom that goes out.
vec4 implode(vec2 p, float t) {
    float aspect = View.x, n = 16.0;
    vec2 grid = vec2(n * aspect, n), at = (p - 0.5) * vec2(aspect, 1.0);
    float pull = smoothstep(0.22, 0.74, t), far = length(at);
    pull = pull * pull;
    // what lands here comes from farther out, and turns while it falls
    float s = 1.0 / max(1.0 - pull * 0.985, 0.015), turn = pull * 1.9 * exp(-far * 1.2);
    vec2 q = mat2(cos(turn), -sin(turn), sin(turn), cos(turn)) * at * s / vec2(aspect, 1.0) + 0.5;
    vec2 cell = floor(q * grid), f = fract(q * grid);
    float r = hash2(cell + 5.0), wait = 0.04 + 0.20 * r, lit = smoothstep(wait, wait + 0.10, t), gone = smoothstep(0.40 + 0.26 * r, 0.52 + 0.26 * r, t);
    float edge = min(min(f.x, 1.0 - f.x), min(f.y, 1.0 - f.y)), size = 0.5 * gone;
    float keep = step(size, edge + 0.001);
    vec3 c = pick(q) * mix(1.0, 0.35, lit) * keep;
    vec3 blue = vec3(0.0, 0.62, 1.0);
    c += blue * lit * keep * (0.75 * pow(1.0 - f.y, 3.0) + smoothstep(0.06, 0.0, edge) * 0.7) * (0.4 + 0.6 * r) * step(0.0, q.x) * step(q.x, 1.0) * step(0.0, q.y) * step(q.y, 1.0);
    // the atom: three paths, a core, one last flash
    float show = smoothstep(0.42, 0.66, t) * (1.0 - smoothstep(0.90, 0.99, t)), shrink = mix(1.0, 0.02, smoothstep(0.84, 0.98, t));
    vec2 a = at / shrink;
    float ring = 0.0;
    for (int i = 0; i < 3; i++) {
        float w = float(i) * 1.0472 + 0.5236 + t * 0.6;
        vec2 e = mat2(cos(w), -sin(w), sin(w), cos(w)) * a / vec2(0.17, 0.062);
        float d = abs(length(e) - 1.0) * 0.062;
        ring += 0.0016 / (d + 0.0010) * smoothstep(0.09, 0.0, d);
        float o = t * 17.0 + float(i) * 2.1;
        ring += 0.00010 / (dot(e - vec2(cos(o), sin(o)), e - vec2(cos(o), sin(o))) * 0.012 + 0.00003) * 0.35;
    }
    float core = 0.0011 / (dot(a, a) + 0.00028);
    c += (blue * ring + mix(blue, vec3(1.0), 0.65) * core) * show;
    float wave = abs(far - (t - 0.90) * 9.0);
    c += blue * smoothstep(0.05, 0.0, wave) * step(0.90, t) * (1.0 - smoothstep(0.90, 1.0, t));
    return vec4(c * (1.0 - smoothstep(0.97, 1.0, t)), 1.0);
}

void main() {
    vec2 p = uv * vec2(1.0 / View.x, 1.0) * 0.5 + 0.5;
    float t = Clock.x;
    if (t < 0.0) { // plain copy, Sun: visible share and flip
        vec2 q = (p - 0.5) * Sun.xy + 0.5;
        fragColor = vec4(pick(Sun.z > 0.5 ? vec2(q.x, 1.0 - q.y) : q), 1.0);
        return;
    }
    if (Moon.x > 0.5) {
        fragColor = implode(p, t);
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
