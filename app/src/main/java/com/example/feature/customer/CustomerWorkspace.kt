package com.example.feature.customer

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.ConfirmationNumber
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.common.AppLanguage
import com.example.core.common.LocalAppStrings
import com.example.core.common.ThemePreference
import com.example.core.common.UiState
import com.example.core.database.LocalAppPreferences
import com.example.core.designsystem.EmptyStateCard
import com.example.core.designsystem.ErrorStateCard
import com.example.core.designsystem.LargeTokenNumberChip
import com.example.core.designsystem.LoadingStateView
import com.example.core.designsystem.OfflineStatusBanner
import com.example.core.designsystem.StatusPill
import com.example.core.designsystem.StatusTone
import com.example.core.designsystem.VerifiedBadge
import com.example.core.location.GeoPointData
import com.example.core.location.LocationHelper
import com.example.domain.engine.BusinessCategoryBlueprints
import com.example.domain.engine.SlotAvailabilityEngine
import com.example.domain.model.AppRole
import com.example.domain.model.Booking
import com.example.domain.model.Business
import com.example.domain.model.BusinessCategory
import com.example.domain.model.BusinessFeature
import com.example.domain.model.ServiceItem
import com.example.domain.model.SlotBooking
import com.example.domain.model.SlotBookingStatus
import com.example.domain.model.TokenStatus
import com.example.feature.session.SessionViewModel
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

private enum class CustomerTab { HOME, TOKENS, DISCOVER, ALERTS, PROFILE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerWorkspace(
    firebaseUser: FirebaseUser,
    sessionViewModel: SessionViewModel,
    preferences: LocalAppPreferences,
    isOnline: Boolean,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeChange: (ThemePreference) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onSwitchWorkspace: (AppRole) -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var currentTab by remember { mutableStateOf(CustomerTab.HOME) }
    var selectedBusiness by remember { mutableStateOf<Business?>(null) }

    var hasLocationPermission by remember { mutableStateOf(LocationHelper.hasLocationPermission(context)) }
    var customerLocation by remember { mutableStateOf<GeoPointData?>(null) }
    var isLocating by remember { mutableStateOf(false) }

    fun refreshCustomerLocation() {
        scope.launch {
            isLocating = true
            customerLocation = LocationHelper.fetchCurrentDeviceLocation(context)
            isLocating = false
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = granted
        if (granted) {
            refreshCustomerLocation()
        }
    }

    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission && customerLocation == null) {
            refreshCustomerLocation()
        }
    }

