package com.standbyme.app.horloge

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** Fiche bourse en grand (ouverte par un appui sur une ligne du widget Bourse). */
class EtatFiche {
    var id by mutableStateOf<String?>(null)
    var periode by mutableStateOf("1d")
    /** Dernière valeur affichée (on la garde pendant le fondu de fermeture). */
    var dernier by mutableStateOf<String?>(null)
    fun ouvrir(i: String) { id = i; dernier = i }
    fun fermer() { id = null }
}

val NOMS_PERIODE = mapOf("1d" to "24 h", "5d" to "7 jours", "1mo" to "1 mois")
private val SEGMENTS = listOf("1d" to "24 h", "5d" to "7 j", "1mo" to "1 M")
private val MOIS_COURTS = listOf("janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc.")
val RESSORT_UI = CubicBezierEasing(.32f, .72f, 0f, 1f)
private val SORTIE_CUBIQUE = Easing { 1f - (1f - it).pow(3) }
private val VERT_F = hex("#30D158"); private val ROUGE_F = hex("#FF453A")

private class DonneesFiche(val prix: Double, val prec: Double, val devise: String, val pts: List<Pair<Long, Double>>, val lu: Long)

@Composable
fun FicheBourse(etat: EtatFiche, env: Env, animer: Boolean) {
    val pol = LocalPolices.current
    val ouvert = etat.id != null
    val fondu by animateFloatAsState(if (ouvert) 1f else 0f, if (animer) tween(300) else tween(0), label = "fiche")
    val glisse by animateFloatAsState(if (ouvert) 1f else 0f, if (animer) tween(550, easing = RESSORT_UI) else tween(0), label = "ficheBoite")
    val id = etat.id ?: etat.dernier
    if (fondu == 0f || id == null) return
    val titre = BOURSE.first { it.id == id }
    val r = etat.periode
    // données de démo (le backend n'est pas relié) ; relues chaque minute comme dans le HTML
    val minute by remember(env) { derivedStateOf { env.ms.value / 60_000 } }
    val d = remember(id, r, minute) {
        val c = env.bourse.value[id]
        if (c == null) null else DonneesFiche(c.prix, c.prec, c.devise, Demo.points(id, r, env.ms.value), env.ms.value)
    }
    val base = if (d == null) 0.0 else if (r == "1d" && d.prec != 0.0) d.prec else d.pts.first().second
    val pct = if (d == null) 0.0 else (d.prix - base) / base * 100
    val coul = if (pct >= 0) VERT_F else ROUGE_F

    BoxWithConstraints(
        Modifier.fillMaxSize().graphicsLayer { alpha = fondu }
            .background(Color.Black.a(.9f))
            .pointerInput(ouvert) { if (ouvert) detectTapGestures { etat.fermer() } }
    ) {
        val vw = maxWidth.value / 100f
        val pad = (3 * vw).coerceIn(16f, 36f).dp
        // Sur un téléphone en paysage, la mise en page du HTML déborde (graphique coupé, puces écrasées) :
        // on la resserre en mettant les puces dans l'en-tête et les périodes à droite du cours.
        val compact = maxHeight < 560.dp
        Column(
            Modifier.align(Alignment.TopCenter).widthIn(max = 1100.dp).fillMaxWidth().fillMaxHeight()
                .graphicsLayer {
                    val k = 1f - glisse
                    translationY = 24.dp.toPx() * k; scaleX = 1f - .02f * k; scaleY = scaleX
                }
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(pad)
        ) {
            val nom = @Composable {
                Column {
                    BasicText(titre.nom, style = styleUi(pol, (4 * vw).coerceIn(28f, 44f), 700, espacement = -.02f))
                    BasicText(if (titre.id.length <= 4 && !titre.indice) titre.id else "Indice",
                        Modifier.padding(top = 2.dp), style = styleUi(pol, 16f, 500, BLANC_GRIS.a(.55f)))
                }
            }
            val puces = @Composable { m: Modifier ->
                Row(m.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BOURSE.forEach { b ->
                        val actif = b.id == id
                        BasicText(b.nom,
                            Modifier.clip(RoundedCornerShape(18.dp)).background(if (actif) Color.White else GRIS_CTRL.a(.22f))
                                .appui { etat.ouvrir(b.id) }.padding(horizontal = 14.dp, vertical = 7.dp),
                            style = styleUi(pol, 15f, 600, if (actif) Color.Black else BLANC_GRIS.a(.85f)))
                    }
                }
            }
            val fermer = @Composable {
                Box(Modifier.size(44.dp).clip(CircleShape).background(GRIS_CTRL.a(.28f)).appui { etat.fermer() }) {
                    Canvas(Modifier.fillMaxSize()) { iconeTrait(CROIX, center, 16.dp.toPx(), 3f, Color.White) }
                }
            }
            val prix = @Composable {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    val txtPrix = if (d == null) "--" else fmtPrix(d.prix) + if (titre.indice) "" else if (d.devise == "EUR") " €" else " $"
                    BasicText(txtPrix, style = styleUi(pol, (6 * vw).coerceIn(40f, 64f), 700, espacement = -.02f, tabulaire = true))
                    BasicText(if (d == null) "--" else fmtVar(pct) + " · " + NOMS_PERIODE.getValue(r),
                        Modifier.clip(RoundedCornerShape(10.dp)).background(if (d == null) Color(120, 120, 128).a(.32f) else coul)
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        style = styleUi(pol, 20f, 700, tabulaire = true))
                }
            }
            val segments = @Composable {
                Row(Modifier.clip(RoundedCornerShape(11.dp)).background(GRIS_CTRL.a(.24f)).padding(3.dp)) {
                    SEGMENTS.forEach { (cle, txt) ->
                        val actif = cle == r
                        Box(Modifier.clip(RoundedCornerShape(9.dp)).background(if (actif) hex("#636366") else Color.Transparent)
                            .appui { etat.periode = cle }.padding(horizontal = 22.dp, vertical = 7.dp)) {
                            BasicText(txt, style = styleUi(pol, 15f, 600))
                        }
                    }
                }
            }
            val bas = "Données de démonstration · Mis à jour à ${d?.let { hm(it.lu) } ?: "--"}"
            if (compact) {
                Row(verticalAlignment = Alignment.Top) {
                    nom()
                    Spacer(Modifier.width(24.dp))
                    puces(Modifier.weight(1f).padding(top = 6.dp))
                    Spacer(Modifier.width(16.dp))
                    fermer()
                }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    prix(); Spacer(Modifier.weight(1f)); segments()
                }
                GrapheFiche(d, r, id, coul, animer, Modifier.weight(1f).fillMaxWidth().padding(top = 12.dp))
                BasicText(bas, Modifier.padding(top = 8.dp), style = styleUi(pol, 13f, 400, BLANC_GRIS.a(.5f)))
            } else {
                Row(verticalAlignment = Alignment.Top) { Box(Modifier.weight(1f)) { nom() }; Spacer(Modifier.width(16.dp)); fermer() }
                puces(Modifier.padding(top = 16.dp, bottom = 8.dp))
                Box(Modifier.padding(top = 14.dp, bottom = 16.dp)) { prix() }
                segments()
                GrapheFiche(d, r, id, coul, animer, Modifier.weight(1f).heightIn(min = 180.dp).fillMaxWidth().padding(top = 18.dp))
                BasicText(bas, Modifier.padding(top = 12.dp), style = styleUi(pol, 13f, 400, BLANC_GRIS.a(.5f)))
            }
        }
    }
}

