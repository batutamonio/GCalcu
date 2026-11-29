package io.github.batutamonio.gcalcu.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View
import io.github.batutamonio.gcalcu.motor.Formato
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Gráfico de línea de la evolución de un tipo de cambio: máximo y mínimo dentro del área, centrados, fechas
 * del primer y último punto abajo. Al tocar o arrastrar se ve el valor del punto más cercano.
 */
class GraficoView(context: Context, attrs: AttributeSet?) : View(context, attrs) {
    private var puntos = emptyList<Pair<LocalDate, Double>>()
    private var elegido = -1
    private val formatoFecha = DateTimeFormatter.ofPattern("dd/MM/yy")

    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)
    private fun sp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)

    private val linea = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = dp(2f); strokeJoin = Paint.Join.ROUND }
    private val relleno = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val guia = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = dp(1f) }
    private val texto = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = sp(11f) }
    private val punto = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val extremos = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = sp(11f); textAlign = Paint.Align.CENTER }

    fun colores(colorLinea: Int, colorTexto: Int, colorExtremos: Int) {
        extremos.color = colorExtremos
        linea.color = colorLinea
        punto.color = colorLinea
        relleno.color = Color.argb(50, Color.red(colorLinea), Color.green(colorLinea), Color.blue(colorLinea))
        guia.color = Color.argb(60, Color.red(colorTexto), Color.green(colorTexto), Color.blue(colorTexto))
        texto.color = Color.argb(190, Color.red(colorTexto), Color.green(colorTexto), Color.blue(colorTexto))
        invalidate()
    }

    fun ponerDatos(nuevos: List<Pair<LocalDate, Double>>) {
        puntos = nuevos
        elegido = -1
        invalidate()
    }

    private val margenIzq get() = dp(8f)
    private val margenArriba get() = sp(11f) + dp(10f)
    private val margenAbajo get() = sp(11f) + dp(8f)

    private fun x(i: Int): Float {
        val ancho = width - margenIzq - dp(8f)
        return if (puntos.size < 2) margenIzq + ancho / 2 else margenIzq + ancho * i / (puntos.size - 1)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (puntos.isEmpty()) return
        val valores = puntos.map { it.second }
        val max = valores.max()
        val min = valores.min()
        val rango = if (max - min > 0) max - min else (if (max == 0.0) 1.0 else max * 0.01)
        val alto = height - margenArriba - margenAbajo
        fun y(v: Double) = (margenArriba + alto * (1 - (v - (if (max - min > 0) min else min - rango / 2)) / rango)).toFloat()

        // Guías del máximo y el mínimo; su valor, dentro del área y centrado (el máximo bajo su línea,
        // el mínimo sobre la suya), para no chocar con las fechas de abajo
        val yMax = y(max)
        val yMin = y(min)
        val centro = margenIzq + (width - margenIzq - dp(8f)) / 2
        canvas.drawLine(margenIzq, yMax, width.toFloat(), yMax, guia)
        canvas.drawLine(margenIzq, yMin, width.toFloat(), yMin, guia)
        canvas.drawText(Formato.uno(max), centro, yMax + extremos.textSize + dp(2f), extremos)
        if (max != min) canvas.drawText(Formato.uno(min), centro, yMin - dp(4f), extremos)

        // Línea y relleno
        val camino = Path()
        puntos.forEachIndexed { i, p -> if (i == 0) camino.moveTo(x(i), y(p.second)) else camino.lineTo(x(i), y(p.second)) }
        if (puntos.size >= 2) {
            val area = Path(camino)
            area.lineTo(x(puntos.size - 1), height - margenAbajo)
            area.lineTo(x(0), height - margenAbajo)
            area.close()
            canvas.drawPath(area, relleno)
        }
        canvas.drawPath(camino, linea)
        if (puntos.size == 1) canvas.drawCircle(x(0), y(puntos[0].second), dp(3f), punto)

        // Fechas del primer y último punto
        val abajo = height - dp(2f)
        texto.textAlign = Paint.Align.LEFT
        canvas.drawText(puntos.first().first.format(formatoFecha), margenIzq, abajo, texto)
        if (puntos.size >= 2) {
            texto.textAlign = Paint.Align.RIGHT
            canvas.drawText(puntos.last().first.format(formatoFecha), width - dp(8f), abajo, texto)
        }

        // Punto tocado: marca y «fecha · valor» arriba
        if (elegido in puntos.indices) {
            val px = x(elegido)
            val p = puntos[elegido]
            canvas.drawLine(px, margenArriba, px, height - margenAbajo, guia)
            canvas.drawCircle(px, y(p.second), dp(4f), punto)
            val etiqueta = "${p.first.format(formatoFecha)} · ${Formato.uno(p.second)}"
            val anchoEtiqueta = texto.measureText(etiqueta)
            texto.textAlign = Paint.Align.LEFT
            val ex = (px - anchoEtiqueta / 2).coerceIn(margenIzq, (width - dp(8f) - anchoEtiqueta).coerceAtLeast(margenIzq))
            canvas.drawText(etiqueta, ex, texto.textSize, texto)
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (puntos.isEmpty()) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val ancho = width - margenIzq - dp(8f)
                val i = if (puntos.size < 2) 0 else Math.round((event.x - margenIzq) / ancho * (puntos.size - 1))
                elegido = i.coerceIn(0, puntos.size - 1)
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
