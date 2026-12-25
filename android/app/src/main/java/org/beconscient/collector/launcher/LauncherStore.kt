package org.beconscient.collector.launcher

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

/**
 * Keeps [LauncherSettings] in its own preferences file; the backup rules exclude
 * it like everything else. Every `pkg` here is a [LaunchableApp.id].
 */
class LauncherStore(private val prefs: SharedPreferences) {
    private val state = MutableStateFlow(LauncherSettings.decode(prefs.getString(KEY, null)))
    val settings: StateFlow<LauncherSettings> = state.asStateFlow()

    fun update(change: (LauncherSettings) -> LauncherSettings) {
        synchronized(this) {
            val next = change(state.value)
            if (next == state.value) return
            prefs.edit { putString(KEY, next.encode()) }
            state.value = next
        }
    }

    fun togglePinned(pkg: String) = update {
        it.copy(pinned = if (pkg in it.pinned) it.pinned - pkg else it.pinned + pkg)
    }

    /** Adds [pkg] to the pinned apps, unless it is there. */
    fun pin(pkg: String) = update { if (pkg in it.pinned) it else it.copy(pinned = it.pinned + pkg) }

    /** Drops every trace of [pkg], for a shortcut the owner took off the launcher. */
    fun forget(pkg: String) = update { s ->
        s.copy(
            pinned = s.pinned - pkg,
            controlled = s.controlled - pkg,
            blocks = s.blocks.map { if (it.alternative == pkg) it.copy(alternative = null) else it },
            folders = s.folders.map { it.copy(apps = it.apps - pkg) },
        )
    }

    fun toggleControlled(pkg: String) = update {
        it.copy(controlled = if (pkg in it.controlled) it.controlled - pkg else it.controlled + pkg)
    }

    /** Adds [block], or replaces the one with the same id in place. */
    fun saveBlock(block: Block) = update { s ->
        val at = s.blocks.indexOfFirst { it.id == block.id }
        s.copy(blocks = if (at < 0) s.blocks + block else s.blocks.toMutableList().also { it[at] = block })
    }

    fun deleteBlock(id: String) = update { s -> s.copy(blocks = s.blocks.filterNot { it.id == id }) }

    /** Adds [pkg] to the apps allowed during focus, or removes it. [defaults] is the list in use until the first edit. */
    fun toggleFocusAllowed(pkg: String, defaults: Set<String>) = update {
        val current = it.focusAllowed ?: defaults
        it.copy(focusAllowed = if (pkg in current) current - pkg else current + pkg)
    }

    /** Makes a folder named [name] with [pkg] inside. A blank name makes nothing. Returns the new folder's id. */
    fun newFolder(name: String, pkg: String): String? {
        val clean = name.trim().take(Folder.NAME_MAX)
        if (clean.isEmpty()) return null
        val folder = Folder(UUID.randomUUID().toString(), clean, listOf(pkg))
        update { it.copy(folders = it.folders + folder) }
        return folder.id
    }

    /** Puts [pkg] in folder [id], or takes it out. */
    fun toggleInFolder(id: String, pkg: String) = updateFolder(id) { f ->
        f.copy(apps = if (pkg in f.apps) f.apps - pkg else f.apps + pkg)
    }

    /** A blank name keeps the old one. */
    fun renameFolder(id: String, name: String) {
        val clean = name.trim().take(Folder.NAME_MAX)
        if (clean.isNotEmpty()) updateFolder(id) { it.copy(name = clean) }
    }

    /** Removes the folder only: its apps stay installed and keep any pin. */
    fun deleteFolder(id: String) = update { s -> s.copy(folders = s.folders.filterNot { it.id == id }) }

    private fun updateFolder(id: String, change: (Folder) -> Folder) = update { s ->
        s.copy(folders = s.folders.map { if (it.id == id) change(it) else it })
    }

    companion object {
        private const val FILE = "launcher"
        private const val KEY = "settings"

        fun android(context: Context) = LauncherStore(context.getSharedPreferences(FILE, Context.MODE_PRIVATE))
    }
}
