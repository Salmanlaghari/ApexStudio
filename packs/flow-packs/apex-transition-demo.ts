// apex-transition-demo.ts
// Extracted verbatim from muse.db agent.subagent_items
// agent_id='8cea2cf6-3a5a-43aa-8744-e142be57dc5e'
// function_call_output seqs 299,300,305,306,307,312,313,317,318,322,323
// DEMO_BACKGROUNDS: seq 299 (24 entries)
// DEMO_PAIRS: seq 312 (12 entries)
// Live preview spec: seq 300, 313, 317 (fragments only — full Compose code was cut, see bottom)
// seq 305,306,307,318,322,323 contained no demo_/pair_ lines (322/323 verified via strpos = 0).

export interface DemoBackground {
  id: string;
  name: string;
  category: string;
  url: string;
  thumbUrl: string;
  dominantColour: string;
  source: string;
}

export interface DemoPair {
  id: string;
  label: string;
  imageA: string;
  imageB: string;
}

// 1) export const DEMO_BACKGROUNDS: 24 demo background images, free stock type, 8 categories x 3 (nature, city, portrait, wedding, food, travel, abstract, night), har ek {id:'demo_...',name,category,url,thumbUrl,dominantColour,source}. URL pakka chalne wala ho: https://picsum.photos/seed/<alag-seed>/640/360 (thumbUrl /320/180) ya asal Unsplash URL jis ka yaqeen ho.
export const DEMO_BACKGROUNDS: DemoBackground[] = [
  { id: 'demo_nat_forest', name: 'Emerald Pine Forest', category: 'nature', url: 'https://picsum.photos/seed/apex_nat_forest/640/360', thumbUrl: 'https://picsum.photos/seed/apex_nat_forest/320/180', dominantColour: '#1B4332', source: 'picsum' },
  { id: 'demo_nat_sunset', name: 'Golden Valley Sunset', category: 'nature', url: 'https://picsum.photos/seed/apex_nat_sunset/640/360', thumbUrl: 'https://picsum.photos/seed/apex_nat_sunset/320/180', dominantColour: '#E76F51', source: 'picsum' },
  { id: 'demo_nat_ocean', name: 'Turquoise Ocean Wave', category: 'nature', url: 'https://picsum.photos/seed/apex_nat_ocean/640/360', thumbUrl: 'https://picsum.photos/seed/apex_nat_ocean/320/180', dominantColour: '#0077B6', source: 'picsum' },
  { id: 'demo_cty_skyline', name: 'Metro Glass Skyline', category: 'city', url: 'https://picsum.photos/seed/apex_cty_skyline/640/360', thumbUrl: 'https://picsum.photos/seed/apex_cty_skyline/320/180', dominantColour: '#334155', source: 'picsum' },
  { id: 'demo_cty_street', name: 'Rainy Neon Street', category: 'city', url: 'https://picsum.photos/seed/apex_cty_street/640/360', thumbUrl: 'https://picsum.photos/seed/apex_cty_street/320/180', dominantColour: '#FF2A5F', source: 'picsum' },
  { id: 'demo_cty_bridge', name: 'Amber Bridge Traffic', category: 'city', url: 'https://picsum.photos/seed/apex_cty_bridge/640/360', thumbUrl: 'https://picsum.photos/seed/apex_cty_bridge/320/180', dominantColour: '#F59E0B', source: 'picsum' },
  { id: 'demo_prt_studio', name: 'Warm Studio Portrait', category: 'portrait', url: 'https://picsum.photos/seed/apex_prt_studio/640/360', thumbUrl: 'https://picsum.photos/seed/apex_prt_studio/320/180', dominantColour: '#D97706', source: 'picsum' },
  { id: 'demo_prt_neon', name: 'Cyan Rim Portrait', category: 'portrait', url: 'https://picsum.photos/seed/apex_prt_neon/640/360', thumbUrl: 'https://picsum.photos/seed/apex_prt_neon/320/180', dominantColour: '#00F5D4', source: 'picsum' },
  { id: 'demo_prt_bw', name: 'Monochrome Silhouette', category: 'portrait', url: 'https://picsum.photos/seed/apex_prt_bw/640/360', thumbUrl: 'https://picsum.photos/seed/apex_prt_bw/320/180', dominantColour: '#27272A', source: 'picsum' },
  { id: 'demo_wed_mehndi', name: 'Marigold Mehndi Glow', category: 'wedding', url: 'https://picsum.photos/seed/apex_wed_mehndi/640/360', thumbUrl: 'https://picsum.photos/seed/apex_wed_mehndi/320/180', dominantColour: '#FACC15', source: 'picsum' },
  { id: 'demo_wed_floral', name: 'Crimson Rose Stage', category: 'wedding', url: 'https://picsum.photos/seed/apex_wed_floral/640/360', thumbUrl: 'https://picsum.photos/seed/apex_wed_floral/320/180', dominantColour: '#991B1B', source: 'picsum' },
  { id: 'demo_wed_ivory', name: 'Ivory Veil Daylight', category: 'wedding', url: 'https://picsum.photos/seed/apex_wed_ivory/640/360', thumbUrl: 'https://picsum.photos/seed/apex_wed_ivory/320/180', dominantColour: '#F3E8D2', source: 'picsum' },
  { id: 'demo_fod_coffee', name: 'Latte Art Espresso', category: 'food', url: 'https://picsum.photos/seed/apex_fod_coffee/640/360', thumbUrl: 'https://picsum.photos/seed/apex_fod_coffee/320/180', dominantColour: '#78350F', source: 'picsum' },
  { id: 'demo_fod_berry', name: 'Fresh Berry Bowl', category: 'food', url: 'https://picsum.photos/seed/apex_fod_berry/640/360', thumbUrl: 'https://picsum.photos/seed/apex_fod_berry/320/180', dominantColour: '#BE185D', source: 'picsum' },
  { id: 'demo_fod_matcha', name: 'Matcha Green Tea', category: 'food', url: 'https://picsum.photos/seed/apex_fod_matcha/640/360', thumbUrl: 'https://picsum.photos/seed/apex_fod_matcha/320/180', dominantColour: '#4D7C0F', source: 'picsum' },
  { id: 'demo_trv_desert', name: 'Sahara Red Dunes', category: 'travel', url: 'https://picsum.photos/seed/apex_trv_desert/640/360', thumbUrl: 'https://picsum.photos/seed/apex_trv_desert/320/180', dominantColour: '#C2410C', source: 'picsum' },
  { id: 'demo_trv_alps', name: 'Snowy Alpine Peak', category: 'travel', url: 'https://picsum.photos/seed/apex_trv_alps/640/360', thumbUrl: 'https://picsum.photos/seed/apex_trv_alps/320/180', dominantColour: '#E0F2FE', source: 'picsum' },
  { id: 'demo_trv_tropical', name: 'Palm Beach Lagoon', category: 'travel', url: 'https://picsum.photos/seed/apex_trv_tropical/640/360', thumbUrl: 'https://picsum.photos/seed/apex_trv_tropical/320/180', dominantColour: '#0D9488', source: 'picsum' },
  { id: 'demo_abs_prism', name: 'Violet Prism Waves', category: 'abstract', url: 'https://picsum.photos/seed/apex_abs_prism/640/360', thumbUrl: 'https://picsum.photos/seed/apex_abs_prism/320/180', dominantColour: '#7C3AED', source: 'picsum' },
  { id: 'demo_abs_gold', name: 'Liquid Gold Foil', category: 'abstract', url: 'https://picsum.photos/seed/apex_abs_gold/640/360', thumbUrl: 'https://picsum.photos/seed/apex_abs_gold/320/180', dominantColour: '#EAB308', source: 'picsum' },
  { id: 'demo_abs_cyan', name: 'Cyber Grid Mesh', category: 'abstract', url: 'https://picsum.photos/seed/apex_abs_cyan/640/360', thumbUrl: 'https://picsum.photos/seed/apex_abs_cyan/320/180', dominantColour: '#06B6D4', source: 'picsum' },
  { id: 'demo_ngt_aurora', name: 'Arctic Aurora Sky', category: 'night', url: 'https://picsum.photos/seed/apex_ngt_aurora/640/360', thumbUrl: 'https://picsum.photos/seed/apex_ngt_aurora/320/180', dominantColour: '#10B981', source: 'picsum' },
  { id: 'demo_ngt_fireworks', name: 'Midnight Fireworks', category: 'night', url: 'https://picsum.photos/seed/apex_ngt_fireworks/640/360', thumbUrl: 'https://picsum.photos/seed/apex_ngt_fireworks/320/180', dominantColour: '#EF4444', source: 'picsum' },
  { id: 'demo_ngt_milkyway', name: 'Deep Indigo Milky Way', category: 'night', url: 'https://picsum.photos/seed/apex_ngt_milkyway/640/360', thumbUrl: 'https://picsum.photos/seed/apex_ngt_milkyway/320/180', dominantColour: '#1E1B4B', source: 'picsum' },
];

