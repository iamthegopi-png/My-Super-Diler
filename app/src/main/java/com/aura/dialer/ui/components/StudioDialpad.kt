package com.aura.dialer.ui.components

import android.media.AudioManager
import android.media.ToneGenerator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.dialer.data.ContactEntry
import com.aura.dialer.data.SimAccountInfo
import com.aura.dialer.ui.theme.StudioColors
import com.aura.dialer.ui.theme.liquidGlass

private data class KeySpec(val digit: String, val letters: String, val tone: Int)

private val KEYS = listOf(
    listOf(KeySpec("1", "∞", ToneGenerator.TONE_DTMF_1), KeySpec("2", "ABC", ToneGenerator.TONE_DTMF_2), KeySpec("3", "DEF", ToneGenerator.TONE_DTMF_3)),
    listOf(KeySpec("4", "GHI", ToneGenerator.TONE_DTMF_4), KeySpec("5", "JKL", ToneGenerator.TONE_DTMF_5), KeySpec("6", "MNO", ToneGenerator.TONE_DTMF_6)),
    listOf(KeySpec("7", "PQRS", ToneGenerator.TONE_DTMF_7), KeySpec("8", "TUV", ToneGenerator.TONE_DTMF_8), KeySpec("9", "WXYZ", ToneGenerator.TONE_DTMF_9)),
    listOf(KeySpec("*", "", ToneGenerator.TONE_DTMF_S), KeySpec("0", "+", ToneGenerator.TONE_DTMF_0), KeySpec("#", "", ToneGenerator.TONE_DTMF_P))
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StudioDialpad(
    dialedNumber: String,
    t9Matches: List<ContactEntry>,
    sims: List<SimAccountInfo>,
    selectedSimIndex: Int,
    onSelectSim: (Int) -> Unit,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onClear: () -> Unit,
    onCall: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val tones = remember { runCatching { ToneGenerator(AudioManager.STREAM_DTMF, 55) }.getOrNull() }
    DisposableEffect(Unit) { onDispose { tones?.release() } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp), elevated = true)
            .navigationBarsPadding()
            .padding(top = 12.dp, bottom = 18.dp, start = 18.dp, end = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .width(42.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.25f))
                .clickable { onDismiss() }
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Live T9 Contact Poster Strip
        AnimatedVisibility(
            visible = t9Matches.isNotEmpty(),
            enter = fadeIn() + expandVertically(spring(dampingRatio = 0.8f, stiffness = 400f)),
            exit = fadeOut() + shrinkVertically()
        ) {
            LazyRow(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 2.dp)
            ) {
                items(t9Matches, key = { it.id }) { m ->
                    Row(
                        modifier = Modifier
                            .liquidGlass(RoundedCornerShape(20.dp))
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onCall(m.number)
                            }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PosterAvatar(m.name, m.photoUri, StudioColors.OneUiBlue, sizeDp = 34)
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(m.name, color = StudioColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text(m.number, color = StudioColors.OneUiBlue, fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Number Readout
        Box(modifier = Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.Center) {
            val sz = when {
                dialedNumber.length > 14 -> 24.sp
                dialedNumber.length > 10 -> 28.sp
                else -> 34.sp
            }
            Text(
                text = dialedNumber.ifEmpty { "Dial number or T9 name" },
                color = if (dialedNumber.isEmpty()) StudioColors.TextMuted else StudioColors.TextPrimary,
                fontSize = if (dialedNumber.isEmpty()) 16.sp else sz,
                fontWeight = if (dialedNumber.isEmpty()) FontWeight.Normal else FontWeight.Medium,
                letterSpacing = if (dialedNumber.isEmpty()) 0.sp else 1.4.sp,
                maxLines = 1,
                overflow = TextOverflow.StartEllipsis
            )
        }

        // Dual-SIM Selector Pill (if 2 SIMs present)
        if (sims.size > 1) {
            Row(
                modifier = Modifier.padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                sims.forEach { sim ->
                    val active = sim.index == selectedSimIndex
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) StudioColors.OneUiBlue.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.06f))
                            .border(1.dp, if (active) StudioColors.OneUiBlue else Color.White.copy(alpha = 0.10f), CircleShape)
                            .clickable { onSelectSim(sim.index) }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.SimCard, null, tint = if (active) Color.White else StudioColors.TextMuted, modifier = Modifier.size(13.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(sim.label, color = if (active) Color.White else StudioColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            KEYS.forEach { row ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    row.forEach { key ->
                        val interaction = remember { MutableInteractionSource() }
                        val pressed by interaction.collectIsPressedAsState()
                        val scale by animateFloatAsState(
                            targetValue = if (pressed) 0.87f else 1f,
                            animationSpec = spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
                            label = "k_${key.digit}"
                        )
                        Box(
                            modifier = Modifier
                                .graphicsLayer { scaleX = scale; scaleY = scale }
                                .size(width = 88.dp, height = 64.dp)
                                .clip(RoundedCornerShape(26.dp))
                                .background(if (pressed) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
                                .border(1.dp, Color.White.copy(alpha = if (pressed) 0.34f else 0.10f), RoundedCornerShape(26.dp))
                                .combinedClickable(
                                    interactionSource = interaction,
                                    indication = null,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        tones?.startTone(key.tone, 75)
                                        onDigit(key.digit)
                                    },
                                    onLongClick = if (key.digit == "0") {
                                        { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onDigit("+") }
                                    } else null
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(key.digit, color = StudioColors.TextPrimary, fontSize = 27.sp, fontWeight = FontWeight.Medium, lineHeight = 28.sp)
                                if (key.letters.isNotEmpty()) {
                                    Text(key.letters, color = StudioColors.TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.3.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.08f))
                    .clickable { onDismiss() },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.KeyboardArrowDown, "Hide", tint = StudioColors.TextSecondary, modifier = Modifier.size(28.dp))
            }

            Box(
                modifier = Modifier
                    .size(70.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Color(0xFF34E878), Color(0xFF1DB954))))
                    .border(1.dp, Color.White.copy(alpha = 0.32f), CircleShape)
                    .clickable {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        val target = dialedNumber.ifEmpty { t9Matches.firstOrNull()?.number.orEmpty() }
                        if (target.isNotEmpty()) onCall(target)
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Call, "Call", tint = Color.White, modifier = Modifier.size(30.dp))
            }

            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(if (dialedNumber.isNotEmpty()) Color.White.copy(alpha = 0.08f) else Color.Transparent)
                    .combinedClickable(
                        enabled = dialedNumber.isNotEmpty(),
                        onClick = { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onBackspace() },
                        onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onClear() }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.Backspace,
                    "Backspace",
                    tint = if (dialedNumber.isNotEmpty()) StudioColors.TextPrimary else StudioColors.TextMuted.copy(alpha = 0.35f),
                    modifier = Modifier.size(23.dp)
                )
            }
        }
    }
}
