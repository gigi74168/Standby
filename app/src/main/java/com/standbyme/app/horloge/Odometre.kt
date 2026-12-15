package com.standbyme.app.horloge

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.font.FontFamily
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/* ================= ODOMÈTRE : chiffres qui défilent =================
   Chaque colonne roule sur un tambour peu profond (4 chiffres, rayon 0,9 × hauteur), avec des ressorts
   (roulement 280 / 22, largeur 380 / 22) et 70 ms de décalage par colonne (la retenue part de la droite). */

val RESSORT_ROULE = 280.0 to 22.0
val RESSORT_LARGEUR = 380.0 to 22.0
val RESSORT_PILE = 260.0 to 24.0
const val DECALAGE_COLONNE = 0.070

/** Un ressort amorti. Sans animations : amorti critique (pas de rebond). */
class Ressort(x0: Double, kc: Pair<Double, Double>, anim: Boolean) {
    var x = x0; var v = 0.0; var t = x0
    val k = kc.first
    val c = if (anim) kc.second else 2 * sqrt(kc.first)
    fun pas(dt: Double) { val a = -k * (x - t) - c * v; v += a * dt; x += v * dt }
    val repos get() = abs(x - t) < 5e-4 && abs(v) < 5e-3
    fun poser() { x = t; v = 0.0 }
}

/** Quelque chose qui bouge image par image. */
interface Anime {
    fun pas(dt: Double)
    /** true quand c'est fini. */
    fun auRepos(): Boolean
}

/** Une seule boucle d'images, qui s'arrête dès que plus rien ne bouge. */
class Moteur {
    private val actifs = LinkedHashSet<Anime>()
    var enCours by mutableStateOf(false); private set
    /** Lu par les dessins : change à chaque image tant que quelque chose bouge. */
    var image by mutableLongStateOf(0L); private set

    fun animer(o: Anime) { actifs.add(o); enCours = true }
    fun redessiner() { image++ }

    internal fun image(dt: Double) {
        for (o in actifs.toList()) {
            repeat(4) { o.pas(dt / 4) }
            if (o.auRepos()) actifs.remove(o)
        }
        image++
        if (actifs.isEmpty()) enCours = false
    }
}

@Composable
fun rememberMoteur(): Moteur {
    val m = remember { Moteur() }
    LaunchedEffect(m.enCours) {
        if (!m.enCours) return@LaunchedEffect
        var avant = -1L
        while (m.enCours) {
            withFrameNanos { t ->
                val dt = if (avant < 0) 1.0 / 60 else min((t - avant) / 1e9, 1.0 / 30)
                avant = t
                m.image(dt)
            }
        }
    }
    return m
}

/** Un élément fixe de l'odomètre (":", "°", "↑"…), dessiné à partir de la ligne de base b. */
class Fixe(val largeur: Float, val dessin: DrawScope.(b: Float) -> Unit)

