package com.apexstudio.app.data.segmentation

import org.junit.Assert.assertEquals
import org.junit.Test

/** Isolated frame failures fall back; sustained failure aborts the bake. */
class MatteBakeFailurePolicyTest {

    @Test
    fun `isolated failures fall back to the raw frame`() {
        val policy = MatteBakeFailurePolicy()
        repeat(3) {
            assertEquals(MatteFrameFailureAction.FALLBACK_TO_RAW_FRAME, policy.onSegmentFailure())
        }
    }

    @Test
    fun `tenth consecutive failure aborts`() {
        val policy = MatteBakeFailurePolicy()
        repeat(MatteBakeFailurePolicy.MAX_CONSECUTIVE_FAILURES - 1) {
            assertEquals(MatteFrameFailureAction.FALLBACK_TO_RAW_FRAME, policy.onSegmentFailure())
        }
        assertEquals(MatteFrameFailureAction.ABORT_BAKE, policy.onSegmentFailure())
    }

    @Test
    fun `a success resets the consecutive counter`() {
        val policy = MatteBakeFailurePolicy()
        repeat(MatteBakeFailurePolicy.MAX_CONSECUTIVE_FAILURES - 1) { policy.onSegmentFailure() }
        policy.onSegmentSuccess()
        repeat(MatteBakeFailurePolicy.MAX_CONSECUTIVE_FAILURES - 1) {
            assertEquals(MatteFrameFailureAction.FALLBACK_TO_RAW_FRAME, policy.onSegmentFailure())
        }
        assertEquals(MatteFrameFailureAction.ABORT_BAKE, policy.onSegmentFailure())
    }
}
