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
void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec2 g=fract(v_uv*7.0)-0.5;float orb=smoothstep(0.36,0.3,length(g))*step(0.8,rnd(floor(v_uv*7.0)));orb*=0.6+0.4*sin(u_time*3.0+rnd(floor(v_uv*7.0))*18.0);vec3 c=b.rgb+vec3(1.0,0.88,0.6)*orb*0.55*u_strength;gl_FragColor=vec4(grade(clamp(c,0.0,1.0)),b.a);}