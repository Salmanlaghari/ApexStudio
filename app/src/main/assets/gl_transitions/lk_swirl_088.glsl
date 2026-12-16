#version 300 es
// lk_swirl_088 — ApexStudio Transitions. Original GLSL ES 3.00, authored for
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
uniform float uTurns;
uniform float uRadius;
vec4 getFromColor(vec2 uv) { return texture(uFrom, uv); }
vec4 getToColor(vec2 uv) { return texture(uTo, uv); }
float hash21(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123); }
float hash11(float p) { return fract(sin(p * 78.233) * 43758.5453123); }
vec4 sampleClamp(vec2 uv) { return vec4(0.0); }
void main() {
    vec2 uv = vTexCoord;
    float p = clamp(uProgress, 0.0, 1.0);
    vec2 d = uv - 0.5;
    float r = length(d);
    float a = uTurns * sin(p * 3.14159265) * exp(-r / max(uRadius, 0.01)) * 6.2831853;
    float s = sin(a), c = cos(a);
    vec2 w = vec2(c*d.x - s*d.y, s*d.x + c*d.y) + 0.5;
    vec4 col = mix(getFromColor(w), getToColor(w), smoothstep(0.3,0.7,p));
    fragColor = col;
}
