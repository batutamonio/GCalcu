package io.github.batutamonio.gcalcu.motor

import java.text.Normalizer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Divisas: nombres, tipos de cambio (BCE oficiales y fawazahmed0 «no oficial»), cruces por el euro,
 * periodos del gráfico y lectura de lo que se descarga. Sin nada de Android, para poder probarlo.
 */
object Divisas {
    const val NOMBRE = "Divisas"
    const val EURO = "EUR"

    /** Monedas oficiales de países o zonas (ISO 4217). Cripto, metales y códigos retirados se quedan fuera. */
    val NOMBRES: Map<String, String> = linkedMapOf(
        "EUR" to "Euro", "USD" to "Dólar estadounidense", "GBP" to "Libra esterlina", "CHF" to "Franco suizo",
        "JPY" to "Yen japonés", "CNY" to "Yuan chino", "AED" to "Dírham de los Emiratos", "AFN" to "Afgani afgano",
        "ALL" to "Lek albanés", "AMD" to "Dram armenio", "ANG" to "Florín antillano", "XCG" to "Florín del Caribe", "AOA" to "Kwanza angoleño",
        "ARS" to "Peso argentino", "AUD" to "Dólar australiano", "AWG" to "Florín arubeño", "AZN" to "Manat azerí",
        "BAM" to "Marco convertible bosnio", "BBD" to "Dólar de Barbados", "BDT" to "Taka bangladesí",
        "BHD" to "Dinar bareiní", "BIF" to "Franco burundés", "BMD" to "Dólar bermudeño",
        "BND" to "Dólar de Brunéi", "BOB" to "Boliviano", "BRL" to "Real brasileño", "BSD" to "Dólar bahameño",
        "BTN" to "Ngultrum butanés", "BWP" to "Pula de Botsuana", "BYN" to "Rublo bielorruso", "BZD" to "Dólar beliceño",
        "CAD" to "Dólar canadiense", "CDF" to "Franco congoleño", "CLP" to "Peso chileno", "COP" to "Peso colombiano",
        "CRC" to "Colón costarricense", "CUP" to "Peso cubano", "CVE" to "Escudo caboverdiano", "CZK" to "Corona checa",
        "DJF" to "Franco yibutiano", "DKK" to "Corona danesa", "DOP" to "Peso dominicano", "DZD" to "Dinar argelino",
        "EGP" to "Libra egipcia", "ERN" to "Nakfa eritreo", "ETB" to "Birr etíope", "FJD" to "Dólar fiyiano",
        "FKP" to "Libra malvinense", "GEL" to "Lari georgiano", "GHS" to "Cedi ghanés", "GIP" to "Libra de Gibraltar",
        "GMD" to "Dalasi gambiano", "GNF" to "Franco guineano", "GTQ" to "Quetzal guatemalteco", "GYD" to "Dólar guyanés",
        "HKD" to "Dólar de Hong Kong", "HNL" to "Lempira hondureño", "HTG" to "Gourde haitiano", "HUF" to "Forinto húngaro",
        "IDR" to "Rupia indonesia", "ILS" to "Nuevo séquel israelí", "INR" to "Rupia india", "IQD" to "Dinar iraquí",
        "IRR" to "Rial iraní", "ISK" to "Corona islandesa", "JMD" to "Dólar jamaicano", "JOD" to "Dinar jordano",
        "KES" to "Chelín keniano", "KGS" to "Som kirguís", "KHR" to "Riel camboyano", "KMF" to "Franco comorense",
        "KPW" to "Won norcoreano", "KRW" to "Won surcoreano", "KWD" to "Dinar kuwaití", "KYD" to "Dólar de las Caimán",
        "KZT" to "Tenge kazajo", "LAK" to "Kip laosiano", "LBP" to "Libra libanesa", "LKR" to "Rupia de Sri Lanka",
        "LRD" to "Dólar liberiano", "LSL" to "Loti de Lesoto", "LYD" to "Dinar libio", "MAD" to "Dírham marroquí",
        "MDL" to "Leu moldavo", "MGA" to "Ariary malgache", "MKD" to "Denar macedonio", "MMK" to "Kiat birmano",
        "MNT" to "Tugrik mongol", "MOP" to "Pataca de Macao", "MRU" to "Uguiya mauritana", "MUR" to "Rupia mauriciana",
        "MVR" to "Rufiya maldiva", "MWK" to "Kwacha malauí", "MXN" to "Peso mexicano", "MYR" to "Ringit malayo",
        "MZN" to "Metical mozambiqueño", "NAD" to "Dólar namibio", "NGN" to "Naira nigeriana", "NIO" to "Córdoba nicaragüense",
        "NOK" to "Corona noruega", "NPR" to "Rupia nepalí", "NZD" to "Dólar neozelandés", "OMR" to "Rial omaní",
        "PAB" to "Balboa panameño", "PEN" to "Sol peruano", "PGK" to "Kina de Papúa Nueva Guinea", "PHP" to "Peso filipino",
        "PKR" to "Rupia pakistaní", "PLN" to "Esloti polaco", "PYG" to "Guaraní paraguayo", "QAR" to "Rial catarí",
        "RON" to "Leu rumano", "RSD" to "Dinar serbio", "RUB" to "Rublo ruso", "RWF" to "Franco ruandés",
        "SAR" to "Riyal saudí", "SBD" to "Dólar de las Salomón", "SCR" to "Rupia de Seychelles", "SDG" to "Libra sudanesa",
        "SEK" to "Corona sueca", "SGD" to "Dólar de Singapur", "SHP" to "Libra de Santa Elena", "SLE" to "Leone de Sierra Leona",
        "SOS" to "Chelín somalí", "SRD" to "Dólar surinamés", "SSP" to "Libra sursudanesa", "STN" to "Dobra de Santo Tomé",
        "SYP" to "Libra siria", "SZL" to "Lilangeni suazi", "THB" to "Bat tailandés", "TJS" to "Somoni tayiko",
        "TMT" to "Manat turcomano", "TND" to "Dinar tunecino", "TOP" to "Paanga tongano", "TRY" to "Lira turca",
        "TTD" to "Dólar de Trinidad y Tobago", "TWD" to "Nuevo dólar taiwanés", "TZS" to "Chelín tanzano",
        "UAH" to "Grivna ucraniana", "UGX" to "Chelín ugandés", "UYU" to "Peso uruguayo", "UZS" to "Som uzbeko",
        "VES" to "Bolívar venezolano", "VND" to "Dong vietnamita", "VUV" to "Vatu de Vanuatu", "WST" to "Tala samoano",
        "XAF" to "Franco CFA de África Central", "XCD" to "Dólar del Caribe Oriental", "XOF" to "Franco CFA de África Occidental",
        "XPF" to "Franco CFP", "YER" to "Rial yemení", "ZAR" to "Rand sudafricano", "ZMW" to "Kwacha zambiano",
        "ZWG" to "Oro de Zimbabue"
    )

