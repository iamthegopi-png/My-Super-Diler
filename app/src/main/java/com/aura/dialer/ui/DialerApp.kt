package com.aura.dialer.ui

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CallLog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.aura.dialer.data.AudioSourceOption
import com.aura.dialer.data.AuraPreferences
import com.aura.dialer.data.AutoRecordMode
import com.aura.dialer.data.CallLogEntry
import com.aura.dialer.data.ContactEntry
import com.aura.dialer.data.DialerRepository
import com.aura.dialer.data.SimAccountInfo
import com.aura.dialer.data.StudioSettings
import com.aura.dialer.recording.CallRecordingItem
import com.aura.dialer.recording.SilentRecorderEngine
import com.aura.dialer.ui.components.PosterAvatar
import com.aura.dialer.ui.components.StudioDialpad
import com.aura.dialer.ui.components.SwipeableCallRow
import com.aura.dialer.ui.theme.StudioColors
import com.aura.dialer.ui.theme.liquidGlass
import kotlinx.coroutines.launch

private enum class StudioTab(val label: String, val icon: ImageVector) {
    CALLS("Calls", Icons.Rounded.History),
    CONTACTS("Contacts", Icons.Rounded.Person),
    VAULT("Recordings", Icons.Rounded.GraphicEq)
}

private enum class CallFilter(val label: String) {
    ALL("All"),
    MISSED("Missed"),
    UNKNOWN("Unknown"),
    RECORDED("Recorded")
}

