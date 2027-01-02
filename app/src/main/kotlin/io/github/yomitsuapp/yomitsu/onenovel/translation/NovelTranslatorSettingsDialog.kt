package io.github.yomitsuapp.yomitsu.onenovel.translation

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Full Novel Reader Translator settings dialog supporting:
 * - Explicit ON/OFF toggle + Display Mode (Translated / Original / Bilingual)
 * - Target language selector (English, Hindi, Spanish, Indonesian, etc.)
 * - Online APIs: Free Google Batch (default), Gemini, DeepSeek, ChatGPT/OpenAI, Groq, Custom OpenAI
 * - Xianxia / Cultivation glossary-aware prompting
 * - Downloadable & removable Offline ML Kit On-Device language packs with live status & size
 */
object NovelTranslatorSettingsDialog {

	fun show(
		context: Context,
		scope: CoroutineScope,
		service: NovelTranslationService,
		onApplied: () -> Unit,
	) {
		val d = context.resources.displayMetrics.density
		val scroll = ScrollView(context)
		val root = LinearLayout(context).apply {
			orientation = LinearLayout.VERTICAL
			val p = (18 * d).toInt()
			setPadding(p, p, p, p)
			background = GradientDrawable().apply {
				setColor(Color.parseColor("#11101C"))
				cornerRadius = 16 * d
			}
		}
		scroll.addView(root)

		val enableSwitch = MaterialSwitch(context).apply {
			text = "Enable Novel Chapter Translation"
			setTextColor(Color.WHITE)
			isChecked = service.isReaderTranslateEnabled && service.readerMode != NovelTranslationMode.ORIGINAL
		}
		root.addView(enableSwitch)

		val glossarySwitch = MaterialSwitch(context).apply {
			text = "Cultivation / Xianxia glossary prompt"
			setTextColor(Color.parseColor("#D4D0E8"))
			isChecked = service.useCultivationGlossary
		}
		root.addView(glossarySwitch)

		fun label(text: String) = TextView(context).apply {
			this.text = text
			setTextColor(Color.parseColor("#C4A7E7"))
			textSize = 12f
			setPadding(0, (10 * d).toInt(), 0, (4 * d).toInt())
		}

		root.addView(label("Display Mode"))
		val modes = NovelTranslationMode.entries
		val modeSpinner = Spinner(context).apply {
			adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, modes.map { it.label })
			setSelection(modes.indexOf(service.readerMode).coerceAtLeast(0))
		}
		root.addView(modeSpinner)

