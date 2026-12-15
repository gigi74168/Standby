package com.standbyme.app.horloge

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.DrawStyle
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density

/**
 * Polices : la police système (Roboto sur Android, à la place de SF Pro) et les deux polices
 * de chiffres intégrées au design (StbyGrotesk et StbySerif, chiffres seulement).
 */
class Polices(val sys: FontFamily, val grotesk: FontFamily, val serif: FontFamily)

val LocalPolices = staticCompositionLocalOf<Polices> { error("Polices non fournies") }

/** Mesures des glyphes (unités de la police) : avance, encre gauche / droite, encre haut / bas. */
class Glyphe(val avance: Int, val xMin: Int, val yMin: Int, val xMax: Int, val yMax: Int)

class Metrique(val upm: Int, val glyphes: Map<Char, Glyphe>) {
    fun g(c: Char) = glyphes[c] ?: glyphes.getValue('0')
    /** Largeur de l'encre d'une chaîne (comme actualBoundingBoxLeft + Right), en unités. */
    fun encre(s: String): Float {
        var x = 0; var mn = Int.MAX_VALUE; var mx = Int.MIN_VALUE
        for (c in s) { val gl = g(c); mn = minOf(mn, x + gl.xMin); mx = maxOf(mx, x + gl.xMax); x += gl.avance }
        return (mx - mn).toFloat()
    }
    fun avance(s: String): Float = s.sumOf { g(it).avance }.toFloat()
    val hautZero get() = (g('0').yMax - g('0').yMin).toFloat()

    /** Comme measureText du navigateur (Chrome/Skia) : boîtes de glyphes arrondies au pixel vers l'extérieur,
     *  mesurées à 64 px puis agrandies au-delà de 256 px. Renvoie (actualBoundingBoxLeft, actualBoundingBoxRight). */
    fun boiteNav(s: String, fs: Float): Pair<Float, Float> {
        val q = if (fs > 256f) 64f else fs; val e = q / upm; val k = fs / q
        var pen = 0f; var mn = Float.MAX_VALUE; var mx = -Float.MAX_VALUE
        for (c in s) {
            val gl = g(c)
            mn = minOf(mn, pen + kotlin.math.floor(gl.xMin * e) * k); mx = maxOf(mx, pen + kotlin.math.ceil(gl.xMax * e) * k)
            pen += gl.avance * fs / upm
        }
        return -mn to mx
    }
    /** (actualBoundingBoxAscent, actualBoundingBoxDescent) d'un caractère, comme le navigateur. */
    fun hautNav(c: Char, fs: Float): Pair<Float, Float> {
        val q = if (fs > 256f) 64f else fs; val e = q / upm; val k = fs / q; val gl = g(c)
        return kotlin.math.ceil(gl.yMax * e) * k to kotlin.math.ceil(-gl.yMin * e) * k
    }
}

val METRIQUE_GROTESK = Metrique(2048, mapOf(
    '0' to Glyphe(1010, 103, -21, 899, 1781), '1' to Glyphe(676, 40, 0, 526, 1760), '2' to Glyphe(951, 141, 0, 854, 1780),
    '3' to Glyphe(960, 105, -20, 867, 1780), '4' to Glyphe(951, 90, 0, 899, 1760), '5' to Glyphe(951, 122, -20, 831, 1760),
    '6' to Glyphe(951, 102, -21, 881, 1781), '7' to Glyphe(951, 104, 0, 881, 1760), '8' to Glyphe(951, 95, -21, 857, 1781),
    '9' to Glyphe(951, 67, -20, 823, 1781), ':' to Glyphe(555, 136, 270, 419, 1307),
))
val METRIQUE_SERIF = Metrique(2000, mapOf(
    '0' to Glyphe(1398, 80, -20, 1320, 1520), '1' to Glyphe(1108, 100, 0, 1010, 1500), '2' to Glyphe(1298, 80, 0, 1229, 1520),
    '3' to Glyphe(1240, 50, -20, 1162, 1518), '4' to Glyphe(1368, 70, 0, 1350, 1500), '5' to Glyphe(1138, -19, -20, 1079, 1609),
    '6' to Glyphe(1318, 100, -20, 1260, 1520), '7' to Glyphe(1148, 80, -20, 1130, 1500), '8' to Glyphe(1298, 80, -20, 1220, 1520),
    '9' to Glyphe(1318, 60, -20, 1220, 1520), ':' to Glyphe(638, 80, -20, 560, 1100),
))
/** Hauteur de l'encre du "0" de Roboto gras, en fraction de la taille (pour poser les grands chiffres). */
const val ROBOTO_ASC_ZERO = 1476f / 2048f

