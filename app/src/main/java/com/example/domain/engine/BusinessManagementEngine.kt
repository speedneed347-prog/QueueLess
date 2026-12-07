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

enum class BusinessOpenState {
    OPEN_NOW,
    CLOSED_NOW,
    HOLIDAY_TODAY,
    TEMPORARILY_CLOSED
}

data class BusinessOpenStatus(
    val state: BusinessOpenState,
    val labelEn: String,
    val labelBn: String,
    val detailEn: String,
    val detailBn: String
) {
    val isOpenNow: Boolean get() = state == BusinessOpenState.OPEN_NOW
}

object BusinessCategoryBlueprints {

    val allWeekDays: List<String> = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN")

    /**
     * Evaluates whether a shop/service is open RIGHT NOW based on:
     * 1) Owner's 1-tap Temporarily Closed toggle
     * 2) Today's date in configured holidays
     * 3) Configured working days (MON..SUN)
     * 4) Current time between opening and closing hours
     */
    fun evaluateOpenStatus(
        business: Business,
        nowCalendar: Calendar = Calendar.getInstance()
    ): BusinessOpenStatus {
        val openFormatted = SlotAvailabilityEngine.formatMinutes(
            SlotAvailabilityEngine.parseTimeToMinutes(business.effectiveOpenTime(), 540)
        )
        val closeFormatted = SlotAvailabilityEngine.formatMinutes(
            SlotAvailabilityEngine.parseTimeToMinutes(business.effectiveCloseTime(), 1200)
        )

        if (business.isTemporarilyClosedNow()) {
            return BusinessOpenStatus(
                state = BusinessOpenState.TEMPORARILY_CLOSED,
                labelEn = "Temporarily Closed",
                labelBn = "সাময়িকভাবে বন্ধ",
                detailEn = "Owner has temporarily paused service",
                detailBn = "মালিক সাময়িকভাবে সেবা বন্ধ রেখেছেন"
            )
        }

        val todayKey = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(nowCalendar.time)
        if (business.isHoliday(todayKey)) {
            return BusinessOpenStatus(
                state = BusinessOpenState.HOLIDAY_TODAY,
                labelEn = "Holiday Today",
                labelBn = "আজ ছুটি",
                detailEn = "Closed for holiday today",
                detailBn = "আজ ছুটির দিন হিসেবে বন্ধ আছে"
            )
        }

        val dayCode = when (nowCalendar.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> "MON"
            Calendar.TUESDAY -> "TUE"
            Calendar.WEDNESDAY -> "WED"
            Calendar.THURSDAY -> "THU"
            Calendar.FRIDAY -> "FRI"
            Calendar.SATURDAY -> "SAT"
            Calendar.SUNDAY -> "SUN"
            else -> "MON"
        }
        if (!business.effectiveWorkingDays().contains(dayCode)) {
            return BusinessOpenStatus(
                state = BusinessOpenState.CLOSED_NOW,
                labelEn = "Closed Today",
                labelBn = "আজ বন্ধ",
                detailEn = "Open on ${business.effectiveWorkingDays().joinToString(", ")}",
                detailBn = "খোলা থাকে: ${business.effectiveWorkingDays().joinToString(", ")}"
            )
        }

        val nowMinutes = nowCalendar.get(Calendar.HOUR_OF_DAY) * 60 + nowCalendar.get(Calendar.MINUTE)
        val openMinutes = SlotAvailabilityEngine.parseTimeToMinutes(business.effectiveOpenTime(), 540)
        val closeMinutes = SlotAvailabilityEngine.parseTimeToMinutes(business.effectiveCloseTime(), 1200)

        val isWithinHours = if (closeMinutes > openMinutes) {
            nowMinutes in openMinutes until closeMinutes
        } else {
            // Supports overnight businesses (e.g. 18:00 - 02:00)
            nowMinutes >= openMinutes || nowMinutes < closeMinutes
        }

        return if (isWithinHours) {
            BusinessOpenStatus(
                state = BusinessOpenState.OPEN_NOW,
                labelEn = "Open Now",
                labelBn = "এখন খোলা আছে",
                detailEn = "Open until $closeFormatted",
                detailBn = "$closeFormatted পর্যন্ত খোলা থাকবে"
            )
        } else {
            BusinessOpenStatus(
                state = BusinessOpenState.CLOSED_NOW,
                labelEn = "Closed Now",
                labelBn = "এখন বন্ধ",
                detailEn = "Hours: $openFormatted - $closeFormatted",
                detailBn = "সময়: $openFormatted - $closeFormatted"
            )
        }
    }

