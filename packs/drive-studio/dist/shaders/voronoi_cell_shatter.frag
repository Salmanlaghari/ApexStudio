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
void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec2 p=v_uv*10.0;vec2 ip=floor(p);vec2 fp=fract(p);float md=8.0;vec2 mr=vec2(0.0);for(int y=-1;y<=1;y++){for(int x=-1;x<=1;x++){vec2 g=vec2(float(x),float(y));vec2 o=vec2(rnd(ip+g),rnd(ip+g+7.0));vec2 r=g+o-fp;float d=dot(r,r);if(d<md){md=d;mr=g+o;}}}vec2 uv=(ip+mr)/10.0;gl_FragColor=vec4(grade(mix(b.rgb,texture2D(u_tex,clamp(uv,0.0,1.0)).rgb,u_strength)),b.a);}