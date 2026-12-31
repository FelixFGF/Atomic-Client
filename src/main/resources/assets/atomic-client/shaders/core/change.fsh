#version 330

#moj_import <atomic-client:safe.glsl>

#moj_import <atomic-client:fgf.glsl>

uniform sampler2D Frame;
in vec2 uv;
out vec4 fragColor;

// Clock.x = progress. Sun.y = how the old picture goes: 0 dissolves, 1 cells from the mouse, 2 melts, 3 shock ring, 4 blinds. Sun.zw = the mouse, 0..1.
void main() {
    vec2 p = uv * vec2(1.0 / View.x, 1.0) * 0.5 + 0.5;
    float t = Clock.x, kind = Sun.y, glint = 0.0, a = 1.0 - smoothstep(0.0, 1.0, t);
    vec2 q = p, m = Sun.zw, d = (p - m) * vec2(View.x, 1.0);
    float r = length(d), reach = t * (View.x + 1.3);
    if (kind > 4.5) a = Clock.y; // 5: the held scene fades out over the world
    else if (kind > 0.5 && kind < 1.5) { // the new picture breaks through in cells, nearest to the mouse first
        vec2 g = vec2(30.0 * View.x, 30.0), c = floor(p * g);
        float edge = r - reach + (hash2(c) - 0.5) * 0.5, shrink = smoothstep(0.0, 0.18, edge);
        vec2 local = abs(fract(p * g) - 0.5);
        a = step(max(local.x, local.y), 0.5 * shrink + 0.001) * step(0.0, edge);
        glint = exp(-abs(edge) * 14.0) * 0.5;
    } else if (kind < 2.5 && kind > 1.5) { // the old picture runs down like wax
        float n = fgfNoise2(vec2(p.x * 7.0, 3.0)) + 0.5 * fgfNoise2(vec2(p.x * 19.0, 9.0));
        q.y += t * t * (0.35 + n) * 1.6;
        a = (1.0 - smoothstep(0.6, 1.0, t)) * step(q.y, 1.0);
        glint = exp(-abs(q.y - 1.0 + t * 0.2) * 20.0) * 0.0;
    } else if (kind < 3.5 && kind > 2.5) { // a ring runs out from the mouse and clears the old picture
        float w = r - reach * 0.85;
        q += normalize(d + 1e-5) / vec2(View.x, 1.0) * 0.05 * exp(-pow(w * 8.0, 2.0));
        a = smoothstep(-0.03, 0.03, w);
        glint = exp(-pow(w * 24.0, 2.0)) * 0.8;
    } else if (kind > 3.5 && kind < 4.5) { // blinds turn away from the mouse side
        float s = fract(p.x * 16.0), way = p.x < m.x ? 1.0 - p.x / max(m.x, 0.01) : (p.x - m.x) / max(1.0 - m.x, 0.01);
        float open = clamp(t * 1.5 - way * 0.5, 0.0, 1.0);
        a = step(open, s) * step(open, 0.999);
        q.x += (s - 0.5) * open * 0.02;
        glint = exp(-abs(s - open) * 20.0) * 0.4 * step(open, 0.999) * step(0.001, open);
    }
    vec2 edge = smoothstep(vec2(0.0), vec2(0.004), q) * smoothstep(vec2(0.0), vec2(0.004), 1.0 - q);
    vec3 col = textureLod(Frame, q, 0.0).rgb + vec3(0.75, 0.93, 1.0) * glint;
    fragColor = vec4(col, clamp(a, 0.0, 1.0) * edge.x * edge.y);
}
