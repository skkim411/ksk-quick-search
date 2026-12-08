package com.ksk.quicksearch.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.asAndroidBitmap
import com.ksk.quicksearch.core.IconTrim
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.min

/**
 * v1.2.13 (성국님 실기기 지적): "실제 삼성 폰에서 크롬·유튜브·네이버맵 아이콘 배경 제거·최대 크기가 안 됨"
 *
 * 원인: 실기기의 `PackageManager.getApplicationIcon` 은 **스쿼클 마스크가 씌워진** 아이콘을 돌려줘
 * 네 모서리가 항상 투명합니다. v1.2.12 는 모서리가 투명하면 "지울 배경 없음"으로 포기했고, 실제 흰
 * 배경 판은 그 안쪽에 숨어 있어 세 앱 모두 커지지 않았습니다.
 *
 * 이 테스트는 두 갈래를 실제로 그려 확인합니다.
 *  1. 마스크가 씌워진 **비트맵**(실기기가 돌려주는 모양) → 흰 배경 판을 지우고 심볼을 [AppIconStore.ICON_PX] 까지 키우는지
 *  2. **AdaptiveIconDrawable** → 배경이 무채색이면 전경(심볼)만 그려 스쿼클·흰 판 없이 최대 크기로 담는지
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MaskedIconTest {

    private val white = 0xFFFFFFFF.toInt()
    private val green = 0xFF03C75A.toInt()
    private val blue = 0xFF4285F4.toInt()
    private val chromeRed = 0xFFEA4335.toInt()

    @After
    fun tearDown() {
        AppIconStore.clear()
    }

    // ── 도구 ────────────────────────────────────────────────────────────────────

    /** 실기기처럼 **스쿼클 마스크가 씌워진** 아이콘: 흰 배경 판 + 가운데 심볼, 마스크 바깥은 투명. */
    private fun maskedBitmap(size: Int = 192, plate: Int = white, symbol: (Canvas, Float) -> Unit): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = plate
        val r = size * 0.30f
        canvas.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), r, r, paint)
        // 마스크 바깥(네 모서리)은 투명으로 되돌립니다 — 실제 마스크 아이콘과 같은 모양.
        val pixels = IntArray(size * size)
        bitmap.getPixels(pixels, 0, size, 0, 0, size, size)
        val mask = IntArray(size * size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                val px = x + 0.5f
                val py = y + 0.5f
                val cx = px.coerceIn(r, size - r)
                val cy = py.coerceIn(r, size - r)
                val dx = px - cx
                val dy = py - cy
                mask[y * size + x] = if (dx * dx + dy * dy > r * r) 0 else pixels[y * size + x]
            }
        }
        bitmap.setPixels(mask, 0, size, 0, 0, size, size)
        symbol(canvas, size.toFloat())
        // 심볼을 그린 뒤 다시 마스크 밖을 투명으로 되돌립니다.
        bitmap.getPixels(pixels, 0, size, 0, 0, size, size)
        for (i in mask.indices) {
            if (mask[i] == 0) pixels[i] = 0
        }
        bitmap.setPixels(pixels, 0, size, 0, 0, size, size)
        return bitmap
    }

    /** 지정한 색의 픽셀 경계 상자(왼,위,오른,아래 — 포함). 없으면 모두 -1. */
    private fun boxOf(bitmap: Bitmap, predicate: (Int) -> Boolean): IntArray {
        var left = bitmap.width
        var top = bitmap.height
        var right = -1
        var bottom = -1
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                if (((pixel ushr 24) and 0xFF) <= 8) continue
                if (!predicate(pixel)) continue
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                if (y > bottom) bottom = y
            }
        }
        return if (right < 0) intArrayOf(-1, -1, -1, -1) else intArrayOf(left, top, right, bottom)
    }

    private fun side(box: IntArray) =
        if (box[0] < 0) 0 else maxOf(box[2] - box[0] + 1, box[3] - box[1] + 1)

    private fun near(pixel: Int, rgb: Int, tolerance: Int): Boolean =
        abs(((pixel shr 16) and 0xFF) - ((rgb shr 16) and 0xFF)) <= tolerance &&
            abs(((pixel shr 8) and 0xFF) - ((rgb shr 8) and 0xFF)) <= tolerance &&
            abs((pixel and 0xFF) - (rgb and 0xFF)) <= tolerance

    private fun countWhere(bitmap: Bitmap, predicate: (Int) -> Boolean): Int {
        var count = 0
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                if (((pixel ushr 24) and 0xFF) <= 8) continue
                if (predicate(pixel)) count++
            }
        }
        return count
    }

    private fun whitePixels(bitmap: Bitmap) = countWhere(bitmap) { near(it, white, 8) }

    // ── 1. 마스크가 씌워진 비트맵 (실기기가 돌려주는 모양) ────────────────────────────────

    @Test
    fun `마스크 씌워진 크롬 아이콘도 흰 배경을 지우고 심볼을 최대 크기로 키운다`() {
        val icon = maskedBitmap { canvas, size ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.color = blue
            canvas.drawCircle(size / 2f, size / 2f, size * 0.30f, paint)
            paint.color = chromeRed
            canvas.drawArc(
                RectF(size / 2f - size * 0.30f, size / 2f - size * 0.30f,
                    size / 2f + size * 0.30f, size / 2f + size * 0.30f),
                200f, 140f, true, paint
            )
            paint.color = white
            canvas.drawCircle(size / 2f, size / 2f, size * 0.12f, paint)
        }
        val prepared = AppIconStore.prepare(icon).asAndroidBitmap()

        assertEquals("결과는 항상 ${AppIconStore.ICON_PX}px 입니다", AppIconStore.ICON_PX, prepared.width)
        assertEquals(0, (prepared.getPixel(0, 0) ushr 24) and 0xFF)
        val symbol = boxOf(prepared) { near(it, blue, 40) || near(it, chromeRed, 40) }
        assertTrue(
            "심볼 지름이 ${side(symbol)}px 입니다 — ${AppIconStore.ICON_PX}px 를 가득 채워야 합니다",
            side(symbol) >= AppIconStore.ICON_PX - 6
        )
        // 흰 배경 판은 사라지고, 심볼 안쪽 흰 원만 남아야 합니다.
        val area = prepared.width * prepared.height
        assertTrue(
            "흰 배경 판이 남아 있습니다(흰 픽셀 ${whitePixels(prepared)} / $area)",
            whitePixels(prepared) < area / 5
        )
    }

    @Test
    fun `마스크 씌워진 유튜브 아이콘은 흰 배경 없이 가로를 채우고 비율을 지킨다`() {
        val icon = maskedBitmap { canvas, size ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.color = 0xFFFF0000.toInt()
            canvas.drawRoundRect(
                RectF(size * 0.18f, size * 0.33f, size * 0.82f, size * 0.67f),
                size * 0.08f, size * 0.08f, paint
            )
            paint.color = white
            val path = android.graphics.Path().apply {
                moveTo(size * 0.44f, size * 0.42f)
                lineTo(size * 0.44f, size * 0.58f)
                lineTo(size * 0.58f, size * 0.50f)
                close()
            }
            canvas.drawPath(path, paint)
        }
        val prepared = AppIconStore.prepare(icon).asAndroidBitmap()

        val symbol = boxOf(prepared) { near(it, 0xFFFF0000.toInt(), 24) }
        assertTrue("빨간 몸통이 보이지 않습니다", symbol[0] >= 0)
        val symbolWidth = symbol[2] - symbol[0] + 1
        assertTrue(
            "가로를 가득 채워야 하는데 ${symbolWidth}px 입니다",
            abs(symbolWidth - AppIconStore.ICON_PX) <= 4
        )
        val ratio = (symbol[2] - symbol[0] + 1).toFloat() / (symbol[3] - symbol[1] + 1)
        assertTrue("가로세로 비율이 $ratio 입니다(1.55 근처여야 함)", abs(ratio - (0.64f / 0.34f)) <= 0.2f)
        assertTrue("흰 배경 판이 남아 있습니다", whitePixels(prepared) < AppIconStore.ICON_PX * AppIconStore.ICON_PX / 12)
    }

    @Test
    fun `마스크 씌워진 브랜드 색 아이콘은 색을 지우지 않는다`() {
        val icon = maskedBitmap(plate = green) { canvas, size ->
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            paint.color = white
            canvas.drawCircle(size / 2f, size / 2f, size * 0.18f, paint)
        }
        val prepared = AppIconStore.prepare(icon).asAndroidBitmap()
        assertTrue(
            "브랜드 초록(#03C75A)이 사라졌습니다",
            countWhere(prepared) { near(it, green, 20) } > AppIconStore.ICON_PX * AppIconStore.ICON_PX / 2
        )
    }

    // ── 2. AdaptiveIconDrawable (배경=무채색이면 전경만) ───────────────────────────────

    /** 마스크 없이 심볼 하나만 그리는 Drawable — AdaptiveIcon 의 전경 레이어 역할. */
    private fun circleLayer(color: Int, fraction: Float): Drawable = object : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

        override fun draw(canvas: Canvas) {
            val b = bounds
            canvas.drawCircle(
                b.exactCenterX(),
                b.exactCenterY(),
                min(b.width(), b.height()) * fraction,
                paint
            )
        }

        override fun setAlpha(alpha: Int) {
            paint.alpha = alpha
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            paint.colorFilter = colorFilter
        }

        @Deprecated("Drawable 계약")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
    }

    @Test
    fun `AdaptiveIcon 배경이 흰 판이면 전경 심볼만 그려 스쿼클 없이 가득 채운다`() {
        val adaptive = AdaptiveIconDrawable(ColorDrawable(white), circleLayer(blue, 0.36f))
        adaptive.setBounds(0, 0, 288, 288)
        val prepared = AppIconStore.prepare(adaptive).asAndroidBitmap()

        assertEquals(AppIconStore.ICON_PX, prepared.width)
        assertEquals("네 모서리는 투명해야 합니다(스쿼클 마스크 없음)", 0, (prepared.getPixel(0, 0) ushr 24) and 0xFF)
        assertEquals(0, (prepared.getPixel(prepared.width - 1, 0) ushr 24) and 0xFF)
        val symbol = boxOf(prepared) { near(it, blue, 30) }
        assertTrue(
            "심볼 지름이 ${side(symbol)}px 입니다 — ${AppIconStore.ICON_PX}px 를 가득 채워야 합니다",
            side(symbol) >= AppIconStore.ICON_PX - 6
        )
        assertEquals("흰 배경 판이 남아 있습니다", 0, whitePixels(prepared))
    }

    @Test
    fun `AdaptiveIcon 배경이 브랜드 색이면 전체를 그려 색을 지킨다`() {
        val adaptive = AdaptiveIconDrawable(ColorDrawable(green), circleLayer(white, 0.18f))
        adaptive.setBounds(0, 0, 288, 288)
        val prepared = AppIconStore.prepare(adaptive).asAndroidBitmap()

        assertEquals(AppIconStore.ICON_PX, prepared.width)
        assertTrue(
            "브랜드 초록이 사라졌습니다",
            countWhere(prepared) { near(it, green, 20) } > AppIconStore.ICON_PX * AppIconStore.ICON_PX / 3
        )
        assertTrue(
            "흰 심볼이 사라졌습니다",
            countWhere(prepared) { near(it, white, 8) } > 500
        )
        // 아이콘 자체가 초록 판이므로 잘라내지 않고 화면을 가득 채웁니다.
        assertTrue(
            "한 변이 ${side(boxOf(prepared) { true })}px 입니다",
            side(boxOf(prepared) { true }) >= AppIconStore.ICON_PX - 2
        )
    }

    @Test
    fun `AdaptiveIcon 전경이 비어 있으면 기존처럼 전체 아이콘을 쓴다`() {
        val empty = object : Drawable() {
            override fun draw(canvas: Canvas) = Unit
            override fun setAlpha(alpha: Int) = Unit
            override fun setColorFilter(colorFilter: ColorFilter?) = Unit
            @Deprecated("Drawable 계약")
            override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
        }
        val adaptive = AdaptiveIconDrawable(ColorDrawable(green), empty)
        adaptive.setBounds(0, 0, 288, 288)
        val prepared = AppIconStore.prepare(adaptive).asAndroidBitmap()

        assertFalse("빈 아이콘이 되었습니다", countWhere(prepared) { true } == 0)
        assertTrue(
            "배경 색이 남아야 합니다",
            countWhere(prepared) { near(it, green, 20) } > AppIconStore.ICON_PX * AppIconStore.ICON_PX / 2
        )
    }

    /** v1.2.13 배경 판 판정이 [IconTrim] 과 같은 기준을 쓰는지 — 문서화용 상수 확인. */
    @Test
    fun `무채색 판정 기준이 IconTrim 과 같다`() {
        assertEquals(26, IconTrim.NEUTRAL_SPREAD)
    }

    /**
     * v1.2.13: 성국님께 보여 드릴 **비교 그림**을 남깁니다.
     * 왼쪽 = 실기기가 돌려주는 모양(스쿼클 + 흰 배경 판), 오른쪽 = v1.2.13 이 버튼에 그리는 모습.
     */
    @Test
    fun `v1213 실기기 아이콘 전후 비교 그림을 남긴다`() {
        val cases = listOf(
            "크롬" to maskedBitmap { canvas, size ->
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                paint.color = blue
                canvas.drawCircle(size / 2f, size / 2f, size * 0.30f, paint)
                paint.color = chromeRed
                canvas.drawArc(
                    RectF(size / 2f - size * 0.30f, size / 2f - size * 0.30f,
                        size / 2f + size * 0.30f, size / 2f + size * 0.30f),
                    200f, 140f, true, paint
                )
                paint.color = white
                canvas.drawCircle(size / 2f, size / 2f, size * 0.10f, paint)
            },
            "유튜브" to maskedBitmap { canvas, size ->
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                paint.color = 0xFFFF0000.toInt()
                canvas.drawRoundRect(
                    RectF(size * 0.18f, size * 0.33f, size * 0.82f, size * 0.67f),
                    size * 0.08f, size * 0.08f, paint
                )
                paint.color = white
                canvas.drawPath(
                    android.graphics.Path().apply {
                        moveTo(size * 0.44f, size * 0.42f)
                        lineTo(size * 0.44f, size * 0.58f)
                        lineTo(size * 0.58f, size * 0.50f)
                        close()
                    }, paint
                )
            },
            "네이버지도" to maskedBitmap(plate = green) { canvas, size ->
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                paint.color = white
                canvas.drawCircle(size / 2f, size / 2f, size * 0.18f, paint)
            }
        )

        val cell = 120
        val gap = 16
        val nameCol = 74
        val header = 26
        val sheet = Bitmap.createBitmap(
            nameCol + cell * 2 + gap * 3,
            header + (cell + gap) * cases.size + gap,
            Bitmap.Config.ARGB_8888
        )
        val canvas = Canvas(sheet)
        canvas.drawColor(0xFF121212.toInt())
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = white
            textSize = 16f
        }
        val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = 0xFF3A3A3A.toInt()
        }
        val firstColumn = gap + nameCol
        val secondColumn = firstColumn + cell + gap
        canvas.drawText("실기기 원본", firstColumn.toFloat(), 20f, textPaint)
        canvas.drawText("v1.2.13", secondColumn.toFloat(), 20f, textPaint)
        cases.forEachIndexed { index, (name, raw) ->
            val prepared = AppIconStore.prepare(raw).asAndroidBitmap()
            val top = header + index * (cell + gap)
            canvas.drawText(name, gap.toFloat(), (top + cell / 2f).toFloat(), textPaint)
            val left = firstColumn.toFloat()
            val right = (firstColumn + cell).toFloat()
            val bottomEdge = (top + cell).toFloat()
            canvas.drawBitmap(raw, null, RectF(left, top.toFloat(), right, bottomEdge), null)
            canvas.drawRect(left, top.toFloat(), right, bottomEdge, framePaint)
            canvas.drawBitmap(
                prepared,
                null,
                RectF(secondColumn.toFloat(), top.toFloat(), (secondColumn + cell).toFloat(), bottomEdge),
                null
            )
            canvas.drawRect(secondColumn.toFloat(), top.toFloat(), (secondColumn + cell).toFloat(), bottomEdge, framePaint)
        }
        val out = java.io.File("build/test-artifacts/allinone-v1213-masked-icons.png")
        out.parentFile?.mkdirs()
        java.io.FileOutputStream(out).use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue("비교 그림을 남기지 못했습니다", out.length() > 0)
    }
}
