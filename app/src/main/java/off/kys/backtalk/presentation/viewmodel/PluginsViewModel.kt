package off.kys.backtalk.presentation.viewmodel

import android.app.Application
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import off.kys.backtalk.plugin.registry.PackageLimits
import off.kys.backtalk.plugin.registry.PluginImporter
import off.kys.backtalk.plugin.registry.PluginOptionStore
import off.kys.backtalk.plugin.registry.PluginRepository
import off.kys.backtalk.presentation.state.plugins.ImportNotice
import off.kys.backtalk.presentation.state.plugins.PluginsUiState
import off.kys.backtalk.presentation.state.plugins.UninstallNotice
import java.io.ByteArrayOutputStream

/**
 * Lets the user decide which view modes exist: pick them up, switch them on, order them and import a
 * package they wrote themselves.
 *
 * Nothing here keeps a LuaJ runtime alive. The only moment a package is executed is the one where the
 * importer opens it to check that it is worth filing away.
 */
class PluginsViewModel(
    private val application: Application,
    private val plugins: PluginRepository,
    private val importer: PluginImporter,
    private val options: PluginOptionStore
) : AndroidViewModel(application) {

    private val _state = MutableStateFlow(PluginsUiState())
    val state: StateFlow<PluginsUiState> = _state.asStateFlow()

    init {
        refresh()
    }

    fun onToggle(pluginId: String, enabled: Boolean) {
        plugins.setEnabled(pluginId, enabled)
        refresh()
    }

    fun onMove(pluginId: String, upwards: Boolean) {
        viewModelScope.launch {
            plugins.move(pluginId, upwards)
            refresh()
        }
    }

    fun onImport(uri: Uri) {
        if (_state.value.isBusy) return
        viewModelScope.launch {
            val name = displayName(uri)
            _state.update { it.copy(isBusy = true, importName = name, notice = null) }
            val notice = try {
                when (val picked = read(uri)) {
                    Picked.Oversized -> ImportNotice.TooLarge
                    Picked.Unreadable -> ImportNotice.Unreadable
                    is Picked.Archive -> when (val outcome = importer.importPackage(name, picked.archive)) {
                        is PluginImporter.Outcome.Imported ->
                            ImportNotice.Imported(outcome.pluginId, outcome.replaced)

                        is PluginImporter.Outcome.Refused -> ImportNotice.Rejected(outcome.error)
                        PluginImporter.Outcome.Unwritable -> ImportNotice.Unwritable
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (readFailed: Exception) {
                // The picked file belongs to another app's provider, which can stop answering mid-read,
                // and only a notice here ends the wait the banner is already describing.
                ImportNotice.Unreadable
            }
            _state.update {
                it.copy(isBusy = false, importName = null, notice = notice, entries = plugins.entries())
            }
        }
    }

    /** The screen reports the notice once, so the same failure can be reported again after it. */
    fun onNoticeShown() {
        _state.update { it.copy(notice = null) }
    }

    /**
     * Takes a package off the list again. The archive it was imported from belongs to the user and stays
     * where it is, so this is undoable by importing that file a second time.
     */
    fun onUninstall(pluginId: String) {
        if (_state.value.isBusy) return
        viewModelScope.launch {
            _state.update { it.copy(isBusy = true, uninstallNotice = null) }
            val removed = plugins.uninstall(pluginId)
            _state.update {
                it.copy(
                    isBusy = false,
                    uninstallNotice = if (removed) UninstallNotice.Removed else UninstallNotice.Failed
                )
            }
            // The list is what forgets both the cached declaration and the answers the plugin asked for,
            // so a mode imported again later starts from its own defaults.
            refresh()
        }
    }

    fun onUninstallNoticeShown() {
        _state.update { it.copy(uninstallNotice = null) }
    }

    private fun refresh() {
        viewModelScope.launch {
            val entries = plugins.entries()
            // This list is the only thing that says which plugins exist, so it is also what forgets the
            // answers a plugin left behind when an app update dropped it.
            options.prune(entries.mapTo(mutableSetOf()) { it.id })
            _state.update { it.copy(entries = entries, isLoading = false) }
        }
    }

    private sealed interface Picked {
        data class Archive(val archive: ByteArray) : Picked
        data object Oversized : Picked
        data object Unreadable : Picked
    }

    /** The name the picked file's own provider gives it, which is what the wait and the result are about. */
    private suspend fun displayName(uri: Uri): String = withContext(Dispatchers.IO) {
        DocumentFile.fromSingleUri(application, uri)?.name ?: FALLBACK_NAME
    }

    /** Reads a picked file, refusing anything bigger than a package archive is ever allowed to be. */
    private suspend fun read(uri: Uri): Picked = withContext(Dispatchers.IO) {
        val stream = application.contentResolver.openInputStream(uri)
            ?: return@withContext Picked.Unreadable

        val bytes = stream.use { input ->
            val collected = ByteArrayOutputStream()
            val chunk = ByteArray(CHUNK_BYTES)
            var read = input.read(chunk)
            while (read >= 0) {
                if (collected.size() + read > PackageLimits.MAX_ZIP_BYTES) {
                    return@withContext Picked.Oversized
                }
                collected.write(chunk, 0, read)
                read = input.read(chunk)
            }
            collected.toByteArray()
        }
        if (bytes.isEmpty()) Picked.Unreadable else Picked.Archive(bytes)
    }

    private companion object {
        const val FALLBACK_NAME = "plugin.zip"
        const val CHUNK_BYTES = 8 * 1024
    }
}
