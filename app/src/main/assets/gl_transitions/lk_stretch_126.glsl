#version 300 es
// lk_stretch_126 — ApexStudio Transitions. Original GLSL ES 3.00, authored for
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
uniform float uVert;
uniform float uAmount;
vec4 getFromColor(vec2 uv) { return texture(uFrom, uv); }
vec4 getToColor(vec2 uv) { return texture(uTo, uv); }
float hash21(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123); }
float hash11(float p) { return fract(sin(p * 78.233) * 43758.5453123); }
vec4 sampleClamp(vec2 uv) { return vec4(0.0); }
void main() {
    vec2 uv = vTexCoord;
    float p = clamp(uProgress, 0.0, 1.0);
    float axis = mix(uv.x, uv.y, uVert);
    float k = 1.0 + uAmount * sin(p * 3.14159265);
    vec2 a = uv, b = uv;
    if (uVert < 0.5) { a.x = (uv.x-0.5)*k+0.5; b.x = (uv.x-0.5)/(2.0-k)+0.5; }
    else { a.y = (uv.y-0.5)*k+0.5; b.y = (uv.y-0.5)/(2.0-k)+0.5; }
    fragColor = mix(getFromColor(a), getToColor(b), smoothstep(0.35,0.65,p));
}