/** Outil de texte pour les Canvas : tailles en pixels, position par la ligne de base (comme fillText). */
class Pinceau(val tm: TextMeasurer, val density: Density, val polices: Polices) {
    fun style(fs: Float, poids: Int = 400, famille: FontFamily = polices.sys): TextStyle =
        TextStyle(fontSize = with(density) { fs.toSp() }, fontWeight = FontWeight(poids), fontFamily = famille)

    @OptIn(ExperimentalTextApi::class)
    fun mesure(txt: String, fs: Float, poids: Int = 400, famille: FontFamily = polices.sys): TextLayoutResult =
        tm.measure(txt, style(fs, poids, famille), softWrap = false, maxLines = 1)

    fun largeur(txt: String, fs: Float, poids: Int = 400, famille: FontFamily = polices.sys): Float =
        if (txt.isEmpty()) 0f else mesure(txt, fs, poids, famille).size.width.toFloat()

    /** Largeur des chiffres "tabulaires" (le chiffre le plus large), et des deux-points (× 1,25). */
    fun largeurChiffre(fs: Float, poids: Int) = "0123456789".maxOf { largeur(it.toString(), fs, poids) }
    fun largeurTabulaire(txt: String, fs: Float, poids: Int): Float {
        val wd = largeurChiffre(fs, poids); val wc = largeur(":", fs, poids) * 1.25f
        return txt.sumOf { (if (it == ':') wc else wd).toDouble() }.toFloat()
    }

    @OptIn(ExperimentalTextApi::class)
    fun DrawScope.texte(
        txt: String, x: Float, yb: Float, fs: Float, poids: Int, couleur: Color,
        align: TextAlign = TextAlign.Left, famille: FontFamily = polices.sys, maxW: Float = Float.POSITIVE_INFINITY,
        alpha: Float = 1f, trait: DrawStyle = Fill,
    ) {
        if (txt.isEmpty()) return
        var taille = fs
        var lay = mesure(txt, taille, poids, famille)
        val w0 = lay.size.width.toFloat()
        if (w0 > maxW) { taille = fs * maxW / w0; lay = mesure(txt, taille, poids, famille) }
        val w = lay.size.width.toFloat()
        val x0 = when (align) { TextAlign.Right, TextAlign.End -> x - w; TextAlign.Center -> x - w / 2; else -> x }
        drawText(lay, couleur, Offset(x0, yb - lay.firstBaseline), alpha = alpha, drawStyle = trait)
    }

    /** Un glyphe d'une police de chiffres, origine (x, base), étiré horizontalement de sx, épaissi de gras. */
    @OptIn(ExperimentalTextApi::class)
    fun DrawScope.glyphe(ch: Char, x: Float, base: Float, fs: Float, sx: Float, famille: FontFamily, couleur: Color, gras: Float = 0f) {
        val lay = mesure(ch.toString(), fs, 400, famille)
        withTransform({ scale(sx, 1f, Offset(x, base)) }) {
            val o = Offset(x, base - lay.firstBaseline)
            drawText(lay, couleur, o)
            if (gras > 0f) drawText(lay, couleur, o, drawStyle = Stroke(width = gras, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun rememberPinceau(): Pinceau {
    val tm = rememberTextMeasurer(cacheSize = 96)
    val d = LocalDensity.current
    val p = LocalPolices.current
    return remember(tm, d, p) { Pinceau(tm, d, p) }
}
