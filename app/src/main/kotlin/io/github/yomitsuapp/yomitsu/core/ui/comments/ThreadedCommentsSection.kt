package io.github.yomitsuapp.yomitsu.core.ui.comments

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.yomitsuapp.yomitsu.R

data class ThreadedCommentItem(
	val id: String,
	val authorTag: String, // e.g., "The Council#rcx9"
	val body: String,
	val timestamp: String,
	val upVotes: Int = 0,
	val downVotes: Int = 0,
	val isSpoiler: Boolean = false,
	val parentId: String? = null,
	val avatarRes: Int = R.drawable.ic_neko_digital_neko,
	val fromRemote: Boolean = false,
)

/**
 * Reusable threaded comments UI matching the reference Watch/Discussion screenshot:
 * `Comments • N`, `✓ Top` / `New` sort pills, avatar + `Username#tag` + timestamp,
 * thumbs up/down counts, `Reply`, indented nested reply cards, spoiler eye toggle,
 * and `Add a comment` input bar.
 */
@Composable
fun ThreadedCommentsSection(
	comments: List<ThreadedCommentItem>,
	accentColor: Color,
	modifier: Modifier = Modifier,
	onSubmitComment: (body: String, isSpoiler: Boolean, parentId: String?) -> Unit,
	onVote: (commentId: String, delta: Int) -> Unit = { _, _ -> },
) {
	var sortTop by remember { mutableStateOf(true) }
	var draft by remember { mutableStateOf("") }
	var isSpoilerDraft by remember { mutableStateOf(false) }
	var replyingTo by remember { mutableStateOf<ThreadedCommentItem?>(null) }
	val revealedSpoilers = remember { mutableStateMapOf<String, Boolean>() }

	val baseRoots = comments.filter { it.parentId == null }
	val roots = if (sortTop) baseRoots.sortedByDescending { it.upVotes - it.downVotes } else baseRoots.reversed()
	val repliesByParent = comments.filter { it.parentId != null }.groupBy { it.parentId }

	Column(
		modifier = modifier.fillMaxWidth(),
		verticalArrangement = Arrangement.spacedBy(12.dp),
	) {
		// Header row: Comments • N   [✓ Top] [New]
		Row(
			modifier = Modifier.fillMaxWidth(),
			verticalAlignment = Alignment.CenterVertically,
		) {
			Text(
				text = "Comments  • ${comments.size}",
				color = Color.White,
				fontSize = 18.sp,
				fontWeight = FontWeight.ExtraBold,
				modifier = Modifier.weight(1f),
			)
			SortPill(label = if (sortTop) "✓ Top" else "Top", selected = sortTop, accent = accentColor) {
				sortTop = true
			}
			Spacer(Modifier.width(6.dp))
			SortPill(label = if (!sortTop) "✓ New" else "New", selected = !sortTop, accent = accentColor) {
				sortTop = false
			}
		}

		// Comment rows + nested indented reply cards
		roots.forEach { comment ->
			CommentBlock(
				item = comment,
				accent = accentColor,
				isSpoilerRevealed = revealedSpoilers[comment.id] == true,
				onToggleSpoiler = { revealedSpoilers[comment.id] = !(revealedSpoilers[comment.id] == true) },
				onUp = { onVote(comment.id, +1) },
				onDown = { onVote(comment.id, -1) },
				onReply = { replyingTo = comment },
			)
			val replies = repliesByParent[comment.id].orEmpty()
			replies.forEach { reply ->
				Box(
					modifier = Modifier
						.fillMaxWidth()
						.padding(start = 26.dp)
						.clip(RoundedCornerShape(14.dp))
						.background(Color(0x9912131F))
						.border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
						.padding(12.dp),
				) {
					CommentBlock(
						item = reply,
						accent = accentColor,
						isSpoilerRevealed = revealedSpoilers[reply.id] == true,
						onToggleSpoiler = { revealedSpoilers[reply.id] = !(revealedSpoilers[reply.id] == true) },
						onUp = { onVote(reply.id, +1) },
						onDown = { onVote(reply.id, -1) },
						onReply = { replyingTo = comment },
					)
				}
			}
		}

		// Active reply badge
		replyingTo?.let { target ->
			Row(
				modifier = Modifier
					.fillMaxWidth()
					.clip(RoundedCornerShape(10.dp))
					.background(accentColor.copy(alpha = 0.16f))
					.padding(horizontal = 10.dp, vertical = 5.dp),
				verticalAlignment = Alignment.CenterVertically,
			) {
				Text(
					text = "Replying to ${target.authorTag}",
					color = Color.White,
					fontSize = 11.sp,
					modifier = Modifier.weight(1f),
				)
				Text(
					text = "Cancel",
					color = accentColor,
					fontSize = 11.sp,
					fontWeight = FontWeight.Bold,
					modifier = Modifier.clickable { replyingTo = null },
				)
			}
		}

		// Bottom composer: [Add a comment]  (eye spoiler)  (send)
		Row(
			modifier = Modifier.fillMaxWidth(),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(8.dp),
		) {
			OutlinedTextField(
				value = draft,
				onValueChange = { draft = it },
				placeholder = { Text("Add a comment", color = Color(0xFF9C96AF), fontSize = 13.sp) },
				singleLine = true,
				shape = RoundedCornerShape(24.dp),
				colors = OutlinedTextFieldDefaults.colors(
					focusedTextColor = Color.White,
					unfocusedTextColor = Color.White,
					focusedContainerColor = Color(0xCC121420),
					unfocusedContainerColor = Color(0xB3121420),
					focusedBorderColor = accentColor,
					unfocusedBorderColor = Color.White.copy(alpha = 0.18f),
				),
				modifier = Modifier.weight(1f),
			)
			Box(
				modifier = Modifier
					.size(44.dp)
					.clip(CircleShape)
					.background(if (isSpoilerDraft) accentColor.copy(alpha = 0.30f) else Color(0xCC181A28))
					.border(1.dp, if (isSpoilerDraft) accentColor else Color.White.copy(alpha = 0.16f), CircleShape)
					.clickable { isSpoilerDraft = !isSpoilerDraft },
				contentAlignment = Alignment.Center,
			) {
				Icon(
					painter = painterResource(if (isSpoilerDraft) R.drawable.ic_eye_off else R.drawable.ic_eye),
					contentDescription = "Toggle spoiler",
					tint = if (isSpoilerDraft) accentColor else Color(0xFFD0C9DF),
					modifier = Modifier.size(20.dp),
				)
			}
			IconButton(
				onClick = {
					val text = draft.trim()
					if (text.isNotEmpty()) {
						onSubmitComment(text, isSpoilerDraft, replyingTo?.id)
						draft = ""
						isSpoilerDraft = false
						replyingTo = null
					}
				},
				modifier = Modifier
					.size(44.dp)
					.clip(CircleShape)
					.background(accentColor),
			) {
				Icon(
					painter = painterResource(R.drawable.ic_send),
					contentDescription = "Post comment",
					tint = Color(0xFF0A0A10),
					modifier = Modifier.size(19.dp),
				)
			}
		}
	}
}

