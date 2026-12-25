package com.apexstudio.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

data class BottomNavItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val active: Boolean = false,
    val selectedColor: Color? = null,
    /** Big raised centre "+" create button instead of a normal tab cell. */
    val centreAction: Boolean = false
)

@Composable
fun BottomNavBar(
    current: String,
    onSelect: (String) -> Unit,
    items: List<BottomNavItem> = defaultNavItems(current),
    referenceStyle: Boolean = false,
    /** Light dashboard chrome (Home/Library): white bar, dark labels. */
    lightStyle: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (lightStyle) Modifier.background(Color.White) else if (referenceStyle) Modifier.background(Color.Black) else Modifier.background(
                Brush.verticalGradient(
                    listOf(
                        Color.Transparent,
                        colors.background.copy(alpha = 0.95f),
                        colors.background
                    )
                )
            ))
            // Prince, 17 Dec 2026: neeche wale buttons mobile ke system
            // navigation buttons se UPAR rakho. enableEdgeToEdge() ki wajah
            // se bar system bar ke peeche chala jata tha aur labels kat
            // rahe thay. Background pehle lagta hai taake bar ka rang
            // system-bar wali jagah tak jaye, phir navigationBarsPadding
            // asal buttons ko system bar (3-button aur gesture dono) se
            // upar utha deta hai. (CI retrigger: Maven plugin-resolve flake.)
            .navigationBarsPadding()
            .padding(horizontal = if (referenceStyle) 0.dp else 10.dp, vertical = if (referenceStyle) 2.dp else 8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag(if (referenceStyle) "bottom-nav-reference-style" else "bottom-nav-glass-style")
                .then(if (referenceStyle) Modifier else Modifier
                    .clip(RoundedCornerShape(22.dp))
                    .background(colors.surface.copy(alpha = 0.94f))
                    .border(1.dp, colors.outline, RoundedCornerShape(22.dp)))
                .padding(vertical = if (referenceStyle) 3.dp else 8.dp, horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (item in items) {
                if (item.centreAction) {
                    BottomNavCentreAction(item, onSelect = { onSelect(item.id) })
                } else {
                    BottomNavCell(item, item.id == current, referenceStyle, lightStyle, Modifier.weight(1f), onSelect = { onSelect(item.id) })
                }
            }
        }
    }
}

@Composable
private fun BottomNavCell(item: BottomNavItem, isActive: Boolean, referenceStyle: Boolean, lightStyle: Boolean = false, modifier: Modifier = Modifier, onSelect: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    // On the light dashboard the dark-theme cyan accent is too pale on
    // white, so the active item uses Apex violet and inactive labels ink.
    val accent = item.selectedColor ?: if (lightStyle) Color(0xFF5B2EE5) else colors.primary
    val inactiveTint = if (lightStyle) Color(0xFF4B5565) else colors.onSurfaceVariant
    val tint by animateColorAsState(
        if (isActive) accent else inactiveTint,
        label = "nav-tint"
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onSelect)
            .padding(horizontal = 2.dp, vertical = 4.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(36.dp)
        ) {
            if (isActive && !referenceStyle) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(50))
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    accent.copy(alpha = 0.35f),
                                    accent.copy(alpha = 0.0f)
                                )
                            )
                        )
                )
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(RoundedCornerShape(50))
                        .background(accent.copy(alpha = 0.18f))
                        .border(1.dp, accent, RoundedCornerShape(50))
                )
            }
            Icon(item.icon, null, tint = tint, modifier = Modifier.size(if (referenceStyle) 23.dp else 20.dp))
        }
        Spacer(Modifier.height(2.dp))
        Text(
            item.label,
            color = tint,
            modifier = Modifier.testTag("bottom-nav-label-${item.id}"),
            style = if (referenceStyle) {
                MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp)
            } else {
                MaterialTheme.typography.labelSmall
            },
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
        )
        if (isActive && item.selectedColor != null) {
            Spacer(Modifier.height(4.dp))
            Box(Modifier.width(42.dp).height(2.dp).clip(RoundedCornerShape(50)).background(accent))
        }
    }
}

@Composable
private fun BottomNavCentreAction(item: BottomNavItem, onSelect: () -> Unit) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(54.dp)
            .shadow(8.dp, RoundedCornerShape(50))
            .clip(RoundedCornerShape(50))
            .background(Color(0xFF00E5FF))
            .clickable(onClick = onSelect)
            .testTag("bottom-nav-centre-${item.id}")
    ) {
        Icon(item.icon, contentDescription = item.label, tint = Color.Black, modifier = Modifier.size(28.dp))
    }
}

fun defaultNavItems(current: String): List<BottomNavItem> = listOf(
    BottomNavItem("home", "Home", Icons.Default.Home, current == "home"),
    BottomNavItem("edit", "Edit", Icons.Default.Tune, current == "edit"),
    BottomNavItem("color", "Color", Icons.Default.Palette, current == "color"),
    BottomNavItem("audio", "Audio", Icons.Default.GraphicEq, current == "audio"),
    BottomNavItem("lenses", "Lenses", Icons.Default.Face, current == "lenses")
)
