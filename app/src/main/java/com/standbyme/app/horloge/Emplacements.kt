package com.standbyme.app.horloge

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Courbe "ressort" du design : cubic-bezier(.32,.72,0,1). */
val SPRING: Easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
val SORTIE: Easing = CubicBezierEasing(0.5f, 0f, 0.75f, 0.4f)
val EASE_OUT: Easing = CubicBezierEasing(0f, 0f, 0.58f, 1f)
val EASE_IN: Easing = CubicBezierEasing(0.42f, 0f, 1f, 1f)

/**
 * Un morceau de cadran (un chiffre, la date…) : dessiné à sa place, il est remplacé avec une animation
 * seulement quand son contenu change (comme la classe Emplacements du HTML).
 */
class Spec(
    val key: String, val contenu: String, val zone: Rect, val dy: Float,
    val fondu: Boolean = false, val dessin: DrawScope.() -> Unit,
)

class Emplacements(private val scope: CoroutineScope) {
    private class Item(var spec: Spec, val prog: Animatable<Float, *>, val sortant: Boolean)
    private val items = mutableStateListOf<Item>()

    /** Met à jour les morceaux ; animer = faire défiler ceux qui changent. */
    fun maj(specs: List<Spec>, animer: Boolean, intro: Boolean = false) {
        val actuels = items.filter { !it.sortant }.associateBy { it.spec.key }
        val changes = specs.filter { s -> actuels[s.key]?.spec?.contenu != s.contenu }
        val vus = HashSet<String>()
        for (s in specs) {
            vus.add(s.key)
            val o = actuels[s.key]
            if (o != null && o.spec.contenu == s.contenu) { o.spec = s; continue }
            val rang = changes.indexOf(s)
            val delai = if (s.fondu) (if (intro) 250 else 350) + rang * 45 else if (intro) 200 + rang * 70 else (changes.size - 1 - rang) * 90
            if (o != null) sortir(o, animer, delai)
            val n = Item(s, Animatable(if (animer) 0f else 1f), false)
            items.add(n)
            if (animer) scope.launch {
                delay(delai.toLong())
                n.prog.animateTo(1f, tween(if (s.fondu) 900 else 800, easing = if (s.fondu) EASE_OUT else SPRING))
            }
        }
        var k = 0
        for (o in actuels.values) if (o.spec.key !in vus) sortir(o, animer, if (o.spec.fondu) k++ * 30 else 0)
    }

    private fun sortir(o: Item, animer: Boolean, delai: Int) {
        items.remove(o)
        if (!animer) return
        val s = Item(o.spec, Animatable(o.prog.value), true)
        items.add(s)
        scope.launch {
            delay(delai.toLong())
            s.prog.animateTo(0f, tween(if (o.spec.fondu) 700 else 450, easing = if (o.spec.fondu) EASE_IN else SORTIE))
            items.remove(s)
        }
    }

    fun DrawScope.dessiner() {
        for (it in items) {
            val p = it.prog.value
            if (p <= 0f) continue
            val s = it.spec
            if (p >= 1f) { s.dessin(this); continue }
            drawIntoCanvas { c -> c.saveLayer(s.zone.inflate(s.zone.height * 0.2f), Paint().apply { alpha = p }) }
            if (s.fondu) s.dessin(this)
            else {
                val ty = if (it.sortant) -s.dy * (1 - p) else s.dy * (1 - p)
                val sc = 0.88f + 0.12f * p
                withTransform({ translate(0f, ty); scale(sc, sc, s.zone.center) }) { s.dessin(this) }
            }
            drawIntoCanvas { c -> c.restore() }
        }
    }
}

@Composable
fun rememberEmplacements(): Emplacements {
    val scope = rememberCoroutineScope()
    return remember { Emplacements(scope) }
}