class Odometre(
    private val p: Pinceau,
    private val moteur: Moteur,
    var x: Float, val base: Float,
    /** -1 : aligné à gauche, 0 : centré, 1 : aligné à droite. */
    val align: Int,
    val fs: Float, val poids: Int, val couleur: Color, val cap: Float,
    val famille: FontFamily = p.polices.sys,
    val sx: Float = 1f, val espace: Float = 0f,
    /** Mesure à l'encre (police de chiffres intégrée) plutôt qu'à l'avance. */
    val encre: Metrique? = null,
    val tabulaire: Boolean = false,
    val prefixe: String? = null, val suffixe: String? = null,
    val zeros: Boolean = false,
    val anim: Boolean = true,
    val fixe: ((Char) -> Fixe)? = null,
) {
    val H = (cap * 1.32f).roundToInt().toFloat()
    val base0 = (H - cap) / 2 + cap
    private class Met(var w: Float, var dx: Float)
    private val met = HashMap<String, Met>()

    init {
        for (ch in "0123456789-") {
            val s = ch.toString()
            met[s] = if (encre != null) {
                val (gauche, droite) = encre.boiteNav(s, fs)   // comme measureText du navigateur
                Met((gauche + droite) * sx + espace, espace / 2 + gauche * sx)
            } else Met(p.largeur(s, fs, poids, famille) * sx, 0f)
        }
        if (tabulaire) {
            val m = "0123456789".maxOf { met.getValue(it.toString()).w }
            for (c in "0123456789") { val mm = met.getValue(c.toString()); mm.dx = (m - mm.w) / 2; mm.w = m }
        }
        met[""] = Met(0f, 0f)
    }
    private fun mesure(lab: String) = met[lab] ?: met.getValue("0")

    inner class Colonne(val compte: Int) : Anime {
        val labels = HashMap<Long, String>()
        var force: String? = null
        val s = Ressort(0.0, RESSORT_ROULE, anim)
        val w = Ressort(0.0, RESSORT_LARGEUR, anim)
        var plein = 1f
        var attente = 0.0

        fun label(i: Long): String {
            force?.let { return it }
            if (compte == 0) return labels[i] ?: ""
            if (i < 0 || (compte > 1 && i == 0L && !zeros)) return ""
            return (((i % 10) + 10) % 10).toString()
        }
        override fun pas(dt: Double) {
            if (attente > 0) { attente -= dt; return }
            s.pas(dt); w.pas(dt)
        }
        override fun auRepos() = attente <= 0 && s.repos && w.repos
        fun largeur() = max(0f, w.x.toFloat())

        fun DrawScope.dessiner(x0: Float, top: Float, alpha: Float) {
            val R = H * 0.9f; val xs = s.x; val b0 = floor(xs).toLong() - 1
            val lw = largeur(); val r = min(1f, if (plein > 0) lw / plein else 0f)
            val opCol = (r * 1.5f - 0.2f).coerceIn(0f, 1f) * alpha
            if (opCol <= 0f) return
            val px = abs(s.v) * H
            val etire = 1f + min(px * 0.00005, 0.16).toFloat()
            withTransform({
                translate(x0, top)
                scale(0.45f + 0.55f * r, etire, Offset(lw / 2, H / 2))
            }) {
                for (k in 0..3) {
                    val i = b0 + k; val lab = label(i)
                    if (lab.isEmpty()) continue
                    val a = ((i - xs) * H / R).coerceIn(-1.5, 1.5); val c = cos(a).toFloat()
                    val op = max(0f, c * c * c) * ((1 - abs(i - xs).toFloat()) * 1.6f).coerceIn(0f, 1f)
                    if (op <= 0.001f) continue
                    val m = mesure(lab)
                    val ty = (R * sin(a)).toFloat()
                    withTransform({
                        translate(0f, ty)
                        scale(1f, c, Offset(0f, H / 2))
                        translate(m.dx, base0)
                        scale(sx, 1f, Offset.Zero)
                    }) {
                        with(p) { texte(lab, 0f, 0f, fs, poids, couleur, famille = famille, alpha = op * opCol) }
                    }
                }
            }
        }
    }

    private sealed class Element
    private class ElFixe(val f: Fixe) : Element()
    private class ElCol(val c: Colonne) : Element()
    private val elements = ArrayList<Element>()
    private val cols = ArrayList<Colonne>()
    private var pret = false
    private var signe: Colonne? = null
    private var chiffres: List<Colonne> = emptyList()

    private fun fixeDefaut(c: Char): Fixe {
        val t = c.toString()
        return Fixe(p.largeur(t, fs, poids, famille) + 1) { b -> with(p) { texte(t, 0f, b, fs, poids, couleur, famille = famille) } }
    }
    private fun ajouterFixe(c: Char) { elements.add(ElFixe((fixe ?: ::fixeDefaut)(c))) }
    private fun ajouterTexteFixe(s: String) { for (c in s) ajouterFixe(c) }
    private fun colonne(compte: Int): Colonne { val c = Colonne(compte); elements.add(ElCol(c)); cols.add(c); return c }

    private fun lancer(col: Colonne, delai: Double, animer: Boolean) {
        if (!animer) { col.attente = 0.0; col.s.poser(); col.w.poser(); moteur.redessiner() }
        else { col.attente = delai; moteur.animer(col) }
    }

    /** Mode « pas » (heure, minuteur) : un chiffre qui change avance d'un cran, vers le haut (+1) ou le bas (-1). */
    fun texte(chaine: String, sens: Int, animer0: Boolean) {
        var animer = animer0 && anim
        val ch = chaine.filter { it.isDigit() }
        if (!pret || ch.length != cols.size) {
            elements.clear(); cols.clear()
            for (c in chaine) if (c.isDigit()) colonne(0) else ajouterFixe(c)
            pret = true; animer = false
        }
        ch.forEachIndexed { j, c ->
            val d = c.toString(); val col = cols[j]
            val tr = Math.round(col.s.t)
            val cur = col.labels[tr]
            if (cur == d) return@forEachIndexed
            val pos = if (cur == null) 0L else tr + sens
            col.labels[pos] = d; col.s.t = pos.toDouble()
            val m = mesure(d).w
            col.w.t = m.toDouble(); col.plein = m
            col.labels.keys.filter { abs(it - pos) > 3 }.forEach { col.labels.remove(it) }
            lancer(col, (ch.length - 1 - j) * DECALAGE_COLONNE, animer)
        }
    }

    /** Mode « compteur » (températures) : vrai odomètre, la retenue roule de droite à gauche. */
    fun nombre(v: Long?, animer0: Boolean, nbCols: Int = 2) {
        var animer = animer0 && anim
        if (!pret) {
            elements.clear(); cols.clear()
            prefixe?.let { ajouterTexteFixe(it) }
            signe = colonne(0)
            val cs = ArrayList<Colonne>()
            for (c in nbCols - 1 downTo 0) cs.add(0, colonne(c + 1))
            chiffres = cs
            suffixe?.let { ajouterTexteFixe(it) }
            pret = true; animer = false
        }
        val inconnu = v == null; val a = if (v == null) 0L else abs(v)
        val sg = if (!inconnu && v!! < 0) "-" else ""
        signe!!.apply {
            labels[0] = sg; s.t = 0.0; w.t = mesure(sg).w.toDouble(); plein = mesure("-").w
            lancer(this, 0.0, animer)
        }
        chiffres.forEachIndexed { c, col ->
            col.force = if (inconnu) (if (c < 2) "-" else "") else null
            val t = a / 10.0.pow(c).toLong()
            val visible = if (inconnu) c < 2 else (c == 0 || t > 0 || zeros)
            val d = t - col.s.x
            if (abs(d) > 25) col.s.x += ((d - sign(d) * 15) / 10).toLong() * 10.0
            col.s.t = t.toDouble()
            val lab = if (inconnu) "-" else (t % 10).toString()
            col.w.t = if (visible) mesure(lab).w.toDouble() else 0.0
            if (visible) col.plein = mesure(lab).w
            lancer(col, c * DECALAGE_COLONNE, animer)
        }
    }

    /** Largeur actuelle (comme offsetWidth). */
    fun largeur(): Float = elements.sumOf {
        when (it) { is ElFixe -> it.f.largeur.toDouble(); is ElCol -> it.c.largeur().toDouble() }
    }.toFloat()

    fun DrawScope.dessiner(alpha: Float = 1f) {
        val total = largeur()
        var cx = when { align > 0 -> x - total; align == 0 -> x - total / 2; else -> x }
        val top = base - base0
        for (e in elements) when (e) {
            is ElFixe -> {
                if (alpha >= 0.999f) translate(cx, top) { e.f.dessin(this, base0) }
                else calque(androidx.compose.ui.geometry.Rect(cx, top, cx + e.f.largeur + fs, top + H), alpha) { translate(cx, top) { e.f.dessin(this, base0) } }
                cx += e.f.largeur
            }
            is ElCol -> { with(e.c) { dessiner(cx, top, alpha) }; cx += e.c.largeur() }
        }
    }
}
