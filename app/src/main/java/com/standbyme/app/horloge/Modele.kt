package com.standbyme.app.horloge

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.roundToInt

/* Cadrans, palettes et petits outils couleur (repris de horloge-ecran-de-veille.html, v2.1). */

const val VERSION_DESIGN = "2.1"

enum class Cadran(val nom: String, val descr: String) {
    ANALOG("Classique", "Aiguilles et graduations"),
    GROTESK("Grotesk", "Chiffres étroits"),
    SERIF("Serif", "Chiffres à empattements"),
    ARRONDI("Arrondi", "Chiffres arrondis"),
    FLIP("Flip", "Palettes rétro qui basculent"),
    METEO("Météo", "Le temps en direct"),
    SOLEIL("Soleil", "Lever et coucher sur les Alpes"),
    WIDGETS("Widgets", "Horloge + pile de widgets"),
}

/** Une palette : seuls les champs utiles au cadran sont remplis. */
data class Palette(
    val nom: String,
    val bg: Color,
    val fg: Color,
    val minute: Color = fg,
    val accent: Color = fg,
    val tuile: Color = bg,
    val teinte: Color? = null,
    val force: Float = 0f,
    val modeCiel: Boolean = false,
    val ciel: List<Color>? = null,
    val roche: Color = bg,
    val neige: Color = fg,
    val gris: Color = fg,
    val rouge: Boolean = false,
)

fun hex(s: String): Color {
    val n = s.removePrefix("#").toLong(16)
    return Color(((n shr 16) and 255).toInt(), ((n shr 8) and 255).toInt(), (n and 255).toInt())
}

/** hsl(h, s%, l%) comme en CSS. */
fun hsl(h: Float, s: Float, l: Float, a: Float = 1f): Color {
    val sn = s / 100f; val ln = l / 100f
    val c = (1f - abs(2f * ln - 1f)) * sn
    val hp = ((h % 360f) + 360f) % 360f / 60f
    val x = c * (1f - abs(hp % 2f - 1f))
    val (r1, g1, b1) = when {
        hp < 1 -> Triple(c, x, 0f); hp < 2 -> Triple(x, c, 0f); hp < 3 -> Triple(0f, c, x)
        hp < 4 -> Triple(0f, x, c); hp < 5 -> Triple(x, 0f, c); else -> Triple(c, 0f, x)
    }
    val m = ln - c / 2f
    return Color(r1 + m, g1 + m, b1 + m, a)
}

private fun palAnalog(nom: String, h: Float, s: Float): Palette {
    val st = (s * 0.83f).roundToInt().toFloat()
    return Palette(nom, bg = hsl(h, s, 16f), fg = hsl(h, st, 79f), minute = hsl(h, st, 79f, 0.40f), accent = hsl(h, s, 41f))
}

