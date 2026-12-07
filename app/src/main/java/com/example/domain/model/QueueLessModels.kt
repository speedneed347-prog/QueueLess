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
    SALON("Salon / Barber Shop", "সেলুন / বারবার শপ"),
    RESTAURANT("Restaurant / Cafe", "রেস্তোরাঁ / ক্যাফে"),
    HOTEL("Hotel / Guest House", "হোটেল / গেস্ট হাউস"),
    CLINIC("Doctor / Clinic", "ডাক্তার / ক্লিনিক"),
    REPAIR_CENTRE("Garage / Repair Service", "গ্যারেজ / মেরামত সেবা"),
    GYM("Gym / Fitness Centre", "জিম / ফিটনেস সেন্টার"),
    RETAIL_SHOP("Grocery / Retail Shop", "গ্রোসারি / দোকান"),
    COACHING("Coaching / Training Centre", "কোচিং / ট্রেনিং সেন্টার"),
    HOSPITAL("Hospital", "হাসপাতাল"),
    DIAGNOSTIC_CENTRE("Diagnostic Centre", "ডায়াগনস্টিক সেন্টার"),
    GOVERNMENT_CENTRE("Government Centre", "সরকারি সেবা কেন্দ্র"),
    BANK("Bank", "ব্যাংক"),
    OTHER("Other Service", "অন্যান্য সেবা");

    companion object {
        fun fromRaw(raw: String?): BusinessCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class BusinessFeature(
    val displayName: String,
    val bengaliName: String,
    val description: String
) {
    CATALOG("Services / Products / Menu", "সেবা / পণ্য / মেনু", "Manage services, dishes, rooms, products, or courses with pricing"),
    BOOKING("Booking & Appointments", "বুকিং ও অ্যাপয়েন্টমেন্ট", "Slot-based bookings, reservations, and availability"),
    QUEUE("Waiting Queue & Tokens", "ওয়েটিং কিউ ও টোকেন", "Live digital token queue for walk-in and waiting customers"),
    STAFF("Staff Management", "কর্মী ব্যবস্থাপনা", "Manage stylists, doctors, trainers, mechanics, or teachers"),
    PAYMENTS("Pricing & Payment Tracking", "মূল্য ও পেমেন্ট ট্র্যাকিং", "Track prices, offers, and paid/unpaid booking status"),
    DELIVERY("Delivery & Pickup Orders", "ডেলিভারি ও পিকআপ অর্ডার", "Accept pickup or delivery orders with address notes"),
    NOTIFICATIONS("Customer Notifications", "গ্রাহক বিজ্ঞপ্তি", "Keep customers notified about bookings and updates"),
    REVIEWS("Customer Reviews", "গ্রাহক রিভিউ", "Collect and view verified customer ratings and feedback"),
    INVENTORY("Stock & Capacity Control", "স্টক ও ক্যাপাসিটি", "Track product stock, room availability, tables, or batch seats");

    companion object {
        fun fromRaw(raw: String?): BusinessFeature? =
            entries.firstOrNull { it.name == raw }
    }
}

enum class SlotBookingType(val label: String, val bengaliLabel: String) {
    APPOINTMENT("Appointment", "অ্যাপয়েন্টমেন্ট"),
    TABLE_RESERVATION("Table Reservation", "টেবিল বুকিং"),
    ROOM_BOOKING("Room Reservation", "রুম বুকিং"),
    ORDER("Order", "অর্ডার"),
    REPAIR_SLOT("Repair Booking", "রিপেয়ার স্লট"),
    CLASS_BOOKING("Class / Batch Booking", "ক্লাস বুকিং"),
    ENROLLMENT("Course Enrollment", "কোর্স ভর্তি");

    companion object {
        fun fromRaw(raw: String?): SlotBookingType =
            entries.firstOrNull { it.name == raw } ?: APPOINTMENT
    }
}

enum class SlotBookingStatus(val label: String, val bengaliLabel: String) {
    PENDING("Pending", "অপেক্ষমাণ"),
    CONFIRMED("Confirmed", "নিশ্চিত"),
    CHECKED_IN("Checked In", "চেক-ইন সম্পন্ন"),
    IN_PROGRESS("In Progress", "চলমান"),
    COMPLETED("Completed", "সম্পন্ন"),
    CANCELLED("Cancelled", "বাতিল");

    companion object {
        fun fromRaw(raw: String?): SlotBookingStatus =
            entries.firstOrNull { it.name == raw } ?: CONFIRMED
    }
}

enum class PaymentStatus(val label: String) {
    UNPAID("Unpaid"),
    PAY_AT_VENUE("Pay at Venue"),
    PAID("Paid"),
    REFUNDED("Refunded");

    companion object {
        fun fromRaw(raw: String?): PaymentStatus =
            entries.firstOrNull { it.name == raw } ?: PAY_AT_VENUE
    }
}

enum class DeliveryMode(val label: String, val bengaliLabel: String) {
    IN_STORE("In-Store / Visit", "সরাসরি ভিজিট"),
    PICKUP("Self Pickup", "নিজে সংগ্রহ"),
    DELIVERY("Home Delivery", "হোম ডেলিভারি");

    companion object {
        fun fromRaw(raw: String?): DeliveryMode =
            entries.firstOrNull { it.name == raw } ?: IN_STORE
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
    val timezone: String = "Asia/Kolkata",
    val openingHoursSummary: String = "09:00 - 20:00",
    val workingDays: List<String>? = null,
    val openTime: String? = null,
    val closeTime: String? = null,
    val slotDurationMinutes: Long? = null,
    val capacityPerSlot: Long? = null,
    val temporarilyClosed: Boolean? = null,
    val holidays: List<String>? = null,
    val enabledFeatures: List<String>? = null,
    val customFeatures: List<String>? = null,
    val currencyCode: String? = null,
    val paymentInstructions: String? = null,
    val coverImageBase64: String? = null,
    val galleryImagesBase64: List<String>? = null,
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

    fun isTemporarilyClosedNow(): Boolean = temporarilyClosed == true
    fun effectiveWorkingDays(): List<String> =
        workingDays?.takeIf { it.isNotEmpty() } ?: listOf("MON", "TUE", "WED", "THU", "FRI", "SAT")
    fun effectiveOpenTime(): String = openTime?.takeIf { it.matches(Regex("^[0-2][0-9]:[0-5][0-9]$")) } ?: "09:00"
    fun effectiveCloseTime(): String = closeTime?.takeIf { it.matches(Regex("^[0-2][0-9]:[0-5][0-9]$")) } ?: "20:00"
    fun effectiveSlotDurationMinutes(): Int = (slotDurationMinutes ?: 30L).toInt().coerceIn(5, 240)
    fun effectiveCapacityPerSlot(): Int = (capacityPerSlot ?: 1L).toInt().coerceIn(1, 500)
    fun effectiveCurrencySymbol(): String = when (currencyCode?.uppercase()) {
        "BDT", "৳" -> "৳"
        "USD", "$" -> "$"
        "EUR", "€" -> "€"
        else -> "₹"
    }
    fun isHoliday(dateKey: String): Boolean = holidays.orEmpty().contains(dateKey)
    fun allPhotosBase64(): List<String> = buildList {
        coverImageBase64?.takeIf { it.isNotBlank() }?.let { add(it) }
        galleryImagesBase64.orEmpty().filter { it.isNotBlank() }.forEach { add(it) }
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
    val estimatedDurationMinutes: Long = 15L,
    val maxDailyTokens: Long = 200L,
    val active: Boolean = true,
    val itemType: String? = null,
    val price: Double? = null,
    val offerPrice: Double? = null,
    val available: Boolean? = null,
    val stockQuantity: Long? = null,
    val capacity: Long? = null,
    val unitLabel: String? = null,
    val assignedStaffName: String? = null,
    val categoryTag: String? = null,
    val imageBase64: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isCurrentlyAvailable(): Boolean = active && (available != false) && (stockQuantity == null || stockQuantity > 0L)
    fun effectivePrice(): Double = (offerPrice?.takeIf { it >= 0.0 && (price == null || it <= price) } ?: price ?: 0.0)
}

@Keep
@IgnoreExtraProperties
data class StaffProfile(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val ownerId: String = "",
    val name: String = "",
    val roleTitle: String = "",
    val specialty: String? = null,
    val phone: String? = null,
    val email: String? = null,
    val available: Boolean = true,
    val workingDays: List<String>? = null,
    val shiftStart: String? = null,
    val shiftEnd: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun effectiveWorkingDays(): List<String> =
        workingDays?.takeIf { it.isNotEmpty() } ?: listOf("MON", "TUE", "WED", "THU", "FRI", "SAT")
    fun effectiveShiftStart(): String = shiftStart?.takeIf { it.matches(Regex("^[0-2][0-9]:[0-5][0-9]$")) } ?: "09:00"
    fun effectiveShiftEnd(): String = shiftEnd?.takeIf { it.matches(Regex("^[0-2][0-9]:[0-5][0-9]$")) } ?: "19:00"
}

@Keep
@IgnoreExtraProperties
data class SlotBooking(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val businessOwnerId: String = "",
    val businessName: String = "",
    val businessCategory: String? = null,
    val customerId: String = "",
    val customerName: String = "",
    val customerPhone: String? = null,
    val serviceId: String = "",
    val serviceName: String = "",
    val staffId: String? = null,
    val staffName: String? = null,
    val bookingType: String = SlotBookingType.APPOINTMENT.name,
    val dateKey: String = "",
    val checkOutDateKey: String? = null,
    val startMinute: Long = 540L,
    val endMinute: Long = 570L,
    val quantity: Long = 1L,
    val totalPrice: Double = 0.0,
    val paymentStatus: String? = PaymentStatus.PAY_AT_VENUE.name,
    val deliveryMode: String? = DeliveryMode.IN_STORE.name,
    val deliveryAddress: String? = null,
    val notes: String? = null,
    val status: String = SlotBookingStatus.CONFIRMED.name,
    val lockKeys: List<String>? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun statusEnum(): SlotBookingStatus = SlotBookingStatus.fromRaw(status)
    fun bookingTypeEnum(): SlotBookingType = SlotBookingType.fromRaw(bookingType)
    fun paymentStatusEnum(): PaymentStatus = PaymentStatus.fromRaw(paymentStatus)
    fun deliveryModeEnum(): DeliveryMode = DeliveryMode.fromRaw(deliveryMode)
    fun canCustomerModify(): Boolean = statusEnum() == SlotBookingStatus.PENDING || statusEnum() == SlotBookingStatus.CONFIRMED
}

@Keep
@IgnoreExtraProperties
data class SlotLock(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val dateKey: String = "",
    val startMinute: Long = 0L,
    val resourceKey: String = "general",
    val bookedCount: Long = 0L,
    val maxCapacity: Long = 1L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BusinessReview(
    @DocumentId val id: String = "",
    val businessId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val rating: Long = 5L,
    val comment: String? = null,
    val published: Boolean = true,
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
