package com.standbyme.app.horloge

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotateRad
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/* ================= WIDGETS (l'horloge + la pile de widgets, façon StandBy) =================
   Tout est placé en pixels de la capture d'origine (deux boîtes de 460 × 460 sur 1188 × 540), puis mis à l'échelle. */

/** Ce que la racine demande au cadran Widgets pendant un geste (positions en pixels du cadran). */
class GestesWidgets {
    var dansPile: (Offset) -> Boolean = { false }
    /** dy en pixels écran depuis le début du geste. */
    var suivre: (Float) -> Unit = {}
    /** dy en pixels écran, vitesse en px écran par ms. */
    var relacher: (Float, Float) -> Unit = { _, _ -> }
    /** Un simple toucher : true s'il a servi (ligne de la bourse). */
    var toucher: (Offset) -> Boolean = { false }
    /** Molette, flèches : widget suivant / précédent. */
    var changer: (Int) -> Unit = {}
}

/** Ligne de base d'un texte CSS posé avec line-height = taille (Roboto : ascent 0,928, descent 0,244). */
private const val BASE_LH = 0.841797f
/** Ligne de base dans une boîte "line-height: normal" (Roboto). */
private const val ASC_ROBOTO = 0.927734f
/** Décalage de la ligne de base d'un texte centré verticalement. */
const val CENTRE_ROBOTO = 0.341797f

private val GRIS_BOUTON = Color(120, 120, 128).a(0.32f)
private val VERT = hex("#30D158"); private val ROUGE = hex("#FF453A"); private val ORANGE = hex("#FF9F0A")

fun modulo(a: Double, n: Int): Double = ((a % n) + n) % n
fun modulo(a: Int, n: Int): Int = ((a % n) + n) % n

/** Courbe lissée « monotone » (Fritsch–Carlson) : arrondie, sans bosse inventée. */
fun courbeLisse(P: List<Offset>, chemin: Path = Path()): Path {
    val n = P.size
    if (n == 0) return chemin
    chemin.moveTo(P[0].x, P[0].y)
    if (n < 3) { for (i in 1 until n) chemin.lineTo(P[i].x, P[i].y); return chemin }
    val d = FloatArray(n - 1) { (P[it + 1].y - P[it].y) / (P[it + 1].x - P[it].x) }
    val m = FloatArray(n)
    m[0] = d[0]; m[n - 1] = d[n - 2]
    for (i in 1 until n - 1) m[i] = if (d[i - 1] * d[i] <= 0) 0f else (d[i - 1] + d[i]) / 2
    for (i in 0 until n - 1) {
        if (d[i] == 0f) { m[i] = 0f; m[i + 1] = 0f; continue }
        val a = m[i] / d[i]; val b = m[i + 1] / d[i]; val h = a * a + b * b
        if (h > 9) { val t = 3 / sqrt(h); m[i] = t * a * d[i]; m[i + 1] = t * b * d[i] }
    }
    for (i in 0 until n - 1) {
        val dx = (P[i + 1].x - P[i].x) / 3
        chemin.cubicTo(P[i].x + dx, P[i].y + m[i] * dx, P[i + 1].x - dx, P[i + 1].y - m[i + 1] * dx, P[i + 1].x, P[i + 1].y)
    }
    return chemin
}

/** La flèche de localisation à côté du nom du lieu (viewBox 2,6 2,4 19 19). */
private val FLECHE_LIEU: Path by lazy {
    Path().apply {
        moveTo(21.2f, 2.8f); lineTo(2.9f, 10.4f); cubicTo(2.1f, 10.7f, 2.2f, 11.8f, 3.0f, 12.0f)
        lineTo(10.6f, 13.9f); lineTo(12.5f, 21.5f); cubicTo(12.7f, 22.3f, 13.8f, 22.4f, 14.1f, 21.6f); close()
    }
}

private class Bouton(val x: Float, val y: Float, val w: Float, val h: Float, val taille: Float, val action: () -> Unit) {
    var texte = ""; var style = ""; var visible = true; var actif = true
    fun contient(p: Offset) = visible && actif && p.x >= x && p.x <= x + w && p.y >= y && p.y <= y + h
}

/** Va vers une valeur à vitesse constante (opacité des points de la pile). */
private class Fondu(private val duree: Double) : Anime {
    var a = 0.0; var cible = 0.0; var attente = 0.0
    override fun pas(dt: Double) {
        if (attente > 0) { attente -= dt; if (attente <= 0) cible = 0.0 }
        val d = dt / duree
        a = if (a < cible) min(cible, a + d) else max(cible, a - d)
    }
    override fun auRepos() = attente <= 0 && a == cible
}

