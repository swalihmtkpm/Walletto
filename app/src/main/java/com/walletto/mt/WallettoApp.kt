package com.walletto.mt

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.WorkOutline
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.walletto.mt.core.design.WallettoColors
import com.walletto.mt.core.design.WallettoLogoMark
import com.walletto.mt.core.design.WallettoTheme
import com.walletto.mt.core.design.WallettoThemeTokens
import com.walletto.mt.core.localization.LocalAppStrings
import com.walletto.mt.core.localization.isRtlLanguage
import com.walletto.mt.core.localization.stringsForLanguage
import com.walletto.mt.core.security.AuthMode
import com.walletto.mt.presentation.PinLockScreen
import com.walletto.mt.presentation.SplashScreen
import com.walletto.mt.presentation.WallettoViewModel
import com.walletto.mt.presentation.analytics.AnalyticsScreen
import com.walletto.mt.presentation.auth.AuthWelcomeScreen
import com.walletto.mt.presentation.budget.BudgetsScreen
import com.walletto.mt.presentation.calendar.CalendarScreen
import com.walletto.mt.presentation.cashsources.CashSourceDetailScreen
import com.walletto.mt.presentation.cashsources.CashSourcesScreen
import com.walletto.mt.presentation.dashboard.DashboardScreen
import com.walletto.mt.presentation.debts.DebtsScreen
import com.walletto.mt.presentation.expenses.ExpensesScreen
import com.walletto.mt.presentation.income.IncomeFolderDetailScreen
import com.walletto.mt.presentation.income.IncomeFoldersScreen
import com.walletto.mt.presentation.profile.ProfileAndSettingsScreen
import com.walletto.mt.presentation.savings.SavingsScreen
import com.walletto.mt.presentation.sheets.AddDebtSheet
import com.walletto.mt.presentation.sheets.AddExpenseSheet
import com.walletto.mt.presentation.sheets.AddIncomeSheet
import com.walletto.mt.presentation.sheets.AddSavingsContributionSheet
import com.walletto.mt.presentation.sheets.QuickAddAction
import com.walletto.mt.presentation.sheets.QuickAddMenuSheet
import com.walletto.mt.presentation.sheets.TransferMoneySheet
import com.walletto.mt.presentation.transactions.TransactionsScreen
import com.walletto.mt.presentation.wallets.WalletsScreen

object Routes {
    const val HOME = "home"
    const val TRANSACTIONS = "transactions"
    const val SAVINGS = "savings"
    const val DEBTS = "debts"
    const val PROFILE = "profile"

    const val CASH_SOURCES = "cash_sources"
    const val CASH_SOURCE_DETAIL = "cash_source_detail/{sourceId}"
    const val INCOME_FOLDERS = "income_folders"
    const val INCOME_FOLDER_DETAIL = "income_folder_detail/{folderId}"
    const val EXPENSES = "expenses"
    const val WALLETS = "wallets"
    const val BUDGETS = "budgets"
    const val ANALYTICS = "analytics"
    const val CALENDAR = "calendar"

    fun incomeFolderDetail(folderId: Long) = "income_folder_detail/$folderId"
    fun cashSourceDetail(sourceId: Long) = "cash_source_detail/$sourceId"
}

private data class BottomNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private data class DesktopSidebarItem(
    val key: String,
    val route: String,
    val label: String,
    val icon: ImageVector
)

@Composable
fun WallettoApp(viewModel: WallettoViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isUnlocked by viewModel.isUnlocked.collectAsStateWithLifecycle()
    val backupPreview by viewModel.pendingBackupPreview.collectAsStateWithLifecycle()
    val showGuestMigration by viewModel.showGuestMigrationPrompt.collectAsStateWithLifecycle()

    var showSplash by remember { mutableStateOf(true) }
    val appStrings = remember(state.preferences.languageCode) {
        stringsForLanguage(state.preferences.languageCode)
    }
    val layoutDirection = if (isRtlLanguage(state.preferences.languageCode)) {
        LayoutDirection.Rtl
    } else {
        LayoutDirection.Ltr
    }

    CompositionLocalProvider(
        LocalAppStrings provides appStrings,
        LocalLayoutDirection provides layoutDirection
    ) {
        WallettoTheme(darkTheme = state.preferences.isDarkMode) {
            if (showSplash) {
                SplashScreen(onFinished = { showSplash = false })
            } else if (state.preferences.authMode == AuthMode.UNDECIDED && !state.isLoading) {
                AuthWelcomeScreen(
                    onGoogleSignInSuccess = viewModel::onGoogleSignInSuccess,
                    onContinueAsGuest = viewModel::continueAsGuest
                )
            } else if (state.preferences.pinEnabled && !isUnlocked) {
                PinLockScreen(
                    biometricEnabled = state.preferences.biometricEnabled,
                    onVerifyPin = { viewModel.unlockWithPin(it) },
                    onBiometricUnlocked = { viewModel.markUnlocked() }
                )
            } else {
                WallettoMainShell(
                    viewModel = viewModel,
                    state = state,
                    backupPreview = backupPreview,
                    showGuestMigration = showGuestMigration
                )
            }
        }
    }
}

