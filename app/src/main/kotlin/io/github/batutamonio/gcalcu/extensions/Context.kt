package io.github.batutamonio.gcalcu.extensions

import android.content.Context
import io.github.batutamonio.gcalcu.R
import io.github.batutamonio.gcalcu.helpers.Config
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

val Context.config: Config get() = Config.newInstance(applicationContext)

/** Cuándo se hizo una operación: «9:38» hoy, «ayer», «25/11» este año o «25/11/2025». */
fun Context.cuando(milis: Long): String {
    val zona = ZoneId.systemDefault()
    val momento = Instant.ofEpochMilli(milis).atZone(zona)
    val dia = momento.toLocalDate()
    val hoy = LocalDate.now(zona)
    return when {
        dia == hoy -> "${momento.hour}:${momento.minute.toString().padStart(2, '0')}"
        dia == hoy.minusDays(1) -> getString(R.string.ayer)
        dia.year == hoy.year -> dia.format(DateTimeFormatter.ofPattern("d/M"))
        else -> dia.format(DateTimeFormatter.ofPattern("d/M/yyyy"))
    }
}
