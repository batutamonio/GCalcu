package io.github.batutamonio.gcalcu.motor

/**
 * Corrientes típicas de proceso, agrupadas por unidad (alimentación y productos), en % molar.
 * Son valores típicos de bibliografía general, no de diseño. Se identifican como «T:índice».
 * Las que llevan olefinas las aproximan por su parafina (etileno → etano…) y se marcan como
 * aproximadas. Donde solo se sabe «C₄» o «C₅», se reparte al 50 % entre iso y normal.
 */
object Corrientes {
    data class Corriente(
        val unidad: String,
        val nombre: String,
        val composicion: Map<Int, Double>,
        val aproximada: Boolean = false
    ) {
        /** % molar en índices 1..21 de GERG-2008. */
        fun valores() = DoubleArray(Gerg2008.NC + 1).also { v -> composicion.forEach { (i, x) -> v[i] += x } }
    }

    private val INDICE = mapOf(
        "CH4" to 1, "N2" to 2, "CO2" to 3, "C2" to 4, "C3" to 5, "iC4" to 6, "nC4" to 7, "iC5" to 8, "nC5" to 9,
        "C6" to 10, "C7" to 11, "C8" to 12, "C9" to 13, "C10" to 14, "H2" to 15, "O2" to 16, "CO" to 17,
        "H2O" to 18, "H2S" to 19, "He" to 20, "Ar" to 21
    )

    /** «C4» y «C5» sin más se reparten al 50 % entre iso y normal. */
    private fun c(vararg partes: Pair<String, Double>): Map<Int, Double> {
        val m = mutableMapOf<Int, Double>()
        partes.forEach { (k, v) ->
            when (k) {
                "C4" -> { m.merge(6, v / 2, Double::plus); m.merge(7, v / 2, Double::plus) }
                "C5" -> { m.merge(8, v / 2, Double::plus); m.merge(9, v / 2, Double::plus) }
                else -> m.merge(INDICE.getValue(k), v, Double::plus)
            }
        }
        return m
    }

    private val GULF_COAST = c(
        "CH4" to 96.5222, "N2" to 0.2595, "CO2" to 0.5956, "C2" to 1.8186, "C3" to 0.4596,
        "iC4" to 0.0977, "nC4" to 0.1007, "iC5" to 0.0473, "nC5" to 0.0324, "C6" to 0.0664
    )

    private fun mezclar(a: Map<Int, Double>, fa: Double, b: Map<Int, Double>, fb: Double): Map<Int, Double> {
        val m = mutableMapOf<Int, Double>()
        a.forEach { (i, x) -> m.merge(i, x * fa, Double::plus) }
        b.forEach { (i, x) -> m.merge(i, x * fb, Double::plus) }
        return m
    }

    private val ASOCIADO = c("CH4" to 70.0, "C2" to 12.0, "C3" to 8.0, "C4" to 4.5, "CO2" to 2.0, "C5" to 2.0, "N2" to 1.0, "C6" to 0.5)
    private val ACIDO_CLAUS = c("H2S" to 60.0, "CO2" to 34.0, "H2O" to 5.0, "CH4" to 1.0)
    private val H2_PSA = c("H2" to 99.9, "CH4" to 0.1)

    private const val REF = "Referencia"
    private const val PROD = "Producción de gas"
    private const val AMINAS = "Endulzamiento con aminas"
    private const val CLAUS = "Claus (azufre)"
    private const val LGN = "Recuperación de LGN (turboexpansor)"
    private const val FRAC = "Fraccionamiento"
    private const val NRU = "Rechazo de N₂ y helio"
    private const val GNL = "GNL"
    private const val HDT = "Hidrotratamiento"
    private const val HCK = "Hidrocraqueo"
    private const val CCR = "Reformado catalítico (CCR)"
    private const val SMR = "Unidad de hidrógeno (SMR + PSA)"
    private const val FCC = "FCC"
    private const val COQ = "Coquización retardada"
    private const val SIS = "Sistemas de refinería"
    private const val PETRO = "Petroquímica"
    private const val CRACKER = "Cracker de etano"
    private const val POWER = "Generación (power)"
    private const val BIO = "Biogás"
    private const val H2CO2 = "Hidrógeno y CO₂"

