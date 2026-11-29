package io.github.batutamonio.gcalcu.helpers

import android.os.Handler
import android.os.Looper
import io.github.batutamonio.gcalcu.motor.Divisas
import io.github.batutamonio.gcalcu.motor.Divisas.Periodo
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Descarga de tipos de cambio y de las series del gráfico. Todo en hilos de fondo; las respuestas
 * vuelven al hilo principal. Los tipos se guardan en Config; las series no se guardan.
 */
object RepoDivisas {
    private const val URL_BCE = "https://www.ecb.europa.eu/stats/eurofxref/eurofxref-daily.xml"
    private const val URL_SERIE_BCE = "https://data-api.ecb.europa.eu/service/data/EXR/D.%s.EUR.SP00.A?startPeriod=%s&format=csvdata"
    private val URLS_OTRAS = listOf(
        "https://cdn.jsdelivr.net/npm/@fawazahmed0/currency-api@%s/v1/currencies/eur.json",
        "https://%s.currency-api.pages.dev/v1/currencies/eur.json"
    )

    /** Cada cuánto se actualizan solos los tipos al entrar en Divisas. */
    const val CADUCIDAD_MS = 24 * 60 * 60 * 1000L

    private val principal = Handler(Looper.getMainLooper())
    private val hilos = Executors.newFixedThreadPool(4)

    @Volatile
    var actualizando = false
        private set

    fun cargar(config: Config) = Divisas.Tipos(
        Divisas.deTexto(config.divBce), config.divFechaBce,
        Divisas.deTexto(config.divOtras), config.divFechaOtras
    )

    fun caducados(config: Config) = System.currentTimeMillis() - config.divDescarga > CADUCIDAD_MS

    /**
     * Descarga las dos fuentes. Lo que llegue bien se guarda; lo que falle conserva los tipos
     * anteriores. [alTerminar] recibe los tipos resultantes y si todo fue bien.
     */
    fun actualizar(config: Config, alTerminar: (Divisas.Tipos, Boolean) -> Unit) {
        if (actualizando) return
        actualizando = true
        hilos.execute {
            val bce = runCatching { Divisas.leerBce(descargar(URL_BCE)) }.getOrNull()
            val otras = URLS_OTRAS.firstNotNullOfOrNull { u ->
                runCatching { Divisas.leerOtras(descargar(u.format("latest"))) }.getOrNull()
            }
            principal.post {
                if (bce != null) {
                    config.divBce = Divisas.aTexto(bce.second)
                    config.divFechaBce = bce.first
                }
                if (otras != null) {
                    config.divOtras = Divisas.aTexto(otras.second)
                    config.divFechaOtras = otras.first
                }
                config.divFalloBce = bce == null
                config.divFalloOtras = otras == null
                if (bce != null || otras != null) config.divDescarga = System.currentTimeMillis()
                actualizando = false
                alTerminar(cargar(config), bce != null && otras != null)
            }
        }
    }

    /**
     * Serie del par para el periodo. Si las dos monedas están en el BCE, una sola petición con la
     * serie diaria; si no, ~25 fechas de la fuente no oficial. [alTerminar] recibe null si falló.
     */
    fun serie(
        tipos: Divisas.Tipos,
        de: String,
        a: String,
        periodo: Periodo,
        alTerminar: (List<Pair<LocalDate, Double>>?) -> Unit
    ) {
        val hoy = LocalDate.now()
        hilos.execute {
            val res = runCatching {
                if (tipos.parOficial(de, a)) serieBce(de, a, periodo, hoy) else serieOtras(tipos, de, a, periodo, hoy)
            }.getOrNull()?.let { Divisas.recortar(it, periodo, hoy) }
            principal.post { alTerminar(res?.takeIf { it.isNotEmpty() }) }
        }
    }

    private fun serieBce(de: String, a: String, periodo: Periodo, hoy: LocalDate): List<Pair<LocalDate, Double>> {
        val monedas = listOf(de, a).filter { it != Divisas.EURO }.joinToString("+")
        val csv = descargar(URL_SERIE_BCE.format(monedas, Divisas.desde(periodo, hoy)))
        return Divisas.cruzarSeries(de, a, Divisas.leerSerieBce(csv))
    }

    private fun serieOtras(tipos: Divisas.Tipos, de: String, a: String, periodo: Periodo, hoy: LocalDate): List<Pair<LocalDate, Double>> {
        val ultimo = runCatching { LocalDate.parse(tipos.fechaOtras) }.getOrNull() ?: hoy
        val fechas = Divisas.muestreo(periodo, hoy, ultimo)
        // Las fechas se piden a la vez (en otro grupo de hilos, para no bloquear este)
        val grupo = Executors.newFixedThreadPool(5)
        try {
            val tareas = fechas.map { f ->
                grupo.submit(Callable {
                    val datos = URLS_OTRAS.firstNotNullOfOrNull { u ->
                        runCatching { Divisas.leerOtras(descargar(u.format(f.toString()))) }.getOrNull()
                    } ?: return@Callable null
                    // Se usa la fecha pedida; la del archivo puede ir un día por detrás
                    val mapa = datos.second
                    val td = if (de == Divisas.EURO) 1.0 else mapa[de]
                    val ta = if (a == Divisas.EURO) 1.0 else mapa[a]
                    if (td == null || ta == null) null else f to ta / td
                })
            }
            val puntos = tareas.mapNotNull { runCatching { it.get(30, TimeUnit.SECONDS) }.getOrNull() }
            if (puntos.isEmpty()) throw IOException("sin datos")
            return puntos.sortedBy { it.first }
        } finally {
            grupo.shutdownNow()
        }
    }

    private fun descargar(direccion: String): String {
        val conexion = URL(direccion).openConnection() as HttpURLConnection
        try {
            conexion.connectTimeout = 10_000
            conexion.readTimeout = 15_000
            conexion.setRequestProperty("User-Agent", "GCalcu")
            if (conexion.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${conexion.responseCode}")
            return conexion.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conexion.disconnect()
        }
    }
}
