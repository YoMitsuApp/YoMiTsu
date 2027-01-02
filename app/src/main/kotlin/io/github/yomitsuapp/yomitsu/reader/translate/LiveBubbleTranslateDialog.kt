/*
 * Adapted in part from https://github.com/kiritsuguxs/yomotsu (Apache License 2.0).
 * See NOTICE in the repository root for attribution details.
 */
package io.github.yomitsuapp.yomitsu.reader.translate

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.view.Gravity
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import io.github.yomitsuapp.yomitsu.reader.domain.ManhuarmStylePrefs

/**
 * Reader toolbar 🌐 bottom/modal sheet for Live Speech-Bubble OCR, Bubble Cleaning,
 * 47-language Translation, optional Gemini/Groq API keys, and per-series glossary entries.
 */
object LiveBubbleTranslateDialog {

	fun show(
		context: Context,
		sourceName: String?,
		seriesKey: String,
		prefs: LiveBubblePrefs,
		onApplied: () -> Unit,
	) {
		val d = context.resources.displayMetrics.density
		val isManhuarm = ManhuarmStylePrefs.isManhuarmSource(sourceName)
		val cur = prefs.settings.value
		var selectedSourceLang = cur.sourceLanguage
		var selectedLang = cur.targetLanguage
		var selectedScale = cur.fontScalePercent

		val scroll = ScrollView(context)
		val root = LinearLayout(context).apply {
			orientation = LinearLayout.VERTICAL
			val pad = (18 * d).toInt()
			setPadding(pad, pad, pad, pad)
			background = GradientDrawable().apply {
				setColor(Color.parseColor("#11101C"))
				cornerRadius = 16 * d
			}
		}
		scroll.addView(root)

		if (isManhuarm) {
			root.addView(
				TextView(context).apply {
					text = "Manhuarm already uses native DOM speech-bubble overlays & the floating ⚙️ drawer. Live OCR stays disabled on Manhuarm so those controls remain intact."
					setTextColor(Color.parseColor("#F5C542"))
					textSize = 13f
					setPadding(0, 0, 0, (12 * d).toInt())
				},
			)
		}

		val enableSwitch = MaterialSwitch(context).apply {
			text = "Live Bubble Translate (OCR + Clean Fill)"
			setTextColor(Color.WHITE)
			isChecked = cur.enabled && !isManhuarm
			isEnabled = !isManhuarm
		}
		root.addView(enableSwitch)

		val cleanFillSwitch = MaterialSwitch(context).apply {
			text = "Auto-clean bubble interior (inpaint fill)"
			setTextColor(Color.parseColor("#D4D0E8"))
			isChecked = cur.autoCleanFill
			isEnabled = !isManhuarm
		}
		root.addView(cleanFillSwitch)

		val srcLangLabel = TextView(context).apply {
			text = "Source Language (OCR Script)"
			setTextColor(Color.parseColor("#C4A7E7"))
			textSize = 12f
			setPadding(0, (10 * d).toInt(), 0, (4 * d).toInt())
		}
		root.addView(srcLangLabel)

		val srcLangBtn = MaterialButton(context).apply {
			text = selectedSourceLang.displayName
			isAllCaps = false
			isEnabled = !isManhuarm
			setOnClickListener {
				val langs = BubbleSourceLanguage.entries
				val labels = langs.map { it.displayName }.toTypedArray()
				val checkedIdx = langs.indexOf(selectedSourceLang).coerceAtLeast(0)
				MaterialAlertDialogBuilder(context)
					.setTitle("OCR Source Language")
					.setSingleChoiceItems(labels, checkedIdx) { dlg, which ->
						selectedSourceLang = langs[which]
						text = selectedSourceLang.displayName
						dlg.dismiss()
					}
					.setNegativeButton(android.R.string.cancel, null)
					.show()
			}
		}
		root.addView(srcLangBtn)

		val langLabel = TextView(context).apply {
			text = "Target Language"
			setTextColor(Color.parseColor("#C4A7E7"))
			textSize = 12f
			setPadding(0, (10 * d).toInt(), 0, (4 * d).toInt())
		}
		root.addView(langLabel)

		val langBtn = MaterialButton(context).apply {
			text = "${selectedLang.displayName} (${selectedLang.nativeName})"
			isAllCaps = false
			isEnabled = !isManhuarm
			setOnClickListener {
				val langs = BubbleTargetLanguage.entries
				val labels = langs.map { "${it.displayName} — ${it.nativeName}" }.toTypedArray()
				val checkedIdx = langs.indexOf(selectedLang).coerceAtLeast(0)
				MaterialAlertDialogBuilder(context)
					.setTitle("Choose Target Language (${langs.size})")
					.setSingleChoiceItems(labels, checkedIdx) { dlg, which ->
						selectedLang = langs[which]
						text = "${selectedLang.displayName} (${selectedLang.nativeName})"
						dlg.dismiss()
					}
					.setNegativeButton(android.R.string.cancel, null)
					.show()
			}
		}
		root.addView(langBtn)

		root.addView(
			TextView(context).apply {
				text = "Translation Engine"
				setTextColor(Color.parseColor("#C4A7E7"))
				textSize = 12f
				setPadding(0, (10 * d).toInt(), 0, (4 * d).toInt())
			},
		)

		val engines = LiveBubbleEngineMode.entries
		val engineSpinner = Spinner(context).apply {
			isEnabled = !isManhuarm
			adapter = ArrayAdapter(
				context,
				android.R.layout.simple_spinner_dropdown_item,
				engines.map { it.label },
			)
			setSelection(engines.indexOf(cur.engineMode).coerceAtLeast(0))
		}
		root.addView(engineSpinner)

		val sizeLabel = TextView(context).apply {
			text = "Bubble Text Size: $selectedScale%"
			setTextColor(Color.parseColor("#C4A7E7"))
			textSize = 12f
			setPadding(0, (10 * d).toInt(), 0, (4 * d).toInt())
		}
		root.addView(sizeLabel)

		val sizeSeek = SeekBar(context).apply {
			max = 80
			progress = (selectedScale - 70).coerceIn(0, 80)
			isEnabled = !isManhuarm
			setOnSeekBarChangeListener(
				object : SeekBar.OnSeekBarChangeListener {
					override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
						selectedScale = 70 + progress
						sizeLabel.text = "Bubble Text Size: $selectedScale%"
					}
					override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
					override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
				},
			)
		}
		root.addView(sizeSeek)

