package io.github.batutamonio.gcalcu.dialogs

import android.app.Activity
import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import io.github.batutamonio.gcalcu.R
import io.github.batutamonio.gcalcu.motor.Divisas
import org.fossify.commons.extensions.adjustAlpha
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.setupDialogStuff

/**
 * Selector de moneda con buscador (por código o nombre, sin importar tildes ni mayúsculas) y tres
 * grupos: Frecuentes, BCE (oficiales) y Otras (no oficiales).
 */
class ElegirMonedaDialog(
    private val actividad: Activity,
    private val tipos: Divisas.Tipos,
    private val actual: String,
    titulo: Int,
    private val colorTexto: Int,
    private val colorPrimario: Int,
    private val alElegir: (String) -> Unit
) {
    private var dialogo: AlertDialog? = null
    private val lista = LinearLayout(actividad).apply { orientation = LinearLayout.VERTICAL }

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, actividad.resources.displayMetrics).toInt()

    init {
        val margen = actividad.resources.getDimensionPixelSize(R.dimen.margen_tecla) * 4
        val buscador = EditText(actividad).apply {
            hint = actividad.getString(R.string.buscar_moneda)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            maxLines = 1
            setTextColor(colorTexto)
            setHintTextColor(colorTexto.adjustAlpha(0.5f))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) = pintar(s?.toString() ?: "")
            })
        }
        val raiz = LinearLayout(actividad).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(margen, margen / 2, margen, 0)
            addView(buscador, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(ScrollView(actividad).apply { addView(lista) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(380f)))
        }
        pintar("")
        actividad.getAlertDialogBuilder()
            .setNegativeButton(org.fossify.commons.R.string.cancel, null)
            .apply {
                actividad.setupDialogStuff(raiz, this, titulo) { dialogo = it }
            }
    }

    private fun pintar(buscado: String) {
        lista.removeAllViews()
        val disponibles = tipos.disponibles()
        val frecuentes = Divisas.FRECUENTES.filter { it in disponibles }
        val oficiales = disponibles.filter { tipos.oficial(it) && it !in frecuentes }.sortedBy { Divisas.normalizar(Divisas.nombre(it)) }
        val otras = disponibles.filter { !tipos.oficial(it) && it !in frecuentes }.sortedBy { Divisas.normalizar(Divisas.nombre(it)) }
        var alguna = false
        listOf(
            R.string.grupo_frecuentes to frecuentes,
            R.string.grupo_bce to oficiales,
            R.string.grupo_otras to otras
        ).forEach { (grupo, codigos) ->
            val visibles = codigos.filter { Divisas.coincide(it, buscado) }
            if (visibles.isEmpty()) return@forEach
            alguna = true
            lista.addView(TextView(actividad).apply {
                setText(grupo)
                setTextColor(colorPrimario)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTypeface(typeface, Typeface.BOLD)
                setPadding(0, dp(12f), 0, dp(4f))
            })
            visibles.forEach { lista.addView(fila(it)) }
        }
        if (!alguna) {
            lista.addView(TextView(actividad).apply {
                setText(R.string.sin_resultados)
                setTextColor(colorTexto.adjustAlpha(0.6f))
                gravity = Gravity.CENTER
                setPadding(0, dp(24f), 0, dp(24f))
            })
        }
    }

    private fun fila(codigo: String) = TextView(actividad).apply {
        val nota = if (tipos.oficial(codigo)) "" else "  · " + actividad.getString(R.string.no_oficial)
        text = "$codigo  ${Divisas.nombre(codigo)}$nota"
        setTextColor(if (codigo == actual) colorPrimario else colorTexto)
        if (codigo == actual) setTypeface(typeface, Typeface.BOLD)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        minHeight = dp(44f)
        gravity = Gravity.CENTER_VERTICAL
        val fondo = TypedValue()
        actividad.theme.resolveAttribute(android.R.attr.selectableItemBackground, fondo, true)
        setBackgroundResource(fondo.resourceId)
        setOnClickListener {
            dialogo?.dismiss()
            alElegir(codigo)
        }
    }
}
