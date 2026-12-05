package com.aura.dialer.telecom

import android.content.Context
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import android.telecom.VideoProfile
import com.aura.dialer.data.AuraPreferences
import com.aura.dialer.data.AutoRecordMode
import com.aura.dialer.data.DialerRepository
import com.aura.dialer.recording.SilentRecorderEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ActiveCallUiState(
    val hasCall: Boolean = false,
    val number: String = "",
    val displayName: String? = null,
    val photoUri: String? = null,
    val state: Int = Call.STATE_DISCONNECTED,
    val connectTimeMillis: Long = 0L,
    val isMuted: Boolean = false,
    val audioRoute: Int = CallAudioState.ROUTE_EARPIECE,
    val supportedRoutes: Int = CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_SPEAKER,
    val isHolding: Boolean = false
)

object CallManager {
    private var service: InCallService? = null
    private var currentCall: Call? = null
    private var autoRecordTriggered = false

    private val _uiState = MutableStateFlow(ActiveCallUiState())
    val uiState: StateFlow<ActiveCallUiState> = _uiState.asStateFlow()

    fun attachService(inCallService: InCallService) {
        service = inCallService
    }

    fun detachService() {
        SilentRecorderEngine.stopRecording()
        service = null
        currentCall = null
        _uiState.value = ActiveCallUiState()
    }

    private fun Call.compatState(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) details.state
        else @Suppress("DEPRECATION") state

    fun onCallAdded(context: Context, call: Call) {
        currentCall = call
        autoRecordTriggered = false
        call.registerCallback(object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) {
                syncCall(context, call)
            }

            override fun onDetailsChanged(call: Call, details: Call.Details) {
                syncCall(context, call)
            }
        })
        syncCall(context, call)
    }

    fun onCallRemoved(call: Call) {
        if (currentCall == call) {
            SilentRecorderEngine.stopRecording()
            currentCall = null
            autoRecordTriggered = false
            _uiState.value = ActiveCallUiState()
        }
    }

    @Suppress("DEPRECATION")
    fun onAudioStateChanged(audioState: CallAudioState) {
        _uiState.value = _uiState.value.copy(
            isMuted = audioState.isMuted,
            audioRoute = audioState.route,
            supportedRoutes = audioState.supportedRouteMask
        )
    }

    private fun syncCall(context: Context, call: Call) {
        val rawNumber = call.details?.handle?.schemeSpecificPart ?: "Unknown"
        val (name, photo) = DialerRepository.lookupCallerSync(context, rawNumber)
        val st = call.compatState()

        if (st == Call.STATE_ACTIVE && !autoRecordTriggered) {
            autoRecordTriggered = true
            val mode = AuraPreferences.settings.value.autoRecordMode
            val shouldRecord = when (mode) {
                AutoRecordMode.ALL -> true
                AutoRecordMode.UNKNOWN -> name == null
                AutoRecordMode.OFF -> false
            }
            if (shouldRecord) {
                SilentRecorderEngine.startRecording(context, rawNumber)
            }
        } else if (st == Call.STATE_DISCONNECTED || st == Call.STATE_DISCONNECTING) {
            SilentRecorderEngine.stopRecording()
        }

        _uiState.value = _uiState.value.copy(
            hasCall = st != Call.STATE_DISCONNECTED,
            number = rawNumber,
            displayName = name ?: call.details?.callerDisplayName?.takeIf { it.isNotBlank() },
            photoUri = photo,
            state = st,
            connectTimeMillis = call.details?.connectTimeMillis ?: 0L,
            isHolding = st == Call.STATE_HOLDING
        )
    }

    fun answer() {
        currentCall?.answer(VideoProfile.STATE_AUDIO_ONLY)
    }

    fun hangupOrReject() {
        val call = currentCall ?: return
        if (call.compatState() == Call.STATE_RINGING) {
            call.reject(false, null)
        } else {
            call.disconnect()
        }
    }

    fun toggleHold() {
        val call = currentCall ?: return
        if (call.compatState() == Call.STATE_HOLDING) call.unhold() else call.hold()
    }

    fun toggleMute() {
        val next = !_uiState.value.isMuted
        service?.setMuted(next)
        _uiState.value = _uiState.value.copy(isMuted = next)
    }

    @Suppress("DEPRECATION")
    fun cycleAudioRoute() {
        val current = _uiState.value.audioRoute
        val supported = _uiState.value.supportedRoutes
        val next = when {
            current == CallAudioState.ROUTE_EARPIECE && (supported and CallAudioState.ROUTE_SPEAKER) != 0 ->
                CallAudioState.ROUTE_SPEAKER
            current == CallAudioState.ROUTE_SPEAKER && (supported and CallAudioState.ROUTE_BLUETOOTH) != 0 ->
                CallAudioState.ROUTE_BLUETOOTH
            else -> CallAudioState.ROUTE_EARPIECE
        }
        service?.setAudioRoute(next)
    }

    fun sendDtmf(digit: Char) {
        currentCall?.playDtmfTone(digit)
        currentCall?.stopDtmfTone()
    }

    fun toggleManualRecording(context: Context) {
        if (SilentRecorderEngine.isRecording.value) {
            SilentRecorderEngine.stopRecording()
        } else {
            SilentRecorderEngine.startRecording(context, _uiState.value.number)
        }
    }
}
