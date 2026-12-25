#version 330

#moj_import <atomic-client:safe.glsl>

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
#moj_import <atomic-client:weather.glsl>

in vec3 Position; // random seed of the drop, its place in the box

out vec2 corner;
out vec4 tint;

// KIND 0 snow flake, 1 rain streak, 2 splash ring. All motion happens here, the CPU only sends the time.
void main() {
    vec2 c = vec2(gl_VertexID & 2, (gl_VertexID + 1) & 2) - 1.0;
    float r = hashw(Position * 917.0), t = Cam.w, R = Look.w, box = 2.0 * R;
    vec3 p = Position * box;
    vec3 center;
    vec4 col;
    float a = 1.0;
    corner = c;
#if KIND == 2
    float slot = t * (1.1 + r) + r * 37.0, n = floor(slot), age = fract(slot);
    vec2 h = vec2(hashw(vec3(Position.xy * 511.0, n)), hashw(vec3(Position.yz * 733.0, n + 3.0))) * box;
    vec2 rel = mod(h - Cam.xz, box) - R;
    col = column(rel);
    center = vec3(rel.x, groundOf(col) + 0.02, rel.y);
    float s = Look.x * (0.25 + 1.0 * age);
    vec3 at = center + vec3(c.x * s, 0.0, c.y * s);
    a = 1.0 - age;
    if (col.a < 0.25 || col.a > 0.75) a = 0.0;
#else
    float fall = Wind.z * (0.75 + 0.5 * r);
    p.y -= t * fall;
    p.xz += Wind.xy * t * (0.7 + 0.6 * r);
#if KIND == 0
    p.xz += Wind.w * vec2(sin(t * (0.8 + r) + r * 40.0) + 0.5 * sin(t * 2.3 + r * 90.0), cos(t * (0.7 + 0.8 * r) + r * 60.0));
#endif
    center = mod(p - Cam.xyz, box) - R;
    col = column(center.xz);
    float below = groundOf(col) - center.y;
#if KIND == 0
    if (col.a < 0.75) a = 0.0;
    if (below > 0.0) { // rests on the ground for a moment, then melts
        a *= 1.0 - below / 0.9;
        center.y = groundOf(col) + 0.03;
    }
    float size = Look.x * (0.55 + 0.9 * r);
    float spin = t * (r - 0.5) * 3.0 + r * 20.0;
    vec2 q = mat2(cos(spin), sin(spin), -sin(spin), cos(spin)) * c * size;
    vec3 right = vec3(ModelViewMat[0][0], ModelViewMat[1][0], ModelViewMat[2][0]), up = vec3(ModelViewMat[0][1], ModelViewMat[1][1], ModelViewMat[2][1]);
    vec3 at = center + right * q.x + up * q.y;
#else
    if (below > 0.0 || col.a < 0.25 || col.a > 0.75) a = 0.0;
    vec3 along = normalize(vec3(-Wind.x, fall, -Wind.y));
    vec3 side = normalize(cross(along, center + vec3(0.001)));
    vec3 at = center + along * (c.y * Look.x * (0.7 + 0.6 * r)) + side * c.x * 0.012;
#endif
#endif
    float dist = length(center);
    a *= smoothstep(R, R * 0.62, dist) * smoothstep(0.35, 1.2, dist);
    tint = vec4(Tint.rgb * lightOf(col), Tint.a * Look.y * a);
    gl_Position = a <= 0.0 ? vec4(2.0, 2.0, 2.0, 1.0) : ProjMat * ModelViewMat * vec4(at, 1.0);
}
