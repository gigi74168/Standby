package com.standbyme.app.horloge

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/* Panneau des couleurs (mode « Personnaliser ») et fenêtre des réglages. */

private val FOND_REG = hex("#1C1C1E")
private val FOND_NAV = hex("#161618")
private val FOND_GROUPE = hex("#2C2C2E")
private val BLEU = hex("#0A84FF")
private val SEPARATEUR = Color(84, 84, 88)

// ---------------------------------------------------------------- Couleur

@Composable
fun PanneauCouleur(car: Carrousel, pol: Polices) {
    val vu = car.mode == Mode.PANNEAU
    val p by animateFloatAsState(if (vu) 1f else 0f, tween(550, easing = RESSORT_UI), label = "sheet")
    if (p == 0f) return
    val reg = car.reg
    val c = Cadran.entries[reg.cur]
    val pals = PALETTES.getValue(c)
    val choisie = reg.pal[reg.cur]
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val largeur = min(420f, maxWidth.value - 32f)
        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 22.dp).width(largeur.dp)
                .graphicsLayer { translationY = (1 - p) * (size.height + 140.dp.toPx() + 22.dp.toPx()) }
                .clip(RoundedCornerShape(34.dp)).background(Color(30, 30, 32).a(.88f))  // .72 + flou dans le HTML ; sans flou on fonce un peu
                .border(0.5.dp, Color.White.a(.14f), RoundedCornerShape(34.dp))
                .pointerInput(Unit) { detectTapGestures { } }
                .padding(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 26.dp)
        ) {
            Box(Modifier.fillMaxWidth().height(40.dp)) {
                BasicText("Couleur", Modifier.align(Alignment.Center),
                    style = styleUi(pol, 17f, 600).copy(letterSpacing = (-0.3f / 17f).em))
                BoutonOk(Modifier.align(Alignment.CenterEnd)) { car.changerMode(Mode.NORMAL) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(22.dp, Alignment.CenterHorizontally)) {
                pals.forEachIndexed { k, pal ->
                    Pastille(pal, k == choisie) {
                        if (k != choisie) car.maj { r -> r.copy(pal = r.pal.toMutableList().also { it[r.cur] = k }) }
                    }
                }
            }
            BasicText(pals[choisie].nom, Modifier.fillMaxWidth().padding(top = 16.dp),
                style = styleUi(pol, 13f, 500, BLANC_GRIS.a(.6f)).copy(textAlign = TextAlign.Center))
        }
    }
}

@Composable
private fun Pastille(pal: Palette, choisie: Boolean, action: () -> Unit) {
    val anneau by animateFloatAsState(if (choisie) 1f else 0f, tween(200), label = "pastille")
    Canvas(Modifier.size(50.dp).bouton(0.88f) { action() }) {
        val r = size.width / 2
        // demi-disque en diagonale : couleur du texte en haut à gauche, fond en bas à droite
        val cercle = Path().apply { addOval(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height)) }
        clipPath(cercle) {
            drawRect(pal.bg)
            drawPath(Path().apply { moveTo(0f, 0f); lineTo(size.width, 0f); lineTo(0f, size.height); close() }, pal.fg)
        }
        drawCircle(Color.White.a(.25f), r - 0.25.dp.toPx(), style = Stroke(0.5.dp.toPx()))
        if (anneau > 0f) {
            drawCircle(Color(30, 30, 32), r + 1.5.dp.toPx(), style = Stroke(3.dp.toPx()), alpha = anneau)
            drawCircle(Color.White, r + 4.25.dp.toPx(), style = Stroke(2.5.dp.toPx()), alpha = anneau)
        }
    }
}

@Composable
private fun BoutonOk(modifier: Modifier = Modifier, action: () -> Unit) {
    Box(modifier.size(40.dp).bouton(0.9f) { action() }.clip(CircleShape).background(Color.White)) {
        IconeVue(Icones2.coche, 18f, Color.Black, Modifier.fillMaxSize())
    }
}

// ---------------------------------------------------------------- Réglages

