package io.github.yomitsuapp.yomitsu.core.startup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.github.yomitsuapp.yomitsu.core.icons.AppIconEntry
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Independent cold-start App Icon Splash overlay controlled solely by `enable_app_icon_splash`.
 * Completely decoupled from `enable_cyber_cat_splash` ([StartupAnimationOverlay]).
 */
@Composable
fun AppIconSplashOverlay(
	icon: AppIconEntry,
	reduceMotion: Boolean = false,
	onFirstFrameDrawn: () -> Unit = {},
	onFinished: () -> Unit,
) {
	val scope = rememberCoroutineScope()
	val scale = remember(icon.id) { Animatable(if (reduceMotion) 1f else 0.90f) }
	val alpha = remember(icon.id) { Animatable(1f) }
	var finished by remember(icon.id) { mutableStateOf(false) }
	var signaled by remember(icon.id) { mutableStateOf(false) }

	LaunchedEffect(icon.id) {
		if (!reduceMotion) {
			scale.animateTo(1f, animationSpec = tween(220, easing = FastOutSlowInEasing))
			delay(420L)
		} else {
			delay(280L)
		}
		if (!finished) {
			finished = true
			alpha.animateTo(0f, animationSpec = tween(140, easing = LinearEasing))
			onFinished()
		}
	}

	Box(
		modifier = Modifier
			.fillMaxSize()
			.alpha(alpha.value)
			.background(Color(0xFF07060E))
			.onGloballyPositioned {
				if (!signaled) {
					signaled = true
					onFirstFrameDrawn()
				}
			}
			.clickable(
				interactionSource = remember { MutableInteractionSource() },
				indication = null,
			) {
				if (!finished) {
					finished = true
					scope.launch {
						alpha.animateTo(0f, animationSpec = tween(100, easing = LinearEasing))
						onFinished()
					}
				}
			},
		contentAlignment = Alignment.Center,
	) {
		Image(
			painter = painterResource(icon.previewRes),
			contentDescription = icon.title,
			contentScale = ContentScale.Crop,
			modifier = Modifier
				.size(132.dp)
				.graphicsLayer {
					scaleX = scale.value
					scaleY = scale.value
				}
				.clip(RoundedCornerShape(30.dp)),
		)
	}
}
