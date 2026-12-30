package io.github.yomitsuapp.yomitsu.main.ui.nav

import android.content.res.ColorStateList
import android.graphics.PorterDuff
import android.graphics.RectF
import android.widget.ImageView
import androidx.annotation.DrawableRes
import androidx.annotation.IdRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import io.github.yomitsuapp.yomitsu.core.prefs.NavigationStyle
import io.github.yomitsuapp.yomitsu.core.theme.PortalShape
import io.github.yomitsuapp.yomitsu.core.ui.theme.toComposeShape
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.github.yomitsuapp.yomitsu.R

data class FloatingNavBarItem(
	@IdRes val id: Int,
	@StringRes val titleRes: Int,
	@DrawableRes val icon: Int,
	val badgeCount: Int = 0,
)

data class FloatingNavBarColors(
	val container: Int,
	val selectedContainer: Int,
	val selectedContent: Int,
	val unselectedContent: Int,
)

// The M3 Expressive default spatial spring. Snappier than Compose's own default, and shared by the
// icon tint, the label expand and the sibling resize so they all move on one beat.
private val SpringFloat = spring<Float>(dampingRatio = 0.72f, stiffness = 420f)
private val SpringColor = spring<Color>(dampingRatio = 0.9f, stiffness = 380f)
private val SpringSize = spring<IntSize>(dampingRatio = 0.85f, stiffness = 400f)

