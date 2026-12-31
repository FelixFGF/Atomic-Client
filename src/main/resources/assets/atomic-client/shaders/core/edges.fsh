#version 330

#moj_import <atomic-client:safe.glsl>

// Soft light on the edges of blocks. Works only on what is already visible in the picture.

layout(std140) uniform FgfEdges {
    mat4 ToWorld;    // clip -> camera relative world
    vec4 Cam;        // camera position inside its block, w = distance
    vec4 Look;       // strength, width in pixels, 1 = also lines between flat neighbours, their strength
    vec4 Tint;
    vec4 Car[4];     // middle of the nearest cars, w = yaw: their panels are no blocks
};
uniform sampler2D Depth;

out vec4 fragColor;

vec3 world(vec2 at, vec2 size) {
    ivec2 px = clamp(ivec2(at), ivec2(0), ivec2(size) - 1);
    vec4 p = ToWorld * vec4(vec3((vec2(px) + 0.5) / size, texelFetch(Depth, px, 0).r) * 2.0 - 1.0, 1.0);
    return p.xyz / p.w;
}

void main() {
    vec2 size = vec2(textureSize(Depth, 0)), at = gl_FragCoord.xy;
    if (texelFetch(Depth, ivec2(at), 0).r >= 0.99999) discard;
    vec3 p = world(at, size);
    float dist = length(p), fade = 1.0 - smoothstep(Cam.w * 0.5, Cam.w, dist);
    if (fade <= 0.0) discard;
    for (int i = 0; i < 4; i++) {
        vec3 d = p - Car[i].xyz;
        float s = sin(Car[i].w), c = cos(Car[i].w);
        if (d.y > 0.04 && d.y < 1.6 && abs(c * d.x + s * d.z) < 1.15 && abs(c * d.z - s * d.x) < 2.7) discard;
    }
    vec3 r = world(at + vec2(1, 0), size) - p, l = p - world(at - vec2(1, 0), size), u = world(at + vec2(0, 1), size) - p, b = p - world(at - vec2(0, 1), size);
    vec3 n = normalize(cross(dot(r, r) < dot(l, l) ? r : l, dot(u, u) < dot(b, b) ? u : b));
    if (dot(n, p) > 0.0) n = -n;
    // faces of whole blocks lie on the grid and point along one axis, plants and players do not
    vec3 a = abs(n), g = p + Cam.xyz, off = abs(fract(g + 0.5) - 0.5);
    vec3 axis = a.x > a.y && a.x > a.z ? vec3(1, 0, 0) : a.y > a.z ? vec3(0, 1, 0) : vec3(0, 0, 1);
    float slack = 0.012 + dist * 0.0012;
    if (dot(a, axis) < 0.985) discard;
    // outer edge: the picture falls away behind the face within a few pixels
    float edge = 0.0, gap = 0.02 + dist * 0.004;
    for (int i = 0; i < 4; i++) {
        vec2 dir = i == 0 ? vec2(1, 0) : i == 1 ? vec2(-1, 0) : i == 2 ? vec2(0, 1) : vec2(0, -1);
        vec3 q = world(at + dir * Look.y, size) - p;
        edge = max(edge, smoothstep(gap, gap * 2.0, -dot(n, q)));
    }
    float light = edge * Look.x;
    if (Look.z > 0.5 && dot(off, axis) < slack) {
        vec3 t = off + axis; // distance to the next grid line in the face
        float line = min(t.x, min(t.y, t.z)), wide = max(0.016 * Look.y, dist * 0.0009 * Look.y);
        light = max(light, (1.0 - smoothstep(wide * 0.4, wide, line)) * Look.w * clamp(1.2 - dist / 40.0, 0.0, 1.0));
    }
    if (light <= 0.003) discard;
    fragColor = vec4(Tint.rgb, light * fade);
}
