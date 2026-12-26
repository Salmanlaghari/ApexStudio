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
vec2 c=vec2(0.2,0.8);vec4 a=getFromColor((v_uv-c)/(1.0+u_progress)+c);vec4 b=getToColor((v_uv-c)/(0.5+u_progress*0.5)+c);fragColor=mix(a,b,u_progress);
}
