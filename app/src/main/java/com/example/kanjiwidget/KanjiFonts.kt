package com.example.kanjiwidget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.util.TypedValue
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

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

/** Ein als Bild gezeichneter Text (Widgets können keine eigenen Schriften, Bilder aber schon). */
class RenderedImage(val bitmap: Bitmap, val widthDp: Float, val heightDp: Float)

private fun spToPx(context: Context, sp: Float): Float =
    TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_SP, sp, context.resources.displayMetrics
    )

private fun makePaint(context: Context, style: Int, px: Float, color: Int): Paint {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.typeface = KanjiFonts.typeface(context, style)
    paint.textSize = px
    paint.color = color
    paint.textLocale = Locale.JAPAN
    return paint
}

/** Größe der Furigana im Verhältnis zum Wort. */
fun rubySizeSp(textSp: Int): Int = (textSp * 0.55f).roundToInt().coerceAtLeast(7)

/** Das große Kanji in der gewählten Schrift. */
fun renderKanji(
    context: Context,
    kanji: String,
    sizeSp: Int,
    style: Int,
    color: Int
): RenderedImage {
    val density = context.resources.displayMetrics.density
    val textPx = spToPx(context, sizeSp.toFloat())
    val side = (textPx * 1.3f).toInt().coerceAtLeast(8)
    val bitmap = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = makePaint(context, style, textPx, color)
    paint.textAlign = Paint.Align.CENTER
    val fm = paint.fontMetrics
    val baseline = side / 2f - (fm.ascent + fm.descent) / 2f
    canvas.drawText(kanji, side / 2f, baseline, paint)
    return RenderedImage(bitmap, side / density, side / density)
}

/**
 * Ein Wort mit Furigana direkt darüber, mittig und dicht am Wort.
 * Der Abstand ist hier fest vorgegeben (bei normalem Text ginge das nicht).
 */
fun renderWord(
    context: Context,
    word: String,
    reading: String,
    wordSp: Int,
    color: Int
): RenderedImage {
    val density = context.resources.displayMetrics.density
    val wordPx = spToPx(context, wordSp.toFloat())
    val rubyPx = spToPx(context, rubySizeSp(wordSp).toFloat())
    val wordPaint = makePaint(context, KanjiFonts.SANS, wordPx, color)
    val rubyPaint = makePaint(context, KanjiFonts.SANS, rubyPx, color)

    val hasRuby = reading.isNotEmpty()
    val wordW = wordPaint.measureText(word)
    val rubyW = if (hasRuby) rubyPaint.measureText(reading) else 0f
    val width = ceil(max(wordW, rubyW)).toInt() + 2

    // Grundlinien: Furigana ganz oben, das Wort knapp darunter
    val rubyBase = if (hasRuby) rubyPx * 0.88f else 0f
    val wordBase = if (hasRuby) rubyBase + rubyPx * 0.2f + wordPx * 0.86f else wordPx * 0.86f
    val height = ceil(wordBase + wordPx * 0.2f).toInt()

    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    if (hasRuby) {
        canvas.drawText(reading, (width - rubyW) / 2f, rubyBase, rubyPaint)
    }
    canvas.drawText(word, (width - wordW) / 2f, wordBase, wordPaint)
    return RenderedImage(bitmap, width / density, height / density)
}
