package com.standbyme.app.horloge

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.style.TextAlign
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/* ================= CADRAN À AIGUILLES ("Classique") ================= */

fun rayRect(dx: Float, dy: Float, a: Float, b: Float): Float {
    val tx = if (abs(dx) > 1e-9f) a / abs(dx) else Float.POSITIVE_INFINITY
    val ty = if (abs(dy) > 1e-9f) b / abs(dy) else Float.POSITIVE_INFINITY
    return min(tx, ty)
}
internal fun rayonRect(dx: Float, dy: Float, a: Float, b: Float) = rayRect(dx, dy, a, b)

private class GeoAnalog(val W: Float, val H: Float) {
    val portrait = H > W
    val u = min(maxOf(W, H) / (2556f / 1179f), min(W, H))
    val cx = W / 2; val cy = H / 2
    val hw = W / 2 - (if (portrait) 0.078f else 0.153f) * u
    val hh = H / 2 - (if (portrait) 0.153f else 0.078f) * u
}

private fun DrawScope.graduations(G: GeoAnalog, P: Palette) {
    for (m in 0 until 60) {
        val ang = m * PI.toFloat() / 30; val dx = sin(ang); val dy = -cos(ang)
        val heure = m % 5 == 0
        val long = if (G.portrait) (m == 0 || m == 30) else (m == 15 || m == 45)
        val L = (if (long) 0.361f else if (heure) 0.130f else 0.063f) * G.u
        val tOut = rayRect(dx, dy, G.hw, G.hh)
        val surCote = abs(dx) * G.hh > abs(dy) * G.hw
        val tIn = if (surCote) (G.hw - L) / abs(dx) else (G.hh - L) / abs(dy)
        drawLine(if (heure) P.fg else P.minute, Offset(G.cx + dx * tIn, G.cy + dy * tIn), Offset(G.cx + dx * tOut, G.cy + dy * tOut),
            (if (heure) 0.0115f else 0.0072f) * G.u, StrokeCap.Round)
    }
}

/** Ombre douce sans flou : quelques traits de plus en plus larges et très transparents. */
private fun DrawScope.ombreDouce(a: Offset, b: Offset, largeur: Float, alpha: Float, etendue: Float) {
    val n = 5
    for (k in n downTo 1) drawLine(Color.Black.a(alpha / n), a, b, largeur + 2 * etendue * k / n, StrokeCap.Round)
}

private fun DrawScope.aiguille(G: GeoAnalog, type: Char, P: Palette, angle: Float, ombres: Boolean) {
    val u = G.u; val c = Offset(G.cx, G.cy)
    rotate(angle, c) {
        if (type == 's') {
            val hh = min(G.hw, G.hh)
            val a = Offset(G.cx, G.cy + 0.083f * u); val b = Offset(G.cx, G.cy - hh)
            if (ombres) ombreDouce(a, b, 0.0052f * u, 0.22f, 0.004f * u)
            drawLine(P.accent, a, b, 0.0052f * u, StrokeCap.Round)
            drawCircle(P.accent, 0.0125f * u, c)
            drawCircle(P.bg, 0.0068f * u, c)
        } else {
            val depart = (if (type == 'h') 0.066f else 0.070f) * u; val fin = (if (type == 'h') 0.219f else 0.378f) * u
            val t0 = c; val t1 = Offset(G.cx, G.cy - depart - 0.01f * u)
            val b0 = Offset(G.cx, G.cy - depart); val b1 = Offset(G.cx, G.cy - fin)
            if (ombres) { ombreDouce(b0, b1, 0.034f * u, 0.3f, 0.01f * u); ombreDouce(t0, t1, 0.0095f * u, 0.3f, 0.01f * u) }
            drawLine(Color.White, t0, t1, 0.0095f * u, StrokeCap.Round)
            drawLine(Color.White, b0, b1, 0.034f * u, StrokeCap.Round)
            if (type == 'm') drawCircle(Color.White, 0.0195f * u, c)
        }
    }
}

@Composable
fun CadranAnalog(P: Palette, intro: Boolean, animer: Boolean, modifier: Modifier = Modifier) {
    val env = LocalEnv.current
    val now = minuteCourante(env)
    val pinceau = rememberPinceau()
    val slots = rememberEmplacements()
    val reg = env.reglages.value
    val meteo = env.meteo.value
    // les aiguilles partent de midi et "balaient" jusqu'à l'heure (à l'ouverture)
    val balayage = remember { List(3) { Animatable(if (intro && reg.animations) 0f else 1f) } }
    LaunchedEffect(Unit) {
        balayage.forEachIndexed { k, a -> launch { delay(150L + k * 110); a.animateTo(1f, tween(1700, easing = SPRING)) } }
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val W = constraints.maxWidth.toFloat(); val H = constraints.maxHeight.toFloat()
        val G = remember(W, H) { GeoAnalog(W, H) }
        val tTemp = (meteo.temp?.toString() ?: "--") + "°"; val tDate = texteDate(now)
        remember(tTemp, tDate, W, H, P) {
            val u = G.u; val fs = 0.068f * u; val M = fs * 0.4f
            val yBase = G.cy + fs * 0.36f; val interne = G.hw - 0.361f * u; val gap = 0.089f * u
            val s = 0.053f * u; val x0 = G.cx - interne + gap; val xt = x0 + s + 0.017f * u
            val xr = G.cx + interne - gap
            val wT = pinceau.largeur(tTemp, fs, 700); val wD = pinceau.largeur(tDate, fs, 700)
            val T = yBase - fs * 1.1f - M; val h = fs * 1.5f + 2 * M; val dy = fs * 0.9f
            slots.maj(listOf(
                Spec("temp", "!$tTemp", Rect(x0 - M, T, xt + wT + M, T + h), dy) {
                    iconeAlerte(x0, G.cy, s, P.fg, fond = P.bg, hautPoint = 0.62f, yPoint = 0.80f, rPoint = 0.068f)
                    with(pinceau) { texte(tTemp, xt, yBase, fs, 700, P.fg) }
                },
                Spec("date", tDate, Rect(xr - wD - M, T, xr + M, T + h), dy) {
                    with(pinceau) { texte(tDate, xr, yBase, fs, 700, P.fg, TextAlign.Right) }
                },
            ), animer)
        }
        Canvas(Modifier.fillMaxSize()) {
            drawRect(P.bg)
            graduations(G, P)
            with(slots) { dessiner() }
            val ms = msJour(versLocal(env.ms.value)).toFloat()
            val sec = if (reg.trotteuseFluide) ms % 60000f / 60000f else (ms / 1000f).toInt() % 60 / 60f
            aiguille(G, 'h', P, ms % 43_200_000f / 43_200_000f * 360f * balayage[0].value, true)
            aiguille(G, 'm', P, ms % 3_600_000f / 3_600_000f * 360f * balayage[1].value, true)
            aiguille(G, 's', P, sec * 360f * balayage[2].value, true)
        }
    }
}