/** Regroupe les points (heure, valeur) par paquets, le dernier reste le cours actuel. */
private fun regrouperPts(pts: List<Pair<Long, Double>>, n: Int): List<Pair<Double, Double>> {
    if (pts.size <= n) return pts.map { it.first.toDouble() to it.second }
    val r = ArrayList<Pair<Double, Double>>()
    for (i in 0 until n) {
        val a = i * pts.size / n; val b = max(a + 1, (i + 1) * pts.size / n); val part = pts.subList(a, b)
        r.add(part.sumOf { it.first.toDouble() } / part.size to part.sumOf { it.second } / part.size)
    }
    r[r.size - 1] = pts.last().first.toDouble() to pts.last().second
    return r
}

@OptIn(ExperimentalTextApi::class)
@Composable
private fun GrapheFiche(d: DonneesFiche?, r: String, id: String, coul: Color, animer: Boolean, modifier: Modifier) {
    val pol = LocalPolices.current
    // mesures de texte en px CSS (le dessin est ensuite agrandi à la densité de l'écran)
    val mesure = TextMeasurer(LocalFontFamilyResolver.current, Density(1f), LocalLayoutDirection.current)
    val revele = remember { Animatable(1f) }
    LaunchedEffect(id, r) {
        if (animer) { revele.snapTo(0f); revele.animateTo(1f, tween(700, easing = SORTIE_CUBIQUE)) }
    }
    var survol by remember { mutableStateOf<Float?>(null) }
    var dernierSurvol by remember { mutableStateOf(0f) }
    val bulle by animateFloatAsState(if (survol != null) 1f else 0f, tween(if (animer) 150 else 0), label = "bulle")
    val styleAxe = styleUi(pol, 13f, 500, BLANC_GRIS.a(.5f))
    val styleBulle = styleUi(pol, 14f, 600, tabulaire = true)
    val stylePetit = styleUi(pol, 14f * 5 / 6, 500, BLANC_GRIS.a(.6f), tabulaire = true)

    Box(modifier) {
        Canvas(Modifier.fillMaxSize().pointerInput(Unit) {
            awaitEachGesture {
                val bas = awaitFirstDown()
                survol = bas.position.x / density; dernierSurvol = survol!!
                while (true) {
                    val e = awaitPointerEvent()
                    val c = e.changes.firstOrNull { it.id == bas.id } ?: break
                    if (!c.pressed) break
                    survol = c.position.x / density; dernierSurvol = survol!!; c.consume()
                }
                survol = null
            }
        }) {
            val dens = density
            withTransform({ scale(dens, dens, Offset.Zero) }) {
                dessinerGraphe(d, r, coul, revele.value, if (bulle > 0f) dernierSurvol else null, bulle,
                    size.width / dens, size.height / dens, mesure, styleAxe, styleBulle, stylePetit)
            }
        }
    }
}

