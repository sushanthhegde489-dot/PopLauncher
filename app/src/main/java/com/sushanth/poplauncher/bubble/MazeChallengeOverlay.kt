package com.sushanth.poplauncher.bubble

import com.sushanth.poplauncher.ui.bubbleFill
import android.content.Context
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sushanth.poplauncher.data.model.AppEntity
import com.sushanth.poplauncher.data.model.SearchEntity
import com.sushanth.poplauncher.ui.theme.LocalIsMonochromeTheme
import com.sushanth.poplauncher.util.drawableToBitmap
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.random.Random

@Composable
fun MazeChallengeOverlay(
    app: AppEntity,
    iconDrawable: Drawable?,
    onSuccess: (SearchEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    BackHandler {
        onDismiss()
    }

    val vibrator = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vibratorManager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    DisposableEffect(vibrator) {
        onDispose {
            vibrator?.cancel()
        }
    }

    val isMonochrome = LocalIsMonochromeTheme.current
    val appBitmap = remember(iconDrawable, isMonochrome) {
        iconDrawable?.let { drawableToBitmap(it, isMonochrome) }
    }

    // Maze Dimensions right on Home Screen (300dp x 380dp)
    val mazeWidthDp = 300.dp
    val mazeHeightDp = 380.dp
    val mazeWidthPx = with(density) { mazeWidthDp.toPx() }
    val mazeHeightPx = with(density) { mazeHeightDp.toPx() }

    val iconRadiusPx = with(density) { 26.dp.toPx() }
    val corridorWidthPx = with(density) { 56.dp.toPx() }

    // Procedurally generated random maze waypoints on each launch
    val waypoints = remember(mazeWidthPx, mazeHeightPx) {
        generateRandomMazeWaypoints(mazeWidthPx, mazeHeightPx)
    }
    val startNode = waypoints.first()
    val goalNode = waypoints.last()

    // Generate minimalistic discrete dots along the waypoints path
    val dots = remember(waypoints) {
        val sampled = mutableListOf<Offset>()
        val spacingPx = with(density) { 20.dp.toPx() }
        for (i in 0 until waypoints.size - 1) {
            val p1 = waypoints[i]
            val p2 = waypoints[i + 1]
            val dx = p2.x - p1.x
            val dy = p2.y - p1.y
            val segLen = hypot(dx, dy)
            val count = (segLen / spacingPx).roundToInt().coerceAtLeast(1)
            for (step in 0 until count) {
                val t = step.toFloat() / count.toFloat()
                sampled.add(Offset(p1.x + dx * t, p1.y + dy * t))
            }
        }
        sampled.add(waypoints.last())
        sampled
    }

    val animX = remember(startNode) { Animatable(startNode.x) }
    val animY = remember(startNode) { Animatable(startNode.y) }

    var isSuccess by remember { mutableStateOf(false) }

    // Renders transparently directly over the home screen
    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                onDismiss()
            },
        contentAlignment = Alignment.Center
    ) {
        // Minimalist prompt pill at the top of the home screen
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 96.dp)
                .bubbleFill(MaterialTheme.colorScheme.surfaceVariant, androidx.compose.foundation.shape.RoundedCornerShape(50), strength = 0.8f)
                .padding(horizontal = 18.dp, vertical = 7.dp)
        ) {
            Text(
                text = "Follow the dots to open ${app.title}",
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // Minimalistic Dots & Target Playground (Right on Home Screen)
        Box(
            modifier = Modifier
                .size(mazeWidthDp, mazeHeightDp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    // Consume clicks inside the playground
                }
        ) {
            val primaryColor = MaterialTheme.colorScheme.primary
            val dotRadiusPx = with(density) { 3.5.dp.toPx() }

            Canvas(modifier = Modifier.fillMaxSize()) {
                val currentPos = Offset(animX.value, animY.value)

                // Minimalistic Dots along the path
                for (dot in dots) {
                    val distToToken = hypot(currentPos.x - dot.x, currentPos.y - dot.y)
                    val isNear = distToToken <= iconRadiusPx * 1.3f

                    val dotColor = if (isNear) {
                        primaryColor
                    } else {
                        primaryColor.copy(alpha = 0.45f)
                    }
                    val radius = if (isNear) dotRadiusPx * 1.35f else dotRadiusPx

                    // Each waypoint is a tiny bubble: soft fill, rim and a glint.
                    drawCircle(color = dotColor.copy(alpha = dotColor.alpha * 0.35f), radius = radius * 1.6f, center = dot)
                    drawCircle(color = dotColor, radius = radius * 1.6f, center = dot, style = Stroke(width = 1.2f * density.density))
                }

                // Finish: a big soap bubble waiting for the app.
                val goalR = iconRadiusPx * 1.25f
                drawCircle(color = primaryColor.copy(alpha = 0.18f), radius = goalR, center = goalNode)
                drawCircle(color = primaryColor.copy(alpha = 0.8f), radius = goalR, center = goalNode, style = Stroke(width = 2f * density.density))
            }

            // Draggable App Icon
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (animX.value - iconRadiusPx).roundToInt(),
                            (animY.value - iconRadiusPx).roundToInt()
                        )
                    }
                    .size(52.dp)
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), CircleShape)
                    .semantics {
                        role = Role.Button
                        contentDescription = "Draggable token for ${app.title}. Follow the dots to complete."
                        onClick(label = "Complete maze and launch ${app.title}") {
                            isSuccess = true
                            triggerHeavyHaptic(vibrator)
                            onSuccess(app)
                            true
                        }
                    }
                    .pointerInput(waypoints) {
                        detectDragGestures(
                            onDragStart = {
                                triggerLightHaptic(vibrator)
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                if (isSuccess) return@detectDragGestures

                                val newX = animX.value + dragAmount.x
                                val newY = animY.value + dragAmount.y
                                val currentPos = Offset(newX, newY)

                                val projection = projectOntoPath(currentPos, waypoints)
                                val maxAllowedDist = (corridorWidthPx / 2f) - (iconRadiusPx * 0.15f)

                                // Smooth rail following with elastic boundary pull
                                val clampedPos = if (projection.distance <= maxAllowedDist) {
                                    currentPos
                                } else {
                                    val pull = maxAllowedDist / projection.distance
                                    Offset(
                                        projection.closestPoint.x + (currentPos.x - projection.closestPoint.x) * pull,
                                        projection.closestPoint.y + (currentPos.y - projection.closestPoint.y) * pull
                                    )
                                }

                                scope.launch {
                                    animX.snapTo(clampedPos.x)
                                    animY.snapTo(clampedPos.y)
                                }

                                if (projection.distance > maxAllowedDist + 24f) {
                                    triggerWallCollisionHaptic(vibrator)
                                }

                                // Check Goal Reach
                                val distToGoal = hypot(clampedPos.x - goalNode.x, clampedPos.y - goalNode.y)
                                if (distToGoal <= (iconRadiusPx * 1.35f)) {
                                    isSuccess = true
                                    triggerHeavyHaptic(vibrator)
                                    onSuccess(app)
                                }
                            },
                            onDragEnd = {
                                if (!isSuccess) {
                                    val distToGoal = hypot(animX.value - goalNode.x, animY.value - goalNode.y)
                                    if (distToGoal <= (iconRadiusPx * 1.35f)) {
                                        isSuccess = true
                                        triggerHeavyHaptic(vibrator)
                                        onSuccess(app)
                                    } else {
                                        scope.launch {
                                            launch { animX.animateTo(startNode.x, spring()) }
                                            launch { animY.animateTo(startNode.y, spring()) }
                                        }
                                    }
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                if (appBitmap != null && !appBitmap.isRecycled) {
                    Image(
                        bitmap = appBitmap.asImageBitmap(),
                        contentDescription = app.title,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                    )
                }
            }
        }
    }
}

