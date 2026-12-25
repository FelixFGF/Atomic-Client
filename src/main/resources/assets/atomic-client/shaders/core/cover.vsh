#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
#moj_import <atomic-client:weather.glsl>

in vec3 Position;
in vec4 Color; // sky light, block light, shade, edge fade

out vec3 local;
out vec4 shade;

void main() {
    vec3 at = Position + vec3(Map.x, Map.y, Map.z);
    gl_Position = ProjMat * ModelViewMat * vec4(at, 1.0);
    local = Position + Map.xyz + Cam.xyz; // place in the world (mod 32), so the grain stays when the mesh is rebuilt
    float sky = Color.r * Color.r, block = Color.g * Color.g; // Look.z: daylight, at night the sky light is weak and blue
    vec3 light = max(sky * mix(vec3(0.27, 0.28, 0.5), vec3(1.0), Look.z), vec3(block));
    shade = vec4(Tint.rgb * (0.08 + 0.92 * light) * Color.b, Color.a * Look.y);
}
