package com.sushanth.poplauncher.widgets.builtin.types

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetRepository
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetState
import com.sushanth.poplauncher.widgets.builtin.LocalWidgetPalette
import com.sushanth.poplauncher.widgets.builtin.WidgetSetupPrompt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File


/** Loads a widget-owned image off the main thread. */
@Composable
internal fun rememberWidgetBitmap(widgetId: String, fileName: String?, maxPx: Int): Bitmap? {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, widgetId, fileName) {
        value = if (fileName == null) null else withContext(Dispatchers.IO) {
            decodeSampled(File(BuiltinWidgetRepository.widgetFilesDir(context, widgetId), fileName), maxPx)
        }
    }
    return bitmap
}

/** Photo-picker launcher that imports the chosen images and hands back their stored names. */
@Composable
internal fun rememberImageImporter(widgetId: String, maxItems: Int, maxPx: Int, onImported: (List<String>) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val single = maxItems <= 1
    val multiLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(maxItems.coerceAtLeast(2))) { uris ->
        if (uris.isNotEmpty()) scope.launch {
            val names = withContext(Dispatchers.IO) { uris.mapNotNull { importImage(context, it, widgetId, maxPx) } }
            if (names.isNotEmpty()) onImported(names)
        }
    }
    val singleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val name = withContext(Dispatchers.IO) { importImage(context, uri, widgetId, maxPx) }
            if (name != null) onImported(listOf(name))
        }
    }
    val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    return { runCatching { if (single) singleLauncher.launch(request) else multiLauncher.launch(request) } }
}

internal fun deleteWidgetFiles(context: android.content.Context, widgetId: String, names: List<String>) {
    val dir = BuiltinWidgetRepository.widgetFilesDir(context, widgetId)
    names.forEach { runCatching { File(dir, it).delete() } }
}
