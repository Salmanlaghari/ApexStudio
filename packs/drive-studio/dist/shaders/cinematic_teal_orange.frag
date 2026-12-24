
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
  float luma = dot(base.rgb, vec3(0.299, 0.587, 0.114));
  vec3 teal = vec3(0.05, 0.45, 0.55);
  vec3 orange = vec3(0.95, 0.55, 0.20);
  vec3 graded = mix(base.rgb * teal * 1.6, base.rgb * orange * 1.25, smoothstep(0.2, 0.8, luma));
  float dist = distance(v_uv, vec2(0.5));
  graded *= smoothstep(0.95, 0.35, dist);
  vec3 finalCol = mix(base.rgb, graded, u_strength);
  gl_FragColor = vec4(applyColorGrade(finalCol), base.a);
}
