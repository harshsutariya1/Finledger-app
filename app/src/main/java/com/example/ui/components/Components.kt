package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CallReceived
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RealEstateAgent
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AccountType
import com.example.ui.theme.ChartAmber
import com.example.ui.theme.ChartBlue
import com.example.ui.theme.ChartCoral
import com.example.ui.theme.ChartIndigo
import com.example.ui.theme.ChartLime
import com.example.ui.theme.ChartMint
import com.example.ui.theme.ChartOrange
import com.example.ui.theme.ChartPink
import com.example.ui.theme.ChartTeal
import com.example.ui.theme.ChartViolet
import com.example.ui.theme.FinBg
import com.example.ui.theme.FinBorder
import com.example.ui.theme.FinBorderSubtle
import com.example.ui.theme.FinMintGreen
import com.example.ui.theme.FinOnWhite
import com.example.ui.theme.FinSkyBlue
import com.example.ui.theme.FinSurface
import com.example.ui.theme.FinSurfaceElevated
import com.example.ui.theme.FinSurfaceMuted
import com.example.ui.theme.FinTextPrimary
import com.example.ui.theme.FinTextSecondary
import com.example.ui.theme.FinTextTertiary
import com.example.ui.theme.FinWhite

enum class AppTab(val label: String, val icon: ImageVector, val testTag: String) {
    HOME("Home", Icons.Rounded.Home, "nav_home"),
    ANALYSIS("Analysis", Icons.Rounded.BarChart, "nav_analysis"),
    ACCOUNTS("Accounts", Icons.Rounded.AccountBalance, "nav_accounts"),
    MORE("More", Icons.Rounded.MoreHoriz, "nav_more")
}

@Composable
fun FinCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = FinSurfaceElevated,
    contentColor: Color = FinTextPrimary,
    borderColor: Color = FinBorder
) {
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.size(40.dp),
            shape = CircleShape,
            color = containerColor,
            border = BorderStroke(1.dp, borderColor)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = contentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
fun <T> SegmentedPillBar(
    items: List<T>,
    selectedItem: T,
    labelProvider: (T) -> String,
    onItemSelected: (T) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "segment"
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = FinSurface,
        border = BorderStroke(1.dp, FinBorderSubtle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                val selected = item == selectedItem
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(if (selected) FinSurfaceMuted else Color.Transparent)
                        .then(
                            if (selected) Modifier.border(1.dp, FinBorder, RoundedCornerShape(24.dp))
                            else Modifier
                        )
                        .clickable { onItemSelected(item) }
                        .testTag("${testTagPrefix}_${labelProvider(item).lowercase().replace(" ", "_")}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = labelProvider(item),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (selected) FinTextPrimary else FinTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun FinBottomNavBar(
    currentTab: AppTab,
    onTabSelected: (AppTab) -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .background(FinSurface)
            .border(width = 0.5.dp, color = FinBorderSubtle)
            .windowInsetsPadding(WindowInsets.navigationBars)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavBarItem(
                tab = AppTab.HOME,
                selected = currentTab == AppTab.HOME,
                onClick = { onTabSelected(AppTab.HOME) },
                modifier = Modifier.weight(1f)
            )
            NavBarItem(
                tab = AppTab.ANALYSIS,
                selected = currentTab == AppTab.ANALYSIS,
                onClick = { onTabSelected(AppTab.ANALYSIS) },
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.weight(0.95f))
            NavBarItem(
                tab = AppTab.ACCOUNTS,
                selected = currentTab == AppTab.ACCOUNTS,
                onClick = { onTabSelected(AppTab.ACCOUNTS) },
                modifier = Modifier.weight(1f)
            )
            NavBarItem(
                tab = AppTab.MORE,
                selected = currentTab == AppTab.MORE,
                onClick = { onTabSelected(AppTab.MORE) },
                modifier = Modifier.weight(1f)
            )
        }

        // Overlapping central white '+' FAB matching Screenshots 3 & 5
        Surface(
            onClick = onAddClick,
            shape = CircleShape,
            color = FinWhite,
            shadowElevation = 8.dp,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (-22).dp)
                .size(60.dp)
                .testTag("fab_add_transaction")
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Add transaction",
                    tint = FinOnWhite,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
    }
}

@Composable
private fun NavBarItem(
    tab: AppTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .height(56.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .testTag(tab.testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = tab.label,
            tint = if (selected) FinWhite else FinTextTertiary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = tab.label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) FinWhite else FinTextTertiary,
            maxLines = 1
        )
    }
}

