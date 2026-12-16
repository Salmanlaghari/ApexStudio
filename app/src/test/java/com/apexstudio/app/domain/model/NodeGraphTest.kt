package com.apexstudio.app.domain.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.builtins.ListSerializer
import org.junit.Assert
import org.junit.Test

class NodeGraphTest {

    @Test
    fun testBuildOrderSourceEffectsMaskOutputWithConsecutiveEdges() {
        val effects = listOf(
            WorkspaceEffect(WorkspaceEffectPresets.MONO, 0, 1000),
            WorkspaceEffect(WorkspaceEffectPresets.WARM, 0, 1000),
            WorkspaceEffect(WorkspaceEffectPresets.COLOUR_ADJUST, 0, 1000)
        )
        val mask = VideoMask.default()
        val graph = NodeGraph.build("TestClip", effects, mask)

        Assert.assertEquals(6, graph.nodes.size)
        Assert.assertEquals(GraphNodeKind.SOURCE, graph.nodes[0].kind)
        Assert.assertEquals("source", graph.nodes[0].nodeId)
        Assert.assertEquals(GraphNodeKind.EFFECT, graph.nodes[1].kind)
        Assert.assertEquals("effect-0", graph.nodes[1].nodeId)
        Assert.assertEquals(GraphNodeKind.EFFECT, graph.nodes[2].kind)
        Assert.assertEquals("effect-1", graph.nodes[2].nodeId)
        Assert.assertEquals(GraphNodeKind.COLOUR, graph.nodes[3].kind)
        Assert.assertEquals("effect-2", graph.nodes[3].nodeId)
        Assert.assertEquals(GraphNodeKind.MASK, graph.nodes[4].kind)
        Assert.assertEquals("mask", graph.nodes[4].nodeId)
        // output node is last
        Assert.assertEquals(GraphNodeKind.OUTPUT, graph.nodes[5].kind)
        Assert.assertEquals("output", graph.nodes[5].nodeId)

        Assert.assertEquals(5, graph.edges.size)
        Assert.assertEquals("source", graph.edges[0].fromNodeId)
        Assert.assertEquals("effect-0", graph.edges[0].toNodeId)
        Assert.assertEquals("effect-0", graph.edges[1].fromNodeId)
        Assert.assertEquals("effect-1", graph.edges[1].toNodeId)
        Assert.assertEquals("effect-1", graph.edges[2].fromNodeId)
        Assert.assertEquals("effect-2", graph.edges[2].toNodeId)
        Assert.assertEquals("effect-2", graph.edges[3].fromNodeId)
        Assert.assertEquals("mask", graph.edges[3].toNodeId)
        Assert.assertEquals("mask", graph.edges[4].fromNodeId)
        Assert.assertEquals("output", graph.edges[4].toNodeId)
    }

    @Test
    fun testColourAdjustIdGivesColourKind() {
        val effects = listOf(
            WorkspaceEffect(WorkspaceEffectPresets.COLOUR_ADJUST, 0, 1000)
        )
        val graph = NodeGraph.build("TestClip", effects, null)

        val colourNode = graph.nodes.find { it.nodeId == "effect-0" }
        Assert.assertNotNull(colourNode)
        Assert.assertEquals(GraphNodeKind.COLOUR, colourNode?.kind)
        Assert.assertEquals(WorkspaceEffectPresets.label(WorkspaceEffectPresets.COLOUR_ADJUST), colourNode?.label)
    }

    @Test
    fun testNoMaskNoMaskNode() {
        val effects = listOf(WorkspaceEffect(WorkspaceEffectPresets.MONO, 0, 1000))
        val graph = NodeGraph.build("TestClip", effects, null)

        val maskNode = graph.nodes.find { it.kind == GraphNodeKind.MASK }
        Assert.assertNull(maskNode)
        // edges should go from last effect to output
        val lastEdge = graph.edges.last()
        Assert.assertEquals("effect-0", lastEdge.fromNodeId)
        Assert.assertEquals("output", lastEdge.toNodeId)
    }