@Composable
fun FloatingNavBar(
	items: List<FloatingNavBarItem>,
	selectedId: Int,
	showLabels: Boolean,
	colors: FloatingNavBarColors,
	onItemSelected: (Int) -> Unit,
	onItemReselected: (Int) -> Unit,
	modifier: Modifier = Modifier,
	showContinue: Boolean = false,
	onContinueClick: () -> Unit = {},
	navigationStyle: NavigationStyle = NavigationStyle.FLOATING_CAPSULE,
	accentColorHex: Long = 0xFF38BDF8,
	secondaryColorHex: Long = 0xFFF5C542,
	portalShape: PortalShape = PortalShape.CIRCLE,
	portalEmblemRes: Int = R.drawable.ic_emblem_main,
	onPortalSwitcherClick: (() -> Unit)? = null,
	onDiscussionClick: (() -> Unit)? = null,
	onAiClick: (() -> Unit)? = null,
	showAiButton: Boolean = true,
	onAddSourceClick: (() -> Unit)? = null,
	showAddSourceButton: Boolean = false,
	onAnchorBoundsChanged: ((pill: RectF, circle: RectF, portalX: Float) -> Unit)? = null,
) {
	if (items.isEmpty()) return
	val selectedTitle = stringResource(items.firstOrNull { it.id == selectedId }?.titleRes ?: items.first().titleRes)
	val labelStyle = MaterialTheme.typography.labelMedium
	val textMeasurer = rememberTextMeasurer()
	val density = LocalDensity.current
	val selectedLabelExtra = with(density) {
		textMeasurer.measure(text = selectedTitle, style = labelStyle).size.width.toDp()
	} + 6.dp

	val pillRectState = remember { mutableStateOf(RectF()) }
	val circleRectState = remember { mutableStateOf(RectF()) }
	val portalXState = remember { mutableFloatStateOf(0f) }

	fun emitBounds() {
		val p = pillRectState.value
		if (p.width() > 0f && p.height() > 0f) {
			val px = if (portalXState.floatValue > 0f) portalXState.floatValue else p.centerX()
			onAnchorBoundsChanged?.invoke(RectF(p), RectF(circleRectState.value), px)
		}
	}

	BoxWithConstraints(
		modifier = modifier.fillMaxWidth(),
		contentAlignment = Alignment.Center,
	) {
		val portalExtra = if (onPortalSwitcherClick != null) 50.dp else 0.dp
		val discussionExtra = if (onDiscussionClick != null) 56.dp else 0.dp
		val iconOnlyBarWidth = 12.dp + portalExtra +
			(44.dp * items.size) +
			(2.dp * (items.size - 1).coerceAtLeast(0))
		val continueWidth = if (onDiscussionClick == null && showContinue) 56.dp + 8.dp else 0.dp
		val availableBarWidth = (maxWidth - discussionExtra - continueWidth).coerceAtLeast(220.dp)
		val showSelectedLabel = showLabels &&
			iconOnlyBarWidth + selectedLabelExtra <= availableBarWidth

		Row(
			modifier = Modifier.wrapContentWidth(),
			horizontalArrangement = Arrangement.spacedBy(8.dp),
			verticalAlignment = Alignment.Bottom,
		) {
			FloatingNavItemsSurface(
				items = items,
				selectedId = selectedId,
				showSelectedLabel = showSelectedLabel,
				colors = colors,
				navigationStyle = navigationStyle,
				accentColorHex = accentColorHex,
				secondaryColorHex = secondaryColorHex,
				portalShape = portalShape,
				portalEmblemRes = portalEmblemRes,
				onPortalSwitcherClick = onPortalSwitcherClick,
				onItemSelected = onItemSelected,
				onItemReselected = onItemReselected,
				onPillBounds = { rect ->
					if (pillRectState.value != rect) {
						pillRectState.value = rect
						emitBounds()
					}
				},
				onPortalCenterX = { cx ->
					if (kotlin.math.abs(portalXState.floatValue - cx) > 0.5f) {
						portalXState.floatValue = cx
						emitBounds()
					}
				},
			)
			if (onDiscussionClick != null) {
				Column(
					horizontalAlignment = Alignment.CenterHorizontally,
					verticalArrangement = Arrangement.spacedBy(8.dp),
				) {
					if (showAddSourceButton && onAddSourceClick != null) {
						io.github.yomitsuapp.yomitsu.customsource.AddCustomSourceSquareButton(
							onClick = onAddSourceClick,
							accentColor = Color(secondaryColorHex),
							secondaryColor = Color(accentColorHex),
						)
					}
					if (showAiButton && onAiClick != null) {
						io.github.yomitsuapp.yomitsu.ai.YoMiTsuAiSquareButton(
							onClick = onAiClick,
							accentColor = Color(accentColorHex),
							secondaryColor = Color(secondaryColorHex),
						)
					}
					DetachedDiscussionButton(
						accent = Color(accentColorHex),
						secondary = Color(secondaryColorHex),
						onClick = onDiscussionClick,
						modifier = Modifier.onGloballyPositioned { coords ->
							val b = coords.boundsInWindow()
							val rect = RectF(b.left, b.top, b.right, b.bottom)
							if (circleRectState.value != rect) {
								circleRectState.value = rect
								emitBounds()
							}
						},
					)
				}
			} else {
				FloatingContinueVisibility(
					visible = showContinue,
					colors = colors,
					onContinueClick = onContinueClick,
				)
			}
		}
	}
}

