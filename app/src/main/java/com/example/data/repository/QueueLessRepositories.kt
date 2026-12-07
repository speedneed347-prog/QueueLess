package com.example.data.repository

import com.example.core.common.OperationType
import com.example.core.common.handleFirestoreError
import com.example.core.database.CachedBookingDao
import com.example.core.database.CachedBookingEntity
import com.example.core.database.CachedBusinessDao
import com.example.core.database.CachedBusinessEntity
import com.example.domain.model.AbuseReport
import com.example.domain.model.AuditLog
import com.example.domain.model.Booking
import com.example.domain.model.Business
import com.example.domain.model.BusinessCategory
import com.example.domain.model.BusinessMembership
import com.example.domain.model.CounterItem
import com.example.domain.model.CounterStatus
import com.example.domain.model.FavoriteBusiness
import com.example.domain.model.NotificationItem
import com.example.domain.model.PlatformSettings
import com.example.domain.model.QueueDocument
import com.example.domain.model.QueueStatus
import com.example.domain.model.SchedulingPolicy
import com.example.domain.model.ServiceItem
import com.example.domain.model.UserProfile
import com.example.domain.model.VerificationStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.tasks.await
import java.util.UUID

private const val BOOTSTRAPPED_ADMIN_EMAIL = "manojitmi72@gmail.com"

private fun unwrapFirestoreFailure(
    error: Throwable,
    op: OperationType,
    path: String,
    expectedUid: String,
    auth: FirebaseAuth
): Throwable {
    val firestoreError = generateSequence(error) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()
    if (firestoreError == null && error is CancellationException) {
        throw error
    }
    val toLog = firestoreError ?: (error as? Exception)
    if (toLog != null && auth.currentUser?.uid == expectedUid) {
        handleFirestoreError(toLog, op, path)
    }
    return firestoreError ?: error
}

class UserRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: error("User must be signed in with Google before accessing Firestore.")

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "User ID cannot be blank" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    throw unwrapFirestoreFailure(error, OperationType.GET, path, userId, auth)
                }
        )
    }

    suspend fun ensureUserProfile(user: FirebaseUser, preferredLanguage: String): Result<Unit> {
        val path = "users/${user.uid}"
        return try {
            val uid = requireUid()
            check(uid == user.uid) { "Authenticated user mismatch" }
            val docRef = db.collection("users").document(uid)
            val snapshot = docRef.get().await()
            if (!snapshot.exists()) {
                val safeName = (user.displayName?.takeIf { it.isNotBlank() } ?: "QueueLess User").take(80)
                val payload = mapOf<String, Any?>(
                    "uid" to uid,
                    "displayName" to safeName,
                    "email" to user.email?.take(160),
                    "photoUrl" to user.photoUrl?.toString()?.take(500),
                    "preferredLanguage" to if (preferredLanguage == "bn") "bn" else "en",
                    "primaryRole" to "CUSTOMER",
                    "notificationsEnabled" to true,
                    "privacyConsentAccepted" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(
        displayName: String,
        phone: String?,
        preferredLanguage: String,
        notificationsEnabled: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val path = "users/$uid"
        return try {
            val trimmedName = displayName.trim()
            require(trimmedName.length in 1..80) { "Display name must be between 1 and 80 characters." }
            val cleanPhone = phone?.trim()?.takeIf { it.isNotEmpty() }
            if (cleanPhone != null) {
                require(cleanPhone.length <= 30) { "Phone number is too long." }
            }
            val updates = mutableMapOf<String, Any>(
                "displayName" to trimmedName,
                "preferredLanguage" to if (preferredLanguage == "bn") "bn" else "en",
                "notificationsEnabled" to notificationsEnabled,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanPhone != null) {
                updates["phone"] = cleanPhone
            }
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun checkIsSuperAdmin(user: FirebaseUser): Boolean {
        if (user.isEmailVerified && user.email.equals(BOOTSTRAPPED_ADMIN_EMAIL, ignoreCase = true)) {
            return true
        }
        return try {
            val doc = db.collection("admins").document(user.uid).get().await()
            doc.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun deleteUserProfileDoc(userId: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUid()
            check(uid == userId) { "Refusing cross-user deletion." }
            db.collection("users").document(uid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeFavorites(userId: String): Flow<List<FavoriteBusiness>> = flow {
        val path = "users/$userId/favorites"
        emitAll(
            db.collection("users").document(userId).collection("favorites")
                .snapshots()
                .map { snap -> snap.toObjects(FavoriteBusiness::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    throw unwrapFirestoreFailure(error, OperationType.LIST, path, userId, auth)
                }
        )
    }

    suspend fun toggleFavorite(business: Business, currentlyFavorite: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val path = "users/$uid/favorites/${business.id}"
        return try {
            require(business.id.isNotBlank()) { "Invalid business ID." }
            val ref = db.collection("users").document(uid).collection("favorites").document(business.id)
            if (currentlyFavorite) {
                ref.delete().await()
            } else {
                val payload = mapOf(
                    "businessId" to business.id,
                    "businessName" to business.name.take(120),
                    "category" to business.category,
                    "city" to business.city.take(80),
                    "createdAt" to FieldValue.serverTimestamp()
                )
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}

class BusinessRepository(
    private val db: FirebaseFirestore,
    private val cachedBusinessDao: CachedBusinessDao,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: error("User must be signed in with Google before accessing Firestore.")

    fun observeVerifiedBusinesses(userId: String): Flow<List<Business>> = flow {
        val path = "businesses"
        emitAll(
            db.collection("businesses")
                .whereEqualTo("verificationStatus", VerificationStatus.VERIFIED.name)
                .whereEqualTo("suspended", false)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                }
                .onEach { list ->
                    val now = System.currentTimeMillis()
                    cachedBusinessDao.upsertAll(
                        list.map {
                            CachedBusinessEntity(
                                id = it.id,
                                ownerId = it.ownerId,
                                name = it.name,
                                category = it.category,
                                description = it.description,
                                address = it.address,
                                city = it.city,
                                latitude = it.latitude,
                                longitude = it.longitude,
                                googleMapsUrl = it.googleMapsUrl,
                                openingHoursSummary = it.openingHoursSummary,
                                schedulingPolicy = it.schedulingPolicy,
                                verificationStatus = it.verificationStatus,
                                acceptingTokens = it.acceptingTokens,
                                temporarilyClosed = it.isTemporarilyClosedNow(),
                                enabledFeaturesCsv = it.enabledFeatures?.joinToString(","),
                                cachedAtMillis = now
                            )
                        }
                    )
                }
                .catch { error ->
                    throw unwrapFirestoreFailure(error, OperationType.LIST, path, userId, auth)
                }
        )
    }

    fun observeCachedBusinesses(): Flow<List<Business>> =
        cachedBusinessDao.observeBusinesses().map { entities ->
            entities.map {
                Business(
                    id = it.id,
                    ownerId = it.ownerId,
                    name = it.name,
                    category = it.category,
                    description = it.description,
                    address = it.address,
                    city = it.city,
                    latitude = it.latitude,
                    longitude = it.longitude,
                    googleMapsUrl = it.googleMapsUrl,
                    openingHoursSummary = it.openingHoursSummary,
                    schedulingPolicy = it.schedulingPolicy,
                    verificationStatus = it.verificationStatus,
                    suspended = false,
                    acceptingTokens = it.acceptingTokens,
                    temporarilyClosed = it.temporarilyClosed,
                    enabledFeatures = it.enabledFeaturesCsv?.split(",")?.filter { f -> f.isNotBlank() }
                )
            }
        }

    fun observeOwnedBusinesses(userId: String): Flow<List<Business>> = flow {
        val path = "businesses"
        emitAll(
            db.collection("businesses")
                .whereEqualTo("ownerId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    throw unwrapFirestoreFailure(error, OperationType.LIST, path, userId, auth)
                }
        )
    }

    fun observeUserMemberships(userId: String): Flow<List<BusinessMembership>> = flow {
        val path = "memberships"
        emitAll(
            db.collectionGroup("memberships")
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(BusinessMembership::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.active }
                }
                .catch { error ->
                    throw unwrapFirestoreFailure(error, OperationType.LIST, path, userId, auth)
                }
        )
    }

    suspend fun registerBusiness(
        name: String,
        category: BusinessCategory,
        description: String?,
        address: String,
        city: String,
        latitude: Double? = null,
        longitude: Double? = null,
        googleMapsUrl: String? = null,
        contactPhone: String?,
        timezone: String,
        openingHoursSummary: String,
        schedulingPolicy: SchedulingPolicy,
        maxActiveTokensPerCustomer: Int,
        noShowGraceMinutes: Int
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val businessId = "biz_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "businesses/$businessId"
        return try {
            val cleanName = name.trim()
            val cleanAddress = address.trim()
            val cleanCity = city.trim()
            val cleanHours = openingHoursSummary.trim()
            require(cleanName.length in 2..120) { "Business name must be 2 to 120 characters." }
            require(cleanAddress.length in 3..240) { "Address must be 3 to 240 characters." }
            require(cleanCity.length in 2..80) { "City must be 2 to 80 characters." }
            require(cleanHours.length in 3..160) { "Opening hours must be 3 to 160 characters." }
            require(maxActiveTokensPerCustomer in 1..10) { "Max active tokens must be 1 to 10." }
            require(noShowGraceMinutes in 1..60) { "No-show grace period must be 1 to 60 minutes." }
            if (latitude != null) require(latitude in -90.0..90.0) { "Invalid latitude." }
            if (longitude != null) require(longitude in -180.0..180.0) { "Invalid longitude." }

            val payload = mapOf<String, Any?>(
                "ownerId" to uid,
                "name" to cleanName,
                "category" to category.name,
                "description" to description?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "address" to cleanAddress,
                "city" to cleanCity,
                "latitude" to latitude,
                "longitude" to longitude,
                "googleMapsUrl" to googleMapsUrl?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "contactPhone" to contactPhone?.trim()?.takeIf { it.isNotEmpty() }?.take(30),
                "timezone" to timezone.trim().ifBlank { "Asia/Dhaka" }.take(64),
                "openingHoursSummary" to cleanHours,
                "schedulingPolicy" to schedulingPolicy.name,
                "verificationStatus" to VerificationStatus.PENDING_VERIFICATION.name,
                "suspended" to false,
                "acceptingTokens" to true,
                "maxActiveTokensPerCustomer" to maxActiveTokensPerCustomer.toLong(),
                "noShowGraceMinutes" to noShowGraceMinutes.toLong(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            db.collection("businesses").document(businessId).set(payload).await()

            // Register verified BUSINESS_OWNER membership immediately after creating the business
            val user = auth.currentUser
            val membershipPayload = mapOf<String, Any?>(
                "businessId" to businessId,
                "businessName" to cleanName,
                "businessOwnerId" to uid,
                "userId" to uid,
                "userEmail" to user?.email?.take(160),
                "userDisplayName" to user?.displayName?.take(80),
                "role" to "BUSINESS_OWNER",
                "canPauseQueue" to true,
                "canTransferToken" to true,
                "canAddWalkIn" to true,
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("businesses").document(businessId)
                .collection("memberships").document(uid)
                .set(membershipPayload).await()

            Result.success(businessId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBusinessLocation(
        businessId: String,
        latitude: Double,
        longitude: Double,
        googleMapsUrl: String?
    ): Result<Unit> {
        val path = "businesses/$businessId"
        return try {
            requireUid()
            require(latitude in -90.0..90.0) { "Latitude must be between -90 and 90." }
            require(longitude in -180.0..180.0) { "Longitude must be between -180 and 180." }
            val updates = mutableMapOf<String, Any>(
                "latitude" to latitude,
                "longitude" to longitude,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val cleanUrl = googleMapsUrl?.trim()?.takeIf { it.isNotEmpty() }?.take(500)
            if (cleanUrl != null) {
                updates["googleMapsUrl"] = cleanUrl
            }
            db.collection("businesses").document(businessId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeActiveServicesForCustomer(businessId: String, userId: String): Flow<List<ServiceItem>> = flow {
        val path = "businesses/$businessId/services"
        emitAll(
            db.collection("businesses").document(businessId).collection("services")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snap -> snap.toObjects(ServiceItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    throw unwrapFirestoreFailure(error, OperationType.LIST, path, userId, auth)
                }
        )
    }

    fun observeOwnerServices(businessId: String, ownerId: String): Flow<List<ServiceItem>> = flow {
        val path = "businesses/$businessId/services"
        emitAll(
            db.collection("businesses").document(businessId).collection("services")
                .whereEqualTo("ownerId", ownerId)
                .snapshots()
                .map { snap -> snap.toObjects(ServiceItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    throw unwrapFirestoreFailure(error, OperationType.LIST, path, ownerId, auth)
                }
        )
    }

    suspend fun createService(
        businessId: String,
        name: String,
        description: String?,
        tokenPrefix: String,
        estimatedDurationMinutes: Int,
        maxDailyTokens: Int
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val serviceId = "svc_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val path = "businesses/$businessId/services/$serviceId"
        return try {
            val cleanName = name.trim()
            val cleanPrefix = tokenPrefix.trim().uppercase()
            require(cleanName.length in 2..100) { "Service name must be 2 to 100 characters." }
            require(cleanPrefix.matches(Regex("^[A-Z0-9]{1,4}$"))) { "Prefix must be 1 to 4 uppercase letters or digits." }
            require(estimatedDurationMinutes in 1..240) { "Duration must be 1 to 240 minutes." }
            require(maxDailyTokens in 1..2000) { "Max daily tokens must be 1 to 2000." }

            val payload = mapOf<String, Any?>(
                "businessId" to businessId,
                "ownerId" to uid,
                "name" to cleanName,
                "description" to description?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
                "tokenPrefix" to cleanPrefix,
                "estimatedDurationMinutes" to estimatedDurationMinutes.toLong(),
                "maxDailyTokens" to maxDailyTokens.toLong(),
                "active" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("businesses").document(businessId)
                .collection("services").document(serviceId)
                .set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeOwnerCounters(businessId: String, ownerId: String): Flow<List<CounterItem>> = flow {
        val path = "businesses/$businessId/counters"
        emitAll(
            db.collection("businesses").document(businessId).collection("counters")
                .whereEqualTo("ownerId", ownerId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(CounterItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.counterNumber }
                }
                .catch { error ->
                    throw unwrapFirestoreFailure(error, OperationType.LIST, path, ownerId, auth)
                }
        )
    }

    suspend fun createCounter(
        businessId: String,
        name: String,
        counterNumber: Int,
        serviceIds: List<String>
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val counterId = "ctr_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val path = "businesses/$businessId/counters/$counterId"
        return try {
            val cleanName = name.trim()
            require(cleanName.length in 1..60) { "Counter name must be 1 to 60 characters." }
            require(counterNumber in 1..500) { "Counter number must be 1 to 500." }
            val payload = mapOf(
                "businessId" to businessId,
                "ownerId" to uid,
                "name" to cleanName,
                "counterNumber" to counterNumber.toLong(),
                "serviceIds" to serviceIds.take(30),
                "status" to CounterStatus.AVAILABLE.name,
                "publicVisible" to true,
                "servedTodayCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("businesses").document(businessId)
                .collection("counters").document(counterId)
                .set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    fun observeBusinessQueuesForOwner(businessId: String, ownerId: String): Flow<List<QueueDocument>> = flow {
        val path = "queues"
        emitAll(
            db.collection("queues")
                .whereEqualTo("ownerId", ownerId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(QueueDocument::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.businessId == businessId }
                }
                .catch { error ->
                    throw unwrapFirestoreFailure(error, OperationType.LIST, path, ownerId, auth)
                }
        )
    }

    suspend fun createDailyQueue(
        business: Business,
        service: ServiceItem,
        dateKey: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val queueId = "${business.id}_${service.id}_$dateKey"
        val path = "queues/$queueId"
        return try {
            require(dateKey.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) { "Invalid date key format." }
            val payload = mapOf(
                "businessId" to business.id,
                "ownerId" to uid,
                "serviceId" to service.id,
                "serviceName" to service.name.take(100),
                "dateKey" to dateKey,
                "timezone" to business.timezone.take(64),
                "tokenPrefix" to service.tokenPrefix.take(4),
                "status" to QueueStatus.OPEN.name,
                "publicVisible" to true,
                "currentSequence" to 0L,
                "currentServingNumber" to 0L,
                "waitingCount" to 0L,
                "servedCount" to 0L,
                "cancelledCount" to 0L,
                "noShowCount" to 0L,
                "rollingAvgServiceSeconds" to 0L,
                "completedSamplesCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("queues").document(queueId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateQueueStatus(queueId: String, status: QueueStatus): Result<Unit> {
        val path = "queues/$queueId"
        return try {
            requireUid()
            db.collection("queues").document(queueId).update(
                mapOf(
                    "status" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun inviteStaff(
        business: Business,
        inviteeEmail: String,
        canPauseQueue: Boolean,
        canTransferToken: Boolean,
        canAddWalkIn: Boolean
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val invitationId = "inv_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "staffInvitations/$invitationId"
        return try {
            val cleanEmail = inviteeEmail.trim().lowercase()
            require(cleanEmail.contains("@") && cleanEmail.length in 5..160) {
                "Enter a valid staff email address."
            }
            val payload = mapOf(
                "businessId" to business.id,
                "businessName" to business.name.take(120),
                "invitedByUid" to uid,
                "inviteeEmail" to cleanEmail,
                "canPauseQueue" to canPauseQueue,
                "canTransferToken" to canTransferToken,
                "canAddWalkIn" to canAddWalkIn,
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("staffInvitations").document(invitationId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}

class BookingRepository(
    private val db: FirebaseFirestore,
    private val cachedBookingDao: CachedBookingDao,
    private val auth: FirebaseAuth = Firebase.auth
) {
    fun observeCustomerBookings(userId: String): Flow<List<Booking>> = flow {
        val path = "bookings"
        emitAll(
            db.collection("bookings")
                .whereEqualTo("customerId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Booking::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .onEach { list ->
                    val now = System.currentTimeMillis()
                    cachedBookingDao.upsertAll(
                        list.map {
                            CachedBookingEntity(
                                id = it.id,
                                customerId = it.customerId,
                                businessId = it.businessId,
                                businessName = it.businessName,
                                serviceName = it.serviceName,
                                displayToken = it.displayToken,
                                sequenceNumber = it.sequenceNumber,
                                status = it.status,
                                qrTokenReference = it.qrTokenReference,
                                dateKey = it.dateKey,
                                cachedAtMillis = now
                            )
                        }
                    )
                }
                .catch { error ->
                    throw unwrapFirestoreFailure(error, OperationType.LIST, path, userId, auth)
                }
        )
    }

    fun observeCachedBookings(userId: String): Flow<List<Booking>> =
        cachedBookingDao.observeBookingsForUser(userId).map { list ->
            list.map {
                Booking(
                    id = it.id,
                    customerId = it.customerId,
                    businessId = it.businessId,
                    businessName = it.businessName,
                    serviceName = it.serviceName,
                    displayToken = it.displayToken,
                    sequenceNumber = it.sequenceNumber,
                    status = it.status,
                    qrTokenReference = it.qrTokenReference,
                    dateKey = it.dateKey
                )
            }
        }
}

class NotificationRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    fun observeNotifications(userId: String): Flow<List<NotificationItem>> = flow {
        val path = "notifications"
        emitAll(
            db.collection("notifications")
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(NotificationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    throw unwrapFirestoreFailure(error, OperationType.LIST, path, userId, auth)
                }
        )
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val path = "notifications/$notificationId"
        return try {
            require(auth.currentUser != null) { "Not signed in." }
            db.collection("notifications").document(notificationId).update(
                mapOf(
                    "read" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}

class AdminRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    fun observeAllBusinesses(adminUid: String): Flow<List<Business>> = flow {
        val path = "businesses"
        emitAll(
            db.collection("businesses")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Business::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    throw unwrapFirestoreFailure(error, OperationType.LIST, path, adminUid, auth)
                }
        )
    }

    fun observeAbuseReports(adminUid: String): Flow<List<AbuseReport>> = flow {
        val path = "reports"
        emitAll(
            db.collection("reports")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AbuseReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    throw unwrapFirestoreFailure(error, OperationType.LIST, path, adminUid, auth)
                }
        )
    }

    fun observeAuditLogs(adminUid: String): Flow<List<AuditLog>> = flow {
        val path = "auditLogs"
        emitAll(
            db.collection("auditLogs")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    throw unwrapFirestoreFailure(error, OperationType.LIST, path, adminUid, auth)
                }
        )
    }

    suspend fun moderateBusiness(
        business: Business,
        newStatus: VerificationStatus,
        suspended: Boolean,
        notes: String?
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in."))
        val path = "businesses/${business.id}"
        return try {
            val updates = mutableMapOf<String, Any>(
                "verificationStatus" to newStatus.name,
                "suspended" to suspended,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }?.take(400)
            if (cleanNotes != null) {
                updates["verificationNotes"] = cleanNotes
            }
            db.collection("businesses").document(business.id).update(updates).await()

            val auditId = "aud_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val action = when {
                suspended -> "SUSPEND_BUSINESS"
                newStatus == VerificationStatus.VERIFIED -> "APPROVE_BUSINESS"
                newStatus == VerificationStatus.REJECTED -> "REJECT_BUSINESS"
                else -> "UPDATE_BUSINESS_MODERATION"
            }
            val auditPayload = mapOf<String, Any?>(
                "actorId" to user.uid,
                "actorEmail" to user.email?.take(160),
                "action" to action,
                "targetType" to "BUSINESS",
                "targetId" to business.id,
                "summary" to "$action: ${business.name}".take(400),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("auditLogs").document(auditId).set(auditPayload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitAbuseReport(
        targetType: String,
        targetId: String,
        reason: String,
        details: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val reportId = "rep_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "reports/$reportId"
        return try {
            val cleanReason = reason.trim()
            require(cleanReason.length in 3..120) { "Reason must be 3 to 120 characters." }
            val payload = mapOf<String, Any?>(
                "reporterId" to uid,
                "targetType" to targetType,
                "targetId" to targetId.take(128),
                "reason" to cleanReason,
                "details" to details?.trim()?.takeIf { it.isNotEmpty() }?.take(600),
                "status" to "OPEN",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("reports").document(reportId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun resolveReport(report: AbuseReport, newStatus: String, resolutionNotes: String): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in."))
        val path = "reports/${report.id}"
        return try {
            db.collection("reports").document(report.id).update(
                mapOf(
                    "status" to newStatus,
                    "resolutionNotes" to resolutionNotes.trim().take(400),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            val auditId = "aud_${UUID.randomUUID().toString().replace("-", "").take(16)}"
            val auditPayload = mapOf<String, Any?>(
                "actorId" to user.uid,
                "actorEmail" to user.email?.take(160),
                "action" to "RESOLVE_REPORT",
                "targetType" to "REPORT",
                "targetId" to report.id,
                "summary" to "Marked report ${report.id} as $newStatus".take(400),
                "createdAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("auditLogs").document(auditId).set(auditPayload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun savePlatformSettings(settings: PlatformSettings): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in."))
        val path = "platformSettings/global"
        return try {
            val payload = mapOf<String, Any?>(
                "maintenanceMode" to settings.maintenanceMode,
                "defaultNoShowGraceMinutes" to settings.defaultNoShowGraceMinutes.coerceIn(1L, 60L),
                "maxActiveBookingsPerUser" to settings.maxActiveBookingsPerUser.coerceIn(1L, 10L),
                "privacyPolicyUrl" to settings.privacyPolicyUrl.trim().take(300),
                "supportEmail" to settings.supportEmail?.trim()?.takeIf { it.isNotEmpty() }?.take(160),
                "updatedBy" to user.uid,
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("platformSettings").document("global").set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
