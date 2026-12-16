#version 300 es
// lk_burn_081 — ApexStudio Transitions. Original GLSL ES 3.00, authored for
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
uniform float uSoft;
uniform vec3 uGlow;
uniform float uPower;
vec4 getFromColor(vec2 uv) { return texture(uFrom, uv); }
vec4 getToColor(vec2 uv) { return texture(uTo, uv); }
float hash21(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123); }
float hash11(float p) { return fract(sin(p * 78.233) * 43758.5453123); }
vec4 sampleClamp(vec2 uv) { return vec4(0.0); }
void main() {
    vec2 uv = vTexCoord;
    float p = clamp(uProgress, 0.0, 1.0);
    float n = hash21(floor(uv * 90.0)) * 0.35 + uv.y * 0.65;
    float m = smoothstep(n - uSoft, n + uSoft, pow(p, uPower));
    vec4 col = mix(getFromColor(uv), getToColor(uv), m);
    float edge = (1.0 - abs(m - 0.5) * 2.0) * sin(p * 3.14159265);
    col.rgb += uGlow * edge * 0.5;
    fragColor = col;
}
