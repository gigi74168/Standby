package com.standbyme.app.horloge

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.tan

/* ================= CADRANS NUMÉRIQUES : Grotesk, Serif, Arrondi ================= */

/** Mesures relevées sur la capture d'origine (en fraction de la hauteur des chiffres "cap"). */
private class Num(val gauche: Float, val largeur: Float, val ecartDate: Float, val gras: Float, val dpD: Float, val dpY: List<Float>, val avant: Float, val apres: Float)
private val NUM_GROTESK = Num(0.802f, 1.604f, 0.20f, 0.022f, 0.15f, listOf(0.235f, 0.755f), 0.035f, 0.025f)
private val NUM_SERIF = Num(0.829f, 1.698f, 0.14f, 0.010f, 0.14f, listOf(0.29f, 0.70f), 0.05f, 0.03f)

/** Équivalent de mesurePolice : position de la ligne de base, taille de police pour un cap donné, étirement. */
class MesurePolice(private val m: Metrique, largeur: Float, dpD: Float, avant: Float, apres: Float, gras: Float) {
    // comme le navigateur : mesures à 100 px, boîtes arrondies au pixel
    private val asc0 = m.hautNav('0', 100f)
    private val haut = asc0.first + asc0.second
    private fun ink(s: String) = m.boiteNav(s, 100f).let { it.first + it.second }
    val asc = asc0.first / haut
    val taille = 100f / haut
    val sx = (largeur - dpD - avant - apres - 2 * gras) / ((ink("09") + ink("41")) / haut)
}
val MESURE_GROTESK = MesurePolice(METRIQUE_GROTESK, 1.604f, 0.15f, 0.035f, 0.025f, 0.022f)
val MESURE_SERIF = MesurePolice(METRIQUE_SERIF, 1.698f, 0.14f, 0.05f, 0.03f, 0.010f)

/** Chiffres arrondis dessinés à la main (tracés en coordonnées 0..1). */
private const val MI = 0.48f
private class Glyph(val w: Float, val p: List<Pair<List<Offset>, Boolean>>)
private fun t(vararg pts: Float, ferme: Boolean = false) = pts.toList().chunked(2).map { Offset(it[0], it[1]) } to ferme
private val GLYPHES = mapOf(
    '0' to Glyph(1f, listOf(t(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f, ferme = true))),
    '1' to Glyph(0.69f, listOf(t(0f, 0f, 1f, 0f, 1f, 1f))),
    '2' to Glyph(1f, listOf(t(0f, 0f, 1f, 0f, 1f, MI, 0f, MI, 0f, 1f, 1f, 1f))),
    '3' to Glyph(1f, listOf(t(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f), t(0.3f, MI, 1f, MI))),
    '4' to Glyph(1f, listOf(t(0f, 0f, 0f, MI, 1f, MI), t(1f, 0f, 1f, 1f))),
    '5' to Glyph(1f, listOf(t(1f, 0f, 0f, 0f, 0f, MI, 1f, MI, 1f, 1f, 0f, 1f))),
    '6' to Glyph(1f, listOf(t(1f, 0f, 0f, 0f, 0f, 1f, 1f, 1f, 1f, MI, 0f, MI))),
    '7' to Glyph(1f, listOf(t(0f, 0f, 1f, 0f, 1f, 1f))),
    '8' to Glyph(1f, listOf(t(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f, ferme = true), t(0f, MI, 1f, MI))),
    '9' to Glyph(1f, listOf(t(1f, MI, 0f, MI, 0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f))),
)

/** arcTo du canvas HTML : coin arrondi de rayon R entre (p0→p1) et (p1→p2). */
private fun Path.arcTo(p0: Offset, p1: Offset, p2: Offset, R: Float) {
    val v1 = p0 - p1; val v2 = p2 - p1
    val l1 = v1.getDistance(); val l2 = v2.getDistance()
    if (l1 < 1e-4f || l2 < 1e-4f) { lineTo(p1.x, p1.y); return }
    val a = abs(atan2(v1.x * v2.y - v1.y * v2.x, v1.x * v2.x + v1.y * v2.y))
    if (a < 1e-4f || abs(a - Math.PI.toFloat()) < 1e-4f) { lineTo(p1.x, p1.y); return }
    val d = R / tan(a / 2)
    val a0 = p1 + v1 / l1 * d; val a1 = p1 + v2 / l2 * d
    lineTo(a0.x, a0.y)
    // quart de cercle approché par une cubique (coins à angle droit ici)
    val k = 0.5523f
    val c0 = a0 + (p1 - a0) * k; val c1 = a1 + (p1 - a1) * k
    cubicTo(c0.x, c0.y, c1.x, c1.y, a1.x, a1.y)
}

private fun traceGlyphe(pts: List<Offset>, ferme: Boolean, R: Float): Path = Path().apply {
    if (ferme) {
        val a = pts.last(); val b = pts.first()
        val m0 = (a + b) / 2f
        moveTo(m0.x, m0.y)
        var prev = m0
        for (i in pts.indices) {
            val p1 = pts[i]; val p2 = pts[(i + 1) % pts.size]
            arcTo(prev, p1, p2, R)
            prev = p1
        }
        close()
    } else {
        moveTo(pts[0].x, pts[0].y)
        for (i in 1 until pts.size - 1) arcTo(pts[i - 1], pts[i], pts[i + 1], R)
        lineTo(pts.last().x, pts.last().y)
    }
}

