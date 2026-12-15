package com.standbyme.app.horloge

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sign

/*
 * L'écran entier : le carrousel de cadrans (glisser à gauche / à droite), l'appui long qui ouvre
 * le mode modification, le panneau des couleurs, les réglages, la fiche bourse et les petits messages.
 * Repris de horloge-ecran-de-veille.html (gestes, ressorts, tailles en px CSS = dp).
 */

enum class Mode { NORMAL, EDIT, PANNEAU, REGLAGES }

const val S_EDIT = 0.62f
const val S_PANNEAU = 0.5f
const val APPUI_LONG = 550L

/** Son et vibration (fournis par Android ; rien sur ordinateur). */
interface Sons {
    /** Les trois bips du minuteur (880, 880, 1175 Hz). */
    fun sonnerie() {}
    fun vibrer(ms: Long) {}
}
object SansSon : Sons

private val REBOND_FIN = CubicBezierEasing(.3f, 1.5f, .5f, 1f)

/** État et logique du carrousel (équivalent de placer / setMode / allerA / changer du HTML). */
class Carrousel(private val scope: CoroutineScope, val env: Env, val sons: Sons, val fiche: EtatFiche) {
    var W = 1f; var H = 1f; var dens = 1f
    val gap get() = 0.18f * W
    var mode by mutableStateOf(Mode.NORMAL); private set
    var drag by mutableFloatStateOf(0f)
    var presse by mutableStateOf(false)
    var glisse by mutableStateOf(false)
    var points by mutableStateOf(false)
    /** Tous les cadrans actifs tournent et sont visibles (pendant un glissement et un peu après). */
    var tous by mutableStateOf(false)
    var toast by mutableStateOf<String?>(null)
    var section by mutableStateOf(0)
    val off = Animatable(0f); val S = Animatable(1f); val ty = Animatable(0f); val rebond = Animatable(0f)
    private var jobPlacer: Job? = null; private var jobPoints: Job? = null
    private var jobVivants: Job? = null; private var jobToast: Job? = null; private var jobSonnerie: Job? = null
    val gestes = GestesWidgets()
    var pret = false

    val reg: Reglages get() = env.reglages.value
    fun maj(f: (Reglages) -> Reglages) = env.majReglages(f)
    fun ordre() = reg.ordreActifs
    fun rang(i: Int) = ordre().indexOf(i)
    fun echelle() = when (mode) { Mode.NORMAL -> 1f; Mode.EDIT -> S_EDIT; else -> S_PANNEAU }
    fun vivant(i: Int) = (mode != Mode.NORMAL || tous || i == reg.cur) && reg.actifs[i]

    fun placer(anim: Boolean = true, ressort: Boolean = false) {
        val s = echelle() * (if (presse) 0.97f else 1f)
        val t = if (mode == Mode.PANNEAU || mode == Mode.REGLAGES) -0.15f * H else 0f
        val o = rang(reg.cur) * (W + gap) + W / 2 - drag / s
        jobPlacer?.cancel()
        if (!anim || !pret) {
            jobPlacer = scope.launch(start = CoroutineStart.UNDISPATCHED) { off.snapTo(o); S.snapTo(s); ty.snapTo(t) }
        } else {
            val spec: AnimationSpec<Float> = if (ressort) tween(700, easing = REBOND_FIN) else tween(550, easing = RESSORT_UI)
            jobPlacer = scope.launch {
                launch { off.animateTo(o, spec) }; launch { S.animateTo(s, spec) }; launch { ty.animateTo(t, spec) }
            }
        }
    }

    fun changerMode(m: Mode) {
        mode = m
        drag = 0f; reveiller(); placer(true)
    }

    fun reveiller() {
        tous = true
        jobVivants?.cancel()
        jobVivants = scope.launch { delay(950); if (!glisse) tous = false }
    }

    fun allerA(i: Int) {
        if (!reg.actifs[i]) return
        maj { it.copy(cur = i) }
        drag = 0f; reveiller(); placer(true); montrerPoints()
    }