@Composable
fun AuraDialerApp(
    externalDialNumber: String? = null,
    onConsumeExternalDial: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val settings by AuraPreferences.settings.collectAsState()
    val playingPath by SilentRecorderEngine.playingPath.collectAsState()

    val requiredPerms = remember {
        arrayOf(
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.RECORD_AUDIO
        )
    }

    var permsGranted by remember {
        mutableStateOf(
            requiredPerms.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
        )
    }

    val roleManager = remember { context.getSystemService(Context.ROLE_SERVICE) as RoleManager }
    var isDefaultDialer by remember { mutableStateOf(roleManager.isRoleHeld(RoleManager.ROLE_DIALER)) }

    var selectedTab by remember { mutableStateOf(StudioTab.CALLS) }
    var activeFilter by remember { mutableStateOf(CallFilter.ALL) }
    var searchQuery by remember { mutableStateOf("") }

    var contacts by remember { mutableStateOf<List<ContactEntry>>(emptyList()) }
    var callLogs by remember { mutableStateOf<List<CallLogEntry>>(emptyList()) }
    var recordings by remember { mutableStateOf<List<CallRecordingItem>>(emptyList()) }
    var sims by remember { mutableStateOf<List<SimAccountInfo>>(emptyList()) }

    var showDialpad by remember { mutableStateOf(false) }
    var dialedNumber by remember { mutableStateOf("") }
    var showStudioSettings by remember { mutableStateOf(false) }
    var inspectedCaller by remember { mutableStateOf<Pair<String?, String>?>(null) }

    // One UI Ambient Scroll Collapse state
    var isCompactHeader by remember { mutableStateOf(false) }
    var dockVisible by remember { mutableStateOf(true) }

    val scrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -12f) {
                    isCompactHeader = true
                    dockVisible = false
                } else if (available.y > 12f) {
                    isCompactHeader = false
                    dockVisible = true
                }
                return Offset.Zero
            }
        }
    }

    fun refreshAll() {
        scope.launch {
            val loadedContacts = DialerRepository.loadContacts(context)
            contacts = loadedContacts
            callLogs = DialerRepository.loadCallLogs(context, loadedContacts)
            recordings = SilentRecorderEngine.listRecordings(context)
            sims = DialerRepository.getAvailableSims(context)
            isDefaultDialer = roleManager.isRoleHeld(RoleManager.ROLE_DIALER)
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        permsGranted = res.values.all { it }
        refreshAll()
    }

    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        isDefaultDialer = roleManager.isRoleHeld(RoleManager.ROLE_DIALER)
    }

    LaunchedEffect(permsGranted) {
        if (permsGranted) refreshAll() else permLauncher.launch(requiredPerms)
    }

    LaunchedEffect(externalDialNumber) {
        if (!externalDialNumber.isNullOrBlank()) {
            dialedNumber = externalDialNumber
            showDialpad = true
            onConsumeExternalDial()
        }
    }

    val activeSimHandle = sims.getOrNull(settings.preferredSimIndex)?.handle
    val recordingByNumber = remember(recordings) { recordings.associateBy { it.numberKey } }
    val starredContacts = remember(contacts) { contacts.filter { it.isStarred } }
    val t9Matches = remember(contacts, dialedNumber) { DialerRepository.filterT9(contacts, dialedNumber) }

    val headerTopPad by animateDpAsState(
        targetValue = if (isCompactHeader) 6.dp else 26.dp,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = 360f),
        label = "oneUiReach"
    )

    val ambientColor by animateColorAsState(
        targetValue = when (selectedTab) {
            StudioTab.CALLS -> StudioColors.OneUiBlue.copy(alpha = 0.24f)
            StudioTab.CONTACTS -> StudioColors.StudioCyan.copy(alpha = 0.20f)
            StudioTab.VAULT -> StudioColors.StudioViolet.copy(alpha = 0.24f)
        },
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "ambient"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.VoidBlack)
            .background(
                Brush.radialGradient(
                    colors = listOf(ambientColor, Color.Transparent),
                    center = Offset(220f, 140f),
                    radius = 960f
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .nestedScroll(scrollConnection)
        ) {
            // One UI Collapsible Studio Header + iOS View/Settings Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 22.dp, end = 20.dp, top = headerTopPad, bottom = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (selectedTab == StudioTab.CALLS && settings.unifiedView) "Phone" else selectedTab.label,
                        color = StudioColors.TextPrimary,
                        fontSize = if (isCompactHeader) 24.sp else 34.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.7).sp
                    )
                    AnimatedVisibility(visible = !isCompactHeader) {
                        Text(
                            text = if (isDefaultDialer) "Aura Studio • Default Dialer Active" else "Tap Tune to set as Default Dialer",
                            color = if (isDefaultDialer) StudioColors.AppleGreen else StudioColors.TextMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    // Toggle Unified View (iOS 26/27) vs Classic
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .liquidGlass(CircleShape)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                AuraPreferences.update(context) { it.copy(unifiedView = !it.unifiedView) }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.Layers,
                            "Toggle Unified View",
                            tint = if (settings.unifiedView) StudioColors.OneUiBlue else StudioColors.TextSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Studio Settings (Liquid Glass Slider + Shizuku + Auto-Record)
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .liquidGlass(CircleShape)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showStudioSettings = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Tune, "Studio Settings", tint = StudioColors.TextPrimary, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // Liquid Glass Search Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .liquidGlass(RoundedCornerShape(22.dp))
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Search, null, tint = StudioColors.TextMuted, modifier = Modifier.size(19.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text("Search contacts, recents, notes...", color = StudioColors.TextMuted, fontSize = 15.sp)
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(color = StudioColors.TextPrimary, fontSize = 15.sp),
                        cursorBrush = SolidColor(StudioColors.OneUiBlue),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        Icons.Rounded.Close,
                        "Clear",
                        tint = StudioColors.TextSecondary,
                        modifier = Modifier.size(18.dp).clickable { searchQuery = "" }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Default Dialer Activation Pill (One-tap Takeover)
            if (!isDefaultDialer && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp)
                        .liquidGlass(RoundedCornerShape(18.dp), accentGlow = StudioColors.OneUiBlue)
                        .clickable { roleLauncher.launch(roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)) }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Shield, null, tint = StudioColors.OneUiBlue, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Switch from Google Phone to Aura", color = StudioColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Text("Activate", color = StudioColors.OneUiBlue, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Tab Body
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = { fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) togetherWith fadeOut() },
                modifier = Modifier.weight(1f),
                label = "studioTabs"
            ) { tab ->
                when (tab) {
                    StudioTab.CALLS -> {
                        val filteredLogs = remember(callLogs, activeFilter, searchQuery, recordingByNumber) {
                            callLogs.filter { entry ->
                                val matchesFilter = when (activeFilter) {
                                    CallFilter.ALL -> true
                                    CallFilter.MISSED -> entry.type == CallLog.Calls.MISSED_TYPE || entry.type == CallLog.Calls.REJECTED_TYPE
                                    CallFilter.UNKNOWN -> entry.name == null
                                    CallFilter.RECORDED -> recordingByNumber.containsKey(entry.normalized.takeLast(10))
                                }
                                val q = searchQuery.trim().lowercase()
                                val matchesQuery = q.isEmpty() ||
                                    (entry.name?.lowercase()?.contains(q) == true) ||
                                    entry.number.contains(q)
                                matchesFilter && matchesQuery
                            }
                        }

                        LazyColumn(
                            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 128.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // iOS 26/27 Unified View: Pinned Favorite Posters at Top
                            if (settings.unifiedView && starredContacts.isNotEmpty() && searchQuery.isBlank()) {
                                item(key = "unified_favorites") {
                                    Column(modifier = Modifier.padding(bottom = 6.dp)) {
                                        Text(
                                            text = "FAVORITES",
                                            color = StudioColors.TextMuted,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.2.sp,
                                            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                                        )
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            items(starredContacts, key = { it.id 
