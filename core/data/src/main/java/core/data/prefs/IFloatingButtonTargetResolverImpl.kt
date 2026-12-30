package core.data.prefs

import core.data.cleanup.IStoredKeyClassifier
import core.data.cleanup.StoredKeyState
import core.data.launchables.ILaunchableRepository
import core.data.launchables.isKeptKey
import core.data.launchables.model.Launchable
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

@OptIn(ExperimentalCoroutinesApi::class)
class IFloatingButtonTargetResolverImpl(
    private val launchableRepository: ILaunchableRepository,
    private val storedKeyClassifier: IStoredKeyClassifier
) : IFloatingButtonTargetResolver {
    override fun observe(settings: Flow<FloatingButtonSettings>): Flow<FloatingButtonResolution> = combine(
        settings,
        observeAction(settings = settings, slot = FloatingButtonActionSlot.Tap),
        observeAction(settings = settings, slot = FloatingButtonActionSlot.SwipeUp)
    ) { currentSettings, tap, swipeUp ->
        if (currentSettings.tapAction == tap.action && currentSettings.swipeUpAction == swipeUp.action) {
            FloatingButtonResolution(
                settings = currentSettings,
                tapTarget = tap.target,
                swipeUpTarget = swipeUp.target
            )
        } else {
            null
        }
    }.filterNotNull()

    private fun observeAction(settings: Flow<FloatingButtonSettings>, slot: FloatingButtonActionSlot): Flow<ActionResolution> = settings
        .map { current -> current.actionFor(slot = slot) }
        .distinctUntilChanged()
        .flatMapLatest { action ->
            resolve(action = action, slot = slot).map { target -> ActionResolution(action = action, target = target) }
        }

    private fun resolve(action: TapAction?, slot: FloatingButtonActionSlot): Flow<FloatingButtonTarget> = when (action) {
        is TapAction.Launchable -> resolveLaunchable(action = action)

        null, TapAction.SystemDefault -> when (slot) {
            FloatingButtonActionSlot.Tap -> reportWhenHomeReady()
            FloatingButtonActionSlot.SwipeUp -> flowOf(FloatingButtonTarget.NotLaunchable)
        }

        else -> flowOf(FloatingButtonTarget.NotLaunchable)
    }

    private fun reportWhenHomeReady(): Flow<FloatingButtonTarget> = launchableRepository.launchableState
        .map { state -> if (state.isHomeReady) FloatingButtonTarget.NotLaunchable else FloatingButtonTarget.Loading }
        .distinctUntilChanged()

    private fun resolveLaunchable(action: TapAction.Launchable): Flow<FloatingButtonTarget> {
        val key: String = action.key
        if (action.shortcutKey == null) {
            return launchableRepository.launchableState.map { state ->
                if (!state.isHomeReady) {
                    FloatingButtonTarget.Loading
                } else {
                    state.launchableFor(key = key)?.toTarget() ?: FloatingButtonTarget.Placeholder
                }
            }.distinctUntilChanged()
        }
        val stateTarget: Flow<FloatingButtonTarget?> = launchableRepository.launchableState.map { state ->
            when {
                !state.isHomeReady -> FloatingButtonTarget.Loading
                state.isKeptKey(key) -> FloatingButtonTarget.Placeholder
                else -> state.launchableFor(key = key)?.toTarget()
            }
        }
        val classification: Flow<Map<String, StoredKeyState>?> = storedKeyClassifier.observe(flowOf(setOf(key)))
            .onStart { emit(null) }
        return combine(stateTarget, classification) { resolved, states -> resolved ?: states?.get(key).toTarget() }
            .distinctUntilChanged()
    }

    private fun Launchable?.toTarget(): FloatingButtonTarget = this?.takeIf { launchable -> launchable.isFloatingButtonActionTarget() }
        ?.let { launchable -> FloatingButtonTarget.LaunchableTarget(launchable = launchable) }
        ?: FloatingButtonTarget.Placeholder

    private fun StoredKeyState?.toTarget(): FloatingButtonTarget = when (this) {
        null -> FloatingButtonTarget.Loading
        is StoredKeyState.Present -> launchable.toTarget()
        StoredKeyState.Kept, StoredKeyState.Unresolved, StoredKeyState.Stale -> FloatingButtonTarget.Placeholder
    }
}

private data class ActionResolution(val action: TapAction?, val target: FloatingButtonTarget)
