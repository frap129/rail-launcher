package core.util

/** Restarts Rail and identifies the temporary process that coordinates the restart. */
interface IRailProcess {
    /** Relaunches Rail through Home in a fresh process. */
    fun restartToHome()

    /** Whether this is the temporary process that coordinates Rail's restart. */
    fun isRestartHelperProcess(): Boolean
}
