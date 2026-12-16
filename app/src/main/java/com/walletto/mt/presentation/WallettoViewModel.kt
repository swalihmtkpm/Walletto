package com.walletto.mt.presentation

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.walletto.mt.AppContainer
import com.walletto.mt.core.auth.AuthManager
import com.walletto.mt.core.auth.SignedInGoogleUser
import com.walletto.mt.core.database.BudgetEntity
import com.walletto.mt.core.database.CashEarningEntity
import com.walletto.mt.core.database.CashEarningPaymentEntity
import com.walletto.mt.core.database.CashSourceEntity
import com.walletto.mt.core.database.EarningEntity
import com.walletto.mt.core.database.ExpenseCategoryEntity
import com.walletto.mt.core.database.IncomeFolderEntity
import com.walletto.mt.core.database.SavingsGoalEntity
import com.walletto.mt.core.database.SavingsTransactionEntity
import com.walletto.mt.core.database.TransactionEntity
import com.walletto.mt.core.database.UserScope
import com.walletto.mt.core.database.WalletEntity
import com.walletto.mt.core.security.AuthMode
import com.walletto.mt.core.security.SecurityManager
import com.walletto.mt.core.security.UserPreferences
import com.walletto.mt.core.utils.DateFilterPeriod
import com.walletto.mt.core.utils.DateRange
import com.walletto.mt.core.utils.DateUtils
import com.walletto.mt.data.export.BackupPreview
import com.walletto.mt.data.export.ExportFormat
import com.walletto.mt.data.export.ReportType
import com.walletto.mt.data.sync.SyncUiState
import com.walletto.mt.domain.calculator.FinancialCalculationEngine
import com.walletto.mt.domain.calculator.FinancialDashboardSnapshot
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class WallettoUiState(
    val isLoading: Boolean = true,
    val preferences: UserPreferences = UserPreferences(),
    val syncState: SyncUiState = SyncUiState(),
    val selectedPeriod: DateFilterPeriod = DateFilterPeriod.THIS_MONTH,
    val customStartMillis: Long? = null,
    val customEndMillis: Long? = null,
    val activeDateRange: DateRange = DateUtils.rangeForPeriod(DateFilterPeriod.THIS_MONTH),
    val wallets: List<WalletEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val cashSources: List<CashSourceEntity> = emptyList(),
    val incomeFolders: List<IncomeFolderEntity> = emptyList(),
    val expenseCategories: List<ExpenseCategoryEntity> = emptyList(),
    val snapshot: FinancialDashboardSnapshot = FinancialCalculationEngine.buildDashboardSnapshot(
        wallets = emptyList(),
        transactions = emptyList(),
        incomeFolders = emptyList(),
        earnings = emptyList(),
        earningPayments = emptyList(),
        expenseCategories = emptyList(),
        lendings = emptyList(),
        lendingRepayments = emptyList(),
        borrowings = emptyList(),
        borrowingRepayments = emptyList(),
        savingsGoals = emptyList(),
        savingsTransactions = emptyList(),
        budgets = emptyList(),
        activeDateRange = DateUtils.rangeForPeriod(DateFilterPeriod.THIS_MONTH)
    )
)

private data class CoreDbBundle(
    val wallets: List<WalletEntity>,
    val transactions: List<TransactionEntity>,
    val incomeFolders: List<IncomeFolderEntity>,
    val earnings: List<EarningEntity>,
    val earningPayments: List<com.walletto.mt.core.database.EarningPaymentEntity>
)

private data class CashSourcesBundle(
    val cashSources: List<CashSourceEntity>,
    val cashEarnings: List<CashEarningEntity>,
    val cashEarningPayments: List<CashEarningPaymentEntity>
)

private data class DebtSavingsBundle(
    val expenseCategories: List<ExpenseCategoryEntity>,
    val lendings: List<com.walletto.mt.core.database.LendingEntity>,
    val lendingRepayments: List<com.walletto.mt.core.database.LendingRepaymentEntity>,
    val borrowings: List<com.walletto.mt.core.database.BorrowingEntity>,
    val borrowingRepayments: List<com.walletto.mt.core.database.BorrowingRepaymentEntity>
)

private data class GoalsBudgetBundle(
    val savingsGoals: List<SavingsGoalEntity>,
    val savingsTransactions: List<SavingsTransactionEntity>,
    val budgets: List<BudgetEntity>
)

