#version 330

#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>
#moj_import <atomic-client:car_block.glsl>

in vec3 Position;
in vec4 Color;     // a = baked shade
in vec3 Normal;
in float LineWidth; // material, + 64 = under the roof_

out vec3 at;     // camera relative world
out vec3 normal_;
out vec3 local_; // in the closed car: x right, y up, z back
out vec4 tint;
flat out int kind_;
flat out float roof_; // 1 = the rain never gets there

void main() {
    roof_ = step(63.5, LineWidth);
    kind_ = int(LineWidth - 64.0 * roof_ + 0.5);
    local_ = Position + ModelOffset;
    vec3 p = Position;
    p -= dent(local_) * ColorModulator.x; // 0 for wheels
    vec4 w = TextureMat * vec4(p, 1.0);
    at = w.xyz;
    normal_ = mat3(TextureMat) * Normal;
    tint = Color;
    gl_Position = ProjMat * ModelViewMat * w;
}
