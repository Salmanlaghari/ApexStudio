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
  // === CINEMATIC (5) ===
  {
    id: 'amber_azure_split',
    name: 'Amber Azure Split',
    category: 'cinematic',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);vec3 sh=b.rgb*vec3(0.65,0.92,1.18);vec3 hi=b.rgb*vec3(1.18,0.95,0.72);vec3 c=mix(sh,hi,smoothstep(0.18,0.82,l));gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'silver_bleach_bypass',
    name: 'Silver Bleach Bypass',
    category: 'cinematic',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);vec3 ov=mix(2.0*b.rgb*l,1.0-2.0*(1.0-b.rgb)*(1.0-l),step(0.5,l));vec3 c=mix(b.rgb,ov,0.65);c=mix(vec3(lum(c)),c,0.75);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'deep_slate_shadows',
    name: 'Deep Slate Shadows',
    category: 'cinematic',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);vec3 c=b.rgb+vec3(0.02,0.08,0.12)*(1.0-smoothstep(0.0,0.45,l));c*=smoothstep(1.05,0.3,distance(v_uv,vec2(0.5)));gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'golden_hour_rolloff',
    name: 'Golden Hour Rolloff',
    category: 'cinematic',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 c=b.rgb/(b.rgb+vec3(0.28));c*=1.28;c.r*=1.12;c.g*=1.02;c.b*=0.86;gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'filmic_s_curve',
    name: 'Filmic S-Curve',
    category: 'cinematic',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 x=b.rgb;vec3 c=x*x*(3.0-2.0*x);c=mix(c,pow(c,vec3(0.95,1.0,1.06)),0.5);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },

  // === VINTAGE (5) ===
  {
    id: 'warm_sepia_fade',
    name: 'Warm Sepia Fade',
    category: 'vintage',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);vec3 sep=vec3(l*1.08,l*0.86,l*0.64)+vec3(0.06,0.04,0.02);gl_FragColor=vec4(grade(mix(b.rgb,sep,u_strength)),b.a);}`,
  },
  {
    id: 'faded_matte_print',
    name: 'Faded Matte Print',
    category: 'vintage',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 c=b.rgb*0.82+vec3(0.11,0.10,0.12);c=pow(c,vec3(1.05,0.98,0.92));gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'parchment_paper',
    name: 'Parchment Paper',
    category: 'vintage',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float n=rnd(floor(v_uv/max(u_texel,vec2(0.0001))*0.5));vec3 paper=vec3(0.92,0.85,0.70)*(0.9+0.1*n);vec3 c=mix(vec3(lum(b.rgb)),b.rgb,0.4)*paper;gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'retro_chrome_slide',
    name: 'Retro Chrome Slide',
    category: 'vintage',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 c=b.rgb;c.r=smoothstep(0.04,0.96,c.r);c.g=pow(c.g,0.92);c.b=mix(c.b,1.0-c.r,0.12);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'aged_album_photo',
    name: 'Aged Album Photo',
    category: 'vintage',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float d=distance(v_uv,vec2(0.5));vec3 c=b.rgb*vec3(1.05,0.96,0.82);c=mix(c,vec3(0.35,0.28,0.20),smoothstep(0.35,0.85,d)*0.55);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },

  // === NEON (5) ===
  {
    id: 'neon_sobel_glow',
    name: 'Neon Sobel Glow',
    category: 'neon',
    uniforms: U_TIME,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l1=lum(texture2D(u_tex,v_uv+vec2(u_texel.x,0.0)).rgb);float l2=lum(texture2D(u_tex,v_uv-vec2(u_texel.x,0.0)).rgb);float l3=lum(texture2D(u_tex,v_uv+vec2(0.0,u_texel.y)).rgb);float l4=lum(texture2D(u_tex,v_uv-vec2(0.0,u_texel.y)).rgb);float e=clamp(length(vec2(l1-l2,l3-l4))*3.0,0.0,1.0);vec3 col=0.5+0.5*cos(u_time*1.5+v_uv.xyx+vec3(0.0,2.1,4.2));vec3 c=mix(b.rgb*0.18,col*1.5,e);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'neon_tube_outline',
    name: 'Neon Tube Outline',
    category: 'neon',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 lap=4.0*b.rgb-texture2D(u_tex,v_uv+vec2(u_texel.x,0.0)).rgb-texture2D(u_tex,v_uv-vec2(u_texel.x,0.0)).rgb-texture2D(u_tex,v_uv+vec2(0.0,u_texel.y)).rgb-texture2D(u_tex,v_uv-vec2(0.0,u_texel.y)).rgb;vec3 c=b.rgb*0.25+abs(lap)*vec3(0.2,1.8,2.2)*2.0;gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'cyber_wire_grid',
    name: 'Cyber Wire Grid',
    category: 'neon',
    uniforms: U_TIME,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec2 g=abs(fract(v_uv*18.0-vec2(0.0,u_time*0.4))-0.5);float line=smoothstep(0.46,0.49,max(g.x,g.y));vec3 c=b.rgb*vec3(0.7,0.9,1.2)+line*vec3(0.0,0.95,1.0)*0.75;gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'laser_horizon_scan',
    name: 'Laser Horizon Scan',
    category: 'neon',
    uniforms: U_TIME,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float pos=fract(0.5+u_time*0.25);float beam=exp(-abs(v_uv.y-pos)*45.0);vec3 c=b.rgb*vec3(0.85,0.75,1.15)+beam*vec3(1.0,0.15,0.75)*1.2;gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'ultraviolet_blacklight',
    name: 'Ultraviolet Blacklight',
    category: 'neon',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);vec3 uvCol=mix(vec3(0.08,0.0,0.22),vec3(0.45,0.15,1.0),l);uvCol+=pow(l,3.0)*vec3(0.0,1.0,0.9);gl_FragColor=vec4(grade(mix(b.rgb,uvCol,u_strength)),b.a);}`,
  },

  // === GLITCH (5) ===
  {
    id: 'chromatic_rgb_split',
    name: 'Chromatic RGB Split',
    category: 'glitch',
    uniforms: U_TIME,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec2 off=vec2(u_texel.x*10.0*(0.6+0.4*sin(u_time*8.0)),0.0);float r=texture2D(u_tex,v_uv+off).r;float g=b.g;float bl=texture2D(u_tex,v_uv-off).b;gl_FragColor=vec4(grade(mix(b.rgb,vec3(r,g,bl),u_strength)),b.a);}`,
  },
  {
    id: 'block_slice_shift',
    name: 'Block Slice Shift',
    category: 'glitch',
    uniforms: U_TIME,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float row=floor(v_uv.y*16.0);float n=rnd(vec2(row,floor(u_time*6.0)));float shift=(n-0.5)*0.08*step(0.65,n);vec3 c=texture2D(u_tex,vec2(fract(v_uv.x+shift),v_uv.y)).rgb;gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'scanline_tear_crt',
    name: 'Scanline Tear CRT',
    category: 'glitch',
    uniforms: U_TIME,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float tear=sin(v_uv.y*90.0+u_time*12.0)*0.012;vec3 c=texture2D(u_tex,clamp(v_uv+vec2(tear,0.0),0.0,1.0)).rgb;c*=0.85+0.15*sin(v_uv.y/max(u_texel.y,0.0001)*2.0);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'pixel_sort_streak',
    name: 'Pixel Sort Streak',
    category: 'glitch',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 c=b.rgb;if(lum(c)>0.55){vec3 s1=texture2D(u_tex,v_uv+vec2(0.0,u_texel.y*8.0)).rgb;vec3 s2=texture2D(u_tex,v_uv+vec2(0.0,u_texel.y*16.0)).rgb;c=max(c,max(s1,s2));}gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'datamosh_block_echo',
    name: 'Datamosh Block Echo',
    category: 'glitch',
    uniforms: U_TIME,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec2 blk=floor(v_uv*24.0)/24.0;vec2 mv=vec2(rnd(blk+floor(u_time*4.0))-0.5,rnd(blk.yx)-0.5)*0.06;vec3 c=texture2D(u_tex,clamp(v_uv+mv,0.0,1.0)).rgb;gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },

  // === BLUR (5) ===
  {
    id: 'soft_gaussian_9',
    name: 'Soft Gaussian',
    category: 'blur',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec2 t=u_texel*2.5;vec3 c=b.rgb*0.24+(texture2D(u_tex,v_uv+vec2(t.x,0.0)).rgb+texture2D(u_tex,v_uv-vec2(t.x,0.0)).rgb+texture2D(u_tex,v_uv+vec2(0.0,t.y)).rgb+texture2D(u_tex,v_uv-vec2(0.0,t.y)).rgb)*0.12+(texture2D(u_tex,v_uv+t).rgb+texture2D(u_tex,v_uv-t).rgb+texture2D(u_tex,v_uv+vec2(t.x,-t.y)).rgb+texture2D(u_tex,v_uv+vec2(-t.x,t.y)).rgb)*0.07;gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'uniform_box_blur',
    name: 'Uniform Box Blur',
    category: 'blur',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 acc=vec3(0.0);for(int x=-1;x<=1;x++){for(int y=-1;y<=1;y++){acc+=texture2D(u_tex,v_uv+vec2(float(x),float(y))*u_texel*3.0).rgb;}}gl_FragColor=vec4(grade(mix(b.rgb,acc/9.0,u_strength)),b.a);}`,
  },
  {
    id: 'horizontal_motion_blur',
    name: 'Horizontal Motion Blur',
    category: 'blur',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 acc=vec3(0.0);for(int i=-3;i<=3;i++){acc+=texture2D(u_tex,clamp(v_uv+vec2(float(i)*u_texel.x*3.5,0.0),0.0,1.0)).rgb;}gl_FragColor=vec4(grade(mix(b.rgb,acc/7.0,u_strength)),b.a);}`,
  },
  {
    id: 'miniature_tilt_shift',
    name: 'Miniature Tilt-Shift',
    category: 'blur',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float amt=smoothstep(0.12,0.42,abs(v_uv.y-0.5));vec2 t=u_texel*4.0*amt;vec3 bl=(texture2D(u_tex,v_uv+t).rgb+texture2D(u_tex,v_uv-t).rgb+texture2D(u_tex,v_uv+vec2(t.x,-t.y)).rgb+texture2D(u_tex,v_uv+vec2(-t.x,t.y)).rgb)*0.25;gl_FragColor=vec4(grade(mix(b.rgb,bl,u_strength)),b.a);}`,
  },
  {
    id: 'hex_bokeh_disc',
    name: 'Hex Bokeh Disc',
    category: 'blur',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 acc=b.rgb;for(int i=0;i<6;i++){float a=float(i)*1.0472;vec2 o=vec2(cos(a),sin(a))*u_texel*5.0;acc+=texture2D(u_tex,clamp(v_uv+o,0.0,1.0)).rgb;}gl_FragColor=vec4(grade(mix(b.rgb,acc/7.0,u_strength)),b.a);}`,
  },

  // === DISTORTION (5) ===
  {
    id: 'wide_barrel_lens',
    name: 'Wide Barrel Lens',
    category: 'distortion',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec2 p=v_uv*2.0-1.0;float r2=dot(p,p);vec2 uv=(p*(1.0+0.25*r2*u_strength))*0.5+0.5;vec3 c=texture2D(u_tex,clamp(uv,0.0,1.0)).rgb;gl_FragColor=vec4(grade(c),b.a);}`,
  },
  {
    id: 'fisheye_bubble',
    name: 'Fisheye Bubble',
    category: 'distortion',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec2 p=v_uv-0.5;float r=length(p);float a=atan(p.y,p.x);float nr=pow(r*2.0,mix(1.0,0.65,u_strength))*0.5;vec2 uv=vec2(cos(a),sin(a))*nr+0.5;gl_FragColor=vec4(grade(texture2D(u_tex,clamp(uv,0.0,1.0)).rgb),b.a);}`,
  },
  {
    id: 'vortex_swirl',
    name: 'Vortex Swirl',
    category: 'distortion',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec2 p=v_uv-0.5;float r=length(p);float ang=atan(p.y,p.x)+(1.0-smoothstep(0.0,0.5,r))*2.5*u_strength;vec2 uv=vec2(cos(ang),sin(ang))*r+0.5;gl_FragColor=vec4(grade(texture2D(u_tex,clamp(uv,0.0,1.0)).rgb),b.a);}`,
  },
  {
    id: 'liquid_sine_wave',
    name: 'Liquid Sine Wave',
    category: 'distortion',
    uniforms: U_TIME,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec2 uv=v_uv+vec2(sin(v_uv.y*20.0+u_time*4.0),cos(v_uv.x*20.0+u_time*3.0))*0.015*u_strength;gl_FragColor=vec4(grade(texture2D(u_tex,clamp(uv,0.0,1.0)).rgb),b.a);}`,
  },
  {
    id: 'quad_mirror_prism',
    name: 'Quad Mirror Prism',
    category: 'distortion',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec2 m=abs(v_uv-0.5)*2.0;vec2 uv=mix(v_uv,m*0.5,u_strength);gl_FragColor=vec4(grade(texture2D(u_tex,clamp(uv,0.0,1.0)).rgb),b.a);}`,
  },

  // === DUOTONE (5) ===
  {
    id: 'crimson_cobalt_duo',
    name: 'Crimson Cobalt Duo',
    category: 'duotone',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);vec3 c=mix(vec3(0.08,0.12,0.45),vec3(0.95,0.22,0.32),l);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'emerald_gold_duo',
    name: 'Emerald Gold Duo',
    category: 'duotone',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=smoothstep(0.1,0.9,lum(b.rgb));vec3 c=mix(vec3(0.04,0.28,0.22),vec3(0.98,0.82,0.28),l);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'plum_peach_duo',
    name: 'Plum Peach Duo',
    category: 'duotone',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=pow(lum(b.rgb),0.85);vec3 c=mix(vec3(0.24,0.06,0.30),vec3(1.0,0.72,0.58),l);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'obsidian_mint_duo',
    name: 'Obsidian Mint Duo',
    category: 'duotone',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);vec3 c=mix(vec3(0.04,0.06,0.08),vec3(0.42,0.96,0.78),l*l*(3.0-2.0*l));gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'indigo_amber_tritone',
    name: 'Indigo Amber Tritone',
    category: 'duotone',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);vec3 c=l<0.5?mix(vec3(0.06,0.05,0.28),vec3(0.55,0.20,0.52),l*2.0):mix(vec3(0.55,0.20,0.52),vec3(1.0,0.78,0.30),(l-0.5)*2.0);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },

  // === GRAIN (5) ===
  {
    id: 'organic_35mm_grain',
    name: 'Organic 35mm Grain',
    category: 'grain',
    uniforms: U_TIME,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float n=(rnd(v_uv*400.0+fract(u_time))-0.5)*0.18*u_strength;gl_FragColor=vec4(grade(clamp(b.rgb+n,0.0,1.0)),b.a);}`,
  },
  {
    id: 'coarse_iso_noise',
    name: 'Coarse ISO Noise',
    category: 'grain',
    uniforms: U_TIME,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 n=vec3(rnd(v_uv+u_time),rnd(v_uv*1.3+u_time),rnd(v_uv*1.7+u_time))-0.5;gl_FragColor=vec4(grade(clamp(b.rgb+n*0.22*u_strength,0.0,1.0)),b.a);}`,
  },
  {
    id: 'dust_and_scratches',
    name: 'Dust & Scratches',
    category: 'grain',
    uniforms: U_TIME,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float scratch=step(0.996,rnd(vec2(floor(v_uv.x*220.0),floor(u_time*5.0))));float dust=step(0.994,rnd(v_uv*180.0+floor(u_time*3.0)));vec3 c=b.rgb+vec3(scratch*0.5+dust*0.4)*u_strength;gl_FragColor=vec4(grade(clamp(c,0.0,1.0)),b.a);}`,
  },
  {
    id: 'tv_static_snow',
    name: 'TV Static Snow',
    category: 'grain',
    uniforms: U_TIME,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float s=rnd(floor(v_uv/max(u_texel,vec2(0.0001)))+fract(u_time*17.0));vec3 c=mix(b.rgb,vec3(s),0.32*u_strength);gl_FragColor=vec4(grade(c),b.a);}`,
  },
  {
    id: 'ink_stipple_grain',
    name: 'Ink Stipple Grain',
    category: 'grain',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);float n=rnd(floor(v_uv/max(u_texel,vec2(0.0001))*0.5));vec3 st=vec3(step(n,l));gl_FragColor=vec4(grade(mix(b.rgb,st,u_strength)),b.a);}`,
  },

  // === GLOW (5) ===
  {
    id: 'dream_bloom_glow',
    name: 'Dream Bloom Glow',
    category: 'glow',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec2 t=u_texel*6.0;vec3 bl=(texture2D(u_tex,v_uv+t).rgb+texture2D(u_tex,v_uv-t).rgb+texture2D(u_tex,v_uv+vec2(t.x,-t.y)).rgb+texture2D(u_tex,v_uv+vec2(-t.x,t.y)).rgb)*0.25;vec3 hi=max(bl-0.45,0.0)*1.8;gl_FragColor=vec4(grade(mix(b.rgb,clamp(b.rgb+hi,0.0,1.0),u_strength)),b.a);}`,
  },
  {
    id: 'soft_light_mist',
    name: 'Soft Light Mist',
    category: 'glow',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 s=1.0-(1.0-b.rgb)*(1.0-b.rgb*0.7);gl_FragColor=vec4(grade(mix(b.rgb,s,u_strength)),b.a);}`,
  },
  {
    id: 'angelic_halo_ring',
    name: 'Angelic Halo Ring',
    category: 'glow',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float d=distance(v_uv,vec2(0.5));float halo=exp(-pow((d-0.28)*6.0,2.0))*0.45;gl_FragColor=vec4(grade(clamp(b.rgb+vec3(1.0,0.92,0.8)*halo*u_strength,0.0,1.0)),b.a);}`,
  },
  {
    id: 'warm_corner_leak',
    name: 'Warm Corner Leak',
    category: 'glow',
    uniforms: U_TIME,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float d=distance(v_uv,vec2(0.15+0.05*sin(u_time),0.15));vec3 leak=vec3(1.0,0.45,0.15)*smoothstep(0.7,0.0,d)*0.65;gl_FragColor=vec4(grade(clamp(b.rgb+leak*u_strength,0.0,1.0)),b.a);}`,
  },
  {
    id: 'pastel_dreamy_haze',
    name: 'Pastel Dreamy Haze',
    category: 'glow',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 haze=mix(b.rgb,vec3(0.95,0.88,0.98),0.28);gl_FragColor=vec4(grade(mix(b.rgb,haze,u_strength)),b.a);}`,
  },

  // === ARTISTIC (5) ===
  {
    id: 'comic_posterize',
    name: 'Comic Posterize',
    category: 'artistic',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float lv=5.0;vec3 c=floor(b.rgb*lv+0.5)/lv;gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'print_halftone_dots',
    name: 'Print Halftone Dots',
    category: 'artistic',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec2 res=1.0/max(u_texel,vec2(0.0001));vec2 cell=fract((v_uv*res)/7.0)-0.5;float l=lum(b.rgb);float m=step(length(cell),sqrt(l)*0.55);vec3 c=mix(vec3(0.08),b.rgb*1.15,m);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'pen_crosshatch',
    name: 'Pen Crosshatch',
    category: 'artistic',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);vec2 p=v_uv/max(u_texel,vec2(0.0001));float h1=step(0.5,fract((p.x+p.y)*0.12));float h2=step(0.5,fract((p.x-p.y)*0.12));float ink=1.0;if(l<0.65)ink*=h1;if(l<0.35)ink*=h2;vec3 c=mix(vec3(0.12,0.10,0.14),vec3(0.96,0.94,0.88),ink);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'oil_brush_smear',
    name: 'Oil Brush Smear',
    category: 'artistic',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 c1=texture2D(u_tex,v_uv+u_texel*3.0).rgb;vec3 c2=texture2D(u_tex,v_uv-u_texel*3.0).rgb;vec3 c=floor(((b.rgb+c1+c2)/3.0)*7.0)/7.0;gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
  {
    id: 'watercolor_bleed',
    name: 'Watercolor Bleed',
    category: 'artistic',
    uniforms: U_BASE,
    fragmentShader: `${H}void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec2 j=(vec2(rnd(v_uv),rnd(v_uv.yx))-0.5)*u_texel*8.0;vec3 c=texture2D(u_tex,clamp(v_uv+j,0.0,1.0)).rgb;c=mix(c,smoothstep(0.05,0.95,c),0.4);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}`,
  },
];

export const BATCH_01_FILTERS: ShaderFilter[] = RAW.map((f) => ({
  ...f,
  byteSize: new TextEncoder().encode(f.fragmentShader).length,
}));