/** Tout le cadran Widgets : état, odomètres, dessin. */
private class VueWidgets(val p: Pinceau, val moteur: Moteur, val P: Palette, val anim: Boolean, val env: Env) {
    var vivant = false
    val fg = P.fg; val gris = P.gris
    val W2 = env.widgets

    private fun odo(x: Float, base: Float, taille: Float, poids: Int, couleur: Color, align: Int,
                    tabulaire: Boolean = false, prefixe: String? = null, suffixe: String? = null, zeros: Boolean = false) =
        Odometre(p, moteur, x, base, align, taille, poids, couleur, taille * 0.72f, tabulaire = tabulaire,
            prefixe = prefixe, suffixe = suffixe, zeros = zeros, anim = anim)

    fun DrawScope.wt(txt: String, x: Float, base: Float, taille: Float, poids: Int, couleur: Color, align: TextAlign = TextAlign.Left, alpha: Float = 1f) {
        with(p) { texte(txt, x, base - taille * 0.86f + taille * BASE_LH, taille, poids, couleur, align, alpha = alpha) }
    }

    /* ---------- A : l'horloge (60 graduations + l'heure en odomètre) ---------- */
    val heure: Odometre = run {
        val m = MESURE_GROTESK; val cap = 178f; val fs = cap * m.taille
        val e = fs / METRIQUE_GROTESK.upm
        val sx = min(1.6f, (368f - 15 - 57 - 15) / "1505".sumOf { METRIQUE_GROTESK.boiteNav(it.toString(), fs).let { b -> (b.first + b.second).toDouble() } }.toFloat())
        Odometre(p, moteur, 228.5f, 315.5f, 0, fs, 400, fg, cap, famille = p.polices.grotesk, sx = sx, espace = 15f,
            encre = METRIQUE_GROTESK, anim = anim,
            fixe = { Fixe(42f) { b -> for (fy in listOf(0.24f, 0.76f)) drawCircle(fg, 15f, Offset(21f, b - cap + fy * cap)) } })
    }

    fun DrawScope.horloge(ms: Long) {
        val cx = 228.5f; val cy = 224.5f; val demi = 214.5f; val L = 19f; val ep = 5f
        val sec = (msJour(versLocal(ms)) % 60_000).toDouble()
        for (k in 0 until 60) {
            val ang = k * PI / 30; val dx = sin(ang).toFloat(); val dy = -cos(ang).toFloat()
            val t = rayRect(dx, dy, demi, demi) - L / 2
            val c = Offset(cx + dx * t, cy + dy * t)
            // opacité : 1 sur « sa » seconde, puis s'estompe jusqu'à 0,05 sur le tour (et se rallume en 1,5 s)
            val f = (modulo(sec - k * 1000, 60_000) / 60_000).toFloat()
            val op = if (f < 0.975f) 1 - 0.95f * f / 0.975f else 0.05f + 0.95f * (f - 0.975f) / 0.025f
            withTransform({ translate(c.x, c.y); rotateRad(atan2(dy, dx), Offset.Zero) }) {
                drawRoundRect(fg, Offset(-L / 2, -ep / 2), Size(L, ep), CornerRadius(3f), alpha = op)
            }
        }
        with(heure) { dessiner() }
    }

    /* ---------- Widget Météo ---------- */
    inner class LigneMeteo(val base: Float) {
        var jour = ""; var type = "vide"
        val min = odo(357f, base, 37f, 700, gris, 1)
        val max = odo(441f, base, 37f, 700, fg, 1, suffixe = "°")
    }
    val mTemp = odo(9f, 149f, 112f, 700, fg, -1, suffixe = "°")
    val mMax = odo(441f, 95f, 38f, 700, fg, 1, prefixe = "↑", suffixe = "°")
    val mMin = odo(441f, 145f, 38f, 700, gris, 1, prefixe = "↓", suffixe = "°")
    val mLignes = listOf(208f, 286f, 364f, 442f).map { LigneMeteo(it) }
    var mTypeHaut = "vide"

