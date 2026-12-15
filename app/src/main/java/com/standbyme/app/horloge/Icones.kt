package com.standbyme.app.horloge

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/* Icônes météo et petits pictos (formes simples, comme dans le HTML). */

/** Dessine dans un calque isolé : les "gommes" (BlendMode.DstOut) n'effacent que ce calque. */
inline fun DrawScope.calque(zone: Rect, bloc: DrawScope.() -> Unit) {
    drawIntoCanvas { it.saveLayer(zone, Paint()) }
    bloc()
    drawIntoCanvas { it.restore() }
}

/** Calque avec une opacité globale. */
inline fun DrawScope.calque(zone: Rect, alpha: Float, bloc: DrawScope.() -> Unit) {
    drawIntoCanvas { it.saveLayer(zone, Paint().apply { this.alpha = alpha }) }
    bloc()
    drawIntoCanvas { it.restore() }
}

/* Filtre « Nuit » (palette rouge) : grayscale(1) sepia(1) saturate(7) hue-rotate(-45deg) brightness(.8),
   en trois calques imbriqués pour garder les écrêtages entre les étapes, comme le navigateur. */
private fun matrice(m: List<List<Float>>, k: Float = 1f) = ColorMatrix(floatArrayOf(
    m[0][0] * k, m[0][1] * k, m[0][2] * k, 0f, 0f, m[1][0] * k, m[1][1] * k, m[1][2] * k, 0f, 0f,
    m[2][0] * k, m[2][1] * k, m[2][2] * k, 0f, 0f, 0f, 0f, 0f, 1f, 0f))
private fun produit(a: List<List<Float>>, b: List<List<Float>>) = List(3) { i -> List(3) { j -> (0..2).sumOf { (a[i][it] * b[it][j]).toDouble() }.toFloat() } }
private val ROUGE_ETAPES: List<ColorFilter> by lazy {
    val gris = List(3) { listOf(0.2126f, 0.7152f, 0.0722f) }
    val sepia = listOf(listOf(0.393f, 0.769f, 0.189f), listOf(0.349f, 0.686f, 0.168f), listOf(0.272f, 0.534f, 0.131f))
    val s = 7f
    val sat = listOf(listOf(0.213f + 0.787f * s, 0.715f - 0.715f * s, 0.072f - 0.072f * s), listOf(0.213f - 0.213f * s, 0.715f + 0.285f * s, 0.072f - 0.072f * s),
        listOf(0.213f - 0.213f * s, 0.715f - 0.715f * s, 0.072f + 0.928f * s))
    val t = (-45.0 * PI / 180); val c = cos(t).toFloat(); val n = sin(t).toFloat()
    val hue = listOf(listOf(0.213f + c * 0.787f - n * 0.213f, 0.715f - c * 0.715f - n * 0.715f, 0.072f - c * 0.072f + n * 0.928f),
        listOf(0.213f - c * 0.213f + n * 0.143f, 0.715f + c * 0.285f + n * 0.140f, 0.072f - c * 0.072f - n * 0.283f),
        listOf(0.213f - c * 0.213f - n * 0.787f, 0.715f - c * 0.715f + n * 0.715f, 0.072f + c * 0.928f + n * 0.072f))
    // ordre d'application : extérieur (dernier) -> intérieur (premier)
    listOf(ColorFilter.colorMatrix(matrice(hue, 0.8f)), ColorFilter.colorMatrix(matrice(sat)), ColorFilter.colorMatrix(matrice(produit(sepia, gris))))
}
/** Dessine bloc à travers le filtre rouge si actif (sinon tel quel). */
inline fun DrawScope.filtreRouge(actif: Boolean, zone: Rect, bloc: DrawScope.() -> Unit) {
    if (!actif) { bloc(); return }
    val etapes = etapesRouge()
    drawIntoCanvas { cv -> etapes.forEach { f -> cv.saveLayer(zone, Paint().apply { colorFilter = f }) } }
    bloc()
    drawIntoCanvas { cv -> repeat(etapes.size) { cv.restore() } }
}
fun etapesRouge(): List<ColorFilter> = ROUGE_ETAPES

fun cercle(p: Path, x: Float, y: Float, r: Float) { p.addOval(Rect(Offset(x, y), r)) }

