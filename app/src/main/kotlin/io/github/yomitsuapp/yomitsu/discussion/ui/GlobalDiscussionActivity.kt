package io.github.yomitsuapp.yomitsu.discussion.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import dagger.hilt.android.AndroidEntryPoint
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.auth.OAuthManager
import io.github.yomitsuapp.yomitsu.core.auth.OAuthProvider
import io.github.yomitsuapp.yomitsu.core.theme.BrandThemeManager
import io.github.yomitsuapp.yomitsu.core.ui.comments.ThreadedCommentItem
import io.github.yomitsuapp.yomitsu.core.ui.comments.ThreadedCommentsSection
import io.github.yomitsuapp.yomitsu.core.ui.theme.GlassCard
import io.github.yomitsuapp.yomitsu.core.ui.theme.GlassIllustrationBackground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.UUID
import javax.inject.Inject

/**
 * Panel-isolated threaded community discussion activity backed by `YoMitsuApp/yomitsu-discussion`
 * live GitHub Issues feed + local cached replies/votes over the active panel's character illustration.
 */
@AndroidEntryPoint
class GlobalDiscussionActivity : AppCompatActivity() {

	@Inject
	lateinit var oAuthManager: OAuthManager

	@Inject
	lateinit var brandThemeManager: BrandThemeManager

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		val panelId = intent.getStringExtra(EXTRA_PANEL_ID) ?: BrandThemeManager.PANEL_MAIN
		val palette = brandThemeManager.getPanelPalette(panelId)
		val illustrationRes = brandThemeManager.getIllustrationForPanel(panelId)
		val panelTitle = BrandThemeManager.displayNameFor(panelId)

		setContent {
			MaterialTheme {
				PanelDiscussionScreen(
					panelId = panelId,
					panelTitle = panelTitle,
					illustrationRes = illustrationRes,
					accent = Color(palette.primaryHex),
					secondary = Color(palette.secondaryHex),
					oAuthManager = oAuthManager,
					onBack = { finish() },
					onSignIn = { provider ->
						val started = oAuthManager.launchSignIn(this, provider)
						if (!started) {
							Toast.makeText(
								this,
								"${provider.displayName} OAuth client ID is not configured in local.properties yet.",
								Toast.LENGTH_LONG,
							).show()
						}
					},
					onOpenExternal = { url ->
						runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
					},
				)
			}
		}
	}

	companion object {
		const val EXTRA_PANEL_ID = "extra_panel_id"

		fun newIntent(context: Context, panelId: String = BrandThemeManager.PANEL_MAIN): Intent =
			Intent(context, GlobalDiscussionActivity::class.java)
				.putExtra(EXTRA_PANEL_ID, panelId)
	}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PanelDiscussionScreen(
	panelId: String,
	panelTitle: String,
	illustrationRes: Int,
	accent: Color,
	secondary: Color,
	oAuthManager: OAuthManager,
	onBack: () -> Unit,
	onSignIn: (OAuthProvider) -> Unit,
	onOpenExternal: (String) -> Unit,
) {
	val context = LocalContext.current
	val comments = remember { mutableStateListOf<ThreadedCommentItem>() }
	var statusNote by remember { mutableStateOf("Syncing $panelTitle channel…") }
	val session = remember { oAuthManager.session.value }
	val currentAuthor = session?.displayName?.let { "$it#auth" } ?: "Reader#local"

	LaunchedEffect(panelId) {
		val local = loadLocalComments(context, panelId)
		// Immediately populate pinned guide + local cache so there is no blank "Comments • 0" flash
		comments.clear()
		comments.addAll(defaultSeedComments(panelId, panelTitle))
		comments.addAll(local)
		val remote = withContext(Dispatchers.IO) { fetchPanelGitHubFeed(panelId) }
		if (remote.isNotEmpty()) {
			comments.clear()
			comments.addAll(remote)
			comments.addAll(local)
			statusNote = "Live feed from YoMitsuApp/yomitsu-discussion • #$panelId"
		} else {
			statusNote = "Local cache active • Syncs when GitHub API is reachable"
		}
	}

	GlassIllustrationBackground(
		illustrationRes = illustrationRes,
		accentColor = accent,
		scrimAlpha = 0.80f,
	) {
		Column(modifier = Modifier.fillMaxSize()) {
			TopAppBar(
				title = {
					Column {
						Text("$panelTitle Discussion", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.ExtraBold)
						Text(statusNote, color = secondary, fontSize = 10.sp, maxLines = 1)
					}
				},
				navigationIcon = {
					IconButton(onClick = onBack) {
						Icon(painterResource(R.drawable.ic_text_back), contentDescription = "Back", tint = Color.White)
					}
				},
				colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
			)

			Column(
				modifier = Modifier
					.fillMaxSize()
					.verticalScroll(rememberScrollState())
					.padding(horizontal = 16.dp, vertical = 8.dp),
				verticalArrangement = Arrangement.spacedBy(12.dp),
			) {
				// OAuth & community links strip
				GlassCard(accentColor = accent, contentPadding = 10.dp) {
					Row(
						modifier = Modifier.fillMaxWidth(),
						horizontalArrangement = Arrangement.spacedBy(8.dp),
						verticalAlignment = Alignment.CenterVertically,
					) {
						SmallPill("GitHub", accent) { onSignIn(OAuthProvider.GITHUB) }
						SmallPill("Google", secondary) { onSignIn(OAuthProvider.GOOGLE) }
						Spacer(Modifier.weight(1f))
						SmallPill("Telegram", Color(0xFF2AABEE)) { onOpenExternal("https://t.me/+QL-ESawMITQ0M2I1") }
					}
				}

				GlassCard(accentColor = accent) {
					ThreadedCommentsSection(
						comments = comments.toList(),
						accentColor = accent,
						onSubmitComment = { body, isSpoiler, parentId ->
							val created = ThreadedCommentItem(
								id = UUID.randomUUID().toString(),
								authorTag = currentAuthor,
								body = body,
								timestamp = "Just now",
								isSpoiler = isSpoiler,
								parentId = parentId,
								avatarRes = R.drawable.ic_neko_midnight_reader,
							)
							comments.add(created)
							saveLocalComment(context, panelId, created)
						},
						onVote = { id, delta ->
							val idx = comments.indexOfFirst { it.id == id }
							if (idx >= 0) {
								val old = comments[idx]
								comments[idx] = if (delta > 0) {
									old.copy(upVotes = old.upVotes + 1)
								} else {
									old.copy(downVotes = old.downVotes + 1)
								}
							}
						},
					)
				}
				Spacer(Modifier.height(18.dp))
			}
		}
	}
}

