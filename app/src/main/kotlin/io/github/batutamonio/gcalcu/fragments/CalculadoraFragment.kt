package io.github.batutamonio.gcalcu.fragments

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.util.AttributeSet
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import io.github.batutamonio.gcalcu.R
import io.github.batutamonio.gcalcu.adapters.HistorialAdapter
import io.github.batutamonio.gcalcu.databinding.DialogOperacionBinding
import io.github.batutamonio.gcalcu.databinding.FragmentCalculadoraBinding
import io.github.batutamonio.gcalcu.extensions.config
import io.github.batutamonio.gcalcu.helpers.Historial
import io.github.batutamonio.gcalcu.models.ANGULO_GRA
import io.github.batutamonio.gcalcu.models.ANGULO_RAD
import io.github.batutamonio.gcalcu.models.MODO_CIENTIFICA
import io.github.batutamonio.gcalcu.models.MODO_SIMPLE
import io.github.batutamonio.gcalcu.models.Operacion
import io.github.batutamonio.gcalcu.motor.Calculadora
import io.github.batutamonio.gcalcu.motor.Editor
import io.github.batutamonio.gcalcu.motor.Evaluacion
import io.github.batutamonio.gcalcu.motor.Formato
import io.github.batutamonio.gcalcu.motor.TipoError
import org.fossify.commons.extensions.adjustAlpha
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.getContrastColor
import org.fossify.commons.extensions.setupDialogStuff
import org.fossify.commons.extensions.toast
import org.fossify.commons.extensions.updateTextColors

/**
 * Modos Simple y Científica: historial arriba, la expresión con su resultado provisional y
 * el teclado. Científica añade tres filas de funciones y la línea de estado con GRA/RAD.
 */
class CalculadoraFragment(context: Context, attributeSet: AttributeSet) : MyViewPagerFragment(context, attributeSet) {
    private val binding by lazy { FragmentCalculadoraBinding.bind(this) }
    private var modo = MODO_SIMPLE
    private val cientifica get() = modo == MODO_CIENTIFICA
    private val editor = Editor()
    private var operaciones = emptyList<Operacion>()
    private var busqueda = ""
    private var colorTexto = 0
    private var colorPrimario = 0
    private var iniciado = false

    private val adapter = HistorialAdapter { menuOperacion(it) }

    companion object {
        /** Filas de Científica: texto de la tecla y lo que escribe. */
        private val TECLAS_CIENTIFICAS = listOf(
            listOf("GRA" to "GRA", "sin" to "sin", "cos" to "cos", "tan" to "tan", "π" to "π"),
            listOf("ln" to "ln", "log" to "log", "√" to "√", "xʸ" to "^", "e" to "e"),
            listOf("x²" to "²", "n!" to "!", "1/x" to "1/x", "(" to "(", ")" to ")")
        )
        private val TECLAS = listOf(
            listOf("C", "⌫", "%", "÷"),
            listOf("7", "8", "9", "×"),
            listOf("4", "5", "6", "−"),
            listOf("1", "2", "3", "+"),
            listOf("()", "0", ",", "=")
        )
        private const val OPERADORES = "÷×−+%^"

        /** Teclas de las filas de funciones de Científica: todas van en verde. */
        private val TECLAS_FUNCION = TECLAS_CIENTIFICAS.flatten().map { it.second }.toSet()

        /** Mezcla un color con blanco: [cantidad] 0 lo deja igual y 1 lo vuelve blanco. */
        private fun aclarar(color: Int, cantidad: Float): Int {
            fun canal(c: Int) = (c + (255 - c) * cantidad).toInt().coerceIn(0, 255)
            return Color.argb(Color.alpha(color), canal(Color.red(color)), canal(Color.green(color)), canal(Color.blue(color)))
        }
    }

    /** Lo llama el adaptador antes de [iniciar]: qué modo es esta pestaña. */
    fun configurar(modo: String) {
        this.modo = modo
    }

    private fun radianes() = cientifica && context.config.radianes

    override fun iniciar() {
        if (!iniciado) {
            iniciado = true
            binding.calcHistorial.layoutManager = LinearLayoutManager(context, LinearLayoutManager.VERTICAL, true)
            binding.calcHistorial.adapter = adapter
            crearTeclado()
            colorearTeclado()
            editor.poner(context.config.expresion(modo))
            pintarExpresion()
        }
        Historial.cargar(actividad, modo) { pintarHistorial(it) }
    }

    override fun guardarEstado() {
        if (iniciado) context.config.setExpresion(modo, editor.expresion)
    }

    override fun setupColors(textColor: Int, primaryColor: Int) {
        colorTexto = textColor
        colorPrimario = primaryColor
        context.updateTextColors(binding.calcColumna)
        adapter.colores(textColor, primaryColor)
        colorearTeclado()
        pintarExpresion()
    }

