package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.data.AiOperationType
import com.example.data.ChatMessage
import com.example.data.PlannedAiOperation
import com.example.data.formatDateShort
import com.example.data.formatMoney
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
import kotlin.math.abs

private val SUGGESTED_PROMPTS = listOf(
    "How much did I spend this month?",
    "Compare my last 3 months",
    "Top spending categories & merchants",
    "Edit my last transaction",
    "Update an account limit or rename it",
    "Check my credit card bills & EMIs"
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiChatScreen(
    messages: List<ChatMessage>,
    isStreaming: Boolean,
    transactionCount: Int,
    accountCount: Int,
    currencySymbol: String = "₹",
    onSendMessage: (String) -> Unit,
    onRetryMessage: (ChatMessage) -> Unit,
    onToggleAction: (messageId: String, actionId: String) -> Unit = { _, _ -> },
    onApplyActions: (messageId: String) -> Unit = {},
    onDismissActions: (messageId: String) -> Unit = {},
    onStopStreaming: () -> Unit,
    onClearChat: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    // Animate on new message; snap smoothly without jitter during token streaming
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            runCatching { listState.animateScrollToItem(messages.lastIndex) }
        }
    }
    LaunchedEffect(messages.lastOrNull()?.text?.length) {
        if (isStreaming && messages.isNotEmpty()) {
            runCatching { listState.scrollToItem(messages.lastIndex, scrollOffset = Int.MAX_VALUE / 2) }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(FinBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FinCircleIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    onClick = onBack,
                    modifier = Modifier.testTag("ai_chat_back")
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = FinViolet,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Finance Assistant",
                            style = MaterialTheme.typography.titleLarge,
                            color = FinTextPrimary
                        )
                    }
                    Text(
                        text = "$transactionCount transactions • $accountCount accounts",
                        style = MaterialTheme.typography.labelSmall,
                        color = FinTextSecondary
                    )
                }
            }
            if (messages.isNotEmpty()) {
                FinCircleIconButton(
                    icon = Icons.Rounded.DeleteSweep,
                    contentDescription = "Clear chat",
                    onClick = onClearChat,
                    modifier = Modifier.testTag("ai_chat_clear")
                )
            }
        }

        // Messages area
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 24.dp, bottom = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(FinVioletBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = FinViolet,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Ask or edit with AI",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = FinTextPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Ask about spending, bills, and EMIs — or tell me to edit, rename, add, or delete existing transactions and accounts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = FinTextSecondary,
                            modifier = Modifier.padding(horizontal = 18.dp)
                        )
                        Spacer(modifier = Modifier.height(22.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            SUGGESTED_PROMPTS.forEach { prompt ->
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = FinSurface,
                                    border = BorderStroke(1.dp, FinVioletBorder),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable(enabled = !isStreaming) {
                                            onSendMessage(prompt)
                                        }
                                ) {
                                    Text(
                                        text = prompt,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = FinTextPrimary,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                items(messages, key = { it.id }) { msg ->
                    ChatBubble(
                        message = msg,
                        currencySymbol = currencySymbol,
                        isStreamingAny = isStreaming,
                        onRetry = { onRetryMessage(msg) },
                        onToggleAction = { actionId -> onToggleAction(msg.id, actionId) },
                        onApplyActions = { onApplyActions(msg.id) },
                        onDismissActions = { onDismissActions(msg.id) },
                        onCopy = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("FinLedger AI Reply", msg.text))
                            Toast.makeText(context, "Copied reply", Toast.LENGTH_SHORT).show()
                        }
                    )
                }
            }
        }

        // Composer bar
        Surface(
            color = FinSurface,
            border = BorderStroke(0.5.dp, FinBorderSubtle),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { if (it.length <= 1000) inputText = it },
                    placeholder = {
                        Text("Ask or edit transactions & accounts...", color = FinTextTertiary)
                    },
                    maxLines = 4,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FinViolet,
                        unfocusedBorderColor = FinBorder,
                        focusedTextColor = FinTextPrimary,
                        unfocusedTextColor = FinTextPrimary,
                        focusedContainerColor = FinBg,
                        unfocusedContainerColor = FinBg
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_chat_input")
                )
                Surface(
                    onClick = {
                        if (isStreaming) {
                            onStopStreaming()
                        } else {
                            val trimmed = inputText.trim()
                            if (trimmed.isNotEmpty()) {
                                onSendMessage(trimmed)
                                inputText = ""
                            }
                        }
                    },
                    shape = CircleShape,
                    color = when {
                        isStreaming -> FinCoralRedDim
                        inputText.isNotBlank() -> FinWhite
                        else -> FinSurfaceMuted
                    },
                    border = if (isStreaming) BorderStroke(1.dp, FinCoralRed.copy(alpha = 0.5f)) else null,
                    modifier = Modifier
                        .size(50.dp)
                        .testTag(if (isStreaming) "ai_chat_stop" else "ai_chat_send")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isStreaming) {
                            Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Stop response",
                                tint = FinCoralRed,
                                modifier = Modifier.size(22.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = "Send",
                                tint = if (inputText.isNotBlank()) FinOnWhite else FinTextTertiary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessage,
    currencySymbol: String,
    isStreamingAny: Boolean,
    onRetry: () -> Unit,
    onToggleAction: (String) -> Unit,
    onApplyActions: () -> Unit,
    onDismissActions: () -> Unit,
    onCopy: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isUser) Arrangement.End else Arrangement.Start
    ) {
        val bg = when {
            message.isUser -> FinWhite
            message.isError -> FinCoralRedDim
            else -> FinSurfaceElevated
        }
        val borderColor = when {
            message.isUser -> FinWhite
            message.isError -> FinCoralRed.copy(alpha = 0.45f)
            else -> FinBorderSubtle
        }
        val textColor = when {
            message.isUser -> FinOnWhite
            message.isError -> FinCoralRed
            else -> FinTextPrimary
        }

        Surface(
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (message.isUser) 20.dp else 6.dp,
                bottomEnd = if (message.isUser) 6.dp else 20.dp
            ),
            color = bg,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.widthIn(max = 328.dp)
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (!message.isUser && !message.isError) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = FinViolet,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (message.isStopped) "FinLedger AI • Stopped" else "FinLedger AI",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = FinViolet
                            )
                        }
                        if (!message.isStreaming && message.text.isNotBlank()) {
                            IconButton(
                                onClick = onCopy,
                                modifier = Modifier.testTag("ai_chat_copy")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentCopy,
                                    contentDescription = "Copy reply",
                                    tint = FinTextTertiary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
                if (message.text.isEmpty() && message.isStreaming) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(vertical = 4.dp)
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            color = FinViolet,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Analyzing your request...",
                            style = MaterialTheme.typography.bodySmall,
                            color = FinTextSecondary
                        )
                    }
                } else {
                    if (message.text.isNotBlank()) {
                        val formatted = remember(message.text, message.isUser, message.isError) {
                            if (message.isUser || message.isError) AnnotatedString(message.text)
                            else formatAiReply(message.text)
                        }
                        Text(
                            text = formatted,
                            style = MaterialTheme.typography.bodyMedium,
                            color = textColor
                        )
                    }
                    if (!message.isStreaming && message.proposedActions.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        ChatActionPlanCard(
                            message = message,
                            currencySymbol = currencySymbol,
                            onToggleAction = onToggleAction,
                            onApply = onApplyActions,
                            onDismiss = onDismissActions
                        )
                    }
                    if (message.isError && !message.failedPrompt.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = onRetry,
                            enabled = !isStreamingAny,
                            border = BorderStroke(1.dp, FinCoralRed.copy(alpha = 0.6f)),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("ai_chat_retry")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = FinCoralRed,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retry", color = FinCoralRed, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatActionPlanCard(
    message: ChatMessage,
    currencySymbol: String,
    onToggleAction: (String) -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    val selectedCount = message.proposedActions.count { it.selected }
    val showCheckboxes = message.proposedActions.size > 1 && !message.actionsApplied && !message.actionsDismissed

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = FinBg,
        border = BorderStroke(
            1.dp,
            when {
                message.actionsApplied -> FinMintGreen.copy(alpha = 0.45f)
                message.actionsDismissed -> FinBorderSubtle
                else -> FinVioletBorder
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            message.proposedActions.forEach { op ->
                val (icon, tint, bgTint) = chatOperationStyle(op.operationType)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = showCheckboxes && !message.isApplyingActions) {
                            onToggleAction(op.id)
                        }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (showCheckboxes) {
                        Checkbox(
                            checked = op.selected,
                            onCheckedChange = { onToggleAction(op.id) },
                            colors = CheckboxDefaults.colors(
                                checkedColor = tint,
                                uncheckedColor = FinTextTertiary,
                                checkmarkColor = FinOnWhite
                            )
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(34.dp)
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
                        Text(
                            text = op.operationType.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = tint
                        )
                        Text(
                            text = op.note.ifBlank { op.newAccountName ?: op.accountName ?: op.category.ifBlank { "Update" } },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = FinTextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = buildChatOperationMeta(op)
                        if (meta.isNotBlank()) {
                            Text(
                                text = meta,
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
                    val showAmt = !op.operationType.isDestructive &&
                        op.operationType != AiOperationType.UPDATE_ACCOUNT &&
                        (op.operationType != AiOperationType.UPDATE_TRANSACTION || op.hasExplicitAmount)
                    if (showAmt) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = formatMoney(abs(op.amount), currencySymbol),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = tint
                        )
                    }
                }
            }

            if (!message.actionsError.isNullOrBlank()) {
                Text(
                    text = message.actionsError,
                    style = MaterialTheme.typography.labelSmall,
                    color = FinCoralRed
                )
            }

            when {
                message.actionsApplied -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(FinMintGreenDim)
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = FinMintGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = message.actionsResultSummary ?: "Changes applied",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = FinMintGreen
                        )
                    }
                }
                message.actionsDismissed -> {
                    Text(
                        text = "Dismissed — no changes were made.",
                        style = MaterialTheme.typography.labelSmall,
                        color = FinTextTertiary
                    )
                }
                else -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            enabled = !message.isApplyingActions,
                            border = BorderStroke(1.dp, FinBorder),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("ai_chat_action_dismiss")
                        ) {
                            Text("Dismiss", color = FinTextSecondary)
                        }
                        Button(
                            onClick = onApply,
                            enabled = selectedCount > 0 && !message.isApplyingActions,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FinWhite,
                                contentColor = FinOnWhite
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("ai_chat_action_apply")
                        ) {
                            if (message.isApplyingActions) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = FinOnWhite,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(
                                    text = if (selectedCount == 1) "Apply change" else "Apply ($selectedCount)",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun chatOperationStyle(type: AiOperationType): Triple<ImageVector, Color, Color> = when (type) {
    AiOperationType.ADD_EXPENSE -> Triple(Icons.Rounded.ArrowUpward, FinCoralRed, FinCoralRedDim)
    AiOperationType.ADD_INCOME -> Triple(Icons.Rounded.ArrowDownward, FinMintGreen, FinMintGreenDim)
    AiOperationType.ADD_TRANSFER -> Triple(Icons.Rounded.SwapHoriz, FinSkyBlue, FinSkyBlueDim)
    AiOperationType.UPDATE_TRANSACTION -> Triple(Icons.Rounded.Edit, FinAmber, FinAmber.copy(alpha = 0.14f))
    AiOperationType.CREATE_ACCOUNT -> Triple(Icons.Rounded.AccountBalance, FinViolet, FinVioletBg)
    AiOperationType.UPDATE_ACCOUNT -> Triple(Icons.Rounded.Edit, FinSkyBlue, FinSkyBlueDim)
    AiOperationType.ADJUST_BALANCE -> Triple(Icons.Rounded.Sync, FinAmber, FinAmber.copy(alpha = 0.14f))
    AiOperationType.ADD_EMI -> Triple(Icons.Rounded.CreditCard, FinViolet, FinVioletBg)
    AiOperationType.PAY_BILL -> Triple(Icons.Rounded.ReceiptLong, FinSkyBlue, FinSkyBlueDim)
    AiOperationType.DELETE_TRANSACTION, AiOperationType.DELETE_ACCOUNT ->
        Triple(Icons.Rounded.DeleteOutline, FinCoralRed, FinCoralRedDim)
}

private fun buildChatOperationMeta(op: PlannedAiOperation): String = when (op.operationType) {
    AiOperationType.ADD_TRANSFER -> "${op.accountName ?: "Source"} → ${op.toAccountName ?: "Destination"} • ${formatDateShort(op.timestampEpochMs)}"
    AiOperationType.UPDATE_TRANSACTION -> buildList {
        op.targetTransactionType?.label?.let { add("Type → $it") }
        if (op.hasExplicitCategory && op.category.isNotBlank()) add("Cat → ${op.category}")
        if (op.hasExplicitAccount && !op.accountName.isNullOrBlank()) add("Acct → ${op.accountName}")
        if (op.hasExplicitToAccount && !op.toAccountName.isNullOrBlank()) add("To → ${op.toAccountName}")
        if (op.hasExplicitDateTime) add("Date → ${formatDateShort(op.timestampEpochMs)}")
        if (isEmpty()) add("Updates matched entry")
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
    AiOperationType.CREATE_ACCOUNT -> buildList {
        op.accountType?.label?.let { add(it) }
        op.creditLimit?.let { add("Limit ${it.toLong()}") }
        op.billingDay?.let { add("Due day $it") }
        op.statementDay?.let { add("Stmt day $it") }
    }.joinToString(" • ")
    AiOperationType.ADD_EMI -> buildList {
        op.accountName?.let { add(it) }
        op.tenureMonths?.let { add("${it}m") }
        op.monthlyInstallment?.let { add("${it.toLong()}/mo") }
    }.joinToString(" • ")
    AiOperationType.PAY_BILL -> "From ${op.toAccountName ?: "Bank"} → ${op.accountName ?: "Card"} • ${formatDateShort(op.timestampEpochMs)}"
    AiOperationType.DELETE_TRANSACTION -> "Removes matched transaction & adjusts balance"
    AiOperationType.DELETE_ACCOUNT -> "Permanently deletes ${op.accountName ?: "account"}"
    else -> "${op.accountName ?: "Cash"} • ${formatDateShort(op.timestampEpochMs)}"
}

/**
 * Lightweight markdown cleanup & bold formatting so assistant replies look crisp
 * without displaying raw `**`, `###`, or `*` characters.
 */
private fun formatAiReply(raw: String): AnnotatedString = buildAnnotatedString {
    val lines = raw.replace("\r\n", "\n").split("\n")
    lines.forEachIndexed { lineIdx, rawLine ->
        val trimmed = rawLine.trimStart()
        val isHeading = trimmed.startsWith("#")
        val cleanLine = when {
            isHeading -> trimmed.trimStart('#', ' ')
            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> "• " + trimmed.drop(2)
            else -> rawLine
        }.replace("`", "")

        if (isHeading) {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                append(cleanLine.replace("**", ""))
            }
        } else {
            var pos = 0
            while (pos < cleanLine.length) {
                val startBold = cleanLine.indexOf("**", pos)
                if (startBold < 0) {
                    append(cleanLine.substring(pos))
                    break
                }
                val endBold = cleanLine.indexOf("**", startBold + 2)
                if (endBold < 0) {
                    append(cleanLine.substring(pos).replace("**", ""))
                    break
                }
                append(cleanLine.substring(pos, startBold))
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(cleanLine.substring(startBold + 2, endBold))
                }
                pos = endBold + 2
            }
        }
        if (lineIdx < lines.lastIndex) append("\n")
    }
}
