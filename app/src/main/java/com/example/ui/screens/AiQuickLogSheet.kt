package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.Account
import com.example.data.AiOperationType
import com.example.data.AiVoicePlan
import com.example.data.MAX_SAVED_VOICE_RECORDINGS
import com.example.data.MAX_VOICE_DURATION_MS
import com.example.data.PlannedAiOperation
import com.example.data.RecordedVoiceClip
import com.example.data.SavedVoiceRecording
import com.example.data.VoiceRecorderManager
import com.example.data.VoiceRecordingStorage
import com.example.data.formatDateShort
import com.example.data.formatMoney
import com.example.data.formatVoiceRelativeTime
import com.example.data.formatVoiceSize
import com.example.ui.components.FinCircleIconButton
import com.example.ui.theme.FinAmber
import com.example.ui.theme.FinBg
import com.example.ui.theme.FinBorder
import com.example.ui.theme.FinBorderSubtle
import com.example.ui.theme.FinCoralRed
import com.example.ui.theme.FinCoralRedDim
import com.example.ui.theme.FinMintGreen
import com.example.ui.theme.FinMintGreenDim
import com.example.ui.theme.FinOnWhite
import com.example.ui.theme.FinSkyBlue
import com.example.ui.theme.FinSkyBlueDim
import com.example.ui.theme.FinSurface
import com.example.ui.theme.FinSurfaceElevated
import com.example.ui.theme.FinSurfaceMuted
import com.example.ui.theme.FinTextPrimary
import com.example.ui.theme.FinTextSecondary
import com.example.ui.theme.FinTextTertiary
import com.example.ui.theme.FinViolet
import com.example.ui.theme.FinVioletBg
import com.example.ui.theme.FinVioletBorder
import com.example.ui.theme.FinWhite
import com.example.viewmodel.AiParseState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

private enum class VoicePhase {
    IDLE,
    RECORDING,
    PAUSED
}

