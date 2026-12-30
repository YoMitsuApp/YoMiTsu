package io.github.yomitsuapp.yomitsu.onenovel.ui

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import io.github.yomitsuapp.yomitsu.core.db.MangaDatabase
import io.github.yomitsuapp.yomitsu.onenovel.data.FollowedAuthorEntity
import io.github.yomitsuapp.yomitsu.onenovel.work.AuthorReleaseCheckWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Management screen for followed One Novel / Qidian authors and release alert toggles.
 */
@AndroidEntryPoint
class FollowedAuthorsActivity : ComponentActivity() {

	@Inject
	lateinit var database: MangaDatabase

	@Inject
	lateinit var checkScheduler: AuthorReleaseCheckWorker.Scheduler

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		val dao = database.getFollowedAuthorsDao()
		lifecycleScope.launch(Dispatchers.IO) { dao.markAllRead() }

		setContent {
			MaterialTheme(
				colorScheme = darkColorScheme(
					primary = Color(0xFFF5C542),
					background = Color(0xFF07060E),
					surface = Color(0xFF14111F),
				),
			) {
				val authors by dao.observeAll().collectAsState(initial = emptyList())
				FollowedAuthorsScreen(
					authors = authors,
					onBack = { finish() },
					onCheckNow = {
						checkScheduler.checkNow()
						Toast.makeText(this, "Checking followed authors for new releases...", Toast.LENGTH_SHORT).show()
					},
					onToggleAlerts = { entity, enabled ->
						lifecycleScope.launch(Dispatchers.IO) {
							dao.setNotificationsEnabled(entity.id, enabled)
						}
					},
					onUnfollow = { entity ->
						lifecycleScope.launch(Dispatchers.IO) {
							dao.deleteById(entity.id)
						}
					},
				)
			}
		}
	}
}

@Composable
private fun FollowedAuthorsScreen(
	authors: List<FollowedAuthorEntity>,
	onBack: () -> Unit,
	onCheckNow: () -> Unit,
	onToggleAlerts: (FollowedAuthorEntity, Boolean) -> Unit,
	onUnfollow: (FollowedAuthorEntity) -> Unit,
) {
	Column(
		modifier = Modifier
			.fillMaxSize()
			.background(Color(0xFF07060E))
			.padding(horizontal = 16.dp, vertical = 20.dp),
	) {
		Spacer(Modifier.height(16.dp))
		Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
			IconButton(onClick = onBack) {
				Text("←", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
			}
			Column(modifier = Modifier.weight(1f)) {
				Text(
					"Followed Authors & Alerts",
					color = Color.White,
					fontSize = 18.sp,
					fontWeight = FontWeight.Bold,
				)
				Text(
					"Auto-checks Qidian & One Novel every 6 hours",
					color = Color(0xFFB7AECB),
					fontSize = 11.5.sp,
				)
			}
			Button(
				onClick = onCheckNow,
				colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFF5C542), contentColor = Color(0xFF0A0A10)),
				contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
				shape = RoundedCornerShape(12.dp),
			) {
				Text("Check Now", fontSize = 12.sp, fontWeight = FontWeight.Bold)
			}
		}
		Spacer(Modifier.height(14.dp))

		if (authors.isEmpty()) {
			Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
				Surface(
					shape = RoundedCornerShape(18.dp),
					color = Color(0xFF161324),
					border = BorderStroke(1.dp, Color(0xFF2D2744)),
				) {
					Column(
						modifier = Modifier.padding(24.dp),
						horizontalAlignment = Alignment.CenterHorizontally,
						verticalArrangement = Arrangement.spacedBy(8.dp),
					) {
						Text("No followed authors yet", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
						Text(
							"Open any Qidian or One Novel book and tap \"Follow Author • Alerts\" to get notified when new chapters or books drop.",
							color = Color(0xFFA89FC0),
							fontSize = 12.5.sp,
						)
					}
				}
			}
		} else {
			LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
				items(authors, key = { it.id }) { entity ->
					Surface(
						shape = RoundedCornerShape(16.dp),
						color = Color(0xFF161324),
						border = BorderStroke(
							1.dp,
							if (entity.hasUnreadUpdate) Color(0xFFF5C542) else Color(0xFF2D2744),
						),
						modifier = Modifier.fillMaxWidth(),
					) {
						Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
							Row(verticalAlignment = Alignment.CenterVertically) {
								Column(modifier = Modifier.weight(1f)) {
									Row(verticalAlignment = Alignment.CenterVertically) {
										Text(
											entity.authorName,
											color = Color.White,
											fontSize = 14.5.sp,
											fontWeight = FontWeight.Bold,
											maxLines = 1,
											overflow = TextOverflow.Ellipsis,
										)
										if (entity.hasUnreadUpdate) {
											Spacer(Modifier.width(6.dp))
											Box(
												modifier = Modifier
													.clip(RoundedCornerShape(999.dp))
													.background(Color(0xFFF5C542))
													.padding(horizontal = 6.dp, vertical = 2.dp),
											) {
												Text("NEW", color = Color(0xFF0A0A10), fontSize = 9.sp, fontWeight = FontWeight.Black)
											}
										}
									}
									Text(entity.sourceName, color = Color(0xFFF5C542), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
								}
								Switch(
									checked = entity.notificationsEnabled,
									onCheckedChange = { onToggleAlerts(entity, it) },
									colors = SwitchDefaults.colors(checkedThumbColor = Color(0xFF0A0A10), checkedTrackColor = Color(0xFFF5C542)),
								)
							}
							if (entity.latestBookTitle.isNotBlank()) {
								Text(
									"Latest: ${entity.latestBookTitle}" +
										if (entity.latestChapterTitle.isNotBlank()) " • ${entity.latestChapterTitle}" else "",
									color = Color(0xFFD0C9DF),
									fontSize = 12.sp,
									maxLines = 2,
									overflow = TextOverflow.Ellipsis,
								)
							}
							Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
								OutlinedButton(
									onClick = { onUnfollow(entity) },
									contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
									shape = RoundedCornerShape(10.dp),
								) {
									Text("Unfollow", color = Color(0xFFFF6B81), fontSize = 11.5.sp)
								}
							}
						}
					}
				}
			}
		}
	}
}
