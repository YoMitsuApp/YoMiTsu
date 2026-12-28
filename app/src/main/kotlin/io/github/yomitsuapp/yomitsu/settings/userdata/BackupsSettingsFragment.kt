package io.github.yomitsuapp.yomitsu.settings.userdata

import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.result.ActivityResultCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.viewModels
import androidx.preference.Preference
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.backups.domain.BackupUtils
import io.github.yomitsuapp.yomitsu.backups.portable.PortableBackupManager
import io.github.yomitsuapp.yomitsu.backups.ui.backup.BackupService
import io.github.yomitsuapp.yomitsu.core.exceptions.resolve.SnackbarErrorObserver
import io.github.yomitsuapp.yomitsu.core.nav.router
import io.github.yomitsuapp.yomitsu.core.prefs.AppSettings
import io.github.yomitsuapp.yomitsu.core.ui.BasePreferenceFragment
import io.github.yomitsuapp.yomitsu.core.util.ext.observe
import io.github.yomitsuapp.yomitsu.core.util.ext.observeEvent
import io.github.yomitsuapp.yomitsu.core.util.ext.tryLaunch
import io.github.yomitsuapp.yomitsu.core.util.ext.viewLifecycleScope
import javax.inject.Inject

@AndroidEntryPoint
class BackupsSettingsFragment : BasePreferenceFragment(R.string.backup_restore),
    ActivityResultCallback<Uri?> {

    @Inject
    lateinit var portableBackupManager: PortableBackupManager

    private val viewModel: BackupsSettingsViewModel by viewModels()

    private val portableExportCall = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) {
            viewLifecycleScope.launch {
                portableBackupManager.exportToUri(uri)
                    .onSuccess { s ->
                        Snackbar.make(
                            listView,
                            "Portable backup exported (${s.favoritesCount} favorites, ${s.historyCount} history)",
                            Snackbar.LENGTH_LONG,
                        ).show()
                    }
                    .onFailure { err ->
                        Snackbar.make(listView, "Export failed: ${err.message}", Snackbar.LENGTH_LONG).show()
                    }
            }
        }
    }

    private val portableImportCall = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            viewLifecycleScope.launch {
                portableBackupManager.importAndMergeFromUri(uri)
                    .onSuccess { s ->
                        Snackbar.make(
                            listView,
                            "Merged portable backup (${s.favoritesCount} favorites, ${s.historyCount} history)",
                            Snackbar.LENGTH_LONG,
                        ).show()
                    }
                    .onFailure { err ->
                        Snackbar.make(listView, "Import failed: ${err.message}", Snackbar.LENGTH_LONG).show()
                    }
            }
        }
    }

    private val backupSelectCall = registerForActivityResult(
        ActivityResultContracts.OpenDocument(),
        this,
    )

    private val backupCreateCall = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        if (uri != null) {
            if (!BackupService.start(requireContext(), uri)) {
                Snackbar.make(
                    listView, R.string.operation_not_supported, Snackbar.LENGTH_SHORT,
                ).show()
            }
        }
    }

    override fun onCreatePreferences(savedInstanceState: Bundle?, rootKey: String?) {
        addPreferencesFromResource(R.xml.pref_backups)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        bindPeriodicalBackupSummary()
        viewModel.onError.observeEvent(viewLifecycleOwner, SnackbarErrorObserver(listView, this))
    }

    override fun onPreferenceTreeClick(preference: Preference): Boolean {
        return when (preference.key) {
            AppSettings.KEY_BACKUP -> {
                if (!backupCreateCall.tryLaunch(BackupUtils.generateFileName(preference.context))) {
                    Snackbar.make(
                        listView, R.string.operation_not_supported, Snackbar.LENGTH_SHORT,
                    ).show()
                }
                true
            }

            AppSettings.KEY_RESTORE -> {
                if (!backupSelectCall.tryLaunch(arrayOf("*/*"))) {
                    Snackbar.make(
                        listView, R.string.operation_not_supported, Snackbar.LENGTH_SHORT,
                    ).show()
                }
                true
            }

            "portable_backup_export" -> {
                if (!portableExportCall.tryLaunch(portableBackupManager.defaultFileName())) {
                    Snackbar.make(listView, R.string.operation_not_supported, Snackbar.LENGTH_SHORT).show()
                }
                true
            }

            "portable_backup_import" -> {
                if (!portableImportCall.tryLaunch(arrayOf("application/zip", "application/json", "*/*"))) {
                    Snackbar.make(listView, R.string.operation_not_supported, Snackbar.LENGTH_SHORT).show()
                }
                true
            }

            "portable_webdav_sync" -> {
                showWebDavSyncDialog()
                true
            }

            else -> super.onPreferenceTreeClick(preference)
        }
    }

    override fun onActivityResult(result: Uri?) {
        if (result != null) {
            router.showBackupRestoreDialog(result)
        }
    }

    private fun showWebDavSyncDialog() {
        val ctx = requireContext()
        val pad = (20 * resources.displayMetrics.density).toInt()
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad / 2, pad, 0)
        }
        val urlInput = EditText(ctx).apply {
            hint = "https://dav.example.com/yomitsu"
            setText(portableBackupManager.getWebDavUrl())
            inputType = InputType.TYPE_TEXT_VARIATION_URI
        }
        val userInput = EditText(ctx).apply {
            hint = "Username (optional)"
            setText(portableBackupManager.getWebDavUser())
        }
        val passInput = EditText(ctx).apply {
            hint = "Password / App Token (optional)"
            setText(portableBackupManager.getWebDavPassword())
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        container.addView(urlInput)
        container.addView(userInput)
        container.addView(passInput)

        MaterialAlertDialogBuilder(ctx)
            .setTitle("WebDAV Cross-Device Sync")
            .setMessage("Syncs yomitsu_portable_backup.json locally with your own WebDAV server using latest-timestamp-wins merge.")
            .setView(container)
            .setNegativeButton(android.R.string.cancel, null)
            .setNeutralButton("Save") { _, _ ->
                portableBackupManager.saveWebDavConfig(urlInput.text.toString(), userInput.text.toString(), passInput.text.toString())
                Snackbar.make(listView, "WebDAV settings saved locally", Snackbar.LENGTH_SHORT).show()
            }
            .setPositiveButton("Save & Sync") { _, _ ->
                portableBackupManager.saveWebDavConfig(urlInput.text.toString(), userInput.text.toString(), passInput.text.toString())
                viewLifecycleScope.launch {
                    portableBackupManager.syncWithWebDav()
                        .onSuccess { s ->
                            Snackbar.make(
                                listView,
                                "Synced (${s.favoritesCount} favorites, ${s.historyCount} history)",
                                Snackbar.LENGTH_LONG,
                            ).show()
                        }
                        .onFailure { err ->
                            Snackbar.make(listView, "WebDAV sync failed: ${err.message}", Snackbar.LENGTH_LONG).show()
                        }
                }
            }
            .show()
    }

    private fun bindPeriodicalBackupSummary() {
        val preference = findPreference<Preference>(AppSettings.KEY_BACKUP_PERIODICAL_ENABLED) ?: return
        val entries = resources.getStringArray(R.array.backup_frequency)
        val entryValues = resources.getStringArray(R.array.values_backup_frequency)
        viewModel.periodicalBackupFrequency.observe(viewLifecycleOwner) { freq ->
            preference.summary = if (freq == 0L) {
                getString(R.string.disabled)
            } else {
                val index = entryValues.indexOf(freq.toString())
                entries.getOrNull(index)
            }
        }
    }
}
