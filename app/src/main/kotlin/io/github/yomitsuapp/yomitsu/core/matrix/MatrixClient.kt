package io.github.yomitsuapp.yomitsu.core.matrix

import android.content.Context
import androidx.core.content.edit
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.yomitsuapp.yomitsu.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

data class MatrixSession(
	val homeserverUrl: String,
	val userId: String,
	val accessToken: String,
	val isGuest: Boolean,
	val displayName: String,
)

data class MatrixMessageEvent(
	val eventId: String,
	val sender: String,
	val body: String,
	val timestampMs: Long,
	val replyToEventId: String? = null,
	val reactions: Map<String, Int> = emptyMap(),
)

data class MatrixRoomSummary(
	val roomId: String,
	val name: String,
	val isPrivate: Boolean,
	val isInvite: Boolean = false,
	val inviter: String? = null,
)

data class MatrixUserResult(
	val userId: String,
	val displayName: String,
)

/**
 * Pure-Kotlin OkHttp Matrix Client-Server REST (`/_matrix/client/v3/...`) engine powering
 * live public panel/series/episode chat rooms, guest reading, account login/registration,
 * reactions, nested replies, spoiler tags, and private invite-only 1-on-1 / group rooms.
 *
 * Strictly zero Rust/C++ crypto dependencies and defensive `runCatching` on every call.
 */
