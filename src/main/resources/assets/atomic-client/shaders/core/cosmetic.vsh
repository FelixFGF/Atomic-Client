#version 330

#moj_import <minecraft:light.glsl>
#moj_import <minecraft:fog.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

// Three rows of the place, then light of blocks, light of the sky, colour of painted surfaces and whether it is set.
layout(std140) uniform FgfPlaces {
    vec4 Places[1024];
};

uniform sampler2D Sampler2;

in vec3 Position;
in vec4 Color;
in vec3 Normal;
in float LineWidth; // gloss, +2 painted, +4 light source

out float sphere;
out float cylinder;
out vec4 front;
out vec4 back;

// Reflection of a simple studio sky: bright band above the horizon, dark ground. The same as Model3d.shine.
vec3 shine(vec3 c, float gloss, vec3 p, vec3 n) {
    float len = length(p);
    if (len < 0.0001) return c;
    float vn = dot(p, n) / len, ry = p.y / len - 2.0 * vn * n.y;
    float env = ry < -0.05 ? 0.10 : ry < 0.25 ? 0.10 + (ry + 0.05) * 3.0 : 1.0 - 0.55 * min(1.0, (ry - 0.25) / 0.6);
    float edge = 1.0 - min(1.0, abs(vn)), f = gloss * (0.22 + 0.60 * edge * edge * edge), keep = 1.0 - 0.35 * gloss * edge;
    return min(vec3(1.0), c * keep + vec3(0.9216, 0.9412, 1.0) * env * f);
}

void main() {
    int i = gl_InstanceID * 4;
    vec4 a = Places[i], b = Places[i + 1], c = Places[i + 2], more = Places[i + 3], at = vec4(Position, 1.0);
    vec3 p = vec3(dot(a, at), dot(b, at), dot(c, at));
    int kind = int(LineWidth);
    float gloss = LineWidth - float(kind);
    // normals of stretched parts: rows of the inverse, turned over
    vec3 bc = cross(b.xyz, c.xyz);
    vec3 n = normalize(vec3(dot(bc, Normal), dot(cross(c.xyz, a.xyz), Normal), dot(cross(a.xyz, b.xyz), Normal)) * (dot(a.xyz, bc) < 0.0 ? -1.0 : 1.0));
    vec4 color = Color;
    if ((kind & 2) != 0 && more.w > 0.5) {
        int rgb = int(more.z + 0.5);
        color.rgb = vec3(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255) / 255.0;
    }
    if (gloss > 0.25) color.rgb = shine(color.rgb, gloss, p, n);
    if ((kind & 4) != 0) n = vec3(0.0, 1.0, 0.0); // light sources have no shaded side
    vec2 light = minecraft_compute_light(Light0_Direction, Light1_Direction, n);
    front = minecraft_mix_light_separate(light, color);
    back = minecraft_mix_light_separate(-light, color);
#ifndef EMISSIVE
    vec4 lamp = texelFetch(Sampler2, ivec2(more.xy + 0.5) / 16, 0);
    if ((kind & 4) == 0) { // light sources are as bright at night
        front *= lamp;
        back *= lamp;
    }
#endif
    sphere = fog_spherical_distance(p);
    cylinder = fog_cylindrical_distance(p);
    gl_Position = ProjMat * ModelViewMat * vec4(p, 1.0);
}
