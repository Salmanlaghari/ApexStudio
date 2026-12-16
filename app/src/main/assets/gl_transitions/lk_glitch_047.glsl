#version 300 es
// lk_glitch_047 — ApexStudio Transitions. Original GLSL ES 3.00, authored for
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
uniform float uStrips;
uniform float uAmp;
uniform float uRgb;
vec4 getFromColor(vec2 uv) { return texture(uFrom, uv); }
vec4 getToColor(vec2 uv) { return texture(uTo, uv); }
float hash21(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123); }
float hash11(float p) { return fract(sin(p * 78.233) * 43758.5453123); }
vec4 sampleClamp(vec2 uv) { return vec4(0.0); }
void main() {
    vec2 uv = vTexCoord;
    float p = clamp(uProgress, 0.0, 1.0);
    float row = floor(uv.y * uStrips);
    float r = hash11(row + floor(p*11.0)*7.0) - 0.5;
    float burst = sin(p * 3.14159265);
    vec2 o = vec2(r * uAmp * burst, 0.0);
    vec4 a = getFromColor(clamp(uv + o, 0.0, 1.0));
    vec4 b = getToColor(clamp(uv - o, 0.0, 1.0));
    float t = smoothstep(0.30, 0.70, p);
    vec4 col = mix(a, b, t);
    if (uRgb > 0.0) {
        float s = uRgb * burst * 0.02;
        col.r = mix(getFromColor(clamp(uv + o + vec2(s,0.0),0.0,1.0)).r,
                    getToColor(clamp(uv - o + vec2(s,0.0),0.0,1.0)).r, t);
        col.b = mix(getFromColor(clamp(uv + o - vec2(s,0.0),0.0,1.0)).b,
                    getToColor(clamp(uv - o - vec2(s,0.0),0.0,1.0)).b, t);
    }
    fragColor = col;
}
