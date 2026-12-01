package core.data.notifications

import android.app.NotificationManager
import android.service.notification.NotificationListenerService
import android.service.notification.NotificationListenerService.Ranking
import android.service.notification.NotificationListenerService.RankingMap
import android.service.notification.StatusBarNotification
import core.data.media.RailNotificationListener
import core.data.testing.TEST_SDK
import core.data.testing.createNotificationHandle
import core.data.testing.createNotificationRecord
import core.data.testing.createPlatformNotification
import core.data.testing.createStatusBarNotification
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE, sdk = [TEST_SDK])
class INotificationListenerRelayImplTest {
    private val relay: INotificationListenerRelayImpl = INotificationListenerRelayImpl()

    @Test
    fun `re-derives a record's silence when the ranking changes`() {
        val inputKey: String = attachServiceWithActiveNotification()
        relay.post(
            record = createNotificationRecord(key = inputKey, traits = NotificationTraits(isSilent = true)),
            handle = createNotificationHandle()
        )

        relay.refreshTraits(rankingMap = createRankingMap(key = inputKey, importance = NotificationManager.IMPORTANCE_DEFAULT))

        assertEquals(NotificationTraits(), relay.record(key = inputKey)?.traits)
    }

    @Test
    fun `keeps a record's silence when the ranking has no importance for it`() {
        val inputKey: String = attachServiceWithActiveNotification()
        relay.post(
            record = createNotificationRecord(key = inputKey, traits = NotificationTraits(isSilent = true)),
            handle = createNotificationHandle()
        )

        relay.refreshTraits(rankingMap = createRankingMap(key = "other-notification", importance = NotificationManager.IMPORTANCE_DEFAULT))

        assertEquals(NotificationTraits(isSilent = true), relay.record(key = inputKey)?.traits)
    }

    private fun attachServiceWithActiveNotification(): String {
        val inputNotification: StatusBarNotification = createStatusBarNotification(notification = createPlatformNotification())
        val service: NotificationListenerService = Robolectric.buildService(RailNotificationListener::class.java).create().get()
        shadowOf(service).addActiveNotification(inputNotification)
        relay.attach(service = service)
        relay.setCollecting(collecting = true)
        return inputNotification.key
    }

    private fun createRankingMap(key: String, importance: Int): RankingMap {
        val mockRankingMap: RankingMap = mockk()
        every { mockRankingMap.getRanking(any(), any()) } answers {
            if (firstArg<String>() == key) {
                ReflectionHelpers.setField(secondArg<Ranking>(), "mImportance", importance)
                true
            } else {
                false
            }
        }
        return mockRankingMap
    }
}
