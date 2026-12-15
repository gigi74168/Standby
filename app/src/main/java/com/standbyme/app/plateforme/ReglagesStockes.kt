package com.standbyme.app.plateforme

import android.content.Context
import androidx.core.content.edit
import com.standbyme.app.horloge.Reglages

/**
 * Sauvegarde des réglages de l'horloge (équivalent du localStorage du HTML).
 * Fichier séparé de l'ancien "standbyme_settings", qui ne concerne que les anciens designs.
 */
class ReglagesStockes(context: Context) {
    private val prefs = context.getSharedPreferences("standbyme_horloge", Context.MODE_PRIVATE)

    fun lire(): Reglages {
        val d = Reglages()
        if (!prefs.contains("cur")) return d
        fun ints(k: String, def: List<Int>) = prefs.getString(k, null)?.split(',')?.mapNotNull { it.toIntOrNull() } ?: def
        fun bools(k: String, def: List<Boolean>) = prefs.getString(k, null)?.split(',')?.map { it == "1" } ?: def
        return Reglages(
            cur = prefs.getInt("cur", d.cur),
            pal = ints("pal", d.pal),
            actifs = bools("actifs", d.actifs),
            ordre = ints("ordre", d.ordre),
            titres = prefs.getBoolean("titres", d.titres),
            animations = prefs.getBoolean("animations", d.animations),
            trotteuseFluide = prefs.getBoolean("trotteuseFluide", d.trotteuseFluide),
            lieu = prefs.getString("lieu", d.lieu) ?: d.lieu,
            widget = prefs.getInt("widget", d.widget),
            widgetsActifs = bools("widgetsActifs", d.widgetsActifs),
            ordreWidgets = ints("ordreWidgets", d.ordreWidgets),
        ).valide()
    }

    fun ecrire(r: Reglages) = prefs.edit {
        putInt("cur", r.cur)
        putString("pal", r.pal.joinToString(","))
        putString("actifs", r.actifs.joinToString(",") { if (it) "1" else "0" })
        putString("ordre", r.ordre.joinToString(","))
        putBoolean("titres", r.titres)
        putBoolean("animations", r.animations)
        putBoolean("trotteuseFluide", r.trotteuseFluide)
        putString("lieu", r.lieu)
        putInt("widget", r.widget)
        putString("widgetsActifs", r.widgetsActifs.joinToString(",") { if (it) "1" else "0" })
        putString("ordreWidgets", r.ordreWidgets.joinToString(","))
    }
}
