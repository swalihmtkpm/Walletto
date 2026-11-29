package com.walletto.mt.presentation.wallets

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.walletto.mt.core.database.WalletEntity
import com.walletto.mt.core.design.AmountText
import com.walletto.mt.core.design.ColorPickerRow
import com.walletto.mt.core.design.IconCatalog
import com.walletto.mt.core.design.IconPickerRow
import com.walletto.mt.core.design.SectionHeader
import com.walletto.mt.core.design.SubScreenTopBar
import com.walletto.mt.core.design.WallettoCard
import com.walletto.mt.core.design.WallettoColors
import com.walletto.mt.core.design.WallettoThemeTokens
import com.walletto.mt.core.localization.LocalAppStrings
import com.walletto.mt.core.utils.CurrencyFormatter
import com.walletto.mt.presentation.WallettoUiState
import com.walletto.mt.presentation.dashboard.TransactionRowCard

@Composable
fun WalletsScreen(
    state: WallettoUiState,
    onBack: () -> Unit,
    onSaveWallet: (WalletEntity) -> Unit,
    onDeleteWallet: (WalletEntity) -> Unit,
    onTransferClick: () -> Unit
) {
    val s = LocalAppStrings.current
    val hidden = state.preferences.hideBalances
    var showCreate by remember { mutableStateOf(false) }
    var editingWallet by remember { mutableStateOf<WalletEntity?>(null) }
    var deletingWallet by remember { mutableStateOf<WalletEntity?>(null) }
    var selectedWalletFilterId by remember { mutableStateOf<Long?>(null) }

    val walletMap = remember(state.wallets) { state.wallets.associateBy { it.id } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        SubScreenTopBar(
            title = s.wallets,
            subtitle = s.walletsSubtitle,
            onBack = onBack,
            actions = {
                IconButton(onClick = onTransferClick, modifier = Modifier.testTag("wallets_transfer_btn")) {
                    Icon(Icons.Filled.SwapHoriz, contentDescription = s.transferMoney, tint = WallettoColors.TransferBlue)
                }
                IconButton(onClick = { showCreate = true }, modifier = Modifier.testTag("add_wallet_btn")) {
                    Icon(Icons.Filled.Add, contentDescription = "Create Wallet", tint = WallettoColors.PrimaryGreen)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                WallettoCard {
                    Text(s.totalCombinedWalletBalance, style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                    Spacer(Modifier.height(6.dp))
                    AmountText(
                        amountPaise = state.snapshot.availableWalletBalancePaise,
                        hidden = hidden,
                        color = WallettoColors.PrimaryGreen,
                        fontSize = 26.sp
                    )
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = onTransferClick,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.SwapHoriz, contentDescription = null, tint = WallettoColors.TransferBlue)
                        Spacer(Modifier.width(8.dp))
                        Text(s.transferMoney)
                    }
                }
            }

            items(state.snapshot.walletSummaries, key = { it.wallet.id }) { ws ->
                val w = ws.wallet
                val color = IconCatalog.colorFromHex(w.colorHex)
                val isSelected = selectedWalletFilterId == w.id
                WallettoCard(
                    onClick = { selectedWalletFilterId = if (isSelected) null else w.id },
                    borderColor = if (isSelected) WallettoColors.PrimaryGreen else WallettoThemeTokens.colors.border
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier.size(44.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(IconCatalog.iconForKey(w.iconKey), contentDescription = w.name, tint = color, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(w.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            if (w.description.isNotBlank()) {
                                Text(w.description, style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText, maxLines = 1)
                            }
                        }
                        IconButton(onClick = { editingWallet = w }) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit Wallet", modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { deletingWallet = w }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete Wallet", tint = WallettoColors.NegativeRed, modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column {
                            Text("Balance", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                            AmountText(ws.balancePaise, hidden = hidden, fontSize = 18.sp)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Total In", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                            AmountText(ws.totalInPaise, hidden = hidden, color = WallettoColors.PositiveGreen, fontSize = 13.sp, dropZeroDecimals = true)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Total Out", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                            AmountText(ws.totalOutPaise, hidden = hidden, color = WallettoColors.NegativeRed, fontSize = 13.sp, dropZeroDecimals = true)
                        }
                    }
                }
            }

            // Wallet transaction history
            val filteredTx = state.transactions.filter { tx ->
                selectedWalletFilterId == null || tx.walletId == selectedWalletFilterId || tx.targetWalletId == selectedWalletFilterId
            }
            item {
                val label = selectedWalletFilterId?.let { walletMap[it]?.name } ?: "All Wallets"
                SectionHeader("$label Activity (${filteredTx.size})")
            }
            items(filteredTx.take(20), key = { it.id }) { tx ->
                TransactionRowCard(
                    tx = tx,
                    walletName = walletMap[tx.walletId]?.name ?: "Wallet",
                    hidden = hidden,
                    onClick = {}
                )
            }
        }
    }

    if (showCreate || editingWallet != null) {
        var name by remember(editingWallet) { mutableStateOf(editingWallet?.name ?: "") }
        var initialText by remember(editingWallet) {
            mutableStateOf(editingWallet?.let { CurrencyFormatter.paiseToEditableRupees(it.initialBalancePaise) } ?: "0")
        }
        var desc by remember(editingWallet) { mutableStateOf(editingWallet?.description ?: "") }
        var iconKey by remember(editingWallet) { mutableStateOf(editingWallet?.iconKey ?: "wallet") }
        var colorHex by remember(editingWallet) { mutableStateOf(editingWallet?.colorHex ?: "#00B04F") }
        var err by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showCreate = false; editingWallet = null },
            title = { Text(if (editingWallet == null) "Create Wallet" else "Edit Wallet") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it; err = null }, label = { Text("Wallet Name *") }, singleLine = true)
                    OutlinedTextField(
                        value = initialText,
                        onValueChange = { initialText = it; err = null },
                        label = { Text("Initial Balance (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, singleLine = true)
                    IconPickerRow(iconKey) { iconKey = it }
                    ColorPickerRow(colorHex) { colorHex = it }
                    if (err != null) Text(err!!, color = WallettoColors.NegativeRed, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val initPaise = CurrencyFormatter.parseRupeesToPaise(initialText.ifBlank { "0" })
                        if (name.isBlank()) { err = "Wallet name required."; return@Button }
                        if (initPaise == null) { err = "Enter a valid initial balance."; return@Button }
                        onSaveWallet(
                            (editingWallet ?: WalletEntity(name = name.trim(), sortOrder = state.wallets.size)).copy(
                                name = name.trim(),
                                initialBalancePaise = initPaise,
                                description = desc.trim(),
                                iconKey = iconKey,
                                colorHex = colorHex
                            )
                        )
                        showCreate = false
                        editingWallet = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen)
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showCreate = false; editingWallet = null }) { Text("Cancel") } }
        )
    }

    deletingWallet?.let { w ->
        AlertDialog(
            onDismissRequest = { deletingWallet = null },
            title = { Text("Delete '${w.name}'?") },
            text = { Text("Wallets with existing transactions are protected to preserve financial history integrity.") },
            confirmButton = {
                TextButton(onClick = { onDeleteWallet(w); deletingWallet = null }) {
                    Text("Delete", color = WallettoColors.NegativeRed)
                }
            },
            dismissButton = { TextButton(onClick = { deletingWallet = null }) { Text("Cancel") } }
        )
    }
}
