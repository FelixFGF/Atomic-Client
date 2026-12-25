#version 330

#moj_import <atomic-client:safe.glsl>

#moj_import <atomic-client:fgf.glsl>

uniform sampler2D Picture;
in vec2 uv;
out vec4 fragColor;

// Every wave: x, y in screen halves, age 0..1, strength. Clock: ring width, colour split, shine, unused. Music: colour.
void wave(vec4 w, float size, inout vec2 shift, inout float shine) {
    if (w.w <= 0.0) return;
    vec2 d = uv - vec2(w.x * View.x, w.y);
    float l = length(d), e = 1.0 - (1.0 - w.z) * (1.0 - w.z), r = e * size, wide = Clock.x * (0.4 + 0.6 * e);
    float k = (l - r) / wide;
    float ring = exp(-k * k) * (1.0 - w.z) * w.w;
    float second = exp(-pow((l - r * 0.62) / (wide * 0.6), 2.0)) * (1.0 - w.z) * w.w * 0.45;
    shift += d / max(l, 0.001) * (ring * sin(k * 2.2 + 0.9) + second * 0.6) * 0.075;
    shine += ring * smoothstep(0.1, 0.9, k * 0.5 + 0.5) + second * 0.5;
}

void main() {
    vec2 shift = vec2(0.0);
    float shine = 0.0;
    wave(ColorA, Sun.w, shift, shine);
    wave(ColorB, Sun.w, shift, shine);
    wave(ColorC, Sun.w, shift, shine);
    wave(Moon, Sun.w, shift, shine);
    wave(Show, Sun.w, shift, shine);
    vec2 at = gl_FragCoord.xy / vec2(textureSize(Picture, 0)), s = shift / vec2(View.x, 1.0) * 0.5;
    if (dot(shift, shift) < 1e-8 && shine < 0.002) discard;
    vec3 c = vec3(texture(Picture, at - s * (1.0 + Clock.y)).r, texture(Picture, at - s).g, texture(Picture, at - s * (1.0 - Clock.y)).b);
    fragColor = vec4(c + Music.rgb * shine * Clock.z, 1.0);
}
