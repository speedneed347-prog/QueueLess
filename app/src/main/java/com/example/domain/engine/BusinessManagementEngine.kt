package com.example.domain.engine

import com.example.domain.model.Business
import com.example.domain.model.BusinessCategory
import com.example.domain.model.BusinessFeature
import com.example.domain.model.SlotBookingType
import com.example.domain.model.SlotLock
import com.example.domain.model.StaffProfile
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

enum class DashboardModule(
    val titleEn: String,
    val titleBn: String,
    val subtitleEn: String
) {
    OVERVIEW("Overview", "ওভারভিউ", "Summary & quick status"),
    PROFILE("Business Profile", "প্রোফাইল", "Details, address & map pin"),
    CATALOG("Services & Catalog", "সেবা ও পণ্য", "Pricing, stock & availability"),
    BOOKINGS("Bookings & Orders", "বুকিং ও অর্ডার", "Appointments, orders & live queue"),
    AVAILABILITY("Availability", "স্লট ও প্রাপ্যতা", "Real-time slot capacity"),
    WORKING_HOURS("Working Hours", "কর্মঘণ্টা ও ছুটি", "Days, hours & holidays"),
    STAFF("Staff & Team", "কর্মী ব্যবস্থাপনা", "Team roster & availability"),
    CUSTOMERS("Customers", "গ্রাহক তালিকা", "Returning visitors & history"),
    REVIEWS("Reviews", "গ্রাহক রিভিউ", "Ratings & verified feedback"),
    NOTIFICATIONS("Notifications", "বিজ্ঞপ্তি", "Alerts & booking updates"),
    REPORTS("Reports", "রিপোর্ট", "Live bookings & revenue metrics"),
    SETTINGS("Features & Settings", "ফিচার ও সেটিংস", "Toggle features & business rules")
}

data class CategoryBlueprint(
    val category: BusinessCategory,
    val recommendedFeatures: Set<BusinessFeature>,
    val defaultBookingType: SlotBookingType,
    val catalogTitleEn: String,
    val catalogTitleBn: String,
    val itemSingularEn: String,
    val itemSingularBn: String,
    val itemTypeCode: String,
    val bookingTitleEn: String,
    val bookingTitleBn: String,
    val staffTitleEn: String,
    val staffTitleBn: String,
    val staffRoleDefault: String,
    val availabilityUnitEn: String,
    val defaultSlotDurationMinutes: Int,
    val defaultCapacityPerSlot: Int,
    val supportsStock: Boolean = false,
    val supportsOffers: Boolean = false,
    val supportsCheckInOut: Boolean = false,
    val supportsDelivery: Boolean = false,
    val supportsCapacityPerItem: Boolean = false,
    val unitHint: String = "per session",
    val setupTipEn: String,
    val setupTipBn: String,
    val examplePlaceholderEn: String
)

object BusinessCategoryBlueprints {

    val allWeekDays: List<String> = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")

