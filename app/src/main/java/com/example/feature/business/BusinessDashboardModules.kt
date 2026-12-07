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
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Queue
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.common.AppLanguage
import com.example.core.common.UiState
import com.example.core.designsystem.EmptyStateCard
import com.example.core.designsystem.ErrorStateCard
import com.example.core.designsystem.LoadingStateView
import com.example.core.designsystem.StatusPill
import com.example.core.designsystem.StatusTone
import com.example.core.location.GeoPointData
import com.example.core.media.FirestoreBase64Image
import com.example.core.media.FirestorePhotoCodec
import com.example.core.media.ShopPhotosEditorSection
import com.example.core.media.SinglePhotoPickerCard
import com.example.domain.engine.BusinessCategoryBlueprints
import com.example.domain.engine.DashboardModule
import com.example.domain.engine.SlotAvailabilityEngine
import com.example.domain.model.Business
import com.example.domain.model.BusinessCategory
import com.example.domain.model.BusinessFeature
import com.example.domain.model.BusinessReview
import com.example.domain.model.PaymentStatus
import com.example.domain.model.QueueDocument
import com.example.domain.model.QueueStatus
import com.example.domain.model.ServiceItem
import com.example.domain.model.SlotBooking
import com.example.domain.model.SlotBookingStatus
import com.example.domain.model.StaffProfile
import com.example.domain.model.VerificationStatus

fun moduleIcon(module: DashboardModule): ImageVector = when (module) {
    DashboardModule.OVERVIEW -> Icons.Rounded.Dashboard
    DashboardModule.PROFILE -> Icons.Rounded.Storefront
    DashboardModule.CATALOG -> Icons.Rounded.Category
    DashboardModule.BOOKINGS -> Icons.Rounded.CalendarMonth
    DashboardModule.AVAILABILITY -> Icons.Rounded.EventAvailable
    DashboardModule.WORKING_HOURS -> Icons.Rounded.AccessTime
    DashboardModule.STAFF -> Icons.Rounded.Groups
    DashboardModule.CUSTOMERS -> Icons.Rounded.People
    DashboardModule.REVIEWS -> Icons.Rounded.Star
    DashboardModule.NOTIFICATIONS -> Icons.Rounded.Notifications
    DashboardModule.REPORTS -> Icons.Rounded.Assessment
    DashboardModule.SETTINGS -> Icons.Rounded.Settings
}

