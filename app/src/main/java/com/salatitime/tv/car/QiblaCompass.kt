package com.salatitime.tv.car

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Direction de la Mecque (Kaaba) et dessin de la boussole pour Android Auto. */
object QiblaCompass {
    private const val KAABA_LAT = 21.422487
    private const val KAABA_LNG = 39.826206

    /** Cap initial du grand cercle vers la Kaaba, en degrés depuis le Nord (sens horaire). */
    fun bearing(lat: Double, lng: Double): Double {
        val p1 = Math.toRadians(lat)
        val p2 = Math.toRadians(KAABA_LAT)
        val dl = Math.toRadians(KAABA_LNG - lng)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return norm360(Math.toDegrees(atan2(y, x)))
    }

    fun distanceKm(lat: Double, lng: Double): Double {
        val p1 = Math.toRadians(lat)
        val p2 = Math.toRadians(KAABA_LAT)
        val dp = p2 - p1
        val dl = Math.toRadians(KAABA_LNG - lng)
        val a = sin(dp / 2) * sin(dp / 2) + cos(p1) * cos(p2) * sin(dl / 2) * sin(dl / 2)
        return 2 * 6371.0 * asin(sqrt(a))
    }

    fun norm360(a: Double): Double = ((a % 360.0) + 360.0) % 360.0

    /** Angle relatif dans ]-180 ; 180] (positif = à droite). */
    fun relative(qibla: Double, heading: Double): Double {
        var r = norm360(qibla - heading)
        if (r > 180.0) r -= 360.0
        return r
    }

    fun relativeText(rel: Double): String {
        val a = abs(rel).roundToInt()
        return when {
            a <= 7 -> "Tout droit"
            a >= 173 -> "Derrière vous"
            rel > 0 -> "$a° à droite"
            else -> "$a° à gauche"
        }
    }

    private val CARDINALS = listOf(
        "N", "NNE", "NE", "ENE", "E", "ESE", "SE", "SSE",
        "S", "SSO", "SO", "OSO", "O", "ONO", "NO", "NNO"
    )
    private val CARDINAL_NAMES = mapOf(
        "N" to "Nord", "E" to "Est", "S" to "Sud", "O" to "Ouest",
        "NE" to "Nord-Est", "SE" to "Sud-Est", "SO" to "Sud-Ouest", "NO" to "Nord-Ouest"
    )

    fun cardinal(b: Double): String {
        val c = CARDINALS[((norm360(b) + 11.25) / 22.5).toInt() % 16]
        return CARDINAL_NAMES[c] ?: c
    }

    /**
     * Grande boussole (écran « lecture en cours »).
     * heading = cap de la voiture (null si inconnu : la boussole est alors orientée Nord en haut).
     */
    fun render(
        size: Int,
        qibla: Double,
        heading: Double?,
        line1: String,
        line2: String,
        gold: Int = Color.rgb(217, 180, 74),
        withText: Boolean = true
    ): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
        val c = Canvas(bmp)
        val s = size.toFloat()
        c.drawColor(Color.rgb(10, 22, 27))

        val cx = s / 2f
        val cy = if (withText) s * 0.43f else s / 2f
        val r = if (withText) s * 0.33f else s * 0.42f
        // Le haut de l'image = l'avant de la voiture (ou le Nord si le cap est inconnu)
        val up = heading ?: 0.0
        fun pt(angleFromUp: Double, radius: Float): Pair<Float, Float> {
            val a = Math.toRadians(angleFromUp)
            return (cx + radius * sin(a).toFloat()) to (cy - radius * cos(a).toFloat())
        }

        // Cadran
        val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = s * 0.012f; color = Color.argb(255, 70, 95, 100)
        }
        c.drawCircle(cx, cy, r, ring)
        val tick = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = s * 0.006f; color = Color.rgb(120, 145, 150) }
        for (deg in 0 until 360 step 15) {
            val a = deg - up
            val (x1, y1) = pt(a, r * if (deg % 90 == 0) 0.84f else 0.91f)
            val (x2, y2) = pt(a, r * 0.98f)
            c.drawLine(x1, y1, x2, y2, tick)
        }
        // Points cardinaux
        val card = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER; textSize = s * 0.055f; typeface = Typeface.DEFAULT_BOLD
        }
        for ((label, deg) in listOf("N" to 0.0, "E" to 90.0, "S" to 180.0, "O" to 270.0)) {
            card.color = if (label == "N") Color.rgb(230, 90, 80) else Color.rgb(170, 190, 195)
            val (x, y) = pt(deg - up, r * 0.70f)
            c.drawText(label, x, y + card.textSize * 0.36f, card)
        }

        // Repère « avant de la voiture »
        if (heading != null) {
            val car = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            val p = Path().apply {
                moveTo(cx, cy - r - s * 0.045f)
                lineTo(cx - s * 0.025f, cy - r - s * 0.005f)
                lineTo(cx + s * 0.025f, cy - r - s * 0.005f)
                close()
            }
            c.drawPath(p, car)
        }

        // Flèche vers la Mecque
        val rel = qibla - up
        val arrow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gold; strokeWidth = s * 0.03f; strokeCap = Paint.Cap.ROUND
        }
        val (tx, ty) = pt(rel, r * 0.74f)
        val (bx, by) = pt(rel + 180.0, r * 0.30f)
        c.drawLine(bx, by, tx, ty, arrow)
        val head = Path().apply {
            val (hx, hy) = pt(rel, r * 0.86f)
            val (lx, ly) = pt(rel - 9.0, r * 0.62f)
            val (rx, ry) = pt(rel + 9.0, r * 0.62f)
            moveTo(hx, hy); lineTo(lx, ly); lineTo(rx, ry); close()
        }
        c.drawPath(head, arrow.apply { style = Paint.Style.FILL })
        c.drawCircle(cx, cy, s * 0.03f, arrow)

        // Kaaba au bout de la flèche, sur le bord du cadran
        val (kx, ky) = pt(rel, r * 1.0f)
        val k = s * 0.055f
        val kaaba = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(18, 18, 18) }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = s * 0.006f; color = gold
        }
        val box = RectF(kx - k, ky - k, kx + k, ky + k)
        c.drawRoundRect(box, k * 0.15f, k * 0.15f, kaaba)
        c.drawRoundRect(box, k * 0.15f, k * 0.15f, border)
        val band = Paint().apply { color = gold }
        c.drawRect(kx - k, ky - k * 0.45f, kx + k, ky - k * 0.22f, band)

        if (withText) {
            val t1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER; textSize = s * 0.075f; typeface = Typeface.DEFAULT_BOLD; color = gold
            }
            val t2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER; textSize = s * 0.045f; color = Color.rgb(200, 210, 212)
            }
            c.drawText(line1, cx, s * 0.875f, t1)
            c.drawText(line2, cx, s * 0.945f, t2)
        }
        return bmp
    }
}
