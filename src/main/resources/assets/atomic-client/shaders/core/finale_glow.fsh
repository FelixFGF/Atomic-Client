#version 330

#moj_import <atomic-client:fgf.glsl>

uniform sampler2D Picture;
in vec2 uv;
out vec4 fragColor;

// Clock: step x (blur direction), step y, 1 = first step that keeps only light.
void main() {
    vec2 at = gl_FragCoord.xy / View.zw;
    vec2 d = Clock.xy;
    if (Clock.z > 0.5) {
        vec3 c = vec3(0.0);
        for (int i = 0; i < 4; i++) c += texture(Picture, at + d * (vec2(i & 1, i >> 1) - 0.5) * 2.0).rgb * 0.25;
        float top = max(c.r, max(c.g, c.b)), low = min(c.r, min(c.g, c.b));
        // coloured light counts earlier than grey daylight
        float keep = smoothstep(0.30, 0.85, top) * mix(0.35, 1.0, smoothstep(0.08, 0.40, top - low + max(top - 0.85, 0.0) * 3.0));
        fragColor = vec4(c * keep, 1.0);
        return;
    }
    vec3 c = texture(Picture, at).rgb * 0.1964826;
    c += (texture(Picture, at + d * 1.4117647).rgb + texture(Picture, at - d * 1.4117647).rgb) * 0.2969069;
    c += (texture(Picture, at + d * 3.2941176).rgb + texture(Picture, at - d * 3.2941176).rgb) * 0.0944704;
    c += (texture(Picture, at + d * 5.1764706).rgb + texture(Picture, at - d * 5.1764706).rgb) * 0.0103814;
    fragColor = vec4(c, 1.0);
}
