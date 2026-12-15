package com.standbyme.app.horloge

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.style.TextAlign
import kotlin.math.min

/* ================= MÉTÉO (façon StandBy) : le fond suit le temps qu'il fait ================= */

private class Ambiance(val jour: List<String>, val nuit: List<String>, val nuages: Pair<Float, Float>, val etoiles: Float = 0f,
                       val brume: Boolean = false, val pluie: Float = 0f, val neige: Boolean = false)
private val AMBIANCES = mapOf(
    "clair" to Ambiance(listOf("#2F69B0", "#86B8E8"), listOf("#060A18", "#18213F"), 0.15f to 0f, etoiles = 1f),
    "nuages" to Ambiance(listOf("#4B6E9A", "#9DB5CF"), listOf("#1E2638", "#2E3850"), 0.55f to 0.5f, etoiles = 0.35f),
    "couvert" to Ambiance(listOf("#66727F", "#9FA8B3"), listOf("#2A303C", "#1C212B"), 1f to 1f),
    "brouillard" to Ambiance(listOf("#7D8790", "#AEB5BC"), listOf("#2C3139", "#3A4049"), 0.7f to 0.7f, brume = true),
    "pluie" to Ambiance(listOf("#4A5466", "#6F7A8C"), listOf("#3A4256", "#1C2231"), 0.9f to 0.9f, pluie = 1f),
    "orage" to Ambiance(listOf("#3B4152", "#5B6273"), listOf("#2A2F3F", "#141823"), 1f to 1f, pluie = 1.4f),
    "neige" to Ambiance(listOf("#6E7A8C", "#B5BDC8"), listOf("#2E3546", "#4A5366"), 0.8f to 0.8f, neige = true),
)

private class Goutte(val x: Float, val y: Float, val v: Float)
private class Nuage(val x: Float, val y: Float, val rx: Float, val ry: Float, val a: Float)

/** Le fond animé (ciel, étoiles, nuages qui dérivent, pluie ou neige). t = temps en ms pour les boucles. */
private class Fond(W: Float, H: Float, val A: Ambiance, val jour: Boolean, P: Palette) {
    val haut: Color; val bas: Color
    init {
        val c = (if (jour) A.jour else A.nuit).map { hex(it) }.map { if (P.force > 0f && P.teinte != null) mix(it, P.teinte, P.force) else it }
        haut = c[0]; bas = c[1]
    }
    val etoiles: List<Triple<Offset, Float, Float>> = if (!jour && A.etoiles > 0) {
        val r = Alea(5)
        List(90) { val x = r.suivant() * W; val y = r.suivant() * H * 0.75f; val a = A.etoiles * (0.2f + 0.6f * r.suivant()) * (1 - y / H); Triple(Offset(x, y), 0.6f + r.suivant() * 1.1f, a) }
    } else emptyList()
    val dens = if (jour) A.nuages.first else A.nuages.second
    val couleurNuage = if (jour) Color.White else mix(haut, Color(200, 210, 235), 0.45f)
    val nuages: List<Nuage> = if (dens > 0) {
        val r = Alea(17); val n = (12 + 55 * dens).toInt().let { if (12 + 55 * dens - it >= 0.5f) it + 1 else it }
        val yMax = if (A.brume) H else H * 0.6f; val y0 = if (A.brume) H * 0.3f else 0f
        List(n) {
            val x = r.suivant() * W; val y = y0 + r.suivant() * (yMax - y0); val rx = W * (0.07f + r.suivant() * 0.16f); val ry = rx * (0.28f + r.suivant() * 0.15f)
            val a = (0.05f + r.suivant() * 0.1f) * (0.5f + dens * 0.6f)
            Nuage(x, y, rx, ry, a)
        }
    } else emptyList()
    fun chute(graine: Long, n: Int, W: Float, H: Float): List<Goutte> { val r = Alea(graine); return List(n) { Goutte(r.suivant() * W, r.suivant() * H, r.suivant()) } }
    val pluieLoin = if (A.pluie > 0) chute(23, Math.round(150 * A.pluie), W, H) else emptyList()
    val pluiePres = if (A.pluie > 0) chute(41, Math.round(70 * A.pluie), W, H) else emptyList()
    val neigeLoin = if (A.neige) chute(31, 120, W, H) else emptyList()
    val neigePres = if (A.neige) chute(47, 60, W, H) else emptyList()

