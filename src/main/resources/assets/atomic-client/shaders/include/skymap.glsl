// The upper half of the sky on a square picture: the middle is straight up, the border is the horizon.
vec2 skyToMap(vec3 d) {
    vec2 p = d.xz / (abs(d.x) + max(d.y, 0.0) + abs(d.z));
    return vec2(p.x + p.y, p.x - p.y) * 0.5 + 0.5;
}
vec3 skyFromMap(vec2 uv) {
    vec2 e = uv * 2.0 - 1.0, p = vec2(e.x + e.y, e.x - e.y) * 0.5;
    vec3 d = vec3(p.x, 1.0 - abs(p.x) - abs(p.y), p.y);
    return d / max(length(d), 1e-6);
}
