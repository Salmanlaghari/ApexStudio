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
void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec2 uv=vec2(v_uv.x,(v_uv.y-u_time*0.25));vec2 cell=floor(uv*36.0);vec2 f=fract(uv*36.0);float on=step(0.9,rnd(cell))*step(abs(f.x-0.5),0.22)*step(abs(f.y-0.5),0.1);vec3 col=0.5+0.5*cos(6.2831*(rnd(cell+3.0)+vec3(0.0,0.33,0.67)));vec3 c=mix(b.rgb,col,on*u_strength);gl_FragColor=vec4(grade(c),b.a);}