private val SECTIONS = listOf(
    Triple("Cadrans", hex("#FF9F0A"), Icones2.ongCadrans), Triple("Widgets", BLEU, Icones2.ongWidgets),
    Triple("Affichage", hex("#BF5AF2"), Icones2.ongAffichage), Triple("À propos", hex("#636366"), Icones2.ongInfo),
)

@Composable
fun PanneauReglages(car: Carrousel, pol: Polices) {
    val vu = car.mode == Mode.REGLAGES
    val a by animateFloatAsState(if (vu) 1f else 0f, tween(if (vu) 300 else 300), label = "reglages")
    val t by animateFloatAsState(if (vu) 1f else 0f, tween(500, easing = RESSORT_UI), label = "reglagesT")
    val voile by animateFloatAsState(if (vu) 1f else 0f, tween(350), label = "voile")
    if (voile == 0f && a == 0f) return
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = voile }.background(Color.Black.a(.5f))
        .then(if (vu) Modifier.pointerInput(Unit) { detectTapGestures { car.changerMode(Mode.EDIT) } } else Modifier))
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val vw = maxWidth.value; val vhh = maxHeight.value
        val compact = vw <= 700f || vhh <= 460f
        val l = if (compact) vw else min(860f, vw - 40f)
        val h = if (compact) vhh else min(640f, vhh - 40f)
        val forme = RoundedCornerShape(if (compact) 0.dp else 28.dp)
        Box(
            Modifier.align(Alignment.Center).size(l.dp, h.dp)
                .graphicsLayer {
                    alpha = a; val k = 0.94f + 0.06f * t; scaleX = k; scaleY = k
                    translationY = 0.02f * size.height * (1 - t)
                }
                .clip(forme).background(FOND_REG)
                .then(if (compact) Modifier else Modifier.border(0.5.dp, Color.White.a(.12f), forme))
                .then(if (vu) Modifier.pointerInput(Unit) { detectTapGestures { } } else Modifier)
        ) {
            if (compact) Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().background(FOND_NAV).horizontalScroll(rememberScrollState())
                        .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SECTIONS.forEachIndexed { i, (nom, coul, ic) ->
                        val actif = car.section == i
                        Row(
                            Modifier.clip(RoundedCornerShape(20.dp)).background(if (actif) BLEU else GRIS_CTRL.a(.16f))
                                .appui { car.section = i }.padding(start = 6.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(Modifier.size(26.dp).clip(RoundedCornerShape(13.dp)).background(coul)) { IconeVue(ic, 18f, Color.White, Modifier.fillMaxSize()) }
                            BasicText(nom, style = styleUi(pol, 15f, 500))
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(0.5.dp).background(SEPARATEUR.a(.5f)))
                CorpsReglages(car, pol, compact = true)
            } else Row(Modifier.fillMaxSize()) {
                Column(
                    Modifier.width(232.dp).fillMaxHeight().background(FOND_NAV).padding(horizontal = 12.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    BasicText("Réglages", Modifier.padding(start = 10.dp, end = 10.dp, bottom = 16.dp),
                        style = styleUi(pol, 28f, 700, espacement = -0.02f))
                    SECTIONS.forEachIndexed { i, (nom, coul, ic) ->
                        val actif = car.section == i
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(if (actif) BLEU else Color.Transparent)
                                .appui { car.section = i }.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)
                        ) {
                            Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(coul)) { IconeVue(ic, 18f, Color.White, Modifier.fillMaxSize()) }
                            BasicText(nom, style = styleUi(pol, 16f, 500))
                        }
                    }
                }
                Box(Modifier.width(0.5.dp).fillMaxHeight().background(SEPARATEUR.a(.5f)))
                Box(Modifier.weight(1f)) { CorpsReglages(car, pol, compact = false) }
            }
        }
    }
}

