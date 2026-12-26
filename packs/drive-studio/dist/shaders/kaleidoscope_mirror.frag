
precision mediump float;
varying vec2 v_uv;
uniform sampler2D u_tex;
uniform vec2 u_texel;
uniform float u_strength;
uniform float u_time;
uniform float u_brightness;
uniform float u_contrast;
uniform float u_saturation;
uniform float u_bypass;

vec3 applyColorGrade(vec3 col) {
  col += u_brightness;
  col = (col - 0.5) * u_contrast + 0.5;
  float luma = dot(col, vec3(0.299, 0.587, 0.114));
  col = mix(vec3(luma), col, u_saturation);
  return clamp(col, 0.0, 1.0);
}

void main() {
  vec4 base = texture2D(u_tex, v_uv);
  if (u_bypass > 0.5) {
    gl_FragColor = base;
    return;
  }
  vec2 p = v_uv - 0.5;
  float r = length(p);
  float a = atan(p.y, p.x) + u_time * 0.25;
  float sides = 6.0;
  float tau = 6.2831853;
  a = mod(a, tau / sides);
  a = abs(a - tau / (sides * 2.0));
  vec2 kUv = vec2(cos(a), sin(a)) * r + 0.5;
  vec3 kCol = texture2D(u_tex, clamp(kUv, 0.0, 1.0)).rgb;
  gl_FragColor = vec4(applyColorGrade(mix(base.rgb, kCol, u_strength)), base.a);
}
