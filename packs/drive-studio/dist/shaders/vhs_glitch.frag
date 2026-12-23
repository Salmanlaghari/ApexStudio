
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
  float wave = sin(v_uv.y * 120.0 + u_time * 14.0) * 0.004 * u_strength;
  float jitter = (fract(sin(dot(vec2(floor(v_uv.y * 40.0), u_time), vec2(12.9898, 78.233))) * 43758.5453) - 0.5) * 0.015 * u_strength;
  vec2 uv = vec2(v_uv.x + wave + jitter, v_uv.y);
  float shift = u_texel.x * 6.0 * u_strength;
  float r = texture2D(u_tex, uv + vec2(shift, 0.0)).r;
  float g = texture2D(u_tex, uv).g;
  float b = texture2D(u_tex, uv - vec2(shift, 0.0)).b;
  float scanline = 1.0 - 0.18 * u_strength * (0.5 + 0.5 * sin(v_uv.y / max(u_texel.y, 0.0001) * 1.5));
  vec3 col = vec3(r, g, b) * scanline;
  gl_FragColor = vec4(applyColorGrade(mix(base.rgb, col, u_strength)), base.a);
}
