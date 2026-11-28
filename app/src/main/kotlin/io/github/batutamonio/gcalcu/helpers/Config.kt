package io.github.batutamonio.gcalcu.helpers

import android.content.Context
import org.fossify.commons.helpers.BaseConfig

class Config(context: Context) : BaseConfig(context) {
    companion object {
        fun newInstance(context: Context) = Config(context)
    }

    var ultimaPestana: Int
        get() = prefs.getInt(ULTIMA_PESTANA, TAB_SIMPLE)
        set(valor) = prefs.edit().putInt(ULTIMA_PESTANA, valor).apply()

    /** Vibrar al pulsar una tecla. */
    var vibrar: Boolean
        get() = prefs.getBoolean(VIBRAR, true)
        set(valor) = prefs.edit().putBoolean(VIBRAR, valor).apply()

    /** No dejar que la pantalla se apague mientras la app está abierta. */
    var pantallaEncendida: Boolean
        get() = prefs.getBoolean(PANTALLA_ENCENDIDA, false)
        set(valor) = prefs.edit().putBoolean(PANTALLA_ENCENDIDA, valor).apply()

    /** Unidad de los ángulos en Científica ahora mismo. */
    var radianes: Boolean
        get() = prefs.getBoolean(RADIANES, false)
        set(valor) = prefs.edit().putBoolean(RADIANES, valor).apply()

    /** Ajuste «Unidad de ángulo al abrir»: grados (false) o radianes (true). */
    var radianesAlAbrir: Boolean
        get() = prefs.getBoolean(RADIANES_AL_ABRIR, false)
        set(valor) = prefs.edit().putBoolean(RADIANES_AL_ABRIR, valor).apply()

    /** Lo que había escrito en cada modo al cerrar la app. */
    fun expresion(modo: String) = prefs.getString(EXPRESION + modo, "") ?: ""

    fun setExpresion(modo: String, valor: String) = prefs.edit().putString(EXPRESION + modo, valor).apply()
}
