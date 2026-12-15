package com.standbyme.app.horloge

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/*
 * Petits outils pour l'interface autour des cadrans (fiche, réglages, panneau couleur).
 * Les tailles du HTML sont en px CSS : ici, 1 px CSS = 1 dp, et le texte est en sp avec
 * une échelle de police fixée à 1 à la racine (pour que la mise en page reste celle du design).
 */

val BLANC_GRIS = Color(235, 235, 245)
val GRIS_CTRL = Color(118, 118, 128)

/** Style de texte du design : police système (Roboto ici), taille en px CSS. */
fun styleUi(
    polices: Polices, taille: Float, poids: Int, couleur: Color = Color.White,
    espacement: Float = 0f, tabulaire: Boolean = false,
): TextStyle = TextStyle(
    fontFamily = polices.sys, fontSize = taille.sp, fontWeight = FontWeight(poids), color = couleur,
    letterSpacing = espacement.em, fontFeatureSettings = if (tabulaire) "tnum" else null,
)

/** Appui sans effet visuel (le design gère lui-même l'état pressé). */
fun Modifier.appui(actif: Boolean = true, action: () -> Unit): Modifier = composed {
    clickable(remember { MutableInteractionSource() }, null, enabled = actif, onClick = action)
}

/** Trace un chemin SVG simple (viewBox 24) : seulement M, L, l (lignes droites). */
fun cheminSvg24(d: String): Path {
    val p = Path()
    val nombres = Regex("[MLml]|-?[0-9.]+").findAll(d).map { it.value }.toList()
    var i = 0; var cmd = "M"; var x = 0f; var y = 0f
    while (i < nombres.size) {
        val t = nombres[i]
        if (t in listOf("M", "L", "m", "l")) { cmd = t; i++; continue }
        val a = t.toFloat(); val b = nombres[i + 1].toFloat(); i += 2
        when (cmd) {
            "M" -> { x = a; y = b; p.moveTo(x, y); cmd = "L" }
            "m" -> { x += a; y += b; p.moveTo(x, y); cmd = "l" }
            "L" -> { x = a; y = b; p.lineTo(x, y) }
            "l" -> { x += a; y += b; p.lineTo(x, y) }
        }
    }
    return p
}

/** Dessine une icône "trait" de viewBox 24 dans un carré de côté [cote] px centré sur [c]. */
fun DrawScope.iconeTrait(chemin: Path, c: Offset, cote: Float, epaisseur24: Float, couleur: Color) {
    val k = cote / 24f
    withTransform({ translate(c.x - cote / 2, c.y - cote / 2); scale(k, k, Offset.Zero) }) {
        drawPath(chemin, couleur, style = Stroke(epaisseur24, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

val CROIX = cheminSvg24("M6 6l12 12M18 6 6 18")
val COCHE = cheminSvg24("M5 12.5l4.5 4.5L19 7.5")
