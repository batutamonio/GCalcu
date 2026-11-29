package io.github.batutamonio.gcalcu.motor

import io.github.batutamonio.gcalcu.motor.Calculadora.MENOS
import java.math.BigDecimal

/**
 * Un número que se escribe con el teclado de Conversión: cifras, coma, ±, 00 y ×10ⁿ («E»).
 * Hasta 15 cifras y un exponente de hasta 3. Solo guarda el texto; [valor] lo interpreta.
 */
class EditorNumero(texto: String = "") {
    var texto = texto
        private set

    companion object {
        const val MAX_CIFRAS = 15
        const val MAX_EXPONENTE = 3
    }

    private fun mantisa() = texto.substringBefore('E')
    private fun exponente() = if ('E' in texto) texto.substringAfter('E') else null

    fun poner(nuevo: String) {
        texto = nuevo
    }

    fun pulsar(tecla: String) {
        when (tecla) {
            "C" -> texto = ""
            "⌫" -> texto = texto.dropLast(1)
            "00" -> {
                cifra('0')
                cifra('0')
            }
            "," -> coma()
            "±" -> signo()
            "E" -> if ('E' !in texto && mantisa().any { it.isDigit() }) texto += "E"
            else -> if (tecla.length == 1 && tecla[0].isDigit()) cifra(tecla[0])
        }
    }

    private fun cifra(c: Char) {
        val exp = exponente()
        if (exp != null) {
            if (exp.count { it.isDigit() } < MAX_EXPONENTE) texto += c
            return
        }
        val m = mantisa()
        if (m.count { it.isDigit() } >= MAX_CIFRAS) return
        // «07» se queda en «7»
        if (m.removePrefix(MENOS.toString()) == "0") texto = texto.dropLast(1)
        texto += c
    }

    private fun coma() {
        if ('E' in texto || ',' in texto) return
        if (mantisa().none { it.isDigit() }) texto += "0"
        texto += ","
    }

    private fun signo() {
        val e = texto.indexOf('E')
        texto = if (e >= 0) {
            val exp = texto.substring(e + 1)
            texto.substring(0, e + 1) + if (exp.startsWith(MENOS)) exp.drop(1) else "$MENOS$exp"
        } else if (texto.startsWith(MENOS)) {
            texto.drop(1)
        } else {
            "$MENOS$texto"
        }
    }

    /** El número escrito, o null si aún no hay ninguna cifra. Una «E» sin exponente cuenta como ×10⁰. */
    fun valor(): Double? {
        val m = mantisa()
        if (m.none { it.isDigit() }) return null
        var t = m.replace(MENOS, '-').replace(',', '.').removeSuffix(".")
        val exp = exponente()?.replace(MENOS, '-')
        if (exp != null && exp.any { it.isDigit() }) t += "E$exp"
        return BigDecimal(t).toDouble()
    }
}
