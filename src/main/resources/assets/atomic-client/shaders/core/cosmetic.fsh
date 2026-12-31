#version 330

#moj_import <minecraft:fog.glsl>

in float sphere;
in float cylinder;
in vec4 front;
in vec4 back;

out vec4 fragColor;

void main() {
    fragColor = apply_fog(gl_FrontFacing ? front : back, sphere, cylinder, FogEnvironmentalStart, FogEnvironmentalEnd, FogRenderDistanceStart, FogRenderDistanceEnd, FogColor);
}
