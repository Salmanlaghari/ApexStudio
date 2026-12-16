package com.apexstudio.app.data.community

/**
 * Official ApexStudio Community seeds (Prince, 13 Dec 2026).
 * Laghari HDR Look is an original preset inspired by the tez HDR
 * look Prince showed — no downloaded/paid/pirated file. Payload is
 * the same .apexpreset format Community download applies, so
 * download -> Use now -> Customize works end to end.
 */
object OfficialCommunitySeeds {
    const val LAKHA_HDR_TITLE = "Laghari HDR Look"
    const val LAKHA_VIVID_TITLE = "Laghari Vivid HDR"
    const val SOFT_GEL_PINK_TITLE = "Soft Gel Pink HD"
    const val HDR_SMOOTH_SCAN_TITLE = "HDR Smooth Scan"

    private const val PAYLOAD =
        """{"format":"apexpreset","version":1,"presets":[{"id":"cc_lakha_hdr_look","name":"Laghari HDR Look","category":"CCS","description":"Tez HDR look: glowing cyan sky/shirt, orange-red lips, warm skin, sharp detail. Original ApexStudio preset.","group":"Vivid & Pop","durationMs":900,"keyframes":[],"grade":{"brightness":0.03,"contrast":0.38,"saturation":0.72,"highlights":0.06,"shadows":-0.14,"warmth":0.34,"tint":-0.06,"clarity":0.55,"sharpness":0.65,"vignette":0.08,"vibrance":0.5,"blacks":-0.08},"fxId":null,"fxIntensity":0.85,"filterAnimationId":null,"transitionId":null,"transitionDurationMs":500,"textStyleId":null,"framePresetId":null,"isUserImported":false}]}"""

    private const val VIVID_PAYLOAD =
        """{"format":"apexpreset","version":1,"presets":[{"id":"cc_lakha_vivid_hdr","name":"Laghari Vivid HDR","category":"CCS","description":"Naya dusra tez look: glowing vivid cyan sky/shirt, orange-red lips, warm skin, bohat zyada saturation/contrast/clarity/sharpness. Customize sliders se kam bhi kar sakte ho. Original ApexStudio preset.","group":"Vivid & Pop","durationMs":900,"keyframes":[],"grade":{"brightness":0.04,"contrast":0.52,"saturation":0.95,"highlights":0.1,"shadows":-0.18,"warmth":0.45,"tint":-0.08,"clarity":0.75,"sharpness":0.85,"vignette":0.1,"vibrance":0.68,"blacks":-0.12},"fxId":null,"fxIntensity":1.0,"filterAnimationId":null,"transitionId":null,"transitionDurationMs":500,"textStyleId":null,"framePresetId":null,"isUserImported":false}]}"""

    private const val PINK_PAYLOAD =
        """{"format":"apexpreset","version":1,"presets":[{"id":"cc_soft_gel_pink_hd","name":"Soft Gel Pink HD","category":"CCS","description":"Soft gel pink face, ultra soft cake HD, dewy glow, pinky lips, warm-pink tone, kapron ke rang tez halki chamak, baal black silky. Customize sliders se set karo.","group":"Skin & Beauty","durationMs":900,"keyframes":[],"grade":{"brightness":0.08,"contrast":0.12,"saturation":0.28,"highlights":0.1,"shadows":0.2,"warmth":0.32,"tint":-0.06,"clarity":0.35,"sharpness":0.55,"vignette":0.22,"vibrance":0.35,"blacks":-0.05},"fxId":null,"fxIntensity":0.9,"filterAnimationId":null,"transitionId":null,"transitionDurationMs":500,"textStyleId":null,"framePresetId":null,"isUserImported":false}]}"""

    private const val SCAN_PAYLOAD =
        """{"format":"apexpreset","version":1,"presets":[{"id":"cc_hdr_smooth_scan","name":"HDR Smooth Scan","category":"CCS","description":"Teal-orange HDR smooth: turquoise cyan kurta shine, skin smooth warm glow, lips pink-red, teeth white, hair black teal, background copper/teal. Before/After wipe se scan reveal dekho, Customize sliders se set karo.","group":"Vivid & Pop","durationMs":900,"keyframes":[],"grade":{"brightness":0.08,"contrast":0.35,"saturation":0.65,"highlights":0.3,"shadows":0.18,"warmth":0.28,"tint":-0.14,"clarity":0.45,"sharpness":0.5,"vignette":0.22,"vibrance":0.55,"blacks":-0.2},"fxId":null,"fxIntensity":0.92,"filterAnimationId":null,"transitionId":null,"transitionDurationMs":500,"textStyleId":null,"framePresetId":null,"isUserImported":false}]}"""