private const val WAVEFORM_BARS = 28

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiQuickLogSheet(
    aiParseState: AiParseState,
    accounts: List<Account>,
    currencySymbol: String,
    allowFormFill: Boolean = false,
    savedRecordings: List<SavedVoiceRecording> = emptyList(),
    onAnalyze: (RecordedVoiceClip?, String) -> Unit,
    onRetry: () -> Unit,
    onSaveNewVoiceClip: (RecordedVoiceClip) -> Unit = {},
    onDeleteSavedRecording: (SavedVoiceRecording) -> Unit = {},
    onToggleOperation: (String) -> Unit,
    onUpdateOperation: (PlannedAiOperation) -> Unit,
    onSetAllSelected: (Boolean) -> Unit,
    onExecutePlan: (List<PlannedAiOperation>) -> Unit,
    onUseInForm: ((PlannedAiOperation) -> Unit)? = null,
    onOpenAiChat: (() -> Unit)? = null,
    onResetState: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    val recorder = remember(context) { VoiceRecorderManager(context.applicationContext) }
    var voicePhase by remember { mutableStateOf(VoicePhase.IDLE) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var waveform by remember { mutableStateOf(List(WAVEFORM_BARS) { 0.08f }) }
    var pausedDueToBackground by remember { mutableStateOf(false) }
    var sentence by remember { mutableStateOf("") }
    var micError by remember { mutableStateOf<String?>(null) }
    var showOpenSettings by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }
    var isStopping by remember { mutableStateOf(false) }
    var editingOperation by remember { mutableStateOf<PlannedAiOperation?>(null) }
    var playingRecordingId by remember { mutableStateOf<String?>(null) }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopPlayback() {
        runCatching {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        }
        mediaPlayer = null
        playingRecordingId = null
    }

    fun togglePlayRecording(recording: SavedVoiceRecording) {
        if (playingRecordingId == recording.id) {
            stopPlayback()
            return
        }
        stopPlayback()
        runCatching {
            val mp = MediaPlayer().apply {
                setDataSource(recording.filePath)
                setOnCompletionListener {
                    stopPlayback()
                }
                setOnErrorListener { _, _, _ ->
                    stopPlayback()
                    micError = "Could not play this saved voice note."
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = mp
            playingRecordingId = recording.id
            micError = null
        }.onFailure {
            stopPlayback()
            micError = "Could not play this saved voice note. The file may have been removed."
        }
    }

    val latestElapsed by rememberUpdatedState(elapsedMs)
    val latestSentence by rememberUpdatedState(sentence)
    val latestOnAnalyze by rememberUpdatedState(onAnalyze)
    val latestOnSaveNewVoiceClip by rememberUpdatedState(onSaveNewVoiceClip)
    val latestVoicePhase by rememberUpdatedState(voicePhase)

    fun finishAndAnalyzeRecording() {
        if (isStopping || latestVoicePhase == VoicePhase.IDLE) return
        isStopping = true
        val duration = latestElapsed
        voicePhase = VoicePhase.IDLE
        pausedDueToBackground = false
        scope.launch {
            val result = recorder.stopAndReadClip(duration)
            isStopping = false
            waveform = List(WAVEFORM_BARS) { 0.08f }
            elapsedMs = 0L
            result.onSuccess { clip ->
                micError = null
                latestOnSaveNewVoiceClip(clip)
                latestOnAnalyze(clip, latestSentence)
            }.onFailure { err ->
                micError = err.localizedMessage ?: "Could not capture voice recording."
            }
        }
    }

    fun startRecording() {
        stopPlayback()
        micError = null
        showOpenSettings = false
        pausedDueToBackground = false
        if (aiParseState !is AiParseState.Idle) onResetState()
        recorder.onMaxDurationReached = {
            Handler(Looper.getMainLooper()).post {
                finishAndAnalyzeRecording()
            }
        }
        recorder.startRecording()
            .onSuccess {
                elapsedMs = 0L
                waveform = List(WAVEFORM_BARS) { 0.08f }
                voicePhase = VoicePhase.RECORDING
            }
            .onFailure { err ->
                voicePhase = VoicePhase.IDLE
                micError = err.localizedMessage ?: "Could not start recording."
            }
    }

    fun discardRecording() {
        recorder.cancelAndCleanup()
        voicePhase = VoicePhase.IDLE
        elapsedMs = 0L
        pausedDueToBackground = false
        waveform = List(WAVEFORM_BARS) { 0.08f }
        micError = null
    }

    val isLocked = voicePhase != VoicePhase.IDLE || aiParseState is AiParseState.Executing || isStopping

    val sheetState = rememberModalBottomSheetState(
        skipPartiallyExpanded = true,
        confirmValueChange = { target ->
            if (target == SheetValue.Hidden && isLocked) false else true
        }
    )

    // Keep screen awake while actively recording a long voice note.
    DisposableEffect(voicePhase) {
        val prev = view.keepScreenOn
        if (voicePhase == VoicePhase.RECORDING) {
            view.keepScreenOn = true
        }
        onDispose {
            view.keepScreenOn = prev
        }
    }

    // Pause cleanly if the app goes to background mid-recording.
    DisposableEffect(lifecycleOwner, recorder) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE && voicePhase == VoicePhase.RECORDING) {
                if (recorder.pauseRecording()) {
                    voicePhase = VoicePhase.PAUSED
                    pausedDueToBackground = true
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Clean up recorder, playback, and temp files if sheet leaves composition.
    DisposableEffect(recorder) {
        onDispose {
            stopPlayback()
            recorder.onMaxDurationReached = null
            recorder.cancelAndCleanup()
        }
    }

    // Live timer + waveform ticker (runs continuously up to 3:00).
    LaunchedEffect(voicePhase) {
        if (voicePhase != VoicePhase.RECORDING) return@LaunchedEffect
        var lastTick = System.currentTimeMillis()
        while (voicePhase == VoicePhase.RECORDING) {
            delay(100L)
            val now = System.currentTimeMillis()
            val delta = (now - lastTick).coerceIn(0L, 1_000L)
            lastTick = now
            val nextElapsed = (elapsedMs + delta).coerceAtMost(MAX_VOICE_DURATION_MS)
            elapsedMs = nextElapsed

            val amp = recorder.readNormalizedAmplitude().coerceAtLeast(0.06f)
            waveform = (waveform.drop(1) + amp)

            if (nextElapsed >= MAX_VOICE_DURATION_MS) {
                finishAndAnalyzeRecording()
                break
            }
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startRecording()
        } else {
            val activity = context as? Activity
            val permanentlyDenied = activity != null &&
                !ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO)
            showOpenSettings = permanentlyDenied
            micError = if (permanentlyDenied) {
                "Microphone permission is disabled. Enable it in Settings to record up to 3 minutes of voice notes."
            } else {
                "Microphone permission denied. Allow mic access or type your instruction below."
            }
        }
    }

    fun requestMicAndRecord() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startRecording()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    fun attemptClose() {
        when {
            aiParseState is AiParseState.Executing || isStopping -> Unit
            voicePhase != VoicePhase.IDLE -> showDiscardConfirm = true
            else -> onDismiss()
        }
    }

    ModalBottomSheet(
        onDismissRequest = { attemptClose() },
        sheetState = sheetState,
        containerColor = FinSurface,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(FinVioletBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = FinViolet,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Say it or type it",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = FinTextPrimary
                        )
                        Text(
                            text = when {
                                voicePhase == VoicePhase.RECORDING -> "Recording continuously • up to 3:00"
                                voicePhase == VoicePhase.PAUSED -> "Recording paused"
                                aiParseState is AiParseState.PlanReady -> "Review actions before saving"
                                aiParseState is AiParseState.Executing -> "Executing actions..."
                                else -> "Voice up to 3 min • Multiple actions at once"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = FinTextSecondary
                        )
                    }
                }
                FinCircleIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close",
                    onClick = { attemptClose() },
                    modifier = Modifier.testTag("ai_sheet_close_btn")
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            when {
                voicePhase != VoicePhase.IDLE -> {
                    RecordingContent(
                        isPaused = voicePhase == VoicePhase.PAUSED,
                        pausedDueToBackground = pausedDueToBackground,
                        elapsedMs = elapsedMs,
                        waveform = waveform,
                        onDiscard = { showDiscardConfirm = true },
                        onTogglePause = {
                            if (voicePhase == VoicePhase.RECORDING) {
                                if (recorder.pauseRecording()) {
                                    voicePhase = VoicePhase.PAUSED
                                    pausedDueToBackground = false
                                }
                            } else {
                                if (recorder.resumeRecording()) {
                                    voicePhase = VoicePhase.RECORDING
                                    pausedDueToBackground = false
                                }
                            }
                        },
                        onStopAndAnalyze = { finishAndAnalyzeRecording() }
                    )
                }

                aiParseState is AiParseState.Loading -> {
                    AnalyzingContent(
                        statusText = aiParseState.statusText,
                        onCancel = { onResetState() }
                    )
                }

                aiParseState is AiParseState.Executing -> {
                    ExecutingContent(
                        completed = aiParseState.completed,
                        total = aiParseState.total,
                        currentLabel = aiParseState.currentLabel
                    )
                }

                aiParseState is AiParseState.PlanReady -> {
                    PlanReviewContent(
                        plan = aiParseState.plan,
                        currencySymbol = currencySymbol,
                        allowFormFill = allowFormFill,
                        onToggleOperation = onToggleOperation,
                        onEditOperation = { editingOperation = it },
                        onSetAllSelected = onSetAllSelected,
                        onExecute = { onExecutePlan(aiParseState.plan.operations) },
                        onUseInForm = onUseInForm,
                        onOpenAiChat = onOpenAiChat,
                        onStartOver = { onResetState() }
                    )
                }

                else -> {
                    IdleInputContent(
                        sentence = sentence,
                        onSentenceChange = { sentence = it },
                        micError = micError,
                        showOpenSettings = showOpenSettings,
                        aiError = (aiParseState as? AiParseState.Error),
                        savedRecordings = savedRecordings,
                        playingRecordingId = playingRecordingId,
                        onTogglePlayRecording = { togglePlayRecording(it) },
                        onAnalyzeSavedRecording = { rec ->
                            stopPlayback()
                            scope.launch {
                                VoiceRecordingStorage.readAsClip(rec)
                                    .onSuccess { clip ->
                                        micError = null
                                        latestOnAnalyze(clip, latestSentence)
                                    }
                                    .onFailure { err ->
                                        micError = err.localizedMessage ?: "Could not load saved recording."
                                    }
                            }
                        },
                        onDeleteSavedRecording = { rec ->
                            if (playingRecordingId == rec.id) stopPlayback()
                            onDeleteSavedRecording(rec)
                        },
                        onOpenSettings = {
                            val intent = Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null)
                            )
                            runCatching { context.startActivity(intent) }
                        },
                        onStartRecording = { requestMicAndRecord() },
                        onAnalyzeText = {
                            stopPlayback()
                            micError = null
                            onAnalyze(null, sentence)
                        },
                        onRetryAnalysis = onRetry,
                        onResetError = { onResetState() }
                    )
                }
            }
        }
    }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            containerColor = FinSurfaceElevated,
            title = { Text("Discard recording?", color = FinTextPrimary) },
            text = {
                Text(
                    "You have recorded ${formatDurationMmSs(elapsedMs)}. Discard this clip or keep recording?",
                    color = FinTextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDiscardConfirm = false
                        discardRecording()
                    }
                ) {
                    Text("Discard", color = FinCoralRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirm = false }) {
                    Text("Keep recording", color = FinWhite)
                }
            }
        )
    }

    editingOperation?.let { op ->
        EditPlannedOperationDialog(
            operation = op,
            accounts = accounts,
            currencySymbol = currencySymbol,
            onDismiss = { editingOperation = null },
            onSave = { updated ->
                onUpdateOperation(updated)
                editingOperation = null
            }
        )
    }
}

