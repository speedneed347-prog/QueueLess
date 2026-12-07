package com.example.feature.session

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.UiState
import com.example.core.common.mapToUserFriendlyError
import com.example.core.database.UserPreferencesRepository
import com.example.data.repository.AdminRepository
import com.example.data.repository.BookingRepository
import com.example.data.repository.BusinessRepository
import com.example.data.repository.DraftCatalogEntry
import com.example.data.repository.DraftStaffEntry
import com.example.data.repository.NotificationRepository
import com.example.data.repository.UniversalBusinessRepository
import com.example.data.repository.UserRepository
import com.example.domain.model.AuthorizedRoles
import com.example.domain.model.Booking
import com.example.domain.model.Business
import com.example.domain.model.BusinessCategory
import com.example.domain.model.BusinessFeature
import com.example.domain.model.BusinessMembership
import com.example.domain.model.BusinessReview
import com.example.domain.model.CounterItem
import com.example.domain.model.DeliveryMode
import com.example.domain.model.FavoriteBusiness
import com.example.domain.model.NotificationItem
import com.example.domain.model.PaymentStatus
import com.example.domain.model.QueueDocument
import com.example.domain.model.QueueStatus
import com.example.domain.model.SchedulingPolicy
import com.example.domain.model.ServiceItem
import com.example.domain.model.SlotBooking
import com.example.domain.model.SlotBookingStatus
import com.example.domain.model.SlotBookingType
import com.example.domain.model.SlotLock
import com.example.domain.model.StaffProfile
import com.example.domain.model.UserProfile
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun <T> Flow<T>.toUiStateFlow(
    scope: kotlinx.coroutines.CoroutineScope,
    initialValue: UiState<T> = UiState.Loading
): StateFlow<UiState<T>> = this
    .map<T, UiState<T>> { UiState.Success(it) }
    .catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        val denied = firestoreError?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
        emit(UiState.Error(mapToUserFriendlyError(root), isPermissionDenied = denied))
    }
    .stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = initialValue
    )

