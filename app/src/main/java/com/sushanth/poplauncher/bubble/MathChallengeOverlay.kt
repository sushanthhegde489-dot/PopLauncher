package com.sushanth.poplauncher.bubble

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sushanth.poplauncher.data.model.AppEntity
import com.sushanth.poplauncher.data.model.SearchEntity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

/** One small sum: addition, subtraction (never negative) or a times-table product. */
internal data class MathQuestion(val a: Int, val b: Int, val op: Char) {
    val answer: Int get() = when (op) {
        '+' -> a + b
        '−' -> a - b
        else -> a * b
    }
    val text: String get() = "$a $op $b"

    /** The answer plus three believable wrong ones, shuffled. All different, none negative. */
    fun choices(rng: Random = Random): List<Int> {
        val wrong = linkedSetOf<Int>()
        val nearby = listOf(1, -1, 2, -2, 10, -10, 3, -3, 5, -5)
        for (d in nearby.shuffled(rng)) {
            val v = answer + d
            if (v >= 0 && v != answer) wrong += v
            if (wrong.size == 3) break
        }
        return (wrong + answer).shuffled(rng)
    }

    companion object {
        fun random(rng: Random = Random): MathQuestion = when (rng.nextInt(3)) {
            0 -> MathQuestion(rng.nextInt(3, 40), rng.nextInt(3, 40), '+')
            1 -> {
                val x = rng.nextInt(5, 50)
                MathQuestion(x, rng.nextInt(2, x), '−')
            }
            else -> MathQuestion(rng.nextInt(2, 10), rng.nextInt(2, 10), '×')
        }
    }
}

private const val QUESTIONS_TO_SOLVE = 3

/**
 * Mindful math: a sum with four answers underneath. Tap the right one.
 * A wrong tap shakes the sum and brings a new one.
 * Three right answers open the app. Tap outside or press back to give up.
 */
@Composable
fun MathChallengeOverlay(
    app: AppEntity,
    onSuccess: (SearchEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var round by remember { mutableIntStateOf(0) }
    var question by remember { mutableStateOf(MathQuestion.random()) }
    val choices = remember(question, round) { question.choices() }
    var solved by remember { mutableIntStateOf(0) }
    var popped by remember { mutableStateOf<Int?>(null) }
    var wrongPick by remember { mutableStateOf<Int?>(null) }
    var busy by remember { mutableStateOf(false) }
    val wobble = remember { Animatable(0f) }

    BackHandler { onDismiss() }

    fun pick(value: Int) {
        if (busy) return
        busy = true
        if (value == question.answer) {
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            popped = value
            solved++
            scope.launch {
                delay(320)
                popped = null
                if (solved >= QUESTIONS_TO_SOLVE) {
                    onSuccess(app)
                } else {
                    question = MathQuestion.random()
                    round++
                    busy = false
                }
            }
        } else {
            haptic.performHapticFeedback(HapticFeedbackType.Reject)
            wrongPick = value
            scope.launch {
                wobble.snapTo(0f)
                for (x in listOf(14f, -11f, 8f, -5f, 2f, 0f)) wobble.animateTo(x, tween(50))
                delay(120)
                wrongPick = null
                question = MathQuestion.random()
                round++
                busy = false
            }
        }
    }

    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier.fillMaxSize()
            .background(scheme.background)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() }
    ) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(32.dp))
            Text(
                "Solve to open ${app.title}",
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onSurface
            )
            Spacer(Modifier.height(14.dp))
            // Progress: one small dot fills per right answer.
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(QUESTIONS_TO_SOLVE) { i ->
                    Box(
                        Modifier.size(6.dp).clip(CircleShape)
                            .background(if (i < solved) scheme.onSurface else scheme.onSurface.copy(alpha = 0.25f))
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            // The sum, as plain text.
            AnimatedContent(
                targetState = question,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                label = "question"
            ) { q ->
                Text(
                    q.text,
                    modifier = Modifier.graphicsLayer { translationX = wobble.value },
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Light,
                    color = scheme.onSurface
                )
            }

            Spacer(Modifier.height(48.dp))

            // Answers: a 2x2 grid of flat circles, all the same size.
            key(round) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    choices.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            pair.forEach { value ->
                                AnswerCircle(
                                    value = value,
                                    popped = popped == value,
                                    wrong = wrongPick == value,
                                    onPick = { pick(value) }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.weight(1f))
            TextButton(onClick = onDismiss) { Text("Not now") }
        }
    }
}

@Composable
private fun AnswerCircle(value: Int, popped: Boolean, wrong: Boolean, onPick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    // Right: fades out. Wrong: dims.
    val alpha by animateFloatAsState(if (popped) 0f else if (wrong) 0.35f else 1f, tween(220), label = "answerAlpha")
    // Soft bubble: light tinted fill and a thin ring. No gloss or highlight.
    val fill = if (popped) scheme.primary else scheme.primaryContainer.copy(alpha = 0.55f)
    Box(
        Modifier
            .size(80.dp)
            .graphicsLayer { this.alpha = alpha }
            .clip(CircleShape)
            .background(fill)
            .border(1.dp, scheme.primary.copy(alpha = 0.35f), CircleShape)
            .semantics { role = Role.Button; contentDescription = "Answer $value" }
            .clickable(onClick = onPick),
        contentAlignment = Alignment.Center
    ) {
        Text(value.toString(), fontSize = 24.sp, fontWeight = FontWeight.Medium, color = scheme.onPrimaryContainer)
    }
}