@Composable
fun CadranNumerique(cadran: Cadran, P: Palette, animer: Boolean, intro: Boolean, modifier: Modifier = Modifier) {
    val env = LocalEnv.current
    val now = minuteCourante(env)
    val pinceau = rememberPinceau()
    val polices = LocalPolices.current
    val slots = rememberEmplacements()
    BoxWithConstraints(modifier.fillMaxSize()) {
        val W = constraints.maxWidth.toFloat(); val H = constraints.maxHeight.toFloat()
        val texte = deuxChiffres(now.hour) + ":" + deuxChiffres(now.minute)
        val tDate = texteDate(now)
        remember(texte, tDate, W, H, P, cadran) {
            val u = min(H, W / 2.168f); val cap = 0.72f * u; val top = H / 2 - cap / 2
            val dy = 0.24f * cap
            val specs = ArrayList<Spec>()
            val droite: Float
            var x: Float
            if (cadran == Cadran.ARRONDI) {
                x = W / 2 - 0.843f * u
                val s = 0.11f * cap; val w = 0.386f * cap; val g = 0.04f * cap; val cg = 0.04f * cap; val cw = 0.155f * cap
                var prec: Char? = null; var k = 0
                for (ch in texte) {
                    if (ch == ':') {
                        x += cg; val xc = x
                        specs += Spec("dp", ":", Rect(xc - s, top - s, xc + cw + s, top + cap + s), dy) {
                            for (fy in listOf(0.275f, 0.71f)) drawCircle(P.fg, cw / 2, Offset(xc + cw / 2, top + fy * cap))
                        }
                        x += cw + cg
                    } else {
                        val G = GLYPHES.getValue(ch)
                        if (prec != null && prec != ':') x += g
                        val dw = w * G.w; val x1 = x
                        specs += Spec("c" + k++, ch.toString(), Rect(x1 - s, top - s, x1 + dw + s, top + cap + s), dy) {
                            val bx = x1 + s / 2; val by = top + s / 2; val bw = dw - s; val bh = cap - s
                            for ((pts, ferme) in G.p) {
                                val p = traceGlyphe(pts.map { Offset(bx + it.x * bw, by + it.y * bh) }, ferme, s * 0.5f)
                                drawPath(p, P.fg, style = Stroke(s, cap = StrokeCap.Round, join = StrokeJoin.Round))
                            }
                        }
                        x += dw
                    }
                    prec = ch
                }
                droite = x
            } else {
                val F = if (cadran == Cadran.SERIF) NUM_SERIF else NUM_GROTESK
                val m = if (cadran == Cadran.SERIF) MESURE_SERIF else MESURE_GROTESK
                val met = if (cadran == Cadran.SERIF) METRIQUE_SERIF else METRIQUE_GROTESK
                val fam: FontFamily = if (cadran == Cadran.SERIF) polices.serif else polices.grotesk
                x = W / 2 - F.gauche * u
                val fs = cap * m.taille; val base = top + cap * m.asc; val g = F.gras * cap; val M = 0.14f * cap
                val k1 = fs / met.upm
                var k = 0
                fun morceau(str: String) {
                    val boite = met.boiteNav(str, fs)
                    val origine = x + g / 2 + boite.first * m.sx
                    var pen = 0f
                    for (ch in str) {
                        val gl = met.g(ch)
                        val gx = origine + pen * k1 * m.sx
                        val L = gx + gl.xMin * k1 * m.sx - g - M; val R = gx + gl.xMax * k1 * m.sx + g + M
                        specs += Spec("c" + k++, ch.toString(), Rect(L, top - M, R, top + cap + M), dy) {
                            with(pinceau) { glyphe(ch, gx, base, fs, m.sx, fam, P.fg, g) }
                        }
                        pen += gl.avance
                    }
                    x += (boite.first + boite.second) * m.sx + g
                }
                val (hh, mn) = texte.split(":")
                morceau(hh)
                x += F.avant * cap
                val xc = x; val r = F.dpD * cap / 2
                specs += Spec("dp", ":", Rect(xc - M, top - M, xc + 2 * r + M, top + cap + M), dy) {
                    for (fy in F.dpY) drawCircle(P.fg, r, Offset(xc + r, top + fy * cap))
                }
                x += (F.dpD + F.apres) * cap
                morceau(mn)
                droite = x
            }
            // date en haut à droite de l'heure
            val ecart = when (cadran) { Cadran.ARRONDI -> 0.145f; Cadran.SERIF -> NUM_SERIF.ecartDate; else -> NUM_GROTESK.ecartDate }
            val dfs = cap * 0.111f; val xd = droite + ecart * cap; val yb = top + 0.025f * cap + dfs * 0.72f; val Md = dfs * 0.35f
            val wd = pinceau.largeur(tDate, dfs, 700)
            specs += Spec("date", tDate, Rect(xd - Md, yb - dfs - Md, xd + wd + Md, yb + dfs * 0.35f + Md), dfs * 0.9f) {
                with(pinceau) { texte(tDate, xd, yb, dfs, 700, P.fg) }
            }
            slots.maj(specs, animer, intro)
        }
        Canvas(Modifier.fillMaxSize()) {
            drawRect(P.bg)
            with(slots) { dessiner() }
        }
    }
}
