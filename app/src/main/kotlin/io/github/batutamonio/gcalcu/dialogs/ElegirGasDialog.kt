package io.github.batutamonio.gcalcu.dialogs

import android.app.Activity
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import io.github.batutamonio.gcalcu.R
import io.github.batutamonio.gcalcu.motor.Corrientes
import io.github.batutamonio.gcalcu.motor.Formato
import io.github.batutamonio.gcalcu.motor.Gases
import org.fossify.commons.extensions.adjustAlpha
import org.fossify.commons.extensions.getAlertDialogBuilder
import org.fossify.commons.extensions.setupDialogStuff
import java.math.BigDecimal

/**
 * Selector de fluido: líquidos a 15 °C (solo para la densidad), mezclas del usuario (con «✎» para
 * editarlas y «+ Nueva mezcla»), los 21 gases puros de GERG-2008 y las corrientes típicas por
 * unidad de proceso (plegadas; «✎» las copia a Mis mezclas). Con algo elegido, la primera fila
 * deja volver a escribir el valor a mano.
 */
class ElegirGasDialog(
    private val actividad: Activity,
    private val conLiquidos: Boolean,
    private val actual: String,
    private val mezclas: List<Gases.Mezcla>,
    titulo: Int,
    private val colorTexto: Int,
    private val colorPrimario: Int,
    /** Código elegido («L:2», «M:nombre», «C:1»), o "" para escribir a mano. */
    private val alElegir: (String) -> Unit,
    /** Abrir el editor de mezclas: null para una nueva, o el nombre de la que se edita. */
    private val alEditar: (String?) -> Unit,
    /** Abrir el editor con una copia de la corriente típica de ese índice. */
    private val alCopiar: (Int) -> Unit
) {
    /** Unidades de proceso desplegadas: al abrir, la de la corriente elegida. */
    private val abiertas = mutableSetOf<String>().apply { Corrientes.de(actual)?.let { add(it.unidad) } }

    private var dialogo: AlertDialog? = null
    private val lista = LinearLayout(actividad).apply { orientation = LinearLayout.VERTICAL }

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, actividad.resources.displayMetrics).toInt()

    init {
        val margen = actividad.resources.getDimensionPixelSize(R.dimen.margen_tecla) * 4
        pintar()
        val scroll = ScrollView(actividad).apply {
            setPadding(margen, 0, margen, 0)
            addView(lista)
        }
        actividad.getAlertDialogBuilder()
            .setNegativeButton(org.fossify.commons.R.string.cancel, null)
            .apply {
                actividad.setupDialogStuff(scroll, this, titulo) { dialogo = it }
            }
    }

    private fun fondo(): Int {
        val v = TypedValue()
        actividad.theme.resolveAttribute(android.R.attr.selectableItemBackground, v, true)
        return v.resourceId
    }

    private fun cabecera(texto: Int) = TextView(actividad).apply {
        setText(texto)
        setTextColor(colorPrimario)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(12f), 0, dp(4f))
    }

    private fun fila(texto: String, codigo: String?, alPulsar: () -> Unit) = TextView(actividad).apply {
        text = texto
        val elegido = codigo != null && codigo == actual
        setTextColor(if (elegido) colorPrimario else colorTexto)
        if (elegido) setTypeface(typeface, Typeface.BOLD)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        minHeight = dp(44f)
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundResource(fondo())
        setOnClickListener {
            dialogo?.dismiss()
            alPulsar()
        }
    }

    /** Fila con texto que se elige y un «✎» a la derecha. */
    private fun filaConLapiz(texto: String, codigo: String, descripcion: Int, alElegirla: () -> Unit, alLapiz: () -> Unit): LinearLayout {
        val linea = LinearLayout(actividad).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        linea.addView(fila(texto, codigo, alElegirla), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        linea.addView(TextView(actividad).apply {
            text = "✎"
            contentDescription = actividad.getString(descripcion)
            setTextColor(colorPrimario)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            gravity = Gravity.CENTER
            minWidth = dp(48f)
            minHeight = dp(44f)
            setBackgroundResource(fondo())
            setOnClickListener {
                dialogo?.dismiss()
                alLapiz()
            }
        })
        return linea
    }

    private fun pintar() {
        lista.removeAllViews()
        if (actual.isNotEmpty()) lista.addView(fila(actividad.getString(R.string.escribir_a_mano), null) { alElegir("") })

        if (conLiquidos) {
            lista.addView(cabecera(R.string.grupo_liquidos))
            Gases.LIQUIDOS.forEachIndexed { i, l ->
                val valor = if (l.segunT) actividad.getString(R.string.segun_t) else
                    Formato.resultado(BigDecimal.valueOf(l.densidad15)) + " " + actividad.getString(R.string.kg_m3)
                lista.addView(fila("${l.nombre}  ·  $valor", "L:$i") { alElegir("L:$i") })
            }
        }

        lista.addView(cabecera(R.string.grupo_mezclas))
        mezclas.forEach { m ->
            lista.addView(filaConLapiz(m.nombre, "M:${m.nombre}", R.string.editar_mezcla, { alElegir("M:${m.nombre}") }) { alEditar(m.nombre) })
        }
        lista.addView(fila(actividad.getString(R.string.nueva_mezcla), null) { alEditar(null) }.apply {
            setTextColor(colorPrimario)
        })

        lista.addView(cabecera(R.string.grupo_gases_puros))
        Gases.COMPONENTES.forEachIndexed { i, c ->
            lista.addView(fila("${c.nombre}  ${c.formula}", "C:${i + 1}") { alElegir("C:${i + 1}") })
        }

        lista.addView(cabecera(R.string.grupo_corrientes))
        Corrientes.UNIDADES.forEach { unidad ->
            val abierta = unidad in abiertas
            lista.addView(TextView(actividad).apply {
                text = (if (abierta) "▾  " else "▸  ") + unidad
                setTextColor(colorTexto)
                setTypeface(typeface, Typeface.BOLD)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                minHeight = dp(44f)
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundResource(fondo())
                setOnClickListener {
                    if (!abiertas.remove(unidad)) abiertas.add(unidad)
                    pintar()
                }
            })
            if (abierta) {
                Corrientes.LISTA.forEachIndexed { i, c ->
                    if (c.unidad != unidad) return@forEachIndexed
                    val texto = "     " + c.nombre + if (c.aproximada) "  ≈" else ""
                    lista.addView(filaConLapiz(texto, "T:$i", R.string.copiar_a_mezclas, { alElegir("T:$i") }) { alCopiar(i) })
                }
            }
        }
        lista.addView(TextView(actividad).apply {
            setText(R.string.nota_corrientes)
            setTextColor(colorTexto.adjustAlpha(0.6f))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(8f), 0, 0)
        })
        lista.addView(TextView(actividad).apply {
            setText(R.string.nota_gerg)
            setTextColor(colorTexto.adjustAlpha(0.6f))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(8f), 0, dp(8f))
        })
    }
}
