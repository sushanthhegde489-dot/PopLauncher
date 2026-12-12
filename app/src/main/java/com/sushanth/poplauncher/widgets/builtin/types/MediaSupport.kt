package com.sushanth.poplauncher.widgets.builtin.types

import android.media.session.MediaSession
import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.audiofx.Visualizer
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.sushanth.poplauncher.widgets.builtin.services.MediaListenerService
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.math.ln

fun hasNotificationAccess(context: Context) =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

/**
 * Sends a media button press, exactly like a headphone button. Android delivers it to the
 * active player, or to the last app that played music, which resumes even when it isn't open.
 */
fun sendMediaKey(context: Context, keyCode: Int) {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
    val now = SystemClock.uptimeMillis()
    runCatching {
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0))
        am.dispatchMediaKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0))
    }
}

/** One song in the player's queue. */
data class QueueEntry(val id: Long, val title: String, val subtitle: String?)

/** Queue items after the active one (or the whole queue when the active one isn't marked). */
private fun upNextOf(c: MediaController?): List<QueueEntry> = runCatching {
    val queue = c?.queue.orEmpty()
    if (queue.isEmpty()) return@runCatching emptyList()
    val active = c?.playbackState?.activeQueueItemId ?: -1L
    val index = queue.indexOfFirst { it.queueId == active }
    queue.drop(if (index >= 0) index + 1 else 0).take(10).mapNotNull { item ->
        val title = item.description.title?.toString()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        QueueEntry(item.queueId, title, item.description.subtitle?.toString())
    }
}.getOrDefault(emptyList())

/** What's playing right now, as far as the launcher can tell. */
data class NowPlaying(
    val controller: MediaController?,
    val title: String?,
    val artist: String?,
    val art: Bitmap?,
    val isPlaying: Boolean,
    val album: String? = null,
    /** Track length in ms, or null when the player doesn't say. */
    val durationMs: Long? = null,
    /** Songs after the current one, when the player shares its queue. */
    val upNext: List<QueueEntry> = emptyList()
) {
    /** Package of the app that is playing, if we can see its session. */
    val appPackage: String? get() = controller?.packageName

    /** True when the player lets us jump to a position. */
    val canSeek: Boolean
        get() = ((controller?.playbackState?.actions ?: 0L) and PlaybackState.ACTION_SEEK_TO) != 0L && (durationMs ?: 0L) > 0L

    fun seekTo(ms: Long) {
        runCatching { controller?.transportControls?.seekTo(ms.coerceAtLeast(0)) }
    }

    fun playQueueItem(id: Long) {
        runCatching { controller?.transportControls?.skipToQueueItem(id) }
    }

    /** Changes whenever the track changes; used to give each song its own rhythm. */
    val trackKey: Int get() = (title.orEmpty() + "|" + artist.orEmpty()).hashCode()

    /**
     * Current playback position in ms, extrapolated from the player's last report,
     * or null when the player doesn't share it (or we can't see the session).
     */
    fun positionMs(): Long? {
        val state = controller?.playbackState ?: return null
        if (state.position < 0) return null
        if (state.state != PlaybackState.STATE_PLAYING) return state.position
        val elapsed = SystemClock.elapsedRealtime() - state.lastPositionUpdateTime
        return state.position + (elapsed * state.playbackSpeed).toLong()
    }

    fun playPause(context: Context) {
        val c = controller
        if (c != null) {
            runCatching { if (isPlaying) c.transportControls.pause() else c.transportControls.play() }
                .onFailure { sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
        } else if (isPlaying) {
            sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PAUSE)
        } else {
            // Nothing is playing and no player is open: wake the last music app.
            resumeLastPlayer(context)
        }
    }

    fun next(context: Context) {
        controller?.let { runCatching { it.transportControls.skipToNext() }.onSuccess { return } }
        sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_NEXT)
    }

    fun previous(context: Context) {
        controller?.let { runCatching { it.transportControls.skipToPrevious() }.onSuccess { return } }
        sendMediaKey(context, KeyEvent.KEYCODE_MEDIA_PREVIOUS)
    }

    fun openPlayer(context: Context) {
        val c = controller ?: return
        runCatching { c.sessionActivity?.send() }.onFailure {
            context.packageManager.getLaunchIntentForPackage(c.packageName)?.let {
                runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
        }
    }
}

/**
 * Tracks the best media session (playing first). Without notification access it can still
 * tell whether music is playing (via AudioManager), just not what.
 */
