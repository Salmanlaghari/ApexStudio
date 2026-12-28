package com.apexstudio.app.ui.screens.editor

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropSquare
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VolumeDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.ui.theme.EditorPalette as ApexPalette

data class ProToolItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val group: String
)

val PRO_TOOL_ITEMS: List<ProToolItem> = listOf(
    ProToolItem(
        id = "keyframes",
        title = "Keyframe graph",
        subtitle = "Animate position, scale and opacity",
        group = "Motion"
    ),
    ProToolItem(
        id = "speed",
        title = "Speed curve",
        subtitle = "Slow-mo and fast ramps",
        group = "Motion"
    ),
    ProToolItem(
        id = "freeze",
        title = "Freeze frame",
        subtitle = "Hold one frame as a photo moment",
        group = "Motion"
    ),
    ProToolItem(
        id = "reverse",
        title = "Reverse",
        subtitle = "Play the clip backwards",
        group = "Motion"
    ),
    ProToolItem(
        id = "stabilise",
        title = "Stabilise",
        subtitle = "Smooth shaky footage",
        group = "Motion"
    ),
    ProToolItem(
        id = "camera_tracking",
        title = "Camera Tracking",
        subtitle = "One-click follow (face + side/body) & FX",
        group = "Motion"
    ),
    ProToolItem(
        id = "tracking",
        title = "Pin & Sway",
        subtitle = "Pin points and make it move",
        group = "Motion"
    ),
    ProToolItem(
        id = "slice",
        title = "Slice Reveal",
        subtitle = "Video columns mein khulta hai — ready intro",
        group = "Motion"
    ),
    ProToolItem(
        id = "mask",
        title = "Mask shapes",
        subtitle = "Circle, rectangle and feather edges",
        group = "Look"
    ),
    ProToolItem(
        id = "chroma",
        title = "Chroma key",
        subtitle = "Remove a green or blue screen",
        group = "Look"
    ),
    ProToolItem(
        id = "colour",
        title = "Colour & CC",
        subtitle = "Grades, filters and looks",
        group = "Look"
    ),
    ProToolItem(
        id = "effects",
        title = "Effects stack",
        subtitle = "Layer effects on this clip",
        group = "Look"
    ),
    ProToolItem(
        id = "ducking",
        title = "Audio ducking",
        subtitle = "Music dips under voice",
        group = "Sound"
    ),
    ProToolItem(
        id = "fades",
        title = "Fade curves",
        subtitle = "Smooth volume in and out",
        group = "Sound"
    ),
    ProToolItem(
        id = "mixer",
        title = "Audio mixer",
        subtitle = "Levels for every track",
        group = "Sound"
    )
)

private fun proToolIcon(id: String): ImageVector {
    return when (id) {
        "keyframes" -> Icons.Filled.Timeline
        "speed" -> Icons.Filled.Speed
        "freeze" -> Icons.Filled.AcUnit
        "reverse" -> Icons.Filled.Replay
        "stabilise" -> Icons.Filled.Videocam
        "camera_tracking" -> Icons.Filled.CenterFocusStrong
        "tracking" -> Icons.Filled.PushPin
        "slice" -> Icons.Filled.Layers
        "mask" -> Icons.Filled.CropSquare
        "chroma" -> Icons.Filled.AutoAwesome
        "colour" -> Icons.Filled.Palette
        "effects" -> Icons.Filled.Layers
        "ducking" -> Icons.Filled.VolumeDown
        "fades" -> Icons.Filled.GraphicEq
        "beats" -> Icons.Filled.MusicNote
        "mixer" -> Icons.Filled.Tune
        else -> Icons.Filled.Star
    }
}