    fun montrerPoints(garder: Boolean = false) {
        if (mode != Mode.NORMAL) return
        points = true
        jobPoints?.cancel()
        if (!garder) jobPoints = scope.launch { delay(1600); points = false }
    }

    /** Cadran suivant / précédent (flèches, molette) ; au bout de la liste, un petit rebond. */
    fun changer(dir: Int) {
        val o = ordre(); val r = o.indexOf(reg.cur) + dir
        if (r in o.indices) { allerA(o[r]); return }
        montrerPoints(); sons.vibrer(8)
        scope.launch {
            rebond.animateTo(0f, keyframes {
                durationMillis = 600
                (-dir * W * 0.05f) at 180 with FastOutSlowInEasing
                0f at 600
            })
        }
    }

    /** Résistance élastique au-delà du premier / dernier cadran. */
    fun elastique(dx: Float): Float { val d = W * 0.22f; val x = abs(dx); return sign(dx) * d * (1 - 1 / (x / d * 0.6f + 1)) }

    fun montrerToast(msg: String, ms: Long = 5500) {
        toast = msg
        jobToast?.cancel(); jobToast = scope.launch { delay(ms); toast = null }
    }

    /** Fin du minuteur : on affiche le widget (si le cadran est actif) et ça sonne 90 s max. */
    fun sonner() {
        val w = env.widgets
        w.sonne = true
        val iw = Cadran.WIDGETS.ordinal
        if (reg.widget != 2 && reg.widgetsActifs[2]) maj { it.copy(widget = 2) }
        if (mode == Mode.NORMAL && reg.actifs[iw] && reg.cur != iw) allerA(iw)
        montrerToast("Minuteur terminé ⏰", 4000)
        jobSonnerie?.cancel()
        jobSonnerie = scope.launch {
            var n = 0
            while (w.sonne) {
                sons.sonnerie(); sons.vibrer(200)
                if (++n >= 60) { w.actionMinut("ok", env.ms.value); break }
                delay(1500)
            }
        }
    }

    /** Retour (bouton Android) : true s'il a servi. */
    fun retour(): Boolean = when {
        fiche.id != null -> { fiche.fermer(); true }
        mode == Mode.REGLAGES || mode == Mode.PANNEAU -> { changerMode(Mode.EDIT); true }
        mode == Mode.EDIT -> { changerMode(Mode.NORMAL); true }
        else -> false
    }

    /** Point écran → point dans le cadran affiché (le cadran peut être réduit pendant l'appui). */
    fun versCarte(p: Offset): Offset {
        val s = S.value
        return Offset((p.x - W / 2) / s + W / 2, (p.y - H / 2 - ty.value) / s + H / 2)
    }