    /** Grupo «Frecuentes» del selector, en este orden. */
    val FRECUENTES = listOf("EUR", "USD", "GBP", "CHF", "JPY", "CNY")

    /** Pares de la fila Frecuentes. */
    val PARES_FRECUENTES = listOf("EUR" to "USD", "USD" to "EUR", "EUR" to "GBP", "GBP" to "EUR", "EUR" to "CHF", "EUR" to "JPY")

    fun nombre(codigo: String) = NOMBRES[codigo] ?: codigo

    // ---------- Tipos de cambio ----------

    /**
     * Tipos de cambio en unidades por 1 euro. [bce] son los oficiales del BCE; [otras], los de la
     * fuente no oficial. Una moneda que está en el BCE usa siempre su tipo oficial.
     */
    data class Tipos(
        val bce: Map<String, Double>,
        val fechaBce: String,
        val otras: Map<String, Double>,
        val fechaOtras: String
    ) {
        fun oficial(codigo: String) = codigo == EURO || codigo in bce

        fun tasa(codigo: String): Double? = when (codigo) {
            EURO -> 1.0
            else -> bce[codigo] ?: otras[codigo]
        }?.takeIf { it > 0 && !it.isInfinite() && !it.isNaN() }

        fun disponible(codigo: String) = codigo in NOMBRES && tasa(codigo) != null

        /** Monedas que se pueden elegir, en el orden de [NOMBRES]. */
        fun disponibles() = NOMBRES.keys.filter { disponible(it) }

        /** Cuántas unidades de [a] vale 1 de [de], cruzando por el euro. Null si falta alguna. */
        fun cambio(de: String, a: String): Double? {
            val td = tasa(de) ?: return null
            val ta = tasa(a) ?: return null
            return ta / td
        }

        fun convertir(de: String, a: String, cantidad: Double) = cambio(de, a)?.let { it * cantidad }

        /** El par es oficial si las dos monedas están en el BCE (o son el euro). */
        fun parOficial(de: String, a: String) = oficial(de) && oficial(a)

        /** Fecha de los tipos del par: la del BCE si es oficial; si no, la de la fuente no oficial. */
        fun fechaPar(de: String, a: String) = if (parOficial(de, a)) fechaBce else fechaOtras.ifEmpty { fechaBce }

        val vacio get() = bce.isEmpty() && otras.isEmpty()
    }

