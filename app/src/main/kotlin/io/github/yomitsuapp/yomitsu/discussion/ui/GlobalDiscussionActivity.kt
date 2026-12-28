package io.github.yomitsuapp.yomitsu.discussion.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import dagger.hilt.android.AndroidEntryPoint
import io.github.yomitsuapp.yomitsu.BuildConfig
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.matrix.MatrixClient
import io.github.yomitsuapp.yomitsu.core.matrix.MatrixRoomSummary
import io.github.yomitsuapp.yomitsu.core.matrix.MatrixSession
import io.github.yomitsuapp.yomitsu.core.matrix.MatrixUserResult
import io.github.yomitsuapp.yomitsu.core.theme.BrandThemeManager
import io.github.yomitsuapp.yomitsu.core.ui.comments.ThreadedCommentItem
import io.github.yomitsuapp.yomitsu.core.ui.theme.GlassCard
import io.github.yomitsuapp.yomitsu.core.ui.theme.GlassIllustrationBackground
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import javax.inject.Inject

/**
 * Pure-Kotlin Matrix (`matrix.org`) live public & private discussion hub with:
 * - Instant guest read attempt + Matrix account Login / Register
 * - Isolated panel / series / episode room aliases (`#yomitsu-<channel>:matrix.org`)
 * - Bottom-pinned message composer (`imePadding()`) that never floats mid-screen
 * - Emoji reactions (`m.reaction`), nested replies (`m.relates_to`), `||spoiler||` blur toggle
 * - `Private Chats & Invites` tab: `Create Private Chat`, `Search & Invite Users`, `Accept`/`Decline` invites
 */
@AndroidEntryPoint
class GlobalDiscussionActivity : AppCompatActivity() {

	@Inject
	lateinit var matrixClient: MatrixClient

	@Inject
	lateinit var brandThemeManager: BrandThemeManager

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		WindowCompat.setDecorFitsSystemWindows(window, false)
		val panelId = intent.getStringExtra(EXTRA_PANEL_ID) ?: BrandThemeManager.PANEL_MAIN
		val roomTitleOverride = intent.getStringExtra(EXTRA_ROOM_TITLE)
		val palette = brandThemeManager.getPanelPalette(panelId)
		val illustrationRes = brandThemeManager.getIllustrationForPanel(panelId)
		val panelTitle = roomTitleOverride ?: BrandThemeManager.displayNameFor(panelId)