    fun DrawScope.dessiner(t: Long, animer: Boolean, alpha: Float) {
        val W = size.width; val H = size.height
        drawRect(Brush.verticalGradient(listOf(haut, bas)), alpha = alpha)
        for ((o, r, a) in etoiles) drawCircle(Color.White.a(a * alpha), r * density, o)
        if (nuages.isNotEmpty()) {
            val periode = if (A.brume) 240_000L else 160_000L
            val dx = if (animer) -(t % periode) / periode.toFloat() * W else 0f
            for (nu in nuages) for (k in listOf(0f, W, -W)) {
                // bande 2× plus large que l'écran qui glisse de 0 à -W (motif répété tous les W)
                val cx = nu.x + k + W / 2 + dx
                if (cx + nu.rx < 0 || cx - nu.rx > W) continue
                withTransform({ scale(1f, nu.ry / nu.rx, Offset(cx, nu.y)) }) {
                    drawCircle(Brush.radialGradient(listOf(couleurNuage.a(nu.a * alpha), couleurNuage.a(0f)), Offset(cx, nu.y), nu.rx), nu.rx, Offset(cx, nu.y))
                }
            }
        }
        fun boucle(periode: Long) = if (animer) (t % periode) / periode.toFloat() * H else 0f
        if (pluieLoin.isNotEmpty()) {
            val d = boucle(1400)
            for (g in pluieLoin) for (k in listOf(-H, 0f)) { val y = g.y + k + d; drawLine(Color(220, 228, 245).a((0.07f + g.v * 0.1f) * alpha), Offset(g.x, y), Offset(g.x, y + H * (0.015f + g.v * 0.02f)), density) }
            val d2 = boucle(750)
            for (g in pluiePres) for (k in listOf(-H, 0f)) { val y = g.y + k + d2; drawLine(Color(230, 236, 250).a((0.16f + g.v * 0.18f) * alpha), Offset(g.x, y), Offset(g.x, y + H * (0.035f + g.v * 0.04f)), 1.4f * density, StrokeCap.Round) }
        }
        if (neigeLoin.isNotEmpty()) {
            val d = boucle(16_000)
            for (g in neigeLoin) for (k in listOf(-H, 0f)) drawCircle(Color.White.a((0.25f + g.v * 0.2f) * alpha), (0.8f + g.v * 0.9f) * density, Offset(g.x, g.y + k + d))
            val d2 = boucle(9_000)
            for (g in neigePres) for (k in listOf(-H, 0f)) drawCircle(Color.White.a((0.5f + g.v * 0.3f) * alpha), (1.6f + g.v * 1.6f) * density, Offset(g.x, g.y + k + d2))
        }
    }
}

@Composable
fun CadranMeteo(P: Palette, animer: Boolean, intro: Boolean, vivant: Boolean, modifier: Modifier = Modifier) {
    val env = LocalEnv.current
    val now = minuteCourante(env)
    val pinceau = rememberPinceau()
    val slots = rememberEmplacements()
    val m = env.meteo.value
    val reg = env.reglages.value
    BoxWithConstraints(modifier.fillMaxSize()) {
        val W = constraints.maxWidth.toFloat(); val H = constraints.maxHeight.toFloat()
        val type = typeAmbiance(m.code)
        val fond = remember(W, H, type, m.jourActuel, P) { Fond(W, H, AMBIANCES.getValue(type), m.jourActuel, P) }
        // changement de temps : le nouveau fond apparaît en fondu
        val ancien = remember { arrayOfNulls<Fond>(1) }
        val fondu = remember { Animatable(1f) }
        LaunchedEffect(fond) {
            if (ancien[0] != null && ancien[0] !== fond && animer) { fondu.snapTo(0f); fondu.animateTo(1f, tween(1500)) }
            ancien[0] = fond
        }
        val pluie = prochainePluie(m, versMs(now))
        val cle = listOf(now, m, W, H, P).hashCode()
        remember(cle) { slots.maj(specsMeteo(W, H, now, m, pluie, pinceau), animer, intro) }
        Canvas(Modifier.fillMaxSize()) {
            val t = env.ms.value
            val anim = reg.animations && vivant
            with(fond) { dessiner(if (anim) t else 0L, anim, 1f) }
            with(slots) { dessiner() }
        }
    }
}

