#version 300 es
// lk_push_012 — ApexStudio Transitions. Original GLSL ES 3.00, authored for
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
uniform vec2 uDir;
uniform float uBounce;
vec4 getFromColor(vec2 uv) { return texture(uFrom, uv); }
vec4 getToColor(vec2 uv) { return texture(uTo, uv); }
float hash21(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123); }
float hash11(float p) { return fract(sin(p * 78.233) * 43758.5453123); }
vec4 sampleClamp(vec2 uv) { return vec4(0.0); }
void main() {
    vec2 uv = vTexCoord;
    float p = clamp(uProgress, 0.0, 1.0);
    float q = p + uBounce * sin(p * 3.14159265);
    vec2 f = clamp(uv + uDir * q, 0.0, 1.0);
    vec2 t = clamp(uv - uDir * (1.0 - q), 0.0, 1.0);
    vec2 m = step(vec2(0.0), uv - uDir * (1.0 - q)) * step(uv - uDir * (1.0 - q), vec2(1.0));
    float side = dot(uv - 0.5, uDir) + 0.5;
    fragColor = mix(getFromColor(f), getToColor(t), step(1.0 - q, side));
}
