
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

float getLuma(vec2 uv) {
  return dot(texture2D(u_tex, uv).rgb, vec3(0.299, 0.587, 0.114));
}
void main() {
  vec4 base = texture2D(u_tex, v_uv);
  if (u_bypass > 0.5) {
    gl_FragColor = base;
    return;
  }
  float tl = getLuma(v_uv + vec2(-u_texel.x, -u_texel.y));
  float t  = getLuma(v_uv + vec2(0.0, -u_texel.y));
  float tr = getLuma(v_uv + vec2(u_texel.x, -u_texel.y));
  float l  = getLuma(v_uv + vec2(-u_texel.x, 0.0));
  float r  = getLuma(v_uv + vec2(u_texel.x, 0.0));
  float bl = getLuma(v_uv + vec2(-u_texel.x, u_texel.y));
  float b  = getLuma(v_uv + vec2(0.0, u_texel.y));
  float br = getLuma(v_uv + vec2(u_texel.x, u_texel.y));
  float gx = -tl - 2.0 * l - bl + tr + 2.0 * r + br;
  float gy = -tl - 2.0 * t - tr + bl + 2.0 * b + br;
  float edge = clamp(length(vec2(gx, gy)) * 1.8, 0.0, 1.0);
  vec3 neon = 0.5 + 0.5 * cos(u_time * 2.0 + v_uv.xyx + vec3(0.0, 2.0, 4.0));
  vec3 col = mix(base.rgb * 0.2, neon * edge * 1.4, edge);
  gl_FragColor = vec4(applyColorGrade(mix(base.rgb, col, u_strength)), base.a);
}
