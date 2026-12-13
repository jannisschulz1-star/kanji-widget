package com.example.kanjiwidget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.TypedValue
import java.util.Locale

object KanjiFonts {
    const val SANS = 0
    const val SERIF = 1
    const val TRADITIONAL = 2

    // Die Dateien werden beim Bauen der App von Google Fonts geladen (siehe app/build.gradle.kts)
    private val files = mapOf(
        SANS to "sans.ttf",
        SERIF to "serif.ttf",
        TRADITIONAL to "traditional.ttf"
    )

    private val cache = HashMap<Int, Typeface>()

    /** Ist die Schriftdatei in der App enthalten? */
    fun isBundled(context: Context, style: Int): Boolean {
        val name = files[style] ?: return false
        return runCatching { context.assets.list("fonts")?.contains(name) == true }
            .getOrDefault(false)
    }

    @Synchronized
    fun typeface(context: Context, style: Int): Typeface {
        cache[style]?.let { return it }
        val file = files[style] ?: files.getValue(SANS)
        val loaded = runCatching {
            Typeface.createFromAsset(context.assets, "fonts/$file")
        }.getOrNull()
        val tf = loaded ?: if (style == SANS) Typeface.SANS_SERIF else Typeface.SERIF
        cache[style] = tf
        return tf
    }
}

/** Ein als Bild gezeichnetes Kanji (Widgets können keine eigenen Schriften, Bilder aber schon). */
class RenderedKanji(val bitmap: Bitmap, val sizeDp: Float)

fun renderKanji(
    context: Context,
    kanji: String,
    sizeSp: Int,
    style: Int,
    color: Int
): RenderedKanji {
    val dm = context.resources.displayMetrics
    val textPx = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp.toFloat(), dm)
    val side = (textPx * 1.3f).toInt().coerceAtLeast(8)
    val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.typeface = KanjiFonts.typeface(context, style)
    paint.textSize = textPx
    paint.color = color
    paint.textAlign = Paint.Align.CENTER
    paint.textLocale = Locale.JAPAN
    val fm = paint.fontMetrics
    val baseline = side / 2f - (fm.ascent + fm.descent) / 2f
    canvas.drawText(kanji, side / 2f, baseline, paint)
    return RenderedKanji(bitmap, side / dm.density)
}
