package io.github.batutamonio.gcalcu.motor

/**
 * Una unidad. [factor] pasa a la unidad base de la magnitud (m², m³, W, Pa, s, kg/s, m³/s...).
 * [sistema]: 'i' imperial, 'm' métrico, 'x' ninguno. [clase]: en Caudal másico 'm' masa y
 * 'v' volumen (en Caudales mixtos); en Presión 'g' manométrica; en Caudal volumétrico 'n' normal y 's' estándar.
 */
data class Unidad(val simbolo: String, val factor: Double, val sistema: Char, val clase: Char = ' ')

data class Magnitud(val nombre: String, val unidades: List<Unidad>, val frecuentes: List<Pair<String, String>>) {
    fun unidad(simbolo: String) = unidades.firstOrNull { it.simbolo == simbolo }

    /** Para elegir el origen: primero las imperiales. Para el destino: primero las métricas. */
    fun ordenadas(origen: Boolean): List<Unidad> {
        val primero = if (origen) 'i' else 'm'
        return unidades.filter { it.sistema == primero } + unidades.filter { it.sistema != primero }
    }
}

enum class ErrorConversion {
    SOLO_POSITIVOS, CERO_ABSOLUTO, VACIO_ABSOLUTO, FALTA_DENSIDAD, FALTA_Z, T_REAL_CERO_ABSOLUTO, FALTA_P_REAL
}

/** Norma de referencia para el caudal de gas: temperatura en K y presión en Pa. */
data class Norma(val nombre: String, val kelvin: Double, val pascales: Double, val detalle: String)

/**
 * Datos extra que necesitan algunas conversiones. [densidad] en kg/m³; [tReal] en °C o °F
 * según [tRealF]; [pReal] absoluta en bar(a) o psia según [pRealPsi]. null si falta.
 */
data class DatosConversion(
    val densidad: Double? = null,
    val normaN: Int = 0,
    val normaS: Int = 0,
    val tReal: Double? = null,
    val tRealF: Boolean = false,
    val pReal: Double? = null,
    val pRealPsi: Boolean = false,
    val z: Double? = null
)

class ConversionException(val tipo: ErrorConversion) : Exception()

object Conversion {
    const val ATM = 101325.0
    private const val PSI = 6894.757293168361
    private const val GAL = 0.003785411784
    private const val GAL_IMP = 0.00454609
    private const val FT3 = 0.028316846592
    private const val BBL = 0.158987294928
    private const val LB = 0.45359237
    private const val ANO = 31557600.0
    const val AREA = "Área"
    const val VOLUMEN = "Volumen"
    const val CAUDAL_MASICO = "Caudal másico"
    const val CAUDAL_VOLUMETRICO = "Caudal volumétrico"
    const val CAUDALES_MIXTOS = "Caudales mixtos"
    const val PRESION = "Presión"
    const val TEMPERATURA = "Temperatura"

    val NORMAS_N = listOf(
        Norma("0 °C", 273.15, ATM, "DIN 1343"),
        Norma("15 °C", 288.15, ATM, "ISO 13443"),
        Norma("20 °C", 293.15, ATM, "")
    )
    val NORMAS_S = listOf(
        Norma("60 °F", 288.7055555555556, ATM, "EE. UU., 14,696 psia"),
        Norma("68 °F", 293.15, 14.7 * PSI, "CAGI, 14,7 psia"),
        Norma("70 °F", 294.26111111111111, 14.7 * PSI, "14,7 psia")
    )