		setContent {
			MaterialTheme {
				MatrixDiscussionScreen(
					panelId = panelId,
					panelTitle = panelTitle,
					illustrationRes = illustrationRes,
					accent = Color(palette.primaryHex),
					secondary = Color(palette.secondaryHex),
					matrixClient = matrixClient,
					onBack = { finish() },
					onOpenExternal = { url ->
						runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
					},
				)
			}
		}
	}

	companion object {
		const val EXTRA_PANEL_ID = "extra_panel_id"
		const val EXTRA_ROOM_TITLE = "extra_room_title"

		fun newIntent(
			context: Context,
			panelId: String = BrandThemeManager.PANEL_MAIN,
			roomTitle: String? = null,
		): Intent = Intent(context, GlobalDiscussionActivity::class.java)
			.putExtra(EXTRA_PANEL_ID, panelId)
			.apply { if (roomTitle != null) putExtra(EXTRA_ROOM_TITLE, roomTitle) }
	}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MatrixDiscussionScreen(
	panelId: String,
	panelTitle: String,
	illustrationRes: Int,
	accent: Color,
	secondary: Color,
	matrixClient: MatrixClient,
	onBack: () -> Unit,
	onOpenExternal: (String) -> Unit,
) {
	val context = LocalContext.current
	val scope = rememberCoroutineScope()

	var selectedTab by remember { mutableStateOf(0) } // 0 = Public Room, 1 = Private Chats & Invites
	var session by remember { mutableStateOf<MatrixSession?>(matrixClient.getSavedSession()) }
	var activeRoomId by remember { mutableStateOf<String?>(null) }
	var activeRoomName by remember { mutableStateOf("#$panelId") }
	var statusNote by remember { mutableStateOf("Connecting to Matrix (${matrixClient.homeserverUrl})…") }
	val messages = remember { mutableStateListOf<ThreadedCommentItem>() }
	val privateRooms = remember { mutableStateListOf<MatrixRoomSummary>() }
	val revealedSpoilers = remember { mutableStateListOf<String>() }

	var draft by remember { mutableStateOf("") }
	var isSpoilerDraft by remember { mutableStateOf(false) }
	var replyingTo by remember { mutableStateOf<ThreadedCommentItem?>(null) }

	var showAuthDialog by remember { mutableStateOf(false) }
	var showCreatePrivateDialog by remember { mutableStateOf(false) }
	var showInviteDialog by remember { mutableStateOf<MatrixRoomSummary?>(null) }

	val timeFmt = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

	suspend fun refreshRoomMessages(roomId: String) {
		val res = matrixClient.fetchMessages(roomId, limit = 40)
		res.onSuccess { events ->
			if (events.isNotEmpty()) {
				val avatarPool = listOf(
					R.drawable.avatar_hd_comic,
					R.drawable.avatar_hd_novel,
					R.drawable.avatar_hd_anime,
					R.drawable.avatar_hd_donghua,
					R.drawable.avatar_hd_drama,
				)
				val mapped = events.mapIndexed { idx, ev ->
					val isSpoil = ev.body.startsWith("||") && ev.body.endsWith("||")
					val cleanBody = if (isSpoil) ev.body.removePrefix("||").removeSuffix("||") else ev.body
					ThreadedCommentItem(
						id = ev.eventId,
						authorTag = ev.sender,
						body = cleanBody,
						timestamp = timeFmt.format(Date(ev.timestampMs)),
						upVotes = ev.reactions.values.sum(),
						isSpoiler = isSpoil,
						parentId = ev.replyToEventId,
						avatarRes = avatarPool[kotlin.math.abs(ev.sender.hashCode()) % avatarPool.size],
						fromRemote = true,
					)
				}
				messages.clear()
				messages.addAll(mapped)
				statusNote = "Live Matrix • $activeRoomName"
			}
		}
	}

	// Initial room connect + guest read session + live polling loop
	LaunchedEffect(panelId, activeRoomId, session?.userId) {
		if (messages.isEmpty()) {
			messages.addAll(seedMessages(panelId, panelTitle))
			messages.addAll(loadLocalMessages(context, panelId))
		}
		if (session == null) {
			matrixClient.ensureGuestSession().onSuccess { guest ->
				session = guest
			}
		}
		val targetRoom = activeRoomId
		if (targetRoom != null) {
			refreshRoomMessages(targetRoom)
		} else {
			val alias = matrixClient.roomAliasForChannel(panelId)
			matrixClient.resolveRoomId(alias).onSuccess { rid ->
				activeRoomId = rid
				refreshRoomMessages(rid)
			}.onFailure {
				statusNote = if (session == null) {
					"Read cache • Tap Sign In to connect live to matrix.org"
				} else {
					"Matrix room $alias ready • Local cache active"
				}
			}
		}
		// Light live /sync poll while viewing screen
		while (isActive && session != null) {
			delay(8_000L)
			if (selectedTab == 1) {
				matrixClient.syncRoomsAndInvites(timeoutMs = 0).onSuccess { (_, rooms) ->
					privateRooms.clear()
					privateRooms.addAll(rooms)
				}
			} else {
				activeRoomId?.let { refreshRoomMessages(it) }
			}
		}
	}

	GlassIllustrationBackground(
		illustrationRes = illustrationRes,
		accentColor = accent,
		scrimAlpha = 0.84f,
	) {
		Column(
			modifier = Modifier
				.fillMaxSize()
				.navigationBarsPadding()
				.imePadding(),
		) {
			TopAppBar(
				title = {
					Column {
						Text(
							text = if (selectedTab == 0) "$panelTitle Live Chat" else "Private Chats & Invites",
							color = Color.White,
							fontSize = 16.sp,
							fontWeight = FontWeight.ExtraBold,
							maxLines = 1,
						)
						Text(statusNote, color = secondary, fontSize = 10.sp, maxLines = 1)
					}
				},
				navigationIcon = {
					IconButton(onClick = onBack) {
						Icon(painterResource(R.drawable.ic_text_back), contentDescription = "Back", tint = Color.White)
					}
				},
				actions = {
					Box(
						modifier = Modifier
							.padding(end = 10.dp)
							.clip(CircleShape)
							.background(if (session?.isGuest == false) accent.copy(alpha = 0.28f) else secondary.copy(alpha = 0.22f))
							.border(1.dp, if (session?.isGuest == false) accent else secondary, CircleShape)
							.clickable { showAuthDialog = true }
							.padding(horizontal = 12.dp, vertical = 6.dp),
					) {
						Text(
							text = session?.let { if (it.isGuest) "Guest • Sign In" else "@${it.displayName}" } ?: "Sign In",
							color = Color.White,
							fontSize = 11.sp,
							fontWeight = FontWeight.Bold,
						)
					}
				},
				colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
			)

			// Tab pills: Public Room | Private Chats & Invites | Telegram
			Row(
				modifier = Modifier
					.fillMaxWidth()
					.padding(horizontal = 14.dp, vertical = 4.dp),
				horizontalArrangement = Arrangement.spacedBy(8.dp),
				verticalAlignment = Alignment.CenterVertically,
			) {
				NavPill("Public #$panelId", selectedTab == 0, accent) {
					selectedTab = 0
					activeRoomId = null
					activeRoomName = "#$panelId"
				}
				NavPill("Private & Invites", selectedTab == 1, secondary) {
					selectedTab = 1
					scope.launch {
						matrixClient.syncRoomsAndInvites().onSuccess { (_, rooms) ->
							privateRooms.clear()
							privateRooms.addAll(rooms)
						}
					}
				}
				Spacer(Modifier.weight(1f))
				NavPill("TG", false, Color(0xFF2AABEE)) {
					onOpenExternal("https://t.me/+ZmskPRQo9RFmMTI1")
				}
			}

			if (selectedTab == 1) {
				// Private 1-on-1 & Invite-Only Group Rooms view
				LazyColumn(
					modifier = Modifier.weight(1f).fillMaxWidth(),
					contentPadding = PaddingValues(14.dp),
					verticalArrangement = Arrangement.spacedBy(10.dp),
				) {
					item {
						GlassCard(accentColor = secondary) {
							Row(verticalAlignment = Alignment.CenterVertically) {
								Column(modifier = Modifier.weight(1f)) {
									Text("Private Rooms & DMs", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
									Text(
										"Unlisted invite-only Matrix chats (hidden from public directories).",
										color = Color(0xFFC8C1D8),
										fontSize = 11.sp,
									)
								}
								Button(
									onClick = {
										if (session == null || session?.isGuest == true) showAuthDialog = true
										else showCreatePrivateDialog = true
									},
									shape = RoundedCornerShape(12.dp),
									colors = ButtonDefaults.buttonColors(containerColor = secondary, contentColor = Color(0xFF0A0A10)),
								) {
									Text("+ Create", fontSize = 11.sp, fontWeight = FontWeight.Bold)
								}
							}
						}
					}
					val invites = privateRooms.filter { it.isInvite }
					val joined = privateRooms.filter { !it.isInvite }
					if (invites.isNotEmpty()) {
						item {
							Text("Incoming Invites (${invites.size})", color = secondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
						}
						items(invites, key = { "inv_${it.roomId}" }) { inv ->
							GlassCard(accentColor = secondary) {
								Row(verticalAlignment = Alignment.CenterVertically) {
									Column(modifier = Modifier.weight(1f)) {
										Text(inv.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
										Text("Invited by ${inv.inviter ?: "Matrix user"}", color = Color(0xFFC8C1D8), fontSize = 11.sp)
									}
									Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
										NavPill("Accept", true, Color(0xFF2ECC71)) {
											scope.launch {
												matrixClient.joinRoom(inv.roomId).onSuccess { rid ->
													activeRoomId = rid
													activeRoomName = inv.name
													selectedTab = 0
													refreshRoomMessages(rid)
												}.onFailure { err ->
													Toast.makeText(context, err.message ?: "Join failed", Toast.LENGTH_SHORT).show()
												}
											}
										}
										NavPill("Decline", false, Color(0xFFFF4D5E)) {
											scope.launch {
												matrixClient.leaveRoom(inv.roomId).onSuccess {
													privateRooms.removeAll { it.roomId == inv.roomId }
												}
											}
										}
									}
								}
							}
						}
					}
					if (joined.isEmpty() && invites.isEmpty()) {
						item {
							GlassCard(accentColor = accent) {
								Text(
									text = if (session == null || session?.isGuest == true) {
										"Sign in with a Matrix account (@username:matrix.org) to create private 1-on-1 DMs, search users, and accept room invites."
									} else {
										"No private chats yet. Tap + Create to start an invite-only DM or watch-party group."
									},
									color = Color(0xFFD0C9DF),
									fontSize = 12.sp,
								)
							}
						}
					} else {
						items(joined, key = { "rm_${it.roomId}" }) { room ->
							GlassCard(
								accentColor = accent,
								modifier = Modifier.clickable {
									activeRoomId = room.roomId
									activeRoomName = room.name
									selectedTab = 0
									scope.launch { refreshRoomMessages(room.roomId) }
								},
							) {
								Row(verticalAlignment = Alignment.CenterVertically) {
									Column(modifier = Modifier.weight(1f)) {
										Text(room.name, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
										Text(if (room.isPrivate) "Private • Invite-Only" else "Public Room", color = accent, fontSize = 11.sp)
									}
									NavPill("Invite", false, secondary) {
										showInviteDialog = room
									}
								}
							}
						}
					}
				}
			} else {
				// Scrolling live messages list (takes all space above bottom-pinned composer)
				val msgList = messages.toList()
				LazyColumn(
					modifier = Modifier.weight(1f).fillMaxWidth(),
					contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
					verticalArrangement = Arrangement.spacedBy(10.dp),
				) {
					items(msgList, key = { it.id }) { msg ->
						val isNested = msg.parentId != null
						val revealed = revealedSpoilers.contains(msg.id)
						GlassCard(
							accentColor = if (isNested) secondary else accent,
							fillAlpha = 0.72f,
							modifier = if (isNested) Modifier.padding(start = 24.dp) else Modifier,
						) {
							Row(verticalAlignment = Alignment.Top) {
								Image(
									painter = painterResource(msg.avatarRes),
									contentDescription = null,
									contentScale = ContentScale.Crop,
									modifier = Modifier
										.size(34.dp)
										.clip(CircleShape)
										.border(1.dp, accent.copy(alpha = 0.6f), CircleShape),
								)
								Spacer(Modifier.width(10.dp))
								Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
									Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
										Text(msg.authorTag, color = secondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
										Text(msg.timestamp, color = Color(0xFF9C96AF), fontSize = 10.sp)
									}
									Text(
										text = if (msg.isSpoiler && !revealed) "⚠ Spoiler hidden — tap to reveal" else msg.body,
										color = if (msg.isSpoiler && !revealed) Color(0xFFF5C542) else Color(0xFFECE7F7),
										fontSize = 13.sp,
										modifier = if (msg.isSpoiler) Modifier.clickable {
											if (revealed) revealedSpoilers.remove(msg.id) else revealedSpoilers.add(msg.id)
										} else Modifier,
									)
									Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
										Text(
											text = "👍 ${msg.upVotes}",
											color = Color(0xFFD0C9DF),
											fontSize = 11.sp,
											modifier = Modifier.clickable {
												val idx = messages.indexOfFirst { it.id == msg.id }
												if (idx >= 0) {
													val cur = messages[idx]
													messages[idx] = cur.copy(upVotes = cur.upVotes + 1)
												}
												activeRoomId?.let { rid ->
													scope.launch { matrixClient.sendReaction(rid, msg.id, "👍") }
												}
											},
										)
										Text(
											text = "Reply",
											color = accent,
											fontSize = 11.sp,
											fontWeight = FontWeight.Bold,
											modifier = Modifier.clickable { replyingTo = msg },
										)
									}
								}
							}
						}
					}
				}

				// Bottom-pinned message composer (#9)
				Column(
					modifier = Modifier
						.fillMaxWidth()
						.background(Color(0xE60B0D16))
						.border(1.dp, accent.copy(alpha = 0.25f))
						.padding(horizontal = 12.dp, vertical = 10.dp),
					verticalArrangement = Arrangement.spacedBy(6.dp),
				) {
					replyingTo?.let { target ->
						Row(
							modifier = Modifier
								.fillMaxWidth()
								.clip(RoundedCornerShape(10.dp))
								.background(accent.copy(alpha = 0.16f))
								.padding(horizontal = 10.dp, vertical = 4.dp),
							verticalAlignment = Alignment.CenterVertically,
						) {
							Text("Replying to ${target.authorTag}", color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f))
							Text("Cancel", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { replyingTo = null })
						}
					}
					Row(
						modifier = Modifier.fillMaxWidth(),
						verticalAlignment = Alignment.CenterVertically,
						horizontalArrangement = Arrangement.spacedBy(8.dp),
					) {
						OutlinedTextField(
							value = draft,
							onValueChange = { if (it.length <= MatrixClient.MAX_MESSAGE_LENGTH) draft = it },
							placeholder = {
								Text(
									text = "Message $activeRoomName (${MatrixClient.MAX_MESSAGE_LENGTH} max)",
									color = Color(0xFF9C96AF),
									fontSize = 12.sp,
								)
							},
							singleLine = true,
							shape = RoundedCornerShape(24.dp),
							colors = OutlinedTextFieldDefaults.colors(
								focusedTextColor = Color.White,
								unfocusedTextColor = Color.White,
								focusedContainerColor = Color(0xCC121420),
								unfocusedContainerColor = Color(0xB3121420),
								focusedBorderColor = accent,
								unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
							),
							modifier = Modifier.weight(1f),
						)
						Box(
							modifier = Modifier
								.size(42.dp)
								.clip(CircleShape)
								.background(if (isSpoilerDraft) secondary.copy(alpha = 0.30f) else Color(0xCC181A28))
								.border(1.dp, if (isSpoilerDraft) secondary else Color.White.copy(alpha = 0.18f), CircleShape)
								.clickable { isSpoilerDraft = !isSpoilerDraft },
							contentAlignment = Alignment.Center,
						) {
							Icon(
								painter = painterResource(if (isSpoilerDraft) R.drawable.ic_eye_off else R.drawable.ic_eye),
								contentDescription = "Spoiler toggle",
								tint = if (isSpoilerDraft) secondary else Color(0xFFD0C9DF),
								modifier = Modifier.size(19.dp),
							)
						}
						IconButton(
							onClick = {
								val text = draft.trim()
								if (text.isEmpty()) return@IconButton
								val authorLabel = session?.let {
									if (it.isGuest) "${matrixClient.getPreferredUsername().ifBlank { "Reader" }} (local)"
									else it.userId
								} ?: "${matrixClient.getPreferredUsername().ifBlank { "Reader" }} (local)"
								val created = ThreadedCommentItem(
									id = UUID.randomUUID().toString(),
									authorTag = authorLabel,
									body = text,
									timestamp = "Just now",
									isSpoiler = isSpoilerDraft,
									parentId = replyingTo?.id,
									avatarRes = R.drawable.ic_emblem_main,
								)
								val replyTarget = replyingTo?.id
								val spoilerFlag = isSpoilerDraft
								draft = ""
								isSpoilerDraft = false
								replyingTo = null
								messages.add(created)
								saveLocalMessage(context, panelId, created)
								val roomId = activeRoomId
								if (roomId != null && session?.isGuest == false) {
									scope.launch {
										matrixClient.sendTextMessage(roomId, text, replyTarget, spoilerFlag).onFailure { err ->
											Toast.makeText(context, "Saved locally • ${err.message}", Toast.LENGTH_SHORT).show()
										}
									}
								}
							},
							modifier = Modifier.size(42.dp).clip(CircleShape).background(accent),
						) {
							Icon(
								painter = painterResource(R.drawable.ic_send),
								contentDescription = "Send",
								tint = Color(0xFF0A0A10),
								modifier = Modifier.size(19.dp),
							)
						}
					}
				}
			}
		}
	}

	if (showAuthDialog) {
		MatrixAuthDialog(
			currentSession = session,
			initialServer = matrixClient.homeserverUrl,
			initialUsername = matrixClient.getPreferredUsername(),
			onDismiss = { showAuthDialog = false },
			onSignOut = {
				matrixClient.signOut()
				session = null
				showAuthDialog = false
			},
			onLogin = { user, pass, server ->
				scope.launch {
					matrixClient.login(user, pass, server).onSuccess { s ->
						session = s
						showAuthDialog = false
						Toast.makeText(context, "Signed in as ${s.userId}", Toast.LENGTH_SHORT).show()
					}.onFailure { err ->
						Toast.makeText(context, err.message ?: "Login failed", Toast.LENGTH_LONG).show()
					}
				}
			},
			onRegister = { user, pass, server ->
				scope.launch {
					matrixClient.register(user, pass, server).onSuccess { s ->
						session = s
						showAuthDialog = false
						Toast.makeText(context, "Created ${s.userId}", Toast.LENGTH_SHORT).show()
					}.onFailure { err ->
						Toast.makeText(context, err.message ?: "Registration failed", Toast.LENGTH_LONG).show()
					}
				}
			},
		)
	}

	if (showCreatePrivateDialog) {
		var roomName by remember { mutableStateOf("") }
		var inviteUser by remember { mutableStateOf("") }
		AlertDialog(
			onDismissRequest = { showCreatePrivateDialog = false },
			containerColor = Color(0xFF131524),
			title = { Text("Create Private Room", color = Color.White, fontWeight = FontWeight.Bold) },
			text = {
				Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
					OutlinedTextField(
						value = roomName,
						onValueChange = { roomName = it },
						label = { Text("Room Name", color = Color(0xFFC8C1D8)) },
						singleLine = true,
					)
					OutlinedTextField(
						value = inviteUser,
						onValueChange = { inviteUser = it },
						label = { Text("Invite @user:matrix.org (optional)", color = Color(0xFFC8C1D8)) },
						singleLine = true,
					)
				}
			},
			confirmButton = {
				TextButton(onClick = {
					showCreatePrivateDialog = false
					scope.launch {
						val invites = if (inviteUser.trim().startsWith("@")) listOf(inviteUser.trim()) else emptyList()
						matrixClient.createPrivateRoom(roomName, invites).onSuccess { rid ->
							activeRoomId = rid
							activeRoomName = roomName.ifBlank { "Private Chat" }
							selectedTab = 0
							refreshRoomMessages(rid)
						}.onFailure { err ->
							Toast.makeText(context, err.message ?: "Create failed", Toast.LENGTH_LONG).show()
						}
					}
				}) { Text("Create", color = accent, fontWeight = FontWeight.Bold) }
			},
			dismissButton = {
				TextButton(onClick = { showCreatePrivateDialog = false }) { Text("Cancel", color = Color(0xFFC8C1D8)) }
			},
		)
	}

	showInviteDialog?.let { room ->
		var search by remember { mutableStateOf("") }
		var userResults by remember { mutableStateOf<List<MatrixUserResult>>(emptyList()) }
		AlertDialog(
			onDismissRequest = { showInviteDialog = null },
			containerColor = Color(0xFF131524),
			title = { Text("Invite to ${room.name}", color = Color.White, fontWeight = FontWeight.Bold) },
			text = {
				Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
					Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
						OutlinedTextField(
							value = search,
							onValueChange = { search = it },
							label = { Text("Search username", color = Color(0xFFC8C1D8)) },
							singleLine = true,
							modifier = Modifier.weight(1f),
						)
						NavPill("Find", true, accent) {
							scope.launch {
								matrixClient.searchUsers(search).onSuccess { userResults = it }
							}
						}
					}
					userResults.forEach { u ->
						Row(
							modifier = Modifier
								.fillMaxWidth()
								.clip(RoundedCornerShape(10.dp))
								.background(Color(0x881A1E30))
								.clickable {
									scope.launch {
										matrixClient.inviteUser(room.roomId, u.userId).onSuccess {
											Toast.makeText(context, "Invited ${u.userId}", Toast.LENGTH_SHORT).show()
											showInviteDialog = null
										}.onFailure { err ->
											Toast.makeText(context, err.message ?: "Invite failed", Toast.LENGTH_SHORT).show()
										}
									}
								}
								.padding(10.dp),
							verticalAlignment = Alignment.CenterVertically,
						) {
							Column(modifier = Modifier.weight(1f)) {
								Text(u.displayName, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
								Text(u.userId, color = Color(0xFFC8C1D8), fontSize = 10.sp)
							}
							Text("Invite", color = secondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
						}
					}
				}
			},
			confirmButton = {
				TextButton(onClick = { showInviteDialog = null }) { Text("Close", color = Color(0xFFC8C1D8)) }
			},
		)
	}
}

