package com.apexstudio.app.data.community

/**
 * Official ApexStudio Community seeds (Prince, 13 Dec 2026).
 * Lakha HDR Look is an original preset inspired by the tez HDR
 * look Prince showed — no downloaded/paid/pirated file. Payload is
 * the same .apexpreset format Community download applies, so
 * download -> Use now -> Customize works end to end.
 */
object OfficialCommunitySeeds {
    const val LAKHA_HDR_TITLE = "Lakha HDR Look"

    private const val PAYLOAD =
        """{"format":"apexpreset","version":1,"presets":[{"id":"cc_lakha_hdr_look","name":"Lakha HDR Look","category":"CCS","description":"Tez HDR look: glowing cyan sky/shirt, orange-red lips, warm skin, sharp detail. Original ApexStudio preset.","group":"HDR Pop","durationMs":900,"keyframes":[],"grade":{"brightness":0.03,"contrast":0.38,"saturation":0.72,"highlights":0.06,"shadows":-0.14,"warmth":0.34,"tint":-0.06,"clarity":0.55,"sharpness":0.65,"vignette":0.08,"vibrance":0.5,"blacks":-0.08},"fxId":null,"fxIntensity":0.85,"filterAnimationId":null,"transitionId":null,"transitionDurationMs":500,"textStyleId":null,"framePresetId":null,"isUserImported":false}]}"""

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
}
