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
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.recyclerview.widget.LinearLayoutManager
import io.github.batutamonio.gcalcu.R
import io.github.batutamonio.gcalcu.adapters.HistorialAdapter
import io.github.batutamonio.gcalcu.databinding.CampoConversionBinding
import io.github.batutamonio.gcalcu.databinding.DialogOperacionBinding
import io.github.batutamonio.gcalcu.databinding.FragmentConversionBinding
import io.github.batutamonio.gcalcu.extensions.config
import io.github.batutamonio.gcalcu.helpers.Historial
import io.github.batutamonio.gcalcu.models.MODO_CONVERSION
import io.github.batutamonio.gcalcu.models.Operacion
import io.github.batutamonio.gcalcu.motor.Conversion
import io.github.batutamonio.gcalcu.motor.ConversionException
import io.github.batutamonio.gcalcu.motor.DatosConversion
import io.github.batutamonio.gcalcu.motor.EditorNumero
import io.github.batutamonio.gcalcu.motor.ErrorConversion
import io.github.batutamonio.gcalcu.motor.Formato
import io.github.batutamonio.gcalcu.motor.Magnitud
import io.github.batutamonio.gcalcu.motor.Unidad
import org.fossify.commons.dialogs.RadioGroupDialog
import org.fossify.commons.extensions.adjustAlpha
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.getContrastColor
import org.fossify.commons.extensions.setupDialogStuff
import org.fossify.commons.extensions.toast
import org.fossify.commons.extensions.updateTextColors
import org.fossify.commons.models.RadioItem

/**
 * Modo Conversión: magnitudes, pares frecuentes, valor de origen, resultado y teclado numérico.
 * Caudales mixtos (de masa a volumen o al revés) pide siempre la densidad; Caudal volumétrico enseña
 * las condiciones del gas (normas, T, P y Z reales) en lugar del historial.
 */
class ConversionFragment(context: Context, attributeSet: AttributeSet) : MyViewPagerFragment(context, attributeSet) {
    private val binding by lazy { FragmentConversionBinding.bind(this) }
    private var iniciado = false
    private var colorTexto = 0
    private var colorPrimario = 0

    private var magnitud: Magnitud = Conversion.MAGNITUDES[0]
    private lateinit var de: Unidad
    private lateinit var a: Unidad

    /** Campos que se escriben con el teclado. */
    private enum class Campo(val clave: String, val porDefecto: String) {
        VALOR("valor", ""), DENSIDAD("densidad", "998,21"), T("t", "20"), P("p", "1,01325"), Z("z", "1")
    }

    private val editores = Campo.values().associateWith { EditorNumero() }
    private var campo = Campo.VALOR

    private var operaciones = emptyList<Operacion>()
    private var busqueda = ""

    /** En Caudal volumétrico: true si se está viendo el historial en lugar de las condiciones. */
    private var verHistorial = false

    private val adapter = HistorialAdapter({ detalle(it) }) { menuOperacion(it) }

    companion object {
        private val TECLAS = listOf(
            listOf("7", "8", "9", "⌫"),
            listOf("4", "5", "6", "C"),
            listOf("1", "2", "3", "±"),
            listOf("0", "00", ",", "E")
        )

        private fun aclarar(color: Int, cantidad: Float): Int {
            fun canal(c: Int) = (c + (255 - c) * cantidad).toInt().coerceIn(0, 255)
            return Color.argb(Color.alpha(color), canal(Color.red(color)), canal(Color.green(color)), canal(Color.blue(color)))
        }
    }

    // ---------- Ciclo de vida ----------

