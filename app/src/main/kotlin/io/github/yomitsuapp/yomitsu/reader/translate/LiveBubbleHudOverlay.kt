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
 * Floating top pill bar + active OCR processing spinner matching the v5.3.9 Live Bubble Translate
 * reference (`🌐 Japanese → English ▾  •  ● Auto OCR Active  ⚙`).
 */
@Composable
fun LiveBubbleHudOverlay(
	cfg: LiveBubbleSettings,
	isTranslating: Boolean,
	onOpenSettings: () -> Unit,
) {
	Box(modifier = Modifier.fillMaxSize()) {
		Surface(
			shape = RoundedCornerShape(999.dp),
			color = Color(0xE8161523),
			border = BorderStroke(1.dp, Color(0x558B5CF6)),
			shadowElevation = 10.dp,
			modifier = Modifier
				.align(Alignment.TopCenter)
				.padding(top = 64.dp, start = 16.dp, end = 16.dp)
				.clickable(onClick = onOpenSettings),
		) {
			Row(
				modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
				verticalAlignment = Alignment.CenterVertically,
				horizontalArrangement = Arrangement.spacedBy(8.dp),
			) {
				Text("🌐", fontSize = 13.sp)
				Text(
					text = "${cfg.sourceLanguage.displayName.substringBefore(' ')} → ${cfg.targetLanguage.displayName.substringBefore(' ')} ▾",
					color = Color.White,
					fontSize = 12.sp,
					fontWeight = FontWeight.SemiBold,
				)
				Box(
					modifier = Modifier
						.size(8.dp)
						.clip(CircleShape)
						.background(if (isTranslating) Color(0xFF38BDF8) else Color(0xFF2ECC71)),
				)
				Text(
					text = if (isTranslating) "Translating..." else "Auto OCR Active",
					color = if (isTranslating) Color(0xFF7DD3FC) else Color(0xFF86EFAC),
					fontSize = 11.5.sp,
					fontWeight = FontWeight.Medium,
				)
				Text("⚙", color = Color(0xFFC4B5FD), fontSize = 13.sp)
			}
		}

		if (isTranslating) {
			Surface(
				shape = RoundedCornerShape(14.dp),
				color = Color(0xE611101C),
				border = BorderStroke(1.dp, Color(0x6638BDF8)),
				shadowElevation = 14.dp,
				modifier = Modifier
					.align(Alignment.Center)
					.padding(16.dp),
			) {
				Row(
					modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
					verticalAlignment = Alignment.CenterVertically,
				) {
					CircularProgressIndicator(
						color = Color(0xFF38BDF8),
						strokeWidth = 2.5.dp,
						modifier = Modifier.size(18.dp),
					)
					Spacer(Modifier.width(10.dp))
					Text(
						text = "Translating speech bubbles…",
						color = Color.White,
						fontSize = 12.5.sp,
						fontWeight = FontWeight.Medium,
					)
				}
			}
		}
	}
}
