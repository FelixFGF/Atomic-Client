// What the surfaces of a car and the ground around it share: the light of two head lamps.
// from = middle between the lamps, to = where they shine, apart = half the way between them.
vec3 headlight(vec3 p, vec3 n, vec3 from, vec3 to, float apart, float power, float range, float wrap) {
    vec3 side_ = normalize(cross(to, vec3(0.0, 1.0, 0.0))), sum = vec3(0.0);
    vec3 up_ = cross(side_, to);
    for (int i = -1; i <= 1; i += 2) {
        vec3 d = p - (from + side_ * apart * float(i));
        float l = length(d), ahead = dot(d, to);
        if (ahead < 0.02 || l > range) continue;
        float u = dot(d, side_) / ahead, v = dot(d, up_) / ahead; // place on a wall one block away
        float edge = 0.030 + 0.045 * smoothstep(0.02, 0.28, u); // sharp upper edge, higher on the right side of the road
        float low = 1.0 - smoothstep(edge - 0.035, edge + 0.02, v);
        float wide = exp(-u * u * 2.6) * exp(-pow(max(-v - 0.04, 0.0) * 2.6, 2.0));
        float spot = exp(-(u * u * 26.0 + pow((v + 0.035) * 13.0, 2.0)));
        float spill = 0.030 * exp(-(u * u + v * v) * 1.4); // a little light everywhere, so that walls and faces are lit too
        float fall = smoothstep(range, range * 0.35, l) / (1.0 + l * l * 0.0016 + l * 0.030);
        float face = clamp(dot(n, -d / max(l, 0.001)) * (1.0 - wrap) + wrap, 0.0, 1.0);
        face = mix(face, sqrt(face), 0.80); // the road is hit at a very flat angle and still looks bright
        sum += vec3(0.93, 0.97, 1.0) * ((wide * 0.85 + spot * 1.9) * low + spill) * fall * face;
    }
    return sum * power;
}