    override fun iniciar() {
        if (!iniciado) {
            iniciado = true
            binding.convHistorial.layoutManager = LinearLayoutManager(context, LinearLayoutManager.VERTICAL, true)
            binding.convHistorial.adapter = adapter
            Campo.values().forEach { editores.getValue(it).poner(context.config.convCampo(it.clave, it.porDefecto)) }
            crearTeclado()
            configurarCampos()
            binding.convIntercambiar.setOnClickListener { intercambiar() }
            binding.convGuardar.setOnClickListener { guardar() }
            binding.convDeUnidad.setOnClickListener { elegirUnidad(origen = true) }
            binding.convAUnidad.setOnClickListener { elegirUnidad(origen = false) }
            // Tocar el número: si el teclado escribe en otro campo, vuelve al valor; si no, abre las unidades
            binding.convDeHolder.setOnClickListener { if (campo != Campo.VALOR) enfocar(Campo.VALOR) else elegirUnidad(origen = true) }
            binding.convAHolder.setOnClickListener { elegirUnidad(origen = false) }
            binding.convVerHistorial.setOnClickListener { mostrarHistorial(true) }
            binding.convVolverCondiciones.setOnClickListener { mostrarHistorial(false) }
            ponerMagnitud(Conversion.magnitud(context.config.convMagnitud))
        } else {
            cargarHistorial()
        }
    }

    override fun guardarEstado() {
        if (!iniciado) return
        Campo.values().forEach { context.config.setConvCampo(it.clave, editores.getValue(it).texto) }
    }

    override fun setupColors(textColor: Int, primaryColor: Int) {
        colorTexto = textColor
        colorPrimario = primaryColor
        context.updateTextColors(binding.convColumna)
        adapter.colores(textColor, primaryColor)
        if (iniciado) pintarTodo()
    }

    override fun buscar(texto: String) {
        busqueda = texto.trim()
        if (!iniciado) return
        if (busqueda.isNotEmpty() && magnitud.nombre == Conversion.CAUDAL_VOLUMETRICO) verHistorial = true
        pintarArriba()
        pintarHistorial(operaciones)
    }

    override fun tieneHistorial() = operaciones.isNotEmpty()

    override fun preguntaBorrar() = context.getString(R.string.borrar_historial_magnitud_pregunta, magnitud.nombre)

    override fun borrarHistorial() {
        Historial.borrarHistorial(actividad, MODO_CONVERSION, magnitud.nombre) {
            pintarHistorial(it)
            context.toast(R.string.historial_borrado)
        }
    }

    // ---------- Magnitud y unidades ----------

    private fun ponerMagnitud(m: Magnitud) {
        magnitud = m
        context.config.convMagnitud = m.nombre
        // Cada magnitud recuerda su último par; si no, el primer frecuente (imperial → métrico)
        val guardado = context.config.convPar(m.nombre).split("|")
        val par = if (guardado.size == 2 && m.unidad(guardado[0]) != null && m.unidad(guardado[1]) != null) {
            guardado[0] to guardado[1]
        } else {
            m.frecuentes.first()
        }
        de = m.unidad(par.first)!!
        a = valido(de, m.unidad(par.second)!!)
        verHistorial = busqueda.isNotEmpty()
        pintarMagnitudes()
        cargarHistorial()
        pintarTodo()
    }

    /** En Caudales mixtos, si el destino es del mismo tipo que el origen, salta al primero del otro. */
    private fun valido(origen: Unidad, destino: Unidad): Unidad {
        val posibles = Conversion.destinosPosibles(magnitud, origen)
        return if (destino in posibles) destino else posibles.first()
    }

    private fun ponerPar(nuevoDe: Unidad, nuevoA: Unidad) {
        de = nuevoDe
        a = valido(nuevoDe, nuevoA)
        context.config.setConvPar(magnitud.nombre, de.simbolo, a.simbolo)
        pintarTodo()
    }

    private fun intercambiar() {
        ponerPar(a, de)
    }

    private fun elegirUnidad(origen: Boolean) {
        val lista = if (origen) magnitud.ordenadas(true) else Conversion.destinosPosibles(magnitud, de)
        val actual = if (origen) de else a
        val opciones = ArrayList(lista.mapIndexed { i, u -> RadioItem(i, u.simbolo, u) })
        val titulo = if (origen) R.string.unidad_origen else R.string.unidad_destino
        RadioGroupDialog(actividad, opciones, lista.indexOf(actual), titulo) {
            val u = it as Unidad
            if (origen) ponerPar(u, a) else ponerPar(de, u)
        }
    }

