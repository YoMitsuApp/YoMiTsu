package io.github.yomitsuapp.yomitsu.core.adblock

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatDialog
import com.google.android.material.materialswitch.MaterialSwitch
import io.github.yomitsuapp.yomitsu.R

/**
 * Chrome-style red uBlock Origin shield badge (`🛡️ X`) + popup control panel matching the v5.3.9
 * watch player & in-app browser reference.
 */
object UBlockShieldDialog {

	fun createShieldBadgeView(
		context: Context,
		getPageUrl: () -> String?,
		onRefreshPage: () -> Unit,
		onStateChanged: () -> Unit = {},
	): Pair<FrameLayout, (Int, Boolean) -> Unit> {
		UBlockAdBlockEngine.ensureInitialized(context)
		val d = context.resources.displayMetrics.density
		fun dp(v: Int): Int = (v * d).toInt()

		val container = FrameLayout(context).apply {
			layoutParams = ViewGroup.LayoutParams(dp(42), dp(36))
			isClickable = true
			isFocusable = true
		}

		val shieldBg = TextView(context).apply {
			text = "⛨"
			textSize = 20f
			gravity = Gravity.CENTER
			setTextColor(Color.WHITE)
			background = GradientDrawable().apply {
				shape = GradientDrawable.RECTANGLE
				cornerRadius = 8f * d
				setColor(Color.parseColor("#8E1616"))
			}
			layoutParams = FrameLayout.LayoutParams(dp(30), dp(28), Gravity.CENTER)
		}
		container.addView(shieldBg)

		val countBadge = TextView(context).apply {
			text = "0"
			textSize = 8.5f
			setTypeface(typeface, Typeface.BOLD)
			setTextColor(Color.WHITE)
			gravity = Gravity.CENTER
			setPadding(dp(4), dp(0), dp(4), dp(0))
			background = GradientDrawable().apply {
				shape = GradientDrawable.RECTANGLE
				cornerRadius = 999f
				setColor(Color.parseColor("#11131C"))
				setStroke(dp(1), Color.parseColor("#FF5252"))
			}
			layoutParams = FrameLayout.LayoutParams(
				ViewGroup.LayoutParams.WRAP_CONTENT,
				dp(14),
				Gravity.BOTTOM or Gravity.END,
			)
		}
		container.addView(countBadge)

		val updater: (Int, Boolean) -> Unit = { count, active ->
			countBadge.text = if (count > 99) "99+" else count.toString()
			(shieldBg.background as? GradientDrawable)?.setColor(
				Color.parseColor(if (active) "#8E1616" else "#3F3F46"),
			)
		}

		updater(
			UBlockAdBlockEngine.getBlockedCount(getPageUrl()),
			UBlockAdBlockEngine.state.value.enabled && !UBlockAdBlockEngine.isSiteWhitelisted(getPageUrl()),
		)

		container.setOnClickListener {
			showPopup(
				context = context,
				pageUrl = getPageUrl(),
				onRefreshPage = onRefreshPage,
				onStateChanged = {
					updater(
						UBlockAdBlockEngine.getBlockedCount(getPageUrl()),
						UBlockAdBlockEngine.state.value.enabled && !UBlockAdBlockEngine.isSiteWhitelisted(getPageUrl()),
					)
					onStateChanged()
				},
			)
		}

		return container to updater
	}

