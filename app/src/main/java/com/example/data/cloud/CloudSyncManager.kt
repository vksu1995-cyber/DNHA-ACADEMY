package com.example.data.cloud

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.local.UserDao
import com.example.data.local.VehicleDao
import com.example.data.model.ModuleAccess
import com.example.data.model.SimpleModuleAccess
import com.example.data.model.UserAccount
import com.example.data.model.UserPermissionModules
import com.example.data.model.UserPermissionProfile
import com.example.data.model.VehicleRecord
import com.example.data.util.VehicleNormalizer
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed class CloudSyncStatus {
    object Initializing : CloudSyncStatus()
    data class LiveConnected(val count: Int, val lastSyncedAt: Long = System.currentTimeMillis()) : CloudSyncStatus()
    object Syncing : CloudSyncStatus()
    data class LocalOnly(val reason: String = "Running in local offline mode") : CloudSyncStatus()
    data class Error(val message: String) : CloudSyncStatus()
}

/**
 * Authenticated, Zero-Trust Cloud Synchronization Manager using a single named Firebase Firestore instance.
 *
 * Security invariants:
 * - Resolves ONLY the named database from `R.string.firestore_database_id` (never default instance).
 * - Never starts snapshot listeners before Firebase Auth sign-in (`currentUser?.uid` required).
 * - Segregates Admin full register (`/vehicles`) from non-PII employee plate directory (`/vehicle_directory`).
 * - Never writes password hashes or `@DocumentId` fields to Firestore; always uses `FieldValue.serverTimestamp()`.
 * - Logs structured JSON diagnostics via `handleFirestoreError(...)` on failures.
 */
