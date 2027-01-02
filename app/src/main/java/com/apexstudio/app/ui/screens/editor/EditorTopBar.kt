package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.ui.components.BuildIdentityDialog
import com.apexstudio.app.ui.components.PremiumGroupedButton
import com.apexstudio.app.ui.theme.EditorPalette

/**
 * Editor top chrome (Prince order, 2 Jan 2027):
 * "top sirf chota Export, title/Saved/1080P hatao" — the visible row is only
 * a compact back arrow and a small Export button. The project title, the
 * Saved/Saving status line, the 1080P resolution chip and the Fit/Cover row
 * are GONE from the chrome. Resolution and preview framing stay available in
 * the export sheet; fullscreen lives beside the transport row.
 *
 * The build-identity dialog (exact commit / CI run) stays reachable via a
 * long-press on the back arrow so diagnostics are not lost.
 *
 * Legacy parameters are kept so existing call sites compile unchanged; they
 * no longer render chrome.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TopAppBarSection(
    title: String = "ApexStudio",
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    resolution: String = "1080P",
    onSelectResolution: (String) -> Unit = {},
    onResolutionClick: (() -> Unit)? = null,
    isCoverMode: Boolean = false,
    onToggleCoverMode: () -> Unit = {},
    onFullscreenToggle: () -> Unit = {},
    onBack: () -> Unit = {},
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
    onHelp: () -> Unit = {},
    onExport: () -> Unit = {},
    projectId: String = "",
    exportEnabled: Boolean = true,
    resolutionEnabled: Boolean = true,
    projectSaveStatus: com.apexstudio.app.presentation.state.ProjectSaveStatus =
        com.apexstudio.app.presentation.state.ProjectSaveStatus.SAVED,
    projectSaveError: String? = null,
    onRetrySave: () -> Unit = {}
) {
    var showBuildIdentity by remember { mutableStateOf(false) }
    if (showBuildIdentity) {
        BuildIdentityDialog(onDismiss = { showBuildIdentity = false })
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .combinedClickable(
                    role = Role.Button,
                    onClick = onBack,
                    onLongClick = { showBuildIdentity = true }
                )
                .semantics {
                    contentDescription = "Back to projects"
                    customActions = listOf(
                        CustomAccessibilityAction("Build identity") {
                            showBuildIdentity = true
                            true
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = EditorPalette.TextPrimary,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(Modifier.weight(1f))

        // Chota Export — the only control in the top row (Prince, 2 Jan 2027).
        PremiumGroupedButton(
            icon = null,
            label = "Export",
            onClick = onExport,
            enabled = exportEnabled,
            height = 30.dp,
            contentDescription = "Export"
        )
        Spacer(Modifier.width(2.dp))
    }
}