@Composable
private fun WallettoMainShell(
    viewModel: WallettoViewModel,
    state: com.walletto.mt.presentation.WallettoUiState,
    backupPreview: com.walletto.mt.data.export.BackupPreview?,
    showGuestMigration: Boolean
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    var quickAction by remember { mutableStateOf(QuickAddAction.NONE) }
    var preselectedIncomeFolderId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(Unit) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val s = LocalAppStrings.current
    val bottomTabs = remember(s) {
        listOf(
            BottomNavTab(Routes.HOME, s.navHome, Icons.Filled.Home, Icons.Outlined.Home),
            BottomNavTab(Routes.TRANSACTIONS, s.navHistory, Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong),
            BottomNavTab(Routes.SAVINGS, s.navSavings, Icons.Filled.Savings, Icons.Outlined.Savings),
            BottomNavTab(Routes.DEBTS, s.navDebts, Icons.Filled.AccountBalance, Icons.Outlined.AccountBalance),
            BottomNavTab(Routes.PROFILE, s.navProfile, Icons.Filled.Person, Icons.Outlined.Person)
        )
    }

    // 12-item Permanent Left Navigation Sidebar for Desktop / Expanded Screens (>= 840dp)
    val desktopSidebarItems = remember(s) {
        listOf(
            DesktopSidebarItem("dashboard", Routes.HOME, s.navDashboard, Icons.Filled.Home),
            DesktopSidebarItem("transactions", Routes.TRANSACTIONS, s.navTransactions, Icons.Filled.ReceiptLong),
            DesktopSidebarItem("cash_sources", Routes.CASH_SOURCES, s.navCashSources, Icons.Filled.WorkOutline),
            DesktopSidebarItem("income", Routes.INCOME_FOLDERS, s.navIncome, Icons.Filled.FolderSpecial),
            DesktopSidebarItem("expenses", Routes.EXPENSES, s.navExpenses, Icons.Filled.ShoppingBag),
            DesktopSidebarItem("savings", Routes.SAVINGS, s.navSavings, Icons.Filled.Savings),
            DesktopSidebarItem("debts", Routes.DEBTS, s.navDebts, Icons.Filled.AccountBalance),
            DesktopSidebarItem("budgets", Routes.BUDGETS, s.navBudgets, Icons.Filled.PieChart),
            DesktopSidebarItem("analytics", Routes.ANALYTICS, s.navAnalytics, Icons.Filled.Analytics),
            DesktopSidebarItem("calendar", Routes.CALENDAR, s.navCalendar, Icons.Filled.CalendarMonth),
            DesktopSidebarItem("profile", Routes.PROFILE, s.navProfile, Icons.Filled.Person),
            DesktopSidebarItem("settings", Routes.PROFILE, s.navSettings, Icons.Filled.Settings)
        )
    }

    val topLevelRoutes = remember(bottomTabs) { bottomTabs.map { it.route }.toSet() }
    val isTopLevel = currentRoute in topLevelRoutes

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isDesktopLayout = maxWidth >= 840.dp

        Row(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            if (isDesktopLayout) {
                DesktopNavigationSidebar(
                    items = desktopSidebarItems,
                    currentRoute = currentRoute,
                    onSelectRoute = { route ->
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                )
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                snackbarHost = { SnackbarHost(snackbarHostState) },
                containerColor = MaterialTheme.colorScheme.background,
                floatingActionButton = {
                    AnimatedVisibility(visible = true, enter = fadeIn(), exit = fadeOut()) {
                        FloatingActionButton(
                            onClick = {
                                preselectedIncomeFolderId = null
                                quickAction = QuickAddAction.MENU
                            },
                            shape = CircleShape,
                            containerColor = WallettoColors.PrimaryGreen,
                            contentColor = Color.White,
                            elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 6.dp),
                            modifier = Modifier.size(60.dp).testTag("fab_quick_add")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = "Quick Add", modifier = Modifier.size(30.dp))
                        }
                    }
                },
                bottomBar = {
                    if (!isDesktopLayout && isTopLevel) {
                        NavigationBar(
                            containerColor = WallettoThemeTokens.colors.cardBackground,
                            tonalElevation = 0.dp
                        ) {
                            bottomTabs.forEach { tab ->
                                val selected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = {
                                        navController.navigate(tab.route) {
                                            popUpTo(navController.graph.findStartDestination().id) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label, style = MaterialTheme.typography.labelSmall) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = WallettoColors.PrimaryGreen,
                                        selectedTextColor = WallettoColors.PrimaryGreen,
                                        indicatorColor = WallettoColors.PrimaryGreen.copy(alpha = 0.16f),
                                        unselectedIconColor = WallettoThemeTokens.colors.secondaryText,
                                        unselectedTextColor = WallettoThemeTokens.colors.secondaryText
                                    ),
                                    modifier = Modifier.testTag("nav_${tab.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                    WallettoNavHost(
                        navController = navController,
                        viewModel = viewModel,
                        state = state,
                        backupPreview = backupPreview,
                        onOpenQuickAdd = { action, folderId ->
                            preselectedIncomeFolderId = folderId
                            quickAction = action
                        }
                    )
                }
            }
        }
    }

    // Optional Guest-to-Google Migration Prompt (non-destructive)
    if (showGuestMigration) {
        AlertDialog(
            onDismissRequest = viewModel::dismissGuestMigrationPrompt,
            title = { Text(s.importGuestDataTitle) },
            text = { Text(s.importGuestDataBody) },
            confirmButton = {
                Button(
                    onClick = viewModel::migrateGuestDataToCurrentAccount,
                    colors = ButtonDefaults.buttonColors(containerColor = WallettoColors.PrimaryGreen)
                ) { Text(s.moveToGoogleAccount) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissGuestMigrationPrompt) { Text(s.keepSeparate) }
            }
        )
    }

    // Quick Add Bottom Sheet Host
    when (quickAction) {
        QuickAddAction.MENU -> QuickAddMenuSheet(
            onDismiss = { quickAction = QuickAddAction.NONE },
            onSelectAction = { quickAction = it }
        )
        QuickAddAction.ADD_INCOME -> AddIncomeSheet(
            state = state,
            preselectedFolderId = preselectedIncomeFolderId,
            onDismiss = { quickAction = QuickAddAction.NONE },
            onSave = viewModel::addEarning
        )
        QuickAddAction.ADD_EXPENSE -> AddExpenseSheet(
            state = state,
            onDismiss = { quickAction = QuickAddAction.NONE },
            onSave = viewModel::addExpense
        )
        QuickAddAction.TRANSFER_MONEY -> TransferMoneySheet(
            state = state,
            onDismiss = { quickAction = QuickAddAction.NONE },
            onTransfer = viewModel::transferMoney
        )
        QuickAddAction.ADD_LENDING -> AddDebtSheet(
            isLending = true,
            state = state,
            onDismiss = { quickAction = QuickAddAction.NONE },
            onSave = viewModel::addLending
        )
        QuickAddAction.ADD_BORROWING -> AddDebtSheet(
            isLending = false,
            state = state,
            onDismiss = { quickAction = QuickAddAction.NONE },
            onSave = viewModel::addBorrowing
        )
        QuickAddAction.ADD_SAVINGS_CONTRIBUTION -> AddSavingsContributionSheet(
            state = state,
            onDismiss = { quickAction = QuickAddAction.NONE },
            onSubmit = viewModel::addSavingsContribution
        )
        QuickAddAction.NONE -> Unit
    }
}

@Composable
private fun DesktopNavigationSidebar(
    items: List<DesktopSidebarItem>,
    currentRoute: String?,
    onSelectRoute: (String) -> Unit
) {
    Surface(
        modifier = Modifier.width(236.dp).fillMaxHeight(),
        color = WallettoThemeTokens.colors.cardBackground,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
            ) {
                WallettoLogoMark(size = 36.dp)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Wallettoᵐᵗ", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(LocalAppStrings.current.desktopWorkspace, style = MaterialTheme.typography.labelSmall, color = WallettoColors.PrimaryGreenBright)
                }
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = WallettoThemeTokens.colors.border.copy(alpha = 0.5f))
            Spacer(Modifier.height(8.dp))

            items.forEach { item ->
                val selected = currentRoute == item.route && item.key != "settings"
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) WallettoColors.PrimaryGreen.copy(alpha = 0.18f) else Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onSelectRoute(item.route) }
                        .testTag("sidebar_${item.key}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = if (selected) WallettoColors.PrimaryGreenBright else WallettoThemeTokens.colors.secondaryText,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) WallettoColors.PrimaryGreenBright else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WallettoNavHost(
    navController: NavHostController,
    viewModel: WallettoViewModel,
    state: com.walletto.mt.presentation.WallettoUiState,
    backupPreview: com.walletto.mt.data.export.BackupPreview?,
    onOpenQuickAdd: (QuickAddAction, Long?) -> Unit
) {
    NavHost(
        navController = navController,
        startDestination = Routes.HOME
    ) {
        composable(Routes.HOME) {
            DashboardScreen(
                state = state,
                onToggleHideBalances = { viewModel.toggleHideBalances(!state.preferences.hideBalances) },
                onSelectPeriod = viewModel::selectPeriod,
                onSetCustomRange = viewModel::setCustomDateRange,
                onOpenCashSources = { navController.navigate(Routes.CASH_SOURCES) },
                onOpenIncomeFolders = { navController.navigate(Routes.INCOME_FOLDERS) },
                onOpenExpenses = { navController.navigate(Routes.EXPENSES) },
                onOpenWallets = { navController.navigate(Routes.WALLETS) },
                onOpenBudgets = { navController.navigate(Routes.BUDGETS) },
                onOpenAnalytics = { navController.navigate(Routes.ANALYTICS) },
                onOpenCalendar = { navController.navigate(Routes.CALENDAR) },
                onOpenSavings = { navController.navigate(Routes.SAVINGS) },
                onOpenDebts = { navController.navigate(Routes.DEBTS) },
                onOpenTransactions = { navController.navigate(Routes.TRANSACTIONS) },
                onOpenProfile = { navController.navigate(Routes.PROFILE) },
                onQuickAddClick = { onOpenQuickAdd(QuickAddAction.MENU, null) }
            )
        }

        composable(Routes.TRANSACTIONS) {
            TransactionsScreen(
                state = state,
                onUpdateTransaction = viewModel::updateTransaction,
                onDeleteTransaction = viewModel::deleteTransaction
            )
        }

        composable(Routes.SAVINGS) {
            SavingsScreen(
                state = state,
                onCreateGoal = viewModel::createSavingsGoal,
                onUpdateGoal = viewModel::updateSavingsGoal,
                onDeleteGoal = viewModel::deleteSavingsGoal,
                onContribute = viewModel::addSavingsContribution,
                onWithdraw = viewModel::withdrawFromSavings,
                onDeleteSavingsTx = viewModel::deleteSavingsTransaction
            )
        }

        composable(Routes.DEBTS) {
            DebtsScreen(
                state = state,
                onAddLendingClick = { onOpenQuickAdd(QuickAddAction.ADD_LENDING, null) },
                onAddBorrowingClick = { onOpenQuickAdd(QuickAddAction.ADD_BORROWING, null) },
                onRecordLendingRepayment = viewModel::recordLendingRepayment,
                onRecordBorrowingRepayment = viewModel::recordBorrowingRepayment,
                onDeleteLending = viewModel::deleteLending,
                onDeleteBorrowing = viewModel::deleteBorrowing
            )
        }

        composable(Routes.PROFILE) {
            ProfileAndSettingsScreen(
                state = state,
                pendingBackupPreview = backupPreview,
                onToggleDarkMode = viewModel::toggleDarkMode,
                onToggleHideBalances = viewModel::toggleHideBalances,
                onSetPin = viewModel::setPin,
                onDisablePin = viewModel::disablePin,
                onToggleBiometric = viewModel::setBiometricEnabled,
                onToggleAutoLock = viewModel::setAutoLockEnabled,
                onToggleBackupReminders = viewModel::setBackupRemindersEnabled,
                onSetLanguage = viewModel::setLanguageCode,
                onSetProfileName = viewModel::setProfileName,
                onSetProfilePhotoUri = viewModel::setProfilePhotoUri,
                onGoogleSignInSuccess = viewModel::onGoogleSignInSuccess,
                onSignOut = viewModel::signOut,
                onTriggerManualSync = viewModel::triggerManualSync,
                onToggleNotification = viewModel::updateNotificationCategory,
                onExportReport = { uri, fmt, rt -> viewModel.exportReport(uri, fmt, rt) },
                onExportBackup = viewModel::exportBackup,
                onInspectBackup = viewModel::inspectBackup,
                onConfirmRestore = viewModel::confirmRestoreBackup,
                onDismissRestorePreview = viewModel::dismissBackupPreview,
                onNavigateToCashSources = { navController.navigate(Routes.CASH_SOURCES) },
                onNavigateToWallets = { navController.navigate(Routes.WALLETS) },
                onNavigateToIncomeFolders = { navController.navigate(Routes.INCOME_FOLDERS) },
                onNavigateToExpenses = { navController.navigate(Routes.EXPENSES) },
                onNavigateToBudgets = { navController.navigate(Routes.BUDGETS) },
                onNavigateToAnalytics = { navController.navigate(Routes.ANALYTICS) },
                onNavigateToCalendar = { navController.navigate(Routes.CALENDAR) }
            )
        }

        composable(Routes.CASH_SOURCES) {
            CashSourcesScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onOpenSource = { id -> navController.navigate(Routes.cashSourceDetail(id)) },
                onOpenPaymentCalendar = { navController.navigate(Routes.CALENDAR) },
                onSaveSource = viewModel::saveCashSource,
                onMoveSource = viewModel::moveCashSource,
                onDeleteSource = viewModel::deleteCashSource
            )
        }

        composable(
            route = Routes.CASH_SOURCE_DETAIL,
            arguments = listOf(navArgument("sourceId") { type = NavType.LongType })
        ) { entry ->
            val sourceId = entry.arguments?.getLong("sourceId") ?: 0L
            CashSourceDetailScreen(
                sourceId = sourceId,
                state = state,
                onBack = { navController.popBackStack() },
                onAddCashEarning = viewModel::addCashEarning,
                onRecordPayment = viewModel::recordCashEarningPayment,
                onDeleteEarning = viewModel::deleteCashEarning
            )
        }

        composable(Routes.INCOME_FOLDERS) {
            IncomeFoldersScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onOpenFolder = { id -> navController.navigate(Routes.incomeFolderDetail(id)) },
                onSaveFolder = viewModel::saveIncomeFolder,
                onMoveFolder = viewModel::moveIncomeFolder,
                onDeleteFolder = viewModel::deleteIncomeFolder
            )
        }

        composable(
            route = Routes.INCOME_FOLDER_DETAIL,
            arguments = listOf(navArgument("folderId") { type = NavType.LongType })
        ) { entry ->
            val folderId = entry.arguments?.getLong("folderId") ?: 0L
            IncomeFolderDetailScreen(
                folderId = folderId,
                state = state,
                onBack = { navController.popBackStack() },
                onAddEarningForFolder = { fId ->
                    onOpenQuickAdd(QuickAddAction.ADD_INCOME, fId)
                },
                onRecordPayment = viewModel::recordEarningPayment,
                onDeleteEarning = viewModel::deleteEarning
            )
        }

        composable(Routes.EXPENSES) {
            ExpensesScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onAddExpense = { onOpenQuickAdd(QuickAddAction.ADD_EXPENSE, null) },
                onSaveCategory = viewModel::saveExpenseCategory,
                onDeleteCategory = viewModel::deleteExpenseCategory
            )
        }

        composable(Routes.WALLETS) {
            WalletsScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onSaveWallet = viewModel::saveWallet,
                onDeleteWallet = viewModel::deleteWallet,
                onTransferClick = { onOpenQuickAdd(QuickAddAction.TRANSFER_MONEY, null) }
            )
        }

        composable(Routes.BUDGETS) {
            BudgetsScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onSaveBudget = viewModel::saveBudget,
                onDeleteBudget = viewModel::deleteBudget
            )
        }

        composable(Routes.ANALYTICS) {
            AnalyticsScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onSelectPeriod = viewModel::selectPeriod
            )
        }

        composable(Routes.CALENDAR) {
            CalendarScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onMarkCashEarningReceived = viewModel::recordCashEarningPayment
            )
        }
    }
}
