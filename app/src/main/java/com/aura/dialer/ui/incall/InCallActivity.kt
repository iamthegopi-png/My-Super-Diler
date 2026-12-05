package com.aura.dialer.ui.incall

import android.graphics.Color
import android.os.Bundle
import android.telecom.Call
import android.telecom.CallAudioState
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.RadioButtonChecked
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aura.dialer.data.AuraPreferences
import com.aura.dialer.data.DialerRepository
import com.aura.dialer.recording.SilentRecorderEngine
import com.aura.dialer.telecom.ActiveCallUiState
import com.aura.dialer.telecom.CallManager
import com.aura.dialer.ui.theme.AuraStudioTheme
import com.aura.dialer.ui.theme.StudioColors
import com.aura.dialer.ui.theme.liquidGlass
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class InCallActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        AuraPreferences.init(applicationContext)

        setContent {
            val settings by AuraPreferences.settings.collectAsState()
            val callState by CallManager.uiState.collectAsState()
            val isRecording by SilentRecorderEngine.isRecording.collectAsState()

            LaunchedEffect(callState.hasCall) {
                if (!callState.hasCall) {
                    delay(450)
                    if (!CallManager.uiState.value.hasCall) finish()
                }
            }

            AuraStudioTheme(glassTint = settings.glassTint) {
                InCallStudioScreen(
                    state = callState,
                    isRecording = isRecording
                )
            }
        }
    }
}

