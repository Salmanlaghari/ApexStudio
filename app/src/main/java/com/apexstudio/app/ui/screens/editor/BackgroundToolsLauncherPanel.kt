package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette
import com.apexstudio.app.ui.components.PremiumGroupedButton

@Composable
fun BackgroundToolsLauncherPanel(
    onOpenAiBackground: () -> Unit,
    onOpenBackgroundRemoval: () -> Unit = {},
    onOpenChromaWallpaper: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            .background(ApexPalette.BgSurface)
            .padding(18.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("Background tools", color = ApexPalette.TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text("Choose a real processed-background workflow", color = ApexPalette.TextPrimary.copy(alpha = 0.66f), fontSize = 11.sp)
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = ApexPalette.TextPrimary)
            }
        }
        Spacer(Modifier.height(12.dp))
        PremiumGroupedButton(
            icon = null,
            label = "AI background replacement",
            onClick = onOpenAiBackground,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        PremiumGroupedButton(
            icon = null,
            label = "Background removal (preview)",
            onClick = onOpenBackgroundRemoval,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        PremiumGroupedButton(
            icon = null,
            label = "Chroma key + wallpapers",
            onClick = onOpenChromaWallpaper,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
