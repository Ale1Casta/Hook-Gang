package it.hookgang.app.dati

import android.content.Context
import androidx.core.content.edit
import it.hookgang.shared.gruppo.ArchivioSessione

/** La sessione di Supabase nelle preferenze private dell'app: resta tra un avvio e l'altro. */
class ArchivioSessioneAndroid(context: Context) : ArchivioSessione {
    private val prefs = context.applicationContext.getSharedPreferences("gruppo", Context.MODE_PRIVATE)

    override fun leggi(): String? = prefs.getString(CHIAVE, null)

    override fun scrivi(json: String?) = prefs.edit {
        if (json == null) remove(CHIAVE) else putString(CHIAVE, json)
    }

    private companion object {
        const val CHIAVE = "sessione"
    }
}