// 2) export const DEMO_PAIRS: 12 jode {id:'pair_...',label,imageA:'demo_...',imageB:'demo_...'} jin ke darmiyan har transition card live chale; A/B ke rang waazeh mukhtalif hon.
export const DEMO_PAIRS: DemoPair[] = [
  { id: 'pair_forest_sunset', label: 'Forest → Sunset', imageA: 'demo_nat_forest', imageB: 'demo_nat_sunset' },
  { id: 'pair_ocean_desert', label: 'Ocean → Desert', imageA: 'demo_nat_ocean', imageB: 'demo_trv_desert' },
  { id: 'pair_neon_ivory', label: 'Neon Street → Ivory', imageA: 'demo_cty_street', imageB: 'demo_wed_ivory' },
  { id: 'pair_skyline_aurora', label: 'Skyline → Aurora', imageA: 'demo_cty_skyline', imageB: 'demo_ngt_aurora' },
  { id: 'pair_studio_cyan', label: 'Warm Studio → Cyan Rim', imageA: 'demo_prt_studio', imageB: 'demo_prt_neon' },
  { id: 'pair_bw_mehndi', label: 'Mono → Marigold', imageA: 'demo_prt_bw', imageB: 'demo_wed_mehndi' },
  { id: 'pair_crimson_alps', label: 'Crimson Rose → Alps', imageA: 'demo_wed_floral', imageB: 'demo_trv_alps' },
  { id: 'pair_coffee_berry', label: 'Espresso → Berry', imageA: 'demo_fod_coffee', imageB: 'demo_fod_berry' },
  { id: 'pair_matcha_violet', label: 'Matcha → Violet Prism', imageA: 'demo_fod_matcha', imageB: 'demo_abs_prism' },
  { id: 'pair_lagoon_fireworks', label: 'Lagoon → Fireworks', imageA: 'demo_trv_tropical', imageB: 'demo_ngt_fireworks' },
  { id: 'pair_gold_indigo', label: 'Liquid Gold → Milky Way', imageA: 'demo_abs_gold', imageB: 'demo_ngt_milkyway' },
  { id: 'pair_cyber_bridge', label: 'Cyber Cyan → Amber Bridge', imageA: 'demo_abs_cyan', imageB: 'demo_cty_bridge' },
];