private fun cheminNuage(x: Float, y: Float, s: Float) = Path().apply {
    for ((dx, dy, r) in listOf(Triple(-0.42f, 0.12f, 0.3f), Triple(-0.05f, -0.12f, 0.42f), Triple(0.4f, 0.08f, 0.32f))) cercle(this, x + dx * s, y + dy * s, r * s)
    addRect(Rect(x - 0.42f * s, y + 0.1f * s, x + 0.4f * s, y + 0.42f * s))
}

fun DrawScope.nuage(x: Float, y: Float, s: Float, couleur: Color, contour: Boolean = false) {
    val p = cheminNuage(x, y, s)
    if (contour) drawPath(p, Color.Black, style = Stroke(0.16f * s), blendMode = BlendMode.DstOut)   // détoure le nuage
    drawPath(p, couleur)
}

val JAUNE_SOLEIL = hex("#FFD60A")

fun DrawScope.soleilIcone(x: Float, y: Float, s: Float) {
    for (k in 0 until 8) {
        val a = k * PI.toFloat() / 4
        drawLine(JAUNE_SOLEIL, Offset(x + cos(a) * 0.64f * s, y + sin(a) * 0.64f * s), Offset(x + cos(a) * 0.86f * s, y + sin(a) * 0.86f * s), 0.1f * s, StrokeCap.Round)
    }
    drawCircle(JAUNE_SOLEIL, 0.45f * s, Offset(x, y))
}

fun DrawScope.luneIcone(x: Float, y: Float, s: Float) {
    calque(Rect(Offset(x, y), s)) {
        drawCircle(hex("#F2EBD3"), 0.5f * s, Offset(x, y))
        drawCircle(Color.Black, 0.42f * s, Offset(x + 0.28f * s, y - 0.2f * s), blendMode = BlendMode.DstOut)
    }
}

/** type : soleil, lune, soleilNuage, luneNuage, nuage, pluie, neige, orage, brouillard, vide. */
fun DrawScope.dessinerIcone(type: String, x: Float, y: Float, s: Float, fg: Color) {
    when (type) {
        "soleil" -> soleilIcone(x, y, s)
        "lune" -> luneIcone(x, y, s)
        "soleilNuage" -> calque(Rect(Offset(x, y), 1.4f * s)) { soleilIcone(x + 0.3f * s, y - 0.25f * s, 0.72f * s); nuage(x - 0.12f * s, y + 0.15f * s, 0.82f * s, fg, true) }
        "luneNuage" -> calque(Rect(Offset(x, y), 1.4f * s)) { luneIcone(x - 0.25f * s, y - 0.25f * s, 0.8f * s); nuage(x + 0.12f * s, y + 0.15f * s, 0.8f * s, fg, true) }
        "nuage" -> nuage(x, y, s, fg)
        "pluie" -> {
            nuage(x, y - 0.2f * s, 0.85f * s, fg)
            for (dx in listOf(-0.3f, 0f, 0.3f)) drawLine(hex("#5AC8FA"), Offset(x + dx * s, y + 0.38f * s), Offset(x + (dx - 0.1f) * s, y + 0.62f * s), 0.1f * s, StrokeCap.Round)
        }
        "neige" -> {
            nuage(x, y - 0.2f * s, 0.85f * s, fg)
            for ((dx, dy) in listOf(-0.3f to 0.45f, 0f to 0.62f, 0.3f to 0.45f)) drawCircle(Color.White, 0.08f * s, Offset(x + dx * s, y + dy * s))
        }
        "orage" -> {
            nuage(x, y - 0.2f * s, 0.85f * s, fg)
            val p = Path()
            listOf(0.08f to 0.2f, -0.16f to 0.52f, 0f to 0.52f, -0.1f to 0.82f, 0.2f to 0.42f, 0.05f to 0.42f, 0.17f to 0.2f).forEachIndexed { i, (dx, dy) ->
                if (i == 0) p.moveTo(x + dx * s, y + dy * s) else p.lineTo(x + dx * s, y + dy * s)
            }
            p.close(); drawPath(p, JAUNE_SOLEIL)
        }
        "brouillard" -> for ((dy, l) in listOf(-0.32f to 0.5f, -0.1f to 0.65f, 0.12f to 0.55f, 0.34f to 0.4f))
            drawLine(fg.a(0.75f), Offset(x - l * s, y + dy * s), Offset(x + l * s, y + dy * s), 0.11f * s, StrokeCap.Round)
        else -> drawLine(fg.a(0.3f), Offset(x - 0.25f * s, y), Offset(x + 0.25f * s, y), 0.1f * s, StrokeCap.Round)
    }
}

