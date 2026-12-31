#version 330

#moj_import <atomic-client:safe.glsl>

// A bank of haze over the finished world: bright and deep on the horizon, thin above, clear around the player, with drifting clouds in it.
// Hides things, never shows anything that was hidden.

layout(std140) uniform FgfMist {
    mat4 ToWorld;    // clip -> camera relative world
    vec4 Cam;        // camera position (wrapped), w = time
    vec4 Near;       // colour on the horizon, w = density
    vec4 Far;        // colour far away and high up, w = strength on the sky
    vec4 Shape;      // start distance, height of the bank, clouds in it 0..1, camera height above the ground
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
    float way = max(0.0, dist - Shape.x), thin = 1.0 / Shape.y, up = dir.y * thin;
    // how much of a bank that gets thinner with height lies between the start and the thing behind it
    float foot = max(Shape.w + dir.y * Shape.x, 0.0) * thin; // height where the way through the bank begins
    float layer = exp(-foot) * (abs(up * way) < 0.001 ? way : (1.0 - exp(-clamp(up * way, -12.0, 12.0))) / up);
    float light = 0.5;
    if (layer * 1.8 * Near.w < 0.004) discard; // close to the player there is none
    if (Shape.z > 0.0) {
        // drifting clouds: some places along the way, the near ones move faster past the eye than the far ones
        float jitter = fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(0.06711056, 0.00583715)))), last = min(way, 130.0), sum = 0.0, all = 0.0;
        vec3 wind = vec3(Cam.w * 0.055, Cam.w * 0.008, Cam.w * 0.035);
        for (int i = 0; i < 4; i++) {
            float k = (float(i) + 0.5 + (jitter - 0.5) * 0.35) / 4.0, s = Shape.x + last * k * k;
            vec3 at = dir * s;
            float w = exp(-max(Shape.w + at.y, 0.0) * thin) * k + 1e-4;
            at = (at + Cam.xyz) * vec3(0.045, 0.16, 0.045) + wind; // flat and wide, so they lie as streaks on the horizon
            float n = noise(at);
            if (i == 1 || i == 2) n = n * 0.60 + noise(at * 2.7 - wind * 1.6) * 0.40; // fine wisps only where the eye can tell them apart
            sum += n * w;
            all += w;
        }
        light = smoothstep(0.24, 0.76, sum / all);
        layer *= mix(1.0, 0.30 + 1.5 * light, Shape.z);
    }
    float amount = 1.0 - exp(-max(0.0, layer) * Near.w);
    if (sky) amount *= Far.w;
    // the bank glows where it is deepest, on the horizon, and gets dark towards the feet and the zenith
    float band = exp(-abs(dir.y) * (dir.y > 0.0 ? 6.5 : 4.0)) * smoothstep(2.0, 30.0, dist);
    vec3 c = mix(Far.rgb, Near.rgb, clamp(band * (0.80 + 0.45 * light * Shape.z), 0.0, 1.0));
    c += (hash(vec3(gl_FragCoord.xy, 1.0)) - 0.5) / 255.0; // no steps in soft gradients
    fragColor = vec4(c, clamp(amount, 0.0, 1.0));
}
