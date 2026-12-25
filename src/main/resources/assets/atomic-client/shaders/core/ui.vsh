#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec2 UV0;       // shape: position relative to the centre, text: atlas uv
in ivec2 UV1;      // half size * 16
in ivec2 UV2;      // radius * 16, parameter * 16
in float LineWidth; // kind

out vec2 local;
out vec2 part;
out vec4 vertexColor;
flat out vec2 halfSize;
flat out vec2 param;
flat out int kind;

void main() {
    gl_Position = ProjMat * ModelViewMat * vec4(Position, 1.0);
    local = UV0;
    vertexColor = Color;
    halfSize = vec2(UV1) / 16.0;
    param = vec2(UV2) / 16.0;
    kind = int(LineWidth + 0.5);
    part = UV0;
    if (kind == 6) { // UV0 is a texture position, every quad has four vertices: top left, bottom left, bottom right, top right
        int corner = gl_VertexID & 3;
        local = vec2(corner < 2 ? -1.0 : 1.0, corner == 0 || corner == 3 ? -1.0 : 1.0) * halfSize;
    }
}
