package com.example.core.di

import android.content.Context
import com.example.R
import com.example.core.database.QueueLessDatabase
import com.example.core.database.UserPreferencesRepository
import com.example.core.network.NetworkMonitor
import com.example.data.repository.AdminRepository
import com.example.data.repository.BookingRepository
import com.example.data.repository.BusinessRepository
import com.example.data.repository.NotificationRepository
import com.example.data.repository.UniversalBusinessRepository
import com.example.data.repository.UserRepository
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val isFirebaseConfigured: Boolean = runCatching {
        FirebaseApp.getApps(appContext).isNotEmpty() || FirebaseApp.initializeApp(appContext) != null
    }.getOrDefault(false)

    // CRITICAL: Always resolve the provisioned named database ID from firebase_applet_config.xml
    val firestoreDatabaseId: String = appContext.getString(R.string.firestore_database_id)
    val firestore: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(firestoreDatabaseId)
    }

    val localDatabase: QueueLessDatabase by lazy {
        QueueLessDatabase.getInstance(appContext)
    }
    val preferencesRepository: UserPreferencesRepository = UserPreferencesRepository(appContext)
    val networkMonitor: NetworkMonitor = NetworkMonitor(appContext)

    val userRepository: UserRepository by lazy { UserRepository(firestore) }
    val businessRepository: BusinessRepository by lazy {
        BusinessRepository(
            db = firestore,
            cachedBusinessDao = localDatabase.cachedBusinessDao()
        )
    }
    val universalBusinessRepository: UniversalBusinessRepository by lazy {
        UniversalBusinessRepository(firestore)
    }
    val bookingRepository: BookingRepository by lazy {
        BookingRepository(
            db = firestore,
            cachedBookingDao = localDatabase.cachedBookingDao()
        )
    }
    val notificationRepository: NotificationRepository by lazy { NotificationRepository(firestore) }
    val adminRepository: AdminRepository by lazy { AdminRepository(firestore) }
}