@Composable
fun rememberNowPlaying(enabled: Boolean = true): NowPlaying {
    val context = LocalContext.current
    var controller by remember { mutableStateOf<MediaController?>(null) }
    // Bumped on every metadata/playback change so the UI re-reads the controller.
    var version by remember { mutableIntStateOf(0) }
    val resumeTick = rememberResumeTick()
    val hasAccess = remember(enabled, resumeTick) { enabled && hasNotificationAccess(context) }

    DisposableEffect(hasAccess) {
        if (!hasAccess) return@DisposableEffect onDispose { }
        val msm = context.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        val component = ComponentName(context, MediaListenerService::class.java)
        val callback = object : MediaController.Callback() {
            override fun onMetadataChanged(metadata: MediaMetadata?) { version++ }
            override fun onPlaybackStateChanged(state: PlaybackState?) { version++ }
            override fun onQueueChanged(queue: MutableList<MediaSession.QueueItem>?) { version++ }
            override fun onSessionDestroyed() { controller = null; version++ }
        }
        fun pick(list: List<MediaController>?) {
            val best = list.orEmpty().firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                ?: list.orEmpty().firstOrNull()
            best?.packageName?.let { rememberLastPlayer(context, it) }
            if (best?.sessionToken != controller?.sessionToken) {
                runCatching { controller?.unregisterCallback(callback) }
                controller = best
                runCatching { best?.registerCallback(callback) }
            }
            version++
        }
        val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { pick(it) }
        runCatching {
            msm.addOnActiveSessionsChangedListener(sessionsListener, component)
            pick(msm.getActiveSessions(component))
        }
        onDispose {
            runCatching { msm.removeOnActiveSessionsChangedListener(sessionsListener) }
            runCatching { controller?.unregisterCallback(callback) }
        }
    }

    // Fallback playing state when we can't see sessions.
    var musicActive by remember { mutableStateOf(false) }
    LaunchedWhileVisible(hasAccess, enabled) {
        if (hasAccess || !enabled) return@LaunchedWhileVisible
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        while (true) {
            musicActive = runCatching { am.isMusicActive }.getOrDefault(false)
            delay(1000)
        }
    }

    return remember(controller, version, musicActive) {
        val c = controller
        val md = c?.metadata
        NowPlaying(
            controller = c,
            title = md?.getString(MediaMetadata.METADATA_KEY_TITLE),
            artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST),
            art = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART),
            isPlaying = if (c != null) c.playbackState?.state == PlaybackState.STATE_PLAYING else musicActive,
            album = md?.getString(MediaMetadata.METADATA_KEY_ALBUM),
            durationMs = md?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.takeIf { it > 0 },
            upNext = upNextOf(c)
        )
    }
}

/**
 * Live loudness per band (0..1) from the phone's audio output, or null when the
 * microphone permission isn't granted or the device doesn't allow it.
 * Android needs RECORD_AUDIO to read the output mix; nothing is recorded or stored.
 */
@Composable
fun rememberAudioBands(enabled: Boolean, bands: Int): FloatArray? {
    val context = LocalContext.current
    var levels by remember { mutableStateOf<FloatArray?>(null) }
    val resumeTick = rememberResumeTick()
    val granted = remember(resumeTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    DisposableEffect(enabled, granted, bands) {
        if (!enabled || !granted) {
            levels = null
            return@DisposableEffect onDispose { }
        }
        val viz = runCatching { Visualizer(0) }.getOrNull()
        if (viz == null) {
            levels = null
            return@DisposableEffect onDispose { }
        }
        val smoothed = FloatArray(bands)
        runCatching {
            viz.captureSize = Visualizer.getCaptureSizeRange()[0].coerceAtLeast(128)
            viz.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, rate: Int) {}
                override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, rate: Int) {
                    if (fft == null || fft.size < 4) return
                    val bins = fft.size / 2
                    val out = FloatArray(bands)
                    for (b in 0 until bands) {
                        // Log-spaced bands so bass and treble both show up.
                        val start = (bins * (Math.pow(2.0, b * 7.0 / bands) - 1) / 127).toInt().coerceIn(1, bins - 1)
                        val end = (bins * (Math.pow(2.0, (b + 1) * 7.0 / bands) - 1) / 127).toInt().coerceIn(start + 1, bins)
                        var peak = 0f
                        for (i in start until end) {
                            val re = fft[i * 2].toFloat()
                            val im = fft[i * 2 + 1].toFloat()
                            peak = maxOf(peak, hypot(re, im))
                        }
                        val db = if (peak > 0f) (20 * ln(peak.toDouble()) / ln(10.0)).toFloat() else 0f
                        val target = (db / 40f).coerceIn(0f, 1f)
                        smoothed[b] = if (target > smoothed[b]) target else smoothed[b] * 0.82f + target * 0.18f
                        out[b] = smoothed[b]
                    }
                    levels = out
                }
            }, (Visualizer.getMaxCaptureRate() / 2).coerceAtMost(20000), false, true)
            viz.enabled = true
        }.onFailure { levels = null }
        onDispose {
            runCatching { viz.enabled = false }
            runCatching { viz.release() }
        }
    }
    return levels
}