		root.addView(label("Target Language"))
		val langs = TranslationLanguage.entries
		val langSpinner = Spinner(context).apply {
			adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, langs.map { it.displayName })
			setSelection(langs.indexOf(service.preferredLanguage).coerceAtLeast(0))
		}
		root.addView(langSpinner)

		root.addView(label("Translation Provider"))
		val providers = NovelTranslatorProvider.entries
		val providerSpinner = Spinner(context).apply {
			adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, providers.map { it.label })
			setSelection(providers.indexOf(service.provider).coerceAtLeast(0))
		}
		root.addView(providerSpinner)

		val apiKeyInput = EditText(context).apply {
			hint = "API Key (Gemini / DeepSeek / OpenAI / Groq / Custom)"
			setText(service.apiKey)
			setTextColor(Color.WHITE)
			setHintTextColor(Color.parseColor("#88839E"))
			inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
		}
		val endpointInput = EditText(context).apply {
			hint = "Custom OpenAI Endpoint (e.g. https://.../v1)"
			setText(service.customEndpointUrl)
			setTextColor(Color.WHITE)
			setHintTextColor(Color.parseColor("#88839E"))
		}
		val modelInput = EditText(context).apply {
			hint = "Model Name (blank = provider default)"
			setText(service.customModelName)
			setTextColor(Color.WHITE)
			setHintTextColor(Color.parseColor("#88839E"))
		}
		root.addView(apiKeyInput)
		root.addView(endpointInput)
		root.addView(modelInput)

		fun syncProviderFields(idx: Int) {
			val p = providers.getOrElse(idx) { NovelTranslatorProvider.GOOGLE_FREE }
			val needsKey = p != NovelTranslatorProvider.GOOGLE_FREE && p != NovelTranslatorProvider.ML_KIT_OFFLINE
			apiKeyInput.visibility = if (needsKey) View.VISIBLE else View.GONE
			endpointInput.visibility = if (p == NovelTranslatorProvider.CUSTOM_OPENAI) View.VISIBLE else View.GONE
			modelInput.visibility = if (needsKey) View.VISIBLE else View.GONE
		}
		syncProviderFields(providerSpinner.selectedItemPosition)
		providerSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
			override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = syncProviderFields(position)
			override fun onNothingSelected(parent: AdapterView<*>?) = Unit
		}

		// Optional Offline ML Kit Model Pack Management (never required for Free Google Translate)
		val packSectionLabel = label("Optional Offline Model Pack (ML Kit On-Device • ~30 MB)")
		root.addView(packSectionLabel)
		val packStatus = TextView(context).apply {
			text = "Optional — not needed for Google Translate (Free - Instant)."
			setTextColor(Color.parseColor("#E0D9F2"))
			textSize = 12f
			setPadding(0, 0, 0, (6 * d).toInt())
		}
		root.addView(packStatus)

		val packProgress = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
			isIndeterminate = true
			visibility = View.GONE
		}
		root.addView(packProgress)

		val packActions = LinearLayout(context).apply {
			orientation = LinearLayout.HORIZONTAL
		}
		val downloadBtn = MaterialButton(context).apply {
			text = "Download Pack"
			isAllCaps = false
			layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
		}
		val deleteBtn = MaterialButton(context, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
			text = "Delete Pack"
			isAllCaps = false
			layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
				marginStart = (8 * d).toInt()
			}
		}
		packActions.addView(downloadBtn)
		packActions.addView(deleteBtn)
		root.addView(packActions)

		val customModelStorageMb = service.offlineModelsStorageBytes() / (1024f * 1024f)
		root.addView(
			TextView(context).apply {
				text = "Extra GGUF/ONNX storage: %.1f MB • %d file(s) in app storage".format(
					customModelStorageMb,
					service.listInstalledOfflineFiles().size,
				)
				setTextColor(Color.parseColor("#88839E"))
				textSize = 11f
				setPadding(0, (6 * d).toInt(), 0, 0)
			},
		)

		fun refreshPackStatusIfSelected() {
			val p = providers.getOrElse(providerSpinner.selectedItemPosition) { NovelTranslatorProvider.GOOGLE_FREE }
			if (p != NovelTranslatorProvider.ML_KIT_OFFLINE) {
				packStatus.text = "Optional — not needed for ${p.label}."
				deleteBtn.isEnabled = false
				return
			}
			val tgt = langs.getOrElse(langSpinner.selectedItemPosition) { TranslationLanguage.ENGLISH }
			scope.launch {
				val ok = service.isModelDownloaded(tgt)
				packStatus.text = if (ok) {
					"Chinese ↔ ${tgt.displayName}: Installed (Ready Offline)"
				} else {
					"Chinese ↔ ${tgt.displayName}: Not downloaded (~30 MB)"
				}
				deleteBtn.isEnabled = ok
			}
		}
		refreshPackStatusIfSelected()
		providerSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
			override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
				syncProviderFields(position)
				refreshPackStatusIfSelected()
			}
			override fun onNothingSelected(parent: AdapterView<*>?) = Unit
		}
		langSpinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
			override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) = refreshPackStatusIfSelected()
			override fun onNothingSelected(parent: AdapterView<*>?) = Unit
		}

		downloadBtn.setOnClickListener {
			val tgt = langs.getOrElse(langSpinner.selectedItemPosition) { TranslationLanguage.ENGLISH }
			packProgress.visibility = View.VISIBLE
			downloadBtn.isEnabled = false
			packStatus.text = "Downloading Chinese ↔ ${tgt.displayName} offline pack…"
			scope.launch {
				val res = service.ensureModelDownloaded(tgt, requireWifi = false)
				packProgress.visibility = View.GONE
				downloadBtn.isEnabled = true
				if (res.isSuccess) {
					Toast.makeText(context, "Offline ${tgt.displayName} pack ready!", Toast.LENGTH_SHORT).show()
				} else {
					Toast.makeText(context, "Download failed: ${res.exceptionOrNull()?.message ?: "network error"}", Toast.LENGTH_SHORT).show()
				}
				refreshPackStatusIfSelected()
			}
		}
		deleteBtn.setOnClickListener {
			val tgt = langs.getOrElse(langSpinner.selectedItemPosition) { TranslationLanguage.ENGLISH }
			scope.launch {
				service.deleteMlKitModel(tgt)
				Toast.makeText(context, "Deleted offline ${tgt.displayName} pack", Toast.LENGTH_SHORT).show()
				refreshPackStatusIfSelected()
			}
		}

		MaterialAlertDialogBuilder(context)
			.setTitle("🌐 Novel Translator")
			.setView(scroll)
			.setPositiveButton("Apply") { _, _ ->
				service.isReaderTranslateEnabled = enableSwitch.isChecked
				service.useCultivationGlossary = glossarySwitch.isChecked
				val chosenMode = modes.getOrElse(modeSpinner.selectedItemPosition) { NovelTranslationMode.TRANSLATED }
				service.readerMode = if (!enableSwitch.isChecked) NovelTranslationMode.ORIGINAL else chosenMode
				service.preferredLanguage = langs.getOrElse(langSpinner.selectedItemPosition) { TranslationLanguage.ENGLISH }
				service.provider = providers.getOrElse(providerSpinner.selectedItemPosition) { NovelTranslatorProvider.GOOGLE_FREE }
				service.apiKey = apiKeyInput.text.toString().trim()
				service.customEndpointUrl = endpointInput.text.toString().trim()
				service.customModelName = modelInput.text.toString().trim()
				onApplied()
			}
			.setNegativeButton(android.R.string.cancel, null)
			.show()
	}
}
