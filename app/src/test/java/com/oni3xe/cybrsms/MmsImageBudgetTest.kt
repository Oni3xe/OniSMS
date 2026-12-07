package com.oni3xe.cybrsms

import com.oni3xe.cybrsms.data.MmsImageBudget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class MmsImageBudgetTest {
    @Test
    fun missingCarrierLimitFallsBackTo300Kb() {
        assertEquals(MmsImageBudget.FALLBACK_BYTES, MmsImageBudget.carrierLimit(0))
        assertEquals(MmsImageBudget.FALLBACK_BYTES, MmsImageBudget.carrierLimit(-1))
        val budget = MmsImageBudget.imageBudget(0, 0)
        assertEquals(MmsImageBudget.FALLBACK_BYTES - MmsImageBudget.OVERHEAD_BYTES, budget)
    }

    @Test
    fun reportedLimitIsHonored() {
        assertEquals(100_000, MmsImageBudget.carrierLimit(100_000))
        assertEquals(100_000 - MmsImageBudget.OVERHEAD_BYTES - 200, MmsImageBudget.imageBudget(100_000, 200))
    }

    @Test
    fun smallImageIsNotUpscaled() {
        val fit = MmsImageBudget.fit(320, 240, MmsImageBudget.imageBudget(0, 0))
        assertEquals(320, fit.width)
        assertEquals(240, fit.height)
        assertTrue(MmsImageBudget.estimate(fit.width, fit.height, fit.quality) <= MmsImageBudget.imageBudget(0, 0))
    }

    @Test
    fun largeImageFitsTheBudgetAndKeepsAspect() {
        val budget = 40 * 1024
        val fit = MmsImageBudget.fit(4000, 2000, budget)
        assertTrue(fit.width >= 1 && fit.height >= 1)
        assertTrue(fit.width < 4000 && fit.height < 2000)
        assertTrue(MmsImageBudget.estimate(fit.width, fit.height, fit.quality) <= budget)
        val ratio = fit.width.toFloat() / fit.height.toFloat()
        assertTrue(abs(ratio - 2f) < 0.15f)
    }
}
