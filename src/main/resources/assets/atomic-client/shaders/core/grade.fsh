#version 330

#moj_import <atomic-client:safe.glsl>

#moj_import <atomic-client:fgf.glsl>

uniform sampler2D Picture;
uniform sampler2D Before;
in vec2 uv;
out vec4 fragColor;

// Clock: saturation, contrast, edge darkness, share of the last picture. ColorA: tint and its strength.
void main() {
    ivec2 at = ivec2(gl_FragCoord.xy);
    vec3 c = texelFetch(Picture, at, 0).rgb;
    float l = dot(c, vec3(0.299, 0.587, 0.114));
    c = max(mix(vec3(l), c, Clock.x), 0.0);
    c = mix(c, c * ColorA.rgb * 1.15, ColorA.a);
    c = (c - 0.5) * Clock.y + 0.5;
    c = min(c, max(vec3(0.03), texelFetch(Picture, at, 0).rgb * 1.6)); // no hidden night vision
    vec2 p = uv * vec2(1.0 / View.x, 1.0);
    c *= 1.0 - Clock.z * smoothstep(0.5, 1.45, length(p));
    c = mix(c, texelFetch(Before, at, 0).rgb, Clock.w);
    fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
}
