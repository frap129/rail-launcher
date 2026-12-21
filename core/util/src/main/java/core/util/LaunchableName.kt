package core.util

/** The maximum length of a user-chosen Launchable name. */
const val MAX_LAUNCHABLE_NAME_LENGTH: Int = 40

/** [this] limited to [maxLength] UTF-16 code units without ending on a split surrogate pair. */
fun String.takeWithinLength(maxLength: Int): String {
    val taken: String = take(maxLength)
    return if (taken.lastOrNull()?.isHighSurrogate() == true) taken.dropLast(1) else taken
}
