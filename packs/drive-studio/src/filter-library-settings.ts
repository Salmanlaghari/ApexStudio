export type SettingType = 'slider' | 'colour' | 'select' | 'toggle';

export interface FilterSetting {
  id: string;
  name: string;
  type: SettingType;
  min?: number;
  max?: number;
  default: number | string | boolean;
  step?: number;
  unit?: string;
  mapping: string;
}

export const BLEND_MODES = [
  'normal',
  'screen',
  'multiply',
  'overlay',
  'soft-light',
  'difference',
] as const;
export type BlendMode = (typeof BLEND_MODES)[number];

export const FILTER_SETTINGS: FilterSetting[] = [
  { id: 'strength', name: 'Strength', type: 'slider', min: 0, max: 1, default: 1, step: 0.01, mapping: 'u_strength' },
  { id: 'speed', name: 'Speed', type: 'slider', min: 0, max: 3, default: 1, step: 0.05, unit: 'x', mapping: 'u_time multiplier: u_time = elapsedSeconds * speed' },
  { id: 'size', name: 'Size / Scale', type: 'slider', min: 0.25, max: 4, default: 1, step: 0.05, unit: 'x', mapping: 'template token __SIZE__ (pattern/particle scale inside shader)' },
  { id: 'angle', name: 'Direction / Angle', type: 'slider', min: -180, max: 180, default: 0, step: 1, unit: 'deg', mapping: 'template token __ANGLE__ (radians, direction of motion/pattern)' },
  { id: 'tint', name: 'Colour Tint', type: 'colour', default: '#ffffff', mapping: 'template token __TINT__ as vec3(r,g,b)' },
  { id: 'blendMode', name: 'Blend Mode', type: 'select', default: 'normal', mapping: 'compositing pass over original frame (see blendColours)' },
  { id: 'brightness', name: 'Brightness', type: 'slider', min: -0.5, max: 0.5, default: 0, step: 0.01, mapping: 'u_brightness' },
  { id: 'contrast', name: 'Contrast', type: 'slider', min: 0.5, max: 1.8, default: 1, step: 0.01, mapping: 'u_contrast' },
  { id: 'saturation', name: 'Saturation', type: 'slider', min: 0, max: 2, default: 1, step: 0.01, mapping: 'u_saturation' },
  { id: 'temperature', name: 'Temperature', type: 'slider', min: -1, max: 1, default: 0, step: 0.01, mapping: 'template token __TEMP__ (warm/cool shift)' },
  { id: 'tintShift', name: 'Tint Shift', type: 'slider', min: -1, max: 1, default: 0, step: 0.01, mapping: 'template token __TINT_SHIFT__ (green/magenta shift)' },
  { id: 'sharpness', name: 'Sharpness', type: 'slider', min: 0, max: 2, default: 0, step: 0.05, mapping: 'post-pass unsharp amount; 0 = off' },
  { id: 'vignette', name: 'Vignette', type: 'slider', min: 0, max: 1, default: 0, step: 0.01, mapping: 'post-pass vignette amount; 0 = off' },
  { id: 'grain', name: 'Grain Amount', type: 'slider', min: 0, max: 1, default: 0, step: 0.01, mapping: 'post-pass grain amount; 0 = off' },
  { id: 'compareBypass', name: 'Compare (Before)', type: 'toggle', default: false, mapping: 'u_bypass = 1 while comparing, else 0' },
];

export interface SettingsValues {
  strength: number;
  speed: number;
  size: number;
  angle: number;
  tint: string;
  blendMode: BlendMode;
  brightness: number;
  contrast: number;
  saturation: number;
  temperature: number;
  tintShift: number;
  sharpness: number;
  vignette: number;
  grain: number;
  compareBypass: boolean;
}

