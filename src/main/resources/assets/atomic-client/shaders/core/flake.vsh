#version 330

#moj_import <atomic-client:safe.glsl>

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
#moj_import <atomic-client:weather.glsl>

in vec3 Position; // random seed of the drop, its place in the box

out vec2 corner;
out vec4 tint;
flat out float ring; // thickness of the ring, 0 = a droplet that jumps up

// KIND 0 snow flake, 1 rain drop, 2 its landing: the same drop with the same seed, so every splash is where and when a drop
// comes down. Copy 0 is the ring, the others are droplets. All motion happens here, the CPU only sends the time.
void main() {
    vec2 c = vec2(gl_VertexID & 2, (gl_VertexID + 1) & 2) - 1.0;
    float r = hashw(Position * 917.0), t = Cam.w, R = Look.w, box = 2.0 * R;
    float fall = Wind.z * (0.75 + 0.5 * r), a = 1.0;
    vec2 drift = Wind.xy * (0.7 + 0.6 * r);
    vec3 p = Position * box + vec3(drift.x, -fall, drift.y) * t;
    corner = c;
    ring = 0.0;
#if KIND == 0
    p.xz += Wind.w * vec2(sin(t * (0.8 + r) + r * 40.0) + 0.5 * sin(t * 2.3 + r * 90.0), cos(t * (0.7 + 0.8 * r) + r * 60.0));
#endif
    vec3 center = mod(p - Cam.xyz, box) - R, at;
    vec4 col = column(center.xz);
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
    at = center + right * q.x + up * q.y;
#elif KIND == 1
    float size = 2.0 * Look.x * (0.7 + 0.6 * r); // center is the tip, the drop goes into the ground with its whole length
    vec3 along = normalize(vec3(-drift.x, fall, -drift.y)), side = normalize(cross(along, center + vec3(0.001)));
    if (below > size * along.y || col.a < 0.25 || col.a > 0.75) a = 0.0;
    at = center + along * (c.y * 0.5 + 0.5) * size + side * c.x * max(0.011, length(center) * 0.0011);
    at.y = max(at.y, groundOf(col));
#else
    float age = mod(below, box) / fall; // also when the drop itself has begun again at the top of the box
    vec2 land = center.xz - drift * age; // the wind carried it on since
    col = column(land);
    age = mod(groundOf(col) - center.y, box) / fall;
    center = vec3(center.x - drift.x * age, groundOf(col), center.z - drift.y * age);
    if (col.a < 0.25 || col.a > 0.75) a = 0.0;
    if (gl_InstanceID == 0) {
        float k = age / 0.6, s = (0.10 + 0.45 * fract(r * 17.0)) * (0.15 + 0.85 * (1.0 - (1.0 - k) * (1.0 - k)));
        if (k > 1.0 || fract(r * 53.0) > 0.35) a = 0.0;
        a *= (1.0 - k) * 0.8;
        ring = mix(0.30, 0.08, clamp(k, 0.0, 1.0));
        center.y += 0.015;
        at = center + vec3(c.x * s, 0.0, c.y * s);
    } else {
        float n = float(gl_InstanceID), k = hashw(Position * 311.0 + n * 7.7), m = hashw(Position * 523.0 + n * 3.1), way = (n + k) * 0.8976;
        vec3 speed = vec3(cos(way) * (0.35 + 0.9 * m), 1.3 + 1.9 * k * k, sin(way) * (0.35 + 0.9 * m)); // up, and back down again
        center += speed * age - vec3(0.0, 4.9 * age * age, 0.0);
        speed.y -= 9.8 * age;
        if (center.y < groundOf(col)) a = 0.0;
        float size = max(0.005 + 0.009 * m, length(center) * 0.0009), fast = length(speed);
        vec3 along = speed / fast, side = normalize(cross(along, center + vec3(0.001)));
        at = center + along * c.y * size * (1.0 + 0.45 * fast) + side * c.x * size;
    }
#endif
    // nothing fades on its way down, only far away and right in front of the eyes
    a *= smoothstep(R, R * 0.62, length(center.xz)) * smoothstep(R, R * 0.85, abs(center.y)) * smoothstep(0.35, 1.2, length(center));
    tint = vec4(Tint.rgb * lightOf(col), Tint.a * Look.y * a);
    gl_Position = a <= 0.0 ? vec4(2.0, 2.0, 2.0, 1.0) : ProjMat * ModelViewMat * vec4(at, 1.0);
}
