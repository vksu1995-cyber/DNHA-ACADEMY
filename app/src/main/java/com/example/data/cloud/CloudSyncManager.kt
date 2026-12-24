package com.example.data.cloud

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import com.example.R
import com.example.data.local.BusRouteDataSeeder
import com.example.data.local.InitialDataSeeder
import com.example.data.local.TeamMemberDao
import com.example.data.local.TransportHelpDeskDao
import com.example.data.local.TmsVehVikas1MasterData
import com.example.data.local.UserDao
import com.example.data.local.VehicleDao
import com.example.data.model.BusRouteRecord
import com.example.data.model.BusShift
import com.example.data.model.BusStop
import com.example.data.model.ModuleAccess
import com.example.data.model.SimpleModuleAccess
import com.example.data.model.TeamMember
import com.example.data.model.TransportHelpDeskContact
import com.example.data.model.UserAccount
import com.example.data.model.UserPermissionModules
import com.example.data.model.UserPermissionProfile
import com.example.data.model.VehicleRecord
import com.example.data.repository.BusRouteRepository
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
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed class CloudSyncStatus {
    object Initializing : CloudSyncStatus()
    data class LiveConnected(val count: Int, val lastSyncedAt: Long = System.currentTimeMillis()) : CloudSyncStatus()
    object Syncing : CloudSyncStatus()
    data class LocalOnly(val reason: String = "Offline (Cached Data)") : CloudSyncStatus()
    data class Error(val message: String) : CloudSyncStatus()
}

private enum class VehicleListenerMode {
    NONE,
    ADMIN_VEHICLES,
    PERMITTED_VEHICLES,
    DIRECTORY
}

/**
 * Authenticated, Zero-Trust Cloud Synchronization Manager using a single named Firebase Firestore instance.
 *
 * Security & sync invariants:
 * - Resolves ONLY the named database from `R.string.firestore_database_id` (never default instance).
 * - Never starts snapshot listeners before Firebase Auth sign-in (`currentUser?.uid` required).
 * - Segregates Admin/detail-permitted register (`/vehicles`) from non-PII plate directory (`/vehicle_directory`).
 * - Dynamically attaches and detaches module listeners (`/bus_routes`, `/help_desk`, `/team_members`)
 *   when `/userPermissions/{uid}` changes.
 * - Reconciles adds, edits (via preserved `cloudDocId`), and deletions into Room without data loss.
 * - Monitors real network connectivity + `snapshots.metadata.isFromCache` for truthful status reporting.
 */
