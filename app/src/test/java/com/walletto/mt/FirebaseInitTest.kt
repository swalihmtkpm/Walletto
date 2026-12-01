package com.walletto.mt

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.walletto.mt.core.auth.AuthManager
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class FirebaseInitTest {

    @Test
    fun `FirebaseApp and Google Sign-In resources initialize cleanly from google-services`() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val options = FirebaseOptions.fromResource(ctx)
        assertNotNull("FirebaseOptions.fromResource(ctx) must NOT be null!", options)
        assertTrue("ensureFirebaseInitialized must return true!", AuthManager.ensureFirebaseInitialized(ctx))
        assertTrue("FirebaseApp.getApps must be non-empty!", FirebaseApp.getApps(ctx).isNotEmpty())

        val webClientResId = ctx.resources.getIdentifier("default_web_client_id", "string", ctx.packageName)
        assertTrue("default_web_client_id must resolve via context.packageName!", webClientResId != 0)
        assertTrue(ctx.getString(webClientResId).isNotBlank())
    }
}