@Composable
private fun FloatingNavItemsSurface(
	items: List<FloatingNavBarItem>,
	selectedId: Int,
	showSelectedLabel: Boolean,
	colors: FloatingNavBarColors,
	navigationStyle: NavigationStyle,
	accentColorHex: Long,
	secondaryColorHex: Long,
	portalShape: PortalShape,
	portalEmblemRes: Int,
	onPortalSwitcherClick: (() -> Unit)?,
	onItemSelected: (Int) -> Unit,
	onItemReselected: (Int) -> Unit,
	onPillBounds: (RectF) -> Unit,
	onPortalCenterX: (Float) -> Unit,
) {
	val accent = Color(accentColorHex)
	val secondary = Color(secondaryColorHex)
	val isFrosted = navigationStyle.isTranslucent
	val containerColor = if (isFrosted) {
		Color(0xFF0F111A).copy(alpha = 0.80f)
	} else {
		Color(0xFF0F111A).copy(alpha = 0.96f)
	}
	val borderColor = accent.copy(alpha = if (isFrosted) 0.52f else 0.68f)
	val splitIndex = items.size / 2
	Surface(
		modifier = Modifier
			.wrapContentWidth()
			.onGloballyPositioned { coords ->
				val b = coords.boundsInWindow()
				onPillBounds(RectF(b.left, b.top, b.right, b.bottom))
			}
			.border(1.dp, borderColor, RoundedCornerShape(28.dp)),
		shape = RoundedCornerShape(28.dp),
		color = containerColor,
		contentColor = Color(0xFFF3EFFA),
		shadowElevation = 12.dp,
	) {
		Row(
			modifier = Modifier
				.heightIn(min = 56.dp)
				.padding(horizontal = 8.dp, vertical = 5.dp)
				.animateContentSize(animationSpec = SpringSize),
			horizontalArrangement = Arrangement.spacedBy(2.dp),
			verticalAlignment = Alignment.CenterVertically,
		) {
			items.forEachIndexed { idx, item ->
				if (onPortalSwitcherClick != null && idx == splitIndex) {
					CenterPortalButton(
						accent = accent,
						secondary = secondary,
						portalShape = portalShape,
						emblemRes = portalEmblemRes,
						onClick = onPortalSwitcherClick,
						modifier = Modifier.onGloballyPositioned { coords ->
							val b = coords.boundsInWindow()
							onPortalCenterX((b.left + b.right) * 0.5f)
						},
					)
				}
				FloatingNavItem(
					item = item,
					selected = item.id == selectedId,
					showLabel = showSelectedLabel,
					colors = colors,
					accent = accent,
					secondary = secondary,
					onClick = {
						if (item.id == selectedId) {
							onItemReselected(item.id)
						} else {
							onItemSelected(item.id)
						}
					},
				)
			}
		}
	}
}

@Composable
private fun DetachedDiscussionButton(
	accent: Color,
	secondary: Color,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
) {
	Surface(
		onClick = onClick,
		shape = CircleShape,
		color = Color(0xFF0F111A).copy(alpha = 0.90f),
		contentColor = Color.White,
		shadowElevation = 12.dp,
		modifier = modifier
			.size(50.dp)
			.border(1.4.dp, accent.copy(alpha = 0.78f), CircleShape)
			.semantics {
				role = Role.Button
				contentDescription = "Open Panel Discussion"
			},
	) {
		Box(contentAlignment = Alignment.Center) {
			Icon(
				painter = painterResource(R.drawable.ic_discussion_bubble),
				contentDescription = "Discussion",
				tint = secondary,
				modifier = Modifier.size(23.dp),
			)
		}
	}
}

