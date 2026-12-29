package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CallReceived
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.CreditScore
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Elderly
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.LocalPharmacy
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.RealEstateAgent
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Theaters
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(48.dp)
            .finPressScale(interactionSource, pressedScale = 0.88f)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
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
    val selectedIndex = items.indexOf(selectedItem).coerceAtLeast(0)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        color = FinSurface,
        border = BorderStroke(1.dp, FinBorderSubtle)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp)
        ) {
            val count = items.size.coerceAtLeast(1)
            val gap = 2.dp
            val pillWidth = ((maxWidth - gap * (count - 1)) / count).coerceAtLeast(1.dp)
            val pillOffset by animateDpAsState(
                targetValue = (pillWidth + gap) * selectedIndex,
                animationSpec = FinMotion.springDp,
                label = "segment_pill_offset"
            )

            // Sliding active pill indicator
            Box(
                modifier = Modifier
                    .offset(x = pillOffset)
                    .width(pillWidth)
                    .height(40.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(FinSurfaceMuted)
                    .border(1.dp, FinBorder, RoundedCornerShape(24.dp))
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(gap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items.forEach { item ->
                    val selected = item == selectedItem
                    val textColor by animateColorAsState(
                        targetValue = if (selected) FinTextPrimary else FinTextSecondary,
                        animationSpec = tween(FinMotion.FAST_MS),
                        label = "segment_text_color"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .clickable { onItemSelected(item) }
                            .testTag("${testTagPrefix}_${labelProvider(item).lowercase().replace(" ", "_")}"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = labelProvider(item),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = textColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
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
        modifier = modifier.fillMaxWidth()
    ) {
        // Reserve 22.dp above the bar inside the same Box so the floating '+' button
        // stays strictly within parent layout bounds (reliable taps & unclipped shadow).
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 22.dp)
                .background(FinSurface)
                .windowInsetsPadding(WindowInsets.navigationBars)
        ) {
            HorizontalDivider(thickness = 0.5.dp, color = FinBorderSubtle)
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
        }

        // Overlapping central white '+' button sitting cleanly at TopCenter of outer Box
        val fabInteraction = remember { MutableInteractionSource() }
        Surface(
            onClick = onAddClick,
            interactionSource = fabInteraction,
            shape = CircleShape,
            color = FinWhite,
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, FinBg.copy(alpha = 0.12f)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(60.dp)
                .finPressScale(fabInteraction, pressedScale = 0.90f)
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
    val interactionSource = remember { MutableInteractionSource() }
    val tint by animateColorAsState(
        targetValue = if (selected) FinWhite else FinTextTertiary,
        animationSpec = tween(FinMotion.FAST_MS),
        label = "nav_tint"
    )
    val iconScale by animateFloatAsState(
        targetValue = if (selected) 1.14f else 1f,
        animationSpec = FinMotion.springBouncy,
        label = "nav_icon_scale"
    )
    val indicatorWidth by animateDpAsState(
        targetValue = if (selected) 20.dp else 0.dp,
        animationSpec = FinMotion.springDp,
        label = "nav_indicator_width"
    )

    Column(
        modifier = modifier
            .height(56.dp)
            .finPressScale(interactionSource, pressedScale = 0.92f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .testTag(tab.testTag),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = tab.icon,
            contentDescription = tab.label,
            tint = tint,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    scaleX = iconScale
                    scaleY = iconScale
                }
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = tab.label,
            style = MaterialTheme.typography.labelSmall,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = tint,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .width(indicatorWidth)
                .height(2.5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(FinWhite.copy(alpha = if (selected) 0.9f else 0f))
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
    "coffee & snacks", "coffee", "snacks" -> Icons.Rounded.LocalCafe
    "transport" -> Icons.Rounded.DirectionsCar
    "fuel" -> Icons.Rounded.LocalGasStation
    "parking & tolls", "parking", "tolls" -> Icons.Rounded.LocalParking
    "bills & utilities", "bills", "credit card bill" -> Icons.AutoMirrored.Rounded.ReceiptLong
    "rent", "rental income" -> Icons.Rounded.Home
    "home maintenance", "maintenance" -> Icons.Rounded.Build
    "loan emi", "loan received" -> Icons.Rounded.RealEstateAgent
    "credit card emi" -> Icons.Rounded.CreditCard
    "card fees & interest" -> Icons.Rounded.Bolt
    "insurance", "insurance payout" -> Icons.Rounded.HealthAndSafety
    "taxes", "tax" -> Icons.Rounded.Gavel
    "recharge" -> Icons.Rounded.PhoneAndroid
    "entertainment" -> Icons.Rounded.Movie
    "movies & events", "movies", "events" -> Icons.Rounded.Theaters
    "gaming", "games" -> Icons.Rounded.SportsEsports
    "health", "health & medical" -> Icons.Rounded.LocalHospital
    "pharmacy", "medicine" -> Icons.Rounded.LocalPharmacy
    "fitness & gym", "fitness", "gym" -> Icons.Rounded.FitnessCenter
    "personal care", "salon", "beauty" -> Icons.Rounded.Spa
    "clothing", "clothes", "apparel" -> Icons.Rounded.Checkroom
    "electronics", "gadgets" -> Icons.Rounded.Devices
    "travel" -> Icons.Rounded.Flight
    "hotels & flights", "hotels", "flights" -> Icons.Rounded.Hotel
    "education", "scholarship" -> Icons.Rounded.School
    "books & stationery", "books" -> Icons.Rounded.MenuBook
    "kids & family", "kids" -> Icons.Rounded.FamilyRestroom
    "pets", "pet care" -> Icons.Rounded.Pets
    "gifts & charity", "charity", "donation" -> Icons.Rounded.VolunteerActivism
    "subscriptions" -> Icons.Rounded.Subscriptions
    "lending", "repayment received" -> Icons.Rounded.Handshake
    "business expense", "business", "business income" -> Icons.Rounded.Storefront
    "legal & professional", "legal" -> Icons.Rounded.Gavel
    "salary" -> Icons.Rounded.Payments
    "bonus", "commission & tips" -> Icons.Rounded.WorkspacePremium
    "freelance" -> Icons.Rounded.Work
    "dividends", "interest", "capital gains" -> Icons.Rounded.Percent
    "investments", "investments & sip" -> Icons.AutoMirrored.Rounded.TrendingUp
    "pension" -> Icons.Rounded.Elderly
    "government benefit" -> Icons.Rounded.AccountBalance
    "asset sale" -> Icons.Rounded.Sell
    "gift" -> Icons.Rounded.CardGiftcard
    "refund" -> Icons.Rounded.Replay
    "cashback", "cashback & rewards" -> Icons.Rounded.Redeem
    "transfer", "self transfer", "wallet top-up" -> Icons.Rounded.SwapHoriz
    "balance adjustment" -> Icons.Rounded.Tune
    else -> Icons.Rounded.Category
}

fun categoryColor(category: String, indexFallback: Int = 0): Color = when (category.lowercase()) {
    "shopping" -> ChartBlue
    "food & dining", "food" -> ChartCoral
    "groceries" -> ChartMint
    "coffee & snacks", "coffee", "snacks" -> ChartAmber
    "transport" -> ChartAmber
    "fuel" -> ChartOrange
    "parking & tolls", "parking", "tolls" -> ChartIndigo
    "bills & utilities", "bills", "credit card bill" -> ChartViolet
    "rent", "rental income" -> ChartIndigo
    "home maintenance", "maintenance" -> ChartOrange
    "loan emi", "credit card emi" -> ChartCoral
    "card fees & interest" -> ChartOrange
    "insurance", "insurance payout" -> ChartTeal
    "taxes", "tax" -> ChartCoral
    "recharge" -> ChartTeal
    "entertainment", "movies & events" -> ChartPink
    "gaming" -> ChartViolet
    "health", "health & medical" -> ChartOrange
    "pharmacy" -> ChartCoral
    "fitness & gym" -> ChartMint
    "personal care" -> ChartPink
    "clothing" -> ChartViolet
    "electronics" -> ChartBlue
    "travel", "hotels & flights" -> ChartTeal
    "education", "books & stationery" -> ChartIndigo
    "kids & family" -> ChartPink
    "pets" -> ChartAmber
    "gifts & charity" -> ChartPink
    "subscriptions" -> ChartLime
    "lending", "repayment received" -> ChartTeal
    "loan received" -> ChartAmber
    "business expense" -> ChartOrange
    "legal & professional" -> ChartIndigo
    "salary" -> ChartMint
    "bonus", "commission & tips" -> ChartLime
    "freelance" -> ChartBlue
    "business", "business income" -> ChartAmber
    "dividends", "interest", "capital gains" -> ChartTeal
    "investments", "investments & sip" -> ChartViolet
    "pension", "scholarship", "government benefit" -> ChartBlue
    "asset sale" -> ChartAmber
    "gift" -> ChartPink
    "refund", "cashback", "cashback & rewards" -> ChartTeal
    "transfer", "self transfer", "wallet top-up" -> FinSkyBlue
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
    AccountType.CREDIT_LINE -> Icons.Rounded.CreditScore
    AccountType.LOAN -> Icons.Rounded.RealEstateAgent
    AccountType.BORROWED -> Icons.Rounded.CallReceived
    AccountType.LENT -> Icons.Rounded.Handshake
}

fun accountTypeColor(type: AccountType): Color = when (type) {
    AccountType.CASH -> FinMintGreen
    AccountType.BANK_ACCOUNT -> FinSkyBlue
    AccountType.WALLET -> ChartAmber
    AccountType.CREDIT_CARD -> ChartViolet
    AccountType.CREDIT_LINE -> ChartPink
    AccountType.LOAN -> ChartCoral
    AccountType.BORROWED -> ChartOrange
    AccountType.LENT -> ChartTeal
}
