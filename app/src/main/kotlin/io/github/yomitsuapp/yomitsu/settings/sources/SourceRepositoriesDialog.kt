package io.github.yomitsuapp.yomitsu.settings.sources

import android.app.Dialog
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.setPadding
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dagger.hilt.android.AndroidEntryPoint
import io.github.yomitsuapp.parsers.registry.ConfigurableSourceRegistryLoader
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.parser.registry.RemoteRegistrySyncManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * Settings dialog for managing remote JSON Source Repositories (`Settings -> Sources`):
 * list/add/remove HTTPS manifest endpoints, import a local `.json` manifest (file picker or paste),
 * and trigger an immediate **Sync Now** without restarting the app.
 */
@AndroidEntryPoint
class SourceRepositoriesDialog : DialogFragment() {

	@Inject
	lateinit var syncManager: RemoteRegistrySyncManager

	private var statusView: TextView? = null
	private var repoListContainer: LinearLayout? = null
	private var syncButton: MaterialButton? = null

	private val importDocumentLauncher = registerForActivityResult(
		ActivityResultContracts.OpenDocument(),
	) { uri ->
		if (uri == null) return@registerForActivityResult
		lifecycleScope.launch {
			val rawJson = withContext(Dispatchers.IO) {
				runCatching {
					requireContext().contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
				}.getOrNull()
			}
			if (rawJson.isNullOrBlank()) {
				statusView?.text = "Could not read selected .json file"
				return@launch
			}
			val result = syncManager.importLocalManifestJson(rawJson)
			statusView?.text = result.message
			renderRepoList(syncManager.repositoryUrls.value)
		}
	}

	override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
		val ctx = requireContext()
		val pad = (16 * resources.displayMetrics.density).toInt()
		val smallGap = (8 * resources.displayMetrics.density).toInt()

		val root = LinearLayout(ctx).apply {
			orientation = LinearLayout.VERTICAL
			setPadding(pad)
		}

		val intro = TextView(ctx).apply {
			text = "Publish or subscribe to remote HTTPS JSON source manifests. Changes apply immediately without restarting."
			textSize = 13f
			alpha = 0.85f
		}
		root.addView(intro)

		val status = TextView(ctx).apply {
			text = currentSummaryText()
			textSize = 12.5f
			setPadding(0, smallGap, 0, smallGap)
		}
		statusView = status
		root.addView(status)

		val listContainer = LinearLayout(ctx).apply {
			orientation = LinearLayout.VERTICAL
		}
		repoListContainer = listContainer
		root.addView(listContainer)

		val urlInput = EditText(ctx).apply {
			hint = "https://example.com/sources.json"
			inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
			isSingleLine = true
		}
		val addRow = LinearLayout(ctx).apply {
			orientation = LinearLayout.HORIZONTAL
			gravity = Gravity.CENTER_VERTICAL
			setPadding(0, smallGap, 0, smallGap)
		}
		addRow.addView(urlInput, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
		val addBtn = MaterialButton(ctx).apply {
			text = getString(R.string.add)
			setOnClickListener {
				val entered = urlInput.text?.toString().orEmpty().trim()
				if (syncManager.addRepositoryUrl(entered)) {
					urlInput.text?.clear()
					status.text = "Added repository URL. Tap Sync Now to fetch."
				} else {
					urlInput.error = "Enter a valid http(s):// JSON URL"
				}
			}
		}
		addRow.addView(addBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
			marginStart = smallGap
		})
		root.addView(addRow)

