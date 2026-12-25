#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

out vec3 ray;

// one triangle over the whole screen at the far plane, so terrain in front costs no sky pixels
void main() {
    vec2 p = vec2((gl_VertexID << 1) & 2, gl_VertexID & 2) * 2.0 - 1.0;
    gl_Position = vec4(p, 1.0, 1.0);
    // directions only: unprojecting the far plane loses all precision and makes the sky tremble while walking
    mat4 m = ProjMat * mat4(mat3(ModelViewMat));
    ray = inverse(mat3(m[0].xyw, m[1].xyw, m[2].xyw)) * vec3(p, 1.0);
}
