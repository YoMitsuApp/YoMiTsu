package io.github.yomitsuapp.yomitsu.main.ui.portal

import android.animation.ArgbEvaluator
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.DrawableRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.CompositePageTransformer
import androidx.viewpager2.widget.MarginPageTransformer
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import dagger.hilt.android.AndroidEntryPoint
import io.github.yomitsuapp.yomitsu.BuildConfig
import io.github.yomitsuapp.yomitsu.R
import io.github.yomitsuapp.yomitsu.core.nav.AppRouter
import io.github.yomitsuapp.yomitsu.core.db.MangaDatabase
import io.github.yomitsuapp.yomitsu.core.model.MediaWorld
import io.github.yomitsuapp.yomitsu.core.model.PortalWorld
import io.github.yomitsuapp.yomitsu.core.prefs.MediaPanelStore
import io.github.yomitsuapp.yomitsu.core.theme.BrandThemeManager
import io.github.yomitsuapp.yomitsu.scrobbling.common.ui.unified.UnifiedScrobblingActivity
import io.github.yomitsuapp.yomitsu.settings.SettingsActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.math.abs

private data class PortalCardEntry(
	val id: String,
	val title: String,
	val badge: String,
	val description: String,
	val accentHex: Long,
	val secondaryHex: Long,
	val bgTopHex: Long,
	val bgBottomHex: Long,
	@DrawableRes val illustrationRes: Int,
	@DrawableRes val emblemRes: Int,
	val enterButtonLabel: String,
	val portalWorld: PortalWorld?, // null represents the YoMiTsu Main Panel self-replacement card
	val isMainReplacement: Boolean = false,
)

/**
 * Full-screen horizontal sliding Portal powered by `ViewPager2` with full-bleed high-resolution
 * character illustrations, scale + parallax `PageTransformer`, animated neon edge glow,
 * dynamic `ArgbEvaluator` background morphing, and context-aware self-replacement of the active
 * world card with **`YoMiTsu Main Panel`**.
 */
@AndroidEntryPoint
class PortalOverlayActivity : AppCompatActivity() {

	@Inject
	lateinit var mediaPanelStore: MediaPanelStore

	@Inject
	lateinit var brandThemeManager: BrandThemeManager

	@Inject
	lateinit var db: MangaDatabase

	private val evaluator = ArgbEvaluator()
	private lateinit var backdropDrawable: GradientDrawable
	private lateinit var cards: List<PortalCardEntry>
	private val historyCounts = mutableMapOf<String, Int>()
	private lateinit var rootBackdrop: FrameLayout
	private lateinit var pager: ViewPager2
	private lateinit var dotContainer: LinearLayout
	private lateinit var adapter: WorldCarouselAdapter

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		WindowCompat.setDecorFitsSystemWindows(window, false)
		val density = resources.displayMetrics.density
		fun dp(v: Int): Int = (v * density).toInt()

		val fromTracker = intent.getBooleanExtra(EXTRA_FROM_TRACKER, false)
		val activeWorld = mediaPanelStore.activeWorld.value
		cards = buildCardList(activeWorld, fromTracker)