    val MAGNITUDES = listOf(
        Magnitud(
            AREA, listOf(
                Unidad("ft²", 0.09290304, 'i'), Unidad("in²", 0.00064516, 'i'), Unidad("yd²", 0.83612736, 'i'),
                Unidad("acre", 4046.8564224, 'i'), Unidad("mi²", 2589988.110336, 'i'),
                Unidad("m²", 1.0, 'm'), Unidad("cm²", 1e-4, 'm'), Unidad("mm²", 1e-6, 'm'), Unidad("ha", 1e4, 'm'), Unidad("km²", 1e6, 'm')
            ), listOf("ft²" to "m²", "acre" to "ha", "in²" to "cm²")
        ),
        Magnitud(
            VOLUMEN, listOf(
                Unidad("gal EE. UU.", GAL, 'i'), Unidad("gal imp.", GAL_IMP, 'i'), Unidad("ft³", FT3, 'i'),
                Unidad("in³", 1.6387064e-5, 'i'), Unidad("bbl", BBL, 'i'),
                Unidad("l", 0.001, 'm'), Unidad("m³", 1.0, 'm'), Unidad("ml", 1e-6, 'm')
            ), listOf("gal EE. UU." to "l", "ft³" to "m³", "bbl" to "m³")
        ),
        Magnitud(
            CAUDAL_MASICO, listOf(
                Unidad("lb/h", LB / 3600, 'i'), Unidad("lb/s", LB, 'i'), Unidad("klb/h", LB * 1000 / 3600, 'i'),
                Unidad("kg/h", 1.0 / 3600, 'm'), Unidad("kg/s", 1.0, 'm'), Unidad("t/h", 1000.0 / 3600, 'm')
            ), listOf("lb/h" to "kg/h", "klb/h" to "t/h", "lb/s" to "kg/s")
        ),
        Magnitud(
            CAUDAL_VOLUMETRICO, listOf(
                Unidad("gpm", GAL / 60, 'i'), Unidad("gpm imp.", GAL_IMP / 60, 'i'), Unidad("cfm", FT3 / 60, 'i'),
                Unidad("ft³/s", FT3, 'i'), Unidad("bbl/día", BBL / 86400, 'i'), Unidad("MGD", GAL * 1e6 / 86400, 'i'),
                Unidad("SCFM", FT3 / 60, 'i', 's'), Unidad("SCFH", FT3 / 3600, 'i', 's'), Unidad("MMSCFD", FT3 * 1e6 / 86400, 'i', 's'),
                Unidad("m³/h", 1.0 / 3600, 'm'), Unidad("m³/s", 1.0, 'm'), Unidad("m³/día", 1.0 / 86400, 'm'),
                Unidad("l/s", 0.001, 'm'), Unidad("l/min", 1.0 / 60000, 'm'), Unidad("l/h", 1.0 / 3.6e6, 'm'),
                Unidad("Nm³/h", 1.0 / 3600, 'm', 'n'), Unidad("Nm³/día", 1.0 / 86400, 'm', 'n')
            ), listOf("SCFM" to "Nm³/h", "Nm³/h" to "m³/h", "SCFM" to "cfm", "MMSCFD" to "Nm³/día", "gpm" to "m³/h", "cfm" to "m³/h")
        ),
        Magnitud(
            CAUDALES_MIXTOS, listOf(
                Unidad("lb/h", LB / 3600, 'i', 'm'), Unidad("lb/s", LB, 'i', 'm'), Unidad("klb/h", LB * 1000 / 3600, 'i', 'm'),
                Unidad("gpm", GAL / 60, 'i', 'v'), Unidad("cfm", FT3 / 60, 'i', 'v'), Unidad("bbl/día", BBL / 86400, 'i', 'v'),
                Unidad("kg/h", 1.0 / 3600, 'm', 'm'), Unidad("kg/s", 1.0, 'm', 'm'), Unidad("t/h", 1000.0 / 3600, 'm', 'm'),
                Unidad("m³/h", 1.0 / 3600, 'm', 'v'), Unidad("l/min", 1.0 / 60000, 'm', 'v'), Unidad("l/s", 0.001, 'm', 'v')
            ), listOf("gpm" to "kg/h", "gpm" to "t/h", "m³/h" to "t/h", "lb/h" to "gpm")
        ),
        Magnitud(
            "Caudal de calor", listOf(
                Unidad("BTU/h", 0.29307107017, 'i'), Unidad("MBH", 293.07107017, 'i'), Unidad("MMBTU/h", 293071.07017, 'i'),
                Unidad("ton refrig.", 3516.8528420667, 'i'),
                Unidad("kW", 1e3, 'm'), Unidad("W", 1.0, 'm'), Unidad("kcal/h", 1.163, 'm'), Unidad("MW", 1e6, 'm')
            ), listOf("BTU/h" to "kW", "MBH" to "kW", "ton refrig." to "kW")
        ),
        Magnitud(
            "Potencia", listOf(
                Unidad("hp", 745.69987158227, 'i'),
                Unidad("kW", 1e3, 'm'), Unidad("W", 1.0, 'm'), Unidad("CV", 735.49875, 'm'), Unidad("MW", 1e6, 'm')
            ), listOf("hp" to "kW", "hp" to "CV")
        ),
        Magnitud(
            PRESION, listOf(
                Unidad("psig", PSI, 'i', 'g'), Unidad("psia", PSI, 'i'), Unidad("psf", 47.88025898, 'i'),
                Unidad("inHg", 3386.389, 'i'), Unidad("inH₂O", 249.08891, 'i'),
                Unidad("barg", 1e5, 'm', 'g'), Unidad("bar(a)", 1e5, 'm'), Unidad("mbar", 100.0, 'm'),
                Unidad("kPa", 1e3, 'm'), Unidad("MPa", 1e6, 'm'), Unidad("Pa", 1.0, 'm'),
                Unidad("kgf/cm²", 98066.5, 'm'), Unidad("mmHg", 133.322387415, 'm'), Unidad("atm", ATM, 'm')
            ), listOf("psig" to "barg", "psia" to "bar(a)", "psig" to "bar(a)", "inH₂O" to "mbar")
        ),
        Magnitud(
            TEMPERATURA, listOf(
                Unidad("°F", 0.0, 'i'), Unidad("°R", 0.0, 'i'), Unidad("°C", 0.0, 'm'), Unidad("K", 0.0, 'm')
            ), listOf("°F" to "°C", "°R" to "K")
        ),
        Magnitud(
            "Longitud", listOf(
                Unidad("in", 0.0254, 'i'), Unidad("ft", 0.3048, 'i'), Unidad("yd", 0.9144, 'i'), Unidad("mi", 1609.344, 'i'),
                Unidad("mm", 0.001, 'm'), Unidad("cm", 0.01, 'm'), Unidad("m", 1.0, 'm'), Unidad("km", 1000.0, 'm')
            ), listOf("in" to "mm", "ft" to "m", "mi" to "km")
        ),
        Magnitud(
            "Masa", listOf(
                Unidad("lb", LB, 'i'), Unidad("oz", 0.028349523125, 'i'), Unidad("ton corta", 907.18474, 'i'),
                Unidad("kg", 1.0, 'm'), Unidad("g", 0.001, 'm'), Unidad("t", 1000.0, 'm')
            ), listOf("lb" to "kg", "oz" to "g")
        ),
        Magnitud(
            "Velocidad", listOf(
                Unidad("mph", 0.44704, 'i'), Unidad("ft/s", 0.3048, 'i'), Unidad("nudo", 1852.0 / 3600, 'i'),
                Unidad("km/h", 1 / 3.6, 'm'), Unidad("m/s", 1.0, 'm')
            ), listOf("mph" to "km/h", "ft/s" to "m/s")
        ),
        Magnitud(
            "Energía", listOf(
                Unidad("BTU", 1055.05585262, 'i'), Unidad("therm", 105505585.262, 'i'), Unidad("ft·lbf", 1.3558179483, 'i'),
                Unidad("kJ", 1e3, 'm'), Unidad("J", 1.0, 'm'), Unidad("kWh", 3.6e6, 'm'), Unidad("kcal", 4184.0, 'm'), Unidad("MJ", 1e6, 'm')
            ), listOf("BTU" to "kJ", "therm" to "kWh")
        ),
        Magnitud(
            "Tiempo", listOf(
                Unidad("ns", 1e-9, 'x'), Unidad("µs", 1e-6, 'x'), Unidad("ms", 0.001, 'x'), Unidad("s", 1.0, 'x'),
                Unidad("min", 60.0, 'x'), Unidad("h", 3600.0, 'x'), Unidad("día", 86400.0, 'x'), Unidad("semana", 604800.0, 'x'),
                Unidad("quincena", 1296000.0, 'x'), Unidad("mes", ANO / 12, 'x'), Unidad("bimestre", ANO / 6, 'x'),
                Unidad("trimestre", ANO / 4, 'x'), Unidad("cuatrimestre", ANO / 3, 'x'), Unidad("semestre", ANO / 2, 'x'),
                Unidad("año", ANO, 'x'), Unidad("década", ANO * 10, 'x'), Unidad("siglo", ANO * 100, 'x'), Unidad("milenio", ANO * 1000, 'x')
            ), listOf("h" to "min", "día" to "h", "año" to "día", "semestre" to "mes")
        )
    )

