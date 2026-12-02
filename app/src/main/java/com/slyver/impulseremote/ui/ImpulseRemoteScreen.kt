package com.slyver.impulseremote.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.slyver.impulseremote.model.*
import com.slyver.impulseremote.network.ImpulseClient
import com.slyver.impulseremote.ui.theme.*
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImpulseRemoteScreen(
    state: ImpulseUiState,
    client: ImpulseClient,
    onScanQr: () -> Unit
) {
    val view = LocalView.current
    val accent = MaterialTheme.colorScheme.primary

    var showLibrarySheet by remember { mutableStateOf(false) }
    var showConnectSheet by remember { mutableStateOf(false) }
    var showCollectDialog by remember { mutableStateOf(false) }
    var searchQuery by remember(state.trainer?.game) { mutableStateOf("") }

    fun hapticClick() {
        if (state.hapticsEnabled) {
            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
        }
    }

    Scaffold(
        containerColor = ImpulseBg,
        topBar = {
            ImpulseTopBar(
                state = state,
                accent = accent,
                onOpenLibrary = { hapticClick(); showLibrarySheet = true },
                onToggleAwake = {
                    hapticClick()
                    client.setKeepScreenAwake(!state.keepScreenAwake)
                },
                onOpenConnection = { hapticClick(); showConnectSheet = true }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            accent.copy(alpha = 0.06f),
                            ImpulseBg,
                            ImpulseBg
                        )
                    )
                )
        ) {
            when {
                state.linkStatus == LinkStatus.REFUSED || (!state.isOnline && state.hello == null) -> {
                    DisconnectedPlaceholder(
                        state = state,
                        accent = accent,
                        onScanQr = { hapticClick(); onScanQr() },
                        onOpenConnection = { hapticClick(); showConnectSheet = true },
                        onRetry = { hapticClick(); client.connect() }
                    )
                }

                state.activeGame == null || state.trainer == null -> {
                    PickGamePlaceholder(
                        accent = accent,
                        gamesCount = state.games.size,
                        onOpenLibrary = { hapticClick(); showLibrarySheet = true }
                    )
                }

                else -> {
                    val activeGame = state.activeGame!!
                    val trainer = state.trainer!!
                    TrainerContent(
                        game = activeGame,
                        trainerPayload = trainer,
                        values = state.activeValues,
                        run = state.run,
                        online = state.isOnline,
                        live = state.isTrainerLive,
                        accent = accent,
                        searchQuery = searchQuery,
                        onSearchChange = { searchQuery = it },
                        artUrl = client.artUrl(activeGame.game),
                        onToggleFavorite = { hapticClick(); client.toggleFavorite(activeGame.game) },
                        onStartStop = {
                            hapticClick()
                            val running = state.run?.game == activeGame.game &&
                                (state.run.state == "live" || state.run.state == "starting")
                            if (running) client.stopGame(activeGame.game)
                            else client.startGame(activeGame.game)
                        },
                        onResetAll = { hapticClick(); client.resetSheet() },
                        onApplyCollection = { idx -> hapticClick(); client.applyCollection(idx) },
                        onForgetCollection = { idx -> hapticClick(); client.forgetCollection(idx) },
                        onOpenCollectDialog = { hapticClick(); showCollectDialog = true },
                        onTogglePin = { idx -> hapticClick(); client.togglePin(idx) },
                        onSetValue = { idx, v -> hapticClick(); client.setCheatValue(idx, v) },
                        onPress = { idx -> hapticClick(); client.pressCheat(idx) }
                    )
                }
            }

            // Floating Impulse toast notes
            if (state.notes.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    state.notes.forEach { note ->
                        Surface(
                            color = ImpulseSurfaceHigh.copy(alpha = 0.96f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                            shadowElevation = 8.dp
                        ) {
                            Text(
                                text = note.text,
                                color = ImpulseText,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLibrarySheet) {
        LibraryBottomSheet(
            state = state,
            client = client,
            accent = accent,
            onHaptic = { hapticClick() },
            onDismiss = { showLibrarySheet = false }
        )
    }

    if (showConnectSheet) {
        ConnectionBottomSheet(
            state = state,
            client = client,
            accent = accent,
            onScanQr = {
                showConnectSheet = false
                onScanQr()
            },
            onHaptic = { hapticClick() },
            onDismiss = { showConnectSheet = false }
        )
    }

    if (showCollectDialog) {
        SaveCollectionDialog(
            accent = accent,
            onDismiss = { showCollectDialog = false },
            onSave = { name ->
                hapticClick()
                client.saveCollection(name)
                showCollectDialog = false
            }
        )
    }
}

@Composable
private fun ImpulseTopBar(
    state: ImpulseUiState,
    accent: Color,
    onOpenLibrary: () -> Unit,
    onToggleAwake: () -> Unit,
    onOpenConnection: () -> Unit
) {
    Surface(
        color = ImpulseSurface.copy(alpha = 0.95f),
        tonalElevation = 0.dp
    ) {
        Column(modifier = Modifier.statusBarsPadding()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalIconButton(
                    onClick = onOpenLibrary,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = ImpulseSurfaceHigh,
                        contentColor = ImpulseText
                    )
                ) {
                    Icon(Icons.Rounded.SportsEsports, contentDescription = "Library")
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onOpenLibrary() }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val dotColor = when {
                            state.isTrainerLive -> accent
                            state.isOnline -> Color(0xFF4CE0A8)
                            state.linkStatus == LinkStatus.CONNECTING -> Color(0xFFFFC857)
                            else -> ImpulseDanger
                        }
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dotColor)
                        )
                        Text(
                            text = when {
                                state.isTrainerLive -> "IMPULSE · LIVE"
                                state.isOnline -> "IMPULSE · ONLINE"
                                state.linkStatus == LinkStatus.CONNECTING -> "IMPULSE · LINKING"
                                else -> "IMPULSE · OFFLINE"
                            },
                            color = ImpulseTextDim,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                    }
                    Text(
                        text = state.activeGame?.name ?: "No Game Selected",
                        color = ImpulseText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(onClick = onToggleAwake) {
                    Icon(
                        imageVector = if (state.keepScreenAwake) Icons.Rounded.Lightbulb else Icons.Rounded.LightbulbCircle,
                        contentDescription = "Keep Screen Awake",
                        tint = if (state.keepScreenAwake) accent else ImpulseTextDim
                    )
                }

                FilledTonalIconButton(
                    onClick = onOpenConnection,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (state.isOnline) accent.copy(alpha = 0.16f) else ImpulseSurfaceHigh,
                        contentColor = if (state.isOnline) accent else ImpulseText
                    )
                ) {
                    Icon(Icons.Rounded.QrCodeScanner, contentDescription = "Connection & Pairing")
                }
            }
            HorizontalDivider(color = ImpulseBorder, thickness = 1.dp)
        }
    }
}

