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
float m=sin(v_uv.x*20.0)*sin(u_progress*3.14159)*0.08;fragColor=mix(getFromColor(clamp(v_uv+vec2(0.0,m),0.0,1.0)),getToColor(clamp(v_uv-vec2(0.0,m),0.0,1.0)),u_progress);
}
