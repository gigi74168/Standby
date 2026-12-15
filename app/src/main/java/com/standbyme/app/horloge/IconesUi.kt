package com.standbyme.app.horloge

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser

/* Icônes de l'interface (reprises des SVG du HTML, viewBox 24 sauf mention). */

sealed class Forme {
    /** couleur null = couleur courante de l'icône ; trait = 0 pour un remplissage. */
    class P(d: String, val trait: Float = 0f, val couleur: Color? = null, val alpha: Float = 1f, val rond: Boolean = true) : Forme() {
        val chemin: Path = PathParser().parsePathString(d).toPath()
    }
    class C(val cx: Float, val cy: Float, val r: Float, val trait: Float = 0f, val couleur: Color? = null) : Forme()
    class R(val x: Float, val y: Float, val w: Float, val h: Float, val rx: Float, val alpha: Float = 1f, val couleur: Color? = null) : Forme()
}

class Icone(val vue: Float = 24f, val formes: List<Forme>)

fun DrawScope.dessinerIcone(ic: Icone, haut: Offset, cote: Float, couleur: Color, alpha: Float = 1f) {
    val k = cote / ic.vue
    withTransform({ translate(haut.x, haut.y); scale(k, k, Offset.Zero) }) {
        for (f in ic.formes) when (f) {
            is Forme.P -> drawPath(f.chemin, (f.couleur ?: couleur), alpha = f.alpha * alpha,
                style = if (f.trait > 0) Stroke(f.trait, cap = if (f.rond) StrokeCap.Round else StrokeCap.Butt,
                    join = StrokeJoin.Round) else Fill)
            is Forme.C -> drawCircle(f.couleur ?: couleur, f.r, Offset(f.cx, f.cy), alpha = alpha,
                style = if (f.trait > 0) Stroke(f.trait, cap = StrokeCap.Round) else Fill)
            is Forme.R -> drawRoundRect(f.couleur ?: couleur, Offset(f.x, f.y), Size(f.w, f.h), CornerRadius(f.rx), alpha = f.alpha * alpha)
        }
    }
}

@Composable
fun IconeVue(ic: Icone, cote: Float, couleur: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val c = cote * density
        dessinerIcone(ic, Offset((size.width - c) / 2, (size.height - c) / 2), c, couleur)
    }
}

object Icones2 {
    val reglages = Icone(formes = listOf(
        Forme.C(12f, 12f, 3f, trait = 2f),
        Forme.P("M19.4 15a1.7 1.7 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.8-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 0 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.8 1.7 1.7 0 0 0-1.5-1H3a2 2 0 0 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.8.3H9a1.7 1.7 0 0 0 1-1.5V3a2 2 0 0 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.8V9a1.7 1.7 0 0 0 1.5 1H21a2 2 0 0 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z", trait = 2f),
    ))
    val croix = Icone(formes = listOf(Forme.P("M6 6l12 12M18 6 6 18", trait = 3f)))
    val coche = Icone(formes = listOf(Forme.P("M5 12.5l4.5 4.5L19 7.5", trait = 3f)))
    val poignee = Icone(vue = 18f, formes = listOf(Forme.R(0f, 2f, 18f, 2f, 1f), Forme.R(0f, 8f, 18f, 2f, 1f), Forme.R(0f, 14f, 18f, 2f, 1f)))

    // onglets des réglages
    val ongCadrans = Icone(formes = listOf(Forme.R(3f, 3f, 7.5f, 7.5f, 2f), Forme.R(13.5f, 3f, 7.5f, 7.5f, 2f),
        Forme.R(3f, 13.5f, 7.5f, 7.5f, 2f), Forme.R(13.5f, 13.5f, 7.5f, 7.5f, 2f)))
    val ongWidgets = Icone(formes = listOf(Forme.R(4f, 9f, 16f, 12f, 3f), Forme.R(6f, 5.5f, 12f, 2f, 1f, .7f), Forme.R(8f, 2.5f, 8f, 2f, 1f, .45f)))
    val ongAffichage = Icone(formes = listOf(Forme.P("M2 12s3.6-7 10-7 10 7 10 7-3.6 7-10 7S2 12 2 12z", trait = 2.2f), Forme.C(12f, 12f, 3f, trait = 2.2f)))
    val ongInfo = Icone(formes = listOf(Forme.C(12f, 6.5f, 1.8f), Forme.R(10.4f, 10f, 3.2f, 10f, 1.6f)))

