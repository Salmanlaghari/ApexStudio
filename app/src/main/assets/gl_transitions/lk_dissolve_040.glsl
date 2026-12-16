#version 300 es
// lk_dissolve_040 — ApexStudio Transitions. Original GLSL ES 3.00, authored for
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
uniform float uSize;
uniform float uMode;
uniform float uSoft;
vec4 getFromColor(vec2 uv) { return texture(uFrom, uv); }
vec4 getToColor(vec2 uv) { return texture(uTo, uv); }
float hash21(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123); }
float hash11(float p) { return fract(sin(p * 78.233) * 43758.5453123); }
vec4 sampleClamp(vec2 uv) { return vec4(0.0); }
void main() {
    vec2 uv = vTexCoord;
    float p = clamp(uProgress, 0.0, 1.0);
    vec2 g = floor(uv * uSize);
    float n;
    if (uMode < 0.5) n = hash21(g);
    else if (uMode < 1.5) n = hash21(g + floor(g * 0.37));
    else n = fract(sin(g.x*12.9898 + g.y*78.233) * 43758.5453 + p*0.13);
    float m = smoothstep(n - uSoft, n + uSoft, p);
    fragColor = mix(getFromColor(uv), getToColor(uv), m);
}
