package com.hesaplarimdijital.kitapbulucu.store

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Whether setup was ever finished, which tells "opened again from Settings" from a first start. */
@RunWith(AndroidJUnit4::class)
class AppSettingsTest {
    private val prefs get() = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("settings-test", Context.MODE_PRIVATE)

    @Test
    fun aFirstStartHasNeverFinishedSetup() {
        val settings = AppSettings(prefs)
        assertFalse(settings.setupWasDone)
        settings.updateSetupDone(false)
        assertFalse(settings.setupWasDone)
    }

    @Test
    fun openingSetupAgainKeepsItAlsoAfterARestart() {
        AppSettings(prefs).apply {
            updateSetupDone(true)
            updateSetupDone(false)
            assertTrue(setupWasDone)
        }
        val restarted = AppSettings(prefs)
        assertFalse(restarted.setupDone)
        assertTrue(restarted.setupWasDone)
    }

    @Test
    fun anInstallThatFinishedSetupBeforeTheFlagExistedCounts() {
        prefs.edit().putBoolean("setup_done", true).apply()
        val settings = AppSettings(prefs)
        assertTrue(settings.setupWasDone)
        settings.updateSetupDone(false)
        assertTrue(AppSettings(prefs).setupWasDone)
    }
}