    @Test
    fun testBypassedEffectAndMaskNodesEnabledFalse() {
        val effects = listOf(
            WorkspaceEffect(WorkspaceEffectPresets.MONO, 0, 1000, enabled = false),
            WorkspaceEffect(WorkspaceEffectPresets.WARM, 0, 1000, enabled = true)
        )
        val mask = VideoMask.default().copy(enabled = false)
        val graph = NodeGraph.build("TestClip", effects, mask)

        val effect0 = graph.nodes.find { it.nodeId == "effect-0" }
        val effect1 = graph.nodes.find { it.nodeId == "effect-1" }
        val maskNode = graph.nodes.find { it.nodeId == "mask" }

        Assert.assertNotNull(effect0)
        Assert.assertNotNull(effect1)
        Assert.assertNotNull(maskNode)
        Assert.assertFalse(effect0!!.enabled)
        Assert.assertTrue(effect1!!.enabled)
        Assert.assertFalse(maskNode!!.enabled)
    }

    @Test
    fun testWithParamClampsAndIgnoresNaNOutOfRange() {
        var effects = listOf(WorkspaceEffect(WorkspaceEffectPresets.MONO, 0, 1000, intensity = 0.5f))
        val original = effects[0].intensity

        // Normal value
        effects = NodeGraph.withParam(effects, 0, EffectParam.STRENGTH, 0.8f)
        Assert.assertEquals(0.8f, effects[0].intensity, 0.0001f)

        // Clamp high
        effects = NodeGraph.withParam(effects, 0, EffectParam.STRENGTH, 5f)
        Assert.assertEquals(1f, effects[0].intensity, 0.0001f)

        // Clamp low
        effects = NodeGraph.withParam(effects, 0, EffectParam.STRENGTH, -1f)
        Assert.assertEquals(0f, effects[0].intensity, 0.0001f)

        // NaN ignored
        effects = NodeGraph.withParam(effects, 0, EffectParam.STRENGTH, Float.NaN)
        Assert.assertEquals(0f, effects[0].intensity, 0.0001f)

        // Out of range (inf) ignored
        effects = NodeGraph.withParam(effects, 0, EffectParam.STRENGTH, Float.POSITIVE_INFINITY)
        Assert.assertEquals(0f, effects[0].intensity, 0.0001f)

        effects = NodeGraph.withParam(effects, 0, EffectParam.STRENGTH, Float.NEGATIVE_INFINITY)
        Assert.assertEquals(0f, effects[0].intensity, 0.0001f)
    }

    @Test
    fun testParamRangeValues() {
        val strengthRange = NodeGraph.paramRange(EffectParam.STRENGTH)
        Assert.assertEquals(0f, strengthRange.start)
        Assert.assertEquals(1f, strengthRange.endInclusive)

        val exposureRange = NodeGraph.paramRange(EffectParam.EXPOSURE)
        Assert.assertEquals(-2f, exposureRange.start)
        Assert.assertEquals(2f, exposureRange.endInclusive)

        val contrastRange = NodeGraph.paramRange(EffectParam.CONTRAST)
        Assert.assertEquals(0.5f, contrastRange.start)
        Assert.assertEquals(1.5f, contrastRange.endInclusive)

        val saturationRange = NodeGraph.paramRange(EffectParam.SATURATION)
        Assert.assertEquals(0f, saturationRange.start)
        Assert.assertEquals(2f, saturationRange.endInclusive)

        val bloomRange = NodeGraph.paramRange(EffectParam.BLOOM)
        Assert.assertEquals(0f, bloomRange.start)
        Assert.assertEquals(1f, bloomRange.endInclusive)

        val grainRange = NodeGraph.paramRange(EffectParam.GRAIN)
        Assert.assertEquals(0f, grainRange.start)
        Assert.assertEquals(1f, grainRange.endInclusive)

        val temperatureRange = NodeGraph.paramRange(EffectParam.TEMPERATURE)
        Assert.assertEquals(-1f, temperatureRange.start)
        Assert.assertEquals(1f, temperatureRange.endInclusive)
    }

