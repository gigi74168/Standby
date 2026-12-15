package com.standbyme.app

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.standbyme.app.horloge.Ecran
import com.standbyme.app.horloge.EcranVeille
import com.standbyme.app.horloge.Polices
import com.standbyme.app.plateforme.ReglagesStockes
import com.standbyme.app.plateforme.SonsAndroid

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // L'écran reste allumé : c'est tout l'intérêt d'un mode veille.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        val stockage = ReglagesStockes(this)
        val reglages = mutableStateOf(stockage.lire())
        val ms = mutableLongStateOf(System.currentTimeMillis())
        val ecran = Ecran(ms, reglages, { f -> reglages.value = f(reglages.value).also(stockage::ecrire) }, SonsAndroid(this))
        // Roboto (police système) pour l'interface, et les deux polices du HTML pour les cadrans
        val polices = Polices(
            sys = FontFamily.Default,
            grotesk = FontFamily(Font(R.font.stby_grotesk)),
            serif = FontFamily(Font(R.font.stby_serif)),
        )

        setContent {
            // l'heure avance à chaque image (les aiguilles et les chiffres en dépendent)
            LaunchedEffect(Unit) { while (true) withFrameMillis { ms.longValue = System.currentTimeMillis() } }
            // retour : ferme la fiche Bourse, les réglages, le mode modification ; sinon quitte l'appli
            BackHandler { if (!ecran.retour()) finish() }
            EcranVeille(ecran, polices)
        }
    }
}
