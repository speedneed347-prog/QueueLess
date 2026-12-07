package com.example.feature.business

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.core.common.AppLanguage
import com.example.core.common.UiState
import com.example.core.designsystem.ErrorStateCard
import com.example.core.designsystem.LoadingStateView
import com.example.core.designsystem.OfflineStatusBanner
import com.example.domain.engine.BusinessCategoryBlueprints
import com.example.domain.engine.DashboardModule
import com.example.domain.model.AppRole
import com.example.domain.model.Business
import com.example.feature.session.SessionViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BusinessWorkspace(
    sessionViewModel: SessionViewModel,
    language: AppLanguage = AppLanguage.ENGLISH,
    isOnline: Boolean,
    onSwitchWorkspace: (AppRole) -> Unit
) {
    val isBn = language == AppLanguage.BENGALI
    var currentModule by remember { mutableStateOf(DashboardModule.OVERVIEW) }
    var showRegisterForm by remember { mutableStateOf(false) }
    var showAddCounterDialog by remember { mutableStateOf(false) }
    var showInviteStaffDialog by remember { mutableStateOf(false) }

    val ownedState by sessionViewModel.ownedBusinesses.collectAsStateWithLifecycle()
    val activeBusiness by sessionViewModel.activeOwnedBusiness.collectAsStateWithLifecycle()
    val servicesState by sessionViewModel.activeBusinessServices.collectAsStateWithLifecycle()
    val countersState by sessionViewModel.activeBusinessCounters.collectAsStateWithLifecycle()
    val queuesState by sessionViewModel.activeBusinessQueues.collectAsStateWithLifecycle()
    val staffProfilesState by sessionViewModel.activeBusinessStaffProfiles.collectAsStateWithLifecycle()
    val slotBookingsState by sessionViewModel.activeBusinessSlotBookings.collectAsStateWithLifecycle()
    val reviewsState by sessionViewModel.activeBusinessReviews.collectAsStateWithLifecycle()
    val notificationsState by sessionViewModel.notifications.collectAsStateWithLifecycle()
    val savedDraftJson by sessionViewModel.savedOnboardingDraftJson.collectAsStateWithLifecycle()

    val businesses = (ownedState as? UiState.Success)?.data.orEmpty()
    val biz = activeBusiness ?: businesses.firstOrNull()
    val inRegistrationMode = ownedState is UiState.Success && (businesses.isEmpty() || showRegisterForm)

    val visibleModules = remember(biz?.id, biz?.category, biz?.enabledFeatures) {
        if (biz != null) BusinessCategoryBlueprints.visibleModulesFor(biz)
        else listOf(DashboardModule.OVERVIEW)
    }

    LaunchedEffect(visibleModules) {
        if (!visibleModules.contains(currentModule)) {
            currentModule = DashboardModule.OVERVIEW
        }
    }

    val bottomNavModules = remember(visibleModules) {
        buildList {
            add(DashboardModule.OVERVIEW)
            if (visibleModules.contains(DashboardModule.CATALOG)) add(DashboardModule.CATALOG)
            add(DashboardModule.WORKING_HOURS)
            if (visibleModules.contains(DashboardModule.STAFF)) add(DashboardModule.STAFF)
            add(DashboardModule.SETTINGS)
        }.take(5)
    }

    BackHandler {
        when {
            showRegisterForm && businesses.isNotEmpty() -> showRegisterForm = false
            currentModule != DashboardModule.OVERVIEW -> currentModule = DashboardModule.OVERVIEW
            else -> onSwitchWorkspace(AppRole.CUSTOMER)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (!inRegistrationMode && currentModule != DashboardModule.OVERVIEW) {
                        IconButton(onClick = { currentModule = DashboardModule.OVERVIEW }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back to Overview")
                        }
                    }
                },
                title = {
                    Column {
                        Text(
                            text = when {
                                inRegistrationMode -> if (isBn) "নতুন ব্যবসা নিবন্ধন" else "Smart Business Setup"
                                biz != null -> biz.name
                                else -> "Business Console"
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = FontWeight.Bold
                        )
                        val subtitle = when {
                            inRegistrationMode -> if (isBn) "ধাপে ধাপে সহজ সেটআপ" else "Step-by-step registration"
                            biz != null -> "${if (isBn) biz.categoryEnum().bengaliName else biz.categoryEnum().displayName} • ${if (isBn) currentModule.titleBn else currentModule.titleEn}"
                            else -> "Universal Owner Workspace"
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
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
        bottomBar = {
            if (!inRegistrationMode && biz != null) {
                NavigationBar {
                    bottomNavModules.forEach { mod ->
                        val shortLabel = when (mod) {
                            DashboardModule.OVERVIEW -> if (isBn) "হোম" else "Overview"
                            DashboardModule.CATALOG -> if (isBn) "তালিকা" else "Catalog"
                            DashboardModule.BOOKINGS -> if (isBn) "বুকিং" else "Bookings"
                            DashboardModule.STAFF -> if (isBn) "কর্মী" else "Staff"
                            DashboardModule.WORKING_HOURS -> if (isBn) "সময়" else "Hours"
                            DashboardModule.SETTINGS -> if (isBn) "সেটিংস" else "Settings"
                            else -> if (isBn) mod.titleBn else mod.titleEn
                        }
                        NavigationBarItem(
                            selected = currentModule == mod,
                            onClick = { currentModule = mod },
                            icon = { Icon(moduleIcon(mod), contentDescription = shortLabel) },
                            label = { Text(shortLabel, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.testTag("biz_nav_${mod.name}")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            OfflineStatusBanner(isOnline = isOnline)

            // Quick horizontal module switcher bar for all enabled modules
            if (!inRegistrationMode && biz != null) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(visibleModules, key = { it.name }) { mod ->
                        FilterChip(
                            selected = currentModule == mod,
                            onClick = { currentModule = mod },
                            label = { Text(if (isBn) mod.titleBn else mod.titleEn) },
                            modifier = Modifier.testTag("module_chip_${mod.name}")
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 780.dp)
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
                        if (inRegistrationMode) {
                            BusinessOnboardingWizard(
                                language = language,
                                isOnline = isOnline,
                                showCancel = businesses.isNotEmpty(),
                                savedDraftJson = savedDraftJson,
                                onSaveDraft = { sessionViewModel.saveBusinessDraft(it) },
                                onClearDraft = { sessionViewModel.clearBusinessDraft() },
                                onCancel = { showRegisterForm = false },
                                onPublish = { draft ->
                                    sessionViewModel.publishUniversalBusiness(
                                        name = draft.name,
                                        category = draft.category,
                                        description = draft.description.ifBlank { null },
                                        address = draft.address,
                                        city = draft.city,
                                        latitude = draft.latitude,
                                        longitude = draft.longitude,
                                        googleMapsUrl = draft.googleMapsUrl,
                                        contactPhone = draft.contactPhone.ifBlank { null },
                                        timezone = draft.timezone,
                                        workingDays = draft.workingDays,
                                        openTime = draft.openTime,
                                        closeTime = draft.closeTime,
                                        slotDurationMinutes = draft.slotDurationMinutes,
                                        capacityPerSlot = draft.capacityPerSlot,
                                        enabledFeatures = draft.enabledFeatures,
                                        customFeatures = draft.customFeatures,
                                        currencyCode = draft.currencyCode,
                                        paymentInstructions = draft.paymentInstructions.ifBlank { null },
                                        coverImageBase64 = draft.coverImageBase64,
                                        galleryImagesBase64 = draft.galleryImagesBase64,
                                        initialItems = draft.items,
                                        initialStaff = draft.staff,
                                        onSuccess = {
                                            showRegisterForm = false
                                            currentModule = DashboardModule.OVERVIEW
                                        }
                                    )
                                }
                            )
                        } else if (biz != null) {
                            val servicesList = (servicesState as? UiState.Success)?.data.orEmpty()
                            val staffList = (staffProfilesState as? UiState.Success)?.data.orEmpty()
                            val bookingsList = (slotBookingsState as? UiState.Success)?.data.orEmpty()
                            val queuesList = (queuesState as? UiState.Success)?.data.orEmpty()
                            val reviewsList = (reviewsState as? UiState.Success)?.data.orEmpty()

                            when (currentModule) {
                                DashboardModule.OVERVIEW -> BusinessOverviewModule(
                                    businesses = businesses,
                                    activeBusiness = biz,
                                    language = language,
                                    isOnline = isOnline,
                                    services = servicesList,
                                    slotBookings = bookingsList,
                                    staffProfiles = staffList,
                                    reviews = reviewsList,
                                    visibleModules = visibleModules,
                                    onSelectBusiness = { sessionViewModel.selectOwnedBusiness(it) },
                                    onToggleTemporarilyClosed = { closed ->
                                        sessionViewModel.toggleTemporarilyClosed(biz.id, closed)
                                    },
                                    onOpenModule = { currentModule = it },
                                    onRegisterAnother = { showRegisterForm = true }
                                )

                                DashboardModule.PROFILE -> BusinessProfileModule(
                                    business = biz,
                                    language = language,
                                    isOnline = isOnline,
                                    onSaveProfile = { name, cat, desc, addr, city, phone, tz, currency, pay ->
                                        sessionViewModel.updateBusinessProfile(
                                            biz.id, name, cat, desc, addr, city, phone, tz, currency, pay
                                        )
                                    },
                                    onSavePhotos = { cover, gallery ->
                                        sessionViewModel.updateBusinessPhotos(biz.id, cover, gallery)
                                    },
                                    onSaveLocation = { lat, lng, url ->
                                        sessionViewModel.updateBusinessLocation(biz.id, lat, lng, url)
                                    }
                                )

                                DashboardModule.CATALOG -> BusinessCatalogModule(
                                    business = biz,
                                    language = language,
                                    isOnline = isOnline,
                                    servicesState = servicesState,
                                    staffProfiles = staffList,
                                    onCreateItem = { name, desc, prefix, dur, maxDaily, itemType, price, offer, avail, stock, cap, unit, staffName, tag, img ->
                                        sessionViewModel.createCatalogItem(
                                            biz.id, name, desc, prefix, dur, maxDaily, itemType,
                                            price, offer, avail, stock, cap, unit, staffName, tag, img
                                        )
                                    },
                                    onUpdateItem = { svcId, name, desc, dur, price, offer, avail, stock, cap, unit, staffName, tag, img ->
                                        sessionViewModel.updateCatalogItem(
                                            biz.id, svcId, name, desc, dur, price, offer, avail, stock, cap, unit, staffName, tag, img
                                        )
                                    },
                                    onToggleAvailability = { svcId, avail ->
                                        sessionViewModel.toggleCatalogItemAvailability(biz.id, svcId, avail)
                                    },
                                    onDeleteItem = { svcId ->
                                        sessionViewModel.deleteCatalogItem(biz.id, svcId)
                                    }
                                )

                                DashboardModule.BOOKINGS -> BusinessBookingsAndQueueModule(
                                    business = biz,
                                    language = language,
                                    isOnline = isOnline,
                                    services = servicesList,
                                    slotBookingsState = slotBookingsState,
                                    queuesState = queuesState,
                                    onUpdateBookingStatus = { bookingId, status, payStatus ->
                                        sessionViewModel.updateSlotBookingStatus(biz.id, bookingId, status, payStatus)
                                    },
                                    onCancelBooking = { booking ->
                                        sessionViewModel.cancelSlotBooking(booking)
                                    },
                                    onOpenTodayQueue = { svc -> sessionViewModel.openTodayQueue(biz, svc) },
                                    onChangeQueueStatus = { id, st -> sessionViewModel.updateQueueStatus(id, st) }
                                )

                                DashboardModule.AVAILABILITY -> BusinessAvailabilityModule(
                                    business = biz,
                                    language = language,
                                    staffProfiles = staffList,
                                    sessionViewModel = sessionViewModel
                                )

                                DashboardModule.WORKING_HOURS -> BusinessWorkingHoursModule(
                                    business = biz,
                                    language = language,
                                    isOnline = isOnline,
                                    onSaveSchedule = { days, open, close, slotDur, cap, closed, holidays ->
                                        sessionViewModel.updateBusinessSchedule(
                                            biz.id, days, open, close, slotDur, cap, closed, holidays
                                        )
                                    }
                                )

                                DashboardModule.STAFF -> BusinessStaffManagementModule(
                                    business = biz,
                                    language = language,
                                    isOnline = isOnline,
                                    staffProfilesState = staffProfilesState,
                                    countersState = countersState,
                                    onCreateStaff = { name, role, spec, phone, email, days, start, end ->
                                        sessionViewModel.createStaffProfile(biz.id, name, role, spec, phone, email, days, start, end)
                                    },
                                    onToggleStaffAvailability = { staffId, avail ->
                                        sessionViewModel.toggleStaffAvailability(biz.id, staffId, avail)
                                    },
                                    onDeleteStaff = { staffId ->
                                        sessionViewModel.deleteStaffProfile(biz.id, staffId)
                                    },
                                    onAddCounter = { showAddCounterDialog = true },
                                    onInviteStaff = { showInviteStaffDialog = true }
                                )

                                DashboardModule.CUSTOMERS -> BusinessCustomersModule(
                                    business = biz,
                                    slotBookings = bookingsList
                                )

                                DashboardModule.REVIEWS -> BusinessReviewsModule(
                                    reviewsState = reviewsState
                                )

                                DashboardModule.NOTIFICATIONS -> BusinessNotificationsModule(
                                    notificationsState = notificationsState,
                                    onMarkRead = { sessionViewModel.markNotificationRead(it) }
                                )

                                DashboardModule.REPORTS -> BusinessReportsModule(
                                    business = biz,
                                    slotBookings = bookingsList,
                                    queues = queuesList,
                                    services = servicesList
                                )

                                DashboardModule.SETTINGS -> BusinessSettingsModule(
                                    business = biz,
                                    language = language,
                                    isOnline = isOnline,
                                    onSaveFeatures = { features, custom ->
                                        sessionViewModel.updateBusinessFeatures(biz.id, features, custom)
                                    },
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
