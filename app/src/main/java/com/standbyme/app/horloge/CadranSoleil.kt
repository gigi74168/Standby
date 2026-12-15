package com.standbyme.app.horloge

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.style.TextAlign
import java.time.LocalDateTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/* ================= SOLEIL : crêtes alpines, la course du soleil et l'alpenglow ================= */

class EtatSoleil(val jour: Boolean, val p: Float, val fin: Long, val h: Float, val auj: Soleil)

fun etatSoleil(now: LocalDateTime): EtatSoleil {
    val t = versMs(now); val auj = soleilDuJour(now.toLocalDate())
    var jour = true; var debut = auj.lever; var fin = auj.coucher
    if (t > auj.coucher) { jour = false; debut = auj.coucher; fin = soleilDuJour(now.toLocalDate().plusDays(1)).lever }
    else if (t < auj.lever) { jour = false; debut = soleilDuJour(now.toLocalDate().minusDays(1)).coucher; fin = auj.lever }
    val p = ((t - debut).toDouble() / (fin - debut)).toFloat()
    return EtatSoleil(jour, p, fin, (if (jour) 1 else -1) * sin(PI * p).toFloat(), auj)
}

private class Crete(val pts: FloatArray, val base: Float, val amp: Float, val pic: Float)
private class Paysage(val W: Float, val H: Float) {
    val hz = H * 0.7f; val a = W * 0.42f; val b = min(H * 0.56f, W * 0.75f); val cx = W / 2; val portrait = W / H < 1.2f
    val loin = Crete(crete(11, 128, 0.56f), H * 0.64f, H * 0.27f, 1.5f)
    val milieu = Crete(crete(29, 128, 0.5f), H * 0.76f, H * 0.14f, 1.2f)
    val pres = Crete(crete(53, 128, 0.46f), H * 0.9f, H * 0.1f, 1f)
    val neige = crete(71, 128, 0.6f)
    val etoiles: List<FloatArray> = Alea(7).let { r -> List(90) { floatArrayOf(r.suivant() * W, r.suivant() * H * 0.6f, 0.5f + r.suivant() * 1.1f, r.suivant()) } }
    fun chemin(c: Crete) = Path().apply {
        val n = c.pts.size - 1
        moveTo(0f, H)
        for (i in 0..n) lineTo(i.toFloat() / n * W, c.base - c.amp * c.pts[i].pow(c.pic))
        lineTo(W, H); close()
    }
    val chemins = listOf(loin, milieu, pres).map { chemin(it) }
    val cheminNeige = Path().apply {
        val n = neige.size - 1
        moveTo(0f, 0f)
        for (i in 0..n) lineTo(i.toFloat() / n * W, loin.base - loin.amp * 0.55f + H * 0.05f * (neige[i] - 0.5f))
        lineTo(W, 0f); close()
    }
    val arc = Path().apply { arcTo(Rect(cx - a, hz - b, cx + a, hz + b), 180f, 180f, true) }

    fun DrawScope.dessiner(E: EtatSoleil, P: Palette) {
        val (haut, bas) = if (P.modeCiel) couleursCiel(E.h) else P.ciel!![0] to P.ciel[1]
        val nuit = if (P.modeCiel) borne01((-E.h - 0.02f) / 0.25f) else if (E.jour) 0.2f else 1f
        val dore = if (P.modeCiel) borne01(1 - abs(E.h) / 0.2f) else 0f
        val coulNeige = if (P.modeCiel) mix(mix(hex("#F4F1EC"), hex("#F2A3A6"), dore * 0.85f), hex("#8FA6CF"), nuit * 0.75f) else P.neige
        // ciel : le dégradé s'arrête à l'horizon, la couleur du bas continue en dessous
        drawRect(Brush.verticalGradient(listOf(haut, bas), 0f, hz))
        if (nuit > 0) for (e in etoiles) drawCircle(Color.White.a(borne01(nuit * (0.2f + 0.6f * e[3]) * (1 - e[1] / (H * 0.7f)))), e[2] * density, Offset(e[0], e[1]))
        drawPath(arc, P.fg.a(0.22f), style = Stroke(2.5f * density, cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(density, 10f * density))))
    }

    fun DrawScope.montagnes(E: EtatSoleil, P: Palette) {
        val bas = if (P.modeCiel) couleursCiel(E.h).second else P.ciel!![1]
        val nuit = if (P.modeCiel) borne01((-E.h - 0.02f) / 0.25f) else if (E.jour) 0.2f else 1f
        val dore = if (P.modeCiel) borne01(1 - abs(E.h) / 0.2f) else 0f
        val coulNeige = if (P.modeCiel) mix(mix(hex("#F4F1EC"), hex("#F2A3A6"), dore * 0.85f), hex("#8FA6CF"), nuit * 0.75f) else P.neige
        listOf(Triple(loin, 0.5f, false), Triple(milieu, 0.74f, false), Triple(pres, 0.9f, true)).forEachIndexed { k, (c, f, prochain) ->
            val coul = mix(bas, P.roche, f)
            val gr = Brush.verticalGradient(listOf(coul, mix(coul, bas, if (prochain) 0.04f else 0.22f)), c.base - c.amp, H)
            drawPath(chemins[k], gr)
            if (k == 0) clipPath(chemins[0]) {
                drawPath(cheminNeige, Brush.verticalGradient(listOf(coulNeige.a(0.95f), coulNeige.a(0.55f)), c.base - c.amp, c.base - c.amp * 0.4f))
            }
        }
    }
}