    fun majMeteo(animer: Boolean) {
        val m = env.meteo.value
        mTemp.nombre(m.temp?.toLong(), animer); mMax.nombre(m.tMax?.toLong(), animer); mMin.nombre(m.tMin?.toLong(), animer)
        mTypeHaut = typeIcone(m.code, m.jourActuel)
        mLignes.forEachIndexed { i, l ->
            val d = m.quotidien.getOrNull(i + 1)
            l.jour = if (d != null) JOURS_COURTS[d.jour] else "--"
            l.min.nombre(d?.min?.toLong(), animer); l.max.nombre(d?.max?.toLong(), animer)
            l.type = if (d != null) typeIcone(d.code, true) else "vide"
        }
    }

    fun DrawScope.icone(type: String, cx: Float, cy: Float, sz: Float) {
        val t = sz * 2.4f
        filtreRouge(P.rouge, Rect(cx - t / 2, cy - t / 2, cx + t / 2, cy + t / 2)) { dessinerIcone(type, cx, cy, sz, Color.White) }
    }

    fun DrawScope.meteo() {
        val lieu = env.reglages.value.lieu
        wt(lieu, 12f, 43f, 42f, 700, fg)
        // la flèche : 28 × 28, 12 px après le nom, posée sur la ligne de base
        val xf = 12f + p.largeur(lieu, 42f, 700) + 12f
        val yb = 43f - 42f * 0.86f + 42f * BASE_LH
        withTransform({ translate(xf, yb - 28f); scale(28f / 19f, 28f / 19f, Offset.Zero); translate(-2.6f, -2.4f) }) { drawPath(FLECHE_LIEU, fg) }
        with(mTemp) { dessiner() }; with(mMax) { dessiner() }; with(mMin) { dessiner() }
        icone(mTypeHaut, 421f, 30f, 22f)
        for (l in mLignes) {
            wt(l.jour, 12f, l.base, 37f, 700, fg)
            with(l.min) { dessiner() }; with(l.max) { dessiner() }
            icone(l.type, 153f, l.base - 14, if (l.type == "soleil") 27f else 33f)
        }
    }

    /* ---------- Boutons ---------- */
    val boutons = HashMap<Int, List<Bouton>>()
    var presse: Bouton? = null

    fun DrawScope.bouton(b: Bouton) {
        if (!b.visible) return
        val (bg, couleur) = when (b.style) {
            "vert" -> VERT.a(0.24f) to VERT; "rouge" -> ROUGE.a(0.24f) to ROUGE; "orange" -> ORANGE.a(0.24f) to ORANGE
            "plein" -> ORANGE to Color.Black; else -> GRIS_BOUTON to fg
        }
        val sc = if (presse === b) 0.94f else 1f
        val zone = Rect(b.x, b.y, b.x + b.w, b.y + b.h)
        withTransform({ scale(sc, sc, zone.center) }) {
            filtreRouge(P.rouge, zone.inflate(4f)) {
                val al = if (b.actif) 1f else 0.45f
                drawRoundRect(bg, zone.topLeft, zone.size, CornerRadius(min(b.w, b.h) / 2), alpha = al)
                with(p) { texte(b.texte, zone.center.x, zone.center.y + b.taille * CENTRE_ROBOTO, b.taille, 600, couleur, TextAlign.Center, alpha = al) }
            }
        }
    }

    /* ---------- Widget Chrono ---------- */
    val cOdo = odo(9f, 152f, 92f, 700, fg, -1, tabulaire = true)
    val cCs = odo(9f, 152f, 92f, 700, fg, -1, tabulaire = true, prefixe = ",", zeros = true)
    var cDernier = 0L
    val cGauche = Bouton(12f, 310f, 136f, 136f, 27f) { val n = env.ms.value; W2.actionChrono(if (W2.debut != null) "tour" else "reinit", n); majChrono(true) }
    val cDroite = Bouton(305f, 310f, 136f, 136f, 27f) { val n = env.ms.value; W2.actionChrono(if (W2.debut != null) "arreter" else "demarrer", n); majChrono(true) }
    val cTours = Array(2) { arrayOf("", "") }

    fun majChrono(tout: Boolean) {
        val ms = W2.tempsChrono(env.ms.value)
        val (mmss, _) = fmtChrono(ms).split(",")
        val visible = vivant && courant() == 1
        cOdo.texte(mmss, if (ms >= cDernier) 1 else -1, visible)
        cDernier = ms
        cCs.nombre(ms / 10, visible && (W2.debut != null || tout))
        if (!tout) return
        val enCours = W2.debut != null
        cDroite.texte = if (enCours) "Arrêter" else "Démarrer"; cDroite.style = if (enCours) "rouge" else "vert"
        cGauche.texte = if (enCours) "Tour" else "Réinit."; cGauche.actif = enCours || ms != 0L
        for (i in 0..1) {
            val t = W2.tours.getOrNull(i); val n = W2.tours.size - i
            cTours[i][0] = if (t != null) "Tour $n" else ""
            cTours[i][1] = if (t != null) fmtChrono(t - (W2.tours.getOrNull(i + 1) ?: 0L)) else ""
        }
    }