    // ---------- Teclado y campos ----------

    private fun crearTeclado() {
        val alto = resources.getDimensionPixelSize(R.dimen.alto_tecla_numerica)
        val margen = resources.getDimensionPixelSize(R.dimen.margen_tecla)
        binding.convTeclado.removeAllViews()
        TECLAS.forEach { fila ->
            val linea = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            fila.forEach { tecla ->
                val boton = TextView(context, null, 0, R.style.Tecla).apply {
                    tag = tecla
                    text = if (tecla == "E") "×10ⁿ" else tecla
                    gravity = Gravity.CENTER
                    contentDescription = when (tecla) {
                        "C" -> context.getString(R.string.tecla_borrar_todo)
                        "⌫" -> context.getString(R.string.tecla_borrar)
                        "±" -> context.getString(R.string.tecla_signo)
                        "E" -> context.getString(R.string.tecla_exponente)
                        else -> tecla
                    }
                    setOnClickListener { pulsar(tecla, it) }
                }
                linea.addView(boton, LinearLayout.LayoutParams(0, alto, 1f).apply { setMargins(margen, margen, margen, margen) })
            }
            binding.convTeclado.addView(linea)
        }
    }

    private fun pulsar(tecla: String, vista: View) {
        if (context.config.vibrar) vista.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        editores.getValue(campo).pulsar(tecla)
        pintarCampos()
        pintarResultado()
    }

    private fun vistaCampo(c: Campo): CampoConversionBinding? = when (c) {
        Campo.DENSIDAD -> binding.convCampoDensidad
        Campo.T -> binding.convCampoT
        Campo.P -> binding.convCampoP
        Campo.Z -> binding.convCampoZ
        Campo.VALOR -> null
    }

    private fun configurarCampos() {
        binding.convCampoDensidad.campoEtiqueta.setText(R.string.densidad)
        binding.convCampoT.campoEtiqueta.setText(R.string.t_real)
        binding.convCampoP.campoEtiqueta.setText(R.string.p_real)
        binding.convCampoZ.campoEtiqueta.setText(R.string.compresibilidad_z)
        listOf(Campo.DENSIDAD, Campo.T, Campo.P, Campo.Z).forEach { c ->
            vistaCampo(c)!!.campoHolder.setOnClickListener { enfocar(c) }
        }
        binding.convCampoT.campoUnidad.setOnClickListener {
            context.config.convTF = !context.config.convTF
            enfocar(Campo.T)
        }
        binding.convCampoP.campoUnidad.setOnClickListener {
            context.config.convPPsi = !context.config.convPPsi
            enfocar(Campo.P)
        }
    }

    private fun enfocar(c: Campo) {
        campo = c
        pintarCampos()
        pintarResultado()
    }

    private fun valor(c: Campo) = editores.getValue(c).valor()

    private fun datos() = DatosConversion(
        densidad = valor(Campo.DENSIDAD),
        normaN = context.config.convNormaN,
        normaS = context.config.convNormaS,
        tReal = valor(Campo.T),
        tRealF = context.config.convTF,
        pReal = valor(Campo.P),
        pRealPsi = context.config.convPPsi,
        z = valor(Campo.Z)
    )

    // ---------- Pintado ----------

    private fun pintarTodo() {
        pintarMagnitudes()
        pintarFrecuentes()
        pintarArriba()
        pintarCampos()
        pintarResultado()
        pintarBotones()
    }

    /** Fondo redondeado con el color de las teclas, o relleno con el principal si está elegido. */
    private fun colorearChip(chip: TextView, elegido: Boolean) {
        chip.backgroundTintList = ColorStateList.valueOf(if (elegido) colorPrimario else colorTexto.adjustAlpha(0.08f))
        chip.setTextColor(if (elegido) colorPrimario.getContrastColor() else colorTexto)
    }

