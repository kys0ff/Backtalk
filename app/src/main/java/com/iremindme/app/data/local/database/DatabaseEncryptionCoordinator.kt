package com.iremindme.app.data.local.database

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface DatabaseEncryptionState {
    data object Preparing : DatabaseEncryptionState
    data object Migrating : DatabaseEncryptionState
    data object Ready : DatabaseEncryptionState
    data object Failed : DatabaseEncryptionState
}

class DatabaseEncryptionCoordinator(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private val _state = MutableStateFlow<DatabaseEncryptionState>(DatabaseEncryptionState.Preparing)
    private var preparationJob: Job? = null
    private var databaseKey: ByteArray? = null

    val state: StateFlow<DatabaseEncryptionState> = _state.asStateFlow()

    fun start() {
        synchronized(lock) {
            if (_state.value == DatabaseEncryptionState.Ready || preparationJob?.isActive == true) return
            _state.value = DatabaseEncryptionState.Migrating
            preparationJob = scope.launch {
                try {
                    val preparedKey = withContext(Dispatchers.IO) {
                        EncryptedDatabaseBootstrap(appContext).prepare()
                    }
                    synchronized(lock) {
                        databaseKey?.fill(0)
                        databaseKey = preparedKey.copyOf()
                        preparedKey.fill(0)
                        _state.value = DatabaseEncryptionState.Ready
                    }
                } catch (exception: Exception) {
                    Log.e(TAG, "Encrypted database initialization failed", exception)
                    synchronized(lock) {
                        _state.value = DatabaseEncryptionState.Failed
                    }
                }
            }
        }
    }

    fun retry() {
        synchronized(lock) {
            if (_state.value != DatabaseEncryptionState.Failed) return
            _state.value = DatabaseEncryptionState.Preparing
        }
        start()
    }

    suspend fun awaitReady(): ByteArray {
        start()
        val result = state.first {
            it == DatabaseEncryptionState.Ready || it == DatabaseEncryptionState.Failed
        }
        if (result != DatabaseEncryptionState.Ready) {
            throw DatabaseEncryptionException("Encrypted local storage is unavailable.")
        }
        return synchronized(lock) {
            databaseKey?.copyOf()
                ?: throw DatabaseEncryptionException("The local database key is unavailable.")
        }
    }

    private companion object {
        const val TAG = "DatabaseEncryption"
    }
}
