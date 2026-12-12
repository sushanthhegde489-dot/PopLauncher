package com.sushanth.poplauncher.widgets

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetPlacementTest {
    private val free = WidgetSpanLimits(1, 8, 1, 12, 4, 2)

    @Test
    fun findFreeSlotSkipsTakenCells() {
        val taken = listOf(WidgetLayout("a", 0, 0, 4, 2))
        assertEquals(4 to 0, WidgetPlacement.findFreeSlot(4, 2, taken, 8, 6))
    }

    @Test
    fun findFreeSlotReturnsNullWhenFull() {
        val taken = listOf(WidgetLayout("a", 0, 0, 8, 4))
        assertNull(WidgetPlacement.findFreeSlot(4, 2, taken, 8, 4))
    }

    @Test
    fun nearestFreeKeepsAFreeSpot() {
        val l = WidgetLayout("m", 0, 4, 4, 2)
        assertEquals(l, WidgetPlacement.nearestFree(l, listOf(WidgetLayout("a", 0, 0, 4, 2)), 8, 12))
    }

    @Test
    fun nearestFreeSlidesOffATakenSpot() {
        val others = listOf(WidgetLayout("a", 0, 0, 4, 4))
        val dropped = WidgetLayout("m", 1, 1, 4, 2)
        val placed = WidgetPlacement.nearestFree(dropped, others, 8, 12)!!
        assertFalse(WidgetPlacement.collides(placed, others))
        // Closest free spot is right next to it, not somewhere far away.
        val dist = (placed.gridX - 1) * (placed.gridX - 1) + (placed.gridY - 1) * (placed.gridY - 1)
        assertTrue("moved too far: $placed", dist <= 9)
    }

    @Test
    fun resizeAvoidingStopsAtNeighbour() {
        val start = WidgetLayout("m", 0, 0, 2, 2)
        val others = listOf(WidgetLayout("a", 4, 0, 4, 2))
        val result = WidgetPlacement.resizeAvoiding(start, ResizeEdges(right = true), 6, 0, free, others, 8, 12)
        assertEquals(4, result.spanX)
        assertFalse(WidgetPlacement.collides(result, others))
    }

    @Test
    fun resizeAvoidingAllowsFullDragWhenClear() {
        val start = WidgetLayout("m", 0, 0, 2, 2)
        val result = WidgetPlacement.resizeAvoiding(start, ResizeEdges(right = true, bottom = true), 2, 3, free, emptyList(), 8, 12)
        assertEquals(4, result.spanX)
        assertEquals(5, result.spanY)
    }

    @Test
    fun layersToFrontAndBack() {
        val stack = listOf(WidgetLayout("a", z = 0), WidgetLayout("b", z = 1), WidgetLayout("c", z = 2))
        val front = applyMove(stack, "a", WidgetLayers.Move.TO_FRONT)
        assertEquals(listOf("b", "c", "a"), WidgetLayers.ordered(front).map { it.key })
        val back = applyMove(stack, "c", WidgetLayers.Move.TO_BACK)
        assertEquals(listOf("c", "a", "b"), WidgetLayers.ordered(back).map { it.key })
    }

    @Test
    fun forwardStepsPastTheNextOverlappingWidget() {
        // b doesn't touch a; c does. One step forward should put a above c.
        val stack = listOf(
            WidgetLayout("a", 0, 0, 4, 4, z = 0),
            WidgetLayout("b", 6, 8, 2, 2, z = 1),
            WidgetLayout("c", 2, 2, 4, 4, z = 2)
        )
        val result = applyMove(stack, "a", WidgetLayers.Move.FORWARD)
        assertEquals(listOf("b", "c", "a"), WidgetLayers.ordered(result).map { it.key })
        assertFalse(WidgetLayers.isCovered("a", result))
    }

    @Test
    fun tiedLayersKeepListOrderAndRenumber() {
        val stack = listOf(WidgetLayout("a"), WidgetLayout("b"), WidgetLayout("c"))
        assertTrue(WidgetLayers.isCovered("a", stack))
        val result = applyMove(stack, "b", WidgetLayers.Move.TO_BACK)
        assertEquals(listOf("b", "a", "c"), WidgetLayers.ordered(result).map { it.key })
        assertEquals(listOf(0, 1, 2), WidgetLayers.ordered(result).map { it.z })
    }

    @Test
    fun movingTopWidgetToFrontChangesNothing() {
        val stack = listOf(WidgetLayout("a", z = 0), WidgetLayout("b", z = 1))
        assertTrue(WidgetLayers.move("b", stack, WidgetLayers.Move.TO_FRONT).isEmpty())
    }

    private fun applyMove(stack: List<WidgetLayout>, key: String, move: WidgetLayers.Move): List<WidgetLayout> {
        val changed = WidgetLayers.move(key, stack, move).associateBy { it.key }
        return stack.map { changed[it.key] ?: it }
    }
}
