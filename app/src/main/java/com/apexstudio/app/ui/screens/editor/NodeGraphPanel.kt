package com.apexstudio.app.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.apexstudio.app.domain.model.EffectParam
import com.apexstudio.app.domain.model.EffectStack
import com.apexstudio.app.domain.model.GraphNode
import com.apexstudio.app.domain.model.GraphNodeKind
import com.apexstudio.app.domain.model.MaskShape
import com.apexstudio.app.domain.model.MediaClip
import com.apexstudio.app.domain.model.NodeGraph
import com.apexstudio.app.domain.model.VideoMask
import com.apexstudio.app.domain.model.WorkspaceEffect
import com.apexstudio.app.ui.theme.EditorPalette
import java.util.Locale
import kotlin.math.roundToInt

/**
 * "Node graph" — a visual editor over the clip's real render chain:
 * Clip -> effect/colour nodes (the same list "Effects on this clip"
 * edits, in the same order) -> mask node -> Output. Every change calls
 * [onDraftChange] immediately and the host feeds the draft to the live
 * preview, so what the user sees is what export renders. It is a linear
 * chain, not a branching compositor, and the panel says so plainly.
 * Apply/Cancel stay with the host, which owns the commit boundary.
 */
@Composable
internal fun NodeGraphPanel(
    originalClip: MediaClip,
    draftEffects: List<WorkspaceEffect>,
    draftMask: VideoMask?,
    targetReason: String?,
    onDraftChange: (List<WorkspaceEffect>, VideoMask?) -> Unit,
    onApply: () -> Boolean,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val graph = NodeGraph.build(originalClip.name, draftEffects, draftMask)
    var expandedNodeId by remember(originalClip.id) { mutableStateOf<String?>(null) }
    var picking by remember(originalClip.id) { mutableStateOf(false) }
    var message by remember(originalClip.id) { mutableStateOf<String?>(null) }
    val dirty = draftEffects != originalClip.workspaceEffects || draftMask != originalClip.mask

    Column(modifier.fillMaxSize().testTag("node-graph-panel")) {
        Text(
            "Nodes uper se neeche juday hain, clip se output tak. Node par tap = uski settings. " +
                "Preview foran badalta hai aur export mein wohi aayega. " +
                "Colour grade aur baqi tools apni jagah se lagte hain, effects ke baad aur mask se pehle.",
            fontSize = 11.sp, lineHeight = 14.sp, color = EditorPalette.TextSecondary
        )
        if (picking) {
            AddNodePicker(
                showMaskEntry = draftMask == null,
                onPickEffect = { entry ->
                    // trimEndMs can be the Long.MAX_VALUE "to end of source"
                    // sentinel; the node must end at the real source end.
                    val effectiveTrimEndMs = if (originalClip.trimEndMs == Long.MAX_VALUE) {
                        originalClip.durationMs
                    } else originalClip.trimEndMs
                    val next = EffectStack.added(
                        draftEffects, entry.id, originalClip.trimStartMs, effectiveTrimEndMs,
                        durationMs = originalClip.durationMs
                    )
                    if (next == draftEffects) {
                        message = if (!EffectStack.canAdd(draftEffects)) {
                            "Is clip par pehle hi ${EffectStack.MAX_EFFECTS_PER_CLIP} nodes hain. " +
                                "Ek hatao, phir naya jodo."
                        } else {
                            "Yeh node is clip par nahi jud saka."
                        }
                    } else {
                        onDraftChange(next, draftMask)
                        message = "${entry.label} node jud gaya. Apply dabao to save ho jayega."
                        picking = false
                        expandedNodeId = "effect-${next.lastIndex}"
                    }
                },
                onPickMask = {
                    onDraftChange(draftEffects, VideoMask.default(MaskShape.ELLIPSE))
                    message = "Mask node jud gaya. Apply dabao to save ho jayega."
                    picking = false
                    expandedNodeId = "mask"
                },
                onBack = { picking = false },
                modifier = Modifier.weight(1f)
            )
        } else {
            Column(
                Modifier.weight(1f).fillMaxWidth().padding(top = 6.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                graph.nodes.forEachIndexed { index, node ->
                    NodeCard(
                        node = node,
                        isExpanded = expandedNodeId == node.nodeId,
                        onToggleExpand = {
                            expandedNodeId = if (expandedNodeId == node.nodeId) null else node.nodeId
                        },
                        draftEffects = draftEffects,
                        draftMask = draftMask,
                        onDraftChange = onDraftChange,
                        onExpandNode = { expandedNodeId = it }
                    )
                    if (index < graph.nodes.lastIndex) ConnectorLine()
                }
            }
        }

        message?.let {
            Text(it, fontSize = 11.sp, color = EditorPalette.NeonCyan, modifier = Modifier.padding(top = 4.dp))
        }
        targetReason?.let {
            Text(it, fontSize = 10.sp, color = EditorPalette.Warning, modifier = Modifier.padding(top = 4.dp))
        }
        Row(
            Modifier.fillMaxWidth().height(46.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onCancel, modifier = Modifier.testTag("node-graph-cancel")) {
                Text("Cancel", color = EditorPalette.TextPrimary)
            }
            if (!picking) {
                TextButton(
                    onClick = { picking = true; message = null },
                    modifier = Modifier.testTag("node-graph-add")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = EditorPalette.NeonCyan)
                    Text("Add node", color = EditorPalette.NeonCyan)
                }
            }
            Button(
                onClick = {
                    if (!onApply()) {
                        message = "The project changed. Close this and select the clip again."
                    }
                },
                enabled = targetReason == null && dirty,
                modifier = Modifier.testTag("node-graph-apply")
            ) { Text("Apply") }
        }
    }
}