    fun forCategory(category: BusinessCategory): CategoryBlueprint = when (category) {
        BusinessCategory.SALON -> CategoryBlueprint(
            category = category,
            recommendedFeatures = setOf(
                BusinessFeature.CATALOG,
                BusinessFeature.BOOKING,
                BusinessFeature.QUEUE,
                BusinessFeature.STAFF,
                BusinessFeature.PAYMENTS,
                BusinessFeature.NOTIFICATIONS,
                BusinessFeature.REVIEWS
            ),
            defaultBookingType = SlotBookingType.APPOINTMENT,
            catalogTitleEn = "Services & Pricing",
            catalogTitleBn = "সেবা ও মূল্য",
            itemSingularEn = "Service",
            itemSingularBn = "সেবা",
            itemTypeCode = "SERVICE",
            bookingTitleEn = "Appointments & Queue",
            bookingTitleBn = "অ্যাপয়েন্টমেন্ট ও কিউ",
            staffTitleEn = "Stylists & Barbers",
            staffTitleBn = "স্টাইলিস্ট ও কর্মী",
            staffRoleDefault = "Senior Stylist",
            availabilityUnitEn = "Chair Slots",
            defaultSlotDurationMinutes = 30,
            defaultCapacityPerSlot = 2,
            supportsOffers = true,
            unitHint = "30 min",
            setupTipEn = "Add haircut/grooming services with duration and price, then assign your stylists.",
            setupTipBn = "চুল কাটা বা গ্রুমিং সেবার সময় ও মূল্য যোগ করুন এবং স্টাইলিস্ট যুক্ত করুন।",
            examplePlaceholderEn = "e.g. Haircut & Styling, Beard Trim"
        )

        BusinessCategory.RESTAURANT -> CategoryBlueprint(
            category = category,
            recommendedFeatures = setOf(
                BusinessFeature.CATALOG,
                BusinessFeature.BOOKING,
                BusinessFeature.PAYMENTS,
                BusinessFeature.DELIVERY,
                BusinessFeature.INVENTORY,
                BusinessFeature.NOTIFICATIONS,
                BusinessFeature.REVIEWS
            ),
            defaultBookingType = SlotBookingType.TABLE_RESERVATION,
            catalogTitleEn = "Digital Menu",
            catalogTitleBn = "ডিজিটাল মেনু",
            itemSingularEn = "Menu Item",
            itemSingularBn = "খাবার আইটেম",
            itemTypeCode = "MENU_ITEM",
            bookingTitleEn = "Table Reservations & Orders",
            bookingTitleBn = "টেবিল বুকিং ও অর্ডার",
            staffTitleEn = "Kitchen & Floor Staff",
            staffTitleBn = "রান্নাঘর ও ওয়েটার",
            staffRoleDefault = "Chef / Server",
            availabilityUnitEn = "Tables",
            defaultSlotDurationMinutes = 60,
            defaultCapacityPerSlot = 10,
            supportsStock = true,
            supportsOffers = true,
            supportsDelivery = true,
            supportsCapacityPerItem = true,
            unitHint = "per plate",
            setupTipEn = "Build your digital menu, toggle out-of-stock dishes anytime, and manage table reservations or food orders.",
            setupTipBn = "আপনার ডিজিটাল মেনু তৈরি করুন, খাবার শেষ হলে স্টক অফ করুন এবং টেবিল বা অর্ডার পরিচালনা করুন।",
            examplePlaceholderEn = "e.g. Chicken Biryani, Masala Dosa, Family Table (4)"
        )

        BusinessCategory.HOTEL -> CategoryBlueprint(
            category = category,
            recommendedFeatures = setOf(
                BusinessFeature.CATALOG,
                BusinessFeature.BOOKING,
                BusinessFeature.PAYMENTS,
                BusinessFeature.INVENTORY,
                BusinessFeature.STAFF,
                BusinessFeature.NOTIFICATIONS,
                BusinessFeature.REVIEWS
            ),
            defaultBookingType = SlotBookingType.ROOM_BOOKING,
            catalogTitleEn = "Rooms & Tariffs",
            catalogTitleBn = "রুম ও ভাড়া",
            itemSingularEn = "Room Type",
            itemSingularBn = "রুম",
            itemTypeCode = "ROOM",
            bookingTitleEn = "Room Reservations & Check-In",
            bookingTitleBn = "রুম বুকিং ও চেক-ইন",
            staffTitleEn = "Front Desk & Hospitality",
            staffTitleBn = "ফ্রন্ট ডেস্ক কর্মী",
            staffRoleDefault = "Receptionist",
            availabilityUnitEn = "Rooms",
            defaultSlotDurationMinutes = 60,
            defaultCapacityPerSlot = 5,
            supportsStock = true,
            supportsOffers = true,
            supportsCheckInOut = true,
            supportsCapacityPerItem = true,
            unitHint = "per night",
            setupTipEn = "Add your room categories with nightly tariff and room count. Track guest check-ins and check-outs live.",
            setupTipBn = "রুমের ধরন, প্রতি রাতের ভাড়া ও রুম সংখ্যা যোগ করুন এবং চেক-ইন/চেক-আউট পরিচালনা করুন।",
            examplePlaceholderEn = "e.g. Deluxe AC Room, Family Suite"
        )

        BusinessCategory.CLINIC, BusinessCategory.HOSPITAL, BusinessCategory.DIAGNOSTIC_CENTRE -> CategoryBlueprint(
            category = category,
            recommendedFeatures = setOf(
                BusinessFeature.CATALOG,
                BusinessFeature.BOOKING,
                BusinessFeature.QUEUE,
                BusinessFeature.STAFF,
                BusinessFeature.PAYMENTS,
                BusinessFeature.NOTIFICATIONS,
                BusinessFeature.REVIEWS
            ),
            defaultBookingType = SlotBookingType.APPOINTMENT,
            catalogTitleEn = "Consultations & Tests",
            catalogTitleBn = "কনসালটেশন ও টেস্ট",
            itemSingularEn = "Consultation",
            itemSingularBn = "কনসালটেশন",
            itemTypeCode = "SERVICE",
            bookingTitleEn = "Patient Appointments & Queue",
            bookingTitleBn = "রোগীর সিরিয়াল ও কিউ",
            staffTitleEn = "Doctors & Assistants",
            staffTitleBn = "ডাক্তার ও সহকারী",
            staffRoleDefault = "Consulting Doctor",
            availabilityUnitEn = "Appointment Slots",
            defaultSlotDurationMinutes = 15,
            defaultCapacityPerSlot = 1,
            unitHint = "per visit",
            setupTipEn = "Add doctor profiles, consultation fees, and appointment slots alongside live patient queue tokens.",
            setupTipBn = "ডাক্তারের প্রোফাইল, ভিজিট ফি এবং রোগীর অ্যাপয়েন্টমেন্ট ও সিরিয়াল যুক্ত করুন।",
            examplePlaceholderEn = "e.g. General Consultation, Dental Checkup, Blood Test"
        )

        BusinessCategory.REPAIR_CENTRE -> CategoryBlueprint(
            category = category,
            recommendedFeatures = setOf(
                BusinessFeature.CATALOG,
                BusinessFeature.BOOKING,
                BusinessFeature.STAFF,
                BusinessFeature.PAYMENTS,
                BusinessFeature.NOTIFICATIONS,
                BusinessFeature.REVIEWS
            ),
            defaultBookingType = SlotBookingType.REPAIR_SLOT,
            catalogTitleEn = "Repair Services & Pricing",
            catalogTitleBn = "মেরামত সেবা ও মূল্য",
            itemSingularEn = "Repair Service",
            itemSingularBn = "মেরামত সেবা",
            itemTypeCode = "REPAIR",
            bookingTitleEn = "Repair Slots & Tracking",
            bookingTitleBn = "রিপেয়ার স্লট ও ট্র্যাকিং",
            staffTitleEn = "Mechanics & Technicians",
            staffTitleBn = "মেকানিক ও টেকনিশিয়ান",
            staffRoleDefault = "Lead Mechanic",
            availabilityUnitEn = "Service Bays",
            defaultSlotDurationMinutes = 60,
            defaultCapacityPerSlot = 2,
            supportsOffers = true,
            unitHint = "per job",
            setupTipEn = "List vehicle or device repair packages, assign mechanics, and update repair status from Confirmed -> In Progress -> Completed.",
            setupTipBn = "মেরামত প্যাকেজ ও মূল্য যোগ করুন, মেকানিক যুক্ত করুন এবং কাজের স্ট্যাটাস আপডেট করুন।",
            examplePlaceholderEn = "e.g. Full Bike Servicing, Oil Change, AC Repair"
        )

        BusinessCategory.GYM -> CategoryBlueprint(
            category = category,
            recommendedFeatures = setOf(
                BusinessFeature.CATALOG,
                BusinessFeature.BOOKING,
                BusinessFeature.STAFF,
                BusinessFeature.PAYMENTS,
                BusinessFeature.INVENTORY,
                BusinessFeature.NOTIFICATIONS,
                BusinessFeature.REVIEWS
            ),
            defaultBookingType = SlotBookingType.CLASS_BOOKING,
            catalogTitleEn = "Membership Plans & Classes",
            catalogTitleBn = "মেম্বারশিপ প্ল্যান ও ক্লাস",
            itemSingularEn = "Plan / Class",
            itemSingularBn = "প্ল্যান / ক্লাস",
            itemTypeCode = "PLAN",
            bookingTitleEn = "Class & Batch Bookings",
            bookingTitleBn = "ক্লাস ও ব্যাচ বুকিং",
            staffTitleEn = "Trainers & Coaches",
            staffTitleBn = "ট্রেইনার ও কোচ",
            staffRoleDefault = "Fitness Trainer",
            availabilityUnitEn = "Batch Seats",
            defaultSlotDurationMinutes = 60,
            defaultCapacityPerSlot = 15,
            supportsOffers = true,
            supportsCapacityPerItem = true,
            unitHint = "per month",
            setupTipEn = "Add membership plans and group workout batches with seat capacity and personal trainers.",
            setupTipBn = "মেম্বারশিপ প্ল্যান, ব্যাচ ক্যাপাসিটি এবং ফিটনেস ট্রেইনার যুক্ত করুন।",
            examplePlaceholderEn = "e.g. Monthly Gym Pass, Morning Yoga Batch"
        )

        BusinessCategory.RETAIL_SHOP -> CategoryBlueprint(
            category = category,
            recommendedFeatures = setOf(
                BusinessFeature.CATALOG,
                BusinessFeature.BOOKING,
                BusinessFeature.PAYMENTS,
                BusinessFeature.DELIVERY,
                BusinessFeature.INVENTORY,
                BusinessFeature.NOTIFICATIONS,
                BusinessFeature.REVIEWS
            ),
            defaultBookingType = SlotBookingType.ORDER,
            catalogTitleEn = "Product Catalog & Stock",
            catalogTitleBn = "পণ্য তালিকা ও স্টক",
            itemSingularEn = "Product",
            itemSingularBn = "পণ্য",
            itemTypeCode = "PRODUCT",
            bookingTitleEn = "Customer Orders",
            bookingTitleBn = "গ্রাহকের অর্ডার",
            staffTitleEn = "Store Staff",
            staffTitleBn = "দোকান কর্মী",
            staffRoleDefault = "Store Assistant",
            availabilityUnitEn = "Stock Items",
            defaultSlotDurationMinutes = 30,
            defaultCapacityPerSlot = 20,
            supportsStock = true,
            supportsOffers = true,
            supportsDelivery = true,
            unitHint = "per pack / kg",
            setupTipEn = "Add products with regular price, offer price, and stock count. Mark items out-of-stock with one tap.",
            setupTipBn = "পণ্যের দাম, অফার মূল্য ও স্টক সংখ্যা যোগ করুন এবং এক ট্যাপেই স্টক আপডেট করুন।",
            examplePlaceholderEn = "e.g. Basmati Rice 5kg, Fresh Milk 1L"
        )

        BusinessCategory.COACHING -> CategoryBlueprint(
            category = category,
            recommendedFeatures = setOf(
                BusinessFeature.CATALOG,
                BusinessFeature.BOOKING,
                BusinessFeature.STAFF,
                BusinessFeature.PAYMENTS,
                BusinessFeature.INVENTORY,
                BusinessFeature.NOTIFICATIONS,
                BusinessFeature.REVIEWS
            ),
            defaultBookingType = SlotBookingType.ENROLLMENT,
            catalogTitleEn = "Courses & Fees",
            catalogTitleBn = "কোর্স ও ফি",
            itemSingularEn = "Course / Batch",
            itemSingularBn = "কোর্স / ব্যাচ",
            itemTypeCode = "COURSE",
            bookingTitleEn = "Seat Bookings & Enrollments",
            bookingTitleBn = "সিট বুকিং ও ভর্তি",
            staffTitleEn = "Teachers & Faculty",
            staffTitleBn = "শিক্ষক ও প্রশিক্ষক",
            staffRoleDefault = "Faculty Teacher",
            availabilityUnitEn = "Available Seats",
            defaultSlotDurationMinutes = 60,
            defaultCapacityPerSlot = 25,
            supportsStock = true,
            supportsOffers = true,
            supportsCapacityPerItem = true,
            unitHint = "per course",
            setupTipEn = "List courses with fee structure, assigned teacher, schedule, and available seats per batch.",
            setupTipBn = "কোর্সের নাম, ফি, শিক্ষক ও ব্যাচের আসন সংখ্যা যোগ করুন।",
            examplePlaceholderEn = "e.g. Class 10 Science Batch, Spoken English Course"
        )

        BusinessCategory.BANK, BusinessCategory.GOVERNMENT_CENTRE -> CategoryBlueprint(
            category = category,
            recommendedFeatures = setOf(
                BusinessFeature.CATALOG,
                BusinessFeature.QUEUE,
                BusinessFeature.BOOKING,
                BusinessFeature.STAFF,
                BusinessFeature.NOTIFICATIONS
            ),
            defaultBookingType = SlotBookingType.APPOINTMENT,
            catalogTitleEn = "Counter Services",
            catalogTitleBn = "কাউন্টার সেবা",
            itemSingularEn = "Service",
            itemSingularBn = "সেবা",
            itemTypeCode = "SERVICE",
            bookingTitleEn = "Appointments & Live Queue",
            bookingTitleBn = "অ্যাপয়েন্টমেন্ট ও কিউ",
            staffTitleEn = "Officers & Counter Staff",
            staffTitleBn = "অফিসার ও কাউন্টার কর্মী",
            staffRoleDefault = "Service Officer",
            availabilityUnitEn = "Counter Slots",
            defaultSlotDurationMinutes = 15,
            defaultCapacityPerSlot = 3,
            unitHint = "per token",
            setupTipEn = "Configure citizen/banking desk services, open daily queues, and manage counter officers.",
            setupTipBn = "কাউন্টার সেবা ও দৈনিক কিউ চালু করুন এবং কর্মী যুক্ত করুন।",
            examplePlaceholderEn = "e.g. Account KYC, Document Verification"
        )

        BusinessCategory.OTHER -> CategoryBlueprint(
            category = category,
            recommendedFeatures = setOf(
                BusinessFeature.CATALOG,
                BusinessFeature.BOOKING,
                BusinessFeature.QUEUE,
                BusinessFeature.STAFF,
                BusinessFeature.PAYMENTS,
                BusinessFeature.NOTIFICATIONS,
                BusinessFeature.REVIEWS
            ),
            defaultBookingType = SlotBookingType.APPOINTMENT,
            catalogTitleEn = "Services & Offerings",
            catalogTitleBn = "সেবা ও পণ্য",
            itemSingularEn = "Service / Item",
            itemSingularBn = "সেবা / পণ্য",
            itemTypeCode = "SERVICE",
            bookingTitleEn = "Bookings & Orders",
            bookingTitleBn = "বুকিং ও অর্ডার",
            staffTitleEn = "Team & Staff",
            staffTitleBn = "কর্মী ও টিম",
            staffRoleDefault = "Team Member",
            availabilityUnitEn = "Slots",
            defaultSlotDurationMinutes = 30,
            defaultCapacityPerSlot = 2,
            supportsStock = true,
            supportsOffers = true,
            supportsDelivery = true,
            unitHint = "per service",
            setupTipEn = "Enable only the features your business needs in Settings — add services, hours, or staff anytime.",
            setupTipBn = "সেটিংস থেকে আপনার প্রয়োজনমতো ফিচার চালু বা বন্ধ করুন এবং সেবা যোগ করুন।",
            examplePlaceholderEn = "e.g. Standard Consultation, Home Visit"
        )
    }

