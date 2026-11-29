package io.github.batutamonio.gcalcu.helpers

import android.app.Activity
import io.github.batutamonio.gcalcu.databases.AppDatabase
import io.github.batutamonio.gcalcu.databases.HistorialDao
import io.github.batutamonio.gcalcu.models.Operacion
import org.fossify.commons.extensions.showErrorToast
import org.fossify.commons.helpers.ensureBackgroundThread

/**
 * Acceso al historial. Room no permite consultas en el hilo principal: todo se hace en un hilo
 * aparte, cada cambio en una transacción, y el resultado se devuelve en el hilo principal.
 */
object Historial {
    const val MAXIMO = 500

    fun cargar(activity: Activity, modo: String, grupo: String = "", callback: (List<Operacion>) -> Unit) {
        cambiar(activity, modo, grupo, {}, callback)
    }

    /** Guarda una operación, salvo que sea igual a la última. Recorta el historial a [MAXIMO]. */
    fun guardar(activity: Activity, operacion: Operacion, callback: (List<Operacion>) -> Unit) {
        cambiar(activity, operacion.modo, operacion.grupo, { dao ->
            val ultima = dao.ultima(operacion.modo, operacion.grupo)
            val repetida = ultima != null && ultima.expresion == operacion.expresion &&
                ultima.resultado == operacion.resultado && ultima.angulo == operacion.angulo &&
                ultima.datos == operacion.datos
            if (!repetida) {
                dao.insertar(operacion)
                dao.recortar(operacion.modo, operacion.grupo, MAXIMO, System.currentTimeMillis())
            }
        }, callback)
    }

    fun borrar(activity: Activity, operacion: Operacion, callback: (List<Operacion>) -> Unit) {
        cambiar(activity, operacion.modo, operacion.grupo, { it.borrar(operacion.id, System.currentTimeMillis()) }, callback)
    }

    fun borrarHistorial(activity: Activity, modo: String, grupo: String = "", callback: (List<Operacion>) -> Unit) {
        cambiar(activity, modo, grupo, { it.borrarHistorial(modo, grupo, System.currentTimeMillis()) }, callback)
    }

    fun borrarTodo(activity: Activity, callback: () -> Unit) {
        val context = activity.applicationContext
        ensureBackgroundThread {
            try {
                AppDatabase.get(context).historial().borrarTodo(System.currentTimeMillis())
            } catch (e: Exception) {
                activity.runOnUiThread { activity.showErrorToast(e) }
            }
            activity.runOnUiThread { callback() }
        }
    }

    private fun cambiar(
        activity: Activity,
        modo: String,
        grupo: String,
        operacion: (HistorialDao) -> Unit,
        callback: (List<Operacion>) -> Unit
    ) {
        val context = activity.applicationContext
        ensureBackgroundThread {
            val db = AppDatabase.get(context)
            var lista = emptyList<Operacion>()
            try {
                db.runInTransaction { operacion(db.historial()) }
                lista = db.historial().historial(modo, grupo)
            } catch (e: Exception) {
                activity.runOnUiThread { activity.showErrorToast(e) }
            }
            activity.runOnUiThread { callback(lista) }
        }
    }
}
