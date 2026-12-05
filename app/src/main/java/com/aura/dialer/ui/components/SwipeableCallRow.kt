package com.aura.dialer.ui.components

import android.provider.CallLog
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aura.dialer.data.CallLogEntry
import com.aura.dialer.data.DialerRepository
import com.aura.dialer.recording.CallRecordingItem
import com.aura.dialer.ui.theme.StudioColors
import com.aura.dialer.ui.theme.liquidGlass
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SwipeableCallRow(
    entry: CallLogEntry,
    recording: CallRecordingItem?,
    isPlaying: Boolean,
    onOpenDetails: () -> Unit,
    onCall: () -> Unit,
    onSms: () -> Unit,
    onToggleRecordingPlay: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val dragX = remember { Animatable(0f) }

    val isMissed = entry.type == CallLog.Calls.MISSED_TYPE || entry.type == CallLog.Calls.REJECTED_TYPE
    val typeIcon = when (entry.type) {
        CallLog.Calls.OUTGOING_TYPE -> Icons.AutoMirrored.Rounded.CallMade
        CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE -> Icons.AutoMirrored.Rounded.CallMissed
        else -> Icons.AutoMirrored.Rounded.CallReceived
    }
    val typeTint = when (entry.type) {
        CallLog.Calls.OUTGOING_TYPE -> StudioColors.OneUiBlue
        CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE -> StudioColors.AppleRed
        else -> StudioColors.AppleGreen
    }
    val title = entry.name ?: entry.number

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
    ) {
        // One UI Swipe Action Underlay (Green Call Right | Blue SMS Left)
        Row(
            modifier = Modifier
                .matchParentSize()
                .background(
                    when {
                        dragX.value > 10f -> StudioColors.AppleGreen.copy(alpha = 0.85f)
                        dragX.value < -10f -> StudioColors.OneUiBlue.copy(alpha = 0.85f)
                        else -> Color.Transparent
                    }
                )
                .padding(horizontal = 24.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Call, null, tint = Color.White, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Call", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Message", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(modifier = Modifier.width(8.dp))
                Icon(Icons.Rounded.Sms, null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
        }

        // Foreground Liquid Glass Card
        Row(
            modifier = Modifier
                .offset { IntOffset(dragX.value.roundToInt(), 0) }
                .fillMaxWidth()
                .liquidGlass(RoundedCornerShape(24.dp))
                .draggable(
                    orientation = Orientation.Horizontal,
                    state = rememberDraggableState { delta ->
                        scope.launch {
                            dragX.snapTo((dragX.value + delta).coerceIn(-220f, 220f))
                        }
                    },
                    onDragStopped = {
                        when {
                            dragX.value > 135f -> {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onCall()
                            }
                            dragX.value < -135f -> {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSms()
                            }
                        }
                        scope.launch {
                            dragX.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 460f))
                        }
                    }
                )
                .clickable { onOpenDetails() }
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PosterAvatar(name = title, photoUri = entry.photoUri, accent = typeTint, sizeDp = 46)
            Spacer(modifier = Modifier.width(13.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = if (isMissed) StudioColors.AppleRed else StudioColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(typeIcon, null, tint = typeTint, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = buildString {
                            append(DialerRepository.formatRelativeTime(entry.dateMillis))
                            if (entry.durationSec > 0) append(" • ${DialerRepository.formatDuration(entry.durationSec)}")
                            if (entry.simSlotLabel != null) append(" • ${entry.simSlotLabel}")
                        },
                        color = StudioColors.TextSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (recording != null) {
                Box(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            if (isPlaying) StudioColors.AppleRed.copy(alpha = 0.25f)
                            else StudioColors.StudioViolet.copy(alpha = 0.22f)
                        )
                        .clickable { onToggleRecordingPlay() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = "Play Recording",
                        tint = if (isPlaying) StudioColors.AppleRed else StudioColors.StudioViolet,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(StudioColors.AppleGreen.copy(alpha = 0.16f))
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onCall()
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Call, "Call", tint = StudioColors.AppleGreen, modifier = Modifier.size(19.dp))
            }
        }
    }
}

@Composable
fun PosterAvatar(
    name: String,
    photoUri: String?,
    accent: Color,
    sizeDp: Int = 46
) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.32f), accent.copy(alpha = 0.10f))))
            .border(1.dp, accent.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (!photoUri.isNullOrBlank()) {
            AsyncImage(
                model = photoUri,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val initial = name.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "#"
            Text(initial, color = Color.White, fontSize = (sizeDp * 0.38f).sp, fontWeight = FontWeight.Bold)
        }
    }
}