    fun effectiveFeaturesFor(business: Business): Set<BusinessFeature> {
        val explicit = business.enabledFeatures
            ?.mapNotNull { BusinessFeature.fromRaw(it) }
            ?.toSet()
        return if (!explicit.isNullOrEmpty()) {
            explicit
        } else {
            forCategory(business.categoryEnum()).recommendedFeatures
        }
    }

    fun hasFeature(business: Business, feature: BusinessFeature): Boolean =
        effectiveFeaturesFor(business).contains(feature)

    /**
     * Dynamically generates ONLY the relevant dashboard modules based on the
     * business's enabled features and category.
     */
    fun visibleModulesFor(business: Business): List<DashboardModule> {
        val features = effectiveFeaturesFor(business)
        return buildList {
            add(DashboardModule.OVERVIEW)
            add(DashboardModule.PROFILE)
            if (features.contains(BusinessFeature.CATALOG) || features.contains(BusinessFeature.INVENTORY)) {
                add(DashboardModule.CATALOG)
            }
            if (features.contains(BusinessFeature.BOOKING) ||
                features.contains(BusinessFeature.DELIVERY) ||
                features.contains(BusinessFeature.QUEUE)
            ) {
                add(DashboardModule.BOOKINGS)
            }
            if (features.contains(BusinessFeature.BOOKING) || features.contains(BusinessFeature.INVENTORY)) {
                add(DashboardModule.AVAILABILITY)
            }
            add(DashboardModule.WORKING_HOURS)
            if (features.contains(BusinessFeature.STAFF)) {
                add(DashboardModule.STAFF)
            }
            if (features.contains(BusinessFeature.BOOKING) ||
                features.contains(BusinessFeature.DELIVERY) ||
                features.contains(BusinessFeature.QUEUE)
            ) {
                add(DashboardModule.CUSTOMERS)
            }
            if (features.contains(BusinessFeature.REVIEWS)) {
                add(DashboardModule.REVIEWS)
            }
            if (features.contains(BusinessFeature.NOTIFICATIONS)) {
                add(DashboardModule.NOTIFICATIONS)
            }
            add(DashboardModule.REPORTS)
            add(DashboardModule.SETTINGS)
        }
    }
}

