package io.github.yomitsuapp.yomitsu.settings.about.changelog

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import dagger.hilt.android.AndroidEntryPoint
import io.github.yomitsuapp.yomitsu.BuildConfig
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.github.ReleaseNotesEntry

private val ClBg = Color(0xFF07060E)
private val ClCard = Color(0xFF120F21)
private val ClCardAlt = Color(0xFF1B1531)
private val ClPurple = Color(0xFF8B5CF6)
private val ClViolet = Color(0xFFC084FC)
private val ClGreen = Color(0xFF34D399)
private val ClMuted = Color(0xFFA79BC2)

@AndroidEntryPoint
class ChangelogFragment : Fragment() {

	private val viewModel by viewModels<ChangelogViewModel>()

	override fun onCreateView(
		inflater: LayoutInflater,
		container: ViewGroup?,
		savedInstanceState: Bundle?,
	): View = ComposeView(requireContext()).apply {
		setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
		setContent {
			MaterialTheme {
				val releases by viewModel.releases.collectAsState()
				val isRefreshing by viewModel.isRefreshing.collectAsState()
				DetailedChangelogScreen(
					releases = releases,
					isRefreshing = isRefreshing,
					onRefresh = { viewModel.refresh() },
				)
			}
		}
	}

	override fun onResume() {
		super.onResume()
		activity?.setTitle(R.string.changelog)
	}
}

