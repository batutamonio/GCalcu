package io.github.batutamonio.gcalcu.fragments

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import io.github.batutamonio.gcalcu.activities.MezclaActivity
import io.github.batutamonio.gcalcu.adapters.HistorialAdapter
import io.github.batutamonio.gcalcu.databinding.CampoConversionBinding
import io.github.batutamonio.gcalcu.dialogs.ElegirGasDialog
import io.github.batutamonio.gcalcu.dialogs.ElegirMonedaDialog
import io.github.batutamonio.gcalcu.databinding.DialogOperacionBinding
import io.github.batutamonio.gcalcu.databinding.FragmentConversionBinding
import io.github.batutamonio.gcalcu.extensions.config
import io.github.batutamonio.gcalcu.helpers.DESTINO_DENSIDAD
import io.github.batutamonio.gcalcu.helpers.DESTINO_Z
import io.github.batutamonio.gcalcu.helpers.EXTRA_CORRIENTE
import io.github.batutamonio.gcalcu.helpers.EXTRA_DESTINO
import io.github.batutamonio.gcalcu.helpers.EXTRA_MEZCLA
import io.github.batutamonio.gcalcu.helpers.Historial
import io.github.batutamonio.gcalcu.helpers.RepoDivisas
import io.github.batutamonio.gcalcu.models.MODO_CONVERSION
import io.github.batutamonio.gcalcu.models.Operacion
import io.github.batutamonio.gcalcu.motor.Calculadora
import io.github.batutamonio.gcalcu.motor.Conversion
import io.github.batutamonio.gcalcu.motor.ConversionException
import io.github.batutamonio.gcalcu.motor.DatosConversion
import io.github.batutamonio.gcalcu.motor.Divisas
import io.github.batutamonio.gcalcu.motor.EditorNumero
import io.github.batutamonio.gcalcu.motor.ErrorConversion
import io.github.batutamonio.gcalcu.motor.Formato
import io.github.batutamonio.gcalcu.motor.Gases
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
import java.math.BigDecimal
import java.time.LocalDate
import java.util.Locale