private data class PathProjection(
    val closestPoint: Offset,
    val distance: Float
)

// Continuous Polyline Projection Math for Smooth Maze Corridors
private fun projectOntoPath(p: Offset, waypoints: List<Offset>): PathProjection {
    var minDist = Float.MAX_VALUE
    var bestPoint = waypoints.firstOrNull() ?: p
    for (i in 0 until waypoints.size - 1) {
        val a = waypoints[i]
        val b = waypoints[i + 1]
        val l2 = (b.x - a.x) * (b.x - a.x) + (b.y - a.y) * (b.y - a.y)
        val proj = if (l2 == 0f) a else {
            val t = (((p.x - a.x) * (b.x - a.x) + (p.y - a.y) * (b.y - a.y)) / l2).coerceIn(0f, 1f)
            Offset(a.x + t * (b.x - a.x), a.y + t * (b.y - a.y))
        }
        val dist = hypot(p.x - proj.x, p.y - proj.y)
        if (dist < minDist) {
            minDist = dist
            bestPoint = proj
        }
    }
    return PathProjection(bestPoint, minDist)
}

private fun triggerLightHaptic(vibrator: Vibrator?) {
    vibrator?.takeIf { it.hasVibrator() }?.let {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            it.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        } else {
            @Suppress("DEPRECATION")
            it.vibrate(12)
        }
    }
}

