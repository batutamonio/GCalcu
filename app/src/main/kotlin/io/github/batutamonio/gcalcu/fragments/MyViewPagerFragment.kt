package io.github.batutamonio.gcalcu.fragments

import android.content.Context
import android.util.AttributeSet
import android.widget.RelativeLayout
import io.github.batutamonio.gcalcu.activities.MainActivity

/** Pestaña de la pantalla principal. */
abstract class MyViewPagerFragment(context: Context, attributeSet: AttributeSet) : RelativeLayout(context, attributeSet) {
    val actividad get() = context as MainActivity

    /** Se llama al crear la pestaña y al volver a la app. */
    open fun iniciar() {}

    abstract fun setupColors(textColor: Int, primaryColor: Int)

    open fun buscar(texto: String) {}

    /** «Borrar historial» del menú ⋮. */
    open fun borrarHistorial() {}

    /** Pregunta de «Borrar historial»; null para la de siempre (todo el historial del modo). */
    open fun preguntaBorrar(): String? = null

    /** Si la pestaña tiene historial que borrar (para el menú ⋮). */
    open fun tieneHistorial() = false

    /** Al salir de la app: guarda lo que haya a medio escribir. */
    open fun guardarEstado() {}
}
