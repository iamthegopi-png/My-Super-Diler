package com.aura.dialer.recording

import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import com.aura.dialer.data.AudioSourceOption
import com.aura.dialer.data.AuraPreferences
import com.aura.dialer.data.DialerRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import rikka.shizuku.Shizuku
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class CallRecordingItem(
    val file: File,
    val numberKey: String,
    val timestampMillis: Long,
    val sizeKb: Long
)

object SilentRecorderEngine {
    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _activeSourceLabel = MutableStateFlow("")
    val activeSourceLabel: StateFlow<String> = _activeSourceLabel.asStateFlow()

    private val _playingPath = MutableStateFlow<String?>(null)
    val playingPath: StateFlow<String?> = _playingPath.asStateFlow()

    fun isShizukuActive(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun isShizukuAuthorized(): Boolean = runCatching {
        Shizuku.pingBinder() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    fun requestShizukuPermission(requestCode: Int = 9001) {
        runCatching {
            if (Shizuku.pingBinder() && !Shizuku.isPreV11()) {
                Shizuku.requestPermission(requestCode)
            }
        }
    }

    private fun recordingsDir(context: Context): File =
        File(context.getExternalFilesDir(null) ?: context.filesDir, "AuraRecordings").apply {
            if (!exists()) mkdirs()
        }

    fun startRecording(context: Context, number: String): Boolean {
        if (_isRecording.value) return true
        val cleanNum = DialerRepository.normalizeNumber(number).takeLast(12).ifEmpty { "Unknown" }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val outFile = File(recordingsDir(context), "REC_${cleanNum}_${stamp}.m4a")

        val preferred = AuraPreferences.settings.value.audioSource
        val fallbackOrder = listOf(
            preferred,
            AudioSourceOption.VOICE_COMM,
            AudioSourceOption.VOICE_RECOG,
            AudioSourceOption.MIC
        ).distinct()

        for (candidate in fallbackOrder) {
            val started = tryStartWithSource(context, outFile, candidate.source)
            if (started) {
                _isRecording.value = true
                _activeSourceLabel.value = candidate.label
                return true
            }
        }
        outFile.delete()
        return false
    }

    private fun tryStartWithSource(context: Context, file: File, source: Int): Boolean {
        return try {
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(source)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioSamplingRate(44100)
            mr.setAudioEncodingBitRate(128000)
            mr.setOutputFile(file.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            true
        } catch (_: Exception) {
            runCatching { recorder?.release() }
            recorder = null
            false
        }
    }

    fun stopRecording() {
        val mr = recorder ?: return
        runCatching { mr.stop() }
        runCatching { mr.reset() }
        runCatching { mr.release() }
        recorder = null
        _isRecording.value = false
        _activeSourceLabel.value = ""
    }

    fun listRecordings(context: Context): List<CallRecordingItem> {
        val files = recordingsDir(context).listFiles { f -> f.extension == "m4a" } ?: return emptyList()
        return files
            .sortedByDescending { it.lastModified() }
            .map { f ->
                val parts = f.nameWithoutExtension.split("_")
                val num = parts.getOrNull(1).orEmpty()
                CallRecordingItem(
                    file = f,
                    numberKey = num.takeLast(10),
                    timestampMillis = f.lastModified(),
                    sizeKb = (f.length() / 1024L).coerceAtLeast(1L)
                )
            }
    }

    fun togglePlayback(file: File) {
        if (_playingPath.value == file.absolutePath) {
            stopPlayback()
            return
        }
        stopPlayback()
        try {
            player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener { stopPlayback() }
                prepare()
                start()
            }
            _playingPath.value = file.absolutePath
        } catch (_: Exception) {
            stopPlayback()
        }
    }

    fun stopPlayback() {
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        _playingPath.value = null
    }
}