    fun DrawScope.chrono() {
        wt("Chrono", 12f, 43f, 42f, 700, fg)
        with(cOdo) { dessiner() }
        cCs.x = 9f + cOdo.largeur()
        with(cCs) { dessiner() }
        listOf(222f, 266f).forEachIndexed { i, base ->
            wt(cTours[i][0], 12f, base, 30f, 600, gris); wt(cTours[i][1], 441f, base, 30f, 600, fg, TextAlign.Right)
        }
        bouton(cGauche); bouton(cDroite)
    }

    /* ---------- Widget Minuteur ---------- */
    val miOdo = odo(9f, 162f, 110f, 700, fg, -1, tabulaire = true)
    val miPresets = listOf(1, 3, 5, 10, 15, 30).mapIndexed { i, mn ->
        Bouton(12f + (i % 3) * 148, 236f + (i / 3) * 106, 133f, 92f, 31f) { W2.actionMinut("lancer", env.ms.value, mn * 60_000L); majMinut(true) }
            .apply { texte = "$mn min" }
    }
    val miPause = Bouton(12f, 290f, 206f, 110f, 32f) { W2.actionMinut(if (W2.pause) "reprendre" else "pause", env.ms.value); majMinut(true) }
    val miAnnuler = Bouton(235f, 290f, 206f, 110f, 32f) { W2.actionMinut("annuler", env.ms.value); majMinut(true) }.apply { texte = "Annuler" }
    val miOk = Bouton(12f, 290f, 429f, 110f, 34f) { W2.actionMinut("ok", env.ms.value); majMinut(true) }.apply { texte = "Arrêter l'alarme"; style = "plein" }

    fun majMinut(tout: Boolean) {
        val now = env.ms.value
        miOdo.texte(fmtMinut(W2.resteMinut(now)), if (W2.fin != null) -1 else 1, vivant && courant() == 2 && !tout)
        if (!tout) return
        val actif = W2.fin != null || W2.pause
        miPresets.forEachIndexed { i, b ->
            b.visible = !actif && !W2.sonne
            b.style = if (listOf(1, 3, 5, 10, 15, 30)[i] * 60_000L == W2.duree) "orange" else ""
        }
        miPause.visible = actif && !W2.sonne; miAnnuler.visible = miPause.visible
        miPause.texte = if (W2.pause) "Reprendre" else "Pause"; miPause.style = if (W2.pause) "vert" else "orange"
        miOk.visible = W2.sonne
    }

