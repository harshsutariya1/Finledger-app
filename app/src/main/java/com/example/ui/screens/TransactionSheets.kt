package com.example.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
import com.example.ui.theme.FinWhite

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
    transactionType: com.example.data.TransactionType = com.example.data.TransactionType.EXPENSE,
    recentCategories: List<String> = emptyList(),
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }

    val quickPicks = remember(recentCategories, categories) {
        val defaults = if (transactionType == com.example.data.TransactionType.INCOME) {
            listOf("Salary", "Freelance", "Bonus", "Interest", "Refund", "Cashback & Rewards")
        } else {
            listOf("Food & Dining", "Groceries", "Shopping", "Transport", "Bills & Utilities", "Subscriptions", "Fuel")
        }
        (recentCategories + defaults).distinct().filter { it in categories }.take(6)
    }

    val groupedCategories = remember(transactionType, categories, searchQuery) {
        val allGroups = com.example.data.categoryGroupsFor(transactionType)
        val assigned = allGroups.flatMap { it.categories }.toSet()
        val extras = categories.filter { it !in assigned }
        val baseGroups = if (extras.isNotEmpty()) {
            allGroups + com.example.data.CategoryGroup("More", extras)
        } else allGroups

        baseGroups.mapNotNull { group ->
            val filtered = group.categories.filter { cat ->
                cat in categories && com.example.data.matchesCategoryQuery(cat, searchQuery)
            }
            if (filtered.isEmpty()) null else group.title to filtered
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
                Column {
                    Text(
                        "Choose category",
                        style = MaterialTheme.typography.headlineMedium,
                        color = FinTextPrimary
                    )
                    Text(
                        text = "Search by name or merchant (e.g. ${if (transactionType == com.example.data.TransactionType.INCOME) "paycheck, dividend" else "swiggy, uber, netflix"})",
                        style = MaterialTheme.typography.bodySmall,
                        color = FinTextSecondary
                    )
                }
                FinCircleIconButton(
                    icon = Icons.Rounded.Close,
                    contentDescription = "Close",
                    onClick = onDismiss
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            androidx.compose.material3.OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = if (transactionType == com.example.data.TransactionType.INCOME) "Search salary, refund, rent..." else "Search food, wifi, cab, netflix...",
                        color = com.example.ui.theme.FinTextTertiary
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = androidx.compose.material.icons.Icons.Rounded.Search,
                        contentDescription = null,
                        tint = FinTextSecondary
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        androidx.compose.material3.IconButton(onClick = { searchQuery = "" }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = FinTextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = FinSkyBlue,
                    unfocusedBorderColor = FinBorder,
                    focusedTextColor = FinTextPrimary,
                    unfocusedTextColor = FinTextPrimary,
                    focusedContainerColor = FinBg,
                    unfocusedContainerColor = FinBg
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("category_search_input")
            )

            Spacer(modifier = Modifier.height(14.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
            ) {
                if (searchQuery.isBlank() && quickPicks.isNotEmpty()) {
                    item(key = "quick_picks_header") {
                        Text(
                            text = if (recentCategories.isNotEmpty()) "RECENT & QUICK PICKS" else "POPULAR",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = FinSkyBlue
                        )
                    }
                    item(key = "quick_picks_row") {
                        androidx.compose.foundation.lazy.LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(quickPicks, key = { "quick_$it" }) { cat ->
                                val selected = cat == selectedCategory
                                val tint = categoryColor(cat)
                                Surface(
                                    onClick = { onSelect(cat) },
                                    shape = RoundedCornerShape(22.dp),
                                    color = if (selected) tint.copy(alpha = 0.2f) else FinSurfaceElevated,
                                    border = BorderStroke(1.dp, if (selected) tint else FinBorderSubtle),
                                    modifier = Modifier.testTag("category_quick_${cat.lowercase().replace(" ", "_")}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = categoryIcon(cat),
                                            contentDescription = null,
                                            tint = tint,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = cat,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) FinTextPrimary else FinTextSecondary,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item(key = "quick_spacer") {
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                }

                if (groupedCategories.isEmpty()) {
                    item(key = "no_matches") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = androidx.compose.material.icons.Icons.Rounded.SearchOff,
                                contentDescription = null,
                                tint = FinTextSecondary,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "No matching categories for \"$searchQuery\"",
                                style = MaterialTheme.typography.titleSmall,
                                color = FinTextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Try a simpler word or clear the search.",
                                style = MaterialTheme.typography.bodySmall,
                                color = FinTextSecondary
                            )
                        }
                    }
                } else {
                    groupedCategories.forEach { (groupTitle, itemsInGroup) ->
                        item(key = "grp_hdr_$groupTitle") {
                            Text(
                                text = groupTitle.uppercase(),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = FinTextSecondary,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                        val rows = itemsInGroup.chunked(2)
                        items(rows.size, key = { idx -> "grp_${groupTitle}_row_$idx" }) { rowIdx ->
                            val pair = rows[rowIdx]
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                pair.forEach { cat ->
                                    val selected = cat == selectedCategory
                                    val tint = categoryColor(cat)
                                    Surface(
                                        onClick = { onSelect(cat) },
                                        shape = RoundedCornerShape(14.dp),
                                        color = if (selected) FinSurfaceMuted else FinSurfaceElevated,
                                        border = BorderStroke(
                                            width = if (selected) 1.5.dp else 1.dp,
                                            color = if (selected) FinSkyBlue else FinBorderSubtle
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("category_item_${cat.lowercase().replace(" ", "_")}")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(RoundedCornerShape(9.dp))
                                                    .background(tint.copy(alpha = 0.16f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = categoryIcon(cat),
                                                    contentDescription = null,
                                                    tint = tint,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = cat,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                color = FinTextPrimary,
                                                maxLines = 2,
                                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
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
