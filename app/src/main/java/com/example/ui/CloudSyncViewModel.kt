package com.example.ui

import android.util.Log
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.LedgerEntry
import com.example.data.OpenBotMessage
import com.example.data.OpenBotUiState
import com.example.data.VoltGridConfigDoc
import com.example.data.VoltGridFirestoreRepository
import com.example.data.VoltGridUiState
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed interface CloudStreamState<out T> {
    data object Loading : CloudStreamState<Nothing>
    data class Success<T>(val data: T) : CloudStreamState<T>
    data class Error(val message: String) : CloudStreamState<Nothing>
}

enum class CloudSyncStatus(val label: String) {
    SYNCING("Syncing"),
    SYNCED("Synced"),
    ERROR("Sync error")
}

@Immutable
data class CloudSyncUiState(
    val status: CloudSyncStatus = CloudSyncStatus.SYNCING,
    val lastSyncedLabel: String? = null,
    val errorMessage: String? = null
)

class CloudSyncViewModel(
    private val repository: VoltGridFirestoreRepository,
    private val currentUserId: String
) : ViewModel() {

    companion object {
        private const val TAG = "CloudSyncVM"
        private const val STOP_TIMEOUT_MS = 5_000L
        private const val CONFIG_DEBOUNCE_MS = 900L
    }

    private val _syncState = MutableStateFlow(CloudSyncUiState())
    val syncState: StateFlow<CloudSyncUiState> = _syncState.asStateFlow()

    private val syncedLedgerIds = mutableSetOf<Long>()
    private val syncedFrameIds = mutableSetOf<String>()
    private var configSaveJob: Job? = null
    private var lastSavedConfigFingerprint: String? = null
    private var initialHydrationDone = false

    val remoteConfig: StateFlow<CloudStreamState<VoltGridConfigDoc?>> =
        repository.observeDeskConfig(currentUserId)
            .map<VoltGridConfigDoc?, CloudStreamState<VoltGridConfigDoc?>> { CloudStreamState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                val msg = (firestoreError ?: error).message ?: "Failed to sync desk configuration"
                Log.w(TAG, "Error observing desk config", firestoreError ?: error)
                markError(msg)
                emit(CloudStreamState.Error(msg))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CloudStreamState.Loading)

    val remoteLedger: StateFlow<CloudStreamState<List<LedgerEntry>>> =
        repository.observeLedgerEntries(currentUserId)
            .map<List<LedgerEntry>, CloudStreamState<List<LedgerEntry>>> { CloudStreamState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                val msg = (firestoreError ?: error).message ?: "Failed to sync execution ledger"
                Log.w(TAG, "Error observing ledger", firestoreError ?: error)
                markError(msg)
                emit(CloudStreamState.Error(msg))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CloudStreamState.Loading)

    val remoteOpenBotFrames: StateFlow<CloudStreamState<List<OpenBotMessage>>> =
        repository.observeOpenBotFrames(currentUserId)
            .map<List<OpenBotMessage>, CloudStreamState<List<OpenBotMessage>>> { CloudStreamState.Success(it) }
            .catch { error ->
                val firestoreError = unwrapFirestoreError(error)
                if (firestoreError == null && error is CancellationException) throw error
                val msg = (firestoreError ?: error).message ?: "Failed to sync OpenBot frames"
                Log.w(TAG, "Error observing OpenBot frames", firestoreError ?: error)
                markError(msg)
                emit(CloudStreamState.Error(msg))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CloudStreamState.Loading)

    fun registerUserProfile(user: FirebaseUser) {
        viewModelScope.launch {
            val result = repository.upsertUserProfile(user)
            result.onSuccess { markSynced() }
                .onFailure { err -> markError(err.localizedMessage ?: "Profile sync failed") }
        }
    }

    fun markInitialConfigHydrated(grid: VoltGridUiState, openBot: OpenBotUiState) {
        initialHydrationDone = true
        lastSavedConfigFingerprint = fingerprintFor(VoltGridConfigDoc.fromStates(currentUserId, grid, openBot))
        markSynced()
    }

    fun seedKnownLedgerIds(entries: List<LedgerEntry>) {
        entries.forEach { syncedLedgerIds.add(it.id) }
    }

    fun seedKnownFrameIds(frames: List<OpenBotMessage>) {
        frames.forEach { syncedFrameIds.add(it.id) }
    }

    fun scheduleConfigSync(grid: VoltGridUiState, openBot: OpenBotUiState, immediate: Boolean = false) {
        if (!initialHydrationDone && !immediate) return
        val doc = VoltGridConfigDoc.fromStates(currentUserId, grid, openBot)
        val fp = fingerprintFor(doc)
        if (!immediate && fp == lastSavedConfigFingerprint) return

        configSaveJob?.cancel()
        configSaveJob = viewModelScope.launch {
            if (!immediate) delay(CONFIG_DEBOUNCE_MS)
            _syncState.update { it.copy(status = CloudSyncStatus.SYNCING, errorMessage = null) }
            repository.saveDeskConfig(currentUserId, doc)
                .onSuccess {
                    lastSavedConfigFingerprint = fp
                    markSynced()
                }
                .onFailure { err ->
                    markError(err.localizedMessage ?: "Unable to save settings to cloud")
                }
        }
    }

    fun syncNewLedgerEntries(currentLedger: List<LedgerEntry>) {
        val unseen = currentLedger.filter { it.id !in syncedLedgerIds }
        if (unseen.isEmpty()) return
        unseen.forEach { syncedLedgerIds.add(it.id) }

        viewModelScope.launch {
            repository.appendLedgerEntries(currentUserId, unseen)
                .onSuccess { markSynced() }
                .onFailure { err ->
                    unseen.forEach { syncedLedgerIds.remove(it.id) }
                    markError(err.localizedMessage ?: "Unable to sync ledger entries")
                }
        }
    }

    fun syncNewOpenBotFrames(currentFrames: List<OpenBotMessage>) {
        val unseen = currentFrames.filter { it.id !in syncedFrameIds }
        if (unseen.isEmpty()) return
        unseen.forEach { syncedFrameIds.add(it.id) }

        viewModelScope.launch {
            repository.appendOpenBotFrames(currentUserId, unseen)
                .onSuccess { markSynced() }
                .onFailure { err ->
                    unseen.forEach { syncedFrameIds.remove(it.id) }
                    markError(err.localizedMessage ?: "Unable to sync OpenBot frames")
                }
        }
    }

    fun clearCloudLedger(remainingBaseline: List<LedgerEntry>) {
        syncedLedgerIds.clear()
        remainingBaseline.forEach { syncedLedgerIds.add(it.id) }
        viewModelScope.launch {
            repository.clearLedgerEntries(currentUserId)
                .onSuccess { markSynced() }
                .onFailure { err -> markError(err.localizedMessage ?: "Unable to clear cloud ledger") }
        }
    }

    fun clearCloudOpenBotFrames() {
        syncedFrameIds.clear()
        viewModelScope.launch {
            repository.clearOpenBotFrames(currentUserId)
                .onSuccess { markSynced() }
                .onFailure { err -> markError(err.localizedMessage ?: "Unable to clear OpenBot history") }
        }
    }

    private fun markSynced() {
        val now = SimpleDateFormat("HH:mm", Locale.US).format(Date())
        _syncState.update {
            CloudSyncUiState(
                status = CloudSyncStatus.SYNCED,
                lastSyncedLabel = now,
                errorMessage = null
            )
        }
    }

    private fun markError(message: String) {
        _syncState.update {
            it.copy(
                status = CloudSyncStatus.ERROR,
                errorMessage = message
            )
        }
    }

    private fun fingerprintFor(doc: VoltGridConfigDoc): String =
        listOf(
            doc.profileId,
            doc.marketModel,
            doc.strategyPreset ?: "CUSTOM",
            "%.2f".format(Locale.US, doc.buyTriggerRon),
            "%.2f".format(Locale.US, doc.sellTriggerRon),
            "%.0f".format(Locale.US, doc.socFloorPercent),
            doc.agentEnabled,
            doc.negativePriceGuardEnabled,
            doc.autoTradeEquitiesEnabled,
            doc.solarRegion,
            doc.skyCondition,
            doc.solarSmartChargeEnabled,
            "%.1f".format(Locale.US, doc.currentSocPercent),
            "%.2f".format(Locale.US, doc.gridSessionPnlRon),
            "%.2f".format(Locale.US, doc.realizedEquityPnlRon),
            doc.neutralConditionsLocked,
            doc.autoApplyConsensus
        ).joinToString("|")

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
}
