package io.github.batutamonio.gcalcu.motor

/**
 * Gases y líquidos para Z y la densidad: los 21 componentes de GERG-2008, las mezclas del usuario
 * y una tabla de líquidos a 15 °C. Sin nada de Android, para poder probarlo.
 *
 * Un fluido se identifica con un texto: «C:1» (componente 1, metano), «M:Gas red» (mezcla) o
 * «L:2» (líquido 2 de la tabla) o «T:5» (corriente típica 5, ver [Corrientes]).
 */
object Gases {
    data class Componente(val nombre: String, val formula: String)

    /** En el orden de GERG-2008: el índice de la lista + 1 es el de la ecuación. */
    val COMPONENTES = listOf(
        Componente("Metano", "CH₄"), Componente("Nitrógeno", "N₂"), Componente("Dióxido de carbono", "CO₂"),
        Componente("Etano", "C₂H₆"), Componente("Propano", "C₃H₈"), Componente("Isobutano", "i-C₄H₁₀"),
        Componente("n-Butano", "n-C₄H₁₀"), Componente("Isopentano", "i-C₅H₁₂"), Componente("n-Pentano", "n-C₅H₁₂"),
        Componente("n-Hexano", "C₆H₁₄"), Componente("n-Heptano", "C₇H₁₆"), Componente("n-Octano", "C₈H₁₈"),
        Componente("n-Nonano", "C₉H₂₀"), Componente("n-Decano", "C₁₀H₂₂"), Componente("Hidrógeno", "H₂"),
        Componente("Oxígeno", "O₂"), Componente("Monóxido de carbono", "CO"), Componente("Agua", "H₂O"),
        Componente("Sulfuro de hidrógeno", "H₂S"), Componente("Helio", "He"), Componente("Argón", "Ar")
    )

    /** Líquidos con densidad típica a 15 °C (kg/m³). El agua no usa el valor: depende de T. */
    data class Liquido(val nombre: String, val densidad15: Double, val segunT: Boolean = false)

    val LIQUIDOS = listOf(
        Liquido("Agua", 999.1, segunT = true),
        Liquido("Agua de mar", 1025.0),
        Liquido("Gasóleo", 835.0),
        Liquido("Gasolina", 745.0),
        Liquido("Queroseno (Jet A-1)", 800.0),
        Liquido("Fuelóleo", 980.0),
        Liquido("GLP propano", 508.0),
        Liquido("GLP butano", 584.0),
        Liquido("Etanol", 794.0),
        Liquido("Metanol", 796.0),
        Liquido("Monoetilenglicol", 1116.0),
        Liquido("Glicerina", 1264.0),
        Liquido("Aceite hidráulico ISO VG 46", 870.0)
    )

    /**
     * Densidad del agua líquida a 1 atm, en kg/m³ (Kell, 1975), válida de 0 a 150 °C.
     * 4 °C → 999,97; 20 °C → 998,20; 100 °C → 958,35.
     */
    fun densidadAgua(tC: Double): Double {
        val t = tC
        val num = 999.83952 + 16.945176 * t - 7.9870401e-3 * t * t - 46.170461e-6 * t * t * t +
            105.56302e-9 * t * t * t * t - 280.54253e-12 * t * t * t * t * t
        return num / (1 + 16.879850e-3 * t)
    }

    // ---------- Mezclas ----------

    /** Mezcla del usuario: nombre y % molar de cada componente tal como se escribió («94,5»). */
    data class Mezcla(val nombre: String, val porcentajes: List<String>) {
        fun valores(): DoubleArray = DoubleArray(Gerg2008.NC + 1).also { v ->
            porcentajes.forEachIndexed { i, p -> if (i < Gerg2008.NC) v[i + 1] = numero(p) ?: 0.0 }
        }

        val suma get() = valores().sum()
    }

    /** «94,5» → 94.5. Vacío o raro → null. */
    fun numero(texto: String): Double? = texto.replace(".", "").replace(',', '.').replace(Calculadora.MENOS, '-').toDoubleOrNull()

    /**
     * Nombre limpio para guardar: sin saltos de línea, sin «|» (separa nombre y valores al guardar
     * las mezclas) ni «;» (separa los datos de una fila del historial), y sin espacios a los lados.
     */
    fun limpiarNombre(nombre: String) = nombre.replace('\n', ' ').replace('|', '/').replace(';', ',').replace('\t', ' ').trim()

    /** Mezclas guardadas: una por línea, «nombre|v1;v2;…;v21». */
    fun mezclasATexto(mezclas: List<Mezcla>) = mezclas.joinToString("\n") { m ->
        limpiarNombre(m.nombre) + "|" + (0 until Gerg2008.NC).joinToString(";") { m.porcentajes.getOrElse(it) { "" } }
    }

