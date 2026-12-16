#version 300 es
// lk_shape_119 — ApexStudio Transitions. Original GLSL ES 3.00, authored for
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
uniform float uKind;
uniform float uSoft;
uniform vec2 uCenter;
vec4 getFromColor(vec2 uv) { return texture(uFrom, uv); }
vec4 getToColor(vec2 uv) { return texture(uTo, uv); }
float hash21(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123); }
float hash11(float p) { return fract(sin(p * 78.233) * 43758.5453123); }
vec4 sampleClamp(vec2 uv) { return vec4(0.0); }
void main() {
    vec2 uv = vTexCoord;
    float p = clamp(uProgress, 0.0, 1.0);
    vec2 d = (uv - uCenter) * vec2(uRatio, 1.0);
    float r = length(d);
    float ang = atan(d.y, d.x);
    float lim;
    if (uKind < 0.5) lim = 0.65 * (0.72 + 0.28*cos(5.0*ang));       // star
    else if (uKind < 1.5) lim = 0.62 * (1.0 - 0.25*sin(3.0*ang));    // rounded
    else lim = 0.60 * (0.80 + 0.20*cos(8.0*ang));                      // polygon
    float k = p * 1.35;
    float m = smoothstep(lim*k - uSoft, lim*k + uSoft, r);
    fragColor = mix(getToColor(uv), getFromColor(uv), m);
}
