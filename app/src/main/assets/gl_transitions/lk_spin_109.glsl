#version 300 es
// lk_spin_109 — ApexStudio Transitions. Original GLSL ES 3.00, authored for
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
uniform float uScale;
vec4 getFromColor(vec2 uv) { return texture(uFrom, uv); }
vec4 getToColor(vec2 uv) { return texture(uTo, uv); }
float hash21(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123); }
float hash11(float p) { return fract(sin(p * 78.233) * 43758.5453123); }
vec4 sampleClamp(vec2 uv) { return vec4(0.0); }
void main() {
    vec2 uv = vTexCoord;
    float p = clamp(uProgress, 0.0, 1.0);
    float a = uTurns * p * 6.2831853;
    float s = 1.0 - uScale * sin(p * 3.14159265);
    float sn = sin(a), c = cos(a);
    vec2 w = vec2(c*(uv.x-0.5) - s*(uv.y-0.5), s*(uv.x-0.5) + c*(uv.y-0.5)) / s + 0.5;
    fragColor = mix(getFromColor(w), getToColor(w), smoothstep(0.45,0.55,p));
}
