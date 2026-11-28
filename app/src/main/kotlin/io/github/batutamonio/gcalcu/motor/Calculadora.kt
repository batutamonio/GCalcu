package io.github.batutamonio.gcalcu.motor

import java.math.BigDecimal
import java.math.BigInteger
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
 * Evalúa las expresiones del teclado. Sumas, restas, productos, divisiones y potencias enteras
 * van con BigDecimal, para que 0,1 + 0,2 dé 0,3. Las funciones (sin, ln, √...) y las potencias
 * con decimales van en coma flotante (unas 16 cifras), que se redondean a 15 al mostrarlas.
 *
 * Símbolos: cifras, «,» decimal, + − × ÷ ^, %, !, ², paréntesis, π, e, sin cos tan ln log √
 * y la notación «1,8E+19» de los resultados grandes. El % se aplica al número anterior:
 * 200+10% = 220 y 200×10% = 20. Lo que va pegado se multiplica: 2(3) = 6, 2π, 3sin(30).
 * −2² = −4 y 2^3^2 = 2^9.
 */
object Calculadora {
    const val MENOS = '−'
    val FUNCIONES = listOf("sin", "cos", "tan", "ln", "log", "√")

    /** Precisión de las operaciones intermedias. El resultado se muestra con 15 cifras. */
    private val MC = MathContext(40, RoundingMode.HALF_EVEN)
    private val MAXIMO = BigDecimal("1E+9999")
    private val MINIMO = BigDecimal("1E-9999")
    private val PI = BigDecimal("3.141592653589793238462643383279502884197")
    private val E = BigDecimal("2.718281828459045235360287471352662497757")
    private val CIEN = BigDecimal(100)
    private val TRESCIENTOS_SESENTA = BigDecimal(360)
    private val LN10 = Math.log(10.0)

    private class Incompleta : RuntimeException()
    private class Fallo(val tipo: TipoError) : RuntimeException()

    /** Un operando y si lleva % (para que + y − lo apliquen sobre el número anterior). */
    private class Operando(val v: BigDecimal, val porcentaje: Boolean)

