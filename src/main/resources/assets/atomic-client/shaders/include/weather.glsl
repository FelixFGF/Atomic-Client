#version 330

layout(std140) uniform FgfWeather {
    vec4 Cam;     // camera wrapped to the box in xyz, w = time
    vec4 Wind;    // x, z drift per second, fall speed, turbulence
    vec4 Look;    // size, alpha, light of the sky 0..1, radius
    vec4 Map;     // camera relative position of the map corner x, base y, z, w = map size
    vec4 Tint;
};
uniform sampler2D Heights; // per column: height above base, sky and block light, 0 none / 0.5 rain / 1 snow

float hashw(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}
vec4 column(vec2 rel) {
    ivec2 c = ivec2(floor(rel - Map.xz));
    if (c.x < 0 || c.y < 0 || c.x >= int(Map.w) || c.y >= int(Map.w)) return vec4(0.0);
    return texelFetch(Heights, c, 0);
}
float groundOf(vec4 col) { return Map.y + col.r * 255.0; }
float lightOf(vec4 col) {
    float l = max(col.g * Look.z, col.b);
    return 0.10 + 0.90 * l * l;
}
