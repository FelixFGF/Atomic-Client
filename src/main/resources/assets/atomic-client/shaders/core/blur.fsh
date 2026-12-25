#version 330

uniform sampler2D InSampler;

in vec2 texCoord;

out vec4 fragColor;

// Dual filter blur, one step. SPREAD in source texels.
void main() {
    vec2 px = SPREAD / vec2(textureSize(InSampler, 0));
    vec3 c = texture(InSampler, texCoord).rgb * 4.0;
    c += texture(InSampler, texCoord + px * vec2(-1.0, -1.0)).rgb;
    c += texture(InSampler, texCoord + px * vec2(1.0, -1.0)).rgb;
    c += texture(InSampler, texCoord + px * vec2(-1.0, 1.0)).rgb;
    c += texture(InSampler, texCoord + px * vec2(1.0, 1.0)).rgb;
    c += texture(InSampler, texCoord + px * vec2(-1.6, 0.0)).rgb * 2.0;
    c += texture(InSampler, texCoord + px * vec2(1.6, 0.0)).rgb * 2.0;
    c += texture(InSampler, texCoord + px * vec2(0.0, -1.6)).rgb * 2.0;
    c += texture(InSampler, texCoord + px * vec2(0.0, 1.6)).rgb * 2.0;
    fragColor = vec4(c / 16.0, 1.0);
}
