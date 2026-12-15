package com.standbyme.app.horloge

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.IsoFields
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.tan

/*
 * Données affichées par les cadrans.
 * Le backend n'est pas encore branché : tout ce qui vient d'internet (météo, bourse, actus)
 * est remplacé par des données de démonstration fixes (objet Demo, en bas du fichier).
 * L'heure, la date et le lever / coucher du soleil sont réels (calculés sur l'appareil).
 */

const val LATITUDE = 46.06
const val LONGITUDE = 6.53

val JOURS = listOf("DIM.", "LUN.", "MAR.", "MER.", "JEU.", "VEN.", "SAM.")
val JOURS_MIN = listOf("Dimanche", "Lundi", "Mardi", "Mercredi", "Jeudi", "Vendredi", "Samedi")
val JOURS_COURTS = listOf("Dim.", "Lun.", "Mar.", "Mer.", "Jeu.", "Ven.", "Sam.")
val MOIS_MIN = listOf("janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre")

/** Jour de la semaine façon JavaScript : 0 = dimanche. */
val LocalDateTime.jourJs: Int get() = dayOfWeek.value % 7
val LocalDate.jourJs: Int get() = dayOfWeek.value % 7

fun deuxChiffres(n: Int) = n.toString().padStart(2, '0')
fun texteDate(n: LocalDateTime) = "${JOURS[n.jourJs]} ${n.dayOfMonth}"
fun msJour(n: LocalDateTime): Long = n.toLocalTime().toNanoOfDay() / 1_000_000

/* ---------- Météo ---------- */
data class Jour(val jour: Int, val code: Int, val max: Int, val min: Int)
data class Heure(val quand: Long, val t: Int, val code: Int, val jour: Boolean, val pluie: Float)
data class Meteo(
    val temp: Int?, val code: Int?, val jourActuel: Boolean, val humidite: Int?, val tMax: Int?, val tMin: Int?,
    val aqi: Int?, val quotidien: List<Jour>, val horaire: List<Heure>?,
)

fun typeIcone(c: Int?, jour: Boolean): String = when {
    c == null -> "vide"
    c <= 1 -> if (jour) "soleil" else "lune"
    c == 2 -> if (jour) "soleilNuage" else "luneNuage"
    c == 3 -> "nuage"
    c == 45 || c == 48 -> "brouillard"
    c >= 95 -> "orage"
    (c in 71..77) || c == 85 || c == 86 -> "neige"
    else -> "pluie"
}

fun libelleMeteo(c: Int?, jour: Boolean): String = when {
    c == null -> "Météo…"
    c == 0 -> if (jour) "Ciel dégagé" else "Nuit claire"
    c == 1 -> if (jour) "Plutôt ensoleillé" else "Plutôt dégagé"
    c == 2 -> "Partiellement nuageux"
    c == 3 -> "Couvert"
    c == 45 || c == 48 -> "Brouillard"
    c in 51..55 -> "Bruine"
    c == 56 || c == 57 || c == 66 || c == 67 -> "Pluie verglaçante"
    c in 61..65 -> "Pluie"
    c in 71..75 -> "Neige"
    c == 77 -> "Grains de neige"
    c in 80..82 -> "Averses"
    c == 85 || c == 86 -> "Averses de neige"
    c == 95 -> "Orage"
    else -> "Orage et grêle"
}

fun precipite(c: Int?) = c != null && ((c in 51..67) || (c in 71..86) || c >= 95)
fun estNeige(c: Int?) = c != null && ((c in 71..77) || c == 85 || c == 86)

data class Pluie(val valeur: String, val label: String, val type: String)
fun prochainePluie(m: Meteo, now: Long): Pluie {
    val h = m.horaire ?: return Pluie("--", "Pluie", "pluie")
    if (precipite(m.code)) return if (estNeige(m.code)) Pluie("En cours", "Neige", "neige") else Pluie("En cours", "Pluie", "pluie")
    val i0 = maxOf(0, h.indexOfFirst { it.quand > now })
    for (i in i0 until minOf(h.size, i0 + 24)) {
        val x = h[i]
        if (x.pluie >= 0.1f || precipite(x.code)) {
            val n = maxOf(1, ((x.quand - now) / 3600000.0).roundToInt())
            val neige = estNeige(x.code)
            return Pluie("Dans $n h", if (neige) "Neige" else "Pluie", if (neige) "neige" else "pluie")
        }
    }
    return Pluie("Pas de pluie", "Sur 24 h", "sec")
}