    // widgets (fond de couleur, dessin blanc)
    val wMeteo = Icone(formes = listOf(Forme.C(12f, 12f, 4.5f),
        Forme.P("M12 2.5v2.5M12 19v2.5M2.5 12H5M19 12h2.5M5.3 5.3l1.8 1.8M16.9 16.9l1.8 1.8M5.3 18.7l1.8-1.8M16.9 7.1l1.8-1.8", trait = 2f)))
    val wChrono = Icone(formes = listOf(Forme.C(12f, 13.5f, 7.5f, trait = 2.2f), Forme.P("M12 13.5V9.5M10 2.5h4", trait = 2.2f)))
    val wMinuteur = Icone(formes = listOf(Forme.P("M7 3h10M7 21h10M8 3c0 5 8 5 8 9s-8 4-8 9M16 3c0 5-8 5-8 9", trait = 2.2f)))
    val wInfos = ongInfo
    val wBourse = Icone(formes = listOf(Forme.P("M3 17l5-5 4 3 8-8", trait = 2.4f), Forme.P("M15 7h5v5", trait = 2.4f)))
    val wActus = Icone(formes = listOf(Forme.P("M6 4.5h12a2.5 2.5 0 0 1 2.5 2.5v10a2.5 2.5 0 0 1-2.5 2.5H6A2.5 2.5 0 0 1 3.5 17V7A2.5 2.5 0 0 1 6 4.5z", trait = 2.1f, rond = false),
        Forme.P("M7 9h10M7 12.5h10M7 16h6", trait = 2.1f)))
    val WIDGETS_IC = listOf(
        hex("#0A84FF") to wMeteo, hex("#FF9F0A") to wChrono, hex("#FF453A") to wMinuteur,
        hex("#8E8E93") to wInfos, hex("#30D158") to wBourse, hex("#FF375F") to wActus,
    )

    // lignes d'affichage
    val titres = Icone(formes = listOf(Forme.R(4f, 5f, 16f, 3f, 1.5f), Forme.R(4f, 11f, 11f, 3f, 1.5f), Forme.R(4f, 17f, 14f, 3f, 1.5f)))
    val anim = Icone(formes = listOf(Forme.P("M4 16c3-8 6-8 8-4s5 4 8-4", trait = 2.2f)))
    val fluide = Icone(formes = listOf(Forme.C(12f, 12f, 8.5f, trait = 2.2f), Forme.P("M12 12l4-5", trait = 2.2f)))
    val lieu = Icone(formes = listOf(Forme.P("M21.2 2.8 2.9 10.4c-.8.3-.7 1.4.1 1.6l7.6 1.9 1.9 7.6c.2.8 1.3.9 1.6.1L21.2 2.8z")))

    // vignettes des cadrans
    val vAnalog = Icone(formes = listOf(Forme.P("M12 12V6.5M12 12l3.5 2", trait = 2.4f), Forme.P("M12 2.5v2M21.5 12h-2M12 21.5v-2M2.5 12h2", trait = 2.4f, alpha = .6f)))
    val vMeteo = Icone(formes = listOf(Forme.C(12f, 12f, 5f, couleur = hex("#FFD60A"))))
    val vSoleil = Icone(formes = listOf(Forme.P("M2 20l6.5-9 3.5 4.5 3-3.5L22 20z"), Forme.C(17f, 6f, 2.3f, couleur = hex("#FFD60A"))))
    val vWidgets = Icone(formes = listOf(Forme.R(3f, 5f, 8f, 14f, 2f), Forme.R(13f, 5f, 8f, 6f, 2f, .7f), Forme.R(13f, 13f, 8f, 6f, 2f, .45f)))
}