    val requestOrRefreshLocation: () -> Unit = {
        if (LocationHelper.hasLocationPermission(context)) {
            hasLocationPermission = true
            refreshCustomerLocation()
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    val profileState by sessionViewModel.userProfile.collectAsStateWithLifecycle()
    val businessesState by sessionViewModel.verifiedBusinesses.collectAsStateWithLifecycle()
    val cachedBusinesses by sessionViewModel.cachedBusinesses.collectAsStateWithLifecycle()
    val favorites by sessionViewModel.favorites.collectAsStateWithLifecycle()
    val bookingsState by sessionViewModel.bookings.collectAsStateWithLifecycle()
    val slotBookingsState by sessionViewModel.customerSlotBookings.collectAsStateWithLifecycle()
    val cachedBookings by sessionViewModel.cachedBookings.collectAsStateWithLifecycle()
    val notificationsState by sessionViewModel.notifications.collectAsStateWithLifecycle()
    val authorizedRoles by sessionViewModel.authorizedRoles.collectAsStateWithLifecycle()

    val favoriteIds = remember(favorites) { favorites.map { it.businessId }.toSet() }

    if (selectedBusiness != null) {
        val biz = selectedBusiness!!
        BackHandler { selectedBusiness = null }
        CustomerBusinessDetailScreen(
            business = biz,
            customerLocation = customerLocation,
            language = preferences.language,
            isFavorite = favoriteIds.contains(biz.id),
            isOnline = isOnline,
            sessionViewModel = sessionViewModel,
            onBack = { selectedBusiness = null },
            onToggleFavorite = { sessionViewModel.toggleFavorite(biz, favoriteIds.contains(biz.id)) }
        )
        return
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when (currentTab) {
                            CustomerTab.HOME -> strings.appName
                            CustomerTab.TOKENS -> strings.navMyTokens
                            CustomerTab.DISCOVER -> strings.navDiscover
                            CustomerTab.ALERTS -> strings.navNotifications
                            CustomerTab.PROFILE -> strings.navProfile
                        },
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    if (authorizedRoles.isSuperAdmin) {
                        IconButton(
                            onClick = { onSwitchWorkspace(AppRole.SUPER_ADMIN) },
                            modifier = Modifier.testTag("switch_to_admin_action")
                        ) {
                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = "Super Admin")
                        }
                    }
                    IconButton(
                        onClick = { onSwitchWorkspace(AppRole.BUSINESS_OWNER) },
                        modifier = Modifier.testTag("switch_to_business_action")
                    ) {
                        Icon(Icons.Rounded.Storefront, contentDescription = "Business Owner Workspace")
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = currentTab == CustomerTab.HOME,
                    onClick = { currentTab = CustomerTab.HOME },
                    icon = { Icon(if (currentTab == CustomerTab.HOME) Icons.Rounded.Home else Icons.Outlined.Home, contentDescription = strings.navHome) },
                    label = { Text(strings.navHome, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("customer_tab_home")
                )
                NavigationBarItem(
                    selected = currentTab == CustomerTab.TOKENS,
                    onClick = { currentTab = CustomerTab.TOKENS },
                    icon = { Icon(if (currentTab == CustomerTab.TOKENS) Icons.Rounded.ConfirmationNumber else Icons.Outlined.ConfirmationNumber, contentDescription = strings.navMyTokens) },
                    label = { Text(strings.navMyTokens, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("customer_tab_tokens")
                )
                NavigationBarItem(
                    selected = currentTab == CustomerTab.DISCOVER,
                    onClick = { currentTab = CustomerTab.DISCOVER },
                    icon = { Icon(if (currentTab == CustomerTab.DISCOVER) Icons.Rounded.Explore else Icons.Outlined.Explore, contentDescription = strings.navDiscover) },
                    label = { Text(strings.navDiscover, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("customer_tab_discover")
                )
                NavigationBarItem(
                    selected = currentTab == CustomerTab.ALERTS,
                    onClick = { currentTab = CustomerTab.ALERTS },
                    icon = { Icon(if (currentTab == CustomerTab.ALERTS) Icons.Rounded.Notifications else Icons.Outlined.Notifications, contentDescription = strings.navNotifications) },
                    label = { Text(strings.navNotifications, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("customer_tab_alerts")
                )
                NavigationBarItem(
                    selected = currentTab == CustomerTab.PROFILE,
                    onClick = { currentTab = CustomerTab.PROFILE },
                    icon = { Icon(if (currentTab == CustomerTab.PROFILE) Icons.Rounded.Person else Icons.Outlined.Person, contentDescription = strings.navProfile) },
                    label = { Text(strings.navProfile, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("customer_tab_profile")
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            OfflineStatusBanner(isOnline = isOnline)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .align(Alignment.CenterHorizontally)
            ) {
                when (currentTab) {
                    CustomerTab.HOME -> CustomerHomeTab(
                        displayName = (profileState as? UiState.Success)?.data?.displayName
                            ?: firebaseUser.displayName ?: "Customer",
                        businessesState = businessesState,
                        cachedBusinesses = cachedBusinesses,
                        bookingsState = bookingsState,
                        favoriteIds = favoriteIds,
                        customerLocation = customerLocation,
                        isLocating = isLocating,
                        hasLocationPermission = hasLocationPermission,
                        isOnline = isOnline,
                        language = preferences.language,
                        onRequestLocation = requestOrRefreshLocation,
                        onOpenBusiness = { selectedBusiness = it },
                        onToggleFavorite = { biz -> sessionViewModel.toggleFavorite(biz, favoriteIds.contains(biz.id)) },
                        onGoDiscover = { currentTab = CustomerTab.DISCOVER },
                        onRegisterBusiness = { onSwitchWorkspace(AppRole.BUSINESS_OWNER) }
                    )
                    CustomerTab.TOKENS -> CustomerTokensTab(
                        bookingsState = bookingsState,
                        slotBookingsState = slotBookingsState,
                        cachedBookings = cachedBookings,
                        knownBusinesses = (businessesState as? UiState.Success)?.data.orEmpty(),
                        language = preferences.language,
                        isOnline = isOnline,
                        sessionViewModel = sessionViewModel,
                        onDiscoverClick = { currentTab = CustomerTab.DISCOVER }
                    )
                    CustomerTab.DISCOVER -> CustomerDiscoverTab(
                        businessesState = businessesState,
                        cachedBusinesses = cachedBusinesses,
                        favoriteIds = favoriteIds,
                        customerLocation = customerLocation,
                        isLocating = isLocating,
                        isOnline = isOnline,
                        language = preferences.language,
                        onRequestLocation = requestOrRefreshLocation,
                        onOpenBusiness = { selectedBusiness = it },
                        onToggleFavorite = { biz -> sessionViewModel.toggleFavorite(biz, favoriteIds.contains(biz.id)) }
                    )
                    CustomerTab.ALERTS -> CustomerNotificationsTab(
                        notificationsState = notificationsState,
                        onMarkRead = { sessionViewModel.markNotificationRead(it) }
                    )
                    CustomerTab.PROFILE -> CustomerProfileTab(
                        firebaseUser = firebaseUser,
                        profileState = profileState,
                        preferences = preferences,
                        authorizedRoles = authorizedRoles,
                        onUpdateProfile = { name, phone, lang, notif ->
                            sessionViewModel.updateProfile(name, phone, lang, notif)
                        },
                        onLanguageChange = onLanguageChange,
                        onThemeChange = onThemeChange,
                        onDynamicColorChange = onDynamicColorChange,
                        onSwitchWorkspace = onSwitchWorkspace,
                        onSignOut = onSignOut,
                        onDeleteAccount = onDeleteAccount
                    )
                }
            }
        }
    }
}

@Composable
private fun CustomerHomeTab(
    displayName: String,
    businessesState: UiState<List<Business>>,
    cachedBusinesses: List<Business>,
    bookingsState: UiState<List<Booking>>,
    favoriteIds: Set<String>,
    customerLocation: GeoPointData?,
    isLocating: Boolean,
    hasLocationPermission: Boolean,
    isOnline: Boolean,
    language: AppLanguage,
    onRequestLocation: () -> Unit,
    onOpenBusiness: (Business) -> Unit,
    onToggleFavorite: (Business) -> Unit,
    onGoDiscover: () -> Unit,
    onRegisterBusiness: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isBengali = language == AppLanguage.BENGALI
    val activeBookings = (bookingsState as? UiState.Success)?.data.orEmpty().filter {
        val status = it.statusEnum()
        status == TokenStatus.WAITING || status == TokenStatus.CALLED ||
            status == TokenStatus.CHECKED_IN || status == TokenStatus.SERVING
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize().testTag("customer_home_screen")
    ) {
        item {
            Card(
                shape = MaterialTheme.shapes.extraLarge,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatusPill(label = strings.freeTokenGuarantee, tone = StatusTone.OPEN)
                    Text(
                        text = "Welcome, $displayName",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = "Every normal QueueLess customer token is 100% free. Browse verified clinics, banks, hospitals, and service centres below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
                        Button(onClick = onGoDiscover, modifier = Modifier.testTag("home_discover_button")) {
                            Text(strings.navDiscover)
                        }
                        OutlinedButton(onClick = onRegisterBusiness, modifier = Modifier.testTag("home_register_business_button")) {
                            Text(strings.registerBusinessCta)
                        }
                    }
                }
            }
        }

        if (customerLocation == null) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NearMe,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Column {
                                Text(
                                    text = if (isBengali) "কাছের সেবা কেন্দ্র খুঁজুন" else "Suggest Nearest Services",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (isBengali) {
                                        "আপনার লোকেশন চালু করলে সবচেয়ে কাছের দোকান ও সেবা কেন্দ্র আগে দেখাবে।"
                                    } else {
                                        "Allow GPS to sort verified service centres closest to you."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = onRequestLocation,
                            enabled = !isLocating,
                            modifier = Modifier.testTag("customer_enable_location_button")
                        ) {
                            if (isLocating) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Text(if (hasLocationPermission) "Locate" else if (isBengali) "চালু করুন" else "Enable GPS")
                            }
                        }
                    }
                }
            }
        }

        if (activeBookings.isNotEmpty()) {
            item {
                Text("Active Queue Tokens", style = MaterialTheme.typography.titleMedium)
            }
            items(activeBookings, key = { it.id }) { booking ->
                BookingSummaryCard(booking = booking)
            }
        }

        item {
            Text("Institution Categories", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(BusinessCategory.entries) { cat ->
                    FilterChip(
                        selected = false,
                        onClick = onGoDiscover,
                        label = { Text(if (isBengali) cat.bengaliName else cat.displayName) }
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (customerLocation != null) {
                            if (isBengali) "আপনার কাছের সেবা কেন্দ্র" else "Nearest to You"
                        } else {
                            "Verified Institutions"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (customerLocation != null) {
                        IconButton(
                            onClick = onRequestLocation,
                            modifier = Modifier.size(32.dp)
                        ) {
                            if (isLocating) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.MyLocation,
                                    contentDescription = "Refresh location",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
                TextButton(onClick = onGoDiscover) { Text("View all") }
            }
        }

        val resolvedBusinesses = when {
            !isOnline && cachedBusinesses.isNotEmpty() -> UiState.Success(cachedBusinesses)
            else -> businessesState
        }

        when (resolvedBusinesses) {
            is UiState.Loading -> item { LoadingStateView("Loading verified institutions...") }
            is UiState.Error -> item {
                ErrorStateCard(
                    message = resolvedBusinesses.message,
                    isPermissionDenied = resolvedBusinesses.isPermissionDenied
                )
            }
            is UiState.Success -> {
                if (resolvedBusinesses.data.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Storefront,
                            title = strings.noBusinessesYetTitle,
                            body = strings.noBusinessesYetBody,
                            actionLabel = strings.registerBusinessCta,
                            onAction = onRegisterBusiness
                        )
                    }
                } else {
                    val sortedBusinesses = if (customerLocation != null) {
                        resolvedBusinesses.data.sortedWith(
                            compareBy<Business> {
                                LocationHelper.distanceToBusinessKm(customerLocation, it) ?: Double.MAX_VALUE
                            }.thenBy { it.name.lowercase() }
                        )
                    } else {
                        resolvedBusinesses.data
                    }
                    items(sortedBusinesses.take(8), key = { it.id }) { biz ->
                        BusinessDiscoveryCard(
                            business = biz,
                            distanceKm = LocationHelper.distanceToBusinessKm(customerLocation, biz),
                            isFavorite = favoriteIds.contains(biz.id),
                            language = language,
                            onClick = { onOpenBusiness(biz) },
                            onToggleFavorite = { onToggleFavorite(biz) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomerTokensTab(
    bookingsState: UiState<List<Booking>>,
    slotBookingsState: UiState<List<SlotBooking>>,
    cachedBookings: List<Booking>,
    knownBusinesses: List<Business>,
    language: AppLanguage,
    isOnline: Boolean,
    sessionViewModel: SessionViewModel,
    onDiscoverClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isBn = language == AppLanguage.BENGALI
    val resolvedTokens = if (!isOnline && cachedBookings.isNotEmpty()) UiState.Success(cachedBookings) else bookingsState
    val slotBookings = (slotBookingsState as? UiState.Success)?.data.orEmpty()
    val queueTokens = (resolvedTokens as? UiState.Success)?.data.orEmpty()

    var rescheduleTarget by remember { mutableStateOf<SlotBooking?>(null) }
    var cancelTarget by remember { mutableStateOf<SlotBooking?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().testTag("customer_tokens_screen")
    ) {
        if (slotBookingsState is UiState.Loading && resolvedTokens is UiState.Loading) {
            item { LoadingStateView("Loading your bookings & tokens...") }
        } else if (slotBookings.isEmpty() && queueTokens.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.ConfirmationNumber,
                    title = if (isBn) "কোনো বুকিং বা টোকেন নেই" else strings.noTokensYetTitle,
                    body = if (isBn) "যেকোনো যাচাইকৃত ব্যবসা বেছে নিয়ে অ্যাপয়েন্টমেন্ট, রুম, টেবিল বা অর্ডার বুক করুন।" else strings.noTokensYetBody,
                    actionLabel = strings.navDiscover,
                    onAction = onDiscoverClick
                )
            }
        } else {
            if (slotBookings.isNotEmpty()) {
                item {
                    Text(
                        if (isBn) "আমার বুকিং ও অর্ডারসমূহ (${slotBookings.size})" else "My Bookings & Orders (${slotBookings.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(slotBookings, key = { "slot_${it.id}" }) { booking ->
                    val st = booking.statusEnum()
                    val tone = when (st) {
                        SlotBookingStatus.PENDING -> StatusTone.PAUSED
                        SlotBookingStatus.CONFIRMED, SlotBookingStatus.CHECKED_IN, SlotBookingStatus.IN_PROGRESS -> StatusTone.OPEN
                        SlotBookingStatus.COMPLETED -> StatusTone.NEUTRAL
                        SlotBookingStatus.CANCELLED -> StatusTone.CLOSED
                    }
                    Card(
                        shape = MaterialTheme.shapes.large,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(booking.businessName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                                StatusPill(if (isBn) st.bengaliLabel else st.label, tone)
                            }
                            Text(
                                "${booking.serviceName} • ${if (isBn) booking.bookingTypeEnum().bengaliLabel else booking.bookingTypeEnum().label}",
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
                            if (booking.totalPrice > 0.0) {
                                Text("Total: ${String.format("%.0f", booking.totalPrice)} (${booking.paymentStatusEnum().label})", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                            }
                            if (booking.canCustomerModify()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                                    OutlinedButton(
                                        onClick = { rescheduleTarget = booking },
                                        enabled = isOnline,
                                        modifier = Modifier.testTag("reschedule_booking_${booking.id}")
                                    ) { Text(if (isBn) "সময় পরিবর্তন" else "Reschedule") }
                                    TextButton(
                                        onClick = { cancelTarget = booking },
                                        enabled = isOnline,
                                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                                        modifier = Modifier.testTag("cancel_booking_${booking.id}")
                                    ) { Text(if (isBn) "বাতিল করুন" else "Cancel") }
                                }
                            }
                        }
                    }
                }
            }

            if (queueTokens.isNotEmpty()) {
                item {
                    Text(
                        if (isBn) "লাইভ কিউ টোকেন" else "Queue Tokens",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = strings.approximateWaitDisclaimer,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(queueTokens, key = { "tok_${it.id}" }) { booking ->
                    BookingSummaryCard(booking = booking)
                }
            }
        }
    }

    rescheduleTarget?.let { target ->
        RescheduleBookingDialog(
            booking = target,
            business = knownBusinesses.firstOrNull { it.id == target.businessId },
            isOnline = isOnline,
            sessionViewModel = sessionViewModel,
            onDismiss = { rescheduleTarget = null }
        )
    }

    cancelTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { cancelTarget = null },
            title = { Text("Cancel Booking?") },
            text = { Text("Cancel your booking for ${target.serviceName} at ${target.businessName} on ${target.dateKey}?") },
            confirmButton = {
                Button(
                    onClick = {
                        sessionViewModel.cancelSlotBooking(target)
                        cancelTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Cancel Booking") }
            },
            dismissButton = { TextButton(onClick = { cancelTarget = null }) { Text("Keep") } }
        )
    }
}

@Composable
private fun CustomerDiscoverTab(
    businessesState: UiState<List<Business>>,
    cachedBusinesses: List<Business>,
    favoriteIds: Set<String>,
    customerLocation: GeoPointData?,
    isLocating: Boolean,
    isOnline: Boolean,
    language: AppLanguage,
    onRequestLocation: () -> Unit,
    onOpenBusiness: (Business) -> Unit,
    onToggleFavorite: (Business) -> Unit
) {
    val strings = LocalAppStrings.current
    val isBengali = language == AppLanguage.BENGALI
    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<BusinessCategory?>(null) }
    var sortByNearest by remember { mutableStateOf(true) }

    val resolved = if (!isOnline && cachedBusinesses.isNotEmpty()) UiState.Success(cachedBusinesses) else businessesState

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().testTag("customer_discover_screen")
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(strings.searchPlaceholder) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().testTag("discover_search_input")
            )
        }
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = sortByNearest,
                    onClick = {
                        sortByNearest = true
                        if (customerLocation == null) onRequestLocation()
                    },
                    leadingIcon = {
                        Icon(Icons.Rounded.NearMe, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    label = { Text(if (isBengali) "সবচেয়ে কাছে" else "Nearest") },
                    modifier = Modifier.testTag("discover_sort_nearest")
                )
                FilterChip(
                    selected = !sortByNearest,
                    onClick = { sortByNearest = false },
                    label = { Text("A-Z") },
                    modifier = Modifier.testTag("discover_sort_az")
                )
                if (sortByNearest && customerLocation == null) {
                    TextButton(onClick = onRequestLocation, enabled = !isLocating) {
                        Text(
                            if (isLocating) "Locating..."
                            else if (isBengali) "GPS চালু করুন" else "Enable GPS"
                        )
                    }
                }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All") }
                    )
                }
                items(BusinessCategory.entries) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                        label = { Text(if (isBengali) cat.bengaliName else cat.displayName) }
                    )
                }
            }
        }

        when (resolved) {
            is UiState.Loading -> item { LoadingStateView("Searching verified businesses...") }
            is UiState.Error -> item {
                ErrorStateCard(message = resolved.message, isPermissionDenied = resolved.isPermissionDenied)
            }
            is UiState.Success -> {
                val filtered = resolved.data.filter { biz ->
                    val matchesCategory = selectedCategory == null || biz.categoryEnum() == selectedCategory
                    val q = query.trim().lowercase()
                    val matchesQuery = q.isEmpty() ||
                        biz.name.lowercase().contains(q) ||
                        biz.city.lowercase().contains(q) ||
                        biz.address.lowercase().contains(q) ||
                        biz.categoryEnum().displayName.lowercase().contains(q)
                    matchesCategory && matchesQuery
                }
                val ordered = if (sortByNearest && customerLocation != null) {
                    filtered.sortedWith(
                        compareBy<Business> {
                            LocationHelper.distanceToBusinessKm(customerLocation, it) ?: Double.MAX_VALUE
                        }.thenBy { it.name.lowercase() }
                    )
                } else {
                    filtered.sortedBy { it.name.lowercase() }
                }
                if (ordered.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Explore,
                            title = if (query.isBlank() && selectedCategory == null) strings.noBusinessesYetTitle else "No matching businesses",
                            body = if (query.isBlank() && selectedCategory == null) strings.noBusinessesYetBody else "Try clearing your search or category filter."
                        )
                    }
                } else {
                    items(ordered, key = { it.id }) { biz ->
                        BusinessDiscoveryCard(
                            business = biz,
                            distanceKm = LocationHelper.distanceToBusinessKm(customerLocation, biz),
                            isFavorite = favoriteIds.contains(biz.id),
                            language = language,
                            onClick = { onOpenBusiness(biz) },
                            onToggleFavorite = { onToggleFavorite(biz) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomerNotificationsTab(
    notificationsState: UiState<List<com.example.domain.model.NotificationItem>>,
    onMarkRead: (String) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var notifPermissionGranted by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> notifPermissionGranted = granted }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().testTag("customer_notifications_screen")
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notifPermissionGranted) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Enable Queue Alerts", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Allow notifications so you never miss when your token is called.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier.testTag("enable_notifications_button")
                        ) { Text("Allow") }
                    }
                }
            }
        }

        when (notificationsState) {
            is UiState.Loading -> item { LoadingStateView("Loading alerts...") }
            is UiState.Error -> item {
                ErrorStateCard(
                    message = notificationsState.message,
                    isPermissionDenied = notificationsState.isPermissionDenied
                )
            }
            is UiState.Success -> {
                if (notificationsState.data.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Notifications,
                            title = strings.noNotificationsTitle,
                            body = strings.noNotificationsBody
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { if (!item.read) onMarkRead(item.id) }
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(item.title, style = MaterialTheme.typography.titleSmall)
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
private fun CustomerProfileTab(
    firebaseUser: FirebaseUser,
    profileState: UiState<com.example.domain.model.UserProfile?>,
    preferences: LocalAppPreferences,
    authorizedRoles: com.example.domain.model.AuthorizedRoles,
    onUpdateProfile: (String, String?, String, Boolean) -> Unit,
    onLanguageChange: (AppLanguage) -> Unit,
    onThemeChange: (ThemePreference) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
    onSwitchWorkspace: (AppRole) -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit
) {
    val strings = LocalAppStrings.current
    val profile = (profileState as? UiState.Success)?.data
    var displayName by remember(profile?.displayName) {
        mutableStateOf(profile?.displayName ?: firebaseUser.displayName ?: "QueueLess User")
    }
    var phone by remember(profile?.phone) { mutableStateOf(profile?.phone.orEmpty()) }
    var notificationsEnabled by remember(profile?.notificationsEnabled) {
        mutableStateOf(profile?.notificationsEnabled ?: true)
    }
    var showPrivacyDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize().testTag("customer_profile_screen")
    ) {
        item {
            Card(
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(firebaseUser.email ?: "Signed in with Google", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("profile_name_input")
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Phone (Optional, kept private)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("profile_phone_input")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Queue Notifications", style = MaterialTheme.typography.bodyLarge)
                        Switch(checked = notificationsEnabled, onCheckedChange = { notificationsEnabled = it })
                    }
                    Button(
                        onClick = {
                            onUpdateProfile(displayName, phone, preferences.language.code, notificationsEnabled)
                        },
                        modifier = Modifier.fillMaxWidth().testTag("save_profile_button")
                    ) {
                        Text("Save Profile")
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
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(strings.switchWorkspace, style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onSwitchWorkspace(AppRole.BUSINESS_OWNER) },
                            modifier = Modifier.weight(1f).testTag("profile_switch_owner")
                        ) {
                            Icon(Icons.Rounded.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.roleBusinessOwner, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (authorizedRoles.staffMembershipsCount > 0) {
                            OutlinedButton(
                                onClick = { onSwitchWorkspace(AppRole.STAFF) },
                                modifier = Modifier.weight(1f).testTag("profile_switch_staff")
                            ) {
                                Icon(Icons.Rounded.Badge, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.roleStaff)
                            }
                        }
                    }
                    if (authorizedRoles.isSuperAdmin) {
                        Button(
                            onClick = { onSwitchWorkspace(AppRole.SUPER_ADMIN) },
                            modifier = Modifier.fillMaxWidth().testTag("profile_switch_admin")
                        ) {
                            Icon(Icons.Rounded.AdminPanelSettings, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Open ${strings.roleSuperAdmin} Console")
                        }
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
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(strings.languageLabel, style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppLanguage.entries.forEach { lang ->
                            FilterChip(
                                selected = preferences.language == lang,
                                onClick = { onLanguageChange(lang) },
                                label = { Text(lang.nativeLabel) },
                                modifier = Modifier.testTag("profile_lang_${lang.code}")
                            )
                        }
                    }
                    Text(strings.appearanceLabel, style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemePreference.entries.forEach { pref ->
                            FilterChip(
                                selected = preferences.themePreference == pref,
                                onClick = { onThemeChange(pref) },
                                label = { Text(pref.name.lowercase().replaceFirstChar { it.uppercase() }) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(strings.dynamicColorLabel, style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = preferences.dynamicColor, onCheckedChange = onDynamicColorChange)
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { showPrivacyDialog = true },
                    modifier = Modifier.fillMaxWidth().testTag("privacy_policy_button")
                ) {
                    Icon(Icons.Rounded.PrivacyTip, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.privacyPolicyLabel)
                }
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.fillMaxWidth().testTag("sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.signOut)
                }
                TextButton(
                    onClick = { showDeleteDialog = true },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().testTag("delete_account_button")
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(strings.deleteAccount)
                }
            }
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            title = { Text("Privacy & Data Protection") },
            text = {
                Text(
                    "QueueLess collects only the minimum information required for verified authentication and queue tickets. " +
                        "Your phone number and email are strictly isolated by Firestore Security Rules and never visible to other customers. " +
                        "Public queue displays never show medical diagnoses or personal details. You may delete your account and profile data at any time."
                )
            },
            confirmButton = { TextButton(onClick = { showPrivacyDialog = false }) { Text("Close") } }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete Account Permanently?") },
            text = { Text("This deletes your QueueLess profile document and Firebase authentication account. This action cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteDialog = false
                        onDeleteAccount()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun BusinessDiscoveryCard(
    business: Business,
    distanceKm: Double?,
    isFavorite: Boolean,
    language: AppLanguage,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val context = LocalContext.current
    val isBengali = language == AppLanguage.BENGALI
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("business_card_${business.id}")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    VerifiedBadge()
                    if (distanceKm != null) {
                        StatusPill(
                            label = LocationHelper.formatDistance(distanceKm, isBengali),
                            tone = StatusTone.OPEN
                        )
                    }
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (isFavorite) "Remove from favourites" else "Add to favourites",
                        tint = if (isFavorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(business.name, style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusPill(
                    label = if (isBengali) business.categoryEnum().bengaliName
                    else business.categoryEnum().displayName,
                    tone = StatusTone.INFO
                )
                StatusPill(
                    label = when {
                        business.isTemporarilyClosedNow() -> if (isBengali) "সাময়িকভাবে বন্ধ" else "Temporarily Closed"
                        business.acceptingTokens -> if (isBengali) "খোলা আছে" else "Open"
                        else -> if (isBengali) "বিরতি" else "Paused"
                    },
                    tone = when {
                        business.isTemporarilyClosedNow() -> StatusTone.CLOSED
                        business.acceptingTokens -> StatusTone.OPEN
                        else -> StatusTone.PAUSED
                    }
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${business.address}, ${business.city}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Schedule, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        business.openingHoursSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = { LocationHelper.openGoogleMapsDirections(context, business) },
                    modifier = Modifier.testTag("card_directions_${business.id}")
                ) {
                    Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(if (isBengali) "দিকনির্দেশনা" else "Directions")
                }
            }
        }
    }
}

@Composable
private fun BookingSummaryCard(booking: Booking) {
    val tone = when (booking.statusEnum()) {
        TokenStatus.WAITING, TokenStatus.CHECKED_IN -> StatusTone.INFO
        TokenStatus.CALLED, TokenStatus.SERVING -> StatusTone.OPEN
        TokenStatus.SKIPPED, TokenStatus.TRANSFERRED -> StatusTone.PAUSED
        TokenStatus.SERVED -> StatusTone.NEUTRAL
        TokenStatus.CANCELLED, TokenStatus.NO_SHOW -> StatusTone.CLOSED
    }
    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                StatusPill(label = booking.status, tone = tone)
                Text(booking.businessName, style = MaterialTheme.typography.titleMedium)
                Text(booking.serviceName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Ref: ${booking.qrTokenReference} • ${booking.dateKey}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(modifier = Modifier.width(12.dp))
            LargeTokenNumberChip(tokenDisplay = booking.displayToken, label = "TOKEN")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun CustomerBusinessDetailScreen(
    business: Business,
    customerLocation: GeoPointData?,
    language: AppLanguage,
    isFavorite: Boolean,
    isOnline: Boolean,
    sessionViewModel: SessionViewModel,
    onBack: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val context = LocalContext.current
    val isBengali = language == AppLanguage.BENGALI
    val blueprint = remember(business.category) { BusinessCategoryBlueprints.forCategory(business.categoryEnum()) }
    val hasBooking = BusinessCategoryBlueprints.hasFeature(business, BusinessFeature.BOOKING) ||
        BusinessCategoryBlueprints.hasFeature(business, BusinessFeature.DELIVERY)
    val hasReviews = BusinessCategoryBlueprints.hasFeature(business, BusinessFeature.REVIEWS)
    val currency = business.effectiveCurrencySymbol()

    val distanceKm = remember(customerLocation, business.latitude, business.longitude) {
        LocationHelper.distanceToBusinessKm(customerLocation, business)
    }
    val services by remember(business.id) {
        sessionViewModel.observeCustomerServices(business.id)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val reviews by remember(business.id) {
        sessionViewModel.observeBusinessReviews(business.id)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    var bookingService by remember { mutableStateOf<ServiceItem?>(null) }
    var showReviewDialog by remember { mutableStateOf(false) }
    var showReportDialog by remember { mutableStateOf(false) }
    var reportReason by remember { mutableStateOf("") }
    var reportDetails by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(business.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            if (isFavorite) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = "Toggle favourite"
                        )
                    }
                    IconButton(onClick = { showReportDialog = true }, modifier = Modifier.testTag("report_business_button")) {
                        Icon(Icons.Rounded.Flag, contentDescription = "Report issue")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize().padding(innerPadding)
        ) {
            item { OfflineStatusBanner(isOnline = isOnline) }
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            VerifiedBadge()
                            StatusPill(
                                label = if (isBengali) business.categoryEnum().bengaliName else business.categoryEnum().displayName,
                                tone = StatusTone.INFO
                            )
                            if (business.isTemporarilyClosedNow()) {
                                StatusPill(if (isBengali) "সাময়িকভাবে বন্ধ" else "Temporarily Closed", StatusTone.CLOSED)
                            }
                            if (distanceKm != null) {
                                StatusPill(
                                    label = LocationHelper.formatDistance(distanceKm, isBengali),
                                    tone = StatusTone.OPEN
                                )
                            }
                        }
                        Text(business.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        if (!business.description.isNullOrBlank()) {
                            Text(business.description, style = MaterialTheme.typography.bodyMedium)
                        }
                        Text("Address: ${business.address}, ${business.city}", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Hours: ${business.effectiveWorkingDays().joinToString(", ")} • ${business.effectiveOpenTime()} - ${business.effectiveCloseTime()}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (!business.contactPhone.isNullOrBlank()) {
                            Text("Phone: ${business.contactPhone}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (!business.paymentInstructions.isNullOrBlank()) {
                            Text("Payment: ${business.paymentInstructions}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        }
                        if (!business.customFeatures.isNullOrEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                business.customFeatures.forEach { cf ->
                                    StatusPill(cf, StatusTone.NEUTRAL)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Button(
                            onClick = { LocationHelper.openGoogleMapsDirections(context, business) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("get_directions_button")
                        ) {
                            Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                if (isBengali) "Google Maps-এ দিকনির্দেশনা দেখুন"
                                else "Get Directions in Google Maps"
                            )
                        }
                    }
                }
            }
            item {
                Text(
                    if (isBengali) blueprint.catalogTitleBn else blueprint.catalogTitleEn,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            if (services.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Schedule,
                        title = "No active offerings published",
                        body = "This business has not published items in its catalog yet."
                    )
                }
            } else {
                items(services, key = { it.id }) { svc ->
                    val availableNow = svc.isCurrentlyAvailable() && !business.isTemporarilyClosedNow()
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(svc.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                StatusPill(
                                    label = if (svc.isCurrentlyAvailable()) (if (isBengali) "উপলব্ধ" else "Available")
                                    else (if (isBengali) "স্টক শেষ" else "Out of Stock"),
                                    tone = if (svc.isCurrentlyAvailable()) StatusTone.OPEN else StatusTone.CLOSED
                                )
                            }
                            if (!svc.description.isNullOrBlank()) {
                                Text(svc.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (svc.offerPrice != null && svc.price != null && svc.offerPrice < svc.price) {
                                    Text("$currency${svc.offerPrice}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                    Text("$currency${svc.price}", style = MaterialTheme.typography.bodySmall, textDecoration = TextDecoration.LineThrough, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                } else if (svc.price != null && svc.price > 0.0) {
                                    Text("$currency${svc.price}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    buildString {
                                        append("~${svc.estimatedDurationMinutes} min")
                                        if (!svc.unitLabel.isNullOrBlank()) append(" • ${svc.unitLabel}")
                                        if (svc.stockQuantity != null) append(" • Stock: ${svc.stockQuantity}")
                                        if (!svc.assignedStaffName.isNullOrBlank()) append(" • ${svc.assignedStaffName}")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (hasBooking) {
                                Button(
                                    onClick = { bookingService = svc },
                                    enabled = isOnline && availableNow,
                                    modifier = Modifier.fillMaxWidth().testTag("book_service_${svc.id}")
                                ) {
                                    Text(
                                        when {
                                            business.isTemporarilyClosedNow() -> if (isBengali) "সাময়িকভাবে বন্ধ" else "Temporarily Closed"
                                            !svc.isCurrentlyAvailable() -> if (isBengali) "বর্তমানে অনুপলব্ধ" else "Currently Unavailable"
                                            else -> if (isBengali) "${blueprint.defaultBookingType.bengaliLabel} করুন" else "Book ${blueprint.defaultBookingType.label}"
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (hasReviews) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Rounded.Star, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            val avgLabel = if (reviews.isNotEmpty()) {
                                String.format("%.1f (%d)", reviews.map { it.rating.toDouble() }.average(), reviews.size)
                            } else "No ratings yet"
                            Text(
                                if (isBengali) "গ্রাহক রিভিউ • $avgLabel" else "Reviews • $avgLabel",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        OutlinedButton(
                            onClick = { showReviewDialog = true },
                            enabled = isOnline,
                            modifier = Modifier.testTag("write_review_button")
                        ) { Text(if (isBengali) "রিভিউ দিন" else "Write Review") }
                    }
                }
                items(reviews.take(10), key = { it.id }) { rev ->
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(rev.authorName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                StatusPill("${rev.rating} ★", StatusTone.OPEN)
                            }
                            if (!rev.comment.isNullOrBlank()) {
                                Text(rev.comment, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
    }

    bookingService?.let { svc ->
        CustomerBookingDialog(
            business = business,
            service = svc,
            language = language,
            isOnline = isOnline,
            sessionViewModel = sessionViewModel,
            onDismiss = { bookingService = null }
        )
    }

    if (showReviewDialog) {
        WriteReviewDialog(
            businessName = business.name,
            isOnline = isOnline,
            onDismiss = { showReviewDialog = false },
            onSubmit = { rating, comment ->
                sessionViewModel.submitReview(business.id, rating, comment)
                showReviewDialog = false
            }
        )
    }

    if (showReportDialog) {
        AlertDialog(
            onDismissRequest = { showReportDialog = false },
            title = { Text("Report Business") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = reportReason,
                        onValueChange = { reportReason = it },
                        label = { Text("Reason (min 3 chars)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = reportDetails,
                        onValueChange = { reportDetails = it },
                        label = { Text("Details (optional)") }
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        sessionViewModel.submitAbuseReport("BUSINESS", business.id, reportReason, reportDetails)
                        showReportDialog = false
                        reportReason = ""
                        reportDetails = ""
                    },
                    enabled = reportReason.trim().length >= 3
                ) { Text("Submit") }
            },
            dismissButton = { TextButton(onClick = { showReportDialog = false }) { Text("Cancel") } }
        )
    }
}