    private fun nuevoChip(texto: String, elegido: Boolean, alPulsar: () -> Unit): TextView {
        val margen = resources.getDimensionPixelSize(R.dimen.margen_tecla)
        val relleno = resources.getDimensionPixelSize(R.dimen.relleno_chip)
        return TextView(context).apply {
            text = texto
            setBackgroundResource(R.drawable.tecla_fondo)
            setPadding(relleno, relleno / 2, relleno, relleno / 2)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            gravity = Gravity.CENTER
            minHeight = resources.getDimensionPixelSize(R.dimen.alto_chip)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { setMargins(margen, margen, margen, margen) }
            colorearChip(this, elegido)
            setOnClickListener { alPulsar() }
        }
    }

    private fun pintarMagnitudes() {
        val fila = binding.convMagnitudes
        fila.removeAllViews()
        Conversion.MAGNITUDES.forEach { m ->
            fila.addView(nuevoChip(m.nombre, m == magnitud) { if (m != magnitud) ponerMagnitud(m) })
        }
    }

    private fun pintarFrecuentes() {
        val fila = binding.convFrecuentes
        fila.removeAllViews()
        fila.addView(TextView(context).apply {
            setText(R.string.frecuentes)
            setTextColor(colorTexto.adjustAlpha(0.7f))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(resources.getDimensionPixelSize(R.dimen.margen_tecla), 0, 0, 0)
        })
        magnitud.frecuentes.forEach { (x, y) ->
            val elegido = de.simbolo == x && a.simbolo == y
            fila.addView(nuevoChip("$x → $y", elegido) { ponerPar(magnitud.unidad(x)!!, magnitud.unidad(y)!!) })
        }
    }

    private fun pintarBotones() {
        // Teclado numérico: mismo fondo suave que en Simple; ×10ⁿ, ⌫, C y ± en verde claro
        for (f in 0 until binding.convTeclado.childCount) {
            val linea = binding.convTeclado.getChildAt(f) as LinearLayout
            for (t in 0 until linea.childCount) {
                val boton = linea.getChildAt(t) as TextView
                val destacada = (boton.tag as String) in setOf("E", "⌫", "C", "±")
                boton.backgroundTintList = ColorStateList.valueOf(colorTexto.adjustAlpha(0.08f))
                boton.setTextColor(if (destacada) aclarar(colorPrimario, 0.35f) else colorTexto)
            }
        }
        binding.convIntercambiar.backgroundTintList = ColorStateList.valueOf(colorPrimario)
        binding.convIntercambiar.setTextColor(colorPrimario.getContrastColor())
        binding.convGuardar.backgroundTintList = ColorStateList.valueOf(colorPrimario)
        binding.convGuardar.setTextColor(colorPrimario.getContrastColor())
        val unidad = aclarar(colorPrimario, 0.35f)
        binding.convDeUnidad.setTextColor(unidad)
        binding.convAUnidad.setTextColor(unidad)
        binding.convVerHistorial.setColorFilter(colorTexto)
        binding.convVolverCondiciones.setTextColor(unidad)
    }

    /** Historial, o en Caudal volumétrico las condiciones del gas (con un botón para ver el historial). */
    private fun pintarArriba() {
        val condiciones = magnitud.nombre == Conversion.CAUDAL_VOLUMETRICO && !verHistorial
        binding.convCondiciones.beVisibleIf(condiciones)
        binding.convHistorialHolder.beVisibleIf(!condiciones)
        binding.convVolverCondiciones.beVisibleIf(magnitud.nombre == Conversion.CAUDAL_VOLUMETRICO && verHistorial)
        if (condiciones) pintarCondiciones()
    }

    private fun mostrarHistorial(ver: Boolean) {
        verHistorial = ver
        pintarArriba()
    }