class CloudSyncManager(
    context: Context,
    private val vehicleDao: VehicleDao,
    private val userDao: UserDao,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) {
    companion object {
        private const val TAG = "CloudSyncManager"
        const val TENANT_ID = "dnha_academy"
        const val COLLECTION_VEHICLES = "vehicles"
        const val COLLECTION_VEHICLE_DIRECTORY = "vehicle_directory"
        const val COLLECTION_ACCESS_PROFILES = "access_profiles"
        const val COLLECTION_USER_PERMISSIONS = "userPermissions"
        const val COLLECTION_USERS = "users"
        const val COLLECTION_ADMINS = "admins"
        const val PROFILE_DOC_DENSO = "Denso"
    }

    private val appContext = context.applicationContext
    private var firestore: FirebaseFirestore? = null
    private var vehicleListenerRegistration: ListenerRegistration? = null
    private var directoryListenerRegistration: ListenerRegistration? = null
    private var profileListenerRegistration: ListenerRegistration? = null
    private var userPermissionListenerRegistration: ListenerRegistration? = null
    private var allPermissionsListenerRegistration: ListenerRegistration? = null

    @Volatile
    private var activeUid: String? = null

    @Volatile
    private var activeIsAdmin: Boolean = false

    @Volatile
    private var activeResolvedDisplayName: String = "User"

    private val _syncStatus = MutableStateFlow<CloudSyncStatus>(
        CloudSyncStatus.LocalOnly("Sign in to enable live Cloud Sync")
    )
    val syncStatus: StateFlow<CloudSyncStatus> = _syncStatus.asStateFlow()

    private val _isCloudAvailable = MutableStateFlow(false)
    val isCloudAvailable: StateFlow<Boolean> = _isCloudAvailable.asStateFlow()

    private val _currentPermissionProfile = MutableStateFlow<UserPermissionProfile?>(null)
    val currentPermissionProfile: StateFlow<UserPermissionProfile?> = _currentPermissionProfile.asStateFlow()

    private val _permissionsLoaded = MutableStateFlow(false)
    val permissionsLoaded: StateFlow<Boolean> = _permissionsLoaded.asStateFlow()

    private val _allUserPermissions = MutableStateFlow<List<UserPermissionProfile>>(emptyList())
    val allUserPermissions: StateFlow<List<UserPermissionProfile>> = _allUserPermissions.asStateFlow()

    init {
        initFirestoreInstance()
    }

    private fun initFirestoreInstance() {
        try {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }
            val databaseId = appContext.getString(R.string.firestore_database_id)
            require(databaseId.isNotBlank()) { "firestore_database_id is blank" }
            firestore = FirebaseFirestore.getInstance(databaseId)
            _isCloudAvailable.value = true
        } catch (e: Throwable) {
            Log.w(TAG, "Firestore unavailable, staying in local offline mode: ${e.message}")
            firestore = null
            _isCloudAvailable.value = false
            _syncStatus.value = CloudSyncStatus.LocalOnly("Local Offline Mode")
        }
    }

    private fun requireUid(): String {
        return try {
            Firebase.auth.currentUser?.uid
        } catch (_: Exception) {
            null
        }?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Google Sign-In required before accessing Cloud Database.")
    }

    /**
     * Verifies Admin status strictly against the Firebase backend (Firestore Security Rules).
     * Never trusts client-side email lists or local flags:
     * 1. Reads `/admins/{uid}` directly (`role == "ADMIN"`).
     * 2. If absent, checks whether the authenticated token passes backend `isAdmin()` via a
     *    limit-1 read of `/admins` (permitted ONLY for authorized Admins; rejected for all users).
     */
    suspend fun checkIsCloudAdmin(uid: String): Boolean = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext false
        if (uid.isBlank()) return@withContext false
        try {
            val doc = db.collection(COLLECTION_ADMINS).document(uid).get().await()
            if (doc.exists() && doc.getString("role") == "ADMIN") {
                return@withContext true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Fall through to backend rule check
        }
        return@withContext try {
            db.collection(COLLECTION_ADMINS).limit(1).get().await()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Log.d(TAG, "Backend admin authorization check returned standard user status")
            false
        }
    }

    /**
     * Called strictly after Firebase Authentication succeeds.
     * Resolves the real display name (Google displayName -> Firestore profile -> neutral fallback),
     * ensures the user's strictly default-denied `/userPermissions/{uid}` document exists without
     * overwriting existing permissions, and attaches UID-scoped real-time listeners.
     *
     * @return The resolved display name (never hardcoded "Denso").
     */
    suspend fun onUserAuthenticated(firebaseUser: FirebaseUser, isAdmin: Boolean): String {
        val uid = firebaseUser.uid
        if (uid.isBlank()) return if (isAdmin) "Administrator" else "User"
        activeUid = uid
        activeIsAdmin = isAdmin
        _permissionsLoaded.value = false

        val db = firestore
        val authDisplayName = firebaseUser.displayName?.trim()?.takeIf { it.isNotBlank() }
        val fallbackName = if (isAdmin) "Administrator" else "User"

        if (db == null) {
            val resolved = authDisplayName ?: fallbackName
            activeResolvedDisplayName = resolved
            _currentPermissionProfile.value = UserPermissionProfile.defaultForUser(
                uid = uid,
                displayName = resolved,
                email = firebaseUser.email.orEmpty(),
                phoneNumber = firebaseUser.phoneNumber.orEmpty(),
                isAdmin = isAdmin
            )
            _permissionsLoaded.value = true
            return resolved
        }

        val resolvedName = resolveAuthenticDisplayName(db, firebaseUser, isAdmin)
        activeResolvedDisplayName = resolvedName

        upsertSignedInUserProfile(db, firebaseUser, resolvedName, isAdmin)
        ensureUserPermissionDoc(db, firebaseUser, resolvedName, isAdmin)
        if (isAdmin) {
            ensureDensoAccessProfileDoc(db, uid)
        }
        startRealtimeListeners()
        return resolvedName
    }

    private suspend fun resolveAuthenticDisplayName(
        db: FirebaseFirestore,
        firebaseUser: FirebaseUser,
        isAdmin: Boolean
    ): String {
        val authName = firebaseUser.displayName?.trim()?.takeIf {
            it.isNotBlank() && !it.equals("Denso", ignoreCase = true) && !it.equals("Denso User", ignoreCase = true)
        }
        if (authName != null) return authName.take(80)

        // For email/password or Phone OTP users without Auth displayName, read registered Firestore profile
        val existingProfileName = try {
            val userDoc = db.collection(COLLECTION_USERS).document(firebaseUser.uid).get().await()
            userDoc.getString("displayName")?.trim()?.takeIf {
                it.isNotBlank() &&
                    !it.equals("Denso", ignoreCase = true) &&
                    !it.equals("Denso User", ignoreCase = true) &&
                    !it.contains("@")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (existingProfileName != null) return existingProfileName.take(80)

        val existingPermName = try {
            val permDoc = db.collection(COLLECTION_USER_PERMISSIONS).document(firebaseUser.uid).get().await()
            permDoc.getString("displayName")?.trim()?.takeIf {
                it.isNotBlank() &&
                    !it.equals("Denso", ignoreCase = true) &&
                    !it.equals("Denso User", ignoreCase = true) &&
                    !it.contains("@")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (existingPermName != null) return existingPermName.take(80)

        return if (isAdmin) "Administrator" else "User"
    }

    private suspend fun upsertSignedInUserProfile(
        db: FirebaseFirestore,
        firebaseUser: FirebaseUser,
        resolvedDisplayName: String,
        isAdmin: Boolean
    ) {
        val uid = firebaseUser.uid
        val docRef = db.collection(COLLECTION_USERS).document(uid)
        val docPath = "$COLLECTION_USERS/$uid"
        val cleanName = resolvedDisplayName.trim().ifBlank {
            if (isAdmin) "Administrator" else "User"
        }.take(80)
        val cleanEmail = (firebaseUser.email ?: "").trim().take(120)

        try {
            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val existingName = existingSnap.getString("displayName").orEmpty().trim()
                val shouldUpdateName = !firebaseUser.displayName.isNullOrBlank() ||
                    existingName.isBlank() ||
                    existingName.equals("Denso", ignoreCase = true) ||
                    existingName.equals("Denso User", ignoreCase = true)
                val updateData = if (shouldUpdateName) {
                    mapOf(
                        "displayName" to cleanName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                } else {
                    mapOf("updatedAt" to FieldValue.serverTimestamp())
                }
                docRef.update(updateData).await()
            } else {
                val createData = buildMap<String, Any> {
                    put("uid", uid)
                    put("displayName", cleanName)
                    if (cleanEmail.isNotBlank()) put("email", cleanEmail)
                    put("role", if (isAdmin) "ADMIN" else "USER")
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(createData).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
        }
    }

    /**
     * Initializes `/userPermissions/{uid}` ONLY if it does not already exist.
     * Never overwrites existing Admin-configured permissions on login, refresh, or app update.
     */
    private suspend fun ensureUserPermissionDoc(
        db: FirebaseFirestore,
        firebaseUser: FirebaseUser,
        resolvedDisplayName: String,
        isAdmin: Boolean
    ) {
        val uid = firebaseUser.uid
        val docRef = db.collection(COLLECTION_USER_PERMISSIONS).document(uid)
        val docPath = "$COLLECTION_USER_PERMISSIONS/$uid"
        val cleanEmail = firebaseUser.email.orEmpty().trim().take(120)
        val cleanPhone = firebaseUser.phoneNumber.orEmpty().trim().take(30)

        try {
            val existing = docRef.get().await()
            if (existing.exists()) {
                val parsed = parseUserPermissionDoc(existing)
                if (parsed != null) {
                    _currentPermissionProfile.value = parsed
                    _permissionsLoaded.value = true
                }
            } else {
                val defaultProfile = UserPermissionProfile.defaultForUser(
                    uid = uid,
                    displayName = resolvedDisplayName,
                    email = cleanEmail,
                    phoneNumber = cleanPhone,
                    isAdmin = isAdmin
                )
                val payload = buildUserPermissionCreateMap(defaultProfile, uid)
                docRef.set(payload).await()
                _currentPermissionProfile.value = defaultProfile
                _permissionsLoaded.value = true
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            // Strict default-deny fallback if network/rules prevent initial permission read
            _currentPermissionProfile.value = UserPermissionProfile.defaultForUser(
                uid = uid,
                displayName = resolvedDisplayName,
                email = cleanEmail,
                phoneNumber = cleanPhone,
                isAdmin = isAdmin
            )
            _permissionsLoaded.value = true
        }
    }

    private suspend fun ensureDensoAccessProfileDoc(db: FirebaseFirestore, uid: String) {
        val docRef = db.collection(COLLECTION_ACCESS_PROFILES).document(PROFILE_DOC_DENSO)
        val docPath = "$COLLECTION_ACCESS_PROFILES/$PROFILE_DOC_DENSO"
        try {
            val existing = docRef.get().await()
            if (!existing.exists()) {
                val localDenso = userDao.getUserById(PROFILE_DOC_DENSO)
                val payload = buildAccessProfileCreateMap(
                    user = localDenso ?: UserAccount(
                        userId = PROFILE_DOC_DENSO,
                        role = "USER",
                        passwordHash = "",
                        displayName = "Denso User"
                    ),
                    updatedByUid = uid
                )
                docRef.set(payload).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
        }
    }

    /**
     * Attaches Firestore snapshot listeners ONLY when an authenticated Firebase session is active.
     */
    fun startRealtimeListeners() {
        val db = firestore ?: return
        val currentUser = try {
            Firebase.auth.currentUser
        } catch (_: Exception) {
            null
        }
        val uid = currentUser?.uid
        if (uid.isNullOrBlank()) {
            stop()
            return
        }

        val isAdminSession = activeIsAdmin
        vehicleListenerRegistration?.remove()
        directoryListenerRegistration?.remove()
        profileListenerRegistration?.remove()
        userPermissionListenerRegistration?.remove()
        allPermissionsListenerRegistration?.remove()

        _syncStatus.value = CloudSyncStatus.Syncing

        try {
            if (isAdminSession) {
                val vehiclesPath = COLLECTION_VEHICLES
                vehicleListenerRegistration = db.collection(vehiclesPath)
                    .addSnapshotListener { snapshots, error ->
                        if (error != null) {
                            if (Firebase.auth.currentUser?.uid == uid) {
                                handleFirestoreError(error, OperationType.LIST, vehiclesPath)
                                _syncStatus.value = CloudSyncStatus.Error("Cloud sync paused. Check permissions.")
                            }
                            return@addSnapshotListener
                        }
                        if (snapshots != null) {
                            scope.launch {
                                try {
                                    val cloudRecords = snapshots.documents.mapNotNull { parseVehicleDoc(it) }
                                    upsertRecordsIntoRoom(cloudRecords)
                                    _syncStatus.value = CloudSyncStatus.LiveConnected(
                                        count = if (cloudRecords.isNotEmpty()) cloudRecords.size else vehicleDao.getRecordCount()
                                    )
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Log.e(TAG, "Error updating local cache from cloud: ${e.message}")
                                }
                            }
                        }
                    }

                // Single collection listener for Admin Panel -> USER ACCESS & PERMISSIONS
                allPermissionsListenerRegistration = db.collection(COLLECTION_USER_PERMISSIONS)
                    .addSnapshotListener { snapshots, err ->
                        if (err != null) {
                            if (Firebase.auth.currentUser?.uid == uid) {
                                handleFirestoreError(err, OperationType.LIST, COLLECTION_USER_PERMISSIONS)
                            }
                            return@addSnapshotListener
                        }
                        if (snapshots != null) {
                            val list = snapshots.documents
                                .mapNotNull { parseUserPermissionDoc(it) }
                                .sortedWith(
                                    compareByDescending<UserPermissionProfile> { it.isAdmin }
                                        .thenBy { it.displayName.lowercase() }
                                )
                            _allUserPermissions.value = list
                            val ownProfile = list.firstOrNull { it.uid == uid }
                            if (ownProfile != null) {
                                _currentPermissionProfile.value = ownProfile
                            } else if (_currentPermissionProfile.value == null) {
                                _currentPermissionProfile.value = UserPermissionProfile.defaultForUser(
                                    uid = uid,
                                    displayName = activeResolvedDisplayName,
                                    email = currentUser.email.orEmpty(),
                                    phoneNumber = currentUser.phoneNumber.orEmpty(),
                                    isAdmin = true
                                )
                            }
                            _permissionsLoaded.value = true
                        }
                    }
            } else {
                // Non-Admin authenticated users query ONLY the non-PII tenant-scoped directory
                val dirPath = COLLECTION_VEHICLE_DIRECTORY
                directoryListenerRegistration = db.collection(dirPath)
                    .whereEqualTo("tenantId", TENANT_ID)
                    .addSnapshotListener { snapshots, error ->
                        if (error != null) {
                            if (Firebase.auth.currentUser?.uid == uid) {
                                handleFirestoreError(error, OperationType.LIST, dirPath)
                                _syncStatus.value = CloudSyncStatus.Error("Directory sync paused.")
                            }
                            return@addSnapshotListener
                        }
                        if (snapshots != null) {
                            scope.launch {
                                try {
                                    val dirRecords = snapshots.documents.mapNotNull { parseDirectoryDoc(it) }
                                    _syncStatus.value = CloudSyncStatus.LiveConnected(
                                        count = if (dirRecords.isNotEmpty()) dirRecords.size else vehicleDao.getRecordCount()
                                    )
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Log.e(TAG, "Directory sync local error: ${e.message}")
                                }
                            }
                        }
                    }

                // Single UID-scoped real-time listener on `/userPermissions/{uid}` (strict default-deny)
                val userPermPath = "$COLLECTION_USER_PERMISSIONS/$uid"
                userPermissionListenerRegistration = db.collection(COLLECTION_USER_PERMISSIONS)
                    .document(uid)
                    .addSnapshotListener { doc, err ->
                        if (err != null) {
                            if (Firebase.auth.currentUser?.uid == uid) {
                                handleFirestoreError(err, OperationType.GET, userPermPath)
                                _currentPermissionProfile.value = UserPermissionProfile.defaultForUser(
                                    uid = uid,
                                    displayName = activeResolvedDisplayName,
                                    email = currentUser.email.orEmpty(),
                                    phoneNumber = currentUser.phoneNumber.orEmpty(),
                                    isAdmin = false
                                )
                                _permissionsLoaded.value = true
                            }
                            return@addSnapshotListener
                        }
                        if (Firebase.auth.currentUser?.uid != uid) return@addSnapshotListener
                        val parsed = if (doc != null && doc.exists()) parseUserPermissionDoc(doc) else null
                        _currentPermissionProfile.value = parsed ?: UserPermissionProfile.defaultForUser(
                            uid = uid,
                            displayName = activeResolvedDisplayName,
                            email = currentUser.email.orEmpty(),
                            phoneNumber = currentUser.phoneNumber.orEmpty(),
                            isAdmin = false
                        )
                        _permissionsLoaded.value = true
                    }
            }
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, COLLECTION_VEHICLES)
            _syncStatus.value = CloudSyncStatus.LocalOnly("Cloud sync unavailable; using local cache")
        }
    }

    private suspend fun upsertRecordsIntoRoom(cloudRecords: List<VehicleRecord>) {
        if (cloudRecords.isEmpty()) return
        for (rec in cloudRecords) {
            val existing = vehicleDao.findDuplicate(
                rec.pageNumber,
                rec.rawVehicleNumber,
                rec.teamMemberNumber,
                rec.teamMemberName
            )
            if (existing != null) {
                vehicleDao.updateRecord(rec.copy(id = existing.id))
            } else {
                vehicleDao.insertRecord(rec.copy(id = 0))
            }
        }
    }

    private suspend fun syncProfileDocIntoRoom(doc: DocumentSnapshot) {
        val profileId = doc.getString("profileId") ?: PROFILE_DOC_DENSO
        val showName = doc.getBoolean("showName") ?: false
        val showMemberNo = doc.getBoolean("showMemberNo") ?: false
        val showMobile = doc.getBoolean("showMobile") ?: false
        val showDepartment = doc.getBoolean("showDepartment") ?: false
        val showBusRoute = doc.getBoolean("showBusRoute") ?: false
        val showTransportHelpDesk = doc.getBoolean("showTransportHelpDesk") ?: false
        val showAiAssistant = doc.getBoolean("showAiAssistant") ?: false
        val showHamburgerMenu = doc.getBoolean("showHamburgerMenu") ?: false
        val showAllTeamMembers = doc.getBoolean("showAllTeamMembers") ?: false
        val showHelpMenu = doc.getBoolean("showHelpMenu") ?: false
        val hasAll = doc.getBoolean("hasAllDetailsPermission") ?: false
        val displayName = doc.getString("displayName") ?: "Denso User"

        val existingUser = userDao.getUserById(profileId)
        if (existingUser != null) {
            userDao.updateGranularPermissions(
                userId = profileId,
                showName = showName,
                showMemberNo = showMemberNo,
                showMobile = showMobile,
                showDepartment = showDepartment,
                showBusRoute = showBusRoute,
                showTransportHelpDesk = showTransportHelpDesk,
                showAiAssistant = showAiAssistant,
                showHamburgerMenu = showHamburgerMenu,
                showAllTeamMembers = showAllTeamMembers,
                showHelpMenu = showHelpMenu,
                hasAllDetails = hasAll
            )
        } else {
            userDao.insertUser(
                UserAccount(
                    userId = profileId,
                    role = "USER",
                    passwordHash = "",
                    showName = showName,
                    showMemberNo = showMemberNo,
                    showMobile = showMobile,
                    showDepartment = showDepartment,
                    showBusRoute = showBusRoute,
                    showTransportHelpDesk = showTransportHelpDesk,
                    showAiAssistant = showAiAssistant,
                    showHamburgerMenu = showHamburgerMenu,
                    showAllTeamMembers = showAllTeamMembers,
                    showHelpMenu = showHelpMenu,
                    hasAllDetailsPermission = hasAll,
                    displayName = displayName
                )
            )
        }
    }

    private fun parseVehicleDoc(doc: DocumentSnapshot): VehicleRecord? {
        return try {
            val page = (doc.get("pageNumber") as? Number)?.toInt() ?: 1
            val rawVeh = doc.getString("rawVehicleNumber") ?: return null
            val normVeh = doc.getString("normalizedVehicles") ?: VehicleNormalizer.getNormalizedStorageString(rawVeh)
            val memberNo = doc.getString("teamMemberNumber") ?: ""
            val memberName = doc.getString("teamMemberName") ?: ""
            val mobile = doc.getString("mobileNumber") ?: ""
            val dept = doc.getString("department") ?: ""
            val label = doc.getString("vehicleLabel") ?: VehicleNormalizer.extractVehicleLabel(rawVeh)
            val category = doc.getString("vehicleCategory") ?: ""
            val block = (doc.get("sourceBlock") as? Number)?.toInt() ?: 0
            val needsReview = doc.getBoolean("needsReview") ?: false
            val reviewNotes = doc.getString("reviewNotes") ?: ""
            val sourceFile = doc.getString("sourceFileName") ?: "TMS VEH VIKAS 1.pdf"
            val createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.toDate()?.time ?: System.currentTimeMillis()

            VehicleRecord(
                id = 0,
                pageNumber = page,
                rawVehicleNumber = rawVeh,
                normalizedVehicles = normVeh,
                teamMemberNumber = memberNo,
                teamMemberName = memberName,
                mobileNumber = mobile,
                department = dept,
                vehicleLabel = label,
                vehicleCategory = category,
                sourceBlock = block,
                needsReview = needsReview,
                reviewNotes = reviewNotes,
                sourceFileName = sourceFile,
                createdAt = createdAt
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseDirectoryDoc(doc: DocumentSnapshot): VehicleRecord? {
        return try {
            val page = (doc.get("pageNumber") as? Number)?.toInt() ?: 1
            val rawVeh = doc.getString("rawVehicleNumber") ?: return null
            val normVeh = doc.getString("normalizedVehicles") ?: VehicleNormalizer.getNormalizedStorageString(rawVeh)
            val label = doc.getString("vehicleLabel") ?: VehicleNormalizer.extractVehicleLabel(rawVeh)
            val category = doc.getString("vehicleCategory") ?: ""
            val block = (doc.get("sourceBlock") as? Number)?.toInt() ?: 0
            val sourceFile = doc.getString("sourceFileName") ?: "TMS VEH VIKAS 1.pdf"
            val createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.toDate()?.time ?: System.currentTimeMillis()

            VehicleRecord(
                id = 0,
                pageNumber = page,
                rawVehicleNumber = rawVeh,
                normalizedVehicles = normVeh,
                teamMemberNumber = "",
                teamMemberName = "",
                mobileNumber = "",
                department = "",
                vehicleLabel = label,
                vehicleCategory = category,
                sourceBlock = block,
                needsReview = false,
                reviewNotes = "",
                sourceFileName = sourceFile,
                createdAt = createdAt
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun generateDocId(record: VehicleRecord): String {
        val cleanCat = record.vehicleCategory.replace("[^a-zA-Z0-9]".toRegex(), "_").take(12)
        val cleanVeh = record.rawVehicleNumber.replace("[^a-zA-Z0-9]".toRegex(), "_").take(32)
        val cleanMem = record.teamMemberNumber.replace("[^a-zA-Z0-9]".toRegex(), "_").take(20)
        val cleanName = record.teamMemberName.replace("[^a-zA-Z0-9]".toRegex(), "_").take(15)
        val rawId = "p${record.pageNumber.coerceIn(1, 1000)}_${cleanCat}_${cleanVeh}_${cleanMem}_${cleanName}"
            .replace("_+".toRegex(), "_")
            .trim('_')
            .take(120)
        return rawId.ifBlank { "veh_${System.currentTimeMillis()}" }
    }

    private fun toVehiclePayloadMap(record: VehicleRecord, uid: String, isCreate: Boolean): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "pageNumber" to record.pageNumber.coerceIn(1, 1000),
            "rawVehicleNumber" to record.rawVehicleNumber.trim().ifBlank { "UNKNOWN" }.take(100),
            "normalizedVehicles" to record.normalizedVehicles.take(200),
            "teamMemberNumber" to record.teamMemberNumber.take(50),
            "teamMemberName" to record.teamMemberName.take(120),
            "mobileNumber" to record.mobileNumber.take(80),
            "department" to record.department.take(80),
            "vehicleLabel" to record.vehicleLabel.take(60),
            "vehicleCategory" to record.vehicleCategory.take(30),
            "sourceBlock" to record.sourceBlock.coerceIn(0, 10),
            "needsReview" to record.needsReview,
            "reviewNotes" to record.reviewNotes.take(300),
            "sourceFileName" to record.sourceFileName.take(150),
            "tenantId" to TENANT_ID,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (isCreate) {
            map["uploadedByUid"] = uid
            map["createdAt"] = FieldValue.serverTimestamp()
        }
        return map
    }

    private fun toDirectoryPayloadMap(record: VehicleRecord, uid: String, isCreate: Boolean): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "pageNumber" to record.pageNumber.coerceIn(1, 1000),
            "rawVehicleNumber" to record.rawVehicleNumber.trim().ifBlank { "UNKNOWN" }.take(100),
            "normalizedVehicles" to record.normalizedVehicles.take(200),
            "vehicleLabel" to record.vehicleLabel.take(60),
            "vehicleCategory" to record.vehicleCategory.take(30),
            "sourceBlock" to record.sourceBlock.coerceIn(0, 10),
            "sourceFileName" to record.sourceFileName.take(150),
            "tenantId" to TENANT_ID,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (isCreate) {
            map["uploadedByUid"] = uid
            map["createdAt"] = FieldValue.serverTimestamp()
        }
        return map
    }

    private fun buildAccessProfileCreateMap(user: UserAccount, updatedByUid: String): Map<String, Any> = mapOf(
        "profileId" to user.userId.take(64),
        "role" to "USER",
        "showName" to user.showName,
        "showMemberNo" to user.showMemberNo,
        "showMobile" to user.showMobile,
        "showDepartment" to user.showDepartment,
        "showBusRoute" to user.showBusRoute,
        "showTransportHelpDesk" to user.showTransportHelpDesk,
        "showAiAssistant" to user.showAiAssistant,
        "showHamburgerMenu" to user.showHamburgerMenu,
        "showAllTeamMembers" to user.showAllTeamMembers,
        "showHelpMenu" to user.showHelpMenu,
        "hasAllDetailsPermission" to user.hasAllDetailsPermission,
        "displayName" to user.displayName.ifBlank { "Denso User" }.take(80),
        "updatedByUid" to updatedByUid,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )

    private fun buildAccessProfileUpdateMap(user: UserAccount, updatedByUid: String): Map<String, Any> = mapOf(
        "showName" to user.showName,
        "showMemberNo" to user.showMemberNo,
        "showMobile" to user.showMobile,
        "showDepartment" to user.showDepartment,
        "showBusRoute" to user.showBusRoute,
        "showTransportHelpDesk" to user.showTransportHelpDesk,
        "showAiAssistant" to user.showAiAssistant,
        "showHamburgerMenu" to user.showHamburgerMenu,
        "showAllTeamMembers" to user.showAllTeamMembers,
        "showHelpMenu" to user.showHelpMenu,
        "hasAllDetailsPermission" to user.hasAllDetailsPermission,
        "displayName" to user.displayName.ifBlank { "Denso User" }.take(80),
        "updatedByUid" to updatedByUid,
        "updatedAt" to FieldValue.serverTimestamp()
    )

    /* -------------------------------------------------------------------------- */
    /* ADMIN WRITE OPERATIONS                                                     */
    /* -------------------------------------------------------------------------- */

    suspend fun uploadRecord(record: VehicleRecord): Result<Unit> = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext Result.success(Unit)
        var docPath = COLLECTION_VEHICLES
        try {
            val uid = requireUid()
            val docId = generateDocId(record)
            docPath = "$COLLECTION_VEHICLES/$docId"
            val vehRef = db.collection(COLLECTION_VEHICLES).document(docId)
            val dirRef = db.collection(COLLECTION_VEHICLE_DIRECTORY).document(docId)

            val vehExists = vehRef.get().await().exists()
            if (vehExists) {
                vehRef.update(toVehiclePayloadMap(record, uid, isCreate = false)).await()
            } else {
                vehRef.set(toVehiclePayloadMap(record, uid, isCreate = true)).await()
            }

            val dirExists = dirRef.get().await().exists()
            if (dirExists) {
                dirRef.update(toDirectoryPayloadMap(record, uid, isCreate = false)).await()
            } else {
                dirRef.set(toDirectoryPayloadMap(record, uid, isCreate = true)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRecord(record: VehicleRecord): Result<Unit> = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext Result.success(Unit)
        var docPath = COLLECTION_VEHICLES
        try {
            requireUid()
            val docId = generateDocId(record)
            docPath = "$COLLECTION_VEHICLES/$docId"
            db.collection(COLLECTION_VEHICLES).document(docId).delete().await()
            db.collection(COLLECTION_VEHICLE_DIRECTORY).document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun batchUploadRecords(
        records: List<VehicleRecord>,
        existingVehicleIds: Set<String> = emptySet(),
        existingDirectoryIds: Set<String> = emptySet()
    ): Result<Int> = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext Result.success(records.size)
        if (records.isEmpty()) return@withContext Result.success(0)

        try {
            val uid = requireUid()
            _syncStatus.value = CloudSyncStatus.Syncing
            var uploaded = 0
            // 200 records = 400 writes max (safely below Firestore's 500 write/batch limit)
            for (chunk in records.chunked(200)) {
                val batch = db.batch()
                for (rec in chunk) {
                    val docId = generateDocId(rec)
                    val vehRef = db.collection(COLLECTION_VEHICLES).document(docId)
                    val dirRef = db.collection(COLLECTION_VEHICLE_DIRECTORY).document(docId)

                    if (docId in existingVehicleIds) {
                        batch.update(vehRef, toVehiclePayloadMap(rec, uid, isCreate = false))
                    } else {
                        batch.set(vehRef, toVehiclePayloadMap(rec, uid, isCreate = true))
                    }

                    if (docId in existingDirectoryIds) {
                        batch.update(dirRef, toDirectoryPayloadMap(rec, uid, isCreate = false))
                    } else {
                        batch.set(dirRef, toDirectoryPayloadMap(rec, uid, isCreate = true))
                    }
                }
                batch.commit().await()
                uploaded += chunk.size
            }
            _syncStatus.value = CloudSyncStatus.LiveConnected(vehicleDao.getRecordCount())
            Result.success(uploaded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, COLLECTION_VEHICLES)
            _syncStatus.value = CloudSyncStatus.Error("Cloud batch upload failed")
            Result.failure(e)
        }
    }

    /**
     * Replaces all documents in Firestore `/vehicles` and `/vehicle_directory` cleanly.
     */
    suspend fun replaceAllCloudRecords(records: List<VehicleRecord>): Result<Int> = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext Result.success(records.size)
        try {
            requireUid()
            _syncStatus.value = CloudSyncStatus.Syncing
            val existingVehDocs = db.collection(COLLECTION_VEHICLES).get().await().documents
            val existingDirDocs = db.collection(COLLECTION_VEHICLE_DIRECTORY).get().await().documents
            val newIds = records.map { generateDocId(it) }.toSet()

            val obsoleteVehRefs = existingVehDocs.filter { it.id !in newIds }.map { it.reference }
            val obsoleteDirRefs = existingDirDocs.filter { it.id !in newIds }.map { it.reference }
            for (chunk in (obsoleteVehRefs + obsoleteDirRefs).chunked(400)) {
                val delBatch = db.batch()
                for (ref in chunk) {
                    delBatch.delete(ref)
                }
                delBatch.commit().await()
            }

            val existingVehIdSet = existingVehDocs.map { it.id }.toSet()
            val existingDirIdSet = existingDirDocs.map { it.id }.toSet()
            batchUploadRecords(records, existingVehIdSet, existingDirIdSet)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, COLLECTION_VEHICLES)
            Result.failure(e)
        }
    }

    suspend fun syncAllLocalToCloud(): Result<Int> = withContext(Dispatchers.IO) {
        val localRecords = vehicleDao.getAllRecords()
        replaceAllCloudRecords(localRecords)
    }

    private fun parseUserPermissionDoc(doc: DocumentSnapshot): UserPermissionProfile? {
        return try {
            val uid = doc.getString("uid")?.takeIf { it.isNotBlank() } ?: doc.id
            val displayName = doc.getString("displayName")?.trim().orEmpty()
            val email = doc.getString("email")?.trim().orEmpty()
            val phone = doc.getString("phoneNumber")?.trim().orEmpty()
            val role = if (doc.getString("role") == "ADMIN") "ADMIN" else "USER"
            val status = if (doc.getString("accountStatus") == "DISABLED") "DISABLED" else "ACTIVE"

            @Suppress("UNCHECKED_CAST")
            val modulesMap = doc.get("modules") as? Map<String, Any?>
            @Suppress("UNCHECKED_CAST")
            val busMap = modulesMap?.get("busRoutes") as? Map<String, Any?>
            @Suppress("UNCHECKED_CAST")
            val helpDeskMap = modulesMap?.get("helpDesk") as? Map<String, Any?>
            @Suppress("UNCHECKED_CAST")
            val aiMap = modulesMap?.get("aiAssistant") as? Map<String, Any?>
            @Suppress("UNCHECKED_CAST")
            val teamMap = modulesMap?.get("teamMembers") as? Map<String, Any?>

            val updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.toDate()?.time ?: 0L

            UserPermissionProfile(
                uid = uid,
                displayName = displayName.ifBlank { if (role == "ADMIN") "Administrator" else "User" },
                email = email,
                phoneNumber = phone,
                role = role,
                accountStatus = status,
                modules = UserPermissionModules(
                    vehicleSearch = ModuleAccess(view = true, search = true),
                    busRoutes = ModuleAccess(
                        view = busMap?.get("view") as? Boolean ?: false,
                        search = busMap?.get("search") as? Boolean ?: false
                    ),
                    helpDesk = SimpleModuleAccess(
                        view = helpDeskMap?.get("view") as? Boolean ?: false
                    ),
                    aiAssistant = SimpleModuleAccess(
                        view = aiMap?.get("view") as? Boolean ?: false
                    ),
                    teamMembers = ModuleAccess(
                        view = teamMap?.get("view") as? Boolean ?: false,
                        search = teamMap?.get("search") as? Boolean ?: false
                    )
                ),
                showName = doc.getBoolean("showName") ?: false,
                showMemberNo = doc.getBoolean("showMemberNo") ?: false,
                showMobile = doc.getBoolean("showMobile") ?: false,
                showDepartment = doc.getBoolean("showDepartment") ?: false,
                showHelpMenu = doc.getBoolean("showHelpMenu") ?: true,
                updatedBy = doc.getString("updatedBy").orEmpty(),
                updatedAtMillis = updatedAt
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun buildModulesPayloadMap(profile: UserPermissionProfile): Map<String, Any> {
        val isNormalUser = profile.role != "ADMIN"
        return mapOf(
            "vehicleSearch" to mapOf(
                // Vehicle Search stays permanently enabled for authenticated normal users
                "view" to if (isNormalUser) true else profile.modules.vehicleSearch.view,
                "search" to if (isNormalUser) true else profile.modules.vehicleSearch.search
            ),
            "busRoutes" to mapOf(
                "view" to profile.modules.busRoutes.view,
                "search" to (profile.modules.busRoutes.view && profile.modules.busRoutes.search)
            ),
            "helpDesk" to mapOf(
                "view" to profile.modules.helpDesk.view
            ),
            "aiAssistant" to mapOf(
                "view" to profile.modules.aiAssistant.view
            ),
            "teamMembers" to mapOf(
                "view" to profile.modules.teamMembers.view,
                "search" to (profile.modules.teamMembers.view && profile.modules.teamMembers.search)
            )
        )
    }

    private fun buildUserPermissionCreateMap(
        profile: UserPermissionProfile,
        actorUid: String
    ): Map<String, Any> = buildMap {
        put("uid", profile.uid)
        put("displayName", profile.displayName.trim().ifBlank { "User" }.take(80))
        if (profile.email.isNotBlank()) put("email", profile.email.trim().take(120))
        if (profile.phoneNumber.isNotBlank()) put("phoneNumber", profile.phoneNumber.trim().take(30))
        put("role", if (profile.role == "ADMIN") "ADMIN" else "USER")
        put("accountStatus", if (profile.accountStatus == "DISABLED") "DISABLED" else "ACTIVE")
        put("modules", buildModulesPayloadMap(profile))
        put("showName", profile.showName)
        put("showMemberNo", profile.showMemberNo)
        put("showMobile", profile.showMobile)
        put("showDepartment", profile.showDepartment)
        put("showHelpMenu", profile.showHelpMenu)
        put("updatedBy", actorUid)
        put("createdAt", FieldValue.serverTimestamp())
        put("updatedAt", FieldValue.serverTimestamp())
    }

    /**
     * Admin-only operation to save module & field permissions for ONE specific Firebase UID.
     * Preserves immutable `uid` and `createdAt`, sets `updatedBy = adminUid` and server timestamp.
     */
    suspend fun saveUserPermissionProfile(profile: UserPermissionProfile): Result<Unit> =
        withContext(Dispatchers.IO) {
            val db = firestore ?: return@withContext Result.failure(
                IllegalStateException("Cloud Database is unavailable.")
            )
            val targetUid = profile.uid.trim()
            if (targetUid.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Invalid user UID."))
            }
            if (!activeIsAdmin) {
                return@withContext Result.failure(
                    SecurityException("Only authorized Administrators can modify user permissions.")
                )
            }
            val docPath = "$COLLECTION_USER_PERMISSIONS/$targetUid"
            try {
                val adminUid = requireUid()
                val docRef = db.collection(COLLECTION_USER_PERMISSIONS).document(targetUid)
                val exists = docRef.get().await().exists()
                if (exists) {
                    val updateMap = buildMap<String, Any> {
                        put("displayName", profile.displayName.trim().ifBlank { "User" }.take(80))
                        put("role", if (profile.role == "ADMIN") "ADMIN" else "USER")
                        put("accountStatus", if (profile.accountStatus == "DISABLED") "DISABLED" else "ACTIVE")
                        put("modules", buildModulesPayloadMap(profile))
                        put("showName", profile.showName)
                        put("showMemberNo", profile.showMemberNo)
                        put("showMobile", profile.showMobile)
                        put("showDepartment", profile.showDepartment)
                        put("showHelpMenu", profile.showHelpMenu)
                        put("updatedBy", adminUid)
                        put("updatedAt", FieldValue.serverTimestamp())
                    }
                    docRef.update(updateMap).await()
                } else {
                    docRef.set(buildUserPermissionCreateMap(profile, adminUid)).await()
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.UPDATE, docPath)
                Result.failure(e)
            }
        }

    suspend fun syncUserPermissionsToCloud(user: UserAccount): Result<Unit> = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext Result.success(Unit)
        val docId = user.userId.take(64).ifBlank { PROFILE_DOC_DENSO }
        val docPath = "$COLLECTION_ACCESS_PROFILES/$docId"
        try {
            val uid = requireUid()
            val docRef = db.collection(COLLECTION_ACCESS_PROFILES).document(docId)
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(buildAccessProfileUpdateMap(user, uid)).await()
            } else {
                docRef.set(buildAccessProfileCreateMap(user, uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    fun stop() {
        vehicleListenerRegistration?.remove()
        vehicleListenerRegistration = null
        directoryListenerRegistration?.remove()
        directoryListenerRegistration = null
        profileListenerRegistration?.remove()
        profileListenerRegistration = null
        userPermissionListenerRegistration?.remove()
        userPermissionListenerRegistration = null
        allPermissionsListenerRegistration?.remove()
        allPermissionsListenerRegistration = null
        activeUid = null
        activeIsAdmin = false
        activeResolvedDisplayName = "User"
        _currentPermissionProfile.value = null
        _permissionsLoaded.value = false
        _allUserPermissions.value = emptyList()
        _syncStatus.value = CloudSyncStatus.LocalOnly("Signed out")
    }
}
