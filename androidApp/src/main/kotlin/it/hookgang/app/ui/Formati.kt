package it.hookgang.app.ui

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Formati di data e ora in italiano, nel fuso del telefono. */
object Formati {
    private val italiano = Locale.ITALIAN
    private val giornoLungo = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", italiano)
    private val giornoBreve = DateTimeFormatter.ofPattern("d MMM yyyy", italiano)
    private val giornoNumerico = DateTimeFormatter.ofPattern("dd/MM/yyyy", italiano)
    private val ora = DateTimeFormatter.ofPattern("HH:mm", italiano)

    fun zona(): ZoneId = ZoneId.systemDefault()

    fun data(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zona()).toLocalDate()

    fun giornoLungo(millis: Long): String = giornoLungo.format(Instant.ofEpochMilli(millis).atZone(zona()))
        .replaceFirstChar { it.titlecase(italiano) }

    fun giornoBreve(millis: Long): String = giornoBreve.format(Instant.ofEpochMilli(millis).atZone(zona()))

    fun giornoNumerico(millis: Long): String = giornoNumerico.format(Instant.ofEpochMilli(millis).atZone(zona()))

    fun ora(millis: Long): String = ora.format(Instant.ofEpochMilli(millis).atZone(zona()))

    fun numero(valore: Double): String =
        if (valore % 1.0 == 0.0) valore.toLong().toString() else String.format(italiano, "%.1f", valore)

    /** Peso scritto dall'utente, fino a due decimali: "1,25". */
    fun peso(kg: Double): String =
        String.format(italiano, "%.2f", kg).trimEnd('0').trimEnd(',', '.')

    fun pesci(n: Int) = if (n == 1) "1 pesce" else "$n pesci"
}
