#version 330

#moj_import <atomic-client:safe.glsl>

// Coloured mist over the finished world. Hides things, never shows anything that was hidden.

layout(std140) uniform FgfMist {
    mat4 ToWorld;    // clip -> camera relative world
    vec4 Cam;        // camera position (wrapped), w = time
    vec4 Near;       // colour near the ground, w = density
    vec4 Far;        // colour far away and high up, w = strength on the sky
    vec4 Shape;      // start distance, height of the mist above the camera foot, movement 0..1, camera height above sea level
};
uniform sampler2D Depth;

out vec4 fragColor;

float hash(vec3 p) {
    p = fract(p * vec3(0.1031, 0.1030, 0.0973));
    p += dot(p, p.yxz + 33.33);
    return fract((p.x + p.y) * p.z);
}

float noise(vec3 p) {
    vec3 i = floor(p), f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = mix(mix(hash(i), hash(i + vec3(1, 0, 0)), f.x), mix(hash(i + vec3(0, 1, 0)), hash(i + vec3(1, 1, 0)), f.x), f.y);
    float b = mix(mix(hash(i + vec3(0, 0, 1)), hash(i + vec3(1, 0, 1)), f.x), mix(hash(i + vec3(0, 1, 1)), hash(i + vec3(1, 1, 1)), f.x), f.y);
    return mix(a, b, f.z);
}

void main() {
    vec2 size = vec2(textureSize(Depth, 0));
    ivec2 px = ivec2(gl_FragCoord.xy);
    float raw = texelFetch(Depth, px, 0).r;
    bool sky = raw >= 0.99999;
    vec4 q = ToWorld * vec4(vec3(gl_FragCoord.xy / size, min(raw, 0.9999)) * 2.0 - 1.0, 1.0);
    vec3 p = q.xyz / q.w;
    float far = length(p);
    vec3 dir = p / max(far, 0.001);
    float dist = sky ? 400.0 : far;
    // amount along the way through a layer that gets thinner with height
    float thin = 1.0 / max(4.0, Shape.y), up = dir.y * thin, way = max(0.0, dist - Shape.x);
    float layer = exp(-clamp(Shape.w * thin, -4.0, 8.0)) * (abs(up) < 0.0005 ? way : (1.0 - exp(-clamp(up * way, -12.0, 12.0))) / up);
    float amount = 1.0 - exp(-max(0.0, layer) * Near.w);
    if (Shape.z > 0.0) {
        vec3 at = Cam.xyz + dir * min(dist, 26.0);
        vec3 w = vec3(Cam.w * 0.35, 0.0, Cam.w * 0.22);
        float n = noise(at * 0.09 + w) * 0.65 + noise(at * 0.23 - w * 1.4) * 0.35;
        amount *= mix(1.0, 0.55 + 0.9 * n, Shape.z);
    }
    if (sky) amount *= Far.w;
    amount = clamp(amount, 0.0, 1.0);
    vec3 c = mix(Near.rgb, Far.rgb, clamp(smoothstep(-0.05, 0.55, dir.y) * 0.7 + smoothstep(20.0, 160.0, dist) * 0.3, 0.0, 1.0));
    c += (hash(vec3(gl_FragCoord.xy, 1.0)) - 0.5) / 255.0; // no steps in soft gradients
    fragColor = vec4(c, amount);
}
