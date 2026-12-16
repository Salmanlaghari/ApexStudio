#version 300 es
// lk_circle_030 — ApexStudio Transitions. Original GLSL ES 3.00, authored for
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
uniform vec2 uCenter;
uniform float uOpen;
uniform float uSoft;
uniform float uAspect;
vec4 getFromColor(vec2 uv) { return texture(uFrom, uv); }
vec4 getToColor(vec2 uv) { return texture(uTo, uv); }
float hash21(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123); }
float hash11(float p) { return fract(sin(p * 78.233) * 43758.5453123); }
vec4 sampleClamp(vec2 uv) { return vec4(0.0); }
void main() {
    vec2 uv = vTexCoord;
    float p = clamp(uProgress, 0.0, 1.0);
    vec2 d = (uv - uCenter) * vec2(uAspect, 1.0);
    float r = length(d);
    float maxR = length(vec2(uAspect, 1.0)) * 0.72;
    float k = mix(1.0 - p, p, uOpen) * maxR;
    float m = smoothstep(k - uSoft, k + uSoft, r);
    fragColor = mix(getToColor(uv), getFromColor(uv), mix(m, 1.0 - m, uOpen));
}