    fun magnitud(nombre: String) = MAGNITUDES.firstOrNull { it.nombre == nombre } ?: MAGNITUDES[0]

    /** Si la conversión necesita la densidad (Caudales mixtos: de masa a volumen o al revés). */
    fun necesitaDensidad(m: Magnitud, de: Unidad, a: Unidad) = m.nombre == CAUDALES_MIXTOS && de.clase != a.clase

    /** Caudales mixtos: el destino siempre es del otro tipo que el origen (masa ↔ volumen). */
    fun destinosPosibles(m: Magnitud, de: Unidad): List<Unidad> {
        val todas = m.ordenadas(origen = false)
        return if (m.nombre == CAUDALES_MIXTOS) todas.filter { it.clase != de.clase } else todas
    }

    /** Qué condiciones del gas cuentan: normas de Nm³, de SCF y condiciones reales. */
    data class UsoCondiciones(val normal: Boolean, val estandar: Boolean, val real: Boolean)

    fun usoCondiciones(m: Magnitud, de: Unidad, a: Unidad): UsoCondiciones {
        if (m.nombre != CAUDAL_VOLUMETRICO || de.clase == a.clase) return UsoCondiciones(false, false, false)
        val clases = setOf(de.clase, a.clase)
        return UsoCondiciones('n' in clases, 's' in clases, ' ' in clases)
    }