export const DEFAULT_SETTINGS: SettingsValues = {
  strength: 1,
  speed: 1,
  size: 1,
  angle: 0,
  tint: '#ffffff',
  blendMode: 'normal',
  brightness: 0,
  contrast: 1,
  saturation: 1,
  temperature: 0,
  tintShift: 0,
  sharpness: 0,
  vignette: 0,
  grain: 0,
  compareBypass: false,
};

export function hexToVec3(hex: string): [number, number, number] {
  const h = hex.replace('#', '');
  const n = parseInt(h.length === 3 ? h.split('').map((c) => c + c).join('') : h, 16);
  return [((n >> 16) & 255) / 255, ((n >> 8) & 255) / 255, (n & 255) / 255];
}

export function applySettingsToShader(shader: string, s: SettingsValues): string {
  const [r, g, b] = hexToVec3(s.tint);
  return shader
    .replaceAll('__SIZE__', s.size.toFixed(4))
    .replaceAll('__ANGLE__', ((s.angle * Math.PI) / 180).toFixed(5))
    .replaceAll('__TINT__', `vec3(${r.toFixed(3)},${g.toFixed(3)},${b.toFixed(3)})`)
    .replaceAll('__TEMP__', s.temperature.toFixed(4))
    .replaceAll('__TINT_SHIFT__', s.tintShift.toFixed(4));
}

export interface UniformValues {
  u_strength: number;
  u_time: number;
  u_brightness: number;
  u_contrast: number;
  u_saturation: number;
  u_bypass: number;
}

export function settingsToUniforms(s: SettingsValues, elapsedSeconds: number): UniformValues {
  return {
    u_strength: s.strength,
    u_time: elapsedSeconds * s.speed,
    u_brightness: s.brightness,
    u_contrast: s.contrast,
    u_saturation: s.saturation,
    u_bypass: s.compareBypass ? 1 : 0,
  };
}

export function blendColours(
  base: [number, number, number],
  top: [number, number, number],
  mode: BlendMode,
  opacity = 1,
): [number, number, number] {
  const out: [number, number, number] = [0, 0, 0];
  for (let i = 0; i < 3; i++) {
    const b = base[i];
    const t = top[i];
    let v = t;
    if (mode === 'screen') v = 1 - (1 - b) * (1 - t);
    else if (mode === 'multiply') v = b * t;
    else if (mode === 'overlay') v = b < 0.5 ? 2 * b * t : 1 - 2 * (1 - b) * (1 - t);
    else if (mode === 'soft-light') v = (1 - 2 * t) * b * b + 2 * t * b;
    else if (mode === 'difference') v = Math.abs(b - t);
    out[i] = b + (v - b) * opacity;
  }
  return out;
}

export function resetSetting(s: SettingsValues, id: keyof SettingsValues): SettingsValues {
  return { ...s, [id]: DEFAULT_SETTINGS[id] };
}

export function resetAllSettings(): SettingsValues {
  return { ...DEFAULT_SETTINGS };
}

export interface CompareState {
  mode: 'hold' | 'split';
  splitPosition: number; // 0..1, for split mode
  active: boolean;
}

export const DEFAULT_COMPARE: CompareState = { mode: 'hold', splitPosition: 0.5, active: false };

export interface SavedPreset {
  id: string;
  name: string;
  itemId: string;
  settings: SettingsValues;
  createdAt: number;
  version: number;
}

export const PRESET_VERSION = 1;
const PRESET_KEY = 'apexstudio_filter_presets_v1';
const FAVOURITES_KEY = 'apexstudio_filter_favourites_v1';
const RECENT_KEY = 'apexstudio_filter_recent_v1';

function storage(): Storage | null {
  try {
    return typeof localStorage !== 'undefined' ? localStorage : null;
  } catch {
    return null;
  }
}

export function loadPresets(): SavedPreset[] {
  const raw = storage()?.getItem(PRESET_KEY);
  if (!raw) return [];
  try {
    const parsed = JSON.parse(raw) as SavedPreset[];
    return parsed.map((p) => migratePreset(p)).filter(Boolean) as SavedPreset[];
  } catch {
    return [];
  }
}

