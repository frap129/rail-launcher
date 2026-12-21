package core.data.testing

import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job

/**
 * A dispatcher that can hold dispatch tasks or cancel a [cancelJobAfterDispatch] after the first
 * dispatch that leaves [isReadyToCancel] true.
 */
class ControlledDispatcher(private val delegate: CoroutineDispatcher) : CoroutineDispatcher() {
    var cancelJobAfterDispatch: Job? = null
    var isReadyToCancel: () -> Boolean = { true }
    private var isPaused: Boolean = false
    private val pausedTasks: MutableList<PausedTask> = mutableListOf()

    fun pause() {
        isPaused = true
    }

    fun resume() {
        isPaused = false
        pausedTasks.toList().forEach { task: PausedTask -> delegate.dispatch(task.context, task.block) }
        pausedTasks.clear()
    }

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        if (isPaused) {
            pausedTasks += PausedTask(context = context, block = block)
            return
        }
        delegate.dispatch(context) {
            block.run()
            cancelReadyJob()
        }
    }

    private fun cancelReadyJob() {
        val jobToCancel: Job = cancelJobAfterDispatch?.takeIf { isReadyToCancel() } ?: return
        cancelJobAfterDispatch = null
        jobToCancel.cancel()
    }

    private class PausedTask(val context: CoroutineContext, val block: Runnable)
}