@Composable
private fun DetailedChangelogScreen(
	releases: List<ReleaseNotesEntry>,
	isRefreshing: Boolean,
	onRefresh: () -> Unit,
) {
	val context = LocalContext.current
	val openUrl: (String) -> Unit = { url ->
		runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
	}

	Surface(modifier = Modifier.fillMaxSize(), color = ClBg) {
		LazyColumn(
			contentPadding = PaddingValues(16.dp),
			verticalArrangement = Arrangement.spacedBy(14.dp),
		) {
			item {
				Row(
					modifier = Modifier
						.fillMaxWidth()
						.clip(RoundedCornerShape(24.dp))
						.background(Brush.linearGradient(listOf(ClCardAlt, ClCard, Color(0xFF231345))))
						.border(1.2.dp, ClPurple.copy(alpha = 0.55f), RoundedCornerShape(24.dp))
						.padding(16.dp),
					verticalAlignment = Alignment.CenterVertically,
				) {
					Image(
						painter = painterResource(R.drawable.yomitsu_neko_brand),
						contentDescription = "YoMiTsu",
						contentScale = ContentScale.Crop,
						modifier = Modifier
							.size(58.dp)
							.clip(RoundedCornerShape(16.dp)),
					)
					Spacer(Modifier.width(12.dp))
					Column(modifier = Modifier.weight(1f)) {
						Text(
							text = "RELEASE HISTORY • v${BuildConfig.VERSION_NAME}",
							color = ClViolet,
							fontSize = 10.sp,
							fontWeight = FontWeight.ExtraBold,
							letterSpacing = 1.sp,
						)
						Text("Detailed Changelog", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
						Text(
							text = if (isRefreshing) "Syncing GitHub Releases…" else "${releases.size} releases • Merged live + offline notes",
							color = ClMuted,
							fontSize = 11.sp,
						)
					}
					if (isRefreshing) {
						CircularProgressIndicator(modifier = Modifier.size(20.dp), color = ClViolet, strokeWidth = 2.dp)
					} else {
						Text(
							text = "Refresh",
							color = ClViolet,
							fontSize = 11.5.sp,
							fontWeight = FontWeight.Bold,
							modifier = Modifier
								.clip(CircleShape)
								.background(ClPurple.copy(alpha = 0.2f))
								.clickable(onClick = onRefresh)
								.padding(horizontal = 10.dp, vertical = 6.dp),
						)
					}
				}
			}

			items(releases, key = { it.version }) { release ->
				GlassReleaseCard(release = release, onOpenUrl = openUrl)
			}

			item {
				OutlinedButton(
					onClick = { openUrl("https://github.com/YoMitsuApp/YoMiTsu/releases") },
					shape = RoundedCornerShape(14.dp),
					colors = ButtonDefaults.outlinedButtonColors(contentColor = ClViolet),
					modifier = Modifier.fillMaxWidth().height(46.dp),
				) {
					Text("View All Releases on GitHub", fontWeight = FontWeight.Bold)
				}
				Spacer(Modifier.height(16.dp))
			}
		}
	}
}

@Composable
private fun GlassReleaseCard(
	release: ReleaseNotesEntry,
	onOpenUrl: (String) -> Unit,
) {
	val isCurrent = release.version.removePrefix("v") == BuildConfig.VERSION_NAME
	Column(
		modifier = Modifier
			.fillMaxWidth()
			.clip(RoundedCornerShape(22.dp))
			.background(
				Brush.verticalGradient(
					listOf(if (isCurrent) ClCardAlt else ClCard, Color(0xFF0E0B1A)),
				),
			)
			.border(
				width = if (isCurrent) 1.4.dp else 1.dp,
				color = if (isCurrent) ClViolet.copy(alpha = 0.72f) else ClPurple.copy(alpha = 0.28f),
				shape = RoundedCornerShape(22.dp),
			)
			.padding(16.dp),
		verticalArrangement = Arrangement.spacedBy(10.dp),
	) {
		Row(verticalAlignment = Alignment.CenterVertically) {
			Image(
				painter = painterResource(release.iconRes),
				contentDescription = release.codename,
				contentScale = ContentScale.Crop,
				modifier = Modifier
					.size(44.dp)
					.clip(RoundedCornerShape(12.dp))
					.border(1.dp, ClPurple.copy(alpha = 0.55f), RoundedCornerShape(12.dp)),
			)
			Spacer(Modifier.width(12.dp))
			Column(modifier = Modifier.weight(1f)) {
				Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
					Box(
						modifier = Modifier
							.clip(RoundedCornerShape(8.dp))
							.background(if (isCurrent) ClPurple else ClPurple.copy(alpha = 0.25f))
							.padding(horizontal = 8.dp, vertical = 2.dp),
					) {
						Text(
							text = release.version,
							color = Color.White,
							fontSize = 11.5.sp,
							fontWeight = FontWeight.ExtraBold,
						)
					}
					if (release.isFromGitHub) {
						Box(
							modifier = Modifier
								.clip(RoundedCornerShape(6.dp))
								.background(ClGreen.copy(alpha = 0.18f))
								.border(1.dp, ClGreen.copy(alpha = 0.6f), RoundedCornerShape(6.dp))
								.padding(horizontal = 6.dp, vertical = 1.dp),
						) {
							Text("LIVE", color = ClGreen, fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold)
						}
					}
				}
				Spacer(Modifier.height(3.dp))
				Text(release.codename, color = Color.White, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
				if (release.publishedDate.isNotBlank()) {
					Text(release.publishedDate, color = ClMuted, fontSize = 11.sp)
				}
			}
		}

		release.sections.forEach { section ->
			val secColor = Color(section.kind.colorHex)
			Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
				Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
					Box(
						modifier = Modifier
							.clip(RoundedCornerShape(6.dp))
							.background(secColor.copy(alpha = 0.22f))
							.border(1.dp, secColor.copy(alpha = 0.68f), RoundedCornerShape(6.dp))
							.padding(horizontal = 6.dp, vertical = 2.dp),
					) {
						Text(section.kind.badgeLabel, color = Color.White, fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold)
					}
					Text(section.title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
				}
				section.items.forEach { bullet ->
					Row(
						verticalAlignment = Alignment.Top,
						horizontalArrangement = Arrangement.spacedBy(8.dp),
						modifier = Modifier.padding(start = 2.dp),
					) {
						Box(
							modifier = Modifier
								.padding(top = 6.dp)
								.size(5.dp)
								.clip(CircleShape)
								.background(secColor),
						)
						Text(
							text = bullet,
							color = Color(0xFFE9E3F5),
							fontSize = 12.sp,
							lineHeight = 17.sp,
							modifier = Modifier.weight(1f),
						)
					}
				}
			}
		}

		Box(
			modifier = Modifier
				.align(Alignment.End)
				.clip(RoundedCornerShape(10.dp))
				.background(Color(0xFF1F1936))
				.border(1.dp, ClPurple.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
				.clickable { onOpenUrl(release.htmlUrl) }
				.padding(horizontal = 12.dp, vertical = 6.dp),
		) {
			Text("View on GitHub →", color = ClViolet, fontSize = 11.sp, fontWeight = FontWeight.Bold)
		}
	}
}