class CloudSyncManager(
    context: Context,
    private val vehicleDao: VehicleDao,
    private val userDao: UserDao,
    private val transportHelpDeskDao: TransportHelpDeskDao? = null,
    private val teamMemberDao: TeamMemberDao? = null,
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
        const val COLLECTION_BUS_ROUTES = "bus_routes"
        const val COLLECTION_HELP_DESK = "help_desk"
        const val COLLECTION_TEAM_MEMBERS = "team_members"
        const val PROFILE_DOC_DENSO = "Denso"
        private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{1,128}$")
        private const val PREFS_CLOUD_SEED = "dnha_cloud_seed_prefs"
        private const val KEY_BUS_ROUTES_SEEDED = "bus_routes_seeded_v1"
        private const val KEY_HELP_DESK_SEEDED = "help_desk_seeded_v1"
    }

    private val appContext = context.applicationContext
    private var firestore: FirebaseFirestore? = null

    private var vehicleListenerRegistration: ListenerRegistration? = null
    private var directoryListenerRegistration: ListenerRegistration? = null
    private var busRouteListenerRegistration: ListenerRegistration? = null
    private var helpDeskListenerRegistration: ListenerRegistration? = null
    private var teamMemberListenerRegistration: ListenerRegistration? = null
    private var userPermissionListenerRegistration: ListenerRegistration? = null
    private var allPermissionsListenerRegistration: ListenerRegistration? = null

    private var currentVehicleMode: VehicleListenerMode = VehicleListenerMode.NONE
    private var busRouteListenerActive: Boolean = false
    private var helpDeskListenerActive: Boolean = false
    private var teamMemberListenerActive: Boolean = false

    private val authSetupMutex = Mutex()
    private val vehicleSyncMutex = Mutex()
    private val vehicleSeedMutex = Mutex()
    private val helpDeskSyncMutex = Mutex()
    private val teamMemberSyncMutex = Mutex()
    private val busRouteSeedMutex = Mutex()

    @Volatile
    private var activeUid: String? = null

    @Volatile
    private var activeIsAdmin: Boolean = false

    @Volatile
    private var activeResolvedDisplayName: String = "User"

    @Volatile
    private var hasVerifiedDirectoryParity: Boolean = false

    private val connectivityManager: ConnectivityManager? = try {
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    } catch (_: Throwable) {
        null
    }

    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private val _isNetworkOnline = MutableStateFlow(checkCurrentConnectivity())
    val isNetworkOnline: StateFlow<Boolean> = _isNetworkOnline.asStateFlow()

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
        registerNetworkCallback()
    }

    private fun checkCurrentConnectivity(): Boolean {
        val cm = connectivityManager ?: return true
        return try {
            val activeNetwork = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(activeNetwork) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Throwable) {
            true
        }
    }

    private fun registerNetworkCallback() {
        val cm = connectivityManager ?: return
        try {
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    _isNetworkOnline.value = true
                    if (!activeUid.isNullOrBlank()) {
                        scope.launch {
                            verifyServerSync()
                        }
                    }
                }

                override fun onLost(network: Network) {
                    val online = checkCurrentConnectivity()
                    _isNetworkOnline.value = online
                    if (!online && !activeUid.isNullOrBlank()) {
                        _syncStatus.value = CloudSyncStatus.LocalOnly("Offline (Cached Data)")
                    }
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    val online = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    val prev = _isNetworkOnline.value
                    _isNetworkOnline.value = online
                    if (!online && !activeUid.isNullOrBlank()) {
                        _syncStatus.value = CloudSyncStatus.LocalOnly("Offline (Cached Data)")
                    } else if (online && !prev && !activeUid.isNullOrBlank()) {
                        scope.launch { verifyServerSync() }
                    }
                }
            }
            cm.registerDefaultNetworkCallback(callback)
            networkCallback = callback
        } catch (e: Throwable) {
            Log.d(TAG, "NetworkCallback registration skipped: ${e.message}")
        }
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
            ?: throw IllegalStateException("Verified Sign-In is required before accessing Cloud Database.")
    }

    private fun updateSyncStatusFromSnapshot(count: Int, isFromCache: Boolean) {
        val online = checkCurrentConnectivity()
        _isNetworkOnline.value = online
        _syncStatus.value = if (!online || isFromCache) {
            CloudSyncStatus.LocalOnly("Offline (Cached Data)")
        } else {
            CloudSyncStatus.LiveConnected(count = count)
        }
    }

    /**
     * Verifies Admin status strictly against the Firebase backend (Firestore Security Rules).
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

    suspend fun onUserAuthenticated(firebaseUser: FirebaseUser, isAdmin: Boolean): String = authSetupMutex.withLock {
        val uid = firebaseUser.uid
        if (uid.isBlank()) return@withLock if (isAdmin) "Administrator" else "User"
        activeUid = uid
        activeIsAdmin = isAdmin
        hasVerifiedDirectoryParity = false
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
            return@withLock resolved
        }

        val resolvedName = resolveAuthenticDisplayName(db, firebaseUser, isAdmin)
        activeResolvedDisplayName = resolvedName

        upsertSignedInUserProfile(db, firebaseUser, resolvedName, isAdmin)
        ensureUserPermissionDoc(db, firebaseUser, resolvedName, isAdmin)
        if (isAdmin) {
            ensureDensoAccessProfileDoc(db, uid)
        }
        startRealtimeListeners(forceReattach = true)
        resolvedName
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
            val existing = try {
                docRef.get(Source.SERVER).await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                docRef.get().await()
            }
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
     * Attaches root permission listeners and module listeners for an authenticated Firebase session.
     */
    @Synchronized
    fun startRealtimeListeners(forceReattach: Boolean = false) {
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
        userPermissionListenerRegistration?.remove()
        userPermissionListenerRegistration = null
        allPermissionsListenerRegistration?.remove()
        allPermissionsListenerRegistration = null

        if (forceReattach) {
            vehicleListenerRegistration?.remove()
            vehicleListenerRegistration = null
            directoryListenerRegistration?.remove()
            directoryListenerRegistration = null
            busRouteListenerRegistration?.remove()
            busRouteListenerRegistration = null
            helpDeskListenerRegistration?.remove()
            helpDeskListenerRegistration = null
            teamMemberListenerRegistration?.remove()
            teamMemberListenerRegistration = null

            currentVehicleMode = VehicleListenerMode.NONE
            busRouteListenerActive = false
            helpDeskListenerActive = false
            teamMemberListenerActive = false
        }

        val online = checkCurrentConnectivity()
        _isNetworkOnline.value = online
        _syncStatus.value = if (online) {
            CloudSyncStatus.Syncing
        } else {
            CloudSyncStatus.LocalOnly("Offline (Cached Data)")
        }

        try {
            if (isAdminSession) {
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
                            reconcileModuleListeners(db, uid, isAdmin = true, profile = _currentPermissionProfile.value)
                        }
                    }
            } else {
                val userPermPath = "$COLLECTION_USER_PERMISSIONS/$uid"
                userPermissionListenerRegistration = db.collection(COLLECTION_USER_PERMISSIONS)
                    .document(uid)
                    .addSnapshotListener { doc, err ->
                        if (err != null) {
                            if (Firebase.auth.currentUser?.uid == uid) {
                                handleFirestoreError(err, OperationType.GET, userPermPath)
                                val fallback = UserPermissionProfile.defaultForUser(
                                    uid = uid,
                                    displayName = activeResolvedDisplayName,
                                    email = currentUser.email.orEmpty(),
                                    phoneNumber = currentUser.phoneNumber.orEmpty(),
                                    isAdmin = false
                                )
                                _currentPermissionProfile.value = fallback
                                _permissionsLoaded.value = true
                                reconcileModuleListeners(db, uid, isAdmin = false, profile = fallback)
                            }
                            return@addSnapshotListener
                        }
                        if (Firebase.auth.currentUser?.uid != uid) return@addSnapshotListener
                        val parsed = if (doc != null && doc.exists()) parseUserPermissionDoc(doc) else null
                        val effective = parsed ?: UserPermissionProfile.defaultForUser(
                            uid = uid,
                            displayName = activeResolvedDisplayName,
                            email = currentUser.email.orEmpty(),
                            phoneNumber = currentUser.phoneNumber.orEmpty(),
                            isAdmin = false
                        )
                        _currentPermissionProfile.value = effective
                        _permissionsLoaded.value = true
                        reconcileModuleListeners(db, uid, isAdmin = false, profile = effective)
                    }
            }

            // Immediately attach baseline module listeners using current permission snapshot
            reconcileModuleListeners(db, uid, isAdminSession, _currentPermissionProfile.value)
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, COLLECTION_VEHICLES)
            _syncStatus.value = CloudSyncStatus.Error("Cloud sync error: ${e.message ?: "Unavailable"}")
        }
    }

    /**
     * Dynamically attaches/detaches module snapshot listeners whenever permissions or roles change.
     */
    @Synchronized
    private fun reconcileModuleListeners(
        db: FirebaseFirestore,
        uid: String,
        isAdmin: Boolean,
        profile: UserPermissionProfile?
    ) {
        if (activeUid != uid) return

        val isActiveUser = profile?.isActive != false
        val hasDetailPerms = isActiveUser && profile != null &&
            (profile.showName || profile.showMemberNo || profile.showMobile || profile.showDepartment)

        val desiredVehicleMode = when {
            isAdmin -> VehicleListenerMode.ADMIN_VEHICLES
            hasDetailPerms -> VehicleListenerMode.PERMITTED_VEHICLES
            else -> VehicleListenerMode.DIRECTORY
        }

        if (desiredVehicleMode != currentVehicleMode) {
            vehicleListenerRegistration?.remove()
            vehicleListenerRegistration = null
            directoryListenerRegistration?.remove()
            directoryListenerRegistration = null
            currentVehicleMode = desiredVehicleMode

            when (desiredVehicleMode) {
                VehicleListenerMode.ADMIN_VEHICLES,
                VehicleListenerMode.PERMITTED_VEHICLES -> {
                    val query = if (desiredVehicleMode == VehicleListenerMode.ADMIN_VEHICLES) {
                        db.collection(COLLECTION_VEHICLES)
                    } else {
                        db.collection(COLLECTION_VEHICLES).whereEqualTo("tenantId", TENANT_ID)
                    }
                    vehicleListenerRegistration = query.addSnapshotListener { snapshots, error ->
                        if (error != null) {
                            currentVehicleMode = VehicleListenerMode.NONE
                            if (Firebase.auth.currentUser?.uid == uid) {
                                handleFirestoreError(error, OperationType.LIST, COLLECTION_VEHICLES)
                                val codeLabel = (error as? FirebaseFirestoreException)?.code?.name ?: "ERROR"
                                _syncStatus.value = CloudSyncStatus.Error("Vehicles sync ($codeLabel)")
                            }
                            return@addSnapshotListener
                        }
                        if (snapshots != null) {
                            val fromCache = snapshots.metadata.isFromCache
                            scope.launch {
                                try {
                                    val cloudRecords = snapshots.documents.mapNotNull { parseVehicleDoc(it) }
                                    if (cloudRecords.isNotEmpty()) {
                                        reconcileVehicleRecordsIntoRoom(cloudRecords)
                                        if (desiredVehicleMode == VehicleListenerMode.ADMIN_VEHICLES &&
                                            !fromCache &&
                                            !hasVerifiedDirectoryParity
                                        ) {
                                            ensureDirectoryBackfilled(db, cloudRecords)
                                        }
                                    } else if (desiredVehicleMode == VehicleListenerMode.ADMIN_VEHICLES && !fromCache) {
                                        seedInitialVehiclesIfCloudEmpty(db)
                                    }
                                    val count = if (cloudRecords.isNotEmpty()) cloudRecords.size else vehicleDao.getRecordCount()
                                    updateSyncStatusFromSnapshot(count, fromCache)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    Log.e(TAG, "Error reconciling vehicle snapshot: ${e.message}")
                                    _syncStatus.value = CloudSyncStatus.Error("Local cache update failed")
                                }
                            }
                        }
                    }
                }
                VehicleListenerMode.DIRECTORY -> {
                    directoryListenerRegistration = db.collection(COLLECTION_VEHICLE_DIRECTORY)
                        .whereEqualTo("tenantId", TENANT_ID)
                        .addSnapshotListener { snapshots, error ->
                            if (error != null) {
                                currentVehicleMode = VehicleListenerMode.NONE
                                if (Firebase.auth.currentUser?.uid == uid) {
                                    handleFirestoreError(error, OperationType.LIST, COLLECTION_VEHICLE_DIRECTORY)
                                    val codeLabel = (error as? FirebaseFirestoreException)?.code?.name ?: "ERROR"
                                    _syncStatus.value = CloudSyncStatus.Error("Directory sync ($codeLabel)")
                                }
                                return@addSnapshotListener
                            }
                            if (snapshots != null) {
                                val fromCache = snapshots.metadata.isFromCache
                                scope.launch {
                                    try {
                                        val dirRecords = snapshots.documents.mapNotNull { parseDirectoryDoc(it) }
                                        if (dirRecords.isNotEmpty()) {
                                            reconcileDirectoryRecordsIntoRoom(dirRecords)
                                        }
                                        val count = if (dirRecords.isNotEmpty()) dirRecords.size else vehicleDao.getRecordCount()
                                        updateSyncStatusFromSnapshot(count, fromCache)
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        Log.e(TAG, "Directory sync local error: ${e.message}")
                                    }
                                }
                            }
                        }
                }
                VehicleListenerMode.NONE -> Unit
            }
        }

        // Bus Routes listener
        val shouldListenBusRoutes = isAdmin || (isActiveUser && profile?.canViewBusRoutes == true)
        if (shouldListenBusRoutes && !busRouteListenerActive) {
            busRouteListenerActive = true
            val query = if (isAdmin) {
                db.collection(COLLECTION_BUS_ROUTES)
            } else {
                db.collection(COLLECTION_BUS_ROUTES).whereEqualTo("tenantId", TENANT_ID)
            }
            busRouteListenerRegistration = query.addSnapshotListener { snapshots, error ->
                if (error != null) {
                    busRouteListenerActive = false
                    if (Firebase.auth.currentUser?.uid == uid) {
                        handleFirestoreError(error, OperationType.LIST, COLLECTION_BUS_ROUTES)
                    }
                    return@addSnapshotListener
                }
                if (snapshots != null) {
                    val cloudRoutes = snapshots.documents.mapNotNull { parseBusRouteDoc(it) }
                    if (cloudRoutes.isNotEmpty()) {
                        BusRouteRepository.applyCloudRoutes(cloudRoutes)
                    } else if (isAdmin && !snapshots.metadata.isFromCache) {
                        scope.launch {
                            seedInitialBusRoutesIfCloudEmpty(db)
                        }
                    }
                }
            }
        } else if (!shouldListenBusRoutes && busRouteListenerActive) {
            busRouteListenerRegistration?.remove()
            busRouteListenerRegistration = null
            busRouteListenerActive = false
        }

        // Help Desk listener
        val shouldListenHelpDesk = isAdmin || (isActiveUser && profile?.canViewHelpDesk == true)
        if (shouldListenHelpDesk && !helpDeskListenerActive) {
            helpDeskListenerActive = true
            val query = if (isAdmin) {
                db.collection(COLLECTION_HELP_DESK)
            } else {
                db.collection(COLLECTION_HELP_DESK).whereEqualTo("tenantId", TENANT_ID)
            }
            helpDeskListenerRegistration = query.addSnapshotListener { snapshots, error ->
                if (error != null) {
                    helpDeskListenerActive = false
                    if (Firebase.auth.currentUser?.uid == uid) {
                        handleFirestoreError(error, OperationType.LIST, COLLECTION_HELP_DESK)
                    }
                    return@addSnapshotListener
                }
                if (snapshots != null) {
                    val contacts = snapshots.documents.mapNotNull { parseHelpDeskDoc(it) }
                    scope.launch {
                        if (contacts.isNotEmpty()) {
                            reconcileHelpDeskIntoRoom(contacts)
                        } else if (isAdmin && !snapshots.metadata.isFromCache) {
                            seedInitialHelpDeskIfCloudEmpty()
                        }
                    }
                }
            }
        } else if (!shouldListenHelpDesk && helpDeskListenerActive) {
            helpDeskListenerRegistration?.remove()
            helpDeskListenerRegistration = null
            helpDeskListenerActive = false
        }

        // Team Members listener
        val shouldListenTeamMembers = isAdmin || (isActiveUser && profile?.canViewTeamMembers == true)
        if (shouldListenTeamMembers && !teamMemberListenerActive) {
            teamMemberListenerActive = true
            val query = if (isAdmin) {
                db.collection(COLLECTION_TEAM_MEMBERS)
            } else {
                db.collection(COLLECTION_TEAM_MEMBERS).whereEqualTo("tenantId", TENANT_ID)
            }
            teamMemberListenerRegistration = query.addSnapshotListener { snapshots, error ->
                if (error != null) {
                    teamMemberListenerActive = false
                    if (Firebase.auth.currentUser?.uid == uid) {
                        handleFirestoreError(error, OperationType.LIST, COLLECTION_TEAM_MEMBERS)
                    }
                    return@addSnapshotListener
                }
                if (snapshots != null) {
                    val cloudMembers = snapshots.documents.mapNotNull { parseTeamMemberDoc(it) }
                    if (cloudMembers.isNotEmpty()) {
                        scope.launch {
                            reconcileTeamMembersIntoRoom(cloudMembers)
                        }
                    }
                }
            }
        } else if (!shouldListenTeamMembers && teamMemberListenerActive) {
            teamMemberListenerRegistration?.remove()
            teamMemberListenerRegistration = null
            teamMemberListenerActive = false
        }
    }

    /**
     * Genuine server-verified manual sync (replaces simulated sync UI).
     * Refreshes Firebase ID token claims, reloads UID-scoped permissions from server,
     * pulls the authoritative collection from Source.SERVER, reconciles into Room, and
     * force-reattaches any terminated real-time snapshot listeners.
     */
    suspend fun verifyServerSync(): Result<Int> = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext Result.failure(IllegalStateException("Cloud Database unavailable"))
        val currentUser = try { Firebase.auth.currentUser } catch (_: Exception) { null }
        val uid = activeUid ?: currentUser?.uid
        if (uid.isNullOrBlank()) {
            _syncStatus.value = CloudSyncStatus.LocalOnly("Sign in to enable live Cloud Sync")
            return@withContext Result.failure(IllegalStateException("Not signed in"))
        }

        if (!checkCurrentConnectivity()) {
            _isNetworkOnline.value = false
            _syncStatus.value = CloudSyncStatus.LocalOnly("Offline (Cached Data)")
            return@withContext Result.failure(IllegalStateException("Device is offline"))
        }

        _syncStatus.value = CloudSyncStatus.Syncing
        return@withContext try {
            // Ensure JWT reflects latest email_verified claim before querying Firestore server
            try {
                currentUser?.reload()?.await()
                currentUser?.getIdToken(true)?.await()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Proceed if user reload transiently fails
            }

            val isAdmin = activeIsAdmin
            if (!isAdmin) {
                try {
                    val permDoc = db.collection(COLLECTION_USER_PERMISSIONS).document(uid).get(Source.SERVER).await()
                    if (permDoc.exists()) {
                        parseUserPermissionDoc(permDoc)?.let { parsed ->
                            _currentPermissionProfile.value = parsed
                            _permissionsLoaded.value = true
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    // Continue with existing permission profile if server permission fetch failed
                }
            }

            val profile = _currentPermissionProfile.value
            val hasDetailPerms = profile?.isActive == true &&
                (profile.showName || profile.showMemberNo || profile.showMobile || profile.showDepartment)

            val snap = when {
                isAdmin -> db.collection(COLLECTION_VEHICLES).get(Source.SERVER).await()
                hasDetailPerms -> db.collection(COLLECTION_VEHICLES).whereEqualTo("tenantId", TENANT_ID).get(Source.SERVER).await()
                else -> db.collection(COLLECTION_VEHICLE_DIRECTORY).whereEqualTo("tenantId", TENANT_ID).get(Source.SERVER).await()
            }

            if (isAdmin || hasDetailPerms) {
                val records = snap.documents.mapNotNull { parseVehicleDoc(it) }
                if (records.isNotEmpty()) {
                    reconcileVehicleRecordsIntoRoom(records)
                    if (isAdmin) {
                        ensureDirectoryBackfilled(db, records)
                    }
                } else if (isAdmin) {
                    seedInitialVehiclesIfCloudEmpty(db)
                }
            } else {
                val dirRecords = snap.documents.mapNotNull { parseDirectoryDoc(it) }
                if (dirRecords.isNotEmpty()) {
                    reconcileDirectoryRecordsIntoRoom(dirRecords)
                }
            }

            val finalCount = if (snap.documents.isNotEmpty()) snap.documents.size else vehicleDao.getRecordCount()
            _isNetworkOnline.value = true
            _syncStatus.value = CloudSyncStatus.LiveConnected(count = finalCount)
            withContext(Dispatchers.Main) {
                startRealtimeListeners(forceReattach = true)
            }
            Result.success(finalCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, COLLECTION_VEHICLES)
            val offline = !checkCurrentConnectivity()
            _isNetworkOnline.value = !offline
            val codeLabel = (e as? FirebaseFirestoreException)?.code?.name
            val errDetail = if (!codeLabel.isNullOrBlank()) "$codeLabel: ${e.message.orEmpty()}" else e.message ?: "Retry"
            _syncStatus.value = if (offline) {
                CloudSyncStatus.LocalOnly("Offline (Cached Data)")
            } else {
                CloudSyncStatus.Error(errDetail)
            }
            Result.failure(e)
        }
    }

    private suspend fun reconcileVehicleRecordsIntoRoom(cloudRecords: List<VehicleRecord>) = vehicleSyncMutex.withLock {
        VehicleCloudReconciler.reconcileVehicles(vehicleDao, cloudRecords)
    }

    private suspend fun reconcileDirectoryRecordsIntoRoom(dirRecords: List<VehicleRecord>) = vehicleSyncMutex.withLock {
        VehicleCloudReconciler.reconcileDirectory(vehicleDao, dirRecords)
    }

    private suspend fun seedInitialVehiclesIfCloudEmpty(db: FirebaseFirestore) = vehicleSeedMutex.withLock {
        val uid = activeUid ?: return@withLock
        if (!activeIsAdmin) return@withLock
        try {
            val check = db.collection(COLLECTION_VEHICLES).limit(1).get(Source.SERVER).await()
            if (!check.isEmpty) return@withLock
            val sourceRecords = vehicleDao.getAllRecords().ifEmpty {
                TmsVehVikas1MasterData.getAllRecords()
            }
            if (sourceRecords.isNotEmpty()) {
                val existingDirIds = db.collection(COLLECTION_VEHICLE_DIRECTORY)
                    .get(Source.SERVER).await().documents.map { it.id }.toSet()
                batchUploadRecords(sourceRecords, existingVehicleIds = emptySet(), existingDirectoryIds = existingDirIds)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Initial vehicles cloud seed skipped: ${e.message}")
        }
    }

    private suspend fun ensureDirectoryBackfilled(
        db: FirebaseFirestore,
        cloudRecords: List<VehicleRecord>
    ) = vehicleSeedMutex.withLock {
        if (!activeIsAdmin || cloudRecords.isEmpty()) return@withLock
        val uid = activeUid ?: return@withLock
        try {
            val existingDirDocs = db.collection(COLLECTION_VEHICLE_DIRECTORY).get(Source.SERVER).await().documents
            val existingDirIds = existingDirDocs.map { it.id }.toSet()
            val missing = cloudRecords.filter { rec ->
                val docId = resolveVehicleDocId(rec)
                docId !in existingDirIds
            }
            if (missing.isNotEmpty()) {
                for (chunk in missing.chunked(250)) {
                    val batch = db.batch()
                    for (rec in chunk) {
                        val docId = resolveVehicleDocId(rec)
                        val dirRef = db.collection(COLLECTION_VEHICLE_DIRECTORY).document(docId)
                        batch.set(dirRef, toDirectoryPayloadMap(rec, uid, isCreate = true))
                    }
                    batch.commit().await()
                }
            }
            hasVerifiedDirectoryParity = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Vehicle directory parity backfill skipped: ${e.message}")
        }
    }

    private suspend fun reconcileHelpDeskIntoRoom(cloudContacts: List<TransportHelpDeskContact>) = helpDeskSyncMutex.withLock {
        val dao = transportHelpDeskDao ?: return@withLock
        if (cloudContacts.isEmpty()) return@withLock

        val existing = dao.getAllContacts()
        val byDocId = existing.filter { it.cloudDocId.isNotBlank() }.associateBy { it.cloudDocId }
        val unmatchedByName = existing
            .filter { it.cloudDocId.isBlank() }
            .groupBy { it.companyName.trim().lowercase() }
            .mapValues { it.value.toMutableList() }

        val activeIds = cloudContacts.mapNotNull { it.cloudDocId.takeIf(String::isNotBlank) }.toSet()
        val toInsert = mutableListOf<TransportHelpDeskContact>()

        for (cloudContact in cloudContacts) {
            val match = byDocId[cloudContact.cloudDocId]
                ?: unmatchedByName[cloudContact.companyName.trim().lowercase()]?.let {
                    if (it.isNotEmpty()) it.removeAt(0) else null
                }
            if (match != null) {
                val updated = cloudContact.copy(id = match.id)
                if (updated != match) {
                    dao.updateContact(updated)
                }
            } else {
                toInsert.add(cloudContact.copy(id = 0L))
            }
        }
        if (toInsert.isNotEmpty()) {
            dao.insertContacts(toInsert)
        }
        val deletedIds = existing
            .filter { it.cloudDocId.isNotBlank() && it.cloudDocId !in activeIds }
            .map { it.id }
        if (deletedIds.isNotEmpty()) {
            deletedIds.chunked(500).forEach { dao.deleteByIds(it) }
        }
    }

    private suspend fun reconcileTeamMembersIntoRoom(cloudMembers: List<TeamMember>) = teamMemberSyncMutex.withLock {
        val dao = teamMemberDao ?: return@withLock
        if (cloudMembers.isEmpty()) return@withLock

        val existing = dao.getAllTeamMembers()
        val byDocId = existing.filter { it.cloudDocId.isNotBlank() }.associateBy { it.cloudDocId }
        val unmatchedByEmp = existing
            .filter { it.cloudDocId.isBlank() && it.teamMemberNumber.isNotBlank() }
            .groupBy { "${it.teamMemberNumber.trim()}|${it.teamMemberName.trim().lowercase()}" }
            .mapValues { it.value.toMutableList() }

        val activeIds = cloudMembers.mapNotNull { it.cloudDocId.takeIf(String::isNotBlank) }.toSet()
        val toInsert = mutableListOf<TeamMember>()

        for (cloudMember in cloudMembers) {
            val match = byDocId[cloudMember.cloudDocId]
                ?: unmatchedByEmp["${cloudMember.teamMemberNumber.trim()}|${cloudMember.teamMemberName.trim().lowercase()}"]?.let {
                    if (it.isNotEmpty()) it.removeAt(0) else null
                }
            if (match != null) {
                val updated = cloudMember.copy(id = match.id, createdAt = match.createdAt)
                if (updated != match) {
                    dao.updateTeamMember(updated)
                }
            } else {
                toInsert.add(cloudMember.copy(id = 0L))
            }
        }
        if (toInsert.isNotEmpty()) {
            dao.insertTeamMembers(toInsert)
        }
        val deletedIds = existing
            .filter { it.cloudDocId.isNotBlank() && it.cloudDocId !in activeIds }
            .map { it.id }
        if (deletedIds.isNotEmpty()) {
            deletedIds.chunked(500).forEach { dao.deleteByIds(it) }
        }
    }

    private suspend fun seedInitialBusRoutesIfCloudEmpty(db: FirebaseFirestore) = busRouteSeedMutex.withLock {
        val prefs = appContext.getSharedPreferences(PREFS_CLOUD_SEED, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_BUS_ROUTES_SEEDED, false)) return@withLock
        val uid = activeUid ?: return@withLock
        if (!activeIsAdmin) return@withLock
        try {
            val check = db.collection(COLLECTION_BUS_ROUTES).limit(1).get(Source.SERVER).await()
            if (!check.isEmpty) {
                prefs.edit().putBoolean(KEY_BUS_ROUTES_SEEDED, true).apply()
                return@withLock
            }
            val routes = BusRouteDataSeeder.getAllRoutes()
            if (routes.isNotEmpty()) {
                for (chunk in routes.chunked(250)) {
                    val batch = db.batch()
                    for (route in chunk) {
                        val docId = sanitizeDocId(route.id, "route_${System.currentTimeMillis()}")
                        val ref = db.collection(COLLECTION_BUS_ROUTES).document(docId)
                        batch.set(ref, toBusRoutePayloadMap(route.copy(id = docId), uid, isCreate = true))
                    }
                    batch.commit().await()
                }
                prefs.edit().putBoolean(KEY_BUS_ROUTES_SEEDED, true).apply()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Initial bus routes cloud seed skipped: ${e.message}")
        }
    }

    private suspend fun seedInitialHelpDeskIfCloudEmpty() {
        val db = firestore ?: return
        val prefs = appContext.getSharedPreferences(PREFS_CLOUD_SEED, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_HELP_DESK_SEEDED, false)) return
        val uid = activeUid ?: return
        if (!activeIsAdmin) return
        try {
            val check = db.collection(COLLECTION_HELP_DESK).limit(1).get(Source.SERVER).await()
            if (!check.isEmpty) {
                prefs.edit().putBoolean(KEY_HELP_DESK_SEEDED, true).apply()
                return
            }
            val defaults = InitialDataSeeder.getDefaultHelpDeskContacts()
            if (defaults.isNotEmpty()) {
                val batch = db.batch()
                defaults.forEachIndexed { idx, c ->
                    val docId = c.cloudDocId.ifBlank { "hd_default_${idx + 1}" }
                    val ref = db.collection(COLLECTION_HELP_DESK).document(docId)
                    batch.set(ref, toHelpDeskPayloadMap(c.copy(cloudDocId = docId), uid, isCreate = true))
                }
                batch.commit().await()
                prefs.edit().putBoolean(KEY_HELP_DESK_SEEDED, true).apply()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Initial help desk cloud seed skipped: ${e.message}")
        }
    }

    private fun sanitizeDocId(raw: String, fallbackPrefix: String): String {
        val clean = raw.replace("[^a-zA-Z0-9_\\-]".toRegex(), "_")
            .replace("_+".toRegex(), "_")
            .trim('_')
            .take(120)
        return if (clean.isNotBlank() && VALID_ID_REGEX.matches(clean)) {
            clean
        } else {
            "${fallbackPrefix}_${System.currentTimeMillis()}".take(120)
        }
    }

    /* -------------------------------------------------------------------------- */
    /* PARSERS                                                                    */
    /* -------------------------------------------------------------------------- */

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
                createdAt = createdAt,
                cloudDocId = doc.id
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
                createdAt = createdAt,
                cloudDocId = doc.id
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseBusRouteDoc(doc: DocumentSnapshot): BusRouteRecord? {
        return try {
            val routeId = doc.getString("id")?.takeIf { it.isNotBlank() } ?: doc.id
            val shift = BusShift.fromCode(doc.getString("shift")) ?: BusShift.A
            val routeNumber = doc.getString("routeNumber") ?: return null
            @Suppress("UNCHECKED_CAST")
            val rawStops = doc.get("stops") as? List<Map<String, Any?>> ?: emptyList()
            val stops = rawStops.mapIndexed { idx, m ->
                BusStop(
                    sequence = (m["sequence"] as? Number)?.toInt() ?: (idx + 1),
                    stopName = (m["stopName"] as? String).orEmpty(),
                    landmark = (m["landmark"] as? String).orEmpty(),
                    rawTime = (m["rawTime"] as? String).orEmpty(),
                    normalizedTime = (m["normalizedTime"] as? String).orEmpty(),
                    isDropOnly = (m["isDropOnly"] as? Boolean) ?: false,
                    isPickupOnly = (m["isPickupOnly"] as? Boolean) ?: false,
                    stopRemark = (m["stopRemark"] as? String).orEmpty(),
                    specialNote = (m["specialNote"] as? String).orEmpty()
                )
            }
            val updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.toDate()?.time ?: System.currentTimeMillis()

            BusRouteRecord(
                id = routeId,
                shift = shift,
                routeNumber = routeNumber,
                routeName = doc.getString("routeName").orEmpty(),
                stops = stops,
                vehicleCapacity = doc.getString("vehicleCapacity").orEmpty(),
                vehicleNumber = doc.getString("vehicleNumber").orEmpty(),
                transportName = doc.getString("transportName").orEmpty(),
                transportCategory = doc.getString("transportCategory").orEmpty(),
                driverSupervisorName = doc.getString("driverSupervisorName").orEmpty(),
                driverSupervisorNumber = doc.getString("driverSupervisorNumber").orEmpty(),
                driverName = doc.getString("driverName").orEmpty(),
                driverContact = doc.getString("driverContact").orEmpty(),
                supervisorName = doc.getString("supervisorName").orEmpty(),
                supervisorContact = doc.getString("supervisorContact").orEmpty(),
                coordinatorName = doc.getString("coordinatorName").orEmpty(),
                coordinatorContact = doc.getString("coordinatorContact").orEmpty(),
                destination = doc.getString("destination").orEmpty().ifBlank { "DNHA" },
                destinationTime = doc.getString("destinationTime").orEmpty(),
                destinationRawTime = doc.getString("destinationRawTime").orEmpty(),
                sourceDocument = doc.getString("sourceDocument").orEmpty(),
                sourcePage = (doc.get("sourcePage") as? Number)?.toInt() ?: 1,
                effectiveDate = doc.getString("effectiveDate").orEmpty(),
                notes = doc.getString("notes").orEmpty(),
                isAlternativeRoster = doc.getBoolean("isAlternativeRoster") ?: false,
                isAdminModified = doc.getBoolean("isAdminModified") ?: false,
                lastModifiedAt = updatedAt
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseHelpDeskDoc(doc: DocumentSnapshot): TransportHelpDeskContact? {
        return try {
            val company = doc.getString("companyName") ?: return null
            TransportHelpDeskContact(
                id = 0L,
                companyName = company,
                supervisorName = doc.getString("supervisorName").orEmpty(),
                supervisorMobile = doc.getString("supervisorMobile").orEmpty(),
                officeMobile = doc.getString("officeMobile").orEmpty(),
                officeInchargeName = doc.getString("officeInchargeName").orEmpty(),
                officeInchargeMobile = doc.getString("officeInchargeMobile").orEmpty(),
                additionalContactType = doc.getString("additionalContactType").orEmpty(),
                additionalContactName = doc.getString("additionalContactName").orEmpty(),
                additionalContactMobile = doc.getString("additionalContactMobile").orEmpty(),
                notes = doc.getString("notes").orEmpty(),
                sortOrder = (doc.get("sortOrder") as? Number)?.toInt() ?: 0,
                cloudDocId = doc.id
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseTeamMemberDoc(doc: DocumentSnapshot): TeamMember? {
        return try {
            val name = doc.getString("teamMemberName") ?: return null
            val createdAt = doc.getTimestamp("createdAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.toDate()?.time ?: System.currentTimeMillis()
            val updatedAt = doc.getTimestamp("updatedAt", DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.toDate()?.time ?: System.currentTimeMillis()
            TeamMember(
                id = 0L,
                sNo = doc.getString("sNo").orEmpty(),
                teamMemberNumber = doc.getString("teamMemberNumber").orEmpty(),
                teamMemberName = name,
                contactNumber = doc.getString("contactNumber").orEmpty(),
                gender = doc.getString("gender").orEmpty(),
                department = doc.getString("department").orEmpty(),
                createdAt = createdAt,
                updatedAt = updatedAt,
                cloudDocId = doc.id
            )
        } catch (_: Exception) {
            null
        }
    }

    /* -------------------------------------------------------------------------- */
    /* PAYLOAD BUILDERS & DOC ID GENERATORS                                       */
    /* -------------------------------------------------------------------------- */

    fun resolveVehicleDocId(record: VehicleRecord): String =
        VehicleCloudReconciler.resolveVehicleDocId(record)

    private fun resolveHelpDeskDocId(contact: TransportHelpDeskContact): String {
        if (contact.cloudDocId.isNotBlank() && VALID_ID_REGEX.matches(contact.cloudDocId)) {
            return contact.cloudDocId
        }
        val cleanCompany = contact.companyName.replace("[^a-zA-Z0-9]".toRegex(), "_").take(40)
        return sanitizeDocId("hd_${contact.sortOrder}_${cleanCompany}_${System.currentTimeMillis()}", "hd")
    }

    private fun resolveTeamMemberDocId(member: TeamMember): String {
        if (member.cloudDocId.isNotBlank() && VALID_ID_REGEX.matches(member.cloudDocId)) {
            return member.cloudDocId
        }
        val empPart = member.teamMemberNumber.replace("[^a-zA-Z0-9]".toRegex(), "_").take(20)
        val namePart = member.teamMemberName.replace("[^a-zA-Z0-9]".toRegex(), "_").take(30)
        val base = if (empPart.isNotBlank()) "tm_${empPart}_${namePart}" else "tm_${namePart}_${System.currentTimeMillis()}"
        return sanitizeDocId(base, "tm")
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

    private fun toBusRoutePayloadMap(route: BusRouteRecord, uid: String, isCreate: Boolean): Map<String, Any> {
        val stopMaps = route.stops.take(150).map { s ->
            mapOf(
                "sequence" to s.sequence,
                "stopName" to s.stopName.take(120),
                "landmark" to s.landmark.take(120),
                "rawTime" to s.rawTime.take(40),
                "normalizedTime" to s.normalizedTime.take(40),
                "isDropOnly" to s.isDropOnly,
                "isPickupOnly" to s.isPickupOnly,
                "stopRemark" to s.stopRemark.take(80),
                "specialNote" to s.specialNote.take(120)
            )
        }
        val map = mutableMapOf<String, Any>(
            "shift" to route.shift.code,
            "routeNumber" to route.routeNumber.trim().ifBlank { "ROUTE" }.take(80),
            "routeName" to route.routeName.take(180),
            "stops" to stopMaps,
            "vehicleCapacity" to route.vehicleCapacity.take(40),
            "vehicleNumber" to route.vehicleNumber.take(80),
            "transportName" to route.transportName.take(100),
            "transportCategory" to route.transportCategory.take(60),
            "driverSupervisorName" to route.driverSupervisorName.take(100),
            "driverSupervisorNumber" to route.driverSupervisorNumber.take(60),
            "driverName" to route.driverName.take(100),
            "driverContact" to route.driverContact.take(60),
            "supervisorName" to route.supervisorName.take(100),
            "supervisorContact" to route.supervisorContact.take(60),
            "coordinatorName" to route.coordinatorName.take(100),
            "coordinatorContact" to route.coordinatorContact.take(60),
            "destination" to route.destination.take(100),
            "destinationTime" to route.destinationTime.take(60),
            "destinationRawTime" to route.destinationRawTime.take(60),
            "sourceDocument" to route.sourceDocument.take(150),
            "sourcePage" to route.sourcePage.coerceIn(0, 500),
            "effectiveDate" to route.effectiveDate.take(60),
            "notes" to route.notes.take(500),
            "isAlternativeRoster" to route.isAlternativeRoster,
            "isAdminModified" to route.isAdminModified,
            "updatedByUid" to uid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (isCreate) {
            map["id"] = route.id.take(128)
            map["tenantId"] = TENANT_ID
            map["createdAt"] = FieldValue.serverTimestamp()
        }
        return map
    }

    private fun toHelpDeskPayloadMap(contact: TransportHelpDeskContact, uid: String, isCreate: Boolean): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "companyName" to contact.companyName.trim().ifBlank { "Transport Operator" }.take(120),
            "supervisorName" to contact.supervisorName.take(100),
            "supervisorMobile" to contact.supervisorMobile.take(60),
            "officeMobile" to contact.officeMobile.take(60),
            "officeInchargeName" to contact.officeInchargeName.take(100),
            "officeInchargeMobile" to contact.officeInchargeMobile.take(60),
            "additionalContactType" to contact.additionalContactType.take(80),
            "additionalContactName" to contact.additionalContactName.take(100),
            "additionalContactMobile" to contact.additionalContactMobile.take(60),
            "notes" to contact.notes.take(500),
            "sortOrder" to contact.sortOrder.coerceIn(0, 10000),
            "updatedByUid" to uid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (isCreate) {
            map["tenantId"] = TENANT_ID
            map["createdAt"] = FieldValue.serverTimestamp()
        }
        return map
    }

    private fun toTeamMemberPayloadMap(member: TeamMember, uid: String, isCreate: Boolean): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "sNo" to member.sNo.take(20),
            "teamMemberNumber" to member.teamMemberNumber.take(40),
            "teamMemberName" to member.teamMemberName.trim().ifBlank { "Team Member" }.take(120),
            "contactNumber" to member.contactNumber.take(60),
            "gender" to member.gender.take(20),
            "department" to member.department.take(80),
            "updatedByUid" to uid,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (isCreate) {
            map["tenantId"] = TENANT_ID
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
    /* ADMIN WRITE OPERATIONS — VEHICLES                                          */
    /* -------------------------------------------------------------------------- */

    suspend fun uploadRecord(record: VehicleRecord): Result<String> = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext Result.failure(IllegalStateException("Cloud Database unavailable"))
        if (!checkCurrentConnectivity()) {
            _isNetworkOnline.value = false
            _syncStatus.value = CloudSyncStatus.LocalOnly("Offline (Cached Data)")
            return@withContext Result.failure(
                IllegalStateException("Device is offline. Connect to the internet to save changes to Cloud Database.")
            )
        }

        var docPath = COLLECTION_VEHICLES
        try {
            val uid = requireUid()
            val resolvedId = resolveExistingServerVehicleDocId(db, record) ?: resolveVehicleDocId(record)
            docPath = "$COLLECTION_VEHICLES/$resolvedId"
            val vehRef = db.collection(COLLECTION_VEHICLES).document(resolvedId)
            val dirRef = db.collection(COLLECTION_VEHICLE_DIRECTORY).document(resolvedId)

            val vehExists = vehRef.get(Source.SERVER).await().exists()
            val dirExists = dirRef.get(Source.SERVER).await().exists()

            // Atomic WriteBatch guarantees both /vehicles (PII) and /vehicle_directory (public index)
            // commit together on the Firebase server without split-brain drift.
            val batch = db.batch()
            if (vehExists) {
                batch.update(vehRef, toVehiclePayloadMap(record, uid, isCreate = false))
            } else {
                batch.set(vehRef, toVehiclePayloadMap(record, uid, isCreate = true))
            }
            if (dirExists) {
                batch.update(dirRef, toDirectoryPayloadMap(record, uid, isCreate = false))
            } else {
                batch.set(dirRef, toDirectoryPayloadMap(record, uid, isCreate = true))
            }
            batch.commit().await()
            Result.success(resolvedId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private suspend fun resolveExistingServerVehicleDocId(
        db: FirebaseFirestore,
        record: VehicleRecord
    ): String? {
        if (record.cloudDocId.isNotBlank() && VALID_ID_REGEX.matches(record.cloudDocId)) {
            return record.cloudDocId
        }
        return try {
            val pageDocs = db.collection(COLLECTION_VEHICLES)
                .whereEqualTo("pageNumber", record.pageNumber.coerceIn(1, 1000))
                .get(Source.SERVER)
                .await()
                .documents
            val catMatch = if (record.vehicleCategory.isNotBlank()) {
                pageDocs.firstOrNull {
                    it.getString("vehicleCategory").orEmpty()
                        .equals(record.vehicleCategory.trim(), ignoreCase = true)
                }
            } else null
            val empMatch = if (catMatch == null && (record.teamMemberNumber.isNotBlank() || record.teamMemberName.isNotBlank())) {
                pageDocs.firstOrNull {
                    it.getString("teamMemberNumber").orEmpty().trim() == record.teamMemberNumber.trim() &&
                        it.getString("teamMemberName").orEmpty().trim().equals(record.teamMemberName.trim(), ignoreCase = true)
                }
            } else null
            (catMatch ?: empMatch)?.id?.takeIf { VALID_ID_REGEX.matches(it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    suspend fun deleteRecord(record: VehicleRecord): Result<Unit> = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext Result.failure(IllegalStateException("Cloud Database unavailable"))
        if (!checkCurrentConnectivity()) {
            return@withContext Result.failure(
                IllegalStateException("Device is offline. Connect to the internet to delete records from Cloud Database.")
            )
        }
        var docPath = COLLECTION_VEHICLES
        try {
            requireUid()
            val docId = resolveVehicleDocId(record)
            docPath = "$COLLECTION_VEHICLES/$docId"
            val batch = db.batch()
            batch.delete(db.collection(COLLECTION_VEHICLES).document(docId))
            batch.delete(db.collection(COLLECTION_VEHICLE_DIRECTORY).document(docId))
            batch.commit().await()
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
        val db = firestore ?: return@withContext Result.failure(IllegalStateException("Cloud Database unavailable"))
        if (records.isEmpty()) return@withContext Result.success(0)
        if (!checkCurrentConnectivity()) {
            _isNetworkOnline.value = false
            _syncStatus.value = CloudSyncStatus.LocalOnly("Offline (Cached Data)")
            return@withContext Result.failure(
                IllegalStateException("Device is offline. Connect to the internet to upload records to Cloud Database.")
            )
        }

        try {
            val uid = requireUid()
            _syncStatus.value = CloudSyncStatus.Syncing
            var uploaded = 0
            for (chunk in records.chunked(200)) {
                val batch = db.batch()
                val committedPairs = mutableListOf<Pair<VehicleRecord, String>>()
                for (rec in chunk) {
                    val docId = resolveVehicleDocId(rec)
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
                    committedPairs.add(rec to docId)
                }
                batch.commit().await()
                // Persist resolved cloudDocId into Admin's local Room immediately
                vehicleSyncMutex.withLock {
                    for ((rec, docId) in committedPairs) {
                        if (rec.id > 0L && rec.cloudDocId != docId) {
                            vehicleDao.updateRecord(rec.copy(cloudDocId = docId))
                        }
                    }
                }
                uploaded += chunk.size
            }
            hasVerifiedDirectoryParity = true
            updateSyncStatusFromSnapshot(vehicleDao.getRecordCount(), isFromCache = false)
            Result.success(uploaded)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, COLLECTION_VEHICLES)
            val codeLabel = (e as? FirebaseFirestoreException)?.code?.name
            _syncStatus.value = CloudSyncStatus.Error(
                if (!codeLabel.isNullOrBlank()) "Batch upload ($codeLabel)" else "Cloud batch upload failed"
            )
            Result.failure(e)
        }
    }

    suspend fun replaceAllCloudRecords(records: List<VehicleRecord>): Result<Int> = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext Result.failure(IllegalStateException("Cloud Database unavailable"))
        if (!checkCurrentConnectivity()) {
            return@withContext Result.failure(
                IllegalStateException("Device is offline. Connect to the internet to replace Cloud Database records.")
            )
        }
        try {
            requireUid()
            _syncStatus.value = CloudSyncStatus.Syncing
            val existingVehDocs = db.collection(COLLECTION_VEHICLES).get(Source.SERVER).await().documents
            val existingDirDocs = db.collection(COLLECTION_VEHICLE_DIRECTORY).get(Source.SERVER).await().documents
            val newIds = records.map { resolveVehicleDocId(it) }.toSet()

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

    /* -------------------------------------------------------------------------- */
    /* ADMIN WRITE OPERATIONS — BUS ROUTES, HELP DESK, TEAM MEMBERS               */
    /* -------------------------------------------------------------------------- */

    suspend fun uploadBusRoute(route: BusRouteRecord): Result<String> = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext Result.failure(IllegalStateException("Cloud Database unavailable"))
        val docId = sanitizeDocId(route.id, "route")
        val docPath = "$COLLECTION_BUS_ROUTES/$docId"
        try {
            val uid = requireUid()
            val normalizedRoute = route.copy(id = docId)
            val ref = db.collection(COLLECTION_BUS_ROUTES).document(docId)
            val exists = ref.get().await().exists()
            if (exists) {
                ref.update(toBusRoutePayloadMap(normalizedRoute, uid, isCreate = false)).await()
            } else {
                ref.set(toBusRoutePayloadMap(normalizedRoute, uid, isCreate = true)).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteBusRoute(routeId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext Result.failure(IllegalStateException("Cloud Database unavailable"))
        val docId = sanitizeDocId(routeId, "route")
        val docPath = "$COLLECTION_BUS_ROUTES/$docId"
        try {
            requireUid()
            db.collection(COLLECTION_BUS_ROUTES).document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun replaceAllBusRoutes(routes: List<BusRouteRecord>): Result<Int> = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext Result.failure(IllegalStateException("Cloud Database unavailable"))
        try {
            val uid = requireUid()
            val existingDocs = db.collection(COLLECTION_BUS_ROUTES).get().await().documents
            val newIds = routes.map { sanitizeDocId(it.id, "route") }.toSet()
            val obsoleteRefs = existingDocs.filter { it.id !in newIds }.map { it.reference }
            for (chunk in obsoleteRefs.chunked(400)) {
                val delBatch = db.batch()
                chunk.forEach { delBatch.delete(it) }
                delBatch.commit().await()
            }

            val existingIds = existingDocs.map { it.id }.toSet()
            for (chunk in routes.chunked(250)) {
                val batch = db.batch()
                for (route in chunk) {
                    val docId = sanitizeDocId(route.id, "route")
                    val normalizedRoute = route.copy(id = docId)
                    val ref = db.collection(COLLECTION_BUS_ROUTES).document(docId)
                    if (docId in existingIds) {
                        batch.update(ref, toBusRoutePayloadMap(normalizedRoute, uid, isCreate = false))
                    } else {
                        batch.set(ref, toBusRoutePayloadMap(normalizedRoute, uid, isCreate = true))
                    }
                }
                batch.commit().await()
            }
            Result.success(routes.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, COLLECTION_BUS_ROUTES)
            Result.failure(e)
        }
    }

    suspend fun uploadHelpDeskContact(contact: TransportHelpDeskContact): Result<String> = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext Result.failure(IllegalStateException("Cloud Database unavailable"))
        val docId = resolveHelpDeskDocId(contact)
        val docPath = "$COLLECTION_HELP_DESK/$docId"
        try {
            val uid = requireUid()
            val ref = db.collection(COLLECTION_HELP_DESK).document(docId)
            val exists = ref.get().await().exists()
            if (exists) {
                ref.update(toHelpDeskPayloadMap(contact, uid, isCreate = false)).await()
            } else {
                ref.set(toHelpDeskPayloadMap(contact, uid, isCreate = true)).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteHelpDeskContact(contact: TransportHelpDeskContact): Result<Unit> = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext Result.failure(IllegalStateException("Cloud Database unavailable"))
        val docId = contact.cloudDocId.takeIf { it.isNotBlank() && VALID_ID_REGEX.matches(it) }
            ?: return@withContext Result.success(Unit)
        val docPath = "$COLLECTION_HELP_DESK/$docId"
        try {
            requireUid()
            db.collection(COLLECTION_HELP_DESK).document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun replaceAllHelpDeskContacts(contacts: List<TransportHelpDeskContact>): Result<List<TransportHelpDeskContact>> =
        withContext(Dispatchers.IO) {
            val db = firestore ?: return@withContext Result.failure(IllegalStateException("Cloud Database unavailable"))
            try {
                val uid = requireUid()
                val prepared = contacts.mapIndexed { idx, c ->
                    val docId = c.cloudDocId.ifBlank { "hd_default_${idx + 1}" }
                    c.copy(cloudDocId = docId)
                }
                val newIds = prepared.map { it.cloudDocId }.toSet()
                val existingDocs = db.collection(COLLECTION_HELP_DESK).get().await().documents
                val obsoleteRefs = existingDocs.filter { it.id !in newIds }.map { it.reference }
                for (chunk in obsoleteRefs.chunked(400)) {
                    val delBatch = db.batch()
                    chunk.forEach { delBatch.delete(it) }
                    delBatch.commit().await()
                }
                val existingIds = existingDocs.map { it.id }.toSet()
                for (chunk in prepared.chunked(250)) {
                    val batch = db.batch()
                    for (c in chunk) {
                        val ref = db.collection(COLLECTION_HELP_DESK).document(c.cloudDocId)
                        if (c.cloudDocId in existingIds) {
                            batch.update(ref, toHelpDeskPayloadMap(c, uid, isCreate = false))
                        } else {
                            batch.set(ref, toHelpDeskPayloadMap(c, uid, isCreate = true))
                        }
                    }
                    batch.commit().await()
                }
                Result.success(prepared)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, COLLECTION_HELP_DESK)
                Result.failure(e)
            }
        }

    suspend fun uploadTeamMember(member: TeamMember): Result<String> = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext Result.failure(IllegalStateException("Cloud Database unavailable"))
        val docId = resolveTeamMemberDocId(member)
        val docPath = "$COLLECTION_TEAM_MEMBERS/$docId"
        try {
            val uid = requireUid()
            val ref = db.collection(COLLECTION_TEAM_MEMBERS).document(docId)
            val exists = ref.get().await().exists()
            if (exists) {
                ref.update(toTeamMemberPayloadMap(member, uid, isCreate = false)).await()
            } else {
                ref.set(toTeamMemberPayloadMap(member, uid, isCreate = true)).await()
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTeamMember(member: TeamMember): Result<Unit> = withContext(Dispatchers.IO) {
        val db = firestore ?: return@withContext Result.failure(IllegalStateException("Cloud Database unavailable"))
        val docId = member.cloudDocId.takeIf { it.isNotBlank() && VALID_ID_REGEX.matches(it) }
            ?: resolveTeamMemberDocId(member)
        val docPath = "$COLLECTION_TEAM_MEMBERS/$docId"
        try {
            requireUid()
            db.collection(COLLECTION_TEAM_MEMBERS).document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /* -------------------------------------------------------------------------- */
    /* PERMISSIONS                                                                */
    /* -------------------------------------------------------------------------- */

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
        val db = firestore ?: return@withContext Result.failure(IllegalStateException("Cloud Database unavailable"))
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

    @Synchronized
    fun stop() {
        vehicleListenerRegistration?.remove()
        vehicleListenerRegistration = null
        directoryListenerRegistration?.remove()
        directoryListenerRegistration = null
        busRouteListenerRegistration?.remove()
        busRouteListenerRegistration = null
        helpDeskListenerRegistration?.remove()
        helpDeskListenerRegistration = null
        teamMemberListenerRegistration?.remove()
        teamMemberListenerRegistration = null
        userPermissionListenerRegistration?.remove()
        userPermissionListenerRegistration = null
        allPermissionsListenerRegistration?.remove()
        allPermissionsListenerRegistration = null

        currentVehicleMode = VehicleListenerMode.NONE
        busRouteListenerActive = false
        helpDeskListenerActive = false
        teamMemberListenerActive = false

        activeUid = null
        activeIsAdmin = false
        activeResolvedDisplayName = "User"
        _currentPermissionProfile.value = null
        _permissionsLoaded.value = false
        _allUserPermissions.value = emptyList()
        _syncStatus.value = CloudSyncStatus.LocalOnly("Signed out")
    }
}
