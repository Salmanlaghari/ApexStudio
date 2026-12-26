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
void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec2 g=abs(fract(v_uv*18.0-vec2(0.0,u_time*0.4))-0.5);float line=smoothstep(0.46,0.49,max(g.x,g.y));vec3 c=b.rgb*vec3(0.7,0.9,1.2)+line*vec3(0.0,0.95,1.0)*0.75;gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}