    private fun pintarCondiciones() {
        val uso = Conversion.usoCondiciones(magnitud, de, a)
        fun normas(fila: LinearLayout, etiqueta: Int, nombres: List<String>, elegida: Int, activa: Boolean, alElegir: (Int) -> Unit) {
            fila.removeAllViews()
            fila.alpha = if (activa) 1f else 0.4f
            fila.addView(TextView(context).apply {
                setText(etiqueta)
                setTextColor(colorTexto)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                minWidth = resources.getDimensionPixelSize(R.dimen.ancho_etiqueta_norma)
                setPadding(resources.getDimensionPixelSize(R.dimen.margen_tecla), 0, 0, 0)
            })
            nombres.forEachIndexed { i, n -> fila.addView(nuevoChip(n, i == elegida) { alElegir(i) }) }
        }
        normas(binding.convNormasN, R.string.nm3_a, Conversion.NORMAS_N.map { it.nombre }, context.config.convNormaN, uso.normal) {
            context.config.convNormaN = it
            pintarCondiciones()
            pintarResultado()
        }
        normas(binding.convNormasS, R.string.scf_a, Conversion.NORMAS_S.map { it.nombre }, context.config.convNormaS, uso.estandar) {
            context.config.convNormaS = it
            pintarCondiciones()
            pintarResultado()
        }
        binding.convReales.alpha = if (uso.real) 1f else 0.4f
        val normaN = Conversion.NORMAS_N[context.config.convNormaN]
        val normaS = Conversion.NORMAS_S[context.config.convNormaS]
        binding.convNota.text = when {
            uso.real -> context.getString(R.string.nota_condiciones_reales)
            uso.normal || uso.estandar -> context.getString(R.string.nota_condiciones_normas, normaN.detalle.ifEmpty { normaN.nombre }, normaS.detalle)
            else -> context.getString(R.string.nota_condiciones_ninguna)
        }
        binding.convNota.setTextColor(colorTexto)
        binding.convCondicionesTitulo.setTextColor(colorTexto)
    }

    private fun pintarCampos() {
        binding.convDeValor.text = Formato.miles(editores.getValue(Campo.VALOR).texto).ifEmpty { "0" }
        binding.convDeValor.setTextColor(if (campo == Campo.VALOR) colorTexto else colorTexto.adjustAlpha(0.6f))
        binding.convDeUnidad.text = "${de.simbolo} ▾"
        binding.convAUnidad.text = "${a.simbolo} ▾"
        val densidad = Conversion.necesitaDensidad(magnitud, de, a)
        binding.convDensidadHolder.beVisibleIf(densidad)
        // El valor vuelve a tener el foco si el campo que lo tenía ya no se ve
        val visibles = mutableSetOf(Campo.VALOR)
        if (densidad) visibles.add(Campo.DENSIDAD)
        if (magnitud.nombre == Conversion.CAUDAL_VOLUMETRICO && !verHistorial) visibles.addAll(listOf(Campo.T, Campo.P, Campo.Z))
        if (campo !in visibles) campo = Campo.VALOR
        binding.convCampoDensidad.campoUnidad.text = context.getString(R.string.kg_m3)
        binding.convCampoT.campoUnidad.text = (if (context.config.convTF) "°F" else "°C") + " ▾"
        binding.convCampoP.campoUnidad.text = (if (context.config.convPPsi) "psia" else "bar(a)") + " ▾"
        binding.convCampoZ.campoUnidad.text = ""
        listOf(Campo.DENSIDAD, Campo.T, Campo.P, Campo.Z).forEach { c ->
            val v = vistaCampo(c)!!
            val enfocado = c == campo
            v.campoValor.text = Formato.miles(editores.getValue(c).texto)
            v.campoValor.setTextColor(colorTexto)
            v.campoEtiqueta.setTextColor(colorTexto)
            v.campoUnidad.setTextColor(aclarar(colorPrimario, 0.35f))
            // El campo que recibe el teclado se marca con el color principal
            v.campoHolder.backgroundTintList = ColorStateList.valueOf(
                if (enfocado) colorPrimario.adjustAlpha(0.35f) else colorTexto.adjustAlpha(0.06f)
            )
        }
        binding.convDeHolder.alpha = 1f
    }