data class TimeSlotAvailability(
    val startMinute: Int,
    val endMinute: Int,
    val bookedCount: Int,
    val maxCapacity: Int,
    val isAvailable: Boolean,
    val unavailableReason: String? = null
) {
    val remainingCapacity: Int get() = (maxCapacity - bookedCount).coerceAtLeast(0)
    fun label(): String =
        "${SlotAvailabilityEngine.formatMinutes(startMinute)} - ${SlotAvailabilityEngine.formatMinutes(endMinute)}"
}

/**
 * Pure domain engine for automatic slot generation, overlap prevention,
 * staff availability filtering, and atomic Firestore slot lock key computation.
 */
object SlotAvailabilityEngine {

    const val LOCK_GRID_STEP_MINUTES = 15

    fun parseTimeToMinutes(hhmm: String, fallbackMinutes: Int = 540): Int {
        val parts = hhmm.trim().split(":")
        if (parts.size != 2) return fallbackMinutes
        val h = parts[0].toIntOrNull() ?: return fallbackMinutes
        val m = parts[1].toIntOrNull() ?: return fallbackMinutes
        if (h !in 0..23 || m !in 0..59) return fallbackMinutes
        return h * 60 + m
    }

    fun formatMinutes(totalMinutes: Int): String {
        val clamped = totalMinutes.coerceIn(0, 23 * 60 + 59)
        val h24 = clamped / 60
        val m = clamped % 60
        val amPm = if (h24 < 12) "AM" else "PM"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        return String.format(Locale.US, "%d:%02d %s", h12, m, amPm)
    }