export function migratePreset(p: SavedPreset): SavedPreset | null {
  if (!p || typeof p.itemId !== 'string') return null;
  return {
    ...p,
    version: PRESET_VERSION,
    settings: { ...DEFAULT_SETTINGS, ...(p.settings ?? {}) },
  };
}

export function savePreset(name: string, itemId: string, settings: SettingsValues): SavedPreset {
  const preset: SavedPreset = {
    id: `preset_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`,
    name: name.trim() || 'Untitled Preset',
    itemId,
    settings: { ...settings },
    createdAt: Date.now(),
    version: PRESET_VERSION,
  };
  const all = [...loadPresets(), preset];
  storage()?.setItem(PRESET_KEY, JSON.stringify(all));
  return preset;
}

export function deletePreset(id: string): void {
  storage()?.setItem(PRESET_KEY, JSON.stringify(loadPresets().filter((p) => p.id !== id)));
}

export function loadFavourites(): string[] {
  try {
    return JSON.parse(storage()?.getItem(FAVOURITES_KEY) ?? '[]') as string[];
  } catch {
    return [];
  }
}

export function toggleFavourite(itemId: string): string[] {
  const favs = loadFavourites();
  const next = favs.includes(itemId) ? favs.filter((f) => f !== itemId) : [...favs, itemId];
  storage()?.setItem(FAVOURITES_KEY, JSON.stringify(next));
  return next;
}

export function loadRecentlyUsed(): string[] {
  try {
    return JSON.parse(storage()?.getItem(RECENT_KEY) ?? '[]') as string[];
  } catch {
    return [];
  }
}

export function markRecentlyUsed(itemId: string, max = 24): string[] {
  const next = [itemId, ...loadRecentlyUsed().filter((r) => r !== itemId)].slice(0, max);
  storage()?.setItem(RECENT_KEY, JSON.stringify(next));
  return next;
}

export class SettingsHistory {
  private undoStack: SettingsValues[] = [];
  private redoStack: SettingsValues[] = [];
  constructor(private current: SettingsValues, private limit = 50) {}
  get value(): SettingsValues {
    return this.current;
  }
  push(next: SettingsValues): SettingsValues {
    this.undoStack.push(this.current);
    if (this.undoStack.length > this.limit) this.undoStack.shift();
    this.redoStack = [];
    this.current = next;
    return this.current;
  }
  undo(): SettingsValues {
    const prev = this.undoStack.pop();
    if (!prev) return this.current;
    this.redoStack.push(this.current);
    this.current = prev;
    return this.current;
  }
  redo(): SettingsValues {
    const next = this.redoStack.pop();
    if (!next) return this.current;
    this.undoStack.push(this.current);
    this.current = next;
    return this.current;
  }
  canUndo(): boolean {
    return this.undoStack.length > 0;
  }
  canRedo(): boolean {
    return this.redoStack.length > 0;
  }
}

export interface LibraryItem {
  id: string;
  name: string;
  category: string;
  uniforms: string[];
  fragmentShader: string;
  byteSize: number;
  isAnimated?: boolean;
  isNew?: boolean;
  addedAt?: number;
  tags?: string[];
  popularity?: number;
}

export interface CategoryInfo {
  id: string;
  name: string;
  icon: string;
  count: number;
  kind: 'filter' | 'effect';
}

