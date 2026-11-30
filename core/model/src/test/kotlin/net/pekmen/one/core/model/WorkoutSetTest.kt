package net.pekmen.one.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutSetTest {
    @Test
    fun weightedPullUpsAndHoldsHaveSeparateUnits() {
        val pullUps = WorkoutSet(repetitions = 8, addedLoadGrams = 12_500, repsInReserve = 2)
        val hold = WorkoutSet(holdSeconds = 30, addedLoadGrams = 5_000)
        assertEquals(100_000L, pullUps.addedLoadVolumeGramReps)
        assertNull(pullUps.addedLoadExposureGramSeconds)
        assertEquals(150_000L, hold.addedLoadExposureGramSeconds)
        assertNull(hold.addedLoadVolumeGramReps)
        assertTrue(runCatching { WorkoutSet(repetitions = 8, holdSeconds = 30) }.isFailure)
    }
}