@Singleton
class MatrixClient @Inject constructor(
	@ApplicationContext context: Context,
) {
	private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
	private val jsonMedia = "application/json; charset=utf-8".toMediaType()
	private val http by lazy {
		OkHttpClient.Builder()
			.connectTimeout(10, TimeUnit.SECONDS)
			.readTimeout(25, TimeUnit.SECONDS)
			.writeTimeout(15, TimeUnit.SECONDS)
			.build()
	}

	val homeserverUrl: String
		get() = (prefs.getString(KEY_HOMESERVER, null)?.takeIf { it.isNotBlank() }
			?: BuildConfig.MATRIX_HOMESERVER_URL.ifBlank { DEFAULT_HOMESERVER })
			.trimEnd('/')

	fun getSavedSession(): MatrixSession? {
		val userId = prefs.getString(KEY_USER_ID, null)?.takeIf { it.isNotBlank() } ?: return null
		val token = prefs.getString(KEY_ACCESS_TOKEN, null)?.takeIf { it.isNotBlank() } ?: return null
		val guest = prefs.getBoolean(KEY_IS_GUEST, false)
		val display = prefs.getString(KEY_DISPLAY_NAME, null)?.takeIf { it.isNotBlank() }
			?: userId.removePrefix("@").substringBefore(":")
		return MatrixSession(homeserverUrl, userId, token, guest, display)
	}

	fun savePreferredUsername(rawName: String) {
		val clean = rawName.trim().take(28)
		if (clean.isNotEmpty()) {
			prefs.edit { putString(KEY_PREFERRED_USERNAME, clean) }
		}
	}

	fun getPreferredUsername(): String =
		prefs.getString(KEY_PREFERRED_USERNAME, "").orEmpty()

	fun signOut() {
		prefs.edit {
			remove(KEY_USER_ID)
			remove(KEY_ACCESS_TOKEN)
			remove(KEY_IS_GUEST)
			remove(KEY_DISPLAY_NAME)
			remove(KEY_SYNC_BATCH)
		}
	}

	/**
	 * Attempts anonymous guest registration on the configured Matrix homeserver so unauthenticated
	 * users can immediately read public rooms when the homeserver allows guests.
	 */
	suspend fun ensureGuestSession(): Result<MatrixSession> = withContext(Dispatchers.IO) {
		getSavedSession()?.let { return@withContext Result.success(it) }
		runCatching {
			val body = JSONObject().put("initial_device_display_name", "YoMiTsu Android").toString()
			val req = Request.Builder()
				.url("$homeserverUrl/_matrix/client/v3/register?kind=guest")
				.post(body.toRequestBody(jsonMedia))
				.build()
			http.newCall(req).execute().use { resp ->
				val text = resp.body?.string().orEmpty()
				if (!resp.isSuccessful) error("Guest access disabled on homeserver (HTTP ${resp.code})")
				val obj = JSONObject(text)
				val userId = obj.getString("user_id")
				val token = obj.getString("access_token")
				val session = MatrixSession(
					homeserverUrl = homeserverUrl,
					userId = userId,
					accessToken = token,
					isGuest = true,
					displayName = "Guest-${userId.removePrefix("@").substringBefore(":").takeLast(5)}",
				)
				persistSession(session)
				session
			}
		}
	}

	suspend fun login(username: String, password: String, customHomeserver: String? = null): Result<MatrixSession> =
		withContext(Dispatchers.IO) {
			runCatching {
				val base = (customHomeserver?.trim()?.trimEnd('/')?.takeIf { it.startsWith("http") } ?: homeserverUrl)
				val cleanUser = username.trim().removePrefix("@").substringBefore(":")
				val payload = JSONObject()
					.put("type", "m.login.password")
					.put("identifier", JSONObject().put("type", "m.id.user").put("user", cleanUser))
					.put("password", password)
					.put("initial_device_display_name", "YoMiTsu v${BuildConfig.VERSION_NAME}")
				val req = Request.Builder()
					.url("$base/_matrix/client/v3/login")
					.post(payload.toString().toRequestBody(jsonMedia))
					.build()
				http.newCall(req).execute().use { resp ->
					val text = resp.body?.string().orEmpty()
					if (!resp.isSuccessful) {
						val err = runCatching { JSONObject(text).optString("error") }.getOrDefault("")
						error(err.ifBlank { "Login failed (HTTP ${resp.code})" })
					}
					val obj = JSONObject(text)
					val userId = obj.getString("user_id")
					val token = obj.getString("access_token")
					val session = MatrixSession(base, userId, token, isGuest = false, displayName = cleanUser)
					prefs.edit { putString(KEY_HOMESERVER, base) }
					persistSession(session)
					session
				}
			}
		}

	suspend fun register(username: String, password: String, customHomeserver: String? = null): Result<MatrixSession> =
		withContext(Dispatchers.IO) {
			runCatching {
				val base = (customHomeserver?.trim()?.trimEnd('/')?.takeIf { it.startsWith("http") } ?: homeserverUrl)
				val cleanUser = username.trim().removePrefix("@").substringBefore(":").lowercase()
					.replace(Regex("[^a-z0-9._=-]"), "")
				require(cleanUser.length >= 3) { "Username must be at least 3 characters (a-z, 0-9)." }
				require(password.length >= 8) { "Password must be at least 8 characters." }
				val payload = JSONObject()
					.put("username", cleanUser)
					.put("password", password)
					.put("auth", JSONObject().put("type", "m.login.dummy"))
					.put("initial_device_display_name", "YoMiTsu v${BuildConfig.VERSION_NAME}")
				val req = Request.Builder()
					.url("$base/_matrix/client/v3/register?kind=user")
					.post(payload.toString().toRequestBody(jsonMedia))
					.build()
				http.newCall(req).execute().use { resp ->
					val text = resp.body?.string().orEmpty()
					if (!resp.isSuccessful) {
						val obj = runCatching { JSONObject(text) }.getOrNull()
						val flows = obj?.optJSONArray("flows")
						val errMsg = obj?.optString("error").orEmpty()
						if (resp.code == 401 && flows != null) {
							error("Homeserver requires browser/email verification to register new accounts. Sign in with an existing @user:matrix.org account or custom homeserver.")
						}
						error(errMsg.ifBlank { "Registration failed (HTTP ${resp.code})" })
					}
					val obj = JSONObject(text)
					val userId = obj.getString("user_id")
					val token = obj.getString("access_token")
					val session = MatrixSession(base, userId, token, isGuest = false, displayName = cleanUser)
					prefs.edit { putString(KEY_HOMESERVER, base) }
					persistSession(session)
					session
				}
			}
		}

	/**
	 * Resolves a stable Matrix room alias (e.g. `#yomitsu-comic:matrix.org`) to a room ID,
	 * creating it if missing when the user is logged in.
	 */
	fun roomAliasForChannel(channelKey: String): String {
		val clean = channelKey.lowercase().replace(Regex("[^a-z0-9_-]"), "-").take(42)
		val server = homeserverUrl.removePrefix("https://").removePrefix("http://").substringBefore("/")
		return "#yomitsu-$clean:$server"
	}

	suspend fun resolveRoomId(roomAlias: String): Result<String> = withContext(Dispatchers.IO) {
		runCatching {
			val encoded = URLEncoder.encode(roomAlias, "UTF-8")
			val reqBuilder = Request.Builder()
				.url("$homeserverUrl/_matrix/client/v3/directory/room/$encoded")
				.get()
			getSavedSession()?.let { reqBuilder.header("Authorization", "Bearer ${it.accessToken}") }
			http.newCall(reqBuilder.build()).execute().use { resp ->
				if (!resp.isSuccessful) error("Room $roomAlias not yet created (HTTP ${resp.code})")
				JSONObject(resp.body?.string().orEmpty()).getString("room_id")
			}
		}
	}

	suspend fun joinRoom(roomIdOrAlias: String): Result<String> = withContext(Dispatchers.IO) {
		val session = getSavedSession() ?: return@withContext Result.failure(IllegalStateException("Sign in to join rooms"))
		runCatching {
			val encoded = URLEncoder.encode(roomIdOrAlias, "UTF-8")
			val req = Request.Builder()
				.url("$homeserverUrl/_matrix/client/v3/join/$encoded")
				.header("Authorization", "Bearer ${session.accessToken}")
				.post("{}".toRequestBody(jsonMedia))
				.build()
			http.newCall(req).execute().use { resp ->
				val text = resp.body?.string().orEmpty()
				if (!resp.isSuccessful) error("Failed to join room (HTTP ${resp.code})")
				JSONObject(text).getString("room_id")
			}
		}
	}

	suspend fun leaveRoom(roomId: String): Result<Unit> = withContext(Dispatchers.IO) {
		val session = getSavedSession() ?: return@withContext Result.failure(IllegalStateException("Not signed in"))
		runCatching {
			val encoded = URLEncoder.encode(roomId, "UTF-8")
			val req = Request.Builder()
				.url("$homeserverUrl/_matrix/client/v3/rooms/$encoded/leave")
				.header("Authorization", "Bearer ${session.accessToken}")
				.post("{}".toRequestBody(jsonMedia))
				.build()
			http.newCall(req).execute().use { resp ->
				if (!resp.isSuccessful) error("Failed to leave/decline room (HTTP ${resp.code})")
			}
		}
	}

	suspend fun fetchMessages(roomId: String, limit: Int = 40): Result<List<MatrixMessageEvent>> =
		withContext(Dispatchers.IO) {
			val session = getSavedSession() ?: return@withContext Result.failure(IllegalStateException("No session"))
			runCatching {
				val encoded = URLEncoder.encode(roomId, "UTF-8")
				val req = Request.Builder()
					.url("$homeserverUrl/_matrix/client/v3/rooms/$encoded/messages?dir=b&limit=$limit")
					.header("Authorization", "Bearer ${session.accessToken}")
					.get()
					.build()
				http.newCall(req).execute().use { resp ->
					if (!resp.isSuccessful) error("Messages fetch failed (HTTP ${resp.code})")
					val chunk = JSONObject(resp.body?.string().orEmpty()).optJSONArray("chunk") ?: JSONArray()
					parseTimelineEvents(chunk)
				}
			}
		}

	suspend fun syncRoomsAndInvites(since: String? = null, timeoutMs: Int = 0): Result<Pair<String?, List<MatrixRoomSummary>>> =
		withContext(Dispatchers.IO) {
			val session = getSavedSession() ?: return@withContext Result.failure(IllegalStateException("Sign in to sync rooms"))
			runCatching {
				val query = buildString {
					append("timeout=$timeoutMs")
					if (!since.isNullOrBlank()) append("&since=${URLEncoder.encode(since, "UTF-8")}")
				}
				val req = Request.Builder()
					.url("$homeserverUrl/_matrix/client/v3/sync?$query")
					.header("Authorization", "Bearer ${session.accessToken}")
					.get()
					.build()
				http.newCall(req).execute().use { resp ->
					if (!resp.isSuccessful) error("Sync failed (HTTP ${resp.code})")
					val root = JSONObject(resp.body?.string().orEmpty())
					val nextBatch = root.optString("next_batch").takeIf { it.isNotBlank() }
					nextBatch?.let { prefs.edit { putString(KEY_SYNC_BATCH, it) } }
					val roomsObj = root.optJSONObject("rooms")
					val out = mutableListOf<MatrixRoomSummary>()

					roomsObj?.optJSONObject("invite")?.let { invites ->
						invites.keys().forEach { roomId ->
							val inviteObj = invites.optJSONObject(roomId)
							val events = inviteObj?.optJSONObject("invite_state")?.optJSONArray("events")
							var roomName = "Private Invite"
							var inviter: String? = null
							if (events != null) {
								for (i in 0 until events.length()) {
									val ev = events.optJSONObject(i) ?: continue
									if (ev.optString("type") == "m.room.name") {
										roomName = ev.optJSONObject("content")?.optString("name")?.ifBlank { roomName } ?: roomName
									} else if (ev.optString("type") == "m.room.member") {
										inviter = ev.optString("sender").takeIf { it.isNotBlank() }
									}
								}
							}
							out += MatrixRoomSummary(roomId, roomName, isPrivate = true, isInvite = true, inviter = inviter)
						}
					}

					roomsObj?.optJSONObject("join")?.let { joined ->
						joined.keys().forEach { roomId ->
							val joinObj = joined.optJSONObject(roomId)
							val stateEvents = joinObj?.optJSONObject("state")?.optJSONArray("events")
							var roomName = roomId.substringAfter("!").take(14)
							var isPrivate = true
							if (stateEvents != null) {
								for (i in 0 until stateEvents.length()) {
									val ev = stateEvents.optJSONObject(i) ?: continue
									when (ev.optString("type")) {
										"m.room.name" -> roomName = ev.optJSONObject("content")?.optString("name")?.ifBlank { roomName } ?: roomName
										"m.room.join_rules" -> isPrivate = ev.optJSONObject("content")?.optString("join_rule") != "public"
									}
								}
							}
							out += MatrixRoomSummary(roomId, roomName, isPrivate = isPrivate, isInvite = false)
						}
					}
					nextBatch to out
				}
			}
		}

	suspend fun sendTextMessage(
		roomId: String,
		rawText: String,
		replyToEventId: String? = null,
		isSpoiler: Boolean = false,
	): Result<String> = withContext(Dispatchers.IO) {
		val session = getSavedSession() ?: return@withContext Result.failure(IllegalStateException("Sign in to send messages"))
		if (session.isGuest) return@withContext Result.failure(IllegalStateException("Create or sign into a Matrix account to post"))
		runCatching {
			val clean = rawText.trim().take(MAX_MESSAGE_LENGTH)
			require(clean.isNotEmpty()) { "Message cannot be empty" }
			val finalBody = if (isSpoiler && !clean.startsWith("||")) "||$clean||" else clean
			val content = JSONObject()
				.put("msgtype", "m.text")
				.put("body", finalBody)
			if (!replyToEventId.isNullOrBlank()) {
				content.put(
					"m.relates_to",
					JSONObject().put("m.in_reply_to", JSONObject().put("event_id", replyToEventId)),
				)
			}
			val txnId = System.currentTimeMillis().toString()
			val encoded = URLEncoder.encode(roomId, "UTF-8")
			val req = Request.Builder()
				.url("$homeserverUrl/_matrix/client/v3/rooms/$encoded/send/m.room.message/$txnId")
				.header("Authorization", "Bearer ${session.accessToken}")
				.put(content.toString().toRequestBody(jsonMedia))
				.build()
			http.newCall(req).execute().use { resp ->
				val text = resp.body?.string().orEmpty()
				if (!resp.isSuccessful) error("Send failed (HTTP ${resp.code})")
				JSONObject(text).getString("event_id")
			}
		}
	}

	suspend fun sendReaction(roomId: String, targetEventId: String, key: String): Result<Unit> =
		withContext(Dispatchers.IO) {
			val session = getSavedSession() ?: return@withContext Result.failure(IllegalStateException("Sign in to react"))
			runCatching {
				val payload = JSONObject().put(
					"m.relates_to",
					JSONObject()
						.put("rel_type", "m.annotation")
						.put("event_id", targetEventId)
						.put("key", key.take(8)),
				)
				val txnId = "rx_${System.currentTimeMillis()}"
				val encoded = URLEncoder.encode(roomId, "UTF-8")
				val req = Request.Builder()
					.url("$homeserverUrl/_matrix/client/v3/rooms/$encoded/send/m.reaction/$txnId")
					.header("Authorization", "Bearer ${session.accessToken}")
					.put(payload.toString().toRequestBody(jsonMedia))
					.build()
				http.newCall(req).execute().use { resp ->
					if (!resp.isSuccessful) error("Reaction failed (HTTP ${resp.code})")
				}
			}
		}

	/**
	 * Creates an unlisted, invite-only private 1-on-1 DM or watch-party group room
	 * enforcing safe `power_levels` (level 100 admin, level 0 normal users).
	 */
	suspend fun createPrivateRoom(name: String, inviteUserIds: List<String> = emptyList()): Result<String> =
		withContext(Dispatchers.IO) {
			val session = getSavedSession() ?: return@withContext Result.failure(IllegalStateException("Sign in first"))
			if (session.isGuest) return@withContext Result.failure(IllegalStateException("Sign in with a Matrix account to create private chats"))
			runCatching {
				val usersLevels = JSONObject()
					.put(session.userId, 100)
					.put(ADMIN_MATRIX_USER, 100)
				val powerLevels = JSONObject()
					.put("users_default", 0)
					.put("events_default", 0)
					.put("state_default", 50)
					.put("ban", 100)
					.put("kick", 100)
					.put("redact", 100)
					.put("users", usersLevels)
				val initialState = JSONArray().put(
					JSONObject()
						.put("type", "m.room.power_levels")
						.put("state_key", "")
						.put("content", powerLevels),
				)
				val payload = JSONObject()
					.put("preset", "private_chat")
					.put("visibility", "private")
					.put("name", name.trim().ifBlank { "YoMiTsu Private Chat" }.take(64))
					.put("invite", JSONArray(inviteUserIds.map { it.trim() }.filter { it.startsWith("@") }))
					.put("is_direct", inviteUserIds.size == 1)
					.put("initial_state", initialState)
				val req = Request.Builder()
					.url("$homeserverUrl/_matrix/client/v3/createRoom")
					.header("Authorization", "Bearer ${session.accessToken}")
					.post(payload.toString().toRequestBody(jsonMedia))
					.build()
				http.newCall(req).execute().use { resp ->
					val text = resp.body?.string().orEmpty()
					if (!resp.isSuccessful) error("Room creation failed (HTTP ${resp.code})")
					JSONObject(text).getString("room_id")
				}
			}
		}

	suspend fun searchUsers(searchTerm: String, limit: Int = 10): Result<List<MatrixUserResult>> =
		withContext(Dispatchers.IO) {
			val session = getSavedSession() ?: return@withContext Result.failure(IllegalStateException("Sign in to search users"))
			runCatching {
				val payload = JSONObject()
					.put("search_term", searchTerm.trim())
					.put("limit", limit)
				val req = Request.Builder()
					.url("$homeserverUrl/_matrix/client/v3/user_directory/search")
					.header("Authorization", "Bearer ${session.accessToken}")
					.post(payload.toString().toRequestBody(jsonMedia))
					.build()
				http.newCall(req).execute().use { resp ->
					if (!resp.isSuccessful) error("User search failed (HTTP ${resp.code})")
					val arr = JSONObject(resp.body?.string().orEmpty()).optJSONArray("results") ?: JSONArray()
					(0 until arr.length()).mapNotNull { i ->
						val o = arr.optJSONObject(i) ?: return@mapNotNull null
						val uid = o.optString("user_id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
						MatrixUserResult(
							userId = uid,
							displayName = o.optString("display_name").ifBlank { uid.removePrefix("@").substringBefore(":") },
						)
					}
				}
			}
		}

	suspend fun inviteUser(roomId: String, userId: String): Result<Unit> = withContext(Dispatchers.IO) {
		val session = getSavedSession() ?: return@withContext Result.failure(IllegalStateException("Sign in first"))
		runCatching {
			val encoded = URLEncoder.encode(roomId, "UTF-8")
			val payload = JSONObject().put("user_id", userId.trim())
			val req = Request.Builder()
				.url("$homeserverUrl/_matrix/client/v3/rooms/$encoded/invite")
				.header("Authorization", "Bearer ${session.accessToken}")
				.post(payload.toString().toRequestBody(jsonMedia))
				.build()
			http.newCall(req).execute().use { resp ->
				if (!resp.isSuccessful) error("Invite failed (HTTP ${resp.code})")
			}
		}
	}

	private fun parseTimelineEvents(chunk: JSONArray): List<MatrixMessageEvent> {
		val messages = mutableListOf<MatrixMessageEvent>()
		val reactionCounts = mutableMapOf<String, MutableMap<String, Int>>()
		for (i in 0 until chunk.length()) {
			val ev = chunk.optJSONObject(i) ?: continue
			val type = ev.optString("type")
			val content = ev.optJSONObject("content") ?: continue
			when (type) {
				"m.room.message" -> {
					val id = ev.optString("event_id").takeIf { it.isNotBlank() } ?: continue
					val body = content.optString("body").take(MAX_MESSAGE_LENGTH)
					if (body.isBlank()) continue
					val replyTo = content.optJSONObject("m.relates_to")
						?.optJSONObject("m.in_reply_to")
						?.optString("event_id")
						?.takeIf { it.isNotBlank() }
					messages += MatrixMessageEvent(
						eventId = id,
						sender = ev.optString("sender", "@reader:matrix.org"),
						body = body,
						timestampMs = ev.optLong("origin_server_ts", System.currentTimeMillis()),
						replyToEventId = replyTo,
					)
				}
				"m.reaction" -> {
					val rel = content.optJSONObject("m.relates_to") ?: continue
					val target = rel.optString("event_id").takeIf { it.isNotBlank() } ?: continue
					val key = rel.optString("key").takeIf { it.isNotBlank() } ?: continue
					val map = reactionCounts.getOrPut(target) { mutableMapOf() }
					map[key] = (map[key] ?: 0) + 1
				}
			}
		}
		return messages.reversed().map { msg ->
			val rx = reactionCounts[msg.eventId]
			if (rx != null) msg.copy(reactions = rx) else msg
		}
	}

	private fun persistSession(session: MatrixSession) {
		prefs.edit {
			putString(KEY_HOMESERVER, session.homeserverUrl)
			putString(KEY_USER_ID, session.userId)
			putString(KEY_ACCESS_TOKEN, session.accessToken)
			putBoolean(KEY_IS_GUEST, session.isGuest)
			putString(KEY_DISPLAY_NAME, session.displayName)
		}
	}

	companion object {
		const val DEFAULT_HOMESERVER = "https://matrix.org"
		const val ADMIN_MATRIX_USER = "@shadowknightak:matrix.org"
		const val MAX_MESSAGE_LENGTH = 500
		private const val PREFS_NAME = "yomitsu_matrix_prefs"
		private const val KEY_HOMESERVER = "homeserver"
		private const val KEY_USER_ID = "user_id"
		private const val KEY_ACCESS_TOKEN = "access_token"
		private const val KEY_IS_GUEST = "is_guest"
		private const val KEY_DISPLAY_NAME = "display_name"
		private const val KEY_PREFERRED_USERNAME = "preferred_username"
		private const val KEY_SYNC_BATCH = "sync_batch"
	}
}
