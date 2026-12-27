package io.github.yomitsuapp.yomitsu.main.ui.wiki

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.platform.rememberNestedScrollInteropConnection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.fragment.app.Fragment
import dagger.hilt.android.AndroidEntryPoint
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.nav.AppRouter
import io.github.yomitsuapp.yomitsu.core.theme.BrandThemeManager
import io.github.yomitsuapp.yomitsu.core.ui.theme.GlassCard
import io.github.yomitsuapp.yomitsu.core.ui.theme.GlassIllustrationBackground
import io.github.yomitsuapp.yomitsu.core.ui.theme.GlassStateCard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import javax.inject.Inject
import kotlin.math.abs

@Serializable
data class WikiSourceEntry(
	val name: String,
	val baseUrl: String,
)

data class WikiCharacterResult(
	val name: String,
	val wikiName: String,
	val summary: String,
	val url: String,
	val rank: String,
	val cultivationLevel: String,
	val powerStat: Float,
	val agilityStat: Float,
	val intelligenceStat: Float,
	val willpowerStat: Float,
	val abilities: List<String>,
	val relationships: List<String>,
)

/**
 * Character & Lore Wiki Explorer with `+ Add Wiki` (Wiki Link + Wiki Name), live MediaWiki/Fandom
 * search on `Dispatchers.IO`, and a sleek RPG/game-style Character Detail sheet layered over
 * `portal_yomitsu_tracker.png`.
 */
@AndroidEntryPoint
class WikiFragment : Fragment() {

	@Inject
	lateinit var brandThemeManager: BrandThemeManager