    /** Convierte [x] de [de] a [a]. Lanza [ConversionException] si no se puede. */
    fun convertir(m: Magnitud, de: Unidad, a: Unidad, x: Double, datos: DatosConversion = DatosConversion()): Double {
        if (m.nombre == TEMPERATURA) return temperatura(de.simbolo, a.simbolo, x)
        val manometrica = m.nombre == PRESION && de.clase == 'g'
        if (x < 0 && !manometrica) throw ConversionException(ErrorConversion.SOLO_POSITIVOS)
        if (m.nombre == PRESION) {
            val absoluta = x * de.factor + if (de.clase == 'g') ATM else 0.0
            if (absoluta < 0) throw ConversionException(ErrorConversion.VACIO_ABSOLUTO)
            return (absoluta - if (a.clase == 'g') ATM else 0.0) / a.factor
        }
        if (m.nombre == CAUDAL_VOLUMETRICO && de.clase != a.clase) {
            val (t1, p1, z1) = condiciones(de, datos)
            val (t2, p2, z2) = condiciones(a, datos)
            return x * de.factor * (p1 / (z1 * t1)) * (z2 * t2 / p2) / a.factor
        }
        var base = x * de.factor
        if (necesitaDensidad(m, de, a)) {
            val rho = datos.densidad
            if (rho == null || rho <= 0) throw ConversionException(ErrorConversion.FALTA_DENSIDAD)
            base = if (de.clase == 'm') base / rho else base * rho
        }
        return base / a.factor
    }

    /** Temperatura (K), presión (Pa) y Z de una unidad de caudal volumétrico. */
    private fun condiciones(u: Unidad, d: DatosConversion): Triple<Double, Double, Double> {
        return when (u.clase) {
            'n' -> NORMAS_N[d.normaN.coerceIn(0, 2)].let { Triple(it.kelvin, it.pascales, 1.0) }
            's' -> NORMAS_S[d.normaS.coerceIn(0, 2)].let { Triple(it.kelvin, it.pascales, 1.0) }
            else -> {
                val z = d.z
                if (z == null || z <= 0) throw ConversionException(ErrorConversion.FALTA_Z)
                val t = d.tReal ?: throw ConversionException(ErrorConversion.T_REAL_CERO_ABSOLUTO)
                val kelvin = if (d.tRealF) (t - 32) * 5 / 9 + 273.15 else t + 273.15
                if (kelvin <= 0) throw ConversionException(ErrorConversion.T_REAL_CERO_ABSOLUTO)
                val p = d.pReal ?: throw ConversionException(ErrorConversion.FALTA_P_REAL)
                val pa = if (d.pRealPsi) p * PSI else p * 1e5
                if (pa <= 0) throw ConversionException(ErrorConversion.FALTA_P_REAL)
                Triple(kelvin, pa, z)
            }
        }
    }

    private fun temperatura(de: String, a: String, x: Double): Double {
        val k = when (de) {
            "°C" -> x + 273.15
            "°F" -> (x - 32) * 5 / 9 + 273.15
            "°R" -> x * 5 / 9
            else -> x
        }
        // Un poco de margen para que −273,15 °C o −459,67 °F den 0 K y no error por redondeo
        if (k < -1e-9) throw ConversionException(ErrorConversion.CERO_ABSOLUTO)
        val kelvin = k.coerceAtLeast(0.0)
        return when (a) {
            "°C" -> kelvin - 273.15
            "°F" -> (kelvin - 273.15) * 9 / 5 + 32
            "°R" -> kelvin * 9 / 5
            else -> kelvin
        }
    }
}
