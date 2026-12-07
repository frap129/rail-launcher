package core.data.backup

/** Stages a Restored setup and swaps it into the live one, or rolls back. */
interface IRestoreSetupSwapper {
    /** Creates the staging directories a Restore writes into before it replaces anything live. */
    fun createStaging(): RestoreStaging

    /** Migrates the staged database, journals the prepared swap, then replaces the live database and directories. */
    suspend fun swapIn(staging: RestoreStaging, expectedSchemaVersion: Int)
}