    /** «USD=1.0973;JPY=174.83» ↔ mapa. Lo que no se entiende se ignora. */
    fun aTexto(tasas: Map<String, Double>) = tasas.entries.joinToString(";") { "${it.key}=${it.value}" }

    fun deTexto(texto: String): Map<String, Double> = texto.split(";").mapNotNull { p ->
        val partes = p.split("=")
        val v = partes.getOrNull(1)?.toDoubleOrNull()
        if (partes.size == 2 && partes[0].isNotBlank() && v != null && v > 0) partes[0] to v else null
    }.toMap()

    /** XML diario del BCE: devuelve (fecha, tasas) o null si no se reconoce. */
    fun leerBce(xml: String): Pair<String, Map<String, Double>>? {
        val fecha = Regex("""time\s*=\s*['"](\d{4}-\d{2}-\d{2})['"]""").find(xml)?.groupValues?.get(1) ?: return null
        val tasas = Regex("""currency\s*=\s*['"]([A-Z]{3})['"]\s+rate\s*=\s*['"]([0-9.]+)['"]""").findAll(xml)
            .mapNotNull { m -> m.groupValues[2].toDoubleOrNull()?.takeIf { it > 0 }?.let { m.groupValues[1] to it } }
            .toMap()
        return if (tasas.isEmpty()) null else fecha to tasas
    }

