#version 330

#moj_import <atomic-client:safe.glsl>

#moj_import <atomic-client:fgf.glsl>

out vec3 ray;
out vec2 uv;

void main() {
    vec2 p = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2) * 2.0 - 1.0;
    gl_Position = vec4(p, 0.0, 1.0);
    uv = p * vec2(View.x, View.w < 0.0 ? -1.0 : 1.0);
    float a = View.z;
    vec3 d = vec3(uv * View.y, -1.0);
    ray = vec3(d.x, d.y * cos(a) - d.z * sin(a), d.y * sin(a) + d.z * cos(a));
}
