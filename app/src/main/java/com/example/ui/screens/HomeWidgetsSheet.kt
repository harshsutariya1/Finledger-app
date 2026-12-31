package com.example.ui.screens

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ui.theme.FinBorderSubtle
import com.example.ui.theme.FinCoralRed
import com.example.ui.theme.FinCoralRedDim
import com.example.ui.theme.FinMintGreen
import com.example.ui.theme.FinOnWhite
import com.example.ui.theme.FinSkyBlue
import com.example.ui.theme.FinSkyBlueDim
import com.example.ui.theme.FinSurface
import com.example.ui.theme.FinSurfaceElevated
import com.example.ui.theme.FinTextPrimary
import com.example.ui.theme.FinTextSecondary
import com.example.ui.theme.FinViolet
import com.example.ui.theme.FinVioletBg
import com.example.ui.theme.FinWhite
import com.example.widget.DailyPulseWidgetProvider
import com.example.widget.QuickActionsWidgetProvider
import com.example.widget.SnapshotWidgetProvider
import com.example.widget.UpcomingBillsWidgetProvider
import com.example.widget.WidgetDataStore

private data class WidgetCatalogItem(
    val title: String,
    val sizeBadge: String,
    val description: String,
    val icon: ImageVector,
    val tint: Color,
    val bgTint: Color,
    val providerClass: Class<*>
)

private val WIDGET_CATALOG = listOf(
    WidgetCatalogItem(
        title = "FinLedger Overview",
        sizeBadge = "4×2",
        description = "Balance, monthly spending vs. income, budget bar, eye toggle & quick actions.",
        icon = Icons.Rounded.AccountBalanceWallet,
        tint = FinSkyBlue,
        bgTint = FinSkyBlueDim,
        providerClass = SnapshotWidgetProvider::class.java
    ),
    WidgetCatalogItem(
        title = "Quick Log Bar",
        sizeBadge = "4×1",
        description = "One-tap Expense, Income, Transfer & AI Voice entry with today's spend.",
        icon = Icons.Rounded.Bolt,
        tint = FinViolet,
        bgTint = FinVioletBg,
        providerClass = QuickActionsWidgetProvider::class.java
    ),
    WidgetCatalogItem(
        title = "Today & Budget",
        sizeBadge = "2×2",
        description = "Compact glance of today's spend, budget remaining, privacy toggle & log buttons.",
        icon = Icons.Rounded.Today,
        tint = FinCoralRed,
        bgTint = FinCoralRedDim,
        providerClass = DailyPulseWidgetProvider::class.java
    ),
    WidgetCatalogItem(
        title = "Upcoming Bills",
        sizeBadge = "4×2",
        description = "Next 3 credit card bills & recurring entries with due dates and amounts.",
        icon = Icons.Rounded.CalendarMonth,
        tint = FinMintGreen,
        bgTint = Color(0xFF152922),
        providerClass = UpcomingBillsWidgetProvider::class.java
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeWidgetsSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = FinSurfaceElevated,
        contentColor = FinTextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column {
                Text(
                    text = "Home Screen Widgets",
                    style = MaterialTheme.typography.headlineSmall,
                    color = FinTextPrimary
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Tap Add to pin a widget to your home screen, or long-press your launcher → Widgets → FinLedger.",
                    style = MaterialTheme.typography.bodySmall,
                    color = FinTextSecondary
                )
            }

            WIDGET_CATALOG.forEach { item ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = FinSurface,
                    border = BorderStroke(1.dp, FinBorderSubtle),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(item.bgTint),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = null,
                                tint = item.tint,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = FinTextPrimary
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = item.bgTint
                                ) {
                                    Text(
                                        text = item.sizeBadge,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = item.tint,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = item.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = FinTextSecondary
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { requestPinWidget(context, item.providerClass, item.title) },
                            shape = RoundedCornerShape(20.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = FinWhite,
                                contentColor = FinOnWhite
                            ),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(2.dp))
                            Text(
                                text = "Add",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun requestPinWidget(context: Context, providerClass: Class<*>, label: String) {
    WidgetDataStore.refreshAllWidgets(context)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val manager = AppWidgetManager.getInstance(context)
        if (manager != null && manager.isRequestPinAppWidgetSupported) {
            val component = ComponentName(context, providerClass)
            val requested = runCatching {
                manager.requestPinAppWidget(component, null, null)
            }.getOrDefault(false)
            if (requested) return
        }
    }
    Toast.makeText(
        context,
        "Long-press your home screen → Widgets → FinLedger to add $label.",
        Toast.LENGTH_LONG
    ).show()
}
