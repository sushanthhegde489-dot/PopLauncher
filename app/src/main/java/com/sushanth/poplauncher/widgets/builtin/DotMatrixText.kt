package com.sushanth.poplauncher.widgets.builtin

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Dot-matrix text in the spirit of Nothing's typography, drawn from a built-in 5x7 font
 * (no font file or licence needed). Unknown characters render as blanks.
 */
@Composable
fun DotMatrixText(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    height: Dp = 28.dp,
    dimColor: Color = Color.Transparent
) {
    val upper = text.uppercase()
    val pitchDp = height / DotMatrixFont.ROWS
    // 5 dot columns per glyph + 1 column gap.
    val widthDp = pitchDp * (upper.length * (DotMatrixFont.COLS + 1) - 1).coerceAtLeast(1)
    val pitchPx = with(LocalDensity.current) { pitchDp.toPx() }
    Canvas(
        modifier = modifier
            .width(widthDp)
            .height(height)
            .semantics { contentDescription = text }
    ) {
        // Bold dots, close to Nothing's dot-matrix weight.
        val radius = pitchPx * 0.47f
        upper.forEachIndexed { index, ch ->
            val glyph = DotMatrixFont.glyph(ch)
            val originX = index * (DotMatrixFont.COLS + 1) * pitchPx
            for (row in 0 until DotMatrixFont.ROWS) {
                val bits = glyph[row]
                for (col in 0 until DotMatrixFont.COLS) {
                    val on = bits[col] == '#'
                    if (!on && dimColor == Color.Transparent) continue
                    drawCircle(
                        color = if (on) color else dimColor,
                        radius = radius,
                        center = Offset(originX + col * pitchPx + pitchPx / 2, row * pitchPx + pitchPx / 2)
                    )
                }
            }
        }
    }
}

internal object DotMatrixFont {
    const val COLS = 5
    const val ROWS = 7

    private val BLANK = List(ROWS) { "....." }

    fun glyph(ch: Char): List<String> = GLYPHS[ch] ?: BLANK

    private val GLYPHS: Map<Char, List<String>> = mapOf(
        '0' to listOf(".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###."),
        '1' to listOf("..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."),
        '2' to listOf(".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####"),
        '3' to listOf("#####", "...#.", "..#..", "...#.", "....#", "#...#", ".###."),
        '4' to listOf("...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."),
        '5' to listOf("#####", "#....", "####.", "....#", "....#", "#...#", ".###."),
        '6' to listOf("..##.", ".#...", "#....", "####.", "#...#", "#...#", ".###."),
        '7' to listOf("#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."),
        '8' to listOf(".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."),
        '9' to listOf(".###.", "#...#", "#...#", ".####", "....#", "...#.", ".##.."),
        'A' to listOf(".###.", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"),
        'B' to listOf("####.", "#...#", "#...#", "####.", "#...#", "#...#", "####."),
        'C' to listOf(".###.", "#...#", "#....", "#....", "#....", "#...#", ".###."),
        'D' to listOf("####.", "#...#", "#...#", "#...#", "#...#", "#...#", "####."),
        'E' to listOf("#####", "#....", "#....", "####.", "#....", "#....", "#####"),
        'F' to listOf("#####", "#....", "#....", "####.", "#....", "#....", "#...."),
        'G' to listOf(".###.", "#...#", "#....", "#.###", "#...#", "#...#", ".####"),
        'H' to listOf("#...#", "#...#", "#...#", "#####", "#...#", "#...#", "#...#"),
        'I' to listOf(".###.", "..#..", "..#..", "..#..", "..#..", "..#..", ".###."),
        'J' to listOf("..###", "...#.", "...#.", "...#.", "...#.", "#..#.", ".##.."),
        'K' to listOf("#...#", "#..#.", "#.#..", "##...", "#.#..", "#..#.", "#...#"),
        'L' to listOf("#....", "#....", "#....", "#....", "#....", "#....", "#####"),
        'M' to listOf("#...#", "##.##", "#.#.#", "#.#.#", "#...#", "#...#", "#...#"),
        'N' to listOf("#...#", "#...#", "##..#", "#.#.#", "#..##", "#...#", "#...#"),
        'O' to listOf(".###.", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
        'P' to listOf("####.", "#...#", "#...#", "####.", "#....", "#....", "#...."),
        'Q' to listOf(".###.", "#...#", "#...#", "#...#", "#.#.#", "#..#.", ".##.#"),
        'R' to listOf("####.", "#...#", "#...#", "####.", "#.#..", "#..#.", "#...#"),
        'S' to listOf(".####", "#....", "#....", ".###.", "....#", "....#", "####."),
        'T' to listOf("#####", "..#..", "..#..", "..#..", "..#..", "..#..", "..#.."),
        'U' to listOf("#...#", "#...#", "#...#", "#...#", "#...#", "#...#", ".###."),
        'V' to listOf("#...#", "#...#", "#...#", "#...#", "#...#", ".#.#.", "..#.."),
        'W' to listOf("#...#", "#...#", "#...#", "#.#.#", "#.#.#", "#.#.#", ".#.#."),
        'X' to listOf("#...#", "#...#", ".#.#.", "..#..", ".#.#.", "#...#", "#...#"),
        'Y' to listOf("#...#", "#...#", ".#.#.", "..#..", "..#..", "..#..", "..#.."),
        'Z' to listOf("#####", "....#", "...#.", "..#..", ".#...", "#....", "#####"),
        ':' to listOf(".....", "..#..", "..#..", ".....", "..#..", "..#..", "....."),
        '.' to listOf(".....", ".....", ".....", ".....", ".....", ".##..", ".##.."),
        ',' to listOf(".....", ".....", ".....", ".....", ".##..", "..#..", ".#..."),
        '-' to listOf(".....", ".....", ".....", "#####", ".....", ".....", "....."),
        '+' to listOf(".....", "..#..", "..#..", "#####", "..#..", "..#..", "....."),
        '/' to listOf("....#", "....#", "...#.", "..#..", ".#...", "#....", "#...."),
        '%' to listOf("##..#", "##..#", "...#.", "..#..", ".#...", "#..##", "#..##"),
        '°' to listOf(".##..", "#..#.", "#..#.", ".##..", ".....", ".....", "....."),
        '!' to listOf("..#..", "..#..", "..#..", "..#..", "..#..", ".....", "..#.."),
        '?' to listOf(".###.", "#...#", "....#", "...#.", "..#..", ".....", "..#.."),
        '\'' to listOf("..#..", "..#..", ".#...", ".....", ".....", ".....", "....."),
        ' ' to BLANK
    )
}