private data class PrefsFilterSyncBundle(
    val prefs: UserPreferences,
    val syncState: SyncUiState,
    val period: DateFilterPeriod,
    val customStart: Long?,
    val customEnd: Long?
)

class WallettoViewModel(private val container: AppContainer) : ViewModel() {
    private val repo = container.repository
    private val settings = container.settingsDataStore
    private val syncEngine = container.cloudSyncEngine
    private val connectivityObserver = container.connectivityObserver

    private val _selectedPeriod = MutableStateFlow(DateFilterPeriod.THIS_MONTH)
    private val _customStart = MutableStateFlow<Long?>(null)
    private val _customEnd = MutableStateFlow<Long?>(null)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val _isUnlocked = MutableStateFlow(false)
    val isUnlocked: StateFlow<Boolean> = _isUnlocked.asStateFlow()

    private val _pendingBackupPreview = MutableStateFlow<BackupPreview?>(null)
    val pendingBackupPreview: StateFlow<BackupPreview?> = _pendingBackupPreview.asStateFlow()

    private val _showGuestMigrationPrompt = MutableStateFlow(false)
    val showGuestMigrationPrompt: StateFlow<Boolean> = _showGuestMigrationPrompt.asStateFlow()

    private val coreBundleFlow = combine(
        repo.walletsFlow,
        repo.transactionsFlow,
        repo.incomeFoldersFlow,
        repo.earningsFlow,
        repo.earningPaymentsFlow
    ) { w, t, f, e, ep -> CoreDbBundle(w, t, f, e, ep) }

    private val cashSourcesBundleFlow = combine(
        repo.cashSourcesFlow,
        repo.cashEarningsFlow,
        repo.cashEarningPaymentsFlow
    ) { cs, ce, cep -> CashSourcesBundle(cs, ce, cep) }

    private val debtBundleFlow = combine(
        repo.expenseCategoriesFlow,
        repo.lendingsFlow,
        repo.lendingRepaymentsFlow,
        repo.borrowingsFlow,
        repo.borrowingRepaymentsFlow
    ) { c, l, lr, b, br -> DebtSavingsBundle(c, l, lr, b, br) }

    private val goalsBundleFlow = combine(
        repo.savingsGoalsFlow,
        repo.savingsTransactionsFlow,
        repo.budgetsFlow
    ) { sg, st, bud -> GoalsBudgetBundle(sg, st, bud) }

    private val prefsFilterSyncFlow = combine(
        settings.preferencesFlow,
        syncEngine.syncState,
        _selectedPeriod,
        _customStart,
        _customEnd
    ) { prefs, sync, period, start, end ->
        PrefsFilterSyncBundle(prefs, sync, period, start, end)
    }

