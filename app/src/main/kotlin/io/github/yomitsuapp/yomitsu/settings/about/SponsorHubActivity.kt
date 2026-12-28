package io.github.yomitsuapp.yomitsu.settings.about

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.browser.customtabs.CustomTabColorSchemeParams
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.yomitsuapp.yomitsu.BuildConfig
import io.github.yomitsuapp.yomitsu.core.sponsors.SponsorFeatureRequestBottomSheet
import io.github.yomitsuapp.yomitsu.core.sponsors.SponsorManager
import io.github.yomitsuapp.yomitsu.core.sponsors.SponsorVerifyResult
import kotlinx.coroutines.launch

/**
 * Non-intrusive Support & GitHub Sponsors Hub (`Settings → Support & Sponsor` and top-bar ♡).
 *
 * Zero card/bank credentials ever touch the APK — sponsorship opens securely in a Chrome Custom Tab
 * backed by GitHub Sponsors (Stripe Express).
 */
class SponsorHubActivity : AppCompatActivity() {

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		setContent {
			MaterialTheme {
				val status by SponsorManager.observe(this).collectAsState()
				SponsorHubScreen(
					status = status,
					onOpenSponsorCustomTab = { openInCustomTab(SponsorManager.SPONSORS_URL) },
					onOpenWebsiteSponsor = { openInCustomTab(SponsorManager.WEBSITE_SPONSOR_URL) },
					onOpenUrl = { url -> openInCustomTab(url) },
					onVerify = { username -> SponsorManager.verifySponsor(this, username) },
					onClearSponsor = { SponsorManager.clearVerification(this) },
					onOpenFeatureRequest = { SponsorFeatureRequestBottomSheet.show(this) },
					onBack = { finish() },
				)
			}
		}
	}

	private fun openInCustomTab(url: String) {
		val uri = Uri.parse(url)
		runCatching {
			val colorParams = CustomTabColorSchemeParams.Builder()
				.setToolbarColor(0xFF0D0A1A.toInt())
				.build()
			CustomTabsIntent.Builder()
				.setDefaultColorSchemeParams(colorParams)
				.setShowTitle(true)
				.build()
				.launchUrl(this, uri)
		}.onFailure {
			runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
		}
	}
}

