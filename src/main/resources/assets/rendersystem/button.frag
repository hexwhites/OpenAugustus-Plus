#version 120

uniform vec2 halfSize;
uniform vec2 radius;
uniform float unit;
uniform float shadow;
uniform vec4 leftColor;
uniform vec4 rightColor;

float roundRect(vec2 p, float spread) {
    vec2 b = halfSize + spread;
    float r = clamp((p.y < 0.0 ? radius.x : radius.y) + spread, 0.0, min(b.x, b.y));
    vec2 q = abs(p) - b + r;
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

vec4 over(vec4 top, vec4 bottom) {
    return top + bottom * (1.0 - top.a);
}

vec4 layer(vec3 color, float alpha) {
    return vec4(color * alpha, alpha);
}

void main() {
    vec2 p = gl_TexCoord[0].xy;
    vec4 face = p.x < 0.0 ? leftColor : rightColor;
    float px = max(fwidth(p.x), 0.0001);
    float d = roundRect(p, 0.0);
    float body = clamp(0.5 - d / px, 0.0, 1.0);

    float nearBlur = 2.0 * unit;
    float farBlur = 8.0 * unit;
    float nearShadow = shadow * 0.5 * (1.0 - smoothstep(-nearBlur, nearBlur, roundRect(p - vec2(0.0, unit), 0.0)));
    float farShadow = shadow * 0.35 * (1.0 - smoothstep(-farBlur, farBlur, roundRect(p - vec2(0.0, 4.0 * unit), -2.0 * unit)));

    float top = body * clamp(0.5 + roundRect(p - vec2(0.0, unit), 0.0) / px, 0.0, 1.0);
    float left = body * clamp(0.5 + roundRect(p - vec2(unit, 0.0), 0.0) / px, 0.0, 1.0);
    float right = body * clamp(0.5 + roundRect(p + vec2(unit, 0.0), 0.0) / px, 0.0, 1.0);
    float bottom = body * clamp(0.5 + roundRect(p + vec2(0.0, unit), 0.0) / px, 0.0, 1.0);

    vec4 color = layer(vec3(0.0), farShadow);
    color = over(layer(vec3(0.0), nearShadow), color);
    color = over(layer(face.rgb, face.a * body), color);
    color = over(layer(vec3(0.0), 0.35 * bottom), color);
    color = over(layer(vec3(1.0), 0.043 * max(left, right)), color);
    color = over(layer(vec3(1.0), 0.08 * top), color);

    if (color.a <= 0.0) {
        discard;
    }

    gl_FragColor = vec4(color.rgb / color.a, color.a);
}
