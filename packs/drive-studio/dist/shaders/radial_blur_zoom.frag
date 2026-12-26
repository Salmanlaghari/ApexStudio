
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
  vec2 dir = (v_uv - 0.5) * 0.03 * u_strength;
  vec3 acc = vec3(0.0);
  for (int i = 0; i < 10; i++) {
    float f = float(i) / 9.0;
    acc += texture2D(u_tex, clamp(v_uv - dir * f, 0.0, 1.0)).rgb;
  }
  vec3 blurred = acc / 10.0;
  gl_FragColor = vec4(applyColorGrade(mix(base.rgb, blurred, u_strength)), base.a);
}
