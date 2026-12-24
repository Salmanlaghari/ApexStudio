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
float g=sin(u_progress*3.14159)*0.06*sin(v_uv.y*50.0+u_time*20.0);vec4 a=vec4(getFromColor(v_uv+vec2(g,0.0)).r,getFromColor(v_uv).g,getFromColor(v_uv-vec2(g,0.0)).b,1.0);fragColor=mix(a,getToColor(v_uv+vec2(g*0.5,0.0)),u_progress);
}
