#version 300 es
// lk_flip_058 — ApexStudio Transitions. Original GLSL ES 3.00, authored for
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
uniform float uPersp;
uniform vec3 uShadow;
vec4 getFromColor(vec2 uv) { return texture(uFrom, uv); }
vec4 getToColor(vec2 uv) { return texture(uTo, uv); }
float hash21(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123); }
float hash11(float p) { return fract(sin(p * 78.233) * 43758.5453123); }
vec4 sampleClamp(vec2 uv) { return vec4(0.0); }
void main() {
    vec2 uv = vTexCoord;
    float p = clamp(uProgress, 0.0, 1.0);
    vec2 dir = mix(vec2(1.0,0.0), vec2(0.0,1.0), uVert);
    float x = dot(uv - 0.5, dir) + 0.5;
    float k = mix(x, 1.0 - x, step(0.5, p));
    float z = 1.0 + uPersp * sin(p * 3.14159265);
    vec2 f = (uv - 0.5) / z + 0.5;
    vec2 t = (uv - 0.5) / (2.0 - z) + 0.5;
    vec4 a = getFromColor(f), b = getToColor(t);
    float sh = uShadow.x * sin(p * 3.14159265);
    a.rgb *= 1.0 - sh; b.rgb *= 1.0 - sh;
    fragColor = mix(a, b, step(0.5, p));
}