private const val PLAYER_PREFS = "pop_media_player"
private const val KEY_LAST_PLAYER = "last_player_package"

private fun rememberLastPlayer(context: Context, pkg: String) {
    context.getSharedPreferences(PLAYER_PREFS, Context.MODE_PRIVATE).edit().putString(KEY_LAST_PLAYER, pkg).apply()
}

/**
 * Starts music again when no player is open, like pressing play on headphones:
 * 1. a media-button press, which Android routes to the last player that registered for it;
 * 2. if no session appears, the last player's media browser service (what the system's own
 *    media controls use to resume apps like Spotify and YouTube Music), then play;
 * 3. a play press sent straight to that app's media button receiver;
 * 4. finally, open the app so the user can press play there.
 */
fun resumeLastPlayer(context: Context) {
    val app = context.applicationContext
    sendMediaKey(app, KeyEvent.KEYCODE_MEDIA_PLAY)
    val lastPkg = app.getSharedPreferences(PLAYER_PREFS, Context.MODE_PRIVATE).getString(KEY_LAST_PLAYER, null)
        ?: return
    val handler = android.os.Handler(android.os.Looper.getMainLooper())
    handler.postDelayed({
        if (isAnythingPlaying(app)) return@postDelayed
        if (!playViaMediaBrowser(app, lastPkg) { ok -> if (!ok) playViaReceiverOrOpen(app, lastPkg) }) {
            playViaReceiverOrOpen(app, lastPkg)
        }
    }, 700)
}

private fun isAnythingPlaying(context: Context): Boolean {
    val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    return runCatching { am?.isMusicActive == true }.getOrDefault(false)
}

/** Returns false when the app has no media browser service. [done] reports whether play was sent. */
private fun playViaMediaBrowser(context: Context, pkg: String, done: (Boolean) -> Unit): Boolean {
    val service = context.packageManager.queryIntentServices(
        Intent("android.media.browse.MediaBrowserService").setPackage(pkg), 0
    ).firstOrNull()?.serviceInfo ?: return false
    var browser: android.media.browse.MediaBrowser? = null
    val callback = object : android.media.browse.MediaBrowser.ConnectionCallback() {
        override fun onConnected() {
            val ok = runCatching {
                MediaController(context, browser!!.sessionToken).transportControls.play()
            }.isSuccess
            done(ok)
            // Give the player a moment to start before letting go of it.
            android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ runCatching { browser?.disconnect() } }, 3000)
        }
        override fun onConnectionFailed() = done(false)
        override fun onConnectionSuspended() {}
    }
    // Ask for the "recent" root, as system media resumption does.
    val hints = android.os.Bundle().apply { putBoolean(android.service.media.MediaBrowserService.BrowserRoot.EXTRA_RECENT, true) }
    browser = android.media.browse.MediaBrowser(context, ComponentName(service.packageName, service.name), callback, hints)
    return runCatching { browser.connect() }.isSuccess
}

private fun playViaReceiverOrOpen(context: Context, pkg: String) {
    val receivers = context.packageManager.queryBroadcastReceivers(
        Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(pkg), 0
    )
    receivers.firstOrNull()?.activityInfo?.let { info ->
        val now = SystemClock.uptimeMillis()
        listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP).forEach { action ->
            runCatching {
                context.sendBroadcast(
                    Intent(Intent.ACTION_MEDIA_BUTTON)
                        .setComponent(ComponentName(info.packageName, info.name))
                        .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(now, now, action, KeyEvent.KEYCODE_MEDIA_PLAY, 0))
                )
            }
        }
    }
    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
        if (isAnythingPlaying(context)) return@postDelayed
        context.packageManager.getLaunchIntentForPackage(pkg)?.let {
            runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }, 800)
}