fun DrawScope.iconeAir(x: Float, y: Float, s: Float, couleur: Color) {
    for (i in -3..3) for (j in -3..3) {
        val d = hypot(i.toFloat(), j.toFloat())
        if (d > 3.2f) continue
        drawCircle(couleur, s * 0.055f * (1.55f - d / 3.2f * 0.85f), Offset(x + i * s * 0.2f, y + j * s * 0.2f))
    }
}

fun DrawScope.iconeHumidite(x: Float, y: Float, s: Float, couleur: Color) {
    calque(Rect(Offset(x, y), 1.2f * s)) {
        for (dy in listOf(-0.3f, 0f, 0.3f)) {
            val p = Path()
            for (k in 0..20) {
                val px = x - 0.6f * s + k / 20f * 1.05f * s
                val py = y + dy * s + sin(k / 20f * PI.toFloat() * 2 + 0.6f) * 0.08f * s
                if (k == 0) p.moveTo(px, py) else p.lineTo(px, py)
            }
            drawPath(p, couleur, style = Stroke(s * 0.09f, cap = StrokeCap.Round))
        }
        fun goutte(r: Float) = Path().apply {
            val gx = x + 0.45f * s
            moveTo(gx, y - 0.25f * s - r * 0.2f)
            cubicTo(gx + r * 0.15f, y - 0.05f * s, gx + r, y + 0.1f * s, gx, y + 0.1f * s + r)
            cubicTo(gx - r, y + 0.1f * s, gx - r * 0.15f, y - 0.05f * s, gx, y - 0.25f * s - r * 0.2f)
        }
        drawPath(goutte(s * 0.36f), Color.Black, blendMode = BlendMode.DstOut)   // détoure la goutte
        drawPath(goutte(s * 0.27f), couleur)
    }
}

/** Triangle plein avec un "!" évidé (si fond == null) ou peint de la couleur du fond. */
fun DrawScope.iconeAlerte(x: Float, yc: Float, s: Float, couleur: Color, fond: Color? = null, hautPoint: Float = 0.6f, yPoint: Float = 0.79f, rPoint: Float = 0.07f) {
    val h = s * 0.88f; val top = yc - h / 2; val bot = yc + h / 2
    val lw = s * 0.16f; val r = lw / 2
    val tri = Path().apply { moveTo(x + s / 2, top + r); lineTo(x + s - r, bot - r); lineTo(x + r, bot - r); close() }
    calque(Rect(x - s, top - s, x + 2 * s, bot + s)) {
        drawPath(tri, couleur)
        drawPath(tri, couleur, style = Stroke(lw, join = StrokeJoin.Round))
        val c = fond ?: Color.Black; val bm = if (fond == null) BlendMode.DstOut else BlendMode.SrcOver
        drawLine(c, Offset(x + s / 2, top + h * 0.36f), Offset(x + s / 2, top + h * hautPoint), s * 0.12f, StrokeCap.Round, blendMode = bm)
        drawCircle(c, s * rPoint, Offset(x + s / 2, top + h * yPoint), blendMode = bm)
    }
}

fun DrawScope.fleche(x: Float, yb: Float, h: Float, haut: Boolean, couleur: Color) {
    val y0 = yb - h * 0.86f; val y1 = yb; val cx = x + h * 0.3f; val d = if (haut) -1 else 1; val pointe = if (haut) y0 else y1
    val st = Stroke(h * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    drawLine(couleur, Offset(cx, y0), Offset(cx, y1), h * 0.13f, StrokeCap.Round)
    drawPath(Path().apply { moveTo(cx - h * 0.28f, pointe - d * h * 0.3f); lineTo(cx, pointe); lineTo(cx + h * 0.28f, pointe - d * h * 0.3f) }, couleur, style = st)
}