@Composable
private fun CorpsReglages(car: Carrousel, pol: Polices, compact: Boolean) {
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(
                start = if (compact) 18.dp else 24.dp, end = if (compact) 18.dp else 24.dp,
                top = if (compact) 14.dp else 20.dp, bottom = if (compact) 8.dp else 12.dp
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicText(SECTIONS[car.section].first, Modifier.weight(1f), style = styleUi(pol, 22f, 700, espacement = -0.01f))
            BoutonOk { car.changerMode(Mode.EDIT) }
        }
        // apparition de la section (fondu + petit glissement)
        val apparait = remember { Animatable(1f) }
        LaunchedEffect(car.section) { apparait.snapTo(0f); apparait.animateTo(1f, tween(400, easing = RESSORT_UI)) }
        val defile = rememberScrollState()
        LaunchedEffect(car.section) { defile.scrollTo(0) }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(defile)
                .padding(start = if (compact) 16.dp else 24.dp, end = if (compact) 16.dp else 24.dp, top = 4.dp, bottom = if (compact) 24.dp else 28.dp)
                .graphicsLayer { alpha = apparait.value; translationY = 8.dp.toPx() * (1 - apparait.value) }
        ) {
            when (car.section) {
                0 -> SectionCadrans(car, pol)
                1 -> SectionWidgets(car, pol)
                2 -> SectionAffichage(car, pol)
                else -> SectionAPropos(pol)
            }
        }
    }
}

@Composable
private fun Legende(pol: Polices, texte: String, haut: Dp = 0.dp) =
    BasicText(texte, Modifier.padding(start = 16.dp, bottom = 8.dp, top = haut), style = styleUi(pol, 13f, 500, BLANC_GRIS.a(.6f)))

@Composable
private fun Astuce(pol: Polices, texte: String) =
    BasicText(texte, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp), style = styleUi(pol, 13f, 400, BLANC_GRIS.a(.45f)))

@Composable
private fun Groupe(contenu: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(FOND_GROUPE)) { contenu() }
}

/** Une ligne de réglage : icône, nom (+ petite description), et à droite un interrupteur, un champ ou une valeur. */
@Composable
private fun Ligne(
    pol: Polices, nom: String, descr: String?, separateur: Dp?, modifier: Modifier = Modifier, gauche: Dp = 14.dp,
    debut: @Composable () -> Unit = {}, fin: @Composable () -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp)
            .drawBehind { if (separateur != null) drawLine(SEPARATEUR.a(.65f), Offset(separateur.toPx(), 0f), Offset(size.width, 0f), 0.5.dp.toPx()) }
            .padding(start = gauche, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        debut()
        Column(Modifier.weight(1f)) {
            BasicText(nom, style = styleUi(pol, 16f, 400))
            if (descr != null) BasicText(descr, Modifier.padding(top = 2.dp), style = styleUi(pol, 13f, 400, BLANC_GRIS.a(.6f)))
        }
        fin()
    }
}

@Composable
private fun Interrupteur(coche: Boolean, action: () -> Unit) {
    val fond by animateColorAsState(if (coche) hex("#34C759") else Color(120, 120, 128).a(.32f), tween(250), label = "inter")
    val x by animateFloatAsState(if (coche) 20f else 0f, tween(300, easing = RESSORT_UI), label = "interX")
    Box(Modifier.size(51.dp, 31.dp).clip(RoundedCornerShape(16.dp)).background(fond).appui { action() }) {
        Box(Modifier.offset((2f + x).dp, 2.dp).size(27.dp).clip(CircleShape).background(Color.White))
    }
}

@Composable
private fun Vignette(couleur: Color, contenu: @Composable () -> Unit) {
    Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(couleur), contentAlignment = Alignment.Center) { contenu() }
}

@Composable
private fun VignetteCadran(c: Cadran, P: Palette, pol: Polices) {
    val fond = if (c == Cadran.FLIP) P.tuile else if (P.bg == Color.Black) FOND_REG else P.bg
    Vignette(fond) {
        val ic = when (c) {
            Cadran.ANALOG -> Icones2.vAnalog; Cadran.METEO -> Icones2.vMeteo
            Cadran.SOLEIL -> Icones2.vSoleil; Cadran.WIDGETS -> Icones2.vWidgets; else -> null
        }
        if (ic != null) IconeVue(ic, 18f, P.fg, Modifier.fillMaxSize())
        else BasicText("09", style = styleUi(pol, 13f, 700, P.fg, espacement = -0.02f).copy(
            fontFamily = when (c) { Cadran.GROTESK -> pol.grotesk; Cadran.SERIF -> pol.serif; else -> pol.sys }))
    }
}

