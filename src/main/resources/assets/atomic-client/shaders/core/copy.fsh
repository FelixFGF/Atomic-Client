#version 330

#moj_import <atomic-client:safe.glsl>

#moj_import <atomic-client:fgf.glsl>

uniform sampler2D Picture;
out vec4 fragColor;

// Smaller copy of the picture. Sun.xy: size of the target.
void main() {
    fragColor = vec4(texture(Picture, gl_FragCoord.xy / Sun.xy).rgb, 1.0);
}
