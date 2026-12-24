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
void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float ang=sin(u_time*0.6)*0.5;float beam=exp(-pow(((v_uv.x-0.5)*cos(ang)+(v_uv.y-0.5)*sin(ang))*5.0,2.0))*0.45;vec3 c=b.rgb+vec3(1.0,0.9,0.7)*beam*u_strength;gl_FragColor=vec4(grade(clamp(c,0.0,1.0)),b.a);}