    // ---------- Gestes (comme les pointerdown / move / up du HTML) ----------
    suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.geste() {
        val down = awaitFirstDown()
        if (fiche.id != null) return
        if (mode == Mode.PANNEAU || mode == Mode.REGLAGES) {
            // toucher les cartes derrière le panneau : retour au mode modification
            while (true) { val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == down.id } ?: break; if (!c.pressed) { c.consume(); break } }
            changerMode(Mode.EDIT); return
        }
        val x0 = down.position.x; val y0 = down.position.y; val t0 = down.uptimeMillis
        val pile = mode == Mode.NORMAL && reg.cur == Cadran.WIDGETS.ordinal && gestes.dansPile(versCarte(down.position))
        var glisseG = false; var vertical = false; var longFait = false
        var long: Job? = null
        if (mode == Mode.NORMAL) {
            presse = true; placer(true)
            long = scope.launch {
                delay(APPUI_LONG)
                longFait = true; presse = false; sons.vibrer(10)
                changerMode(Mode.EDIT)
            }
        }
        fun annulerAppui() {
            long?.cancel(); long = null
            if (presse) { presse = false; placer(true) }
        }
        var dernier = down.position; var tFin = t0
        try {
            while (true) {
                val e = awaitPointerEvent()
                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                dernier = c.position; tFin = c.uptimeMillis
                if (longFait) { c.consume(); if (!c.pressed) return; continue }
                val dx = c.position.x - x0; val dy = c.position.y - y0
                if (!c.pressed) break
                c.consume()
                if (vertical) { gestes.suivre(dy); continue }
                if (!glisseG && pile && abs(dy) > 10 * dens && abs(dy) > abs(dx)) { vertical = true; annulerAppui(); gestes.suivre(dy); continue }
                if (!glisseG) {
                    if (abs(dx) > 10 * dens && abs(dx) > abs(dy)) {
                        glisseG = true; annulerAppui()
                        jobVivants?.cancel(); tous = true
                        glisse = true; montrerPoints(garder = true)
                    } else if (long != null && hypot(dx, dy) > 10 * dens) annulerAppui()
                }
                if (glisseG) {
                    val o = ordre(); val r = o.indexOf(reg.cur)
                    val bord = (r == 0 && dx > 0) || (r == o.size - 1 && dx < 0)
                    drag = if (bord) elastique(dx) else dx
                    placer(false)
                }
            }
        } finally {
            long?.cancel()
        }
        if (longFait) return
        // relâché
        val dx = dernier.x - x0; val dt = max(tFin - t0, 1L).toFloat(); val v = dx / dens / dt
        if (vertical) { val dy = dernier.y - y0; gestes.relacher(dy, dy / dt); return }
        if (glisseG) {
            glisse = false
            val seuil = 0.15f * W * echelle()
            val o = ordre(); val r = o.indexOf(reg.cur)
            var cible = r
            if (dx < -seuil || v < -0.5f) cible++ else if (dx > seuil || v > 0.5f) cible--
            if (cible < 0 || cible >= o.size) { drag = 0f; reveiller(); placer(true, ressort = true); montrerPoints(); sons.vibrer(8) }
            else if (cible != r) allerA(o[cible])
            else { drag = 0f; reveiller(); placer(true); montrerPoints() }
            return
        }
        if (mode == Mode.NORMAL) {
            annulerAppui()
            if (hypot(dx, dernier.y - y0) < 10 * dens && reg.cur == Cadran.WIDGETS.ordinal) gestes.toucher(versCarte(down.position))
            return
        }
        // mode modification, simple toucher : cadran du milieu = valider, voisin = y aller, ailleurs = sortir
        val pas = (W + gap) * S_EDIT; val demi = W * S_EDIT / 2
        val o = ordre(); val r = o.indexOf(reg.cur)
        val rel = (dernier.x - W / 2) / pas; val j = r + rel.roundToInt()
        val dansCarte = abs(dernier.x - (W / 2 + (j - r) * pas)) < demi && abs(dernier.y - H / 2) < H * S_EDIT / 2
        if (dansCarte && j == r) changerMode(Mode.NORMAL)
        else if (dansCarte && j in o.indices) allerA(o[j])
        else changerMode(Mode.NORMAL)
    }
}

/** Ce que la plateforme donne à l'écran : l'heure, les réglages sauvegardés, les polices, le son. */
class Ecran(
    val ms: State<Long>,
    val reglages: State<Reglages>,
    val majReglages: ((Reglages) -> Reglages) -> Unit,
    val sons: Sons = SansSon,
) {
    val fiche = EtatFiche()
    val widgets = EtatWidgets()
    var carrousel: Carrousel? = null
    /** Bouton retour : ferme la fiche, les réglages, le mode modification. */
    fun retour(): Boolean = carrousel?.retour() ?: false
}

