package io.github.yomitsuapp.yomitsu.onenovel.translation

import android.view.View
import android.widget.ImageButton
import android.widget.PopupMenu
import android.widget.TextView
import androidx.core.view.isVisible
import com.google.android.material.button.MaterialButton
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.translate.TranslateLanguageOption
import io.github.yomitsuapp.translate.ZeroConfigTranslator

/**
 * Reusable Chrome-style top auto-translation banner controller shared across Catalog grids,
 * Series Details, Chapter/Episode lists, and Novel/Comic Readers.
 */
class AutoTranslateBannerController(
	private val root: View,
	private val translationService: NovelTranslationService,
	private val onTranslateRequested: (sourceKey: String, detectedLang: String, targetLang: String) -> Unit,
	private val onShowOriginalRequested: (() -> Unit)? = null,
) {
	private val promptView: TextView = root.findViewById(R.id.text_translate_prompt)
	private val translateButton: MaterialButton = root.findViewById(R.id.button_translate_action)
	private val langButton: MaterialButton = root.findViewById(R.id.button_translate_lang)
	private val alwaysButton: MaterialButton = root.findViewById(R.id.button_translate_always)
	private val dismissButton: ImageButton = root.findViewById(R.id.button_translate_dismiss)

	private var currentSourceKey: String = ""
	private var currentDetectedLang: String = "zh-CN"
	private var isTranslatedState: Boolean = false

	init {
		translateButton.setOnClickListener {
			if (isTranslatedState && onShowOriginalRequested != null) {
				isTranslatedState = false
				updateButtonLabels()
				onShowOriginalRequested.invoke()
			} else {
				isTranslatedState = true
				updateButtonLabels()
				onTranslateRequested(currentSourceKey, currentDetectedLang, translationService.preferredLanguage.code)
			}
		}
		langButton.setOnClickListener { anchor ->
			val menu = PopupMenu(anchor.context, anchor)
			TranslateLanguageOption.DEFAULT_OPTIONS.forEachIndexed { idx, opt ->
				menu.menu.add(0, idx, idx, opt.displayName)
			}
			menu.setOnMenuItemClickListener { item ->
				val chosen = TranslateLanguageOption.DEFAULT_OPTIONS.getOrNull(item.itemId) ?: return@setOnMenuItemClickListener false
				translationService.preferredLanguage = TranslationLanguage.fromCode(chosen.code)
				updateButtonLabels()
				isTranslatedState = true
				updateButtonLabels()
				onTranslateRequested(currentSourceKey, currentDetectedLang, chosen.code)
				true
			}
			menu.show()
		}
		alwaysButton.setOnClickListener {
			val enabled = !translationService.isAlwaysTranslateSource(currentSourceKey)
			translationService.setAlwaysTranslateSource(currentSourceKey, enabled)
			updateAlwaysChip(enabled)
			if (enabled) {
				// Collapse banner immediately once enabled so it never interrupts browsing again.
				root.isVisible = false
				if (!isTranslatedState) {
					isTranslatedState = true
					updateButtonLabels()
					onTranslateRequested(currentSourceKey, currentDetectedLang, translationService.preferredLanguage.code)
				}
			}
		}
		dismissButton.setOnClickListener {
			translationService.dismissBannerForSession(currentSourceKey)
			root.isVisible = false
		}
	}

	/**
	 * Evaluates whether the Chrome-style banner should show for the given source + sample text.
	 * If "Always translate this source" is already enabled, automatically triggers translation.
	 */
	fun bind(
		sourceKey: String,
		sourceLocale: String?,
		sampleText: String? = null,
		forceKeepVisibleWhenTranslated: Boolean = false,
	) {
		val targetCode = translationService.preferredLanguage.code
		val detected = ZeroConfigTranslator.needsTranslationBanner(sourceLocale, targetCode, sampleText)
		if (detected == null) {
			root.isVisible = false
			return
		}
		currentSourceKey = sourceKey
		currentDetectedLang = detected

		val alwaysOn = translationService.isAlwaysTranslateSource(sourceKey)
		if (alwaysOn) {
			// Once user enables auto-translate, hide/collapse the banner permanently and translate silently.
			val shouldTrigger = !isTranslatedState
			isTranslatedState = true
			updateButtonLabels()
			updateAlwaysChip(true)
			root.isVisible = forceKeepVisibleWhenTranslated
			if (shouldTrigger) {
				onTranslateRequested(sourceKey, detected, targetCode)
			}
			return
		}

		if (translationService.isBannerDismissedForSession(sourceKey)) {
			root.isVisible = false
			return
		}

		updateButtonLabels()
		updateAlwaysChip(alwaysOn)
		root.isVisible = true
	}

	fun setTranslating(active: Boolean) {
		val srcName = TranslateLanguageOption.displayNameFor(currentDetectedLang)
		val tgtName = translationService.preferredLanguage.displayName
		promptView.text = if (active) {
			"Translating $srcName → $tgtName..."
		} else if (isTranslatedState) {
			"Translated $srcName → $tgtName"
		} else {
			"Translate $srcName to $tgtName?"
		}
		translateButton.isEnabled = !active
	}

	private fun updateButtonLabels() {
		val srcName = TranslateLanguageOption.displayNameFor(currentDetectedLang)
		val tgtName = translationService.preferredLanguage.displayName
		promptView.text = if (isTranslatedState) {
			"Translated $srcName → $tgtName"
		} else {
			"Translate $srcName to $tgtName?"
		}
		translateButton.text = if (isTranslatedState && onShowOriginalRequested != null) "Original" else "Translate"
		langButton.text = "$tgtName ▾"
	}

	private fun updateAlwaysChip(enabled: Boolean) {
		alwaysButton.text = if (enabled) "Always: ON ✓" else "Always translate"
		alwaysButton.setTextColor(if (enabled) 0xFF34D399.toInt() else 0xFFC4A7E7.toInt())
	}
}