    fun DrawScope.minuteur(ms: Long) {
        wt("Minuteur", 12f, 43f, 42f, 700, fg)
        // l'alarme clignote (1 s : allumé, puis 0,25)
        val al = if (W2.sonne && (ms % 1000) >= 500) 0.25f else 1f
        with(miOdo) { dessiner(al) }
        val barre = Rect(12f, 192f, 441f, 202f)
        val f = borne01(W2.resteMinut(ms).toFloat() / W2.duree)
        clipPath(Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(barre, CornerRadius(5f))) }) {
            drawRect(GRIS_BOUTON, barre.topLeft, barre.size)
            drawRect(ORANGE, barre.topLeft, Size(barre.width * f, barre.height))
        }
        miPresets.forEach { bouton(it) }
        bouton(miPause); bouton(miAnnuler); bouton(miOk)
    }

    /* ---------- Widget Infos ---------- */
    var iDate = ""; var iSemaine = ""; val iValeurs = Array(5) { "" }
    fun majInfos(now: LocalDateTime) {
        val sol = soleilDuJour(now.toLocalDate()); val m = env.meteo.value
        val dj = ((sol.coucher - sol.lever) / 60_000.0).roundToLong()
        iDate = "${JOURS_MIN[now.jourJs]} ${now.dayOfMonth} ${MOIS_MIN[now.monthValue - 1]}"
        iSemaine = "Semaine ${semaineISO(now.toLocalDate())}"
        listOf(hm(sol.lever), hm(sol.coucher), "${dj / 60} h ${deuxChiffres((dj % 60).toInt())}",
            m.humidite?.let { "$it %" } ?: "--", qualiteAir(m.aqi)).forEachIndexed { i, t -> iValeurs[i] = t }
    }
    fun DrawScope.infos() {
        wt(iDate, 12f, 43f, 40f, 700, fg)
        wt(iSemaine, 12f, 88f, 31f, 600, gris)
        listOf("Lever du soleil", "Coucher du soleil", "Durée du jour", "Humidité", "Qualité de l'air").forEachIndexed { i, nom ->
            val base = 158f + i * 68
            if (i > 0) drawRect(Color(84, 84, 88).a(0.55f), Offset(12f, base - 46), Size(460f - 12 - 19, 1.5f))
            wt(nom, 12f, base, 32f, 600, gris)
            wt(iValeurs[i], 441f, base, 32f, 700, fg, TextAlign.Right)
        }
    }

    /* ---------- Widget Bourse ---------- */
    inner class LigneBourse(val t: Titre, val c: Float) {
        val prix = odo(12f, c + 23, 22f, 600, gris, -1)
        var dernier: Double? = null
        var pilule = "--"; var haut = true; var cours: Cours? = null
    }
    val bLignes = BOURSE.take(6).mapIndexed { i, t -> LigneBourse(t, 104f + i * 64) }
    var bEtat = ""

    fun majBourse() {
        val anim2 = vivant && courant() == 4
        var plusRecent = 0L
        for (L in bLignes) {
            val d = env.bourse.value[L.t.id]
            L.cours = d
            if (d == null) { L.prix.texte("--", 1, false); L.pilule = "--"; continue }
            plusRecent = max(plusRecent, d.quand)
            val pct = if (d.prec != 0.0) (d.prix - d.prec) / d.prec * 100 else 0.0
            L.haut = pct >= 0
            L.prix.texte(fmtPrix(d.prix), if (L.dernier == null || d.prix >= L.dernier!!) 1 else -1, anim2)
            L.dernier = d.prix
            L.pilule = fmtVar(pct)
        }
        bEtat = if (plusRecent > 0) (if (env.ms.value - plusRecent < 20 * 60_000) "En direct · " else "Clôture · ") + hm(plusRecent) else ""
    }

    fun DrawScope.bourse() {
        wt("Bourse", 12f, 43f, 42f, 700, fg)
        wt(bEtat, 441f, 41f, 24f, 600, gris, TextAlign.Right)
        for (L in bLignes) {
            val c = L.c
            wt(L.t.nom, 12f, c - 4, 27f, 700, fg)
            with(L.prix) { dessiner() }
            val d = L.cours
            // pastille de variation
            val bgP = if (d == null) GRIS_BOUTON else if (L.haut) VERT else ROUGE
            drawRoundRect(bgP, Offset(332f, c - 19), Size(109f, 38f), CornerRadius(9f))
            with(p) { texte(L.pilule, 332f + 54.5f, c + 21f * CENTRE_ROBOTO, 21f, 700, Color.White, TextAlign.Center) }
            if (d == null) continue
            // petite courbe du jour + ligne pointillée = clôture de la veille
            translate(178f, c - 22) {
                val pts = regrouper(d.closes.ifEmpty { listOf(d.prix) }, 16)
                val mn = min(pts.min(), if (d.prec != 0.0) d.prec else Double.POSITIVE_INFINITY)
                val mx = max(pts.max(), if (d.prec != 0.0) d.prec else Double.NEGATIVE_INFINITY)
                val et = (mx - mn).takeIf { it != 0.0 } ?: 1.0
                fun y(v: Double) = (40 - (v - mn) / et * 36).toFloat()
                fun x(i: Int) = if (pts.size > 1) 2f + i.toFloat() / (pts.size - 1) * 136 else 70f
                if (d.prec != 0.0) drawLine(gris, Offset(0f, y(d.prec)), Offset(140f, y(d.prec)), 1.5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f, 4f)))
                drawPath(courbeLisse(pts.mapIndexed { i, v -> Offset(x(i), y(v)) }), if (L.haut) VERT else ROUGE,
                    style = Stroke(2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }

    /* ---------- Widget Actus ---------- */
    var aPage = 0; var aAncienne = -1; var aSig = ""
    val aTrans = Fondu(1.0)   // a : 0 → 1 pendant le changement de page (800 ms en tout)
    private val mises = HashMap<String, TextLayoutResult>()

    fun majActus() {
        val sig = env.actus.value.joinToString("|") { it.titre }
        if (sig == aSig) return
        aSig = sig; aPage = 0; aAncienne = -1
    }
    fun nbPagesActus() = max(1, (env.actus.value.size + 3) / 4)
    fun tourneActus() {
        if (!vivant || courant() != 5 || nbPagesActus() < 2) return
        aAncienne = aPage; aPage = (aPage + 1) % nbPagesActus()
        if (anim) { aTrans.a = 0.0; aTrans.cible = 1.0; moteur.animer(Transition(aTrans, 0.8)) } else aAncienne = -1
    }
    /** Avance a de 0 à 1 en `duree` secondes. */
    inner class Transition(val f: Fondu, val duree: Double) : Anime {
        override fun pas(dt: Double) { f.a = min(1.0, f.a + dt / duree) }
        override fun auRepos() = (f.a >= 1.0).also { if (it) aAncienne = -1 }
    }

    @OptIn(ExperimentalTextApi::class)
    fun titre(t: String): TextLayoutResult = mises.getOrPut(t) {
        val st = p.style(25f, 700).copy(
            lineHeight = with(p.density) { 31f.toSp() },
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
        )
        p.tm.measure(t, st, overflow = TextOverflow.Ellipsis, maxLines = 2, constraints = Constraints(maxWidth = 430))
    }

    @OptIn(ExperimentalTextApi::class)
    fun DrawScope.pageActus(page: Int, dy: Float, alpha: Float) {
        if (alpha <= 0.001f) return
        val items = env.actus.value
        translate(0f, 66f + dy) {
            if (items.isEmpty()) { with(p) { texte("Chargement des titres…", 12f, 14f + 26f * ASC_ROBOTO, 26f, 600, gris, alpha = alpha) }; return@translate }
            items.drop(page * 4).take(4).forEachIndexed { i, it ->
                val y = i * 97f
                wt(if (it.quand > 0) hm(it.quand) else "", 12f, y + 4 + 20f * ASC_ROBOTO + 20f * 0.86f - 20f * BASE_LH, 20f, 600, gris, alpha = alpha)
                drawText(titre(it.titre), fg, Offset(12f, y + 30), alpha = alpha)
            }
        }
    }

    fun DrawScope.actus() {
        wt("À la une", 12f, 43f, 42f, 700, fg)
        wt(Demo.SOURCE_ACTUS, 441f, 41f, 24f, 600, gris, TextAlign.Right)
        if (aAncienne >= 0) {
            val t = aTrans.a * 800   // ms
            val so = (t / 350).coerceIn(0.0, 1.0).toFloat(); val e = EASE_IN.transform(so)
            pageActus(aAncienne, -24f * e, 1 - e)
            val si = ((t - 150) / 650).coerceIn(0.0, 1.0).toFloat(); val s = SPRING.transform(si)
            pageActus(aPage, 24f * (1 - s), s)
        } else pageActus(aPage, 0f, 1f)
    }

    /* ---------- La pile ---------- */
    val pos = Ressort(0.0, RESSORT_PILE, anim)
    val D = 500f
    var p0: Double? = null
    val points = Fondu(0.3)
    val pile = object : Anime {
        override fun pas(dt: Double) = pos.pas(dt)
        override fun auRepos(): Boolean { if (!pos.repos) return false; finPile(); return true }
    }
    var widgetCourant = 0
    fun liste() = env.reglages.value.pileWidgets
    fun courant() = widgetCourant

    fun configurerPile() {
        val L = liste()
        val w = env.reglages.value.widget
        widgetCourant = if (w in L) w else L.first()
        if (widgetCourant != w) sauverWidget()
        pos.x = L.indexOf(widgetCourant).toDouble(); pos.t = pos.x; pos.v = 0.0
        majChrono(true); majMinut(true); moteur.redessiner()
    }
    fun finPile() {
        val m = liste().size; val k = Math.round(pos.t); val s2 = modulo(k.toInt(), m)
        pos.x += s2 - k; pos.t = s2.toDouble()
        points.attente = 1.3; moteur.animer(points)
    }
    fun montrerPoints() { points.cible = 1.0; points.attente = 0.0; moteur.animer(points) }
    fun sauverWidget() { val w = widgetCourant; env.majReglages { it.copy(widget = w) } }
    fun viser(cible0: Double, vitesse: Double? = null) {
        val L = liste(); val m = L.size
        val cible = if (m == 1) 0.0 else cible0
        pos.t = cible; if (vitesse != null) pos.v = vitesse
        widgetCourant = L[modulo(Math.round(cible).toInt(), m)]; sauverWidget()
        majChrono(true); majMinut(true)
        if (m > 1) montrerPoints()
        if (anim && vivant) moteur.animer(pile) else { pos.poser(); finPile(); moteur.redessiner() }
    }
    fun allerWidget(i: Int) {
        val L = liste(); val m = L.size; val slot = L.indexOf(i); if (slot < 0) return
        val base = Math.round(pos.t); var d = modulo(slot - base.toInt(), m); if (d > m / 2.0) d -= m
        viser((base + d).toDouble())
    }
    fun changerWidget(dir: Int) = viser((Math.round(pos.t) + dir).toDouble())
    /** dy en pixels de référence. */
    fun suivre(dy: Float, elastique: (Float) -> Float) {
        val seul = liste().size == 1
        if (p0 == null) { p0 = Math.round(pos.x).toDouble(); if (!seul) montrerPoints() }
        val d = if (seul) elastique(dy) * 0.6f else dy
        pos.x = p0!! - d / D; pos.t = pos.x; pos.v = 0.0
        moteur.redessiner()
    }
    /** dy en pixels de référence ; vitesse en px CSS / ms (seuil du HTML) et en px de référence / ms (élan). */
    fun relacher(dy: Float, vitesseCss: Float, vitesseRef: Float) {
        val depart = p0 ?: Math.round(pos.x).toDouble(); p0 = null
        val pas = if (abs(dy) > D * 0.18f || abs(vitesseCss) > 0.45f) (if (dy < 0) 1 else -1) else 0
        viser(depart + pas, (-vitesseRef * 1000 / D).toDouble())
    }

    fun boutonsDe(i: Int): List<Bouton> = when (i) {
        1 -> listOf(cGauche, cDroite); 2 -> miPresets + listOf(miPause, miAnnuler, miOk); else -> emptyList()
    }

    fun DrawScope.widget(i: Int, ms: Long) {
        when (i) { 0 -> meteo(); 1 -> chrono(); 2 -> minuteur(ms); 3 -> infos(); 4 -> bourse(); 5 -> actus() }
    }

    fun DrawScope.pileWidgets(ms: Long) {
        val L = liste(); val m = L.size; val pp = pos.x
        clipRect(0f, 0f, 460f, 460f) {
            for (i in 0 until 6) {
                val slot = L.indexOf(i)
                var r = if (slot < 0) 9.0 else if (m > 1) modulo(slot - pp, m) else slot - pp
                if (m > 1 && r > m / 2.0) r -= m
                if (m == 2 && r == -1.0 && pp - floor(pp) > 0) r = 1.0
                val ar = abs(r).toFloat()
                if (ar >= 1f) continue
                val sc = 1 - 0.1f * ar; val op = 1 - 0.65f * ar
                withTransform({ translate(0f, (r * D).toFloat()); scale(sc, sc, Offset(230f, 230f)) }) {
                    if (op < 0.999f) calque(Rect(-40f, -40f, 500f, 500f), op) { widget(i, ms) } else widget(i, ms)
                }
            }
        }
        // les points (visibles pendant un glissement)
        val a = points.a.toFloat()
        if (m > 1 && a > 0.001f) {
            val proche = modulo(Math.round(pp).toInt(), m)
            val top = 230f - (m * 19 - 10) / 2f
            for (j in 0 until m) drawCircle(if (j == proche) fg else gris, 4.5f, Offset(482f + 4.5f, top + j * 19 + 4.5f), alpha = a)
        }
    }

    fun majWidgets(now: LocalDateTime, animer: Boolean) {
        val a = animer && anim
        heure.texte(deuxChiffres(now.hour) + ":" + deuxChiffres(now.minute), 1, a)
        majMeteo(a); majInfos(now); majBourse(); majActus(); majChrono(true); majMinut(true)
    }
}

/** Géométrie des deux boîtes à l'écran. */
private class GeoWidgets(W: Float, H: Float) {
    val paysage = W / H >= 1.2f
    val VW = if (paysage) 1188f else 580f
    val VH = if (paysage) 540f else 1040f
    val k = min(W / VW, H / VH)
    val ox = (W - VW * k) / 2; val oy = (H - VH * k) / 2
    val A = if (paysage) Offset(56f, 40f) else Offset(60f, 40f)
    val B = if (paysage) Offset(630f, 40f) else Offset(60f, 540f)
    fun versB(e: Offset) = Offset((e.x - ox) / k - B.x, (e.y - oy) / k - B.y)
}

@Composable
fun CadranWidgets(
    P: Palette, animer: Boolean, vivant: Boolean, gestes: GestesWidgets? = null,
    interactif: Boolean = vivant, modifier: Modifier = Modifier,
) {
    val actifBoutons by rememberUpdatedState(interactif)
    val env = LocalEnv.current
    val reg = env.reglages.value
    val pinceau = rememberPinceau()
    val moteur = rememberMoteur()
    val vue = remember(P, pinceau, reg.animations) { VueWidgets(pinceau, moteur, P, reg.animations, env) }
    SideEffect { vue.vivant = vivant }
    val now = minuteCourante(env)
    LaunchedEffect(vue, reg.pileWidgets) { vue.configurerPile() }
    LaunchedEffect(vue, reg.widget) { if (reg.widget != vue.widgetCourant && reg.widget in reg.pileWidgets) vue.allerWidget(reg.widget) }
    LaunchedEffect(vue, now, env.meteo.value, env.bourse.value, env.actus.value) { vue.majWidgets(now, animer && vivant) }
    // chrono (toutes les 41 ms quand il tourne) et minuteur
    LaunchedEffect(vue, vivant) {
        while (true) {
            val w = env.widgets
            val enCours = w.debut != null
            if (vivant) { if (enCours) vue.majChrono(false); vue.majMinut(false); vue.majMinut(true) }
            delay(if (enCours || w.fin != null || w.sonne) 41 else 500)
        }
    }
    // actus : page suivante toutes les 10 s
    LaunchedEffect(vue, vivant) { while (true) { delay(10_000); vue.tourneActus() } }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val W = constraints.maxWidth.toFloat(); val H = constraints.maxHeight.toFloat()
        val geo = remember(W, H) { GeoWidgets(W, H) }
        val dens = pinceau.density.density
        val elastique = { dx: Float -> val d = W * 0.22f; val x = abs(dx); sign(dx) * d * (1 - 1 / (x / d * 0.6f + 1)) }
        if (gestes != null) SideEffect {
            gestes.dansPile = { e -> val b = geo.versB(e); b.x in 0f..460f && b.y in 0f..460f }
            gestes.suivre = { dy -> vue.suivre(dy / geo.k, { elastique(it * geo.k) / geo.k }) }
            gestes.relacher = { dy, v -> vue.relacher(dy / geo.k, v / dens, v / geo.k) }
            gestes.changer = { vue.changerWidget(it) }
            gestes.toucher = { e ->
                val b = geo.versB(e)
                val ligne = if (vue.courant() == 4 && b.x in 0f..460f) vue.bLignes.firstOrNull { b.y >= it.c - 32 && b.y < it.c + 32 } else null
                if (ligne != null) { env.ouvrirFiche(ligne.t.id); true } else false
            }
        }
        Canvas(
            Modifier.fillMaxSize().pointerInput(vue, geo) {
                // les boutons des widgets : on garde le doigt pour nous (pas d'appui long, pas de glissement)
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!actifBoutons) return@awaitEachGesture
                    val b = geo.versB(down.position)
                    val bt = vue.boutonsDe(vue.courant()).firstOrNull { it.contient(b) } ?: return@awaitEachGesture
                    if (abs(vue.pos.x - vue.pos.t) > 0.01) return@awaitEachGesture
                    down.consume(); vue.presse = bt; moteur.redessiner()
                    var dedans = true
                    while (true) {
                        val ev = awaitPointerEvent()
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        ch.consume()
                        val q = geo.versB(ch.position)
                        dedans = q.x >= bt.x - 20 && q.x <= bt.x + bt.w + 20 && q.y >= bt.y - 20 && q.y <= bt.y + bt.h + 20
                        if (!ch.pressed) break
                    }
                    vue.presse = null; moteur.redessiner()
                    if (dedans) bt.action()
                }
            }
        ) {
            moteur.image
            val ms = env.ms.value
            drawRect(P.bg)
            withTransform({ translate(geo.ox + geo.A.x * geo.k, geo.oy + geo.A.y * geo.k); scale(geo.k, geo.k, Offset.Zero) }) {
                with(vue) { horloge(ms) }
            }
            withTransform({ translate(geo.ox + geo.B.x * geo.k, geo.oy + geo.B.y * geo.k); scale(geo.k, geo.k, Offset.Zero) }) {
                with(vue) { pileWidgets(ms) }
            }
        }
    }
}
