package com.standbyme.app.horloge

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

val WIDGETS = listOf("meteo", "chrono", "minuteur", "infos", "bourse", "actus")
val NOMS_WIDGETS = listOf("Météo", "Chrono", "Minuteur", "Infos", "Bourse", "Actus")
val DESCR_WIDGETS = listOf(
    "Température, prévisions sur 4 jours", "Avec les tours", "Préréglages de 1 à 30 min",
    "Date, soleil, humidité, air", "Indices et tech US, en direct", "Les titres de franceinfo",
)

/** Tout ce qui est sauvegardé (équivalent de "etat" dans le HTML). */
data class Reglages(
    val cur: Int = 0,
    val pal: List<Int> = List(Cadran.entries.size) { 0 },
    val actifs: List<Boolean> = List(Cadran.entries.size) { true },
    val ordre: List<Int> = Cadran.entries.indices.toList(),
    val titres: Boolean = true,
    val animations: Boolean = true,
    val trotteuseFluide: Boolean = true,
    val lieu: String = Demo.LIEU,
    val widget: Int = 0,
    val widgetsActifs: List<Boolean> = List(6) { true },
    val ordreWidgets: List<Int> = (0 until 6).toList(),
) {
    /** Cadrans visibles en glissant, dans l'ordre choisi. */
    val ordreActifs: List<Int> get() = ordre.filter { actifs[it] }
    val pileWidgets: List<Int> get() = ordreWidgets.filter { widgetsActifs[it] }
    fun palette(c: Cadran): Palette = PALETTES.getValue(c)[pal[c.ordinal]]

    /** Corrige un état lu sur le disque (ordre valide, au moins un cadran et un widget). */
    fun valide(): Reglages {
        val n = Cadran.entries.size
        val o = ordreValide(ordre, n); val ow = ordreValide(ordreWidgets, 6)
        val a = if (actifs.size == n && actifs.any { it }) actifs else List(n) { true }
        val wa = if (widgetsActifs.size == 6 && widgetsActifs.any { it }) widgetsActifs else List(6) { true }
        val p = List(n) { i -> pal.getOrElse(i) { 0 }.coerceIn(0, 3) }
        var c = cur.coerceIn(0, n - 1); if (!a[c]) c = o.first { a[it] }
        return copy(cur = c, pal = p, actifs = a, ordre = o, widget = widget.coerceIn(0, 5), widgetsActifs = wa, ordreWidgets = ow,
            lieu = lieu.trim().take(24).ifEmpty { Demo.LIEU })
    }
}

/** Garde un ordre valide (chaque élément une seule fois, les nouveaux ajoutés à la fin). */
fun ordreValide(o: List<Int>, n: Int): List<Int> {
    val vus = LinkedHashSet<Int>()
    for (v in o) if (v in 0 until n) vus.add(v)
    for (i in 0 until n) vus.add(i)
    return vus.toList()
}

fun <T> List<T>.deplace(de: Int, vers: Int): List<T> = toMutableList().apply { add(vers, removeAt(de)) }

/** Chrono et minuteur : état partagé, qui continue même quand le widget n'est pas affiché. */
class EtatWidgets {
    // chrono
    var debut by mutableStateOf<Long?>(null)
    var cumul by mutableLongStateOf(0L)
    val tours = mutableStateListOf<Long>()
    fun tempsChrono(now: Long) = cumul + (debut?.let { now - it } ?: 0L)
    fun actionChrono(a: String, now: Long) {
        when {
            a == "demarrer" && debut == null -> debut = now
            a == "arreter" && debut != null -> { cumul += now - debut!!; debut = null }
            a == "tour" && debut != null -> tours.add(0, tempsChrono(now))
            a == "reinit" -> { cumul = 0; tours.clear() }
        }
    }

    // minuteur
    var duree by mutableLongStateOf(300_000L)
    var fin by mutableStateOf<Long?>(null)
    var reste by mutableLongStateOf(300_000L)
    var pause by mutableStateOf(false)
    var sonne by mutableStateOf(false)
    var compteurSonnerie by mutableIntStateOf(0)
    fun resteMinut(now: Long) = fin?.let { maxOf(0L, it - now) } ?: reste
    fun actionMinut(a: String, now: Long, v: Long = 0) {
        when (a) {
            "lancer" -> { duree = v; reste = v; fin = now + v; pause = false }
            "pause" -> if (fin != null) { reste = fin!! - now; fin = null; pause = true }
            "reprendre" -> { fin = now + reste; pause = false }
            "annuler" -> { fin = null; pause = false; reste = duree }
            "ok" -> { sonne = false; reste = duree }
        }
    }
    /** À appeler régulièrement : renvoie true quand le minuteur vient de finir. */
    fun tick(now: Long): Boolean {
        val f = fin ?: return false
        if (now >= f) { fin = null; reste = 0; sonne = true; return true }
        return false
    }
}

fun fmtChrono(ms: Long): String {
    val cs = (ms / 10) % 100; val s = (ms / 1000) % 60; val mn = ms / 60000
    return "${deuxChiffres(mn.toInt())}:${deuxChiffres(s.toInt())},${deuxChiffres(cs.toInt())}"
}
fun fmtMinut(ms: Long): String {
    val t = ((ms + 999) / 1000); val h = t / 3600; val mn = (t / 60) % 60; val s = t % 60
    return if (h > 0) "$h:${deuxChiffres(mn.toInt())}:${deuxChiffres(s.toInt())}" else "${deuxChiffres(mn.toInt())}:${deuxChiffres(s.toInt())}"
}
