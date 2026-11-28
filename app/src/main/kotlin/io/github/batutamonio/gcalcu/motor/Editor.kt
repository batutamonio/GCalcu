package io.github.batutamonio.gcalcu.motor

import io.github.batutamonio.gcalcu.motor.Calculadora.MENOS

/**
 * La expresión que se va escribiendo con el teclado. Solo deja escribir lo que tiene sentido:
 * un operador sustituye al anterior, no deja dos comas en un número, etc.
 */
class Editor {
    var expresion = ""
        private set

    /** Justo después de «=»: una cifra, una coma o un paréntesis empiezan una operación nueva y un operador sigue con el resultado. */
    var recienCalculado = false
        private set

    companion object {
        const val MAX_CIFRAS = 100
        private const val BINARIOS = "+×÷^"
        private val OPERADORES = setOf('+', MENOS, '×', '÷', '^')
        private val TOKEN_FINAL = Regex("(sin\\(|cos\\(|tan\\(|ln\\(|log\\(|√\\(|.)$")

        /** Caracteres con los que termina un operando: un número, un paréntesis cerrado, π, e... */
        private fun terminaOperando(c: Char?) =
            c != null && (c.isDigit() || c == ')' || c == '%' || c == ',' || c == 'π' || c == 'e' || c == '!' || c == '²')
    }

    /** Pulsa una tecla. Devuelve false si se ha ignorado (para no vibrar, por ejemplo). */
    fun pulsar(tecla: String): Boolean {
        val antes = expresion
        val nuevo = recienCalculado
        recienCalculado = false
        when (tecla) {
            "C" -> expresion = ""
            "⌫" -> expresion = expresion.replace(TOKEN_FINAL, "")
            "()" -> parentesis(nuevo)
            "(" -> abrir(nuevo)
            ")" -> cerrar()
            "%" -> porcentaje()
            "," -> coma(nuevo)
            "+", "×", "÷", "^", MENOS.toString() -> operador(tecla[0])
            "sin", "cos", "tan", "ln", "log", "√" -> funcion(tecla, nuevo)
            "π", "e" -> constante(tecla, nuevo)
            "²", "!" -> sufijo(tecla[0])
            "1/x" -> inverso(nuevo)
            else -> if (tecla.length == 1 && tecla[0].isDigit()) cifra(tecla[0], nuevo) else return false
        }
        return expresion != antes || tecla == "C"
    }

    /** Pone el resultado de «=» en lugar de la expresión. */
    fun ponerResultado(textoSinMiles: String) {
        expresion = textoSinMiles
        recienCalculado = true
    }

    /** «Recuperar operación» del historial. */
    fun poner(texto: String) {
        expresion = texto
        recienCalculado = false
    }

    /** «Insertar resultado» del historial: si hay un número delante, multiplica. */
    fun insertar(textoSinMiles: String) {
        if (recienCalculado) expresion = ""
        recienCalculado = false
        if (terminaOperando(expresion.lastOrNull())) expresion += "×"
        expresion += textoSinMiles
    }

    private fun ultimo() = expresion.lastOrNull()

    /** Número que se está escribiendo (lo que va detrás del último operador o paréntesis). */
    private fun numeroActual(): String {
        val corte = expresion.indexOfLast { !(it.isDigit() || it == ',' || it == 'E') }
        return expresion.substring(corte + 1)
    }

    private fun cifras() = expresion.count { it.isDigit() }

    private fun cifra(c: Char, nuevo: Boolean) {
        if (nuevo) expresion = ""
        if (cifras() >= MAX_CIFRAS) return
        // «07» se queda en «7»
        if (numeroActual() == "0") expresion = expresion.dropLast(1)
        expresion += c
    }

    private fun coma(nuevo: Boolean) {
        if (nuevo) expresion = ""
        val actual = numeroActual()
        if (actual.contains(',') || actual.contains('E')) return
        if (ultimo()?.isDigit() != true) {
            if (terminaOperando(ultimo())) expresion += "×"
            expresion += "0"
        }
        expresion += ","
    }

    private fun operador(o: Char) {
        val u = ultimo()
        if (o == MENOS) {
            // El menos también sirve de signo: 5×−2. Sustituye a un + o a otro −.
            if (u == '+' || u == MENOS) expresion = expresion.dropLast(1)
            if (expresion.endsWith("E")) return
            expresion += o
            return
        }
        if (u == null || u == '(' || u == 'E') return
        if (u in OPERADORES) {
            // Sustituye al operador anterior, y también al signo de un «×−»
            expresion = expresion.dropLast(1)
            if (expresion.lastOrNull()?.let { it in BINARIOS } == true) expresion = expresion.dropLast(1)
            if (expresion.isEmpty() || expresion.last() == '(') return
        }
        if (u == ',') expresion = expresion.dropLast(1)
        expresion += o
    }

    private fun porcentaje() {
        val u = ultimo()
        if (!terminaOperando(u) || u == '%') return
        if (u == ',') expresion = expresion.dropLast(1)
        expresion += "%"
    }

    private fun parentesis(nuevo: Boolean) {
        // Tras «=» el paréntesis empieza una operación nueva, como una cifra
        if (nuevo) expresion = ""
        val u = ultimo()
        val abiertos = Calculadora.parentesisAbiertos(expresion)
        expresion += if (abiertos > 0 && terminaOperando(u) && u != ',') ")" else "("
    }

    /** sin, cos, tan, ln, log y √ abren su paréntesis. Tras «=» se aplican al resultado. */
    private fun funcion(f: String, nuevo: Boolean) {
        expresion = if (nuevo) "$f($expresion" else "$expresion$f("
    }

    private fun constante(c: String, nuevo: Boolean) {
        if (nuevo) expresion = ""
        expresion += c
    }

    /** x² y n! van detrás de un número, un paréntesis o una constante. */
    private fun sufijo(c: Char) {
        val u = ultimo()
        if (!terminaOperando(u)) return
        if (u == ',') expresion = expresion.dropLast(1)
        expresion += c
    }

    /** 1/x: escribe «1÷(». Tras «=» se aplica al resultado. */
    private fun inverso(nuevo: Boolean) {
        expresion = when {
            nuevo -> "1÷($expresion"
            terminaOperando(ultimo()) -> "$expresion×1÷("
            else -> "${expresion}1÷("
        }
    }

    private fun abrir(nuevo: Boolean) {
        if (nuevo) expresion = ""
        expresion += "("
    }

    /** Solo cierra si hay un paréntesis abierto y algo dentro. */
    private fun cerrar() {
        val u = ultimo()
        if (Calculadora.parentesisAbiertos(expresion) <= 0 || !terminaOperando(u)) return
        if (u == ',') expresion = expresion.dropLast(1)
        expresion += ")"
    }
}
