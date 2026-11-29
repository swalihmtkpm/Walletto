package com.walletto.mt

import android.app.Application
import com.walletto.mt.core.database.WallettoDatabase
import com.walletto.mt.core.notifications.FinanceReminderWorker
import com.walletto.mt.core.security.SettingsDataStore
import com.walletto.mt.data.export.BackupRestoreManager
import com.walletto.mt.data.export.ReportExportManager
import com.walletto.mt.data.repository.WallettoRepository
import com.walletto.mt.data.sync.CloudSyncEngine
import com.walletto.mt.data.sync.ConnectivityObserver

class AppContainer(application: Application) {
    val applicationContext = application.applicationContext
    val database: WallettoDatabase = WallettoDatabase.getInstance(application)
    val repository: WallettoRepository = WallettoRepository(database)
    val settingsDataStore: SettingsDataStore = SettingsDataStore(application)
    val connectivityObserver: ConnectivityObserver = ConnectivityObserver(application)
    val cloudSyncEngine: CloudSyncEngine = CloudSyncEngine(
        context = application,
        db = database,
        settings = settingsDataStore,
        connectivityObserver = connectivityObserver
    )
    val backupRestoreManager: BackupRestoreManager = BackupRestoreManager(application, database)
    val reportExportManager: ReportExportManager = ReportExportManager(application)
}

class WallettoApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        FinanceReminderWorker.ensureChannel(this)
        FinanceReminderWorker.schedule(this)
    }
}
