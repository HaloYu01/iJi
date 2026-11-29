package com.iji.app.autorecord

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoCategoryPriorityStoreTest {

    @Test
    fun normalize_emptyFallsBackToDefaultOrder() {
        assertEquals(AutoCategoryPriorityStore.ALL, AutoCategoryPriorityStore.normalize(emptyList()))
    }

    @Test
    fun normalize_keepsUserOrder() {
        val custom = listOf(
            AutoCategoryPriorityStore.DEFAULT,
            AutoCategoryPriorityStore.AI,
            AutoCategoryPriorityStore.BUILTIN,
            AutoCategoryPriorityStore.USER_RULE,
            AutoCategoryPriorityStore.HISTORY,
        )
        assertEquals(custom, AutoCategoryPriorityStore.normalize(custom))
    }

    @Test
    fun normalize_appendsMissingLayers() {
        val saved = listOf(AutoCategoryPriorityStore.AI, AutoCategoryPriorityStore.BUILTIN)
        assertEquals(
            listOf(
                AutoCategoryPriorityStore.AI,
                AutoCategoryPriorityStore.BUILTIN,
                AutoCategoryPriorityStore.HISTORY,
                AutoCategoryPriorityStore.USER_RULE,
                AutoCategoryPriorityStore.DEFAULT,
            ),
            AutoCategoryPriorityStore.normalize(saved),
        )
    }

    @Test
    fun normalize_dropsUnknownLayers() {
        val result = AutoCategoryPriorityStore.normalize(listOf("legacy", AutoCategoryPriorityStore.AI))
        assertEquals(AutoCategoryPriorityStore.AI, result.first())
        assertEquals(AutoCategoryPriorityStore.ALL.size, result.size)
    }

    @Test
    fun normalize_dedupesRepeatedLayers() {
        val result = AutoCategoryPriorityStore.normalize(
            listOf(AutoCategoryPriorityStore.AI, AutoCategoryPriorityStore.AI),
        )
        assertEquals(AutoCategoryPriorityStore.AI, result.first())
        assertEquals(AutoCategoryPriorityStore.ALL.size, result.size)
    }

    @Test
    fun defaultLayerCannotBeDisabled() {
        assertFalse(AutoCategoryPriorityStore.canDisable(AutoCategoryPriorityStore.DEFAULT))
        assertTrue(AutoCategoryPriorityStore.canDisable(AutoCategoryPriorityStore.HISTORY))
        assertTrue(AutoCategoryPriorityStore.canDisable(AutoCategoryPriorityStore.AI))
    }
}