@Composable
fun EmptyLedgerCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = FinSurface,
        border = BorderStroke(1.dp, FinBorderSubtle)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(FinSurfaceMuted),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = FinTextSecondary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = FinTextPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = FinTextSecondary
            )
            if (actionLabel != null && onAction != null) {
                Spacer(modifier = Modifier.height(16.dp))
                Surface(
                    onClick = onAction,
                    shape = RoundedCornerShape(24.dp),
                    color = FinWhite
                ) {
                    Text(
                        text = actionLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = FinOnWhite,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

fun categoryIcon(category: String): ImageVector = when (category.lowercase()) {
    "shopping" -> Icons.Rounded.ShoppingCart
    "food & dining", "food" -> Icons.Rounded.Restaurant
    "groceries" -> Icons.Rounded.ShoppingBag
    "transport" -> Icons.Rounded.DirectionsCar
    "fuel" -> Icons.Rounded.LocalGasStation
    "bills & utilities", "bills", "credit card bill" -> Icons.AutoMirrored.Rounded.ReceiptLong
    "rent" -> Icons.Rounded.Home
    "loan emi", "loan received" -> Icons.Rounded.RealEstateAgent
    "credit card emi" -> Icons.Rounded.CreditCard
    "card fees & interest" -> Icons.Rounded.Bolt
    "recharge" -> Icons.Rounded.PhoneAndroid
    "entertainment" -> Icons.Rounded.Movie
    "health" -> Icons.Rounded.LocalHospital
    "travel" -> Icons.Rounded.Flight
    "education" -> Icons.Rounded.School
    "subscriptions" -> Icons.Rounded.Subscriptions
    "lending", "repayment received" -> Icons.Rounded.Handshake
    "salary" -> Icons.Rounded.Payments
    "freelance" -> Icons.Rounded.Work
    "business" -> Icons.Rounded.Storefront
    "investments" -> Icons.AutoMirrored.Rounded.TrendingUp
    "gift" -> Icons.Rounded.CardGiftcard
    "refund", "cashback" -> Icons.Rounded.Replay
    "transfer" -> Icons.Rounded.SwapHoriz
    "balance adjustment" -> Icons.Rounded.Tune
    else -> Icons.Rounded.Category
}

fun categoryColor(category: String, indexFallback: Int = 0): Color = when (category.lowercase()) {
    "shopping" -> ChartBlue
    "food & dining", "food" -> ChartCoral
    "groceries" -> ChartMint
    "transport" -> ChartAmber
    "fuel" -> ChartOrange
    "bills & utilities", "bills", "credit card bill" -> ChartViolet
    "rent" -> ChartIndigo
    "loan emi", "credit card emi" -> ChartCoral
    "card fees & interest" -> ChartOrange
    "recharge" -> ChartTeal
    "entertainment" -> ChartPink
    "health" -> ChartOrange
    "travel" -> ChartTeal
    "education" -> ChartIndigo
    "subscriptions" -> ChartLime
    "lending", "repayment received" -> ChartTeal
    "loan received" -> ChartAmber
    "salary" -> ChartMint
    "freelance" -> ChartBlue
    "business" -> ChartAmber
    "investments" -> ChartViolet
    "gift" -> ChartPink
    "refund", "cashback" -> ChartTeal
    "transfer" -> FinSkyBlue
    "balance adjustment" -> FinTextSecondary
    else -> listOf(
        ChartBlue, ChartMint, ChartCoral, ChartViolet,
        ChartAmber, ChartTeal, ChartPink, ChartIndigo
    )[indexFallback % 8]
}

fun accountTypeIcon(type: AccountType): ImageVector = when (type) {
    AccountType.CASH -> Icons.Rounded.Payments
    AccountType.BANK_ACCOUNT -> Icons.Rounded.AccountBalance
    AccountType.WALLET -> Icons.Rounded.AccountBalanceWallet
    AccountType.CREDIT_CARD -> Icons.Rounded.CreditCard
    AccountType.LOAN -> Icons.Rounded.RealEstateAgent
    AccountType.BORROWED -> Icons.Rounded.CallReceived
    AccountType.LENT -> Icons.Rounded.Handshake
}

fun accountTypeColor(type: AccountType): Color = when (type) {
    AccountType.CASH -> FinMintGreen
    AccountType.BANK_ACCOUNT -> FinSkyBlue
    AccountType.WALLET -> ChartAmber
    AccountType.CREDIT_CARD -> ChartViolet
    AccountType.LOAN -> ChartCoral
    AccountType.BORROWED -> ChartOrange
    AccountType.LENT -> ChartTeal
}
