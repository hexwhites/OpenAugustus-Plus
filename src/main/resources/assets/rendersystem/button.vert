#version 120

uniform vec2 halfSize;
uniform float unit;
uniform float shadow;

void main() {
    // Grow the quad so the anti-aliased edge and the drop shadow (offset 4, blur 8, inset 2 units) fit inside it.
    vec2 corner = gl_MultiTexCoord0.xy * 2.0 - 1.0;
    vec2 grow = corner * unit * (shadow > 0.0 ? 10.0 : 1.0);
    gl_TexCoord[0] = vec4(corner * halfSize + grow, 0.0, 1.0);
    gl_Position = gl_ModelViewProjectionMatrix * vec4(gl_Vertex.xy + grow, gl_Vertex.zw);
}