/** Visible wire between two node cards: port dot, line, port dot. */
@Composable
private fun ConnectorLine() {
    Box(Modifier.fillMaxWidth().height(22.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(EditorPalette.NeonCyan))
            Box(Modifier.width(2.dp).height(8.dp).background(EditorPalette.BorderGlass))
            Box(Modifier.size(7.dp).clip(CircleShape).background(EditorPalette.NeonCyan))
        }
    }
}

@Composable
private fun NodeCard(
    node: GraphNode,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    draftEffects: List<WorkspaceEffect>,
    draftMask: VideoMask?,
    onDraftChange: (List<WorkspaceEffect>, VideoMask?) -> Unit,
    onExpandNode: (String?) -> Unit
) {
    val fixed = node.kind == GraphNodeKind.SOURCE || node.kind == GraphNodeKind.OUTPUT
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(EditorPalette.BgSurface)
            .border(
                1.dp,
                if (isExpanded) EditorPalette.NeonCyan else EditorPalette.BorderGlass,
                RoundedCornerShape(12.dp)
            )
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("node-graph-node-${node.nodeId}")
    ) {
        Row(
            Modifier.fillMaxWidth()
                .then(if (fixed) Modifier else Modifier.clickable { onToggleExpand() }),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "●",
                fontSize = 13.sp,
                color = when (node.kind) {
                    GraphNodeKind.SOURCE, GraphNodeKind.OUTPUT -> EditorPalette.NeonCyan
                    GraphNodeKind.COLOUR -> EditorPalette.NeonCyan
                    GraphNodeKind.EFFECT, GraphNodeKind.MASK -> EditorPalette.NeonPink
                }
            )
            Column(
                Modifier.weight(1f).padding(horizontal = 8.dp)
                    .alpha(if (node.enabled) 1f else 0.5f)
            ) {
                Text(node.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                Text(
                    node.description + if (node.enabled) "" else " · Off (bypass)",
                    fontSize = 10.sp, lineHeight = 12.sp,
                    color = EditorPalette.TextSecondary, maxLines = 2
                )
            }
            if (fixed) {
                Text("Hamesha rehta hai", fontSize = 10.sp, color = EditorPalette.TextSecondary)
            } else {
                Icon(
                    if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (isExpanded) "Band karo" else "Settings kholo",
                    tint = EditorPalette.TextSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        if (isExpanded && !fixed) {
            when (node.kind) {
                GraphNodeKind.EFFECT, GraphNodeKind.COLOUR -> {
                    val index = node.effectIndex
                    val effect = index?.let { draftEffects.getOrNull(it) }
                    if (index != null && effect != null) {
                        EffectNodeInspector(
                            index = index,
                            effect = effect,
                            count = draftEffects.size,
                            nodeId = node.nodeId,
                            onToggle = { on ->
                                onDraftChange(EffectStack.withEnabled(draftEffects, index, on), draftMask)
                            },
                            onParam = { param, value ->
                                onDraftChange(NodeGraph.withParam(draftEffects, index, param, value), draftMask)
                            },
                            onMove = { to ->
                                onDraftChange(EffectStack.moved(draftEffects, index, to), draftMask)
                                onExpandNode("effect-$to")
                            },
                            onDelete = {
                                onDraftChange(EffectStack.removedAt(draftEffects, index), draftMask)
                                onExpandNode(null)
                            }
                        )
                    }
                }
                GraphNodeKind.MASK -> {
                    draftMask?.let { mask ->
                        MaskNodeInspector(
                            mask = mask,
                            onMaskChange = { onDraftChange(draftEffects, it) },
                            onDelete = {
                                onDraftChange(draftEffects, null)
                                onExpandNode(null)
                            }
                        )
                    }
                }
                GraphNodeKind.SOURCE, GraphNodeKind.OUTPUT -> Unit
            }
        }
    }
}

@Composable
private fun EffectNodeInspector(
    index: Int,
    effect: WorkspaceEffect,
    count: Int,
    nodeId: String,
    onToggle: (Boolean) -> Unit,
    onParam: (EffectParam, Float) -> Unit,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Node on/off (bypass)", fontSize = 11.sp, modifier = Modifier.weight(1f))
            Switch(
                checked = effect.enabled,
                onCheckedChange = onToggle,
                modifier = Modifier.testTag("node-graph-toggle-$nodeId")
                    .semantics { contentDescription = "Node on or off" }
            )
        }
        val params = listOf(
            EffectParam.STRENGTH to "Strength",
            EffectParam.EXPOSURE to "Exposure (roshni)",
            EffectParam.CONTRAST to "Contrast",
            EffectParam.SATURATION to "Saturation (rang)",
            EffectParam.BLOOM to "Bloom (glow)",
            EffectParam.GRAIN to "Grain (dana)",
            EffectParam.TEMPERATURE to "Temperature (garam-thanda)"
        )
        params.forEach { (param, label) ->
            NodeSliderRow(
                label = label,
                value = NodeGraph.paramValue(effect, param),
                range = NodeGraph.paramRange(param),
                enabled = effect.enabled,
                onValueChange = { onParam(param, it) }
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { onMove(index - 1) }, enabled = index > 0) {
                Text("↑ Uper le jao", fontSize = 11.sp)
            }
            TextButton(onClick = { onMove(index + 1) }, enabled = index < count - 1) {
                Text("↓ Neeche le jao", fontSize = 11.sp)
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(36.dp).testTag("node-graph-delete-$nodeId")
            ) {
                Icon(
                    Icons.Default.DeleteOutline,
                    contentDescription = "Node hatao",
                    tint = EditorPalette.NeonPink
                )
            }
        }
        Text(
            "Uper/neeche karne se node chain mein dobara jud jata hai — preview aur export dono mein yahi order chalega.",
            fontSize = 10.sp, color = EditorPalette.TextSecondary
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MaskNodeInspector(
    mask: VideoMask,
    onMaskChange: (VideoMask) -> Unit,
    onDelete: () -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Node on/off (bypass)", fontSize = 11.sp, modifier = Modifier.weight(1f))
            Switch(
                checked = mask.enabled,
                onCheckedChange = { onMaskChange(mask.copy(enabled = it)) },
                modifier = Modifier.testTag("node-graph-toggle-mask")
                    .semantics { contentDescription = "Mask node on or off" }
            )
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            NodeGraph.addableMaskShapes.forEach { shape ->
                FilterChip(
                    selected = mask.shape == shape,
                    onClick = { onMaskChange(mask.copy(shape = shape)) },
                    label = { Text(shape.label, fontSize = 10.sp, maxLines = 1) },
                    modifier = Modifier.testTag("node-graph-mask-shape-${shape.name}")
                )
            }
        }
        NodeSliderRow("Feather (kinara naram)", mask.feather, 0f..1f, mask.enabled) {
            onMaskChange(NodeGraph.withMaskParam(mask, feather = it))
        }
        NodeSliderRow("Opacity", mask.opacity, 0f..1f, mask.enabled) {
            onMaskChange(NodeGraph.withMaskParam(mask, opacity = it))
        }
        NodeSliderRow("Width (chaudai)", mask.sizeX, 0.05f..1f, mask.enabled) {
            onMaskChange(NodeGraph.withMaskParam(mask, sizeX = it))
        }
        NodeSliderRow("Height (unchai)", mask.sizeY, 0.05f..1f, mask.enabled) {
            onMaskChange(NodeGraph.withMaskParam(mask, sizeY = it))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Invert (bahar wala hissa rakho)", fontSize = 11.sp, modifier = Modifier.weight(1f))
            Switch(
                checked = mask.invert,
                onCheckedChange = { onMaskChange(mask.copy(invert = it)) },
                modifier = Modifier.semantics { contentDescription = "Mask invert" }
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier.size(36.dp).testTag("node-graph-delete-mask")
            ) {
                Icon(
                    Icons.Default.DeleteOutline,
                    contentDescription = "Mask node hatao",
                    tint = EditorPalette.NeonPink
                )
            }
        }
        Text(
            "Mask ki jagah aur size video par drag karke bhi badal sakte ho Mask tool se; yahan shape aur kinara set hota hai.",
            fontSize = 10.sp, color = EditorPalette.TextSecondary
        )
    }
}

@Composable
private fun NodeSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onValueChange: (Float) -> Unit
) {
    val safeValue = if (value.isFinite()) {
        value.coerceIn(range.start, range.endInclusive)
    } else range.start
    val percent = ((safeValue - range.start) / (range.endInclusive - range.start) * 100f).roundToInt()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 10.sp, color = EditorPalette.TextSecondary, modifier = Modifier.width(118.dp))
        Slider(
            value = safeValue,
            onValueChange = onValueChange,
            valueRange = range,
            enabled = enabled,
            modifier = Modifier.weight(1f).height(32.dp)
                .semantics { contentDescription = label }
        )
        Text(
            String.format(Locale.US, "%d%%", percent),
            fontSize = 10.sp, color = EditorPalette.TextSecondary,
            modifier = Modifier.width(36.dp)
        )
    }
}

