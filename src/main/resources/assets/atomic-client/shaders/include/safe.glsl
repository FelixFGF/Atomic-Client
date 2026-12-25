// smoothstep with swapped edges and pow of a negative number are undefined in GLSL. Some drivers still give the
// expected value, others give black. These versions give the same value everywhere.
float safeStep(float a, float b, float x) { float d = b - a; float t = clamp((x - a) / (abs(d) < 1e-7 ? 1e-7 : d), 0.0, 1.0); return t * t * (3.0 - 2.0 * t); }
vec2 safeStep(float a, float b, vec2 x) { return vec2(safeStep(a, b, x.x), safeStep(a, b, x.y)); }
vec3 safeStep(float a, float b, vec3 x) { return vec3(safeStep(a, b, x.x), safeStep(a, b, x.y), safeStep(a, b, x.z)); }
vec2 safeStep(vec2 a, vec2 b, vec2 x) { return vec2(safeStep(a.x, b.x, x.x), safeStep(a.y, b.y, x.y)); }
vec3 safeStep(vec3 a, vec3 b, vec3 x) { return vec3(safeStep(a.x, b.x, x.x), safeStep(a.y, b.y, x.y), safeStep(a.z, b.z, x.z)); }
float safePow(float a, float b) { return pow(max(abs(a), 1e-8), b); }
vec2 safePow(vec2 a, vec2 b) { return pow(max(abs(a), vec2(1e-8)), b); }
vec3 safePow(vec3 a, vec3 b) { return pow(max(abs(a), vec3(1e-8)), b); }
vec2 safeUnit(vec2 a) { return a / max(length(a), 1e-8); }
vec3 safeUnit(vec3 a) { return a / max(length(a), 1e-8); }
#define smoothstep(a, b, x) safeStep(a, b, x)
#define pow(a, b) safePow(a, b)
#define normalize(a) safeUnit(a)
