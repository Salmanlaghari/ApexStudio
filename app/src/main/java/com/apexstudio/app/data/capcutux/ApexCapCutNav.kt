package com.apexstudio.app.data.capcutux

/**
 * Pure-Kotlin navigation map and tool lists for the CapCut-style UX shell.
 *
 * Maps the 5 primary tabs (Edit / Templates / AI Lab / Library / Me) onto real
 * ApexStudio destinations and centralises the dock, clip toolbar, quick-tools,
 * and text-panel lists so UI chrome and tests share a single source of truth.
 */
data class CapCutNavTab(
    val id: String,
    val label: String,
    val apexDestination: String,
    val badge: String? = null
)

data class CapCutQuickTool(
    val id: String,
    val label: String,
    val subtitle: String,
    val entryWorkspace: String? = null,
    val destinationTab: String? = null,
    val badge: String? = null
)

data class CapCutChromeTool(
    val id: String,
    val label: String,
    val badge: String? = null,
    val isDestructive: Boolean = false
)

data class CapCutTextSubmenuItem(
    val id: String,
    val label: String,
    val badge: String? = null
)

object ApexCapCutNav {
    const val TAB_EDIT = "edit"
    const val TAB_TEMPLATES = "templates"
    const val TAB_AI_LAB = "ai_lab"
    const val TAB_LIBRARY = "library"
    const val TAB_ME = "me"

    /** Five CapCut-style bottom navigation tabs mapped to real ApexRoot routes. */
    val tabs: List<CapCutNavTab> = listOf(
        CapCutNavTab(id = TAB_EDIT, label = "Edit", apexDestination = "home"),
        CapCutNavTab(id = TAB_TEMPLATES, label = "Templates", apexDestination = "templates"),
        CapCutNavTab(id = TAB_AI_LAB, label = "AI Lab", apexDestination = "ai_lab", badge = "Free"),
        CapCutNavTab(id = TAB_LIBRARY, label = "Library", apexDestination = "library"),
        CapCutNavTab(id = TAB_ME, label = "Me", apexDestination = "settings")
    )

    private val tabMap: Map<String, CapCutNavTab> = tabs.associateBy { it.id }

    /** Resolves a tab id to its real ApexStudio route, falling back to "home". */
    fun apexDestination(tabId: String): String =
        tabMap[tabId]?.apexDestination ?: "home"

    fun findTab(tabId: String): CapCutNavTab? = tabMap[tabId]

    /** 3x3 dashboard quick tools matching the CapCut home grid. */
    val quickTools: List<CapCutQuickTool> = listOf(
        CapCutQuickTool(
            id = "autocut",
            label = "AutoCut",
            subtitle = "Beat-sync edits",
            entryWorkspace = "clean-hd",
            badge = "Free"
        ),
        CapCutQuickTool(
            id = "retouch",
            label = "Retouch",
            subtitle = "Face & skin",
            entryWorkspace = "retouch"
        ),
        CapCutQuickTool(
            id = "captions",
            label = "Captions",
            subtitle = "Auto subtitles",
            entryWorkspace = "captions"
        ),
        CapCutQuickTool(
            id = "hd_enhance",
            label = "AI UHD",
            subtitle = "Clean HD boost",
            entryWorkspace = "hd-enhance",
            badge = "Free"
        ),
        CapCutQuickTool(
            id = "remove_bg",
            label = "Remove BG",
            subtitle = "Cutout subject",
            entryWorkspace = "remove-bg"
        ),
        CapCutQuickTool(
            id = "photo_editor",
            label = "Photo editor",
            subtitle = "Color & crop",
            entryWorkspace = "photo-edit"
        ),
        CapCutQuickTool(
            id = "magic",
            label = "Magic",
            subtitle = "HDR & polish",
            entryWorkspace = "magic",
            badge = "New"
        ),
        CapCutQuickTool(
            id = "templates_shortcut",
            label = "Templates",
            subtitle = "512+ looks",
            destinationTab = TAB_TEMPLATES
        ),
        CapCutQuickTool(
            id = "teleprompter",
            label = "Audio FX",
            subtitle = "Voice & music",
            entryWorkspace = "audio"
        )
    )

    /** AutoCut quick tool, resolved from the list rather than a hard-coded id in UI. */
    val autoCutTool: CapCutQuickTool get() = quickTools.first { it.id == "autocut" }

    /** Primary bottom dock inside the editor when no clip is focused. */
    val dockItems: List<CapCutChromeTool> = listOf(
        CapCutChromeTool(id = "edit", label = "Edit"),
        CapCutChromeTool(id = "audio", label = "Audio"),
        CapCutChromeTool(id = "text", label = "Text"),
        CapCutChromeTool(id = "effects", label = "Effects"),
        CapCutChromeTool(id = "overlay", label = "Overlay"),
        CapCutChromeTool(id = "captions", label = "Captions"),
        CapCutChromeTool(id = "magic", label = "Magic", badge = "New")
    )

    /** Contextual clip toolbar shown when a timeline clip is selected. */
    val clipToolbarItems: List<CapCutChromeTool> = listOf(
        CapCutChromeTool(id = "split", label = "Split"),
        CapCutChromeTool(id = "volume", label = "Volume"),
        CapCutChromeTool(id = "animations", label = "Animations"),
        CapCutChromeTool(id = "effects", label = "Effects"),
        CapCutChromeTool(id = "speed", label = "Speed"),
        CapCutChromeTool(id = "magic", label = "Magic"),
        CapCutChromeTool(id = "delete", label = "Delete", isDestructive = true)
    )

    /** Text submenu strip shown under the text editor sheet. */
    val textSubmenuItems: List<CapCutTextSubmenuItem> = listOf(
        CapCutTextSubmenuItem(id = "ai_text_fx", label = "AI text FX", badge = "New"),
        CapCutTextSubmenuItem(id = "add_text", label = "Add text"),
        CapCutTextSubmenuItem(id = "auto_captions", label = "Auto captions"),
        CapCutTextSubmenuItem(id = "stickers", label = "Stickers"),
        CapCutTextSubmenuItem(id = "draw", label = "Draw")
    )

    /** Top tabs inside the CapCut-style text editor panel. */
    val textPanelTabs: List<String> = listOf(
        "Templates",
        "Fonts",
        "Styles",
        "Effects",
        "Animations",
        "Bubbles"
    )

    /** Category filter chips for the text template gallery. */
    val textCategories: List<String> = listOf(
        "All",
        "Trending",
        "Christmas",
        "Neon",
        "Cinema",
        "Bold",
        "Vlog",
        "Retro"
    )

    /** Cosmetic resolution / AI UHD preset labels (all 100% free & local). */
    val aiUhdOptions: List<String> = listOf(
        "AI UHD · Clean HD",
        "1080p · 60 fps",
        "1080p · 30 fps",
        "720p · Fast"
    )
}