	fun showPopup(
		context: Context,
		pageUrl: String?,
		onRefreshPage: () -> Unit,
		onStateChanged: () -> Unit = {},
	) {
		UBlockAdBlockEngine.ensureInitialized(context)
		val d = context.resources.displayMetrics.density
		fun dp(v: Int): Int = (v * d).toInt()
		val dialog = AppCompatDialog(context, android.R.style.Theme_Translucent_NoTitleBar).apply {
			requestWindowFeature(Window.FEATURE_NO_TITLE)
			setCanceledOnTouchOutside(true)
			setCancelable(true)
		}

		val outer = FrameLayout(context).apply {
			setBackgroundColor(Color.parseColor("#88000000"))
			setOnClickListener { dialog.dismiss() }
		}
		val card = LinearLayout(context).apply {
			orientation = LinearLayout.VERTICAL
			setPadding(dp(18), dp(16), dp(18), dp(16))
			background = GradientDrawable().apply {
				shape = GradientDrawable.RECTANGLE
				cornerRadius = 18f * d
				setColor(Color.parseColor("#181924"))
				setStroke(dp(1), Color.parseColor("#3B3D56"))
			}
			isClickable = true
			layoutParams = FrameLayout.LayoutParams(dp(286), ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
		}

		val headerRow = LinearLayout(context).apply {
			orientation = LinearLayout.HORIZONTAL
			gravity = Gravity.CENTER_VERTICAL
		}
		val titleTv = TextView(context).apply {
			text = "uBlock Origin"
			textSize = 15f
			setTypeface(typeface, Typeface.BOLD)
			setTextColor(Color.WHITE)
			layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
		}
		val statusPill = TextView(context).apply {
			textSize = 10.5f
			setTypeface(typeface, Typeface.BOLD)
			setPadding(dp(10), dp(3), dp(10), dp(3))
		}
		headerRow.addView(titleTv)
		headerRow.addView(statusPill)
		card.addView(headerRow)

		val powerBtn = TextView(context).apply {
			text = "⏻"
			textSize = 36f
			gravity = Gravity.CENTER
			setTextColor(Color.WHITE)
			layoutParams = LinearLayout.LayoutParams(dp(82), dp(82)).apply {
				gravity = Gravity.CENTER_HORIZONTAL
				topMargin = dp(16)
				bottomMargin = dp(14)
			}
		}
		card.addView(powerBtn)

		val blockedRow = LinearLayout(context).apply {
			orientation = LinearLayout.HORIZONTAL
			gravity = Gravity.CENTER_VERTICAL
			setPadding(0, dp(4), 0, dp(10))
		}
		blockedRow.addView(
			ImageView(context).apply {
				setImageResource(R.drawable.ic_shield_check)
				setColorFilter(Color.parseColor("#C4B5FD"))
				layoutParams = LinearLayout.LayoutParams(dp(18), dp(18)).apply { marginEnd = dp(8) }
			},
		)
		val blockedTv = TextView(context).apply {
			textSize = 13f
			setTypeface(typeface, Typeface.BOLD)
			setTextColor(Color.WHITE)
		}
		blockedRow.addView(blockedTv)
		card.addView(blockedRow)

		val popupSwitch = MaterialSwitch(context).apply {
			text = "Block Popups"
			setTextColor(Color.parseColor("#E5E7EB"))
			isChecked = UBlockAdBlockEngine.state.value.blockPopups
		}
		card.addView(popupSwitch)

		val redirectSwitch = MaterialSwitch(context).apply {
			text = "Redirect Guard"
			setTextColor(Color.parseColor("#E5E7EB"))
			isChecked = UBlockAdBlockEngine.state.value.redirectGuard
		}
		card.addView(redirectSwitch)

		val cosmeticSwitch = MaterialSwitch(context).apply {
			text = "Cosmetic Filtering & Defusers"
			setTextColor(Color.parseColor("#E5E7EB"))
			isChecked = UBlockAdBlockEngine.state.value.cosmeticFiltering
		}
		card.addView(cosmeticSwitch)

		val thirdPartySwitch = MaterialSwitch(context).apply {
			text = "Block 3rd-Party Scripts"
			setTextColor(Color.parseColor("#E5E7EB"))
			isChecked = UBlockAdBlockEngine.state.value.blockThirdPartyScripts
		}
		card.addView(thirdPartySwitch)

		val rulesInfoTv = TextView(context).apply {
			text = "${UBlockAdBlockEngine.loadedRuleCount.let { "%,d".format(it) }} rules active (EasyList + Privacy + uBlock)"
			textSize = 10.5f
			setTextColor(Color.parseColor("#9CA3AF"))
			setPadding(0, dp(4), 0, dp(4))
		}
		card.addView(rulesInfoTv)

		val logBtn = TextView(context).apply {
			text = "View Blocked Request Log"
			textSize = 11.5f
			setTypeface(typeface, Typeface.BOLD)
			setTextColor(Color.parseColor("#F59E0B"))
			setPadding(0, dp(4), 0, dp(4))
			setOnClickListener {
				val entries = UBlockAdBlockEngine.getRecentBlockedLog()
				val msg = if (entries.isEmpty()) {
					"No blocked requests recorded yet on this session."
				} else {
					entries.take(25).joinToString("\n\n") { "[${it.reason}] ${it.host}\n${it.url}" }
				}
				androidx.appcompat.app.AlertDialog.Builder(context)
					.setTitle("Blocked Requests (${entries.size})")
					.setMessage(msg)
					.setPositiveButton(android.R.string.ok, null)
					.show()
			}
		}
		card.addView(logBtn)

		val footerRow = LinearLayout(context).apply {
			orientation = LinearLayout.HORIZONTAL
			gravity = Gravity.CENTER
			setPadding(0, dp(12), 0, 0)
		}
		val refreshBtn = TextView(context).apply {
			text = "Refresh Page"
			textSize = 12f
			setTypeface(typeface, Typeface.BOLD)
			setTextColor(Color.parseColor("#38BDF8"))
			setPadding(dp(10), dp(6), dp(10), dp(6))
			setOnClickListener {
				dialog.dismiss()
				onRefreshPage()
			}
		}
		val divider = TextView(context).apply {
			text = "|"
			setTextColor(Color.parseColor("#52526B"))
		}
		val whitelistBtn = TextView(context).apply {
			textSize = 12f
			setTypeface(typeface, Typeface.BOLD)
			setTextColor(Color.parseColor("#C4A7E7"))
			setPadding(dp(10), dp(6), dp(10), dp(6))
		}
		footerRow.addView(refreshBtn)
		footerRow.addView(divider)
		footerRow.addView(whitelistBtn)
		card.addView(footerRow)

		fun syncUi() {
			val s = UBlockAdBlockEngine.state.value
			val whitelisted = UBlockAdBlockEngine.isSiteWhitelisted(pageUrl)
			val active = s.enabled && !whitelisted
			statusPill.text = when {
				!s.enabled -> "OFF"
				whitelisted -> "PAUSED"
				else -> "ON"
			}
			statusPill.setTextColor(if (active) Color.parseColor("#D1FAE5") else Color.parseColor("#E5E7EB"))
			statusPill.background = GradientDrawable().apply {
				shape = GradientDrawable.RECTANGLE
				cornerRadius = 999f
				setColor(if (active) Color.parseColor("#14532D") else Color.parseColor("#3F3F46"))
			}
			powerBtn.background = GradientDrawable().apply {
				shape = GradientDrawable.OVAL
				setColor(Color.parseColor(if (active) "#162A63" else "#272732"))
				setStroke(dp(3), Color.parseColor(if (active) "#3B82F6" else "#71717A"))
			}
			val count = UBlockAdBlockEngine.getBlockedCount(pageUrl)
			blockedTv.text = "$count Ads & Popups Blocked"
			whitelistBtn.text = if (whitelisted) "Enable on this site" else "Whitelist this site"
		}

		syncUi()

		powerBtn.setOnClickListener {
			UBlockAdBlockEngine.toggleEnabled()
			syncUi()
			onStateChanged()
		}
		popupSwitch.setOnCheckedChangeListener { _, checked ->
			UBlockAdBlockEngine.setBlockPopups(checked)
			onStateChanged()
		}
		redirectSwitch.setOnCheckedChangeListener { _, checked ->
			UBlockAdBlockEngine.setRedirectGuard(checked)
			onStateChanged()
		}
		cosmeticSwitch.setOnCheckedChangeListener { _, checked ->
			UBlockAdBlockEngine.setCosmeticFiltering(checked)
			onStateChanged()
		}
		thirdPartySwitch.setOnCheckedChangeListener { _, checked ->
			UBlockAdBlockEngine.setBlockThirdPartyScripts(checked)
			onStateChanged()
		}
		whitelistBtn.setOnClickListener {
			UBlockAdBlockEngine.toggleWhitelist(pageUrl)
			syncUi()
			onStateChanged()
		}

		outer.addView(card)
		dialog.setContentView(outer, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
		dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
		dialog.show()
	}
}
