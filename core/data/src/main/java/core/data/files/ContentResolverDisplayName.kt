package core.data.files

import android.content.ContentResolver
import android.database.Cursor
import android.net.Uri
import android.os.CancellationSignal
import android.provider.OpenableColumns

/** The provider's display name for [uri], or null when it reports none. */
internal fun ContentResolver.queryDisplayName(uri: Uri, cancellationSignal: CancellationSignal? = null): String? =
    query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null, cancellationSignal)?.use { cursor: Cursor ->
        if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
    }
