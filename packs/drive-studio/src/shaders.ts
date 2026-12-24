export interface ShaderFilter {
  id: string;
  name: string;
  uniforms: string[];
  fragmentShader: string;
  byteSize: number;
}

const COMMON_UNIFORMS = `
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
`;

const RAW_FILTERS: Omit<ShaderFilter, 'byteSize'>[] = [
  {
    id: 'cinematic_teal_orange',
    name: 'Cinematic Teal & Orange',
    uniforms: ['u_tex', 'u_texel', 'u_strength', 'u_brightness', 'u_contrast', 'u_saturation', 'u_bypass'],
    fragmentShader: `${COMMON_UNIFORMS}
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
`,
  },
  {
    id: 'vhs_glitch',
    name: 'VHS Glitch',
    uniforms: ['u_tex', 'u_texel', 'u_strength', 'u_time', 'u_brightness', 'u_contrast', 'u_saturation', 'u_bypass'],
    fragmentShader: `${COMMON_UNIFORMS}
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
`,
  },
  {
    id: 'halftone_dots',
    name: 'Halftone Print',
    uniforms: ['u_tex', 'u_texel', 'u_strength', 'u_brightness', 'u_contrast', 'u_saturation', 'u_bypass'],
    fragmentShader: `${COMMON_UNIFORMS}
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
`,
  },
  {
    id: 'kaleidoscope_mirror',
    name: 'Kaleidoscope',
    uniforms: ['u_tex', 'u_texel', 'u_strength', 'u_time', 'u_brightness', 'u_contrast', 'u_saturation', 'u_bypass'],
    fragmentShader: `${COMMON_UNIFORMS}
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
`,
  },
  {
    id: 'edge_neon',
    name: 'Neon Edge',
    uniforms: ['u_tex', 'u_texel', 'u_strength', 'u_time', 'u_brightness', 'u_contrast', 'u_saturation', 'u_bypass'],
    fragmentShader: `${COMMON_UNIFORMS}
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
`,
  },
  {
    id: 'radial_blur_zoom',
    name: 'Zoom Blur',
    uniforms: ['u_tex', 'u_texel', 'u_strength', 'u_brightness', 'u_contrast', 'u_saturation', 'u_bypass'],
    fragmentShader: `${COMMON_UNIFORMS}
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
`,
  },
];

export const SHADER_FILTERS: ShaderFilter[] = RAW_FILTERS.map((f) => ({
  ...f,
  byteSize: new TextEncoder().encode(f.fragmentShader).length,
}));

export function getFilterById(id: string): ShaderFilter | undefined {
  return SHADER_FILTERS.find((f) => f.id === id);
}
