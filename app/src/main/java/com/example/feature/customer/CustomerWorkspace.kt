package com.example.feature.customer

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoLibrary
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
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
import com.example.core.designsystem.LoadingStateView
import com.example.core.designsystem.OfflineStatusBanner
import com.example.core.designsystem.StatusPill
import com.example.core.designsystem.StatusTone
import com.example.core.designsystem.VerifiedBadge
import com.example.core.location.GeoPointData
import com.example.core.location.LocationHelper
import com.example.core.media.FirestoreBase64Image
import com.example.core.media.FullScreenPhotoViewerDialog
import com.example.domain.engine.BusinessCategoryBlueprints
import com.example.domain.engine.BusinessOpenState
import com.example.domain.engine.SlotAvailabilityEngine
import com.example.domain.model.AppRole
import com.example.domain.model.Business
import com.example.domain.model.BusinessCategory
import com.example.domain.model.BusinessFeature
import com.example.feature.session.SessionViewModel
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

private enum class CustomerTab { HOME, SAVED, DISCOVER, ALERTS, PROFILE }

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
    var preselectedCategory by remember { mutableStateOf<BusinessCategory?>(null) }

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

    val isBn = preferences.language == AppLanguage.BENGALI
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when (currentTab) {
                            CustomerTab.HOME -> strings.appName
                            CustomerTab.SAVED -> if (isBn) "সংরক্ষিত দোকান" else "Saved Shops"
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
                    selected = currentTab == CustomerTab.DISCOVER,
                    onClick = { currentTab = CustomerTab.DISCOVER },
                    icon = { Icon(if (currentTab == CustomerTab.DISCOVER) Icons.Rounded.Explore else Icons.Outlined.Explore, contentDescription = strings.navDiscover) },
                    label = { Text(strings.navDiscover, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("customer_tab_discover")
                )
                NavigationBarItem(
                    selected = currentTab == CustomerTab.SAVED,
                    onClick = { currentTab = CustomerTab.SAVED },
                    icon = { Icon(if (currentTab == CustomerTab.SAVED) Icons.Rounded.Favorite else Icons.Outlined.FavoriteBorder, contentDescription = "Saved") },
                    label = { Text(if (isBn) "সংরক্ষিত" else "Saved", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.testTag("customer_tab_tokens")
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
                        favoriteIds = favoriteIds,
                        customerLocation = customerLocation,
                        isLocating = isLocating,
                        hasLocationPermission = hasLocationPermission,
                        isOnline = isOnline,
                        language = preferences.language,
                        onRequestLocation = requestOrRefreshLocation,
                        onOpenBusiness = { selectedBusiness = it },
                        onToggleFavorite = { biz -> sessionViewModel.toggleFavorite(biz, favoriteIds.contains(biz.id)) },
                        onGoDiscover = { cat ->
                            preselectedCategory = cat
                            currentTab = CustomerTab.DISCOVER
                        },
                        onRegisterBusiness = { onSwitchWorkspace(AppRole.BUSINESS_OWNER) }
                    )
                    CustomerTab.SAVED -> CustomerSavedTab(
                        businessesState = businessesState,
                        cachedBusinesses = cachedBusinesses,
                        favoriteIds = favoriteIds,
                        customerLocation = customerLocation,
                        language = preferences.language,
                        isOnline = isOnline,
                        onOpenBusiness = { selectedBusiness = it },
                        onToggleFavorite = { biz -> sessionViewModel.toggleFavorite(biz, favoriteIds.contains(biz.id)) },
                        onDiscoverClick = { currentTab = CustomerTab.DISCOVER }
                    )
                    CustomerTab.DISCOVER -> CustomerDiscoverTab(
                        businessesState = businessesState,
                        cachedBusinesses = cachedBusinesses,
                        favoriteIds = favoriteIds,
                        initialCategory = preselectedCategory,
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
    favoriteIds: Set<String>,
    customerLocation: GeoPointData?,
    isLocating: Boolean,
    hasLocationPermission: Boolean,
    isOnline: Boolean,
    language: AppLanguage,
    onRequestLocation: () -> Unit,
    onOpenBusiness: (Business) -> Unit,
    onToggleFavorite: (Business) -> Unit,
    onGoDiscover: (BusinessCategory?) -> Unit,
    onRegisterBusiness: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isBengali = language == AppLanguage.BENGALI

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
                    StatusPill(
                        label = if (isBengali) "লাইভ স্ট্যাটাস ও সম্পূর্ণ বিবরণ" else "Live Open Status & Full Details",
                        tone = StatusTone.OPEN
                    )
                    Text(
                        text = if (isBengali) "স্বাগতম, $displayName" else "Welcome, $displayName",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = if (isBengali) {
                            "আপনার কাছের কোন দোকান বা সেবা এখন খোলা আছে, কী কী সেবা দিচ্ছে এবং কারা দায়িত্বে আছেন — সব দেখে সরাসরি চলে যান।"
                        } else {
                            "Check which nearby shops and services are open right now, view all services offered and available team members, and head straight there."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
                        Button(onClick = { onGoDiscover(null) }, modifier = Modifier.testTag("home_discover_button")) {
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
                                        "Allow GPS to sort verified shops & services closest to you."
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

        item {
            Text(
                if (isBengali) "সেবার ধরন বেছে নিন" else "Browse by Category",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(BusinessCategory.entries) { cat ->
                    FilterChip(
                        selected = false,
                        onClick = { onGoDiscover(cat) },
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
                            if (isBengali) "আপনার সবচেয়ে কাছের সেবা" else "Nearest to You"
                        } else {
                            if (isBengali) "যাচাইকৃত দোকান ও সেবা" else "Verified Shops & Services"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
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
                TextButton(onClick = { onGoDiscover(null) }) { Text(if (isBengali) "সব দেখুন" else "View all") }
            }
        }

        val resolvedBusinesses = when {
            !isOnline && cachedBusinesses.isNotEmpty() -> UiState.Success(cachedBusinesses)
            else -> businessesState
        }

        when (resolvedBusinesses) {
            is UiState.Loading -> item { LoadingStateView("Loading nearby services...") }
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
                    val sortedBusinesses = resolvedBusinesses.data.sortedWith(
                        compareByDescending<Business> { BusinessCategoryBlueprints.evaluateOpenStatus(it).isOpenNow }
                            .thenBy { LocationHelper.distanceToBusinessKm(customerLocation, it) ?: Double.MAX_VALUE }
                            .thenBy { it.name.lowercase() }
                    )
                    items(sortedBusinesses.take(10), key = { it.id }) { biz ->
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
private fun CustomerSavedTab(
    businessesState: UiState<List<Business>>,
    cachedBusinesses: List<Business>,
    favoriteIds: Set<String>,
    customerLocation: GeoPointData?,
    language: AppLanguage,
    isOnline: Boolean,
    onOpenBusiness: (Business) -> Unit,
    onToggleFavorite: (Business) -> Unit,
    onDiscoverClick: () -> Unit
) {
    val isBn = language == AppLanguage.BENGALI
    val allBusinesses = when {
        !isOnline && cachedBusinesses.isNotEmpty() -> cachedBusinesses
        businessesState is UiState.Success -> businessesState.data
        else -> emptyList()
    }
    val savedBusinesses = remember(allBusinesses, favoriteIds) {
        allBusinesses.filter { favoriteIds.contains(it.id) }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize().testTag("customer_tokens_screen")
    ) {
        if (businessesState is UiState.Loading && cachedBusinesses.isEmpty()) {
            item { LoadingStateView("Loading saved shops...") }
        } else if (savedBusinesses.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Favorite,
                    title = if (isBn) "কোনো সংরক্ষিত দোকান নেই" else "No saved shops yet",
                    body = if (isBn) "পছন্দের দোকান বা সেবা হার্ট আইকনে ট্যাপ করে সেভ করে রাখুন যাতে পরে দ্রুত দেখতে পারেন।" else "Tap the heart icon on any shop or service to bookmark it here for quick access.",
                    actionLabel = if (isBn) "কাছের সেবা খুঁজুন" else "Explore Nearby",
                    onAction = onDiscoverClick
                )
            }
        } else {
            items(savedBusinesses, key = { it.id }) { biz ->
                BusinessDiscoveryCard(
                    business = biz,
                    distanceKm = LocationHelper.distanceToBusinessKm(customerLocation, biz),
                    isFavorite = true,
                    language = language,
                    onClick = { onOpenBusiness(biz) },
                    onToggleFavorite = { onToggleFavorite(biz) }
                )
            }
        }
    }
}

@Composable
private fun CustomerDiscoverTab(
    businessesState: UiState<List<Business>>,
    cachedBusinesses: List<Business>,
    favoriteIds: Set<String>,
    initialCategory: BusinessCategory?,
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
    var selectedCategory by remember(initialCategory) { mutableStateOf(initialCategory) }
    var sortByNearest by remember { mutableStateOf(true) }
    var onlyOpenNow by remember { mutableStateOf(false) }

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
                placeholder = { Text(if (isBengali) "দোকান, সেবা, এলাকা বা ক্যাটাগরি খুঁজুন..." else strings.searchPlaceholder) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().testTag("discover_search_input")
            )
        }
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item {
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
                }
                item {
                    FilterChip(
                        selected = onlyOpenNow,
                        onClick = { onlyOpenNow = !onlyOpenNow },
                        label = { Text(if (isBengali) "এখন খোলা" else "Open Now") },
                        modifier = Modifier.testTag("discover_filter_open_now")
                    )
                }
                item {
                    FilterChip(
                        selected = !sortByNearest,
                        onClick = { sortByNearest = false },
                        label = { Text("A-Z") },
                        modifier = Modifier.testTag("discover_sort_az")
                    )
                }
                if (sortByNearest && customerLocation == null) {
                    item {
                        TextButton(onClick = onRequestLocation, enabled = !isLocating) {
                            Text(
                                if (isLocating) "Locating..."
                                else if (isBengali) "GPS চালু করুন" else "Enable GPS"
                            )
                        }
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
                        label = { Text(if (isBengali) "সব" else "All") }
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
                    val matchesOpen = !onlyOpenNow || BusinessCategoryBlueprints.evaluateOpenStatus(biz).isOpenNow
                    val q = query.trim().lowercase()
                    val matchesQuery = q.isEmpty() ||
                        biz.name.lowercase().contains(q) ||
                        biz.city.lowercase().contains(q) ||
                        biz.address.lowercase().contains(q) ||
                        biz.description.orEmpty().lowercase().contains(q) ||
                        biz.customFeatures.orEmpty().any { it.lowercase().contains(q) } ||
                        biz.categoryEnum().displayName.lowercase().contains(q) ||
                        biz.categoryEnum().bengaliName.lowercase().contains(q)
                    matchesCategory && matchesOpen && matchesQuery
                }
                val ordered = if (sortByNearest && customerLocation != null) {
                    filtered.sortedWith(
                        compareBy<Business> {
                            LocationHelper.distanceToBusinessKm(customerLocation, it) ?: Double.MAX_VALUE
                        }.thenByDescending { BusinessCategoryBlueprints.evaluateOpenStatus(it).isOpenNow }
                            .thenBy { it.name.lowercase() }
                    )
                } else {
                    filtered.sortedBy { it.name.lowercase() }
                }
                if (ordered.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Explore,
                            title = if (query.isBlank() && selectedCategory == null && !onlyOpenNow) strings.noBusinessesYetTitle else "No matching services",
                            body = if (onlyOpenNow) "No shops in this filter are open right now. Turn off 'Open Now' to see all shops." else "Try clearing your search or category filter."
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
    val openStatus = remember(business.id, business.temporarilyClosed, business.workingDays, business.openTime, business.closeTime, business.holidays) {
        BusinessCategoryBlueprints.evaluateOpenStatus(business)
    }
    val openTone = when (openStatus.state) {
        BusinessOpenState.OPEN_NOW -> StatusTone.OPEN
        BusinessOpenState.HOLIDAY_TODAY, BusinessOpenState.TEMPORARILY_CLOSED -> StatusTone.CLOSED
        BusinessOpenState.CLOSED_NOW -> StatusTone.PAUSED
    }

    val coverPhoto = remember(business.id, business.coverImageBase64, business.galleryImagesBase64) {
        business.allPhotosBase64().firstOrNull()
    }

    Card(
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("business_card_${business.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (!coverPhoto.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(152.dp)
                ) {
                    FirestoreBase64Image(
                        base64 = coverPhoto,
                        contentDescription = business.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    val totalPhotos = business.allPhotosBase64().size
                    if (totalPhotos > 1) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.62f),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.PhotoLibrary,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    "$totalPhotos",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White
                                )
                            }
                        }
                    }
                }
            }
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
            Text(business.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusPill(
                    label = if (isBengali) business.categoryEnum().bengaliName
                    else business.categoryEnum().displayName,
                    tone = StatusTone.INFO
                )
                StatusPill(
                    label = if (isBengali) openStatus.labelBn else openStatus.labelEn,
                    tone = openTone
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
                        if (isBengali) openStatus.detailBn else openStatus.detailEn,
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
    val openStatus = remember(business.id, business.temporarilyClosed, business.workingDays, business.openTime, business.closeTime, business.holidays) {
        BusinessCategoryBlueprints.evaluateOpenStatus(business)
    }
    val openTone = when (openStatus.state) {
        BusinessOpenState.OPEN_NOW -> StatusTone.OPEN
        BusinessOpenState.HOLIDAY_TODAY, BusinessOpenState.TEMPORARILY_CLOSED -> StatusTone.CLOSED
        BusinessOpenState.CLOSED_NOW -> StatusTone.PAUSED
    }
    val hasReviews = BusinessCategoryBlueprints.hasFeature(business, BusinessFeature.REVIEWS)
    val currency = business.effectiveCurrencySymbol()

    val distanceKm = remember(customerLocation, business.latitude, business.longitude) {
        LocationHelper.distanceToBusinessKm(customerLocation, business)
    }
    val services by remember(business.id) {
        sessionViewModel.observeCustomerServices(business.id)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val teamMembers by remember(business.id) {
        sessionViewModel.observeCustomerStaffProfiles(business.id)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val reviews by remember(business.id) {
        sessionViewModel.observeBusinessReviews(business.id)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val shopPhotos = remember(business.id, business.coverImageBase64, business.galleryImagesBase64) {
        business.allPhotosBase64()
    }
    var photoViewerData by remember { mutableStateOf<Triple<List<String>, Int, Pair<String, String?>>?>(null) }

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

            // 0. Shop Hero Photo & Gallery Strip (tap any photo for full-screen view)
            if (shopPhotos.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(205.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable {
                                    photoViewerData = Triple(shopPhotos, 0, business.name to business.description)
                                }
                                .testTag("detail_shop_cover_photo")
                        ) {
                            FirestoreBase64Image(
                                base64 = shopPhotos.first(),
                                contentDescription = business.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color.Black.copy(alpha = 0.62f),
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                                    Text(
                                        if (isBengali) "${shopPhotos.size} টি ফটো দেখুন" else "${shopPhotos.size} Photo${if (shopPhotos.size > 1) "s" else ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                        if (shopPhotos.size > 1) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                itemsIndexed(shopPhotos) { idx, img ->
                                    FirestoreBase64Image(
                                        base64 = img,
                                        contentDescription = "${business.name} photo ${idx + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(76.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                photoViewerData = Triple(shopPhotos, idx, business.name to business.description)
                                            }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 1. Live Open / Closed Status Banner
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(
                        containerColor = if (openStatus.isOpenNow) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)
                        }
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("detail_open_status_banner")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (isBengali) openStatus.labelBn else openStatus.labelEn,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isBengali) openStatus.detailBn else openStatus.detailEn,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        StatusPill(
                            label = if (openStatus.isOpenNow) (if (isBengali) "খোলা" else "LIVE OPEN")
                            else (if (isBengali) "বন্ধ" else "CLOSED"),
                            tone = openTone
                        )
                    }
                }
            }

            // 2. Complete Shop Details + 1-Tap Call & Directions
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
                        Text(
                            if (isBengali) "ঠিকানা: ${business.address}, ${business.city}" else "Address: ${business.address}, ${business.city}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        val openStr = SlotAvailabilityEngine.formatMinutes(SlotAvailabilityEngine.parseTimeToMinutes(business.effectiveOpenTime(), 540))
                        val closeStr = SlotAvailabilityEngine.formatMinutes(SlotAvailabilityEngine.parseTimeToMinutes(business.effectiveCloseTime(), 1200))
                        Text(
                            if (isBengali) "খোলা থাকার সময়: ${business.effectiveWorkingDays().joinToString(", ")} • $openStr - $closeStr"
                            else "Hours: ${business.effectiveWorkingDays().joinToString(", ")} • $openStr - $closeStr",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (!business.contactPhone.isNullOrBlank()) {
                            Text(
                                if (isBengali) "যোগাযোগ: ${business.contactPhone}" else "Phone: ${business.contactPhone}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        if (!business.paymentInstructions.isNullOrBlank()) {
                            Text(
                                if (isBengali) "পেমেন্ট মাধ্যম: ${business.paymentInstructions}" else "Accepted Payment: ${business.paymentInstructions}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (!business.holidays.isNullOrEmpty()) {
                            Text(
                                if (isBengali) "ছুটির দিন: ${business.holidays.take(5).joinToString(", ")}"
                                else "Scheduled Holidays: ${business.holidays.take(5).joinToString(", ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!business.customFeatures.isNullOrEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                business.customFeatures.forEach { cf ->
                                    StatusPill(cf, StatusTone.NEUTRAL)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { LocationHelper.openGoogleMapsDirections(context, business) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("get_directions_button")
                            ) {
                                Icon(Icons.Rounded.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isBengali) "দিকনির্দেশনা" else "Directions", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (!business.contactPhone.isNullOrBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        val dial = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${business.contactPhone.trim()}"))
                                        runCatching { context.startActivity(dial) }
                                    },
                                    modifier = Modifier.testTag("call_business_button")
                                ) {
                                    Icon(Icons.Rounded.Call, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isBengali) "কল করুন" else "Call")
                                }
                            }
                        }
                    }
                }
            }

            // 3. Complete Services / Products / Menu Offered (No booking buttons)
            item {
                Text(
                    text = if (isBengali) "${blueprint.catalogTitleBn} (${services.size})"
                    else "${blueprint.catalogTitleEn} (${services.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            if (services.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Schedule,
                        title = if (isBengali) "এখনো কোনো সেবা যুক্ত করা হয়নি" else "No services listed yet",
                        body = if (isBengali) "এই ব্যবসাটি এখনো তাদের সেবার তালিকা প্রকাশ করেনি।" else "This shop has not published its service/product details yet."
                    )
                }
            } else {
                items(services, key = { it.id }) { svc ->
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            if (!svc.imageBase64.isNullOrBlank()) {
                                FirestoreBase64Image(
                                    base64 = svc.imageBase64,
                                    contentDescription = svc.name,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(96.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable {
                                            photoViewerData = Triple(
                                                listOf(svc.imageBase64),
                                                0,
                                                svc.name to svc.description
                                            )
                                        }
                                        .testTag("service_photo_${svc.id}")
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(svc.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                        if (!svc.categoryTag.isNullOrBlank()) {
                                            Text(svc.categoryTag, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    StatusPill(
                                        label = if (svc.isCurrentlyAvailable()) (if (isBengali) "উপলব্ধ" else "Available")
                                        else (if (isBengali) "স্টক শেষ / বন্ধ" else "Unavailable"),
                                        tone = if (svc.isCurrentlyAvailable()) StatusTone.OPEN else StatusTone.CLOSED
                                    )
                                }
                                if (!svc.description.isNullOrBlank()) {
                                    Text(
                                        svc.description,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (svc.offerPrice != null && svc.price != null && svc.offerPrice < svc.price) {
                                        Text("$currency${svc.offerPrice}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                        Text("$currency${svc.price}", style = MaterialTheme.typography.bodySmall, textDecoration = TextDecoration.LineThrough, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    } else if (svc.price != null && svc.price > 0.0) {
                                        Text("$currency${svc.price}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    }
                                    val metaSummary = buildString {
                                        val parts = mutableListOf<String>()
                                        if (!svc.unitLabel.isNullOrBlank()) parts.add(svc.unitLabel)
                                        if (svc.stockQuantity != null) parts.add(if (isBengali) "স্টক: ${svc.stockQuantity}" else "Stock: ${svc.stockQuantity}")
                                        if (svc.capacity != null) parts.add(if (isBengali) "ধারণক্ষমতা: ${svc.capacity}" else "Capacity: ${svc.capacity}")
                                        if (!svc.assignedStaffName.isNullOrBlank()) parts.add(svc.assignedStaffName)
                                        append(parts.joinToString(" • "))
                                    }
                                    if (metaSummary.isNotBlank()) {
                                        Text(
                                            metaSummary,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. Service Team / Members Section
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.Groups, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = if (isBengali) "${blueprint.staffTitleBn} (${teamMembers.size})"
                        else "${blueprint.staffTitleEn} (${teamMembers.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            if (teamMembers.isEmpty()) {
                item {
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isBengali) "বর্তমানে কোনো কর্মী বা বিশেষজ্ঞের তালিকা যুক্ত করা হয়নি।"
                            else "No team members listed as available right now.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(teamMembers, key = { it.id }) { member ->
                    val shiftStart = SlotAvailabilityEngine.formatMinutes(SlotAvailabilityEngine.parseTimeToMinutes(member.effectiveShiftStart(), 540))
                    val shiftEnd = SlotAvailabilityEngine.formatMinutes(SlotAvailabilityEngine.parseTimeToMinutes(member.effectiveShiftEnd(), 1140))
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(member.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                StatusPill(
                                    label = if (isBengali) "দায়িত্বে আছেন" else "Available",
                                    tone = StatusTone.OPEN
                                )
                            }
                            Text(
                                "${member.roleTitle}${member.specialty?.let { " • $it" } ?: ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                "${member.effectiveWorkingDays().joinToString(", ")} • $shiftStart - $shiftEnd",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 5. Customer Reviews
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
                            } else if (isBengali) "এখনো রেটিং নেই" else "No ratings yet"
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

    photoViewerData?.let { (photos, idx, titleAndCaption) ->
        FullScreenPhotoViewerDialog(
            photosBase64 = photos,
            initialIndex = idx,
            title = titleAndCaption.first,
            caption = titleAndCaption.second,
            onDismiss = { photoViewerData = null }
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
