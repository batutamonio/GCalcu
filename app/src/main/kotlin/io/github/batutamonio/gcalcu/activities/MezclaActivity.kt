package io.github.batutamonio.gcalcu.activities

import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import io.github.batutamonio.gcalcu.R
import io.github.batutamonio.gcalcu.databinding.ActivityMezclaBinding
import io.github.batutamonio.gcalcu.extensions.config
import io.github.batutamonio.gcalcu.helpers.DESTINO_DENSIDAD
import io.github.batutamonio.gcalcu.helpers.EXTRA_CORRIENTE
import io.github.batutamonio.gcalcu.helpers.DESTINO_Z
import io.github.batutamonio.gcalcu.helpers.EXTRA_DESTINO
import io.github.batutamonio.gcalcu.helpers.EXTRA_MEZCLA
import io.github.batutamonio.gcalcu.motor.Corrientes
import io.github.batutamonio.gcalcu.motor.EditorNumero
import io.github.batutamonio.gcalcu.motor.Formato
import io.github.batutamonio.gcalcu.motor.Gases
import io.github.batutamonio.gcalcu.motor.Gerg2008
import org.fossify.commons.dialogs.ConfirmationDialog
import org.fossify.commons.extensions.adjustAlpha
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.toast
import org.fossify.commons.extensions.updateTextColors
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import java.math.BigDecimal

/**
 * Editor de una mezcla: nombre y % molar de los 21 componentes, con el teclado numérico de
 * Conversión. Al guardar, la mezcla queda elegida en el campo desde el que se abrió.
 */
class MezclaActivity : SimpleActivity() {
    private val binding by viewBinding(ActivityMezclaBinding::inflate)

    /** Nombre con que se abrió (null si es nueva). */
    private var original: String? = null
    private val editores = List(Gerg2008.NC) { EditorNumero() }
    private var foco = 0
    private val filas = mutableListOf<LinearLayout>()

