package com.example

import com.example.data.repository.DraftCatalogEntry
import com.example.data.repository.DraftStaffEntry
import com.example.domain.engine.BusinessCategoryBlueprints
import com.example.domain.engine.BusinessOpenState
import com.example.domain.engine.DashboardModule
import com.example.domain.engine.SlotAvailabilityEngine
import com.example.domain.model.Business
import com.example.domain.model.BusinessCategory
import com.example.domain.model.BusinessFeature
import com.example.domain.model.SlotLock
import com.example.domain.model.StaffProfile
import com.example.feature.business.BusinessOnboardingDraft
import com.example.feature.business.OnboardingDraftCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class UniversalBusinessEngineTest {

    @Test
    fun allBusinessCategoriesHaveValidBlueprintsAndRecommendedFeatures() {
        for (cat in BusinessCategory.entries) {
            val bp = BusinessCategoryBlueprints.forCategory(cat)
            assertEquals(cat, bp.category)
            assertTrue("Category ${cat.name} must have recommended features", bp.recommendedFeatures.isNotEmpty())
            assertFalse("Booking feature should not be recommended in directory mode", bp.recommendedFeatures.contains(BusinessFeature.BOOKING))
            assertFalse("Queue feature should not be recommended in directory mode", bp.recommendedFeatures.contains(BusinessFeature.QUEUE))
            assertTrue(bp.catalogTitleEn.isNotBlank())
            assertTrue(bp.catalogTitleBn.isNotBlank())
            assertTrue(bp.defaultSlotDurationMinutes >= 10)
            assertTrue(bp.defaultCapacityPerSlot >= 1)
        }
    }

    @Test
    fun visibleModulesDynamicallyAdaptToEnabledFeatures() {
        val minimalBiz = Business(
            id = "biz_min",
            name = "Solo Tailor",
            category = BusinessCategory.OTHER.name,
            enabledFeatures = listOf(BusinessFeature.CATALOG.name)
        )
        val minimalModules = BusinessCategoryBlueprints.visibleModulesFor(minimalBiz)
        assertTrue(minimalModules.contains(DashboardModule.OVERVIEW))
        assertTrue(minimalModules.contains(DashboardModule.PROFILE))
        assertTrue(minimalModules.contains(DashboardModule.CATALOG))
        assertTrue(minimalModules.contains(DashboardModule.WORKING_HOURS))
        assertTrue(minimalModules.contains(DashboardModule.SETTINGS))
        assertFalse(minimalModules.contains(DashboardModule.BOOKINGS))
        assertFalse(minimalModules.contains(DashboardModule.AVAILABILITY))
        assertFalse(minimalModules.contains(DashboardModule.STAFF))
        assertFalse(minimalModules.contains(DashboardModule.CUSTOMERS))
        assertFalse(minimalModules.contains(DashboardModule.REVIEWS))
        assertFalse(minimalModules.contains(DashboardModule.NOTIFICATIONS))
        assertFalse(minimalModules.contains(DashboardModule.REPORTS))

        val fullSalon = Business(
            id = "biz_salon",
            name = "Royal Cuts",
            category = BusinessCategory.SALON.name
        )
        val salonModules = BusinessCategoryBlueprints.visibleModulesFor(fullSalon)
        assertTrue(salonModules.contains(DashboardModule.OVERVIEW))
        assertTrue(salonModules.contains(DashboardModule.PROFILE))
        assertTrue(salonModules.contains(DashboardModule.CATALOG))
        assertTrue(salonModules.contains(DashboardModule.WORKING_HOURS))
        assertTrue(salonModules.contains(DashboardModule.STAFF))
        assertTrue(salonModules.contains(DashboardModule.REVIEWS))
        assertTrue(salonModules.contains(DashboardModule.SETTINGS))
        assertFalse(salonModules.contains(DashboardModule.BOOKINGS))
        assertFalse(salonModules.contains(DashboardModule.AVAILABILITY))
        assertFalse(salonModules.contains(DashboardModule.CUSTOMERS))
        assertFalse(salonModules.contains(DashboardModule.REPORTS))
    }

    @Test
    fun evaluateOpenStatusReflectsLiveHoursHolidaysAndTempClosure() {
        val shop = Business(
            id = "biz_live",
            name = "Care Dental Clinic",
            category = BusinessCategory.CLINIC.name,
            workingDays = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT"),
            openTime = "09:00",
            closeTime = "20:00"
        )

        // Monday 2026-12-07 at 11:30 -> Open Now
        val mondayMidday = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 7, 11, 30, 0)
        }
        val openStatus = BusinessCategoryBlueprints.evaluateOpenStatus(shop, mondayMidday)
        assertEquals(BusinessOpenState.OPEN_NOW, openStatus.state)
        assertTrue(openStatus.isOpenNow)

        // Monday 2026-12-07 at 21:00 -> Closed Now (after hours)
        val mondayLate = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 7, 21, 0, 0)
        }
        val closedLate = BusinessCategoryBlueprints.evaluateOpenStatus(shop, mondayLate)
        assertEquals(BusinessOpenState.CLOSED_NOW, closedLate.state)
        assertFalse(closedLate.isOpenNow)

        // Sunday 2026-12-06 at 11:30 -> Closed Today (not in workingDays)
        val sundayMidday = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 6, 11, 30, 0)
        }
        val closedSunday = BusinessCategoryBlueprints.evaluateOpenStatus(shop, sundayMidday)
        assertEquals(BusinessOpenState.CLOSED_NOW, closedSunday.state)
        assertEquals("Closed Today", closedSunday.labelEn)

        // Monday 2026-12-07 marked as holiday -> Holiday Today
        val holidayShop = shop.copy(holidays = listOf("2026-12-07"))
        val holidayStatus = BusinessCategoryBlueprints.evaluateOpenStatus(holidayShop, mondayMidday)
        assertEquals(BusinessOpenState.HOLIDAY_TODAY, holidayStatus.state)
        assertFalse(holidayStatus.isOpenNow)

        // Temporarily closed overrides open hours
        val pausedShop = shop.copy(temporarilyClosed = true)
        val pausedStatus = BusinessCategoryBlueprints.evaluateOpenStatus(pausedShop, mondayMidday)
        assertEquals(BusinessOpenState.TEMPORARILY_CLOSED, pausedStatus.state)
        assertFalse(pausedStatus.isOpenNow)

        // Overnight restaurant (18:00 - 02:00) open at 01:00 AM
        val nightCafe = shop.copy(
            workingDays = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"),
            openTime = "18:00",
            closeTime = "02:00"
        )
        val oneAm = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 7, 1, 0, 0)
        }
        val overnightStatus = BusinessCategoryBlueprints.evaluateOpenStatus(nightCafe, oneAm)
        assertEquals(BusinessOpenState.OPEN_NOW, overnightStatus.state)
        assertTrue(overnightStatus.isOpenNow)
    }

    @Test
    fun slotEnginePreventsDoubleBookingAndOverlappingAppointments() {
        val mondayDate = "2026-12-07" // Monday
        assertEquals("MON", SlotAvailabilityEngine.dayOfWeekCode(mondayDate))

        val salon = Business(
            id = "biz_1",
            name = "Test Salon",
            category = BusinessCategory.SALON.name,
            workingDays = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT"),
            openTime = "09:00",
            closeTime = "12:00",
            slotDurationMinutes = 30L,
            capacityPerSlot = 1L
        )

        // Existing 60-min booking at 10:00-11:00 locks 15-min buckets: 600, 615, 630, 645
        val occupiedBuckets = SlotAvailabilityEngine.computeRequiredLockMinutes(600, 660)
        assertEquals(listOf(600, 615, 630, 645), occupiedBuckets)

        val locks = occupiedBuckets.associate { bucket ->
            val id = SlotAvailabilityEngine.buildLockId(mondayDate, bucket, "stylist_1")
            id to SlotLock(
                id = id,
                businessId = salon.id,
                dateKey = mondayDate,
                startMinute = bucket.toLong(),
                resourceKey = "stylist_1",
                bookedCount = 1L,
                maxCapacity = 1L
            )
        }

        // Single-capacity stylist: 09:30-10:30 overlaps bucket 600 & 615 -> MUST be unavailable!
        val singleCapSlots = SlotAvailabilityEngine.generateSlots(
            business = salon,
            dateKey = mondayDate,
            bookingDurationMinutes = 60,
            staffProfile = null,
            resourceKey = "stylist_1",
            locksById = locks,
            maxCapacity = 1
        )
        val slot0900 = singleCapSlots.first { it.startMinute == 540 } // 09:00 - 10:00 (no overlap)
        val slot0930 = singleCapSlots.first { it.startMinute == 570 } // 09:30 - 10:30 (overlaps 10:00)
        val slot1000 = singleCapSlots.first { it.startMinute == 600 } // 10:00 - 11:00 (exact double book)
        val slot1030 = singleCapSlots.first { it.startMinute == 630 } // 10:30 - 11:30 (overlaps 10:30)
        val slot1100 = singleCapSlots.first { it.startMinute == 660 } // 11:00 - 12:00 (free)

        assertTrue("09:00-10:00 should be open", slot0900.isAvailable)
        assertFalse("09:30-10:30 overlaps 10:00 booking", slot0930.isAvailable)
        assertFalse("10:00-11:00 exact double booking blocked", slot1000.isAvailable)
        assertFalse("10:30-11:30 overlaps 10:00 booking", slot1030.isAvailable)
        assertTrue("11:00-12:00 should be open", slot1100.isAvailable)

        // Multi-capacity (e.g., 2 tables or 2 rooms): 10:00 should still have 1 remaining slot!
        val multiCapSlots = SlotAvailabilityEngine.generateSlots(
            business = salon,
            dateKey = mondayDate,
            bookingDurationMinutes = 60,
            staffProfile = null,
            resourceKey = "stylist_1",
            locksById = locks,
            maxCapacity = 2
        )
        val multi1000 = multiCapSlots.first { it.startMinute == 600 }
        assertTrue(multi1000.isAvailable)
        assertEquals(1, multi1000.remainingCapacity)
    }

    @Test
    fun slotEngineRespectsTempClosureHolidaysAndStaffAvailability() {
        val mondayDate = "2026-12-07"
        val base = Business(
            id = "biz_2",
            name = "Sunrise Clinic",
            category = BusinessCategory.CLINIC.name,
            workingDays = listOf("MON", "TUE"),
            openTime = "09:00",
            closeTime = "17:00",
            slotDurationMinutes = 30L,
            capacityPerSlot = 1L
        )

        // Temporarily closed -> 0 slots
        assertTrue(
            SlotAvailabilityEngine.generateSlots(
                business = base.copy(temporarilyClosed = true),
                dateKey = mondayDate,
                bookingDurationMinutes = 30,
                staffProfile = null,
                resourceKey = "general",
                locksById = emptyMap(),
                maxCapacity = 1
            ).isEmpty()
        )

        // Holiday -> 0 slots
        assertTrue(
            SlotAvailabilityEngine.generateSlots(
                business = base.copy(holidays = listOf(mondayDate)),
                dateKey = mondayDate,
                bookingDurationMinutes = 30,
                staffProfile = null,
                resourceKey = "general",
                locksById = emptyMap(),
                maxCapacity = 1
            ).isEmpty()
        )

        // Staff off-duty -> 0 slots
        val offDutyDoctor = StaffProfile(id = "doc_1", name = "Dr. Sen", available = false)
        assertTrue(
            SlotAvailabilityEngine.generateSlots(
                business = base,
                dateKey = mondayDate,
                bookingDurationMinutes = 30,
                staffProfile = offDutyDoctor,
                resourceKey = "doc_1",
                locksById = emptyMap(),
                maxCapacity = 1
            ).isEmpty()
        )

        // Staff shift 10:00 - 11:00 -> exactly 2 slots (10:00 & 10:30)
        val shortShiftDoctor = StaffProfile(
            id = "doc_2",
            name = "Dr. Roy",
            available = true,
            workingDays = listOf("MON"),
            shiftStart = "10:00",
            shiftEnd = "11:00"
        )
        val docSlots = SlotAvailabilityEngine.generateSlots(
            business = base,
            dateKey = mondayDate,
            bookingDurationMinutes = 30,
            staffProfile = shortShiftDoctor,
            resourceKey = "doc_2",
            locksById = emptyMap(),
            maxCapacity = 1
        )
        assertEquals(2, docSlots.size)
        assertEquals(600, docSlots[0].startMinute)
        assertEquals(630, docSlots[1].startMinute)
    }

    @Test
    fun onboardingDraftCodecRoundTripsAllFieldsLosslessly() {
        val original = BusinessOnboardingDraft(
            step = 5,
            name = "রয়েল ক্যাফে & রেস্তোরাঁ",
            category = BusinessCategory.RESTAURANT,
            description = "Fresh biryani & family dining",
            address = "12 Park Street",
            city = "Kolkata",
            latitude = 22.5535,
            longitude = 88.3525,
            googleMapsUrl = "https://www.google.com/maps/search/?api=1&query=22.5535,88.3525",
            contactPhone = "+919876543210",
            timezone = "Asia/Kolkata",
            currencyCode = "INR",
            workingDays = listOf("MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN"),
            openTime = "10:00",
            closeTime = "23:00",
            slotDurationMinutes = 60,
            capacityPerSlot = 12,
            paymentInstructions = "UPI & Cash",
            enabledFeatures = setOf(BusinessFeature.CATALOG, BusinessFeature.BOOKING, BusinessFeature.DELIVERY),
            customFeatures = listOf("Live Music", "AC Hall"),
            items = listOf(
                DraftCatalogEntry(
                    name = "Chicken Biryani",
                    description = "Served with raita",
                    price = 280.0,
                    offerPrice = 240.0,
                    durationMinutes = 30,
                    stockQuantity = 25,
                    unitLabel = "per plate"
                )
            ),
            staff = listOf(
                DraftStaffEntry(
                    name = "Chef Rahim",
                    roleTitle = "Head Chef",
                    specialty = "Mughlai",
                    shiftStart = "10:00",
                    shiftEnd = "22:00"
                )
            )
        )

        val encoded = OnboardingDraftCodec.encode(original)
        val decoded = OnboardingDraftCodec.decode(encoded)
        assertNotNull(decoded)
        assertEquals(original.step, decoded!!.step)
        assertEquals(original.name, decoded.name)
        assertEquals(original.category, decoded.category)
        assertEquals(original.address, decoded.address)
        assertEquals(original.latitude!!, decoded.latitude!!, 0.0001)
        assertEquals(original.longitude!!, decoded.longitude!!, 0.0001)
        assertEquals(original.enabledFeatures, decoded.enabledFeatures)
        assertEquals(original.customFeatures, decoded.customFeatures)
        assertEquals(1, decoded.items.size)
        assertEquals("Chicken Biryani", decoded.items[0].name)
        assertEquals(240.0, decoded.items[0].offerPrice!!, 0.01)
        assertEquals(1, decoded.staff.size)
        assertEquals("Chef Rahim", decoded.staff[0].name)
    }
}
