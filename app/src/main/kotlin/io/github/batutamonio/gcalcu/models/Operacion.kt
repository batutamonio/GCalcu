package io.github.batutamonio.gcalcu.models

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * Una fila del historial. Cada modo tiene el suyo ([modo]) y en Conversión cada magnitud
 * el suyo ([grupo]). Al borrar no se quita la fila: se marca [borrada] y se actualiza [modificada].
 */
@Entity(
    tableName = "operaciones",
    indices = [Index(value = ["modo", "grupo", "borrada", "creada"]), Index(value = ["uuid"], unique = true)]
)
data class Operacion(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val modo: String,
    val grupo: String = "",
    val expresion: String,
    val resultado: String,
    /** Solo en Científica: «GRA» o «RAD». */
    val angulo: String? = null,
    /** Solo en Conversión: densidad o condiciones del gas usadas, como «clave=valor;...». Desde la versión 2 de la base de datos. */
    val datos: String? = null,
    val creada: Long = System.currentTimeMillis(),
    val modificada: Long = creada,
    @ColumnInfo(defaultValue = "0") val borrada: Boolean = false
)

const val MODO_SIMPLE = "simple"
const val MODO_CIENTIFICA = "cientifica"
const val MODO_CONVERSION = "conversion"
const val ANGULO_GRA = "GRA"
const val ANGULO_RAD = "RAD"