// ---------------------------------------------------------------------------
// 3) Live preview spec (verbatim fragments extracted; full code was CUT in source)
//
// seq 300 / 313 prompt line:
// 3) Live preview mukammal code/spec: TransitionDemoCard tap par demo pair par wahi transition GLSL (u_texA=imageA, u_texB=imageB) u_progress 0 se 1 durationMs mein loop; grid mein sirf selected/visible card animate, baqi static progress 0.5 thumbnail. Android Compose progress animation + texture binding ka chhota mukammal code, junction par black screen nahi.
//
// seq 313:
// Live Preview Spec + Android Compose Code (TransitionDemoCard)
// Behaviour: Grid mein sirf isSelected || isVisibleActive card par u_progress 0f -> 1f (durationMs) loop karta hai; baqi cards static u_progress = 0.5f thumbnail dikhate hain. Tap par TransitionDemoCard selected pair (u_texA = imageA, u_texB = imageB) ke saath wahi GLSL shader live run karta hai, bina black frame ke.
// fun TransitionDemoCard(   <-- CUT here in seq 313, parameters/body not present
//
// seq 317:
//         infiniteTransition.animateFloat(   <-- CUT here, arguments/body not present
//
// MISSING / CUT (plainly): the full TransitionDemoCard Compose function
// (parameters, infiniteTransition.animateFloat arguments, texture binding code)
// was not present in seqs 299,300,305,306,307,312,313,317,318,322,323.
// Only the spec lines above were extracted. Nothing invented to fill the gap.
// ---------------------------------------------------------------------------

export const TRANSITION_DEMO_LIVE_PREVIEW_SPEC = {
  animateOnly: 'isSelected || isVisibleActive',
  progressFrom: 0,
  progressTo: 1,
  progressUnit: 'durationMs loop',
  staticThumbnailProgress: 0.5,
  textureA: 'u_texA = imageA',
  textureB: 'u_texB = imageB',
  blackFrameAtJunction: false,
} as const;
