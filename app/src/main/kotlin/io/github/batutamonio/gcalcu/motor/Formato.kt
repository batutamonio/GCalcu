package io.github.batutamonio.gcalcu.motor

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Cómo se escriben los números: coma decimal, punto de miles y «E» en la notación científica. */
object Formato {
    /** Cifras significativas de los resultados de Simple y Científica. */
    const val CIFRAS = 15
    private val GRANDE = BigDecimal("1E+15")
    private val PEQUENO = BigDecimal("1E-6")

    /**
     * Resultado para mostrar: hasta 15 cifras significativas, con puntos de miles.
     * Desde 10^15, o por debajo de 10^-6, pasa a notación científica: 1,844674407371E+19.
     */
    fun resultado(v: BigDecimal): String {
        if (v.signum() == 0) return "0"
        val r = v.round(MathContext(CIFRAS, RoundingMode.HALF_UP)).stripTrailingZeros()
        val a = r.abs()
        return if (a >= GRANDE || a < PEQUENO) cientifico(r) else plano(r, miles = true)
    }

    /** El resultado sin puntos de miles, para seguir operando con él en la expresión. */
    fun paraExpresion(texto: String) = texto.replace(".", "")

    private fun cientifico(r: BigDecimal): String {
        val exponente = r.precision() - r.scale() - 1
        val mantisa = r.movePointLeft(exponente).stripTrailingZeros()
        val signo = if (exponente >= 0) "+" else "-"
        return plano(mantisa, miles = false) + "E" + signo + kotlin.math.abs(exponente)
    }

    private fun plano(r: BigDecimal, miles: Boolean): String {
        val negativo = r.signum() < 0
        val texto = r.abs().toPlainString()
        val punto = texto.indexOf('.')
        val entera = if (punto < 0) texto else texto.substring(0, punto)
        val decimales = if (punto < 0) "" else texto.substring(punto + 1)
        val enteraFormateada = if (miles) agrupar(entera) else entera
        val cuerpo = if (decimales.isEmpty()) enteraFormateada else "$enteraFormateada,$decimales"
        return if (negativo) "${Calculadora.MENOS}$cuerpo" else cuerpo
    }

    private fun agrupar(entera: String): String {
        val sb = StringBuilder()
        entera.forEachIndexed { i, c ->
            if (i > 0 && (entera.length - i) % 3 == 0) sb.append('.')
            sb.append(c)
        }
        return sb.toString()
    }
}
