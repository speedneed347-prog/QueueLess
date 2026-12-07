package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.common.mapToUserFriendlyError
import com.example.core.database.LocalAppPreferences
import com.example.core.di.AppContainer
import com.example.core.security.AuthManager
import com.example.domain.model.AppRole
import com.example.feature.admin.AdminViewModel
import com.example.feature.admin.AdminWorkspace
import com.example.feature.auth.OnboardingScreen
import com.example.feature.auth.SignInScreen
import com.example.feature.auth.SplashLoadingScreen
import com.example.feature.business.BusinessWorkspace
import com.example.feature.customer.CustomerWorkspace
import com.example.feature.session.SessionViewModel
import com.example.feature.staff.StaffWorkspace
import com.example.ui.theme.QueueLessTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var appContainer: AppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        appContainer = AppContainer(applicationContext)

        setContent {
            QueueLessRootApp(appContainer = appContainer)
        }
    }
}

@Composable
private fun QueueLessRootApp(appContainer: AppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val preferences by appContainer.preferencesRepository.preferencesFlow
        .collectAsStateWithLifecycle(initialValue = LocalAppPreferences())
    val isOnline by appContainer.networkMonitor.isOnlineFlow
        .collectAsStateWithLifecycle(initialValue = appContainer.networkMonitor.isCurrentlyOnline())
    val firebaseReady = appContainer.isFirebaseConfigured
    val authFlow = remember(firebaseReady) {
        if (firebaseReady) AuthManager.authStateFlow(Firebase.auth) else flowOf(null)
    }
    val initialUser = remember(firebaseReady) {
        if (firebaseReady) Firebase.auth.currentUser else null
    }
    val currentUser by authFlow.collectAsStateWithLifecycle(initialValue = initialUser)

    var autoSignInChecked by remember(firebaseReady) {
        mutableStateOf(!firebaseReady || initialUser != null)
    }

    LaunchedEffect(firebaseReady) {
        if (firebaseReady && !autoSignInChecked) {
            AuthManager.attemptAutoSignIn(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = { autoSignInChecked = true },
                onUnauthenticated = { autoSignInChecked = true }
            )
        }
    }

    QueueLessTheme(
        themePreference = preferences.themePreference,
        dynamicColor = preferences.dynamicColor,
        language = preferences.language
    ) {
        val user = currentUser
        when {
            !autoSignInChecked && user == null -> SplashLoadingScreen()
            user == null && !preferences.onboardingCompleted -> OnboardingScreen(
                currentLanguage = preferences.language,
                onLanguageChange = { lang ->
                    scope.launch { appContainer.preferencesRepository.setLanguage(lang) }
                },
                onComplete = {
                    scope.launch { appContainer.preferencesRepository.setOnboardingCompleted(true) }
                }
            )
            user == null -> SignInScreen(
                isOnline = isOnline,
                firebaseConfigured = firebaseReady,
                currentLanguage = preferences.language,
                onLanguageChange = { lang ->
                    scope.launch { appContainer.preferencesRepository.setLanguage(lang) }
                },
                onAuthSuccess = { /* AuthStateListener emits new user reactively */ }
            )
            else -> {
                // CRITICAL: Key composition and ViewModels by uid to cleanly isolate sessions
                key(user.uid) {
                    AuthenticatedQueueLessApp(
                        firebaseUser = user,
                        appContainer = appContainer,
                        preferences = preferences,
                        isOnline = isOnline,
                        credentialManager = credentialManager
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedQueueLessApp(
    firebaseUser: FirebaseUser,
    appContainer: AppContainer,
    preferences: LocalAppPreferences,
    isOnline: Boolean,
    credentialManager: CredentialManager
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val sessionViewModel: SessionViewModel = viewModel(
        key = "session_${firebaseUser.uid}",
        factory = viewModelFactory {
            initializer {
                SessionViewModel(
                    currentUserId = firebaseUser.uid,
                    firebaseUser = firebaseUser,
                    userRepository = appContainer.userRepository,
                    businessRepository = appContainer.businessRepository,
                    universalBusinessRepository = appContainer.universalBusinessRepository,
                    bookingRepository = appContainer.bookingRepository,
                    notificationRepository = appContainer.notificationRepository,
                    adminRepository = appContainer.adminRepository,
                    preferencesRepository = appContainer.preferencesRepository
                )
            }
        }
    )

    val authorizedRoles by sessionViewModel.authorizedRoles.collectAsStateWithLifecycle()

    LaunchedEffect(sessionViewModel) {
        sessionViewModel.snackbarMessages.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    // Never trust client preference alone for SUPER_ADMIN or STAFF workspaces
    val effectiveWorkspace = when (preferences.activeWorkspace) {
        AppRole.SUPER_ADMIN -> if (authorizedRoles.isSuperAdmin) AppRole.SUPER_ADMIN else AppRole.CUSTOMER
        AppRole.STAFF -> if (authorizedRoles.staffMembershipsCount > 0) AppRole.STAFF else AppRole.CUSTOMER
        AppRole.BUSINESS_OWNER -> AppRole.BUSINESS_OWNER
        AppRole.CUSTOMER -> AppRole.CUSTOMER
    }

    val switchWorkspace: (AppRole) -> Unit = { role ->
        scope.launch { appContainer.preferencesRepository.setActiveWorkspace(role) }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
    ) { hostPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(bottom = hostPadding.calculateBottomPadding())) {
            when (effectiveWorkspace) {
                AppRole.CUSTOMER -> CustomerWorkspace(
                    firebaseUser = firebaseUser,
                    sessionViewModel = sessionViewModel,
                    preferences = preferences,
                    isOnline = isOnline,
                    onLanguageChange = { lang ->
                        scope.launch { appContainer.preferencesRepository.setLanguage(lang) }
                    },
                    onThemeChange = { pref ->
                        scope.launch { appContainer.preferencesRepository.setThemePreference(pref) }
                    },
                    onDynamicColorChange = { enabled ->
                        scope.launch { appContainer.preferencesRepository.setDynamicColor(enabled) }
                    },
                    onSwitchWorkspace = switchWorkspace,
                    onSignOut = {
                        AuthManager.signOut(
                            credentialManager = credentialManager,
                            scope = scope,
                            onBeforeSignOut = {
                                appContainer.preferencesRepository.resetWorkspaceToCustomer()
                            }
                        )
                    },
                    onDeleteAccount = {
                        scope.launch {
                            val profileDelete = sessionViewModel.deleteUserFirestoreData()
                            if (profileDelete.isFailure) {
                                snackbarHostState.showSnackbar(
                                    mapToUserFriendlyError(profileDelete.exceptionOrNull() ?: Exception("Delete failed"))
                                )
                                return@launch
                            }
                            val authDelete = AuthManager.deleteCurrentAuthAccount(credentialManager)
                            authDelete.onFailure { err ->
                                snackbarHostState.showSnackbar(mapToUserFriendlyError(err))
                            }
                        }
                    }
                )

                AppRole.BUSINESS_OWNER -> BusinessWorkspace(
                    sessionViewModel = sessionViewModel,
                    language = preferences.language,
                    isOnline = isOnline,
                    onSwitchWorkspace = switchWorkspace
                )

                AppRole.STAFF -> StaffWorkspace(
                    sessionViewModel = sessionViewModel,
                    isOnline = isOnline,
                    onSwitchWorkspace = switchWorkspace
                )

                AppRole.SUPER_ADMIN -> {
                    val adminViewModel: AdminViewModel = viewModel(
                        key = "admin_${firebaseUser.uid}",
                        factory = viewModelFactory {
                            initializer {
                                AdminViewModel(
                                    adminUid = firebaseUser.uid,
                                    adminRepository = appContainer.adminRepository
                                )
                            }
                        }
                    )
                    AdminWorkspace(
                        adminViewModel = adminViewModel,
                        isOnline = isOnline,
                        onMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                        onSwitchWorkspace = switchWorkspace
                    )
                }
            }
        }
    }
}
