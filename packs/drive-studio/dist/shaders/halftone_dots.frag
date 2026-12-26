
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
  vec2 res = 1.0 / max(u_texel, vec2(0.0001));
  float cellSize = 8.0;
  vec2 grid = floor((v_uv * res) / cellSize) * cellSize / res;
  vec3 sampled = texture2D(u_tex, grid).rgb;
  float luma = dot(sampled, vec3(0.299, 0.587, 0.114));
  vec2 localUv = fract((v_uv * res) / cellSize) - 0.5;
  float radius = sqrt(luma) * 0.52;
  float dotMask = smoothstep(radius + 0.05, radius - 0.05, length(localUv));
  vec3 halftone = mix(vec3(0.08), sampled * 1.15, dotMask);
  gl_FragColor = vec4(applyColorGrade(mix(base.rgb, halftone, u_strength)), base.a);
}
