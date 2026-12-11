package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class VoltGridFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    companion object {
        private const val COLLECTION_USERS = "users"
        private const val SUB_DESK_CONFIG = "desk_config"
        private const val SUB_LEDGER_ENTRIES = "ledger_entries"
        private const val SUB_OPENBOT_FRAMES = "openbot_frames"
        private const val PRIMARY_CONFIG_ID = "primary"
        private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
    }

    private fun requireAuthenticatedUid(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUserId != null && uid != expectedUserId) {
            throw IllegalStateException("Signed-in user changed; refusing cross-user Firestore operation.")
        }
        return uid
    }

    private fun userDoc(uid: String) = db.collection(COLLECTION_USERS).document(uid)

    private fun primaryConfigDoc(uid: String) =
        userDoc(uid).collection(SUB_DESK_CONFIG).document(PRIMARY_CONFIG_ID)

    private fun ledgerCollection(uid: String) =
        userDoc(uid).collection(SUB_LEDGER_ENTRIES)

    private fun openBotCollection(uid: String) =
        userDoc(uid).collection(SUB_OPENBOT_FRAMES)

    suspend fun upsertUserProfile(user: FirebaseUser): Result<Unit> {
        val path = "$COLLECTION_USERS/${user.uid}"
        return try {
            val uid = requireAuthenticatedUid(user.uid)
            val docRef = userDoc(uid)
            val displayName = user.displayName?.trim()?.takeIf { it.isNotEmpty() }?.take(80)
                ?: user.email?.substringBefore("@")?.takeIf { it.isNotEmpty() }?.take(80)
                ?: "VoltGrid Operator"
            val email = user.email?.trim()?.takeIf { it.length >= 3 }?.take(160)
            val photoUrl = user.photoUrl?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.take(500)

            val existing = docRef.get().await()
            if (!existing.exists()) {
                val createMap = buildMap<String, Any> {
                    put("userId", uid)
                    put("displayName", displayName)
                    if (email != null) put("email", email)
                    if (photoUrl != null) put("photoUrl", photoUrl)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(createMap).await()
            } else {
                val updateMap = buildMap<String, Any> {
                    put("displayName", displayName)
                    put("email", email ?: FieldValue.delete())
                    put("photoUrl", photoUrl ?: FieldValue.delete())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updateMap).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeDeskConfig(userId: String): Flow<VoltGridConfigDoc?> = flow {
        val uid = requireAuthenticatedUid(userId)
        val docRef = primaryConfigDoc(uid)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            VoltGridConfigDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveDeskConfig(userId: String, config: VoltGridConfigDoc): Result<Unit> {
        val path = "$COLLECTION_USERS/$userId/$SUB_DESK_CONFIG/$PRIMARY_CONFIG_ID"
        return try {
            val uid = requireAuthenticatedUid(userId)
            val docRef = primaryConfigDoc(uid)
            val safeProfileId = config.profileId.take(64).takeIf { VALID_ID_REGEX.matches(it) }
                ?: BessCatalog.singleHouseProfile.id
            val safePreset = config.strategyPreset?.takeIf { raw ->
                StrategyPreset.entries.any { it.name == raw }
            }

            val baseFields = buildMap<String, Any> {
                put("profileId", safeProfileId)
                put("marketModel", config.resolveMarketModel().name)
                put("buyTriggerRon", config.buyTriggerRon.coerceIn(0.0, 5.0))
                put("sellTriggerRon", config.sellTriggerRon.coerceIn(0.0, 6.0))
                put("socFloorPercent", config.socFloorPercent.coerceIn(5.0, 80.0))
                put("agentEnabled", config.agentEnabled)
                put("negativePriceGuardEnabled", config.negativePriceGuardEnabled)
                put("autoTradeEquitiesEnabled", config.autoTradeEquitiesEnabled)
                put("solarRegion", config.resolveSolarRegion().name)
                put("skyCondition", config.resolveSkyCondition().let { if (it == SkyCondition.STORM) SkyCondition.OVERCAST.name else it.name })
                put("solarSmartChargeEnabled", config.solarSmartChargeEnabled)
                put("currentSocPercent", config.currentSocPercent.coerceIn(0.0, 100.0))
                put("gridSessionPnlRon", config.gridSessionPnlRon.coerceIn(-1_000_000.0, 1_000_000.0))
                put("realizedEquityPnlRon", config.realizedEquityPnlRon.coerceIn(-1_000_000.0, 1_000_000.0))
                put("neutralConditionsLocked", config.neutralConditionsLocked)
                put("autoApplyConsensus", config.autoApplyConsensus)
                put("updatedAt", FieldValue.serverTimestamp())
            }

            val existing = docRef.get().await()
            if (!existing.exists()) {
                val createPayload = baseFields.toMutableMap().apply {
                    put("userId", uid)
                    if (safePreset != null) put("strategyPreset", safePreset)
                    put("createdAt", FieldValue.serverTimestamp())
                }
                docRef.set(createPayload).await()
            } else {
                val updatePayload = baseFields.toMutableMap().apply {
                    put("strategyPreset", safePreset ?: FieldValue.delete())
                }
                docRef.update(updatePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeLedgerEntries(userId: String, limitCount: Long = 50L): Flow<List<LedgerEntry>> = flow {
        val uid = requireAuthenticatedUid(userId)
        val col = ledgerCollection(uid)
        emitAll(
            col.orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limitCount)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        LedgerEntryDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).mapIndexed { index, doc -> doc.toDomain(fallbackId = 10_000L + index) }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, col.path)
                    }
                    throw error
                }
        )
    }

    suspend fun appendLedgerEntries(userId: String, entries: List<LedgerEntry>): Result<Unit> {
        if (entries.isEmpty()) return Result.success(Unit)
        val path = "$COLLECTION_USERS/$userId/$SUB_LEDGER_ENTRIES"
        return try {
            val uid = requireAuthenticatedUid(userId)
            val col = ledgerCollection(uid)
            val batch = db.batch()
            entries.take(25).forEach { entry ->
                val docId = "l_${entry.id}".replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
                val payload = mapOf(
                    "userId" to uid,
                    "slotLabel" to entry.slotLabel.trim().ifEmpty { "00:00" }.take(16),
                    "side" to entry.side.name,
                    "instrumentType" to entry.instrumentType.name,
                    "instrumentTitle" to entry.instrumentTitle.trim().ifEmpty { "RO PZU" }.take(120),
                    "rationale" to entry.rationale.trim().ifEmpty { "Execution logged" }.take(300),
                    "quantityLabel" to entry.quantityLabel.trim().ifEmpty { "-" }.take(60),
                    "priceLabel" to entry.priceLabel.trim().ifEmpty { "-" }.take(60),
                    "netRon" to entry.netRon.coerceIn(-1_000_000.0, 1_000_000.0),
                    "createdAt" to FieldValue.serverTimestamp()
                )
                batch.set(col.document(docId), payload)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearLedgerEntries(userId: String): Result<Unit> {
        val path = "$COLLECTION_USERS/$userId/$SUB_LEDGER_ENTRIES"
        return try {
            val uid = requireAuthenticatedUid(userId)
            val docs = ledgerCollection(uid).limit(100).get().await().documents
            if (docs.isNotEmpty()) {
                val batch = db.batch()
                docs.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeOpenBotFrames(userId: String, limitCount: Long = 72L): Flow<List<OpenBotMessage>> = flow {
        val uid = requireAuthenticatedUid(userId)
        val col = openBotCollection(uid)
        emitAll(
            col.orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(limitCount)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        OpenBotFrameDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toDomain() }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, col.path)
                    }
                    throw error
                }
        )
    }

    suspend fun appendOpenBotFrames(userId: String, frames: List<OpenBotMessage>): Result<Unit> {
        if (frames.isEmpty()) return Result.success(Unit)
        val path = "$COLLECTION_USERS/$userId/$SUB_OPENBOT_FRAMES"
        return try {
            val uid = requireAuthenticatedUid(userId)
            val col = openBotCollection(uid)
            val batch = db.batch()
            frames.take(20).forEach { msg ->
                val docId = msg.id.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
                    .ifBlank { "f_${System.nanoTime()}" }
                val safeTo = if (msg.toLabel in OpenBotFrameDoc.ALLOWED_TO_LABELS) msg.toLabel else "ALL"
                val safeTag = if (msg.conditionTag == "ADAPTIVE") "ADAPTIVE" else "NEUTRAL"
                val payload = mapOf(
                    "userId" to uid,
                    "cycleNumber" to msg.cycleNumber.toLong().coerceIn(1L, 1_000_000L),
                    "slotLabel" to msg.slotLabel.trim().ifEmpty { "00:00" }.take(16),
                    "timestampLabel" to msg.timestampLabel.trim().ifEmpty { "00:00:00" }.take(16),
                    "fromAgent" to msg.from.name,
                    "toLabel" to safeTo,
                    "messageType" to msg.type.name,
                    "conditionTag" to safeTag,
                    "headline" to msg.headline.trim().ifEmpty { "OpenBot frame" }.take(120),
                    "body" to msg.body.trim().ifEmpty { "Telemetry synced." }.take(600),
                    "metricPill" to msg.metricPill.trim().ifEmpty { "SYNC" }.take(48),
                    "confidencePercent" to msg.confidencePercent.toLong().coerceIn(0L, 100L),
                    "createdAt" to FieldValue.serverTimestamp()
                )
                batch.set(col.document(docId), payload)
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun clearOpenBotFrames(userId: String): Result<Unit> {
        val path = "$COLLECTION_USERS/$userId/$SUB_OPENBOT_FRAMES"
        return try {
            val uid = requireAuthenticatedUid(userId)
            val docs = openBotCollection(uid).limit(100).get().await().documents
            if (docs.isNotEmpty()) {
                val batch = db.batch()
                docs.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
}
