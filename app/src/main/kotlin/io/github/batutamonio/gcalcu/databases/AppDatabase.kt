package io.github.batutamonio.gcalcu.databases

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import io.github.batutamonio.gcalcu.models.Operacion

@Dao
interface HistorialDao {
    @Query("SELECT * FROM operaciones WHERE modo = :modo AND grupo = :grupo AND borrada = 0 ORDER BY creada DESC, id DESC")
    fun historial(modo: String, grupo: String): List<Operacion>

    @Query("SELECT * FROM operaciones WHERE modo = :modo AND grupo = :grupo AND borrada = 0 ORDER BY creada DESC, id DESC LIMIT 1")
    fun ultima(modo: String, grupo: String): Operacion?

    @Insert
    fun insertar(operacion: Operacion): Long

    @Query("UPDATE operaciones SET borrada = 1, modificada = :ahora WHERE id = :id")
    fun borrar(id: Long, ahora: Long)

    @Query("UPDATE operaciones SET borrada = 1, modificada = :ahora WHERE modo = :modo AND grupo = :grupo AND borrada = 0")
    fun borrarHistorial(modo: String, grupo: String, ahora: Long)

    @Query("UPDATE operaciones SET borrada = 1, modificada = :ahora WHERE borrada = 0")
    fun borrarTodo(ahora: Long)

    /** Deja solo las [maximo] más recientes del historial. */
    @Query(
        "UPDATE operaciones SET borrada = 1, modificada = :ahora WHERE modo = :modo AND grupo = :grupo AND borrada = 0 " +
            "AND id NOT IN (SELECT id FROM operaciones WHERE modo = :modo AND grupo = :grupo AND borrada = 0 " +
            "ORDER BY creada DESC, id DESC LIMIT :maximo)"
    )
    fun recortar(modo: String, grupo: String, maximo: Int, ahora: Long)
}

/**
 * Base de datos de la app. Versión 1.
 * Cada cambio en las tablas debe subir [version] y añadir su Migration en [MIGRACIONES].
 * Nunca usar fallbackToDestructiveMigration: borraría los datos del usuario.
 */
@Database(entities = [Operacion::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun historial(): HistorialDao

    companion object {
        private val MIGRACIONES = arrayOf<androidx.room.migration.Migration>()

        @Volatile
        private var instancia: AppDatabase? = null

        fun get(context: Context): AppDatabase {
            return instancia ?: synchronized(this) {
                instancia ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "gcalcu.db")
                    .addMigrations(*MIGRACIONES)
                    .build()
                    .also { instancia = it }
            }
        }
    }
}
