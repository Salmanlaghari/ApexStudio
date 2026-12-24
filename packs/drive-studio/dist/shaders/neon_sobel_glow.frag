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
void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}float l1=lum(texture2D(u_tex,v_uv+vec2(u_texel.x,0.0)).rgb);float l2=lum(texture2D(u_tex,v_uv-vec2(u_texel.x,0.0)).rgb);float l3=lum(texture2D(u_tex,v_uv+vec2(0.0,u_texel.y)).rgb);float l4=lum(texture2D(u_tex,v_uv-vec2(0.0,u_texel.y)).rgb);float e=clamp(length(vec2(l1-l2,l3-l4))*3.0,0.0,1.0);vec3 col=0.5+0.5*cos(u_time*1.5+v_uv.xyx+vec3(0.0,2.1,4.2));vec3 c=mix(b.rgb*0.18,col*1.5,e);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}