package com.example.feature.business

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.example.core.common.UiState
import com.example.core.designsystem.EmptyStateCard
import com.example.core.designsystem.ErrorStateCard
import com.example.core.designsystem.LoadingStateView
import com.example.core.designsystem.StatusPill
import com.example.core.designsystem.StatusTone
import com.example.core.location.GeoPointData
import com.example.domain.engine.BusinessCategoryBlueprints
import com.example.domain.engine.SlotAvailabilityEngine
import com.example.domain.model.Business
import com.example.domain.model.BusinessFeature
import com.example.domain.model.BusinessReview
import com.example.domain.model.CounterItem
import com.example.domain.model.NotificationItem
import com.example.domain.model.QueueDocument
import com.example.domain.model.ServiceItem
import com.example.domain.model.SlotBooking
import com.example.domain.model.SlotBookingStatus
import com.example.domain.model.StaffProfile
import com.example.feature.session.SessionViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BusinessAvailabilityModule(
    business: Business,
    language: AppLanguage,
    staffProfiles: List<StaffProfile>,
    sessionViewModel: SessionViewModel
) {
    val isBn = language == AppLanguage.BENGALI
    val blueprint = remember(business.category) { BusinessCategoryBlueprints.forCategory(business.categoryEnum()) }
    val upcomingDates = remember { (0..6).map { SlotAvailabilityEngine.todayDateKey(it) } }
    var selectedDate by remember { mutableStateOf(upcomingDates.first()) }
    var selectedStaff by remember { mutableStateOf<StaffProfile?>(null) }

    val locks by remember(business.id, selectedDate) {
        sessionViewModel.observeBusinessSlotLocks(business.id, selectedDate)
    }.collectAsStateWithLifecycle(initialValue = emptyMap())

    val resourceKey = selectedStaff?.id ?: "general"
    val slots = remember(business, selectedDate, selectedStaff, locks) {
        SlotAvailabilityEngine.generateSlots(
            business = business,
            dateKey = selectedDate,
            bookingDurationMinutes = business.effectiveSlotDurationMinutes(),
            staffProfile = selectedStaff,
            resourceKey = resourceKey,
            locksById = locks,
            maxCapacity = business.effectiveCapacityPerSlot()
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().testTag("business_availability_module")
    ) {
        item {
            Text(
                if (isBn) "স্লট ও রিয়েল-টাইম প্রাপ্যতা" else "Real-Time Slot Availability",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                "${business.effectiveSlotDurationMinutes()} min slots • Max ${business.effectiveCapacityPerSlot()} ${blueprint.availabilityUnitEn} per slot",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(upcomingDates) { dateKey ->
                    val dayCode = SlotAvailabilityEngine.dayOfWeekCode(dateKey)
                    FilterChip(
                        selected = selectedDate == dateKey,
                        onClick = { selectedDate = dateKey },
                        label = { Text("$dayCode • ${dateKey.takeLast(5)}") }
                    )
                }
            }
        }
        if (staffProfiles.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        FilterChip(
                            selected = selectedStaff == null,
                            onClick = { selectedStaff = null },
                            label = { Text("General (${blueprint.availabilityUnitEn})") }
                        )
                    }
                    items(staffProfiles, key = { it.id }) { sp ->
                        FilterChip(
                            selected = selectedStaff?.id == sp.id,
                            onClick = { selectedStaff = sp },
                            label = { Text(sp.name) }
                        )
                    }
                }
            }
        }
        if (slots.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.EventAvailable,
                    title = "No open slots on $selectedDate",
                    body = when {
                        business.isTemporarilyClosedNow() -> "Your business is currently marked Temporarily Closed."
                        business.isHoliday(selectedDate) -> "$selectedDate is marked as a holiday in Working Hours."
                        selectedStaff != null && !selectedStaff!!.available -> "${selectedStaff!!.name} is currently marked Off-Duty."
                        else -> "This day is outside your configured Working Days or hours."
                    }
                )
            }
        } else {
            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    slots.forEach { slot ->
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = if (slot.isAvailable) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                else MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f)
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(
                                    SlotAvailabilityEngine.formatMinutes(slot.startMinute),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "${slot.bookedCount}/${slot.maxCapacity} booked",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (slot.isAvailable) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BusinessWorkingHoursModule(
    business: Business,
    language: AppLanguage,
    isOnline: Boolean,
    onSaveSchedule: (List<String>, String, String, Int, Int, Boolean, List<String>) -> Unit
) {
    val isBn = language == AppLanguage.BENGALI
    val blueprint = remember(business.category) { BusinessCategoryBlueprints.forCategory(business.categoryEnum()) }

    var workingDays by remember(business.id, business.workingDays) { mutableStateOf(business.effectiveWorkingDays()) }
    var openTime by remember(business.id, business.openTime) { mutableStateOf(business.effectiveOpenTime()) }
    var closeTime by remember(business.id, business.closeTime) { mutableStateOf(business.effectiveCloseTime()) }
    var slotDuration by remember(business.id, business.slotDurationMinutes) { mutableIntStateOf(business.effectiveSlotDurationMinutes()) }
    var capacityPerSlot by remember(business.id, business.capacityPerSlot) { mutableIntStateOf(business.effectiveCapacityPerSlot()) }
    var temporarilyClosed by remember(business.id, business.temporarilyClosed) { mutableStateOf(business.isTemporarilyClosedNow()) }
    var holidays by remember(business.id, business.holidays) { mutableStateOf(business.holidays.orEmpty()) }
    var customHolidayInput by remember { mutableStateOf("") }

    val next14Days = remember { (0..13).map { SlotAvailabilityEngine.todayDateKey(it) } }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().testTag("business_hours_module")
    ) {
        item {
            Text(
                if (isBn) "কর্মঘণ্টা, স্লট ও ছুটির দিন" else "Working Hours, Slots & Holidays",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(if (isBn) "সাময়িকভাবে বন্ধ রাখুন" else "Temporarily Closed", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("Immediately blocks new bookings until reopened.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = temporarilyClosed, onCheckedChange = { temporarilyClosed = it })
                }
            }
        }
        item {
            Text("Working Days", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BusinessCategoryBlueprints.allWeekDays.forEach { day ->
                    val active = workingDays.contains(day)
                    FilterChip(
                        selected = active,
                        onClick = { workingDays = if (active) workingDays - day else workingDays + day },
                        label = { Text(day) }
                    )
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = openTime,
                    onValueChange = { openTime = it.take(5) },
                    label = { Text("Open (HH:mm)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = closeTime,
                    onValueChange = { closeTime = it.take(5) },
                    label = { Text("Close (HH:mm)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Text("Booking Slot Duration", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(15, 20, 30, 45, 60, 90, 120)) { dur ->
                    FilterChip(selected = slotDuration == dur, onClick = { slotDuration = dur }, label = { Text("$dur min") })
                }
            }
        }
        item {
            OutlinedTextField(
                value = capacityPerSlot.toString(),
                onValueChange = { capacityPerSlot = (it.filter(Char::isDigit).toIntOrNull() ?: 1).coerceIn(1, 500) },
                label = { Text("Capacity per Slot (${blueprint.availabilityUnitEn})") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Text("Upcoming Holidays / Closed Dates", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(6.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(next14Days) { dateKey ->
                    val isHoliday = holidays.contains(dateKey)
                    FilterChip(
                        selected = isHoliday,
                        onClick = {
                            holidays = if (isHoliday) holidays - dateKey else (holidays + dateKey).distinct().take(60)
                        },
                        label = { Text(dateKey.takeLast(5)) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = customHolidayInput,
                    onValueChange = { customHolidayInput = it.take(10) },
                    label = { Text("Add Date (YYYY-MM-DD)") },
                    placeholder = { Text("2026-12-25") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = {
                        val clean = customHolidayInput.trim()
                        if (clean.matches(Regex("^\\d{4}-\\d{2}-\\d{2}$")) && !holidays.contains(clean)) {
                            holidays = holidays + clean
                            customHolidayInput = ""
                        }
                    },
                    enabled = customHolidayInput.trim().matches(Regex("^\\d{4}-\\d{2}-\\d{2}$"))
                ) { Text("Add") }
            }
            if (holidays.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    holidays.forEach { h ->
                        InputChip(
                            selected = true,
                            onClick = { holidays = holidays - h },
                            label = { Text(h) },
                            trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Remove holiday", modifier = Modifier.size(16.dp)) }
                        )
                    }
                }
            }
        }
        item {
            Button(
                onClick = {
                    onSaveSchedule(workingDays, openTime, closeTime, slotDuration, capacityPerSlot, temporarilyClosed, holidays)
                },
                enabled = isOnline && workingDays.isNotEmpty() &&
                    openTime.matches(Regex("^[0-2][0-9]:[0-5][0-9]$")) &&
                    closeTime.matches(Regex("^[0-2][0-9]:[0-5][0-9]$")),
                modifier = Modifier.fillMaxWidth().testTag("save_working_hours_button")
            ) {
                Text(if (isBn) "সময়সূচি সংরক্ষণ করুন" else "Save Working Hours & Holidays")
            }
        }
    }
}

@Composable
fun BusinessStaffManagementModule(
    business: Business,
    language: AppLanguage,
    isOnline: Boolean,
    staffProfilesState: UiState<List<StaffProfile>>,
    countersState: UiState<List<CounterItem>>,
    onCreateStaff: (String, String, String?, String?, String?, List<String>, String, String) -> Unit,
    onToggleStaffAvailability: (String, Boolean) -> Unit,
    onDeleteStaff: (String) -> Unit,
    onAddCounter: () -> Unit,
    onInviteStaff: () -> Unit
) {
    val isBn = language == AppLanguage.BENGALI
    val blueprint = remember(business.category) { BusinessCategoryBlueprints.forCategory(business.categoryEnum()) }
    var showAddStaffDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<StaffProfile?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().testTag("business_staff_module")
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (isBn) blueprint.staffTitleBn else blueprint.staffTitleEn,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Button(onClick = { showAddStaffDialog = true }, enabled = isOnline, modifier = Modifier.testTag("add_staff_profile_button")) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add")
                }
            }
        }
        when (staffProfilesState) {
            is UiState.Loading -> item { LoadingStateView("Loading team roster...") }
            is UiState.Error -> item { ErrorStateCard(staffProfilesState.message, staffProfilesState.isPermissionDenied) }
            is UiState.Success -> {
                if (staffProfilesState.data.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Groups,
                            title = "No ${blueprint.staffTitleEn.lowercase()} added yet",
                            body = "Add staff profiles so customers can choose their preferred ${blueprint.staffRoleDefault.lowercase()} when booking.",
                            actionLabel = "Add Team Member",
                            onAction = { showAddStaffDialog = true }
                        )
                    }
                } else {
                    items(staffProfilesState.data, key = { it.id }) { member ->
                        Card(
                            shape = MaterialTheme.shapes.large,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(member.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${member.roleTitle}${member.specialty?.let { " • $it" } ?: ""}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "Shift: ${member.effectiveShiftStart()} - ${member.effectiveShiftEnd()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Switch(
                                        checked = member.available,
                                        onCheckedChange = { onToggleStaffAvailability(member.id, it) },
                                        enabled = isOnline
                                    )
                                    IconButton(onClick = { pendingDelete = member }, enabled = isOnline) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Remove staff", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Preserve QueueLess Counters & Email Staff Invitations
        item {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text("Queue Counters & Staff App Access", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = onAddCounter, enabled = isOnline, modifier = Modifier.weight(1f)) { Text("Add Counter") }
                OutlinedButton(onClick = onInviteStaff, enabled = isOnline, modifier = Modifier.weight(1f)) { Text("Invite by Email") }
            }
        }
        when (countersState) {
            is UiState.Success -> {
                items(countersState.data, key = { it.id }) { c ->
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("${c.name} (#${c.counterNumber})", style = MaterialTheme.typography.titleSmall)
                                Text("Served today: ${c.servedTodayCount}", style = MaterialTheme.typography.bodySmall)
                            }
                            StatusPill(c.status, StatusTone.OPEN)
                        }
                    }
                }
            }
            else -> Unit
        }
    }

    if (showAddStaffDialog) {
        var name by remember { mutableStateOf("") }
        var role by remember { mutableStateOf(blueprint.staffRoleDefault) }
        var specialty by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var shiftStart by remember { mutableStateOf(business.effectiveOpenTime()) }
        var shiftEnd by remember { mutableStateOf(business.effectiveCloseTime()) }

        AlertDialog(
            onDismissRequest = { showAddStaffDialog = false },
            title = { Text("Add ${blueprint.staffRoleDefault}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name *") }, singleLine = true)
                    OutlinedTextField(value = role, onValueChange = { role = it }, label = { Text("Role Title *") }, singleLine = true)
                    OutlinedTextField(value = specialty, onValueChange = { specialty = it }, label = { Text("Specialty (Optional)") }, singleLine = true)
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("Phone (Optional)") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = shiftStart, onValueChange = { shiftStart = it.take(5) }, label = { Text("Shift Start") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = shiftEnd, onValueChange = { shiftEnd = it.take(5) }, label = { Text("Shift End") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateStaff(
                            name, role, specialty.ifBlank { null }, phone.ifBlank { null }, null,
                            business.effectiveWorkingDays(), shiftStart, shiftEnd
                        )
                        showAddStaffDialog = false
                    },
                    enabled = name.trim().length >= 2 && role.trim().length >= 2
                ) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddStaffDialog = false }) { Text("Cancel") } }
        )
    }

    pendingDelete?.let { member ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Remove ${member.name}?") },
            text = { Text("This removes ${member.name} from your active staff roster.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteStaff(member.id)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun BusinessCustomersModule(
    business: Business,
    slotBookings: List<SlotBooking>
) {
    val grouped = remember(slotBookings) {
        slotBookings.groupBy { it.customerId }.values.map { list ->
            val latest = list.first()
            Triple(latest, list.size, list.filter { it.statusEnum() != SlotBookingStatus.CANCELLED }.sumOf { it.totalPrice })
        }.sortedByDescending { it.second }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().testTag("business_customers_module")
    ) {
        item {
            Text("Customers (${grouped.size})", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        if (grouped.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.People,
                    title = "No customers yet",
                    body = "Customers who book appointments, rooms, tables, or orders with your business appear here automatically."
                )
            }
        } else {
            items(grouped, key = { it.first.customerId }) { (latest, count, totalSpent) ->
                Card(
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(latest.customerName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            if (!latest.customerPhone.isNullOrBlank()) {
                                Text(latest.customerPhone, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("Last: ${latest.serviceName} (${latest.dateKey})", style = MaterialTheme.typography.bodySmall)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            StatusPill("$count booking(s)", StatusTone.INFO)
                            if (totalSpent > 0.0) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("${business.effectiveCurrencySymbol()}$totalSpent", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BusinessReviewsModule(
    reviewsState: UiState<List<BusinessReview>>
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().testTag("business_reviews_module")
    ) {
        item {
            Text("Customer Reviews", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        when (reviewsState) {
            is UiState.Loading -> item { LoadingStateView("Loading reviews...") }
            is UiState.Error -> item { ErrorStateCard(reviewsState.message, reviewsState.isPermissionDenied) }
            is UiState.Success -> {
                val reviews = reviewsState.data
                if (reviews.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Star,
                            title = "No reviews yet",
                            body = "Verified customer ratings and feedback submitted from your business page appear here."
                        )
                    }
                } else {
                    val avg = reviews.map { it.rating.toDouble() }.average()
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            DashboardStatCard("Average", String.format("%.1f / 5★", avg), Modifier.weight(1f))
                            DashboardStatCard("Total Reviews", reviews.size.toString(), Modifier.weight(1f))
                        }
                    }
                    items(reviews, key = { it.id }) { rev ->
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(rev.authorName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    StatusPill("${rev.rating} ★", StatusTone.OPEN)
                                }
                                if (!rev.comment.isNullOrBlank()) {
                                    Text(rev.comment, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BusinessNotificationsModule(
    notificationsState: UiState<List<NotificationItem>>,
    onMarkRead: (String) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize().testTag("business_notifications_module")
    ) {
        item {
            Text("Notifications", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        when (notificationsState) {
            is UiState.Loading -> item { LoadingStateView("Loading notifications...") }
            is UiState.Error -> item { ErrorStateCard(notificationsState.message, notificationsState.isPermissionDenied) }
            is UiState.Success -> {
                if (notificationsState.data.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Notifications,
                            title = "No notifications yet",
                            body = "Booking alerts, verification updates, and queue notifications appear here."
                        )
                    }
                } else {
                    items(notificationsState.data, key = { it.id }) { item ->
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            colors = CardDefaults.cardColors(
                                containerColor = if (item.read) MaterialTheme.colorScheme.surface
                                else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                            ),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth().clickable { if (!item.read) onMarkRead(item.id) }
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    if (!item.read) StatusPill("NEW", StatusTone.INFO)
                                }
                                Text(item.body, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun BusinessReportsModule(
    business: Business,
    slotBookings: List<SlotBooking>,
    queues: List<QueueDocument>,
    services: List<ServiceItem>
) {
    val totalBookings = slotBookings.size
    val completedBookings = slotBookings.count { it.statusEnum() == SlotBookingStatus.COMPLETED }
    val cancelledBookings = slotBookings.count { it.statusEnum() == SlotBookingStatus.CANCELLED }
    val realRevenue = slotBookings.filter { it.statusEnum() != SlotBookingStatus.CANCELLED }.sumOf { it.totalPrice }
    val totalTokens = queues.sumOf { it.currentSequence }
    val servedTokens = queues.sumOf { it.servedCount }
    val availableItems = services.count { it.isCurrentlyAvailable() }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().testTag("business_reports_module")
    ) {
        item {
            Text("Live Business Reports", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        if (slotBookings.isEmpty() && queues.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Assessment,
                    title = "No persisted activity yet",
                    body = "QueueLess never fabricates analytics. Real totals appear automatically once bookings or queue tokens are recorded."
                )
            }
        } else {
            item {
                Text("Bookings & Revenue", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    DashboardStatCard("Total Bookings", totalBookings.toString(), Modifier.weight(1f))
                    DashboardStatCard("Completed", completedBookings.toString(), Modifier.weight(1f))
                    DashboardStatCard("Cancelled", cancelledBookings.toString(), Modifier.weight(1f))
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    DashboardStatCard("Booking Value", "${business.effectiveCurrencySymbol()}${String.format("%.0f", realRevenue)}", Modifier.weight(1f))
                    DashboardStatCard("Catalog Active", "$availableItems/${services.size}", Modifier.weight(1f))
                }
            }
            if (queues.isNotEmpty()) {
                item {
                    Text("Waiting Queue Metrics", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        DashboardStatCard("Tokens Issued", totalTokens.toString(), Modifier.weight(1f))
                        DashboardStatCard("Tokens Served", servedTokens.toString(), Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BusinessSettingsModule(
    business: Business,
    language: AppLanguage,
    isOnline: Boolean,
    onSaveFeatures: (Set<BusinessFeature>, List<String>) -> Unit,
    onSaveLocation: (Double, Double, String?) -> Unit,
    onSwitchCustomer: () -> Unit
) {
    val isBn = language == AppLanguage.BENGALI
    val blueprint = remember(business.category) { BusinessCategoryBlueprints.forCategory(business.categoryEnum()) }

    var enabledFeatures by remember(business.id, business.enabledFeatures) {
        mutableStateOf(BusinessCategoryBlueprints.effectiveFeaturesFor(business))
    }
    var customFeatures by remember(business.id, business.customFeatures) {
        mutableStateOf(business.customFeatures.orEmpty())
    }
    var customInput by remember { mutableStateOf("") }

    var selectedLocation by remember(business.id, business.latitude, business.longitude) {
        mutableStateOf(if (business.hasCoordinates()) GeoPointData(business.latitude!!, business.longitude!!) else null)
    }
    var mapsUrl by remember(business.id, business.googleMapsUrl) { mutableStateOf(business.googleMapsUrl) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().testTag("business_settings_module")
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (isBn) "কাস্টম ফিচার কন্ট্রোল" else "Custom Feature Control",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = { enabledFeatures = blueprint.recommendedFeatures }) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Recommended")
                }
            }
            Text(
                "Turn optional modules on or off anytime. Your dashboard adapts immediately.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        items(BusinessFeature.entries, key = { it.name }) { feature ->
            val checked = enabledFeatures.contains(feature)
            Card(
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(if (isBn) feature.bengaliName else feature.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(feature.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = checked,
                        onCheckedChange = { on ->
                            enabledFeatures = if (on) enabledFeatures + feature else enabledFeatures - feature
                        },
                        modifier = Modifier.testTag("settings_feature_${feature.name}")
                    )
                }
            }
        }
        item {
            Text("Custom Business Features", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = customInput,
                    onValueChange = { customInput = it.take(40) },
                    label = { Text("Add custom feature (e.g. Home Visit)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalButton(
                    onClick = {
                        val clean = customInput.trim()
                        if (clean.length >= 2 && !customFeatures.contains(clean) && customFeatures.size < 12) {
                            customFeatures = customFeatures + clean
                            customInput = ""
                        }
                    },
                    enabled = customInput.trim().length >= 2
                ) { Icon(Icons.Rounded.Add, contentDescription = "Add") }
            }
            if (customFeatures.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    customFeatures.forEach { cf ->
                        InputChip(
                            selected = true,
                            onClick = { customFeatures = customFeatures - cf },
                            label = { Text(cf) },
                            trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp)) }
                        )
                    }
                }
            }
        }
        item {
            Button(
                onClick = { onSaveFeatures(enabledFeatures, customFeatures) },
                enabled = isOnline && enabledFeatures.isNotEmpty(),
                modifier = Modifier.fillMaxWidth().testTag("save_features_button")
            ) {
                Text(if (isBn) "ফিচার সেটিংস সংরক্ষণ করুন" else "Save Feature Configuration")
            }
        }
        item {
            BusinessLocationPickerCard(
                selectedLocation = selectedLocation,
                googleMapsUrl = mapsUrl,
                addressQuery = "${business.name}, ${business.address}, ${business.city}",
                isOnline = isOnline,
                onLocationSelected = { point, url ->
                    selectedLocation = point
                    mapsUrl = url
                },
                onSaveClick = {
                    val point = selectedLocation ?: return@BusinessLocationPickerCard
                    onSaveLocation(point.latitude, point.longitude, mapsUrl ?: point.toGoogleMapsPinUrl())
                }
            )
        }
        item {
            Card(shape = MaterialTheme.shapes.large, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("System Information", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Business ID: ${business.id}", style = MaterialTheme.typography.bodySmall)
                    Text("Timezone: ${business.timezone}", style = MaterialTheme.typography.bodySmall)
                    Text("Queue Policy: ${business.schedulingPolicyEnum().label}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            OutlinedButton(onClick = onSwitchCustomer, modifier = Modifier.fillMaxWidth()) {
                Text(if (isBn) "গ্রাহক মোডে ফিরে যান" else "Return to Customer Workspace")
            }
        }
    }
}
