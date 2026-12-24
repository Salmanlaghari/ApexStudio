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
float d=exp(-distance(v_uv,vec2(0.5))*4.0)*sin(u_progress*3.14159);vec4 c=mix(getFromColor(v_uv),getToColor(v_uv),u_progress);fragColor=c+vec4(1.0,0.9,0.6,0.0)*d;
}
