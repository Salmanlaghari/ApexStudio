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
float s=abs(cos(u_progress*3.14159));vec2 uv=vec2((v_uv.x-0.5)/max(0.05,s)+0.5,v_uv.y);vec4 c=u_progress<0.5?getFromColor(clamp(uv,0.0,1.0)):getToColor(clamp(uv,0.0,1.0));fragColor=c;
}