/** Liste réordonnable (poignée ≡ à glisser) avec un interrupteur par ligne. */
@Composable
private fun ListeOrdre(
    pol: Polices, ordre: List<Int>, actifs: List<Boolean>, nom: (Int) -> String, descr: (Int) -> String,
    vignette: @Composable (Int) -> Unit, basculer: (Int) -> Unit, appliquer: (List<Int>) -> Unit,
) {
    var deplace by remember { mutableStateOf(-1) }
    var dy by remember { mutableFloatStateOf(0f) }
    val hDp = 56.dp
    Groupe {
        ordre.forEachIndexed { pos, i ->
            key(i) {
                val hPx = with(androidx.compose.ui.platform.LocalDensity.current) { hDp.toPx() }
                val n = ordre.size
                val vers = if (deplace < 0) -1 else (deplace + (dy / hPx).roundToInt()).coerceIn(0, n - 1)
                val decale = when {
                    deplace < 0 || pos == deplace -> 0f
                    deplace < vers && pos > deplace && pos <= vers -> -hPx
                    deplace > vers && pos < deplace && pos >= vers -> hPx
                    else -> 0f
                }
                val dec by animateFloatAsState(decale, tween(250, easing = RESSORT_UI), label = "decale")
                val moi = pos == deplace
                Ligne(pol, nom(i), descr(i), separateur = if (pos > 0 && !moi) 90.dp else null, gauche = 2.dp,
                    modifier = Modifier.zIndex(if (moi) 2f else 0f)
                        .graphicsLayer { translationY = if (moi) dy else dec; if (moi) { scaleX = 1.02f; scaleY = 1.02f } }
                        .then(if (moi) Modifier.clip(RoundedCornerShape(12.dp)).background(hex("#3A3A3C")) else Modifier.background(FOND_GROUPE)),
                    debut = {
                        Box(Modifier.size(34.dp, 44.dp).pointerInput(ordre) {
                            detectDragGestures(
                                onDragStart = { deplace = pos; dy = 0f },
                                onDragEnd = {
                                    val v = (pos + (dy / hPx).roundToInt()).coerceIn(0, n - 1)
                                    deplace = -1; dy = 0f
                                    if (v != pos) appliquer(ordre.deplace(pos, v))
                                },
                                onDragCancel = { deplace = -1; dy = 0f },
                            ) { ch, d ->
                                ch.consume()
                                dy = (dy + d.y).coerceIn(-pos * hPx - hPx * 0.3f, (n - 1 - pos) * hPx + hPx * 0.3f)
                            }
                        }) { IconeVue(Icones2.poignee, 18f, BLANC_GRIS.a(.4f), Modifier.fillMaxSize()) }
                        vignette(i)
                    },
                    fin = { Interrupteur(actifs[i]) { basculer(i) } })
            }
        }
    }
}

@Composable
private fun SectionCadrans(car: Carrousel, pol: Polices) {
    val reg = car.reg
    Legende(pol, "Cadrans affichés quand tu glisses")
    ListeOrdre(pol, reg.ordre, reg.actifs, { Cadran.entries[it].nom }, { Cadran.entries[it].descr },
        vignette = { VignetteCadran(Cadran.entries[it], reg.palette(Cadran.entries[it]), pol) },
        basculer = { i ->
            val r = car.reg
            if (r.actifs[i] && r.actifs.count { it } == 1) { car.montrerToast("Garde au moins un cadran affiché.", 2500); return@ListeOrdre }
            car.maj { x ->
                val actifs = x.actifs.toMutableList().also { it[i] = !it[i] }
                var cur = x.cur
                if (!actifs[cur]) {   // le cadran affiché vient d'être désactivé : on passe au plus proche
                    val p = x.ordre.indexOf(i)
                    cur = x.ordre.filter { actifs[it] }.minBy { kotlin.math.abs(x.ordre.indexOf(it) - p) }
                }
                x.copy(actifs = actifs, cur = cur)
            }
            car.placer(false)
        },
        appliquer = { o -> car.maj { it.copy(ordre = o) }; car.placer(false) })
    Astuce(pol, "Fais glisser ≡ pour changer l'ordre. Un appui long sur l'horloge permet aussi de changer les couleurs.")
}