@OptIn(ExperimentalCoroutinesApi::class)
class SessionViewModel(
    private val currentUserId: String,
    private val firebaseUser: FirebaseUser,
    private val userRepository: UserRepository,
    private val businessRepository: BusinessRepository,
    private val universalBusinessRepository: UniversalBusinessRepository,
    private val bookingRepository: BookingRepository,
    private val notificationRepository: NotificationRepository,
    private val adminRepository: AdminRepository,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val _snackbarMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val snackbarMessages: SharedFlow<String> = _snackbarMessages.asSharedFlow()

    private val _isSuperAdmin = MutableStateFlow(false)
    val isSuperAdmin: StateFlow<Boolean> = _isSuperAdmin.asStateFlow()

    private val _selectedOwnedBusinessId = MutableStateFlow<String?>(null)
    val selectedOwnedBusinessId: StateFlow<String?> = _selectedOwnedBusinessId.asStateFlow()

    val userProfile: StateFlow<UiState<UserProfile?>> =
        userRepository.observeUserProfile(currentUserId).toUiStateFlow(viewModelScope)

    val verifiedBusinesses: StateFlow<UiState<List<Business>>> =
        businessRepository.observeVerifiedBusinesses(currentUserId).toUiStateFlow(viewModelScope)

    val cachedBusinesses: StateFlow<List<Business>> =
        businessRepository.observeCachedBusinesses()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val favorites: StateFlow<List<FavoriteBusiness>> =
        userRepository.observeFavorites(currentUserId)
            .catch { error ->
                if (error is CancellationException && error.cause !is FirebaseFirestoreException) throw error
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val bookings: StateFlow<UiState<List<Booking>>> =
        bookingRepository.observeCustomerBookings(currentUserId).toUiStateFlow(viewModelScope)

    val cachedBookings: StateFlow<List<Booking>> =
        bookingRepository.observeCachedBookings(currentUserId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val notifications: StateFlow<UiState<List<NotificationItem>>> =
        notificationRepository.observeNotifications(currentUserId).toUiStateFlow(viewModelScope)

    val ownedBusinesses: StateFlow<UiState<List<Business>>> =
        businessRepository.observeOwnedBusinesses(currentUserId).toUiStateFlow(viewModelScope)

    val memberships: StateFlow<List<BusinessMembership>> =
        businessRepository.observeUserMemberships(currentUserId)
            .catch { error ->
                if (error is CancellationException && error.cause !is FirebaseFirestoreException) throw error
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val authorizedRoles: StateFlow<AuthorizedRoles> = combine(
        ownedBusinesses,
        memberships,
        _isSuperAdmin
    ) { ownedState, memberList, superAdmin ->
        val ownedCount = (ownedState as? UiState.Success)?.data?.size ?: 0
        val staffCount = memberList.count { it.role == "STAFF" && it.active }
        AuthorizedRoles(
            isCustomer = true,
            ownedBusinessesCount = ownedCount,
            staffMembershipsCount = staffCount,
            isSuperAdmin = superAdmin
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), AuthorizedRoles())

    val activeOwnedBusiness: StateFlow<Business?> = combine(
        ownedBusinesses,
        _selectedOwnedBusinessId
    ) { state, selectedId ->
        val list = (state as? UiState.Success)?.data.orEmpty()
        list.firstOrNull { it.id == selectedId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val activeBusinessServices: StateFlow<UiState<List<ServiceItem>>> =
        activeOwnedBusiness.flatMapLatest { biz ->
            if (biz == null) flowOf(emptyList())
            else businessRepository.observeOwnerServices(biz.id, currentUserId)
        }.toUiStateFlow(viewModelScope)

    val activeBusinessCounters: StateFlow<UiState<List<CounterItem>>> =
        activeOwnedBusiness.flatMapLatest { biz ->
            if (biz == null) flowOf(emptyList())
            else businessRepository.observeOwnerCounters(biz.id, currentUserId)
        }.toUiStateFlow(viewModelScope)

    val activeBusinessQueues: StateFlow<UiState<List<QueueDocument>>> =
        activeOwnedBusiness.flatMapLatest { biz ->
            if (biz == null) flowOf(emptyList())
            else businessRepository.observeBusinessQueuesForOwner(biz.id, currentUserId)
        }.toUiStateFlow(viewModelScope)

    val activeBusinessStaffProfiles: StateFlow<UiState<List<StaffProfile>>> =
        activeOwnedBusiness.flatMapLatest { biz ->
            if (biz == null) flowOf(emptyList())
            else universalBusinessRepository.observeOwnerStaffProfiles(biz.id, currentUserId)
        }.toUiStateFlow(viewModelScope)

    val activeBusinessSlotBookings: StateFlow<UiState<List<SlotBooking>>> =
        activeOwnedBusiness.flatMapLatest { biz ->
            if (biz == null) flowOf(emptyList())
            else universalBusinessRepository.observeBusinessSlotBookings(biz.id, currentUserId)
        }.toUiStateFlow(viewModelScope)

    val activeBusinessReviews: StateFlow<UiState<List<BusinessReview>>> =
        activeOwnedBusiness.flatMapLatest { biz ->
            if (biz == null) flowOf(emptyList())
            else universalBusinessRepository.observeBusinessReviews(biz.id, currentUserId)
        }.toUiStateFlow(viewModelScope)

    val customerSlotBookings: StateFlow<UiState<List<SlotBooking>>> =
        universalBusinessRepository.observeCustomerSlotBookings(currentUserId)
            .toUiStateFlow(viewModelScope)

    val savedOnboardingDraftJson: StateFlow<String?> =
        preferencesRepository.preferencesFlow
            .map { it.businessDraftJson }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    init {
        viewModelScope.launch {
            userRepository.ensureUserProfile(firebaseUser, preferredLanguage = "en")
            _isSuperAdmin.value = userRepository.checkIsSuperAdmin(firebaseUser)
        }
    }

    fun selectOwnedBusiness(businessId: String) {
        _selectedOwnedBusinessId.value = businessId
    }

    fun observeCustomerServices(businessId: String): Flow<List<ServiceItem>> =
        businessRepository.observeActiveServicesForCustomer(businessId, currentUserId)
            .catch { error ->
                if (error is CancellationException && error.cause !is FirebaseFirestoreException) throw error
                emit(emptyList())
            }

    fun updateProfile(
        displayName: String,
        phone: String?,
        preferredLanguage: String,
        notificationsEnabled: Boolean
    ) {
        viewModelScope.launch {
            val result = userRepository.updateUserProfile(
                displayName = displayName,
                phone = phone,
                preferredLanguage = preferredLanguage,
                notificationsEnabled = notificationsEnabled
            )
            emitFeedback(result, "Profile updated.")
        }
    }

    fun toggleFavorite(business: Business, currentlyFavorite: Boolean) {
        viewModelScope.launch {
            val result = userRepository.toggleFavorite(business, currentlyFavorite)
            emitFeedback(
                result,
                if (currentlyFavorite) "Removed from favourites." else "Saved to favourites."
            )
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            notificationRepository.markNotificationRead(notificationId)
        }
    }

    fun registerBusiness(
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
        noShowGraceMinutes: Int,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = businessRepository.registerBusiness(
                name = name,
                category = category,
                description = description,
                address = address,
                city = city,
                latitude = latitude,
                longitude = longitude,
                googleMapsUrl = googleMapsUrl,
                contactPhone = contactPhone,
                timezone = timezone,
                openingHoursSummary = openingHoursSummary,
                schedulingPolicy = schedulingPolicy,
                maxActiveTokensPerCustomer = maxActiveTokensPerCustomer,
                noShowGraceMinutes = noShowGraceMinutes
            )
            result.onSuccess { newId ->
                _selectedOwnedBusinessId.value = newId
                _snackbarMessages.tryEmit("Business registered and submitted for verification.")
                onSuccess()
            }.onFailure { err ->
                _snackbarMessages.tryEmit(mapToUserFriendlyError(err))
            }
        }
    }

    fun updateBusinessLocation(
        businessId: String,
        latitude: Double,
        longitude: Double,
        googleMapsUrl: String?
    ) {
        viewModelScope.launch {
            val result = businessRepository.updateBusinessLocation(
                businessId = businessId,
                latitude = latitude,
                longitude = longitude,
                googleMapsUrl = googleMapsUrl
            )
            emitFeedback(result, "Business Google Maps location saved.")
        }
    }

    fun createService(
        businessId: String,
        name: String,
        description: String?,
        tokenPrefix: String,
        estimatedDurationMinutes: Int,
        maxDailyTokens: Int
    ) {
        viewModelScope.launch {
            val result = businessRepository.createService(
                businessId = businessId,
                name = name,
                description = description,
                tokenPrefix = tokenPrefix,
                estimatedDurationMinutes = estimatedDurationMinutes,
                maxDailyTokens = maxDailyTokens
            )
            emitFeedback(result, "Service created.")
        }
    }

    fun createCounter(businessId: String, name: String, counterNumber: Int, serviceIds: List<String>) {
        viewModelScope.launch {
            val result = businessRepository.createCounter(businessId, name, counterNumber, serviceIds)
            emitFeedback(result, "Counter added.")
        }
    }

    fun openTodayQueue(business: Business, service: ServiceItem) {
        viewModelScope.launch {
            val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            val result = businessRepository.createDailyQueue(business, service, todayKey)
            emitFeedback(result, "Today's queue opened for ${service.name}.")
        }
    }

    fun updateQueueStatus(queueId: String, status: QueueStatus) {
        viewModelScope.launch {
            val result = businessRepository.updateQueueStatus(queueId, status)
            emitFeedback(result, "Queue status updated to ${status.name}.")
        }
    }

    fun inviteStaff(
        business: Business,
        inviteeEmail: String,
        canPauseQueue: Boolean,
        canTransferToken: Boolean,
        canAddWalkIn: Boolean
    ) {
        viewModelScope.launch {
            val result = businessRepository.inviteStaff(
                business = business,
                inviteeEmail = inviteeEmail,
                canPauseQueue = canPauseQueue,
                canTransferToken = canTransferToken,
                canAddWalkIn = canAddWalkIn
            )
            emitFeedback(result, "Staff invitation sent to $inviteeEmail.")
        }
    }

    fun observeCustomerStaffProfiles(businessId: String): Flow<List<StaffProfile>> =
        universalBusinessRepository.observeActiveStaffProfiles(businessId, currentUserId)
            .catch { error ->
                if (error is CancellationException && error.cause !is FirebaseFirestoreException) throw error
                emit(emptyList())
            }

    fun observeBusinessSlotLocks(businessId: String, dateKey: String): Flow<Map<String, SlotLock>> =
        universalBusinessRepository.observeSlotLocks(businessId, dateKey, currentUserId)
            .catch { error ->
                if (error is CancellationException && error.cause !is FirebaseFirestoreException) throw error
                emit(emptyMap())
            }

    fun observeBusinessReviews(businessId: String): Flow<List<BusinessReview>> =
        universalBusinessRepository.observeBusinessReviews(businessId, currentUserId)
            .catch { error ->
                if (error is CancellationException && error.cause !is FirebaseFirestoreException) throw error
                emit(emptyList())
            }

    fun saveBusinessDraft(draftJson: String) {
        viewModelScope.launch {
            preferencesRepository.saveBusinessOnboardingDraft(draftJson)
            _snackbarMessages.tryEmit("Registration progress saved. You can finish anytime.")
        }
    }

    fun clearBusinessDraft() {
        viewModelScope.launch {
            preferencesRepository.clearBusinessOnboardingDraft()
        }
    }

    fun publishUniversalBusiness(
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
        initialStaff: List<DraftStaffEntry>,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = universalBusinessRepository.publishOnboardingBusiness(
                name = name,
                category = category,
                description = description,
                address = address,
                city = city,
                latitude = latitude,
                longitude = longitude,
                googleMapsUrl = googleMapsUrl,
                contactPhone = contactPhone,
                timezone = timezone,
                workingDays = workingDays,
                openTime = openTime,
                closeTime = closeTime,
                slotDurationMinutes = slotDurationMinutes,
                capacityPerSlot = capacityPerSlot,
                enabledFeatures = enabledFeatures,
                customFeatures = customFeatures,
                currencyCode = currencyCode,
                paymentInstructions = paymentInstructions,
                coverImageBase64 = coverImageBase64,
                galleryImagesBase64 = galleryImagesBase64,
                initialItems = initialItems,
                initialStaff = initialStaff
            )
            result.onSuccess { newId ->
                _selectedOwnedBusinessId.value = newId
                preferencesRepository.clearBusinessOnboardingDraft()
                _snackbarMessages.tryEmit("Business published and submitted for verification!")
                onSuccess()
            }.onFailure { err ->
                _snackbarMessages.tryEmit(mapToUserFriendlyError(err))
            }
        }
    }

    fun updateBusinessProfile(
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
    ) {
        viewModelScope.launch {
            val result = universalBusinessRepository.updateBusinessProfile(
                businessId, name, category, description, address, city, contactPhone, timezone, currencyCode, paymentInstructions
            )
            emitFeedback(result, "Business profile updated.")
        }
    }

    fun updateBusinessPhotos(
        businessId: String,
        coverImageBase64: String?,
        galleryImagesBase64: List<String>
    ) {
        viewModelScope.launch {
            val result = universalBusinessRepository.updateBusinessPhotos(
                businessId = businessId,
                coverImageBase64 = coverImageBase64,
                galleryImagesBase64 = galleryImagesBase64
            )
            emitFeedback(result, "Shop photos saved to Firestore.")
        }
    }

    fun updateBusinessSchedule(
        businessId: String,
        workingDays: List<String>,
        openTime: String,
        closeTime: String,
        slotDurationMinutes: Int,
        capacityPerSlot: Int,
        temporarilyClosed: Boolean,
        holidays: List<String>
    ) {
        viewModelScope.launch {
            val result = universalBusinessRepository.updateBusinessSchedule(
                businessId, workingDays, openTime, closeTime, slotDurationMinutes, capacityPerSlot, temporarilyClosed, holidays
            )
            emitFeedback(result, "Working hours & schedule saved.")
        }
    }

    fun toggleTemporarilyClosed(businessId: String, closed: Boolean) {
        viewModelScope.launch {
            val result = universalBusinessRepository.toggleTemporarilyClosed(businessId, closed)
            emitFeedback(result, if (closed) "Business marked temporarily closed." else "Business is now open!")
        }
    }

    fun updateBusinessFeatures(
        businessId: String,
        enabledFeatures: Set<BusinessFeature>,
        customFeatures: List<String>
    ) {
        viewModelScope.launch {
            val result = universalBusinessRepository.updateBusinessFeatures(businessId, enabledFeatures, customFeatures)
            emitFeedback(result, "Business features updated.")
        }
    }

    fun createCatalogItem(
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
    ) {
        viewModelScope.launch {
            val result = universalBusinessRepository.createCatalogItem(
                businessId, name, description, tokenPrefix, estimatedDurationMinutes, maxDailyTokens,
                itemType, price, offerPrice, available, stockQuantity, capacity, unitLabel, assignedStaffName, categoryTag, imageBase64
            )
            emitFeedback(result, "Catalog item added.")
        }
    }

    fun updateCatalogItem(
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
    ) {
        viewModelScope.launch {
            val result = universalBusinessRepository.updateCatalogItem(
                businessId, serviceId, name, description, estimatedDurationMinutes,
                price, offerPrice, available, stockQuantity, capacity, unitLabel, assignedStaffName, categoryTag, imageBase64
            )
            emitFeedback(result, "Item updated.")
        }
    }

    fun toggleCatalogItemAvailability(businessId: String, serviceId: String, available: Boolean) {
        viewModelScope.launch {
            val result = universalBusinessRepository.toggleCatalogItemAvailability(businessId, serviceId, available)
            emitFeedback(result, if (available) "Marked available." else "Marked unavailable / out of stock.")
        }
    }

    fun deleteCatalogItem(businessId: String, serviceId: String) {
        viewModelScope.launch {
            val result = universalBusinessRepository.deleteCatalogItem(businessId, serviceId)
            emitFeedback(result, "Item removed.")
        }
    }

    fun createStaffProfile(
        businessId: String,
        name: String,
        roleTitle: String,
        specialty: String?,
        phone: String?,
        email: String?,
        workingDays: List<String>,
        shiftStart: String,
        shiftEnd: String
    ) {
        viewModelScope.launch {
            val result = universalBusinessRepository.createStaffProfile(
                businessId, name, roleTitle, specialty, phone, email, true, workingDays, shiftStart, shiftEnd
            )
            emitFeedback(result, "Staff member added.")
        }
    }

    fun toggleStaffAvailability(businessId: String, staffId: String, available: Boolean) {
        viewModelScope.launch {
            val result = universalBusinessRepository.toggleStaffAvailability(businessId, staffId, available)
            emitFeedback(result, if (available) "Staff marked available." else "Staff marked off-duty.")
        }
    }

    fun deleteStaffProfile(businessId: String, staffId: String) {
        viewModelScope.launch {
            val result = universalBusinessRepository.deleteStaffProfile(businessId, staffId)
            emitFeedback(result, "Staff member removed.")
        }
    }

    fun createSlotBooking(
        business: Business,
        service: ServiceItem,
        staff: StaffProfile?,
        customerPhone: String?,
        bookingType: SlotBookingType,
        dateKey: String,
        checkOutDateKey: String?,
        startMinute: Int,
        endMinute: Int,
        quantity: Int,
        deliveryMode: DeliveryMode,
        deliveryAddress: String?,
        notes: String?,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val displayName = (userProfile.value as? UiState.Success)?.data?.displayName
                ?: firebaseUser.displayName ?: "Customer"
            val result = universalBusinessRepository.createAtomicSlotBooking(
                business = business,
                service = service,
                staff = staff,
                customerName = displayName,
                customerPhone = customerPhone,
                bookingType = bookingType,
                dateKey = dateKey,
                checkOutDateKey = checkOutDateKey,
                startMinute = startMinute,
                endMinute = endMinute,
                quantity = quantity,
                deliveryMode = deliveryMode,
                deliveryAddress = deliveryAddress,
                notes = notes
            )
            result.onSuccess {
                _snackbarMessages.tryEmit("Booking confirmed!")
                onSuccess()
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.message ?: mapToUserFriendlyError(err))
            }
        }
    }

    fun cancelSlotBooking(booking: SlotBooking) {
        viewModelScope.launch {
            val result = universalBusinessRepository.cancelAtomicSlotBooking(booking)
            emitFeedback(result, "Booking cancelled and slot released.")
        }
    }

    fun rescheduleSlotBooking(
        booking: SlotBooking,
        newDateKey: String,
        newStartMinute: Int,
        newEndMinute: Int,
        maxCapacity: Int,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            val result = universalBusinessRepository.rescheduleAtomicSlotBooking(
                booking, newDateKey, newStartMinute, newEndMinute, maxCapacity
            )
            result.onSuccess {
                _snackbarMessages.tryEmit("Booking rescheduled!")
                onSuccess()
            }.onFailure { err ->
                _snackbarMessages.tryEmit(err.message ?: mapToUserFriendlyError(err))
            }
        }
    }

    fun updateSlotBookingStatus(
        businessId: String,
        bookingId: String,
        status: SlotBookingStatus,
        paymentStatus: PaymentStatus? = null
    ) {
        viewModelScope.launch {
            val result = universalBusinessRepository.updateSlotBookingStatus(businessId, bookingId, status, paymentStatus)
            emitFeedback(result, "Booking updated to ${status.label}.")
        }
    }

    fun submitReview(businessId: String, rating: Int, comment: String?) {
        viewModelScope.launch {
            val authorName = (userProfile.value as? UiState.Success)?.data?.displayName
                ?: firebaseUser.displayName ?: "Customer"
            val result = universalBusinessRepository.submitBusinessReview(businessId, authorName, rating, comment)
            emitFeedback(result, "Thank you! Your review has been published.")
        }
    }

    fun submitAbuseReport(targetType: String, targetId: String, reason: String, details: String?) {
        viewModelScope.launch {
            val result = adminRepository.submitAbuseReport(targetType, targetId, reason, details)
            emitFeedback(result, "Report submitted for Super Admin review.")
        }
    }

    suspend fun deleteUserFirestoreData(): Result<Unit> {
        preferencesRepository.resetWorkspaceToCustomer()
        return userRepository.deleteUserProfileDoc(currentUserId)
    }

    private fun emitFeedback(result: Result<Unit>, successMessage: String) {
        result.onSuccess {
            _snackbarMessages.tryEmit(successMessage)
        }.onFailure { err ->
            _snackbarMessages.tryEmit(mapToUserFriendlyError(err))
        }
    }
}
