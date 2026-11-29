package com.walletto.mt.presentation.sheets

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CallMade
import androidx.compose.material.icons.filled.CallReceived
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.walletto.mt.core.database.EarningStatus
import com.walletto.mt.core.database.PaymentMethod
import com.walletto.mt.core.design.DatePickerFieldButton
import com.walletto.mt.core.design.WallettoColors
import com.walletto.mt.core.design.WallettoThemeTokens
import com.walletto.mt.core.utils.CurrencyFormatter
import com.walletto.mt.presentation.WallettoUiState

enum class QuickAddAction {
    NONE, MENU, ADD_INCOME, ADD_EXPENSE, TRANSFER_MONEY, ADD_LENDING, ADD_BORROWING, ADD_SAVINGS_CONTRIBUTION
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAddMenuSheet(
    onDismiss: () -> Unit,
    onSelectAction: (QuickAddAction) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = WallettoThemeTokens.colors.cardBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Quick Add",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Record any financial activity accurately",
                style = MaterialTheme.typography.bodySmall,
                color = WallettoThemeTokens.colors.secondaryText
            )
            Spacer(Modifier.height(4.dp))

            val items = listOf(
                Triple(QuickAddAction.ADD_INCOME, "Add Income", "Received, pending, or partial earning") to Pair(Icons.Filled.ArrowDownward, WallettoColors.PrimaryGreen),
                Triple(QuickAddAction.ADD_EXPENSE, "Add Expense", "Track spending with category & receipt") to Pair(Icons.Filled.ArrowUpward, WallettoColors.NegativeRed),
                Triple(QuickAddAction.TRANSFER_MONEY, "Transfer Money", "Internal transfer between your wallets") to Pair(Icons.Filled.SwapHoriz, WallettoColors.TransferBlue),
                Triple(QuickAddAction.ADD_LENDING, "Add Lending", "Record money you lent to someone") to Pair(Icons.Filled.CallMade, WallettoColors.WarningAmber),
                Triple(QuickAddAction.ADD_BORROWING, "Add Borrowing", "Record money borrowed as a liability") to Pair(Icons.Filled.CallReceived, Color(0xFFAB47BC)),
                Triple(QuickAddAction.ADD_SAVINGS_CONTRIBUTION, "Add Savings Contribution", "Internal transfer from wallet to goal") to Pair(Icons.Filled.Savings, WallettoColors.InfoTeal)
            )