@Composable
fun CadranSoleil(P: Palette, animer: Boolean, intro: Boolean, modifier: Modifier = Modifier) {
    val env = LocalEnv.current
    val now = minuteCourante(env)
    val pinceau = rememberPinceau()
    val slots = rememberEmplacements()
    val astre = rememberEmplacements()
    val temp = env.meteo.value.temp
    BoxWithConstraints(modifier.fillMaxSize()) {
        val W = constraints.maxWidth.toFloat(); val H = constraints.maxHeight.toFloat()
        val S = remember(W, H) { Paysage(W, H) }
        val E = remember(now) { etatSoleil(now) }
        remember(now, W, H, P, temp) {
            astre.maj(listOf(specAstre(S, E)), animer, intro)
            slots.maj(specsSoleil(S, E, now, P, temp, pinceau), animer, intro)
        }
        Canvas(Modifier.fillMaxSize()) {
            with(S) { dessiner(E, P) }
            with(astre) { dessiner() }          // le soleil passe DERRIÈRE les montagnes
            with(S) { montagnes(E, P) }
            with(slots) { dessiner() }
        }
    }
}

private fun specAstre(S: Paysage, E: EtatSoleil): Spec {
    val th = PI + PI * E.p
    val xs = S.cx + S.a * cos(th).toFloat(); val ys = S.hz + S.b * sin(th).toFloat()
    val r = min(S.H, S.W * 0.7f) * 0.04f
    val chaud = if (E.jour) 1 - borne01(E.h / 0.35f) else 0f
    val coul = if (E.jour) mix(hex("#FFF1B8"), hex("#FF8A50"), chaud) else Color(238, 240, 248)
    return Spec("astre", if (E.jour) "s" + (chaud * 6).roundToInt() else "lune", Rect(xs - 3.2f * r, ys - 3.2f * r, xs + 3.2f * r, ys + 3.2f * r), 0f, fondu = true) {
        // halo d'abord, puis l'astre (la lune est un croissant découpé dans un calque)
        drawRect(Brush.radialGradient(0.7f / 3.2f to coul.a(if (E.jour) 0.42f else 0.14f), 1f to coul.a(0f), center = Offset(xs, ys), radius = r * 3.2f),
            Offset(xs - 3.2f * r, ys - 3.2f * r), Size(6.4f * r, 6.4f * r))
        if (E.jour) drawCircle(coul, r, Offset(xs, ys))
        else calque(Rect(xs - r, ys - r, xs + r, ys + r)) {
            drawCircle(coul, r * 0.75f, Offset(xs, ys))
            drawCircle(Color.Black, r * 0.66f, Offset(xs + r * 0.38f, ys - r * 0.22f), blendMode = BlendMode.DstOut)
        }
    }
}

private fun dureeTxt(min: Long) = if (min >= 60) "${min / 60} h ${deuxChiffres((min % 60).toInt())}" else "$min min"