		val actionsRow = LinearLayout(ctx).apply {
			orientation = LinearLayout.HORIZONTAL
		}
		val syncBtn = MaterialButton(ctx).apply {
			text = "Sync Now"
			setOnClickListener {
				lifecycleScope.launch {
					val results = syncManager.syncAllNow()
					val detail = results.joinToString("\n") { r -> "• ${r.message}" }
					statusView?.text = buildString {
						append(syncManager.lastSyncSummary.value)
						if (detail.isNotBlank()) {
							append('\n')
							append(detail)
						}
					}
				}
			}
		}
		syncButton = syncBtn
		actionsRow.addView(syncBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

		val importBtn = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
			text = "Import .json"
			setOnClickListener {
				importDocumentLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
			}
		}
		actionsRow.addView(importBtn, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
			marginStart = smallGap
		})
		root.addView(actionsRow)

		val pasteBtn = MaterialButton(ctx, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
			text = "Paste JSON Manifest"
			setOnClickListener { showPasteJsonDialog() }
		}
		root.addView(pasteBtn)

		val scroll = ScrollView(ctx).apply { addView(root) }

		renderRepoList(syncManager.repositoryUrls.value)
		lifecycleScope.launch {
			syncManager.repositoryUrls.collectLatest { urls ->
				renderRepoList(urls)
			}
		}
		lifecycleScope.launch {
			syncManager.isSyncing.collectLatest { busy ->
				syncButton?.isEnabled = !busy
				syncButton?.text = if (busy) "Syncing…" else "Sync Now"
			}
		}

		return MaterialAlertDialogBuilder(ctx)
			.setTitle(R.string.source_repositories_title)
			.setView(scroll)
			.setPositiveButton(R.string.close, null)
			.create()
	}

	private fun currentSummaryText(): String {
		val s = syncManager.lastSyncSummary.value
		val active = ConfigurableSourceRegistryLoader.sources.size
		return if (s.isNotBlank()) s else "$active remote source(s) active"
	}

	private fun renderRepoList(urls: List<String>) {
		val container = repoListContainer ?: return
		val ctx = context ?: return
		container.removeAllViews()
		if (urls.isEmpty()) {
			container.addView(
				TextView(ctx).apply {
					text = "No remote repositories configured."
					textSize = 12f
					alpha = 0.7f
				},
			)
			return
		}
		for (url in urls) {
			val row = LinearLayout(ctx).apply {
				orientation = LinearLayout.HORIZONTAL
				gravity = Gravity.CENTER_VERTICAL
			}
			row.addView(
				TextView(ctx).apply {
					text = url
					textSize = 12f
				},
				LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
			)
			row.addView(
				MaterialButton(ctx, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
					text = getString(R.string.remove)
					setOnClickListener {
						syncManager.removeRepositoryUrl(url)
						statusView?.text = currentSummaryText()
					}
				},
			)
			container.addView(row)
		}
	}

	private fun showPasteJsonDialog() {
		val ctx = context ?: return
		val pad = (16 * resources.displayMetrics.density).toInt()
		val input = EditText(ctx).apply {
			hint = """{"version":1,"sources":[...]}"""
			inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
			minLines = 6
			maxLines = 14
			gravity = Gravity.TOP or Gravity.START
		}
		val wrapper = LinearLayout(ctx).apply {
			orientation = LinearLayout.VERTICAL
			setPadding(pad)
			addView(input)
		}
		MaterialAlertDialogBuilder(ctx)
			.setTitle("Paste JSON Manifest")
			.setView(wrapper)
			.setNegativeButton(android.R.string.cancel, null)
			.setPositiveButton(R.string._import) { _, _ ->
				val text = input.text?.toString().orEmpty()
				lifecycleScope.launch {
					val res = syncManager.importLocalManifestJson(text)
					statusView?.text = res.message
				}
			}
			.show()
	}

	override fun onDestroyView() {
		statusView = null
		repoListContainer = null
		syncButton = null
		super.onDestroyView()
	}

	companion object {
		private const val TAG = "SourceRepositoriesDialog"

		fun show(fragmentManager: FragmentManager) {
			if (fragmentManager.findFragmentByTag(TAG) == null) {
				SourceRepositoriesDialog().show(fragmentManager, TAG)
			}
		}
	}
}