		val geminiInput = EditText(context).apply {
			hint = "Optional Gemini API Key (blank = free Google)"
			setText(cur.geminiApiKey)
			setTextColor(Color.WHITE)
			setHintTextColor(Color.parseColor("#88839E"))
			inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
			isEnabled = !isManhuarm
		}
		root.addView(geminiInput)

		val groqInput = EditText(context).apply {
			hint = "Optional Groq API Key (blank = free Google)"
			setText(cur.groqApiKey)
			setTextColor(Color.WHITE)
			setHintTextColor(Color.parseColor("#88839E"))
			inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
			isEnabled = !isManhuarm
		}
		root.addView(groqInput)

		root.addView(
			TextView(context).apply {
				val existingCount = prefs.loadGlossary(seriesKey).size
				text = "Series Glossary (optional term override — $existingCount saved)"
				setTextColor(Color.parseColor("#C4A7E7"))
				textSize = 12f
				setPadding(0, (10 * d).toInt(), 0, (4 * d).toInt())
			},
		)
		val glossaryRow = LinearLayout(context).apply {
			orientation = LinearLayout.HORIZONTAL
			gravity = Gravity.CENTER_VERTICAL
		}
		val glossarySrc = EditText(context).apply {
			hint = "Original term"
			setTextColor(Color.WHITE)
			setHintTextColor(Color.parseColor("#88839E"))
			layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
		}
		val glossaryDst = EditText(context).apply {
			hint = "Translated term"
			setTextColor(Color.WHITE)
			setHintTextColor(Color.parseColor("#88839E"))
			layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
		}
		glossaryRow.addView(glossarySrc)
		glossaryRow.addView(glossaryDst)
		root.addView(glossaryRow)

		MaterialAlertDialogBuilder(context)
			.setTitle("🌐 Live Bubble Translate")
			.setView(scroll)
			.setPositiveButton("Apply") { _, _ ->
				val gSrc = glossarySrc.text.toString().trim()
				val gDst = glossaryDst.text.toString().trim()
				if (gSrc.isNotEmpty() && gDst.isNotEmpty()) {
					prefs.saveGlossaryEntry(seriesKey, gSrc, gDst)
				}
				if (!isManhuarm) {
					prefs.update {
						it.copy(
							enabled = enableSwitch.isChecked,
							sourceLangCode = selectedSourceLang.code,
							targetLangCode = selectedLang.code,
							engineMode = engines[engineSpinner.selectedItemPosition.coerceIn(engines.indices)],
							geminiApiKey = geminiInput.text.toString().trim(),
							groqApiKey = groqInput.text.toString().trim(),
							fontScalePercent = selectedScale,
							autoCleanFill = cleanFillSwitch.isChecked,
						)
					}
					onApplied()
				}
			}
			.setNegativeButton(android.R.string.cancel, null)
			.show()
	}
}