    fun mezclasDeTexto(texto: String): List<Mezcla> = texto.split("\n").mapNotNull { l ->
        val partes = l.split("|", limit = 2)
        if (partes.size != 2 || partes[0].isBlank()) return@mapNotNull null
        val p = partes[1].split(";")
        Mezcla(partes[0], List(Gerg2008.NC) { p.getOrElse(it) { "" } })
    }.distinctBy { it.nombre }

    // ---------- Cálculo ----------

    enum class Aviso { FUERA_DE_RANGO, POSIBLE_LIQUIDO, NORMALIZADA }
    enum class ErrorGas { VACIA, NEGATIVO, P_CERO, T_CERO, NO_CONVERGE }

    class GasException(val tipo: ErrorGas) : Exception()

    /** Z y densidad (kg/m³) a la T y P dadas, con los avisos y la suma original si se normalizó. */
    data class Resultado(val z: Double, val densidad: Double, val avisos: Set<Aviso>, val suma: Double)

    /**
     * Calcula con GERG-2008. [porcentajes] es el % molar de cada componente (índices 1..21);
     * si no suma 100, se normaliza y se avisa. [tK] en kelvin y [pBar] en bar absolutos.
     */
    fun calcular(porcentajes: DoubleArray, tK: Double, pBar: Double): Resultado {
        if ((1..Gerg2008.NC).any { porcentajes[it] < 0 }) throw GasException(ErrorGas.NEGATIVO)
        val suma = (1..Gerg2008.NC).sumOf { porcentajes[it] }
        if (suma <= 0) throw GasException(ErrorGas.VACIA)
        if (tK <= 0) throw GasException(ErrorGas.T_CERO)
        if (pBar <= 0) throw GasException(ErrorGas.P_CERO)
        val x = DoubleArray(Gerg2008.NC + 1) { if (it == 0) 0.0 else porcentajes[it] / suma }
        val e = try {
            Gerg2008.estado(tK, pBar * 100, x)
        } catch (ex: Gerg2008.NoConverge) {
            throw GasException(ErrorGas.NO_CONVERGE)
        }
        if (e.z.isNaN() || e.z <= 0 || e.densidad.isNaN()) throw GasException(ErrorGas.NO_CONVERGE)
        val avisos = mutableSetOf<Aviso>()
        if (tK < 90 || tK > 450 || pBar > 350) avisos.add(Aviso.FUERA_DE_RANGO)
        if (e.z < 0.3 || e.liquidoMasEstable) avisos.add(Aviso.POSIBLE_LIQUIDO)
        if (kotlin.math.abs(suma - 100) > 1e-6) avisos.add(Aviso.NORMALIZADA)
        return Resultado(e.z, e.densidad, avisos, suma)
    }

    /** Composición de un componente puro (100 %). */
    fun puro(indice: Int) = DoubleArray(Gerg2008.NC + 1).also { it[indice] = 100.0 }

    /** «C:1» → índice del componente (1..21), o null. */
    fun componente(codigo: String) = codigo.removePrefix("C:").takeIf { codigo.startsWith("C:") }?.toIntOrNull()?.takeIf { it in 1..Gerg2008.NC }

    fun mezcla(codigo: String) = codigo.removePrefix("M:").takeIf { codigo.startsWith("M:") && it.isNotEmpty() }

    fun liquido(codigo: String) = codigo.removePrefix("L:").takeIf { codigo.startsWith("L:") }?.toIntOrNull()?.let { LIQUIDOS.getOrNull(it) }

    /** Nombre para mostrar de un fluido, o null si no existe (mezcla borrada…). */
    fun nombre(codigo: String, mezclas: List<Mezcla>): String? {
        componente(codigo)?.let { return COMPONENTES[it - 1].nombre }
        liquido(codigo)?.let { return it.nombre }
        Corrientes.de(codigo)?.let { return Corrientes.nombre(it) }
        mezcla(codigo)?.let { n -> return mezclas.firstOrNull { it.nombre == n }?.nombre }
        return null
    }

    /** Corriente típica con olefinas tratadas como parafinas: Z es aproximada. */
    fun aproximada(codigo: String) = Corrientes.de(codigo)?.aproximada == true

    /** Composición en % de un gas («C:» o «M:»), o null si no es un gas o no existe. */
    fun composicion(codigo: String, mezclas: List<Mezcla>): DoubleArray? {
        componente(codigo)?.let { return puro(it) }
        Corrientes.de(codigo)?.let { return it.valores() }
        mezcla(codigo)?.let { n -> return mezclas.firstOrNull { it.nombre == n }?.valores() }
        return null
    }
}