private fun specsSoleil(S: Paysage, E: EtatSoleil, now: LocalDateTime, P: Palette, temp: Int?, pinceau: Pinceau): List<Spec> {
    val W = S.W; val H = S.H; val fg = P.fg; val portrait = S.portrait
    val t = if (portrait) min(H, W * 0.9f) else min(H, W * 0.62f)
    val xg = W * 0.06f; val xd = W * 0.94f
    val specs = ArrayList<Spec>()
    val fd = t * 0.046f; val fd2 = fd * 0.85f; val yHaut = max(H * 0.06f, fd * 1.6f)
    specs += texteAligne("date", "${JOURS_MIN[now.jourJs]} ${now.dayOfMonth} ${MOIS_MIN[now.monthValue - 1]}, ${temp ?: "--"}°",
        fd, 600, xg, yHaut, fg, fd, TextAlign.Left, W * (if (portrait) 0.88f else 0.6f), pinceau)
    val jourMin = Math.round((E.auj.coucher - E.auj.lever) / 60000.0)
    specs += if (portrait) texteAligne("duree", "${dureeTxt(jourMin)} de jour", fd2, 500, xg, yHaut + fd * 1.45f, fg.a(0.7f), fd, TextAlign.Left, Float.POSITIVE_INFINITY, pinceau)
    else texteAligne("duree", "${dureeTxt(jourMin)} de jour", fd2, 500, xd, yHaut, fg.a(0.7f), fd, TextAlign.Right, Float.POSITIVE_INFINITY, pinceau)

    // l'heure en chiffres serif, aussi grande que possible sans déborder
    val m = MESURE_SERIF; val met = METRIQUE_SERIF
    val wd100 = "0123456789".maxOf { met.g(it).avance } / met.upm.toFloat() * 100 * m.taille
    val largeur100 = 4 * wd100 + 24
    val cap = min(if (portrait) H * 0.16f else H * 0.21f, (if (portrait) W * 0.88f else W * 0.5f) / largeur100 * 100)
    val fsS = cap * m.taille; val wd = wd100 * cap / 100; val dp = cap * 0.075f
    val ybS = H - max(H * 0.08f, cap * 0.3f)
    var x = xg
    val chiffres = deuxChiffres(now.hour) + deuxChiffres(now.minute)
    chiffres.forEachIndexed { k, ch ->
        if (k == 2) {
            val xc = x + cap * 0.12f
            specs += Spec("dp", ":", Rect(xc - dp * 2, ybS - cap, xc + dp * 2, ybS), cap * 0.2f) {
                for (fy in listOf(0.32f, 0.72f)) drawCircle(fg, dp, Offset(xc, ybS - cap + fy * cap))
            }
            x += cap * 0.24f
        }
        val xm = x + wd / 2
        specs += Spec("c$k", ch.toString(), Rect(x - cap * 0.1f, ybS - cap * 1.15f, x + wd + cap * 0.1f, ybS + cap * 0.15f), cap * 0.25f) {
            with(pinceau) { texte(ch.toString(), xm, ybS, fsS, 400, fg, TextAlign.Center, pinceau.polices.serif) }
        }
        x += wd
    }

    // dans combien de temps le soleil se couche (ou se lève)
    val reste = max(1L, Math.round((E.fin - versMs(now)) / 60000.0))
    val fp = t * 0.05f; val fs2 = t * 0.036f
    val txtP = "${if (E.jour) "Coucher" else "Lever"} dans ${dureeTxt(reste)}"
    val txtH = "Lever ${hm(E.auj.lever)}, coucher ${hm(E.auj.coucher)}"
    if (portrait) {
        val y2 = ybS - cap - fs2 * 1.4f; val y1 = y2 - fs2 * 1.7f
        specs += texteAligne("prochain", txtP, fp, 700, xg, y1, fg, fp, TextAlign.Left, W * 0.88f, pinceau)
        specs += texteAligne("heures", txtH, fs2, 500, xg, y2, fg.a(0.68f), fs2, TextAlign.Left, W * 0.88f, pinceau)
    } else {
        val libre = xd - x - W * 0.04f
        specs += texteAligne("prochain", txtP, fp, 700, xd, ybS - fs2 * 2, fg, fp, TextAlign.Right, libre, pinceau)
        specs += texteAligne("heures", txtH, fs2, 500, xd, ybS - fs2 * 0.1f, fg.a(0.68f), fs2, TextAlign.Right, libre, pinceau)
    }
    return specs
}