const CATEGORY_META: Record<string, { name: string; icon: string }> = {
  cinematic: { name: 'Cinematic', icon: 'clapperboard' },
  vintage: { name: 'Vintage', icon: 'camera-retro' },
  neon: { name: 'Neon', icon: 'bolt' },
  glitch: { name: 'Glitch', icon: 'wave-square' },
  blur: { name: 'Blur', icon: 'droplet' },
  distortion: { name: 'Distortion', icon: 'expand' },
  duotone: { name: 'Duotone', icon: 'circle-half-stroke' },
  grain: { name: 'Grain', icon: 'braille' },
  glow: { name: 'Glow', icon: 'sun' },
  artistic: { name: 'Artistic', icon: 'palette' },
  cinematic_2: { name: 'Cinematic II', icon: 'film' },
  black_and_white: { name: 'Black & White', icon: 'circle' },
  colour_pop: { name: 'Colour Pop', icon: 'burst' },
  nature: { name: 'Nature', icon: 'leaf' },
  portrait: { name: 'Portrait', icon: 'user' },
  food_and_product: { name: 'Food & Product', icon: 'utensils' },
  architecture: { name: 'Architecture', icon: 'building' },
  night_and_lowlight: { name: 'Night & Low Light', icon: 'moon' },
  retro_film: { name: 'Retro Film', icon: 'photo-film' },
  abstract_colour: { name: 'Abstract Colour', icon: 'shapes' },
  seasons_weather: { name: 'Seasons & Weather', icon: 'cloud-sun' },
  travel_places: { name: 'Travel & Places', icon: 'plane' },
  underwater: { name: 'Underwater', icon: 'fish' },
  space_sci_fi: { name: 'Space & Sci-Fi', icon: 'rocket' },
  fantasy_magic: { name: 'Fantasy & Magic', icon: 'wand-magic-sparkles' },
  horror_dark: { name: 'Horror & Dark', icon: 'ghost' },
  comic_anime: { name: 'Comic & Anime', icon: 'book-open' },
  pixel_retro_game: { name: 'Pixel & Retro Game', icon: 'gamepad' },
  metal_material: { name: 'Metal & Material', icon: 'gem' },
  light_shadow_patterns: { name: 'Light & Shadow', icon: 'lightbulb' },
  edge_outline: { name: 'Edge & Outline', icon: 'pen' },
  texture_overlays: { name: 'Texture Overlays', icon: 'layer-group' },
  colour_science: { name: 'Colour Science', icon: 'flask' },
  lens_optics: { name: 'Lens & Optics', icon: 'camera' },
  geometric_patterns: { name: 'Geometric Patterns', icon: 'shapes' },
  symmetry_mirror: { name: 'Symmetry & Mirror', icon: 'clone' },
  elements_fire_water: { name: 'Fire & Water', icon: 'fire' },
  sky_clouds: { name: 'Sky & Clouds', icon: 'cloud' },
  urban_street: { name: 'Urban & Street', icon: 'city' },
  wedding_festive: { name: 'Wedding & Festive', icon: 'ring' },
  sports_action: { name: 'Sports & Action', icon: 'trophy' },
  fashion_editorial: { name: 'Fashion Editorial', icon: 'shirt' },
  kids_fun: { name: 'Kids & Fun', icon: 'face-smile' },
  vintage_cameras: { name: 'Vintage Cameras', icon: 'camera-retro' },
  regional_palettes: { name: 'Regional Palettes', icon: 'globe' },
  film_genres: { name: 'Film Genres', icon: 'ticket' },
  sharpen_detail: { name: 'Sharpen & Detail', icon: 'magnifying-glass' },
  soft_dreamy: { name: 'Soft & Dreamy', icon: 'feather' },
  dark_moody: { name: 'Dark & Moody', icon: 'moon' },
  experimental_lab: { name: 'Experimental Lab', icon: 'vial' },
  music_video_looks: { name: 'Music Video', icon: 'music' },
  gaming_stream: { name: 'Gaming & Stream', icon: 'headset' },
  business_professional: { name: 'Business', icon: 'briefcase' },
  real_estate: { name: 'Real Estate', icon: 'house' },
  automotive: { name: 'Automotive', icon: 'car' },
  pets_animals: { name: 'Pets & Animals', icon: 'paw' },
  festivals_culture: { name: 'Festivals & Culture', icon: 'star' },
  abstract_math_art: { name: 'Abstract Math Art', icon: 'square-root-variable' },
  print_paper_styles: { name: 'Print & Paper', icon: 'print' },
  signature_collection: { name: 'Signature Collection', icon: 'crown' },
  animated_glitch: { name: 'Animated Glitch', icon: 'bolt' },
  animated_glow: { name: 'Animated Glow', icon: 'sun' },
  particles_feel: { name: 'Particles', icon: 'sparkles' },
  animated_distortion: { name: 'Animated Distortion', icon: 'wave-square' },
  light_leak_animated: { name: 'Animated Light Leak', icon: 'sun' },
  grain_animated: { name: 'Animated Grain', icon: 'braille' },
  shake_zoom: { name: 'Shake & Zoom', icon: 'expand' },
  colour_animation: { name: 'Colour Animation', icon: 'palette' },
  overlay_patterns: { name: 'Overlay Patterns', icon: 'layer-group' },
  transition_feel: { name: 'Transitions', icon: 'arrow-right-arrow-left' },
};

