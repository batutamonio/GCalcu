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

    // ---------- Conversión ----------

    var convMagnitud: String
        get() = prefs.getString(CONV_MAGNITUD, "") ?: ""
        set(valor) = prefs.edit().putString(CONV_MAGNITUD, valor).apply()

    /** Último par de unidades de cada magnitud, como «psig|barg». Vacío si no hay. */
    fun convPar(magnitud: String) = prefs.getString(CONV_PAR + magnitud, "") ?: ""

    fun setConvPar(magnitud: String, de: String, a: String) = prefs.edit().putString(CONV_PAR + magnitud, "$de|$a").apply()

    /** Texto de un campo de Conversión (valor, densidad, T, P, Z) tal como se escribió. */
    fun convCampo(campo: String, porDefecto: String) = prefs.getString(CONV_CAMPO + campo, porDefecto) ?: porDefecto

    fun setConvCampo(campo: String, valor: String) = prefs.edit().putString(CONV_CAMPO + campo, valor).apply()

    var convNormaN: Int
        get() = prefs.getInt(CONV_NORMA_N, 0)
        set(valor) = prefs.edit().putInt(CONV_NORMA_N, valor).apply()

    var convNormaS: Int
        get() = prefs.getInt(CONV_NORMA_S, 0)
        set(valor) = prefs.edit().putInt(CONV_NORMA_S, valor).apply()

    /** T real en °F (true) o en °C. */
    var convTF: Boolean
        get() = prefs.getBoolean(CONV_T_F, false)
        set(valor) = prefs.edit().putBoolean(CONV_T_F, valor).apply()

    /** P real en psia (true) o en bar(a). */
    var convPPsi: Boolean
        get() = prefs.getBoolean(CONV_P_PSI, false)
        set(valor) = prefs.edit().putBoolean(CONV_P_PSI, valor).apply()
}