            items.forEach { (meta, visual) ->
                val (action, title, sub) = meta
                val (icon, tint) = visual
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectAction(action) }
                        .testTag("quick_action_${action.name.lowercase()}"),
                    shape = RoundedCornerShape(14.dp),
                    color = WallettoThemeTokens.colors.secondaryBackground.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, WallettoThemeTokens.colors.border)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(tint.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(icon, contentDescription = title, tint = tint, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text(sub, style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText)
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddIncomeSheet(
    state: WallettoUiState,
    preselectedFolderId: Long? = null,
    onDismiss: () -> Unit,
    onSave: (
        folderId: Long,
        customerName: String,
        serviceDescription: String,
        totalAmountPaise: Long,
        initialPaidPaise: Long,
        status: String,
        walletId: Long?,
        dateMillis: Long,
        expectedPaymentDateMillis: Long?,
        paymentMethod: String,
        notes: String,
        attachmentUri: String?
    ) -> Unit
) {
    var selectedFolderId by remember {
        mutableStateOf(preselectedFolderId ?: state.incomeFolders.firstOrNull()?.id ?: 0L)
    }
    var customerName by remember { mutableStateOf("") }
    var serviceDesc by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var status by remember { mutableStateOf(EarningStatus.RECEIVED) }
    var initialPaidText by remember { mutableStateOf("") }
    var selectedWalletId by remember { mutableStateOf(state.wallets.firstOrNull()?.id) }
    var dateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var expectedDateMillis by remember { mutableStateOf<Long?>(null) }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.CASH) }
    var notes by remember { mutableStateOf("") }
    var attachmentUri by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) attachmentUri = uri.toString()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = WallettoThemeTokens.colors.cardBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Add Income / Earning", style = MaterialTheme.typography.headlineSmall)

            Text("Income Folder", style = MaterialTheme.typography.labelMedium, color = WallettoThemeTokens.colors.secondaryText)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.incomeFolders.forEach { folder ->
                    val selected = folder.id == selectedFolderId
                    FilterChip(
                        selected = selected,
                        onClick = { selectedFolderId = folder.id },
                        label = { Text(folder.name) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = WallettoColors.PrimaryGreen,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            OutlinedTextField(
                value = customerName,
                onValueChange = { customerName = it },
                label = { Text("Customer / Person Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("income_customer_input")
            )

            OutlinedTextField(
                value = serviceDesc,
                onValueChange = { serviceDesc = it },
                label = { Text("Service / Work Description *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("income_service_input")
            )

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it; errorMsg = null },
                label = { Text("Total Amount (₹) *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("income_amount_input")
            )

            Text("Payment Status", style = MaterialTheme.typography.labelMedium, color = WallettoThemeTokens.colors.secondaryText)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    EarningStatus.RECEIVED to "Received",
                    EarningStatus.PENDING to "Pending",
                    EarningStatus.PARTIALLY_RECEIVED to "Partially Received"
                ).forEach { (code, label) ->
                    FilterChip(
                        selected = status == code,
                        onClick = { status = code },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = when (code) {
                                EarningStatus.RECEIVED -> WallettoColors.PrimaryGreen
                                EarningStatus.PENDING -> WallettoColors.WarningAmber
                                else -> WallettoColors.TransferBlue
                            },
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            if (status == EarningStatus.PARTIALLY_RECEIVED) {
                OutlinedTextField(
                    value = initialPaidText,
                    onValueChange = { initialPaidText = it; errorMsg = null },
                    label = { Text("Initial Received Amount (₹) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (status != EarningStatus.PENDING) {
                Text("Deposit To Wallet", style = MaterialTheme.typography.labelMedium, color = WallettoThemeTokens.colors.secondaryText)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.wallets.forEach { w ->
                        FilterChip(
                            selected = selectedWalletId == w.id,
                            onClick = { selectedWalletId = w.id },
                            label = { Text(w.name) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = WallettoColors.PrimaryGreen,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = WallettoColors.WarningAmber.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, WallettoColors.WarningAmber.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = "Pending earnings are added to Total & Pending Earnings without increasing Available Wallet Balance until payment is received.",
                        style = MaterialTheme.typography.bodySmall,
                        color = WallettoColors.WarningAmber,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }

            DatePickerFieldButton("Earning Date", dateMillis, onDateSelected = { if (it != null) dateMillis = it })

            if (status != EarningStatus.RECEIVED) {
                DatePickerFieldButton(
                    label = "Expected Payment Date",
                    dateMillis = expectedDateMillis,
                    onDateSelected = { expectedDateMillis = it },
                    allowClear = true
                )
            }

            Text("Payment Method", style = MaterialTheme.typography.labelMedium, color = WallettoThemeTokens.colors.secondaryText)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PaymentMethod.all.forEach { method ->
                    FilterChip(
                        selected = paymentMethod == method,
                        onClick = { paymentMethod = method },
                        label = { Text(method) }
                    )
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedButton(
                onClick = {
                    photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.AttachFile, contentDescription = "Attach image")
                Spacer(Modifier.width(8.dp))
                Text(if (attachmentUri != null) "Attachment Selected (Tap to Change)" else "Optional Invoice / Photo Attachment")
            }

            if (errorMsg != null) {
                Text(errorMsg!!, color = WallettoColors.NegativeRed, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    val totalPaise = CurrencyFormatter.parseRupeesToPaise(amountText)
                    if (selectedFolderId == 0L) {
                        errorMsg = "Please create or select an income folder."
                        return@Button
                    }
                    if (serviceDesc.isBlank()) {
                        errorMsg = "Please enter a service or work description."
                        return@Button
                    }
                    if (totalPaise == null || totalPaise <= 0L) {
                        errorMsg = "Enter a valid positive amount."
                        return@Button
                    }
                    val initialPaidPaise = when (status) {
                        EarningStatus.RECEIVED -> totalPaise
                        EarningStatus.PENDING -> 0L
                        else -> {
                            val p = CurrencyFormatter.parseRupeesToPaise(initialPaidText)
                            if (p == null || p <= 0L || p >= totalPaise) {
                                errorMsg = "Initial partial amount must be > ₹0 and < total amount."
                                return@Button
                            }
                            p
                        }
                    }
                    if (status != EarningStatus.PENDING && selectedWalletId == null) {
                        errorMsg = "Select a destination wallet."
                        return@Button
                    }
                    onSave(
                        selectedFolderId,
                        customerName,
                        serviceDesc,
                        totalPaise,
                        initialPaidPaise,
                        status,
                        selectedWalletId,
                        dateMillis,
                        expectedDateMillis,
                        paymentMethod,
                        notes,
                        attachmentUri
                    )
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_income_button")
            ) {
                Text("Save Earning", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddExpenseSheet(
    state: WallettoUiState,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        amountPaise: Long,
        categoryId: Long,
        walletId: Long,
        dateMillis: Long,
        paymentMethod: String,
        description: String,
        notes: String,
        receiptUri: String?
    ) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var selectedCategoryId by remember { mutableStateOf(state.expenseCategories.firstOrNull()?.id ?: 0L) }
    var selectedWalletId by remember { mutableStateOf(state.wallets.firstOrNull()?.id ?: 0L) }
    var dateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var paymentMethod by remember { mutableStateOf(PaymentMethod.UPI) }
    var description by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var receiptUri by remember { mutableStateOf<String?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) receiptUri = uri.toString()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = WallettoThemeTokens.colors.cardBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Add Expense", style = MaterialTheme.typography.headlineSmall)

            OutlinedTextField(
                value = title,
                onValueChange = { title = it; errorMsg = null },
                label = { Text("Expense Title *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("expense_title_input")
            )

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it; errorMsg = null },
                label = { Text("Amount (₹) *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("expense_amount_input")
            )

            Text("Expense Category", style = MaterialTheme.typography.labelMedium, color = WallettoThemeTokens.colors.secondaryText)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.expenseCategories.forEach { cat ->
                    FilterChip(
                        selected = cat.id == selectedCategoryId,
                        onClick = { selectedCategoryId = cat.id },
                        label = { Text(cat.name) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = WallettoColors.NegativeRed,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            Text("Pay From Wallet", style = MaterialTheme.typography.labelMedium, color = WallettoThemeTokens.colors.secondaryText)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                state.wallets.forEach { w ->
                    FilterChip(
                        selected = w.id == selectedWalletId,
                        onClick = { selectedWalletId = w.id },
                        label = { Text(w.name) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = WallettoColors.PrimaryGreen,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }

            DatePickerFieldButton("Expense Date", dateMillis, onDateSelected = { if (it != null) dateMillis = it })

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PaymentMethod.all.forEach { m ->
                    FilterChip(selected = paymentMethod == m, onClick = { paymentMethod = m }, label = { Text(m) })
                }
            }

            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description (optional)") },
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Notes (optional)") },
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedButton(
                onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.AttachFile, contentDescription = "Attach receipt")
                Spacer(Modifier.width(8.dp))
                Text(if (receiptUri != null) "Receipt Attached (Tap to Change)" else "Attach Receipt Image")
            }

            if (errorMsg != null) {
                Text(errorMsg!!, color = WallettoColors.NegativeRed, style = MaterialTheme.typography.bodySmall)
            }

            Button(
                onClick = {
                    val paise = CurrencyFormatter.parseRupeesToPaise(amountText)
                    if (title.isBlank()) { errorMsg = "Enter an expense title."; return@Button }
                    if (paise == null || paise <= 0L) { errorMsg = "Enter a valid positive amount."; return@Button }
                    if (selectedCategoryId == 0L || selectedWalletId == 0L) { errorMsg = "Select category and wallet."; return@Button }
                    onSave(title, paise, selectedCategoryId, selectedWalletId, dateMillis, paymentMethod, description, notes, receiptUri)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.NegativeRed),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_expense_button")
            ) {
                Text("Save Expense", fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransferMoneySheet(
    state: WallettoUiState,
    onDismiss: () -> Unit,
    onTransfer: (fromId: Long, toId: Long, amountPaise: Long, dateMillis: Long, desc: String, notes: String) -> Unit
) {
    var fromId by remember { mutableStateOf(state.wallets.firstOrNull()?.id ?: 0L) }
    var toId by remember { mutableStateOf(state.wallets.getOrNull(1)?.id ?: state.wallets.firstOrNull()?.id ?: 0L) }
    var amountText by remember { mutableStateOf("") }
    var dateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var desc by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = WallettoThemeTokens.colors.cardBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Internal Wallet Transfer", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Transfers move money between your wallets without affecting total combined balance, income, or expenses.",
                style = MaterialTheme.typography.bodySmall,
                color = WallettoThemeTokens.colors.secondaryText
            )

            Text("From Wallet", style = MaterialTheme.typography.labelMedium)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.wallets.forEach { w ->
                    FilterChip(selected = fromId == w.id, onClick = { fromId = w.id }, label = { Text(w.name) })
                }
            }

            Text("To Wallet", style = MaterialTheme.typography.labelMedium)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.wallets.forEach { w ->
                    FilterChip(selected = toId == w.id, onClick = { toId = w.id }, label = { Text(w.name) })
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it; errorMsg = null },
                label = { Text("Transfer Amount (₹) *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            DatePickerFieldButton("Transfer Date", dateMillis, onDateSelected = { if (it != null) dateMillis = it })

            OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description (optional)") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())

            if (errorMsg != null) Text(errorMsg!!, color = WallettoColors.NegativeRed, style = MaterialTheme.typography.bodySmall)

            Button(
                onClick = {
                    val paise = CurrencyFormatter.parseRupeesToPaise(amountText)
                    if (fromId == 0L || toId == 0L || fromId == toId) {
                        errorMsg = "Select two different wallets."
                        return@Button
                    }
                    if (paise == null || paise <= 0L) {
                        errorMsg = "Enter a valid positive amount."
                        return@Button
                    }
                    onTransfer(fromId, toId, paise, dateMillis, desc, notes)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.TransferBlue),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_transfer_button")
            ) { Text("Transfer Money", fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddDebtSheet(
    isLending: Boolean,
    state: WallettoUiState,
    onDismiss: () -> Unit,
    onSave: (person: String, amountPaise: Long, walletId: Long, dateMillis: Long, dueMillis: Long?, desc: String, notes: String) -> Unit
) {
    var person by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var walletId by remember { mutableStateOf(state.wallets.firstOrNull()?.id ?: 0L) }
    var dateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var dueMillis by remember { mutableStateOf<Long?>(null) }
    var desc by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = WallettoThemeTokens.colors.cardBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                if (isLending) "Record Money I Lent" else "Record Money I Borrowed",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                if (isLending) "Reduces selected wallet balance and creates an outstanding receivable."
                else "Increases selected wallet balance and creates an outstanding liability (not counted as income).",
                style = MaterialTheme.typography.bodySmall,
                color = WallettoThemeTokens.colors.secondaryText
            )

            OutlinedTextField(
                value = person,
                onValueChange = { person = it; errorMsg = null },
                label = { Text(if (isLending) "Person Name *" else "Lender Name *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it; errorMsg = null },
                label = { Text("Amount (₹) *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Text(if (isLending) "Paid From Wallet" else "Deposited Into Wallet", style = MaterialTheme.typography.labelMedium)
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.wallets.forEach { w ->
                    FilterChip(selected = walletId == w.id, onClick = { walletId = w.id }, label = { Text(w.name) })
                }
            }

            DatePickerFieldButton(if (isLending) "Lending Date" else "Borrowing Date", dateMillis, onDateSelected = { if (it != null) dateMillis = it })
            DatePickerFieldButton(if (isLending) "Expected Return Date" else "Expected Repayment Date", dueMillis, onDateSelected = { dueMillis = it }, allowClear = true)

            OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description (optional)") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes (optional)") }, modifier = Modifier.fillMaxWidth())

            if (errorMsg != null) Text(errorMsg!!, color = WallettoColors.NegativeRed, style = MaterialTheme.typography.bodySmall)

            Button(
                onClick = {
                    val paise = CurrencyFormatter.parseRupeesToPaise(amountText)
                    if (person.isBlank()) { errorMsg = "Please enter a name."; return@Button }
                    if (paise == null || paise <= 0L) { errorMsg = "Enter a valid positive amount."; return@Button }
                    if (walletId == 0L) { errorMsg = "Select a wallet."; return@Button }
                    onSave(person, paise, walletId, dateMillis, dueMillis, desc, notes)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isLending) WallettoColors.WarningAmber else WallettoColors.PrimaryGreen
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_debt_button")
            ) { Text(if (isLending) "Save Lending" else "Save Borrowing", fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddSavingsContributionSheet(
    state: WallettoUiState,
    preselectedGoalId: Long? = null,
    isWithdrawal: Boolean = false,
    onDismiss: () -> Unit,
    onSubmit: (goalId: Long, walletId: Long, amountPaise: Long, dateMillis: Long, desc: String) -> Unit
) {
    var goalId by remember { mutableStateOf(preselectedGoalId ?: state.snapshot.savingsSummaries.firstOrNull()?.goal?.id ?: 0L) }
    var walletId by remember { mutableStateOf(state.wallets.firstOrNull()?.id ?: 0L) }
    var amountText by remember { mutableStateOf("") }
    var dateMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var desc by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = WallettoThemeTokens.colors.cardBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                if (isWithdrawal) "Withdraw From Savings" else "Add Savings Contribution",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                "Treated as an internal transfer — never double-counted as expense or income.",
                style = MaterialTheme.typography.bodySmall,
                color = WallettoThemeTokens.colors.secondaryText
            )

            if (state.snapshot.savingsSummaries.isEmpty()) {
                Text(
                    "Create a savings goal first from the Savings tab.",
                    color = WallettoColors.WarningAmber,
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                Text("Savings Goal", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.snapshot.savingsSummaries.forEach { s ->
                        FilterChip(selected = goalId == s.goal.id, onClick = { goalId = s.goal.id }, label = { Text(s.goal.name) })
                    }
                }

                Text(if (isWithdrawal) "Return To Wallet" else "Source Wallet", style = MaterialTheme.typography.labelMedium)
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.wallets.forEach { w ->
                        FilterChip(selected = walletId == w.id, onClick = { walletId = w.id }, label = { Text(w.name) })
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; errorMsg = null },
                    label = { Text("Amount (₹) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                DatePickerFieldButton("Date", dateMillis, onDateSelected = { if (it != null) dateMillis = it })
                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description (optional)") }, modifier = Modifier.fillMaxWidth())

                if (errorMsg != null) Text(errorMsg!!, color = WallettoColors.NegativeRed, style = MaterialTheme.typography.bodySmall)

                Button(
                    onClick = {
                        val paise = CurrencyFormatter.parseRupeesToPaise(amountText)
                        if (goalId == 0L || walletId == 0L) { errorMsg = "Select goal and wallet."; return@Button }
                        if (paise == null || paise <= 0L) { errorMsg = "Enter a valid positive amount."; return@Button }
                        onSubmit(goalId, walletId, paise, dateMillis, desc)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isWithdrawal) WallettoColors.WarningAmber else WallettoColors.PrimaryGreen
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("save_savings_tx_button")
                ) { Text(if (isWithdrawal) "Withdraw Money" else "Add to Savings", fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}