export function buildCategories(items: LibraryItem[]): CategoryInfo[] {
  const counts = new Map<string, number>();
  for (const item of items) counts.set(item.category, (counts.get(item.category) ?? 0) + 1);
  return [...counts.entries()]
    .map(([id, count]) => ({
      id,
      name: CATEGORY_META[id]?.name ?? id.replaceAll('_', ' '),
      icon: CATEGORY_META[id]?.icon ?? 'sliders',
      count,
      kind: id.startsWith('animated_') || ['particles_feel', 'light_leak_animated', 'grain_animated', 'shake_zoom', 'colour_animation', 'overlay_patterns', 'transition_feel'].includes(id)
        ? ('effect' as const)
        : ('filter' as const),
    }))
    .sort((a, b) => a.name.localeCompare(b.name));
}

export function deriveTags(item: LibraryItem): string[] {
  const base = [item.category, ...item.category.split('_'), ...item.name.toLowerCase().split(/[^a-z0-9]+/)];
  if (item.isAnimated || item.uniforms.includes('u_time')) base.push('animated', 'effect', 'motion');
  else base.push('filter', 'static');
  return [...new Set(base.filter(Boolean))];
}

export function searchItems(items: LibraryItem[], query: string): LibraryItem[] {
  const q = query.trim().toLowerCase();
  if (!q) return items;
  return items.filter((item) => {
    const haystack = [item.name, item.id, item.category, ...deriveTags(item)].join(' ').toLowerCase();
    return q.split(/\s+/).every((word) => haystack.includes(word));
  });
}

export type SortMode = 'name' | 'newest' | 'popular' | 'size';

export function sortItems(items: LibraryItem[], mode: SortMode): LibraryItem[] {
  const copy = [...items];
  if (mode === 'name') copy.sort((a, b) => a.name.localeCompare(b.name));
  else if (mode === 'newest') copy.sort((a, b) => (b.addedAt ?? 0) - (a.addedAt ?? 0));
  else if (mode === 'popular') copy.sort((a, b) => (b.popularity ?? 0) - (a.popularity ?? 0));
  else if (mode === 'size') copy.sort((a, b) => a.byteSize - b.byteSize);
  return copy;
}

export interface ItemFilter {
  category?: string;
  animatedOnly?: boolean;
  favouritesOnly?: boolean;
  favouriteIds?: string[];
  blendMode?: BlendMode;
}

export function filterItems(items: LibraryItem[], f: ItemFilter): LibraryItem[] {
  return items.filter((item) => {
    if (f.category && item.category !== f.category) return false;
    if (f.animatedOnly && !(item.isAnimated || item.uniforms.includes('u_time'))) return false;
    if (f.favouritesOnly && !(f.favouriteIds ?? []).includes(item.id)) return false;
    return true;
  });
}

export const NEW_BADGE_DAYS = 14;

