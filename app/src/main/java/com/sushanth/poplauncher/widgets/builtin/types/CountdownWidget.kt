package com.sushanth.poplauncher.widgets.builtin.types

import com.sushanth.poplauncher.widgets.builtin.WidgetStatGrid
import com.sushanth.poplauncher.widgets.builtin.WidgetStat
import com.sushanth.poplauncher.widgets.builtin.WidgetStack
import com.sushanth.poplauncher.widgets.builtin.StackItem
import com.sushanth.poplauncher.widgets.builtin.LocalWidgetPalette
import com.sushanth.poplauncher.widgets.builtin.WidgetHero
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetState
import com.sushanth.poplauncher.widgets.builtin.WidgetLabel
import com.sushanth.poplauncher.widgets.builtin.WidgetText
import com.sushanth.poplauncher.widgets.builtin.WidgetValue
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private const val KEY_TITLE = "title"
private const val KEY_DATE = "epochDay"

private fun defaultTarget(): LocalDate = LocalDate.now().plusYears(1).withDayOfYear(1)

private fun targetOf(state: BuiltinWidgetState): LocalDate =
    state.config[KEY_DATE]?.toLongOrNull()?.let(LocalDate::ofEpochDay) ?: defaultTarget()

@Composable
fun CountdownWidget(state: BuiltinWidgetState) {
    val target = targetOf(state)
    val title = state.config[KEY_TITLE]?.takeIf { it.isNotBlank() } ?: "New year"
    // Re-evaluate around midnight so the number ticks over.
    var today by remember { mutableStateOf(LocalDate.now()) }
    LaunchedWhileVisible(Unit) {
        while (true) {
            today = LocalDate.now()
            delay(60_000)
        }
    }
    val days = ChronoUnit.DAYS.between(today, target)

    val p = LocalWidgetPalette.current
    val absDays = kotlin.math.abs(days)
    val footer = when {
        // Wide widgets have room for the date; compact ones just say how many days.
        days > 1 && state.widthDp >= 240f -> "days to go · ${target.format(DateTimeFormatter.ofPattern("d MMM yyyy"))}"
        days > 1 && state.isTall -> "days to go\n${target.format(DateTimeFormatter.ofPattern("d MMM yyyy"))}"
        days > 1 && state.widthDp >= 170f -> "days · ${target.format(DateTimeFormatter.ofPattern("d MMM"))}"
        days > 1 -> "days to go"
        days == 1L -> "day to go"
        days == 0L -> "It's today"
        else -> "days since"
    }
    val breakdown = when {
        absDays >= 14 -> {
            val w = absDays / 7
            val d = absDays % 7
            "$w weeks" + (if (d > 0) ", $d ${if (d == 1L) "day" else "days"}" else "")
        }
        days == 1L -> "Tomorrow, ${target.format(DateTimeFormatter.ofPattern("EEEE"))}"
        else -> null
    }
    WidgetStack(
        listOf(
            StackItem(0) { WidgetLabel(title) },
            StackItem(0, fill = true, minHeight = 30.dp) {
                WidgetHero(
                    text = when {
                        days > 0 -> days.toString()
                        days == 0L -> "TODAY"
                        else -> "+${-days}"
                    },
                    modifier = Modifier.fillMaxSize(),
                    maxHeight = 96.dp
                )
            },
            StackItem(1) { WidgetText(footer, size = 12.sp, color = p.muted, maxLines = 2) },
            StackItem(2) { breakdown?.let { WidgetText(it, size = 13.sp, color = p.content) } },
            StackItem(3) {
                if (days != 0L) WidgetStatGrid(
                    listOf(
                        WidgetStat("Weekday", target.format(DateTimeFormatter.ofPattern("EEE"))),
                        WidgetStat("Weeks", "%.1f".format(absDays / 7f)),
                        WidgetStat("Hours", "%,d".format(absDays * 24).replace(',', ' '))
                    ),
                    maxColumns = 3
                )
            }
        ),
        Modifier.fillMaxSize(),
        gap = 6.dp
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CountdownConfigDialog(state: BuiltinWidgetState, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf(state.config[KEY_TITLE].orEmpty()) }
    var epochDay by remember { mutableLongStateOf(targetOf(state).toEpochDay()) }
    var pickingDate by remember { mutableStateOf(false) }

    if (pickingDate) {
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = LocalDate.ofEpochDay(epochDay).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let {
                        epochDay = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                    }
                    pickingDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text("Cancel") } }
        ) { DatePicker(state = pickerState) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Countdown") },
        text = {
            Column {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(24) },
                    label = { Text("What are you counting down to?") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = { pickingDate = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy")))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                state.updateConfig(mapOf(KEY_TITLE to title.trim(), KEY_DATE to epochDay.toString()))
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