fun qualiteAir(v: Int?): String = when {
    v == null -> "--"
    v < 20 -> "Bonne"; v < 40 -> "Correcte"; v < 60 -> "Moyenne"; v < 80 -> "Médiocre"; v < 100 -> "Mauvaise"
    else -> "Très mauvaise"
}

/** Type d'ambiance du fond météo. */
fun typeAmbiance(c: Int?): String = when {
    c == null -> "nuages"
    c <= 1 -> "clair"; c == 2 -> "nuages"; c == 3 -> "couvert"
    c == 45 || c == 48 -> "brouillard"
    c >= 95 -> "orage"
    estNeige(c) -> "neige"
    else -> "pluie"
}

/* ---------- Lever / coucher du soleil (calcul astronomique, sans internet) ---------- */
data class Soleil(val lever: Long, val coucher: Long)
fun soleilDuJour(d: LocalDate): Soleil {
    val base = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val n = d.dayOfYear
    val g = 2 * PI / 365 * (n - 1)
    val eq = 229.18 * (0.000075 + 0.001868 * cos(g) - 0.032077 * sin(g) - 0.014615 * cos(2 * g) - 0.040849 * sin(2 * g))
    val dec = 0.006918 - 0.399912 * cos(g) + 0.070257 * sin(g) - 0.006758 * cos(2 * g) + 0.000907 * sin(2 * g) -
        0.002697 * cos(3 * g) + 0.00148 * sin(3 * g)
    val lat = LATITUDE * PI / 180
    val cosH = cos(90.833 * PI / 180) / (cos(lat) * cos(dec)) - tan(lat) * tan(dec)
    val ha = acos(cosH.coerceIn(-1.0, 1.0)) * 180 / PI
    return Soleil(
        base + ((720 - 4 * (LONGITUDE + ha) - eq) * 60000).roundToLong(),
        base + ((720 - 4 * (LONGITUDE - ha) - eq) * 60000).roundToLong(),
    )
}

fun versLocal(ms: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault())
fun versMs(t: LocalDateTime): Long = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
fun hm(ms: Long): String { val x = versLocal(ms); return "${deuxChiffres(x.hour)}:${deuxChiffres(x.minute)}" }

fun semaineISO(d: LocalDate): Int = d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)

/* ---------- Nombres à la française ---------- */
private fun groupes(n: Long): String {
    val s = abs(n).toString(); val b = StringBuilder()
    s.forEachIndexed { i, c -> if (i > 0 && (s.length - i) % 3 == 0) b.append(' '); b.append(c) }
    return (if (n < 0) "-" else "") + b
}
fun fmt2(v: Double): String {
    val c = (abs(v) * 100).roundToLong()
    return (if (v < 0 && c != 0L) "-" else "") + groupes(c / 100) + "," + deuxChiffres((c % 100).toInt())
}
fun fmtPrix(v: Double): String = if (v >= 1000) groupes(v.roundToLong()) else fmt2(v)
fun fmtVar(p: Double): String = (if (p >= 0) "+" else "−") + fmt2(abs(p)) + " %"

/* ---------- Bourse ---------- */
data class Titre(val id: String, val nom: String, val indice: Boolean = false)
val BOURSE = listOf(
    Titre("FCHI", "CAC 40", true), Titre("GSPC", "S&P 500", true), Titre("IXIC", "Nasdaq", true),
    Titre("AAPL", "Apple"), Titre("NVDA", "Nvidia"), Titre("MSFT", "Microsoft"),
)
data class Cours(val prix: Double, val prec: Double, val closes: List<Double>, val quand: Long, val devise: String)
data class Actu(val titre: String, val quand: Long)

/** Regroupe les points (≤ n) ; le dernier point reste le cours actuel. */
fun regrouper(v: List<Double>, n: Int): List<Double> {
    if (v.size <= n) return v
    val r = ArrayList<Double>()
    for (i in 0 until n) {
        val a = i * v.size / n; val b = maxOf(a + 1, (i + 1) * v.size / n)
        r.add(v.subList(a, b).sum() / (b - a))
    }
    r[r.size - 1] = v.last()
    return r
}

/* ================= Données de démonstration (backend pas encore relié) ================= */
object Demo {
    const val LIEU = "Marnaz"

