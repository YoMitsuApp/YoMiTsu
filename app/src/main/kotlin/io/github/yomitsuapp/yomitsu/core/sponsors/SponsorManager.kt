package io.github.yomitsuapp.yomitsu.core.sponsors

import android.content.Context
import androidx.core.content.edit
import io.github.yomitsuapp.yomitsu.BuildConfig
import io.github.yomitsuapp.yomitsu.core.reporter.GitHubIssueReporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class SponsorStatus(
	val githubUsername: String = "",
	val isVerified: Boolean = false,
	val tierLabel: String = "",
	val verifiedAtMs: Long = 0L,
)

sealed interface SponsorVerifyResult {
	data class Verified(val username: String, val tierLabel: String) : SponsorVerifyResult
	data class NotFound(val message: String) : SponsorVerifyResult
	data class NeedsToken(val message: String) : SponsorVerifyResult
}

/**
 * Manages safe, zero-credential GitHub Sponsors verification against `OneShadowAK`
 * (`https://github.com/sponsors/OneShadowAK`).
 *
 * Unlocks Sponsor-Exclusive 3D Cyber-Cat Splash Outfits (`royal_velvet_cape`, `santa_cyber_cat`)
 * and the Verified Sponsor Badge when verified via GitHub's Sponsors API.
 */
object SponsorManager {

	const val SPONSORS_URL = "https://github.com/sponsors/OneShadowAK"
	const val WEBSITE_SPONSOR_URL = "https://oneshadowak.github.io/#sponsor"
	const val PUBLIC_SPONSORS_JSON_URL = "https://raw.githubusercontent.com/YoMitsuApp/.github/main/sponsors.json"
	const val CALLBACK_URI = "yomitsu://sponsor/callback"

	private const val PREFS_NAME = "yomitsu_sponsor_prefs"
	private const val KEY_USERNAME = "sponsor_github_username"
	private const val KEY_VERIFIED = "sponsor_verified"
	private const val KEY_TIER = "sponsor_tier"
	private const val KEY_VERIFIED_AT = "sponsor_verified_at"

	val SPONSOR_EXCLUSIVE_SPLASH_IDS = setOf("royal_velvet_cape", "santa_cyber_cat")

	private val statusFlow = MutableStateFlow(SponsorStatus())
	private var initialized = false

	private val http by lazy {
		OkHttpClient.Builder()
			.connectTimeout(12, TimeUnit.SECONDS)
			.readTimeout(15, TimeUnit.SECONDS)
			.build()
	}

	fun observe(context: Context): StateFlow<SponsorStatus> {
		if (!initialized) {
			initialized = true
			statusFlow.value = read(context)
		}
		return statusFlow.asStateFlow()
	}

	fun read(context: Context): SponsorStatus {
		val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
		return SponsorStatus(
			githubUsername = prefs.getString(KEY_USERNAME, "").orEmpty(),
			isVerified = prefs.getBoolean(KEY_VERIFIED, false),
			tierLabel = prefs.getString(KEY_TIER, "").orEmpty(),
			verifiedAtMs = prefs.getLong(KEY_VERIFIED_AT, 0L),
		)
	}

	fun isSplashUnlocked(context: Context, splashId: String): Boolean {
		if (splashId !in SPONSOR_EXCLUSIVE_SPLASH_IDS) return true
		return read(context).isVerified
	}

	fun clearVerification(context: Context) {
		val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
		prefs.edit { clear() }
		statusFlow.value = SponsorStatus()
	}

