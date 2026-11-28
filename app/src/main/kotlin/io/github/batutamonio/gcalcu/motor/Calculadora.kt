package io.github.batutamonio.gcalcu.motor

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Errores que se enseñan en rojo debajo de la expresión. */
enum class TipoError { DIVISION_ENTRE_CERO, FUERA_DE_DOMINIO, FUERA_DE_RANGO }

/** Resultado de evaluar una expresión. */
sealed class Evaluacion {
    /**
     * Expresión válida. [texto] es el resultado para mostrar (con puntos de miles) y
     * [cerrada] la expresión con los paréntesis que faltaban ya cerrados.
     */
    data class Valor(val valor: BigDecimal, val texto: String, val cerrada: String) : Evaluacion()

    /** Expresión a medio escribir: no se muestra nada y «=» no hace nada. */
    object Incompleta : Evaluacion()

    data class Error(val tipo: TipoError) : Evaluacion()
}

/**
 * Evalúa las expresiones del teclado con BigDecimal, para que 0,1 + 0,2 dé 0,3.
 *
 * Símbolos: cifras, «,» decimal, + − × ÷, %, paréntesis y la notación «1,8E+19» que
 * sale en los resultados grandes. El % se aplica al número anterior: 200+10% = 220 y
 * 200×10% = 20. Un número pegado a un paréntesis se multiplica: 2(3) = 6.
 */
object Calculadora {
    const val MENOS = '−'

    /** Precisión de las operaciones intermedias. El resultado se muestra con 15 cifras. */
    private val MC = MathContext(40, RoundingMode.HALF_EVEN)
    private val MAXIMO = BigDecimal("1E+9999")
    private val MINIMO = BigDecimal("1E-9999")

    private class Incompleta : RuntimeException()
    private class Fallo(val tipo: TipoError) : RuntimeException()

    /** Un operando y si lleva % (para que + y − lo apliquen sobre el número anterior). */
    private class Operando(val v: BigDecimal, val porcentaje: Boolean)

    fun evaluar(expresion: String): Evaluacion {
        if (expresion.isBlank()) return Evaluacion.Incompleta
        val abiertos = parentesisAbiertos(expresion)
        val cerrada = expresion + ")".repeat(abiertos.coerceAtLeast(0))
        return try {
            val p = Parser(cerrada)
            val v = p.suma()
            if (!p.fin()) throw Incompleta()
            val limpio = comprobar(v)
            Evaluacion.Valor(limpio, Formato.resultado(limpio), cerrada)
        } catch (e: Incompleta) {
            Evaluacion.Incompleta
        } catch (e: Fallo) {
            Evaluacion.Error(e.tipo)
        } catch (e: ArithmeticException) {
            Evaluacion.Error(TipoError.FUERA_DE_RANGO)
        } catch (e: NumberFormatException) {
            Evaluacion.Incompleta
        }
    }

    fun parentesisAbiertos(s: String) = s.count { it == '(' } - s.count { it == ')' }

    private fun comprobar(v: BigDecimal): BigDecimal {
        val a = v.abs()
        if (a > MAXIMO) throw Fallo(TipoError.FUERA_DE_RANGO)
        if (v.signum() != 0 && a < MINIMO) return BigDecimal.ZERO
        return v
    }

    private class Parser(val s: String) {
        var i = 0

        fun fin() = i >= s.length
        fun ve(): Char? = if (i < s.length) s[i] else null

        fun suma(): BigDecimal {
            var v = producto().v
            while (true) {
                val o = ve()
                if (o != '+' && o != MENOS && o != '-') break
                i++
                val q = producto()
                val w = if (q.porcentaje) v.multiply(q.v, MC) else q.v
                v = if (o == '+') v.add(w, MC) else v.subtract(w, MC)
                v = comprobar(v)
            }
            return v
        }

        fun producto(): Operando {
            var p = unario()
            while (true) {
                val o = ve()
                val implicita = o == '(' || (o != null && o.isDigit())
                if (o != '×' && o != '÷' && !implicita) break
                if (!implicita) i++
                val q = unario()
                val v = when {
                    o == '÷' -> {
                        if (q.v.signum() == 0) throw Fallo(TipoError.DIVISION_ENTRE_CERO)
                        p.v.divide(q.v, MC)
                    }
                    else -> p.v.multiply(q.v, MC)
                }
                p = Operando(comprobar(v), false)
            }
            return p
        }

        fun unario(): Operando {
            val c = ve()
            if (c == MENOS || c == '-') {
                i++
                val o = unario()
                return Operando(o.v.negate(), o.porcentaje)
            }
            if (c == '+') {
                i++
                return unario()
            }
            return postfijo()
        }

        fun postfijo(): Operando {
            var v = primario()
            var pct = false
            while (ve() == '%') {
                i++
                v = v.movePointLeft(2)
                pct = true
            }
            return Operando(v, pct)
        }

        fun primario(): BigDecimal {
            val c = ve() ?: throw Incompleta()
            if (c == '(') {
                i++
                val v = suma()
                if (ve() != ')') throw Incompleta()
                i++
                return v
            }
            return numero()
        }

        fun numero(): BigDecimal {
            val inicio = i
            val sb = StringBuilder()
            while (ve()?.isDigit() == true) sb.append(s[i++])
            if (ve() == ',') {
                i++
                sb.append('.')
                while (ve()?.isDigit() == true) sb.append(s[i++])
            }
            if (i == inicio || sb.toString() == ".") throw Incompleta()
            if (ve() == 'E') {
                i++
                sb.append('E')
                val signo = ve()
                if (signo == '+' || signo == '-' || signo == MENOS) {
                    sb.append(if (signo == '+') '+' else '-')
                    i++
                }
                val antes = i
                while (ve()?.isDigit() == true) sb.append(s[i++])
                if (i == antes) throw Incompleta()
                if (i - antes > 5) throw Fallo(TipoError.FUERA_DE_RANGO)
            }
            var texto = sb.toString()
            if (texto.startsWith(".")) texto = "0$texto"
            if (texto.contains(".E") || texto.endsWith(".")) texto = texto.replace(".E", "E").removeSuffix(".")
            return comprobar(BigDecimal(texto))
        }
    }
}