@Composable
private fun SmallPill(label: String, color: Color, onClick: () -> Unit) {
	Text(
		text = label,
		color = Color.White,
		fontSize = 11.sp,
		fontWeight = FontWeight.Bold,
		modifier = Modifier
			.clip(RoundedCornerShape(999.dp))
			.background(color.copy(alpha = 0.22f))
			.border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(999.dp))
			.clickable(onClick = onClick)
			.padding(horizontal = 12.dp, vertical = 6.dp),
	)
}

private fun fetchPanelGitHubFeed(panelId: String): List<ThreadedCommentItem> {
	val client = OkHttpClient()
	val req = Request.Builder()
		.url("https://api.github.com/repos/YoMitsuApp/yomitsu-discussion/issues?state=open&per_page=15")
		.header("User-Agent", "YoMiTsu/5.0.1")
		.header("Accept", "application/vnd.github+json")
		.build()
	val json = Json { ignoreUnknownKeys = true }
	return runCatching {
		client.newCall(req).execute().use { resp ->
			if (!resp.isSuccessful) return emptyList()
			val body = resp.body?.string().orEmpty()
			val arr = json.parseToJsonElement(body).jsonArray
			val avatars = listOf(
				R.drawable.ic_neko_digital_neko,
				R.drawable.ic_neko_lo_fi_neko,
				R.drawable.ic_neko_scholar_neko,
			)
			arr.mapIndexedNotNull { idx, elem ->
				val obj = elem.jsonObject
				val title = obj["title"]?.jsonPrimitive?.content.orEmpty()
				val issueBody = obj["body"]?.jsonPrimitive?.content.orEmpty()
				val user = obj["user"]?.jsonObject?.get("login")?.jsonPrimitive?.content ?: "Member"
				val id = obj["id"]?.jsonPrimitive?.content ?: "gh_$idx"
				val created = obj["created_at"]?.jsonPrimitive?.content?.take(10) ?: "GitHub"
				val matchesPanel = panelId == BrandThemeManager.PANEL_MAIN ||
					title.contains(panelId, ignoreCase = true) ||
					issueBody.contains(panelId, ignoreCase = true)
				if (!matchesPanel) return@mapIndexedNotNull null
				ThreadedCommentItem(
					id = id,
					authorTag = "$user#gh",
					body = if (issueBody.isNotBlank()) "$title\n${issueBody.take(220)}" else title,
					timestamp = created,
					upVotes = obj["comments"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0,
					avatarRes = avatars[idx % avatars.size],
					fromRemote = true,
				)
			}
		}
	}.getOrDefault(emptyList())
}

private fun defaultSeedComments(panelId: String, panelTitle: String): List<ThreadedCommentItem> = listOf(
	ThreadedCommentItem(
		id = "pin_$panelId",
		authorTag = "YoMiTsu Bot#core",
		body = "Welcome to the isolated #$panelId channel inside $panelTitle. Discussions posted here stay scoped exclusively to this panel.",
		timestamp = "Pinned",
		upVotes = 12,
		avatarRes = R.drawable.ic_neko_digital_neko,
	),
	ThreadedCommentItem(
		id = "reply_$panelId",
		authorTag = "Midnight Neko#mod",
		body = "Tap Reply on any comment to start a nested thread, or toggle the eye icon to hide spoilers.",
		timestamp = "Guide",
		upVotes = 5,
		parentId = "pin_$panelId",
		avatarRes = R.drawable.ic_neko_lo_fi_neko,
	),
)

private fun loadLocalComments(context: Context, panelId: String): List<ThreadedCommentItem> {
	val prefs = context.getSharedPreferences("yomitsu_discussion_$panelId", Context.MODE_PRIVATE)
	return prefs.getStringSet("entries", emptySet()).orEmpty().mapNotNull { raw ->
		val parts = raw.split("||")
		if (parts.size < 5) null else ThreadedCommentItem(
			id = parts[0],
			authorTag = parts[1],
			body = parts[2],
			timestamp = parts[3],
			isSpoiler = parts[4] == "1",
			parentId = parts.getOrNull(5)?.takeIf { it.isNotEmpty() },
		)
	}
}

private fun saveLocalComment(context: Context, panelId: String, item: ThreadedCommentItem) {
	val prefs = context.getSharedPreferences("yomitsu_discussion_$panelId", Context.MODE_PRIVATE)
	val set = prefs.getStringSet("entries", emptySet()).orEmpty().toMutableSet()
	set.add("${item.id}||${item.authorTag}||${item.body}||${item.timestamp}||${if (item.isSpoiler) "1" else "0"}||${item.parentId.orEmpty()}")
	prefs.edit { putStringSet("entries", set) }
}
