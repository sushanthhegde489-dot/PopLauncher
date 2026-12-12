package com.sushanth.poplauncher.bubble

import android.graphics.drawable.Drawable
import android.os.UserHandle
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.time.Duration.Companion.milliseconds
import androidx.compose.ui.graphics.toArgb
import com.sushanth.poplauncher.data.model.AppEntity
import com.sushanth.poplauncher.data.model.BubbleConfig
import com.sushanth.poplauncher.ui.theme.LocalIsMonochromeTheme
import com.sushanth.poplauncher.ui.theme.bestOnColor
import com.sushanth.poplauncher.util.drawableToBitmap
import com.sushanth.poplauncher.util.extractDominantColor
import kotlin.math.hypot

@Composable
fun MultiAppBubbleContainer(
    apps: List<AppEntity>,
    bubbleConfig: BubbleConfig,
    getAppIcon: (String, UserHandle?) -> Drawable?,
    modifier: Modifier = Modifier,
    searchObstacle: SearchObstacle? = null,
    widgetObstacles: List<Rect> = emptyList(),
    onDismiss: () -> Unit = {},
    onAppLaunch: (AppEntity) -> Unit,
) {
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember { mutableStateOf(true) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isResumed = true
            } else if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                isResumed = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val bubbleSizeDp = 76.dp
    val bubbleSizePx = with(density) { bubbleSizeDp.toPx() }

    var screenBounds by remember { mutableStateOf(floatArrayOf(0f, 0f, 0f, 0f)) }

    val physicsEngine = remember(apps, bubbleSizePx) {
        MultiBubblePhysicsEngine(apps, bubbleConfig, bubbleSizePx)
    }

    LaunchedEffect(bubbleConfig) {
        physicsEngine.updateConfig(bubbleConfig)
    }

    // Each bubble sits 18dp in from the left of its 36dp-wider column; shift widget rects to match.
    val bubbleInsetPx = with(density) { 18.dp.toPx() }
    LaunchedEffect(physicsEngine, widgetObstacles) {
        physicsEngine.rectObstacles = widgetObstacles.map {
            RectObstacle(it.left - bubbleInsetPx, it.top, it.right - bubbleInsetPx, it.bottom)
        }
    }

    // Bubbles burst out of the search button and fly back into it when dismissed.
    val launchOrigin = remember {
        searchObstacle?.takeIf { it.isActive }?.let { Offset(it.x - bubbleInsetPx - bubbleSizePx / 2f, it.y - bubbleSizePx / 2f) }
    }
    remember(physicsEngine, launchOrigin) { physicsEngine.spawnOrigin = launchOrigin?.let { it.x to it.y } }
    val appear = remember(physicsEngine) { Animatable(if (launchOrigin != null) 0f else 1f) }
    LaunchedEffect(physicsEngine) {
        appear.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 220f))
    }
    var isExiting by remember { mutableStateOf(false) }
    val exitProgress = remember { Animatable(0f) }
    val exitStarts = remember { HashMap<String, Offset>() }
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(isExiting) {
        if (!isExiting) return@LaunchedEffect
        physicsEngine.bodies.forEach { exitStarts[it.app.id] = Offset(it.posX, it.posY) }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        exitProgress.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
        onDismiss()
    }
    val motion = BubbleMotion(appear, exitProgress, exitStarts, launchOrigin)

    fun syncObstacle() {
        val o = searchObstacle
        if (o != null && o.isActive) {
            physicsEngine.updateObstacle(o.x, o.y, o.radius, o.vx, o.vy)
        } else {
            physicsEngine.clearObstacle()
        }
    }

    LaunchedEffect(screenBounds) {
        if ((screenBounds[1] > screenBounds[0]) && (screenBounds[3] > screenBounds[2])) {
            physicsEngine.updateBounds(screenBounds[0], screenBounds[1], screenBounds[2], screenBounds[3])
        }
    }

    var frameTick by remember { mutableStateOf(0L) }

    // Unified 60/120fps physics simulation loop (pauses when activity is in background)
    LaunchedEffect(physicsEngine, isResumed) {
        if (!isResumed) return@LaunchedEffect
        var lastFrame = 0L
        while (isActive && isResumed) {
            // At rest with nothing that could push the bubbles: stop stepping and redrawing every
            // frame (saves battery) and just check back a few times a second.
            val o = searchObstacle
            val obstacleMoving = o != null && o.isActive && (o.vx != 0f || o.vy != 0f)
            if (physicsEngine.isSettled && !isExiting && !obstacleMoving) {
                lastFrame = 0L
                delay(60.milliseconds)
                continue
            }
            withFrameNanos { now ->
                if (lastFrame != 0L && !isExiting) {
                    val dt = (now - lastFrame) / 1_000_000_000f
                    syncObstacle()
                    physicsEngine.update(dt)
                }
                lastFrame = now
                frameTick = now
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                isExiting = true
            }
            .onGloballyPositioned { coords ->
                val w = coords.size.width.toFloat()
                val h = coords.size.height.toFloat()
                val labelExtraWidthPx = with(density) { 36.dp.toPx() }
                val labelExtraHeightPx = with(density) { 34.dp.toPx() }
                val horizontalMarginPx = with(density) { 16.dp.toPx() }
                val topMarginPx = with(density) { 80.dp.toPx() }
                val bottomMarginPx = with(density) { 90.dp.toPx() }

                val minX = horizontalMarginPx
                val maxX = (w - bubbleSizePx - labelExtraWidthPx - horizontalMarginPx).coerceAtLeast(minX)
                val minY = topMarginPx
                val maxY = (h - bubbleSizePx - labelExtraHeightPx - bottomMarginPx).coerceAtLeast(minY)
                screenBounds = floatArrayOf(minX, maxX, minY, maxY)
            }
    ) {
        if (screenBounds[1] > screenBounds[0]) {
            val isMonochrome = LocalIsMonochromeTheme.current
            physicsEngine.bodies.forEach { body ->
                val iconDrawable = remember(body.app.packageName, body.app.userHandle, isMonochrome) {
                    getAppIcon(body.app.packageName, body.app.userHandle)
                }
                PhysicalBubbleItem(
                    body = body,
                    iconDrawable = iconDrawable,
                    isResumed = isResumed,
                    frameTick = { frameTick },
                    physicsEngine = physicsEngine,
                    bubbleSizeDp = bubbleSizeDp,
                    motion = motion,
                    onAppLaunch = onAppLaunch
                )
            }
        }
    }
}

