package org.beconscient.collector.launcher

import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import org.beconscient.collector.support.context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class InstalledAppsTest {
    private val launcher = shadowOf(context().getSystemService(LauncherApps::class.java))

    private fun webApp(id: String, label: String) = ShortcutInfo.Builder(context(), id)
        .setShortLabel(label)
        .setIntent(Intent(Intent.ACTION_VIEW))
        .build()

    // Robolectric cannot list pinned shortcuts alone, so the query itself is checked on the phone
    @Test
    fun `a web app keeps its own name and id`() {
        val app = InstalledApps.fromShortcut(webApp("abc", " Bots "))
        assertEquals("Bots", app.label)
        assertEquals("${context().packageName}/abc", app.id)
        assertEquals(context().packageName, LaunchableApp.packageOf(app.id))
    }

    @Test
    fun `without the home role there are no shortcuts to list`() {
        launcher.setHasShortcutHostPermission(false)
        launcher.addDynamicShortcut(webApp("abc", "Bots"))
        assertTrue(InstalledApps.load(context()).none { it.shortcutId != null })
    }
}
