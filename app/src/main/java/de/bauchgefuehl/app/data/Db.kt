package de.bauchgefuehl.app.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "entries")
data class EntryRow(@PrimaryKey val id: String, val type: String, val ts: Long, val json: String)

/** Tageswerte aus Health Connect. date = yyyy-MM-dd (lokal). */
@Entity(tableName = "health_days")
data class HealthDay(
    @PrimaryKey val date: String,
    val steps: Long? = null, val sleepMin: Int? = null, val restHr: Int? = null,
    val weight: Double? = null, val hrv: Double? = null,
    /** Verbrannte Kalorien gesamt (Grundumsatz + Aktivität) und nur Aktivität, kcal. */
    val kcalTotal: Double? = null, val kcalActive: Double? = null,
    /** Puls im Tagesschnitt und höchster Wert (Schläge/Min.). */
    val hrAvg: Int? = null, val hrMax: Int? = null,
    /** Sauerstoffsättigung SpO₂ im Schnitt und niedrigster Wert (%). */
    val spo2: Double? = null, val spo2Min: Double? = null,
    /** Höchste gemessene Körpertemperatur (°C). */
    val tempMax: Double? = null,
    /** Training (Minuten) und Atemfrequenz (Atemzüge/Min.). */
    val exerciseMin: Int? = null, val respRate: Double? = null,
    /** Nachtschlaf: eingeschlafen und aufgewacht („HH:mm“), Wachphasen zwischendurch (ab 5 Min.). */
    val sleepStart: String? = null, val sleepEnd: String? = null, val wakes: Int? = null,
    /** Blutzucker im Schnitt und höchster Wert (mg/dl), Blutdruck im Schnitt (mmHg), Achtsamkeit/Meditation (Minuten). */
    val glucose: Double? = null, val glucoseMax: Double? = null, val bpSys: Int? = null, val bpDia: Int? = null, val mindMin: Int? = null,
) {
    companion object {
        /** Neuer Abgleich [n] über gespeichertem Tag [o]: fehlende Werte aus [o] übernehmen. */
        fun merge(o: HealthDay, n: HealthDay): HealthDay {
            val sleep = n.sleepMin != null
            return n.copy(
                steps = n.steps ?: o.steps, restHr = n.restHr ?: o.restHr, weight = n.weight ?: o.weight, hrv = n.hrv ?: o.hrv,
                kcalTotal = n.kcalTotal ?: o.kcalTotal, kcalActive = n.kcalActive ?: o.kcalActive, hrAvg = n.hrAvg ?: o.hrAvg, hrMax = n.hrMax ?: o.hrMax,
                spo2 = n.spo2 ?: o.spo2, spo2Min = n.spo2Min ?: o.spo2Min, tempMax = n.tempMax ?: o.tempMax,
                exerciseMin = n.exerciseMin ?: o.exerciseMin, respRate = n.respRate ?: o.respRate,
                sleepMin = if (sleep) n.sleepMin else o.sleepMin, sleepStart = if (sleep) n.sleepStart else o.sleepStart,
                sleepEnd = if (sleep) n.sleepEnd else o.sleepEnd, wakes = if (sleep) n.wakes else o.wakes,
                glucose = n.glucose ?: o.glucose, glucoseMax = n.glucoseMax ?: o.glucoseMax, bpSys = n.bpSys ?: o.bpSys, bpDia = n.bpDia ?: o.bpDia,
                mindMin = n.mindMin ?: o.mindMin,
            )
        }
    }
}

@Dao
interface AppDao {
    @Query("SELECT * FROM entries ORDER BY ts") fun entries(): Flow<List<EntryRow>>
    @Query("SELECT * FROM entries ORDER BY ts") suspend fun entriesOnce(): List<EntryRow>
    @Upsert suspend fun put(e: EntryRow)
    @Query("DELETE FROM entries WHERE id = :id") suspend fun delete(id: String)
    @Query("SELECT * FROM health_days ORDER BY date") fun days(): Flow<List<HealthDay>>
    @Query("SELECT * FROM health_days ORDER BY date") suspend fun daysOnce(): List<HealthDay>
    @Upsert suspend fun putDays(d: List<HealthDay>)
}

@Database(entities = [EntryRow::class, HealthDay::class], version = 5, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): AppDao
    companion object {
        @Volatile private var inst: AppDb? = null
        val M1_2 = object : androidx.room.migration.Migration(1, 2) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE health_days ADD COLUMN kcalTotal REAL")
                db.execSQL("ALTER TABLE health_days ADD COLUMN kcalActive REAL")
            }
        }
        val M2_3 = object : androidx.room.migration.Migration(2, 3) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                for (c in listOf("hrAvg INTEGER", "hrMax INTEGER", "spo2 REAL", "spo2Min REAL", "tempMax REAL", "exerciseMin INTEGER", "respRate REAL"))
                    db.execSQL("ALTER TABLE health_days ADD COLUMN $c")
            }
        }
        val M3_4 = object : androidx.room.migration.Migration(3, 4) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                for (c in listOf("sleepStart TEXT", "sleepEnd TEXT", "wakes INTEGER")) db.execSQL("ALTER TABLE health_days ADD COLUMN $c")
            }
        }
        val M4_5 = object : androidx.room.migration.Migration(4, 5) {
            override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                for (c in listOf("glucose REAL", "glucoseMax REAL", "bpSys INTEGER", "bpDia INTEGER", "mindMin INTEGER")) db.execSQL("ALTER TABLE health_days ADD COLUMN $c")
            }
        }
        fun get(c: Context): AppDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(c.applicationContext, AppDb::class.java, "bauchgefuehl.db").addMigrations(M1_2, M2_3, M3_4, M4_5).build().also { inst = it }
        }
    }
}
