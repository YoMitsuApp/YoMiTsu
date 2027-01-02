/*
 * Adapted in part from https://github.com/kiritsuguxs/yomotsu (Apache License 2.0).
 * See NOTICE in the repository root for attribution details.
 */
package io.github.yomitsuapp.yomitsu.reader.translate

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Floating top pill HUD positioned cleanly below the Reader toolbar & chapter subtitle
 * (`statusBarsPadding() + 76.dp`), with explicit **ON/OFF** toggle and settings trigger.
 */
@Composable
fun LiveBubbleHudOverlay(
	cfg: LiveBubbleSettings,
	isTranslating: Boolean,
	onToggleOff: () -> Unit = {},
	onOpenSettings: () -> Unit,
) {
	Box(
		modifier = Modifier
			.fillMaxSize()
			.statusBarsPadding(),
	) {
		Surface(
			shape = RoundedCornerShape(999.dp),
			color = Color(0xEE161523),
			border = BorderStroke(1.dp, Color(0x668B5CF6)),
			shadowElevation = 10.dp,
			modifier = Modifier
				.align(Alignment.TopCenter)
				.padding(top = 74.dp, start = 16.dp, end = 16.dp)
				.clickable(onClick = onOpenSettings),
		) {
			Row(
				modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				Text("🌐", fontSize = 12.sp)
				Text(
					text = "${cfg.sourceLanguage.displayName.substringBefore(' ')} → ${cfg.targetLanguage.displayName.substringBefore(' ')}",
					color = Color.White,
					fontSize = 11.5.sp,
					fontWeight = FontWeight.SemiBold,
				)
				Box(
					modifier = Modifier
						.size(7.dp)
						.clip(CircleShape)
						.background(if (isTranslating) Color(0xFF38BDF8) else Color(0xFF2ECC71)),
				)
				Text(
					text = if (isTranslating) "Translating…" else "Active",
					color = if (isTranslating) Color(0xFF7DD3FC) else Color(0xFF86EFAC),
					fontSize = 11.sp,
					fontWeight = FontWeight.Medium,
				)
				Surface(
					shape = RoundedCornerShape(999.dp),
					color = Color(0x44EF4444),
					modifier = Modifier.clickable(onClick = onToggleOff),
				) {
					Text(
						text = "OFF",
						color = Color(0xFFFCA5A5),
						fontSize = 10.sp,
						fontWeight = FontWeight.Bold,
						modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
					)
				}
				Text("⚙", color = Color(0xFFC4B5FD), fontSize = 12.5.sp)
			}
		}

		if (isTranslating) {
			Surface(
				shape = RoundedCornerShape(12.dp),
				color = Color(0xE011101C),
				border = BorderStroke(1.dp, Color(0x5538BDF8)),
				shadowElevation = 8.dp,
				modifier = Modifier
					.align(Alignment.BottomCenter)
					.padding(bottom = 84.dp),
			) {
				Row(
					modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
					verticalAlignment = Alignment.CenterVertically,
				) {
					CircularProgressIndicator(
						color = Color(0xFF38BDF8),
						strokeWidth = 2.dp,
						modifier = Modifier.size(14.dp),
					)
					Spacer(Modifier.width(8.dp))
					Text(
						text = "Translating speech bubbles in background…",
						color = Color.White,
						fontSize = 11.5.sp,
						fontWeight = FontWeight.Medium,
					)
				}
			}
		}
	}
}
