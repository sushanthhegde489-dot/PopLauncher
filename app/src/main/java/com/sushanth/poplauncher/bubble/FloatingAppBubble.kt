package com.sushanth.poplauncher.bubble

import android.content.Context
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sushanth.poplauncher.data.model.AppEntity
import com.sushanth.poplauncher.data.model.BubbleConfig
import com.sushanth.poplauncher.data.model.SearchEntity
import com.sushanth.poplauncher.ui.theme.LocalIsMonochromeTheme
import com.sushanth.poplauncher.util.drawableToBitmap
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.hypot

enum class BubbleStage {
    FLOATING_BUBBLE,
    POPPING,
    GRAVITY_FALLING_ICON,
    MAZE_CHALLENGE,
    MATH_CHALLENGE
}

@Composable
fun FloatingAppBubbleContainer(
    app: AppEntity,
    iconDrawable: Drawable?,
    bubbleConfig: BubbleConfig,
    modifier: Modifier = Modifier,
    searchObstacle: SearchObstacle? = null,
    widgetObstacles: List<Rect> = emptyList(),
    onDismiss: () -> Unit = {},
    onAppLaunch: (SearchEntity) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember { mutableStateOf(true) }

    val vibrator = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vibratorManager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    DisposableEffect(lifecycleOwner, vibrator) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isResumed = true
            } else if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                isResumed = false
                vibrator?.cancel()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            vibrator?.cancel()
        }
    }

    val bubbleSizeDp = 80.dp
    val bubbleSizePx = with(density) { bubbleSizeDp.toPx() }

    val iconSizeDp = 70.dp
    val iconSizePx = with(density) { iconSizeDp.toPx() }

    val physicsEngine = remember { BubblePhysicsEngine(bubbleConfig) }
    val gravityEngine = remember { GravityIconPhysicsEngine() }

    LaunchedEffect(bubbleConfig) {
        physicsEngine.updateConfig(bubbleConfig)
    }

    // The bubble sits 18dp in from the left of its 36dp-wider column; shift widget rects to match.
    val bubbleInsetPx = with(density) { 18.dp.toPx() }
    LaunchedEffect(widgetObstacles, bubbleSizePx) {
        physicsEngine.bubbleRadiusPx = bubbleSizePx / 2f
        physicsEngine.rectObstacles = widgetObstacles.map {
            RectObstacle(it.left - bubbleInsetPx, it.top, it.right - bubbleInsetPx, it.bottom)
        }
    }

    // Launch out of the search button; fly back into it when dismissed.
    val launchOrigin = remember {
        searchObstacle?.takeIf { it.isActive }?.let { Offset(it.x - bubbleInsetPx - bubbleSizePx / 2f, it.y - bubbleSizePx / 2f) }
    }
    remember(launchOrigin) { physicsEngine.spawnOrigin = launchOrigin?.let { it.x to it.y } }
    val appear = remember { Animatable(if (launchOrigin != null) 0f else 1f) }
    LaunchedEffect(Unit) {
        appear.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 260f))
    }
    var isExiting by remember { mutableStateOf(false) }
    val exitProgress = remember { Animatable(0f) }
    var exitFrom by remember { mutableStateOf(Offset.Zero) }

    fun syncObstacle() {
        val o = searchObstacle
        if (o != null && o.isActive) {
            physicsEngine.updateObstacle(o.x, o.y, o.radius, o.vx, o.vy)
        } else {
            physicsEngine.clearObstacle()
        }
    }

    var currentStage by remember { mutableStateOf(BubbleStage.FLOATING_BUBBLE) }

    var bubblePosX by remember { mutableFloatStateOf(0f) }
    var bubblePosY by remember { mutableFloatStateOf(0f) }

    var gravityPosX by remember { mutableFloatStateOf(0f) }
    var gravityPosY by remember { mutableFloatStateOf(0f) }
    var gravityRotation by remember { mutableFloatStateOf(0f) }

    var popCoordinates by remember { mutableStateOf<Offset?>(null) }
    var isCharging by remember { mutableStateOf(value = false) }
    var chargeRatio by remember { mutableFloatStateOf(0f) }
    val chargeThresholdMs = bubbleConfig.popDifficulty.holdThresholdMs

    var screenBounds by remember { mutableStateOf(floatArrayOf(0f, 0f, 0f, 0f)) }

    // Grace period before background tap-to-dismiss is enabled to avoid stray touches during soft keyboard dismissal
    var canDismissByBackgroundTap by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(300L)
        canDismissByBackgroundTap = true
    }

    val isMonochrome = LocalIsMonochromeTheme.current
    val appBitmap = remember(iconDrawable, isMonochrome) {
        iconDrawable?.let { drawableToBitmap(it, isMonochrome) }
    }

    fun triggerPopTransition() {
        triggerHeavyHaptic(vibrator)
        val centerOffset = Offset(
            bubblePosX + bubbleSizePx / 2f,
            bubblePosY + bubbleSizePx / 2f
        )
        popCoordinates = centerOffset

        if (bubbleConfig.popDifficulty.isMazeChallenge) {
            currentStage = BubbleStage.MAZE_CHALLENGE
        } else if (bubbleConfig.popDifficulty.isMathChallenge) {
            currentStage = BubbleStage.MATH_CHALLENGE
        } else {
            currentStage = BubbleStage.POPPING
            gravityEngine.initialize(
                startX = centerOffset.x - iconSizePx / 2f,
                startY = centerOffset.y - iconSizePx / 2f,
                minX = screenBounds[0],
                maxX = screenBounds[1],
                minY = screenBounds[2],
                maxY = screenBounds[3]
            )
            gravityPosX = gravityEngine.posX
            gravityPosY = gravityEngine.posY
            gravityRotation = gravityEngine.rotation
        }
    }

    // Stage 1: Floating Bubble Physics Loop
    LaunchedEffect(currentStage, isResumed) {
        if (currentStage != BubbleStage.FLOATING_BUBBLE || !isResumed) return@LaunchedEffect
        var lastFrame = 0L

        while (isActive && currentStage == BubbleStage.FLOATING_BUBBLE && isResumed) {
            withFrameNanos { now ->
                if (lastFrame != 0L && !isExiting) {
                    val dt = (now - lastFrame) / 1_000_000_000f
                    syncObstacle()
                    physicsEngine.update(dt)
                    bubblePosX = physicsEngine.posX
                    bubblePosY = physicsEngine.posY
                }
                lastFrame = now
            }
        }
    }

    // Charge & Pop Controller
    LaunchedEffect(isCharging, currentStage) {
        if ((!isCharging) || (currentStage != BubbleStage.FLOATING_BUBBLE)) {
            chargeRatio = 0f
            return@LaunchedEffect
        }

        val startTime = System.currentTimeMillis()
        var lastVibe = 0L

        while (isActive && isCharging && (currentStage == BubbleStage.FLOATING_BUBBLE)) {
            val elapsed = System.currentTimeMillis() - startTime
            val ratio = (elapsed.toFloat() / chargeThresholdMs).coerceIn(0f, 1f)
            chargeRatio = ratio

            if (elapsed - lastVibe > 120 - (ratio * 70).toLong()) {
                lastVibe = elapsed
                triggerLightHaptic(vibrator)
            }

            if (ratio >= 1f) {
                triggerPopTransition()
                break
            }
            delay(16L)
        }
    }

    // Stage 2: Gravity Falling Icon Physics Loop
    LaunchedEffect(currentStage, isResumed) {
        if (currentStage != BubbleStage.GRAVITY_FALLING_ICON || !isResumed) return@LaunchedEffect
        var lastFrame = 0L

        while (isActive && currentStage == BubbleStage.GRAVITY_FALLING_ICON && isResumed) {
            if (gravityEngine.isSettled) {
                lastFrame = 0L
                delay(50)
                continue
            }
            withFrameNanos { now ->
                if (lastFrame != 0L) {
                    val dt = (now - lastFrame) / 1_000_000_000f
                    gravityEngine.update(dt)
                    gravityPosX = gravityEngine.posX
                    gravityPosY = gravityEngine.posY
                    gravityRotation = gravityEngine.rotation
                }
                lastFrame = now
            }
        }
    }

    LaunchedEffect(isExiting) {
        if (!isExiting) return@LaunchedEffect
        exitFrom = Offset(bubblePosX, bubblePosY)
        if (currentStage == BubbleStage.FLOATING_BUBBLE) {
            triggerLightHaptic(vibrator)
            exitProgress.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
        }
        onDismiss()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                if (canDismissByBackgroundTap && !isExiting) {
                    isExiting = true
                }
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
                physicsEngine.updateBounds(minX, maxX, minY, maxY)
                bubblePosX = physicsEngine.posX
                bubblePosY = physicsEngine.posY
            }
    ) {
        // -------------------------------------------------------------
        // STAGE 1: Floating App Bubble
        // -------------------------------------------------------------
        if (currentStage == BubbleStage.FLOATING_BUBBLE) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .graphicsLayer {
                        val target = launchOrigin ?: exitFrom
                        val e = exitProgress.value
                        val a = appear.value
                        val scale = (1f + (chargeRatio * 0.18f)) *
                            (0.25f + 0.75f * a) * (1f - 0.8f * e)
                        translationX = bubblePosX + (target.x - exitFrom.x) * e
                        translationY = bubblePosY + (target.y - exitFrom.y) * e
                        scaleX = scale
                        scaleY = scale
                        alpha = (a * 1.6f).coerceAtMost(1f) * (1f - e)
                    }
                    .size(bubbleSizeDp + 36.dp)
                    .semantics {
                        role = Role.Button
                        contentDescription = "Floating bubble for ${app.title}. Hold to pop."
                        onClick(label = "Pop bubble and launch ${app.title}") {
                            triggerPopTransition()
                            true
                        }
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            physicsEngine.setInteracting(true)
                            isCharging = true

                            val startX = physicsEngine.posX
                            val startY = physicsEngine.posY
                            var cumulativeX = 0f
                            var cumulativeY = 0f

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

                                    val targetX = startX + cumulativeX
                                    val targetY = startY + cumulativeY

                                    physicsEngine.updateDragPosition(targetX, targetY)
                                    bubblePosX = physicsEngine.posX
                                    bubblePosY = physicsEngine.posY

                                    velocityTracker.addPosition(
                                        currentPointer.uptimeMillis,
                                        Offset(down.position.x + cumulativeX, down.position.y + cumulativeY)
                                    )
                                }
                            } while (event.changes.any { it.pressed })

                            val vel = velocityTracker.calculateVelocity()
                            physicsEngine.releaseDrag(vel.x, vel.y)
                            isCharging = false
                        }
                    }
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(bubbleSizeDp)
                        // Flat soap-film disc: one fill, one hairline rim. The hold ring carries the color.
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), CircleShape)
                ) {
                    if (appBitmap != null && !appBitmap.isRecycled) {
                        Image(
                            bitmap = appBitmap.asImageBitmap(),
                            contentDescription = app.title,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                        )
                    }

                    if (isCharging) {
                        val arcColor = MaterialTheme.colorScheme.primary
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val ratio = chargeRatio
                            if (ratio > 0.01f) {
                                val strokeWidth = 5.dp.toPx()
                                drawArc(
                                    color = arcColor,
                                    startAngle = -90f,
                                    sweepAngle = ratio * 360f,
                                    useCenter = false,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                Box(
                    modifier = Modifier
                        .offset(y = (-2).dp)
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (isCharging) "Keep holding…" else app.title,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        // -------------------------------------------------------------
        // TRANSITION: Bubble Burst Particle Explosion
        // -------------------------------------------------------------
        if (currentStage == BubbleStage.POPPING && popCoordinates != null) {
            PopExplosion(
                centerX = popCoordinates!!.x,
                centerY = popCoordinates!!.y
            ) {
                currentStage = BubbleStage.GRAVITY_FALLING_ICON
            }
        }

        // -------------------------------------------------------------
        // STAGE 2: Gravity falling & bouncing icon
        // -------------------------------------------------------------
        if (currentStage == BubbleStage.GRAVITY_FALLING_ICON) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .graphicsLayer {
                        translationX = gravityPosX
                        translationY = gravityPosY
                        rotationZ = gravityRotation
                    }
                    .size(iconSizeDp)
                    .semantics {
                        role = Role.Button
                        contentDescription = "Bouncing icon for ${app.title}. Tap to open."
                        onClick(label = "Launch ${app.title}") {
                            triggerHeavyHaptic(vibrator)
                            onAppLaunch(app)
                            true
                        }
                    }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            down.consume()
                            var dragTotal = 0f
                            val startTime = System.currentTimeMillis()

                            val startX = gravityEngine.posX
                            val startY = gravityEngine.posY
                            var cumulativeX = 0f
                            var cumulativeY = 0f

                            gravityEngine.startDrag()

                            val velocityTracker = VelocityTracker()
                            velocityTracker.addPosition(down.uptimeMillis, Offset(startX, startY))

                            var isReleased = false

                            do {
                                val event = awaitPointerEvent()
                                val currentPointer = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                if (currentPointer != null && currentPointer.pressed) {
                                    val dragAmount = currentPointer.positionChange()
                                    currentPointer.consume()

                                    val dx = dragAmount.x
                                    val dy = dragAmount.y
                                    cumulativeX += dx
                                    cumulativeY += dy
                                    dragTotal += hypot(dx.toDouble(), dy.toDouble()).toFloat()

                                    val targetX = startX + cumulativeX
                                    val targetY = startY + cumulativeY

                                    gravityEngine.updateDrag(targetX, targetY)
                                    gravityPosX = gravityEngine.posX
                                    gravityPosY = gravityEngine.posY

                                    velocityTracker.addPosition(currentPointer.uptimeMillis, Offset(gravityPosX, gravityPosY))
                                } else if (currentPointer != null) {
                                    isReleased = true
                                }
                            } while (!isReleased && event.changes.any { it.pressed })

                            val elapsed = System.currentTimeMillis() - startTime
                            val vel = velocityTracker.calculateVelocity()

                            if (dragTotal < 25f && elapsed < 350) {
                                // Direct tap: launch app
                                triggerHeavyHaptic(vibrator)
                                onAppLaunch(app)
                            } else {
                                // Flung / thrown: impart momentum directly from finger velocity
                                gravityEngine.releaseDrag(vel.x, vel.y)
                            }
                        }
                    }
                    .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                    .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), CircleShape)
                    .padding(8.dp)
            ) {
                if (appBitmap != null && !appBitmap.isRecycled) {
                    Image(
                        bitmap = appBitmap.asImageBitmap(),
                        contentDescription = app.title,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                    )
                }
            }
        }

        // -------------------------------------------------------------
        // STAGE 3: Mindful Maze Drag Navigation Challenge
        // -------------------------------------------------------------
        if (currentStage == BubbleStage.MAZE_CHALLENGE) {
            MazeChallengeOverlay(
                app = app,
                iconDrawable = iconDrawable,
                onSuccess = { launchedApp ->
                    onAppLaunch(launchedApp)
                },
                onDismiss = onDismiss
            )
        }

        // -------------------------------------------------------------
        // STAGE 4: Mindful Math (small +, −, × sums)
        // -------------------------------------------------------------
        if (currentStage == BubbleStage.MATH_CHALLENGE) {
            MathChallengeOverlay(
                app = app,
                onSuccess = { launchedApp -> onAppLaunch(launchedApp) },
                onDismiss = onDismiss
            )
        }
    }
}

private fun triggerLightHaptic(vibrator: Vibrator?) {
    vibrator?.takeIf { it.hasVibrator() }?.let {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            it.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
        } else {
            @Suppress("DEPRECATION")
            it.vibrate(15)
        }
    }
}

private fun triggerHeavyHaptic(vibrator: Vibrator?) {
    vibrator?.takeIf { it.hasVibrator() }?.let {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            it.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK))
        } else {
            @Suppress("DEPRECATION")
            it.vibrate(70)
        }
    }
}
