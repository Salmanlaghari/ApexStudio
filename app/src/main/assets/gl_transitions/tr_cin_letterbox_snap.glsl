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
  vec4 _freezeA = getFromColor(v_uv);
  vec4 _freezeB = getToColor(v_uv);
  if (_freezeA.a < 0.5 && _freezeB.a >= 0.5) { fragColor = vec4(_freezeB.rgb, 1.0); return; }
  if (_freezeB.a < 0.5 && _freezeA.a >= 0.5) { fragColor = vec4(_freezeA.rgb, 1.0); return; }
float b=sin(u_progress*3.14159)*0.35;vec4 c=mix(getFromColor(v_uv),getToColor(v_uv),step(0.5,u_progress));fragColor=(v_uv.y<b||v_uv.y>1.0-b)?vec4(0.0,0.0,0.0,1.0):c;
}
