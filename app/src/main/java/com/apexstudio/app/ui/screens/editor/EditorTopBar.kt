package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.apexstudio.app.presentation.state.ProjectSaveStatus
import com.apexstudio.app.ui.components.BuildIdentityDialog
import com.apexstudio.app.ui.components.PremiumGroupedButton
import com.apexstudio.app.ui.theme.EditorPalette

/**
 * Compact editor top bar (Prince order, 2 Jan 2027): only Back on the left
 * and the small Export button on the right. The old title number, Saved
 * status, 1080P pill, Fit/Cover switch and second-row fullscreen button are
 * gone; Fullscreen and Keyframe live beside the transport controls.
 * Long-press Back still opens the build identity dialog.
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
    projectSaveStatus: ProjectSaveStatus = ProjectSaveStatus.SAVED,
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
            .height(44.dp)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .combinedClickable(
                    role = Role.Button,
                    onClick = onBack,
                    onLongClick = { showBuildIdentity = true }
                )
                .semantics { contentDescription = "Back to projects" },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = null,
                tint = EditorPalette.TextPrimary,
                modifier = Modifier.size(22.dp)
            )
        }

        Spacer(Modifier.weight(1f))

        PremiumGroupedButton(
            icon = null,
            label = "Export",
            onClick = onExport,
            enabled = exportEnabled,
            height = 32.dp,
            contentDescription = "Export"
        )
    }
}