@Composable
internal fun DashboardStatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BusinessOverviewModule(
    businesses: List<Business>,
    activeBusiness: Business,
    language: AppLanguage,
    isOnline: Boolean,
    services: List<ServiceItem>,
    slotBookings: List<SlotBooking>,
    staffProfiles: List<StaffProfile>,
    reviews: List<BusinessReview>,
    visibleModules: List<DashboardModule>,
    onSelectBusiness: (String) -> Unit,
    onToggleTemporarilyClosed: (Boolean) -> Unit,
    onOpenModule: (DashboardModule) -> Unit,
    onRegisterAnother: () -> Unit
) {
    val isBn = language == AppLanguage.BENGALI
    val blueprint = remember(activeBusiness.category) {
        BusinessCategoryBlueprints.forCategory(activeBusiness.categoryEnum())
    }
    val verificationTone = when (activeBusiness.verificationEnum()) {
        VerificationStatus.VERIFIED -> StatusTone.OPEN
        VerificationStatus.PENDING_VERIFICATION -> StatusTone.PAUSED
        VerificationStatus.REJECTED -> StatusTone.CLOSED
    }
    val openStatus = remember(activeBusiness.id, activeBusiness.temporarilyClosed, activeBusiness.workingDays, activeBusiness.openTime, activeBusiness.closeTime, activeBusiness.holidays) {
        BusinessCategoryBlueprints.evaluateOpenStatus(activeBusiness)
    }
    val openTone = when (openStatus.state) {
        com.example.domain.engine.BusinessOpenState.OPEN_NOW -> StatusTone.OPEN
        com.example.domain.engine.BusinessOpenState.HOLIDAY_TODAY,
        com.example.domain.engine.BusinessOpenState.TEMPORARILY_CLOSED -> StatusTone.CLOSED
        com.example.domain.engine.BusinessOpenState.CLOSED_NOW -> StatusTone.PAUSED
    }
    val avgRating = if (reviews.isNotEmpty()) {
        String.format("%.1f★", reviews.map { it.rating.toDouble() }.average())
    } else "—"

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

        // Main Status & Quick Open/Close Hero Card
        item {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!activeBusiness.coverImageBase64.isNullOrBlank()) {
                        FirestoreBase64Image(
                            base64 = activeBusiness.coverImageBase64,
                            contentDescription = activeBusiness.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill(activeBusiness.verificationStatus.replace("_", " "), verificationTone)
                        StatusPill(
                            if (isBn) activeBusiness.categoryEnum().bengaliName else activeBusiness.categoryEnum().displayName,
                            StatusTone.INFO
                        )
                        StatusPill(
                            if (isBn) openStatus.labelBn else openStatus.labelEn,
                            openTone
                        )
                        if (activeBusiness.suspended) StatusPill("SUSPENDED", StatusTone.CLOSED)
                    }
                    Text(activeBusiness.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(
                        "${activeBusiness.address}, ${activeBusiness.city} • ${if (isBn) openStatus.detailBn else openStatus.detailEn}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!activeBusiness.verificationNotes.isNullOrBlank()) {
                        Text(
                            "Admin Note: ${activeBusiness.verificationNotes}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                if (isBn) "সাময়িকভাবে দোকান বন্ধ রাখুন" else "Temporarily Close Shop",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                if (isBn) "চালু করলে গ্রাহকদের কাছে এখন বন্ধ দেখাবে" else "Immediately shows 'Temporarily Closed' to nearby customers",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = activeBusiness.isTemporarilyClosedNow(),
                            onCheckedChange = onToggleTemporarilyClosed,
                            enabled = isOnline,
                            modifier = Modifier.testTag("overview_temp_close_switch")
                        )
                    }
                }
            }
        }

        // Real Live Shop KPIs
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                DashboardStatCard(
                    label = if (isBn) "সক্রিয় সেবা" else "Available",
                    value = "${services.count { it.isCurrentlyAvailable() }}/${services.size}",
                    modifier = Modifier.weight(1f)
                )
                DashboardStatCard(
                    label = if (isBn) "কর্মী উপস্থিত" else "Team On Duty",
                    value = staffProfiles.count { it.available }.toString(),
                    modifier = Modifier.weight(1f)
                )
                DashboardStatCard(
                    label = if (isBn) "রেটিং" else "Rating",
                    value = avgRating,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Beginner Setup Tip
        item {
            Card(
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(Icons.Rounded.Lightbulb, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            if (isBn) "সহজ পরিচালনা গাইড" else "Category Tip (${activeBusiness.categoryEnum().displayName})",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            if (isBn) blueprint.setupTipBn else blueprint.setupTipEn,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }

        // Dynamic Module Launcher (Shows ONLY enabled modules)
        item {
            Text(
                text = if (isBn) "আপনার ব্যবসার মডিউলসমূহ" else "Your Active Management Modules",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        val launchable = visibleModules.filter { it != DashboardModule.OVERVIEW }
        items(launchable.chunked(2)) { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                pair.forEach { mod ->
                    val dynamicLabel = when (mod) {
                        DashboardModule.CATALOG -> if (isBn) blueprint.catalogTitleBn else blueprint.catalogTitleEn
                        DashboardModule.BOOKINGS -> if (isBn) blueprint.bookingTitleBn else blueprint.bookingTitleEn
                        DashboardModule.STAFF -> if (isBn) blueprint.staffTitleBn else blueprint.staffTitleEn
                        else -> if (isBn) mod.titleBn else mod.titleEn
                    }
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .weight(1f)
                            .clickable { onOpenModule(mod) }
                            .testTag("module_card_${mod.name}")
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(
                                imageVector = moduleIcon(mod),
                                contentDescription = dynamicLabel,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Text(
                                text = dynamicLabel,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = mod.subtitleEn,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (pair.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onRegisterAnother,
                modifier = Modifier.fillMaxWidth().testTag("register_another_business_button")
            ) {
                Icon(Icons.Rounded.Storefront, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isBn) "আরেকটি ব্যবসা বা শাখা যোগ করুন" else "Register Another Business / Branch")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BusinessProfileModule(
    business: Business,
    language: AppLanguage,
    isOnline: Boolean,
    onSaveProfile: (String, BusinessCategory, String?, String, String, String?, String, String, String?) -> Unit,
    onSavePhotos: (String?, List<String>) -> Unit,
    onSaveLocation: (Double, Double, String?) -> Unit
) {
    val isBn = language == AppLanguage.BENGALI
    var name by remember(business.id, business.name) { mutableStateOf(business.name) }
    var category by remember(business.id, business.category) { mutableStateOf(business.categoryEnum()) }
    var description by remember(business.id, business.description) { mutableStateOf(business.description.orEmpty()) }
    var address by remember(business.id, business.address) { mutableStateOf(business.address) }
    var city by remember(business.id, business.city) { mutableStateOf(business.city) }
    var phone by remember(business.id, business.contactPhone) { mutableStateOf(business.contactPhone.orEmpty()) }
    var timezone by remember(business.id, business.timezone) { mutableStateOf(business.timezone) }
    var currencyCode by remember(business.id, business.currencyCode) { mutableStateOf(business.currencyCode ?: "INR") }
    var paymentInstructions by remember(business.id, business.paymentInstructions) { mutableStateOf(business.paymentInstructions.orEmpty()) }
    var coverImageBase64 by remember(business.id, business.coverImageBase64) { mutableStateOf(business.coverImageBase64) }
    var galleryImagesBase64 by remember(business.id, business.galleryImagesBase64) {
        mutableStateOf(business.galleryImagesBase64.orEmpty())
    }

    var selectedLocation by remember(business.id, business.latitude, business.longitude) {
        mutableStateOf(if (business.hasCoordinates()) GeoPointData(business.latitude!!, business.longitude!!) else null)
    }
    var mapsUrl by remember(business.id, business.googleMapsUrl) { mutableStateOf(business.googleMapsUrl) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().testTag("business_profile_module")
    ) {
        item {
            Text(
                if (isBn) "ব্যবসার প্রোফাইল ও ফটো" else "Edit Business Profile & Photos",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }
        item {
            ShopPhotosEditorSection(
                coverPhotoBase64 = coverImageBase64,
                galleryPhotosBase64 = galleryImagesBase64,
                isBn = isBn,
                isOnline = isOnline,
                showSaveButton = true,
                onCoverPhotoChanged = { coverImageBase64 = it },
                onGalleryPhotosChanged = { galleryImagesBase64 = it },
                onSavePhotosClick = { onSavePhotos(coverImageBase64, galleryImagesBase64) }
            )
        }
        item {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Business Name *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Text("Category", style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BusinessCategory.entries.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(if (isBn) cat.bengaliName else cat.displayName) }
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("Street Address *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = city,
                    onValueChange = { city = it },
                    label = { Text("City *") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Contact Phone") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = timezone,
                    onValueChange = { timezone = it },
                    label = { Text("Timezone") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("INR", "BDT", "USD").forEach { code ->
                        FilterChip(selected = currencyCode == code, onClick = { currencyCode = code }, label = { Text(code) })
                    }
                }
            }
        }
        item {
            OutlinedTextField(
                value = paymentInstructions,
                onValueChange = { paymentInstructions = it },
                label = { Text("Payment Instructions (UPI / Cash / bKash / Card)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            Button(
                onClick = {
                    onSaveProfile(name, category, description, address, city, phone, timezone, currencyCode, paymentInstructions)
                },
                enabled = isOnline && name.trim().length >= 2 && address.trim().length >= 3 && city.trim().length >= 2,
                modifier = Modifier.fillMaxWidth().testTag("save_business_profile_button")
            ) {
                Text(if (isBn) "প্রোফাইল সংরক্ষণ করুন" else "Save Profile Changes")
            }
        }
        item {
            BusinessLocationPickerCard(
                selectedLocation = selectedLocation,
                googleMapsUrl = mapsUrl,
                addressQuery = "$name, $address, $city",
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
    }
}

@Composable
fun BusinessCatalogModule(
    business: Business,
    language: AppLanguage,
    isOnline: Boolean,
    servicesState: UiState<List<ServiceItem>>,
    staffProfiles: List<StaffProfile>,
    onCreateItem: (String, String?, String, Int, Int, String, Double?, Double?, Boolean, Int?, Int?, String?, String?, String?, String?) -> Unit,
    onUpdateItem: (String, String, String?, Int, Double?, Double?, Boolean, Int?, Int?, String?, String?, String?, String?) -> Unit,
    onToggleAvailability: (String, Boolean) -> Unit,
    onDeleteItem: (String) -> Unit
) {
    val isBn = language == AppLanguage.BENGALI
    val blueprint = remember(business.category) { BusinessCategoryBlueprints.forCategory(business.categoryEnum()) }
    val currency = business.effectiveCurrencySymbol()

    var searchQuery by remember { mutableStateOf("") }
    var showEditorFor by remember { mutableStateOf<ServiceItem?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<ServiceItem?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().testTag("business_catalog_module")
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        if (isBn) blueprint.catalogTitleBn else blueprint.catalogTitleEn,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Toggle availability or stock anytime — customers see updates live.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = { showCreateDialog = true },
                    enabled = isOnline,
                    modifier = Modifier.testTag("add_catalog_item_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add")
                }
            }
        }
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search ${blueprint.catalogTitleEn.lowercase()}...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        when (servicesState) {
            is UiState.Loading -> item { LoadingStateView("Loading catalog...") }
            is UiState.Error -> item { ErrorStateCard(servicesState.message, servicesState.isPermissionDenied) }
            is UiState.Success -> {
                val filtered = servicesState.data.filter { item ->
                    val q = searchQuery.trim().lowercase()
                    q.isEmpty() || item.name.lowercase().contains(q) ||
                        item.categoryTag.orEmpty().lowercase().contains(q)
                }
                if (filtered.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Category,
                            title = "No ${blueprint.catalogTitleEn.lowercase()} yet",
                            body = "Add your first ${blueprint.itemSingularEn.lowercase()} (${blueprint.examplePlaceholderEn}).",
                            actionLabel = "Add ${blueprint.itemSingularEn}",
                            onAction = { showCreateDialog = true }
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { svc ->
                        val availableNow = svc.isCurrentlyAvailable()
                        Card(
                            shape = MaterialTheme.shapes.large,
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    if (!svc.imageBase64.isNullOrBlank()) {
                                        FirestoreBase64Image(
                                            base64 = svc.imageBase64,
                                            contentDescription = svc.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(76.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(svc.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                                if (!svc.categoryTag.isNullOrBlank()) {
                                                    Text(svc.categoryTag, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                                }
                                            }
                                            StatusPill(
                                                label = if (availableNow) (if (isBn) "উপলব্ধ" else "Available")
                                                else (if (isBn) "স্টক শেষ / বন্ধ" else "Unavailable"),
                                                tone = if (availableNow) StatusTone.OPEN else StatusTone.CLOSED
                                            )
                                        }
                                        if (!svc.description.isNullOrBlank()) {
                                            Text(svc.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (svc.offerPrice != null && svc.price != null && svc.offerPrice < svc.price) {
                                        Text(
                                            "$currency${svc.offerPrice}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            "$currency${svc.price}",
                                            style = MaterialTheme.typography.bodySmall,
                                            textDecoration = TextDecoration.LineThrough,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else if (svc.price != null && svc.price > 0) {
                                        Text(
                                            "$currency${svc.price}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    Text(
                                        buildString {
                                            append("${svc.estimatedDurationMinutes} min")
                                            if (!svc.unitLabel.isNullOrBlank()) append(" • ${svc.unitLabel}")
                                            if (svc.stockQuantity != null) append(" • Stock: ${svc.stockQuantity}")
                                            if (svc.capacity != null) append(" • Cap: ${svc.capacity}")
                                            if (!svc.assignedStaffName.isNullOrBlank()) append(" • ${svc.assignedStaffName}")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(if (blueprint.supportsStock) "In Stock" else "Available", style = MaterialTheme.typography.labelMedium)
                                        Switch(
                                            checked = svc.available != false,
                                            onCheckedChange = { onToggleAvailability(svc.id, it) },
                                            enabled = isOnline,
                                            modifier = Modifier.testTag("toggle_item_${svc.id}")
                                        )
                                    }
                                    Row {
                                        IconButton(onClick = { showEditorFor = svc }, enabled = isOnline) {
                                            Icon(Icons.Rounded.Edit, contentDescription = "Edit ${svc.name}")
                                        }
                                        IconButton(onClick = { pendingDelete = svc }, enabled = isOnline) {
                                            Icon(Icons.Rounded.Delete, contentDescription = "Delete ${svc.name}", tint = MaterialTheme.colorScheme.error)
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

    if (showCreateDialog || showEditorFor != null) {
        val editing = showEditorFor
        CatalogItemEditorDialog(
            business = business,
            language = language,
            existing = editing,
            staffProfiles = staffProfiles,
            onDismiss = {
                showCreateDialog = false
                showEditorFor = null
            },
            onSave = { name, desc, prefix, dur, price, offer, avail, stock, cap, unit, staffName, tag, imageBase64 ->
                if (editing == null) {
                    onCreateItem(
                        name, desc, prefix, dur, 200, blueprint.itemTypeCode,
                        price, offer, avail, stock, cap, unit, staffName, tag, imageBase64
                    )
                } else {
                    onUpdateItem(
                        editing.id, name, desc, dur, price, offer, avail, stock, cap, unit, staffName, tag, imageBase64
                    )
                }
                showCreateDialog = false
                showEditorFor = null
            }
        )
    }

    pendingDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Remove ${item.name}?") },
            text = { Text("This removes the item from your business catalog immediately.") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteItem(item.id)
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
private fun CatalogItemEditorDialog(
    business: Business,
    language: AppLanguage,
    existing: ServiceItem?,
    staffProfiles: List<StaffProfile>,
    onDismiss: () -> Unit,
    onSave: (String, String?, String, Int, Double?, Double?, Boolean, Int?, Int?, String?, String?, String?, String?) -> Unit
) {
    val isBn = language == AppLanguage.BENGALI
    val bp = remember(business.category) { BusinessCategoryBlueprints.forCategory(business.categoryEnum()) }
    val currency = business.effectiveCurrencySymbol()

    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var description by remember { mutableStateOf(existing?.description.orEmpty()) }
    var imageBase64 by remember { mutableStateOf(existing?.imageBase64) }
    var prefix by remember { mutableStateOf(existing?.tokenPrefix ?: "S") }
    var duration by remember { mutableStateOf((existing?.estimatedDurationMinutes?.toInt() ?: bp.defaultSlotDurationMinutes).toString()) }
    var price by remember { mutableStateOf(existing?.price?.toString().orEmpty()) }
    var offerPrice by remember { mutableStateOf(existing?.offerPrice?.toString().orEmpty()) }
    var stock by remember { mutableStateOf(existing?.stockQuantity?.toString().orEmpty()) }
    var capacity by remember { mutableStateOf(existing?.capacity?.toString().orEmpty()) }
    var unit by remember { mutableStateOf(existing?.unitLabel ?: bp.unitHint) }
    var tag by remember { mutableStateOf(existing?.categoryTag.orEmpty()) }
    var staffName by remember { mutableStateOf(existing?.assignedStaffName.orEmpty()) }
    var available by remember { mutableStateOf(existing?.available != false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add ${bp.itemSingularEn}" else "Edit ${bp.itemSingularEn}") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    SinglePhotoPickerCard(
                        title = if (isBn) "${bp.itemSingularBn}-এর ফটো" else "${bp.itemSingularEn} Photo",
                        subtitle = if (isBn) "ফটোর পাশে বিবরণ গ্রাহকদের দেখানো হবে" else "Displayed beside description on your shop page",
                        photoBase64 = imageBase64,
                        isBn = isBn,
                        maxDimensionPx = 480,
                        maxBase64Chars = FirestorePhotoCodec.MAX_SERVICE_BASE64_CHARS,
                        aspectRatio = 4f / 3f,
                        testTagPrefix = "catalog_item_photo",
                        onPhotoChanged = { imageBase64 = it }
                    )
                }
                item {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("${bp.itemSingularEn} Name *") }, singleLine = true)
                }
                item {
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it.take(300) },
                        label = { Text(if (isBn) "বিস্তারিত বিবরণ (ঐচ্ছিক)" else "Description (shown beside photo)") },
                        minLines = 2,
                        maxLines = 4
                    )
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = price,
                            onValueChange = { price = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Price ($currency)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        if (bp.supportsOffers) {
                            OutlinedTextField(
                                value = offerPrice,
                                onValueChange = { offerPrice = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text("Offer ($currency)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = duration,
                            onValueChange = { duration = it.filter(Char::isDigit) },
                            label = { Text("Duration (min)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = unit,
                            onValueChange = { unit = it },
                            label = { Text("Unit") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                if (bp.supportsStock || bp.supportsCapacityPerItem) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (bp.supportsStock) {
                                OutlinedTextField(
                                    value = stock,
                                    onValueChange = { stock = it.filter(Char::isDigit) },
                                    label = { Text("Stock Qty") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (bp.supportsCapacityPerItem) {
                                OutlinedTextField(
                                    value = capacity,
                                    onValueChange = { capacity = it.filter(Char::isDigit) },
                                    label = { Text("Capacity / Seats") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
                item {
                    OutlinedTextField(value = tag, onValueChange = { tag = it }, label = { Text("Section / Tag (e.g. Starters, AC Rooms)") }, singleLine = true)
                }
                if (staffProfiles.isNotEmpty()) {
                    item {
                        Text("Assign Staff (Optional)", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(selected = staffName.isBlank(), onClick = { staffName = "" }, label = { Text("Any") })
                            }
                            items(staffProfiles, key = { it.id }) { sp ->
                                FilterChip(selected = staffName == sp.name, onClick = { staffName = sp.name }, label = { Text(sp.name) })
                            }
                        }
                    }
                }
                if (existing == null) {
                    item {
                        OutlinedTextField(
                            value = prefix,
                            onValueChange = { prefix = it.uppercase().filter(Char::isLetterOrDigit).take(4) },
                            label = { Text("Queue Prefix (e.g. A, S1)") },
                            singleLine = true
                        )
                    }
                }
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Available for Customers")
                        Switch(checked = available, onCheckedChange = { available = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        name,
                        description.ifBlank { null },
                        prefix.ifBlank { "S" },
                        (duration.toIntOrNull() ?: bp.defaultSlotDurationMinutes).coerceIn(5, 240),
                        price.toDoubleOrNull(),
                        offerPrice.toDoubleOrNull(),
                        available,
                        stock.toIntOrNull(),
                        capacity.toIntOrNull(),
                        unit.ifBlank { null },
                        staffName.ifBlank { null },
                        tag.ifBlank { null },
                        imageBase64
                    )
                },
                enabled = name.trim().length >= 2
            ) { Text(if (existing == null) "Add" else "Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BusinessBookingsAndQueueModule(
    business: Business,
    language: AppLanguage,
    isOnline: Boolean,
    services: List<ServiceItem>,
    slotBookingsState: UiState<List<SlotBooking>>,
    queuesState: UiState<List<QueueDocument>>,
    onUpdateBookingStatus: (String, SlotBookingStatus, PaymentStatus?) -> Unit,
    onCancelBooking: (SlotBooking) -> Unit,
    onOpenTodayQueue: (ServiceItem) -> Unit,
    onChangeQueueStatus: (String, QueueStatus) -> Unit
) {
    val isBn = language == AppLanguage.BENGALI
    val blueprint = remember(business.category) { BusinessCategoryBlueprints.forCategory(business.categoryEnum()) }
    val hasQueue = BusinessCategoryBlueprints.hasFeature(business, BusinessFeature.QUEUE)
    val hasBooking = BusinessCategoryBlueprints.hasFeature(business, BusinessFeature.BOOKING) ||
        BusinessCategoryBlueprints.hasFeature(business, BusinessFeature.DELIVERY)
    val hasPayments = BusinessCategoryBlueprints.hasFeature(business, BusinessFeature.PAYMENTS)

    var showQueueSubTab by remember(business.id, hasBooking, hasQueue) { mutableStateOf(!hasBooking && hasQueue) }
    var statusFilter by remember { mutableStateOf<SlotBookingStatus?>(null) }
    var pendingCancel by remember { mutableStateOf<SlotBooking?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().testTag("business_bookings_module")
    ) {
        item {
            Text(
                if (isBn) blueprint.bookingTitleBn else blueprint.bookingTitleEn,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }

        if (hasBooking && hasQueue) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !showQueueSubTab,
                        onClick = { showQueueSubTab = false },
                        label = { Text(if (isBn) "স্লট বুকিং ও অর্ডার" else "Slot Bookings & Orders") }
                    )
                    FilterChip(
                        selected = showQueueSubTab,
                        onClick = { showQueueSubTab = true },
                        label = { Text(if (isBn) "লাইভ ওয়েটিং কিউ" else "Live Waiting Queue") }
                    )
                }
            }
        }

        if (!showQueueSubTab && hasBooking) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(selected = statusFilter == null, onClick = { statusFilter = null }, label = { Text("All") })
                    }
                    items(SlotBookingStatus.entries) { st ->
                        FilterChip(
                            selected = statusFilter == st,
                            onClick = { statusFilter = if (statusFilter == st) null else st },
                            label = { Text(if (isBn) st.bengaliLabel else st.label) }
                        )
                    }
                }
            }

            when (slotBookingsState) {
                is UiState.Loading -> item { LoadingStateView("Loading live bookings...") }
                is UiState.Error -> item { ErrorStateCard(slotBookingsState.message, slotBookingsState.isPermissionDenied) }
                is UiState.Success -> {
                    val list = slotBookingsState.data.filter { statusFilter == null || it.statusEnum() == statusFilter }
                    if (list.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.CalendarMonth,
                                title = "No bookings yet",
                                body = "Confirmed customer appointments, table/room reservations, and orders appear here in real time."
                            )
                        }
                    } else {
                        items(list, key = { it.id }) { booking ->
                            val st = booking.statusEnum()
                            val tone = when (st) {
                                SlotBookingStatus.PENDING -> StatusTone.PAUSED
                                SlotBookingStatus.CONFIRMED, SlotBookingStatus.CHECKED_IN, SlotBookingStatus.IN_PROGRESS -> StatusTone.OPEN
                                SlotBookingStatus.COMPLETED -> StatusTone.NEUTRAL
                                SlotBookingStatus.CANCELLED -> StatusTone.CLOSED
                            }
                            Card(
                                shape = MaterialTheme.shapes.large,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                        Text(booking.serviceName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                        StatusPill(if (isBn) st.bengaliLabel else st.label, tone)
                                    }
                                    Text(
                                        "${booking.customerName}${booking.customerPhone?.let { " • $it" } ?: ""}",
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        "${booking.dateKey}${booking.checkOutDateKey?.let { " → $it" } ?: ""} • " +
                                            "${SlotAvailabilityEngine.formatMinutes(booking.startMinute.toInt())} - ${SlotAvailabilityEngine.formatMinutes(booking.endMinute.toInt())} • Qty ${booking.quantity}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (!booking.staffName.isNullOrBlank()) {
                                        Text("Assigned: ${booking.staffName}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (!booking.deliveryAddress.isNullOrBlank()) {
                                        Text("${booking.deliveryModeEnum().label}: ${booking.deliveryAddress}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (!booking.notes.isNullOrBlank()) {
                                        Text("Note: ${booking.notes}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (hasPayments && booking.totalPrice > 0.0) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                "${business.effectiveCurrencySymbol()}${booking.totalPrice}",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            StatusPill(
                                                booking.paymentStatusEnum().label,
                                                if (booking.paymentStatusEnum() == PaymentStatus.PAID) StatusTone.OPEN else StatusTone.INFO
                                            )
                                        }
                                    }
                                    if (st != SlotBookingStatus.COMPLETED && st != SlotBookingStatus.CANCELLED) {
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (st == SlotBookingStatus.PENDING) {
                                                Button(
                                                    onClick = { onUpdateBookingStatus(booking.id, SlotBookingStatus.CONFIRMED, null) },
                                                    enabled = isOnline
                                                ) { Text("Confirm") }
                                            }
                                            if (st == SlotBookingStatus.CONFIRMED) {
                                                FilledTonalButton(
                                                    onClick = { onUpdateBookingStatus(booking.id, SlotBookingStatus.CHECKED_IN, null) },
                                                    enabled = isOnline
                                                ) { Text("Check In") }
                                            }
                                            if (st == SlotBookingStatus.CONFIRMED || st == SlotBookingStatus.CHECKED_IN) {
                                                FilledTonalButton(
                                                    onClick = { onUpdateBookingStatus(booking.id, SlotBookingStatus.IN_PROGRESS, null) },
                                                    enabled = isOnline
                                                ) { Text("Start") }
                                            }
                                            Button(
                                                onClick = { onUpdateBookingStatus(booking.id, SlotBookingStatus.COMPLETED, if (hasPayments) PaymentStatus.PAID else null) },
                                                enabled = isOnline
                                            ) { Text("Complete") }
                                            if (hasPayments && booking.paymentStatusEnum() != PaymentStatus.PAID) {
                                                OutlinedButton(
                                                    onClick = { onUpdateBookingStatus(booking.id, st, PaymentStatus.PAID) },
                                                    enabled = isOnline
                                                ) { Text("Mark Paid") }
                                            }
                                            TextButton(
                                                onClick = { pendingCancel = booking },
                                                enabled = isOnline,
                                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                            ) { Text("Cancel") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else if (hasQueue) {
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
                                body = "Add a service first, then open today's date-partitioned queue."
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

    pendingCancel?.let { booking ->
        AlertDialog(
            onDismissRequest = { pendingCancel = null },
            title = { Text("Cancel Booking?") },
            text = { Text("Cancel ${booking.customerName}'s booking for ${booking.serviceName}? The time slot will be released immediately for other customers.") },
            confirmButton = {
                Button(
                    onClick = {
                        onCancelBooking(booking)
                        pendingCancel = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Cancel Booking") }
            },
            dismissButton = { TextButton(onClick = { pendingCancel = null }) { Text("Keep") } }
        )
    }
}
