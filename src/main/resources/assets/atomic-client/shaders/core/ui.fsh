#version 330

#moj_import <atomic-client:safe.glsl>

// One shader for every interface element, so a whole screen stays one draw call.
uniform sampler2D Sampler0; // glyph distance fields
uniform sampler2D Sampler1; // blurred copy of the frame, quarter size
uniform sampler2D Sampler2; // image of this batch

in vec2 local;
in vec2 part;
in vec4 vertexColor;
flat in vec2 halfSize;
flat in vec2 param;
flat in int kind;

out vec4 fragColor;

float plate(vec2 p, vec2 b) {
    vec2 q = abs(p) - b;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0);
}

// r > 0: round corners. r < 0: corners cut in two square steps of -r, like a pixel drawing.
float box(vec2 p, vec2 b, float r) {
    if (r < 0.0) {
        r = min(-r, min(b.x, b.y) * 0.5);
        return min(plate(p, b - vec2(r)), min(plate(p, b - vec2(2.0 * r, 0.0)), plate(p, b - vec2(0.0, 2.0 * r))));
    }
    r = min(r, min(b.x, b.y));
    vec2 q = abs(p) - b + r;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

float hash(vec2 p) {
    return fract(52.9829189 * fract(dot(p, vec2(0.06711056, 0.00583715))));
}

void main() {
    vec4 col = vertexColor;
    if (kind == 4) { // text: param.x = weight, param.y = glow
        float d = texture(Sampler0, local).r;
        float w = max(fwidth(d) * 0.75, 0.004);
        float edge = 0.706 - param.x * 0.05;
        float a = smoothstep(edge - w, edge + w, d);
        if (param.y > 0.0) a = max(a, param.y * 0.55 * smoothstep(0.12, edge, d));
        fragColor = vec4(col.rgb, col.a * a);
        if (fragColor.a < 0.003) discard;
        return;
    }
    float aa = max(length(vec2(dFdx(local.x), dFdy(local.x))), 1e-4);
    float d = box(local, halfSize, param.x);
    float fill = 1.0 - smoothstep(-0.5 * aa, 0.5 * aa, d);
    if (kind == 1) { // ring, param.y = thickness
        float t = max(param.y, aa);
        fill *= smoothstep(-t - 0.5 * aa, -t + 0.5 * aa, d);
    } else if (kind == 2) { // glow or shadow, param.y = softness
        float g = clamp(1.0 - max(d, 0.0) / param.y, 0.0, 1.0);
        fill = g * g * g;
    } else if (kind == 3) { // frosted glass, param.y = fade, alpha = tint strength
        vec2 uv = gl_FragCoord.xy / (vec2(textureSize(Sampler1, 0)) * 4.0);
        float rim = clamp(1.0 + d / 7.0, 0.0, 1.0);
        vec2 n = normalize(local / halfSize + 1e-5);
        uv += vec2(-n.x, n.y) * rim * rim * rim * 0.012;
        vec3 back = texture(Sampler1, uv).rgb;
        float luma = dot(back, vec3(0.299, 0.587, 0.114));
        back = mix(vec3(luma), back, 1.25) * (1.0 - 0.45 * smoothstep(0.3, 0.95, luma));
        vec3 c = mix(back, col.rgb, col.a);
        float top = 0.5 - local.y / halfSize.y * 0.5;
        c += 0.035 * top;
        c += (hash(gl_FragCoord.xy) - 0.5) / 160.0;
        float line = smoothstep(-1.3 * aa - 0.5, -0.3 * aa, d);
        c += line * mix(vec3(0.10, 0.10, 0.20), vec3(0.42, 0.45, 0.62), top * top);
        fragColor = vec4(c, fill * param.y);
        if (fragColor.a < 0.003) discard;
        return;
    } else if (kind == 5) { // image with rounded corners
        vec4 t = texture(Sampler2, local / halfSize * 0.5 + 0.5);
        col *= t;
    } else if (kind == 6) { // part of an image
        col *= texture(Sampler2, part);
    }
    fragColor = vec4(col.rgb, col.a * fill);
    if (fragColor.a < 0.003) discard;
}
