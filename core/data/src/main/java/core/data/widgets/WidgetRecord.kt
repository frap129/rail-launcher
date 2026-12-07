package core.data.widgets

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import core.data.room.BooleanColumnDefault

@Entity(tableName = WidgetPlaceRecord.TABLE_NAME, indices = [Index(WidgetPlaceRecord.COLUMN_OWNER_KEY)])
data class WidgetPlaceRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val position: Int,
    @ColumnInfo(name = COLUMN_HEIGHT_DP) val heightDp: Int? = null,
    @ColumnInfo(name = COLUMN_CURRENT_PAGE, defaultValue = "0") val currentPage: Int = 0,
    @ColumnInfo(name = COLUMN_OWNER_KEY) val ownerKey: String? = null
) {
    companion object {
        const val TABLE_NAME: String = "widget_places"
        const val COLUMN_ID: String = "id"
        const val COLUMN_POSITION: String = "position"
        const val COLUMN_HEIGHT_DP: String = "height_dp"
        const val COLUMN_CURRENT_PAGE: String = "current_page"
        const val COLUMN_OWNER_KEY: String = "owner_key"
    }
}

@Entity(
    tableName = WidgetRecord.TABLE_NAME,
    foreignKeys = [
        ForeignKey(
            entity = WidgetPlaceRecord::class,
            parentColumns = [WidgetPlaceRecord.COLUMN_ID],
            childColumns = [WidgetRecord.COLUMN_PLACE_ID],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(WidgetRecord.COLUMN_PLACE_ID)]
)
data class WidgetRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = COLUMN_PLACE_ID) val placeId: Long,
    @ColumnInfo(name = COLUMN_PAGE_POSITION) val pagePosition: Int,
    val kind: WidgetKind,
    @ColumnInfo(name = COLUMN_APP_WIDGET_ID) val appWidgetId: Int? = null,
    val provider: String? = null,
    @ColumnInfo(name = COLUMN_PROFILE_SERIAL) val profileSerial: Long? = null,
    /** Whether a restored App Widget still has to run its configuration activity before it can render. */
    @ColumnInfo(name = COLUMN_NEEDS_CONFIGURATION, defaultValue = BooleanColumnDefault.FALSE) val needsConfiguration: Boolean = false,
    /** Whether a restored App Widget's allocated system id is not bound until the user allows it. */
    @ColumnInfo(name = COLUMN_NEEDS_BINDING, defaultValue = BooleanColumnDefault.FALSE) val needsBinding: Boolean = false,
    @ColumnInfo(name = COLUMN_EXTENDS_UNDER_RAIL, defaultValue = BooleanColumnDefault.FALSE) val extendsUnderRail: Boolean = false,
    @ColumnInfo(name = COLUMN_DEFAULT_HEIGHT_DP) val defaultHeightDp: Int? = null
) {
    companion object {
        const val TABLE_NAME: String = "widgets"
        const val COLUMN_ID: String = "id"
        const val COLUMN_PLACE_ID: String = "place_id"
        const val COLUMN_PAGE_POSITION: String = "page_position"
        const val COLUMN_KIND: String = "kind"
        const val COLUMN_APP_WIDGET_ID: String = "app_widget_id"
        const val COLUMN_PROFILE_SERIAL: String = "profile_serial"
        const val COLUMN_NEEDS_CONFIGURATION: String = "needs_configuration"
        const val COLUMN_NEEDS_BINDING: String = "needs_binding"
        const val COLUMN_EXTENDS_UNDER_RAIL: String = "extends_under_rail"
        const val COLUMN_DEFAULT_HEIGHT_DP: String = "default_height_dp"
    }
}

enum class WidgetKind {
    HEADER,
    APP_WIDGET,

    /** A value written by a newer schema that this build does not understand. */
    UNKNOWN
}
