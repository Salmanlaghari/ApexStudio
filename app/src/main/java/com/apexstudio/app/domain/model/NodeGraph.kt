package com.apexstudio.app.domain.model

/**
 * NodeGraph represents the linear render chain for a single clip.
 * Render order (identical in preview and export):
 *   Source -> workspaceEffects (in list order) -> Colour grade/beauty tools (from their own panels) -> Mask -> Output
 * The node graph is a visual editor over exactly that chain; it is NOT a branching compositor.
 * The nodes and edges below reflect the current draft state and are kept in sync with the effect stack.
 */
enum class GraphNodeKind { SOURCE, EFFECT, COLOUR, MASK, OUTPUT }

data class GraphNode(
    val nodeId: String,
    val kind: GraphNodeKind,
    val label: String,
    val description: String,
    val enabled: Boolean,
    val effectIndex: Int? = null
)

data class GraphEdge(
    val fromNodeId: String,
    val toNodeId: String
)

data class ClipNodeGraph(
    val nodes: List<GraphNode>,
    val edges: List<GraphEdge>
)

enum class EffectParam { STRENGTH, EXPOSURE, CONTRAST, SATURATION, BLOOM, GRAIN, TEMPERATURE }

object NodeGraph {
    /** Builds the node graph for a clip given its name, current effects, and optional mask. */
    fun build(
        clipName: String,
        effects: List<WorkspaceEffect>,
        mask: VideoMask?
    ): ClipNodeGraph {
        val nodes = mutableListOf<GraphNode>()
        val edges = mutableListOf<GraphEdge>()

        // SOURCE node
        val sourceNode = GraphNode(
            nodeId = "source",
            kind = GraphNodeKind.SOURCE,
            label = "Clip",
            description = clipName.ifBlank { "Your clip" },
            enabled = true
        )
        nodes.add(sourceNode)
        var lastNodeId = "source"

        // Effect nodes in list order
        effects.forEachIndexed { index, effect ->
            val isColourAdjust = effect.id == WorkspaceEffectPresets.COLOUR_ADJUST
            val kind = if (isColourAdjust) GraphNodeKind.COLOUR else GraphNodeKind.EFFECT
            val label = WorkspaceEffectPresets.label(effect.id)
            val description = EffectStack.describe(effect.id)
            val nodeId = "effect-$index"
            val node = GraphNode(
                nodeId = nodeId,
                kind = kind,
                label = label,
                description = description,
                enabled = effect.enabled,
                effectIndex = index
            )
            nodes.add(node)
            edges.add(GraphEdge(lastNodeId, nodeId))
            lastNodeId = nodeId
        }

        // MASK node if present
        mask?.let { m ->
            val maskNode = GraphNode(
                nodeId = "mask",
                kind = GraphNodeKind.MASK,
                label = "Mask · ${m.shape.label}",
                description = "Keeps only part of the picture visible",
                enabled = m.enabled
            )
            nodes.add(maskNode)
            edges.add(GraphEdge(lastNodeId, "mask"))
            lastNodeId = "mask"
        }

        // OUTPUT node
        val outputNode = GraphNode(
            nodeId = "output",
            kind = GraphNodeKind.OUTPUT,
            label = "Output",
            description = "What preview and export show",
            enabled = true
        )
        nodes.add(outputNode)
        edges.add(GraphEdge(lastNodeId, "output"))

        return ClipNodeGraph(nodes, edges)
    }

    /** Returns the allowed range for a given effect parameter. */
    fun paramRange(param: EffectParam): ClosedFloatingPointRange<Float> = when (param) {
        EffectParam.STRENGTH -> 0f..1f
        EffectParam.EXPOSURE -> -2f..2f
        EffectParam.CONTRAST -> 0.5f..1.5f
        EffectParam.SATURATION -> 0f..2f
        EffectParam.BLOOM -> 0f..1f
        EffectParam.GRAIN -> 0f..1f
        EffectParam.TEMPERATURE -> -1f..1f
    }

    /** Returns the current value of a parameter for a given effect. */
    fun paramValue(effect: WorkspaceEffect, param: EffectParam): Float = when (param) {
        EffectParam.STRENGTH -> effect.intensity
        EffectParam.EXPOSURE -> effect.exposure
        EffectParam.CONTRAST -> effect.contrast
        EffectParam.SATURATION -> effect.saturation
        EffectParam.BLOOM -> effect.bloom
        EffectParam.GRAIN -> effect.grain
        EffectParam.TEMPERATURE -> effect.temperature
    }

    /**
     * Returns a new effect list with the parameter at [index] set to [value] (clamped to range).
     * If index is out of bounds or value is non-finite, returns the original list unchanged.
     */
    fun withParam(
        effects: List<WorkspaceEffect>,
        index: Int,
        param: EffectParam,
        value: Float
    ): List<WorkspaceEffect> {
        if (index !in effects.indices || !value.isFinite()) return effects
        val range = paramRange(param)
        val clamped = value.coerceIn(range.start, range.endInclusive)
        val effect = effects[index]
        val newEffect = when (param) {
            EffectParam.STRENGTH -> effect.copy(intensity = clamped)
            EffectParam.EXPOSURE -> effect.copy(exposure = clamped)
            EffectParam.CONTRAST -> effect.copy(contrast = clamped)
            EffectParam.SATURATION -> effect.copy(saturation = clamped)
            EffectParam.BLOOM -> effect.copy(bloom = clamped)
            EffectParam.GRAIN -> effect.copy(grain = clamped)
            EffectParam.TEMPERATURE -> effect.copy(temperature = clamped)
        }
        return effects.toMutableList().also { it[index] = newEffect }
    }

    /**
     * Returns a new VideoMask with the given parameters updated (clamped to valid ranges).
     * Non-finite values are ignored. Uses copy() to preserve all other fields.
     */
    fun withMaskParam(
        mask: VideoMask,
        feather: Float? = null,
        opacity: Float? = null,
        sizeX: Float? = null,
        sizeY: Float? = null
    ): VideoMask {
        var newMask = mask
        feather?.let {
            if (it.isFinite()) newMask = newMask.copy(feather = it.coerceIn(0f, 1f))
        }
        opacity?.let {
            if (it.isFinite()) newMask = newMask.copy(opacity = it.coerceIn(0f, 1f))
        }
        sizeX?.let {
            if (it.isFinite()) newMask = newMask.copy(sizeX = it.coerceIn(0.05f, 1f))
        }
        sizeY?.let {
            if (it.isFinite()) newMask = newMask.copy(sizeY = it.coerceIn(0.05f, 1f))
        }
        return newMask
    }

    /** Shapes available for adding a new mask node (excludes DRAW and BLUR_FACE). */
    val addableMaskShapes: List<MaskShape> = listOf(
        MaskShape.RECTANGLE,
        MaskShape.ELLIPSE,
        MaskShape.CIRCLE,
        MaskShape.LINEAR,
        MaskShape.HEART,
        MaskShape.STAR,
        MaskShape.TRIANGLE,
        MaskShape.MIRROR
    )
}