    fun dayOfWeekCode(dateKey: String): String {
        return runCatching {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            val date = sdf.parse(dateKey) ?: return "MON"
            val cal = Calendar.getInstance().apply { time = date }
            when (cal.get(Calendar.DAY_OF_WEEK)) {
                Calendar.MONDAY -> "MON"
                Calendar.TUESDAY -> "TUE"
                Calendar.WEDNESDAY -> "WED"
                Calendar.THURSDAY -> "THU"
                Calendar.FRIDAY -> "FRI"
                Calendar.SATURDAY -> "SAT"
                Calendar.SUNDAY -> "SUN"
                else -> "MON"
            }
        }.getOrDefault("MON")
    }

    fun todayDateKey(offsetDays: Int = 0): String {
        val cal = Calendar.getInstance()
        if (offsetDays != 0) cal.add(Calendar.DAY_OF_YEAR, offsetDays)
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }

    fun hasOverlap(startA: Int, endA: Int, startB: Int, endB: Int): Boolean =
        startA < endB && startB < endA

    /**
     * Breaks any interval [startMinute, endMinute) into discrete 15-minute atomic lock buckets.
     * Prevents BOTH exact double bookings and overlapping bookings of different durations!
     */
    fun computeRequiredLockMinutes(
        startMinute: Int,
        endMinute: Int,
        stepMinutes: Int = LOCK_GRID_STEP_MINUTES
    ): List<Int> {
        val safeStep = stepMinutes.coerceAtLeast(5)
        if (endMinute <= startMinute) return emptyList()
        val firstBucket = (startMinute / safeStep) * safeStep
        val result = mutableListOf<Int>()
        var cursor = firstBucket
        while (cursor < endMinute && cursor < 1440) {
            result.add(cursor)
            cursor += safeStep
        }
        return result
    }

