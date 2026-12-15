package com.standbyme.app.horloge

import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import java.time.LocalDateTime

/** Ce que tous les cadrans partagent : l'heure qui avance, les options et les données (de démo pour l'instant). */
class Env(
    /** Heure actuelle en ms (epoch), mise à jour à chaque image quand une animation en a besoin. */
    val ms: State<Long>,
    val reglages: State<Reglages>,
    val meteo: State<Meteo>,
    val bourse: State<Map<String, Cours>>,
    val actus: State<List<Actu>>,
    val widgets: EtatWidgets,
    val ouvrirFiche: (String) -> Unit,
    /** Modifie les réglages (et les sauvegarde). */
    val majReglages: ((Reglages) -> Reglages) -> Unit = {},
) {
    val now: LocalDateTime get() = versLocal(ms.value)
}

val LocalEnv = staticCompositionLocalOf<Env> { error("Env non fourni") }

/** L'heure, arrondie à la minute (les textes ne changent qu'une fois par minute). */
@Composable
fun minuteCourante(env: Env): LocalDateTime {
    val m by remember(env) { derivedStateOf { env.ms.value / 60_000 } }
    return remember(m) { versLocal(m * 60_000).let { if (it.second != 0) it.withSecond(0) else it } }
}
