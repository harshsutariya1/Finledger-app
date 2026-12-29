package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.TransactionRecord
import com.example.data.TransactionType
import com.example.data.formatDateFull
import com.example.data.formatMoney
import com.example.data.formatTime12h
import com.example.data.isSafeLocalAttachmentUri
import com.example.ui.components.FinCircleIconButton
import com.example.ui.components.categoryColor
import com.example.ui.components.categoryIcon
import com.example.ui.components.finPressScale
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
import com.example.ui.theme.FinViolet
import com.example.ui.theme.FinVioletBg
import com.example.ui.theme.FinWhite

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDetailSheet(
    tx: TransactionRecord,
    currencySymbol: String,
    showBalance: Boolean,
    onDismiss: () -> Unit,
    onEdit: (TransactionRecord) -> Unit,
    onCopy: (TransactionRecord) -> Unit = {},
    onDelete: (TransactionRecord) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showConfirmDelete by remember { mutableStateOf(false) }

    val catTint = categoryColor(tx.category)
    val typeColor = when (tx.transactionType) {
        TransactionType.EXPENSE -> FinCoralRed
        TransactionType.INCOME -> FinMintGreen
        TransactionType.TRANSFER -> FinSkyBlue
        TransactionType.ADJUSTMENT -> if (tx.isCreditEntry) FinMintGreen else FinCoralRed
    }
    val typeBg = when (tx.transactionType) {
        TransactionType.EXPENSE -> FinCoralRedDim
        TransactionType.INCOME -> FinMintGreenDim
        TransactionType.TRANSFER -> FinSkyBlueDim
        TransactionType.ADJUSTMENT -> if (tx.isCreditEntry) FinMintGreenDim else FinCoralRedDim
    }
    val prefix = when (tx.transactionType) {
        TransactionType.EXPENSE -> "-"
        TransactionType.INCOME -> "+"
        TransactionType.ADJUSTMENT -> if (tx.isCreditEntry) "+" else "-"
        TransactionType.TRANSFER -> ""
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
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 20.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Transaction details",
                    style = MaterialTheme.typography.titleLarge,
                    color = FinTextPrimary
                )
                FinCircleIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close details",
                    onClick = onDismiss,
                    modifier = Modifier.testTag("tx_detail_close")
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Hero Summary Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = FinBg,
                border = BorderStroke(1.dp, FinBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(catTint.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = categoryIcon(tx.category),
                            contentDescription = null,
                            tint = catTint,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = typeBg
                        ) {
                            Text(
                                text = tx.transactionType.label.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = typeColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        if (!tx.recurringId.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = FinVioletBg
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Repeat,
                                        contentDescription = null,
                                        tint = FinViolet,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "AUTO-POSTED",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = FinViolet
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (showBalance) "$prefix${formatMoney(tx.amount, currencySymbol)}" else "$currencySymbol•••••",
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = typeColor
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tx.note?.ifBlank { tx.category } ?: tx.category,
                        style = MaterialTheme.typography.titleMedium,
                        color = FinTextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Structured Metadata Card
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = FinSurfaceElevated,
                border = BorderStroke(1.dp, FinBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    DetailRow(
                        icon = Icons.Rounded.CalendarMonth,
                        label = "Date & Time",
                        value = "${formatDateFull(tx.timestampEpochMs)} • ${formatTime12h(tx.timestampEpochMs)}"
                    )
                    DetailDivider()
                    DetailRow(
                        icon = Icons.Rounded.AccountBalance,
                        label = if (tx.transactionType == TransactionType.TRANSFER) "Accounts" else "Account",
                        value = if (tx.transactionType == TransactionType.TRANSFER) {
                            "${tx.accountName} → ${tx.toAccountName.orEmpty()}"
                        } else {
                            tx.accountName
                        }
                    )
                    DetailDivider()
                    DetailRow(
                        icon = Icons.Rounded.Category,
                        label = "Category",
                        value = tx.category
                    )
                    if (!tx.paymentModeLabel.isNullOrBlank()) {
                        DetailDivider()
                        DetailRow(
                            icon = Icons.Rounded.Payments,
                            label = "Payment Mode",
                            value = tx.paymentModeLabel
                        )
                    }
                    if (!tx.note.isNullOrBlank()) {
                        DetailDivider()
                        DetailRow(
                            icon = Icons.AutoMirrored.Rounded.Notes,
                            label = "Note",
                            value = tx.note
                        )
                    }
                    if (!tx.recurringId.isNullOrBlank()) {
                        DetailDivider()
                        DetailRow(
                            icon = Icons.Rounded.Repeat,
                            label = "Schedule",
                            value = "Recurring auto-posted entry"
                        )
                    }
                }
            }

            if (isSafeLocalAttachmentUri(tx.attachmentUri)) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Attachment",
                    style = MaterialTheme.typography.labelLarge,
                    color = FinTextSecondary
                )
                Spacer(modifier = Modifier.height(8.dp))
                AsyncImage(
                    model = tx.attachmentUri,
                    contentDescription = "Receipt attachment",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(180.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(1.dp, FinBorder, RoundedCornerShape(18.dp))
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            if (tx.transactionType != TransactionType.ADJUSTMENT) {
                val copyInteraction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                OutlinedButton(
                    onClick = { onCopy(tx) },
                    interactionSource = copyInteraction,
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = FinSkyBlueDim,
                        contentColor = FinSkyBlue
                    ),
                    border = BorderStroke(1.dp, FinSkyBlue.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .finPressScale(copyInteraction, pressedScale = 0.97f)
                        .testTag("tx_detail_copy_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        tint = FinSkyBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Copy transaction",
                        color = FinSkyBlue,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
            }

            // Primary Action Row: Delete + Edit
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { showConfirmDelete = true },
                    shape = RoundedCornerShape(24.dp),
                    border = BorderStroke(1.dp, FinCoralRed.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("tx_detail_delete_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = FinCoralRed,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Delete", color = FinCoralRed, fontWeight = FontWeight.SemiBold)
                }

                Button(
                    onClick = { onEdit(tx) },
                    shape = RoundedCornerShape(24.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = FinWhite,
                        contentColor = FinOnWhite
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                        .testTag("tx_detail_edit_btn")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Edit", fontWeight = FontWeight.Bold)
                }
            }
        }
    }

    if (showConfirmDelete) {
        AlertDialog(
            onDismissRequest = { showConfirmDelete = false },
            containerColor = FinSurfaceElevated,
            title = { Text("Delete transaction?", color = FinTextPrimary) },
            text = {
                Text(
                    "Remove this ${formatMoney(tx.amount, currencySymbol)} ${tx.transactionType.label.lowercase()} entry? Account balances will update automatically.",
                    color = FinTextSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmDelete = false
                        onDelete(tx)
                        onDismiss()
                    }
                ) {
                    Text("Delete", color = FinCoralRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmDelete = false }) {
                    Text("Cancel", color = FinTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun DetailRow(
    icon: ImageVector,
    label: String,
    value: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(FinSurfaceMuted),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = FinSkyBlue,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = FinTextSecondary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = FinTextPrimary
            )
        }
    }
}

@Composable
private fun DetailDivider() {
    HorizontalDivider(
        color = FinBorderSubtle,
        thickness = 0.75.dp,
        modifier = Modifier.padding(vertical = 12.dp)
    )
}
