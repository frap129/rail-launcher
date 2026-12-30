package core.data.room.dao

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** A DAO whose table holds one settings row with id 0. */
interface ISingleRowDao<T> {
    suspend fun getRow(): T?

    suspend fun upsert(row: T)
}

/** Applies [transform] to the stored row, or to [defaultRow] when the table is empty, and stores it. */
suspend fun <T> ISingleRowDao<T>.updateRow(defaultRow: T, transform: (T) -> T) {
    upsert(transform(getRow() ?: defaultRow))
}

/** Applies [transform] to the stored row, or to [defaultRow] when the table is empty, storing it only when it changed. */
suspend fun <T> ISingleRowDao<T>.updateRowIfChanged(defaultRow: T, transform: (T) -> T) {
    val current: T = getRow() ?: defaultRow
    val updated: T = transform(current)
    if (updated != current) {
        upsert(updated)
    }
}

/** Emits [defaultRow] while the table has no row. */
fun <T> Flow<T?>.orDefault(defaultRow: T): Flow<T> = map { row -> row ?: defaultRow }

/** Emits [transform] of the stored row, or [defaultRow] while the table has no row. */
fun <T, R> Flow<T?>.orDefault(defaultRow: R, transform: (T) -> R): Flow<R> = map { row -> row?.let(transform) ?: defaultRow }
