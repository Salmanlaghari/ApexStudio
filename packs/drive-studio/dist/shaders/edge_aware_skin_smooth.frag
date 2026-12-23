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
void main(){vec4 b=texture2D(u_tex,v_uv);if(u_bypass>0.5){gl_FragColor=b;return;}vec3 s1=texture2D(u_tex,v_uv+vec2(u_texel.x*2.0,0.0)).rgb;vec3 s2=texture2D(u_tex,v_uv-vec2(u_texel.x*2.0,0.0)).rgb;vec3 s3=texture2D(u_tex,v_uv+vec2(0.0,u_texel.y*2.0)).rgb;vec3 s4=texture2D(u_tex,v_uv-vec2(0.0,u_texel.y*2.0)).rgb;vec3 avg=(s1+s2+s3+s4)*0.25;float diff=length(b.rgb-avg);float w=smoothstep(0.15,0.02,diff);vec3 c=mix(b.rgb,avg,w*0.85);gl_FragColor=vec4(grade(mix(b.rgb,c,u_strength)),b.a);}