package com.sushanth.poplauncher.bubble

import kotlin.math.sqrt

/** A solid, axis-aligned rectangle bubbles bounce off (a home screen widget). Pixels. */
data class RectObstacle(val left: Float, val top: Float, val right: Float, val bottom: Float)

/**
 * Pushes a circle out of the given rectangles and reflects its velocity.
 * Returns the corrected [x, y, vx, vy] for the circle centre, or null when nothing was hit.
 */
internal fun collideCircleWithRects(
    cx: Float,
    cy: Float,
    radius: Float,
    vx: Float,
    vy: Float,
    rects: List<RectObstacle>,
    bounce: Float
): FloatArray? {
    if (rects.isEmpty() || radius <= 0f) return null
    var x = cx
    var y = cy
    var velX = vx
    var velY = vy
    var hit = false
    for (r in rects) {
        // Closest point on the rectangle to the circle centre.
        val px = x.coerceIn(r.left, r.right)
        val py = y.coerceIn(r.top, r.bottom)
        val dx = x - px
        val dy = y - py
        val distSq = dx * dx + dy * dy
        if (distSq >= radius * radius) continue
        hit = true
        val nx: Float
        val ny: Float
        val push: Float
        if (distSq > 1e-4f) {
            val dist = sqrt(distSq)
            nx = dx / dist
            ny = dy / dist
            push = radius - dist
        } else {
            // Centre is inside the rectangle: leave through the nearest side.
            val toLeft = x - r.left
            val toRight = r.right - x
            val toTop = y - r.top
            val toBottom = r.bottom - y
            val m = minOf(toLeft, toRight, toTop, toBottom)
            when (m) {
                toLeft -> { nx = -1f; ny = 0f; push = toLeft + radius }
                toRight -> { nx = 1f; ny = 0f; push = toRight + radius }
                toTop -> { nx = 0f; ny = -1f; push = toTop + radius }
                else -> { nx = 0f; ny = 1f; push = toBottom + radius }
            }
        }
        x += nx * push
        y += ny * push
        val vDot = velX * nx + velY * ny
        if (vDot < 0f) {
            velX -= (1f + bounce) * vDot * nx
            velY -= (1f + bounce) * vDot * ny
        }
    }
    return if (hit) floatArrayOf(x, y, velX, velY) else null
}
