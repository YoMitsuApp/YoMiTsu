package io.github.yomitsuapp.yomitsu.browser

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Message
import android.view.Menu
import android.view.MenuItem
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.activity.result.contract.ActivityResultContract
import androidx.lifecycle.lifecycleScope
import com.google.android.material.snackbar.Snackbar
import dagger.hilt.android.AndroidEntryPoint
import io.github.yomitsuapp.parsers.model.MangaSource
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.adblock.UBlockAdBlockEngine
import io.github.yomitsuapp.yomitsu.core.adblock.UBlockShieldDialog
import io.github.yomitsuapp.yomitsu.core.exceptions.InteractiveActionRequiredException
import io.github.yomitsuapp.yomitsu.core.nav.AppRouter
import io.github.yomitsuapp.yomitsu.core.nav.router
import io.github.yomitsuapp.yomitsu.core.network.cookies.CookieSyncHelper
import io.github.yomitsuapp.yomitsu.core.network.cookies.MutableCookieJar
import io.github.yomitsuapp.yomitsu.core.parser.ParserMangaRepository
import io.github.yomitsuapp.yomitsu.core.util.ext.getDisplayMessage
import io.github.yomitsuapp.yomitsu.core.util.ext.printStackTraceDebug
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class BrowserActivity : BaseBrowserActivity() {

	@Inject
	lateinit var cookieJar: MutableCookieJar

	private var shieldUpdater: ((Int, Boolean) -> Unit)? = null

	override fun onCreate2(savedInstanceState: Bundle?, source: MangaSource, repository: ParserMangaRepository?) {
		UBlockAdBlockEngine.ensureInitialized(this)
		setDisplayHomeAsUp(isEnabled = true, showUpAsClose = true)
		viewBinding.webView.settings.setSupportMultipleWindows(true)
		viewBinding.webView.settings.javaScriptCanOpenWindowsAutomatically = false
		viewBinding.webView.webChromeClient = object : WebChromeClient() {
			override fun onCreateWindow(
				view: WebView?,
				isDialog: Boolean,
				isUserGesture: Boolean,
				resultMsg: Message?,
			): Boolean {
				val current = view?.url ?: intent?.dataString
				val hit = view?.hitTestResult?.extra.orEmpty()
				if (UBlockAdBlockEngine.isPopupBlocked(hit, current)) {
					updateShieldBadge(current)
					return false
				}
				if (hit.startsWith("http")) {
					view?.loadUrl(hit)
				}
				return false
			}
		}
		viewBinding.webView.webViewClient = BrowserClient(this) { count, url ->
			val active = UBlockAdBlockEngine.state.value.enabled && !UBlockAdBlockEngine.isSiteWhitelisted(url)
			shieldUpdater?.invoke(count, active)
		}
		lifecycleScope.launch {
			try {
				proxyProvider.applyWebViewConfig()
			} catch (e: Exception) {
				e.printStackTraceDebug()
				Snackbar.make(viewBinding.webView, e.getDisplayMessage(resources), Snackbar.LENGTH_LONG).show()
			}
			if (savedInstanceState == null) {
				val url = intent?.dataString
				if (url.isNullOrEmpty()) {
					finishAfterTransition()
				} else {
					onTitleChanged(
						intent?.getStringExtra(AppRouter.KEY_TITLE) ?: getString(R.string.loading_),
						url,
					)
					viewBinding.webView.loadUrl(url)
				}
			}
		}
	}

	private fun updateShieldBadge(pageUrl: String?) {
		val count = UBlockAdBlockEngine.getBlockedCount(pageUrl)
		val active = UBlockAdBlockEngine.state.value.enabled && !UBlockAdBlockEngine.isSiteWhitelisted(pageUrl)
		shieldUpdater?.invoke(count, active)
	}

	override fun onCreateOptionsMenu(menu: Menu): Boolean {
		super.onCreateOptionsMenu(menu)
		menuInflater.inflate(R.menu.opt_browser, menu)
		val shieldItem = menu.add(Menu.NONE, ID_ACTION_UBLOCK_SHIELD, 0, "uBlock Shield")
		shieldItem.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
		val (shieldView, updater) = UBlockShieldDialog.createShieldBadgeView(
			context = this,
			getPageUrl = { viewBinding.webView.url ?: intent?.dataString },
			onRefreshPage = { viewBinding.webView.reload() },
			onStateChanged = { updateShieldBadge(viewBinding.webView.url ?: intent?.dataString) },
		)
		shieldUpdater = updater
		shieldItem.actionView = shieldView
		return true
	}

	override fun onPause() {
		CookieSyncHelper.flushForUrl(viewBinding.webView.url ?: intent?.dataString, cookieJar)
		super.onPause()
	}

	override fun onOptionsItemSelected(item: MenuItem): Boolean = when (item.itemId) {
		android.R.id.home -> {
			CookieSyncHelper.flushForUrl(viewBinding.webView.url, cookieJar)
			viewBinding.webView.stopLoading()
			finishAfterTransition()
			true
		}

		ID_ACTION_UBLOCK_SHIELD -> {
			UBlockShieldDialog.showPopup(
				context = this,
				pageUrl = viewBinding.webView.url ?: intent?.dataString,
				onRefreshPage = { viewBinding.webView.reload() },
				onStateChanged = { updateShieldBadge(viewBinding.webView.url ?: intent?.dataString) },
			)
			true
		}

		R.id.action_browser -> {
			if (!router.openExternalBrowser(viewBinding.webView.url.orEmpty(), item.title)) {
				Snackbar.make(viewBinding.webView, R.string.operation_not_supported, Snackbar.LENGTH_SHORT).show()
			}
			true
		}

		else -> super.onOptionsItemSelected(item)
	}

	class Contract : ActivityResultContract<InteractiveActionRequiredException, Unit>() {
		override fun createIntent(
			context: Context,
			input: InteractiveActionRequiredException
		): Intent = AppRouter.browserIntent(
			context = context,
			url = input.url,
			source = input.source,
			title = null,
		)

		override fun parseResult(resultCode: Int, intent: Intent?): Unit = Unit
	}

	companion object {
		const val TAG = "BrowserActivity"
		private const val ID_ACTION_UBLOCK_SHIELD = 9801
	}
}