@Composable
private fun IdleInputContent(
    sentence: String,
    onSentenceChange: (String) -> Unit,
    micError: String?,
    showOpenSettings: Boolean,
    aiError: AiParseState.Error?,
    savedRecordings: List<SavedVoiceRecording>,
    playingRecordingId: String?,
    onTogglePlayRecording: (SavedVoiceRecording) -> Unit,
    onAnalyzeSavedRecording: (SavedVoiceRecording) -> Unit,
    onDeleteSavedRecording: (SavedVoiceRecording) -> Unit,
    onOpenSettings: () -> Unit,
    onStartRecording: () -> Unit,
    onAnalyzeText: () -> Unit,
    onRetryAnalysis: () -> Unit,
    onResetError: () -> Unit
) {
    val examples = listOf(
        "Spent 250 on lunch from cash",
        "Got 50000 salary in bank",
        "Create ICICI bank with 15000",
        "Transfer 2000 from SBI to cash"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Error banner from previous AI run
        if (aiError != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = FinCoralRedDim,
                border = BorderStroke(1.dp, FinCoralRed.copy(alpha = 0.4f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = FinCoralRed,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = aiError.message,
                            style = MaterialTheme.typography.bodySmall,
                            color = FinTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (aiError.canRetry) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onRetryAnalysis,
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = FinCoralRed,
                                    contentColor = FinOnWhite
                                ),
                                modifier = Modifier.testTag("ai_retry_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry analysis", fontWeight = FontWeight.Bold)
                            }
                            TextButton(onClick = onResetError) {
                                Text("Dismiss", color = FinTextSecondary)
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        // Prominent voice record card
        Surface(
            onClick = onStartRecording,
            shape = RoundedCornerShape(22.dp),
            color = FinVioletBg,
            border = BorderStroke(1.dp, FinVioletBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_mic_btn")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(58.dp)
                        .clip(CircleShape)
                        .background(FinViolet),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = "Start voice recording",
                        tint = FinOnWhite,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Tap to start speaking",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = FinTextPrimary
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "Stays on for up to 3:00 until you tap Stop. Log multiple entries, accounts, EMIs, or bills in one go.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FinTextSecondary
                    )
                }
            }
        }

        if (!micError.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = FinCoralRedDim,
                border = BorderStroke(1.dp, FinCoralRed.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = micError,
                        style = MaterialTheme.typography.bodySmall,
                        color = FinCoralRed
                    )
                    if (showOpenSettings) {
                        Spacer(modifier = Modifier.height(8.dp))
                        TextButton(onClick = onOpenSettings) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = null,
                                tint = FinWhite,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Open app settings", color = FinWhite, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HorizontalDivider(modifier = Modifier.weight(1f), color = FinBorderSubtle)
            Text(
                text = "  OR TYPE IT  ",
                style = MaterialTheme.typography.labelSmall,
                color = FinTextTertiary
            )
            HorizontalDivider(modifier = Modifier.weight(1f), color = FinBorderSubtle)
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = sentence,
            onValueChange = { if (it.length <= 1_500) onSentenceChange(it) },
            placeholder = {
                Text(
                    "Type one or more instructions, e.g. \"Spent 120 on milk, got 500 cashback in Paytm Wallet\"",
                    color = FinTextTertiary
                )
            },
            minLines = 3,
            maxLines = 5,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = FinViolet,
                unfocusedBorderColor = FinBorder,
                focusedTextColor = FinTextPrimary,
                unfocusedTextColor = FinTextPrimary,
                focusedContainerColor = FinBg,
                unfocusedContainerColor = FinBg
            ),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_sentence_input")
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            examples.forEach { example ->
                Surface(
                    onClick = { onSentenceChange(example) },
                    shape = RoundedCornerShape(18.dp),
                    color = FinSurfaceElevated,
                    border = BorderStroke(1.dp, FinBorderSubtle)
                ) {
                    Text(
                        text = example,
                        style = MaterialTheme.typography.labelSmall,
                        color = FinTextSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = onAnalyzeText,
            enabled = sentence.isNotBlank(),
            shape = RoundedCornerShape(26.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = FinWhite,
                contentColor = FinOnWhite
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("ai_parse_btn")
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text("Analyze with AI", fontWeight = FontWeight.Bold)
        }

        if (savedRecordings.isNotEmpty()) {
            Spacer(modifier = Modifier.height(18.dp))
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = FinBg,
                border = BorderStroke(1.dp, FinBorderSubtle),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("saved_voice_notes_card")
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.History,
                                contentDescription = null,
                                tint = FinViolet,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Recent voice notes",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = FinTextPrimary
                            )
                        }
                        Text(
                            text = "${savedRecordings.size}/$MAX_SAVED_VOICE_RECORDINGS saved",
                            style = MaterialTheme.typography.labelSmall,
                            color = FinTextSecondary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    savedRecordings.forEachIndexed { idx, rec ->
                        val isPlaying = playingRecordingId == rec.id
                        if (idx > 0) {
                            HorizontalDivider(
                                color = FinBorderSubtle,
                                thickness = 0.75.dp,
                                modifier = Modifier.padding(vertical = 6.dp)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { onTogglePlayRecording(rec) },
                                modifier = Modifier.testTag("saved_voice_play_${rec.id}")
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(if (isPlaying) FinViolet else FinVioletBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isPlaying) "Stop playback" else "Play recording",
                                        tint = if (isPlaying) FinOnWhite else FinViolet,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rec.label.ifBlank { "Voice note • ${formatDurationMmSs(rec.durationMs)}" },
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = FinTextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${formatDurationMmSs(rec.durationMs)} • ${formatVoiceSize(rec.sizeBytes)} • ${formatVoiceRelativeTime(rec.createdAtMs)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = FinTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = { onAnalyzeSavedRecording(rec) },
                                modifier = Modifier.testTag("saved_voice_use_${rec.id}")
                            ) {
                                Text(
                                    text = "Analyze",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = FinSkyBlue
                                )
                            }
                            IconButton(
                                onClick = { onDeleteSavedRecording(rec) },
                                modifier = Modifier.testTag("saved_voice_delete_${rec.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete recording",
                                    tint = FinTextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecordingContent(
    isPaused: Boolean,
    pausedDueToBackground: Boolean,
    elapsedMs: Long,
    waveform: List<Float>,
    onDiscard: () -> Unit,
    onTogglePause: () -> Unit,
    onStopAndAnalyze: () -> Unit
) {
    val progress = (elapsedMs.toFloat() / MAX_VOICE_DURATION_MS.toFloat()).coerceIn(0f, 1f)
    val remainingMs = (MAX_VOICE_DURATION_MS - elapsedMs).coerceAtLeast(0L)
    val accentColor = when {
        isPaused -> FinAmber
        remainingMs <= 10_000L -> FinCoralRed
        remainingMs <= 30_000L -> FinAmber
        else -> FinViolet
    }

    val pulse = rememberInfiniteTransition(label = "mic_pulse")
    val dotScale by pulse.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "dot_scale"
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Status pill
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = accentColor.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .scale(if (isPaused) 1f else dotScale)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isPaused) "PAUSED" else "RECORDING",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = accentColor,
                    letterSpacing = 1.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Timer
        Text(
            text = formatDurationMmSs(elapsedMs),
            style = MaterialTheme.typography.displaySmall.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            ),
            color = FinTextPrimary
        )
        Text(
            text = "of 03:00 max • ${formatDurationMmSs(remainingMs)} left",
            style = MaterialTheme.typography.bodySmall,
            color = FinTextSecondary
        )

        Spacer(modifier = Modifier.height(18.dp))

        // Live waveform visualizer
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = FinBg,
            border = BorderStroke(1.dp, FinBorder),
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                val count = waveform.size.coerceAtLeast(1)
                val step = size.width / count.toFloat()
                val barWidth = (step * 0.56f).coerceAtLeast(4f)
                val maxBarH = size.height
                val midY = size.height / 2f

                waveform.forEachIndexed { idx, level ->
                    val clamped = level.coerceIn(0.06f, 1f)
                    val h = (maxBarH * clamped).coerceAtLeast(6f)
                    val x = idx * step + (step - barWidth) / 2f
                    val fade = 0.45f + 0.55f * (idx.toFloat() / count.toFloat())
                    drawRoundRect(
                        color = accentColor.copy(alpha = if (isPaused) 0.35f else fade),
                        topLeft = Offset(x, midY - h / 2f),
                        size = Size(barWidth, h),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        LinearProgressIndicator(
            progress = { progress },
            color = accentColor,
            trackColor = FinSurfaceMuted,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = if (pausedDueToBackground) {
                "Paused because the app moved to background. Tap Resume to continue or Stop & Analyze."
            } else {
                "Speak naturally — pauses won't cut off recording. Tap Stop & Analyze whenever you're done."
            },
            style = MaterialTheme.typography.bodySmall,
            color = FinTextSecondary
        )

        Spacer(modifier = Modifier.height(22.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Discard
            Surface(
                onClick = onDiscard,
                shape = CircleShape,
                color = FinSurfaceElevated,
                border = BorderStroke(1.dp, FinBorder),
                modifier = Modifier
                    .size(54.dp)
                    .testTag("ai_record_discard_btn")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Discard recording",
                        tint = FinCoralRed
                    )
                }
            }

            // Pause / Resume
            Surface(
                onClick = onTogglePause,
                shape = CircleShape,
                color = FinSurfaceElevated,
                border = BorderStroke(1.dp, if (isPaused) FinAmber else FinBorder),
                modifier = Modifier
                    .size(54.dp)
                    .testTag("ai_record_pause_btn")
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = if (isPaused) "Resume recording" else "Pause recording",
                        tint = if (isPaused) FinAmber else FinTextPrimary
                    )
                }
            }

            // Stop & Analyze
            Button(
                onClick = onStopAndAnalyze,
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FinCoralRed,
                    contentColor = FinOnWhite
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(54.dp)
                    .testTag("ai_record_stop_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Stop,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Stop & Analyze", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun AnalyzingContent(
    statusText: String,
    onCancel: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(FinVioletBg),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                color = FinViolet,
                strokeWidth = 3.dp,
                modifier = Modifier.size(44.dp)
            )
        }
        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = statusText,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = FinTextPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Transcribing your clip and preparing actions for review.",
            style = MaterialTheme.typography.bodySmall,
            color = FinTextSecondary
        )
        Spacer(modifier = Modifier.height(20.dp))
        OutlinedButton(
            onClick = onCancel,
            shape = RoundedCornerShape(22.dp),
            border = BorderStroke(1.dp, FinBorder)
        ) {
            Text("Cancel", color = FinTextPrimary)
        }
    }
}

@Composable
private fun ExecutingContent(
    completed: Int,
    total: Int,
    currentLabel: String
) {
    val safeTotal = total.coerceAtLeast(1)
    val progress = (completed.toFloat() / safeTotal.toFloat()).coerceIn(0f, 1f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator(
            color = FinMintGreen,
            strokeWidth = 3.dp,
            modifier = Modifier.size(48.dp)
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Running action ${(completed + 1).coerceAtMost(safeTotal)} of $safeTotal",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = FinTextPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = currentLabel,
            style = MaterialTheme.typography.bodySmall,
            color = FinTextSecondary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(16.dp))
        LinearProgressIndicator(
            progress = { progress },
            color = FinMintGreen,
            trackColor = FinSurfaceMuted,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
        )
    }
}

@Composable
private fun PlanReviewContent(
    plan: AiVoicePlan,
    currencySymbol: String,
    allowFormFill: Boolean,
    onToggleOperation: (String) -> Unit,
    onEditOperation: (PlannedAiOperation) -> Unit,
    onSetAllSelected: (Boolean) -> Unit,
    onExecute: () -> Unit,
    onUseInForm: ((PlannedAiOperation) -> Unit)?,
    onOpenAiChat: (() -> Unit)?,
    onStartOver: () -> Unit
) {
    var expandTranscript by remember { mutableStateOf(plan.operations.isEmpty()) }
    val selectedCount = remember(plan.operations) { plan.operations.count { it.selected } }
    val singleTxOp = remember(plan.operations) {
        plan.operations.singleOrNull()?.takeIf { it.operationType.isTransactionAdd }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        // Transcript card
        if (plan.transcript.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = FinBg,
                border = BorderStroke(1.dp, FinBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { expandTranscript = !expandTranscript }
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (plan.sourceWasAudio) Icons.Rounded.Mic else Icons.Rounded.Bolt,
                            contentDescription = null,
                            tint = FinViolet,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (plan.sourceWasAudio) {
                                "Transcript • ${formatDurationMmSs(plan.audioDurationMs)}"
                            } else "Your instruction",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = FinViolet,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (expandTranscript) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = "Toggle transcript",
                            tint = FinTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = plan.transcript,
                        style = MaterialTheme.typography.bodySmall,
                        color = FinTextSecondary,
                        maxLines = if (expandTranscript) Int.MAX_VALUE else 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }

        // Assistant note / warning
        if (!plan.assistantNote.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = FinVioletBg,
                border = BorderStroke(1.dp, FinVioletBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = FinAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = plan.assistantNote,
                        style = MaterialTheme.typography.bodySmall,
                        color = FinTextPrimary
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (plan.operations.isEmpty()) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = FinSurfaceElevated,
                border = BorderStroke(1.dp, FinBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "No actions to save",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = FinTextPrimary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Try mentioning an amount, account, EMI, or bill payment clearly.",
                        style = MaterialTheme.typography.bodySmall,
                        color = FinTextSecondary
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onStartOver,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, FinBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text("Try again", color = FinTextPrimary, fontWeight = FontWeight.SemiBold)
                }
                if (onOpenAiChat != null) {
                    Button(
                        onClick = onOpenAiChat,
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FinWhite,
                            contentColor = FinOnWhite
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                    ) {
                        Text("Ask AI Chat", fontWeight = FontWeight.Bold)
                    }
                }
            }
            return
        }

        // Operations list header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Planned actions ($selectedCount/${plan.operations.size})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = FinTextPrimary
            )
            if (plan.operations.size > 1) {
                TextButton(
                    onClick = { onSetAllSelected(selectedCount < plan.operations.size) }
                ) {
                    Text(
                        text = if (selectedCount < plan.operations.size) "Select all" else "Clear all",
                        color = FinSkyBlue,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 310.dp)
        ) {
            items(plan.operations, key = { it.id }) { op ->
                PlannedOperationCard(
                    op = op,
                    currencySymbol = currencySymbol,
                    onToggle = { onToggleOperation(op.id) },
                    onEdit = { onEditOperation(op) }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Action buttons
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (allowFormFill && singleTxOp != null && onUseInForm != null) {
                OutlinedButton(
                    onClick = { onUseInForm(singleTxOp) },
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, FinBorder),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("ai_fill_form_btn")
                ) {
                    Text("Edit in form", color = FinTextPrimary, fontWeight = FontWeight.SemiBold)
                }
            } else {
                OutlinedButton(
                    onClick = onStartOver,
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, FinBorder),
                    modifier = Modifier
                        .height(52.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Mic,
                        contentDescription = null,
                        tint = FinTextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Redo", color = FinTextPrimary, fontWeight = FontWeight.SemiBold)
                }
            }

            Button(
                onClick = onExecute,
                enabled = selectedCount > 0,
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = FinWhite,
                    contentColor = FinOnWhite
                ),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("ai_execute_plan_btn")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (selectedCount == 1) "Run 1 action" else "Run $selectedCount actions",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun PlannedOperationCard(
    op: PlannedAiOperation,
    currencySymbol: String,
    onToggle: () -> Unit,
    onEdit: () -> Unit
) {
    val (icon, tint, bgTint) = operationStyle(op.operationType)
    val isLiabilityAmount = op.operationType == AiOperationType.CREATE_ACCOUNT &&
        op.accountType?.isLiability == true

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (op.selected) FinSurfaceElevated else FinBg,
        border = BorderStroke(
            width = 1.dp,
            color = if (op.selected) tint.copy(alpha = 0.45f) else FinBorderSubtle
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onToggle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = op.selected,
                onCheckedChange = { onToggle() },
                colors = CheckboxDefaults.colors(
                    checkedColor = tint,
                    uncheckedColor = FinTextTertiary,
                    checkmarkColor = FinOnWhite
                )
            )
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(bgTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = op.operationType.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = tint
                    )
                    if (op.operationType == AiOperationType.ADD_EXPENSE ||
                        op.operationType == AiOperationType.ADD_INCOME
                    ) {
                        Text(
                            text = " • ${op.category}",
                            style = MaterialTheme.typography.labelSmall,
                            color = FinTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Text(
                    text = op.note.ifBlank { op.accountName ?: op.category },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = FinTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val metaText = buildOperationMeta(op)
                if (metaText.isNotBlank()) {
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.labelSmall,
                        color = FinTextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!op.warning.isNullOrBlank()) {
                    Text(
                        text = "⚠ ${op.warning}",
                        style = MaterialTheme.typography.labelSmall,
                        color = FinAmber,
                        maxLines = 2
                    )
                }
            }
            Spacer(modifier = Modifier.width(6.dp))
            Column(horizontalAlignment = Alignment.End) {
                val showAmount = !op.operationType.isDestructive &&
                    op.operationType != AiOperationType.UPDATE_ACCOUNT &&
                    (op.operationType != AiOperationType.UPDATE_TRANSACTION || op.hasExplicitAmount)
                if (showAmount) {
                    val amtText = if (isLiabilityAmount && op.amount != 0.0) {
                        "Debt ${formatMoney(abs(op.amount), currencySymbol)}"
                    } else {
                        formatMoney(abs(op.amount), currencySymbol)
                    }
                    Text(
                        text = amtText,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = tint
                    )
                }
                if (!op.operationType.isDestructive) {
                    IconButton(onClick = onEdit) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit action",
                            tint = FinTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EditPlannedOperationDialog(
    operation: PlannedAiOperation,
    accounts: List<Account>,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (PlannedAiOperation) -> Unit
) {
    var note by remember(operation.id) { mutableStateOf(operation.note) }
    var amountText by remember(operation.id) {
        mutableStateOf(
            if (operation.operationType == AiOperationType.UPDATE_TRANSACTION && !operation.hasExplicitAmount) {
                ""
            } else if (operation.amount % 1.0 == 0.0) {
                operation.amount.toLong().toString()
            } else {
                String.format(Locale.US, "%.2f", operation.amount)
            }
        )
    }
    var accountName by remember(operation.id) { mutableStateOf(operation.accountName.orEmpty()) }
    var newAccountName by remember(operation.id) { mutableStateOf(operation.newAccountName.orEmpty()) }
    var toAccountName by remember(operation.id) { mutableStateOf(operation.toAccountName.orEmpty()) }
    var showAccountMenu by remember { mutableStateOf(false) }
    var showToAccountMenu by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val needsToAccount = operation.operationType == AiOperationType.ADD_TRANSFER ||
        operation.operationType == AiOperationType.PAY_BILL
    val isCreateAccount = operation.operationType == AiOperationType.CREATE_ACCOUNT
    val isUpdateAccount = operation.operationType == AiOperationType.UPDATE_ACCOUNT
    val isUpdateTx = operation.operationType == AiOperationType.UPDATE_TRANSACTION

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = FinSurfaceElevated,
        title = {
            Text("Edit ${operation.operationType.label}", color = FinTextPrimary, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!isUpdateAccount) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = {
                            amountText = it
                            errorText = null
                        },
                        label = {
                            Text(if (isUpdateTx) "New amount ($currencySymbol, blank to keep)" else "Amount ($currencySymbol)")
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FinViolet,
                            unfocusedBorderColor = FinBorder,
                            focusedTextColor = FinTextPrimary,
                            unfocusedTextColor = FinTextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (isUpdateAccount) {
                    OutlinedTextField(
                        value = newAccountName,
                        onValueChange = { newAccountName = it.take(50) },
                        label = { Text("New account name (blank to keep)") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FinViolet,
                            unfocusedBorderColor = FinBorder,
                            focusedTextColor = FinTextPrimary,
                            unfocusedTextColor = FinTextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(120) },
                        label = {
                            Text(
                                when {
                                    isCreateAccount -> "Display / Note"
                                    isUpdateTx -> "New note (blank to keep)"
                                    else -> "Note / Title"
                                }
                            )
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FinViolet,
                            unfocusedBorderColor = FinBorder,
                            focusedTextColor = FinTextPrimary,
                            unfocusedTextColor = FinTextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (isCreateAccount) {
                    OutlinedTextField(
                        value = accountName,
                        onValueChange = { accountName = it.take(50) },
                        label = { Text("Account name") },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FinViolet,
                            unfocusedBorderColor = FinBorder,
                            focusedTextColor = FinTextPrimary,
                            unfocusedTextColor = FinTextPrimary
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                } else if (accounts.isNotEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = accountName.ifBlank { if (isUpdateTx) "Keep current account" else "Default account" },
                            onValueChange = {},
                            readOnly = true,
                            label = {
                                Text(
                                    when (operation.operationType) {
                                        AiOperationType.PAY_BILL -> "Credit card / line"
                                        AiOperationType.ADD_TRANSFER -> "From account"
                                        AiOperationType.UPDATE_ACCOUNT -> "Target account"
                                        else -> "Account"
                                    }
                                )
                            },
                            trailingIcon = {
                                Icon(Icons.Rounded.ExpandMore, contentDescription = "Pick account", tint = FinTextSecondary)
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FinViolet,
                                unfocusedBorderColor = FinBorder,
                                focusedTextColor = FinTextPrimary,
                                unfocusedTextColor = FinTextPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable { showAccountMenu = true }
                        )
                        DropdownMenu(expanded = showAccountMenu, onDismissRequest = { showAccountMenu = false }) {
                            accounts.forEach { acc ->
                                DropdownMenuItem(
                                    text = { Text("${acc.name} (${acc.accountType.label})") },
                                    onClick = {
                                        accountName = acc.name
                                        showAccountMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
                if (needsToAccount && accounts.isNotEmpty()) {
                    Box(modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = toAccountName.ifBlank { "Select account" },
                            onValueChange = {},
                            readOnly = true,
                            label = {
                                Text(if (operation.operationType == AiOperationType.PAY_BILL) "Pay from" else "To account")
                            },
                            trailingIcon = {
                                Icon(Icons.Rounded.ExpandMore, contentDescription = "Pick account", tint = FinTextSecondary)
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = FinViolet,
                                unfocusedBorderColor = FinBorder,
                                focusedTextColor = FinTextPrimary,
                                unfocusedTextColor = FinTextPrimary
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable { showToAccountMenu = true }
                        )
                        DropdownMenu(expanded = showToAccountMenu, onDismissRequest = { showToAccountMenu = false }) {
                            accounts.forEach { acc ->
                                DropdownMenuItem(
                                    text = { Text("${acc.name} (${acc.accountType.label})") },
                                    onClick = {
                                        toAccountName = acc.name
                                        showToAccountMenu = false
                                    }
                                )
                            }
                        }
                    }
                }
                AnimatedVisibility(visible = !errorText.isNullOrBlank()) {
                    Text(errorText.orEmpty(), style = MaterialTheme.typography.bodySmall, color = FinCoralRed)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmedAmt = amountText.trim()
                    if (isUpdateAccount) {
                        val cleanedNew = newAccountName.trim().takeIf { it.isNotEmpty() }
                        onSave(
                            operation.copy(
                                accountName = accountName.trim().takeIf { it.isNotEmpty() } ?: operation.accountName,
                                newAccountName = cleanedNew,
                                note = cleanedNew ?: note.trim().ifBlank { operation.note }
                            )
                        )
                        return@TextButton
                    }
                    if (isUpdateTx && trimmedAmt.isEmpty()) {
                        val cleanedNote = note.trim()
                        onSave(
                            operation.copy(
                                hasExplicitAmount = false,
                                note = cleanedNote,
                                hasExplicitNote = cleanedNote.isNotEmpty(),
                                accountName = accountName.trim().takeIf { it.isNotEmpty() },
                                hasExplicitAccount = accountName.trim().isNotEmpty()
                            )
                        )
                        return@TextButton
                    }
                    val parsed = trimmedAmt.toDoubleOrNull()
                    val allowZeroOrNeg = operation.operationType == AiOperationType.CREATE_ACCOUNT ||
                        operation.operationType == AiOperationType.ADJUST_BALANCE
                    if (parsed == null || !parsed.isFinite() || (!allowZeroOrNeg && parsed <= 0.0)) {
                        errorText = if (allowZeroOrNeg) "Enter a valid number." else "Enter an amount greater than 0."
                        return@TextButton
                    }
                    val cleanedNote = note.trim()
                    onSave(
                        operation.copy(
                            amount = parsed,
                            hasExplicitAmount = true,
                            note = if (isUpdateTx) cleanedNote else cleanedNote.ifBlank { operation.note },
                            hasExplicitNote = if (isUpdateTx) cleanedNote.isNotEmpty() else operation.hasExplicitNote,
                            accountName = accountName.trim().takeIf { it.isNotEmpty() },
                            hasExplicitAccount = if (isUpdateTx) accountName.trim().isNotEmpty() else operation.hasExplicitAccount,
                            toAccountName = toAccountName.trim().takeIf { it.isNotEmpty() }
                        )
                    )
                }
            ) {
                Text("Save", color = FinWhite, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = FinTextSecondary)
            }
        }
    )
}

private fun operationStyle(type: AiOperationType): Triple<ImageVector, Color, Color> = when (type) {
    AiOperationType.ADD_EXPENSE -> Triple(Icons.Rounded.ArrowUpward, FinCoralRed, FinCoralRedDim)
    AiOperationType.ADD_INCOME -> Triple(Icons.Rounded.ArrowDownward, FinMintGreen, FinMintGreenDim)
    AiOperationType.ADD_TRANSFER -> Triple(Icons.Rounded.SwapHoriz, FinSkyBlue, FinSkyBlueDim)
    AiOperationType.UPDATE_TRANSACTION -> Triple(Icons.Rounded.Edit, FinAmber, FinAmber.copy(alpha = 0.14f))
    AiOperationType.CREATE_ACCOUNT -> Triple(Icons.Rounded.AccountBalance, FinViolet, FinVioletBg)
    AiOperationType.UPDATE_ACCOUNT -> Triple(Icons.Rounded.Edit, FinSkyBlue, FinSkyBlueDim)
    AiOperationType.ADJUST_BALANCE -> Triple(Icons.Rounded.Sync, FinAmber, FinAmber.copy(alpha = 0.14f))
    AiOperationType.ADD_EMI -> Triple(Icons.Rounded.CreditCard, FinViolet, FinVioletBg)
    AiOperationType.PAY_BILL -> Triple(Icons.Rounded.ReceiptLong, FinSkyBlue, FinSkyBlueDim)
    AiOperationType.DELETE_TRANSACTION -> Triple(Icons.Rounded.DeleteOutline, FinCoralRed, FinCoralRedDim)
    AiOperationType.DELETE_ACCOUNT -> Triple(Icons.Rounded.DeleteOutline, FinCoralRed, FinCoralRedDim)
}

private fun buildOperationMeta(op: PlannedAiOperation): String = when (op.operationType) {
    AiOperationType.ADD_TRANSFER -> "${op.accountName ?: "Source"} → ${op.toAccountName ?: "Destination"} • ${formatDateShort(op.timestampEpochMs)}"
    AiOperationType.UPDATE_TRANSACTION -> buildList {
        op.targetTransactionType?.label?.let { add("Type → $it") }
        if (op.hasExplicitCategory && op.category.isNotBlank()) add("Cat → ${op.category}")
        if (op.hasExplicitAccount && !op.accountName.isNullOrBlank()) add("Acct → ${op.accountName}")
        if (op.hasExplicitDateTime) add("Date → ${formatDateShort(op.timestampEpochMs)}")
        if (isEmpty()) add("Updates matched entry")
    }.joinToString(" • ")
    AiOperationType.PAY_BILL -> "From ${op.toAccountName ?: "Bank"} → ${op.accountName ?: "Card"} • ${formatDateShort(op.timestampEpochMs)}"
    AiOperationType.CREATE_ACCOUNT -> buildList {
        op.accountType?.label?.let { add(it) }
        op.creditLimit?.let { add("Limit ${it.toLong()}") }
        op.billingDay?.let { add("Due day $it") }
        op.statementDay?.let { add("Stmt day $it") }
    }.joinToString(" • ")
    AiOperationType.UPDATE_ACCOUNT -> buildList {
        if (!op.newAccountName.isNullOrBlank()) add("${op.accountName ?: "Account"} → ${op.newAccountName}")
        else op.accountName?.let { add(it) }
        op.accountType?.label?.let { add("Type → $it") }
        op.creditLimit?.let { add("Limit → ${it.toLong()}") }
        op.billingDay?.let { add("Due day → $it") }
        op.statementDay?.let { add("Stmt day → $it") }
        op.monthlyInstallment?.let { add("EMI → ${it.toLong()}") }
        op.counterparty?.let { add("With → $it") }
    }.joinToString(" • ").ifBlank { "Updates account details" }
    AiOperationType.ADJUST_BALANCE -> "Set ${op.accountName ?: "account"} balance"
    AiOperationType.ADD_EMI -> buildList {
        op.accountName?.let { add(it) }
        op.tenureMonths?.let { add("${it}m") }
        op.monthlyInstallment?.let { add("${it.toLong()}/mo") }
    }.joinToString(" • ")
    AiOperationType.DELETE_TRANSACTION -> "Removes matched transaction & adjusts balance"
    AiOperationType.DELETE_ACCOUNT -> "Permanently deletes ${op.accountName ?: "account"}"
    else -> "${op.accountName ?: "Cash"} • ${formatDateShort(op.timestampEpochMs)}"
}

private fun formatDurationMmSs(ms: Long): String {
    val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return String.format(Locale.US, "%02d:%02d", minutes, seconds)
}
