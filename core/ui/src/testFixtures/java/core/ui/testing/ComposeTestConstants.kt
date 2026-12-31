package core.ui.testing

/** How long Compose tests wait for asynchronous UI. */
const val UI_WAIT_TIMEOUT_MILLIS: Long = 5_000L

/** How far measured bounds may differ from the expected ones, in dp. */
const val BOUNDS_TOLERANCE_DP: Float = 0.5f

/** How many touch slops a drag travels when it must also stay inside a 56dp target. */
const val PAST_SLOP_MULTIPLE: Float = 1.5f