	/**
	 * Verifies `username` token-free first against `YoMitsuApp/.github/sponsors.json`, and falls
	 * back to GitHub GraphQL API when a read-only token is configured (for private sponsorships).
	 */
	suspend fun verifySponsor(context: Context, usernameInput: String): SponsorVerifyResult = withContext(Dispatchers.IO) {
		val username = usernameInput.trim().removePrefix("@")
		if (username.isBlank()) {
			return@withContext SponsorVerifyResult.NotFound("Please enter your GitHub username.")
		}

		// 1. Token-free lookup against public sponsors.json
		val publicMatch = runCatching {
			val pubReq = Request.Builder()
				.url(PUBLIC_SPONSORS_JSON_URL)
				.header("Accept", "application/json")
				.header("User-Agent", "YoMiTsu/${BuildConfig.VERSION_NAME}")
				.build()
			http.newCall(pubReq).execute().use { resp ->
				if (!resp.isSuccessful) return@use null
				val root = JSONObject(resp.body?.string().orEmpty())
				val arr = root.optJSONArray("sponsors") ?: return@use null
				for (i in 0 until arr.length()) {
					val item = arr.optJSONObject(i) ?: continue
					val login = item.optString("username").ifBlank { item.optString("login") }
					if (login.equals(username, ignoreCase = true)) {
						return@use item.optString("tier").ifBlank { "GitHub Sponsor" }
					}
				}
				null
			}
		}.getOrNull()

		if (publicMatch != null) {
			saveVerified(context, username, publicMatch)
			return@withContext SponsorVerifyResult.Verified(username, publicMatch)
		}

		val token = GitHubIssueReporter.getStoredToken(context)
		if (token.isBlank()) {
			return@withContext SponsorVerifyResult.NotFound(
				"No public sponsor entry found for @$username in sponsors.json yet. Public sponsors refresh automatically every 30 min — or add an optional read-only token in Report Issue for private sponsorships.",
			)
		}

		// 1. Check viewer sponsorship or maintainer's public sponsor list via GraphQL
		val query = """
			query {
			  user(login: "OneShadowAK") {
			    sponsorshipsAsMaintainer(first: 100, includePrivate: false) {
			      nodes {
			        sponsorEntity {
			          ... on User { login }
			          ... on Organization { login }
			        }
			        tier { name }
			      }
			    }
			  }
			  viewer {
			    login
			    sponsorshipForViewerAsSponsor(maintainer: { login: "OneShadowAK" }) {
			      isActive
			      tier { name }
			    }
			  }
			}
		""".trimIndent()
		val payload = JSONObject().put("query", query).toString()
		val req = Request.Builder()
			.url("https://api.github.com/graphql")
			.header("Authorization", "Bearer $token")
			.header("Accept", "application/vnd.github+json")
			.header("User-Agent", "YoMiTsu/${BuildConfig.VERSION_NAME}")
			.post(payload.toRequestBody("application/json; charset=utf-8".toMediaType()))
			.build()

		runCatching {
			http.newCall(req).execute().use { resp ->
				if (!resp.isSuccessful) {
					return@withContext SponsorVerifyResult.NeedsToken("GitHub API returned HTTP ${resp.code}. Verify your token has read:user scope.")
				}
				val root = JSONObject(resp.body?.string().orEmpty())
				val data = root.optJSONObject("data")
					?: return@withContext SponsorVerifyResult.NotFound("Could not read GitHub Sponsors response.")

				// Check if viewer itself sponsors OneShadowAK
				val viewer = data.optJSONObject("viewer")
				val viewerLogin = viewer?.optString("login").orEmpty()
				val viewerSponsorship = viewer?.optJSONObject("sponsorshipForViewerAsSponsor")
				if (viewerLogin.equals(username, ignoreCase = true) && viewerSponsorship?.optBoolean("isActive") == true) {
					val tier = viewerSponsorship.optJSONObject("tier")?.optString("name").orEmpty().ifBlank { "GitHub Sponsor" }
					saveVerified(context, username, tier)
					return@withContext SponsorVerifyResult.Verified(username, tier)
				}

				// Check OneShadowAK's public sponsor nodes
				val nodes = data.optJSONObject("user")
					?.optJSONObject("sponsorshipsAsMaintainer")
					?.optJSONArray("nodes")
				if (nodes != null) {
					for (i in 0 until nodes.length()) {
						val n = nodes.optJSONObject(i) ?: continue
						val login = n.optJSONObject("sponsorEntity")?.optString("login").orEmpty()
						if (login.equals(username, ignoreCase = true)) {
							val tier = n.optJSONObject("tier")?.optString("name").orEmpty().ifBlank { "GitHub Sponsor" }
							saveVerified(context, username, tier)
							return@withContext SponsorVerifyResult.Verified(username, tier)
						}
					}
				}
				SponsorVerifyResult.NotFound("No active public sponsorship found for @$username on github.com/sponsors/OneShadowAK yet.")
			}
		}.getOrElse { err ->
			SponsorVerifyResult.NotFound("Verification failed: ${err.localizedMessage ?: "network error"}")
		}
	}

	private fun saveVerified(context: Context, username: String, tier: String) {
		val now = System.currentTimeMillis()
		val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
		prefs.edit {
			putString(KEY_USERNAME, username)
			putBoolean(KEY_VERIFIED, true)
			putString(KEY_TIER, tier)
			putLong(KEY_VERIFIED_AT, now)
		}
		statusFlow.value = SponsorStatus(username, true, tier, now)
	}
}
