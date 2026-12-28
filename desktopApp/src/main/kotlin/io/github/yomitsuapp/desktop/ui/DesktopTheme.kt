package io.github.yomitsuapp.desktop.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object YoMiTsuColors {
	val Obsidian = Color(0xFF07060E)
	val Midnight = Color(0xFF0D0D12)
	val Surface = Color(0xFF14111F)
	val Card = Color(0xFF181428)
	val CardElevated = Color(0xFF211B35)
	val Border = Color(0xFF2E264A)
	val Primary = Color(0xFF8B5CF6)
	val Secondary = Color(0xFFC4A7E7)
	val Sakura = Color(0xFFF472B6)
	val Cyan = Color(0xFF38BDF8)
	val Gold = Color(0xFFF5C542)
	val Emerald = Color(0xFF34D399)
	val TextPrimary = Color(0xFFF5F3FF)
	val TextSecondary = Color(0xFFB5A8D1)
	val TextMuted = Color(0xFF7D7298)
	val TelegramBlue = Color(0xFF2AABEE)
}

@Composable
fun YoMiTsuDesktopTheme(
	accentColor: Color = YoMiTsuColors.Primary,
	secondaryColor: Color = YoMiTsuColors.Secondary,
	content: @Composable () -> Unit,
) {
	val scheme = darkColorScheme(
		primary = accentColor,
		onPrimary = YoMiTsuColors.Obsidian,
		primaryContainer = accentColor.copy(alpha = 0.22f),
		onPrimaryContainer = YoMiTsuColors.TextPrimary,
		secondary = secondaryColor,
		onSecondary = YoMiTsuColors.Obsidian,
		secondaryContainer = YoMiTsuColors.CardElevated,
		onSecondaryContainer = YoMiTsuColors.TextPrimary,
		tertiary = YoMiTsuColors.Sakura,
		background = YoMiTsuColors.Obsidian,
		onBackground = YoMiTsuColors.TextPrimary,
		surface = YoMiTsuColors.Midnight,
		onSurface = YoMiTsuColors.TextPrimary,
		surfaceVariant = YoMiTsuColors.Card,
		onSurfaceVariant = YoMiTsuColors.TextSecondary,
		outline = YoMiTsuColors.Border,
		outlineVariant = YoMiTsuColors.Border.copy(alpha = 0.55f),
	)
	val typography = Typography(
		headlineLarge = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Black, color = YoMiTsuColors.TextPrimary, letterSpacing = (-0.5).sp),
		headlineMedium = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = YoMiTsuColors.TextPrimary),
		titleLarge = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = YoMiTsuColors.TextPrimary),
		titleMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = YoMiTsuColors.TextPrimary),
		bodyMedium = TextStyle(fontSize = 13.5.sp, fontWeight = FontWeight.Normal, color = YoMiTsuColors.TextSecondary, lineHeight = 19.sp),
		bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = YoMiTsuColors.TextMuted),
		labelLarge = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = YoMiTsuColors.TextPrimary),
		labelSmall = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = YoMiTsuColors.TextSecondary, letterSpacing = 0.6.sp),
	)
	MaterialTheme(
		colorScheme = scheme,
		typography = typography,
		content = content,
	)
}
