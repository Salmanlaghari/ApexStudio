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
float b=sin(u_progress*3.14159)*0.04;vec4 a=(getFromColor(v_uv+vec2(b,0.0))+getFromColor(v_uv)+getFromColor(v_uv-vec2(b,0.0)))/3.0;vec4 c=(getToColor(v_uv+vec2(b,0.0))+getToColor(v_uv)+getToColor(v_uv-vec2(b,0.0)))/3.0;fragColor=mix(a,c,u_progress);
}