private fun triggerHeavyHaptic(vibrator: Vibrator?) {
    vibrator?.takeIf { it.hasVibrator() }?.let {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            it.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
        } else {
            @Suppress("DEPRECATION")
            it.vibrate(45)
        }
    }
}

private fun triggerWallCollisionHaptic(vibrator: Vibrator?) {
    vibrator?.takeIf { it.hasVibrator() }?.let {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            it.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK))
        } else {
            @Suppress("DEPRECATION")
            it.vibrate(75)
        }
    }
}

private val MAZE_DIRECTIONS = listOf(-1 to 0, 1 to 0, 0 to 1, 0 to -1)

private fun generateRandomMazeWaypoints(widthPx: Float, heightPx: Float): List<Offset> {
    if (widthPx <= 0f || heightPx <= 0f) {
        return listOf(Offset(50f, 50f), Offset(200f, 300f))
    }

    val cols = 4
    val rows = 5
    val paddingX = widthPx * 0.12f
    val paddingY = heightPx * 0.12f
    val usableWidth = widthPx - (paddingX * 2f)
    val usableHeight = heightPx - (paddingY * 2f)

    val cellW = usableWidth / (cols - 1)
    val cellH = usableHeight / (rows - 1)

    fun gridToOffset(c: Int, r: Int): Offset {
        return Offset(paddingX + c * cellW, paddingY + r * cellH)
    }

    val startC = Random.nextInt(0, cols)
    val startR = 0
    val goalC = Random.nextInt(0, cols)
    val goalR = rows - 1

    val path = mutableListOf<Pair<Int, Int>>()
    val visited = Array(cols) { BooleanArray(rows) }

    fun dfs(c: Int, r: Int, minLength: Int): Boolean {
        path.add(c to r)
        visited[c][r] = true
        if (c == goalC && r == goalR && path.size >= minLength) {
            return true
        }

        val dirs = MAZE_DIRECTIONS.shuffled()
        for ((dc, dr) in dirs) {
            val nc = c + dc
            val nr = r + dr
            if (nc in 0 until cols && nr in 0 until rows && !visited[nc][nr]) {
                if (dfs(nc, nr, minLength)) return true
            }
        }

        visited[c][r] = false
        path.removeAt(path.size - 1)
        return false
    }

    if (dfs(startC, startR, 6) || dfs(startC, startR, 4)) {
        return path.map { (c, r) -> gridToOffset(c, r) }
    }

    return listOf(
        gridToOffset(startC, 0),
        gridToOffset(startC, 2),
        gridToOffset(goalC, 2),
        gridToOffset(goalC, rows - 1)
    )
}