    val uiState: StateFlow<WallettoUiState> = combine(
        prefsFilterSyncFlow,
        coreBundleFlow,
        cashSourcesBundleFlow,
        debtBundleFlow,
        goalsBundleFlow
    ) { pfs, core, cashSrc, debt, goals ->
        val range = DateUtils.rangeForPeriod(pfs.period, pfs.customStart, pfs.customEnd)
        val snapshot = FinancialCalculationEngine.buildDashboardSnapshot(
            wallets = core.wallets,
            transactions = core.transactions,
            incomeFolders = core.incomeFolders,
            earnings = core.earnings,
            earningPayments = core.earningPayments,
            expenseCategories = debt.expenseCategories,
            lendings = debt.lendings,
            lendingRepayments = debt.lendingRepayments,
            borrowings = debt.borrowings,
            borrowingRepayments = debt.borrowingRepayments,
            savingsGoals = goals.savingsGoals,
            savingsTransactions = goals.savingsTransactions,
            budgets = goals.budgets,
            activeDateRange = range,
            cashSources = cashSrc.cashSources,
            cashEarnings = cashSrc.cashEarnings,
            cashEarningPayments = cashSrc.cashEarningPayments
        )
        WallettoUiState(
            isLoading = false,
            preferences = pfs.prefs,
            syncState = pfs.syncState,
            selectedPeriod = pfs.period,
            customStartMillis = pfs.customStart,
            customEndMillis = pfs.customEnd,
            activeDateRange = range,
            wallets = core.wallets,
            transactions = core.transactions,
            cashSources = cashSrc.cashSources,
            incomeFolders = core.incomeFolders,
            expenseCategories = debt.expenseCategories,
            snapshot = snapshot
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WallettoUiState()
    )

    init {
        // 1. Keep repository strictly scoped to the persisted offline activeUserId
        viewModelScope.launch {
            settings.preferencesFlow
                .map { it.activeUserId }
                .distinctUntilChanged()
                .collect { uid ->
                    repo.setActiveUser(uid)
                }
        }

        // 2. Keep SyncUiState pending queue count & last sync timestamp in sync
        viewModelScope.launch {
            combine(
                repo.pendingSyncCountFlow,
                settings.preferencesFlow.map { it.lastSyncMillis }.distinctUntilChanged()
            ) { count, lastSync -> count to lastSync }
                .collect { (count, lastSync) ->
                    syncEngine.updatePendingCount(count, lastSync)
                }
        }

        // 3. Observe connectivity changes -> auto-sync when online & signed into Google
        viewModelScope.launch {
            connectivityObserver.isOnlineFlow.collect { online ->
                syncEngine.updateOnlineState(online)
                if (online) {
                    val prefs = settings.preferencesFlow.first()
                    if (prefs.isGoogleSignedIn) {
                        // Silently restore FirebaseAuth token if needed without blocking offline UX
                        if (AuthManager.currentFirebaseUser() == null) {
                            AuthManager.attemptSilentSignIn(container.applicationContext)
                        }
                        if (AuthManager.currentFirebaseUser()?.uid == prefs.activeUserId) {
                            syncEngine.syncNow(prefs.activeUserId)
                        }
                    }
                }
            }
        }
    }

    private fun emitMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    private fun scheduleBackgroundSyncIfEligible() {
        viewModelScope.launch {
            val prefs = uiState.value.preferences
            if (prefs.isGoogleSignedIn && connectivityObserver.isCurrentlyOnline()) {
                syncEngine.syncNow(prefs.activeUserId)
            }
        }
    }

    // --- AUTHENTICATION & OFFLINE-PERSISTED SESSIONS ---

    fun checkPendingGoogleSignIn() = viewModelScope.launch {
        val pendingUser = AuthManager.consumePendingGoogleSignIn(container.applicationContext) ?: return@launch
        val prefs = settings.preferencesFlow.first()
        if (!prefs.isGoogleSignedIn || prefs.activeUserId != pendingUser.uid) {
            onGoogleSignInSuccess(pendingUser)
        }
    }

    fun onGoogleSignInSuccess(user: SignedInGoogleUser) = viewModelScope.launch {
        val previousMode = uiState.value.preferences.authMode
        settings.persistGoogleSession(
            uid = user.uid,
            displayName = user.displayName,
            email = user.email,
            photoUrl = user.photoUrl,
            createdAtMillis = user.createdAtMillis
        )
        repo.setActiveUser(user.uid)

        // Offer non-destructive migration if user previously created records in Guest mode
        if (previousMode == AuthMode.GUEST && repo.hasGuestLocalData()) {
            _showGuestMigrationPrompt.value = true
        }

        emitMessage("Signed in as ${user.displayName}.")

        if (connectivityObserver.isCurrentlyOnline()) {
            syncEngine.syncUserProfile(
                userId = user.uid,
                displayName = user.displayName,
                email = user.email,
                photoUrl = user.photoUrl
            )
            syncEngine.syncNow(user.uid)
        }
    }

    fun continueAsGuest() = viewModelScope.launch {
        settings.persistGuestSession()
        repo.setActiveUser(UserScope.GUEST)
        emitMessage("Continuing in offline Guest mode.")
    }

    fun migrateGuestDataToCurrentAccount() = viewModelScope.launch {
        val uid = uiState.value.preferences.activeUserId
        if (uid != UserScope.GUEST) {
            repo.migrateGuestDataToUser(uid)
            _showGuestMigrationPrompt.value = false
            emitMessage("Guest records moved to your Google account.")
            scheduleBackgroundSyncIfEligible()
        }
    }

    fun dismissGuestMigrationPrompt() {
        _showGuestMigrationPrompt.value = false
    }

    /**
     * Safe sign-out: NEVER clears local SQLite records!
     * Switches back to the welcome screen while keeping every account's local data safely isolated.
     */
    fun signOut(context: Context) = viewModelScope.launch {
        AuthManager.signOut(context) {
            syncEngine.clearSyncError()
        }
        settings.clearSessionToWelcome()
        repo.setActiveUser(UserScope.GUEST)
        emitMessage("Signed out. Your local data remains safely stored.")
    }

    // --- CLOUD SYNC CONTROLS ---

    fun triggerManualSync() = viewModelScope.launch {
        val prefs = uiState.value.preferences
        if (!prefs.isGoogleSignedIn) {
            emitMessage("Sign in with Google to enable cloud synchronization.")
            return@launch
        }
        if (!connectivityObserver.isCurrentlyOnline()) {
            emitMessage("You are offline. Changes are saved locally and queued for sync.")
            return@launch
        }
        if (AuthManager.currentFirebaseUser() == null) {
            AuthManager.attemptSilentSignIn(container.applicationContext)
        }
        syncEngine.syncUserProfile(
            userId = prefs.activeUserId,
            displayName = prefs.profileName,
            email = prefs.userEmail,
            photoUrl = prefs.profilePhotoUri
        )
        syncEngine.syncNow(prefs.activeUserId)
            .onSuccess { emitMessage(it) }
            .onFailure { emitMessage(it.message ?: "Sync failed. Local data is safe.") }
    }

    // --- FILTERING ---

    fun selectPeriod(period: DateFilterPeriod) {
        _selectedPeriod.value = period
    }

    fun setCustomDateRange(startMillis: Long, endMillis: Long) {
        _customStart.value = startMillis
        _customEnd.value = endMillis
        _selectedPeriod.value = DateFilterPeriod.CUSTOM
    }

    // --- SECURITY & SETTINGS ---

    fun unlockWithPin(pin: String): Boolean {
        val prefs = uiState.value.preferences
        val ok = SecurityManager.verifyPin(pin, prefs.pinHash, prefs.pinSalt)
        if (ok) _isUnlocked.value = true
        return ok
    }

    fun markUnlocked() {
        _isUnlocked.value = true
    }

    fun lockAppIfNeeded() {
        if (AuthManager.isAuthInProgress) return
        val prefs = uiState.value.preferences
        if (prefs.pinEnabled && prefs.autoLockEnabled) {
            _isUnlocked.value = false
        }
    }

    fun toggleDarkMode(enabled: Boolean) = viewModelScope.launch { settings.setDarkMode(enabled) }
    fun toggleHideBalances(hidden: Boolean) = viewModelScope.launch { settings.setHideBalances(hidden) }
    fun setPin(pin: String) = viewModelScope.launch {
        settings.setPin(pin)
        _isUnlocked.value = true
        emitMessage("App PIN enabled.")
    }
    fun disablePin() = viewModelScope.launch {
        settings.disablePin()
        emitMessage("App PIN disabled.")
    }
    fun setBiometricEnabled(enabled: Boolean) = viewModelScope.launch { settings.setBiometricEnabled(enabled) }
    fun setAutoLockEnabled(enabled: Boolean) = viewModelScope.launch { settings.setAutoLockEnabled(enabled) }
    fun setBackupRemindersEnabled(enabled: Boolean) = viewModelScope.launch { settings.setBackupRemindersEnabled(enabled) }
    fun setLanguageCode(code: String) = viewModelScope.launch {
        settings.setLanguageCode(code)
        emitMessage(com.walletto.mt.core.localization.stringsForLanguage(code).languageUpdatedToast)
    }
    fun setProfileName(name: String) = viewModelScope.launch {
        settings.setProfileName(name)
        emitMessage("Profile name updated.")
        val prefs = uiState.value.preferences
        if (prefs.isGoogleSignedIn && connectivityObserver.isCurrentlyOnline()) {
            syncEngine.syncUserProfile(prefs.activeUserId, name, prefs.userEmail, prefs.profilePhotoUri)
        }
    }
    fun setProfilePhotoUri(uri: String) = viewModelScope.launch {
        settings.setProfilePhotoUri(uri)
        emitMessage("Profile picture updated.")
        val prefs = uiState.value.preferences
        if (prefs.isGoogleSignedIn && connectivityObserver.isCurrentlyOnline()) {
            syncEngine.syncUserProfile(prefs.activeUserId, prefs.profileName, prefs.userEmail, uri)
        }
    }
    fun updateNotificationCategory(category: String, enabled: Boolean) = viewModelScope.launch {
        settings.updateNotificationSetting(category, enabled)
    }

    // --- DEDICATED CASH SOURCES MANAGEMENT ---

    fun saveCashSource(source: CashSourceEntity) = viewModelScope.launch {
        repo.saveCashSource(source)
        emitMessage("Cash source '${source.name}' saved.")
        scheduleBackgroundSyncIfEligible()
    }

    fun moveCashSource(source: CashSourceEntity, direction: Int) = viewModelScope.launch {
        val list = uiState.value.cashSources.toMutableList()
        val idx = list.indexOfFirst { it.id == source.id }
        val target = idx + direction
        if (idx >= 0 && target in list.indices) {
            val item = list.removeAt(idx)
            list.add(target, item)
            repo.reorderCashSources(list)
            scheduleBackgroundSyncIfEligible()
        }
    }

    fun deleteCashSource(source: CashSourceEntity) = viewModelScope.launch {
        repo.deleteCashSourceSafely(source)
            .onSuccess {
                emitMessage("Cash source deleted.")
                scheduleBackgroundSyncIfEligible()
            }
            .onFailure { emitMessage(it.message ?: "Cannot delete cash source.") }
    }

    fun addCashEarning(
        sourceId: Long,
        personName: String,
        customerName: String,
        serviceDescription: String,
        totalAmountPaise: Long,
        initialPaidPaise: Long,
        status: String,
        destinationWalletId: Long?,
        dateMillis: Long,
        expectedPaymentDateMillis: Long?,
        actualPaymentDateMillis: Long?,
        paymentMethod: String,
        notes: String
    ) = viewModelScope.launch {
        repo.addCashEarning(
            sourceId = sourceId,
            personName = personName,
            customerName = customerName,
            serviceDescription = serviceDescription,
            totalAmountPaise = totalAmountPaise,
            initialPaidPaise = initialPaidPaise,
            status = status,
            destinationWalletId = destinationWalletId,
            dateMillis = dateMillis,
            expectedPaymentDateMillis = expectedPaymentDateMillis,
            actualPaymentDateMillis = actualPaymentDateMillis,
            paymentMethod = paymentMethod,
            notes = notes
        )
            .onSuccess {
                emitMessage("Cash earning saved locally.")
                scheduleBackgroundSyncIfEligible()
            }
            .onFailure { emitMessage(it.message ?: "Failed to save cash earning.") }
    }

    fun recordCashEarningPayment(
        cashEarningId: Long,
        walletId: Long,
        amountPaise: Long,
        paymentDateMillis: Long,
        paymentMethod: String,
        notes: String
    ) = viewModelScope.launch {
        repo.recordCashEarningPayment(
            cashEarningId = cashEarningId,
            walletId = walletId,
            amountPaise = amountPaise,
            paymentDateMillis = paymentDateMillis,
            paymentMethod = paymentMethod,
            notes = notes
        )
            .onSuccess {
                emitMessage("Payment received & destination wallet updated.")
                scheduleBackgroundSyncIfEligible()
            }
            .onFailure { emitMessage(it.message ?: "Failed to record payment.") }
    }

    fun deleteCashEarning(cashEarningId: Long) = viewModelScope.launch {
        repo.deleteCashEarning(cashEarningId)
        emitMessage("Cash earning deleted and balances recalculated.")
        scheduleBackgroundSyncIfEligible()
    }

    // --- WALLETS ---

    fun saveWallet(wallet: WalletEntity) = viewModelScope.launch {
        repo.saveWallet(wallet)
        emitMessage("Wallet '${wallet.name}' saved.")
        scheduleBackgroundSyncIfEligible()
    }

    fun deleteWallet(wallet: WalletEntity) = viewModelScope.launch {
        repo.deleteWalletSafely(wallet)
            .onSuccess {
                emitMessage("Wallet deleted.")
                scheduleBackgroundSyncIfEligible()
            }
            .onFailure { emitMessage(it.message ?: "Unable to delete wallet.") }
    }

    fun transferMoney(
        fromWalletId: Long,
        toWalletId: Long,
        amountPaise: Long,
        dateMillis: Long,
        description: String,
        notes: String
    ) = viewModelScope.launch {
        repo.transferBetweenWallets(fromWalletId, toWalletId, amountPaise, dateMillis, description, notes)
            .onSuccess {
                emitMessage("Internal wallet transfer recorded.")
                scheduleBackgroundSyncIfEligible()
            }
            .onFailure { emitMessage(it.message ?: "Transfer failed.") }
    }

    // --- INCOME FOLDERS & EARNINGS ---

    fun saveIncomeFolder(folder: IncomeFolderEntity) = viewModelScope.launch {
        repo.saveIncomeFolder(folder)
        emitMessage("Income folder '${folder.name}' saved.")
        scheduleBackgroundSyncIfEligible()
    }

    fun moveIncomeFolder(folder: IncomeFolderEntity, direction: Int) = viewModelScope.launch {
        val list = uiState.value.incomeFolders.toMutableList()
        val idx = list.indexOfFirst { it.id == folder.id }
        val target = idx + direction
        if (idx >= 0 && target in list.indices) {
            val item = list.removeAt(idx)
            list.add(target, item)
            repo.reorderIncomeFolders(list)
            scheduleBackgroundSyncIfEligible()
        }
    }

    fun deleteIncomeFolder(folder: IncomeFolderEntity) = viewModelScope.launch {
        repo.deleteIncomeFolderSafely(folder)
            .onSuccess {
                emitMessage("Income folder deleted.")
                scheduleBackgroundSyncIfEligible()
            }
            .onFailure { emitMessage(it.message ?: "Cannot delete folder.") }
    }

    fun addEarning(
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
    ) = viewModelScope.launch {
        repo.addEarning(
            folderId, customerName, serviceDescription, totalAmountPaise, initialPaidPaise,
            status, walletId, dateMillis, expectedPaymentDateMillis, paymentMethod, notes, attachmentUri
        )
            .onSuccess {
                emitMessage("Earning recorded successfully.")
                scheduleBackgroundSyncIfEligible()
            }
            .onFailure { emitMessage(it.message ?: "Failed to record earning.") }
    }

    fun recordEarningPayment(
        earningId: Long,
        walletId: Long,
        amountPaise: Long,
        dateMillis: Long,
        paymentMethod: String,
        notes: String
    ) = viewModelScope.launch {
        repo.recordEarningPayment(earningId, walletId, amountPaise, dateMillis, paymentMethod, notes)
            .onSuccess {
                emitMessage("Payment recorded and wallet balance updated.")
                scheduleBackgroundSyncIfEligible()
            }
            .onFailure { emitMessage(it.message ?: "Failed to record payment.") }
    }

    fun updateEarning(earning: EarningEntity) = viewModelScope.launch {
        repo.updateEarningMetadata(earning)
        emitMessage("Earning updated.")
        scheduleBackgroundSyncIfEligible()
    }

    fun deleteEarning(earningId: Long) = viewModelScope.launch {
        repo.deleteEarning(earningId)
        emitMessage("Earning and linked payments removed.")
        scheduleBackgroundSyncIfEligible()
    }

    // --- EXPENSES & CATEGORIES ---

    fun saveExpenseCategory(category: ExpenseCategoryEntity) = viewModelScope.launch {
        repo.saveExpenseCategory(category)
        emitMessage("Expense category '${category.name}' saved.")
        scheduleBackgroundSyncIfEligible()
    }

    fun moveExpenseCategory(category: ExpenseCategoryEntity, direction: Int) = viewModelScope.launch {
        val list = uiState.value.expenseCategories.toMutableList()
        val idx = list.indexOfFirst { it.id == category.id }
        val target = idx + direction
        if (idx >= 0 && target in list.indices) {
            val item = list.removeAt(idx)
            list.add(target, item)
            repo.reorderExpenseCategories(list)
            scheduleBackgroundSyncIfEligible()
        }
    }

    fun deleteExpenseCategory(category: ExpenseCategoryEntity, reassignToId: Long? = null) = viewModelScope.launch {
        repo.deleteExpenseCategorySafely(category, reassignToId)
            .onSuccess {
                emitMessage("Expense category deleted.")
                scheduleBackgroundSyncIfEligible()
            }
            .onFailure { emitMessage(it.message ?: "Cannot delete category.") }
    }

    fun addExpense(
        title: String,
        amountPaise: Long,
        categoryId: Long,
        walletId: Long,
        dateMillis: Long,
        paymentMethod: String,
        description: String,
        notes: String,
        receiptUri: String?
    ) = viewModelScope.launch {
        repo.addExpense(title, amountPaise, categoryId, walletId, dateMillis, paymentMethod, description, notes, receiptUri)
            .onSuccess {
                emitMessage("Expense saved.")
                scheduleBackgroundSyncIfEligible()
            }
            .onFailure { emitMessage(it.message ?: "Failed to save expense.") }
    }

    // --- LENDING & BORROWING ---

    fun addLending(
        personName: String,
        amountPaise: Long,
        walletId: Long,
        lendingDateMillis: Long,
        expectedReturnDateMillis: Long?,
        description: String,
        notes: String
    ) = viewModelScope.launch {
        repo.addLending(personName, amountPaise, walletId, lendingDateMillis, expectedReturnDateMillis, description, notes)
            .onSuccess {
                emitMessage("Lending record added.")
                scheduleBackgroundSyncIfEligible()
            }
            .onFailure { emitMessage(it.message ?: "Failed to record lending.") }
    }

    fun recordLendingRepayment(
        lendingId: Long,
        walletId: Long,
        amountPaise: Long,
        dateMillis: Long,
        notes: String
    ) = viewModelScope.launch {
        repo.recordLendingRepayment(lendingId, walletId, amountPaise, dateMillis, notes)
            .onSuccess {
                emitMessage("Lending repayment received.")
                scheduleBackgroundSyncIfEligible()
            }
            .onFailure { emitMessage(it.message ?: "Failed to record repayment.") }
    }

    fun deleteLending(lendingId: Long) = viewModelScope.launch {
        repo.deleteLending(lendingId)
        emitMessage("Lending record deleted.")
        scheduleBackgroundSyncIfEligible()
    }

    fun addBorrowing(
        lenderName: String,
        amountPaise: Long,
        walletId: Long,
        borrowingDateMillis: Long,
        expectedRepaymentDateMillis: Long?,
        description: String,
        notes: String
    ) = viewModelScope.launch {
        repo.addBorrowing(lenderName, amountPaise, walletId, borrowingDateMillis, expectedRepaymentDateMillis, description, notes)
            .onSuccess {
                emitMessage("Borrowing record added.")
                scheduleBackgroundSyncIfEligible()
            }
            .onFailure { emitMessage(it.message ?: "Failed to record borrowing.") }
    }

    fun recordBorrowingRepayment(
        borrowingId: Long,
        walletId: Long,
        amountPaise: Long,
        dateMillis: Long,
        notes: String
    ) = viewModelScope.launch {
        repo.recordBorrowingRepayment(borrowingId, walletId, amountPaise, dateMillis, notes)
            .onSuccess {
                emitMessage("Debt repayment recorded.")
                scheduleBackgroundSyncIfEligible()
            }
            .onFailure { emitMessage(it.message ?: "Failed to record repayment.") }
    }

    fun deleteBorrowing(borrowingId: Long) = viewModelScope.launch {
        repo.deleteBorrowing(borrowingId)
        emitMessage("Borrowing record deleted.")
        scheduleBackgroundSyncIfEligible()
    }

    // --- SAVINGS ---

    fun createSavingsGoal(
        goal: SavingsGoalEntity,
        initialContributionPaise: Long,
        sourceWalletId: Long?
    ) = viewModelScope.launch {
        repo.createSavingsGoal(goal, initialContributionPaise, sourceWalletId)
            .onSuccess {
                emitMessage("Savings goal '${goal.name}' created.")
                scheduleBackgroundSyncIfEligible()
            }
            .onFailure { emitMessage(it.message ?: "Failed to create savings goal.") }
    }

    fun updateSavingsGoal(goal: SavingsGoalEntity) = viewModelScope.launch {
        repo.updateSavingsGoal(goal)
        emitMessage("Savings goal updated.")
        scheduleBackgroundSyncIfEligible()
    }

    fun addSavingsContribution(
        goalId: Long,
        walletId: Long,
        amountPaise: Long,
        dateMillis: Long,
        description: String
    ) = viewModelScope.launch {
        repo.addSavingsContribution(goalId, walletId, amountPaise, dateMillis, description)
            .onSuccess {
                emitMessage("Transferred to savings goal.")
                scheduleBackgroundSyncIfEligible()
            }
            .onFailure { emitMessage(it.message ?: "Contribution failed.") }
    }

    fun withdrawFromSavings(
        goalId: Long,
        targetWalletId: Long,
        amountPaise: Long,
        dateMillis: Long,
        description: String
    ) = viewModelScope.launch {
        repo.withdrawFromSavings(goalId, targetWalletId, amountPaise, dateMillis, description)
            .onSuccess {
                emitMessage("Withdrawn from savings to wallet.")
                scheduleBackgroundSyncIfEligible()
            }
            .onFailure { emitMessage(it.message ?: "Withdrawal failed.") }
    }

    fun deleteSavingsTransaction(tx: SavingsTransactionEntity) = viewModelScope.launch {
        repo.deleteSavingsTransaction(tx)
        emitMessage("Savings entry removed and wallet recalculated.")
        scheduleBackgroundSyncIfEligible()
    }

    fun deleteSavingsGoal(goalId: Long) = viewModelScope.launch {
        repo.deleteSavingsGoal(goalId)
        emitMessage("Savings goal deleted.")
        scheduleBackgroundSyncIfEligible()
    }

    // --- BUDGETS ---

    fun saveBudget(budget: BudgetEntity) = viewModelScope.launch {
        repo.saveBudget(budget)
        emitMessage("Budget '${budget.name}' saved.")
        scheduleBackgroundSyncIfEligible()
    }

    fun deleteBudget(budgetId: Long) = viewModelScope.launch {
        repo.deleteBudget(budgetId)
        emitMessage("Budget deleted.")
        scheduleBackgroundSyncIfEligible()
    }

    // --- TRANSACTIONS ---

    fun updateTransaction(tx: TransactionEntity) = viewModelScope.launch {
        repo.updateTransaction(tx)
        emitMessage("Transaction updated and balances recalculated.")
        scheduleBackgroundSyncIfEligible()
    }

    fun deleteTransaction(tx: TransactionEntity) = viewModelScope.launch {
        repo.deleteTransactionAtomically(tx)
        emitMessage("Transaction deleted and balances recalculated.")
        scheduleBackgroundSyncIfEligible()
    }

    // --- EXPORT & BACKUP / RESTORE ---

    fun exportReport(uri: Uri, format: ExportFormat, reportType: ReportType, folderId: Long? = null) =
        viewModelScope.launch {
            val state = uiState.value
            container.reportExportManager.exportReport(
                uri = uri,
                format = format,
                reportType = reportType,
                snapshot = state.snapshot,
                transactions = state.transactions,
                dateRange = state.activeDateRange,
                folderId = folderId
            )
                .onSuccess { emitMessage(it) }
                .onFailure { emitMessage(it.message ?: "Export failed.") }
        }

    fun exportBackup(uri: Uri, passphrase: String?) = viewModelScope.launch {
        val uid = uiState.value.preferences.activeUserId
        container.backupRestoreManager.exportBackupToUri(uri, uid, passphrase)
            .onSuccess {
                settings.setLastBackupMillis(System.currentTimeMillis())
                emitMessage(it)
            }
            .onFailure { emitMessage(it.message ?: "Backup failed.") }
    }

    fun inspectBackup(uri: Uri, passphrase: String? = null, onNeedsPassphrase: () -> Unit = {}) =
        viewModelScope.launch {
            val uid = uiState.value.preferences.activeUserId
            container.backupRestoreManager.inspectBackupUri(uri, uid, passphrase)
                .onSuccess { _pendingBackupPreview.value = it }
                .onFailure { err ->
                    if (err.message == "ENCRYPTED_PASSPHRASE_REQUIRED") {
                        onNeedsPassphrase()
                    } else {
                        emitMessage(err.message ?: "Invalid backup file.")
                    }
                }
        }

    fun dismissBackupPreview() {
        _pendingBackupPreview.value = null
    }

    fun confirmRestoreBackup() = viewModelScope.launch {
        val preview = _pendingBackupPreview.value ?: return@launch
        val uid = uiState.value.preferences.activeUserId
        container.backupRestoreManager.restoreFromValidatedJson(preview.rawJson, uid)
            .onSuccess {
                _pendingBackupPreview.value = null
                emitMessage("Backup restored successfully.")
                scheduleBackgroundSyncIfEligible()
            }
            .onFailure { emitMessage(it.message ?: "Restore failed.") }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return WallettoViewModel(container) as T
                }
            }
    }
}