    fun sanitizeResourceKey(raw: String?): String {
        val cleaned = raw?.trim()?.replace(Regex("[^A-Za-z0-9_-]"), "")?.take(48)
        return if (cleaned.isNullOrBlank()) "general" else cleaned
    }

    fun buildLockId(dateKey: String, bucketMinute: Int, resourceKey: String): String =
        "${dateKey}_${bucketMinute}_${sanitizeResourceKey(resourceKey)}"

    fun generateSlots(
        business: Business,
        dateKey: String,
        bookingDurationMinutes: Int,
        staffProfile: StaffProfile?,
        resourceKey: String,
        locksById: Map<String, SlotLock>,
        maxCapacity: Int
    ): List<TimeSlotAvailability> {
        if (business.isTemporarilyClosedNow()) return emptyList()
        if (business.isHoliday(dateKey)) return emptyList()

        val dayCode = dayOfWeekCode(dateKey)
        if (!business.effectiveWorkingDays().contains(dayCode)) return emptyList()

        if (staffProfile != null) {
            if (!staffProfile.available) return emptyList()
            if (!staffProfile.effectiveWorkingDays().contains(dayCode)) return emptyList()
        }

        val bizOpen = parseTimeToMinutes(business.effectiveOpenTime(), 540)
        val bizClose = parseTimeToMinutes(business.effectiveCloseTime(), 1200)
        val windowStart = if (staffProfile != null) {
            maxOf(bizOpen, parseTimeToMinutes(staffProfile.effectiveShiftStart(), bizOpen))
        } else bizOpen
        val windowEnd = if (staffProfile != null) {
            minOf(bizClose, parseTimeToMinutes(staffProfile.effectiveShiftEnd(), bizClose))
        } else bizClose

        if (windowEnd <= windowStart) return emptyList()

        val duration = bookingDurationMinutes.coerceIn(10, 240)
        val slotStep = business.effectiveSlotDurationMinutes().coerceIn(10, 120)
        val safeCapacity = maxCapacity.coerceAtLeast(1)
        val cleanResource = sanitizeResourceKey(resourceKey)

        val slots = mutableListOf<TimeSlotAvailability>()
        var cursor = windowStart
        while (cursor + duration <= windowEnd && slots.size < 48) {
            val end = cursor + duration
            val buckets = computeRequiredLockMinutes(cursor, end)
            val peakBooked = buckets.maxOfOrNull { bucket ->
                val lockId = buildLockId(dateKey, bucket, cleanResource)
                locksById[lockId]?.bookedCount?.toInt() ?: 0
            } ?: 0
            val available = peakBooked < safeCapacity
            slots.add(
                TimeSlotAvailability(
                    startMinute = cursor,
                    endMinute = end,
                    bookedCount = peakBooked,
                    maxCapacity = safeCapacity,
                    isAvailable = available,
                    unavailableReason = if (available) null else "Fully Booked"
                )
            )
            cursor += slotStep
        }
        return slots
    }
}