    fun meteo(now: LocalDateTime): Meteo {
        val aujourdhui = now.toLocalDate()
        val codes = listOf(2, 61, 3, 71, 0); val max = listOf(5, 7, 4, 1, 3); val min = listOf(-2, 1, 0, -4, -5)
        val quotidien = (0 until 5).map { Jour(aujourdhui.plusDays(it.toLong()).jourJs, codes[it], max[it], min[it]) }
        val debut = now.withMinute(0).withSecond(0).withNano(0)
        val horaire = (0 until 48).map { k ->
            val t = debut.plusHours(k.toLong())
            Heure(versMs(t), 3, if (k == 7) 61 else 2, t.hour in 8..16, if (k == 7) 0.4f else 0f)
        }
        return Meteo(3, 2, true, 81, 5, -2, 18, quotidien, horaire)
    }

    private class Serie(val prix: Double, val prec: Double, val base: Double, val amp: Double)
    private val SERIES = mapOf(
        "FCHI" to Serie(8142.37, 8098.12, 8098.0, 60.0), "GSPC" to Serie(6834.5, 6861.9, 6862.0, -40.0),
        "IXIC" to Serie(23410.8, 23298.4, 23298.0, 150.0), "AAPL" to Serie(287.42, 284.1, 284.0, 4.0),
        "NVDA" to Serie(182.65, 186.3, 186.0, -5.0), "MSFT" to Serie(512.08, 509.77, 509.7, 3.0),
    )

    /** Une courbe de démonstration (n points), qui finit sur le cours actuel. */
    fun courbe(id: String, n: Int = 60): List<Double> {
        val s = SERIES.getValue(id)
        return List(n) { i ->
            if (i == n - 1) s.prix else {
                val t = i.toDouble() / (n - 1)
                val v = s.base + s.amp * (t + 0.35 * sin(t * 9 + id.length)) + (s.prix - s.base - s.amp) * t
                (v * 100).roundToLong() / 100.0
            }
        }
    }

    fun bourse(now: Long): Map<String, Cours> = SERIES.mapValues { (id, s) ->
        Cours(s.prix, s.prec, courbe(id), now - 120_000, if (id == "FCHI") "EUR" else "USD")
    }

    /** Points (heure, valeur) pour la fiche, selon la période "1d", "5d" ou "1mo". */
    fun points(id: String, periode: String, now: Long): List<Pair<Long, Double>> {
        val n = when (periode) { "1d" -> 60; "5d" -> 90; else -> 90 }
        val duree = when (periode) { "1d" -> 8L * 3600_000; "5d" -> 5L * 86_400_000; else -> 30L * 86_400_000 }
        val c = if (periode == "1d") courbe(id, n) else courbeLongue(id, n, periode)
        return c.mapIndexed { i, v -> (now - duree + duree * i / (n - 1)) to v }
    }

    private fun courbeLongue(id: String, n: Int, periode: String): List<Double> {
        val s = SERIES.getValue(id); val k = if (periode == "5d") 1.6 else 3.2
        return List(n) { i ->
            if (i == n - 1) s.prix else {
                val t = i.toDouble() / (n - 1)
                val v = s.prix - s.amp * k * (1 - t) + s.amp * 0.6 * sin(t * 13 + id.length) * (1 - t * 0.5)
                (v * 100).roundToLong() / 100.0
            }
        }
    }

    private val ACTUS = listOf(
        "09:42" to "Neige : la Haute-Savoie placée en vigilance jaune jusqu'à demain matin",
        "09:15" to "Le budget 2027 adopté en première lecture à l'Assemblée nationale",
        "08:58" to "Ski : les stations des Alpes ouvrent ce week-end avec un bon enneigement",
        "08:30" to "Les prix de l'énergie repartent légèrement à la baisse en décembre",
        "08:05" to "Une nouvelle ligne de bus express entre Cluses et Annecy à partir de janvier",
        "07:40" to "Tennis de table : les Bleus qualifiés pour la finale de l'Euro",
        "07:12" to "Espace : le lancement d'Ariane 6 reporté de vingt-quatre heures",
        "06:50" to "Le marché de Noël d'Annecy bat son record de fréquentation",
    )
    fun actus(now: LocalDateTime): List<Actu> = ACTUS.map { (h, t) ->
        val (hh, mm) = h.split(":").map { it.toInt() }
        Actu(t, versMs(now.toLocalDate().atTime(hh, mm)))
    }
    const val SOURCE_ACTUS = "franceinfo"
}