    fun forCategory(category: BusinessCategory): CategoryBlueprint = when (category) {
        BusinessCategory.SALON -> CategoryBlueprint(
            category = category,
            recommendedFeatures = setOf(
                BusinessFeature.CATALOG,
                BusinessFeature.STAFF,
                BusinessFeature.PAYMENTS,
                BusinessFeature.REVIEWS
            ),
            defaultBookingType = SlotBookingType.APPOINTMENT,
            catalogTitleEn = "Services & Pricing",
            catalogTitleBn = "সেবা ও মূল্য",
            itemSingularEn = "Service",
            itemSingularBn = "সেবা",
            itemTypeCode = "SERVICE",
            bookingTitleEn = "Services & Hours",
            bookingTitleBn = "সেবা ও সময়",
            staffTitleEn = "Stylists & Barbers",
            staffTitleBn = "স্টাইলিস্ট ও কর্মী",
            staffRoleDefault = "Senior Stylist",
            availabilityUnitEn = "Chairs",
            defaultSlotDurationMinutes = 30,
            defaultCapacityPerSlot = 2,
            supportsOffers = true,
            unitHint = "per service",
            setupTipEn = "List your haircut & grooming services with pricing and add your stylists so customers know who is available before visiting.",
            setupTipBn = "চুল কাটা বা গ্রুমিং সেবার মূল্য যোগ করুন এবং স্টাইলিস্টদের তালিকা যুক্ত করুন যাতে গ্রাহকরা আসার আগে সব তথ্য দেখতে পারেন।",
            examplePlaceholderEn = "e.g. Haircut & Styling, Beard Trim"
        )

        BusinessCategory.RESTAURANT -> CategoryBlueprint(
            category = category,
            recommendedFeatures = setOf(
                BusinessFeature.CATALOG,
                BusinessFeature.INVENTORY,
                BusinessFeature.STAFF,
                BusinessFeature.PAYMENTS,
                BusinessFeature.REVIEWS
            ),
            defaultBookingType = SlotBookingType.TABLE_RESERVATION,
            catalogTitleEn = "Digital Menu",
            catalogTitleBn = "ডিজিটাল মেনু",
            itemSingularEn = "Menu Item",
            itemSingularBn = "খাবার আইটেম",
            itemTypeCode = "MENU_ITEM",
            bookingTitleEn = "Menu & Hours",
            bookingTitleBn = "মেনু ও সময়",
            staffTitleEn = "Chefs & Staff",
            staffTitleBn = "শেফ ও কর্মী",
            staffRoleDefault = "Chef / Server",
            availabilityUnitEn = "Tables",
            defaultSlotDurationMinutes = 60,
            defaultCapacityPerSlot = 10,
            supportsStock = true,
            supportsOffers = true,
            supportsDelivery = true,
            supportsCapacityPerItem = true,
            unitHint = "per plate",
            setupTipEn = "Share your live digital menu, prices, and mark dishes available or out-of-stock anytime.",
            setupTipBn = "আপনার ডিজিটাল মেনু ও দাম দেখান এবং কোনো খাবার শেষ হলে এক ট্যাপে স্টক বন্ধ করুন।",
            examplePlaceholderEn = "e.g. Chicken Biryani, Masala Dosa, Veg Thali"
        )

        BusinessCategory.HOTEL -> CategoryBlueprint(
            category = category,
            recommendedFeatures = setOf(
                BusinessFeature.CATALOG,
                BusinessFeature.INVENTORY,
                BusinessFeature.STAFF,
                BusinessFeature.PAYMENTS,
                BusinessFeature.REVIEWS
            ),
            defaultBookingType = SlotBookingType.ROOM_BOOKING,
            catalogTitleEn = "Rooms & Tariffs",
            catalogTitleBn = "রুম ও ভাড়া",
            itemSingularEn = "Room Type",
            itemSingularBn = "রুম",
            itemTypeCode = "ROOM",
            bookingTitleEn = "Rooms & Details",
            bookingTitleBn = "রুম ও তথ্য",
            staffTitleEn = "Front Desk & Staff",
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
            setupTipEn = "Show room categories, nightly tariff, and live room availability so guests can inspect details and call or visit.",
            setupTipBn = "রুমের ধরন, প্রতি রাতের ভাড়া ও রুম ফাঁকা আছে কিনা তা দেখান।",
            examplePlaceholderEn = "e.g. Deluxe AC Room, Family Suite"
        )

        BusinessCategory.CLINIC, BusinessCategory.HOSPITAL, BusinessCategory.DIAGNOSTIC_CENTRE -> CategoryBlueprint(
            category = category,
            recommendedFeatures = setOf(
                BusinessFeature.CATALOG,
                BusinessFeature.STAFF,
                BusinessFeature.PAYMENTS,
                BusinessFeature.REVIEWS
            ),
            defaultBookingType = SlotBookingType.APPOINTMENT,
            catalogTitleEn = "Consultations & Tests",
            catalogTitleBn = "কনসালটেশন ও টেস্ট",
            itemSingularEn = "Service / Test",
            itemSingularBn = "সেবা / টেস্ট",
            itemTypeCode = "SERVICE",
            bookingTitleEn = "Services & Doctors",
            bookingTitleBn = "সেবা ও ডাক্তার",
            staffTitleEn = "Doctors & Specialists",
            staffTitleBn = "ডাক্তার ও বিশেষজ্ঞ",
            staffRoleDefault = "Consulting Doctor",
            availabilityUnitEn = "Chambers",
            defaultSlotDurationMinutes = 15,
            defaultCapacityPerSlot = 1,
            unitHint = "per visit",
            setupTipEn = "List available doctors with specialty & visiting hours, plus consultation fees and lab tests.",
            setupTipBn = "উপস্থিত ডাক্তারদের নাম, বিশেষত্ব, বসার সময় এবং ভিজিট ফি বা টেস্টের তালিকা যুক্ত করুন।",
            examplePlaceholderEn = "e.g. General Consultation, Dental Checkup, Blood Test"
        )

        BusinessCategory.REPAIR_CENTRE -> CategoryBlueprint(
            category = category,
            recommendedFeatures = setOf(
                BusinessFeature.CATALOG,
                BusinessFeature.STAFF,
                BusinessFeature.PAYMENTS,
                BusinessFeature.REVIEWS
            ),
            defaultBookingType = SlotBookingType.REPAIR_SLOT,
            catalogTitleEn = "Repair Services & Pricing",
            catalogTitleBn = "মেরামত সেবা ও মূল্য",
            itemSingularEn = "Repair Service",
            itemSingularBn = "মেরামত সেবা",
            itemTypeCode = "REPAIR",
            bookingTitleEn = "Repairs & Mechanics",
            bookingTitleBn = "মেরামত ও মেকানিক",
            staffTitleEn = "Mechanics & Technicians",
            staffTitleBn = "মেকানিক ও টেকনিশিয়ান",
            staffRoleDefault = "Lead Mechanic",
            availabilityUnitEn = "Service Bays",
            defaultSlotDurationMinutes = 60,
            defaultCapacityPerSlot = 2,
            supportsOffers = true,
            unitHint = "per job",
            setupTipEn = "Show repair services, estimated rates, and your available mechanics so customers can head straight to your workshop.",
            setupTipBn = "মেরামত সেবা, আনুমানিক খরচ এবং উপস্থিত মেকানিকদের তথ্য দেখান।",
            examplePlaceholderEn = "e.g. Full Bike Servicing, Oil Change, AC Repair"
        )

        BusinessCategory.GYM -> CategoryBlueprint(
            category = category,
            recommendedFeatures = setOf(
                BusinessFeature.CATALOG,
                BusinessFeature.STAFF,
                BusinessFeature.PAYMENTS,
                BusinessFeature.REVIEWS
            ),
            defaultBookingType = SlotBookingType.CLASS_BOOKING,
            catalogTitleEn = "Membership Plans & Classes",
            catalogTitleBn = "মেম্বারশিপ প্ল্যান ও ক্লাস",
            itemSingularEn = "Plan / Class",
            itemSingularBn = "প্ল্যান / ক্লাস",
            itemTypeCode = "PLAN",
            bookingTitleEn = "Plans & Trainers",
            bookingTitleBn = "প্ল্যান ও ট্রেইনার",
            staffTitleEn = "Trainers & Coaches",
            staffTitleBn = "ট্রেইনার ও কোচ",
            staffRoleDefault = "Fitness Trainer",
            availabilityUnitEn = "Batch Seats",
            defaultSlotDurationMinutes = 60,
            defaultCapacityPerSlot = 15,
            supportsOffers = true,
            supportsCapacityPerItem = true,
            unitHint = "per month",
            setupTipEn = "Share membership fees, workout programs, and trainer profiles with shift timings.",
            setupTipBn = "মেম্বারশিপ ফি, ব্যাচ ও ট্রেইনারদের তথ্য যুক্ত করুন।",
            examplePlaceholderEn = "e.g. Monthly Gym Pass, Morning Yoga Batch"
        )

        BusinessCategory.RETAIL_SHOP -> CategoryBlueprint(
            category = category,
            recommendedFeatures = setOf(
                BusinessFeature.CATALOG,
                BusinessFeature.INVENTORY,
                BusinessFeature.PAYMENTS,
                BusinessFeature.REVIEWS
            ),
            defaultBookingType = SlotBookingType.ORDER,
            catalogTitleEn = "Product Catalog & Stock",
            catalogTitleBn = "পণ্য তালিকা ও স্টক",
            itemSingularEn = "Product",
            itemSingularBn = "পণ্য",
            itemTypeCode = "PRODUCT",
            bookingTitleEn = "Products & Offers",
            bookingTitleBn = "পণ্য ও অফার",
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
            setupTipEn = "List products with price, offers, and live in-stock / out-of-stock status so nearby shoppers know what is available.",
            setupTipBn = "পণ্যের দাম, অফার এবং স্টকে আছে কিনা তা দেখান যাতে কাছের গ্রাহকরা সরাসরি আসতে পারেন।",
            examplePlaceholderEn = "e.g. Basmati Rice 5kg, Fresh Milk 1L"
        )

        BusinessCategory.COACHING -> CategoryBlueprint(
            category = category,
            recommendedFeatures = setOf(
                BusinessFeature.CATALOG,
                BusinessFeature.STAFF,
                BusinessFeature.PAYMENTS,
                BusinessFeature.REVIEWS
            ),
            defaultBookingType = SlotBookingType.ENROLLMENT,
            catalogTitleEn = "Courses & Fees",
            catalogTitleBn = "কোর্স ও ফি",
            itemSingularEn = "Course / Batch",
            itemSingularBn = "কোর্স / ব্যাচ",
            itemTypeCode = "COURSE",
            bookingTitleEn = "Courses & Teachers",
            bookingTitleBn = "কোর্স ও শিক্ষক",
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
            setupTipEn = "List courses with fee structure, assigned teachers, and open batch details.",
            setupTipBn = "কোর্সের নাম, ফি, শিক্ষক ও ব্যাচের তথ্য যোগ করুন।",
            examplePlaceholderEn = "e.g. Class 10 Science Batch, Spoken English Course"
        )

        BusinessCategory.BANK, BusinessCategory.GOVERNMENT_CENTRE -> CategoryBlueprint(
            category = category,
            recommendedFeatures = setOf(
                BusinessFeature.CATALOG,
                BusinessFeature.STAFF,
                BusinessFeature.REVIEWS
            ),
            defaultBookingType = SlotBookingType.APPOINTMENT,
            catalogTitleEn = "Available Services",
            catalogTitleBn = "উপলব্ধ সেবাসমূহ",
            itemSingularEn = "Service",
            itemSingularBn = "সেবা",
            itemTypeCode = "SERVICE",
            bookingTitleEn = "Services & Officers",
            bookingTitleBn = "সেবা ও অফিসার",
            staffTitleEn = "Officers & Desk Staff",
            staffTitleBn = "অফিসার ও কাউন্টার কর্মী",
            staffRoleDefault = "Service Officer",
            availabilityUnitEn = "Desks",
            defaultSlotDurationMinutes = 15,
            defaultCapacityPerSlot = 3,
            unitHint = "service",
            setupTipEn = "List citizen or banking services, working hours, and desk officers available today.",
            setupTipBn = "উপলব্ধ সেবা, কাজের সময় এবং দায়িত্বরত অফিসারদের তালিকা যুক্ত করুন।",
            examplePlaceholderEn = "e.g. Account KYC, Document Verification"
        )

        BusinessCategory.OTHER -> CategoryBlueprint(
            category = category,
            recommendedFeatures = setOf(
                BusinessFeature.CATALOG,
                BusinessFeature.STAFF,
                BusinessFeature.PAYMENTS,
                BusinessFeature.REVIEWS
            ),
            defaultBookingType = SlotBookingType.APPOINTMENT,
            catalogTitleEn = "Services & Offerings",
            catalogTitleBn = "সেবা ও পণ্য",
            itemSingularEn = "Service / Item",
            itemSingularBn = "সেবা / পণ্য",
            itemTypeCode = "SERVICE",
            bookingTitleEn = "Services & Details",
            bookingTitleBn = "সেবা ও বিবরণ",
            staffTitleEn = "Team & Members",
            staffTitleBn = "কর্মী ও সদস্যবৃন্দ",
            staffRoleDefault = "Service Member",
            availabilityUnitEn = "Units",
            defaultSlotDurationMinutes = 30,
            defaultCapacityPerSlot = 2,
            supportsStock = true,
            supportsOffers = true,
            supportsDelivery = true,
            unitHint = "per service",
            setupTipEn = "Keep your open status, service list, and team members up to date so nearby customers can find and visit you easily.",
            setupTipBn = "দোকান খোলা আছে কিনা, কী কী সেবা দিচ্ছেন এবং কর্মীদের তালিকা আপডেট রাখুন।",
            examplePlaceholderEn = "e.g. Standard Service, Home Visit"
        )
    }

    fun effectiveFeaturesFor(business: Business): Set<BusinessFeature> {
        val explicit = business.enabledFeatures
            ?.mapNotNull { BusinessFeature.fromRaw(it) }
            ?.filter { it != BusinessFeature.BOOKING && it != BusinessFeature.QUEUE }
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
     * Dynamically generates clean shop/service directory management modules
     * with ZERO slot-booking or appointment clutter.
     */
    fun visibleModulesFor(business: Business): List<DashboardModule> {
        val features = effectiveFeaturesFor(business)
        return buildList {
            add(DashboardModule.OVERVIEW)
            add(DashboardModule.PROFILE)
            if (features.contains(BusinessFeature.CATALOG) || features.contains(BusinessFeature.INVENTORY)) {
                add(DashboardModule.CATALOG)
            }
            add(DashboardModule.WORKING_HOURS)
            if (features.contains(BusinessFeature.STAFF)) {
                add(DashboardModule.STAFF)
            }
            if (features.contains(BusinessFeature.REVIEWS)) {
                add(DashboardModule.REVIEWS)
            }
            if (features.contains(BusinessFeature.NOTIFICATIONS)) {
                add(DashboardModule.NOTIFICATIONS)
            }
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
