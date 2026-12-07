package com.example.feature.customer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.common.AppLanguage
import com.example.core.designsystem.StatusPill
import com.example.core.designsystem.StatusTone
import com.example.domain.engine.BusinessCategoryBlueprints
import com.example.domain.engine.SlotAvailabilityEngine
import com.example.domain.engine.TimeSlotAvailability
import com.example.domain.model.Business
import com.example.domain.model.BusinessCategory
import com.example.domain.model.BusinessFeature
import com.example.domain.model.DeliveryMode
import com.example.domain.model.ServiceItem
import com.example.domain.model.SlotBooking
import com.example.domain.model.StaffProfile
import com.example.feature.session.SessionViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerBookingDialog(
    business: Business,
    service: ServiceItem,
    language: AppLanguage,
    isOnline: Boolean,
    sessionViewModel: SessionViewModel,
    onDismiss: () -> Unit
) {
    val isBn = language == AppLanguage.BENGALI
    val blueprint = remember(business.category) { BusinessCategoryBlueprints.forCategory(business.categoryEnum()) }
    val hasStaff = BusinessCategoryBlueprints.hasFeature(business, BusinessFeature.STAFF)
    val hasDelivery = BusinessCategoryBlueprints.hasFeature(business, BusinessFeature.DELIVERY)
    val currency = business.effectiveCurrencySymbol()

    val staffList by remember(business.id) {
        sessionViewModel.observeCustomerStaffProfiles(business.id)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val upcomingDates = remember { (0..6).map { SlotAvailabilityEngine.todayDateKey(it) } }
    var selectedDate by remember { mutableStateOf(upcomingDates.first()) }
    var checkOutDate by remember {
        mutableStateOf(if (business.categoryEnum() == BusinessCategory.HOTEL) SlotAvailabilityEngine.todayDateKey(1) else null)
    }
    var selectedStaff by remember { mutableStateOf<StaffProfile?>(null) }
    var selectedSlot by remember { mutableStateOf<TimeSlotAvailability?>(null) }
    var quantity by remember { mutableIntStateOf(1) }
    var deliveryMode by remember { mutableStateOf(DeliveryMode.IN_STORE) }
    var deliveryAddress by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var submitting by remember { mutableStateOf(false) }

    val locks by remember(business.id, selectedDate) {
        sessionViewModel.observeBusinessSlotLocks(business.id, selectedDate)
    }.collectAsStateWithLifecycle(initialValue = emptyMap())

    val resourceKey = selectedStaff?.id ?: service.id
    val maxCap = remember(selectedStaff, service.capacity, business.capacityPerSlot) {
        if (selectedStaff != null) 1
        else (service.capacity?.toInt() ?: business.effectiveCapacityPerSlot()).coerceAtLeast(1)
    }

    val slots = remember(business, selectedDate, service.estimatedDurationMinutes, selectedStaff, locks, maxCap) {
        SlotAvailabilityEngine.generateSlots(
            business = business,
            dateKey = selectedDate,
            bookingDurationMinutes = service.estimatedDurationMinutes.toInt().coerceIn(10, 240),
            staffProfile = selectedStaff,
            resourceKey = resourceKey,
            locksById = locks,
            maxCapacity = maxCap
        )
    }

    LaunchedEffect(slots) {
        if (selectedSlot != null && slots.none { it.startMinute == selectedSlot?.startMinute && it.isAvailable }) {
            selectedSlot = null
        }
    }

    val maxAllowedQty = minOf(
        selectedSlot?.remainingCapacity ?: maxCap,
        service.stockQuantity?.toInt()?.coerceAtLeast(1) ?: 20,
        20
    ).coerceAtLeast(1)
    if (quantity > maxAllowedQty) quantity = maxAllowedQty

    val unitPrice = service.effectivePrice()
    val totalPrice = unitPrice * quantity

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(service.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "${business.name} • ${if (isBn) blueprint.defaultBookingType.bengaliLabel else blueprint.defaultBookingType.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Text(if (isBn) "তারিখ নির্বাচন করুন" else "Select Date", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(4.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(upcomingDates) { dateKey ->
                            val dayCode = SlotAvailabilityEngine.dayOfWeekCode(dateKey)
                            val closed = business.isHoliday(dateKey) || !business.effectiveWorkingDays().contains(dayCode)
                            FilterChip(
                                selected = selectedDate == dateKey,
                                onClick = {
                                    selectedDate = dateKey
                                    selectedSlot = null
                                },
                                label = { Text(if (closed) "$dayCode (Closed)" else "$dayCode ${dateKey.takeLast(5)}") }
                            )
                        }
                    }
                }

                if (business.categoryEnum() == BusinessCategory.HOTEL) {
                    item {
                        OutlinedTextField(
                            value = checkOutDate.orEmpty(),
                            onValueChange = { checkOutDate = it.take(10) },
                            label = { Text("Check-Out Date (YYYY-MM-DD)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                if (hasStaff && staffList.isNotEmpty()) {
                    item {
                        Text(
                            if (isBn) "${blueprint.staffTitleBn} নির্বাচন (ঐচ্ছিক)" else "Choose ${blueprint.staffRoleDefault} (Optional)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(
                                    selected = selectedStaff == null,
                                    onClick = { selectedStaff = null; selectedSlot = null },
                                    label = { Text("Any Available") }
                                )
                            }
                            items(staffList, key = { it.id }) { sp ->
                                FilterChip(
                                    selected = selectedStaff?.id == sp.id,
                                    onClick = { selectedStaff = sp; selectedSlot = null },
                                    label = { Text(sp.name) }
                                )
                            }
                        }
                    }
                }

                item {
                    Text(
                        if (isBn) "ফাঁকা সময় (স্লট) নির্বাচন করুন *" else "Select Available Time Slot *",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    if (slots.isEmpty()) {
                        Text(
                            text = if (business.isTemporarilyClosedNow()) "Business is temporarily closed."
                            else "No open slots on $selectedDate. Please pick another date.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            slots.forEach { slot ->
                                val isPicked = selectedSlot?.startMinute == slot.startMinute
                                FilterChip(
                                    selected = isPicked,
                                    enabled = slot.isAvailable,
                                    onClick = { selectedSlot = slot },
                                    label = {
                                        Text(
                                            if (slot.isAvailable) {
                                                val capHint = if (slot.maxCapacity > 1) " (${slot.remainingCapacity} left)" else ""
                                                "${SlotAvailabilityEngine.formatMinutes(slot.startMinute)}$capHint"
                                            } else {
                                                "${SlotAvailabilityEngine.formatMinutes(slot.startMinute)} • Full"
                                            }
                                        )
                                    },
                                    modifier = Modifier.testTag("booking_slot_${slot.startMinute}")
                                )
                            }
                        }
                    }
                }

                if (maxAllowedQty > 1) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Quantity", style = MaterialTheme.typography.labelLarge)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { if (quantity > 1) quantity -= 1 }, enabled = quantity > 1) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease quantity")
                                }
                                Text(quantity.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                IconButton(onClick = { if (quantity < maxAllowedQty) quantity += 1 }, enabled = quantity < maxAllowedQty) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Increase quantity")
                                }
                            }
                        }
                    }
                }

                if (hasDelivery) {
                    item {
                        Text("Fulfillment Mode", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DeliveryMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = deliveryMode == mode,
                                    onClick = { deliveryMode = mode },
                                    label = { Text(if (isBn) mode.bengaliLabel else mode.label) }
                                )
                            }
                        }
                        if (deliveryMode == DeliveryMode.DELIVERY) {
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(
                                value = deliveryAddress,
                                onValueChange = { deliveryAddress = it },
                                label = { Text("Delivery Address *") },
                                singleLine = false,
                                maxLines = 2,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                item {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Contact Phone (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                item {
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes / Special Request (Optional)") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (totalPrice > 0.0) {
                    item {
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Estimated Total", style = MaterialTheme.typography.labelMedium)
                                    if (!business.paymentInstructions.isNullOrBlank()) {
                                        Text(business.paymentInstructions, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                Text(
                                    "$currency${String.format("%.0f", totalPrice)}",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            val deliveryValid = deliveryMode != DeliveryMode.DELIVERY || deliveryAddress.trim().length >= 4
            Button(
                onClick = {
                    val slot = selectedSlot ?: return@Button
                    submitting = true
                    sessionViewModel.createSlotBooking(
                        business = business,
                        service = service,
                        staff = selectedStaff,
                        customerPhone = phone.ifBlank { null },
                        bookingType = blueprint.defaultBookingType,
                        dateKey = selectedDate,
                        checkOutDateKey = checkOutDate?.takeIf { it.isNotBlank() },
                        startMinute = slot.startMinute,
                        endMinute = slot.endMinute,
                        quantity = quantity,
                        deliveryMode = deliveryMode,
                        deliveryAddress = if (deliveryMode == DeliveryMode.DELIVERY) deliveryAddress.trim() else null,
                        notes = notes.ifBlank { null },
                        onSuccess = {
                            submitting = false
                            onDismiss()
                        }
                    )
                },
                enabled = isOnline && !submitting && selectedSlot != null && deliveryValid,
                modifier = Modifier.testTag("confirm_slot_booking_button")
            ) {
                Text(if (isBn) "বুকিং নিশ্চিত করুন" else "Confirm Booking")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RescheduleBookingDialog(
    booking: SlotBooking,
    business: Business?,
    isOnline: Boolean,
    sessionViewModel: SessionViewModel,
    onDismiss: () -> Unit
) {
    val upcomingDates = remember { (0..6).map { SlotAvailabilityEngine.todayDateKey(it) } }
    var selectedDate by remember { mutableStateOf(booking.dateKey.ifBlank { upcomingDates.first() }) }
    var selectedSlot by remember { mutableStateOf<TimeSlotAvailability?>(null) }

    val locks by remember(booking.businessId, selectedDate) {
        sessionViewModel.observeBusinessSlotLocks(booking.businessId, selectedDate)
    }.collectAsStateWithLifecycle(initialValue = emptyMap())

    val fallbackBusiness = remember(booking, business) {
        business ?: Business(
            id = booking.businessId,
            name = booking.businessName,
            openTime = "09:00",
            closeTime = "20:00",
            slotDurationMinutes = (booking.endMinute - booking.startMinute).coerceIn(15L, 120L),
            capacityPerSlot = 2L
        )
    }
    val duration = (booking.endMinute - booking.startMinute).toInt().coerceIn(15, 240)
    val resourceKey = booking.staffId ?: booking.serviceId
    val maxCap = fallbackBusiness.effectiveCapacityPerSlot()

    val slots = remember(fallbackBusiness, selectedDate, duration, locks, maxCap) {
        SlotAvailabilityEngine.generateSlots(
            business = fallbackBusiness,
            dateKey = selectedDate,
            bookingDurationMinutes = duration,
            staffProfile = null,
            resourceKey = resourceKey,
            locksById = locks,
            maxCapacity = maxCap
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reschedule ${booking.serviceName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Current: ${booking.dateKey} • ${SlotAvailabilityEngine.formatMinutes(booking.startMinute.toInt())}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(upcomingDates) { d ->
                        FilterChip(
                            selected = selectedDate == d,
                            onClick = { selectedDate = d; selectedSlot = null },
                            label = { Text("${SlotAvailabilityEngine.dayOfWeekCode(d)} ${d.takeLast(5)}") }
                        )
                    }
                }
                if (slots.isEmpty()) {
                    Text("No open slots on $selectedDate.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        slots.filter { it.isAvailable }.take(16).forEach { slot ->
                            FilterChip(
                                selected = selectedSlot?.startMinute == slot.startMinute,
                                onClick = { selectedSlot = slot },
                                label = { Text(SlotAvailabilityEngine.formatMinutes(slot.startMinute)) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val slot = selectedSlot ?: return@Button
                    sessionViewModel.rescheduleSlotBooking(
                        booking = booking,
                        newDateKey = selectedDate,
                        newStartMinute = slot.startMinute,
                        newEndMinute = slot.endMinute,
                        maxCapacity = maxCap,
                        onSuccess = onDismiss
                    )
                },
                enabled = isOnline && selectedSlot != null
            ) { Text("Save New Slot") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun WriteReviewDialog(
    businessName: String,
    isOnline: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (Int, String?) -> Unit
) {
    var rating by remember { mutableIntStateOf(5) }
    var comment by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rate $businessName") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1..5).forEach { star ->
                        IconButton(onClick = { rating = star }) {
                            Icon(
                                imageVector = if (star <= rating) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                contentDescription = "$star stars",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = comment,
                    onValueChange = { comment = it.take(400) },
                    label = { Text("Share your experience (optional)") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(rating, comment.ifBlank { null }) },
                enabled = isOnline
            ) { Text("Submit Review") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