@OptIn(ExperimentalTextApi::class)
private fun DrawScope.texteBase(m: TextMeasurer, s: String, st: TextStyle, x: Float, base: Float, align: Int) {
    val l = m.measure(s, st)
    val x0 = when (align) { 0 -> x - l.size.width / 2f; 1 -> x - l.size.width; else -> x }
    drawText(l, topLeft = Offset(x0, base - l.firstBaseline))
}

@OptIn(ExperimentalTextApi::class)
private fun DrawScope.dessinerGraphe(
    d: DonneesFiche?, r: String, coul: Color, prog: Float, survolX: Float?, bulleAlpha: Float,
    W2: Float, H2: Float, m: TextMeasurer, styleAxe: TextStyle, styleBulle: TextStyle, stylePetit: TextStyle,
) {
    if (d == null || d.pts.isEmpty()) {
        texteBase(m, "Pas encore de données.", styleAxe.copy(fontSize = 16.sp),
            W2 / 2, H2 / 2 + 16f * CENTRE_ROBOTO, 0)
        return
    }
    val pts = regrouperPts(d.pts, max(24, min(90, (W2 / 12).roundToInt())))
    val g = 14f; val dr = 74f; val ht = 16f; val bs = 30f; val pw = W2 - g - dr; val ph = H2 - ht - bs
    val vals = pts.map { it.second } + if (r == "1d" && d.prec != 0.0) listOf(d.prec) else emptyList()
    var mn = vals.min(); var mx = vals.max(); val marge = ((mx - mn) * 0.08).takeIf { it != 0.0 } ?: 1.0; mn -= marge; mx += marge
    val t0 = pts.first().first; val t1 = pts.last().first
    fun X(t: Double) = g + (if (t1 > t0) ((t - t0) / (t1 - t0)).toFloat() else .5f) * pw
    fun Y(v: Double) = ht + (1 - ((v - mn) / (mx - mn)).toFloat()) * ph
    // grille + valeurs à droite
    for (k in 0..3) {
        val v = mn + (mx - mn) * k / 3; val y = Y(v)
        drawLine(Color(84, 84, 88).a(.45f), Offset(g, y), Offset(g + pw, y), 1f)
        texteBase(m, fmtPrix(v), styleAxe, g + pw + 10, y + 13f * CENTRE_ROBOTO, -1)
    }
    // heures / dates en bas
    fun fmtT(t: Double): String {
        val x = versLocal(t.toLong())
        return when (r) {
            "1d" -> hm(t.toLong())
            "5d" -> JOURS_COURTS[x.jourJs].lowercase() + " " + x.dayOfMonth
            else -> "${x.dayOfMonth} ${MOIS_COURTS[x.monthValue - 1]}"
        }
    }
    val nbX = if (pw < 420) 2 else if (pw < 700) 3 else 4; var dejaVu = ""
    for (k in 0..nbX) {
        val t = t0 + (t1 - t0) * k / nbX; val txt = fmtT(t); if (txt == dejaVu) continue; dejaVu = txt
        texteBase(m, txt, styleAxe, min(max(X(t), g + 28), g + pw - 28), H2 - 8, 0)
    }
    // clôture de la veille (24 h)
    if (r == "1d" && d.prec != 0.0) {
        drawLine(BLANC_GRIS.a(.45f), Offset(g, Y(d.prec)), Offset(g + pw, Y(d.prec)), 1f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f, 5f)))
    }
    val P2 = pts.map { Offset(X(it.first), Y(it.second)) }
    clipRect(0f, 0f, g + pw * prog + 2, H2) {
        val aire = courbeLisse(P2).apply {
            lineTo(P2.last().x, ht + ph); lineTo(P2.first().x, ht + ph); close()
        }
        drawPath(aire, Brush.verticalGradient(listOf(coul.a(.32f), Color.Black.a(0f)), ht, ht + ph))
        drawPath(courbeLisse(P2), coul, style = Stroke(3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    if (prog >= 1f) {
        val f = P2.last()
        drawCircle(coul.a(.25f), 9f, f); drawCircle(coul, 4.5f, f)
    }
    // survol : valeur et heure du point le plus proche
    if (survolX != null && prog >= 1f) {
        val best = pts.indices.minBy { abs(X(pts[it].first) - survolX) }
        val (t, v) = pts[best]; val x = X(t); val y = Y(v)
        drawLine(BLANC_GRIS.a(.5f * bulleAlpha), Offset(x, 8f), Offset(x, H2 - 30), 1f)
        drawCircle(Color.White.a(bulleAlpha), 5f, Offset(x, y))
        val dt = versLocal(t.toLong())
        val quand = if (r == "1d") hm(t.toLong())
            else "${JOURS_MIN[dt.jourJs]} ${dt.dayOfMonth} ${MOIS_MIN[dt.monthValue - 1]}" + if (r == "5d") " " + hm(t.toLong()) else ""
        val l1 = m.measure(fmtPrix(v), styleBulle); val l2 = m.measure(quand, stylePetit)
        val h1 = 14f * 1.171875f; val h2 = 14f * 5 / 6 * 1.171875f
        val bw = max(l1.size.width, l2.size.width) + 20f; val bh = 12f + h1 + h2
        val bx = min(max(x - bw / 2, 0f), W2 - bw)
        drawRoundRect(hex("#2C2C2E").a(bulleAlpha), Offset(bx, 0f), Size(bw, bh), CornerRadius(10f))
        drawText(l1, topLeft = Offset(bx + 10, 6f + (h1 - l1.size.height) / 2), alpha = bulleAlpha)
        drawText(l2, topLeft = Offset(bx + 10, 6f + h1 + (h2 - l2.size.height) / 2), alpha = bulleAlpha)
    }
}
