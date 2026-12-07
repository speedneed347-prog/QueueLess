package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.di.AppContainer
import com.example.core.security.AuthManager
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    @Test
    fun `app name resolves to QueueLess`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("QueueLess", context.getString(R.string.app_name))
        assertEquals("100% Free Customer Tokens", context.getString(R.string.free_token_guarantee))
    }

    @Test
    fun `app container initializes safely when firebase is uninitialized`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        FirebaseApp.getApps(context).forEach { it.delete() }
        val container = AppContainer(context)
        assertNotNull(container.preferencesRepository)
        assertNotNull(container.networkMonitor)
        assertNotNull(container.firestoreDatabaseId)
        AuthManager.isFirebaseInitialized(context)
        AuthManager.resolveDefaultWebClientId(context)
    }
}
