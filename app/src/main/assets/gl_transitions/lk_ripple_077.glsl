#version 300 es
// lk_ripple_077 — ApexStudio Transitions. Original GLSL ES 3.00, authored for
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
uniform float uAmp;
uniform float uFreq;
uniform float uSpeed;
vec4 getFromColor(vec2 uv) { return texture(uFrom, uv); }
vec4 getToColor(vec2 uv) { return texture(uTo, uv); }
float hash21(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123); }
float hash11(float p) { return fract(sin(p * 78.233) * 43758.5453123); }
vec4 sampleClamp(vec2 uv) { return vec4(0.0); }
void main() {
    vec2 uv = vTexCoord;
    float p = clamp(uProgress, 0.0, 1.0);
    float w = sin(uv.y * uFreq + p * uSpeed * 6.2831853);
    vec2 o = vec2(uAmp * sin(p*3.14159265) * w, 0.0);
    vec4 a = getFromColor(clamp(uv + o, 0.0, 1.0));
    vec4 b = getToColor(clamp(uv - o, 0.0, 1.0));
    fragColor = mix(a, b, smoothstep(0.25, 0.75, p));
}
