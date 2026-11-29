package io.github.batutamonio.gcalcu.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import io.github.batutamonio.gcalcu.R
import io.github.batutamonio.gcalcu.databinding.ItemOperacionBinding
import io.github.batutamonio.gcalcu.extensions.cuando
import io.github.batutamonio.gcalcu.models.Operacion
import org.fossify.commons.extensions.highlightTextPart

/**
 * Filas del historial, de la más reciente a la más antigua. La lista se pinta al revés
 * (reverseLayout) para que la última operación quede justo encima de la expresión.
 */
class HistorialAdapter(
    private val detalle: (Operacion) -> String? = { it.angulo },
    private val alTocar: (Operacion) -> Unit
) : RecyclerView.Adapter<HistorialAdapter.Fila>() {
    private var operaciones = emptyList<Operacion>()
    private var resaltado = ""
    private var colorTexto = 0
    private var colorPrimario = 0

    class Fila(val binding: ItemOperacionBinding) : RecyclerView.ViewHolder(binding.root)

    fun actualizar(nuevas: List<Operacion>, textoResaltado: String) {
        operaciones = nuevas
        resaltado = textoResaltado
        notifyDataSetChanged()
    }

    fun colores(texto: Int, primario: Int) {
        colorTexto = texto
        colorPrimario = primario
        notifyDataSetChanged()
    }

    override fun getItemCount() = operaciones.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
        Fila(ItemOperacionBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Fila, position: Int) {
        val o = operaciones[position]
        val contexto = holder.itemView.context
        holder.binding.apply {
            operacionResultado.text = o.resultado
            val extra = detalle(o)
            operacionExpresion.text = if (extra.isNullOrEmpty()) o.expresion else "${o.expresion} · $extra"
            operacionCuando.text = contexto.cuando(o.creada)
            listOf(operacionResultado, operacionExpresion, operacionCuando).forEach { it.setTextColor(colorTexto) }
            if (resaltado.isNotEmpty()) {
                operacionResultado.text = o.resultado.highlightTextPart(resaltado, colorPrimario)
                operacionExpresion.text = operacionExpresion.text.toString().highlightTextPart(resaltado, colorPrimario)
            }
            root.contentDescription = contexto.getString(R.string.operacion_descripcion, o.expresion, o.resultado)
            root.setOnClickListener { alTocar(o) }
        }
    }
}