    private fun textoError(e: ErrorConversion) = context.getString(
        when (e) {
            ErrorConversion.SOLO_POSITIVOS -> R.string.error_solo_positivos
            ErrorConversion.CERO_ABSOLUTO -> R.string.error_cero_absoluto
            ErrorConversion.VACIO_ABSOLUTO -> R.string.error_vacio_absoluto
            ErrorConversion.FALTA_DENSIDAD -> R.string.error_falta_densidad
            ErrorConversion.FALTA_Z -> R.string.error_falta_z
            ErrorConversion.T_REAL_CERO_ABSOLUTO -> R.string.error_t_real
            ErrorConversion.FALTA_P_REAL -> R.string.error_p_real
        }
    )

    /** Convierte el valor escrito. Devuelve el resultado o null, y pinta el error si lo hay. */
    private fun pintarResultado(): Double? {
        val error = binding.convError
        error.beVisibleIf(false)
        val d = datos()
        binding.convUno.text = try {
            "1 ${de.simbolo} = ${Formato.uno(Conversion.convertir(magnitud, de, a, 1.0, d))} ${a.simbolo}"
        } catch (e: ConversionException) {
            ""
        }
        val x = valor(Campo.VALOR)
        val res = binding.convAValor
        res.setTextColor(aclarar(colorPrimario, 0.35f))
        if (x == null) {
            res.text = ""
            return null
        }
        return try {
            val v = Conversion.convertir(magnitud, de, a, x, d)
            if (v.isNaN() || v.isInfinite()) throw ConversionException(ErrorConversion.SOLO_POSITIVOS)
            res.text = Formato.conversion(v)
            // Cuanto más largo, más pequeño
            val sp = when {
                res.text.length > 14 -> 20f
                res.text.length > 11 -> 24f
                else -> 30f
            }
            res.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            v
        } catch (e: ConversionException) {
            res.text = ""
            error.text = textoError(e.tipo)
            error.beVisibleIf(true)
            null
        }
    }

    // ---------- Historial ----------