@Composable
fun EcranVeille(ecran: Ecran, polices: Polices, modifier: Modifier = Modifier) {
    // données de démo (le backend n'est pas relié), recalculées à chaque minute
    val minute by remember { derivedStateOf { ecran.ms.value / 60_000 } }
    val meteo = remember { mutableStateOf(Demo.meteo(versLocal(ecran.ms.value))) }
    val bourse = remember { mutableStateOf(Demo.bourse(ecran.ms.value)) }
    val actus = remember { mutableStateOf(Demo.actus(versLocal(ecran.ms.value))) }
    LaunchedEffect(minute) {
        val n = versLocal(minute * 60_000)
        meteo.value = Demo.meteo(n); bourse.value = Demo.bourse(minute * 60_000); actus.value = Demo.actus(n)
    }
    val env = remember(ecran) {
        Env(ecran.ms, ecran.reglages, meteo, bourse, actus, ecran.widgets, { ecran.fiche.ouvrir(it) }, ecran.majReglages)
    }
    val scope = rememberCoroutineScope()
    val car = remember(ecran) { Carrousel(scope, env, ecran.sons, ecran.fiche).also { ecran.carrousel = it } }
    val d = LocalDensity.current
    // les tailles du design sont en px CSS : on garde le texte à l'échelle 1
    CompositionLocalProvider(LocalDensity provides Density(d.density, 1f), LocalPolices provides polices, LocalEnv provides env) {
        // minuteur : vérifié 4 fois par seconde, même si le widget n'est pas affiché
        LaunchedEffect(car) {
            while (true) { if (env.widgets.tick(env.ms.value)) car.sonner(); delay(250) }
        }
        BoxWithConstraints(modifier.fillMaxSize().background(Color.Black)) {
            val W = constraints.maxWidth.toFloat(); val H = constraints.maxHeight.toFloat()
            val premier = !car.pret
            car.W = W; car.H = H; car.dens = d.density
            LaunchedEffect(W, H) { car.placer(false); car.pret = true }
            if (premier) car.placer(false)
            Cartes(car, polices)
            Habillage(car, polices)
            PanneauCouleur(car, polices)
            PanneauReglages(car, polices)
            FicheBourse(ecran.fiche, env, car.reg.animations)
        }
    }
}

