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
vec3 grade(vec3 c){ c+=u_brightness; c=(c-0.5)*u_contrast+0.5; float l=dot(c,vec3(0.299,0.587,0.114)); return clamp(mix(vec3(l),c,u_saturation),0.0,1.0); }
float lum(vec3 c){return dot(c,vec3(0.299,0.587,0.114));}
float rnd(vec2 p){return fract(sin(dot(p,vec2(12.9898,78.233)))*43758.5453);}
void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float row=floor(v_uv.y*24.0);float n=rnd(vec2(row,floor(u_time*8.0)));float shift=(n-0.5)*0.07*step(0.55,n)*u_strength;vec2 uv=vec2(fract(v_uv.x+shift),v_uv.y);vec2 o=vec2(u_texel.x*6.0*u_strength,0.0);float r=texture2D(u_tex,clamp(uv+o,0.0,1.0)).r;float g=texture2D(u_tex,uv).g;float bl=texture2D(u_tex,clamp(uv-o,0.0,1.0)).b;gl_FragColor=vec4(grade(vec3(r,g,bl)),b.a);}