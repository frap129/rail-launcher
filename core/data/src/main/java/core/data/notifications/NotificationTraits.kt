package core.data.notifications

/** How a Notification behaves in the shade, which decides whether Notification previews show it. */
data class NotificationTraits(
    /** Whether the notification belongs to an ongoing event or a foreground service. */
    val isOngoing: Boolean = false,
    /** Whether the notification's ranked importance is low or minimum, so it makes no sound. */
    val isSilent: Boolean = false,
    /** Whether the notification is media-style. */
    val isMediaStyle: Boolean = false
) {
    /** Whether Notification previews may show the notification: silent, ongoing and media-style ones are not worth reading. */
    val isPreviewable: Boolean get() = !isOngoing && !isSilent && !isMediaStyle
}
