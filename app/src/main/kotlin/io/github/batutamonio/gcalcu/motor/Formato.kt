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
    fun resultado(v: BigDecimal, cifras: Int = CIFRAS): String {
        if (v.signum() == 0) return "0"
        val r = v.round(MathContext(cifras, RoundingMode.HALF_UP)).stripTrailingZeros()
        val a = r.abs()
        return if (a >= GRANDE || a < PEQUENO) cientifico(r) else plano(r, miles = true)
    }

    /** Resultado de Conversión: 10 cifras significativas. */
    fun conversion(d: Double) = resultado(BigDecimal.valueOf(d), 10)

    /**
     * La línea «1 X = Y Z»: hasta 5 decimales. Pasa a notación científica con 4 cifras si con
     * 5 decimales quedarían menos de 3 cifras significativas, o si es enorme: 1 IDR = 5,984E-5 EUR.
     */
    fun uno(d: Double): String {
        if (d == 0.0) return "0"
        val v = BigDecimal.valueOf(d)
        val a = v.abs()
        if (a < BigDecimal("0.001") || a >= GRANDE) {
            return cientifico(v.round(MathContext(4, RoundingMode.HALF_UP)).stripTrailingZeros())
        }
        val r = v.setScale(5, RoundingMode.HALF_UP).stripTrailingZeros()
        return if (r.signum() == 0) "0" else plano(r, miles = true)
    }

    /** Un número a medio escribir («−1234,5E−3») con los puntos de miles en la parte entera. */
    fun miles(texto: String): String {
        if (texto.isEmpty()) return texto
        val e = texto.indexOf('E')
        val mantisa = if (e < 0) texto else texto.substring(0, e)
        val exponente = if (e < 0) "" else texto.substring(e)
        val signo = if (mantisa.startsWith(Calculadora.MENOS)) Calculadora.MENOS.toString() else ""
        val sinSigno = mantisa.removePrefix(signo)
        val coma = sinSigno.indexOf(',')
        val entera = if (coma < 0) sinSigno else sinSigno.substring(0, coma)
        val resto = if (coma < 0) "" else sinSigno.substring(coma)
        return signo + agrupar(entera) + resto + exponente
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
