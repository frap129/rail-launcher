package core.data.room.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import core.data.widgets.WidgetPlaceRecord
import core.data.widgets.WidgetRecord
import kotlinx.coroutines.flow.Flow

private const val POPUP_OWNER_KEYS_QUERY: String =
    "SELECT ${WidgetPlaceRecord.COLUMN_OWNER_KEY} FROM ${WidgetPlaceRecord.TABLE_NAME} " +
        "WHERE ${WidgetPlaceRecord.COLUMN_OWNER_KEY} IS NOT NULL"

@Dao
abstract class WidgetAreaDao : TransactionalDao {
    @Query("SELECT * FROM ${WidgetPlaceRecord.TABLE_NAME} ORDER BY ${WidgetPlaceRecord.COLUMN_POSITION}")
    abstract fun observePlaces(): Flow<List<WidgetPlaceRecord>>

    @Query(
        "SELECT * FROM ${WidgetRecord.TABLE_NAME} " +
            "ORDER BY ${WidgetRecord.COLUMN_PLACE_ID}, ${WidgetRecord.COLUMN_PAGE_POSITION}"
    )
    abstract fun observeWidgets(): Flow<List<WidgetRecord>>

    @Query(
        """
        SELECT ${WidgetRecord.TABLE_NAME}.* FROM ${WidgetRecord.TABLE_NAME}
        INNER JOIN ${WidgetPlaceRecord.TABLE_NAME}
            ON ${WidgetRecord.TABLE_NAME}.${WidgetRecord.COLUMN_PLACE_ID} = ${WidgetPlaceRecord.TABLE_NAME}.${WidgetPlaceRecord.COLUMN_ID}
        WHERE ${WidgetRecord.TABLE_NAME}.${WidgetRecord.COLUMN_KIND} = 'HEADER'
        ORDER BY ${WidgetPlaceRecord.TABLE_NAME}.${WidgetPlaceRecord.COLUMN_POSITION},
            ${WidgetRecord.TABLE_NAME}.${WidgetRecord.COLUMN_PAGE_POSITION}, ${WidgetRecord.TABLE_NAME}.${WidgetRecord.COLUMN_ID}
        """
    )
    abstract suspend fun getHeaders(): List<WidgetRecord>

    @Query(
        "SELECT ${WidgetPlaceRecord.COLUMN_POSITION} FROM ${WidgetPlaceRecord.TABLE_NAME} " +
            "WHERE ${WidgetPlaceRecord.COLUMN_ID} = :placeId"
    )
    abstract suspend fun getPlacePosition(placeId: Long): Int?

    @Query("SELECT * FROM ${WidgetPlaceRecord.TABLE_NAME} WHERE ${WidgetPlaceRecord.COLUMN_ID} = :placeId")
    abstract suspend fun getPlace(placeId: Long): WidgetPlaceRecord?

    @Query("SELECT * FROM ${WidgetPlaceRecord.TABLE_NAME} WHERE ${WidgetPlaceRecord.COLUMN_OWNER_KEY} = :ownerKey LIMIT 1")
    abstract suspend fun getPlaceForOwner(ownerKey: String): WidgetPlaceRecord?

    @Query(POPUP_OWNER_KEYS_QUERY)
    abstract fun observePopupOwnerKeys(): Flow<List<String>>

    /** The Pop-up owners of Widget places, read once so the read joins a caller's transaction. */
    @Query(POPUP_OWNER_KEYS_QUERY)
    abstract suspend fun getPopupOwnerKeys(): List<String>

    @Query(
        "SELECT ${WidgetPlaceRecord.COLUMN_ID} FROM ${WidgetPlaceRecord.TABLE_NAME} " +
            "WHERE ${WidgetPlaceRecord.COLUMN_OWNER_KEY} = :ownerKey"
    )
    abstract suspend fun placeIdsForOwner(ownerKey: String): List<Long>

    @Query("DELETE FROM ${WidgetPlaceRecord.TABLE_NAME} WHERE ${WidgetPlaceRecord.COLUMN_OWNER_KEY} = :ownerKey")
    abstract suspend fun deletePlacesForOwner(ownerKey: String)

    @Query(
        "SELECT * FROM ${WidgetPlaceRecord.TABLE_NAME} WHERE ${WidgetPlaceRecord.COLUMN_POSITION} = :position " +
            "AND ${WidgetPlaceRecord.COLUMN_OWNER_KEY} IS NULL LIMIT 1"
    )
    abstract suspend fun getPlaceAtPosition(position: Int): WidgetPlaceRecord?