    override fun buscar(texto: String) {
        busqueda = texto.trim()
        pintarHistorial(operaciones)
    }

    override fun tieneHistorial() = operaciones.isNotEmpty()

    override fun borrarHistorial() {
        Historial.borrarHistorial(actividad, modo) {
            pintarHistorial(it)
            context.toast(R.string.historial_borrado)
        }
    }

    // ---------- Teclado ----------

    private fun crearTeclado() {
        val margen = resources.getDimensionPixelSize(R.dimen.margen_tecla)
        binding.calcTeclado.removeAllViews()
        fun fila(teclas: List<Pair<String, String>>, alto: Int, pequena: Boolean) {
            val linea = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            teclas.forEach { (texto, tecla) ->
                val boton = TextView(context, null, 0, R.style.Tecla).apply {
                    tag = tecla
                    text = texto
                    gravity = Gravity.CENTER
                    if (pequena) setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
                    contentDescription = descripcion(tecla)
                    setOnClickListener { pulsar(tecla, it) }
                    if (tecla == "⌫") {
                        setOnLongClickListener {
                            pulsar("C", it)
                            true
                        }
                    }
                }
                val params = LinearLayout.LayoutParams(0, alto, 1f).apply { setMargins(margen, margen, margen, margen) }
                linea.addView(boton, params)
            }
            binding.calcTeclado.addView(linea)
        }
        // En Científica las teclas son más bajas para que quede sitio para el historial
        val altoNormal = resources.getDimensionPixelSize(if (cientifica) R.dimen.alto_tecla_compacta else R.dimen.alto_tecla)
        if (cientifica) {
            val altoFuncion = resources.getDimensionPixelSize(R.dimen.alto_tecla_funcion)
            TECLAS_CIENTIFICAS.forEach { fila(it, altoFuncion, pequena = true) }
        }
        TECLAS.forEach { teclas -> fila(teclas.map { (if (it == "()") "( )" else it) to it }, altoNormal, pequena = false) }
        pintarUnidad()
    }

    private fun descripcion(tecla: String) = when (tecla) {
        "C" -> context.getString(R.string.tecla_borrar_todo)
        "⌫" -> context.getString(R.string.tecla_borrar)
        "()" -> context.getString(R.string.tecla_parentesis)
        "=" -> context.getString(R.string.tecla_igual)
        "GRA" -> context.getString(R.string.tecla_unidad)
        "^" -> context.getString(R.string.tecla_potencia)
        "²" -> context.getString(R.string.tecla_cuadrado)
        "!" -> context.getString(R.string.tecla_factorial)
        "1/x" -> context.getString(R.string.tecla_inversa)
        "√" -> context.getString(R.string.tecla_raiz)
        else -> tecla
    }

    /** Texto de la tecla GRA/RAD y de la línea de estado. */
    private fun pintarUnidad() {
        binding.calcEstado.beVisibleIf(cientifica)
        if (!cientifica) return
        val rad = context.config.radianes
        binding.calcEstado.text = context.getString(if (rad) R.string.angulos_radianes else R.string.angulos_grados)
        binding.calcTeclado.findViewWithTag<TextView>("GRA")?.text = context.getString(if (rad) R.string.rad else R.string.gra)
    }

    private fun cambiarUnidad(radianes: Boolean) {
        context.config.radianes = radianes
        pintarUnidad()
        pintarExpresion()
    }

    private fun colorearTeclado() {
        if (colorTexto == 0) return
        for (f in 0 until binding.calcTeclado.childCount) {
            val linea = binding.calcTeclado.getChildAt(f) as LinearLayout
            for (t in 0 until linea.childCount) {
                val boton = linea.getChildAt(t) as TextView
                val tecla = boton.tag as String
                when {
                    tecla == "=" -> {
                        boton.backgroundTintList = ColorStateList.valueOf(colorPrimario)
                        boton.setTextColor(colorPrimario.getContrastColor())
                    }
                    else -> {
                        boton.backgroundTintList = ColorStateList.valueOf(colorTexto.adjustAlpha(0.08f))
                        // El verde del tema, más claro, para que se lea bien sobre el fondo oscuro
                        val destacada = tecla in OPERADORES || tecla == "C" || tecla == "⌫" || tecla in TECLAS_FUNCION
                        boton.setTextColor(if (destacada) aclarar(colorPrimario, 0.35f) else colorTexto)
                    }
                }
            }
        }
    }

    private fun pulsar(tecla: String, vista: android.view.View) {
        if (context.config.vibrar) vista.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        if (tecla == "=") {
            igual()
        } else if (tecla == "GRA") {
            cambiarUnidad(!context.config.radianes)
        } else {
            editor.pulsar(tecla)
            pintarExpresion()
        }
    }