@Composable
private fun PhysicalBubbleItem(
    body: BubbleBody,
    iconDrawable: Drawable?,
    isResumed: Boolean,
    frameTick: () -> Long,
    physicsEngine: MultiBubblePhysicsEngine,
    bubbleSizeDp: Dp,
    motion: BubbleMotion,
    onAppLaunch: (AppEntity) -> Unit,
) {
    val isMonochrome = LocalIsMonochromeTheme.current
    val appBitmap = remember(iconDrawable, isMonochrome) {
        iconDrawable?.let { drawableToBitmap(it, isMonochrome) }
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .graphicsLayer {
                // Observe frameTick and read body.posX & body.posY directly inside graphicsLayer to avoid recomposition!
                frameTick()
                val e = motion.exit.value
                // Stagger the entrance a little per bubble so they don't all land at once.
                val a = (motion.appear.value * (1f + body.seedIndex * 0.04f)).coerceAtMost(1.2f)
                val start = motion.exitStarts[body.app.id] ?: Offset(body.posX, body.posY)
                val target = motion.origin ?: start
                val scale = (0.25f + 0.75f * a) * (1f - 0.8f * e)
                translationX = if (e > 0f) start.x + (target.x - start.x) * e else body.posX
                translationY = if (e > 0f) start.y + (target.y - start.y) * e else body.posY
                scaleX = scale
                scaleY = scale
                alpha = (a * 1.6f).coerceAtMost(1f) * (1f - e)
            }
            .size(bubbleSizeDp + 36.dp)
            .semantics {
                role = Role.Button
                contentDescription = "Floating bubble for ${body.app.title}"
                onClick(label = "Launch ${body.app.title}") {
                    onAppLaunch(body.app)
                    true
                }
            }
            .pointerInput(body.app.id) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    physicsEngine.startDrag(body.app.id)

                    val startX = body.posX
                    val startY = body.posY
                    var cumulativeX = 0f
                    var cumulativeY = 0f
                    var totalDragDistance = 0f
                    val startTime = System.currentTimeMillis()

                    val velocityTracker = VelocityTracker()
                    velocityTracker.addPosition(down.uptimeMillis, down.position)

                    do {
                        val event = awaitPointerEvent()
                        val currentPointer = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                        if (currentPointer != null && currentPointer.pressed) {
                            val dragAmount = currentPointer.positionChange()
                            currentPointer.consume()

                            cumulativeX += dragAmount.x
                            cumulativeY += dragAmount.y
                            totalDragDistance += hypot(dragAmount.x.toDouble(), dragAmount.y.toDouble()).toFloat()

                            val targetX = startX + cumulativeX
                            val targetY = startY + cumulativeY
                            physicsEngine.updateDrag(body.app.id, targetX, targetY)

                            velocityTracker.addPosition(
                                currentPointer.uptimeMillis,
                                down.position + Offset(cumulativeX, cumulativeY)
                            )
                        }
                    } while (event.changes.any { it.pressed })

                    val elapsed = System.currentTimeMillis() - startTime
                    val vel = velocityTracker.calculateVelocity()
                    physicsEngine.releaseDrag(body.app.id, vel.x, vel.y)

                    if (totalDragDistance < 20f && elapsed < 350) {
                        onAppLaunch(body.app)
                    }
                }
            }
    ) {
        val accentColor = MaterialTheme.colorScheme.primary
        val secondaryColor = MaterialTheme.colorScheme.secondary
        val logoColor = remember(appBitmap, accentColor, secondaryColor) {
            if (appBitmap != null && !appBitmap.isRecycled) {
                Color(extractDominantColor(appBitmap, accentColor.toArgb()))
            } else {
                secondaryColor
            }
        }

        // Flat disc tinted by the app's own icon color, so each bubble reads as its app.
        val bubbleFillColor = remember(accentColor, logoColor) {
            Color(
                red = logoColor.red * 0.45f + accentColor.red * 0.55f,
                green = logoColor.green * 0.45f + accentColor.green * 0.55f,
                blue = logoColor.blue * 0.45f + accentColor.blue * 0.55f,
                alpha = 1f
            )
        }

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(bubbleSizeDp)
                .background(bubbleFillColor, CircleShape)
                .border(1.dp, Color.White.copy(alpha = 0.12f), CircleShape)
        ) {
            if (appBitmap != null && !appBitmap.isRecycled) {
                Image(
                    bitmap = appBitmap.asImageBitmap(),
                    contentDescription = body.app.title,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                )
            } else {
                Text(
                    text = body.app.title.take(1).uppercase(),
                    color = bestOnColor(bubbleFillColor),
                    fontWeight = FontWeight.Medium,
                    fontSize = 24.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Box(
            modifier = Modifier
                .offset(y = (-2).dp)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f), CircleShape)
                                .padding(horizontal = 8.dp, vertical = 2.dp)
        ) {
            Text(
                text = body.app.title,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}

/** Shared entrance/exit animation state for the bubbles in one container. */
private class BubbleMotion(
    val appear: Animatable<Float, *>,
    val exit: Animatable<Float, *>,
    val exitStarts: Map<String, Offset>,
    val origin: Offset?
)