@Composable
private fun SponsorHubScreen(
	status: io.github.yomitsuapp.yomitsu.core.sponsors.SponsorStatus,
	onOpenSponsorCustomTab: () -> Unit,
	onOpenWebsiteSponsor: () -> Unit,
	onOpenUrl: (String) -> Unit,
	onVerify: suspend (String) -> SponsorVerifyResult,
	onClearSponsor: () -> Unit,
	onOpenFeatureRequest: () -> Unit,
	onBack: () -> Unit,
) {
	val scope = rememberCoroutineScope()
	var usernameDraft by remember { mutableStateOf(status.githubUsername) }
	var checking by remember { mutableStateOf(false) }
	var verifyMessage by remember { mutableStateOf<String?>(null) }

	val bg = Color(0xFF07060E)
	val card = Color(0xFF120F21)
	val cardAlt = Color(0xFF1B1531)
	val purple = Color(0xFF8B5CF6)
	val violet = Color(0xFFC084FC)
	val pink = Color(0xFFF472B6)
	val gold = Color(0xFFF5C542)
	val green = Color(0xFF34D399)

	Surface(modifier = Modifier.fillMaxSize().systemBarsPadding(), color = bg) {
		LazyColumn(
			contentPadding = PaddingValues(16.dp),
			verticalArrangement = Arrangement.spacedBy(14.dp),
		) {
			item {
				Row(verticalAlignment = Alignment.CenterVertically) {
					Box(
						modifier = Modifier
							.size(38.dp)
							.clip(CircleShape)
							.background(card)
							.clickable(onClick = onBack),
						contentAlignment = Alignment.Center,
					) {
						Text("←", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
					}
					Spacer(Modifier.width(12.dp))
					Column {
						Text("Support & Sponsor YoMiTsu", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
						Text("v${BuildConfig.VERSION_NAME} • Optional • Zero ads or paywalls", color = Color(0xFFA79BC2), fontSize = 11.5.sp)
					}
				}
			}

			// Hero Sponsor Card
			item {
				Column(
					modifier = Modifier
						.fillMaxWidth()
						.clip(RoundedCornerShape(24.dp))
						.background(Brush.linearGradient(listOf(cardAlt, Color(0xFF281447), card)))
						.border(1.4.dp, pink.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
						.padding(18.dp),
					verticalArrangement = Arrangement.spacedBy(10.dp),
				) {
					Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						Text("♡", color = pink, fontSize = 24.sp, fontWeight = FontWeight.Bold)
						Text("GITHUB SPONSORS • ONESHADOWAK", color = pink, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
					}
					Text(
						text = "Keep YoMiTsu fast, open-source & parser-maintained.",
						color = Color.White,
						fontSize = 17.sp,
						fontWeight = FontWeight.ExtraBold,
					)
					Text(
						text = "All reading, watching, tracking, and reporting features stay free forever. Sponsorship supports active server/parser repairs, upcoming Kotlin Multiplatform builds (Windows, Linux, macOS, iOS), and new 3D cyber-cat artwork.",
						color = Color(0xFFE0D8F0),
						fontSize = 12.5.sp,
						lineHeight = 18.sp,
					)
					Button(
						onClick = onOpenSponsorCustomTab,
						colors = ButtonDefaults.buttonColors(containerColor = pink, contentColor = Color(0xFF14081A)),
						shape = RoundedCornerShape(14.dp),
						modifier = Modifier.fillMaxWidth().height(48.dp),
					) {
						Text("Sponsor on GitHub (Secure Tab)", fontWeight = FontWeight.ExtraBold)
					}
					OutlinedButton(
						onClick = onOpenWebsiteSponsor,
						shape = RoundedCornerShape(14.dp),
						modifier = Modifier.fillMaxWidth(),
					) {
						Text("View Tiers & Sponsor Wall on Website →", color = violet, fontWeight = FontWeight.SemiBold)
					}
				}
			}

			// 100% Safe & Direct Payouts Card
			item {
				Column(
					modifier = Modifier
						.fillMaxWidth()
						.clip(RoundedCornerShape(20.dp))
						.background(card)
						.border(1.dp, green.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
						.padding(16.dp),
					verticalArrangement = Arrangement.spacedBy(6.dp),
				) {
					Text("100% Safe & Direct Payouts", color = green, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
					Text(
						text = "• All payments are processed exclusively by GitHub Sponsors (Stripe Express) inside Chrome Custom Tabs.\n• Official GitHub receipts & cancel anytime.\n• Zero card, bank, or payment credentials are ever stored or handled inside YoMiTsu.",
						color = Color(0xFFE2DCF2),
						fontSize = 12.sp,
						lineHeight = 18.sp,
					)
				}
			}

			// Verify Sponsor Perks Card
			item {
				Column(
					modifier = Modifier
						.fillMaxWidth()
						.clip(RoundedCornerShape(20.dp))
						.background(card)
						.border(1.dp, (if (status.isVerified) gold else purple).copy(alpha = 0.5f), RoundedCornerShape(20.dp))
						.padding(16.dp),
					verticalArrangement = Arrangement.spacedBy(10.dp),
				) {
					Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						Text(
							text = if (status.isVerified) "✓ Verified Sponsor" else "Unlock Sponsor Perks",
							color = if (status.isVerified) gold else Color.White,
							fontSize = 15.sp,
							fontWeight = FontWeight.ExtraBold,
						)
						if (status.isVerified) {
							Box(
								modifier = Modifier.clip(CircleShape).background(gold.copy(alpha = 0.2f)).padding(horizontal = 8.dp, vertical = 2.dp),
							) {
								Text(status.tierLabel.ifBlank { "SUPPORTER" }, color = gold, fontSize = 9.5.sp, fontWeight = FontWeight.ExtraBold)
							}
						}
					}
					Text(
						text = "No token needed for public sponsors — checks YoMitsuApp/.github/sponsors.json automatically. Unlocks Verified Sponsor Badge, priority feature/source requests, and Sponsor-Exclusive 3D Cyber-Cat splash outfits.",
						color = Color(0xFFC4B9D6),
						fontSize = 12.sp,
					)
					OutlinedTextField(
						value = usernameDraft,
						onValueChange = { usernameDraft = it },
						singleLine = true,
						placeholder = { Text("Your GitHub username (e.g. OneShadowAK)", color = Color(0xFF8C84A2), fontSize = 12.sp) },
						colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = violet, unfocusedBorderColor = Color.White.copy(alpha = 0.2f), focusedTextColor = Color.White, unfocusedTextColor = Color.White),
						modifier = Modifier.fillMaxWidth(),
					)
					verifyMessage?.let { msg ->
						Text(msg, color = gold, fontSize = 11.5.sp)
					}
					Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
						Button(
							enabled = !checking && usernameDraft.isNotBlank(),
							onClick = {
								checking = true
								verifyMessage = null
								scope.launch {
									val res = onVerify(usernameDraft)
									checking = false
									verifyMessage = when (res) {
										is SponsorVerifyResult.Verified -> "Unlocked! Verified @${res.username} (${res.tierLabel})."
										is SponsorVerifyResult.NotFound -> res.message
										is SponsorVerifyResult.NeedsToken -> res.message
									}
								}
							},
							colors = ButtonDefaults.buttonColors(containerColor = purple),
							modifier = Modifier.weight(1f),
						) {
							if (checking) CircularProgressIndicator(modifier = Modifier.size(16.dp), color = Color.White, strokeWidth = 2.dp)
							else Text("Verify by GitHub Username", fontWeight = FontWeight.Bold)
						}
						if (status.isVerified) {
							OutlinedButton(onClick = onClearSponsor) {
								Text("Clear", color = Color(0xFFFF8A80))
							}
						}
					}
				}
			}

			// Direct Feature & Source Request Card
			item {
				Column(
					modifier = Modifier
						.fillMaxWidth()
						.clip(RoundedCornerShape(20.dp))
						.background(card)
						.border(1.dp, violet.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
						.padding(16.dp),
					verticalArrangement = Arrangement.spacedBy(8.dp),
				) {
					Text("Direct Feature & Source Requests", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
					Text(
						text = "Request new sources, parser repairs, or features directly inside YoMiTsu — routed to GitHub + Telegram #sponsor-requests with automatic sponsor-priority tagging for verified sponsors.",
						color = Color(0xFFC4B9D6),
						fontSize = 12.sp,
					)
					Button(
						onClick = onOpenFeatureRequest,
						colors = ButtonDefaults.buttonColors(containerColor = violet, contentColor = Color(0xFF120822)),
						shape = RoundedCornerShape(14.dp),
						modifier = Modifier.fillMaxWidth().height(46.dp),
					) {
						Text("Open Feature / Source Request", fontWeight = FontWeight.ExtraBold)
					}
				}
			}

			// Telegram Community Directory Card
			item {
				Column(
					modifier = Modifier
						.fillMaxWidth()
						.clip(RoundedCornerShape(20.dp))
						.background(card)
						.border(1.dp, Color(0xFF2AABEE).copy(alpha = 0.45f), RoundedCornerShape(20.dp))
						.padding(16.dp),
					verticalArrangement = Arrangement.spacedBy(6.dp),
				) {
					Text("Telegram Community Directory", color = Color(0xFF2AABEE), fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold)
					val topics = listOf(
						"#welcome" to "Permanent welcome cards (${BuildConfig.TELEGRAM_THREAD_WELCOME})",
						"#rules" to "Community rules & directory",
						"#announcements" to "Automated APK release cards (${BuildConfig.TELEGRAM_THREAD_RELEASES})",
						"#live-installs" to "Anonymous live install milestones (${BuildConfig.TELEGRAM_THREAD_INSTALLS})",
						"#sponsor-requests" to "Priority feature & source requests (${BuildConfig.TELEGRAM_THREAD_SPONSORS})",
						"#broken-sources" to "Broken source & parser alerts (${BuildConfig.TELEGRAM_THREAD_SOURCES})",
					)
					topics.forEach { (name, desc) ->
						Text("• $name — $desc", color = Color(0xFFE0D9F2), fontSize = 12.sp)
					}
					Spacer(Modifier.height(4.dp))
					OutlinedButton(
						onClick = { onOpenUrl("https://t.me/+ZmskPRQo9RFmMTI1") },
						shape = RoundedCornerShape(12.dp),
						modifier = Modifier.fillMaxWidth(),
					) {
						Text("Join YoMiTsu Telegram Community →", color = Color(0xFF2AABEE), fontWeight = FontWeight.Bold)
					}
				}
			}
		}
	}
}