    val LISTA: List<Corriente> = listOf(
        Corriente(REF, "Gas natural AGA 8 Gulf Coast", GULF_COAST),
        Corriente(REF, "Gas natural + 20 % H₂", mezclar(GULF_COAST, 0.8, c("H2" to 100.0), 0.2)),
        Corriente(REF, "Aire seco", c("N2" to 78.08, "O2" to 20.95, "Ar" to 0.93, "CO2" to 0.04)),
        Corriente(REF, "Aire húmedo (15 °C, 60 % HR)", c("N2" to 77.0, "O2" to 20.65, "H2O" to 1.39, "Ar" to 0.92, "CO2" to 0.04)),

        Corriente(PROD, "Gas de pozo no asociado", c("CH4" to 94.0, "C2" to 3.0, "N2" to 1.0, "C3" to 0.8, "CO2" to 0.8, "C4" to 0.4)),
        Corriente(PROD, "Gas asociado de separador", ASOCIADO),
        Corriente(PROD, "Gas natural saturado en agua", mezclar(GULF_COAST, 0.999, c("H2O" to 100.0), 0.001)),

        Corriente(AMINAS, "Alim. gas ácido", c("CH4" to 83.0, "CO2" to 6.0, "H2S" to 5.0, "C2" to 4.0, "C3" to 1.0, "N2" to 1.0)),
        Corriente(AMINAS, "Prod. gas dulce", c("CH4" to 93.1, "C2" to 4.5, "C3" to 1.1, "N2" to 1.1, "CO2" to 0.2)),
        Corriente(AMINAS, "Prod. gas ácido a Claus", ACIDO_CLAUS),

        Corriente(CLAUS, "Alim. gas ácido de aminas", ACIDO_CLAUS),
        Corriente(CLAUS, "Prod. gas de cola", c("N2" to 60.5, "H2O" to 30.0, "CO2" to 7.0, "H2" to 1.0, "H2S" to 0.8, "CO" to 0.4, "Ar" to 0.3)),

        Corriente(LGN, "Alim. gas asociado", ASOCIADO),
        Corriente(LGN, "Prod. gas residual", c("CH4" to 95.0, "C2" to 2.5, "N2" to 1.5, "CO2" to 0.8, "C3" to 0.2)),
        Corriente(LGN, "Prod. LGN", c("C2" to 40.0, "C3" to 30.0, "C4" to 18.0, "C5" to 8.0, "C6" to 4.0)),

        Corriente(FRAC, "Etano", c("C2" to 95.0, "CH4" to 3.0, "C3" to 2.0)),
        Corriente(FRAC, "Propano comercial", c("C3" to 95.0, "C2" to 2.0, "C4" to 3.0)),
        Corriente(FRAC, "Butano comercial", c("nC4" to 70.0, "iC4" to 28.0, "C3" to 1.0, "C5" to 1.0)),

        Corriente(NRU, "Alim. gas con N₂", c("CH4" to 80.0, "N2" to 17.5, "C2" to 2.0, "He" to 0.5)),
        Corriente(NRU, "Prod. gas", c("CH4" to 95.0, "N2" to 3.0, "C2" to 2.0)),
        Corriente(NRU, "Prod. venteo de N₂", c("N2" to 98.0, "CH4" to 1.5, "He" to 0.5)),
        Corriente(NRU, "Prod. helio crudo", c("He" to 70.0, "N2" to 29.0, "CH4" to 1.0)),

        Corriente(GNL, "GNL", c("CH4" to 92.0, "C2" to 5.5, "C3" to 1.5, "C4" to 0.6, "N2" to 0.4)),
        Corriente(GNL, "Boil-off (BOG)", c("CH4" to 85.0, "N2" to 15.0)),

        Corriente(HDT, "Alim. H₂ de reposición", H2_PSA),
        Corriente(HDT, "Gas de reciclo", c("H2" to 85.0, "CH4" to 9.0, "C2" to 3.0, "C3" to 1.5, "H2S" to 1.0, "C4" to 0.5)),
        Corriente(HDT, "Prod. purga de alta presión", c("H2" to 75.0, "CH4" to 15.0, "C2" to 5.0, "C3" to 2.5, "H2S" to 1.5, "C4" to 1.0)),
        Corriente(HDT, "Prod. off-gas del stripper", c("CH4" to 25.0, "H2" to 20.0, "C2" to 15.0, "C3" to 15.0, "H2S" to 15.0, "C4" to 10.0)),

        Corriente(HCK, "Gas de reciclo", c("H2" to 88.0, "CH4" to 8.0, "C2" to 2.0, "C3" to 1.0, "H2S" to 1.0)),

        Corriente(CCR, "Prod. gas neto", c("H2" to 85.0, "CH4" to 6.0, "C2" to 4.5, "C3" to 3.0, "C4" to 1.5)),

        Corriente(SMR, "Alim. gas natural", GULF_COAST),
        Corriente(SMR, "Salida del reformador (seca)", c("H2" to 72.0, "CO" to 13.0, "CO2" to 9.0, "CH4" to 6.0)),
        Corriente(SMR, "Salida del shift (seca)", c("H2" to 75.0, "CO2" to 18.0, "CH4" to 4.0, "CO" to 3.0)),
        Corriente(SMR, "Prod. H₂ PSA", H2_PSA),
        Corriente(SMR, "Prod. off-gas PSA", c("CO2" to 45.0, "H2" to 28.0, "CH4" to 15.0, "CO" to 11.0, "N2" to 1.0)),

        Corriente(FCC, "Prod. gas seco", c("CH4" to 35.0, "C2" to 30.0, "H2" to 18.0, "N2" to 8.0, "C3" to 4.0, "CO2" to 2.0, "H2S" to 2.0, "CO" to 1.0), aproximada = true),
        Corriente(FCC, "Prod. GLP", c("C3" to 40.0, "nC4" to 40.0, "iC4" to 20.0), aproximada = true),

        Corriente(COQ, "Prod. off-gas del coquizador", c("CH4" to 50.0, "C2" to 18.0, "H2" to 15.0, "C3" to 10.0, "C4" to 4.0, "H2S" to 3.0), aproximada = true),

        Corriente(SIS, "Fuel gas", c("CH4" to 40.0, "H2" to 35.0, "C2" to 12.0, "C3" to 6.0, "C4" to 3.0, "N2" to 3.0, "CO2" to 1.0)),
        Corriente(SIS, "Gas a antorcha", c("CH4" to 45.0, "H2" to 20.0, "C2" to 10.0, "C3" to 10.0, "C4" to 7.0, "N2" to 5.0, "CO2" to 2.0, "H2S" to 1.0)),

        Corriente(PETRO, "Syngas de metanol", c("H2" to 72.0, "CO" to 16.0, "CO2" to 8.0, "CH4" to 3.0, "N2" to 1.0)),
        Corriente(PETRO, "Syngas de amoniaco (tras metanador)", c("H2" to 74.0, "N2" to 24.7, "CH4" to 1.0, "Ar" to 0.3)),
        Corriente(PETRO, "Syngas de gasificación (seco)", c("CO" to 45.0, "H2" to 40.0, "CO2" to 10.0, "CH4" to 3.0, "N2" to 2.0)),
        Corriente(PETRO, "Cracker: gas de cola de la desmetanizadora", c("CH4" to 72.0, "H2" to 27.0, "C2" to 1.0)),

        Corriente(CRACKER, "Alim. etano", c("C2" to 95.0, "CH4" to 3.0, "C3" to 2.0)),
        Corriente(CRACKER, "Gas craqueado (salida del horno, seco)", c("C2" to 55.0, "H2" to 36.0, "CH4" to 7.0, "C3" to 1.0, "C4" to 1.0), aproximada = true),
        Corriente(CRACKER, "Prod. etileno (como etano)", c("C2" to 100.0), aproximada = true),
        Corriente(CRACKER, "Prod. propileno (como propano)", c("C3" to 100.0), aproximada = true),

        Corriente(POWER, "Combustible: gas natural", GULF_COAST),
        Corriente(POWER, "Combustible: gas natural + 20 % H₂", mezclar(GULF_COAST, 0.8, c("H2" to 100.0), 0.2)),
        Corriente(POWER, "Aire de combustión (15 °C, 60 % HR)", c("N2" to 77.0, "O2" to 20.65, "H2O" to 1.39, "Ar" to 0.92, "CO2" to 0.04)),
        Corriente(POWER, "Humos de turbina de gas", c("N2" to 75.0, "O2" to 13.5, "H2O" to 7.1, "CO2" to 3.5, "Ar" to 0.9)),
        Corriente(POWER, "Humos de caldera de gas natural", c("N2" to 71.5, "H2O" to 18.0, "CO2" to 8.5, "O2" to 1.1, "Ar" to 0.9)),
        Corriente(POWER, "Gas de horno de coque", c("H2" to 57.0, "CH4" to 27.0, "CO" to 7.0, "N2" to 5.0, "CO2" to 2.0, "C2" to 2.0)),
        Corriente(POWER, "Gas de alto horno", c("N2" to 52.0, "CO" to 23.0, "CO2" to 21.0, "H2" to 4.0)),

        Corriente(BIO, "Biogás", c("CH4" to 60.0, "CO2" to 38.0, "N2" to 1.5, "O2" to 0.3, "H2S" to 0.2)),
        Corriente(BIO, "Gas de vertedero", c("CH4" to 50.0, "CO2" to 40.0, "N2" to 8.0, "O2" to 1.5, "H2S" to 0.5)),
        Corriente(BIO, "Biometano", c("CH4" to 97.0, "CO2" to 1.5, "N2" to 1.0, "O2" to 0.5)),

        Corriente(H2CO2, "H₂ de electrolizador (húmedo)", c("H2" to 99.4, "H2O" to 0.6)),
        Corriente(H2CO2, "CO₂ capturado (CCS)", c("CO2" to 99.0, "N2" to 0.5, "H2O" to 0.2, "O2" to 0.2, "Ar" to 0.1)),
        Corriente(H2CO2, "CO₂ para EOR", c("CO2" to 96.0, "N2" to 2.0, "CH4" to 1.5, "H2S" to 0.3, "Ar" to 0.2))
    )

    /** Unidades en el orden de la lista. */
    val UNIDADES get() = LISTA.map { it.unidad }.distinct()

    fun de(codigo: String) = codigo.removePrefix("T:").takeIf { codigo.startsWith("T:") }?.toIntOrNull()?.let { LISTA.getOrNull(it) }

    /** Nombre para mostrar: «Hidrotratamiento · Gas de reciclo». */
    fun nombre(c: Corriente) = "${c.unidad} · ${c.nombre}"

    /** Porcentajes como se escriben en una mezcla («96,5222»), para «Copiar a mis mezclas». */
    fun comoTextos(c: Corriente): List<String> {
        val v = c.valores()
        return (1..Gerg2008.NC).map { i ->
            if (v[i] == 0.0) "" else java.math.BigDecimal.valueOf(v[i]).round(java.math.MathContext(8)).stripTrailingZeros().toPlainString().replace('.', ',')
        }
    }
}
