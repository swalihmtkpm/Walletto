package com.walletto.mt.presentation.profile

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.os.Build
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.walletto.mt.core.auth.AuthManager
import com.walletto.mt.core.auth.GoogleSignInOutcome
import com.walletto.mt.core.auth.SignedInGoogleUser
import com.walletto.mt.core.design.StatusBadge
import com.walletto.mt.core.design.WallettoCard
import com.walletto.mt.core.design.WallettoColors
import com.walletto.mt.core.design.WallettoLogoMark
import com.walletto.mt.core.design.WallettoThemeTokens
import com.walletto.mt.core.security.SecurityManager
import com.walletto.mt.core.utils.DateUtils
import com.walletto.mt.data.export.BackupPreview
import com.walletto.mt.data.export.ExportFormat
import com.walletto.mt.data.export.ReportType
import com.walletto.mt.presentation.WallettoUiState
import kotlinx.coroutines.launch

private tailrec fun Context.findProfileActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findProfileActivity()
    else -> null
}

@Composable
fun ProfileAndSettingsScreen(
    state: WallettoUiState,
    pendingBackupPreview: BackupPreview?,
    onToggleDarkMode: (Boolean) -> Unit,
    onToggleHideBalances: (Boolean) -> Unit,
    onSetPin: (String) -> Unit,
    onDisablePin: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onToggleAutoLock: (Boolean) -> Unit,
    onToggleBackupReminders: (Boolean) -> Unit,
    onSetLanguage: (String) -> Unit,
    onSetProfileName: (String) -> Unit,
    onSetProfilePhotoUri: (String) -> Unit,
    onGoogleSignInSuccess: (SignedInGoogleUser) -> Unit,
    onSignOut: (Context) -> Unit,
    onTriggerManualSync: () -> Unit,
    onToggleNotification: (String, Boolean) -> Unit,
    onExportReport: (Uri, ExportFormat, ReportType) -> Unit,
    onExportBackup: (Uri, String?) -> Unit,
    onInspectBackup: (Uri, String?, () -> Unit) -> Unit,
    onConfirmRestore: () -> Unit,
    onDismissRestorePreview: () -> Unit,
    onNavigateToCashSources: () -> Unit,
    onNavigateToWallets: () -> Unit,
    onNavigateToIncomeFolders: () -> Unit,
    onNavigateToExpenses: () -> Unit,
    onNavigateToBudgets: () -> Unit,
    onNavigateToAnalytics: () -> Unit,
    onNavigateToCalendar: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = state.preferences
    val sync = state.syncState
    val biometricSupported = remember(context) { SecurityManager.canUseBiometric(context) }

    var showPinSetupDialog by remember { mutableStateOf(false) }
    var showProfileNameDialog by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var showBackupPassphraseDialog by remember { mutableStateOf(false) }
    var showRestorePassphraseDialog by remember { mutableStateOf(false) }
    var authStatusError by remember { mutableStateOf<String?>(null) }

    var selectedExportFormat by remember { mutableStateOf(ExportFormat.PDF) }
    var selectedReportType by remember { mutableStateOf(ReportType.COMPLETE_STATEMENT) }
    var backupPassphrase by remember { mutableStateOf("") }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }

    val notifPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    // Zero-permission Android Photo Picker for Profile Picture
    val profilePhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            onSetProfilePhotoUri(uri.toString())
        }
    }

    val exportDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        if (uri != null) {
            onExportReport(uri, selectedExportFormat, selectedReportType)
        }
    }

    val backupCreateLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            onExportBackup(uri, backupPassphrase.ifBlank { null })
            backupPassphrase = ""
        }
    }

    val restoreOpenLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
            onInspectBackup(uri, null) {
                showRestorePassphraseDialog = true
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // User Profile & Account Card
        item {
            WallettoCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .clickable {
                                profilePhotoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .testTag("edit_profile_photo_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (prefs.profilePhotoUri.isNotBlank()) {
                            AsyncImage(
                                model = prefs.profilePhotoUri,
                                contentDescription = "Profile Picture",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize().clip(CircleShape)
                            )
                        } else {
                            WallettoLogoMark(size = 64.dp)
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(WallettoColors.PrimaryGreen),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Filled.CameraAlt, contentDescription = "Change Picture", tint = Color.White, modifier = Modifier.size(12.dp))
                        }
                    }

                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = prefs.profileName,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            IconButton(
                                onClick = { showProfileNameDialog = true },
                                modifier = Modifier.size(32.dp).testTag("edit_profile_name_btn")
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = "Edit Display Name", tint = WallettoColors.PrimaryGreen, modifier = Modifier.size(16.dp))
                            }
                        }
                        Text(
                            text = if (prefs.isGoogleSignedIn) prefs.userEmail.ifBlank { "Google Account" } else "Guest Mode (Local Device Only)",
                            style = MaterialTheme.typography.bodySmall,
                            color = WallettoColors.PrimaryGreenBright
                        )
                        if (prefs.isGoogleSignedIn) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "UID: ${prefs.activeUserId.take(16)}...",
                                style = MaterialTheme.typography.labelSmall,
                                color = WallettoThemeTokens.colors.secondaryText
                            )
                            if (prefs.accountCreatedAtMillis > 0L) {
                                Text(
                                    text = "Account Created: ${DateUtils.formatDate(prefs.accountCreatedAtMillis)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = WallettoThemeTokens.colors.secondaryText
                                )
                            }
                        }
                    }
                }

                if (authStatusError != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(authStatusError!!, style = MaterialTheme.typography.bodySmall, color = WallettoColors.NegativeRed)
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = WallettoThemeTokens.colors.border.copy(alpha = 0.5f))
                Spacer(Modifier.height(10.dp))

                if (prefs.isGoogleSignedIn) {
                    OutlinedButton(
                        onClick = { showSignOutDialog = true },
                        border = BorderStroke(1.dp, WallettoColors.NegativeRed.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("sign_out_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "Sign Out", tint = WallettoColors.NegativeRed, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sign Out (Keeps Local Data Safe)", color = WallettoColors.NegativeRed)
                    }
                } else {
                    Button(
                        onClick = {
                            val act = context.findProfileActivity() ?: return@Button
                            authStatusError = null
                            scope.launch {
                                when (val res = AuthManager.signInInteractive(act)) {
                                    is GoogleSignInOutcome.Success -> onGoogleSignInSuccess(res.user)
                                    GoogleSignInOutcome.Cancelled -> authStatusError = "Google Sign-In cancelled."
                                    is GoogleSignInOutcome.Error -> authStatusError = res.message
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("profile_google_sign_in_btn")
                    ) {
                        Icon(Icons.Filled.VerifiedUser, contentDescription = "Sign in with Google", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Sign in with Google for Cloud Sync")
                    }
                }
            }
        }

        // Cloud Synchronization Status Card
        item {
            WallettoCard(modifier = Modifier.testTag("cloud_sync_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("OFFLINE-FIRST CLOUD SYNC", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                    val onlineColor = if (sync.isOnline) WallettoColors.PositiveGreen else WallettoColors.WarningAmber
                    StatusBadge(if (sync.isOnline) "ONLINE" else "OFFLINE", onlineColor)
                }
                Spacer(Modifier.height(10.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    val syncIcon = when {
                        sync.isSyncing -> Icons.Filled.CloudSync
                        prefs.isGoogleSignedIn && sync.isOnline -> Icons.Filled.CloudDone
                        else -> Icons.Filled.CloudOff
                    }
                    Icon(
                        syncIcon,
                        contentDescription = "Cloud Sync",
                        tint = if (sync.isOnline && prefs.isGoogleSignedIn) WallettoColors.PrimaryGreenBright else WallettoThemeTokens.colors.secondaryText,
                        modifier = Modifier.size(28.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (prefs.isGoogleSignedIn) {
                                if (sync.isSyncing) "Synchronizing with private cloud..."
                                else if (sync.lastSyncMillis > 0L) "Last Sync: ${DateUtils.formatDate(sync.lastSyncMillis)}"
                                else "Not synced yet"
                            } else {
                                "Local-Only Guest Storage"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (prefs.isGoogleSignedIn) {
                                "Pending Queue: ${sync.pendingCount} item(s) • Works 100% offline"
                            } else {
                                "Sign in with Google above to sync across Android & Windows."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = WallettoThemeTokens.colors.secondaryText
                        )
                    }
                }

                if (sync.isSyncing) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { sync.progress.coerceIn(0.05f, 1f) },
                        color = WallettoColors.PrimaryGreen,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (!sync.lastError.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = WallettoColors.NegativeRed.copy(alpha = 0.14f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Sync Error: ${sync.lastError}",
                            style = MaterialTheme.typography.bodySmall,
                            color = WallettoColors.NegativeRed,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (prefs.isGoogleSignedIn) {
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onTriggerManualSync,
                        enabled = !sync.isSyncing,
                        colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("manual_sync_now_btn")
                    ) {
                        Icon(Icons.Filled.Sync, contentDescription = "Sync Now", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (sync.lastError != null) "Retry Sync Now" else "Sync Now")
                    }
                }
            }
        }

        // Financial Modules Hub
        item {
            WallettoCard {
                Text("FINANCIAL MODULES", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                Spacer(Modifier.height(8.dp))
                ModuleLinkRow("Cash Sources", "${state.cashSources.size} custom sources", Icons.Filled.WorkOutline, onNavigateToCashSources)
                ModuleLinkRow("Wallets & Internal Transfers", "${state.wallets.size} wallets", Icons.Filled.AccountBalanceWallet, onNavigateToWallets)
                ModuleLinkRow("Income Folders & Pending", "${state.incomeFolders.size} folders", Icons.Filled.FolderSpecial, onNavigateToIncomeFolders)
                ModuleLinkRow("Expenses & Categories", "${state.expenseCategories.size} categories", Icons.Filled.ReceiptLong, onNavigateToExpenses)
                ModuleLinkRow("Budgets & Alerts", "${state.snapshot.budgetSummaries.size} active", Icons.Filled.PieChart, onNavigateToBudgets)
                ModuleLinkRow("Financial Analytics", "Charts & cash flow", Icons.Filled.Analytics, onNavigateToAnalytics)
                ModuleLinkRow("Expected Payment Calendar", "Upcoming, pending & overdue dates", Icons.Filled.CalendarMonth, onNavigateToCalendar)
            }
        }

        // Appearance & Privacy
        item {
            WallettoCard {
                Text("APPEARANCE & PRIVACY", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                Spacer(Modifier.height(8.dp))
                SettingToggleRow("Dark Emerald Theme", "Default luxury dark emerald palette", prefs.isDarkMode, onToggleDarkMode, "toggle_dark_mode")
                SettingToggleRow("Hide Balances", "Mask all rupee amounts across screens", prefs.hideBalances, onToggleHideBalances, "toggle_hide_balances_pref")
            }
        }

        // Security & Lock
        item {
            WallettoCard {
                Text("SECURITY & ACCESS", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                Spacer(Modifier.height(8.dp))
                SettingToggleRow(
                    title = "PIN Lock (PBKDF2 Hashed)",
                    subtitle = if (prefs.pinEnabled) "Active — 4-digit PIN required" else "Protect your financial data locally",
                    checked = prefs.pinEnabled,
                    onCheckedChange = { enable ->
                        if (enable) showPinSetupDialog = true else onDisablePin()
                    },
                    testTag = "toggle_pin_lock"
                )
                if (prefs.pinEnabled) {
                    SettingToggleRow(
                        title = "Biometric / Fingerprint Unlock",
                        subtitle = if (biometricSupported) "Use device fingerprint or face unlock" else "No biometric hardware enrolled",
                        checked = prefs.biometricEnabled && biometricSupported,
                        onCheckedChange = { if (biometricSupported) onToggleBiometric(it) },
                        testTag = "toggle_biometric"
                    )
                    SettingToggleRow(
                        title = "Auto-Lock on Background",
                        subtitle = "Require PIN/Biometrics when returning to app",
                        checked = prefs.autoLockEnabled,
                        onCheckedChange = onToggleAutoLock,
                        testTag = "toggle_auto_lock"
                    )
                }
            }
        }

        // Export Reports (PDF / XLSX / CSV)
        item {
            WallettoCard {
                Text("EXPORT FINANCIAL REPORTS", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Export accurate financial statements as PDF, Excel (.xlsx), or CSV via Android Storage Access Framework.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WallettoThemeTokens.colors.secondaryText
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { showExportDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("open_export_reports_btn")
                ) {
                    Icon(Icons.Filled.FileDownload, contentDescription = "Export")
                    Spacer(Modifier.width(8.dp))
                    Text("Export Statement / Report")
                }
            }
        }

        // Offline Backup & Restore (SAF)
        item {
            WallettoCard {
                Text("OFFLINE BACKUP & RESTORE", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                Spacer(Modifier.height(6.dp))
                val lastBackupText = if (prefs.lastBackupMillis > 0L) {
                    "Last backup: ${DateUtils.formatDate(prefs.lastBackupMillis)}"
                } else "No backup created yet"
                Text(lastBackupText, style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText)
                Spacer(Modifier.height(6.dp))
                SettingToggleRow(
                    title = "Backup Reminders",
                    subtitle = "Remind me every 14 days to save a local JSON backup",
                    checked = prefs.backupRemindersEnabled,
                    onCheckedChange = onToggleBackupReminders,
                    testTag = "toggle_backup_reminders"
                )
                Spacer(Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { showBackupPassphraseDialog = true },
                        colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("backup_data_btn")
                    ) {
                        Icon(Icons.Filled.Backup, contentDescription = "Backup")
                        Spacer(Modifier.width(6.dp))
                        Text("Backup")
                    }
                    OutlinedButton(
                        onClick = { restoreOpenLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).testTag("restore_data_btn")
                    ) {
                        Icon(Icons.Filled.Restore, contentDescription = "Restore")
                        Spacer(Modifier.width(6.dp))
                        Text("Restore")
                    }
                }
            }
        }

        // Smart Notifications
        item {
            WallettoCard {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("SMART NOTIFICATIONS", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        TextButton(onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                            Text("Allow Permission", color = WallettoColors.PrimaryGreen)
                        }
                    }
                }
                SettingToggleRow("Pending Earnings", "Reminders for unpaid Cash Sources & invoices", prefs.notifyPendingEarnings, { onToggleNotification("pending", it) })
                SettingToggleRow("Overdue Payments", "Alerts when due dates pass", prefs.notifyOverduePayments, { onToggleNotification("overdue", it) })
                SettingToggleRow("Debt Repayments", "Upcoming lending & borrowing due dates", prefs.notifyDebtRepayments, { onToggleNotification("debts", it) })
                SettingToggleRow("Budget Warnings", "50%, 75%, 90% & 100% spend alerts", prefs.notifyBudgetWarnings, { onToggleNotification("budgets", it) })
                SettingToggleRow("Savings Goals", "Milestone notifications", prefs.notifySavingsGoals, { onToggleNotification("savings", it) })
                SettingToggleRow("Monthly Summaries", "End-of-month financial digest", prefs.notifyMonthlySummary, { onToggleNotification("monthly", it) })
            }
        }

        // Language Architecture Readiness (EN / ML / AR)
        item {
            WallettoCard {
                Text("LANGUAGE & LOCALIZATION", style = MaterialTheme.typography.labelSmall, color = WallettoThemeTokens.colors.secondaryText)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Default English with localization-ready architecture for Malayalam & Arabic.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WallettoThemeTokens.colors.secondaryText
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("en" to "English", "ml" to "Malayalam", "ar" to "Arabic").forEach { (code, label) ->
                        FilterChip(
                            selected = prefs.languageCode == code,
                            onClick = { onSetLanguage(code) },
                            label = { Text(label) }
                        )
                    }
                }
            }
        }
    }

    // Sign Out Confirmation Dialog
    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text("Sign Out of Google Account?") },
            text = {
                Text("Your local financial data will NOT be deleted. It remains safely isolated on this device and will automatically restore when you sign back in.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut(context)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.NegativeRed)
                ) { Text("Sign Out") }
            },
            dismissButton = { TextButton(onClick = { showSignOutDialog = false }) { Text("Cancel") } }
        )
    }

    // Set PIN Dialog
    if (showPinSetupDialog) {
        var pin by remember { mutableStateOf("") }
        var confirmPin by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showPinSetupDialog = false },
            title = { Text("Set 4-Digit App PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pin,
                        onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) pin = it; err = null },
                        label = { Text("Enter 4-digit PIN") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = confirmPin,
                        onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) confirmPin = it; err = null },
                        label = { Text("Confirm PIN") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                    if (err != null) Text(err!!, color = WallettoColors.NegativeRed, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pin.length != 4) { err = "PIN must be exactly 4 digits."; return@Button }
                        if (pin != confirmPin) { err = "PINs do not match."; return@Button }
                        onSetPin(pin)
                        showPinSetupDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen)
                ) { Text("Enable PIN") }
            },
            dismissButton = { TextButton(onClick = { showPinSetupDialog = false }) { Text("Cancel") } }
        )
    }

    // Edit Profile Name Dialog
    if (showProfileNameDialog) {
        var name by remember { mutableStateOf(prefs.profileName) }
        AlertDialog(
            onDismissRequest = { showProfileNameDialog = false },
            title = { Text("Edit Display Name") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name") }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = { onSetProfileName(name); showProfileNameDialog = false }) {
                    Text("Save", color = WallettoColors.PrimaryGreen)
                }
            },
            dismissButton = { TextButton(onClick = { showProfileNameDialog = false }) { Text("Cancel") } }
        )
    }

    // Export Report Dialog
    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { showExportDialog = false },
            title = { Text("Export Financial Report") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Format", style = MaterialTheme.typography.labelMedium)
                    Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ExportFormat.entries.forEach { fmt ->
                            FilterChip(selected = selectedExportFormat == fmt, onClick = { selectedExportFormat = fmt }, label = { Text(fmt.extension.uppercase()) })
                        }
                    }
                    Text("Report Type", style = MaterialTheme.typography.labelMedium)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        ReportType.entries.forEach { rt ->
                            FilterChip(
                                selected = selectedReportType == rt,
                                onClick = { selectedReportType = rt },
                                label = { Text(rt.title) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExportDialog = false
                        val stamp = DateUtils.formatIsoDate(System.currentTimeMillis())
                        val filename = "Walletto_${selectedReportType.name.lowercase()}_$stamp.${selectedExportFormat.extension}"
                        exportDocLauncher.launch(filename)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen)
                ) { Text("Choose Save Location") }
            },
            dismissButton = { TextButton(onClick = { showExportDialog = false }) { Text("Cancel") } }
        )
    }

    // Backup Encryption Passphrase Dialog
    if (showBackupPassphraseDialog) {
        AlertDialog(
            onDismissRequest = { showBackupPassphraseDialog = false },
            title = { Text("Create Offline Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Optionally enter a passphrase to encrypt this JSON backup using AES-256-GCM. Leave blank for standard JSON.",
                        style = MaterialTheme.typography.bodySmall,
                        color = WallettoThemeTokens.colors.secondaryText
                    )
                    OutlinedTextField(
                        value = backupPassphrase,
                        onValueChange = { backupPassphrase = it },
                        label = { Text("Encryption Passphrase (optional)") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBackupPassphraseDialog = false
                        val stamp = DateUtils.formatIsoDate(System.currentTimeMillis())
                        backupCreateLauncher.launch("walletto_mt_backup_$stamp.json")
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen)
                ) { Text("Save Backup") }
            },
            dismissButton = { TextButton(onClick = { showBackupPassphraseDialog = false }) { Text("Cancel") } }
        )
    }

    // Encrypted Restore Passphrase Dialog
    if (showRestorePassphraseDialog && pendingRestoreUri != null) {
        var restorePass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRestorePassphraseDialog = false },
            title = { Text("Encrypted Backup Detected") },
            text = {
                OutlinedTextField(
                    value = restorePass,
                    onValueChange = { restorePass = it },
                    label = { Text("Enter Backup Passphrase") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRestorePassphraseDialog = false
                        onInspectBackup(pendingRestoreUri!!, restorePass) {}
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen)
                ) { Text("Decrypt & Verify") }
            },
            dismissButton = { TextButton(onClick = { showRestorePassphraseDialog = false }) { Text("Cancel") } }
        )
    }

    // Validated Backup Restore Confirmation Dialog
    pendingBackupPreview?.let { preview ->
        AlertDialog(
            onDismissRequest = onDismissRestorePreview,
            title = { Text("Confirm Backup Restore") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Restoring will merge this validated backup into your current active account without deleting other accounts:",
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text("• Schema Version: v${preview.schemaVersion}", style = MaterialTheme.typography.bodySmall)
                    Text("• Integrity Checksum: ${if (preview.checksumValid) "Verified" else "Warning: Modified"}", style = MaterialTheme.typography.bodySmall)
                    Text("• Wallets: ${preview.walletCount} | Transactions: ${preview.transactionCount}", style = MaterialTheme.typography.bodySmall)
                    Text("• Cash Sources: ${preview.cashSourceCount} | Cash Earnings: ${preview.cashEarningCount}", style = MaterialTheme.typography.bodySmall)
                    Text("• Income Earnings: ${preview.earningCount} | Savings Goals: ${preview.savingsGoalCount}", style = MaterialTheme.typography.bodySmall)
                    Text("• Lendings: ${preview.lendingCount} | Borrowings: ${preview.borrowingCount}", style = MaterialTheme.typography.bodySmall)
                    if (preview.duplicateTransactionCount > 0) {
                        Text(
                            "Duplicate check: ${preview.duplicateTransactionCount} matching transaction records will be cleanly updated without duplication.",
                            style = MaterialTheme.typography.bodySmall,
                            color = WallettoColors.WarningAmber
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirmRestore,
                    colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen)
                ) { Text("Confirm & Restore") }
            },
            dismissButton = { TextButton(onClick = onDismissRestorePreview) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ModuleLinkRow(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = title, tint = WallettoColors.PrimaryGreen)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText)
        }
    }
    HorizontalDivider(color = WallettoThemeTokens.colors.border.copy(alpha = 0.5f))
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String = ""
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = WallettoThemeTokens.colors.secondaryText)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = WallettoColors.PrimaryGreen),
            modifier = if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier
        )
    }
}
