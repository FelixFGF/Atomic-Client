layout(std140) uniform FgfCar {
    mat4 ToScreen; // camera relative world -> clip
    mat4 ToMirror; // camera relative world -> clip of the picture behind the car
    vec4 Light;    // block light, sky light, day, wetness
    vec4 Sun;      // direction, strength
    vec4 SkyColor; // w = time
    vec4 Horizon;  // w = rain falling
    vec4 Floor;    // colour of the ground, w = mirrored picture there
    vec4 Lamps;    // head, brake, left, right
    vec4 More;     // reverse, engine on (screens, day light), camera inside, how much the rear picture is worth
    vec4 Gauge;    // rpm, redline, speed as shown, gear
    vec4 Dents;    // damage: front, rear, left, right
    vec4 Work;     // 1 = nothing above this height, 2 = light across the car at this depth; its strength, time
    vec4 Wiper[6]; // two times: pivot + phase, way to the tip + angle, axis + 1 when it moves
    vec4 BeamAt[4];// lamps of cars near by, w = power
    vec4 BeamTo[4];// where they shine, w = half the way between them
};

float lump(vec3 p) {
    return sin(p.x * 7.1 + sin(p.y * 5.3)) * sin(p.y * 8.3 + sin(p.z * 6.1) * 1.3) * sin(p.z * 6.7 + sin(p.x * 4.7));
}

/** How far a crash has pushed this place in, in the closed car. */
vec3 dent(vec3 p) {
    // skin and lining behind each other move together, or one shows through the other
    float ends = 0.80 + 0.45 * lump(vec3(p.xy, 0.7) * 1.3), sides = 0.80 + 0.45 * lump(vec3(0.7, p.yz) * 1.3);
    float body = smoothstep(0.12, 0.35, p.y) * (1.0 - smoothstep(0.95, 1.15, p.y));
    float f = smoothstep(0.9, 2.3, -p.z) * Dents.x, b = smoothstep(1.1, 2.4, p.z) * Dents.y;
    float l = smoothstep(0.45, 0.78, -p.x) * Dents.z, r = smoothstep(0.45, 0.78, p.x) * Dents.w;
    return vec3((r - l) * 0.11 * sides, (f + b) * 0.03 * ends, (b - f) * 0.24 * ends) * body;
}
