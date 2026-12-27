package io.github.yomitsuapp.yomitsu.settings.appearance

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dagger.hilt.android.AndroidEntryPoint
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.theme.BrandThemeManager
import io.github.yomitsuapp.yomitsu.core.theme.PortalShape
import io.github.yomitsuapp.yomitsu.core.ui.theme.GlassCard
import io.github.yomitsuapp.yomitsu.core.ui.theme.GlassIllustrationBackground
import io.github.yomitsuapp.yomitsu.core.ui.theme.toComposeShape
import javax.inject.Inject
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Glassmorphic Brand Color, Multi-Color Logo & Portal Shape Customizer.
 * Allows selecting one of 5 Portal button shapes (Circle, Rectangle, Diamond, Hexagon, Octagon)
 * and customizing primary/secondary logo colors per panel via curated presets or live RGB/Hex pickers.
 */
@AndroidEntryPoint
class BrandCustomizerActivity : AppCompatActivity() {

	@Inject
	lateinit var brandThemeManager: BrandThemeManager

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		setContent {
			BrandCustomizerScreen(
				brandThemeManager = brandThemeManager,
				onBack = { finish() },
			)
		}
	}
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrandCustomizerScreen(
	brandThemeManager: BrandThemeManager,
	onBack: () -> Unit,
) {
	val portalShape by brandThemeManager.portalShape.collectAsState()
	val themeVersion by brandThemeManager.themeVersion.collectAsState()
	var selectedPanelId by remember { mutableStateOf(BrandThemeManager.PANEL_MAIN) }
	val palette = remember(selectedPanelId, themeVersion) {
		brandThemeManager.getPanelPalette(selectedPanelId)
	}
	var primaryR by remember(selectedPanelId, themeVersion) { mutableFloatStateOf(((palette.primaryHex shr 16) and 0xFF).toFloat()) }
	var primaryG by remember(selectedPanelId, themeVersion) { mutableFloatStateOf(((palette.primaryHex shr 8) and 0xFF).toFloat()) }
	var primaryB by remember(selectedPanelId, themeVersion) { mutableFloatStateOf((palette.primaryHex and 0xFF).toFloat()) }
	var hexInput by remember(selectedPanelId, themeVersion) {
		mutableStateOf(String.format("#%06X", palette.primaryHex and 0xFFFFFF))
	}

	val livePrimaryHex = (0xFFL shl 24) or
		(primaryR.toLong().coerceIn(0, 255) shl 16) or
		(primaryG.toLong().coerceIn(0, 255) shl 8) or
		primaryB.toLong().coerceIn(0, 255)
	val liveAccent = Color(livePrimaryHex)
	val secondaryColor = Color(palette.secondaryHex)
	val illustrationRes = remember(selectedPanelId, themeVersion) {
		brandThemeManager.getIllustrationForPanel(selectedPanelId)
	}

	GlassIllustrationBackground(
		illustrationRes = illustrationRes,
		accentColor = liveAccent,
		scrimAlpha = 0.78f,
	) {
		Column(modifier = Modifier.fillMaxSize()) {
			TopAppBar(
				title = {
					Column {
						Text("Logo & Brand Studio", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
						Text("Portal Shape • Multi-Color Palettes • RGB/Hex", color = secondaryColor, fontSize = 11.sp)
					}
				},
				navigationIcon = {
					IconButton(onClick = onBack) {
						Icon(painterResource(R.drawable.ic_text_back), contentDescription = "Back", tint = Color.White)
					}
				},
				colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
			)

			Column(
				modifier = Modifier
					.fillMaxSize()
					.verticalScroll(rememberScrollState())
					.padding(horizontal = 16.dp, vertical = 8.dp),
				verticalArrangement = Arrangement.spacedBy(14.dp),
			) {
				// Portal Shape Selector
				GlassCard(accentColor = liveAccent) {
					Text("Portal Button Shape", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
					Spacer(Modifier.height(4.dp))
					Text("Updates the center Portal anchor across Main Panel & all 7 Worlds.", color = Color(0xFFC8C1D8), fontSize = 11.sp)
					Spacer(Modifier.height(12.dp))
					Row(
						modifier = Modifier
							.fillMaxWidth()
							.horizontalScroll(rememberScrollState()),
						horizontalArrangement = Arrangement.spacedBy(10.dp),
					) {
						PortalShape.entries.forEach { shape ->
							val selected = portalShape == shape
							Column(
								modifier = Modifier
									.clip(RoundedCornerShape(14.dp))
									.background(if (selected) liveAccent.copy(alpha = 0.24f) else Color(0x66121420))
									.border(
										1.2.dp,
										if (selected) liveAccent else Color.White.copy(alpha = 0.16f),
										RoundedCornerShape(14.dp),
									)
									.clickable { brandThemeManager.setPortalShape(shape) }
									.padding(horizontal = 12.dp, vertical = 10.dp),
								horizontalAlignment = Alignment.CenterHorizontally,
							) {
								Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
									Canvas(modifier = Modifier.size(40.dp)) {
										if (shape == PortalShape.CIRCLE) {
											drawCircle(liveAccent.copy(alpha = 0.25f))
											drawCircle(liveAccent, style = Stroke(3f))
										} else {
											val sides = when (shape) {
												PortalShape.HEXAGON -> 6
												PortalShape.OCTAGON -> 8
												else -> 4
											}
											val rot = when (shape) {
												PortalShape.RECTANGLE -> PI / 4.0
												PortalShape.OCTAGON -> -PI / 8.0
												else -> -PI / 2.0
											}
											val p = Path()
											val r = size.minDimension / 2f - 2f
											val cx = size.width / 2f
											val cy = size.height / 2f
											for (i in 0 until sides) {
												val a = rot + (2.0 * PI * i / sides)
												val x = cx + (r * cos(a)).toFloat()
												val y = cy + (r * sin(a)).toFloat()
												if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
											}
											p.close()
											drawPath(p, liveAccent.copy(alpha = 0.25f))
											drawPath(p, liveAccent, style = Stroke(3f))
										}
									}
									Image(
										painter = painterResource(R.drawable.ic_emblem_main),
										contentDescription = shape.label,
										modifier = Modifier
											.size(26.dp)
											.clip(shape.toComposeShape()),
										contentScale = ContentScale.Crop,
									)
								}
								Spacer(Modifier.height(6.dp))
								Text(
									text = shape.label.substringBefore(" "),
									color = if (selected) Color.White else Color(0xFFD0C9DF),
									fontSize = 11.sp,
									fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
								)
							}
						}
					}
				}

				// Panel Selector Chips
				GlassCard(accentColor = liveAccent) {
					Text("Customize Panel Logo & Palette", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
					Spacer(Modifier.height(8.dp))
					Row(
						modifier = Modifier
							.fillMaxWidth()
							.horizontalScroll(rememberScrollState()),
						horizontalArrangement = Arrangement.spacedBy(8.dp),
					) {
						BrandThemeManager.ALL_PANEL_IDS.forEach { panelId ->
							val active = panelId == selectedPanelId
							val label = BrandThemeManager.displayNameFor(panelId).removePrefix("YoMiTsu ")
							Box(
								modifier = Modifier
									.clip(CircleShape)
									.background(if (active) liveAccent.copy(alpha = 0.28f) else Color(0x66121420))
									.border(1.dp, if (active) liveAccent else Color.White.copy(alpha = 0.2f), CircleShape)
									.clickable { selectedPanelId = panelId }
									.padding(horizontal = 12.dp, vertical = 7.dp),
							) {
								Text(label, color = Color.White, fontSize = 11.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
							}
						}
					}
					Spacer(Modifier.height(12.dp))
					Text("Curated Multi-Color Presets", color = secondaryColor, fontSize = 11.sp, fontWeight = FontWeight.Bold)
					Spacer(Modifier.height(8.dp))
					Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
						BrandThemeManager.PRESETS.chunked(2).forEach { rowPresets ->
							Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
								rowPresets.forEach { preset ->
									Row(
										modifier = Modifier
											.weight(1f)
											.clip(RoundedCornerShape(12.dp))
											.background(Color(0x8010121D))
											.border(1.dp, Color(preset.palette.primaryHex).copy(alpha = 0.55f), RoundedCornerShape(12.dp))
											.clickable {
												brandThemeManager.setPanelPalette(
													selectedPanelId,
													preset.palette.primaryHex,
													preset.palette.secondaryHex,
													preset.palette.bgTopHex,
												)
											}
											.padding(8.dp),
										verticalAlignment = Alignment.CenterVertically,
									) {
										Box(
											modifier = Modifier
												.size(16.dp)
												.clip(CircleShape)
												.background(Color(preset.palette.primaryHex)),
										)
										Spacer(Modifier.width(4.dp))
										Box(
											modifier = Modifier
												.size(12.dp)
												.clip(CircleShape)
												.background(Color(preset.palette.secondaryHex)),
										)
										Spacer(Modifier.width(6.dp))
										Text(preset.label.substringBefore(" &"), color = Color.White, fontSize = 10.sp, maxLines = 1)
									}
								}
							}
						}
					}
				}

				// RGB + Hex Live Picker
				GlassCard(accentColor = liveAccent) {
					Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
						Box(
							modifier = Modifier
								.size(34.dp)
								.clip(RoundedCornerShape(10.dp))
								.background(liveAccent)
								.border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(10.dp)),
						)
						Spacer(Modifier.width(10.dp))
						Column(modifier = Modifier.weight(1f)) {
							Text("Custom RGB / Hex Color", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
							Text(BrandThemeManager.displayNameFor(selectedPanelId), color = Color(0xFFC8C1D8), fontSize = 11.sp)
						}
					}
					Spacer(Modifier.height(10.dp))
					OutlinedTextField(
						value = hexInput,
						onValueChange = { raw ->
							hexInput = raw
							val cleaned = raw.trim().removePrefix("#")
							if (cleaned.length == 6) {
								cleaned.toLongOrNull(16)?.let { rgb ->
									primaryR = ((rgb shr 16) and 0xFF).toFloat()
									primaryG = ((rgb shr 8) and 0xFF).toFloat()
									primaryB = (rgb and 0xFF).toFloat()
								}
							}
						},
						label = { Text("Hex (e.g. #F5C542)", color = Color(0xFFC8C1D8)) },
						singleLine = true,
						colors = OutlinedTextFieldDefaults.colors(
							focusedTextColor = Color.White,
							unfocusedTextColor = Color.White,
							focusedBorderColor = liveAccent,
							unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
						),
						modifier = Modifier.fillMaxWidth(),
					)
					Spacer(Modifier.height(8.dp))
					ColorSliderRow("R", primaryR, Color(0xFFFF4D5E)) {
						primaryR = it
						hexInput = String.format("#%02X%02X%02X", primaryR.toInt(), primaryG.toInt(), primaryB.toInt())
					}
					ColorSliderRow("G", primaryG, Color(0xFF2ECC71)) {
						primaryG = it
						hexInput = String.format("#%02X%02X%02X", primaryR.toInt(), primaryG.toInt(), primaryB.toInt())
					}
					ColorSliderRow("B", primaryB, Color(0xFF38BDF8)) {
						primaryB = it
						hexInput = String.format("#%02X%02X%02X", primaryR.toInt(), primaryG.toInt(), primaryB.toInt())
					}
					Spacer(Modifier.height(8.dp))
					Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
						Button(
							onClick = {
								brandThemeManager.setPanelPalette(selectedPanelId, livePrimaryHex, palette.secondaryHex)
							},
							shape = RoundedCornerShape(14.dp),
							colors = ButtonDefaults.buttonColors(containerColor = liveAccent, contentColor = Color(0xFF0A0A10)),
							modifier = Modifier.weight(1f),
						) {
							Text("Apply Color", fontWeight = FontWeight.Bold)
						}
						TextButton(
							onClick = { brandThemeManager.resetPanelPalette(selectedPanelId) },
						) {
							Text("Reset Panel", color = Color(0xFFD0C9DF))
						}
					}
				}

				if (selectedPanelId == BrandThemeManager.PANEL_MAIN) {
					GlassCard(accentColor = liveAccent) {
						Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
							Column(modifier = Modifier.weight(1f)) {
								Text("Main Panel Backdrop Art", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
								Text("Cycle through the 7 high-res character illustrations.", color = Color(0xFFC8C1D8), fontSize = 11.sp)
							}
							Button(
								onClick = { brandThemeManager.cycleMainBackdrop() },
								shape = RoundedCornerShape(12.dp),
								colors = ButtonDefaults.buttonColors(containerColor = secondaryColor, contentColor = Color(0xFF0A0A10)),
							) {
								Text("Next Art", fontWeight = FontWeight.Bold, fontSize = 12.sp)
							}
						}
					}
				}

				Spacer(Modifier.height(20.dp))
			}
		}
	}
}

@Composable
private fun ColorSliderRow(label: String, value: Float, tint: Color, onChange: (Float) -> Unit) {
	Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
		Text(label, color = tint, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.width(18.dp))
		Slider(
			value = value,
			onValueChange = onChange,
			valueRange = 0f..255f,
			colors = SliderDefaults.colors(thumbColor = tint, activeTrackColor = tint),
			modifier = Modifier.weight(1f),
		)
		Text(value.toInt().toString(), color = Color.White, fontSize = 11.sp, modifier = Modifier.width(28.dp))
	}
}
