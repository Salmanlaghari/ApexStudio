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
void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec2 uv=v_uv+vec2(sin(u_time*0.9+v_uv.y*6.0)*0.03,cos(u_time*0.7+v_uv.x*6.0)*0.03);vec2 g=fract(uv*16.0)-0.5;float glow=smoothstep(0.3,0.0,length(g))*step(0.86,rnd(floor(uv*16.0)));glow*=0.5+0.5*sin(u_time*4.0+rnd(floor(uv*16.0))*20.0);vec3 c=b.rgb*0.82+vec3(0.75,1.0,0.35)*glow*u_strength;gl_FragColor=vec4(grade(clamp(c,0.0,1.0)),b.a);}