package core.data.widgets

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import core.data.room.BooleanColumnDefault

@Entity(tableName = "widget_places", indices = [Index("owner_key")])
data class WidgetPlaceRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val position: Int,
    @ColumnInfo(name = "height_dp") val heightDp: Int? = null,
    @ColumnInfo(name = "current_page", defaultValue = "0") val currentPage: Int = 0,
    @ColumnInfo(name = "owner_key") val ownerKey: String? = null
)

@Entity(
    tableName = WidgetRecord.TABLE_NAME,
    foreignKeys = [
        ForeignKey(
            entity = WidgetPlaceRecord::class,
            parentColumns = ["id"],
            childColumns = ["place_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("place_id")]
)
data class WidgetRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "place_id") val placeId: Long,
    @ColumnInfo(name = "page_position") val pagePosition: Int,
    val kind: WidgetKind,
    @ColumnInfo(name = "app_widget_id") val appWidgetId: Int? = null,
    val provider: String? = null,
    @ColumnInfo(name = "profile_serial") val profileSerial: Long? = null,
    /** Whether a restored App Widget still has to run its configuration activity before it can render. */
    @ColumnInfo(name = COLUMN_NEEDS_CONFIGURATION, defaultValue = BooleanColumnDefault.FALSE) val needsConfiguration: Boolean = false,
    /** Whether a restored App Widget's allocated system id is not bound until the user allows it. */
    @ColumnInfo(name = COLUMN_NEEDS_BINDING, defaultValue = BooleanColumnDefault.FALSE) val needsBinding: Boolean = false,
    @ColumnInfo(name = "extends_under_rail", defaultValue = BooleanColumnDefault.FALSE) val extendsUnderRail: Boolean = false,
    @ColumnInfo(name = "default_height_dp") val defaultHeightDp: Int? = null
) {
    companion object {
        const val TABLE_NAME: String = "widgets"
        const val COLUMN_NEEDS_CONFIGURATION: String = "needs_configuration"
        const val COLUMN_NEEDS_BINDING: String = "needs_binding"
    }
}

enum class WidgetKind {
    HEADER,
    APP_WIDGET,

    /** A value written by a newer schema that this build does not understand. */
    UNKNOWN
}
