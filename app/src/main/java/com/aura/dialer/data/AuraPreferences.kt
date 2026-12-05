package com.aura.dialer.data

import android.content.Context
import android.media.MediaRecorder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AutoRecordMode(val label: String) {
    ALL("All Calls"),
    UNKNOWN("Unknown Only"),
    OFF("Manual Only")
}

enum class AudioSourceOption(val label: String, val source: Int) {
    VOICE_CALL("Voice Call (Shizuku / System)", MediaRecorder.AudioSource.VOICE_CALL),
    VOICE_COMM("Voice Communication (Best Fallback)", MediaRecorder.AudioSource.VOICE_COMMUNICATION),
    VOICE_RECOG("Voice Recognition (Clean Mic)", MediaRecorder.AudioSource.VOICE_RECOGNITION),
    MIC("Standard Mic", MediaRecorder.AudioSource.MIC)
}

data class StudioSettings(
    val glassTint: Float = 0.48f,
    val unifiedView: Boolean = true,
    val autoRecordMode: AutoRecordMode = AutoRecordMode.ALL,
    val audioSource: AudioSourceOption = AudioSourceOption.VOICE_COMM,
    val screenUnknownCallers: Boolean = false,
    val preferredSimIndex: Int = 0,
    val blockedNumbers: Set<String> = emptySet()
)

object AuraPreferences {
    private const val PREF = "aura_studio_prefs"
    private const val NOTES_PREF = "aura_caller_notes"

    private val _settings = MutableStateFlow(StudioSettings())
    val settings: StateFlow<StudioSettings> = _settings.asStateFlow()

    fun init(context: Context) {
        val sp = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        _settings.value = StudioSettings(
            glassTint = sp.getFloat("glass_tint", 0.48f),
            unifiedView = sp.getBoolean("unified_view", true),
            autoRecordMode = AutoRecordMode.entries.getOrElse(sp.getInt("auto_rec", 0)) { AutoRecordMode.ALL },
            audioSource = AudioSourceOption.entries.getOrElse(sp.getInt("audio_src", 1)) { AudioSourceOption.VOICE_COMM },
            screenUnknownCallers = sp.getBoolean("screen_unknown", false),
            preferredSimIndex = sp.getInt("pref_sim", 0),
            blockedNumbers = sp.getStringSet("blocked", emptySet())?.toSet() ?: emptySet()
        )
    }

    fun update(context: Context, transform: (StudioSettings) -> StudioSettings) {
        val updated = transform(_settings.value)
        _settings.value = updated
        context.getSharedPreferences(PREF, Context.MODE_PRIVATE).edit()
            .putFloat("glass_tint", updated.glassTint)
            .putBoolean("unified_view", updated.unifiedView)
            .putInt("auto_rec", updated.autoRecordMode.ordinal)
            .putInt("audio_src", updated.audioSource.ordinal)
            .putBoolean("screen_unknown", updated.screenUnknownCallers)
            .putInt("pref_sim", updated.preferredSimIndex)
            .putStringSet("blocked", updated.blockedNumbers)
            .apply()
    }

    fun toggleBlock(context: Context, rawNumber: String): Boolean {
        val norm = DialerRepository.normalizeNumber(rawNumber)
        var nowBlocked = false
        update(context) { current ->
            val next = current.blockedNumbers.toMutableSet()
            nowBlocked = if (next.contains(norm)) {
                next.remove(norm); false
            } else {
                next.add(norm); true
            }
            current.copy(blockedNumbers = next)
        }
        return nowBlocked
    }

    fun isBlocked(context: Context, rawNumber: String): Boolean {
        val norm = DialerRepository.normalizeNumber(rawNumber)
        val set = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .getStringSet("blocked", emptySet()) ?: emptySet()
        return set.any { it.endsWith(norm.takeLast(10)) && norm.length >= 7 || it == norm }
    }

    fun getNote(context: Context, rawNumber: String): String {
        val key = DialerRepository.normalizeNumber(rawNumber).takeLast(10)
        return context.getSharedPreferences(NOTES_PREF, Context.MODE_PRIVATE)
            .getString(key, "").orEmpty()
    }

    fun saveNote(context: Context, rawNumber: String, note: String) {
        val key = DialerRepository.normalizeNumber(rawNumber).takeLast(10)
        context.getSharedPreferences(NOTES_PREF, Context.MODE_PRIVATE).edit()
            .putString(key, note.trim())
            .apply()
    }
}