@Composable
private fun CenterPortalButton(
	accent: Color,
	secondary: Color,
	portalShape: PortalShape,
	emblemRes: Int,
	onClick: () -> Unit,
	modifier: Modifier = Modifier,
) {
	val infinite = rememberInfiniteTransition(label = "portalPulse")
	val angle by infinite.animateFloat(
		initialValue = 0f,
		targetValue = 360f,
		animationSpec = infiniteRepeatable(tween(6800, easing = LinearEasing), RepeatMode.Restart),
		label = "portalRotate",
	)
	val pulse by infinite.animateFloat(
		initialValue = 0.80f,
		targetValue = 1.0f,
		animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Reverse),
		label = "portalPulseAlpha",
	)
	val shape = remember(portalShape) { portalShape.toComposeShape() }
	Box(
		modifier = modifier
			.padding(horizontal = 3.dp)
			.size(48.dp)
			.clickable(onClick = onClick)
			.semantics {
				role = Role.Button
				contentDescription = "Open Sliding Portal"
			},
		contentAlignment = Alignment.Center,
	) {
		Canvas(modifier = Modifier.size(48.dp)) {
			if (portalShape == PortalShape.CIRCLE) {
				drawCircle(color = accent.copy(alpha = 0.22f * pulse), radius = size.minDimension / 2f)
				drawArc(
					color = accent.copy(alpha = 0.94f),
					startAngle = angle,
					sweepAngle = 210f,
					useCenter = false,
					style = Stroke(width = 3.5f),
				)
				drawArc(
					color = secondary.copy(alpha = 0.85f),
					startAngle = angle + 225f,
					sweepAngle = 100f,
					useCenter = false,
					style = Stroke(width = 2.6f),
				)
			} else {
				val sides = when (portalShape) {
					PortalShape.DIAMOND -> 4
					PortalShape.HEXAGON -> 6
					PortalShape.OCTAGON -> 8
					else -> 4
				}
				val rot = when (portalShape) {
					PortalShape.RECTANGLE -> PI / 4.0
					PortalShape.OCTAGON -> -PI / 8.0
					else -> -PI / 2.0
				}
				val p = Path()
				val cx = size.width / 2f
				val cy = size.height / 2f
				val r = size.minDimension / 2f - 1.5f
				for (i in 0 until sides) {
					val a = rot + (2.0 * PI * i / sides)
					val x = cx + (r * cos(a)).toFloat()
					val y = cy + (r * sin(a)).toFloat()
					if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
				}
				p.close()
				drawPath(p, color = accent.copy(alpha = 0.24f * pulse))
				drawPath(p, color = accent.copy(alpha = 0.95f), style = Stroke(width = 3.5f))
			}
		}
		Image(
			painter = painterResource(emblemRes),
			contentDescription = "Portal",
			contentScale = ContentScale.Crop,
			modifier = Modifier
				.size(37.dp)
				.clip(shape)
				.border(1.dp, secondary.copy(alpha = 0.65f), shape)
				.background(Color(0xFF0A0A12), shape),
		)
	}
}

@Composable
private fun FloatingContinueVisibility(
	visible: Boolean,
	colors: FloatingNavBarColors,
	onContinueClick: () -> Unit,
) {
	AnimatedVisibility(
		visible = visible,
		enter = fadeIn(animationSpec = SpringFloat) +
			expandHorizontally(animationSpec = SpringSize, expandFrom = Alignment.Start),
		exit = fadeOut(animationSpec = SpringFloat) +
			shrinkHorizontally(animationSpec = SpringSize, shrinkTowards = Alignment.Start),
	) {
		FloatingContinueButton(colors = colors, onClick = onContinueClick)
	}
}

@Composable
private fun FloatingContinueButton(
	colors: FloatingNavBarColors,
	onClick: () -> Unit,
) {
	val container by animateColorAsState(
		targetValue = Color(colors.selectedContainer),
		animationSpec = SpringColor,
		label = "continueContainer",
	)
	val content by animateColorAsState(
		targetValue = Color(colors.selectedContent),
		animationSpec = SpringColor,
		label = "continueContent",
	)
	val label = stringResource(R.string._continue)
	Surface(
		onClick = onClick,
		shape = CircleShape,
		color = container,
		contentColor = content,
		modifier = Modifier
			.size(56.dp)
			.semantics { contentDescription = label },
	) {
		Box(contentAlignment = Alignment.Center) {
			Icon(
				painter = painterResource(R.drawable.ic_read),
				contentDescription = null,
				tint = content,
				modifier = Modifier.size(24.dp),
			)
		}
	}
}

