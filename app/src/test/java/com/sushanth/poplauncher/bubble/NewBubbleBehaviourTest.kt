package com.sushanth.poplauncher.bubble

import com.sushanth.poplauncher.data.model.BubbleConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class NewBubbleBehaviourTest {

    @Test
    fun circleClearOfRectIsUntouched() {
        val r = RectObstacle(0f, 0f, 100f, 100f)
        assertNull(collideCircleWithRects(200f, 50f, 20f, -10f, 0f, listOf(r), 0.9f))
    }

    @Test
    fun circleHittingRectSideIsPushedOutAndBounces() {
        val r = RectObstacle(0f, 0f, 100f, 100f)
        // Centre 10px right of the right edge, radius 20, moving left.
        val hit = collideCircleWithRects(110f, 50f, 20f, -100f, 0f, listOf(r), 1f)
        assertNotNull(hit)
        hit!!
        assertEquals(120f, hit[0], 0.01f)
        assertEquals(50f, hit[1], 0.01f)
        assertTrue("velocity should now point away", hit[2] > 0f)
    }

    @Test
    fun circleInsideRectLeavesThroughNearestSide() {
        val r = RectObstacle(0f, 0f, 100f, 100f)
        val hit = collideCircleWithRects(95f, 50f, 10f, 0f, 0f, listOf(r), 1f)!!
        assertEquals(110f, hit[0], 0.01f)
    }

    @Test
    fun singleBubbleLaunchesUpwardFromOrigin() {
        val engine = BubblePhysicsEngine(BubbleConfig())
        engine.spawnOrigin = 300f to 1500f
        engine.updateBounds(0f, 1000f, 0f, 2000f)
        assertEquals(300f, engine.posX, 0.01f)
        assertEquals(1500f, engine.posY, 0.01f)
        assertTrue("should fly upward", engine.velY < 0f)
    }

    @Test
    fun singleBubbleBouncesOffWidgetRect() {
        val engine = BubblePhysicsEngine(BubbleConfig())
        engine.bubbleRadiusPx = 50f
        engine.rectObstacles = listOf(RectObstacle(0f, 0f, 1000f, 400f))
        engine.spawnOrigin = 450f to 380f // overlapping the widget's bottom edge
        engine.updateBounds(0f, 1000f, 0f, 2000f)
        repeat(5) { engine.update(0.016f) }
        // Bubble centre must end up below the widget (top-left y + radius >= rect bottom + radius).
        assertTrue("bubble should be pushed out of the widget", engine.posY + 50f >= 400f + 50f - 0.5f)
    }

    @Test
    fun mathQuestionsAreSmallAndNeverNegative() {
        val rng = Random(42)
        repeat(500) {
            val q = MathQuestion.random(rng)
            assertTrue(q.answer >= 0)
            assertTrue(q.answer < 100)
        }
    }

    @Test
    fun mathChoicesContainAnswerOnceAndAreDistinct() {
        val rng = Random(3)
        repeat(300) {
            val q = MathQuestion.random(rng)
            val c = q.choices(rng)
            assertEquals(4, c.size)
            assertEquals(4, c.toSet().size)
            assertTrue(q.answer in c)
            assertTrue(c.all { it >= 0 })
        }
    }
}
