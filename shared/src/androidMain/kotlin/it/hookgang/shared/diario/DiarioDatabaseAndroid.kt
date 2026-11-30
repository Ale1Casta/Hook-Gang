package it.hookgang.shared.diario

import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.Dispatchers

fun creaDiarioDatabase(context: Context): DiarioDatabase {
    val appContext = context.applicationContext
    return Room.databaseBuilder<DiarioDatabase>(
        context = appContext,
        name = appContext.getDatabasePath(DiarioDatabase.NOME_FILE).absolutePath,
    )
        .setQueryCoroutineContext(Dispatchers.IO)
        .build()
}
