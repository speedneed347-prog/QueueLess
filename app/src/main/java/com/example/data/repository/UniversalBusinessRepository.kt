package com.example.data.repository

import com.example.core.common.OperationType
import com.example.core.common.handleFirestoreError
import com.example.domain.engine.BusinessCategoryBlueprints
import com.example.domain.engine.SlotAvailabilityEngine
import com.example.domain.model.Business
import com.example.domain.model.BusinessCategory
import com.example.domain.model.BusinessFeature
import com.example.domain.model.BusinessReview
import com.example.domain.model.DeliveryMode
import com.example.domain.model.PaymentStatus
import com.example.domain.model.SchedulingPolicy
import com.example.domain.model.ServiceItem
import com.example.domain.model.SlotBooking
import com.example.domain.model.SlotBookingStatus
import com.example.domain.model.SlotBookingType
import com.example.domain.model.SlotLock
import com.example.domain.model.StaffProfile
import com.example.domain.model.VerificationStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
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
import kotlinx.coroutines.tasks.await
import java.util.UUID

data class DraftCatalogEntry(
    val name: String,
    val description: String = "",
    val price: Double = 0.0,
    val offerPrice: Double? = null,
    val durationMinutes: Int = 30,
    val stockQuantity: Int? = null,
    val capacity: Int? = null,
    val unitLabel: String = "",
    val categoryTag: String = "",
    val imageBase64: String? = null
)

data class DraftStaffEntry(
    val name: String,
    val roleTitle: String,
    val specialty: String = "",
    val phone: String = "",
    val shiftStart: String = "09:00",
    val shiftEnd: String = "19:00"
)

class UniversalBusinessRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUid(): String =
        auth.currentUser?.uid ?: error("User must be signed in with Google before accessing Firestore.")

    private fun handleFlowError(error: Throwable, op: OperationType, path: String, expectedUid: String): Throwable {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val toLog = firestoreError ?: (error as? Exception)
        if (toLog != null && auth.currentUser?.uid == expectedUid) {
            handleFirestoreError(toLog, op, path)
        }
        return firestoreError ?: error
    }

    // =========================================================================
    // 1. SMART 8-STEP REGISTRATION PUBLISH
    // =========================================================================
    suspend fun publishOnboardingBusiness(
        name: String,
        category: BusinessCategory,
        description: String?,
        address: String,
        city: String,
        latitude: Double?,
        longitude: Double?,
        googleMapsUrl: String?,
        contactPhone: String?,
        timezone: String,
        workingDays: List<String>,
        openTime: String,
        closeTime: String,
        slotDurationMinutes: Int,
        capacityPerSlot: Int,
        enabledFeatures: Set<BusinessFeature>,
        customFeatures: List<String>,
        currencyCode: String,
        paymentInstructions: String?,
        coverImageBase64: String? = null,
        galleryImagesBase64: List<String> = emptyList(),
        initialItems: List<DraftCatalogEntry>,
        initialStaff: List<DraftStaffEntry>
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val businessId = "biz_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val path = "businesses/$businessId"
        return try {
            val cleanName = name.trim()
            val cleanAddress = address.trim()
            val cleanCity = city.trim()
            val cleanOpen = openTime.trim().ifBlank { "09:00" }
            val cleanClose = closeTime.trim().ifBlank { "20:00" }
            val safeDays = workingDays.take(7).ifEmpty { listOf("MON", "TUE", "WED", "THU", "FRI", "SAT") }
            val hoursSummary = "${safeDays.joinToString(",")} • $cleanOpen - $cleanClose".take(160)

            require(cleanName.length in 2..120) { "Business name must be 2 to 120 characters." }
            require(cleanAddress.length in 3..240) { "Address must be 3 to 240 characters." }
            require(cleanCity.length in 2..80) { "City must be 2 to 80 characters." }
            if (latitude != null) require(latitude in -90.0..90.0) { "Invalid latitude." }
            if (longitude != null) require(longitude in -180.0..180.0) { "Invalid longitude." }

            val featureNames = enabledFeatures.map { it.name }.take(20)
            val cleanCustom = customFeatures.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(20)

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
                "timezone" to timezone.trim().ifBlank { "Asia/Kolkata" }.take(64),
                "openingHoursSummary" to hoursSummary,
                "workingDays" to safeDays,
                "openTime" to cleanOpen,
                "closeTime" to cleanClose,
                "slotDurationMinutes" to slotDurationMinutes.coerceIn(5, 240).toLong(),
                "capacityPerSlot" to capacityPerSlot.coerceIn(1, 500).toLong(),
                "temporarilyClosed" to false,
                "holidays" to emptyList<String>(),
                "enabledFeatures" to featureNames,
                "customFeatures" to cleanCustom,
                "currencyCode" to currencyCode.trim().ifBlank { "INR" }.take(8),
                "paymentInstructions" to paymentInstructions?.trim()?.takeIf { it.isNotEmpty() }?.take(240),
                "coverImageBase64" to coverImageBase64?.takeIf { it.isNotBlank() && it.length <= 180_000 },
                "galleryImagesBase64" to galleryImagesBase64
                    .filter { it.isNotBlank() && it.length <= 160_000 }
                    .take(3)
                    .takeIf { it.isNotEmpty() },
                "schedulingPolicy" to SchedulingPolicy.SHARED_QUEUE.name,
                "verificationStatus" to VerificationStatus.PENDING_VERIFICATION.name,
                "suspended" to false,
                "acceptingTokens" to enabledFeatures.contains(BusinessFeature.QUEUE),
                "maxActiveTokensPerCustomer" to 2L,
                "noShowGraceMinutes" to 10L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            db.collection("businesses").document(businessId).set(payload).await()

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

            val blueprint = BusinessCategoryBlueprints.forCategory(category)
            initialItems.take(20).forEachIndexed { idx, entry ->
                if (entry.name.trim().length >= 2) {
                    val prefix = ('A' + (idx % 26)).toString()
                    createCatalogItem(
                        businessId = businessId,
                        name = entry.name,
                        description = entry.description.takeIf { it.isNotBlank() },
                        tokenPrefix = prefix,
                        estimatedDurationMinutes = entry.durationMinutes.coerceIn(5, 1440),
                        maxDailyTokens = 200,
                        itemType = blueprint.itemTypeCode,
                        price = entry.price.coerceAtLeast(0.0),
                        offerPrice = entry.offerPrice?.takeIf { it >= 0.0 },
                        available = true,
                        stockQuantity = entry.stockQuantity,
                        capacity = entry.capacity,
                        unitLabel = entry.unitLabel.ifBlank { blueprint.unitHint },
                        assignedStaffName = null,
                        categoryTag = entry.categoryTag.takeIf { it.isNotBlank() },
                        imageBase64 = entry.imageBase64
                    )
                }
            }

            initialStaff.take(20).forEach { staff ->
                if (staff.name.trim().length >= 2) {
                    createStaffProfile(
                        businessId = businessId,
                        name = staff.name,
                        roleTitle = staff.roleTitle.ifBlank { blueprint.staffRoleDefault },
                        specialty = staff.specialty.takeIf { it.isNotBlank() },
                        phone = staff.phone.takeIf { it.isNotBlank() },
                        email = null,
                        available = true,
                        workingDays = safeDays,
                        shiftStart = staff.shiftStart,
                        shiftEnd = staff.shiftEnd
                    )
                }
            }

            Result.success(businessId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // =========================================================================
    // 2. BUSINESS PROFILE, SCHEDULE, HOLIDAYS & FEATURE CONTROLS
    // =========================================================================
    suspend fun updateBusinessProfile(
        businessId: String,
        name: String,
        category: BusinessCategory,
        description: String?,
        address: String,
        city: String,
        contactPhone: String?,
        timezone: String,
        currencyCode: String,
        paymentInstructions: String?
    ): Result<Unit> {
        val path = "businesses/$businessId"
        return try {
            requireUid()
            val cleanName = name.trim()
            val cleanAddress = address.trim()
            val cleanCity = city.trim()
            require(cleanName.length in 2..120) { "Business name must be 2 to 120 characters." }
            require(cleanAddress.length in 3..240) { "Address must be 3 to 240 characters." }
            require(cleanCity.length in 2..80) { "City must be 2 to 80 characters." }

            val updates = mutableMapOf<String, Any?>(
                "name" to cleanName,
                "category" to category.name,
                "description" to description?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "address" to cleanAddress,
                "city" to cleanCity,
                "contactPhone" to contactPhone?.trim()?.takeIf { it.isNotEmpty() }?.take(30),
                "timezone" to timezone.trim().ifBlank { "Asia/Kolkata" }.take(64),
                "currencyCode" to currencyCode.trim().ifBlank { "INR" }.take(8),
                "paymentInstructions" to paymentInstructions?.trim()?.takeIf { it.isNotEmpty() }?.take(240),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("businesses").document(businessId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBusinessPhotos(
        businessId: String,
        coverImageBase64: String?,
        galleryImagesBase64: List<String>
    ): Result<Unit> {
        val path = "businesses/$businessId"
        return try {
            requireUid()
            val cleanCover = coverImageBase64?.takeIf { it.isNotBlank() }
            if (cleanCover != null) {
                require(cleanCover.length <= 180_000) { "Cover photo is too large for Firestore." }
            }
            val cleanGallery = galleryImagesBase64
                .filter { it.isNotBlank() }
                .take(3)
            cleanGallery.forEach { img ->
                require(img.length <= 160_000) { "Gallery photo is too large for Firestore." }
            }
            val updates = mapOf<String, Any?>(
                "coverImageBase64" to cleanCover,
                "galleryImagesBase64" to cleanGallery,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("businesses").document(businessId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateBusinessSchedule(
        businessId: String,
        workingDays: List<String>,
        openTime: String,
        closeTime: String,
        slotDurationMinutes: Int,
        capacityPerSlot: Int,
        temporarilyClosed: Boolean,
        holidays: List<String>
    ): Result<Unit> {
        val path = "businesses/$businessId"
        return try {
            requireUid()
            val safeDays = workingDays.take(7)
            val cleanOpen = openTime.trim()
            val cleanClose = closeTime.trim()
            require(cleanOpen.matches(Regex("^[0-2][0-9]:[0-5][0-9]$"))) { "Open time must be HH:mm (e.g. 09:00)." }
            require(cleanClose.matches(Regex("^[0-2][0-9]:[0-5][0-9]$"))) { "Close time must be HH:mm (e.g. 20:00)." }
            val cleanHolidays = holidays
                .map { it.trim() }
                .filter { it.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")) }
                .distinct()
                .sorted()
                .take(60)
            val summary = if (safeDays.isEmpty()) {
                "$cleanOpen - $cleanClose"
            } else {
                "${safeDays.joinToString(",")} • $cleanOpen - $cleanClose".take(160)
            }
            val updates = mapOf<String, Any>(
                "workingDays" to safeDays,
                "openTime" to cleanOpen,
                "closeTime" to cleanClose,
                "openingHoursSummary" to summary,
                "slotDurationMinutes" to slotDurationMinutes.coerceIn(5, 240).toLong(),
                "capacityPerSlot" to capacityPerSlot.coerceIn(1, 500).toLong(),
                "temporarilyClosed" to temporarilyClosed,
                "holidays" to cleanHolidays,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("businesses").document(businessId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleTemporarilyClosed(businessId: String, temporarilyClosed: Boolean): Result<Unit> {
        val path = "businesses/$businessId"
        return try {
            requireUid()
            db.collection("businesses").document(businessId).update(
                mapOf(
                    "temporarilyClosed" to temporarilyClosed,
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

    suspend fun updateBusinessFeatures(
        businessId: String,
        enabledFeatures: Set<BusinessFeature>,
        customFeatures: List<String>
    ): Result<Unit> {
        val path = "businesses/$businessId"
        return try {
            requireUid()
            val cleanCustom = customFeatures.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(20)
            db.collection("businesses").document(businessId).update(
                mapOf(
                    "enabledFeatures" to enabledFeatures.map { it.name },
                    "customFeatures" to cleanCustom,
                    "acceptingTokens" to enabledFeatures.contains(BusinessFeature.QUEUE),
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

    // =========================================================================
    // 3. UNIVERSAL CATALOG (SERVICES / MENU / ROOMS / PRODUCTS / COURSES)
    // =========================================================================
    suspend fun createCatalogItem(
        businessId: String,
        name: String,
        description: String?,
        tokenPrefix: String,
        estimatedDurationMinutes: Int,
        maxDailyTokens: Int,
        itemType: String,
        price: Double?,
        offerPrice: Double?,
        available: Boolean,
        stockQuantity: Int?,
        capacity: Int?,
        unitLabel: String?,
        assignedStaffName: String?,
        categoryTag: String?,
        imageBase64: String? = null
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val serviceId = "svc_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val path = "businesses/$businessId/services/$serviceId"
        return try {
            val cleanName = name.trim()
            val cleanPrefix = tokenPrefix.trim().uppercase().ifBlank { "A" }.filter { it.isLetterOrDigit() }.take(4).ifBlank { "A" }
            require(cleanName.length in 2..100) { "Item name must be 2 to 100 characters." }
            require(estimatedDurationMinutes in 1..1440) { "Duration must be 1 to 1440 minutes." }
            if (price != null) require(price in 0.0..10_000_000.0) { "Price must be valid." }
            if (offerPrice != null) require(offerPrice in 0.0..10_000_000.0) { "Offer price must be valid." }
            val cleanImage = imageBase64?.takeIf { it.isNotBlank() }
            if (cleanImage != null) require(cleanImage.length <= 180_000) { "Item photo is too large for Firestore." }

            val payload = mapOf<String, Any?>(
                "businessId" to businessId,
                "ownerId" to uid,
                "name" to cleanName,
                "description" to description?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
                "tokenPrefix" to cleanPrefix,
                "estimatedDurationMinutes" to estimatedDurationMinutes.toLong(),
                "maxDailyTokens" to maxDailyTokens.coerceIn(1, 5000).toLong(),
                "active" to true,
                "itemType" to itemType.take(32),
                "price" to price,
                "offerPrice" to offerPrice,
                "available" to available,
                "stockQuantity" to stockQuantity?.coerceIn(0, 1_000_000)?.toLong(),
                "capacity" to capacity?.coerceIn(1, 500)?.toLong(),
                "unitLabel" to unitLabel?.trim()?.takeIf { it.isNotEmpty() }?.take(40),
                "assignedStaffName" to assignedStaffName?.trim()?.takeIf { it.isNotEmpty() }?.take(80),
                "categoryTag" to categoryTag?.trim()?.takeIf { it.isNotEmpty() }?.take(40),
                "imageBase64" to cleanImage,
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

    suspend fun updateCatalogItem(
        businessId: String,
        serviceId: String,
        name: String,
        description: String?,
        estimatedDurationMinutes: Int,
        price: Double?,
        offerPrice: Double?,
        available: Boolean,
        stockQuantity: Int?,
        capacity: Int?,
        unitLabel: String?,
        assignedStaffName: String?,
        categoryTag: String?,
        imageBase64: String? = null
    ): Result<Unit> {
        val path = "businesses/$businessId/services/$serviceId"
        return try {
            requireUid()
            val cleanName = name.trim()
            require(cleanName.length in 2..100) { "Item name must be 2 to 100 characters." }
            val cleanImage = imageBase64?.takeIf { it.isNotBlank() }
            if (cleanImage != null) require(cleanImage.length <= 180_000) { "Item photo is too large for Firestore." }

            val updates = mapOf<String, Any?>(
                "name" to cleanName,
                "description" to description?.trim()?.takeIf { it.isNotEmpty() }?.take(300),
                "estimatedDurationMinutes" to estimatedDurationMinutes.coerceIn(1, 1440).toLong(),
                "price" to price,
                "offerPrice" to offerPrice,
                "available" to available,
                "stockQuantity" to stockQuantity?.coerceIn(0, 1_000_000)?.toLong(),
                "capacity" to capacity?.coerceIn(1, 500)?.toLong(),
                "unitLabel" to unitLabel?.trim()?.takeIf { it.isNotEmpty() }?.take(40),
                "assignedStaffName" to assignedStaffName?.trim()?.takeIf { it.isNotEmpty() }?.take(80),
                "categoryTag" to categoryTag?.trim()?.takeIf { it.isNotEmpty() }?.take(40),
                "imageBase64" to cleanImage,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("businesses").document(businessId)
                .collection("services").document(serviceId)
                .update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleCatalogItemAvailability(
        businessId: String,
        serviceId: String,
        available: Boolean
    ): Result<Unit> {
        val path = "businesses/$businessId/services/$serviceId"
        return try {
            requireUid()
            db.collection("businesses").document(businessId)
                .collection("services").document(serviceId)
                .update(
                    mapOf(
                        "available" to available,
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

    suspend fun deleteCatalogItem(businessId: String, serviceId: String): Result<Unit> {
        val path = "businesses/$businessId/services/$serviceId"
        return try {
            requireUid()
            db.collection("businesses").document(businessId)
                .collection("services").document(serviceId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // =========================================================================
    // 4. STAFF ROSTER & AVAILABILITY
    // =========================================================================
    fun observeOwnerStaffProfiles(businessId: String, ownerId: String): Flow<List<StaffProfile>> = flow {
        val path = "businesses/$businessId/staffProfiles"
        emitAll(
            db.collection("businesses").document(businessId).collection("staffProfiles")
                .whereEqualTo("ownerId", ownerId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(StaffProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                }
                .catch { error -> throw handleFlowError(error, OperationType.LIST, path, ownerId) }
        )
    }

    fun observeActiveStaffProfiles(businessId: String, userId: String): Flow<List<StaffProfile>> = flow {
        val path = "businesses/$businessId/staffProfiles"
        emitAll(
            db.collection("businesses").document(businessId).collection("staffProfiles")
                .whereEqualTo("available", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(StaffProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                }
                .catch { error -> throw handleFlowError(error, OperationType.LIST, path, userId) }
        )
    }

    suspend fun createStaffProfile(
        businessId: String,
        name: String,
        roleTitle: String,
        specialty: String?,
        phone: String?,
        email: String?,
        available: Boolean,
        workingDays: List<String>,
        shiftStart: String,
        shiftEnd: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val staffId = "stf_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val path = "businesses/$businessId/staffProfiles/$staffId"
        return try {
            val cleanName = name.trim()
            val cleanRole = roleTitle.trim()
            require(cleanName.length in 2..80) { "Staff name must be 2 to 80 characters." }
            require(cleanRole.length in 2..60) { "Role title must be 2 to 60 characters." }
            val safeStart = shiftStart.trim().takeIf { it.matches(Regex("^[0-2][0-9]:[0-5][0-9]$")) } ?: "09:00"
            val safeEnd = shiftEnd.trim().takeIf { it.matches(Regex("^[0-2][0-9]:[0-5][0-9]$")) } ?: "19:00"

            val payload = mapOf<String, Any?>(
                "businessId" to businessId,
                "ownerId" to uid,
                "name" to cleanName,
                "roleTitle" to cleanRole,
                "specialty" to specialty?.trim()?.takeIf { it.isNotEmpty() }?.take(120),
                "phone" to phone?.trim()?.takeIf { it.isNotEmpty() }?.take(30),
                "email" to email?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }?.take(160),
                "available" to available,
                "workingDays" to workingDays.take(7).ifEmpty { listOf("MON", "TUE", "WED", "THU", "FRI", "SAT") },
                "shiftStart" to safeStart,
                "shiftEnd" to safeEnd,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            db.collection("businesses").document(businessId)
                .collection("staffProfiles").document(staffId)
                .set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleStaffAvailability(
        businessId: String,
        staffId: String,
        available: Boolean
    ): Result<Unit> {
        val path = "businesses/$businessId/staffProfiles/$staffId"
        return try {
            requireUid()
            db.collection("businesses").document(businessId)
                .collection("staffProfiles").document(staffId)
                .update(
                    mapOf(
                        "available" to available,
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

    suspend fun deleteStaffProfile(businessId: String, staffId: String): Result<Unit> {
        val path = "businesses/$businessId/staffProfiles/$staffId"
        return try {
            requireUid()
            db.collection("businesses").document(businessId)
                .collection("staffProfiles").document(staffId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // =========================================================================
    // 5. ATOMIC BOOKING & AVAILABILITY ENGINE (TRANSACTIONS!)
    // =========================================================================
    fun observeSlotLocks(businessId: String, dateKey: String, userId: String): Flow<Map<String, SlotLock>> = flow {
        val path = "businesses/$businessId/slotLocks"
        emitAll(
            db.collection("businesses").document(businessId).collection("slotLocks")
                .whereEqualTo("dateKey", dateKey)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SlotLock::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .associateBy { it.id }
                }
                .catch { error -> throw handleFlowError(error, OperationType.LIST, path, userId) }
        )
    }

    fun observeBusinessSlotBookings(businessId: String, ownerId: String): Flow<List<SlotBooking>> = flow {
        val path = "businesses/$businessId/slotBookings"
        emitAll(
            db.collection("businesses").document(businessId).collection("slotBookings")
                .whereEqualTo("businessOwnerId", ownerId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SlotBooking::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareByDescending<SlotBooking> { it.dateKey }.thenByDescending { it.startMinute })
                }
                .catch { error -> throw handleFlowError(error, OperationType.LIST, path, ownerId) }
        )
    }

    fun observeCustomerSlotBookings(customerId: String): Flow<List<SlotBooking>> = flow {
        val path = "slotBookings"
        emitAll(
            db.collectionGroup("slotBookings")
                .whereEqualTo("customerId", customerId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SlotBooking::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(compareByDescending<SlotBooking> { it.dateKey }.thenByDescending { it.startMinute })
                }
                .catch { error -> throw handleFlowError(error, OperationType.LIST, path, customerId) }
        )
    }

    /**
     * Atomically verifies business open status, checks all covering 15-min slot locks to prevent
     * double booking or overlapping appointments, increments lock counters, and writes the booking.
     */
    suspend fun createAtomicSlotBooking(
        business: Business,
        service: ServiceItem,
        staff: StaffProfile?,
        customerName: String,
        customerPhone: String?,
        bookingType: SlotBookingType,
        dateKey: String,
        checkOutDateKey: String?,
        startMinute: Int,
        endMinute: Int,
        quantity: Int,
        deliveryMode: DeliveryMode,
        deliveryAddress: String?,
        notes: String?
    ): Result<String> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val bookingId = "sb_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val path = "businesses/${business.id}/slotBookings/$bookingId"
        return try {
            require(dateKey.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) { "Invalid booking date." }
            require(endMinute > startMinute && startMinute >= 0 && endMinute <= 1440) { "Invalid time slot." }
            val safeQty = quantity.coerceIn(1, 50)
            val resourceKey = SlotAvailabilityEngine.sanitizeResourceKey(
                staff?.id ?: if (service.capacity != null || service.stockQuantity != null) service.id else "general"
            )
            val maxCapacity = when {
                staff != null -> 1
                service.capacity != null -> service.capacity.toInt().coerceAtLeast(1)
                else -> business.effectiveCapacityPerSlot()
            }
            val lockMinutes = SlotAvailabilityEngine.computeRequiredLockMinutes(startMinute, endMinute)
            require(lockMinutes.isNotEmpty()) { "Invalid slot interval." }
            val lockIds = lockMinutes.map { minute ->
                SlotAvailabilityEngine.buildLockId(dateKey, minute, resourceKey)
            }

            val bizRef = db.collection("businesses").document(business.id)
            val bookingRef = bizRef.collection("slotBookings").document(bookingId)
            val lockRefs = lockIds.map { id -> bizRef.collection("slotLocks").document(id) }

            db.runTransaction { tx ->
                // 1. ALL READS FIRST (Firestore transaction requirement)
                val bizSnap = tx.get(bizRef)
                if (!bizSnap.exists()) throw IllegalStateException("Business no longer exists.")
                if (bizSnap.getBoolean("suspended") == true) {
                    throw IllegalStateException("This business is currently suspended.")
                }
                if (bizSnap.getBoolean("temporarilyClosed") == true) {
                    throw IllegalStateException("This business is temporarily closed right now.")
                }
                @Suppress("UNCHECKED_CAST")
                val holidays = bizSnap.get("holidays") as? List<String> ?: emptyList()
                if (holidays.contains(dateKey)) {
                    throw IllegalStateException("The business is closed for a holiday on $dateKey.")
                }

                val lockSnaps = lockRefs.map { ref -> tx.get(ref) }

                // 2. VALIDATE ZERO DOUBLE BOOKING & ZERO OVERLAP
                val currentCounts = lockSnaps.map { snap ->
                    val existingBooked = if (snap.exists()) (snap.getLong("bookedCount") ?: 0L).toInt() else 0
                    val existingMax = if (snap.exists()) (snap.getLong("maxCapacity") ?: maxCapacity.toLong()).toInt() else maxCapacity
                    val effectiveMax = minOf(maxCapacity, existingMax).coerceAtLeast(1)
                    if (existingBooked + safeQty > effectiveMax) {
                        throw IllegalStateException(
                            "This time slot is already booked or overlaps an existing appointment. Please pick another slot."
                        )
                    }
                    existingBooked to effectiveMax
                }

                // 3. ALL WRITES ATOMICALLY
                lockRefs.forEachIndexed { index, ref ->
                    val (existingBooked, effectiveMax) = currentCounts[index]
                    val newBooked = existingBooked + safeQty
                    if (lockSnaps[index].exists()) {
                        tx.update(
                            ref,
                            mapOf(
                                "bookedCount" to newBooked.toLong(),
                                "maxCapacity" to effectiveMax.toLong(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        tx.set(
                            ref,
                            mapOf(
                                "businessId" to business.id,
                                "dateKey" to dateKey,
                                "startMinute" to lockMinutes[index].toLong(),
                                "resourceKey" to resourceKey,
                                "bookedCount" to newBooked.toLong(),
                                "maxCapacity" to effectiveMax.toLong(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                val totalPrice = (service.effectivePrice() * safeQty).coerceAtLeast(0.0)
                val bookingPayload = mapOf<String, Any?>(
                    "businessId" to business.id,
                    "businessOwnerId" to business.ownerId,
                    "businessName" to business.name.take(120),
                    "businessCategory" to business.category,
                    "customerId" to uid,
                    "customerName" to customerName.trim().ifBlank { "Customer" }.take(80),
                    "customerPhone" to customerPhone?.trim()?.takeIf { it.isNotEmpty() }?.take(30),
                    "serviceId" to service.id,
                    "serviceName" to service.name.take(120),
                    "staffId" to staff?.id,
                    "staffName" to staff?.name?.take(80),
                    "bookingType" to bookingType.name,
                    "dateKey" to dateKey,
                    "checkOutDateKey" to checkOutDateKey?.trim()?.takeIf { it.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$")) },
                    "startMinute" to startMinute.toLong(),
                    "endMinute" to endMinute.toLong(),
                    "quantity" to safeQty.toLong(),
                    "totalPrice" to totalPrice,
                    "paymentStatus" to PaymentStatus.PAY_AT_VENUE.name,
                    "deliveryMode" to deliveryMode.name,
                    "deliveryAddress" to deliveryAddress?.trim()?.takeIf { it.isNotEmpty() }?.take(240),
                    "notes" to notes?.trim()?.takeIf { it.isNotEmpty() }?.take(400),
                    "status" to SlotBookingStatus.CONFIRMED.name,
                    "lockKeys" to lockIds,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }

                tx.set(bookingRef, bookingPayload)
                bookingId
            }.await()

            Result.success(bookingId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically cancels a booking and releases its reserved capacity locks.
     */
    suspend fun cancelAtomicSlotBooking(booking: SlotBooking): Result<Unit> {
        val path = "businesses/${booking.businessId}/slotBookings/${booking.id}"
        return try {
            requireUid()
            val bizRef = db.collection("businesses").document(booking.businessId)
            val bookingRef = bizRef.collection("slotBookings").document(booking.id)
            val lockKeys = booking.lockKeys.orEmpty()
            val lockRefs = lockKeys.map { bizRef.collection("slotLocks").document(it) }

            db.runTransaction { tx ->
                val bookingSnap = tx.get(bookingRef)
                if (!bookingSnap.exists()) throw IllegalStateException("Booking not found.")
                val currentStatus = bookingSnap.getString("status")
                if (currentStatus == SlotBookingStatus.CANCELLED.name || currentStatus == SlotBookingStatus.COMPLETED.name) {
                    throw IllegalStateException("Booking is already $currentStatus.")
                }
                val qty = (bookingSnap.getLong("quantity") ?: 1L).coerceAtLeast(1L)
                val lockSnaps = lockRefs.map { tx.get(it) }

                lockSnaps.forEachIndexed { i, snap ->
                    if (snap.exists()) {
                        val currentBooked = snap.getLong("bookedCount") ?: 0L
                        val updatedBooked = (currentBooked - qty).coerceAtLeast(0L)
                        tx.update(
                            lockRefs[i],
                            mapOf(
                                "bookedCount" to updatedBooked,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }
                tx.update(
                    bookingRef,
                    mapOf(
                        "status" to SlotBookingStatus.CANCELLED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically releases old slot locks and acquires new slot locks in ONE transaction.
     */
    suspend fun rescheduleAtomicSlotBooking(
        booking: SlotBooking,
        newDateKey: String,
        newStartMinute: Int,
        newEndMinute: Int,
        maxCapacity: Int
    ): Result<Unit> {
        val path = "businesses/${booking.businessId}/slotBookings/${booking.id}"
        return try {
            requireUid()
            require(newDateKey.matches(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$"))) { "Invalid date." }
            require(newEndMinute > newStartMinute) { "Invalid time window." }

            val resourceKey = SlotAvailabilityEngine.sanitizeResourceKey(booking.staffId ?: "general")
            val newMinutes = SlotAvailabilityEngine.computeRequiredLockMinutes(newStartMinute, newEndMinute)
            val newLockIds = newMinutes.map { m -> SlotAvailabilityEngine.buildLockId(newDateKey, m, resourceKey) }
            val oldLockIds = booking.lockKeys.orEmpty()
            val allDistinctLockIds = (oldLockIds + newLockIds).distinct()

            val bizRef = db.collection("businesses").document(booking.businessId)
            val bookingRef = bizRef.collection("slotBookings").document(booking.id)
            val allLockRefs = allDistinctLockIds.associateWith { id -> bizRef.collection("slotLocks").document(id) }

            db.runTransaction { tx ->
                val bookingSnap = tx.get(bookingRef)
                if (!bookingSnap.exists()) throw IllegalStateException("Booking not found.")
                val status = bookingSnap.getString("status")
                if (status == SlotBookingStatus.CANCELLED.name || status == SlotBookingStatus.COMPLETED.name) {
                    throw IllegalStateException("Cannot reschedule a $status booking.")
                }
                val qty = (bookingSnap.getLong("quantity") ?: 1L).toInt().coerceAtLeast(1)
                val snapshots = allLockRefs.mapValues { (_, ref) -> tx.get(ref) }

                val newDeltas = mutableMapOf<String, Int>()
                oldLockIds.forEach { id -> newDeltas[id] = (newDeltas[id] ?: 0) - qty }
                newLockIds.forEach { id -> newDeltas[id] = (newDeltas[id] ?: 0) + qty }

                val minuteByNewLockId = newLockIds.zip(newMinutes).toMap()

                // Validate all resulting counts first
                val resolvedUpdates = mutableMapOf<String, Pair<Int, Int>>()
                for ((lockId, delta) in newDeltas) {
                    if (delta == 0) continue
                    val snap = snapshots[lockId]!!
                    val existing = if (snap.exists()) (snap.getLong("bookedCount") ?: 0L).toInt() else 0
                    val cap = if (snap.exists()) (snap.getLong("maxCapacity") ?: maxCapacity.toLong()).toInt() else maxCapacity
                    val next = (existing + delta).coerceAtLeast(0)
                    if (delta > 0 && next > cap) {
                        throw IllegalStateException("New time slot is full or overlaps another booking.")
                    }
                    resolvedUpdates[lockId] = next to cap.coerceAtLeast(1)
                }

                // Commit lock changes
                for ((lockId, pair) in resolvedUpdates) {
                    val (nextCount, cap) = pair
                    val snap = snapshots[lockId]!!
                    val ref = allLockRefs[lockId]!!
                    if (snap.exists()) {
                        tx.update(
                            ref,
                            mapOf(
                                "bookedCount" to nextCount.toLong(),
                                "maxCapacity" to cap.toLong(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        tx.set(
                            ref,
                            mapOf(
                                "businessId" to booking.businessId,
                                "dateKey" to newDateKey,
                                "startMinute" to (minuteByNewLockId[lockId] ?: newStartMinute).toLong(),
                                "resourceKey" to resourceKey,
                                "bookedCount" to nextCount.toLong(),
                                "maxCapacity" to cap.toLong(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                tx.update(
                    bookingRef,
                    mapOf(
                        "dateKey" to newDateKey,
                        "startMinute" to newStartMinute.toLong(),
                        "endMinute" to newEndMinute.toLong(),
                        "lockKeys" to newLockIds,
                        "status" to SlotBookingStatus.CONFIRMED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateSlotBookingStatus(
        businessId: String,
        bookingId: String,
        status: SlotBookingStatus,
        paymentStatus: PaymentStatus? = null
    ): Result<Unit> {
        val path = "businesses/$businessId/slotBookings/$bookingId"
        return try {
            requireUid()
            val updates = mutableMapOf<String, Any>(
                "status" to status.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (paymentStatus != null) {
                updates["paymentStatus"] = paymentStatus.name
            }
            db.collection("businesses").document(businessId)
                .collection("slotBookings").document(bookingId)
                .update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // =========================================================================
    // 6. REAL CUSTOMER REVIEWS (REUSES /businessReviews)
    // =========================================================================
    fun observeBusinessReviews(businessId: String, userId: String): Flow<List<BusinessReview>> = flow {
        val path = "businessReviews"
        emitAll(
            db.collection("businessReviews")
                .whereEqualTo("businessId", businessId)
                .whereEqualTo("published", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(BusinessReview::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
                .catch { error -> throw handleFlowError(error, OperationType.LIST, path, userId) }
        )
    }

    suspend fun submitBusinessReview(
        businessId: String,
        authorName: String,
        rating: Int,
        comment: String?
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in."))
        val reviewId = "rev_${businessId.take(12)}_${uid.take(12)}"
        val path = "businessReviews/$reviewId"
        return try {
            require(rating in 1..5) { "Rating must be between 1 and 5 stars." }
            val payload = mapOf<String, Any?>(
                "businessId" to businessId,
                "authorId" to uid,
                "authorName" to authorName.trim().ifBlank { "Customer" }.take(80),
                "rating" to rating.toLong(),
                "comment" to comment?.trim()?.takeIf { it.isNotEmpty() }?.take(500),
                "published" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            db.collection("businessReviews").document(reviewId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }
}