export function isItemNew(item: LibraryItem, now = Date.now()): boolean {
  if (typeof item.isNew === 'boolean' && item.addedAt === undefined) return item.isNew;
  if (item.addedAt === undefined) return false;
  return now - item.addedAt < NEW_BADGE_DAYS * 24 * 60 * 60 * 1000;
}

export function honestCounts(filters: LibraryItem[], effects: LibraryItem[]) {
  return {
    filterCount: filters.length,
    effectCount: effects.length,
    totalCount: filters.length + effects.length,
    categoryCount: buildCategories([...filters, ...effects]).length,
  };
}

const thumbnailCache = new Map<string, string>();

export function thumbnailCacheKey(item: LibraryItem, settings: SettingsValues): string {
  return `${item.id}:${JSON.stringify(settings)}`;
}

export function invalidateThumbnailCache(itemId?: string): void {
  if (!itemId) {
    thumbnailCache.clear();
    return;
  }
  for (const key of [...thumbnailCache.keys()]) {
    if (key.startsWith(`${itemId}:`)) thumbnailCache.delete(key);
  }
}

const VERTEX_SHADER = `
attribute vec2 a_pos;
varying vec2 v_uv;
void main() {
  v_uv = a_pos * 0.5 + 0.5;
  gl_Position = vec4(a_pos, 0.0, 1.0);
}
`;

export interface ThumbnailOptions {
  size?: number;
  settings?: SettingsValues;
  source?: TexImageSource;
}

export function renderThumbnail(item: LibraryItem, opts: ThumbnailOptions = {}): string | null {
  const size = opts.size ?? 192;
  const settings = opts.settings ?? DEFAULT_SETTINGS;
  const key = thumbnailCacheKey(item, settings);
  const cached = thumbnailCache.get(key);
  if (cached) return cached;
  if (typeof document === 'undefined') return null;

  const canvas = document.createElement('canvas');
  canvas.width = size;
  canvas.height = size;
  const gl = canvas.getContext('webgl', { preserveDrawingBuffer: true }) as WebGLRenderingContext | null;
  if (!gl) return null;

  const compile = (type: number, src: string): WebGLShader | null => {
    const sh = gl.createShader(type);
    if (!sh) return null;
    gl.shaderSource(sh, src);
    gl.compileShader(sh);
    if (!gl.getShaderParameter(sh, gl.COMPILE_STATUS)) {
      console.warn(`[ApexStudio] Shader compile failed for ${item.id}:`, gl.getShaderInfoLog(sh));
      gl.deleteShader(sh);
      return null;
    }
    return sh;
  };

  const vs = compile(gl.VERTEX_SHADER, VERTEX_SHADER);
  const fs = compile(gl.FRAGMENT_SHADER, applySettingsToShader(item.fragmentShader, settings));
  if (!vs || !fs) return null;

  const program = gl.createProgram();
  if (!program) return null;
  gl.attachShader(program, vs);
  gl.attachShader(program, fs);
  gl.linkProgram(program);
  if (!gl.getProgramParameter(program, gl.LINK_STATUS)) {
    console.warn(`[ApexStudio] Program link failed for ${item.id}:`, gl.getProgramInfoLog(program));
    return null;
  }
  gl.useProgram(program);

  const buffer = gl.createBuffer();
  gl.bindBuffer(gl.ARRAY_BUFFER, buffer);
  gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 1, -1, -1, 1, 1, 1]), gl.STATIC_DRAW);
  const aPos = gl.getAttribLocation(program, 'a_pos');
  gl.enableVertexAttribArray(aPos);
  gl.vertexAttribPointer(aPos, 2, gl.FLOAT, false, 0, 0);

  const tex = gl.createTexture();
  gl.activeTexture(gl.TEXTURE0);
  gl.bindTexture(gl.TEXTURE_2D, tex);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR);
  gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.LINEAR);
  if (opts.source) {
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, opts.source);
  } else {
    const grad = document.createElement('canvas');
    grad.width = 256;
    grad.height = 256;
    const ctx = grad.getContext('2d');
    if (ctx) {
      const g = ctx.createLinearGradient(0, 0, 256, 256);
      g.addColorStop(0, '#f6c453');
      g.addColorStop(0.5, '#e4572e');
      g.addColorStop(1, '#29335c');
      ctx.fillStyle = g;
      ctx.fillRect(0, 0, 256, 256);
      ctx.fillStyle = '#ffffff';
      ctx.beginPath();
      ctx.arc(128, 110, 46, 0, Math.PI * 2);
      ctx.fill();
    }
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, gl.RGBA, gl.UNSIGNED_BYTE, grad);
  }

  const animated = item.isAnimated || item.uniforms.includes('u_time');
  const u = (name: string) => gl.getUniformLocation(program, name);
  gl.uniform1i(u('u_tex'), 0);
  gl.uniform2f(u('u_texel'), 1 / size, 1 / size);
  gl.uniform1f(u('u_strength'), 1);
  gl.uniform1f(u('u_time'), animated ? 1 : 0);
  gl.uniform1f(u('u_brightness'), settings.brightness);
  gl.uniform1f(u('u_contrast'), settings.contrast);
  gl.uniform1f(u('u_saturation'), settings.saturation);
  gl.uniform1f(u('u_bypass'), 0);

  gl.viewport(0, 0, size, size);
  gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);

  const url = canvas.toDataURL('image/png');
  thumbnailCache.set(key, url);
  return url;
}

