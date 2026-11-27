package com.drmusic.player.data.stats

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

/** Tiempo escuchado: total y repartido por día de la semana × hora (7 × 24 casilleros, en segundos). */
data class ListeningStats(val totalMs: Long, val sinceMs: Long, val histogram: LongArray) {
    /** Segundos por hora del día (0..23), sumando todos los días. */
    val byHour: LongArray get() = LongArray(24) { h -> (0 until 7).sumOf { d -> histogram[d * 24 + h] } }

    /** Segundos por día de la semana (0 = domingo … 6 = sábado). */
    val byDay: LongArray get() = LongArray(7) { d -> (0 until 24).sumOf { h -> histogram[d * 24 + h] } }

    val favoriteHour: Int? get() = byHour.indices.maxByOrNull { byHour[it] }?.takeIf { byHour[it] > 0 }
    val favoriteDay: Int? get() = byDay.indices.maxByOrNull { byDay[it] }?.takeIf { byDay[it] > 0 }

    companion object {
        const val BUCKETS = 7 * 24
        fun bucketOf(timeMs: Long): Int {
            val c = Calendar.getInstance().apply { timeInMillis = timeMs }
            return (c.get(Calendar.DAY_OF_WEEK) - 1) * 24 + c.get(Calendar.HOUR_OF_DAY)
        }
        fun parse(csv: String?): LongArray {
            val parts = csv?.split(',')?.mapNotNull { it.toLongOrNull() }.orEmpty()
            return LongArray(BUCKETS) { parts.getOrElse(it) { 0L } }
        }
    }
}

/**
 * Acumula el tiempo escuchado en memoria y lo guarda en DataStore de a tandas
 * (no en cada segundo), para no gastar batería ni escribir de más.
 */
@Singleton
class ListeningStatsRepository @Inject constructor(private val store: DataStore<Preferences>) {

    private object K {
        val TOTAL = longPreferencesKey("stats_total_ms")
        val SINCE = longPreferencesKey("stats_since")
        val HIST = stringPreferencesKey("stats_histogram")
    }

    private val pending = LongArray(ListeningStats.BUCKETS)
    private var pendingTotal = 0L

    val stats: Flow<ListeningStats> = store.data.map { p ->
        ListeningStats(p[K.TOTAL] ?: 0L, p[K.SINCE] ?: 0L, ListeningStats.parse(p[K.HIST]))
    }

    /** Suma [ms] escuchados en el momento [now]. Barato: solo memoria. */
    @Synchronized
    fun add(ms: Long, now: Long = System.currentTimeMillis()) {
        if (ms <= 0) return
        pending[ListeningStats.bucketOf(now)] += ms
        pendingTotal += ms
    }

    /** Escribe lo acumulado. */
    suspend fun flush() {
        val (snapshot, total) = synchronized(this) {
            if (pendingTotal == 0L) return
            val copy = pending.copyOf()
            pending.fill(0); val t = pendingTotal; pendingTotal = 0
            copy to t
        }
        store.edit { p ->
            val hist = ListeningStats.parse(p[K.HIST])
            for (i in hist.indices) hist[i] += snapshot[i] / 1000
            p[K.HIST] = hist.joinToString(",")
            p[K.TOTAL] = (p[K.TOTAL] ?: 0L) + total
            if (p[K.SINCE] == null) p[K.SINCE] = System.currentTimeMillis()
        }
    }

    suspend fun reset() = store.edit { it.remove(K.TOTAL); it.remove(K.HIST); it.remove(K.SINCE) }
}
