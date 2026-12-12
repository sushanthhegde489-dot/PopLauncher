package com.sushanth.poplauncher.widgets.builtin.services

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

enum class RecorderMode(val label: String, val shortLabel: String, val description: String) {
    SYSTEM("System audio", "System", "Only sound playing on the phone"),
    SYSTEM_MIC("System + surroundings", "System + mic", "Phone audio mixed with the microphone")
}

sealed interface RecorderState {
    data class Idle(val lastUri: Uri? = null, val error: String? = null) : RecorderState
    data class Recording(val startedAt: Long, val mode: RecorderMode) : RecorderState
}

/**
 * Foreground service that records device audio (Android 10+ AudioPlaybackCapture) and, in
 * [RecorderMode.SYSTEM_MIC], mixes in the microphone. Saves AAC/.m4a to the Recordings folder.
 */
class AudioRecorderService : Service() {

    private var projection: MediaProjection? = null
    @Volatile private var running = false
    private var worker: Thread? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopRecording()
            ACTION_START -> {
                if (running) return START_NOT_STICKY
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    finish(error = "Needs Android 10 or newer")
                    return START_NOT_STICKY
                }
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val data = IntentCompat.getParcelableExtra(intent, EXTRA_DATA, Intent::class.java)
                val mode = RecorderMode.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_MODE) } ?: RecorderMode.SYSTEM_MIC
                if (data == null || resultCode != Activity.RESULT_OK) {
                    finish(error = "Screen capture permission was not given")
                    return START_NOT_STICKY
                }
                startRecording(resultCode, data, mode)
            }
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun canUseMic() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun startRecording(resultCode: Int, data: Intent, requestedMode: RecorderMode) {
        if (!canUseMic()) {
            finish(error = "Microphone permission is needed to capture audio")
            return
        }
        val mode = requestedMode
        // Android 14+: must be in the foreground (with the right types) before getMediaProjection().
        var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        if (mode == RecorderMode.SYSTEM_MIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        }
        val notification = buildNotification(mode)
        val started = runCatching { ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type) }
        if (started.isFailure) {
            finish(error = "Couldn't start recording")
            return
        }
        val mpm = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val mp = runCatching { mpm.getMediaProjection(resultCode, data) }.getOrNull()
        if (mp == null) {
            finish(error = "Couldn't start audio capture")
            return
        }
        projection = mp
        // Required before use on Android 14+; also tells us when the user revokes capture.
        mp.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() { stopRecording() }
        }, Handler(Looper.getMainLooper()))

        running = true
        _state.value = RecorderState.Recording(System.currentTimeMillis(), mode)
        worker = thread(name = "PopLauncherRecorder") {
            val uri = runCatching { record(mp, mode) }.getOrNull()
            Handler(Looper.getMainLooper()).post {
                finish(uri = uri, error = if (uri == null) "Recording failed or was empty" else null)
            }
        }
    }

    /** Capture → (mix) → AAC → MediaStore. Runs on the worker thread until [running] is false. */
    @SuppressLint("MissingPermission")
    @RequiresApi(Build.VERSION_CODES.Q)
    private fun record(mp: MediaProjection, mode: RecorderMode): Uri? {
        val format = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
            .build()
        val minBuf = AudioRecord.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val bufferBytes = maxOf(minBuf * 2, 8192)
        val captureConfig = AudioPlaybackCaptureConfiguration.Builder(mp)
            .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
            .addMatchingUsage(AudioAttributes.USAGE_GAME)
            .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN)
            .build()
        val system = AudioRecord.Builder()
            .setAudioFormat(format)
            .setBufferSizeInBytes(bufferBytes)
            .setAudioPlaybackCaptureConfig(captureConfig)
            .build()
        val mic = if (mode == RecorderMode.SYSTEM_MIC) {
            AudioRecord(MediaRecorder.AudioSource.MIC, SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, bufferBytes)
                .takeIf { it.state == AudioRecord.STATE_INITIALIZED }
        } else null

        val uri = createOutput() ?: run { system.release(); mic?.release(); return null }
        val pfd = contentResolver.openFileDescriptor(uri, "rw") ?: run {
            system.release(); mic?.release(); contentResolver.delete(uri, null, null); return null
        }
        val muxer = MediaMuxer(pfd.fileDescriptor, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
            configure(
                MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, SAMPLE_RATE, 1).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, bufferBytes)
                },
                null, null, MediaCodec.CONFIGURE_FLAG_ENCODE
            )
            start()
        }

        // The device may ignore the requested format (e.g. deliver stereo); work with what it gives.
        val systemChannels = system.channelCount.coerceAtLeast(1)
        val raw = ShortArray(bufferBytes / 2 * systemChannels)
        val samples = ShortArray(bufferBytes / 2)
        val micSamples = ShortArray(bufferBytes / 2)
        val info = MediaCodec.BufferInfo()
        var track = -1
        var muxerStarted = false
        var totalSamples = 0L
        var wroteAudio = false

        fun drain(endOfStream: Boolean) {
            while (true) {
                val index = encoder.dequeueOutputBuffer(info, if (endOfStream) 10_000 else 0)
                when {
                    index == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!endOfStream) return
                    index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        track = muxer.addTrack(encoder.outputFormat)
                        muxer.start()
                        muxerStarted = true
                    }
                    index >= 0 -> {
                        val out = encoder.getOutputBuffer(index)
                        if (out != null && info.size > 0 && muxerStarted && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            out.position(info.offset)
                            out.limit(info.offset + info.size)
                            muxer.writeSampleData(track, out, info)
                            wroteAudio = true
                        }
                        encoder.releaseOutputBuffer(index, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return
                    }
                }
            }
        }

        try {
            system.startRecording()
            mic?.startRecording()
            val startedNs = System.nanoTime()
            while (running) {
                // Playback capture can return silence faster than real time when nothing is playing;
                // never get ahead of the clock or the recording would be longer than reality.
                // Wait *before* reading so every chunk that is read also gets encoded.
                val allowed = (System.nanoTime() - startedNs) * SAMPLE_RATE / 1_000_000_000L + SAMPLE_RATE / 10
                if (totalSamples > allowed) {
                    Thread.sleep(10)
                    continue
                }
                val rawRead = system.read(raw, 0, raw.size)
                if (rawRead <= 0) continue
                // Downmix to mono.
                val read = rawRead / systemChannels
                for (i in 0 until read) {
                    var sum = 0
                    for (c in 0 until systemChannels) sum += raw[i * systemChannels + c]
                    samples[i] = (sum / systemChannels).toShort()
                }
                if (mic != null) {
                    val micRead = mic.read(micSamples, 0, read)
                    for (i in 0 until minOf(read, micRead.coerceAtLeast(0))) {
                        samples[i] = (samples[i] + micSamples[i]).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                    }
                }
                // Keep trying until the encoder takes this chunk, draining output meanwhile,
                // so audio that was read is never dropped.
                var queued = false
                while (!queued) {
                    val inIndex = encoder.dequeueInputBuffer(10_000)
                    if (inIndex < 0) {
                        drain(false)
                        if (!running) break
                        continue
                    }
                    val inBuf = encoder.getInputBuffer(inIndex)
                    if (inBuf == null) {
                        // Hand the buffer back empty rather than leaking it.
                        encoder.queueInputBuffer(inIndex, 0, 0, totalSamples * 1_000_000L / SAMPLE_RATE, 0)
                        continue
                    }
                    inBuf.clear()
                    for (i in 0 until read) {
                        val s = samples[i].toInt()
                        inBuf.put((s and 0xFF).toByte())
                        inBuf.put((s shr 8 and 0xFF).toByte())
                    }
                    val ptsUs = totalSamples * 1_000_000L / SAMPLE_RATE
                    encoder.queueInputBuffer(inIndex, 0, read * 2, ptsUs, 0)
                    totalSamples += read
                    queued = true
                }
                drain(false)
            }
            val eosIndex = encoder.dequeueInputBuffer(10_000)
            if (eosIndex >= 0) {
                encoder.queueInputBuffer(eosIndex, 0, 0, totalSamples * 1_000_000L / SAMPLE_RATE, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                drain(true)
            }
        } finally {
            runCatching { system.stop() }; system.release()
            runCatching { mic?.stop() }; mic?.release()
            runCatching { encoder.stop() }; encoder.release()
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
            runCatching { pfd.close() }
        }

        return if (wroteAudio) {
            contentResolver.update(uri, ContentValues().apply { put(MediaStore.Audio.Media.IS_PENDING, 0) }, null, null)
            uri
        } else {
            contentResolver.delete(uri, null, null)
            null
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun createOutput(): Uri? = runCatching {
        val name = "PopLauncher_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date()) + ".m4a"
        val folder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            "${Environment.DIRECTORY_RECORDINGS}/PopLauncher"
        } else {
            "${Environment.DIRECTORY_MUSIC}/PopLauncher Recordings"
        }
        contentResolver.insert(
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, name)
                put(MediaStore.Audio.Media.MIME_TYPE, "audio/mp4")
                put(MediaStore.Audio.Media.RELATIVE_PATH, folder)
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
        )
    }.getOrNull()

    /** The worker thread notices and saves; with no recording in progress just shut down. */
    private fun stopRecording() {
        running = false
        if (worker?.isAlive != true) stopSelf()
    }

    private fun finish(uri: Uri? = null, error: String? = null) {
        running = false
        runCatching { projection?.stop() }
        projection = null
        val last = uri ?: (_state.value as? RecorderState.Idle)?.lastUri
        _state.value = RecorderState.Idle(lastUri = last, error = error)
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        runCatching { projection?.stop() }
        super.onDestroy()
    }

    private fun buildNotification(mode: RecorderMode): Notification {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Recorder", NotificationManager.IMPORTANCE_LOW))
        }
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, AudioRecorderService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Recording ${mode.label.lowercase()}")
            .setContentText("Tap Stop to save the recording")
            .setOngoing(true)
            .setUsesChronometer(true)
            .addAction(0, "Stop", stop)
            .build()
    }

    companion object {
        private const val SAMPLE_RATE = 44_100
        private const val CHANNEL_ID = "recorder"
        private const val NOTIFICATION_ID = 4107
        private const val ACTION_START = "com.sushanth.poplauncher.recorder.START"
        private const val ACTION_STOP = "com.sushanth.poplauncher.recorder.STOP"
        private const val EXTRA_RESULT_CODE = "resultCode"
        private const val EXTRA_DATA = "data"
        private const val EXTRA_MODE = "mode"

        private val _state = MutableStateFlow<RecorderState>(RecorderState.Idle())
        val state: StateFlow<RecorderState> = _state.asStateFlow()

        fun start(context: Context, resultCode: Int, data: Intent, mode: RecorderMode) {
            val intent = Intent(context, AudioRecorderService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_RESULT_CODE, resultCode)
                .putExtra(EXTRA_DATA, data)
                .putExtra(EXTRA_MODE, mode.name)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            runCatching {
                context.startService(Intent(context, AudioRecorderService::class.java).setAction(ACTION_STOP))
            }
        }
    }
}
