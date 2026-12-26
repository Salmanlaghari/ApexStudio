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
float p=u_progress;vec2 uvA=vec2(v_uv.x/(1.0-p+0.001),v_uv.y);vec2 uvB=vec2((v_uv.x-(1.0-p))/(p+0.001),v_uv.y);fragColor=v_uv.x<1.0-p?getFromColor(clamp(uvA,0.0,1.0)):getToColor(clamp(uvB,0.0,1.0));
}
