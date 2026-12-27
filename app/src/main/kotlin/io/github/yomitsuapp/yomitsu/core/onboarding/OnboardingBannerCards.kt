package io.github.yomitsuapp.yomitsu.core.onboarding

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.yomitsuapp.yomitsu.BuildConfig
import io.github.yomitsuapp.yomitsu.R

/**
 * One-time game-style illustrated welcome & username setup card shown only on first launch.
 * Dismissing sets `onboarding_global_completed = true` permanently.
 */
@Composable
fun GlobalOnboardingOverlay(
	initialUsername: String = "",
	onStartExploring: (username: String?) -> Unit,
	onSkipAsGuest: () -> Unit,
) {
	var username by remember { mutableStateOf(initialUsername) }
	val accent = Color(0xFF38BDF8)
	val gold = Color(0xFFF5C542)

	Box(
		modifier = Modifier
			.fillMaxSize()
			.background(Color(0xD806070D))
			.clickable(enabled = false) {},
		contentAlignment = Alignment.Center,
	) {
		Box(
			modifier = Modifier
				.fillMaxWidth()
				.padding(horizontal = 18.dp, vertical = 24.dp)
				.clip(RoundedCornerShape(28.dp))
				.background(Color(0xFF0C0D16))
				.border(1.5.dp, Brush.linearGradient(listOf(accent, gold)), RoundedCornerShape(28.dp)),
		) {
			Image(
				painter = painterResource(R.drawable.portal_yomitsu_tracker),
				contentDescription = null,
				contentScale = ContentScale.Crop,
				alpha = 0.28f,
				modifier = Modifier.matchParentSize(),
			)
			Box(
				modifier = Modifier
					.matchParentSize()
					.background(
						Brush.verticalGradient(
							colors = listOf(
								Color(0xAA0C0F1C),
								Color(0xDD0A0B14),
								Color(0xF508080F),
							),
						),
					),
			)
			Column(
				modifier = Modifier
					.fillMaxWidth()
					.verticalScroll(rememberScrollState())
					.padding(20.dp),
				verticalArrangement = Arrangement.spacedBy(12.dp),
			) {
				Row(verticalAlignment = Alignment.CenterVertically) {
					Image(
						painter = painterResource(R.drawable.ic_emblem_main),
						contentDescription = "YoMiTsu",
						modifier = Modifier
							.size(54.dp)
							.clip(RoundedCornerShape(16.dp)),
					)
					Spacer(Modifier.width(12.dp))
					Column(modifier = Modifier.weight(1f)) {
						Box(
							modifier = Modifier
								.clip(CircleShape)
								.background(gold.copy(alpha = 0.18f))
								.border(1.dp, gold.copy(alpha = 0.65f), CircleShape)
								.padding(horizontal = 8.dp, vertical = 2.dp),
						) {
							Text(
								text = "WELCOME • v${BuildConfig.VERSION_NAME}",
								color = gold,
								fontSize = 10.sp,
								fontWeight = FontWeight.ExtraBold,
								letterSpacing = 1.sp,
							)
						}
						Spacer(Modifier.height(3.dp))
						Text(
							text = "YoMiTsu Multi-World",
							color = Color.White,
							fontSize = 21.sp,
							fontWeight = FontWeight.ExtraBold,
						)
						Text(
							text = "Read • Watch • Track • Live Chat",
							color = Color(0xFFD0C9DF),
							fontSize = 11.sp,
						)
					}
				}

				// Quick visual guide pills
				Column(
					modifier = Modifier
						.fillMaxWidth()
						.clip(RoundedCornerShape(18.dp))
						.background(Color(0x99111424))
						.border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
						.padding(12.dp),
					verticalArrangement = Arrangement.spacedBy(8.dp),
				) {
					GuideRow("🧭", "Top Bar & Scoped Search", "Panel logo + title detached from fast search.", accent)
					GuideRow("🌀", "Center Portal Anchor", "Switch between 7 isolated worlds anytime.", gold)
					GuideRow("☰", "Hamburger & 3-Dot Menus", "Glass cards for View, Sort, Incognito & Settings.", Color(0xFF9D4EDD))
					GuideRow("💬", "Live Matrix Discussion", "Public rooms + private invite-only DMs.", Color(0xFF2ECC71))
				}

				OutlinedTextField(
					value = username,
					onValueChange = { if (it.length <= 28) username = it },
					label = { Text("Username / Matrix Handle (Optional)", color = Color(0xFFC8C1D8), fontSize = 12.sp) },
					placeholder = { Text("e.g. ShadowReader", color = Color(0xFF8C86A0), fontSize = 13.sp) },
					singleLine = true,
					shape = RoundedCornerShape(14.dp),
					colors = OutlinedTextFieldDefaults.colors(
						focusedTextColor = Color.White,
						unfocusedTextColor = Color.White,
						focusedContainerColor = Color(0xB30F1220),
						unfocusedContainerColor = Color(0x990F1220),
						focusedBorderColor = accent,
						unfocusedBorderColor = Color.White.copy(alpha = 0.22f),
					),
					modifier = Modifier.fillMaxWidth(),
				)

				Row(
					modifier = Modifier.fillMaxWidth(),
					horizontalArrangement = Arrangement.spacedBy(10.dp),
					verticalAlignment = Alignment.CenterVertically,
				) {
					Box(
						modifier = Modifier
							.clip(RoundedCornerShape(14.dp))
							.background(Color(0x99161828))
							.border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
							.clickable { onSkipAsGuest() }
							.padding(horizontal = 16.dp, vertical = 12.dp),
						contentAlignment = Alignment.Center,
					) {
						Text("Skip (Guest)", color = Color(0xFFD0C9DF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
					}
					Button(
						onClick = { onStartExploring(username.trim().takeIf { it.isNotEmpty() }) },
						shape = RoundedCornerShape(14.dp),
						colors = ButtonDefaults.buttonColors(
							containerColor = accent,
							contentColor = Color(0xFF0A0A12),
						),
						modifier = Modifier.weight(1f).height(44.dp),
					) {
						Text("Start Exploring", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
					}
				}
			}
		}
	}
}

@Composable
private fun GuideRow(badge: String, title: String, subtitle: String, tint: Color) {
	Row(verticalAlignment = Alignment.CenterVertically) {
		Box(
			modifier = Modifier
				.size(30.dp)
				.clip(RoundedCornerShape(10.dp))
				.background(tint.copy(alpha = 0.20f))
				.border(1.dp, tint.copy(alpha = 0.6f), RoundedCornerShape(10.dp)),
			contentAlignment = Alignment.Center,
		) {
			Text(badge, fontSize = 14.sp)
		}
		Spacer(Modifier.width(10.dp))
		Column(modifier = Modifier.weight(1f)) {
			Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
			Text(subtitle, color = Color(0xFFC8C1D8), fontSize = 10.sp)
		}
	}
}

/**
 * Compact one-time game-style illustrated banner card introducing a World Panel's unique tools.
 */
@Composable
fun PanelOnboardingBanner(
	title: String,
	subtitle: String,
	tips: List<String>,
	@DrawableRes illustrationRes: Int,
	accentHex: Long,
	secondaryHex: Long,
	onDismiss: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val accent = Color(accentHex)
	val secondary = Color(secondaryHex)
	Box(
		modifier = modifier
			.fillMaxWidth()
			.padding(horizontal = 14.dp, vertical = 8.dp)
			.clip(RoundedCornerShape(22.dp))
			.background(Color(0xFF0C0E18))
			.border(1.3.dp, accent.copy(alpha = 0.72f), RoundedCornerShape(22.dp)),
	) {
		Image(
			painter = painterResource(illustrationRes),
			contentDescription = null,
			contentScale = ContentScale.Crop,
			alpha = 0.30f,
			modifier = Modifier.matchParentSize(),
		)
		Box(
			modifier = Modifier
				.matchParentSize()
				.background(
					Brush.horizontalGradient(
						colors = listOf(Color(0xEA0B0D16), Color(0xBF0B0D16)),
					),
				),
		)
		Column(
			modifier = Modifier
				.fillMaxWidth()
				.padding(14.dp),
			verticalArrangement = Arrangement.spacedBy(8.dp),
		) {
			Row(verticalAlignment = Alignment.CenterVertically) {
				Column(modifier = Modifier.weight(1f)) {
					Text(
						text = "FIRST VISIT • $title",
						color = secondary,
						fontSize = 10.sp,
						fontWeight = FontWeight.ExtraBold,
						letterSpacing = 1.sp,
					)
					Text(
						text = subtitle,
						color = Color.White,
						fontSize = 13.sp,
						fontWeight = FontWeight.Bold,
					)
				}
				Box(
					modifier = Modifier
						.clip(CircleShape)
						.background(accent)
						.clickable(onClick = onDismiss)
						.padding(horizontal = 14.dp, vertical = 7.dp),
				) {
					Text("Got It", color = Color(0xFF0A0A10), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
				}
			}
			tips.forEach { tip ->
				Text(
					text = "• $tip",
					color = Color(0xFFDCD5EB),
					fontSize = 11.sp,
				)
			}
		}
	}
}
