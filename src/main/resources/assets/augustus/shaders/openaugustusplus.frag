#ifdef GL_ES
precision highp float;
#endif

uniform float time;
uniform vec2 resolution;

float hash(vec2 p) {
    p = fract(p * vec2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float noise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    vec2 u = f * f * (3.0 - 2.0 * f);
    float a = hash(i);
    float b = hash(i + vec2(1.0, 0.0));
    float c = hash(i + vec2(0.0, 1.0));
    float d = hash(i + vec2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 5; i++) {
        v += a * noise(p);
        p = p * 2.03 + vec2(17.1, 9.2);
        a *= 0.5;
    }
    return v;
}

float ridge(vec2 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 5; i++) {
        float n = 1.0 - abs(noise(p) * 2.0 - 1.0);
        v += a * n * n;
        p = p * 2.1 + vec2(3.7, 1.3);
        a *= 0.5;
    }
    return v;
}

float bayer2(vec2 a) {
    a = floor(a);
    return fract(a.x / 2.0 + a.y * a.y * 0.75);
}

float bayer8(vec2 a) {
    return bayer2(0.25 * a) * 0.0625 + bayer2(0.5 * a) * 0.25 + bayer2(a);
}

void main(void) {
    float cell = max(2.0, floor(resolution.y / 360.0));
    vec2 grid = floor(gl_FragCoord.xy / cell);
    vec2 fc = grid * cell + 0.5 * cell;

    vec2 uv = fc / resolution.xy;
    float aspect = resolution.x / resolution.y;
    vec2 p = vec2((uv.x - 0.5) * aspect, uv.y);
    float t = time * 0.06;

    float lum = 0.035 + 0.05 * smoothstep(0.2, 1.0, uv.y);
    lum += 0.06 * smoothstep(0.45, 0.8, fbm(p * 2.2 + vec2(t * 0.6, 0.0))) * smoothstep(0.25, 0.9, uv.y);

    float spireX = p.x * 7.0;
    float spire = smoothstep(0.08, 0.0, abs(fract(spireX) - 0.5) - 0.02) * step(0.82, hash(vec2(floor(spireX), 3.0)));
    float spireTop = 0.55 + 0.25 * hash(vec2(floor(spireX), 7.0));
    lum = mix(lum, 0.15, spire * step(uv.y, spireTop) * smoothstep(0.3, 0.5, uv.y) * smoothstep(0.9, 0.2, abs(p.x)));

    float edge = smoothstep(0.25, 1.0, abs(p.x) / (aspect * 0.5));
    float far = 0.40 + 0.24 * ridge(vec2(p.x * 1.1 + t * 0.15, 1.0)) + 0.22 * edge;
    if (uv.y < far) {
        float tex = fbm(p * vec2(6.0, 9.0) + vec2(t * 0.15, 0.0));
        lum = 0.13 + 0.06 * tex + 0.05 * smoothstep(far - 0.12, far, uv.y);
    }

    float mid = 0.24 + 0.24 * ridge(vec2(p.x * 1.6 - 4.0 + t * 0.3, 5.0)) + 0.12 * edge;
    if (uv.y < mid) {
        float tex = fbm(p * vec2(9.0, 14.0) + vec2(t * 0.3, 2.0));
        lum = 0.15 + 0.08 * tex + 0.06 * smoothstep(mid - 0.08, mid, uv.y);
        lum += 0.12 * smoothstep(0.58, 0.78, fbm(p * vec2(5.0, 8.0) + vec2(t * 0.3, 4.0)));
    }

    float near = 0.16 + 0.14 * ridge(vec2(p.x * 2.2 + 11.0 + t * 0.5, 9.0));
    if (uv.y < near) {
        float tex = fbm(p * vec2(14.0, 20.0) + vec2(t * 0.5, 7.0));
        lum = 0.08 + 0.12 * tex;
        lum += 0.16 * smoothstep(0.6, 0.8, fbm(p * vec2(7.0, 10.0) + vec2(t * 0.5, 1.0)));
    }

    float fog = fbm(vec2(p.x * 1.8 - t * 0.9, p.y * 3.0 + t * 0.2));
    lum += 0.10 * smoothstep(0.42, 0.85, fog) * smoothstep(0.55, 0.15, uv.y);

    float vig = smoothstep(1.25, 0.25, length((uv - 0.5) * vec2(aspect * 0.9, 1.2)));
    lum *= 0.55 + 0.45 * vig;

    float levels = 6.0;
    float v = clamp(lum / 0.32, 0.0, 1.0);
    float q = min(floor(v * levels + bayer8(grid)) / levels, 1.0);

    vec3 col = mix(vec3(0.039), vec3(0.20), q);
    gl_FragColor = vec4(col, 1.0);
}