    @Query(
        "UPDATE ${WidgetPlaceRecord.TABLE_NAME} SET ${WidgetPlaceRecord.COLUMN_HEIGHT_DP} = :heightDp " +
            "WHERE ${WidgetPlaceRecord.COLUMN_ID} = :placeId"
    )
    abstract suspend fun setPlaceHeight(placeId: Long, heightDp: Int?)

    @Query(
        "UPDATE ${WidgetPlaceRecord.TABLE_NAME} SET ${WidgetPlaceRecord.COLUMN_CURRENT_PAGE} = :page " +
            "WHERE ${WidgetPlaceRecord.COLUMN_ID} = :placeId"
    )
    abstract suspend fun setCurrentPage(placeId: Long, page: Int)

    @Query("SELECT * FROM ${WidgetRecord.TABLE_NAME} WHERE ${WidgetRecord.COLUMN_KIND} = 'APP_WIDGET'")
    abstract suspend fun getAppWidgets(): List<WidgetRecord>

    @Query(
        "SELECT ${WidgetRecord.COLUMN_APP_WIDGET_ID} FROM ${WidgetRecord.TABLE_NAME} " +
            "WHERE ${WidgetRecord.COLUMN_APP_WIDGET_ID} IS NOT NULL"
    )
    abstract suspend fun allAppWidgetIds(): List<Int>

    /** Forgets every App Widget id, as a Restore must, before Rail rebinds each restored Widget. */
    @Query(
        "UPDATE ${WidgetRecord.TABLE_NAME} SET ${WidgetRecord.COLUMN_APP_WIDGET_ID} = NULL, " +
            "${WidgetRecord.COLUMN_NEEDS_BINDING} = 0, ${WidgetRecord.COLUMN_NEEDS_CONFIGURATION} = 0"
    )
    abstract suspend fun clearAppWidgetIds()

    /** Stores the id a restored App Widget is bound to and whether it still needs binding or configuring. */
    @Query(
        "UPDATE ${WidgetRecord.TABLE_NAME} SET ${WidgetRecord.COLUMN_APP_WIDGET_ID} = :appWidgetId, " +
            "${WidgetRecord.COLUMN_NEEDS_BINDING} = :needsBinding, ${WidgetRecord.COLUMN_NEEDS_CONFIGURATION} = :needsConfiguration " +
            "WHERE ${WidgetRecord.COLUMN_ID} = :widgetId"
    )
    abstract suspend fun setAppWidgetId(widgetId: Long, appWidgetId: Int, needsBinding: Boolean, needsConfiguration: Boolean)

    @Query(
        "UPDATE ${WidgetRecord.TABLE_NAME} SET ${WidgetRecord.COLUMN_NEEDS_CONFIGURATION} = :needsConfiguration " +
            "WHERE ${WidgetRecord.COLUMN_ID} = :widgetId"
    )
    abstract suspend fun setNeedsConfiguration(widgetId: Long, needsConfiguration: Boolean)

    @Query("SELECT * FROM ${WidgetRecord.TABLE_NAME} WHERE ${WidgetRecord.COLUMN_ID} = :widgetId")
    abstract suspend fun getWidget(widgetId: Long): WidgetRecord?

    @Query("SELECT * FROM ${WidgetRecord.TABLE_NAME} WHERE ${WidgetRecord.COLUMN_ID} IN (:ids)")
    abstract suspend fun getWidgets(ids: List<Long>): List<WidgetRecord>

    @Query(
        "SELECT * FROM ${WidgetRecord.TABLE_NAME} WHERE ${WidgetRecord.COLUMN_PLACE_ID} = :placeId " +
            "ORDER BY ${WidgetRecord.COLUMN_PAGE_POSITION}, ${WidgetRecord.COLUMN_ID}"
    )
    abstract suspend fun getWidgetsForPlace(placeId: Long): List<WidgetRecord>

    @Insert
    abstract suspend fun insertPlace(place: WidgetPlaceRecord): Long

    @Insert
    abstract suspend fun insertWidget(widget: WidgetRecord): Long

    @Query("DELETE FROM ${WidgetRecord.TABLE_NAME} WHERE ${WidgetRecord.COLUMN_ID} IN (:ids)")
    abstract suspend fun deleteWidgets(ids: List<Long>)

    @Query(
        "DELETE FROM ${WidgetPlaceRecord.TABLE_NAME} WHERE ${WidgetPlaceRecord.COLUMN_ID} NOT IN " +
            "(SELECT DISTINCT ${WidgetRecord.COLUMN_PLACE_ID} FROM ${WidgetRecord.TABLE_NAME})"
    )
    abstract suspend fun deleteEmptyPlaces()

