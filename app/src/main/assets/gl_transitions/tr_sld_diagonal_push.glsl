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
vec2 p=vec2(u_progress);fragColor=(v_uv.x+v_uv.y)*0.5>u_progress?getFromColor(clamp(v_uv-p*0.5,0.0,1.0)):getToColor(clamp(v_uv+(1.0-p)*0.5,0.0,1.0));
}
