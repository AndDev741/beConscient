package org.beconscient.collector.launcher

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.LauncherApps.ShortcutQuery
import android.content.pm.ShortcutInfo
import android.net.Uri
import android.os.Process
import android.provider.Settings
import java.text.Collator

/**
 * Something the launcher opens: an app with a launcher entry, or a shortcut an
 * app put on the home screen, such as a web app installed from a browser. A
 * shortcut has a [shortcutId] and no [component]; its [packageName] is the app
 * that made it, which for a web app is the browser.
 */
data class LaunchableApp(
    val packageName: String,
    val label: String,
    val component: ComponentName?,
    val shortcutId: String? = null,
) {
    /** What the settings store: the package, or the package and the shortcut's own id. */
    val id: String get() = if (shortcutId == null) packageName else "$packageName/$shortcutId"

    companion object {
        /** The package behind an [id]. Package names never hold a slash. */
        fun packageOf(id: String): String = id.substringBefore('/')
    }
}

object InstalledApps {
    /** Every app and home screen shortcut, sorted by label. Slow enough to keep off the main thread. */
    fun load(context: Context): List<LaunchableApp> {
        val collator = Collator.getInstance()
        return (apps(context) + shortcuts(context)).sortedWith { x, y -> collator.compare(x.label, y.label) }
    }

    /** Every app with a launcher entry, one per package. */
    fun apps(context: Context): List<LaunchableApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { info ->
                val a = info.activityInfo
                LaunchableApp(a.packageName, info.loadLabel(pm).toString().trim(), ComponentName(a.packageName, a.name))
            }
            .distinctBy { it.packageName }
    }

    /** The shortcuts pinned through this launcher. Android shows them only to the default home app. */
    private fun shortcuts(context: Context): List<LaunchableApp> = pinned(context, null)
        .filter { it.isEnabled }
        .map(::fromShortcut)

    fun fromShortcut(s: ShortcutInfo): LaunchableApp {
        val label = (s.shortLabel ?: s.longLabel)?.toString()?.trim().orEmpty()
        return LaunchableApp(s.`package`, label.ifEmpty { s.id }, null, s.id)
    }

    private fun pinned(context: Context, packageName: String?) = runCatching {
        val launcher = context.getSystemService(LauncherApps::class.java)
        if (!launcher.hasShortcutHostPermission()) return@runCatching emptyList()
        val query = ShortcutQuery().setQueryFlags(ShortcutQuery.FLAG_MATCH_PINNED).setPackage(packageName)
        launcher.getShortcuts(query, Process.myUserHandle()).orEmpty()
    }.getOrDefault(emptyList())

    /** False when the app is gone, for example uninstalled since the list was read. */
    fun launch(context: Context, app: LaunchableApp): Boolean {
        if (app.shortcutId != null) {
            return attempt {
                context.getSystemService(LauncherApps::class.java)
                    .startShortcut(app.packageName, app.shortcutId, null, null, Process.myUserHandle())
            }
        }
        return start(
            context,
            Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(app.component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
        )
    }

    /** Takes a shortcut off the launcher. Android wants the list of the ones that stay. */
    fun removeShortcut(context: Context, app: LaunchableApp): Boolean {
        val stay = pinned(context, app.packageName).map { it.id }.filter { it != app.shortcutId }
        return attempt {
            context.getSystemService(LauncherApps::class.java).pinShortcuts(app.packageName, stay, Process.myUserHandle())
        }
    }

    fun openAppInfo(context: Context, packageName: String): Boolean = start(
        context,
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )

    /** The system page where the owner picks the default home app; MIUI moves it around, hence the fallbacks. */
    fun openHomeSettings(context: Context): Boolean =
        listOf(Settings.ACTION_HOME_SETTINGS, Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, Settings.ACTION_SETTINGS)
            .any { start(context, Intent(it).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

    private fun start(context: Context, intent: Intent): Boolean = attempt { context.startActivity(intent) }

    private fun attempt(open: () -> Unit): Boolean = try {
        open()
        true
    } catch (e: ActivityNotFoundException) {
        false
    } catch (e: SecurityException) {
        false
    } catch (e: IllegalStateException) {
        // The phone is still locked after a restart
        false
    }
}