@Composable
private fun MatrixAuthDialog(
	currentSession: MatrixSession?,
	initialServer: String,
	initialUsername: String,
	onDismiss: () -> Unit,
	onSignOut: () -> Unit,
	onLogin: (String, String, String) -> Unit,
	onRegister: (String, String, String) -> Unit,
) {
	var server by remember { mutableStateOf(initialServer) }
	var user by remember { mutableStateOf(initialUsername) }
	var pass by remember { mutableStateOf("") }
	AlertDialog(
		onDismissRequest = onDismiss,
		containerColor = Color(0xFF131524),
		title = { Text("Matrix Chat Account (v${BuildConfig.VERSION_NAME})", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) },
		text = {
			Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
				if (currentSession != null && !currentSession.isGuest) {
					Text("Signed in as ${currentSession.userId}", color = Color(0xFF2ECC71), fontSize = 12.sp)
				}
				OutlinedTextField(
					value = server,
					onValueChange = { server = it },
					label = { Text("Homeserver URL", color = Color(0xFFC8C1D8)) },
					singleLine = true,
				)
				OutlinedTextField(
					value = user,
					onValueChange = { user = it },
					label = { Text("Username (@user:matrix.org)", color = Color(0xFFC8C1D8)) },
					singleLine = true,
				)
				OutlinedTextField(
					value = pass,
					onValueChange = { pass = it },
					label = { Text("Password", color = Color(0xFFC8C1D8)) },
					visualTransformation = PasswordVisualTransformation(),
					singleLine = true,
				)
			}
		},
		confirmButton = {
			Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
				if (currentSession != null && !currentSession.isGuest) {
					TextButton(onClick = onSignOut) { Text("Sign Out", color = Color(0xFFFF4D5E)) }
				}
				TextButton(onClick = { onRegister(user, pass, server) }) { Text("Register", color = Color(0xFFF5C542)) }
				TextButton(onClick = { onLogin(user, pass, server) }) { Text("Sign In", color = Color(0xFF38BDF8), fontWeight = FontWeight.Bold) }
			}
		},
		dismissButton = {
			TextButton(onClick = onDismiss) { Text("Close", color = Color(0xFFC8C1D8)) }
		},
	)
}