@Composable
private fun FloatingNavItem(
	item: FloatingNavBarItem,
	selected: Boolean,
	showLabel: Boolean,
	colors: FloatingNavBarColors,
	accent: Color = Color(0xFF38BDF8),
	secondary: Color = Color(0xFFF5C542),
	onClick: () -> Unit,
) {
	val container by animateColorAsState(
		targetValue = if (selected) accent.copy(alpha = 0.30f) else Color.Transparent,
		animationSpec = SpringColor,
		label = "navItemContainer",
	)
	val content by animateColorAsState(
		targetValue = if (selected) Color.White else secondary.copy(alpha = 0.85f),
		animationSpec = SpringColor,
		label = "navItemContent",
	)
	val title = stringResource(item.titleRes)
	val interactionSource = remember { MutableInteractionSource() }

	Box(
		modifier = Modifier
			.height(44.dp)
			.widthIn(min = 44.dp)
			.background(color = container, shape = CircleShape)
			.clickable(
				interactionSource = interactionSource,
				indication = null,
				onClick = onClick,
			)
			.semantics {
				this.selected = selected
				role = Role.Tab
				contentDescription = title
			},
		contentAlignment = Alignment.Center,
	) {
		Row(
			modifier = Modifier.padding(horizontal = 7.dp),
			verticalAlignment = Alignment.CenterVertically,
			horizontalArrangement = Arrangement.Center,
		) {
			BadgedBox(
				badge = {
					if (item.badgeCount > 0) {
						Badge { Text(text = if (item.badgeCount > 99) "99+" else item.badgeCount.toString()) }
					} else if (item.badgeCount < 0) {
						Badge()
					}
				},
			) {
				NavIcon(
					resId = item.icon,
					selected = selected,
					tint = content,
					modifier = Modifier.size(24.dp),
				)
			}
			AnimatedVisibility(
				visible = selected && showLabel,
				enter = expandHorizontally(animationSpec = SpringSize, expandFrom = Alignment.Start) +
					fadeIn(animationSpec = SpringFloat),
				exit = shrinkHorizontally(animationSpec = SpringSize, shrinkTowards = Alignment.Start) +
					fadeOut(animationSpec = SpringFloat),
			) {
				Text(
					text = title,
					color = content,
					style = MaterialTheme.typography.labelMedium.copy(fontSize = androidx.compose.ui.unit.TextUnit(11f, androidx.compose.ui.unit.TextUnitType.Sp)),
					maxLines = 1,
					// The badge hangs off the icon without taking up any room of its own, so a wide one needs the gap
						modifier = Modifier.padding(
							start = when {
								item.badgeCount > 99 -> 22.dp
								item.badgeCount > 9 -> 16.dp
								else -> 8.dp
							},
						),
				)
			}
		}
	}
}

private val StateChecked = intArrayOf(android.R.attr.state_checked)
private val StateUnchecked = intArrayOf(-android.R.attr.state_checked)

/**
 * Hosts a real [ImageView] so the nav icons' `<animated-selector>` transitions actually run.
 * Painting an AnimatedVectorDrawable through a Compose Painter does not reliably drive the platform
 * animator; an ImageView does, because that is the path the native BottomNavigationView uses.
 * [selected] drives the drawable state, which is what triggers the morph between the two items.
 */
@Composable
private fun NavIcon(
	@DrawableRes resId: Int,
	selected: Boolean,
	tint: Color,
	modifier: Modifier = Modifier,
) {
	AndroidView(
		modifier = modifier,
		factory = { ctx ->
			ImageView(ctx).apply {
				scaleType = ImageView.ScaleType.FIT_CENTER
				setImageResource(resId)
				// Prime the state without a transition, so the morph does not fire on first paint.
				setImageState(IntArray(0), false)
				jumpDrawablesToCurrentState()
			}
		},
		update = { imageView ->
			val targetResId = when {
				resId == R.drawable.ic_explore_selector && selected -> R.drawable.ic_explore_checked
				resId == R.drawable.ic_explore_selector -> R.drawable.ic_explore_normal
				else -> resId
			}
			val resourceChanged = imageView.tag != targetResId
			if (resourceChanged) {
				imageView.setImageResource(targetResId)
				imageView.tag = targetResId
			}
			if (resourceChanged || imageView.isSelected != selected) {
				imageView.isSelected = selected
				imageView.isActivated = selected
				imageView.setImageState(if (selected) StateChecked else StateUnchecked, false)
			}
			val tintColor = tint.toArgb()
			imageView.imageTintList = ColorStateList.valueOf(tintColor)
			imageView.drawable?.mutate()?.setTint(tintColor)
			imageView.setColorFilter(tintColor, PorterDuff.Mode.SRC_IN)
		},
	)
}
