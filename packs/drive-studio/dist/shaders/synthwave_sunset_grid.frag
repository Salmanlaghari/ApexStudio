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
void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 sky=mix(vec3(0.95,0.25,0.65),vec3(0.15,0.1,0.55),v_uv.y);vec2 g=abs(fract(v_uv*16.0)-0.5);float line=smoothstep(0.47,0.5,max(g.x,g.y));vec3 c=mix(b.rgb,b.rgb*sky*1.7,0.55)+line*vec3(0.0,0.9,1.0)*0.4;gl_FragColor=vec4(grade(mix(b.rgb,clamp(c,0.0,1.0),u_strength)),b.a);}