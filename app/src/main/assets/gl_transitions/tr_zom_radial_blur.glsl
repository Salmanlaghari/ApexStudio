#version 300 es
precision mediump float;
uniform sampler2D uFrom;
uniform sampler2D uTo;
uniform float uProgress;
uniform float uRatio;
uniform float uStrength;
in vec2 vTexCoord;
out vec4 fragColor;
vec4 getFromColor(vec2 uv) { return texture(uFrom, uv); }
vec4 getToColor(vec2 uv) { return texture(uTo, uv); }
void main() {
  vec2 v_uv = vTexCoord;
  float u_progress = uProgress;
  float u_time = 0.0;
  vec2 u_resolution = vec2(1.0);
vec2 d=(v_uv-0.5)*sin(u_progress*3.14159)*0.15;vec4 a=(getFromColor(v_uv)+getFromColor(v_uv-d))*0.5;vec4 b=(getToColor(v_uv)+getToColor(v_uv+d))*0.5;fragColor=mix(a,b,u_progress);
}