    @Query("DELETE FROM ${WidgetRecord.TABLE_NAME} WHERE ${WidgetRecord.COLUMN_APP_WIDGET_ID} IN (:ids)")
    abstract suspend fun deleteWidgetsByAppWidgetIds(ids: List<Int>)

    @Query(
        "UPDATE ${WidgetPlaceRecord.TABLE_NAME} SET ${WidgetPlaceRecord.COLUMN_POSITION} = ${WidgetPlaceRecord.COLUMN_POSITION} + 1 " +
            "WHERE ${WidgetPlaceRecord.COLUMN_POSITION} >= :position AND ${WidgetPlaceRecord.COLUMN_OWNER_KEY} IS NULL"
    )
    abstract suspend fun shiftPositionsFrom(position: Int)

    @Query(
        "SELECT COALESCE(MAX(${WidgetPlaceRecord.COLUMN_POSITION}), -1) FROM ${WidgetPlaceRecord.TABLE_NAME} " +
            "WHERE ${WidgetPlaceRecord.COLUMN_OWNER_KEY} IS NULL"
    )
    abstract suspend fun getMaxPlacePosition(): Int

    @Query(
        "UPDATE ${WidgetRecord.TABLE_NAME} SET ${WidgetRecord.COLUMN_EXTENDS_UNDER_RAIL} = :extendsUnderRail " +
            "WHERE ${WidgetRecord.COLUMN_ID} = :widgetId AND ${WidgetRecord.COLUMN_KIND} = 'APP_WIDGET'"
    )
    abstract suspend fun setExtendsUnderRail(widgetId: Long, extendsUnderRail: Boolean)

    @Query(
        "SELECT ${WidgetRecord.COLUMN_APP_WIDGET_ID} FROM ${WidgetRecord.TABLE_NAME} " +
            "WHERE ${WidgetRecord.COLUMN_PLACE_ID} IN (:placeIds) AND ${WidgetRecord.COLUMN_APP_WIDGET_ID} IS NOT NULL"
    )
    abstract suspend fun appWidgetIdsForPlaces(placeIds: List<Long>): List<Int>

    @Query(
        "SELECT ${WidgetRecord.COLUMN_APP_WIDGET_ID} FROM ${WidgetRecord.TABLE_NAME} " +
            "WHERE ${WidgetRecord.COLUMN_ID} IN (:widgetIds) AND ${WidgetRecord.COLUMN_APP_WIDGET_ID} IS NOT NULL"
    )
    abstract suspend fun appWidgetIdsForWidgets(widgetIds: List<Long>): List<Int>

    @Query("DELETE FROM ${WidgetPlaceRecord.TABLE_NAME} WHERE ${WidgetPlaceRecord.COLUMN_ID} IN (:placeIds)")
    abstract suspend fun deletePlaces(placeIds: List<Long>)

    @Query("SELECT ${WidgetPlaceRecord.COLUMN_ID} FROM ${WidgetPlaceRecord.TABLE_NAME} ORDER BY ${WidgetPlaceRecord.COLUMN_POSITION}")
    abstract suspend fun getPlaceIds(): List<Long>

    @Query(
        "SELECT ${WidgetPlaceRecord.COLUMN_ID} FROM ${WidgetPlaceRecord.TABLE_NAME} " +
            "WHERE ${WidgetPlaceRecord.COLUMN_OWNER_KEY} IS NULL ORDER BY ${WidgetPlaceRecord.COLUMN_POSITION}"
    )
    abstract suspend fun getWidgetAreaPlaceIds(): List<Long>

    @Query(
        "UPDATE ${WidgetPlaceRecord.TABLE_NAME} SET ${WidgetPlaceRecord.COLUMN_POSITION} = :position " +
            "WHERE ${WidgetPlaceRecord.COLUMN_ID} = :placeId"
    )
    abstract suspend fun setPlacePosition(placeId: Long, position: Int)

    @Query(
        "UPDATE ${WidgetRecord.TABLE_NAME} SET ${WidgetRecord.COLUMN_PLACE_ID} = :placeId, " +
            "${WidgetRecord.COLUMN_PAGE_POSITION} = :position WHERE ${WidgetRecord.COLUMN_ID} = :widgetId"
    )
    abstract suspend fun moveWidget(widgetId: Long, placeId: Long, position: Int)
}
