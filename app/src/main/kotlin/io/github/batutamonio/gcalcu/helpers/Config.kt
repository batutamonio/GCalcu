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

    // ---------- Divisas ----------

    /** Tipos del BCE guardados, como «USD=1.0973;JPY=174.83», y su fecha («2026-11-27»). */
    var divBce: String
        get() = prefs.getString(DIV_BCE, "") ?: ""
        set(valor) = prefs.edit().putString(DIV_BCE, valor).apply()

    var divFechaBce: String
        get() = prefs.getString(DIV_FECHA_BCE, "") ?: ""
        set(valor) = prefs.edit().putString(DIV_FECHA_BCE, valor).apply()

    /** Tipos de la fuente no oficial y su fecha. */
    var divOtras: String
        get() = prefs.getString(DIV_OTRAS, "") ?: ""
        set(valor) = prefs.edit().putString(DIV_OTRAS, valor).apply()

    var divFechaOtras: String
        get() = prefs.getString(DIV_FECHA_OTRAS, "") ?: ""
        set(valor) = prefs.edit().putString(DIV_FECHA_OTRAS, valor).apply()

    /** Cuándo se descargaron por última vez (milisegundos), aunque fuera solo una fuente. */
    var divDescarga: Long
        get() = prefs.getLong(DIV_DESCARGA, 0L)
        set(valor) = prefs.edit().putLong(DIV_DESCARGA, valor).apply()

    /** El último intento de actualizar falló en el BCE / en la fuente no oficial. */
    var divFalloBce: Boolean
        get() = prefs.getBoolean(DIV_FALLO + "bce", false)
        set(valor) = prefs.edit().putBoolean(DIV_FALLO + "bce", valor).apply()

    var divFalloOtras: Boolean
        get() = prefs.getBoolean(DIV_FALLO + "otras", false)
        set(valor) = prefs.edit().putBoolean(DIV_FALLO + "otras", valor).apply()

    /** Periodo del gráfico: «2a», «1a»… */
    var divPeriodo: String
        get() = prefs.getString(DIV_PERIODO, "1a") ?: "1a"
        set(valor) = prefs.edit().putString(DIV_PERIODO, valor).apply()

    // ---------- Gases ----------

    /** Gas con que se calcula Z en Caudal volumétrico («C:1», «M:nombre»); vacío si Z se escribe a mano. */
    var convGasZ: String
        get() = prefs.getString(CONV_GAS_Z, "") ?: ""
        set(valor) = prefs.edit().putString(CONV_GAS_Z, valor).apply()

    /** Fluido de la densidad en Caudales mixtos («L:2», «C:1», «M:nombre»); vacío si es a mano. */
    var convFluido: String
        get() = prefs.getString(CONV_FLUIDO, "") ?: ""
        set(valor) = prefs.edit().putString(CONV_FLUIDO, valor).apply()

    /** Mezclas guardadas (ver Gases.mezclasATexto). */
    var mezclas: String
        get() = prefs.getString(MEZCLAS, "") ?: ""
        set(valor) = prefs.edit().putString(MEZCLAS, valor).apply()

    /** Mezcla recién guardada que hay que elegir al volver: «z|M:nombre» o «densidad|M:nombre». */
    var gasPendiente: String
        get() = prefs.getString(GAS_PENDIENTE, "") ?: ""
        set(valor) = prefs.edit().putString(GAS_PENDIENTE, valor).apply()
}