/**
 * Modo Conversión: magnitudes, pares frecuentes, valor de origen, resultado y teclado numérico.
 * Caudales mixtos (de masa a volumen o al revés) pide siempre la densidad; Caudal volumétrico enseña
 * las condiciones del gas (normas, T, P y Z reales) en lugar del historial. Divisas, la primera,
 * enseña arriba el gráfico de evolución del par y convierte con los tipos de cambio descargados.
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
        VALOR("valor", ""), DENSIDAD("densidad", "998,21"), T("t", "20"), P("p", "1,01325"), Z("z", "1"),
        /** T y P del fluido de Caudales mixtos (agua según T, o gas). */
        TM("tm", "15"), PM("pm", "1,01325")
    }

    private val editores = Campo.values().associateWith { EditorNumero() }
    private var campo = Campo.VALOR

    private var operaciones = emptyList<Operacion>()
    private var busqueda = ""

    /** En Caudal volumétrico: true si se está viendo el historial en lugar de las condiciones. */
    private var verHistorial = false

    private val adapter = HistorialAdapter({ detalle(it) }) { menuOperacion(it) }

    // ---------- Estado de Divisas ----------

    /** true si la «magnitud» elegida es Divisas (entonces [magnitud] no se usa). */
    private var enDivisas = false
    private var deM = "EUR"
    private var aM = "USD"
    private var tipos = Divisas.Tipos(emptyMap(), "", emptyMap(), "")
    private var periodo = Divisas.Periodo.A1

    /** Gráfico ya cargado (no se guarda: se pierde al cerrar la app) y el que se está pidiendo. */
    private var serieClave: String? = null
    private var serie: List<Pair<LocalDate, Double>>? = null
    private var seriePedida: String? = null

    /** Grupo del historial: el nombre de la magnitud, o «Divisas». */
    private val grupo get() = if (enDivisas) Divisas.NOMBRE else magnitud.nombre

    companion object {
        private val CAMPOS_EXTRA = listOf(Campo.DENSIDAD, Campo.T, Campo.P, Campo.Z, Campo.TM, Campo.PM)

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
            binding.convDivVerHistorial.setOnClickListener { mostrarHistorial(true) }
            binding.convDivActualizar.setOnClickListener { actualizarTipos(manual = true) }
            binding.convDivReintentar.setOnClickListener {
                if (tipos.vacio) actualizarTipos(manual = true) else cargarSerie(forzar = true)
            }
            tipos = RepoDivisas.cargar(context.config)
            periodo = Divisas.Periodo.de(context.config.divPeriodo)
            aplicarPendiente()
            recalcularGases()
            if (context.config.convMagnitud == Divisas.NOMBRE) {
                ponerDivisas()
            } else {
                ponerMagnitud(Conversion.magnitud(context.config.convMagnitud))
            }
        } else {
            cargarHistorial()
            if (enDivisas && RepoDivisas.caducados(context.config)) actualizarTipos(manual = false)
            // Al volver (por ejemplo, del editor de mezclas)
            aplicarPendiente()
            recalcularGases()
            if (!enDivisas) pintarTodo()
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
        if (busqueda.isNotEmpty() && (enDivisas || magnitud.nombre == Conversion.CAUDAL_VOLUMETRICO)) verHistorial = true
        pintarArriba()
        pintarHistorial(operaciones)
    }

    override fun tieneHistorial() = operaciones.isNotEmpty()

    override fun preguntaBorrar() = context.getString(R.string.borrar_historial_magnitud_pregunta, grupo)

    override fun borrarHistorial() {
        Historial.borrarHistorial(actividad, MODO_CONVERSION, grupo) {
            pintarHistorial(it)
            context.toast(R.string.historial_borrado)
        }
    }

    // ---------- Magnitud y unidades ----------

    private fun ponerMagnitud(m: Magnitud) {
        enDivisas = false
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
        if (enDivisas) ponerMonedas(aM, deM) else ponerPar(a, de)
    }

    private fun elegirUnidad(origen: Boolean) {
        if (enDivisas) {
            elegirMoneda(origen)
            return
        }
        val lista = if (origen) magnitud.ordenadas(true) else Conversion.destinosPosibles(magnitud, de)
        val actual = if (origen) de else a
        val opciones = ArrayList(lista.mapIndexed { i, u -> RadioItem(i, u.simbolo, u) })
        val titulo = if (origen) R.string.unidad_origen else R.string.unidad_destino
        RadioGroupDialog(actividad, opciones, lista.indexOf(actual), titulo) {
            val u = it as Unidad
            if (origen) ponerPar(u, a) else ponerPar(de, u)
        }
    }

    // ---------- Divisas ----------

    private fun ponerDivisas() {
        enDivisas = true
        context.config.convMagnitud = Divisas.NOMBRE
        val guardado = context.config.convPar(Divisas.NOMBRE).split("|")
        if (guardado.size == 2 && guardado[0] in Divisas.NOMBRES && guardado[1] in Divisas.NOMBRES && guardado[0] != guardado[1]) {
            deM = guardado[0]
            aM = guardado[1]
        } else {
            deM = "EUR"
            aM = "USD"
        }
        verHistorial = busqueda.isNotEmpty()
        validarMonedas()
        pintarMagnitudes()
        cargarHistorial()
        pintarTodo()
        if (tipos.vacio || RepoDivisas.caducados(context.config)) actualizarTipos(manual = false) else cargarSerie()
    }

    /** Si una moneda guardada ya no viene en los tipos, pasa al euro (y la otra, al dólar si chocan). */
    private fun validarMonedas() {
        if (tipos.vacio) return
        if (!tipos.disponible(deM)) {
            context.toast(context.getString(R.string.moneda_no_disponible, deM))
            deM = Divisas.EURO
        }
        if (!tipos.disponible(aM)) {
            context.toast(context.getString(R.string.moneda_no_disponible, aM))
            aM = Divisas.EURO
        }
        if (deM == aM) aM = if (deM == Divisas.EURO) "USD" else Divisas.EURO
        context.config.setConvPar(Divisas.NOMBRE, deM, aM)
    }

    /** Elegir en un lado la moneda del otro las intercambia. */
    private fun ponerMonedas(nuevaDe: String, nuevaA: String) {
        if (nuevaDe == nuevaA) {
            val antes = deM
            deM = aM
            aM = antes
        } else {
            deM = nuevaDe
            aM = nuevaA
        }
        context.config.setConvPar(Divisas.NOMBRE, deM, aM)
        pintarTodo()
        cargarSerie()
    }

    private fun elegirMoneda(origen: Boolean) {
        if (tipos.vacio) {
            context.toast(R.string.faltan_tipos)
            return
        }
        val titulo = if (origen) R.string.moneda_origen else R.string.moneda_destino
        ElegirMonedaDialog(actividad, tipos, if (origen) deM else aM, titulo, colorTexto, colorPrimario) {
            if (origen) ponerMonedas(it, aM) else ponerMonedas(deM, it)
        }
    }

    private fun actualizarTipos(manual: Boolean) {
        if (RepoDivisas.actualizando) return
        RepoDivisas.actualizar(context.config) { nuevos, todoBien ->
            tipos = nuevos
            if (enDivisas) {
                validarMonedas()
                pintarTodo()
                cargarSerie()
            }
            if (manual) {
                context.toast(
                    when {
                        todoBien -> R.string.tipos_actualizados
                        !context.config.divFalloBce || !context.config.divFalloOtras -> R.string.tipos_actualizados_parcial
                        else -> R.string.tipos_no_actualizados
                    }
                )
            }
        }
        pintarEstado()
        if (enDivisas && tipos.vacio) aviso(R.string.cargando, reintentar = false)
    }

    /** «Tipo oficial del BCE del 27/11/2026», con «sin actualizar» en naranja si falló la descarga. */
    private fun pintarEstado() {
        val estado = binding.convDivEstado
        if (RepoDivisas.actualizando) {
            estado.setText(R.string.actualizando_tipos)
            estado.setTextColor(colorTexto.adjustAlpha(0.7f))
            return
        }
        if (tipos.vacio) {
            estado.text = ""
            return
        }
        val oficial = tipos.parOficial(deM, aM)
        val fecha = Divisas.fechaCorta(tipos.fechaPar(deM, aM))
        val fallo = if (oficial) context.config.divFalloBce else context.config.divFalloOtras || context.config.divFalloBce
        val texto = context.getString(if (oficial) R.string.estado_oficial else R.string.estado_no_oficial, fecha)
        estado.text = if (fallo) "$texto · ${context.getString(R.string.sin_actualizar)}" else texto
        estado.setTextColor(if (fallo) resources.getColor(R.color.naranja_aviso, null) else colorTexto.adjustAlpha(0.7f))
    }

    private fun pintarPeriodos() {
        val fila = binding.convDivPeriodos
        fila.removeAllViews()
        Divisas.Periodo.values().forEach { p ->
            fila.addView(nuevoChip(p.etiqueta, p == periodo) {
                if (p != periodo) {
                    periodo = p
                    context.config.divPeriodo = p.etiqueta
                    pintarPeriodos()
                    cargarSerie()
                }
            })
        }
    }

    private fun aviso(mensaje: Int?, reintentar: Boolean) {
        binding.convDivAviso.beVisibleIf(mensaje != null)
        if (mensaje != null) binding.convDivMensaje.setText(mensaje)
        binding.convDivMensaje.setTextColor(colorTexto)
        binding.convDivReintentar.beVisibleIf(reintentar)
    }

    /** Pide (o reutiliza) la serie del par y el periodo, y la dibuja. */
    private fun cargarSerie(forzar: Boolean = false) {
        if (!enDivisas) return
        if (tipos.vacio) {
            serie = null
            binding.convDivGrafico.ponerDatos(emptyList())
            binding.convDivVariacion.text = ""
            aviso(R.string.sin_tipos, reintentar = !RepoDivisas.actualizando)
            return
        }
        val clave = "$deM|$aM|${periodo.etiqueta}|${tipos.fechaPar(deM, aM)}"
        if (!forzar && clave == serieClave && serie != null) {
            pintarSerie()
            return
        }
        if (!forzar && clave == seriePedida) return
        serieClave = clave
        serie = null
        seriePedida = clave
        binding.convDivGrafico.ponerDatos(emptyList())
        binding.convDivVariacion.text = ""
        aviso(R.string.cargando, reintentar = false)
        RepoDivisas.serie(tipos, deM, aM, periodo) { res ->
            if (serieClave != clave) return@serie
            seriePedida = null
            if (res == null) {
                aviso(R.string.error_grafico, reintentar = true)
            } else {
                serie = res
                pintarSerie()
            }
        }
    }

    private fun pintarSerie() {
        val datos = serie ?: return
        aviso(null, reintentar = false)
        binding.convDivGrafico.colores(aclarar(colorPrimario, 0.35f), colorTexto, resources.getColor(R.color.verde_sube, null))
        binding.convDivGrafico.ponerDatos(datos)
        val v = Divisas.variacion(datos)
        val variacion = binding.convDivVariacion
        if (v == null) {
            variacion.text = ""
            return
        }
        val numero = String.format(Locale("es", "ES"), "%+.2f %%", v).replace('-', Calculadora.MENOS)
        variacion.text = context.getString(R.string.variacion_periodo, numero, textoPeriodo(periodo))
        variacion.setTextColor(
            when {
                v > 0.004 -> resources.getColor(R.color.verde_sube, null)
                v < -0.004 -> resources.getColor(R.color.rojo_error, null)
                else -> colorTexto
            }
        )
    }

    private fun textoPeriodo(p: Divisas.Periodo) = when (p) {
        Divisas.Periodo.A2 -> "2 años"
        Divisas.Periodo.A1 -> "1 año"
        Divisas.Periodo.M6 -> "6 meses"
        Divisas.Periodo.M3 -> "3 meses"
        Divisas.Periodo.D30 -> "30 días"
        Divisas.Periodo.MES -> "este mes"
        Divisas.Periodo.D7 -> "7 días"
        Divisas.Periodo.SEMANA -> "esta semana"
        Divisas.Periodo.D1 -> "1 día"
    }

    /** Resultado de Divisas. Devuelve el importe convertido o null. */
    private fun pintarResultadoDivisas(): Double? {
        val error = binding.convError
        error.beVisibleIf(false)
        val res = binding.convAValor
        res.setTextColor(aclarar(colorPrimario, 0.35f))
        res.setTextSize(TypedValue.COMPLEX_UNIT_SP, 30f)
        val cambio = tipos.cambio(deM, aM)
        binding.convUno.text = if (cambio == null) "" else "1 $deM = ${Formato.uno(cambio)} $aM"
        val x = valor(Campo.VALOR)
        res.text = ""
        if (x == null) return null
        if (cambio == null) {
            error.setText(R.string.faltan_tipos)
            error.beVisibleIf(true)
            return null
        }
        if (x < 0) {
            error.setText(R.string.error_solo_positivos)
            error.beVisibleIf(true)
            return null
        }
        val v = x * cambio
        if (v.isNaN() || v.isInfinite()) return null
        res.text = Formato.conversion(v)
        res.setTextSize(
            TypedValue.COMPLEX_UNIT_SP,
            when {
                res.text.length > 14 -> 20f
                res.text.length > 11 -> 24f
                else -> 30f
            }
        )
        return v
    }

    // ---------- Gases: Z calculada y fluido de la densidad ----------

    /** Notas bajo Z (Caudal volumétrico) y bajo la densidad (Caudales mixtos), con sus avisos. */
    private var notaZ: CharSequence? = null
    private var notaFluido: CharSequence? = null

    private fun mezclas() = Gases.mezclasDeTexto(context.config.mezclas)

    /** Qué pide el fluido de la densidad: (T, P). El agua solo T; los gases, las dos. */
    private fun camposFluido(): Pair<Boolean, Boolean> {
        val codigo = context.config.convFluido
        Gases.liquido(codigo)?.let { return it.segunT to false }
        return if (Gases.composicion(codigo, mezclas()) != null) true to true else false to false
    }

    private fun kelvin(t: Double) = if (context.config.convTF) (t - 32) * 5 / 9 + 273.15 else t + 273.15

    private fun bar(p: Double) = if (context.config.convPPsi) p * 0.0689475729 else p

    private fun texto6(v: Double) = Formato.resultado(BigDecimal.valueOf(v), 6)

    private fun condiciones(t: Campo, p: Campo?): String {
        val tt = Formato.miles(editores.getValue(t).texto) + if (context.config.convTF) " °F" else " °C"
        if (p == null) return tt
        return tt + " y " + Formato.miles(editores.getValue(p).texto) + if (context.config.convPPsi) " psia" else " bar(a)"
    }

    private fun textoErrorGas(e: Gases.ErrorGas) = context.getString(
        when (e) {
            Gases.ErrorGas.VACIA -> R.string.error_gas_vacia
            Gases.ErrorGas.NEGATIVO -> R.string.error_gas_negativo
            Gases.ErrorGas.P_CERO -> R.string.error_gas_p
            Gases.ErrorGas.T_CERO -> R.string.error_t_real
            Gases.ErrorGas.NO_CONVERGE -> R.string.error_gas_converge
        }
    )

    /** Texto con el resultado y, debajo, los avisos en naranja. */
    private fun nota(principal: String, avisos: List<String>): CharSequence {
        val sb = android.text.SpannableStringBuilder(principal)
        avisos.forEach { a ->
            sb.append("\n")
            val inicio = sb.length
            sb.append("⚠ ").append(a)
            sb.setSpan(
                android.text.style.ForegroundColorSpan(resources.getColor(R.color.naranja_aviso, null)),
                inicio, sb.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        return sb
    }

    private fun textosAvisos(r: Gases.Resultado, codigo: String): List<String> {
        val avisos = r.avisos.sortedBy { it.ordinal }.map {
            when (it) {
                Gases.Aviso.FUERA_DE_RANGO -> context.getString(R.string.aviso_fuera_rango)
                Gases.Aviso.POSIBLE_LIQUIDO -> context.getString(R.string.aviso_liquido)
                Gases.Aviso.NORMALIZADA -> context.getString(R.string.aviso_normalizada, texto6(r.suma))
            }
        }
        return if (Gases.aproximada(codigo)) avisos + context.getString(R.string.aviso_olefinas) else avisos
    }

    /**
     * Vuelve a calcular Z (si hay gas elegido) y la densidad (si hay fluido elegido) con las T y P
     * escritas, y deja preparadas sus notas. Un gas o mezcla que ya no existe vuelve a «a mano».
     */
    private fun recalcularGases() {
        val lista = mezclas()
        notaZ = null
        notaFluido = null

        val gasZ = context.config.convGasZ
        if (gasZ.isNotEmpty()) {
            val comp = Gases.composicion(gasZ, lista)
            if (comp == null) {
                context.config.convGasZ = ""
            } else {
                val nombre = Gases.nombre(gasZ, lista) ?: ""
                val t = valor(Campo.T)
                val p = valor(Campo.P)
                notaZ = if (t == null || p == null) {
                    nota(nombre, listOf(context.getString(R.string.error_gas_faltan_tp)))
                } else {
                    try {
                        val r = Gases.calcular(comp, kelvin(t), bar(p))
                        editores.getValue(Campo.Z).poner(Formato.paraExpresion(texto6(r.z)))
                        nota(
                            context.getString(R.string.nota_z, nombre, condiciones(Campo.T, Campo.P), texto6(r.z), texto6(r.densidad)),
                            textosAvisos(r, gasZ)
                        )
                    } catch (e: Gases.GasException) {
                        nota(nombre, listOf(textoErrorGas(e.tipo)))
                    }
                }
            }
        }

        val fluido = context.config.convFluido
        if (fluido.isEmpty()) return
        val liquido = Gases.liquido(fluido)
        if (liquido != null) {
            if (!liquido.segunT) {
                editores.getValue(Campo.DENSIDAD).poner(Formato.paraExpresion(texto6(liquido.densidad15)))
                notaFluido = context.getString(R.string.nota_liquido, liquido.nombre)
                return
            }
            val t = valor(Campo.TM)
            if (t == null) {
                notaFluido = nota(liquido.nombre, listOf(context.getString(R.string.error_gas_falta_t)))
                return
            }
            val tC = kelvin(t) - 273.15
            val rho = Gases.densidadAgua(tC)
            editores.getValue(Campo.DENSIDAD).poner(Formato.paraExpresion(texto6(rho)))
            val avisos = if (tC < 0 || tC > 150) listOf(context.getString(R.string.aviso_agua_rango)) else emptyList()
            notaFluido = nota(context.getString(R.string.nota_agua, condiciones(Campo.TM, null), texto6(rho)), avisos)
            return
        }
        val comp = Gases.composicion(fluido, lista)
        if (comp == null) {
            context.config.convFluido = ""
            return
        }
        val nombre = Gases.nombre(fluido, lista) ?: ""
        val t = valor(Campo.TM)
        val p = valor(Campo.PM)
        notaFluido = if (t == null || p == null) {
            nota(nombre, listOf(context.getString(R.string.error_gas_faltan_tp)))
        } else {
            try {
                val r = Gases.calcular(comp, kelvin(t), bar(p))
                editores.getValue(Campo.DENSIDAD).poner(Formato.paraExpresion(texto6(r.densidad)))
                nota(context.getString(R.string.nota_gas_densidad, nombre, condiciones(Campo.TM, Campo.PM), texto6(r.z)), textosAvisos(r, fluido))
            } catch (e: Gases.GasException) {
                nota(nombre, listOf(textoErrorGas(e.tipo)))
            }
        }
    }

    private fun elegirGas(paraZ: Boolean) {
        val actual = if (paraZ) context.config.convGasZ else context.config.convFluido
        ElegirGasDialog(
            actividad, conLiquidos = !paraZ, actual = actual, mezclas = mezclas(),
            titulo = if (paraZ) R.string.gas_para_z else R.string.fluido_densidad,
            colorTexto = colorTexto, colorPrimario = colorPrimario,
            alElegir = { codigo ->
                if (paraZ) context.config.convGasZ = codigo else context.config.convFluido = codigo
                recalcularGases()
                // El teclado no va al campo calculado (al escribir en él se perdería el fluido elegido):
                // va a la T de la que depende o, si no depende de nada, al valor
                enfocar(
                    when {
                        codigo.isEmpty() -> if (paraZ) Campo.Z else Campo.DENSIDAD
                        paraZ -> Campo.T
                        camposFluido().first -> Campo.TM
                        else -> Campo.VALOR
                    }
                )
            },
            alEditar = { nombre ->
                val intent = Intent(context, MezclaActivity::class.java)
                    .putExtra(EXTRA_DESTINO, if (paraZ) DESTINO_Z else DESTINO_DENSIDAD)
                if (nombre != null) intent.putExtra(EXTRA_MEZCLA, nombre)
                actividad.startActivity(intent)
            },
            alCopiar = { indice ->
                actividad.startActivity(
                    Intent(context, MezclaActivity::class.java)
                        .putExtra(EXTRA_DESTINO, if (paraZ) DESTINO_Z else DESTINO_DENSIDAD)
                        .putExtra(EXTRA_CORRIENTE, indice)
                )
            }
        )
    }

    /** Al volver del editor de mezclas: la mezcla recién guardada queda elegida donde se pidió. */
    private fun aplicarPendiente() {
        val pendiente = context.config.gasPendiente
        if (pendiente.isEmpty()) return
        context.config.gasPendiente = ""
        val partes = pendiente.split("|", limit = 2)
        if (partes.size != 2) return
        when (partes[0]) {
            DESTINO_Z -> context.config.convGasZ = partes[1]
            DESTINO_DENSIDAD -> context.config.convFluido = partes[1]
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
        // Escribir Z o la densidad a mano deja de usar el gas o el fluido elegido
        if (campo == Campo.Z) context.config.convGasZ = ""
        if (campo == Campo.DENSIDAD) context.config.convFluido = ""
        recalcularGases()
        pintarCampos()
        pintarResultado()
    }

    private fun vistaCampo(c: Campo): CampoConversionBinding? = when (c) {
        Campo.DENSIDAD -> binding.convCampoDensidad
        Campo.T -> binding.convCampoT
        Campo.P -> binding.convCampoP
        Campo.Z -> binding.convCampoZ
        Campo.TM -> binding.convCampoTm
        Campo.PM -> binding.convCampoPm
        Campo.VALOR -> null
    }

    private fun configurarCampos() {
        binding.convCampoDensidad.campoEtiqueta.setText(R.string.densidad)
        binding.convCampoT.campoEtiqueta.setText(R.string.t_real)
        binding.convCampoP.campoEtiqueta.setText(R.string.p_real)
        binding.convCampoZ.campoEtiqueta.setText(R.string.compresibilidad_z)
        binding.convCampoTm.campoEtiqueta.setText(R.string.t_fluido)
        binding.convCampoPm.campoEtiqueta.setText(R.string.p_fluido)
        CAMPOS_EXTRA.forEach { c ->
            vistaCampo(c)!!.campoHolder.setOnClickListener { enfocar(c) }
        }
        // °C/°F y bar(a)/psia se comparten entre las condiciones del gas y las del fluido
        listOf(Campo.T to binding.convCampoT, Campo.TM to binding.convCampoTm).forEach { (c, v) ->
            v.campoUnidad.setOnClickListener {
                context.config.convTF = !context.config.convTF
                recalcularGases()
                enfocar(c)
            }
        }
        listOf(Campo.P to binding.convCampoP, Campo.PM to binding.convCampoPm).forEach { (c, v) ->
            v.campoUnidad.setOnClickListener {
                context.config.convPPsi = !context.config.convPPsi
                recalcularGases()
                enfocar(c)
            }
        }
        binding.convCampoZ.campoUnidad.setOnClickListener { elegirGas(paraZ = true) }
        binding.convFluido.setOnClickListener { elegirGas(paraZ = false) }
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
        if (enDivisas) {
            pintarEstado()
            pintarPeriodos()
            pintarSerie()
        }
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
        fila.addView(nuevoChip(Divisas.NOMBRE, enDivisas) { if (!enDivisas) ponerDivisas() })
        Conversion.MAGNITUDES.forEach { m ->
            val elegida = !enDivisas && m == magnitud
            fila.addView(nuevoChip(m.nombre, elegida) { if (!elegida) ponerMagnitud(m) })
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
        if (enDivisas) {
            Divisas.PARES_FRECUENTES.forEach { (x, y) ->
                fila.addView(nuevoChip("$x → $y", deM == x && aM == y) { ponerMonedas(x, y) })
            }
            return
        }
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
        binding.convDivActualizar.beVisibleIf(enDivisas)
        binding.convDivActualizar.backgroundTintList = ColorStateList.valueOf(colorPrimario)
        binding.convDivActualizar.setTextColor(colorPrimario.getContrastColor())
        binding.convDivVerHistorial.setColorFilter(colorTexto)
        binding.convDivReintentar.backgroundTintList = ColorStateList.valueOf(colorPrimario)
        binding.convDivReintentar.setTextColor(colorPrimario.getContrastColor())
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
        val volumetrico = !enDivisas && magnitud.nombre == Conversion.CAUDAL_VOLUMETRICO
        val condiciones = volumetrico && !verHistorial
        val grafico = enDivisas && !verHistorial
        binding.convCondiciones.beVisibleIf(condiciones)
        binding.convDivisas.beVisibleIf(grafico)
        binding.convHistorialHolder.beVisibleIf(!condiciones && !grafico)
        binding.convVolverCondiciones.beVisibleIf((volumetrico || enDivisas) && verHistorial)
        binding.convVolverCondiciones.setText(if (enDivisas) R.string.ver_grafico else R.string.ver_condiciones_gas)
        if (condiciones) pintarCondiciones()
    }

    private fun mostrarHistorial(ver: Boolean) {
        verHistorial = ver
        pintarArriba()
        if (enDivisas && !ver) cargarSerie()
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
        binding.convDeUnidad.text = (if (enDivisas) deM else de.simbolo) + " ▾"
        binding.convAUnidad.text = (if (enDivisas) aM else a.simbolo) + " ▾"
        val densidad = !enDivisas && Conversion.necesitaDensidad(magnitud, de, a)
        binding.convDensidadHolder.beVisibleIf(densidad)
        // El valor vuelve a tener el foco si el campo que lo tenía ya no se ve
        val visibles = mutableSetOf(Campo.VALOR)
        if (densidad) visibles.add(Campo.DENSIDAD)
        if (!enDivisas && magnitud.nombre == Conversion.CAUDAL_VOLUMETRICO && !verHistorial) visibles.addAll(listOf(Campo.T, Campo.P, Campo.Z))
        val (usaT, usaP) = camposFluido()
        binding.convCampoTm.campoHolder.beVisibleIf(densidad && usaT)
        binding.convCampoPm.campoHolder.beVisibleIf(densidad && usaP)
        if (densidad && usaT) visibles.add(Campo.TM)
        if (densidad && usaP) visibles.add(Campo.PM)
        binding.convFluido.text = (Gases.nombre(context.config.convFluido, mezclas()) ?: context.getString(R.string.fluido)) + " ▾"
        binding.convFluido.setTextColor(aclarar(colorPrimario, 0.35f))
        binding.convFluido.backgroundTintList = ColorStateList.valueOf(colorTexto.adjustAlpha(0.06f))
        binding.convFluidoNota.beVisibleIf(densidad && notaFluido != null)
        binding.convFluidoNota.text = notaFluido
        binding.convFluidoNota.setTextColor(colorTexto.adjustAlpha(0.8f))
        binding.convGasNota.beVisibleIf(notaZ != null)
        binding.convGasNota.text = notaZ
        binding.convGasNota.setTextColor(colorTexto.adjustAlpha(0.8f))
        if (campo !in visibles) campo = Campo.VALOR
        binding.convCampoDensidad.campoUnidad.text = context.getString(R.string.kg_m3)
        binding.convCampoT.campoUnidad.text = (if (context.config.convTF) "°F" else "°C") + " ▾"
        binding.convCampoP.campoUnidad.text = (if (context.config.convPPsi) "psia" else "bar(a)") + " ▾"
        // En el campo Z solo cabe un nombre corto; el completo sale en la nota de debajo
        val gasZ = Gases.nombre(context.config.convGasZ, mezclas()) ?: context.getString(R.string.gas)
        binding.convCampoZ.campoUnidad.text = (if (gasZ.length > 8) gasZ.take(7) + "…" else gasZ) + " ▾"
        binding.convCampoTm.campoUnidad.text = (if (context.config.convTF) "°F" else "°C") + " ▾"
        binding.convCampoPm.campoUnidad.text = (if (context.config.convPPsi) "psia" else "bar(a)") + " ▾"
        CAMPOS_EXTRA.forEach { c ->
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
        if (enDivisas) return pintarResultadoDivisas()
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
        Historial.cargar(actividad, MODO_CONVERSION, grupo) { pintarHistorial(it) }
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
            context.getString(R.string.conversion_vacia, grupo)
        } else {
            context.getString(R.string.sin_resultados)
        }
        binding.convVacio.setTextColor(colorTexto)
    }

    /** Densidad o condiciones que cuentan en la conversión actual, como «clave=valor;...». */
    private fun datosParaGuardar(): String? {
        if (enDivisas) {
            val cambio = tipos.cambio(deM, aM) ?: return null
            return "tasa=$cambio;fecha=${tipos.fechaPar(deM, aM)};oficial=${if (tipos.parOficial(deM, aM)) 1 else 0}"
        }
        val partes = mutableListOf<String>()
        if (Conversion.necesitaDensidad(magnitud, de, a)) {
            partes.add("densidad=" + editores.getValue(Campo.DENSIDAD).texto)
            val fluido = context.config.convFluido
            if (fluido.isNotEmpty()) {
                partes.add("fluido=$fluido")
                val (usaT, usaP) = camposFluido()
                if (usaT) partes.add("tm=" + editores.getValue(Campo.TM).texto)
                if (usaP) partes.add("pm=" + editores.getValue(Campo.PM).texto)
                if (usaT) partes.add("tF=" + (if (context.config.convTF) 1 else 0))
                if (usaP) partes.add("pPsi=" + (if (context.config.convPPsi) 1 else 0))
            }
        }
        val uso = Conversion.usoCondiciones(magnitud, de, a)
        if (uso.normal) partes.add("normaN=" + context.config.convNormaN)
        if (uso.estandar) partes.add("normaS=" + context.config.convNormaS)
        if (uso.real) {
            partes.add("t=" + editores.getValue(Campo.T).texto)
            partes.add("tF=" + (if (context.config.convTF) 1 else 0))
            partes.add("p=" + editores.getValue(Campo.P).texto)
            partes.add("pPsi=" + (if (context.config.convPPsi) 1 else 0))
            partes.add("z=" + editores.getValue(Campo.Z).texto)
            if (context.config.convGasZ.isNotEmpty()) partes.add("gas=" + context.config.convGasZ)
        }
        return if (partes.isEmpty()) null else partes.joinToString(";")
    }

    private fun leerDatos(texto: String?): Map<String, String> =
        texto?.split(";")?.mapNotNull { p -> p.split("=", limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }?.toMap() ?: emptyMap()

    /** Lo que se ve en la fila del historial: «ρ 998,21 kg/m³» o «Nm³ a 0 °C · 20 °C · 7 bar(a) · Z 1». */
    private fun detalle(o: Operacion): String? {
        val d = leerDatos(o.datos)
        if (d.isEmpty()) return null
        if (o.grupo == Divisas.NOMBRE) {
            val tasa = d["tasa"]?.toDoubleOrNull() ?: return null
            val origen = o.expresion.substringAfter(' ')
            val destino = o.resultado.substringAfter(' ')
            val fuente = if (d["oficial"] == "1") "BCE" else context.getString(R.string.no_oficial)
            return "1 $origen = ${Formato.uno(tasa)} $destino · ${Divisas.fechaCorta(d["fecha"] ?: "")} · $fuente"
        }
        val partes = mutableListOf<String>()
        val lista = mezclas()
        d["densidad"]?.let { rho ->
            val extra = mutableListOf<String>()
            d["fluido"]?.let { f -> extra.add(Gases.nombre(f, lista) ?: f.substringAfter(':')) }
            d["tm"]?.let { extra.add(Formato.miles(it) + if (d["tF"] == "1") " °F" else " °C") }
            d["pm"]?.let { extra.add(Formato.miles(it) + if (d["pPsi"] == "1") " psia" else " bar(a)") }
            partes.add("ρ ${Formato.miles(rho)} ${context.getString(R.string.kg_m3)}" + if (extra.isEmpty()) "" else " (${extra.joinToString(", ")})")
        }
        d["normaN"]?.toIntOrNull()?.let { partes.add("Nm³ a " + Conversion.NORMAS_N[it.coerceIn(0, 2)].nombre) }
        d["normaS"]?.toIntOrNull()?.let { partes.add("SCF a " + Conversion.NORMAS_S[it.coerceIn(0, 2)].nombre) }
        d["t"]?.let { partes.add(Formato.miles(it) + if (d["tF"] == "1") " °F" else " °C") }
        d["p"]?.let { partes.add(Formato.miles(it) + if (d["pPsi"] == "1") " psia" else " bar(a)") }
        d["z"]?.let { z ->
            val gas = d["gas"]?.let { g -> Gases.nombre(g, lista) ?: g.substringAfter(':') }
            partes.add("Z " + Formato.miles(z) + if (gas == null) "" else " ($gas)")
        }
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
            grupo = grupo,
            expresion = "$texto ${if (enDivisas) deM else de.simbolo}",
            resultado = "${Formato.conversion(v)} ${if (enDivisas) aM else a.simbolo}",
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
        if (enDivisas) {
            val origen = o.expresion.substringAfter(' ')
            val destino = o.resultado.substringAfter(' ')
            if (origen !in Divisas.NOMBRES || destino !in Divisas.NOMBRES || origen == destino) {
                context.toast(R.string.no_se_puede_recuperar)
                return
            }
            editores.getValue(Campo.VALOR).poner(Formato.paraExpresion(o.expresion.substringBefore(' ')))
            campo = Campo.VALOR
            ponerMonedas(origen, destino)
            validarMonedas()
            pintarTodo()
            return
        }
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
        d["tm"]?.let { editores.getValue(Campo.TM).poner(it) }
        d["pm"]?.let { editores.getValue(Campo.PM).poner(it) }
        // El gas y el fluido se recuperan solo si siguen existiendo; si no, quedan los valores guardados
        val lista = mezclas()
        if ("z" in d) context.config.convGasZ = d["gas"]?.takeIf { Gases.nombre(it, lista) != null } ?: ""
        if ("densidad" in d) context.config.convFluido = d["fluido"]?.takeIf { Gases.nombre(it, lista) != null } ?: ""
        recalcularGases()
        campo = Campo.VALOR
        ponerPar(nuevoDe, nuevoA)
    }

    private fun copiar(texto: String) {
        val portapapeles = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        portapapeles.setPrimaryClip(ClipData.newPlainText(context.getString(R.string.app_name), texto))
        context.toast(context.getString(R.string.copiado, texto))
    }
}