@Composable
fun ProToolsHubPanel(
    onTool: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgSurface = ApexPalette.BgSurface
    val bgBase = ApexPalette.BgBase
    val textPrimary = ApexPalette.TextPrimary
    val textSecondary = ApexPalette.TextSecondary
    val textTertiary = ApexPalette.TextTertiary
    val borderGlass = ApexPalette.BorderGlass
    val neonCyan = ApexPalette.NeonCyan
    val neonPurple = ApexPalette.NeonPurple

    var query by remember { mutableStateOf("") }
    var showGuidance by remember { mutableStateOf(true) }

    val filteredItems = remember(query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) {
            PRO_TOOL_ITEMS
        } else {
            PRO_TOOL_ITEMS.filter { item ->
                item.title.lowercase().contains(q) ||
                    item.subtitle.lowercase().contains(q) ||
                    item.group.lowercase().contains(q) ||
                    item.id.lowercase().contains(q)
            }
        }
    }

    val groupedItems = remember(filteredItems) {
        filteredItems.groupBy { it.group }
    }

    val groupOrder = listOf("Motion", "Look", "Sound")

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(
                RoundedCornerShape(
                    topStart = 28.dp,
                    topEnd = 28.dp
                )
            )
            .background(bgSurface)
            .border(
                width = 1.dp,
                color = borderGlass,
                shape = RoundedCornerShape(
                    topStart = 28.dp,
                    topEnd = 28.dp
                )
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(width = 40.dp, height = 4.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(textTertiary.copy(alpha = 0.45f))
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 22.dp, end = 16.dp, top = 18.dp, bottom = 4.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = "Pro tools",
                    color = textPrimary,
                    fontSize = 26.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp
                )
                Spacer(modifier = Modifier.height(5.dp))
                Text(
                    text = "Everything powerful, one tap away",
                    color = textSecondary,
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.Normal
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(ApexPalette.BgElevated)
                    .border(
                        width = 1.dp,
                        color = borderGlass,
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close pro tools",
                        tint = textPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        ProToolsSearchField(
            query = query,
            onQueryChange = { query = it },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 14.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (showGuidance) {
                SettingsGuidanceCard(
                    title = "Tap a tool to edit this clip",
                    message = "Tap any pro tool to open it for the selected clip. Changes apply instantly and most tools keep your previous edits from the timeline.",
                    onDismiss = { showGuidance = false },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(2.dp))
            }

            if (filteredItems.isEmpty()) {
                ProToolsEmptyState(
                    query = query,
                    onClear = { query = "" }
                )
            } else {
                groupOrder.forEach { group ->
                    val itemsInGroup = groupedItems[group].orEmpty()
                    if (itemsInGroup.isNotEmpty()) {
                        ProToolGroupHeader(
                            group = group,
                            accent = when (group) {
                                "Motion" -> neonCyan
                                "Look" -> neonPurple
                                else -> neonCyan
                            }
                        )

                        itemsInGroup.forEach { item ->
                            val globalIndex = PRO_TOOL_ITEMS.indexOf(item)
                            ProToolCard(
                                item = item,
                                index = if (globalIndex >= 0) globalIndex else 0,
                                onClick = { onTool(item.id) }
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }

                Text(
                    text = "Pro tools apply to the selected clip on the timeline.",
                    color = textTertiary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, bottom = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun ProToolsSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val bgElevated = ApexPalette.BgElevated
    val bgBase = ApexPalette.BgBase
    val textPrimary = ApexPalette.TextPrimary
    val textSecondary = ApexPalette.TextSecondary
    val textTertiary = ApexPalette.TextTertiary
    val borderGlass = ApexPalette.BorderGlass
    val neonCyan = ApexPalette.NeonCyan

    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.height(54.dp),
        singleLine = true,
        shape = RoundedCornerShape(18.dp),
        placeholder = {
            Text(
                text = "Search pro tools",
                color = textTertiary,
                fontSize = 15.sp
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = "Search",
                tint = textSecondary,
                modifier = Modifier.size(21.dp)
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Clear search",
                        tint = textSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        },
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = bgElevated,
            unfocusedContainerColor = bgBase,
            disabledContainerColor = bgElevated,
            focusedBorderColor = neonCyan.copy(alpha = 0.55f),
            unfocusedBorderColor = borderGlass,
            disabledBorderColor = borderGlass,
            cursorColor = neonCyan,
            focusedTextColor = textPrimary,
            unfocusedTextColor = textPrimary,
            disabledTextColor = textPrimary,
            focusedPlaceholderColor = textTertiary,
            unfocusedPlaceholderColor = textTertiary,
            focusedLeadingIconColor = textSecondary,
            unfocusedLeadingIconColor = textSecondary,
            focusedTrailingIconColor = textSecondary,
            unfocusedTrailingIconColor = textSecondary
        )
    )
}

@Composable
private fun ProToolGroupHeader(
    group: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val textTertiary = ApexPalette.TextTertiary

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 10.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(width = 18.dp, height = 3.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(accent)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = group.uppercase(),
            color = textTertiary,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.6.sp
        )
        Spacer(modifier = Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .height(1.dp)
                .background(ApexPalette.BorderGlass.copy(alpha = 0.55f))
        )
    }
}

@Composable
private fun ProToolCard(
    item: ProToolItem,
    index: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgElevated = ApexPalette.BgElevated
    val bgBase = ApexPalette.BgBase
    val textPrimary = ApexPalette.TextPrimary
    val textSecondary = ApexPalette.TextSecondary
    val textTertiary = ApexPalette.TextTertiary
    val borderGlass = ApexPalette.BorderGlass
    val neonCyan = ApexPalette.NeonCyan
    val neonPurple = ApexPalette.NeonPurple
    val gradientPrimary: Brush = ApexPalette.GradientPrimary

    var entered by remember(item.id) { mutableStateOf(false) }

    LaunchedEffect(item.id) {
        entered = true
    }

    val progress by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(
            durationMillis = 420,
            delayMillis = index * 55,
            easing = FastOutSlowInEasing
        ),
        label = "proToolCardIn_${item.id}"
    )

    val accent = when (item.group) {
        "Motion" -> neonCyan
        "Look" -> neonPurple
        else -> neonCyan
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .alpha(progress)
            .padding(top = ((1f - progress) * 10f).dp)
            .clip(RoundedCornerShape(20.dp))
            .background(bgElevated)
            .border(
                width = 1.dp,
                color = borderGlass,
                shape = RoundedCornerShape(20.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(brush = gradientPrimary),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(bgBase.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = proToolIcon(item.id),
                    contentDescription = item.title,
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(
            modifier = Modifier.weight(1f)
        ) {
            Text(
                text = item.title,
                color = textPrimary,
                fontSize = 16.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = item.subtitle,
                color = textSecondary,
                fontSize = 13.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(accent.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = item.group.uppercase(),
                    color = accent,
                    fontSize = 9.sp,
                    lineHeight = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }
        }

        Spacer(modifier = Modifier.width(10.dp))

        Icon(
            imageVector = Icons.Filled.KeyboardArrowRight,
            contentDescription = "Open ${item.title}",
            tint = textTertiary,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun ProToolsEmptyState(
    query: String,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgElevated = ApexPalette.BgElevated
    val textPrimary = ApexPalette.TextPrimary
    val textSecondary = ApexPalette.TextSecondary
    val textTertiary = ApexPalette.TextTertiary
    val borderGlass = ApexPalette.BorderGlass
    val neonCyan = ApexPalette.NeonCyan

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(bgElevated)
            .border(
                width = 1.dp,
                color = borderGlass,
                shape = RoundedCornerShape(22.dp)
            )
            .padding(horizontal = 22.dp, vertical = 30.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(neonCyan.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = neonCyan,
                modifier = Modifier.size(26.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "No pro tools found",
            color = textPrimary,
            fontSize = 18.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(7.dp))

        Text(
            text = if (query.isBlank()) {
                "Try a different search to find the tool you need."
            } else {
                "Nothing matches \u201C$query\u201D. Try searching by motion, look or sound."
            },
            color = textSecondary,
            fontSize = 14.sp,
            lineHeight = 19.sp,
            fontWeight = FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 8.dp)
        )

        if (query.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(neonCyan.copy(alpha = 0.16f))
                    .clickable { onClear() }
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "Clear search",
                    color = neonCyan,
                    fontSize = 14.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = "Motion \u00B7 Look \u00B7 Sound",
            color = textTertiary,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.2.sp
        )
    }
}
