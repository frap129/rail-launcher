package core.ui.widgets

import core.data.launchables.LaunchableState
import core.data.prefs.ClockStyle
import core.data.prefs.HeaderSettings
import core.data.prefs.TapAction
import core.data.prefs.isDisplayable
import core.data.prefs.resolveLaunchable

class IHeaderTapTargetResolverImpl : IHeaderTapTargetResolver {
    override fun applyTo(
        header: HeaderModel,
        settings: HeaderSettings,
        launchableState: LaunchableState,
        atEpochMillis: Long
    ): HeaderModel = header.copy(
        time = header.time?.withTapTarget(
            resolveTimeTapTarget(
                setting = settings.timeTapTarget,
                launchableState = launchableState,
                clockStyle = settings.clockStyle
            )
        ),
        date = header.date?.withTapTarget(
            resolveDateTapTarget(
                setting = settings.dateTapTarget,
                launchableState = launchableState,
                atEpochMillis = atEpochMillis,
                clockStyle = settings.clockStyle
            )
        )
    )

    override fun resolveSetting(setting: TapAction, launchableState: LaunchableState): TapAction =
        if (setting.isDisplayable(state = launchableState)) setting else TapAction.SystemDefault

    private fun resolveTimeTapTarget(setting: TapAction?, launchableState: LaunchableState, clockStyle: ClockStyle): HeaderTapTarget =
        resolveTapTarget(
            setting = setting,
            launchableState = launchableState,
            fallback = clockStyle.timeDefaultTapTarget()
        )

    private fun resolveDateTapTarget(
        setting: TapAction?,
        launchableState: LaunchableState,
        atEpochMillis: Long,
        clockStyle: ClockStyle
    ): HeaderTapTarget = resolveTapTarget(
        setting = setting,
        launchableState = launchableState,
        fallback = clockStyle.dateDefaultTapTarget(atEpochMillis = atEpochMillis)
    )

    private fun resolveTapTarget(setting: TapAction?, launchableState: LaunchableState, fallback: HeaderTapTarget): HeaderTapTarget =
        when (setting) {
            null, TapAction.SystemDefault -> fallback
            TapAction.Nothing -> HeaderTapTarget.None
            TapAction.OpenAgenda -> HeaderTapTarget.OpenAgenda
            is TapAction.Launchable -> launchableTarget(setting = setting, launchableState = launchableState) ?: fallback
        }

    private fun launchableTarget(setting: TapAction.Launchable, launchableState: LaunchableState): HeaderTapTarget? {
        if (!setting.isDisplayable(state = launchableState)) {
            return null
        }
        return setting.resolveLaunchable(state = launchableState)
            ?.let { launchable -> HeaderTapTarget.LaunchLaunchable(launchable = launchable) }
    }

    private fun HeaderTimeModel.withTapTarget(target: HeaderTapTarget): HeaderTimeModel = copy(
        tapTarget = target,
        clickLabel = target.clickLabel(),
        clickLabelArg = target.clickLabelArg()
    )

    private fun HeaderLineModel.withTapTarget(target: HeaderTapTarget): HeaderLineModel = copy(
        tapTarget = target,
        clickLabel = target.clickLabel(),
        clickLabelArg = target.clickLabelArg()
    )
}