		rootBackdrop = FrameLayout(this).apply {
			layoutParams = ViewGroup.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT,
			)
		}
		backdropDrawable = GradientDrawable(
			GradientDrawable.Orientation.TOP_BOTTOM,
			intArrayOf(Color.BLACK, Color.BLACK, Color.BLACK),
		)
		rootBackdrop.background = backdropDrawable

		val contentCol = LinearLayout(this).apply {
			orientation = LinearLayout.VERTICAL
			gravity = Gravity.CENTER_HORIZONTAL
			layoutParams = FrameLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT,
			)
		}

		ViewCompat.setOnApplyWindowInsetsListener(contentCol) { v, insets ->
			val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
			v.setPadding(bars.left, bars.top + dp(10), bars.right, bars.bottom + dp(16))
			insets
		}

		// Header row
		val headerRow = LinearLayout(this).apply {
			orientation = LinearLayout.HORIZONTAL
			gravity = Gravity.CENTER_VERTICAL
			setPadding(dp(20), dp(8), dp(20), dp(8))
			layoutParams = LinearLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.WRAP_CONTENT,
			)
		}
		val titleCol = LinearLayout(this).apply {
			orientation = LinearLayout.VERTICAL
			layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
		}
		titleCol.addView(
			TextView(this).apply {
				text = "YOMITSU PORTAL • v${BuildConfig.VERSION_NAME}"
				textSize = 11f
				letterSpacing = 0.14f
				setTextColor(Color.parseColor("#F5C542"))
				setTypeface(typeface, Typeface.BOLD)
			},
		)
		titleCol.addView(
			TextView(this).apply {
				text = if (activeWorld == null && !fromTracker) "Choose Your World" else "Switch World or Return Home"
				textSize = 21f
				setTextColor(Color.WHITE)
				setTypeface(typeface, Typeface.BOLD)
			},
		)
		headerRow.addView(titleCol)

		val closeBtn = ImageView(this).apply {
			setImageResource(R.drawable.ic_cross)
			setColorFilter(Color.WHITE)
			setPadding(dp(10), dp(10), dp(10), dp(10))
			background = GradientDrawable().apply {
				shape = GradientDrawable.OVAL
				setColor(Color.parseColor("#B3121420"))
				setStroke(dp(1), Color.parseColor("#38BDF8"))
			}
			layoutParams = LinearLayout.LayoutParams(dp(40), dp(40))
			setOnClickListener { finishWithFade() }
		}
		headerRow.addView(closeBtn)
		contentCol.addView(headerRow)

		// ViewPager2 across all 7 illustrated cards with symmetric 16dp gap (never sticks on left edge)
		pager = ViewPager2(this).apply {
			layoutParams = LinearLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				0,
				1f,
			)
			offscreenPageLimit = 3
			clipToPadding = false
			clipChildren = false
			val rv = getChildAt(0) as? RecyclerView
			rv?.setPadding(dp(34), dp(8), dp(34), dp(12))
			rv?.clipToPadding = false
			rv?.overScrollMode = View.OVER_SCROLL_NEVER
		}

		adapter = WorldCarouselAdapter(
			cards = cards,
			counts = historyCounts,
			initialComic18Plus = mediaPanelStore.comicShow18Plus.value,
			onComic18PlusChange = { mediaPanelStore.setComicShow18Plus(it) },
			onEnterCard = { card -> handleEnterCard(card) },
			onOpenSettings = { card ->
				val mw = card.portalWorld?.mediaWorld
				val intent = if (mw != null) {
					SettingsActivity.newPanelIntent(this, mw)
				} else {
					Intent(this, SettingsActivity::class.java)
				}
				startActivity(intent)
			},
			onOpenUrl = { url -> openSupportUrl(url) },
		)
		pager.adapter = adapter

		// CompositePageTransformer with explicit MarginPageTransformer(16dp) prevents cards touching on left/right
		val compositeTransformer = CompositePageTransformer().apply {
			addTransformer(MarginPageTransformer(dp(16)))
			addTransformer { page, position ->
				val clamped = abs(position).coerceIn(0f, 1f)
				val scale = 0.90f + (1f - clamped) * 0.10f
				page.scaleX = scale
				page.scaleY = scale
				page.alpha = 0.68f + (1f - clamped) * 0.32f
				val artwork = page.findViewWithTag<View>("artwork")
				artwork?.translationX = -position * dp(28)
			}
		}
		pager.setPageTransformer(compositeTransformer)

		pager.registerOnPageChangeCallback(
			object : ViewPager2.OnPageChangeCallback() {
				override fun onPageScrolled(position: Int, positionOffset: Float, positionOffsetPixels: Int) {
					val curr = cards[position.coerceIn(0, cards.lastIndex)]
					val next = cards[(position + 1).coerceIn(0, cards.lastIndex)]
					val top = evaluator.evaluate(positionOffset, curr.bgTopHex.toInt(), next.bgTopHex.toInt()) as Int
					val bottom = evaluator.evaluate(positionOffset, curr.bgBottomHex.toInt(), next.bgBottomHex.toInt()) as Int
					val accent = evaluator.evaluate(positionOffset, curr.accentHex.toInt(), next.accentHex.toInt()) as Int
					applyMorphBackdrop(top, bottom, accent)
				}

				override fun onPageSelected(position: Int) {
					updateDots(position)
				}
			},
		)
		contentCol.addView(pager)

		dotContainer = LinearLayout(this).apply {
			orientation = LinearLayout.HORIZONTAL
			gravity = Gravity.CENTER
			setPadding(0, dp(8), 0, dp(10))
		}
		contentCol.addView(dotContainer)
		rootBackdrop.addView(contentCol)
		setContentView(rootBackdrop)

		val startIndex = if (fromTracker || activeWorld != null) {
			cards.indexOfFirst { it.isMainReplacement }.coerceAtLeast(0)
		} else {
			cards.indexOfFirst { it.portalWorld == PortalWorld.COMIC }.coerceAtLeast(0)
		}
		pager.setCurrentItem(startIndex, false)
		pager.post {
			// Center first/last/middle card symmetrically inside padded ViewPager2 RecyclerView without forcing offset=0 flush left
			val rv = pager.getChildAt(0) as? RecyclerView
			if (rv != null) {
				val innerWidth = rv.width - rv.paddingLeft - rv.paddingRight
				val lm = rv.layoutManager as? androidx.recyclerview.widget.LinearLayoutManager
				val itemW = lm?.findViewByPosition(startIndex)?.width ?: innerWidth
				val centerOffset = ((innerWidth - itemW) / 2).coerceAtLeast(0)
				lm?.scrollToPositionWithOffset(startIndex, centerOffset)
			}
			pager.setCurrentItem(startIndex, false)
			pager.requestTransform()
			pager.post {
				// Re-trigger snap alignment after initial measure pass so page 6 (Tracker -> Main Panel) sits dead center
				val rv2 = pager.getChildAt(0) as? RecyclerView
				val lm2 = rv2?.layoutManager as? androidx.recyclerview.widget.LinearLayoutManager
				val child = lm2?.findViewByPosition(startIndex)
				if (rv2 != null && child != null) {
					val targetCenter = rv2.width / 2
					val childCenter = (child.left + child.right) / 2
					val dx = childCenter - targetCenter
					if (abs(dx) > 1) rv2.scrollBy(dx, 0)
				}
				pager.requestTransform()
			}
		}
		val startCard = cards[startIndex]
		applyMorphBackdrop(startCard.bgTopHex.toInt(), startCard.bgBottomHex.toInt(), startCard.accentHex.toInt())
		updateDots(startIndex)

		lifecycleScope.launch {
			val loaded = withContext(Dispatchers.IO) {
				runCatching {
					val all = db.getHistoryDao().findAll(0, 500)
					val map = mutableMapOf<String, Int>()
					for (row in all) {
						val w = row.manga.mediaWorld.uppercase()
						map[w] = (map[w] ?: 0) + 1
					}
					map[PortalWorld.TRACKER.id] = all.size
					map[PortalWorld.MAIN_PANEL_REPLACEMENT_ID] = all.size
					map
				}.getOrDefault(emptyMap())
			}
			historyCounts.clear()
			historyCounts.putAll(loaded)
			adapter.notifyDataSetChanged()
		}
	}

	private fun buildCardList(activeWorld: MediaWorld?, fromTracker: Boolean): List<PortalCardEntry> {
		val mainPalette = brandThemeManager.getPanelPalette(BrandThemeManager.PANEL_MAIN)
		val mainIllustration = brandThemeManager.getIllustrationForPanel(BrandThemeManager.PANEL_MAIN)
		return PortalWorld.entries.map { pw ->
			val shouldReplaceWithMain = if (fromTracker) {
				pw == PortalWorld.TRACKER
			} else {
				activeWorld != null && pw.mediaWorld == activeWorld
			}
			if (shouldReplaceWithMain) {
				// Context-aware self-replacement rule: active world card becomes YoMiTsu Main Panel!
				PortalCardEntry(
					id = PortalWorld.MAIN_PANEL_REPLACEMENT_ID,
					title = "YoMiTsu Main Panel",
					badge = "GLOBAL COMMAND HUB",
					description = "Return to Global History, Character Wiki, Global Statistics & YoMiTsu Settings.",
					accentHex = mainPalette.primaryHex,
					secondaryHex = mainPalette.secondaryHex,
					bgTopHex = mainPalette.bgTopHex,
					bgBottomHex = 0xFF0A0A10L,
					illustrationRes = mainIllustration,
					emblemRes = R.drawable.ic_emblem_main,
					enterButtonLabel = "Enter YoMiTsu Main Panel",
					portalWorld = null,
					isMainReplacement = true,
				)
			} else {
				val palette = brandThemeManager.getPanelPalette(pw.id)
				PortalCardEntry(
					id = pw.id,
					title = pw.title,
					badge = pw.badge,
					description = pw.description,
					accentHex = palette.primaryHex,
					secondaryHex = palette.secondaryHex,
					bgTopHex = palette.bgTopHex,
					bgBottomHex = pw.bgBottomHex,
					illustrationRes = pw.illustrationRes,
					emblemRes = pw.emblemRes,
					enterButtonLabel = pw.enterButtonLabel,
					portalWorld = pw,
				)
			}
		}
	}

	private fun applyMorphBackdrop(top: Int, bottom: Int, accent: Int) {
		val mid = evaluator.evaluate(0.24f, top, accent) as Int
		backdropDrawable.colors = intArrayOf(mid, top, bottom)
	}

	private fun updateDots(selected: Int) {
		val density = resources.displayMetrics.density
		dotContainer.removeAllViews()
		cards.forEachIndexed { idx, card ->
			val active = idx == selected
			val dot = View(this).apply {
				background = GradientDrawable().apply {
					shape = GradientDrawable.RECTANGLE
					cornerRadius = 8f * density
					setColor(if (active) card.accentHex.toInt() else Color.parseColor("#52FFFFFF"))
				}
				layoutParams = LinearLayout.LayoutParams(
					((if (active) 24 else 7) * density).toInt(),
					(7 * density).toInt(),
				).apply {
					marginStart = (4 * density).toInt()
					marginEnd = (4 * density).toInt()
				}
			}
			dotContainer.addView(dot)
		}
	}

	private fun handleEnterCard(card: PortalCardEntry) {
		val fromTracker = intent.getBooleanExtra(EXTRA_FROM_TRACKER, false)
		if (card.isMainReplacement) {
			mediaPanelStore.returnHome()
			if (fromTracker) {
				val mainIntent = Intent(this, io.github.yomitsuapp.yomitsu.main.ui.MainActivity::class.java).apply {
					flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
					putExtra(EXTRA_TARGET_WORLD_ID, TARGET_MAIN_PANEL)
				}
				startActivity(mainIntent)
			}
			setResult(Activity.RESULT_OK, Intent().putExtra(RESULT_RETURN_HOME, true))
			finishWithFade()
			return
		}
		val pw = card.portalWorld ?: return
		val mediaWorld = pw.mediaWorld
		if (mediaWorld == null) {
			startActivity(Intent(this, UnifiedScrobblingActivity::class.java))
			finishWithFade()
			return
		}
		mediaPanelStore.enterWorld(mediaWorld)
		if (fromTracker) {
			val mainIntent = Intent(this, io.github.yomitsuapp.yomitsu.main.ui.MainActivity::class.java).apply {
				flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
				putExtra(EXTRA_TARGET_WORLD_ID, mediaWorld.id)
			}
			startActivity(mainIntent)
		}
		setResult(
			Activity.RESULT_OK,
			Intent().putExtra(RESULT_WORLD_ID, mediaWorld.id),
		)
		finishWithFade()
	}

	private fun openSupportUrl(url: String) {
		runCatching {
			startActivity(AppRouter.browserIntent(this, url, null, null))
		}.onFailure {
			runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
		}
	}

	private fun finishWithFade() {
		finish()
		@Suppress("DEPRECATION")
		overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out)
	}

	companion object {
		const val RESULT_WORLD_ID = "result_world_id"
		const val RESULT_RETURN_HOME = "result_return_home"
		const val EXTRA_FROM_TRACKER = "extra_from_tracker"
		const val EXTRA_TARGET_WORLD_ID = "extra_target_world_id"
		const val TARGET_MAIN_PANEL = "__main__"

		fun newIntent(context: Context, fromTracker: Boolean = false): Intent =
			Intent(context, PortalOverlayActivity::class.java)
				.putExtra(EXTRA_FROM_TRACKER, fromTracker)
	}
}