private fun specsMeteo(W: Float, H: Float, now: java.time.LocalDateTime, m: Meteo, pluie: Pluie, pinceau: Pinceau): List<Spec> {
    val blanc = Color.White; val gris = Color(235, 235, 245).a(0.62f)
    val large = W / H >= 1.45f
    val U = if (large) min(H, W / 1.71f) else min(W, H * 0.62f)
    val xg = W * (if (large) 0.075f else 0.07f); val xd = W * (if (large) 0.925f else 0.93f)
    val hm = deuxChiffres(now.hour) + ":" + deuxChiffres(now.minute)
    class L(val fh: Float, val ybH: Float, val fm: Float, val ybM: Float, val ft: Float, val ybT: Float, val heureDroite: Boolean,
            val fg: Float, val maxG: Float, val ybG: Float, val cols: List<Float>, val yi: Float, val s: Float, val fv: Float, val fla: Float,
            val yv: Float, val yl: Float, val maxCol: Float)
    val l = if (large) L(U * 0.075f, H * 0.215f, U * 0.058f, H * 0.31f, U * 0.14f, H * 0.245f, true, U * 0.56f, W * 0.43f, H * 0.855f,
        listOf(W * 0.585f, W * 0.745f, W * 0.9f), H * 0.6f, U * 0.085f, U * 0.056f, U * 0.044f, H * 0.79f, H * 0.86f, W * 0.15f)
    else {
        val ft = U * 0.2f; val ybT = H * 0.06f + ft * 0.75f; val fh = U * 0.075f; val ybH = ybT + U * 0.115f
        L(fh, ybH, U * 0.058f, ybH + U * 0.085f, ft, ybT, false, min(U * 0.62f, H * 0.36f), W * 0.86f, H * 0.7f,
            listOf(W * 0.18f, W * 0.5f, W * 0.82f), H * 0.8f, U * 0.09f, U * 0.05f, U * 0.04f, H * 0.885f, H * 0.935f, W * 0.3f)
    }
    val specs = ArrayList<Spec>()
    val CODES_ALERTE = listOf(56, 57, 65, 66, 67, 75, 82, 86, 95, 96, 99)
    val alerte = m.code in CODES_ALERTE
    val fh = l.fh; val titre = if (alerte) "Vigilance" else libelleMeteo(m.code, m.jourActuel)
    val si = if (alerte) fh * 0.95f else 0f; val gi = if (alerte) fh * 0.28f else 0f
    val wt = pinceau.largeur(titre, fh, 700)
    specs += Spec("titre", (if (alerte) "!" else "") + titre, Rect(xg - fh * 0.4f, l.ybH - fh * 1.3f, xg - fh * 0.4f + si + gi + wt + fh * 0.8f, l.ybH + fh * 0.5f), fh * 0.6f) {
        if (alerte) iconeAlerte(xg, l.ybH - fh * 0.36f, si, blanc)
        with(pinceau) { texte(titre, xg + si + gi, l.ybH, fh, 700, blanc) }
    }
    // max / min du jour
    val fm = l.fm; val tMaxT = "${m.tMax ?: "--"}°"; val tMinT = "${m.tMin ?: "--"}°"
    val w1 = pinceau.largeur(tMaxT, fm, 700); val w2 = pinceau.largeur(tMinT, fm, 700); val fl = fm * 0.62f
    specs += Spec("minmax", tMaxT + tMinT, Rect(xg - fm * 0.4f, l.ybM - fm * 1.3f, xg + w1 + w2 + fl * 2 + fm * 1.2f, l.ybM + fm * 0.5f), fm * 0.6f) {
        var x = xg
        fleche(x, l.ybM, fm * 0.78f, true, gris); x += fl + fm * 0.18f
        with(pinceau) { texte(tMaxT, x, l.ybM, fm, 700, gris) }; x += w1 + fm * 0.4f
        fleche(x, l.ybM, fm * 0.78f, false, gris); x += fl + fm * 0.18f
        with(pinceau) { texte(tMinT, x, l.ybM, fm, 700, gris) }
    }
    // l'heure (chiffres à largeur fixe, un morceau par caractère)
    val wH = pinceau.largeurTabulaire(hm, l.ft, 700)
    specs += texteTabulaire("t", hm, l.ft, if (l.heureDroite) xd - wH / 2 else xg + wH / 2, l.ybT, blanc, l.ft * 0.5f, pinceau)
    // la grande température en "verre"
    val tv = m.temp?.toString() ?: "--"
    var fg = l.fg
    var w = pinceau.largeur(tv, fg, 700); var asc = fg * ROBOTO_ASC_ZERO
    val total = w + fg * 0.42f
    if (total > l.maxG) { val k = l.maxG / total; fg *= k; w *= k; asc *= k }
    val ybG = l.ybG; val anneau = fg * 0.36f; val xr = xg + w + fg * 0.03f + anneau / 2; val yr = ybG - asc + anneau / 2
    specs += Spec("grand", tv, Rect(xg - fg * 0.1f, ybG - asc - fg * 0.1f, xg + w + fg * 0.5f, ybG + fg * 0.2f), fg * 0.18f) {
        val verre = Color(198, 207, 228).a(0.42f); val reflet = Color.White.a(0.34f)
        with(pinceau) {
            texte(tv, xg, ybG, fg, 700, verre)
            texte(tv, xg, ybG, fg, 700, reflet, trait = Stroke(fg * 0.007f, join = StrokeJoin.Round))
        }
        val p = Path().apply {
            fillType = PathFillType.EvenOdd
            addOval(Rect(Offset(xr, yr), anneau / 2)); addOval(Rect(Offset(xr, yr), anneau * 0.24f))
        }
        drawPath(p, verre); drawPath(p, reflet, style = Stroke(fg * 0.007f))
    }
    // les trois infos
    val s = l.s
    val infos = listOf(
        Triple(if (pluie.type == "sec") typeIcone(m.code, m.jourActuel) else pluie.type, pluie.valeur, pluie.label),
        Triple("air", qualiteAir(m.aqi), "Qualité de l'air"),
        Triple("humidite", m.humidite?.let { "$it %" } ?: "--", "Humidité"),
    )
    infos.forEachIndexed { k, (icone, valeur, label) ->
        val x = l.cols[k]; val yi = l.yi
        specs += Spec("i$k", icone, Rect(x - s * 1.1f, yi - s * 1.1f, x + s * 1.1f, yi + s * 1.1f), 0f, fondu = true) {
            when (icone) {
                "air" -> iconeAir(x, yi, s, blanc)
                "humidite" -> iconeHumidite(x, yi, s, blanc)
                else -> dessinerIcone(icone, x, yi, s * 1.05f, blanc)
            }
        }
        specs += texteAligne("v$k", valeur, l.fv, 700, x, l.yv, blanc, l.fv * 0.8f, TextAlign.Center, l.maxCol, pinceau)
        specs += texteAligne("l$k", label, l.fla, 600, x, l.yl, gris, l.fla * 0.8f, TextAlign.Center, l.maxCol, pinceau)
    }
    return specs
}

