package core.data.notifications

import android.app.Notification
import android.app.NotificationManager
import android.os.Bundle
import android.service.notification.NotificationListenerService.RankingMap
import core.data.testing.TEST_NOTIFICATION_KEY
import core.data.testing.TEST_SDK
import core.data.testing.createPlatformNotification
import core.data.testing.createStatusBarNotification
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class NotificationRecordMapperTest {
    @Test
    fun `maps ongoing and foreground service notifications`() {
        val actualRecords: List<NotificationRecord> = listOf(Notification.FLAG_ONGOING_EVENT, Notification.FLAG_FOREGROUND_SERVICE)
            .map { flags -> createPlatformNotification(flags = flags).toRecord() }

        assertTrue(actualRecords.all { record -> record.traits.isOngoing })
    }

    @Test
    fun `maps media-style notifications by their media session`() {
        val inputNotification: Notification = createPlatformNotification(
            extras = Bundle().apply { putParcelable(Notification.EXTRA_MEDIA_SESSION, Bundle()) }
        )

        val actualRecord: NotificationRecord = inputNotification.toRecord()

        assertTrue(actualRecord.traits.isMediaStyle)
    }

    @Test
    fun `treats a transport category without a media session as previewable`() {
        val inputNotification: Notification = createPlatformNotification().apply { category = Notification.CATEGORY_TRANSPORT }

        val actualRecord: NotificationRecord = inputNotification.toRecord()

        assertFalse(actualRecord.traits.isMediaStyle)
        assertTrue(actualRecord.traits.isPreviewable)
    }

    @Test
    fun `maps silent notifications`() {
        val inputImportances: List<Int> = listOf(NotificationManager.IMPORTANCE_MIN, NotificationManager.IMPORTANCE_LOW)

        val actualRecords: List<NotificationRecord> = inputImportances.map { importance ->
            createPlatformNotification().toRecord(importance = importance)
        }

        assertTrue(actualRecords.all { record -> record.traits.isSilent })
    }

    @Test
    fun `treats a notification that may sound or has no ranking as not silent`() {
        val inputImportances: List<Int> = listOf(
            NotificationManager.IMPORTANCE_DEFAULT,
            NotificationManager.IMPORTANCE_HIGH,
            NotificationManager.IMPORTANCE_UNSPECIFIED
        )

        val actualRecords: List<NotificationRecord> = inputImportances.map { importance ->
            createPlatformNotification().toRecord(importance = importance)
        }

        assertFalse(actualRecords.any { record -> record.traits.isSilent })
        assertTrue(actualRecords.all { record -> record.traits.isPreviewable })
    }

    @Test
    fun `keeps a known silence when the ranking has no importance`() {
        val actualRecord: NotificationRecord = createPlatformNotification().toRecord(
            importance = NotificationManager.IMPORTANCE_UNSPECIFIED,
            previousTraits = NotificationTraits(isSilent = true)
        )

        assertTrue(actualRecord.traits.isSilent)
    }

    @Test
    fun `leaves an ordinary notification without traits`() {
        val actualRecord: NotificationRecord = createPlatformNotification().toRecord()

        assertFalse(actualRecord.traits.isOngoing)
        assertFalse(actualRecord.traits.isSilent)
        assertFalse(actualRecord.traits.isMediaStyle)
        assertTrue(actualRecord.traits.isPreviewable)
    }

    @Test
    fun `treats a missing ranking map as an unknown importance`() {
        val mockRankingMap: RankingMap? = null

        val actualImportance: Int = mockRankingMap.importanceOf(key = TEST_NOTIFICATION_KEY)

        assertEquals(NotificationManager.IMPORTANCE_UNSPECIFIED, actualImportance)
    }

    @Test
    fun `treats a ranking without the notification as an unknown importance`() {
        val mockRankingMap: RankingMap = mockk()
        every { mockRankingMap.getRanking(TEST_NOTIFICATION_KEY, any()) } returns false

        val actualImportance: Int = mockRankingMap.importanceOf(key = TEST_NOTIFICATION_KEY)

        assertEquals(NotificationManager.IMPORTANCE_UNSPECIFIED, actualImportance)
    }

    private fun Notification.toRecord(
        importance: Int = NotificationManager.IMPORTANCE_DEFAULT,
        previousTraits: NotificationTraits? = null
    ): NotificationRecord = createStatusBarNotification(notification = this)
        .toNotificationRecord(importance = importance, previousTraits = previousTraits)
}