    /** AR lens cards (Prince 17:20): tap -> Camera Kit live lens.
     *  Payload is a valid preset so download->editor also works;
     *  report/flag is the standard Community detail action. */
    fun arLenses(): List<CommunityItem> = listOf(
        "AR Lens — Face Glow" to "Camera par live face lens. Tap karke lens kholo, record karo, phir editor mein lagao.",
        "AR Lens — Fun Face" to "Mazay wala live face lens camera par. Record karke video editor mein use karo.",
        "AR Lens — Beauty Live" to "Live beauty lens camera par — saaf skin, tez rang. Record/import par apply hota hai."
    ).mapIndexed { i, (title, desc) ->
        CommunityItem(
            id = "official-ar-lens-$i",
            title = title,
            description = desc,
            category = CommunityCategory.AR_LENS.name,
            authorId = "apexstudio-official",
            authorName = "ApexStudio",
            payloadJson = PAYLOAD,
            likeCount = 0, downloadCount = 0,
            createdAtMs = 1797147600000L + i,
            status = CommunityStatus.APPROVED.name,
            isStarterPick = true
        )
    }

    /** Beauty Glow community preset (Prince settings): warm soft grade;
     *  full beauty sliders live in editor Beauty panel. */
    fun beautyGlow(): CommunityItem = CommunityItem(
        id = "official-beauty-glow",
        title = "Beauty Glow",
        description = "Skin smoothing high natural, dewy glow, soft rose lips, subtle teeth whitening, warm tone. Editor mein Beauty panel se sliders apni marzi se set karo. Face/eye shape zero change.",
        category = CommunityCategory.EFFECTS.name,
        authorId = "apexstudio-official",
        authorName = "ApexStudio",
        payloadJson = PAYLOAD,
        likeCount = 0, downloadCount = 0,
        createdAtMs = 1797147600000L,
        status = CommunityStatus.APPROVED.name,
        isStarterPick = true
    )

    fun lakhaHdrLook(): CommunityItem = CommunityItem(
        id = "official-lakha-hdr-look",
        title = LAKHA_HDR_TITLE,
        description = "Tez HDR look ek tap mein: glowing cyan aasmaan/kapray, " +
            "orange-red hont, garam skin, sharp chehra. Download karke " +
            "Customize se Halka/Darmiyana/Full apni pasand set karo. " +
            "Original ApexStudio preset.",
        category = CommunityCategory.COLOUR.name,
        authorId = "apexstudio-official",
        authorName = "ApexStudio",
        payloadJson = PAYLOAD,
        likeCount = 0,
        downloadCount = 0,
        createdAtMs = 1797147600000L,
        status = CommunityStatus.APPROVED.name,
        isStarterPick = true
    )

    /** Naya dusra filter (Prince: "Dusra new SE banao", purana rahe):
     *  Laghari Vivid HDR — reference jaisa glowing cyan + orange lips. */
    fun lakhaVividHdr(): CommunityItem = CommunityItem(
        id = "official-lakha-vivid-hdr",
        title = LAKHA_VIVID_TITLE,
        description = "Naya dusra tez HDR look: glowing vivid cyan aasmaan/kapray, " +
            "orange-red hont, garam skin, bohat zyada saturation/contrast/sharpness. " +
            "Download karke Customize sliders se Halka/Darmiyana/Full set karo. " +
            "Purana Laghari HDR Look bhi waisa hi hai. Original ApexStudio preset.",
        category = CommunityCategory.COLOUR.name,
        authorId = "apexstudio-official",
        authorName = "ApexStudio",
        payloadJson = VIVID_PAYLOAD,
        likeCount = 0,
        downloadCount = 0,
        createdAtMs = 1797151200000L,
        status = CommunityStatus.APPROVED.name,
        isStarterPick = true
    )

    fun softGelPinkHd(): CommunityItem = CommunityItem(
        id = "official-soft-gel-pink-hd",
        title = SOFT_GEL_PINK_TITLE,
        description = "Soft Gel Pink Face look: ultra soft cake HD, dewy glow skin, " +
            "pinky lips, warm-pink tone, aankhein halki sharp, daant subtle white, " +
            "kapron ke rang tez halki chamak, baal black silky tez. " +
            "Background halka soft (grade). Customize sliders se apni pasand set karo.",
        category = CommunityCategory.COLOUR.name,
        authorId = "apexstudio-official",
        authorName = "ApexStudio",
        payloadJson = PINK_PAYLOAD,
        likeCount = 0, downloadCount = 0,
        createdAtMs = 1797154800000L,
        status = CommunityStatus.APPROVED.name,
        isStarterPick = true
    )

    fun hdrSmoothScan(): CommunityItem = CommunityItem(
        id = "official-hdr-smooth-scan",
        title = HDR_SMOOTH_SCAN_TITLE,
        description = "Teal-orange HDR Smooth Scan: turquoise cyan kurta shiny, " +
            "skin smooth warm glow, lips pink-red, teeth white, hair black teal, " +
            "background copper/teal leaves. Before/After wipe se scan reveal, " +
            "Customize sliders se apni pasand set karo.",
        category = CommunityCategory.COLOUR.name,
        authorId = "apexstudio-official",
        authorName = "ApexStudio",
        payloadJson = SCAN_PAYLOAD,
        likeCount = 0, downloadCount = 0,
        createdAtMs = 1797158400000L,
        status = CommunityStatus.APPROVED.name,
        isStarterPick = true
    )
}