@OptIn(ExperimentalTextApi::class)
@Composable
private fun Cartes(car: Carrousel, polices: Polices) {
    val reg = car.reg
    val W = car.W; val H = car.H
    val glisseA by animateFloatAsState(if (car.glisse && car.mode == Mode.NORMAL) 1f else 0f, tween(550, easing = RESSORT_UI), label = "glisse")
    val rondA by animateFloatAsState(if ((car.glisse && car.mode == Mode.NORMAL) || car.mode != Mode.NORMAL) 1f else 0f, tween(550, easing = RESSORT_UI), label = "rond")
    val editA by animateFloatAsState(if (car.mode != Mode.NORMAL) 1f else 0f, tween(350), label = "edit")
    val tm = rememberTextMeasurer()
    val dens = LocalDensity.current.density
    val tTitre = max(0.045f * W / dens, 26f / S_EDIT)
    val introFaite = remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(100); introFaite.value = true }
    Box(Modifier.fillMaxSize().pointerInput(car) { awaitEachGesture { with(car) { geste() } } }) {
        val o = reg.ordreActifs
        for (i in reg.ordre) {
            if (!reg.actifs[i]) continue
            key(i) {
                val c = Cadran.entries[i]
                val r = o.indexOf(i)
                val vivant = car.vivant(i)
                val titre = remember(c, tTitre) {
                    tm.measure(c.nom, styleUi(polices, tTitre, 600, espacement = -0.01f))
                }
                Box(
                    Modifier.size(with(LocalDensity.current) { W.toDp() }, with(LocalDensity.current) { H.toDp() })
                        .graphicsLayer {
                            val s = car.S.value
                            transformOrigin = TransformOrigin(0f, 0f); scaleX = s; scaleY = s
                            translationX = W / 2 + s * (r * (W + car.gap) - car.off.value) + car.rebond.value
                            translationY = H / 2 + car.ty.value - s * H / 2
                        }
                        .drawWithContent {
                            if (!vivant) return@drawWithContent
                            val s = car.S.value
                            val x = W / 2 + s * (r * (W + car.gap) - car.off.value) + car.rebond.value
                            if (x > W || x + s * W < 0) return@drawWithContent      // hors de l'écran
                            if (editA > 0f) {
                                val ro = 0.039f * W; val rw = 0.011f * W; val rr = 0.07f * W + ro
                                drawRoundRect(hex("#48484A"), Offset(-ro + rw / 2, -ro + rw / 2), Size(W + 2 * ro - rw, H + 2 * ro - rw),
                                    CornerRadius(rr - rw / 2), alpha = editA, style = Stroke(rw))
                                if (reg.titres) drawText(titre, topLeft = Offset((W - titre.size.width) / 2,
                                    -(ro + tTitre * dens * 0.7f) - titre.size.height), alpha = editA)
                            }
                            drawContent()
                        }
                ) {
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        val k = 1f - 0.08f * glisseA; scaleX = k; scaleY = k
                        val rc = 0.07f * W * rondA
                        shape = RoundedCornerShape(rc); clip = rc > 0.5f
                    }) {
                        val P = reg.palette(c)
                        val animer = reg.animations && vivant
                        val intro = reg.animations && !introFaite.value && i == reg.cur
                        Crossfade(P, animationSpec = tween(if (reg.animations) 550 else 0), label = "palette") { p ->
                            Box(Modifier.fillMaxSize()) {
                                when (c) {
                                    Cadran.ANALOG -> CadranAnalog(p, intro = intro, animer = animer)
                                    Cadran.GROTESK, Cadran.SERIF, Cadran.ARRONDI -> CadranNumerique(c, p, animer = animer, intro = intro)
                                    Cadran.FLIP -> CadranFlip(p, animer = animer, intro = intro)
                                    Cadran.METEO -> CadranMeteo(p, animer = animer, intro = intro, vivant = vivant)
                                    Cadran.SOLEIL -> CadranSoleil(p, animer = animer, intro = intro)
                                    Cadran.WIDGETS -> CadranWidgets(p, animer = animer, vivant = vivant,
                                        gestes = if (p == P) car.gestes else null, interactif = vivant && car.mode == Mode.NORMAL)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Effet « verre » : fond gris translucide, liseré clair (le flou d'arrière-plan n'est pas reproduit). */
fun Modifier.verre(rayon: Float): Modifier =
    this.clip(RoundedCornerShape(rayon.dp)).background(GRIS_CTRL.a(.28f))
        .border(0.5.dp, Color.White.a(.18f), RoundedCornerShape(rayon.dp))

/** Un bouton qui se réduit pendant l'appui (comme :active { transform: scale(.94) }). */
@Composable
fun Modifier.bouton(echelle: Float = 0.94f, actif: Boolean = true, action: () -> Unit): Modifier {
    var appuye by remember { mutableStateOf(false) }
    val k by animateFloatAsState(if (appuye) echelle else 1f, tween(200), label = "appui")
    return this.graphicsLayer { scaleX = k; scaleY = k }
        .pointerInput(actif) {
            if (actif) detectTapGestures(onPress = { appuye = true; tryAwaitRelease(); appuye = false }, onTap = { action() })
        }
}

/** Points de page, nom du cadran, boutons du mode modification, version et petits messages. */
@Composable
private fun Habillage(car: Carrousel, pol: Polices) {
    val reg = car.reg
    val vh = car.H / car.dens / 100f
    val edit = car.mode == Mode.EDIT
    val normal = car.mode == Mode.NORMAL
    // points de page
    val pointsVus = (car.points && normal) || edit
    val aPoints by animateFloatAsState(if (pointsVus) 1f else 0f, tween(300), label = "points")
    val basPoints by animateFloatAsState(if (car.points && normal) 6f else 62f, tween(450, easing = RESSORT_UI), label = "basPoints")
    Box(Modifier.fillMaxSize()) {
        if (aPoints > 0f) Row(
            Modifier.align(Alignment.BottomCenter).graphicsLayer { alpha = aPoints; translationY = -(2.6f * vh + basPoints) * density }
                .clip(RoundedCornerShape(99.dp)).background(GRIS_CTRL.a(.28f)).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            reg.ordreActifs.forEach { i ->
                val on = i == reg.cur
                val k by animateFloatAsState(if (on) 1.25f else 1f, tween(400, easing = RESSORT_UI), label = "point")
                Box(Modifier.size(7.dp).graphicsLayer { scaleX = k; scaleY = k }.clip(CircleShape).background(if (on) Color.White else Color.White.a(.3f)))
            }
        }
        // nom du cadran pendant un glissement
        val nomVu = car.points && normal && reg.titres
        val aNom by animateFloatAsState(if (nomVu) 1f else 0f, tween(300), label = "nom")
        val yNom by animateFloatAsState(if (nomVu) 0f else 6f, tween(450, easing = RESSORT_UI), label = "yNom")
        if (aNom > 0f) BasicText(Cadran.entries[reg.cur].nom,
            Modifier.align(Alignment.BottomCenter).graphicsLayer { alpha = aNom; translationY = (yNom - 2.6f * vh - 52f) * density },
            style = styleUi(pol, 15f, 600).copy(shadow = Shadow(Color.Black.a(.45f), Offset(0f, car.dens), 8f * car.dens)))
        // Réglages + Personnaliser
        val aAct by animateFloatAsState(if (edit) 1f else 0f, tween(300), label = "actions")
        val pAct by animateFloatAsState(if (edit) 1f else 0f, tween(500, easing = RESSORT_UI), label = "actionsT")
        val yAct = if (car.mode == Mode.NORMAL) 30f else 20f
        if (aAct > 0f) Row(
            Modifier.align(Alignment.BottomCenter).graphicsLayer {
                alpha = aAct; val k = 0.9f + 0.1f * pAct; scaleX = k; scaleY = k
                translationY = (-2.6f * vh + yAct * (1 - pAct)) * density
            },
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.size(46.dp).bouton(actif = edit) { car.changerMode(Mode.REGLAGES) }.verre(23f)) {
                IconeVue(Icones2.reglages, 22f, Color.White, Modifier.fillMaxSize())
            }
            Box(Modifier.height(46.dp).bouton(actif = edit) { car.changerMode(Mode.PANNEAU) }.verre(23f).padding(horizontal = 26.dp),
                contentAlignment = Alignment.Center) {
                BasicText("Personnaliser", style = styleUi(pol, 17f, 600).copy(letterSpacing = (-0.2f / 17f).em))
            }
        }
        // version
        val versionVue = car.mode == Mode.EDIT || car.mode == Mode.REGLAGES
        val aVer by animateFloatAsState(if (versionVue) 1f else 0f, tween(300), label = "version")
        if (aVer > 0f) BasicText("V $VERSION_DESIGN",
            Modifier.align(Alignment.BottomEnd).graphicsLayer { alpha = aVer; translationY = (-2.6f * vh - 13f + 8f * (1 - aVer)) * density }
                .padding(end = 16.dp),
            style = styleUi(pol, 12f, 500, BLANC_GRIS.a(.45f)).copy(letterSpacing = (0.2f / 12f).em))
        // petit message
        var dernierToast by remember { mutableStateOf("") }
        car.toast?.let { dernierToast = it }
        val aToast by animateFloatAsState(if (car.toast != null) 1f else 0f, tween(if (car.toast != null) 200 else 300), label = "toast")
        val pToast by animateFloatAsState(if (car.toast != null) 1f else 0f, tween(500, easing = RESSORT_UI), label = "toastT")
        if (aToast > 0f) Box(
            Modifier.align(Alignment.TopCenter).padding(top = 22.dp).widthIn(max = min(560f, car.W / car.dens - 40f).dp)
                .graphicsLayer { alpha = aToast; translationY = -(1 - pToast) * 1.4f * size.height - 22f * density * (1 - pToast) }
                // sans flou d'arrière-plan, le verre seul laisse voir le cadran à travers le texte : fond plus dense
                .clip(RoundedCornerShape(22.dp)).background(Color(28, 28, 30).a(.82f)).verre(22f)
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            BasicText(dernierToast, style = styleUi(pol, 15f, 500).copy(lineHeight = (15f * 1.35f).sp, textAlign = TextAlign.Center))
        }
    }
}
