package io.github.yomitsuapp.desktop.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

object DesktopIcons {
	private fun icon(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
		ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

	private val stroke = SolidColor(Color.White)

	val History by lazy {
		icon("History") {
			path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
				moveTo(3f, 12f); arcTo(9f, 9f, 0f, true, true, 5.6f, 18.4f)
				moveTo(3f, 12f); lineTo(1f, 9.5f)
				moveTo(3f, 12f); lineTo(5.5f, 9.5f)
				moveTo(12f, 7f); lineTo(12f, 12f); lineTo(15.5f, 14f)
			}
		}
	}

	val Explore by lazy {
		icon("Explore") {
			path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
				moveTo(12f, 3f); arcTo(9f, 9f, 0f, true, true, 11.99f, 3f)
				moveTo(16f, 8f); lineTo(14f, 14f); lineTo(8f, 16f); lineTo(10f, 10f); close()
			}
		}
	}

	val Library by lazy {
		icon("Library") {
			path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
				moveTo(6f, 4f); lineTo(18f, 4f); lineTo(18f, 20f); lineTo(12f, 16f); lineTo(6f, 20f); close()
			}
		}
	}

	val Sources by lazy {
		icon("Sources") {
			path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
				moveTo(4f, 4f); lineTo(10f, 4f); lineTo(10f, 10f); lineTo(4f, 10f); close()
				moveTo(14f, 4f); lineTo(20f, 4f); lineTo(20f, 10f); lineTo(14f, 10f); close()
				moveTo(4f, 14f); lineTo(10f, 14f); lineTo(10f, 20f); lineTo(4f, 20f); close()
				moveTo(14f, 14f); lineTo(20f, 14f); lineTo(20f, 20f); lineTo(14f, 20f); close()
			}
		}
	}

	val Settings by lazy {
		icon("Settings") {
			path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
				moveTo(12f, 9f); arcTo(3f, 3f, 0f, true, true, 11.99f, 9f)
				moveTo(12f, 2f); lineTo(12f, 5f); moveTo(12f, 19f); lineTo(12f, 22f)
				moveTo(4.9f, 4.9f); lineTo(7f, 7f); moveTo(17f, 17f); lineTo(19.1f, 19.1f)
				moveTo(2f, 12f); lineTo(5f, 12f); moveTo(19f, 12f); lineTo(22f, 12f)
				moveTo(4.9f, 19.1f); lineTo(7f, 17f); moveTo(17f, 7f); lineTo(19.1f, 4.9f)
			}
		}
	}

	val Portal by lazy {
		icon("Portal") {
			path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
				moveTo(12f, 3f); arcTo(9f, 9f, 0f, true, true, 11.99f, 3f)
				moveTo(12f, 7f); arcTo(5f, 5f, 0f, true, true, 11.99f, 7f)
				moveTo(12f, 11f); arcTo(1f, 1f, 0f, true, true, 11.99f, 11f)
			}
		}
	}

	val Search by lazy {
		icon("Search") {
			path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
				moveTo(11f, 4f); arcTo(7f, 7f, 0f, true, true, 10.99f, 4f)
				moveTo(16.2f, 16.2f); lineTo(20f, 20f)
			}
		}
	}

	val Heart by lazy {
		icon("Heart") {
			path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
				moveTo(12f, 20f)
				curveTo(5f, 15f, 3f, 10.5f, 5.5f, 7f)
				curveTo(7.5f, 4.5f, 10.5f, 5.5f, 12f, 8f)
				curveTo(13.5f, 5.5f, 16.5f, 4.5f, 18.5f, 7f)
				curveTo(21f, 10.5f, 19f, 15f, 12f, 20f)
				close()
			}
		}
	}

	val Send by lazy {
		icon("Send") {
			path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
				moveTo(21f, 3f); lineTo(10f, 14f)
				moveTo(21f, 3f); lineTo(14f, 21f); lineTo(10f, 14f); lineTo(3f, 10f); close()
			}
		}
	}

	val Close by lazy {
		icon("Close") {
			path(stroke = stroke, strokeLineWidth = 2.0f, strokeLineCap = StrokeCap.Round) {
				moveTo(6f, 6f); lineTo(18f, 18f)
				moveTo(18f, 6f); lineTo(6f, 18f)
			}
		}
	}

	val Back by lazy {
		icon("Back") {
			path(stroke = stroke, strokeLineWidth = 2.0f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
				moveTo(15f, 5f); lineTo(8f, 12f); lineTo(15f, 19f)
			}
		}
	}

	val Next by lazy {
		icon("Next") {
			path(stroke = stroke, strokeLineWidth = 2.0f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
				moveTo(9f, 5f); lineTo(16f, 12f); lineTo(9f, 19f)
			}
		}
	}

	val Play by lazy {
		icon("Play") {
			path(fill = SolidColor(Color.White)) {
				moveTo(7f, 5f); lineTo(19f, 12f); lineTo(7f, 19f); close()
			}
		}
	}

	val Refresh by lazy {
		icon("Refresh") {
			path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
				moveTo(20f, 12f); arcTo(8f, 8f, 0f, true, true, 17.6f, 6.3f)
				moveTo(20f, 4f); lineTo(20f, 9f); lineTo(15f, 9f)
			}
		}
	}

	val Check by lazy {
		icon("Check") {
			path(stroke = stroke, strokeLineWidth = 2.1f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
				moveTo(5f, 12.5f); lineTo(9.5f, 17f); lineTo(19f, 7f)
			}
		}
	}

	val Fullscreen by lazy {
		icon("Fullscreen") {
			path(stroke = stroke, strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
				moveTo(4f, 9f); lineTo(4f, 4f); lineTo(9f, 4f)
				moveTo(15f, 4f); lineTo(20f, 4f); lineTo(20f, 9f)
				moveTo(20f, 15f); lineTo(20f, 20f); lineTo(15f, 20f)
				moveTo(9f, 20f); lineTo(4f, 20f); lineTo(4f, 15f)
			}
		}
	}
}
