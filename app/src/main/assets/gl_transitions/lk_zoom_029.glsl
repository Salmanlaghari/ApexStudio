#version 300 es
// lk_zoom_029 — ApexStudio Transitions. Original GLSL ES 3.00, authored for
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
uniform float uScale;
uniform float uFlash;
uniform float uBlur;
vec4 getFromColor(vec2 uv) { return texture(uFrom, uv); }
vec4 getToColor(vec2 uv) { return texture(uTo, uv); }
float hash21(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123); }
float hash11(float p) { return fract(sin(p * 78.233) * 43758.5453123); }
vec4 sampleClamp(vec2 uv) { return vec4(0.0); }
void main() {
    vec2 uv = vTexCoord;
    float p = clamp(uProgress, 0.0, 1.0);
    float z = 1.0 + uScale * sin(p * 3.14159265);
    vec2 c = (uv - 0.5) / z + 0.5;
    vec4 a = getFromColor(c);
    vec4 b = getToColor(c);
    if (uBlur > 0.0) {
        float o = uBlur * sin(p * 3.14159265) * 0.02;
        a = (a + getFromColor(c + vec2(o,0.0)) + getFromColor(c - vec2(o,0.0))) / 3.0;
        b = (b + getToColor(c + vec2(o,0.0)) + getToColor(c - vec2(o,0.0))) / 3.0;
    }
    float t = smoothstep(0.35, 0.65, p);
    vec4 col = mix(a, b, t);
    col.rgb += uFlash * sin(p * 3.14159265);
    fragColor = col;
}