@Composable
private fun InCallStudioScreen(
    state: ActiveCallUiState,
    isRecording: Boolean
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var elapsedSec by remember { mutableLongStateOf(0L) }
    var showKeypad by remember { mutableStateOf(false) }
    var showNotes by remember { mutableStateOf(false) }
    var showQuickSms by remember { mutableStateOf(false) }
    var noteText by remember(state.number) { mutableStateOf(AuraPreferences.getNote(context, state.number)) }

    LaunchedEffect(state.state, state.connectTimeMillis) {
        while (state.state == Call.STATE_ACTIVE) {
            val base = if (state.connectTimeMillis > 0L) state.connectTimeMillis else System.currentTimeMillis()
            elapsedSec = ((System.currentTimeMillis() - base) / 1000L).coerceAtLeast(0L)
            delay(1000L)
        }
    }

    val statusText = when (state.state) {
        Call.STATE_RINGING -> "Incoming Call"
        Call.STATE_DIALING, Call.STATE_CONNECTING -> "Calling..."
        Call.STATE_HOLDING -> "On Hold"
        Call.STATE_ACTIVE -> DialerRepository.formatDuration(elapsedSec)
        else -> "Call Ended"
    }

    val pulse = rememberInfiniteTransition(label = "recPulse")
    val recAlpha by pulse.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "recAlpha"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.VoidBlack)
    ) {
        // Full-Screen Contact Poster Backdrop (iOS Contact Poster + One UI Ambient Blur)
        if (!state.photoUri.isNullOrBlank()) {
            AsyncImage(
                model = state.photoUri,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(32.dp)
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f),
                                androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.35f),
                                StudioColors.VoidBlack.copy(alpha = 0.94f)
                            )
                        )
                    )
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                StudioColors.OneUiBlue.copy(alpha = 0.28f),
                                StudioColors.StudioViolet.copy(alpha = 0.16f),
                                StudioColors.VoidBlack
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Silent REC Studio Capsule (only visible to you)
            Row(
                modifier = Modifier
                    .liquidGlass(CircleShape, elevated = true)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isRecording) Icons.Rounded.RadioButtonChecked else Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = if (isRecording) StudioColors.AppleRed.copy(alpha = recAlpha) else StudioColors.AppleGreen,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isRecording) "SILENT REC ACTIVE" else "AURA HD VOICE",
                    color = StudioColors.TextPrimary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }

            Spacer(modifier = Modifier.height(26.dp))

            // High-Res Caller Poster Portrait
            Box(
                modifier = Modifier
                    .size(116.dp)
                    .clip(CircleShape)
                    .background(StudioColors.OneUiBlue.copy(alpha = 0.22f))
                    .border(2.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.32f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (!state.photoUri.isNullOrBlank()) {
                    AsyncImage(
                        model = state.photoUri,
                        contentDescription = state.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    val letter = (state.displayName ?: state.number).firstOrNull()?.uppercaseChar()?.toString() ?: "#"
                    Text(
                        text = letter,
                        color = androidx.compose.ui.graphics.Color.White,
                        fontSize = 44.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Bold Apple Poster Typography
            Text(
                text = state.displayName ?: state.number,
                color = StudioColors.TextPrimary,
                fontSize = 32.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.6).sp,
                textAlign = TextAlign.Center
            )
            if (state.displayName != null) {
                Text(
                    text = state.number,
                    color = StudioColors.TextSecondary,
                    fontSize = 15.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            Text(
                text = statusText,
                color = if (state.state == Call.STATE_ACTIVE) StudioColors.AppleGreen else StudioColors.OneUiBlue,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 8.dp)
            )

            Spacer(modifier = Modifier.weight(1f))

            // In-Call Notes Drawer (Call Context)
            AnimatedVisibility(visible = showNotes) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                        .liquidGlass(RoundedCornerShape(24.dp), elevated = true)
                        .padding(16.dp)
                ) {
                    Text(
                        text = "In-Call Note (Auto-saved to Caller)",
                        color = StudioColors.TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    BasicTextField(
                        value = noteText,
                        onValueChange = {
                            noteText = it
                            AuraPreferences.saveNote(context, state.number, it)
                        },
                        textStyle = TextStyle(color = StudioColors.TextPrimary, fontSize = 15.sp),
                        cursorBrush = SolidColor(StudioColors.OneUiBlue),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(74.dp)
                    )
                }
            }

            // In-Call DTMF Mini Keypad
            AnimatedVisibility(visible = showKeypad) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                        .liquidGlass(RoundedCornerShape(26.dp), elevated = true)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("123", "456", "789", "*0#").forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            row.forEach { ch ->
                                Box(
                                    modifier = Modifier
                                        .size(width = 78.dp, height = 46.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.08f))
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            CallManager.sendDtmf(ch)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(ch.toString(), color = StudioColors.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }
                }
            }

            // Quick Decline SMS Drawer
            AnimatedVisibility(visible = showQuickSms) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                        .liquidGlass(RoundedCornerShape(24.dp), elevated = true)
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        "Can't talk right now. I'll call you back.",
                        "In a meeting, please text me.",
                        "On my way, call you in 10 mins."
                    ).forEach { reply ->
                        Text(
                            text = reply,
                            color = StudioColors.TextPrimary,
                            fontSize = 14.sp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(androidx.compose.ui.graphics.Color.White.copy(alpha = 0.07f))
                                .clickable {
                                    CallManager.hangupOrReject()
                                    DialerRepository.openSms(context, state.number, reply)
                                }
                                .padding(horizontal = 14.dp, vertical = 11.dp)
                        )
                    }
                }
            }

            if (state.state == Call.STATE_RINGING) {
                // Quick Decline Message Pill
                Row(
                    modifier = Modifier
                        .padding(bottom = 22.dp)
                        .liquidGlass(CircleShape)
                        .clickable { showQuickSms = !showQuickSms }
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Sms, null, tint = StudioColors.TextPrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Quick Decline Message", color = StudioColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }

                // Physics Slide-to-Answer + Reject Bar
                SlideToAnswerBar(
                    onAnswer = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        CallManager.answer()
                    },
                    onDecline = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        CallManager.hangupOrReject()
                    }
                )
            } else {
                // 3x2 Liquid Glass Studio Control Matrix
                val routeIcon = when (state.audioRoute) {
                    CallAudioState.ROUTE_BLUETOOTH -> Icons.Rounded.Bluetooth
                    else -> Icons.Rounded.VolumeUp
                }
                val routeLabel = when (state.audioRoute) {
                    CallAudioState.ROUTE_BLUETOOTH -> "Bluetooth"
                    CallAudioState.ROUTE_SPEAKER -> "Speaker"
                    else -> "Audio"
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(RoundedCornerShape(32.dp), elevated = true)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        GlassCallToggle(
                            label = if (state.isMuted) "Unmute" else "Mute",
                            icon = if (state.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            active = state.isMuted,
                            onClick = { CallManager.toggleMute() }
                        )
                        GlassCallToggle(
                            label = "Keypad",
                            icon = Icons.Rounded.Dialpad,
                            active = showKeypad,
                            onClick = { showKeypad = !showKeypad; showNotes = false }
                        )
                        GlassCallToggle(
                            label = routeLabel,
                            icon = routeIcon,
                            active = state.audioRoute != CallAudioState.ROUTE_EARPIECE,
                            onClick = { CallManager.cycleAudioRoute() }
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        GlassCallToggle(
                            label = if (isRecording) "Recording" else "Record",
                            icon = Icons.Rounded.RadioButtonChecked,
                            active = isRecording,
                            activeColor = StudioColors.AppleRed,
                            onClick = { CallManager.toggleManualRecording(context) }
                        )
                        GlassCallToggle(
                            label = if (state.isHolding) "Resume" else "Hold",
                            icon = Icons.Rounded.Pause,
                            active = state.isHolding,
                            onClick = { CallManager.toggleHold() }
                        )
                        GlassCallToggle(
                            label = "Notes",
                            icon = Icons.Rounded.EditNote,
                            active = showNotes,
                            onClick = { showNotes = !showNotes; showKeypad = false }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(22.dp))

                // Crimson End Call Pill
                Box(
                    modifier = Modifier
                        .size(74.dp)
                        .clip(CircleShape)
                        .background(StudioColors.AppleRed)
                        .clickable {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            CallManager.hangupOrReject()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.CallEnd, "End Call", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(32.dp))
                }
            }
        }
    }
}

