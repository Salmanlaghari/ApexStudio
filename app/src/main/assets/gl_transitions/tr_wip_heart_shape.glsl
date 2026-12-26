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
vec2 p=(v_uv-0.5)*2.0;float h=pow(p.x*p.x+p.y*p.y-0.3,3.0)-p.x*p.x*p.y*p.y*p.y;fragColor=mix(getFromColor(v_uv),getToColor(v_uv),step(h,u_progress*1.5-0.2));
}
