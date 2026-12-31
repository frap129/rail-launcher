package core.data.testing

import core.data.room.dao.ShortcutPlaceholderMarkDao
import core.data.shortcuts.ShortcutKey
import core.data.shortcuts.ShortcutPlaceholderMark
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** A mock [ShortcutPlaceholderMarkDao] over [keys], with marking and clearing updating it. */
fun createShortcutPlaceholderMarkDaoMock(keys: MutableStateFlow<Set<String>> = MutableStateFlow(emptySet())): ShortcutPlaceholderMarkDao {
    val mockShortcutPlaceholderMarkDao: ShortcutPlaceholderMarkDao = mockk()
    every { mockShortcutPlaceholderMarkDao.observeKeys() } returns keys.map { current -> current.sorted() }
    coEvery { mockShortcutPlaceholderMarkDao.hasMarks() } coAnswers { keys.value.isNotEmpty() }
    coEvery { mockShortcutPlaceholderMarkDao.insertAll(any()) } coAnswers {
        keys.value = keys.value + firstArg<List<ShortcutPlaceholderMark>>().map { record -> record.key }
    }
    coEvery { mockShortcutPlaceholderMarkDao.clearMarks(any()) } coAnswers {
        val clearedKeys: Set<String> = firstArg<List<String>>().toSet()
        keys.value = keys.value - clearedKeys
    }
    coEvery { mockShortcutPlaceholderMarkDao.clearMarksWithoutStoredShortcuts(any()) } coAnswers {
        val clearedKeys: Set<String> = firstArg<List<String>>().toSet()
        keys.value = keys.value - clearedKeys
    }
    return mockShortcutPlaceholderMarkDao
}

/** A [ShortcutPlaceholderMarkDao] marking [key] as a restored Shortcut placeholder. */
fun createMarkedShortcutPlaceholderMarkDao(key: ShortcutKey): ShortcutPlaceholderMarkDao =
    createShortcutPlaceholderMarkDaoMock(MutableStateFlow(setOf(key.format())))
