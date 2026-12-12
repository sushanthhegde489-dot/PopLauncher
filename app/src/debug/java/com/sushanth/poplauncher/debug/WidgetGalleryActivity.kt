package com.sushanth.poplauncher.debug

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sushanth.poplauncher.ui.theme.PopLauncherTheme
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidget
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetStyle
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetType
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetView

/**
 * Debug-only screen that draws one built-in widget at several grid sizes, for checking layouts.
 * adb shell am start -n com.sushanth.poplauncher.debug/com.sushanth.poplauncher.debug.WidgetGalleryActivity \
 *   --es type BATTERY --es style NOTHING --es sizes 2x2,4x2,8x2 --es config "k=v;k2=v2"
 */
class WidgetGalleryActivity : ComponentActivity() {
    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val type = BuiltinWidgetType.fromName(intent.getStringExtra("type")) ?: BuiltinWidgetType.BATTERY
        val style = BuiltinWidgetStyle.entries.firstOrNull { it.name == intent.getStringExtra("style") }
            ?: BuiltinWidgetStyle.NOTHING
        val cellW = intent.getStringExtra("cellW")?.toFloatOrNull() ?: 48f
        val cellH = intent.getStringExtra("cellH")?.toFloatOrNull() ?: 68f
        val sizes = (intent.getStringExtra("sizes") ?: "2x2,4x2,2x4,4x4,8x2")
            .split(',').mapNotNull { s ->
                val parts = s.trim().split('x')
                if (parts.size == 2) (parts[0].toIntOrNull() ?: return@mapNotNull null) to
                    (parts[1].toIntOrNull() ?: return@mapNotNull null) else null
            }
        val config = intent.getStringExtra("config").orEmpty().split(';')
            .mapNotNull { kv -> kv.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }
            .toMap()
        setContent {
            PopLauncherTheme {
                FlowRow(
                    Modifier.fillMaxSize().background(Color(0xFF2B3A4A)).statusBarsPadding().padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    sizes.filter { (sx, sy) -> sx >= type.minSpanX && sy >= type.minSpanY }.forEach { (sx, sy) ->
                        val w = cellW * sx
                        val h = cellH * sy
                        Column {
                            Text("${sx}x$sy", color = Color.White, fontSize = 10.sp)
                            BuiltinWidgetView(
                                widget = BuiltinWidget("gallery-${type.name}", type, style, config),
                                widthDp = w - 10f,
                                heightDp = h - 10f,
                                updateConfig = {},
                                modifier = Modifier.size(w.dp, h.dp).padding(5.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
