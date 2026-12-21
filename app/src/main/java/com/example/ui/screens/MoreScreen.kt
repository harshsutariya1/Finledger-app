package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.data.SUPPORTED_CURRENCIES
import com.example.data.TransactionRecord
import com.example.data.UserProfile
import com.example.data.formatMoney
import com.example.data.onGoogleSignInClicked
import com.example.data.shareCsvExport
import com.example.ui.theme.FinBg
import com.example.ui.theme.FinBorder
import com.example.ui.theme.FinBorderSubtle
import com.example.ui.theme.FinCoralRed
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

@Composable
fun MoreScreen(
    isSignedIn: Boolean,
    displayName: String?,
    email: String?,
    photoUrl: String?,
    profile: UserProfile?,
    transactions: List<TransactionRecord>,
    onSignInSuccess: () -> Unit,
    onUpdateCurrency: (String) -> Unit,
    onToggleShowBalance: (Boolean) -> Unit,
    onUpdateBudget: (Double) -> Unit,
    onOpenAiChat: () -> Unit,
    onOpenPaytmImport: () -> Unit,
    onSignOut: () -> Unit,
    contentPadding: PaddingValues
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val currency = profile?.currencySymbol ?: "₹"
    val showBalance = profile?.showBalance ?: true
    val budget = profile?.monthlyBudget ?: 0.0

    var showBudgetDialog by remember { mutableStateOf(false) }
    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(FinBg),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding() + 14.dp,
            bottom = contentPadding.calculateBottomPadding() + 100.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "More",
                style = MaterialTheme.typography.headlineLarge,
                color = FinTextPrimary
            )
        }

        // Profile / Guest Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = FinSurface,
                border = BorderStroke(1.dp, FinBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (isSignedIn) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!photoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = photoUrl,
                                contentDescription = "Profile photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(FinSkyBlueDim),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = (displayName?.firstOrNull() ?: email?.firstOrNull() ?: 'U').uppercase(),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = FinSkyBlue
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = displayName?.ifBlank { "FinLedger User" } ?: "FinLedger User",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = FinTextPrimary
                            )
                            if (!email.isNullOrBlank()) {
                                Text(
                                    text = email,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FinTextSecondary
                                )
                            }
                        }
                    }
                } else {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(FinSkyBlueDim),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CloudUpload,
                                    contentDescription = null,
                                    tint = FinSkyBlue,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Local Mode",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = FinTextPrimary
                                )
                                Text(
                                    text = "Sign in with Google to save local data to the cloud.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = FinTextSecondary
                                )
                            }
                        }
                        if (!authError.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(authError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = FinCoralRed)
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                authError = null
                                isSigningIn = true
                                onGoogleSignInClicked(
                                    context = context,
                                    credentialManager = credentialManager,
                                    onAuthSuccess = {
                                        isSigningIn = false
                                        onSignInSuccess()
                                    },
                                    onAuthError = { msg ->
                                        isSigningIn = false
                                        authError = msg
                                    },
                                    scope = scope,
                                    onAuthCancelled = { isSigningIn = false }
                                )
                            },
                            enabled = !isSigningIn,
                            shape = RoundedCornerShape(24.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FinWhite,
                                contentColor = FinOnWhite
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("more_google_signin_btn")
                        ) {
                            if (isSigningIn) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = FinOnWhite,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text("Sign in with Google", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Preferences Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = FinSurface,
                border = BorderStroke(1.dp, FinBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.CurrencyExchange,
                            contentDescription = null,
                            tint = FinSkyBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Currency",
                            style = MaterialTheme.typography.titleMedium,
                            color = FinTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            SUPPORTED_CURRENCIES.forEach { sym ->
                                val selected = sym == currency
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable { onUpdateCurrency(sym) }
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (selected) FinWhite else FinSurfaceMuted,
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = sym,
                                                fontWeight = FontWeight.Bold,
                                                color = if (selected) FinOnWhite else FinTextPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(
                        color = FinBorderSubtle,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(vertical = 14.dp)
                    )

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Visibility,
                            contentDescription = null,
                            tint = FinSkyBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Show account balances",
                            style = MaterialTheme.typography.titleMedium,
                            color = FinTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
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

                    HorizontalDivider(
                        color = FinBorderSubtle,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(vertical = 14.dp)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { showBudgetDialog = true }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AccountBalanceWallet,
                            contentDescription = null,
                            tint = FinSkyBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Monthly spending budget",
                            style = MaterialTheme.typography.titleMedium,
                            color = FinTextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = if (budget > 0.0) formatMoney(budget, currency) else "Set",
                            style = MaterialTheme.typography.titleSmall,
                            color = FinSkyBlue
                        )
                    }
                }
            }
        }

        // Data & Tools Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = FinSurface,
                border = BorderStroke(1.dp, FinBorderSubtle),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenAiChat)
                            .padding(vertical = 6.dp)
                            .testTag("more_ai_chat"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(FinVioletBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = FinViolet,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "AI Finance Chat",
                                style = MaterialTheme.typography.titleMedium,
                                color = FinTextPrimary
                            )
                            Text(
                                text = "Ask questions about all your transactions",
                                style = MaterialTheme.typography.bodySmall,
                                color = FinTextSecondary
                            )
                        }
                    }

                    HorizontalDivider(
                        color = FinBorderSubtle,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(onClick = onOpenPaytmImport)
                            .padding(vertical = 6.dp)
                            .testTag("more_import_paytm"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(FinSkyBlueDim),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.UploadFile,
                                contentDescription = null,
                                tint = FinSkyBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Import Paytm Statement (PDF)",
                                style = MaterialTheme.typography.titleMedium,
                                color = FinTextPrimary
                            )
                            Text(
                                text = "Detect linked banks & preview transactions",
                                style = MaterialTheme.typography.bodySmall,
                                color = FinTextSecondary
                            )
                        }
                    }

                    HorizontalDivider(
                        color = FinBorderSubtle,
                        thickness = 0.5.dp,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                shareCsvExport(context, transactions, "All Time", currency)
                            }
                            .padding(vertical = 6.dp)
                            .testTag("more_export_csv"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(FinSkyBlueDim),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = null,
                                tint = FinSkyBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Export transactions (CSV)",
                                style = MaterialTheme.typography.titleMedium,
                                color = FinTextPrimary
                            )
                            Text(
                                text = "${transactions.size} logged entries ready to share",
                                style = MaterialTheme.typography.bodySmall,
                                color = FinTextSecondary
                            )
                        }
                    }
                }
            }
        }

        // Sign Out Card (only when signed in)
        if (isSignedIn) {
            item {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = FinSurface,
                    border = BorderStroke(1.dp, FinCoralRed.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .clickable(onClick = onSignOut)
                            .padding(16.dp)
                            .testTag("sign_out_btn"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = null,
                            tint = FinCoralRed,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Sign out",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = FinCoralRed
                        )
                    }
                }
            }
        }
    }

    if (showBudgetDialog) {
        var budgetText by remember {
            mutableStateOf(
                if (budget > 0.0) {
                    if (budget % 1.0 == 0.0) budget.toLong().toString() else budget.toString()
                } else ""
            )
        }
        var budgetError by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showBudgetDialog = false },
            containerColor = FinSurfaceElevated,
            title = { Text("Monthly spending budget", color = FinTextPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = budgetText,
                        onValueChange = {
                            if (it.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                                budgetText = it
                                budgetError = null
                            }
                        },
                        label = { Text("Budget amount ($currency)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = FinSkyBlue,
                            unfocusedBorderColor = FinBorder,
                            focusedTextColor = FinTextPrimary,
                            unfocusedTextColor = FinTextPrimary,
                            focusedContainerColor = FinBg,
                            unfocusedContainerColor = FinBg
                        )
                    )
                    if (!budgetError.isNullOrBlank()) {
                        Text(
                            text = budgetError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = FinCoralRed
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = budgetText.trim()
                        val parsed = if (trimmed.isEmpty()) 0.0 else trimmed.toDoubleOrNull()
                        if (parsed == null || !parsed.isFinite() || parsed < 0.0 || parsed > 1_000_000_000.0) {
                            budgetError = "Enter a valid budget between 0 and 1,000,000,000."
                            return@TextButton
                        }
                        onUpdateBudget(parsed)
                        showBudgetDialog = false
                    }
                ) {
                    Text("Save", color = FinWhite, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBudgetDialog = false }) {
                    Text("Cancel", color = FinTextSecondary)
                }
            }
        )
    }
}