    private fun cargarHistorial() {
        Historial.cargar(actividad, MODO_CONVERSION, magnitud.nombre) { pintarHistorial(it) }
    }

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
        binding.convVacio.beVisibleIf(visibles.isEmpty())
        binding.convVacio.text = if (busqueda.isEmpty()) {
            context.getString(R.string.conversion_vacia, magnitud.nombre)
        } else {
            context.getString(R.string.sin_resultados)
        }
        binding.convVacio.setTextColor(colorTexto)
    }

    /** Densidad o condiciones que cuentan en la conversión actual, como «clave=valor;...». */
    private fun datosParaGuardar(): String? {
        val partes = mutableListOf<String>()
        if (Conversion.necesitaDensidad(magnitud, de, a)) partes.add("densidad=" + editores.getValue(Campo.DENSIDAD).texto)
        val uso = Conversion.usoCondiciones(magnitud, de, a)
        if (uso.normal) partes.add("normaN=" + context.config.convNormaN)
        if (uso.estandar) partes.add("normaS=" + context.config.convNormaS)
        if (uso.real) {
            partes.add("t=" + editores.getValue(Campo.T).texto)
            partes.add("tF=" + (if (context.config.convTF) 1 else 0))
            partes.add("p=" + editores.getValue(Campo.P).texto)
            partes.add("pPsi=" + (if (context.config.convPPsi) 1 else 0))
            partes.add("z=" + editores.getValue(Campo.Z).texto)
        }
        return if (partes.isEmpty()) null else partes.joinToString(";")
    }

    private fun leerDatos(texto: String?): Map<String, String> =
        texto?.split(";")?.mapNotNull { p -> p.split("=", limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }?.toMap() ?: emptyMap()

    /** Lo que se ve en la fila del historial: «ρ 998,21 kg/m³» o «Nm³ a 0 °C · 20 °C · 7 bar(a) · Z 1». */
    private fun detalle(o: Operacion): String? {
        val d = leerDatos(o.datos)
        if (d.isEmpty()) return null
        val partes = mutableListOf<String>()
        d["densidad"]?.let { partes.add("ρ ${Formato.miles(it)} ${context.getString(R.string.kg_m3)}") }
        d["normaN"]?.toIntOrNull()?.let { partes.add("Nm³ a " + Conversion.NORMAS_N[it.coerceIn(0, 2)].nombre) }
        d["normaS"]?.toIntOrNull()?.let { partes.add("SCF a " + Conversion.NORMAS_S[it.coerceIn(0, 2)].nombre) }
        d["t"]?.let { partes.add(Formato.miles(it) + if (d["tF"] == "1") " °F" else " °C") }
        d["p"]?.let { partes.add(Formato.miles(it) + if (d["pPsi"] == "1") " psia" else " bar(a)") }
        d["z"]?.let { partes.add("Z " + Formato.miles(it)) }
        return partes.joinToString(" · ")
    }

    private fun guardar() {
        val v = pintarResultado()
        if (v == null) {
            context.toast(if (valor(Campo.VALOR) == null) R.string.nada_que_guardar else R.string.no_se_puede_guardar)
            return
        }
        val texto = Formato.miles(editores.getValue(Campo.VALOR).texto)
        val operacion = Operacion(
            modo = MODO_CONVERSION,
            grupo = magnitud.nombre,
            expresion = "$texto ${de.simbolo}",
            resultado = "${Formato.conversion(v)} ${a.simbolo}",
            datos = datosParaGuardar()
        )
        Historial.guardar(actividad, operacion) {
            pintarHistorial(it)
            binding.convHistorial.scrollToPosition(0)
            context.toast(R.string.conversion_guardada)
        }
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
                        recuperar(o)
                    }
                    vista.opcionInsertar.setOnClickListener {
                        dialogo.dismiss()
                        editores.getValue(Campo.VALOR).poner(Formato.paraExpresion(o.resultado.substringBefore(' ')))
                        enfocar(Campo.VALOR)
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

    /** Vuelve a poner el valor, las unidades y los datos con que se hizo la conversión. */
    private fun recuperar(o: Operacion) {
        val nuevoDe = magnitud.unidad(o.expresion.substringAfter(' '))
        val nuevoA = magnitud.unidad(o.resultado.substringAfter(' '))
        if (nuevoDe == null || nuevoA == null) {
            context.toast(R.string.no_se_puede_recuperar)
            return
        }
        editores.getValue(Campo.VALOR).poner(Formato.paraExpresion(o.expresion.substringBefore(' ')))
        val d = leerDatos(o.datos)
        d["densidad"]?.let { editores.getValue(Campo.DENSIDAD).poner(it) }
        d["normaN"]?.toIntOrNull()?.let { context.config.convNormaN = it.coerceIn(0, 2) }
        d["normaS"]?.toIntOrNull()?.let { context.config.convNormaS = it.coerceIn(0, 2) }
        d["t"]?.let { editores.getValue(Campo.T).poner(it) }
        d["tF"]?.let { context.config.convTF = it == "1" }
        d["p"]?.let { editores.getValue(Campo.P).poner(it) }
        d["pPsi"]?.let { context.config.convPPsi = it == "1" }
        d["z"]?.let { editores.getValue(Campo.Z).poner(it) }
        campo = Campo.VALOR
        ponerPar(nuevoDe, nuevoA)
    }

    private fun copiar(texto: String) {
        val portapapeles = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        portapapeles.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.app_name), texto))
        context.toast(context.getString(R.string.copiado, texto))
    }
}
