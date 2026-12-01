package core.data.testing

import core.data.folders.FolderRecord
import core.data.room.dao.FolderDao
import io.mockk.every
import io.mockk.mockk

/**
 * A test fixture holding [dao], a MockK [FolderDao] over [folderDao]'s Folders, whose collection
 * fails when [requestFailure] runs, counting each collection in [collections]; [awaitFailure]
 * waits for a failure to reach the collector.
 */
class FailingFolderDaoMock(folderDao: FolderDao) {
    private val failingFlow: FailingFlow<List<FolderRecord>> = FailingFlow(folderDao.observeAll())
    val dao: FolderDao = mockk()
    val collections: Int get() = failingFlow.collections

    init {
        every { dao.observeAll() } returns failingFlow.flow
    }

    suspend fun requestFailure() {
        failingFlow.requestFailure()
    }

    suspend fun awaitFailure() {
        failingFlow.awaitFailure()
    }
}