    private fun igual() {
        val r = Calculadora.evaluar(editor.expresion, radianes())
        if (r !is Evaluacion.Valor) return // incompleta: no hace nada; el error ya se ve en rojo
        val sinMiles = Formato.paraExpresion(r.texto)
        // Un número suelto («5») no es una operación: no se guarda
        if (r.cerrada != sinMiles) {
            val angulo = if (cientifica) (if (context.config.radianes) ANGULO_RAD else ANGULO_GRA) else null
            Historial.guardar(actividad, Operacion(modo = modo, expresion = r.cerrada, resultado = r.texto, angulo = angulo)) {
                pintarHistorial(it)
                binding.calcHistorial.scrollToPosition(0)
            }
        }
        editor.ponerResultado(sinMiles)
        pintarExpresion()
    }

    // ---------- Pantalla ----------

    private fun pintarExpresion() {
        val texto = editor.expresion
        binding.calcExpresion.text = texto.ifEmpty { "0" }
        // Cuanto más larga, más pequeña; si aun así no cabe, se desplaza y se ve el final
        val sp = when {
            texto.length <= 12 -> 34f
            texto.length <= 16 -> 28f
            else -> 24f
        }
        binding.calcExpresion.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        binding.calcExpresionScroll.post { binding.calcExpresionScroll.fullScroll(android.view.View.FOCUS_RIGHT) }

        val previo = binding.calcPrevio
        previo.text = ""
        previo.setTextColor(colorTexto.adjustAlpha(0.6f))
        if (texto.isEmpty() || editor.recienCalculado) return
        when (val r = Calculadora.evaluar(texto, radianes())) {
            is Evaluacion.Valor -> if (Formato.paraExpresion(r.texto) != texto) previo.text = "= ${r.texto}"
            is Evaluacion.Error -> {
                previo.text = textoError(r.tipo)
                previo.setTextColor(context.getColor(R.color.rojo_error))
            }
            Evaluacion.Incompleta -> {}
        }
    }

    private fun textoError(tipo: TipoError) = context.getString(
        when (tipo) {
            TipoError.DIVISION_ENTRE_CERO -> R.string.error_division_cero
            TipoError.FUERA_DE_DOMINIO -> R.string.error_fuera_dominio
            TipoError.FUERA_DE_RANGO -> R.string.error_fuera_rango
        }
    )

    private fun pintarHistorial(nuevas: List<Operacion>) {
        operaciones = nuevas
        val filtro = busqueda.replace(".", "")
        val visibles = if (filtro.isEmpty()) {
            nuevas
        } else {
            nuevas.filter {
                it.expresion.replace(".", "").contains(filtro, true) || it.resultado.replace(".", "").contains(filtro, true)
            }
        }
        adapter.actualizar(visibles, busqueda)
        binding.calcVacio.beVisibleIf(visibles.isEmpty())
        binding.calcVacio.text = context.getString(if (busqueda.isEmpty()) R.string.historial_vacio else R.string.sin_resultados)
        binding.calcVacio.setTextColor(colorTexto)
    }

    // ---------- Menú de una fila ----------

    private fun menuOperacion(o: Operacion) {
        val vista = DialogOperacionBinding.inflate(actividad.layoutInflater)
        context.updateTextColors(vista.opcionesHolder)
        actividad.getAlertDialogBuilder()
            .setNegativeButton(org.fossify.commons.R.string.cancel, null)
            .apply {
                actividad.setupDialogStuff(vista.root, this, titleText = "${o.expresion} = ${o.resultado}") { dialogo ->
                    vista.opcionRecuperar.setOnClickListener {
                        dialogo.dismiss()
                        editor.poner(o.expresion)
                        // Se vuelve a la unidad con que se calculó, para que dé lo mismo
                        val rad = o.angulo == ANGULO_RAD
                        if (cientifica && o.angulo != null && rad != context.config.radianes) {
                            cambiarUnidad(rad)
                            context.toast(if (rad) R.string.cambiado_a_radianes else R.string.cambiado_a_grados)
                        }
                        pintarExpresion()
                    }
                    vista.opcionInsertar.setOnClickListener {
                        dialogo.dismiss()
                        editor.insertar(Formato.paraExpresion(o.resultado))
                        pintarExpresion()
                    }
                    vista.opcionCopiar.setOnClickListener {
                        dialogo.dismiss()
                        copiar(o.resultado)
                    }
                    vista.opcionBorrar.setOnClickListener {
                        dialogo.dismiss()
                        Historial.borrar(actividad, o) {
                            pintarHistorial(it)
                            context.toast(R.string.operacion_borrada)
                        }
                    }
                }
            }
    }

    private fun copiar(texto: String) {
        val portapapeles = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        portapapeles.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.app_name), texto))
        context.toast(context.getString(R.string.copiado, texto))
    }
}
