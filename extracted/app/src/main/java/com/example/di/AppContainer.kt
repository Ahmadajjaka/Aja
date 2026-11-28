package com.example.di

import android.content.Context
import com.example.R
import com.example.backup.BackupCryptoEngine
import com.example.backup.GoogleDriveApiClient
import com.example.backup.GoogleDriveAuthHelper
import com.example.backup.GoogleDriveBackupRepository
import com.example.backup.KeystoreBackupVault
import com.example.data.local.AlMamoDatabase
import com.example.data.preferences.AppPreferences
import com.example.data.remote.AuthManager
import com.example.data.remote.FirestoreSyncRepository
import com.example.data.repository.AuthRepository
import com.example.data.repository.StoreRepository
import com.example.utils.BackupAndArchiveManager
import com.example.utils.EscPosPrinterManager
import com.example.utils.PdfInvoiceGenerator
import com.google.firebase.firestore.FirebaseFirestore

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    val database: AlMamoDatabase by lazy { AlMamoDatabase.getInstance(appContext) }
    val preferences: AppPreferences by lazy { AppPreferences(appContext) }
    val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
    }
    val authManager: AuthManager by lazy { AuthManager(appContext) }
    val storeRepository: StoreRepository by lazy { StoreRepository(database, preferences) }
    val syncRepository: FirestoreSyncRepository by lazy {
        FirestoreSyncRepository(firestore, database, preferences)
    }
    val authRepository: AuthRepository by lazy { AuthRepository(authManager, syncRepository) }
    val pdfGenerator: PdfInvoiceGenerator by lazy { PdfInvoiceGenerator(appContext) }
    val escPosPrinter: EscPosPrinterManager by lazy { EscPosPrinterManager(appContext) }
    val backupManager: BackupAndArchiveManager by lazy {
        BackupAndArchiveManager(appContext, database, preferences)
    }
    val backupVault: KeystoreBackupVault by lazy { KeystoreBackupVault(appContext) }
    val driveAuthHelper: GoogleDriveAuthHelper by lazy { GoogleDriveAuthHelper(appContext, backupVault) }
    val driveApiClient: GoogleDriveApiClient by lazy { GoogleDriveApiClient() }
    val driveBackupRepository: GoogleDriveBackupRepository by lazy {
        GoogleDriveBackupRepository(
            context = appContext,
            database = database,
            preferences = preferences,
            authManager = authManager,
            syncRepository = syncRepository,
            vault = backupVault,
            driveAuth = driveAuthHelper,
            driveApi = driveApiClient,
            cryptoEngine = BackupCryptoEngine()
        )
    }
}