    @Test
    fun testWithMaskParamClamps() {
        var mask = VideoMask.default()

        mask = NodeGraph.withMaskParam(mask, feather = 0.5f)
        Assert.assertEquals(0.5f, mask.feather, 0.0001f)

        mask = NodeGraph.withMaskParam(mask, feather = 1.5f)
        Assert.assertEquals(1f, mask.feather, 0.0001f)

        mask = NodeGraph.withMaskParam(mask, feather = -0.2f)
        Assert.assertEquals(0f, mask.feather, 0.0001f)

        mask = NodeGraph.withMaskParam(mask, opacity = 0.7f)
        Assert.assertEquals(0.7f, mask.opacity, 0.0001f)

        mask = NodeGraph.withMaskParam(mask, opacity = 2f)
        Assert.assertEquals(1f, mask.opacity, 0.0001f)

        mask = NodeGraph.withMaskParam(mask, sizeX = 0.3f, sizeY = 0.4f)
        Assert.assertEquals(0.3f, mask.sizeX, 0.0001f)
        Assert.assertEquals(0.4f, mask.sizeY, 0.0001f)

        mask = NodeGraph.withMaskParam(mask, sizeX = 2f, sizeY = -1f)
        Assert.assertEquals(1f, mask.sizeX, 0.0001f)
        Assert.assertEquals(0.05f, mask.sizeY, 0.0001f)

        // NaN ignored
        mask = NodeGraph.withMaskParam(mask, feather = Float.NaN)
        Assert.assertEquals(0f, mask.feather, 0.0001f)
    }

    @Test
    fun testAddableMaskShapesExcludesDrawAndBlurFace() {
        val shapes = NodeGraph.addableMaskShapes
        Assert.assertFalse(shapes.contains(MaskShape.DRAW))
        Assert.assertFalse(shapes.contains(MaskShape.BLUR_FACE))
        Assert.assertTrue(shapes.contains(MaskShape.RECTANGLE))
        Assert.assertTrue(shapes.contains(MaskShape.ELLIPSE))
        Assert.assertTrue(shapes.contains(MaskShape.LINEAR))
        Assert.assertTrue(shapes.contains(MaskShape.CIRCLE))
        Assert.assertTrue(shapes.contains(MaskShape.HEART))
        Assert.assertTrue(shapes.contains(MaskShape.STAR))
        Assert.assertTrue(shapes.contains(MaskShape.TRIANGLE))
        Assert.assertTrue(shapes.contains(MaskShape.MIRROR))
    }

    @Test
    fun testReorderViaEffectStackMovedChangesBuildOrder() {
        var effects = listOf(
            WorkspaceEffect(WorkspaceEffectPresets.MONO, 0, 1000),
            WorkspaceEffect(WorkspaceEffectPresets.WARM, 0, 1000),
            WorkspaceEffect(WorkspaceEffectPresets.ICE, 0, 1000)
        )

        var graph = NodeGraph.build("TestClip", effects, null)
        var effectNodes = graph.nodes.filter { it.kind == GraphNodeKind.EFFECT }
        Assert.assertEquals("effect-0", effectNodes[0].nodeId)
        Assert.assertEquals("effect-1", effectNodes[1].nodeId)
        Assert.assertEquals("effect-2", effectNodes[2].nodeId)

        // Move e3 to front
        effects = EffectStack.moved(effects, 2, 0)
        graph = NodeGraph.build("TestClip", effects, null)
        effectNodes = graph.nodes.filter { it.kind == GraphNodeKind.EFFECT }
        Assert.assertEquals("effect-0", effectNodes[0].nodeId) // was e3
        Assert.assertEquals("effect-1", effectNodes[1].nodeId) // was e1
        Assert.assertEquals("effect-2", effectNodes[2].nodeId) // was e2

        // Verify edge order matches new effect order
        val effectEdges = graph.edges.filter { it.fromNodeId.startsWith("effect-") && it.toNodeId.startsWith("effect-") }
        Assert.assertEquals("effect-0", effectEdges[0].fromNodeId)
        Assert.assertEquals("effect-1", effectEdges[0].toNodeId)
        Assert.assertEquals("effect-1", effectEdges[1].fromNodeId)
        Assert.assertEquals("effect-2", effectEdges[1].toNodeId)
    }