@Composable
private fun SectionWidgets(car: Carrousel, pol: Polices) {
    val reg = car.reg
    Legende(pol, "Pile du cadran Widgets")
    ListeOrdre(pol, reg.ordreWidgets, reg.widgetsActifs, { NOMS_WIDGETS[it] }, { DESCR_WIDGETS[it] },
        vignette = { i -> val (c, ic) = Icones2.WIDGETS_IC[i]; Vignette(c) { IconeVue(ic, 18f, Color.White, Modifier.fillMaxSize()) } },
        basculer = { i ->
            val r = car.reg
            if (r.widgetsActifs[i] && r.widgetsActifs.count { it } == 1) { car.montrerToast("Garde au moins un widget affiché.", 2500); return@ListeOrdre }
            car.maj { x -> x.copy(widgetsActifs = x.widgetsActifs.toMutableList().also { it[i] = !it[i] }) }
        },
        appliquer = { o -> car.maj { it.copy(ordreWidgets = o) } })
    Astuce(pol, "Glisse vers le haut ou le bas sur la pile pour passer d'un widget à l'autre. Appuie sur une valeur de la Bourse pour voir son graphique en grand.")
}

@Composable
private fun SectionAffichage(car: Carrousel, pol: Polices) {
    val reg = car.reg
    Groupe {
        Ligne(pol, "Nom des cadrans", "Au-dessus des cartes et pendant un glissement", null,
            debut = { Vignette(hex("#30D158")) { IconeVue(Icones2.titres, 18f, Color.White, Modifier.fillMaxSize()) } },
            fin = { Interrupteur(reg.titres) { car.maj { it.copy(titres = !it.titres) } } })
        Ligne(pol, "Animations", "Chiffres qui défilent, transitions, fonds animés", 58.dp,
            debut = { Vignette(hex("#FF375F")) { IconeVue(Icones2.anim, 18f, Color.White, Modifier.fillMaxSize()) } },
            fin = { Interrupteur(reg.animations) { car.maj { it.copy(animations = !it.animations) } } })
        Ligne(pol, "Trotteuse fluide", "Désactivée : elle avance par crans, comme une montre", 58.dp,
            debut = { Vignette(hex("#FF9F0A")) { IconeVue(Icones2.fluide, 18f, Color.White, Modifier.fillMaxSize()) } },
            fin = { Interrupteur(reg.trotteuseFluide) { car.maj { it.copy(trotteuseFluide = !it.trotteuseFluide) } } })
    }
    Legende(pol, "Météo", haut = 26.dp)
    Groupe {
        var texte by remember { mutableStateOf(reg.lieu) }
        Ligne(pol, "Nom du lieu", "Affiché sur le widget Météo", null,
            debut = { Vignette(BLEU) { IconeVue(Icones2.lieu, 18f, Color.White, Modifier.fillMaxSize()) } },
            fin = {
                Box(Modifier.width(170.dp).clip(RoundedCornerShape(9.dp)).background(GRIS_CTRL.a(.24f)).padding(horizontal = 10.dp, vertical = 7.dp)) {
                    BasicTextField(texte, { v ->
                        texte = v.take(24)
                        car.maj { it.copy(lieu = texte.trim().ifEmpty { Demo.LIEU }) }
                    }, singleLine = true, cursorBrush = SolidColor(BLEU),
                        textStyle = styleUi(pol, 16f, 400).copy(textAlign = TextAlign.End), modifier = Modifier.fillMaxWidth())
                }
            })
    }
}

@Composable
private fun SectionAPropos(pol: Polices) {
    Groupe {
        Ligne(pol, "Version", null, null, fin = { BasicText("V $VERSION_DESIGN", style = styleUi(pol, 16f, 400, BLANC_GRIS.a(.6f))) })
        Ligne(pol, "Météo, bourse et actus", "Données de démonstration pour l'instant (pas encore reliées)", 14.dp)
        Ligne(pol, "Design", "Repris de l'horloge en mode veille (HTML v$VERSION_DESIGN)", 14.dp)
    }
}
