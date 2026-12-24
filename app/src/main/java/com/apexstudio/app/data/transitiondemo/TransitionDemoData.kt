package com.apexstudio.app.data.transitiondemo

data class DemoBackground(
    val id: String,
    val name: String,
    val category: String,
    val url: String,
    val thumbUrl: String,
    val dominantColour: String,
    val source: String
)

data class DemoPair(
    val id: String,
    val label: String,
    val imageA: String,
    val imageB: String
)

object TransitionDemoData {
    val BACKGROUNDS: List<DemoBackground> = listOf(
        DemoBackground("demo_nat_forest", "Emerald Pine Forest", "nature", "https://picsum.photos/seed/apex_nat_forest/640/360", "https://picsum.photos/seed/apex_nat_forest/320/180", "#1B4332", "picsum"),
        DemoBackground("demo_nat_sunset", "Golden Valley Sunset", "nature", "https://picsum.photos/seed/apex_nat_sunset/640/360", "https://picsum.photos/seed/apex_nat_sunset/320/180", "#E76F51", "picsum"),
        DemoBackground("demo_nat_ocean", "Turquoise Ocean Wave", "nature", "https://picsum.photos/seed/apex_nat_ocean/640/360", "https://picsum.photos/seed/apex_nat_ocean/320/180", "#0077B6", "picsum"),
        DemoBackground("demo_cty_skyline", "Metro Glass Skyline", "city", "https://picsum.photos/seed/apex_cty_skyline/640/360", "https://picsum.photos/seed/apex_cty_skyline/320/180", "#334155", "picsum"),
        DemoBackground("demo_cty_street", "Rainy Neon Street", "city", "https://picsum.photos/seed/apex_cty_street/640/360", "https://picsum.photos/seed/apex_cty_street/320/180", "#FF2A5F", "picsum"),
        DemoBackground("demo_cty_bridge", "Amber Bridge Traffic", "city", "https://picsum.photos/seed/apex_cty_bridge/640/360", "https://picsum.photos/seed/apex_cty_bridge/320/180", "#F59E0B", "picsum"),
        DemoBackground("demo_prt_studio", "Warm Studio Portrait", "portrait", "https://picsum.photos/seed/apex_prt_studio/640/360", "https://picsum.photos/seed/apex_prt_studio/320/180", "#D97706", "picsum"),
        DemoBackground("demo_prt_neon", "Cyan Rim Portrait", "portrait", "https://picsum.photos/seed/apex_prt_neon/640/360", "https://picsum.photos/seed/apex_prt_neon/320/180", "#00F5D4", "picsum"),
        DemoBackground("demo_prt_bw", "Monochrome Silhouette", "portrait", "https://picsum.photos/seed/apex_prt_bw/640/360", "https://picsum.photos/seed/apex_prt_bw/320/180", "#27272A", "picsum"),
        DemoBackground("demo_wed_mehndi", "Marigold Mehndi Glow", "wedding", "https://picsum.photos/seed/apex_wed_mehndi/640/360", "https://picsum.photos/seed/apex_wed_mehndi/320/180", "#FACC15", "picsum"),
        DemoBackground("demo_wed_floral", "Crimson Rose Stage", "wedding", "https://picsum.photos/seed/apex_wed_floral/640/360", "https://picsum.photos/seed/apex_wed_floral/320/180", "#991B1B", "picsum"),
        DemoBackground("demo_wed_ivory", "Ivory Veil Daylight", "wedding", "https://picsum.photos/seed/apex_wed_ivory/640/360", "https://picsum.photos/seed/apex_wed_ivory/320/180", "#F3E8D2", "picsum"),
        DemoBackground("demo_fod_coffee", "Latte Art Espresso", "food", "https://picsum.photos/seed/apex_fod_coffee/640/360", "https://picsum.photos/seed/apex_fod_coffee/320/180", "#78350F", "picsum"),
        DemoBackground("demo_fod_berry", "Fresh Berry Bowl", "food", "https://picsum.photos/seed/apex_fod_berry/640/360", "https://picsum.photos/seed/apex_fod_berry/320/180", "#BE185D", "picsum"),
        DemoBackground("demo_fod_matcha", "Matcha Green Tea", "food", "https://picsum.photos/seed/apex_fod_matcha/640/360", "https://picsum.photos/seed/apex_fod_matcha/320/180", "#4D7C0F", "picsum"),
        DemoBackground("demo_trv_desert", "Sahara Red Dunes", "travel", "https://picsum.photos/seed/apex_trv_desert/640/360", "https://picsum.photos/seed/apex_trv_desert/320/180", "#C2410C", "picsum"),
        DemoBackground("demo_trv_alps", "Snowy Alpine Peak", "travel", "https://picsum.photos/seed/apex_trv_alps/640/360", "https://picsum.photos/seed/apex_trv_alps/320/180", "#E0F2FE", "picsum"),
        DemoBackground("demo_trv_tropical", "Palm Beach Lagoon", "travel", "https://picsum.photos/seed/apex_trv_tropical/640/360", "https://picsum.photos/seed/apex_trv_tropical/320/180", "#0D9488", "picsum"),
        DemoBackground("demo_abs_prism", "Violet Prism Waves", "abstract", "https://picsum.photos/seed/apex_abs_prism/640/360", "https://picsum.photos/seed/apex_abs_prism/320/180", "#7C3AED", "picsum"),
        DemoBackground("demo_abs_gold", "Liquid Gold Foil", "abstract", "https://picsum.photos/seed/apex_abs_gold/640/360", "https://picsum.photos/seed/apex_abs_gold/320/180", "#EAB308", "picsum"),
        DemoBackground("demo_abs_cyan", "Cyber Grid Mesh", "abstract", "https://picsum.photos/seed/apex_abs_cyan/640/360", "https://picsum.photos/seed/apex_abs_cyan/320/180", "#06B6D4", "picsum"),
        DemoBackground("demo_ngt_aurora", "Arctic Aurora Sky", "night", "https://picsum.photos/seed/apex_ngt_aurora/640/360", "https://picsum.photos/seed/apex_ngt_aurora/320/180", "#10B981", "picsum"),
        DemoBackground("demo_ngt_fireworks", "Midnight Fireworks", "night", "https://picsum.photos/seed/apex_ngt_fireworks/640/360", "https://picsum.photos/seed/apex_ngt_fireworks/320/180", "#EF4444", "picsum"),
        DemoBackground("demo_ngt_milkyway", "Deep Indigo Milky Way", "night", "https://picsum.photos/seed/apex_ngt_milkyway/640/360", "https://picsum.photos/seed/apex_ngt_milkyway/320/180", "#1E1B4B", "picsum")
    )