@Composable
private fun GlassCallToggle(
    label: String,
    icon: ImageVector,
    active: Boolean,
    activeColor: androidx.compose.ui.graphics.Color = StudioColors.OneUiBlue,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(CircleShape)
                .background(if (active) activeColor else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.10f))
                .border(1.dp, androidx.compose.ui.graphics.Color.White.copy(alpha = 0.16f), CircleShape)
                .clickable { onClick() },
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, label, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(25.dp))
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(label, color = StudioColors.TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SlideToAnswerBar(
    onAnswer: () -> Unit,
    onDecline: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val offsetX = remember { Animatable(0f) }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(66.dp)
                .clip(CircleShape)
                .background(StudioColors.AppleRed)
                .clickable { onDecline() },
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.CallEnd, "Decline", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(28.dp))
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .height(66.dp)
                .liquidGlass(CircleShape, elevated = true)
                .padding(5.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                text = "Slide to answer  →",
                color = StudioColors.TextSecondary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.align(Alignment.Center)
            )
            Box(
                modifier = Modifier
                    .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(StudioColors.AppleGreen)
                    .draggable(
                        orientation = Orientation.Horizontal,
                        state = rememberDraggableState { delta ->
                            scope.launch {
                                offsetX.snapTo((offsetX.value + delta).coerceIn(0f, 340f))
                            }
                        },
                        onDragStopped = {
                            if (offsetX.value > 210f) {
                                onAnswer()
                            } else {
                                scope.launch { offsetX.animateTo(0f, spring(dampingRatio = 0.65f, stiffness = 420f)) }
                            }
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Call, "Answer", tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(26.dp))
            }
        }
    }
}
