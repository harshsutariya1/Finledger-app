package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.Account
import com.example.data.AccountType
import com.example.data.evaluateSimpleExpression
import com.example.data.formatMoney
import com.example.ui.components.FinCircleIconButton
import com.example.ui.components.accountTypeColor
import com.example.ui.components.accountTypeIcon
import com.example.ui.components.categoryColor
import com.example.ui.components.categoryIcon
import com.example.ui.theme.FinBg
import com.example.ui.theme.FinBorder
import com.example.ui.theme.FinBorderSubtle
import com.example.ui.theme.FinCoralRed
import com.example.ui.theme.FinOnWhite
import com.example.ui.theme.FinSkyBlue
import com.example.ui.theme.FinSurface
import com.example.ui.theme.FinSurfaceElevated
import com.example.ui.theme.FinSurfaceMuted
import com.example.ui.theme.FinTextPrimary
import com.example.ui.theme.FinTextSecondary
import com.example.ui.theme.FinTextTertiary
import com.example.ui.theme.FinViolet
import com.example.ui.theme.FinWhite
import com.example.viewmodel.AiParseState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectPaymentModeSheet(
    title: String,
    accounts: List<Account>,
    selectedAccountId: String?,
    currencySymbol: String,
    showBalance: Boolean,
    onToggleShowBalance: (Boolean) -> Unit,
    onEditAccounts: () -> Unit,
    onDismiss: () -> Unit,
    onSelect: (Account) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val grouped = remember(accounts) {
        AccountType.displayOrder.mapNotNull { t ->
            val list = accounts.filter { it.accountType == t }
            if (list.isEmpty()) null else t to list
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = FinSurface,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineMedium,
                    color = FinTextPrimary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    FinCircleIconButton(
                        icon = Icons.Rounded.Edit,
                        contentDescription = "Manage accounts",
                        onClick = onEditAccounts
                    )
                    FinCircleIconButton(
                        icon = Icons.Rounded.Close,
                        contentDescription = "Close",
                        onClick = onDismiss
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                grouped.forEachIndexed { groupIdx, (type, list) ->
                    item(key = "grp_${type.name}") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = accountTypeIcon(type),
                                    contentDescription = null,
                                    tint = accountTypeColor(type),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = type.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = FinTextSecondary
                                )
                            }
                            if (groupIdx == 0) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Show balance",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = FinTextSecondary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Switch(
                                        checked = showBalance,
                                        onCheckedChange = onToggleShowBalance,
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = FinOnWhite,
                                            checkedTrackColor = FinWhite,
                                            uncheckedThumbColor = FinTextSecondary,
                                            uncheckedTrackColor = FinSurfaceMuted,
                                            uncheckedBorderColor = FinBorder
                                        )
                                    )
                                }
                            }
                        }
                    }

                    items(list, key = { it.id }) { account ->
                        val selected = account.id == selectedAccountId
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = FinSurfaceElevated,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (selected) FinBorder else FinBorderSubtle
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { onSelect(account) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = { onSelect(account) },
                                    colors = RadioButtonDefaults.colors(
                                        selectedColor = FinWhite,
                                        unselectedColor = FinTextSecondary
                                    )
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = account.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = FinTextPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = if (showBalance) formatMoney(account.balance, currencySymbol) else "$currencySymbol••••",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = FinTextPrimary,
                                    modifier = Modifier.padding(end = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoryPickerSheet(
    categories: List<String>,
    selectedCategory: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = FinSurface,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Select Category", style = MaterialTheme.typography.headlineMedium, color = FinTextPrimary)
                FinCircleIconButton(icon = Icons.Rounded.Close, contentDescription = "Close", onClick = onDismiss)
            }
            Spacer(modifier = Modifier.height(14.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(categories, key = { it }) { cat ->
                    val selected = cat == selectedCategory
                    val tint = categoryColor(cat)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) FinSurfaceMuted else FinSurfaceElevated,
                        border = BorderStroke(1.dp, if (selected) FinSkyBlue else FinBorderSubtle),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onSelect(cat) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(tint.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = categoryIcon(cat),
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = cat,
                                style = MaterialTheme.typography.titleMedium,
                                color = FinTextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalculatorSheet(
    initialValue: String,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onApply: (Double) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var expression by remember { mutableStateOf(initialValue) }
    val preview = remember(expression) { evaluateSimpleExpression(expression) }

    val keys = listOf(
        listOf("7", "8", "9", "÷"),
        listOf("4", "5", "6", "×"),
        listOf("1", "2", "3", "-"),
        listOf("0", ".", "C", "+")
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = FinSurface,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Calculator", style = MaterialTheme.typography.headlineMedium, color = FinTextPrimary)
                FinCircleIconButton(icon = Icons.Rounded.Close, contentDescription = "Close", onClick = onDismiss)
            }
            Spacer(modifier = Modifier.height(14.dp))
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = FinBg,
                border = BorderStroke(1.dp, FinBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = expression.ifEmpty { "0" },
                        style = MaterialTheme.typography.headlineLarge,
                        color = FinTextPrimary
                    )
                    if (preview != null) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "= ${formatMoney(preview, currencySymbol)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = FinSkyBlue
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                keys.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        row.forEach { key ->
                            val isOp = key in listOf("÷", "×", "-", "+", "C")
                            Surface(
                                onClick = {
                                    when (key) {
                                        "C" -> expression = ""
                                        else -> if (expression.length < 32) expression += key
                                    }
                                },
                                shape = RoundedCornerShape(16.dp),
                                color = if (isOp) FinSurfaceMuted else FinSurfaceElevated,
                                border = BorderStroke(1.dp, FinBorderSubtle),
                                modifier = Modifier.weight(1f).height(54.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = key,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = if (key == "C") FinCoralRed else if (isOp) FinSkyBlue else FinTextPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            val resolvedValue = (preview ?: expression.toDoubleOrNull())?.takeIf {
                it.isFinite() && it > 0.0 && it <= 100_000_000.0
            }
            Button(
                onClick = {
                    if (resolvedValue != null) onApply(resolvedValue)
                },
                enabled = resolvedValue != null,
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(containerColor = FinWhite, contentColor = FinOnWhite),
                modifier = Modifier.fillMaxWidth().height(50.dp)
            ) {
                Text("Use amount", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiQuickLogSheet(
    aiParseState: AiParseState,
    onParse: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var sentence by remember { mutableStateOf("") }
    var listening by remember { mutableStateOf(false) }
    var micError by remember { mutableStateOf<String?>(null) }

    val recognizer = remember(context) {
        if (SpeechRecognizer.isRecognitionAvailable(context)) {
            runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
        } else null
    }

    DisposableEffect(recognizer) {
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { listening = true }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { listening = false }
            override fun onError(error: Int) {
                listening = false
                micError = "Could not capture speech. Try typing instead."
            }
            override fun onResults(results: Bundle?) {
                listening = false
                val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!spoken.isNullOrBlank()) {
                    sentence = spoken
                    micError = null
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (!partial.isNullOrBlank()) sentence = partial
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        onDispose { recognizer?.destroy() }
    }

    fun startDictation() {
        val rec = recognizer ?: run {
            micError = "Speech recognition unavailable on this device."
            return
        }
        micError = null
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        try {
            rec.startListening(intent)
        } catch (_: Exception) {
            listening = false
            micError = "Could not start voice input. Try typing instead."
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startDictation()
        else micError = "Microphone permission denied. Type your entry instead."
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = FinSurface,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = null,
                        tint = FinViolet,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Say it or type it", style = MaterialTheme.typography.headlineMedium, color = FinTextPrimary)
                }
                FinCircleIconButton(icon = Icons.Rounded.Close, contentDescription = "Close", onClick = onDismiss)
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Try \"Spent 100 on milk from cash for groceries\" or \"Got 25000 salary in bank\".",
                style = MaterialTheme.typography.bodySmall,
                color = FinTextSecondary
            )

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = sentence,
                onValueChange = { sentence = it },
                placeholder = { Text("Type a transaction sentence...", color = FinTextTertiary) },
                minLines = 3,
                maxLines = 4,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = FinViolet,
                    unfocusedBorderColor = FinBorder,
                    focusedTextColor = FinTextPrimary,
                    unfocusedTextColor = FinTextPrimary,
                    focusedContainerColor = FinBg,
                    unfocusedContainerColor = FinBg
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("ai_sentence_input")
            )

            if (!micError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(micError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = FinCoralRed)
            }

            if (aiParseState is AiParseState.Error) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(aiParseState.message, style = MaterialTheme.typography.bodySmall, color = FinCoralRed)
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = {
                        if (listening) {
                            runCatching { recognizer?.stopListening() }
                            listening = false
                        } else {
                            val hasPerm = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.RECORD_AUDIO
                            ) == PackageManager.PERMISSION_GRANTED
                            if (hasPerm) startDictation()
                            else audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    },
                    shape = CircleShape,
                    color = if (listening) FinCoralRed else FinSurfaceElevated,
                    border = BorderStroke(1.dp, if (listening) FinCoralRed else FinBorder),
                    modifier = Modifier.size(52.dp).testTag("ai_mic_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (listening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = if (listening) "Stop listening" else "Speak transaction",
                            tint = FinTextPrimary
                        )
                    }
                }

                Button(
                    onClick = { onParse(sentence) },
                    enabled = sentence.isNotBlank() && aiParseState !is AiParseState.Loading,
                    shape = RoundedCornerShape(26.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = FinWhite, contentColor = FinOnWhite),
                    modifier = Modifier.weight(1f).height(52.dp).testTag("ai_parse_btn")
                ) {
                    if (aiParseState is AiParseState.Loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = FinOnWhite,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Parsing...", fontWeight = FontWeight.Bold)
                    } else {
                        Text("Fill transaction", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