    companion object {
        private val TECLAS = listOf(
            listOf("7", "8", "9", "⌫"),
            listOf("4", "5", "6", "C"),
            listOf("1", "2", "3", ","),
            listOf("0", "00", "↓")
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        setupEdgeToEdge(padBottomSystem = listOf(binding.mezclaHolder))
        original = intent.getStringExtra(EXTRA_MEZCLA)
        val mezcla = original?.let { n -> Gases.mezclasDeTexto(config.mezclas).firstOrNull { it.nombre == n } }
        if (mezcla != null) {
            binding.mezclaNombre.setText(mezcla.nombre)
            mezcla.porcentajes.forEachIndexed { i, p -> if (i < editores.size) editores[i].poner(p) }
        } else {
            original = null
            // «Copiar a mis mezclas» desde una corriente típica: nueva mezcla con sus valores
            Corrientes.LISTA.getOrNull(intent.getIntExtra(EXTRA_CORRIENTE, -1))?.let { c ->
                if (savedInstanceState == null) binding.mezclaNombre.setText(c.nombre)
                Corrientes.comoTextos(c).forEachIndexed { i, p -> editores[i].poner(p) }
            }
        }
        binding.mezclaToolbar.setTitle(if (original == null) R.string.nueva_mezcla_titulo else R.string.editar_mezcla)
        binding.mezclaToolbar.menu.findItem(R.id.mezcla_borrar)?.isVisible = original != null
        binding.mezclaToolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.mezcla_guardar -> guardar()
                R.id.mezcla_borrar -> borrar()
                else -> return@setOnMenuItemClickListener false
            }
            true
        }
        crearFilas()
        crearTeclado()
    }

    override fun onResume() {
        super.onResume()
        setupTopAppBar(binding.mezclaAppbar, NavigationIcon.Arrow)
        updateTextColors(binding.mezclaHolder)
        binding.mezclaNombre.setTextColor(getProperTextColor())
        binding.mezclaNombre.setHintTextColor(getProperTextColor().adjustAlpha(0.5f))
        pintar()
    }

    private fun crearFilas() {
        val contenedor = binding.mezclaComponentes
        contenedor.removeAllViews()
        filas.clear()
        val alto = resources.getDimensionPixelSize(R.dimen.alto_chip) + resources.getDimensionPixelSize(R.dimen.margen_tecla) * 2
        Gases.COMPONENTES.forEachIndexed { i, c ->
            val fila = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = alto
                setBackgroundResource(R.drawable.campo_fondo)
                val m = resources.getDimensionPixelSize(R.dimen.margen_tecla)
                setPadding(m * 3, 0, m * 3, 0)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { setMargins(0, m / 2, 0, m / 2) }
                setOnClickListener { enfocar(i) }
            }
            fila.addView(TextView(this).apply {
                text = "${c.nombre}  ${c.formula}"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            fila.addView(TextView(this).apply {
                gravity = Gravity.END
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            fila.addView(TextView(this).apply {
                text = " %"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            })
            contenedor.addView(fila)
            filas.add(fila)
        }
    }

    private fun crearTeclado() {
        val alto = resources.getDimensionPixelSize(R.dimen.alto_tecla_numerica)
        val margen = resources.getDimensionPixelSize(R.dimen.margen_tecla)
        binding.mezclaTeclado.removeAllViews()
        TECLAS.forEach { fila ->
            val linea = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            fila.forEach { tecla ->
                val boton = TextView(this, null, 0, R.style.Tecla).apply {
                    tag = tecla
                    text = tecla
                    gravity = Gravity.CENTER
                    contentDescription = when (tecla) {
                        "C" -> getString(R.string.tecla_borrar_todo)
                        "⌫" -> getString(R.string.tecla_borrar)
                        "↓" -> getString(R.string.siguiente_componente)
                        else -> tecla
                    }
                    setOnClickListener { pulsar(tecla, it) }
                }
                linea.addView(boton, LinearLayout.LayoutParams(0, alto, 1f).apply { setMargins(margen, margen, margen, margen) })
            }
            binding.mezclaTeclado.addView(linea)
        }
    }

    private fun pulsar(tecla: String, vista: View) {
        ocultarTeclado()
        if (config.vibrar) vista.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        if (tecla == "↓") {
            enfocar((foco + 1) % editores.size)
            binding.mezclaScroll.post { binding.mezclaScroll.smoothScrollTo(0, filas[foco].top) }
            return
        }
        editores[foco].pulsar(tecla)
        pintar()
    }

    private fun enfocar(i: Int) {
        foco = i
        ocultarTeclado()
        pintar()
    }

    /** El teclado del sistema solo sirve para el nombre: al ir a un componente, se oculta. */
    private fun ocultarTeclado() {
        binding.mezclaNombre.clearFocus()
        val imm = getSystemService(INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
        imm.hideSoftInputFromWindow(binding.mezclaNombre.windowToken, 0)
    }

    private fun aclarar(color: Int, cantidad: Float): Int {
        fun canal(c: Int) = (c + (255 - c) * cantidad).toInt().coerceIn(0, 255)
        return Color.argb(Color.alpha(color), canal(Color.red(color)), canal(Color.green(color)), canal(Color.blue(color)))
    }

    private fun pintar() {
        val texto = getProperTextColor()
        val primario = getProperPrimaryColor()
        filas.forEachIndexed { i, fila ->
            fila.backgroundTintList = ColorStateList.valueOf(if (i == foco) primario.adjustAlpha(0.35f) else texto.adjustAlpha(0.06f))
            (fila.getChildAt(0) as TextView).setTextColor(texto)
            (fila.getChildAt(1) as TextView).apply {
                text = Formato.miles(editores[i].texto)
                setTextColor(texto)
            }
            (fila.getChildAt(2) as TextView).setTextColor(texto.adjustAlpha(0.7f))
        }
        for (f in 0 until binding.mezclaTeclado.childCount) {
            val linea = binding.mezclaTeclado.getChildAt(f) as LinearLayout
            for (t in 0 until linea.childCount) {
                val boton = linea.getChildAt(t) as TextView
                boton.backgroundTintList = ColorStateList.valueOf(texto.adjustAlpha(0.08f))
                boton.setTextColor(if ((boton.tag as String) in setOf("⌫", "C", "↓")) aclarar(primario, 0.35f) else texto)
            }
        }
        val suma = editores.sumOf { Gases.numero(it.texto) ?: 0.0 }
        val sumaTexto = Formato.resultado(BigDecimal.valueOf(suma), 6)
        binding.mezclaSuma.text = when {
            suma <= 0 -> getString(R.string.suma_vacia)
            kotlin.math.abs(suma - 100) < 1e-9 -> getString(R.string.suma_cien)
            else -> getString(R.string.suma_normalizar, sumaTexto)
        }
        binding.mezclaSuma.setTextColor(
            if (suma > 0 && kotlin.math.abs(suma - 100) >= 1e-9) resources.getColor(R.color.naranja_aviso, null) else texto
        )
    }

    private fun guardar() {
        val nombre = Gases.limpiarNombre(binding.mezclaNombre.text.toString())
        if (nombre.isEmpty()) {
            toast(R.string.falta_nombre_mezcla)
            return
        }
        val valores = editores.map { Gases.numero(it.texto) }
        if (valores.all { (it ?: 0.0) <= 0 }) {
            toast(R.string.suma_vacia)
            return
        }
        if (valores.any { (it ?: 0.0) > 100 }) {
            toast(R.string.componente_mas_de_cien)
            return
        }
        val mezclas = Gases.mezclasDeTexto(config.mezclas).toMutableList()
        if (nombre != original && mezclas.any { it.nombre == nombre }) {
            toast(R.string.mezcla_ya_existe)
            return
        }
        val nueva = Gases.Mezcla(nombre, editores.map { it.texto })
        val pos = mezclas.indexOfFirst { it.nombre == original }
        if (pos >= 0) mezclas[pos] = nueva else mezclas.add(nueva)
        config.mezclas = Gases.mezclasATexto(mezclas)
        // Si se ha renombrado, lo que la usaba pasa a usar el nombre nuevo
        original?.let { viejo ->
            if (config.convGasZ == "M:$viejo") config.convGasZ = "M:$nombre"
            if (config.convFluido == "M:$viejo") config.convFluido = "M:$nombre"
        }
        val destino = intent.getStringExtra(EXTRA_DESTINO)
        if (destino == DESTINO_Z || destino == DESTINO_DENSIDAD) config.gasPendiente = "$destino|M:$nombre"
        toast(R.string.mezcla_guardada)
        finish()
    }

    private fun borrar() {
        val nombre = original ?: return
        ConfirmationDialog(this, getString(R.string.borrar_mezcla_pregunta, nombre)) {
            val mezclas = Gases.mezclasDeTexto(config.mezclas).filter { it.nombre != nombre }
            config.mezclas = Gases.mezclasATexto(mezclas)
            if (config.convGasZ == "M:$nombre") config.convGasZ = ""
            if (config.convFluido == "M:$nombre") config.convFluido = ""
            toast(R.string.mezcla_borrada)
            finish()
        }
    }
}