    /** [radianes]: unidad de los ángulos de sin, cos y tan (solo en Científica). */
    fun evaluar(expresion: String, radianes: Boolean = false): Evaluacion {
        if (expresion.isBlank()) return Evaluacion.Incompleta
        val abiertos = parentesisAbiertos(expresion)
        val cerrada = expresion + ")".repeat(abiertos.coerceAtLeast(0))
        return try {
            val p = Parser(cerrada, radianes)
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

    private fun desdeDouble(d: Double): BigDecimal {
        if (d.isNaN()) throw Fallo(TipoError.FUERA_DE_DOMINIO)
        if (d.isInfinite()) throw Fallo(TipoError.FUERA_DE_RANGO)
        return BigDecimal.valueOf(d)
    }

    private fun esEntero(v: BigDecimal) = v.signum() == 0 || v.stripTrailingZeros().scale() <= 0

    /** Separa un positivo en mantisa (double) y exponente decimal, para no desbordar el double. */
    private fun partir(x: BigDecimal): Pair<Double, Int> {
        val exponente = x.precision() - x.scale() - 1
        return x.movePointLeft(exponente).toDouble() to exponente
    }

    // ---------- Funciones ----------

    private fun raiz(x: BigDecimal): BigDecimal {
        if (x.signum() < 0) throw Fallo(TipoError.FUERA_DE_DOMINIO)
        if (x.signum() == 0) return BigDecimal.ZERO
        var (m, ex) = partir(x)
        if (ex % 2 != 0) {
            m *= 10
            ex -= 1
        }
        var y = BigDecimal.valueOf(Math.sqrt(m)).scaleByPowerOfTen(ex / 2)
        // Newton con 40 cifras: √2 × √2 da 2 justo
        val dos = BigDecimal(2)
        repeat(3) { y = y.add(x.divide(y, MC), MC).divide(dos, MC) }
        return y
    }

    private fun logaritmo(x: BigDecimal, decimal: Boolean): BigDecimal {
        if (x.signum() <= 0) throw Fallo(TipoError.FUERA_DE_DOMINIO)
        val (m, ex) = partir(x)
        val r = if (decimal) Math.log10(m) + ex else Math.log(m) + ex * LN10
        return desdeDouble(r)
    }

    /** Seno exacto en grados para los múltiplos de 30 con valor racional; null si no lo es. */
    private fun senoExacto(grados: Int): BigDecimal? = when (grados) {
        0, 180 -> BigDecimal.ZERO
        30, 150 -> BigDecimal("0.5")
        90 -> BigDecimal.ONE
        210, 330 -> BigDecimal("-0.5")
        270 -> BigDecimal.ONE.negate()
        else -> null
    }

    private fun trigonometrica(f: String, x: BigDecimal, radianes: Boolean): BigDecimal {
        val r: Double
        if (radianes) {
            r = x.toDouble()
            if (r.isInfinite()) throw Fallo(TipoError.FUERA_DE_RANGO)
        } else {
            // En grados: se reduce a 0–360 sin perder precisión y los ángulos notables dan exacto
            var g = x.remainder(TRESCIENTOS_SESENTA)
            if (g.signum() < 0) g = g.add(TRESCIENTOS_SESENTA)
            if (esEntero(g)) {
                val k = g.toInt()
                val sen = senoExacto(k)
                val cos = senoExacto((k + 90) % 360)
                when (f) {
                    "sin" -> if (sen != null) return sen
                    "cos" -> if (cos != null) return cos
                    else -> {
                        if (k == 90 || k == 270) throw Fallo(TipoError.FUERA_DE_DOMINIO)
                        if (k == 0 || k == 180) return BigDecimal.ZERO
                        if (k == 45 || k == 225) return BigDecimal.ONE
                        if (k == 135 || k == 315) return BigDecimal.ONE.negate()
                    }
                }
            }
            r = Math.toRadians(g.toDouble())
        }
        // Lo que queda por debajo del error de redondeo es un cero: sin(π) = 0, cos(π/2) = 0
        fun limpiar(v: Double) = if (Math.abs(r) > 1e-6 && Math.abs(v) < 1e-15 * Math.max(1.0, Math.abs(r))) 0.0 else v
        val s = limpiar(Math.sin(r))
        val c = limpiar(Math.cos(r))
        return when (f) {
            "sin" -> desdeDouble(s)
            "cos" -> desdeDouble(c)
            else -> {
                if (c == 0.0) throw Fallo(TipoError.FUERA_DE_DOMINIO)
                desdeDouble(s / c)
            }
        }
    }

    private fun potencia(base: BigDecimal, exponente: BigDecimal): BigDecimal {
        if (esEntero(exponente) && exponente.abs() <= BigDecimal(9999)) {
            val n = exponente.toInt()
            if (base.signum() == 0) {
                if (n < 0) throw Fallo(TipoError.DIVISION_ENTRE_CERO)
                return if (n == 0) BigDecimal.ONE else BigDecimal.ZERO
            }
            return comprobar(base.pow(n, MC))
        }
        if (base.signum() < 0) throw Fallo(TipoError.FUERA_DE_DOMINIO)
        if (base.signum() == 0) {
            if (exponente.signum() < 0) throw Fallo(TipoError.DIVISION_ENTRE_CERO)
            return BigDecimal.ZERO
        }
        // b^x = 10^(x·log10 b), sin desbordar el double con bases enormes
        val (m, ex) = partir(base)
        val log = (Math.log10(m) + ex) * exponente.toDouble()
        if (log.isInfinite() || log > 9999.5) throw Fallo(TipoError.FUERA_DE_RANGO)
        if (log < -9999.5) return BigDecimal.ZERO
        val entero = Math.floor(log)
        return desdeDouble(Math.pow(10.0, log - entero)).scaleByPowerOfTen(entero.toInt())
    }

    private fun factorial(x: BigDecimal): BigDecimal {
        if (x.signum() < 0 || !esEntero(x)) throw Fallo(TipoError.FUERA_DE_DOMINIO)
        if (x > BigDecimal(170)) throw Fallo(TipoError.FUERA_DE_RANGO)
        var f = BigInteger.ONE
        for (k in 2..x.toInt()) f = f.multiply(BigInteger.valueOf(k.toLong()))
        return BigDecimal(f)
    }

    // ---------- Análisis de la expresión ----------

    private class Parser(val s: String, val radianes: Boolean) {
        var i = 0

        fun fin() = i >= s.length
        fun ve(): Char? = if (i < s.length) s[i] else null

        /** Lo que viene detrás de un operando y lo multiplica sin signo: 2(3), 2π, 3sin(30). */
        private fun empiezaOperando(c: Char?) =
            c != null && (c == '(' || c.isDigit() || c == 'π' || c == 'e' || c == '√' || c == 's' || c == 'c' || c == 't' || c == 'l')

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
                val implicita = empiezaOperando(o)
                if (o != '×' && o != '÷' && !implicita) break
                if (!implicita) i++
                val q = unario()
                val v = if (o == '÷') {
                    if (q.v.signum() == 0) throw Fallo(TipoError.DIVISION_ENTRE_CERO)
                    p.v.divide(q.v, MC)
                } else {
                    p.v.multiply(q.v, MC)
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
            return elevado()
        }

        /** Potencia, de derecha a izquierda: 2^3^2 = 2^9. El exponente admite signo: 2^−1. */
        fun elevado(): Operando {
            val base = postfijo()
            if (ve() != '^') return base
            i++
            val exponente = unario()
            return Operando(potencia(base.v, exponente.v), false)
        }

        fun postfijo(): Operando {
            var v = primario()
            var pct = false
            while (true) {
                when (ve()) {
                    '%' -> {
                        v = v.divide(CIEN)
                        pct = true
                    }
                    '!' -> {
                        v = factorial(v)
                        pct = false
                    }
                    '²' -> {
                        v = comprobar(v.multiply(v, MC))
                        pct = false
                    }
                    else -> return Operando(v, pct)
                }
                i++
            }
        }

        fun primario(): BigDecimal {
            val c = ve() ?: throw Incompleta()
            when (c) {
                '(' -> {
                    i++
                    val v = suma()
                    if (ve() != ')') throw Incompleta()
                    i++
                    return v
                }
                'π' -> {
                    i++
                    return PI
                }
                'e' -> {
                    i++
                    return E
                }
            }
            val funcion = FUNCIONES.firstOrNull { s.startsWith(it, i) }
            if (funcion != null) {
                i += funcion.length
                if (ve() != '(') throw Incompleta()
                i++
                val x = suma()
                if (ve() != ')') throw Incompleta()
                i++
                return comprobar(
                    when (funcion) {
                        "√" -> raiz(x)
                        "ln" -> logaritmo(x, decimal = false)
                        "log" -> logaritmo(x, decimal = true)
                        else -> trigonometrica(funcion, x, radianes)
                    }
                )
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