    /**
     * JSON de fawazahmed0 (`{"date":"…","eur":{"usd":1.09,…}}`): devuelve (fecha, tasas) con los
     * códigos en mayúsculas y solo las monedas de [NOMBRES].
     */
    fun leerOtras(json: String): Pair<String, Map<String, Double>>? {
        val fecha = Regex(""""date"\s*:\s*"(\d{4}-\d{2}-\d{2})"""").find(json)?.groupValues?.get(1) ?: return null
        val inicio = Regex(""""eur"\s*:\s*\{""").find(json) ?: return null
        val fin = json.indexOf('}', inicio.range.last)
        if (fin < 0) return null
        val cuerpo = json.substring(inicio.range.last + 1, fin)
        val tasas = Regex(""""([a-z0-9]+)"\s*:\s*([0-9.eE+-]+)""").findAll(cuerpo)
            .mapNotNull { m ->
                val codigo = m.groupValues[1].uppercase()
                val v = m.groupValues[2].toDoubleOrNull()
                if (codigo in NOMBRES && codigo != EURO && v != null && v > 0 && !v.isInfinite()) codigo to v else null
            }.toMap()
        return if (tasas.isEmpty()) null else fecha to tasas
    }

    /**
     * CSV de la API de datos del BCE (series EXR diarias): por moneda, su lista de (fecha, tasa)
     * ordenada. Busca las columnas CURRENCY, TIME_PERIOD y OBS_VALUE por su nombre.
     */
    fun leerSerieBce(csv: String): Map<String, List<Pair<LocalDate, Double>>> {
        val lineas = csv.lineSequence().map { it.trimEnd('\r') }.filter { it.isNotBlank() }.toList()
        if (lineas.isEmpty()) return emptyMap()
        val cabecera = campos(lineas[0])
        val iMoneda = cabecera.indexOf("CURRENCY")
        val iFecha = cabecera.indexOf("TIME_PERIOD")
        val iValor = cabecera.indexOf("OBS_VALUE")
        if (iMoneda < 0 || iFecha < 0 || iValor < 0) return emptyMap()
        val res = mutableMapOf<String, MutableList<Pair<LocalDate, Double>>>()
        lineas.drop(1).forEach { l ->
            val c = campos(l)
            val fecha = runCatching { LocalDate.parse(c.getOrNull(iFecha) ?: "") }.getOrNull() ?: return@forEach
            val v = c.getOrNull(iValor)?.toDoubleOrNull()?.takeIf { it > 0 } ?: return@forEach
            res.getOrPut(c[iMoneda]) { mutableListOf() }.add(fecha to v)
        }
        return res.mapValues { (_, v) -> v.sortedBy { it.first } }
    }

    /** Separa una línea CSV respetando las comillas. */
    fun campos(linea: String): List<String> {
        val res = mutableListOf<String>()
        val sb = StringBuilder()
        var comillas = false
        var i = 0
        while (i < linea.length) {
            val ch = linea[i]
            when {
                ch == '"' && comillas && i + 1 < linea.length && linea[i + 1] == '"' -> { sb.append('"'); i++ }
                ch == '"' -> comillas = !comillas
                ch == ',' && !comillas -> { res.add(sb.toString()); sb.setLength(0) }
                else -> sb.append(ch)
            }
            i++
        }
        res.add(sb.toString())
        return res
    }

    /**
     * Serie del par a partir de las series por euro de cada moneda: solo los días en que están
     * las dos. El euro no necesita serie (vale 1).
     */
    fun cruzarSeries(
        de: String,
        a: String,
        series: Map<String, List<Pair<LocalDate, Double>>>
    ): List<Pair<LocalDate, Double>> {
        fun mapa(c: String): Map<LocalDate, Double>? = if (c == EURO) null else series[c]?.toMap()
        val md = mapa(de)
        val ma = mapa(a)
        val fechas = when {
            md == null && ma == null -> return emptyList()
            md == null -> ma!!.keys
            ma == null -> md.keys
            else -> md.keys.intersect(ma.keys)
        }
        return fechas.sorted().mapNotNull { f ->
            val td = if (de == EURO) 1.0 else md!![f]
            val ta = if (a == EURO) 1.0 else ma!![f]
            if (td == null || ta == null) null else f to ta / td
        }
    }

    // ---------- Periodos del gráfico ----------

    enum class Periodo(val etiqueta: String) {
        A2("2a"), A1("1a"), M6("6m"), M3("3m"), D30("30d"), MES("1m"), D7("7d"), SEMANA("1sem"), D1("1d");

        /**
         * Primer día del periodo. 2a, 1a, 6m y 3m empiezan el día 1 del mes; 30d y 7d cuentan
         * hacia atrás desde hoy; 1m es el mes en curso y 1sem la semana en curso desde el lunes.
         * 1d no tiene inicio propio: compara el último día con el día hábil anterior.
         */
        fun inicio(hoy: LocalDate): LocalDate = when (this) {
            A2 -> hoy.minusMonths(24).withDayOfMonth(1)
            A1 -> hoy.minusMonths(12).withDayOfMonth(1)
            M6 -> hoy.minusMonths(6).withDayOfMonth(1)
            M3 -> hoy.minusMonths(3).withDayOfMonth(1)
            D30 -> hoy.minusDays(30)
            MES -> hoy.withDayOfMonth(1)
            D7 -> hoy.minusDays(7)
            SEMANA -> hoy.with(DayOfWeek.MONDAY)
            D1 -> diaHabilAnterior(hoy)
        }

        companion object {
            fun de(etiqueta: String) = values().firstOrNull { it.etiqueta == etiqueta } ?: A1
        }
    }

    fun diaHabilAnterior(dia: LocalDate): LocalDate {
        var d = dia.minusDays(1)
        while (d.dayOfWeek == DayOfWeek.SATURDAY || d.dayOfWeek == DayOfWeek.SUNDAY) d = d.minusDays(1)
        return d
    }

    /**
     * Recorta la serie al periodo. Si dentro quedan menos de dos puntos (el día 1 del mes, un lunes…),
     * añade el último anterior para que haya con qué comparar. En 1d deja solo los dos últimos.
     */
    fun recortar(serie: List<Pair<LocalDate, Double>>, periodo: Periodo, hoy: LocalDate): List<Pair<LocalDate, Double>> {
        if (serie.isEmpty()) return serie
        if (periodo == Periodo.D1) return serie.takeLast(2)
        val inicio = periodo.inicio(hoy)
        val dentro = serie.filter { !it.first.isBefore(inicio) }
        if (dentro.size >= 2) return dentro
        val antes = serie.lastOrNull { it.first.isBefore(inicio) } ?: return dentro
        return listOf(antes) + dentro
    }

    /** Desde cuándo pedir la serie al BCE: unos días antes del inicio, para tener el punto anterior. */
    fun desde(periodo: Periodo, hoy: LocalDate): LocalDate =
        if (periodo == Periodo.D1) hoy.minusDays(10) else periodo.inicio(hoy).minusDays(10)

    /** Primer día con datos fechados en la fuente no oficial. */
    val PRIMER_DIA_OTRAS: LocalDate = LocalDate.of(2024, 3, 2)

    /**
     * Fechas que pedir a la fuente no oficial: hasta [puntos] repartidas entre el inicio del periodo y
     * [ultimo] (la fecha de los tipos más recientes), sin repetir y sin pasar de [PRIMER_DIA_OTRAS].
     */
    fun muestreo(periodo: Periodo, hoy: LocalDate, ultimo: LocalDate, puntos: Int = 25): List<LocalDate> {
        if (periodo == Periodo.D1) return listOf(diaHabilAnterior(ultimo), ultimo)
        var inicio = periodo.inicio(hoy)
        if (inicio.isBefore(PRIMER_DIA_OTRAS)) inicio = PRIMER_DIA_OTRAS
        if (!inicio.isBefore(ultimo)) inicio = diaHabilAnterior(ultimo)
        val dias = ChronoUnit.DAYS.between(inicio, ultimo)
        if (dias <= 0) return listOf(ultimo)
        val n = puntos.coerceAtLeast(2)
        return (0 until n).map { i -> inicio.plusDays(Math.round(dias.toDouble() * i / (n - 1))) }.distinct()
    }

    /** Variación entre el primer y el último punto, en %. Null si no hay dos puntos. */
    fun variacion(serie: List<Pair<LocalDate, Double>>): Double? {
        if (serie.size < 2) return null
        val a = serie.first().second
        val b = serie.last().second
        return if (a == 0.0) null else (b - a) / a * 100
    }

    // ---------- Búsqueda ----------

    /** Minúsculas y sin tildes: «dólar» y «DOLAR» son lo mismo. */
    fun normalizar(texto: String): String =
        Normalizer.normalize(texto, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase().trim()

    /** ¿Coincide la moneda con lo buscado, por código o por nombre? */
    fun coincide(codigo: String, buscado: String): Boolean {
        val b = normalizar(buscado)
        if (b.isEmpty()) return true
        return normalizar(codigo).contains(b) || normalizar(nombre(codigo)).contains(b)
    }

    /** «2026-11-27» → «27/11/2026». */
    fun fechaCorta(iso: String): String {
        val p = iso.split("-")
        return if (p.size == 3) "${p[2]}/${p[1]}/${p[0]}" else iso
    }
}