private class WorldCarouselAdapter(
	private val cards: List<PortalCardEntry>,
	private val counts: Map<String, Int>,
	private var initialComic18Plus: Boolean,
	private val onComic18PlusChange: (Boolean) -> Unit,
	private val onEnterCard: (PortalCardEntry) -> Unit,
	private val onOpenSettings: (PortalCardEntry) -> Unit,
	private val onOpenUrl: (String) -> Unit,
) : RecyclerView.Adapter<WorldCarouselAdapter.WorldVH>() {

	class WorldVH(val card: MaterialCardView) : RecyclerView.ViewHolder(card)

	override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): WorldVH {
		val ctx = parent.context
		val d = ctx.resources.displayMetrics.density
		fun dp(v: Int): Int = (v * d).toInt()
		val card = MaterialCardView(ctx).apply {
			layoutParams = ViewGroup.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT,
			)
			radius = 28f * d
			cardElevation = 14f * d
			strokeWidth = dp(2)
			setLayerType(View.LAYER_TYPE_HARDWARE, null)
		}
		return WorldVH(card)
	}

	override fun getItemCount(): Int = cards.size

	override fun onBindViewHolder(holder: WorldVH, position: Int) {
		val item = cards[position]
		val ctx = holder.card.context
		val d = ctx.resources.displayMetrics.density
		fun dp(v: Int): Int = (v * d).toInt()
		val accent = item.accentHex.toInt()
		val secondary = item.secondaryHex.toInt()
		holder.card.strokeColor = accent
		holder.card.setCardBackgroundColor(Color.parseColor("#0A0A12"))
		holder.card.removeAllViews()

		val root = FrameLayout(ctx).apply {
			layoutParams = ViewGroup.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT,
			)
		}

		// Full-bleed high-resolution character illustration with parallax tag
		val artwork = ImageView(ctx).apply {
			tag = "artwork"
			setImageResource(item.illustrationRes)
			scaleType = ImageView.ScaleType.CENTER_CROP
			layoutParams = FrameLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT,
			).apply {
				leftMargin = -dp(24)
				rightMargin = -dp(24)
			}
		}
		root.addView(artwork)

		// Frosted bottom gradient vignette for sharp contrast over artwork
		val scrim = View(ctx).apply {
			background = GradientDrawable(
				GradientDrawable.Orientation.TOP_BOTTOM,
				intArrayOf(
					Color.argb(65, 8, 9, 14),
					Color.argb(25, 8, 9, 14),
					Color.argb(190, 9, 10, 18),
					Color.argb(242, 8, 8, 14),
				),
			)
			layoutParams = FrameLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.MATCH_PARENT,
			)
		}
		root.addView(scrim)

		// Top badge & emblem row
		val topRow = LinearLayout(ctx).apply {
			orientation = LinearLayout.HORIZONTAL
			gravity = Gravity.CENTER_VERTICAL
			setPadding(dp(18), dp(16), dp(18), 0)
			layoutParams = FrameLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.WRAP_CONTENT,
				Gravity.TOP,
			)
		}
		topRow.addView(
			ImageView(ctx).apply {
				setImageResource(item.emblemRes)
				scaleType = ImageView.ScaleType.CENTER_CROP
				clipToOutline = true
				outlineProvider = object : android.view.ViewOutlineProvider() {
					override fun getOutline(view: View, outline: android.graphics.Outline) {
						outline.setOval(0, 0, view.width, view.height)
					}
				}
				background = GradientDrawable().apply {
					shape = GradientDrawable.OVAL
					setStroke(dp(1), accent)
				}
				layoutParams = LinearLayout.LayoutParams(dp(38), dp(38))
			},
		)
		val countKey = item.portalWorld?.mediaWorld?.name ?: item.id
		val itemCount = counts[countKey] ?: 0
		val badgePill = TextView(ctx).apply {
			text = "${item.badge} • $itemCount"
			textSize = 10f
			letterSpacing = 0.08f
			setTextColor(Color.WHITE)
			setTypeface(typeface, Typeface.BOLD)
			setPadding(dp(11), dp(5), dp(11), dp(5))
			background = GradientDrawable().apply {
				shape = GradientDrawable.RECTANGLE
				cornerRadius = 999f
				setColor(Color.argb(175, 12, 14, 22))
				setStroke(dp(1), accent)
			}
			layoutParams = LinearLayout.LayoutParams(
				ViewGroup.LayoutParams.WRAP_CONTENT,
				ViewGroup.LayoutParams.WRAP_CONTENT,
			).apply { marginStart = dp(10) }
		}
		topRow.addView(badgePill)
		root.addView(topRow)

		// Bottom glass content stack
		val bottomCol = LinearLayout(ctx).apply {
			orientation = LinearLayout.VERTICAL
			setPadding(dp(20), dp(14), dp(20), dp(20))
			layoutParams = FrameLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.WRAP_CONTENT,
				Gravity.BOTTOM,
			)
		}

		bottomCol.addView(
			TextView(ctx).apply {
				text = item.title
				textSize = 25f
				setTextColor(Color.WHITE)
				setTypeface(typeface, Typeface.BOLD)
			},
		)
		bottomCol.addView(
			TextView(ctx).apply {
				text = item.description
				textSize = 12.5f
				setTextColor(Color.parseColor("#E3DCF0"))
				setPadding(0, dp(6), 0, dp(10))
			},
		)

		// YoMiTsu One Novel exact Support Pills
		if (item.portalWorld == PortalWorld.ONE_NOVEL) {
			val scroll = HorizontalScrollView(ctx).apply {
				isHorizontalScrollBarEnabled = false
				layoutParams = LinearLayout.LayoutParams(
					ViewGroup.LayoutParams.MATCH_PARENT,
					ViewGroup.LayoutParams.WRAP_CONTENT,
				).apply { bottomMargin = dp(10) }
			}
			val pillRow = LinearLayout(ctx).apply {
				orientation = LinearLayout.HORIZONTAL
			}
			MediaWorld.ONE_NOVEL_SUPPORT_PILLS.forEach { pill ->
				val pColor = pill.colorHex.toInt()
				val pillBtn = TextView(ctx).apply {
					text = pill.label
					textSize = 11f
					setTypeface(typeface, Typeface.BOLD)
					setTextColor(Color.WHITE)
					setPadding(dp(11), dp(6), dp(11), dp(6))
					background = GradientDrawable().apply {
						shape = GradientDrawable.RECTANGLE
						cornerRadius = 999f
						setColor(Color.argb(190, 14, 16, 26))
						setStroke(dp(1), pColor)
					}
					layoutParams = LinearLayout.LayoutParams(
						ViewGroup.LayoutParams.WRAP_CONTENT,
						ViewGroup.LayoutParams.WRAP_CONTENT,
					).apply { marginEnd = dp(7) }
					setOnClickListener { onOpenUrl(pill.url) }
				}
				pillRow.addView(pillBtn)
			}
			scroll.addView(pillRow)
			bottomCol.addView(scroll)
		}

		// Comic tier chips directly on card
		if (item.portalWorld == PortalWorld.COMIC) {
			val chipGroup = ChipGroup(ctx).apply {
				isSingleSelection = true
				isSelectionRequired = true
				layoutParams = LinearLayout.LayoutParams(
					ViewGroup.LayoutParams.WRAP_CONTENT,
					ViewGroup.LayoutParams.WRAP_CONTENT,
				).apply { bottomMargin = dp(10) }
			}
			val generalChip = Chip(ctx).apply {
				text = "Manga / Manhwa / Manhua"
				isCheckable = true
				isChecked = !initialComic18Plus
				setTextColor(Color.WHITE)
				chipBackgroundColor = ColorStateList.valueOf(Color.argb(175, 22, 19, 36))
				chipStrokeColor = ColorStateList.valueOf(accent)
				chipStrokeWidth = 1.2f * d
				setOnClickListener {
					initialComic18Plus = false
					onComic18PlusChange(false)
				}
			}
			val nsfwChip = Chip(ctx).apply {
				text = "Hentai 18+"
				isCheckable = true
				isChecked = initialComic18Plus
				setTextColor(Color.WHITE)
				chipBackgroundColor = ColorStateList.valueOf(Color.argb(175, 36, 15, 28))
				chipStrokeColor = ColorStateList.valueOf(Color.parseColor("#FF4D5E"))
				chipStrokeWidth = 1.2f * d
				setOnClickListener {
					initialComic18Plus = true
					onComic18PlusChange(true)
				}
			}
			chipGroup.addView(generalChip)
			chipGroup.addView(nsfwChip)
			bottomCol.addView(chipGroup)
		}

		// Enter + Settings action row
		val actionRow = LinearLayout(ctx).apply {
			orientation = LinearLayout.HORIZONTAL
			gravity = Gravity.CENTER_VERTICAL
			layoutParams = LinearLayout.LayoutParams(
				ViewGroup.LayoutParams.MATCH_PARENT,
				ViewGroup.LayoutParams.WRAP_CONTENT,
			)
		}
		val enterBtn = MaterialButton(ctx).apply {
			text = item.enterButtonLabel
			isAllCaps = false
			textSize = 13.5f
			setTypeface(typeface, Typeface.BOLD)
			cornerRadius = dp(18)
			setTextColor(Color.parseColor("#0A0A10"))
			backgroundTintList = ColorStateList.valueOf(accent)
			layoutParams = LinearLayout.LayoutParams(0, dp(48), 1f)
			setOnClickListener { onEnterCard(item) }
		}
		actionRow.addView(enterBtn)

		val settingsBtn = ImageView(ctx).apply {
			setImageResource(R.drawable.ic_settings)
			setColorFilter(secondary)
			setPadding(dp(12), dp(12), dp(12), dp(12))
			background = GradientDrawable().apply {
				shape = GradientDrawable.OVAL
				setColor(Color.argb(195, 14, 16, 26))
				setStroke(dp(1), secondary)
			}
			layoutParams = LinearLayout.LayoutParams(dp(46), dp(46)).apply { marginStart = dp(10) }
			setOnClickListener { onOpenSettings(item) }
		}
		actionRow.addView(settingsBtn)
		bottomCol.addView(actionRow)

		root.addView(bottomCol)
		holder.card.addView(root)
	}
}