@Composable
private fun SortPill(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
	Box(
		modifier = Modifier
			.clip(RoundedCornerShape(10.dp))
			.background(if (selected) accent.copy(alpha = 0.28f) else Color.Transparent)
			.border(1.dp, if (selected) accent else Color.White.copy(alpha = 0.22f), RoundedCornerShape(10.dp))
			.clickable(onClick = onClick)
			.padding(horizontal = 12.dp, vertical = 5.dp),
	) {
		Text(
			text = label,
			color = if (selected) Color.White else Color(0xFFD0C9DF),
			fontSize = 12.sp,
			fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
		)
	}
}

@Composable
private fun CommentBlock(
	item: ThreadedCommentItem,
	accent: Color,
	isSpoilerRevealed: Boolean,
	onToggleSpoiler: () -> Unit,
	onUp: () -> Unit,
	onDown: () -> Unit,
	onReply: () -> Unit,
) {
	Column(modifier = Modifier.fillMaxWidth()) {
		Row(verticalAlignment = Alignment.CenterVertically) {
			Image(
				painter = painterResource(item.avatarRes),
				contentDescription = item.authorTag,
				contentScale = ContentScale.Crop,
				modifier = Modifier
					.size(30.dp)
					.clip(CircleShape)
					.border(1.dp, accent.copy(alpha = 0.4f), CircleShape),
			)
			Spacer(Modifier.width(9.dp))
			Text(
				text = item.authorTag,
				color = Color.White,
				fontSize = 13.sp,
				fontWeight = FontWeight.Bold,
			)
			Spacer(Modifier.width(8.dp))
			Text(
				text = item.timestamp,
				color = Color(0xFFA098B5),
				fontSize = 11.sp,
			)
		}
		Spacer(Modifier.height(6.dp))
		val hideText = item.isSpoiler && !isSpoilerRevealed
		Text(
			text = if (hideText) "Spoiler hidden — tap to reveal" else item.body,
			color = if (hideText) accent else Color(0xFFEDE8F5),
			fontSize = 13.5.sp,
			modifier = Modifier
				.fillMaxWidth()
				.let { if (item.isSpoiler) it.clickable(onClick = onToggleSpoiler) else it },
		)
		Spacer(Modifier.height(8.dp))
		Row(
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.spacedBy(16.dp),
		) {
			Row(
				modifier = Modifier.clickable(onClick = onUp),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(5.dp),
			) {
				Text("👍", fontSize = 13.sp)
				Text("${item.upVotes}", color = Color(0xFFD0C9DF), fontSize = 12.sp)
			}
			Row(
				modifier = Modifier.clickable(onClick = onDown),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(5.dp),
			) {
				Text("👎", fontSize = 13.sp)
				Text("${item.downVotes}", color = Color(0xFFD0C9DF), fontSize = 12.sp)
			}
			Text(
				text = "Reply",
				color = Color(0xFFD0C9DF),
				fontSize = 12.sp,
				fontWeight = FontWeight.SemiBold,
				modifier = Modifier.clickable(onClick = onReply),
			)
		}
	}
}