@Composable
private fun DisconnectedPlaceholder(
    state: ImpulseUiState,
    accent: Color,
    onScanQr: () -> Unit,
    onOpenConnection: () -> Unit,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = accent.copy(alpha = 0.10f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
            modifier = Modifier.size(76.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (state.linkStatus == LinkStatus.CONNECTING) {
                        Icons.Rounded.Sync
                    } else {
                        Icons.Rounded.WifiOff
                    },
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(36.dp)
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        Text(
            text = when (state.linkStatus) {
                LinkStatus.REFUSED -> "Pair With Impulse"
                LinkStatus.CONNECTING -> "Connecting to PC..."
                else -> "Impulse Offline"
            },
            color = ImpulseText,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(8.dp))

        Text(
            text = buildString {
                append("Open Impulse on your PC, click the phone icon in the title bar, enable Phone access, and scan the QR code.")
                if (state.host.isNotBlank()) {
                    append("\n\nCurrent host: ${state.host}")
                }
            },
            color = ImpulseTextDim,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
            lineHeight = 20.sp
        )

        Spacer(Modifier.height(26.dp))

        Button(
            onClick = onScanQr,
            colors = ButtonDefaults.buttonColors(
                containerColor = accent,
                contentColor = ImpulseBg
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null)
            Spacer(Modifier.width(10.dp))
            Text("Scan Impulse QR Code", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }

        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onRetry,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ImpulseBorder),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, tint = ImpulseText)
                Spacer(Modifier.width(6.dp))
                Text("Retry", color = ImpulseText)
            }
            OutlinedButton(
                onClick = onOpenConnection,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, ImpulseBorder),
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
            ) {
                Icon(Icons.Rounded.SettingsEthernet, contentDescription = null, tint = ImpulseText)
                Spacer(Modifier.width(6.dp))
                Text("Host / LAN", color = ImpulseText)
            }
        }
    }
}

