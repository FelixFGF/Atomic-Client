#version 330

#moj_import <atomic-client:safe.glsl>
#moj_import <atomic-client:skymap.glsl>

// KIND 0: the sky of the game (gradient, sun, moon) below or instead of an own one. KIND 1: a softer copy of the map.

#if KIND == 0
#moj_import <atomic-client:fgf.glsl>
#else
uniform sampler2D Map;
#endif

in vec3 ray;

out vec4 fragColor;

void main() {
#if KIND == 0
    vec3 d = skyFromMap(ray.xy);
    vec3 c = mix(ColorB.rgb, ColorA.rgb, smoothstep(0.0, 0.45, d.y));
    c += vec3(1.0, 0.93, 0.70) * (step(0.9945, dot(d, Sun.xyz)) + 0.25 * pow(max(dot(d, Sun.xyz), 0.0), 40.0)) * smoothstep(-0.05, 0.05, Sun.y);
    c += vec3(0.75, 0.80, 0.90) * step(0.9975, dot(d, Moon.xyz));
    fragColor = vec4(min(c, vec3(1.0)), 1.0);
#else
    vec3 sum = texture(Map, ray.xy).rgb;
    float all = 1.0;
    for (int i = 1; i < 24; i++) {
        float r = sqrt(float(i) / 24.0), a = float(i) * 2.39996, w = 1.0 - 0.7 * r * r;
        sum += texture(Map, clamp(ray.xy + vec2(cos(a), sin(a)) * r * 0.055, 0.002, 0.998)).rgb * w;
        all += w;
    }
    fragColor = vec4(sum / all, 1.0);
#endif
}
