package com.apexstudio.app.ui.screens.templates

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.data.template.v2.ApexTemplates1000
import com.apexstudio.app.data.templatecard.TemplateCardImages
import com.apexstudio.app.ui.theme.ApexPalette
import coil.compose.AsyncImage

/**
 * V2 1000-template gallery: 2-column portrait cards, New-first order,
 * New badge, tap to demo, Apply callback.
 */
@Composable
fun TemplateGalleryScreenV2(
    onBack: () -> Unit,
    onApplyTemplate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val templates = ApexTemplates1000.ALL
    var selectedId by remember { mutableStateOf<String?>(null) }
    val selected = templates.firstOrNull { it.id == selectedId }

    if (selected != null) {
        Box(
            modifier = modifier.fillMaxSize().background(ApexPalette.BgBase).statusBarsPadding()
        ) {
            Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(selected.name, color = ApexPalette.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("${selected.category} · ${selected.durationSec}s · ${selected.aspectRatio}", color = ApexPalette.TextSecondary, fontSize = 12.sp)
                Spacer(Modifier.height(16.dp))
                Button(onClick = { onApplyTemplate(selected.id) }) { Text("Apply") }
                Spacer(Modifier.height(8.dp))
                Button(onClick = { selectedId = null }) { Text("Back") }
            }
        }
        return
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier.fillMaxSize().background(ApexPalette.BgBase).statusBarsPadding().navigationBarsPadding(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(2) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(ApexPalette.BgElevated)) {
                    Icon(Icons.Default.ArrowBack, contentDescription = "Back", tint = ApexPalette.TextPrimary, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(10.dp))
                Text("Templates V2", color = ApexPalette.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
        items(templates, key = { it.id }) { tpl ->
            val card = TemplateCardImages.ALL.firstOrNull { it.category == tpl.category }
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(ApexPalette.BgElevated).clickable { selectedId = tpl.id }.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier.fillMaxWidth().aspectRatio(0.5625f).clip(RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (card != null) {
                        AsyncImage(model = card.imageUrl, contentDescription = "card", modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    } else {
                        Box(Modifier.fillMaxSize().background(Color(0xFF1a1a2e)))
                    }
                    // New badge for trending/new templates
                    if (tpl.badge == "new" || tpl.badge == "trending") {
                        Box(
                            modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clip(RoundedCornerShape(999.dp)).background(Color(0xFF00F0FF)).padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text("New", color = Color.Black, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text(tpl.name, color = ApexPalette.TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${tpl.durationSec}s · ${tpl.category} · ${tpl.slotCount} clips", color = ApexPalette.TextSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Button(onClick = { onApplyTemplate(tpl.id) }, modifier = Modifier.fillMaxWidth().height(40.dp)) {
                    Text("Apply", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}