    @Test
    fun testSerializationRoundtripEffectsAndMask() {
        val effects = listOf(
            WorkspaceEffect(WorkspaceEffectPresets.MONO, 0, 1000, intensity = 0.8f, exposure = 0.5f, contrast = 1.1f),
            WorkspaceEffect(WorkspaceEffectPresets.COLOUR_ADJUST, 100, 900, saturation = 1.2f, bloom = 0.3f, enabled = false),
            WorkspaceEffect(WorkspaceEffectPresets.ICE, 0, 1000, grain = 0.1f, temperature = -0.2f)
        )
        val mask = VideoMask(
            shape = MaskShape.RECTANGLE,
            centerX = 0.3f,
            centerY = 0.7f,
            sizeX = 0.4f,
            sizeY = 0.5f,
            feather = 0.2f,
            invert = true,
            opacity = 0.9f,
            enabled = true,
            rotationDeg = 45f
        )

        val json = Json {}

        // Serialize effects
        val effectsJson = json.encodeToString(ListSerializer(WorkspaceEffect.serializer()), effects)
        // Serialize mask
        val maskJson = json.encodeToString(VideoMask.serializer(), mask)

        // Deserialize
        val decodedEffects = json.decodeFromString(ListSerializer(WorkspaceEffect.serializer()), effectsJson)
        val decodedMask = json.decodeFromString(VideoMask.serializer(), maskJson)

        Assert.assertEquals(effects.size, decodedEffects.size)
        for (i in effects.indices) {
            Assert.assertEquals(effects[i], decodedEffects[i])
        }
        Assert.assertEquals(mask, decodedMask)
    }

    @Test
    fun testParamValueReturnsCorrectField() {
        val effect = WorkspaceEffect(WorkspaceEffectPresets.MONO, 0, 1000,
            intensity = 0.7f,
            exposure = -1.5f,
            contrast = 1.3f,
            saturation = 1.8f,
            bloom = 0.4f,
            grain = 0.6f,
            temperature = 0.9f
        )

        Assert.assertEquals(0.7f, NodeGraph.paramValue(effect, EffectParam.STRENGTH), 0.0001f)
        Assert.assertEquals(-1.5f, NodeGraph.paramValue(effect, EffectParam.EXPOSURE), 0.0001f)
        Assert.assertEquals(1.3f, NodeGraph.paramValue(effect, EffectParam.CONTRAST), 0.0001f)
        Assert.assertEquals(1.8f, NodeGraph.paramValue(effect, EffectParam.SATURATION), 0.0001f)
        Assert.assertEquals(0.4f, NodeGraph.paramValue(effect, EffectParam.BLOOM), 0.0001f)
        Assert.assertEquals(0.6f, NodeGraph.paramValue(effect, EffectParam.GRAIN), 0.0001f)
        Assert.assertEquals(0.9f, NodeGraph.paramValue(effect, EffectParam.TEMPERATURE), 0.0001f)
    }

    @Test
    fun testWithParamUpdatesCorrectField() {
        var effects = listOf(WorkspaceEffect(WorkspaceEffectPresets.MONO, 0, 1000))

        effects = NodeGraph.withParam(effects, 0, EffectParam.EXPOSURE, 1.5f)
        Assert.assertEquals(1.5f, effects[0].exposure, 0.0001f)

        effects = NodeGraph.withParam(effects, 0, EffectParam.CONTRAST, 1.2f)
        Assert.assertEquals(1.2f, effects[0].contrast, 0.0001f)

        effects = NodeGraph.withParam(effects, 0, EffectParam.SATURATION, 1.6f)
        Assert.assertEquals(1.6f, effects[0].saturation, 0.0001f)

        effects = NodeGraph.withParam(effects, 0, EffectParam.BLOOM, 0.5f)
        Assert.assertEquals(0.5f, effects[0].bloom, 0.0001f)

        effects = NodeGraph.withParam(effects, 0, EffectParam.GRAIN, 0.3f)
        Assert.assertEquals(0.3f, effects[0].grain, 0.0001f)

        effects = NodeGraph.withParam(effects, 0, EffectParam.TEMPERATURE, -0.8f)
        Assert.assertEquals(-0.8f, effects[0].temperature, 0.0001f)

        // Other fields unchanged
        Assert.assertEquals(1f, effects[0].intensity, 0.0001f)
    }
}
