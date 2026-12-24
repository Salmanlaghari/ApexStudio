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
vec3 grade(vec3 c){
  c+=u_brightness;
  c=(c-0.5)*u_contrast+0.5;
  float l=dot(c,vec3(0.299,0.587,0.114));
  return clamp(mix(vec3(l),c,u_saturation),0.0,1.0);
}
float lum(vec3 c){return dot(c,vec3(0.299,0.587,0.114));}
float rnd(vec2 p){return fract(sin(dot(p,vec2(12.9898,78.233)))*43758.5453);}
void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l=lum(b.rgb);vec2 p=v_uv/max(u_texel,vec2(0.0001));float h1=step(0.5,fract((p.x+p.y)*0.12));float h2=step(0.5,fract((p.x-p.y)*0.12));float ink=1.0;if(l<0.65)ink*=h1;if(l<0.35)ink*=h2;vec3 c=mix(vec3(0.12,0.10,0.14),vec3(0.96,0.94,0.88),ink);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}