@Composable
private fun AddNodePicker(
    showMaskEntry: Boolean,
    onPickEffect: (EffectStack.CatalogEntry) -> Unit,
    onPickMask: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var query by remember { mutableStateOf("") }
    val shown = remember(query) {
        EffectStack.catalog.filter { entry ->
            query.isBlank() ||
                entry.label.contains(query, ignoreCase = true) ||
                entry.description.contains(query, ignoreCase = true) ||
                entry.group.contains(query, ignoreCase = true)
        }
    }
    Column(modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack, modifier = Modifier.testTag("node-graph-picker-back")) {
                Text("← Graph par wapas", color = EditorPalette.NeonCyan, fontSize = 12.sp)
            }
            Text(
                "Node chuno, chain ke aakhir mein jud jayega",
                fontSize = 11.sp, color = EditorPalette.TextSecondary
            )
        }
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            label = { Text("Search nodes", fontSize = 12.sp) },
            modifier = Modifier.fillMaxWidth().testTag("node-graph-search")
        )
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth().padding(top = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (showMaskEntry) {
                item(key = "mask-entry") {
                    PickerRow(
                        label = "Mask node",
                        description = "Picture ka sirf ek hissa rakho (ellipse, rectangle waghera)",
                        group = "Mask",
                        testTag = "node-graph-pick-mask",
                        onClick = onPickMask
                    )
                }
            }
            items(shown, key = { it.id }) { entry ->
                PickerRow(
                    label = entry.label,
                    description = entry.description,
                    group = entry.group,
                    testTag = "node-graph-pick-${entry.id}",
                    onClick = { onPickEffect(entry) }
                )
            }
        }
    }
}

@Composable
private fun PickerRow(
    label: String,
    description: String,
    group: String,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(EditorPalette.BgSurface)
            .border(1.dp, EditorPalette.BorderGlass, RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag)
            .semantics(mergeDescendants = true) {
                contentDescription = "Add $label node: $description"
            }
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                modifier = Modifier.weight(1f))
            Text(group, fontSize = 9.sp, color = EditorPalette.NeonCyan, maxLines = 1)
        }
        Text(description, fontSize = 10.sp, color = EditorPalette.TextSecondary, maxLines = 2)
    }
}
