package com.example.feature.business

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Queue
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.common.LocalAppStrings
import com.example.core.common.UiState
import com.example.core.designsystem.EmptyStateCard
import com.example.core.designsystem.ErrorStateCard
import com.example.core.designsystem.LoadingStateView
import com.example.core.designsystem.OfflineStatusBanner
import com.example.core.designsystem.StatusPill
import com.example.core.designsystem.StatusTone
import com.example.core.location.GeoPointData
import com.example.domain.model.AppRole
import com.example.domain.model.Business
import com.example.domain.model.BusinessCategory
import com.example.domain.model.QueueStatus
import com.example.domain.model.SchedulingPolicy
import com.example.domain.model.VerificationStatus
import com.example.feature.session.SessionViewModel

private enum class BusinessTab { DASHBOARD, QUEUE, SERVICES, STAFF, REPORTS, SETTINGS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BusinessWorkspace(
    sessionViewModel: SessionViewModel,
    isOnline: Boolean,
    onSwitchWorkspace: (AppRole) -> Unit
) {
    val strings = LocalAppStrings.current
    var currentTab by remember { mutableStateOf(BusinessTab.DASHBOARD) }
    var showRegisterForm by remember { mutableStateOf(false) }
    var showAddServiceDialog by remember { mutableStateOf(false) }
    var showAddCounterDialog by remember { mutableStateOf(false) }
    var showInviteStaffDialog by remember { mutableStateOf(false) }

    val ownedState by sessionViewModel.ownedBusinesses.collectAsStateWithLifecycle()
    val activeBusiness by sessionViewModel.activeOwnedBusiness.collectAsStateWithLifecycle()
    val servicesState by sessionViewModel.activeBusinessServices.collectAsStateWithLifecycle()
    val countersState by sessionViewModel.activeBusinessCounters.collectAsStateWithLifecycle()
    val queuesState by sessionViewModel.activeBusinessQueues.collectAsStateWithLifecycle()

    BackHandler { onSwitchWorkspace(AppRole.CUSTOMER) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(activeBusiness?.name ?: "Business Console", maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                        Text("Owner Workspace", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { onSwitchWorkspace(AppRole.CUSTOMER) },
                        modifier = Modifier.testTag("biz_switch_customer")
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, contentDescription = "Switch to Customer")
                    }
                }
            )
        },
        floatingActionButton = {
            val biz = activeBusiness
            if (biz != null && isOnline) {
                when (currentTab) {
                    BusinessTab.SERVICES -> FloatingActionButton(
                        onClick = { showAddServiceDialog = true },
                        modifier = Modifier.testTag("fab_add_service")
                    ) { Icon(Icons.Rounded.Add, contentDescription = "Add Service") }
                    BusinessTab.STAFF -> FloatingActionButton(
                        onClick = { showInviteStaffDialog = true },
                        modifier = Modifier.testTag("fab_invite_staff")
                    ) { Icon(Icons.Rounded.Add, contentDescription = "Invite Staff") }
                    else -> Unit
                }
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = currentTab == BusinessTab.DASHBOARD,
                    onClick = { currentTab = BusinessTab.DASHBOARD },
                    icon = { Icon(Icons.Rounded.Dashboard, contentDescription = strings.navBizDashboard) },
                    label = { Text(strings.navBizDashboard, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                NavigationBarItem(
                    selected = currentTab == BusinessTab.QUEUE,
                    onClick = { currentTab = BusinessTab.QUEUE },
                    icon = { Icon(Icons.Rounded.Queue, contentDescription = strings.navBizQueue) },
                    label = { Text(strings.navBizQueue, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                NavigationBarItem(
                    selected = currentTab == BusinessTab.SERVICES,
                    onClick = { currentTab = BusinessTab.SERVICES },
                    icon = { Icon(Icons.Rounded.MedicalServices, contentDescription = strings.navBizServices) },
                    label = { Text(strings.navBizServices, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                NavigationBarItem(
                    selected = currentTab == BusinessTab.STAFF,
                    onClick = { currentTab = BusinessTab.STAFF },
                    icon = { Icon(Icons.Rounded.Groups, contentDescription = strings.navBizStaff) },
                    label = { Text(strings.navBizStaff, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                NavigationBarItem(
                    selected = currentTab == BusinessTab.REPORTS,
                    onClick = { currentTab = BusinessTab.REPORTS },
                    icon = { Icon(Icons.Rounded.Assessment, contentDescription = strings.navBizReports) },
                    label = { Text(strings.navBizReports, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
                NavigationBarItem(
                    selected = currentTab == BusinessTab.SETTINGS,
                    onClick = { currentTab = BusinessTab.SETTINGS },
                    icon = { Icon(Icons.Rounded.Settings, contentDescription = strings.navBizSettings) },
                    label = { Text(strings.navBizSettings, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            OfflineStatusBanner(isOnline = isOnline)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
                    .align(Alignment.CenterHorizontally)
            ) {
                when (ownedState) {
                    is UiState.Loading -> LoadingStateView("Loading your businesses...")
                    is UiState.Error -> ErrorStateCard(
                        message = (ownedState as UiState.Error).message,
                        isPermissionDenied = (ownedState as UiState.Error).isPermissionDenied,
                        modifier = Modifier.padding(16.dp)
                    )
                    is UiState.Success -> {
                        val businesses = (ownedState as UiState.Success<List<Business>>).data
                        if (businesses.isEmpty() || showRegisterForm) {
                            BusinessOnboardingForm(
                                isOnline = isOnline,
                                showCancel = businesses.isNotEmpty(),
                                onCancel = { showRegisterForm = false },
                                onSubmit = { name, cat, desc, addr, city, lat, lng, mapsUrl, phone, tz, hours, policy, maxTok, grace ->
                                    sessionViewModel.registerBusiness(
                                        name = name,
                                        category = cat,
                                        description = desc,
                                        address = addr,
                                        city = city,
                                        latitude = lat,
                                        longitude = lng,
                                        googleMapsUrl = mapsUrl,
                                        contactPhone = phone,
                                        timezone = tz,
                                        openingHoursSummary = hours,
                                        schedulingPolicy = policy,
                                        maxActiveTokensPerCustomer = maxTok,
                                        noShowGraceMinutes = grace,
                                        onSuccess = { showRegisterForm = false }
                                    )
                                }
                            )
                        } else {
                            val biz = activeBusiness ?: businesses.first()
                            when (currentTab) {
                                BusinessTab.DASHBOARD -> BusinessDashboardTab(
                                    businesses = businesses,
                                    activeBusiness = biz,
                                    servicesCount = (servicesState as? UiState.Success)?.data?.size ?: 0,
                                    countersCount = (countersState as? UiState.Success)?.data?.size ?: 0,
                                    queuesCount = (queuesState as? UiState.Success)?.data?.size ?: 0,
                                    onSelectBusiness = { sessionViewModel.selectOwnedBusiness(it) },
                                    onRegisterAnother = { showRegisterForm = true }
                                )
                                BusinessTab.QUEUE -> BusinessQueueTab(
                                    business = biz,
                                    services = (servicesState as? UiState.Success)?.data.orEmpty(),
                                    queuesState = queuesState,
                                    isOnline = isOnline,
                                    onOpenTodayQueue = { svc -> sessionViewModel.openTodayQueue(biz, svc) },
                                    onChangeQueueStatus = { id, st -> sessionViewModel.updateQueueStatus(id, st) }
                                )
                                BusinessTab.SERVICES -> BusinessServicesTab(
                                    servicesState = servicesState,
                                    onAddClick = { showAddServiceDialog = true }
                                )
                                BusinessTab.STAFF -> BusinessStaffAndCountersTab(
                                    countersState = countersState,
                                    onAddCounter = { showAddCounterDialog = true },
                                    onInviteStaff = { showInviteStaffDialog = true }
                                )
                                BusinessTab.REPORTS -> BusinessReportsTab(
                                    queues = (queuesState as? UiState.Success)?.data.orEmpty()
                                )
                                BusinessTab.SETTINGS -> BusinessSettingsTab(
                                    business = biz,
                                    isOnline = isOnline,
                                    onSaveLocation = { lat, lng, url ->
                                        sessionViewModel.updateBusinessLocation(biz.id, lat, lng, url)
                                    },
                                    onSwitchCustomer = { onSwitchWorkspace(AppRole.CUSTOMER) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val biz = activeBusiness
    if (showAddServiceDialog && biz != null) {
        AddServiceDialog(
            onDismiss = { showAddServiceDialog = false },
            onConfirm = { name, desc, prefix, dur, maxDaily ->
                sessionViewModel.createService(biz.id, name, desc, prefix, dur, maxDaily)
                showAddServiceDialog = false
            }
        )
    }

    if (showAddCounterDialog && biz != null) {
        AddCounterDialog(
            onDismiss = { showAddCounterDialog = false },
            onConfirm = { name, number ->
                val svcIds = (servicesState as? UiState.Success)?.data?.map { it.id }.orEmpty()
                sessionViewModel.createCounter(biz.id, name, number, svcIds)
                showAddCounterDialog = false
            }
        )
    }

    if (showInviteStaffDialog && biz != null) {
        InviteStaffDialog(
            onDismiss = { showInviteStaffDialog = false },
            onConfirm = { email, pause, transfer, walkIn ->
                sessionViewModel.inviteStaff(biz, email, pause, transfer, walkIn)
                showInviteStaffDialog = false
            }
        )
    }
}

@Composable
private fun BusinessOnboardingForm(
    isOnline: Boolean,
    showCancel: Boolean,
    onCancel: () -> Unit,
    onSubmit: (String, BusinessCategory, String?, String, String, Double?, Double?, String?, String?, String, String, SchedulingPolicy, Int, Int) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(BusinessCategory.CLINIC) }
    var description by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }
    var selectedLocation by remember { mutableStateOf<GeoPointData?>(null) }
    var googleMapsUrl by remember { mutableStateOf<String?>(null) }
    var phone by remember { mutableStateOf("") }
    var timezone by remember { mutableStateOf("Asia/Dhaka") }
    var hours by remember { mutableStateOf("09:00 - 19:00") }
    var policy by remember { mutableStateOf(SchedulingPolicy.SHARED_QUEUE) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().testTag("business_registration_form")
    ) {
        item {
            Text("Register Your Business", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Submitted businesses start as Pending Verification until reviewed by a Super Admin.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text("Business / Institution Name *") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("biz_name_input")
            )
        }
        item {
            Text("Category", style = MaterialTheme.typography.labelLarge)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(BusinessCategory.entries) { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat.displayName) }
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = address, onValueChange = { address = it },
                label = { Text("Street Address *") }, singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("biz_address_input")
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = city, onValueChange = { city = it },
                    label = { Text("City *") }, singleLine = true,
                    modifier = Modifier.weight(1f).testTag("biz_city_input")
                )
                OutlinedTextField(
                    value = timezone, onValueChange = { timezone = it },
                    label = { Text("Timezone *") }, singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            val fullAddressQuery = listOf(name, address, city)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString(", ")
            BusinessLocationPickerCard(
                selectedLocation = selectedLocation,
                googleMapsUrl = googleMapsUrl,
                addressQuery = fullAddressQuery,
                isOnline = isOnline,
                onLocationSelected = { point, url ->
                    selectedLocation = point
                    googleMapsUrl = url
                },
                onReverseGeocoded = { resolved ->
                    if (address.isBlank() && !resolved.streetAddress.isNullOrBlank()) {
                        address = resolved.streetAddress
                    }
                    if (city.isBlank() && !resolved.city.isNullOrBlank()) {
                        city = resolved.city
                    }
                }
            )
        }
        item {
            OutlinedTextField(
                value = hours, onValueChange = { hours = it },
                label = { Text("Opening Hours *") }, singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            OutlinedTextField(
                value = phone, onValueChange = { phone = it },
                label = { Text("Contact Phone (Optional)") }, singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            OutlinedTextField(
                value = description, onValueChange = { description = it },
                label = { Text("Description (Optional)") },
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Text("Queue Scheduling Policy", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SchedulingPolicy.entries.forEach { p ->
                    FilterChip(selected = policy == p, onClick = { policy = p }, label = { Text(p.label) })
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (showCancel) {
                    OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f)) { Text("Cancel") }
                }
                Button(
                    onClick = {
                        onSubmit(
                            name,
                            category,
                            description,
                            address,
                            city,
                            selectedLocation?.latitude,
                            selectedLocation?.longitude,
                            googleMapsUrl,
                            phone,
                            timezone,
                            hours,
                            policy,
                            2,
                            10
                        )
                    },
                    enabled = isOnline && name.trim().length >= 2 && address.trim().length >= 3 && city.trim().length >= 2,
                    modifier = Modifier.weight(1f).testTag("submit_business_button")
                ) {
                    Text("Submit for Verification")
                }
            }
        }
    }
}

@Composable
private fun BusinessDashboardTab(
    businesses: List<Business>,
    activeBusiness: Business,
    servicesCount: Int,
    countersCount: Int,
    queuesCount: Int,
    onSelectBusiness: (String) -> Unit,
    onRegisterAnother: () -> Unit
) {
    val verificationTone = when (activeBusiness.verificationEnum()) {
        VerificationStatus.VERIFIED -> StatusTone.OPEN
        VerificationStatus.PENDING_VERIFICATION -> StatusTone.PAUSED
        VerificationStatus.REJECTED -> StatusTone.CLOSED
    }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize().testTag("business_dashboard_screen")
    ) {
        if (businesses.size > 1) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(businesses, key = { it.id }) { b ->
                        FilterChip(
                            selected = b.id == activeBusiness.id,
                            onClick = { onSelectBusiness(b.id) },
                            label = { Text(b.name) }
                        )
                    }
                }
            }
        }
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatusPill(activeBusiness.verificationStatus.replace("_", " "), verificationTone)
                        if (activeBusiness.suspended) StatusPill("SUSPENDED", StatusTone.CLOSED)
                    }
                    Text(activeBusiness.name, style = MaterialTheme.typography.headlineSmall)
                    Text("${activeBusiness.address}, ${activeBusiness.city} • ${activeBusiness.openingHoursSummary}", style = MaterialTheme.typography.bodyMedium)
                    if (!activeBusiness.verificationNotes.isNullOrBlank()) {
                        Text("Admin Note: ${activeBusiness.verificationNotes}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatCard("Services", servicesCount.toString(), Modifier.weight(1f))
                StatCard("Counters", countersCount.toString(), Modifier.weight(1f))
                StatCard("Queues", queuesCount.toString(), Modifier.weight(1f))
            }
        }
        item {
            OutlinedButton(onClick = onRegisterAnother, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.Storefront, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Register Another Branch / Business")
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun BusinessQueueTab(
    business: Business,
    services: List<com.example.domain.model.ServiceItem>,
    queuesState: UiState<List<com.example.domain.model.QueueDocument>>,
    isOnline: Boolean,
    onOpenTodayQueue: (com.example.domain.model.ServiceItem) -> Unit,
    onChangeQueueStatus: (String, QueueStatus) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (services.isNotEmpty()) {
            item {
                Text("Open Today's Partitioned Queue", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(services, key = { it.id }) { svc ->
                        OutlinedButton(onClick = { onOpenTodayQueue(svc) }, enabled = isOnline) {
                            Text("Open ${svc.name}")
                        }
                    }
                }
            }
        }

        when (queuesState) {
            is UiState.Loading -> item { LoadingStateView("Loading queues...") }
            is UiState.Error -> item { ErrorStateCard(queuesState.message, queuesState.isPermissionDenied) }
            is UiState.Success -> {
                if (queuesState.data.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Queue,
                            title = "No active queues yet",
                            body = "Create a service first, then open today's date-partitioned queue."
                        )
                    }
                } else {
                    items(queuesState.data, key = { it.id }) { q ->
                        val tone = when (q.statusEnum()) {
                            QueueStatus.OPEN -> StatusTone.OPEN
                            QueueStatus.PAUSED -> StatusTone.PAUSED
                            QueueStatus.CLOSED -> StatusTone.CLOSED
                        }
                        Card(
                            shape = MaterialTheme.shapes.large,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${q.serviceName} (${q.dateKey})", style = MaterialTheme.typography.titleMedium)
                                    StatusPill(q.status, tone)
                                }
                                Text(
                                    "Issued: ${q.currentSequence} • Serving: #${q.currentServingNumber} • Waiting: ${q.waitingCount}",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    if (q.statusEnum() != QueueStatus.OPEN) {
                                        Button(onClick = { onChangeQueueStatus(q.id, QueueStatus.OPEN) }, enabled = isOnline) { Text("Resume") }
                                    }
                                    if (q.statusEnum() == QueueStatus.OPEN) {
                                        OutlinedButton(onClick = { onChangeQueueStatus(q.id, QueueStatus.PAUSED) }, enabled = isOnline) { Text("Pause") }
                                    }
                                    if (q.statusEnum() != QueueStatus.CLOSED) {
                                        OutlinedButton(onClick = { onChangeQueueStatus(q.id, QueueStatus.CLOSED) }, enabled = isOnline) { Text("Close") }
                                    }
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
private fun BusinessServicesTab(
    servicesState: UiState<List<com.example.domain.model.ServiceItem>>,
    onAddClick: () -> Unit
) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (servicesState) {
            is UiState.Loading -> item { LoadingStateView("Loading services...") }
            is UiState.Error -> item { ErrorStateCard(servicesState.message, servicesState.isPermissionDenied) }
            is UiState.Success -> {
                if (servicesState.data.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.MedicalServices,
                            title = "No services configured",
                            body = "Add at least one service with its token prefix and configured duration.",
                            actionLabel = "Add Service",
                            onAction = onAddClick
                        )
                    }
                } else {
                    items(servicesState.data, key = { it.id }) { svc ->
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(svc.name, style = MaterialTheme.typography.titleMedium)
                                    StatusPill(svc.tokenPrefix, StatusTone.INFO)
                                }
                                Text("Duration: ${svc.estimatedDurationMinutes} min • Max ${svc.maxDailyTokens}/day", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BusinessStaffAndCountersTab(
    countersState: UiState<List<com.example.domain.model.CounterItem>>,
    onAddCounter: () -> Unit,
    onInviteStaff: () -> Unit
) {
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = onAddCounter, modifier = Modifier.weight(1f)) { Text("Add Counter") }
                OutlinedButton(onClick = onInviteStaff, modifier = Modifier.weight(1f)) { Text("Invite Staff") }
            }
        }
        when (countersState) {
            is UiState.Loading -> item { LoadingStateView("Loading counters...") }
            is UiState.Error -> item { ErrorStateCard(countersState.message, countersState.isPermissionDenied) }
            is UiState.Success -> {
                if (countersState.data.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Groups,
                            title = "No counters configured",
                            body = "Configure independent or shared service counters and invite staff by email."
                        )
                    }
                } else {
                    items(countersState.data, key = { it.id }) { c ->
                        Card(
                            shape = MaterialTheme.shapes.medium,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("${c.name} (#${c.counterNumber})", style = MaterialTheme.typography.titleMedium)
                                    Text("Served today: ${c.servedTodayCount}", style = MaterialTheme.typography.bodySmall)
                                }
                                StatusPill(c.status, StatusTone.OPEN)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BusinessReportsTab(queues: List<com.example.domain.model.QueueDocument>) {
    val totalTokens = queues.sumOf { it.currentSequence }
    val served = queues.sumOf { it.servedCount }
    val cancelled = queues.sumOf { it.cancelledCount }
    val noShows = queues.sumOf { it.noShowCount }
    val samples = queues.sumOf { it.completedSamplesCount }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (queues.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Assessment,
                    title = "No persisted queue data yet",
                    body = "QueueLess never fabricates analytics. Real totals appear automatically once queues serve tokens."
                )
            }
        } else {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    StatCard("Total Tokens", totalTokens.toString(), Modifier.weight(1f))
                    StatCard("Served", served.toString(), Modifier.weight(1f))
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    StatCard("Cancelled", cancelled.toString(), Modifier.weight(1f))
                    StatCard("No-Show", noShows.toString(), Modifier.weight(1f))
                }
            }
            item {
                Text("Completed duration samples: $samples", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun BusinessSettingsTab(
    business: Business,
    isOnline: Boolean,
    onSaveLocation: (Double, Double, String?) -> Unit,
    onSwitchCustomer: () -> Unit
) {
    var selectedLocation by remember(business.id, business.latitude, business.longitude) {
        mutableStateOf(
            if (business.hasCoordinates()) GeoPointData(business.latitude!!, business.longitude!!) else null
        )
    }
    var mapsUrl by remember(business.id, business.googleMapsUrl) {
        mutableStateOf(business.googleMapsUrl)
    }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Configuration", style = MaterialTheme.typography.titleMedium)
                    Text("Business ID: ${business.id}", style = MaterialTheme.typography.bodySmall)
                    Text("Timezone: ${business.timezone}", style = MaterialTheme.typography.bodyMedium)
                    Text("Policy: ${business.schedulingPolicyEnum().label}", style = MaterialTheme.typography.bodyMedium)
                    Text("No-Show Grace: ${business.noShowGraceMinutes} min", style = MaterialTheme.typography.bodyMedium)
                    Text("Max Active Tokens / Customer: ${business.maxActiveTokensPerCustomer}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        item {
            Button(onClick = onSwitchCustomer, modifier = Modifier.fillMaxWidth()) {
                Text("Return to Customer Workspace")
            }
        }
    }
}

@Composable
private fun AddServiceDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String?, String, Int, Int) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var prefix by remember { mutableStateOf("A") }
    var duration by remember { mutableStateOf("10") }
    var maxDaily by remember { mutableStateOf("200") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Service") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Service Name") }, singleLine = true)
                OutlinedTextField(value = prefix, onValueChange = { prefix = it.uppercase().take(4) }, label = { Text("Token Prefix (e.g. A, B1)") }, singleLine = true)
                OutlinedTextField(value = duration, onValueChange = { duration = it.filter(Char::isDigit) }, label = { Text("Configured Duration (min)") }, singleLine = true)
                OutlinedTextField(value = maxDaily, onValueChange = { maxDaily = it.filter(Char::isDigit) }, label = { Text("Max Daily Tokens") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(name, null, prefix, duration.toIntOrNull() ?: 10, maxDaily.toIntOrNull() ?: 200)
                },
                enabled = name.trim().length >= 2 && prefix.isNotBlank()
            ) { Text("Create") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AddCounterDialog(onDismiss: () -> Unit, onConfirm: (String, Int) -> Unit) {
    var name by remember { mutableStateOf("Counter 1") }
    var number by remember { mutableStateOf("1") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Service Counter") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Counter Label") }, singleLine = true)
                OutlinedTextField(value = number, onValueChange = { number = it.filter(Char::isDigit) }, label = { Text("Counter Number") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(name, number.toIntOrNull() ?: 1) }, enabled = name.isNotBlank()) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun InviteStaffDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, Boolean, Boolean, Boolean) -> Unit
) {
    var email by remember { mutableStateOf("") }
    var canPause by remember { mutableStateOf(true) }
    var canTransfer by remember { mutableStateOf(false) }
    var canWalkIn by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Invite Staff Member") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Staff Google Email") }, singleLine = true)
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Can Pause Queue")
                    Switch(checked = canPause, onCheckedChange = { canPause = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Can Transfer Tokens")
                    Switch(checked = canTransfer, onCheckedChange = { canTransfer = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Can Add Walk-Ins")
                    Switch(checked = canWalkIn, onCheckedChange = { canWalkIn = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(email, canPause, canTransfer, canWalkIn) },
                enabled = email.contains("@") && email.trim().length >= 5
            ) { Text("Send Invite") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