export function accessibilityLabel(item: LibraryItem): string {
  const kind = item.isAnimated || item.uniforms.includes('u_time') ? 'animated effect' : 'filter';
  return `${item.name}, ${kind}, category ${item.category.replaceAll('_', ' ')}${isItemNew(item) ? ', new' : ''}`;
}

export type PerformanceTier = 'low' | 'medium' | 'high';

export function shaderComplexity(item: LibraryItem): 'light' | 'medium' | 'heavy' {
  const src = item.fragmentShader;
  const loops = (src.match(/\bfor\s*\(/g) ?? []).length;
  const samples = (src.match(/texture2D/g) ?? []).length;
  if (loops >= 2 || samples >= 9 || item.byteSize > 1500) return 'heavy';
  if (loops >= 1 || samples >= 5 || item.byteSize > 1000) return 'medium';
  return 'light';
}

export function performanceWarning(item: LibraryItem, tier: PerformanceTier): string | null {
  const c = shaderComplexity(item);
  if (tier === 'low' && c !== 'light') return `${item.name} is a ${c} shader and may run slowly on this device.`;
  if (tier === 'medium' && c === 'heavy') return `${item.name} is a heavy shader; preview may drop frames.`;
  return null;
}

export function validateShaderSource(item: LibraryItem): { ok: boolean; errors: string[] } {
  const errors: string[] = [];
  const allowed = ['u_tex', 'u_texel', 'u_strength', 'u_time', 'u_brightness', 'u_contrast', 'u_saturation', 'u_bypass'];
  const declared = [...item.fragmentShader.matchAll(/uniform\s+\w+\s+(u_\w+)\s*;/g)].map((m) => m[1]);
  for (const name of declared) {
    if (!allowed.includes(name)) errors.push(`Disallowed uniform: ${name}`);
  }
  if (!item.fragmentShader.includes('gl_FragColor')) errors.push('Missing gl_FragColor output');
  if (!item.fragmentShader.includes('v_uv')) errors.push('Missing v_uv varying');
  if (/TODO|placeholder|\.\.\./.test(item.fragmentShader)) errors.push('Contains placeholder/TODO');
  return { ok: errors.length === 0, errors };
}

export const FALLBACK_SHADER = `precision mediump float;
varying vec2 v_uv;
uniform sampler2D u_tex;
uniform float u_bypass;
void main() {
  gl_FragColor = texture2D(u_tex, v_uv);
}
`;