@Composable
private fun PickGamePlaceholder(
    accent: Color,
    gamesCount: Int,
    onOpenLibrary: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Rounded.SportsEsports,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(56.dp)
        )
        Spacer(Modifier.height(14.dp))
        Text("Select a Game", color = ImpulseText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(
            "Connected to Impulse ($gamesCount games in library). Pick a game to open its trainer.",
            color = ImpulseTextDim,
            fontSize = 14.sp,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(22.dp))
        Button(
            onClick = onOpenLibrary,
            colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ImpulseBg),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.height(48.dp)
        ) {
            Text("Open Game Library", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun TrainerContent(
    game: ImpulseGame,
    trainerPayload: TrainerPayload,
    values: List<Double?>?,
    run: RunState?,
    online: Boolean,
    live: Boolean,
    accent: Color,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    artUrl: String,
    onToggleFavorite: () -> Unit,
    onStartStop: () -> Unit,
    onResetAll: () -> Unit,
    onApplyCollection: (Int) -> Unit,
    onForgetCollection: (Int) -> Unit,
    onOpenCollectDialog: () -> Unit,
    onTogglePin: (Int) -> Unit,
    onSetValue: (Int, Double) -> Unit,
    onPress: (Int) -> Unit
) {
    val body = trainerPayload.trainer
    val query = searchQuery.trim().lowercase()

    val filteredSections = remember(body, query) {
        body.sections.mapNotNull { sec ->
            val matched = sec.cheats.filter { idx ->
                val row = body.cheats.getOrNull(idx) ?: return@filter false
                query.isEmpty() || row.name.lowercase().contains(query)
            }
            if (matched.isNotEmpty()) sec to matched else null
        }
    }

    val expandedMap = remember(trainerPayload.game) { mutableStateMapOf<String, Boolean>() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 84.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1. Game Hero Card
        item(key = "hero_${game.game}") {
            GameHeroCard(
                game = game,
                run = run,
                online = online,
                accent = accent,
                artUrl = artUrl,
                onToggleFavorite = onToggleFavorite,
                onStartStop = onStartStop
            )
        }

        // 2. Collections & Reset Bar
        if (body.state == "ready") {
            item(key = "collections") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = onResetAll,
                        enabled = online,
                        label = { Text("Reset All", fontWeight = FontWeight.SemiBold) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = ImpulseDanger.copy(alpha = 0.14f),
                            labelColor = ImpulseDanger,
                            leadingIconContentColor = ImpulseDanger
                        ),
                        border = BorderStroke(1.dp, ImpulseDanger.copy(alpha = 0.35f))
                    )

                    body.collections.forEachIndexed { idx, col ->
                        Surface(
                            color = ImpulseSurfaceHigh,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, ImpulseBorder)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Row(
                                    modifier = Modifier
                                        .clickable(enabled = live) { onApplyCollection(idx) }
                                        .padding(start = 10.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.AutoAwesome,
                                        contentDescription = null,
                                        tint = if (live) accent else ImpulseTextDim,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = col.name,
                                        color = if (live) ImpulseText else ImpulseTextDim,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                                IconButton(
                                    onClick = { onForgetCollection(idx) },
                                    enabled = online,
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Delete preset",
                                        tint = ImpulseTextDim,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }

                    AssistChip(
                        onClick = onOpenCollectDialog,
                        enabled = online,
                        label = { Text("Save Preset") },
                        leadingIcon = {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = ImpulseSurfaceHigh,
                            labelColor = ImpulseText,
                            leadingIconContentColor = accent
                        ),
                        border = BorderStroke(1.dp, ImpulseBorder)
                    )
                }
            }

            // 3. Search Bar
            item(key = "search") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search ${body.cheats.size} mods...", color = ImpulseTextDim) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = ImpulseTextDim) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear", tint = ImpulseTextDim)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        unfocusedBorderColor = ImpulseBorder,
                        focusedContainerColor = ImpulseSurface,
                        unfocusedContainerColor = ImpulseSurface,
                        focusedTextColor = ImpulseText,
                        unfocusedTextColor = ImpulseText
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (online && !live) {
                item(key = "not_live_hint") {
                    Surface(
                        color = accent.copy(alpha = 0.08f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Info, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                            Text(
                                "Start the game & trainer above to activate mods.",
                                color = ImpulseText,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }

            // 4. Sections & Cheats
            filteredSections.forEachIndexed { secIndex, (section, cheatIndices) ->
                val secKey = "${section.pinned}:${section.name}"
                val isExpanded = if (query.isNotEmpty()) {
                    true
                } else {
                    expandedMap.getOrPut(secKey) { section.pinned || secIndex < 2 }
                }

                val toggleCount = cheatIndices.count { body.cheats.getOrNull(it)?.control?.kind == "toggle" }
                val activeCount = cheatIndices.count { idx ->
                    body.cheats.getOrNull(idx)?.control?.kind == "toggle" && (values?.getOrNull(idx) ?: 0.0) != 0.0
                }

                item(key = "sec_$secKey") {
                    Surface(
                        color = ImpulseSurface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            1.dp,
                            if (activeCount > 0) accent.copy(alpha = 0.35f) else ImpulseBorder
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            // Section Header
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { expandedMap[secKey] = !isExpanded }
                                    .padding(horizontal = 14.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    color = accent.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(9.dp),
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (section.pinned) Icons.Rounded.PushPin else Icons.Rounded.AutoAwesome,
                                            contentDescription = null,
                                            tint = accent,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = section.name,
                                        color = ImpulseText,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (toggleCount > 0) {
                                            "${cheatIndices.size} mods · $activeCount/$toggleCount active"
                                        } else {
                                            "${cheatIndices.size} mods"
                                        },
                                        color = ImpulseTextDim,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                if (activeCount > 0) {
                                    Surface(
                                        color = accent,
                                        shape = CircleShape
                                    ) {
                                        Text(
                                            text = activeCount.toString(),
                                            color = ImpulseBg,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = ImpulseTextDim
                                )
                            }

                            AnimatedVisibility(
                                visible = isExpanded,
                                enter = expandVertically() + fadeIn(),
                                exit = shrinkVertically() + fadeOut()
                            ) {
                                Column {
                                    cheatIndices.forEach { cheatIdx ->
                                        val row = body.cheats[cheatIdx]
                                        HorizontalDivider(color = ImpulseBorder.copy(alpha = 0.7f))
                                        CheatControlRow(
                                            row = row,
                                            value = values?.getOrNull(cheatIdx),
                                            enabled = live,
                                            accent = accent,
                                            onTogglePin = { onTogglePin(cheatIdx) },
                                            onSetValue = { v -> onSetValue(cheatIdx, v) },
                                            onPress = { onPress(cheatIdx) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            item(key = "trainer_state") {
                Surface(
                    color = ImpulseSurface,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, ImpulseBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        val title = when (body.state) {
                            "pending" -> "Loading Trainer..."
                            "failed" -> "Trainer Failed to Load"
                            else -> "No Trainer Available"
                        }
                        Text(title, color = ImpulseText, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        if (!body.why.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(body.why, color = ImpulseTextDim, fontSize = 13.sp, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GameHeroCard(
    game: ImpulseGame,
    run: RunState?,
    online: Boolean,
    accent: Color,
    artUrl: String,
    onToggleFavorite: () -> Unit,
    onStartStop: () -> Unit
) {
    val isThisGameRun = run?.game == game.game
    val isRunning = isThisGameRun && (run?.state == "live" || run?.state == "starting")
    var nowSec by remember { mutableLongStateOf(System.currentTimeMillis() / 1000L) }

    LaunchedEffect(isRunning, run?.since) {
        while (isRunning) {
            nowSec = System.currentTimeMillis() / 1000L
            delay(1000)
        }
    }

    val elapsedText = if (isRunning && run?.since != null) {
        val sec = (nowSec - run.since).coerceAtLeast(0)
        val h = sec / 3600
        val m = (sec % 3600) / 60
        val s = sec % 60
        if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
    } else null

    Surface(
        color = ImpulseSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, if (isRunning) accent.copy(alpha = 0.45f) else ImpulseBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(62.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.14f))
                    .border(1.dp, ImpulseBorder, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (game.art) {
                    AsyncImage(
                        model = artUrl,
                        contentDescription = game.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(
                        text = game.name.take(2).uppercase(),
                        color = accent,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = game.name,
                    color = ImpulseText,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                val statusText = when {
                    isThisGameRun && run?.state == "live" ->
                        if (elapsedText != null) "Trainer Live · $elapsedText" else "Trainer Live"
                    isThisGameRun && run?.state == "starting" -> "Starting..."
                    isThisGameRun && run?.state == "stopping" -> "Stopping..."
                    isThisGameRun && run?.state == "failed" -> "Launch Failed"
                    else -> "Trainer Idle"
                }
                Text(
                    text = statusText,
                    color = if (isRunning) accent else ImpulseTextDim,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = if (game.favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                        contentDescription = "Favorite",
                        tint = if (game.favorite) accent else ImpulseTextDim
                    )
                }

                Button(
                    onClick = onStartStop,
                    enabled = online && (isRunning || game.startable),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isRunning) ImpulseDanger else accent,
                        contentColor = if (isRunning) Color.White else ImpulseBg
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Icon(
                        imageVector = if (isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (isRunning) "Stop" else "Play",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun CheatControlRow(
    row: CheatRow,
    value: Double?,
    enabled: Boolean,
    accent: Color,
    onTogglePin: () -> Unit,
    onSetValue: (Double) -> Unit,
    onPress: () -> Unit
) {
    val ctrl = row.control

    when (ctrl.kind) {
        "toggle" -> {
            val isOn = (value ?: 0.0) != 0.0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled) { onSetValue(if (isOn) 0.0 else 1.0) }
                    .background(if (isOn && enabled) accent.copy(alpha = 0.07f) else Color.Transparent)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = row.name,
                    color = if (isOn && enabled) accent else ImpulseText,
                    fontSize = 14.sp,
                    fontWeight = if (isOn) FontWeight.Bold else FontWeight.Medium,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onTogglePin, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = "Pin",
                        tint = if (row.pinned) accent else ImpulseTextDim.copy(alpha = 0.45f),
                        modifier = Modifier.size(17.dp)
                    )
                }
                Switch(
                    checked = isOn,
                    onCheckedChange = { checked -> onSetValue(if (checked) 1.0 else 0.0) },
                    enabled = enabled,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = ImpulseBg,
                        checkedTrackColor = accent,
                        uncheckedThumbColor = ImpulseTextDim,
                        uncheckedTrackColor = ImpulseSurfaceHigh,
                        uncheckedBorderColor = ImpulseBorder
                    )
                )
            }
        }

        else -> {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = row.name,
                        color = ImpulseText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = onTogglePin, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.PushPin,
                            contentDescription = "Pin",
                            tint = if (row.pinned) accent else ImpulseTextDim.copy(alpha = 0.45f),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                }

                when (ctrl.kind) {
                    "button" -> {
                        Button(
                            onClick = onPress,
                            enabled = enabled,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = ImpulseBg
                            ),
                            shape = RoundedCornerShape(11.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                        ) {
                            Icon(Icons.Rounded.Bolt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Trigger", fontWeight = FontWeight.Bold)
                        }
                    }

                    "slider" -> {
                        val minV = ctrl.min ?: 0.0
                        val maxV = ctrl.max ?: 100.0
                        val stepV = if (ctrl.step > 0) ctrl.step else 1.0
                        var localVal by remember(value) { mutableDoubleStateOf(value ?: minV) }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalIconButton(
                                onClick = {
                                    val next = snapAndClamp(localVal - stepV, minV, maxV, stepV)
                                    localVal = next
                                    onSetValue(next)
                                },
                                enabled = enabled,
                                modifier = Modifier.size(36.dp),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = ImpulseSurfaceHigh,
                                    contentColor = ImpulseText
                                )
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Decrease", modifier = Modifier.size(18.dp))
                            }

                            Slider(
                                value = localVal.toFloat().coerceIn(minV.toFloat(), maxV.toFloat()),
                                onValueChange = { f ->
                                    localVal = snapAndClamp(f.toDouble(), minV, maxV, stepV)
                                },
                                onValueChangeFinished = {
                                    onSetValue(localVal)
                                },
                                valueRange = minV.toFloat()..maxV.toFloat(),
                                enabled = enabled,
                                colors = SliderDefaults.colors(
                                    thumbColor = accent,
                                    activeTrackColor = accent,
                                    inactiveTrackColor = ImpulseSurfaceHigh
                                ),
                                modifier = Modifier.weight(1f)
                            )

                            FilledTonalIconButton(
                                onClick = {
                                    val next = snapAndClamp(localVal + stepV, minV, maxV, stepV)
                                    localVal = next
                                    onSetValue(next)
                                },
                                enabled = enabled,
                                modifier = Modifier.size(36.dp),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = ImpulseSurfaceHigh,
                                    contentColor = ImpulseText
                                )
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Increase", modifier = Modifier.size(18.dp))
                            }

                            Surface(
                                color = ImpulseSurfaceHigh,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, ImpulseBorder)
                            ) {
                                Text(
                                    text = formatNumber(localVal),
                                    color = accent,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }

                    "number" -> {
                        val stepV = if (ctrl.step > 0) ctrl.step else 1.0
                        var draftText by remember(value) { mutableStateOf(formatNumber(value ?: 0.0)) }
                        var dirty by remember(value) { mutableStateOf(false) }

                        fun currentNum(): Double = draftText.toDoubleOrNull() ?: (value ?: 0.0)
                        fun clampNum(x: Double): Double {
                            var r = x
                            ctrl.min?.let { if (r < it) r = it }
                            ctrl.max?.let { if (r > it) r = it }
                            return r
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilledTonalIconButton(
                                onClick = {
                                    val next = clampNum(currentNum() - stepV)
                                    draftText = formatNumber(next)
                                    if (ctrl.apply) dirty = true else onSetValue(next)
                                },
                                enabled = enabled,
                                modifier = Modifier.size(42.dp),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = ImpulseSurfaceHigh,
                                    contentColor = ImpulseText
                                )
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Decrease")
                            }

                            OutlinedTextField(
                                value = draftText,
                                onValueChange = { s ->
                                    draftText = s
                                    dirty = true
                                },
                                enabled = enabled,
                                singleLine = true,
                                textStyle = LocalTextStyle.current.copy(
                                    textAlign = TextAlign.Center,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    color = ImpulseText
                                ),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        val next = clampNum(currentNum())
                                        draftText = formatNumber(next)
                                        dirty = false
                                        onSetValue(next)
                                    }
                                ),
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = accent,
                                    unfocusedBorderColor = ImpulseBorder,
                                    focusedContainerColor = ImpulseSurfaceHigh,
                                    unfocusedContainerColor = ImpulseSurfaceHigh
                                ),
                                modifier = Modifier.weight(1f)
                            )

                            FilledTonalIconButton(
                                onClick = {
                                    val next = clampNum(currentNum() + stepV)
                                    draftText = formatNumber(next)
                                    if (ctrl.apply) dirty = true else onSetValue(next)
                                },
                                enabled = enabled,
                                modifier = Modifier.size(42.dp),
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = ImpulseSurfaceHigh,
                                    contentColor = ImpulseText
                                )
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Increase")
                            }
                        }

                        if (ctrl.apply || dirty) {
                            Button(
                                onClick = {
                                    val next = clampNum(currentNum())
                                    draftText = formatNumber(next)
                                    dirty = false
                                    onSetValue(next)
                                },
                                enabled = enabled && draftText.toDoubleOrNull() != null,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = accent,
                                    contentColor = ImpulseBg
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(38.dp)
                            ) {
                                Text("Apply", fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    "selection" -> {
                        if (ctrl.options.isEmpty()) {
                            Text("No options", color = ImpulseTextDim, fontSize = 12.sp)
                        } else {
                            var menuExpanded by remember { mutableStateOf(false) }
                            val selectedIdx = (value?.roundToInt() ?: 0).coerceIn(0, ctrl.options.lastIndex)

                            Box {
                                OutlinedButton(
                                    onClick = { menuExpanded = true },
                                    enabled = enabled,
                                    shape = RoundedCornerShape(11.dp),
                                    border = BorderStroke(1.dp, ImpulseBorder),
                                    colors = ButtonDefaults.outlinedButtonColors(
                                        containerColor = ImpulseSurfaceHigh,
                                        contentColor = ImpulseText
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(42.dp)
                                ) {
                                    Text(
                                        text = ctrl.options[selectedIdx],
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(Icons.Rounded.ArrowDropDown, contentDescription = null)
                                }

                                DropdownMenu(
                                    expanded = menuExpanded,
                                    onDismissRequest = { menuExpanded = false },
                                    containerColor = ImpulseSurfaceHigh
                                ) {
                                    ctrl.options.forEachIndexed { idx, opt ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = opt,
                                                    color = if (idx == selectedIdx) accent else ImpulseText,
                                                    fontWeight = if (idx == selectedIdx) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            onClick = {
                                                menuExpanded = false
                                                onSetValue(idx.toDouble())
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryBottomSheet(
    state: ImpulseUiState,
    client: ImpulseClient,
    accent: Color,
    onHaptic: () -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val q = query.trim().lowercase()
    val filtered = remember(state.games, q) {
        state.games.filter { q.isEmpty() || it.name.lowercase().contains(q) }
    }
    val favorites = filtered.filter { it.favorite }
    val others = filtered.filterNot { it.favorite }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ImpulseSurface,
        contentColor = ImpulseText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .navigationBarsPadding()
        ) {
            Text(
                text = "Game Library (${state.games.size})",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = ImpulseText
            )
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search games...", color = ImpulseTextDim) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = ImpulseTextDim) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    unfocusedBorderColor = ImpulseBorder,
                    focusedContainerColor = ImpulseSurfaceHigh,
                    unfocusedContainerColor = ImpulseSurfaceHigh,
                    focusedTextColor = ImpulseText,
                    unfocusedTextColor = ImpulseText
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 20.dp)
            ) {
                if (favorites.isNotEmpty()) {
                    item {
                        Text(
                            "FAVORITES",
                            color = accent,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(favorites, key = { "fav_${it.game}" }) { g ->
                        LibraryGameRow(g, state, client, accent, onHaptic, onDismiss)
                    }
                }
                if (others.isNotEmpty()) {
                    item {
                        Text(
                            "ALL GAMES",
                            color = ImpulseTextDim,
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    items(others, key = { "all_${it.game}" }) { g ->
                        LibraryGameRow(g, state, client, accent, onHaptic, onDismiss)
                    }
                }
            }
        }
    }
}

@Composable
private fun LibraryGameRow(
    game: ImpulseGame,
    state: ImpulseUiState,
    client: ImpulseClient,
    accent: Color,
    onHaptic: () -> Unit,
    onDismiss: () -> Unit
) {
    val isRunning = state.run?.game == game.game && (state.run.state == "live" || state.run.state == "starting")
    Surface(
        color = if (isRunning) accent.copy(alpha = 0.10f) else ImpulseSurfaceHigh,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, if (isRunning) accent.copy(alpha = 0.4f) else ImpulseBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                onHaptic()
                client.openGame(game.game)
                onDismiss()
            }
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(accent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                if (game.art) {
                    AsyncImage(
                        model = client.artUrl(game.game),
                        contentDescription = game.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Text(game.name.take(2).uppercase(), color = accent, fontWeight = FontWeight.Bold)
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    game.name,
                    color = ImpulseText,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (isRunning) {
                    Text("RUNNING", color = accent, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                } else if (game.open) {
                    Text("OPEN", color = ImpulseTextDim, fontSize = 10.sp, fontFamily = FontFamily.Monospace)
                }
            }

            IconButton(
                onClick = { onHaptic(); client.toggleFavorite(game.game) },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = if (game.favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = "Favorite",
                    tint = if (game.favorite) accent else ImpulseTextDim
                )
            }

            FilledTonalIconButton(
                onClick = {
                    onHaptic()
                    if (isRunning) client.stopGame(game.game) else client.startGame(game.game)
                },
                enabled = state.isOnline && (isRunning || game.startable),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (isRunning) ImpulseDanger else accent,
                    contentColor = if (isRunning) Color.White else ImpulseBg
                ),
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = if (isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = if (isRunning) "Stop" else "Start",
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConnectionBottomSheet(
    state: ImpulseUiState,
    client: ImpulseClient,
    accent: Color,
    onScanQr: () -> Unit,
    onHaptic: () -> Unit,
    onDismiss: () -> Unit
) {
    var hostInput by remember(state.host) { mutableStateOf(state.host) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = ImpulseSurface,
        contentColor = ImpulseText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 4.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Impulse Connection & Settings", fontSize = 18.sp, fontWeight = FontWeight.Bold)

            Surface(
                color = ImpulseSurfaceHigh,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, ImpulseBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = state.statusDetail,
                    color = if (state.isOnline) accent else ImpulseTextDim,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(12.dp)
                )
            }

            Button(
                onClick = { onHaptic(); onScanQr() },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ImpulseBg),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Icon(Icons.Rounded.QrCodeScanner, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Scan Impulse QR Code", fontWeight = FontWeight.Bold)
            }

            OutlinedTextField(
                value = hostInput,
                onValueChange = { hostInput = it },
                label = { Text("PC IP:Port or Pairing URL", color = ImpulseTextDim) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    unfocusedBorderColor = ImpulseBorder,
                    focusedContainerColor = ImpulseSurfaceHigh,
                    unfocusedContainerColor = ImpulseSurfaceHigh,
                    focusedTextColor = ImpulseText,
                    unfocusedTextColor = ImpulseText
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onHaptic(); client.scanLanForImpulse() },
                    enabled = !state.isScanningLan,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, ImpulseBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                ) {
                    Icon(Icons.Rounded.WifiFind, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (state.isScanningLan) "Scanning..." else "Find PC", color = ImpulseText)
                }

                Button(
                    onClick = {
                        onHaptic()
                        if (hostInput.contains("#")) {
                            client.pairFromQrOrUrl(hostInput)
                        } else {
                            client.connect(hostInput)
                        }
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ImpulseSurfaceHigh, contentColor = accent),
                    border = BorderStroke(1.dp, accent.copy(alpha = 0.5f)),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                ) {
                    Text("Connect", fontWeight = FontWeight.Bold)
                }
            }

            if (state.discoveredHosts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("DISCOVERED ON LAN", color = accent, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                    state.discoveredHosts.forEach { found ->
                        Surface(
                            color = ImpulseSurfaceHigh,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onHaptic()
                                    hostInput = found
                                    client.connect(found)
                                    onDismiss()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(found, color = ImpulseText, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                                Text("Tap to connect", color = accent, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = ImpulseBorder)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Keep Screen Awake", color = ImpulseText, fontWeight = FontWeight.SemiBold)
                    Text("Prevent phone sleep while gaming", color = ImpulseTextDim, fontSize = 12.sp)
                }
                Switch(
                    checked = state.keepScreenAwake,
                    onCheckedChange = { onHaptic(); client.setKeepScreenAwake(it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = ImpulseBg, checkedTrackColor = accent)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Haptic Feedback", color = ImpulseText, fontWeight = FontWeight.SemiBold)
                    Text("Vibrate on toggles and triggers", color = ImpulseTextDim, fontSize = 12.sp)
                }
                Switch(
                    checked = state.hapticsEnabled,
                    onCheckedChange = { client.setHapticsEnabled(it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = ImpulseBg, checkedTrackColor = accent)
                )
            }

            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
private fun SaveCollectionDialog(
    accent: Color,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ImpulseSurface,
        titleContentColor = ImpulseText,
        textContentColor = ImpulseTextDim,
        title = { Text("Save Mod Preset", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Saves your currently active mods as a 1-tap collection in Impulse.", fontSize = 13.sp)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = { Text("Preset name", color = ImpulseTextDim) },
                    singleLine = true,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accent,
                        unfocusedBorderColor = ImpulseBorder,
                        focusedTextColor = ImpulseText,
                        unfocusedTextColor = ImpulseText
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name) },
                enabled = name.trim().isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = ImpulseBg)
            ) {
                Text("Save", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = ImpulseTextDim)
            }
        }
    )
}

private fun snapAndClamp(v: Double, min: Double, max: Double, step: Double): Double {
    val clamped = v.coerceIn(min, max)
    if (step <= 0) return clamped
    val steps = ((clamped - min) / step).roundToInt()
    val snapped = min + steps * step
    return snapped.coerceIn(min, max)
}

private fun formatNumber(v: Double): String {
    return if (abs(v - v.roundToInt().toDouble()) < 1e-6) {
        v.roundToInt().toString()
    } else {
        "%.2f".format(v).trimEnd('0').trimEnd('.')
    }
}