val PALETTES: Map<Cadran, List<Palette>> = mapOf(
    Cadran.ANALOG to listOf(palAnalog("Vert", 141f, 41f), palAnalog("Violet", 252f, 36f), palAnalog("Orange", 24f, 58f), palAnalog("Gris", 220f, 6f)),
    Cadran.GROTESK to listOf(
        Palette("Jaune", hex("#17273E"), hex("#F8D255")), Palette("Corail", hex("#38161A"), hex("#FF8E78")),
        Palette("Citron", hex("#152D1F"), hex("#C9EE6C")), Palette("Blanc", hex("#1C1C1E"), hex("#F2F2F2")),
    ),
    Cadran.SERIF to listOf(
        Palette("Menthe", hex("#3F330B"), hex("#B7D2BF")), Palette("Rose", hex("#2D1631"), hex("#F2B8CF")),
        Palette("Crème", hex("#13233A"), hex("#F1E4C6")), Palette("Or", hex("#1D1D1F"), hex("#E3C27B")),
    ),
    Cadran.ARRONDI to listOf(
        Palette("Rose", hex("#192B35"), hex("#F6C8D3")), Palette("Lavande", hex("#231B3A"), hex("#CBB9FF")),
        Palette("Pêche", hex("#33221A"), hex("#FFC59B")), Palette("Aqua", hex("#0F2A2A"), hex("#8FEFD6")),
    ),
    Cadran.FLIP to listOf(
        Palette("Classique", hex("#000000"), hex("#F2F2F2"), tuile = hex("#1D1D1F")),
        Palette("Rétro", hex("#15100B"), hex("#F4D9A6"), tuile = hex("#2E241B")),
        Palette("Cerise", hex("#0F0507"), hex("#FFD3DA"), tuile = hex("#3A0E16")),
        Palette("Océan", hex("#050D1A"), hex("#A6D6FF"), tuile = hex("#13233D")),
    ),
    Cadran.METEO to listOf(
        Palette("Auto", hex("#3A4256"), Color.White, force = 0f),
        Palette("Graphite", hex("#1C1C1E"), Color.White, teinte = hex("#1C1C1E"), force = 0.65f),
        Palette("Nuit", hex("#0B1A3A"), Color.White, teinte = hex("#0A1636"), force = 0.5f),
        Palette("Prune", hex("#2A1740"), Color.White, teinte = hex("#2A1740"), force = 0.45f),
    ),
    Cadran.SOLEIL to listOf(
        Palette("Alpes", hex("#3C6E9E"), hex("#F4F1EC"), modeCiel = true, roche = hex("#141823")),
        Palette("Nuit", hex("#0B1124"), hex("#E9EEF8"), ciel = listOf(hex("#070B18"), hex("#1B2346")), roche = hex("#0B0F1C"), neige = hex("#AFC3E8")),
        Palette("Brume", hex("#56667A"), hex("#FBF6F1"), ciel = listOf(hex("#56667A"), hex("#C2AFA9")), roche = hex("#2A3140"), neige = hex("#F1E7E1")),
        Palette("Encre", hex("#16161A"), hex("#EDEDED"), ciel = listOf(hex("#101014"), hex("#24242A")), roche = hex("#08080A"), neige = hex("#CFCFD6")),
    ),
    Cadran.WIDGETS to listOf(
        Palette("Noir", hex("#000000"), hex("#FFFFFF"), gris = hex("#8E8E93")),
        Palette("Nuit", hex("#000000"), hex("#FF3B30"), gris = hex("#7A1F1A"), rouge = true),
        Palette("Graphite", hex("#1C1C1E"), hex("#FFFFFF"), gris = hex("#98989D")),
        Palette("Bleu", hex("#0A1428"), hex("#EAF2FF"), gris = hex("#7D8AA5")),
    ),
)

/** Mélange linéaire de deux couleurs (f = part de b), comme rgbMix / melange. */
fun mix(a: Color, b: Color, f: Float): Color = Color(
    a.red * (1 - f) + b.red * f, a.green * (1 - f) + b.green * f, a.blue * (1 - f) + b.blue * f, 1f,
)
fun Color.a(alpha: Float): Color = copy(alpha = alpha)
fun borne01(v: Float) = v.coerceIn(0f, 1f)

/** Générateur pseudo-aléatoire stable (mêmes nuages / étoiles / montagnes à chaque fois). */
class Alea(graine: Long) {
    private var g = graine
    fun suivant(): Float { g = (g * 16807) % 2147483647; return (g.toDouble() / 2147483647.0).toFloat() }
}

/** Crête de montagne (déplacement du point milieu) : valeurs 0..1. */
fun crete(graine: Long, n: Int, rugosite: Float): FloatArray {
    val r = Alea(graine); val p = FloatArray(n + 1)
    p[0] = r.suivant() * 0.4f; p[n] = r.suivant() * 0.4f
    var pas = n; var amp = 1f
    while (pas > 1) {
        var i = pas / 2
        while (i < n) { p[i] = (p[i - pas / 2] + p[i + pas / 2]) / 2f + (r.suivant() * 2 - 1) * amp; i += pas }
        pas /= 2; amp *= rugosite
    }
    val mn = p.min(); val mx = p.max()
    return FloatArray(n + 1) { (p[it] - mn) / (mx - mn) }
}

/** Couleurs du ciel selon la hauteur du soleil (-1 = minuit, 1 = midi). */
private val CIEL = listOf(
    Triple(-1f, "#04060E", "#0A1024"), Triple(-0.18f, "#080C22", "#1A1D45"), Triple(-0.04f, "#1D2156", "#7A4A78"),
    Triple(0.03f, "#2E3F7E", "#E88A5E"), Triple(0.15f, "#3A66AA", "#F2BC86"), Triple(0.4f, "#2D6DB6", "#9CCBF0"), Triple(1f, "#2566B3", "#A9D5F6"),
)
fun couleursCiel(h: Float): Pair<Color, Color> {
    var k = 0
    while (k < CIEL.size - 2 && h > CIEL[k + 1].first) k++
    val (h0, a0, b0) = CIEL[k]; val (h1, a1, b1) = CIEL[k + 1]
    val f = ((h - h0) / (h1 - h0)).coerceIn(0f, 1f)
    return mix(hex(a0), hex(a1), f) to mix(hex(b0), hex(b1), f)
}
