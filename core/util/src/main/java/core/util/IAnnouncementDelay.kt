package core.util

/** How long a result stays before Rail restarts, so accessibility services can announce it first. */
interface IAnnouncementDelay {
    /** The bounded delay in milliseconds, extended by the user's accessibility settings. */
    val delayMillis: Long
}
