#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;
in float LineWidth; // kind + parameter below 1

out vec2 uv;
out vec4 tint;
flat out int kind;
flat out float param;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    uv = UV0;
    tint = Color;
    kind = int(floor(LineWidth + 0.001));
    param = LineWidth - floor(LineWidth + 0.001);
}