/** Texte aligné, réduit pour tenir dans maxW (texteAligne du HTML). */
fun texteAligne(key: String, txt: String, fs0: Float, poids: Int, x: Float, yb: Float, couleur: Color, dy: Float,
                align: TextAlign, maxW: Float, pinceau: Pinceau): Spec {
    var fs = fs0; var w = pinceau.largeur(txt, fs, poids)
    if (w > maxW) { fs *= maxW / w; w = maxW }
    val M = fs * 0.35f
    val L = when (align) { TextAlign.Left -> x - M; TextAlign.Right -> x - w - M; else -> x - w / 2 - M }
    return Spec(key, txt, Rect(L, yb - fs - M, L + w + 2 * M, yb + fs * 0.35f + M), dy) {
        with(pinceau) { texte(txt, x, yb, fs, poids, couleur, align) }
    }
}

/** Chiffres à largeur fixe : un morceau par caractère (le chiffre qui change défile seul). */
fun texteTabulaire(prefixe: String, texte: String, fs: Float, xc: Float, yb: Float, couleur: Color, dy: Float, pinceau: Pinceau, poids: Int = 700): List<Spec> {
    val wd = pinceau.largeurChiffre(fs, poids); val wc = pinceau.largeur(":", fs, poids) * 1.25f
    var x = xc - texte.sumOf { (if (it == ':') wc else wd).toDouble() }.toFloat() / 2
    val M = fs * 0.2f
    return texte.mapIndexed { k, ch ->
        val w = if (ch == ':') wc else wd; val xm = x + w / 2
        val sp = Spec(prefixe + k, ch.toString(), Rect(x - M, yb - fs - M, x + w + M, yb + fs * 0.3f + M), dy) {
            with(pinceau) { texte(ch.toString(), xm, yb, fs, poids, couleur, TextAlign.Center) }
        }
        x += w; sp
    }
}