@Composable
private fun NavPill(label: String, active: Boolean, color: Color, onClick: () -> Unit) {
	Text(
		text = label,
		color = if (active) Color.White else Color(0xFFD0C9DF),
		fontSize = 11.sp,
		fontWeight = FontWeight.Bold,
		modifier = Modifier
			.clip(RoundedCornerShape(999.dp))
			.background(if (active) color.copy(alpha = 0.30f) else Color(0x88141728))
			.border(1.dp, if (active) color else color.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
			.clickable(onClick = onClick)
			.padding(horizontal = 12.dp, vertical = 6.dp),
	)
}

private fun seedMessages(panelId: String, panelTitle: String): List<ThreadedCommentItem> = listOf(
	ThreadedCommentItem(
		id = "pin_$panelId",
		authorTag = "@yomitsu-bot:matrix.org",
		body = "Welcome to the isolated #$panelId Matrix room inside $panelTitle. Messages here stay scoped to this panel (500-char max, sanitized plain text).",
		timestamp = "Pinned",
		upVotes = 12,
		avatarRes = R.drawable.ic_emblem_main,
	),
	ThreadedCommentItem(
		id = "guide_$panelId",
		authorTag = "@shadowknightak:matrix.org",
		body = "Sign in with a Matrix account to post live, react, reply in threads, or create private invite-only rooms.",
		timestamp = "Admin",
		upVotes = 5,
		parentId = "pin_$panelId",
		avatarRes = R.drawable.avatar_hd_one_novel,
	),
)

private fun loadLocalMessages(context: Context, panelId: String): List<ThreadedCommentItem> {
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
			avatarRes = R.drawable.ic_emblem_main,
		)
	}
}

private fun saveLocalMessage(context: Context, panelId: String, item: ThreadedCommentItem) {
	val prefs = context.getSharedPreferences("yomitsu_discussion_$panelId", Context.MODE_PRIVATE)
	val set = prefs.getStringSet("entries", emptySet()).orEmpty().toMutableSet()
	set.add("${item.id}||${item.authorTag}||${item.body}||${item.timestamp}||${if (item.isSpoiler) "1" else "0"}||${item.parentId.orEmpty()}")
	prefs.edit { putStringSet("entries", set) }
}