    val PAIRS: List<DemoPair> = listOf(
        DemoPair("pair_forest_sunset", "Forest → Sunset", "demo_nat_forest", "demo_nat_sunset"),
        DemoPair("pair_ocean_desert", "Ocean → Desert", "demo_nat_ocean", "demo_trv_desert"),
        DemoPair("pair_neon_ivory", "Neon Street → Ivory", "demo_cty_street", "demo_wed_ivory"),
        DemoPair("pair_skyline_aurora", "Skyline → Aurora", "demo_cty_skyline", "demo_ngt_aurora"),
        DemoPair("pair_studio_cyan", "Warm Studio → Cyan Rim", "demo_prt_studio", "demo_prt_neon"),
        DemoPair("pair_bw_mehndi", "Mono → Marigold", "demo_prt_bw", "demo_wed_mehndi"),
        DemoPair("pair_crimson_alps", "Crimson Rose → Alps", "demo_wed_floral", "demo_trv_alps"),
        DemoPair("pair_coffee_berry", "Espresso → Berry", "demo_fod_coffee", "demo_fod_berry"),
        DemoPair("pair_matcha_violet", "Matcha → Violet Prism", "demo_fod_matcha", "demo_abs_prism"),
        DemoPair("pair_lagoon_fireworks", "Lagoon → Fireworks", "demo_trv_tropical", "demo_ngt_fireworks"),
        DemoPair("pair_gold_indigo", "Liquid Gold → Milky Way", "demo_abs_gold", "demo_ngt_milkyway"),
        DemoPair("pair_cyber_bridge", "Cyber Cyan → Amber Bridge", "demo_abs_cyan", "demo_cty_bridge")
    )

    val backgroundCount: Int get() = BACKGROUNDS.size
    val pairCount: Int get() = PAIRS.size
}