package com.standbyme.app.horloge

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/* ================= FLIP (palettes rétro, les volets basculent) ================= */

private class GeoFlip(W: Float, H: Float) {
    val tw = min(W * 0.4f, H * 0.7f)
    val th = min(H * 0.64f, tw * 0.94f)
    val gap = tw * 0.08f
    val x0 = (W - 2 * tw - gap) / 2
    val y = (H - th) / 2 - H * 0.04f
    val pos = listOf(Offset(x0, y), Offset(x0 + tw + gap, y))
    val basY = y + th
    val r = th * 0.07f
    val fs = th * 0.74f
}

/** Une tuile qui bascule : ancienne valeur, nouvelle valeur, et l'avancement des deux volets. */
private class Tuile(var val0: String, var val1: String) {
    val haut = Animatable(1f)   // 0 → 1 : l'ancien haut tombe vers l'avant (jusqu'à 90°)
    val bas = Animatable(1f)    // 0 → 1 : le nouveau bas retombe (de 90° à 0°)
}

private val CHUTE = CubicBezierEasing(0.55f, 0f, 1f, 0.45f)
private val REBOND = CubicBezierEasing(0.25f, 1.45f, 0.5f, 1f)

@Composable
fun CadranFlip(P: Palette, animer: Boolean, intro: Boolean, modifier: Modifier = Modifier) {
    val env = LocalEnv.current
    val now = minuteCourante(env)
    val pinceau = rememberPinceau()
    val meteo = env.meteo.value
    val vals = listOf(deuxChiffres(now.hour), deuxChiffres(now.minute))
    val tuiles = remember { vals.map { Tuile(it, it) } }
    var premier by remember { mutableStateOf(true) }
    LaunchedEffect(vals) {
        val change = vals.indices.filter { vals[it] != tuiles[it].val1 }
        if (premier) { premier = false; if (!(intro && animer)) return@LaunchedEffect }
        vals.forEachIndexed { k, v ->
            val t = tuiles[k]
            if (t.val1 == v && !(intro && animer && change.isEmpty())) return@forEachIndexed
            t.val0 = if (t.val1 == v) "" else t.val1; t.val1 = v
            if (!animer) { t.haut.snapTo(1f); t.bas.snapTo(1f); return@forEachIndexed }
            val d = (if (intro) 350L else 0L) + (if (k == 0 && change.size == 2) 160L else 0L) + (if (intro) k * 160L else 0L)
            t.haut.snapTo(0f); t.bas.snapTo(0f)
            launch {
                delay(d)
                t.haut.animateTo(1f, tween(260, easing = CHUTE))
                t.bas.animateTo(1f, tween(520, easing = REBOND))
            }
        }
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val W = constraints.maxWidth.toFloat(); val H = constraints.maxHeight.toFloat()
        val G = remember(W, H) { GeoFlip(W, H) }
        val bas = mix(P.tuile, Color.Black, 0.18f)
        val infos = "${texteDate(now)}   ${meteo.temp ?: "--"}°"
        Canvas(Modifier.fillMaxSize()) {
            drawRect(P.bg)
            val asc = G.fs * ROBOTO_ASC_ZERO
            fun DrawScope.demi(q: Offset, v: String, moitieHaut: Boolean) {
                val mid = q.y + G.th / 2
                val zone = if (moitieHaut) Rect(q.x - 2, q.y - 2, q.x + G.tw + 2, mid) else Rect(q.x - 2, mid, q.x + G.tw + 2, q.y + G.th + 2)
                clipRect(zone.left, zone.top, zone.right, zone.bottom) {
                    drawRoundRect(if (moitieHaut) P.tuile else bas, q, Size(G.tw, G.th), CornerRadius(G.r))
                    if (v.isNotEmpty()) with(pinceau) { texte(v, q.x + G.tw / 2, mid + asc / 2, G.fs, 700, P.fg, TextAlign.Center) }
                    drawRect(P.bg, Offset(q.x, mid - G.th * 0.007f), Size(G.tw, G.th * 0.014f))   // la charnière
                }
            }
            /** Volet en perspective : rotation autour de la charnière (axe X), écrasé verticalement. */
            fun DrawScope.volet(q: Offset, v: String, moitieHaut: Boolean, angle: Float) {
                val mid = q.y + G.th / 2
                val c = cos(angle * PI.toFloat() / 180f)
                if (c <= 0.01f) return
                val persp = G.th * 3.2f
                val z = sin(angle * PI.toFloat() / 180f) * G.th / 2 * (if (moitieHaut) -1 else 1)
                val k = persp / (persp - z)
                withTransform({ scale(k, c * k, Offset(q.x + G.tw / 2, mid)) }) { demi(q, v, moitieHaut) }
            }
            tuiles.forEachIndexed { i, t ->
                val q = G.pos[i]
                // fond : nouveau haut, ancien bas (tant que le nouveau bas n'est pas retombé)
                demi(q, t.val1, true)
                demi(q, if (t.bas.value >= 1f) t.val1 else t.val0, false)
                if (t.haut.value < 1f) volet(q, t.val0, true, 90f * t.haut.value)
                if (t.haut.value >= 1f && t.bas.value < 1f) volet(q, t.val1, false, 90f * (1 - t.bas.value))
            }
            val fsI = min(H * 0.042f, W * 0.045f)
            with(pinceau) { texte(infos, W / 2, G.basY + fsI * 2.2f, fsI, 600, P.fg.a(0.5f), TextAlign.Center) }
        }
    }
}
