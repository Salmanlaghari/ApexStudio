export interface ShaderFilter {
  id: string;
  name: string;
  category: string;
  uniforms: string[];
  fragmentShader: string;
  byteSize: number;
}

const H = `precision mediump float;
varying vec2 v_uv;
uniform sampler2D u_tex;
uniform vec2 u_texel;
uniform float u_strength;
uniform float u_time;
uniform float u_brightness;
uniform float u_contrast;
uniform float u_saturation;
uniform float u_bypass;
vec3 grade(vec3 c){
  c+=u_brightness;
  c=(c-0.5)*u_contrast+0.5;
  float l=dot(c,vec3(0.299,0.587,0.114));
  return clamp(mix(vec3(l),c,u_saturation),0.0,1.0);
}
float lum(vec3 c){return dot(c,vec3(0.299,0.587,0.114));}
float rnd(vec2 p){return fract(sin(dot(p,vec2(12.9898,78.233)))*43758.5453);}
`;

const U_BASE = ['u_tex', 'u_texel', 'u_strength', 'u_brightness', 'u_contrast', 'u_saturation', 'u_bypass'];
const U_TIME = ['u_tex', 'u_texel', 'u_strength', 'u_time', 'u_brightness', 'u_contrast', 'u_saturation', 'u_bypass'];

