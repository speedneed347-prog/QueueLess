package com.example.domain.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AppRole(val label: String) {
    CUSTOMER("Customer"),
    BUSINESS_OWNER("Business Owner"),
    STAFF("Staff"),
    SUPER_ADMIN("Super Admin");

    companion object {
        fun fromRaw(raw: String?): AppRole =
            entries.firstOrNull { it.name == raw } ?: CUSTOMER
    }
}

enum class BusinessCategory(val displayName: String, val bengaliName: String) {
    HOSPITAL("Hospital", "হাসপাতাল"),
    CLINIC("Clinic", "ক্লিনিক"),
    DIAGNOSTIC_CENTRE("Diagnostic Centre", "ডায়াগনস্টিক সেন্টার"),
    SALON("Salon", "সেলুন"),
    RESTAURANT("Restaurant", "রেস্তোরাঁ"),
    RETAIL_SHOP("Retail Shop", "দোকান"),
    GOVERNMENT_CENTRE("Government Centre", "সরকারি সেবা কেন্দ্র"),
    BANK("Bank", "ব্যাংক"),
    REPAIR_CENTRE("Repair Centre", "মেরামত কেন্দ্র"),
    OTHER("Other Service", "অন্যান্য সেবা");

    companion object {
        fun fromRaw(raw: String?): BusinessCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class VerificationStatus {
    PENDING_VERIFICATION,
    VERIFIED,
    REJECTED;

    companion object {
        fun fromRaw(raw: String?): VerificationStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING_VERIFICATION
    }
}

enum class SchedulingPolicy(val label: String) {
    SHARED_QUEUE("Shared Queue"),
    COUNTER_SPECIFIC("Counter Specific"),
    SERVICE_SPECIFIC("Service Specific");

    companion object {
        fun fromRaw(raw: String?): SchedulingPolicy =
            entries.firstOrNull { it.name == raw } ?: SHARED_QUEUE
    }
}

enum class QueueStatus {
    OPEN,
    PAUSED,
    CLOSED;

    companion object {
        fun fromRaw(raw: String?): QueueStatus =
            entries.firstOrNull { it.name == raw } ?: CLOSED
    }
}

enum class CounterStatus {
    AVAILABLE,
    PAUSED,
    CLOSED;

    companion object {
        fun fromRaw(raw: String?): CounterStatus =
            entries.firstOrNull { it.name == raw } ?: CLOSED
    }
}

enum class TokenStatus {
    WAITING,
    CALLED,
    CHECKED_IN,
    SERVING,
    SERVED,
    SKIPPED,
    CANCELLED,
    NO_SHOW,
    TRANSFERRED;

    companion object {
        fun fromRaw(raw: String?): TokenStatus =
            entries.firstOrNull { it.name == raw } ?: WAITING
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val uid: String = "",
    val displayName: String = "",
    val email: String? = null,
    val phone: String? = null,
    val photoUrl: String? = null,
    val preferredLanguage: String = "en",
    val primaryRole: String = "CUSTOMER",
    val notificationsEnabled: Boolean = true,
    val privacyConsentAccepted: Boolean = true,
    val fcmToken: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FavoriteBusiness(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val businessName: String = "",
    val category: String = BusinessCategory.OTHER.name,
    val city: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Business(
    @DocumentId val id: String = "",
    val ownerId: String = "",
    val name: String = "",
    val category: String = BusinessCategory.OTHER.name,
    val description: String? = null,
    val address: String = "",
    val city: String = "",
    val latitude: Double? = null,
    val longitude: Double? = null,
    val googleMapsUrl: String? = null,
    val contactPhone: String? = null,
    val timezone: String = "Asia/Dhaka",
    val openingHoursSummary: String = "09:00 - 18:00",
    val schedulingPolicy: String = SchedulingPolicy.SHARED_QUEUE.name,
    val verificationStatus: String = VerificationStatus.PENDING_VERIFICATION.name,
    val verificationNotes: String? = null,
    val suspended: Boolean = false,
    val acceptingTokens: Boolean = true,
    val maxActiveTokensPerCustomer: Long = 1L,
    val noShowGraceMinutes: Long = 10L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun categoryEnum(): BusinessCategory = BusinessCategory.fromRaw(category)
    fun verificationEnum(): VerificationStatus = VerificationStatus.fromRaw(verificationStatus)
    fun schedulingPolicyEnum(): SchedulingPolicy = SchedulingPolicy.fromRaw(schedulingPolicy)
    fun hasCoordinates(): Boolean {
        val lat = latitude ?: return false
        val lng = longitude ?: return false
        return lat in -90.0..90.0 && lng in -180.0..180.0 && !(lat == 0.0 && lng == 0.0)
    }
}

@Keep
@IgnoreExtraProperties
data class ServiceItem(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val name: String = "",
    val description: String? = null,
    val tokenPrefix: String = "A",
    val estimatedDurationMinutes: Long = 10L,
    val maxDailyTokens: Long = 200L,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CounterItem(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val name: String = "",
    val counterNumber: Long = 1L,
    val assignedStaffUid: String? = null,
    val assignedStaffName: String? = null,
    val serviceIds: List<String> = emptyList(),
    val status: String = CounterStatus.AVAILABLE.name,
    val publicVisible: Boolean = true,
    val currentServingToken: String? = null,
    val servedTodayCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): CounterStatus = CounterStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class BusinessMembership(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val businessName: String = "",
    val businessOwnerId: String = "",
    val userId: String = "",
    val userEmail: String? = null,
    val userDisplayName: String? = null,
    val role: String = "STAFF",
    val assignedCounterId: String? = null,
    val canPauseQueue: Boolean = false,
    val canTransferToken: Boolean = false,
    val canAddWalkIn: Boolean = true,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class QueueDocument(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val serviceId: String = "",
    val serviceName: String = "",
    val dateKey: String = "",
    val timezone: String = "Asia/Dhaka",
    val tokenPrefix: String = "A",
    val status: String = QueueStatus.OPEN.name,
    val publicVisible: Boolean = true,
    val currentSequence: Long = 0L,
    val currentServingNumber: Long = 0L,
    val waitingCount: Long = 0L,
    val servedCount: Long = 0L,
    val cancelledCount: Long = 0L,
    val noShowCount: Long = 0L,
    val rollingAvgServiceSeconds: Long = 0L,
    val completedSamplesCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): QueueStatus = QueueStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class Booking(
    @DocumentId val id: String = "",
    val customerId: String = "",
    val businessId: String = "",
    val businessOwnerId: String = "",
    val businessName: String = "",
    val serviceId: String = "",
    val serviceName: String = "",
    val queueId: String = "",
    val tokenId: String = "",
    val displayToken: String = "",
    val sequenceNumber: Long = 0L,
    val status: String = TokenStatus.WAITING.name,
    val qrTokenReference: String = "",
    val dateKey: String = "",
    val idempotencyKey: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): TokenStatus = TokenStatus.fromRaw(status)
}

@Keep
@IgnoreExtraProperties
data class StaffInvitation(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val businessName: String = "",
    val invitedByUid: String = "",
    val inviteeEmail: String = "",
    val assignedCounterId: String? = null,
    val canPauseQueue: Boolean = false,
    val canTransferToken: Boolean = false,
    val canAddWalkIn: Boolean = true,
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = "BOOKING_CONFIRMED",
    val title: String = "",
    val body: String = "",
    val relatedBookingId: String? = null,
    val read: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AbuseReport(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val targetType: String = "BUSINESS",
    val targetId: String = "",
    val reason: String = "",
    val details: String? = null,
    val status: String = "OPEN",
    val resolutionNotes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val actorId: String = "",
    val actorEmail: String? = null,
    val action: String = "",
    val targetType: String = "",
    val targetId: String = "",
    val summary: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PlatformSettings(
    @DocumentId val id: String = "",
    val maintenanceMode: Boolean = false,
    val defaultNoShowGraceMinutes: Long = 10L,
    val maxActiveBookingsPerUser: Long = 3L,
    val privacyPolicyUrl: String = "https://queueless.app/privacy",
    val supportEmail: String? = "support@queueless.app",
    val updatedBy: String? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class AuthorizedRoles(
    val isCustomer: Boolean = true,
    val ownedBusinessesCount: Int = 0,
    val staffMembershipsCount: Int = 0,
    val isSuperAdmin: Boolean = false
) {
    val availableRoles: List<AppRole>
        get() = buildList {
            add(AppRole.CUSTOMER)
            add(AppRole.BUSINESS_OWNER) // Owners can always view/register a business; access to existing businesses is enforced by Firestore rules
            if (staffMembershipsCount > 0) add(AppRole.STAFF)
            if (isSuperAdmin) add(AppRole.SUPER_ADMIN)
        }
}
