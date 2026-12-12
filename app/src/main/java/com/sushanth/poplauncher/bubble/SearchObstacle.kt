package com.sushanth.poplauncher.bubble

/**
 * Live position of the floating search button, which bubbles bounce off.
 *
 * Uses plain fields instead of Compose state on purpose: the button moves every frame, and
 * writing state that often would recompose the whole home screen 60-120 times a second.
 * Bubble physics loops read it once per frame instead. Main thread only.
 */
class SearchObstacle {
    var x = 0f; private set
    var y = 0f; private set
    var radius = 0f; private set
    var vx = 0f; private set
    var vy = 0f; private set
    private var lastUpdateNs = 0L

    val isActive: Boolean get() = radius > 0f

    fun update(centerX: Float, centerY: Float, r: Float) {
        val now = System.nanoTime()
        if (lastUpdateNs != 0L && isActive) {
            val dt = (now - lastUpdateNs) / 1_000_000_000f
            when {
                // Several updates in one frame: keep the last velocity.
                dt < 0.001f -> {}
                dt <= 0.2f -> { vx = (centerX - x) / dt; vy = (centerY - y) / dt }
                else -> { vx = 0f; vy = 0f }
            }
        }
        x = centerX; y = centerY; radius = r
        lastUpdateNs = now
    }

    fun clear() {
        radius = 0f; vx = 0f; vy = 0f
        lastUpdateNs = 0L
    }
}
