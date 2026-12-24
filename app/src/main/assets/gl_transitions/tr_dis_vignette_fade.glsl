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
float d=distance(v_uv,vec2(0.5))*1.4;float m=smoothstep(d-0.2,d+0.2,u_progress*1.4-0.2);fragColor=mix(getFromColor(v_uv),getToColor(v_uv),clamp(m,0.0,1.0));
}