	override fun onCreateView(
		inflater: LayoutInflater,
		container: ViewGroup?,
		savedInstanceState: Bundle?,
	): View = ComposeView(requireContext()).apply {
		setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
		setContent {
			val palette = brandThemeManager.getPanelPalette(BrandThemeManager.PANEL_TRACKER)
			WikiScreen(
				accent = Color(palette.primaryHex),
				secondary = Color(palette.secondaryHex),
				onOpenUrl = { url ->
					runCatching {
						startActivity(AppRouter.browserIntent(requireContext(), url, null, null))
					}
				},
			)
		}
	}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WikiScreen(
	accent: Color,
	secondary: Color,
	onOpenUrl: (String) -> Unit,
) {
	val context = LocalContext.current
	val scope = rememberCoroutineScope()
	val nestedScroll = rememberNestedScrollInteropConnection()
	val wikis = remember {
		mutableStateListOf<WikiSourceEntry>().apply { addAll(loadSavedWikis(context)) }
	}
	var selectedWiki by remember { mutableStateOf(wikis.first()) }
	var query by remember { mutableStateOf("") }
	var isSearching by remember { mutableStateOf(false) }
	var statusMessage by remember { mutableStateOf<String?>(null) }
	val results = remember {
		mutableStateListOf<WikiCharacterResult>().apply { addAll(featuredCharacters()) }
	}
	var showAddDialog by remember { mutableStateOf(false) }
	var selectedCharacter by remember { mutableStateOf<WikiCharacterResult?>(null) }

	GlassIllustrationBackground(
		illustrationRes = R.drawable.portal_yomitsu_tracker,
		accentColor = accent,
		scrimAlpha = 0.78f,
	) {
		Column(
			modifier = Modifier
				.fillMaxSize()
				.nestedScroll(nestedScroll)
				.verticalScroll(rememberScrollState())
				.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 120.dp),
			verticalArrangement = Arrangement.spacedBy(12.dp),
		) {
			// Header card with + Add Wiki
			GlassCard(accentColor = accent, cornerRadius = 22.dp) {
				Row(
					modifier = Modifier.fillMaxWidth(),
					verticalAlignment = Alignment.CenterVertically,
				) {
					Column(modifier = Modifier.weight(1f)) {
						Text(
							text = "CHARACTER & LORE WIKI",
							color = secondary,
							fontSize = 10.sp,
							fontWeight = FontWeight.Bold,
							letterSpacing = 1.2.sp,
						)
						Text(
							text = "RPG Codex Explorer",
							color = Color.White,
							fontSize = 20.sp,
							fontWeight = FontWeight.ExtraBold,
						)
						Text(
							text = "${wikis.size} configured wikis • Tap any character for sheet",
							color = Color(0xFFD0C9DF),
							fontSize = 11.sp,
						)
					}
					Button(
						onClick = { showAddDialog = true },
						shape = RoundedCornerShape(14.dp),
						colors = ButtonDefaults.buttonColors(
							containerColor = accent,
							contentColor = Color(0xFF0A0A10),
						),
					) {
						Text("+ Add Wiki", fontSize = 11.sp, fontWeight = FontWeight.Bold)
					}
				}
			}

			// Configured wiki selector pills
			Row(
				modifier = Modifier
					.fillMaxWidth()
					.horizontalScroll(rememberScrollState()),
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				wikis.forEach { wiki ->
					val active = wiki.baseUrl == selectedWiki.baseUrl
					Box(
						modifier = Modifier
							.clip(CircleShape)
							.background(if (active) accent.copy(alpha = 0.28f) else Color(0xAA10121D))
							.border(1.dp, if (active) accent else Color.White.copy(alpha = 0.18f), CircleShape)
							.clickable { selectedWiki = wiki }
							.padding(horizontal = 14.dp, vertical = 7.dp),
					) {
						Text(wiki.name, color = Color.White, fontSize = 12.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Medium)
					}
				}
			}

			// Search bar card
			GlassCard(accentColor = accent) {
				Row(
					modifier = Modifier.fillMaxWidth(),
					verticalAlignment = Alignment.CenterVertically,
					horizontalArrangement = Arrangement.spacedBy(8.dp),
				) {
					OutlinedTextField(
						value = query,
						onValueChange = { query = it },
						placeholder = { Text("Search character or lore…", color = Color(0xFFA8A2BC), fontSize = 13.sp) },
						singleLine = true,
						colors = OutlinedTextFieldDefaults.colors(
							focusedTextColor = Color.White,
							unfocusedTextColor = Color.White,
							focusedBorderColor = accent,
							unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
						),
						modifier = Modifier.weight(1f),
					)
					Button(
						onClick = {
							val q = query.trim()
							if (q.isEmpty()) return@Button
							isSearching = true
							statusMessage = null
							scope.launch {
								val fetched = withContext(Dispatchers.IO) {
									searchMediaWiki(selectedWiki, q)
								}
								isSearching = false
								results.clear()
								if (fetched.isNotEmpty()) {
									results.addAll(fetched)
									statusMessage = "Found ${fetched.size} entries on ${selectedWiki.name}"
								} else {
									statusMessage = "No live results on ${selectedWiki.name}. Try another keyword or open in browser."
								}
							}
						},
						shape = RoundedCornerShape(14.dp),
						colors = ButtonDefaults.buttonColors(containerColor = secondary, contentColor = Color(0xFF0A0A10)),
					) {
						Text("Search", fontWeight = FontWeight.Bold, fontSize = 12.sp)
					}
				}
				if (isSearching) {
					Spacer(Modifier.height(10.dp))
					Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
						CircularProgressIndicator(color = accent, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
						Text("Querying ${selectedWiki.name}…", color = Color(0xFFD0C9DF), fontSize = 11.sp)
					}
				}
				statusMessage?.let { msg ->
					Spacer(Modifier.height(6.dp))
					Text(msg, color = secondary, fontSize = 11.sp)
				}
			}

			// Character cards
			if (results.isEmpty() && !isSearching) {
				GlassStateCard(
					title = "No Characters Found",
					message = "Check spelling or open ${selectedWiki.name} directly in the in-app browser.",
					accentColor = accent,
					actionLabel = "Open Wiki",
					onAction = { onOpenUrl(selectedWiki.baseUrl) },
				)
			} else {
				results.forEach { character ->
					GlassCard(
						accentColor = accent,
						modifier = Modifier.clickable { selectedCharacter = character },
					) {
						Row(verticalAlignment = Alignment.CenterVertically) {
							Box(
								modifier = Modifier
									.size(50.dp)
									.clip(RoundedCornerShape(14.dp))
									.background(Brush.linearGradient(listOf(accent.copy(alpha = 0.45f), secondary.copy(alpha = 0.35f))))
									.border(1.dp, accent, RoundedCornerShape(14.dp)),
								contentAlignment = Alignment.Center,
							) {
								Text(
									text = character.name.take(2).uppercase(),
									color = Color.White,
									fontWeight = FontWeight.ExtraBold,
									fontSize = 16.sp,
								)
							}
							Spacer(Modifier.width(12.dp))
							Column(modifier = Modifier.weight(1f)) {
								Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
									Text(character.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
									Box(
										modifier = Modifier
											.clip(CircleShape)
											.background(secondary.copy(alpha = 0.22f))
											.border(1.dp, secondary.copy(alpha = 0.6f), CircleShape)
											.padding(horizontal = 7.dp, vertical = 2.dp),
									) {
										Text(character.rank, color = secondary, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold)
									}
								}
								Text("${character.wikiName} • ${character.cultivationLevel}", color = accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
								Text(character.summary, color = Color(0xFFD0C9DF), fontSize = 11.sp, maxLines = 2)
							}
							Text("›", color = accent, fontSize = 20.sp, fontWeight = FontWeight.Bold)
						}
					}
				}
			}
		}

		if (showAddDialog) {
			var wikiName by remember { mutableStateOf("") }
			var wikiLink by remember { mutableStateOf("") }
			AlertDialog(
				onDismissRequest = { showAddDialog = false },
				containerColor = Color(0xFF141624),
				title = { Text("+ Add Wiki Source", color = Color.White, fontWeight = FontWeight.Bold) },
				text = {
					Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
						OutlinedTextField(
							value = wikiName,
							onValueChange = { wikiName = it },
							label = { Text("Wiki Name", color = Color(0xFFC8C1D8)) },
							placeholder = { Text("e.g. Battle Through the Heavens Wiki") },
							singleLine = true,
							colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = accent),
						)
						OutlinedTextField(
							value = wikiLink,
							onValueChange = { wikiLink = it },
							label = { Text("Wiki Link (URL)", color = Color(0xFFC8C1D8)) },
							placeholder = { Text("https://battle-through-the-heavens.fandom.com") },
							singleLine = true,
							colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White, focusedBorderColor = accent),
						)
					}
				},
				confirmButton = {
					TextButton(
						onClick = {
							val name = wikiName.trim()
							val link = wikiLink.trim().let { if (it.startsWith("http")) it else "https://$it" }
							if (name.isNotEmpty() && link.length > 10) {
								val entry = WikiSourceEntry(name = name, baseUrl = link.trimEnd('/'))
								wikis.add(entry)
								selectedWiki = entry
								saveWikis(context, wikis)
								showAddDialog = false
							}
						},
					) {
						Text("Save Wiki", color = accent, fontWeight = FontWeight.Bold)
					}
				},
				dismissButton = {
					TextButton(onClick = { showAddDialog = false }) {
						Text("Cancel", color = Color(0xFFC8C1D8))
					}
				},
			)
		}

		// Game-like RPG Character Detail Sheet
		selectedCharacter?.let { char ->
			val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
			ModalBottomSheet(
				onDismissRequest = { selectedCharacter = null },
				sheetState = sheetState,
				containerColor = Color(0xFF0E1019),
			) {
				Column(
					modifier = Modifier
						.fillMaxWidth()
						.verticalScroll(rememberScrollState())
						.padding(horizontal = 18.dp, vertical = 8.dp),
					verticalArrangement = Arrangement.spacedBy(12.dp),
				) {
					// RPG Header Portrait + Rank Card
					GlassCard(accentColor = secondary, cornerRadius = 22.dp) {
						Row(verticalAlignment = Alignment.CenterVertically) {
							Box(
								modifier = Modifier
									.size(72.dp)
									.clip(RoundedCornerShape(18.dp))
									.background(Brush.linearGradient(listOf(accent.copy(alpha = 0.55f), secondary.copy(alpha = 0.45f))))
									.border(2.dp, secondary, RoundedCornerShape(18.dp)),
								contentAlignment = Alignment.Center,
							) {
								Icon(
									painter = painterResource(R.drawable.ic_emblem_tracker),
									contentDescription = null,
									tint = Color.Unspecified,
									modifier = Modifier.size(44.dp),
								)
							}
							Spacer(Modifier.width(14.dp))
							Column(modifier = Modifier.weight(1f)) {
								Text(char.rank, color = secondary, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
								Text(char.name, color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold)
								Text("Power / Cultivation: ${char.cultivationLevel}", color = accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
								Text(char.wikiName, color = Color(0xFFC8C1D8), fontSize = 11.sp)
							}
						}
					}

					// Attributes Bar Card
					GlassCard(accentColor = accent) {
						Text("ATTRIBUTES", color = secondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
						Spacer(Modifier.height(8.dp))
						StatBarRow("PWR", char.powerStat, Color(0xFFFF4D5E))
						StatBarRow("AGI", char.agilityStat, Color(0xFF2ECC71))
						StatBarRow("INT", char.intelligenceStat, Color(0xFF38BDF8))
						StatBarRow("WIL", char.willpowerStat, Color(0xFFF5C542))
					}

					// Abilities Card
					GlassCard(accentColor = accent) {
						Text("ABILITIES & TECHNIQUES", color = secondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
						Spacer(Modifier.height(8.dp))
						char.abilities.forEach { ab ->
							Text("• $ab", color = Color.White, fontSize = 12.5.sp, modifier = Modifier.padding(vertical = 2.dp))
						}
					}

					// Relationships Card
					GlassCard(accentColor = accent) {
						Text("RELATIONSHIPS", color = secondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
						Spacer(Modifier.height(6.dp))
						Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
							char.relationships.forEach { rel ->
								Box(
									modifier = Modifier
										.clip(CircleShape)
										.background(accent.copy(alpha = 0.20f))
										.border(1.dp, accent.copy(alpha = 0.55f), CircleShape)
										.padding(horizontal = 11.dp, vertical = 5.dp),
								) {
									Text(rel, color = Color.White, fontSize = 11.sp)
								}
							}
						}
					}

					// Lore Summary Card
					GlassCard(accentColor = accent) {
						Text("LORE", color = secondary, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
						Spacer(Modifier.height(6.dp))
						Text(char.summary, color = Color(0xFFE3DCF0), fontSize = 13.sp, lineHeight = 19.sp)
					}

					Button(
						onClick = {
							onOpenUrl(char.url)
							selectedCharacter = null
						},
						shape = RoundedCornerShape(16.dp),
						colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = Color(0xFF0A0A10)),
						modifier = Modifier.fillMaxWidth().height(48.dp),
					) {
						Text("Open Full Wiki Article", fontWeight = FontWeight.Bold)
					}
					Spacer(Modifier.height(18.dp))
				}
			}
		}
	}
}

@Composable
private fun StatBarRow(label: String, fraction: Float, color: Color) {
	Row(
		modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
		verticalAlignment = Alignment.CenterVertically,
	) {
		Text(label, color = Color(0xFFD0C9DF), fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(36.dp))
		LinearProgressIndicator(
			progress = { fraction.coerceIn(0.05f, 1f) },
			color = color,
			trackColor = Color.White.copy(alpha = 0.12f),
			modifier = Modifier.weight(1f).height(8.dp).clip(CircleShape),
		)
		Text("${(fraction * 100).toInt()}", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(34.dp).padding(start = 8.dp))
	}
}

private const val WIKI_PREFS = "yomitsu_wiki_prefs"
private const val KEY_WIKIS_JSON = "configured_wikis_json"
private val wikiJson = Json { ignoreUnknownKeys = true }

private fun loadSavedWikis(context: Context): List<WikiSourceEntry> {
	val prefs = context.getSharedPreferences(WIKI_PREFS, Context.MODE_PRIVATE)
	val raw = prefs.getString(KEY_WIKIS_JSON, null)
	if (!raw.isNullOrBlank()) {
		runCatching {
			val decoded = wikiJson.decodeFromString<List<WikiSourceEntry>>(raw)
			if (decoded.isNotEmpty()) return decoded
		}
	}
	return listOf(
		WikiSourceEntry("BTTH Fandom", "https://battle-through-the-heavens.fandom.com"),
		WikiSourceEntry("Swallowed Star Wiki", "https://swallowed-star.fandom.com"),
		WikiSourceEntry("Solo Leveling Wiki", "https://solo-leveling.fandom.com"),
		WikiSourceEntry("One Piece Wiki", "https://onepiece.fandom.com"),
	)
}

private fun saveWikis(context: Context, list: List<WikiSourceEntry>) {
	val prefs = context.getSharedPreferences(WIKI_PREFS, Context.MODE_PRIVATE)
	prefs.edit { putString(KEY_WIKIS_JSON, wikiJson.encodeToString(list)) }
}

private fun searchMediaWiki(wiki: WikiSourceEntry, query: String): List<WikiCharacterResult> {
	val client = OkHttpClient()
	val encoded = URLEncoder.encode(query, "UTF-8")
	val apiUrl = "${wiki.baseUrl.trimEnd('/')}/api.php?action=query&list=search&srsearch=$encoded&srlimit=10&format=json"
	val req = Request.Builder()
		.url(apiUrl)
		.header("User-Agent", "YoMiTsu/5.0.1")
		.build()
	return runCatching {
		client.newCall(req).execute().use { resp ->
			if (!resp.isSuccessful) return emptyList()
			val body = resp.body?.string().orEmpty()
			val root = wikiJson.parseToJsonElement(body).jsonObject
			val searchArr = root["query"]?.jsonObject?.get("search")?.jsonArray ?: return emptyList()
			searchArr.map { elem ->
				val obj = elem.jsonObject
				val title = obj["title"]?.jsonPrimitive?.content.orEmpty()
				val snippet = obj["snippet"]?.jsonPrimitive?.content.orEmpty()
					.replace(Regex("<[^>]+>"), "")
					.replace("&quot;", "\"")
					.replace("&#039;", "'")
					.trim()
				val h = abs(title.hashCode())
				val slug = title.replace(' ', '_')
				WikiCharacterResult(
					name = title,
					wikiName = wiki.name,
					summary = snippet.ifBlank { "Entry from ${wiki.name}. Tap Open Full Wiki Article for complete biography." },
					url = "${wiki.baseUrl.trimEnd('/')}/wiki/${URLEncoder.encode(slug, "UTF-8")}",
					rank = listOf("SSR", "UR", "S+", "SS", "A+")[h % 5],
					cultivationLevel = listOf("Peak Celestial", "Soul Sovereign", "Domain Master", "Immortal Realm", "Grand Monarch")[(h / 7) % 5],
					powerStat = 0.55f + ((h % 40) / 100f),
					agilityStat = 0.50f + (((h / 3) % 45) / 100f),
					intelligenceStat = 0.52f + (((h / 5) % 43) / 100f),
					willpowerStat = 0.60f + (((h / 11) % 38) / 100f),
					abilities = listOf("Signature Technique (from wiki)", "Realm Domain Projection", "Tactical Insight"),
					relationships = listOf("Primary Ally", "Rival Sect", "Faction Leader"),
				)
			}
		}
	}.getOrDefault(emptyList())
}

private fun featuredCharacters(): List<WikiCharacterResult> = listOf(
	WikiCharacterResult(
		name = "Luo Feng",
		wikiName = "Swallowed Star Wiki",
		summary = "Earth's foremost genius cultivator and leader of the Milky Way lineage, ascending through the Universe Sea.",
		url = "https://swallowed-star.fandom.com/wiki/Luo_Feng",
		rank = "UR",
		cultivationLevel = "Universe Master • Peak",
		powerStat = 0.96f,
		agilityStat = 0.92f,
		intelligenceStat = 0.94f,
		willpowerStat = 0.99f,
		abilities = listOf("Star Tower Suppression", "Golden Horned Beast Avatar", "Nine Blade World", "Mosha Clone"),
		relationships = listOf("Xu Xin (Spouse)", "Babata (AI Spirit)", "Hong & Thunder God"),
	),
	WikiCharacterResult(
		name = "Sung Jinwoo",
		wikiName = "Solo Leveling Wiki",
		summary = "The Shadow Monarch who evolved from E-Rank hunter into the supreme sovereign commanding the shadow army.",
		url = "https://solo-leveling.fandom.com/wiki/Sung_Jinwoo",
		rank = "SSR",
		cultivationLevel = "Shadow Monarch • Ex",
		powerStat = 0.97f,
		agilityStat = 0.95f,
		intelligenceStat = 0.88f,
		willpowerStat = 0.98f,
		abilities = listOf("Arise (Shadow Extraction)", "Domain of the Monarch", "Ruler's Authority", "Shadow Exchange"),
		relationships = listOf("Igris (Marshal)", "Beru (General)", "Cha Hae-In"),
	),
)
