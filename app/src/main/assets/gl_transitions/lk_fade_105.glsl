#version 300 es
// lk_fade_105 — ApexStudio Transitions. Original GLSL ES 3.00, authored for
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
uniform float uMode;
uniform vec3 uColor;
vec4 getFromColor(vec2 uv) { return texture(uFrom, uv); }
vec4 getToColor(vec2 uv) { return texture(uTo, uv); }
float hash21(vec2 p) { return fract(sin(dot(p, vec2(127.1, 311.7))) * 43758.5453123); }
float hash11(float p) { return fract(sin(p * 78.233) * 43758.5453123); }
vec4 sampleClamp(vec2 uv) { return vec4(0.0); }
void main() {
    vec2 uv = vTexCoord;
    float p = clamp(uProgress, 0.0, 1.0);
    vec4 a = getFromColor(uv), b = getToColor(uv);
    vec4 col;
    if (uMode < 0.5) col = mix(a, b, p);
    else if (uMode < 1.5) col = mix(mix(a, vec4(uColor,1.0), smoothstep(0.0,0.5,p)),
                                    mix(vec4(uColor,1.0), b, smoothstep(0.5,1.0,p)), step(0.5,p));
    else if (uMode < 2.5) {
        float g1 = dot(a.rgb, vec3(.299,.587,.114));
        float g2 = dot(b.rgb, vec3(.299,.587,.114));
        col = mix(vec4(vec3(g1),1.0), vec4(vec3(g2),1.0), smoothstep(0.35,0.65,p));
    } else col = vec4(1.0) - (vec4(1.0)-a)*(vec4(1.0)-b)*p - a*(1.0-p);
    // Screen-blend branch drives alpha to 0 at p=0; video output is opaque.
    fragColor = vec4(col.rgb, 1.0);
}
