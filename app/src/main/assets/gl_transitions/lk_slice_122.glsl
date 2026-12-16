#version 300 es
// lk_slice_122 — ApexStudio Transitions. Original GLSL ES 3.00, authored for
// ApexStudio's packed A/B transition renderer (PackedTransitionShaderSource).
// Rewritable contract: uFrom/uTo sampler declarations + getFromColor/getToColor
// definitions + texture(uFrom|uTo, uv) sampling only.
precision highp float;
in vec2 vTexCoord;
out vec4 fragColor;
uniform sampler2D uFrom;
uniform sampler2D uTo;
uniform float uProgress;
uniform float uRatio;
uniform float uCount;
uniform float uVert;
uniform float uAngle;
vec4 getFromColor(vec2 uv) { return texture(uFrom, uv); }
vec4 getToColor(vec2 uv) { return texture(uTo, uv); }
float hash21(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123); }
float hash11(float p) { return fract(sin(p * 78.233) * 43758.5453123); }
vec4 sampleClamp(vec2 uv) { return vec4(0.0); }
void main() {
    vec2 uv = vTexCoord;
    float p = clamp(uProgress, 0.0, 1.0);
    float axis = mix(uv.x, uv.y, uVert);
    float cell = fract(axis * uCount);
    float idx = floor(axis * uCount);
    float d = mix(cell, 1.0 - cell, mod(idx, 2.0));
    float m = smoothstep(d - 0.06, d + 0.06, p);
    vec2 o = vec2(cos(uAngle), sin(uAngle)) * (1.0 - m) * 0.06;
    fragColor = mix(getFromColor(uv + o), getToColor(uv), m);
}