const RAW: Omit<ShaderFilter, 'byteSize'>[] = [
  // === CINEMATIC_2 (5) ===
  {
    id: 'noir_shadow_crush',
    name: 'Noir Shadow Crush',
    category: 'cinematic_2',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);float cr=smoothstep(0.14,0.86,l);vec3 c=mix(vec3(cr),b.rgb*cr*1.3,0.35);c*=smoothstep(1.0,0.28,distance(v_uv,vec2(0.5)));gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'desert_mirage_heat',
    name: 'Desert Mirage Heat',
    category: 'cinematic_2',
    uniforms: U_TIME,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float shim=sin(v_uv.y*45.0+u_time*5.0)*0.0025*u_strength;vec3 c=texture2D(u_tex,clamp(v_uv+vec2(shim,0.0),0.0,1.0)).rgb;c=vec3(pow(c.r,0.85)*1.12,pow(c.g,0.95)*1.02,pow(c.b,1.25)*0.82);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'arctic_frost_grade',
    name: 'Arctic Frost Grade',
    category: 'cinematic_2',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 c=b.rgb*vec3(0.84,0.96,1.16)+vec3(0.02,0.05,0.10);c=mix(c,vec3(lum(c))*vec3(0.88,0.98,1.12),0.3);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'emerald_night_cinema',
    name: 'Emerald Night Cinema',
    category: 'cinematic_2',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);vec3 sh=vec3(0.02,0.18,0.14);vec3 c=mix(sh,b.rgb*vec3(0.88,1.08,0.95),smoothstep(0.05,0.75,l));gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'crimson_drama_lut',
    name: 'Crimson Drama',
    category: 'cinematic_2',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);vec3 c=b.rgb*vec3(1.18,0.86,0.88);c=mix(vec3(0.14,0.02,0.04),c,smoothstep(0.08,0.9,l));gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },

  // === BLACK_AND_WHITE (5) ===
  {
    id: 'high_contrast_mono',
    name: 'High Contrast Mono',
    category: 'black_and_white',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=smoothstep(0.18,0.82,lum(b.rgb));gl_FragColor=vec4(grade(mix(b.rgb,vec3(l),u_strength)),b.a);}`,
  },
  {
    id: 'silver_gelatin_print',
    name: 'Silver Gelatin Print',
    category: 'black_and_white',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=dot(b.rgb,vec3(0.22,0.70,0.08));l=pow(l,0.92);vec3 c=vec3(l)*vec3(1.01,1.0,0.97);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'infrared_mono_glow',
    name: 'Infrared Mono',
    category: 'black_and_white',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float ir=clamp(b.r*0.6+b.g*0.8-b.b*0.4,0.0,1.0);ir=smoothstep(0.05,0.92,ir);gl_FragColor=vec4(grade(mix(b.rgb,vec3(ir),u_strength)),b.a);}`,
  },
  {
    id: 'charcoal_sketch_mono',
    name: 'Charcoal Mono',
    category: 'black_and_white',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);float e=abs(l-lum(texture2D(u_tex,v_uv+u_texel*2.0).rgb))*4.0;float ch=clamp(l-e*0.7,0.0,1.0);gl_FragColor=vec4(grade(mix(b.rgb,vec3(ch),u_strength)),b.a);}`,
  },
  {
    id: 'newspaper_dither_mono',
    name: 'Newspaper Mono',
    category: 'black_and_white',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);vec2 p=floor(v_uv/max(u_texel,vec2(0.0001)));float d=mod(p.x+p.y,2.0)*0.15-0.075;float m=step(0.5,l+d);vec3 c=mix(vec3(0.14,0.13,0.12),vec3(0.92,0.90,0.86),m);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },

  // === COLOUR_POP (5) ===
  {
    id: 'selective_crimson_pop',
    name: 'Selective Crimson Pop',
    category: 'colour_pop',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);float redMask=smoothstep(0.12,0.35,b.r-max(b.g,b.b));vec3 c=mix(vec3(l),b.rgb*1.15,redMask);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'cyan_hue_isolation',
    name: 'Cyan Hue Isolation',
    category: 'colour_pop',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);float mask=smoothstep(0.08,0.28,min(b.g,b.b)-b.r);vec3 c=mix(vec3(l),b.rgb*1.2,mask);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'smart_vibrance_mask',
    name: 'Smart Vibrance Mask',
    category: 'colour_pop',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float mx=max(b.r,max(b.g,b.b));float mn=min(b.r,min(b.g,b.b));float sat=mx-mn;float boost=1.0+(1.0-sat)*0.85;vec3 c=mix(vec3(lum(b.rgb)),b.rgb,boost);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'skin_tone_protect',
    name: 'Skin-Tone Protect',
    category: 'colour_pop',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float skin=smoothstep(0.05,0.22,b.r-b.b)*step(b.g,b.r);vec3 bg=mix(vec3(lum(b.rgb)),b.rgb*vec3(0.85,0.95,1.15),0.4);vec3 c=mix(bg,b.rgb*1.05,skin);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'azure_sky_enhance',
    name: 'Azure Sky Enhance',
    category: 'colour_pop',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float sky=smoothstep(0.05,0.3,b.b-b.r)*(1.0-v_uv.y);vec3 c=mix(b.rgb,b.rgb*vec3(0.85,0.98,1.25),sky);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },

  // === NATURE (5) ===
  {
    id: 'lush_forest_canopy',
    name: 'Lush Forest Canopy',
    category: 'nature',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float gMask=smoothstep(0.0,0.2,b.g-b.r*0.7);vec3 c=mix(b.rgb,b.rgb*vec3(0.88,1.18,0.92),gMask);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'deep_ocean_current',
    name: 'Deep Ocean Current',
    category: 'nature',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 c=b.rgb*vec3(0.75,1.02,1.18)+vec3(0.0,0.04,0.08);c=pow(c,vec3(1.05,0.98,0.92));gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'horizon_sunset_warmth',
    name: 'Horizon Sunset Warmth',
    category: 'nature',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 grad=mix(vec3(1.18,0.78,0.55),vec3(0.95,0.72,1.05),v_uv.y);vec3 c=b.rgb*grad;gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'autumn_maple_leaves',
    name: 'Autumn Maple Leaves',
    category: 'nature',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 c=b.rgb;c.r=mix(c.r,c.r+c.g*0.35,0.65);c.g*=0.88;c.b*=0.72;gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'alpine_snow_bright',
    name: 'Alpine Snow Bright',
    category: 'nature',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);vec3 c=b.rgb+smoothstep(0.55,0.95,l)*vec3(0.12,0.15,0.20);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },

  // === PORTRAIT (5) ===
  {
    id: 'edge_aware_skin_smooth',
    name: 'Edge-Aware Skin Smooth',
    category: 'portrait',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 s1=texture2D(u_tex,v_uv+vec2(u_texel.x*2.0,0.0)).rgb;vec3 s2=texture2D(u_tex,v_uv-vec2(u_texel.x*2.0,0.0)).rgb;vec3 s3=texture2D(u_tex,v_uv+vec2(0.0,u_texel.y*2.0)).rgb;vec3 s4=texture2D(u_tex,v_uv-vec2(0.0,u_texel.y*2.0)).rgb;vec3 avg=(s1+s2+s3+s4)*0.25;float diff=length(b.rgb-avg);float w=smoothstep(0.15,0.02,diff);vec3 c=mix(b.rgb,avg,w*0.85);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'eye_sparkle_clarity',
    name: 'Eye Sparkle Clarity',
    category: 'portrait',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 blur=(texture2D(u_tex,v_uv+u_texel*1.5).rgb+texture2D(u_tex,v_uv-u_texel*1.5).rgb)*0.5;vec3 sharp=b.rgb+(b.rgb-blur)*1.4;gl_FragColor=vec4(grade(mix(b.rgb,sharp,u_strength)),b.a);}`,
  },
  {
    id: 'warm_peach_skin',
    name: 'Warm Peach Skin',
    category: 'portrait',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 c=b.rgb*vec3(1.08,1.01,0.93)+vec3(0.03,0.01,0.0);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'cool_porcelain_skin',
    name: 'Cool Porcelain Skin',
    category: 'portrait',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 c=b.rgb*vec3(0.96,1.0,1.07)+vec3(0.01,0.02,0.04);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'studio_beauty_matte',
    name: 'Studio Beauty Matte',
    category: 'portrait',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 c=b.rgb*0.9+0.06;c=mix(c,smoothstep(0.0,1.0,c),0.35);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },

  // === FOOD_AND_PRODUCT (5) ===
  {
    id: 'appetising_warm_plate',
    name: 'Appetising Warm Plate',
    category: 'food_and_product',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 c=mix(vec3(lum(b.rgb)),b.rgb,1.25)*vec3(1.10,1.03,0.88);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'fresh_crisp_produce',
    name: 'Fresh Crisp Produce',
    category: 'food_and_product',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 lap=b.rgb-texture2D(u_tex,v_uv+u_texel).rgb;vec3 c=b.rgb+lap*0.8;c=mix(vec3(lum(c)),c,1.2);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'glossy_studio_product',
    name: 'Glossy Studio Product',
    category: 'food_and_product',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);vec3 c=b.rgb+pow(l,4.0)*0.28;c=(c-0.5)*1.12+0.5;gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'matte_minimal_product',
    name: 'Matte Minimal Product',
    category: 'food_and_product',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 c=b.rgb*0.88+0.07;c=mix(vec3(lum(c)),c,0.85);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'vibrant_pack_pop',
    name: 'Vibrant Pack Pop',
    category: 'food_and_product',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 c=pow(b.rgb,vec3(0.9));c=mix(vec3(lum(c)),c,1.35);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },

  // === ARCHITECTURE (5) ===
  {
    id: 'perspective_shade_lines',
    name: 'Perspective Shade',
    category: 'architecture',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float grad=mix(0.88,1.12,v_uv.y);vec3 c=b.rgb*grad;c=(c-0.5)*1.15+0.5;gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'raw_concrete_texture',
    name: 'Raw Concrete Texture',
    category: 'architecture',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float n=(rnd(v_uv*300.0)-0.5)*0.08;vec3 c=mix(b.rgb,vec3(lum(b.rgb)),0.55)+n;gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'glass_reflection_boost',
    name: 'Glass Reflection Boost',
    category: 'architecture',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float sheen=smoothstep(0.4,0.9,lum(b.rgb))*0.25;vec3 c=b.rgb*vec3(0.92,0.98,1.08)+vec3(0.6,0.85,1.0)*sheen;gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'brick_masonry_detail',
    name: 'Brick Masonry Detail',
    category: 'architecture',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 n=(texture2D(u_tex,v_uv+u_texel).rgb+texture2D(u_tex,v_uv-u_texel).rgb)*0.5;vec3 c=b.rgb+(b.rgb-n)*2.2;c*=vec3(1.06,0.98,0.92);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'minimal_white_gallery',
    name: 'Minimal White Gallery',
    category: 'architecture',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 c=mix(b.rgb,vec3(1.0),0.14);c=mix(vec3(lum(c)),c,0.75);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },

  // === NIGHT_AND_LOWLIGHT (5) ===
  {
    id: 'lowlight_denoise_feel',
    name: 'Lowlight Denoise',
    category: 'night_and_lowlight',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 avg=(texture2D(u_tex,v_uv+u_texel).rgb+texture2D(u_tex,v_uv-u_texel).rgb+texture2D(u_tex,v_uv+vec2(u_texel.x,-u_texel.y)).rgb+texture2D(u_tex,v_uv+vec2(-u_texel.x,u_texel.y)).rgb)*0.25;vec3 c=mix(b.rgb,avg,0.65)+0.04;gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'night_shadow_lift',
    name: 'Night Shadow Lift',
    category: 'night_and_lowlight',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 c=pow(b.rgb,vec3(0.68));gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'after_hours_neon_night',
    name: 'Neon Night City',
    category: 'night_and_lowlight',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);vec3 c=b.rgb*vec3(0.85,0.92,1.25)+pow(l,3.0)*vec3(0.9,0.2,0.8)*0.45;gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'silver_moonlight_tint',
    name: 'Silver Moonlight',
    category: 'night_and_lowlight',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);vec3 c=mix(vec3(l)*vec3(0.75,0.88,1.18),b.rgb,0.35);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'starry_sky_sparkle',
    name: 'Starry Overlay',
    category: 'night_and_lowlight',
    uniforms: U_TIME,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float star=step(0.996,rnd(floor(v_uv*240.0)))*(0.6+0.4*sin(u_time*4.0+v_uv.x*50.0));vec3 c=b.rgb*vec3(0.85,0.9,1.1)+vec3(star)*0.9;gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },

  // === RETRO_FILM (5) ===
  {
    id: 'seventies_warm_kodak',
    name: '70s Warm Film',
    category: 'retro_film',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 c=b.rgb*vec3(1.12,1.01,0.78)+vec3(0.05,0.03,0.0);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'eighties_chrome_vivid',
    name: '80s Chrome Vivid',
    category: 'retro_film',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 c=smoothstep(0.05,0.95,b.rgb);c=mix(vec3(lum(c)),c,1.25)*vec3(1.04,0.98,1.08);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'nineties_camcorder_tape',
    name: '90s Camcorder',
    category: 'retro_film',
    uniforms: U_TIME,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec2 o=vec2(u_texel.x*3.0,0.0);vec3 c=vec3(texture2D(u_tex,v_uv+o).r,b.g,texture2D(u_tex,v_uv-o).b);c*=0.92+0.08*sin(v_uv.y*220.0+u_time*10.0);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'instant_print_frame',
    name: 'Instant Print Frame',
    category: 'retro_film',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float bx=step(0.06,v_uv.x)*step(v_uv.x,0.94);float by=step(0.14,v_uv.y)*step(v_uv.y,0.94);float inFrame=bx*by;vec3 photo=b.rgb*vec3(1.04,0.98,0.90)+0.03;vec3 c=mix(vec3(0.95,0.94,0.91),photo,inFrame);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'expired_film_shift',
    name: 'Expired Film Shift',
    category: 'retro_film',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 c=vec3(b.r*0.95+0.08,b.g*1.08+0.04,b.b*0.88+0.09);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },

  // === ABSTRACT_COLOUR (5) ===
  {
    id: 'prism_gradient_wash',
    name: 'Prism Gradient Wash',
    category: 'abstract_colour',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 wash=0.5+0.5*cos(v_uv.xyx*3.0+vec3(0.0,2.0,4.0));vec3 c=mix(b.rgb,b.rgb*wash*1.5,0.6);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'colour_block_poster',
    name: 'Colour-Block Poster',
    category: 'abstract_colour',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);vec3 c=l<0.25?vec3(0.1,0.1,0.35):l<0.5?vec3(0.85,0.2,0.35):l<0.75?vec3(0.95,0.7,0.15):vec3(0.95,0.95,0.85);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'solarise_sabattier',
    name: 'Solarise Sabattier',
    category: 'abstract_colour',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 c=abs(b.rgb-0.5)*2.0;gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'rgb_channel_swap',
    name: 'RGB Channel Swap',
    category: 'abstract_colour',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 c=b.bgr;gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'false_colour_thermal',
    name: 'False Colour Thermal',
    category: 'abstract_colour',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);vec3 c=0.5+0.5*cos(6.2831*(l*0.75+vec3(0.6,0.3,0.0)));gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
];

export const BATCH_02_FILTERS: ShaderFilter[] = RAW.map((f) => ({
  ...f,
  byteSize: new TextEncoder().encode(f.fragmentShader).length,
}));
