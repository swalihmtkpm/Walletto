package com.walletto.mt

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.walletto.mt.core.design.WallettoColors
import com.walletto.mt.core.design.WallettoTheme
import com.walletto.mt.core.design.WallettoThemeTokens
import com.walletto.mt.presentation.PinLockScreen
import com.walletto.mt.presentation.SplashScreen
import com.walletto.mt.presentation.WallettoViewModel
import com.walletto.mt.presentation.analytics.AnalyticsScreen
import com.walletto.mt.presentation.budget.BudgetsScreen
import com.walletto.mt.presentation.calendar.CalendarScreen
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

    const val INCOME_FOLDERS = "income_folders"
    const val INCOME_FOLDER_DETAIL = "income_folder_detail/{folderId}"
    const val EXPENSES = "expenses"
    const val WALLETS = "wallets"
    const val BUDGETS = "budgets"
    const val ANALYTICS = "analytics"
    const val CALENDAR = "calendar"

    fun incomeFolderDetail(folderId: Long) = "income_folder_detail/$folderId"
}

private data class BottomNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
fun WallettoApp(viewModel: WallettoViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isUnlocked by viewModel.isUnlocked.collectAsStateWithLifecycle()
    val backupPreview by viewModel.pendingBackupPreview.collectAsStateWithLifecycle()

    var showSplash by remember { mutableStateOf(true) }

    WallettoTheme(darkTheme = state.preferences.isDarkMode) {
        if (showSplash) {
            SplashScreen(onFinished = { showSplash = false })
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
                backupPreview = backupPreview
            )
        }
    }
}

@Composable
private fun WallettoMainShell(
    viewModel: WallettoViewModel,
    state: com.walletto.mt.presentation.WallettoUiState,
    backupPreview: com.walletto.mt.data.export.BackupPreview?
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

    val bottomTabs = remember {
        listOf(
            BottomNavTab(Routes.HOME, "Home", Icons.Filled.Home, Icons.Outlined.Home),
            BottomNavTab(Routes.TRANSACTIONS, "History", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong),
            BottomNavTab(Routes.SAVINGS, "Savings", Icons.Filled.Savings, Icons.Outlined.Savings),
            BottomNavTab(Routes.DEBTS, "Debts", Icons.Filled.AccountBalance, Icons.Outlined.AccountBalance),
            BottomNavTab(Routes.PROFILE, "Profile", Icons.Filled.Person, Icons.Outlined.Person)
        )
    }

    val topLevelRoutes = remember { bottomTabs.map { it.route }.toSet() }
    val isTopLevel = currentRoute in topLevelRoutes

    Scaffold(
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
            if (isTopLevel) {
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
                        onOpenIncomeFolders = { navController.navigate(Routes.INCOME_FOLDERS) },
                        onOpenExpenses = { navController.navigate(Routes.EXPENSES) },
                        onOpenWallets = { navController.navigate(Routes.WALLETS) },
                        onOpenBudgets = { navController.navigate(Routes.BUDGETS) },
                        onOpenAnalytics = { navController.navigate(Routes.ANALYTICS) },
                        onOpenCalendar = { navController.navigate(Routes.CALENDAR) },
                        onOpenSavings = { navController.navigate(Routes.SAVINGS) },
                        onOpenDebts = { navController.navigate(Routes.DEBTS) },
                        onOpenTransactions = { navController.navigate(Routes.TRANSACTIONS) },
                        onQuickAddClick = { quickAction = QuickAddAction.MENU }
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
                        onAddLendingClick = { quickAction = QuickAddAction.ADD_LENDING },
                        onAddBorrowingClick = { quickAction = QuickAddAction.ADD_BORROWING },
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
                        onSetLanguage = viewModel::setLanguageCode,
                        onSetProfileName = viewModel::setProfileName,
                        onToggleNotification = viewModel::updateNotificationCategory,
                        onExportReport = { uri, fmt, rt -> viewModel.exportReport(uri, fmt, rt) },
                        onExportBackup = viewModel::exportBackup,
                        onInspectBackup = viewModel::inspectBackup,
                        onConfirmRestore = viewModel::confirmRestoreBackup,
                        onDismissRestorePreview = viewModel::dismissBackupPreview,
                        onNavigateToWallets = { navController.navigate(Routes.WALLETS) },
                        onNavigateToIncomeFolders = { navController.navigate(Routes.INCOME_FOLDERS) },
                        onNavigateToExpenses = { navController.navigate(Routes.EXPENSES) },
                        onNavigateToBudgets = { navController.navigate(Routes.BUDGETS) },
                        onNavigateToAnalytics = { navController.navigate(Routes.ANALYTICS) },
                        onNavigateToCalendar = { navController.navigate(Routes.CALENDAR) }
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
                            preselectedIncomeFolderId = fId
                            quickAction = QuickAddAction.ADD_INCOME
                        },
                        onRecordPayment = viewModel::recordEarningPayment,
                        onDeleteEarning = viewModel::deleteEarning
                    )
                }

                composable(Routes.EXPENSES) {
                    ExpensesScreen(
                        state = state,
                        onBack = { navController.popBackStack() },
                        onAddExpense = { quickAction = QuickAddAction.ADD_EXPENSE },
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
                        onTransferClick = { quickAction = QuickAddAction.TRANSFER_MONEY }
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
                        onBack = { navController.popBackStack() }
                    )
                }
            }
        }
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
