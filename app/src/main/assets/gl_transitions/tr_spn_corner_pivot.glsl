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
float a=u_progress*1.57;vec2 p=v_uv;vec2 uvA=vec2(p.x*cos(a)-p.y*sin(a),p.x*sin(a)+p.y*cos(a));fragColor=mix(getFromColor(clamp(uvA,0.0,1.0)),getToColor(v_uv),u_progress);
}
