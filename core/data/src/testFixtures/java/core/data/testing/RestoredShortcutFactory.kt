package core.data.testing

import core.data.room.dao.RestoredShortcutDao
import core.data.shortcuts.RestoredShortcutRecord
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** A mock [RestoredShortcutDao] over [keys], with marking and clearing updating it. */
fun createRestoredShortcutDaoMock(keys: MutableStateFlow<Set<String>> = MutableStateFlow(emptySet())): RestoredShortcutDao {
    val mockRestoredShortcutDao: RestoredShortcutDao = mockk()
    every { mockRestoredShortcutDao.observeKeys() } returns keys.map { current -> current.sorted() }
    coEvery { mockRestoredShortcutDao.hasMarks() } coAnswers { keys.value.isNotEmpty() }
    coEvery { mockRestoredShortcutDao.insertAll(any()) } coAnswers {
        keys.value = keys.value + firstArg<List<RestoredShortcutRecord>>().map { record -> record.key }
    }
    coEvery { mockRestoredShortcutDao.clearRestoredMarks(any()) } coAnswers {
        val clearedKeys: Set<String> = firstArg<List<String>>().toSet()
        keys.value = keys.value - clearedKeys
    }
    return mockRestoredShortcutDao
}
